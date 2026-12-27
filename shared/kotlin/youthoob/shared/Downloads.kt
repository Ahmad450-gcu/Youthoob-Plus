package youthoob.shared

import java.util.UUID
import kotlinx.serialization.json.JsonPrimitive
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import java.io.File
import java.net.URI
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.put
import youthoob.core.VideoDownloader
import youthoob.core.VideoSummary
import youthoob.core.formatSize
import youthoob.core.friendlyError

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

/** The user's own list of downloaded videos. It exists only on this device, so it needs no account and no internet. */
class DownloadPlaylist(val id: String, name: String, videoIds: List<String> = emptyList()) {
    var name by mutableStateOf(name)
        internal set
    internal val ids = mutableStateListOf<String>().apply { addAll(videoIds) }
    operator fun contains(videoId: String) = videoId in ids
}

/** Videos saved on this device. Must be used from the UI thread. */
class Downloads(
    private val index: File,
    val folder: File,
    private val downloader: VideoDownloader,
    private val log: (String) -> Unit = {},
    /** Android keeps sound apart from videos, and allows no half-finished files in either place. */
    private val soundFolder: File = folder,
    private val workFolder: File? = null,
    private val onSaved: (File) -> Unit = {},
) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main)
    /** One at a time, so that a download does not starve the video being watched. */
    private val turn = Mutex()

    val items = mutableStateListOf<Download>().apply { addAll(read()) }

    val playlists = mutableStateListOf<DownloadPlaylist>().apply { addAll(readPlaylists()) }

    /** The saved videos of [playlist], in its order. */
    fun videosOf(playlist: DownloadPlaylist): List<Download> = playlist.ids.mapNotNull(::saved)

    fun createPlaylist(name: String, videoId: String? = null): DownloadPlaylist {
        val playlist = DownloadPlaylist(UUID.randomUUID().toString(), name.trim(), listOfNotNull(videoId))
        playlists.add(playlist)
        save()
        return playlist
    }

    fun rename(playlist: DownloadPlaylist, name: String) {
        playlist.name = name.trim()
        save()
    }

    /** The videos themselves stay. */
    fun delete(playlist: DownloadPlaylist) {
        playlists.remove(playlist)
        save()
    }

    fun setInPlaylist(playlist: DownloadPlaylist, videoId: String, contains: Boolean) {
        playlist.ids.remove(videoId)
        if (contains) playlist.ids.add(videoId)
        save()
    }

    /** Swaps the video with the one shown before it, or after it. */
    fun move(playlist: DownloadPlaylist, videoId: String, later: Boolean) {
        // Files that are gone are not shown, so they are skipped here.
        val shown = videosOf(playlist).map { it.video.id }
        val other = shown.getOrNull(shown.indexOf(videoId) + if (later) 1 else -1) ?: return
        val from = playlist.ids.indexOf(videoId)
        val to = playlist.ids.indexOf(other)
        playlist.ids[from] = other
        playlist.ids[to] = videoId
        save()
    }

    fun of(videoId: String): Download? = items.firstOrNull { it.video.id == videoId }

    /** The saved file, if it is complete and still there. */
    fun saved(videoId: String): Download? = of(videoId)?.takeIf { it.done && it.file.isFile }

    fun start(video: VideoSummary, quality: Int) {
        of(video.id)?.let { if (it.error == null && (!it.done || it.file.isFile)) return else items.remove(it) }
        val name = "${fileName(video.title)} [${video.id}]" + if (quality == 0) ".m4a" else ".mp4"
        val item = Download(video, quality, File(if (quality == 0) soundFolder else folder, name), done = false)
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
                item.file.parentFile?.mkdirs()
                workFolder?.mkdirs()
                downloader.download(item.video.id, item.quality, item.file, workFolder ?: item.file.parentFile) { progress ->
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
            onSaved(item.file)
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
        playlists.forEach { it.ids.remove(item.video.id) }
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
        val lists = JsonArray(playlists.map {
            buildJsonObject {
                put("id", it.id)
                put("name", it.name)
                put("videos", JsonArray(it.ids.map(::JsonPrimitive)))
            }
        })
        runCatching { index.replaceWith(buildJsonObject { put("downloads", list); put("playlists", lists) }.toString()) }.onFailure { log("Downloads list not saved: $it") }
    }

    private fun read(): List<Download> = (index.readJson()?.get("downloads") as? JsonArray).orEmpty().mapNotNull {
        val item = it as? JsonObject ?: return@mapNotNull null
        val file = File(item.value("file")?.contentOrNull ?: return@mapNotNull null)
        // The user may have moved or deleted it in Explorer.
        if (file.isFile) Download(videoFrom(item["video"]) ?: return@mapNotNull null, item.value("quality")?.intOrNull ?: 0, file, done = true) else null
    }

    private fun readPlaylists(): List<DownloadPlaylist> = (index.readJson()?.get("playlists") as? JsonArray).orEmpty().mapNotNull {
        val item = it as? JsonObject ?: return@mapNotNull null
        val videos = (item["videos"] as? JsonArray).orEmpty().mapNotNull { id -> (id as? JsonPrimitive)?.contentOrNull }
        DownloadPlaylist(item.value("id")?.contentOrNull ?: return@mapNotNull null, item.value("name")?.contentOrNull.orEmpty(), videos)
    }

    companion object {
        /** Leaves out what Windows does not allow in names. */
        fun fileName(title: String): String =
            title.replace(Regex("[\\\\/:*?\"<>|\\p{Cntrl}]+"), " ").replace(Regex("\\s+"), " ").trim().take(100).trim(' ', '.').ifEmpty { "Video" }
    }
}
