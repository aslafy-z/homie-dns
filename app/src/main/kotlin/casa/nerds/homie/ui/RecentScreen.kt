package casa.nerds.homie.ui

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.relocation.BringIntoViewRequester
import androidx.compose.foundation.relocation.bringIntoViewRequester
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.input.InputMode
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalInputModeManager
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.tv.material3.Text
import casa.nerds.homie.dns.QueryEntry
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch

// The columns of the table, and the room a row keeps at each end; the name takes what is left.
private val TYPE = 72.dp
private val RESULT = 118.dp
private val LATENCY = 78.dp
private val CHEVRON = 19.dp
private val EDGE = 16.dp

/** From the latency to the end of a row: what the table's own lines leave free there too. */
private val TAIL = 12.dp + CHEVRON + EDGE
private val RADIUS = 17.dp

/** The room a row of the single column keeps on each side. */
private val INSET = 10.dp

/** The column of the counters, and the width the table needs beside it. */
private val SIDE = 208.dp
private val TABLE = 520.dp

/**
 * The lookups forwarded since HomieDNS was turned on. With two panes the counters and Clear
 * stand in a column on the left and the last 100 are a table on the right, the newest first,
 * each row opening in place on its answer records; in one column the counters and Clear are
 * above rows of two lines. A row keeps its place under the eyes while new ones arrive above
 * it, and its focus; when the row with the focus leaves the last 100, the oldest one left takes
 * it. Left goes from any row to Clear, and Right from Clear back to the row the focus came
 * from (Up on the first row and Down in one column). The list and the counts of the session
 * are kept in memory only.
 */
