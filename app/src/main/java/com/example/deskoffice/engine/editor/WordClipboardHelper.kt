package com.example.deskoffice.engine.editor

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.graphics.Typeface
import android.net.Uri
import android.text.Html
import android.text.Spanned
import android.text.style.AbsoluteSizeSpan
import android.text.style.AlignmentSpan
import android.text.style.BackgroundColorSpan
import android.text.style.ForegroundColorSpan
import android.text.style.RelativeSizeSpan
import android.text.style.StrikethroughSpan
import android.text.style.StyleSpan
import android.text.style.SubscriptSpan
import android.text.style.SuperscriptSpan
import android.text.style.TypefaceSpan
import android.text.style.UnderlineSpan
import com.example.deskoffice.model.CopiedFormatStyle
import com.example.deskoffice.model.CopiedParagraph
import com.example.deskoffice.model.CopiedParagraphFormat
import com.example.deskoffice.model.ParagraphBlock
import com.example.deskoffice.model.RichClipboardPayload
import com.example.deskoffice.model.TextAlignMode
import com.example.deskoffice.model.TextRun
import java.util.UUID

data class SystemClipboardSnapshot(
    val plainText: String? = null,
    val htmlText: String? = null,
    val imageUri: Uri? = null
) {
    val hasTextOrHtml: Boolean get() = !plainText.isNullOrEmpty() || !htmlText.isNullOrEmpty()
    val hasImage: Boolean get() = imageUri != null
    val hasAnyContent: Boolean get() = hasTextOrHtml || hasImage
}

object WordClipboardHelper {

    fun argbToCssHex(argb: Long): String {
        val rgb = (argb and 0xFFFFFFL).toInt()
        return String.format("#%06X", rgb)
    }

    private fun escapeHtml(text: String): String = buildString(text.length + 16) {
        for (ch in text) {
            when (ch) {
                '&' -> append("&amp;")
                '<' -> append("&lt;")
                '>' -> append("&gt;")
                '"' -> append("&quot;")
                '\n' -> append("<br/>")
                else -> append(ch)
            }
        }
    }

    fun toHtml(paragraphs: List<CopiedParagraph>): String {
        if (paragraphs.isEmpty()) return ""
        return buildString {
            paragraphs.forEach { cp ->
                val pf = cp.paragraphFormat
                val pAlign = when (pf.alignment) {
                    TextAlignMode.LEFT -> "left"
                    TextAlignMode.CENTER -> "center"
                    TextAlignMode.RIGHT -> "right"
                    TextAlignMode.JUSTIFY -> "justify"
                }
                val pStyles = mutableListOf(
                    "text-align:$pAlign",
                    "line-height:${pf.lineSpacing}"
                )
                pf.shadingColorHex?.let {
                    pStyles.add("background-color:${argbToCssHex(it)}")
                }
                append("<p style=\"${pStyles.joinToString(";")}\">")
                cp.runs.forEach { r ->
                    if (r.text.isEmpty()) return@forEach
                    val styles = mutableListOf<String>()
                    styles.add("font-family:'${r.fontFamily}'")
                    styles.add("font-size:${r.fontSizePt}pt")
                    r.colorHex?.let { styles.add("color:${argbToCssHex(it)}") }
                    if (r.bold) styles.add("font-weight:bold")
                    if (r.italic) styles.add("font-style:italic")
                    val decos = mutableListOf<String>()
                    if (r.hasAnyUnderline()) decos.add("underline")
                    if (r.strikethrough || r.doubleStrikethrough) decos.add("line-through")
                    if (decos.isNotEmpty()) styles.add("text-decoration:${decos.joinToString(" ")}")
                    r.highlightHex?.let { styles.add("background-color:${argbToCssHex(it)}") }
                    if (r.characterSpacingEm != 0f) styles.add("letter-spacing:${r.characterSpacingEm}em")
                    if (r.allCaps) styles.add("text-transform:uppercase")
                    if (r.smallCaps) styles.add("font-variant:small-caps")

                    val content = escapeHtml(r.text)
                    val wrapped = when {
                        r.superscript -> "<sup>$content</sup>"
                        r.subscript -> "<sub>$content</sub>"
                        else -> content
                    }
                    append("<span style=\"${styles.joinToString(";")}\">$wrapped</span>")
                }
                append("</p>")
            }
        }
    }

