package com.example.deskoffice.ui.word

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.FormatAlignLeft
import androidx.compose.material.icons.automirrored.filled.FormatAlignRight
import androidx.compose.material.icons.automirrored.filled.FormatIndentDecrease
import androidx.compose.material.icons.automirrored.filled.FormatIndentIncrease
import androidx.compose.material.icons.automirrored.filled.MergeType
import androidx.compose.material.icons.automirrored.filled.NoteAdd
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.Color
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.deskoffice.engine.fonts.OfficeFontDescriptor
import com.example.deskoffice.engine.table.TableFormulaEngine
import com.example.deskoffice.model.*
import com.example.deskoffice.ui.viewmodel.DrawTool
import com.example.deskoffice.ui.viewmodel.WordEditorViewModel

@Composable
fun FileRibbonGroups(
    onSave: () -> Unit,
    onExport: () -> Unit,
    onPrint: () -> Unit,
    onVersionHistory: () -> Unit,
    onSecurity: () -> Unit,
    onSaveTemplate: () -> Unit
) {
    RibbonGroup(label = "Document", tabSlug = "file") {
        RibbonLargeButton(Icons.Default.Save, "Save", testTag = "file_save") { onSave() }
        RibbonLargeButton(Icons.Default.FileUpload, "Export / Save As", testTag = "file_export") { onExport() }
        RibbonLargeButton(Icons.Default.Print, "Print", testTag = "file_print") { onPrint() }
    }
    RibbonGroup(label = "History & Protection", tabSlug = "file") {
        RibbonLargeButton(Icons.Default.History, "Version\nHistory") { onVersionHistory() }
        RibbonLargeButton(Icons.Default.Lock, "Protect\nDocument") { onSecurity() }
        RibbonLargeButton(Icons.Default.Style, "Save as\nTemplate") { onSaveTemplate() }
    }
}

@Composable
fun DrawRibbonGroups(vm: WordEditorViewModel) {
    val activeTool by vm.drawTool.collectAsStateWithLifecycle()
    val activeColor by vm.drawColorHex.collectAsStateWithLifecycle()
    RibbonGroup("Tools") {
        RibbonLargeButton(Icons.Default.PanToolAlt, "Select", activeTool == DrawTool.NONE) { vm.setDrawTool(DrawTool.NONE) }
        RibbonLargeButton(Icons.Default.Edit, "Pen", activeTool == DrawTool.PEN, testTag = "draw_pen") {
            vm.setDrawTool(DrawTool.PEN); vm.setDrawStrokeWidth(4f)
        }
        RibbonLargeButton(Icons.Default.Create, "Pencil", activeTool == DrawTool.PENCIL) {
            vm.setDrawTool(DrawTool.PENCIL); vm.setDrawStrokeWidth(2f)
        }
        RibbonLargeButton(Icons.Default.Brush, "Highlighter", activeTool == DrawTool.HIGHLIGHTER) {
            vm.setDrawTool(DrawTool.HIGHLIGHTER); vm.setDrawStrokeWidth(16f)
        }
        RibbonLargeButton(Icons.Default.AutoFixOff, "Eraser", activeTool == DrawTool.ERASER) {
            vm.setDrawTool(DrawTool.ERASER)
        }
    }
    RibbonGroup("Ink Colors") {
        RibbonLargeButton(Icons.Default.Circle, "Blue", selected = activeColor == 0xFF185ABD, tint = Color(0xFF185ABD)) { vm.setDrawColor(0xFF185ABD) }
        RibbonLargeButton(Icons.Default.Circle, "Red", selected = activeColor == 0xFFB30B00, tint = Color(0xFFB30B00)) { vm.setDrawColor(0xFFB30B00) }
        RibbonLargeButton(Icons.Default.Circle, "Black", selected = activeColor == 0xFF1A1A1A, tint = Color(0xFF1A1A1A)) { vm.setDrawColor(0xFF1A1A1A) }
        RibbonLargeButton(Icons.Default.Circle, "Green", selected = activeColor == 0xFF107C10, tint = Color(0xFF107C10)) { vm.setDrawColor(0xFF107C10) }
        RibbonLargeButton(Icons.Default.Circle, "Yellow", selected = activeColor == 0xFFFFD500, tint = Color(0xFFFFD500)) { vm.setDrawColor(0xFFFFD500) }
    }
    RibbonGroup("Convert") {
        RibbonLargeButton(Icons.Default.AutoAwesome, "Ink to\nShape") { vm.convertLastInkToShape() }
    }
}

