package org.wd_fz.pressshelf

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.*
import androidx.compose.ui.text.TextRange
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
    private class Table(reader: (suspend (Article) -> ArticleContent)? = null, onImport: ((String) -> Unit)? = null) : AutoCloseable {
        private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main)
        val shelf = Workspace(scope, ":memory:", autoIndex = false, reader = reader)
        var exported: Document? = null
        var opened: String? = null
        val actions = DeviceActions(
            openOriginal = { opened = it },
            importText = onImport ?: { shelf.appendText(it, "An original paragraph.\n第二段。") },
            export = { exported = it },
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
                onNodeWithText("Theme").assertIsDisplayed()
                runOnIdle { assertEquals(Page.Settings, shelf.page) }
                onNodeWithText("Saved").performClick()
                onNodeWithText("No offline articles").assertIsDisplayed()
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
                onNodeWithContentDescription("Search").performClick()
                onNodeWithContentDescription("Search articles").assertIsDisplayed()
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
                    swipe(center, center - Offset(width.toFloat(), 0f))
                }
                waitUntil(timeoutMillis = 5_000) { shelf.page == Page.Saved }
                onNodeWithContentDescription("Saved").assertIsSelected()
                onNodeWithText("No offline articles").assertIsDisplayed()
                onNodeWithContentDescription("Search").performClick()
                onNodeWithContentDescription("Search articles").assertIsDisplayed()
            }
        }

    @Test
    fun phoneShowsThreeTabsAndReturnsToSettings() =
        runDesktopComposeUiTest(width = 360, height = 720) {
            Table().use { table ->
                val shelf = table.shelf
                setContent { PressShelf(shelf, table.actions, desktop = false) }
                waitUntil(timeoutMillis = 10_000) { shelf.ready }
                onAllNodes(isSelectable() and SemanticsMatcher.expectValue(SemanticsProperties.Role, Role.Tab)).assertCountEquals(3)
                onNodeWithContentDescription("Theme").assertDoesNotExist()
                onNodeWithContentDescription("Sources").assertDoesNotExist()
                onNodeWithText("Handouts").assertDoesNotExist()
                onNodeWithContentDescription("Search").assertIsSelected()
                onNodeWithContentDescription("Settings").performClick()
                onNodeWithText("Sources").performClick()
                onNodeWithContentDescription("Back").performClick()
                onNodeWithContentDescription("Settings").assertIsSelected()
                onNodeWithText("Theme").assertIsDisplayed()

            }
        }

    @Test
    fun cancelledSwipeKeepsTheDraftAndCommittedBackSavesIt() =
        runDesktopComposeUiTest(width = 360, height = 720) {
            Table().use { table ->
                val shelf = table.shelf
                setContent { PressShelf(shelf, table.actions, desktop = false) }
                waitUntil(timeoutMillis = 10_000) { shelf.ready }
                onNodeWithText("New article").performClick()
                onNodeWithContentDescription("Article title").performTextInput("Keep this draft")
                onRoot().performTouchInput { swipe(Offset(3f, 240f), Offset(50f, 240f)) }
                onNodeWithContentDescription("Article title").assertTextContains("Keep this draft")
                onNodeWithContentDescription("Back").performClick()
                waitUntil(timeoutMillis = 10_000) { shelf.current == null && !shelf.dirty }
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
                onNodeWithContentDescription("Search articles").assertIsDisplayed()
                onNodeWithText("New article").performClick()
                onNodeWithContentDescription("Article title").performTextInput("A class reading")
                onNodeWithText("Import TXT").performClick()
                onNodeWithContentDescription("Save article").performClick()
                waitUntil(timeoutMillis = 10_000) { shelf.documents.size == 1 && !shelf.dirty }
                onNodeWithContentDescription("Back").performClick()
                onNodeWithText("A class reading").performClick()
                waitUntil(timeoutMillis = 10_000) { shelf.current != null }
                onNodeWithText("Export DOCX").performClick()
                assertEquals("A class reading", table.exported?.revision?.title)
                assertEquals("An original paragraph.\n第二段。", table.exported?.revision?.blocks?.joinToString("\n") { it.text })
                assertTrue(shelf.subscriptions.isNotEmpty())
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
                onAllNodesWithText("New article").onFirst().performClick()
                onNodeWithText("Import TXT").performClick()
                runOnIdle { assertEquals(checkNotNull(shelf.current).id, requested) }
                onAllNodesWithText("New article").onFirst().performClick()
                runOnIdle {
                    val current = checkNotNull(shelf.current)
                    assertTrue(current.id != requested)
                    shelf.appendText(requested, "For the previous lesson only.")
                    assertEquals(current, shelf.current)
                    assertTrue(shelf.notice?.failure == true)
                    assertTrue(!shelf.dirty && shelf.documents.isEmpty())
                }
            }
        }

    @Test
    fun phoneFindsAnOccurrenceThenReplacesOneOrAllWithUndo() =
        runDesktopComposeUiTest(width = 360, height = 640) {
            Table().use { table ->
                val shelf = table.shelf
                setContent { PressShelf(shelf, table.actions, desktop = false) }
                waitUntil(timeoutMillis = 10_000) { shelf.ready }
                onNodeWithText("New article").performClick()
                val body = onNodeWithContentDescription("Article text")
                body.performTextInput("Cat cat\nCat")
                fun open() = onNodeWithText("Find").performScrollTo().performClick()
                fun click(text: String) = onNodeWithText(text).performScrollTo().performClick()
                open()
                onNodeWithContentDescription("Find").performTextInput("Cat")
                onNodeWithText("1 of 3").assertExists()
                click("Match case")
                onNodeWithText("1 of 2").assertExists()
                click("Previous")
                onNodeWithText("2 of 2").assertExists()
                click("Next")
                click("Next")
                click("Select")
                body.assertIsFocused().assert(SemanticsMatcher.expectValue(SemanticsProperties.TextSelectionRange, TextRange(8, 11)))
                open()
                onNodeWithText("2 of 2").assertExists()
                onNodeWithContentDescription("Replace with").performTextInput("Dog")
                click("Replace")
                runOnIdle { assertEquals(listOf("Cat cat", "Dog"), shelf.current!!.revision.blocks.map { it.text }) }
                open()
                click("Match case")
                click("Replace all")
                runOnIdle { assertEquals(listOf("Dog Dog", "Dog"), shelf.current!!.revision.blocks.map { it.text }) }
                click("Undo")
                runOnIdle { assertEquals(listOf("Cat cat", "Dog"), shelf.current!!.revision.blocks.map { it.text }) }
                click("Redo")
                runOnIdle { assertEquals("Dog Dog", shelf.current!!.revision.blocks.first().text) }
            }
        }

    @Test
    fun splitViewCanEditUndoRestoreAndExport() =
        runDesktopComposeUiTest(width = 1230, height = 820) {
            Table().use { table ->
                val shelf = table.shelf
                setContent { PressShelf(shelf, table.actions, desktop = true) }
                waitUntil(timeoutMillis = 10_000) { shelf.ready }
                onNodeWithText("New article").performClick()
                onNodeWithText("Import TXT").performClick()
                onNodeWithText("Bold").performClick()
                runOnIdle { assertTrue(shelf.current!!.revision.blocks.first().marks.single().bold) }
                onNodeWithText("Undo").performClick()
                runOnIdle { assertTrue(shelf.current!!.revision.blocks.first().marks.isEmpty()) }
                onNodeWithText("Redo").performClick()
                onNodeWithText("Export DOCX").performClick()
                runOnIdle { assertTrue(table.exported!!.revision.blocks.first().marks.single().bold) }
                onNodeWithText("Restore original").performScrollTo().performClick()
                onNodeWithText("Restore").performClick()
                runOnIdle { assertTrue(!shelf.current!!.changed) }
            }
        }

    @Test
    fun phoneCanFilterAndSubscribeWithoutDownloading() =
        runDesktopComposeUiTest(width = 360, height = 720) {
            Table().use { table ->
                val shelf = table.shelf
                setContent { PressShelf(shelf, table.actions, desktop = false) }
                waitUntil(timeoutMillis = 10_000) { shelf.ready }
                onNodeWithContentDescription("Settings").performClick()
                onNodeWithText("Sources").performClick()
                onNodeWithText("English").performClick()
                onNodeWithContentDescription("Search sources").performTextInput("BBC listening")
                val name = "BBC · 6 Minute English"
                onNodeWithText(name).assertIsDisplayed()
                onNodeWithText("BBC Sport").assertDoesNotExist()
                onNodeWithContentDescription("Subscribe to $name").performClick()
                waitUntil(timeoutMillis = 10_000) { shelf.subscriptions.any { it.id == "bbc-english" } }
                onNodeWithText(name).performClick()
                onNodeWithText("Source details").assertIsDisplayed()
                onNodeWithContentDescription("Back").performClick()
                onNodeWithContentDescription("Search sources").assertTextContains("BBC listening")
                onNodeWithContentDescription("Clear search").performClick()
                onNodeWithText("Selected (${shelf.subscriptions.size})").performClick()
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
    fun phoneReadsUnfamiliarArticleBeforeImportAndOnlyEditsAnAuthorizedCopy() =
        runDesktopComposeUiTest(width = 380, height = 780) {
            val hit = Article("custom", "today", Citation("City gardens", "Small journal", "https://journal.example/today"))
            Table(reader = { ArticleContent(Revision(it.citation.title, listOf(Block("Students grew these flowers."))), it.citation) })
                .use { table ->
                    val shelf = table.shelf
                    setContent { PressShelf(shelf, table.actions, desktop = false) }
                    waitUntil(timeoutMillis = 10_000) { shelf.ready }
                    runOnIdle { shelf.select(hit) }
                    waitUntil(timeoutMillis = 5000) { shelf.current != null }
                    onNodeWithText("Students grew these flowers.").assertIsDisplayed()
                    onNodeWithText("Edit").assertDoesNotExist()
                    onNodeWithText("Export DOCX").assertDoesNotExist()
                    onNodeWithText("Bookmark").assertIsDisplayed()
                    onNodeWithText("Save").performClick()
                    onNodeWithText("Editable copy").performClick()
                    onNodeWithText("Confirm and save").performClick()
                    waitUntil(timeoutMillis = 5000) { shelf.documents.size == 1 }
                    onNodeWithText("Edit").assertIsDisplayed()
                    onNodeWithText("Export DOCX").performClick()
                    assertEquals(hit.citation, table.exported?.content?.citation)
                }
        }

    @Test
    fun bookmarkIsNeverPresentedAsOfflineText() =
        runDesktopComposeUiTest(width = 360, height = 720) {
            Table().use { table ->
                val shelf = table.shelf
                setContent { PressShelf(shelf, table.actions, desktop = false) }
                waitUntil(timeoutMillis = 10_000) { shelf.ready }
                runOnIdle { shelf.configure(shelf.prefs.copy(online = false)) }
                runOnIdle { shelf.select(Article("test", "one", Citation("Restricted", "Paper", "https://example.org/1"))) }
                onNodeWithText("Export DOCX").assertDoesNotExist()
                onNodeWithText("Bookmark").performClick()
                waitUntil(timeoutMillis = 5000) { shelf.bookmarks.size == 1 }
                runOnIdle { assertTrue(shelf.documents.isEmpty()) }
                onNodeWithText("Open original").performClick()
                assertEquals("https://example.org/1", table.opened)
            }
        }

    @Test
    fun offlineBookmarkCanBeOrganizedFilteredAndConvertedToAnArticle() =
        runDesktopComposeUiTest(width = 390, height = 780) {
            val citation = Citation("A field guide", "Journal", "https://example.org/guide")
            val calls = mutableListOf<String>()
            Table(reader = {
                calls.add(it.citation.url)
                ArticleContent(Revision(citation.title, listOf(Block("The river is home to many birds."))), citation)
            }).use { table ->
                val shelf = table.shelf
                setContent { PressShelf(shelf, table.actions, desktop = false) }
                waitUntil(timeoutMillis = 10_000) { shelf.ready }
                runOnIdle {
                    shelf.configure(shelf.prefs.copy(online = false))
                    shelf.bookmark(SavedArticle(citation))
                    shelf.bookmark(SavedArticle(citation.copy(title = "Another guide", url = "https://example.org/other")))
                }
                waitUntil(timeoutMillis = 10_000) { shelf.bookmarks.size == 2 }
                onNodeWithContentDescription("Saved").performClick()
                onNodeWithText("Bookmarks · 2").performClick()
                onNodeWithText("A field guide").performClick()
                onNodeWithText("Organize").performClick()
                onNodeWithContentDescription("Collection").performTextInput("Unit 3")
                onNodeWithContentDescription("Tags").performTextInput("River, birds，River")
                onNodeWithContentDescription("Personal notes").performTextInput("Read on Friday")
                onNodeWithText("Save").performClick()
                waitUntil(timeoutMillis = 10_000) { shelf.bookmarks.any { it.tags == "River, birds" } }
                onNodeWithText("Read on Friday").assertIsDisplayed()
                onNodeWithContentDescription("Back").performClick()
                onNodeWithContentDescription("Filter and sort").performClick()
                onNodeWithText("River").performClick()
                onNodeWithText("Apply").performClick()
                onNodeWithText("Bookmarks · 1").assertIsDisplayed()
                onNodeWithText("Another guide").assertDoesNotExist()
                onNodeWithText("A field guide").performClick()
                onNodeWithText("Export DOCX").assertDoesNotExist()
                onNodeWithContentDescription("Back").performClick()
                onNodeWithText("#River").assertIsDisplayed()
                runOnIdle {
                    assertTrue(calls.isEmpty())
                    shelf.configure(shelf.prefs.copy(online = true))
                }
                onNodeWithText("A field guide").performClick()
                waitUntil(timeoutMillis = 10_000) { shelf.current != null }
                onNodeWithText("Save").performClick()
                onNodeWithText("Confirm and save").performClick()
                waitUntil(timeoutMillis = 10_000) { shelf.documents.size == 1 && shelf.bookmarks.size == 1 }
                onNodeWithText("Export DOCX").performClick()
                assertEquals(listOf(citation.url), calls)
                assertEquals("Read on Friday", table.exported?.notes)
                assertEquals("Unit 3", table.exported?.collection)
                assertEquals("River, birds", table.exported?.tags)
                onNodeWithText("Edit").assertDoesNotExist()
                onNodeWithContentDescription("Back").performClick()
                onNodeWithText("Offline · 1").assertIsSelected()
                onNodeWithText("A field guide").assertIsDisplayed()
            }
        }
}
