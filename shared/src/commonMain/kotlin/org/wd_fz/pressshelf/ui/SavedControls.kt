package org.wd_fz.pressshelf.ui

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import org.wd_fz.pressshelf.*

private data class Labels(val collections: List<String>, val tags: List<String>)

@Composable
private fun savedLabels(): Labels {
    val shelf = LocalShelf.current
    return remember(shelf.documents, shelf.bookmarks) {
        fun choices(values: List<String>) = values.map(String::trim).filter(String::isNotEmpty)
            .distinctBy { it.lowercase() }.sortedBy { it.lowercase() }
        Labels(
            choices(shelf.documents.map { it.collection } + shelf.bookmarks.map { it.collection }),
            choices(shelf.documents.flatMap { it.tags.tagNames() } + shelf.bookmarks.flatMap { it.tags.tagNames() }),
        )
    }
}

@Composable
internal fun SavedControls(offlineCount: Int, bookmarkCount: Int) {
    val shelf = LocalShelf.current
    val query = shelf.savedSearch
    val links = shelf.showingBookmarks
    var filterOpen by remember { mutableStateOf(false) }
    if (filterOpen) {
        val labels = savedLabels()
        var draft by remember { mutableStateOf(query) }
        Modal("Filter and sort", { filterOpen = false }, "Apply", onConfirm = {
            shelf.savedSearch = draft
            filterOpen = false
        }) {
            Label("Sort by")
            Options {
                SavedOrder.entries.forEach { order ->
                    Choice(order.label, draft.order == order) { draft = draft.copy(order = order) }
                }
            }
            if (labels.collections.isNotEmpty()) {
                Label("Collection")
                Options {
                    Choice("All collections", draft.collection.isEmpty()) { draft = draft.copy(collection = "") }
                    for (name in labels.collections) {
                        val selected = draft.collection.equals(name, true)
                        Choice(name, selected) { draft = draft.copy(collection = if (selected) "" else name) }
                    }
                }
            }
            if (labels.tags.isNotEmpty()) {
                Label("Tags")
                Helper("Match every selected tag.")
                Options {
                    for (name in labels.tags) {
                        val current = draft.tags.find { it.equals(name, true) }
                        Choice(name, current != null) {
                            draft = draft.copy(tags = if (current == null) draft.tags + name else draft.tags - current)
                        }
                    }
                }
            }
            if (labels.tags.isEmpty() && labels.collections.isEmpty())
                Helper("Use Organize on an article or bookmark to add collections and tags.")
            Action("Reset filters", kind = Kind.Quiet, compact = true) { draft = SavedSearch(text = query.text) }
        }
    }
    Column(Modifier.padding(horizontal = 18.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Field(query.text, "Search saved", "Title, text, author or notes", search = true) {
            shelf.savedSearch = query.copy(text = it)
        }
        Row(verticalAlignment = Alignment.CenterVertically) {
            Row(Modifier.weight(1f).horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                Choice("Offline · $offlineCount", !links) { shelf.showingBookmarks = false }
                Choice("Bookmarks · $bookmarkCount", links) { shelf.showingBookmarks = true }
            }
            IconAction(Icon.Filter, "Filter and sort", if (query.filtered || query.order != SavedOrder.Recent) Accent else Ink) {
                filterOpen = true
            }
        }
        if (query.filtered || query.order != SavedOrder.Recent) {
            Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                if (query.order != SavedOrder.Recent)
                    Choice(query.order.label, true, Icon.Close) { shelf.savedSearch = query.copy(order = SavedOrder.Recent) }
                if (query.collection.isNotEmpty())
                    Choice(query.collection, true, Icon.Close) { shelf.savedSearch = query.copy(collection = "") }
                for (tag in query.tags)
                    Choice("#$tag", true, Icon.Close) { shelf.savedSearch = query.copy(tags = query.tags - tag) }
            }
        }
        Gap(2)
    }
}

@Composable
private fun Options(content: @Composable FlowRowScope.() -> Unit) {
    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp),
        content = content)
}

@Composable
internal fun Organize(
    collection: String, tags: String, notes: String, dismiss: () -> Unit,
    save: (String, String, String) -> Unit,
) {
    var folder by remember { mutableStateOf(collection) }
    var labels by remember { mutableStateOf(tags) }
    var personal by remember { mutableStateOf(notes) }
    val known = savedLabels()
    Modal("Organize", dismiss, "Save", onConfirm = {
        save(folder.trim(), labels.tagNames().joinToString(", "), personal)
        dismiss()
    }) {
        Field(folder, "Collection", "Choose or type a name") { folder = it }
        if (known.collections.isNotEmpty()) {
            Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                for (name in known.collections) {
                    val selected = name.equals(folder.trim(), true)
                    Choice(name, selected) { folder = if (selected) "" else name }
                }
            }
        }
        Field(labels, "Tags", "Separate with commas") { labels = it }
        if (known.tags.isNotEmpty()) {
            val chosen = labels.tagNames()
            Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                for (name in known.tags) {
                    val current = chosen.find { it.equals(name, true) }
                    Choice(name, current != null) {
                        labels = (if (current == null) chosen + name else chosen - current).joinToString(", ")
                    }
                }
            }
        }
        Field(personal, "Personal notes", lines = 4, limit = 64000) { personal = it }
    }
}
