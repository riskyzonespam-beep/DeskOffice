package com.example.deskoffice.engine.formats

import android.util.Xml
import com.example.deskoffice.model.*
import org.xmlpull.v1.XmlPullParser
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.FileOutputStream
import java.io.InputStream
import java.io.OutputStream
import java.security.SecureRandom
import java.util.Locale
import java.util.UUID
import java.util.zip.ZipEntry
import java.util.zip.ZipInputStream
import java.util.zip.ZipOutputStream
import javax.crypto.Cipher
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.IvParameterSpec
import javax.crypto.spec.PBEKeySpec
import javax.crypto.spec.SecretKeySpec

/**
 * Pure-Kotlin OOXML (.docx / .dotx) Reader & Writer.
 * Preserves paragraphs, styled text runs (bold, italic, underline, strike, sub/superscript,
 * color, highlight, font family, font size), alignments, lists, spacing, indents, tables,
 * merged cells, embedded images (word/media), headers, footers, page sizes, margins, and sections.
 * Also supports AES-256 password-protected DOCX vault wrapping.
 */
object DocxCodec {

    private const val ENC_MAGIC = "DESKOFFICE_ENC_DOCX_V1\n"

    fun isEncryptedDocx(bytes: ByteArray): Boolean {
        if (bytes.size <= ENC_MAGIC.length) return false
        return String(bytes.copyOfRange(0, ENC_MAGIC.length), Charsets.UTF_8) == ENC_MAGIC
    }

    fun encryptDocxBytes(plainZipBytes: ByteArray, password: String): ByteArray {
        val salt = ByteArray(16).also { SecureRandom().nextBytes(it) }
        val iv = ByteArray(16).also { SecureRandom().nextBytes(it) }
        val key = deriveKey(password, salt)
        val cipher = Cipher.getInstance("AES/CBC/PKCS5Padding")
        cipher.init(Cipher.ENCRYPT_MODE, key, IvParameterSpec(iv))
        val encrypted = cipher.doFinal(plainZipBytes)
        val out = ByteArrayOutputStream()
        out.write(ENC_MAGIC.toByteArray(Charsets.UTF_8))
        out.write(salt)
        out.write(iv)
        out.write(encrypted)
        return out.toByteArray()
    }

    fun decryptDocxBytes(encBytes: ByteArray, password: String): ByteArray {
        val magicLen = ENC_MAGIC.toByteArray(Charsets.UTF_8).size
        val salt = encBytes.copyOfRange(magicLen, magicLen + 16)
        val iv = encBytes.copyOfRange(magicLen + 16, magicLen + 32)
        val payload = encBytes.copyOfRange(magicLen + 32, encBytes.size)
        val key = deriveKey(password, salt)
        val cipher = Cipher.getInstance("AES/CBC/PKCS5Padding")
        cipher.init(Cipher.DECRYPT_MODE, key, IvParameterSpec(iv))
        return cipher.doFinal(payload)
    }

    private fun deriveKey(password: String, salt: ByteArray): SecretKeySpec {
        val factory = SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256")
        val spec = PBEKeySpec(password.toCharArray(), salt, 10000, 256)
        return SecretKeySpec(factory.generateSecret(spec).encoded, "AES")
    }

    fun readDocx(
        inputStream: InputStream,
        mediaExtractDir: File,
        defaultTitle: String = "Imported Document",
        password: String? = null
    ): OfficeDocument {
        val rawBytes = inputStream.readBytes()
        val zipBytes = if (isEncryptedDocx(rawBytes)) {
            require(!password.isNullOrEmpty()) { "PASSWORD_REQUIRED" }
            decryptDocxBytes(rawBytes, password)
        } else rawBytes

        val entries = mutableMapOf<String, ByteArray>()
        ZipInputStream(ByteArrayInputStream(zipBytes)).use { zis ->
            var entry = zis.nextEntry
            while (entry != null) {
                if (!entry.isDirectory) {
                    entries[entry.name] = zis.readBytes()
                }
                entry = zis.nextEntry
            }
        }

        // Extract media files
        mediaExtractDir.mkdirs()
        val relMap = parseRels(entries["word/_rels/document.xml.rels"])
        val mediaPaths = mutableMapOf<String, String>()
        entries.forEach { (name, bytes) ->
            if (name.startsWith("word/media/")) {
                val outFile = File(mediaExtractDir, "${UUID.randomUUID()}_${name.substringAfterLast('/')}")
                FileOutputStream(outFile).use { it.write(bytes) }
                mediaPaths[name.removePrefix("word/")] = outFile.absolutePath
            }
        }

        val headerText = entries.entries.firstOrNull { it.key.startsWith("word/header") && it.key.endsWith(".xml") }
            ?.value?.let { extractPlainTextFromXml(it) } ?: ""
        val footerText = entries.entries.firstOrNull { it.key.startsWith("word/footer") && it.key.endsWith(".xml") }
            ?.value?.let { extractPlainTextFromXml(it) } ?: ""

        val docXml = entries["word/document.xml"]
            ?: return OfficeDocument(title = defaultTitle)

        val (blocks, section) = parseDocumentXml(docXml, relMap, mediaPaths, headerText, footerText)
        val finalBlocks = blocks.ifEmpty { listOf(ParagraphBlock()) }
        return OfficeDocument(
            title = defaultTitle,
            format = DocumentFormat.DOCX,
            sections = listOf(section),
            blocks = finalBlocks,
            passwordHash = if (password != null) "LOCKED" else null
        )
    }

    private fun parseRels(relsBytes: ByteArray?): Map<String, String> {
        if (relsBytes == null) return emptyMap()
        val map = mutableMapOf<String, String>()
        val parser = Xml.newPullParser()
        parser.setInput(ByteArrayInputStream(relsBytes), "UTF-8")
        var event = parser.eventType
        while (event != XmlPullParser.END_DOCUMENT) {
            if (event == XmlPullParser.START_TAG && parser.name.endsWith("Relationship")) {
                val id = parser.getAttributeValue(null, "Id")
                val target = parser.getAttributeValue(null, "Target")
                if (id != null && target != null) map[id] = target
            }
            event = parser.next()
        }
        return map
    }

