package org.wd_fz.pressshelf

import kotlinx.coroutines.*
import java.io.File
import java.time.Instant

/** Opt-in integration check. Only search titles, fingerprints and counts leave the temporary library. */
fun main() = runBlocking {
    val report = File("build/reports/archives.md").apply { parentFile.mkdirs() }
    report.writeText("# Live archive check\n\n${Instant.now()} · Clean temporary library, no manual source selection. " +
        "Ranked candidates, not teacher scores. Remote counts exclude reviewed shortcuts.\n\n")
    fun line(value: String) = report.appendText(value + "\n")
    Library.open(":memory:").use { db ->
        val initial = async { Refresh().use { it.run(db) } }
        feedClient().use { client ->
            val sessions = archives.map(::ProviderSession)
            for (topic in textbookThemes.keys + pilotTopics) {
                val request = Search(topic)
                val searches = sessions.map { async { it.load(client, request, 1) } }
                val local = db.search(request)
                val online = searches.awaitAll()
                val results = mergeResults(request, listOf(local, reviewedMatches(request)) + online.map { it.hits })
                line("## $topic\n")
                line("Local ${local.size} · " + online.mapIndexed { i, page ->
                    "${archives[i].name} ${page.error ?: page.hits.size}"
                }.joinToString(" · ") + "\n")
                for (hit in results.take(5)) line("- [${hit.citation.title.replace("[","(").replace("]",")")}](${hit.citation.url}) · ${hit.citation.publisher}")
                line("")
            }
            line("## Background index\n")
            line("${initial.await().count { it.error == null }} successful defaults · ${db.sources().sumOf { it.count }} links before cross-feed deduplication.\n")
            line("## Reviewed text\n")
            for (entry in reviewed.values) {
                try {
                    val original = readApproved(fetch(client, entry.endpoint), entry)
                    val doc = Document(original)
                    db.saveDocument(doc)
                    check(db.documents().first { it.id == doc.id } == doc)
                    check(exportDocx(doc).size > 1000)
                    line("- [${original.original.title}](${entry.article.citation.url}) · ${original.original.blocks.size} verified blocks · stored and exported")
                } catch (e: Exception) { line("- ${entry.article.citation.url} · failed ${e.message?.take(90)}") }
            }
        }
    }
}
