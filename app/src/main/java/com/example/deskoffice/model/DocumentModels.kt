package com.example.deskoffice.model

import java.util.UUID

enum class DocumentFormat(val extension: String, val mimeType: String, val label: String) {
    DOCX("docx", "application/vnd.openxmlformats-officedocument.wordprocessingml.document", "Word Document (.docx)"),
    DOC("doc", "application/msword", "Word 97-2003 (.doc)"),
    DOTX("dotx", "application/vnd.openxmlformats-officedocument.wordprocessingml.template", "Word Template (.dotx)"),
    RTF("rtf", "application/rtf", "Rich Text Format (.rtf)"),
    TXT("txt", "text/plain", "Plain Text (.txt)"),
    ODT("odt", "application/vnd.oasis.opendocument.text", "OpenDocument Text (.odt)"),
    PDF("pdf", "application/pdf", "PDF Document (.pdf)"),
    HTML("html", "text/html", "Web Page (.html)")
}

enum class PageSize(val label: String, val widthPt: Float, val heightPt: Float) {
    A3("A3", 841.89f, 1190.55f),
    A4("A4", 595.28f, 841.89f),
    A5("A5", 419.53f, 595.28f),
    A6("A6", 297.64f, 419.53f),
    LETTER("Letter", 612f, 792f),
    LEGAL("Legal", 612f, 1008f),
    EXECUTIVE("Executive", 522f, 756f),
    CUSTOM("Custom", 595.28f, 841.89f)
}

enum class PageOrientation { PORTRAIT, LANDSCAPE }

enum class SectionBreakType { NEXT_PAGE, CONTINUOUS }

enum class TextAlignMode { LEFT, CENTER, RIGHT, JUSTIFY }

enum class ListType { NONE, BULLET, NUMBERED, MULTILEVEL }

enum class TextEffect { NONE, SHADOW, OUTLINE, GLOW, REFLECTION }

enum class UnderlineStyle(val label: String) {
    NONE("(none)"),
    SINGLE("Single"),
    WORDS_ONLY("Words only"),
    DOUBLE("Double"),
    DOTTED("Dotted"),
    THICK("Thick"),
    DASHED("Dashed"),
    DASH_DOT("Dot dash"),
    DOT_DOT_DASH("Dot dot dash"),
    WAVY("Wave")
}

enum class CharacterSpacingType(val label: String) {
    NORMAL("Normal"),
    EXPANDED("Expanded"),
    CONDENSED("Condensed")
}

enum class CharacterPositionType(val label: String) {
    NORMAL("Normal"),
    RAISED("Raised"),
    LOWERED("Lowered")
}

enum class OpenTypeLigatures(val label: String, val w14Val: String) {
    NONE("None", "none"),
    STANDARD("Standard Only", "standard"),
    STANDARD_CONTEXTUAL("Standard and Contextual", "contextual"),
    HISTORICAL_DISCRETIONARY("Historical and Discretionary", "historicalDiscretional"),
    ALL("All", "all")
}

enum class OpenTypeNumberSpacing(val label: String, val w14Val: String) {
    DEFAULT("Default", "default"),
    PROPORTIONAL("Proportional", "proportional"),
    TABULAR("Tabular", "tabular")
}

enum class OpenTypeNumberForms(val label: String, val w14Val: String) {
    DEFAULT("Default", "default"),
    LINING("Lining", "lining"),
    OLD_STYLE("Old-style", "oldStyle")
}

enum class ObjectWrapping { INLINE, SQUARE, TIGHT, TOP_BOTTOM, BEHIND_TEXT, IN_FRONT_OF_TEXT }

enum class VerticalAlign { TOP, CENTER, BOTTOM }

enum class ViewMode { PRINT_LAYOUT, READ_MODE, WEB_LAYOUT, OUTLINE_VIEW, DRAFT_VIEW }

