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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import org.wd_fz.pressshelf.*
import top.yukonga.miuix.kmp.basic.Switch

private class SourceFilter(val title: String, val accepts: (Source) -> Boolean)

private val allFeeds = SourceFilter("All") { true }
private val subscribed = SourceFilter("Selected") { it.enabled }
private val sourceFilters = listOf(allFeeds, subscribed) + FeedTopic.entries.map { topic ->
    SourceFilter(topic.label) { it.publication.topic == topic }
}

@Composable
internal fun Sources(listOnly: Boolean = false) {
    val shelf = LocalShelf.current
    var query by remember { mutableStateOf("") }
    var filter by remember { mutableStateOf(allFeeds) }
    val scroll = rememberLazyListState()
    val chipScroll = rememberScrollState()
    val visible = remember(shelf.sources, query, filter) {
        val terms = query.trim().split(Regex("""\s+"""))
        shelf.sources.filter { source ->
            val p = source.publication
            filter.accepts(source) && terms.all { term ->
                p.name.contains(term, ignoreCase = true) || p.coverage.contains(term, ignoreCase = true) ||
                    p.topic.label.contains(term, ignoreCase = true)
            }
        }
    }
    LaunchedEffect(query, filter) { scroll.scrollToItem(0) }
    val selected = shelf.sources.find { it.id == shelf.sourceId }
    val detail = when {
        listOnly -> null
        LocalWide.current -> selected?.takeIf { it in visible } ?: visible.firstOrNull()
        else -> selected
    }
    val list: @Composable () -> Unit = {
        SourceList(visible, detail?.id, scroll, search = {
            Field(query, "Search sources", "Publication or topic", limit = 100, search = true) { query = it }
        }, filters = {
            val layout = if (LocalWide.current) Modifier else Modifier.horizontalScroll(chipScroll)
            FlowRow(
                Modifier.fillMaxWidth().then(layout).padding(horizontal = 20.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                for (option in sourceFilters) {
                    val title = when (option) {
                        allFeeds -> "All (${shelf.sources.size})"
                        subscribed -> "Selected (${shelf.subscriptions.size})"
                        else -> option.title
                    }
                    Choice(title, option == filter) { filter = option }
                }
            }
        }, reset = {
            query = ""
            filter = allFeeds
        })
    }
    val details: @Composable () -> Unit = {
        if (detail != null) {
            key(detail.id) { SourceDetail(detail) }
        } else {
            Empty(Icon.Sources, "Source details", "Choose a publication to see its feed and preview settings.")
        }
    }
    when {
        listOnly -> list()
        LocalWide.current -> Pane(list, selected != null, details)
        selected != null -> BackLayers(list, details)
        else -> BackLayers(preview = { ShelfPager(shelf, shelf.backTarget) }, content = list)
    }
}

@Composable
private fun SourceList(
    visible: List<Source>,
    detailId: String?,
    scroll: LazyListState,
    search: @Composable () -> Unit,
    filters: @Composable () -> Unit,
    reset: () -> Unit,
) {
    val shelf = LocalShelf.current
    val enabled = shelf.subscriptions.size
    val actions = LocalActions.current
    var adding by remember { mutableStateOf(false) }
    var worksheet by remember { mutableStateOf(false) }
    if (worksheet) Confirm(
        "Save pilot worksheet?",
        "This TXT file includes selected feed addresses, article titles and links for 15 searches. " +
            "Turn off private feeds first. The worksheet excludes previews, notes and drafts. It works offline.",
        "Choose destination", { worksheet = false },
    ) { shelf.worksheet(actions.saveWorksheet) }
    if (adding) NewSource(onAdded = reset) { adding = false }
    Column(Modifier.fillMaxSize().background(Panel)) {
        PageHeader("Sources", back = !LocalWide.current) {
            Action("Add feed", icon = Icon.Add, kind = Kind.Secondary, compact = true, enabled = !shelf.sourcesBusy) { adding = true }
        }
        Box(Modifier.padding(horizontal = 20.dp)) { search() }
        Gap(10)
        LazyColumn(Modifier.weight(1f), state = scroll) {
            item {
                filters()
                Gap(12)
                Rule()
            }
            if (visible.isEmpty()) {
                item {
                    Column(Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Helper("No matching sources. Try another topic or publication.")
                        Action("Show all sources", kind = Kind.Secondary, compact = true, onClick = reset)
                    }
                }
            }
            items(visible, key = { it.id }) { source ->
                val current = detailId == source.id
                Row(
                    Modifier.fillMaxWidth().background(if (current) Paper else Panel)
                        .clickable {
                            if (shelf.page != Page.Sources) shelf.navigate(Page.Sources)
                            shelf.sourceId = source.id
                        }
                        .padding(horizontal = 20.dp, vertical = 16.dp),
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    SourceMark(source)
                    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Label(source.publication.name, weight = FontWeight.SemiBold)
                        Helper(source.publication.coverage)
                        when {
                            source.error != null -> Label("Unavailable · ${source.count} cached", color = DangerText, size = 13)
                            source.stale(nowMillis()) -> Label("Stale · ${source.count} cached", color = DangerText, size = 13)
                            source.lastSuccess != null -> Label("${source.count} cached · ${source.format}", color = Accent, size = 13)
                        }
                    }
                    SubscriptionSwitch(source)
                }
                Rule()
            }
            if (shelf.page == Page.Sources && enabled > 0) {
                item {
                    Column(Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Tag("Classroom pilot")
                        Helper("Check two original links per feed and review the top five results for 15 teaching topics.")
                        Action(
                            if (shelf.preparingWorksheet) "Preparing…" else "Save pilot worksheet",
                            icon = Icon.Export, kind = Kind.Secondary, enabled = !shelf.sourcesBusy, compact = true,
                        ) { worksheet = true }
                    }
                }
            }
        }
        if (LocalShort.current) {
            RefreshButton(Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 6.dp), compact = true)
        } else Column(Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 14.dp)) {
            Helper(if (enabled == 0) "Choose at least one source to refresh." else "$enabled selected · Downloads only on request")
            Gap(10)
            RefreshButton(Modifier.fillMaxWidth())
            if (!shelf.emptyLibrary) {
                Gap(6)
                Action("Browse articles", Modifier.fillMaxWidth(), Icon.Find, Kind.Quiet, compact = true) {
                    shelf.navigate(Page.Discover)
                }
            }
        }
    }
}

