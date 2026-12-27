package youthoob.core.web

import youthoob.core.CardDetails
import com.sun.net.httpserver.HttpServer
import youthoob.core.ChatRole
import youthoob.core.Storyboard
import java.net.InetSocketAddress
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

class YouTubeWebTest {
    private val asked = mutableListOf<String>()
    private val replies = mutableMapOf<String, ArrayDeque<String>>()
    private val server = HttpServer.create(InetSocketAddress("127.0.0.1", 0), 0).apply {
        createContext("/") { exchange ->
            val body = exchange.requestBody.readBytes().decodeToString()
            val path = exchange.requestURI.path.removePrefix("/youtubei/v1/")
            val reply = synchronized(asked) { asked += "$path $body"; if (path == "/oembed") """{"title":"A short","author_name":"Someone"}""" else replies.getValue(path).removeFirst() }
            exchange.sendResponseHeaders(200, 0)
            exchange.responseBody.use { it.write(reply.toByteArray()) }
        }
        start()
    }
    private val web = YouTubeWeb("http://127.0.0.1:${server.address.port}")

    @AfterTest
    fun stop() = server.stop(0)

    private fun entry(id: String) = """{"command":{"reelWatchEndpoint":{"videoId":"$id"}}}"""

    @Test
    fun `Shorts go on without an end`() {
        replies["reel/reel_item_watch"] = ArrayDeque(listOf("""{"replacementEndpoint":{"reelWatchEndpoint":{"videoId":"one"}},"sequenceContinuation":"K1"}"""))
        replies["reel/reel_watch_sequence"] = ArrayDeque(listOf(
            """{"entries":[${entry("two")}],"continuationEndpoint":{"continuationCommand":{"token":"K2"}}}""", """{"entries":[${entry("three")}]}""",
        ))
        val page = web.shorts()
        assertEquals(listOf("one", "two"), page.videos.map { it.id })
        assertEquals("A short", page.videos.first().title)
        val more = page.next!!()
        assertEquals(listOf("three"), more.videos.map { it.id })
        assertTrue("\"continuation\":\"K2\"" in asked.last())
        assertNull(more.next)
    }

    @Test
    fun `finds the channel's picture, tick and views`() {
        replies["next"] = ArrayDeque(listOf("""{"c":[{"videoPrimaryInfoRenderer":{"viewCount":{"videoViewCountRenderer":{"viewCount":{"simpleText":"1,234 views"}}}}},
            {"videoOwnerRenderer":{"thumbnail":{"thumbnails":[{"url":"//p/48","width":48},{"url":"//p/88","width":88},{"url":"//p/176","width":176}]},
              "badges":[{"metadataBadgeRenderer":{"style":"BADGE_STYLE_TYPE_VERIFIED"}}],"navigationEndpoint":{"browseEndpoint":{"browseId":"UCx"}}}}]}""", "{}"))
        assertEquals(CardDetails("UCx", "https://p/88", verified = true, viewCount = 1234), web.cardDetails("v"))
        assertNull(web.cardDetails("v"))
    }

    @Test
    fun `reads the chat until it ends`() {
        replies["next"] = ArrayDeque(listOf("""{"x":{"liveChatRenderer":{"continuations":[{"reloadContinuationData":{"continuation":"C1"}}]}}}"""))
        replies["live_chat/get_live_chat"] = ArrayDeque(listOf(
            """{"continuationContents":{"liveChatContinuation":{"continuations":[{"invalidationContinuationData":{"timeoutMs":10000,"continuation":"C2"}}],"actions":[
              {"addChatItemAction":{"item":{"liveChatTextMessageRenderer":{"id":"m1","message":{"runs":[{"text":"Hi "},{"emoji":{"emojiId":"🎉"}},{"emoji":{"emojiId":"x/y","shortcuts":[":wave:"],"isCustomEmoji":true}}]},
                "authorName":{"simpleText":"@boss"},"authorBadges":[{"liveChatAuthorBadgeRenderer":{"icon":{"iconType":"OWNER"}}}]}}}}]}}}""",
            """{"continuationContents":{"liveChatContinuation":{}}}""",
        ))
        val chat = web.liveChat("v")!!
        val first = chat.next()!!
        assertEquals("Hi 🎉:wave:", first.messages.single().text)
        assertEquals(ChatRole.OWNER, first.messages.single().role)
        assertEquals(4_000, first.waitMillis)
        assertTrue(chat.next()!!.messages.isEmpty())
        assertNull(chat.next())
    }

    @Test
    fun `reads filtered results of both kinds and the key for new comments`() {
        replies["search"] = ArrayDeque(listOf("""{"a":[{"videoRenderer":{"videoId":"v1","title":{"runs":[{"text":"Match"}]},"viewCountText":{"runs":[{"text":"1,234"},{"text":" watching"}]},
            "ownerText":{"runs":[{"text":"Sports","navigationEndpoint":{"browseEndpoint":{"browseId":"UC1"}}}]}}},
            {"shortsLockupViewModel":{"onTap":{"reelWatchEndpoint":{"videoId":"s1"}},"overlayMetadata":{"primaryText":{"content":"Tiny"},"secondaryText":{"content":"1.5M views"}}}}]}"""))
        val found = web.search("x", "F").videos
        assertEquals(listOf(true, false), found.map { it.isLive })
        assertEquals(listOf(1_234L, 1_500_000L), found.map { it.viewCount })
        assertEquals("UC1", found.first().channelId)
        replies["next"] = ArrayDeque(listOf("""{"sortFilterSubMenuRenderer":{"subMenuItems":[{"c":{"token":"T"}},{"c":{"token":"N"}}]}}"""))
        assertEquals("N", web.newestComments("v"))
    }

    @Test
    fun `finds the picture for a moment`() {
        val board = Storyboard(listOf("p0", "p1"), columns = 2, rows = 2, width = 160, height = 90, total = 7, millisPerPicture = 5_000)
        assertEquals(Storyboard.Picture("p0", 0, 0), board.at(0.0))
        assertEquals(Storyboard.Picture("p0", 160, 90), board.at(16.0))
        assertEquals(Storyboard.Picture("p1", 0, 90), board.at(999.0))
    }
}
