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
