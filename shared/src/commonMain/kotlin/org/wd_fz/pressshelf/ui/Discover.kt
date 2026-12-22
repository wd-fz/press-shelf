package org.wd_fz.pressshelf.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import org.wd_fz.pressshelf.*
import kotlinx.coroutines.launch

@Composable
internal fun Discover() {
    val shelf = LocalShelf.current
    val scroll = rememberLazyListState()
    // LazyColumn preserves the first visible key when faster providers are overtaken.
    // Schedule the new position for the next measure. Forcing a measure here can
    // re-enter a pending composition when several providers finish in one frame.
    var moved by remember(shelf.search) { mutableStateOf(false) }
    LaunchedEffect(shelf.search) {
        scroll.requestScrollToItem(0)
        snapshotFlow { scroll.isScrollInProgress }.collect { scrolling ->
            if (scrolling) moved = true
        }
    }
    LaunchedEffect(shelf.results.firstOrNull()?.citation?.key) {
        if (!moved && !scroll.isScrollInProgress) scroll.requestScrollToItem(0)
    }
    Pane(list = { SearchResults(scroll) }, selected = shelf.article != null) { Reader() }
}

@Composable
private fun SearchResults(scroll: LazyListState) {
    val shelf = LocalShelf.current
    val query = shelf.search
    var modal by remember { mutableStateOf("") }
    val close = { modal = "" }
    when (modal) {
        "topics" -> TopicChoices(close)
        "filters" -> FilterChoices(close)
        "providers" -> ProviderStatus(close)
    }
    Column(Modifier.fillMaxSize().background(Paper)) {
        PageHeader("Search") {
            if (!LocalWide.current) Action("New article", icon = Icon.Add, kind = Kind.Secondary, compact = true) { shelf.newArticle() }
        }
        Column(Modifier.padding(horizontal = 18.dp)) {
            Field(query.text, "Search articles", "Search articles and topics", limit = 256, search = true) {
                shelf.find(query.typing(it))
            }
            Gap(10)
            Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(7.dp)) {
                Choice("Topics", false, Icon.Book) { modal = "topics" }
                Choice("Filters", query.hasFilters, Icon.Filter) { modal = "filters" }
                if (query.hasFilters) Choice("Reset", false, Icon.Close) { shelf.find(Search(query.text)) }
                query.suggestions.forEach { term ->
                    Choice(term, true, Icon.Close) { shelf.find(query.copy(omitted = query.omitted + term)) }
                }
            }
            val failed = shelf.remote.values.count { it.error != null }
            val enabled = archives.count { it.id !in shelf.prefs.disabled }
            val status = when {
                !shelf.prefs.online -> "Offline · Online requests disabled"
                enabled == 0 -> "Local index only"
                query.text.isBlank() -> "Queries go to $enabled enabled archives"
                shelf.pending.isNotEmpty() -> "Searching ${shelf.pending.size} archives…"
                failed > 0 && failed == shelf.remote.size -> "Offline or unavailable · Local results"
                failed > 0 -> "$failed archives unavailable · Details"
                shelf.remote.isEmpty() -> "Local index only"
                else -> "Online · ${shelf.remote.size} archives"
            }
            Row(Modifier.fillMaxWidth().clickable { modal = "providers" }.padding(vertical = 11.dp),
                verticalAlignment = Alignment.CenterVertically) {
                Helper(status, Modifier.weight(1f))
                Label(if (query.text.isBlank()) "Details" else "Search more", color = Accent, size = 13)
                Glyph(Icon.Right, Accent, 15)
            }
        }
        Rule()
        LazyColumn(state = scroll, contentPadding = PaddingValues(bottom = LocalBarPadding.current + 20.dp)) {
            if (shelf.results.isEmpty()) item {
                if (query.text.isBlank() && !query.hasFilters && shelf.prefs.online) {
                    Empty(Icon.Find, "Find an article", "Search by keyword or choose a topic to explore the archives.", false) {
                        Action("Choose a topic") { modal = "topics" }
                    }
                } else {
                    Empty(Icon.Find, if (shelf.pending.isEmpty()) "No matches" else "Searching…",
                        "Try a different topic, widen the date range or search a publisher directly.", false) {
                        Action("Search more") { modal = "providers" }
                    }
                }
            }
            items(shelf.results, key = { it.citation.key }) { entry ->
                val c = entry.citation
                val state = when {
                    shelf.documents.any { it.id == c.key } -> "Saved offline"
                    shelf.prefs.online -> "Open reader"
                    entry.preview.isNotBlank() -> "Cached preview"
                    else -> "Publisher page"
                }
                Column(Modifier.fillMaxWidth().background(if (LocalWide.current && shelf.article == entry) Highlight else Paper)
                    .clickable { shelf.select(entry) }.padding(horizontal = 20.dp, vertical = 15.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Label(c.publisher, color = Accent, size = 13, weight = FontWeight.SemiBold)
                    Label(c.title, size = 19, weight = FontWeight.Bold, serif = true)
                    if (entry.preview.isNotBlank()) Label(entry.preview, color = Muted, size = 14, maxLines = shelf.theme.previewMaxLines)
                    Helper(listOfNotNull(c.published, state).joinToString("   ·   "))
                }
                Rule()
            }
            if (query.text.isNotBlank()) item {
                Action("Search more", Modifier.fillMaxWidth().padding(16.dp), kind = Kind.Secondary) { modal = "providers" }
            }
        }
    }
}