@Composable
internal fun RefreshButton(modifier: Modifier = Modifier, compact: Boolean = false) {
    val shelf = LocalShelf.current
    Action(
        if (shelf.refreshing) "Refreshing…" else "Refresh sources", modifier,
        icon = Icon.Refresh, enabled = !shelf.sourcesBusy && shelf.subscriptions.isNotEmpty(),
        compact = compact, onClick = shelf::refresh,
    )
}

@Composable
private fun SourceMark(source: Source) {
    val dark = Panel.luminance() < 0.5f
    val (letters, color) = when (source.id) {
        "explores" -> "SN" to if (dark) Color(0xFF99CDFF) else Color(0xFF32618B)
        "smart-news", "travel", "smithsonian-history" -> "S" to if (dark) Color(0xFFFFB78D) else Color(0xFFA75526)
        "education", "environment", "arts" -> "TC" to if (dark) Color(0xFFFAB0CE) else Color(0xFF884C62)
        "knowable" -> "K" to Accent
        else -> {
            val publication = source.publication
            val initials = publication.name.substringBefore(" · ").split(" ").take(2)
                .joinToString("") { it.take(1) }.uppercase()
            initials to if (source.custom) Muted else Accent
        }
    }
    Box(
        Modifier.size(40.dp).clip(RoundedCornerShape(12.dp)).background(color.copy(alpha = 0.11f)),
        contentAlignment = Alignment.Center,
    ) { Label(letters, color = color, weight = FontWeight.Bold, size = 16, serif = true) }
}

@Composable
private fun SubscriptionSwitch(source: Source) {
    val shelf = LocalShelf.current
    Switch(
        checked = source.enabled,
        onCheckedChange = { shelf.enable(source, it) },
        modifier = Modifier.semantics { contentDescription = "Subscribe to ${source.publication.name}" },
        enabled = !shelf.sourcesBusy,
    )
}