    private fun extractPlainTextFromXml(bytes: ByteArray): String {
        val sb = StringBuilder()
        val parser = Xml.newPullParser()
        parser.setInput(ByteArrayInputStream(bytes), "UTF-8")
        var event = parser.eventType
        var inText = false
        while (event != XmlPullParser.END_DOCUMENT) {
            when (event) {
                XmlPullParser.START_TAG -> if (localName(parser.name) == "t") inText = true
                XmlPullParser.TEXT -> if (inText) sb.append(parser.text)
                XmlPullParser.END_TAG -> {
                    val ln = localName(parser.name)
                    if (ln == "t") inText = false
                    if (ln == "p" && sb.isNotEmpty()) sb.append(" ")
                }
            }
            event = parser.next()
        }
        return sb.toString().trim()
    }

    private fun parseDocumentXml(
        xmlBytes: ByteArray,
        relMap: Map<String, String>,
        mediaPaths: Map<String, String>,
        headerText: String,
        footerText: String
    ): Pair<List<DocBlock>, DocumentSection> {
        val parser = Xml.newPullParser()
        parser.setInput(ByteArrayInputStream(xmlBytes), "UTF-8")

        val blocks = mutableListOf<DocBlock>()
        var section = DocumentSection(headerText = headerText, footerText = footerText)

        // Paragraph builder state
        var inParagraph = false
        var inTable = false
        var inTableRow = false
        var inTableCell = false
        var inRun = false
        var inRunText = false
        var inEquation = false

        var pStyle = "Normal"
        var pAlign = TextAlignMode.LEFT
        var pSpaceBefore = 0f
        var pSpaceAfter = 8f
        var pLineSpacing = 1.15f
        var pLeftIndent = 0f
        var pFirstIndent = 0f
        var pListType = ListType.NONE
        var pListLevel = 0
        var pShadingHex: Long? = null
        var pBorders = ParagraphBorders()
        var inPBdr = false
        val currentRuns = mutableListOf<TextRun>()

        // Run props
        var rBold = false
        var rItalic = false
        var rUnderlineStyle = UnderlineStyle.NONE
        var rUnderlineColor: Long? = null
        var rStrike = false
        var rDoubleStrike = false
        var rSuper = false
        var rSub = false
        var rAllCaps = false
        var rSmallCaps = false
        var rHidden = false
        var rCharSpacingTwips = 0f
        var rSpacingType = CharacterSpacingType.NORMAL
        var rSpacingByPt = 0f
        var rBaselineShiftPt = 0f
        var rPositionType = CharacterPositionType.NORMAL
        var rPositionByPt = 0f
        var rScalePct = 100
        var rKerningEnabled = false
        var rKernMinPt: Float? = null
        var rLigatures = OpenTypeLigatures.NONE
        var rNumSpacing = OpenTypeNumberSpacing.DEFAULT
        var rNumForms = OpenTypeNumberForms.DEFAULT
        var rStylisticSet = 0
        var rContextualAlternates = false
        var inStylisticSets = false
        var rTextEffect = TextEffect.NONE
        var rFont = "Calibri"
        var rSizePt = 12f
        var rColor: Long? = null
        var rHighlight: Long? = null
        var lastEmptyRunProps: TextRun? = null
        val rText = StringBuilder()

        // Table builder state
        val tableRows = mutableListOf<TableRow>()
        val rowCells = mutableListOf<TableCell>()
        val cellText = StringBuilder()
        var cellColSpan = 1
        var cellBgHex: Long? = null

        var event = parser.eventType
        while (event != XmlPullParser.END_DOCUMENT) {
            when (event) {
                XmlPullParser.START_TAG -> {
                    val name = localName(parser.name)
                    when (name) {
                        "tbl" -> {
                            inTable = true
                            tableRows.clear()
                        }
                        "tr" -> if (inTable) {
                            inTableRow = true
                            rowCells.clear()
                        }
                        "tc" -> if (inTableRow) {
                            inTableCell = true
                            cellText.clear()
                            cellColSpan = 1
                            cellBgHex = null
                        }
                        "gridSpan" -> if (inTableCell) {
                            cellColSpan = attrVal(parser, "val")?.toIntOrNull() ?: 1
                        }
                        "shd" -> {
                            val fill = attrVal(parser, "fill")
                            if (fill != null && !fill.equals("auto", ignoreCase = true)) {
                                val parsed = parseHexColor(fill)
                                if (parsed != null) {
                                    when {
                                        inTableCell -> cellBgHex = parsed
                                        inRun -> rHighlight = parsed
                                        inParagraph -> pShadingHex = parsed
                                    }
                                }
                            }
                        }
                        "p" -> if (!inTableCell) {
                            inParagraph = true
                            pStyle = "Normal"
                            pAlign = TextAlignMode.LEFT
                            pSpaceBefore = 0f
                            pSpaceAfter = 8f
                            pLineSpacing = 1.15f
                            pLeftIndent = 0f
                            pFirstIndent = 0f
                            pListType = ListType.NONE
                            pListLevel = 0
                            pShadingHex = null
                            pBorders = ParagraphBorders()
                            inPBdr = false
                            lastEmptyRunProps = null
                            currentRuns.clear()
                        }
                        "pStyle" -> if (inParagraph) {
                            pStyle = mapWordStyleName(attrVal(parser, "val") ?: "Normal")
                        }
                        "jc" -> if (inParagraph) {
                            pAlign = when (attrVal(parser, "val")) {
                                "center" -> TextAlignMode.CENTER
                                "right", "end" -> TextAlignMode.RIGHT
                                "both", "distribute" -> TextAlignMode.JUSTIFY
                                else -> TextAlignMode.LEFT
                            }
                        }
                        "spacing" -> {
                            if (inRun) {
                                rCharSpacingTwips = attrVal(parser, "val")?.toFloatOrNull() ?: 0f
                                val pt = rCharSpacingTwips / 20f
                                rSpacingType = when {
                                    pt > 0.001f -> CharacterSpacingType.EXPANDED
                                    pt < -0.001f -> CharacterSpacingType.CONDENSED
                                    else -> CharacterSpacingType.NORMAL
                                }
                                rSpacingByPt = kotlin.math.abs(pt)
                            } else if (inParagraph) {
                                attrVal(parser, "before")?.toFloatOrNull()?.let { pSpaceBefore = it / 20f }
                                attrVal(parser, "after")?.toFloatOrNull()?.let { pSpaceAfter = it / 20f }
                                attrVal(parser, "line")?.toFloatOrNull()?.let { pLineSpacing = (it / 240f).coerceIn(1f, 3f) }
                            }
                        }
                        "ind" -> if (inParagraph) {
                            attrVal(parser, "left")?.toFloatOrNull()?.let { pLeftIndent = it / 20f }
                            attrVal(parser, "firstLine")?.toFloatOrNull()?.let { pFirstIndent = it / 20f }
                        }
                        "pBdr" -> if (inParagraph) {
                            inPBdr = true
                        }
                        "top", "bottom", "left", "right" -> if (inParagraph && inPBdr) {
                            val bVal = attrVal(parser, "val")
                            if (bVal != "none" && bVal != "nil") {
                                val bCol = attrVal(parser, "color")?.let { parseHexColor(it) } ?: pBorders.colorHex
                                pBorders = when (name) {
                                    "top" -> pBorders.copy(top = true, colorHex = bCol)
                                    "bottom" -> pBorders.copy(bottom = true, colorHex = bCol)
                                    "left" -> pBorders.copy(left = true, colorHex = bCol)
                                    else -> pBorders.copy(right = true, colorHex = bCol)
                                }
                            }
                        }
                        "numPr" -> if (inParagraph) {
                            pListType = ListType.BULLET
                        }
                        "ilvl" -> if (inParagraph) {
                            pListLevel = attrVal(parser, "val")?.toIntOrNull()?.coerceIn(0, 4) ?: 0
                        }
                        "numId" -> if (inParagraph) {
                            pListType = when (attrVal(parser, "val")) {
                                "2" -> ListType.NUMBERED
                                "3" -> ListType.MULTILEVEL
                                "0" -> ListType.NONE
                                else -> ListType.BULLET
                            }
                        }
                        "r" -> {
                            inRun = true
                            rBold = false
                            rItalic = false
                            rUnderlineStyle = UnderlineStyle.NONE
                            rUnderlineColor = null
                            rStrike = false
                            rDoubleStrike = false
                            rSuper = false
                            rSub = false
                            rAllCaps = false
                            rSmallCaps = false
                            rHidden = false
                            rCharSpacingTwips = 0f
                            rSpacingType = CharacterSpacingType.NORMAL
                            rSpacingByPt = 0f
                            rBaselineShiftPt = 0f
                            rPositionType = CharacterPositionType.NORMAL
                            rPositionByPt = 0f
                            rScalePct = 100
                            rKerningEnabled = false
                            rKernMinPt = null
                            rLigatures = OpenTypeLigatures.NONE
                            rNumSpacing = OpenTypeNumberSpacing.DEFAULT
                            rNumForms = OpenTypeNumberForms.DEFAULT
                            rStylisticSet = 0
                            rContextualAlternates = false
                            inStylisticSets = false
                            rTextEffect = TextEffect.NONE
                            rFont = "Calibri"
                            rSizePt = 12f
                            rColor = null
                            rHighlight = null
                            rText.clear()
                        }
                        "b" -> if (inRun) rBold = isTruthyVal(attrVal(parser, "val"))
                        "i" -> if (inRun) rItalic = isTruthyVal(attrVal(parser, "val"))
                        "u" -> if (inRun) {
                            val v = attrVal(parser, "val") ?: "single"
                            rUnderlineStyle = when (v.lowercase()) {
                                "none" -> UnderlineStyle.NONE
                                "double" -> UnderlineStyle.DOUBLE
                                "words" -> UnderlineStyle.WORDS_ONLY
                                "thick" -> UnderlineStyle.THICK
                                "dotted" -> UnderlineStyle.DOTTED
                                "dash", "dashed" -> UnderlineStyle.DASHED
                                "dotdash", "dashdot" -> UnderlineStyle.DASH_DOT
                                "dotdotdash", "dashdotdot" -> UnderlineStyle.DOT_DOT_DASH
                                "wave", "wavy" -> UnderlineStyle.WAVY
                                else -> UnderlineStyle.SINGLE
                            }
                            attrVal(parser, "color")?.takeIf { !it.equals("auto", ignoreCase = true) }?.let {
                                rUnderlineColor = parseHexColor(it)
                            }
                        }
                        "strike" -> if (inRun) rStrike = isTruthyVal(attrVal(parser, "val"))
                        "dstrike" -> if (inRun) rDoubleStrike = isTruthyVal(attrVal(parser, "val"))
                        "caps" -> if (inRun) rAllCaps = isTruthyVal(attrVal(parser, "val"))
                        "smallCaps" -> if (inRun) rSmallCaps = isTruthyVal(attrVal(parser, "val"))
                        "vanish" -> if (inRun) rHidden = isTruthyVal(attrVal(parser, "val"))
                        "position" -> if (inRun) {
                            val pt = attrVal(parser, "val")?.toFloatOrNull()?.div(2f) ?: 0f
                            rBaselineShiftPt = pt
                            rPositionType = when {
                                pt > 0.001f -> CharacterPositionType.RAISED
                                pt < -0.001f -> CharacterPositionType.LOWERED
                                else -> CharacterPositionType.NORMAL
                            }
                            rPositionByPt = kotlin.math.abs(pt)
                        }
                        "w" -> if (inRun) {
                            rScalePct = attrVal(parser, "val")?.toIntOrNull()?.coerceIn(1, 600) ?: 100
                        }
                        "kern" -> if (inRun) {
                            rKernMinPt = attrVal(parser, "val")?.toFloatOrNull()?.div(2f)
                            rKerningEnabled = rKernMinPt != null
                        }
                        "ligatures" -> if (inRun) {
                            val lv = attrVal(parser, "val")?.lowercase()
                            rLigatures = OpenTypeLigatures.entries.firstOrNull { it.w14Val.equals(lv, ignoreCase = true) }
                                ?: OpenTypeLigatures.NONE
                        }
                        "numSpacing" -> if (inRun) {
                            val nv = attrVal(parser, "val")?.lowercase()
                            rNumSpacing = OpenTypeNumberSpacing.entries.firstOrNull { it.w14Val.equals(nv, ignoreCase = true) }
                                ?: OpenTypeNumberSpacing.DEFAULT
                        }
                        "numForm" -> if (inRun) {
                            val fv = attrVal(parser, "val")?.lowercase()
                            rNumForms = OpenTypeNumberForms.entries.firstOrNull { it.w14Val.equals(fv, ignoreCase = true) }
                                ?: OpenTypeNumberForms.DEFAULT
                        }
                        "stylisticSets" -> if (inRun) {
                            inStylisticSets = true
                        }
                        "styleSet" -> if (inRun && inStylisticSets) {
                            val setId = attrVal(parser, "id")?.toIntOrNull()
                            val enabled = isTruthyVal(attrVal(parser, "val"))
                            if (enabled && setId != null && setId in 1..20 && rStylisticSet == 0) {
                                rStylisticSet = setId
                            }
                        }
                        "cntxtAlts" -> if (inRun) {
                            rContextualAlternates = isTruthyVal(attrVal(parser, "val"))
                        }
                        "shadow" -> if (inRun && isTruthyVal(attrVal(parser, "val"))) {
                            rTextEffect = TextEffect.SHADOW
                        }
                        "outline" -> if (inRun && isTruthyVal(attrVal(parser, "val"))) {
                            rTextEffect = TextEffect.OUTLINE
                        }
                        "glow" -> if (inRun) {
                            rTextEffect = TextEffect.GLOW
                        }
                        "reflection" -> if (inRun) {
                            rTextEffect = TextEffect.REFLECTION
                        }
                        "vertAlign" -> if (inRun) {
                            when (attrVal(parser, "val")) {
                                "superscript" -> rSuper = true
                                "subscript" -> rSub = true
                            }
                        }
                        "rFonts" -> if (inRun) {
                            val f = attrVal(parser, "ascii") ?: attrVal(parser, "cs") ?: attrVal(parser, "hAnsi")
                            if (!f.isNullOrBlank()) rFont = f
                        }
                        "sz" -> if (inRun) {
                            attrVal(parser, "val")?.toFloatOrNull()?.let { rSizePt = (it / 2f).coerceIn(1f, 1638f) }
                        }
                        "color" -> if (inRun) {
                            val v = attrVal(parser, "val")
                            if (v.equals("auto", ignoreCase = true)) {
                                rColor = null
                            } else {
                                v?.let { parseHexColor(it)?.let { c -> rColor = c } }
                            }
                        }
                        "highlight" -> if (inRun && rHighlight == null) {
                            rHighlight = parseHighlightColor(attrVal(parser, "val"))
                        }
                        "t" -> if (inRun || inTableCell) inRunText = true
                        "br" -> {
                            if (attrVal(parser, "type") == "page") {
                                blocks.add(PageBreakBlock())
                            } else if (inRun) {
                                rText.append("\n")
                            }
                        }
                        "blip" -> {
                            val embedId = attrVal(parser, "embed")
                            val target = embedId?.let { relMap[it] }
                            val path = target?.let { mediaPaths[it] }
                            if (path != null) {
                                blocks.add(ImageBlock(imagePath = path))
                            }
                        }
                        "oMath" -> {
                            inEquation = true
                        }
                        "pgSz" -> {
                            val w = attrVal(parser, "w")?.toFloatOrNull()?.div(20f)
                            val h = attrVal(parser, "h")?.toFloatOrNull()?.div(20f)
                            val orient = if (attrVal(parser, "orient") == "landscape") {
                                PageOrientation.LANDSCAPE
                            } else PageOrientation.PORTRAIT
                            if (w != null && h != null) {
                                section = section.copy(
                                    pageSize = matchPageSize(w, h),
                                    customWidthPt = w,
                                    customHeightPt = h,
                                    orientation = orient
                                )
                            }
                        }
                        "pgMar" -> {
                            val t = attrVal(parser, "top")?.toFloatOrNull()?.div(20f) ?: 72f
                            val b = attrVal(parser, "bottom")?.toFloatOrNull()?.div(20f) ?: 72f
                            val l = attrVal(parser, "left")?.toFloatOrNull()?.div(20f) ?: 72f
                            val r = attrVal(parser, "right")?.toFloatOrNull()?.div(20f) ?: 72f
                            section = section.copy(margins = PageMargins(t, b, l, r))
                        }
                        "cols" -> {
                            val num = attrVal(parser, "num")?.toIntOrNull()?.coerceIn(1, 3) ?: 1
                            val sep = attrVal(parser, "sep") == "1"
                            section = section.copy(columns = num, columnDivider = sep)
                        }
                    }
                }
                XmlPullParser.TEXT -> {
                    if (inRunText) {
                        if (inTableCell) cellText.append(parser.text)
                        else rText.append(parser.text)
                    }
                }
                XmlPullParser.END_TAG -> {
                    val name = localName(parser.name)
                    when (name) {
                        "t" -> inRunText = false
                        "pBdr" -> inPBdr = false
                        "stylisticSets" -> inStylisticSets = false
                        "r" -> {
                            if (inParagraph && !inTableCell) {
                                val built = TextRun(
                                    text = rText.toString(),
                                    fontFamily = rFont,
                                    fontSizePt = rSizePt,
                                    bold = rBold,
                                    italic = rItalic,
                                    underlineColorHex = rUnderlineColor,
                                    strikethrough = rStrike,
                                    doubleStrikethrough = rDoubleStrike,
                                    superscript = rSuper,
                                    subscript = rSub,
                                    colorHex = rColor,
                                    highlightHex = rHighlight,
                                    characterSpacingEm = if (rCharSpacingTwips != 0f) (rCharSpacingTwips / 20f) / rSizePt.coerceAtLeast(1f) else 0f,
                                    baselineShiftPt = rBaselineShiftPt,
                                    textScalePercent = rScalePct,
                                    spacingType = rSpacingType,
                                    spacingByPt = rSpacingByPt,
                                    positionType = rPositionType,
                                    positionByPt = rPositionByPt,
                                    kerningEnabled = rKerningEnabled,
                                    kerningMinPt = rKernMinPt,
                                    ligatures = rLigatures,
                                    numberSpacing = rNumSpacing,
                                    numberForms = rNumForms,
                                    stylisticSet = rStylisticSet,
                                    contextualAlternates = rContextualAlternates,
                                    allCaps = rAllCaps,
                                    smallCaps = rSmallCaps,
                                    hidden = rHidden,
                                    textEffect = rTextEffect
                                ).withUnderlineStyle(rUnderlineStyle, rUnderlineColor)
                                if (rText.isNotEmpty()) {
                                    currentRuns.add(built)
                                } else {
                                    lastEmptyRunProps = built
                                }
                            }
                            inRun = false
                        }
                        "p" -> {
                            if (inTableCell) {
                                if (cellText.isNotEmpty()) cellText.append("\n")
                            } else if (inParagraph) {
                                val runs = currentRuns.ifEmpty { listOf(lastEmptyRunProps ?: TextRun(text = "")) }
                                blocks.add(
                                    ParagraphBlock(
                                        styleName = pStyle,
                                        alignment = pAlign,
                                        lineSpacing = pLineSpacing,
                                        spaceBeforePt = pSpaceBefore,
                                        spaceAfterPt = pSpaceAfter,
                                        leftIndentPt = pLeftIndent,
                                        firstLineIndentPt = pFirstIndent,
                                        listType = pListType,
                                        listLevel = pListLevel,
                                        borders = pBorders,
                                        shadingColorHex = pShadingHex,
                                        runs = runs
                                    )
                                )
                                inParagraph = false
                            }
                        }
                        "tc" -> if (inTableCell) {
                            rowCells.add(
                                TableCell(
                                    text = cellText.toString().trimEnd(),
                                    colSpan = cellColSpan,
                                    backgroundColorHex = cellBgHex
                                )
                            )
                            inTableCell = false
                        }
                        "tr" -> if (inTableRow) {
                            if (rowCells.isNotEmpty()) tableRows.add(TableRow(cells = rowCells.toList()))
                            inTableRow = false
                        }
                        "tbl" -> if (inTable) {
                            if (tableRows.isNotEmpty()) blocks.add(TableBlock(rows = tableRows.toList()))
                            inTable = false
                        }
                        "oMath" -> inEquation = false
                    }
                }
            }
            event = parser.next()
        }
        return blocks to section
    }

