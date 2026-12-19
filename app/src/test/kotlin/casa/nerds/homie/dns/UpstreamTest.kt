package casa.nerds.homie.dns

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.DataInputStream
import java.io.DataOutputStream
import java.io.IOException
import java.net.DatagramPacket
import java.net.DatagramSocket
import java.net.InetAddress
import java.net.InetSocketAddress
import java.net.ServerSocket
import kotlin.concurrent.thread

class UpstreamTest {
  private val lo = InetAddress.getLoopbackAddress()

  /** A UDP server answering each query with [reply]; on [port] when given. */
  private fun udpServer(port: Int = 0, reply: (ByteArray) -> ByteArray?): DatagramSocket {
    val s = DatagramSocket(InetSocketAddress(lo, port))
    thread(isDaemon = true) {
      val buf = ByteArray(4096)
      while (!s.isClosed) {
        val p = DatagramPacket(buf, buf.size)
        try {
          s.receive(p)
        } catch (_: IOException) {
          return@thread
        }
        val a = reply(buf.copyOf(p.length)) ?: continue
        s.send(DatagramPacket(a, a.size, p.socketAddress))
      }
    }
    return s
  }

  @Test
  fun `udp returns the server's answer`() {
    val server = udpServer { TestDns.answer(it, answers = 3) }
    server.use {
      val q = TestDns.query("example.com")
      val a = UdpUpstream(listOf(InetSocketAddress(lo, server.localPort))).exchange(q)
      assertEquals(3, DnsMessage.answerCount(a))
      assertEquals(DnsMessage.id(q), DnsMessage.id(a))
    }
  }

  @Test
  fun `udp skips answers with another id`() {
    val server = udpServer { q -> TestDns.answer(q).also { it[0] = (it[0] + 1).toByte() } }
    server.use {
      val good = udpServer { TestDns.answer(it, answers = 2) }
      good.use {
        val up = UdpUpstream(listOf(InetSocketAddress(lo, server.localPort), InetSocketAddress(lo, good.localPort)), timeoutMs = 300)
        assertEquals(2, DnsMessage.answerCount(up.exchange(TestDns.query("example.com"))))
      }
    }
  }

  @Test
  fun `udp moves to the next server when one is silent`() {
    val silent = udpServer { null }
    val good = udpServer { TestDns.answer(it, answers = 1) }
    silent.use {
      good.use {
        val up = UdpUpstream(listOf(InetSocketAddress(lo, silent.localPort), InetSocketAddress(lo, good.localPort)), timeoutMs = 300)
        assertEquals(1, DnsMessage.answerCount(up.exchange(TestDns.query("example.com"))))
      }
    }
  }

  @Test(expected = IOException::class)
  fun `udp throws when every server is silent`() {
    udpServer { null }.use { UdpUpstream(listOf(InetSocketAddress(lo, it.localPort)), timeoutMs = 200).exchange(TestDns.query("example.com")) }
  }

  @Test
  fun `a truncated udp answer is asked again over tcp`() {
    val tcp = ServerSocket(0, 1, lo)
    tcp.use {
      thread(isDaemon = true) {
        tcp.accept().use { c ->
          val input = DataInputStream(c.getInputStream())
          val q = ByteArray(input.readUnsignedShort()).also { input.readFully(it) }
          val a = TestDns.answer(q, answers = 9)
          DataOutputStream(c.getOutputStream()).apply {
            writeShort(a.size)
            write(a)
            flush()
          }
        }
      }
      // Same port number for UDP and TCP, as on a real server.
      val udp = udpServer(tcp.localPort) { TestDns.answer(it, answers = 0, truncated = true) }
      udp.use {
        val a = UdpUpstream(listOf(InetSocketAddress(lo, tcp.localPort))).exchange(TestDns.query("big.example"))
        assertEquals(9, DnsMessage.answerCount(a))
      }
    }
  }

  @Test
  fun `forwarder logs answers and failures and fails fast with servfail`() {
    val log = QueryLog()
    val q = TestDns.query("ok.example")
    val ok = Forwarder(log, { object : Upstream { override fun exchange(query: ByteArray) = TestDns.answer(query, answers = 2) } })
    assertEquals(2, DnsMessage.answerCount(ok.answer(q)))

    val down = Forwarder(log, { object : Upstream { override fun exchange(query: ByteArray): ByteArray = throw IOException("timeout") } })
    val f = down.answer(TestDns.query("down.example", id = 5))
    assertEquals(DnsMessage.SERVFAIL, DnsMessage.rcode(f))
    assertEquals(5, DnsMessage.id(f))

    val none = Forwarder(log, { null })
    assertEquals(DnsMessage.SERVFAIL, DnsMessage.rcode(none.answer(q)))

    val recent = log.recent()
    assertEquals(3, log.total)
    assertEquals(2, log.failed)
    assertEquals("no DNS server", recent[0].outcome.removePrefix("failed: "))
    assertEquals("failed: timeout", recent[1].outcome)
    assertEquals("down.example", recent[1].name)
    assertEquals("2 answers", recent[2].outcome)
    assertTrue(recent[2].ok)
  }

  @Test
  fun `refused counts as failed and nxdomain does not`() {
    val log = QueryLog()
    Forwarder(log, { object : Upstream { override fun exchange(query: ByteArray) = TestDns.answer(query, 0, rcode = 5) } }).answer(TestDns.query("a.example"))
    Forwarder(log, { object : Upstream { override fun exchange(query: ByteArray) = TestDns.answer(query, 0, DnsMessage.NXDOMAIN) } }).answer(TestDns.query("b.example"))
    assertEquals(listOf(true to "NXDOMAIN", false to "REFUSED"), log.recent().map { it.ok to it.outcome })
  }

  @Test
  fun `forwarder refuses an answer to another query`() {
    val log = QueryLog()
    val q = TestDns.query("a.example", id = 1)
    val wrong = Forwarder(log, { object : Upstream { override fun exchange(query: ByteArray) = TestDns.answer(TestDns.query("a.example", id = 2)) } })
    assertEquals(DnsMessage.SERVFAIL, DnsMessage.rcode(wrong.answer(q)))
    assertArrayEquals(DnsMessage.servfail(q), wrong.answer(q))
  }

  @Test
  fun `query log keeps the newest entries`() {
    val log = QueryLog(capacity = 3)
    repeat(5) { log.add(QueryEntry(it.toLong(), "n$it", "A", "1 answer", true, 1)) }
    assertEquals(listOf("n4", "n3", "n2"), log.recent().map { it.name })
    assertEquals(5, log.total)
  }
}
