package casa.nerds.homie.ui

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.tv.material3.Text
import casa.nerds.homie.dns.QueryEntry
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

// The columns of a row on a wide screen; the name takes what is left.
private val TIME = 128.dp
private val TYPE = 110.dp
private val RESULT = 150.dp
private val LATENCY = 84.dp

/**
 * The lookups forwarded since HomieDNS was turned on: the counters above, then the last 100, the
 * newest first, each opening on its answer records. A row keeps its place under the eyes while
 * new ones arrive above it, and its focus; when the row with the focus leaves the last 100, the
 * oldest one left takes it. Nothing here is kept once HomieDNS is off.
 */
@Composable
fun RecentScreen(model: AppModel, onBack: () -> Unit) {
  val layout = LocalLayout.current
  val type = layout.type
  val status = model.status
  val recent = status.recent
  val clock = remember { SimpleDateFormat("HH:mm:ss", Locale.getDefault()) }
  val list = rememberLazyListState()
  var open by remember { mutableStateOf<Long?>(null) }
  // The row that has the focus, and the row that should get it as soon as it is on screen.
  var held by remember { mutableStateOf<Long?>(null) }
  var wanted by remember { mutableStateOf(recent.firstOrNull()?.id) }
  val target = remember { FocusRequester() }
  var inList by remember { mutableStateOf(false) }
  // Decided while the row that leaves the last 100 still has the focus: once it is gone the
  // focus has already left the list, and nothing tells that from the user moving it away.
  val heir = remember(recent) { if (inList && held != null && recent.isNotEmpty() && recent.none { it.id == held }) recent.last().id else null }
  LaunchedEffect(recent) {
    when {
      recent.isEmpty() -> held = null
      heir != null -> {
        list.scrollToItem(recent.lastIndex)
        wanted = heir
      }
      // Nobody is reading a row: the top of the list follows the newest lookup.
      !inList && wanted == null && list.firstVisibleItemIndex <= 1 -> list.scrollToItem(0)
    }
  }
  // The first lookup after an empty list takes the focus from the Done button.
  LaunchedEffect(recent.isEmpty()) { if (recent.isNotEmpty() && held == null) wanted = recent.first().id }

  val counters = "${Labels.count(status.queries, "query", "queries")} · ${status.failures} failed · Last 100 kept in memory only"
  Page("Recent queries", onBack, if (status.queries == 0) "The last 100 queries stay in memory only." else counters, scrolls = false) {
    if (recent.isEmpty()) {
      Column(Modifier.fillMaxSize(), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) {
        Icon(Glyph.RECENT, Palette.mintLight, size = 52.dp)
        Spacer(Modifier.height(20.dp))
        Text("No queries yet", style = type.page)
        Spacer(Modifier.height(8.dp))
        Text(
          if (model.running) "Open an app on this ${model.device} to see its lookups here." else "Turn HomieDNS on to see lookups here.",
          style = type.text,
          color = Palette.secondary,
          textAlign = TextAlign.Center,
        )
        Spacer(Modifier.height(28.dp))
        val done = remember { FocusRequester() }
        LaunchedEffect(Unit) { done.requestFocus() }
        PillButton("Done", onBack, Modifier.focusRequester(done))
      }
      return@Page
    }
    Row(Modifier.fillMaxWidth().padding(end = if (layout.wide) 17.dp else 0.dp).offset(y = if (layout.wide) (-10).dp else 0.dp), horizontalArrangement = Arrangement.End) {
      PillButton("Clear", { model.clearRecent() }, Modifier.onFocusChanged { if (it.isFocused) held = null })
    }
    if (layout.wide) {
      Row(Modifier.padding(start = 25.dp, end = 68.dp, bottom = 6.dp)) {
        Text("Time", style = type.caption, color = Palette.secondary, modifier = Modifier.width(TIME))
        Text("Domain", style = type.caption, color = Palette.secondary, modifier = Modifier.weight(1f))
        Text("Type", style = type.caption, color = Palette.secondary, modifier = Modifier.width(TYPE))
        Text("Result", style = type.caption, color = Palette.secondary, modifier = Modifier.width(RESULT))
        Text("Latency", style = type.caption, color = Palette.secondary, textAlign = TextAlign.End, modifier = Modifier.width(LATENCY))
      }
    } else {
      Spacer(Modifier.height(12.dp))
    }
    LazyColumn(
      Modifier.fillMaxSize().padding(start = if (layout.wide) 10.dp else 0.dp, end = if (layout.wide) 12.dp else 0.dp).onFocusChanged { inList = it.hasFocus },
      state = list,
      verticalArrangement = Arrangement.spacedBy(if (layout.wide) 4.5.dp else 7.5.dp),
    ) {
      // A number the VPN process gives each lookup: two can share a time, a name and a type.
      items(recent, key = { it.id }) { e ->
        val wants = e.id == wanted
        if (wants) {
          LaunchedEffect(Unit) {
            target.requestFocus()
            wanted = null
          }
        }
        QueryRow(
          e,
          clock.format(Date(e.atMillis)),
          open == e.id,
          { open = if (open == e.id) null else e.id },
          (if (wants) Modifier.focusRequester(target) else Modifier).onFocusChanged { if (it.isFocused) held = e.id },
        )
      }
    }
  }
}