@Composable
fun DesignRibbonGroups(
    doc: OfficeDocument,
    vm: WordEditorViewModel,
    onOpenWatermarkDialog: () -> Unit
) {
    val sec = doc.sections.firstOrNull() ?: DocumentSection()
    RibbonGroup("Themes") {
        RibbonLargeButton(Icons.Default.Palette, "Office\nClassic", doc.themeName == "Office Classic") {
            vm.applyTheme("Office Classic")
        }
        RibbonLargeButton(Icons.Default.Article, "Academic\nSerif", doc.themeName == "Academic Serif") {
            vm.applyTheme("Academic Serif")
        }
        RibbonLargeButton(Icons.Default.Translate, "Bengali\nEditorial", doc.themeName == "Bengali Editorial") {
            vm.applyTheme("Bengali Editorial")
        }
    }
    RibbonGroup("Page Background") {
        RibbonLargeButton(Icons.Default.BrandingWatermark, "Watermark", sec.watermark.enabled) { onOpenWatermarkDialog() }
        RibbonLargeButton(Icons.Default.FormatColorFill, "Page\nColor", sec.pageColorHex != 0xFFFFFFFF) {
            vm.updatePrimarySection {
                val next = when (it.pageColorHex) {
                    0xFFFFFFFF -> 0xFFFFFDF0
                    0xFFFFFDF0 -> 0xFFEFF6FC
                    else -> 0xFFFFFFFF
                }
                it.copy(pageColorHex = next)
            }
        }
        RibbonLargeButton(Icons.Default.BorderOuter, "Page\nBorders", sec.pageBorder.enabled) {
            vm.updatePrimarySection { it.copy(pageBorder = it.pageBorder.copy(enabled = !it.pageBorder.enabled)) }
        }
    }
}

@Composable
fun LayoutRibbonGroups(
    doc: OfficeDocument,
    selectedBlock: DocBlock?,
    vm: WordEditorViewModel,
    onOpenCustomSizeDialog: () -> Unit,
    onOpenParagraphDialog: () -> Unit = {}
) {
    val sec = doc.sections.firstOrNull() ?: DocumentSection()
    val fmtState by vm.selectionFormatState.collectAsStateWithLifecycle()

    // --- 1. PAGE SETUP ---
    RibbonGroup(
        label = "Page Setup",
        tabSlug = "layout",
        onLauncherClick = onOpenCustomSizeDialog,
        launcherTestTag = "btn_page_setup_launcher",
        launcherContentDesc = "Open Page Setup"
    ) {
        RibbonLargeButton(Icons.Default.Margin, "Margins\n${(sec.margins.leftPt / 72f).toInt()}in", testTag = "layout_margins") {
            vm.updatePrimarySection {
                val next = if (it.margins.leftPt > 50f) 36f else 72f
                it.copy(margins = PageMargins(next, next, next, next))
            }
        }
        RibbonLargeButton(
            Icons.Default.ScreenRotation,
            if (sec.orientation == PageOrientation.PORTRAIT) "Portrait" else "Landscape",
            sec.orientation == PageOrientation.LANDSCAPE,
            testTag = "layout_orientation"
        ) {
            vm.updatePrimarySection {
                it.copy(orientation = if (it.orientation == PageOrientation.PORTRAIT) PageOrientation.LANDSCAPE else PageOrientation.PORTRAIT)
            }
        }
        RibbonLargeButton(Icons.Default.AspectRatio, "Size:\n${sec.pageSize.label}", testTag = "layout_size") { onOpenCustomSizeDialog() }
        RibbonLargeButton(Icons.Default.ViewColumn, "Cols: ${sec.columns}", sec.columns > 1, testTag = "layout_columns") {
            vm.updatePrimarySection { it.copy(columns = (it.columns % 3) + 1) }
        }
        Column {
            RibbonSmallButton(Icons.Default.VerticalSplit, "Divider", sec.columnDivider) {
                vm.updatePrimarySection { it.copy(columnDivider = !it.columnDivider) }
            }
            RibbonSmallButton(Icons.Default.FormatListNumbered, "Line #", sec.lineNumbers) {
                vm.updatePrimarySection { it.copy(lineNumbers = !it.lineNumbers) }
            }
        }
        Column {
            RibbonSmallButton(Icons.Default.InsertPageBreak, "Col Break") { vm.insertBlockAfterSelected(ColumnBreakBlock()) }
            RibbonSmallButton(Icons.Default.PostAdd, "Sec Break") { vm.addNewSectionBreak() }
        }
    }

    // --- 2. PARAGRAPH ---
    RibbonGroup(
        label = "Paragraph",
        tabSlug = "layout",
        onLauncherClick = onOpenParagraphDialog,
        launcherTestTag = "btn_layout_paragraph_launcher",
        launcherContentDesc = "Open Paragraph Spacing Settings"
    ) {
        Column {
            RibbonSmallButton(Icons.AutoMirrored.Filled.FormatIndentIncrease, "Indent +", testTag = "layout_indent_inc") {
                vm.increaseIndent()
            }
            RibbonSmallButton(Icons.AutoMirrored.Filled.FormatIndentDecrease, "Indent -", testTag = "layout_indent_dec") {
                vm.decreaseIndent()
            }
        }
        Column {
            RibbonSmallButton(
                Icons.Default.ExpandLess,
                "Before: ${(fmtState.spaceBeforePt ?: 0f).toInt()}pt",
                testTag = "layout_space_before"
            ) {
                vm.transformCurrentParagraph {
                    val next = if (it.spaceBeforePt >= 18f) 0f else it.spaceBeforePt + 6f
                    it.copy(spaceBeforePt = next)
                }
            }
            RibbonSmallButton(
                Icons.Default.ExpandMore,
                "After: ${(fmtState.spaceAfterPt ?: 8f).toInt()}pt",
                testTag = "layout_space_after"
            ) {
                vm.transformCurrentParagraph {
                    val next = if (it.spaceAfterPt >= 24f) 0f else it.spaceAfterPt + 6f
                    it.copy(spaceAfterPt = next)
                }
            }
        }
    }

    // --- 3. ARRANGE ---
    var showWrapMenu by remember { mutableStateOf(false) }
    RibbonGroup(label = "Arrange", tabSlug = "layout") {
        Box {
            RibbonLargeButton(
                Icons.Default.WrapText,
                "Wrap\nText ▾",
                enabled = selectedBlock is ImageBlock || selectedBlock is ShapeBlock,
                testTag = "layout_wrap_text"
            ) {
                showWrapMenu = true
            }
            DropdownMenu(expanded = showWrapMenu, onDismissRequest = { showWrapMenu = false }) {
                ObjectWrapping.entries.forEach { wrap ->
                    DropdownMenuItem(
                        text = { Text(wrap.name.replace('_', ' ')) },
                        onClick = {
                            showWrapMenu = false
                            when (selectedBlock) {
                                is ImageBlock -> vm.updateImageBlock(selectedBlock.id) { it.copy(wrapping = wrap) }
                                is ShapeBlock -> vm.updateShapeBlock(selectedBlock.id) { it.copy(wrapping = wrap) }
                                else -> Unit
                            }
                        }
                    )
                }
            }
        }
        Column {
            RibbonSmallButton(
                Icons.Default.FlipToFront,
                "Forward",
                enabled = selectedBlock != null,
                testTag = "layout_bring_forward"
            ) {
                selectedBlock?.let { vm.moveBlockUp(it.id) }
            }
            RibbonSmallButton(
                Icons.Default.FlipToBack,
                "Backward",
                enabled = selectedBlock != null,
                testTag = "layout_send_backward"
            ) {
                selectedBlock?.let { vm.moveBlockDown(it.id) }
            }
        }
    }

    // --- 4. PAGE COLOR ---
    var showPageColorMenu by remember { mutableStateOf(false) }
    RibbonGroup(label = "Page Color", tabSlug = "layout") {
        Box {
            RibbonLargeButton(
                Icons.Default.FormatColorFill,
                "Page\nColor",
                selected = sec.pageColorHex != 0xFFFFFFFF,
                testTag = "layout_page_color"
            ) {
                showPageColorMenu = true
            }
            DropdownMenu(expanded = showPageColorMenu, onDismissRequest = { showPageColorMenu = false }) {
                listOf(
                    "White (Default)" to 0xFFFFFFFFL,
                    "Warm Ivory" to 0xFFFFFDF0L,
                    "Ice Blue" to 0xFFEFF6FCL,
                    "Soft Mint" to 0xFFEAF6ECL,
                    "Soft Rose" to 0xFFFDF0F0L
                ).forEach { (name, hex) ->
                    DropdownMenuItem(
                        text = { Text(name) },
                        onClick = {
                            showPageColorMenu = false
                            vm.updatePrimarySection { it.copy(pageColorHex = hex) }
                        }
                    )
                }
            }
        }
    }

    // --- 5. PAGE BORDER ---
    RibbonGroup(label = "Page Border", tabSlug = "layout") {
        RibbonLargeButton(
            Icons.Default.BorderOuter,
            "Page\nBorders",
            selected = sec.pageBorder.enabled,
            testTag = "layout_page_border"
        ) {
            vm.updatePrimarySection { it.copy(pageBorder = it.pageBorder.copy(enabled = !it.pageBorder.enabled)) }
        }
    }
}

