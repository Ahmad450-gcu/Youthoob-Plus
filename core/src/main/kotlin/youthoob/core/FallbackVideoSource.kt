package youthoob.core

import java.io.IOException

/**
 * Uses [primary] for everything, and tries the [backups] in order when it cannot load a video. After a refusal it stops
 * asking for a while, because asking on makes YouTube refuse for longer.
 */
class FallbackVideoSource(
    private val primary: VideoSource,
    private val backups: List<VideoLoader>,
    private val primaryRest: Rest = Rest(),
    private val backupRest: Rest = Rest(),
    private val log: (String) -> Unit = {},
) : VideoSource by primary {

    override val isRefused get() = primaryRest.active || backupRest.active

    override fun askAgain() {
        primaryRest.over()
        backupRest.over()
    }

    /** Loads without the backups. Used to get ready at the start. */
    fun loadFromPrimary(videoId: String): VideoDetails {
        if (primaryRest.active) throw RefusedException()
        try {
            return loadWithRetry(videoId).also { primaryRest.over() }
        } catch (e: RefusedException) {
            log("YouTube refuses the main source. Leaving it alone for a while.")
            primaryRest.refused()
            throw e
        }
    }

    override fun load(videoId: String): VideoDetails =
        try {
            loadFromPrimary(videoId).let(::withOriginalSound)
        } catch (e: VideoGoneException) {
            throw e
        } catch (primaryError: Exception) {
            log("Main source failed, trying the backup: $primaryError")
            loadFromBackup(videoId, primaryError)
        }

    /** Sometimes YouTube gives only a dubbed track. Then the original comes from a backup, and both can be chosen. */
    private fun withOriginalSound(details: VideoDetails): VideoDetails {
        if (details.isLive || details.audio.isEmpty() || details.audio.any { it.isOriginal } || backupRest.active) return details
        log("Only dubbed sound (${details.audio.first().title}), looking for the original")
        val original = backups.firstNotNullOfOrNull { backup ->
            runCatching { backup.load(details.id).audio.filter { it.isOriginal } }.onFailure { log("No original sound: $it") }.getOrNull()?.ifEmpty { null }
        } ?: return details
        return details.copy(audio = original + details.audio)
    }

    private fun loadFromBackup(videoId: String, primaryError: Exception): VideoDetails {
        if (backupRest.active) throw primaryError
        var refused = false
        for (backup in backups) {
            try {
                val details = backup.load(videoId)
                backupRest.over()
                return details.copy(usedBackup = true, loadPage = { pageOf(details) })
            } catch (e: Exception) {
                log("Backup failed too: $e")
                refused = refused || e is RefusedException
                primaryError.addSuppressed(e)
            }
        }
        if (refused) backupRest.refused()
        throw primaryError
    }

    /** The backups know no related videos, so this looks for some. */
    private fun pageOf(details: VideoDetails): VideoPage {
        val page = details.loadPage()
        if (page.related.isNotEmpty()) return page
        val found = runCatching { primary.search("${details.channel} ${details.title}", SearchKind.VIDEOS).videos }.getOrDefault(emptyList())
        return page.copy(related = found.filter { it.id != details.id })
    }

    /** The backups are slower, so a brief connection problem gets a second try first. */
    private fun loadWithRetry(videoId: String): VideoDetails =
        try {
            primary.load(videoId)
        } catch (e: IOException) {
            log("Connection problem, trying again: $e")
            primary.load(videoId)
        }
}
