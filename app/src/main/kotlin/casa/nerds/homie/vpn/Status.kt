package casa.nerds.homie.vpn

import casa.nerds.homie.dns.QueryEntry

enum class State { OFF, STARTING, ON, ERROR }

/** What the VPN process tells the screen. Sent across processes as text ([encode]/[decode]). */
data class Status(
  val state: State = State.OFF,
  /** Why it stopped or what is wrong; empty when all is well. */
  val message: String = "",
  /** Where queries go, e.g. "Router · 192.168.0.253". */
  val upstream: String = "",
  val queries: Int = 0,
  val failures: Int = 0,
  val recent: List<QueryEntry> = emptyList(),
  /** The saved network whose entry applies, or empty when the common one does. */
  val scope: String = "",
) {
  fun encode(): String =
    buildString {
      row(state.name, message, upstream, queries.toString(), failures.toString(), scope)
      for (e in recent) row(e.atMillis.toString(), e.name, e.type, e.outcome, if (e.ok) "1" else "0", e.millis.toString(), e.answers.joinToString(SEP))
    }

  private fun StringBuilder.row(vararg cells: String) {
    cells.joinTo(this, "\t") { it.replace('\t', ' ').replace('\n', ' ') }
    append('\n')
  }

  companion object {
    /** Separates answer lines inside one cell; never in a printable DNS name or record. */
    private const val SEP = "\u001f"

    fun decode(text: String): Status {
      val rows = text.lines().filter { it.isNotEmpty() }.map { it.split('\t') }
      val head = rows.firstOrNull()?.takeIf { it.size == 6 } ?: return Status()
      return Status(
        state = State.entries.firstOrNull { it.name == head[0] } ?: State.OFF,
        message = head[1],
        upstream = head[2],
        queries = head[3].toIntOrNull() ?: 0,
        failures = head[4].toIntOrNull() ?: 0,
        recent =
          rows.drop(1).filter { it.size == 7 }.map {
            QueryEntry(it[0].toLongOrNull() ?: 0, it[1], it[2], it[3], it[4] == "1", it[5].toIntOrNull() ?: 0, it[6].split(SEP).filter(String::isNotEmpty))
          },
        scope = head[5],
      )
    }
  }
}
