package casa.nerds.homie.config

import casa.nerds.homie.dns.DnsMessage
import casa.nerds.homie.dns.HttpsUpstream
import casa.nerds.homie.dns.Net
import casa.nerds.homie.dns.TlsUpstream
import casa.nerds.homie.dns.UdpUpstream
import casa.nerds.homie.dns.Upstream
import java.net.Inet4Address
import java.net.Inet6Address
import java.net.InetAddress
import java.net.InetSocketAddress
import java.net.URL

/** Where queries go for a [Choice] on the current network, and how to say it on screen. */
sealed interface Plan {
  val label: String

  data class Plain(val servers: List<InetAddress>, override val label: String) : Plan

  data class Tls(val host: String, val addresses: List<InetAddress>?, override val label: String) : Plan

  data class Https(val url: String, override val label: String) : Plan

  data class Unavailable(override val label: String) : Plan

  /** Whether it forwards to an address of the local network, as far as the plan knows the addresses. */
  val local: Boolean
    get() =
      when (this) {
        is Plain -> servers.any(Addresses::isLocal)
        is Tls -> addresses.orEmpty().any(Addresses::isLocal)
        is Https, is Unavailable -> false
      }

  fun upstream(net: Net): Upstream? =
    when (this) {
      is Plain -> UdpUpstream(servers.map { InetSocketAddress(it, 53) }, net)
      is Tls -> TlsUpstream(host, addresses, net)
      is Https -> HttpsUpstream(URL(url), net)
      is Unavailable -> null
    }
}

/** A DNS server the network offered, and whether the current choice uses it. */
data class Detected(val address: String, val used: Boolean, val why: String)

object Planner {
  fun plan(config: Choice, detected: List<InetAddress>): Plan =
    when (config.mode) {
      Mode.ROUTER -> {
        val servers = routerServers(config, detected)
        when {
          servers.isNotEmpty() -> Plan.Plain(servers, (if (config.ipv4Only) "Router · " else "Network's DNS · ") + servers.joinToString(", ") { show(it) })
          detected.isEmpty() -> Plan.Unavailable("No DNS server found on this network")
          else -> Plan.Unavailable("No IPv4 DNS server found on this network")
        }
      }
      Mode.PRESET -> {
        val p = Presets.byId(config.preset) ?: Presets.all.first()
        val ips = p.ipv4.map { InetAddress.getByName(it) }
        when (config.protocol) {
          Protocol.PLAIN -> Plan.Plain(ips, "${p.name} · ${p.ipv4.first()}")
          Protocol.TLS -> Plan.Tls(p.tlsHost, ips, "${p.name} · TLS")
          Protocol.HTTPS -> Plan.Https(p.httpsUrl, "${p.name} · HTTPS")
        }
      }
      Mode.CUSTOM_IP ->
        Addresses.literal(config.customIp)?.let { Plan.Plain(listOf(it), "Custom · ${config.customIp}") }
          ?: Plan.Unavailable("No custom address set")
      Mode.CUSTOM_TLS ->
        if (Addresses.isHostname(config.customTls)) Plan.Tls(config.customTls, null, "TLS · ${config.customTls}")
        else Plan.Unavailable("No DNS-over-TLS server set")
      Mode.CUSTOM_HTTPS ->
        if (Addresses.isHttpsUrl(config.customHttps)) Plan.Https(config.customHttps, "HTTPS · ${hostOf(config.customHttps)}")
        else Plan.Unavailable("No DNS-over-HTTPS address set")
    }

  /**
   * Whether [config] forwards to the local network where the network offers [detected]: a router's
   * own servers nearly always are there (and are taken to be, before the network is known), a typed
   * address may be. The addresses behind a hostname are not known here.
   */
  fun wantsLocal(config: Choice, detected: List<InetAddress>): Boolean =
    when (config.mode) {
      Mode.ROUTER -> detected.isEmpty() || plan(config, detected).local
      Mode.CUSTOM_IP -> plan(config, detected).local
      Mode.PRESET, Mode.CUSTOM_TLS, Mode.CUSTOM_HTTPS -> false
    }

  /** Every server the network offered, marked used or not by the current choice. */
  fun annotate(config: Choice, detected: List<InetAddress>): List<Detected> {
    val used = if (config.mode == Mode.ROUTER) routerServers(config, detected).toSet() else emptySet()
    return detected.map { a ->
      val why =
        when {
          a in used -> "In use"
          config.mode != Mode.ROUTER -> "Not used"
          config.ipv4Only && a !is Inet4Address -> "Ignored · IPv6"
          else -> "Not used"
        }
      Detected(show(a), a in used, why)
    }
  }

  private fun routerServers(config: Choice, detected: List<InetAddress>) =
    detected.filter { !config.ipv4Only || it is Inet4Address }.distinct()

  /** An address as people write it: no leading slash, no zone index. */
  fun show(a: InetAddress): String = if (a is Inet6Address) DnsMessage.ipv6Text(a.address, 0) else a.hostAddress.orEmpty()

  private fun hostOf(url: String) = runCatching { java.net.URI(url).host }.getOrNull() ?: url
}
