package casa.nerds.homie.ui

import java.util.Locale

/** The answer records of an open lookup, as the recent queries screen lays them out. */
object Answers {
  /**
   * How many records a TV shows at once. One more still shows whole: the line that turns the
   * page would take the room of the record it hides.
   */
  const val PAGE = 6

  /** One record: its type, its value, and its TTL as "60 s" or "86,400 s" (empty when the line has none). */
  data class Record(val type: String, val value: String, val ttl: String)

  /** Splits an answer line ("A 192.0.2.1 · TTL 60"). */
  fun record(line: String): Record {
    val type = line.substringBefore(' ')
    val rest = line.substringAfter(' ', "")
    val ttl = rest.substringAfterLast(TTL, "")
    val seconds = ttl.toLongOrNull()?.let { String.format(Locale.US, "%,d", it) } ?: ttl
    return Record(type, if (ttl.isEmpty()) rest else rest.substringBeforeLast(TTL), if (ttl.isEmpty()) "" else "$seconds s")
  }

  /** How many pages [total] records take. */
  fun pages(total: Int): Int = if (total <= PAGE + 1) 1 else (total + PAGE - 1) / PAGE

  /** The places of the records [page] shows, the first page being 0; a page past the last one is the last. */
  fun shown(total: Int, page: Int): IntRange {
    val pages = pages(total)
    if (pages == 1) return 0 until total
    val first = page.coerceIn(0, pages - 1) * PAGE
    return first until minOf(total, first + PAGE)
  }

  /** Which records are shown, counted from 1: "1-6 of 14", or "13 of 13" for a single one. */
  fun span(shown: IntRange, total: Int): String =
    if (shown.first == shown.last) "${shown.first + 1} of $total" else "${shown.first + 1}-${shown.last + 1} of $total"

  private const val TTL = " · TTL "
}
