package casa.nerds.homie.ui

import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import androidx.tv.material3.MaterialTheme
import androidx.tv.material3.Typography
import androidx.tv.material3.darkColorScheme

object Palette {
  val background = Color(0xFF0E1116)
  val surface = Color(0xFF171C24)
  val surfaceHigh = Color(0xFF212833)
  val text = Color(0xFFE6EAF0)
  val muted = Color(0xFFA3ADBB)
  val accent = Color(0xFF5EEAD4)
  val onAccent = Color(0xFF00201C)
  val ok = Color(0xFF7EE7A8)
  val warn = Color(0xFFFFC46B)
  val error = Color(0xFFFF8A80)

  // From the logo (dev/brand.mjs): its mint ribbon, the lime bead and the deep teal tile.
  val mint = Color(0xFF04D899)
  val mintDeep = Color(0xFF008F6C)
  val mintLight = Color(0xFF64FBC6)
  val lime = Color(0xFFDFFF29)
  val teal = Color(0xFF08635B)
}

private val colors =
  darkColorScheme(
    primary = Palette.accent,
    onPrimary = Palette.onAccent,
    background = Palette.background,
    onBackground = Palette.text,
    surface = Palette.surface,
    onSurface = Palette.text,
    surfaceVariant = Palette.surfaceHigh,
    onSurfaceVariant = Palette.muted,
    inverseSurface = Palette.text,
    inverseOnSurface = Palette.background,
    error = Palette.error,
    border = Palette.accent,
  )

// Sized for a sofa about 3 m from a 1080p screen (960 x 540 dp): body text no smaller than 18 sp.
private val type =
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
fun HomieTheme(content: @Composable () -> Unit) = MaterialTheme(colorScheme = colors, typography = type, content = content)
