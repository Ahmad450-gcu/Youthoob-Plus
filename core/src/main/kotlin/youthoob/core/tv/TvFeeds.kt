package youthoob.core.tv

import youthoob.core.AccountOwner
import youthoob.core.HomeTopic
import youthoob.core.PlaylistSummary
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull
import youthoob.core.ChannelSummary
import youthoob.core.Feed
import youthoob.core.FeedSource
import youthoob.core.SearchPage
import youthoob.core.SignInException
import youthoob.core.VideoSummary
import java.io.IOException
import java.net.URLDecoder
import java.util.Base64
import java.util.concurrent.CompletableFuture

/** YouTube's own feeds. Uses the account when there is one. */
class TvFeeds(
    private val client: TvClient,
    private val account: GoogleAccount,
    private val log: (String) -> Unit = {},
) : FeedSource {

    override fun load(feed: Feed): SearchPage {
        if (!account.signedIn) {
            if (feed.needsAccount) throw SignInException("Sign in to see this.")
            if (feed == Feed.HOME) return mixedHome()
        }
        if (feed == Feed.HOME) ownHome()?.let { return it }
        val page = page(listOf("browseId" to idOf(feed)), feed.title)
        // New accounts have no home feed yet. Popular videos are better than an empty page.
        return if (feed == Feed.HOME && page.videos.isEmpty()) SearchPage(mixedHome().videos, next = null, page.notice) else page
    }

    /** The rows of the user's Home that are about one subject, and the key for more rows. */
    private class Subjects(val rows: List<JsonObject>, val more: Pair<String, String>?)

    @Volatile
    private var subjects: Subjects? = null

    /**
     * On a TV, Home is a stack of rows. Only the row "Recommended" is what youtube.com shows as Home, and it goes on
     * for as long as one asks. The other rows are each about one subject, often from channels the user does not know.
     */
    private fun ownHome(): SearchPage? {
        val json = withoutAds(request("browseId" to idOf(Feed.HOME))) as JsonObject
        val rows = rowsIn(json)
        val recommended = rows.firstOrNull { rowTitle(it) == RECOMMENDED } ?: return null
        val page = row(recommended, "Home")
        if (page.videos.isEmpty()) return null
        subjects = Subjects(rows, continuationsIn(json, ofRows = false).firstOrNull())
        return page
    }

    override fun homeTopics(): List<HomeTopic> {
        val known = subjects?.takeIf { account.signedIn } ?: return emptyList()
        val rows = known.rows.toMutableList()
        var more = known.more
        for (page in 1..MORE_ROWS) {
            val json = withoutAds(request(more ?: break)) as JsonObject
            rows += rowsIn(json)
            more = continuationsIn(json, ofRows = false).firstOrNull()
        }
        return rows.mapNotNull { row -> topicName(rowTitle(row))?.let { HomeTopic(it) { row(row, it) } } }.distinctBy { it.title }
            .sortedBy { it.title == RECENT }
    }

    private fun row(row: JsonObject, name: String): SearchPage {
        val rest = continuationsIn(row)
        return SearchPage(parseTiles(row), next = if (rest.isEmpty()) null else ({ page(rest.take(1), name) }))
    }

    override fun owner(): AccountOwner? {
        if (!account.signedIn) return null
        val accounts = account.withToken { client.send("account/accounts_list", it) {} }.json.findAll("accountItem").filterIsInstance<JsonObject>().toList()
        val own = accounts.firstOrNull { (it["isSelected"] as? JsonPrimitive)?.contentOrNull == "true" } ?: accounts.firstOrNull() ?: return null
        val picture = (own["accountPhoto"]?.findAll("thumbnails")?.firstOrNull() as? JsonArray)
            ?.filterIsInstance<JsonObject>()?.maxByOrNull { it.number("width") ?: 0 }?.text("url")
        val handle = listOf("channelHandle", "accountByline").firstNotNullOfOrNull { own[it]?.plainText()?.trim()?.takeIf { text -> text.startsWith("@") } }
        return AccountOwner(own["accountName"]?.plainText().orEmpty(), handle, picture?.let { if (it.startsWith("//")) "https:$it" else it })
    }

    override fun subscribedChannels(): List<ChannelSummary> {
        if (!account.signedIn) return emptyList()
        val json = request("browseId" to idOf(Feed.SUBSCRIPTIONS))
        val channels = parseChannelTabs(json)
        if (channels.isEmpty()) log("No list of channels in Subscriptions. It has: ${tabShapes(json)}")
        return channels
    }

    override fun playlists(): List<PlaylistSummary> = request("browseId" to "FEplaylist_aggregation").findAll("tileRenderer").filterIsInstance<JsonObject>()
        .mapNotNull(::parsePlaylist).distinctBy { it.id }.toList()

    override fun ownPlaylist(id: String) = page(listOf("browseId" to "VL$id"), "a playlist")

    /** YouTube has no home feed for signed-out viewers, so this mixes its public topics. */
    private fun mixedHome(): SearchPage {
        val topics = listOf(Feed.MUSIC, Feed.NEWS, Feed.SPORTS, Feed.GAMING, Feed.PODCASTS)
            .map { topic -> CompletableFuture.supplyAsync { runCatching { load(topic).videos } } }
            .map { it.join() }
        if (topics.all { it.isFailure }) throw topics.first().exceptionOrNull()!!
        val lists = topics.map { it.getOrDefault(emptyList()).take(12) }
        val mixed = (0 until 12).flatMap { i -> lists.mapNotNull { it.getOrNull(i) } }
        return SearchPage(mixed.distinctBy { it.id }, next = null)
    }

    /** Loads the first of [waiting], and keeps the rest and any it leads to for later pages. */
    private fun page(waiting: List<Pair<String, String>>, name: String): SearchPage {
        val ads = mutableListOf<String>()
        val json = withoutAds(request(waiting.first()), ads::add) as JsonObject
        if (ads.isNotEmpty()) log("Left out ad entries in $name: ${ads.groupingBy { it }.eachCount()}")
        val videos = parseTiles(json)
        val notice = if (videos.isEmpty()) noticeIn(json) else null
        if (videos.isEmpty()) log("No videos in $name. YouTube says: $notice. It sent: ${kindsIn(json)}")
        val rest = (continuationsIn(json) + waiting.drop(1)).distinct()
        return SearchPage(videos, next = if (rest.isEmpty()) null else ({ page(rest, name) }), notice)
    }

    private fun request(content: Pair<String, String>): JsonObject {
        val reply = account.withToken { client.browse(it, content) }
        if (reply.status != 200) throw IOException("YouTube did not send this feed (error ${reply.status}).")
        return reply.json
    }

    private fun idOf(feed: Feed) = when (feed) {
        Feed.HOME -> "FEwhat_to_watch"
        Feed.SUBSCRIPTIONS -> "FEsubscriptions"
        Feed.HISTORY -> "FEhistory"
        Feed.WATCH_LATER -> "VLWL"
        Feed.LIKED -> "VLLL"
        else -> "FEtopics_" + feed.name.lowercase()
    }
}

