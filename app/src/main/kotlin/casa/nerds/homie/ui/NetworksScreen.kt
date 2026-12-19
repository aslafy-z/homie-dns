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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.tv.material3.Text
import casa.nerds.homie.config.MatchKind
import casa.nerds.homie.config.NetworkRule
import casa.nerds.homie.config.Planner

/** The rarely needed settings, and what the network offers, kept off the home screen. */
@Composable
fun AdvancedScreen(model: AppModel, slot: FocusSlot, onBack: () -> Unit, onNetworks: () -> Unit, onWifiNames: () -> Unit, onSetup: () -> Unit) {
  val layout = LocalLayout.current
  val type = layout.type
  val config = model.config
  val names = model.wifiNames
  val updater = model.updater
  val keys = listOfNotNull("networks", "wifi".takeIf { names != WifiNames.NOT_ON_WIFI }, "updates", "automatic".takeIf { updater.available }, "setup")
  val start = remember { slot.start("networks", keys) }

  @Composable
  fun Rows() {
    ActionRow(
      "A DNS per network",
      onNetworks,
      Modifier.slot(slot, "networks", start == "networks"),
      detail =
        when (config.rules.size) {
          0 -> "Same DNS on every network"
          1 -> "1 network with its own DNS"
          else -> "${config.rules.size} networks with their own DNS"
        },
      glyph = Glyph.NETWORK.takeIf { !layout.wide },
      trail = Trail.MORE,
    )
    if (names != WifiNames.NOT_ON_WIFI) {
      ActionRow(
        "Recognize Wi-Fi by name",
        onWifiNames,
        Modifier.slot(slot, "wifi", start == "wifi"),
        detail =
          when (names) {
            WifiNames.OFF ->
              if (model.config.wifiNames) "Off · Networks are told apart by their router. Press to allow Location access."
              else "Off · Networks are told apart by their router."
            WifiNames.LOCATION_OFF -> "On, but Location is off on this ${model.device}, so Android hides the name. Turn Location on in the settings, or press to turn this off."
            else -> "On · ${model.network?.info?.ssid ?: "Waiting for the name"}"
          },
        detailColor = if (names == WifiNames.LOCATION_OFF) Palette.warning else Palette.secondary,
        glyph = Glyph.WIFI.takeIf { !layout.wide },
        trail = if (names == WifiNames.ON) Trail.SWITCH_ON else Trail.SWITCH_OFF,
      )
    }
    ActionRow(
      "Updates",
      model::updateAction,
      Modifier.slot(slot, "updates", start == "updates"),
      detail = Labels.update(model.update, updater.available, updater.installedName, updater.lastCheck, System.currentTimeMillis()),
      glyph = Glyph.UPDATE.takeIf { !layout.wide },
    )
    model.updateError?.let { Text(it, style = type.caption, color = Palette.error, maxLines = 3, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(horizontal = 22.dp)) }
    if (updater.available) {
      ActionRow(
        "Automatic updates",
        { model.switchAutomaticUpdates(!model.automaticUpdates) },
        Modifier.slot(slot, "automatic", start == "automatic"),
        detail = if (model.automaticUpdates) "On · Checked daily, installed on its own when Android allows it" else "Off · Only when you press Updates",
        glyph = Glyph.AUTO.takeIf { !layout.wide },
        trail = if (model.automaticUpdates) Trail.SWITCH_ON else Trail.SWITCH_OFF,
      )
    }
    ActionRow(
      "Android permissions",
      onSetup,
      Modifier.slot(slot, "setup", start == "setup"),
      detail = Setup.summary(model.steps),
      glyph = Glyph.ADVANCED.takeIf { !layout.wide },
      trail = Trail.MORE,
    )
  }

  Page("Advanced", onBack) {
    if (layout.wide) {
      Row(Modifier.fillMaxSize()) {
        Column(Modifier.weight(0.585f).fillMaxHeight().padding(start = 9.dp).verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(10.dp)) { Rows() }
        Spacer(Modifier.width(27.dp))
        Offered(model, Modifier.weight(0.415f).padding(end = 10.dp))
      }
    } else {
      Column(verticalArrangement = Arrangement.spacedBy(8.5.dp)) {
        Rows()
        Spacer(Modifier.height(8.dp))
        Offered(model, Modifier.fillMaxWidth())
      }
    }
  }
}

/**
 * The DNS servers the network offers and what the choice does with each. "In use" means the
 * running tunnel forwards to it, not that it answered; while off, "Selected" says what turning on
 * would use. Information only: nothing here takes the focus.
 */
