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
    <Override PartName="/word/numbering.xml" ContentType="$CONTENT.numbering+xml"/>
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

private fun numbering(lastSequence: Int) = buildString {
    append("""$XML<w:numbering xmlns:w="$WORD">""")
    listOf("bullet" to "•", "decimal" to "%1.").forEachIndexed { i, (kind, symbol) ->
        append("""<w:abstractNum w:abstractNumId="$i"><w:lvl w:ilvl="0"><w:start w:val="1"/>
            <w:numFmt w:val="$kind"/><w:lvlText w:val="$symbol"/><w:lvlJc w:val="left"/>
            <w:pPr><w:ind w:left="720" w:hanging="360"/></w:pPr></w:lvl></w:abstractNum>""")
    }
    append("""<w:num w:numId="1"><w:abstractNumId w:val="0"/></w:num>""")
    for (id in 2..lastSequence) {
        append("""<w:num w:numId="$id"><w:abstractNumId w:val="1"/>
            <w:lvlOverride w:ilvl="0"><w:startOverride w:val="1"/></w:lvlOverride></w:num>""")
    }
    append("</w:numbering>")
}

internal fun Document.parts(): Map<String, String> {
    validate()
    if (revision.blocks.none { it.text.isNotBlank() }) throw UserError("Add article text before exporting.")
    val links = StringBuilder("""$XML<Relationships xmlns="$PACKAGE/relationships">""")
    links.append("""<Relationship Id="styles" Type="$REL/styles" Target="styles.xml"/>""")
    links.append("""<Relationship Id="numbering" Type="$REL/numbering" Target="numbering.xml"/>""")
    var serial = 0
    fun link(raw: String): String {
        val url = webLink(raw) ?: throw UserError("Invalid link.")
        val id = "link${serial++}"
        links.append("""<Relationship Id="$id" Type="$REL/hyperlink" Target="${escape(url)}" TargetMode="External"/>""")
        return id
    }
    val markers = revision.listMarkers()
    val document = buildString {
        append("""<w:document xmlns:w="$WORD" xmlns:r="$REL"><w:body>""")
        paragraph(revision.label, "Title")
        content.citation?.let { c ->
            if (changed) paragraph("Adapted from ${c.title}", "Credit")
            paragraph(c.credit, "Credit")
            paragraph(c.url, "Credit", link(c.url))
            if (c.rights.isNotBlank()) paragraph(c.rights, "Credit")
        }
        for ((i, b) in revision.blocks.withIndex()) {
            append("<w:p><w:pPr>")
            when (b.style) {
                Style.Heading -> append("""<w:pStyle w:val="Section"/>""")
                Style.Subheading -> append("""<w:pStyle w:val="Source"/><w:outlineLvl w:val="1"/>""")
                Style.Number, Style.Bullet -> {
                    val num = checkNotNull(markers[i]).id
                    append("""<w:numPr><w:ilvl w:val="0"/><w:numId w:val="$num"/></w:numPr>""")
                }
                else -> Unit
            }
            append("</w:pPr>")
            val ends = (listOf(0, b.text.length) + b.marks.flatMap { listOf(it.start, it.end) }).distinct().sorted()
            for ((a, z) in ends.zipWithNext()) {
                val marks = b.marks.filter { it.start <= a && it.end >= z }
                val url = marks.firstNotNullOfOrNull { it.url }
                if (url != null) append("""<w:hyperlink r:id="${link(url)}">""")
                append("<w:r><w:rPr>")
                if (url != null) append("""<w:rStyle w:val="Hyperlink"/>""")
                if (marks.any { it.bold }) append("<w:b/>")
                if (marks.any { it.italic }) append("<w:i/>")
                if (marks.any { it.underline }) append("""<w:u w:val="single"/>""")
                append("""</w:rPr><w:t xml:space="preserve">""")
                append(escape(b.text.substring(a, z)).replace("\t", """</w:t><w:tab/><w:t xml:space="preserve">""")
                    .replace("\n", """</w:t><w:br/><w:t xml:space="preserve">"""))
                append("</w:t></w:r>")
                if (url != null) append("</w:hyperlink>")
            }
            append("</w:p>")
        }
        if (notes.isNotBlank()) {
            paragraph("Personal notes", "Section")
            notes.lines().forEach { paragraph(it) }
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
        "word/document.xml" to XML + document,
        "word/styles.xml" to styles,
        "word/numbering.xml" to numbering(markers.maxOf { it?.id ?: 1 }),
        "word/_rels/document.xml.rels" to links.toString(),
    )
}

fun Document.fileName(): String {
    val stem = revision.label.replace(Regex("""[\\/:*?"<>|\p{Cc}]"""), " ").trim()
        .replace(Regex("""(?i)\.docx$"""), "").take(80)
        .trimEnd { it == '.' || it == ' ' || it.isHighSurrogate() }
    val reserved = Regex("""(?i)(con|prn|aux|nul|com[1-9]|lpt[1-9])(\..*)?""")
    return (if (stem.isBlank() || reserved.matches(stem)) "Article" else stem) + ".docx"
}
