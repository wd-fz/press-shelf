package org.wd_fz.pressshelf

import java.io.ByteArrayInputStream
import java.util.zip.ZipInputStream
import javax.xml.parsers.DocumentBuilderFactory
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class DocumentTest {
    private fun verify(draft: Document): Map<String, String> {
        val bytes = exportDocx(draft)
        val actual = mutableMapOf<String, String>()
        ZipInputStream(ByteArrayInputStream(bytes)).use { zip ->
            while (true) {
                val file = zip.nextEntry ?: break
                val part = zip.readBytes()
                val factory = DocumentBuilderFactory.newInstance().apply { isNamespaceAware = true }
                factory.newDocumentBuilder().parse(ByteArrayInputStream(part))
                actual[file.name] = part.decodeToString()
            }
        }
        assertEquals(6, actual.size)
        assertEquals(draft.parts(), actual)
        return actual
    }

    @Test
    fun articleHasRichStylesAndSafeLinks() {
        val parts = verify(sampleDocument())
        val doc = parts.getValue("word/document.xml")
        listOf("Jane Doe", "School Gazette", "2026-03-14", "w:hyperlink", "<w:b/>", "<w:i/>", "<w:u ", "<w:numPr>")
            .forEach { assertTrue(it in doc) }
        assertTrue("a=1&amp;b=2" in parts.getValue("word/_rels/document.xml.rels"))
        assertFalse("Name ____" in doc || "Questions" in doc)
    }

    @Test
    fun everyContinuousNumberedListRestartsAcrossReaderEditorAndWord() {
        val draft = sampleDocument()
        val blocks = listOf(Style.Number, Style.Number, Style.Bullet, Style.Number, Style.Heading,
            Style.Number, Style.Paragraph, Style.Number, Style.Subheading, Style.Number, Style.Number)
            .mapIndexed { i, style -> Block("Line $i", style) }
        val revision = Revision("List sequences", blocks)
        val markers = revision.listMarkers()
        assertEquals(listOf("1.", "2.", "•", "1.", null, "1.", null, "1.", null, "1.", "2."),
            markers.map { it?.prefix?.trim() })
        val parts = verify(draft.copy(revision = revision))
        val doc = parts.getValue("word/document.xml")
        val ids = Regex("""<w:numId w:val="([0-9]+)"/>""").findAll(doc).map { it.groupValues[1].toInt() }.toList()
        assertEquals(listOf(2, 2, 1, 3, 4, 5, 6, 6), ids)
        val numbering = parts.getValue("word/numbering.xml")
        assertEquals(5, Regex("""<w:startOverride w:val="1"/>""").findAll(numbering).count())
        assertTrue("Adapted from Inside the museum &amp; its garden" in doc)
        assertTrue("Personal notes" in doc)
        val original = verify(draft.original()).getValue("word/document.xml")
        assertFalse("Adapted from" in original)
        assertTrue("Sample article for testing. Reuse permitted." in original)
    }

    @Test
    fun offlineUnicodeAndSafeNames() {
        val draft = Document(ArticleContent(Revision("CON", listOf(Block("<w:object>&\u0000\uFFFF\t中文🌱\uD800")))))
        val doc = verify(draft).getValue("word/document.xml")
        assertTrue("&lt;w:object&gt;&amp;" in doc && "中文🌱" in doc)
        assertTrue("<w:tab/>" in doc)
        assertEquals("Article.docx", draft.fileName())
        assertFailsWith<UserError> {
            exportDocx(draft.copy(revision = Revision("Link", listOf(Block("x", marks = listOf(Mark(0, 1, url = "file:/invalid")))))))
        }
        assertFailsWith<UserError> { exportDocx(draft.copy(content = draft.content.copy(complete = false))) }
    }

    @Test
    fun importIsBoundedAndHandlesByteOrderMarks() {
        val expected = "One\n二"
        for (charset in listOf(Charsets.UTF_8, Charsets.UTF_16)) {
            val bytes = "\uFEFFOne\r\n二".toByteArray(charset)
            assertEquals(expected, readPlainText(bytes.inputStream()))
        }
        for (bytes in listOf(ByteArray(0), byteArrayOf(0, 99), byteArrayOf(-1), ByteArray(MAX_TEXT_BYTES + 1)))
            assertFailsWith<UserError> { readPlainText(bytes.inputStream()) }
    }
}
