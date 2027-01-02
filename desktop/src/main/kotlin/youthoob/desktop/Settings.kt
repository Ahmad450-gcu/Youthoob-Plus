package youthoob.desktop

import youthoob.core.SkipKind
import youthoob.shared.PictureSize
import youthoob.shared.TextSize
import youthoob.shared.MovingLights
import youthoob.shared.GlassEffects
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import java.io.File
import java.util.Properties
import youthoob.shared.bandsFrom

enum class ThemeChoice(val label: String) {
    SYSTEM("Same as Windows"),
    LIGHT("Light"),
    DARK("Dark"),
    BLACK("True black"),
}

enum class LayoutChoice(val label: String) {
    YOUTUBE("YouTube style"),
    SIMPLE("Youthoob+ style"),
    GLASS("Glass"),
    AURORA("Aurora"),
    PAPER("Paper"),
    CINEMA("Cinema");

    /** Paper is always bright, and Aurora and Cinema are always dark. */
    val hasThemes get() = this == YOUTUBE || this == SIMPLE || this == GLASS
}

data class Settings(
    val layout: LayoutChoice = LayoutChoice.YOUTUBE,
    val theme: ThemeChoice = ThemeChoice.DARK,
    /** Only matters in the Glass look. */
    val glassEffects: GlassEffects = GlassEffects.AUTO,
    /** Only matters in the Aurora look. */
    val movingLights: MovingLights = MovingLights.AUTO,
    /** Only matters in the Paper look. */
    val textSize: TextSize = TextSize.NORMAL,
    /** Only matters in the Cinema look. */
    val pictureSize: PictureSize = PictureSize.LARGE,
    /** Accent color as 0xRRGGBB. */
    val accent: Int = 0xFF0033,
    /** The colors picked for the other looks. A look that is not here keeps its own. */
    val colors: Map<LayoutChoice, Int> = emptyMap(),
    val quality: Int = 1080,
    val hideShorts: Boolean = false,
    /** Whether Home may still offer the sign-in on YouTube's website. */
    val offersWebsite: Boolean = true,
    val volume: Int = 80,
    /** Only matters while signed in. */
    val reportWatching: Boolean = true,
    val autoplay: Boolean = true,
    /** Language to show subtitles in, such as "en". Empty when they are off. */
    val subtitles: String = "",
    /** Keeps a video playing in the corner after leaving its page. */
    val miniPlayer: Boolean = true,
    val skipSponsors: Boolean = true,
    val skipIntros: Boolean = true,
    /** Requests to like and to subscribe. */
    val skipReminders: Boolean = true,
    /** Shows titles that viewers wrote, where there are any. */
    val honestTitles: Boolean = false,
    /** Asks Return YouTube Dislike about each opened video. */
    val showDislikes: Boolean = true,
    val sound: Sound = Sound(),
    /** Colors of the video around it. Only in dark themes. */
    val glow: Boolean = false,
    /** The same in the Glass look, where it belongs to the glass. */
    val glassGlow: Boolean = true,
    /** Plays a preview while the mouse rests on a video. */
    val hoverPreviews: Boolean = true,
    /** Shows a Windows message when a followed channel uploads. */
    val notifyUploads: Boolean = true,
    /** Closing the window leaves the app running next to the clock, so that notifications still arrive. */
    val keepRunning: Boolean = false,
    /** Gets a new version of the backup tool once a day, when there is one. */
    val updateBackup: Boolean = true,
) {
    val skips get() = setOfNotNull(SkipKind.SPONSOR.takeIf { skipSponsors }, SkipKind.INTRO.takeIf { skipIntros }, SkipKind.REMINDER.takeIf { skipReminders })
}

/** Keeps settings in a small text file and saves every change. */
class SettingsStore(private val file: File) {
    var current by mutableStateOf(read())
        private set

