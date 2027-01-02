package youthoob.core

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertSame

class SearchPageTest {
    private fun videos(range: IntRange) = range.map { VideoSummary(id = "$it", title = "", channel = "", durationSeconds = 1, viewCount = null, published = null, isLive = false, isShort = false, thumbnailUrl = null) }

    @Test
    fun `suggestions that are loaded again begin with new ones`() {
        val third = SearchPage(videos(21..40), null)
        val page = SearchPage(videos(1..10), { SearchPage(videos(8..20), { third }) })
        val again = page.newFirst((1..10).mapTo(HashSet()) { "$it" })
        assertEquals((11..40).map { "$it" } + (1..10).map { "$it" }, again.videos.map { it.id })
    }

    @Test
    fun `it asks no further when enough is new, and keeps what it has when YouTube fails`() {
        val new = SearchPage(videos(1..20), { error("must not be asked") })
        assertEquals(20, new.newFirst(setOf("1")).videos.size)
        assertEquals("1", new.newFirst(setOf("1")).videos.last().id)
        val failing = SearchPage(videos(1..3), { error("offline") })
        assertEquals(listOf("3", "1", "2"), failing.newFirst(setOf("1", "2")).videos.map { it.id })
        assertSame(new, new.newFirst(emptySet()))
    }
}