private enum class SourcePrompt { Preview, Clear, Remove }

@Composable
private fun SourceDetail(source: Source) {
    val shelf = LocalShelf.current
    var prompt by remember { mutableStateOf<SourcePrompt?>(null) }
    val close = { prompt = null }
    when (prompt) {
        SourcePrompt.Preview -> Confirm(
            "Allow feed previews?",
            "Only enable this if the publisher permits you to keep short summaries on this device. " +
                "Previews are for local search and never appear in handouts.",
            "I have permission", close,
        ) { shelf.allowPreviews(source, true) }
        SourcePrompt.Clear, SourcePrompt.Remove -> {
            val remove = prompt == SourcePrompt.Remove
            val action = if (remove) "Remove source" else "Clear cache"
            Confirm(
                "$action?", "This clears cached search results for this feed. Your saved articles, notes and drafts will stay.",
                action, close,
            ) { shelf.clearSource(source, remove) }
        }
        null -> Unit
    }
    Column(Modifier.fillMaxSize()) {
        if (!LocalWide.current) PageHeader("Source details", back = true)
        Column(
            Modifier.verticalScroll(rememberScrollState()).padding(if (LocalWide.current) 32.dp else 20.dp),
            verticalArrangement = Arrangement.spacedBy(17.dp)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                SourceMark(source)
                Spacer(Modifier.weight(1f))
                Helper(if (source.enabled) "Subscribed" else "Off")
                Gap(10)
                SubscriptionSwitch(source)
            }
            Heading(source.publication.name)
            Label(source.publication.coverage, color = Muted)
            Rule()
            Tag("Refresh status")
            val state = when {
                source.error != null -> "${source.error} Previous results are kept."
                source.lastSuccess == null -> "Not refreshed yet."
                source.stale(nowMillis()) -> "Stale. The last refresh or newest article is over 30 days old."
                else -> "Up to date"
            }
            Label(state, color = if (source.error != null || source.stale(nowMillis())) DangerText else Ink)
            if (source.lastSuccess != null) {
                Helper("${source.format} · ${source.count} cached · Newest ${source.newest ?: "unknown"}\nLast success ${utcDay(source.lastSuccess)} UTC")
            }
            SelectionContainer {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Helper("Feed URL")
                    Label(source.publication.url, color = Accent, size = 14)
                    if (source.finalUrl != null && source.finalUrl != source.publication.url) {
                        Helper("Final URL")
                        Label(source.finalUrl, color = Accent, size = 14)
                    }
                }
            }
            Rule()
            Tag("Available use")
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                Label("Allow short previews", Modifier.weight(1f), weight = FontWeight.SemiBold)
                Switch(
                    source.previewAllowed, { if (it) prompt = SourcePrompt.Preview else shelf.allowPreviews(source, false) },
                    modifier = Modifier.semantics { contentDescription = "Allow short previews" }, enabled = !shelf.sourcesBusy,
                )
            }
            Helper("Only metadata and links are stored by default. Each successful refresh replaces the previous feed snapshot. Saved citations are kept separately.")
            FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                if (source.count > 0) Action("Clear cache", kind = Kind.Secondary, enabled = !shelf.sourcesBusy) {
                    prompt = SourcePrompt.Clear
                }
                if (source.custom) Action("Remove source", kind = Kind.Danger, enabled = !shelf.sourcesBusy) {
                    prompt = SourcePrompt.Remove
                }
            }
        }
    }
}

@Composable
private fun NewSource(onAdded: () -> Unit, dismiss: () -> Unit) {
    val shelf = LocalShelf.current
    var name by remember { mutableStateOf("") }
    var url by remember { mutableStateOf("") }
    Modal("Add a feed", dismiss, "Add feed", name.isNotBlank() && url.isNotBlank(), {
        shelf.addSource(name, url) {
            onAdded()
            dismiss()
        }
    }) {
        Field(name, "Publication name", "School magazine", limit = 100) { name = it }
        Field(url, "RSS or Atom URL", "https://example.org/feed") { url = it }
        Helper("Use a public HTTPS address. The feed will be selected for your next refresh.")
    }
}
