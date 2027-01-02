package youthoob.core.newpipe

import youthoob.core.Chapter
import youthoob.core.Storyboard
import youthoob.core.VideoOrder
import youthoob.core.web.YouTubeWeb
import java.io.File
import java.io.IOException
import org.schabi.newpipe.extractor.Image
import org.schabi.newpipe.extractor.InfoItem
import org.schabi.newpipe.extractor.ListExtractor.InfoItemsPage
import org.schabi.newpipe.extractor.NewPipe
import org.schabi.newpipe.extractor.Page
import org.schabi.newpipe.extractor.ServiceList.YouTube
import org.schabi.newpipe.extractor.channel.ChannelInfo
import org.schabi.newpipe.extractor.channel.ChannelInfoItem
import org.schabi.newpipe.extractor.channel.tabs.ChannelTabInfo
import org.schabi.newpipe.extractor.channel.tabs.ChannelTabs
import org.schabi.newpipe.extractor.comments.CommentsInfo
import org.schabi.newpipe.extractor.comments.CommentsInfoItem
import org.schabi.newpipe.extractor.exceptions.AccountTerminatedException
import org.schabi.newpipe.extractor.exceptions.ContentNotAvailableException
import org.schabi.newpipe.extractor.exceptions.PaidContentException
import org.schabi.newpipe.extractor.exceptions.PrivateContentException
import org.schabi.newpipe.extractor.exceptions.ReCaptchaException
import org.schabi.newpipe.extractor.exceptions.SignInConfirmNotBotException
import org.schabi.newpipe.extractor.linkhandler.SearchQueryHandler
import org.schabi.newpipe.extractor.localization.ContentCountry
import org.schabi.newpipe.extractor.localization.Localization
import org.schabi.newpipe.extractor.playlist.PlaylistInfo
import org.schabi.newpipe.extractor.playlist.PlaylistInfoItem
import org.schabi.newpipe.extractor.search.SearchInfo
import org.schabi.newpipe.extractor.stream.AudioStream
import org.schabi.newpipe.extractor.stream.AudioTrackType
import org.schabi.newpipe.extractor.stream.DeliveryMethod
import org.schabi.newpipe.extractor.stream.Description
import org.schabi.newpipe.extractor.stream.Stream
import org.schabi.newpipe.extractor.stream.StreamInfo
import org.schabi.newpipe.extractor.stream.StreamInfoItem
import org.schabi.newpipe.extractor.stream.StreamType
import org.schabi.newpipe.extractor.stream.VideoStream
import youthoob.core.AudioTrack
import youthoob.core.Channel
import youthoob.core.ChannelSummary
import youthoob.core.ChannelTab
import youthoob.core.Comment
import youthoob.core.CommentPage
import youthoob.core.PlaylistSummary
import youthoob.core.RefusedException
import youthoob.core.SearchKind
import youthoob.core.SearchPage
import youthoob.core.Subtitles
import youthoob.core.VideoDetails
import youthoob.core.VideoGoneException
import youthoob.core.VideoPage
import youthoob.core.VideoSource
import youthoob.core.VideoSummary
import youthoob.core.VideoTrack
import youthoob.core.isRefusal

/** Turns codes such as &amp; and &#39; back into the characters they stand for. */
internal fun decodeEntities(html: String): String = Regex("&(?:#(\\d+)|#[xX]([0-9a-fA-F]+)|(\\w+));").replace(html) { match ->
    val (decimal, hex, name) = match.destructured
    val code = decimal.toIntOrNull() ?: hex.toIntOrNull(16)
    when {
        code != null && Character.isValidCodePoint(code) -> String(Character.toChars(code))
        else -> ENTITIES[name] ?: match.value
    }
}

private val ENTITIES = mapOf("amp" to "&", "lt" to "<", "gt" to ">", "quot" to "\"", "apos" to "'", "nbsp" to " ")

/** [visitor] is the file that keeps who the app is to YouTube. */
class NewPipeVideoSource(visitor: File? = null) : VideoSource {
    private val downloader = HttpDownloader(visitor)
    private val web = YouTubeWeb()

    init {
        downloader.warmUp()
        NewPipe.init(downloader, Localization("en", "US"), ContentCountry("US"))
    }

    override fun startAfresh() = downloader.forgetVisitor()

    override fun search(query: String, kind: SearchKind): SearchPage {
        return webFirst({ web.search(query, kind.filter).takeIf { it.entries.isNotEmpty() } }) { extractedSearch(query, kind) }
    }

    override fun searchFiltered(query: String, filter: String) = web.search(query, filter)