    fun writeDocx(
        document: OfficeDocument,
        outputStream: OutputStream,
        password: String? = null
    ) {
        val rawOut = ByteArrayOutputStream()
        ZipOutputStream(rawOut).use { zos ->
            val mediaRelEntries = mutableListOf<Pair<String, String>>() // rId -> media/filename
            val imageRelLookup = mutableMapOf<String, String>() // blockId -> rId
            var relCounter = 1

            document.blocks.filterIsInstance<ImageBlock>().forEach { img ->
                val f = File(img.imagePath)
                if (f.exists()) {
                    val rId = "rId${relCounter++}"
                    val ext = f.extension.ifBlank { "png" }
                    val mediaName = "media/image_$relCounter.$ext"
                    mediaRelEntries.add(rId to mediaName)
                    imageRelLookup[img.id] = rId
                    zos.putNextEntry(ZipEntry("word/$mediaName"))
                    zos.write(f.readBytes())
                    zos.closeEntry()
                }
            }

            val sec = document.sections.firstOrNull() ?: DocumentSection()
            val hasHeader = sec.headerText.isNotBlank()
            val hasFooter = sec.footerText.isNotBlank()
            val headerRid = if (hasHeader) "rId${relCounter++}" else null
            val footerRid = if (hasFooter) "rId${relCounter++}" else null

            writeZipEntry(zos, "[Content_Types].xml", buildContentTypesXml(hasHeader, hasFooter, mediaRelEntries.isNotEmpty()))
            writeZipEntry(zos, "_rels/.rels", buildRootRelsXml())
            writeZipEntry(zos, "word/_rels/document.xml.rels", buildDocRelsXml(mediaRelEntries, headerRid, footerRid))
            writeZipEntry(zos, "word/styles.xml", buildStylesXml())
            if (hasHeader) writeZipEntry(zos, "word/header1.xml", buildSimpleHeaderFooterXml(sec.headerText, "hdr"))
            if (hasFooter) writeZipEntry(zos, "word/footer1.xml", buildSimpleHeaderFooterXml(sec.footerText, "ftr"))
            writeZipEntry(zos, "word/document.xml", buildDocumentXml(document, imageRelLookup, headerRid, footerRid))
        }
        val zipBytes = rawOut.toByteArray()
        if (!password.isNullOrEmpty()) {
            outputStream.write(encryptDocxBytes(zipBytes, password))
        } else {
            outputStream.write(zipBytes)
        }
    }

