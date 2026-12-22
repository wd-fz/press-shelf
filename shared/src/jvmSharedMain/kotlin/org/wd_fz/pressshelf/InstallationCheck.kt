package org.wd_fz.pressshelf

/**
 * Explicit check for the Windows launcher and Android instrumentation runner.
 * It uses a disposable in-memory library and never requests a publisher feed.
 */
suspend fun verifyInstallation(): Map<String, ByteArray> {
    Library.open(":memory:").use { db ->
        db.addSource("School Gazette (sample)", "https://example.org/feed")
        val source = db.sources().single { it.custom }
        val xml = """<rss version="2.0"><channel><item>
            <guid>probe</guid><title>Inside the museum &amp; its garden</title>
            <author>Jane Doe</author><pubDate>Sat, 14 Mar 2026 10:30:00 GMT</pubDate>
            <link>https://example.org/visit?utm_source=feed&amp;id=75</link>
            <description>Preview only</description>
            </item></channel></rss>"""
        val feed = readFeed(xml.encodeToByteArray(), source, source.publication.url)
        repeat(2) { db.accept(source, Download(source.publication.url, feed)) }
        val match = db.search(Search("Cultural Heritage")).single()
        check(match.citation.title == "Inside the museum & its garden" && match.preview.isEmpty())
        db.save(SavedArticle(match.citation))
        val sourced = sampleDocument()
        db.saveDocument(sourced)
        check(db.documents().single() == sourced)
        val offline = Document(ArticleContent(Revision("The school garden", listOf(
            Block("Our garden is small, but it changes every week."),
            Block("In spring we count the first leaves. 小小的花园，大大的发现。🌱"),
        ))))
        return mapOf("sourced.docx" to exportDocx(sourced), "offline.docx" to exportDocx(offline)).also {
            check(it.values.all { bytes -> bytes.size > 1000 })
        }
    }
}

internal fun sampleDocument(): Document {
    val source = Citation("Inside the museum & its garden", "School Gazette", "https://example.org/visit?a=1&b=2",
        "Jane Doe", "2026-03-14", "Sample article for testing. Reuse permitted.")
    val original = Revision(source.title, listOf(
        Block("A walk through the museum", Style.Heading),
        Block("Galleries & gardens", Style.Bullet, listOf(Mark(0, 9, bold = true), Mark(12, 19, italic = true))),
        Block("Inside the galleries", Style.Subheading),
        Block("Start in the atrium.", Style.Number),
        Block("Follow the blue signs to the sculpture hall.", Style.Number),
        Block("Outside in the garden", Style.Subheading),
        Block("Take the path along the pond.", Style.Number),
        Block("Look for the old stone bridge.", Style.Number),
        Block("Visit the museum", marks = listOf(Mark(0, 16, underline = true, url = "https://example.org/museum"))),
    ))
    return Document(ArticleContent(original, source, permission = Permission.Adapt),
        original.copy(title = "Cultural heritage & public spaces"), notes = "Allow time for a sketch by the pond.")
}