private const val RECOMMENDED = "Recommended"
private const val RECENT = "Recently uploaded"

/** How many further pages of rows to look through for subjects. */
private const val MORE_ROWS = 2

private fun rowsIn(page: JsonElement) = page.findAll("shelfRenderer").filterIsInstance<JsonObject>().toList()
private fun rowTitle(row: JsonObject) = (row["headerRenderer"]?.findAll("title")?.firstOrNull() ?: row["title"])?.plainText().orEmpty()

/** The subject of a row called "Sitcoms and more", or null for rows that are not about one. */
internal fun topicName(row: String): String? = if (row == RECENT) row else row.removeSuffix(" and more").takeIf { it != row && it.isNotBlank() }

/** The followed channels are tabs beside the videos in Subscriptions. */
internal fun parseChannelTabs(page: JsonElement): List<ChannelSummary> =
    page.findAll("tabRenderer").filterIsInstance<JsonObject>().mapNotNull { tab ->
        val id = channelIdIn(tab) ?: return@mapNotNull null
        val name = tab.text("title") ?: tab["title"]?.plainText().orEmpty()
        val picture = (tab["thumbnail"]?.findAll("thumbnails")?.firstOrNull() as? JsonArray)
            ?.filterIsInstance<JsonObject>()?.maxByOrNull { it.number("width") ?: 0 }?.text("url")
        if (name.isEmpty()) null else ChannelSummary(id, name, picture?.let { if (it.startsWith("//")) "https:$it" else it })
    }.distinctBy { it.id }.toList()

