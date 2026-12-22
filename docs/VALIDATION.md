# Verification record

## 2.1.0 launcher, Saved and article editing

- On Android 8 the adaptive book icon appeared in the launcher at app-drawer size. The installed app test renders the adaptive icon and checks the vector layers. On Android 13 and later it also checks the silhouette and transparent spine and ribbon. The [preview sheet](images/android-launcher.png) illustrates sample launcher masks and tints.
- The local build passed 60 shared JVM tests and 15 desktop tests, including phone and split layouts. With live checks enabled, **Music** opened [a Global Voices article about Casablanca](https://globalvoices.org/2026/09/13/as-casablancas-music-scene-grows-its-musicians-struggle/) with 35 blocks. All 15 samples from Archaeology News, Global Voices, NASA and Science News Explores passed the reader audit. Publisher availability and ranking can change.
- The Android 8 emulator exercised offline bookmark organization, import rollback, backup restoration, automatic and explicit saves, finding and styling the second occurrence, undo, reopening an editor and exporting. Both Android lint variants completed with zero errors.
- A v2.0.2 APK on a disposable Android 8 emulator saved a typed article with an empty original and a nonempty revision. The new reader uses the saved personal text as a recovery point. Tests also cover reopening a previously empty draft and completing it after the first save.
- Microsoft Open XML SDK validation reported zero issues for both DOCX samples. LibreOffice Writer rendered both pairs of numbered paragraphs as 1, 2. The sourced article retained two links, credit and notes. The offline sample displayed Chinese characters and a plant emoji. Interactive Word, WPS and physical device checks remain in the [field checklist](PILOT.md).

## 2.0.2 background scheduling and connectivity

- The [Android 16 regression run](https://github.com/wd-fz/press-shelf/actions/runs/51016279532) on unmodified v2.0.1 application code reproduced a SecurityException at the unmetered JobScheduler request. The signed v2.0.1 manifest lacked ACCESS_NETWORK_STATE. The new tests cover the settings switch, recreation, interval changes, cancellation, and a system that refuses job scheduling. The signed upgrade check also starts the app with background refresh already enabled.
- With a simulated DNS table, the installed v2.0.1 library accepted 198.18.0.22 and 198.19.255.3 at search time but threw UnknownHostException in the reader. The corrected resolver accepts both for hostnames and continues to reject loopback, private destinations and numeric URLs in the synthetic range. A test socket simulated the route from a synthetic DNS answer for [blogs.loc.gov](https://blogs.loc.gov/music/2026/11/the-mad-song-mystery-collectors-catalogs-and-restoration-music/) through the development proxy. The previous resolver failed before connecting. The updated one let OkHttp validate HTTPS and receive a 200 response. The reader extracted nine blocks and matched the first paragraph. This test simulates a route without depending on a specific VPN app.
- An Android 8 emulator configured for the development network searched for **Music** using the published v2.0.1 APK. The Global Voices result opened. Disconnecting the network left a Library of Congress article in the local results, but opening it showed the generic error. Restoring the connection and selecting **Retry full text** showed the original first paragraph. The app used normal HTTPS verification throughout. The updated build passed all 20 targeted reader, cancellation and network tests and both background schedule tests on this emulator.
- The local JVM suite passed 48 tests. The desktop suite passed 13. A separate live reader audit verified 15 of 15 ranked hits through offline reopen, export and backup recovery.
- The [2.0.2 live search check](ARCHIVE-CHECK.md) started with 518 indexed links from 12 default feeds. The top five results for each of 15 queries yielded 73 readable and two partial articles. Checking the first result from each of the 38 feeds separately yielded 36 readable and two partial articles. No request failed in either sample.
- The [Android 16 and Windows run](https://github.com/wd-fz/press-shelf/actions/runs/51018087212) passed 42 shared and seven app tests on Android, verified all 15 live reader samples on both platforms and compared both exported DOCX files across platforms.

## 2.0.1 on-demand reader

On 2026-12-22 UTC, a fresh database indexed 523 links from the 12 default feeds before deduplication. The [2.0.1 report](https://github.com/wd-fz/press-shelf/blob/v2.0.1/docs/ARCHIVE-CHECK.md) lists every article selected by ranking. Readable is the extractor’s judgement. It cannot guarantee that every sentence is present or that the publisher permits redistribution.

| Development network | Results | Readable | Partial | Unavailable |
| --- | ---: | ---: | ---: | ---: |
| First five results across 15 topics | 75 | 73 | 2 | 0 |
| First indexed result from each feed, checked separately | 38 | 36 | 2 | 0 |

- Both partial topic hits were short, single-paragraph Global Voices items. The separate catalog sample marked a BBC episode synopsis and a National Geographic Kids gift guide as partial.
- Compare opening and closing paragraphs, headings, source credit and links against the publisher page. During development the comparison exposed markup quirks including social-sharing layout classes surrounding the entire text, sidebar anchor IDs on section headings and a lead paragraph outside the main text container.
- An Android search also surfaced [Planets Over Egyptian Pyramid](https://science.nasa.gov/learning-resources/science-for-everyone/planets-over-egyptian-pyramid/). Links wrapping whole paragraphs caused the reader to include topic cards and flag an incomplete ending. The corrected reader returned the 1,033-character paragraph, its image credit and copyright notice, without the recommendation cards. The regression test uses a synthetic page with the same layout. A desktop UI check also searched for the full title, selected the NASA Science result and displayed the first paragraph from the three extracted blocks.
- A simulated Brave API response from a domain outside the catalog checked the domain filter, article opening and separation of the search token from the article request. No paid search was made.
- A separate [reader audit](PROVIDERS.md#reproduction) fetched 15 ranked results across Archaeology News, Global Voices, NASA and Science News Explores. All 15 passed temporary authorized-import simulation, offline reopen, document equality, DOCX export and backup restoration.
- The JVM suite passed 46 tests. The desktop suite passed 13, including a delayed provider overtaking ten earlier results and a live query for **Music** that opened the first result from Global Voices and displayed the first paragraph. The desktop UI also opened the top results for **Ancient Egypt** and **Climate change** in separate runs.
- The API 26 emulator passed all 17 targeted extraction, article and cancellation tests. Android debug and release lint reported zero errors. The Open XML SDK found zero validation issues in both sample documents.

### Custom feed searches

A separate empty library with default subscriptions off indexed 91 links from four custom feeds outside the catalog. Each query used a source filter. The first ranked hit opened in the same reader without a saved document or an API key.

| Custom feed | Query | Indexed | Hits | First result | Reader blocks |
| --- | --- | ---: | ---: | --- | ---: |
| [Mozilla](https://blog.mozilla.org/en/feed/) | resilience | 21 | 1 | [Policy agenda](https://blog.mozilla.org/en/mozilla/internet-policy/post-quantum-transition-policy-agenda/) | 22 |
| [Raspberry Pi](https://www.raspberrypi.com/news/feed/) | choir | 10 | 1 | [Pico relay choir](https://www.raspberrypi.com/news/raspberry-pi-pico-relay-choir/) | 10 |
| [WordPress](https://wordpress.org/news/feed/) | Ski Club | 10 | 1 | [Ski Club collection](https://wordpress.org/news/2026/12/wp-ski-club-collection/) | 12 |
| [EFF](https://www.eff.org/rss/updates.xml) | Copyright Office | 50 | 2 | [The Copyright Office belongs in a library](https://www.eff.org/deeplinks/2026/12/copyright-office-belongs-library-not-presidents-hands) | 9 |

## 2.0 redesign

The [hosted baseline](https://github.com/wd-fz/press-shelf/actions/runs/50993895731) installed the Windows MSI, ran Android 16 device tests, validated Open XML and compared six parts in each of two exported documents across platforms. Schema migration tests reproduce the v1.2.0 tables and triggers, including a damaged draft that rolls back. The production signing job checks upgrade in place on a disposable emulator.

Physical Android, school-network access, teacher evaluation, paid Brave requests and interactive Word and WPS opening need [field checks](PILOT.md).

## Historical evidence

**2026-12-21 · Pilot build.** This record covers the development network, local desktop tests, Android emulators and hosted Windows checks. It does not establish access on a specific school's network or classroom suitability. Use the [field checklist](PILOT.md) before a rollout.

## Discovery sample

The Kotlin preflight used the same feed parser, bundled FTS5 index and default suggestions as the app. The baseline ran at 14:37 UTC. The six-feed comparison ran at 14:36 UTC. Both used disposable, metadata-only libraries. The last column links to the two original pages sampled per feed and shows the HTTP status observed here.

| Final feed URL | Format | Unique entries | Newest UTC date | Sample GETs |
| --- | --- | ---: | --- | --- |
| [Science News Explores](https://www.snexplores.org/feed) | RSS | 20 | 2026-12-18 | [200](https://www.snexplores.org/article/ai-solved-riemann-proof-math-mystery) · [200](https://www.snexplores.org/article/materials-block-wi-fi-signal) |
| [Smithsonian Smart News](https://www.smithsonianmag.com/rss/smart-news/) | RSS | 255 | 2026-12-18 | [200](https://www.smithsonianmag.com/smart-news/researchers-went-looking-for-a-lost-air-force-jet-at-the-bottom-of-lake-superior-they-stumbled-on-a-145-year-old-shipwreck-instead-180990076/) · [200](https://www.smithsonianmag.com/smart-news/naked-mole-rats-just-got-weirder-the-wrinkly-hairless-critters-can-breathe-partly-through-their-skin-throughout-their-lives-180990075/) |
| [The Conversation US Education](https://theconversation.com/us/education/articles.atom) | Atom | 25 | 2026-12-18 | [200](https://theconversation.com/ai-can-help-humanity-but-not-without-the-humanities-295536) · [200](https://theconversation.com/the-next-great-teachers-may-already-be-in-the-classroom-how-colorado-is-cultivating-future-instructors-282220) |
| [The Conversation US Environment](https://theconversation.com/us/environment/articles.atom) | Atom | 25 | 2026-12-18 | [200](https://theconversation.com/what-drove-2026s-extraordinary-heat-and-storms-el-nino-is-only-part-of-the-answer-299417) · [200](https://theconversation.com/how-wildland-managers-in-us-and-europe-are-adapting-to-a-changing-climate-293416) |
| [Smithsonian Travel](https://www.smithsonianmag.com/rss/travel/) | RSS | 10 | 2026-12-02 | [200](https://www.smithsonianmag.com/travel/the-ten-best-books-about-travel-of-2026-180989915/) · [200](https://www.smithsonianmag.com/travel/you-cant-visit-norway-without-tasting-brown-cheese-180989951/) |
| [The Conversation US Arts & Culture](https://theconversation.com/us/arts/articles.atom) | Atom | 25 | 2026-12-18 | [200](https://theconversation.com/a-century-before-netflixs-the-body-pentecostal-women-were-among-serpent-handlings-fiercest-defenders-even-as-church-leaders-turned-against-it-298693) · [200](https://theconversation.com/detroit-said-goodbye-to-3-electronic-music-pioneers-in-2026-their-lives-reveal-the-community-behind-a-global-sound-299062) |
| [Knowable Magazine](https://knowablemagazine.org/rss), separate backup check | RSS | 20 | 2026-12-17 | [200](https://knowablemagazine.org/content/article/technology/2026/dna-in-air-could-help-solve-crimes) · [200](https://knowablemagazine.org/content/article/technology/2026/the-rise-of-autonomous-labs-in-materials-science) |

- **Baseline** — The first four feeds yielded 325 distinct URLs on both passes. Two feeds returned HTTP 304 on the second pass.
- **Extended** — Adding Travel and Arts & Culture yielded 359 distinct URLs on both passes. Three feeds returned HTTP 304. One URL appeared in more than one feed.
- **Limits** — The [initial research](PLAN.md#publication-sources) reported 256 Smart News entries and two HTTP 403 responses from Science News Explores. Results can change by time, client and network. A 200 response can still be a consent or sign-in page. No subscription starts enabled.

### Top-five review

For each query, we looked for two distinct articles among the first five with a direct connection to the lesson. The screen used titles and feed metadata. The four primary feeds had two plausible candidates for **13 of 15** queries. Travel had one clear match, and one of the two music results concerned insect sounds. With the two supplemental feeds, **15 of 15** had two plausible candidates. The 28 distinct article URLs in the pairs below each returned HTTP 200 here. An article can fit more than one topic.

The first two numeric columns count all hits. Each link in the final column names the candidate's rank in the six-feed results. These observations are a shortlist for teachers. **The classroom gate remains unscored** until a teacher checks actual access, reading level and permitted use.

| Query | Four feeds | Six feeds | Six-feed shortlist |
| --- | ---: | ---: | --- |
| Teenage Life | 10 | 11 | [2. School fashion](https://theconversation.com/whats-behind-the-bedazzling-mania-thats-taken-over-high-school-and-college-campuses-293928) · [3. Recess](https://theconversation.com/i-research-play-and-heres-why-recess-is-much-more-important-than-just-a-fun-break-294764) |
| Travelling Around | 7 | 9 | [1. Airport art](https://www.smithsonianmag.com/smart-news/can-ambitious-public-art-turn-air-travel-into-a-joy-this-new-york-city-airport-is-betting-67-million-that-it-can-180989973/) · [3. A coastal drive on Crete](https://www.smithsonianmag.com/travel/drive-along-coast-largest-greek-island-unfurls-2000-years-ancient-culture-channeling-bronze-age-tourist-180989830/) |
| Sports and Fitness | 3 | 3 | [1. Ski safety](https://theconversation.com/el-ninos-heavy-wet-snow-can-trigger-dangerous-avalanches-a-snow-scientist-explains-why-with-safety-tips-for-skiers-272854) · [2. A marathon in orbit](https://www.smithsonianmag.com/smart-news/an-astronaut-in-space-just-ran-an-earth-based-marathon-by-strapping-himself-to-a-treadmill-aboard-the-international-space-station-180989993/) |
| Natural Disasters | 11 | 11 | [1. Flooding and drought](https://theconversation.com/ancient-cahokia-was-transformed-amid-droughts-and-flooding-climate-change-is-reshaping-modern-communities-in-similar-ways-294435) · [4. Avalanches](https://theconversation.com/el-ninos-heavy-wet-snow-can-trigger-dangerous-avalanches-a-snow-scientist-explains-why-with-safety-tips-for-skiers-272854) |
| Languages Around the World | 4 | 4 | [1. What fluency means](https://theconversation.com/some-people-claim-to-speak-many-languages-but-what-does-it-really-mean-to-be-a-polyglot-297026) · [3. Language and the brain](https://www.smithsonianmag.com/smart-news/where-does-language-originate-in-the-brain-new-research-challenges-our-150-year-old-understanding-180989929/) |
| Cultural Heritage | 19 | 21 | [1. Cheesemaking traditions](https://www.smithsonianmag.com/smart-news/on-these-greek-islands-cheesemaking-is-life-itself-the-centuries-old-tradition-just-earned-a-spot-on-unesco-intangible-cultural-heritage-list-180989976/) · [5. Restoring Andean murals](https://www.smithsonianmag.com/smart-news/inside-bolivia-newly-restored-sistine-chapel-of-the-andes-centuries-old-murals-tell-biblical-stories-with-andean-imagery-180989925/) |
| Wildlife Protection | 13 | 13 | [1. A wildlife crossing](https://www.smithsonianmag.com/smart-news/the-worlds-largest-wildlife-bridge-opens-near-los-angeles-it-should-help-pumas-bounce-back-from-the-brink-of-local-extinction-180989982/) · [5. Right whale conservation](https://www.smithsonianmag.com/smart-news/the-north-atlantic-right-whale-population-has-shrunk-raising-concerns-about-the-future-of-the-critically-endangered-species-180989896/) |
| The Internet | 5 | 6 | [1. Internet art](https://www.smithsonianmag.com/smart-news/what-happens-when-internet-art-enters-the-physical-realm-a-new-exhibition-puts-25-years-of-digitial-works-into-a-giant-desktop-style-gallery-180990006/) · [2. Testing Wi-Fi signals](https://www.snexplores.org/article/materials-block-wi-fi-signal) |
| History and Traditions | 33 | 38 | [1. Cemetery history](https://theconversation.com/historic-cemeteries-show-more-than-names-they-reveal-hidden-and-forgotten-histories-of-people-across-the-us-292085) · [2. The Colosseum inscription](https://www.smithsonianmag.com/smart-news/for-centuries-a-lost-ghost-inscription-at-the-roman-colosseum-has-puzzled-historians-new-research-is-shedding-light-on-its-lost-message-180990062/) |
| Music | 2 | 8 | [2. AI music policies](https://theconversation.com/streaming-platforms-like-tidal-have-implemented-ai-music-bans-even-as-some-listeners-embrace-ai-generated-tracks-298325) · [3. Detroit's electronic musicians](https://theconversation.com/detroit-said-goodbye-to-3-electronic-music-pioneers-in-2026-their-lives-reveal-the-community-behind-a-global-sound-299062) |
| AI in schools | 9 | 10 | [1. School search tools](https://theconversation.com/no-ai-no-search-googles-announcement-gives-school-districts-a-tough-choice-297990) · [3. AI lesson plans](https://theconversation.com/many-teachers-use-ai-for-lesson-plans-which-rarely-suggest-meaningful-uses-of-technology-for-students-295229) |
| Climate change | 7 | 7 | [1. Climate and communities](https://theconversation.com/ancient-cahokia-was-transformed-amid-droughts-and-flooding-climate-change-is-reshaping-modern-communities-in-similar-ways-294435) · [2. El Niño](https://www.smithsonianmag.com/smart-news/human-caused-climate-change-made-this-years-record-breaking-super-el-nino-six-times-more-likely-computer-simulations-suggest-180989962/) |
| Space exploration | 23 | 23 | [1. Swift telescope](https://www.smithsonianmag.com/smart-news/after-observing-the-sky-for-22-years-a-beloved-nasa-space-telescope-is-expected-to-meet-a-fiery-death-this-week-180989796/) · [2. Roman telescope](https://www.smithsonianmag.com/smart-news/see-the-first-dazzling-images-snapped-by-nasas-nancy-grace-roman-space-telescope-which-is-still-en-route-to-its-final-destination-180989997/) |
| Ocean life | 8 | 8 | [1. Jellyfish](https://www.smithsonianmag.com/smart-news/heres-how-this-immortal-jellyfish-can-revert-to-a-younger-form-theoretically-allowing-it-to-live-forever-180990059/) · [2. Coral reefs](https://www.smithsonianmag.com/smart-news/most-of-the-worlds-shallow-water-coral-reefs-have-been-deemed-critically-endangered-meaning-they-could-collapse-within-50-years-180989748/) |
| Ancient Egypt | 5 | 5 | [2. An Egyptian gallery](https://www.smithsonianmag.com/smart-news/philadelphia-penn-museum-overhauls-its-ancient-egyptian-gallery-to-humanize-the-ancient-egyptians-pharaohs-and-fishermen-alike-180990022/) · [4. Ancient pigments](https://www.smithsonianmag.com/smart-news/faded-over-millennia-the-intricately-carved-sandstone-walls-of-this-ancient-egyptian-shrine-will-see-color-once-again-180989808/) |

## Application and package checks

See [Build PressShelf](https://github.com/wd-fz/press-shelf/actions/workflows/packages.yml) for run-specific logs, signed test APKs, unsigned MSIs and reports. The [build guide](BUILDING.md) lists the local commands.

| Check | Evidence and boundary |
| --- | --- |
| JVM and desktop | 21 JVM tests covered parsing, recovery, ranking, filters, retention, validation, restart and upgrade behavior. Four Compose UI tests exercised the split view, the phone layout, delayed TXT imports across draft changes and creation of a pilot worksheet. |
| Windows | The Windows Server 2022 x64 runner installed the per-user MSI, confirmed the bundled JVM, ran the package fixture and found a responsive PressShelf window. Its test process had an empty `JAVA_HOME` and only Windows system directories in `PATH`. The build machine still had developer tools on disk. |
| Android | API 26 and API 36 x86-64 emulators ran 18 shared device tests and two application tests. They cover the same RSS, Atom, FTS5 and document fixtures, saving a bilingual lesson, activity recreation and file access through Android's content resolver. The pilot APK also launched on both versions. The [Android 8 welcome screen](images/android.png) shows the English interface on a Chinese system. The in-depth instrumentation targets the separate debug build. |
| Live desktop workflow | A packaged desktop runtime on Linux refreshed the primary feeds, searched Cultural Heritage, saved an article, wrote notes, reopened drafts and used native file dialogs. A later run with the six feeds and one broken subscription returned all 359 unique articles. The interface stayed in English with a Chinese JVM locale. |
| Live Android workflow | With three feeds selected, an API 26 emulator returned 301 results, retained its cache across a second refresh and found 14 results for `museum` after an offline restart. The English app used the Chinese system document picker to import TXT and create both types of DOCX. |
| Failure recovery | In the test environment, the outbound proxy required a trusted test CA. A desktop process using an unconfigured trust store reported certificate errors for all six feeds and retained 359 articles. The test CA was confined to the development setup and disposable emulator. Neither installer adds it or disables certificate checks. |

### Export integrity

The synthetic check uses a fictitious school publication and an original bilingual reading. Both exports contain five OOXML parts. The comparison checks their uncompressed bytes, which avoids ZIP timestamp and compression differences.

| Fixture | Paragraphs | External links | Expected content |
| --- | ---: | ---: | --- |
| `sourced.docx` | 14 | 1 | Author, publication, date, clickable URL, vocabulary and questions. The feed summary stays out. |
| `offline.docx` | 13 | 0 | English headings, paragraphs, Chinese text and an emoji. No source section. |

The Android 8 instrumentation outputs and the packaged Linux desktop outputs matched in all five parts per file. The [Windows and Android 16 comparison](https://github.com/wd-fz/press-shelf/actions/runs/50825589857) also matched in all five parts per file. Microsoft's Open XML SDK reader reported zero schema or hyperlink issues for both sets of documents. The workflow repeats the Windows and Android comparison on each build.

The two clients also produced four separate handouts through native pickers, one sourced and one fully offline per client. LibreOffice opened and rendered all four. Their extracted text preserved the English headings, Chinese characters, paragraph breaks and attribution. The Open XML SDK reported zero validation issues. The two offline exports from the same TXT had identical XML after matching their titles.

## Field checks still open

- Verify the feeds and original pages on the intended school network. Record the teacher's 15-query score and actual classroom feedback.
- Run the full workflow on clean Windows 10 and 11 x64 machines without development tools and on a physical Android device.
- Open all four native exports in both Microsoft Word and WPS Writer. Record repair prompts, layout, mixed-script text, links and attribution in the [pilot guide](PILOT.md). Structural validation and LibreOffice rendering cannot establish how those two applications behave.
- Use school-approved signing and distribution arrangements for deployment beyond a pilot.