    fun fromHtml(html: String): List<CopiedParagraph> {
        if (html.isBlank()) return emptyList()
        val spanned: Spanned = runCatching {
            Html.fromHtml(html, Html.FROM_HTML_MODE_LEGACY)
        }.getOrNull() ?: return html
            .replace(Regex("<br\\s*/?>", RegexOption.IGNORE_CASE), "\n")
            .replace(Regex("</p\\s*>", RegexOption.IGNORE_CASE), "\n")
            .replace(Regex("<[^>]+>"), "")
            .trimEnd('\n')
            .split("\n")
            .map { line -> CopiedParagraph(runs = if (line.isEmpty()) emptyList() else listOf(TextRun(text = line))) }

        val fullText = spanned.toString().trimEnd('\n')
        if (fullText.isEmpty()) return emptyList()

        val boundaries = sortedSetOf(0, fullText.length)
        val spans = spanned.getSpans(0, fullText.length, Any::class.java)
        spans.forEach { sp ->
            val s = spanned.getSpanStart(sp).coerceIn(0, fullText.length)
            val e = spanned.getSpanEnd(sp).coerceIn(0, fullText.length)
            if (s < e) {
                boundaries.add(s)
                boundaries.add(e)
            }
        }
        fullText.forEachIndexed { idx, ch ->
            if (ch == '\n') {
                boundaries.add(idx)
                boundaries.add(idx + 1)
            }
        }

        val sortedPts = boundaries.toList()
        val paragraphs = mutableListOf<CopiedParagraph>()
        var currentRuns = mutableListOf<TextRun>()
        var currentAlign = TextAlignMode.LEFT

        for (i in 0 until sortedPts.lastIndex) {
            val s = sortedPts[i]
            val e = sortedPts[i + 1]
            if (s >= e) continue
            val seg = fullText.substring(s, e)
            if (seg == "\n") {
                paragraphs.add(
                    CopiedParagraph(
                        runs = RunEditingEngine.mergeAdjacentRuns(currentRuns),
                        paragraphFormat = CopiedParagraphFormat(alignment = currentAlign)
                    )
                )
                currentRuns = mutableListOf()
                currentAlign = TextAlignMode.LEFT
                continue
            }

            var run = TextRun(id = UUID.randomUUID().toString(), text = seg)
            val activeSpans = spanned.getSpans(s, e, Any::class.java)
            for (sp in activeSpans) {
                when (sp) {
                    is StyleSpan -> {
                        if (sp.style == Typeface.BOLD || sp.style == Typeface.BOLD_ITALIC) run = run.copy(bold = true)
                        if (sp.style == Typeface.ITALIC || sp.style == Typeface.BOLD_ITALIC) run = run.copy(italic = true)
                    }
                    is UnderlineSpan -> run = run.copy(underline = true)
                    is StrikethroughSpan -> run = run.copy(strikethrough = true)
                    is SuperscriptSpan -> run = run.copy(superscript = true)
                    is SubscriptSpan -> run = run.copy(subscript = true)
                    is ForegroundColorSpan -> run = run.copy(colorHex = (sp.foregroundColor.toLong() and 0xFFFFFFFFL) or 0xFF000000L)
                    is BackgroundColorSpan -> run = run.copy(highlightHex = (sp.backgroundColor.toLong() and 0xFFFFFFFFL) or 0xFF000000L)
                    is TypefaceSpan -> sp.family?.takeIf { it.isNotBlank() }?.let { run = run.copy(fontFamily = it) }
                    is AbsoluteSizeSpan -> {
                        val pt = if (sp.dip) sp.size.toFloat() else (sp.size.toFloat() / 1.33f).coerceIn(8f, 72f)
                        run = run.copy(fontSizePt = pt)
                    }
                    is RelativeSizeSpan -> run = run.copy(fontSizePt = (12f * sp.sizeChange).coerceIn(8f, 72f))
                    is AlignmentSpan -> {
                        currentAlign = when (sp.alignment) {
                            android.text.Layout.Alignment.ALIGN_CENTER -> TextAlignMode.CENTER
                            android.text.Layout.Alignment.ALIGN_OPPOSITE -> TextAlignMode.RIGHT
                            else -> TextAlignMode.LEFT
                        }
                    }
                }
            }
            currentRuns.add(run)
        }
        paragraphs.add(
            CopiedParagraph(
                runs = RunEditingEngine.mergeAdjacentRuns(currentRuns),
                paragraphFormat = CopiedParagraphFormat(alignment = currentAlign)
            )
        )
        return paragraphs
    }

