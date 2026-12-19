package casa.nerds.homie.ui

import casa.nerds.homie.config.Choice
import casa.nerds.homie.config.Detected
import casa.nerds.homie.config.Mode
import casa.nerds.homie.config.Presets
import casa.nerds.homie.config.Protocol
import casa.nerds.homie.dns.Block
import casa.nerds.homie.update.UpdateState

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
      Phase.OFF, Phase.DECLINED, Phase.NO_CONSENT, Phase.REVOKED -> "Off"
    }

  /**
   * The sentence under the switch. On, it introduces the destination and speaks of the system's
   * DNS only: an app that resolves names itself, over its own HTTPS, does not go through it.
   * [message] is the VPN process's reason when the choice gives no server.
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
      Phase.OFFLINE -> "Reconnect to Wi-Fi or Ethernet. DNS forwarding will resume."
      Phase.TROUBLE -> "${message.ifEmpty { "No DNS server to forward to" }}. Choose a different DNS server."
    }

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
}
