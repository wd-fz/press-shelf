package org.wd_fz.pressshelf

import androidx.compose.ui.test.*
import io.ktor.client.HttpClient
import kotlinx.coroutines.*
import org.wd_fz.pressshelf.ui.PressShelf
import kotlin.test.*

/** Exercise progressive search results and optionally open a live publisher page. */
@OptIn(ExperimentalTestApi::class)
class LiveSearchTest {
    @Test
    fun lateHigherRankedResultsReachTheTopOfTheList() {
        val delayed = CompletableDeferred<Unit>()
        fun provider(source: String, late: Boolean) = object : SearchProvider {
            override val id = source
            override val name = id
            override val coverage = ""
            override suspend fun search(client: HttpClient, request: Search, page: Int): ProviderPage {
                if (late) delayed.await()
                val items = (1..10).map { index ->
                    val title = if (late) "Concert $index" else "Early result $index"
                    Article(id, "$index", Citation(title, id, "https://journal.example/$id/$index"))
                }
                return ProviderPage(items, null)
            }
        }
        runDesktopComposeUiTest(width = 960, height = 720) {
            val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main)
            val shelf = Workspace(scope, ":memory:", autoIndex = false,
                providers = listOf(provider("fast", false), provider("slow", true)))
            try {
                val actions = DeviceActions(openOriginal = {}, importText = {}, export = {})
                setContent { PressShelf(shelf, actions, desktop = true) }
                waitUntil(timeoutMillis = 10_000) { shelf.ready }
                onNodeWithContentDescription("Search articles").performTextInput("Concert")
                waitUntil(timeoutMillis = 10_000) { shelf.results.size == 10 }
                onNodeWithText("Early result 1").assertIsDisplayed()
                delayed.complete(Unit)
                waitUntil(timeoutMillis = 10_000) { shelf.results.size == 20 }
                onNodeWithText("Concert 1").assertIsDisplayed()
            } finally {
                scope.cancel()
                shelf.close()
            }
        }
    }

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
                // A full-title query also appears in the editable search field.
                val hit = hasText(selected.citation.title) and hasText(selected.citation.publisher) and !hasSetTextAction()
                onAllNodes(hit).onFirst().assertIsDisplayed().performClick()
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
                println("$term · ${selected.citation.url} · ${doc.revision.blocks.size} blocks · complete=${doc.content.complete}")
            } finally {
                scope.cancel()
                shelf.close()
            }
        }
    }
}
