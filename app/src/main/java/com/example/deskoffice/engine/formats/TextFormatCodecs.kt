package com.example.deskoffice.engine.formats

import com.example.deskoffice.model.*
import java.io.ByteArrayOutputStream
import java.io.InputStream
import java.io.OutputStream
import java.util.zip.ZipEntry
import java.util.zip.ZipInputStream
import java.util.zip.ZipOutputStream

/**
 * Codecs for RTF, HTML, ODT, TXT, and legacy DOC formats, supporting both Bengali Unicode and English.
 */
object TextFormatCodecs {

    fun toPlainText(doc: OfficeDocument): String = buildString {
        doc.blocks.forEach { block ->
            when (block) {
                is ParagraphBlock -> appendLine(block.plainText())
                is TableBlock -> {
                    block.rows.forEach { row ->
                        appendLine(row.cells.filter { !it.isMergedPlaceholder }.joinToString("\t") { it.text })
                    }
                    appendLine()
                }
                is EquationBlock -> appendLine("[Equation: ${block.latex}]")
                is ShapeBlock -> if (block.text.isNotBlank()) appendLine(block.text)
                is PageBreakBlock -> appendLine("\n--- Page Break ---\n")
                else -> Unit
            }
        }
    }.trimEnd()

    fun fromPlainText(text: String, title: String, format: DocumentFormat = DocumentFormat.TXT): OfficeDocument {
        val lines = text.split("\n")
        val blocks = lines.map { line ->
            ParagraphBlock(runs = listOf(TextRun(text = line)))
        }.ifEmpty { listOf(ParagraphBlock()) }
        return OfficeDocument(title = title, format = format, blocks = blocks)
    }

    fun toRtf(doc: OfficeDocument): String = buildString {
        append("{\\rtf1\\ansi\\ansicpg1252\\deff0{\\fonttbl{\\f0 Calibri;}{\\f1 Noto Sans Bengali;}{\\f2 Times New Roman;}}\n")
        doc.blocks.forEach { block ->
            when (block) {
                is ParagraphBlock -> {
                    val align = when (block.alignment) {
                        TextAlignMode.LEFT -> "\\ql"
                        TextAlignMode.CENTER -> "\\qc"
                        TextAlignMode.RIGHT -> "\\qr"
                        TextAlignMode.JUSTIFY -> "\\qj"
                    }
                    append("\\pard$align ")
                    block.runs.filter { !it.isTrackedDeletion }.forEach { run ->
                        if (run.bold) append("\\b ")
                        if (run.italic) append("\\i ")
                        if (run.hasAnyUnderline()) append("\\ul ")
                        if (run.strikethrough || run.doubleStrikethrough) append("\\strike ")
                        append("\\fs${(run.fontSizePt * 2).toInt()} ")
                        append(escapeRtfUnicode(run.text))
                        if (run.strikethrough || run.doubleStrikethrough) append("\\strike0 ")
                        if (run.hasAnyUnderline()) append("\\ulnone ")
                        if (run.italic) append("\\i0 ")
                        if (run.bold) append("\\b0 ")
                    }
                    append("\\par\n")
                }
                is TableBlock -> {
                    block.rows.forEach { row ->
                        append("\\trowd\\trgaph108\n")
                        row.cells.filter { !it.isMergedPlaceholder }.forEachIndexed { idx, _ ->
                            append("\\cellx${(idx + 1) * 2400}")
                        }
                        row.cells.filter { !it.isMergedPlaceholder }.forEach { cell ->
                            append("\\intbl ${escapeRtfUnicode(cell.text)}\\cell")
                        }
                        append("\\row\n")
                    }
                }
                is PageBreakBlock -> append("\\page\n")
                else -> Unit
            }
        }
        append("}")
    }

    fun fromRtf(rtfText: String, title: String): OfficeDocument {
        // Parse RTF Unicode (\uN?) and paragraphs (\par) cleanly
        val sb = StringBuilder()
        var i = 0
        var groupDepth = 0
        var skipGroup = false
        var skipDepth = 0
        while (i < rtfText.length) {
            val ch = rtfText[i]
            when (ch) {
                '{' -> {
                    groupDepth++
                    if (rtfText.startsWith("{\\fonttbl", i) || rtfText.startsWith("{\\colortbl", i) || rtfText.startsWith("{\\stylesheet", i)) {
                        skipGroup = true
                        skipDepth = groupDepth
                    }
                    i++
                }
                '}' -> {
                    if (skipGroup && groupDepth == skipDepth) skipGroup = false
                    groupDepth--
                    i++
                }
                '\\' -> {
                    if (skipGroup) {
                        i++
                        continue
                    }
                    if (i + 1 < rtfText.length && rtfText[i + 1] == 'u') {
                        val m = Regex("""^\\u(-?\d+)\??""").find(rtfText.substring(i))
                        if (m != null) {
                            val code = m.groupValues[1].toIntOrNull() ?: 32
                            val charCode = if (code < 0) code + 65536 else code
                            sb.append(charCode.toChar())
                            i += m.value.length
                            continue
                        }
                    }
                    val cmdMatch = Regex("""^\\([a-zA-Z]+)(-?\d+)? ?""").find(rtfText.substring(i))
                    if (cmdMatch != null) {
                        val word = cmdMatch.groupValues[1]
                        if (word == "par" || word == "line") sb.append("\n")
                        else if (word == "tab") sb.append("\t")
                        i += cmdMatch.value.length
                    } else {
                        i += 2
                    }
                }
                '\r', '\n' -> i++
                else -> {
                    if (!skipGroup) sb.append(ch)
                    i++
                }
            }
        }
        return fromPlainText(sb.toString().trim(), title, DocumentFormat.RTF)
    }

