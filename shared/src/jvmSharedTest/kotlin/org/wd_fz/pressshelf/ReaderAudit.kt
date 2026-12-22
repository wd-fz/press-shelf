package org.wd_fz.pressshelf

import kotlinx.coroutines.*
import java.io.File
import kotlin.test.*

/** Explicit device diagnostic. Only the per-article verdicts are written to the report. */
internal suspend fun auditReaders(dir: File, log: (String) -> Unit) {
    val sessions = archives.sortedBy { it.id }.map(::ProviderSession)
    val results = feedClient().use { client ->
        listOf("Climate change", "Music", "Ancient Egypt").flatMap { term ->
            val request = Search(term)
            val pages = coroutineScope { sessions.map { async { it.load(client, request, 1) } }.awaitAll() }
            mergeResults(request, pages.map { it.hits }).take(5)
        }.distinctBy { it.citation.key }
    }
    val file = File.createTempFile("articles", ".db", dir)
    val restored = File.createTempFile("restored", ".db", dir)
    val documents = mutableListOf<Document>()
    try {
        Library.open(file.path).use { db ->
            articleClient().use { client ->
                for (item in results) {
                    val name = item.citation.title
                    val content = try { retrieveArticle(client, item) } catch (e: Exception) {
                        currentCoroutineContext().ensureActive()
                        log("Unavailable · $name · ${(e as? UserError)?.message ?: "Network error"}")
                        continue
                    }
                    assertEquals(item.citation.key, content.id)
                    assertFailsWith<UserError> { db.saveDocument(Document(content)) }
                    if (!content.complete) { log("Partial · $name"); continue }
                    // Simulate the two explicit import choices in the disposable test library.
                    val original = content.authorizedImport(documents.size % 2 == 0)
                    val doc = Document(original, notes = "Separate notes · 双语")
                    val updated = doc.copy(revision = doc.revision.copy(title = "Edited"))
                    if (!original.editable) assertFailsWith<UserError> { exportDocx(updated) }
                    else assertTrue(exportDocx(updated).isNotEmpty())
                    db.saveDocument(doc)
                    documents += doc
                }
            }
        }
        // HTTP client closed, all handles released. Reopen, export, then restore to a second library.
        val backup = Library.open(file.path).use { db ->
            val persisted = db.documents().associateBy { it.id }
            for (doc in documents) {
                val found = persisted.getValue(doc.id)
                assertEquals(doc, found)
                assertTrue(exportDocx(found).isNotEmpty())
                assertEquals(doc.content.citation, found.content.citation)
                log("Offline reopen, order, attribution and export OK · ${found.revision.label}")
            }
            db.backup()
        }
        Library.open(restored.path).use { db ->
            assertEquals(documents.size, db.restore(backup))
            assertEquals(documents.toSet(), db.documents().toSet())
        }
        val providers = documents.map { it.content.citation!!.publisher }.toSet()
        log("Verified ${documents.size} of ${results.size} ranked hits · ${providers.joinToString()}")
    } finally { file.delete(); restored.delete() }
}
