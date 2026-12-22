package org.wd_fz.pressshelf

import kotlinx.serialization.json.*
import org.jsoup.Jsoup
import org.jsoup.nodes.Document as Html
import org.jsoup.nodes.Element
import java.nio.charset.Charset

internal actual fun plainTitle(html: String) = Jsoup.parseBodyFragment(html).text().take(512)

private fun unavailable(): Nothing = throw UserError("No readable article found. Open the original to view this page.")
private fun restricted(): Nothing = throw UserError("This page requires access at the publisher. Open the original to continue.")

private val space = Regex("""[\s\p{Z}]+""")
private fun String.clean() = replace(space, " ").trim()

private fun JsonElement?.string() = (this as? JsonPrimitive)?.contentOrNull
private fun JsonElement?.entriesOrSelf(): List<JsonElement> = when (this) {
    null, JsonNull -> emptyList()
    is JsonArray -> this
    else -> listOf(this)
}

// Inspect only Article-like objects at the top level or in a schema.org graph.
// A site's recommended products, Organization and navigation are not the story.
private fun Html.schema(): JsonObject? {
    for (script in select("script[type=application/ld+json]").take(16)) {
        val json = script.data()
        if (json.length !in 2..524288) continue
        val rows = try { Json.parseToJsonElement(json).entriesOrSelf() } catch (_: Exception) { continue }
        for (row in rows.filterIsInstance<JsonObject>()) {
            for (entry in (listOf(row) + row["@graph"].entriesOrSelf()).filterIsInstance<JsonObject>()) {
                if (entry["@type"].entriesOrSelf().any {
                        val type = it.string().orEmpty().substringAfterLast('/')
                        type.endsWith("Article", true) || type.equals("BlogPosting", true)
                    }) return entry
            }
        }
    }
    return null
}

private fun Html.citation(source: Citation, schema: JsonObject?): Citation {
    fun meta(selector: String) = selectFirst(selector)?.attr("content")?.clean().orEmpty()
    val byline = schema?.get("author").entriesOrSelf().mapNotNull {
        if (it is JsonObject) it["name"].string() else it.string()
    }.distinct().joinToString(", ")
    val author = sequenceOf(
        source.author,
        selectFirst("article [rel=author],article .entry-meta a[href*=/author/],article .author-name,article .article-author-name,article .byline.author")?.text(),
        meta("meta[name=author],meta[name=dc.creator]"),
        byline,
        meta("meta[property=article:author]"),
        selectFirst("article [itemprop=author] [itemprop=name],main .author.vcard,main .byline,main [rel=author]")?.text()
    ).filterNotNull().map { it.clean().removePrefix("By ") }
        .firstOrNull { it.isNotBlank() && !it.startsWith("http") && it.length <= 300 }.orEmpty()
    val day = source.published ?: sequenceOf(meta("meta[property=article:published_time]"),
        schema?.get("datePublished").string(), selectFirst("article time[datetime]")?.attr("datetime"))
        .filterNotNull().map { it.take(10) }.firstOrNull(::validDay)
    val title = source.title.ifBlank {
        meta("meta[property=og:title]").ifBlank { selectFirst("h1")?.text() ?: title() }.take(512)
    }
    val license = schema?.get("license").string()
        ?: selectFirst("article [rel=license],link[rel=license],[itemprop=license]")?.attr("href")
    val rights = listOfNotNull(source.rights, license?.let { webLink(it, location()) })
        .filter(String::isNotBlank).distinct().joinToString(" · ")
    return source.copy(title = title, author = author, published = day, rights = rights)
}

private val gate = Regex("""(?i)\b(?:sign in|log in|register|subscribe|become a member) (?:now |for free )?to (?:continue|keep reading|read (?:more|the (?:full|rest)))\b|仅限订阅|登录后阅读|订阅后阅读""")
private val challenge = Regex("""(?i)^(?:access denied|just a moment|please wait|verify (?:you are|your)|security check|attention required|request blocked|page not found|error 40[134]|404\b|sign in\b|log in\b)""")
private val cutOff = Regex("""(?i)(?:read (?:the )?(?:full (?:article|story)|more)|continue reading|view full article|to be continued|阅读全文|阅读更多|[.…]{3,}|…)\s*[›»→]?$""")

