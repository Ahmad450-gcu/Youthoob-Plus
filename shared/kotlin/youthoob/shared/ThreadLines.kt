package youthoob.shared

import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

// The lines that lead from a comment to its replies. Every reply draws its own piece, so they fit however long the texts are.

private val WIDTH = 2.dp
private val TURN = 12.dp

private fun DrawScope.turn(color: Color, x: Float, from: Float, to: Offset) {
    val turn = TURN.toPx()
    drawPath(Path().apply {
        moveTo(x, from)
        lineTo(x, to.y - turn)
        quadraticTo(x, to.y, x + turn, to.y)
        lineTo(to.x, to.y)
    }, color, style = Stroke(WIDTH.toPx()))
}

/**
 * For the whole comment: a line from its [picture] down to where its replies begin, at [repliesAt] pixels.
 * Before those are open, that is null, and the line leads into the button at the bottom, which is [button] high.
 */
fun Modifier.threadStart(color: Color, picture: Dp, button: Dp, repliesAt: () -> Float?) = drawBehind {
    val x = picture.toPx() / 2
    val top = picture.toPx() + 8.dp.toPx()
    val end = repliesAt()
    val middle = size.height - button.toPx() / 2
    if (end != null) {
        if (end > top) drawLine(color, Offset(x, top), Offset(x, end), WIDTH.toPx())
    } else if (middle - TURN.toPx() > top) turn(color, x, top, Offset(picture.toPx() + 10.dp.toPx(), middle))
}

/** For one reply: a branch to the middle of its picture, from a line that is [back] to the left. That goes on down unless this is the [last] one. */
fun Modifier.threadBranch(color: Color, back: Dp, middle: Dp, last: Boolean) = drawBehind {
    val x = -back.toPx()
    // Where both are drawn they must not overlap, because the color lets the page through.
    turn(color, x, if (last) 0f else middle.toPx() - TURN.toPx(), Offset(-6.dp.toPx(), middle.toPx()))
    if (!last) drawLine(color, Offset(x, 0f), Offset(x, size.height), WIDTH.toPx())
}
