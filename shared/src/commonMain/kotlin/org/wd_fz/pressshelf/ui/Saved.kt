package org.wd_fz.pressshelf.ui

import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.*
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.*
import androidx.compose.ui.text.font.*
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import org.wd_fz.pressshelf.*
import top.yukonga.miuix.kmp.basic.Text

@Composable
internal fun Saved() {
    val shelf = LocalShelf.current
    val query = shelf.savedSearch
    val links = shelf.showingBookmarks
    val docs = remember(query, shelf.documents) { query.documents(shelf.documents) }
    val bookmarks = remember(query, shelf.bookmarks) { query.bookmarks(shelf.bookmarks) }
    val empty = if (links) bookmarks.isEmpty() else docs.isEmpty()
    var remove by remember { mutableStateOf<SavedArticle?>(null) }
    remove?.let { item ->
        Confirm("Remove bookmark?", "This removes the link, labels and personal notes.", "Remove", { remove = null }) {
            shelf.unbookmark(item.citation.key)
        }
    }
    Pane(list = {
        Column(Modifier.fillMaxSize().background(Paper)) {
            PageHeader("Saved") {
                if (!LocalWide.current) Action("New article", compact = true, icon = Icon.Add) { shelf.newArticle() }
            }
            SavedControls(docs.size, bookmarks.size)
            Rule()
            val scroll = key(links, query) { rememberLazyListState() }
            LazyColumn(state = scroll, contentPadding = PaddingValues(bottom = LocalBarPadding.current + 16.dp)) {
                if (empty) item {
                    when {
                        query.active -> Empty(Icon.Find, "No matches", "Try a different search or remove a filter.", false) {
                            Action("Clear search and filters", kind = Kind.Secondary) { shelf.savedSearch = SavedSearch() }
                        }
                        links -> Empty(Icon.Saved, "No bookmarks", "Bookmark publisher links to read later.", false)
                        else -> Empty(Icon.Book, "No offline articles", "Save complete articles or create one from your own text.", false)
                    }
                }
                if (links) {
                    items(bookmarks, key = { "link:" + it.citation.key }) { item ->
                        Row(Modifier.fillMaxWidth().clickable { shelf.select(Article("bookmarks", item.citation.key, item.citation)) }
                            .padding(18.dp), verticalAlignment = Alignment.CenterVertically) {
                            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                if (item.collection.isNotBlank()) Tag(item.collection)
                                Heading(item.citation.title, size = 19)
                                Helper(item.citation.credit)
                                if (item.tags.isNotBlank()) Label(item.tags, color = Accent, size = 14)
                                if (item.notes.text.isNotBlank()) Label(item.notes.text, color = Muted, size = 14, maxLines = 2)
                            }
                            IconAction(Icon.Close, "Remove bookmark") { remove = item }
                        }
                        Rule()
                    }
                } else {
                    items(docs, key = { it.id }) { doc ->
                        Column(Modifier.fillMaxWidth().clickable { shelf.read(doc) }.padding(18.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            if (doc.collection.isNotBlank()) Tag(doc.collection)
                            Heading(doc.revision.label, size = 19)
                            Helper("Updated ${localDateTime(doc.updated)} · ${doc.content.citation?.publisher ?: "Personal"}")
                            if (doc.tags.isNotBlank()) Label(doc.tags, color = Accent, size = 14)
                        }
                        Rule()
                    }
                }
            }
        }
    }, selected = shelf.article != null) { Reader() }
}

@Composable
internal fun Block.styled(open: ((String) -> Unit)? = null): AnnotatedString {
    val accent = Accent
    return buildAnnotatedString {
        append(text)
        for (mark in marks) {
            addStyle(SpanStyle(
                fontWeight = if (mark.bold) FontWeight.Bold else null,
                fontStyle = if (mark.italic) FontStyle.Italic else null,
                textDecoration = if (mark.underline || mark.url != null) TextDecoration.Underline else null,
                color = if (mark.url != null) accent else androidx.compose.ui.graphics.Color.Unspecified,
            ), mark.start, mark.end)
            if (mark.url != null && open != null && webLink(mark.url) != null)
                addLink(LinkAnnotation.Url(mark.url, linkInteractionListener = { open(mark.url) }), mark.start, mark.end)
        }
    }
}

