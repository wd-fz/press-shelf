package org.wd_fz.pressshelf

import io.ktor.client.HttpClient
import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.respond
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpStatusCode
import io.ktor.http.headersOf
import kotlinx.coroutines.delay
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class DiscoveryTest {
    @Test
    fun rssNamedZonesKeepTheCorrectUtcDate() {
        fun published(time: String) = sample.parse(
            rss.replace("10:30:00 +0000", time)
        ).articles.first().citation.published
        assertEquals("2026-03-15", published("19:30:00 EST"))
        assertEquals("2026-03-14", published("19:30:00 EDT"))
        assertEquals("2026-03-14", published("19:30:00 UTC"))
        assertNull(published("19:30:00 UNKNOWN"))
    }

    @Test
    fun builtInFeedsAreDistinctOptInAndCategorized() = runTest {
        assertEquals(publications.size, publications.map { it.id }.toSet().size)
        assertEquals(publications.size, publications.map { canonicalUrl(it.url) }.toSet().size)
        assertTrue(publications.all { it.url.startsWith("https://") && it.coverage.isNotBlank() })
        assertEquals(FeedTopic.entries.toSet() - FeedTopic.Custom, publications.map { it.topic }.toSet())
        Library.open(":memory:", defaults = false).use { db ->
            assertEquals(publications, db.sources().map { it.publication })
            assertTrue(db.sources().none { it.enabled || it.previewAllowed || it.custom })
            db.addSource("Campus radio", "https://example.org/radio.xml")
            assertEquals(FeedTopic.Custom, db.sources().single { it.custom }.publication.topic)
        }
    }

    @Test
    fun metadataOnlyByDefaultAndInertSummariesOnRequest() {
        val feed = sample.parse(rss)
        assertEquals("RSS", feed.format)
        assertEquals(2, feed.articles.size)
        val first = feed.articles.first()
        assertEquals("Inside the museum & its garden", first.citation.title)
        assertEquals("Jane Doe", first.citation.author)
        assertEquals("https://example.org/visit?id=75", first.citation.key)
        assertEquals("Preview only", first.preview)
        assertEquals("2026-03-14", first.citation.published)
        assertEquals("2026-02-01", feed.articles.last().citation.published)
        assertFalse(feed.toString().contains("NEVER EXPORT"))
        val limited = sample.copy(previewAllowed = false).parse(rss)
        assertTrue(limited.articles.all { it.preview.isEmpty() && it.use == Use.Link })
        val long = rss.replace("Preview only", "x".repeat(481))
        assertEquals("", sample.parse(long).articles.first().preview)
    }

    @Test
    fun atomUnderstandsRelativeLinksDatesAndRights() {
        val feed = second.parse(atom)
        assertEquals("Atom", feed.format)
        val first = feed.articles.first()
        assertEquals("John Doe", first.citation.author)
        assertEquals("All rights reserved", first.citation.rights)
        assertEquals("2026-03-14", first.citation.published)
        assertEquals("A preview.", first.preview)
        assertEquals("Archaeology", first.topics)
        assertEquals("https://example.org/visit?id=75", first.citation.url)
        assertEquals("https://example.org/rivers", feed.articles.last().citation.url)
        assertFalse(feed.toString().contains("ANOTHER BODY"))
    }

    @Test
    fun rejectsUnsafeMalformedEmptyAndOversizedFeeds() {
        listOf(
            "<!DOCTYPE rss [<!ENTITY x SYSTEM 'file:///invalid'>]><rss>&x;</rss>",
            "<!DOCTYPE rss SYSTEM 'https://example.org'><rss/>",
            "<html>Blocked</html>", "<rss><channel/></rss>", "<rss>oops", "<rss>\u0000</rss>",
            "<rss>" + "<deep>".repeat(49), "x".repeat(MAX_FEED_BYTES.toInt() + 1),
        ).forEach { assertFailsWith<UserError> { sample.parse(it) } }
        listOf("", "file:///thing", "mailto:user", "https://u:p@site.test", "https://a.test/\nlink", "javascript:run()")
            .forEach { assertNull(webLink(it)) }
    }

    @Test
    fun sharedFtsFixtureRanksDeduplicatesAndFilters() = runTest {
        Library.open(":memory:", defaults = false).use { db ->
            assertTrue(db.sources().none { it.enabled })
            assertTrue(db.saved().isEmpty() && db.search().isEmpty() && db.documents().isEmpty())
            db.load(sample, rss)
            db.load(second, atom)
            db.load(sample, rss)
            assertEquals(3, db.search().size)
            val hits = db.search(Search("museum"))
            assertEquals(2, hits.size)
            assertEquals("https://example.org/visit?id=75", hits.first().citation.key)
            assertEquals("Wildlife habitat", hits.last().citation.title)
            assertEquals(1, db.search(Search("Teenage Life")).size)
            assertTrue(db.search(Search("Teenage Life", omitted = setOf("teenagers"))).isEmpty())
            assertEquals(1, db.search(Search("Cultural Heritage", sourceId = sample.id)).size)
            assertEquals(2, db.search(Search(sourceId = sample.id)).size)
            assertEquals(1, db.search(Search(use = Use.Link)).size)
            assertEquals(2, db.search(Search(use = Use.Preview)).size)
            assertEquals(2, db.search(Search(period = Period.Week), 1_773_576_000_000).size)
            assertTrue(db.search(Search("!!!")).isEmpty())
            assertTrue(db.search(Search("""():"qq" NEAR* OR -xxx""")).isEmpty())
            assertTrue(db.documents().isEmpty())
        }
    }

    @Test
    fun newerSnapshotReplacesGuidAndDoesNotEraseUserWork() = runTest {
        Library.open(":memory:", defaults = false).use { db ->
            db.load(sample, rss)
            val c = db.search(Search("garden")).single().citation
            val item = SavedArticle(c, Notes("My introduction"))
            db.save(item)
            db.save(SavedArticle(c))
            val draft = Document(ArticleContent(Revision("My article", listOf(Block("My text")))))
            db.saveDocument(draft)
            db.load(sample, rss.replace("garden", "park").replace("id=75", "id=76"))
            assertEquals(2, db.search().size)
            assertTrue(db.search(Search("garden")).isEmpty())
            assertTrue(db.search(Search("park")).single().citation.url.contains("76"))
            db.allowPreviews(sample.id, false)
            assertTrue(db.search(Search("preview")).isEmpty())
            db.clearCache(sample.id)
            assertTrue(db.search().isEmpty())
            assertNull(db.sources().first().etag)
            assertEquals(item, db.saved().single())
            db.unsave(c.key)
            assertEquals(draft, db.documents().single())
            db.deleteDocument(draft.id)
            assertTrue(db.documents().isEmpty())
        }
    }

    @Test
    fun conditionalRequestsAndBrokenFeedIsolation() = runTest {
        var turn = 0
        val client = HttpClient(MockEngine) {
            followRedirects = false
            engine {
                addHandler { req ->
                    if (req.url.host.contains("smithsonian")) {
                        respond("unavailable", HttpStatusCode.ServiceUnavailable)
                    } else when (turn) {
                        0 -> respond(rss, headers = headersOf(
                            HttpHeaders.ETag to listOf("abc"),
                            HttpHeaders.LastModified to listOf("Sat, 14 Mar 2026 10:30:00 GMT"),
                        ))
                        1 -> {
                            assertEquals("abc", req.headers[HttpHeaders.IfNoneMatch])
                            assertEquals("Sat, 14 Mar 2026 10:30:00 GMT", req.headers[HttpHeaders.IfModifiedSince])
                            respond("", HttpStatusCode.NotModified)
                        }
                        2 -> respond("<not-a-feed/>")
                        3 -> respond("bad", headers = headersOf(HttpHeaders.ContentLength, "9999999"))
                        else -> respond("x".repeat(MAX_FEED_BYTES.toInt() + 1))
                    }
                }
            }
        }
        Refresh(client).use { refresh ->
            Library.open(":memory:", defaults = false).use { db ->
                db.enable(sample.id, true)
                db.enable(second.id, true)
                repeat(5) {
                    turn = it
                    val status = refresh.run(db)
                    assertTrue(status[1].error.orEmpty().contains("503"))
                    assertEquals(it == 1, status.first().unchanged)
                    assertEquals(it >= 2, status.first().error != null)
                    assertEquals(2, db.search().size)
                    assertEquals("abc", db.sources().first().etag)
                }
            }
        }
    }

    @Test
    fun slowSourceHasItsOwnTimeout() = runTest {
        val client = HttpClient(MockEngine) {
            engine {
                addHandler { req ->
                    if (req.url.host.contains("smithsonian")) delay(30_000)
                    respond(rss)
                }
            }
        }
        Refresh(client, deadlineMillis = 2_000).use { refresh ->
            Library.open(":memory:", defaults = false).use { db ->
                db.enable(sample.id, true)
                db.enable(second.id, true)
                val result = refresh.run(db)
                assertTrue(result.last().error.orEmpty().contains("timed out"))
                assertNull(result.first().error)
                assertEquals(2, db.search().size)
            }
        }
    }

    @Test
    fun customFeedAndManualCitationValidation() = runTest {
        Library.open(":memory:", defaults = false).use { db ->
            assertFailsWith<UserError> { db.addSource("local", "file:///tmp/test") }
            db.addSource("School", "https://school.example/feed")
            assertFailsWith<UserError> { db.addSource("Again", "https://SCHOOL.example/feed/") }
            val custom = db.sources().last()
            assertTrue(custom.custom && custom.enabled)
            db.removeSource(custom.id)
            assertTrue(db.sources().none { it.custom })
            val manual = Citation("Teacher's choice", "School", "https://school.example/story")
            assertFailsWith<UserError> { db.save(SavedArticle(manual.copy(published = "2026-02-29"))) }
            db.save(SavedArticle(manual))
            assertEquals(manual, db.saved().single().citation)
        }
    }
}
