package youthoob.windows

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import java.io.File
import java.net.URI
import java.net.http.HttpClient
import java.net.http.HttpRequest
import java.net.http.HttpResponse
import java.security.MessageDigest
import java.time.Duration
import java.util.concurrent.TimeUnit
import java.util.zip.ZipInputStream

/**
 * Keeps yt-dlp up to date. YouTube changes often, and a new yt-dlp usually follows within days. The app comes with one in
 * [packed], and newer ones from its makers' page on GitHub go into [updates], each in a folder named after its version.
 */
class BackupUpdater(
    private val packed: File,
    private val updates: File,
    /** Remembers when the last check was. */
    private val lastCheck: File,
    private val download: (String) -> ByteArray = ::downloadFile,
    private val versionOf: (File) -> String = ::askVersion,
    private val log: (String) -> Unit = {},
) {
    /** The newest yt-dlp on this computer. */
    fun program(): File = newest()?.resolve(PROGRAM) ?: packed.resolve(PROGRAM)

    /** Does nothing when the last check was less than a day ago. */
    fun updateIfDue() {
        if (System.currentTimeMillis() - lastCheck.lastModified() < DAY_MS) return
        // Noted first, so that a failing update is not repeated at every start.
        runCatching { lastCheck.apply { parentFile.mkdirs() }.writeText("") }
        runCatching(::update).onFailure { log("Backup tool could not be updated: ${it.message}") }
    }

    private fun update() {
        val before = newest()?.name ?: packedVersion()
        val latest = Json.parseToJsonElement(download(LATEST).decodeToString()).jsonObject["tag_name"]!!.jsonPrimitive.content
        check(Regex("[0-9.]+").matches(latest)) { "unexpected version $latest" }
        if (!isNewer(latest, before)) return log("Backup tool is up to date ($before)")

        val zip = download("$RELEASES/$latest/$ZIP")
        val wanted = download("$RELEASES/$latest/SHA2-256SUMS").decodeToString().lines().first { it.endsWith("  $ZIP") }.substringBefore(' ')
        check(sha256(zip) == wanted) { "the download is damaged" }
        val fresh = updates.resolve("new").apply { deleteRecursively() }
        unpack(zip, fresh)
        check(versionOf(fresh.resolve(PROGRAM)) == latest) { "the new version does not start" }
        val old = versions()
        check(fresh.renameTo(updates.resolve(latest))) { "the new version could not be put in place" }
        // One that is loading a video right now cannot be removed, and goes with the next update.
        old.forEach { it.deleteRecursively() }
        log("Backup tool updated from $before to $latest")
    }

    private fun versions() = updates.listFiles { file -> Regex("[0-9.]+").matches(file.name) }.orEmpty().toList()

    /** Null when the packed one is the newest, such as after an update of the app. */
    private fun newest() = versions().filter { it.resolve(PROGRAM).exists() && isNewer(it.name, packedVersion()) }
        .maxWithOrNull { a, b -> if (isNewer(a.name, b.name)) 1 else -1 }

    private fun packedVersion() = packed.resolve("version.txt").takeIf { it.exists() }?.readText()?.trim() ?: "0"

    private companion object {
        const val DAY_MS = 24 * 3600 * 1000L
        const val PROGRAM = "yt-dlp.exe"
        const val ZIP = "yt-dlp_win.zip"
        const val LATEST = "https://api.github.com/repos/yt-dlp/yt-dlp/releases/latest"
        const val RELEASES = "https://github.com/yt-dlp/yt-dlp/releases/download"
    }
}

/** Compares versions such as 2026.12.12 number by number. */
internal fun isNewer(version: String, than: String): Boolean {
    val (a, b) = listOf(version, than).map { text -> text.split('.').map { it.toIntOrNull() ?: 0 } }
    for (i in 0 until maxOf(a.size, b.size)) {
        val difference = a.getOrElse(i) { 0 } - b.getOrElse(i) { 0 }
        if (difference != 0) return difference > 0
    }
    return false
}

internal fun sha256(bytes: ByteArray): String = MessageDigest.getInstance("SHA-256").digest(bytes).joinToString("") { "%02x".format(it) }

private fun unpack(zip: ByteArray, folder: File) = ZipInputStream(zip.inputStream()).use { input ->
    generateSequence { input.nextEntry }.forEach { entry ->
        val file = folder.resolve(entry.name)
        check(file.canonicalPath.startsWith(folder.canonicalPath + File.separator)) { "unexpected file ${entry.name}" }
        if (entry.isDirectory) file.mkdirs() else file.apply { parentFile.mkdirs() }.outputStream().use { input.copyTo(it) }
    }
}

private val http by lazy {
    HttpClient.newBuilder().followRedirects(HttpClient.Redirect.NORMAL).connectTimeout(Duration.ofSeconds(20)).build()
}

private fun downloadFile(url: String): ByteArray {
    val reply = http.send(HttpRequest.newBuilder(URI(url)).timeout(Duration.ofMinutes(5)).build(), HttpResponse.BodyHandlers.ofByteArray())
    check(reply.statusCode() == 200) { "GitHub answered ${reply.statusCode()}" }
    return reply.body()
}

private fun askVersion(program: File): String {
    val output = File.createTempFile("youthoob", ".txt")
    try {
        val process = ProcessBuilder(program.absolutePath, "--version").redirectErrorStream(true).redirectOutput(output).start()
        if (!process.waitFor(1, TimeUnit.MINUTES)) {
            process.destroyForcibly()
            error("it took too long")
        }
        return output.readText().trim()
    } finally {
        output.delete()
    }
}