internal actual fun extractArticle(
    bytes: ByteArray, item: Article, url: String, charset: String?, plain: Boolean,
): ArticleContent {
    if (bytes.isEmpty() || bytes.count { it == '<'.code.toByte() } > 120_000) unavailable()
    val encoding = charset?.let { runCatching { Charset.forName(it) }.getOrNull() }
    val html = if (plain) null else Jsoup.parse(bytes.inputStream(), encoding?.name(), url)
    val schema = html?.schema()
    val citation = html?.citation(item.citation, schema) ?: item.citation
    var partial = false
    val blocks = if (html == null) {
        bytes.toString(encoding ?: Charsets.UTF_8).lineSequence().map { Block(it.clean()) }.filter { it.text.isNotEmpty() }.toList()
    } else {
        if (challenge.containsMatchIn(html.title()) || challenge.containsMatchIn(html.selectFirst("h1")?.text().orEmpty()))
            unavailable()
        // Check access messages before removing forms and subscriptions. A hidden or
        // structured copy of an access-controlled article must not become a fallback.
        if (gate.containsMatchIn(html.body().text()) ||
            schema?.get("isAccessibleForFree").string().equals("false", true) ||
            html.selectFirst("[itemprop=isAccessibleForFree][content=false],.paywall,.subscription-wall,[data-paywall=true],#paywall") != null)
            restricted()
        val root = html.articleRoot()
        partial = root.selectFirst(".article-preview,[data-truncated=true],a[rel=next],.more-link") != null ||
            root.closest(".excerpt,.article-preview,[class*=synopsis],[data-truncated=true]") != null ||
            html.selectFirst("link[rel=next]") != null ||
            root.select("a[href]").lastOrNull()?.text()?.let { cutOff.matches(it) } == true
        val visible = root.withLead(root.readBlocks(url, citation.title), url, citation.title)
        val structured = schema?.get("articleBody").string()
        when {
            visible.any { it.style == Style.Paragraph && it.text.length >= 30 } -> visible
            !partial && !structured.isNullOrBlank() -> {
                val fragment = Jsoup.parseBodyFragment(structured.replace("\n", "<br>"), url)
                fragment.articleRoot().readBlocks(url, citation.title)
            }
            else -> visible
        }
    }
    val prose = blocks.filter { it.style != Style.Heading && it.style != Style.Subheading }
    val length = prose.sumOf { it.text.length }
    if (length < 35 || prose.sumOf { b -> b.text.count(Char::isLetterOrDigit) } < 20 ||
        prose.sumOf { b -> b.marks.filter { it.url != null }.sumOf { it.end - it.start } } > length * 0.85) unavailable()
    if (length > MAX_READING_CHARS || blocks.size > 2000) throw UserError("This article is too long for the reader.")
    if (blocks.any { gate.containsMatchIn(it.text) }) restricted()
    if (prose.size <= 3 && prose.any {
            it.text.contains(Regex("""(?i)enable (?:javascript|cookies) to (?:continue|view|read)|verify (?:you are|that you are) (?:a )?human"""))
        }) unavailable()
    val words = schema?.get("wordCount").string()?.toIntOrNull()
    val ideographic = prose.any { b -> b.text.count { it in '\u3400'..'\u9fff' } >= 15 }
    val tooShort = if (ideographic) length < 70 else length < 140 || (prose.size == 1 && length < 300)
    partial = partial || tooShort || cutOff.containsMatchIn(blocks.last().text) ||
        (item.preview.isNotBlank() && prose.joinToString(" ") { it.text }.clean() == item.preview.clean()) ||
        (!ideographic && words != null && words >= 150 && prose.sumOf { space.findAll(it.text).count() + 1 } < words * 0.5)
    return ArticleContent(Revision(citation.title, blocks), citation, url, complete = !partial)
}
