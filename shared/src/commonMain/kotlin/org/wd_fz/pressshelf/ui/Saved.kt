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
internal fun Saved() {
    val shelf = LocalShelf.current
    val item = shelf.savedEditor
    var manual by remember { mutableStateOf(false) }
    if (manual) ManualCitation { manual = false }
    Pane(
        list = {
            Column(Modifier.fillMaxSize()) {
                PageHeader(if (LocalWide.current) "Saved articles" else "Saved") {
                    Action("Add citation", icon = Icon.Add, compact = true) { manual = true }
                }
                if (shelf.saved.isEmpty()) {
                    Empty(Icon.Saved, "No saved articles", "Save a search result or add a citation from an original link. You can write teaching notes for each article.") {
                        Action("Discover articles", icon = Icon.Find, kind = Kind.Secondary) { shelf.navigate(Page.Discover) }
                    }
                } else {
                    Rule()
                    LazyColumn(
                        Modifier.fillMaxSize(),
                        contentPadding = PaddingValues(bottom = LocalBarPadding.current),
                    ) {
                        items(shelf.saved, key = { it.citation.key }) { entry ->
                            val active = entry.citation.key == item?.citation?.key
                            Column(
                                Modifier.fillMaxWidth().background(if (active) Highlight else Panel)
                                    .clickable { if (!active) shelf.editSaved(entry) }.padding(20.dp),
                                verticalArrangement = Arrangement.spacedBy(6.dp),
                            ) {
                                Label(entry.citation.publisher, color = Accent, size = 13, weight = FontWeight.SemiBold)
                                Heading(entry.citation.title, size = 18)
                                val status = if (entry.notes == Notes()) "Add notes" else "Includes your notes"
                                Helper(listOfNotNull(entry.citation.published, status).joinToString(" · "))
                            }
                            Rule()
                        }
                    }
                }
            }
        },
        selected = item != null,
    ) {
        if (item == null) {
            Empty(Icon.Saved, "Your teaching notes", "Choose a saved article to write an introduction, collect words or plan a discussion.")
        } else key(item.citation.key) { NotesEditor(item) }
    }
}

@Composable
private fun NotesEditor(item: SavedArticle) {
    val shelf = LocalShelf.current
    val actions = LocalActions.current
    var removing by remember { mutableStateOf(false) }
    if (removing) Confirm(
        "Remove saved article?", "This removes its citation and notes from Saved articles. Existing handouts keep their copies.",
        "Remove article", { removing = false },
    ) { shelf.removeSaved(item) }
    Column(Modifier.fillMaxSize()) {
        PageHeader("Your notes", back = !LocalWide.current) {
            Action("Save notes", compact = true, kind = Kind.Secondary, onClick = shelf::saveNow)
        }
        Column(
            Modifier.weight(1f).fillMaxWidth().verticalScroll(rememberScrollState()).padding(horizontal = 20.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            Heading(item.citation.title, size = 21)
            Helper(item.citation.credit)
            Action("Open original", icon = Icon.External, kind = Kind.Secondary, compact = true) {
                actions.openOriginal(item.citation.url)
            }
            Rule()
            Helper("Only the citation and your own notes are used in a handout. The original article stays unchanged.")
            NotesFields(item.notes, shelf::updateNotes)
            Action("Remove from saved", icon = Icon.Trash, kind = Kind.Danger) { removing = true }
        }
        Column(Modifier.padding(horizontal = 20.dp, vertical = 12.dp)) {
            if (!LocalShort.current) {
                Helper(if (shelf.dirty) "Saving notes…" else "Saved on this device")
                Gap(8)
            }
            Action("Start handout", Modifier.fillMaxWidth(), Icon.Handout) { shelf.newHandout(item) }
        }
    }
}

@Composable
internal fun NotesFields(notes: Notes, onChange: (Notes) -> Unit) {
    Field(notes.introduction, "Introduction", "Set the scene for your readers…", lines = 2, limit = 100_000) {
        onChange(notes.copy(introduction = it))
    }
    Field(notes.vocabulary, "Vocabulary", "Add a word and its meaning on each line…", lines = 3, limit = 100_000) {
        onChange(notes.copy(vocabulary = it))
    }
    Field(notes.questions, "Discussion questions", "What should the class discuss?", lines = 3, limit = 100_000) {
        onChange(notes.copy(questions = it))
    }
}

@Composable
private fun ManualCitation(dismiss: () -> Unit) {
    val shelf = LocalShelf.current
    var title by remember { mutableStateOf("") }
    var publisher by remember { mutableStateOf("") }
    var url by remember { mutableStateOf("") }
    var author by remember { mutableStateOf("") }
    var date by remember { mutableStateOf("") }
    Modal("Add a citation", dismiss, "Save citation", title.isNotBlank() && publisher.isNotBlank() && url.isNotBlank(), {
        val citation = Citation(
            title.trim(), publisher.trim(), url.trim(), author.trim(), date.trim().takeIf { it.isNotBlank() },
        )
        shelf.save(citation, openEditor = true, done = dismiss)
    }) {
        Field(title, "Article title", limit = 500) { title = it }
        Field(publisher, "Publisher", limit = 160) { publisher = it }
        Field(url, "Source link", "https://example.org/article") { url = it }
        Field(author, "Author (optional)", limit = 300) { author = it }
        Field(date, "Date (optional)", "YYYY-MM-DD", limit = 10) { date = it }
        Helper("PressShelf saves the citation without fetching the page.")
    }
}
