package casa.nerds.homie.ui

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.tv.material3.Text
import casa.nerds.homie.R

/** Which control of a screen has the focus, kept while another screen covers it. */
class FocusSlot {
  var key: Any? = null

  /** The control to focus when the screen shows: the one that had the focus if it is still in [keys]. */
  fun start(default: Any, keys: Collection<Any>): Any = key?.takeIf { it in keys } ?: default
}

/**
 * Names a control [key] in [slot]. It takes the focus when the screen shows if [start] says so,
 * and records itself whenever the focus reaches it, so Back from a deeper screen returns to it.
 * [requester] lets the screen send the focus to the control later.
 */
fun Modifier.slot(slot: FocusSlot, key: Any, start: Boolean, requester: FocusRequester? = null): Modifier = composed {
  val own = requester ?: remember { FocusRequester() }
  if (start) LaunchedEffect(Unit) { own.requestFocus() }
  focusRequester(own).onFocusChanged { if (it.isFocused) slot.key = key }
}

/** The colors of a control's content: dark on the light surface of the focused one, light elsewhere. */
class Tone(val focus: Float, danger: Boolean = false, detail: Color = Palette.secondary) {
  val title = lerp(if (danger) Palette.error else Palette.text, if (danger) Palette.onFocusDestructive else Palette.onFocus, focus)
  val detail = lerp(detail, Palette.onFocusSecondary, focus)
  val mark = lerp(Palette.secondary, Palette.onFocus, focus)

  /** The saved choice and other accents: mint, dark once focused. */
  val accent = lerp(Palette.mintLight, Palette.onFocus, focus)
}

/** The surface of a row or a box: [base], under the light gradient that says "OK acts here". */
fun DrawScope.surface(base: Color, focus: Float, radius: Dp) {
  val corner = CornerRadius(radius.toPx())
  if (base.alpha > 0f) drawRoundRect(base, cornerRadius = corner)
  if (focus > 0f) drawRoundRect(Brush.linearGradient(listOf(Palette.focusStart, Palette.focusEnd), Offset.Zero, Offset(size.width, size.height)), cornerRadius = corner, alpha = focus)
}

/** How tall a row is at least, how round, and how much room it keeps above and below its text. */
enum class RowSize(val minHeight: Dp, val radius: Dp, val pad: Dp) {
  /** The rows of the home screen. */
  HOME(88.dp, 17.dp, 14.dp),
  LIST(84.dp, 14.dp, 8.dp),

  /** The rows of a long list, where five should show at once on a TV. */
  DENSE(67.dp, 14.dp, 6.dp),
}

/** What a row ends with. */
enum class Trail {
  NONE,

  /** A chevron: the row opens another screen. */
  MORE,
  SWITCH_ON,
  SWITCH_OFF,
}

/**
 * One row of a list: a title, a line or two of detail under it, a mark before and a [trail]
 * after. [radio] makes the mark a radio button, filled when true: the saved choice, which the
 * focus does not change. [plain] rows have no surface until they are focused.
 */
@Composable
fun ActionRow(
  title: String,
  onClick: () -> Unit,
  modifier: Modifier = Modifier,
  detail: String? = null,
  detailColor: Color = Palette.secondary,
  glyph: Glyph? = null,
  radio: Boolean? = null,
  trail: Trail = Trail.NONE,
  danger: Boolean = false,
  plain: Boolean = false,
  size: RowSize = RowSize.LIST,
  aside: (@Composable (Tone) -> Unit)? = null,
) {
  val type = LocalLayout.current.type
  val source = remember { MutableInteractionSource() }
  val focused by source.collectIsFocusedAsState()
  val focus by animateFloatAsState(if (focused) 1f else 0f, motion(Motion.FOCUS), label = "focus")
  val tone = Tone(focus, danger, detailColor)
  val role =
    when {
      radio != null -> Role.RadioButton
      trail == Trail.SWITCH_ON || trail == Trail.SWITCH_OFF -> Role.Switch
      else -> Role.Button
    }
  Row(
    modifier
      .fillMaxWidth()
      .heightIn(min = if (plain) 67.dp else size.minHeight)
      .drawBehind { surface(if (plain) Color.Transparent else Palette.surface, focus, size.radius) }
      .press(source, role, onClick)
      .semantics {
        if (radio != null) selected = radio
        if (trail == Trail.SWITCH_ON) stateDescription = "On"
        if (trail == Trail.SWITCH_OFF) stateDescription = "Off"
      }
      .padding(horizontal = 22.dp, vertical = size.pad),
    verticalAlignment = Alignment.CenterVertically,
  ) {
    if (radio != null) {
      RadioMark(radio, tone)
      Spacer(Modifier.width(18.dp))
    } else if (glyph != null) {
      Icon(glyph, if (plain) tone.accent else tone.mark)
      Spacer(Modifier.width(18.dp))
    }
    Column(Modifier.weight(1f)) {
      Text(title, style = if (plain) type.title.copy(fontWeight = null) else type.title, color = tone.title, maxLines = 2, overflow = TextOverflow.Ellipsis)
      if (detail != null) Text(detail, style = type.caption, color = tone.detail, maxLines = 4, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(top = 3.dp))
    }
    if (aside != null) {
      Spacer(Modifier.width(16.dp))
      aside(tone)
    }
    when (trail) {
      Trail.NONE -> Unit
      Trail.MORE -> {
        Spacer(Modifier.width(12.dp))
        Icon(Glyph.RIGHT, tone.mark, size = 21.dp)
      }
      Trail.SWITCH_ON, Trail.SWITCH_OFF -> {
        Spacer(Modifier.width(16.dp))
        SwitchMark(trail == Trail.SWITCH_ON, focus)
      }
    }
  }
}

