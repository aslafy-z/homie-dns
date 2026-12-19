package casa.nerds.homie.ui

import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.selection.toggleable
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.vector.PathParser
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/** What the switch's bead shows. */
enum class Bead {
  /** Light, on the left. */
  OFF,

  /** On the right with a ring in it, while the tunnel is set up. */
  STARTING,

  /** Lime, on the right. */
  ON,

  /** Amber with a warning sign, on the right: the tunnel is up and nothing is forwarded. */
  WARNING,
}

private const val RATIO = 0.49f

// The logo's ribbon, folded under the bead: drawn for a track 300 units wide and 147 tall.
private val Fold = PathParser().parsePathString("M0 73.5A73.5 73.5 0 0 0 73.5 147H226.5Q268 147 289 111C223 135 205 48 129 86C92 106 40 122 0 73.5Z").toPath()
private val DarkTrack = listOf(Color(0xFF303C48), Color(0xFF222A37))
private val LitTrack = listOf(Color(0xFF067568), Palette.mint)
private val StartingTrack = Color(0xFF215453)
private val WarningTrack = Color(0xFF744421)
private val LimeBead = listOf(Color(0xFFF4FF9E), Palette.lime, Color(0xFFB8F315))

/**
 * The on and off switch of the home screen. The bead's side and color give the state, and the
 * word beside the switch repeats it; nothing is written in the track. With the focus, a light ring
 * goes around the track, outside it. OK on the remote, or one tap, flips the switch; [state] is
 * what a screen reader says after "DNS forwarding".
 */
@Composable
fun PowerSwitch(bead: Bead, state: String, onClick: () -> Unit, modifier: Modifier = Modifier, width: Dp = 148.dp) {
  val on = bead != Bead.OFF
  // The colors of the side the bead is leaving stay until it has left.
  val last = remember { object { var lit = Bead.ON } }
  if (on) last.lit = bead
  val lit = last.lit
  val source = remember { MutableInteractionSource() }
  val focused by source.collectIsFocusedAsState()
  val progress by animateFloatAsState(if (on) 1f else 0f, motion(Motion.SWITCH), label = "bead")
  val ring by animateFloatAsState(if (focused) 1f else 0f, motion(Motion.FOCUS), label = "focus")
  val pulse =
    if (bead == Bead.STARTING && LocalMotion.current) {
      rememberInfiniteTransition(label = "starting").animateFloat(0.35f, 1f, infiniteRepeatable(tween(700), RepeatMode.Reverse), label = "ring").value
    } else {
      1f
    }
  Canvas(
    modifier
      .size(width, width * RATIO)
      .toggleable(value = on, interactionSource = source, indication = null, role = Role.Switch, onValueChange = { onClick() })
      .semantics {
        contentDescription = "DNS forwarding"
        stateDescription = state
      }
      .drawBehind {
        if (ring > 0f) {
          val out = 6.5.dp.toPx()
          drawRoundRect(
            Palette.focus.copy(alpha = ring),
            topLeft = Offset(-out, -out),
            size = Size(size.width + 2 * out, size.height + 2 * out),
            cornerRadius = CornerRadius(size.height / 2 + out),
            style = Stroke(3.5.dp.toPx()),
          )
        }
      }
  ) {
    val r = size.height / 2
    val pill = CornerRadius(r)
    drawRoundRect(Brush.linearGradient(DarkTrack, Offset.Zero, Offset(size.width, size.height)), cornerRadius = pill)
    when (lit) {
      Bead.STARTING -> drawRoundRect(StartingTrack, cornerRadius = pill, alpha = progress)
      Bead.WARNING -> drawRoundRect(WarningTrack, cornerRadius = pill, alpha = progress)
      else -> drawRoundRect(Brush.linearGradient(LitTrack, Offset(0f, size.height * 0.8f), Offset(size.width, size.height * 0.35f)), cornerRadius = pill, alpha = progress)
    }
    scale(size.width / 300f, pivot = Offset.Zero) { drawPath(Fold, lerp(Color(0x66111721), Color(0x59073F39), progress)) }

    val center = Offset(r + (size.width - 2 * r) * progress, r)
    val radius = r * 0.78f
    drawCircle(Palette.text, radius, center)
    if (progress > 0f) {
      when (lit) {
        Bead.STARTING -> drawCircle(Palette.mintLight, radius, center, alpha = progress)
        Bead.WARNING -> drawCircle(Palette.warning, radius, center, alpha = progress)
        else -> drawCircle(Brush.linearGradient(LimeBead, center - Offset(radius, radius), center + Offset(radius * 0.3f, radius)), radius, center, alpha = progress)
      }
      drawCircle(Palette.onFocus, radius, center, alpha = progress, style = Stroke(2.dp.toPx()))
    }
    if (bead == Bead.STARTING) drawCircle(Palette.onFocus, r * 0.34f, center, alpha = pulse, style = Stroke(3.dp.toPx()))
    if (bead == Bead.WARNING) glyph(Glyph.WARNING, center, r * 0.85f, Palette.onFocus, stroke = 2f)
  }
}
