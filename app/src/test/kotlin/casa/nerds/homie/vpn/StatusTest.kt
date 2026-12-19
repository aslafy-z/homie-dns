package casa.nerds.homie.vpn

import casa.nerds.homie.dns.QueryEntry
import org.junit.Assert.assertEquals
import org.junit.Test

class StatusTest {
  @Test
  fun `round trips across processes`() {
    val s =
      Status(
        State.ON,
        "",
        "Router · 192.168.0.253",
        12,
        1,
        listOf(QueryEntry(1700000000000, "example.com", "A", "2 answers", true, 14, listOf("A 192.0.2.1 · TTL 60", "A 192.0.2.2 · TTL 60")), QueryEntry(1, "bad.example", "AAAA", "failed: timeout", false, 4000)),
        "Wi-Fi home",
      )
    assertEquals(s, Status.decode(s.encode()))
  }

  @Test
  fun `tabs and line breaks in text do not break rows`() {
    val s = Status(State.ERROR, "two\nlines\tand tab", "x", 0, 0, emptyList())
    assertEquals("two lines and tab", Status.decode(s.encode()).message)
  }

  @Test
  fun `empty or broken text is off`() {
    assertEquals(Status(), Status.decode(""))
    assertEquals(Status(), Status.decode("garbage"))
  }
}
