package com.example.deskoffice.engine.formats

import com.example.deskoffice.model.*
import org.json.JSONArray
import org.json.JSONObject

/**
 * Lossless JSON codec for OfficeDocument snapshots (AutoSave, Crash Recovery, Version History, Templates).
 */
object DocumentSnapshotCodec {

    fun toJson(doc: OfficeDocument): String {
        val root = JSONObject()
        root.put("id", doc.id)
        root.put("title", doc.title)
        root.put("format", doc.format.name)
        doc.filePath?.let { root.put("filePath", it) }
        doc.folderId?.let { root.put("folderId", it) }
        root.put("themeName", doc.themeName)
        root.put("languageCode", doc.languageCode)
        root.put("trackChangesEnabled", doc.trackChangesEnabled)
        root.put("isReadOnly", doc.isReadOnly)
        root.put("restrictEditing", doc.restrictEditing)
        doc.passwordHash?.let { root.put("passwordHash", it) }
        root.put("createdAt", doc.createdAt)
        root.put("modifiedAt", doc.modifiedAt)

        val secArr = JSONArray()
        doc.sections.forEach { s ->
            secArr.put(JSONObject().apply {
                put("id", s.id)
                put("pageSize", s.pageSize.name)
                put("customWidthPt", s.customWidthPt.toDouble())
                put("customHeightPt", s.customHeightPt.toDouble())
                put("orientation", s.orientation.name)
                put("mTop", s.margins.topPt.toDouble())
                put("mBottom", s.margins.bottomPt.toDouble())
                put("mLeft", s.margins.leftPt.toDouble())
                put("mRight", s.margins.rightPt.toDouble())
                put("columns", s.columns)
                put("columnSpacingPt", s.columnSpacingPt.toDouble())
                put("columnDivider", s.columnDivider)
                put("breakType", s.breakType.name)
                put("lineNumbers", s.lineNumbers)
                put("hyphenation", s.hyphenation)
                put("differentFirstPage", s.differentFirstPage)
                put("differentOddEven", s.differentOddEven)
                put("headerText", s.headerText)
                put("firstPageHeaderText", s.firstPageHeaderText)
                put("evenPageHeaderText", s.evenPageHeaderText)
                put("footerText", s.footerText)
                put("firstPageFooterText", s.firstPageFooterText)
                put("evenPageFooterText", s.evenPageFooterText)
                put("showPageNumbers", s.showPageNumbers)
                put("pageNumberFormat", s.pageNumberFormat)
                put("pageNumberPosition", s.pageNumberPosition)
                put("pageColorHex", s.pageColorHex)
                put("borderEnabled", s.pageBorder.enabled)
                put("borderColorHex", s.pageBorder.colorHex)
                put("borderWidthPt", s.pageBorder.widthPt.toDouble())
                put("borderStyle", s.pageBorder.style)
                put("watermarkEnabled", s.watermark.enabled)
                put("watermarkText", s.watermark.text)
                put("watermarkColorHex", s.watermark.colorHex)
            })
        }
        root.put("sections", secArr)

        val blocksArr = JSONArray()
        doc.blocks.forEach { b ->
            blocksArr.put(encodeBlock(b))
        }
        root.put("blocks", blocksArr)

        val notesArr = JSONArray()
        (doc.footnotes + doc.endnotes).forEach { n ->
            notesArr.put(JSONObject().apply {
                put("id", n.id)
                put("number", n.number)
                put("text", n.text)
                put("isEndnote", n.isEndnote)
            })
        }
        root.put("notes", notesArr)

        val commentsArr = JSONArray()
        doc.comments.forEach { c ->
            commentsArr.put(JSONObject().apply {
                put("id", c.id)
                put("blockId", c.blockId)
                put("author", c.author)
                put("text", c.text)
                put("timestamp", c.timestamp)
                put("resolved", c.resolved)
            })
        }
        root.put("comments", commentsArr)

        val sourcesArr = JSONArray()
        doc.sources.forEach { src ->
            sourcesArr.put(JSONObject().apply {
                put("id", src.id)
                put("author", src.author)
                put("title", src.title)
                put("year", src.year)
                put("publisher", src.publisher)
                put("style", src.style)
            })
        }
        root.put("sources", sourcesArr)

        val bookmarksArr = JSONArray()
        doc.bookmarks.forEach { bm ->
            bookmarksArr.put(JSONObject().apply {
                put("id", bm.id)
                put("name", bm.name)
                put("blockId", bm.blockId)
            })
        }
        root.put("bookmarks", bookmarksArr)

        val stylesArr = JSONArray()
        doc.customStyles.forEach { st ->
            stylesArr.put(JSONObject().apply {
                put("name", st.name)
                put("fontFamily", st.fontFamily)
                put("fontSizePt", st.fontSizePt.toDouble())
                put("bold", st.bold)
                put("italic", st.italic)
                st.colorHex?.let { put("colorHex", it) }
                put("spaceAfterPt", st.spaceAfterPt.toDouble())
            })
        }
        root.put("customStyles", stylesArr)
        root.put("normalStyle", JSONObject().apply {
            put("fontFamily", doc.normalStyle.fontFamily)
            put("fontSizePt", doc.normalStyle.fontSizePt.toDouble())
            put("bold", doc.normalStyle.bold)
            put("italic", doc.normalStyle.italic)
            doc.normalStyle.colorHex?.let { put("colorHex", it) }
            put("underlineStyle", doc.normalStyle.underlineStyle.name)
            put("spaceAfterPt", doc.normalStyle.spaceAfterPt.toDouble())
            put("lineSpacing", doc.normalStyle.lineSpacing.toDouble())
        })

        return root.toString()
    }

