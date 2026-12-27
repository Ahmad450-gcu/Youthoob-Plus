package youthoob.desktop

import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.VerticalScrollbar
import androidx.compose.foundation.interaction.DragInteraction
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.PressInteraction
import androidx.compose.foundation.rememberScrollbarAdapter
import androidx.compose.foundation.v2.ScrollbarAdapter
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import kotlinx.coroutines.CancellationException

/**
 * The scrollbar of the page with the video. Dragging it moves the page in many separate jumps, during which the page does
 * not count as scrolling. So it says itself when it is [held], and lets the page take over the video before it moves.
 */
@Composable
fun CarriedScrollbar(scroll: ScrollState, player: PlayerController, modifier: Modifier) {
    val touches = remember { MutableInteractionSource() }
    LaunchedEffect(touches) {
        touches.interactions.collect {
            when (it) {
                is DragInteraction.Start, is PressInteraction.Press -> player.scrollbarHeld = true
                is DragInteraction.Stop, is DragInteraction.Cancel, is PressInteraction.Release, is PressInteraction.Cancel -> player.scrollbarHeld = false
            }
        }
    }
    DisposableEffect(Unit) { onDispose { player.scrollbarHeld = false } }
    // Already when the button goes down, so that the page follows the first movement at once.
    LaunchedEffect(player.scrollbarHeld) { if (player.scrollbarHeld) player.lift(whole = true) }
    val plain = rememberScrollbarAdapter(scroll)
    val adapter = remember(plain) { PreparingAdapter(plain) { up -> player.lift(whole = up) } }
    VerticalScrollbar(adapter, modifier, style = scrollbarStyle(), interactionSource = touches)
}

/**
 * Calls [beforeMoving] before the page moves. The scrollbar adds each movement of the mouse to the position it reads, so it
 * must read the place it is going to, or everything that happens while the page gets ready would be lost.
 */
internal class PreparingAdapter(private val page: ScrollbarAdapter, private val beforeMoving: suspend (up: Boolean) -> Unit) : ScrollbarAdapter by page {
    private var target by mutableStateOf<Double?>(null)

    override val scrollOffset get() = target ?: page.scrollOffset

    override suspend fun scrollTo(scrollOffset: Double) {
        val to = scrollOffset.coerceIn(0.0, (contentSize - viewportSize).coerceAtLeast(0.0))
        target = to
        try {
            beforeMoving(to < page.scrollOffset)
        } catch (e: CancellationException) {
            target = null
            throw e
        }
        // Several movements may have waited together. The first one goes straight to the last place.
        val latest = target ?: return
        page.scrollTo(latest)
        target = null
    }
}
