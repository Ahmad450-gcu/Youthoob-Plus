package youthoob.core

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class SponsorFinderTest {
    private val story = listOf(
        "The river turned south here a long time ago", "and the town was built on the old bed", "People still find shells in their gardens",
        "In winter the wind comes down from the hills", "so every house has its door on the other side", "My grandfather worked on the first bridge",
        "They carried the stones by hand for two years", "and when the flood came it stood", "You can see the line where the water was",
        "After that nobody wanted to move away", "The school opened again in the spring", "with eleven children and one teacher",
    )
    private val hindiStory = listOf(
        "यह नदी बहुत पहले यहां से दक्षिण की तरफ मुड़ गई थी", "और पुराने रास्ते पर यह गांव बसा", "लोगों को आज भी खेतों में सीप मिलती है",
        "सर्दियों में पहाड़ों से ठंडी हवा आती है", "इसलिए हर घर का दरवाजा दूसरी तरफ है", "मेरे दादाजी ने पहले पुल पर काम किया था",
        "दो साल तक पत्थर हाथ से उठाए गए", "और जब बाढ़ आई तो पुल खड़ा रहा", "पानी कहां तक आया था वह निशान आज भी है",
    )

    private fun transcript(before: List<String>, ad: List<String>) = Transcript(
        (List(100) { before[it % before.size] } + ad + List(100) { before[(it + 5) % before.size] }).mapIndexed { index, text -> TranscriptLine(index * 3.0, text) },
    )

    private fun assertFound(expected: Skip, found: List<Skip>, early: Double = 15.0) {
        assertEquals(1, found.size, "Found $found")
        assertTrue(found[0].from in expected.from - early..expected.from + 15 && found[0].to in expected.to - 15..expected.to + 15, "Found $found instead of $expected")
    }

    @Test
    fun `finds an English sponsor from its start to its end`() {
        val ad = listOf(
            "But first a word from today's sponsor NordVPN", "When you use public wifi anyone can see what you do online", "NordVPN protects your data on all your devices",
            "with one click you can connect to servers in over a hundred countries", "and watch shows that are not available where you live", "It also blocks malware and trackers",
            "I use NordVPN every time I travel", "Right now you get a huge discount on a two year plan", "plus four extra months for free",
            "Go to nordvpn.com/river or click the link in the description", "It is risk free with their 30 day money back guarantee", "Thanks to NordVPN for sponsoring this video",
        )
        val found = SponsorFinder.learned.find(transcript(story, ad), "Get NordVPN's best deal here: https://nordvpn.com/river\n\nA film about a town.", "River Films")
        assertFound(Skip(300.0, 336.0), found)
    }

    @Test
    fun `finds a Hindi sponsor that never says the word`() {
        val ad = listOf(
            "अगर आप विदेश से अपने परिवार को पैसे भेजते हैं", "तो टैप टैप सेंड ऐप आपके बहुत काम आएगा", "इस ऐप पर आपको मिलते हैं बहुत अच्छे एक्सचेंज रेट्स",
            "ऐप खोलो अमाउंट डालो और पैसे सीधा बैंक अकाउंट में", "टैप टैप सेंड से पैसा जल्दी पहुंचता है", "पहली बार भेजने पर मेरा कोड RIVER20 यूज करना",
            "इससे आपको 20 डॉलर्स का बोनस मिलेगा", "ऐप को अभी डाउनलोड करो", "लिंक नीचे डिस्क्रिप्शन में मिल जाएगा", "तो जाकर जरूर ट्राई करना",
        )
        val found = SponsorFinder.learned.find(transcript(hindiStory, ad), "Send money home with Taptap Send: Use promo code RIVER20 https://www.taptapsend.com/en", "River Films")
        // The start is less exact in Hindi. How exact it is on real videos is measured by tools/sponsors/learn.py.
        assertFound(Skip(300.0, 330.0), found, early = 30.0)
    }

    @Test
    fun `leaves a video without a sponsor alone`() {
        assertEquals(emptyList(), SponsorFinder.learned.find(transcript(story, emptyList()), "A film about a town.\nhttps://instagram.com/river", "River Films"))
        assertEquals(emptyList(), SponsorFinder.learned.find(transcript(hindiStory, emptyList()), "", ""))
        assertEquals(emptyList(), SponsorFinder.learned.find(Transcript(emptyList()), "", ""))
    }

    @Test
    fun `words sound the same in both languages`() {
        for ((hindi, english) in listOf("डाउनलोड" to "download", "लिंक" to "link", "कोड" to "code", "बोनस" to "bonus")) assertEquals(SponsorFinder.sound(english), SponsorFinder.sound(hindi))
    }

    @Test
    fun `listens to the language of the video, not to a dubbed one`() {
        fun track(language: String, automatic: Boolean) = Subtitles("http://s/$language$automatic", language, language, automatic)
        fun details(audio: String, vararg tracks: Subtitles) = VideoDetails(
            "id", "Title", "Channel", 600, isLive = false, video = emptyList(), audio = listOf(AudioTrack("u", 128, "opus", "en-US", isOriginal = false), AudioTrack("u", 128, "opus", audio, isOriginal = true)),
            hlsUrl = null, subtitles = tracks.toList(),
        )
        assertEquals("hi", SponsorFinder.spoken(details("hi", track("ar", true), track("en", true), track("hi", true)))?.language)
        assertEquals("http://s/en-GBfalse", SponsorFinder.spoken(details("en-US", track("fr", false), track("en-GB", false), track("en", true)))?.url)
        assertEquals(null, SponsorFinder.spoken(details("en")))
    }
}
