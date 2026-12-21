package org.pressshelf

import androidx.compose.ui.test.*
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import org.pressshelf.ui.PressShelf
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

@OptIn(ExperimentalTestApi::class)
class WorkflowTest {
    private class Table(onImport: ((String) -> Unit)? = null) : AutoCloseable {
        private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main)
        val shelf = Workspace(scope, ":memory:")
        var exported: Handout? = null
        var opened: String? = null
        var worksheet: String? = null
        val actions = DeviceActions(
            openOriginal = { opened = it },
            importText = onImport ?: { shelf.appendText(it, "An original paragraph.\n第二段。") },
            export = { exported = it },
            saveWorksheet = { worksheet = it },
        )

        override fun close() {
            scope.cancel()
            shelf.close()
        }
    }

    @Test
    fun phoneCanImportSaveReopenAndExportWithoutSelectingSources() =
        runDesktopComposeUiTest(width = 360, height = 640) {
            Table().use { table ->
                val shelf = table.shelf
                setContent { PressShelf(shelf, table.actions, desktop = false) }
                waitUntil(timeoutMillis = 10_000) { shelf.ready }
                onNodeWithText("Choose sources").assertIsDisplayed()
                onNodeWithText("New handout").performClick()
                onNodeWithContentDescription("Handout title").performTextInput("A class reading")
                onNodeWithText("Import TXT").performClick()
                onNodeWithText("Save draft").performClick()
                waitUntil(timeoutMillis = 10_000) { shelf.drafts.size == 1 && !shelf.dirty }
                onNodeWithContentDescription("Back").performClick()
                onNodeWithText("A class reading").performClick()
                waitUntil(timeoutMillis = 10_000) { shelf.draft != null }
                onNodeWithText("Export to DOCX").performClick()
                assertEquals("A class reading", table.exported?.title)
                assertEquals("An original paragraph.\n第二段。", table.exported?.reading)
                assertTrue(shelf.subscriptions.isEmpty())
            }
        }

    @Test
    fun delayedImportCannotWriteIntoAnotherDraft() =
        runDesktopComposeUiTest(width = 1230, height = 820) {
            var requested: String? = null
            Table { requested = it }.use { table ->
                val shelf = table.shelf
                setContent { PressShelf(shelf, table.actions, desktop = true) }
                waitUntil(timeoutMillis = 10_000) { shelf.ready }
                onAllNodesWithText("New handout").onFirst().performClick()
                onNodeWithText("Import TXT").performClick()
                runOnIdle { assertEquals(checkNotNull(shelf.draft).id, requested) }
                onAllNodesWithText("New handout").onFirst().performClick()
                runOnIdle {
                    val current = checkNotNull(shelf.draft)
                    assertTrue(current.id != requested)
                    shelf.appendText(requested, "For the previous lesson only.")
                    assertEquals(current, shelf.draft)
                    assertTrue(shelf.notice?.failure == true)
                    assertTrue(!shelf.dirty && shelf.drafts.isEmpty())
                }
            }
        }

    @Test
    fun splitViewCanSaveAManualCitationAndStartAHandoutWithNotes() =
        runDesktopComposeUiTest(width = 1230, height = 820) {
            Table().use { table ->
                val shelf = table.shelf
                setContent { PressShelf(shelf, table.actions, desktop = true) }
                waitUntil(timeoutMillis = 10_000) { shelf.ready }
                onNodeWithText("Refresh sources").assertIsNotEnabled()
                onNodeWithText("Saved articles").performClick()
                onNodeWithText("Add citation").performClick()
                onNodeWithContentDescription("Article title").performTextInput("The river")
                onNodeWithContentDescription("Publisher").performTextInput("School News")
                onNodeWithContentDescription("Source link").performTextInput("https://example.org/river")
                onNodeWithText("Save citation").performClick()
                waitUntil(timeoutMillis = 10_000) { shelf.savedEditor != null }
                onNodeWithText("Open original").performClick()
                assertEquals("https://example.org/river", table.opened)
                onNodeWithContentDescription("Introduction").performTextInput("Discuss the title.")
                onNodeWithText("Start handout").performClick()
                waitUntil(timeoutMillis = 10_000) { shelf.draft != null }
                onNodeWithText("Export to DOCX").performClick()
                assertEquals("Discuss the title.", table.exported?.sources?.single()?.notes?.introduction)
                waitUntil(timeoutMillis = 10_000) { shelf.drafts.size == 1 && !shelf.dirty }
            }
        }

    @Test
    fun selectableSourcesProduceAnOfflineWorksheetOnlyOnRequest() =
        runDesktopComposeUiTest(width = 1230, height = 820) {
            Table().use { table ->
                val shelf = table.shelf
                setContent { PressShelf(shelf, table.actions, desktop = true) }
                waitUntil(timeoutMillis = 10_000) { shelf.ready }
                onAllNodesWithText("Sources").onFirst().performClick()
                onNodeWithText("Add feed").performClick()
                onNodeWithContentDescription("Publication name").performTextInput("Campus News")
                onNodeWithContentDescription("RSS or Atom URL").performTextInput("https://school.example/feed")
                onAllNodesWithText("Add feed").onLast().performClick()
                waitUntil(timeoutMillis = 10_000) { shelf.subscriptions.size == 1 }
                onNode(hasScrollToIndexAction()).performScrollToIndex(shelf.sources.size + 1)
                onNodeWithText("Save pilot worksheet").performClick()
                onNodeWithText("Choose destination").performClick()
                waitUntil(timeoutMillis = 10_000) { table.worksheet != null }
                assertTrue(table.worksheet.orEmpty().contains("Campus News"))
                assertTrue(table.worksheet.orEmpty().contains("Not refreshed"))
                assertTrue(shelf.drafts.isEmpty())
                assertTrue(shelf.results.isEmpty())
            }
        }
}