@Composable
fun RecentScreen(model: AppModel, onBack: () -> Unit) {
  val layout = LocalLayout.current
  val type = layout.type
  val status = model.status
  val recent = status.recent
  val clock = remember { SimpleDateFormat("HH:mm:ss", Locale.getDefault()) }
  val list = rememberLazyListState()
  val scope = rememberCoroutineScope()
  val touch = LocalInputModeManager.current.inputMode == InputMode.Touch
  var open by remember { mutableStateOf<Long?>(null) }
  // Which of the open row's answers show, where they go a page at a time.
  var page by remember { mutableStateOf(0) }
  // The row that has the focus, and the row that should get it as soon as it is on screen.
  var held by remember { mutableStateOf<Long?>(null) }
  var wanted by remember { mutableStateOf(recent.firstOrNull()?.id) }
  val target = remember { FocusRequester() }
  var inList by remember { mutableStateOf(false) }
  // The row the focus was on last, where it returns from Clear.
  var origin by remember { mutableStateOf<Long?>(null) }
  val clear = remember { FocusRequester() }
  var onClear by remember { mutableStateOf(false) }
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
      // Nobody is reading a row or its answers: the top of the list follows the newest lookup.
      !inList && wanted == null && open == null && list.firstVisibleItemIndex <= 1 -> list.scrollToItem(0)
    }
  }
  // The first lookup after an empty list takes the focus from the Done button.
  LaunchedEffect(recent.isEmpty()) { if (recent.isNotEmpty() && held == null) wanted = recent.first().id }

  /** From Clear to the row the focus came from, or to the oldest one left when that row is gone. */
  fun toList() {
    val id = recent.firstOrNull { it.id == origin }?.id ?: recent.lastOrNull()?.id ?: return
    scope.launch {
      if (list.layoutInfo.visibleItemsInfo.none { it.key == id }) list.scrollToItem(recent.indexOfFirst { it.id == id })
      wanted = id
    }
  }

  @Composable
  fun Clear(modifier: Modifier, pill: Boolean) {
    val back = if (layout.wide) Key.DirectionRight else Key.DirectionDown
    ClearButton(
      { model.clearRecent() },
      pill,
      modifier
        .focusRequester(clear)
        .onFocusChanged {
          onClear = it.isFocused
          if (it.isFocused) held = null
        }
        .onPreviewKeyEvent {
          if (it.key != back) return@onPreviewKeyEvent false
          if (it.type == KeyEventType.KeyDown) toList()
          true
        },
    )
  }

  @Composable
  fun Empty() {
    Column(Modifier.fillMaxSize(), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) {
      Icon(Glyph.RECENT, Palette.mintLight, size = 52.dp)
      Spacer(Modifier.height(20.dp))
      Text(if (status.queries == 0) "No queries yet" else "No queries since Clear", style = type.page, textAlign = TextAlign.Center)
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
  }

  @Composable
  fun Lookups(table: Boolean) {
    LazyColumn(
      Modifier.fillMaxSize().onFocusChanged { inList = it.hasFocus },
      state = list,
      verticalArrangement = Arrangement.spacedBy(if (table) 3.dp else 0.dp),
    ) {
      // A number the VPN process gives each lookup: two can share a time, a name and a type.
      itemsIndexed(recent, key = { _, e -> e.id }) { index, e ->
        val wants = e.id == wanted
        if (wants) {
          LaunchedEffect(Unit) {
            target.requestFocus()
            wanted = null
          }
        }
        val isOpen = open == e.id
        val paged = table && isOpen && Answers.pages(e.answers.size) > 1
        val end = index == recent.lastIndex
        val item = Modifier.onFocusChanged {
          if (it.hasFocus) {
            held = e.id
            origin = e.id
          }
        }
        // With two panes the list is a column of its own: Left leaves it for Clear, and neither
        // Up on the first row nor Down on the last finds a way out. In one column Clear is above.
        val header =
          (if (wants) Modifier.focusRequester(target) else Modifier).focusProperties {
            if (layout.wide) {
              left = clear
              if (index == 0) up = FocusRequester.Cancel
              if (end && !paged) down = FocusRequester.Cancel
            } else if (index == 0) {
              up = clear
            }
          }
        val toggle = {
          open = if (isOpen) null else e.id
          page = 0
        }
        if (table) {
          val more = Modifier.focusProperties {
            left = clear
            if (end) down = FocusRequester.Cancel
          }
          TableRow(e, clock.format(Date(e.atMillis)), isOpen, page, { page = it }, toggle, item, header, more)
        } else {
          CompactRow(e, clock.format(Date(e.atMillis)), isOpen, rule = index > 0 && !isOpen && open != recent[index - 1].id, toggle, item, header)
        }
      }
    }
  }

  if (layout.wide) {
    Row(Modifier.fillMaxSize().padding(horizontal = layout.horizontal, vertical = layout.vertical)) {
      Column(Modifier.width(SIDE).fillMaxHeight().padding(start = 2.dp)) {
        Spacer(Modifier.height(5.5.dp))
        Mark(40.dp)
        Spacer(Modifier.height(14.dp))
        Text("Recent queries", style = type.page.copy(lineHeight = 37.sp), modifier = Modifier.semantics { heading() })
        Spacer(Modifier.height(24.dp))
        if (model.allTime.queries > 0 || model.running) Count("All time", model.allTime.queries, model.allTime.failed)
        if (model.running) {
          Count("Session", status.queries.toLong(), status.failures.toLong())
          Count("Since Clear", status.queriesSinceClear.toLong(), status.failuresSinceClear.toLong())
        }
        Text("Only the last 100 stay in memory.", style = type.caption, color = Palette.secondary, modifier = Modifier.padding(end = 30.dp))
        Spacer(Modifier.weight(1f))
        if (recent.isNotEmpty()) {
          Clear(Modifier.padding(start = 3.dp).width(170.dp), pill = true)
          // What the remote does next, for whoever holds one: no finger needs it.
          Row(Modifier.padding(start = 3.dp, top = 9.dp, bottom = 3.dp).width(170.dp).height(24.dp), horizontalArrangement = Arrangement.Center, verticalAlignment = Alignment.CenterVertically) {
            if (!touch) {
              Icon(if (onClear) Glyph.FORWARD else Glyph.BACK, Palette.secondary, size = 20.dp)
              Spacer(Modifier.width(8.dp))
              Text(if (onClear) "Back to list" else "To Clear", style = type.caption, color = Palette.secondary, maxLines = 1)
            }
          }
        }
      }
      Box(Modifier.padding(vertical = 3.dp).width(1.dp).fillMaxHeight().background(Palette.line))
      Spacer(Modifier.width(21.dp))
      BoxWithConstraints(Modifier.weight(1f).fillMaxHeight()) {
        val table = maxWidth >= TABLE
        if (recent.isEmpty()) {
          Empty()
        } else {
          Column(Modifier.fillMaxSize()) {
            if (table) {
              Row(Modifier.padding(start = EDGE, end = TAIL)) {
                Text("Type", style = type.caption, color = Palette.secondary, modifier = Modifier.width(TYPE))
                Text("Domain", style = type.caption, color = Palette.secondary, modifier = Modifier.weight(1f))
                Text("Result", style = type.caption, color = Palette.secondary, modifier = Modifier.width(RESULT))
                Text("Latency", style = type.caption, color = Palette.secondary, textAlign = TextAlign.End, modifier = Modifier.width(LATENCY))
              }
              Rule(Modifier.padding(top = 7.dp, bottom = 6.5.dp))
            }
            Lookups(table)
          }
        }
      }
    }
  } else {
    Page("Recent queries", onBack, scrolls = false) {
      // The counters, one pair to a line, and Clear beside them while there is a list to empty.
      Row(Modifier.fillMaxWidth().padding(start = 4.5.dp, bottom = 14.dp), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
          val lines = buildList {
            if (model.allTime.queries > 0 || model.running) add(Triple("All time", model.allTime.queries, model.allTime.failed))
            if (model.running) {
              add(Triple("Session", status.queries.toLong(), status.failures.toLong()))
              add(Triple("Since Clear", status.queriesSinceClear.toLong(), status.failuresSinceClear.toLong()))
            }
          }
          // The first line says what is counted; the next ones are read after it.
          lines.forEachIndexed { i, (label, queries, failed) -> CountLine(label, queries, failed, unit = i == 0) }
          Text(if (lines.isEmpty()) "The last 100 queries stay in memory only." else "Last 100 in memory only", style = type.caption, color = Palette.secondary)
        }
        if (recent.isNotEmpty()) Clear(Modifier, pill = false)
      }
      if (recent.isEmpty()) Empty() else Lookups(table = false)
    }
  }
}

