package youthoob.desktop

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch
import youthoob.core.WatchReport
import youthoob.core.WatchReporter

/**
 * Follows one video and reports the parts that were really watched, leaving out anything skipped or paused.
 * [scope] must run one task at a time, so that reports go out in order.
 */
class WatchTracker(
    private val videoId: String,
    private val reporter: WatchReporter,
    private val scope: CoroutineScope,
    private val log: (String) -> Unit,
) {
    private var from = 0.0
    private var last: Double? = null
    private var begun = false
    private var report: WatchReport? = null

    /** Call about once a second. */
    fun update(position: Double, speed: Double, playing: Boolean) {
        val previous = last
        if (!playing) {
            finish()
            return
        }
        if (previous == null || position < previous || position - previous > 2 * speed + 1) {
            finish()
            from = position
        }
        last = position
        if (!begun) {
            begun = true
            send {
                report = reporter.begin(videoId)
                report?.started(position)
                if (report != null) log("Watch reporting started")
            }
        }
        if (position - from >= SECONDS_PER_REPORT) sendPart(position)
    }

    /** Reports what is left, for example when the video closes. */
    fun finish() {
        last?.let { if (it - from >= 1) sendPart(it) }
        last = null
    }

    /** Forgets the part being watched without reporting it, for when reporting is switched off. */
    fun stop() {
        last = null
    }

    private fun sendPart(to: Double) {
        val start = from
        from = to
        send { report?.watched(start, to) }
    }

    private fun send(action: () -> Unit) {
        scope.launch { runCatching(action).onFailure { log("Watch report failed: $it") } }
    }

    private companion object {
        const val SECONDS_PER_REPORT = 20
    }
}
