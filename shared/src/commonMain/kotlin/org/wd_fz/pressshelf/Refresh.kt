package org.wd_fz.pressshelf

import io.ktor.client.HttpClient
import io.ktor.client.request.header
import io.ktor.client.request.prepareGet
import io.ktor.client.statement.bodyAsChannel
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpStatusCode
import io.ktor.http.contentLength
import io.ktor.utils.io.readRemaining
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withTimeoutOrNull
import kotlinx.io.readByteArray

internal const val MAX_FEED_BYTES = 4L * 1024 * 1024
internal expect fun feedClient(): HttpClient
internal expect fun networkError(failure: Throwable): String

internal data class Download(
    val finalUrl: String,
    val feed: Feed?,
    val etag: String? = null,
    val modified: String? = null,
)
data class RefreshResult(val sourceId: String, val error: String?, val unchanged: Boolean = false)

class Refresh internal constructor(
    private val client: HttpClient,
    private val deadlineMillis: Long = 25_000,
) : AutoCloseable {
    constructor() : this(feedClient())

    suspend fun run(library: Library, dueBefore: Long = Long.MAX_VALUE): List<RefreshResult> = coroutineScope {
        val requests = Semaphore(4)
        library.sources().filter { it.enabled && (it.lastSuccess ?: 0) <= dueBefore }.map { source ->
            async(Dispatchers.IO) {
                requests.withPermit { refreshOne(library, source) }
            }
        }.awaitAll()
    }

    private suspend fun refreshOne(library: Library, source: Source): RefreshResult {
        var storing = false
        val failure = try {
            val downloaded = withTimeoutOrNull(deadlineMillis) { download(source) }
                ?: throw UserError("The source timed out. Try again later.")
            storing = true
            library.accept(source, downloaded)
            return RefreshResult(source.id, null, downloaded.feed == null)
        } catch (problem: Exception) {
            // Propagate cancellation of the caller, but isolate a cancelled
            // HTTP request from the other selected sources.
            currentCoroutineContext().ensureActive()
            when {
                problem is UserError -> problem.message ?: "Invalid feed."
                storing -> "Could not store the feed. Check available storage."
                else -> networkError(problem)
            }
        }
        library.recordFailure(source.id, failure)
        return RefreshResult(source.id, failure)
    }

    internal suspend fun download(source: Source): Download {
        var url = source.publication.url
        repeat(5) {
            val validate = source.lastSuccess != null && url == source.finalUrl &&
                (source.etag != null || source.modified != null)
            var next: String? = null
            val result = client.prepareGet(url) {
                header(HttpHeaders.UserAgent, "PressShelf/1.0 (+https://github.com/wd-fz/press-shelf)")
                header(HttpHeaders.Accept, "application/atom+xml, application/rss+xml, application/xml, text/xml, */*;q=0.1")
                if (validate) {
                    source.etag?.let { header(HttpHeaders.IfNoneMatch, it) }
                    source.modified?.let { header(HttpHeaders.IfModifiedSince, it) }
                }
            }.execute { response ->
                val etag = response.headers[HttpHeaders.ETag]?.takeIf { it.length <= 1024 }
                val modified = response.headers[HttpHeaders.LastModified]?.takeIf { it.length <= 128 }
                when {
                    response.status == HttpStatusCode.NotModified && validate ->
                        Download(url, null, etag ?: source.etag, modified ?: source.modified)
                    response.status.value in setOf(301, 302, 303, 307, 308) -> {
                        next = response.headers[HttpHeaders.Location]?.let { webLink(it, url) }
                            ?.takeIf { it.startsWith("https://") }
                            ?: throw UserError("The source redirected to an invalid or insecure address.")
                        null
                    }
                    response.status != HttpStatusCode.OK ->
                        throw UserError("Source unavailable (HTTP ${response.status.value}).")
                    else -> {
                        if ((response.contentLength() ?: 0) > MAX_FEED_BYTES) tooLarge()
                        val bytes = response.bodyAsChannel().readRemaining(MAX_FEED_BYTES + 1).readByteArray()
                        if (bytes.size > MAX_FEED_BYTES) tooLarge()
                        Download(url, readFeed(bytes, source, url), etag, modified)
                    }
                }
            }
            if (result != null) return result
            url = checkNotNull(next)
        }
        throw UserError("Too many redirects. Check the feed address.")
    }

    private fun tooLarge(): Nothing = throw UserError("This feed is larger than 4 MiB.")
    override fun close() = client.close()
}