/** A hairline across the table or under the head of a list of records. */
@Composable
private fun Rule(modifier: Modifier = Modifier) {
  Box(modifier.fillMaxWidth().height(1.dp).background(Palette.line))
}

/** One pair of counters in the side column: what it counts since, then the queries and those that failed. */
@Composable
private fun Count(label: String, queries: Long, failed: Long) {
  val type = LocalLayout.current.type
  Text(label, style = type.caption, color = Palette.secondary)
  Text(
    buildAnnotatedString {
      withStyle(SpanStyle(fontSize = 20.sp, fontWeight = FontWeight.Bold)) { append(Labels.compact(queries)) }
      withStyle(SpanStyle(color = Palette.secondary)) { append(" · ") }
      withStyle(SpanStyle(color = if (failed > 0) Palette.error else Palette.text)) { append("${Labels.compact(failed)} failed") }
    },
    style = type.caption,
    maxLines = 1,
    modifier = Modifier.padding(bottom = 14.dp),
  )
}

/** One pair of counters on a line of a single column; [unit] names what the first number counts. */
@Composable
private fun CountLine(label: String, queries: Long, failed: Long, unit: Boolean) {
  Text(
    buildAnnotatedString {
      withStyle(SpanStyle(color = Palette.secondary)) { append("$label  ") }
      append(Labels.compact(queries))
      if (unit) append(if (queries == 1L) " query" else " queries")
      withStyle(SpanStyle(color = Palette.secondary)) { append(" · ") }
      withStyle(SpanStyle(color = if (failed > 0) Palette.error else Palette.text)) { append("${Labels.compact(failed)} failed") }
    },
    style = LocalLayout.current.type.caption,
  )
}

/**
 * Empties the list. [pill] is the button of the side column, with the bin; above a single
 * column it is the word alone, in mint. Focused, it is light inside a mint ring, and its red
 * says that OK deletes.
 */
