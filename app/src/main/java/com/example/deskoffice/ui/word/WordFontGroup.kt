package com.example.deskoffice.ui.word

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.disabled
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Popup
import androidx.compose.ui.window.PopupProperties
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.deskoffice.engine.editor.WordFontSizeSteps
import com.example.deskoffice.engine.fonts.FontManager
import com.example.deskoffice.engine.fonts.OfficeFontDescriptor
import com.example.deskoffice.model.OfficeDocument
import com.example.deskoffice.model.SelectionFormatState
import com.example.deskoffice.model.TextEffect
import com.example.deskoffice.model.UnderlineStyle
import com.example.deskoffice.ui.viewmodel.WordEditorViewModel
import com.example.ui.theme.WordBluePrimary
import com.example.ui.theme.WordBlueTint
import kotlinx.coroutines.delay

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun TooltipRibbonIconButton(
    tooltip: String,
    contentDesc: String,
    selected: Boolean,
    enabled: Boolean,
    testTag: String,
    modifier: Modifier = Modifier,
    aliasTestTag: String = "",
    onClick: () -> Unit,
    content: @Composable BoxScope.() -> Unit
) {
    var showTooltip by remember { mutableStateOf(false) }
    LaunchedEffect(showTooltip) {
        if (showTooltip) {
            delay(1800)
            showTooltip = false
        }
    }

    Box(
        modifier = Modifier
            .then(if (aliasTestTag.isNotEmpty()) Modifier.testTag(aliasTestTag) else Modifier)
            .clickable(enabled = enabled, onClick = onClick)
            .semantics {
                contentDescription = contentDesc
                if (!enabled) disabled()
            }
    ) {
        Box(
            modifier = modifier
                .testTag(testTag)
                .size(30.dp)
                .clip(RoundedCornerShape(4.dp))
                .background(if (selected) WordBlueTint else Color.Transparent)
                .border(
                    width = if (selected) 1.dp else 0.dp,
                    color = if (selected) WordBluePrimary else Color.Transparent,
                    shape = RoundedCornerShape(4.dp)
                )
                .alpha(if (enabled) 1f else 0.38f)
                .combinedClickable(
                    enabled = enabled,
                    onClick = onClick,
                    onLongClick = { showTooltip = true }
                )
                .semantics {
                    contentDescription = contentDesc
                    if (!enabled) disabled()
                },
            contentAlignment = Alignment.Center,
            content = content
        )
        if (showTooltip) {
            Popup(
                alignment = Alignment.TopCenter,
                offset = IntOffset(0, -58),
                onDismissRequest = { showTooltip = false }
            ) {
                Surface(
                    color = Color(0xFF252423),
                    shape = RoundedCornerShape(4.dp),
                    shadowElevation = 4.dp,
                    modifier = Modifier.testTag("tooltip_$testTag")
                ) {
                    Text(
                        text = tooltip,
                        color = Color.White,
                        fontSize = 10.sp,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                    )
                }
            }
        }
    }
}

