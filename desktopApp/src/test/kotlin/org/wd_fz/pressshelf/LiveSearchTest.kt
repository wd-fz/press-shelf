package org.wd_fz.pressshelf

import androidx.compose.ui.test.*
import kotlinx.coroutines.*
import org.wd_fz.pressshelf.ui.PressShelf
import kotlin.test.*

/** Opt in to a real query, open its first hit through the UI and check it is readable immediately. */
@OptIn(ExperimentalTestApi::class)
class LiveSearchTest {
    @Test
    fun openFirstLiveResult() {
        val term = System.getenv("PRESSSHELF_LIVE_QUERY")?.takeIf { it.isNotBlank() } ?: return
        runDesktopComposeUiTest(width = 1260, height = 828) {
            val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main)
            val shelf = Workspace(scope, ":memory:", autoIndex = false)
            try {
                val actions = DeviceActions(openOriginal = {}, importText = {}, export = {})
                setContent { PressShelf(shelf, actions, desktop = true) }
                waitUntil(timeoutMillis = 10_000) { shelf.ready }
                onNodeWithContentDescription("Search articles").performTextInput(term)
                waitUntil(timeoutMillis = 25_000) { shelf.search.text == term && shelf.pending.isEmpty() }
                val selected = runOnIdle { shelf.results.first() }
                waitForIdle()
                onNodeWithText(selected.citation.title).assertIsDisplayed().performClick()
                waitForIdle()
                assertEquals(selected, shelf.article)
                waitUntil(timeoutMillis = 30_000) { !shelf.retrieving }
                val doc = runOnIdle { assertNotNull(shelf.current, shelf.bodyStatus) }
                assertEquals(selected.citation.key, doc.id)
                assertTrue(shelf.documents.isEmpty())
                val paragraph = doc.revision.blocks.first { it.style == Style.Paragraph }
                onNodeWithText(paragraph.text, substring = true).assertIsDisplayed()
                onNodeWithText("Bookmark").assertIsDisplayed()
                onNodeWithText("Open original").assertIsDisplayed()
                println("$term · ${selected.citation.url} · ${doc.revision.blocks.size} blocks")
            } finally {
                scope.cancel()
                shelf.close()
            }
        }
    }
}
