package youthoob.desktop

import org.jetbrains.skia.IRect
import org.jetbrains.skia.Bitmap
import androidx.compose.ui.graphics.asComposeImageBitmap
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.animation.core.Animatable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import coil3.BitmapImage
import coil3.Image
import kotlin.math.abs
import kotlin.math.exp

/**
 * The color that lights up a video under the mouse, and the lines below its title.
 *
 * YouTube's servers choose it from the picture, but the feeds of the app do not contain it, so it is worked out here.
 * The way of choosing, and the strengths below, are fitted to the colors that YouTube sends for 181 videos.
 */
class PictureColor {
    private var shown by mutableStateOf<Image?>(null)
    var picture: Image?
        get() = shown
        set(value) {
            shown = value
            found = null
            light = null
        }

    /** The picture in a few pixels, which shines through the glass of its card. */
    var light by mutableStateOf<ImageBitmap?>(null)
        private set

    fun findLight() {
        val bitmap = (picture as? BitmapImage)?.bitmap ?: return
        val small = Bitmap().apply { allocN32Pixels(WIDE, HIGH) }
        for (y in 0 until HIGH) for (x in 0 until WIDE) {
            // The average of some places in this part, because a single one could be an odd color.
            var (r, g, b) = Triple(0, 0, 0)
            for (j in 0 until 3) for (i in 0 until 3) {
                val color = bitmap.getColor(((x * 3 + i) * 2 + 1) * bitmap.width / (WIDE * 6), ((y * 3 + j) * 2 + 1) * bitmap.height / (HIGH * 6))
                r += color shr 16 and 255; g += color shr 8 and 255; b += color and 255
            }
            small.erase(0xFF shl 24 or (r / 9 shl 16) or (g / 9 shl 8) or (b / 9), IRect.makeXYWH(x, y, 1, 1))
        }
        light = small.asComposeImageBitmap()
    }
    private var found: Tint? = null

    /** From 0 to 1 while the video lights up. */
    val strength = Animatable(0f)
    var tint by mutableStateOf(Tint(null))

    /** Looked up only when it is needed, because most videos are never pointed at. */
    fun find(): Tint = found ?: run {
        val bitmap = (picture as? BitmapImage)?.bitmap ?: return Tint(null)
        val pixels = (0 until ROWS).flatMap { y ->
            (0 until COLUMNS).map { x -> bitmap.getColor((x * 2 + 1) * bitmap.width / (COLUMNS * 2), (y * 2 + 1) * bitmap.height / (ROWS * 2)) }
        }
        Tint(hueOf(pixels)).also { found = it }
    }

    /** The color of a line below the title, which is [usual] while the mouse is elsewhere. */
    fun text(usual: Color, onLight: Boolean): Color =
        if (strength.value == 0f) usual else lerp(usual, tint.text(onLight), strength.value)

    /** A [hue] from 0 to 360 in the strengths that YouTube uses, or grey without one. */
    data class Tint(val hue: Float?) {
        fun card(onLight: Boolean): Color = shade(0.55f, 0.53f, if (onLight) 0.13f else 0.17f)
        fun text(onLight: Boolean): Color = shade(0.52f, if (onLight) 0.33f else 0.77f, 1f)
        private fun shade(saturation: Float, lightness: Float, alpha: Float) =
            Color.hsl(hue ?: 0f, if (hue == null) 0f else saturation, lightness, alpha)
    }

    companion object {
        private const val WIDE = 8
        private const val HIGH = 5
        private const val COLUMNS = 48
        private const val ROWS = 27

        /** Colors this close to each other count as one, in degrees. */
        private const val SPREAD = 22f
        private val Nearness = FloatArray(181) { exp(-0.5f * it * it / (SPREAD * SPREAD)) }

        /** The hue around which the picture has most color. Null for pictures without color. */
        internal fun hueOf(pixels: List<Int>): Float? {
            val amounts = FloatArray(360)
            for (pixel in pixels) {
                val red = pixel shr 16 and 255
                val green = pixel shr 8 and 255
                val blue = pixel and 255
                val color = (maxOf(red, green, blue) - minOf(red, green, blue)) / 255f
                if (color < 0.03f) continue
                val hue = java.awt.Color.RGBtoHSB(red, green, blue, null)[0] * 360
                amounts[hue.toInt() % 360] += color
            }
            if (amounts.sum() < pixels.size * 0.02f) return null
            val present = amounts.indices.filter { amounts[it] > 0 }
            return (0 until 360).maxBy { hue ->
                present.sumOf { other -> (amounts[other] * Nearness[abs(hue - other).let { minOf(it, 360 - it) }]).toDouble() }
            }.toFloat()
        }
    }
}
