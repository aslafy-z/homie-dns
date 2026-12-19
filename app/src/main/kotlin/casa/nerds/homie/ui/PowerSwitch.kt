package casa.nerds.homie.ui

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.tv.material3.Border
import androidx.tv.material3.ClickableSurfaceDefaults
import androidx.tv.material3.Glow
import androidx.tv.material3.MaterialTheme
import androidx.tv.material3.Surface
import androidx.tv.material3.Text

private val WIDTH = 168.dp
private val HEIGHT = 84.dp
private val INSET = 8.dp
private val KNOB = HEIGHT - INSET * 2
private val Pill = RoundedCornerShape(50)

/**
 * The on and off switch of the home screen, big enough to read from the sofa. On, its track
 * takes the logo's mint and the knob carries the logo's lime bead; [starting] pulses the bead,
 * [trouble] turns the track amber. OK on the remote, or a tap, flips it.
 */
@Composable
fun PowerSwitch(on: Boolean, starting: Boolean, trouble: Boolean, onClick: () -> Unit, modifier: Modifier = Modifier) {
  val progress by animateFloatAsState(if (on) 1f else 0f, tween(280), label = "knob")
  val warm by animateColorAsState(if (trouble) Palette.warn else Palette.mint, tween(280), label = "track")
  val pulse by rememberInfiniteTransition(label = "pulse").animateFloat(0.35f, 1f, infiniteRepeatable(tween(700), RepeatMode.Reverse), label = "bead")
  Surface(
    onClick = onClick,
    modifier = modifier.size(WIDTH, HEIGHT).onTap(onClick),
    shape = ClickableSurfaceDefaults.shape(Pill),
    colors =
      ClickableSurfaceDefaults.colors(
        containerColor = Color.Transparent,
        focusedContainerColor = Color.Transparent,
        pressedContainerColor = Color.Transparent,
      ),
    scale = ClickableSurfaceDefaults.scale(focusedScale = 1.06f),
    border = ClickableSurfaceDefaults.border(focusedBorder = Border(BorderStroke(3.dp, Palette.text), shape = Pill)),
    glow = ClickableSurfaceDefaults.glow(focusedGlow = Glow(elevationColor = warm.copy(alpha = 0.6f), elevation = 16.dp)),
  ) {
    Box(Modifier.fillMaxSize().background(Palette.surfaceHigh, Pill)) {
      // The lit track fades in over the dark one.
      Box(
        Modifier.fillMaxSize()
          .alpha(progress)
          .background(Brush.horizontalGradient(listOf(warm, if (trouble) warm else Palette.mintDeep)), Pill)
      )
      val label = if (on) "ON" else "OFF"
      Text(
        label,
        style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
        color = if (on) Palette.onAccent else Palette.muted,
        modifier = Modifier.align(if (on) Alignment.CenterStart else Alignment.CenterEnd).padding(horizontal = 22.dp),
      )
      Box(
        Modifier.padding(INSET)
          .offset(x = (WIDTH - INSET * 2 - KNOB) * progress)
          .size(KNOB)
          .background(if (on) Color.White else Palette.muted, CircleShape),
        contentAlignment = Alignment.Center,
      ) {
        // The logo's bead: lime when on, a dim dot when off, breathing while the VPN starts.
        Box(
          Modifier.size(22.dp)
            .alpha(if (starting) pulse else 1f)
            .background(if (on) Palette.lime else Palette.surfaceHigh, CircleShape)
        )
      }
    }
  }
}
