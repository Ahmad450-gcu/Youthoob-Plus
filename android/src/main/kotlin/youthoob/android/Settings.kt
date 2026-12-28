package youthoob.android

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
enum class LookChoice(val title: String) { YOUTUBE("YouTube"), GLASS("Glass") }

/** Whether videos play by themselves in lists such as Home. */
enum class PreviewChoice(val title: String) { ALWAYS("Always"), WIFI("Only on Wi-Fi"), OFF("Off") }

data class Settings(
    val look: LookChoice = LookChoice.YOUTUBE,
    /** Only matters in the Glass look. */
    val glassEffects: GlassEffects = GlassEffects.AUTO,
    val theme: ThemeChoice = ThemeChoice.SYSTEM,
    val accent: Int = 0xFF0033,
    /** The best quality to play, such as 1080. 0 fits the phone's screen. */
    val quality: Int = 0,
    val subtitles: Boolean = false,
    val autoplay: Boolean = true,
    val previews: PreviewChoice = PreviewChoice.ALWAYS,
    val hideShorts: Boolean = false,
    val skipSponsors: Boolean = true,
    val showDislikes: Boolean = true,
    val playInBackground: Boolean = true,
    /** Leaving the app keeps only the sound, without the small window. */
    val soundOnlyOutside: Boolean = false,
    val reportWatching: Boolean = true,
    /** The equalizer, in decibels for each of [youthoob.shared.Bands]. */
    val bands: List<Int> = SoundPreset.FLAT.bands,
)

class SettingsStore(context: Context) {
    private val saved = context.getSharedPreferences("settings", Context.MODE_PRIVATE)

    var current by mutableStateOf(
        Settings().let {
            Settings(
                look = LookChoice.entries.firstOrNull { look -> look.name == saved.getString("look", null) } ?: it.look,
                glassEffects = GlassEffects.entries.firstOrNull { effects -> effects.name == saved.getString("glassEffects", null) } ?: it.glassEffects,
                theme = ThemeChoice.entries.firstOrNull { theme -> theme.name == saved.getString("theme", null) } ?: it.theme,
                accent = saved.getInt("accent", it.accent),
                quality = saved.getInt("quality", it.quality),
                subtitles = saved.getBoolean("subtitles", it.subtitles),
                autoplay = saved.getBoolean("autoplay", it.autoplay),
                previews = PreviewChoice.entries.firstOrNull { choice -> choice.name == saved.getString("previews", null) } ?: it.previews,
                hideShorts = saved.getBoolean("hideShorts", it.hideShorts),
                skipSponsors = saved.getBoolean("skipSponsors", it.skipSponsors),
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
            putString("theme", new.theme.name)
            putInt("accent", new.accent)
            putInt("quality", new.quality)
            putBoolean("subtitles", new.subtitles)
            putBoolean("autoplay", new.autoplay)
            putString("previews", new.previews.name)
            putBoolean("hideShorts", new.hideShorts)
            putBoolean("skipSponsors", new.skipSponsors)
            putBoolean("showDislikes", new.showDislikes)
            putBoolean("playInBackground", new.playInBackground)
            putBoolean("soundOnlyOutside", new.soundOnlyOutside)
            putBoolean("reportWatching", new.reportWatching)
            putString("equalizer", new.bands.joinToString(","))
        }
    }
}
