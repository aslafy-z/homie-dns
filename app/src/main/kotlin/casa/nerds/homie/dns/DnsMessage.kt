package casa.nerds.homie.dns

/** The first question of a DNS message. */
data class DnsQuestion(val id: Int, val name: String, val type: Int)

/** Reads and writes the few header fields the forwarder needs; the rest is passed through. */
object DnsMessage {
  const val HEADER = 12
  const val NOERROR = 0
  const val SERVFAIL = 2
  const val NXDOMAIN = 3

  fun id(msg: ByteArray): Int = if (msg.size < 2) -1 else u16(msg, 0)

  fun isResponse(msg: ByteArray) = msg.size >= HEADER && msg[2].toInt() and 0x80 != 0

  fun isTruncated(msg: ByteArray) = msg.size >= HEADER && msg[2].toInt() and 0x02 != 0

  fun rcode(msg: ByteArray) = if (msg.size < HEADER) -1 else msg[3].toInt() and 0x0f

  fun answerCount(msg: ByteArray) = if (msg.size < HEADER) 0 else u16(msg, 6)

  fun question(msg: ByteArray): DnsQuestion? {
    if (msg.size < HEADER || u16(msg, 4) < 1) return null
    val name = StringBuilder()
    var at = HEADER
    while (true) {
      if (at >= msg.size) return null
      val len = msg[at].toInt() and 0xff
      if (len == 0) {
        at++
        break
      }
      // A compression pointer or a reserved label type: never in a query's first name.
      if (len and 0xc0 != 0) return null
      if (at + 1 + len > msg.size) return null
      if (name.isNotEmpty()) name.append('.')
      for (i in at + 1..at + len) appendPrintable(name, msg[i])
      at += 1 + len
    }
    if (at + 4 > msg.size) return null
    return DnsQuestion(u16(msg, 0), if (name.isEmpty()) "." else name.toString(), u16(msg, at))
  }

  /**
   * The answer section as short lines ("A 93.184.215.14 · TTL 300"), for the details screen.
   * Unknown record types show their type and size. Returns what it could read of a damaged message.
   */
  fun answers(msg: ByteArray): List<String> {
    if (msg.size < HEADER) return emptyList()
    val out = mutableListOf<String>()
    var at = HEADER
    repeat(u16(msg, 4)) {
      at = skipName(msg, at)
      if (at < 0 || at + 4 > msg.size) return out
      at += 4
    }
    repeat(answerCount(msg)) {
      at = skipName(msg, at)
      if (at < 0 || at + 10 > msg.size) return out
      val type = u16(msg, at)
      val ttl = ((u16(msg, at + 4).toLong() shl 16) or u16(msg, at + 6).toLong())
      val len = u16(msg, at + 8)
      val data = at + 10
      if (data + len > msg.size) return out
      val value =
        when {
          type == 1 && len == 4 -> (0 until 4).joinToString(".") { (msg[data + it].toInt() and 0xff).toString() }
          type == 28 && len == 16 -> ipv6Text(msg, data)
          type == 5 || type == 2 || type == 12 -> readName(msg, data) ?: "?"
          else -> "$len bytes"
        }
      out += "${typeName(type)} $value · TTL $ttl"
      at = data + len
    }
    return out
  }

  /** Reads a possibly compressed name at [at]; null when it is malformed or loops. */
  fun readName(msg: ByteArray, at: Int): String? {
    val sb = StringBuilder()
    var pos = at
    var jumps = 0
    while (true) {
      if (pos >= msg.size) return null
      val len = msg[pos].toInt() and 0xff
      when {
        len == 0 -> return if (sb.isEmpty()) "." else sb.toString()
        len and 0xc0 == 0xc0 -> {
          if (pos + 1 >= msg.size || ++jumps > 16) return null
          pos = ((len and 0x3f) shl 8) or (msg[pos + 1].toInt() and 0xff)
        }
        len and 0xc0 != 0 -> return null
        else -> {
          if (pos + 1 + len > msg.size) return null
          if (sb.isNotEmpty()) sb.append('.')
          for (i in pos + 1..pos + len) appendPrintable(sb, msg[i])
          pos += 1 + len
        }
      }
    }
  }

