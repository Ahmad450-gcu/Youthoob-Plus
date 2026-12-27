package youthoob.shared

import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathFillType
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.addPathNodes
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import youthoob.core.ChannelMark
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

private const val NOTE = "M12.4 7v5.8c-.32-.19-.7-.3-1.1-.3-1.22 0-2.2.98-2.2 2.2s.98 2.2 2.2 2.2 2.2-.98 2.2-2.2V9.2h2.2V7z"
private const val TICK = "M10.6 16.4L6.6 12.4L8 11L10.6 13.6L16 8.2L17.4 9.6z"
private const val CIRCLE = "M12 2a10 10 0 1 0 0 20a10 10 0 1 0 0-20z"

/** A circle with twelve small waves around it. */
private val Rosette = buildString {
    fun point(step: Int): String {
        val angle = step * PI / 6
        return "%.2f %.2f".format(java.util.Locale.ROOT, 12 + 9.6 * sin(angle), 12 - 9.6 * cos(angle))
    }
    append("M${point(0)}")
    for (step in 1..12) append("A2.7 2.7 0 0 1 ${point(step)}")
    append("z")
}

/** [inside] is cut out of [outside]. */
private fun cutIcon(name: String, outside: String, inside: String) = ImageVector.Builder(name, 24.dp, 24.dp, 24f, 24f)
    .addPath(addPathNodes(outside + inside), pathFillType = PathFillType.EvenOdd, fill = SolidColor(Color.Black)).build()

private val ArtistMark by lazy { cutIcon("Artist", CIRCLE, NOTE) }
private val LargeArtistMark by lazy { cutIcon("Artist, large", Rosette, NOTE) }
private val LargeTickMark by lazy { cutIcon("Verified, large", Rosette, TICK) }

/** The thin triangle before a number of views. */
val ViewsIcon: ImageVector by lazy { lineIcon("Views", "M6.5 4.5L19 12L6.5 19.5z", width = 1.8f) }
val NoteIcon: ImageVector by lazy {
    ImageVector.Builder("Music", 24.dp, 24.dp, 24f, 24f).addPath(addPathNodes("M11 2v11.1a5 5 0 1 0 3 4.6V8h5V2z"), fill = SolidColor(Color.Black)).build()
}
val VideosIcon: ImageVector by lazy { lineIcon("Videos", "M3.5 4.5h17v15h-17z", "M9.5 8.3v7.4l6-3.7z", width = 1.8f) }
val PeopleIcon: ImageVector by lazy {
    lineIcon("Subscribers", "M9 4.5a3.7 3.7 0 1 0 0 7.4a3.7 3.7 0 1 0 0-7.4zM2.5 19.5c.4-3.4 3-5 6.5-5s6.1 1.6 6.5 5M15.5 4.7a3.7 3.7 0 0 1 0 7M18 15c2 .7 3.2 2.200 3.5 4.500", width = 1.8f)
}
val PlaylistIcon: ImageVector by lazy { lineIcon("Playlist", "M3 5h18M3 10h18M3 15h9M3 20h9", "M15 13.500v8l6.500-4z", width = 2f) }

/** The tick or note behind a channel's name. [large] is the one at the top of the channel's own page. */
@Composable
fun MarkIcon(mark: ChannelMark, modifier: Modifier = Modifier, size: Dp = 14.dp, large: Boolean = false, color: Color = MaterialTheme.colorScheme.onSurfaceVariant) {
    val artist = mark == ChannelMark.ARTIST
    if (mark == ChannelMark.NONE) return
    Icon(if (large) (if (artist) LargeArtistMark else LargeTickMark) else markIcon(artist), if (artist) "Official artist" else "Verified", modifier.size(size), color)
}

internal fun markIcon(artist: Boolean) = if (artist) ArtistMark else Icons.Filled.CheckCircle

private const val SHORTS_OUTSIDE =
    "M17.77 10.32c-.77-.32-1.2-.5-1.2-.5L18 9.06c1.84-.96 2.53-3.23 1.56-5.06s-3.24-2.53-5.07-1.56L6 6.94c-1.29.68-2.07 2.04-2 3.49.07 1.42.93 2.67 2.22 3.25" +
        ".03.01 1.2.5 1.2.5L6 14.93c-1.83.97-2.53 3.24-1.56 5.07.97 1.83 3.24 2.53 5.07 1.56l8.5-4.5c1.29-.68 2.06-2.04 1.99-3.49-.07-1.42-.94-2.68-2.23-3.25z"
private const val SHORTS_INSIDE =
    "M17.54 16.18l-8.5 4.5c-1.34.71-3.01.2-3.72-1.14-.71-1.34-.2-3.01 1.14-3.72l2.04-1.08v-1.21l-.69-.28-1.11-.46c-.99-.41-1.65-1.35-1.7-2.41-.05-1.06.52-2.06 1.46-2.56" +
        "l8.5-4.5c1.34-.71 3.01-.2 3.72 1.14.71 1.34.2 3.01-1.14 3.72L15.5 9.26v1.21l1.8.74c.99.41 1.65 1.35 1.7 2.41.05 1.06-.52 2.06-1.46 2.56z"
private const val SHORTS_PLAY = "M10 14.65v-5.3L15 12l-5 2.65z"

private fun shortsIcon(name: String, path: String) = ImageVector.Builder(name, 24.dp, 24.dp, 24f, 24f)
    .addPath(addPathNodes(path), pathFillType = PathFillType.EvenOdd, fill = SolidColor(Color.Black)).build()

fun lineIcon(name: String, lines: String, solid: String? = null, width: Float = 1.6f) = ImageVector.Builder(name, 24.dp, 24.dp, 24f, 24f)
    .addPath(addPathNodes(lines), stroke = SolidColor(Color.Black), strokeLineWidth = width, strokeLineCap = StrokeCap.Round, strokeLineJoin = StrokeJoin.Round)
    .apply { solid?.let { addPath(addPathNodes(it), fill = SolidColor(Color.Black)) } }.build()

/** A player with the edge of a second one behind it. */
val SubscriptionsIcon: ImageVector by lazy {
    lineIcon("Subscriptions", "M5 3.8h14M4.5 7h15a1.5 1.5 0 0 1 1.5 1.5v10a1.5 1.5 0 0 1-1.5 1.5h-15a1.5 1.5 0 0 1-1.5-1.5v-10a1.5 1.5 0 0 1 1.5-1.5z", "M10 10.6v5.8l5-2.9z")
}

/** Thinner than the one of Material. */
val SearchIcon: ImageVector by lazy { lineIcon("Search", "M11 4a7 7 0 1 0 0 14a7 7 0 1 0 0-14zM16.2 16.2L21 21") }

/** The sign for Shorts in the menu. */
val ShortsIcon: ImageVector by lazy { shortsIcon("Shorts", SHORTS_OUTSIDE + SHORTS_INSIDE + SHORTS_PLAY) }

/** The filled sign above a row of Shorts. */
val ShortsMark: ImageVector by lazy { shortsIcon("Shorts row", SHORTS_OUTSIDE + SHORTS_PLAY) }
