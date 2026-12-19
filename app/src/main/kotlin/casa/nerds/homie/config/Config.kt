package casa.nerds.homie.config

import java.net.InetAddress

enum class Mode { ROUTER, PRESET, CUSTOM_IP, CUSTOM_TLS, CUSTOM_HTTPS }

enum class Protocol(val title: String, val detail: String) {
  PLAIN("Standard", "Port 53 · Not encrypted"),
  TLS("DNS-over-TLS", "Port 853 · Encrypted"),
  HTTPS("DNS-over-HTTPS", "Port 443 · Encrypted"),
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
  internal fun cells(): List<String> =
    listOf(mode.name, ipv4Only.toString(), preset, protocol.name, customIp, customTls, customHttps)

  companion object {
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

  companion object {
    /**
     * [raw] as a value to recognize a network by [kind], trimmed, or null when it cannot be one:
     * a Wi-Fi name is 1 to 32 bytes without control characters, a router an IPv4 address.
     */
    fun valueOf(kind: MatchKind, raw: String): String? {
      val v = raw.trim()
      return when (kind) {
        MatchKind.WIFI -> v.takeIf { it.isNotEmpty() && it.toByteArray().size <= 32 && it.none(Char::isISOControl) }
        MatchKind.ROUTER -> v.takeIf { Addresses.isIpv4(it) }
        MatchKind.ETHERNET -> ""
      }
    }
  }
}

/** Why HomieDNS is off although the user had turned it on. */
enum class Halt {
  /** The user turned it off, or never turned it on. */
  NONE,

  /** It had no VPN consent when it started. */
  NO_CONSENT,

  /** Android took the tunnel away: another VPN started, or this one was turned off in the system settings. */
  REVOKED,
}

/**
 * What the user chose: on or off, the DNS choice for every network, and the networks saved with
 * a choice of their own.
 */
data class Config(
  val enabled: Boolean = false,
  val rules: List<NetworkRule> = emptyList(),
  /** Every network without an entry of its own; with no saved network, simply everywhere. */
  val other: Choice = Choice(),
  /** Set by the VPN process when it turns itself off; the next press of the switch clears it. */
  val halt: Halt = Halt.NONE,
  /** Recognize Wi-Fi networks by name when Android allows it; off, they are told apart by their router. */
  val wifiNames: Boolean = true,
) {
  /** The first saved network this one matches, in the order they were saved. */
  fun ruleFor(info: NetworkInfo?): NetworkRule? = info?.let { i -> rules.firstOrNull { i.matches(it) } }

  fun choiceFor(info: NetworkInfo?): Choice = ruleFor(info)?.choice ?: other

  /** Sets the choice that applies on the current network: its saved entry if it has one, else the common one. */
  fun withChoiceFor(info: NetworkInfo?, choice: Choice): Config {
    val rule = ruleFor(info) ?: return copy(other = choice)
    return copy(rules = rules.map { if (it == rule) it.copy(choice = choice) else it })
  }

  /** Saves the current network with a choice of its own, starting from the one it uses now. */
  fun withOwnEntry(info: NetworkInfo): Config {
    if (ruleFor(info) != null) return this
    val (kind, value) = info.key() ?: return this
    return copy(rules = rules + NetworkRule(kind, value, choiceFor(info)))
  }

  /** The place in the list of the network recognized by [kind] and [value], or -1. Any Ethernet rule is the wired one. */
  fun indexOf(kind: MatchKind, value: String): Int =
    rules.indexOfFirst { it.kind == kind && (kind == MatchKind.ETHERNET || it.value == value) }

  /** Saves a network the device need not be on, with [choice]; a network already saved keeps its own. */
  fun withRule(kind: MatchKind, value: String, choice: Choice): Config {
    if (indexOf(kind, value) >= 0) return this
    return copy(rules = rules + NetworkRule(kind, value, choice))
  }

  /** What to offer when adding a network by [kind]: the current network's Wi-Fi name or router, unless saved that way. */
  fun suggestion(info: NetworkInfo?, kind: MatchKind): String? {
    val v =
      when (kind) {
        MatchKind.WIFI -> info?.ssid
        MatchKind.ROUTER -> info?.router
        MatchKind.ETHERNET -> null
      }
    return v?.takeIf { indexOf(kind, it) < 0 }
  }

  fun withChoiceAt(index: Int, choice: Choice): Config =
    copy(rules = rules.mapIndexed { i, r -> if (i == index) r.copy(choice = choice) else r })

  fun without(index: Int): Config = copy(rules = rules.filterIndexed { i, _ -> i != index })

  fun encode(): String =
    buildString {
      line("enabled", listOf(enabled.toString()))
      if (halt != Halt.NONE) line("halt", listOf(halt.name))
      line("wifiNames", listOf(wifiNames.toString()))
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
      var halt = Halt.NONE
      var wifiNames = true
      var other = Choice()
      val rules = mutableListOf<NetworkRule>()
      // The first versions saved one choice as flat keys; it becomes the entry for all networks.
      val legacy = mutableMapOf<String, String>()
      for (line in text.lineSequence()) {
        val eq = line.indexOf('=')
        if (eq <= 0) continue
        val cells = line.substring(eq + 1).split('\t')
        when (val key = line.substring(0, eq)) {
          in LEGACY_KEYS -> legacy[key] = line.substring(eq + 1)
          "enabled" -> enabled = cells[0].toBooleanStrictOrNull() ?: false
          "halt" -> halt = Halt.entries.firstOrNull { it.name == cells[0] } ?: Halt.NONE
          "wifiNames" -> wifiNames = cells[0].toBooleanStrictOrNull() ?: true
          "other" -> other = Choice.of(cells, Choice())
          "rule" -> {
            val kind = MatchKind.entries.firstOrNull { it.name == cells[0] } ?: continue
            if (cells.size < 9) continue
            rules += NetworkRule(kind, cells[1], Choice.of(cells.drop(2), Choice()))
          }
        }
      }
      if ("mode" in legacy && !text.contains("\nother=") && !text.startsWith("other=")) {
        other = Choice.of(LEGACY_KEYS.map { legacy[it].orEmpty() }, Choice())
      }
      return Config(enabled, rules, other, halt, wifiNames)
    }

    private val LEGACY_KEYS = listOf("mode", "ipv4Only", "preset", "protocol", "customIp", "customTls", "customHttps")
  }
}
