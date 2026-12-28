package youthoob.shared

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.DrawScope

/** Draws how often viewers replayed each moment, as hills that stand on [bottom]. */
fun DrawScope.drawReplayed(replayed: List<Float>, bottom: Float, height: Float, color: Color = Color.White.copy(alpha = 0.35f)) {
    if (replayed.size < 2) return
    val step = size.width / (replayed.size - 1)
    fun y(place: Int) = bottom - replayed[place].coerceIn(0f, 1f) * height
    drawPath(Path().apply {
        moveTo(0f, bottom)
        lineTo(0f, y(0))
        for (place in 1 until replayed.size) {
            val middle = (place - 0.5f) * step
            cubicTo(middle, y(place - 1), middle, y(place), place * step, y(place))
        }
        lineTo(size.width, bottom)
        close()
    }, color)
}