    /** The website's own page has more on it. The extractor steps in when that page has changed too much to be read. */
    private fun <T : Any> webFirst(fromWeb: () -> T?, extracted: () -> T): T = try {
        fromWeb()
    } catch (e: RefusedException) {
        throw e
    } catch (e: Exception) {
        null
    } ?: extracted()

    private fun extractedSearch(query: String, kind: SearchKind): SearchPage {
        if (kind == SearchKind.SHORTS || kind == SearchKind.RECENT || kind == SearchKind.LIVE) return SearchPage(emptyList(), next = null)
        val handler = YouTube.searchQHFactory.fromQuery(query, listOf(kind.name.lowercase()), "")
        val info = SearchInfo.getInfo(YouTube, handler)
        return page(handler, info.relatedItems, info.nextPage)
    }

    private fun page(handler: SearchQueryHandler, items: List<InfoItem>, next: Page?): SearchPage =
        page(items, next) { SearchInfo.getMoreItems(YouTube, handler, it) }

    private fun page(items: List<InfoItem>, next: Page?, more: (Page) -> InfoItemsPage<out InfoItem>): SearchPage =
        SearchPage(
            videos = summaries(items),
            next = next?.takeIf(Page::isValid)?.let { { more(it).let { page -> page(page.items, page.nextPage, more) } } },
            channels = items.filterIsInstance<ChannelInfoItem>().mapNotNull {
                ChannelSummary(
                    id = channelIdIn(it.url) ?: return@mapNotNull null,
                    name = it.name,
                    avatarUrl = largest(it.thumbnails),
                    subscribers = it.subscriberCount.takeIf { count -> count > 0 },
                    description = it.description.orEmpty(),
                )
            },
            playlists = items.filterIsInstance<PlaylistInfoItem>().mapNotNull {
                PlaylistSummary(
                    id = runCatching { YouTube.playlistLHFactory.getId(it.url) }.getOrNull() ?: return@mapNotNull null,
                    title = it.name,
                    channel = it.uploaderName.orEmpty(),
                    videoCount = it.streamCount.takeIf { count -> count > 0 },
                    thumbnailUrl = largest(it.thumbnails),
                )
            },
        )

    override fun channel(channelId: String): Channel = webFirst({ web.channel(channelId).takeIf { it.tabs.isNotEmpty() } }) { extractedChannel(channelId) }

    private fun extractedChannel(channelId: String): Channel {
        val info = ChannelInfo.getInfo(YouTube, "https://www.youtube.com/channel/$channelId")
        val summary = ChannelSummary(
            channelId, info.name, largest(info.avatars), info.subscriberCount.takeIf { it > 0 }, info.description.orEmpty(),
        )
        val tabs = CHANNEL_TABS.mapNotNull { (tab, name) ->
            val handler = info.tabs.firstOrNull { name in it.contentFilters } ?: return@mapNotNull null
            tab to {
                val first = ChannelTabInfo.getInfo(YouTube, handler)
                page(first.relatedItems, first.nextPage) { ChannelTabInfo.getMoreItems(YouTube, handler, it) }.withChannel(summary)
            }
        }.toMap()
        return Channel(summary, largest(info.banners), info.isVerified, tabs)
    }

    /** YouTube leaves the channel out of the videos on its own page. */
    private fun SearchPage.withChannel(channel: ChannelSummary): SearchPage = SearchPage(
        videos.map { it.copy(channel = channel.name, channelId = channel.id, channelAvatarUrl = channel.avatarUrl) },
        next?.let { { it().withChannel(channel) } },
        playlists = playlists.map { it.copy(channel = channel.name) },
    )

    override fun playlist(playlistId: String): SearchPage = webFirst({ web.playlist(playlistId) }) { extractedPlaylist(playlistId) }

    private fun extractedPlaylist(playlistId: String): SearchPage {
        val url = "https://www.youtube.com/playlist?list=$playlistId"
        val info = PlaylistInfo.getInfo(YouTube, url)
        return page(info.relatedItems, info.nextPage) { PlaylistInfo.getMoreItems(YouTube, url, it) }
    }

    override fun channelIdOf(handle: String) = web.channelIdOf(handle)
    override fun shorts() = web.shorts()
    override fun cardDetails(videoIds: List<String>) = web.cardDetails(videoIds)

    override fun channelVideos(channelId: String, order: VideoOrder, tab: ChannelTab) = web.channelVideos(channelId, order, tab)

    override fun liveChat(videoId: String) = web.liveChat(videoId)

