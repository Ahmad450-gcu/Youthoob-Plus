package youthoob.core.web

import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import youthoob.core.ChannelMark
import youthoob.core.ChannelSummary
import youthoob.core.ChannelTab
import youthoob.core.Entry
import youthoob.core.PlaylistSummary
import youthoob.core.Post
import youthoob.core.Shelf
import youthoob.core.Trailer
import youthoob.core.VideoSummary
import youthoob.core.tv.findAll
import youthoob.core.tv.number
import youthoob.core.tv.plainText
import youthoob.core.tv.secondsIn
import youthoob.core.tv.text
import java.net.URI
import java.net.URLDecoder

/** Turns what the website puts in its lists into the app's own things. What it does not know, such as advertising, it leaves out. */
internal object WebRows {
    /** Everything on a page from top to bottom. */
    fun entries(page: JsonElement): List<Entry> = buildList { collect(page) }.distinctBy { it.key }

    /** What to ask for to get the rest of a page. Rows and links can have one of their own, which is about something else. */
    fun nextKey(page: JsonElement): String? = when (page) {
        is JsonArray -> page.firstNotNullOfOrNull(::nextKey)
        is JsonObject -> page.entries.firstNotNullOfOrNull { (name, value) ->
            when {
                name == "continuationItemRenderer" || name == "continuationItemViewModel" -> value.firstText("token")
                name in READERS || name in SKIPPED || name.endsWith("ndpoint") -> null
                else -> nextKey(value)
            }
        }
        else -> null
    }

    private fun MutableList<Entry>.collect(element: JsonElement) {
        when (element) {
            is JsonArray -> element.forEach { collect(it) }
            is JsonObject -> for ((name, value) in element) {
                val read = READERS[name]
                if (read != null) (value as? JsonObject)?.let(read)?.let(::add) else if (name !in SKIPPED) collect(value)
            }
            else -> Unit
        }
    }

    private val READERS: Map<String, (JsonObject) -> Entry?> = mapOf(
        "lockupViewModel" to ::lockup, "shortsLockupViewModel" to ::short, "videoRenderer" to ::video, "gridVideoRenderer" to ::video, "playlistVideoRenderer" to ::video,
        "playlistRenderer" to ::playlist, "gridPlaylistRenderer" to ::playlist, "channelRenderer" to ::channel, "gridChannelRenderer" to ::channel,
        "shelfRenderer" to ::shelf, "richShelfRenderer" to ::shelf, "reelShelfRenderer" to ::shelf, "gridShelfViewModel" to ::shelf,
        "backstagePostRenderer" to ::post, "postRenderer" to ::post, "channelVideoPlayerRenderer" to ::trailer,
    )
    private val SKIPPED = setOf("adSlotRenderer", "header", "menu", "chipCloudRenderer", "secondaryContents", "responseContext", "topbar", "frameworkUpdates")

    /** Marks the keys that only the website's own sign-in can use. */
    const val OWN_KEY = "website:"

    /** The key behind the entry of a menu that starts with one of [names]. Only signed-in pages have them. */
    private fun keyOf(menu: JsonElement?, vararg names: String): String? =
        (menu.all("listItemViewModel") + menu.all("menuServiceItemRenderer")).filterIsInstance<JsonObject>().firstOrNull { entry ->
            val text = (content(entry["title"]).ifEmpty { entry["text"]?.plainText().orEmpty() }).replace('\u2019', '\'')
            names.any { text.startsWith(it) }
        }?.firstText("feedbackToken")?.let { OWN_KEY + it }

    /** The text of the website's newer parts. */
    fun content(element: JsonElement?): String = (element as? JsonObject)?.text("content").orEmpty()

    fun markIn(element: JsonElement?): ChannelMark {
        val names = (element?.findAll("imageName").orEmpty() + element?.findAll("iconType").orEmpty()).filterIsInstance<JsonPrimitive>().map { it.content }.toList()
        return when {
            names.any { it == "AUDIO_BADGE" || it == "OFFICIAL_ARTIST_BADGE" } -> ChannelMark.ARTIST
            names.any { it.startsWith("CHECK_CIRCLE") } -> ChannelMark.VERIFIED
            else -> ChannelMark.NONE
        }
    }