enum class RibbonTab(
    val title: String,
    val bnTitle: String,
    val isContextual: Boolean = false,
    val isHidden: Boolean = false
) {
    FILE("File", "ফাইল"),
    HOME("Home", "হোম"),
    INSERT("Insert", "ইনসার্ট"),
    DRAW("Draw", "ড্র", isHidden = true),
    DESIGN("Design", "ডিজাইন", isHidden = true),
    LAYOUT("Layout", "লেআউট"),
    REFERENCES("References", "রেফারেন্স", isHidden = true),
    MAILINGS("Mailings", "মেইলিংস", isHidden = true),
    REVIEW("Review", "রিভিউ"),
    VIEW("View", "ভিউ"),
    HELP("Help", "হেল্প", isHidden = true),
    // Contextual Tabs
    TABLE_DESIGN("Table Design", "টেবিল ডিজাইন", isContextual = true),
    TABLE_LAYOUT("Table Layout", "টেবিল লেআউট", isContextual = true),
    PICTURE_FORMAT("Picture Format", "পিকচার ফরম্যাট", isContextual = true),
    SHAPE_FORMAT("Shape Format", "শেপ ফরম্যাট", isContextual = true),
    HEADER_FOOTER("Header & Footer", "হেডার ও ফুটার", isContextual = true),
    EQUATION_TOOLS("Equation", "ইকুয়েশন", isContextual = true);

    fun tabSlug(): String = ribbonSlug(title)

    companion object {
        val VISIBLE_MAIN_TABS: List<RibbonTab> = listOf(FILE, HOME, INSERT, LAYOUT, REVIEW, VIEW)
        val HIDDEN_TABS: Set<RibbonTab> = setOf(DRAW, DESIGN, REFERENCES, MAILINGS, HELP)
        val CONTEXTUAL_TABS: Set<RibbonTab> = setOf(
            TABLE_DESIGN,
            TABLE_LAYOUT,
            PICTURE_FORMAT,
            SHAPE_FORMAT,
            HEADER_FOOTER,
            EQUATION_TOOLS
        )

        fun ribbonSlug(label: String): String =
            label.lowercase()
                .replace("&", "")
                .replace(Regex("[^a-z0-9]+"), "_")
                .trim('_')
    }
}

enum class ShapeType(val label: String) {
    RECTANGLE("Rectangle"),
    ROUNDED_RECT("Rounded Rectangle"),
    OVAL("Oval"),
    TRIANGLE("Triangle"),
    ARROW_RIGHT("Right Arrow"),
    STAR("Star"),
    CALLOUT("Callout"),
    LINE("Line"),
    TEXT_BOX("Text Box"),
    WORD_ART("WordArt"),
    SMART_ART_PROCESS("SmartArt: Process"),
    SMART_ART_HIERARCHY("SmartArt: Hierarchy"),
    CHART_BAR("Bar Chart"),
    CHART_LINE("Line Chart"),
    CHART_PIE("Pie Chart"),
    SIGNATURE_LINE("Signature Line")
}

data class PageMargins(
    val topPt: Float = 72f,
    val bottomPt: Float = 72f,
    val leftPt: Float = 72f,
    val rightPt: Float = 72f
)

data class PageBorderConfig(
    val enabled: Boolean = false,
    val colorHex: Long = 0xFF185ABD,
    val widthPt: Float = 1.5f,
    val style: String = "Solid" // Solid, Double, Dashed
)

data class WatermarkConfig(
    val enabled: Boolean = false,
    val text: String = "CONFIDENTIAL",
    val colorHex: Long = 0x33605E5C,
    val angleDeg: Float = -45f,
    val fontSizePt: Float = 54f
)

