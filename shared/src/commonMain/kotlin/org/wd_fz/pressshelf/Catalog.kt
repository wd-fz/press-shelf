package org.wd_fz.pressshelf

enum class FeedTopic(val label: String) {
    English("English"), School("School"), Sport("Sport & fitness"), Culture("Arts & history"),
    World("World"), Science("Science & tech"), Nature("Nature"), Custom("Custom"),
}

internal val primaryPublications = listOf(
    Publication(
        "explores", "Science News Explores", "https://www.snexplores.org/feed",
        "STEM, wildlife and the environment for younger readers",
        FeedTopic.Science,
    ),
    Publication(
        "smart-news", "Smithsonian Magazine · Smart News", "https://www.smithsonianmag.com/rss/smart-news/",
        "History, cultural heritage, archaeology and science",
        FeedTopic.Culture,
    ),
    Publication(
        "education", "The Conversation · Education", "https://theconversation.com/us/education/articles.atom",
        "School life, learning and society in the US",
        FeedTopic.School,
    ),
    Publication(
        "environment", "The Conversation · Environment", "https://theconversation.com/us/environment/articles.atom",
        "Environmental research and life on a changing planet",
        FeedTopic.Nature,
    ),
)

internal val supplementalPublications = listOf(
    Publication(
        "travel", "Smithsonian Magazine · Travel", "https://www.smithsonianmag.com/rss/travel/",
        "Optional journeys, local food and places to visit",
        FeedTopic.World,
    ),
    Publication(
        "arts", "The Conversation · Arts & Culture", "https://theconversation.com/us/arts/articles.atom",
        "Optional music, arts and cultural life in the US",
        FeedTopic.Culture,
    ),
)

private val advancedReading = listOf(
    Publication(
        "knowable", "Knowable Magazine", "https://knowablemagazine.org/rss",
        "Optional advanced science reading",
        FeedTopic.Science,
    ),
)

