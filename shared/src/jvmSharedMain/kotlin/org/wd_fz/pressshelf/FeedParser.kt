package org.wd_fz.pressshelf

import org.jsoup.Jsoup
import org.xml.sax.Attributes
import org.xml.sax.InputSource
import org.xml.sax.SAXException
import org.xml.sax.helpers.DefaultHandler
import java.io.StringReader
import javax.xml.parsers.SAXParserFactory

private const val MAX_ENTRIES = 1_000
private const val MAX_FIELD = 4096
private const val MAX_PREVIEW = 480
private val forbidden = Regex("<!(?:DOCTYPE|ENTITY)", RegexOption.IGNORE_CASE)

internal actual fun readFeed(bytes: ByteArray, source: Source, base: String, allowEmpty: Boolean): Feed {
    if (bytes.size > MAX_FEED_BYTES) throw UserError("This feed is larger than 4 MiB.")
    try {
        // Decode once and give SAX a Reader. No alternate encoding can hide a
        // declaration from this check, including on Android's Expat parser.
        val xml = bytes.decodeToString(throwOnInvalidSequence = true).removePrefix("\uFEFF")
        if ('\u0000' in xml || forbidden.containsMatchIn(xml))
            throw UserError("Feeds with DTDs or external entities are not supported.")
        val factory = SAXParserFactory.newInstance().apply {
            isNamespaceAware = true
            isValidating = false
        }
        val reader = factory.newSAXParser().xmlReader
        for ((feature, enabled) in listOf(
            "http://xml.org/sax/features/external-general-entities" to false,
            "http://xml.org/sax/features/external-parameter-entities" to false,
            "http://apache.org/xml/features/nonvalidating/load-external-dtd" to false,
            "http://apache.org/xml/features/disallow-doctype-decl" to true,
        )) {
            try {
                reader.setFeature(feature, enabled)
            } catch (_: SAXException) {
                // Not all implementations expose these switches. Declarations
                // are rejected above and a separate resolver refuses all I/O.
            }
        }
        val handler = FeedHandler(source, base)
        reader.contentHandler = handler
        reader.errorHandler = handler
        reader.setEntityResolver { _, _ -> throw SAXException("External references are disabled.") }
        reader.parse(InputSource(StringReader(xml)))
        if (!allowEmpty && handler.entries.isEmpty()) throw UserError("No usable articles. Check the feed address.")
        return Feed(handler.format, handler.entries)
    } catch (failure: UserError) {
        throw failure
    } catch (_: Exception) {
        throw UserError("Could not read this feed. Use UTF-8 RSS or Atom.")
    }
}

private class FeedHandler(private val source: Source, private val base: String) : DefaultHandler() {
    var format = ""
    val entries = mutableListOf<Article>()
    private val path = mutableListOf<String>()
    private val bases = mutableListOf<String>()
    private var item: Entry? = null
    private var entryDepth = 0
    private var field: String? = null
    private var fieldDepth = 0
    private val text = StringBuilder()
    private var entryCount = 0

    override fun startElement(uri: String, localName: String, qName: String, attrs: Attributes) {
        if (path.size >= 48) throw UserError("The feed is too deeply nested.")
        val name = localName.lowercase()
        val parent = path.lastOrNull()
        path.add(name)
        val inherited = bases.lastOrNull() ?: base
        val current = attrs.getValue("http://www.w3.org/XML/1998/namespace", "base")
            ?.let { webLink(it, inherited) } ?: inherited
        bases.add(current)
        if (path.size == 1) {
            format = when (name) {
                "rss", "rdf" -> "RSS"
                "feed" -> "Atom"
                else -> throw UserError("This address did not return RSS or Atom.")
            }
        }
        if (item == null) {
            if ((format == "Atom" && name == "entry" && parent == "feed") ||
                (format == "RSS" && name == "item" && parent in setOf("channel", "rdf"))) {
                if (++entryCount > MAX_ENTRIES) throw UserError("This feed has more than 1,000 entries.")
                entryDepth = path.size
                item = Entry()
            }
            return
        }
        val currentItem = item ?: return
        if (path.size == entryDepth + 2 && parent == "author" && name == "name") {
            capture("name")
            return
        }
        if (path.size != entryDepth + 1 || uri == "http://search.yahoo.com/mrss/") return
        when (name) {
            "link" -> {
                if (format == "Atom") {
                    if (attrs.getValue("rel").orEmpty() in setOf("", "alternate") &&
                        attrs.getValue("type").orEmpty() in setOf("", "text/html", "application/xhtml+xml")) {
                        val href = attrs.getValue("href").orEmpty()
                        currentItem.url = webLink(href, current) ?: currentItem.url
                    }
                } else if (attrs.getValue("href") == null) capture(name)
            }
            "category" -> {
                attrs.getValue("term")?.let { currentItem.addTopic(it) }
                capture(name)
            }
            "author" -> if (format == "RSS") capture(name)
            "title", "guid", "id", "creator", "published", "pubdate", "date", "updated", "rights", "copyright" ->
                capture(name)
            "summary", "description" -> if (source.previewAllowed) capture(name)
            // Atom content, content:encoded, media and enclosures are never captured.
        }
    }

    private fun capture(name: String) {
        field = name
        fieldDepth = path.size
        text.setLength(0)
    }

    override fun characters(ch: CharArray, start: Int, length: Int) {
        if (field != null && text.length < MAX_FIELD)
            text.append(ch, start, minOf(length, MAX_FIELD - text.length))
    }

    override fun endElement(uri: String, localName: String, qName: String) {
        val entry = item
        if (entry != null && field != null && path.size == fieldDepth) {
            val raw = text.toString().trim()
            when (field) {
                "title" -> if (entry.title.isBlank()) entry.title = plain(raw).take(500)
                "link" -> entry.url = webLink(raw, bases.last()) ?: entry.url
                "guid", "id" -> entry.guid = raw
                "author", "creator", "name" -> if (entry.authors.size < 12) entry.authors.add(plain(raw).take(150))
                "category" -> entry.addTopic(raw)
                "published", "pubdate", "date" -> entry.published = parseDay(raw)
                "updated" -> entry.updated = parseDay(raw)
                "rights", "copyright" -> entry.rights = plain(raw).take(500)
                "summary", "description" -> if (raw.length < MAX_FIELD) {
                    entry.preview = plain(raw).takeIf { it.length <= MAX_PREVIEW }.orEmpty()
                }
            }
            field = null
        }
        if (entry != null && path.size == entryDepth) {
            entry.article(source)?.let(entries::add)
            item = null
        }
        path.removeAt(path.lastIndex)
        bases.removeAt(bases.lastIndex)
    }
}

// Parse only small metadata fields as inert text. Jsoup never loads remote resources here.
private fun plain(raw: String) = Jsoup.parseBodyFragment(raw).text().trim()

private class Entry {
    var title = ""
    var url: String? = null
    var guid = ""
    var published: String? = null
    var updated: String? = null
    val authors = linkedSetOf<String>()
    val topics = linkedSetOf<String>()
    var rights = ""
    var preview = ""

    fun addTopic(raw: String) {
        if (raw.isNotBlank() && topics.size < 20) topics.add(plain(raw).take(80))
    }

    fun article(source: Source): Article? {
        val link = url ?: webLink(guid) ?: return null
        if (title.isBlank()) return null
        return Article(
            source.id, guid.ifEmpty { canonicalUrl(link) },
            Citation(title, source.publication.name, link, authors.joinToString(", "), published ?: updated, rights),
            topics.joinToString(" "), preview,
        )
    }
}
