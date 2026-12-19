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
)

/** The last [capacity] queries in memory, newest first, and running totals. Nothing is written to disk. */
class QueryLog(private val capacity: Int = 100) {
  private val entries = ArrayDeque<QueryEntry>()
  var total = 0
    private set

  var failed = 0
    private set

  @Synchronized
  fun add(e: QueryEntry) {
    entries.addFirst(e)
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