/** The ID is in the tab's link, either openly or inside its encoded details. */
private fun channelIdIn(tab: JsonObject): String? {
    val link = tab["endpoint"] ?: return null
    val places = listOf("browseId", "params").flatMap { link.findAll(it) }.filterIsInstance<JsonPrimitive>().map { it.content } + listOfNotNull(tab.text("tabIdentifier"))
    return places.firstNotNullOfOrNull { CHANNEL_ID.find(it)?.value }
        ?: places.firstNotNullOfOrNull { place ->
            val plain = runCatching { Base64.getUrlDecoder().decode(URLDecoder.decode(place, "UTF-8").trimEnd('=')) }.getOrNull()
            plain?.let { CHANNEL_ID.find(it.toString(Charsets.ISO_8859_1))?.value }
        }
}

private val CHANNEL_ID = Regex("UC[\\w-]{22}")

/** The names of the fields in each tab, without any of their content. Safe to put in a log. */
private fun tabShapes(page: JsonElement) =
    page.findAll("tabRenderer").filterIsInstance<JsonObject>().map { "${it.keys} ${(it["endpoint"] as? JsonObject)?.keys.orEmpty()}" }.toList()
        .groupingBy { it }.eachCount().toString()

/** Removes promoted entries, which YouTube mixes in with the videos. [onAd] gets the name that gave each one away. */
internal fun withoutAds(element: JsonElement, onAd: (String) -> Unit = {}): JsonElement = when (element) {
    is JsonObject -> JsonObject(
        element.filter { (key, value) ->
            val mark = if (AD.containsMatchIn(key)) key else if (key == "tileRenderer") adMarkIn(value) else null
            mark?.let(onAd)
            mark == null
        }.mapValues { withoutAds(it.value, onAd) },
    )
    is JsonArray -> JsonArray(element.map { withoutAds(it, onAd) })
    else -> element
}

private fun adMarkIn(element: JsonElement): String? = when (element) {
    is JsonObject -> element.keys.firstOrNull(AD::containsMatchIn) ?: element.values.firstNotNullOfOrNull(::adMarkIn)
    is JsonArray -> element.firstNotNullOfOrNull(::adMarkIn)
    else -> null
}

/** Matches names like adSlotRenderer and inFeedAdLayoutRenderer, but not addToPlaylist. */
private val AD = Regex("^ads?[A-Z]|[a-z]Ads?[A-Z]")

private fun parsePlaylist(tile: JsonObject): PlaylistSummary? {
    val id = tile["onSelectCommand"]?.findAll("browseId")?.mapNotNull { (it as? JsonPrimitive)?.contentOrNull }?.firstOrNull { it.startsWith("VL") }
    val details = (tile["metadata"] as? JsonObject)?.get("tileMetadataRenderer") as? JsonObject
    val title = details?.get("title")?.plainText().orEmpty()
    if (id == null || title.isEmpty()) return null
    val facts = tile.findAll("text").map { it.plainText() }.filter { it.isNotEmpty() }.toList()
    val picture = (tile["header"]?.findAll("thumbnails")?.firstOrNull() as? JsonArray)
        ?.filterIsInstance<JsonObject>()?.maxByOrNull { it.number("width") ?: 0 }?.text("url")
    return PlaylistSummary(
        id.removePrefix("VL"), title, videoCount = facts.firstNotNullOfOrNull { Regex("^([\\d,]+)( videos?)?$").find(it) }?.groupValues?.get(1)?.replace(",", "")?.toLongOrNull(),
        thumbnailUrl = picture?.let { if (it.startsWith("//")) "https:$it" else it }, isOwn = true,
    )
}

