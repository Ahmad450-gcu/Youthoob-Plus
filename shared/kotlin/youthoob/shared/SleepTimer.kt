package youthoob.shared

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue

/** Pauses the video after a while, for people who fall asleep. */
class SleepTimer {
    /** Minutes, or [VIDEO_END], or null while it is off. */
    var choice by mutableStateOf<Int?>(null)
        private set
    private var until = 0L

    fun set(minutes: Int?, now: Long = System.currentTimeMillis()) {
        choice = minutes
        until = now + (minutes ?: 0) * 60_000L
    }

    /** True once, when the time is up. */
    fun isOver(now: Long = System.currentTimeMillis()): Boolean {
        val minutes = choice
        if (minutes == null || minutes == VIDEO_END || now < until) return false
        choice = null
        // It ran out while nothing was open. The next video has nothing to do with it.
        return now - until < 60_000
    }

    /** Whether nothing may follow the video that just ended. That is the end of the timer too. */
    fun endsHere(): Boolean = (choice == VIDEO_END).also { if (it) choice = null }

    fun state(now: Long = System.currentTimeMillis()): String = when (choice) {
        null, VIDEO_END -> nameOf(choice)
        else -> "${((until - now) / 60_000 + 1).coerceAtLeast(1)} min left"
    }

    companion object {
        const val VIDEO_END = 0
        val Choices = listOf(null, 10, 20, 30, 45, 60, VIDEO_END)
        fun nameOf(choice: Int?) = when (choice) { null -> "Off"; VIDEO_END -> "End of the video"; else -> "$choice min" }
    }
}
