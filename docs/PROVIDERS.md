# Search coverage and text permissions

## Keyless probes

The [15-query check](ARCHIVE-CHECK.md) refreshes the default feeds in a new temporary database, then searches the local index and all six archives. It opens the top five ranked results per topic and records every outcome. Local and remote counts precede cross-provider deduplication. The additional catalog check requests the first indexed result from each subscription in a separate library. Rankings, coverage and publisher pages change over time.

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

## Article reader

Selecting a result from an archive, a preset or custom feed, a bookmark or Brave tries the public page on demand. [ArticleRequest.kt](../shared/src/commonMain/kotlin/org/wd_fz/pressshelf/ArticleRequest.kt) uses a separate client with a 24-second overall deadline, up to five requests and a 4 MiB response limit. It tries legacy HTTP links over HTTPS, validates each redirect and rejects private addresses and downgrades. No site credentials, search tokens, scripts, subresources or third-party reader services are needed.

[ArticleBody.kt](../shared/src/jvmSharedMain/kotlin/org/wd_fz/pressshelf/ArticleBody.kt) removes common navigation, ads, embeds and controls. It scores containers using markup, prose length, punctuation, link density and distance from the paragraphs. The reader retains ordered headings, paragraphs, lists, inline formatting and web links. [Reader.kt](../shared/src/jvmSharedMain/kotlin/org/wd_fz/pressshelf/Reader.kt) combines the search citation with page metadata and can use a public structured article body if the visible page lacks prose. The app does not compare article text to a stored digest.

Some VPNs return synthetic DNS answers in the 198.18.0.0/15 range. From 2.0.2 the reader can route a public publisher hostname through that range, retaining the original HTTPS hostname for certificate verification. A URL or redirect that explicitly names a numeric address in that range remains blocked. Private, loopback and link-local DNS answers are filtered. The app does not query a separate DNS provider.

Short text, synopsis pages, pagination, a matching feed preview and other truncation signals can trigger **Partial preview**. A restricted response, an access challenge, an unsupported format or a page without readable text offers the publisher link. Automatic extraction can miss text, include unrelated copy or misclassify a short post. Check the original before relying on completeness.

| Action | What happens |
| --- | --- |
| Read | The app renders text in memory when it can extract it. Opening a result does not add an offline copy. |
| Bookmark | The library retains the source link, citation and notes. |
| Save → Original only | Confirm permission to store and export the unchanged article. Notes stay separate. |
| Save → Editable copy | Confirm permission to store, adapt and export the article. The original remains separate from edits. |
| Partial or unavailable | Retry or open the source. Only bookmarking is available for the link. |
| Existing Saved article | Opens locally with its existing permissions, original and revision. |

A public article does not automatically grant reuse rights. Check the author, license, third-party material, attribution, permitted changes and distribution method. For example, see the [Conversation guidelines](https://theconversation.com/global/republishing-guidelines), [Knowable guidelines](https://knowablemagazine.org/republish) and [Mongabay terms](https://news.mongabay.com/copyright/creative-commons/). PressShelf cannot satisfy custom republication requirements such as logos or tracking code.

[Brave Search](https://api-dashboard.search.brave.com/documentation/services/web-search) is optional. The token is passed only to the fixed API host over HTTPS. Each manual, rate-limited request targets the public domain you enter. The domain can be outside the catalog and your subscriptions. No shared key or paid calls were used in the audit. The browser fallback launches a site query directly. Neither the app nor a PressShelf server scrapes search-engine result pages.

## Reproduction

Run `./gradlew :shared:archiveCheck -PallFeeds=true` to regenerate the ranked topic and feed report. The normal app never runs that diagnostic or requests bodies during feed indexing.

The separate offline audit takes the first five results of each of three live archive searches, deduplicates by canonical link, checks that unsaved text is read-only and simulates authorized imports in a temporary library. It closes the client, reopens the database, compares the original and every ordered block, checks DOCX export and restores the backup to a second file. Publisher content stays out of test reports and installers.

- On the JVM set `PRESSSHELF_READER_AUDIT=true` for `./gradlew :shared:jvmTest --tests "*LiveReaderTest*" --rerun`. Inspect `shared/build/reports/readers.txt`.
- On Android use `./gradlew :shared:connectedAndroidDeviceTest -Pandroid.testInstrumentationRunnerArguments.auditReaders=true`. Inspect the `ReaderAudit` tag in logcat.
- Network failures are reported independently from deterministic assertions. Check the actual result count and publishers in each run.
