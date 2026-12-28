package youthoob.core.tv

import com.sun.net.httpserver.HttpServer
import kotlinx.serialization.json.Json
import youthoob.core.AccountOwner
import youthoob.core.Feed
import youthoob.core.PlaylistChoice
import youthoob.core.PlaylistSummary
import youthoob.core.SecretStore
import youthoob.core.SignInException
import youthoob.core.Rating
import java.io.IOException
import java.net.InetSocketAddress
import java.util.concurrent.Executors
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertContains
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** Uses a pretend YouTube and Google on this computer. */
class TvTest {
    private class Call(val path: String, val token: String?, val body: String, val query: String)

    private val calls = mutableListOf<Call>()
    private var signInPage = "https://www.google.com/device"
    private var reportSite = ""
    private var changeReply = 200 to "{}"
    private var tokenReplies = ArrayDeque<String>()
    private var browse: (Call) -> Pair<Int, String> = { 200 to feedPage("video000001") }
    private val server = HttpServer.create(InetSocketAddress("127.0.0.1", 0), 0).apply {
        executor = Executors.newCachedThreadPool { Thread(it).apply { isDaemon = true } }
        createContext("/") { exchange ->
            val call = Call(
                exchange.requestURI.path, exchange.requestHeaders.getFirst("Authorization"),
                exchange.requestBody.readBytes().decodeToString(), exchange.requestURI.query.orEmpty(),
            )
            synchronized(calls) { calls += call }
            val (status, text) = when (call.path) {
                "/tv" -> 200 to TV_PAGE
                "/s/player/abc/tv-player-ias-tcl.vflset/tv-player-ias-tcl.js" -> 200 to "a={signatureTimestamp:20802001}"
                "/o/oauth2/device/code" ->
                    200 to """{"device_code":"dev","user_code":"ABC-DEF","expires_in":1800,"interval":5,"verification_url":"$signInPage"}"""
                "/o/oauth2/token" -> 200 to tokenReplies.removeFirst()
                "/youtubei/v1/browse", "/youtubei/v1/account/accounts_list" -> browse(call)
                "/youtubei/v1/subscription/subscribe", "/youtubei/v1/subscription/unsubscribe", "/youtubei/v1/like/like",
                "/youtubei/v1/like/removelike", "/youtubei/v1/browse/edit_playlist",
                "/youtubei/v1/playlist/create", "/youtubei/v1/playlist/delete", "/youtubei/v1/feedback", "/youtubei/v1/playlist/get_add_to_playlist" -> changeReply
                "/youtubei/v1/next" -> 200 to """{"x":{"likeButtonRenderer":{"target":{"videoId":"video000001"},"likeStatus":"LIKE"}}}"""
                "/youtubei/v1/player" -> 200 to """{"playbackTracking":{
                    "videostatsPlaybackUrl":{"baseUrl":"$reportSite/started?docid=x"},"videostatsWatchtimeUrl":{"baseUrl":"$reportSite/watched?docid=x"}}}"""
                else -> 200 to "{}"
            }
            val bytes = text.toByteArray()
            exchange.sendResponseHeaders(status, bytes.size.toLong())
            exchange.responseBody.use { it.write(bytes) }
        }
        start()
    }
    private val store = object : SecretStore {
        var secret: String? = null
        override fun read() = secret
        override fun write(secret: String?) { this.secret = secret }
    }
    private val client = TvClient("http://127.0.0.1:${server.address.port}", null)
    private val account = GoogleAccount(client, store)
    private val feeds = TvFeeds(client, account)

    @AfterTest
    fun stop() = server.stop(0)

    @Test
    fun `waits for approval, then keeps only the long-lived key`() {
        tokenReplies += listOf("""{"error":"authorization_pending"}""", APPROVED)
        val code = account.requestCode()
        assertEquals("ABC-DEF", code.userCode)
        assertFalse(account.checkApproval(code))
        assertFalse(account.signedIn)
        assertTrue(account.checkApproval(code))
        assertTrue(account.signedIn)
        assertEquals("long-lived", store.secret)
    }

