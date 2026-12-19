package casa.nerds.homie.net

import android.content.Context
import android.content.pm.PackageManager
import android.net.ConnectivityManager
import android.net.LinkProperties
import android.net.Network
import android.net.NetworkCapabilities
import android.net.NetworkRequest
import android.net.VpnService
import android.os.Handler
import casa.nerds.homie.dns.quietly
import casa.nerds.homie.slot.OtherVpn
import casa.nerds.homie.slot.VpnLink

/**
 * Other apps' VPNs, as far as Android shows them. Every network is listed, so a VPN that leaves
 * HomieDNS out of its routes shows here too; callbacks only come for the VPNs HomieDNS is routed
 * into ([Watcher]).
 *
 * Calling [VpnService.prepare] while another app's VPN is up takes the slot from it, when the
 * user consented to HomieDNS before: ask [other] first.
 */
object Vpns {
  /** Another app's VPN up now, or null. */
  fun other(context: Context): VpnLink? = OtherVpn.others(links(context)).firstOrNull()

  @Suppress("DEPRECATION")
  private fun links(context: Context): List<VpnLink> {
    val cm = context.getSystemService(ConnectivityManager::class.java) ?: return emptyList()
    return cm.allNetworks.mapNotNull { n ->
      val c = cm.getNetworkCapabilities(n) ?: return@mapNotNull null
      if (!c.hasTransport(NetworkCapabilities.TRANSPORT_VPN)) return@mapNotNull null
      VpnLink(cm.getLinkProperties(n)?.linkAddresses?.map { it.address }.orEmpty())
    }
  }

  /** The name of the app whose VPN [link] is, when it can be told; see [OtherVpn.name]. */
  fun name(context: Context, link: VpnLink): String? = OtherVpn.name(link, label(context, OtherVpn.TAILSCALE))

  /** The label of an installed app the manifest's queries make visible, or null. */
  private fun label(context: Context, pkg: String): String? =
    try {
      val pm = context.packageManager
      pm.getApplicationLabel(pm.getApplicationInfo(pkg, 0)).toString()
    } catch (_: PackageManager.NameNotFoundException) {
      null
    }

  /** Calls [onChange] on [handler] whenever a VPN network that HomieDNS is routed into comes, changes or goes. */
  class Watcher(context: Context, private val handler: Handler, private val onChange: () -> Unit) {
    private val cm = context.getSystemService(ConnectivityManager::class.java)
    private var registered = false

    private val callback =
      object : ConnectivityManager.NetworkCallback() {
        override fun onAvailable(network: Network) = onChange()

        override fun onLost(network: Network) = onChange()

        override fun onLinkPropertiesChanged(network: Network, lp: LinkProperties) = onChange()
      }

    fun start() {
      if (registered) return
      val request =
        NetworkRequest.Builder()
          .addTransportType(NetworkCapabilities.TRANSPORT_VPN)
          .removeCapability(NetworkCapabilities.NET_CAPABILITY_NOT_VPN)
          .removeCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
          .removeCapability(NetworkCapabilities.NET_CAPABILITY_NOT_RESTRICTED)
          .removeCapability(NetworkCapabilities.NET_CAPABILITY_TRUSTED)
          .build()
      cm.registerNetworkCallback(request, callback, handler)
      registered = true
    }

    fun stop() {
      if (!registered) return
      quietly { cm.unregisterNetworkCallback(callback) }
      registered = false
    }
  }
}
