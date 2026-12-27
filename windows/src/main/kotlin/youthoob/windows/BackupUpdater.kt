package youthoob.windows

import java.io.File
import java.util.concurrent.TimeUnit
import kotlin.concurrent.write

/**
 * Keeps yt-dlp up to date. YouTube changes often, and a new yt-dlp usually follows within days. Gets it from PyPI, where
 * its makers publish it, and goes back to the version before when the new one does not start.
 * [command] is how the app runs yt-dlp. Only the form "python -m yt_dlp" can be updated.
 */
class BackupUpdater(
    private val command: List<String>,
    private val loader: YtDlpLoader,
    /** Remembers when the last check was. */
    private val lastCheck: File,
    private val run: (List<String>) -> String = ::runProgram,
    private val log: (String) -> Unit = {},
) {
    private val python = command.firstOrNull()?.takeIf { command.drop(1).take(2) == listOf("-m", "yt_dlp") }

    /** Does nothing when the last check was less than a day ago. */
    fun updateIfDue() {
        if (python == null || System.currentTimeMillis() - lastCheck.lastModified() < DAY_MS) return
        // Noted first, so that a failing update is not repeated at every start.
        runCatching { lastCheck.apply { parentFile.mkdirs() }.writeText("") }
        runCatching(::update).onFailure { log("Backup tool could not be updated: ${it.message}") }
    }

    private fun update() {
        val before = version()
        val newest = run(listOf(python!!, "-c", NEWEST)).trim()
        check(Regex("[0-9.]+").matches(newest)) { "unexpected version $newest" }
        if (newest == before) return log("Backup tool is up to date ($before)")
        val helper = run(listOf(python, "-c", HELPER)).trim()
        // A video that needs the backup meanwhile waits for this, which takes a few seconds.
        loader.inUse.write {
            try {
                install("yt-dlp==$newest")
                // yt-dlp needs one exact version of its helper.
                run(listOf(python, "-c", WANTED_HELPER)).trim().takeIf { it.isNotEmpty() }?.let { install(it) }
                check(version() == newest) { "the new version does not start" }
                log("Backup tool updated from $before to $newest")
            } catch (e: Exception) {
                install("yt-dlp==$before", *listOfNotNull(helper.takeIf { it.isNotEmpty() }).toTypedArray())
                throw e
            }
        }
    }

    private fun version() = run(listOf(python!!, "-c", "import importlib.metadata as m, yt_dlp; print(m.version('yt-dlp'))")).trim()

    private fun install(vararg packages: String) =
        run(listOf(python!!, "-m", "pip", "install", "--quiet", "--disable-pip-version-check", "--only-binary", ":all:") + packages)

    private companion object {
        const val DAY_MS = 24 * 3600 * 1000L
        const val NEWEST = "import json, urllib.request as r; print(json.load(r.urlopen('https://pypi.org/pypi/yt-dlp/json', timeout=20))['info']['version'])"
        const val HELPER = "import importlib.metadata as m; print(*['yt-dlp-ejs==' + d.version for d in m.distributions() if d.metadata['Name'] == 'yt-dlp-ejs'])"
        const val WANTED_HELPER = "import importlib.metadata as m; print(*[x.split(';')[0].strip() for x in m.requires('yt-dlp') or [] if x.startswith('yt-dlp-ejs')][:1])"
    }
}

private fun runProgram(command: List<String>): String {
    val output = File.createTempFile("youthoob", ".txt")
    try {
        val process = ProcessBuilder(command).redirectErrorStream(true).redirectOutput(output).start()
        if (!process.waitFor(3, TimeUnit.MINUTES)) {
            process.destroyForcibly()
            error("it took too long")
        }
        val text = output.readText()
        check(process.exitValue() == 0) { text.trim().lines().last() }
        return text
    } finally {
        output.delete()
    }
}
