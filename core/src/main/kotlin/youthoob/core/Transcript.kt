package youthoob.core

import java.text.Normalizer

/** Something said in a video, and when. */
data class TranscriptLine(val seconds: Double, val text: String)

/** Everything said in a video, from its subtitles. */
class Transcript(val lines: List<TranscriptLine>) {
    private val starts = IntArray(lines.size)
    private val searchable = buildString {
        lines.forEachIndexed { index, line ->
            starts[index] = length
            append(simple(line.text)).append(' ')
        }
    }

    /** The places of the lines where [words] begin, in order. The words may go on in the next line. */
    fun find(words: String): List<Int> {
        val wanted = simple(words)
        if (wanted.isEmpty()) return emptyList()
        return generateSequence(searchable.indexOf(wanted)) { searchable.indexOf(wanted, it + wanted.length) }.takeWhile { it >= 0 }
            .map { position -> starts.binarySearch(position).let { if (it >= 0) it else -it - 2 } }.distinct().toList()
    }

    /** The line being said at [seconds], or -1 before the first. */
    fun lineAt(seconds: Double): Int = lines.binarySearch { it.seconds.compareTo(seconds + 0.05) }.let { if (it >= 0) it else -it - 2 }

    companion object {
        private val Marks = Regex("\\p{Mn}+")
        private val Spaces = Regex("[\\s\\p{Punct}♪،۔؟“”‘’]+")
        private val Time = Regex("^(?:(\\d+):)?(\\d{2}):(\\d{2})\\.(\\d{3}) --> ")
        private val Tags = Regex("<[^>]*>")

        /** Without capitals, accents, vowel marks, and punctuation, which people leave out when they search. */
        private fun simple(text: String) = Normalizer.normalize(text.lowercase(), Normalizer.Form.NFD).replace(Marks, "").replace("'", "").replace("’", "").replace(Spaces, " ").trim()

        /** Reads subtitles in the WebVTT form. */
        fun parse(webVtt: String): Transcript {
            // YouTube's automatic subtitles scroll: each part repeats the line before it. Only they time every word.
            val scrolling = "<c>" in webVtt
            val lines = mutableListOf<TranscriptLine>()
            var last = ""
            for (block in webVtt.replace("\r", "").split(Regex("\n\n+"))) {
                val rows = block.split('\n')
                val timeRow = rows.indexOfFirst { Time.containsMatchIn(it) }
                if (timeRow < 0) continue
                val (hours, minutes, seconds, thousandths) = Time.find(rows[timeRow])!!.destructured
                val start = (((hours.toIntOrNull() ?: 0) * 60 + minutes.toInt()) * 60_000 + seconds.toInt() * 1000 + thousandths.toInt()) / 1000.0
                var texts = rows.drop(timeRow + 1).map { plain(it) }.filter { it.isNotEmpty() }
                if (scrolling) {
                    if (texts.firstOrNull() == last) texts = texts.drop(1)
                    texts.lastOrNull()?.let { last = it }
                }
                val text = texts.joinToString(" ")
                if (text.isNotEmpty()) lines += TranscriptLine(start, text)
            }
            return Transcript(lines)
        }

        private fun plain(row: String) = row.replace(Tags, "").replace("&nbsp;", " ").replace("&lt;", "<").replace("&gt;", ">").replace("&quot;", "\"")
            .replace("&#39;", "'").replace("&lrm;", "").replace("&rlm;", "").replace("&amp;", "&").replace(Regex("\\s+"), " ").trim()
    }
}