    fun fromJson(json: String): OfficeDocument {
        val root = JSONObject(json)
        val sections = mutableListOf<DocumentSection>()
        val secArr = root.optJSONArray("sections") ?: JSONArray()
        for (i in 0 until secArr.length()) {
            val o = secArr.getJSONObject(i)
            sections.add(
                DocumentSection(
                    id = o.optString("id"),
                    pageSize = PageSize.entries.firstOrNull { it.name == o.optString("pageSize") } ?: PageSize.A4,
                    customWidthPt = o.optDouble("customWidthPt", 595.28).toFloat(),
                    customHeightPt = o.optDouble("customHeightPt", 841.89).toFloat(),
                    orientation = PageOrientation.entries.firstOrNull { it.name == o.optString("orientation") } ?: PageOrientation.PORTRAIT,
                    margins = PageMargins(
                        o.optDouble("mTop", 72.0).toFloat(),
                        o.optDouble("mBottom", 72.0).toFloat(),
                        o.optDouble("mLeft", 72.0).toFloat(),
                        o.optDouble("mRight", 72.0).toFloat()
                    ),
                    columns = o.optInt("columns", 1),
                    columnSpacingPt = o.optDouble("columnSpacingPt", 24.0).toFloat(),
                    columnDivider = o.optBoolean("columnDivider", false),
                    breakType = SectionBreakType.entries.firstOrNull { it.name == o.optString("breakType") } ?: SectionBreakType.NEXT_PAGE,
                    lineNumbers = o.optBoolean("lineNumbers", false),
                    hyphenation = o.optBoolean("hyphenation", false),
                    differentFirstPage = o.optBoolean("differentFirstPage", false),
                    differentOddEven = o.optBoolean("differentOddEven", false),
                    headerText = o.optString("headerText", ""),
                    firstPageHeaderText = o.optString("firstPageHeaderText", ""),
                    evenPageHeaderText = o.optString("evenPageHeaderText", ""),
                    footerText = o.optString("footerText", ""),
                    firstPageFooterText = o.optString("firstPageFooterText", ""),
                    evenPageFooterText = o.optString("evenPageFooterText", ""),
                    showPageNumbers = o.optBoolean("showPageNumbers", true),
                    pageNumberFormat = o.optString("pageNumberFormat", "1, 2, 3"),
                    pageNumberPosition = o.optString("pageNumberPosition", "Bottom"),
                    pageColorHex = o.optLong("pageColorHex", 0xFFFFFFFF),
                    pageBorder = PageBorderConfig(
                        enabled = o.optBoolean("borderEnabled", false),
                        colorHex = o.optLong("borderColorHex", 0xFF185ABD),
                        widthPt = o.optDouble("borderWidthPt", 1.5).toFloat(),
                        style = o.optString("borderStyle", "Solid")
                    ),
                    watermark = WatermarkConfig(
                        enabled = o.optBoolean("watermarkEnabled", false),
                        text = o.optString("watermarkText", "CONFIDENTIAL"),
                        colorHex = o.optLong("watermarkColorHex", 0x33605E5C)
                    )
                )
            )
        }

        val blocks = mutableListOf<DocBlock>()
        val bArr = root.optJSONArray("blocks") ?: JSONArray()
        for (i in 0 until bArr.length()) {
            decodeBlock(bArr.getJSONObject(i))?.let { blocks.add(it) }
        }

        val footnotes = mutableListOf<NoteItem>()
        val endnotes = mutableListOf<NoteItem>()
        val nArr = root.optJSONArray("notes") ?: JSONArray()
        for (i in 0 until nArr.length()) {
            val o = nArr.getJSONObject(i)
            val note = NoteItem(o.optString("id"), o.optInt("number"), o.optString("text"), o.optBoolean("isEndnote"))
            if (note.isEndnote) endnotes.add(note) else footnotes.add(note)
        }

        val comments = mutableListOf<CommentItem>()
        val cArr = root.optJSONArray("comments") ?: JSONArray()
        for (i in 0 until cArr.length()) {
            val o = cArr.getJSONObject(i)
            comments.add(
                CommentItem(
                    o.optString("id"),
                    o.optString("blockId"),
                    o.optString("author"),
                    o.optString("text"),
                    o.optLong("timestamp"),
                    o.optBoolean("resolved")
                )
            )
        }

        val sources = mutableListOf<CitationSource>()
        val sArr = root.optJSONArray("sources") ?: JSONArray()
        for (i in 0 until sArr.length()) {
            val o = sArr.getJSONObject(i)
            sources.add(
                CitationSource(
                    o.optString("id"),
                    o.optString("author"),
                    o.optString("title"),
                    o.optString("year"),
                    o.optString("publisher"),
                    o.optString("style", "APA")
                )
            )
        }

        val bookmarks = mutableListOf<BookmarkItem>()
        val bmArr = root.optJSONArray("bookmarks") ?: JSONArray()
        for (i in 0 until bmArr.length()) {
            val o = bmArr.getJSONObject(i)
            bookmarks.add(BookmarkItem(o.optString("id"), o.optString("name"), o.optString("blockId")))
        }

        val customStyles = mutableListOf<CustomStyleDef>()
        val csArr = root.optJSONArray("customStyles") ?: JSONArray()
        for (i in 0 until csArr.length()) {
            val o = csArr.getJSONObject(i)
            customStyles.add(
                CustomStyleDef(
                    name = o.optString("name"),
                    fontFamily = o.optString("fontFamily", "Calibri"),
                    fontSizePt = o.optDouble("fontSizePt", 12.0).toFloat(),
                    bold = o.optBoolean("bold"),
                    italic = o.optBoolean("italic"),
                    colorHex = if (o.has("colorHex") && !o.isNull("colorHex")) o.optLong("colorHex") else null,
                    spaceAfterPt = o.optDouble("spaceAfterPt", 8.0).toFloat()
                )
            )
        }
        val nsObj = root.optJSONObject("normalStyle")
        val normalStyle = if (nsObj != null) {
            NormalStyleConfig(
                fontFamily = nsObj.optString("fontFamily", "Calibri"),
                fontSizePt = nsObj.optDouble("fontSizePt", 12.0).toFloat(),
                bold = nsObj.optBoolean("bold", false),
                italic = nsObj.optBoolean("italic", false),
                colorHex = if (nsObj.has("colorHex") && !nsObj.isNull("colorHex")) nsObj.optLong("colorHex") else null,
                underlineStyle = UnderlineStyle.entries.firstOrNull { it.name == nsObj.optString("underlineStyle") } ?: UnderlineStyle.NONE,
                spaceAfterPt = nsObj.optDouble("spaceAfterPt", 8.0).toFloat(),
                lineSpacing = nsObj.optDouble("lineSpacing", 1.15).toFloat()
            )
        } else NormalStyleConfig()

        return OfficeDocument(
            id = root.optString("id"),
            title = root.optString("title", "Untitled"),
            format = DocumentFormat.entries.firstOrNull { it.name == root.optString("format") } ?: DocumentFormat.DOCX,
            filePath = root.optString("filePath").ifBlank { null },
            folderId = root.optString("folderId").ifBlank { null },
            sections = sections.ifEmpty { listOf(DocumentSection()) },
            blocks = blocks.ifEmpty { listOf(ParagraphBlock()) },
            footnotes = footnotes,
            endnotes = endnotes,
            comments = comments,
            sources = sources,
            bookmarks = bookmarks,
            customStyles = customStyles,
            normalStyle = normalStyle,
            themeName = root.optString("themeName", "Office Classic"),
            languageCode = root.optString("languageCode", "en-US"),
            trackChangesEnabled = root.optBoolean("trackChangesEnabled", false),
            isReadOnly = root.optBoolean("isReadOnly", false),
            restrictEditing = root.optBoolean("restrictEditing", false),
            passwordHash = root.optString("passwordHash").ifBlank { null },
            createdAt = root.optLong("createdAt", System.currentTimeMillis()),
            modifiedAt = root.optLong("modifiedAt", System.currentTimeMillis())
        )
    }

