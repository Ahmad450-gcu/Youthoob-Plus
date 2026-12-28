package youthoob.core

import java.io.DataInputStream
import java.util.zip.CRC32
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sqrt

/**
 * Finds sponsors by what is said, for videos where nobody marked them. No single phrase decides: every few seconds of
 * speech get a score for how much they sound like an advertisement, and the best division into ordinary parts and
 * advertisements follows from all scores together. That way the start is found too, where a sponsor is rarely named.
 *
 * The scores were learned from videos whose sponsors viewers marked in SponsorBlock (tools/sponsors). English and Hindi
 * share what was learned, because words are also compared by their sound: "डाउनलोड" counts as "download".
 */
class SponsorFinder private constructor(private val wide: Scores, private val close: Scores, private val edges: FloatArray, private val edgesBase: Float) {
    private class Scores(val words: ByteArray, val scale: Float, val signs: FloatArray, val base: Float)

    /** The sponsors in a video of [channel] with these subtitles and this [description]. */
    fun find(transcript: Transcript, description: String, channel: String): List<Skip> {
        if (transcript.lines.size < 20) return emptyList()
        return divide(scores(transcript, description, channel)).map { (from, to) -> Skip(from * STEP, to * STEP) }
            .filter { it.to - it.from in 10.0..420.0 }
    }

    /** How much each step of the video sounds like a sponsor: above 0 is likely. */
    internal fun scores(transcript: Transcript, description: String, channel: String): FloatArray {
        val steps = steps(transcript)
        val far = FloatArray(steps.size)
        val near = FloatArray(steps.size)
        val signs = signs(steps, description, channel)
        for (i in steps.indices) {
            far[i] = score(wide, steps, i, 2, signs[i])
            near[i] = score(close, steps, i, 0, signs[i])
        }
        return around(far, near)
    }

    private fun score(scores: Scores, steps: List<List<String>>, at: Int, reach: Int, signs: FloatArray): Float {
        val found = HashMap<Int, Float>()
        fun add(key: String, weight: Float) = found.merge(place(key), weight, ::maxOf)
        for (offset in -reach..reach) {
            val words = steps.getOrNull(at + offset) ?: continue
            val weight = when (abs(offset)) { 0 -> 1f; 1 -> 0.6f; else -> 0.35f }
            words.forEachIndexed { index, original ->
                val word = if (original.all(Char::isDigit)) "#" else original
                val sound = sound(word)
                add(word, weight)
                if (sound.length >= 3) add("=$sound", weight)
                val next = words.getOrNull(index + 1) ?: return@forEachIndexed
                add("$word $next", weight)
                val nextSound = sound(next)
                if (sound.length >= 2 && nextSound.length >= 2) add("=$sound $nextSound", weight)
            }
        }
        val length = sqrt(found.values.sumOf { (it * it).toDouble() }).toFloat().takeIf { it > 0 } ?: 1f
        var sum = scores.base
        for ((place, value) in found) sum += value / length * 3 * scores.words[place] * scores.scale
        scores.signs.forEachIndexed { index, weight -> sum += weight * signs[index] * 1.5f }
        return sum
    }

    /** The scores before and after each step, near and far, show where a sponsor starts and ends. */
    private fun around(far: FloatArray, near: FloatArray): FloatArray {
        val n = far.size
        val sums = FloatArray(n + 1).also { for (i in 0 until n) it[i + 1] = it[i] + far[i] }
        val sorted = far.sortedArray()
        val best = sorted.last()
        val bestFew = sorted.takeLast(min(n, 6)).average().toFloat()
        return FloatArray(n) { i ->
            fun average(a: Int, b: Int): Float {
                val from = (i + a).coerceIn(0, n)
                val to = (i + b).coerceIn(0, n)
                return if (to > from) (sums[to] - sums[from]) / (to - from) else NOTHING
            }
            fun highest(a: Int, b: Int): Float {
                val from = max(0, i + a)
                val to = min(n, max(1, i + b))
                return if (to > from) (from until to).maxOf { far[it] } else NOTHING
            }
            val before = highest(-12, 0)
            val after = highest(1, 13)
            val first = floatArrayOf(
                far[i], average(-1, 2), average(-3, 0), average(1, 4), average(-8, -2), average(3, 9), average(-20, -8), average(9, 21),
                before, after, min(before, after), max(before, after), best, bestFew,
            )
            val second = FloatArray(9) { near.getOrElse(i + it - 4) { NOTHING } }
            var sum = edgesBase
            var place = 0
            for (group in arrayOf(first, second)) {
                for (square in booleanArrayOf(false, true)) for (value in group) {
                    val small = value.coerceIn(-8f, 8f) / 3
                    sum += edges[place++] * if (square) max(small, 0f).let { it * it } else small
                }
            }
            sum
        }
    }

