package org.wd_fz.pressshelf.ui

import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.input.key.*
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.*
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.*
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import org.wd_fz.pressshelf.*

private fun Revision.text() = blocks.joinToString("\n") { it.text }
internal fun Revision.start(i: Int) = blocks.subList(0, i).sumOf { it.text.length + 1 }
internal fun Revision.index(offset: Int): Int {
    var left = offset
    for ((i, b) in blocks.withIndex()) {
        if (left <= b.text.length) return i
        left -= b.text.length + 1
    }
    return blocks.lastIndex
}

// One native selection spans paragraphs. Rebuild only the affected blocks and
// shift inline ranges using the same offsets as Compose (UTF-16 code units).
internal fun Revision.editText(value: String): Revision {
    val before = text()
    val a = before.commonPrefixWith(value).length
    val suffix = minOf(before.commonSuffixWith(value).length, minOf(before.length, value.length) - a)
    val first = index(a)
    val last = index(before.length - suffix)
    val base = start(first)
    val part = blocks.subList(first, last + 1)
    var offset = 0
    val runs = part.flatMap { b ->
        val shifted = b.marks.map { it.copy(start = it.start + offset, end = it.end + offset) }
        offset += b.text.length + 1
        shifted
    }
    val joined = Block(part.joinToString("\n") { it.text }, part.first().style, runs)
        .replace(a - base, before.length - suffix - base, value.substring(a, value.length - suffix))
    offset = 0
    val edited = joined.text.split('\n').mapIndexed { i, line ->
        val block = joined.slice(offset, offset + line.length)
        offset += line.length + 1
        if (i > 0 && block.style in listOf(Style.Heading, Style.Subheading)) block.copy(style = Style.Paragraph) else block
    }
    return copy(blocks = blocks.take(first) + edited + blocks.drop(last + 1))
}

@Composable
private fun Revision.presentation(original: String): VisualTransformation {
    val markers = listMarkers()
    val positions = IntArray(original.length + 1)
    val reverse = IntArray(positions.size + markers.sumOf { it?.prefix?.length ?: 0 })
    val display = AnnotatedString.Builder()
    var offset = 0
    var visual = 0
    for ((i, block) in blocks.withIndex()) {
        if (i > 0) { display.append("\n"); reverse[visual++] = offset++ }
        val prefix = markers[i]?.prefix.orEmpty()
        display.append(prefix)
        repeat(prefix.length) { reverse[visual++] = offset }
        val start = display.length
        display.append(block.styled())
        if (block.style == Style.Heading || block.style == Style.Subheading)
            display.addStyle(SpanStyle(fontWeight = FontWeight.Bold, fontSize = if (block.style == Style.Heading) 24.sp else 20.sp),
                start, display.length)
        for (j in block.text.indices) { positions[offset] = start + j; reverse[visual++] = offset++ }
        positions[offset] = display.length
    }
    reverse[visual] = offset
    val rendered = display.toAnnotatedString()
    val mapping = object : OffsetMapping {
        override fun originalToTransformed(offset: Int) = positions[offset.coerceIn(positions.indices)]
        override fun transformedToOriginal(offset: Int) = reverse[offset.coerceIn(reverse.indices)]
    }
    return VisualTransformation { input ->
        if (input.text == original) TransformedText(rendered, mapping) else TransformedText(input, OffsetMapping.Identity)
    }
}

