package casa.nerds.homie.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.tv.material3.Text
import casa.nerds.homie.config.Choice
import casa.nerds.homie.config.Mode
import casa.nerds.homie.config.Planner
import casa.nerds.homie.config.Presets
import casa.nerds.homie.config.Protocol
import java.net.Inet4Address
import java.net.InetAddress

/** One choice of the picker. [more] ones open a further screen; the others save at once. */
private class Option(
  val key: String,
  val title: String,
  val detail: String,
  val chosen: Boolean,
  val more: Boolean,
  /** What picking it means here and now, for the pane beside the list. */
  val help: List<String>,
  val onClick: () -> Unit,
)

/**
 * The DNS choices. [scope] names whose choice this edits, before anything changes: a saved network,
 * or the common choice ("Every network", "Other networks"). Picking edits that entry and never
 * creates one, except while [adding] a network, which picking saves with its choice. Back leaves
 * everything as it was. The radio marks the saved choice, wherever the focus is; while adding, the
 * default choice the network starts from.
 */
@Composable
fun PickerScreen(
  choice: Choice,
  scope: String,
  adding: Boolean = false,
  dns: List<InetAddress>,
  slot: FocusSlot,
  onBack: () -> Unit,
  onRouter: (ipv4Only: Boolean) -> Unit,
  onPreset: (String) -> Unit,
  onCustomIp: () -> Unit,
  onCustomText: (TextKind) -> Unit,
) {
  val layout = LocalLayout.current
  val type = layout.type
  val c = choice
  val none = "None found on this network now."
  val v4 = dns.filterIsInstance<Inet4Address>().joinToString(", ") { Planner.show(it) }.ifEmpty { none }
  val all = dns.joinToString(", ") { Planner.show(it) }.ifEmpty { none }
  val own = listOf("Use your own resolver.")
  val network =
    listOf(
      Option("router", "Router, IPv4 only", "Use the IPv4 DNS offered by the router.", c.mode == Mode.ROUTER && c.ipv4Only, false, listOf(v4, "IPv6 servers are ignored.")) { onRouter(true) },
      Option("network", "As the network sets it", "Use all servers offered by the network.", c.mode == Mode.ROUTER && !c.ipv4Only, false, listOf(all)) { onRouter(false) },
    )
  val public =
    Presets.all.map { p ->
      val on = c.mode == Mode.PRESET && c.preset == p.id
      Option(p.id, p.name, if (on) "${p.note} · ${c.protocol.title}" else "${p.note}.", on, true, listOf("Choose Standard, TLS or HTTPS next.")) { onPreset(p.id) }
    }
  val custom =
    listOf(
      Option("ip", "IP address", c.customIp.ifEmpty { "IPv4 or IPv6" }, c.mode == Mode.CUSTOM_IP, true, own, onCustomIp),
      Option("tls", "DNS-over-TLS server", c.customTls.ifEmpty { "Enter a hostname." }, c.mode == Mode.CUSTOM_TLS, true, own) { onCustomText(TextKind.TLS) },
      Option("https", "DNS-over-HTTPS address", c.customHttps.ifEmpty { "Enter a URL." }, c.mode == Mode.CUSTOM_HTTPS, true, own) { onCustomText(TextKind.HTTPS) },
    )
  val options = network + public + custom
  // The focus opens on the saved choice, or on the row a deeper screen was opened from.
  val start = remember { slot.start(options.firstOrNull { it.chosen }?.key ?: "router", options.map { it.key }) }
  var focused by remember { mutableStateOf(start) }

  @Composable
  fun Rows(list: List<Option>) {
    for (o in list) {
      ActionRow(
        o.title,
        o.onClick,
        Modifier.slot(slot, o.key, start == o.key).onFocusChanged { if (it.isFocused) focused = o.key },
        // In one column there is no pane beside the list: the network's own servers go in the row.
        detail = if (layout.wide || o.more) o.detail else "${o.detail}\n${o.help.first()}",
        radio = o.chosen,
        trail = if (o.more) Trail.MORE else Trail.NONE,
        size = if (layout.wide) RowSize.DENSE else RowSize.LIST,
      )
    }
  }

  Page("DNS server", onBack, "Where lookups go while HomieDNS is on.") {
    if (layout.wide) {
      Row(Modifier.fillMaxSize()) {
        Column(Modifier.width(290.dp).fillMaxHeight().padding(start = 9.dp, top = 22.dp, end = 24.dp)) {
          Scope(scope, choice, adding)
          Spacer(Modifier.height(30.dp))
          for (line in options.first { it.key == focused }.help) {
            Text(line, style = type.caption, color = Palette.secondary, maxLines = 3, overflow = TextOverflow.Ellipsis)
          }
        }
        val scroll = rememberScrollState()
        Column(
          Modifier.weight(1f).padding(top = 10.dp, end = 6.dp).scrollbar(scroll).verticalScroll(scroll).padding(end = 18.dp),
          verticalArrangement = Arrangement.spacedBy(7.5.dp),
        ) {
          Rows(options)
        }
      }
    } else {
      Column(verticalArrangement = Arrangement.spacedBy(8.5.dp)) {
        Scope(scope, choice, adding)
        SectionLabel("From this network")
        Rows(network)
        SectionLabel("Public resolvers")
        Rows(public)
        SectionLabel("Your own")
        Rows(custom)
      }
    }
  }
}

