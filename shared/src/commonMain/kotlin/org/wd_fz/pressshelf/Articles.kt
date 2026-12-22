package org.wd_fz.pressshelf

import kotlinx.serialization.Serializable

@Serializable
enum class Style { Paragraph, Heading, Subheading, Bullet, Number }

@Serializable
data class Mark(
    val start: Int, val end: Int,
    val bold: Boolean = false, val italic: Boolean = false, val underline: Boolean = false,
    val url: String? = null,
)

@Serializable
data class Block(val text: String, val style: Style = Style.Paragraph, val marks: List<Mark> = emptyList()) {
    // Retain runs outside the changed range and extend those spanning an insertion.
    fun replace(start: Int, end: Int, value: String): Block {
        val delta = value.length - (end - start)
        val spans = marks.mapNotNull { mark ->
            val left = when {
                mark.start >= end -> mark.start + delta
                mark.start < start -> mark.start
                else -> start
            }
            val right = when {
                mark.end <= start -> mark.end
                mark.end >= end -> mark.end + delta
                else -> start
            }
            if (left < right) mark.copy(start = left, end = right) else null
        }
        return copy(text = text.replaceRange(start, end, value), marks = spans)
    }

    fun change(text: String): Block {
        val start = this.text.commonPrefixWith(text).length
        val suffix = minOf(this.text.commonSuffixWith(text).length, minOf(this.text.length, text.length) - start)
        return replace(start, this.text.length - suffix, text.substring(start, text.length - suffix))
    }

    fun slice(from: Int, until: Int) = copy(text = text.substring(from, until), marks = marks.mapNotNull {
        val a = maxOf(it.start, from)
        val b = minOf(it.end, until)
        if (a < b) it.copy(start = a - from, end = b - from) else null
    })
}

@Serializable
data class Revision(val title: String = "", val blocks: List<Block> = listOf(Block(""))) {
    val label get() = title.trim().ifBlank { blocks.firstOrNull { it.text.isNotBlank() }?.text?.take(80) ?: "Untitled article" }
    fun replaceAll(term: String, replacement: String): Revision {
        if (term.isBlank()) return this
        return copy(blocks = blocks.map { block ->
            var current = block
            var offset = 0
            while (true) {
                val i = current.text.indexOf(term, offset, ignoreCase = true)
                if (i < 0) break
                current = current.replace(i, i + term.length, replacement)
                offset = i + replacement.length
            }
            current
        })
    }
}

// The reader, editor and Word must start a new sequence after any non-numbered block.
internal data class ListMarker(val id: Int, val prefix: String)

internal fun Revision.listMarkers(): List<ListMarker?> {
    var id = 1 // Bullets share one definition.
    var number = 0
    return blocks.map { block ->
        if (block.style != Style.Number) number = 0
        when (block.style) {
            Style.Bullet -> ListMarker(1, "•  ")
            Style.Number -> {
                if (number == 0) id++
                ListMarker(id, "${++number}.  ")
            }
            else -> null
        }
    }
}

@Serializable
enum class Permission { Personal, Adapt, Unchanged, ReadOnly }

@Serializable
data class ArticleContent(
    val original: Revision,
    val citation: Citation? = null,
    val provenance: String = "Personal text",
    val permission: Permission = if (citation == null) Permission.Personal else Permission.ReadOnly,
    val id: String = citation?.key ?: newId(),
    val fetched: Long = nowMillis(),
    val complete: Boolean = true,
) {
    val reusable get() = complete && permission != Permission.ReadOnly
    val editable get() = reusable && permission != Permission.Unchanged

    // Opening a public page never grants reuse rights. Only an explicit import can do this.
    fun authorizedImport(adapt: Boolean): ArticleContent {
        require(complete && permission == Permission.ReadOnly && citation != null)
        return copy(permission = if (adapt) Permission.Adapt else Permission.Unchanged,
            provenance = "User-authorized import · $provenance")
    }
}

@Serializable
data class Document(
    val content: ArticleContent,
    val revision: Revision = content.original,
    val tags: String = "",
    val collection: String = "",
    val notes: String = "",
    val updated: Long = nowMillis(),
) {
    val id get() = content.id
    val changed get() = content.original != revision
    val hasOriginal get() = content.original.blocks.any { it.text.isNotBlank() }
    fun original() = copy(revision = content.original)

    // First drafts typed or pasted into a blank editor have no imported source.
    // Older 2.0 files may also have an empty original. Keep their first usable copy.
    internal fun withOriginal(): Document =
        if (content.permission == Permission.Personal && !hasOriginal && revision.blocks.any { it.text.isNotBlank() })
            copy(content = content.copy(original = revision))
        else this

    internal fun withBookmark(item: SavedArticle?) = if (item == null) this
        else copy(notes = item.notes.text, collection = item.collection, tags = item.tags)

    fun validate() {
        val c = content.citation
        if (!content.reusable || (!content.editable && changed))
            throw UserError("This text is incomplete or restricted to reading.")
        if (id.isBlank() || (c == null && (id.contains("://") || content.permission != Permission.Personal)) ||
            (c != null && (webLink(c.url) == null || id != c.key || content.permission == Permission.Personal ||
                c.title.isBlank() || content.original.blocks.none { it.text.isNotBlank() })))
            throw UserError("Invalid article or source link.")
        for (v in listOf(content.original, revision)) {
            if (v.blocks.isEmpty() || v.blocks.any { b ->
                    b.marks.any { it.start < 0 || it.end <= it.start || it.end > b.text.length ||
                        it.url != null && webLink(it.url) == null }
                }) throw UserError("Invalid article formatting or link.")
        }
    }
}

@Serializable
internal data class Backup(val version: Int, val documents: List<Document>, val bookmarks: List<SavedArticle>)

// Read-only v1 wire format. The original database and rows are retained for recovery.
@Serializable
internal data class LegacyDraft(
    val id: String, val title: String = "", val reading: String = "",
    val notes: Notes = Notes(), val sources: List<SavedArticle> = emptyList(),
) {
    fun migrate(updated: Long): Document {
        val blocks = buildList {
            fun addText(text: String) {
                if (text.isNotEmpty()) text.lines().forEach { add(Block(it)) }
            }
            fun addNotes(value: Notes) {
                addText(value.introduction)
                addText(value.vocabulary)
                addText(value.questions)
            }
            addText(reading)
            addNotes(notes)
            sources.forEach { item ->
                val c = item.citation
                add(Block(c.title, Style.Subheading))
                addText(c.credit)
                if (webLink(c.url) == null) addText(c.url)
                else add(Block(c.url, marks = listOf(Mark(0, c.url.length, url = c.url))))
                addText(c.rights)
                addNotes(item.notes)
            }
            if (isEmpty()) add(Block(""))
        }
        return Document(ArticleContent(Revision(title, blocks), id = id, provenance = "Imported from PressShelf 1.x"), updated = updated)
    }
}

internal val defaultSources = setOf("explores", "smart-news", "bbc-education", "bbc-sport", "global-voices",
    "loc-music", "nasa-iss", "un-climate", "earth-org", "archaeology-news", "bbc-tech", "travel")

@Serializable
data class Preferences(
    val online: Boolean = true,
    val disabled: Set<String> = emptySet(),
    val interval: Int = 6,
    val retention: Int = 90,
    val background: Boolean = false,
    val font: Int = 18,
    val serif: Boolean = true,
)

const val MAX_BACKUP_BYTES = 32 * 1024 * 1024
