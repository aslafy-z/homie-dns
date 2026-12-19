package casa.nerds.homie.dns

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class DnsMessageTest {
  @Test
  fun `reads the question`() {
    val q = DnsMessage.question(TestDns.query("www.example.com", type = 28, id = 77))!!
    assertEquals(DnsQuestion(77, "www.example.com", 28), q)
    assertEquals("AAAA", DnsMessage.typeName(q.type))
  }

  @Test
  fun `escapes bytes that would break a log line`() {
    val q = DnsMessage.question(TestDns.query("a b\tc.example"))!!
    assertEquals("a\\032b\\009c.example", q.name)
  }

  @Test
  fun `rejects truncated questions`() {
    val q = TestDns.query("example.com")
    assertNull(DnsMessage.question(q.copyOf(q.size - 3)))
    assertNull(DnsMessage.question(q.copyOf(5)))
  }

  @Test
  fun `servfail keeps the id and question and clears the records`() {
    val q = TestDns.query("example.com", id = 0xbeef)
    val f = DnsMessage.servfail(q)
    assertEquals(q.size, f.size)
    assertEquals(0xbeef, DnsMessage.id(f))
    assertTrue(DnsMessage.isResponse(f))
    assertEquals(DnsMessage.SERVFAIL, DnsMessage.rcode(f))
    assertEquals(0, DnsMessage.answerCount(f))
    assertEquals("example.com", DnsMessage.question(f)!!.name)
  }

  @Test
  fun `lists answer records with compressed names`() {
    val a = TestDns.answer(TestDns.query("example.com"), answers = 2)
    assertEquals(listOf("A 192.0.2.1 · TTL 60", "A 192.0.2.2 · TTL 60"), DnsMessage.answers(a))
    assertEquals("example.com", DnsMessage.readName(a, 12))
  }

  @Test
  fun `writes IPv6 the short way`() {
    val b = java.net.InetAddress.getByName("2001:db8:0:0:1:0:0:1").address
    assertEquals("2001:db8::1:0:0:1", DnsMessage.ipv6Text(b, 0))
    assertEquals("::1", DnsMessage.ipv6Text(java.net.InetAddress.getByName("::1").address, 0))
  }

  @Test
  fun `a pointer loop reads as no name`() {
    val loop = ByteArray(14).also { it[12] = 0xc0.toByte(); it[13] = 12 }
    assertEquals(null, DnsMessage.readName(loop, 12))
  }

  @Test
  fun `reads answer header fields`() {
    val q = TestDns.query("example.com")
    val a = TestDns.answer(q, answers = 2)
    assertTrue(DnsMessage.isResponse(a))
    assertFalse(DnsMessage.isTruncated(a))
    assertEquals(2, DnsMessage.answerCount(a))
    assertTrue(DnsMessage.isTruncated(TestDns.answer(q, truncated = true)))
    assertEquals(DnsMessage.NXDOMAIN, DnsMessage.rcode(TestDns.answer(q, 0, DnsMessage.NXDOMAIN)))
  }
}