    /** The smallest picture that is at least [width] wide, or the largest there is. */
    fun sourceIn(element: JsonElement?, width: Int = Int.MAX_VALUE) = largest(element, "sources", width)
    fun pictureIn(element: JsonElement?) = largest(element, "thumbnails", Int.MAX_VALUE)

    private fun largest(element: JsonElement?, name: String, enough: Int): String? {
        val all = (element?.findAll(name)?.firstOrNull() as? JsonArray).orEmpty().filterIsInstance<JsonObject>().filter { it.text("url") != null }.sortedBy { it.number("width") ?: 0 }
        val url = (all.firstOrNull { (it.number("width") ?: 0) >= enough } ?: all.lastOrNull())?.text("url") ?: return null
        return if (url.startsWith("//")) "https:$url" else url
    }

    /** Where a link leads, without the detour through YouTube's own counter. */
    fun target(url: String): String = runCatching {
        val query = URI(url).takeIf { it.path == "/redirect" }?.rawQuery ?: return url
        URLDecoder.decode(query.split('&').first { it.startsWith("q=") }.drop(2), "UTF-8")
    }.getOrDefault(url)

    /** The number that a text such as "34.2K subscribers" or "9 songs" starts with. */
    fun amountIn(text: String): Long? {
        val (number, unit) = AMOUNT.find(text)?.destructured ?: return null
        val size = when (unit) { "K" -> 1e3; "M" -> 1e6; "B" -> 1e9; else -> 1.0 }
        return number.replace(",", "").toDoubleOrNull()?.let { Math.round(it * size) }
    }

    private val AMOUNT = Regex("^([\\d.,]+) ?([KMB]?)(?=\\s|$)")

    private fun JsonElement?.all(name: String): Sequence<JsonElement> = this?.findAll(name) ?: emptySequence()
    private fun JsonElement?.firstText(name: String) = all(name).filterIsInstance<JsonPrimitive>().firstOrNull { it.isString }?.content

    private fun lockup(item: JsonObject): Entry? {
        val about = item["metadata"].all("lockupMetadataViewModel").firstOrNull() as? JsonObject
        val rows = about.all("metadataRows").filterIsInstance<JsonArray>().firstOrNull().orEmpty()
        val parts = rows.flatMap { row -> row.all("metadataParts").filterIsInstance<JsonArray>().flatMap { it.asSequence() }.filterIsInstance<JsonObject>() }
        val facts = parts.mapNotNull { content(it["text"]).ifEmpty { null } }
        // The channel is a link, and what everyone gets to see is not.
        val owner = parts.firstOrNull { it.firstText("browseId")?.startsWith("UC") == true }
        // Videos by two channels together name both, without a link. Only lists that show the channel's picture tell it at all.
        val picture = item["metadata"].all("decoratedAvatarViewModel").firstOrNull() ?: item["metadata"].all("avatarStackViewModel").firstOrNull()
        val ownerName = content(owner?.get("text")).ifEmpty { if (picture == null) "" else facts.firstOrNull().orEmpty() }
        val badges = item["contentImage"].all("thumbnailBadgeViewModel").filterIsInstance<JsonObject>().toList()
        val texts = badges.mapNotNull { it.text("text") }
        val isMusic = badges.any { it.firstText("imageName") == "MUSIC" }
        val id = item.text("contentId") ?: return null
        val title = content(about?.get("title")).ifEmpty { return null }
        val type = item.text("contentType").orEmpty().removePrefix("LOCKUP_CONTENT_TYPE_")
        if (type != "VIDEO") {
            if (type !in setOf("PLAYLIST", "ALBUM", "PODCAST", "SHOW", "COURSE")) return null
            return PlaylistSummary(
                id, title, channel = facts.filter { it != "View full playlist" && !it.startsWith("Updated") }.distinct().joinToString("  "),
                videoCount = texts.firstNotNullOfOrNull(::amountIn), thumbnailUrl = sourceIn(item["contentImage"].all("primaryThumbnail").firstOrNull() ?: item["contentImage"]),
                isAlbum = type == "ALBUM", color = (item["contentImage"].all("stackColor").firstOrNull() as? JsonObject)?.number("darkTheme"),
            )
        }
        val count = facts.firstOrNull { it.endsWith("views") || it.endsWith("view") || it.endsWith("watching") }
        return VideoSummary(
            id = id, title = title, channel = ownerName,
            durationSeconds = texts.firstNotNullOfOrNull { secondsIn(it).takeIf { seconds -> seconds > 0 } } ?: 0,
            isLive = "LIVE" in texts, isShort = false, thumbnailUrl = sourceIn(item["contentImage"]),
            viewCount = count?.let(::amountIn), published = facts.firstOrNull { it.endsWith("ago") },
            channelAvatarUrl = sourceIn(picture), channelId = owner.firstText("browseId") ?: picture?.let { item["metadata"].all("browseId").filterIsInstance<JsonPrimitive>().firstOrNull { id -> id.content.startsWith("UC") }?.content },
            verified = markIn(owner) != ChannelMark.NONE, isArtist = markIn(owner) == ChannelMark.ARTIST, isMusic = isMusic,
            watchedPercent = (item["contentImage"].all("thumbnailOverlayProgressBarViewModel").firstOrNull() as? JsonObject)?.number("startPercent") ?: 0,
            dismissKey = keyOf(about?.get("menuButton"), "Not interested"), hideChannelKey = keyOf(about?.get("menuButton"), "Don't recommend"),
        )
    }

