package youthoob.shared

/**
 * Decides when a video should go on in a lower quality, because the phone loses pictures or the internet is too slow.
 * One short hitch is not enough, since any video can have one.
 */
class QualityKeeper(private val now: () -> Long = { System.nanoTime() / 1_000_000 }) {
    private var quietUntil = 0L
    private val stalls = ArrayDeque<Long>()
    private val losses = ArrayDeque<Long>()
    private var limit = Int.MAX_VALUE
    private var limitEnds = 0L

    /** The best quality to try for now. Better ones get another chance after a while. */
    val best: Int get() = if (now() < limitEnds) limit else Int.MAX_VALUE

    /** A video has started, or the user has jumped. Waiting is normal then. */
    fun settle() {
        quietUntil = now() + 3_000
    }

    fun startedVideo() {
        stalls.clear()
        losses.clear()
        settle()
    }

    /** The video stood still because nothing was loaded. Returns whether a lower quality would help. */
    fun stalled(): Boolean = now() >= quietUntil && again(stalls, within = 90_000)

    /** The phone left out [pictures] in [millis]. Returns whether a lower quality would help. */
    fun lost(pictures: Int, millis: Long): Boolean = now() >= quietUntil && pictures * 1000L >= millis * 3 && again(losses, within = 40_000)

    private fun again(times: ArrayDeque<Long>, within: Long): Boolean {
        times.addLast(now())
        while (times.first() < now() - within) times.removeFirst()
        return times.size >= 2
    }

    /** The next lower quality among [offered], which then also counts for the next videos, or null when there is none. */
    fun lower(current: Int, offered: List<Int>): Int? {
        val next = offered.filter { it in LOWEST..<current }.maxOrNull() ?: return null
        limit = next
        limitEnds = now() + 600_000
        startedVideo()
        return next
    }

    private companion object {
        const val LOWEST = 240
    }
}
