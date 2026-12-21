package org.pressshelf

import kotlinx.coroutines.test.runTest
import java.io.File
import kotlin.io.path.createTempDirectory
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class PersistenceTest {
    @Test
    fun cachedSearchAndDraftSurviveRestartWithoutNetwork() = runTest {
        val folder = createTempDirectory().toFile()
        val path = File(folder, "press.db").path
        val draft = sourcedHandout()
        val saved = draft.sources.single()
        try {
            Library.open(path).use { db ->
                db.load(sample, rss)
                db.save(saved)
                db.saveDraft(draft)
            }
            Library.open(path).use { db ->
                assertEquals(saved, db.saved().single())
                assertEquals(draft, db.draft(draft.id))
                assertEquals(1, db.search(Search("museum")).size)
                db.clearCache(sample.id)
            }
            Library.open(path).use { db ->
                assertTrue(db.search().isEmpty())
                assertEquals(saved, db.saved().single())
                assertEquals(draft, db.draft(draft.id))
            }
        } finally {
            folder.deleteRecursively()
        }
    }

    @Test
    fun writeSamplesForOfficeChecks() {
        val folder = File("build/reports/handouts").apply { mkdirs() }
        File(folder, "sourced.docx").writeBytes(exportDocx(sourcedHandout()))
        File(folder, "offline.docx").writeBytes(exportDocx(offlineHandout()))
    }
}
