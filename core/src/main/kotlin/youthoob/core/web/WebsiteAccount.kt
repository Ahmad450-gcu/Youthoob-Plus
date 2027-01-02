package youthoob.core.web

import java.io.IOException
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonObjectBuilder
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.add
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.put
import kotlinx.serialization.json.putJsonArray
import kotlinx.serialization.json.putJsonObject
import youthoob.core.AccountActions
import youthoob.core.ChannelNeededException
import youthoob.core.Commenting
import youthoob.core.Feed
import youthoob.core.FeedSource
import youthoob.core.HomeTopic
import youthoob.core.SearchPage
import youthoob.core.SignInException
import youthoob.core.VideoSummary
import youthoob.core.tv.findAll
import youthoob.core.tv.plainText
import youthoob.core.tv.text

/** What YouTube's website shows and lets the signed-in user do. The TV sign-in gets a different Home and may not comment. */
class WebsiteAccount(private val session: WebsiteSession) {
    val ready get() = session.signedIn
    @Volatile private var topics: List<HomeTopic> = emptyList()

    fun offers(feed: Feed) = feed == Feed.HOME || feed == Feed.SUBSCRIPTIONS

    fun load(feed: Feed): SearchPage {
        val reply = ask("browse") { put("browseId", if (feed == Feed.HOME) "FEwhat_to_watch" else "FEsubscriptions") }
        if (feed == Feed.HOME) topics = topicsIn(reply)
        return page(reply)
    }

    /** The buttons above Home, as of the last time it was loaded. */
    fun topics(): List<HomeTopic> {
        if (topics.isEmpty()) load(Feed.HOME)
        return topics
    }

    private fun page(reply: JsonElement): SearchPage {
        val next = WebRows.nextKey(reply)
        return SearchPage(WebRows.entries(reply).filterIsInstance<VideoSummary>(), next?.let { { page(more(it)) } })
    }

    private fun topicsIn(reply: JsonElement) = reply.findAll("chipCloudChipRenderer").filterIsInstance<JsonObject>().mapNotNull { chip ->
        // The first one is Home itself.
        if (chip.text("isSelected") == "true") return@mapNotNull null
        val key = chip["navigationEndpoint"]?.findAll("token")?.firstText() ?: return@mapNotNull null
        HomeTopic(chip["text"]?.plainText()?.ifEmpty { null } ?: return@mapNotNull null) { page(more(key)) }
    }.toList()

    private fun more(key: String) = ask("browse") { put("continuation", key) }

    /** Sends the key of a button such as "Not interested". */
    fun tell(key: String) {
        ask("feedback") {
            put("isFeedbackTokenUnencrypted", false)
            put("shouldMerge", false)
            putJsonArray("feedbackTokens") { add(key) }
        }
    }

    fun createPlaylist(title: String, isPrivate: Boolean, videoId: String?) {
        ask("playlist/create") {
            put("title", title)
            put("privacyStatus", if (isPrivate) "PRIVATE" else "PUBLIC")
            if (videoId != null) putJsonArray("videoIds") { add(videoId) }
        }.text("playlistId") ?: throw IOException("YouTube did not create the playlist. Try again.")
    }

    fun deletePlaylist(playlistId: String) {
        ask("playlist/delete") { put("playlistId", playlistId) }
    }

    /** Publishes a comment, or a reply to the comment [replyTo]. YouTube gives out the key for it with the comments. */
    fun post(videoId: String, text: String, replyTo: String?): String? {
        val comments = commentsOf(videoId, replyTo)
        val reply = if (replyTo == null) {
            val box = comments.findAll("commentSimpleboxRenderer").firstOrNull() ?: throw IOException("YouTube does not take comments on this video.")
            val key = box.findAll("createCommentEndpoint").firstOrNull()?.findAll("createCommentParams")?.firstText() ?: throw whyNot(box)
            ask("comment/create_comment") { put("createCommentParams", key); put("commentText", text) }
        } else {
            val toolbar = comments.findAll("commentViewModel").filterIsInstance<JsonObject>().firstOrNull { it.text("commentId") == replyTo }?.text("toolbarSurfaceKey")
            val buttons = comments.findAll("engagementToolbarSurfaceEntityPayload").filterIsInstance<JsonObject>().firstOrNull { toolbar != null && it.text("key") == toolbar }
                ?: throw IOException("YouTube did not find the comment that you answer.")
            val key = buttons.findAll("createReplyParams").firstText() ?: throw whyNot(buttons)
            ask("comment/create_comment_reply") { put("createReplyParams", key); put("commentText", text) }
        }
        val result = reply["actionResult"]?.findAll("status")?.firstText()
        if (result != null && result != "STATUS_SUCCEEDED") throw IOException("YouTube did not accept the comment.")
        return reply.findAll("commentId").firstText()
    }

