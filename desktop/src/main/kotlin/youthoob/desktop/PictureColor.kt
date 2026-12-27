package youthoob.desktop

import androidx.compose.ui.graphics.Color
import coil3.BitmapImage
import coil3.Image

/** The color that a picture has most of. YouTube lights up a video in it under the mouse. */
class PictureColor {
    var picture: Image? = null
        set(value) {
            field = value
            found = null
        }
    private var found: Color? = null

    /** Looked up only when it is needed, because most videos are never pointed at. */
    fun get(): Color = found ?: run {
        val bitmap = (picture as? BitmapImage)?.bitmap ?: return Plain
        val pixels = (0 until ROWS).flatMap { y ->
            (0 until COLUMNS).map { x -> bitmap.getColor((x * 2 + 1) * bitmap.width / (COLUMNS * 2), (y * 2 + 1) * bitmap.height / (ROWS * 2)) }
        }
        highlightOf(pixels).also { found = it }
    }

    companion object {
        /** For pictures without a color, and those that are still loading. */
        val Plain = Color.White.copy(alpha = 0.1f)
        private const val COLUMNS = 32
        private const val ROWS = 18
        private const val HUES = 24

        internal fun highlightOf(pixels: List<Int>): Color {
            val weights = FloatArray(HUES)
            val sums = FloatArray(HUES)
            val hsb = FloatArray(3)
            for (pixel in pixels) {
                java.awt.Color.RGBtoHSB(pixel shr 16 and 255, pixel shr 8 and 255, pixel and 255, hsb)
                val weight = hsb[1] * hsb[2]
                if (weight < 0.12f) continue
                val slot = (hsb[0] * HUES).toInt().coerceIn(0, HUES - 1)
                weights[slot] += weight
                sums[slot] += hsb[0] * weight
            }
            if (weights.sum() < pixels.size * 0.02f) return Plain
            val best = weights.indices.maxBy { weights[it] }
            // The strength and brightness that youtube.com uses for every picture.
            return Color.hsl(sums[best] / weights[best] * 360 % 360, 0.55f, 0.53f, alpha = 0.17f)
        }
    }
}
