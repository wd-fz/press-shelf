package org.wd_fz.pressshelf.ui

import androidx.compose.ui.text.TextRange
import org.wd_fz.pressshelf.*

internal enum class Inline { Bold, Italic, Underline, Link, Clear }

private fun Mark.has(style: Inline) = when (style) {
    Inline.Bold -> bold
    Inline.Italic -> italic
    Inline.Underline -> underline
    Inline.Link -> url != null
    Inline.Clear -> true
}

private fun Mark.without(style: Inline) = when (style) {
    Inline.Bold -> copy(bold = false)
    Inline.Italic -> copy(italic = false)
    Inline.Underline -> copy(underline = false)
    Inline.Link -> copy(url = null)
    Inline.Clear -> null
}?.takeIf { it.bold || it.italic || it.underline || it.url != null }

private data class Portion(val index: Int, val block: Block, val start: Int, val end: Int) {
    fun coveredBy(style: Inline): Boolean {
        var covered = start
        for (mark in block.marks.sortedBy { it.start }) {
            if (mark.start > covered) break
            if (mark.has(style)) covered = maxOf(covered, mark.end)
            if (covered >= end) return true
        }
        return false
    }

    fun apply(style: Inline, url: String?, remove: Boolean) = block.copy(marks = buildList {
        for (mark in block.marks) {
            if (!mark.has(style) || mark.end <= start || mark.start >= end) {
                add(mark)
                continue
            }
            // A run can carry multiple styles and a link at once. Only change
            // the requested attribute inside the selection, even for imported runs.
            if (mark.start < start) add(mark.copy(end = start))
            mark.without(style)?.let { add(it.copy(start = maxOf(start, it.start), end = minOf(end, it.end))) }
            if (mark.end > end) add(mark.copy(start = end))
        }
        if (!remove) add(Mark(start, end, style == Inline.Bold, style == Inline.Italic, style == Inline.Underline, url))
    })
}

internal class EditorSelection(private val rev: Revision, private val range: TextRange) {
    val first = rev.index(range.min)
    val last = rev.index(maxOf(range.min, range.max - 1))
    private val portions = buildList {
        var offset = rev.start(first)
        for (i in first..last) {
            val block = rev.blocks[i]
            val a = if (range.collapsed) 0 else maxOf(0, range.min - offset)
            val b = if (range.collapsed) block.text.length else minOf(block.text.length, range.max - offset)
            if (a < b) add(Portion(i, block, a, b))
            offset += block.text.length + 1
        }
    }

    fun active(style: Inline) = portions.isNotEmpty() && portions.all { it.coveredBy(style) }

    fun format(style: Inline, link: String? = null): Revision {
        val remove = when (style) {
            Inline.Clear -> true
            Inline.Link -> link == null
            else -> active(style)
        }
        val blocks = rev.blocks.toMutableList()
        for (part in portions) blocks[part.index] = part.apply(style, link, remove)
        return rev.copy(blocks = blocks)
    }

    fun move(step: Int): Pair<Revision, TextRange>? {
        require(step == -1 || step == 1)
        if (first + step < 0 || last + step > rev.blocks.lastIndex) return null
        val blocks = rev.blocks.toMutableList()
        val neighbour = blocks.removeAt(if (step < 0) first - 1 else last + 1)
        blocks.add(if (step < 0) last else first, neighbour)
        val shift = step * (neighbour.text.length + 1)
        val length = rev.textLength.toInt()
        val moved = TextRange(minOf(range.start + shift, length), minOf(range.end + shift, length))
        return rev.copy(blocks = blocks) to moved
    }
}