data class DocumentSection(
    val id: String = UUID.randomUUID().toString(),
    val pageSize: PageSize = PageSize.A4,
    val customWidthPt: Float = 595.28f,
    val customHeightPt: Float = 841.89f,
    val orientation: PageOrientation = PageOrientation.PORTRAIT,
    val margins: PageMargins = PageMargins(),
    val columns: Int = 1,
    val columnSpacingPt: Float = 24f,
    val columnDivider: Boolean = false,
    val breakType: SectionBreakType = SectionBreakType.NEXT_PAGE,
    val lineNumbers: Boolean = false,
    val hyphenation: Boolean = false,
    val differentFirstPage: Boolean = false,
    val differentOddEven: Boolean = false,
    val headerText: String = "",
    val firstPageHeaderText: String = "",
    val evenPageHeaderText: String = "",
    val footerText: String = "",
    val firstPageFooterText: String = "",
    val evenPageFooterText: String = "",
    val showPageNumbers: Boolean = true,
    val pageNumberFormat: String = "1, 2, 3",
    val pageNumberPosition: String = "Bottom",
    val pageColorHex: Long = 0xFFFFFFFF,
    val pageBorder: PageBorderConfig = PageBorderConfig(),
    val watermark: WatermarkConfig = WatermarkConfig()
) {
    fun effectiveWidthPt(): Float {
        val w = if (pageSize == PageSize.CUSTOM) customWidthPt else pageSize.widthPt
        val h = if (pageSize == PageSize.CUSTOM) customHeightPt else pageSize.heightPt
        return if (orientation == PageOrientation.PORTRAIT) w else h
    }

    fun effectiveHeightPt(): Float {
        val w = if (pageSize == PageSize.CUSTOM) customWidthPt else pageSize.widthPt
        val h = if (pageSize == PageSize.CUSTOM) customHeightPt else pageSize.heightPt
        return if (orientation == PageOrientation.PORTRAIT) h else w
    }
}

