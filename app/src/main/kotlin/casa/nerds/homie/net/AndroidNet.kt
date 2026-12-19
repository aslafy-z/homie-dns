package casa.nerds.homie.net

import android.net.Network
import casa.nerds.homie.dns.Net
import java.net.DatagramSocket
import java.net.InetAddress
import java.net.Socket
import java.net.URL
import java.net.URLConnection

/** Upstream sockets pinned to the physical [network], so they can never loop back into the tunnel. */
class AndroidNet(private val network: Network) : Net {
  override fun bind(socket: DatagramSocket) = network.bindSocket(socket)

  override fun bind(socket: Socket) = network.bindSocket(socket)

  override fun open(url: URL): URLConnection = network.openConnection(url)

  override fun resolve(host: String): List<InetAddress> = network.getAllByName(host).toList()
}
