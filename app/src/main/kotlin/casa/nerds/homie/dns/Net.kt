package casa.nerds.homie.dns

import java.net.DatagramSocket
import java.net.InetAddress
import java.net.Socket
import java.net.URL
import java.net.URLConnection

/**
 * Where upstream sockets go out. On a device this is the physical network the DNS servers were
 * read from (Wi-Fi or Ethernet), never the tunnel; in tests it is the JVM's default.
 */
interface Net {
  fun bind(socket: DatagramSocket) {}

  fun bind(socket: Socket) {}

  fun open(url: URL): URLConnection = url.openConnection()

  fun resolve(host: String): List<InetAddress> = InetAddress.getAllByName(host).toList()

  object Default : Net
}
