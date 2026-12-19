package casa.nerds.homie.ui

import casa.nerds.homie.config.Choice
import casa.nerds.homie.config.Detected
import casa.nerds.homie.config.Halt
import casa.nerds.homie.config.Mode
import casa.nerds.homie.config.Planner
import casa.nerds.homie.dns.Block
import casa.nerds.homie.vpn.State
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.net.InetAddress

class PhaseTest {
  @Test
  fun `the tunnel's state wins over why it was off before`() {
    for (halt in Halt.entries) {
      for (declined in listOf(false, true)) {
        assertEquals(Phase.STARTING, Phase.of(State.STARTING, halt, declined))
        assertEquals(Phase.ON, Phase.of(State.ON, halt, declined))
        assertEquals(Phase.OFFLINE, Phase.of(State.OFFLINE, halt, declined))
        assertEquals(Phase.TROUBLE, Phase.of(State.ERROR, halt, declined))
      }
    }
  }

  @Test
  fun `off tells a refusal and a revocation from the user's own off`() {
    assertEquals(Phase.OFF, Phase.of(State.OFF, Halt.NONE, declined = false))
    assertEquals(Phase.DECLINED, Phase.of(State.OFF, Halt.NONE, declined = true))
    assertEquals(Phase.REVOKED, Phase.of(State.OFF, Halt.REVOKED, declined = false))
    assertEquals(Phase.NO_CONSENT, Phase.of(State.OFF, Halt.NO_CONSENT, declined = false))
    // The refusal the user just made says more than an older halt.
    assertEquals(Phase.DECLINED, Phase.of(State.OFF, Halt.REVOKED, declined = true))
  }

  @Test
  fun `refused sockets show only while forwarding`() {
    assertEquals(Phase.BLOCKED, Phase.of(State.ON, Halt.NONE, false, Block.LOCAL_NETWORK))
    assertEquals(Phase.BLOCKED, Phase.of(State.ON, Halt.NONE, false, Block.BACKGROUND))
    assertEquals(Phase.OFFLINE, Phase.of(State.OFFLINE, Halt.NONE, false, Block.BACKGROUND))
    assertEquals(Phase.OFF, Phase.of(State.OFF, Halt.NONE, false, Block.BACKGROUND))
  }

  @Test
  fun `only on reads as on, and nothing wrong is shown as success`() {
    for (p in Phase.entries) {
      assertEquals(p == Phase.ON, Labels.state(p) == "On")
      assertEquals(p !in listOf(Phase.OFF, Phase.STARTING, Phase.ON), p.warns)
    }
    assertEquals("Off", Labels.state(Phase.REVOKED))
    assertEquals("Off", Labels.state(Phase.DECLINED))
    assertEquals("Needs attention", Labels.state(Phase.TROUBLE))
    assertEquals("Needs attention", Labels.state(Phase.BLOCKED))
    assertEquals("No network", Labels.state(Phase.OFFLINE))
    assertEquals("Off", Labels.state(Phase.PAUSED))
    assertTrue(Phase.PAUSED.warns)
  }

  @Test
  fun `paused wins over why it was off before, and names the other app when known`() {
    for (halt in Halt.entries) for (declined in listOf(false, true)) assertEquals(Phase.PAUSED, Phase.of(State.PAUSED, halt, declined))
    assertEquals(
      "Tailscale is using the VPN. Android runs one VPN at a time, so HomieDNS waits until it stops.",
      Labels.explain(Phase.PAUSED, "TV", "Tailscale"),
    )
    assertTrue(Labels.explain(Phase.PAUSED, "TV", "").startsWith("Another app is using the VPN."))
  }

  @Test
  fun `the sentence under the switch names the device and the cause`() {
    assertEquals("This TV's system DNS goes to", Labels.explain(Phase.ON, "TV", ""))
    assertEquals("This device uses the DNS servers provided by its network.", Labels.explain(Phase.OFF, "device", ""))
    assertEquals("No IPv4 DNS server found on this network. Choose a different DNS server.", Labels.explain(Phase.TROUBLE, "TV", "No IPv4 DNS server found on this network"))
    assertTrue(Labels.explain(Phase.DECLINED, "TV", "").contains("declined"))
    assertTrue(Labels.explain(Phase.REVOKED, "TV", "").contains("another VPN"))
    assertTrue(Labels.explain(Phase.BLOCKED, "TV", "", Block.LOCAL_NETWORK).contains("local network"))
    assertTrue(Labels.explain(Phase.BLOCKED, "TV", "", Block.BACKGROUND).contains("background"))
    assertFalse(Labels.fix(Block.LOCAL_NETWORK) == Labels.fix(Block.BACKGROUND))
  }

  @Test
  fun `a long destination gives its name, then the rest`() {
    assertEquals("Router · 192.168.0.253" to "", Labels.destination("Router · 192.168.0.253"))
    assertEquals("Quad9 · HTTPS" to "", Labels.destination("Quad9 · HTTPS"))
    assertEquals("Network's DNS" to "192.168.0.253, 2001:db8::53", Labels.destination("Network's DNS · 192.168.0.253, 2001:db8::53"))
    assertEquals("HTTPS" to "a-very-long-resolver-name.example.com", Labels.destination("HTTPS · a-very-long-resolver-name.example.com"))
    assertEquals("a label without a separator, however long" to "", Labels.destination("a label without a separator, however long"))
  }

  @Test
  fun `an offered server is in use only while forwarding`() {
    val dns = listOf(InetAddress.getByName("192.168.0.253"), InetAddress.getByName("2001:db8::53"))
    val rows = Planner.annotate(Choice(), dns)
    assertEquals(listOf("In use", "Ignored · IPv6"), rows.map { Labels.offered(it, forwarding = true) })
    assertEquals(listOf("Selected", "Ignored · IPv6"), rows.map { Labels.offered(it, forwarding = false) })
    val preset = Planner.annotate(Choice(mode = Mode.PRESET), dns)
    assertEquals(listOf("Not used", "Not used"), preset.map { Labels.offered(it, forwarding = true) })
    assertEquals("Selected", Labels.offered(Detected("10.0.0.1", true, "In use"), forwarding = false))
  }
}
