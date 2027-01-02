package youthoob.core

import java.io.IOException
import java.net.ConnectException
import java.net.SocketException
import java.net.SocketTimeoutException
import java.net.UnknownHostException
import kotlin.test.Test
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class ConnectionLossTest {
    @Test
    fun `a lost connection is told apart from a video that cannot play`() {
        for (lost in listOf(ConnectException(), SocketException("Connection reset"), SocketTimeoutException(), UnknownHostException())) {
            assertTrue(isConnectionLoss(lost))
            assertTrue(isConnectionLoss(IOException("wrapped", lost)))
        }
        assertFalse(isConnectionLoss(IOException("This video is private")))
        assertFalse(isConnectionLoss(IllegalStateException()))
    }
}
