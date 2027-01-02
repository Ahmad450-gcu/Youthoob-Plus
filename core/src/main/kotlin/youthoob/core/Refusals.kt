package youthoob.core

/** YouTube turns down this internet connection for now, whichever video is asked for. */
class RefusedException(cause: Throwable? = null) :
    Exception("YouTube is refusing this internet connection for now. If a VPN is on, turn it off and try again. Otherwise it usually passes by itself.", cause)

/** True for YouTube's way of saying that it wants no more requests without a sign-in. */
fun isRefusal(message: String?) = message != null &&
    ("not a bot" in message || "HTTP Error 429" in message || "temporarily blocked" in message)

/** Decides how long to leave YouTube alone after it refused. Each refusal in a row doubles the time. */
class Rest(private val now: () -> Long = System::nanoTime) {
    private var refusals = 0
    private var until = 0L
    private var resting = false

    @get:Synchronized
    val active: Boolean
        get() {
            if (resting && now() - until >= 0) resting = false
            return resting
        }

    @Synchronized
    fun refused() {
        if (active) return
        val minutes = (FIRST_MINUTES shl refusals.coerceAtMost(4)).coerceAtMost(LONGEST_MINUTES)
        refusals++
        until = now() + minutes * 60_000_000_000L
        resting = true
    }

    /** YouTube answers again, or the user wants to find out. */
    @Synchronized
    fun over() {
        refusals = 0
        resting = false
    }

    private companion object {
        const val FIRST_MINUTES = 5
        const val LONGEST_MINUTES = 60
    }
}