    override fun comments(videoId: String, newestFirst: Boolean): CommentPage {
        val url = YouTube.streamLHFactory.getUrl(videoId)
        if (newestFirst) web.newestComments(videoId)?.let { key ->
            return CommentsInfo.getMoreItems(YouTube, url, Page(url, key)).let { comments(url, it.items, it.nextPage) }
        }
        val info = CommentsInfo.getInfo(YouTube, url)
        // Showing them in another order than the one that was asked for would look like a mistake.
        if (newestFirst && info.nextPage?.let(Page::isValid) == true) throw IOException("YouTube did not send the newest comments. Try again.")
        return comments(url, info.relatedItems, info.nextPage, info.commentsCount.toLong().takeIf { it > 0 }, info.isCommentsDisabled)
    }

    private fun comments(url: String, items: List<CommentsInfoItem>, next: Page?, total: Long? = null, disabled: Boolean = false): CommentPage {
        fun load(page: Page) = CommentsInfo.getMoreItems(YouTube, url, page).let { comments(url, it.items, it.nextPage) }
        return CommentPage(
            comments = items.map {
                Comment(
                    id = it.commentId,
                    author = it.uploaderName.orEmpty(),
                    text = plainText(it.commentText),
                    authorId = channelIdIn(it.uploaderUrl),
                    avatarUrl = largest(it.uploaderAvatars),
                    published = it.textualUploadDate,
                    likes = it.likeCount.toLong().coerceAtLeast(0),
                    pinned = it.isPinned,
                    hearted = it.isHeartedByUploader,
                    byCreator = it.isChannelOwner,
                    replyCount = it.replyCount.coerceAtLeast(0),
                    replies = it.replies?.takeIf(Page::isValid)?.let { page -> { load(page) } },
                )
            },
            next = next?.takeIf(Page::isValid)?.let { { load(it) } },
            total = total,
            disabled = disabled,
        )
    }

    override fun subtitleText(subtitles: Subtitles): String {
        val text = downloader.text(subtitles.url)
        if (!text.startsWith("WEBVTT")) throw IOException("YouTube did not send these subtitles.")
        return text
    }

    private fun largest(images: List<Image>) = images.maxByOrNull(Image::getWidth)?.url

    private fun channelIdIn(url: String?) = url?.let { Regex("/channel/(UC[\\w-]+)").find(it) }?.groupValues?.get(1)

    override fun suggestions(query: String): List<String> = YouTube.suggestionExtractor.suggestionList(query)

    override fun videoIdFromLink(text: String): String? =
        text.trim().takeIf { it.startsWith("http") && ' ' !in it }
            ?.let { runCatching { YouTube.streamLHFactory.getId(it) }.getOrNull() }

    private fun summaries(items: List<InfoItem>) = items.filterIsInstance<StreamInfoItem>().map {
        VideoSummary(
            id = YouTube.streamLHFactory.getId(it.url),
            title = it.name,
            channel = it.uploaderName.orEmpty(),
            durationSeconds = it.duration,
            isLive = it.streamType.isLive(),
            isShort = it.isShortFormContent,
            thumbnailUrl = it.thumbnails.maxByOrNull(Image::getWidth)?.url,
            viewCount = it.viewCount.takeIf { count -> count >= 0 },
            published = it.textualUploadDate,
            channelAvatarUrl = it.uploaderAvatars.maxByOrNull(Image::getWidth)?.url,
            channelId = channelIdIn(it.uploaderUrl),
            snippet = it.shortDescription?.takeIf(String::isNotBlank),
        )
    }