    private fun video(item: JsonObject): VideoSummary? {
        val length = (item["lengthText"] ?: item["thumbnailOverlays"].all("thumbnailOverlayTimeStatusRenderer").firstOrNull()?.let { (it as? JsonObject)?.get("text") })?.plainText().orEmpty()
        val count = (item["viewCountText"] ?: item["shortViewCountText"])?.plainText().orEmpty()
        val owner = item["ownerText"] ?: item["shortBylineText"]
        return VideoSummary(
            id = item.text("videoId") ?: return null,
            title = item["title"]?.plainText().orEmpty().ifEmpty { return null },
            channel = owner?.plainText().orEmpty(),
            durationSeconds = secondsIn(length),
            isLive = count.endsWith("watching"),
            isShort = item["navigationEndpoint"].all("reelWatchEndpoint").any(),
            thumbnailUrl = pictureIn(item["thumbnail"]),
            viewCount = amountIn(count),
            published = item["publishedTimeText"]?.plainText()?.ifEmpty { null },
            channelAvatarUrl = pictureIn(item["channelThumbnailSupportedRenderers"] ?: item["avatar"]) ?: sourceIn(item["avatar"]),
            snippet = (item["detailedMetadataSnippets"].all("snippetText").firstOrNull() ?: item["descriptionSnippet"])?.plainText(),
            channelId = owner.firstText("browseId"),
            verified = markIn(item["ownerBadges"]) != ChannelMark.NONE,
            isArtist = markIn(item["ownerBadges"]) == ChannelMark.ARTIST,
            isMusic = item["thumbnailOverlays"].all("iconType").any { (it as? JsonPrimitive)?.content == "MUSIC" },
            labels = item["badges"].all("metadataBadgeRenderer").mapNotNull { (it as? JsonObject)?.text("label") }.toList(),
            watchedPercent = (item["thumbnailOverlays"].all("thumbnailOverlayResumePlaybackRenderer").firstOrNull() as? JsonObject)?.number("percentDurationWatched") ?: 0,
            dismissKey = keyOf(item["menu"], "Not interested"), hideChannelKey = keyOf(item["menu"], "Don't recommend"),
        )
    }

    private fun short(item: JsonObject): VideoSummary? {
        val id = (item.findAll("reelWatchEndpoint").firstOrNull() as? JsonObject)?.text("videoId") ?: return null
        val about = item["overlayMetadata"] as? JsonObject
        return VideoSummary(
            id, content(about?.get("primaryText")), "", 0, isLive = false, isShort = true, thumbnailUrl = "https://i.ytimg.com/vi/$id/oardefault.jpg",
            viewCount = amountIn(content(about?.get("secondaryText")).ifEmpty { content(about?.get("secondRow").all("text").firstOrNull()) }),
        )
    }

