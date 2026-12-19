package casa.nerds.homie.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.tv.material3.ListItem
import androidx.tv.material3.Switch
import androidx.tv.material3.MaterialTheme
import androidx.tv.material3.Text
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.Alignment
import androidx.compose.ui.graphics.Color
import androidx.tv.material3.Surface
import androidx.tv.material3.SurfaceDefaults
import casa.nerds.homie.config.MatchKind
import casa.nerds.homie.config.Planner

/** The rarely needed settings, kept off the home screen. */
@Composable
fun AdvancedScreen(model: AppModel, onNetworks: () -> Unit, onWifiNames: () -> Unit) {
  val first = remember { FocusRequester() }
  LaunchedEffect(Unit) { first.requestFocus() }
  val config = model.config
  Column(Modifier.fillMaxSize()) {
    ScreenTitle("Advanced")
    Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(12.dp)) {
      ListItem(
        selected = false,
        onClick = onNetworks,
        modifier = Modifier.focusRequester(first).onTap(onNetworks),
        headlineContent = { Text("A DNS per network") },
        supportingContent = {
          Text(
            if (config.rules.isEmpty()) "Off: the same DNS on every network" else if (config.rules.size == 1) "1 network with its own DNS" else "${config.rules.size} networks with their own DNS",
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
          )
        },
        trailingContent = { Chevron() },
      )
      val names = model.wifiNames
      if (names != WifiNames.NOT_ON_WIFI) {
        ListItem(
          selected = false,
          onClick = onWifiNames,
          modifier = Modifier.onTap(onWifiNames),
          headlineContent = { Text("Recognize Wi-Fi by name") },
          supportingContent = {
            when (names) {
              WifiNames.OFF -> Text("Off: networks are told apart by their router. Press to allow the Location permission", maxLines = 2, overflow = TextOverflow.Ellipsis)
              WifiNames.LOCATION_OFF ->
                Text("Allowed, but the ${model.device}'s Location is off, so Android hides the name. Press to open the Location setting", color = Palette.warn, maxLines = 2, overflow = TextOverflow.Ellipsis)
              else -> Text("On: ${model.network?.info?.ssid ?: "waiting for the name"}. Press to change the permission", maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
          },
          trailingContent = { Switch(checked = names == WifiNames.ON, onCheckedChange = null) },
        )
      }
      val u = model.updater
      ListItem(
        selected = false,
        onClick = model::updateAction,
        modifier = Modifier.onTap(model::updateAction),
        headlineContent = { Text("Updates") },
        supportingContent = {
          Column {
            Text(Labels.update(model.update, u.available, u.installedName, u.lastCheck, System.currentTimeMillis()), maxLines = 1, overflow = TextOverflow.Ellipsis)
            model.updateError?.let { Text(it, color = Palette.error, maxLines = 2, overflow = TextOverflow.Ellipsis) }
          }
        },
      )
      if (u.available) {
        val toggle = { model.switchAutomaticUpdates(!model.automaticUpdates) }
        ListItem(
          selected = false,
          onClick = toggle,
          modifier = Modifier.onTap(toggle),
          headlineContent = { Text("Automatic updates") },
          supportingContent = {
            Text(
              if (model.automaticUpdates) "On: checked daily, installed on its own when Android allows it" else "Off: only when you press Updates",
              maxLines = 1,
              overflow = TextOverflow.Ellipsis,
            )
          },
          trailingContent = { Switch(checked = model.automaticUpdates, onCheckedChange = null) },
        )
      }
      DetectedCard(model)
    }
  }
}

/** Saved networks with their own DNS, then the entry for every other network. */
@Composable
fun NetworksScreen(model: AppModel, onOpen: (Int) -> Unit, onOther: () -> Unit) {
  val first = remember { FocusRequester() }
  LaunchedEffect(Unit) { first.requestFocus() }
  val config = model.config
  val info = model.network?.info
  val here = config.ruleFor(info)
  val name = model.network?.name
  // The network the device is on, when it is not saved yet and can be recognized.
  val canAdd = here == null && info?.key() != null && name != null
  Column(Modifier.fillMaxSize()) {
    ScreenTitle("A DNS per network", "A saved network keeps its own DNS; every other network uses the common one.")
    Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(6.dp)) {
      if (canAdd) {
        val add = {
          model.addThisNetwork()?.let(onOpen)
          Unit
        }
        ListItem(
          selected = false,
          onClick = add,
          modifier = Modifier.focusRequester(first).onTap(add),
          headlineContent = { Text("Give $name its own DNS") },
          supportingContent = { Text("The network you are on now", maxLines = 1, overflow = TextOverflow.Ellipsis) },
          trailingContent = { Text("+", style = MaterialTheme.typography.headlineMedium) },
        )
      }
      config.rules.forEachIndexed { i, rule ->
        ListItem(
          selected = false,
          onClick = { onOpen(i) },
          modifier = (if (i == 0 && !canAdd) Modifier.focusRequester(first) else Modifier).onTap { onOpen(i) },
          headlineContent = { Text(if (rule == here) "${rule.label} (connected)" else rule.label, maxLines = 1, overflow = TextOverflow.Ellipsis) },
          supportingContent = { Text(Labels.choice(rule.choice), maxLines = 1, overflow = TextOverflow.Ellipsis) },
          trailingContent = { Chevron() },
        )
      }
      if (config.rules.isEmpty()) {
        Text(
          "No network saved yet.",
          style = MaterialTheme.typography.bodyLarge,
          color = Palette.muted,
          modifier = Modifier.padding(start = 16.dp, bottom = 8.dp),
        )
      }
      ListItem(
        selected = false,
        onClick = onOther,
        modifier = (if (config.rules.isEmpty() && !canAdd) Modifier.focusRequester(first) else Modifier).onTap(onOther),
        headlineContent = { Text(if (config.rules.isEmpty()) "Every network" else "Other networks") },
        supportingContent = { Text(Labels.choice(config.other), maxLines = 1, overflow = TextOverflow.Ellipsis) },
        trailingContent = { Chevron() },
      )
    }
  }
}

