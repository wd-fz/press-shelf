package org.wd_fz.pressshelf

internal data class SourceSample(val source: Source, val originals: List<String>)
internal data class TopicSample(val topic: String, val count: Int, val citations: List<Citation>)

internal data class PilotSnapshot(
    val created: Long,
    val sources: List<SourceSample>,
    val topics: List<TopicSample>,
    val uniqueCount: Int,
) {
    /** Plain text only. No feed HTML, previews, user notes, saved articles or drafts. */
    fun worksheet() = buildString {
        appendLine("PressShelf classroom pilot   •   ${utcDay(created)} UTC")
        appendLine("Device and OS __________________   Network __________________")
        appendLine("PressShelf version _____________   Class level ______________")
        appendLine()
        appendLine("1. Check publisher access")
        appendLine("$uniqueCount unique cached articles across ${sources.size} selected feeds.")
        appendLine("Open the two samples per feed on the target device. Record any block, sign-in or broken link.")
        appendLine("A successful feed refresh alone does not establish access to an article or permission to reuse it.")
        for ((source, originals) in sources) {
            appendLine()
            appendLine(clean(source.publication.name))
            appendLine("  Feed   ${source.publication.url}")
            val last = source.lastSuccess?.let { "${utcDay(it)} UTC" } ?: "never"
            val status = when {
                source.error != null -> "Unavailable · ${source.error}"
                source.lastSuccess == null -> "Not refreshed"
                source.stale(created) -> "Stale"
                else -> "Cached"
            }
            appendLine("  Last successful URL   ${source.finalUrl ?: "unknown"}")
            appendLine("  $status · last success $last")
            appendLine("  ${source.format ?: "Unknown format"} · ${source.count} cached · newest ${source.newest ?: "unknown"}")
            originals.forEachIndexed { i, url ->
                appendLine("  ${i + 1}. $url")
                appendLine("     Opens on this device? ____   Notes ____________________")
            }
            if (originals.size < 2) appendLine("  Fewer than two original links available.")
        }
        appendLine()
        appendLine("2. Review the first five results")
        appendLine("Default suggestions, all selected sources, any date, all uses.")
        appendLine("Check an item only after reviewing relevance, reading level, access and classroom use.")
        appendLine("Count a search when two or more results qualify. Aim for at least 10 of 15 searches.")
        for ((index, sample) in topics.withIndex()) {
            appendLine()
            appendLine("${index + 1}. ${sample.topic}   •   ${sample.count} matches")
            if (sample.citations.isEmpty()) appendLine("  No matches.")
            sample.citations.forEachIndexed { i, c ->
                appendLine("  [ ] ${i + 1}. ${clean(c.title)}")
                appendLine("      ${clean(c.publisher)} · ${c.published ?: "Date unavailable"}")
                appendLine("      ${c.url}")
            }
            appendLine("  Two suitable results? ____   Missing material or ranking issue ____________________")
        }
        appendLine()
        appendLine("3. Decide what to improve")
        appendLine("Searches with at least two suitable results   ____ / 15")
        appendLine("Sources that worked on this network _______________________________________________")
        appendLine("One obstacle while preparing the lesson __________________________________________")
        appendLine("Priority   [ ] Source coverage   [ ] Ranking   [ ] Editing")
    }

    private fun clean(value: String) = value.map { if (it.isISOControl()) ' ' else it }.joinToString("")
}

// The optional network preflight and the offline teacher worksheet use the same
// source sample and query order. Only the preflight requests original links.
internal suspend fun Library.pilotSnapshot(now: Long = nowMillis()): PilotSnapshot {
    val feeds = sources().filter { it.enabled }.map { source ->
        val links = search(Search(sourceId = source.id), now).take(2).map { it.citation.url }
        SourceSample(source, links)
    }
    val topics = (textbookThemes.keys + pilotTopics).map { topic ->
        val hits = search(Search(topic), now)
        TopicSample(topic, hits.size, hits.take(5).map { it.citation })
    }
    return PilotSnapshot(now, feeds, topics, search().size)
}