    private fun writeZipEntry(zos: ZipOutputStream, name: String, content: String) {
        zos.putNextEntry(ZipEntry(name))
        zos.write(content.toByteArray(Charsets.UTF_8))
        zos.closeEntry()
    }

    private fun buildContentTypesXml(hasHeader: Boolean, hasFooter: Boolean, hasImages: Boolean): String = buildString {
        append("""<?xml version="1.0" encoding="UTF-8" standalone="yes"?>""")
        append("""<Types xmlns="http://schemas.openxmlformats.org/package/2006/content-types">""")
        append("""<Default Extension="rels" ContentType="application/vnd.openxmlformats-package.relationships+xml"/>""")
        append("""<Default Extension="xml" ContentType="application/xml"/>""")
        if (hasImages) {
            append("""<Default Extension="png" ContentType="image/png"/>""")
            append("""<Default Extension="jpg" ContentType="image/jpeg"/>""")
        }
        append("""<Override PartName="/word/document.xml" ContentType="application/vnd.openxmlformats-officedocument.wordprocessingml.document.main+xml"/>""")
        append("""<Override PartName="/word/styles.xml" ContentType="application/vnd.openxmlformats-officedocument.wordprocessingml.styles+xml"/>""")
        if (hasHeader) append("""<Override PartName="/word/header1.xml" ContentType="application/vnd.openxmlformats-officedocument.wordprocessingml.header+xml"/>""")
        if (hasFooter) append("""<Override PartName="/word/footer1.xml" ContentType="application/vnd.openxmlformats-officedocument.wordprocessingml.footer+xml"/>""")
        append("</Types>")
    }

