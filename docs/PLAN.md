# PressShelf Development Plan

PressShelf is a local-first tool for finding English-language articles for high school reading lessons. Search by topic or textbook unit, collect useful articles, and turn selected material into a handout when needed. **Search never creates a document. DOCX export also works without searching or going online.**

**Pilot status · 2026-12-21.** Windows MSI and Android APK builds are available from [Build PressShelf](https://github.com/wd-fz/press-shelf/actions/workflows/packages.yml). The [verification record](VALIDATION.md) distinguishes automated and hands-on results from the [field checks](PILOT.md) that still require the intended school and devices. See the [README](../README.md) for setup and usage.

## First release

- Windows 10/11 x64 (MSI with a bundled runtime) and Android 8.0+ (APK, minimum API 26). The minimum was exercised on an emulator. Physical-device sign-off remains open.
- English README and app UI, including labels, empty states, errors, and the default handout template. Keep article content in its original language; system file pickers follow the OS language.
- No web app, server, account, required API key, or preloaded articles. Each device keeps its own local cache and drafts. Cross-device sync is out of scope.

## User workflow

1. Open **Sources**, select subscriptions, and choose **Refresh sources**. Explain the difference between an empty library and a query with no matches.
2. Search for a topic such as **Teenage Life** or **Cultural Heritage**. Offer removable query suggestions, and filter by source, date, and available use. Each result shows the title, publisher, date, permitted snippet, and source link.
3. Open the original article or add it to **Saved articles**. Add an original introduction, vocabulary notes, or discussion questions without changing the source article. A link-only result can contribute a citation, not a copy of its body.
4. Start a handout from saved items, or use **New handout** to paste or import your own text. Save the draft locally and choose **Export to DOCX** only when needed.

## Publication sources

Ship source configurations, not article content. Start with these complementary publications:

| Publication | Coverage | Subscription |
| --- | --- | --- |
| Science News Explores | Student-friendly STEM, wildlife, and environment | [RSS](https://www.snexplores.org/feed) · [Publisher guidance and permissions](https://www.snexplores.org/subscription-info) |
| Smithsonian Magazine / Smart News | History, cultural heritage, archaeological discoveries, and science | [Smart News RSS](https://www.smithsonianmag.com/rss/smart-news/) · [Publisher directory](https://www.smithsonianmag.com/rss/) |
| The Conversation (US) | Education, school life, society, and the environment | [Education Atom](https://theconversation.com/us/education/articles.atom) · [Environment Atom](https://theconversation.com/us/environment/articles.atom) · [Publisher directory](https://theconversation.com/global/feeds) |

Two optional subscriptions from the same publishers address gaps seen in the [discovery sample](VALIDATION.md#discovery-sample). [Smithsonian Travel](https://www.smithsonianmag.com/rss/travel/) supplements travel searches and [The Conversation Arts & Culture](https://theconversation.com/us/arts/articles.atom) supplements music searches. They start off alongside all other feeds.

[Knowable Magazine](https://knowablemagazine.org/rss) is a backup for advanced science reading; check its [usage terms for educators](https://knowablemagazine.org/science-teacher-resources). The [Guardian Content API](https://open-platform.theguardian.com/documentation/search) is a later option for historical or long-tail searches. It requires a key and has [retention restrictions](https://www.theguardian.com/open-platform/terms-and-conditions); it is not part of the permanent offline index or a first-release dependency.

**Initial preflight (2026-12-21).** The research environment parsed 256 RSS items from Smart News, 20 from Science News Explores, and 25 Atom entries from each listed The Conversation feed. Two sampled article links each returned HTTP 200 for Smithsonian and The Conversation, while two Science News Explores links returned HTTP 403 in that environment. These checks do not establish school-network access, device compatibility, or reuse rights. Enable a source by default only after checking its feed and original links on the intended network and devices. The [later application run](VALIDATION.md#discovery-sample) records a second observation with different responses.

Default to permitted metadata and source links. Track attribution, retention and reuse at article level; if rights are unclear, do not import the body. A feed or free-to-read article is not a license to edit or distribute it. [The Conversation's republication rules](https://theconversation.com/global/republishing-guidelines), for example, restrict editing. Do not use article scraping to replace an unavailable feed.

## Architecture

- **Clients:** Kotlin Multiplatform, [Compose Multiplatform](https://kotlinlang.org/docs/multiplatform/compose-compatibility-and-versioning.html), and [Miuix](https://compose-miuix-ui.github.io/miuix/guide/multiplatform). Share models, search, draft rules, rights checks, and most UI. Use a split view on Windows and list-to-detail navigation on Android.
- **Feed ingestion:** Use Ktor Client with RSS/Atom parsers verified on both runtimes. Apply independent timeouts and conditional requests when validators are available. Disable external XML entities, bound response sizes, and never execute feed HTML. Retain the last successful cache when refresh fails.
- **Local search:** Validate FTS5 on both targets using a bundled SQLite driver as the first candidate. Normalize entries, track updates by source and GUID, and deduplicate by canonical article URL. Rank titles and topic matches ahead of recency. Store drafts and user notes separately from the refreshable cache.
- **Export:** Use a shared structured handout model and verify the same minimal DOCX output on both platforms. Save through a Windows file dialog or the [Android system document picker](https://developer.android.com/training/data-storage/shared/documents-files#create-file). DOCX is an export format, not draft storage. Word round-trip editing and Office automation are out of scope.

## Milestones and acceptance checks

### 1. Validate discovery before building the full app

- Confirm at least two complementary publication feeds and sampled article links on the target school network. Log the final URL, feed type, entry count, newest date, and failures; distinguish unavailable, stale, and irrelevant results.
- Search 10 textbook themes and five free-form topics. Proposed release gate: at least 10 of 15 queries return two classroom-appropriate results among the first five. If the source mix fails, replace weak sources first. Evaluate a licensed search API only if the remaining gap is older or very specific articles.

### 2. Build the installable search workflow

- Implement source settings, feed refresh, local indexing, results, and open-original. Allow custom RSS/Atom URLs and manually saved citations.
- On both platforms, verify that a second refresh does not duplicate results, one broken feed does not block other sources, and cached search still works offline. Run a packaged FTS5 query against the same synthetic fixture on both targets.

### 3. Complete saving, editing, and DOCX export

- Save selected items and drafts across restarts. Support original notes, manual TXT import or paste, and a standalone export path.
- On each target, export a sourced handout and a second handout made entirely offline. Open both exports in Word and WPS without repair prompts. Verify English headings, mixed-language text, paragraphs, hyperlinks, and attribution. Link-only items must not leak original article bodies into documents.

### 4. Package and pilot

- Install the MSI on a Windows computer without development tools or a separate Java installation. Install the APK on a physical Android device. Run the refresh-to-export workflow on both and verify English app strings on a non-English system.
- Ship the MSI, APK, English setup/build instructions, supported source list, and troubleshooting notes. Use a short classroom pilot to determine whether the next improvement should be source coverage, ranking, or editing.