@Composable
fun TooltipRibbonVectorToggle(
    icon: ImageVector,
    tooltip: String,
    contentDesc: String,
    selected: Boolean,
    enabled: Boolean,
    testTag: String,
    aliasTestTag: String = "",
    onClick: () -> Unit
) {
    TooltipRibbonIconButton(
        tooltip = tooltip,
        contentDesc = contentDesc,
        selected = selected,
        enabled = enabled,
        testTag = testTag,
        aliasTestTag = aliasTestTag,
        onClick = onClick
    ) {
        Icon(
            imageVector = icon,
            contentDescription = contentDesc,
            tint = if (selected) WordBluePrimary else MaterialTheme.colorScheme.onSurface,
            modifier = Modifier.size(17.dp)
        )
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun FontRibbonGroup(
    doc: OfficeDocument,
    fmtState: SelectionFormatState,
    vm: WordEditorViewModel,
    allFonts: List<OfficeFontDescriptor>,
    fontManager: FontManager?,
    onOpenFontDialog: () -> Unit,
    onOpenMoreFontColor: () -> Unit,
    onOpenMoreUnderlineColor: () -> Unit,
    onImportCustomFont: () -> Unit,
    groupTestTag: String = "group_home_font",
    hasPara: Boolean = doc.blocks.any { it is com.example.deskoffice.model.ParagraphBlock },
    hasParaText: Boolean = doc.blocks.filterIsInstance<com.example.deskoffice.model.ParagraphBlock>().any { it.plainText().isNotEmpty() },
    onOpenBengaliConvertDialog: () -> Unit = {}
) {
    val isEditable = !doc.isReadOnly && hasPara
    val canGrow = isEditable && (fmtState.fontSizePt == null || fmtState.fontSizePt < 1638f)
    val canShrink = isEditable && (fmtState.fontSizePt == null || fmtState.fontSizePt > 1f)
    val canChangeCase = isEditable && hasParaText
    val lastFontColorHex by vm.lastFontColorHex.collectAsStateWithLifecycle()
    val lastHighlightHex by vm.lastHighlightHex.collectAsStateWithLifecycle()
    val recentColors by vm.recentFontColors.collectAsStateWithLifecycle()
    val highlightPainterMode by vm.highlightPainterMode.collectAsStateWithLifecycle()

    var showFontMenu by remember { mutableStateOf(false) }
    var showSizeMenu by remember { mutableStateOf(false) }
    var showCaseMenu by remember { mutableStateOf(false) }
    var showUnderlineMenu by remember { mutableStateOf(false) }
    var showUnderlineColorSubmenu by remember { mutableStateOf(false) }
    var showTextEffectMenu by remember { mutableStateOf(false) }
    var showHighlightMenu by remember { mutableStateOf(false) }
    var showFontColorMenu by remember { mutableStateOf(false) }
    var showBnFontMenu by remember { mutableStateOf(false) }

    val bengaliFonts = remember(allFonts) { allFonts.filter { it.supportsBengali } }
    val currentIsBengaliFont = fmtState.fontFamily != null &&
        bengaliFonts.any { it.displayName.equals(fmtState.fontFamily, ignoreCase = true) }

    var fontComboText by remember(fmtState.fontFamily) { mutableStateOf(fmtState.fontFamily ?: "") }
    var isFontEditing by remember { mutableStateOf(false) }

    var sizeComboText by remember(fmtState.fontSizePt) {
        mutableStateOf(fmtState.fontSizePt?.let { WordFontSizeSteps.format(it) } ?: "")
    }
    var isSizeEditing by remember { mutableStateOf(false) }

    fun commitFontCombo() {
        val trimmed = fontComboText.trim()
        if (trimmed.isNotEmpty() && trimmed != fmtState.fontFamily) {
            val exactOrFirst = allFonts.firstOrNull { it.displayName.equals(trimmed, ignoreCase = true) }?.displayName
                ?: allFonts.firstOrNull { it.displayName.contains(trimmed, ignoreCase = true) }?.displayName
                ?: trimmed
            fontComboText = exactOrFirst
            vm.setFontFamily(exactOrFirst)
        }
        showFontMenu = false
    }

    fun commitSizeCombo() {
        val parsed = sizeComboText.trim().toFloatOrNull()
        if (parsed != null) {
            val clamped = WordFontSizeSteps.clamp(parsed)
            sizeComboText = WordFontSizeSteps.format(clamped)
            vm.setFontSize(clamped)
        } else {
            sizeComboText = fmtState.fontSizePt?.let { WordFontSizeSteps.format(it) } ?: ""
        }
        showSizeMenu = false
    }

    val (themeBodyFont, themeHeadingFont) = when (doc.themeName) {
        "Academic Serif" -> "Times New Roman" to "Times New Roman"
        "Bengali Editorial" -> "SolaimanLipi" to "Hind Siliguri"
        else -> "Calibri" to "Cambria"
    }

    RibbonGroup(
        label = "Font",
        tabSlug = "home",
        groupTestTag = groupTestTag,
        onLauncherClick = onOpenFontDialog,
        launcherEnabled = isEditable,
        launcherTestTag = "btn_font_launcher",
        launcherAliasTestTag = "home_font_launcher",
        launcherContentDesc = "Open Font Dialog (Ctrl+D)"
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                // ROW 1: Font Family Combo, Font Size Combo, Grow, Shrink, Change Case, Clear Formatting
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(3.dp)
                ) {
                    // Font Family Editable Type-Ahead Combo
                    Box(modifier = Modifier.testTag("home_font_family")) {
                    Row(
                        modifier = Modifier
                            .testTag("btn_font_family")
                            .width(120.dp)
                            .height(28.dp)
                            .clip(RoundedCornerShape(4.dp))
                            .background(MaterialTheme.colorScheme.surface)
                            .border(1.dp, MaterialTheme.colorScheme.outline, RoundedCornerShape(4.dp))
                            .alpha(if (isEditable) 1f else 0.38f)
                            .padding(start = 6.dp, end = 2.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        BasicTextField(
                            value = fontComboText,
                            onValueChange = { next ->
                                fontComboText = next
                                isFontEditing = true
                                showFontMenu = true
                            },
                            enabled = isEditable,
                            singleLine = true,
                            textStyle = TextStyle(
                                fontSize = 11.sp,
                                color = MaterialTheme.colorScheme.onSurface
                            ),
                            cursorBrush = SolidColor(WordBluePrimary),
                            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
                            keyboardActions = KeyboardActions(onDone = { commitFontCombo() }),
                            modifier = Modifier
                                .weight(1f)
                                .testTag("input_font_family")
                                .onFocusChanged { fs ->
                                    if (!fs.isFocused && isFontEditing) {
                                        isFontEditing = false
                                        commitFontCombo()
                                    }
                                }
                                .onPreviewKeyEvent { ev ->
                                    if (ev.type == KeyEventType.KeyDown && (ev.key == Key.Enter || ev.key == Key.NumPadEnter)) {
                                        isFontEditing = false
                                        commitFontCombo()
                                        true
                                    } else false
                                }
                        )
                        Box(
                            modifier = Modifier
                                .testTag("btn_font_family_arrow")
                                .size(20.dp, 26.dp)
                                .clickable(enabled = isEditable) {
                                    isFontEditing = false
                                    showFontMenu = !showFontMenu
                                }
                                .semantics { contentDescription = "Font family dropdown" },
                            contentAlignment = Alignment.Center
                        ) {
                            Text("▾", fontSize = 9.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }

                    DropdownMenu(
                        expanded = showFontMenu && isEditable,
                        onDismissRequest = {
                            isFontEditing = false
                            showFontMenu = false
                        },
                        properties = PopupProperties(focusable = false),
                        modifier = Modifier
                            .width(236.dp)
                            .heightIn(max = 360.dp)
                            .testTag("menu_font_family")
                    ) {
                        val filterQuery = if (isFontEditing) fontComboText else ""
                        val sections = fontManager?.buildFontSections(
                            fonts = allFonts,
                            query = filterQuery,
                            themeBodyFont = themeBodyFont,
                            themeHeadingFont = themeHeadingFont
                        )

                        if (sections != null) {
                            if (sections.themeFonts.isNotEmpty()) {
                                FontSectionHeader("Theme Fonts")
                                sections.themeFonts.forEach { fd ->
                                    FontDropdownEntry(fd, fmtState.fontFamily, fontManager, allFonts) {
                                        showFontMenu = false
                                        isFontEditing = false
                                        fontComboText = fd.displayName
                                        vm.setFontFamily(fd.displayName)
                                    }
                                }
                            }
                            if (sections.recentFonts.isNotEmpty()) {
                                HorizontalDivider()
                                FontSectionHeader("Recently Used")
                                sections.recentFonts.forEach { fd ->
                                    FontDropdownEntry(fd, fmtState.fontFamily, fontManager, allFonts) {
                                        showFontMenu = false
                                        isFontEditing = false
                                        fontComboText = fd.displayName
                                        vm.setFontFamily(fd.displayName)
                                    }
                                }
                            }
                            if (sections.bengaliFonts.isNotEmpty()) {
                                HorizontalDivider()
                                FontSectionHeader("Bengali Fonts")
                                sections.bengaliFonts.forEach { fd ->
                                    FontDropdownEntry(fd, fmtState.fontFamily, fontManager, allFonts) {
                                        showFontMenu = false
                                        isFontEditing = false
                                        fontComboText = fd.displayName
                                        vm.setFontFamily(fd.displayName)
                                    }
                                }
                            }
                            HorizontalDivider()
                            FontSectionHeader("All Fonts (${sections.allFonts.size})")
                            sections.allFonts.forEach { fd ->
                                FontDropdownEntry(fd, fmtState.fontFamily, fontManager, allFonts) {
                                    showFontMenu = false
                                    isFontEditing = false
                                    fontComboText = fd.displayName
                                    vm.setFontFamily(fd.displayName)
                                }
                            }
                        } else {
                            allFonts.forEach { fd ->
                                DropdownMenuItem(
                                    text = { Text(fd.displayName, fontSize = 13.sp) },
                                    onClick = {
                                        showFontMenu = false
                                        fontComboText = fd.displayName
                                        vm.setFontFamily(fd.displayName)
                                    }
                                )
                            }
                        }
                        HorizontalDivider()
                        DropdownMenuItem(
                            text = { Text("+ Import Custom Font...", color = WordBluePrimary, fontWeight = FontWeight.Medium) },
                            modifier = Modifier.testTag("menu_import_custom_font"),
                            onClick = {
                                showFontMenu = false
                                onImportCustomFont()
                            }
                        )
                    }
                }

                // Font Size Editable Combo (1..1638 pt, decimals allowed)
                Box(modifier = Modifier.testTag("home_font_size")) {
                    Row(
                        modifier = Modifier
                            .testTag("btn_font_size")
                            .width(56.dp)
                            .height(28.dp)
                            .clip(RoundedCornerShape(4.dp))
                            .background(MaterialTheme.colorScheme.surface)
                            .border(1.dp, MaterialTheme.colorScheme.outline, RoundedCornerShape(4.dp))
                            .alpha(if (isEditable) 1f else 0.38f)
                            .padding(start = 5.dp, end = 2.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        BasicTextField(
                            value = sizeComboText,
                            onValueChange = { raw ->
                                isSizeEditing = true
                                sizeComboText = raw
                            },
                            enabled = isEditable,
                            singleLine = true,
                            textStyle = TextStyle(
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Medium,
                                color = MaterialTheme.colorScheme.onSurface
                            ),
                            cursorBrush = SolidColor(WordBluePrimary),
                            keyboardOptions = KeyboardOptions(
                                keyboardType = KeyboardType.Decimal,
                                imeAction = ImeAction.Done
                            ),
                            keyboardActions = KeyboardActions(onDone = {
                                isSizeEditing = false
                                commitSizeCombo()
                            }),
                            modifier = Modifier
                                .weight(1f)
                                .testTag("input_font_size")
                                .onFocusChanged { fs ->
                                    if (!fs.isFocused && isSizeEditing) {
                                        isSizeEditing = false
                                        commitSizeCombo()
                                    }
                                }
                                .onPreviewKeyEvent { ev ->
                                    if (ev.type == KeyEventType.KeyDown && (ev.key == Key.Enter || ev.key == Key.NumPadEnter)) {
                                        isSizeEditing = false
                                        commitSizeCombo()
                                        true
                                    } else false
                                }
                        )
                        Box(
                            modifier = Modifier
                                .testTag("btn_font_size_arrow")
                                .size(16.dp, 26.dp)
                                .clickable(enabled = isEditable) { showSizeMenu = !showSizeMenu }
                                .semantics { contentDescription = "Font size dropdown" },
                            contentAlignment = Alignment.Center
                        ) {
                            Text("▾", fontSize = 9.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }

                    DropdownMenu(
                        expanded = showSizeMenu && isEditable,
                        onDismissRequest = { showSizeMenu = false },
                        modifier = Modifier.heightIn(max = 320.dp)
                    ) {
                        WordFontSizeSteps.DROPDOWN_SIZES.forEach { sz ->
                            val label = WordFontSizeSteps.format(sz)
                            val isSel = fmtState.fontSizePt != null && kotlin.math.abs(fmtState.fontSizePt - sz) < 0.05f
                            DropdownMenuItem(
                                text = {
                                    Text(
                                        "$label pt",
                                        fontWeight = if (isSel) FontWeight.Bold else FontWeight.Normal,
                                        color = if (isSel) WordBluePrimary else MaterialTheme.colorScheme.onSurface
                                    )
                                },
                                modifier = Modifier.testTag("font_size_opt_$label"),
                                onClick = {
                                    showSizeMenu = false
                                    sizeComboText = label
                                    vm.setFontSize(sz)
                                }
                            )
                        }
                    }
                }

                TooltipRibbonVectorToggle(
                    icon = Icons.Default.TextIncrease,
                    tooltip = "Increase Font Size (Ctrl+Shift+>)",
                    contentDesc = "Increase Font Size",
                    selected = false,
                    enabled = canGrow,
                    testTag = "btn_font_inc",
                    aliasTestTag = "home_font_grow"
                ) { vm.growFontSize() }

                TooltipRibbonVectorToggle(
                    icon = Icons.Default.TextDecrease,
                    tooltip = "Decrease Font Size (Ctrl+Shift+<)",
                    contentDesc = "Decrease Font Size",
                    selected = false,
                    enabled = canShrink,
                    testTag = "btn_font_dec",
                    aliasTestTag = "home_font_shrink"
                ) { vm.shrinkFontSize() }

                Box {
                    TooltipRibbonVectorToggle(
                        icon = Icons.Default.Abc,
                        tooltip = "Change Case (Shift+F3)",
                        contentDesc = "Change Case",
                        selected = false,
                        enabled = canChangeCase,
                        testTag = "btn_change_case",
                        aliasTestTag = "home_font_change_case"
                    ) { showCaseMenu = true }

                    DropdownMenu(expanded = showCaseMenu && canChangeCase, onDismissRequest = { showCaseMenu = false }) {
                        listOf(
                            Triple("Sentence case.", "Sentence", "case_opt_sentence"),
                            Triple("lowercase", "lower", "case_opt_lower"),
                            Triple("UPPERCASE", "UPPER", "case_opt_upper"),
                            Triple("Capitalize Each Word", "Title", "case_opt_title"),
                            Triple("tOGGLE cASE", "tOGGLE", "case_opt_toggle")
                        ).forEach { (label, mode, tag) ->
                            DropdownMenuItem(
                                text = { Text(label) },
                                modifier = Modifier.testTag(tag),
                                onClick = {
                                    showCaseMenu = false
                                    vm.changeCase(mode)
                                }
                            )
                        }
                    }
                }

                TooltipRibbonVectorToggle(
                    icon = Icons.Default.FormatClear,
                    tooltip = "Clear All Formatting (Ctrl+Space)",
                    contentDesc = "Clear All Formatting",
                    selected = false,
                    enabled = isEditable,
                    testTag = "btn_clear_format",
                    aliasTestTag = "home_font_clear_formatting"
                ) { vm.clearFormatting() }
            }

            // ROW 2: Bold, Italic, Underline Split, Strikethrough, Double Strike, Sub, Super, Effects, Highlight Split, Color Split
            Row(
                horizontalArrangement = Arrangement.spacedBy(2.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                TooltipRibbonVectorToggle(
                    icon = Icons.Default.FormatBold,
                    tooltip = "Bold (Ctrl+B)",
                    contentDesc = "Bold",
                    selected = fmtState.bold,
                    enabled = isEditable,
                    testTag = "btn_bold",
                    aliasTestTag = "home_font_bold"
                ) {
                    val target = !fmtState.bold
                    vm.applyCharFormat { it.copy(bold = target) }
                }

                TooltipRibbonVectorToggle(
                    icon = Icons.Default.FormatItalic,
                    tooltip = "Italic (Ctrl+I)",
                    contentDesc = "Italic",
                    selected = fmtState.italic,
                    enabled = isEditable,
                    testTag = "btn_italic",
                    aliasTestTag = "home_font_italic"
                ) {
                    val target = !fmtState.italic
                    vm.applyCharFormat { it.copy(italic = target) }
                }

                // Underline Split Button (main tap = toggle Single Underline, arrow = 9 styles + color)
                Box {
                    val hasAnyUnderline = fmtState.underlineStyle != null && fmtState.underlineStyle != UnderlineStyle.NONE
                    Row(
                        modifier = Modifier
                            .height(30.dp)
                            .clip(RoundedCornerShape(4.dp))
                            .background(if (hasAnyUnderline) WordBlueTint else Color.Transparent)
                            .border(
                                width = if (hasAnyUnderline) 1.dp else 0.dp,
                                color = if (hasAnyUnderline) WordBluePrimary else Color.Transparent,
                                shape = RoundedCornerShape(4.dp)
                            )
                            .alpha(if (isEditable) 1f else 0.38f),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        TooltipRibbonVectorToggle(
                            icon = Icons.Default.FormatUnderlined,
                            tooltip = "Underline (Ctrl+U)",
                            contentDesc = "Underline",
                            selected = hasAnyUnderline,
                            enabled = isEditable,
                            testTag = "btn_underline",
                            aliasTestTag = "home_font_underline"
                        ) {
                            vm.toggleSingleUnderline()
                        }
                        Box(
                            modifier = Modifier
                                .testTag("btn_underline_arrow")
                                .width(14.dp)
                                .fillMaxHeight()
                                .clickable(enabled = isEditable) {
                                    showUnderlineColorSubmenu = false
                                    showUnderlineMenu = true
                                }
                                .semantics { contentDescription = "Underline styles" },
                            contentAlignment = Alignment.Center
                        ) {
                            Text("▾", fontSize = 9.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }

                    DropdownMenu(
                        expanded = showUnderlineMenu && isEditable,
                        onDismissRequest = {
                            showUnderlineMenu = false
                            showUnderlineColorSubmenu = false
                        }
                    ) {
                        if (!showUnderlineColorSubmenu) {
                            val styles = listOf(
                                UnderlineStyle.SINGLE to "──────────────",
                                UnderlineStyle.WORDS_ONLY to "────  ────  ────",
                                UnderlineStyle.DOUBLE to "══════════════",
                                UnderlineStyle.THICK to "━━━━━━━━━━━━━━",
                                UnderlineStyle.DOTTED to "····························",
                                UnderlineStyle.DASHED to "- - - - - - - - - - -",
                                UnderlineStyle.DASH_DOT to "- · - · - · - · - · -",
                                UnderlineStyle.DOT_DOT_DASH to "- · · - · · - · · -",
                                UnderlineStyle.WAVY to "∿∿∿∿∿∿∿∿∿∿∿∿"
                            )
                            styles.forEach { (st, preview) ->
                                val isCur = fmtState.underlineStyle == st
                                DropdownMenuItem(
                                    text = {
                                        Column {
                                            Text(
                                                st.label,
                                                fontSize = 12.sp,
                                                fontWeight = if (isCur) FontWeight.Bold else FontWeight.Normal,
                                                color = if (isCur) WordBluePrimary else MaterialTheme.colorScheme.onSurface
                                            )
                                            Text(preview, fontSize = 9.sp, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1)
                                        }
                                    },
                                    modifier = Modifier.testTag("underline_opt_${st.name.lowercase()}"),
                                    onClick = {
                                        showUnderlineMenu = false
                                        vm.setUnderlineStyle(st)
                                    }
                                )
                            }
                            HorizontalDivider()
                            DropdownMenuItem(
                                text = { Text("Underline Color  ▸") },
                                trailingIcon = {
                                    Box(
                                        modifier = Modifier
                                            .size(14.dp)
                                            .background(
                                                fmtState.underlineColorHex?.let { Color(it) } ?: MaterialTheme.colorScheme.onSurface,
                                                CircleShape
                                            )
                                            .border(0.8.dp, Color.Gray, CircleShape)
                                    )
                                },
                                modifier = Modifier.testTag("underline_opt_color"),
                                onClick = { showUnderlineColorSubmenu = true }
                            )
                            DropdownMenuItem(
                                text = { Text("None") },
                                modifier = Modifier.testTag("underline_opt_none"),
                                onClick = {
                                    showUnderlineMenu = false
                                    vm.setUnderlineStyle(UnderlineStyle.NONE, null, keepExistingColor = false)
                                }
                            )
                        } else {
                            DropdownMenuItem(
                                text = { Text("◂ Back to Underline Styles", fontSize = 11.sp, fontWeight = FontWeight.Medium) },
                                onClick = { showUnderlineColorSubmenu = false }
                            )
                            HorizontalDivider()
                            FontColorPaletteContent(
                                selectedColorHex = fmtState.underlineColorHex,
                                isAutomaticSelected = fmtState.underlineColorHex == null,
                                recentColors = recentColors,
                                showAutomatic = true,
                                onSelectColor = { hex ->
                                    showUnderlineMenu = false
                                    showUnderlineColorSubmenu = false
                                    vm.setUnderlineColor(hex)
                                },
                                onOpenMoreColors = {
                                    showUnderlineMenu = false
                                    showUnderlineColorSubmenu = false
                                    onOpenMoreUnderlineColor()
                                }
                            )
                        }
                    }
                }

                TooltipRibbonVectorToggle(
                    icon = Icons.Default.StrikethroughS,
                    tooltip = "Strikethrough",
                    contentDesc = "Strikethrough",
                    selected = fmtState.strikethrough,
                    enabled = isEditable,
                    testTag = "btn_strikethrough",
                    aliasTestTag = "home_font_strikethrough"
                ) { vm.toggleSingleStrikethrough() }

                TooltipRibbonIconButton(
                    tooltip = "Double Strikethrough",
                    contentDesc = "Double Strikethrough",
                    selected = fmtState.doubleStrikethrough,
                    enabled = isEditable,
                    testTag = "btn_double_strike",
                    aliasTestTag = "home_font_double_strike",
                    onClick = { vm.toggleDoubleStrikethrough() }
                ) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Text(
                            text = "ab",
                            fontSize = 11.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = if (fmtState.doubleStrikethrough) WordBluePrimary else MaterialTheme.colorScheme.onSurface,
                            textDecoration = TextDecoration.LineThrough,
                            lineHeight = 12.sp
                        )
                        Box(
                            modifier = Modifier
                                .width(14.dp)
                                .height(1.2.dp)
                                .background(if (fmtState.doubleStrikethrough) WordBluePrimary else MaterialTheme.colorScheme.onSurface)
                        )
                    }
                }

                TooltipRibbonVectorToggle(
                    icon = Icons.Default.Subscript,
                    tooltip = "Subscript (Ctrl+=)",
                    contentDesc = "Subscript",
                    selected = fmtState.subscript,
                    enabled = isEditable,
                    testTag = "btn_subscript",
                    aliasTestTag = "home_font_subscript"
                ) {
                    val target = !fmtState.subscript
                    vm.applyCharFormat { it.copy(subscript = target, superscript = false) }
                }

                TooltipRibbonVectorToggle(
                    icon = Icons.Default.Superscript,
                    tooltip = "Superscript (Ctrl+Shift+=)",
                    contentDesc = "Superscript",
                    selected = fmtState.superscript,
                    enabled = isEditable,
                    testTag = "btn_superscript",
                    aliasTestTag = "home_font_superscript"
                ) {
                    val target = !fmtState.superscript
                    vm.applyCharFormat { it.copy(superscript = target, subscript = false) }
                }

                // Text Effects & Typography Menu
                Box {
                    val hasEffect = fmtState.textEffect != null && fmtState.textEffect != TextEffect.NONE
                    TooltipRibbonVectorToggle(
                        icon = Icons.Default.AutoAwesome,
                        tooltip = "Text Effects and Typography",
                        contentDesc = "Text Effects",
                        selected = hasEffect,
                        enabled = isEditable,
                        testTag = "btn_text_effects",
                        aliasTestTag = "home_font_text_effects"
                    ) { showTextEffectMenu = true }

                    DropdownMenu(
                        expanded = showTextEffectMenu && isEditable,
                        onDismissRequest = { showTextEffectMenu = false },
                        modifier = Modifier.heightIn(max = 360.dp)
                    ) {
                        TextEffectSectionLabel("Outline")
                        listOf(
                            Triple("Blue Accent Outline", TextEffect.OUTLINE, 0xFF185ABDL),
                            Triple("Crimson Outline", TextEffect.OUTLINE, 0xFFB30B00L),
                            Triple("Gold Outline", TextEffect.OUTLINE, 0xFFBF8F00L)
                        ).forEach { (title, eff, col) ->
                            DropdownMenuItem(
                                text = { Text(title, fontSize = 12.sp) },
                                leadingIcon = { ColorDotBadge(col) },
                                modifier = Modifier.testTag("effect_${title.lowercase().replace(' ', '_')}"),
                                onClick = {
                                    showTextEffectMenu = false
                                    vm.applyTextEffectPreset(eff, title, col)
                                }
                            )
                        }
                        HorizontalDivider()
                        TextEffectSectionLabel("Shadow")
                        listOf(
                            Triple("Offset Bottom Right", TextEffect.SHADOW, 0x66000000L),
                            Triple("Deep Drop Shadow", TextEffect.SHADOW, 0x99000000L)
                        ).forEach { (title, eff, col) ->
                            DropdownMenuItem(
                                text = { Text(title, fontSize = 12.sp) },
                                leadingIcon = { ColorDotBadge(col) },
                                modifier = Modifier.testTag("effect_${title.lowercase().replace(' ', '_')}"),
                                onClick = {
                                    showTextEffectMenu = false
                                    vm.applyTextEffectPreset(eff, title, col)
                                }
                            )
                        }
                        HorizontalDivider()
                        TextEffectSectionLabel("Reflection")
                        listOf(
                            Triple("Tight Reflection", TextEffect.REFLECTION, 0x55185ABDL),
                            Triple("Soft Reflection", TextEffect.REFLECTION, 0x44404040L)
                        ).forEach { (title, eff, col) ->
                            DropdownMenuItem(
                                text = { Text(title, fontSize = 12.sp) },
                                leadingIcon = { ColorDotBadge(col) },
                                modifier = Modifier.testTag("effect_${title.lowercase().replace(' ', '_')}"),
                                onClick = {
                                    showTextEffectMenu = false
                                    vm.applyTextEffectPreset(eff, title, col)
                                }
                            )
                        }
                        HorizontalDivider()
                        TextEffectSectionLabel("Glow")
                        listOf(
                            Triple("Blue Glow (11 pt)", TextEffect.GLOW, 0x882B7CD3L),
                            Triple("Amber Glow (11 pt)", TextEffect.GLOW, 0x88ED7D31L),
                            Triple("Emerald Glow (11 pt)", TextEffect.GLOW, 0x88107C10L)
                        ).forEach { (title, eff, col) ->
                            DropdownMenuItem(
                                text = { Text(title, fontSize = 12.sp) },
                                leadingIcon = { ColorDotBadge(col) },
                                modifier = Modifier.testTag("effect_${title.lowercase().replace(' ', '_')}"),
                                onClick = {
                                    showTextEffectMenu = false
                                    vm.applyTextEffectPreset(eff, title, col)
                                }
                            )
                        }
                        HorizontalDivider()
                        DropdownMenuItem(
                            text = { Text("Clear Text Effects", fontWeight = FontWeight.Medium) },
                            modifier = Modifier.testTag("effect_clear"),
                            onClick = {
                                showTextEffectMenu = false
                                vm.clearTextEffects()
                            }
                        )
                    }
                }

                // Highlight Color Split Button (15 Word highlight colors + No Color + Stop Highlighting)
                Box {
                    val activeBarColor = Color(fmtState.highlightHex ?: lastHighlightHex)
                    Row(
                        modifier = Modifier
                            .height(30.dp)
                            .clip(RoundedCornerShape(4.dp))
                            .background(if (fmtState.hasHighlight || highlightPainterMode) WordBlueTint else Color.Transparent)
                            .border(
                                width = if (fmtState.hasHighlight || highlightPainterMode) 1.dp else 0.dp,
                                color = if (fmtState.hasHighlight || highlightPainterMode) WordBluePrimary else Color.Transparent,
                                shape = RoundedCornerShape(4.dp)
                            )
                            .alpha(if (isEditable) 1f else 0.38f),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        TooltipRibbonIconButton(
                            tooltip = "Text Highlight Color",
                            contentDesc = "Text Highlight Color",
                            selected = fmtState.hasHighlight,
                            enabled = isEditable,
                            testTag = "btn_highlight",
                            aliasTestTag = "home_font_highlight",
                            onClick = { vm.reapplyLastHighlight() }
                        ) {
                            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                Icon(
                                    imageVector = Icons.Default.BorderColor,
                                    contentDescription = "Highlight",
                                    tint = if (fmtState.hasHighlight) WordBluePrimary else MaterialTheme.colorScheme.onSurface,
                                    modifier = Modifier.size(15.dp)
                                )
                                Box(
                                    modifier = Modifier
                                        .width(16.dp)
                                        .height(3.dp)
                                        .background(activeBarColor)
                                )
                            }
                        }
                        Box(
                            modifier = Modifier
                                .testTag("btn_highlight_arrow")
                                .width(14.dp)
                                .fillMaxHeight()
                                .clickable(enabled = isEditable) { showHighlightMenu = true }
                                .semantics { contentDescription = "Highlight colors" },
                            contentAlignment = Alignment.Center
                        ) {
                            Text("▾", fontSize = 9.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }

                    DropdownMenu(
                        expanded = showHighlightMenu && isEditable,
                        onDismissRequest = { showHighlightMenu = false }
                    ) {
                        Column(
                            modifier = Modifier
                                .width(196.dp)
                                .padding(horizontal = 8.dp, vertical = 4.dp),
                            verticalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Text("Text Highlight Color", fontSize = 10.sp, fontWeight = FontWeight.SemiBold, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            WORD_HIGHLIGHT_COLORS.chunked(5).forEach { row ->
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    row.forEach { (name, hex) ->
                                        val isSel = fmtState.highlightHex == hex
                                        Box(
                                            modifier = Modifier
                                                .size(30.dp)
                                                .testTag("highlight_color_${name.lowercase().replace(' ', '_').replace("%", "")}")
                                                .background(Color(hex), RoundedCornerShape(3.dp))
                                                .border(
                                                    width = if (isSel) 2.dp else 0.8.dp,
                                                    color = if (isSel) WordBluePrimary else Color.Gray,
                                                    shape = RoundedCornerShape(3.dp)
                                                )
                                                .clickable {
                                                    showHighlightMenu = false
                                                    vm.applyHighlightColor(hex)
                                                }
                                                .semantics { contentDescription = name }
                                        )
                                    }
                                }
                            }
                            HorizontalDivider()
                            DropdownMenuItem(
                                text = { Text("No Color") },
                                modifier = Modifier.testTag("highlight_no_color"),
                                onClick = {
                                    showHighlightMenu = false
                                    vm.applyHighlightColor(null)
                                }
                            )
                            DropdownMenuItem(
                                text = { Text("Stop Highlighting") },
                                modifier = Modifier.testTag("highlight_stop"),
                                onClick = {
                                    showHighlightMenu = false
                                    vm.stopHighlighting()
                                }
                            )
                        }
                    }
                }

                // Font Color Split Button (tap = re-apply last color, arrow = Automatic + Theme + Standard + Recent + More Colors)
                Box {
                    val activeBarColor = fmtState.colorHex?.let { Color(it) } ?: Color(lastFontColorHex)
                    Row(
                        modifier = Modifier
                            .height(30.dp)
                            .clip(RoundedCornerShape(4.dp))
                            .background(if (fmtState.hasCustomColor) WordBlueTint else Color.Transparent)
                            .border(
                                width = if (fmtState.hasCustomColor) 1.dp else 0.dp,
                                color = if (fmtState.hasCustomColor) WordBluePrimary else Color.Transparent,
                                shape = RoundedCornerShape(4.dp)
                            )
                            .alpha(if (isEditable) 1f else 0.38f),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        TooltipRibbonIconButton(
                            tooltip = "Font Color",
                            contentDesc = "Font Color",
                            selected = fmtState.hasCustomColor,
                            enabled = isEditable,
                            testTag = "btn_font_color",
                            aliasTestTag = "home_font_color",
                            onClick = { vm.reapplyLastFontColor() }
                        ) {
                            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                Text(
                                    text = "A",
                                    fontSize = 13.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = if (fmtState.hasCustomColor) WordBluePrimary else MaterialTheme.colorScheme.onSurface,
                                    lineHeight = 14.sp
                                )
                                Box(
                                    modifier = Modifier
                                        .width(16.dp)
                                        .height(3.dp)
                                        .background(activeBarColor)
                                )
                            }
                        }
                        Box(
                            modifier = Modifier
                                .testTag("btn_font_color_arrow")
                                .width(14.dp)
                                .fillMaxHeight()
                                .clickable(enabled = isEditable) { showFontColorMenu = true }
                                .semantics { contentDescription = "Font color palette" },
                            contentAlignment = Alignment.Center
                        ) {
                            Text("▾", fontSize = 9.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }

                    DropdownMenu(
                        expanded = showFontColorMenu && isEditable,
                        onDismissRequest = { showFontColorMenu = false }
                    ) {
                        FontColorPaletteContent(
                            selectedColorHex = fmtState.colorHex,
                            isAutomaticSelected = fmtState.isAutomaticColor,
                            recentColors = recentColors,
                            showAutomatic = true,
                            onSelectColor = { hex ->
                                showFontColorMenu = false
                                vm.applyFontColor(hex)
                            },
                            onOpenMoreColors = {
                                showFontColorMenu = false
                                onOpenMoreFontColor()
                            }
                        )
                    }
                }
            }
        }

            // Compact integrated Bengali Font & Unicode <-> Bijoy controls inside Font group
            Box(
                modifier = Modifier
                    .width(1.dp)
                    .height(54.dp)
                    .background(MaterialTheme.colorScheme.outline.copy(alpha = 0.45f))
            )
            Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                TooltipRibbonIconButton(
                    tooltip = "Convert Unicode ↔ Bijoy encoding",
                    contentDesc = "Unicode to Bijoy Converter",
                    selected = false,
                    enabled = canChangeCase,
                    testTag = "home_font_bengali_convert",
                    modifier = Modifier.width(88.dp).height(28.dp),
                    onClick = onOpenBengaliConvertDialog
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(3.dp),
                        modifier = Modifier.padding(horizontal = 4.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Default.Translate,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onSurface,
                            modifier = Modifier.size(13.dp)
                        )
                        Text(
                            text = "Uni ↔ Bijoy",
                            fontSize = 9.5.sp,
                            fontWeight = FontWeight.Medium,
                            color = MaterialTheme.colorScheme.onSurface,
                            maxLines = 1
                        )
                    }
                }

                Box {
                    TooltipRibbonIconButton(
                        tooltip = "Bengali Font Quick-Pick",
                        contentDesc = "Bengali Font Quick-Pick",
                        selected = currentIsBengaliFont,
                        enabled = isEditable,
                        testTag = "home_font_bengali_font",
                        modifier = Modifier.width(88.dp).height(28.dp),
                        onClick = { showBnFontMenu = true }
                    ) {
                        Text(
                            text = "বাং Font ▾",
                            fontSize = 10.sp,
                            fontWeight = FontWeight.Medium,
                            color = if (currentIsBengaliFont) WordBluePrimary else MaterialTheme.colorScheme.onSurface,
                            maxLines = 1
                        )
                    }

                    DropdownMenu(
                        expanded = showBnFontMenu && isEditable,
                        onDismissRequest = { showBnFontMenu = false }
                    ) {
                        bengaliFonts.forEach { fd ->
                            val ff = remember(fd.id) { fontManager?.resolveComposeFontFamily(fd.displayName, allFonts) }
                            val isSel = fmtState.fontFamily.equals(fd.displayName, ignoreCase = true)
                            DropdownMenuItem(
                                text = {
                                    Text(
                                        text = fd.displayName,
                                        fontFamily = ff,
                                        fontWeight = if (isSel) FontWeight.Bold else FontWeight.Normal,
                                        color = if (isSel) WordBluePrimary else MaterialTheme.colorScheme.onSurface
                                    )
                                },
                                modifier = Modifier.testTag("bn_font_${fd.id}"),
                                onClick = {
                                    showBnFontMenu = false
                                    fontComboText = fd.displayName
                                    vm.setFontFamily(fd.displayName)
                                }
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun BengaliHomeRibbonGroup(
    doc: OfficeDocument,
    fmtState: SelectionFormatState,
    vm: WordEditorViewModel,
    allFonts: List<OfficeFontDescriptor>,
    fontManager: FontManager?,
    onOpenBengaliConvertDialog: () -> Unit
) {
    val isEditable = !doc.isReadOnly
    var showBnFontMenu by remember { mutableStateOf(false) }
    val bengaliFonts = remember(allFonts) { allFonts.filter { it.supportsBengali } }
    val currentIsBengaliFont = bengaliFonts.any { it.displayName.equals(fmtState.fontFamily, ignoreCase = true) }

    RibbonGroup("Bengali Tools") {
        RibbonLargeButton(
            icon = Icons.Default.Translate,
            label = "Unicode\n↔ Bijoy",
            enabled = isEditable,
            testTag = "btn_home_bengali_convert",
            onClick = onOpenBengaliConvertDialog
        )
        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
            TooltipRibbonIconButton(
                tooltip = "Toggle Bengali Digits (0-9 ↔ ০-৯)",
                contentDesc = "Toggle Bengali Digits",
                selected = false,
                enabled = isEditable,
                testTag = "btn_home_bengali_digits",
                modifier = Modifier.width(68.dp),
                onClick = { vm.toggleBengaliDigitsInSelection() }
            ) {
                Text(
                    "0↔০",
                    fontSize = 11.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onSurface
                )
            }

            Box {
                TooltipRibbonIconButton(
                    tooltip = "Bengali Font Quick Pick",
                    contentDesc = "Bengali Font Quick Pick",
                    selected = currentIsBengaliFont,
                    enabled = isEditable,
                    testTag = "btn_home_bengali_font",
                    modifier = Modifier.width(68.dp),
                    onClick = { showBnFontMenu = true }
                ) {
                    Text(
                        "বাং Font ▾",
                        fontSize = 10.sp,
                        fontWeight = FontWeight.Medium,
                        color = if (currentIsBengaliFont) WordBluePrimary else MaterialTheme.colorScheme.onSurface,
                        maxLines = 1
                    )
                }

                DropdownMenu(
                    expanded = showBnFontMenu && isEditable,
                    onDismissRequest = { showBnFontMenu = false }
                ) {
                    bengaliFonts.forEach { fd ->
                        val ff = remember(fd.id) { fontManager?.resolveComposeFontFamily(fd.displayName, allFonts) }
                        val isSel = fmtState.fontFamily.equals(fd.displayName, ignoreCase = true)
                        DropdownMenuItem(
                            text = {
                                Text(
                                    fd.displayName,
                                    fontFamily = ff,
                                    fontWeight = if (isSel) FontWeight.Bold else FontWeight.Normal,
                                    color = if (isSel) WordBluePrimary else MaterialTheme.colorScheme.onSurface
                                )
                            },
                            modifier = Modifier.testTag("bn_font_${fd.id}"),
                            onClick = {
                                showBnFontMenu = false
                                vm.setFontFamily(fd.displayName)
                            }
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun FontSectionHeader(title: String) {
    Text(
        text = title,
        fontSize = 10.sp,
        fontWeight = FontWeight.Bold,
        color = WordBluePrimary,
        modifier = Modifier.padding(horizontal = 12.dp, vertical = 4.dp)
    )
}

@Composable
private fun FontDropdownEntry(
    font: OfficeFontDescriptor,
    currentFamily: String?,
    fontManager: FontManager,
    allFonts: List<OfficeFontDescriptor>,
    onClick: () -> Unit
) {
    val ff = remember(font.id) { fontManager.resolveComposeFontFamily(font.displayName, allFonts) }
    val selected = currentFamily != null && font.displayName.equals(currentFamily, ignoreCase = true)
    DropdownMenuItem(
        text = {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = font.displayName,
                    fontFamily = ff,
                    fontSize = 13.sp,
                    fontWeight = if (selected) FontWeight.Bold else FontWeight.Normal,
                    color = if (selected) WordBluePrimary else MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f)
                )
                if (font.supportsBengali) {
                    Text("বাং", fontSize = 9.sp, color = WordBluePrimary)
                }
            }
        },
        modifier = Modifier.testTag("font_item_${font.displayName.lowercase().replace(' ', '_')}"),
        onClick = onClick
    )
}

@Composable
private fun TextEffectSectionLabel(title: String) {
    Text(
        text = title,
        fontSize = 10.sp,
        fontWeight = FontWeight.Bold,
        color = WordBluePrimary,
        modifier = Modifier.padding(horizontal = 12.dp, vertical = 3.dp)
    )
}

@Composable
private fun ColorDotBadge(hex: Long) {
    Box(
        modifier = Modifier
            .size(14.dp)
            .clip(CircleShape)
            .background(Color(hex))
            .border(0.8.dp, Color.Gray, CircleShape)
    )
}