/** A radio mark: a ring, with a dot in it for the saved choice. */
@Composable
private fun RadioMark(on: Boolean, tone: Tone) {
  Canvas(Modifier.size(25.dp)) {
    drawCircle(if (on) tone.accent else tone.detail, 10.5.dp.toPx(), style = Stroke(2.dp.toPx()))
    if (on) drawCircle(tone.accent, 6.dp.toPx())
  }
}

/** The small switch at the end of a row that turns one setting on or off. */
@Composable
private fun SwitchMark(on: Boolean, focus: Float) {
  Canvas(Modifier.size(56.dp, 30.dp)) {
    drawRoundRect(if (on) lerp(Palette.teal, Color(0xFF06534B), focus) else Color(0xFF404C58), cornerRadius = CornerRadius(size.height / 2))
    drawCircle(if (on) Palette.lime else Palette.text, 11.dp.toPx(), Offset(if (on) size.width - 15.5.dp.toPx() else 15.5.dp.toPx(), size.height / 2))
  }
}

/** A pill button. [primary] is the one a finger should find first; the focus makes any of them light. */
@Composable
fun PillButton(text: String, onClick: () -> Unit, modifier: Modifier = Modifier, primary: Boolean = false) {
  val source = remember { MutableInteractionSource() }
  val focused by source.collectIsFocusedAsState()
  val focus by animateFloatAsState(if (focused) 1f else 0f, motion(Motion.FOCUS), label = "focus")
  Box(
    modifier
      .defaultMinSize(minWidth = 107.dp, minHeight = 48.dp)
      .drawBehind {
        val pill = CornerRadius(size.height / 2)
        drawRoundRect(lerp(if (primary) Palette.mintLight else Palette.elevated, Palette.focus, focus), cornerRadius = pill)
      }
      .press(source, onClick = onClick)
      .padding(horizontal = 28.dp, vertical = 10.dp),
    contentAlignment = Alignment.Center,
  ) {
    Text(text, style = LocalLayout.current.type.button, color = if (primary) Palette.onFocus else lerp(Palette.text, Palette.onFocus, focus), maxLines = 1, softWrap = false)
  }
}

@Composable
fun SectionLabel(text: String, modifier: Modifier = Modifier) {
  Text(text, style = LocalLayout.current.type.label, color = Palette.mintLight, modifier = modifier.padding(start = 3.dp, top = 12.dp, bottom = 8.dp).semantics { heading() })
}

/** The logo's mark alone; the name beside it is what a screen reader says. */
@Composable
fun Mark(size: Dp) {
  Image(painterResource(R.drawable.ic_homie_mark), contentDescription = null, modifier = Modifier.size(size))
}

/**
 * A screen under the home screen: the mark, the title, a line about it, then [content]. With two
 * panes [content] fills the rest of the screen and scrolls what it must; in one column the whole
 * page scrolls unless [scrolls] is false (the content is a list that scrolls itself). On a
 * touchscreen an arrow before the title goes back.
 */
@Composable
fun Page(title: String, onBack: () -> Unit, subtitle: String? = null, scrolls: Boolean = true, content: @Composable ColumnScope.() -> Unit) {
  val layout = LocalLayout.current
  val type = layout.type
  if (layout.wide) {
    Column(Modifier.fillMaxSize().padding(horizontal = layout.horizontal, vertical = layout.vertical)) {
      Column(Modifier.heightIn(min = 100.dp).padding(start = 7.dp, top = 9.5.dp, bottom = 10.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
          Mark(42.dp)
          Spacer(Modifier.width(17.dp))
          Text(title, style = type.page, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.semantics { heading() })
        }
        if (subtitle != null) Text(subtitle, style = type.caption, color = Palette.secondary, maxLines = 2, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(start = 4.dp, top = 10.dp))
      }
      content()
    }
  } else {
    val scroll = if (scrolls) Modifier.verticalScroll(rememberScrollState()) else Modifier
    Column(Modifier.fillMaxSize().then(scroll).padding(horizontal = layout.horizontal, vertical = layout.vertical)) {
      Row(verticalAlignment = Alignment.CenterVertically) {
        val source = remember { MutableInteractionSource() }
        Box(Modifier.size(48.dp).press(source, onClick = onBack).semantics { contentDescription = "Back" }, contentAlignment = Alignment.CenterStart) {
          Icon(Glyph.BACK, Palette.text)
        }
        Text(title, style = type.page, maxLines = 2, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f).semantics { heading() })
        Spacer(Modifier.width(12.dp))
        Mark(36.dp)
      }
      if (subtitle != null) Text(subtitle, style = type.caption, color = Palette.secondary, modifier = Modifier.padding(start = 5.dp, top = 16.dp))
      Spacer(Modifier.size(24.dp))
      content()
    }
  }
}

/** A thin bar beside a list that scrolls with the remote: how far down the focus has gone. */
fun Modifier.scrollbar(state: ScrollState): Modifier = drawWithContent {
  drawContent()
  if (state.maxValue <= 0 || state.maxValue == Int.MAX_VALUE) return@drawWithContent
  val w = 4.dp.toPx()
  val x = size.width - w
  val shown = size.height / (size.height + state.maxValue)
  val thumb = size.height * shown
  val corner = CornerRadius(w / 2)
  drawRoundRect(Palette.elevated, Offset(x, 0f), Size(w, size.height), corner)
  drawRoundRect(Palette.mintLight, Offset(x, (size.height - thumb) * state.value / state.maxValue), Size(w, thumb), corner)
}
