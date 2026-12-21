package org.pressshelf

import java.io.ByteArrayInputStream
import java.util.zip.ZipInputStream
import javax.xml.parsers.DocumentBuilderFactory
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertTrue

internal fun sourcedHandout(): Handout {
    val item = sample.parse(rss).articles.first()
    val notes = Notes(
        "What makes an ordinary place part of our shared history?",
        "heritage — 遗产\ngallery — a room for displaying art",
        "1. What would you preserve in your town?\n2. How could visitors help?",
    )
    return Handout(
        title = "Cultural heritage & public spaces",
        sources = listOf(SavedArticle(item.citation, notes)),
    )
}

internal fun offlineHandout() = Handout(
    title = "The school garden",
    reading = "Our garden is small, but it changes every week.\r\n\r\n" +
        "In spring we count the first leaves. 小小的花园，大大的发现。🌱",
    notes = Notes(
        "Read the two paragraphs and underline the time expressions.",
        "spring — 春天\nleaf (plural leaves) — 叶子",
        "Which detail helps you picture the garden?",
    ),
)

class DocumentTest {
    private fun verify(draft: Handout): Map<String, String> {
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
        assertEquals(5, actual.size)
        assertEquals(draft.parts(), actual)
        return actual
    }

    @Test
    fun sourcedHandoutIsCitationsAndTeacherNotesOnly() {
        val parts = verify(sourcedHandout())
        val doc = parts.getValue("word/document.xml")
        listOf("Jane Doe", "Science News Explores", "2026-03-14", "Sources", "heritage — 遗产", "w:hyperlink")
            .forEach { assertTrue(it in doc) }
        assertTrue("utm_source=feed&amp;id=75" in parts.getValue("word/_rels/document.xml.rels"))
        assertFalse(parts.values.any { "Preview only" in it || "NEVER EXPORT" in it || "alert(" in it })
    }

    @Test
    fun offlineHandoutSupportsParagraphsAndUnicodeWithoutRelationshipsToTheWeb() {
        val parts = verify(offlineHandout())
        val doc = parts.getValue("word/document.xml")
        listOf("Introduction", "Reading", "Vocabulary", "Discussion questions", "春天", "🌱", "w:pgSz")
            .forEach { assertTrue(it in doc) }
        assertTrue("every week.</w:t></w:r></w:p><w:p>" in doc)
        assertFalse("Sources" in doc)
        assertFalse("External" in parts.getValue("word/_rels/document.xml.rels"))
    }

    @Test
    fun rejectsInvalidLinksAndEscapesText() {
        val draft = Handout(title = "CON", reading = "<w:object>&\u0000\uFFFF\t中文\uD800")
        val doc = verify(draft).getValue("word/document.xml")
        assertTrue("&lt;w:object&gt;&amp;" in doc)
        assertTrue("<w:tab/>" in doc)
        assertEquals("Reading handout.docx", draft.fileName())
        assertFailsWith<UserError> {
            exportDocx(draft.withSource(SavedArticle(Citation("title", "site", "file:/invalid"))))
        }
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