@Composable
private fun ClearButton(onClick: () -> Unit, pill: Boolean, modifier: Modifier = Modifier) {
  val held = remember { mutableStateOf(false) }
  val focus by animateFloatAsState(if (held.value) 1f else 0f, motion(Motion.FOCUS), label = "focus")
  val ink = lerp(if (pill) Palette.text else Palette.mintLight, Palette.onFocusDestructive, focus)
  Row(
    modifier
      .defaultMinSize(minWidth = 48.dp, minHeight = if (pill) 46.dp else 48.dp)
      .drawBehind {
        val round = CornerRadius(size.height / 2)
        drawRoundRect(lerp(if (pill) Palette.elevated else Color.Transparent, Palette.focus, focus), cornerRadius = round)
        if (focus > 0f) {
          val ring = 3.dp.toPx()
          drawRoundRect(Palette.mint, Offset(-ring / 2, -ring / 2), Size(size.width + ring, size.height + ring), CornerRadius((size.height + ring) / 2), Stroke(ring), alpha = focus)
        }
      }
      .press(held, onClick = onClick)
      .padding(horizontal = if (pill) 24.dp else INSET, vertical = 10.dp),
    horizontalArrangement = Arrangement.Center,
    verticalAlignment = Alignment.CenterVertically,
  ) {
    if (pill) {
      Icon(Glyph.TRASH, ink, size = 21.dp)
      Spacer(Modifier.width(11.dp))
    }
    Text("Clear", style = LocalLayout.current.type.button, color = ink, maxLines = 1, softWrap = false)
  }
}

/**
 * Scrolls the list just enough to show a row that was opened, records included: only when the
 * press opens it, never when the row comes back on screen already open.
 */
private class Reveal(val requester: BringIntoViewRequester, private val scope: CoroutineScope) {
  operator fun invoke() {
    scope.launch {
      // The records are laid out in the next frame.
      withFrameNanos {}
      requester.bringIntoView()
    }
  }
}

@Composable
private fun rememberReveal(): Reveal {
  val scope = rememberCoroutineScope()
  return remember { Reveal(BringIntoViewRequester(), scope) }
}

/** What a lookup gave, in the row's Result column: the server's word, or a failure in a word after its mark. */
@Composable
private fun Result(e: QueryEntry, focus: Float, modifier: Modifier = Modifier) {
  val color = lerp(if (e.ok) Palette.text else Palette.error, if (e.ok) Palette.onFocus else Palette.onFocusDestructive, focus)
  Row(modifier, verticalAlignment = Alignment.CenterVertically) {
    if (!e.ok) {
      Icon(Glyph.ALERT, color, size = 18.dp)
      Spacer(Modifier.width(6.dp))
    }
    Text(Labels.outcome(e.outcome), style = LocalLayout.current.type.caption, color = color, maxLines = 1, overflow = TextOverflow.Ellipsis)
  }
}

/**
 * One lookup of the table: its type, its name over its time, what it gave and how long it took.
 * OK opens it in place on its answer records. Only the row itself turns light under the focus;
 * the records stay on the dark surface of the open row. [page] is the page of answers shown,
 * which the focusable line under them turns with [onPage].
 */