data class TextRun(
    val id: String = UUID.randomUUID().toString(),
    val text: String = "",
    val fontFamily: String = "Calibri",
    val fontSizePt: Float = 12f,
    val bold: Boolean = false,
    val italic: Boolean = false,
    val underline: Boolean = false,
    val doubleUnderline: Boolean = false,
    val underlineStyle: UnderlineStyle = UnderlineStyle.NONE,
    val underlineColorHex: Long? = null,
    val strikethrough: Boolean = false,
    val doubleStrikethrough: Boolean = false,
    val superscript: Boolean = false,
    val subscript: Boolean = false,
    val colorHex: Long? = null, // null = Automatic (adapts to dark/light/page contrast)
    val highlightHex: Long? = null,
    val characterSpacingEm: Float = 0f,
    val baselineShiftPt: Float = 0f,
    val textScalePercent: Int = 100,
    val spacingType: CharacterSpacingType = CharacterSpacingType.NORMAL,
    val spacingByPt: Float = 0f,
    val positionType: CharacterPositionType = CharacterPositionType.NORMAL,
    val positionByPt: Float = 0f,
    val kerningEnabled: Boolean = false,
    val kerningMinPt: Float? = null,
    val ligatures: OpenTypeLigatures = OpenTypeLigatures.NONE,
    val numberSpacing: OpenTypeNumberSpacing = OpenTypeNumberSpacing.DEFAULT,
    val numberForms: OpenTypeNumberForms = OpenTypeNumberForms.DEFAULT,
    val stylisticSet: Int = 0, // 0 = Default, 1..20 = ss01..ss20
    val contextualAlternates: Boolean = false,
    val allCaps: Boolean = false,
    val smallCaps: Boolean = false,
    val hidden: Boolean = false,
    val textEffect: TextEffect = TextEffect.NONE,
    val textEffectPreset: String? = null,
    val textEffectColorHex: Long? = null,
    val hyperlinkUrl: String? = null,
    val bookmarkName: String? = null,
    val isTrackedInsertion: Boolean = false,
    val isTrackedDeletion: Boolean = false,
    val author: String? = null
) {
    val scalePercent: Int get() = textScalePercent

    fun effectiveUnderlineStyle(): UnderlineStyle = when {
        underlineStyle != UnderlineStyle.NONE -> underlineStyle
        doubleUnderline -> UnderlineStyle.DOUBLE
        underline -> UnderlineStyle.SINGLE
        else -> UnderlineStyle.NONE
    }

    fun hasAnyUnderline(): Boolean = effectiveUnderlineStyle() != UnderlineStyle.NONE

    fun effectiveSpacingPt(): Float = when (spacingType) {
        CharacterSpacingType.EXPANDED -> kotlin.math.abs(spacingByPt)
        CharacterSpacingType.CONDENSED -> -kotlin.math.abs(spacingByPt)
        CharacterSpacingType.NORMAL -> characterSpacingEm * fontSizePt
    }

    fun effectiveSpacingEm(sizePt: Float = fontSizePt): Float = when (spacingType) {
        CharacterSpacingType.EXPANDED -> kotlin.math.abs(spacingByPt) / sizePt.coerceAtLeast(1f)
        CharacterSpacingType.CONDENSED -> -kotlin.math.abs(spacingByPt) / sizePt.coerceAtLeast(1f)
        CharacterSpacingType.NORMAL -> characterSpacingEm
    }

    fun effectivePositionPt(): Float = when (positionType) {
        CharacterPositionType.RAISED -> kotlin.math.abs(positionByPt)
        CharacterPositionType.LOWERED -> -kotlin.math.abs(positionByPt)
        CharacterPositionType.NORMAL -> baselineShiftPt
    }

    fun buildOpenTypeFeatureSettings(): String? {
        val features = mutableListOf<String>()
        when (ligatures) {
            OpenTypeLigatures.NONE -> Unit
            OpenTypeLigatures.STANDARD -> features.add("\"liga\" 1")
            OpenTypeLigatures.STANDARD_CONTEXTUAL -> {
                features.add("\"liga\" 1")
                features.add("\"clig\" 1")
            }
            OpenTypeLigatures.HISTORICAL_DISCRETIONARY -> {
                features.add("\"liga\" 1")
                features.add("\"dlig\" 1")
                features.add("\"hlig\" 1")
            }
            OpenTypeLigatures.ALL -> {
                features.add("\"liga\" 1")
                features.add("\"clig\" 1")
                features.add("\"dlig\" 1")
                features.add("\"hlig\" 1")
            }
        }
        when (numberSpacing) {
            OpenTypeNumberSpacing.DEFAULT -> Unit
            OpenTypeNumberSpacing.PROPORTIONAL -> features.add("\"pnum\" 1")
            OpenTypeNumberSpacing.TABULAR -> features.add("\"tnum\" 1")
        }
        when (numberForms) {
            OpenTypeNumberForms.DEFAULT -> Unit
            OpenTypeNumberForms.LINING -> features.add("\"lnum\" 1")
            OpenTypeNumberForms.OLD_STYLE -> features.add("\"onum\" 1")
        }
        if (stylisticSet in 1..20) {
            val ssTag = String.format(java.util.Locale.US, "ss%02d", stylisticSet)
            features.add("\"$ssTag\" 1")
        }
        if (contextualAlternates) {
            features.add("\"calt\" 1")
        }
        if (kerningEnabled && (kerningMinPt == null || fontSizePt >= kerningMinPt)) {
            features.add("\"kern\" 1")
        }
        return if (features.isEmpty()) null else features.joinToString(", ")
    }

    fun withUnderlineStyle(style: UnderlineStyle, colorHex: Long? = this.underlineColorHex): TextRun = copy(
        underlineStyle = style,
        underline = style != UnderlineStyle.NONE && style != UnderlineStyle.DOUBLE,
        doubleUnderline = style == UnderlineStyle.DOUBLE,
        underlineColorHex = if (style == UnderlineStyle.NONE) null else colorHex
    )

    fun hasSameFormatting(other: TextRun): Boolean =
        fontFamily == other.fontFamily &&
            fontSizePt == other.fontSizePt &&
            bold == other.bold &&
            italic == other.italic &&
            effectiveUnderlineStyle() == other.effectiveUnderlineStyle() &&
            underlineColorHex == other.underlineColorHex &&
            strikethrough == other.strikethrough &&
            doubleStrikethrough == other.doubleStrikethrough &&
            superscript == other.superscript &&
            subscript == other.subscript &&
            colorHex == other.colorHex &&
            highlightHex == other.highlightHex &&
            characterSpacingEm == other.characterSpacingEm &&
            baselineShiftPt == other.baselineShiftPt &&
            textScalePercent == other.textScalePercent &&
            spacingType == other.spacingType &&
            spacingByPt == other.spacingByPt &&
            positionType == other.positionType &&
            positionByPt == other.positionByPt &&
            kerningEnabled == other.kerningEnabled &&
            kerningMinPt == other.kerningMinPt &&
            ligatures == other.ligatures &&
            numberSpacing == other.numberSpacing &&
            numberForms == other.numberForms &&
            stylisticSet == other.stylisticSet &&
            contextualAlternates == other.contextualAlternates &&
            allCaps == other.allCaps &&
            smallCaps == other.smallCaps &&
            hidden == other.hidden &&
            textEffect == other.textEffect &&
            textEffectPreset == other.textEffectPreset &&
            textEffectColorHex == other.textEffectColorHex &&
            hyperlinkUrl == other.hyperlinkUrl &&
            bookmarkName == other.bookmarkName &&
            isTrackedInsertion == other.isTrackedInsertion &&
            isTrackedDeletion == other.isTrackedDeletion &&
            author == other.author
}