@Composable
fun ReferencesRibbonGroups(
    vm: WordEditorViewModel,
    onOpenNoteDialog: (Boolean) -> Unit,
    onOpenCitationDialog: () -> Unit
) {
    RibbonGroup("Table of Contents") {
        RibbonLargeButton(Icons.Default.Toc, "Insert\nTOC") { vm.insertBlockAfterSelected(TocBlock()) }
    }
    RibbonGroup("Footnotes") {
        RibbonLargeButton(Icons.Default.NoteAdd, "Insert\nFootnote") { onOpenNoteDialog(false) }
        RibbonLargeButton(Icons.Default.Notes, "Insert\nEndnote") { onOpenNoteDialog(true) }
    }
    RibbonGroup("Citations & Bibliography") {
        RibbonLargeButton(Icons.Default.MenuBook, "Insert\nCitation") { onOpenCitationDialog() }
        RibbonLargeButton(Icons.Default.LibraryBooks, "Bibliography") { vm.insertBibliography() }
        RibbonLargeButton(Icons.Default.Label, "Caption") {
            vm.insertBlockAfterSelected(ParagraphBlock(styleName = "Subtitle", runs = listOf(TextRun(text = "Figure 1: Caption", italic = true, fontSizePt = 10.5f))))
        }
    }
}