    private fun buildRootRelsXml(): String = """<?xml version="1.0" encoding="UTF-8" standalone="yes"?>
<Relationships xmlns="http://schemas.openxmlformats.org/package/2006/relationships">
  <Relationship Id="rId1" Type="http://schemas.openxmlformats.org/officeDocument/2006/relationships/officeDocument" Target="word/document.xml"/>
</Relationships>"""

    private fun buildDocRelsXml(
        media: List<Pair<String, String>>,
        headerRid: String?,
        footerRid: String?
    ): String = buildString {
        append("""<?xml version="1.0" encoding="UTF-8" standalone="yes"?>""")
        append("""<Relationships xmlns="http://schemas.openxmlformats.org/package/2006/relationships">""")
        append("""<Relationship Id="rIdStyles" Type="http://schemas.openxmlformats.org/officeDocument/2006/relationships/styles" Target="styles.xml"/>""")
        headerRid?.let {
            append("""<Relationship Id="$it" Type="http://schemas.openxmlformats.org/officeDocument/2006/relationships/header" Target="header1.xml"/>""")
        }
        footerRid?.let {
            append("""<Relationship Id="$it" Type="http://schemas.openxmlformats.org/officeDocument/2006/relationships/footer" Target="footer1.xml"/>""")
        }
        media.forEach { (rId, target) ->
            append("""<Relationship Id="$rId" Type="http://schemas.openxmlformats.org/officeDocument/2006/relationships/image" Target="$target"/>""")
        }
        append("</Relationships>")
    }