    private fun playlist(item: JsonObject): PlaylistSummary? {
        val color = item["thumbnailRenderer"].all("darkColorPalette").firstOrNull() as? JsonObject
        val overlay = item["thumbnailOverlays"].all("thumbnailOverlayBottomPanelRenderer").firstOrNull() as? JsonObject
        return PlaylistSummary(
            item.text("playlistId") ?: return null, item["title"]?.plainText().orEmpty(),
            (item["shortBylineText"] ?: item["longBylineText"])?.plainText().orEmpty(),
            (item.text("videoCount") ?: item["videoCountText"]?.plainText())?.let(::amountIn), pictureIn(item["thumbnailRenderer"] ?: item["thumbnail"]),
            isAlbum = overlay.firstText("iconType") == "MUSIC", color = color?.number("iconInactiveColor"),
        )
    }

    private fun channel(item: JsonObject): ChannelSummary? {
        // The website keeps the handle where the number of subscribers used to be.
        val facts = listOfNotNull(item["subscriberCountText"]?.plainText(), item["videoCountText"]?.plainText())
        return ChannelSummary(
            item.text("channelId") ?: return null, item["title"]?.plainText().orEmpty(), pictureIn(item["thumbnail"]),
            facts.firstOrNull { "subscriber" in it }?.let(::amountIn), item["descriptionSnippet"]?.plainText().orEmpty(),
            handle = facts.firstOrNull { it.startsWith("@") }, mark = markIn(item["ownerBadges"]),
        )
    }

    private fun shelf(item: JsonObject): Shelf? {
        val header = item["header"].all("sectionHeaderViewModel").firstOrNull() as? JsonObject
        val title = item["title"]?.plainText()?.ifEmpty { null } ?: content(header?.get("headline")).ifEmpty { "Shorts" }
        val inside = buildList { collect(item["content"] ?: item["contents"] ?: item["items"] ?: return null) }.distinctBy { it.key }
        val link = (item["endpoint"] ?: item["title"]).firstText("browseId")
        val address = (item["endpoint"] ?: item["title"]).all("webCommandMetadata").firstOrNull().firstText("url").orEmpty()
        return Shelf(
            title, inside.ifEmpty { return null }, pictureIn(item["thumbnail"]),
            playlist = link?.takeIf { it.startsWith("VL") }?.let { PlaylistSummary(it.drop(2), title) },
            tab = ChannelTab.entries.firstOrNull { address.substringBefore('?').endsWith("/" + it.name.lowercase()) },
            canPlayAll = item["playAllButton"] != null,
        )
    }

    private fun post(item: JsonObject): Post {
        val attachment = item["backstageAttachment"]
        val buttons = item["actionButtons"].all("replyButton").firstOrNull()
        return Post(
            item.text("postId").orEmpty(),
            ChannelSummary((item["authorEndpoint"] ?: item["authorText"]).firstText("browseId").orEmpty(), item["authorText"]?.plainText().orEmpty(), pictureIn(item["authorThumbnail"])),
            item["publishedTimeText"]?.plainText(), item["contentText"]?.plainText().orEmpty(),
            pictures = attachment.all("backstageImageRenderer").mapNotNull(::pictureIn).toList(),
            video = (attachment.all("videoRenderer").firstOrNull() as? JsonObject)?.let(::video),
            choices = attachment.all("choices").filterIsInstance<JsonArray>().flatMap { it.asSequence() }.mapNotNull { (it as? JsonObject)?.get("text")?.plainText()?.ifEmpty { null } }.toList(),
            likes = item["voteCount"]?.plainText()?.ifEmpty { null }, comments = (buttons.all("text").firstOrNull())?.plainText()?.ifEmpty { null },
        )
    }

    private fun trailer(item: JsonObject): Trailer? {
        val id = item.text("videoId") ?: return null
        val video = VideoSummary(
            id, item["title"]?.plainText().orEmpty(), "", 0, isLive = false, isShort = false, thumbnailUrl = "https://i.ytimg.com/vi/$id/hqdefault.jpg",
            viewCount = item["viewCountText"]?.plainText()?.let(::amountIn), published = item["publishedTimeText"]?.plainText(),
        )
        return Trailer(video, item["description"]?.plainText().orEmpty())
    }
}