    override fun load(videoId: String): VideoDetails {
        val url = YouTube.streamLHFactory.getUrl(videoId)
        // The extractor always asks for the page around the video, which takes longest. Skip that at first, then
        // run it again with the same answers from YouTube, so that only the page is downloaded.
        val recording = Recording()
        val info = try {
            downloader.recording(recording) { StreamInfo.getInfo(YouTube, url) }
        } catch (e: Exception) {
            val meaning = meaningOf(e)
            if (meaning === e && e !is ContentNotAvailableException) downloader.forgetVisitor()
            if (meaning is RefusedException) downloader.forgetKept()
            throw meaning
        }
        downloader.keepVisitor()
        val video = info.videoStreams.filter(::isDirect).map { it.toTrack(hasAudio = true) } +
            info.videoOnlyStreams.filter(::isDirect).map { it.toTrack(hasAudio = false) }
        fun isOriginal(sound: AudioStream) = sound.audioTrackType == AudioTrackType.ORIGINAL || AudioTrack.isOriginal(sound.audioTrackId.orEmpty())
        val marksOriginal = info.audioStreams.any(::isOriginal)
        return VideoDetails(
            id = info.id,
            title = info.name,
            channel = info.uploaderName.orEmpty(),
            durationSeconds = info.duration,
            isLive = info.streamType.isLive(),
            video = video.sortedByDescending { it.quality },
            audio = info.audioStreams.filter(::isDirect).map {
                AudioTrack(
                    url = it.content,
                    bitrateKbps = it.averageBitrate,
                    codec = it.codec.orEmpty(),
                    language = it.audioLocale?.toLanguageTag(),
                    isOriginal = if (marksOriginal) isOriginal(it) else it.audioTrackType == null,
                    name = it.audioTrackName,
                )
            }.sortedByDescending { it.bitrateKbps },
            hlsUrl = info.hlsUrl?.takeIf { it.isNotBlank() },
            subtitles = info.subtitles.filter { it.isUrl }.map {
                Subtitles(
                    url = it.content.replace(Regex("([?&]fmt=)\\w+"), "$1vtt"),
                    language = it.languageTag,
                    name = it.displayLanguageName,
                    automatic = it.isAutoGenerated,
                )
            }.distinctBy { it.language to it.automatic },
            channelId = channelIdIn(info.uploaderUrl),
            storyboard = info.previewFrames.orEmpty().filter { it.frameWidth <= 320 }.maxByOrNull { it.frameWidth }?.let {
                Storyboard(it.urls, it.framesPerPageX, it.framesPerPageY, it.frameWidth, it.frameHeight, it.totalCount, it.durationPerFrame)
            },
            loadPage = {
                val full = downloader.replaying(recording) { StreamInfo.getInfo(YouTube, url) }
                VideoPage(
                    description = full.description?.let(::plainText).orEmpty(),
                    viewCount = full.viewCount.takeIf { it >= 0 },
                    published = full.textualUploadDate,
                    related = summaries(full.relatedItems),
                    channelAvatarUrl = full.uploaderAvatars.maxByOrNull(Image::getWidth)?.url,
                    subscribers = full.uploaderSubscriberCount.takeIf { it > 0 },
                    likes = full.likeCount.takeIf { it > 0 },
                    chapters = full.streamSegments.orEmpty().map { Chapter(it.title, it.startTimeSeconds.toLong(), it.previewUrl) },
                    replayed = recording.page?.let { replayedIn(it.responseBody()) }.orEmpty().also { recording.page = null },
                )
            },
        )
    }

    /** YouTube uses the status ERROR for videos that do not exist, and others for those that another way may still open. */
    /** The extractor has several kinds of errors for a refusal, and not all of them say that the video is not available. */
    internal fun meaningOf(e: Exception): Exception = when {
        e is ContentNotAvailableException && isGone(e) -> VideoGoneException(e)
        e is SignInConfirmNotBotException || e is ReCaptchaException || isRefusal(e.message) -> RefusedException(e)
        else -> e
    }

    private fun isGone(e: ContentNotAvailableException) =
        e is PrivateContentException || e is PaidContentException || e is AccountTerminatedException ||
            e.message.orEmpty().startsWith("Got error ERROR:")

    private fun plainText(description: Description): String =
        if (description.type != Description.Type.HTML) {
            description.content
        } else {
            description.content
                .replace(Regex("<br\\s*/?>"), "\n")
                .replace(Regex("<[^>]+>"), "")
                .let(::decodeEntities)
        }

    private fun isDirect(stream: Stream) =
        stream.isUrl && stream.deliveryMethod == DeliveryMethod.PROGRESSIVE_HTTP

    private fun VideoStream.toTrack(hasAudio: Boolean) = VideoTrack(
        url = content,
        quality = getResolution().substringBefore('p').toIntOrNull() ?: 0,
        codec = codec.orEmpty(),
        hasAudio = hasAudio,
        fps = maxOf(fps, 0),
    )

    private companion object {
        val CHANNEL_TABS = listOf(
            ChannelTab.VIDEOS to ChannelTabs.VIDEOS, ChannelTab.SHORTS to ChannelTabs.SHORTS,
            ChannelTab.LIVE to ChannelTabs.LIVESTREAMS, ChannelTab.PLAYLISTS to ChannelTabs.PLAYLISTS,
        )
    }

    private fun StreamType.isLive() =
        this == StreamType.LIVE_STREAM || this == StreamType.AUDIO_LIVE_STREAM
}

/** The "most replayed" graph in YouTube's answer. It is searched as text, because the answer is large and the graph is all that is needed. */
internal fun replayedIn(page: String): List<Float> {
    val start = page.indexOf("MARKER_TYPE_HEATMAP").takeIf { it >= 0 } ?: return emptyList()
    val end = page.indexOf(']', start).takeIf { it >= 0 } ?: return emptyList()
    return REPLAYED.findAll(page.substring(start, end)).mapNotNull { it.groupValues[1].toFloatOrNull() }.toList()
}

private val REPLAYED = Regex("\"intensityScoreNormalized\":\\s*([\\d.eE-]+)")
