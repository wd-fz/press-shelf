package org.wd_fz.pressshelf

import io.ktor.client.*
import io.ktor.client.engine.mock.*
import io.ktor.http.*
import kotlinx.coroutines.*
import kotlinx.coroutines.test.runTest
import org.wd_fz.pressshelf.ui.editText
import kotlin.test.*

class ArticleTest {
    @Test
    fun freshDefaultsAndRollingRetention() = runTest {
        Library.open(":memory:").use { db ->
            assertEquals(defaultSources, db.sources().filter { it.enabled }.map { it.id }.toSet())
            val source = db.sources().first { it.enabled }
            val entries = source.parse(rss).articles
            suspend fun accept(a: Article, day: Long) = db.accept(source, Download(source.publication.url,
                Feed("RSS", listOf(a))), day * DAY)
            accept(entries.first(), 1)
            accept(entries.last(), 2)
            accept(entries.last().copy(guid = "new"), 3)
            assertEquals(2, db.search().size)
            assertEquals("new", db.search(Search("Teenage Life")).single().guid)
            db.saveDocument(Document(ArticleContent(Revision("Kept", listOf(Block("Offline"))))))
            db.expire(1, 4 * DAY)
            assertEquals(1, db.search().size)
            db.clearCache(source.id)
            assertEquals("Kept", db.documents().single().revision.title)
        }
    }

    @Test
    fun archivePaginationDatesAndIsolation() = runTest {
        val engine = MockEngine { req ->
            assertEquals("2", req.url.parameters["page"])
            assertEquals("climate & sky", req.url.parameters["search"])
            assertEquals("2010-01-01T00:00:00", req.url.parameters["after"])
            assertEquals("2015-12-31T23:59:59", req.url.parameters["before"])
            assertFalse("content" in req.url.parameters["_fields"].orEmpty())
            if (req.url.host == "science.nasa.gov") respondError(HttpStatusCode.TooManyRequests)
            else respond("""[{"id":41311,"title":{"rendered":"Climate &amp; sky"},"date_gmt":"2011-10-26T17:48:00","link":"https://www.nasa.gov/page"}]""")
        }
        HttpClient(engine).use { client ->
            val request = Search("climate & sky", from = "2010-01-01", until = "2015-12-31")
            val a = withContext(Dispatchers.Default) { ProviderSession(archives[0]).load(client, request, 2) }
            val b = withContext(Dispatchers.Default) { ProviderSession(archives[1]).load(client, request, 2) }
            assertEquals(3, a.next, a.error)
            assertEquals("HTTP 429", b.error)
            assertEquals("Climate & sky", a.hits.single().citation.title)
            assertEquals(1, mergeResults(request, listOf(a.hits, a.hits, b.hits)).size)
        }
    }

    @Test
    fun malformedAndPartialBodiesNeverBecomeDocuments() {
        val item = Article("custom", "one", Citation("Title", "New publisher", "https://press.example/story"))
        assertFailsWith<UserError> {
            extractArticle("<h1>Title</h1><p>Only a preview.</p>".encodeToByteArray(), item, item.citation.url, null, false)
        }
        val content = ArticleContent(Revision("Title", listOf(Block("Some text"))), item.citation)
        assertFailsWith<UserError> { Document(content).validate() }
        assertFailsWith<UserError> { Document(content.authorizedImport(false).copy(complete = false)).validate() }
        assertFailsWith<UserError> { Document(content.authorizedImport(false).copy(id = "other")).validate() }
        assertFailsWith<UserError> { Document(content.authorizedImport(false), Revision("Changed")).validate() }
    }

    @Test
    fun legacyBackupIgnoresObsoleteFieldsAndKeepsOriginalAndRevision() = runTest {
        val citation = Citation("A corrected article", "Journal", "https://journal.example/article")
        val text = ArticleContent(Revision(citation.title, listOf(Block("Latest text"))), citation, permission = Permission.Adapt)
        val doc = Document(text, Revision("For class", listOf(Block("Teacher text"))))
        Library.open(":memory:").use { db ->
            db.saveDocument(doc)
            val json = db.backup().decodeToString()
            assertFalse("\"hash\"" in json)
            val old = json.replace("\"complete\":true", "\"hash\":\"obsolete\",\"complete\":true")
            assertNotEquals(json, old)
            db.deleteDocument(doc.id)
            assertEquals(1, db.restore(old.encodeToByteArray()))
            assertEquals(doc, db.documents().single())
            assertTrue(exportDocx(doc).isNotEmpty())
        }
    }

