package casa.nerds.homie.dns

import java.io.File
import java.io.FileOutputStream
import java.io.IOException

/** How many queries were forwarded, and how many of them failed. */
data class Totals(val queries: Long = 0, val failed: Long = 0) {
  fun encode(): String = "$queries $failed\n"

  companion object {
    /** The two counts of [text]; zero for anything else, or for more failures than queries. */
    fun decode(text: String): Totals {
      val counts = text.trim().split(' ').map { it.toLongOrNull() ?: return Totals() }
      return if (counts.size == 2 && counts[0] >= 0 && counts[1] in 0..counts[0]) Totals(counts[0], counts[1]) else Totals()
    }
  }
}

/**
 * The totals since the app was installed, in [file]: the only thing about queries that is ever
 * written to disk. Two numbers; no name, no time, no answer. A write fills a file beside it
 * that then takes its place, so a power cut leaves the former numbers or the new ones.
 */
class TotalsFile(private val file: File) {
  fun read(): Totals =
    try {
      Totals.decode(file.readText())
    } catch (_: IOException) {
      Totals()
    }

  /** Whether [totals] reached the disk. */
  @Synchronized
  fun write(totals: Totals): Boolean {
    val next = File(file.path + ".new")
    return try {
      FileOutputStream(next).use {
        it.write(totals.encode().encodeToByteArray())
        it.fd.sync()
      }
      next.renameTo(file)
    } catch (_: IOException) {
      false
    }
  }
}
