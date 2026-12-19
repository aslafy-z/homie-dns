package casa.nerds.homie.config

data class Preset(
  val id: String,
  val name: String,
  val note: String,
  val ipv4: List<String>,
  val tlsHost: String,
  val httpsUrl: String,
)

/** Public resolvers offered by name. Addresses and hostnames from each provider's documentation. */
object Presets {
  val all =
    listOf(
      Preset(
        id = "cloudflare",
        name = "Cloudflare",
        note = "Fast, no filtering",
        ipv4 = listOf("1.1.1.1", "1.0.0.1"),
        tlsHost = "one.one.one.one",
        httpsUrl = "https://cloudflare-dns.com/dns-query",
      ),
      Preset(
        id = "quad9",
        name = "Quad9",
        note = "Blocks known malicious domains",
        ipv4 = listOf("9.9.9.9", "149.112.112.112"),
        tlsHost = "dns.quad9.net",
        httpsUrl = "https://dns.quad9.net/dns-query",
      ),
      Preset(
        id = "adguard",
        name = "AdGuard",
        note = "Blocks ads and trackers",
        ipv4 = listOf("94.140.14.14", "94.140.15.15"),
        tlsHost = "dns.adguard-dns.com",
        httpsUrl = "https://dns.adguard-dns.com/dns-query",
      ),
    )

  fun byId(id: String) = all.firstOrNull { it.id == id }
}
