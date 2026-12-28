package youthoob.android.ui

import youthoob.shared.legible
import youthoob.shared.MovingLights
import androidx.compose.ui.unit.Density
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.platform.LocalContext
import androidx.compose.runtime.remember
import androidx.compose.runtime.CompositionLocalProvider
import android.app.ActivityManager
import android.content.Context
import android.os.Build
import youthoob.android.LookChoice
import youthoob.shared.asSkin
import youthoob.shared.LocalSkin
import youthoob.shared.GlassEffects
import youthoob.shared.Skin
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
fun isDark(settings: Settings) = when (settings.look) {
    LookChoice.PAPER -> false
    LookChoice.AURORA, LookChoice.CINEMA -> true
    else -> settings.theme != ThemeChoice.LIGHT && (settings.theme != ThemeChoice.SYSTEM || isSystemInDarkTheme())
}

@Composable
fun AppTheme(settings: Settings, content: @Composable () -> Unit) {
    val background = if (settings.theme == ThemeChoice.BLACK) Color.Black else Color(0xFF0F0F0F)
    val panel = if (settings.theme == ThemeChoice.BLACK) Color(0xFF0D0D0D) else Color(0xFF212121)
    val skin = skinOf(settings)
    val accent = skin?.accent ?: colorOf(settings.accent).legible(onLight = !isDark(settings))
    val onAccent = if (accent.luminance() > 0.3f) Color.Black else Color.White
    val usual = if (isDark(settings)) darkColorScheme(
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
    val density = LocalDensity.current
    val words = if (settings.look == LookChoice.PAPER) Density(density.density, density.fontScale * settings.textSize.scale) else density
    val glass = skin?.takeIf { it.kind == Skin.Kind.GLASS }
    val colors = if (glass != null) usual.copy(secondaryContainer = glass.button) else usual
    MaterialTheme(if (skin != null) colors.asSkin(skin) else colors, typography = Sizes) { CompositionLocalProvider(LocalSkin provides skin, LocalDensity provides words, content = content) }
}

/** The look that [settings] ask for, or null in the YouTube look. */
@Composable
fun skinOf(settings: Settings): Skin? {
    val dark = isDark(settings)
    val context = LocalContext.current
    val strong = remember { isStrong(context) }
    return remember(settings.look, settings.theme, settings.colors, settings.glassEffects, settings.movingLights, dark, strong) {
        val accent = settings.colors[settings.look]?.let(::colorOf)
        when (settings.look) {
            LookChoice.YOUTUBE -> null
            LookChoice.GLASS -> Skin(
                Skin.Kind.GLASS, if (!dark) Skin.Shade.LIGHT else if (settings.theme == ThemeChoice.BLACK) Skin.Shade.BLACK else Skin.Shade.DARK, accent,
                blurs = CAN_BLUR && (settings.glassEffects == GlassEffects.FULL || settings.glassEffects == GlassEffects.AUTO && strong),
            )
            LookChoice.AURORA -> Skin(Skin.Kind.AURORA, Skin.Shade.DARK, accent, moves = settings.movingLights == MovingLights.MOVING || settings.movingLights == MovingLights.AUTO && strong)
            LookChoice.PAPER -> Skin(Skin.Kind.PAPER, Skin.Shade.LIGHT, accent)
            LookChoice.CINEMA -> Skin(Skin.Kind.CINEMA, Skin.Shade.BLACK, accent)
        }
    }
}

/** Android can blur what is on the screen since version 12. */
val CAN_BLUR = Build.VERSION.SDK_INT >= Build.VERSION_CODES.S

/** Phones with much memory also have a graphics chip that blurs without stuttering. Those sold with 6 GB report a little less. */
private fun isStrong(context: Context): Boolean {
    val manager = context.getSystemService(ActivityManager::class.java)
    val memory = ActivityManager.MemoryInfo().also(manager::getMemoryInfo)
    return !manager.isLowRamDevice && memory.totalMem > 5_000_000_000
}

/** How much room the end of a page needs, so that the buttons that float there hide nothing. */
@Composable
fun roomBelow(): Dp = if (LocalSkin.current?.floats == true) FLOATING_NAVIGATION else 0.dp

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
