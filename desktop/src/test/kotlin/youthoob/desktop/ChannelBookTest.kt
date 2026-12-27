package youthoob.desktop

import java.io.File
import java.util.Collections
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import youthoob.core.CardDetails
import youthoob.core.RefusedException
import youthoob.core.Rest
import youthoob.shared.ChannelBook

class ChannelBookTest {
    private val file = File(tempDir(), "channels.json")
    private val asked = Collections.synchronizedList(mutableListOf<String>())
    private var refusing = false
    private var time = 0L

    private fun video(id: String, channel: String) = summary(id).copy(channel = channel)

    private fun test(block: suspend (ChannelBook) -> Unit) = runBlocking {
        val scope = CoroutineScope(coroutineContext + kotlinx.coroutines.Job())
        val book = ChannelBook(file, scope, { asked += it; if (refusing) throw RefusedException() else CardDetails("UC$it", "https://p/$it", verified = true) }, { false }, pause = 2, rest = Rest { time })
        try { withTimeout(10_000) { block(book) } } finally { scope.cancel() }
    }

    private suspend fun until(what: () -> Boolean) { while (!what()) delay(5) }

    @Test
    fun `asks once for each channel and remembers it after a restart`() {
        test { book ->
            for (i in 1..5) book.want(video("a$i", "A"))
            book.want(video("b", "B"))
            until { book["A"] != null && book["B"] != null && file.exists() }
            assertEquals(2, asked.size)
        }
        asked.clear()
        test { book ->
            assertTrue(book["A"]!!.verified)
            book.want(video("a9", "A"))
            delay(50)
            assertTrue(asked.isEmpty())
        }
    }

    @Test
    fun `stops asking when refused, and goes on after the rest`() = test { book ->
        refusing = true
        book.want(video("a", "A"))
        book.want(video("b", "B"))
        until { asked.isNotEmpty() && !book.isWaiting("A") }
        delay(300)
        assertEquals(1, asked.size)
        assertNull(book["A"])
        refusing = false
        time = 6 * 60_000_000_000L
        until { book["A"] != null && book["B"] != null }
    }

    @Test
    fun `uses pictures from other pages without asking`() = test { book ->
        book.learn("A", "UCa", "https://p/a")
        book.want(video("a", "A"))
        assertEquals("https://p/a", book["A"]!!.avatarUrl)
        assertFalse(book.isWaiting("A"))
        until { file.exists() }
        assertTrue(asked.isEmpty())
    }
}
