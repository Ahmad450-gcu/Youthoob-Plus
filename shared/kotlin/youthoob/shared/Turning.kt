package youthoob.shared

/**
 * Notices when a phone is turned on its side or back upright, from the angle its sensor gives. Angles in between count
 * as neither, so that a phone held at a slant does not switch back and forth.
 */
class Turning {
    private var sideways: Boolean? = null

    /** True when the phone was just turned on its side, false when it was just turned upright, otherwise null. */
    fun hear(degrees: Int): Boolean? {
        val now = when (degrees) {
            in 0..30, in 330..359 -> false
            in 60..120, in 240..300 -> true
            else -> return null // Also when it lies flat, which the sensor calls -1.
        }
        val before = sideways
        sideways = now
        // A video opened while the phone is upright changes nothing.
        return now.takeIf { it != before && (before != null || it) }
    }

    fun forget() {
        sideways = null
    }
}
