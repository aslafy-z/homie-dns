package casa.nerds.homie.config

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ConfigTest {
  private val home = NetworkInfo(wifi = true, ssid = "home", router = "192.168.1.1")
  private val cafe = NetworkInfo(wifi = true, ssid = null, router = "10.0.0.1")
  private val wired = NetworkInfo(ethernet = true, router = "192.168.1.1")

  @Test
  fun `round trips every field`() {
    val c =
      Config(
        enabled = true,
        rules =
          listOf(
            NetworkRule(MatchKind.WIFI, "home", Choice(Mode.CUSTOM_IP, true, "quad9", Protocol.TLS, "192.168.1.53", "", "")),
            NetworkRule(MatchKind.ROUTER, "10.0.0.1", Choice(Mode.CUSTOM_HTTPS, customHttps = "https://dns.example.com/dns-query?a=b")),
          ),
        other = Choice(Mode.PRESET, preset = "adguard", protocol = Protocol.HTTPS),
      )
    assertEquals(c, Config.decode(c.encode()))
  }

  @Test
  fun `wifi names are on unless turned off, and the choice is kept`() {
    assertTrue(Config().wifiNames)
    assertTrue(Config.decode("enabled=true\n").wifiNames)
    val off = Config(wifiNames = false)
    assertEquals(false, Config.decode(off.encode()).wifiNames)
  }

  @Test
  fun `falls back to defaults on unknown or broken values`() {
    assertEquals(Config(), Config.decode(""))
    assertEquals(Config(), Config.decode("enabled=maybe\nrule=SPACESHIP\tx\nother=1\ngarbage"))
  }

  @Test
  fun `a config from the first versions becomes the entry for all networks`() {
    val old = "enabled=true\nmode=CUSTOM_IP\nipv4Only=true\npreset=cloudflare\nprotocol=PLAIN\ncustomIp=192.168.1.53\ncustomTls=\ncustomHttps=\n"
    val c = Config.decode(old)
    assertTrue(c.enabled)
    assertEquals(Choice(Mode.CUSTOM_IP, customIp = "192.168.1.53"), c.other)
    assertEquals(c, Config.decode(c.encode()))
  }

  @Test
  fun `without saved networks one choice applies everywhere`() {
    val c = Config().withChoiceFor(home, Choice(Mode.PRESET))
    assertTrue(c.rules.isEmpty())
    assertEquals(Mode.PRESET, c.choiceFor(cafe).mode)
  }

  @Test
  fun `a saved network starts from the current choice and then keeps its own`() {
    val c = Config(other = Choice(Mode.PRESET)).withOwnEntry(home)
    assertEquals(listOf(NetworkRule(MatchKind.WIFI, "home", Choice(Mode.PRESET))), c.rules)
    val d = c.withChoiceFor(home, Choice(Mode.CUSTOM_IP, customIp = "1.2.3.4"))
    assertEquals("1.2.3.4", d.choiceFor(home).customIp)
    assertEquals(Mode.PRESET, d.choiceFor(cafe).mode)
    // Adding the same network twice changes nothing.
    assertEquals(d, d.withOwnEntry(home))
  }

  @Test
  fun `without a Wi-Fi name a network is keyed by its router, a wired one as Ethernet`() {
    assertEquals(MatchKind.ROUTER to "10.0.0.1", cafe.key())
    assertEquals(MatchKind.ETHERNET to "", wired.key())
    assertEquals(MatchKind.WIFI to "home", home.key())
    val c = Config().withOwnEntry(cafe).withChoiceFor(cafe, Choice(Mode.PRESET))
    assertEquals(Mode.PRESET, c.choiceFor(NetworkInfo(wifi = true, router = "10.0.0.1")).mode)
    assertEquals(Choice(), c.choiceFor(NetworkInfo(wifi = true, router = "10.0.0.2")))
  }

  @Test
  fun `the first saved match wins, and forgetting falls back to other networks`() {
    val c =
      Config(
        rules =
          listOf(
            NetworkRule(MatchKind.WIFI, "home", Choice(Mode.PRESET, preset = "quad9")),
            NetworkRule(MatchKind.ROUTER, "192.168.1.1", Choice(Mode.PRESET, preset = "adguard")),
          )
      )
    assertEquals("quad9", c.choiceFor(home).preset)
    assertEquals("adguard", c.choiceFor(wired).preset)
    assertEquals("adguard", c.without(0).choiceFor(home).preset)
    assertEquals(Choice(), c.without(0).without(0).choiceFor(home))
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

  @Test
  fun `why it turned itself off is saved until the user acts`() {
    for (halt in Halt.entries) {
      val c = Config(enabled = false, halt = halt)
      assertEquals(c, Config.decode(c.encode()))
    }
    assertEquals(Halt.NONE, Config.decode("enabled=false\n").halt)
    assertEquals(Halt.NONE, Config.decode("enabled=false\nhalt=SOMETHING_NEWER\n").halt)
    // A user who was never halted keeps the file an older build wrote and reads.
    assertFalse(Config(enabled = true).encode().contains("halt"))
  }
}
