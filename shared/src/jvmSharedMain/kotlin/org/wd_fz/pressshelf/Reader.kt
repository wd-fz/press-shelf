package org.wd_fz.pressshelf

import kotlinx.serialization.json.*
import org.jsoup.Jsoup
import org.jsoup.nodes.Element

internal actual fun plainTitle(html: String) = Jsoup.parseBodyFragment(html).text().take(512)

private fun fingerprint(blocks: List<Block>) = digest(blocks.joinToString("\n") { it.text })

internal actual fun approved(content: ArticleContent): Boolean {
    val entry = reviewed[content.id] ?: return false
    return entry.article.citation == content.citation && content.original.title == entry.article.citation.title &&
        entry.permission == content.permission && fingerprint(content.original.blocks) == entry.fingerprint
}

private fun Element.block(base: String): Block {
    val text = text()
    var offset = 0
    val links = select("a[href]").mapNotNull {
        val value = it.text()
        val start = text.indexOf(value, offset)
        if (start < 0 || value.isBlank()) return@mapNotNull null
        offset = start + value.length
        val url = webLink(it.attr("href"), base) ?: return@mapNotNull null
        Mark(start, offset, url = url)
    }
    return Block(text, if (tagName().startsWith("h")) Style.Subheading else Style.Paragraph, links)
}

internal actual fun readApproved(bytes: ByteArray, entry: Reviewed): ArticleContent {
    val source = entry.article
    val nasa = source.sourceId == "nasa"
    val body = bytes.decodeToString(throwOnInvalidSequence = true)
    val html = if (nasa) {
        val row = Json.parseToJsonElement(body).jsonObject
        require(row.getValue("id").jsonPrimitive.content == source.guid &&
            row.getValue("link").jsonPrimitive.content == source.citation.url)
        val content = row.getValue("content").jsonObject
        require(content["protected"]?.jsonPrimitive?.booleanOrNull != true)
        content.getValue("rendered").jsonPrimitive.content
    } else body
    val doc = Jsoup.parse(html)
    doc.select("script,style,noscript,iframe,figure,aside,nav,video").remove()
    if (!nasa) require(doc.selectFirst("h1")?.text() == source.citation.title)
    val selector = if (nasa) ".wp-block-paragraph,.wp-block-heading" else "h2, .col-md-9 > p, .span8.pad5 > p"
    val blocks = doc.select(selector).filter { it.text().isNotBlank() }.map { it.block(source.citation.url) }
    if (blocks.isEmpty() || fingerprint(blocks) != entry.fingerprint)
        throw UserError("The text has changed or is incomplete. Read the original instead.")
    return ArticleContent(Revision(source.citation.title, blocks), source.citation, entry.endpoint, entry.permission)
}
