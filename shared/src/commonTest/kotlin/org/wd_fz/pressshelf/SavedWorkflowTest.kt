package org.wd_fz.pressshelf

import kotlinx.coroutines.*
import kotlinx.coroutines.test.runTest
import kotlin.test.*

class SavedWorkflowTest {
    private val citation = Citation("Birds in spring", "School Gazette", "https://example.org/birds", "Pat Lee")
    private val original = Revision("Birds in spring", listOf(Block("Swifts arrive in April.")))
    private val bookmark = SavedArticle(citation, Notes("Introduction", "swift", "When?"), "birds, Science", "Unit 2")

    @Test
    fun localSearchCombinesExactLabelsWithBothVersionsAndNotes() {
        val first = Document(ArticleContent(original, citation, permission = Permission.Adapt),
            Revision("Wildlife", listOf(Block("They return every spring."))),
            tags = "birds, Science", collection = "Unit 2", notes = "April homework")
        val second = Document(ArticleContent(Revision("Atlas")), tags = "biology, science fiction", collection = "Unit 20")
        val all = listOf(first, second)
        val filter = SavedSearch(collection = "unit 2", tags = setOf("BIRDS", "science"))
        for (text in listOf("swifts", "EVERY SPRING", "Homework", "Pat Lee", "gazette", "birds in spring", "example.org"))
            assertEquals(listOf(first), filter.copy(text = text).documents(all))
        assertTrue(filter.copy(tags = setOf("birds", "history")).documents(all).isEmpty())
        assertEquals(listOf(first), SavedSearch(tags = setOf("science")).documents(all))
        assertEquals(listOf(first), SavedSearch(collection = "Unit 2").documents(all))
        assertEquals(listOf(second, first), SavedSearch(order = SavedOrder.Title).documents(all))
        assertEquals(listOf(second, first), SavedSearch(order = SavedOrder.Oldest).documents(all))
        assertEquals(listOf("birds", "Science"), "  birds, , Science，BIRDS ,science".tagNames())
        assertEquals(listOf(bookmark), filter.copy(text = "When?").bookmarks(listOf(bookmark)))
        assertTrue(SavedSearch(text = "vocabulary").bookmarks(listOf(bookmark)).isEmpty())
    }

    @Test
    fun metadataSurvivesBackupAndTransfersOnlyOnSuccessfulImport() = runTest {
        val backup = Library.open(":memory:").use { db ->
            db.save(bookmark)
            db.save(SavedArticle(citation.copy(url = "https://example.org/another")))
            db.backup()
        }
        Library.open(":memory:").use { db ->
            db.restore(backup)
            assertEquals(bookmark, db.saved().last())
            val latest = bookmark.copy(tags = "Ecology", notes = Notes("Updated offline"))
            db.save(latest, updateNotes = true)
            db.restore(backup)
            assertEquals(latest, db.saved().first())
            val reading = Document(ArticleContent(original, citation))
            assertFailsWith<UserError> { db.importArticle(reading) }
            assertEquals(latest, db.saved().first())
            assertTrue(db.documents().isEmpty())
            val imported = reading.copy(content = reading.content.authorizedImport(adapt = false))
            db.importArticle(imported)
            assertEquals(imported.withBookmark(latest), db.documents().single())
            assertFalse(db.documents().single().content.editable)
            assertEquals("https://example.org/another", db.saved().single().citation.key)
            db.clearCache("explores")
            Library.open(":memory:").use { restored ->
                assertEquals(1, restored.restore(db.backup()))
                assertEquals(db.documents(), restored.documents())
                assertEquals(db.saved(), restored.saved())
            }
        }
    }

    @Test
    fun legacyBookmarksRetainAllNoteFieldsAndDefaultToNoLabels() = runTest {
        val backup = """{"version":1,"documents":[],"bookmarks":[
            {"citation":{"title":"Birds","publisher":"Paper","url":"https://example.org/birds"},
             "notes":{"introduction":"Lead","vocabulary":"swift","questions":"When?"}}]}"""
        Library.open(":memory:").use { db ->
            db.restore(backup.encodeToByteArray())
            val link = db.saved().single()
            assertEquals("", link.tags)
            assertEquals("", link.collection)
            assertEquals("Lead\nswift\nWhen?", link.notes.text)
        }
    }

    @Test
    fun finishingAnInitiallyEmptySavedDraftSetsTheOriginalInTheReader() = runBlocking {
        val shelf = Workspace(this, ":memory:", autoIndex = false)
        try {
            withTimeout(20_000) {
                while (!shelf.ready) delay(10)
                shelf.newArticle()
                shelf.change(Revision("Title only"))
                shelf.back()
                while (shelf.editing) delay(10)
                val blank = shelf.documents.single()
                assertFalse(blank.hasOriginal)
                shelf.read(blank)
                shelf.edit()
                shelf.change(original)
                shelf.back()
                while (shelf.editing) delay(10)
                assertEquals(original, shelf.current!!.content.original)
                assertEquals(shelf.documents.single(), shelf.current)
            }
        } finally { shelf.close() }
    }

    @Test
    fun aPauseInTypingDoesNotFreezeTheFirstFewLettersAsTheOriginal() = runBlocking {
        val shelf = Workspace(this, ":memory:", autoIndex = false)
        try {
            withTimeout(20_000) {
                while (!shelf.ready) delay(10)
                shelf.newArticle()
                shelf.change(Revision("Draft", listOf(Block("Sw"))))
                while (shelf.dirty) delay(10)
                assertFalse(shelf.current!!.hasOriginal)
                assertEquals("Sw", shelf.documents.single().content.original.blocks.single().text)
                shelf.change(original)
                shelf.saveNow()
                while (shelf.dirty) delay(10)
                assertEquals(original, shelf.current!!.content.original)
                val edited = original.copy(title = "New title")
                shelf.change(edited)
                shelf.back()
                while (shelf.editing) delay(10)
                val saved = shelf.documents.single()
                assertEquals(original, saved.content.original)
                assertEquals(edited, saved.revision)
                shelf.read(saved)
                shelf.edit()
                shelf.change(saved.content.original)
                assertFalse(shelf.current!!.changed)
                shelf.history(false)
                assertEquals(edited, shelf.current!!.revision)
                shelf.flush()
            }
        } finally { shelf.close() }
    }
}