    @Test
    fun `explains a declined sign-in`() {
        tokenReplies += """{"error":"access_denied"}"""
        val code = account.requestCode()
        assertContains(assertFailsWith<SignInException> { account.checkApproval(code) }.message!!, "declined")
    }

    @Test
    fun `never sends the user to a page that is not Google's`() {
        signInPage = "https://google.com.example.org/device"
        assertFailsWith<SignInException> { account.requestCode() }
    }

    @Test
    fun `signed-in feeds carry the key, and an old key is renewed`() {
        signIn()
        tokenReplies += """{"access_token":"second","expires_in":3600}"""
        browse = { if (it.token == "Bearer second") 200 to feedPage("video000002") else 401 to "{}" }
        assertEquals("video000002", feeds.load(Feed.SUBSCRIPTIONS).videos.single().id)
        assertEquals("long-lived", store.secret)
    }

    @Test
    fun `an ended sign-in signs out here too`() {
        signIn()
        tokenReplies += """{"error":"invalid_grant"}"""
        browse = { 401 to "{}" }
        assertFailsWith<SignInException> { feeds.load(Feed.HOME) }
        assertFalse(account.signedIn)
        assertNull(store.secret)
    }

    @Test
    fun `signing out forgets the key and tells Google`() {
        signIn()
        account.signOut()
        assertNull(store.secret)
        assertFalse(account.signedIn)
        assertContains(calls.single { it.path == "/o/oauth2/revoke" }.body, "long-lived")
    }

    @Test
    fun `signed-out feeds send no key, and personal ones ask to sign in`() {
        assertTrue(feeds.load(Feed.HOME).videos.isNotEmpty())
        assertTrue(calls.none { it.token != null })
        assertFailsWith<SignInException> { feeds.load(Feed.HISTORY) }
    }

    @Test
    fun `an account without a home feed gets popular videos and YouTube's message`() {
        signIn()
        browse = {
            200 to if ("FEwhat_to_watch" in it.body) {
                """{"feedNudgeRenderer":{"title":{"simpleText":"Watch something"},"subtitle":{"runs":[{"text":"Then come back"}]}}}"""
            } else {
                feedPage("video000003")
            }
        }
        val home = feeds.load(Feed.HOME)
        assertEquals("Watch something. Then come back", home.notice)
        assertEquals("video000003", home.videos.single().id)
    }

    @Test
    fun `reports a viewing to the account`() {
        signIn()
        reportSite = "http://127.0.0.1:${server.address.port}"
        val report = TvWatchReporter(client, account).begin("video000001")!!
        assertContains(calls.last().body, "\"signatureTimestamp\":20802001")
        report.started(0.0)
        report.watched(0.0, 20.5)
        val (started, watched) = calls.takeLast(2)
        assertEquals(listOf("/started", "/watched"), listOf(started.path, watched.path))
        assertTrue(started.token == "Bearer first" && watched.token == "Bearer first")
        assertContains(watched.query, "st=0.000&et=20.500")
        val viewing = Regex("cpn=([\\w-]{16})&")
        assertEquals(viewing.find(started.query)!!.groupValues[1], viewing.find(watched.query)!!.groupValues[1])
    }

    @Test
    fun `never sends the key to another site, and reports nothing when signed out`() {
        assertNull(TvWatchReporter(client, account).begin("video000001"))
        assertTrue(calls.isEmpty())
        signIn()
        reportSite = "https://www.youtube.com.example.org"
        val report = TvWatchReporter(client, account).begin("video000001")!!
        assertContains(assertFailsWith<IOException> { report.started(0.0) }.message!!, "Not a YouTube link")
    }

    @Test
    fun `loads the whole page's next part before a single row's`() {
        val parts = continuationsIn(Json.parseToJsonElement(feedPage("video000001"))).map { it.second }
        assertEquals(listOf("whole-page", "one-row"), parts)
    }

