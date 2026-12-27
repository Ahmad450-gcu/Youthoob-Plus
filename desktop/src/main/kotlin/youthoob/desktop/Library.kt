package youthoob.desktop

import androidx.compose.foundation.layout.size
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import java.io.File
import java.net.URI
import java.nio.file.Files
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.longOrNull
import kotlinx.serialization.json.put
import youthoob.core.VideoDownloader
import youthoob.core.VideoSummary

internal fun JsonObject.value(key: String) = this[key] as? JsonPrimitive

private fun VideoSummary.toJson() = buildJsonObject {
    put("id", id)
    put("title", title)
    put("channel", channel)
    put("seconds", durationSeconds)
    put("live", isLive)
    put("short", isShort)
    put("thumbnail", thumbnailUrl)
    put("views", viewCount)
    put("published", published)
    put("picture", channelAvatarUrl)
    put("channelId", channelId)
}

private fun videoFrom(json: JsonElement?): VideoSummary? {
    val video = json as? JsonObject ?: return null
    return VideoSummary(
        id = video.value("id")?.contentOrNull ?: return null,
        title = video.value("title")?.contentOrNull.orEmpty(),
        channel = video.value("channel")?.contentOrNull.orEmpty(),
        durationSeconds = video.value("seconds")?.longOrNull ?: 0,
        isLive = video.value("live")?.booleanOrNull == true,
        isShort = video.value("short")?.booleanOrNull == true,
        thumbnailUrl = video.value("thumbnail")?.contentOrNull,
        viewCount = video.value("views")?.longOrNull,
        published = video.value("published")?.contentOrNull,
        channelAvatarUrl = video.value("picture")?.contentOrNull,
        channelId = video.value("channelId")?.contentOrNull,
    )
}

/** Writes to a new file first, so that a crash cannot leave half a file. */
private fun File.replaceWith(text: String) {
    parentFile.mkdirs()
    val new = File(parentFile, "$name.new")
    new.writeText(text)
    java.nio.file.Files.move(new.toPath(), toPath(), java.nio.file.StandardCopyOption.REPLACE_EXISTING)
}

internal fun File.readJson(): JsonObject? = runCatching { Json.parseToJsonElement(readText()).jsonObject }.getOrNull()

/** A saved video, or one on its way. [quality] 0 means sound only. */
class Download(val video: VideoSummary, quality: Int, val file: File, done: Boolean) {
    var quality by mutableIntStateOf(quality)
        internal set
    var progress by mutableFloatStateOf(if (done) 1f else 0f)
        internal set
    var done by mutableStateOf(done)
        internal set
    var error by mutableStateOf<String?>(null)
        internal set
    @Volatile internal var cancelled = false
}