@Composable
private fun TableRow(e: QueryEntry, time: String, open: Boolean, page: Int, onPage: (Int) -> Unit, onClick: () -> Unit, modifier: Modifier, header: Modifier, more: Modifier) {
  val type = LocalLayout.current.type
  val held = remember { mutableStateOf(false) }
  val focus by animateFloatAsState(if (held.value) 1f else 0f, motion(Motion.FOCUS), label = "focus")
  val tone = Tone(focus)
  // The stripes follow the lookup, not its place, so they do not flip when one arrives on top.
  val base =
    when {
      open -> Palette.elevated
      e.id % 2 == 0L -> Palette.surface
      else -> Color.Transparent
    }
  val reveal = rememberReveal()
  Column(modifier.fillMaxWidth().bringIntoViewRequester(reveal.requester).drawBehind { surface(base, 0f, RADIUS) }) {
    Row(
      header
        .fillMaxWidth()
        .heightIn(min = 60.dp)
        .drawBehind { surface(Color.Transparent, focus, RADIUS) }
        .press(held) {
          onClick()
          if (!open) reveal()
        }
        .semantics { stateDescription = if (open) "Open" else "Closed" }
        .padding(horizontal = EDGE, vertical = 6.dp),
      verticalAlignment = Alignment.CenterVertically,
    ) {
      Text(e.type, style = type.label, color = tone.accent, maxLines = 1, modifier = Modifier.width(TYPE))
      Column(Modifier.weight(1f).padding(end = 10.dp)) {
        // A closed row keeps both ends of a long name; the open one shows all of it.
        Selectable(open && !LocalLayout.current.tv) {
          Text(if (open) Labels.wrapping(e.name) else e.name, style = type.text.copy(fontWeight = FontWeight.Bold, lineHeight = 26.sp), color = tone.title, maxLines = if (open) 3 else 1, overflow = if (open) TextOverflow.Ellipsis else TextOverflow.MiddleEllipsis)
        }
        Text(time, style = type.caption.copy(lineHeight = 22.sp), color = tone.detail, maxLines = 1)
      }
      Result(e, focus, Modifier.width(RESULT))
      Text(Labels.millis(e.millis), style = type.caption, color = tone.detail, textAlign = TextAlign.End, maxLines = 1, modifier = Modifier.width(LATENCY))
      Spacer(Modifier.width(12.dp))
      Icon(if (open) Glyph.UP else Glyph.DOWN, tone.mark, size = CHEVRON)
    }
    if (!open) return@Column
    val shown = Answers.shown(e.answers.size, page)
    val pages = Answers.pages(e.answers.size)
    Column(Modifier.padding(start = EDGE, end = TAIL, top = 10.dp, bottom = if (pages > 1) 0.dp else 12.dp)) {
      Records(e, shown, kind = TYPE, gap = 5.dp, ruled = true)
      if (pages > 1) Rule(Modifier.padding(top = 4.dp))
    }
    if (pages > 1) {
      // The answers that do not fit: OK shows the next six, and the first again after the last.
      val last = shown.last == e.answers.lastIndex
      val turning = remember { mutableStateOf(false) }
      val lit by animateFloatAsState(if (turning.value) 1f else 0f, motion(Motion.FOCUS), label = "more")
      val ink = Tone(lit)
      Row(
        more
          .padding(start = 6.dp, end = 6.dp, top = 3.dp, bottom = 6.dp)
          .fillMaxWidth()
          .heightIn(min = 38.dp)
          .drawBehind { surface(Color.Transparent, lit, 12.dp) }
          .press(turning) { onPage(if (last) 0 else page + 1) }
          .padding(horizontal = EDGE - 6.dp),
        verticalAlignment = Alignment.CenterVertically,
      ) {
        Text(Answers.span(shown, e.answers.size), style = type.caption, color = ink.detail, maxLines = 1, modifier = Modifier.weight(1f))
        Icon(if (last) Glyph.ARROW_UP else Glyph.ARROW_DOWN, ink.title, size = 20.dp)
        Spacer(Modifier.width(9.dp))
        Text(if (last) "First answers" else "More answers", style = type.caption, color = ink.title, maxLines = 1)
      }
    }
  }
}

/**
 * One lookup in a single column: its type as a tag before its name, then its time, what it gave
 * and how long it took. A tap opens it in place on all its answer records. [rule] draws the
 * hairline that parts it from a closed row above.
 */
