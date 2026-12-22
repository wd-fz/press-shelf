package org.wd_fz.pressshelf

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.test.*
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import org.wd_fz.pressshelf.ui.PressShelf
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
    fun miuixPaletteCanChangeOnDesktopAndReturnToSettings() =
        runDesktopComposeUiTest(width = 1230, height = 900) {
            Table().use { table ->
                val shelf = table.shelf
                setContent { PressShelf(shelf, table.actions, desktop = true) }
                waitUntil(timeoutMillis = 10_000) { shelf.ready }
                onNodeWithText("Theme").assertDoesNotExist()
                onNodeWithText("Settings").performClick()
                onNodeWithText("Theme").performClick()
                onNodeWithText("Dark").performClick()
                onNodeWithText("Enable Monet").performClick()
                onNodeWithText("Key color").performClick()
                onNodeWithText("Purple").performClick()
                onNodeWithText("Pure black background").performScrollTo().performClick()
                runOnIdle {
                    assertTrue(shelf.theme.miuixMonet && shelf.theme.miuixPureBlack)
                    assertEquals(5, shelf.theme.themeMode)
                    assertEquals(0xFF9C27B0.toInt(), shelf.theme.keyColor)
                }
                onNodeWithContentDescription("Back").performClick()
                onNodeWithText("Source code and licenses").assertIsDisplayed()
                runOnIdle { assertEquals(Page.Settings, shelf.page) }
                onNodeWithText("Saved articles").performClick()
                onNodeWithText("Add citation").assertIsDisplayed()
            }
        }

    @Test
    fun phoneCanFollowSystemAndOpenScaleDialog() =
        runDesktopComposeUiTest(width = 360, height = 640) {
            Table().use { table ->
                val shelf = table.shelf
                setContent { PressShelf(shelf, table.actions, desktop = false) }
                waitUntil(timeoutMillis = 10_000) { shelf.ready }
                onNodeWithText("Theme").assertDoesNotExist()
                onNodeWithContentDescription("Settings").performClick()
                onNodeWithText("Theme").performClick()
                onNodeWithText("Light").performClick()
                runOnIdle { assertEquals(1, shelf.theme.themeMode) }
                onNodeWithText("Follow system").performClick()
                runOnIdle { assertEquals(0, shelf.theme.themeMode) }
                onNodeWithText("Page Scale").performScrollTo().performClick()
                onNode(hasSetTextAction()).performTextReplacement("93")
                onNodeWithText("OK").performClick()
                runOnIdle { assertEquals(0.93f, shelf.theme.pageScale) }
                onNodeWithContentDescription("Back").performClick()
                onNodeWithText("Theme").assertIsDisplayed()
                onNodeWithContentDescription("Discover").performClick()
                onNodeWithText("Choose sources").assertIsDisplayed()
            }
        }

    @Test
    fun phoneSupportsPagerAndEdgeBackWithFloatingNavigation() =
        runDesktopComposeUiTest(width = 360, height = 720) {
            Table().use { table ->
                val shelf = table.shelf
                setContent { PressShelf(shelf, table.actions, desktop = false) }
                waitUntil(timeoutMillis = 10_000) { shelf.ready }
                onRoot().performTouchInput { swipeLeft() }
                waitUntil(timeoutMillis = 5_000) { shelf.page == Page.Saved }
                onNodeWithContentDescription("Settings").performClick()
                onNodeWithText("Theme").performClick()
                onNode(hasScrollToIndexAction()).performScrollToNode(hasText("Bottom bar on small screens"))
                onNodeWithText("Bottom bar on small screens").performClick()
                onNodeWithText("iOS").performClick()
                runOnIdle { assertTrue(shelf.theme.enableFloatingBottomBar) }
                onRoot().performTouchInput { swipe(Offset(3f, 240f), Offset(225f, 240f)) }
                waitUntil(timeoutMillis = 5_000) { shelf.page == Page.Settings }
                onNodeWithContentDescription("Settings").assertIsSelected().performTouchInput {
                    swipe(center, center - Offset(width * 2f, 0f))
                }
                waitUntil(timeoutMillis = 5_000) { shelf.page == Page.Saved }
                onNodeWithContentDescription("Saved").assertIsSelected()
                onNodeWithText("Add citation").assertIsDisplayed()
                onNodeWithContentDescription("Discover").performClick()
                onNodeWithText("Choose sources").assertIsDisplayed()
            }
        }

    @Test
    fun phoneShowsFourTabsAndSourcesReturnToWhereTheyOpened() =
        runDesktopComposeUiTest(width = 360, height = 720) {
            Table().use { table ->
                val shelf = table.shelf
                setContent { PressShelf(shelf, table.actions, desktop = false) }
                waitUntil(timeoutMillis = 10_000) { shelf.ready }
                onAllNodes(isSelectable()).assertCountEquals(4)
                onNodeWithContentDescription("Theme").assertDoesNotExist()
                onNodeWithContentDescription("Sources").assertDoesNotExist()
                onNodeWithText("Choose sources").performClick()
                onNodeWithContentDescription("Back").performClick()
                onNodeWithContentDescription("Discover").assertIsSelected()
                onNodeWithContentDescription("Settings").performClick()
                onNodeWithText("Sources").performClick()
                onNodeWithContentDescription("Back").performClick()
                onNodeWithContentDescription("Settings").assertIsSelected()
                onNodeWithText("Source code and licenses").performClick()
                runOnIdle { assertEquals("https://github.com/wd-fz/press-shelf#license", table.opened) }
            }
        }

    @Test
    fun cancelledSwipeKeepsTheDraftAndCommittedBackSavesIt() =
        runDesktopComposeUiTest(width = 360, height = 720) {
            Table().use { table ->
                val shelf = table.shelf
                setContent { PressShelf(shelf, table.actions, desktop = false) }
                waitUntil(timeoutMillis = 10_000) { shelf.ready }
                onNodeWithText("New handout").performClick()
                onNodeWithContentDescription("Handout title").performTextInput("Keep this draft")
                onRoot().performTouchInput { swipe(Offset(3f, 240f), Offset(50f, 240f)) }
                onNodeWithContentDescription("Handout title").assertTextContains("Keep this draft")
                onNodeWithContentDescription("Back").performClick()
                waitUntil(timeoutMillis = 10_000) { shelf.draft == null && !shelf.dirty }
                onNodeWithText("Keep this draft").assertIsDisplayed()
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
    fun phoneCanFilterAndSubscribeWithoutDownloading() =
        runDesktopComposeUiTest(width = 360, height = 720) {
            Table().use { table ->
                val shelf = table.shelf
                setContent { PressShelf(shelf, table.actions, desktop = false) }
                waitUntil(timeoutMillis = 10_000) { shelf.ready }
                onNodeWithText("Choose sources").performClick()
                onNodeWithText("English").performClick()
                onNodeWithContentDescription("Search sources").performTextInput("BBC listening")
                val name = "BBC · 6 Minute English"
                onNodeWithText(name).assertIsDisplayed()
                onNodeWithText("BBC Sport").assertDoesNotExist()
                onNodeWithContentDescription("Subscribe to $name").performClick()
                waitUntil(timeoutMillis = 10_000) { shelf.subscriptions.singleOrNull()?.id == "bbc-english" }
                onNodeWithText(name).performClick()
                onNodeWithText("Source details").assertIsDisplayed()
                onNodeWithContentDescription("Back").performClick()
                onNodeWithContentDescription("Search sources").assertTextContains("BBC listening")
                onNodeWithContentDescription("Clear search").performClick()
                onNodeWithText("Selected (1)").performClick()
                onNodeWithText(name).assertIsDisplayed()
                onNodeWithContentDescription("Search sources").performTextInput("no match")
                onNodeWithText("Show all sources").performClick()
                onNodeWithText("Science News Explores").assertIsDisplayed()
                runOnIdle {
                    assertTrue(shelf.results.isEmpty())
                    assertTrue(shelf.sources.all { it.lastSuccess == null && !it.previewAllowed })
                }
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
