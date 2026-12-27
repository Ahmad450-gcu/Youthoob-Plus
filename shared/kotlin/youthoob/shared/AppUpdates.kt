package youthoob.shared

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import java.io.File
import java.io.FileOutputStream
import java.io.InputStream
import java.net.HttpURLConnection
import java.net.URI
import java.security.MessageDigest
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import youthoob.core.isNewer

/** A version of the app on GitHub, with its file for this kind of device. */
data class AppRelease(val version: String, val fileUrl: String, val size: Long, val sha256: String)

/** What a server sends. [resumed] is true if it skipped the part that was already there. */
class WebFile(val stream: InputStream, val resumed: Boolean)

/** Looks for a newer version of the app on its GitHub page and downloads it. Installing it is up to each app. */
class AppUpdates(
    /** The running version, or null for a development build, which never looks. */
    val version: String?,
    /** Of the file for this kind of device, such as ".exe". */
    private val ending: String,
    private val folder: File,
    private val log: (String) -> Unit = {},
    private val open: (url: String, from: Long) -> WebFile = ::openWeb,
) {
    /** A newer version, or null. */
    var found by mutableStateOf<AppRelease?>(null)
        private set

    /** From 0 to 1 while downloading. */
    var progress by mutableStateOf<Float?>(null)
        private set

    /** The complete file, ready to be installed. */
    var ready by mutableStateOf<File?>(null)
        private set
    var checking by mutableStateOf(false)
        private set

    /** What the last check or download had to say, for the user. */
    var message by mutableStateOf<String?>(null)

    /** Until the next start. */
    var hidden by mutableStateOf(false)
    private var checkedAt = 0L

    /** Without [byUser], it says nothing about problems, and looks twice a day at most. */
    suspend fun check(byUser: Boolean = false) {
        val current = version ?: return
        if (checking || progress != null || (!byUser && System.currentTimeMillis() - checkedAt < HALF_A_DAY_MS)) return
        checking = true
        message = null
        checkedAt = System.currentTimeMillis()
        try {
            val newest = withContext(Dispatchers.IO) { newest(open(RELEASES, 0).stream.use { it.readBytes() }.decodeToString()) }
            val newer = newest?.takeIf { isNewer(it.version, current) }
            if (newer?.version != found?.version) ready = null
            found = newer
            withContext(Dispatchers.IO) { tidy(newer) }
            if (byUser) {
                hidden = false
                if (newer == null) message = "You have the newest version."
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            log("Looking for a new version failed: $e")
            if (byUser) message = "GitHub could not be reached. Check your internet connection and try again."
        } finally {
            checking = false
        }
    }

    /** Goes on where an earlier try stopped. */
    suspend fun download() {
        val release = found ?: return
        if (progress != null || ready != null) return
        progress = 0f
        message = null
        try {
            ready = withContext(Dispatchers.IO) { fetch(release) }
            log("Version ${release.version} is ready to install")
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            log("Downloading version ${release.version} failed: $e")
            message = "The download stopped. Press Download to go on."
        } finally {
            progress = null
        }
    }

    private suspend fun fetch(release: AppRelease): File = withContext(Dispatchers.IO) {
        folder.mkdirs()
        val file = fileOf(release)
        if (file.exists() && sha256(file) == release.sha256) return@withContext file
        val part = File(folder, file.name + PART)
        if (part.length() > release.size) part.delete()
        if (part.length() < release.size) {
            val answer = open(release.fileUrl, part.length())
            answer.stream.use { input ->
                FileOutputStream(part, answer.resumed).use { output ->
                    var done = if (answer.resumed) part.length() else 0
                    val buffer = ByteArray(1 shl 16)
                    while (true) {
                        ensureActive()
                        val count = input.read(buffer)
                        if (count < 0) break
                        output.write(buffer, 0, count)
                        done += count
                        check(done <= release.size) { "more than expected" }
                        val now = done.toFloat() / release.size
                        if (now - (progress ?: 0f) >= 0.005f) progress = now
                    }
                }
            }
        }
        check(part.length() == release.size) { "only ${part.length()} of ${release.size} bytes came" }
        if (sha256(part) != release.sha256) {
            part.delete()
            error("the download is damaged")
        }
        file.delete()
        check(part.renameTo(file)) { "the file could not be put in place" }
        file
    }

    private fun fileOf(release: AppRelease) = File(folder, "Youthoob-${release.version}$ending")

    /** Removes the files of versions that are installed by now. */
    private fun tidy(keep: AppRelease?) {
        val name = keep?.let { fileOf(it).name }
        folder.listFiles().orEmpty().filter { it.name.startsWith("Youthoob-") && it.name.removeSuffix(PART) != name }.forEach { it.delete() }
    }

    /** The newest one with a file for this device: a release may be for the other kind only. */
    internal fun newest(json: String): AppRelease? = Json.parseToJsonElement(json).jsonArray.map { it.jsonObject }
        .filter { it["draft"]?.jsonPrimitive?.content != "true" && it["prerelease"]?.jsonPrimitive?.content != "true" }
        .mapNotNull { release ->
            val version = release.getValue("tag_name").jsonPrimitive.content.removePrefix("v").takeIf { Regex("[0-9]+(\\.[0-9]+)*").matches(it) } ?: return@mapNotNull null
            release.getValue("assets").jsonArray.map { it.jsonObject }.firstNotNullOfOrNull { asset ->
                val url = asset.getValue("browser_download_url").jsonPrimitive.content
                val digest = asset["digest"]?.takeIf { it != JsonNull }?.jsonPrimitive?.content.orEmpty()
                if (!url.startsWith(FILES) || !url.endsWith(ending) || !digest.startsWith("sha256:")) null
                else AppRelease(version, url, asset.getValue("size").jsonPrimitive.content.toLong(), digest.removePrefix("sha256:"))
            }
        }
        .maxWithOrNull { a, b -> if (isNewer(a.version, b.version)) 1 else if (a.version == b.version) 0 else -1 }

    companion object {
        /** Where people can read what is new. */
        const val PAGE = "https://github.com/Ahmad450-gcu/Youthoob-Plus/releases"
        private const val FILES = "$PAGE/download/"
        private const val RELEASES = "https://api.github.com/repos/Ahmad450-gcu/Youthoob-Plus/releases?per_page=20"
        private const val PART = ".part"
        const val HALF_A_DAY_MS = 12 * 3600_000L
    }
}

private fun sha256(file: File): String {
    val digest = MessageDigest.getInstance("SHA-256")
    file.inputStream().use { input ->
        val buffer = ByteArray(1 shl 16)
        generateSequence { input.read(buffer).takeIf { it >= 0 } }.forEach { digest.update(buffer, 0, it) }
    }
    return digest.digest().joinToString("") { "%02x".format(it) }
}

private fun openWeb(url: String, from: Long): WebFile {
    val connection = URI(url).toURL().openConnection() as HttpURLConnection
    connection.connectTimeout = 15_000
    connection.readTimeout = 30_000
    // GitHub answers nobody without a name.
    connection.setRequestProperty("User-Agent", "Youthoob")
    if (from > 0) connection.setRequestProperty("Range", "bytes=$from-")
    val code = connection.responseCode
    if (code != 200 && code != 206) {
        connection.disconnect()
        error("GitHub answered $code")
    }
    return WebFile(connection.inputStream, code == 206)
}
