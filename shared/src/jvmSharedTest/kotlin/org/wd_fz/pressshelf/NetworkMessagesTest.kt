package org.wd_fz.pressshelf

import java.net.ConnectException
import java.net.InetAddress
import java.net.SocketTimeoutException
import java.net.UnknownHostException
import javax.net.ssl.SSLHandshakeException
import kotlinx.coroutines.*
import kotlin.test.*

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

    @Test
    fun vpnDnsAnswersAreRoutableOnlyThroughHostnames() {
        val name = "journal.example"
        val page = "https://$name/story"
        val external = InetAddress.getByName("93.184.216.34")
        for (ip in listOf("198.18.0.22", "198.19.255.3")) {
            val route = InetAddress.getByName(ip)
            assertEquals(listOf(route), ArticleDns.routes(name, listOf(route)))
            assertEquals(page, publicArticleUrl(page))
            assertNull(publicArticleUrl("https://$ip/story"))
            assertNull(publicArticleUrl("//$ip/story", page))
            assertFailsWith<BlockedArticleAddress> { ArticleDns.routes(ip, listOf(route)) }
        }
        for (ip in listOf("127.0.0.1", "10.0.0.2", "192.168.1.1", "172.16.3.4", "169.254.169.254",
            "100.64.0.22", "::1", "fc00::1", "fe80::2")) {
            val local = InetAddress.getByName(ip)
            assertFailsWith<BlockedArticleAddress> { ArticleDns.routes(name, listOf(local)) }
            assertEquals(listOf(external), ArticleDns.routes(name, listOf(local, external)))
        }
    }

    @Test
    fun articleFailureIsActionableAndRetryUsesTheSameResult() = runBlocking {
        val secret = "https://journal.example/story?token=test-secret"
        val cases = listOf(
            UnknownHostException(secret) to "DNS",
            BlockedArticleAddress() to "private network",
            SSLHandshakeException(secret) to "certificates",
            SocketTimeoutException(secret) to "timed out",
            ConnectException(secret) to "proxy",
            IllegalStateException(secret) to "process this page",
            UserError("Article unavailable (HTTP 404).") to "HTTP 404",
        )
        val hit = Article("custom", "story", Citation("Garden", "Journal", secret))
        var index = 0
        val shelf = Workspace(this, ":memory:", autoIndex = false, providers = emptyList(), reader = {
            assertEquals(hit, it)
            if (index < cases.size) throw IllegalStateException("wrapped", cases[index++].first)
            ArticleContent(Revision(it.citation.title, listOf(Block("Complete text"))), it.citation)
        })
        try {
            withTimeout(30_000) {
                while (!shelf.ready) delay(15)
                for ((_, description) in cases) {
                    shelf.select(hit)
                    while (shelf.retrieving) delay(15)
                    assertContains(shelf.bodyStatus, description)
                    assertFalse("test-secret" in shelf.bodyStatus)
                    assertNull(shelf.current)
                    assertEquals(hit, shelf.article)
                }
                shelf.select(hit)
                while (shelf.retrieving) delay(15)
                assertEquals("Complete text", shelf.current?.revision?.blocks?.single()?.text)
                assertTrue(shelf.bodyStatus.isEmpty())
            }
        } finally {
            shelf.close()
        }
    }
}
