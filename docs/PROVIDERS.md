# Search coverage and text permissions

## Keyless probes

Development network, 2026-12-22 UTC. The [15-query run](ARCHIVE-CHECK.md) uses a new temporary database and starts the default feed update concurrently with the first search. Each topic shows local count at query time, remote counts by provider, and the five highest ranked candidates. Remote counts precede cross-provider deduplication and exclude the reviewed reading shortcuts. They are not estimates of total archive size.

The table compares two different terms, a nonsense control (`zzqxnohit184712`), unique additional hits on the second page for term A, and an older article missing from the ordinary feed. Counts are response sizes for the test requests. The dates are examples, not coverage guarantees.

| Provider | A / B | Hits A / B | Control | New page 2 | Older hit |
| --- | --- | --- | --- | --- | --- |
| NASA archive | climate / space | 1 / 5 | 0 | 1 | [2011 climate](https://www.nasa.gov/learning-resources/for-kids-and-students/what-are-climate-and-climate-change/) |
| NASA Science | mars / earth | 8 / 9 | 0 | 8 | [2019 Mars](https://science.nasa.gov/photojournal/a-water-ice-map-for-mars/) |
| Science News Explores | school / sports | 10 / 10 | 0 | 10 | [2019 chemistry](https://www.snexplores.org/article/cool-job-one-green-chemist-mining-zoo-dung-biological-helpers) |
| Global Voices | school / language | 10 / 10 | 0 | 10 | [2019 schools](https://globalvoices.org/2019/04/14/teenage-suicide-at-baku-school-directs-anger-towards-azerbaijans-broken-system/) |
| Archaeology News | egypt / festival | 10 / 10 | 0 | 10 | [2023 festival](https://archaeologymag.com/2023/08/evidence-of-a-british-festival-held-6500-years-ago/) |
| Teaching with the Library | history / music | 10 / 10 | 0 | 10 | [2025 reading](https://blogs.loc.gov/teachers/2025/09/announcing-american-stories-a-reading-road-trip/) |

The first five use the WordPress posts API with `search`, `per_page=10`, `page`, `orderby=relevance` and `_fields=id,date_gmt,link,title`. A before-2020 probe returned 1, 8, 10, 10 and 0 hits respectively. The NASA archive and NASA Science are separate from the ISS feed. The Library of Congress [search RSS](https://blogs.loc.gov/teachers/feed/?s=music) uses `s` and `paged`. Its JSON posts endpoint returned 401. For RSS the client filters dates within returned pages, so a filtered page can be empty and later pages can still match. Dates exclude undated web hits. The client limits publisher pages to 20, Brave pages to 5 and indexed hits to 500. A publisher may reject an out-of-range page.

The subscriptions do not receive queries. Their endpoints are independent of the search catalog. The default index selects Science News Explores, Smithsonian Smart News and Travel, BBC Education, Sport and Technology, Global Voices, Library of Congress Music, NASA ISS, UN Climate, Earth.Org and Archaeology News. Excerpts are off by default and removed when their snapshot rolls out. The feed list is a starting point, not a guarantee that any school may redistribute publisher material.

## Text editions

| Source | Native text and offline copy | Export | Adapt |
| --- | --- | --- | --- |
| [NASA STEM](https://www.nasa.gov/nasa-brand-center/images-and-media/) | Three individually reviewed educational posts, via the posts API | Original with credit and separate personal notes | Disabled as a conservative editorial choice |
| [NOAA Ocean Facts](https://www.noaa.gov/education/resource-collections/about) | Twelve National Ocean Service educational pages | Original or credited revision | Yes, for the reviewed government text |
| Other results, including other articles on those hosts | Original website, optional feed preview and bookmark | No automatic body export | No automatic body import |
| Personal or authorized text | Paste or TXT | Yes | Yes |

[Reviewed.kt](../shared/src/commonMain/kotlin/org/wd_fz/pressshelf/Reviewed.kt) lists exact metadata, original URLs, retrieval endpoints and SHA-256 fingerprints of ordered text paragraphs. [Reader.kt](../shared/src/jvmSharedMain/kotlin/org/wd_fz/pressshelf/Reader.kt) reads only the reviewed text elements. Captions, images, video, disclosures in navigation and sidebar widgets are outside the text edition. NASA posts must match their ID and URL, NOAA pages their headline. The reader rejects changed or truncated text even on HTTP 200. No generic web extraction is available. Date, author, source link and reuse context remain attached to the original. No endorsement is implied. Review local law and third-party rights before redistribution.

The [Conversation guidelines](https://theconversation.com/global/republishing-guidelines), [Knowable guidelines](https://knowablemagazine.org/republish) and [Mongabay terms](https://news.mongabay.com/copyright/creative-commons/) describe no-derivatives licensing with conditions. The general notices do not establish that a particular story, its contributors, required notices, images and distribution route are covered. Knowable also specifies a logo, linking, byline and closing notice. These sources remain browser and bookmark only. [Guardian](https://www.theguardian.com/open-platform/terms-and-conditions) is excluded from native aggregation.

[Brave Search](https://api-dashboard.search.brave.com/documentation/services/web-search) is optional. The token is passed only to the fixed API host over HTTPS. Requests are manual, domain-limited and throttled. No shared key or paid calls were used in the audit. The browser fallback launches a site query directly. Neither the app nor a PressShelf server scrapes search-engine result pages.

## Reproduction

Run `./gradlew :shared:archiveCheck` for the topic report. Set `PRESSSHELF_READER_AUDIT=true` for `:shared:jvmTest --rerun-tasks` to fetch the reviewed text into a disposable database, close the HTTP client, reopen offline, compare every block, export, back up and restore to a second file. The equivalent device test accepts `-Pandroid.testInstrumentationRunnerArguments.auditReaders=true`. Inspect the **Verified** counts in `shared/build/reports/readers.txt` and Android logcat tag `ReaderAudit`. Network availability and editorial changes are reported separately from deterministic correctness assertions. The live audit never writes an article pack to an installer or report.