    fun toHtml(doc: OfficeDocument): String = buildString {
        append("<!DOCTYPE html><html><head><meta charset=\"UTF-8\"><title>${escapeHtml(doc.title)}</title>")
        append("<style>body{font-family:Calibri,sans-serif;max-width:794px;margin:40px auto;padding:20px;line-height:1.5;}table{border-collapse:collapse;width:100%;margin:12px 0;}td,th{border:1px solid #bfbfbf;padding:6px;}</style>")
        append("</head><body>\n")
        doc.blocks.forEach { block ->
            when (block) {
                is ParagraphBlock -> {
                    val tag = when (block.styleName) {
                        "Title", "Heading 1" -> "h1"
                        "Heading 2" -> "h2"
                        "Heading 3" -> "h3"
                        "Heading 4" -> "h4"
                        else -> "p"
                    }
                    val align = block.alignment.name.lowercase()
                    append("<$tag style=\"text-align:$align;\">")
                    block.runs.filter { !it.isTrackedDeletion }.forEach { r ->
                        val styles = mutableListOf<String>()
                        if (r.bold) styles.add("font-weight:bold")
                        if (r.italic) styles.add("font-style:italic")
                        if (r.hasAnyUnderline()) styles.add("text-decoration:underline")
                        if (r.strikethrough || r.doubleStrikethrough) styles.add("text-decoration:line-through")
                        styles.add("font-size:${r.fontSizePt}pt")
                        styles.add("font-family:'${r.fontFamily}',sans-serif")
                        r.colorHex?.let { styles.add("color:#${String.format("%06X", it and 0xFFFFFF)}") }
                        r.highlightHex?.let { styles.add("background-color:#${String.format("%06X", it and 0xFFFFFF)}") }
                        append("<span style=\"${styles.joinToString(";")}\">${escapeHtml(r.text)}</span>")
                    }
                    append("</$tag>\n")
                }
                is TableBlock -> {
                    append("<table>\n")
                    block.rows.forEach { row ->
                        append("<tr>")
                        row.cells.filter { !it.isMergedPlaceholder }.forEach { cell ->
                            val span = if (cell.colSpan > 1) " colspan=\"${cell.colSpan}\"" else ""
                            append("<td$span>${escapeHtml(cell.text)}</td>")
                        }
                        append("</tr>\n")
                    }
                    append("</table>\n")
                }
                is EquationBlock -> append("<p style=\"text-align:center;font-family:serif;\">${escapeHtml(block.latex)}</p>\n")
                is PageBreakBlock -> append("<hr/>\n")
                else -> Unit
            }
        }
        append("</body></html>")
    }

    fun fromHtml(html: String, title: String): OfficeDocument {
        val cleaned = html
            .replace(Regex("(?is)<head.*?</head>"), "")
            .replace(Regex("(?is)<style.*?</style>"), "")
            .replace(Regex("(?is)<script.*?</script>"), "")
            .replace(Regex("</?(p|div|h1|h2|h3|h4|br|tr|li)[^>]*>", RegexOption.IGNORE_CASE), "\n")
            .replace(Regex("<[^>]+>"), "")
            .replace("&amp;", "&")
            .replace("&lt;", "<")
            .replace("&gt;", ">")
            .replace("&nbsp;", " ")
            .replace("&quot;", "\"")
        val lines = cleaned.split("\n").map { it.trim() }.filter { it.isNotEmpty() }
        val blocks = lines.map { ParagraphBlock(runs = listOf(TextRun(text = it))) }.ifEmpty { listOf(ParagraphBlock()) }
        return OfficeDocument(title = title, format = DocumentFormat.HTML, blocks = blocks)
    }

