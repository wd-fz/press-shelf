package org.wd_fz.pressshelf

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import org.wd_fz.pressshelf.ui.theme.SettingsUiState

enum class Page(val label: String, val shortLabel: String = label) {
    Discover("Discover"), Saved("Saved articles", "Saved"), Handouts("Handouts"), Settings("Settings"),
    Sources("Sources"), Theme("Theme"),
}

/** File dialogs and browser intents are the only platform interactions from the UI. */
class DeviceActions(
    val openOriginal: (String) -> Unit,
    val importText: (draftId: String) -> Unit,
    val export: (Handout) -> Unit,
    val saveWorksheet: (String) -> Unit,
)

data class Notice(val text: String, val failure: Boolean = false)

/** Owned by the desktop window or the Android ViewModel, on the UI dispatcher. */
class Workspace(private val scope: CoroutineScope, private val path: String) {
    private var opened: Library? = null
    private val library get() = checkNotNull(opened)
    private var searchJob: Job? = null
    private var autoSave: Job? = null
    private var loadingDraft: Job? = null
    private val writes = Mutex()

    var ready by mutableStateOf(false)
        private set
    var openError by mutableStateOf<String?>(null)
        private set
    var notice by mutableStateOf<Notice?>(null)
        private set
    var page by mutableStateOf(Page.Discover)
        private set

    var theme by mutableStateOf(SettingsUiState())
        private set
    private var persistedTheme = theme
    private var sourcesParent = Page.Discover
    val canGoBack get() = showingDetail || page == Page.Theme || page == Page.Sources

    var sources by mutableStateOf(emptyList<Source>())
        private set
    var sourceId by mutableStateOf<String?>(null)
    var refreshing by mutableStateOf(false)
        private set
    var preparingWorksheet by mutableStateOf(false)
        private set
    val sourcesBusy get() = refreshing || preparingWorksheet

    var search by mutableStateOf(Search())
        private set
    var results by mutableStateOf(emptyList<Article>())
        private set
    var article by mutableStateOf<Article?>(null)
        private set
    var saved by mutableStateOf(emptyList<SavedArticle>())
        private set
    var savedEditor by mutableStateOf<SavedArticle?>(null)
        private set
    var drafts by mutableStateOf(emptyList<DraftSummary>())
        private set
    var draft by mutableStateOf<Handout?>(null)
        private set
    var dirty by mutableStateOf(false)
        private set

    val subscriptions get() = sources.filter { it.enabled }
    val emptyLibrary get() = subscriptions.none { it.count > 0 }
    val showingDetail get() = sourceId != null || article != null || savedEditor != null || draft != null

    init {
        open()
    }

    private var opening = false