    private fun buildStylesXml(): String = """<?xml version="1.0" encoding="UTF-8" standalone="yes"?>
<w:styles xmlns:w="http://schemas.openxmlformats.org/wordprocessingml/2006/main">
  <w:style w:type="paragraph" w:default="1" w:styleId="Normal"><w:name w:val="Normal"/></w:style>
  <w:style w:type="paragraph" w:styleId="Heading1"><w:name w:val="Heading 1"/><w:rPr><w:b/><w:sz w:val="36"/></w:rPr></w:style>
  <w:style w:type="paragraph" w:styleId="Heading2"><w:name w:val="Heading 2"/><w:rPr><w:b/><w:sz w:val="28"/></w:rPr></w:style>
  <w:style w:type="paragraph" w:styleId="Title"><w:name w:val="Title"/><w:rPr><w:b/><w:sz w:val="52"/></w:rPr></w:style>
</w:styles>"""

    private fun buildSimpleHeaderFooterXml(text: String, rootTag: String): String = """<?xml version="1.0" encoding="UTF-8" standalone="yes"?>
<w:$rootTag xmlns:w="http://schemas.openxmlformats.org/wordprocessingml/2006/main">
  <w:p><w:r><w:t xml:space="preserve">${escapeXml(text)}</w:t></w:r></w:p>
</w:$rootTag>"""

    private fun buildDocumentXml(
        document: OfficeDocument,
        imageRelLookup: Map<String, String>,
        headerRid: String?,
        footerRid: String?
    ): String = buildString {
        append("""<?xml version="1.0" encoding="UTF-8" standalone="yes"?>""")
        append("""<w:document xmlns:w="http://schemas.openxmlformats.org/wordprocessingml/2006/main" xmlns:w14="http://schemas.microsoft.com/office/word/2010/wordml" xmlns:r="http://schemas.openxmlformats.org/officeDocument/2006/relationships" xmlns:wp="http://schemas.openxmlformats.org/drawingml/2006/wordprocessingDrawing" xmlns:a="http://schemas.openxmlformats.org/drawingml/2006/main" xmlns:pic="http://schemas.openxmlformats.org/drawingml/2006/picture">""")
        append("<w:body>")

        document.blocks.forEach { block ->
            when (block) {
                is ParagraphBlock -> append(serializeParagraph(block))
                is TableBlock -> append(serializeTable(block))
                is PageBreakBlock -> append("""<w:p><w:r><w:br w:type="page"/></w:r></w:p>""")
                is ColumnBreakBlock -> append("""<w:p><w:r><w:br w:type="column"/></w:r></w:p>""")
                is EquationBlock -> append("""<w:p><w:pPr><w:jc w:val="center"/></w:pPr><w:r><w:t>[Equation: ${escapeXml(block.latex)}]</w:t></w:r></w:p>""")
                is ShapeBlock -> append("""<w:p><w:r><w:t>[${escapeXml(block.shapeType.label)}: ${escapeXml(block.text)}]</w:t></w:r></w:p>""")
                is ImageBlock -> {
                    val rId = imageRelLookup[block.id]
                    if (rId != null) {
                        val cx = (block.widthPt * 12700).toLong()
                        val cy = (block.heightPt * 12700).toLong()
                        append("""<w:p><w:r><w:drawing><wp:inline><wp:extent cx="$cx" cy="$cy"/><wp:docPr id="1" name="Image"/><a:graphic><a:graphicData uri="http://schemas.openxmlformats.org/drawingml/2006/picture"><pic:pic><pic:blipFill><a:blip r:embed="$rId"/></pic:blipFill><pic:spPr><a:xfrm><a:ext cx="$cx" cy="$cy"/></a:xfrm></pic:spPr></pic:pic></a:graphicData></a:graphic></wp:inline></w:drawing></w:r></w:p>""")
                    }
                }
                is TocBlock -> append("""<w:p><w:r><w:b/><w:t>${escapeXml(block.title)}</w:t></w:r></w:p>""")
                is InkDrawingBlock -> append("""<w:p><w:r><w:t>[Ink Drawing (${block.strokes.size} strokes)]</w:t></w:r></w:p>""")
            }
        }

        val sec = document.sections.firstOrNull() ?: DocumentSection()
        val wTwips = (sec.effectiveWidthPt() * 20).toInt()
        val hTwips = (sec.effectiveHeightPt() * 20).toInt()
        val orientAttr = if (sec.orientation == PageOrientation.LANDSCAPE) " w:orient=\"landscape\"" else ""
        append("<w:sectPr>")
        headerRid?.let { append("""<w:headerReference w:type="default" r:id="$it"/>""") }
        footerRid?.let { append("""<w:footerReference w:type="default" r:id="$it"/>""") }
        append("""<w:pgSz w:w="$wTwips" w:h="$hTwips"$orientAttr/>""")
        append("""<w:pgMar w:top="${(sec.margins.topPt * 20).toInt()}" w:right="${(sec.margins.rightPt * 20).toInt()}" w:bottom="${(sec.margins.bottomPt * 20).toInt()}" w:left="${(sec.margins.leftPt * 20).toInt()}"/>""")
        if (sec.columns > 1) {
            val sepAttr = if (sec.columnDivider) " w:sep=\"1\"" else ""
            append("""<w:cols w:num="${sec.columns}" w:space="${(sec.columnSpacingPt * 20).toInt()}"$sepAttr/>""")
        }
        append("</w:sectPr>")
        append("</w:body></w:document>")
    }

