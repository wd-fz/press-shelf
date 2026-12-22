# PressShelf

PressShelf helps high school English teachers find articles by topic, save citations and prepare reading handouts. Search stays on this device. **Searching never creates a document.** You can paste your own reading and export a DOCX without connecting to the internet.

**Windows x64 and Android 8 or later.** [Download the latest release](https://github.com/wd-fz/press-shelf/releases/latest) · [Build from source](docs/BUILDING.md) · [Test results](docs/VALIDATION.md) · [Classroom checklist](docs/PILOT.md)

![PressShelf desktop on first launch with Settings in the sidebar and all subscriptions off.](docs/images/desktop-home.png)

[See the Android welcome screen](docs/images/android-home.png)

## Install PressShelf

Open [GitHub Releases](https://github.com/wd-fz/press-shelf/releases/latest) and choose the installer for your device under **Assets**. The app needs no account, API key, server, browser extension or separate Java installation.

| Target | File | Installation |
| --- | --- | --- |
| Windows 10 or 11, x64 | `PressShelf-1.1.0.msi` | Close the app before upgrading. Run the unsigned MSI as the current user, then open **PressShelf** from Start. |
| Android 8.0+ (API 26) | `PressShelf-1.1.0.apk` | Open the signed APK from Files. Follow the system installer, then open **PressShelf**. |

**Upgrading from the Android pilot** — The release installs alongside PressShelf Pilot. Each has a separate private library. Keep the pilot installed if you still need editable drafts. Uninstalling it or clearing its data deletes that work. Exported DOCX files cannot restore drafts.

The optional ZIP contains both installers, example handouts, documentation, licenses and source. Extract it before use. Compare your download's SHA-256 digest with `SHA256SUMS.txt` from the same release. On Windows use `Get-FileHash .\PressShelf-1.1.0.msi -Algorithm SHA256` in PowerShell.

**Android package change in the source tree** — Builds from this branch use `org.wd_fz.pressshelf`. The published v1.1.0 app uses `org.pressshelf`. Android keeps their libraries separate. Keep the old app installed for access to its drafts, notes and subscriptions.

## Settings and appearance

[Settings on Android](docs/images/settings.png) · [Draggable iOS-style bar](docs/images/navigation-ios.png) · [Miuix theme screen in dark mode](docs/images/miuix-theme.png)

Open **Settings → Theme**. On a phone, **Settings** is the fourth tab in the floating navigation bar. On desktop it is in the sidebar. Choose **Light**, **Dark** or **Follow system**. Turn on **Enable Monet** to pick a key color, palette style and color specification. The previews follow your choices. **Pure black background** applies in dark Monet mode. The default seed uses the Android system accent on Android 12 and later and PressShelf teal on other devices.

**Page Scale** adjusts the entire interface from 80% to 110%. Under **Navigation**, choose **Default** for the glass bar or **iOS** for a draggable selection pill. You can also change badges, gestures and the number of lines shown for permitted article previews. These choices stay on this device. Your exported documents keep their original formatting.

## Find a reading

1. Open **Settings → Sources** or use **Choose sources** on the welcome screen. Search by publication or topic, or browse the category row. Switch on the publications you want and choose **Refresh sources**. All subscriptions start off. No articles are bundled.
2. In **Discover**, enter a topic or choose **Textbook units**. For example, try **Cultural Heritage**. Remove a related term with its ×. On a phone, swipe the suggestions sideways to see more.
3. Use **Filters** to narrow results by publication, date or available use. Open an article to inspect its credit, link and any publisher notice. **Open original** sends the link to your default browser.
4. Choose **Save article**. In **Saved articles** (**Saved** on a phone), add your own introduction, vocabulary and discussion questions. To save a link you already know, choose **Add citation** and enter its title, publisher and web address.

A refresh contacts the selected publishers. Searching uses the local index and works offline. Original pages can require connectivity or a subscription. You can browse the list and details together on desktop. On a phone, open a row and use **Back** to return.

## Prepare a handout

- **From a citation** — Open a saved article, write any notes and choose **Start handout**. Use **Add saved articles** for more sources. Each draft keeps its own copy of the citation and your notes.
- **From your own text** — Choose **New handout** on the welcome screen, in the sidebar, or from **Handouts**. Paste text into **Reading** or choose **Import TXT**. Each import appends a plain text file of up to 1 MiB. Use UTF-8 or UTF-16 with a byte order mark.
- **Save and export** — Changes save locally as you work. **Save draft** writes immediately. Choose **Export to DOCX** to create a file in the system file picker. Pick a local folder when working offline. The app and template use English. The picker follows your system language.

The template includes a title, student details and the sections you filled in. Sources include attribution, clickable original links and your own notes. Only use reading material you have permission to share. Feed previews and article bodies stay out of exports.

## Supported publications

The [subscription directory](docs/FEEDS.md) lists all **38 built-in feeds**. For graded English, try **News in Levels** or **Breaking News English**. For listening practice, open a **BBC · 6 Minute English** episode. Other topics include school life, sport, history, music, space exploration and wildlife.

Use **Selected** to review your subscriptions and **Custom** to see feeds you added. Filtering the list never changes which feeds refresh.

### Original classroom collection

| Publication | Subscription | Coverage and terms |
| --- | --- | --- |
| Science News Explores | [RSS](https://www.snexplores.org/feed) | Student-friendly STEM and wildlife · [Permissions](https://www.snexplores.org/subscription-info) |
| Smithsonian Magazine | [Smart News RSS](https://www.smithsonianmag.com/rss/smart-news/) | Heritage, history, archaeology and science · [Feed directory](https://www.smithsonianmag.com/rss/) |
| The Conversation US | [Education Atom](https://theconversation.com/us/education/articles.atom) and [Environment Atom](https://theconversation.com/us/environment/articles.atom) | Schools, society and the environment · [Republication rules](https://theconversation.com/global/republishing-guidelines) |
| Knowable Magazine | [RSS](https://knowablemagazine.org/rss) | Optional advanced science reading · [Educator terms](https://knowablemagazine.org/science-teacher-resources) |
| Smithsonian Magazine | [Travel RSS](https://www.smithsonianmag.com/rss/travel/) | Optional travel, food and places |
| The Conversation US | [Arts & Culture Atom](https://theconversation.com/us/arts/articles.atom) | Optional music and arts |

To reproduce the [original six-feed comparison](docs/VALIDATION.md#discovery-sample), choose the four core feeds plus **Travel** and **Arts & Culture**. Local access and the selection of articles change over time.

**Add feed** accepts public HTTPS RSS and Atom URLs. Use a feed address without credentials or private tokens. PressShelf defaults to citation metadata and links. Enable **Allow short previews** only when permitted, then refresh. This permits short feed summaries of up to 480 characters in local search. Switching previews off clears them. Access to a page does not grant permission to reproduce it.

## Local data and troubleshooting

- **Empty library** — Select and refresh a source. **No matches** means a cache exists. Remove filters or try a broader topic. The index covers the latest successful feed snapshots.
- **Unavailable** — Open the source for its error. Check the address, connection, device clock and any school proxy. A failed refresh keeps the last good cache. A blocked publisher may still have an accessible feed. [More troubleshooting](docs/BUILDING.md#network-and-file-problems)
- **Stale** — The last successful refresh or the newest dated article is older than 30 days. Try another source if recent coverage matters.
- **Storage** — Windows uses `%LOCALAPPDATA%\PressShelf\library.db`. Android uses private, backup-excluded app storage. There is no cross-device sync. Turning a source off hides its results. **Clear cache** removes that source's cached entries and keeps saved citations, notes and drafts.
- **Export failed** — Close the file in other apps, check free space and choose a writable local destination. Reopen the draft from **Handouts** to try again.

## Classroom pilot

After refreshing, scroll to the end of **Sources** and choose **Save pilot worksheet**. It writes an offline TXT checklist with current feed status, sample links and the first five results for each of 15 queries. Review articles on your intended network and devices before classroom use. See the [pilot guide](docs/PILOT.md), [verification record](docs/VALIDATION.md) and [development plan](docs/PLAN.md).

## License

PressShelf is licensed under the [GNU Affero General Public License version 3](LICENSE) (AGPL-3.0-only).

The [Miuix](https://compose-miuix-ui.github.io/miuix/) settings and navigation include code adapted from [KernelSU Manager](https://github.com/tiann/KernelSU/tree/dc48a9d7b929957d5d0204390aaa1d4f6e37f8e6/manager/app/src/main/java/me/weishu/kernelsu/ui). That code retains its [GPLv3](shared/src/commonMain/resources/licenses/KernelSU-GPL-3.0.txt) license. The two licenses permit this combination under section 13. The AGPLv3 network interaction requirement applies to the combination. See the [component credits and changes](shared/src/commonMain/resources/licenses/KernelSU.txt) for details, including the [Apache 2.0](shared/src/commonMain/resources/licenses/Apache-2.0.txt) glass effects.
