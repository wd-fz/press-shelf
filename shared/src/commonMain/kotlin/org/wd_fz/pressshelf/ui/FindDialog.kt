package org.wd_fz.pressshelf.ui

import androidx.compose.foundation.layout.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.*
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import org.wd_fz.pressshelf.*
import top.yukonga.miuix.kmp.basic.Text

internal data class FindInput(val term: String = "", val replacement: String = "", val matchCase: Boolean = false)

@Composable
internal fun FindDialog(
    revision: Revision, text: String, caret: Int, input: FindInput,
    update: (FindInput) -> Unit, close: () -> Unit,
    show: (Revision, TextRange) -> Unit,
) {
    val shelf = LocalShelf.current
    val hits = remember(revision, input.term, input.matchCase) { ArticleMatches(revision, input.term, input.matchCase) }
    var selected by remember(hits) { mutableIntStateOf(hits.atOrAfter(caret)) }
    val found = hits.count > 0
    val start = if (found) hits[selected] else 0
    val end = start + input.term.length

    fun replace(all: Boolean) {
        val at = if (all) hits[0] else start
        try {
            val changed = hits.replace(input.replacement, if (all) null else selected)
            show(changed, TextRange(at, at + input.replacement.length))
        } catch (e: UserError) {
            shelf.notify(e.message.orEmpty(), true)
        }
    }

    Modal("Find and replace", close) {
        Field(input.term, "Find") { update(input.copy(term = it)) }
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically) {
            Choice("Match case", input.matchCase) { update(input.copy(matchCase = !input.matchCase)) }
            if (found) Helper("${selected + 1} of ${hits.count}") else if (input.term.isNotBlank()) Helper("No matches")
        }
        if (found) {
            val left = (start - 28).coerceAtLeast(0).let { if (text[it].isLowSurrogate() && it > 0) it - 1 else it }
            val right = minOf(text.length, end + 38).let { if (text[it - 1].isHighSurrogate() && it < text.length) it + 1 else it }
            val highlight = SpanStyle(color = Accent, background = Highlight, fontWeight = FontWeight.Bold)
            Text(buildAnnotatedString {
                if (left > 0) append("…")
                append(text.substring(left, start).replace('\n', ' '))
                withStyle(highlight) { append(text.substring(start, end)) }
                append(text.substring(end, right).replace('\n', ' '))
                if (right < text.length) append("…")
            }, color = Ink, fontSize = 15.sp, lineHeight = 22.sp, maxLines = 3, overflow = TextOverflow.Ellipsis)
            FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Action("Previous", kind = Kind.Secondary, enabled = hits.count > 1, compact = true) {
                    selected = if (selected == 0) hits.count - 1 else selected - 1
                }
                Action("Next", kind = Kind.Secondary, enabled = hits.count > 1, compact = true) {
                    selected = (selected + 1) % hits.count
                }
                Action("Select", compact = true) { show(revision, TextRange(start, end)) }
            }
        }
        Field(input.replacement, "Replace with", "Leave empty to delete") { update(input.copy(replacement = it)) }
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Action("Replace", compact = true, enabled = found) { replace(false) }
            Action("Replace all", compact = true, enabled = found, kind = Kind.Secondary) { replace(true) }
        }
    }
}
