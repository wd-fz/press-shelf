package org.wd_fz.pressshelf

import kotlinx.coroutines.*
import java.io.File
import java.time.Instant

/** Explicit live integration check. Never writes publisher text to the report. */
fun main(args: Array<String>) = runBlocking {
    val report = File("build/reports/archives.md").apply { parentFile.mkdirs() }
    val started = Instant.now()
    val details = StringBuilder()
    val totals = linkedMapOf<String, IntArray>()
    val seen = mutableMapOf<String, Pair<Int, String>>()
    var topicCount = 0
    val states = listOf("Readable", "Partial", "Unavailable")
    val sessions = archives.sortedBy { it.id }.map(::ProviderSession)
    Library.open(":memory:").use { db ->
        val initial = Refresh().use { it.run(db) }
        val count = db.sources().sumOf { it.count }
        val topics = textbookThemes.keys + pilotTopics
        feedClient().use { search ->
            articleClient().use { reader ->
                suspend fun checkPage(hit: Article, catalog: Boolean = false): Int {
                    val c = hit.citation
                    val (verdict, info) = seen.getOrPut(c.key) {
                        try {
                            val article = retrieveArticle(reader, hit)
                            val blocks = article.original.blocks
                            val words = blocks.sumOf { it.text.count { ch -> ch == ' ' } + 1 }
                            val count = if (blocks.size == 1) "1 block" else "${blocks.size} blocks"
                            (if (article.complete) 0 else 1) to "$count, $words words"
                        } catch (e: Exception) {
                            currentCoroutineContext().ensureActive()
                            2 to ((e as? UserError)?.message ?: "${e.javaClass.simpleName} during retrieval")
                        }
                    }
                    if (!catalog) totals.getOrPut(c.publisher) { IntArray(3) }[verdict]++
                    val title = c.title.replace("[", "(").replace("]", ")").replace("\n", " ")
                    details.appendLine("- [$title](${c.url}) · ${c.publisher} · ${states[verdict]} · $info")
                    return verdict
                }
                for (topic in topics) {
                    val request = Search(topic)
                    val pages = sessions.map { async { it.load(search, request, 1) } }.awaitAll()
                    val local = db.search(request)
                    val ranked = mergeResults(request, listOf(local) + pages.map { it.hits }).take(5)
                    details.appendLine("## $topic\n")
                    details.appendLine("Local ${local.size} · " + pages.mapIndexed { i, page ->
                        "${sessions[i].provider.name} ${page.error ?: page.hits.size}"
                    }.joinToString(" · ") + "\n")
                    for (hit in ranked) checkPage(hit)
                    details.appendLine()
                    println("$topic · ${ranked.size} ranked results · ${seen.size} distinct pages checked")
                }
                topicCount = seen.size
                if ("--catalog" in args) {
                    details.appendLine("## Additional feed check\n")
                    details.appendLine("First indexed result per source after enabling the full catalog in a second fresh library. " +
                        "Separate from the topic totals above.\n")
                    val counts = IntArray(3)
                    Library.open(":memory:", defaults = false).use { all ->
                        publications.forEach { all.enable(it.id, true) }
                        Refresh().use { it.run(all) }
                        for (source in publications) {
                            val hit = all.search(Search(sourceId = source.id)).firstOrNull()
                            if (hit == null) details.appendLine("- ${source.name} · No indexed results")
                            else counts[checkPage(hit, catalog = true)]++
                        }
                    }
                    val summary = "${counts.sum()} results · ${counts[0]} readable · ${counts[1]} partial · ${counts[2]} unavailable"
                    details.appendLine("\n$summary")
                    println("Feed check · $summary")
                }
            }
        }
        val sum = List(3) { i -> totals.values.sumOf { it[i] } }
        report.printWriter().use { out ->
            out.println("# Live search and reader check\n")
            out.println("$started · Fresh library, ${initial.count { it.error == null }} default feeds refreshed, $count indexed links before deduplication.\n")
            out.println("First five results for each of ${topics.size} topics, using the app’s ranking. " +
                "${sum.sum()} result positions, $topicCount distinct pages. Repeated links are requested once. " +
                "Readable means the reader found substantial article text with no detected cutoff. " +
                "The counts measure extraction, not editorial completeness, classroom suitability or reuse rights.\n")
            out.println("| Publisher | Readable | Partial | Unavailable |")
            out.println("|---|---:|---:|---:|")
            for ((name, row) in totals.toSortedMap()) out.println("| $name | ${row.joinToString(" | ")} |")
            out.println("| **All results** | ${sum.joinToString(" | ")} |\n")
            out.print(details)
        }
        println("Reader results · ${sum.zip(states).joinToString { (n, state) -> "$n $state" }}")
        check(seen.isNotEmpty() && sum.first() > 0) { "No usable results. Inspect $report." }
    }
}
