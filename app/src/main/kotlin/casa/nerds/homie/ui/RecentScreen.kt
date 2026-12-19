package casa.nerds.homie.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.tv.material3.MaterialTheme
import androidx.tv.material3.OutlinedButton
import androidx.tv.material3.Text
import casa.nerds.homie.dns.QueryEntry
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
fun RecentScreen(model: AppModel) {
  val status = model.status
  val recent = status.recent
  val first = remember { FocusRequester() }
  LaunchedEffect(recent.isEmpty()) { if (recent.isNotEmpty()) first.requestFocus() }
  val clock = remember { SimpleDateFormat("HH:mm:ss", Locale.getDefault()) }
  // The open row, by what identifies a lookup: new ones arrive on top and shift the indexes.
  var open by remember { mutableStateOf<Triple<Long, String, String>?>(null) }

  Column(Modifier.fillMaxSize()) {
    Row(verticalAlignment = Alignment.Top) {
      Column(Modifier.weight(1f)) {
        ScreenTitle(
          "Recent queries",
          if (status.queries == 0) "The last 100, in memory only, never on disk"
          else "${Labels.count(status.queries, "query", "queries")} · ${status.failures} failed · last 100 kept in memory only",
        )
      }
      if (recent.isNotEmpty()) OutlinedButton(onClick = { model.clearRecent() }, modifier = Modifier.onTap { model.clearRecent() }) { Text("Clear", style = MaterialTheme.typography.titleMedium) }
    }
    if (recent.isEmpty()) {
      Text(
        if (model.running) "No lookups yet. Open an app and they show up here." else "Turn Homie DNS on to see the TV's lookups here.",
        style = MaterialTheme.typography.bodyLarge,
        color = Palette.muted,
        modifier = Modifier.padding(top = 24.dp),
      )
      return@Column
    }
    BoxWithConstraints {
      val narrow = maxWidth < NARROW
      LazyColumn(verticalArrangement = Arrangement.spacedBy(2.dp)) {
        itemsIndexed(recent) { i, e ->
          val key = Triple(e.atMillis, e.name, e.type)
          QueryRow(e, clock, narrow, open == key, { open = if (open == key) null else key }, if (i == 0) Modifier.focusRequester(first) else Modifier)
        }
      }
    }
  }
}

@Composable
private fun QueryRow(e: QueryEntry, clock: SimpleDateFormat, narrow: Boolean, expanded: Boolean, onClick: () -> Unit, modifier: Modifier) {
  val source = remember { MutableInteractionSource() }
  val focused by source.collectIsFocusedAsState()
  val rowModifier =
    modifier
      .fillMaxWidth()
      .clickable(interactionSource = source, indication = null, onClick = onClick)
      .background(if (focused) Palette.surfaceHigh else Palette.background, RoundedCornerShape(8.dp))
      .padding(horizontal = if (narrow) 8.dp else 16.dp, vertical = 6.dp)
  val body = MaterialTheme.typography.bodyLarge
  Column(rowModifier) {
    if (narrow) {
      // A phone in portrait: the name on its own line, the rest below it.
      Text(e.name, style = body, maxLines = if (expanded) 3 else 1, overflow = TextOverflow.Ellipsis)
      Row {
        val small = MaterialTheme.typography.bodyMedium
        Text("${clock.format(Date(e.atMillis))} · ${e.type} · ", style = small, color = Palette.muted)
        Text(e.outcome, style = small, color = if (e.ok) Palette.text else Palette.error, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
        Text("${e.millis} ms", style = small, color = Palette.muted)
      }
    } else {
      Row(verticalAlignment = Alignment.CenterVertically) {
        Text(clock.format(Date(e.atMillis)), style = body, color = Palette.muted, modifier = Modifier.width(110.dp))
        Text(e.name, style = body, maxLines = if (expanded) 3 else 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
        Text(e.type, style = body, color = Palette.muted, modifier = Modifier.width(84.dp))
        Text(e.outcome, style = body, color = if (e.ok) Palette.text else Palette.error, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.width(200.dp))
        Text("${e.millis} ms", style = body, color = Palette.muted, textAlign = TextAlign.End, modifier = Modifier.width(90.dp))
      }
    }
    if (expanded) {
      // The answer's records, under the row they belong to.
      Column(Modifier.padding(start = if (narrow) 8.dp else 110.dp, top = 4.dp, bottom = 4.dp)) {
        if (e.answers.isEmpty()) Text("No records", style = MaterialTheme.typography.bodyMedium, color = Palette.muted)
        for (line in e.answers) Text(line, style = MaterialTheme.typography.bodyMedium, color = Palette.accent)
      }
    }
  }
}
