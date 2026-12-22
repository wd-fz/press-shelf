package org.wd_fz.pressshelf

import io.ktor.client.HttpClient
import io.ktor.client.request.header
import io.ktor.client.request.prepareGet
import io.ktor.client.statement.bodyAsChannel
import io.ktor.http.*
import io.ktor.utils.io.readRemaining
import kotlinx.coroutines.*
import kotlinx.io.readByteArray

internal expect fun articleClient(): HttpClient
internal expect fun articleLoadError(failure: Throwable): String
internal expect fun publicArticleUrl(url: String, base: String? = null): String?
internal expect fun extractArticle(bytes: ByteArray, item: Article, url: String, charset: String?, plain: Boolean): ArticleContent

private const val MAX_PAGE_BYTES = 4L * 1024 * 1024
private fun tooLarge(): Nothing = throw UserError("This page exceeds the 4 MiB reader limit.")

// Article requests never share search credentials, cookies or automatic redirects.
internal suspend fun retrieveArticle(client: HttpClient, item: Article): ArticleContent =
    withTimeoutOrNull(24_000) {
        withContext(Dispatchers.IO) {
            var url = publicArticleUrl(item.citation.url)
                ?: throw UserError("The reader needs a public HTTPS page.")
            val seen = mutableSetOf<String>()
            repeat(5) {
                if (!seen.add(url)) throw UserError("The publisher redirected in a loop.")
                val content = client.prepareGet(url) {
                    header(HttpHeaders.UserAgent, "PressShelf/2.0 (+https://github.com/wd-fz/press-shelf)")
                    header(HttpHeaders.Accept, "text/html, application/xhtml+xml, text/plain;q=0.8")
                }.execute { response ->
                    when (val status = response.status.value) {
                        301, 302, 303, 307, 308 -> {
                            url = response.headers[HttpHeaders.Location]?.let { publicArticleUrl(it, url) }
                                ?: throw UserError("The publisher redirected to an invalid or insecure address.")
                            null
                        }
                        200 -> {
                            val type = response.contentType()
                            if (type != null && !type.match(ContentType.Text.Html) && !type.match(ContentType.Text.Plain) &&
                                !type.match(ContentType.parse("application/xhtml+xml")))
                                throw UserError("This link does not contain a readable web page.")
                            if ((response.contentLength() ?: 0) > MAX_PAGE_BYTES) tooLarge()
                            val bytes = response.bodyAsChannel().readRemaining(MAX_PAGE_BYTES + 1).readByteArray()
                            if (bytes.size > MAX_PAGE_BYTES) tooLarge()
                            currentCoroutineContext().ensureActive()
                            extractArticle(bytes, item, url, type?.parameter("charset"), type?.match(ContentType.Text.Plain) == true)
                        }
                        401, 402, 403 -> throw UserError("Access restricted (HTTP $status). Open the original to continue.")
                        407 -> throw UserError("The network proxy requires sign-in. Check the device proxy settings.")
                        429 -> throw UserError("The publisher is limiting requests. Try again later.")
                        else -> throw UserError("Article unavailable (HTTP $status).")
                    }
                }
                if (content != null) return@withContext content
            }
            throw UserError("Too many publisher redirects.")
        }
    } ?: throw UserError("Loading the article timed out. Try again later.")
