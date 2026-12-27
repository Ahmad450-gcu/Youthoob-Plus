package youthoob.android.ui

import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import youthoob.android.R
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import youthoob.android.Settings
import youthoob.android.ThemeChoice

val AccentColors = listOf(
    "Red" to 0xFF0033, "Blue" to 0x3EA6FF, "Green" to 0x2ECC71, "Purple" to 0xA78BFA,
    "Orange" to 0xFF9F43, "Pink" to 0xFF6FB5, "Teal" to 0x2DD4BF,
)

fun colorOf(rgb: Int) = Color(0xFF000000 or rgb.toLong())

@Composable
fun isDark(settings: Settings) = settings.theme != ThemeChoice.LIGHT && (settings.theme != ThemeChoice.SYSTEM || isSystemInDarkTheme())

@Composable
fun AppTheme(settings: Settings, content: @Composable () -> Unit) {
    val accent = colorOf(settings.accent)
    val onAccent = if (accent.luminance() > 0.3f) Color.Black else Color.White
    val background = if (settings.theme == ThemeChoice.BLACK) Color.Black else Color(0xFF0F0F0F)
    val panel = if (settings.theme == ThemeChoice.BLACK) Color(0xFF0D0D0D) else Color(0xFF212121)
    val colors = if (isDark(settings)) darkColorScheme(
        primary = accent, onPrimary = onAccent, secondaryContainer = Color(0xFF3A3A3A), onSecondaryContainer = Color(0xFFF1F1F1),
        background = background, surface = background, surfaceVariant = Color(0xFF272727), surfaceContainer = background,
        surfaceContainerLow = panel, surfaceContainerHigh = panel, surfaceContainerHighest = Color(0xFF3A3A3A), outlineVariant = Color(0xFF303030),
        onBackground = Color(0xFFF1F1F1), onSurface = Color(0xFFF1F1F1), onSurfaceVariant = Color(0xFFAAAAAA),
    ) else lightColorScheme(
        primary = accent, onPrimary = onAccent, secondaryContainer = Color(0xFFE5E5E5), onSecondaryContainer = Color(0xFF0F0F0F),
        background = Color.White, surface = Color.White, surfaceVariant = Color(0xFFF2F2F2), surfaceContainer = Color.White,
        surfaceContainerLow = Color.White, surfaceContainerHigh = Color.White, surfaceContainerHighest = Color(0xFFE5E5E5), outlineVariant = Color(0xFFE5E5E5),
        onBackground = Color(0xFF0F0F0F), onSurface = Color(0xFF0F0F0F), onSurfaceVariant = Color(0xFF606060),
    )
    MaterialTheme(colors, typography = Sizes, content = content)
}

private val Roboto = FontFamily(Font(R.font.roboto_regular), Font(R.font.roboto_medium, FontWeight.Medium), Font(R.font.roboto_bold, FontWeight.Bold))

/** The narrow letters of YouTube's headings. Its own font is not free, and this one is close. */
private val Heading = FontFamily(Font(R.font.roboto_condensed_bold, FontWeight.Bold))

private fun type(size: Int, line: Int, weight: FontWeight = FontWeight.Normal, family: FontFamily = Roboto) =
    TextStyle(fontSize = size.sp, lineHeight = line.sp, fontWeight = weight, fontFamily = family, letterSpacing = 0.sp)

private val Sizes = Typography(
    headlineMedium = type(24, 32, FontWeight.Bold, Heading), headlineSmall = type(20, 28, FontWeight.Bold, Heading),
    titleLarge = type(18, 24, FontWeight.Bold, Heading), titleMedium = type(16, 22, FontWeight.Medium), titleSmall = type(14, 20, FontWeight.Medium),
    bodyLarge = type(16, 22), bodyMedium = type(14, 20), bodySmall = type(12, 18),
    labelLarge = type(14, 20, FontWeight.Medium), labelMedium = type(12, 18, FontWeight.Medium), labelSmall = type(11, 13),
)
