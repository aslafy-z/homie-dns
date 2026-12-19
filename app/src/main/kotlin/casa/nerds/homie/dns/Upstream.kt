package casa.nerds.homie.dns

import java.io.ByteArrayOutputStream
import java.io.DataInputStream
import java.io.DataOutputStream
import java.io.IOException
import java.net.DatagramPacket
import java.net.DatagramSocket
import java.net.HttpURLConnection
import java.net.InetAddress
import java.net.InetSocketAddress
import java.net.Socket
import java.net.URL
import javax.net.ssl.HttpsURLConnection
import javax.net.ssl.SNIHostName
import javax.net.ssl.SSLSocket
import javax.net.ssl.SSLSocketFactory

/** A DNS server the forwarder sends raw DNS messages to. */
interface Upstream {
  /** Sends [query] and returns the server's answer, or throws [IOException]. */
  fun exchange(query: ByteArray): ByteArray

  fun close() {}
}

/** Plain DNS on port 53: UDP, then TCP when the answer comes back truncated. Servers are tried in order. */
class UdpUpstream(
  private val servers: List<InetSocketAddress>,
  private val net: Net = Net.Default,
  private val timeoutMs: Int = 2000,
) : Upstream {
  init {
    require(servers.isNotEmpty()) { "no DNS server" }
  }

  override fun exchange(query: ByteArray): ByteArray {
    var last: IOException? = null
    for (server in servers) {
      try {
        val answer = udp(server, query)
        return if (DnsMessage.isTruncated(answer)) tcpExchange(server, query, net, timeoutMs) else answer
      } catch (e: IOException) {
        last = e
      }
    }
    throw last ?: IOException("no DNS server")
  }

  private fun udp(server: InetSocketAddress, query: ByteArray): ByteArray {
    DatagramSocket().use { socket ->
      net.bind(socket)
      socket.soTimeout = timeoutMs
      socket.send(DatagramPacket(query, query.size, server))
      val buf = receiveBuffer.get()!!
      val deadline = System.nanoTime() + timeoutMs * 1_000_000L
      while (true) {
        val packet = DatagramPacket(buf, buf.size)
        socket.receive(packet)
        val answer = buf.copyOf(packet.length)
        // Anything else on this socket is not the answer to this query.
        if (packet.address == server.address && DnsMessage.id(answer) == DnsMessage.id(query)) return answer
        val left = ((deadline - System.nanoTime()) / 1_000_000L).toInt()
        if (left <= 0) throw IOException("timeout")
        socket.soTimeout = left
      }
    }
  }
}

/** One receive buffer per worker thread, sized for the largest UDP datagram, instead of one per query. */
private val receiveBuffer = ThreadLocal.withInitial { ByteArray(65535) }

/** One DNS message over a fresh TCP connection (RFC 7766 framing). */
internal fun tcpExchange(server: InetSocketAddress, query: ByteArray, net: Net, timeoutMs: Int): ByteArray {
  Socket().use { socket ->
    net.bind(socket)
    socket.connect(server, timeoutMs)
    socket.soTimeout = timeoutMs
    return framedExchange(socket, query)
  }
}

internal fun framedExchange(socket: Socket, query: ByteArray): ByteArray {
  val out = DataOutputStream(socket.getOutputStream())
  // One write, so the length and the message leave in one segment.
  val framed = ByteArrayOutputStream(query.size + 2)
  framed.write(query.size ushr 8)
  framed.write(query.size and 0xff)
  framed.write(query)
  out.write(framed.toByteArray())
  out.flush()
  val input = DataInputStream(socket.getInputStream())
  val len = input.readUnsignedShort()
  val answer = ByteArray(len)
  input.readFully(answer)
  return answer
}

/**
 * DNS-over-TLS (RFC 7858) to [host] on port 853. Known [addresses] skip resolving the host; the
 * certificate is still checked against [host]. A few connections are kept open and reused.
 */