    private fun encodeBlock(block: DocBlock): JSONObject = JSONObject().apply {
        put("id", block.id)
        put("sectionIndex", block.sectionIndex)
        when (block) {
            is ParagraphBlock -> {
                put("type", "paragraph")
                put("styleName", block.styleName)
                put("alignment", block.alignment.name)
                put("lineSpacing", block.lineSpacing.toDouble())
                put("spaceBeforePt", block.spaceBeforePt.toDouble())
                put("spaceAfterPt", block.spaceAfterPt.toDouble())
                put("leftIndentPt", block.leftIndentPt.toDouble())
                put("rightIndentPt", block.rightIndentPt.toDouble())
                put("firstLineIndentPt", block.firstLineIndentPt.toDouble())
                put("hangingIndentPt", block.hangingIndentPt.toDouble())
                put("listType", block.listType.name)
                put("listLevel", block.listLevel)
                put("bulletSymbol", block.bulletSymbol)
                put("numberingStyle", block.numberingStyle)
                put("borderTop", block.borders.top)
                put("borderBottom", block.borders.bottom)
                put("borderLeft", block.borders.left)
                put("borderRight", block.borders.right)
                put("borderColorHex", block.borders.colorHex)
                put("borderWidthPt", block.borders.widthPt.toDouble())
                put("dropCap", block.dropCap)
                put("dropCapInMargin", block.dropCapInMargin)
                block.shadingColorHex?.let { put("shadingColorHex", it) }
                val runsArr = JSONArray()
                block.runs.forEach { r ->
                    runsArr.put(JSONObject().apply {
                        put("id", r.id)
                        put("text", r.text)
                        put("fontFamily", r.fontFamily)
                        put("fontSizePt", r.fontSizePt.toDouble())
                        put("bold", r.bold)
                        put("italic", r.italic)
                        put("underline", r.underline)
                        put("doubleUnderline", r.doubleUnderline)
                        put("underlineStyle", r.effectiveUnderlineStyle().name)
                        r.underlineColorHex?.let { put("underlineColorHex", it) }
                        put("strikethrough", r.strikethrough)
                        put("doubleStrikethrough", r.doubleStrikethrough)
                        put("superscript", r.superscript)
                        put("subscript", r.subscript)
                        r.colorHex?.let { put("colorHex", it) }
                        r.highlightHex?.let { put("highlightHex", it) }
                        put("characterSpacingEm", r.characterSpacingEm.toDouble())
                        put("baselineShiftPt", r.baselineShiftPt.toDouble())
                        put("textScalePercent", r.textScalePercent)
                        put("spacingType", r.spacingType.name)
                        put("spacingByPt", r.spacingByPt.toDouble())
                        put("positionType", r.positionType.name)
                        put("positionByPt", r.positionByPt.toDouble())
                        put("kerningEnabled", r.kerningEnabled)
                        r.kerningMinPt?.let { put("kerningMinPt", it.toDouble()) }
                        put("ligatures", r.ligatures.name)
                        put("numberSpacing", r.numberSpacing.name)
                        put("numberForms", r.numberForms.name)
                        put("stylisticSet", r.stylisticSet)
                        put("contextualAlternates", r.contextualAlternates)
                        put("allCaps", r.allCaps)
                        put("smallCaps", r.smallCaps)
                        put("hidden", r.hidden)
                        put("textEffect", r.textEffect.name)
                        r.textEffectPreset?.let { put("textEffectPreset", it) }
                        r.textEffectColorHex?.let { put("textEffectColorHex", it) }
                        r.hyperlinkUrl?.let { put("hyperlinkUrl", it) }
                        r.bookmarkName?.let { put("bookmarkName", it) }
                        put("isTrackedInsertion", r.isTrackedInsertion)
                        put("isTrackedDeletion", r.isTrackedDeletion)
                        r.author?.let { put("author", it) }
                    })
                }
                put("runs", runsArr)
            }
            is TableBlock -> {
                put("type", "table")
                put("styleName", block.styleName)
                put("repeatHeaderRow", block.repeatHeaderRow)
                val rowsArr = JSONArray()
                block.rows.forEach { row ->
                    val cellsArr = JSONArray()
                    row.cells.forEach { cell ->
                        cellsArr.put(JSONObject().apply {
                            put("id", cell.id)
                            put("text", cell.text)
                            put("fontFamily", cell.fontFamily)
                            put("fontSizePt", cell.fontSizePt.toDouble())
                            put("bold", cell.bold)
                            put("italic", cell.italic)
                            put("colorHex", cell.colorHex)
                            put("rowSpan", cell.rowSpan)
                            put("colSpan", cell.colSpan)
                            put("isMergedPlaceholder", cell.isMergedPlaceholder)
                            put("horizontalAlign", cell.horizontalAlign.name)
                            put("verticalAlign", cell.verticalAlign.name)
                            cell.backgroundColorHex?.let { put("backgroundColorHex", it) }
                            put("borderColorHex", cell.borderColorHex)
                            cell.formula?.let { put("formula", it) }
                        })
                    }
                    rowsArr.put(JSONObject().put("id", row.id).put("cells", cellsArr))
                }
                put("rows", rowsArr)
            }
            is ImageBlock -> {
                put("type", "image")
                put("imagePath", block.imagePath)
                put("widthPt", block.widthPt.toDouble())
                put("heightPt", block.heightPt.toDouble())
                put("rotationDeg", block.rotationDeg.toDouble())
                put("flipHorizontal", block.flipHorizontal)
                put("flipVertical", block.flipVertical)
                put("alpha", block.alpha.toDouble())
                put("wrapping", block.wrapping.name)
                put("locked", block.locked)
                block.caption?.let { put("caption", it) }
            }
            is ShapeBlock -> {
                put("type", "shape")
                put("shapeType", block.shapeType.name)
                put("text", block.text)
                put("fillColorHex", block.fillColorHex)
                put("strokeColorHex", block.strokeColorHex)
                put("widthPt", block.widthPt.toDouble())
                put("heightPt", block.heightPt.toDouble())
                put("rotationDeg", block.rotationDeg.toDouble())
                put("locked", block.locked)
                val cArr = JSONArray()
                block.chartData.forEach { (k, v) -> cArr.put(JSONObject().put("k", k).put("v", v.toDouble())) }
                put("chartData", cArr)
            }
            is EquationBlock -> {
                put("type", "equation")
                put("latex", block.latex)
                put("displayMode", block.displayMode)
                block.equationNumber?.let { put("equationNumber", it) }
                put("alignment", block.alignment.name)
                put("fontSizePt", block.fontSizePt.toDouble())
                put("colorHex", block.colorHex)
            }
            is InkDrawingBlock -> {
                put("type", "ink")
                put("heightPt", block.heightPt.toDouble())
                val sArr = JSONArray()
                block.strokes.forEach { st ->
                    val pArr = JSONArray()
                    st.points.forEach { pt -> pArr.put(JSONObject().put("x", pt.x.toDouble()).put("y", pt.y.toDouble())) }
                    sArr.put(JSONObject().apply {
                        put("id", st.id)
                        put("colorHex", st.colorHex)
                        put("strokeWidth", st.strokeWidth.toDouble())
                        put("isHighlighter", st.isHighlighter)
                        put("points", pArr)
                    })
                }
                put("strokes", sArr)
            }
            is PageBreakBlock -> put("type", "page_break")
            is ColumnBreakBlock -> put("type", "column_break")
            is TocBlock -> put("type", "toc").put("title", block.title)
        }
    }

