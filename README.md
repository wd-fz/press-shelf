# PressShelf

Search English-language publications, read available articles, keep offline copies and export directly to Word. PressShelf runs on **Android 8+** and **Windows 10/11 x64**. No account, API key or hosted PressShelf service is required.

[Releases](https://github.com/wd-fz/press-shelf/releases) · [Build instructions](docs/BUILDING.md) · [Archive and permissions review](docs/PROVIDERS.md) · [Validation](docs/VALIDATION.md)

[Live article extraction results](docs/ARCHIVE-CHECK.md)

## Find an article

Start typing in **Search**. The local index responds first. Six publisher archives receive your query after a short pause and contribute results as they respond. Try **Climate change**, **Teenage Life** or **Ancient Egypt**. **Topics** offers textbook units. **Filters** limits the publisher, publication date and available feed preview. Dates are UTC. Results combine canonical links, direct title matches, topic terms and original provider order.

**Search more** shows provider status, retries and more pages. The browser option opens a domain-specific Google search. Opening a browser sends the query to that site. Optional Brave Search uses your own token. Enter a public publisher domain, including sites outside your subscriptions. Each explicit request may incur charges. Web results open in the same reader as archive and feed results.

- **Open reader** loads the selected publisher page on demand. PressShelf looks for the article, including headings, paragraphs, lists and links. No list of approved articles or precomputed text fingerprints is required. **Reading settings** changes the typeface and font size.
- **Partial preview** means the text may be incomplete. **Retry full text** tries again. Use **Open original** for sign-in, media, interactive pages and checking the publisher’s version. **View publisher page** uses a restricted viewer with scripts disabled. On Windows it requires .NET Framework 4.8 and the WebView2 Runtime.
- **If every article fails** you may still see titles from the local index. Check **Settings → Online requests** and try **Open original** on the same network. The reader distinguishes DNS, network, timeout and certificate errors. Once connected, tap **Retry full text**.
- **Bookmark** keeps a link and any existing notes. **Save** imports a readable article for offline use when you have permission. Choose **Original only** to keep and export the unchanged text, or **Editable copy** if you can also adapt it. A partial preview cannot be imported or exported as a complete article. A saved article opens locally even if the publisher changes the page.

## Organize your library

**Saved** has two views. **Offline** contains articles and personal drafts. **Bookmarks** contains links and notes. Search both views locally by title, author, publisher, URL, date, collection, tags or notes. Article searches also include the original and edited text. Changing views keeps your search.

- **Filter and sort** narrows results to one collection and every selected tag. Choose newest first, oldest first or title order. Tap an active filter to remove it. Article cards show the last edit in local time.
- Open a saved article or a bookmark and choose **Organize**. Type a collection, add comma-separated tags or tap existing labels. Personal notes can be edited offline. When you import an authorized copy of a bookmark, the article takes its labels and notes. A failed import leaves the bookmark intact.

## Edit and export

Choose **Edit** for an eligible article, or **New article** to paste your own text or import a UTF-8 or BOM-marked UTF-16 TXT file up to 1 MiB. Only import material you own or are authorized to use. Select text for inline formatting. With no selection, the toolbar formats the current paragraph. Scroll the toolbar horizontally for headings, lists, reordering and **Restore original**. **Move up** and **Move down** move all selected paragraphs together. A fresh numbered list starts at 1 after a heading, ordinary paragraph or bullet in the editor, reader and DOCX file.

- **Find** shows a highlighted excerpt. **Previous** and **Next** wrap around the article. Use **Match case** to narrow the results. **Select** returns to the matching text. **Replace** changes the selected match and **Replace all** changes every match in one undo step. The search treats punctuation literally and stays within each paragraph.
- Changes autosave locally. For a new typed or pasted article, tap **Save article** when the original is ready. Leaving the editor or reopening a recovered draft also keeps a first copy. Imports retain their source text. Undo and redo history lasts for the editing session.

On Windows use Ctrl+B/I/U for bold, italic and underline, Ctrl+K for a link, Ctrl+F or Ctrl+H for find and replace, Ctrl+Z/Y for undo and redo, Ctrl+S to save and Ctrl+E to export. The current revision and the original remain separate. In the reader, switch between **Original** and **Edited** before choosing **Export DOCX**. The editor exports the current revision. Personal notes appear separately at the end. The filename defaults to the title.

## Privacy and storage

- **Settings → Online requests** disables automatic publisher requests, remote search and native article downloads. Explicit browser actions still open the selected site. Change individual search providers independently of subscription feeds. Terms entered in Search go to enabled providers, including normalized terms for some textbook topics. Opening an unsaved result contacts its publisher. The reader sends no search credentials. Avoid sensitive queries.
- New libraries select 12 of the [38 feeds](docs/FEEDS.md). Automatic updates run at startup and when due while the app runs. The default interval is six hours. Android also offers optional background updates on an unmetered network when the battery is not low. The app uses Android’s network state permission to schedule these updates. If Android rejects a schedule, the switch turns off and manual refresh remains available. **Settings → Sources** controls indexing, manual refresh, previews and cache clearing. Only feed metadata and optional previews enter the index. Individual feeds may include unused body fields in their XML.
- The index normally retains older links for 90 days after last seen. Publisher failures leave the last successful data available subject to expiry. Saved text, revisions, notes and bookmarks survive cache cleanup. Offline, search the retained index and Saved, read existing copies, edit and export. Results do not represent entire archives.
- Windows stores the library in `%LOCALAPPDATA%\PressShelf\library.db`. Android uses private storage excluded from system backup. Brave tokens use Windows DPAPI or Android Keystore and are excluded from exports. There is no cross-device sync.
- **Settings → Export backup** writes unencrypted versioned JSON containing your articles, originals, changes, labels, notes and bookmarks. Keep it private. **Import backup** adds missing items without replacing matching IDs. The backup limit is 32 MiB. DOCX files are for reading and sharing.

## Upgrade from v1.2.0 or v2.0.x

Install over the existing production app. **Do not uninstall it.** Android keeps the package ID `org.wd_fz.pressshelf`. The older `org.pressshelf` app and pilot builds have separate storage. When upgrading a v1 library, PressShelf creates a sibling `library.db.v1-*.bak` before changing the schema. Old drafts become editable articles in Saved with their text, questions, citations and notes. Existing saved links become bookmarks. Subscription choices are retained. If migration fails, free storage and retry. The old rows remain recoverable. Earlier 2.0 documents and JSON backups keep their original text and revision. If a personal draft has no original text, its saved revision becomes the first recoverable copy. See the [field checklist](docs/PILOT.md).

## Android launcher icon

The launcher uses scalable book and ribbon artwork on Android 8 and later. Android 13 and later also include a monochrome layer for launchers with themed icons enabled. The launcher chooses the shape and colors.

![PressShelf adaptive launcher previews with round and rounded masks and sample light and dark system tints](docs/images/android-launcher.png)

## License

PressShelf is licensed under the [GNU Affero General Public License version 3](LICENSE) (AGPL-3.0-only).

The [Miuix](https://compose-miuix-ui.github.io/miuix/) settings and navigation include code adapted from [KernelSU Manager](https://github.com/tiann/KernelSU/tree/dc48a9d7b929957d5d0204390aaa1d4f6e37f8e6/manager/app/src/main/java/me/weishu/kernelsu/ui). That code retains its [GPLv3](shared/src/commonMain/resources/licenses/KernelSU-GPL-3.0.txt) license. The two licenses permit this combination under section 13. The AGPLv3 network interaction requirement applies to the combination. See the [component credits and changes](shared/src/commonMain/resources/licenses/KernelSU.txt) for details, including the [Apache 2.0](shared/src/commonMain/resources/licenses/Apache-2.0.txt) glass effects.