@Composable
fun MailingsRibbonGroups(vm: WordEditorViewModel, allFonts: List<OfficeFontDescriptor>) {
    val previewIdx by vm.mailMergePreviewIndex.collectAsStateWithLifecycle()
    val rows by vm.mailMergeRows.collectAsStateWithLifecycle()
    RibbonGroup("Create & Merge") {
        RibbonLargeButton(Icons.Default.Email, "Envelope") {
            vm.insertBlockAfterSelected(ParagraphBlock(runs = listOf(TextRun(text = "TO: {{Name}}\n{{City}}\n\nFROM: Sender Address"))))
        }
        RibbonLargeButton(Icons.Default.PersonAdd, "Insert\n{{Name}}") { vm.insertMergeField("Name") }
        RibbonLargeButton(Icons.Default.Badge, "Insert\n{{Role}}") { vm.insertMergeField("Role") }
        RibbonLargeButton(Icons.Default.LocationCity, "Insert\n{{City}}") { vm.insertMergeField("City") }
    }
    RibbonGroup("Preview & Finish") {
        RibbonLargeButton(
            Icons.Default.Preview,
            if (previewIdx == null) "Preview\nResults" else "Record\n#${previewIdx!! + 1}/${rows.size}",
            previewIdx != null
        ) {
            val next = when {
                rows.isEmpty() -> null
                previewIdx == null -> 0
                previewIdx!! + 1 < rows.size -> previewIdx!! + 1
                else -> null
            }
            vm.toggleMailMergePreview(next)
        }
        RibbonLargeButton(Icons.AutoMirrored.Filled.MergeType, "Finish &\nMerge") {
            vm.finishMailMergeAndSaveAll(allFonts)
        }
    }
}

@Composable
fun ReviewRibbonGroups(
    doc: OfficeDocument,
    vm: WordEditorViewModel,
    onOpenSpellDialog: () -> Unit,
    onOpenThesaurusDialog: () -> Unit,
    onOpenSecurityDialog: () -> Unit
) {
    // --- 1. PROOFING ---
    RibbonGroup(label = "Proofing", tabSlug = "review") {
        RibbonLargeButton(Icons.Default.Spellcheck, "Spelling &\nGrammar", testTag = "review_spellcheck") { onOpenSpellDialog() }
        RibbonLargeButton(Icons.Default.Book, "Thesaurus", testTag = "review_thesaurus") { onOpenThesaurusDialog() }
    }
    // --- 2. BENGALI ENCODING ---
    RibbonGroup(label = "Bengali Encoding", tabSlug = "review") {
        RibbonLargeButton(Icons.Default.Translate, "Unicode ->\nBijoy", testTag = "btn_to_bijoy") { vm.convertEncoding(toBijoy = true) }
        RibbonLargeButton(Icons.Default.GTranslate, "Bijoy ->\nUnicode", testTag = "btn_to_unicode") { vm.convertEncoding(toBijoy = false) }
    }
    // --- 3. PROTECT ---
    RibbonGroup(label = "Protect", tabSlug = "review") {
        RibbonLargeButton(Icons.Default.Visibility, "Read-Only", doc.isReadOnly, testTag = "review_readonly") { vm.toggleReadOnly() }
        RibbonLargeButton(Icons.Default.Lock, "Restrict /\nPassword", doc.passwordHash != null, testTag = "review_protect") { onOpenSecurityDialog() }
    }
}

@Composable
fun ViewRibbonGroups(
    vm: WordEditorViewModel,
    showRuler: Boolean,
    showGridlines: Boolean,
    showNavPane: Boolean,
    multiPageView: Boolean,
    isDarkTheme: Boolean,
    onToggleDarkTheme: () -> Unit
) {
    val mode by vm.viewMode.collectAsStateWithLifecycle()
    val zoom by vm.zoomPercent.collectAsStateWithLifecycle()
    RibbonGroup(label = "Views", tabSlug = "view") {
        RibbonLargeButton(Icons.Default.ChromeReaderMode, "Read\nMode", mode == ViewMode.READ_MODE) { vm.setViewMode(ViewMode.READ_MODE) }
        RibbonLargeButton(Icons.Default.Description, "Print\nLayout", mode == ViewMode.PRINT_LAYOUT) { vm.setViewMode(ViewMode.PRINT_LAYOUT) }
        RibbonLargeButton(Icons.Default.Language, "Web\nLayout", mode == ViewMode.WEB_LAYOUT) { vm.setViewMode(ViewMode.WEB_LAYOUT) }
        RibbonLargeButton(Icons.Default.FormatListBulleted, "Outline", mode == ViewMode.OUTLINE_VIEW) { vm.setViewMode(ViewMode.OUTLINE_VIEW) }
        RibbonLargeButton(Icons.Default.Notes, "Draft", mode == ViewMode.DRAFT_VIEW) { vm.setViewMode(ViewMode.DRAFT_VIEW) }
    }
    RibbonGroup(label = "Show", tabSlug = "view") {
        RibbonLargeButton(Icons.Default.Straighten, "Ruler", showRuler) { vm.toggleRuler() }
        RibbonLargeButton(Icons.Default.Grid4x4, "Gridlines", showGridlines) { vm.toggleGridlines() }
        RibbonLargeButton(Icons.Default.MenuOpen, "Nav Pane", showNavPane) { vm.toggleNavigationPane() }
    }
    RibbonGroup(label = "Zoom & Window", tabSlug = "view") {
        RibbonLargeButton(Icons.Default.ZoomIn, "Zoom +") { vm.setZoom(zoom + 15) }
        RibbonLargeButton(Icons.Default.ZoomOut, "Zoom -") { vm.setZoom(zoom - 15) }
        RibbonLargeButton(Icons.Default.AutoStories, "Multi\nPage", multiPageView) { vm.toggleMultiPageView() }
        RibbonLargeButton(Icons.Default.Fullscreen, "Full\nScreen") { vm.toggleFullScreen() }
        RibbonLargeButton(Icons.Default.DarkMode, "Dark\nTheme", isDarkTheme) { onToggleDarkTheme() }
    }
}

