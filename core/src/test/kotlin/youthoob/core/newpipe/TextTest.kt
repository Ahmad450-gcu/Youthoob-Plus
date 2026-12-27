package youthoob.core.newpipe

import kotlin.test.Test
import kotlin.test.assertEquals

class TextTest {
    @Test
    fun `decodes the codes in YouTube's text once`() {
        assertEquals("who's <3 \"A&B\" 😀 &unknown; &lt;", decodeEntities("who&apos;s &lt;3 &quot;A&amp;B&quot; &#x1F600; &unknown; &amp;lt;"))
        assertEquals("it's", decodeEntities("it&#39;s"))
    }
}
