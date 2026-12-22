package org.wd_fz.pressshelf

import io.ktor.client.HttpClient
import io.ktor.client.engine.mock.*
import io.ktor.http.*
import kotlinx.coroutines.*
import kotlin.test.*

class GeneralReaderTest {
    private val url = "https://journal.example/vol1/new-article?utm_source=rss"
    private val item = Article("custom", "new", Citation("Growing in the city", "New journal", url))
    private val first = "In an old railway yard, a community garden has been growing since the middle of last summer."
    private val last = "The students found that the flowers attracted more bees to the garden than they had expected."
    private val article = "<article><p>$first</p><p>$last</p></article>"
    private fun read(html: String, source: Article = item) =
        extractArticle(html.encodeToByteArray(), source, source.citation.url, "UTF-8", false)

    @Test
    fun unfamiliarPublisherAndLaterCorrectionsDoNotNeedApproval() {
        val original = read(article)
        assertTrue(original.complete)
        assertEquals(Permission.ReadOnly, original.permission)
        assertEquals("https://journal.example/vol1/new-article", original.id)
        assertEquals(listOf(first, last), original.original.blocks.map { it.text })
        val next = read(article.replace("flowers", "fruit trees"), item.copy(sourceId = "brave"))
        assertTrue(next.complete)
        assertEquals(original.id, next.id)
        assertNotEquals(original.original, next.original)
        assertEquals(last, original.original.blocks.last().text)
    }

    @Test
    fun structureOrderAndExactInlineRangesSurviveCleaning() {
        val html = """
            <html><head><meta property="article:published_time" content="2026-10-02T08:00:00Z"></head>
            <body><nav><span class="author vcard">Wrong name</span></nav>
            <main><article class="tag-news with-sidebar">
            <header><h1>Growing in the city</h1><span class="byline author">Alice Hill</span></header>
            <div class="entry-content no-share" itemprop="articleBody">
                <p>$first</p><aside><p>Buy more seeds!</p></aside>
                <h2 id="sidebar-nav-1">Finding a home</h2>
                <p>Garden &amp; <a href="../garden"><strong>Garden</strong></a>,
                   <a href="/two">Garden</a> <em>again</em>. <a href="javascript:void(0)">Plain text</a></p>
                <p style="display: none">$last</p><div role="navigation">$first</div>
                <ol><li>One</li><li>Two</li></ol><ul><li>Three</li></ul>
                <div class="newsletter">Subscribe</div><div class="ad">Promotion</div>
                <script>location.href='bad'</script><iframe src="/hidden"></iframe>
                <figure><figcaption>Image caption</figcaption></figure><p>$last</p>
            </div><footer>$first</footer></article></main></body></html>
        """
        val content = read(html)
        assertTrue(content.complete)
        assertEquals("Alice Hill", content.citation?.author)
        assertEquals("2026-10-02", content.citation?.published)
        val blocks = content.original.blocks
        assertEquals(listOf(first, "Finding a home", "Garden & Garden, Garden again. Plain text", "One", "Two", "Three", last),
            blocks.map { it.text })
        assertEquals(listOf(Style.Heading, Style.Number, Style.Number, Style.Bullet),
            listOf(blocks[1], blocks[3], blocks[4], blocks[5]).map { it.style })
        assertEquals(listOf(Mark(9, 15, bold = true), Mark(9, 15, url = "https://journal.example/garden"),
            Mark(17, 23, url = "https://journal.example/two"), Mark(24, 29, italic = true)), blocks[2].marks)
        Document(content.authorizedImport(true)).validate()
    }

    @Test
    fun linkedCardsSurroundingAShortArticleCannotOutscoreTheStory() {
        val paragraph = "$first $last $first $last"
        val cards = (1..5).joinToString("") {
            """<a href="/topic/$it"><div><h3>Another topic $it</h3><p>More about the garden. $first…</p></div></a>"""
        }
        val content = read("""<article><div class="entry-content"><p>$paragraph</p></div>
            <section><h2>Keep exploring</h2>$cards</section></article>""")
        assertEquals(listOf(paragraph), content.original.blocks.map { it.text })
        assertTrue(content.complete)
    }

    @Test
    fun unlabelledContainersMixedScriptsPlainTextAndEncoding() {
        val answer = read("""<div><nav>Menu</nav><div><p>$first</p><p>花朵和蜜蜂。 🌻</p>
            <p>$last</p></div><div class="related-stories"><p>$first</p></div></div>""")
        assertEquals(listOf(first, "花朵和蜜蜂。 🌻", last), answer.original.blocks.map { it.text })
        val encoded = "<main><p>Café $first</p><p>$last</p></main>".toByteArray(Charsets.ISO_8859_1)
        assertEquals("Café $first", extractArticle(encoded, item, url, "ISO-8859-1", false).original.blocks.first().text)
        val plain = extractArticle("$first\n\n$last".encodeToByteArray(), item, url, null, true)
        assertEquals(listOf(first, last), plain.original.blocks.map { it.text })
    }

    @Test
    fun separateLeadAndClassNamesThatMentionNavigationStayInBody() {
        val lead = "Students have been looking for a place to grow new plants in the city."
        val body = read("""<main><div class="story-lead"><p>$lead</p></div>
            <section class="story-body"><p>$first</p><h2 id="side-nav-2">Later</h2>
            <div class="comment-content"><p>$last</p></div><p>$first</p></section></main>""")
        assertEquals(listOf(lead, first, "Later", last, first), body.original.blocks.map { it.text })
    }

