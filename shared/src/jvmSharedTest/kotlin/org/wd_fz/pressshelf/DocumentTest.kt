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