@Composable
private fun QueryRow(e: QueryEntry, time: String, open: Boolean, onClick: () -> Unit, modifier: Modifier) {
  val layout = LocalLayout.current
  val type = layout.type
  val source = remember { MutableInteractionSource() }
  val focused by source.collectIsFocusedAsState()
  val focus by animateFloatAsState(if (focused) 1f else 0f, motion(Motion.FOCUS), label = "focus")
  val tone = Tone(focus)
  val result = lerp(if (e.ok) Palette.text else Palette.error, if (e.ok) Palette.onFocus else Palette.onFocusDestructive, focus)
  val records = lerp(Palette.mintLight, Color(0xFF09594C), focus)
  // The stripes follow the lookup, not its place, so they do not flip when one arrives on top.
  val base =
    when {
      open -> Palette.elevated
      !layout.wide || e.id % 2 == 0L -> Palette.surface
      else -> Color.Transparent
    }
  Column(
    modifier
      .fillMaxWidth()
      .heightIn(min = if (layout.wide) 45.5.dp else 84.dp)
      .drawBehind { surface(base, focus, if (layout.wide) 11.dp else 13.dp) }
      .press(source, onClick = onClick)
      .semantics { stateDescription = if (open) "Open" else "Closed" }
      .padding(horizontal = if (layout.wide) 15.dp else 17.dp, vertical = if (layout.wide) 9.dp else 14.dp)
  ) {
    if (layout.wide) {
      Row(verticalAlignment = Alignment.CenterVertically) {
        Text(time, style = type.caption, color = tone.detail, modifier = Modifier.width(TIME))
        Text(e.name, style = type.caption.copy(fontWeight = FontWeight.Bold), color = tone.title, maxLines = if (open) 3 else 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f).padding(end = 12.dp))
        Text(e.type, style = type.caption, color = tone.detail, modifier = Modifier.width(TYPE))
        Text(e.outcome, style = type.caption, color = result, maxLines = if (open) 3 else 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.width(RESULT))
        Text("${e.millis} ms", style = type.caption, color = tone.detail, textAlign = TextAlign.End, maxLines = 1, modifier = Modifier.width(LATENCY))
        Spacer(Modifier.width(22.dp))
        Icon(if (open) Glyph.UP else Glyph.DOWN, tone.mark, size = 19.dp)
      }
    } else {
      // In one column the name has a line of its own, and the rest goes under it.
      Row(verticalAlignment = Alignment.CenterVertically) {
        Text(e.name, style = type.title, color = tone.title, maxLines = if (open) 4 else 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
        Spacer(Modifier.width(12.dp))
        Icon(if (open) Glyph.UP else Glyph.DOWN, tone.mark, size = 20.dp)
      }
      Row(Modifier.padding(top = 6.dp)) {
        Text("$time · ${e.type} · ", style = type.caption, color = tone.detail)
        Text(e.outcome, style = type.caption, color = result, maxLines = if (open) 3 else 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
        Text("${e.millis} ms", style = type.caption, color = tone.detail, modifier = Modifier.padding(start = 8.dp))
      }
    }
    if (open) {
      // The answer's records and their TTL, under the row they belong to.
      Column(Modifier.padding(start = if (layout.wide) TIME else 0.dp, top = 8.dp, bottom = 4.dp)) {
        if (e.answers.isEmpty()) Text("No records", style = type.caption, color = tone.detail)
        for (line in e.answers) Text(line, style = type.caption, color = records)
      }
    }
  }
}
