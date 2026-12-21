package org.pressshelf

import io.ktor.client.HttpClient
import io.ktor.client.engine.okhttp.OkHttp
import io.ktor.client.plugins.HttpTimeout
import java.net.URI
import java.time.Instant
import java.time.LocalDate
import java.time.OffsetDateTime
import java.time.ZoneOffset
import java.time.ZonedDateTime
import java.time.format.DateTimeFormatter
import java.time.format.DateTimeParseException

internal actual fun feedClient() = HttpClient(OkHttp) {
    followRedirects = false
    engine {
        config {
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

internal actual fun utcDay(millis: Long): String =
    Instant.ofEpochMilli(millis).atOffset(ZoneOffset.UTC).toLocalDate().toString()

internal actual fun validDay(text: String): Boolean = try {
    text.length == 10 && LocalDate.parse(text).toString() == text
} catch (_: DateTimeParseException) {
    false
}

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
        ZonedDateTime.parse(text, DateTimeFormatter.RFC_1123_DATE_TIME)
            .withZoneSameInstant(ZoneOffset.UTC).toLocalDate().toString()
    } catch (_: DateTimeParseException) {
        null
    }
}
