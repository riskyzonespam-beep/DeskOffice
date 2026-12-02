package com.example.deskoffice.ui.word

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.FormatAlignLeft
import androidx.compose.material.icons.automirrored.filled.FormatAlignRight
import androidx.compose.material.icons.automirrored.filled.FormatIndentDecrease
import androidx.compose.material.icons.automirrored.filled.FormatIndentIncrease
import androidx.compose.material.icons.automirrored.filled.FormatListBulleted
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.deskoffice.engine.fonts.FontManager
import com.example.deskoffice.engine.fonts.OfficeFontDescriptor
import com.example.deskoffice.model.*
import com.example.deskoffice.ui.viewmodel.WordEditorViewModel
import com.example.ui.theme.WordBluePrimary
import com.example.ui.theme.WordBlueTint

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun HomeRibbonGroups(
    doc: OfficeDocument,
    para: ParagraphBlock?,
    vm: WordEditorViewModel,
    showFormattingMarks: Boolean,
    onOpenFontPicker: () -> Unit,
    onOpenClipboardHistory: () -> Unit,
    onOpenFindOnly: () -> Unit,
    onOpenFindReplace: () -> Unit,
    onOpenStyleGallery: () -> Unit,
    onOpenPasteSpecial: () -> Unit = {},
    allFonts: List<OfficeFontDescriptor> = emptyList(),
    fontManager: FontManager? = null,
    onOpenFontDialog: () -> Unit = onOpenFontPicker,
    onOpenParagraphDialog: () -> Unit = {},
    onOpenMoreFontColor: () -> Unit = {},
    onOpenMoreUnderlineColor: () -> Unit = {},
    onImportCustomFont: () -> Unit = onOpenFontPicker,
    onOpenBengaliConvertDialog: () -> Unit = {}
) {
    val fmtState by vm.selectionFormatState.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val fpStyle by vm.formatPainterStyle.collectAsStateWithLifecycle()
    val fpLocked by vm.formatPainterPersistent.collectAsStateWithLifecycle()
    val hasTextSelection by vm.hasTextSelection.collectAsStateWithLifecycle()
    val canPaste by vm.canPaste.collectAsStateWithLifecycle()
    val copiedFormatStyle by vm.copiedFormatStyle.collectAsStateWithLifecycle()

    LaunchedEffect(Unit) {
        vm.refreshClipboardAvailability(context)
    }

    // --- 1. FONT GROUP ---
    val resolvedFonts = remember(allFonts, fontManager) {
        allFonts.ifEmpty { fontManager?.builtInFonts.orEmpty() }
    }
    val hasPara = para != null || doc.blocks.any { it is ParagraphBlock }
    val hasParaText = para?.plainText()?.isNotEmpty() == true ||
        doc.blocks.filterIsInstance<ParagraphBlock>().any { it.plainText().isNotEmpty() }
    FontRibbonGroup(
        doc = doc,
        fmtState = fmtState,
        vm = vm,
        allFonts = resolvedFonts,
        fontManager = fontManager,
        onOpenFontDialog = onOpenFontDialog,
        onOpenMoreFontColor = onOpenMoreFontColor,
        onOpenMoreUnderlineColor = onOpenMoreUnderlineColor,
        onImportCustomFont = onImportCustomFont,
        groupTestTag = "group_home_font",
        hasPara = hasPara,
        hasParaText = hasParaText,
        onOpenBengaliConvertDialog = onOpenBengaliConvertDialog
    )

    // --- 2. PARAGRAPH GROUP ---
    var showBulletMenu by remember { mutableStateOf(false) }
    var showNumberMenu by remember { mutableStateOf(false) }
    var showSortMenu by remember { mutableStateOf(false) }
    var showSpacingMenu by remember { mutableStateOf(false) }
    var showShadingMenu by remember { mutableStateOf(false) }
    var showBordersMenu by remember { mutableStateOf(false) }

    RibbonGroup(
        label = "Paragraph",
        tabSlug = "home",
        onLauncherClick = onOpenParagraphDialog,
        launcherTestTag = "btn_paragraph_launcher",
        launcherContentDesc = "Open Paragraph Settings"
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
            Row(horizontalArrangement = Arrangement.spacedBy(2.dp)) {
                Box {
                    RibbonIconToggle(Icons.AutoMirrored.Filled.FormatListBulleted, "Bullets", fmtState.listType == ListType.BULLET, "btn_bullets") {
                        showBulletMenu = true
                    }
                    DropdownMenu(expanded = showBulletMenu, onDismissRequest = { showBulletMenu = false }) {
                        listOf("•" to "Solid Disc (•)", "◦" to "Hollow Circle (◦)", "▪" to "Square (▪)", "✓" to "Checkmark (✓)", "➢" to "Arrow (➢)").forEach { (sym, title) ->
                            DropdownMenuItem(
                                text = { Text(title) },
                                onClick = { showBulletMenu = false; vm.setBulletStyle(sym) }
                            )
                        }
                        HorizontalDivider()
                        DropdownMenuItem(
                            text = { Text("None") },
                            onClick = { showBulletMenu = false; vm.transformCurrentParagraph { it.copy(listType = ListType.NONE) } }
                        )
                    }
                }
                Box {
                    RibbonIconToggle(Icons.Default.FormatListNumbered, "Numbering", fmtState.listType == ListType.NUMBERED, "btn_numbering") {
                        showNumberMenu = true
                    }
                    DropdownMenu(expanded = showNumberMenu, onDismissRequest = { showNumberMenu = false }) {
                        listOf("1" to "1, 2, 3...", "a" to "a, b, c...", "I" to "I, II, III...", "bn" to "১, ২, ৩... (বাংলা)").forEach { (st, title) ->
                            DropdownMenuItem(
                                text = { Text(title) },
                                onClick = { showNumberMenu = false; vm.setNumberingStyle(st) }
                            )
                        }
                        HorizontalDivider()
                        DropdownMenuItem(
                            text = { Text("None") },
                            onClick = { showNumberMenu = false; vm.transformCurrentParagraph { it.copy(listType = ListType.NONE) } }
                        )
                    }
                }
                RibbonIconToggle(Icons.Default.FormatListNumberedRtl, "Multilevel List", fmtState.listType == ListType.MULTILEVEL, "btn_multilevel_list") {
                    vm.toggleMultilevelList()
                }
                RibbonIconToggle(Icons.AutoMirrored.Filled.FormatIndentDecrease, "Decrease Indent", false, "btn_indent_dec") {
                    vm.decreaseIndent()
                }
                RibbonIconToggle(Icons.AutoMirrored.Filled.FormatIndentIncrease, "Increase Indent", false, "btn_indent_inc") {
                    vm.increaseIndent()
                }
                Box {
                    RibbonIconToggle(Icons.Default.SortByAlpha, "Sort Paragraphs", false, "btn_sort_para") {
                        showSortMenu = true
                    }
                    DropdownMenu(expanded = showSortMenu, onDismissRequest = { showSortMenu = false }) {
                        DropdownMenuItem(text = { Text("Sort Ascending (A → Z)") }, onClick = { showSortMenu = false; vm.sortParagraphs(true) })
                        DropdownMenuItem(text = { Text("Sort Descending (Z → A)") }, onClick = { showSortMenu = false; vm.sortParagraphs(false) })
                    }
                }
                RibbonIconToggle(Icons.Default.Subject, "Show/Hide ¶", showFormattingMarks, "btn_show_marks") {
                    vm.toggleFormattingMarks()
                }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(2.dp)) {
                RibbonIconToggle(Icons.AutoMirrored.Filled.FormatAlignLeft, "Align Left", fmtState.alignment == TextAlignMode.LEFT, "btn_align_left") {
                    vm.transformCurrentParagraph { it.copy(alignment = TextAlignMode.LEFT) }
                }
                RibbonIconToggle(Icons.Default.FormatAlignCenter, "Center", fmtState.alignment == TextAlignMode.CENTER, "btn_align_center") {
                    vm.transformCurrentParagraph { it.copy(alignment = TextAlignMode.CENTER) }
                }
                RibbonIconToggle(Icons.AutoMirrored.Filled.FormatAlignRight, "Align Right", fmtState.alignment == TextAlignMode.RIGHT, "btn_align_right") {
                    vm.transformCurrentParagraph { it.copy(alignment = TextAlignMode.RIGHT) }
                }
                RibbonIconToggle(Icons.Default.FormatAlignJustify, "Justify", fmtState.alignment == TextAlignMode.JUSTIFY, "btn_align_justify") {
                    vm.transformCurrentParagraph { it.copy(alignment = TextAlignMode.JUSTIFY) }
                }
                Box {
                    RibbonIconToggle(Icons.Default.FormatLineSpacing, "Line & Paragraph Spacing", (fmtState.lineSpacing ?: 1.15f) > 1.3f, "btn_line_spacing") {
                        showSpacingMenu = true
                    }
                    DropdownMenu(expanded = showSpacingMenu, onDismissRequest = { showSpacingMenu = false }) {
                        listOf(1.0f, 1.15f, 1.5f, 2.0f, 2.5f, 3.0f).forEach { spVal ->
                            DropdownMenuItem(
                                text = { Text("Line Spacing $spVal", fontWeight = if (fmtState.lineSpacing == spVal) FontWeight.Bold else FontWeight.Normal) },
                                onClick = { showSpacingMenu = false; vm.transformCurrentParagraph { it.copy(lineSpacing = spVal) } }
                            )
                        }
                        HorizontalDivider()
                        DropdownMenuItem(
                            text = { Text(if ((fmtState.spaceBeforePt ?: 0f) > 0f) "Remove Space Before Paragraph" else "Add Space Before Paragraph") },
                            onClick = { showSpacingMenu = false; vm.transformCurrentParagraph { it.copy(spaceBeforePt = if (it.spaceBeforePt > 0f) 0f else 10f) } }
                        )
                        DropdownMenuItem(
                            text = { Text(if ((fmtState.spaceAfterPt ?: 8f) > 0f) "Remove Space After Paragraph" else "Add Space After Paragraph") },
                            onClick = { showSpacingMenu = false; vm.transformCurrentParagraph { it.copy(spaceAfterPt = if (it.spaceAfterPt > 0f) 0f else 10f) } }
                        )
                    }
                }
                Box {
                    RibbonIconToggle(Icons.Default.FormatColorFill, "Shading", fmtState.hasShading, "btn_shading") {
                        showShadingMenu = true
                    }
                    DropdownMenu(expanded = showShadingMenu, onDismissRequest = { showShadingMenu = false }) {
                        listOf(
                            "Ice Blue" to 0xFFE8F1FBL,
                            "Soft Cream" to 0xFFFFF4CEL,
                            "Mint" to 0xFFE2EFDAL,
                            "Soft Rose" to 0xFFFCE4E2L,
                            "Lavender" to 0xFFF2E8FFL,
                            "Light Gray" to 0xFFF3F2F1L
                        ).forEach { (name, hex) ->
                            DropdownMenuItem(
                                text = { Text(name) },
                                leadingIcon = { ColorSwatchDot(hex) },
                                onClick = { showShadingMenu = false; vm.transformCurrentParagraph { it.copy(shadingColorHex = hex) } }
                            )
                        }
                        HorizontalDivider()
                        DropdownMenuItem(
                            text = { Text("No Shading") },
                            onClick = { showShadingMenu = false; vm.transformCurrentParagraph { it.copy(shadingColorHex = null) } }
                        )
                    }
                }
                Box {
                    RibbonIconToggle(Icons.Default.BorderAll, "Borders", fmtState.hasBorders, "btn_borders") {
                        showBordersMenu = true
                    }
                    DropdownMenu(expanded = showBordersMenu, onDismissRequest = { showBordersMenu = false }) {
                        listOf("Bottom", "Top", "Left", "Right", "Outside", "All", "None").forEach { mode ->
                            DropdownMenuItem(
                                text = { Text(if (mode == "None") "No Border" else "$mode Border") },
                                onClick = { showBordersMenu = false; vm.applyParagraphBorder(mode) }
                            )
                        }
                    }
                }
            }
        }
    }

    // --- 3. EDITING GROUP ---
    var showSelectMenu by remember { mutableStateOf(false) }
    RibbonGroup(label = "Editing", tabSlug = "home") {
        RibbonLargeButton(Icons.Default.Search, "Find", testTag = "btn_find_only") { onOpenFindOnly() }
        RibbonLargeButton(Icons.Default.FindReplace, "Replace", testTag = "btn_find_replace") { onOpenFindReplace() }
        Column {
            Box {
                RibbonSmallButton(Icons.Default.SelectAll, "Select ▾", testTag = "btn_select_menu") { showSelectMenu = true }
                DropdownMenu(expanded = showSelectMenu, onDismissRequest = { showSelectMenu = false }) {
                    DropdownMenuItem(
                        text = { Text("Select All") },
                        onClick = { showSelectMenu = false; vm.selectAll() }
                    )
                    DropdownMenuItem(
                        text = { Text("Select & Copy All Document Text") },
                        onClick = {
                            showSelectMenu = false
                            vm.copyAllText()
                        }
                    )
                    DropdownMenuItem(
                        text = { Text("Select Text with Similar Formatting") },
                        onClick = { showSelectMenu = false; vm.selectSimilarFormatting() }
                    )
                }
            }
            RibbonSmallButton(Icons.Default.Toc, "Nav Pane") { vm.toggleNavigationPane() }
        }
    }

    // --- 4. CLIPBOARD GROUP ---
    var showPasteMenu by remember { mutableStateOf(false) }
    RibbonGroup(
        label = "Clipboard",
        tabSlug = "home",
        onLauncherClick = {
            vm.refreshClipboardAvailability(context)
            onOpenClipboardHistory()
        },
        launcherTestTag = "btn_clipboard_launcher",
        launcherContentDesc = "Open Office Clipboard pane"
    ) {
        // Word-style Split Paste Button (top tap = Keep Source Formatting, bottom arrow = menu)
        Box {
            Column(
                modifier = Modifier
                    .widthIn(min = 52.dp)
                    .height(70.dp)
                    .clip(RoundedCornerShape(4.dp)),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Column(
                    modifier = Modifier
                        .testTag("btn_paste")
                        .weight(1f)
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(topStart = 4.dp, topEnd = 4.dp))
                        .alpha(if (canPaste) 1f else 0.38f)
                        .clickable(enabled = canPaste) {
                            vm.pasteFromSystemClipboard(PasteMode.KEEP_SOURCE, context)
                        }
                        .padding(horizontal = 6.dp, vertical = 3.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Center
                ) {
                    Icon(
                        imageVector = Icons.Default.ContentPaste,
                        contentDescription = "Paste",
                        tint = MaterialTheme.colorScheme.onSurface,
                        modifier = Modifier.size(21.dp)
                    )
                    Text(
                        text = "Paste",
                        fontSize = 10.sp,
                        lineHeight = 11.sp,
                        maxLines = 1,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                }
                Box(
                    modifier = Modifier
                        .testTag("btn_paste_arrow")
                        .fillMaxWidth()
                        .height(18.dp)
                        .clip(RoundedCornerShape(bottomStart = 4.dp, bottomEnd = 4.dp))
                        .clickable {
                            vm.refreshClipboardAvailability(context)
                            showPasteMenu = true
                        }
                        .semantics { contentDescription = "Paste options" },
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = "▾",
                        fontSize = 10.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
            DropdownMenu(expanded = showPasteMenu, onDismissRequest = { showPasteMenu = false }) {
                DropdownMenuItem(
                    text = { Text("Keep Source Formatting") },
                    leadingIcon = { Icon(Icons.Default.ContentPaste, null) },
                    enabled = canPaste,
                    modifier = Modifier.testTag("paste_option_keep_source"),
                    onClick = {
                        showPasteMenu = false
                        vm.pasteFromSystemClipboard(PasteMode.KEEP_SOURCE, context)
                    }
                )
                DropdownMenuItem(
                    text = { Text("Merge Formatting") },
                    leadingIcon = { Icon(Icons.Default.FormatShapes, null) },
                    enabled = canPaste,
                    modifier = Modifier.testTag("paste_option_merge"),
                    onClick = {
                        showPasteMenu = false
                        vm.pasteFromSystemClipboard(PasteMode.MERGE_FORMATTING, context)
                    }
                )
                DropdownMenuItem(
                    text = { Text("Keep Text Only") },
                    leadingIcon = { Icon(Icons.Default.TextFields, null) },
                    enabled = canPaste,
                    modifier = Modifier.testTag("paste_option_text_only"),
                    onClick = {
                        showPasteMenu = false
                        vm.pasteFromSystemClipboard(PasteMode.KEEP_TEXT_ONLY, context)
                    }
                )
                HorizontalDivider()
                DropdownMenuItem(
                    text = { Text("Paste Special...") },
                    leadingIcon = { Icon(Icons.Default.ContentPasteGo, null) },
                    modifier = Modifier.testTag("paste_option_special"),
                    onClick = {
                        showPasteMenu = false
                        vm.refreshClipboardAvailability(context)
                        onOpenPasteSpecial()
                    }
                )
                DropdownMenuItem(
                    text = { Text("Clipboard History...") },
                    leadingIcon = { Icon(Icons.Default.History, null) },
                    modifier = Modifier.testTag("paste_option_history"),
                    onClick = {
                        showPasteMenu = false
                        onOpenClipboardHistory()
                    }
                )
            }
        }

        Column {
            RibbonSmallButton(
                icon = Icons.Default.ContentCut,
                label = "Cut",
                enabled = hasTextSelection,
                testTag = "btn_cut"
            ) {
                vm.cutSelection()
            }
            RibbonSmallButton(
                icon = Icons.Default.ContentCopy,
                label = "Copy",
                enabled = hasTextSelection,
                testTag = "btn_copy"
            ) {
                vm.copySelection()
            }
        }

        val fpActive = fpStyle != null
        Column(
            modifier = Modifier
                .testTag("btn_format_painter")
                .widthIn(min = 52.dp)
                .height(70.dp)
                .clip(RoundedCornerShape(4.dp))
                .background(
                    when {
                        fpLocked -> WordBluePrimary.copy(alpha = 0.18f)
                        fpActive -> WordBlueTint
                        else -> Color.Transparent
                    }
                )
                .border(
                    width = if (fpActive) 1.dp else 0.dp,
                    color = if (fpActive) WordBluePrimary else Color.Transparent,
                    shape = RoundedCornerShape(4.dp)
                )
                .combinedClickable(
                    onClick = {
                        if (fpActive) vm.clearFormatPainter() else vm.captureFormatPainter(persistent = false)
                    },
                    onDoubleClick = {
                        vm.captureFormatPainter(persistent = true)
                    }
                )
                .padding(horizontal = 6.dp, vertical = 4.dp)
                .semantics {
                    contentDescription = when {
                        fpLocked -> "Format Painter locked"
                        fpActive -> "Format Painter active"
                        else -> "Format Painter"
                    }
                },
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center
        ) {
            Icon(
                imageVector = if (fpLocked) Icons.Default.Lock else Icons.Default.FormatPaint,
                contentDescription = null,
                tint = if (fpActive) WordBluePrimary else MaterialTheme.colorScheme.onSurface,
                modifier = Modifier.size(21.dp)
            )
            Spacer(modifier = Modifier.height(3.dp))
            Text(
                text = when {
                    fpLocked -> "Locked"
                    fpActive -> "Active"
                    else -> "Format\nPainter"
                },
                fontSize = 10.sp,
                lineHeight = 11.sp,
                maxLines = 2,
                color = if (fpActive) WordBluePrimary else MaterialTheme.colorScheme.onSurface
            )
        }

        Column {
            RibbonSmallButton(
                icon = Icons.Default.CopyAll,
                label = "Copy Fmt",
                testTag = "btn_copy_format"
            ) {
                vm.copyFormat()
            }
            RibbonSmallButton(
                icon = Icons.Default.FormatColorReset,
                label = "Paste Fmt",
                enabled = copiedFormatStyle != null,
                testTag = "btn_paste_format"
            ) {
                vm.pasteFormat()
            }
        }
    }
}

@Composable
private fun ColorSwatchDot(hex: Long) {
    Box(
        modifier = Modifier
            .size(16.dp)
            .clip(CircleShape)
            .background(Color(hex))
            .border(0.8.dp, Color.Gray, CircleShape)
    )
}