    @Test
    fun `account changes are sent with the account's key`() {
        signIn()
        val actions = TvAccountActions(client, account)
        actions.setSubscribed("UCx", true)
        actions.setSubscribed("UCx", false)
        actions.rate("video000001", Rating.LIKE)
        actions.rate("video000001", Rating.NONE)
        actions.setSavedForLater("video000001", true)
        val sent = calls.takeLast(5)
        assertEquals(
            listOf("subscription/subscribe", "subscription/unsubscribe", "like/like", "like/removelike", "browse/edit_playlist"),
            sent.map { it.path.removePrefix("/youtubei/v1/") },
        )
        assertTrue(sent.all { it.token == "Bearer first" })
        assertContains(sent[0].body, "\"channelIds\":[\"UCx\"]")
        assertContains(sent[2].body, "\"target\":{\"videoId\":\"video000001\"}")
        assertContains(sent[4].body, "\"addedVideoId\":\"video000001\"")
    }

    @Test
    fun `a refused account change is reported`() {
        signIn()
        changeReply = 400 to """{"error":{"message":"Not allowed"}}"""
        assertContains(assertFailsWith<IOException> { TvAccountActions(client, account).setSubscribed("UCx", true) }.message!!, "Not allowed")
        changeReply = 200 to """{"status":"STATUS_FAILED"}"""
        assertFailsWith<IOException> { TvAccountActions(client, account).setSavedForLater("video000001", true) }
    }

    @Test
    fun `playlists are listed and filled`() {
        signIn()
        val actions = TvAccountActions(client, account)
        changeReply = 200 to """{"playlists":[{"playlistAddToOptionRenderer":{"playlistId":"PL1","title":{"simpleText":"Cooking"},"privacy":"PRIVATE","containsSelectedVideos":"ALL"}}]}"""
        assertEquals(listOf(PlaylistChoice("PL1", "Cooking", isPrivate = true, contains = true)), actions.playlistsFor("video000001"))
        changeReply = 200 to "{}"
        actions.setInPlaylist("video000001", "PL1", true)
        actions.notInterested("KEY")
        val sent = calls.takeLast(2).map { it.body }
        assertContains(sent[0], "\"playlistId\":\"PL1\"")
        assertContains(sent[1], "\"feedbackTokens\":[\"KEY\"]")
        browse = { 200 to """{"tileRenderer":{"metadata":{"tileMetadataRenderer":{"title":{"simpleText":"Cooking"}}},"onSelectCommand":{"browseEndpoint":{"browseId":"VLPL1"}},"header":{"x":{"text":{"simpleText":"12 videos"}}}}}""" }
        assertEquals(PlaylistSummary("PL1", "Cooking", videoCount = 12, isOwn = true), feeds.playlists().single())
    }

    @Test
    fun `reads the followed channels`() {
        signIn()
        val params = java.util.Base64.getUrlEncoder().encodeToString("\u0012\u0018UCuAXFkgsw1L7xaCfnd5JJOw\u0018\u0001".toByteArray())
        browse = { 200 to """{"tabs":[{"tabRenderer":{"title":"All","endpoint":{"browseEndpoint":{"browseId":"FEsubscriptions"}}}},
            {"tabRenderer":{"title":"A channel","thumbnail":{"thumbnails":[{"url":"//pic","width":88}]},"endpoint":{"browseEndpoint":{"browseId":"FEsubscriptions","params":"$params"}}}}]}""" }
        val channel = TvFeeds(client, account).subscribedChannels().single()
        assertEquals(listOf("UCuAXFkgsw1L7xaCfnd5JJOw", "A channel", "https://pic"), listOf(channel.id, channel.name, channel.avatarUrl))
    }

    @Test
    fun `reads the rating and the subscription`() {
        signIn()
        val actions = TvAccountActions(client, account)
        assertEquals(Rating.LIKE, actions.ratingOf("video000001"))
        browse = { 200 to """{"a":[{"subscribeButtonRenderer":{"channelId":"UCother","subscribed":false}},{"subscribeButtonRenderer":{"channelId":"UCx","subscribed":true}}]}""" }
        assertEquals(true, actions.isSubscribed("UCx"))
        assertNull(actions.isSubscribed("UCunknown"))
    }

