package casa.nerds.homie.config

enum class Mode { ROUTER, PRESET, CUSTOM_IP, CUSTOM_TLS, CUSTOM_HTTPS }

enum class Protocol(val title: String, val detail: String) {
  PLAIN("Standard", "Port 53, fastest, not encrypted"),
  TLS("DNS-over-TLS", "Port 853, encrypted"),
  HTTPS("DNS-over-HTTPS", "Port 443, encrypted, looks like web traffic"),
}

/**
 * What the user chose. Every mode keeps its own value, so going back to a custom address after
 * trying a preset finds it again.
 */
data class Config(
  val enabled: Boolean = false,
  val mode: Mode = Mode.ROUTER,
  /** In router mode: use only the IPv4 servers the network hands out (DHCP), ignore IPv6 ones. */
  val ipv4Only: Boolean = true,
  val preset: String = Presets.all.first().id,
  val protocol: Protocol = Protocol.PLAIN,
  val customIp: String = "",
  val customTls: String = "",
  val customHttps: String = "",
) {
  fun encode(): String =
    buildString {
      line("enabled", enabled.toString())
      line("mode", mode.name)
      line("ipv4Only", ipv4Only.toString())
      line("preset", preset)
      line("protocol", protocol.name)
      line("customIp", customIp)
      line("customTls", customTls)
      line("customHttps", customHttps)
    }

  private fun StringBuilder.line(key: String, value: String) {
    // Values come from validated input; a line break would split the entry.
    append(key).append('=').append(value.replace('\n', ' ')).append('\n')
  }

  companion object {
    /** Reads [encode]'s output; a missing or unknown value falls back to the default. */
    fun decode(text: String): Config {
      val map =
        text.lineSequence()
          .mapNotNull { line -> line.indexOf('=').takeIf { it > 0 }?.let { line.substring(0, it) to line.substring(it + 1) } }
          .toMap()
      val d = Config()
      return Config(
        enabled = map["enabled"]?.toBooleanStrictOrNull() ?: d.enabled,
        mode = map["mode"]?.let { v -> Mode.entries.firstOrNull { it.name == v } } ?: d.mode,
        ipv4Only = map["ipv4Only"]?.toBooleanStrictOrNull() ?: d.ipv4Only,
        preset = map["preset"]?.takeIf { Presets.byId(it) != null } ?: d.preset,
        protocol = map["protocol"]?.let { v -> Protocol.entries.firstOrNull { it.name == v } } ?: d.protocol,
        customIp = map["customIp"] ?: d.customIp,
        customTls = map["customTls"] ?: d.customTls,
        customHttps = map["customHttps"] ?: d.customHttps,
      )
    }
  }
}
