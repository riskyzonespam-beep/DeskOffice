package com.example.deskoffice.ui.word

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.SouthEast
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.deskoffice.engine.fonts.FontManager
import com.example.deskoffice.engine.fonts.OfficeFontDescriptor
import com.example.deskoffice.model.*
import com.example.deskoffice.ui.viewmodel.DrawTool
import com.example.deskoffice.ui.viewmodel.WordEditorViewModel
import com.example.ui.theme.WordBluePrimary
import com.example.ui.theme.WordBlueTint

@Composable
fun RibbonGroup(
    label: String,
    tabSlug: String = "",
    groupTestTag: String = if (tabSlug.isNotEmpty()) "group_${tabSlug}_${RibbonTab.ribbonSlug(label)}" else "",
    onLauncherClick: (() -> Unit)? = null,
    launcherEnabled: Boolean = true,
    launcherTestTag: String = "",
    launcherAliasTestTag: String = "",
    launcherContentDesc: String = "Open $label pane",
    content: @Composable RowScope.() -> Unit
) {
    Column(
        modifier = Modifier
            .then(if (groupTestTag.isNotEmpty()) Modifier.testTag(groupTestTag) else Modifier)
            .height(92.dp)
            .padding(horizontal = 4.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Row(
            modifier = Modifier
                .weight(1f)
                .padding(horizontal = 2.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(2.dp),
            content = content
        )
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Text(
                text = label,
                fontSize = 10.sp,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1
            )
            if (onLauncherClick != null) {
                Box(
                    modifier = Modifier
                        .then(if (launcherTestTag.isNotEmpty()) Modifier.testTag(launcherTestTag) else Modifier)
                        .size(18.dp)
                        .clip(RoundedCornerShape(3.dp))
                        .alpha(if (launcherEnabled) 1f else 0.38f)
                        .clickable(enabled = launcherEnabled, onClick = onLauncherClick),
                    contentAlignment = Alignment.Center
                ) {
                    Box(
                        modifier = Modifier
                            .then(if (launcherAliasTestTag.isNotEmpty()) Modifier.testTag(launcherAliasTestTag) else Modifier)
                            .fillMaxSize()
                            .clickable(enabled = launcherEnabled, onClick = onLauncherClick),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Default.SouthEast,
                            contentDescription = launcherContentDesc,
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(11.dp)
                        )
                    }
                }
            }
        }
    }
    Box(
        modifier = Modifier
            .width(1.dp)
            .height(78.dp)
            .background(MaterialTheme.colorScheme.outline)
    )
}