@Composable
fun HelpRibbonGroups(onOpenHelpDialog: () -> Unit) {
    RibbonGroup("DeskOffice Support") {
        RibbonLargeButton(Icons.Default.Keyboard, "Shortcuts") { onOpenHelpDialog() }
        RibbonLargeButton(Icons.Default.Help, "Bengali &\nOffice Guide") { onOpenHelpDialog() }
    }
}

@Composable
fun TableDesignRibbonGroups(table: TableBlock?, vm: WordEditorViewModel) {
    val cellPosState by vm.selectedTableCell.collectAsStateWithLifecycle()
    val cellPos = cellPosState ?: (0 to 0)

    // --- 1. TABLE STYLE OPTIONS ---
    RibbonGroup(label = "Table Style Options", tabSlug = "table_design") {
        RibbonLargeButton(
            Icons.Default.TableRows,
            "Header\nRow",
            selected = table?.repeatHeaderRow ?: true,
            testTag = "td_header_row"
        ) {
            vm.transformSelectedTable { it.copy(repeatHeaderRow = !it.repeatHeaderRow) }
        }
        RibbonLargeButton(
            Icons.Default.ViewStream,
            "AutoFit",
            selected = table?.autoFit ?: true,
            testTag = "td_autofit"
        ) {
            vm.transformSelectedTable { it.copy(autoFit = !it.autoFit) }
        }
    }

    // --- 2. TABLE STYLES ---
    RibbonGroup(label = "Table Styles", tabSlug = "table_design") {
        listOf("Grid Table", "Light Shading", "Blue Accent", "Plain Table").forEach { style ->
            RibbonLargeButton(
                Icons.Default.TableChart,
                style.replace(" ", "\n"),
                selected = table?.styleName == style
            ) {
                vm.transformSelectedTable { t ->
                    val updatedRows = t.rows.mapIndexed { rIdx, row ->
                        row.copy(
                            cells = row.cells.map { c ->
                                val bg = when (style) {
                                    "Light Shading" -> if (rIdx == 0) 0xFF185ABDL else if (rIdx % 2 == 1) 0xFFF3F2F1L else null
                                    "Blue Accent" -> if (rIdx == 0) 0xFF185ABDL else if (rIdx % 2 == 1) 0xFFE8F1FBL else null
                                    "Plain Table" -> null
                                    else -> c.backgroundColorHex
                                }
                                val fg = if ((style == "Light Shading" || style == "Blue Accent") && rIdx == 0) 0xFFFFFFFFL else 0xFF1A1A1AL
                                val bw = if (style == "Plain Table") 0f else 0.75f
                                c.copy(backgroundColorHex = bg, colorHex = fg, bold = rIdx == 0 && style != "Plain Table", borderWidthPt = bw)
                            }
                        )
                    }
                    t.copy(styleName = style, rows = updatedRows)
                }
            }
        }
    }

    // --- 3. SHADING ---
    var showShadingMenu by remember { mutableStateOf(false) }
    RibbonGroup(label = "Shading", tabSlug = "table_design") {
        Box {
            RibbonLargeButton(Icons.Default.FormatColorFill, "Shading ▾", testTag = "td_shading") {
                showShadingMenu = true
            }
            DropdownMenu(expanded = showShadingMenu, onDismissRequest = { showShadingMenu = false }) {
                listOf(
                    "Ice Blue" to 0xFFE8F1FBL,
                    "Word Blue" to 0xFF185ABDL,
                    "Soft Yellow" to 0xFFFFF4CEL,
                    "Mint" to 0xFFE2EFDAL,
                    "Light Gray" to 0xFFF3F2F1L
                ).forEach { (name, hex) ->
                    DropdownMenuItem(
                        text = { Text(name) },
                        onClick = {
                            showShadingMenu = false
                            vm.transformSelectedTable { t ->
                                t.copy(
                                    rows = t.rows.mapIndexed { rIdx, row ->
                                        if (rIdx != cellPos.first) row
                                        else row.copy(
                                            cells = row.cells.mapIndexed { cIdx, c ->
                                                if (cIdx != cellPos.second) c else c.copy(backgroundColorHex = hex)
                                            }
                                        )
                                    }
                                )
                            }
                        }
                    )
                }
                HorizontalDivider()
                DropdownMenuItem(
                    text = { Text("No Fill") },
                    onClick = {
                        showShadingMenu = false
                        vm.transformSelectedTable { t ->
                            t.copy(
                                rows = t.rows.mapIndexed { rIdx, row ->
                                    if (rIdx != cellPos.first) row
                                    else row.copy(
                                        cells = row.cells.mapIndexed { cIdx, c ->
                                            if (cIdx != cellPos.second) c else c.copy(backgroundColorHex = null)
                                        }
                                    )
                                }
                            )
                        }
                    }
                )
            }
        }
    }

    // --- 4. BORDERS ---
    var showBorderMenu by remember { mutableStateOf(false) }
    RibbonGroup(
        label = "Borders",
        tabSlug = "table_design",
        onLauncherClick = { showBorderMenu = true },
        launcherTestTag = "btn_table_borders_launcher",
        launcherContentDesc = "Open Borders and Shading options"
    ) {
        Box {
            RibbonLargeButton(Icons.Default.BorderAll, "Borders ▾", testTag = "td_borders") {
                showBorderMenu = true
            }
            DropdownMenu(expanded = showBorderMenu, onDismissRequest = { showBorderMenu = false }) {
                DropdownMenuItem(
                    text = { Text("All Borders (0.75 pt)") },
                    onClick = {
                        showBorderMenu = false
                        vm.transformSelectedTable { t ->
                            t.copy(rows = t.rows.map { r -> r.copy(cells = r.cells.map { it.copy(borderWidthPt = 0.75f) }) })
                        }
                    }
                )
                DropdownMenuItem(
                    text = { Text("Thick Borders (1.5 pt)") },
                    onClick = {
                        showBorderMenu = false
                        vm.transformSelectedTable { t ->
                            t.copy(rows = t.rows.map { r -> r.copy(cells = r.cells.map { it.copy(borderWidthPt = 1.5f) }) })
                        }
                    }
                )
                DropdownMenuItem(
                    text = { Text("No Border") },
                    onClick = {
                        showBorderMenu = false
                        vm.transformSelectedTable { t ->
                            t.copy(rows = t.rows.map { r -> r.copy(cells = r.cells.map { it.copy(borderWidthPt = 0f) }) })
                        }
                    }
                )
            }
        }
    }
}