    fun writeToSystemClipboard(context: Context, payload: RichClipboardPayload) {
        val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager ?: return
        val clip = if (payload.htmlText.isNotEmpty()) {
            ClipData.newHtmlText("DeskOffice", payload.plainText, payload.htmlText)
        } else {
            ClipData.newPlainText("DeskOffice", payload.plainText)
        }
        runCatching { cm.setPrimaryClip(clip) }
    }

    fun clearSystemClipboard(context: Context) {
        val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager ?: return
        runCatching {
            if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.P) {
                cm.clearPrimaryClip()
            } else {
                cm.setPrimaryClip(ClipData.newPlainText("", ""))
            }
        }
    }

    fun readSystemClipboard(context: Context): SystemClipboardSnapshot {
        val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager ?: return SystemClipboardSnapshot()
        val clip = cm.primaryClip ?: return SystemClipboardSnapshot()
        if (clip.itemCount == 0) return SystemClipboardSnapshot()
        val item = clip.getItemAt(0)
        val html = item.htmlText?.takeIf { it.isNotBlank() }
        val plain = runCatching { item.coerceToText(context)?.toString() }.getOrNull()?.takeIf { it.isNotEmpty() }
        val uri = item.uri
        val isImageUri = uri != null && (
            clip.description?.hasMimeType("image/*") == true ||
                runCatching { context.contentResolver.getType(uri)?.startsWith("image/") == true }.getOrDefault(false)
            )
        return SystemClipboardSnapshot(
            plainText = plain,
            htmlText = html,
            imageUri = if (isImageUri) uri else null
        )
    }

    fun applyCharStyleFrom(target: TextRun, style: TextRun): TextRun = target.copy(
        fontFamily = style.fontFamily,
        fontSizePt = style.fontSizePt,
        bold = style.bold,
        italic = style.italic,
        underline = style.underline,
        doubleUnderline = style.doubleUnderline,
        underlineStyle = style.effectiveUnderlineStyle(),
        underlineColorHex = style.underlineColorHex,
        strikethrough = style.strikethrough,
        doubleStrikethrough = style.doubleStrikethrough,
        superscript = style.superscript,
        subscript = style.subscript,
        colorHex = style.colorHex,
        highlightHex = style.highlightHex,
        characterSpacingEm = style.characterSpacingEm,
        baselineShiftPt = style.baselineShiftPt,
        textScalePercent = style.textScalePercent,
        spacingType = style.spacingType,
        spacingByPt = style.spacingByPt,
        positionType = style.positionType,
        positionByPt = style.positionByPt,
        kerningEnabled = style.kerningEnabled,
        kerningMinPt = style.kerningMinPt,
        ligatures = style.ligatures,
        numberSpacing = style.numberSpacing,
        numberForms = style.numberForms,
        stylisticSet = style.stylisticSet,
        contextualAlternates = style.contextualAlternates,
        allCaps = style.allCaps,
        smallCaps = style.smallCaps,
        hidden = style.hidden,
        textEffect = style.textEffect,
        textEffectPreset = style.textEffectPreset,
        textEffectColorHex = style.textEffectColorHex
    )

    fun applyParagraphFormatFrom(target: ParagraphBlock, pf: CopiedParagraphFormat): ParagraphBlock = target.copy(
        styleName = pf.styleName,
        alignment = pf.alignment,
        lineSpacing = pf.lineSpacing,
        spaceBeforePt = pf.spaceBeforePt,
        spaceAfterPt = pf.spaceAfterPt,
        leftIndentPt = pf.leftIndentPt,
        rightIndentPt = pf.rightIndentPt,
        firstLineIndentPt = pf.firstLineIndentPt,
        hangingIndentPt = pf.hangingIndentPt,
        listType = pf.listType,
        listLevel = pf.listLevel,
        bulletSymbol = pf.bulletSymbol,
        numberingStyle = pf.numberingStyle,
        borders = pf.borders,
        shadingColorHex = pf.shadingColorHex
    )

    fun captureFormatStyle(para: ParagraphBlock, selStart: Int, selEnd: Int, pending: TextRun? = null): CopiedFormatStyle {
        val rawRun = RunEditingEngine.runsInRange(para, selStart, selEnd, pending).firstOrNull()
            ?: RunEditingEngine.effectiveRunAt(para, selStart, pending)
        val cleanRun = rawRun.copy(id = "", text = "", bookmarkName = null, isTrackedInsertion = false, isTrackedDeletion = false)
        return CopiedFormatStyle(
            charFormat = cleanRun,
            paragraphFormat = CopiedParagraphFormat.fromParagraph(para)
        )
    }
}
