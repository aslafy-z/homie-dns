package casa.nerds.homie.vpn

import casa.nerds.homie.dns.Block
import casa.nerds.homie.dns.QueryEntry
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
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

  @Test
  fun `the numbers of the queries and the cause of a block cross too`() {
    val s =
      Status(
        State.ON,
        upstream = "Router · 192.168.0.253",
        queries = 2,
        failures = 1,
        recent = listOf(QueryEntry(2, "a.example", "A", "1 answer", true, 3, listOf("A 192.0.2.1 · TTL 60"), id = 41), QueryEntry(2, "a.example", "A", "failed: timeout", false, 2000, id = 40)),
        block = Block.LOCAL_NETWORK,
      )
    val back = Status.decode(s.encode())
    assertEquals(s, back)
    assertEquals(listOf(41L, 40L), back.recent.map { it.id })
    assertEquals(Block.LOCAL_NETWORK, back.block)
  }

  @Test
  fun `the counts since Clear cross beside the session's`() {
    val s = Status(State.ON, upstream = "Router · 192.168.0.253", queries = 216, failures = 189, queriesSinceClear = 24, failuresSinceClear = 1)
    val back = Status.decode(s.encode())
    assertEquals(s, back)
    assertEquals(216 to 189, back.queries to back.failures)
    assertEquals(24 to 1, back.queriesSinceClear to back.failuresSinceClear)
  }

  @Test
  fun `a first row without the counts since Clear takes the session's`() {
    val back = Status.decode("ON\t\tRouter · 192.168.0.253\t12\t1\tWi-Fi home\tNONE\n")
    assertEquals(State.ON, back.state)
    assertEquals("Wi-Fi home", back.scope)
    assertEquals(12 to 1, back.queries to back.failures)
    assertEquals(12 to 1, back.queriesSinceClear to back.failuresSinceClear)
    assertEquals(0L to 0L, back.allQueries to back.allFailures)
  }

  @Test
  fun `the all-time totals cross, larger than an Int holds`() {
    val s = Status(State.ON, queries = 216, failures = 189, queriesSinceClear = 24, failuresSinceClear = 1, allQueries = 5_000_000_000, allFailures = 3_000_000_000)
    val back = Status.decode(s.encode())
    assertEquals(s, back)
    assertEquals(5_000_000_000 to 3_000_000_000, back.allQueries to back.allFailures)
    // A first row that stops after the counts since Clear has no all-time totals.
    val short = s.encode().lines().first().split('\t').take(9).joinToString("\t")
    assertEquals(s.copy(allQueries = 0, allFailures = 0), Status.decode(short))
  }

  @Test
  fun `no network is a state of its own`() {
    assertEquals(State.OFFLINE, Status.decode(Status(State.OFFLINE).encode()).state)
  }

  @Test
  fun `the notification says what the tunnel is doing`() {
    assertEquals("Starting DNS forwarding…", Status(State.STARTING).notice)
    assertEquals("DNS forwarding is on", Status(State.ON, upstream = "Quad9 · TLS").notice)
    assertEquals("No network · DNS forwarding will resume", Status(State.OFFLINE).notice)
    assertEquals("No IPv4 DNS server found on this network", Status(State.ERROR, "No IPv4 DNS server found on this network").notice)
    assertEquals("Android is blocking HomieDNS's network access", Status(State.ON, block = Block.BACKGROUND).notice)
    assertEquals("Paused while Tailscale uses the VPN", Status(State.PAUSED, "Tailscale").notice)
    assertEquals("Paused while another app uses the VPN", Status(State.PAUSED).notice)
    // Never "on" for a tunnel with nowhere to forward to.
    for (state in listOf(State.OFF, State.STARTING, State.OFFLINE, State.ERROR, State.PAUSED)) assertFalse(Status(state).notice.endsWith("is on"))
  }

  @Test
  fun `paused crosses with the name of the other app`() {
    assertEquals(Status(State.PAUSED, "Tailscale"), Status.decode(Status(State.PAUSED, "Tailscale").encode()))
  }
}