@Composable
private fun CompactRow(e: QueryEntry, time: String, open: Boolean, rule: Boolean, onClick: () -> Unit, modifier: Modifier, header: Modifier) {
  val type = LocalLayout.current.type
  // The tag and the records' first column keep their width in step with the text's size.
  val scale = LocalDensity.current.fontScale
  val held = remember { mutableStateOf(false) }
  val focus by animateFloatAsState(if (held.value) 1f else 0f, motion(Motion.FOCUS), label = "focus")
  val tone = Tone(focus)
  val reveal = rememberReveal()
  Column(
    modifier.fillMaxWidth().bringIntoViewRequester(reveal.requester).drawBehind {
      if (rule) drawRect(Palette.line, Offset(INSET.toPx(), 0f), Size(size.width - 2 * INSET.toPx(), 1.dp.toPx()))
      if (open) surface(Palette.elevated, 0f, RADIUS)
    }
  ) {
    Column(
      header
        .fillMaxWidth()
        .heightIn(min = 61.dp)
        .drawBehind { surface(Color.Transparent, focus, RADIUS) }
        .press(held) {
          onClick()
          if (!open) reveal()
        }
        .semantics { stateDescription = if (open) "Open" else "Closed" }
        .padding(start = INSET, end = INSET, top = 6.dp, bottom = 5.dp)
    ) {
      Row {
        Box(
          Modifier.padding(top = 2.dp).widthIn(min = 54.dp * scale).background(lerp(Palette.teal.copy(alpha = 0.45f), Palette.onFocus.copy(alpha = 0.12f), focus), RoundedCornerShape(5.dp)).padding(horizontal = 3.dp),
          contentAlignment = Alignment.Center,
        ) {
          Text(e.type, style = type.label.copy(lineHeight = 22.sp), color = tone.accent, maxLines = 1)
        }
        Spacer(Modifier.width(9.dp))
        // A closed row keeps both ends of a long name; the open one shows all of it.
        Box(Modifier.weight(1f)) {
          Selectable(open && !LocalLayout.current.tv) {
            Text(if (open) Labels.wrapping(e.name) else e.name, style = type.text.copy(fontWeight = FontWeight.Bold, lineHeight = 26.sp), color = tone.title, maxLines = if (open) 4 else 1, overflow = if (open) TextOverflow.Ellipsis else TextOverflow.MiddleEllipsis)
          }
        }
        Spacer(Modifier.width(8.dp))
        Icon(if (open) Glyph.UP else Glyph.DOWN, tone.mark, Modifier.padding(top = 3.5.dp), size = CHEVRON)
      }
      Row(verticalAlignment = Alignment.CenterVertically) {
        Text("$time · ", style = type.caption, color = tone.detail, maxLines = 1)
        Result(e, focus, Modifier.weight(1f))
        Text(Labels.millis(e.millis), style = type.caption, color = tone.detail, maxLines = 1, modifier = Modifier.padding(start = 8.dp))
      }
    }
    if (!open) return@Column
    Column(Modifier.padding(start = INSET, end = INSET, bottom = 8.dp)) {
      Rule(Modifier.padding(bottom = 5.dp))
      Records(e, e.answers.indices, kind = 76.dp * scale, gap = 0.dp, ruled = false)
    }
  }
}

/**
 * The answer records of an open lookup as a small table: type, value and TTL, the [shown] ones.
 * With none to list it says what failed, in full, or that the answer had no record. [kind] is
 * the width of the type column, [gap] the room under each record; [ruled] parts the head from
 * the records. Off a TV, a long press selects and copies them.
 */
@Composable
private fun Records(e: QueryEntry, shown: IntRange, kind: Dp, gap: Dp, ruled: Boolean) {
  Selectable(!LocalLayout.current.tv) { Column { RecordLines(e, shown, kind, gap, ruled) } }
}

@Composable
private fun RecordLines(e: QueryEntry, shown: IntRange, kind: Dp, gap: Dp, ruled: Boolean) {
  val type = LocalLayout.current.type
  if (e.answers.isEmpty()) {
    val whole = Labels.outcome(e.outcome) != e.outcome
    Text(if (whole) e.outcome else "No records", style = type.caption, color = if (whole) Palette.error else Palette.secondary, modifier = Modifier.padding(start = if (ruled) kind else 0.dp))
    return
  }
  Row {
    Text("Type", style = type.caption, color = Palette.secondary, maxLines = 1, modifier = Modifier.width(kind))
    Text("Value", style = type.caption, color = Palette.secondary, maxLines = 1, modifier = Modifier.weight(1f))
    Text("TTL", style = type.caption, color = Palette.secondary, maxLines = 1)
  }
  if (ruled) Rule(Modifier.padding(top = 4.5.dp, bottom = 7.5.dp)) else Spacer(Modifier.height(3.dp))
  for (i in shown) {
    val record = Answers.record(e.answers[i])
    Row(Modifier.padding(bottom = gap)) {
      Text(record.type, style = type.caption, color = Palette.secondary, maxLines = 1, modifier = Modifier.width(kind))
      // An IPv6 address or a long target takes the lines it needs.
      Text(Labels.wrapping(record.value), style = type.caption, color = Palette.mintLight, modifier = Modifier.weight(1f).padding(end = 12.dp))
      Text(record.ttl, style = type.caption, color = Palette.secondary, maxLines = 1)
    }
  }
}
