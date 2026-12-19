package casa.nerds.homie.dns

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class QueryLogTest {
  // The same time, name and type on purpose: only the number tells them apart.
  private fun entry() = QueryEntry(1700000000000, "example.com", "A", "1 answer", true, 3)

  @Test
  fun `every query gets its own number, the newest first`() {
    val log = QueryLog()
    repeat(5) { log.add(entry()) }
    assertEquals(listOf(5L, 4L, 3L, 2L, 1L), log.recent().map { it.id })
  }

  @Test
  fun `numbers go on after the oldest queries leave`() {
    val log = QueryLog(capacity = 3)
    repeat(7) { log.add(entry()) }
    assertEquals(listOf(7L, 6L, 5L), log.recent().map { it.id })
    assertEquals(7, log.total)
  }

  @Test
  fun `clearing never hands a number out again`() {
    val log = QueryLog()
    repeat(3) { log.add(entry()) }
    val before = log.recent().map { it.id }.toSet()
    log.clear()
    assertEquals(0, log.total)
    repeat(3) { log.add(entry()) }
    assertTrue(log.recent().none { it.id in before })
  }

  @Test
  fun `failures are counted for the session, apart from what the list still holds`() {
    val log = QueryLog(capacity = 2)
    log.add(entry().copy(ok = false, outcome = "failed: timeout"))
    repeat(3) { log.add(entry()) }
    assertEquals(4, log.total)
    assertEquals(1, log.failed)
    assertTrue(log.recent().all { it.ok })
  }
}
