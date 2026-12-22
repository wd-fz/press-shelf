package org.wd_fz.pressshelf

import io.ktor.client.HttpClient
import io.ktor.client.engine.okhttp.OkHttp
import io.ktor.client.plugins.HttpRequestTimeoutException
import io.ktor.client.plugins.HttpTimeout
import java.io.IOException
import java.net.ConnectException
import java.net.NoRouteToHostException
import java.net.SocketException
import java.net.SocketTimeoutException
import java.net.URI
import java.net.UnknownHostException
import java.time.Instant
import java.time.LocalDate
import java.time.OffsetDateTime
import java.time.ZoneId
import java.time.ZoneOffset
import java.time.ZonedDateTime
import java.time.format.DateTimeFormatter
import java.time.format.DateTimeParseException
import javax.net.ssl.SSLException

internal actual fun feedClient() = httpClient()
internal actual fun articleClient() = httpClient(articles = true)

private fun httpClient(articles: Boolean = false) = HttpClient(OkHttp) {
    followRedirects = false
    engine {
        config {
            if (articles) dns(ArticleDns)
            followRedirects(false)
            followSslRedirects(false)
        }
    }
    install(HttpTimeout) {
        connectTimeoutMillis = 8_000
        socketTimeoutMillis = 12_000
        requestTimeoutMillis = 18_000
    }
}

// Do not expose request URLs, tokens or untrusted exception messages in the UI.
private fun connectionError(failure: Throwable): String? {
    for (cause in generateSequence(failure) { it.cause }.take(8)) {
        when (cause) {
            is UserError -> return cause.message
            is BlockedArticleAddress -> return "The publisher resolved to a private network address. Check your DNS or VPN settings."
            is SSLException -> return "Could not verify the secure connection. Check the device clock and network certificates."
            is UnknownHostException -> return "Could not find the server. Check your DNS or network settings."
            is SocketTimeoutException, is HttpRequestTimeoutException -> return "The connection timed out. Try again later."
            is ConnectException, is NoRouteToHostException -> return "Could not connect to the server. Check your network or proxy."
            is SocketException -> return "The connection was interrupted. Check your network and retry."
        }
    }
    return null
}

internal actual fun networkError(failure: Throwable): String =
    connectionError(failure) ?: "Could not refresh. Check the connection and feed address."

internal actual fun articleLoadError(failure: Throwable): String =
    connectionError(failure) ?: if (failure is IOException)
        "The download ended before the article was ready. Retry or open the original."
    else "The reader could not process this page. Retry or open the original."

internal actual fun webLink(url: String, base: String?): String? {
    val text = url.trim()
    if (text.isEmpty() || text.length > 4096 || text.any { it.isISOControl() || it == '\\' }) return null
    return try {
        val uri = if (base == null) URI(text) else URI(base).resolve(text)
        val scheme = uri.scheme?.lowercase()
        if (scheme !in setOf("http", "https") || uri.host.isNullOrEmpty() || uri.rawUserInfo != null ||
            uri.port > 65535 || uri.port == 0) null
        else "$scheme:" + uri.toASCIIString().substringAfter(':')
    } catch (_: Exception) {
        null
    }
}

internal actual fun canonicalUrl(url: String): String {
    val uri = URI(webLink(url) ?: throw UserError("Invalid article link.")).normalize()
    val extraPort = uri.port > 0 && !(uri.scheme == "https" && uri.port == 443 || uri.scheme == "http" && uri.port == 80)
    val query = uri.rawQuery.orEmpty().split('&').filterNot {
        val key = it.substringBefore('=').lowercase()
        key.isEmpty() || key.startsWith("utm_") || key in setOf("fbclid", "gclid", "mc_eid", "mc_cid")
    }.joinToString("&")
    return buildString {
        append(uri.scheme).append("://").append(uri.host.lowercase())
        if (extraPort) append(':').append(uri.port)
        append(uri.rawPath.orEmpty().trimEnd('/'))
        if (query.isNotEmpty()) append('?').append(query)
    }
}

private val editedTime = DateTimeFormatter.ofPattern("uuuu-MM-dd HH:mm", java.util.Locale.ROOT)

internal actual fun localDateTime(millis: Long): String =
    Instant.ofEpochMilli(millis).atZone(ZoneId.systemDefault()).format(editedTime)

internal actual fun utcDay(millis: Long): String =
    Instant.ofEpochMilli(millis).atOffset(ZoneOffset.UTC).toLocalDate().toString()

internal actual fun validDay(text: String): Boolean = try {
    text.length == 10 && LocalDate.parse(text).toString() == text
} catch (_: DateTimeParseException) {
    false
}

// RSS permits RFC 822 zone names. The JDK RFC 1123 parser only handles GMT and numeric offsets.
private val rssZones = mapOf(
    "UT" to "+0000", "UTC" to "+0000",
    "EST" to "-0500", "EDT" to "-0400", "CST" to "-0600", "CDT" to "-0500",
    "MST" to "-0700", "MDT" to "-0600", "PST" to "-0800", "PDT" to "-0700",
)

internal fun parseDay(raw: String): String? {
    val text = raw.trim()
    if (text.isEmpty()) return null
    if (validDay(text)) return text
    try {
        return OffsetDateTime.parse(text).withOffsetSameInstant(ZoneOffset.UTC).toLocalDate().toString()
    } catch (_: DateTimeParseException) {
        // RSS uses RFC 822/1123 instead of Atom's ISO timestamp.
    }
    return try {
        val zone = text.substringAfterLast(' ')
        val normalized = rssZones[zone]?.let { text.removeSuffix(zone) + it } ?: text
        ZonedDateTime.parse(normalized, DateTimeFormatter.RFC_1123_DATE_TIME)
            .withZoneSameInstant(ZoneOffset.UTC).toLocalDate().toString()
    } catch (_: DateTimeParseException) {
        null
    }
}
