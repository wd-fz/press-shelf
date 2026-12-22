# PressShelf Development Plan

**Status:** Implementation and validation in [PR #6](https://github.com/wd-fz/press-shelf/pull/6) after [v1.2.0](https://github.com/wd-fz/press-shelf/releases/tag/v1.2.0). Existing releases and test evidence are documented in [VALIDATION.md](VALIDATION.md); this plan does not claim the redesign has shipped.

## Product direction

PressShelf should feel like an online English publication search engine, not an RSS reader or lesson-plan generator. **Search → Read → Save → Edit → Export DOCX.** The local subscription index runs automatically behind the scenes. Windows and Android remain equal targets, with Kotlin Multiplatform, Compose Multiplatform and Miuix. Deliver English UI and documentation. No Web edition, required API key, account, hosted backend or bundled article pack.

This plan supersedes the earlier metadata-first and handout-first workflow.

## 1. User experience

- **Search** is the home screen. A prominent query field with optional topic/date/publisher filters immediately searches the local index and approved remote providers concurrently. Results appear progressively in one deduplicated ranked list. Users need not select sources, click Refresh or switch to an Online mode before searching. Show unobtrusive online status and provider failures. Explain that queries go to enabled providers; allow disabling online requests.

- **Article** opens a distraction-free full-text reader with title, author, date, source, reading settings and persistent Save, Edit, Export DOCX and Open original actions. Clearly distinguish complete text, partial preview and an unavailable body; offer ordinary publisher-page viewing when native text is unavailable.

- **Saved** contains actual offline articles, not just links. Save retrieves and persists complete text and its citation when the source permits. Display Saved only after content is stored. If the body cannot be saved, offer a separate Bookmark/Read later action rather than pretending it is an offline article. Support search, tags, collections and last-edited time.

- **Editor** is a full article-centered workspace with rich text, headings, bold, italic, underline, lists, links, paragraph reordering, find/replace, undo/redo, autosave and restore original. Separate the unchanged original from edited revisions; notes and annotations are optional. Use phone-friendly selection and toolbars on Android, keyboard shortcuts on Windows.

- **Export DOCX** directly saves the current article or chosen revision via the platform file picker. Default filename is the title, with sensible styling and margins, author, publication date, source link and applicable credit. Formatting choices are optional. No student name, course, questions or mandatory handout form.

- **Settings** are for changing publishers, refresh schedule, cache, optional search providers/credentials and reading preferences. Remove Handouts as a feature: no navigation item, handout builder, classroom-specific form, or handout-only DOCX template. The article editor is the only document editing workflow. A New article action supports standalone paste/TXT import and direct export.

- **Offline**: search the retained local index, read Saved articles, edit and export without Internet. Show that remote results are unavailable instead of implying full archive coverage.

## 2. Online aggregation

Introduce a common SearchProvider interface (query, date interval, source, cursor/page, normalized results, coverage and error status). Keep the existing 38 source presets but allow distinct search and subscription endpoints.

- **Search RSS/Atom**: query-capable feeds are the preferred keyless transport where available. [WordPress supports search-result feeds](https://developer.wordpress.org/reference/functions/get_search_feed_link/), but each publisher's actual implementation must be tested. Check two different relevant terms, a nonsense term, at least one older hit absent from the ordinary feed, and pagination/date support where claimed. Never assume adding a query parameter changes a fixed feed.

- **Publisher API**: add verified keyless structured archives. The [NASA dated posts query](https://www.nasa.gov/wp-json/wp/v2/posts?search=climate&before=2024-01-01T00%3A00%3A00&per_page=3&orderby=relevance&_fields=id,date_gmt,link,title) returned a student-facing text from 2011. Label this NASA archive, not the historical ISS feed. Probe other education, culture and lifestyle publishers before presenting search as a broad aggregation engine.

- **Optional cross-site search API**: allow user-configured providers such as [Brave](https://api-dashboard.search.brave.com/documentation/services/web-search) with permitted domain filters, rate/cost controls and securely stored local credentials. Never ship a shared key. The [Guardian terms](https://www.theguardian.com/open-platform/terms-and-conditions) restrict content lifecycle and use; do not make it an in-app provider until the particular native aggregation use is covered.

- **Search more** opens publisher-native search or a domain-restricted query in the system browser for providers without a verified structured interface. This is a fallback, not an internally aggregated result list. No scraping of search-engine result pages.

Merge results progressively using normalized canonical URLs, conservative deduplication and provider rank plus direct title/topic relevance. Keep pagination, timeouts, throttling, cancellation and errors independent per provider. New queries cancel outdated work. Remote failures must not hide local or other remote results. Keep temporary search results separate from subscription snapshots and persistent Saved content. Fetch bodies only on demand; a search must not create drafts or documents.

## 3. Automatic local indexing

The [v1.2.0 feed record](https://github.com/wd-fz/press-shelf/blob/v1.2.0/docs/FEEDS.md) reports 1,555 distinct links from 38 feeds. The current [Library implementation](https://github.com/wd-fz/press-shelf/blob/v1.2.0/shared/src/commonMain/kotlin/org/wd_fz/pressshelf/Library.kt#L169-L203) deletes entries missing from the latest snapshot. Replace this with incremental retention of metadata where permitted.

- Enable a reviewed default set of complementary subscriptions on new installs, without first-run source selection. Start initial refresh automatically in the background while the search screen is usable. Preserve users' explicit opt-outs during migration.

- Refresh due sources on foreground launch and periodically while the app is running (proposed default six hours); use OS-aware optional background scheduling on Android and respect network/battery constraints. Manual refresh is available but unnecessary for normal use.

- Upsert by source/GUID and canonical URL. Track firstSeen, lastSeen, publication date and retention policy. Preserve older indexed articles when they roll out of RSS. Deduplicate and update the FTS5 index transactionally. Offer retention/storage controls within publisher limits, and expiry where required.

- Preserve the last good cache on errors or empty/invalid feed responses; retain ETag/Last-Modified and bounded concurrency/response sizes. Do not bulk-download full article bodies when refreshing indexes. Cache cleanup never deletes independent saved text or user revisions.

## 4. Article content and editor architecture

**Acquisition.** Opening a result retrieves full permitted text from a verified RSS content field, publisher API, or source-specific HTML extraction where allowed. Retain ordered headings, paragraphs and links; strip navigation, ads, scripts and embeds; exclude third-party photos by default. Verify completeness, not just HTTP success. Use bounded requests, cancellation and safe redirects. The current [FeedParser](https://github.com/wd-fz/press-shelf/blob/v1.2.0/shared/src/jvmSharedMain/kotlin/org/wd_fz/pressshelf/FeedParser.kt) deliberately discards RSS/Atom full-content fields; add a separate body retrieval path without making subscription refresh download bodies.

**Native and original views.** Render structured content in shared Compose. Use a restricted ordinary publisher view on Android and prototype a maintained WebView2 bridge for Windows; always keep the system browser fallback. Follow [Android WebView security guidance](https://developer.android.com/privacy-and-security/risks/insecure-webview-native-bridges) and [WebView2 guidance](https://learn.microsoft.com/en-us/microsoft-edge/webview2/concepts/security). No privileged web/native bridge, application-file access, access-control bypass or generic bulk scraping.

**Saved storage.** Add ArticleContent separate from search records, keyed by canonical URL: source, author, title, timestamp, ordered text blocks, completeness, provenance, rights evidence and content hash. Maintain a durable original snapshot and independently editable document revision where allowed. Autosave and recover after process death. Provide a versioned local backup/import of editable documents; DOCX is not the app's draft backup. Preserve notes when a source cache expires.

**Editor and export.** Shared typed text blocks/runs rather than raw HTML or Word XML. Select a compatible Compose editor only after a working desktop/Android spike. Support the editing interactions above and keep the read-only original distinct. Extend the current OOXML writer for styles, list numbering, safe hyperlinks and headings. A successful direct export contains title, article content and source information without requiring Handout data. Keep standalone paste/import-to-DOCX functional.

## 5. Source capabilities and concrete initial adapters

Track reading the original website, retrieving complete native text, storing offline, exporting unchanged content and adapting content separately per provider/article. Unknown privileges remain disabled; user-owned or authorized imports remain available. Do not claim universal full-text access or editing rights.

Begin with eligible NASA-authored articles (already in the catalog; [usage guidance](https://www.nasa.gov/nasa-brand-center/images-and-media/)) and another complementary candidate such as NOAA's eligible educational materials ([reuse guidance](https://www.noaa.gov/education/resource-collections/about)). Confirm actual endpoints and check exceptions for third-party works.

For The Conversation, Knowable and Mongabay, verify the particular delivery conditions and reuse terms ([The Conversation](https://theconversation.com/global/republishing-guidelines), [Knowable](https://knowablemagazine.org/science-teacher-resources), [Mongabay](https://news.mongabay.com/copyright/creative-commons/)). Where unchanged reproduction is authorized, allow direct export of unchanged text with full credit and separate editable teacher notes; don't silently provide unauthorized adaptations. For restricted/unknown text, show original-page reading and a separate bookmark or user-authorized import. A result card should communicate the available action, not force the user through permission menus on every click.

## 6. Implementation milestones

1. **Online feasibility:** probe catalog search-result RSS, approved APIs and archive searches. Compare actual topic results, historical coverage and permissions. Aim for at least three distinct topic bins (science, school/social, culture/history) with genuine no-key remote aggregation, or report the coverage gap and provide a suitable optional search API. Do not claim support for an unverified endpoint.

2. **Online-first home and automatic index:** build federated search, progressive merging, vetted enabled defaults, auto-refresh, incremental retention and migration. Opening the app should be enough to use Search without configuration.

3. **Complete reader and Saved:** implement on-demand full text, native reader, publisher-page fallback, offline article storage and honest separate bookmarks. Prove at least two complementary full-text providers. Move source notes and independent Saved revisions outside disposable feed cache.

4. **Full editor and direct DOCX:** implement rich editing, original-versus-edited revision, autosave, undo/redo, direct export and editable-library backup. Remove the Handouts navigation, screens, form and creation/export commands, rather than moving or renaming them. Migrate existing handout drafts into ordinary editable documents, preserving title, reading text, citations, questions and notes as normal document blocks. Preserve a recoverable backup before migration; do not delete unmigrated data.

5. **Package and release:** keep the existing signed production workflow, Android 8+ APK and Windows 10/11 x64 MSI. Keep production package ID org.wd_fz.pressshelf, retain its signer and increment versionCode. Run existing CI gates and verify upgrade/draft retention from tagged v1.2.0.

## 7. Acceptance criteria

- **Search quality:** on a clean install, submit 15 textbook/free-form topics immediately without selecting sources or pressing Refresh. Record local and remote evidence separately. Target 10/15 queries with at least two classroom-appropriate results in their top five. Verify older article hits outside current feeds; test date range, pagination, cancellation and independent failures. Teacher scoring and school-network access require actual field tests.

- **Index:** simulate two disjoint rolling feed windows; eligible old records remain searchable and refreshed entries do not duplicate. Cover first-run automatic update, disabled sources, 304, malformed XML, 403/429, empty feed, offline startup, expiry and migration.

- **Reader and Saved:** on Windows and Android verify ten complete articles from at least two eligible sources against original paragraph order and attribution. Save, restart offline and reopen them with intact text. Fail partial-content-as-full cases; verify restricted-source bookmarks and error/fallback states, no unchecked HTML, no body downloads on bulk refresh.

- **Editor/DOCX:** on both targets edit rich text, undo, recover from restart, restore original and export directly without entering a handout. Open Word and WPS files without repair prompts; inspect title, styles, lists, source links, credits and mixed-language text. Test unchanged permitted content, edited authorized content and wholly offline user text. Keep prohibited body insertion out of exports.

- **Upgrade:** verify all existing automated checks, signed APK verification, Windows install, physical Android test and same-package/signer in-place upgrade with disposable v1.2.0 saved items and handout drafts. Confirm old drafts migrate into normal editable documents with no text or attribution loss, and no Handouts tab, route or creation form remains. Verify editable backup/restore and a safe failure path if migration cannot complete. Do not uninstall a user's older app to resolve migration.

Success is not the number of subscriptions or generated handouts. It is how quickly a teacher can find a relevant article online, open a complete readable copy when supported, keep it offline, edit permitted text and export it directly to Word.
