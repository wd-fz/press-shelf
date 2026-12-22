package org.wd_fz.pressshelf

import okhttp3.Dns
import java.net.InetAddress
import java.net.URI
import java.net.UnknownHostException

// Check literal addresses here as OkHttp can skip DNS for numeric hosts. For hostnames,
// filter the addresses OkHttp will actually connect to, without a second resolution.
internal actual fun publicArticleUrl(url: String, base: String?): String? {
    val link = webLink(url, base)?.substringBefore('#') ?: return null
    val uri = URI(link)
    val host = uri.host.lowercase().trimEnd('.')
    if (host.isBlank() || host.endsWith(".local") || host.endsWith(".localhost") ||
        host.endsWith(".internal") || host.endsWith(".home.arpa")) return null
    if (host.startsWith('[') || host.all { it.isDigit() || it == '.' }) {
        if ('%' in host || runCatching { InetAddress.getByName(host).isPublic() }.getOrDefault(false).not()) return null
    } else if ('.' !in host) return null
    if (link.startsWith("https://")) return link
    // Try old HTTP feed links over TLS. Never follow a downgrade or send cleartext.
    return if (base == null && uri.port == -1) "https:" + link.substringAfter(':') else null
}

private fun InetAddress.isPublic(allowVirtualRoute: Boolean = false): Boolean {
    if (isAnyLocalAddress || isLoopbackAddress || isLinkLocalAddress || isSiteLocalAddress || isMulticastAddress) return false
    val bytes = address
    val first = bytes[0].toInt() and 255
    val second = bytes[1].toInt() and 255
    if (bytes.size == 16) return first in 0x20..0x3f
    // TUN proxies use the benchmark range as synthetic DNS answers. Only a
    // hostname lookup may use that route. The original HTTPS name stays intact.
    if (first == 198 && second in 18..19) return allowVirtualRoute
    return first in 1..223 && !(first == 100 && second in 64..127)
}

internal class BlockedArticleAddress : UnknownHostException("Non-public article address")

internal object ArticleDns : Dns {
    override fun lookup(hostname: String): List<InetAddress> {
        val addresses = Dns.SYSTEM.lookup(hostname)
        // An explicitly configured HTTPS proxy may itself be on the local network.
        if (hostname == System.getProperty("https.proxyHost")) return addresses
        return routes(hostname, addresses)
    }

    internal fun routes(hostname: String, addresses: List<InetAddress>): List<InetAddress> {
        val namedHost = '.' in hostname && ':' !in hostname && hostname.any(Char::isLetter)
        return addresses.filter { it.isPublic(allowVirtualRoute = namedHost) }
            .ifEmpty { throw BlockedArticleAddress() }
    }
}
