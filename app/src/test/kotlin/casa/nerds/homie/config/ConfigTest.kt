package casa.nerds.homie.config

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ConfigTest {
  @Test
  fun `round trips every field`() {
    val c = Config(true, Mode.CUSTOM_HTTPS, false, "quad9", Protocol.TLS, "192.168.0.253", "dns.example.com", "https://dns.example.com/dns-query?a=b")
    assertEquals(c, Config.decode(c.encode()))
  }

  @Test
  fun `falls back to defaults on unknown or broken values`() {
    assertEquals(Config(), Config.decode(""))
    assertEquals(Config(), Config.decode("mode=SPACESHIP\nenabled=maybe\npreset=nope\nprotocol=QUIC\ngarbage"))
  }
}

class AddressesTest {
  @Test
  fun ipv4() {
    assertTrue(Addresses.isIpv4("192.168.0.253"))
    assertTrue(Addresses.isIpv4("0.0.0.0"))
    assertFalse(Addresses.isIpv4("256.1.1.1"))
    assertFalse(Addresses.isIpv4("1.2.3"))
    assertFalse(Addresses.isIpv4("01.2.3.4"))
    assertFalse(Addresses.isIpv4("1.2.3.4.5"))
    assertFalse(Addresses.isIpv4("a.b.c.d"))
  }

  @Test
  fun ipv6() {
    assertTrue(Addresses.isIpv6("2001:db8::53"))
    assertTrue(Addresses.isIpv6("::1"))
    assertFalse(Addresses.isIpv6("example.com"))
    assertFalse(Addresses.isIpv6("2001:db8::zz"))
    assertFalse(Addresses.isIpv6("1:2"))
  }

  @Test
  fun `hosts and urls`() {
    assertTrue(Addresses.isHostname("dns.quad9.net"))
    assertFalse(Addresses.isHostname("localhost"))
    assertFalse(Addresses.isHostname("-bad.example"))
    assertFalse(Addresses.isHostname("dns example.com"))
    assertTrue(Addresses.isHttpsUrl("https://dns.example.com/dns-query"))
    assertTrue(Addresses.isHttpsUrl("https://1.1.1.1/dns-query"))
    assertFalse(Addresses.isHttpsUrl("http://dns.example.com/dns-query"))
    assertFalse(Addresses.isHttpsUrl("https://"))
    assertFalse(Addresses.isHttpsUrl("https://user:pw@dns.example.com/"))
  }
}

class OctetEditorTest {
  private fun OctetEditor.type(s: String) = s.fold(this) { e, c -> e.digit(c - '0') }

  @Test
  fun `typing a full address moves through the parts`() {
    assertEquals("192.168.0.253", OctetEditor(listOf(1, 1, 1, 1)).type("1921680253").text)
  }

  @Test
  fun `a part ends once one more digit would pass 255`() {
    val e = OctetEditor(listOf(0, 0, 0, 0)).type("30")
    assertEquals(listOf(30, 0, 0, 0), e.octets)
    assertEquals(1, e.focus)
    val f = OctetEditor(listOf(0, 0, 0, 0)).type("25")
    assertEquals(0, f.focus)
    assertEquals("255.0.0.0", f.type("5").text)
  }

  @Test
  fun `a digit that cannot fit starts the next part`() {
    val e = OctetEditor(listOf(0, 0, 0, 0)).type("259")
    assertEquals(listOf(25, 9, 0, 0), e.octets)
    assertEquals(1, e.focus)
  }

  @Test
  fun `the last part stops taking digits`() {
    assertEquals("1.2.3.255", OctetEditor(listOf(1, 2, 3, 0), focus = 3).type("2559").text)
  }

  @Test
  fun `up and down wrap around`() {
    assertEquals(0, OctetEditor(listOf(255, 0, 0, 0)).step(1).octets[0])
    assertEquals(255, OctetEditor(listOf(0, 0, 0, 0)).step(-1).octets[0])
    assertEquals(5, OctetEditor(listOf(250, 0, 0, 0)).step(11).octets[0])
  }

  @Test
  fun `a held key is paced and then steps by 5 onto round values`() {
    assertEquals(1, OctetEditor.holdStep(heldMs = 0, sinceLastStepMs = 0))
    assertEquals(0, OctetEditor.holdStep(heldMs = 400, sinceLastStepMs = 40))
    assertEquals(1, OctetEditor.holdStep(heldMs = 400, sinceLastStepMs = 130))
    assertEquals(5, OctetEditor.holdStep(heldMs = 2000, sinceLastStepMs = 130))
    val e = OctetEditor(listOf(17, 0, 0, 0))
    assertEquals(20, e.hold(up = true, size = 5).octets[0])
    assertEquals(15, e.hold(up = false, size = 5).octets[0])
    assertEquals(0, OctetEditor(listOf(255, 0, 0, 0)).hold(up = true, size = 5).octets[0])
    assertEquals(255, OctetEditor(listOf(0, 0, 0, 0)).hold(up = false, size = 5).octets[0])
  }

  @Test
  fun `moving resets what was typed`() {
    val e = OctetEditor(listOf(0, 0, 0, 0)).type("1").move(1).move(-1).type("2")
    assertEquals(2, e.octets[0])
  }

  @Test
  fun `starts from a saved address or a default`() {
    assertEquals("10.0.0.53", OctetEditor.of("10.0.0.53").text)
    assertEquals("192.168.1.1", OctetEditor.of("2001:db8::1").text)
  }
}
