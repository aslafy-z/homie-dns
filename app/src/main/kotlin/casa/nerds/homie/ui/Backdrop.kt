package casa.nerds.homie.ui

import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.vector.PathParser

// The logo's ribbon as a quiet wave, drawn for the bottom left of a 1920 x 1080 screen.
private const val CREST = "M-80 784C178 1116 431 756 642 974Q739 1078 998 1138"
private val Crest = path(CREST)
private val Sweep = path(CREST + "L640 1220L-80 1220Z")
private val Ribbon = path("M-60 832C180 1124 392 738 658 1005Q799 1140 1110 1150L980 1230C418 1247 490 930 222 1002Q43 1068 -60 976Z")
private val SweepColors = listOf(Color(0xFF032426), Palette.teal, Color(0xFF13CA9F))
private val RibbonColors = listOf(Color(0xFF007D68), Color(0xFF03D9A2), Color(0xFF8AFFDD))

private fun path(data: String): Path = PathParser().parsePathString(data).toPath()

/** A soft glow of the logo's teal: an ellipse of radii [rx] and [ry] around ([x], [y]). */
private fun DrawScope.glow(x: Float, y: Float, rx: Float, ry: Float, alpha: Float) {
  val center = Offset(x, y)
  scale(1f, ry / rx, pivot = center) {
    drawCircle(Brush.radialGradient(listOf(Palette.teal.copy(alpha = 0.68f), Palette.teal.copy(alpha = 0f)), center, rx), rx, center, alpha = alpha)
  }
}

private fun DrawScope.wave() {
  val sweep = Sweep.getBounds()
  drawPath(Sweep, Brush.linearGradient(SweepColors, sweep.bottomLeft, sweep.topRight), alpha = 0.2f)
  val ribbon = Ribbon.getBounds()
  drawPath(Ribbon, Brush.linearGradient(RibbonColors, ribbon.bottomLeft, Offset(ribbon.left + ribbon.width * 0.65f, ribbon.top)), alpha = 0.12f)
  drawPath(Crest, Palette.mintLight, alpha = 0.2f, style = Stroke(2f))
}

/**
 * What lies behind a screen, to the very edges of the window. The home screen has the glow
 * behind its switch, at [lit] of its strength (full while HomieDNS is on), and the wave; the
 * other screens only a faint glow in their top left corner. [wide] is the two-pane layout.
 */
fun Modifier.backdrop(home: Boolean, wide: Boolean, lit: Float): Modifier = drawBehind {
  if (wide) {
    // Measures of a 1920 x 1080 screen, kept against the bottom left corner on other shapes.
    val k = size.width / 1920f
    if (home) {
      glow(277 * k, 481 * k, 785 * k, 700 * k, 0.24f + 0.34f * lit)
      translate(0f, size.height - 1080 * k) { scale(k, pivot = Offset.Zero) { wave() } }
    } else {
      glow(160 * k, 0f, 920 * k, 450 * k, 0.31f)
    }
  } else {
    // Measures of a phone 824 units wide: the glow at the top, the wave under the state.
    val k = size.width / 824f
    glow(165 * k, 160 * k, 770 * k, 770 * k, if (home) 0.25f + 0.29f * lit else 0.25f)
    if (home) translate(-38 * k, 335 * k) { scale(0.54f * k, pivot = Offset.Zero) { wave() } }
  }
}
