package casa.nerds.homie.dns

/** One forwarded query, as the recent queries screen shows it. */
data class QueryEntry(
  val atMillis: Long,
  val name: String,
  val type: String,
  /** "2 answers", "NXDOMAIN", "failed: timeout". */
  val outcome: String,
  val ok: Boolean,
  val millis: Int,
  /** The answer records as short lines, empty when there were none. */
  val answers: List<String> = emptyList(),
  /** Its number since the VPN process started, given by [QueryLog]: two lookups can share a time, a name and a type. */
  val id: Long = 0,
)

/** The last [capacity] queries in memory, newest first, and running totals. Nothing is written to disk. */
class QueryLog(private val capacity: Int = 100) {
  private val entries = ArrayDeque<QueryEntry>()
  var total = 0
    private set

  var failed = 0
    private set

  private var last = 0L

  @Synchronized
  fun add(e: QueryEntry) {
    entries.addFirst(e.copy(id = ++last))
    while (entries.size > capacity) entries.removeLast()
    total++
    if (!e.ok) failed++
  }

  @Synchronized
  fun recent(): List<QueryEntry> = entries.toList()

  @Synchronized
  fun clear() {
    entries.clear()
    total = 0
    failed = 0
  }
}
