package casa.nerds.homie.dns

import casa.nerds.homie.config.Addresses
import casa.nerds.homie.config.Choice
import casa.nerds.homie.config.Mode
import casa.nerds.homie.config.Planner
import casa.nerds.homie.config.Protocol
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.IOException
import java.net.ConnectException
import java.net.InetAddress
import java.net.SocketTimeoutException

class RefusalTest {
  private fun ip(s: String) = InetAddress.getByName(s)

  @Test
  fun `EPERM is a refusal, on any transport`() {
    // UDP send, as Android words it.
    assertTrue(Refusal.isRefused(IOException("sendto failed: EPERM (Operation not permitted)")))
    // TCP connect of DNS-over-TLS or DNS-over-HTTPS: the errno is in the cause.
    val connect = ConnectException("failed to connect to /192.168.0.253 (port 853) from /:: (port 0)")
    connect.initCause(RuntimeException("connect failed: EPERM (Operation not permitted)"))
    assertTrue(Refusal.isRefused(connect))
    assertTrue(Refusal.isRefused(IOException("Binding socket to network 104 failed: EPERM (Operation not permitted)")))
  }

  @Test
  fun `a server that does not answer is not a refusal`() {
    assertFalse(Refusal.isRefused(SocketTimeoutException("Poll timed out")))
    assertFalse(Refusal.isRefused(IOException("timeout")))
    assertFalse(Refusal.isRefused(ConnectException("connect failed: ECONNREFUSED (Connection refused)")))
    assertFalse(Refusal.isRefused(IOException("sendto failed: ENETUNREACH (Network is unreachable)")))
    assertFalse(Refusal.isRefused(IOException()))
  }

  @Test
  fun `private, link-local and unique local addresses are the local network`() {
    for (a in listOf("10.0.0.1", "10.255.255.254", "172.16.0.1", "172.31.255.254", "192.168.0.253", "169.254.10.20", "fe80::1", "febf::1", "fc00::1", "fd00:c0c4:d25::1")) {
      assertTrue(a, Addresses.isLocal(ip(a)))
    }
  }

  @Test
  fun `public, carrier-grade NAT and loopback addresses are not the local network`() {
    for (a in listOf("1.1.1.1", "9.9.9.9", "100.64.0.1", "100.127.255.254", "172.15.255.254", "172.32.0.1", "192.169.0.1", "169.253.0.1", "127.0.0.1", "::1", "2001:db8::53", "fec0::1", "fbff::1", "fe00::1")) {
      assertFalse(a, Addresses.isLocal(ip(a)))
    }
  }

  @Test
  fun `a plan is local by the addresses it forwards to`() {
    val lan = listOf(ip("192.168.0.253"), ip("2001:db8::53"))
    assertTrue(Planner.plan(Choice(), lan).local)
    assertFalse(Planner.plan(Choice(), listOf(ip("8.8.8.8"))).local)
    assertFalse(Planner.plan(Choice(mode = Mode.PRESET), lan).local)
    assertFalse(Planner.plan(Choice(mode = Mode.PRESET, protocol = Protocol.TLS), lan).local)
    assertTrue(Planner.plan(Choice(mode = Mode.CUSTOM_IP, customIp = "10.0.0.2"), emptyList()).local)
    assertFalse(Planner.plan(Choice(mode = Mode.CUSTOM_IP, customIp = "100.64.0.2"), emptyList()).local)
    // A hostname's addresses are not known to the plan.
    assertFalse(Planner.plan(Choice(mode = Mode.CUSTOM_TLS, customTls = "dns.home.arpa"), lan).local)
    assertFalse(Planner.plan(Choice(), emptyList()).local)
  }

  @Test
  fun `the cause is the local network only for a local server the app may not reach`() {
    assertEquals(Block.NONE, Refusal.cause(refused = false, local = true, localAllowed = false))
    assertEquals(Block.LOCAL_NETWORK, Refusal.cause(refused = true, local = true, localAllowed = false))
    assertEquals(Block.BACKGROUND, Refusal.cause(refused = true, local = true, localAllowed = true))
    assertEquals(Block.BACKGROUND, Refusal.cause(refused = true, local = false, localAllowed = false))
    assertEquals(Block.BACKGROUND, Refusal.cause(refused = true, local = false, localAllowed = true))
  }

  private fun entry(ok: Boolean) = QueryEntry(0, "example.com", "A", if (ok) "1 answer" else "failed: sendto failed: EPERM (Operation not permitted)", ok, 1)

  @Test
  fun `a few refused queries among the last ten are enough, one is not`() {
    val log = QueryLog()
    log.add(entry(false), refused = true)
    log.add(entry(false), refused = true)
    assertFalse(log.refused)
    repeat(5) { log.add(entry(true)) }
    log.add(entry(false), refused = true)
    assertTrue(log.refused)
  }

  @Test
  fun `the verdict goes once queries pass again, or when it is started over`() {
    val log = QueryLog()
    repeat(4) { log.add(entry(false), refused = true) }
    assertTrue(log.refused)
    repeat(8) { log.add(entry(true)) }
    assertFalse(log.refused)
    repeat(4) { log.add(entry(false), refused = true) }
    log.forgive()
    assertFalse(log.refused)
    assertEquals(16, log.total)
    repeat(4) { log.add(entry(false), refused = true) }
    log.clear()
    assertFalse(log.refused)
  }

  @Test
  fun `the forwarder marks refused queries and still answers SERVFAIL`() {
    val log = QueryLog()
    val refusing =
      object : Upstream {
        override fun exchange(query: ByteArray): ByteArray = throw IOException("sendto failed: EPERM (Operation not permitted)")
      }
    val forwarder = Forwarder(log, { refusing })
    val q = TestDns.query("example.com")
    repeat(3) { assertEquals(DnsMessage.id(q), DnsMessage.id(forwarder.answer(q))) }
    assertTrue(log.refused)
    assertEquals(3, log.failed)
    assertEquals("failed: sendto failed: EPERM (Operation not permitted)", log.recent().first().outcome)
  }
}
