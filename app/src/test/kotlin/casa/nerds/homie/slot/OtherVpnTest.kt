package casa.nerds.homie.slot

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.net.InetAddress

class OtherVpnTest {
  private fun link(vararg a: String) = VpnLink(a.map { InetAddress.getByName(it) })

  private val tailnet = link("100.101.102.103", "fd7a:115c:a1e0::1234")

  @Test
  fun `homie's own tunnel is not another app's vpn`() {
    val own = link(OtherVpn.OWN4, OtherVpn.OWN6)
    assertTrue(OtherVpn.isHomie(own))
    assertTrue(OtherVpn.isHomie(link(OtherVpn.OWN6)))
    assertEquals(listOf(tailnet), OtherVpn.others(listOf(own, tailnet)))
    // A VPN whose addresses Android does not show is counted as another app's.
    assertEquals(1, OtherVpn.others(listOf(VpnLink(emptyList()))).size)
  }

  @Test
  fun `pauses while another vpn is up, resumes only once the one seen is gone`() {
    assertEquals(Turn.PAUSE, OtherVpn.turn(other = true, seen = false))
    assertEquals(Turn.PAUSE, OtherVpn.turn(other = true, seen = true))
    assertEquals(Turn.RESUME, OtherVpn.turn(other = false, seen = true))
    // Just revoked: the VPN that took the slot may not be up yet; taking it back now would cut it.
    assertEquals(Turn.WAIT, OtherVpn.turn(other = false, seen = false))
  }

  @Test
  fun `tailscale's ipv6 range is recognized`() {
    assertTrue(OtherVpn.tailnet(tailnet))
    assertTrue(OtherVpn.tailnet(link("fd7a:115c:a1e0:ab12:4843:cd96:6258:b240")))
    assertFalse(OtherVpn.tailnet(link("fd7a:115c:a1e1::1")))
    assertFalse(OtherVpn.tailnet(link("fd7a:115d:a1e0::1")))
    // 100.64.0.0/10 is shared with other mesh VPNs and carrier NAT: not Tailscale's alone.
    assertFalse(OtherVpn.tailnet(link("100.100.1.1")))
    assertFalse(OtherVpn.tailnet(link("10.8.0.2", "fd00::2")))
  }

  @Test
  fun `tailscale is named only when installed and its range shows`() {
    assertEquals("Tailscale", OtherVpn.name(tailnet, "Tailscale"))
    // The range without Tailscale installed: another client of a tailnet, not named.
    assertNull(OtherVpn.name(tailnet, null))
    // Tailscale installed, and another VPN is up.
    assertNull(OtherVpn.name(link("10.2.0.2", "fd00::2"), "Tailscale"))
    assertNull(OtherVpn.name(link("100.101.102.103"), "Tailscale"))
    assertNull(OtherVpn.name(VpnLink(emptyList()), "Tailscale"))
    assertNull(OtherVpn.name(tailnet, " "))
  }
}
