package casa.nerds.homie.ui

import org.junit.Assert.assertEquals
import org.junit.Test

class RecentTest {
  @Test
  fun `a copied name or address has none of the break points it is drawn with`() {
    for (text in listOf("acdcatm.outlook.mira.tm.svc.cloud.microsoft", "2001:db8::18", "192.0.2.1")) assertEquals(text, plain(Labels.wrapping(text)))
  }

  @Test
  fun `a failure reads in a word, and what the server said stays whole`() {
    assertEquals("Timeout", Labels.outcome("failed: Poll timed out"))
    assertEquals("Timeout", Labels.outcome("failed: timeout"))
    assertEquals("Timeout", Labels.outcome("failed: connect failed: ETIMEDOUT (Connection timed out)"))
    assertEquals("EPERM", Labels.outcome("failed: sendto failed: EPERM (Operation not permitted)"))
    assertEquals("ENETUNREACH", Labels.outcome("failed: connect failed: ENETUNREACH (Network is unreachable)"))
    assertEquals("Bad answer", Labels.outcome("failed: bad answer"))
    assertEquals("HTTP 503", Labels.outcome("failed: HTTP 503"))
    assertEquals("Failed", Labels.outcome("failed: certificate does not match dns.example"))
    assertEquals("Failed", Labels.outcome("failed: "))
    for (said in listOf("8 answers", "1 answer", "NXDOMAIN", "SERVFAIL", "REFUSED")) assertEquals(said, Labels.outcome(said))
  }

  @Test
  fun `latency groups its thousands`() {
    assertEquals("4 ms", Labels.millis(4))
    assertEquals("2,000 ms", Labels.millis(2000))
  }

  @Test
  fun `a counter keeps its digits up to 9,999, then rounds down`() {
    assertEquals("0", Labels.compact(0))
    assertEquals("216", Labels.compact(216))
    assertEquals("9,999", Labels.compact(9_999))
    assertEquals("10k", Labels.compact(10_000))
    assertEquals("12.3k", Labels.compact(12_399))
    assertEquals("99.9k", Labels.compact(99_999))
    assertEquals("450k", Labels.compact(450_999))
    assertEquals("1M", Labels.compact(1_000_000))
    assertEquals("1.2M", Labels.compact(1_299_999))
    assertEquals("99.9M", Labels.compact(99_999_999))
    assertEquals("5,000M", Labels.compact(5_000_000_000))
  }

  @Test
  fun `an answer line splits into type, value and TTL`() {
    assertEquals(Answers.Record("A", "142.251.142.78", "62 s"), Answers.record("A 142.251.142.78 · TTL 62"))
    assertEquals(Answers.Record("CNAME", "android.l.google.com", "300 s"), Answers.record("CNAME android.l.google.com · TTL 300"))
    assertEquals(Answers.Record("AAAA", "2001:db8::18", "300 s"), Answers.record("AAAA 2001:db8::18 · TTL 300"))
    assertEquals(Answers.Record("TYPE99", "12 bytes", ""), Answers.record("TYPE99 12 bytes"))
    assertEquals(Answers.Record("A", "", ""), Answers.record("A"))
    assertEquals(Answers.Record("CNAME", "teams.office.com", "259,194 s"), Answers.record("CNAME teams.office.com · TTL 259194"))
  }

  @Test
  fun `a name on several lines breaks after its dots and colons`() {
    assertEquals("teams.\u200Boffice.\u200Bcom", Labels.wrapping("teams.office.com"))
    assertEquals("2001:\u200Bdb8:\u200B:\u200B18", Labels.wrapping("2001:db8::18"))
    assertEquals("localhost", Labels.wrapping("localhost"))
  }

  @Test
  fun `up to seven answers show at once, more go six to a page`() {
    for (total in 0..7) {
      assertEquals("$total", 1, Answers.pages(total))
      assertEquals("$total", 0 until total, Answers.shown(total, 0))
    }
    assertEquals(2, Answers.pages(8))
    assertEquals(0..5, Answers.shown(8, 0))
    assertEquals(6..7, Answers.shown(8, 1))
    assertEquals(3, Answers.pages(14))
    assertEquals(0..5, Answers.shown(14, 0))
    assertEquals(6..11, Answers.shown(14, 1))
    assertEquals(12..13, Answers.shown(14, 2))
    // A page past the last one, after the list shrank: the last.
    assertEquals(12..13, Answers.shown(14, 9))
    assertEquals(3, Answers.pages(18))
  }

  @Test
  fun `the page says which answers it shows`() {
    assertEquals("1-6 of 14", Answers.span(Answers.shown(14, 0), 14))
    assertEquals("7-12 of 14", Answers.span(Answers.shown(14, 1), 14))
    assertEquals("13-14 of 14", Answers.span(Answers.shown(14, 2), 14))
    assertEquals("13 of 13", Answers.span(Answers.shown(13, 2), 13))
  }
}