@Composable
private fun Offered(model: AppModel, modifier: Modifier) {
  val type = LocalLayout.current.type
  val network = model.network
  val phase = model.phase
  Column(modifier.background(Palette.surface, RoundedCornerShape(21.dp)).padding(horizontal = 26.dp, vertical = 24.dp)) {
    if (network == null) {
      Icon(Glyph.WARNING, Palette.warning, size = 32.dp)
      Text("No network", style = type.title, modifier = Modifier.padding(top = 18.dp, bottom = 10.dp))
      Text("Connect to Wi-Fi or Ethernet to see the DNS servers offered here.", style = type.text, color = Palette.secondary)
      return@Column
    }
    Row(verticalAlignment = Alignment.CenterVertically) {
      val mark =
        when {
          network.info.wifi -> Glyph.WIFI
          network.info.ethernet -> Glyph.ETHERNET
          else -> Glyph.NETWORK
        }
      Icon(mark, Palette.mintLight, size = 28.dp)
      Spacer(Modifier.width(12.dp))
      Text(network.name, style = type.title, maxLines = 2, overflow = TextOverflow.Ellipsis)
    }
    network.info.router?.let { Text("Router · $it", style = type.caption, color = Palette.secondary, modifier = Modifier.padding(top = 8.dp)) }
    Box(Modifier.padding(vertical = 18.dp).fillMaxWidth().height(1.dp).background(Palette.line))
    Text("DNS from this network", style = type.heading)
    if (phase == Phase.TROUBLE) Text(model.status.message, style = type.caption, color = Palette.warning, modifier = Modifier.padding(top = 6.dp))
    val rows = Planner.annotate(model.choiceOf(Target.Here), network.dns)
    if (rows.isEmpty()) Text("None", style = type.text, color = Palette.secondary, modifier = Modifier.padding(top = 14.dp))
    for (d in rows.take(SHOWN)) {
      Text(d.address, style = type.text, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(top = 14.dp))
      Text(Labels.offered(d, phase == Phase.ON), style = type.caption, color = if (d.used) Palette.mintLight else Palette.secondary)
    }
    if (rows.size > SHOWN) Text("and ${rows.size - SHOWN} more", style = type.caption, color = Palette.secondary, modifier = Modifier.padding(top = 14.dp))
  }
}

/** How many offered servers the card lists: more would run under the edge of a TV screen, out of reach. */
private const val SHOWN = 3

private fun glyphOf(rule: NetworkRule): Glyph =
  when (rule.kind) {
    MatchKind.WIFI -> Glyph.WIFI
    MatchKind.ETHERNET -> Glyph.ETHERNET
    MatchKind.ROUTER -> Glyph.NETWORK
  }

/**
 * The network the device is on, with its own DNS or the way to give it one; the other saved
 * networks and the way to add one the device is not on; then the default choice every other
 * network uses.
 */
@Composable
fun NetworksScreen(model: AppModel, slot: FocusSlot, onBack: () -> Unit, onOpen: (Int) -> Unit, onAdd: () -> Unit, onOther: () -> Unit) {
  val layout = LocalLayout.current
  val type = layout.type
  val config = model.config
  val info = model.network?.info
  val here = config.ruleFor(info)
  val name = model.network?.name
  // The network the device is on, when it is not saved yet and can be recognized.
  val canAdd = here == null && info?.key() != null && name != null
  val keys = config.rules.indices.map { "rule:$it" } + listOfNotNull("add".takeIf { canAdd }, "new", "other")
  val first =
    when {
      here != null -> "rule:${config.rules.indexOf(here)}"
      canAdd -> "add"
      else -> "other"
    }
  val start = remember { slot.start(first, keys) }

  @Composable
  fun Saved(i: Int, rule: NetworkRule) {
    ActionRow(rule.label, { onOpen(i) }, Modifier.slot(slot, "rule:$i", start == "rule:$i"), detail = Labels.choice(rule.choice), glyph = glyphOf(rule), trail = Trail.MORE)
  }

  Page("A DNS per network", onBack, "Use a different DNS server on a saved network.") {
    val scroll = if (layout.wide) Modifier.verticalScroll(rememberScrollState()) else Modifier
    Column(Modifier.then(scroll).padding(horizontal = if (layout.wide) 9.dp else 0.dp), verticalArrangement = Arrangement.spacedBy(8.5.dp)) {
      SectionLabel("Current network")
      when {
        here != null -> Saved(config.rules.indexOf(here), here)
        canAdd ->
          ActionRow(
            "Give $name its own DNS",
            { model.addThisNetwork()?.let(onOpen) },
            Modifier.slot(slot, "add", start == "add"),
            detail = "Not saved yet · It uses the default choice",
            glyph = if (info.wifi) Glyph.WIFI else if (info.ethernet) Glyph.ETHERNET else Glyph.NETWORK,
            trail = Trail.MORE,
          )
        else -> Text(if (info == null) "No network connection." else "This network has no name or router to recognize it by.", style = type.text, color = Palette.secondary, modifier = Modifier.padding(start = 3.dp, bottom = 6.dp))
      }
      SectionLabel("Saved networks")
      for ((i, rule) in config.rules.withIndex()) if (rule != here) Saved(i, rule)
      ActionRow("Add a network", onAdd, Modifier.slot(slot, "new", start == "new"), detail = "By its Wi-Fi name or its router's address", glyph = Glyph.ADD, trail = Trail.MORE)
      SectionLabel("Default choice")
      ActionRow(
        if (config.rules.isEmpty()) "Every network" else "Other networks",
        onOther,
        Modifier.slot(slot, "other", start == "other"),
        detail = Labels.choice(config.other),
        glyph = Glyph.WORLD,
        trail = Trail.MORE,
      )
    }
  }
}

