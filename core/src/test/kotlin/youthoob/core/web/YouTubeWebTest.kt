package youthoob.core.web

import youthoob.core.VideoOrder
import youthoob.core.CardDetails
import youthoob.core.ChannelMark
import youthoob.core.ChannelSummary
import youthoob.core.ChannelTab
import youthoob.core.Filter
import youthoob.core.PlaylistSummary
import youthoob.core.Post
import youthoob.core.Shelf
import youthoob.core.VideoSummary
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
            if (path == "/watch_videos") {
                synchronized(asked) { asked += "$path ${exchange.requestURI.query}" }
                exchange.responseHeaders.add("Location", "https://www.youtube.com/watch?v=a&list=TLGGabc")
                exchange.sendResponseHeaders(303, -1)
                exchange.close()
                return@createContext
            }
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

    private fun row(id: String, owner: String, image: String) = """{"lockupViewModel":{"contentId":"$id","contentType":"LOCKUP_CONTENT_TYPE_VIDEO","metadata":{"lockupMetadataViewModel":{
        "title":{"content":"Title"},"image":$image,"metadata":{"contentMetadataViewModel":{"metadataRows":[{"metadataParts":[$owner]},{"metadataParts":[{"text":{"content":"1.5K views"}},{"text":{"content":"2 days ago"}}]}]}}}}}}"""

    @Test
    fun `asks about many videos at once and gets their real channels`() {
        val link = """{"text":{"content":"Real name","commandRuns":[{"browseEndpoint":{"browseId":"UCx"}}]}}"""
        val one = """{"decoratedAvatarViewModel":{"avatar":{"image":{"sources":[{"url":"https://p/x","width":68}]}}}}"""
        val two = """{"avatarStackViewModel":{"avatars":[{"image":{"sources":[{"url":"https://p/y","width":68}]},"browseEndpoint":{"browseId":"UCy"}}]}}"""
        replies["browse"] = ArrayDeque(listOf("""{"contents":[${row("a", link, one)},${row("b", """{"text":{"content":"One and Two"}}""", two)}]}"""))
        val found = web.cardDetails(listOf("a", "b", "gone"))
        assertEquals(CardDetails("Real name", "UCx", "https://p/x", viewCount = 1500), found["a"])
        assertEquals(CardDetails("One and Two", "UCy", "https://p/y", viewCount = 1500), found["b"])
        assertNull(found["gone"])
        assertTrue("video_ids=a,b,gone" in asked.first() && "VLTLGGabc" in asked.last())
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
        // When the choice comes later, with the comments themselves.
        replies["next"] = ArrayDeque(listOf(
            """{"itemSectionRenderer":{"sectionIdentifier":"comment-item-section","c":{"token":"SECTION"}}}""", """{"sortFilterSubMenuRenderer":{"subMenuItems":[{"c":{"token":"T"}},{"c":{"token":"LATER"}}]}}""",
        ))
        assertEquals("LATER", web.newestComments("v"))
        assertTrue("\"continuation\":\"SECTION\"" in asked.last())
        replies["next"] = ArrayDeque(listOf("{}"))
        assertNull(web.newestComments("v"))
    }

    @Test
    fun `sorts the videos of a channel, also where YouTube does not`() {
        fun ids(page: youthoob.core.SearchPage) = page.videos.map { it.id }
        fun chip(name: String) = """{"chipViewModel":{"text":"$name","tapCommand":{"token":"$name key"}}}"""
        replies["browse"] = ArrayDeque(listOf("""{"tabs":[${tab("Videos", true, """[${chip("Latest")},${chip("Popular")},${card("new")}]""")}]}""", """{"a":[${card("hit")}]}"""))
        assertEquals(listOf("hit"), ids(web.channelVideos("UCx", VideoOrder.POPULAR, ChannelTab.LIVE)))
        assertTrue("\"continuation\":\"Popular key\"" in asked.last())
        // A channel with few videos, on two pages.
        val small = listOf(
            """{"tabs":[${tab("Videos", true, """[${card("c")},${card("b").replace("892K", "2M")},{"continuationItemRenderer":{"token":"MORE"}}]""")}]}""", """{"a":[${card("a").replace("892K", "1M")}]}""",
        )
        replies["browse"] = ArrayDeque(small)
        assertEquals(listOf("b", "a", "c"), ids(web.channelVideos("UCx", VideoOrder.POPULAR, ChannelTab.VIDEOS)))
        replies["browse"] = ArrayDeque(small)
        val oldest = web.channelVideos("UCx", VideoOrder.OLDEST, ChannelTab.VIDEOS)
        assertEquals(listOf("a", "b", "c"), ids(oldest))
        assertNull(oldest.next)
    }

    @Test
    fun `finds the picture for a moment`() {
        val board = Storyboard(listOf("p0", "p1"), columns = 2, rows = 2, width = 160, height = 90, total = 7, millisPerPicture = 5_000)
        assertEquals(Storyboard.Picture("p0", 0, 0), board.at(0.0))
        assertEquals(Storyboard.Picture("p0", 160, 90), board.at(16.0))
        assertEquals(Storyboard.Picture("p1", 0, 90), board.at(999.0))
    }

    private fun tab(title: String, selected: Boolean = false, content: String = "null") =
        """{"tabRenderer":{"title":"$title","selected":$selected,"endpoint":{"browseEndpoint":{"browseId":"UCx","params":"P$title"}},"content":$content}}"""

    private fun card(id: String, type: String = "VIDEO", badge: String = "2:01") = """{"lockupViewModel":{"contentId":"$id","contentType":"LOCKUP_CONTENT_TYPE_$type",
        "contentImage":{"x":{"image":{"sources":[{"url":"//p/$id","width":320}]},"stackColor":{"darkTheme":9211020}},"b":[{"thumbnailBadgeViewModel":{"text":"$badge","icon":{"sources":[{"clientResource":{"imageName":"MUSIC"}}]}}}]},
        "metadata":{"lockupMetadataViewModel":{"title":{"content":"Title $id"},"metadata":{"contentMetadataViewModel":{"metadataRows":[
          {"metadataParts":[{"text":{"content":"Singer","attachmentRuns":[{"imageName":"AUDIO_BADGE"}],"commandRuns":[{"browseId":"UCsinger"}]}}]},
          {"metadataParts":[{"text":{"content":"892K views"}},{"text":{"content":"1 month ago"}}]}]}}}}}}"""

    private val channelPage = """{"header":{"pageHeaderRenderer":{"content":{"pageHeaderViewModel":{
        "title":{"dynamicTextViewModel":{"text":{"content":"Singer","attachmentRuns":[{"imageName":"AUDIO_BADGE"}]}}},
        "image":{"sources":[{"url":"https://p/small","width":72},{"url":"https://p/large","width":160}]},
        "banner":{"imageBannerViewModel":{"image":{"sources":[{"url":"https://p/banner","width":1060}]}}},
        "metadata":{"metadataRows":[{"metadataParts":[{"text":{"content":"@singer"}}]},{"metadataParts":[{"text":{"content":"34.2K subscribers"}},{"text":{"content":"331 videos"}}]}]},
        "description":{"descriptionPreviewViewModel":{"description":{"content":"Hello"}}},
        "attribution":{"attributionViewModel":{"text":{"content":" ffm.bio/x","commandRuns":[{"urlEndpoint":{"url":"https://www.youtube.com/redirect?event=a&q=https%3A%2F%2Fffm.bio%2Fx%3Fa%3D1&v=2"}}]},
          "suffix":{"content":"and 6 more links","command":{"continuationCommand":{"token":"ABOUT"}}}}}}}}},
        "contents":{"tabs":[${tab("Home", selected = true, content = """{"sectionListRenderer":{"contents":[{"itemSectionRenderer":{"contents":[
          {"shelfRenderer":{"title":{"runs":[{"text":"Releases"}]},"endpoint":{"commandMetadata":{"webCommandMetadata":{"url":"/@singer/releases"}},"browseEndpoint":{"browseId":"UCx"},"panel":{"continuationItemRenderer":{"token":"ALL"}}},"content":{"items":[${card("L1", "ALBUM", "9 songs")}]}}},
          {"adSlotRenderer":{"x":${card("advert")}}},
          {"shelfRenderer":{"title":{"simpleText":"Together"},"playAllButton":{},"content":{"items":[${card("v1")}]}}}]}}]}}""")},${tab("Videos")},${tab("Store")},
          {"expandableTabRenderer":{"title":"Search","endpoint":{"browseEndpoint":{"params":"PSearch"}}}}]}}"""

    @Test
    fun `reads a channel's page`() {
        replies["browse"] = ArrayDeque(listOf(
            channelPage, """{"contents":{"tabs":[${tab("Videos", selected = true, content = "[${card("v2")}]")}]}}""",
            """{"contents":[{"expandableTabRenderer":{"content":{"videoRenderer":{"videoId":"v3","title":{"simpleText":"Found"},"descriptionSnippet":{"simpleText":"About it"}}}}}]}""",
            """{"x":{"aboutChannelViewModel":{"description":"Hello","joinedDateText":{"content":"Joined May 14, 2024"},"links":[{"channelExternalLinkViewModel":{"title":{"content":"Mine"},"link":{"content":"x.com/me"}}}]}}}""",
        ))
        val channel = web.channel("UCx")
        assertEquals(ChannelSummary("UCx", "Singer", "https://p/large", 34_200, "Hello", "@singer", ChannelMark.ARTIST), channel.summary)
        assertEquals("https://p/banner", channel.bannerUrl)
        assertEquals(331, channel.videoCount)
        assertEquals("ffm.bio/x" to "https://ffm.bio/x?a=1", channel.link?.let { it.address to it.url })
        assertEquals("and 6 more links", channel.moreLinks)
        assertEquals(listOf(ChannelTab.HOME, ChannelTab.VIDEOS), channel.tabs.keys.toList())

        val homePage = channel.tabs.getValue(ChannelTab.HOME)()
        assertEquals(null, homePage.next, "the rest of one row is not the rest of the page")
        val home = homePage.entries.map { it as Shelf }
        assertEquals(1, asked.size, "Home came with the channel")
        assertEquals(listOf("Releases" to ChannelTab.RELEASES, "Together" to null), home.map { it.title to it.tab })
        val album = home[0].entries.single() as PlaylistSummary
        assertEquals(Triple(9L, true, 9211020), Triple(album.videoCount, album.isAlbum, album.color))
        assertTrue(home[1].canPlayAll)
        val video = home[1].entries.single() as VideoSummary
        assertEquals(VideoSummary("v1", "Title v1", "Singer", 121, isLive = false, isShort = false, "https://p/v1", 892_000, "1 month ago", channelId = "UCsinger", verified = true, isArtist = true, isMusic = true), video)

        assertEquals("v2", channel.tabs.getValue(ChannelTab.VIDEOS)().videos.single().id)
        assertEquals("About it", (channel.search!!("medusa").entries.single() as VideoSummary).snippet)
        assertTrue("medusa" in asked.last())
        val about = channel.about!!()
        assertTrue("ABOUT" in asked.last())
        assertEquals("Joined May 14, 2024", about.joined)
        assertEquals("https://x.com/me", about.links.single().url)
    }

    @Test
    fun `keeps the order of search results, and offers YouTube's filters`() {
        replies["search"] = ArrayDeque(listOf("""{"header":{"searchFilterGroupRenderer":{"title":{"simpleText":"Duration"},"filters":[
            {"searchFilterRenderer":{"label":{"simpleText":"Under 3 minutes"},"navigationEndpoint":{"searchEndpoint":{"params":"F1"}}}},
            {"searchFilterRenderer":{"label":{"simpleText":"Over 20 minutes"},"status":"FILTER_STATUS_SELECTED"}}]}},
            "contents":[{"videoRenderer":{"videoId":"one","title":{"simpleText":"One"},"badges":[{"metadataBadgeRenderer":{"label":"4K"}},{"metadataBadgeRenderer":{"label":"CC","accessibilityData":{"label":"Closed captions"}}}]}},
              {"channelRenderer":{"channelId":"UCc","title":{"simpleText":"Someone"},"subscriberCountText":{"simpleText":"@some"},"videoCountText":{"simpleText":"17.9M subscribers"},"ownerBadges":[{"iconType":"CHECK_CIRCLE_THICK"}]}},
              ${card("L2", "PLAYLIST", "8 videos")}]}"""))
        val found = web.search("x", null)
        assertEquals(listOf("one", "UCc", "L2"), found.entries.map { it.key })
        assertEquals(listOf("4K", "CC"), found.videos.single().labels)
        assertEquals(ChannelSummary("UCc", "Someone", null, 17_900_000, "", "@some", ChannelMark.VERIFIED), found.entries[1])
        assertEquals(listOf(Filter("Under 3 minutes", "F1", false), Filter("Over 20 minutes", null, true)), found.filters.single().filters)
    }

    @Test
    fun `reads posts with pictures and polls`() {
        fun post(id: String, extra: String) = """{"backstagePostRenderer":{"postId":"$id","authorText":{"simpleText":"Me"},"authorEndpoint":{"browseEndpoint":{"browseId":"UCx"}},"contentText":{"runs":[{"text":"Hi "},{"text":"all"}]},
            "voteCount":{"simpleText":"63K"},"actionButtons":{"replyButton":{"buttonRenderer":{"text":{"simpleText":"2K"}}}},"backstageAttachment":$extra}}"""
        val page = channelPage.replace(""""title":"Videos"""", """"title":"Posts"""")
        replies["browse"] = ArrayDeque(listOf(page, """{"tabRenderer":{"content":[
            ${post("p1", """{"backstageImageRenderer":{"image":{"thumbnails":[{"url":"https://p/s","width":288},{"url":"https://p/l","width":800}]}}}""")},
            ${post("p2", """{"pollRenderer":{"choices":[{"text":{"runs":[{"text":"Yes"}]}},{"text":{"runs":[{"text":"No"}]}}]}}""")}]}}"""))
        val posts = web.channel("UCx").tabs.getValue(ChannelTab.POSTS)().entries.map { it as Post }
        assertEquals(listOf("Hi all", "63K", "2K"), posts[0].let { listOf(it.text, it.likes, it.comments) })
        assertEquals(listOf("https://p/l"), posts[0].pictures)
        assertEquals(listOf("Yes", "No"), posts[1].choices)
    }

    @Test
    fun `reads a playlist and what it is`() {
        replies["browse"] = ArrayDeque(listOf("""{"header":{"pageHeaderViewModel":{"title":{"text":{"content":"Popular"}},"background":{"darkThemeBackgroundColor":4281358425},
            "metadata":{"avatar":{"sources":[{"url":"https://p/a","width":48}]},"text":{"content":"by Music","commandRuns":[{"browseId":"UCm"}]},"parts":[{"content":"Playlist"},{"content":"182 videos"}]}}},
            "sidebar":{"stats":[{"runs":[{"text":"182"},{"text":" videos"}]},{"simpleText":"1,045,687,087 views"}]},
            "contents":[${card("v1")},{"continuationItemRenderer":{"token":"MORE"}}]}""", """{"x":[${card("v2")}]}"""))
        val page = web.playlist("PLx")
        assertTrue("VLPLx" in asked.single())
        assertEquals(PlaylistSummary("PLx", "Popular", "Music", 182, color = 0x305859, channelId = "UCm", channelAvatarUrl = "https://p/a", views = 1_045_687_087), page.playlist)
        assertEquals(listOf("v1"), page.videos.map { it.id })
        assertEquals(listOf("v2"), page.next!!().videos.map { it.id })
    }
}