@Composable
fun TableLayoutRibbonGroups(table: TableBlock?, vm: WordEditorViewModel) {
    val cellPosState by vm.selectedTableCell.collectAsStateWithLifecycle()
    val selectedBlockId by vm.selectedBlockId.collectAsStateWithLifecycle()
    val showGridlines by vm.showGridlines.collectAsStateWithLifecycle()
    val cellPos = cellPosState ?: (0 to 0)

    // --- 1. TABLE ---
    RibbonGroup(label = "Table", tabSlug = "table_layout") {
        RibbonLargeButton(Icons.Default.GridOn, "View\nGridlines", selected = showGridlines, testTag = "tl_gridlines") {
            vm.toggleGridlines()
        }
        RibbonLargeButton(Icons.Default.Tune, "Properties", testTag = "tl_properties") {
            vm.transformSelectedTable { it.copy(autoFit = !it.autoFit) }
        }
    }

    // --- 2. DRAW ---
    RibbonGroup(label = "Draw", tabSlug = "table_layout") {
        RibbonLargeButton(Icons.Default.BorderColor, "Draw\nTable", testTag = "tl_draw_table") {
            vm.transformSelectedTable { TableFormulaEngine.addRow(it, cellPos.first) }
        }
        RibbonLargeButton(Icons.Default.AutoFixOff, "Eraser", testTag = "tl_eraser") {
            vm.transformSelectedTable { t ->
                t.copy(
                    rows = t.rows.mapIndexed { rIdx, row ->
                        if (rIdx != cellPos.first) row
                        else row.copy(
                            cells = row.cells.mapIndexed { cIdx, c ->
                                if (cIdx != cellPos.second) c else c.copy(borderWidthPt = 0f)
                            }
                        )
                    }
                )
            }
        }
    }

    // --- 3. ROWS & COLUMNS ---
    RibbonGroup(label = "Rows & Columns", tabSlug = "table_layout") {
        RibbonLargeButton(Icons.Default.AddBox, "Add Row", testTag = "tl_add_row") {
            vm.transformSelectedTable { TableFormulaEngine.addRow(it, cellPos.first) }
        }
        RibbonLargeButton(Icons.Default.IndeterminateCheckBox, "Del Row", testTag = "tl_del_row") {
            vm.transformSelectedTable { TableFormulaEngine.deleteRow(it, cellPos.first) }
        }
        RibbonLargeButton(Icons.Default.ViewColumn, "Add Col", testTag = "tl_add_col") {
            vm.transformSelectedTable { TableFormulaEngine.addColumn(it, cellPos.second) }
        }
        RibbonLargeButton(Icons.Default.RemoveCircleOutline, "Del Col", testTag = "tl_del_col") {
            vm.transformSelectedTable { TableFormulaEngine.deleteColumn(it, cellPos.second) }
        }
    }

    // --- 4. MERGE ---
    RibbonGroup(label = "Merge", tabSlug = "table_layout") {
        RibbonLargeButton(Icons.Default.CallMerge, "Merge\nCells", testTag = "tl_merge_cells") {
            vm.transformSelectedTable { TableFormulaEngine.mergeRight(it, cellPos.first, cellPos.second) }
        }
        RibbonLargeButton(Icons.Default.CallSplit, "Split\nCell", testTag = "tl_split_cell") {
            vm.transformSelectedTable { TableFormulaEngine.splitCell(it, cellPos.first, cellPos.second) }
        }
    }

    // --- 5. CELL SIZE ---
    RibbonGroup(
        label = "Cell Size",
        tabSlug = "table_layout",
        onLauncherClick = { vm.transformSelectedTable { it.copy(autoFit = !it.autoFit) } },
        launcherTestTag = "btn_cell_size_launcher",
        launcherContentDesc = "Toggle Table Cell AutoFit"
    ) {
        RibbonLargeButton(Icons.Default.FitScreen, "AutoFit", selected = table?.autoFit ?: true, testTag = "tl_autofit") {
            vm.transformSelectedTable { it.copy(autoFit = !it.autoFit) }
        }
        Column {
            RibbonSmallButton(Icons.Default.Height, "Height +", testTag = "tl_height_inc") {
                vm.transformSelectedTable { t ->
                    t.copy(rows = t.rows.mapIndexed { rIdx, r -> if (rIdx == cellPos.first) r.copy(heightDp = (r.heightDp + 6f).coerceAtMost(120f)) else r })
                }
            }
            RibbonSmallButton(Icons.Default.Compress, "Height -", testTag = "tl_height_dec") {
                vm.transformSelectedTable { t ->
                    t.copy(rows = t.rows.mapIndexed { rIdx, r -> if (rIdx == cellPos.first) r.copy(heightDp = (r.heightDp - 6f).coerceAtLeast(24f)) else r })
                }
            }
        }
    }

    // --- 6. ALIGNMENT ---
    RibbonGroup(label = "Alignment", tabSlug = "table_layout") {
        val currentCell = table?.rows?.getOrNull(cellPos.first)?.cells?.getOrNull(cellPos.second)
        Column {
            RibbonIconToggle(Icons.AutoMirrored.Filled.FormatAlignLeft, "Cell Align Left", currentCell?.horizontalAlign == TextAlignMode.LEFT, "tl_align_left") {
                vm.transformSelectedTable { t ->
                    t.copy(rows = t.rows.mapIndexed { rIdx, r -> if (rIdx != cellPos.first) r else r.copy(cells = r.cells.mapIndexed { cIdx, c -> if (cIdx != cellPos.second) c else c.copy(horizontalAlign = TextAlignMode.LEFT) }) })
                }
            }
            RibbonIconToggle(Icons.Default.FormatAlignCenter, "Cell Align Center", currentCell?.horizontalAlign == TextAlignMode.CENTER, "tl_align_center") {
                vm.transformSelectedTable { t ->
                    t.copy(rows = t.rows.mapIndexed { rIdx, r -> if (rIdx != cellPos.first) r else r.copy(cells = r.cells.mapIndexed { cIdx, c -> if (cIdx != cellPos.second) c else c.copy(horizontalAlign = TextAlignMode.CENTER) }) })
                }
            }
        }
        Column {
            RibbonIconToggle(Icons.AutoMirrored.Filled.FormatAlignRight, "Cell Align Right", currentCell?.horizontalAlign == TextAlignMode.RIGHT, "tl_align_right") {
                vm.transformSelectedTable { t ->
                    t.copy(rows = t.rows.mapIndexed { rIdx, r -> if (rIdx != cellPos.first) r else r.copy(cells = r.cells.mapIndexed { cIdx, c -> if (cIdx != cellPos.second) c else c.copy(horizontalAlign = TextAlignMode.RIGHT) }) })
                }
            }
            RibbonIconToggle(Icons.Default.VerticalAlignCenter, "Cell V-Center", currentCell?.verticalAlign == VerticalAlign.CENTER, "tl_valign_center") {
                vm.transformSelectedTable { t ->
                    t.copy(rows = t.rows.mapIndexed { rIdx, r -> if (rIdx != cellPos.first) r else r.copy(cells = r.cells.mapIndexed { cIdx, c -> if (cIdx != cellPos.second) c else c.copy(verticalAlign = VerticalAlign.CENTER) }) })
                }
            }
        }
    }

    // --- 7. DATA ---
    RibbonGroup(label = "Data", tabSlug = "table_layout") {
        RibbonLargeButton(Icons.Default.SortByAlpha, "Sort A-Z", testTag = "tl_sort") {
            vm.transformSelectedTable { TableFormulaEngine.sortByColumn(it, cellPos.second, true) }
        }
        RibbonLargeButton(Icons.Default.Functions, "Formula\n=SUM", testTag = "tl_formula") {
            vm.updateTableCell(selectedBlockId ?: return@RibbonLargeButton, cellPos.first, cellPos.second, "", "=SUM(ABOVE)")
        }
    }
}

