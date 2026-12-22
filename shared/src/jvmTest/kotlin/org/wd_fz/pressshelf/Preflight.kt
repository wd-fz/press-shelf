package org.wd_fz.pressshelf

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
    val report = File(args.first())
    report.parentFile.mkdirs()
    val lines = mutableListOf("# PressShelf preflight", "", "UTC ${Instant.now()}", "")
    Library.open(":memory:", defaults = false).use { db ->
        val feeds = when {
            "--all" in args -> publications
            "--extended" in args -> primaryPublications + supplementalPublications
            else -> primaryPublications
        }
        feeds.forEach { db.enable(it.id, true) }
        Refresh().use { refresh ->
            refresh.run(db)
            val snapshot = db.pilotSnapshot()
            feedClient().use { client ->
                for ((source, samples) in snapshot.sources) {
                    lines.add("## ${source.publication.name}")
                    lines.add("")
                    lines.add("${source.finalUrl ?: source.publication.url} · ${source.format ?: "unknown"} · " +
                        "${source.count} unique entries · newest ${source.newest ?: "unknown"} · " +
                        (source.error ?: if (source.stale(nowMillis())) "Stale" else "Available"))
                    lines.add("")
                    lines.addAll(samples.map { async { checkLink(client, it) } }.awaitAll())
                    lines.add("")
                }
            }
            for ((topic, count, results) in snapshot.topics) {
                lines.add("## $topic ($count)")
                lines.add("")
                if (results.isEmpty()) lines.add("No matches.")
                for ((index, c) in results.withIndex()) {
                    val title = c.title.replace(Regex("""[\[\]<>]"""), "")
                    lines.add("${index + 1}. [$title](<${c.url}>) · ${c.publisher}")
                }
                lines.add("")
            }
            val count = snapshot.uniqueCount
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