private val additionalPublications = listOf(
    Publication(
        "news-in-levels", "News in Levels",
        "https://www.newsinlevels.com/feed/",
        "Current events in graded English for different reading levels",
        FeedTopic.English,
    ),
    Publication(
        "breaking-news-english", "Breaking News English",
        "https://breakingnewsenglish.com/rss.xml",
        "Short news lessons, vocabulary and listening practice",
        FeedTopic.English,
    ),
    Publication(
        "bbc-english", "BBC · 6 Minute English",
        "https://podcasts.files.bbci.co.uk/p02pc9tn.rss",
        "Everyday English, listening and conversation topics",
        FeedTopic.English,
    ),
    Publication(
        "word-of-the-day", "Merriam-Webster · Word of the Day",
        "https://www.merriam-webster.com/wotd/feed/rss2",
        "English vocabulary, word origins and examples",
        FeedTopic.English,
    ),
    Publication(
        "grammarphobia", "Grammarphobia",
        "https://grammarphobia.com/blog/feed",
        "English grammar, idioms and language history",
        FeedTopic.English,
    ),
    Publication(
        "news-for-kids", "NewsForKids.net",
        "https://newsforkids.net/feed/",
        "World news explained for younger readers",
        FeedTopic.School,
    ),
    Publication(
        "nat-geo-kids", "National Geographic Kids",
        "https://www.natgeokids.com/uk/feed/",
        "Animals, geography and nature for younger readers",
        FeedTopic.School,
    ),
    Publication(
        "bbc-education", "BBC News · Education",
        "https://feeds.bbci.co.uk/news/education/rss.xml",
        "Teenage life, schools and learning in the UK",
        FeedTopic.School,
    ),
    Publication(
        "bbc-sport", "BBC Sport",
        "https://feeds.bbci.co.uk/sport/rss.xml",
        "Sports news, competition and athletes",
        FeedTopic.Sport,
    ),
    Publication(
        "sports-medicine", "ScienceDaily · Sports Medicine",
        "https://www.sciencedaily.com/rss/health_medicine/sports_medicine.xml",
        "Sports and fitness research, exercise and injury prevention",
        FeedTopic.Sport,
    ),
    Publication(
        "language-acquisition", "ScienceDaily · Language Acquisition",
        "https://www.sciencedaily.com/rss/mind_brain/language_acquisition.xml",
        "Bilingualism, reading and how children learn languages",
        FeedTopic.English,
    ),
    Publication(
        "npr-music", "NPR · Music",
        "https://feeds.npr.org/1039/rss.xml",
        "Musicians, concerts, albums and interviews",
        FeedTopic.Culture,
    ),
    Publication(
        "npr-books", "NPR · Books",
        "https://feeds.npr.org/1032/rss.xml",
        "Authors, novels and literary criticism",
        FeedTopic.Culture,
    ),
    Publication(
        "loc-music", "Library of Congress · In the Muse",
        "https://blogs.loc.gov/music/feed/",
        "Music, theatre and performing arts archives",
        FeedTopic.Culture,
    ),
    Publication(
        "colossal", "Colossal",
        "https://www.thisiscolossal.com/feed/",
        "Visual arts, design, photography and architecture",
        FeedTopic.Culture,
    ),
    Publication(
        "smithsonian-history", "Smithsonian Magazine · History",
        "https://www.smithsonianmag.com/rss/history/",
        "Historic events, traditions and cultural heritage",
        FeedTopic.Culture,
    ),
    Publication(
        "world-history", "World History Encyclopedia",
        "https://www.worldhistory.org/rss/",
        "Ancient civilizations, archaeology and historical places",
        FeedTopic.Culture,
    ),
    Publication(
        "archaeology-news", "Archaeology News Online Magazine",
        "https://archaeologymag.com/feed/",
        "Ancient Egypt, museum collections and archaeological discoveries",
        FeedTopic.Culture,
    ),
    Publication(
        "un-education", "UN News · Culture and Education",
        "https://news.un.org/feed/subscribe/en/news/topic/culture-and-education/feed/rss.xml",
        "World heritage, education and international cooperation",
        FeedTopic.World,
    ),
    Publication(
        "global-voices", "Global Voices",
        "https://globalvoices.org/feed/",
        "Local perspectives on languages, cultures and society worldwide",
        FeedTopic.World,
    ),
    Publication(
        "our-world-in-data", "Our World in Data",
        "https://ourworldindata.org/atom.xml",
        "Global trends in health, living standards and the environment",
        FeedTopic.World,
    ),
    Publication(
        "mit-ai", "MIT News · Artificial Intelligence",
        "https://news.mit.edu/rss/topic/artificial-intelligence2",
        "AI, computing and its uses in education and daily life",
        FeedTopic.Science,
    ),
    Publication(
        "bbc-tech", "BBC News · Technology",
        "https://feeds.bbci.co.uk/news/technology/rss.xml",
        "The internet, digital life and emerging technology",
        FeedTopic.Science,
    ),
    Publication(
        "nasa-iss", "NASA · International Space Station",
        "https://www.nasa.gov/blogs/spacestation/feed/",
        "Space exploration, astronauts and experiments in orbit",
        FeedTopic.Science,
    ),
    Publication(
        "space-exploration", "ScienceDaily · Space Exploration",
        "https://www.sciencedaily.com/rss/space_time/space_exploration.xml",
        "Space missions, planets, telescopes and astronomy",
        FeedTopic.Science,
    ),
    Publication(
        "mongabay", "Mongabay",
        "https://news.mongabay.com/feed/",
        "Wildlife protection, biodiversity and forest conservation",
        FeedTopic.Nature,
    ),
    Publication(
        "oceana", "Oceana",
        "https://oceana.org/feed/",
        "Ocean life, marine conservation and sustainable fishing",
        FeedTopic.Nature,
    ),
    Publication(
        "marine-biology", "ScienceDaily · Marine Biology",
        "https://www.sciencedaily.com/rss/plants_animals/marine_biology.xml",
        "Ocean life, coral reefs and marine research",
        FeedTopic.Nature,
    ),
    Publication(
        "natural-disasters", "ScienceDaily · Natural Disasters",
        "https://www.sciencedaily.com/rss/earth_climate/natural_disasters.xml",
        "Earthquakes, floods, storms and disaster preparedness",
        FeedTopic.Nature,
    ),
    Publication(
        "un-climate", "UN News · Climate Change",
        "https://news.un.org/feed/subscribe/en/news/topic/climate-change/feed/rss.xml",
        "Climate change, extreme weather and international action",
        FeedTopic.Nature,
    ),
    Publication(
        "earth-org", "Earth.Org",
        "https://earth.org/feed/",
        "Climate, energy, pollution and sustainability",
        FeedTopic.Nature,
    ),
)

// Keep the original order on both existing and newly created libraries.
val publications = primaryPublications + advancedReading + supplementalPublications + additionalPublications
internal val publicationsById = publications.associateBy { it.id }
