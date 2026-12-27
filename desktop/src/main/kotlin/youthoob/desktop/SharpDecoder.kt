package youthoob.desktop

import coil3.ImageLoader
import coil3.asImage
import coil3.decode.DecodeResult
import coil3.decode.DecodeUtils
import coil3.decode.Decoder
import coil3.decode.ImageSource
import coil3.fetch.SourceFetchResult
import coil3.request.Options
import coil3.request.maxBitmapSize
import coil3.size.Precision
import kotlin.math.roundToInt
import okio.use
import org.jetbrains.skia.Bitmap
import org.jetbrains.skia.Canvas
import org.jetbrains.skia.FilterMipmap
import org.jetbrains.skia.FilterMode
import org.jetbrains.skia.Image
import org.jetbrains.skia.MipmapMode
import org.jetbrains.skia.Paint
import org.jetbrains.skia.BlendMode
import org.jetbrains.skia.Rect
import org.jetbrains.skia.SamplingMode

/**
 * Makes pictures the size they are shown in without losing detail. Coil's own decoder leaves out pixels, which turns
 * small letters and fine patterns into speckles. This halves the picture as often as it can, then does the rest smoothly.
 */
class SharpDecoder(private val source: ImageSource, private val options: Options) : Decoder {
    override suspend fun decode(): DecodeResult {
        val bytes = source.source().use { it.readByteArray() }
        Image.makeFromEncoded(bytes).use { image ->
            val wanted = DecodeUtils.computeDstSize(image.width, image.height, options.size, options.scale, options.maxBitmapSize)
            var factor = DecodeUtils.computeSizeMultiplier(image.width, image.height, wanted.first, wanted.second, options.scale)
            if (options.precision == Precision.INEXACT) factor = factor.coerceAtMost(1.0)
            val bitmap = scaled(image, (image.width * factor).roundToInt().coerceAtLeast(1), (image.height * factor).roundToInt().coerceAtLeast(1))
            return DecodeResult(bitmap.asImage(), isSampled = factor < 1.0)
        }
    }

    class Factory : Decoder.Factory {
        override fun create(result: SourceFetchResult, options: Options, imageLoader: ImageLoader) = SharpDecoder(result.source, options)
    }
}

internal fun scaled(image: Image, width: Int, height: Int): Bitmap {
    val smooth = FilterMipmap(FilterMode.LINEAR, MipmapMode.NONE)
    var current = image
    while (current.width >= width * 2 && current.height >= height * 2) {
        val half = draw(current, (current.width + 1) / 2, (current.height + 1) / 2, smooth)
        if (current !== image) current.close()
        current = Image.makeFromBitmap(half.setImmutable())
    }
    val result = draw(current, width, height, if (current.width == width) SamplingMode.DEFAULT else SamplingMode.CATMULL_ROM)
    if (current !== image) current.close()
    return result.setImmutable()
}

private fun draw(image: Image, width: Int, height: Int, sampling: SamplingMode): Bitmap {
    val bitmap = Bitmap()
    bitmap.allocN32Pixels(width, height)
    bitmap.erase(0)
    Canvas(bitmap).use { canvas ->
        Paint().use { paint ->
            paint.blendMode = BlendMode.SRC
            canvas.drawImageRect(image, Rect.makeWH(image.width.toFloat(), image.height.toFloat()), Rect.makeWH(width.toFloat(), height.toFloat()), sampling, paint, true)
        }
    }
    return bitmap
}
