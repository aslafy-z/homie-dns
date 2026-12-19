package casa.nerds.homie.dns

/** A UDP datagram read from the tunnel, carried by IPv4 or IPv6. */
class UdpPacket(
  val version: Int,
  val src: ByteArray,
  val dst: ByteArray,
  val srcPort: Int,
  val dstPort: Int,
  val payload: ByteArray,
)

/**
 * Just enough IP to answer DNS through a TUN device: read a UDP datagram, write the reply with
 * source and destination swapped. Fragments, IPv6 extension headers and anything that is not
 * UDP are ignored; a DNS query from the system resolver never needs them.
 */
object IpPacket {
  private const val UDP = 17

  fun parseUdp(buf: ByteArray, len: Int): UdpPacket? {
    if (len < 1) return null
    return when (buf[0].toInt() ushr 4) {
      4 -> parse4(buf, len)
      6 -> parse6(buf, len)
      else -> null
    }
  }

  private fun parse4(buf: ByteArray, len: Int): UdpPacket? {
    if (len < 28) return null
    val ihl = (buf[0].toInt() and 0x0f) * 4
    val total = u16(buf, 2)
    if (ihl < 20 || total > len || total < ihl + 8) return null
    if (buf[9].toInt() != UDP) return null
    val fragment = u16(buf, 6)
    // More-fragments flag or a non-zero offset: a piece of a larger datagram.
    if (fragment and 0x3fff != 0) return null
    return udp(4, buf.copyOfRange(12, 16), buf.copyOfRange(16, 20), buf, ihl, total)
  }

  private fun parse6(buf: ByteArray, len: Int): UdpPacket? {
    if (len < 48) return null
    if (buf[6].toInt() != UDP) return null
    val total = 40 + u16(buf, 4)
    if (total > len) return null
    return udp(6, buf.copyOfRange(8, 24), buf.copyOfRange(24, 40), buf, 40, total)
  }

  private fun udp(version: Int, src: ByteArray, dst: ByteArray, buf: ByteArray, at: Int, end: Int): UdpPacket? {
    val udpLen = u16(buf, at + 4)
    if (udpLen < 8 || at + udpLen > end) return null
    return UdpPacket(
      version = version,
      src = src,
      dst = dst,
      srcPort = u16(buf, at),
      dstPort = u16(buf, at + 2),
      payload = buf.copyOfRange(at + 8, at + udpLen),
    )
  }

  /** The packet answering [query]: same addresses and ports, swapped, carrying [payload]. */
  fun reply(query: UdpPacket, payload: ByteArray): ByteArray =
    build(query.version, query.dst, query.src, query.dstPort, query.srcPort, payload)

  fun build(version: Int, src: ByteArray, dst: ByteArray, srcPort: Int, dstPort: Int, payload: ByteArray): ByteArray {
    val udpLen = 8 + payload.size
    val headerLen = if (version == 4) 20 else 40
    val out = ByteArray(headerLen + udpLen)
    if (version == 4) {
      out[0] = 0x45
      put16(out, 2, out.size)
      put16(out, 6, 0x4000) // don't fragment
      out[8] = 64
      out[9] = UDP.toByte()
      src.copyInto(out, 12)
      dst.copyInto(out, 16)
      put16(out, 10, checksum(sum(out, 0, 20)))
    } else {
      out[0] = 0x60
      put16(out, 4, udpLen)
      out[6] = UDP.toByte()
      out[7] = 64
      src.copyInto(out, 8)
      dst.copyInto(out, 24)
    }
    put16(out, headerLen, srcPort)
    put16(out, headerLen + 2, dstPort)
    put16(out, headerLen + 4, udpLen)
    payload.copyInto(out, headerLen + 8)
    // Pseudo-header: addresses, protocol, UDP length; then the UDP header and payload.
    var s = sum(src, 0, src.size) + sum(dst, 0, dst.size) + UDP + udpLen
    s += sum(out, headerLen, udpLen)
    var c = checksum(s)
    if (c == 0) c = 0xffff
    put16(out, headerLen + 6, c)
    return out
  }

  /** One's-complement sum of 16-bit words, not yet folded. */
  internal fun sum(b: ByteArray, from: Int, len: Int): Long {
    var s = 0L
    var i = from
    val end = from + len
    while (i + 1 < end) {
      s += u16(b, i)
      i += 2
    }
    if (i < end) s += (b[i].toInt() and 0xff) shl 8
    return s
  }

  internal fun checksum(sum: Long): Int {
    var s = sum
    while (s ushr 16 != 0L) s = (s and 0xffff) + (s ushr 16)
    return (s.inv() and 0xffff).toInt()
  }

  private fun u16(b: ByteArray, at: Int) = ((b[at].toInt() and 0xff) shl 8) or (b[at + 1].toInt() and 0xff)

  private fun put16(b: ByteArray, at: Int, v: Int) {
    b[at] = (v ushr 8).toByte()
    b[at + 1] = v.toByte()
  }
}