@Composable
fun HeaderFooterContextualRibbonGroups(
    doc: OfficeDocument,
    vm: WordEditorViewModel,
    onOpenHeaderFooterDialog: () -> Unit
) {
    val sec = doc.sections.firstOrNull() ?: DocumentSection()
    RibbonGroup(label = "Header & Footer", tabSlug = "header_footer") {
        RibbonLargeButton(Icons.Default.VerticalAlignTop, "Edit\nHeader", sec.headerText.isNotBlank()) { onOpenHeaderFooterDialog() }
        RibbonLargeButton(Icons.Default.VerticalAlignBottom, "Edit\nFooter", sec.footerText.isNotBlank()) { onOpenHeaderFooterDialog() }
        RibbonLargeButton(Icons.Default.Numbers, "Page\nNumber", sec.showPageNumbers) {
            vm.updatePageNumberConfig(!sec.showPageNumbers, sec.pageNumberPosition, sec.pageNumberFormat)
        }
    }
    RibbonGroup(label = "Options", tabSlug = "header_footer") {
        RibbonLargeButton(Icons.Default.LooksOne, "Different\nFirst Page", sec.differentFirstPage) {
            vm.updatePrimarySection { it.copy(differentFirstPage = !it.differentFirstPage) }
        }
        RibbonLargeButton(Icons.Default.Compare, "Odd &\nEven", sec.differentOddEven) {
            vm.updatePrimarySection { it.copy(differentOddEven = !it.differentOddEven) }
        }
    }
    RibbonGroup(label = "Close", tabSlug = "header_footer") {
        RibbonLargeButton(Icons.Default.Close, "Close\nHeader/Footer", testTag = "hf_close_btn") {
            vm.exitHeaderFooterMode()
        }
    }
}

