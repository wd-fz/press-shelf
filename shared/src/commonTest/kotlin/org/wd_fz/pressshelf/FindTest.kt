package org.wd_fz.pressshelf

import kotlin.test.*

class FindTest {
    private val first = Block("🐦 Cat cat", Style.Heading, listOf(Mark(3, 6, bold = true), Mark(3, 10, italic = true)))
    private val second = Block("猫 Cat!", Style.Number, listOf(Mark(2, 5, url = "https://example.org/cat")))
    private val draft = Revision("Cat", listOf(first, second))

    @Test
    fun offsetsMatchTheNativeSelectionAndWrapWithCaseSensitiveSearch() {
        val matches = ArticleMatches(draft, "Cat")
        assertEquals(3, matches.count)
        assertEquals(listOf(3, 7, 13), (0 until matches.count).map { matches[it] })
        assertEquals(0, matches.atOrAfter(0))
        assertEquals(0, matches.atOrAfter(3))
        assertEquals(1, matches.atOrAfter(4))
        assertEquals(2, matches.atOrAfter(13))
        assertEquals(0, matches.atOrAfter(16))
        assertEquals(2, ArticleMatches(draft, "Cat", matchCase = true).count)
        assertEquals(0, ArticleMatches(draft, "cat\n猫").count)
        assertEquals(0, ArticleMatches(draft, "").count)
        assertEquals(1, ArticleMatches(draft, "🐦").count)
    }

    @Test
    fun replaceOneOrAllPreservesStylesLinksAndUnaffectedText() {
        val matches = ArticleMatches(draft, "cat")
        val one = matches.replace("catfish", only = 1)
        assertEquals("🐦 Cat catfish", one.blocks[0].text)
        assertEquals(listOf(Mark(3, 6, bold = true), Mark(3, 14, italic = true)), one.blocks[0].marks)
        assertEquals(second, one.blocks[1])
        val all = matches.replace("kitten")
        assertEquals("Cat", all.title)
        assertEquals(Block("🐦 kitten kitten", Style.Heading,
            listOf(Mark(3, 9, bold = true), Mark(3, 16, italic = true))), all.blocks.first())
        assertEquals(Block("猫 kitten!", Style.Number, listOf(Mark(2, 8, url = "https://example.org/cat"))),
            all.blocks.last())
        val deleted = matches.replace("", only = 2)
        assertEquals(first, deleted.blocks.first())
        assertEquals(Block("猫 !", Style.Number), deleted.blocks.last())
        assertFailsWith<UserError> { matches.replace("line\nbreak") }
    }

    @Test
    fun adjacentAndLiteralReplacementsAreBoundedBeforeAllocatingExpandedText() {
        val n = 100_000
        val many = Revision(blocks = listOf(Block("x".repeat(n), marks = listOf(Mark(2, n, underline = true)))))
        val hits = ArticleMatches(many, "x")
        assertEquals(n, hits.count)
        assertFailsWith<UserError> { hits.replace("xyz".repeat(12_000)) }
        val changed = hits.replace("xx").blocks.single()
        assertEquals(2 * n, changed.text.length)
        assertEquals(Mark(4, 2 * n, underline = true), changed.marks.single())
        assertEquals(Block(""), hits.replace("").blocks.single())
        val literal = Revision(blocks = listOf(Block("a+a+A+.")))
        assertEquals("$1$1$1.", literal.replaceAll("a+", "$1").blocks.single().text)
    }
}
