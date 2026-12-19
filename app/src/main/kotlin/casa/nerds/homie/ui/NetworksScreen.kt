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
import androidx.tv.material3.MaterialTheme
import androidx.tv.material3.Text
import casa.nerds.homie.config.MatchKind

/** Saved networks with their own DNS, then the entry for every other network. */
@Composable
fun NetworksScreen(model: AppModel, onOpen: (Int) -> Unit, onOther: () -> Unit) {
  val first = remember { FocusRequester() }
  LaunchedEffect(Unit) { first.requestFocus() }
  val config = model.config
  val here = config.ruleFor(model.network?.info)
  Column(Modifier.fillMaxSize()) {
    ScreenTitle("Networks", "Each saved network keeps its own DNS. Set one from the home screen while connected to it.")
    Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(6.dp)) {
      config.rules.forEachIndexed { i, rule ->
        ListItem(
          selected = false,
          onClick = { onOpen(i) },
          modifier = (if (i == 0) Modifier.focusRequester(first) else Modifier).onTap { onOpen(i) },
          headlineContent = { Text(if (rule == here) "${rule.label} (connected)" else rule.label, maxLines = 1, overflow = TextOverflow.Ellipsis) },
          supportingContent = { Text(Labels.choice(rule.choice), maxLines = 1, overflow = TextOverflow.Ellipsis) },
          trailingContent = { Chevron() },
        )
      }
      if (config.rules.isEmpty()) {
        Text(
          "No saved network yet.",
          style = MaterialTheme.typography.bodyLarge,
          color = Palette.muted,
          modifier = Modifier.padding(start = 16.dp, bottom = 8.dp),
        )
      }
      ListItem(
        selected = false,
        onClick = onOther,
        modifier = (if (config.rules.isEmpty()) Modifier.focusRequester(first) else Modifier).onTap(onOther),
        headlineContent = { Text("Other networks") },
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