data class MultiParagraphSelection(
    val startBlockId: String,
    val startOffset: Int,
    val endBlockId: String,
    val endOffset: Int
)

data class SelectionFormatState(
    val fontFamily: String? = "Calibri",
    val fontSizePt: Float? = 12f,
    val bold: Boolean = false,
    val boldMixed: Boolean = false,
    val italic: Boolean = false,
    val italicMixed: Boolean = false,
    val underline: Boolean = false,
    val doubleUnderline: Boolean = false,
    val underlineStyle: UnderlineStyle? = UnderlineStyle.NONE,
    val underlineColorHex: Long? = null,
    val underlineColorMixed: Boolean = false,
    val strikethrough: Boolean = false,
    val strikethroughMixed: Boolean = false,
    val doubleStrikethrough: Boolean = false,
    val doubleStrikethroughMixed: Boolean = false,
    val subscript: Boolean = false,
    val subscriptMixed: Boolean = false,
    val superscript: Boolean = false,
    val superscriptMixed: Boolean = false,
    val allCaps: Boolean = false,
    val allCapsMixed: Boolean = false,
    val smallCaps: Boolean = false,
    val smallCapsMixed: Boolean = false,
    val hidden: Boolean = false,
    val hiddenMixed: Boolean = false,
    val textScalePercent: Int? = 100,
    val characterSpacingEm: Float? = 0f,
    val spacingType: CharacterSpacingType? = CharacterSpacingType.NORMAL,
    val spacingByPt: Float? = 0f,
    val baselineShiftPt: Float? = 0f,
    val positionType: CharacterPositionType? = CharacterPositionType.NORMAL,
    val positionByPt: Float? = 0f,
    val kerningEnabled: Boolean? = false,
    val kerningMinPt: Float? = null,
    val kerningMixed: Boolean = false,
    val ligatures: OpenTypeLigatures? = OpenTypeLigatures.NONE,
    val numberSpacing: OpenTypeNumberSpacing? = OpenTypeNumberSpacing.DEFAULT,
    val numberForms: OpenTypeNumberForms? = OpenTypeNumberForms.DEFAULT,
    val stylisticSet: Int? = 0,
    val contextualAlternates: Boolean? = false,
    val textEffect: TextEffect? = TextEffect.NONE,
    val textEffectPreset: String? = null,
    val textEffectColorHex: Long? = null,
    val highlightHex: Long? = null,
    val hasHighlight: Boolean = false,
    val colorHex: Long? = null,
    val isAutomaticColor: Boolean = true,
    val isColorMixed: Boolean = false,
    val hasCustomColor: Boolean = false,
    val alignment: TextAlignMode? = TextAlignMode.LEFT,
    val listType: ListType? = ListType.NONE,
    val lineSpacing: Float? = 1.15f,
    val spaceBeforePt: Float? = 0f,
    val spaceAfterPt: Float? = 8f,
    val shadingColorHex: Long? = null,
    val hasShading: Boolean = false,
    val hasBorders: Boolean = false,
    val styleName: String? = "Normal",
    val isMixed: Boolean = false
)

