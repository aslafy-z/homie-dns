package casa.nerds.homie.config

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.net.InetAddress

class PlannerTest {
  // What the TV's Wi-Fi hands out: the router's IPv6 DNS (link-local and global) and the DHCP one.
  private val detected =
    listOf("fe80::1", "2001:db8:1::1", "192.168.1.53").map { InetAddress.getByName(it) }

  @Test
  fun `router ipv4 only keeps the DHCP server and ignores IPv6 ones`() {
    val plan = Planner.plan(Choice(mode = Mode.ROUTER, ipv4Only = true), detected) as Plan.Plain
    assertEquals(listOf("192.168.1.53"), plan.servers.map { Planner.show(it) })
    assertEquals("Router · 192.168.1.53", plan.label)
    val marks = Planner.annotate(Choice(mode = Mode.ROUTER, ipv4Only = true), detected)
    assertEquals(listOf("Ignored · IPv6", "Ignored · IPv6", "In use"), marks.map { it.why })
  }

  @Test
  fun `router all servers keeps the network's order`() {
    val plan = Planner.plan(Choice(mode = Mode.ROUTER, ipv4Only = false), detected) as Plan.Plain
    assertEquals(3, plan.servers.size)
    assertTrue(Planner.annotate(Choice(mode = Mode.ROUTER, ipv4Only = false), detected).all { it.used })
  }

  @Test
  fun `router without an IPv4 server says so`() {
    val plan = Planner.plan(Choice(mode = Mode.ROUTER), detected.take(2))
    assertEquals(Plan.Unavailable("No IPv4 DNS server found on this network"), plan)
    assertEquals(Plan.Unavailable("No DNS server found on this network"), Planner.plan(Choice(), emptyList()))
  }

  @Test
  fun `presets use their known addresses for every protocol`() {
    val plain = Planner.plan(Choice(mode = Mode.PRESET, preset = "quad9"), detected) as Plan.Plain
    assertEquals(listOf("9.9.9.9", "149.112.112.112"), plain.servers.map { Planner.show(it) })
    val tls = Planner.plan(Choice(mode = Mode.PRESET, preset = "cloudflare", protocol = Protocol.TLS), detected) as Plan.Tls
    assertEquals("one.one.one.one", tls.host)
    assertEquals(2, tls.addresses!!.size)
    val https = Planner.plan(Choice(mode = Mode.PRESET, preset = "adguard", protocol = Protocol.HTTPS), detected) as Plan.Https
    assertEquals("https://dns.adguard-dns.com/dns-query", https.url)
    assertTrue(Planner.annotate(Choice(mode = Mode.PRESET), detected).none { it.used })
  }

  @Test
  fun `custom choices need a valid value`() {
    assertEquals(Plan.Unavailable("No custom address set"), Planner.plan(Choice(mode = Mode.CUSTOM_IP), detected))
    val ip = Planner.plan(Choice(mode = Mode.CUSTOM_IP, customIp = "192.168.1.53"), detected) as Plan.Plain
    assertEquals("Custom · 192.168.1.53", ip.label)
    assertTrue(Planner.plan(Choice(mode = Mode.CUSTOM_TLS, customTls = "dns.example.com"), detected) is Plan.Tls)
    assertTrue(Planner.plan(Choice(mode = Mode.CUSTOM_HTTPS, customHttps = "https://dns.example.com/q"), detected) is Plan.Https)
    assertTrue(Planner.plan(Choice(mode = Mode.CUSTOM_HTTPS, customHttps = "nope"), detected) is Plan.Unavailable)
  }

  @Test
  fun `addresses show without zone or slash`() {
    assertEquals("fe80::1", Planner.show(InetAddress.getByName("fe80::1%1")))
  }
}
