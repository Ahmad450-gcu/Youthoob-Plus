package youthoob.desktop

/**
 * Decides when the player needs help to keep the picture with the sound. The usual decoder starts 0.4 seconds sooner, but
 * manages only about 100 pictures per second on a small laptop. A 60 fps video at 2.5x speed needs 150, and the picture
 * then fell up to 5 seconds behind the sound.
 */
class SyncKeeper(private val now: () -> Long = { System.nanoTime() / 1_000_000 }) {
    enum class Help { NONE, FASTER_DECODER, CATCH_UP }

    private var fast = false
    private var struggled = false
    private var late = 0
    private var quietUntil = 0L

    /** Whether the next video should start with the faster decoder. [speed] is what the user chose. */
    fun startsFast(speed: Double, skipsSilence: Boolean) = struggled || speed >= 1.75 || skipsSilence

    fun started(fast: Boolean) {
        this.fast = fast
        late = 0
        // Everything is still settling.
        quietUntil = now() + 1_500
    }

    /** Call it often while the video plays. [behind] is the time between picture and sound, in seconds. */
    fun check(picturesNeeded: Double?, behind: Double?): Help {
        late = if (behind != null && behind > LATE) late + 1 else 0
        if (now() < quietUntil) return Help.NONE
        val isLate = late >= 3
        return when {
            !fast && (isLate || picturesNeeded != null && picturesNeeded > EASY) -> {
                // It was too much even at a speed that should be easy, so the laptop is busy with other things too.
                if (isLate) struggled = true
                fast = true
                pause(2_500)
                Help.FASTER_DECODER
            }
            fast && isLate && behind != null && behind > FAR -> {
                pause(4_000)
                Help.CATCH_UP
            }
            else -> Help.NONE
        }
    }

    private fun pause(millis: Long) {
        late = 0
        quietUntil = now() + millis
    }

    private companion object {
        /** Pictures per second that the usual decoder manages with some to spare. */
        const val EASY = 76.0
        const val LATE = 0.12
        const val FAR = 0.35
    }
}