    private fun decodeBlock(o: JSONObject): DocBlock? {
        val id = o.optString("id")
        val secIdx = o.optInt("sectionIndex", 0)
        return when (o.optString("type")) {
            "paragraph" -> {
                val runs = mutableListOf<TextRun>()
                val rArr = o.optJSONArray("runs") ?: JSONArray()
                for (i in 0 until rArr.length()) {
                    val r = rArr.getJSONObject(i)
                    val uStyle = UnderlineStyle.entries.firstOrNull { it.name == r.optString("underlineStyle") }
                        ?: when {
                            r.optBoolean("doubleUnderline") -> UnderlineStyle.DOUBLE
                            r.optBoolean("underline") -> UnderlineStyle.SINGLE
                            else -> UnderlineStyle.NONE
                        }
                    runs.add(
                        TextRun(
                            id = r.optString("id"),
                            text = r.optString("text"),
                            fontFamily = r.optString("fontFamily", "Calibri"),
                            fontSizePt = r.optDouble("fontSizePt", 12.0).toFloat(),
                            bold = r.optBoolean("bold"),
                            italic = r.optBoolean("italic"),
                            underline = uStyle != UnderlineStyle.NONE && uStyle != UnderlineStyle.DOUBLE,
                            doubleUnderline = uStyle == UnderlineStyle.DOUBLE,
                            underlineStyle = uStyle,
                            underlineColorHex = if (r.has("underlineColorHex") && !r.isNull("underlineColorHex")) r.optLong("underlineColorHex") else null,
                            strikethrough = r.optBoolean("strikethrough"),
                            doubleStrikethrough = r.optBoolean("doubleStrikethrough"),
                            superscript = r.optBoolean("superscript"),
                            subscript = r.optBoolean("subscript"),
                            colorHex = if (r.has("colorHex") && !r.isNull("colorHex")) r.optLong("colorHex") else null,
                            highlightHex = if (r.has("highlightHex") && !r.isNull("highlightHex")) r.optLong("highlightHex") else null,
                            characterSpacingEm = r.optDouble("characterSpacingEm", 0.0).toFloat(),
                            baselineShiftPt = r.optDouble("baselineShiftPt", 0.0).toFloat(),
                            textScalePercent = r.optInt("textScalePercent", 100),
                            spacingType = CharacterSpacingType.entries.firstOrNull { it.name == r.optString("spacingType") } ?: CharacterSpacingType.NORMAL,
                            spacingByPt = r.optDouble("spacingByPt", 0.0).toFloat(),
                            positionType = CharacterPositionType.entries.firstOrNull { it.name == r.optString("positionType") } ?: CharacterPositionType.NORMAL,
                            positionByPt = r.optDouble("positionByPt", 0.0).toFloat(),
                            kerningEnabled = r.optBoolean("kerningEnabled", false),
                            kerningMinPt = if (r.has("kerningMinPt") && !r.isNull("kerningMinPt")) r.optDouble("kerningMinPt").toFloat() else null,
                            ligatures = OpenTypeLigatures.entries.firstOrNull { it.name == r.optString("ligatures") } ?: OpenTypeLigatures.NONE,
                            numberSpacing = OpenTypeNumberSpacing.entries.firstOrNull { it.name == r.optString("numberSpacing") } ?: OpenTypeNumberSpacing.DEFAULT,
                            numberForms = OpenTypeNumberForms.entries.firstOrNull { it.name == r.optString("numberForms") } ?: OpenTypeNumberForms.DEFAULT,
                            stylisticSet = r.optInt("stylisticSet", 0).coerceIn(0, 20),
                            contextualAlternates = r.optBoolean("contextualAlternates", false),
                            allCaps = r.optBoolean("allCaps"),
                            smallCaps = r.optBoolean("smallCaps"),
                            hidden = r.optBoolean("hidden"),
                            textEffect = TextEffect.entries.firstOrNull { it.name == r.optString("textEffect") } ?: TextEffect.NONE,
                            textEffectPreset = r.optString("textEffectPreset").ifBlank { null },
                            textEffectColorHex = if (r.has("textEffectColorHex") && !r.isNull("textEffectColorHex")) r.optLong("textEffectColorHex") else null,
                            hyperlinkUrl = r.optString("hyperlinkUrl").ifBlank { null },
                            bookmarkName = r.optString("bookmarkName").ifBlank { null },
                            isTrackedInsertion = r.optBoolean("isTrackedInsertion"),
                            isTrackedDeletion = r.optBoolean("isTrackedDeletion"),
                            author = r.optString("author").ifBlank { null }
                        )
                    )
                }
                ParagraphBlock(
                    id = id,
                    sectionIndex = secIdx,
                    styleName = o.optString("styleName", "Normal"),
                    alignment = TextAlignMode.entries.firstOrNull { it.name == o.optString("alignment") } ?: TextAlignMode.LEFT,
                    lineSpacing = o.optDouble("lineSpacing", 1.15).toFloat(),
                    spaceBeforePt = o.optDouble("spaceBeforePt", 0.0).toFloat(),
                    spaceAfterPt = o.optDouble("spaceAfterPt", 8.0).toFloat(),
                    leftIndentPt = o.optDouble("leftIndentPt", 0.0).toFloat(),
                    rightIndentPt = o.optDouble("rightIndentPt", 0.0).toFloat(),
                    firstLineIndentPt = o.optDouble("firstLineIndentPt", 0.0).toFloat(),
                    hangingIndentPt = o.optDouble("hangingIndentPt", 0.0).toFloat(),
                    listType = ListType.entries.firstOrNull { it.name == o.optString("listType") } ?: ListType.NONE,
                    listLevel = o.optInt("listLevel", 0),
                    bulletSymbol = o.optString("bulletSymbol", "•"),
                    numberingStyle = o.optString("numberingStyle", "1"),
                    borders = ParagraphBorders(
                        top = o.optBoolean("borderTop", false),
                        bottom = o.optBoolean("borderBottom", false),
                        left = o.optBoolean("borderLeft", false),
                        right = o.optBoolean("borderRight", false),
                        colorHex = o.optLong("borderColorHex", 0xFF8A8886),
                        widthPt = o.optDouble("borderWidthPt", 1.0).toFloat()
                    ),
                    dropCap = o.optBoolean("dropCap"),
                    dropCapInMargin = o.optBoolean("dropCapInMargin"),
                    shadingColorHex = if (o.has("shadingColorHex") && !o.isNull("shadingColorHex")) o.optLong("shadingColorHex") else null,
                    runs = runs.ifEmpty { listOf(TextRun()) }
                )
            }
            "table" -> {
                val rows = mutableListOf<TableRow>()
                val rArr = o.optJSONArray("rows") ?: JSONArray()
                for (r in 0 until rArr.length()) {
                    val ro = rArr.getJSONObject(r)
                    val cArr = ro.optJSONArray("cells") ?: JSONArray()
                    val cells = mutableListOf<TableCell>()
                    for (c in 0 until cArr.length()) {
                        val co = cArr.getJSONObject(c)
                        cells.add(
                            TableCell(
                                id = co.optString("id"),
                                text = co.optString("text"),
                                fontFamily = co.optString("fontFamily", "Calibri"),
                                fontSizePt = co.optDouble("fontSizePt", 11.0).toFloat(),
                                bold = co.optBoolean("bold"),
                                italic = co.optBoolean("italic"),
                                colorHex = co.optLong("colorHex", 0xFF1A1A1A),
                                rowSpan = co.optInt("rowSpan", 1),
                                colSpan = co.optInt("colSpan", 1),
                                isMergedPlaceholder = co.optBoolean("isMergedPlaceholder"),
                                horizontalAlign = TextAlignMode.entries.firstOrNull { it.name == co.optString("horizontalAlign") } ?: TextAlignMode.LEFT,
                                verticalAlign = VerticalAlign.entries.firstOrNull { it.name == co.optString("verticalAlign") } ?: VerticalAlign.CENTER,
                                backgroundColorHex = if (co.has("backgroundColorHex")) co.optLong("backgroundColorHex") else null,
                                borderColorHex = co.optLong("borderColorHex", 0xFFBFBFBF),
                                formula = co.optString("formula").ifBlank { null }
                            )
                        )
                    }
                    rows.add(TableRow(id = ro.optString("id"), cells = cells))
                }
                TableBlock(id = id, sectionIndex = secIdx, rows = rows, styleName = o.optString("styleName", "Grid Table"))
            }
            "image" -> ImageBlock(
                id = id,
                sectionIndex = secIdx,
                imagePath = o.optString("imagePath"),
                widthPt = o.optDouble("widthPt", 240.0).toFloat(),
                heightPt = o.optDouble("heightPt", 160.0).toFloat(),
                rotationDeg = o.optDouble("rotationDeg", 0.0).toFloat(),
                flipHorizontal = o.optBoolean("flipHorizontal"),
                flipVertical = o.optBoolean("flipVertical"),
                alpha = o.optDouble("alpha", 1.0).toFloat(),
                wrapping = ObjectWrapping.entries.firstOrNull { it.name == o.optString("wrapping") } ?: ObjectWrapping.INLINE,
                locked = o.optBoolean("locked"),
                caption = o.optString("caption").ifBlank { null }
            )
            "shape" -> {
                val cArr = o.optJSONArray("chartData") ?: JSONArray()
                val chartData = mutableListOf<Pair<String, Float>>()
                for (i in 0 until cArr.length()) {
                    val item = cArr.getJSONObject(i)
                    chartData.add(item.optString("k") to item.optDouble("v", 0.0).toFloat())
                }
                ShapeBlock(
                    id = id,
                    sectionIndex = secIdx,
                    shapeType = ShapeType.entries.firstOrNull { it.name == o.optString("shapeType") } ?: ShapeType.RECTANGLE,
                    text = o.optString("text"),
                    fillColorHex = o.optLong("fillColorHex", 0xFFD9E1F2),
                    strokeColorHex = o.optLong("strokeColorHex", 0xFF185ABD),
                    widthPt = o.optDouble("widthPt", 220.0).toFloat(),
                    heightPt = o.optDouble("heightPt", 90.0).toFloat(),
                    rotationDeg = o.optDouble("rotationDeg", 0.0).toFloat(),
                    locked = o.optBoolean("locked"),
                    chartData = chartData
                )
            }
            "equation" -> EquationBlock(
                id = id,
                sectionIndex = secIdx,
                latex = o.optString("latex"),
                displayMode = o.optBoolean("displayMode", true),
                equationNumber = if (o.has("equationNumber")) o.optInt("equationNumber") else null,
                alignment = TextAlignMode.entries.firstOrNull { it.name == o.optString("alignment") } ?: TextAlignMode.CENTER,
                fontSizePt = o.optDouble("fontSizePt", 16.0).toFloat(),
                colorHex = o.optLong("colorHex", 0xFF1A1A1A)
            )
            "ink" -> {
                val strokes = mutableListOf<InkStroke>()
                val sArr = o.optJSONArray("strokes") ?: JSONArray()
                for (i in 0 until sArr.length()) {
                    val so = sArr.getJSONObject(i)
                    val pArr = so.optJSONArray("points") ?: JSONArray()
                    val pts = mutableListOf<InkPoint>()
                    for (j in 0 until pArr.length()) {
                        val po = pArr.getJSONObject(j)
                        pts.add(InkPoint(po.optDouble("x").toFloat(), po.optDouble("y").toFloat()))
                    }
                    strokes.add(
                        InkStroke(
                            id = so.optString("id"),
                            points = pts,
                            colorHex = so.optLong("colorHex", 0xFF185ABD),
                            strokeWidth = so.optDouble("strokeWidth", 4.0).toFloat(),
                            isHighlighter = so.optBoolean("isHighlighter")
                        )
                    )
                }
                InkDrawingBlock(id = id, sectionIndex = secIdx, strokes = strokes, heightPt = o.optDouble("heightPt", 140.0).toFloat())
            }
            "page_break" -> PageBreakBlock(id = id, sectionIndex = secIdx)
            "column_break" -> ColumnBreakBlock(id = id, sectionIndex = secIdx)
            "toc" -> TocBlock(id = id, sectionIndex = secIdx, title = o.optString("title", "Table of Contents"))
            else -> null
        }
    }
}
