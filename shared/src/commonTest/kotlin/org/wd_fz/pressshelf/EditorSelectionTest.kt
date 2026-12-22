package org.wd_fz.pressshelf

import androidx.compose.ui.text.TextRange
import org.wd_fz.pressshelf.ui.EditorSelection
import org.wd_fz.pressshelf.ui.Inline
import kotlin.test.*

class EditorSelectionTest {
    private val website = "https://example.org"
    private val combined = Mark(0, 5, bold = true, italic = true, url = website)
    private val lines = Revision("Notes", listOf(
        Block("First", Style.Heading, listOf(combined)), Block("Two", Style.Number),
        Block("Three", Style.Number), Block("Last"),
    ))

    @Test
    fun togglingOneAttributeOnAPartialRunKeepsOtherAttributesAndSurroundingText() {
        val range = TextRange(1, 4)
        val selected = EditorSelection(lines, range)
        assertTrue(selected.active(Inline.Bold))
        val normal = selected.format(Inline.Bold)
        assertEquals(listOf(combined.copy(end = 1), combined.copy(start = 1, end = 4, bold = false),
            combined.copy(start = 4)), normal.blocks.first().marks)
        val linked = EditorSelection(normal, range)
        assertTrue(linked.active(Inline.Link))
        assertFalse(linked.active(Inline.Bold))
        assertTrue(linked.active(Inline.Italic))
        val unlinked = linked.format(Inline.Link)
        assertEquals(Mark(1, 4, italic = true), unlinked.blocks.first().marks[1])
        val clear = selected.format(Inline.Clear)
        assertEquals(listOf(combined.copy(end = 1), combined.copy(start = 4)), clear.blocks.first().marks)
    }

    @Test
    fun partialCoverageTurnsAStyleOnEverywhereBeforeTogglingItOff() {
        val range = TextRange(8, 2)
        val selected = EditorSelection(lines, range)
        assertFalse(selected.active(Inline.Bold))
        val bold = selected.format(Inline.Bold)
        assertEquals(listOf(Mark(0, 2, bold = true)), bold.blocks[1].marks)
        assertTrue(EditorSelection(bold, range).active(Inline.Bold))
        val normal = EditorSelection(bold, range).format(Inline.Bold)
        assertTrue(normal.blocks[1].marks.isEmpty())
        assertEquals(listOf(combined.copy(end = 2), combined.copy(start = 2, bold = false)), normal.blocks[0].marks)
        assertEquals(Mark(0, 5, underline = true), EditorSelection(lines, TextRange(12))
            .format(Inline.Underline).blocks[2].marks.single())
    }

    @Test
    fun reversedMultiParagraphSelectionMovesTogetherAndPreservesTheCursorAndStyles() {
        val range = TextRange(14, 7)
        val selection = EditorSelection(lines, range)
        val (up, moved) = checkNotNull(selection.move(-1))
        assertEquals(listOf("Two", "Three", "First", "Last"), up.blocks.map { it.text })
        assertEquals(TextRange(8, 1), moved)
        assertEquals(lines.blocks[0], up.blocks[2])
        assertNull(EditorSelection(up, moved).move(-1))
        assertEquals(lines to range, EditorSelection(up, moved).move(1))
        val (down, ending) = checkNotNull(EditorSelection(lines, TextRange(6, 16)).move(1))
        assertEquals(listOf("First", "Last", "Two", "Three"), down.blocks.map { it.text })
        assertEquals(TextRange(11, 20), ending)
        assertNull(EditorSelection(down, ending).move(1))
    }
}