/**
 * One saved network: change its DNS, or forget it. Forgetting removes the DNS entry only, not the
 * Wi-Fi network. [found] says it was already saved when the user went to add it.
 */
@Composable
fun NetworkScreen(model: AppModel, index: Int, slot: FocusSlot, onBack: () -> Unit, onPicker: () -> Unit, onForget: () -> Unit, found: Boolean = false) {
  val rule = model.config.rules.getOrNull(index) ?: return
  val layout = LocalLayout.current
  val start = remember { slot.start("dns", listOf("dns", "forget")) }
  val how =
    when (rule.kind) {
      MatchKind.WIFI -> "Recognized by its Wi-Fi name."
      MatchKind.ROUTER -> "Recognized by its router's address."
      MatchKind.ETHERNET -> "Any wired network."
    }
  Page(rule.label, onBack, if (found) "Already saved. $how" else how) {
    Column(Modifier.padding(horizontal = if (layout.wide) 9.dp else 0.dp, vertical = if (layout.wide) 14.dp else 0.dp), verticalArrangement = Arrangement.spacedBy(11.5.dp)) {
      ActionRow("DNS server", onPicker, Modifier.slot(slot, "dns", start == "dns"), detail = Labels.choice(rule.choice), glyph = Glyph.DNS, trail = Trail.MORE)
      ActionRow("Forget this network", onForget, Modifier.slot(slot, "forget", start == "forget"), detail = "Use the default DNS choice instead.", glyph = Glyph.TRASH, danger = true)
    }
  }
}

/** How to recognize a network to add: by Wi-Fi name, by its router's address, or as Ethernet when no wired rule exists. */
@Composable
fun AddNetworkScreen(model: AppModel, slot: FocusSlot, onBack: () -> Unit, onKind: (MatchKind) -> Unit) {
  val layout = LocalLayout.current
  val wired = model.config.indexOf(MatchKind.ETHERNET, "") < 0
  val kinds = listOfNotNull(MatchKind.WIFI, MatchKind.ROUTER, MatchKind.ETHERNET.takeIf { wired })
  val start = remember { slot.start(MatchKind.WIFI, kinds) }
  // Android shows Wi-Fi names only while names are on, the app may use the location and Location is on.
  val names = model.config.wifiNames && model.locationAllowed && model.locationEnabled
  Page("Add a network", onBack, "Choose how to recognize it.") {
    Column(Modifier.padding(horizontal = if (layout.wide) 9.dp else 0.dp, vertical = if (layout.wide) 14.dp else 0.dp), verticalArrangement = Arrangement.spacedBy(11.5.dp)) {
      ActionRow(
        "Wi-Fi name",
        { onKind(MatchKind.WIFI) },
        Modifier.slot(slot, MatchKind.WIFI, start == MatchKind.WIFI),
        detail = if (names) "Any Wi-Fi network with this name" else "Android hides Wi-Fi names now: see Recognize Wi-Fi by name, under Advanced",
        detailColor = if (names) Palette.secondary else Palette.warning,
        glyph = Glyph.WIFI,
        trail = Trail.MORE,
      )
      ActionRow("Router address", { onKind(MatchKind.ROUTER) }, Modifier.slot(slot, MatchKind.ROUTER, start == MatchKind.ROUTER), detail = "Any network whose router has this IPv4 address", glyph = Glyph.NETWORK, trail = Trail.MORE)
      if (wired) {
        ActionRow("Ethernet", { onKind(MatchKind.ETHERNET) }, Modifier.slot(slot, MatchKind.ETHERNET, start == MatchKind.ETHERNET), detail = "Any wired network", glyph = Glyph.ETHERNET, trail = Trail.MORE)
      }
    }
  }
}
