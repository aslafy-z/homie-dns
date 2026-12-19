package casa.nerds.homie.dns

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import java.net.InetAddress

class IpPacketTest {
  private val app4 = InetAddress.getByName("10.111.222.2").address
  private val dns4 = InetAddress.getByName("10.111.222.1").address
  private val app6 = InetAddress.getByName("fd00:c0c4:d25::2").address
  private val dns6 = InetAddress.getByName("fd00:c0c4:d25::1").address

  @Test
  fun `parses an IPv4 UDP query and replies with addresses and ports swapped`() {
    val q = TestDns.query("example.com")
    val packet = IpPacket.build(4, app4, dns4, 40000, 53, q)
    val parsed = IpPacket.parseUdp(packet, packet.size)!!
    assertEquals(53, parsed.dstPort)
    assertEquals(40000, parsed.srcPort)
    assertArrayEquals(q, parsed.payload)

    val reply = IpPacket.parseUdp(IpPacket.reply(parsed, byteArrayOf(1, 2, 3)).let { it }, 20 + 8 + 3)!!
    assertArrayEquals(dns4, reply.src)
    assertArrayEquals(app4, reply.dst)
    assertEquals(53, reply.srcPort)
    assertEquals(40000, reply.dstPort)
  }

  @Test
  fun `IPv4 header and UDP checksums verify`() {
    val packet = IpPacket.build(4, app4, dns4, 53, 40000, TestDns.query("a.example"))
    assertEquals(0, IpPacket.checksum(IpPacket.sum(packet, 0, 20)))
    val udpLen = packet.size - 20
    val pseudo = IpPacket.sum(app4, 0, 4) + IpPacket.sum(dns4, 0, 4) + 17 + udpLen
    assertEquals(0, IpPacket.checksum(pseudo + IpPacket.sum(packet, 20, udpLen)))
  }

  @Test
  fun `parses IPv6 and its UDP checksum verifies`() {
    val q = TestDns.query("example.org", type = 28)
    val packet = IpPacket.build(6, app6, dns6, 1234, 53, q)
    val parsed = IpPacket.parseUdp(packet, packet.size)!!
    assertEquals(6, parsed.version)
    assertArrayEquals(q, parsed.payload)
    val udpLen = packet.size - 40
    val pseudo = IpPacket.sum(app6, 0, 16) + IpPacket.sum(dns6, 0, 16) + 17 + udpLen
    assertEquals(0, IpPacket.checksum(pseudo + IpPacket.sum(packet, 40, udpLen)))
  }

  @Test
  fun `ignores fragments, TCP and short packets`() {
    val packet = IpPacket.build(4, app4, dns4, 1, 53, TestDns.query("x.example"))
    val fragment = packet.copyOf().also { it[6] = 0x20 } // more fragments
    assertNull(IpPacket.parseUdp(fragment, fragment.size))
    val tcp = packet.copyOf().also { it[9] = 6 }
    assertNull(IpPacket.parseUdp(tcp, tcp.size))
    assertNull(IpPacket.parseUdp(packet, 20))
    assertNull(IpPacket.parseUdp(ByteArray(0), 0))
  }

  @Test
  fun `reads only the length the IP header states`() {
    val packet = IpPacket.build(4, app4, dns4, 1, 53, byteArrayOf(9, 9))
    val buf = packet.copyOf(packet.size + 50)
    assertArrayEquals(byteArrayOf(9, 9), IpPacket.parseUdp(buf, buf.size)!!.payload)
  }
}
