package casa.nerds.homie.config

import java.net.InetAddress

enum class Mode { ROUTER, PRESET, CUSTOM_IP, CUSTOM_TLS, CUSTOM_HTTPS }

enum class Protocol(val title: String, val detail: String) {
  PLAIN("Standard", "Port 53, fastest, not encrypted"),
  TLS("DNS-over-TLS", "Port 853, encrypted"),
  HTTPS("DNS-over-HTTPS", "Port 443, encrypted, looks like web traffic"),
}

/**
 * One DNS choice. Every mode keeps its own value, so going back to a custom address after
 * trying a preset finds it again.
 */
data class Choice(
  val mode: Mode = Mode.ROUTER,
  /** In router mode: use only the IPv4 servers the network hands out (DHCP), ignore IPv6 ones. */
  val ipv4Only: Boolean = true,
  val preset: String = Presets.all.first().id,
  val protocol: Protocol = Protocol.PLAIN,
  val customIp: String = "",
  val customTls: String = "",
  val customHttps: String = "",
) {
  /** Router, all servers: what the device does without the app. */
  val leavesAsIs: Boolean
    get() = mode == Mode.ROUTER && !ipv4Only

  internal fun cells(): List<String> =
    listOf(mode.name, ipv4Only.toString(), preset, protocol.name, customIp, customTls, customHttps)

  companion object {
    /** The choice for networks without one of their own: leave their DNS as is. */
    val AS_IS = Choice(mode = Mode.ROUTER, ipv4Only = false)

    internal fun of(cells: List<String>, fallback: Choice): Choice {
      if (cells.size < 7) return fallback
      val d = Choice()
      return Choice(
        mode = Mode.entries.firstOrNull { it.name == cells[0] } ?: d.mode,
        ipv4Only = cells[1].toBooleanStrictOrNull() ?: d.ipv4Only,
        preset = cells[2].takeIf { Presets.byId(it) != null } ?: d.preset,
        protocol = Protocol.entries.firstOrNull { it.name == cells[3] } ?: d.protocol,
        customIp = cells[4],
        customTls = cells[5],
        customHttps = cells[6],
      )
    }
  }
}

/** How a saved network is recognized. */
enum class MatchKind {
  /** By Wi-Fi name; Android shows it only to apps allowed to use the location. */
  WIFI,
  /** By the address of the network's router (its default IPv4 gateway). */
  ROUTER,
  /** Any wired network. */
  ETHERNET,
}

/** What the app knows about the network the device is on. */
data class NetworkInfo(
  val wifi: Boolean = false,
  val ethernet: Boolean = false,
  /** Wi-Fi name, or null when Android hides it. */
  val ssid: String? = null,
  /** IPv4 default gateway, as text. */
  val router: String? = null,
  val dns: List<InetAddress> = emptyList(),
) {
  /** The way to recognize this network that reads best: Wi-Fi name, else wired, else router. */
  fun key(): Pair<MatchKind, String>? =
    when {
      ssid != null -> MatchKind.WIFI to ssid
      ethernet -> MatchKind.ETHERNET to ""
      router != null -> MatchKind.ROUTER to router
      else -> null
    }

  fun matches(rule: NetworkRule): Boolean =
    when (rule.kind) {
      MatchKind.WIFI -> ssid != null && ssid == rule.value
      MatchKind.ROUTER -> router != null && router == rule.value
      MatchKind.ETHERNET -> ethernet
    }
}

/** A network with its own DNS choice. */
data class NetworkRule(val kind: MatchKind, val value: String, val choice: Choice) {
  val label: String
    get() =
      when (kind) {
        MatchKind.WIFI -> "Wi-Fi $value"
        MatchKind.ROUTER -> "Network with router $value"
        MatchKind.ETHERNET -> "Ethernet"
      }
}

/** What the user chose: on or off, a DNS choice per saved network, and one for all other networks. */
data class Config(
  val enabled: Boolean = false,
  val rules: List<NetworkRule> = emptyList(),
  val other: Choice = Choice.AS_IS,
) {
  /** The first saved network this one matches, in the order they were saved. */
  fun ruleFor(info: NetworkInfo?): NetworkRule? = info?.let { i -> rules.firstOrNull { i.matches(it) } }

  fun choiceFor(info: NetworkInfo?): Choice = ruleFor(info)?.choice ?: other

  /** Sets the choice for the current network: its saved entry, or a new one keyed the best way. */
  fun withChoiceFor(info: NetworkInfo, choice: Choice): Config {
    val rule = ruleFor(info)
    if (rule != null) return copy(rules = rules.map { if (it == rule) it.copy(choice = choice) else it })
    val (kind, value) = info.key() ?: return copy(other = choice)
    return copy(rules = rules + NetworkRule(kind, value, choice))
  }

  fun withChoiceAt(index: Int, choice: Choice): Config =
    copy(rules = rules.mapIndexed { i, r -> if (i == index) r.copy(choice = choice) else r })

  fun without(index: Int): Config = copy(rules = rules.filterIndexed { i, _ -> i != index })

  fun encode(): String =
    buildString {
      line("enabled", listOf(enabled.toString()))
      line("other", other.cells())
      for (r in rules) line("rule", listOf(r.kind.name, r.value) + r.choice.cells())
    }

  private fun StringBuilder.line(key: String, cells: List<String>) {
    // Values come from validated input or the system; a tab or line break would split them.
    append(key).append('=').append(cells.joinToString("\t") { it.replace('\t', ' ').replace('\n', ' ') }).append('\n')
  }

  companion object {
    /** Reads [encode]'s output; a missing or broken value falls back to the default. */
    fun decode(text: String): Config {
      var enabled = false
      var other = Choice.AS_IS
      val rules = mutableListOf<NetworkRule>()
      for (line in text.lineSequence()) {
        val eq = line.indexOf('=')
        if (eq <= 0) continue
        val cells = line.substring(eq + 1).split('\t')
        when (line.substring(0, eq)) {
          "enabled" -> enabled = cells[0].toBooleanStrictOrNull() ?: false
          "other" -> other = Choice.of(cells, Choice.AS_IS)
          "rule" -> {
            val kind = MatchKind.entries.firstOrNull { it.name == cells[0] } ?: continue
            if (cells.size < 9) continue
            rules += NetworkRule(kind, cells[1], Choice.of(cells.drop(2), Choice()))
          }
        }
      }
      return Config(enabled, rules, other)
    }
  }
}
