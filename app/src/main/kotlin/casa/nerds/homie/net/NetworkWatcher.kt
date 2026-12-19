package casa.nerds.homie.net

import casa.nerds.homie.dns.quietly
import android.content.Context
import android.net.ConnectivityManager
import android.net.LinkProperties
import android.net.Network
import android.net.NetworkCapabilities
import android.net.NetworkRequest
import android.os.Handler
import java.net.InetAddress

/** The physical network the TV is on, and the DNS servers it hands out (DHCP, router advertisements). */
data class Underlying(val network: Network, val kind: String, val dns: List<InetAddress>)

/**
 * Follows the non-VPN networks and reports the best one: Ethernet before Wi-Fi before the rest,
 * validated ones first. Reading these networks, not the default one, keeps working while the
 * tunnel is up and is itself the default network.
 */
class NetworkWatcher(context: Context, private val handler: Handler, private val onChange: (Underlying?) -> Unit) {
  private val cm = context.getSystemService(ConnectivityManager::class.java)
  private val caps = HashMap<Network, NetworkCapabilities>()
  private val links = HashMap<Network, LinkProperties>()
  private var last: Underlying? = null
  private var registered = false

  private val callback =
    object : ConnectivityManager.NetworkCallback() {
      override fun onCapabilitiesChanged(network: Network, nc: NetworkCapabilities) {
        caps[network] = nc
        publish()
      }

      override fun onLinkPropertiesChanged(network: Network, lp: LinkProperties) {
        links[network] = lp
        publish()
      }

      override fun onLost(network: Network) {
        caps.remove(network)
        links.remove(network)
        publish()
      }
    }

  fun start() {
    if (registered) return
    val request =
      NetworkRequest.Builder()
        .addCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
        .addCapability(NetworkCapabilities.NET_CAPABILITY_NOT_VPN)
        .build()
    cm.registerNetworkCallback(request, callback, handler)
    registered = true
  }

  fun stop() {
    if (!registered) return
    quietly { cm.unregisterNetworkCallback(callback) }
    registered = false
    caps.clear()
    links.clear()
    last = null
  }

  private fun publish() {
    val best =
      caps.entries
        .filter { (n, c) -> links.containsKey(n) && !c.hasTransport(NetworkCapabilities.TRANSPORT_VPN) }
        .maxByOrNull { (_, c) -> score(c) }
    val next = best?.let { (n, c) -> Underlying(n, kind(c), links[n]!!.dnsServers.toList()) }
    if (next != last) {
      last = next
      onChange(next)
    }
  }

  private fun score(c: NetworkCapabilities): Int {
    val transport =
      when {
        c.hasTransport(NetworkCapabilities.TRANSPORT_ETHERNET) -> 3
        c.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) -> 2
        c.hasTransport(NetworkCapabilities.TRANSPORT_CELLULAR) -> 1
        else -> 0
      }
    return transport + if (c.hasCapability(NetworkCapabilities.NET_CAPABILITY_VALIDATED)) 10 else 0
  }

  private fun kind(c: NetworkCapabilities) =
    when {
      c.hasTransport(NetworkCapabilities.TRANSPORT_ETHERNET) -> "Ethernet"
      c.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) -> "Wi-Fi"
      c.hasTransport(NetworkCapabilities.TRANSPORT_CELLULAR) -> "Mobile"
      else -> "Network"
    }
}
