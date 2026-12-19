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

/**
 * The last [capacity] queries in memory, newest first, and three pairs of running totals. Nothing
 * here is written to disk; [allTime] is the pair the VPN process saves, as two numbers.
 */
class QueryLog(private val capacity: Int = 100) {
  private val entries = ArrayDeque<QueryEntry>()

  /** The queries since HomieDNS was turned on, and those of them that failed. [clear] leaves both. */
  var total = 0
    private set

  var failed = 0
    private set

  /** The same two since the last [clear]; equal to the session's until there is one. */
  var totalSinceClear = 0
    private set

  var failedSinceClear = 0
    private set

  /** The same two since the app was installed: what [restore] gave plus this run's. Neither [clear] nor [reset] changes them. */
  var allTime = Totals()
    @Synchronized get
    private set

  private var last = 0L

  /** Whether each of the last [Refusal.WINDOW] queries was refused by the system, the newest last. */
  private val refusals = ArrayDeque<Boolean>()

  /**
   * Android refuses the forwarder's sockets: enough of the latest queries failed that way. One
   * banner says it, instead of leaving a list of identical failed rows as the only sign.
   */
  val refused: Boolean
    @Synchronized get() = refusals.count { it } >= Refusal.THRESHOLD

  /** Records [e]; [refused] when the system, not the server, made it fail. */
  @Synchronized
  fun add(e: QueryEntry, refused: Boolean = false) {
    entries.addFirst(e.copy(id = ++last))
    while (entries.size > capacity) entries.removeLast()
    total++
    totalSinceClear++
    if (!e.ok) {
      failed++
      failedSinceClear++
    }
    allTime = Totals(allTime.queries + 1, allTime.failed + if (e.ok) 0 else 1)
    refusals.addLast(refused)
    while (refusals.size > Refusal.WINDOW) refusals.removeFirst()
  }

  /** Takes up the totals a former run saved. Called before the first query. */
  @Synchronized
  fun restore(saved: Totals) {
    allTime = saved
  }

  /** Starts the verdict on refusals over: the choice, the network or a permission changed. */
  @Synchronized
  fun forgive() = refusals.clear()

  @Synchronized
  fun recent(): List<QueryEntry> = entries.toList()

  /** Empties the list and starts the counts since Clear over. The session's counts go on. */
  @Synchronized
  fun clear() {
    entries.clear()
    refusals.clear()
    totalSinceClear = 0
    failedSinceClear = 0
  }

  /** HomieDNS is turned off: nothing of the session stays, its counts included. [allTime] goes on. */
  @Synchronized
  fun reset() {
    clear()
    total = 0
    failed = 0
  }
}
