package org.pressshelf

/**
 * Explicit package check for the installer and Android instrumentation runner.
 * Runs in memory, never requests a feed and never touches a user's library.
 */
suspend fun verifyInstallation() {
    Library.open(":memory:").use { db ->
        val source = db.sources().first()
        db.enable(source.id, true)
        val xml = """<rss version="2.0"><channel><item>
            <guid>probe</guid><title>Museum &amp; gallery</title>
            <link>https://example.invalid/fixture</link>
            <description>Not for export</description>
            </item></channel></rss>"""
        val feed = readFeed(xml.encodeToByteArray(), source, source.publication.url)
        repeat(2) { db.accept(source, Download(source.publication.url, feed)) }
        val match = db.search(Search("Cultural Heritage")).single()
        check(match.citation.title == "Museum & gallery" && match.preview.isEmpty())
        val item = SavedArticle(match.citation, Notes(vocabulary = "gallery — 画廊"))
        db.save(item)
        val handout = Handout(sources = db.saved())
        db.saveDraft(handout)
        check(db.draft(handout.id) == handout)
        check(exportDocx(handout).size > 1000)
        check(exportDocx(Handout(reading = "First paragraph.\n第二段。")).size > 1000)
    }
}