    private fun serializeParagraph(p: ParagraphBlock): String = buildString {
        append("<w:p><w:pPr>")
        val styleId = p.styleName.replace(" ", "")
        append("""<w:pStyle w:val="$styleId"/>""")
        if (p.listType != ListType.NONE) {
            val numId = when (p.listType) {
                ListType.BULLET -> 1
                ListType.NUMBERED -> 2
                ListType.MULTILEVEL -> 3
                ListType.NONE -> 0
            }
            append("""<w:numPr><w:ilvl w:val="${p.listLevel}"/><w:numId w:val="$numId"/></w:numPr>""")
        }
        val b = p.borders
        if (b.top || b.bottom || b.left || b.right) {
            val bHex = String.format("%06X", (b.colorHex and 0xFFFFFF))
            val bSz = (b.widthPt * 8).toInt().coerceAtLeast(4)
            append("<w:pBdr>")
            if (b.top) append("""<w:top w:val="single" w:sz="$bSz" w:color="$bHex"/>""")
            if (b.left) append("""<w:left w:val="single" w:sz="$bSz" w:color="$bHex"/>""")
            if (b.bottom) append("""<w:bottom w:val="single" w:sz="$bSz" w:color="$bHex"/>""")
            if (b.right) append("""<w:right w:val="single" w:sz="$bSz" w:color="$bHex"/>""")
            append("</w:pBdr>")
        }
        p.shadingColorHex?.let { shd ->
            append("""<w:shd w:val="clear" w:color="auto" w:fill="${String.format("%06X", shd and 0xFFFFFF)}"/>""")
        }
        val jc = when (p.alignment) {
            TextAlignMode.LEFT -> "left"
            TextAlignMode.CENTER -> "center"
            TextAlignMode.RIGHT -> "right"
            TextAlignMode.JUSTIFY -> "both"
        }
        append("""<w:jc w:val="$jc"/>""")
        append("""<w:spacing w:before="${(p.spaceBeforePt * 20).toInt()}" w:after="${(p.spaceAfterPt * 20).toInt()}" w:line="${(p.lineSpacing * 240).toInt()}" w:lineRule="auto"/>""")
        if (p.leftIndentPt > 0 || p.firstLineIndentPt > 0) {
            append("""<w:ind w:left="${(p.leftIndentPt * 20).toInt()}" w:firstLine="${(p.firstLineIndentPt * 20).toInt()}"/>""")
        }
        append("</w:pPr>")
        val runsToWrite = p.runs.filter { !it.isTrackedDeletion }
        runsToWrite.forEach { r ->
            append("<w:r><w:rPr>")
            append("""<w:rFonts w:ascii="${escapeXml(r.fontFamily)}" w:hAnsi="${escapeXml(r.fontFamily)}" w:cs="${escapeXml(r.fontFamily)}"/>""")
            if (r.bold) append("<w:b/>")
            if (r.italic) append("<w:i/>")
            val uStyle = r.effectiveUnderlineStyle()
            if (uStyle != UnderlineStyle.NONE) {
                val uVal = when (uStyle) {
                    UnderlineStyle.SINGLE -> "single"
                    UnderlineStyle.WORDS_ONLY -> "words"
                    UnderlineStyle.DOUBLE -> "double"
                    UnderlineStyle.THICK -> "thick"
                    UnderlineStyle.DOTTED -> "dotted"
                    UnderlineStyle.DASHED -> "dash"
                    UnderlineStyle.DASH_DOT -> "dotDash"
                    UnderlineStyle.DOT_DOT_DASH -> "dotDotDash"
                    UnderlineStyle.WAVY -> "wave"
                    UnderlineStyle.NONE -> "none"
                }
                val uColAttr = r.underlineColorHex?.let {
                    """ w:color="${String.format("%06X", it and 0xFFFFFF)}""""
                } ?: ""
                append("""<w:u w:val="$uVal"$uColAttr/>""")
            }
            if (r.strikethrough) append("<w:strike/>")
            if (r.doubleStrikethrough) append("<w:dstrike/>")
            if (r.allCaps) append("<w:caps/>")
            if (r.smallCaps) append("<w:smallCaps/>")
            if (r.hidden) append("<w:vanish/>")
            val effSpacingPt = r.effectiveSpacingPt()
            if (effSpacingPt != 0f) {
                val twips = (effSpacingPt * 20f).toInt()
                append("""<w:spacing w:val="$twips"/>""")
            }
            val effPosPt = r.effectivePositionPt()
            if (effPosPt != 0f) {
                append("""<w:position w:val="${(effPosPt * 2f).toInt()}"/>""")
            }
            if (r.textScalePercent != 100) {
                append("""<w:w w:val="${r.textScalePercent}"/>""")
            }
            val effKernPt = if (r.kerningEnabled) (r.kerningMinPt ?: r.fontSizePt) else r.kerningMinPt
            effKernPt?.let { k ->
                append("""<w:kern w:val="${(k * 2f).toInt()}"/>""")
            }
            if (r.ligatures != OpenTypeLigatures.NONE) {
                append("""<w14:ligatures w14:val="${r.ligatures.w14Val}"/>""")
            }
            if (r.numberSpacing != OpenTypeNumberSpacing.DEFAULT) {
                append("""<w14:numSpacing w14:val="${r.numberSpacing.w14Val}"/>""")
            }
            if (r.numberForms != OpenTypeNumberForms.DEFAULT) {
                append("""<w14:numForm w14:val="${r.numberForms.w14Val}"/>""")
            }
            if (r.stylisticSet in 1..20) {
                val setId = String.format(Locale.US, "%02d", r.stylisticSet)
                append("""<w14:stylisticSets><w14:styleSet w14:id="$setId" w14:val="1"/></w14:stylisticSets>""")
            }
            if (r.contextualAlternates) {
                append("""<w14:cntxtAlts w14:val="1"/>""")
            }
            when (r.textEffect) {
                TextEffect.SHADOW -> append("<w:shadow/>")
                TextEffect.OUTLINE -> append("<w:outline/>")
                TextEffect.GLOW -> append("<w:glow/>")
                TextEffect.REFLECTION -> append("<w:reflection/>")
                TextEffect.NONE -> Unit
            }
            if (r.superscript) append("""<w:vertAlign w:val="superscript"/>""")
            else if (r.subscript) append("""<w:vertAlign w:val="subscript"/>""")
            append("""<w:sz w:val="${(r.fontSizePt * 2).toInt()}"/><w:szCs w:val="${(r.fontSizePt * 2).toInt()}"/>""")
            val hex = r.colorHex?.let { String.format("%06X", (it and 0xFFFFFF)) } ?: "auto"
            append("""<w:color w:val="$hex"/>""")
            r.highlightHex?.let { hl ->
                append("""<w:highlight w:val="${closestWordHighlightName(hl)}"/>""")
                append("""<w:shd w:val="clear" w:color="auto" w:fill="${String.format("%06X", hl and 0xFFFFFF)}"/>""")
            }
            append("</w:rPr>")
            val lines = r.text.split("\n")
            lines.forEachIndexed { idx, seg ->
                if (idx > 0) append("<w:br/>")
                if (seg.isNotEmpty() || lines.size == 1) {
                    append("""<w:t xml:space="preserve">${escapeXml(seg)}</w:t>""")
                }
            }
            append("</w:r>")
        }
        append("</w:p>")
    }

