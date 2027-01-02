package youthoob.core.web

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue
import youthoob.core.ChannelNeededException
import youthoob.core.Feed
import youthoob.core.FeedSource
import youthoob.core.SearchPage
import youthoob.core.SignInException
import youthoob.core.VideoSummary

class WebsiteAccountTest {
    private class Fake(private val answers: Map<String, String>) : WebsiteSession {
        override var signedIn = true
        val asked = mutableListOf<Pair<String, String>>()
        override fun ask(what: String, body: String): WebsiteSession.Reply {
            asked += what to body
            val text = answers.entries.firstOrNull { (key, _) -> key.substringBefore(' ') == what && key.substringAfter(' ', "") in body }?.value
            return WebsiteSession.Reply(if (text == null) 404 else 200, text ?: "{}")
        }
        override fun ended() { signedIn = false }
    }

    private fun card(id: String) = """{"richItemRenderer":{"content":{"lockupViewModel":{"contentId":"$id","contentType":"LOCKUP_CONTENT_TYPE_VIDEO",
        "contentImage":{"x":{"thumbnailOverlayProgressBarViewModel":{"startPercent":40}}},
        "metadata":{"lockupMetadataViewModel":{"title":{"content":"Title $id"},"menuButton":{"items":[
          {"listItemViewModel":{"title":{"content":"Save to playlist"}}},
          {"listItemViewModel":{"title":{"content":"Not interested"},"c":{"feedbackToken":"less-$id"}}},
          {"listItemViewModel":{"title":{"content":"Don’t recommend channel"},"c":{"feedbackToken":"never-$id"}}}]}}}}}}}"""
    private fun next(key: String) = """{"continuationItemRenderer":{"continuationEndpoint":{"continuationCommand":{"token":"$key"}}}}"""
    private val home = """{"header":{"chips":[{"chipCloudChipRenderer":{"text":{"simpleText":"All"},"isSelected":true}},
        {"chipCloudChipRenderer":{"text":{"simpleText":"Cricket"},"navigationEndpoint":{"continuationCommand":{"token":"cricket"}}}}]},
        "contents":{"richGridRenderer":{"contents":[${card("aaa")},${next("more")}]}}}"""

    @Test
    fun `home has the keys of the website and goes on`() {
        val fake = Fake(mapOf("browse FEwhat_to_watch" to home, "browse \"more\"" to """{"a":[${card("bbb")}]}""", "browse cricket" to """{"a":[${card("ccc")}]}"""))
        val account = WebsiteAccount(fake)
        val page = account.load(Feed.HOME)
        val video = page.videos.single()
        assertEquals(listOf("aaa", "website:less-aaa", "website:never-aaa", "40"), listOf(video.id, video.dismissKey, video.hideChannelKey, "${video.watchedPercent}"))
        assertEquals("bbb", page.next!!().videos.single().id)
        val topic = account.topics().single()
        assertEquals("Cricket", topic.title)
        assertEquals("ccc", topic.load().videos.single().id)
        assertEquals(1, fake.asked.count { "FEwhat_to_watch" in it.second })
    }

    private val tv = object : FeedSource {
        override fun load(feed: Feed) = SearchPage(listOf(VideoSummary("tv", "", "", 0, isLive = false, isShort = false)), null)
    }

    @Test
    fun `the tv answers when the website does not`() {
        assertEquals("aaa", AccountFeeds(tv, WebsiteAccount(Fake(mapOf("browse" to home)))).load(Feed.HOME).videos.single().id)
        assertEquals("tv", AccountFeeds(tv, WebsiteAccount(Fake(emptyMap()))).load(Feed.HOME).videos.single().id)
        assertEquals("tv", AccountFeeds(tv, WebsiteAccount(Fake(mapOf("browse" to home)))).load(Feed.HISTORY).videos.single().id)
    }

    @Test
    fun `an ended session is noticed`() {
        val fake = Fake(mapOf("browse" to """{"params":[{"key":"logged_in","value":"0"}]}"""))
        assertFailsWith<SignInException> { WebsiteAccount(fake).load(Feed.HOME) }
        assertFalse(fake.signedIn)
    }

    private val section = """{"itemSectionRenderer":{"sectionIdentifier":"comment-item-section","contents":[${next("comments")}]}}"""

    @Test
    fun `comments and replies use the keys that youtube gives out`() {
        val fake = Fake(mapOf(
            "next comments" to """{"box":{"commentSimpleboxRenderer":{"submitButton":{"createCommentEndpoint":{"createCommentParams":"new"}}}},
                "a":[{"commentViewModel":{"commentId":"other","toolbarSurfaceKey":"k0"}},{"commentViewModel":{"commentId":"them","toolbarSurfaceKey":"k1"}}],
                "b":[{"engagementToolbarSurfaceEntityPayload":{"key":"k0","createReplyParams":"wrong"}},{"engagementToolbarSurfaceEntityPayload":{"key":"k1","createReplyParams":"right"}}]}""",
            "next" to section, "navigation/resolve_url" to """{"endpoint":{"watchEndpoint":{"videoId":"vid","params":"place"}}}""",
            "comment/create_comment" to """{"actionResult":{"status":"STATUS_SUCCEEDED"},"commentId":"mine"}""",
            "comment/create_comment_reply" to """{"actionResult":{"status":"STATUS_FAILED"}}""",
        ))
        val account = WebsiteAccount(fake)
        assertEquals("mine", account.post("vid", "Hi \"you\"", null))
        assertTrue("\"new\"" in fake.asked.last().second)
        assertFails { account.post("vid", "Hi", "them") }
        assertTrue("\"right\"" in fake.asked.last().second)
        assertTrue(fake.asked.any { it.first == "next" && "\"place\"" in it.second })
    }

    private fun assertFails(action: () -> Unit) { assertTrue(runCatching(action).isFailure) }

    @Test
    fun `an account without a channel is told so`() {
        val fake = Fake(mapOf("next comments" to """{"commentSimpleboxRenderer":{"channelCreationToken":"t","createCommentParams":"no"}}""", "next" to section))
        assertFailsWith<ChannelNeededException> { WebsiteAccount(fake).post("vid", "Hi", null) }
        assertNull(fake.asked.firstOrNull { it.first.startsWith("comment/") })
    }

    @Test
    fun `text cannot break out of the script`() {
        val script = WebsiteScript.ask(3, "next", """{"a":"</script>'\" + alert(1) + \" ${'\u2028'} "}""", "1 channel", "reply")
        assertTrue("\\\\\\\" + alert(1)" in script && '\u2028' !in script)
        assertTrue("'X-Goog-AuthUser':\"1\"" in script && "channel=\"channel\"" in script)
        assertTrue("'X-Goog-AuthUser':\"0\"" in WebsiteScript.ask(3, "next", "{}", "", "reply"))
    }
}