class TlsUpstream(
  private val host: String,
  private val addresses: List<InetAddress>? = null,
  private val net: Net = Net.Default,
  private val port: Int = 853,
  private val timeoutMs: Int = 4000,
  private val factory: SSLSocketFactory = SSLSocketFactory.getDefault() as SSLSocketFactory,
) : Upstream {
  private class Conn(val socket: SSLSocket, var usedAt: Long)

  private val idle = ArrayDeque<Conn>()

  override fun exchange(query: ByteArray): ByteArray {
    // A kept connection may have been closed by the server meanwhile: one retry on a new one.
    val reused = take()
    if (reused != null) {
      try {
        return framedExchange(reused.socket, query).also { give(reused) }
      } catch (_: IOException) {
        quietly { reused.socket.close() }
      }
    }
    val conn = Conn(open(), 0)
    try {
      return framedExchange(conn.socket, query).also { give(conn) }
    } catch (e: IOException) {
      quietly { conn.socket.close() }
      throw e
    }
  }

  private fun open(): SSLSocket {
    var last: IOException? = null
    for (address in addresses ?: net.resolve(host)) {
      val plain = Socket()
      try {
        net.bind(plain)
        plain.connect(InetSocketAddress(address, port), timeoutMs)
        val ssl = factory.createSocket(plain, host, port, true) as SSLSocket
        ssl.sslParameters = ssl.sslParameters.apply { serverNames = listOf(SNIHostName(host)) }
        ssl.soTimeout = timeoutMs
        ssl.startHandshake()
        if (!HttpsURLConnection.getDefaultHostnameVerifier().verify(host, ssl.session)) {
          ssl.close()
          throw IOException("certificate does not match $host")
        }
        return ssl
      } catch (e: IOException) {
        quietly { plain.close() }
        last = e
      }
    }
    throw last ?: IOException("cannot resolve $host")
  }

  private fun take(): Conn? =
    synchronized(idle) {
      val now = System.nanoTime()
      var c = idle.removeLastOrNull()
      // Servers drop idle connections after about 10 s; older ones are not worth a failed try.
      while (c != null && now - c.usedAt >= IDLE_NANOS) {
        quietly { c.socket.close() }
        c = idle.removeLastOrNull()
      }
      c
    }

  private fun give(c: Conn) {
    c.usedAt = System.nanoTime()
    synchronized(idle) {
      if (idle.size < MAX_IDLE) idle.addLast(c) else quietly { c.socket.close() }
    }
  }

  override fun close() {
    synchronized(idle) {
      idle.forEach { quietly { it.socket.close() } }
      idle.clear()
    }
  }

  private companion object {
    const val MAX_IDLE = 3
    const val IDLE_NANOS = 8_000_000_000L
  }
}

/** DNS-over-HTTPS (RFC 8484), POST of the raw message. The platform keeps the connection alive. */
class HttpsUpstream(
  private val url: URL,
  private val net: Net = Net.Default,
  private val timeoutMs: Int = 4000,
) : Upstream {
  override fun exchange(query: ByteArray): ByteArray {
    val conn = net.open(url) as HttpURLConnection
    try {
      conn.connectTimeout = timeoutMs
      conn.readTimeout = timeoutMs
      conn.requestMethod = "POST"
      conn.doOutput = true
      conn.setRequestProperty("Content-Type", MEDIA_TYPE)
      conn.setRequestProperty("Accept", MEDIA_TYPE)
      conn.setFixedLengthStreamingMode(query.size)
      conn.outputStream.use { it.write(query) }
      val code = conn.responseCode
      if (code != 200) throw IOException("HTTP $code")
      return conn.inputStream.use { it.readBytes() }
    } catch (e: IOException) {
      conn.disconnect()
      throw e
    }
  }

  private companion object {
    const val MEDIA_TYPE = "application/dns-message"
  }
}
