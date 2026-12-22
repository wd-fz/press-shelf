package org.wd_fz.pressshelf

// Metadata and reviewed body fingerprints only. Fetch one article on explicit open.
internal data class Reviewed(
    val article: Article, val endpoint: String, val fingerprint: String, val permission: Permission,
)

private fun nasa(id: Int, slug: String, title: String, date: String, hash: String): Reviewed {
    val citation = Citation(title, "NASA", "https://www.nasa.gov/learning-resources/for-kids-and-students/$slug/",
        "NASA STEM Team", date, "NASA educational text · https://www.nasa.gov/nasa-brand-center/images-and-media/")
    return Reviewed(Article("nasa", id.toString(), citation, "science space students"),
        "https://www.nasa.gov/wp-json/wp/v2/posts/$id?_fields=id,link,date_gmt,title,content,author", hash, Permission.Unchanged)
}

private fun noaa(slug: String, title: String, date: String, hash: String): Reviewed {
    val citation = Citation(title, "NOAA Ocean Facts", "https://oceanservice.noaa.gov/facts/$slug.html",
        "National Ocean Service", date, "NOAA educational text · https://www.noaa.gov/education/resource-collections/about")
    return Reviewed(Article("noaa", slug, citation, "ocean life wildlife marine science"), citation.url, hash, Permission.Adapt)
}

internal val reviewed = listOf(
    nasa(41304, "what-is-a-satellite-2", "What Is a Satellite?", "2014-02-12",
        "fe5adc9d90fde457cdeb97526b6cf38d24238fcf0fa2bd9e91d9d776bd6aa183"),
    nasa(41311, "what-are-climate-and-climate-change", "What Are Climate and Climate Change?", "2011-10-26",
        "f3a57278ff9f217a08656e1786f9102d81cd2f989c22303c418b4b21288a433c"),
    nasa(41322, "what-is-the-planet-mercury", "What Is the Planet Mercury?", "2011-03-30",
        "58e86182bf53fe6a95f8768c7f7a3b7a988556f73157f43149d437bd5255e496"),
    noaa("coral", "Are corals animals or plants?", "2018-10-29",
        "b8856a72c9cff05a23f9b054abf0e201b702ae87e4ad5c0ec6d323f51bdae155"),
    noaa("dolphin", "Are dolphins fish?", "2010-03-10",
        "35f190220f275d0ccd94c1894ab52c4bdbcf8c07ab26b742593cf13838e8b1ba"),
    noaa("glass-sponge", "What is a glass sponge?", "2018-10-05",
        "5b551e200329bddd2b3954a5ee5562cb71a7ceee49a95778bbe7d650d0e4feb9"),
    noaa("hurricanes-sea-life", "How do hurricanes affect sea life?", "2017-04-21",
        "11ff98c00f6a816bbd76f0597739207c893613efde07764d773169e26d815740"),
    noaa("jellyfish", "What are jellyfish made of?", "2010-04-12",
        "378afa57ef78bd91cf16ae75732bf0944f034e5e472a0756c010201c313fdc39"),
    noaa("kelp", "What is a kelp forest?", "2013-06-01",
        "2f97f7a590f87b91e76eca0d7d13ead40a4e72216b03a31b79749c0d29da4278"),
    noaa("ocean-species", "How Many Species Live in the Ocean?", "2019-03-14",
        "6e973ebcd740200c5429aab9fae5f7a911bcb020805802e842744e8ce503e527"),
    noaa("oceanblue", "Why is the ocean blue?", "2013-06-01",
        "6991ec54fdb8994e64344cac3b577615583e626d1b40019669e481389e5ee6d3"),
    noaa("oceanwater", "How much water is in the ocean?", "2018-10-22",
        "d6b1b04306cf6bb6860250d2714547d4ea68853268b119c8ffc2dadfd7c6f387"),
    noaa("plankton", "What are plankton?", "2020-03-27",
        "f2becce1312c39eddc3fc86b745be234a7a29e3fde40451c52ebac629f95c4bf"),
    noaa("seahorse", "How do seahorses differ from all other animals?", "2013-06-01",
        "5903441125254727a1874bf749d66fe3949bb559317fb24e4764e0bd3d452f8b"),
    noaa("sponge", "What is a sponge?", "2019-03-14",
        "8652a360a934039969b81677a97e9ab8731d207bc5e82284309aa17aed3e436c"),
).associateBy { it.article.citation.key }

internal fun reviewedMatches(request: Search): List<Article> {
    val term = request.text.trim()
    val tokens = (listOf(term) + request.suggestions).filter { it.length > 2 }
    return reviewed.values.map { it.article }.filter { item ->
        request.includes(item) && (term.isBlank() || tokens.any { item.citation.title.contains(it, true) ||
            item.citation.publisher.contains(it, true) || item.topics.contains(it, true) })
    }
}