/** The keys behind "Not interested" and "Don't recommend channel" in the menu of a tile. Both can have the same sign, so the words decide. */
private fun feedbackIn(tile: JsonObject): Pair<String?, String?> {
    val items = tile["onLongPressCommand"]?.findAll("menuServiceItemRenderer")?.filterIsInstance<JsonObject>()?.toList().orEmpty()
    fun key(item: JsonObject?) = item?.findAll("feedbackToken")?.mapNotNull { (it as? JsonPrimitive)?.contentOrNull }?.firstOrNull()
    fun words(item: JsonObject) = item["text"]?.plainText().orEmpty()
    val channel = items.firstOrNull { "recommend" in words(it) && "channel" in words(it) }
    val video = items.firstOrNull { it !== channel && (words(it) == "Not interested" || it.findAll("iconType").any { icon -> (icon as? JsonPrimitive)?.contentOrNull == "NOT_INTERESTED" }) }
    return key(video) to key(channel)
}

/** Finds every video on a page, wherever YouTube has put it. */
internal fun parseTiles(page: JsonElement): List<VideoSummary> =
    page.findAll("tileRenderer").mapNotNull { (it as? JsonObject)?.let(::parseTile) }.distinctBy { it.id }.toList()

private fun parseTile(tile: JsonObject): VideoSummary? {
    val command = tile["onSelectCommand"] ?: return null
    val isShort = command.findAll("reelWatchEndpoint").any()
    val endpoint = command.findAll(if (isShort) "reelWatchEndpoint" else "watchEndpoint").firstOrNull() as? JsonObject
    val id = endpoint?.text("videoId") ?: return null

    // Large tiles at the top of a page describe the video in a different place.
    val details = (tile["metadata"] as? JsonObject)?.get("tileMetadataRenderer") as? JsonObject
        ?: tile.findAll("entityMetadataRenderer").firstOrNull() as? JsonObject ?: return null
    val title = details["title"]?.plainText().orEmpty().ifEmpty { return null }
    val lines = (details["lines"] ?: details["bylines"])?.findAll("lineRenderer").orEmpty()
        .map { line -> line.findAll("lineItemRenderer").mapNotNull { (it as? JsonObject)?.get("text")?.plainText() }.toList() }
        .filter { it.isNotEmpty() }.toList()
    val facts = lines.flatten()
    val count = facts.firstNotNullOfOrNull { COUNT.find(it) }
    // Newer tiles show a small sign in front of the number instead of the word "views".
    val bareCount = facts.drop(1).firstNotNullOfOrNull { BARE_COUNT.find(it) }

    val header = tile["header"]
    val status = header?.findAll("thumbnailOverlayTimeStatusRenderer")?.firstOrNull() as? JsonObject
    val time = status?.get("text")?.plainText().orEmpty()
    val (dismissKey, hideChannelKey) = feedbackIn(tile)
    return VideoSummary(
        id = id,
        // From the "Go to channel" entry in the menu of the tile.
        channelId = tile.findAll("browseId").mapNotNull { (it as? JsonPrimitive)?.contentOrNull }.firstOrNull { it.startsWith("UC") },
        title = title,
        channel = lines.firstOrNull()?.firstOrNull { COUNT.find(it) == null }.orEmpty(),
        durationSeconds = secondsIn(time),
        isLive = status?.text("style") == "LIVE" || count?.groupValues?.get(3) == "watching",
        isShort = isShort,
        thumbnailUrl = "https://i.ytimg.com/vi/$id/hqdefault.jpg".let { fallback ->
            (header?.findAll("thumbnails")?.firstOrNull() as? JsonArray)?.filterIsInstance<JsonObject>()
                ?.maxByOrNull { it.number("width") ?: 0 }?.text("url") ?: fallback
        },
        viewCount = (count ?: bareCount)?.let(::numberOf),
        published = facts.firstOrNull { it.endsWith(" ago") },
        dismissKey = dismissKey,
        hideChannelKey = hideChannelKey,
        watchedPercent = (header?.findAll("thumbnailOverlayResumePlaybackRenderer")?.firstOrNull() as? JsonObject)?.number("percentDurationWatched")?.toInt() ?: 0,
        channelAvatarUrl = (details["bylines"]?.findAll("thumbnails")?.firstOrNull() as? JsonArray)
            ?.filterIsInstance<JsonObject>()?.maxByOrNull { it.number("width") ?: 0 }?.text("url"),
    )
}

