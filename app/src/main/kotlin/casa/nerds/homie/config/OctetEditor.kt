package casa.nerds.homie.config

/**
 * An IPv4 address typed with a TV remote: Up and Down change the focused part, Left and Right
 * move between parts, and the digit keys type a part, moving on once it cannot grow further.
 */
data class OctetEditor(
  val octets: List<Int> = listOf(192, 168, 1, 1),
  val focus: Int = 0,
  /** Digits typed into the focused part since it got focus; empty when Up/Down set it. */
  val typed: String = "",
) {
  val text: String
    get() = octets.joinToString(".")

  fun step(delta: Int): OctetEditor {
    val v = Math.floorMod(octets[focus] + delta, 256)
    return copy(octets = octets.set(focus, v), typed = "")
  }

  /**
   * One step of a held Up or Down key, by [size] (1 or 5). A step of 5 lands on a multiple of 5
   * (17 goes up to 20, down to 15), so round values are easy to stop on.
   */
  fun hold(up: Boolean, size: Int): OctetEditor {
    if (size == 1) return step(if (up) 1 else -1)
    val v = octets[focus]
    val next = if (up) (v / size + 1) * size else ((v + size - 1) / size - 1) * size
    val wrapped = if (next > 255) 0 else if (next < 0) 255 else next
    return copy(octets = octets.set(focus, wrapped), typed = "")
  }

  fun move(delta: Int): OctetEditor = copy(focus = (focus + delta).coerceIn(0, 3), typed = "")

  fun digit(d: Int): OctetEditor {
    require(d in 0..9)
    val next = typed + d
    val value = next.toInt()
    if (value > 255) {
      // Too big for this part: the digit starts the next one.
      if (focus == 3) return this
      return copy(focus = focus + 1, typed = "").digit(d)
    }
    val updated = copy(octets = octets.set(focus, value), typed = next)
    // Full once a third digit, or any further digit, would pass 255; "0" never grows either.
    val full = next.length == 3 || value * 10 > 255 || next == "0"
    return if (full && focus < 3) updated.copy(focus = focus + 1, typed = "") else updated
  }

  companion object {
    /**
     * How far one key event moves while Up or Down is held: 0 to skip it, else the step size.
     * Remotes repeat a held key 20 to 30 times a second, far too fast to stop on a value, so
     * steps are paced: one at a time, 8 per second for the first 1.5 s, then by 5 at the same pace.
     */
    fun holdStep(heldMs: Long, sinceLastStepMs: Long): Int =
      when {
        heldMs == 0L -> 1
        sinceLastStepMs < PACE_MS -> 0
        heldMs < FAST_AFTER_MS -> 1
        else -> 5
      }

    private const val PACE_MS = 125L
    private const val FAST_AFTER_MS = 1500L

    fun of(address: String): OctetEditor {
      if (!Addresses.isIpv4(address)) return OctetEditor()
      return OctetEditor(octets = address.split('.').map { it.toInt() })
    }

    private fun List<Int>.set(i: Int, v: Int) = toMutableList().also { it[i] = v }
  }
}
