package org.wd_fz.pressshelf

import io.ktor.client.HttpClient
import io.ktor.client.request.header
import io.ktor.client.request.prepareGet
import io.ktor.client.statement.bodyAsChannel
import io.ktor.http.contentLength
import io.ktor.http.encodeURLParameter
import io.ktor.utils.io.readRemaining
import kotlinx.coroutines.*
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.io.readByteArray
import kotlinx.serialization.json.*

data class ProviderPage(val hits: List<Article>, val next: Int?, val error: String? = null)

interface SearchProvider {
    val id: String
    val name: String
    val coverage: String
    suspend fun search(client: HttpClient, request: Search, page: Int): ProviderPage
}

internal expect fun plainTitle(html: String): String

internal suspend fun fetch(client: HttpClient, url: String, key: String? = null): ByteArray =
    client.prepareGet(url) {
        header("User-Agent", "PressShelf/2.0 (+https://github.com/wd-fz/press-shelf)")
        if (key != null) header("X-Subscription-Token", key)
    }.execute { response ->
        // No redirects for queries to fixed provider endpoints.
        if (response.status.value != 200) throw UserError("HTTP ${response.status.value}")
        if ((response.contentLength() ?: 0) > MAX_FEED_BYTES) throw UserError("Response too large")
        response.bodyAsChannel().readRemaining(MAX_FEED_BYTES + 1).readByteArray().also {
            if (it.size > MAX_FEED_BYTES) throw UserError("Response too large")
        }
    }

internal fun Search.startDay(now: Long = nowMillis()) = listOfNotNull(
    from, period.days?.let { utcDay(now - (it - 1) * DAY) }
).maxOrNull()

internal fun Search.includes(article: Article): Boolean {
    if (sourceId != null && article.sourceId != sourceId || use != null && use != article.use) return false
    val day = article.citation.published
    val end = until ?: if (period.days != null) utcDay(nowMillis()) else null
    return (startDay()?.let { day != null && day >= it } ?: true) && (end == null || day != null && day <= end)
}

internal class Archive(
    override val id: String, override val name: String, val root: String, override val coverage: String,
    val rss: Boolean = false,
) : SearchProvider {
    override suspend fun search(client: HttpClient, request: Search, page: Int): ProviderPage {
        val term = when (request.text.trim().lowercase()) {
            "ai in schools" -> "artificial intelligence education"
            "teenage life" -> "teenagers"
            "languages around the world" -> "language"
            else -> request.text.trim()
        }
        val text = term.encodeURLParameter()
        val url = if (rss) "$root/feed/?s=$text" + if (page == 1) "" else "&paged=$page"
        else buildString {
            append("$root/wp-json/wp/v2/posts?search=$text&per_page=10&page=$page&orderby=relevance&_fields=id,date_gmt,link,title")
            request.startDay()?.let { append("&after=${it}T00%3A00%3A00") }
            (request.until ?: if (request.period.days != null) utcDay(nowMillis()) else null)?.let {
                append("&before=${it}T23%3A59%3A59")
            }
        }
        val bytes = fetch(client, url)
        val entries = if (rss) {
            val source = Source(Publication(id, name, url, coverage))
            readFeed(bytes, source, url, allowEmpty = true).articles
        } else {
            Json.parseToJsonElement(bytes.decodeToString()).jsonArray.take(10).mapNotNull {
                val row = it.jsonObject
                val title = plainTitle(row.getValue("title").jsonObject.getValue("rendered").jsonPrimitive.content)
                val link = webLink(row.getValue("link").jsonPrimitive.content)
                if (title.isBlank() || link == null || !link.startsWith("$root/")) return@mapNotNull null
                val day = row["date_gmt"]?.jsonPrimitive?.content?.take(10)?.takeIf(::validDay)
                Article(id, row.getValue("id").jsonPrimitive.content, Citation(title, name, link, published = day))
            }
        }
        return ProviderPage(entries.filter(request::includes), if (entries.isNotEmpty() && page < 20) page + 1 else null)
    }
}

