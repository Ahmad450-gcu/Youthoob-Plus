package youthoob.core.newpipe

import kotlin.test.Test
import kotlin.test.assertIs
import kotlin.test.assertSame
import org.schabi.newpipe.extractor.exceptions.AgeRestrictedContentException
import org.schabi.newpipe.extractor.exceptions.ContentNotAvailableException
import org.schabi.newpipe.extractor.exceptions.ParsingException
import org.schabi.newpipe.extractor.exceptions.PrivateContentException
import org.schabi.newpipe.extractor.exceptions.SignInConfirmNotBotException
import youthoob.core.RefusedException
import youthoob.core.VideoGoneException

class RefusedTest {
    private val source = NewPipeVideoSource()

    @Test
    fun `the extractor's own error for a refusal counts as one`() {
        val said = "YouTube probably temporarily blocked anonymous watch access with this IP , got error LOGIN_REQUIRED: \"Sign in to confirm that you're not a bot\""
        assertIs<RefusedException>(source.meaningOf(SignInConfirmNotBotException(said)))
        assertIs<RefusedException>(source.meaningOf(SignInConfirmNotBotException("Worded in another way")))
        assertIs<RefusedException>(source.meaningOf(ContentNotAvailableException("Sign in to confirm you're not a bot")))
    }

    @Test
    fun `other errors are not refusals`() {
        assertIs<VideoGoneException>(source.meaningOf(PrivateContentException("private")))
        for (error in listOf(AgeRestrictedContentException("Sign in to confirm your age"), ParsingException("changed"))) assertSame(error, source.meaningOf(error))
    }
}