    fun writeOdt(doc: OfficeDocument, out: OutputStream) {
        val contentXml = buildString {
            append("""<?xml version="1.0" encoding="UTF-8"?>""")
            append("""<office:document-content xmlns:office="urn:oasis:names:tc:opendocument:xmlns:office:1.0" xmlns:text="urn:oasis:names:tc:opendocument:xmlns:text:1.0" xmlns:table="urn:oasis:names:tc:opendocument:xmlns:table:1.0" office:version="1.2">""")
            append("<office:body><office:text>")
            doc.blocks.forEach { block ->
                when (block) {
                    is ParagraphBlock -> append("<text:p>${escapeHtml(block.plainText())}</text:p>")
                    is TableBlock -> {
                        append("<table:table>")
                        block.rows.forEach { row ->
                            append("<table:table-row>")
                            row.cells.filter { !it.isMergedPlaceholder }.forEach { cell ->
                                append("<table:table-cell><text:p>${escapeHtml(cell.text)}</text:p></table:table-cell>")
                            }
                            append("</table:table-row>")
                        }
                        append("</table:table>")
                    }
                    else -> Unit
                }
            }
            append("</office:text></office:body></office:document-content>")
        }
        val manifestXml = """<?xml version="1.0" encoding="UTF-8"?>
<manifest:manifest xmlns:manifest="urn:oasis:names:tc:opendocument:xmlns:manifest:1.0">
  <manifest:file-entry manifest:full-path="/" manifest:media-type="application/vnd.oasis.opendocument.text"/>
  <manifest:file-entry manifest:full-path="content.xml" manifest:media-type="text/xml"/>
</manifest:manifest>"""

        ZipOutputStream(out).use { zos ->
            zos.putNextEntry(ZipEntry("mimetype"))
            zos.write("application/vnd.oasis.opendocument.text".toByteArray(Charsets.US_ASCII))
            zos.closeEntry()
            zos.putNextEntry(ZipEntry("META-INF/manifest.xml"))
            zos.write(manifestXml.toByteArray(Charsets.UTF_8))
            zos.closeEntry()
            zos.putNextEntry(ZipEntry("content.xml"))
            zos.write(contentXml.toByteArray(Charsets.UTF_8))
            zos.closeEntry()
        }
    }

    fun readOdt(input: InputStream, title: String): OfficeDocument {
        var contentXml = ""
        ZipInputStream(input).use { zis ->
            var entry = zis.nextEntry
            while (entry != null) {
                if (entry.name == "content.xml") {
                    contentXml = String(zis.readBytes(), Charsets.UTF_8)
                    break
                }
                entry = zis.nextEntry
            }
        }
        val text = contentXml
            .replace(Regex("</text:p>"), "\n")
            .replace(Regex("<[^>]+>"), "")
            .replace("&amp;", "&")
            .replace("&lt;", "<")
            .replace("&gt;", ">")
        return fromPlainText(text.trim(), title, DocumentFormat.ODT)
    }

    fun readLegacyDoc(input: InputStream, title: String): OfficeDocument {
        val bytes = input.readBytes()
        val header = String(bytes.take(8).toByteArray(), Charsets.US_ASCII)
        if (header.startsWith("{\\rtf")) {
            return fromRtf(String(bytes, Charsets.UTF_8), title).copy(format = DocumentFormat.DOC)
        }
        // Extract printable UTF-16LE or UTF-8 text runs from legacy .doc binary or plain fallback
        val utf8Attempt = String(bytes, Charsets.UTF_8)
        val extracted = if (!utf8Attempt.contains('\uFFFD') && utf8Attempt.count { it.isLetterOrDigit() || it == ' ' } > bytes.size / 3) {
            utf8Attempt
        } else {
            val sb = StringBuilder()
            var i = 0
            while (i + 1 < bytes.size) {
                val ch = ((bytes[i + 1].toInt() and 0xFF) shl 8) or (bytes[i].toInt() and 0xFF)
                val c = ch.toChar()
                if (ch in 0x0980..0x09FF || ch in 0x20..0x7E || ch == 0x0A || ch == 0x0D) {
                    sb.append(c)
                }
                i += 2
            }
            sb.toString().lines().filter { it.trim().length > 2 }.joinToString("\n")
        }
        return fromPlainText(extracted.ifBlank { "" }, title, DocumentFormat.DOC)
    }

    private fun escapeRtfUnicode(text: String): String = buildString {
        for (ch in text) {
            when {
                ch == '\\' -> append("\\\\")
                ch == '{' -> append("\\{")
                ch == '}' -> append("\\}")
                ch == '\n' -> append("\\line ")
                ch.code < 128 -> append(ch)
                else -> append("\\u${ch.code}?")
            }
        }
    }

    private fun escapeHtml(s: String): String = s
        .replace("&", "&amp;")
        .replace("<", "&lt;")
        .replace(">", "&gt;")
        .replace("\"", "&quot;")
}
