package org.pressshelf

import kotlinx.serialization.Serializable
import kotlin.time.Clock
import kotlin.uuid.Uuid

@OptIn(kotlin.uuid.ExperimentalUuidApi::class)
internal fun newId() = Uuid.random().toString()

fun nowMillis() = Clock.System.now().toEpochMilliseconds()

data class Publication(
    val id: String,
    val name: String,
    val url: String,
    val coverage: String,
)

val publications = listOf(
    Publication(
        "explores", "Science News Explores", "https://www.snexplores.org/feed",
        "STEM, wildlife and the environment for younger readers",
    ),
    Publication(
        "smart-news", "Smithsonian Magazine · Smart News", "https://www.smithsonianmag.com/rss/smart-news/",
        "History, cultural heritage, archaeology and science",
    ),
    Publication(
        "education", "The Conversation · Education", "https://theconversation.com/us/education/articles.atom",
        "School life, learning and society in the US",
    ),
    Publication(
        "environment", "The Conversation · Environment", "https://theconversation.com/us/environment/articles.atom",
        "Environmental research and life on a changing planet",
    ),
    Publication(
        "knowable", "Knowable Magazine", "https://knowablemagazine.org/rss",
        "Optional advanced science reading",
    ),
)

data class Source(
    val publication: Publication,
    val enabled: Boolean = false,
    val previewAllowed: Boolean = false,
    val etag: String? = null,
    val modified: String? = null,
    val finalUrl: String? = null,
    val format: String? = null,
    val lastSuccess: Long? = null,
    val error: String? = null,
    val count: Int = 0,
    val newest: String? = null,
) {
    val id get() = publication.id
    val custom get() = publications.none { it.id == id }
    fun stale(now: Long) = lastSuccess != null &&
        (lastSuccess < now - 30 * DAY || (newest != null && newest < utcDay(now - 30 * DAY)))
}

const val DAY = 86_400_000L
const val MAX_TEXT_BYTES = 1_048_576

// Citations are the only publication data that can be saved or exported.
// Neither the feed preview nor a body belongs to this type.
@Serializable
data class Citation(
    val title: String,
    val publisher: String,
    val url: String,
    val author: String = "",
    val published: String? = null,
    val rights: String = "",
) {
    val key get() = canonicalUrl(url)
    val credit get() = listOfNotNull(author.takeIf { it.isNotBlank() }, publisher, published).joinToString(" · ")
}

enum class Use(val label: String) {
    Link("Link only"),
    Preview("With preview"),
}

data class Article(
    val sourceId: String,
    val guid: String,
    val citation: Citation,
    val topics: String = "",
    val preview: String = "",
) {
    val use get() = if (preview.isEmpty()) Use.Link else Use.Preview
}

@Serializable
data class Notes(
    val introduction: String = "",
    val vocabulary: String = "",
    val questions: String = "",
)

@Serializable
data class SavedArticle(val citation: Citation, val notes: Notes = Notes())

@Serializable
data class Handout(
    val id: String = newId(),
    val title: String = "",
    val reading: String = "",
    val notes: Notes = Notes(),
    val sources: List<SavedArticle> = emptyList(),
) {
    val heading get() = title.trim().ifEmpty { "Reading handout" }
    val wordCount get() = Regex("\\S+").findAll(reading).count()
    fun withSource(item: SavedArticle) =
        if (sources.any { it.citation.key == item.citation.key }) this else copy(sources = sources + item)
}

data class DraftSummary(val id: String, val heading: String, val updated: Long, val sourceCount: Int)

data class Feed(val format: String, val articles: List<Article>)

class UserError(message: String) : Exception(message)

internal expect fun canonicalUrl(url: String): String
internal expect fun webLink(url: String, base: String? = null): String?
internal expect fun utcDay(millis: Long): String
internal expect fun validDay(text: String): Boolean
internal expect fun readFeed(bytes: ByteArray, source: Source, base: String): Feed
