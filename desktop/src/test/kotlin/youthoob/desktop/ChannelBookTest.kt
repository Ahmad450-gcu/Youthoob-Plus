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
        val ask = { ids: List<String> ->
            asked += ids.sorted().joinToString("")
            if (refusing) throw RefusedException()
            (ids - "gone").associateWith { CardDetails("Real $it", "UC$it", "https://p/$it", verified = true) }
        }
        val book = ChannelBook(file, scope, ask, { false }, pause = 2, rest = Rest { time })
        try { withTimeout(10_000) { block(book) } } finally { scope.cancel() }
    }

    private suspend fun until(what: () -> Boolean) { while (!what()) delay(5) }

    @Test
    fun `asks once for all videos and gives them their real channels`() {
        test { book ->
            for (id in listOf("a", "b", "gone")) book.want(video(id, "Artist"))
            until { book.about(video("a", "Artist")) != null && file.exists() }
            assertEquals(listOf("abgone"), asked)
            val shown = book.complete(video("b", "Artist"))
            assertEquals(listOf("Real b", "UCb", "https://p/b"), listOf(shown.channel, shown.channelId, shown.channelAvatarUrl))
            assertFalse(book.isWaiting(video("gone", "Artist")))
            assertEquals("Artist", book.complete(video("gone", "Artist")).channel)
            for (id in listOf("a", "b", "gone")) book.want(video(id, "Artist"))
            delay(50)
            assertEquals(1, asked.size)
        }
        // The channels are still known after a restart.
        test { book -> assertTrue(book["Real a"]!!.verified) }
    }

    @Test
    fun `what a list says itself is left alone`() = test { book ->
        val full = video("a", "Right").copy(channelAvatarUrl = "https://p/own")
        book.find(listOf(video("a", "Right")))
        assertEquals(full, book.complete(full))
    }

    @Test
    fun `stops asking when refused, and goes on after the rest`() = test { book ->
        refusing = true
        book.want(video("a", "A"))
        until { asked.isNotEmpty() && !book.isWaiting(video("a", "A")) }
        book.want(video("b", "B"))
        delay(300)
        assertEquals(1, asked.size)
        refusing = false
        time = 6 * 60_000_000_000L
        until { book.about(video("a", "A")) != null && book.about(video("b", "B")) != null }
    }

    @Test
    fun `uses pictures from other pages until the answer is there`() = test { book ->
        book.learn("A", "UCa", "https://p/a")
        assertEquals("https://p/a", book.complete(video("a", "A")).channelAvatarUrl)
        assertFalse(book.isWaiting(video("a", "A")))
        assertNull(book.about(video("b", "B")))
        until { file.exists() }
        assertTrue(asked.isEmpty())
    }
}