@Composable
private fun ProviderStatus(dismiss: () -> Unit) {
    val shelf = LocalShelf.current
    val actions = LocalActions.current
    val query = shelf.search
    Modal("Search more", dismiss) {
        Helper("Search terms are sent to enabled archives. Change providers in Settings. Results cover part of each archive.")
        archives.forEach { a ->
            val result = shelf.remote[a.id]
            val status = when {
                !shelf.prefs.online || a.id in shelf.prefs.disabled -> "Off"
                a.id in shelf.pending -> "Searching…"
                result == null -> a.coverage
                else -> result.error ?: "${result.hits.size} results"
            }
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) { Label(a.name); Helper(status) }
                if (result?.next != null && a.id !in shelf.pending)
                    Action(if (result.error == null) "More" else "Retry", compact = true) { shelf.more(a.id) }
            }
        }
        if (query.text.isNotBlank()) {
            val scope = rememberCoroutineScope()
            val vault = actions.credential
            var domain by remember { mutableStateOf("") }
            if (vault != null && shelf.prefs.online) {
                Tag("Brave Search · Optional")
                Helper("One request per tap with your token from Settings. Date filters exclude undated web results.")
                Field(domain, "Publisher domain") { domain = it.trim().lowercase() }
                val valid = isPublisherDomain(domain)
                if (domain.isNotEmpty() && !valid) Helper("Enter a public domain without a scheme or path.")
                Action("Search with Brave", compact = true, enabled = "brave" !in shelf.pending && valid) {
                    val host = domain
                    scope.launch {
                        val token = runCatching { vault(null) }.getOrNull()
                        if (token.isNullOrBlank()) shelf.notify("Set your API token in Settings.", true)
                        else { shelf.more("brave", Brave(token, host)); dismiss() }
                    }
                }
                shelf.remote["brave"]?.let { Helper(it.error ?: "${it.hits.size} web results") }
            }
            Tag("Search a site in your browser")
            Helper("Opens a site-specific Google search outside PressShelf.")
            shelf.sources.filterNot { it.custom }.forEach { source ->
                Action(source.publication.name, icon = Icon.External, compact = true, kind = Kind.Quiet) {
                    actions.openOriginal(browserSearch(query.text, source.publication))
                }
            }
        }
    }
}

@Composable
private fun TopicChoices(dismiss: () -> Unit) {
    val shelf = LocalShelf.current
    Modal("Textbook units", dismiss) {
        Helper("Choose a unit, then remove any search terms you don’t need.")
        textbookThemes.keys.forEach { name ->
            Row(
                Modifier.fillMaxWidth().clickable { shelf.find(shelf.search.typing(name)); dismiss() }.padding(vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Label(name, Modifier.weight(1f), weight = FontWeight.Medium)
                Glyph(Icon.Right, Muted, 17)
            }
        }
    }
}

@Composable
private fun FilterChoices(dismiss: () -> Unit) {
    val shelf = LocalShelf.current
    var selection by remember { mutableStateOf(shelf.search) }
    val valid = listOfNotNull(selection.from, selection.until).all(::validDay) &&
        (selection.from ?: "") <= (selection.until ?: "9999")
    Modal("Filter articles", dismiss, "Apply filters", enabled = valid, onConfirm = { shelf.find(selection); dismiss() }) {
        Tag("Source")
        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Choice("All sources", selection.sourceId == null) { selection = selection.copy(sourceId = null) }
            (archives.map { it.id to it.name } + ("noaa" to "NOAA") +
                shelf.subscriptions.map { it.id to it.publication.name }).distinctBy { it.first }.forEach { (id, name) ->
                Choice(name, selection.sourceId == id) { selection = selection.copy(sourceId = id) }
            }
        }
        Tag("Publication date")
        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Period.entries.forEach {
                Choice(it.label, selection.period == it) { selection = selection.copy(period = it) }
            }
        }
        Field(selection.from.orEmpty(), "From", "YYYY-MM-DD", limit = 10) { selection = selection.copy(from = it.ifBlank { null }) }
        Field(selection.until.orEmpty(), "Through", "YYYY-MM-DD", limit = 10) { selection = selection.copy(until = it.ifBlank { null }) }
        if (!valid) Helper("Use YYYY-MM-DD in chronological order.")
        Tag("Feed preview")
        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Choice("All", selection.use == null) { selection = selection.copy(use = null) }
            Use.entries.forEach {
                Choice(it.label, selection.use == it) { selection = selection.copy(use = it) }
            }
        }
        Action("Reset filters", kind = Kind.Quiet, compact = true) {
            selection = Search(selection.text)
        }
    }
}
