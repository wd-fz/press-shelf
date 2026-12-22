package org.wd_fz.pressshelf

import io.ktor.client.HttpClient
import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.respond
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpStatusCode
import io.ktor.http.headersOf
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class RetentionTest {
    @Test
    fun validatorsAreOnlySentToThePreviousFinalUrl() = runTest {
        val final = "https://feeds.example.org/school"
        var round = 0
        val client = HttpClient(MockEngine) {
            followRedirects = false
            engine {
                addHandler { request ->
                    if (request.url.toString() == final) {
                        if (round == 0) {
                            respond(rss, headers = headersOf(HttpHeaders.ETag, "version-1"))
                        } else {
                            assertEquals("version-1", request.headers[HttpHeaders.IfNoneMatch])
                            respond("", HttpStatusCode.NotModified)
                        }
                    } else {
                        assertNull(request.headers[HttpHeaders.IfNoneMatch])
                        val target = when (round) {
                            2 -> "http://feeds.example.org/school"
                            3 -> "/circle"
                            else -> final
                        }
                        respond("", HttpStatusCode.Found, headersOf(HttpHeaders.Location, target))
                    }
                }
            }
        }

        Refresh(client).use { refresh ->
            Library.open(":memory:", defaults = false).use { db ->
                db.enable(sample.id, true)
                repeat(4) { i ->
                    round = i
                    val result = refresh.run(db).single()
                    assertEquals(i == 1, result.unchanged)
                    when (i) {
                        2 -> assertTrue(result.error.orEmpty().contains("insecure"))
                        3 -> assertTrue(result.error.orEmpty().contains("Too many redirects"))
                        else -> assertNull(result.error)
                    }
                    val cached = db.sources().first()
                    assertEquals(final, cached.finalUrl)
                    assertEquals("version-1", cached.etag)
                    assertEquals(2, db.search().size)
                }
            }
        }
    }

    @Test
    fun rollingWindowsKeepMetadataAndDoNotRestoreRevokedPreviews() = runTest {
        Library.open(":memory:", defaults = false).use { db ->
            db.load(sample, rss)
            val one = rss.substringBefore("<item><guid>B") + "</channel></rss>"
            db.load(sample, one)
            assertEquals(2, db.search().size)
            assertEquals(1, db.search(Search("teenagers")).size)
            assertEquals(1, db.search(Search("preview")).size)
            val pending = Download(sample.publication.url, sample.parse(rss), "old-permissions")
            db.allowPreviews(sample.id, false)
            db.accept(sample, pending)
            assertTrue(db.search(Search("preview")).isEmpty())
            assertEquals(2, db.search().size)
            assertNull(db.sources().first().etag)
            db.enable(sample.id, false)
            assertTrue(db.search().isEmpty())
            db.enable(sample.id, true)
            assertEquals(2, db.search().size)
            assertFalse(db.sources().first().stale(1_773_576_000_000))
            assertTrue(db.sources().first().stale(1_773_576_000_000 + 31 * DAY))
            db.expire(30, 1_773_576_000_000 + 31 * DAY)
            assertTrue(db.search().isEmpty())
        }
    }

    @Test
    fun aFailedOrEmptySnapshotCannotEraseGoodData() = runTest {
        Library.open(":memory:", defaults = false).use { db ->
            db.load(sample, rss)
            val before = db.search()
            assertFailsWith<UserError> { db.accept(sample, Download(sample.publication.url, Feed("RSS", emptyList()))) }
            val malformed = before.last().copy(citation = before.last().citation.copy(url = "file:/wrong"))
            val overwritten = before.first().copy(citation = before.first().citation.copy(title = "Temporary change"))
            assertFailsWith<UserError> {
                db.accept(sample, Download(sample.publication.url, Feed("RSS", listOf(overwritten, malformed))))
            }
            assertEquals(before, db.search())
            assertTrue(db.search(Search("Temporary")).isEmpty())
        }
    }

    @Test
    fun titlePhrasesThenAllKeywordsBeatRecentPartialAndPreviewHits() = runTest {
        val entries = listOf(
            "Rivers and forests in our town" to "",
            "Forests in the mountains near several rivers" to "",
            "Rivers" to "",
            "Water" to "Rivers and forests",
        )
        val feed = entries.mapIndexed { i, (title, preview) ->
            Article(
                sample.id, "entry-$i",
                Citation(title, "School", "https://school.example/post-$i", published = "2026-03-1$i"),
                preview = preview,
            )
        }
        Library.open(":memory:", defaults = false).use { db ->
            db.enable(sample.id, true)
            db.allowPreviews(sample.id, true)
            db.accept(sample, Download(sample.publication.url, Feed("RSS", feed)))
            val hits = db.search(Search("rivers and forests"))
            assertEquals(entries.map { it.first }.take(2), hits.take(2).map { it.citation.title })
            assertEquals(4, hits.size)
            assertTrue(db.documents().isEmpty())
            assertTrue(db.saved().isEmpty())
        }
    }
    @Test
    fun pilotUsesTheRealRankingsAndOnlySelectedPublicMetadata() = runTest {
        Library.open(":memory:", defaults = false).use { db ->
            db.load(sample, rss)
            db.load(second, atom)
            db.enable(second.id, false)
            db.save(SavedArticle(Citation("Manual secret", "Teacher", "https://private.example/article")))
            db.saveDocument(Document(ArticleContent(Revision("Private lesson"))))
            val snapshot = db.pilotSnapshot(1_773_576_000_000)
            assertEquals(15, snapshot.topics.size)
            assertEquals(2, snapshot.uniqueCount)
            assertEquals(2, snapshot.sources.single().originals.size)
            val worksheet = snapshot.worksheet()
            assertTrue("Inside the museum" in worksheet)
            assertTrue("Cultural Heritage" in worksheet)
            assertTrue("Music" in worksheet && "No matches." in worksheet)
            listOf("Preview only", "NEVER EXPORT", "Smithsonian", "Manual secret", "private.example", "Private lesson").forEach {
                assertFalse(it in worksheet)
            }
            for ((topic, count, citations) in snapshot.topics) {
                val hits = db.search(Search(topic))
                assertEquals(hits.size, count)
                assertEquals(hits.take(5).map { it.citation }, citations)
            }
        }
    }
}
