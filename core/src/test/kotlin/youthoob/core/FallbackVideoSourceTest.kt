package youthoob.core

import java.io.IOException
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class FallbackVideoSourceTest {
    @Test
    fun `a brief connection problem is retried without the backup`() {
        val source = source(IOException("reset"), null)
        assertFalse(source.load("id").usedBackup)
    }

    @Test
    fun `an unavailable video goes straight to the backup`() {
        assertTrue(source(IllegalStateException("unavailable")).load("id").usedBackup)
    }

    @Test
    fun `a deleted video is not looked for elsewhere`() {
        val source = source(VideoGoneException(IllegalStateException("gone")), backup = { error("must not be asked") })
        assertEquals("gone", assertFailsWith<VideoGoneException> { source.load("id") }.message)
    }

    @Test
    fun `the main error is reported when the backup fails too`() {
        val source = source(IllegalStateException("main"), backup = { error("backup") })
        assertEquals("main", assertFailsWith<IllegalStateException> { source.load("id") }.message)
    }

    @Test
    fun `after a refusal the main source is left alone for a while`() {
        var now = 0L
        var asked = 0
        val source = FallbackVideoSource(primary { asked++; throw RefusedException() }, listOf(VideoLoader { details(it) }), Rest { now })
        assertTrue(source.load("a").usedBackup)
        assertTrue(source.isRefused)
        assertTrue(source.load("b").usedBackup)
        assertEquals(1, asked)
        now += 6 * 60_000_000_000L
        assertFalse(source.isRefused)
        source.load("c")
        assertEquals(2, asked)
        now += 6 * 60_000_000_000L
        assertTrue(source.isRefused, "a second refusal in a row lasts longer")
        source.askAgain()
        assertFalse(source.isRefused)
    }

    @Test
    fun `gets the original sound from the backup when there is only a dubbed one`() {
        fun track(language: String, original: Boolean) = AudioTrack("http://a/$language", 128, "opus", language, original)
        val backup = VideoLoader { details(it).copy(audio = listOf(track("hi", true))) }
        val dubbed = FallbackVideoSource(primary { details(it).copy(audio = listOf(track("ta", false))) }, listOf(backup)).load("id")
        assertEquals("http://a/hi", dubbed.sound()?.url)
        assertEquals(listOf("Hindi", "Tamil"), dubbed.languages.map { it.title })
        val whole = FallbackVideoSource(primary { details(it).copy(audio = listOf(track("ta", false), track("hi", true))) }, listOf(VideoLoader { error("must not be asked") })).load("id")
        assertEquals("http://a/hi", whole.sound()?.url)
    }

    @Test
    fun `when all refuse, nothing is asked until the rest is over`() {
        var asked = 0
        val source = FallbackVideoSource(primary { asked++; throw RefusedException() }, listOf(VideoLoader { asked++; throw RefusedException() }))
        repeat(3) { assertFailsWith<RefusedException> { source.load("id") } }
        assertEquals(2, asked)
    }

    @Test
    fun `one video that cannot be opened does not count as a refusal`() {
        val source = source(IllegalStateException("age"), backup = { error("age") })
        assertFailsWith<IllegalStateException> { source.load("id") }
        assertFalse(source.isRefused)
    }

    @Test
    fun `recognizes refusals by YouTube's words`() {
        assertTrue(isRefusal("LOGIN_REQUIRED: \"Sign in to confirm you're not a bot\""))
        assertFalse(isRefusal("Sign in to confirm your age"))
        assertFalse(isRefusal(null))
    }

    /** The main source gives each outcome in turn: an error, or null for success. */
    private fun source(vararg outcomes: Exception?, backup: VideoLoader = VideoLoader { details(it) }): VideoSource {
        val remaining = outcomes.toMutableList()
        val primary = primary { id -> remaining.removeFirst()?.let { throw it } ?: details(id) }
        return FallbackVideoSource(primary, listOf(VideoLoader { error("the first backup never works") }, backup))
    }

    private fun primary(answer: (String) -> VideoDetails) = object : VideoSource {
        override fun load(videoId: String) = answer(videoId)
        override fun search(query: String, kind: SearchKind) = SearchPage(emptyList(), null)
        override fun channel(channelId: String) = error("not used")
        override fun playlist(playlistId: String) = error("not used")
        override fun comments(videoId: String, newestFirst: Boolean) = error("not used")
        override fun subtitleText(subtitles: Subtitles) = error("not used")
        override fun suggestions(query: String) = emptyList<String>()
        override fun videoIdFromLink(text: String): String? = null
    }

    private fun details(id: String) = VideoDetails(id, "", "", 0, false, emptyList(), emptyList(), null)
}
