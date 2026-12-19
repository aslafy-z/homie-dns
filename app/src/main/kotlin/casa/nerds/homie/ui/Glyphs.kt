package casa.nerds.homie.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.vector.PathParser
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/** The line icons of the rows, each drawn on a 24 unit canvas with a 1.75 unit round stroke. */
enum class Glyph(private val data: String) {
  DNS("M5 3.5H19Q21 3.5 21 5.5V9Q21 11 19 11H5Q3 11 3 9V5.5Q3 3.5 5 3.5ZM5 13H19Q21 13 21 15V18.5Q21 20.5 19 20.5H5Q3 20.5 3 18.5V15Q3 13 5 13ZM7 7.3h.5M7 16.8h.5"),
  RECENT("M2.8 10A9.3 9.3 0 1 1 4.7 18M2.8 4.6V10H8.2M12 6.8V12l3.5 2"),
  ADVANCED("M3 6H7M11 6H21M3 18H7M11 18H21M3 12H13M17 12H21M11 6a2 2 0 1 1-4 0a2 2 0 1 1 4 0ZM17 12a2 2 0 1 1-4 0a2 2 0 1 1 4 0ZM11 18a2 2 0 1 1-4 0a2 2 0 1 1 4 0Z"),
  UPDATE("M12 3V15M6 9L12 15 18 9M3 15V19Q3 21 5 21H19Q21 21 21 19V15"),
  AUTO("M3 10a9 9 0 0 1 16-4l2 3M21 3V9H15M21 14A9 9 0 0 1 5 18L3 15M3 21V15H9"),
  RIGHT("M9 5L16 12 9 19"),
  ADD("M12 5V19M5 12H19"),
  BACK("M20 12H4M11 5L4 12 11 19"),
  FORWARD("M4 12H20M13 5L20 12 13 19"),
  ARROW_DOWN("M12 4V20M5 13L12 20 19 13"),
  ARROW_UP("M12 20V4M5 11L12 4 19 11"),
  DOWN("M5 9L12 16 19 9"),
  UP("M5 15L12 8 19 15"),
  WIFI("M2 8Q12 -1 22 8M5.5 12Q12 6 18.5 12M9 16Q12 13 15 16M12 19.5h.02"),
  ETHERNET("M3 5H21V19H15V16H9V19H3ZM8 9V11M12 9V11M16 9V11"),
  NETWORK("M9 3H15V8H9ZM3 16H9V21H3ZM15 16H21V21H15ZM12 8V12M6 16V12H18V16"),
  WORLD("M22 12a10 10 0 1 1-20 0a10 10 0 1 1 20 0M2 12h20M12 2c-6 5-6 15 0 20M12 2c6 5 6 15 0 20"),
  WARNING("M10 4Q12 .5 14 4L22 18Q23 21 20 21H4Q1 21 2 18ZM12 9V13M12 17v.1"),
  ALERT("M21 12a9 9 0 1 1-18 0a9 9 0 1 1 18 0M12 7.5V12.5M12 16.3v.1"),
  TRASH("M3 6H21M9 6V3H15V6M5 6L6 21H18L19 6M10 10V17M14 10V17");

  val path: Path by lazy { PathParser().parsePathString(data).toPath() }
}

/** Draws [glyph] in a square of [sizePx] centred on [center]. */
fun DrawScope.glyph(glyph: Glyph, center: Offset, sizePx: Float, color: Color, stroke: Float = 1.75f) {
  translate(center.x - sizePx / 2, center.y - sizePx / 2) {
    scale(sizePx / 24f, pivot = Offset.Zero) {
      drawPath(glyph.path, color, style = Stroke(stroke, cap = StrokeCap.Round, join = StrokeJoin.Round))
    }
  }
}

@Composable
fun Icon(glyph: Glyph, color: Color, modifier: Modifier = Modifier, size: Dp = 27.dp) {
  Canvas(modifier.size(size)) { glyph(glyph, this.center, this.size.width, color) }
}