/** Whose choice is edited, and what it is now; for a network being added, the default it starts from. */
@Composable
private fun Scope(scope: String, choice: Choice, adding: Boolean) {
  val type = LocalLayout.current.type
  Column {
    Text(if (adding) "Adding" else "Editing", style = type.label, color = Palette.mintLight)
    Text(scope, style = type.title, maxLines = 2, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(top = 6.dp))
    Box(Modifier.padding(vertical = 16.dp).fillMaxWidth().height(1.dp).background(Palette.line))
    Text(if (adding) "Default choice" else "Saved choice", style = type.caption, color = Palette.secondary)
    Text(Labels.choice(choice), style = type.heading, maxLines = 3, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(top = 4.dp))
  }
}

/** The three ways to reach a public resolver: the protocol, whether it is encrypted, and where it goes. */
@Composable
fun ProtocolScreen(presetId: String, current: Protocol?, slot: FocusSlot, onBack: () -> Unit, onPick: (Protocol) -> Unit) {
  val preset = Presets.byId(presetId) ?: return
  val layout = LocalLayout.current
  val type = layout.type
  val start = remember { slot.start(current ?: Protocol.PLAIN, Protocol.entries) }
  val destination = 420.dp
  Page(preset.name, onBack, "${preset.note}. Choose a DNS protocol.") {
    if (layout.wide) {
      Row(Modifier.padding(start = 12.dp, top = 26.dp, end = 32.dp, bottom = 10.dp)) {
        Text("Protocol", style = type.label, color = Palette.secondary, modifier = Modifier.weight(1f))
        Text("Destination", style = type.label, color = Palette.secondary, modifier = Modifier.width(destination))
      }
    }
    Column(Modifier.padding(start = if (layout.wide) 9.dp else 0.dp, end = if (layout.wide) 10.dp else 0.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
      for (p in Protocol.entries) {
        val where =
          when (p) {
            Protocol.PLAIN -> preset.ipv4.joinToString(", ")
            Protocol.TLS -> preset.tlsHost
            Protocol.HTTPS -> preset.httpsUrl.removePrefix("https://")
          }
        ActionRow(
          p.title,
          { onPick(p) },
          Modifier.slot(slot, p, start == p),
          detail = if (layout.wide) p.detail else "${p.detail}\n$where",
          radio = p == current,
          aside = if (layout.wide) ({ tone -> Text(where, style = type.text, color = tone.title, maxLines = 2, overflow = TextOverflow.Ellipsis, modifier = Modifier.width(destination)) }) else null,
        )
      }
    }
  }
}