@Composable
fun RibbonLargeButton(
    icon: ImageVector,
    label: String,
    selected: Boolean = false,
    enabled: Boolean = true,
    tint: Color? = null,
    testTag: String = "",
    onClick: () -> Unit
) {
    Column(
        modifier = Modifier
            .then(if (testTag.isNotEmpty()) Modifier.testTag(testTag) else Modifier)
            .widthIn(min = 50.dp)
            .height(70.dp)
            .clip(RoundedCornerShape(4.dp))
            .background(if (selected) WordBlueTint else Color.Transparent)
            .border(
                width = if (selected) 1.dp else 0.dp,
                color = if (selected) WordBluePrimary else Color.Transparent,
                shape = RoundedCornerShape(4.dp)
            )
            .alpha(if (enabled) 1f else 0.38f)
            .clickable(enabled = enabled, onClick = onClick)
            .padding(horizontal = 6.dp, vertical = 4.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        Icon(
            imageVector = icon,
            contentDescription = label,
            tint = tint ?: if (selected) WordBluePrimary else MaterialTheme.colorScheme.onSurface,
            modifier = Modifier.size(22.dp)
        )
        Spacer(modifier = Modifier.height(3.dp))
        Text(
            text = label,
            fontSize = 10.sp,
            lineHeight = 11.sp,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
            color = if (selected) WordBluePrimary else MaterialTheme.colorScheme.onSurface
        )
    }
}

@Composable
fun RibbonSmallButton(
    icon: ImageVector,
    label: String,
    selected: Boolean = false,
    enabled: Boolean = true,
    testTag: String = "",
    onClick: () -> Unit
) {
    Row(
        modifier = Modifier
            .then(if (testTag.isNotEmpty()) Modifier.testTag(testTag) else Modifier)
            .height(32.dp)
            .clip(RoundedCornerShape(4.dp))
            .background(if (selected) WordBlueTint else Color.Transparent)
            .alpha(if (enabled) 1f else 0.38f)
            .clickable(enabled = enabled, onClick = onClick)
            .padding(horizontal = 6.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(
            imageVector = icon,
            contentDescription = label,
            tint = if (selected) WordBluePrimary else MaterialTheme.colorScheme.onSurface,
            modifier = Modifier.size(16.dp)
        )
        if (label.isNotEmpty()) {
            Spacer(modifier = Modifier.width(3.dp))
            Text(
                text = label,
                fontSize = 11.sp,
                color = if (selected) WordBluePrimary else MaterialTheme.colorScheme.onSurface,
                maxLines = 1
            )
        }
    }
}

@Composable
fun RibbonIconToggle(
    icon: ImageVector,
    contentDesc: String,
    selected: Boolean,
    testTag: String = "",
    onClick: () -> Unit
) {
    Box(
        modifier = Modifier
            .then(if (testTag.isNotEmpty()) Modifier.testTag(testTag) else Modifier)
            .size(32.dp)
            .clip(RoundedCornerShape(4.dp))
            .background(if (selected) WordBlueTint else Color.Transparent)
            .border(if (selected) 1.dp else 0.dp, if (selected) WordBluePrimary else Color.Transparent, RoundedCornerShape(4.dp))
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center
    ) {
        Icon(
            imageVector = icon,
            contentDescription = contentDesc,
            tint = if (selected) WordBluePrimary else MaterialTheme.colorScheme.onSurface,
            modifier = Modifier.size(17.dp)
        )
    }
}

@Composable
fun WordRibbonBar(
    activeTab: RibbonTab,
    doc: OfficeDocument,
    currentPara: ParagraphBlock?,
    selectedBlock: DocBlock?,
    allFonts: List<OfficeFontDescriptor>,
    vm: WordEditorViewModel,
    showFormattingMarks: Boolean,
    showRuler: Boolean,
    showGridlines: Boolean,
    showNavPane: Boolean,
    multiPageView: Boolean,
    isDarkTheme: Boolean,
    onOpenFontPicker: () -> Unit,
    onOpenFindOnly: () -> Unit,
    onOpenFindReplace: () -> Unit,
    onOpenStyleGallery: () -> Unit,
    onOpenTableDialog: () -> Unit,
    onPickImage: () -> Unit,
    onTakeCameraPhoto: () -> Unit,
    onOpenShapeGallery: () -> Unit,
    onOpenSmartArtGallery: () -> Unit,
    onOpenChartDialog: (ShapeBlock?) -> Unit,
    onOpenEquationEditor: (EquationBlock?) -> Unit,
    onEditShapeText: (ShapeBlock) -> Unit,
    onOpenSymbolPicker: () -> Unit,
    onOpenExportSheet: () -> Unit,
    onOpenClipboardHistory: () -> Unit,
    onOpenPasteSpecial: () -> Unit = {},
    onOpenHeaderFooterDialog: () -> Unit,
    onOpenHyperlinkDialog: () -> Unit,
    onOpenBookmarkDialog: () -> Unit,
    onOpenCrossReferenceDialog: () -> Unit,
    onOpenSignatureDialog: () -> Unit,
    onOpenDateTimeDialog: () -> Unit,
    onOpenWatermarkDialog: () -> Unit,
    onOpenCustomPageSizeDialog: () -> Unit,
    onOpenCitationDialog: () -> Unit,
    onOpenNoteDialog: (Boolean) -> Unit,
    onOpenCommentDialog: () -> Unit,
    onOpenSpellDialog: () -> Unit,
    onOpenThesaurusDialog: () -> Unit,
    onOpenSecurityDialog: () -> Unit,
    onOpenVersionHistory: () -> Unit,
    onOpenHelpDialog: () -> Unit,
    onToggleDarkTheme: () -> Unit,
    onSaveDoc: () -> Unit,
    onPrintDoc: () -> Unit,
    fontManager: FontManager? = null,
    onOpenFontDialog: () -> Unit = onOpenFontPicker,
    onOpenParagraphDialog: () -> Unit = {},
    onOpenMoreFontColor: () -> Unit = {},
    onOpenMoreUnderlineColor: () -> Unit = {},
    onImportCustomFont: () -> Unit = onOpenFontPicker,
    onOpenBengaliConvertDialog: () -> Unit = {}
) {
    val scrollState = rememberScrollState()
    Surface(
        color = MaterialTheme.colorScheme.surfaceVariant,
        modifier = Modifier.fillMaxWidth()
    ) {
        Column {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(scrollState)
                    .padding(vertical = 3.dp, horizontal = 4.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                when (activeTab) {
                    RibbonTab.FILE -> FileRibbonGroups(onSaveDoc, onOpenExportSheet, onPrintDoc, onOpenVersionHistory, onOpenSecurityDialog, { vm.saveAsTemplate() })
                    RibbonTab.HOME -> HomeRibbonGroups(
                        doc = doc,
                        para = currentPara,
                        vm = vm,
                        showFormattingMarks = showFormattingMarks,
                        onOpenFontPicker = onOpenFontPicker,
                        onOpenClipboardHistory = onOpenClipboardHistory,
                        onOpenPasteSpecial = onOpenPasteSpecial,
                        onOpenFindOnly = onOpenFindOnly,
                        onOpenFindReplace = onOpenFindReplace,
                        onOpenStyleGallery = onOpenStyleGallery,
                        allFonts = allFonts,
                        fontManager = fontManager,
                        onOpenFontDialog = onOpenFontDialog,
                        onOpenParagraphDialog = onOpenParagraphDialog,
                        onOpenMoreFontColor = onOpenMoreFontColor,
                        onOpenMoreUnderlineColor = onOpenMoreUnderlineColor,
                        onImportCustomFont = onImportCustomFont,
                        onOpenBengaliConvertDialog = onOpenBengaliConvertDialog
                    )
                    RibbonTab.INSERT -> InsertRibbonGroups(
                        doc = doc,
                        vm = vm,
                        onOpenTableGallery = onOpenTableDialog,
                        onPickImage = onPickImage,
                        onTakeCameraPhoto = onTakeCameraPhoto,
                        onOpenShapeGallery = onOpenShapeGallery,
                        onOpenSmartArtGallery = onOpenSmartArtGallery,
                        onOpenChartDialog = { onOpenChartDialog(null) },
                        onOpenHyperlinkDialog = onOpenHyperlinkDialog,
                        onOpenBookmarkDialog = onOpenBookmarkDialog,
                        onOpenCrossReferenceDialog = onOpenCrossReferenceDialog,
                        onOpenHeaderFooterDialog = onOpenHeaderFooterDialog,
                        onOpenWatermarkDialog = onOpenWatermarkDialog,
                        onOpenSignatureDialog = onOpenSignatureDialog,
                        onOpenDateTimeDialog = onOpenDateTimeDialog,
                        onOpenEquationEditor = onOpenEquationEditor,
                        onOpenSymbolPicker = onOpenSymbolPicker
                    )
                    RibbonTab.LAYOUT -> LayoutRibbonGroups(doc, selectedBlock, vm, onOpenCustomPageSizeDialog, onOpenParagraphDialog)
                    RibbonTab.REVIEW -> ReviewRibbonGroups(doc, vm, onOpenSpellDialog, onOpenThesaurusDialog, onOpenSecurityDialog)
                    RibbonTab.VIEW -> ViewRibbonGroups(vm, showRuler, showGridlines, showNavPane, multiPageView, isDarkTheme, onToggleDarkTheme)
                    RibbonTab.TABLE_DESIGN -> TableDesignRibbonGroups(selectedBlock as? TableBlock, vm)
                    RibbonTab.TABLE_LAYOUT -> TableLayoutRibbonGroups(selectedBlock as? TableBlock, vm)
                    RibbonTab.PICTURE_FORMAT -> PictureContextualRibbonGroups(selectedBlock as? ImageBlock, vm)
                    RibbonTab.SHAPE_FORMAT -> ShapeContextualRibbonGroups(selectedBlock as? ShapeBlock, vm, onEditShapeText, onOpenChartDialog)
                    RibbonTab.HEADER_FOOTER -> HeaderFooterContextualRibbonGroups(doc, vm, onOpenHeaderFooterDialog)
                    RibbonTab.EQUATION_TOOLS -> EquationContextualRibbonGroups(selectedBlock as? EquationBlock, vm, onOpenEquationEditor)
                    RibbonTab.DRAW,
                    RibbonTab.DESIGN,
                    RibbonTab.REFERENCES,
                    RibbonTab.MAILINGS,
                    RibbonTab.HELP -> Unit
                }
            }
            // Responsive Visual Scroll Progress Indicator
            if (scrollState.maxValue > 0) {
                val fraction = (scrollState.value.toFloat() / scrollState.maxValue.toFloat()).coerceIn(0f, 1f)
                BoxWithConstraints(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(3.dp)
                        .background(MaterialTheme.colorScheme.outline.copy(alpha = 0.4f))
                ) {
                    val thumbW = maxWidth * 0.28f
                    val maxOffset = (maxWidth - thumbW).coerceAtLeast(0.dp)
                    Box(
                        modifier = Modifier
                            .width(thumbW)
                            .fillMaxHeight()
                            .offset(x = maxOffset * fraction)
                            .background(WordBluePrimary.copy(alpha = 0.7f))
                    )
                }
            }
            HorizontalDivider(thickness = 1.dp, color = MaterialTheme.colorScheme.outline)
        }
    }
}