enum class PasteMode {
    KEEP_SOURCE,
    MERGE_FORMATTING,
    KEEP_TEXT_ONLY,
    HTML_FORMAT,
    PICTURE
}

data class CopiedParagraphFormat(
    val styleName: String = "Normal",
    val alignment: TextAlignMode = TextAlignMode.LEFT,
    val lineSpacing: Float = 1.15f,
    val spaceBeforePt: Float = 0f,
    val spaceAfterPt: Float = 8f,
    val leftIndentPt: Float = 0f,
    val rightIndentPt: Float = 0f,
    val firstLineIndentPt: Float = 0f,
    val hangingIndentPt: Float = 0f,
    val listType: ListType = ListType.NONE,
    val listLevel: Int = 0,
    val bulletSymbol: String = "•",
    val numberingStyle: String = "1",
    val borders: ParagraphBorders = ParagraphBorders(),
    val shadingColorHex: Long? = null
) {
    companion object {
        fun fromParagraph(p: ParagraphBlock): CopiedParagraphFormat = CopiedParagraphFormat(
            styleName = p.styleName,
            alignment = p.alignment,
            lineSpacing = p.lineSpacing,
            spaceBeforePt = p.spaceBeforePt,
            spaceAfterPt = p.spaceAfterPt,
            leftIndentPt = p.leftIndentPt,
            rightIndentPt = p.rightIndentPt,
            firstLineIndentPt = p.firstLineIndentPt,
            hangingIndentPt = p.hangingIndentPt,
            listType = p.listType,
            listLevel = p.listLevel,
            bulletSymbol = p.bulletSymbol,
            numberingStyle = p.numberingStyle,
            borders = p.borders,
            shadingColorHex = p.shadingColorHex
        )
    }
}

data class CopiedParagraph(
    val runs: List<TextRun>,
    val paragraphFormat: CopiedParagraphFormat = CopiedParagraphFormat(),
    val hasParagraphFormat: Boolean = false
)

data class RichClipboardPayload(
    val plainText: String,
    val htmlText: String,
    val paragraphs: List<CopiedParagraph>
)

data class CopiedFormatStyle(
    val charFormat: TextRun,
    val paragraphFormat: CopiedParagraphFormat
)

data class ParagraphBorders(
    val top: Boolean = false,
    val bottom: Boolean = false,
    val left: Boolean = false,
    val right: Boolean = false,
    val colorHex: Long = 0xFF8A8886,
    val widthPt: Float = 1f
)

data class TabStop(
    val positionPt: Float,
    val alignment: TextAlignMode = TextAlignMode.LEFT
)

sealed interface DocBlock {
    val id: String
    val sectionIndex: Int
}

data class ParagraphBlock(
    override val id: String = UUID.randomUUID().toString(),
    override val sectionIndex: Int = 0,
    val styleName: String = "Normal",
    val alignment: TextAlignMode = TextAlignMode.LEFT,
    val lineSpacing: Float = 1.15f,
    val spaceBeforePt: Float = 0f,
    val spaceAfterPt: Float = 8f,
    val leftIndentPt: Float = 0f,
    val rightIndentPt: Float = 0f,
    val firstLineIndentPt: Float = 0f,
    val hangingIndentPt: Float = 0f,
    val listType: ListType = ListType.NONE,
    val listLevel: Int = 0,
    val bulletSymbol: String = "•",
    val numberingStyle: String = "1",
    val borders: ParagraphBorders = ParagraphBorders(),
    val shadingColorHex: Long? = null,
    val dropCap: Boolean = false,
    val dropCapInMargin: Boolean = false,
    val runs: List<TextRun> = listOf(TextRun(text = "")),
    val tabStops: List<TabStop> = emptyList()
) : DocBlock {
    fun plainText(): String = runs.filter { !it.isTrackedDeletion && !it.hidden }.joinToString("") { it.text }
}

