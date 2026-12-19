package casa.nerds.homie.config

import java.net.InetAddress
import java.net.URI

/** Checks typed addresses without ever asking DNS (the forwarder may be the only resolver). */
object Addresses {
  /** Dotted-quad IPv4 with each part 0 to 255 and no leading zeros. */
  fun isIpv4(s: String): Boolean {
    val parts = s.split('.')
    return parts.size == 4 && parts.all { p -> p.isNotEmpty() && p.length <= 3 && p.all { it in '0'..'9' } && p.toInt() <= 255 && (p == "0" || p[0] != '0') }
  }

  fun isIpv6(s: String): Boolean {
    if (':' !in s || s.length > 45) return false
    if (!s.all { it in '0'..'9' || it in 'a'..'f' || it in 'A'..'F' || it == ':' || it == '.' }) return false
    // Only hex digits, colons and dots reach here, so this parses a literal and never resolves.
    return runCatching { InetAddress.getByName(s) }.isSuccess && s.count { it == ':' } >= 2
  }

  fun isIp(s: String) = isIpv4(s) || isIpv6(s)

  /** A literal address as an [InetAddress], or null; never a DNS lookup. */
  fun literal(s: String): InetAddress? = if (isIp(s)) InetAddress.getByName(s) else null

  /**
   * Whether [a] is on what Android calls the local network: the private IPv4 ranges (RFC 1918),
   * link-local addresses and IPv6 unique local ones. Carrier-grade NAT (100.64.0.0/10) and the
   * loopback are not.
   */
  fun isLocal(a: InetAddress): Boolean {
    val b = a.address
    val x = b[0].toInt() and 0xff
    val y = b[1].toInt() and 0xff
    return if (b.size == 4) x == 10 || (x == 172 && y in 16..31) || (x == 192 && y == 168) || (x == 169 && y == 254)
    else (x and 0xfe) == 0xfc || (x == 0xfe && (y and 0xc0) == 0x80)
  }

  fun isHostname(s: String): Boolean {
    if (s.length !in 4..253 || '.' !in s || s.startsWith('.') || s.endsWith('.')) return false
    return s.split('.').all { label ->
      label.isNotEmpty() && label.length <= 63 && !label.startsWith('-') && !label.endsWith('-') &&
        label.all { it in 'a'..'z' || it in 'A'..'Z' || it in '0'..'9' || it == '-' }
    }
  }

  fun isHttpsUrl(s: String): Boolean {
    val uri = runCatching { URI(s) }.getOrNull() ?: return false
    val host = uri.host ?: return false
    return uri.scheme == "https" && (isHostname(host) || isIpv4(host)) && uri.userInfo == null
  }
}
