package casa.nerds.homie.ui

import casa.nerds.homie.config.Choice
import casa.nerds.homie.config.Mode
import casa.nerds.homie.config.Presets
import casa.nerds.homie.config.Protocol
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