/** Videos saved on this computer. Must be used from the UI thread. */
class Downloads(
    private val index: File,
    val folder: File,
    private val downloader: VideoDownloader,
    private val log: (String) -> Unit = {},
) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main)
    /** One at a time, so that a download does not starve the video being watched. */
    private val turn = Mutex()

    val items = mutableStateListOf<Download>().apply { addAll(read()) }

    fun of(videoId: String): Download? = items.firstOrNull { it.video.id == videoId }

    /** The saved file, if it is complete and still there. */
    fun saved(videoId: String): Download? = of(videoId)?.takeIf { it.done && it.file.isFile }

    fun start(video: VideoSummary, quality: Int) {
        of(video.id)?.let { if (it.error == null && (!it.done || it.file.isFile)) return else items.remove(it) }
        val name = "${fileName(video.title)} [${video.id}]" + if (quality == 0) ".m4a" else ".mp4"
        val item = Download(video, quality, File(folder, name), done = false)
        items.add(0, item)
        scope.launch { run(item) }
    }

    fun retry(item: Download) {
        items.remove(item)
        start(item.video, item.quality)
    }

    private suspend fun run(item: Download) = turn.withLock {
        if (item.cancelled) return@withLock
        try {
            val quality = withContext(Dispatchers.IO) {
                folder.mkdirs()
                downloader.download(item.video.id, item.quality, item.file) { progress ->
                    item.progress = progress
                    !item.cancelled
                }
            }
            val picture = withContext(Dispatchers.IO) { savePicture(item.video) }
            val at = items.indexOf(item)
            if (at < 0) {
                withContext(Dispatchers.IO) { item.file.delete() }
                return@withLock
            }
            // The picture is kept too, so that the list looks right without internet.
            items[at] = Download(item.video.copy(thumbnailUrl = picture ?: item.video.thumbnailUrl), quality, item.file, done = true)
            save()
            log("Download finished: ${formatSize(item.file.length())}")
        } catch (e: CancellationException) {
            if (!item.cancelled) throw e
        } catch (e: Exception) {
            log("Download failed: $e")
            item.error = friendlyError(e)
        }
    }

    private fun pictureOf(videoId: String) = File(index.parentFile, "thumbnails/$videoId.jpg")

    private fun savePicture(video: VideoSummary): String? = runCatching {
        val file = pictureOf(video.id).apply { parentFile.mkdirs() }
        val from = URI(video.thumbnailUrl ?: "https://i.ytimg.com/vi/${video.id}/hqdefault.jpg").toURL().openConnection().apply {
            connectTimeout = 10_000
            readTimeout = 10_000
        }
        from.getInputStream().use { input -> file.outputStream().use(input::copyTo) }
        file.toURI().toString()
    }.getOrNull()

    /** Stops the download, or deletes the saved file. */
    fun remove(item: Download) {
        item.cancelled = true
        items.remove(item)
        save()
        if (item.done) scope.launch(Dispatchers.IO) {
            if (item.file.exists() && !item.file.delete()) log("Saved video could not be deleted. It may be open.")
            pictureOf(item.video.id).delete()
        }
    }

    private fun save() {
        val list = JsonArray(items.filter { it.done }.map {
            buildJsonObject {
                put("video", it.video.toJson())
                put("quality", it.quality)
                put("file", it.file.absolutePath)
            }
        })
        runCatching { index.replaceWith(buildJsonObject { put("downloads", list) }.toString()) }.onFailure { log("Downloads list not saved: $it") }
    }

    private fun read(): List<Download> = (index.readJson()?.get("downloads") as? JsonArray).orEmpty().mapNotNull {
        val item = it as? JsonObject ?: return@mapNotNull null
        val file = File(item.value("file")?.contentOrNull ?: return@mapNotNull null)
        // The user may have moved or deleted it in Explorer.
        if (file.isFile) Download(videoFrom(item["video"]) ?: return@mapNotNull null, item.value("quality")?.intOrNull ?: 0, file, done = true) else null
    }

    companion object {
        /** Leaves out what Windows does not allow in names. */
        fun fileName(title: String): String =
            title.replace(Regex("[\\\\/:*?\"<>|\\p{Cntrl}]+"), " ").replace(Regex("\\s+"), " ").trim().take(100).trim(' ', '.').ifEmpty { "Video" }
    }
}

/** New videos from followed channels. Must be used from the UI thread. */
class Uploads(private val file: File) {
    val items = mutableStateListOf<VideoSummary>()
    var unread by mutableIntStateOf(0)
        private set
    private var seen: Set<String>? = null

    init {
        file.readJson()?.let { json ->
            seen = (json["seen"] as? JsonArray)?.mapNotNull { (it as? JsonPrimitive)?.contentOrNull }?.toSet()
            items += (json["items"] as? JsonArray).orEmpty().mapNotNull(::videoFrom)
            unread = (json.value("unread")?.intOrNull ?: 0).coerceIn(0, items.size)
        }
    }

    /** Takes in the latest videos of all channels, and returns the ones to tell the user about. */
    fun add(latest: List<VideoSummary>): List<VideoSummary> {
        val known = seen
        val unseen = latest.filter { known == null || it.id !in known }.distinctBy { it.id }
        // Following another channel brings its old videos along, which are not news.
        val new = if (known == null) emptyList() else unseen.filter(::isRecent)
        if (unseen.isEmpty()) return new
        seen = (unseen.map { it.id } + known.orEmpty()).take(2_000).toSet()
        items.addAll(0, if (known == null) unseen.filter(::isRecent) else new)
        while (items.size > 40) items.removeLast()
        unread = (unread + new.size).coerceAtMost(items.size)
        save()
        return new
    }

    fun markRead() {
        if (unread == 0) return
        unread = 0
        save()
    }

    fun clear() {
        seen = null
        items.clear()
        unread = 0
        file.delete()
    }

    private fun isRecent(video: VideoSummary) =
        video.isLive || Regex("(second|minute|hour)s? ago|^(Streamed )?1 day ago").containsMatchIn(video.published.orEmpty())

    private fun save() {
        val json = buildJsonObject {
            put("seen", JsonArray(seen.orEmpty().map(::JsonPrimitive)))
            put("items", JsonArray(items.map { it.toJson() }))
            put("unread", unread)
        }
        runCatching { file.replaceWith(json.toString()) }
    }
}
