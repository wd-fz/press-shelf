package org.wd_fz.pressshelf

import org.jsoup.nodes.Document as Html
import org.jsoup.nodes.Element
import org.jsoup.nodes.Node
import org.jsoup.nodes.TextNode
import kotlin.math.min

// These describe page furniture, never publishers or specific article paths.
private val noise = Regex(
    """(?i)(?:^|[\s_-])(?:ad|ads|advert(?:isement|ising)?|adslot|banner|byline|by-line|breadcrumbs?|caption|""" +
        """carousel|comments?|cookie|copyright|cta|visually-hidden|sr-only|contributorcontainer|metadatastripcontainer|""" +
        """styledtagcontainer|article-licen[sc]e|article-past-versions|donate|donation|embed|footer|footnote-backref|""" +
        """header|masthead|menu|modal|nav|navigation|newsletter|pagination|popup|promo|recommend(?:ations|ed)?|""" +
        """related|share|sharing|\w*socialsharing|sidebar|social|sponsor(?:ed)?|subscribe|subscription|tags?|toolbar|""" +
        """widget|author-(?:box|bio|text|name)|post-meta|article-meta|wp-caption|edit-post-link|twitter-tweet|""" +
        """instagram-media)(?:$|[\s_-])"""
)
private val story = Regex(
    """(?i)(?:^|[\s_-])(?:(?:article|entry|story|post)[_-]?(?:body|content|text|wrap)|rich-text|entry|prose)(?:$|[\s_-])"""
)
private val hidden = Regex("""(?i)(?:display\s*:\s*none|visibility\s*:\s*hidden)""")
private val irrelevant = """script,style,template,noscript,iframe,svg,canvas,audio,video,object,embed,form,button,nav,
    footer,aside,header,figure,figcaption,picture,img,dialog,select,textarea,[hidden],[aria-hidden=true],
    [role=navigation],[role=banner],[role=dialog],[role=contentinfo],[role=complementary],[role=button]"""

private val layout = Regex("""(?i)(?:^|[_-])(?:no|has|with|without|category|tag)[_-]""")
private val headingTags = setOf("h1", "h2", "h3", "h4", "h5", "h6")
private val paragraphs = setOf("p", "li", "pre", "dd")
private fun Element.label() = id() + " " + className()
private fun Element.isNoise(): Boolean {
    if (hidden.containsMatchIn(attr("style"))) return true
    if (normalName() in headingTags || normalName() == "article" || normalName() == "main" ||
        attr("itemprop") == "articleBody" || hasClass("comment-content")) return false
    return noise.containsMatchIn(id()) || classNames().any {
        !layout.containsMatchIn(it) && noise.containsMatchIn(it)
    }
}

// Rank containers by the prose they actually enclose. A semantic body beats a broader
// parent with comparable text, while sibling paragraphs contribute to their common parent.
internal fun Html.articleRoot(): Element {
    val body = body()
    body.select(irrelevant).remove()
    // An anchor wrapping whole paragraphs is a linked card. Its text otherwise
    // looks like unlinked prose and can outweigh the article that precedes it.
    // Inline anchors inside a paragraph remain available to the reader.
    body.select("a[href]:has(p)").remove()
    for (el in body.select("[id],[class],[style]")) {
        if (el != body && el.isNoise()) el.remove()
    }
    val stories = body.select("article").filter {
        it.selectFirst("p") != null && it.text().length >= 120 && it.parent()?.closest("article") == null
    }
    if (stories.size > 1) throw UserError("This looks like a list of articles. Open the original to choose one.")
    val scope = stories.singleOrNull()
        ?: body.select("div.article,section.article,div.story").singleOrNull()?.takeIf { it.select("p").size >= 2 }
        ?: body
    val scores = mutableMapOf<Element, Double>()
    for (el in scope.select("p,li,blockquote,pre,dd,div,section,article,main,body")) {
        val leaf = el.normalName() in paragraphs || el.childrenSize() == 0
        val text = if (leaf) el.text() else el.ownText()
        if (text.length < 25) continue
        val links = if (leaf) el.select("a").sumOf { it.text().length } else 0
        val density = (1.0 - links.toDouble() / text.length).coerceIn(0.0, 1.0)
        val quality = 1 + min(6, text.count { it in ".!?,;。！？；，" })
        val points = (quality + min(text.length, 500) / 40.0) * density * density
        var node = if (el.normalName() in paragraphs) el.parent() else el
        var distance = 0
        while (node != null && distance < 32) {
            scores[node] = (scores[node] ?: 0.0) + points / (1.0 + distance * 0.08)
            if (node == scope) break
            node = node.parent()
            distance++
        }
    }
    fun weight(el: Element) = when {
        el.attr("itemprop").equals("articleBody", true) -> 1.65
        story.containsMatchIn(el.label()) -> 1.45
        el.normalName() == "article" -> 1.32
        el.normalName() == "main" || el.attr("role") == "main" -> 1.1
        el == body -> 0.95
        else -> 1.0
    }
    return scores.maxByOrNull { (element, points) -> points * weight(element) }?.key ?: scope
}