@Composable
fun PictureContextualRibbonGroups(img: ImageBlock?, vm: WordEditorViewModel) {
    if (img == null) return
    RibbonGroup(label = "Adjust & Transform", tabSlug = "picture_format") {
        RibbonLargeButton(Icons.Default.RotateRight, "Rotate 90°") { vm.updateImageBlock(img.id) { it.copy(rotationDeg = (it.rotationDeg + 90f) % 360f) } }
        RibbonLargeButton(Icons.Default.Flip, "Flip H") { vm.updateImageBlock(img.id) { it.copy(flipHorizontal = !it.flipHorizontal) } }
        RibbonLargeButton(Icons.Default.Opacity, "Alpha") { vm.updateImageBlock(img.id) { it.copy(alpha = if (it.alpha > 0.6f) 0.55f else 1f) } }
        RibbonLargeButton(Icons.Default.ZoomIn, "Larger") { vm.updateImageBlock(img.id) { it.copy(widthPt = it.widthPt + 30f, heightPt = it.heightPt + 20f) } }
        RibbonLargeButton(Icons.Default.ZoomOut, "Smaller") { vm.updateImageBlock(img.id) { it.copy(widthPt = (it.widthPt - 30f).coerceAtLeast(60f), heightPt = (it.heightPt - 20f).coerceAtLeast(40f)) } }
    }
    RibbonGroup(label = "Arrange", tabSlug = "picture_format") {
        RibbonLargeButton(Icons.Default.Lock, if (img.locked) "Unlock" else "Lock", img.locked) { vm.updateImageBlock(img.id) { it.copy(locked = !it.locked) } }
        RibbonLargeButton(Icons.Default.ArrowUpward, "Move Up") { vm.moveBlockUp(img.id) }
        RibbonLargeButton(Icons.Default.Delete, "Delete") { vm.deleteBlock(img.id) }
    }
}

@Composable
fun ShapeContextualRibbonGroups(
    shape: ShapeBlock?,
    vm: WordEditorViewModel,
    onEditShapeText: (ShapeBlock) -> Unit,
    onEditChartData: (ShapeBlock) -> Unit
) {
    if (shape == null) return
    val isChart = shape.shapeType == ShapeType.CHART_BAR || shape.shapeType == ShapeType.CHART_LINE || shape.shapeType == ShapeType.CHART_PIE
    RibbonGroup(label = "Shape Styles", tabSlug = "shape_format") {
        if (isChart) {
            RibbonLargeButton(Icons.Default.BarChart, "Edit\nData") { onEditChartData(shape) }
        } else {
            RibbonLargeButton(Icons.Default.Edit, "Edit\nText") { onEditShapeText(shape) }
        }
        RibbonLargeButton(Icons.Default.FormatColorFill, "Fill Color") {
            vm.updateShapeBlock(shape.id) {
                val next = when (it.fillColorHex) {
                    0xFFD9E1F2 -> 0xFFE2EFDA
                    0xFFE2EFDA -> 0xFFFCE4D6
                    else -> 0xFFD9E1F2
                }
                it.copy(fillColorHex = next)
            }
        }
        RibbonLargeButton(Icons.Default.RotateRight, "Rotate 45°") { vm.updateShapeBlock(shape.id) { it.copy(rotationDeg = (it.rotationDeg + 45f) % 360f) } }
        RibbonLargeButton(Icons.Default.Lock, if (shape.locked) "Unlock" else "Lock", shape.locked) { vm.updateShapeBlock(shape.id) { it.copy(locked = !it.locked) } }
        RibbonLargeButton(Icons.Default.Delete, "Delete") { vm.deleteBlock(shape.id) }
    }
}

@Composable
fun EquationContextualRibbonGroups(
    eq: EquationBlock?,
    vm: WordEditorViewModel,
    onOpenEquationEditor: (EquationBlock?) -> Unit
) {
    if (eq == null) return
    RibbonGroup(label = "Equation Tools", tabSlug = "equation") {
        RibbonLargeButton(Icons.Default.Edit, "Edit\nLaTeX") { onOpenEquationEditor(eq) }
        RibbonLargeButton(Icons.Default.TextIncrease, "Size +") { vm.updateEquation(eq.id, eq.latex, fontSizePt = (eq.fontSizePt + 2f).coerceAtMost(32f)) }
        RibbonLargeButton(Icons.Default.TextDecrease, "Size -") { vm.updateEquation(eq.id, eq.latex, fontSizePt = (eq.fontSizePt - 2f).coerceAtLeast(10f)) }
        RibbonLargeButton(Icons.Default.CenterFocusStrong, if (eq.displayMode) "Display" else "Inline", eq.displayMode) {
            vm.updateEquation(eq.id, eq.latex, displayMode = !eq.displayMode)
        }
        RibbonLargeButton(Icons.Default.Delete, "Delete") { vm.deleteBlock(eq.id) }
    }
}
