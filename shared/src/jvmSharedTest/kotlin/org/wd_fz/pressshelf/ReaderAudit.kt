package org.wd_fz.pressshelf

import kotlinx.coroutines.*
import java.io.File
import kotlin.test.*

/** Explicit device diagnostic. Only the per-article verdicts are written to the report. */
internal suspend fun auditReaders(dir: File, log: (String) -> Unit) {
    val file = File.createTempFile("articles", ".db", dir)
    val restored = File.createTempFile("restored", ".db", dir)
    val documents = mutableListOf<Document>()
    try {
        Library.open(file.path).use { db ->
            feedClient().use { client ->
                for (entry in reviewed.values) {
                    val bytes = try {
                        withTimeoutOrNull(9_000) { fetch(client, entry.endpoint) }
                    } catch (e: Exception) {
                        currentCoroutineContext().ensureActive()
                        null
                    }
                    val name = entry.article.citation.title
                    if (bytes == null) { log("Unavailable · $name"); continue }
                    val original = try { readApproved(bytes, entry) }
                    catch (_: Exception) { log("Not verified · $name"); continue }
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
                assertTrue(found.content.citation!!.author in found.parts().getValue("word/document.xml"))
                log("Offline reopen, order, attribution and export OK · ${found.revision.label}")
            }
            db.backup()
        }
        Library.open(restored.path).use { db ->
            assertEquals(documents.size, db.restore(backup))
            assertEquals(documents.toSet(), db.documents().toSet())
        }
        val providers = documents.map { it.content.citation!!.publisher }.toSet()
        log("Verified ${documents.size} of ${reviewed.size} · ${providers.joinToString()}")
    } finally { file.delete(); restored.delete() }
}
