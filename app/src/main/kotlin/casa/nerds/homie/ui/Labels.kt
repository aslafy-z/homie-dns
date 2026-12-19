package casa.nerds.homie.ui

import casa.nerds.homie.config.Choice
import casa.nerds.homie.config.Detected
import casa.nerds.homie.config.Mode
import casa.nerds.homie.config.Presets
import casa.nerds.homie.config.Protocol
import casa.nerds.homie.dns.Block
import casa.nerds.homie.update.UpdateState
import java.util.Locale

/** How a choice reads on screen. */
object Labels {
  fun choice(c: Choice): String =
    when (c.mode) {
      Mode.ROUTER -> if (c.ipv4Only) "Router, IPv4 only" else "As the network sets it"
      Mode.PRESET -> {
        val p = Presets.byId(c.preset)?.name ?: c.preset
        if (c.protocol == Protocol.PLAIN) p else "$p, ${c.protocol.title}"
      }
      Mode.CUSTOM_IP -> c.customIp.ifEmpty { "Custom address" }
      Mode.CUSTOM_TLS -> "TLS: ${c.customTls}"
      Mode.CUSTOM_HTTPS -> "HTTPS: ${c.customHttps.removePrefix("https://")}"
    }

  /** The word beside the switch. */
  fun state(p: Phase): String =
    when (p) {
      Phase.ON -> "On"
      Phase.STARTING -> "Starting"
      Phase.OFFLINE -> "No network"
      Phase.TROUBLE, Phase.BLOCKED -> "Needs attention"
      Phase.OFF, Phase.DECLINED, Phase.NO_CONSENT, Phase.REVOKED, Phase.PAUSED -> "Off"
    }

  /**
   * The sentence under the switch. On, it introduces the destination and speaks of the system's
   * DNS only: an app that resolves names itself, over its own HTTPS, does not go through it.
   * [message] is the VPN process's reason when the choice gives no server, or the app whose VPN
   * runs while paused (empty when unknown).
   */
  fun explain(p: Phase, device: String, message: String, block: Block = Block.NONE): String =
    when (p) {
      Phase.BLOCKED ->
        "Android is blocking HomieDNS's network access. " +
          if (block == Block.LOCAL_NETWORK) "Allow access to the local network, where this DNS server is." else "Allow it to run and use data in the background."

      Phase.ON -> "This $device's system DNS goes to"
      Phase.STARTING -> "Setting up DNS forwarding."
      Phase.OFF -> "This $device uses the DNS servers provided by its network."
      Phase.DECLINED -> "VPN permission was declined. Turn on to try again."
      Phase.NO_CONSENT -> "HomieDNS no longer has the VPN permission. Turn on to allow it again."
      Phase.REVOKED -> "Android or another VPN turned HomieDNS off."
      Phase.PAUSED -> "${message.ifEmpty { "Another app" }} is using the VPN. Android runs one VPN at a time, so HomieDNS waits until it stops."
      Phase.OFFLINE -> "Reconnect to Wi-Fi or Ethernet. DNS forwarding will resume."
      Phase.TROUBLE -> "${message.ifEmpty { "No DNS server to forward to" }}. Choose a different DNS server."
    }

  /** The button under the paused warning: it takes the VPN slot from the other app on purpose. */
  const val TAKE = "Use HomieDNS instead"

  /** The button under the warning that Android blocks the forwarder: what it opens. */
  fun fix(block: Block): String = if (block == Block.LOCAL_NETWORK) "Allow local network" else "Open Android settings"

  /**
   * Where queries go, for the home screen: a short one stays whole; a longer one gives its name,
   * then the rest for a second, smaller line (several addresses, a long hostname).
   */
  fun destination(upstream: String): Pair<String, String> {
    val cut = upstream.indexOf(" · ")
    return if (upstream.length <= 22 || cut < 0) upstream to "" else upstream.substring(0, cut) to upstream.substring(cut + 3)
  }

  /**
   * What the choice does with a DNS server the network offers. [forwarding] is the tunnel being
   * up with this choice applied; otherwise a server it would use is only "Selected".
   */
  fun offered(d: Detected, forwarding: Boolean): String = if (d.used && !forwarding) "Selected" else d.why

  /** The update row: what the updater knows and what a press does. */
  fun update(state: UpdateState, available: Boolean, installed: String, lastCheck: Long, now: Long): String =
    when {
      !available -> "Version $installed · this build does not update itself"
      state is UpdateState.Checking -> "Checking for a new version"
      state is UpdateState.Available -> "Version ${state.release.versionName} available · press to download"
      state is UpdateState.Downloading -> "Downloading ${state.release.versionName} · ${(state.progress * 100).toInt()} %"
      state is UpdateState.Ready -> "Version ${state.release.versionName} ready · press to install"
      state is UpdateState.Installing -> "Installing ${state.release.versionName}"
      lastCheck == 0L -> "Version $installed · press to check"
      else -> "Version $installed · up to date, checked ${ago(now - lastCheck)}"
    }

  fun ago(ms: Long): String {
    val min = ms / 60_000
    return when {
      min < 1 -> "just now"
      min < 60 -> "$min min ago"
      min < 48 * 60 -> "${min / 60} h ago"
      else -> "${min / 1440} days ago"
    }
  }

  fun count(n: Int, one: String, many: String = one + "s") = if (n == 1) "1 $one" else "$n $many"

  /**
   * A lookup's result in a word or two, for a closed row: "Timeout" for "failed: Poll timed out",
   * the errno of a socket the system refused or could not open ("EPERM"), a short reason as it
   * is, else "Failed". What the server said ("2 answers", "NXDOMAIN", "SERVFAIL") stays whole.
   * The open row shows the whole text.
   */
  fun outcome(outcome: String): String {
    if (!outcome.startsWith(FAILED)) return outcome
    val why = outcome.removePrefix(FAILED)
    val errno = why.split(' ', ':', '(', ')').firstOrNull { it.length >= 4 && it[0] == 'E' && it.all { c -> c in 'A'..'Z' } }
    return when {
      errno == "ETIMEDOUT" -> "Timeout"
      errno != null -> errno
      why.contains("timed out", ignoreCase = true) || why.contains("timeout", ignoreCase = true) -> "Timeout"
      why.isNotEmpty() && why.length <= 10 -> why.replaceFirstChar { it.uppercase() }
      else -> "Failed"
    }
  }

  /** How long a lookup took: "4 ms", "2,000 ms". */
  fun millis(ms: Int): String = String.format(Locale.US, "%,d ms", ms)

  /**
   * A count on a line of counters: every digit up to 9,999, then rounded down ("12.3k", "450k",
   * "1.2M"), so a line keeps its width after months of queries.
   */
  fun compact(n: Long): String {
    fun tenths(n: Long, unit: Long, suffix: String): String {
      val t = n / (unit / 10)
      return if (t % 10 == 0L) "${t / 10}$suffix" else "${t / 10}.${t % 10}$suffix"
    }
    return when {
      n < 10_000 -> String.format(Locale.US, "%,d", n)
      n < 100_000 -> tenths(n, 1_000, "k")
      n < 1_000_000 -> "${n / 1_000}k"
      n < 100_000_000 -> tenths(n, 1_000_000, "M")
      else -> String.format(Locale.US, "%,dM", n / 1_000_000)
    }
  }

  /**
   * A hostname or an address that may take several lines: it then breaks after a dot or a colon
   * (an invisible break point follows each) before it breaks inside a label.
   */
  fun wrapping(name: String): String = name.replace(".", ".\u200B").replace(":", ":\u200B")

  private const val FAILED = "failed: "
}