data class TableCell(
    val id: String = UUID.randomUUID().toString(),
    val text: String = "",
    val fontFamily: String = "Calibri",
    val fontSizePt: Float = 11f,
    val bold: Boolean = false,
    val italic: Boolean = false,
    val colorHex: Long = 0xFF1A1A1A,
    val rowSpan: Int = 1,
    val colSpan: Int = 1,
    val isMergedPlaceholder: Boolean = false,
    val horizontalAlign: TextAlignMode = TextAlignMode.LEFT,
    val verticalAlign: VerticalAlign = VerticalAlign.CENTER,
    val backgroundColorHex: Long? = null,
    val borderColorHex: Long = 0xFFBFBFBF,
    val borderWidthPt: Float = 0.75f,
    val paddingDp: Float = 6f,
    val formula: String? = null
)

data class TableRow(
    val id: String = UUID.randomUUID().toString(),
    val cells: List<TableCell>,
    val heightDp: Float = 36f
)

data class TableBlock(
    override val id: String = UUID.randomUUID().toString(),
    override val sectionIndex: Int = 0,
    val rows: List<TableRow>,
    val styleName: String = "Grid Table",
    val repeatHeaderRow: Boolean = true,
    val autoFit: Boolean = true,
    val tableWidthPercent: Float = 100f,
    val columnWeights: List<Float> = emptyList(),
    val textWrapping: Boolean = false,
    val caption: String? = null
) : DocBlock

data class CropRect(
    val left: Float = 0f,
    val top: Float = 0f,
    val right: Float = 1f,
    val bottom: Float = 1f
)

data class ImageBlock(
    override val id: String = UUID.randomUUID().toString(),
    override val sectionIndex: Int = 0,
    val imagePath: String,
    val widthPt: Float = 240f,
    val heightPt: Float = 160f,
    val rotationDeg: Float = 0f,
    val flipHorizontal: Boolean = false,
    val flipVertical: Boolean = false,
    val alpha: Float = 1f,
    val cropRect: CropRect = CropRect(),
    val borderColorHex: Long? = null,
    val borderWidthPt: Float = 0f,
    val shadow: Boolean = false,
    val wrapping: ObjectWrapping = ObjectWrapping.INLINE,
    val offsetX: Float = 0f,
    val offsetY: Float = 0f,
    val zOrder: Int = 0,
    val locked: Boolean = false,
    val caption: String? = null
) : DocBlock

data class ShapeBlock(
    override val id: String = UUID.randomUUID().toString(),
    override val sectionIndex: Int = 0,
    val shapeType: ShapeType = ShapeType.RECTANGLE,
    val text: String = "",
    val fillColorHex: Long = 0xFFD9E1F2,
    val strokeColorHex: Long = 0xFF185ABD,
    val strokeWidthPt: Float = 1.5f,
    val widthPt: Float = 220f,
    val heightPt: Float = 90f,
    val rotationDeg: Float = 0f,
    val offsetX: Float = 0f,
    val offsetY: Float = 0f,
    val wrapping: ObjectWrapping = ObjectWrapping.INLINE,
    val zOrder: Int = 0,
    val locked: Boolean = false,
    val chartData: List<Pair<String, Float>> = listOf("Q1" to 42f, "Q2" to 68f, "Q3" to 55f, "Q4" to 89f)
) : DocBlock

data class EquationBlock(
    override val id: String = UUID.randomUUID().toString(),
    override val sectionIndex: Int = 0,
    val latex: String = "\\frac{-b \\pm \\sqrt{b^2 - 4ac}}{2a}",
    val displayMode: Boolean = true,
    val equationNumber: Int? = null,
    val alignment: TextAlignMode = TextAlignMode.CENTER,
    val fontSizePt: Float = 16f,
    val colorHex: Long = 0xFF1A1A1A
) : DocBlock