@Composable
internal fun Reader() {
    val shelf = LocalShelf.current
    val actions = LocalActions.current
    val article = shelf.article
    if (article == null) {
        Empty(Icon.Book, "Choose an article", "Select a result to read it here. Offline articles are always available in Saved.")
        return
    }
    val doc = shelf.current
    val citation = doc?.content?.citation ?: article.citation.takeIf { it.url.isNotBlank() }
    val stored = doc != null && shelf.documents.any { it.id == doc.id }
    val bookmark = if (citation != null) shelf.bookmarks.find { it.citation.key == citation.key } else null
    var modal by remember(article) { mutableStateOf("") }
    var original by remember(article) { mutableStateOf(false) }
    val shown = if (original) doc?.original() else doc
    val prefs = shelf.prefs
    val close = { modal = "" }
    when (modal) {
        "remove" -> if (doc != null) Confirm("Delete offline article?", "Removes the original and your edited version.", "Delete", close) {
            shelf.remove(doc.id)
        }
        "permission" -> if (doc != null && doc.content.complete && !doc.content.reusable) {
            var adapt by remember { mutableStateOf(false) }
            Modal("Save with permission", close, "Confirm and save", onConfirm = {
                shelf.saveDocument(doc.copy(content = doc.content.authorizedImport(adapt)))
                close()
            }) {
                Label("Only save text you own or have permission to reuse. Keep the source credit and follow the publisher’s terms.")
                citation?.rights?.takeIf { it.isNotBlank() }?.let { Helper(it) }
                Choice("Original only", !adapt) { adapt = false }
                Choice("Editable copy", adapt) { adapt = true }
                Helper(if (adapt) "I have permission to save, adapt and export this article."
                    else "I have permission to save and export this article unchanged.")
            }
        }
        "reading" -> Modal("Reading", close) { ReadingPreferences() }
        "organize" -> if (stored) {
            Organize(doc.collection, doc.tags, doc.notes, close) { folder, tags, notes ->
                shelf.organize(doc.copy(tags = tags, collection = folder, notes = notes, updated = nowMillis()))
            }
        } else if (bookmark != null) {
            Organize(bookmark.collection, bookmark.tags, bookmark.notes.text, close) { folder, tags, notes ->
                val value = if (notes == bookmark.notes.text) bookmark.notes else Notes(introduction = notes)
                shelf.bookmark(bookmark.copy(tags = tags, collection = folder, notes = value), organize = true)
            }
        }
    }
    Column(Modifier.fillMaxSize().background(Paper)) {
        PageHeader(if (stored) "Saved offline" else if (bookmark != null) "Bookmarked" else "Reader", back = !LocalWide.current) {
            IconAction(Icon.Book, "Reading settings") { modal = "reading" }
            if (stored) IconAction(Icon.Trash, "Delete article", DangerText) { modal = "remove" }
        }
        Column(Modifier.weight(1f).fillMaxWidth().verticalScroll(key(article) { rememberScrollState() })
            .padding(horizontal = if (LocalWide.current) 32.dp else 20.dp), verticalArrangement = Arrangement.spacedBy(13.dp)) {
            Heading(shown?.revision?.label ?: article.citation.title, size = 27)
            if (citation != null) Helper(citation.credit)
            if (doc?.content?.complete != true) {
                if (doc != null || article.preview.isNotBlank()) Tag("Partial preview")
                if (shelf.bodyStatus.isNotBlank()) Helper(shelf.bodyStatus)
                if (doc == null && article.preview.isNotBlank()) Label(article.preview, size = prefs.font, serif = prefs.serif)
                if (citation != null && !shelf.retrieving) {
                    if (citation.url.startsWith("https://"))
                        Action("View publisher page", kind = Kind.Secondary) { actions.viewPage(citation.url) }
                    if (shelf.prefs.online) Action("Retry full text", kind = Kind.Quiet) { shelf.select(article) }
                }
            }
            if (doc == null) {
                if (bookmark != null && bookmark.notes.text.isNotBlank()) {
                    Tag("Personal notes")
                    Label(bookmark.notes.text)
                }
            } else if (shown != null) {
                if (doc.hasOriginal && doc.changed) Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Choice("Edited", !original) { original = false }
                    Choice("Original", original) { original = true }
                }
                if (doc.content.permission == Permission.Unchanged) Helper("Original text only · Notes are separate")
                SelectionContainer {
                    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        var number = 0
                        for (b in shown.revision.blocks) {
                            val prefix = when (b.style) {
                                Style.Bullet -> "•  "
                                Style.Number -> "${++number}.  "
                                else -> ""
                            }
                            val heading = b.style == Style.Heading || b.style == Style.Subheading
                            Text(AnnotatedString(prefix) + b.styled(actions.openOriginal), color = Ink,
                                fontSize = (prefs.font + if (heading) 4 else 0).sp,
                                fontFamily = if (prefs.serif) FontFamily.Serif else FontFamily.SansSerif,
                                fontWeight = if (heading) FontWeight.Bold else FontWeight.Normal,
                                lineHeight = (prefs.font * 1.65).sp)
                        }
                    }
                }
                if (doc.notes.isNotBlank()) { Tag("Personal notes"); Label(doc.notes) }
            }
            if (citation?.rights?.isNotBlank() == true) Helper(citation.rights)
            Gap(20)
        }
        Rule()
        FlowRow(Modifier.fillMaxWidth().padding(10.dp), horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp)) {
            if (doc != null && shown != null && doc.content.reusable) {
                if (!stored) Action("Save", compact = true) { shelf.saveDocument(doc) }
                if (doc.content.editable) Action("Edit", compact = true, kind = Kind.Secondary) { shelf.edit() }
                Action("Export DOCX", compact = true) { actions.export(shown) }
                if (stored) Action("Organize", compact = true, kind = Kind.Quiet) { modal = "organize" }
            } else if (citation != null) {
                if (doc?.content?.complete == true) Action("Save", compact = true) { modal = "permission" }
                if (bookmark == null) {
                    Action("Bookmark", compact = true,
                        kind = if (doc?.content?.complete == true) Kind.Secondary else Kind.Primary) {
                        shelf.bookmark(SavedArticle(citation))
                    }
                } else {
                    Action("Organize", compact = true, kind = Kind.Secondary) { modal = "organize" }
                }
            }
            if (citation != null) Action("Open original", kind = Kind.Quiet, compact = true) { actions.openOriginal(citation.url) }
        }
    }
}