@Composable
internal fun Editor() {
    val shelf = LocalShelf.current
    val actions = LocalActions.current
    val doc = shelf.current ?: return
    val rev = doc.revision
    val text = remember(rev.blocks) { rev.text() }
    var buffer by remember(doc.id) { mutableStateOf(TextFieldValue(text)) }
    val value = if (buffer.text == text) buffer else TextFieldValue(text, buffer.selection)
    val range = value.selection
    val selection = remember(rev.blocks, range) { EditorSelection(rev, range) }
    var modal by remember(doc.id) { mutableStateOf("") }
    var find by remember(doc.id) { mutableStateOf(FindInput()) }
    val articleFocus = remember { FocusRequester() }
    var focusResult by remember { mutableStateOf(false) }
    LaunchedEffect(focusResult) {
        if (focusResult) {
            articleFocus.requestFocus()
            focusResult = false
        }
    }
    val close = { modal = "" }

    fun apply(style: Inline, link: String? = null) = shelf.change(selection.format(style, link))

    fun move(step: Int) {
        val (next, moved) = selection.move(step) ?: return
        buffer = TextFieldValue(next.text(), moved)
        shelf.change(next)
    }

    when (modal) {
        "link" -> {
            var url by remember { mutableStateOf("") }
            Modal("Link", close, "Apply", webLink(url) != null, { apply(Inline.Link, webLink(url)); close() }) {
                Field(url, "Link address", "https://…") { url = it }
                if (selection.active(Inline.Link)) Action("Remove link", kind = Kind.Quiet) {
                    apply(Inline.Link)
                    close()
                }
            }
        }
        "find" -> FindDialog(rev, text, range.min, find, { find = it }, close) { updated, selection ->
            if (updated != rev) shelf.change(updated)
            buffer = TextFieldValue(updated.text(), selection)
            close()
            focusResult = true
        }
        "restore" -> Confirm("Restore original?", "Replaces the current revision. You can undo this change.", "Restore", close) {
            shelf.change(doc.content.original)
        }
    }
    Column(Modifier.fillMaxSize().background(Paper).onPreviewKeyEvent {
        if (it.type != KeyEventType.KeyDown || !it.isCtrlPressed) return@onPreviewKeyEvent false
        when (it.key) {
            Key.B -> apply(Inline.Bold)
            Key.I -> apply(Inline.Italic)
            Key.U -> apply(Inline.Underline)
            Key.Z -> shelf.history(it.isShiftPressed)
            Key.Y -> shelf.history(true)
            Key.F, Key.H -> modal = "find"
            Key.K -> modal = "link"
            Key.S -> shelf.saveNow()
            Key.E -> actions.export(doc)
            else -> return@onPreviewKeyEvent false
        }
        true
    }) {
        PageHeader("Editor", back = true) {
            IconAction(Icon.Check, "Save article") { shelf.saveNow() }
            Action("Export DOCX", compact = true) { actions.export(doc) }
        }
        Row(Modifier.horizontalScroll(rememberScrollState()).padding(horizontal = 12.dp),
            horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            for (style in listOf(Inline.Bold, Inline.Italic, Inline.Underline, Inline.Link)) {
                Choice(style.name, selection.active(style)) {
                    if (style == Inline.Link) modal = "link" else apply(style)
                }
            }
            Choice("Undo", false) { shelf.history(false) }
            Choice("Redo", false) { shelf.history(true) }
            Choice("Find", false) { modal = "find" }
            Choice("Clear", false) { apply(Inline.Clear) }
            Style.entries.forEach { style ->
                val indices = selection.first..selection.last
                Choice(style.name, indices.all { rev.blocks[it].style == style }) {
                    shelf.change(rev.copy(blocks = rev.blocks.mapIndexed { i, b ->
                        if (i in indices) b.copy(style = style) else b
                    }))
                }
            }
            Choice("Move up", false) { move(-1) }
            Choice("Move down", false) { move(1) }
            if (doc.hasOriginal) Choice("Restore original", false) { modal = "restore" }
        }
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(horizontal = 20.dp, vertical = 14.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Field(rev.title, "Article title", "Untitled article", limit = 512) { shelf.change(rev.copy(title = it)) }
            BasicTextField(value, { input ->
                if (input.text.length <= MAX_READING_CHARS) {
                    buffer = input
                    if (input.text != text) shelf.change(rev.editText(input.text))
                } else shelf.notify("Article too long.", true)
            }, Modifier.fillMaxWidth().heightIn(min = 240.dp).focusRequester(articleFocus)
                .onFocusChanged {
                    // BasicTextField collapses its selection just before a toolbar button
                    // receives focus. Keep the range that the user chose for that command.
                    if (!it.isFocused && !range.collapsed && buffer.text == text && buffer.selection.collapsed)
                        buffer = buffer.copy(selection = range)
                }
                .semantics { contentDescription = "Article text" },
                visualTransformation = rev.presentation(text), cursorBrush = SolidColor(Accent),
                textStyle = TextStyle(color = Ink, fontSize = 17.sp, lineHeight = 29.sp),
                decorationBox = { inner ->
                    Box { if (text.isEmpty()) Helper("Type or paste text you have permission to use."); inner() }
                })
        }
        Rule()
        Row(Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 6.dp),
            verticalAlignment = androidx.compose.ui.Alignment.CenterVertically) {
            Helper(when {
                shelf.dirty -> "Saving…"
                shelf.documents.any { it.id == doc.id } -> "Saved offline"
                else -> "Select text or format a paragraph"
            }, Modifier.weight(1f))
            Action("Import TXT", kind = Kind.Secondary, compact = true) { actions.importText(doc.id) }
        }
    }
}
