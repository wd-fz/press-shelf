package org.wd_fz.pressshelf

import androidx.compose.runtime.*
import kotlinx.coroutines.*
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import org.wd_fz.pressshelf.ui.theme.SettingsUiState

enum class Page(val label: String, val shortLabel: String = label) {
    Discover("Search"), Saved("Saved"), Settings("Settings"), Sources("Sources"), Theme("Theme"),
}

class DeviceActions(
    val openOriginal: (String) -> Unit,
    val importText: (String) -> Unit,
    val export: (Document) -> Unit,
    val saveBackup: (ByteArray) -> Unit = {},
    val importBackup: () -> Unit = {},
    val viewPage: (String) -> Unit = openOriginal,
    val credential: (suspend (String?) -> String)? = null,
    val scheduling: Boolean = false,
)

data class Notice(val text: String, val failure: Boolean = false)

class Workspace(
    private val scope: CoroutineScope,
    private val path: String,
    private val autoIndex: Boolean = true,
    private val providers: List<SearchProvider> = archives,
    private val reader: (suspend (Article) -> ArticleContent)? = null,
) {
    private var opened: Library? = null
    private val library get() = checkNotNull(opened)
    private val http = lazy { feedClient() }
    private val client by http
    private val articleHttp = lazy { articleClient() }
    private val sessions = providers.associate { it.id to ProviderSession(it) }
    private var searchJob: Job? = null
    private var autoSave: Job? = null
    private var bodyJob: Job? = null
    private var refreshJob: Job? = null
    private var schedule: Job? = null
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
    var prefs by mutableStateOf(Preferences())
        private set
    private var sourcesParent = Page.Discover
    var sources by mutableStateOf(emptyList<Source>())
        private set
    var sourceId by mutableStateOf<String?>(null)
    var refreshing by mutableStateOf(false)
        private set
    val sourcesBusy get() = refreshing
    var search by mutableStateOf(Search())
        private set
    var results by mutableStateOf(emptyList<Article>())
        private set
    private var local = emptyList<Article>()
    var remote by mutableStateOf<Map<String, ProviderPage>>(emptyMap())
        private set
    var pending by mutableStateOf(setOf<String>())
        private set
    var article by mutableStateOf<Article?>(null)
        private set
    var bookmarks by mutableStateOf(emptyList<SavedArticle>())
        private set
    internal var savedSearch by mutableStateOf(SavedSearch())
    internal var showingBookmarks by mutableStateOf(false)
    var documents by mutableStateOf(emptyList<Document>())
        private set
    var current by mutableStateOf<Document?>(null)
        private set
    var bodyStatus by mutableStateOf("")
        private set
    var retrieving by mutableStateOf(false)
        private set
    var editing by mutableStateOf(false)
        private set
    var dirty by mutableStateOf(false)
        private set
    private val undo = ArrayDeque<Revision>()
    private val redo = ArrayDeque<Revision>()
    val subscriptions get() = sources.filter { it.enabled }
    val emptyLibrary get() = subscriptions.none { it.count > 0 }
    val showingDetail get() = sourceId != null || article != null || current != null
    val canGoBack get() = showingDetail || page == Page.Theme || page == Page.Sources
    val returnReader get() = editing && article != null
    private var opening = false

    init { open() }

    fun open() {
        if (opening || ready) return
        opening = true
        openError = null
        scope.launch {
            try {
                opened = Library.open(path)
                theme = library.loadTheme()
                persistedTheme = theme
                prefs = library.preferences()
                library.expire(prefs.retention)
                reload()
                reloadSaved()
                ready = true
                if (autoIndex) {
                    schedule = scope.launch {
                        while (isActive) {
                            foreground()
                            delay(15 * 60_000L)
                        }
                    }
                }
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (failure: Exception) {
                openError = (failure as? UserError)?.message
                    ?: "Could not open or upgrade the library. Original data was kept. Check free space and retry."
            } finally {
                opening = false
                if (!ready) { opened?.close(); opened = null }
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

    fun navigate(to: Page) {
        if (to == page && !showingDetail) return
        saveAndLeave { showPage(to) }
    }

    private fun showPage(to: Page) {
        if (to == Page.Sources && page != Page.Sources) sourcesParent = if (page == Page.Discover) page else Page.Settings
        page = to
        sourceId = null
        bodyJob?.cancel()
        retrieving = false
        article = null
        current = null
        editing = false
        dirty = false
        undo.clear()
        redo.clear()
        bodyStatus = ""
    }

    internal val backTarget
        get() = when {
            showingDetail -> page
            page == Page.Theme -> Page.Settings
            page == Page.Sources -> sourcesParent
            else -> page
        }

    fun back() = saveAndLeave {
        if (returnReader) {
            current = current?.withOriginal()
            editing = false
        } else showPage(backTarget)
    }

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

    fun configure(settings: Preferences) {
        val old = prefs
        prefs = settings
        if (!prefs.online) {
            refreshJob?.cancel()
            bodyJob?.cancel()
            retrieving = false
            if (article != null && current == null) bodyStatus = "Offline · Online requests disabled"
        }
        if (old.online != prefs.online || old.disabled != prefs.disabled) find(search)
        action {
            writes.withLock { library.configure(prefs) }
            if (old.retention != prefs.retention) { library.expire(prefs.retention); reload() }
            if (old.online != prefs.online || old.interval != prefs.interval) foreground()
        }
    }

    private fun merge() {
        results = mergeResults(search, listOf(local) + remote.keys.sorted().map { remote.getValue(it).hits })
    }

    fun find(request: Search) {
        searchJob?.cancel()
        extra.values.forEach { it.cancel() }; extra.clear()
        search = request
        local = emptyList()
        remote = emptyMap()
        pending = emptySet()
        merge()
        val active = sessions.values.filter { s ->
            prefs.online && request.text.isNotBlank() && s.provider.id !in prefs.disabled &&
                (request.sourceId == null || request.sourceId == s.provider.id)
        }
        pending = active.map { it.provider.id }.toSet()
        searchJob = scope.launch {
            launch {
                val rows = library.search(request)
                ensureActive()
                local = rows
                merge()
            }
            delay(400)
            active.forEach { session -> launch { load(session, request, 1) } }
        }
    }

    private suspend fun load(session: ProviderSession, request: Search, page: Int) {
        val id = session.provider.id
        val result = session.load(client, request, page)
        currentCoroutineContext().ensureActive()
        if (!prefs.online || search != request) return
        val previous = remote[id]?.hits.orEmpty()
        remote = remote + (id to result.copy(hits = (previous + result.hits).distinctBy { it.citation.key },
            next = if (result.error == null) result.next else page))
        pending -= id
        merge()
    }

    private var nextBrave = 0L
    private var braveDomain: String? = null
    private val extra = mutableMapOf<String, Job>()
    fun more(id: String, provider: SearchProvider? = null) {
        val session = provider?.let(::ProviderSession) ?: sessions[id] ?: return
        if (!prefs.online || id in pending || search.text.isBlank()) return
        if (provider is Brave && nowMillis() < nextBrave) {
            notify("Wait before sending another paid request.", true)
            return
        }
        if (provider is Brave) nextBrave = nowMillis() + 2000
        val request = search
        if (provider is Brave && provider.domain != braveDomain) {
            braveDomain = provider.domain
            remote -= id
        }
        if (remote[id]?.let { it.error == null && it.next == null } == true) {
            notify("No more results from this provider.")
            return
        }
        val next = remote[id]?.next ?: 1
        pending += id
        extra[id] = scope.launch { load(session, request, next) }
    }

    private suspend fun reload() {
        sources = library.sources()
        val request = search
        val hits = library.search(request)
        if (request == search) {
            local = hits
            merge()
        }
    }

    private var active = true
    fun background() {
        active = false
        if (dirty) {
            autoSave?.cancel()
            autoSave = action { flush() }
        }
    }
    fun resume() { active = true; foreground() }

    private fun foreground() {
        if (active && autoIndex && ready && prefs.interval > 0) refresh(dueOnly = true)
    }

    fun refresh(dueOnly: Boolean = false) {
        if (!prefs.online || refreshing || subscriptions.isEmpty()) return
        val cutoff = if (dueOnly) nowMillis() - prefs.interval * 3600_000L else Long.MAX_VALUE
        if (subscriptions.none { (it.lastSuccess ?: 0) <= cutoff }) return
        refreshing = true
        refreshJob = action {
            try {
                val status = Refresh().use { it.run(library, cutoff) }
                library.expire(prefs.retention)
                reload()
                val failures = status.count { it.error != null }
                if (!dueOnly) notify(if (failures == 0) "Index updated." else
                    "$failures unavailable. Previous results kept. See Sources.", failures > 0)
            } finally { refreshing = false }
        }
    }

    fun enable(source: Source, enabled: Boolean) {
        action { library.enable(source.id, enabled); reload(); if (enabled) foreground() }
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
            foreground()
            notify("Source added.")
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

    private suspend fun reloadSaved() {
        documents = library.documents()
        bookmarks = library.saved()
    }

    fun select(item: Article) {
        saveAndLeave {
            showPage(page)
            article = item
            val key = item.citation.key
            current = documents.find { it.id == key }
            when {
                current != null -> Unit
                !prefs.online -> bodyStatus = "Offline · Connect to retrieve this article"
                else -> {
                    bodyStatus = "Loading article…"
                    retrieving = true
                    bodyJob = scope.launch {
                        try {
                            val content = reader?.invoke(item) ?: retrieveArticle(articleHttp.value, item)
                            ensureActive()
                            current = Document(content).withBookmark(bookmarks.find { it.citation.key == key })
                            bodyStatus = if (content.complete) "" else "Only part of the article may be visible."
                        } catch (e: Exception) {
                            ensureActive()
                            bodyStatus = articleLoadError(e)
                        } finally {
                            if (isActive) retrieving = false
                        }
                    }
                }
            }
        }
    }

    fun bookmark(item: SavedArticle, organize: Boolean = false) {
        action {
            writes.withLock {
                library.save(item, updateNotes = organize)
                reloadSaved()
                val doc = current
                if (doc != null && !doc.content.reusable && doc.id == item.citation.key)
                    current = doc.withBookmark(bookmarks.find { it.citation.key == doc.id })
            }
            notify(if (organize) "Bookmark updated" else "Bookmarked · Link and notes only")
        }
    }

    fun unbookmark(key: String) {
        action {
            writes.withLock {
                library.unsave(key)
                reloadSaved()
                val doc = current
                if (doc != null && !doc.content.reusable && doc.id == key)
                    current = doc.copy(notes = "", tags = "", collection = "")
            }
        }
    }

    fun saveDocument(doc: Document) {
        val selected = current
        action {
            writes.withLock {
                val importing = doc.content.citation != null && documents.none { it.id == doc.id }
                if (importing) library.importArticle(doc) else library.saveDocument(doc)
                reloadSaved()
                if (selected?.id == doc.id && current === selected) {
                    current = documents.first { it.id == doc.id }
                    if (importing && page == Page.Saved) showingBookmarks = false
                }
            }
            notify("Saved offline")
        }
    }

    fun remove(id: String) {
        action {
            writes.withLock { library.deleteDocument(id); reloadSaved() }
            if (current?.id == id) showPage(page)
        }
    }

    fun newArticle() {
        saveAndLeave {
            showPage(Page.Saved)
            showingBookmarks = false
            savedSearch = SavedSearch(order = savedSearch.order)
            current = Document(ArticleContent(Revision()))
            editing = true
        }
    }

    fun read(doc: Document) {
        saveAndLeave {
            showPage(Page.Saved)
            article = Article("offline", doc.id, doc.content.citation ?: Citation(doc.revision.label, "Personal article", ""))
            current = doc
        }
    }

    fun edit() {
        if (current?.content?.editable == true) {
            undo.clear()
            redo.clear()
            editing = true
        }
    }

    fun change(revision: Revision, record: Boolean = true) {
        val doc = current ?: return
        if (!editing || !doc.content.editable || revision == doc.revision) return
        if (revision.textLength > MAX_READING_CHARS) {
            notify("Article too long.", true)
            return
        }
        if (record) {
            if (undo.size == 60) undo.removeFirst()
            undo.addLast(doc.revision)
            redo.clear()
        }
        current = doc.copy(revision = revision, updated = nowMillis())
        dirty = true
        autoSave?.cancel()
        autoSave = action { delay(450); flush() }
    }

    fun history(forward: Boolean) {
        val from = if (forward) redo else undo
        val to = if (forward) undo else redo
        val doc = current ?: return
        if (from.isNotEmpty()) {
            to.addLast(doc.revision)
            change(from.removeLast(), record = false)
        }
    }

    fun appendText(id: String?, text: String) {
        val doc = current
        if (doc == null || doc.id != id || !editing) {
            notify("Article closed. Import again in the intended editor.", true)
            return
        }
        val before = doc.revision.blocks.takeUnless { it.singleOrNull()?.text == "" }.orEmpty()
        val blocks = before + text.lines().map { Block(it) }
        if (before.isEmpty() && doc.content.citation == null && doc.content.original.blocks == listOf(Block(""))) {
            current = doc.copy(content = ArticleContent(doc.revision.copy(blocks = blocks), id = id))
        }
        change(doc.revision.copy(blocks = blocks))
    }

    private fun saveAndLeave(next: () -> Unit): Job? {
        autoSave?.cancel()
        if (!dirty) { next(); return null }
        return action { flush(); if (!dirty) next() }
    }

    suspend fun flush(force: Boolean = false) {
        writes.withLock {
            persistTheme()
            if (!dirty && !force) return
            val doc = current ?: return
            // A pause while typing should persist a recoverable draft, not make
            // the first few characters the permanent original for this session.
            val snapshot = doc.withOriginal()
            library.saveDocument(snapshot)
            reloadSaved()
            if (doc === current) {
                if (force) current = snapshot
                dirty = false
            }
        }
    }

    fun saveNow() {
        action { flush(true); notify("Saved offline") }
    }

    fun organize(doc: Document) {
        saveDocument(doc)
    }

    fun backup(save: (ByteArray) -> Unit) {
        action { flush(); save(library.backup()) }
    }

    fun restore(bytes: ByteArray) {
        action {
            writes.withLock {
                val oldCount = bookmarks.size
                val added = library.restore(bytes)
                reloadSaved()
                notify("Imported $added articles and ${bookmarks.size - oldCount} bookmarks. Existing items kept.")
            }
        }
    }

    fun close() {
        ready = false
        schedule?.cancel()
        refreshJob?.cancel()
        bodyJob?.cancel()
        searchJob?.cancel()
        extra.values.forEach { it.cancel() }
        if (http.isInitialized()) client.close()
        if (articleHttp.isInitialized()) articleHttp.value.close()
        opened?.close()
        opened = null
    }
}