    @Test
    fun `knows both ways to say no to a video`() {
        fun item(text: String, key: String) = """{"menuServiceItemRenderer":{"text":{"runs":[{"text":"$text"}]},"icon":{"iconType":"NOT_INTERESTED"},"serviceEndpoint":{"feedbackEndpoint":{"feedbackToken":"$key"}}}}"""
        fun tile(id: String, vararg items: String) = """{"tileRenderer":{"onSelectCommand":{"watchEndpoint":{"videoId":"$id"}},"onLongPressCommand":{"showMenuCommand":{"menu":{"items":[${items.joinToString()}]}}},
            "metadata":{"tileMetadataRenderer":{"title":{"simpleText":"Title"}}}}}"""
        val page = Json.parseToJsonElement("[${tile("video000001", item("Don't recommend channel", "C"), item("Not interested", "V"))},${tile("video000002", item("Not interested", "V2"))},${tile("video000003")}]")
        assertEquals(listOf("V" to "C", "V2" to null, null to null), parseTiles(page).map { it.dismissKey to it.hideChannelKey })
    }

    @Test
    fun `leaves out ads`() {
        fun tile(id: String, extra: String = "") = """{"tileRenderer":{$extra
            "onSelectCommand":{"addToPlaylistCommand":{},"watchEndpoint":{"videoId":"$id"}},
            "metadata":{"tileMetadataRenderer":{"title":{"simpleText":"Title"}}}}}"""
        val page = Json.parseToJsonElement(
            """[${tile("video000001")},{"adSlotRenderer":{"content":${tile("ad000000001")}}},
                ${tile("ad000000002", "\"inFeedAdLayoutRenderer\":{},")},${tile("video000002")}]""",
        )
        val marks = mutableListOf<String>()
        assertEquals(listOf("video000001", "video000002"), parseTiles(withoutAds(page, marks::add)).map { it.id })
        assertEquals(listOf("adSlotRenderer", "inFeedAdLayoutRenderer"), marks)
    }

    @Test
    fun `Home is only what YouTube recommends, and its other rows become topics`() {
        signIn()
        fun row(title: String, id: String) = """{"shelfRenderer":{"headerRenderer":{"shelfHeaderRenderer":{"title":{"simpleText":"$title"}}},"content":{"horizontalListRenderer":{
            "items":[${newTile(id)}],"continuations":[{"nextContinuationData":{"continuation":"more-$id"}}]}}}}"""
        fun home(rows: String) = """{"sectionListRenderer":{"contents":[$rows],"continuations":[{"nextContinuationData":{"continuation":"rows"}}]}}"""
        browse = {
            200 to when {
                "more-video000001" in it.body -> """{"continuationContents":{"horizontalListContinuation":{"items":[${newTile("video000009")}]}}}"""
                "more-" in it.body -> "{}"
                "\"rows\"" in it.body -> home(row("Science and more", "video000004") + "," + row("Recommended", "video000005"))
                else -> home(row("Recommended", "video000001") + "," + row("Recently uploaded", "video000002") + "," + row("Sitcoms and more", "video000003"))
            }
        }
        val home = feeds.load(Feed.HOME)
        assertEquals(listOf("video000001"), home.videos.map { it.id })
        assertEquals(listOf("video000009"), home.next!!().videos.map { it.id })
        val topics = feeds.homeTopics()
        assertEquals(listOf("Sitcoms", "Science", "Recently uploaded"), topics.map { it.title })
        assertEquals("video000003", topics.first().load().videos.single().id)
    }

    @Test
    fun `reads views without the word, and how much was watched`() {
        val video = parseTiles(Json.parseToJsonElement(newTile("video000001"))).single()
        assertEquals("Dhruv", video.channel)
        assertEquals(6_500_000, video.viewCount)
        assertEquals("14h ago", video.published)
        assertEquals(40, video.watchedPercent)
    }

    @Test
    fun `finds the picture of the account in use`() {
        signIn()
        browse = { 200 to """{"a":[{"accountItem":{"isSelected":false,"accountPhoto":{"thumbnails":[{"url":"https://x/other","width":88}]}}},
            {"accountItem":{"isSelected":true,"accountName":{"simpleText":"My name"},"channelHandle":{"runs":[{"text":"@mine"}]},"accountPhoto":{"thumbnails":[{"url":"//x/small","width":48},{"url":"//x/own","width":88}]}}}]}""" }
        assertEquals(AccountOwner("My name", "@mine", "https://x/own"), feeds.owner())
    }

    @Test
    fun `reads what a video tile says`() {
        val video = parseTiles(Json.parseToJsonElement(feedPage("video000001"))).single()
        assertEquals("A title", video.title)
        assertEquals("A channel", video.channel)
        assertEquals(3_723, video.durationSeconds)
        assertEquals(6_600_000, video.viewCount)
        assertEquals("8 days ago", video.published)
        assertFalse(video.isLive || video.isShort)
    }

    private fun signIn() {
        tokenReplies += APPROVED
        account.checkApproval(account.requestCode())
    }

    private companion object {
        const val APPROVED = """{"access_token":"first","refresh_token":"long-lived","expires_in":3600}"""
        const val TV_PAGE = """<script>var a={clientId:"client",u:"secret"};x={"INNERTUBE_CLIENT_VERSION":"7.1","GL":"PK","jsUrl":"/s/player/abc/tv.js"}</script>"""

        /** As signed-in TVs get them since late 2026. */
        fun newTile(id: String) = """{"tileRenderer":{"header":{"tileHeaderRenderer":{"thumbnailOverlays":[{"thumbnailOverlayResumePlaybackRenderer":{"percentDurationWatched":40}}]}},
            "metadata":{"tileMetadataRenderer":{"title":{"simpleText":"A title"},"lines":[{"lineRenderer":{"items":[{"lineItemRenderer":{"text":{"simpleText":"Dhruv"}}},{"lineItemRenderer":{"text":{"simpleText":"   "}}},
              {"lineItemRenderer":{"icon":{}}},{"lineItemRenderer":{"text":{"simpleText":"6.5M"}}},{"lineItemRenderer":{"text":{"simpleText":"   "}}},{"lineItemRenderer":{"text":{"simpleText":"14h ago"}}}]}}]}},
            "onSelectCommand":{"watchEndpoint":{"videoId":"$id"}}}}"""

        fun feedPage(id: String) = """
            {"sectionListRenderer":{
              "contents":[{"shelfRenderer":{"content":{"horizontalListRenderer":{
                "items":[
                  {"tileRenderer":{
                    "header":{"tileHeaderRenderer":{"thumbnailOverlays":[{"thumbnailOverlayTimeStatusRenderer":{"text":{"simpleText":"1:02:03"},"style":"DEFAULT"}}]}},
                    "metadata":{"tileMetadataRenderer":{"title":{"simpleText":"A title"},"lines":[
                      {"lineRenderer":{"items":[{"lineItemRenderer":{"text":{"runs":[{"text":"A "},{"text":"channel"}]}}}]}},
                      {"lineRenderer":{"items":[{"lineItemRenderer":{"badge":{}}},{"lineItemRenderer":{"text":{"simpleText":"6.6M views"}}},{"lineItemRenderer":{"text":{"simpleText":"8 days ago"}}}]}}]}},
                    "onSelectCommand":{"watchEndpoint":{"videoId":"$id"}}}},
                  {"tileRenderer":{"onSelectCommand":{"browseEndpoint":{"browseId":"a channel, not a video"}}}}
                ],
                "continuations":[{"nextContinuationData":{"continuation":"one-row"}}]}}}}],
              "continuations":[{"nextContinuationData":{"continuation":"whole-page"}}]}}
        """
    }
}
