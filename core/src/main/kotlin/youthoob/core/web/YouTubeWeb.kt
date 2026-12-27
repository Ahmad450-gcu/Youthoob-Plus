package youthoob.core.web

import youthoob.core.RefusedException
import youthoob.core.CardDetails
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonObjectBuilder
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.put
import kotlinx.serialization.json.putJsonObject
import youthoob.core.ChatMessage
import youthoob.core.ChatRole
import youthoob.core.LiveChat
import youthoob.core.SearchPage
import youthoob.core.VideoOrder
import youthoob.core.VideoSummary
import youthoob.core.tv.countIn
import youthoob.core.tv.findAll
import youthoob.core.tv.number
import youthoob.core.tv.plainText
import youthoob.core.tv.secondsIn
import youthoob.core.tv.text
import java.io.IOException
import java.net.URI
import java.net.URLEncoder
import java.net.http.HttpClient
import java.net.http.HttpRequest
import java.net.http.HttpResponse
import java.time.Duration
import java.util.concurrent.CompletableFuture

/** The parts of YouTube's website that the extractor does not cover. Never signed in. */
class YouTubeWeb internal constructor(private val base: String) {
    constructor() : this("https://www.youtube.com")

    private val http = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(10)).followRedirects(HttpClient.Redirect.NORMAL).build()

    /** Asks for a handful of fields only, so the answer is about 1 KB instead of 500. */
    fun cardDetails(videoId: String): CardDetails? {
        val reply = ask("next", CARD_FIELDS) { put("videoId", videoId) }
        val owner = reply.findAll("videoOwnerRenderer").firstOrNull() as? JsonObject ?: return null
        // Videos by several channels together show the pictures of all of them. The first is the one that uploaded it.
        val pictures = (owner.findAll("thumbnails") + owner.findAll("sources")).filterIsInstance<JsonArray>().firstOrNull().orEmpty().filterIsInstance<JsonObject>()
        val picture = pictures.sortedBy { it.number("width") ?: 0 }.let { all -> all.firstOrNull { (it.number("width") ?: 0) >= CARD_PICTURE } ?: all.lastOrNull() }
        val counts = reply.findAll("videoViewCountRenderer").firstOrNull() as? JsonObject
        return CardDetails(
            channelId = owner.findAll("browseId").firstText(),
            avatarUrl = picture?.text("url")?.let { if (it.startsWith("//")) "https:$it" else it },
            verified = owner.findAll("style").filterIsInstance<JsonPrimitive>().any { it.content.startsWith("BADGE_STYLE_TYPE_VERIFIED") },
            viewCount = listOfNotNull(counts?.get("viewCount"), counts?.get("shortViewCount")).firstNotNullOfOrNull { countIn(it.plainText()) },
        )
    }

    /** An endless line of Shorts. Only the first ones have titles, because each title is a request of its own. */
    fun shorts(): SearchPage {
        val first = ask("reel/reel_item_watch") {
            put("disablePlayerResponse", true)
            put("params", "CA8%3D")
            put("inputType", "REEL_WATCH_INPUT_TYPE_SEEDLESS")
        }
        val id = first["replacementEndpoint"]?.findAll("videoId")?.firstText()
        val more = first.text("sequenceContinuation") ?: throw IOException("YouTube did not send any Shorts.")
        val page = shorts("sequenceParams", more)
        val videos = (listOfNotNull(id?.let(::short)) + page.videos).distinctBy { it.id }
        val named = videos.take(NAMED_SHORTS).map { CompletableFuture.supplyAsync({ named(it) }, Thread::startVirtualThread) }.map { it.join() }
        return SearchPage(named + videos.drop(NAMED_SHORTS), page.next)
    }

    private fun shorts(field: String, key: String): SearchPage {
        val reply = ask("reel/reel_watch_sequence") { put(field, key) }
        val videos = (reply["entries"] as? JsonArray).orEmpty().mapNotNull { entry ->
            (entry.findAll("reelWatchEndpoint").firstOrNull() as? JsonObject)?.text("videoId")?.let(::short)
        }
        val next = reply["continuationEndpoint"]?.findAll("token")?.firstText()
        return SearchPage(videos, next?.let { { shorts("continuation", it) } })
    }

    private fun short(id: String) = VideoSummary(
        id, title = "", channel = "", durationSeconds = 0, isLive = false, isShort = true, thumbnailUrl = "https://i.ytimg.com/vi/$id/oardefault.jpg",
    )

    /** Adds the title from YouTube's public description of a video. */
    private fun named(video: VideoSummary): VideoSummary = runCatching {
        val link = URLEncoder.encode("https://www.youtube.com/shorts/${video.id}", Charsets.UTF_8)
        val about = read(HttpRequest.newBuilder(URI.create("$base/oembed?format=json&url=$link")))
        video.copy(title = about.text("title").orEmpty(), channel = about.text("author_name").orEmpty())
    }.getOrDefault(video)

    /** Searches with one of the website's own filters. */
    fun search(query: String, filter: String): SearchPage = searchPage(ask("search") {
        put("query", query)
        put("params", filter)
    })

    private fun searchPage(reply: JsonObject): SearchPage {
        val videos = reply.findAll("videoRenderer").filterIsInstance<JsonObject>().mapNotNull(::video) +
            reply.findAll("shortsLockupViewModel").filterIsInstance<JsonObject>().mapNotNull(::shortsTile)
        val next = reply.findAll("continuationItemRenderer").flatMap { it.findAll("token") }.firstText()
        return SearchPage(videos.distinctBy { it.id }.toList(), next?.let { { searchPage(ask("search") { put("continuation", it) }) } })
    }

    fun channelVideos(channelId: String, order: VideoOrder): SearchPage {
        val page = ask("browse") {
            put("browseId", channelId)
            put("params", "EgZ2aWRlb3PyBgQKAjoA")
        }
        if (order == VideoOrder.LATEST) return channelPage(page, channelId)
        val key = page.findAll("chipViewModel").filterIsInstance<JsonObject>().firstOrNull { it.text("text") == order.title }?.findAll("token")?.firstText()
            ?: throw IOException("This channel's videos can't be sorted.")
        return channelPage(ask("browse") { put("continuation", key) }, channelId)
    }

    private fun channelPage(reply: JsonObject, channelId: String): SearchPage {
        val videos = reply.findAll("lockupViewModel").filterIsInstance<JsonObject>().mapNotNull { tile(it, channelId) }.distinctBy { it.id }.toList()
        val next = reply.findAll("continuationItemRenderer").flatMap { it.findAll("token") }.firstText()
        return SearchPage(videos, next?.let { { channelPage(ask("browse") { put("continuation", it) }, channelId) } })
    }

    private fun tile(item: JsonObject, channelId: String): VideoSummary? {
        if (item.text("contentType") != "LOCKUP_CONTENT_TYPE_VIDEO") return null
        val about = item["metadata"]?.findAll("lockupMetadataViewModel")?.firstOrNull() as? JsonObject
        val facts = about?.findAll("metadataParts").orEmpty().flatMap { it.findAll("content") }.mapNotNull { (it as? JsonPrimitive)?.content }.toList()
        val badges = item["contentImage"]?.findAll("thumbnailBadgeViewModel").orEmpty().filterIsInstance<JsonObject>().mapNotNull { it.text("text") }.toList()
        val count = facts.firstOrNull { it.endsWith("views") || it.endsWith("view") || it.endsWith("watching") }
        val picture = (item["contentImage"]?.findAll("sources")?.firstOrNull() as? JsonArray)?.filterIsInstance<JsonObject>()?.maxByOrNull { it.number("width") ?: 0 }
        return VideoSummary(
            id = item.text("contentId") ?: return null,
            title = (about?.get("title") as? JsonObject)?.text("content") ?: return null,
            channel = "",
            durationSeconds = badges.firstNotNullOfOrNull { secondsIn(it).takeIf { seconds -> seconds > 0 } } ?: 0,
            isLive = "LIVE" in badges,
            isShort = false,
            thumbnailUrl = picture?.text("url"),
            viewCount = count?.let(::countIn),
            published = facts.firstOrNull { it.endsWith("ago") },
            channelId = channelId,
        )
    }

    private fun video(item: JsonObject): VideoSummary? {
        val id = item.text("videoId") ?: return null
        val length = item["lengthText"]?.plainText().orEmpty()
        val count = (item["viewCountText"] ?: item["shortViewCountText"])?.plainText().orEmpty()
        return VideoSummary(
            id = id,
            title = item["title"]?.plainText().orEmpty().ifEmpty { return null },
            channel = item["ownerText"]?.plainText().orEmpty(),
            durationSeconds = secondsIn(length),
            isLive = length.isEmpty() && count.endsWith("watching"),
            isShort = item["navigationEndpoint"]?.findAll("reelWatchEndpoint")?.any() == true,
            thumbnailUrl = pictureIn(item["thumbnail"]),
            viewCount = countIn(count),
            published = item["publishedTimeText"]?.plainText()?.ifEmpty { null },
            channelAvatarUrl = pictureIn(item["channelThumbnailSupportedRenderers"] ?: item["avatar"]),
            snippet = item["detailedMetadataSnippets"]?.findAll("snippetText")?.firstOrNull()?.plainText(),
            channelId = item["ownerText"]?.findAll("browseId")?.firstText(),
        )
    }

    private fun shortsTile(item: JsonObject): VideoSummary? {
        val id = (item.findAll("reelWatchEndpoint").firstOrNull() as? JsonObject)?.text("videoId") ?: return null
        val about = item["overlayMetadata"] as? JsonObject
        fun line(name: String) = (about?.get(name) as? JsonObject)?.text("content").orEmpty()
        return short(id).copy(title = line("primaryText"), viewCount = countIn(line("secondaryText")))
    }

    /** The key for the newest comments first, or null when YouTube offers no choice. */
    fun newestComments(videoId: String): String? {
        val menu = ask("next") { put("videoId", videoId) }.findAll("sortFilterSubMenuRenderer").firstOrNull() as? JsonObject
        val newest = (menu?.get("subMenuItems") as? JsonArray)?.getOrNull(1)
        return newest?.findAll("token")?.firstText()
    }

    /** Null when the video has no chat that is open now. */
    fun liveChat(videoId: String): LiveChat? {
        val chat = ask("next") { put("videoId", videoId) }.findAll("liveChatRenderer").firstOrNull() as? JsonObject ?: return null
        if (chat.containsKey("isReplay")) return null
        return chat["continuations"]?.findAll("continuation")?.firstText()?.let(::Chat)
    }

    private inner class Chat(private var key: String?) : LiveChat {
        override fun next(): LiveChat.Batch? {
            val now = key ?: return null
            val reply = ask("live_chat/get_live_chat") { put("continuation", now) }
            val chat = (reply["continuationContents"] as? JsonObject)?.get("liveChatContinuation") as? JsonObject
            val following = (chat?.get("continuations") as? JsonArray)?.firstOrNull()
            key = following?.findAll("continuation")?.firstText()
            val wait = (following?.findAll("timeoutMs")?.firstOrNull() as? JsonPrimitive)?.content?.toLongOrNull() ?: 5_000
            // Without a direct line to YouTube, the app has to ask more often than its website does.
            return LiveChat.Batch(chat?.get("actions")?.let(::messages).orEmpty(), wait.coerceIn(1_000, 4_000))
        }
    }

    private fun messages(actions: JsonElement): List<ChatMessage> = actions.findAll("addChatItemAction").mapNotNull { action ->
        val item = (action as? JsonObject)?.get("item") as? JsonObject
        val message = (item?.get("liveChatTextMessageRenderer") ?: item?.get("liveChatPaidMessageRenderer")) as? JsonObject ?: return@mapNotNull null
        val badges = message["authorBadges"]?.findAll("iconType").orEmpty().map { (it as JsonPrimitive).content }.toList()
        ChatMessage(
            id = message.text("id") ?: return@mapNotNull null,
            author = message["authorName"]?.plainText().orEmpty(),
            text = message["message"]?.let(::withEmoji).orEmpty(),
            avatarUrl = pictureIn(message["authorPhoto"]),
            role = when {
                "OWNER" in badges -> ChatRole.OWNER
                "MODERATOR" in badges -> ChatRole.MODERATOR
                message["authorBadges"]?.findAll("customThumbnail")?.any() == true -> ChatRole.MEMBER
                else -> ChatRole.VIEWER
            },
            amount = message["purchaseAmountText"]?.plainText(),
        )
    }.toList()

    private fun withEmoji(message: JsonElement): String = ((message as? JsonObject)?.get("runs") as? JsonArray).orEmpty().joinToString("") { run ->
        val emoji = (run as? JsonObject)?.get("emoji") as? JsonObject
        when {
            emoji == null -> (run as? JsonObject)?.text("text").orEmpty()
            // A channel's own pictures have no character, only a name such as :wave:
            emoji.text("isCustomEmoji") == "true" -> ((emoji["shortcuts"] as? JsonArray)?.firstOrNull() as? JsonPrimitive)?.content.orEmpty()
            else -> emoji.text("emojiId").orEmpty()
        }
    }

    private fun pictureIn(element: JsonElement?): String? = (element?.findAll("thumbnails")?.firstOrNull() as? JsonArray)
        ?.filterIsInstance<JsonObject>()?.maxByOrNull { it.number("width") ?: 0 }?.text("url")?.let { if (it.startsWith("//")) "https:$it" else it }

    private fun Sequence<JsonElement>.firstText() = filterIsInstance<JsonPrimitive>().firstOrNull { it.isString }?.content

    private fun ask(what: String, fields: String? = null, content: JsonObjectBuilder.() -> Unit): JsonObject {
        val body = buildJsonObject {
            putJsonObject("context") {
                putJsonObject("client") {
                    put("clientName", "WEB")
                    put("clientVersion", "2.20261201.00.00")
                    put("hl", "en")
                }
            }
            content()
        }
        return read(
            HttpRequest.newBuilder(URI.create("$base/youtubei/v1/$what?prettyPrint=false" + fields?.let { "&fields=" + URLEncoder.encode(it, Charsets.UTF_8) }.orEmpty())).header("Content-Type", "application/json")
                .POST(HttpRequest.BodyPublishers.ofString(body.toString())),
        )
    }

    private fun read(request: HttpRequest.Builder): JsonObject {
        val reply = http.send(request.timeout(Duration.ofSeconds(15)).header("User-Agent", BROWSER).build(), HttpResponse.BodyHandlers.ofString())
        // The page called "Sorry" is how Google refuses connections that have asked too much.
        if (reply.statusCode() == 429 || reply.statusCode() == 403 && "automated queries" in reply.body()) throw RefusedException()
        if (reply.statusCode() != 200) throw IOException("YouTube did not answer (error ${reply.statusCode()}).")
        return Json.parseToJsonElement(reply.body()).jsonObject
    }

    private companion object {
        const val NAMED_SHORTS = 8

        /** Wide enough for a channel's picture on a card, also on sharp screens. */
        const val CARD_PICTURE = 88
        const val CARD_FIELDS = "contents.twoColumnWatchNextResults.results.results.contents(videoPrimaryInfoRenderer.viewCount," +
            "videoSecondaryInfoRenderer.owner.videoOwnerRenderer(thumbnail,avatarStack,badges,navigationEndpoint.browseEndpoint.browseId))"
        const val BROWSER = "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/143.0.0.0 Safari/537.36"
    }
}
