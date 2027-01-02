package youthoob.android

import youthoob.core.SkipKind
import youthoob.shared.PictureSize
import youthoob.shared.TextSize
import youthoob.shared.MovingLights
import youthoob.shared.GlassEffects
import android.content.Context
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.core.content.edit
import youthoob.shared.SoundPreset
import youthoob.shared.bandsFrom

enum class ThemeChoice(val title: String) { SYSTEM("Same as the phone"), LIGHT("Light"), DARK("Dark"), BLACK("True black") }

/** How the whole app looks. */
enum class LookChoice(val title: String) {
    YOUTUBE("YouTube"), GLASS("Glass"), AURORA("Aurora"), PAPER("Paper"), CINEMA("Cinema");

    /** Paper is always bright, and Aurora and Cinema are always dark. */
    val hasThemes get() = this == YOUTUBE || this == GLASS
}

/** Whether videos play by themselves in lists such as Home. */
enum class PreviewChoice(val title: String) { ALWAYS("Always"), WIFI("Only on Wi-Fi"), OFF("Off") }

data class Settings(
    val look: LookChoice = LookChoice.YOUTUBE,
    /** Only matters in the Glass look. */
    val glassEffects: GlassEffects = GlassEffects.AUTO,
    /** Whether the page of a video glows in its colors in the Glass look. */
    val glassGlow: Boolean = true,
    /** Only matters in the Aurora look. */
    val movingLights: MovingLights = MovingLights.AUTO,
    /** Only matters in the Paper look. */
    val textSize: TextSize = TextSize.NORMAL,
    /** Only matters in the Cinema look. */
    val pictureSize: PictureSize = PictureSize.LARGE,
    val theme: ThemeChoice = ThemeChoice.SYSTEM,
    val accent: Int = 0xFF0033,
    /** The colors picked for the other looks. A look that is not here keeps its own. */
    val colors: Map<LookChoice, Int> = emptyMap(),
    /** The best quality to play, such as 1080. 0 fits the phone's screen. */
    val quality: Int = 0,
    val subtitles: Boolean = false,
    val autoplay: Boolean = true,
    val previews: PreviewChoice = PreviewChoice.ALWAYS,
    val hideShorts: Boolean = false,
    /** Whether Home may still offer the sign-in on YouTube's website. */
    val offersWebsite: Boolean = true,
    val skipSponsors: Boolean = true,
    val skipIntros: Boolean = true,
    /** Requests to like and to subscribe. */
    val skipReminders: Boolean = true,
    /** Shows titles that viewers wrote, where there are any. */
    val honestTitles: Boolean = false,
    val showDislikes: Boolean = true,
    val playInBackground: Boolean = true,
    /** Leaving the app keeps only the sound, without the small window. */
    val soundOnlyOutside: Boolean = false,
    val reportWatching: Boolean = true,
    /** The equalizer, in decibels for each of [youthoob.shared.Bands]. */
    val bands: List<Int> = SoundPreset.FLAT.bands,
) {
    val skips get() = setOfNotNull(SkipKind.SPONSOR.takeIf { skipSponsors }, SkipKind.INTRO.takeIf { skipIntros }, SkipKind.REMINDER.takeIf { skipReminders })
}

class SettingsStore(context: Context) {
    private val saved = context.getSharedPreferences("settings", Context.MODE_PRIVATE)

    var current by mutableStateOf(
        Settings().let {
            Settings(
                look = LookChoice.entries.firstOrNull { look -> look.name == saved.getString("look", null) } ?: it.look,
                glassEffects = GlassEffects.entries.firstOrNull { effects -> effects.name == saved.getString("glassEffects", null) } ?: it.glassEffects,
                glassGlow = saved.getBoolean("glassGlow", it.glassGlow),
                movingLights = MovingLights.entries.firstOrNull { lights -> lights.name == saved.getString("movingLights", null) } ?: it.movingLights,
                textSize = TextSize.entries.firstOrNull { size -> size.name == saved.getString("textSize", null) } ?: it.textSize,
                pictureSize = PictureSize.entries.firstOrNull { size -> size.name == saved.getString("pictureSize", null) } ?: it.pictureSize,
                theme = ThemeChoice.entries.firstOrNull { theme -> theme.name == saved.getString("theme", null) } ?: it.theme,
                accent = saved.getInt("accent", it.accent),
                colors = colorsIn(saved.getString("colors", null)),
                quality = saved.getInt("quality", it.quality),
                subtitles = saved.getBoolean("subtitles", it.subtitles),
                autoplay = saved.getBoolean("autoplay", it.autoplay),
                previews = PreviewChoice.entries.firstOrNull { choice -> choice.name == saved.getString("previews", null) } ?: it.previews,
                hideShorts = saved.getBoolean("hideShorts", it.hideShorts),
                offersWebsite = saved.getBoolean("offersWebsite", it.offersWebsite),
                skipSponsors = saved.getBoolean("skipSponsors", it.skipSponsors),
                skipIntros = saved.getBoolean("skipIntros", it.skipIntros),
                skipReminders = saved.getBoolean("skipReminders", it.skipReminders),
                honestTitles = saved.getBoolean("honestTitles", it.honestTitles),
                showDislikes = saved.getBoolean("showDislikes", it.showDislikes),
                playInBackground = saved.getBoolean("playInBackground", it.playInBackground),
                soundOnlyOutside = saved.getBoolean("soundOnlyOutside", it.soundOnlyOutside),
                reportWatching = saved.getBoolean("reportWatching", it.reportWatching),
                bands = bandsFrom(saved.getString("equalizer", null)),
            )
        },
    )
        private set

    fun update(change: (Settings) -> Settings) {
        val new = change(current)
        current = new
        saved.edit {
            putString("look", new.look.name)
            putString("glassEffects", new.glassEffects.name)
            putBoolean("glassGlow", new.glassGlow)
            putString("movingLights", new.movingLights.name)
            putString("textSize", new.textSize.name)
            putString("pictureSize", new.pictureSize.name)
            putString("theme", new.theme.name)
            putInt("accent", new.accent)
            putString("colors", textOf(new.colors))
            putInt("quality", new.quality)
            putBoolean("subtitles", new.subtitles)
            putBoolean("autoplay", new.autoplay)
            putString("previews", new.previews.name)
            putBoolean("hideShorts", new.hideShorts)
            putBoolean("offersWebsite", new.offersWebsite)
            putBoolean("skipSponsors", new.skipSponsors)
            putBoolean("skipIntros", new.skipIntros)
            putBoolean("skipReminders", new.skipReminders)
            putBoolean("honestTitles", new.honestTitles)
            putBoolean("showDislikes", new.showDislikes)
            putBoolean("playInBackground", new.playInBackground)
            putBoolean("soundOnlyOutside", new.soundOnlyOutside)
            putBoolean("reportWatching", new.reportWatching)
            putString("equalizer", new.bands.joinToString(","))
        }
    }
}

private fun colorsIn(saved: String?): Map<LookChoice, Int> = saved.orEmpty().split(',').mapNotNull { part ->
    val look = LookChoice.entries.firstOrNull { it.name == part.substringBefore(':') } ?: return@mapNotNull null
    part.substringAfter(':').toIntOrNull(16)?.let { look to it }
}.toMap()

private fun textOf(colors: Map<LookChoice, Int>) = colors.entries.joinToString(",") { "${it.key.name}:${it.value.toString(16)}" }
