package casa.nerds.homie.vpn

import casa.nerds.homie.dns.Block
import casa.nerds.homie.dns.QueryEntry

/** What the tunnel is doing. Whether the user wants it on is in the saved choice, not here. */
enum class State {
  /** No tunnel: the device asks the DNS servers of its network. */
  OFF,

  /** The tunnel is being set up; nothing says yet where queries will go. */
  STARTING,

  /** The tunnel is up and queries are forwarded to [Status.upstream]. That is a plan, not a proof the server answers. */
  ON,

  /** The tunnel is up and the device has no network; forwarding resumes when one comes back. */
  OFFLINE,

  /** The tunnel is up and the choice gives no server on this network ([Status.message] says why): queries fail. */
  ERROR,

  /**
   * No tunnel, though HomieDNS is turned on: another app's VPN holds the one VPN slot Android has.
   * [Status.message] names that app when it is known. HomieDNS resumes once that VPN is gone.
   */
  PAUSED,
}

/** What the VPN process tells the screen. Sent across processes as text ([encode]/[decode]). */
data class Status(
  val state: State = State.OFF,
  /** In [State.ERROR], why there is nowhere to forward to; in [State.PAUSED], the app whose VPN runs, when known; empty otherwise. */
  val message: String = "",
  /** Where queries go, e.g. "Router · 192.168.0.253". */
  val upstream: String = "",
  /** The queries since HomieDNS was turned on, and those of them that failed. */
  val queries: Int = 0,
  val failures: Int = 0,
  val recent: List<QueryEntry> = emptyList(),
  /** The saved network whose entry applies, or empty when the common one does. */
  val scope: String = "",
  /** Why Android refuses the forwarder's sockets, when the latest queries failed that way. */
  val block: Block = Block.NONE,
  /** The queries since the recent list was last cleared, and those of them that failed. */
  val queriesSinceClear: Int = queries,
  val failuresSinceClear: Int = failures,
  /** The queries since the app was installed, and those of them that failed. */
  val allQueries: Long = 0,
  val allFailures: Long = 0,
) {
  fun encode(): String =
    buildString {
      row(state.name, message, upstream, queries.toString(), failures.toString(), scope, block.name, queriesSinceClear.toString(), failuresSinceClear.toString(), allQueries.toString(), allFailures.toString())
      for (e in recent) row(e.atMillis.toString(), e.name, e.type, e.outcome, if (e.ok) "1" else "0", e.millis.toString(), e.answers.joinToString(SEP), e.id.toString())
    }

  private fun StringBuilder.row(vararg cells: String) {
    cells.joinTo(this, "\t") { it.replace('\t', ' ').replace('\n', ' ') }
    append('\n')
  }

  /** The line of the VPN's notification, in step with what the home screen shows. */
  val notice: String
    get() =
      when (state) {
        State.OFF -> "DNS forwarding is off"
        State.STARTING -> "Starting DNS forwarding…"
        State.ON -> if (block == Block.NONE) "DNS forwarding is on" else "Android is blocking HomieDNS's network access"
        State.OFFLINE -> "No network · DNS forwarding will resume"
        State.ERROR -> message.ifEmpty { "DNS forwarding needs attention" }
        State.PAUSED -> "Paused while ${message.ifEmpty { "another app" }} uses the VPN"
      }

  companion object {
    /** Separates answer lines inside one cell; never in a printable DNS name or record. */
    private const val SEP = "\u001f"

    fun decode(text: String): Status {
      val rows = text.lines().filter { it.isNotEmpty() }.map { it.split('\t') }
      // The first row: seven cells, then the counts since Clear (the session's when missing) and the all-time ones.
      val head = rows.firstOrNull()?.takeIf { it.size >= 7 } ?: return Status()
      val queries = head[3].toIntOrNull() ?: 0
      val failures = head[4].toIntOrNull() ?: 0
      return Status(
        state = State.entries.firstOrNull { it.name == head[0] } ?: State.OFF,
        message = head[1],
        upstream = head[2],
        queries = queries,
        failures = failures,
        recent =
          rows.drop(1).filter { it.size == 8 }.map {
            QueryEntry(it[0].toLongOrNull() ?: 0, it[1], it[2], it[3], it[4] == "1", it[5].toIntOrNull() ?: 0, it[6].split(SEP).filter(String::isNotEmpty), it[7].toLongOrNull() ?: 0)
          },
        scope = head[5],
        block = Block.entries.firstOrNull { it.name == head[6] } ?: Block.NONE,
        queriesSinceClear = head.getOrNull(7)?.toIntOrNull() ?: queries,
        failuresSinceClear = head.getOrNull(8)?.toIntOrNull() ?: failures,
        allQueries = head.getOrNull(9)?.toLongOrNull() ?: 0,
        allFailures = head.getOrNull(10)?.toLongOrNull() ?: 0,
      )
    }
  }
}
