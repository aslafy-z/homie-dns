package casa.nerds.homie.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.tv.material3.ListItem
import androidx.tv.material3.LocalContentColor
import androidx.tv.material3.MaterialTheme
import androidx.tv.material3.Text
import casa.nerds.homie.config.Choice
import casa.nerds.homie.config.Mode
import casa.nerds.homie.config.Planner
import casa.nerds.homie.config.Presets
import casa.nerds.homie.config.Protocol
import java.net.Inet4Address
import java.net.InetAddress

@Composable
fun ScreenTitle(title: String, subtitle: String? = null) {
  Column(Modifier.padding(bottom = 16.dp)) {
    Text(title, style = MaterialTheme.typography.headlineMedium)
    if (subtitle != null) Text(subtitle, style = MaterialTheme.typography.bodyLarge, color = Palette.muted)
  }
}

@Composable
private fun Section(text: String) {
  Text(text.uppercase(), style = MaterialTheme.typography.labelMedium, color = Palette.accent, modifier = Modifier.padding(start = 16.dp, top = 16.dp, bottom = 4.dp))
}

/** A radio mark that follows the row's content color, so it stays visible on the focused (light) row. */
@Composable
private fun Mark(on: Boolean) {
  val c = LocalContentColor.current
  Box(Modifier.size(24.dp).background(c.copy(alpha = 0.25f), CircleShape), contentAlignment = Alignment.Center) {
    if (on) Box(Modifier.size(12.dp).background(c, CircleShape))
  }
}

@Composable
private fun Choice(
  title: String,
  detail: String,
  selected: Boolean,
  requester: FocusRequester?,
  onClick: () -> Unit,
  more: Boolean = false,
) {
  ListItem(
    selected = false,
    onClick = onClick,
    modifier = (if (requester != null) Modifier.focusRequester(requester) else Modifier).onTap(onClick),
    leadingContent = { Mark(selected) },
    headlineContent = { Text(title) },
    supportingContent = { Text(detail, maxLines = 2, overflow = TextOverflow.Ellipsis) },
    trailingContent = if (more) ({ Chevron() }) else null,
  )
}

@Composable
fun PickerScreen(
  choice: Choice,
  title: String,
  dns: List<InetAddress>,
  onRouter: (ipv4Only: Boolean) -> Unit,
  onPreset: (String) -> Unit,
  onCustomIp: () -> Unit,
  onCustomText: (TextKind) -> Unit,
) {
  val c = choice
  val current = remember { FocusRequester() }
  LaunchedEffect(Unit) { current.requestFocus() }
  val v4 = dns.filterIsInstance<Inet4Address>().map { Planner.show(it) }
  fun req(on: Boolean) = if (on) current else null

  Column(Modifier.fillMaxSize()) {
    ScreenTitle(title, "Where lookups go while Homie DNS is on")
    Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(6.dp)) {
      Section("From your network")
      val v4Only = c.mode == Mode.ROUTER && c.ipv4Only
      Choice(
        "Router, IPv4 only",
        "The DNS your router hands out by DHCP, ignoring IPv6 DNS servers. " + (v4.joinToString(", ").ifEmpty { "None found now." }),
        v4Only,
        req(v4Only),
        { onRouter(true) },
      )
      val all = c.mode == Mode.ROUTER && !c.ipv4Only
      Choice(
        "As the network sets it",
        "Every DNS server the network offers, as without Homie DNS. " + (dns.joinToString(", ") { Planner.show(it) }.ifEmpty { "None found now." }),
        all,
        req(all),
        { onRouter(false) },
      )
      Section("Public")
      for (p in Presets.all) {
        val on = c.mode == Mode.PRESET && c.preset == p.id
        val how = if (on) c.protocol.title else "Standard, TLS or HTTPS"
        Choice(p.name, "${p.note} · $how", on, req(on), { onPreset(p.id) }, more = true)
      }
      Section("Your own")
      val ip = c.mode == Mode.CUSTOM_IP
      Choice("IP address", c.customIp.ifEmpty { "Type an address with the remote" }, ip, req(ip), onCustomIp, more = true)
      val tls = c.mode == Mode.CUSTOM_TLS
      Choice("DNS-over-TLS server", c.customTls.ifEmpty { "A hostname, like dns.example.com" }, tls, req(tls), { onCustomText(TextKind.TLS) }, more = true)
      val https = c.mode == Mode.CUSTOM_HTTPS
      Choice("DNS-over-HTTPS address", c.customHttps.ifEmpty { "A URL, like https://dns.example.com/dns-query" }, https, req(https), { onCustomText(TextKind.HTTPS) }, more = true)
    }
  }
}

@Composable
fun ProtocolScreen(presetId: String, current: Protocol?, onPick: (Protocol) -> Unit) {
  val preset = Presets.byId(presetId) ?: return
  val first = remember { FocusRequester() }
  LaunchedEffect(Unit) { first.requestFocus() }
  val focus = current ?: Protocol.PLAIN
  Column(Modifier.fillMaxSize()) {
    ScreenTitle(preset.name, "${preset.note}. How should the TV reach it?")
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
      for (p in Protocol.entries) {
        val where =
          when (p) {
            Protocol.PLAIN -> preset.ipv4.joinToString(", ")
            Protocol.TLS -> preset.tlsHost
            Protocol.HTTPS -> preset.httpsUrl.removePrefix("https://")
          }
        Choice(p.title, "${p.detail} · $where", p == current, if (p == focus) first else null, { onPick(p) })
      }
    }
  }
}
