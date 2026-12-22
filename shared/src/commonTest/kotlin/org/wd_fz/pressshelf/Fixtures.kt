package org.wd_fz.pressshelf

internal val rss = """<?xml version="1.0" encoding="UTF-8"?>
<rss version="2.0" xmlns:dc="http://purl.org/dc/elements/1.1/"
 xmlns:content="http://purl.org/rss/1.0/modules/content/">
 <channel><title>School</title>
 <item>
 <guid>A</guid><title>Inside the museum &amp; its garden</title>
 <link>https://EXAMPLE.org:443/visit/?utm_source=feed&amp;id=75#image</link>
 <dc:creator>Jane Doe</dc:creator><category>Heritage</category>
 <description><![CDATA[<p>Preview only<script>alert('x')</script></p>]]></description>
 <content:encoded><![CDATA[<p>NEVER EXPORT THIS BODY</p>]]></content:encoded>
 <pubDate>Sat, 14 Mar 2026 10:30:00 +0000</pubDate>
 </item>
 <item><guid>B</guid><title>Teenagers on campus</title>
 <link>https://example.org/teen</link><pubDate>Sun, 1 Feb 2026 09:00:00 GMT</pubDate></item>
 <item><title>Bad link</title><link>javascript:wrong</link></item>
 </channel>
</rss>"""

internal val atom = """<feed xmlns="http://www.w3.org/2005/Atom" xml:base="https://example.org/">
<entry><id>post1</id>
<title>Visit the MUSEUM</title>
<link rel="self" href="self.atom"/><link rel="alternate" href="visit?id=75"/>
<author><name>John Doe</name></author>
<rights>All rights reserved</rights>
<category term="Archaeology"/><summary type="html">A &lt;b&gt;preview&lt;/b&gt;.</summary>
<content type="html">ANOTHER BODY</content>
<published>2026-03-15T00:01:00+08:00</published></entry>
<entry><id>post2</id><title>Wildlife habitat</title>
<link href="/rivers"/><updated>2026-03-15T12:00:00Z</updated>
<summary>From the museum</summary></entry>
</feed>"""

internal fun Source.parse(text: String) = readFeed(text.encodeToByteArray(), this, publication.url)
internal val sample = Source(publications.first(), enabled = true, previewAllowed = true)
internal val second = Source(publications[1], enabled = true, previewAllowed = true)
internal suspend fun Library.load(s: Source, text: String) {
    enable(s.id, true)
    allowPreviews(s.id, s.previewAllowed)
    accept(s, Download(s.publication.url, s.parse(text), "etag", "modified"), 1_773_576_000_000)
}
