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

@Composable
internal fun Discover() {
    val shelf = LocalShelf.current
    if (shelf.emptyLibrary) {
        Pane(list = { Welcome() }, selected = false) { Sources(listOnly = true) }
        return
    }
    val scroll = rememberLazyListState()
    LaunchedEffect(shelf.search) { scroll.scrollToItem(0) }
    Pane(list = { SearchResults(scroll) }, selected = shelf.article != null) {
        val article = shelf.article ?: shelf.results.firstOrNull()
        if (article == null) {
            Empty(Icon.Book, "Article details", "Select a search result to check its source and available use.")
        } else {
            key(article.citation.key) { ArticleDetail(article) }
        }
    }
}

@Composable
private fun Welcome() {
    val shelf = LocalShelf.current
    val wide = LocalWide.current
    val selected = shelf.subscriptions.isNotEmpty()
    val failed = shelf.subscriptions.any { it.error != null }
    Column(
        Modifier.fillMaxSize().background(Paper).verticalScroll(rememberScrollState())
            .padding(bottom = LocalBarPadding.current).padding(24.dp),
        horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center,
    ) {
        BookArt(Modifier.widthIn(max = if (wide) 275.dp else if (selected) 166.dp else 215.dp).fillMaxWidth().aspectRatio(300f / 190f))
        Gap(16)
        Tag("Your reading library")
        Gap(12)
        Heading(if (failed) "No articles yet" else "Find your next reading", size = if (wide) 30 else 26, center = true)
        Gap(10)
        Label(
            when {
                failed -> "The selected feeds could not be refreshed. Check each source for details, then try again."
                selected -> "Refresh your sources to fill the library. After that, you can search here offline."
                else -> "Choose publications and refresh their feeds to start searching by topic or textbook unit."
            },
            Modifier.widthIn(max = 360.dp), Muted, center = true,
        )
        Gap(24)
        if (!wide) {
            if (selected) RefreshButton()
            Action(
                if (selected) "Manage sources" else "Choose sources",
                icon = Icon.Sources, kind = if (selected) Kind.Quiet else Kind.Primary,
            ) { shelf.navigate(Page.Sources) }
            Gap(16)
        }
        Helper("Already have reading material?")
        Gap(6)
        Action("New handout", icon = Icon.Add, kind = Kind.Secondary) { shelf.newHandout() }
    }
}

@Composable
private fun SearchResults(scroll: LazyListState) {
    val shelf = LocalShelf.current
    val wide = LocalWide.current
    val request = shelf.search
    val selected = if (wide) shelf.article ?: shelf.results.firstOrNull() else null
    val keys = remember(shelf.saved) { shelf.saved.mapTo(mutableSetOf()) { it.citation.key } }
    var filters by remember { mutableStateOf(false) }
    var topics by remember { mutableStateOf(false) }
    if (filters) FilterChoices { filters = false }
    if (topics) TopicChoices { topics = false }
    Column(Modifier.fillMaxSize()) {
        PageHeader("Discover") {
            if (!wide) IconAction(Icon.Sources, "Manage sources") { shelf.navigate(Page.Sources) }
            if (!shelf.sourcesBusy) IconAction(Icon.Refresh, "Refresh sources", background = Highlight, onClick = shelf::refresh)
        }
        Box(Modifier.padding(horizontal = 20.dp)) {
            Field(request.text, "Search articles", "Topic, textbook unit or keyword", limit = 256, search = true) {
                shelf.find(request.typing(it))
            }
        }
        Gap(10)
        // Keep only the search field pinned. The filters can be taller than
        // the remaining viewport on a phone with the keyboard open.
        LazyColumn(
            Modifier.weight(1f).fillMaxWidth(), state = scroll,
            contentPadding = PaddingValues(bottom = LocalBarPadding.current),
        ) {
            item {
                Column(Modifier.padding(horizontal = 20.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Choice("Textbook units", false, Icon.Book) { topics = true }
                        Choice(if (request.hasFilters) "Filtered" else "Filters", request.hasFilters, Icon.Filter) { filters = true }
                    }
                    if (request.hasFilters) ActiveFilters(request)
                    if (request.suggestions.isNotEmpty()) {
                        Helper("Also searching for")
                        if (wide) {
                            FlowRow(horizontalArrangement = Arrangement.spacedBy(7.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                Suggestions(request)
                            }
                        } else {
                            Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(7.dp)) {
                                Suggestions(request)
                            }
                        }
                    }
                    val count = shelf.results.size
                    val order = if (request.text.isBlank()) "Newest first" else "Best matches first"
                    Helper("$count ${if (count == 1) "article" else "articles"} · $order")
                }
                Gap(12)
                Rule()
            }
            if (shelf.results.isEmpty()) {
                item {
                    Empty(
                        Icon.Find, "No matches", "Try a broader topic or remove filters. Your cached articles are still available.",
                        scrollable = false,
                    ) {
                        Action("Clear search and filters", kind = Kind.Secondary) { shelf.find(Search()) }
                    }
                }
            } else {
                items(shelf.results, key = { it.citation.key }) { entry ->
                    ResultRow(entry, selected == entry, entry.citation.key in keys)
                    Rule()
                }
            }
        }
    }
}