    fun update(change: (Settings) -> Settings) {
        current = change(current)
        val values = Properties().apply {
            setProperty("layout", current.layout.name)
            setProperty("theme", current.theme.name)
            setProperty("glassEffects", current.glassEffects.name)
            setProperty("movingLights", current.movingLights.name)
            setProperty("textSize", current.textSize.name)
            setProperty("pictureSize", current.pictureSize.name)
            setProperty("accent", current.accent.toString(16))
            setProperty("colors", textOf(current.colors))
            setProperty("quality", current.quality.toString())
            setProperty("hideShorts", current.hideShorts.toString())
            setProperty("offersWebsite", current.offersWebsite.toString())
            setProperty("volume", current.volume.toString())
            setProperty("reportWatching", current.reportWatching.toString())
            setProperty("autoplay", current.autoplay.toString())
            setProperty("subtitles", current.subtitles)
            setProperty("miniPlayer", current.miniPlayer.toString())
            setProperty("hoverPreviews", current.hoverPreviews.toString())
            setProperty("skipSponsors", current.skipSponsors.toString())
            setProperty("skipIntros", current.skipIntros.toString())
            setProperty("skipReminders", current.skipReminders.toString())
            setProperty("honestTitles", current.honestTitles.toString())
            setProperty("boost", current.sound.boost.toString())
            setProperty("equalizer", current.sound.bands.joinToString(","))
            setProperty("skipSilence", current.sound.skipSilence.toString())
            setProperty("glow", current.glow.toString())
            setProperty("glassGlow", current.glassGlow.toString())
            setProperty("showDislikes", current.showDislikes.toString())
            setProperty("notifyUploads", current.notifyUploads.toString())
            setProperty("keepRunning", current.keepRunning.toString())
            setProperty("updateBackup", current.updateBackup.toString())
        }
        file.parentFile.mkdirs()
        file.writer().use { values.store(it, "Youthoob+ settings") }
    }

    private fun read(): Settings {
        val default = Settings()
        val values = Properties()
        runCatching { file.reader().use(values::load) }.onFailure { return default }
        fun flag(name: String, default: Boolean) = values.getProperty(name)?.toBooleanStrictOrNull() ?: default
        return Settings(
            layout = LayoutChoice.entries.find { it.name == values.getProperty("layout") } ?: default.layout,
            theme = ThemeChoice.entries.find { it.name == values.getProperty("theme") } ?: default.theme,
            glassEffects = GlassEffects.entries.find { it.name == values.getProperty("glassEffects") } ?: default.glassEffects,
            movingLights = MovingLights.entries.find { it.name == values.getProperty("movingLights") } ?: default.movingLights,
            textSize = TextSize.entries.find { it.name == values.getProperty("textSize") } ?: default.textSize,
            pictureSize = PictureSize.entries.find { it.name == values.getProperty("pictureSize") } ?: default.pictureSize,
            accent = values.getProperty("accent")?.toIntOrNull(16) ?: default.accent,
            colors = colorsIn(values.getProperty("colors")),
            quality = values.getProperty("quality")?.toIntOrNull() ?: default.quality,
            hideShorts = values.getProperty("hideShorts")?.toBooleanStrictOrNull() ?: default.hideShorts,
            offersWebsite = values.getProperty("offersWebsite")?.toBooleanStrictOrNull() ?: default.offersWebsite,
            volume = values.getProperty("volume")?.toIntOrNull()?.coerceIn(0, 100) ?: default.volume,
            // Anything unreadable counts as off, because this one sends data.
            reportWatching = values.getProperty("reportWatching")?.let { it == "true" } ?: default.reportWatching,
            autoplay = values.getProperty("autoplay")?.toBooleanStrictOrNull() ?: default.autoplay,
            subtitles = values.getProperty("subtitles") ?: default.subtitles,
            miniPlayer = flag("miniPlayer", default.miniPlayer),
            hoverPreviews = flag("hoverPreviews", default.hoverPreviews),
            skipSponsors = flag("skipSponsors", default.skipSponsors),
            skipIntros = flag("skipIntros", default.skipIntros),
            skipReminders = flag("skipReminders", default.skipReminders),
            honestTitles = flag("honestTitles", false),
            sound = Sound(
                boost = values.getProperty("boost")?.toIntOrNull()?.coerceIn(100, Boosts.last()) ?: 100,
                bands = bandsFrom(values.getProperty("equalizer")),
                skipSilence = flag("skipSilence", false),
            ),
            glow = flag("glow", default.glow),
            glassGlow = flag("glassGlow", default.glassGlow),
            // Anything unreadable counts as off, because this one sends data too.
            showDislikes = values.getProperty("showDislikes")?.let { it == "true" } ?: default.showDislikes,
            notifyUploads = flag("notifyUploads", default.notifyUploads),
            keepRunning = flag("keepRunning", default.keepRunning),
            // Anything unreadable counts as off, because this one installs something.
            updateBackup = values.getProperty("updateBackup")?.let { it == "true" } ?: default.updateBackup,
        )
    }
}

private fun colorsIn(saved: String?): Map<LayoutChoice, Int> = saved.orEmpty().split(',').mapNotNull { part ->
    val look = LayoutChoice.entries.firstOrNull { it.name == part.substringBefore(':') } ?: return@mapNotNull null
    part.substringAfter(':').toIntOrNull(16)?.let { look to it }
}.toMap()

private fun textOf(colors: Map<LayoutChoice, Int>) = colors.entries.joinToString(",") { "${it.key.name}:${it.value.toString(16)}" }
