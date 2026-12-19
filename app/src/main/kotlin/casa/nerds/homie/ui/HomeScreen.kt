package casa.nerds.homie.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.tv.material3.Text
import casa.nerds.homie.update.UpdateState

/** The controls of the home screen, as the focus remembers them. */
enum class Home { SWITCH, FIX, DNS, RECENT, ADVANCED, UPDATE }

/**
 * The home screen: the switch, its state and where the system's DNS goes on one side, the rows
 * that open the other screens on the other. The focus starts on the switch; with two panes Right
 * goes to the first row and Left comes back to the switch. The top right corner stays empty: the
 * system shows its "VPN is connected" toast there (about 300 x 110 dp) and it swallows key presses.
 */
@Composable
fun HomeScreen(model: AppModel, slot: FocusSlot, onToggle: () -> Unit, onFix: () -> Unit, onPicker: () -> Unit, onRecent: () -> Unit, onAdvanced: () -> Unit) {
  val layout = LocalLayout.current
  val type = layout.type
  val status = model.status
  val phase = model.phase
  val ready = model.update is UpdateState.Ready
  val switch = remember { FocusRequester() }
  val dns = remember { FocusRequester() }
  val advanced = remember { FocusRequester() }
  // A warning with a button under it: the setting that lifts a block, or taking the VPN slot back.
  val fix = phase == Phase.BLOCKED || phase == Phase.PAUSED
  val start =
    remember {
      val shown = Home.entries.filter { (it != Home.UPDATE || ready) && (it != Home.FIX || fix) }
      if (slot.key == Home.UPDATE && !ready) Home.ADVANCED else slot.start(Home.SWITCH, shown)
    }
  // The update row goes away once the install starts: the focus it had moves to the row above it.
  LaunchedEffect(ready) { if (!ready && slot.key == Home.UPDATE) advanced.requestFocus() }

  @Composable
  fun Word(modifier: Modifier = Modifier) {
    val word = Labels.state(phase)
    Text(
      word,
      style = if (word.length <= 3) type.state else type.stateLong,
      color =
        when {
          phase == Phase.ON -> Palette.mintLight
          phase == Phase.OFFLINE || phase == Phase.TROUBLE || phase == Phase.BLOCKED || phase == Phase.PAUSED -> Palette.warning
          else -> Palette.text
        },
      modifier = modifier,
    )
  }

  @Composable
  fun Switch(modifier: Modifier = Modifier) {
    val bead =
      when (phase) {
        Phase.ON -> Bead.ON
        Phase.STARTING -> Bead.STARTING
        Phase.OFFLINE, Phase.TROUBLE, Phase.BLOCKED, Phase.PAUSED -> Bead.WARNING
        else -> Bead.OFF
      }
    PowerSwitch(bead, Labels.state(phase), onToggle, modifier.slot(slot, Home.SWITCH, start == Home.SWITCH, switch), width = if (layout.wide) 148.dp else 124.dp)
  }

  @Composable
  fun Destination(toRows: Modifier = Modifier) {
    Text(Labels.explain(phase, model.device, status.message, status.block), style = type.text, color = if (phase.warns) Palette.warning else Palette.secondary, maxLines = 5, overflow = TextOverflow.Ellipsis)
    // The warning comes with the way out of it: the Android setting that lifts the restriction,
    // or, while paused, taking the VPN slot from the other app (never done without this press).
    if (fix) PillButton(if (phase == Phase.PAUSED) Labels.TAKE else Labels.fix(status.block), onFix, toRows.padding(top = 16.dp).slot(slot, Home.FIX, start == Home.FIX))
    if (phase != Phase.ON) return
    val (name, rest) = Labels.destination(status.upstream)
    Spacer(Modifier.height(6.dp))
    Text(name, style = type.resolver, maxLines = 2, overflow = TextOverflow.Ellipsis)
    if (rest.isNotEmpty()) Text(rest, style = type.caption, maxLines = 2, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(top = 4.dp))
    // Only a network saved with a DNS of its own is named here; the common choice has no line.
    if (status.scope.isNotEmpty()) {
      Row(Modifier.padding(top = 18.dp), verticalAlignment = Alignment.CenterVertically) {
        val mark =
          when {
            status.scope.startsWith("Wi-Fi") -> Glyph.WIFI
            status.scope == "Ethernet" -> Glyph.ETHERNET
            else -> Glyph.NETWORK
          }
        Icon(mark, Palette.mintLight, size = 24.dp)
        Spacer(Modifier.width(9.dp))
        Text("Saved for ${status.scope}", style = type.caption, color = Palette.secondary, maxLines = 2, overflow = TextOverflow.Ellipsis)
      }
    }
  }

  @Composable
  fun Rows(toSwitch: Modifier) {
    ActionRow(
      "DNS server",
      onPicker,
      toSwitch.slot(slot, Home.DNS, start == Home.DNS, dns),
      detail = Labels.choice(model.choiceOf(Target.Here)),
      glyph = Glyph.DNS,
      trail = Trail.MORE,
      size = RowSize.HOME,
    )
    ActionRow(
      "Recent queries",
      onRecent,
      toSwitch.slot(slot, Home.RECENT, start == Home.RECENT),
      detail = if (status.queries == 0) "No queries yet" else "${Labels.count(status.queries, "query", "queries")} · ${status.failures} failed",
      glyph = Glyph.RECENT,
      trail = Trail.MORE,
      size = RowSize.HOME,
    )
    ActionRow(
      "Advanced",
      onAdvanced,
      toSwitch.slot(slot, Home.ADVANCED, start == Home.ADVANCED, advanced),
      detail = "A DNS per network, updates, network details",
      glyph = Glyph.ADVANCED,
      trail = Trail.MORE,
      size = RowSize.HOME,
    )
    // Last, and only while an update waits for a press: the way to the rows above never changes.
    if (ready) {
      ActionRow(
        "Update ready · press to install",
        model::updateAction,
        toSwitch.slot(slot, Home.UPDATE, start == Home.UPDATE),
        glyph = Glyph.UPDATE,
        trail = Trail.MORE,
        plain = true,
        size = RowSize.HOME,
      )
    }
  }

  if (layout.wide) {
    BoxWithConstraints(Modifier.fillMaxSize().padding(horizontal = layout.horizontal, vertical = layout.vertical)) {
      val pane = (maxWidth * 0.458f).coerceAtLeast(300.dp)
      Row(Modifier.fillMaxSize()) {
        Column(Modifier.width(pane).fillMaxHeight().padding(start = 10.dp, end = 16.dp)) {
          Spacer(Modifier.height(14.dp))
          Brand()
          Spacer(Modifier.height(78.dp))
          Row(Modifier.padding(start = 12.dp), verticalAlignment = Alignment.CenterVertically) {
            // Right goes to the first row; Up has nowhere to go, nor Down unless a warning has a button.
            Switch(
              Modifier.focusProperties {
                right = dns
                up = FocusRequester.Cancel
                if (!fix) down = FocusRequester.Cancel
              }
            )
            Spacer(Modifier.width(26.dp))
            Word()
          }
          Spacer(Modifier.height(34.dp))
          Column(Modifier.padding(start = 4.dp)) { Destination(Modifier.focusProperties { right = dns }) }
        }
        Column(
          Modifier.weight(1f).fillMaxHeight().padding(top = 94.dp, end = 10.dp).verticalScroll(rememberScrollState()),
          verticalArrangement = Arrangement.spacedBy(9.5.dp),
        ) {
          Rows(Modifier.focusProperties { left = switch })
        }
      }
    }
  } else {
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = layout.horizontal, vertical = layout.vertical)) {
      Brand()
      Spacer(Modifier.height(36.dp))
      Row(Modifier.padding(start = 8.dp, end = 12.dp), verticalAlignment = Alignment.CenterVertically) {
        Word(Modifier.weight(1f))
        Spacer(Modifier.width(16.dp))
        Switch()
      }
      Spacer(Modifier.height(26.dp))
      Column(Modifier.padding(horizontal = 8.dp)) { Destination() }
      Spacer(Modifier.height(64.dp))
      Column(verticalArrangement = Arrangement.spacedBy(8.5.dp)) { Rows(Modifier) }
    }
  }
}

/** The mark and the name, with "DNS" in the logo's mint, as on the TV banner. */
@Composable
private fun Brand() {
  val layout = LocalLayout.current
  Row(verticalAlignment = Alignment.CenterVertically) {
    Mark(if (layout.wide) 49.dp else 42.dp)
    Spacer(Modifier.width(9.dp))
    Text(
      buildAnnotatedString {
        append("Homie")
        withStyle(SpanStyle(color = Palette.mintLight)) { append("DNS") }
      },
      style = layout.type.wordmark,
      modifier = Modifier.semantics { heading() },
    )
  }
}
