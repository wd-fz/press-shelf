package org.wd_fz.pressshelf.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import org.wd_fz.pressshelf.*

@Composable
internal fun Handouts() {
    val shelf = LocalShelf.current
    val current = shelf.draft
    Pane(
        list = {
            Column(Modifier.fillMaxSize()) {
                PageHeader("Handouts") {
                    if (!LocalWide.current) IconAction(Icon.Add, "New handout", background = Highlight) { shelf.newHandout() }
                }
                if (shelf.drafts.isEmpty()) {
                    Empty(Icon.Handout, "No drafts yet", "Paste your own reading, import a TXT file or choose saved articles. You can work entirely offline.") {
                        Action("New handout", icon = Icon.Add) { shelf.newHandout() }
                    }
                } else {
                    TagRow("Drafts on this device")
                    Rule()
                    LazyColumn(
                        Modifier.fillMaxSize(),
                        contentPadding = PaddingValues(bottom = LocalBarPadding.current),
                    ) {
                        items(shelf.drafts, key = { it.id }) { draft ->
                            val selected = current?.id == draft.id
                            Row(
                                Modifier.fillMaxWidth().background(if (selected) Highlight else Panel)
                                    .clickable { if (!selected) shelf.openHandout(draft.id) }.padding(20.dp),
                                horizontalArrangement = Arrangement.spacedBy(14.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Glyph(Icon.Handout, Accent, 23)
                                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(5.dp)) {
                                    Heading(draft.heading, size = 18)
                                    val count = draft.sourceCount
                                    Helper("${utcDay(draft.updated)} · $count ${if (count == 1) "citation" else "citations"}")
                                }
                                Glyph(Icon.Right, Muted, 17)
                            }
                            Rule()
                        }
                    }
                }
            }
        },
        selected = current != null,
    ) {
        if (current == null) {
            Empty(Icon.Book, "Prepare a reading lesson", "Select a draft or start a new handout. Export to Word when you’re ready to share it.")
        } else key(current.id) { Editor(current) }
    }
}

@Composable
private fun TagRow(text: String) = Box(Modifier.padding(start = 20.dp, bottom = 14.dp)) { Tag(text) }

@Composable
private fun Editor(value: Handout) {
    val shelf = LocalShelf.current
    val actions = LocalActions.current
    var adding by remember { mutableStateOf(false) }
    var deleting by remember { mutableStateOf(false) }
    val exists = shelf.drafts.any { it.id == value.id }

    if (deleting) Confirm(
        "Delete draft?", "The draft will be removed from this device. Exported files and saved articles will stay.",
        "Delete draft", { deleting = false },
    ) { shelf.deleteHandout(value.id) }
    if (adding) AddSaved(value) { adding = false }

    Column(Modifier.fillMaxSize()) {
        PageHeader(if (exists) "Edit handout" else "New handout", back = !LocalWide.current) {
            Action("Save draft", kind = Kind.Secondary, compact = true, onClick = shelf::saveNow)
        }
        Rule()
        Column(
            Modifier.weight(1f).fillMaxWidth().verticalScroll(rememberScrollState()).padding(20.dp),
            verticalArrangement = Arrangement.spacedBy(17.dp),
        ) {
            Field(value.title, "Handout title", "Reading handout", limit = 300) { shelf.update(value.copy(title = it)) }
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Tag("Your text")
                Spacer(Modifier.weight(1f))
                Action("Import TXT", icon = Icon.Import, kind = Kind.Secondary, compact = true) {
                    actions.importText(value.id)
                }
            }
            Field(value.reading, "Reading", "Paste your own text here…", lines = 6, limit = MAX_READING_CHARS) {
                shelf.update(value.copy(reading = it))
            }
            val words = remember(value.reading) { value.wordCount }
            Helper("$words ${if (words == 1) "word" else "words"} · Imports append to the reading. Only use text you have permission to share.")
            Rule()
            Tag("Lesson notes")
            NotesFields(value.notes) { shelf.update(value.copy(notes = it)) }
            Rule()
            Tag("Sources · ${value.sources.size}")
            Helper("Citations include links and a copy of your notes. Changes here won’t edit Saved articles.")
            value.sources.forEachIndexed { index, item ->
                key(item.citation.key) {
                    SourceInDraft(item, index,
                        remove = { shelf.update(value.copy(sources = value.sources - item)) },
                        edit = { notes ->
                            val updated = value.sources.toMutableList()
                            updated[index] = item.copy(notes = notes)
                            shelf.update(value.copy(sources = updated))
                        }
                    )
                }
            }
            Action("Add saved articles", icon = Icon.Add, kind = Kind.Secondary) { adding = true }
            if (exists) Action("Delete draft", icon = Icon.Trash, kind = Kind.Danger) { deleting = true }
        }
        Rule()
        Column(Modifier.fillMaxWidth().background(Panel).padding(horizontal = 20.dp, vertical = 12.dp)) {
            if (!LocalShort.current) {
                Helper(when {
                    shelf.dirty -> "Saving draft…"
                    exists -> "Saved on this device"
                    else -> "Changes save automatically on this device."
                })
                Gap(8)
            }
            Action(
                "Export to DOCX", Modifier.fillMaxWidth(), Icon.Export,
                enabled = value.title.isNotBlank() || value.sources.isNotEmpty() || value.reading.isNotBlank() || value.notes != Notes(),
            ) { actions.export(value) }
        }
    }
}

@Composable
private fun SourceInDraft(item: SavedArticle, index: Int, remove: () -> Unit, edit: (Notes) -> Unit) {
    var editing by remember { mutableStateOf(false) }
    var removing by remember { mutableStateOf(false) }
    if (removing) Confirm(
        "Remove citation?", "This also removes the attached notes from this handout. The saved article will stay.",
        "Remove citation", { removing = false }, remove
    )
    Column(Modifier.fillMaxWidth().background(Highlight, Edge).padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Label("${index + 1}. ${item.citation.title}", weight = FontWeight.SemiBold)
        Helper(item.citation.credit)
        FlowRow {
            Action(if (editing) "Hide notes" else "Edit notes", kind = Kind.Quiet, compact = true) { editing = !editing }
            Action("Remove", kind = Kind.Danger, compact = true) { removing = true }
        }
        if (editing) NotesFields(item.notes, edit)
    }
}

@Composable
private fun AddSaved(value: Handout, dismiss: () -> Unit) {
    val shelf = LocalShelf.current
    val available = shelf.saved.filter { item -> value.sources.none { it.citation.key == item.citation.key } }
    var selected by remember { mutableStateOf(emptySet<SavedArticle>()) }
    Modal(
        "Add saved articles", dismiss, if (available.isEmpty()) null else "Add selected (${selected.size})",
        enabled = selected.isNotEmpty(), onConfirm = {
            shelf.update(value.copy(sources = value.sources + selected))
            dismiss()
        },
    ) {
        if (available.isEmpty()) {
            Helper(if (shelf.saved.isEmpty()) "Save an article or add a citation in Saved articles first." else "All saved articles are already in this handout.")
        }
        available.forEach { item ->
            val active = item in selected
            Row(
                Modifier.fillMaxWidth().background(if (active) Highlight else Paper, Edge)
                    .clickable { selected = if (active) selected - item else selected + item }.padding(14.dp),
                horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(5.dp)) {
                    Label(item.citation.title, weight = FontWeight.SemiBold)
                    Helper(item.citation.publisher)
                }
                Glyph(if (active) Icon.Check else Icon.Add, Accent)
            }
        }
    }
}