internal val archives = listOf(
    Archive("nasa", "NASA archive", "https://www.nasa.gov", "Space and student articles"),
    Archive("nasa-science", "NASA Science", "https://science.nasa.gov", "Earth and space"),
    Archive("explores", "Science News Explores", "https://www.snexplores.org", "Science and school"),
    Archive("global-voices", "Global Voices", "https://globalvoices.org", "Society and language"),
    Archive("archaeology-news", "Archaeology News", "https://archaeologymag.com", "History and culture"),
    Archive("teachers", "Teaching with the Library", "https://blogs.loc.gov/teachers", "Primary sources · search RSS", true),
)

private val publisherHost = Regex("""[a-z0-9.-]+\.[a-z][a-z0-9-]+""")

// The user chooses a public host for this one search, independent of subscriptions.
internal fun isPublisherDomain(domain: String): Boolean =
    domain.length <= 253 && publisherHost.matches(domain) && publicArticleUrl("https://$domain/") != null

// A token is only passed to this fixed endpoint. One explicitly requested page costs one request.
internal class Brave(private val token: String, val domain: String) : SearchProvider {
    override val id = "brave"
    override val name = "Brave Search"
    override val coverage = "Publisher websites"
    override suspend fun search(client: HttpClient, request: Search, page: Int): ProviderPage {
        require(isPublisherDomain(domain))
        val query = "site:$domain ${request.text}".encodeURLParameter()
        val bytes = fetch(client, "https://api.search.brave.com/res/v1/web/search?q=$query&count=10&offset=${page-1}", token)
        val hits = Json.parseToJsonElement(bytes.decodeToString()).jsonObject["web"]?.jsonObject
            ?.get("results")?.jsonArray.orEmpty().take(10).mapNotNull {
                val row = it.jsonObject
                val link = webLink(row.getValue("url").jsonPrimitive.content) ?: return@mapNotNull null
                if (!link.startsWith("https://$domain/")) return@mapNotNull null
                Article(id, link, Citation(plainTitle(row.getValue("title").jsonPrimitive.content), domain, link))
            }
        return ProviderPage(hits.filter(request.copy(sourceId = null)::includes), if (hits.size == 10 && page < 5) page + 1 else null)
    }
}

internal class ProviderSession(val provider: SearchProvider) {
    private val gate = Mutex()
    private var next = 0L
    suspend fun load(client: HttpClient, query: Search, page: Int) = gate.withLock {
        delay((next - nowMillis()).coerceIn(0L, 2000L))
        next = nowMillis() + if (provider is Brave) 1500 else 600
        try {
            withTimeoutOrNull(14_000) { withContext(Dispatchers.IO) { provider.search(client, query, page) } }
                ?: ProviderPage(emptyList(), null, "Timed out")
        } catch (e: Exception) {
            currentCoroutineContext().ensureActive()
            ProviderPage(emptyList(), null, (e as? UserError)?.message ?: "Unavailable or offline")
        }
    }
}

internal fun mergeResults(query: Search, lists: List<List<Article>>): List<Article> {
    val term = query.text.trim().lowercase()
    val words = Regex("[\\p{L}\\p{N}]+").findAll(term).map { it.value }
        .filterNot { it in setOf("the", "of", "for", "a", "in", "and", "around", "world", "life") }.toSet()
    val related = query.suggestions.map { it.lowercase() }
    val boundary = Regex("[^\\p{L}\\p{N}]+")
    return lists.flatMap { rows ->
        rows.mapIndexed { rank, item ->
            val title = item.citation.title.lowercase()
            val direct = if (term.isNotEmpty() && term in title) 100 else 0
            val tokens = title.split(boundary).toSet()
            val topical = words.sumOf { word ->
                val points = if (word in tokens) 18.0 else if (word.length > 4 && word.removeSuffix("s") in title) 10.0 else 0.0
                if (word.length <= 2) points * 2 else points
            } + related.count { it in tokens || it.length > 4 && it in title } * 12 +
                words.count { it.length > 2 && item.topics.contains(it, true) } * 3
            item to (direct + topical + 18.0 / (1 + rank))
        }
    }.sortedByDescending { it.second }.distinctBy { it.first.citation.key }.map { it.first }
}

fun browserSearch(query: String, publication: Publication): String {
    val domain = publication.url.substringAfter("://").substringBefore("/")
    return "https://www.google.com/search?q=" + "site:$domain $query".encodeURLParameter()
}
