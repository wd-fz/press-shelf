package org.pressshelf

// Teachers can remove each expansion. Raw user text never becomes FTS syntax.
val textbookThemes = linkedMapOf(
    "Teenage Life" to listOf("teen", "teenagers", "adolescents", "students", "high school", "recess"),
    "Travelling Around" to listOf("travel", "tourism", "tourists", "visitors", "transportation", "journey", "airport"),
    "Sports and Fitness" to listOf("athletes", "exercise", "running", "Olympics", "workout", "football", "marathon", "skiers"),
    "Natural Disasters" to listOf("earthquake", "storm", "flood", "drought", "wildfire", "avalanche"),
    "Languages Around the World" to listOf("language", "linguistics", "bilingual", "polyglot", "translation"),
    "Cultural Heritage" to listOf("heritage", "museum", "archaeology", "artifacts", "restoration", "monument"),
    "Wildlife Protection" to listOf("endangered", "conservation", "extinction", "habitat", "biodiversity"),
    "The Internet" to listOf("social media", "online", "digital", "cybersecurity", "Wi-Fi", "Google"),
    "History and Traditions" to listOf("historian", "ancient", "medieval", "tradition", "festival", "historic"),
    "Music" to listOf("musician", "concert", "song", "choir", "orchestra", "composer", "flute", "piano"),
)

val pilotTopics = listOf("AI in schools", "Climate change", "Space exploration", "Ocean life", "Ancient Egypt")

private val related = textbookThemes + mapOf(
    "AI in schools" to listOf("artificial intelligence", "teachers", "classroom", "educational technology"),
    "Climate change" to listOf("global warming", "climate", "sea level", "emissions", "heat wave"),
    "Space exploration" to listOf("NASA", "spacecraft", "solar system", "Mars", "telescope", "astronaut"),
    "Ocean life" to listOf("marine", "deep sea", "coral", "whale", "shark", "jellyfish"),
    "Ancient Egypt" to listOf("Egyptian", "pharaoh", "pyramid", "mummy", "Nile"),
)

private val stop = setOf("an", "a", "and", "or", "the", "in", "on", "of", "at", "to", "for", "with", "around")
private val word = Regex("[\\p{L}\\p{N}]+")
private fun tokens(text: String) = word.findAll(text.lowercase()).map { it.value.take(64) }.take(16).toList()

enum class Period(val label: String, val days: Int?) {
    Any("Any date", null), Week("Past week", 7), Month("Past month", 30), Year("Past year", 365)
}

data class Search(
    val text: String = "",
    val omitted: Set<String> = emptySet(),
    val sourceId: String? = null,
    val period: Period = Period.Any,
    val use: Use? = null,
) {
    private val topic = related.keys.firstOrNull { it.equals(text.trim(), ignoreCase = true) }
    val suggestions get() = related[topic].orEmpty().filterNot { it in omitted }
    val hasFilters get() = sourceId != null || period != Period.Any || use != null

    fun typing(value: String) = copy(text = value.take(256), omitted = emptySet())

    // A known unit name is a phrase. Don't let generic words like "life" or
    // "world" swamp its synonyms. Other queries match any significant word.
    internal fun match(): String {
        val words = tokens(text)
        val original = if (topic in textbookThemes) listOf(words.joinToString(" ")) else
            words.filterNot { it in stop }.ifEmpty { words }
        return (original + suggestions.map { tokens(it).joinToString(" ") })
            .filter { it.isNotBlank() }.distinct()
            .joinToString(" OR ") { "\"$it\"" }
    }

    internal fun titlePhrase() = tokens(text).joinToString(" ")
}
