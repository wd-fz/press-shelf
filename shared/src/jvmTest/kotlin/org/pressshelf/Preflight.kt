package org.pressshelf

import io.ktor.client.HttpClient
import io.ktor.client.request.prepareGet
import io.ktor.http.HttpHeaders
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.runBlocking
import java.io.File
import java.time.Instant

/** Explicit, disposable school-network check. Never load or print article bodies. */
fun main(args: Array<String>) = runBlocking {
    val report = File(args.single())
    report.parentFile.mkdirs()
    val lines = mutableListOf("# PressShelf preflight", "", "UTC ${Instant.now()}", "")
    Library.open(":memory:").use { db ->
        val primary = publications.filter { it.id != "knowable" }
        primary.forEach { db.enable(it.id, true) }
        Refresh().use { refresh ->
            refresh.run(db)
            feedClient().use { client ->
                for (source in db.sources().filter { it.enabled }) {
                    lines.add("## ${source.publication.name}")
                    lines.add("")
                    lines.add("${source.finalUrl ?: source.publication.url} · ${source.format ?: "unknown"} · " +
                        "${source.count} unique entries · newest ${source.newest ?: "unknown"} · " +
                        (source.error ?: if (source.stale(nowMillis())) "Stale" else "Available"))
                    lines.add("")
                    val samples = db.search(Search(sourceId = source.id)).take(2)
                    lines.addAll(samples.map { async { checkLink(client, it.citation.url) } }.awaitAll())
                    lines.add("")
                }
            }
            for (topic in textbookThemes.keys + pilotTopics) {
                val results = db.search(Search(topic))
                lines.add("## $topic (${results.size})")
                lines.add("")
                if (results.isEmpty()) lines.add("No matches.")
                for ((index, item) in results.take(5).withIndex()) {
                    val c = item.citation
                    val title = c.title.replace(Regex("""[\[\]<>]"""), "")
                    lines.add("${index + 1}. [$title](<${c.url}>) · ${c.publisher}")
                }
                lines.add("")
            }
            val count = db.search().size
            val again = refresh.run(db)
            lines.add("## Second refresh")
            lines.add("")
            lines.add("$count → ${db.search().size} unique items, ${again.count { it.unchanged }} unchanged feeds.")
            again.filter { it.error != null }.forEach { lines.add("- ${it.sourceId} · ${it.error}") }
        }
    }
    report.writeText(lines.joinToString("\n") + "\n")
    println("Review each top five for relevance and reading level in $report")
}

private suspend fun checkLink(client: HttpClient, original: String): String {
    var url = original
    return try {
        repeat(5) {
            val (status, location) = client.prepareGet(url).execute { response ->
                response.status.value to response.headers[HttpHeaders.Location]
            }
            if (status !in 300..399 || location == null) return "- HTTP $status · $url"
            url = webLink(location, url)?.takeIf { it.startsWith("https://") } ?: return "- Unsafe redirect · $url"
        }
        "- Too many redirects · $url"
    } catch (_: Exception) {
        "- Unavailable · $url"
    }
}
