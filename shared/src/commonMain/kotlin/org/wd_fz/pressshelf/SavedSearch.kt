package org.wd_fz.pressshelf

internal fun String.tagNames(): List<String> =
    split(',', '，').map(String::trim).filter(String::isNotEmpty).distinctBy { it.lowercase() }

internal enum class SavedOrder(val label: String) {
    Recent("Newest first"), Oldest("Oldest first"), Title("Title A–Z"),
}

// A single local query works across both tabs. Never send saved text, notes or labels to a provider.
internal data class SavedSearch(
    val text: String = "",
    val collection: String = "",
    val tags: Set<String> = emptySet(),
    val order: SavedOrder = SavedOrder.Recent,
) {
    val filtered get() = collection.isNotEmpty() || tags.isNotEmpty()
    val active get() = filtered || text.isNotBlank()

    private fun includes(folder: String, labels: String): Boolean {
        if (collection.isNotEmpty() && !collection.equals(folder.trim(), true)) return false
        if (tags.isEmpty()) return true
        val values = labels.tagNames()
        return tags.all { tag -> values.any { it.equals(tag, true) } }
    }

    private fun Citation.matches(term: String) = title.contains(term, true) ||
        publisher.contains(term, true) || author.contains(term, true) || url.contains(term, true) ||
        published?.contains(term) == true

    private fun Revision.matches(term: String) = title.contains(term, true) || blocks.any { it.text.contains(term, true) }

    // Both source lists arrive in descending modification order from SQLite.
    private fun <T> List<T>.arrange(title: (T) -> String) = when (order) {
        SavedOrder.Recent -> this
        SavedOrder.Oldest -> asReversed()
        SavedOrder.Title -> sortedWith { a, b -> title(a).compareTo(title(b), ignoreCase = true) }
    }

    fun documents(items: List<Document>): List<Document> {
        val term = text.trim()
        return items.filter { doc ->
            includes(doc.collection, doc.tags) && (term.isEmpty() ||
                doc.tags.contains(term, true) || doc.collection.contains(term, true) || doc.notes.contains(term, true) ||
                doc.content.citation?.matches(term) == true || doc.revision.matches(term) ||
                (doc.changed && doc.content.original.matches(term)))
        }.arrange { it.revision.label }
    }

    fun bookmarks(items: List<SavedArticle>): List<SavedArticle> {
        val term = text.trim()
        return items.filter { item ->
            includes(item.collection, item.tags) && (term.isEmpty() ||
                item.collection.contains(term, true) || item.tags.contains(term, true) ||
                item.citation.matches(term) || item.notes.text.contains(term, true))
        }.arrange { it.citation.title }
    }
}