    @Test
    fun editsMaintainParagraphRunsAndRoundTripWithoutReplacingExistingWork() = runTest {
        val initial = Revision("Test", listOf(Block("One", Style.Heading), Block("Two", marks = listOf(Mark(0, 3, bold = true)))))
        val changed = initial.editText("One\nNew\nTwo").replaceAll("two", "Both")
        assertEquals(3, changed.blocks.size)
        assertEquals(Style.Heading, changed.blocks.first().style)
        assertEquals(Mark(0, 4, bold = true), changed.blocks.last().marks.single())
        val doc = Document(ArticleContent(initial), changed, "tag", "folder", "notes")
        Library.open(":memory:").use { db ->
            db.saveDocument(doc)
            db.save(SavedArticle(sample.parse(rss).articles.first().citation))
            val data = db.backup()
            db.deleteDocument(doc.id)
            assertEquals(1, db.restore(data))
            assertEquals(doc, db.documents().single())
            db.saveDocument(doc.original())
            assertEquals(0, db.restore(data))
            assertFailsWith<UserError> { db.restore("""{"version":3}""".encodeToByteArray()) }
            assertEquals(initial, db.documents().single().revision)
            assertEquals(1, db.saved().size)
        }
    }
}

class SearchCancellationTest {
    @Test
    fun selectionAloneLoadsAnArticleAndCancelsAnObsoleteOpen() = runBlocking {
        val calls = mutableListOf<String>()
        val pending = CompletableDeferred<Unit>()
        val cancelled = CompletableDeferred<Unit>()
        fun hit(id: String) = Article("custom", id, Citation(id, "Site", "https://journal.example/$id"))
        val shelf = Workspace(this, ":memory:", autoIndex = false, providers = emptyList(), reader = { item ->
            calls += item.guid
            if (item.guid == "first") {
                pending.complete(Unit)
                try { awaitCancellation() } finally { cancelled.complete(Unit) }
            }
            ArticleContent(Revision(item.guid, listOf(Block("Body text"))), item.citation)
        })
        try {
            withTimeout(15_000) {
                while (!shelf.ready) delay(20)
                shelf.find(Search("climate"))
                assertTrue(shelf.results.isEmpty())
                assertTrue(calls.isEmpty())
                shelf.select(hit("first"))
                pending.await()
                shelf.select(hit("second"))
                cancelled.await()
                while (shelf.retrieving) delay(20)
                val doc = assertNotNull(shelf.current)
                assertEquals("second", doc.revision.title)
                assertTrue(shelf.documents.isEmpty())
                shelf.saveDocument(doc.copy(content = doc.content.authorizedImport(false)))
                while (shelf.documents.isEmpty()) delay(20)
                shelf.back()
                shelf.configure(shelf.prefs.copy(online = false))
                shelf.select(hit("second"))
                assertEquals(shelf.documents.single(), shelf.current)
                shelf.select(hit("third"))
                assertNull(shelf.current)
                assertTrue(shelf.bodyStatus.startsWith("Offline"))
                assertEquals(listOf("first", "second"), calls)
            }
        } finally { shelf.close() }
    }

    @Test
    fun typingCancelsTheOldPageAndOfflineModeStopsQueries() = runBlocking {
        val started = CompletableDeferred<Unit>()
        val cancelled = CompletableDeferred<Unit>()
        val calls = mutableListOf<String>()
        val provider = object : SearchProvider {
            override val id = "controlled"
            override val name = "Controlled archive"
            override val coverage = "test"
            override suspend fun search(client: HttpClient, request: Search, page: Int): ProviderPage {
                calls.add(request.text)
                if (request.text == "obsolete") {
                    started.complete(Unit)
                    try { awaitCancellation() } finally { cancelled.complete(Unit) }
                }
                return ProviderPage(listOf(Article(id, "one", Citation(request.text, name, "https://example.org/one"))), null)
            }
        }
        val shelf = Workspace(this, ":memory:", autoIndex = false, providers = listOf(provider))
        try {
            withTimeout(15_000) {
                while (!shelf.ready) delay(20)
                shelf.find(Search("obsolete"))
                started.await()
                shelf.find(Search("current"))
                cancelled.await()
                while (shelf.pending.isNotEmpty()) delay(20)
                assertEquals("current", shelf.results.single().citation.title)
                shelf.configure(shelf.prefs.copy(online = false))
                shelf.find(Search("offline"))
                delay(600)
                assertEquals(listOf("obsolete", "current"), calls)
                assertTrue(shelf.documents.isEmpty() && shelf.bookmarks.isEmpty() && shelf.remote.isEmpty())
            }
        } finally { shelf.close() }
    }
}
