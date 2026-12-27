package youthoob.core

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class TranscriptTest {
    private val written = Transcript.parse(
        """
        WEBVTT
        Kind: captions
        Language: en

        00:00:01.360 --> 00:00:03.040
        [♪♪♪]

        00:00:22.640 --> 00:00:26.960
        ♪ You know the rules
        and so do I ♪

        00:00:43.000 --> 00:00:45.120
        ♪ Never gonna give you up ♪

        00:00:45.200 --> 00:00:47.080 align:start position:0%
        Don&#39;t let the café &amp; friends down

        01:00:45.200 --> 01:00:47.080
        ♪ Never gonna give you up ♪
        """.trimIndent(),
    )

    @Test
    fun `reads lines and their times`() {
        assertEquals(listOf(1.36, 22.64, 43.0, 45.2, 3645.2), written.lines.map { it.seconds })
        assertEquals("♪ You know the rules and so do I ♪", written.lines[1].text)
        assertEquals("Don't let the café & friends down", written.lines[3].text)
    }

    @Test
    fun `finds words however they are typed, also across lines`() {
        assertEquals(listOf(2, 4), written.find("never GONNA"))
        assertEquals(listOf(3), written.find("dont let the cafe"))
        assertEquals(listOf(2), written.find("give you up don't let"))
        assertEquals(listOf(1), written.find("rules and"))
        assertEquals(emptyList(), written.find("banana"))
        assertEquals(emptyList(), written.find(" ♪ "))
        val arabic = Transcript(listOf(TranscriptLine(0.0, "الْحَمْدُ لِلَّهِ")))
        assertEquals(listOf(0), arabic.find("الحمد لله"))
    }

    @Test
    fun `knows the line being said`() {
        assertEquals(listOf(-1, 0, 1, 1, 2, 4), listOf(0.0, 1.36, 22.64, 40.0, 43.0, 9999.0).map(written::lineAt))
        assertEquals(-1, Transcript(emptyList()).lineAt(5.0))
    }

    @Test
    fun `automatic subtitles do not repeat every line`() {
        val spoken = Transcript.parse(
            "WEBVTT\n\n00:00:00.080 --> 00:00:02.389 align:start position:0%\n \nhello<00:00:00.400><c> and</c><00:00:00.500><c> welcome</c>\n\n" +
                "00:00:02.389 --> 00:00:02.399 align:start position:0%\nhello and welcome\n \n\n" +
                "00:00:02.399 --> 00:00:04.000 align:start position:0%\nhello and welcome\nback<00:00:03.000><c> everyone</c>\n\n" +
                "00:00:04.000 --> 00:00:04.010 align:start position:0%\nback everyone\n \n",
        )
        assertEquals(listOf(TranscriptLine(0.08, "hello and welcome"), TranscriptLine(2.399, "back everyone")), spoken.lines)
        assertEquals(listOf(0), spoken.find("welcome back"))
    }

    @Test
    fun `dislikes are read, and a video nobody knows has none`() {
        assertEquals(524446, ReturnYouTubeDislike.parse("""{"id":"x","likes":19599836,"rawDislikes":6782,"dislikes":524446}"""))
        assertEquals(0, ReturnYouTubeDislike.parse("""{"rawDislikes":0,"dislikes":0}"""))
        assertNull(ReturnYouTubeDislike.parse("""{"rawDislikes":null,"dislikes":0}"""))
    }
}