    /** The division with the highest total. Every change between the two kinds costs something, so a single odd sentence changes nothing. */
    private fun divide(scores: FloatArray): List<Pair<Int, Int>> {
        var ordinary = 0f
        var sponsor = -CHANGE
        val cameFromSponsor = Array(scores.size) { BooleanArray(2) }
        scores.forEachIndexed { i, score ->
            cameFromSponsor[i][0] = ordinary < sponsor - CHANGE
            cameFromSponsor[i][1] = sponsor >= ordinary - CHANGE
            val nextOrdinary = max(ordinary, sponsor - CHANGE)
            sponsor = max(sponsor, ordinary - CHANGE) + score - CAUTION
            ordinary = nextOrdinary
        }
        val found = ArrayDeque<Pair<Int, Int>>()
        var inside = ordinary < sponsor - CHANGE
        var end = scores.size
        for (i in scores.indices.reversed()) {
            val before = cameFromSponsor[i][if (inside) 1 else 0]
            if (inside && !before) found.addFirst(i to end)
            if (!inside && before) end = i
            if (inside && before && i == 0) found.addFirst(0 to end)
            inside = before
        }
        return found
    }

    companion object {
        /** The subtitles in the language of the video itself. Dubbed videos have automatic ones in other languages too, and people write better ones. */
        fun spoken(details: VideoDetails): Subtitles? {
            fun Subtitles.main() = language.substringBefore('-')
            val language = details.audio.firstOrNull { it.isOriginal }?.language?.substringBefore('-')
            val automatic = details.subtitles.filter { it.automatic }.let { all -> all.firstOrNull { it.main() == language } ?: all.firstOrNull() }
            val main = automatic?.main() ?: language ?: return details.subtitles.firstOrNull()
            return details.subtitles.firstOrNull { !it.automatic && it.main() == main } ?: automatic ?: details.subtitles.firstOrNull()
        }

        /** Loads what is said in a video and finds its sponsors. Short videos are left alone: they rarely have one, and say too little to be sure. */
        fun listen(source: VideoSource, details: VideoDetails, description: String): List<Skip> {
            if (details.isLive || details.durationSeconds < 120) return emptyList()
            val subtitles = spoken(details) ?: return emptyList()
            return learned.find(Transcript.parse(source.subtitleText(subtitles)), description, details.channel)
        }

        private const val STEP = 5.0
        private const val CHANGE = 1.5f
        /** Skipping a part of the real video is worse than showing a sponsor. */
        private const val CAUTION = 0.5f
        private const val NOTHING = -4f
        private const val PLACES = 1 shl 15

        /** What was learned, from the file next to this class. */
        val learned: SponsorFinder by lazy {
            DataInputStream(SponsorFinder::class.java.getResourceAsStream("/youthoob/core/sponsors.bin")!!.buffered()).use { file ->
                fun floats() = FloatArray(file.readInt()) { file.readFloat() }
                fun scores() = Scores(ByteArray(PLACES).also(file::readFully), file.readFloat(), floats(), file.readFloat())
                SponsorFinder(scores(), scores(), floats(), file.readFloat())
            }
        }

        private val Brackets = Regex("\\[[^\\]]*]")
        private val NoWord = Regex("[^\\p{L}\\p{N}_%.\\u0900-\\u097F]+")
        private val Devanagari = Regex("[\\u0900-\\u097F]")

        private fun words(text: String) = text.lowercase().replace('’', '\'').replace(Brackets, " ").replace(NoWord, " ").trim().split(' ').filter { it.isNotEmpty() }

        /** The words in equal steps of time, because lines of subtitles differ in length. */
        private fun steps(transcript: Transcript): List<List<String>> {
            val lines = transcript.lines
            val steps = List(((lines.last().seconds + 4) / STEP).toInt() + 1) { mutableListOf<String>() }
            lines.forEachIndexed { index, line ->
                val end = min(lines.getOrNull(index + 1)?.seconds ?: (line.seconds + 3), line.seconds + 8)
                val words = words(line.text)
                words.forEachIndexed { place, word ->
                    steps[((line.seconds + (end - line.seconds) * place / words.size) / STEP).toInt().coerceIn(0, steps.lastIndex)] += word
                }
            }
            return steps
        }

        private fun place(key: String) = (CRC32().apply { update(key.toByteArray()) }.value and (PLACES - 1L)).toInt()

        private val Consonants = "कखगघङचछजझञटठडढणतथदधनपफबभमयरलवशषसहंँ".zip("kkggnccjjnttddnttddnpfbbmyrlvsssh" + "nn").toMap()
        private val SoftC = Regex("c(?=[aoulrkt])")
        private val SilentW = Regex("w(?![aeiou])")
        private val Vowels = Regex("[aeiou0-9_.]")
        private val Double = Regex("(.)\\1")

        /** The consonants of a word, about the same for a word in English and in Hindi letters. */
        internal fun sound(word: String): String {
            val letters = if (Devanagari.containsMatchIn(word)) word.mapNotNull { Consonants[it] }.joinToString("")
            else word.replace("ph", "f").replace("sh", "s").replace("th", "t").replace("ch", "c").replace("ck", "k").replace("x", "ks")
                .replace(SoftC, "k").replace(SilentW, "").replace('q', 'k').replace('z', 'j').replace('w', 'v').replace(Vowels, "")
            return letters.replace(Double, "$1")
        }

        private val Thanks = Regex(
            "\\b(our|today s|todays|the|a|channel|video s|running|longtime|amazing|my|next) sponsors?\\b(?! block)|\\bfor sponsoring\\b|\\bsponsored by\\b|" +
                "\\bsponsor of (this|today)|brought to you by|in partnership with|paid (promotion|partnership)|स्प[ॉोां]*न्?स[रड]|प्रायोजित",
        )
        private val Offer = Regex(
            "links? .{0,25}(description|below|bio|pinned)|linked .{0,15}(below|description)|(using|use|click|clicking|visit|follow|through|with|at) (my|our|the|this|that) (link|code)|" +
                "(promo|discount|coupon|offer|referral|checkout) code|\\b(use|with|using) (the )?code\\b|\\d+ ?(%|percent) off|free trial|sign up (now|today|for|at|using)|" +
                "\\bdot com\\b|\\w\\.(com|dev|gg|io|org|tv|co)\\b|get started (today|for free|at|now)|book a demo|" +
                "लिंक .{0,40}(डिस्क्रि|नीचे|कमेंट|बायो)|(डिस्क्रि|नीचे|कमेंट).{0,30}लिंक|(कोड|कूपन) .{0,25}(यूज|इस्तेमाल|लगा|अप्लाई|डाल)|डाउनलोड .{0,20}(कर|लिंक)|(परसेंट|%) .{0,12}(ऑफ|डिस्काउंट|बोनस)",
        )
        private val OfferWords = Regex("डिस्क्रिप्शन|डिस्काउंट|कूपन|कोड|डाउनलोड|साइन अप|लिंक|ऑफ है|% ऑ|description|discount|coupon|promo|sign up|download")

        /** Signs of a sponsor that are more than words: the brands and offers from the description, codes, and the place in the video. */
        private fun signs(steps: List<List<String>>, description: String, channel: String): List<FloatArray> {
            val n = steps.size
            val brands = brands(description, channel)
            val brandSounds = brands.map(::sound).filter { it.length >= 4 }.toSet()
            val offered = description.split('\n').filter { it.isNotBlank() }.take(4)
                .flatMap { line -> Regex("[a-z]{4,}").findAll(line.lowercase().replace(Regex("https?://\\S+"), " ")).map { it.value } }
                .filter { it !in Common }.map(::sound).filter { it.length >= 3 }.toSet()
            val texts = steps.map { it.joinToString(" ") }
            val named = IntArray(n) { i -> steps[i].count { it in brands || Devanagari.containsMatchIn(it) && sound(it) in brandSounds } }
            val described = IntArray(n) { i -> steps[i].map(::sound).toSet().count { it in offered } }
            val codes = BooleanArray(n) { i -> steps[i].any { word -> word.any { it in 'a'..'z' } && word.any { it in '0'..'9' } } }
            val thanks = BooleanArray(n) { Thanks.containsMatchIn(texts[it]) }
            val offers = BooleanArray(n) { Offer.containsMatchIn(texts[it]) }
            val offerWords = IntArray(n) { OfferWords.findAll(texts[it]).count() }
            val allNamed = named.sum()
            val allDescribed = described.sum()
            fun IntArray.within(from: Int, to: Int) = (max(0, from) until min(n, to)).sumOf { this[it] }.toFloat()
            fun BooleanArray.within(from: Int, to: Int) = if ((max(0, from) until min(n, to)).any { this[it] }) 1f else 0f
            return List(n) { i ->
                val namedHere = named.within(i - 9, i + 10)
                val describedHere = described.within(i - 9, i + 10)
                floatArrayOf(
                    min(3f, named.within(i - 2, i + 3)) / 3, if (allNamed > 0) min(1f, namedHere / 4) * namedHere / allNamed else 0f, if (allNamed > 0) 1f else 0f,
                    offers.within(i - 2, i + 3), offers.within(i - 9, i + 10), thanks.within(i - 1, i + 2), thanks.within(i - 9, i + 1), if (i * STEP < 20) 1f else 0f,
                    min(4f, described.within(i - 2, i + 3)) / 4, min(6f, describedHere) / 6, describedHere / max(1, allDescribed), codes.within(i - 9, i + 10),
                    (i + 0.5f) / n, if (i * STEP >= n * STEP - 90) 1f else 0f, min(3f, offerWords.within(i - 2, i + 3)) / 3, min(5f, offerWords.within(i, i + 12)) / 5,
                )
            }
        }

        private val Common = "this that with from your video link links http https have will more about here they their what when then than also offer terms conditions visit check download code first full list view".split(' ').toSet()
        private val NoBrand = ("youtube youtu instagram facebook fb twitter x tiktok discord twitch kick reddit threads snapchat linkedin whatsapp telegram patreon spotify apple soundcloud bandcamp google goo maps gmail " +
            "wikipedia linktr linktree paypal floatplane steamcommunity epidemicsound artlist premiumbeat pexels github amazon amzn bit tinyurl lmg geni howl shop store merch playlist app apps adjust onelink " +
            "www com net org co in uk gg ly to the get try use join visit download check free here this video link go").split(' ').toSet()
        private val Links = Regex("https?://\\S+|\\b[\\w-]+\\.(?:com|dev|io|gg|co|app|net|org)(?:/\\S*)?")
        private val NoLetter = Regex("[^\\p{L}\\p{N}_]")
        private val Invitation = Regex("\\b(?:get|try|download|install|thanks to|to|trial of|with|visit)\\s+([A-Z][\\w.]{2,})", RegexOption.IGNORE_CASE)
        private val Credit = Regex("(?:thanks to|shout ?out to|sponsored by)\\s+([A-Z]\\w+)", RegexOption.IGNORE_CASE)

        /** Names of companies that the description links to or thanks. The channel's own pages don't count. */
        internal fun brands(description: String, channel: String): Set<String> {
            val own = channel.lowercase().replace(NoLetter, "")
            val ownStart = own.take(5)
            val found = mutableSetOf<String>()
            for (line in description.split('\n').take(25)) for (link in Links.findAll(line)) {
                val host = link.value.substringAfter("//").takeWhile { it !in "/?#" }.lowercase().substringBefore(':')
                for (part in host.split('.').filter { it !in NoBrand }) {
                    val name = part.replace(NoLetter, "")
                    if (name.length >= 3 && name !in own && (ownStart.isEmpty() || ownStart !in name) && name !in setOf("ltt", "lttstore", "linustechtips")) found += name
                }
                for (match in Invitation.findAll(line.substring(0, link.range.first))) {
                    val name = match.groupValues[1].replace(NoLetter, "")
                    if (name.firstOrNull()?.isUpperCase() == true && name.lowercase() !in NoBrand && name.lowercase() !in own) found += name.lowercase()
                }
            }
            for (match in Credit.findAll(description.take(1500))) match.groupValues[1].let { if (it[0].isUpperCase()) found += it.lowercase() }
            return found.filter { it.length >= 3 }.toSet()
        }
    }
}