  /** The offset right after a name at [at], or -1. */
  private fun skipName(msg: ByteArray, at: Int): Int {
    var pos = at
    while (pos < msg.size) {
      val len = msg[pos].toInt() and 0xff
      if (len == 0) return pos + 1
      if (len and 0xc0 == 0xc0) return pos + 2
      if (len and 0xc0 != 0) return -1
      pos += 1 + len
    }
    return -1
  }

  /** RFC 5952 text: lowercase, no leading zeros, the longest run of two or more zero groups as "::". */
  fun ipv6Text(b: ByteArray, at: Int): String {
    val g = IntArray(8) { u16(b, at + 2 * it) }
    var bestAt = -1
    var bestLen = 1
    var i = 0
    while (i < 8) {
      if (g[i] != 0) {
        i++
        continue
      }
      var j = i
      while (j < 8 && g[j] == 0) j++
      if (j - i > bestLen) {
        bestAt = i
        bestLen = j - i
      }
      i = j
    }
    fun hex(from: Int, to: Int) = (from until to).joinToString(":") { Integer.toHexString(g[it]) }
    return if (bestAt < 0) hex(0, 8) else hex(0, bestAt) + "::" + hex(bestAt + bestLen, 8)
  }


  /** End of the question section of a one-question message, or -1. */
  private fun questionEnd(msg: ByteArray): Int {
    var at = HEADER
    while (at < msg.size) {
      val len = msg[at].toInt() and 0xff
      if (len == 0) return if (at + 5 <= msg.size) at + 5 else -1
      if (len and 0xc0 != 0) return -1
      at += 1 + len
    }
    return -1
  }

  /** A SERVFAIL answer to [query], so the asking app fails fast instead of waiting for a timeout. */
  fun servfail(query: ByteArray): ByteArray {
    if (query.size < HEADER) return ByteArray(0)
    val end = if (u16(query, 4) == 1) questionEnd(query) else -1
    val out = if (end > 0) query.copyOf(end) else query.copyOf(HEADER)
    // QR=1, keep opcode and RD, RA=1, rcode SERVFAIL.
    out[2] = ((query[2].toInt() and 0x79) or 0x80).toByte()
    out[3] = (0x80 or SERVFAIL).toByte()
    if (end <= 0) put16(out, 4, 0)
    put16(out, 6, 0)
    put16(out, 8, 0)
    put16(out, 10, 0)
    return out
  }

  fun typeName(type: Int): String =
    when (type) {
      1 -> "A"
      2 -> "NS"
      5 -> "CNAME"
      6 -> "SOA"
      12 -> "PTR"
      15 -> "MX"
      16 -> "TXT"
      28 -> "AAAA"
      33 -> "SRV"
      64 -> "SVCB"
      65 -> "HTTPS"
      255 -> "ANY"
      else -> "TYPE$type"
    }

  fun rcodeName(rcode: Int): String =
    when (rcode) {
      NOERROR -> "NOERROR"
      1 -> "FORMERR"
      SERVFAIL -> "SERVFAIL"
      NXDOMAIN -> "NXDOMAIN"
      4 -> "NOTIMP"
      5 -> "REFUSED"
      else -> "RCODE$rcode"
    }

  private fun appendPrintable(sb: StringBuilder, b: Byte) {
    val c = b.toInt() and 0xff
    if (c in 0x21..0x7e && c != '.'.code && c != '\\'.code) sb.append(c.toChar())
    else sb.append('\\').append(c.toString().padStart(3, '0'))
  }

  private fun u16(b: ByteArray, at: Int) = ((b[at].toInt() and 0xff) shl 8) or (b[at + 1].toInt() and 0xff)

  private fun put16(b: ByteArray, at: Int, v: Int) {
    b[at] = (v ushr 8).toByte()
    b[at + 1] = v.toByte()
  }
}
