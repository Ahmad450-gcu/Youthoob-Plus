package youthoob.shared

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.unit.Dp

/** How high the mark is for its width. The icon files have the same shape: make_icon.py and icon_front.xml. */
const val MARK_SHAPE = 0.7f

/** A wide play button with a small plus. */
fun DrawScope.drawAppMark(accent: Color, at: Offset = Offset.Zero, width: Float = size.width) {
    val front = if (accent.luminance() > 0.6f) Color.Black else Color.White
    drawRoundRect(accent, at, Size(width, width * MARK_SHAPE), CornerRadius(width * 0.17f))
    fun point(x: Float, y: Float) = Offset(at.x + width * x, at.y + width * y)
    drawPath(Path().apply {
        point(0.36f, 0.18f).let { moveTo(it.x, it.y) }
        point(0.66f, 0.35f).let { lineTo(it.x, it.y) }
        point(0.36f, 0.52f).let { lineTo(it.x, it.y) }
        close()
    }, front)
    drawRect(front, point(0.72f, 0.165f), Size(width * 0.17f, width * 0.05f))
    drawRect(front, point(0.78f, 0.105f), Size(width * 0.05f, width * 0.17f))
}

/** The mark beside the name of the app. */
@Composable
fun AppMark(width: Dp, accent: Color, modifier: Modifier = Modifier) = Canvas(modifier.size(width, width * MARK_SHAPE)) { drawAppMark(accent) }
