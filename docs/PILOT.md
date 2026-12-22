# Classroom pilot

Use this checklist on the school network before selecting any default subscriptions. Make one copy per setup. A teacher should review the actual reading level and permissions before handing material to students. Record observations without student names or other personal data.

| Record | Entry |
| --- | --- |
| Date and class level | |
| Build or commit and installer checksum | |
| Windows version, device and language | |
| Android version, device and language | |
| Network, including any web filter or proxy | |
| Word and WPS editions, versions and platforms | |

## 1. Install and check access

- [ ] On a Windows 10 or 11 x64 computer without development tools or Java, run the MSI and open **PressShelf** from Start.
- [ ] On a physical Android device with Android 8.0 or later, install **PressShelf Pilot** if permitted. Follow the [installation notes](../README.md#install-a-pilot-build).
- [ ] On each target, confirm the interface, error messages and handout headings are in English with a non-English system language. The native file picker may use the system language.
- [ ] Start with an empty library. Make sure there are no selected feeds or articles. Confirm **New handout** is available.
- [ ] In **Settings → Sources**, select Science News Explores, Smart News and both The Conversation topics. Leave the three optional feeds off for the baseline. Choose **Refresh sources** twice. Compare counts and investigate duplicates or any publisher update.
- [ ] Scroll to **Classroom pilot** at the end of **Sources**. Choose **Save pilot worksheet** and select a local destination. Keep the TXT file for this device. It contains selected feed addresses and article links. Leave private feeds out.
- [ ] Open the original links in the worksheet's first section on the target network. Confirm the actual article is readable, including on Android. Record a paywall, sign-in, unavailable page or filter separately. A successful status code alone is insufficient.
- [ ] Confirm at least two complementary publications have working feeds and two accessible original links each. Repeat the worksheet if you change the mix.

## 2. Review search quality

Use the same feed mix, default suggestions and no filters for the baseline. The worksheet records up to five results per query from the current cache. Open each candidate before marking it suitable. A suitable result is relevant to the lesson, accessible on the intended network, appropriate for the class's reading level and workable under the publisher's permissions.

| Textbook units | Extra topics |
| --- | --- |
| Teenage Life, Travelling Around | AI in schools |
| Sports and Fitness, Natural Disasters | Climate change |
| Languages Around the World, Cultural Heritage | Space exploration |
| Wildlife Protection, The Internet | Ocean life |
| History and Traditions, Music | Ancient Egypt |

**Gate** — Count one point for each query with at least two suitable articles among its first five. The proposed threshold is **10 out of 15**. Record the score and the ranks in the worksheet. Keep the initial score separate from searches you refine later.

- [ ] For a comparison, select **Smithsonian Magazine · Travel** and **The Conversation · Arts & Culture** in addition to the original four sources. Refresh, sample the new links and export a second worksheet under a different filename. Record the change in the score and any new access issues.
- [ ] Remove a related term and test the publication, date and available-use filters. Clear them and check that the library returns.
- [ ] Try a word with no results. Confirm the app shows **No matches**. Search by itself must leave **Handouts** empty.
- [ ] Add a deliberately broken custom subscription such as `https://invalid.example/feed`. Refresh and check that the other feeds still work. Remove the test source.
- [ ] Disconnect the device and refresh again. Reopen the app and repeat a known search. Confirm previously cached results are available and the last success remains visible.

## 3. Save, reopen and export on each target

Run both scenarios on both devices and keep four distinct DOCX files. Choose local destinations for offline tests.

### With a source

1. Save one **Link only** result. Reopen it from **Saved articles**. Add an original introduction, a bilingual vocabulary note such as “heritage — 遗产” and a discussion question.
2. Add a second, manual citation with a title, publisher and original URL. Choose **Start handout** on the first saved article and use **Add saved articles** to include the second.
3. Edit a note inside the handout. Save, close the app completely, reopen the draft and verify the saved article still has its own notes.
4. Export to DOCX. Confirm that each citation has a publisher, original link, any available author, date and rights notice. Check that no publisher preview or article body was inserted.

### Entirely offline

1. Keep the device disconnected. Choose **New handout** without searching. Paste the first paragraph below and import the second from a local UTF-8 TXT file.
2. Enter a title and one question. Save and reopen the draft. Confirm both paragraphs remain and the original wording is unchanged.
3. Export to DOCX. Check the English headings, mixed-language text and absence of a **Sources** section.

> We planted two seeds in identical pots. Only one stood beside the window.
>
> After a week, we measured both plants. 向阳的幼苗更高。

## 4. Open all four files

In every cell record the application version, whether the file opened without a repair prompt, and any layout, missing-character or link problem. Verify the title, English headings, paragraph breaks and Chinese text visually. Follow each hyperlink and check its destination.

| Export | Microsoft Word | WPS Writer |
| --- | --- | --- |
| Windows with sources | | |
| Windows offline | | |
| Android with sources | | |
| Android offline | | |

## 5. Choose the next improvement

Use one article to prepare and teach a short lesson. Record time to find a usable reading, time to prepare the handout, one difficulty and whether students could use the final material.

- **Source coverage** — Mark this if appropriate candidates are missing even after broadening the query. Try a complementary, permitted source and repeat the baseline. Consider a licensed archive only if the remaining gap is historical or specialized.
- **Ranking** — Mark this if good articles exist but often fall below rank five. Record the query, actual ranks and which related terms helped.
- **Editing** — Mark this if the teacher found material quickly but had to rework notes, attribution or the exported layout.

| Decision | Entry |
| --- | --- |
| Complementary publishers confirmed | |
| Queries meeting the two-result criterion, out of 15 | |
| Time to first usable article / completed handout | |
| Classroom observation | |
| Highest-priority change and supporting evidence | |
| Remaining blockers and reviewer | |
