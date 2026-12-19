package casa.nerds.homie.net

import android.content.Context
import android.net.ConnectivityManager
import android.net.LinkProperties
import android.net.Network
import android.net.NetworkCapabilities
import android.net.NetworkRequest
import android.net.wifi.WifiInfo
import android.net.wifi.WifiManager
import android.os.Build
import android.os.Handler
import casa.nerds.homie.config.NetworkInfo
import casa.nerds.homie.config.Planner
import casa.nerds.homie.dns.quietly
import java.net.Inet4Address

/** The physical network the device is on: what the app knows of it, and the handle to bind sockets. */
data class Underlying(val network: Network, val kind: String, val info: NetworkInfo) {
  val dns
    get() = info.dns

  /** How the screen names it: the Wi-Fi name when known. */
  val name: String
    get() = info.ssid?.let { "$kind $it" } ?: kind
}

/**
 * Follows the non-VPN networks and reports the best one: Ethernet before Wi-Fi before the rest,
 * validated ones first. Reading these networks, not the default one, keeps working while the
 * tunnel is up and is itself the default network.
 */
class NetworkWatcher(
  private val context: Context,
  private val handler: Handler,
  /** Whether to read the Wi-Fi name at all (the user's choice); restart() after it changes. */
  private val useNames: () -> Boolean = { true },
  private val onChange: (Underlying?) -> Unit,
) {
  private val cm = context.getSystemService(ConnectivityManager::class.java)
  private val caps = HashMap<Network, NetworkCapabilities>()
  private val links = HashMap<Network, LinkProperties>()
  private var last: Underlying? = null
  private var registered = false

  // Android shows the Wi-Fi name in the capabilities only to callbacks that ask for location
  // info (API 31+), and only when the app may use the location.
  private val callback =
    object :
      ConnectivityManager.NetworkCallback(if (Build.VERSION.SDK_INT >= 31) FLAG_INCLUDE_LOCATION_INFO else 0) {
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
    // The first callbacks come a moment later; until then a VPN that just started would have no
    // DNS server and fail the queries apps send right away. Read the networks there are now.
    @Suppress("DEPRECATION")
    for (n in cm.allNetworks) {
      val c = cm.getNetworkCapabilities(n) ?: continue
      val lp = cm.getLinkProperties(n) ?: continue
      if (c.hasTransport(NetworkCapabilities.TRANSPORT_VPN) || !c.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)) continue
      caps.putIfAbsent(n, c)
      links.putIfAbsent(n, lp)
    }
    publish()
  }

  fun stop() {
    if (!registered) return
    quietly { cm.unregisterNetworkCallback(callback) }
    registered = false
    caps.clear()
    links.clear()
    last = null
  }

  /** Registers again, to see what a permission granted since then reveals (the Wi-Fi name). */
  fun restart() {
    stop()
    start()
  }

  private fun publish() {
    val best =
      caps.entries
        .filter { (n, c) -> links.containsKey(n) && !c.hasTransport(NetworkCapabilities.TRANSPORT_VPN) }
        .maxByOrNull { (_, c) -> score(c) }
    val next = best?.let { (n, c) -> Underlying(n, kind(c), info(c, links[n]!!)) }
    if (next != last) {
      last = next
      onChange(next)
    }
  }

  private fun info(c: NetworkCapabilities, lp: LinkProperties): NetworkInfo {
    val wifi = c.hasTransport(NetworkCapabilities.TRANSPORT_WIFI)
    val router =
      lp.routes.firstOrNull { it.isDefaultRoute && it.gateway is Inet4Address }?.gateway?.let { Planner.show(it) }
    return NetworkInfo(
      wifi = wifi,
      ethernet = c.hasTransport(NetworkCapabilities.TRANSPORT_ETHERNET),
      ssid = if (wifi && useNames()) ssid(c) else null,
      router = router,
      dns = lp.dnsServers.toList(),
    )
  }

  @Suppress("DEPRECATION")
  private fun ssid(c: NetworkCapabilities): String? {
    val raw =
      if (Build.VERSION.SDK_INT >= 31) (c.transportInfo as? WifiInfo)?.ssid
      else context.applicationContext.getSystemService(WifiManager::class.java)?.connectionInfo?.ssid
    // Without the permission Android answers "<unknown ssid>"; a known name comes in quotes.
    return raw?.takeIf { it.startsWith("\"") && it.endsWith("\"") && it.length > 2 }?.substring(1, raw.length - 1)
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
