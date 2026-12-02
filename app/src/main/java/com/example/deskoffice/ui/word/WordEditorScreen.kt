package com.example.deskoffice.ui.word

import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.FormatPaint
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.FileProvider
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.deskoffice.engine.fonts.FontManager
import com.example.deskoffice.engine.fonts.OfficeFontDescriptor
import com.example.deskoffice.model.*
import com.example.deskoffice.ui.viewmodel.OfficeViewModel
import com.example.deskoffice.ui.viewmodel.WordEditorViewModel
import com.example.ui.theme.WordBluePrimary
import com.example.ui.theme.WordBlueTint
import java.io.File
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun WordEditorScreen(
    initialDocument: OfficeDocument,
    officeVm: OfficeViewModel,
    allFonts: List<OfficeFontDescriptor>,
    fontManager: FontManager,
    isDarkTheme: Boolean,
    isBengaliUi: Boolean,
    onBackHome: () -> Unit,
    wordVm: WordEditorViewModel = viewModel()
) {
    val context = LocalContext.current
    LaunchedEffect(initialDocument.id) {
        wordVm.loadDocument(initialDocument)
        wordVm.refreshClipboardAvailability(context)
    }

    val doc by wordVm.doc.collectAsStateWithLifecycle()
    BackHandler {
        officeVm.cacheWordDocument(doc)
        wordVm.saveDocument(allFonts)
        onBackHome()
    }
    val activeTab by wordVm.activeTab.collectAsStateWithLifecycle()
    val isHeaderFooterActive by wordVm.isHeaderFooterActive.collectAsStateWithLifecycle()
    val isRibbonCollapsed by wordVm.isRibbonCollapsed.collectAsStateWithLifecycle()
    val selectedBlockId by wordVm.selectedBlockId.collectAsStateWithLifecycle()
    val selectedTableCell by wordVm.selectedTableCell.collectAsStateWithLifecycle()
    val saveStatus by wordVm.saveStatus.collectAsStateWithLifecycle()
    val viewMode by wordVm.viewMode.collectAsStateWithLifecycle()
    val zoomPercent by wordVm.zoomPercent.collectAsStateWithLifecycle()
    val showRuler by wordVm.showRuler.collectAsStateWithLifecycle()
    val showGridlines by wordVm.showGridlines.collectAsStateWithLifecycle()
    val showFormattingMarks by wordVm.showFormattingMarks.collectAsStateWithLifecycle()
    val showNavPane by wordVm.showNavigationPane.collectAsStateWithLifecycle()
    val multiPageView by wordVm.multiPageView.collectAsStateWithLifecycle()
    val fullScreen by wordVm.fullScreen.collectAsStateWithLifecycle()
    val drawTool by wordVm.drawTool.collectAsStateWithLifecycle()
    val drawColor by wordVm.drawColorHex.collectAsStateWithLifecycle()
    val drawWidth by wordVm.drawStrokeWidth.collectAsStateWithLifecycle()
    val spellIssues by wordVm.spellIssues.collectAsStateWithLifecycle()
    val canUndo by wordVm.canUndo.collectAsStateWithLifecycle()
    val canRedo by wordVm.canRedo.collectAsStateWithLifecycle()
    val selectionFormatState by wordVm.selectionFormatState.collectAsStateWithLifecycle()
    val clipboardHistory by wordVm.clipboardHistory.collectAsStateWithLifecycle()
    val richClipboardKeys by wordVm.richClipboardKeys.collectAsStateWithLifecycle()
    val systemClipboardHasHtml by wordVm.systemClipboardHasHtml.collectAsStateWithLifecycle()
    val systemClipboardHasImage by wordVm.systemClipboardHasImage.collectAsStateWithLifecycle()
    val formatPainterStyle by wordVm.formatPainterStyle.collectAsStateWithLifecycle()
    val formatPainterPersistent by wordVm.formatPainterPersistent.collectAsStateWithLifecycle()
    val highlightPainterMode by wordVm.highlightPainterMode.collectAsStateWithLifecycle()
    val snackbarMsg by wordVm.snackbarMsg.collectAsStateWithLifecycle()
    val versions by remember(doc.id) { wordVm.versionHistoryFlow(doc.id) }.collectAsStateWithLifecycle()

    val snackbarHostState = remember { SnackbarHostState() }
    val coroutineScope = rememberCoroutineScope()
    LaunchedEffect(snackbarMsg) {
        snackbarMsg?.let {
            snackbarHostState.showSnackbar(it)
            wordVm.clearSnackbar()
        }
    }

    // Dialog states
    var showRenameDialog by remember { mutableStateOf(false) }
    var showFontPicker by remember { mutableStateOf(false) }
    var showFontPropertiesDialog by remember { mutableStateOf(false) }
    var showParagraphDialog by remember { mutableStateOf(false) }
    var moreColorsTarget by remember { mutableStateOf<String?>(null) } // "font" or "underline"
    var showBengaliConvertDialog by remember { mutableStateOf(false) }
    var showFindOnly by remember { mutableStateOf(false) }
    var showFindReplace by remember { mutableStateOf(false) }
    var showStyleGallery by remember { mutableStateOf(false) }
    var showTableDialog by remember { mutableStateOf(false) }
    var showShapeGallery by remember { mutableStateOf(false) }
    var showSmartArtGallery by remember { mutableStateOf(false) }
    var chartDialogTarget by remember { mutableStateOf<Pair<Boolean, ShapeBlock?>>(false to null) }
    var equationTarget by remember { mutableStateOf<Pair<Boolean, EquationBlock?>>(false to null) }
    var showSymbolPicker by remember { mutableStateOf(false) }
    var showExportDialog by remember { mutableStateOf(false) }
    var showClipboardHistory by remember { mutableStateOf(false) }
    var showPasteSpecialDialog by remember { mutableStateOf(false) }
    var showHeaderFooterDialog by remember { mutableStateOf(false) }
    var showHyperlinkDialog by remember { mutableStateOf(false) }
    var showBookmarkDialog by remember { mutableStateOf(false) }
    var showCrossRefDialog by remember { mutableStateOf(false) }
    var showSignatureDialog by remember { mutableStateOf(false) }
    var showDateTimeDialog by remember { mutableStateOf(false) }
    var showWatermarkDialog by remember { mutableStateOf(false) }
    var showPageSizeDialog by remember { mutableStateOf(false) }
    var showCitationDialog by remember { mutableStateOf(false) }
    var noteDialogMode by remember { mutableStateOf<Pair<Boolean, Boolean>>(false to false) }
    var showCommentDialog by remember { mutableStateOf(false) }
    var showSpellDialog by remember { mutableStateOf(false) }
    var showSecurityDialog by remember { mutableStateOf(false) }
    var showVersionHistory by remember { mutableStateOf(false) }
    var showHelpDialog by remember { mutableStateOf(false) }
    var editingShape by remember { mutableStateOf<ShapeBlock?>(null) }
    var pendingExportFormat by remember { mutableStateOf<DocumentFormat?>(null) }

    // Android Zero-Permission Photo Picker & Camera & SAF Launchers
    val photoPicker = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        uri?.let { wordVm.insertImageUri(it) }
    }
    var pendingCameraFile by remember { mutableStateOf<File?>(null) }
    val cameraLauncher = rememberLauncherForActivityResult(ActivityResultContracts.TakePicture()) { ok ->
        if (ok) pendingCameraFile?.let { wordVm.insertImageFile(it.absolutePath) }
    }
    val fontImporter = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        uri?.let { officeVm.importCustomFont(it) }
    }
    val safExporter = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("*/*")) { uri ->
        val fmt = pendingExportFormat ?: DocumentFormat.DOCX
        if (uri != null) wordVm.exportToFormat(fmt, uri, allFonts, share = false)
        pendingExportFormat = null
    }

    val selectedBlock = doc.blocks.firstOrNull { it.id == selectedBlockId }
    val currentPara = selectedBlock as? ParagraphBlock ?: doc.blocks.filterIsInstance<ParagraphBlock>().firstOrNull()
    val wordCount = remember(doc.blocks) { officeVm.repo.countWords(doc) }
    val charCount = remember(doc.blocks) { officeVm.repo.countChars(doc) }
    val totalPages = remember(doc.blocks) {
        (doc.blocks.count { it is PageBreakBlock } + 1).coerceAtLeast(doc.sections.size)
    }

    Scaffold(
        snackbarHost = { SnackbarHost(snackbarHostState) },
        contentWindowInsets = WindowInsets(0, 0, 0, 0)
    ) { padding ->
        Column(modifier = Modifier.fillMaxSize().padding(padding)) {
            if (!fullScreen) {
                WordTitleBar(
                    title = doc.title,
                    saveStatus = saveStatus,
                    canUndo = canUndo,
                    canRedo = canRedo,
                    isRibbonCollapsed = isRibbonCollapsed,
                    onBackHome = {
                        officeVm.cacheWordDocument(doc)
                        wordVm.saveDocument(allFonts)
                        onBackHome()
                    },
                    onSave = { wordVm.saveDocument(allFonts) },
                    onUndo = { wordVm.undo() },
                    onRedo = { wordVm.redo() },
                    onRenameClick = { showRenameDialog = true },
                    onSearchClick = { showFindReplace = true },
                    onPrintClick = { wordVm.printCurrentDocument(context, allFonts) },
                    onMoreClick = { showExportDialog = true },
                    onToggleRibbonCollapse = { wordVm.toggleRibbonCollapse() }
                )

                WordRibbonTabStrip(
                    activeTab = activeTab,
                    selectedBlock = selectedBlock,
                    isBengaliUi = isBengaliUi,
                    isHeaderFooterActive = isHeaderFooterActive,
                    onSelectTab = { tab ->
                        wordVm.selectTab(tab)
                        if (isRibbonCollapsed) wordVm.toggleRibbonCollapse()
                    }
                )

                AnimatedVisibility(visible = !isRibbonCollapsed) {
                    WordRibbonBar(
                        activeTab = activeTab,
                        doc = doc,
                        currentPara = currentPara,
                        selectedBlock = selectedBlock,
                        allFonts = allFonts,
                        vm = wordVm,
                        showFormattingMarks = showFormattingMarks,
                        showRuler = showRuler,
                        showGridlines = showGridlines,
                        showNavPane = showNavPane,
                        multiPageView = multiPageView,
                        isDarkTheme = isDarkTheme,
                        onOpenFontPicker = { showFontPicker = true },
                        onOpenFindOnly = { showFindOnly = true },
                        onOpenFindReplace = { showFindReplace = true },
                        onOpenStyleGallery = { showStyleGallery = true },
                        onOpenTableDialog = { showTableDialog = true },
                        onPickImage = { photoPicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) },
                        onTakeCameraPhoto = {
                            val dir = File(context.cacheDir, "camera_images").apply { mkdirs() }
                            val f = File(dir, "cam_${System.currentTimeMillis()}.jpg")
                            pendingCameraFile = f
                            val uri: Uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", f)
                            cameraLauncher.launch(uri)
                        },
                        onOpenShapeGallery = { showShapeGallery = true },
                        onOpenSmartArtGallery = { showSmartArtGallery = true },
                        onOpenChartDialog = { shp -> chartDialogTarget = true to shp },
                        onOpenEquationEditor = { eq -> equationTarget = true to eq },
                        onEditShapeText = { shp -> editingShape = shp },
                        onOpenSymbolPicker = { showSymbolPicker = true },
                        onOpenExportSheet = { showExportDialog = true },
                        onOpenClipboardHistory = {
                            wordVm.refreshClipboardAvailability(context)
                            showClipboardHistory = true
                        },
                        onOpenPasteSpecial = {
                            wordVm.refreshClipboardAvailability(context)
                            showPasteSpecialDialog = true
                        },
                        onOpenHeaderFooterDialog = { showHeaderFooterDialog = true },
                        onOpenHyperlinkDialog = { showHyperlinkDialog = true },
                        onOpenBookmarkDialog = { showBookmarkDialog = true },
                        onOpenCrossReferenceDialog = { showCrossRefDialog = true },
                        onOpenSignatureDialog = { showSignatureDialog = true },
                        onOpenDateTimeDialog = { showDateTimeDialog = true },
                        onOpenWatermarkDialog = { showWatermarkDialog = true },
                        onOpenCustomPageSizeDialog = { showPageSizeDialog = true },
                        onOpenCitationDialog = { showCitationDialog = true },
                        onOpenNoteDialog = { isEnd -> noteDialogMode = true to isEnd },
                        onOpenCommentDialog = { showCommentDialog = true },
                        onOpenSpellDialog = { wordVm.runSpellCheck(); showSpellDialog = true },
                        onOpenThesaurusDialog = { showSpellDialog = true },
                        onOpenSecurityDialog = { showSecurityDialog = true },
                        onOpenVersionHistory = { showVersionHistory = true },
                        onOpenHelpDialog = { showHelpDialog = true },
                        onToggleDarkTheme = { officeVm.toggleDarkTheme() },
                        onSaveDoc = { wordVm.saveDocument(allFonts) },
                        onPrintDoc = { wordVm.printCurrentDocument(context, allFonts) },
                        fontManager = fontManager,
                        onOpenFontDialog = { showFontPropertiesDialog = true },
                        onOpenParagraphDialog = { showParagraphDialog = true },
                        onOpenMoreFontColor = { moreColorsTarget = "font" },
                        onOpenMoreUnderlineColor = { moreColorsTarget = "underline" },
                        onImportCustomFont = { fontImporter.launch(arrayOf("*/*")) },
                        onOpenBengaliConvertDialog = { showBengaliConvertDialog = true }
                    )
                }

                if (formatPainterStyle != null) {
                    Surface(
                        color = WordBlueTint,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("banner_format_painter")
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 12.dp, vertical = 4.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                                Icon(
                                    Icons.Default.FormatPaint,
                                    contentDescription = null,
                                    tint = WordBluePrimary,
                                    modifier = Modifier.size(16.dp)
                                )
                                Spacer(Modifier.width(6.dp))
                                Text(
                                    text = if (formatPainterPersistent) {
                                        "Format Painter Locked — tap paragraph or select text"
                                    } else {
                                        "Format Painter Active — tap paragraph or select text"
                                    },
                                    fontSize = 11.sp,
                                    color = WordBluePrimary
                                )
                            }
                            TextButton(
                                onClick = { wordVm.clearFormatPainter() },
                                contentPadding = PaddingValues(horizontal = 8.dp, vertical = 0.dp),
                                modifier = Modifier.testTag("btn_stop_format_painter")
                            ) {
                                Icon(Icons.Default.Close, contentDescription = "Stop Format Painter", modifier = Modifier.size(14.dp))
                                Spacer(Modifier.width(3.dp))
                                Text("Stop", fontSize = 11.sp)
                            }
                        }
                    }
                } else if (highlightPainterMode) {
                    Surface(
                        color = WordBlueTint,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("banner_highlight_painter")
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 12.dp, vertical = 4.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text(
                                text = "Highlight Painter Active — select text to highlight",
                                fontSize = 11.sp,
                                color = WordBluePrimary,
                                modifier = Modifier.weight(1f)
                            )
                            TextButton(
                                onClick = { wordVm.stopHighlighting() },
                                contentPadding = PaddingValues(horizontal = 8.dp, vertical = 0.dp),
                                modifier = Modifier.testTag("btn_stop_highlight_painter")
                            ) {
                                Icon(Icons.Default.Close, contentDescription = "Stop Highlighting", modifier = Modifier.size(14.dp))
                                Spacer(Modifier.width(3.dp))
                                Text("Stop Highlighting", fontSize = 11.sp)
                            }
                        }
                    }
                }
            }

            Box(modifier = Modifier.weight(1f)) {
                WordWorkspaceCanvas(
                    doc = doc,
                    vm = wordVm,
                    fontManager = fontManager,
                    allFonts = allFonts,
                    selectedBlockId = selectedBlockId,
                    selectedTableCell = selectedTableCell,
                    zoomPercent = zoomPercent,
                    viewMode = viewMode,
                    showRuler = showRuler,
                    showGridlines = showGridlines,
                    showFormattingMarks = showFormattingMarks,
                    showNavPane = showNavPane,
                    drawTool = drawTool,
                    drawColorHex = drawColor,
                    drawStrokeWidth = drawWidth,
                    onOpenEquationEditor = { eq -> equationTarget = true to eq },
                    onOpenFontDialog = { if (!doc.isReadOnly) showFontPropertiesDialog = true }
                )
            }

            if (fullScreen) {
                TextButton(onClick = { wordVm.toggleFullScreen() }, modifier = Modifier.navigationBarsPadding()) {
                    Text("Exit Full Screen")
                }
            } else {
                val currentPageNum = remember(doc.blocks, selectedBlockId) {
                    wordVm.getPageIndexForBlock(selectedBlockId)
                }
                WordStatusBar(
                    pageIndex = currentPageNum,
                    totalPages = totalPages,
                    wordCount = wordCount,
                    charCount = charCount,
                    languageCode = doc.languageCode,
                    spellIssueCount = spellIssues.size,
                    viewMode = viewMode,
                    zoomPercent = zoomPercent,
                    onToggleLanguage = { wordVm.toggleLanguage() },
                    onSpellClick = { wordVm.runSpellCheck(); showSpellDialog = true },
                    onSetViewMode = { wordVm.setViewMode(it) },
                    onZoomChange = { wordVm.setZoom(it) }
                )
            }
        }
    }

    // --- Dialogs ---
    if (showRenameDialog) {
        SimpleTextInputDialog("Rename Document", "Document Name", doc.title, { wordVm.updateTitle(it) }) { showRenameDialog = false }
    }
    if (showFontPicker) {
        FontPickerDialog(
            fonts = allFonts,
            currentFont = selectionFormatState.fontFamily ?: "",
            fontManager = fontManager,
            onImportCustomFont = { fontImporter.launch(arrayOf("*/*")) },
            onSelectFont = { f ->
                wordVm.setFontFamily(f.displayName)
                showFontPicker = false
            },
            onDismiss = { showFontPicker = false }
        )
    }
    if (showFontPropertiesDialog) {
        val sample = currentPara?.plainText()?.takeIf { it.isNotBlank() } ?: "AaBbCc বাংলা ১২৩"
        FontPropertiesDialog(
            initialState = selectionFormatState,
            samplePreviewText = sample,
            allFonts = allFonts,
            fontManager = fontManager,
            onApply = { spec -> wordVm.applyFontDialog(spec) },
            onSetAsDefault = { cfg, allFuture -> wordVm.setAsDefaultFont(cfg, allFuture) },
            onDismiss = { showFontPropertiesDialog = false }
        )
    }
    moreColorsTarget?.let { target ->
        val initHex = if (target == "underline") {
            selectionFormatState.underlineColorHex ?: 0xFF185ABDL
        } else {
            selectionFormatState.colorHex ?: 0xFFB30B00L
        }
        MoreColorsDialog(
            initialColorHex = initHex,
            title = if (target == "underline") "More Underline Colors" else "More Font Colors",
            onConfirm = { chosen ->
                if (target == "underline") {
                    wordVm.setUnderlineColor(chosen)
                } else {
                    wordVm.applyFontColor(chosen)
                }
                moreColorsTarget = null
            },
            onDismiss = { moreColorsTarget = null }
        )
    }
    if (showBengaliConvertDialog) {
        val hasSel by wordVm.hasTextSelection.collectAsStateWithLifecycle()
        HomeBengaliConvertDialog(
            hasTextSelection = hasSel,
            onConfirm = { toBijoy, selectionOnly -> wordVm.convertEncoding(toBijoy, selectionOnly) },
            onDismiss = { showBengaliConvertDialog = false }
        )
    }
    if (showFindOnly) {
        FindOnlyDialog({ q -> wordVm.findMatchAndJump(q) }) { showFindOnly = false }
    }
    if (showFindReplace) {
        FindReplaceDialog({ f, r, all -> wordVm.findAndReplace(f, r, all) }) { showFindReplace = false }
    }
    if (showStyleGallery) {
        MoreStylesDialog(
            customStyles = doc.customStyles,
            currentStyle = selectionFormatState.styleName ?: "Normal",
            onApplyStyle = { wordVm.applyStyle(it) },
            onCreateStyle = { wordVm.saveCurrentAsCustomStyle(it) },
            onDismiss = { showStyleGallery = false }
        )
    }
    if (showTableDialog) {
        InsertTableGalleryDialog(
            onInsertDimensions = { r, c -> wordVm.insertTable(r, c) },
            onQuickTable = { preset -> wordVm.insertQuickTable(preset) },
            onConvertTextToTable = { wordVm.convertSelectedParagraphToTable() },
            onDismiss = { showTableDialog = false }
        )
    }
    if (showShapeGallery) {
        ShapesGalleryDialog(
            onSelectShape = { st ->
                wordVm.insertBlockAfterSelected(
                    ShapeBlock(
                        shapeType = st,
                        text = if (st == ShapeType.LINE) "" else st.label,
                        heightPt = if (st == ShapeType.LINE) 28f else 90f
                    )
                )
            },
            onDismiss = { showShapeGallery = false }
        )
    }
    if (showSmartArtGallery) {
        SmartArtGalleryDialog(
            onInsertSmartArt = { type, nodes ->
                wordVm.insertBlockAfterSelected(ShapeBlock(shapeType = type, text = nodes, widthPt = 320f, heightPt = 96f))
            },
            onDismiss = { showSmartArtGallery = false }
        )
    }
    if (chartDialogTarget.first) {
        val editingChart = chartDialogTarget.second
        ChartCreatorDialog(
            initialShape = editingChart,
            onConfirm = { type, title, data ->
                if (editingChart != null) {
                    wordVm.updateShapeBlock(editingChart.id) { it.copy(shapeType = type, text = title, chartData = data) }
                } else {
                    wordVm.insertBlockAfterSelected(ShapeBlock(shapeType = type, text = title, chartData = data, widthPt = 310f, heightPt = 148f))
                }
            },
            onDismiss = { chartDialogTarget = false to null }
        )
    }
    if (equationTarget.first) {
        val editingEq = equationTarget.second
        EquationEditorDialog(
            initialLatex = editingEq?.latex ?: "\\frac{-b \\pm \\sqrt{b^2 - 4ac}}{2a}",
            onDismiss = { equationTarget = false to null },
            onConfirm = { latex ->
                if (editingEq != null) wordVm.updateEquation(editingEq.id, latex) else wordVm.insertEquation(latex)
                equationTarget = false to null
            }
        )
    }
    if (showSymbolPicker) {
        SymbolPickerDialog({ sym -> wordVm.pasteText(sym) }) { showSymbolPicker = false }
    }
    if (showExportDialog) {
        ExportFormatDialog(
            onExport = { fmt, share ->
                if (share) {
                    wordVm.exportToFormat(fmt, null, allFonts, share = true)
                } else {
                    pendingExportFormat = fmt
                    safExporter.launch("${doc.title}.${fmt.extension}")
                }
            },
            onDismiss = { showExportDialog = false }
        )
    }
    if (showClipboardHistory) {
        ModalBottomSheet(onDismissRequest = { showClipboardHistory = false }) {
            ClipboardPaneContent(
                items = clipboardHistory,
                richKeys = richClipboardKeys,
                onPasteItem = { item ->
                    wordVm.pasteClipboardHistoryItem(item, PasteMode.KEEP_SOURCE)
                    showClipboardHistory = false
                },
                onDeleteItem = { id -> wordVm.deleteClipboardHistoryItem(id) },
                onClearAll = { wordVm.clearClipboardHistory() },
                onClose = { showClipboardHistory = false }
            )
        }
    }
    if (showPasteSpecialDialog) {
        PasteSpecialDialog(
            hasHtml = systemClipboardHasHtml,
            hasImage = systemClipboardHasImage,
            onConfirm = { mode -> wordVm.pasteFromSystemClipboard(mode, context) },
            onDismiss = { showPasteSpecialDialog = false }
        )
    }
    if (showHeaderFooterDialog) {
        val sec = doc.sections.firstOrNull() ?: DocumentSection()
        HeaderFooterConfigDialog(
            section = sec,
            onSave = { h, f, fh, ff, diff -> wordVm.updateHeaderFooter(h, f, fh, ff, diff) },
            onDismiss = { showHeaderFooterDialog = false }
        )
    }
    if (showHyperlinkDialog) {
        HyperlinkInsertDialog(
            bookmarks = doc.bookmarks,
            onConfirm = { display, url -> wordVm.insertHyperlink(display, url) },
            onRemoveLink = { wordVm.removeHyperlink() },
            onDismiss = { showHyperlinkDialog = false }
        )
    }
    if (showBookmarkDialog) {
        BookmarkManagerDialog(
            bookmarks = doc.bookmarks,
            onAdd = { wordVm.addBookmark(it) },
            onJump = { wordVm.jumpToBookmark(it) },
            onDelete = { wordVm.deleteBookmark(it) },
            onDismiss = { showBookmarkDialog = false }
        )
    }
    if (showCrossRefDialog) {
        CrossReferenceDialog(
            doc = doc,
            onInsertRef = { wordVm.insertCrossReference(it) },
            onDismiss = { showCrossRefDialog = false }
        )
    }
    if (showSignatureDialog) {
        SignatureLineDialog(
            onInsert = { s, r, e -> wordVm.insertSignatureLine(s, r, e) },
            onDismiss = { showSignatureDialog = false }
        )
    }
    if (showDateTimeDialog) {
        DateTimePickerDialog(
            onSelectFormat = { pat, bn -> wordVm.insertDateTimeFormatted(pat, bn) },
            onDismiss = { showDateTimeDialog = false }
        )
    }
    if (showWatermarkDialog) {
        SimpleTextInputDialog(
            "Document Watermark",
            "Watermark Text (leave blank to disable)",
            doc.sections.firstOrNull()?.watermark?.text ?: "CONFIDENTIAL",
            { txt -> wordVm.updatePrimarySection { it.copy(watermark = it.watermark.copy(enabled = txt.isNotBlank(), text = txt)) } }
        ) { showWatermarkDialog = false }
    }
    if (showPageSizeDialog) {
        PageSizePickerDialog(
            currentSize = doc.sections.firstOrNull()?.pageSize ?: PageSize.A4,
            onSelect = { sz, w, h ->
                wordVm.updatePrimarySection { it.copy(pageSize = sz, customWidthPt = w, customHeightPt = h) }
            },
            onDismiss = { showPageSizeDialog = false }
        )
    }
    if (showCitationDialog) {
        SimpleTextInputDialog(
            title = "Insert Academic Citation",
            label = "Author, Year, Title",
            onConfirm = { raw ->
                val parts = raw.split(",").map { it.trim() }
                wordVm.addCitation(parts.getOrElse(0) { "Author" }, parts.getOrElse(2) { "Reference" }, parts.getOrElse(1) { "2026" }, "Local Press", "APA")
            },
            onDismiss = { showCitationDialog = false }
        )
    }
    if (noteDialogMode.first) {
        val isEnd = noteDialogMode.second
        SimpleTextInputDialog(if (isEnd) "Insert Endnote" else "Insert Footnote", "Note Text", "", {
            if (isEnd) wordVm.addEndnote(it) else wordVm.addFootnote(it)
        }) { noteDialogMode = false to false }
    }
    if (showCommentDialog) {
        SimpleTextInputDialog("Add Review Comment", "Comment", "", { wordVm.addComment(it) }) { showCommentDialog = false }
    }
    if (showSpellDialog) {
        SpellAndThesaurusDialog(spellIssues, { issue, fix -> wordVm.applySpellFix(issue, fix) }) { showSpellDialog = false }
    }
    if (showSecurityDialog) {
        SimpleTextInputDialog("Protect Document with Password", "AES-256 Encryption Password", "", { pw ->
            if (pw.isNotBlank()) wordVm.setPasswordProtection(pw, allFonts)
        }) { showSecurityDialog = false }
    }
    if (showVersionHistory) {
        VersionHistoryDialog(
            versions = versions,
            onRestore = { ver ->
                wordVm.saveDocument(allFonts)
                officeVm.repo.let { r ->
                    coroutineScope.launch {
                        r.loadVersionSnapshot(ver)?.let { wordVm.loadDocument(it) }
                    }
                }
            },
            onSaveSnapshot = { lbl -> wordVm.saveDocument(allFonts, labelVersion = lbl) },
            onDismiss = { showVersionHistory = false }
        )
    }
    editingShape?.let { shp ->
        SimpleTextInputDialog(
            title = "Edit Shape Text",
            label = "Shape Content",
            initialValue = shp.text,
            onConfirm = { newTxt -> wordVm.updateShapeBlock(shp.id) { it.copy(text = newTxt) } },
            onDismiss = { editingShape = null }
        )
    }

    if (showParagraphDialog) {
        val para = currentPara ?: ParagraphBlock()
        var chosenAlign by remember { mutableStateOf(para.alignment) }
        var chosenSpacing by remember { mutableStateOf(para.lineSpacing) }
        var spaceAfter by remember { mutableStateOf(para.spaceAfterPt) }
        AlertDialog(
            onDismissRequest = { showParagraphDialog = false },
            title = { Text("Paragraph") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("Alignment", fontSize = 12.sp)
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        TextAlignMode.entries.forEach { mode ->
                            FilterChip(
                                selected = chosenAlign == mode,
                                onClick = { chosenAlign = mode },
                                label = { Text(mode.name.lowercase().replaceFirstChar { it.uppercase() }, fontSize = 11.sp) }
                            )
                        }
                    }
                    Text("Line Spacing: ${chosenSpacing}x", fontSize = 12.sp)
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        listOf(1.0f, 1.15f, 1.5f, 2.0f).forEach { sp ->
                            FilterChip(
                                selected = chosenSpacing == sp,
                                onClick = { chosenSpacing = sp },
                                label = { Text("${sp}x", fontSize = 11.sp) }
                            )
                        }
                    }
                    Text("Space After: ${spaceAfter.toInt()} pt", fontSize = 12.sp)
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        listOf(0f, 6f, 8f, 12f).forEach { pt ->
                            FilterChip(
                                selected = spaceAfter == pt,
                                onClick = { spaceAfter = pt },
                                label = { Text("${pt.toInt()}pt", fontSize = 11.sp) }
                            )
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        wordVm.transformCurrentParagraph {
                            it.copy(alignment = chosenAlign, lineSpacing = chosenSpacing, spaceAfterPt = spaceAfter)
                        }
                        showParagraphDialog = false
                    }
                ) { Text("OK") }
            },
            dismissButton = {
                TextButton(onClick = { showParagraphDialog = false }) { Text("Cancel") }
            }
        )
    }
}