    private fun serializeTable(t: TableBlock): String = buildString {
        append("""<w:tbl><w:tblPr><w:tblBorders><w:top w:val="single" w:sz="4"/><w:left w:val="single" w:sz="4"/><w:bottom w:val="single" w:sz="4"/><w:right w:val="single" w:sz="4"/><w:insideH w:val="single" w:sz="4"/><w:insideV w:val="single" w:sz="4"/></w:tblBorders></w:tblPr>""")
        t.rows.forEach { row ->
            append("<w:tr>")
            row.cells.filter { !it.isMergedPlaceholder }.forEach { cell ->
                append("<w:tc><w:tcPr>")
                if (cell.colSpan > 1) append("""<w:gridSpan w:val="${cell.colSpan}"/>""")
                cell.backgroundColorHex?.let { bg ->
                    append("""<w:shd w:val="clear" w:color="auto" w:fill="${String.format("%06X", bg and 0xFFFFFF)}"/>""")
                }
                append("</w:tcPr><w:p><w:r><w:rPr>")
                if (cell.bold) append("<w:b/>")
                append("""<w:sz w:val="${(cell.fontSizePt * 2).toInt()}"/></w:rPr><w:t xml:space="preserve">${escapeXml(cell.text)}</w:t></w:r></w:p></w:tc>""")
            }
            append("</w:tr>")
        }
        append("</w:tbl>")
    }

    private fun localName(raw: String): String = raw.substringAfter(':')

    private fun attrVal(parser: XmlPullParser, local: String): String? {
        for (i in 0 until parser.attributeCount) {
            if (parser.getAttributeName(i).substringAfter(':') == local) {
                return parser.getAttributeValue(i)
            }
        }
        return null
    }

    private fun parseHexColor(hex: String): Long? {
        val clean = hex.removePrefix("#").trim()
        if (clean.length != 6) return null
        return clean.toLongOrNull(16)?.or(0xFF000000)
    }

    private fun isTruthyVal(v: String?): Boolean = v != "0" && !v.equals("false", ignoreCase = true)

    private fun parseHighlightColor(raw: String?): Long? = when (raw?.lowercase()) {
        "yellow" -> 0xFFFFFF00L
        "brightgreen" -> 0xFF00FF00L
        "green" -> 0xFF008000L
        "turquoise", "cyan" -> 0xFF00FFFFL
        "pink", "magenta" -> 0xFFFF00FFL
        "blue" -> 0xFF0000FFL
        "red" -> 0xFFFF0000L
        "darkblue" -> 0xFF000080L
        "teal", "darkcyan" -> 0xFF008080L
        "violet", "darkmagenta" -> 0xFF800080L
        "darkred" -> 0xFF800000L
        "darkyellow" -> 0xFF808000L
        "darkgray" -> 0xFF808080L
        "lightgray" -> 0xFFC0C0C0L
        "black" -> 0xFF000000L
        "none", null -> null
        else -> parseHexColor(raw)
    }

    private fun closestWordHighlightName(hex: Long): String = when (hex) {
        0xFFFFFF00L, 0xFFFFFF66L -> "yellow"
        0xFF00FF00L, 0xFF99FF99L, 0xFF90EE90L -> "green"
        0xFF00FFFFL, 0xFF80F0FFL -> "cyan"
        0xFFFF00FFL, 0xFFFFB3E6L, 0xFFFFB6C1L -> "magenta"
        0xFF0000FFL, 0xFFCFE4FAL -> "blue"
        0xFFFF0000L, 0xFFFFD8B0L -> "red"
        0xFF000080L, 0xFF103F91L -> "darkBlue"
        0xFF008080L -> "darkCyan"
        0xFF008000L, 0xFF107C10L -> "darkGreen"
        0xFF800080L -> "darkMagenta"
        0xFF800000L -> "darkRed"
        0xFF808000L, 0xFFE6C200L -> "darkYellow"
        0xFF808080L, 0xFF8A8886L -> "darkGray"
        0xFFC0C0C0L, 0xFFD9D9D9L -> "lightGray"
        0xFF000000L -> "black"
        else -> "yellow"
    }

    private fun mapWordStyleName(raw: String): String = when {
        raw.equals("Heading1", true) -> "Heading 1"
        raw.equals("Heading2", true) -> "Heading 2"
        raw.equals("Heading3", true) -> "Heading 3"
        raw.equals("Heading4", true) -> "Heading 4"
        raw.equals("Title", true) -> "Title"
        raw.equals("Subtitle", true) -> "Subtitle"
        raw.equals("NoSpacing", true) -> "No Spacing"
        raw.equals("Quote", true) -> "Quote"
        raw.equals("IntenseQuote", true) -> "Intense Quote"
        raw.equals("Strong", true) -> "Strong"
        raw.equals("Emphasis", true) -> "Emphasis"
        else -> "Normal"
    }

    private fun matchPageSize(w: Float, h: Float): PageSize {
        val minD = minOf(w, h)
        val maxD = maxOf(w, h)
        return PageSize.entries.firstOrNull {
            it != PageSize.CUSTOM && kotlin.math.abs(it.widthPt - minD) < 12f && kotlin.math.abs(it.heightPt - maxD) < 12f
        } ?: PageSize.CUSTOM
    }

    private fun escapeXml(s: String): String = s
        .replace("&", "&amp;")
        .replace("<", "&lt;")
        .replace(">", "&gt;")
        .replace("\"", "&quot;")
        .replace("'", "&apos;")
}
