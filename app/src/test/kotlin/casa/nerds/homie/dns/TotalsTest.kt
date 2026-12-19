package casa.nerds.homie.dns

import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class TotalsTest {
  private fun entry(ok: Boolean = true) = QueryEntry(1700000000000, "example.com", "A", if (ok) "1 answer" else "failed: timeout", ok, 3)

  private fun dir(): File = kotlin.io.path.createTempDirectory("homie-totals").toFile()

  @Test
  fun `two numbers go to the file and come back`() {
    val file = File(dir(), "stats.txt")
    val store = TotalsFile(file)
    assertEquals(Totals(), store.read())
    assertTrue(store.write(Totals(1240, 200)))
    assertEquals(Totals(1240, 200), TotalsFile(file).read())
    assertTrue(store.write(Totals(1241, 200)))
    assertEquals(Totals(1241, 200), TotalsFile(file).read())
    // Nothing else is left beside it.
    assertEquals(listOf("stats.txt"), file.parentFile!!.list()!!.toList())
  }

  @Test
  fun `the file holds two numbers and nothing about a query`() {
    val file = File(dir(), "stats.txt")
    val log = QueryLog()
    log.add(entry().copy(name = "secret.example", answers = listOf("A 192.0.2.1 · TTL 60")))
    log.add(entry(ok = false))
    TotalsFile(file).write(log.allTime)
    assertEquals("2 1\n", file.readText())
  }

  @Test
  fun `anything but two sound counts reads as zero`() {
    for (text in listOf("", "12", "12 x", "a b", "-1 0", "3 4", "1 2 3", "12\t1")) assertEquals(text, Totals(), Totals.decode(text))
    assertEquals(Totals(12, 1), Totals.decode("12 1"))
    assertEquals(Totals(12, 1), Totals.decode(" 12 1\n"))
  }

  @Test
  fun `a write that cannot land says so and keeps the former numbers`() {
    val gone = File(File(dir(), "missing"), "stats.txt")
    assertFalse(TotalsFile(gone).write(Totals(5, 1)))
    assertEquals(Totals(), TotalsFile(gone).read())
  }

  @Test
  fun `the totals go on from what a former run saved`() {
    val file = File(dir(), "stats.txt")
    val first = QueryLog()
    first.add(entry())
    first.add(entry(ok = false))
    TotalsFile(file).write(first.allTime)

    val second = QueryLog()
    second.restore(TotalsFile(file).read())
    second.add(entry(ok = false))
    assertEquals(Totals(3, 2), second.allTime)
    // The session's counts start from nothing in each run.
    assertEquals(1 to 1, second.total to second.failed)
  }

  @Test
  fun `neither Clear nor turning off touches the all-time totals`() {
    val log = QueryLog()
    log.restore(Totals(100, 10))
    log.add(entry())
    log.clear()
    log.add(entry(ok = false))
    log.reset()
    assertEquals(Totals(102, 11), log.allTime)
    assertEquals(0 to 0, log.total to log.failed)
  }
}
