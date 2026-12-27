package youthoob.desktop

import youthoob.windows.LiveRelay
import kotlin.test.Test
import kotlin.test.assertEquals

class LiveRelayTest {
    @Test
    fun `keeps the end of a livestream and counts what it left out`() {
        val list = """
            #EXTM3U
            #EXT-X-TARGETDURATION:5
            #EXT-X-MEDIA-SEQUENCE:100
            #EXT-X-DISCONTINUITY-SEQUENCE:7
            #EXT-X-PROGRAM-DATE-TIME:2026-12-25T13:56:00Z
            #EXTINF:5.0,
            https://a
            #EXT-X-DISCONTINUITY
            #EXT-X-DATERANGE:CLASS="CUEPOINT-AD"
            #EXTINF:5.0,
            https://b
            #EXTINF:5.0,
            https://c
            #EXTINF:5.0,
            https://d
        """.trimIndent()
        val expected = """
            #EXTM3U
            #EXT-X-TARGETDURATION:5
            #EXT-X-MEDIA-SEQUENCE:102
            #EXT-X-DISCONTINUITY-SEQUENCE:8
            #EXTINF:5.0,
            https://c
            #EXTINF:5.0,
            https://d
        """.trimIndent()
        assertEquals(expected, LiveRelay.lastPart(list, keep = 2))
    }
}