@Composable
private fun ActiveFilters(request: Search) {
    val shelf = LocalShelf.current
    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        shelf.sources.find { it.id == request.sourceId }?.let {
            Choice(it.publication.name, true, Icon.Close) { shelf.find(request.copy(sourceId = null)) }
        }
        if (request.period != Period.Any) Choice(request.period.label, true, Icon.Close) {
            shelf.find(request.copy(period = Period.Any))
        }
        request.use?.let { Choice(it.label, true, Icon.Close) { shelf.find(request.copy(use = null)) } }
    }
}

@Composable
private fun Suggestions(request: Search) {
    val shelf = LocalShelf.current
    request.suggestions.forEach { term ->
        Choice(term, true, Icon.Close) { shelf.find(request.copy(omitted = request.omitted + term)) }
    }
}

@Composable
private fun ResultRow(entry: Article, selected: Boolean, saved: Boolean) {
    val shelf = LocalShelf.current
    val c = entry.citation
    Row(
        Modifier.fillMaxWidth().background(if (selected) Highlight else Panel)
            .clickable { shelf.select(entry) }.padding(start = 20.dp, end = 10.dp, top = 16.dp, bottom = 16.dp),
    ) {
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Label(c.publisher, color = Accent, weight = FontWeight.SemiBold, size = 13)
            Heading(c.title, size = 18)
            if (entry.preview.isNotBlank()) Label(entry.preview, color = Muted, size = 14, maxLines = shelf.theme.previewMaxLines)
            Helper("${c.published ?: "Date unavailable"} · ${entry.use.label}")
            val actions = LocalActions.current
            val host = c.url.substringAfter("://").substringBefore('/')
            Row(
                Modifier.clickable { actions.openOriginal(c.url) }
                    .semantics { contentDescription = "Open original at $host" }.padding(vertical = 5.dp),
                verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                Glyph(Icon.External, Accent, 15)
                Label(host, color = Accent, size = 13, maxLines = 1)
            }
        }
        if (saved) {
            IconAction(Icon.Check, "View saved article") { shelf.editSaved(shelf.saved.first { it.citation.key == c.key }) }
        } else IconAction(Icon.Saved, "Save article") { shelf.save(c) }
    }
}

@Composable
private fun ArticleDetail(article: Article) {
    val shelf = LocalShelf.current
    val actions = LocalActions.current
    val c = article.citation
    val saved = shelf.saved.firstOrNull { it.citation.key == c.key }
    Column(Modifier.fillMaxSize()) {
        if (!LocalWide.current) PageHeader("Article details", back = true)
        Column(
            Modifier.verticalScroll(rememberScrollState()).padding(if (LocalWide.current) 32.dp else 20.dp),
            verticalArrangement = Arrangement.spacedBy(18.dp),
        ) {
            Tag("${article.use.label} · ${c.published ?: "Date unavailable"}")
            SelectionContainer {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Heading(c.title, size = if (LocalWide.current) 28 else 24)
                    Label(c.credit, color = Accent, weight = FontWeight.Medium)
                    if (article.preview.isNotBlank()) Label(article.preview, size = 17)
                }
            }
            FlowRow(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Action("Open original", icon = Icon.External) { actions.openOriginal(c.url) }
                if (saved == null) {
                    Action("Save article", icon = Icon.Saved, kind = Kind.Secondary) { shelf.save(c) }
                } else {
                    Action("View saved notes", icon = Icon.Check, kind = Kind.Secondary) { shelf.editSaved(saved) }
                }
            }
            Rule()
            Tag("Source link")
            SelectionContainer { Label(c.url, color = Muted, size = 14) }
            if (article.topics.isNotBlank()) Helper("Topics · ${article.topics}")
            Tag("Use in a handout")
            Helper("Handouts include the citation, a link and your own notes. No publisher text is copied.")
            if (c.rights.isNotBlank()) Helper("Publisher notice · ${c.rights}")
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
    Modal("Filter articles", dismiss, "Apply filters", onConfirm = { shelf.find(selection); dismiss() }) {
        Tag("Source")
        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Choice("All sources", selection.sourceId == null) { selection = selection.copy(sourceId = null) }
            shelf.subscriptions.forEach {
                Choice(it.publication.name, selection.sourceId == it.id) { selection = selection.copy(sourceId = it.id) }
            }
        }
        Tag("Publication date")
        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Period.entries.forEach {
                Choice(it.label, selection.period == it) { selection = selection.copy(period = it) }
            }
        }
        Tag("Available use")
        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Choice("All", selection.use == null) { selection = selection.copy(use = null) }
            Use.entries.forEach {
                Choice(it.label, selection.use == it) { selection = selection.copy(use = it) }
            }
        }
        Action("Reset filters", kind = Kind.Quiet, compact = true) {
            selection = selection.copy(sourceId = null, period = Period.Any, use = null)
        }
    }
}
