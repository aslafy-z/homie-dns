package casa.nerds.homie.ui

import android.provider.Settings
import androidx.compose.animation.core.AnimationSpec
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.tween
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import androidx.tv.material3.MaterialTheme
import androidx.tv.material3.Typography
import androidx.tv.material3.darkColorScheme

/** The colors of the screens. The mint, the lime and the teal are the logo's (dev/brand.mjs). */
object Palette {
  val background = Color(0xFF0E1116)
  val surface = Color(0xFF171C24)
  val elevated = Color(0xFF212833)
  val line = Color(0xFF303844)
  val text = Color(0xFFE6EAF0)
  val secondary = Color(0xFFA3ADBB)
  val mint = Color(0xFF04D899)
  val mintLight = Color(0xFF64FBC6)
  val lime = Color(0xFFDFFF29)
  val teal = Color(0xFF08635B)
  val warning = Color(0xFFFFC46B)
  val error = Color(0xFFFF8A80)

  // The control that OK acts on: a light surface with dark text. Nothing else is light.
  val focus = Color(0xFFEDFFF9)
  val focusStart = Color(0xFFDBFFF3)
  val focusEnd = Color(0xFF9FFDDD)
  val onFocus = Color(0xFF062622)
  val onFocusSecondary = Color(0xFF385650)
  val onFocusDestructive = Color(0xFF822711)

  // The names the screens under the home screen use.
  val surfaceHigh = elevated
  val muted = secondary
  val accent = mintLight
  val onAccent = onFocus
  val ok = mintLight
  val warn = warning
}

/**
 * Text sizes. [Tv] reads from a sofa about 3 m from a 1080p screen (960 x 540 dp); [Phone] fits a
 * column about 400 dp wide. Nothing is smaller than 18 sp.
 */
class Type(state: Int, page: Int, wordmark: Int, resolver: Float, title: Float) {
  /** On, Off. */
  val state = TextStyle(fontSize = state.sp, lineHeight = (state + 7).sp, fontWeight = FontWeight.Bold)

  /** A state that takes more than a word: Starting, No network, Needs attention. */
  val stateLong = TextStyle(fontSize = (state * 0.64f).sp, lineHeight = (state * 0.74f).sp, fontWeight = FontWeight.Bold)
  val page = TextStyle(fontSize = page.sp, lineHeight = (page + 8).sp, fontWeight = FontWeight.Bold)
  val wordmark = TextStyle(fontSize = wordmark.sp, lineHeight = (wordmark + 8).sp, fontWeight = FontWeight.Bold, letterSpacing = (-0.02).em)
  val resolver = TextStyle(fontSize = resolver.sp, lineHeight = (resolver + 7).sp, fontWeight = FontWeight.Bold)
  val title = TextStyle(fontSize = title.sp, lineHeight = (title + 5.5f).sp, fontWeight = FontWeight.Bold)
  val text = TextStyle(fontSize = 20.sp, lineHeight = 28.sp)
  val caption = TextStyle(fontSize = 18.sp, lineHeight = 24.sp)
  val label = TextStyle(fontSize = 18.sp, lineHeight = 24.sp, fontWeight = FontWeight.Bold)
  val button = TextStyle(fontSize = 20.sp, lineHeight = 26.sp, fontWeight = FontWeight.Bold)

  companion object {
    val Tv = Type(state = 43, page = 34, wordmark = 32, resolver = 29f, title = 24.5f)
    val Phone = Type(state = 43, page = 27, wordmark = 27, resolver = 27f, title = 21f)
  }
}

/**
 * How the screens are laid out, decided once for the whole window. The device, the room left
 * inside the margins and the way a control is reached (remote or finger, read from the input mode
 * where it matters) are three separate things: a TV always keeps its overscan margins, and two
 * panes show only when both fit.
 */
data class Layout(
  /** An Android TV: 5 % of the screen stays clear on every side, and the text says "TV". */
  val tv: Boolean,
  /** Two panes side by side; otherwise one scrolling column. */
  val wide: Boolean,
) {
  val horizontal: Dp
    get() = if (tv) 48.dp else 18.dp

  val vertical: Dp
    get() = if (tv) 27.dp else 18.dp

  val type: Type
    get() = if (wide) Type.Tv else Type.Phone

  companion object {
    /** The width two panes need between the margins, and the height the home screen's four rows need. */
    const val PANES_WIDTH = 600f
    const val PANES_HEIGHT = 480f

    fun of(tv: Boolean, widthDp: Float, heightDp: Float): Layout {
      val margin = if (tv) 48f else 18f
      return Layout(tv, wide = tv || (widthDp - 2 * margin >= PANES_WIDTH && heightDp >= PANES_HEIGHT))
    }
  }
}

val LocalLayout = staticCompositionLocalOf { Layout(tv = true, wide = true) }

/** Durations in milliseconds: the focus moving to a control, and the switch's bead crossing its track. */
object Motion {
  const val FOCUS = 110
  const val SWITCH = 220
}

/** False when the system's animations are turned off (Accessibility, Remove animations). */
val LocalMotion = staticCompositionLocalOf { true }

/** A [ms] long change, or an immediate one when animations are turned off. */
@Composable
fun <T> motion(ms: Int): AnimationSpec<T> = if (LocalMotion.current) tween(ms) else snap()

private val colors =
  darkColorScheme(
    primary = Palette.mintLight,
    onPrimary = Palette.onFocus,
    background = Palette.background,
    onBackground = Palette.text,
    surface = Palette.surface,
    onSurface = Palette.text,
    surfaceVariant = Palette.elevated,
    onSurfaceVariant = Palette.secondary,
    error = Palette.error,
  )

private val typography =
  Typography(
    displaySmall = TextStyle(fontSize = 44.sp, lineHeight = 52.sp, fontWeight = FontWeight.SemiBold),
    headlineMedium = TextStyle(fontSize = 32.sp, lineHeight = 40.sp, fontWeight = FontWeight.SemiBold),
    headlineSmall = TextStyle(fontSize = 26.sp, lineHeight = 32.sp, fontWeight = FontWeight.SemiBold),
    titleLarge = TextStyle(fontSize = 24.sp, lineHeight = 30.sp, fontWeight = FontWeight.Medium),
    titleMedium = TextStyle(fontSize = 22.sp, lineHeight = 28.sp, fontWeight = FontWeight.Medium),
    titleSmall = TextStyle(fontSize = 20.sp, lineHeight = 26.sp, fontWeight = FontWeight.Medium),
    bodyLarge = TextStyle(fontSize = 20.sp, lineHeight = 28.sp),
    bodyMedium = TextStyle(fontSize = 18.sp, lineHeight = 24.sp),
    bodySmall = TextStyle(fontSize = 18.sp, lineHeight = 24.sp),
    labelLarge = TextStyle(fontSize = 20.sp, lineHeight = 26.sp, fontWeight = FontWeight.Medium),
    labelMedium = TextStyle(fontSize = 18.sp, lineHeight = 24.sp, fontWeight = FontWeight.Medium),
    labelSmall = TextStyle(fontSize = 18.sp, lineHeight = 24.sp, fontWeight = FontWeight.Medium),
  )

@Composable
fun HomieTheme(content: @Composable () -> Unit) {
  val context = LocalContext.current
  val animated = remember { Settings.Global.getFloat(context.contentResolver, Settings.Global.ANIMATOR_DURATION_SCALE, 1f) != 0f }
  CompositionLocalProvider(LocalMotion provides animated) { MaterialTheme(colorScheme = colors, typography = typography, content = content) }
}
