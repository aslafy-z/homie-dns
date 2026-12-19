package casa.nerds.homie.ui

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.tv.material3.Button
import androidx.tv.material3.ButtonDefaults
import androidx.tv.material3.ListItem
import androidx.tv.material3.MaterialTheme
import androidx.tv.material3.Surface
import androidx.tv.material3.SurfaceDefaults
import androidx.tv.material3.Text
import casa.nerds.homie.R
import casa.nerds.homie.config.Planner
import casa.nerds.homie.update.UpdateState
import casa.nerds.homie.vpn.State

@Composable
fun HomeScreen(
  model: AppModel,
  initialFocus: Int,
  onToggle: () -> Unit,
  onPicker: () -> Unit,
  onRecent: () -> Unit,
  onAdvanced: () -> Unit,
) {
  val toggle = remember { FocusRequester() }
  val dns = remember { FocusRequester() }
  val recent = remember { FocusRequester() }
  val advanced = remember { FocusRequester() }
  LaunchedEffect(Unit) {
    when (initialFocus) {
      HOME_DNS -> dns
      HOME_RECENT -> recent
      HOME_ADVANCED -> advanced
      else -> toggle
    }.requestFocus()
  }
  val status = model.status
  val running = model.running

  @Composable
  fun StatusPane(modifier: Modifier) {
    Column(modifier) {
      val (word, dot) =
        when {
          status.state == State.STARTING -> "Starting" to Palette.warn
          status.state == State.ERROR -> (if (running) "Needs attention" else "Off") to Palette.error
          running -> "On" to Palette.ok
          else -> "Off" to Palette.muted
        }
      Row(verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.size(22.dp).background(dot, CircleShape))
        Spacer(Modifier.width(16.dp))
        Text(word, style = MaterialTheme.typography.displaySmall)
      }
      Spacer(Modifier.height(12.dp))
      val detail =
        when {
          status.message.isNotEmpty() -> status.message
          status.state == State.ON -> "Every lookup on this ${model.device} goes to"
          status.state == State.STARTING -> "Setting up the connection."
          else -> "The ${model.device} asks the DNS servers its network hands out, IPv6 ones included."
        }
      Text(
        detail,
        style = MaterialTheme.typography.bodyLarge,
        color = if (status.message.isNotEmpty()) Palette.warn else Palette.muted,
        maxLines = 3,
        overflow = TextOverflow.Ellipsis,
      )
      if (status.state == State.ON) {
        Text(status.upstream, style = MaterialTheme.typography.titleLarge, maxLines = 2, overflow = TextOverflow.Ellipsis)
        if (status.scope.isNotEmpty()) {
          Text("Saved for ${status.scope}", style = MaterialTheme.typography.bodyMedium, color = Palette.muted, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
      }
      Spacer(Modifier.height(28.dp))
      Button(
        onClick = onToggle,
        modifier = Modifier.focusRequester(toggle).onTap(onToggle),
        contentPadding = ButtonDefaults.ContentPadding,
      ) {
        Text(if (running) "Turn off" else "Turn on", style = MaterialTheme.typography.titleMedium, modifier = Modifier.padding(horizontal = 12.dp, vertical = 4.dp))
      }
    }
  }

  @Composable
  fun ActionsPane(modifier: Modifier) {
    Column(modifier, verticalArrangement = Arrangement.spacedBy(12.dp)) {
      ListItem(
        selected = false,
        onClick = onPicker,
        modifier = Modifier.focusRequester(dns).onTap(onPicker),
        headlineContent = { Text(model.titleOf(Target.Here), maxLines = 1, overflow = TextOverflow.Ellipsis) },
        supportingContent = { Text(Labels.choice(model.choiceOf(Target.Here)), maxLines = 1, overflow = TextOverflow.Ellipsis) },
        trailingContent = { Chevron() },
      )
      ListItem(
        selected = false,
        onClick = onRecent,
        modifier = Modifier.focusRequester(recent).onTap(onRecent),
        headlineContent = { Text("Recent queries") },
        supportingContent = {
          Text(
            if (status.queries == 0) "Shows each lookup while Homie DNS is on"
            else "${Labels.count(status.queries, "query", "queries")} · ${status.failures} failed",
          )
        },
        trailingContent = { Chevron() },
      )
      // Only while an update waits for a press: install it, from the home screen.
      (model.update as? UpdateState.Ready)?.let { ready ->
        ListItem(
          selected = false,
          onClick = model::updateAction,
          modifier = Modifier.onTap(model::updateAction),
          headlineContent = { Text("Update ready", color = Palette.accent) },
          supportingContent = { Text("Version ${ready.release.versionName} · press to install", maxLines = 1, overflow = TextOverflow.Ellipsis) },
        )
      }
      ListItem(
        selected = false,
        onClick = onAdvanced,
        modifier = Modifier.focusRequester(advanced).onTap(onAdvanced),
        headlineContent = { Text("Advanced") },
        supportingContent = { Text("A DNS per network, updates, network details", maxLines = 1, overflow = TextOverflow.Ellipsis) },
        trailingContent = { Chevron() },
      )
    }
  }

  BoxWithConstraints(Modifier.fillMaxSize()) {
    if (maxWidth < NARROW) {
      // Phones in portrait: one scrolling column.
      Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState())) {
        Brand()
        Spacer(Modifier.height(24.dp))
        StatusPane(Modifier.fillMaxWidth())
        Spacer(Modifier.height(32.dp))
        ActionsPane(Modifier.fillMaxWidth())
      }
    } else {
      // The system shows "VPN is connected" in the top right corner for a few seconds after
      // turning on: the title band keeps that corner empty, so the toast never covers a control.
      Column(Modifier.fillMaxSize()) {
        Brand()
        Spacer(Modifier.height(TOAST_CLEARANCE))
        Row(Modifier.fillMaxWidth().weight(1f), horizontalArrangement = Arrangement.spacedBy(56.dp), verticalAlignment = Alignment.CenterVertically) {
          StatusPane(Modifier.weight(1f))
          ActionsPane(Modifier.weight(1.2f))
        }
      }
    }
  }
}

/** Below this width the two columns stack. */
val NARROW = 600.dp

/** Room under the title for the system's VPN toast (about 110 dp tall from the top edge). */
private val TOAST_CLEARANCE = 40.dp

@Composable
private fun Brand() {
  Row(verticalAlignment = Alignment.CenterVertically) {
    Image(painterResource(R.drawable.ic_launcher_foreground), contentDescription = null, modifier = Modifier.size(56.dp))
    Text("Homie DNS", style = MaterialTheme.typography.headlineSmall, color = Palette.text)
  }
}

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
