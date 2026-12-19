package casa.nerds.homie.slot

import java.net.Inet6Address
import java.net.InetAddress

/**
 * A VPN network as Android shows it to HomieDNS: its own addresses. Android hides which app owns
 * another app's VPN, so this is all there is to go on.
 */
data class VpnLink(val addresses: List<InetAddress>)

/** What HomieDNS does after looking at the VPN networks while it waits. */
enum class Turn {
  /** Another app's VPN is up: keep waiting for it to go. */
  PAUSE,

  /** The VPN seen before is gone: take the slot back. */
  RESUME,

  /** Nothing to see yet (just revoked, the new VPN not up): keep looking. */
  WAIT,
}

/**
 * Android runs one VPN at a time, and a VPN app that starts takes the slot from the one that
 * runs. HomieDNS never does that on its own: while another app's VPN is up it waits, and it
 * comes back once that VPN is gone.
 */
object OtherVpn {
  /** The addresses of HomieDNS's own tunnel, the same in every build of it. */
  const val OWN4 = "10.111.222.2"
  const val OWN6 = "fd00:c0c4:d25::2"

  /** Tailscale's Android app, the one VPN HomieDNS can name. */
  const val TAILSCALE = "com.tailscale.ipn"

  private val own = setOf(InetAddress.getByName(OWN4), InetAddress.getByName(OWN6))

  /** A tunnel of HomieDNS (this build or another), which may linger a moment after it closed. */
  fun isHomie(link: VpnLink): Boolean = link.addresses.any { it in own }

  /** The VPN networks that belong to other apps. */
  fun others(links: List<VpnLink>): List<VpnLink> = links.filterNot(::isHomie)

  /** Whether HomieDNS waits, resumes, or keeps looking: [other] is a VPN of another app up now, [seen] one was seen since the pause began. */
  fun turn(other: Boolean, seen: Boolean): Turn =
    when {
      other -> Turn.PAUSE
      seen -> Turn.RESUME
      else -> Turn.WAIT
    }

  /** An address in fd7a:115c:a1e0::/48, the range Tailscale gives every device of a tailnet. */
  fun tailnet(link: VpnLink): Boolean =
    link.addresses.any { a ->
      a is Inet6Address && a.address.let { it[0] == 0xfd.toByte() && it[1] == 0x7a.toByte() && it[2] == 0x11.toByte() && it[3] == 0x5c.toByte() && it[4] == 0xa1.toByte() && it[5] == 0xe0.toByte() }
    }

  /**
   * The name of the app whose VPN [link] is, or null when it cannot be told for sure.
   * [tailscale] is the label of the installed Tailscale app, or null when it is not installed.
   *
   * Only Tailscale is named: installed, and the VPN has an address in its own range. On recent
   * Android versions an app's VPN service is visible to others only when it is exported, so "the
   * only VPN app installed" is not something HomieDNS can know.
   */
  fun name(link: VpnLink, tailscale: String?): String? = tailscale?.takeIf { it.isNotBlank() && tailnet(link) }
}
