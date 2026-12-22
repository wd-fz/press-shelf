package org.wd_fz.pressshelf

import java.net.SocketTimeoutException
import java.net.UnknownHostException
import javax.net.ssl.SSLHandshakeException
import kotlin.test.Test
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class NetworkMessagesTest {
    @Test
    fun errorsIdentifyTheProblemWithoutLoggingFeedAddresses() {
        val address = "https://private.example/path?key=not-for-a-report"
        val untrusted = networkError(IllegalStateException(SSLHandshakeException(address)))
        assertTrue("certificates" in untrusted)
        assertFalse(address in untrusted)
        assertTrue("server" in networkError(UnknownHostException(address)))
        assertTrue("timed out" in networkError(SocketTimeoutException()))
        assertFalse(address in networkError(Exception(address)))
    }
}