/** One saved network: change its DNS, or forget it. */
@Composable
fun NetworkScreen(model: AppModel, index: Int, onPicker: () -> Unit, onForget: () -> Unit) {
  val rule = model.config.rules.getOrNull(index) ?: return
  val first = remember { FocusRequester() }
  LaunchedEffect(Unit) { first.requestFocus() }
  val how =
    when (rule.kind) {
      MatchKind.WIFI -> "Recognized by its Wi-Fi name"
      MatchKind.ROUTER -> "Recognized by its router's address"
      MatchKind.ETHERNET -> "Any wired network"
    }
  Column(Modifier.fillMaxSize()) {
    ScreenTitle(rule.label, how)
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
      ListItem(
        selected = false,
        onClick = onPicker,
        modifier = Modifier.focusRequester(first).onTap(onPicker),
        headlineContent = { Text("DNS server") },
        supportingContent = { Text(Labels.choice(rule.choice), maxLines = 1, overflow = TextOverflow.Ellipsis) },
        trailingContent = { Chevron() },
      )
      ListItem(
        selected = false,
        onClick = onForget,
        modifier = Modifier.onTap(onForget),
        headlineContent = { Text("Forget this network", color = Palette.error) },
        supportingContent = { Text("It then uses the entry for other networks") },
      )
    }
  }
}

/** Below this width the two columns stack. */
val NARROW = 600.dp

@Composable
fun Chevron() {
  Text("›", style = MaterialTheme.typography.headlineMedium)
}

/** What the network offers, and what the current choice does with it. Information only: not focusable. */
@Composable
fun DetectedCard(model: AppModel) {
  val network = model.network
  Surface(
    modifier = Modifier.fillMaxWidth(),
    shape = RoundedCornerShape(12.dp),
    colors = SurfaceDefaults.colors(containerColor = Palette.surface),
  ) {
    Column(Modifier.padding(horizontal = 20.dp, vertical = 16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
      Text(
        if (network == null) "No network connection" else "DNS servers offered by ${network.name}",
        style = MaterialTheme.typography.titleSmall,
        color = Palette.muted,
      )
      network?.info?.router?.let { Text("Router $it", style = MaterialTheme.typography.bodyMedium, color = Palette.muted) }
      val rows = network?.let { Planner.annotate(model.choiceOf(Target.Here), it.dns) }.orEmpty()
      if (network != null && rows.isEmpty()) Text("None", style = MaterialTheme.typography.bodyMedium)
      for (d in rows.take(4)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
          Text(
            d.address,
            style = MaterialTheme.typography.bodyLarge,
            color = if (d.used) Palette.text else Palette.muted,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f),
          )
          Spacer(Modifier.width(12.dp))
          // While off the TV uses all of them itself; the tag tells what turning on would do.
          val why = if (d.used && !model.running) "selected" else d.why
          Tag(why, if (d.used) Palette.ok else Palette.muted)
        }
      }
    }
  }
}

@Composable
fun Tag(text: String, color: Color) {
  Box(Modifier.background(color.copy(alpha = 0.14f), RoundedCornerShape(8.dp)).padding(horizontal = 10.dp, vertical = 2.dp)) {
    Text(text, style = MaterialTheme.typography.labelMedium, color = color)
  }
}