data class InkPoint(val x: Float, val y: Float)

data class InkStroke(
    val id: String = UUID.randomUUID().toString(),
    val points: List<InkPoint>,
    val colorHex: Long = 0xFF185ABD,
    val strokeWidth: Float = 4f,
    val isHighlighter: Boolean = false
)

data class InkDrawingBlock(
    override val id: String = UUID.randomUUID().toString(),
    override val sectionIndex: Int = 0,
    val strokes: List<InkStroke> = emptyList(),
    val heightPt: Float = 140f
) : DocBlock

data class PageBreakBlock(
    override val id: String = UUID.randomUUID().toString(),
    override val sectionIndex: Int = 0
) : DocBlock

data class ColumnBreakBlock(
    override val id: String = UUID.randomUUID().toString(),
    override val sectionIndex: Int = 0
) : DocBlock

data class TocBlock(
    override val id: String = UUID.randomUUID().toString(),
    override val sectionIndex: Int = 0,
    val title: String = "Table of Contents"
) : DocBlock

data class NoteItem(
    val id: String = UUID.randomUUID().toString(),
    val number: Int,
    val text: String,
    val isEndnote: Boolean = false
)

data class CommentItem(
    val id: String = UUID.randomUUID().toString(),
    val blockId: String,
    val author: String = "Author",
    val text: String,
    val timestamp: Long = System.currentTimeMillis(),
    val resolved: Boolean = false
)

data class CitationSource(
    val id: String = UUID.randomUUID().toString(),
    val author: String,
    val title: String,
    val year: String,
    val publisher: String,
    val style: String = "APA"
)

data class BookmarkItem(
    val id: String = UUID.randomUUID().toString(),
    val name: String,
    val blockId: String
)

data class CustomStyleDef(
    val name: String,
    val fontFamily: String,
    val fontSizePt: Float,
    val bold: Boolean,
    val italic: Boolean,
    val colorHex: Long? = null,
    val spaceAfterPt: Float
)

data class NormalStyleConfig(
    val fontFamily: String = "Calibri",
    val fontSizePt: Float = 12f,
    val bold: Boolean = false,
    val italic: Boolean = false,
    val colorHex: Long? = null, // null = Automatic
    val underlineStyle: UnderlineStyle = UnderlineStyle.NONE,
    val spaceAfterPt: Float = 8f,
    val lineSpacing: Float = 1.15f
) {
    fun toBaseTextRun(text: String = ""): TextRun = TextRun(
        text = text,
        fontFamily = fontFamily,
        fontSizePt = fontSizePt,
        bold = bold,
        italic = italic,
        colorHex = colorHex
    ).withUnderlineStyle(underlineStyle)
}

data class OfficeDocument(
    val id: String = UUID.randomUUID().toString(),
    val title: String = "Document1",
    val format: DocumentFormat = DocumentFormat.DOCX,
    val filePath: String? = null,
    val folderId: String? = null,
    val sections: List<DocumentSection> = listOf(DocumentSection()),
    val blocks: List<DocBlock> = listOf(
        ParagraphBlock(
            styleName = "Normal",
            runs = listOf(TextRun(text = ""))
        )
    ),
    val footnotes: List<NoteItem> = emptyList(),
    val endnotes: List<NoteItem> = emptyList(),
    val comments: List<CommentItem> = emptyList(),
    val sources: List<CitationSource> = emptyList(),
    val bookmarks: List<BookmarkItem> = emptyList(),
    val customStyles: List<CustomStyleDef> = emptyList(),
    val normalStyle: NormalStyleConfig = NormalStyleConfig(),
    val themeName: String = "Office Classic",
    val languageCode: String = "en-US",
    val trackChangesEnabled: Boolean = false,
    val isReadOnly: Boolean = false,
    val restrictEditing: Boolean = false,
    val passwordHash: String? = null,
    val createdAt: Long = System.currentTimeMillis(),
    val modifiedAt: Long = System.currentTimeMillis()
)