    @Test
    fun publicStructuredDataIsAFallbackAndCannotOverrideAccessRestrictions() {
        val schema = """<script type="application/ld+json">{"@graph":[{"@type":"Organization"},
            {"@type":"NewsArticle","author":[{"name":"Ada"}],"datePublished":"2024-11-17","articleBody":"$first\n\n$last"}]}</script>"""
        val content = read(schema + "<main></main>")
        assertEquals(listOf(first, last), content.original.blocks.map { it.text })
        assertEquals("Ada", content.citation?.author)
        assertEquals("2024-11-17", content.citation?.published)
        val corrected = read(schema + article.replace("garden", "park"))
        assertContains(corrected.original.blocks.first().text, "park")
        assertFailsWith<UserError> { read(schema.replace("\"articleBody\"", "\"isAccessibleForFree\":false,\"articleBody\"") + article) }
        assertFailsWith<UserError> { read(schema + """<div class="paywall">Subscribe to read</div>""") }
        assertFailsWith<UserError> { read(schema + "<main>Sign in to continue reading.</main>") }
        assertFailsWith<UserError> { read(schema + "<form class='subscribe'>Subscribe to keep reading</form>") }
        assertFailsWith<UserError> { read("<div>Enable JavaScript to view this article and its comments.</div>") }
        assertFailsWith<UserError> { read("<title>Access denied</title>$article") }
        assertFailsWith<UserError> { read("<nav>$first</nav><footer>$last</footer>") }
        assertFailsWith<UserError> { read("$article$article") }
    }

    @Test
    fun partialTextIsLabelledAndNeverExportable() {
        for (html in listOf("<p>$first</p>", "$article<link rel='next' href='page2'>",
            "<article class='excerpt'><p>$first</p><p>$last</p></article>", article.replace("expected.", "expected…"))) {
            val content = read(html)
            assertFalse(content.complete)
            assertFalse(content.editable)
            assertFailsWith<IllegalArgumentException> { content.authorizedImport(true) }
            assertFailsWith<UserError> { exportDocx(Document(content)) }
        }
    }

    @Test
    fun optionalSearchAcceptsUnlistedPublishersAndKeepsItsTokenAtTheApi() = runBlocking {
        val domain = "journal.example"
        assertTrue(isPublisherDomain(domain))
        for (invalid in listOf("", "localhost", "site.local", "site.internal", "127.0.0.1",
            "user@journal.example", "https://journal.example", "journal.example/news", "x..example", "a.b example.org"))
            assertFalse(isPublisherDomain(invalid), invalid)
        val engine = MockEngine { request ->
            when (request.url.host) {
                "api.search.brave.com" -> {
                    assertEquals("site:$domain garden", request.url.parameters["q"])
                    assertEquals("test-token", request.headers["X-Subscription-Token"])
                    respond("""{"web":{"results":[{"url":"$url","title":"Garden"},
                        {"url":"https://$domain.example.org/other","title":"Other site"}]}}""")
                }
                domain -> {
                    assertNull(request.headers["X-Subscription-Token"])
                    respond(article, headers = headersOf(HttpHeaders.ContentType, "text/html"))
                }
                else -> fail("Unexpected host")
            }
        }
        HttpClient(engine) { followRedirects = false }.use { client ->
            val result = Brave("test-token", domain).search(client, Search("garden"), 1).hits.single()
            assertEquals(url, result.citation.url)
            val text = retrieveArticle(client, result)
            assertTrue(text.complete)
            assertEquals(listOf(first, last), text.original.blocks.map { it.text })
        }
    }

    @Test
    fun relativeRedirectUsesFinalAddressAndNeverPassesSearchToken() = runBlocking {
        var requests = 0
        val engine = MockEngine { request ->
            assertNull(request.headers["X-Subscription-Token"])
            assertNull(request.headers[HttpHeaders.Authorization])
            when (++requests) {
                1 -> respondRedirect("/public/second")
                2 -> respond(article.replace("bees", "<a href='bees'>bees</a>"),
                    headers = headersOf(HttpHeaders.ContentType, "text/html; charset=UTF-8"))
                else -> fail("Unexpected network request")
            }
        }
        HttpClient(engine) { followRedirects = false }.use { client ->
            val content = retrieveArticle(client, item)
            assertEquals("https://journal.example/public/second", content.provenance)
            assertEquals("https://journal.example/public/bees", content.original.blocks.last().marks.single().url)
            assertEquals(item.citation.key, content.id)
            assertEquals(2, requests)
        }
    }

    @Test
    fun insecureRedirectsLoopsAndInvalidPagesFailSafely() = runBlocking {
        for (address in listOf("http://journal.example/news", "file:///article", "https://user@example.org/",
            "https://127.0.0.1/", "https://[::1]/", "https://localhost/", "https://169.254.169.254/", url)) {
            val engine = MockEngine { respondRedirect(address) }
            HttpClient(engine) { followRedirects = false }.use { client ->
                assertFailsWith<UserError> { retrieveArticle(client, item) }
                assertEquals(1, engine.requestHistory.size)
            }
        }
        for (status in listOf(206, 401, 403, 404, 429, 503)) {
            HttpClient(MockEngine { respond(article, HttpStatusCode.fromValue(status)) }).use { client ->
                assertFailsWith<UserError> { retrieveArticle(client, item) }
            }
        }
        for (headers in listOf(headersOf(HttpHeaders.ContentType, "application/pdf"),
            headersOf(HttpHeaders.ContentLength, "4194305"))) {
            HttpClient(MockEngine { respond(article, headers = headers) }).use { client ->
                assertFailsWith<UserError> { retrieveArticle(client, item) }
            }
        }
        HttpClient(MockEngine { respond(ByteArray(4 * 1024 * 1024 + 1)) }).use { client ->
            assertFailsWith<UserError> { retrieveArticle(client, item) }
        }
        Unit
    }
}
