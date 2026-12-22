package org.wd_fz.pressshelf

internal val Revision.textLength: Long
    get() = blocks.sumOf { it.text.length.toLong() } + (blocks.size - 1).coerceAtLeast(0)

// Compose and Mark both use UTF-16 offsets. Paragraph breaks count towards
// positions, but a literal match cannot span two independently styled blocks.
internal class ArticleMatches(
    private val revision: Revision,
    val term: String,
    matchCase: Boolean = false,
) {
    private var starts = IntArray(16)
    var count = 0
        private set

    init {
        if (term.isNotBlank() && '\n' !in term && '\r' !in term) {
            var base = 0
            for (block in revision.blocks) {
                var from = 0
                while (from <= block.text.length - term.length) {
                    val at = block.text.indexOf(term, from, ignoreCase = !matchCase)
                    if (at < 0) break
                    if (count == starts.size) starts = starts.copyOf(count * 2)
                    starts[count++] = base + at
                    from = at + term.length
                }
                base += block.text.length + 1
            }
        }
    }

    operator fun get(index: Int): Int {
        require(index in 0 until count)
        return starts[index]
    }

    fun atOrAfter(offset: Int): Int {
        val result = starts.binarySearch(offset, 0, count)
        val next = if (result >= 0) result else -result - 1
        return if (next < count) next else 0
    }

    // Build each changed paragraph once. Map formatting boundaries against the
    // original text so a replacement containing the search term cannot match again.
    fun replace(value: String, only: Int? = null): Revision {
        if (count == 0) return revision
        require(only == null || only in 0 until count)
        if ('\n' in value || '\r' in value) throw UserError("Use a single line of replacement text.")
        val delta = value.length - term.length
        val limit = if (only == null) count else only + 1
        var next = only ?: 0
        if (revision.textLength + (limit - next).toLong() * delta > MAX_READING_CHARS)
            throw UserError("Replacement is too long.")
        var base = 0
        return revision.copy(blocks = revision.blocks.map { block ->
            val offset = base
            base += block.text.length + 1
            val first = next
            while (next < limit && starts[next] < base) next++
            if (first == next) return@map block
            val edited = buildString(block.text.length + (next - first) * delta) {
                var from = 0
                for (i in first until next) {
                    val at = starts[i] - offset
                    append(block.text, from, at)
                    append(value)
                    from = at + term.length
                }
                append(block.text, from, block.text.length)
            }
            fun moved(pos: Int): Int {
                if (delta == 0) return pos
                val found = starts.binarySearch(offset + pos, first, next)
                val before = if (found >= 0) found else -found - 1
                if (before > first) {
                    val last = starts[before - 1] - offset
                    if (pos < last + term.length) return last + (before - first - 1) * delta
                }
                return pos + (before - first) * delta
            }
            block.copy(text = edited, marks = block.marks.mapNotNull { mark ->
                val start = moved(mark.start)
                val end = moved(mark.end)
                if (start < end) mark.copy(start = start, end = end) else null
            })
        })
    }
}
