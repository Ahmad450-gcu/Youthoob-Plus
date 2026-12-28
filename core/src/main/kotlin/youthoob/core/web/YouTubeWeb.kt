package youthoob.core.web

import youthoob.core.RefusedException
import youthoob.core.Channel
import youthoob.core.ChannelAbout
import youthoob.core.ChannelLink
import youthoob.core.ChannelMark
import youthoob.core.ChannelSummary
import youthoob.core.ChannelTab
import youthoob.core.Filter
import youthoob.core.FilterGroup
import youthoob.core.PlaylistSummary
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
import youthoob.core.tv.text
import java.io.IOException
import java.net.URLEncoder
import java.util.concurrent.CompletableFuture
import youthoob.core.net.Web
import youthoob.core.net.WebRequest

/** The parts of YouTube's website that the extractor does not cover. Never signed in. */
class YouTubeWeb internal constructor(private val base: String) {
    constructor() : this("https://www.youtube.com")

    private val http = Web.client(followRedirects = true)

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

    /** The ID behind a channel's [handle], such as "@name". */
    fun channelIdOf(handle: String): String? =
        ask("navigation/resolve_url") { put("url", "https://www.youtube.com/$handle") }.findAll("browseId").firstText()?.takeIf { it.startsWith("UC") }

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
        val named = videos.take(NAMED_SHORTS).map { CompletableFuture.supplyAsync({ named(it) }) { task -> Thread(task).start() } }.map { it.join() }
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
        val link = URLEncoder.encode("https://www.youtube.com/shorts/${video.id}", "UTF-8")
        val about = read("$base/oembed?format=json&url=$link")
        video.copy(title = about.text("title").orEmpty(), channel = about.text("author_name").orEmpty())
    }.getOrDefault(video)

    /** Searches, with one of the website's own filters if there is a [filter]. */
    fun search(query: String, filter: String?): SearchPage {
        val reply = ask("search") {
            put("query", query)
            filter?.let { put("params", it) }
        }
        return mixedPage(reply, "search", filtersIn(reply))
    }

    private fun filtersIn(reply: JsonObject) = reply.findAll("searchFilterGroupRenderer").filterIsInstance<JsonObject>().map { group ->
        FilterGroup(group["title"]?.plainText().orEmpty(), group.findAll("searchFilterRenderer").filterIsInstance<JsonObject>().map {
            Filter(it["label"]?.plainText().orEmpty(), it["navigationEndpoint"]?.findAll("params")?.firstText(), it.text("status") == "FILTER_STATUS_SELECTED")
        }.toList())
    }.toList()

    private fun mixedPage(reply: JsonElement, what: String, filters: List<FilterGroup> = emptyList()): SearchPage {
        val entries = WebRows.entries(reply)
        val next = WebRows.nextKey(reply)
        return SearchPage(entries.filterIsInstance<VideoSummary>(), next?.let { { mixedPage(ask(what) { put("continuation", it) }, what) } }, entries = entries, filters = filters)
    }

    /** Pages that hold only one kind of thing, which the app shows as a grid. */
    private fun gridPage(reply: JsonElement, channel: ChannelSummary?): SearchPage {
        val entries = WebRows.entries(reply)
        val next = WebRows.nextKey(reply)
        return SearchPage(
            // YouTube leaves the channel out on its own page, and the app shows no more either.
            entries.filterIsInstance<VideoSummary>().map { it.copy(channelId = it.channelId ?: channel?.id) }, next?.let { { gridPage(ask("browse") { put("continuation", it) }, channel) } },
            playlists = entries.filterIsInstance<PlaylistSummary>(),
        )
    }

    fun channel(channelId: String): Channel {
        val reply = ask("browse") { put("browseId", channelId) }
        val header = reply["header"]?.findAll("pageHeaderViewModel")?.firstOrNull() as? JsonObject ?: throw IOException("YouTube did not send this channel.")
        val facts = header["metadata"]?.findAll("metadataParts").orEmpty().flatMap { it.findAll("content") }.mapNotNull { (it as? JsonPrimitive)?.content }.toList()
        val mark = WebRows.markIn(header["title"])
        val summary = ChannelSummary(
            channelId, WebRows.content(header["title"]?.findAll("text")?.firstOrNull()), WebRows.sourceIn(header["image"]),
            facts.firstOrNull { "subscriber" in it }?.let(WebRows::amountIn), WebRows.content(header["description"]?.findAll("description")?.firstOrNull()),
            handle = facts.firstOrNull { it.startsWith("@") }, mark = mark,
        )
        val attribution = header["attribution"]?.findAll("attributionViewModel")?.firstOrNull() as? JsonObject
        val address = WebRows.content(attribution?.get("text")).trim()
        val aboutKey = header.findAll("token").firstText()
        val tabs = (reply.findAll("tabRenderer") + reply.findAll("expandableTabRenderer")).filterIsInstance<JsonObject>().toList()
        fun codeOf(title: String) = tabs.firstOrNull { it.text("title") == title }?.get("endpoint")?.findAll("params")?.firstText()
        val loaders = tabs.mapNotNull { tab ->
            val kind = ChannelTab.entries.firstOrNull { it.title == tab.text("title") } ?: return@mapNotNull null
            val code = codeOf(kind.title) ?: return@mapNotNull null
            // This page came with the first tab open.
            val open = tab["content"]?.takeIf { tab.text("selected") == "true" }
            kind to { tabPage(open ?: ask("browse") { put("browseId", channelId); put("params", code) }.openTab(), kind, summary) }
        }.toMap()
        val searchCode = codeOf("Search")
        return Channel(
            summary, WebRows.sourceIn(header["banner"]), mark != ChannelMark.NONE, loaders,
            videoCount = facts.firstOrNull { it.endsWith("videos") || it.endsWith("video") }?.let(WebRows::amountIn),
            link = attribution?.findAll("url")?.firstText()?.let { ChannelLink("", address, WebRows.target(it)) },
            moreLinks = WebRows.content(attribution?.get("suffix")).trim().ifEmpty { null },
            about = aboutKey?.let { { about(it) } },
            sorted = { tab, code -> tabPage(ask("browse") { put("browseId", channelId); put("params", code) }.openTab(), tab, summary) },
            search = searchCode?.let { code -> { query -> mixedPage(ask("browse") { put("browseId", channelId); put("params", code); put("query", query) }.openTab("expandableTabRenderer"), "browse") } },
        )
    }

    /** The part of the page below the tabs. */
    private fun JsonObject.openTab(name: String = "tabRenderer"): JsonElement =
        findAll(name).filterIsInstance<JsonObject>().firstOrNull { it["content"] != null }?.get("content") ?: this

    private fun tabPage(content: JsonElement, tab: ChannelTab, channel: ChannelSummary) =
        if (tab == ChannelTab.HOME || tab == ChannelTab.POSTS) mixedPage(content, "browse") else gridPage(content, channel).let { SearchPage(it.videos, it.next, playlists = it.playlists, filters = ordersIn(content)) }

    /** The ways to sort the playlists of a channel. */
    private fun ordersIn(content: JsonElement) = content.findAll("sortFilterSubMenuRenderer").filterIsInstance<JsonObject>().take(1).map { menu ->
        FilterGroup(menu.text("title").orEmpty(), (menu["subMenuItems"] as? JsonArray).orEmpty().filterIsInstance<JsonObject>().map {
            Filter(it.text("title").orEmpty(), it.findAll("params").firstText(), it.text("selected") == "true")
        })
    }.toList()

    private fun about(key: String): ChannelAbout {
        val about = ask("browse") { put("continuation", key) }.findAll("aboutChannelViewModel").firstOrNull() as? JsonObject ?: throw IOException("YouTube did not send more about this channel.")
        return ChannelAbout(
            about.text("description").orEmpty(),
            about.findAll("channelExternalLinkViewModel").filterIsInstance<JsonObject>().mapNotNull { link ->
                val address = WebRows.content(link["link"])
                ChannelLink(WebRows.content(link["title"]), address, link.findAll("url").firstText()?.let(WebRows::target) ?: "https://$address", WebRows.sourceIn(link["favicon"], 48))
            }.toList(),
            about.text("displayCanonicalChannelUrl"), about.text("country"), WebRows.content(about["joinedDateText"]).ifEmpty { null },
            about.text("subscriberCountText"), about.text("videoCountText"), about.text("viewCountText"),
        )
    }

    fun channelVideos(channelId: String, order: VideoOrder, tab: ChannelTab): SearchPage {
        val channel = ChannelSummary(channelId, "")
        val page = ask("browse") {
            put("browseId", channelId)
            put("params", when (tab) {
                ChannelTab.SHORTS -> "EgZzaG9ydHPyBgUKA5oBAA%3D%3D"
                ChannelTab.LIVE -> "EgdzdHJlYW1z8gYECgJ6AA%3D%3D"
                else -> "EgZ2aWRlb3PyBgQKAjoA"
            })
        }
        val latest = gridPage(page.openTab(), channel)
        if (order == VideoOrder.LATEST) return latest
        val key = page.findAll("chipViewModel").filterIsInstance<JsonObject>().firstOrNull { it.text("text") == order.title }?.findAll("token")?.firstText()
        return if (key != null) gridPage(ask("browse") { put("continuation", key) }, channel) else sorted(latest, order)
    }

    /** YouTube offers no order on channels with few videos. All of them are loaded then, and sorted here. */
    private fun sorted(latest: SearchPage, order: VideoOrder): SearchPage {
        val all = latest.videos.toMutableList()
        var next = latest.next
        var pages = 1
        while (next != null && pages++ < SORTED_PAGES) next().let { all += it.videos; next = it.next }
        if (next != null && order == VideoOrder.OLDEST) throw IOException("YouTube can't sort these videos right now. Try again later.")
        val videos = all.distinctBy { it.id }
        return SearchPage(if (order == VideoOrder.OLDEST) videos.reversed() else videos.sortedByDescending { it.viewCount ?: 0 }, null)
    }

    fun playlist(playlistId: String): SearchPage {
        val reply = ask("browse") { put("browseId", "VL$playlistId") }
        val header = reply["header"]?.findAll("pageHeaderViewModel")?.firstOrNull() as? JsonObject
        val page = gridPage(reply["contents"] ?: reply, null)
        if (page.videos.isEmpty()) throw IOException("YouTube did not send this playlist.")
        // The heading leaves the views out, and an older part of the reply still has them.
        val facts = (header?.findAll("content").orEmpty() + reply["sidebar"]?.findAll("stats").orEmpty().flatMap { (it as? JsonArray).orEmpty().asSequence().map { fact -> JsonPrimitive(fact.plainText()) } })
            .mapNotNull { (it as? JsonPrimitive)?.content }.toList()
        val owner = header?.get("metadata")
        val about = PlaylistSummary(
            playlistId, WebRows.content(header?.get("title")?.findAll("text")?.firstOrNull()),
            channel = facts.firstOrNull { it.startsWith("by ") }?.removePrefix("by ").orEmpty(),
            videoCount = facts.firstOrNull { it.endsWith(" videos") || it.endsWith(" video") }?.let(WebRows::amountIn),
            thumbnailUrl = WebRows.sourceIn(header?.get("heroImage")),
            isAlbum = playlistId.startsWith("OLAK"),
            color = header?.findAll("darkThemeBackgroundColor")?.firstText(numbers = true)?.toLongOrNull()?.and(0xFFFFFF)?.toInt(),
            channelId = owner?.findAll("browseId")?.firstText(), channelAvatarUrl = WebRows.sourceIn(owner),
            views = facts.firstOrNull { it.endsWith(" views") }?.let(WebRows::amountIn),
            description = WebRows.content(header?.get("description")?.findAll("description")?.firstOrNull()),
        )
        return SearchPage(page.videos, page.next, playlist = about)
    }

    /** The key for the newest comments first, or null when YouTube offers no choice. */
    fun newestComments(videoId: String): String? {
        val page = ask("next") { put("videoId", videoId) }
        fun newestIn(reply: JsonObject) = ((reply.findAll("sortFilterSubMenuRenderer").firstOrNull() as? JsonObject)?.get("subMenuItems") as? JsonArray)?.getOrNull(1)?.findAll("token")?.firstText()
        newestIn(page)?.let { return it }
        // Sometimes the choice only comes with the comments themselves.
        val comments = page.findAll("itemSectionRenderer").filterIsInstance<JsonObject>().firstOrNull { it.text("sectionIdentifier") == "comment-item-section" }?.findAll("token")?.firstText() ?: return null
        return newestIn(ask("next") { put("continuation", comments) })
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
            avatarUrl = WebRows.pictureIn(message["authorPhoto"]),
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

    private fun Sequence<JsonElement>.firstText(numbers: Boolean = false) = filterIsInstance<JsonPrimitive>().firstOrNull { it.isString || numbers }?.content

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
        val only = fields?.let { "&fields=" + URLEncoder.encode(it, "UTF-8") }.orEmpty()
        return read("$base/youtubei/v1/$what?prettyPrint=false$only", body)
    }

    private fun read(url: String, body: JsonObject? = null): JsonObject {
        val headers = listOfNotNull("User-Agent" to BROWSER, body?.let { "Content-Type" to "application/json" })
        val reply = http.send(WebRequest(url, headers, body?.toString()?.toByteArray(), timeoutSeconds = 15))
        // The page called "Sorry" is how Google refuses connections that have asked too much.
        if (reply.status == 429 || reply.status == 403 && "automated queries" in reply.text) throw RefusedException()
        if (reply.status != 200) throw IOException("YouTube did not answer (error ${reply.status}).")
        return Json.parseToJsonElement(reply.text).jsonObject
    }

    private companion object {
        const val NAMED_SHORTS = 8

        /** About 300 videos. */
        const val SORTED_PAGES = 10

        /** Wide enough for a channel's picture on a card, also on sharp screens. */
        const val CARD_PICTURE = 88
        const val CARD_FIELDS = "contents.twoColumnWatchNextResults.results.results.contents(videoPrimaryInfoRenderer.viewCount," +
            "videoSecondaryInfoRenderer.owner.videoOwnerRenderer(thumbnail,avatarStack,badges,navigationEndpoint.browseEndpoint.browseId))"
        const val BROWSER = "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/143.0.0.0 Safari/537.36"
    }
}
