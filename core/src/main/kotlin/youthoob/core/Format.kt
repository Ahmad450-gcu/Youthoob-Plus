package youthoob.core

import java.math.BigDecimal
import java.math.MathContext
import java.math.RoundingMode
import java.time.OffsetDateTime
import java.time.format.DateTimeFormatter
import java.time.temporal.ChronoUnit
import java.util.Locale

fun formatDuration(totalSeconds: Long): String {
    val s = totalSeconds.coerceAtLeast(0)
    return if (s >= 3600) "%d:%02d:%02d".format(s / 3600, s / 60 % 60, s % 60) else "%d:%02d".format(s / 60, s % 60)
}

fun formatViews(count: Long): String = formatCount(count) + if (count == 1L) " view" else " views"

fun formatCount(count: Long): String {
    // YouTube never rounds up: 4,480,719 is 4.4M.
    fun short(unit: Long, name: String) =
        (if (count < unit * 10) "${count / unit}.${count % unit / (unit / 10)}".removeSuffix(".0") else (count / unit).toString()) + name
    return when {
        count >= 1_000_000_000 -> short(1_000_000_000, "B")
        count >= 1_000_000 -> short(1_000_000, "M")
        count >= 1_000 -> short(1_000, "K")
        else -> count.toString()
    }
}

/** YouTube is more exact about subscribers than about views, as in 34.2K and 4.57M. */
fun formatSubscribers(count: Long): String {
    val (size, unit) = when {
        count >= 1_000_000_000 -> 9 to "B"
        count >= 1_000_000 -> 6 to "M"
        count >= 1_000 -> 3 to "K"
        else -> return count.toString()
    }
    val digits = BigDecimal(count).movePointLeft(size).round(MathContext(3, RoundingMode.DOWN)).stripTrailingZeros().toPlainString()
    return digits + unit
}

fun formatSize(bytes: Long): String = when {
    bytes >= 1_000_000_000 -> "%.1f GB".format(Locale.US, bytes / 1e9)
    bytes >= 10_000_000 -> "${bytes / 1_000_000} MB"
    else -> "%.1f MB".format(Locale.US, bytes / 1e6)
}

/** Turns an exact time into a date such as "13 Nov 2026", and leaves YouTube's own wording as it is. */
fun formatPublished(text: String): String = runCatching {
    OffsetDateTime.parse(text).format(DateTimeFormatter.ofPattern("d MMM yyyy", Locale.US))
}.getOrDefault(text)

private val AGE = Regex("(\\d+) (second|sec|minute|min|hour|hr|day|week|wk|month|mo|year|yr)s? ago")
private val SHORT_UNITS = mapOf(
    "second" to "s", "sec" to "s", "minute" to "min", "min" to "min", "hour" to "h", "hr" to "h", "day" to "d", "week" to "w", "wk" to "w",
    "month" to "mo", "mo" to "mo", "year" to "y", "yr" to "y",
)

/** Turns an exact time into "2mo ago", and shortens YouTube's own wording. */
fun ageOf(text: String, now: OffsetDateTime = OffsetDateTime.now()): String {
    val time = runCatching { OffsetDateTime.parse(text) }.getOrNull() ?: return shortAge(text)
    val hours = ChronoUnit.HOURS.between(time, now)
    return when {
        hours < 1 -> "${ChronoUnit.MINUTES.between(time, now).coerceAtLeast(1)}min ago"
        hours < 24 -> "${hours}h ago"
        hours < 24 * 7 -> "${hours / 24}d ago"
        hours < 24 * 30 -> "${hours / (24 * 7)}w ago"
        hours < 24 * 365 -> "${hours / (24 * 30)}mo ago"
        else -> "${hours / (24 * 365)}y ago"
    }
}

/** Turns "2 months ago" into YouTube's short form, "2mo ago". */
fun shortAge(text: String): String = AGE.replace(text) { "${it.groupValues[1]}${SHORT_UNITS[it.groupValues[2]]} ago" }

fun VideoSummary.statsLine(): String = listOfNotNull(
    viewCount?.let { if (isLive) formatViews(it).replace(Regex(" views?$"), " watching") else formatViews(it) },
    published?.let(::shortAge),
).joinToString(" • ")

/** Whether the connection is to blame, and not YouTube or the video. Then asking again helps once it is back. */
fun isConnectionLoss(error: Throwable): Boolean = generateSequence(error) { it.cause }.take(10).any {
    it is java.net.SocketException || it is java.net.UnknownHostException || it is java.nio.channels.UnresolvedAddressException || it is java.net.SocketTimeoutException
}

fun friendlyError(error: Throwable): String = when (error) {
    is java.net.ConnectException, is java.net.UnknownHostException, is java.nio.channels.UnresolvedAddressException,
    is java.net.SocketTimeoutException -> "Can't reach YouTube. Check your internet connection."
    // The extractor wraps YouTube's own words, as in: Got error ERROR: "This video is unavailable"
    else -> error.message?.lines()?.first()?.replace(Regex("^Got error \\w+: \"(.*)\"$"), "$1") ?: "Something went wrong."
}