private val COUNT = Regex("^([\\d.,]+)([KMB]?) (views?|watching)")
private val BARE_COUNT = Regex("^([\\d.,]+)([KMB]?)$")
private fun numberOf(count: MatchResult) = (count.groupValues[1].replace(",", "").toDouble() * unit(count.groupValues[2])).toLong()

/** The number in text such as "1.2M views". */
internal fun countIn(text: String): Long? = COUNT.find(text)?.let(::numberOf)

/** The seconds in a length such as 1:02:03, or 0 for any other text. */
internal fun secondsIn(length: String): Long = if (TIME.matches(length)) length.split(':').fold(0L) { total, part -> total * 60 + part.toLong() } else 0

private val TIME = Regex("\\d+(:\\d\\d){1,2}")

private fun unit(letter: String) = when (letter) {
    "K" -> 1e3
    "M" -> 1e6
    "B" -> 1e9
    else -> 1.0
}

/** Keys for the following pages: first the ones for the whole page, then the ones for a single row in it. */
internal fun continuationsIn(page: JsonElement, ofRows: Boolean = true): List<Pair<String, String>> {
    val whole = mutableListOf<String>()
    val rows = mutableListOf<String>()
    fun walk(element: JsonElement, inRow: Boolean) {
        when (element) {
            is JsonObject -> element.forEach { (key, value) ->
                if (key == "nextContinuationData") {
                    (value as? JsonObject)?.text("continuation")?.let { (if (inRow) rows else whole) += it }
                } else if (key != "tileRenderer") {
                    walk(value, inRow || key == "shelfRenderer")
                }
            }
            is JsonArray -> element.forEach { walk(it, inRow) }
            else -> Unit
        }
    }
    walk(page, false)
    return (if (ofRows) whole + rows else whole).map { "continuation" to it }
}

/** The message on a page without videos, such as an invitation to watch something first. */
private fun noticeIn(page: JsonElement): String? {
    val card = (page.findAll("feedNudgeRenderer") + page.findAll("genericPromoRenderer")).firstOrNull() as? JsonObject
    return listOfNotNull(card?.get("title"), card?.get("subtitle") ?: card?.get("bodyText"))
        .map { it.plainText() }.filter { it.isNotBlank() }.joinToString(". ").ifEmpty { null }
}

/** The names of the parts in a page, without any of its content. Safe to put in a log. */
private fun kindsIn(page: JsonElement): String {
    val kinds = sortedSetOf<String>()
    fun walk(element: JsonElement) {
        when (element) {
            is JsonObject -> element.forEach { (key, value) ->
                if (key.endsWith("Renderer")) kinds += key
                walk(value)
            }
            is JsonArray -> element.forEach(::walk)
            else -> Unit
        }
    }
    walk(page)
    return kinds.joinToString()
}

internal fun JsonElement.findAll(name: String): Sequence<JsonElement> = sequence {
    when (this@findAll) {
        is JsonObject -> for ((key, value) in this@findAll) if (key == name) yield(value) else yieldAll(value.findAll(name))
        is JsonArray -> for (value in this@findAll) yieldAll(value.findAll(name))
        else -> Unit
    }
}

/** YouTube sends text either whole or in pieces. */
internal fun JsonElement.plainText(): String {
    val text = this as? JsonObject ?: return ""
    return text.text("simpleText")
        ?: (text["runs"] as? JsonArray)?.joinToString("") { (it as? JsonObject)?.text("text").orEmpty() }.orEmpty()
}
