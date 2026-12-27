package youthoob.desktop

import androidx.compose.foundation.v2.ScrollbarAdapter
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.joinAll
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking

class CarriedScrollbarTest {
    private class Page : ScrollbarAdapter {
        val moves = mutableListOf<Double>()
        override var scrollOffset = 100.0
        override val contentSize = 3000.0
        override val viewportSize = 1000.0
        override suspend fun scrollTo(scrollOffset: Double) {
            moves += scrollOffset
            this.scrollOffset = scrollOffset
        }
    }

    @Test
    fun `movements while the page gets ready are kept`() = runBlocking {
        val page = Page()
        val ready = CompletableDeferred<Unit>()
        val adapter = PreparingAdapter(page) { ready.await() }
        // As the scrollbar does it: each time on top of the position it reads.
        val drags = List(3) { launch(start = CoroutineStart.UNDISPATCHED) { adapter.scrollTo(adapter.scrollOffset + 50) } }
        assertEquals(250.0, adapter.scrollOffset)
        assertEquals(emptyList(), page.moves)
        ready.complete(Unit)
        drags.joinAll()
        assertEquals(listOf(250.0), page.moves)
        assertEquals(250.0, adapter.scrollOffset)
    }

    @Test
    fun `says which way the page goes, and stays on it`() = runBlocking {
        val page = Page()
        val ways = mutableListOf<Boolean>()
        val adapter = PreparingAdapter(page) { ways += it }
        adapter.scrollTo(-40.0)
        adapter.scrollTo(9000.0)
        assertEquals(listOf(true, false), ways)
        assertEquals(listOf(0.0, 2000.0), page.moves)
    }
}