    private fun whyNot(part: JsonElement) =
        if (part.findAll("channelCreationToken").any()) ChannelNeededException() else IOException("YouTube does not take comments on this video.")

    /** The first comments of a video, with the comment [first] on top if there is one. */
    private fun commentsOf(videoId: String, first: String?): JsonObject {
        val place = first?.let {
            ask("navigation/resolve_url") { put("url", "https://www.youtube.com/watch?v=$videoId&lc=$it") }.findAll("watchEndpoint").firstOrNull() as? JsonObject
        }
        val video = ask("next") {
            put("videoId", videoId)
            place?.text("params")?.let { put("params", it) }
        }
        val key = video.findAll("itemSectionRenderer").filterIsInstance<JsonObject>().firstOrNull { it.text("sectionIdentifier") == "comment-item-section" }
            ?.findAll("token")?.firstText() ?: throw IOException("Comments are turned off.")
        return ask("next") { put("continuation", key) }
    }

    private fun ask(what: String, content: JsonObjectBuilder.() -> Unit): JsonObject {
        val body = buildJsonObject {
            putJsonObject("context") {
                putJsonObject("client") {
                    put("clientName", "WEB")
                    put("clientVersion", YouTubeWeb.VERSION)
                    put("hl", "en")
                }
            }
            content()
        }
        val reply = session.ask(what, body.toString())
        if (reply.status == 401 || LOGGED_OUT.containsMatchIn(reply.text)) {
            session.ended()
            throw SignInException("YouTube has ended your sign-in. Sign in again.")
        }
        if (reply.status != 200) throw IOException("YouTube did not accept this (error ${reply.status}).")
        return Json.parseToJsonElement(reply.text).jsonObject
    }

    private fun Sequence<JsonElement>.firstText() = filterIsInstance<JsonPrimitive>().firstOrNull { it.isString }?.content

    private companion object {
        val LOGGED_OUT = Regex("\"logged_in\",\\s*\"value\":\\s*\"0\"")
    }
}

/** Home and the subscriptions as on YouTube's website while the user is signed in there, and everything else from [tv]. */
class AccountFeeds(private val tv: FeedSource, private val website: WebsiteAccount, private val log: (String) -> Unit = {}) : FeedSource by tv {
    override fun load(feed: Feed): SearchPage =
        (if (website.ready && website.offers(feed)) tried("$feed") { website.load(feed).takeIf { it.videos.isNotEmpty() }.also { log("$feed from the website: ${it?.videos?.size ?: "empty"}") } } else null) ?: tv.load(feed)

    override fun homeTopics(): List<HomeTopic> =
        (if (website.ready) tried("topics") { website.topics().ifEmpty { null } } else null) ?: tv.homeTopics()

    private fun <T> tried(what: String, load: () -> T?): T? = try {
        load()
    } catch (e: Exception) {
        if (e is InterruptedException) throw e
        log("The website did not answer, $what: $e")
        null
    }
}

/** Sends the keys that came from the website back to it. */
class WebsiteActions(private val tv: AccountActions, private val website: WebsiteAccount) : AccountActions by tv {
    override fun notInterested(dismissKey: String) =
        if (dismissKey.startsWith(WebRows.OWN_KEY)) website.tell(dismissKey.removePrefix(WebRows.OWN_KEY)) else tv.notInterested(dismissKey)
}

/** Comments and playlists with the website's sign-in, or else with the user's own key from Google, for those who have one. */
class WebsiteCommenting(private val own: Commenting, private val website: WebsiteAccount) : Commenting by own {
    override val ready get() = website.ready || own.ready
    override val name get() = own.name.takeIf { !website.ready }
    override fun post(videoId: String, text: String, replyTo: String?) = if (website.ready) website.post(videoId, text, replyTo) else own.post(videoId, text, replyTo)
    override fun createPlaylist(title: String, isPrivate: Boolean, videoId: String?) =
        if (website.ready) website.createPlaylist(title, isPrivate, videoId) else own.createPlaylist(title, isPrivate, videoId)
    override fun deletePlaylist(playlistId: String) = if (website.ready) website.deletePlaylist(playlistId) else own.deletePlaylist(playlistId)
}
