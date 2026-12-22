package org.wd_fz.pressshelf

private const val XML = """<?xml version="1.0" encoding="UTF-8" standalone="yes"?>"""
private const val PACKAGE = "http://schemas.openxmlformats.org/package/2006"
private const val REL = "http://schemas.openxmlformats.org/officeDocument/2006/relationships"
private const val WORD = "http://schemas.openxmlformats.org/wordprocessingml/2006/main"
private const val CONTENT = "application/vnd.openxmlformats-officedocument.wordprocessingml"

private val types = """$XML<Types xmlns="$PACKAGE/content-types">
    <Default Extension="rels" ContentType="application/vnd.openxmlformats-package.relationships+xml"/>
    <Default Extension="xml" ContentType="application/xml"/>
    <Override PartName="/word/document.xml" ContentType="$CONTENT.document.main+xml"/>
    <Override PartName="/word/styles.xml" ContentType="$CONTENT.styles+xml"/>
</Types>"""

private val rootRels = """$XML<Relationships xmlns="$PACKAGE/relationships">
    <Relationship Id="doc" Type="$REL/officeDocument" Target="word/document.xml"/>
</Relationships>"""

private val styles = """$XML<w:styles xmlns:w="$WORD">
    <w:style w:type="paragraph" w:default="1" w:styleId="Normal">
        <w:name w:val="Normal"/>
        <w:pPr><w:spacing w:after="120" w:line="330" w:lineRule="auto"/></w:pPr>
        <w:rPr><w:rFonts w:ascii="Calibri" w:eastAsia="Noto Sans CJK SC" w:hAnsi="Calibri"/>
            <w:color w:val="202D36"/><w:sz w:val="24"/><w:lang w:val="en-US"/></w:rPr>
    </w:style>
    <w:style w:type="paragraph" w:styleId="Title">
        <w:name w:val="Title"/><w:basedOn w:val="Normal"/>
        <w:pPr><w:keepNext/><w:spacing w:after="160"/></w:pPr>
        <w:rPr><w:rFonts w:ascii="Cambria" w:hAnsi="Cambria"/><w:b/><w:sz w:val="46"/></w:rPr>
    </w:style>
    <w:style w:type="paragraph" w:styleId="Section">
        <w:name w:val="Section"/><w:basedOn w:val="Normal"/>
        <w:pPr><w:keepNext/><w:spacing w:before="240" w:after="80"/><w:outlineLvl w:val="0"/></w:pPr>
        <w:rPr><w:b/><w:color w:val="126452"/><w:sz w:val="29"/></w:rPr>
    </w:style>
    <w:style w:type="paragraph" w:styleId="Source">
        <w:name w:val="Source"/><w:basedOn w:val="Normal"/>
        <w:pPr><w:keepNext/><w:spacing w:before="160" w:after="40"/></w:pPr>
        <w:rPr><w:b/></w:rPr>
    </w:style>
    <w:style w:type="paragraph" w:styleId="Credit">
        <w:name w:val="Credit"/><w:basedOn w:val="Normal"/>
        <w:pPr><w:spacing w:after="80" w:line="270" w:lineRule="auto"/></w:pPr>
        <w:rPr><w:color w:val="475766"/><w:sz w:val="21"/></w:rPr>
    </w:style>
    <w:style w:type="character" w:styleId="Hyperlink">
        <w:name w:val="Hyperlink"/>
        <w:rPr><w:color w:val="135E9F"/><w:u w:val="single"/></w:rPr>
    </w:style>
</w:styles>"""

// Preserve supplementary characters, but discard code units forbidden in XML 1.0.
private fun escape(value: String): String = buildString(value.length) {
    var i = 0
    while (i < value.length) {
        val c = value[i++]
        when (c) {
            '&' -> append("&amp;")
            '<' -> append("&lt;")
            '>' -> append("&gt;")
            '"' -> append("&quot;")
            '\'' -> append("&apos;")
            '\t', '\r', '\n', in ' '..'\uD7FF', in '\uE000'..'\uFFFD' -> append(c)
            in '\uD800'..'\uDBFF' -> if (i < value.length && value[i].isLowSurrogate()) append(c).append(value[i++])
        }
    }
}

private fun StringBuilder.paragraph(value: String, style: String = "Normal", link: String? = null) {
    append("""<w:p><w:pPr><w:pStyle w:val="$style"/></w:pPr>""")
    if (link != null) append("""<w:hyperlink r:id="$link">""")
    append("<w:r>")
    if (link != null) append("""<w:rPr><w:rStyle w:val="Hyperlink"/></w:rPr>""")
    append("""<w:t xml:space="preserve">""")
    append(escape(value).replace("\t", """</w:t><w:tab/><w:t xml:space="preserve">"""))
    append("</w:t></w:r>")
    if (link != null) append("</w:hyperlink>")
    append("</w:p>")
}

private fun StringBuilder.section(heading: String, content: String) {
    if (content.isBlank()) return
    paragraph(heading, "Section")
    content.lineSequence().forEach { paragraph(it) }
}

private fun StringBuilder.teachingNotes(notes: Notes, reading: String = "") {
    section("Introduction", notes.introduction)
    section("Reading", reading)
    section("Vocabulary", notes.vocabulary)
    section("Discussion questions", notes.questions)
}

internal fun Handout.parts(): Map<String, String> {
    val links = StringBuilder("""$XML<Relationships xmlns="$PACKAGE/relationships">""")
    links.append("""<Relationship Id="styles" Type="$REL/styles" Target="styles.xml"/>""")
    val document = buildString {
        append("""$XML<w:document xmlns:w="$WORD" xmlns:r="$REL"><w:body>""")
        paragraph(heading, "Title")
        paragraph("Name ________________________      Class __________      Date ______________", "Credit")
        teachingNotes(notes, reading)
        if (sources.isNotEmpty()) paragraph("Sources", "Section")
        sources.forEachIndexed { i, item ->
            val c = item.citation
            val url = webLink(c.url) ?: throw UserError("A citation has an invalid source link.")
            val id = "link$i"
            links.append("""<Relationship Id="$id" Type="$REL/hyperlink" Target="${escape(url)}" TargetMode="External"/>""")
            paragraph("${i + 1}. ${c.title}", "Source")
            paragraph(c.credit, "Credit")
            paragraph(url, "Credit", id)
            if (c.rights.isNotBlank()) paragraph(c.rights, "Credit")
            teachingNotes(item.notes)
        }
        append("""<w:sectPr><w:pgSz w:w="11906" w:h="16838"/>
            <w:pgMar w:top="1080" w:right="1260" w:bottom="1080" w:left="1260"
                w:header="600" w:footer="600" w:gutter="0"/>
            </w:sectPr></w:body></w:document>""")
    }
    links.append("</Relationships>")
    return linkedMapOf(
        "[Content_Types].xml" to types,
        "_rels/.rels" to rootRels,
        "word/document.xml" to document,
        "word/styles.xml" to styles,
        "word/_rels/document.xml.rels" to links.toString(),
    )
}

fun Handout.fileName(): String {
    val stem = heading.replace(Regex("""[\\/:*?"<>|\p{Cc}]"""), " ").trim()
        .replace(Regex("""(?i)\.docx$"""), "").take(80)
        .trimEnd { it == '.' || it == ' ' || it.isHighSurrogate() }
    val reserved = Regex("""(?i)(con|prn|aux|nul|com[1-9]|lpt[1-9])(\..*)?""")
    return (if (stem.isBlank() || reserved.matches(stem)) "Reading handout" else stem) + ".docx"
}