    fun open() {
        if (opening || ready) return
        opening = true
        openError = null
        scope.launch {
            try {
                opened = Library.open(path)
                theme = library.loadTheme()
                persistedTheme = theme
                sources = library.sources()
                saved = library.saved()
                drafts = library.drafts()
                results = library.search()
                ready = true
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (failure: Exception) {
                openError = (failure as? UserError)?.message
                    ?: "Could not open local storage. Check free space and folder access, then try again."
            } finally {
                opening = false
                if (!ready) close()
            }
        }
    }

    fun notify(text: String, failure: Boolean = false) {
        notice = Notice(text, failure)
    }

    fun dismiss() { notice = null }

    private fun action(block: suspend () -> Unit) = scope.launch {
        try {
            block()
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (failure: Exception) {
            notify((failure as? UserError)?.message ?: "Could not complete the action. Check local storage and try again.", true)
        }
    }

    fun navigate(to: Page) = leaveEditor { showPage(to) }

    private fun showPage(to: Page) {
        if (to == Page.Sources && page != Page.Sources) {
            sourcesParent = if (page == Page.Discover) Page.Discover else Page.Settings
        }
        page = to
        sourceId = null
        article = null
        savedEditor = null
        draft = null
        dirty = false
    }

    internal val backTarget
        get() = when {
            showingDetail -> page
            page == Page.Theme -> Page.Settings
            page == Page.Sources -> sourcesParent
            else -> page
        }

    fun back() = saveAndLeave { showPage(backTarget) }

    internal fun updateTheme(change: SettingsUiState.() -> SettingsUiState) {
        theme = theme.change().normalized()
        action { writes.withLock { persistTheme() } }
    }

    private suspend fun persistTheme() {
        val snapshot = theme
        if (persistedTheme != snapshot) {
            library.saveTheme(snapshot)
            persistedTheme = snapshot
        }
    }

    fun find(request: Search) {
        search = request
        article = null
        searchJob?.cancel()
        searchJob = action {
            delay(90)
            results = library.search(request)
        }
    }

    fun select(item: Article) { article = item }

    private suspend fun reload() {
        sources = library.sources()
        if (search.sourceId != null && subscriptions.none { it.id == search.sourceId })
            search = search.copy(sourceId = null)
        val request = search
        val hits = library.search(request)
        if (request == search) {
            results = hits
            article = article?.let { selected -> hits.find { it.citation.key == selected.citation.key } }
        }
    }

    fun worksheet(save: (String) -> Unit) {
        if (sourcesBusy || subscriptions.isEmpty()) return
        preparingWorksheet = true
        action {
            try {
                save(library.pilotSnapshot().worksheet())
            } finally {
                preparingWorksheet = false
            }
        }
    }

    fun refresh() {
        if (sourcesBusy || subscriptions.isEmpty()) return
        refreshing = true
        action {
            try {
                val status = Refresh().use { it.run(library) }
                reload()
                val failures = status.count { it.error != null }
                when {
                    failures > 0 -> notify(
                        "$failures of ${status.size} sources failed. Previous results are kept. See Sources.", true
                    )
                    else -> notify("Sources refreshed. ${results.size} articles match your current filters.")
                }
            } finally {
                refreshing = false
            }
        }
    }

    fun enable(source: Source, enabled: Boolean) {
        action { library.enable(source.id, enabled); reload() }
    }

    fun allowPreviews(source: Source, enabled: Boolean) {
        action {
            library.allowPreviews(source.id, enabled)
            reload()
            notify(if (enabled) "Refresh to load permitted summaries." else "Previews removed.")
        }
    }

    fun addSource(name: String, url: String, done: () -> Unit) {
        action {
            library.addSource(name, url)
            reload()
            done()
            notify("Source added. Refresh to load its articles.")
        }
    }

    fun clearSource(source: Source, remove: Boolean) {
        action {
            if (remove) library.removeSource(source.id) else library.clearCache(source.id)
            if (remove) sourceId = null
            reload()
            notify(if (remove) "Source removed." else "Cached articles cleared.")
        }
    }

    fun save(citation: Citation, openEditor: Boolean = false, done: () -> Unit = {}) {
        action {
            val existing = saved.any { it.citation.key == citation.key }
            library.save(SavedArticle(citation))
            saved = library.saved()
            done()
            if (openEditor) editSaved(saved.first { it.citation.key == citation.key })
            notify(if (existing) "This article is already saved." else "Article saved.")
        }
    }

    fun editSaved(item: SavedArticle) = leaveEditor {
        page = Page.Saved
        sourceId = null
        article = null
        draft = null
        savedEditor = item
        dirty = false
    }

    fun updateNotes(notes: Notes) {
        savedEditor = savedEditor?.copy(notes = notes) ?: return
        changed()
    }

    fun removeSaved(item: SavedArticle) {
        autoSave?.cancel()
        action {
            writes.withLock {
                library.unsave(item.citation.key)
                saved = library.saved()
                if (savedEditor?.citation?.key == item.citation.key) {
                    savedEditor = null
                    dirty = false
                }
            }
            notify("Removed from Saved articles. Existing handouts keep their citations.")
        }
    }

    fun newHandout(item: SavedArticle? = null) = leaveEditor {
        page = Page.Handouts
        sourceId = null
        article = null
        savedEditor = null
        draft = Handout(sources = listOfNotNull(item))
        dirty = false
        if (item != null) changed()
    }

    fun openHandout(id: String) = leaveEditor {
        loadingDraft = action {
            val loaded = library.draft(id) ?: throw UserError("This handout could not be found.")
            draft = loaded
            dirty = false
        }
    }

    fun update(value: Handout) {
        if (value.id != draft?.id) return
        draft = value
        changed()
    }

    // Both file pickers can return after the teacher switches handouts.
    fun appendText(draftId: String?, text: String) {
        val current = draft
        if (current == null || current.id != draftId) {
            notify("Reopen your draft and select the file again.", true)
            return
        }
        if (text.length > MAX_READING_CHARS ||
            (current.reading.isNotBlank() && current.reading.length + 2 + text.length > MAX_READING_CHARS)) {
            notify("The combined reading is too long. Shorten it or import into a new handout.", true)
            return
        }
        val content = if (current.reading.isBlank()) text else current.reading + "\n\n" + text
        update(current.copy(reading = content))
        notify("Text added to the reading.")
    }

    fun deleteHandout(id: String) {
        autoSave?.cancel()
        action {
            writes.withLock {
                library.deleteDraft(id)
                drafts = library.drafts()
                if (draft?.id == id) {
                    draft = null
                    dirty = false
                }
            }
            notify("Handout deleted.")
        }
    }

    private fun changed() {
        loadingDraft?.cancel()
        dirty = true
        autoSave?.cancel()
        autoSave = action { delay(550); flush() }
    }

    private fun leaveEditor(next: () -> Unit) { saveAndLeave(next) }

    private fun saveAndLeave(next: () -> Unit): Job? {
        loadingDraft?.cancel()
        autoSave?.cancel()
        if (!dirty) {
            next()
            return null
        }
        return action {
            flush()
            if (!dirty) next()
        }
    }

    suspend fun flush(force: Boolean = false) {
        writes.withLock {
            persistTheme()
            if (!dirty && !force) return@withLock
            val handout = draft
            val current = savedEditor
            if (handout != null) {
                library.saveDraft(handout)
                drafts = library.drafts()
            } else if (current != null) {
                library.save(current, updateNotes = true)
                saved = library.saved()
            }
            if (handout == draft && current == savedEditor) dirty = false
        }
    }

    fun saveNow() {
        autoSave?.cancel()
        action {
            flush(force = true)
            notify(if (page == Page.Handouts) "Draft saved on this device." else "Notes saved.")
        }
    }

    fun close() {
        ready = false
        opened?.close()
        opened = null
    }
}