// Some templates put a separate lead just before the main body.
internal fun Element.withLead(blocks: List<Block>, url: String, title: String): List<Block> {
    val parent = closest("article,main,[role=main]") ?: return blocks
    if (parent == this) return blocks
    val lead = parent.getAllElements().takeWhile { it != this }.lastOrNull {
        it.hasClass("lead") || it.hasClass("standfirst") || it.classNames().any { name -> name.endsWith("-lead") }
    } ?: return blocks
    val text = lead.text()
    if (text.length !in 45..800 || blocks.any { it.text == text }) return blocks
    return lead.readBlocks(url, title) + blocks
}

private val boilerplate = Regex(
    """(?i)^(?:advertisement|sponsored content|.{0,85}subscribe! you.{0,5}ll receive.*|get the latest .{0,100}subscribe here\.?|""" +
        """privacy policy terms of use|up next:?|follow us on social media.*|skip to (?:main )?content|share(?: this(?: article| story)?)?:?|""" +
        """related (?:articles|stories)|read (?:next|also)|sign up for (?:our|the) .{0,60}newsletter.*|updated \d+ (?:hours?|minutes?) ago|""" +
        """(?:featured image|photo credit|image credit|image source):.*|[-—–|]+)$"""
)
private val endLabels = setOf("related topics", "more on this story", "media contact:", "press contacts:")

// Build text and inline ranges in the same pass. Repeated anchor text, whitespace
// around emphasis, nested lists and adjacent inline tags all retain their positions.
internal fun Element.readBlocks(url: String, title: String): List<Block> {
    val blocks = mutableListOf<Block>()
    val text = StringBuilder()
    val marks = mutableListOf<Mark>()
    var space = false
    var style = Style.Paragraph
    fun flush() {
        if (text.isNotEmpty()) {
            val line = text.toString()
            if (line.length > 64_000 || blocks.size >= 2000) throw UserError("This article is too long for the reader.")
            if (!line.equals(title, ignoreCase = true) && !boilerplate.matches(line) &&
                !(blocks.lastOrNull()?.text == line && line.length > 50)) {
                blocks += Block(line, style, marks.toList())
            }
        }
        text.clear()
        marks.clear()
        space = false
    }
    fun append(value: String) {
        for (c in value) when {
            c.isWhitespace() || c == '\u00a0' -> space = text.isNotEmpty()
            c == '\u200b' || c == '\u00ad' || c.isISOControl() -> Unit
            else -> {
                if (space) text.append(' ')
                text.append(c)
                space = false
            }
        }
    }
    fun visit(node: Node, depth: Int) {
        if (depth > 100) throw UserError("This page is too deeply nested to read.")
        if (node is TextNode) { append(node.wholeText); return }
        if (node !is Element) return
        val name = node.normalName()
        if (name == "br" || name == "hr") { flush(); return }
        val boundary = node.isBlock
        val previous = style
        if (boundary) {
            flush()
            style = when (name) {
                "h1", "h2" -> Style.Heading
                "h3", "h4", "h5", "h6" -> Style.Subheading
                "li" -> if (node.parent()?.normalName() == "ol") Style.Number else Style.Bullet
                else -> previous
            }
        }
        val offset = text.length
        val count = blocks.size
        for (child in node.childNodes()) visit(child, depth + 1)
        if (boundary) {
            flush()
            style = previous
        } else if (blocks.size == count && text.length > offset) {
            val start = if (text[offset] == ' ') offset + 1 else offset
            val end = text.length
            when (name) {
                "b", "strong" -> marks += Mark(start, end, bold = true)
                "em", "i" -> marks += Mark(start, end, italic = true)
                "u" -> marks += Mark(start, end, underline = true)
                "a" -> webLink(node.attr("href"), url)?.let { marks += Mark(start, end, url = it) }
            }
        }
    }
    visit(this, 0)
    flush()
    if (blocks.size >= 2 && blocks[0].text.length >= 75 && blocks[1].text.startsWith(blocks[0].text))
        blocks.removeAt(0)
    val tail = blocks.indexOfFirst { it.text.lowercase() in endLabels }
    if (tail > 0) blocks.subList(tail, blocks.size).clear()
    while (blocks.size > 1 && blocks.last().let { b ->
        b.marks.any { it.url != null && it.start == 0 && it.end == b.text.length } &&
            b.style == Style.Paragraph && b.text.length < 100
    }) blocks.removeLast()
    return blocks
}
