package casa.nerds.homie.ui

import casa.nerds.homie.config.Config
import casa.nerds.homie.config.Mode
import casa.nerds.homie.config.Presets
import casa.nerds.homie.config.Protocol

/** How a choice reads on screen. */
object Labels {
  fun choice(c: Config): String =
    when (c.mode) {
      Mode.ROUTER -> if (c.ipv4Only) "Router, IPv4 only" else "Router, all servers"
      Mode.PRESET -> {
        val p = Presets.byId(c.preset)?.name ?: c.preset
        if (c.protocol == Protocol.PLAIN) p else "$p, ${c.protocol.title}"
      }
      Mode.CUSTOM_IP -> c.customIp.ifEmpty { "Custom address" }
      Mode.CUSTOM_TLS -> "TLS: ${c.customTls}"
      Mode.CUSTOM_HTTPS -> "HTTPS: ${c.customHttps.removePrefix("https://")}"
    }

  fun count(n: Int, one: String, many: String = one + "s") = if (n == 1) "1 $one" else "$n $many"
}
