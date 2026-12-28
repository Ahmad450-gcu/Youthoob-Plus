package youthoob.desktop

import androidx.compose.ui.unit.dp
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.runtime.remember
import youthoob.shared.asGlass
import youthoob.shared.LocalGlass
import youthoob.shared.GlassEffects
import youthoob.shared.Glass
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.foundation.LocalIndication
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.ColorScheme
import androidx.compose.material.ripple.RippleAlpha
import androidx.compose.material3.LocalRippleConfiguration
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.RippleConfiguration
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.platform.Font
import androidx.compose.ui.unit.sp

val AccentColors = listOf(
    "Red" to 0xFF0033, "Blue" to 0x3EA6FF, "Green" to 0x2ECC71, "Purple" to 0xA78BFA,
    "Orange" to 0xFF9F43, "Pink" to 0xFF6FB5, "Teal" to 0x2DD4BF, "White" to 0xF1F1F1,
)

fun accentColor(rgb: Int) = Color(0xFF000000 or rgb.toLong())

@Composable
fun AppTheme(settings: Settings, content: @Composable () -> Unit) {
    val glass = glassOf(settings)
    val accent = accentColor(settings.accent)
    val usual = when (settings.theme) {
        ThemeChoice.LIGHT -> light(accent)
        ThemeChoice.DARK -> dark(accent)
        ThemeChoice.BLACK -> black(accent)
        ThemeChoice.SYSTEM -> if (isSystemInDarkTheme()) dark(accent) else light(accent)
    }
    val colors = if (glass != null) usual.asGlass(glass) else usual
    MaterialTheme(colors, typography = YouTubeType) {
        CompositionLocalProvider(LocalIndication provides HoverLight(colors.onBackground), LocalRippleConfiguration provides YouTubeHover, LocalGlass provides glass, content = content)
    }
}

/** The glass that [settings] ask for, or null in the other looks. */
@Composable
fun glassOf(settings: Settings): Glass? {
    val shade = when (settings.theme) {
        ThemeChoice.LIGHT -> Glass.Shade.LIGHT
        ThemeChoice.DARK -> Glass.Shade.DARK
        ThemeChoice.BLACK -> Glass.Shade.BLACK
        ThemeChoice.SYSTEM -> if (isSystemInDarkTheme()) Glass.Shade.DARK else Glass.Shade.LIGHT
    }
    val blurs = when (settings.glassEffects) {
        GlassEffects.FULL -> true
        GlassEffects.LITE -> false
        GlassEffects.AUTO -> LocalCanBlur.current
    }
    return remember(settings.layout, shade, settings.accent, blurs) { if (settings.layout == LayoutChoice.GLASS) Glass(shade, accentColor(settings.accent), blurs) else null }
}

/** Whether this computer draws with its graphics card. Without one, a blur takes too long. */
val LocalCanBlur = staticCompositionLocalOf { true }

/** The space between cards. In Glass each card has a pane around it, which needs some of it. */
@Composable
fun cardGap() = if (LocalGlass.current != null) 24.dp else 16.dp

private val Roboto = FontFamily(
    listOf("Regular" to FontWeight.Normal, "Medium" to FontWeight.Medium, "Bold" to FontWeight.Bold)
        .map { (name, weight) -> Font("fonts/ttf/Roboto/Roboto-$name.ttf", weight) },
)

/** The narrow letters of YouTube's headings. Its own font is not free, and this one is close. */
private val Heading = FontFamily(Font("fonts/ttf/Roboto/RobotoCondensed-Bold.ttf", FontWeight.Bold))

private fun heading(size: Int, line: Int, spacing: Float = 0f) =
    TextStyle(fontFamily = Heading, fontSize = size.sp, lineHeight = line.sp, fontWeight = FontWeight.Bold, letterSpacing = spacing.sp)

private fun type(size: Int, line: Int, weight: FontWeight = FontWeight.Normal) =
    TextStyle(fontFamily = Roboto, fontSize = size.sp, lineHeight = line.sp, fontWeight = weight, letterSpacing = 0.sp)

/** The text sizes of youtube.com. */
private val YouTubeType = Typography(
    headlineLarge = heading(36, 50, -0.6f), headlineMedium = heading(28, 38), headlineSmall = heading(20, 28),
    titleLarge = heading(20, 28, 0.1f), titleMedium = type(16, 22, FontWeight.Medium), titleSmall = type(14, 20, FontWeight.Medium),
    bodyLarge = type(16, 24), bodyMedium = type(14, 20), bodySmall = type(12, 18),
    labelLarge = type(14, 20, FontWeight.Medium), labelMedium = type(12, 18, FontWeight.Medium), labelSmall = type(10, 14),
)

/** The blue of YouTube's "Sign in" button. */
@Composable
fun callToAction() = linkColor()

/** The same strength as [HoverLight], for the buttons of Material, which draw their own. */
private val YouTubeHover = RippleConfiguration(rippleAlpha = RippleAlpha(draggedAlpha = 0.1f, focusedAlpha = 0.1f, hoveredAlpha = 0.1f, pressedAlpha = 0.2f))

private fun readableOn(color: Color) = if (color.luminance() > 0.3f) Color.Black else Color.White

private fun light(accent: Color): ColorScheme {
    // Pale accents are unreadable on white, so darken them.
    val strong = if (accent.luminance() > 0.3f) {
        Color(accent.red * 0.55f, accent.green * 0.55f, accent.blue * 0.55f)
    } else {
        accent
    }
    return lightColorScheme(
        primary = strong, onPrimary = readableOn(strong), secondaryContainer = strong.copy(alpha = 0.15f),
        background = Color.White, surface = Color.White, surfaceVariant = Color(0xFFF1F1F1),
        surfaceContainer = Color.White, surfaceContainerLow = Color.White, outlineVariant = Color(0xFFDDDDDD),
        onBackground = Color(0xFF0F0F0F), onSurface = Color(0xFF0F0F0F), onSurfaceVariant = Color(0xFF5A5A5A),
    )
}

private fun dark(accent: Color) = darkColorScheme(
    primary = accent, onPrimary = readableOn(accent), secondaryContainer = accent.copy(alpha = 0.25f),
    background = Color(0xFF0F0F0F), surface = Color(0xFF0F0F0F), surfaceVariant = Color(0xFF272727),
    surfaceContainer = Color(0xFF282828), surfaceContainerLow = Color(0xFF212121), outlineVariant = Color(0xFF3A3A3A),
    onBackground = Color(0xFFF1F1F1), onSurface = Color(0xFFF1F1F1), onSurfaceVariant = Color(0xFFAAAAAA),
)

private fun black(accent: Color) = dark(accent).copy(
    background = Color.Black, surface = Color.Black, surfaceContainer = Color.Black, surfaceContainerLow = Color.Black,
    surfaceVariant = Color(0xFF161616), outlineVariant = Color(0xFF2A2A2A),
)
