package org.wd_fz.pressshelf

/**
 * Explicit check for the Windows launcher and Android instrumentation runner.
 * It uses a disposable in-memory library and never requests a publisher feed.
 */
suspend fun verifyInstallation(): Map<String, ByteArray> {
    Library.open(":memory:").use { db ->
        db.addSource("School Gazette (sample)", "https://example.org/feed")
        val source = db.sources().single { it.enabled }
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
        db.save(SavedArticle(match.citation, sampleNotes()))
        val sourced = Handout(title = "Cultural heritage & public spaces", sources = db.saved())
        db.saveDraft(sourced)
        check(db.draft(sourced.id) == sourced)
        val offline = offlineHandout()
        return mapOf("sourced.docx" to exportDocx(sourced), "offline.docx" to exportDocx(offline)).also {
            check(it.values.all { bytes -> bytes.size > 1000 })
        }
    }
}

internal fun sampleNotes() = Notes(
    introduction = "What makes an ordinary place part of our shared history?",
    vocabulary = "heritage — 遗产\ngallery — a room for displaying art",
    questions = "1. What would you preserve in your town?\n2. How could visitors help?",
)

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
