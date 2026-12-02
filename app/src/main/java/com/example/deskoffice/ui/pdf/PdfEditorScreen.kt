package com.example.deskoffice.ui.pdf

import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.*
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import androidx.compose.ui.platform.LocalContext
import com.example.deskoffice.data.local.DocumentEntity
import com.example.deskoffice.engine.fonts.OfficeFontDescriptor
import com.example.deskoffice.engine.ocr.OcrLanguageMode
import com.example.deskoffice.engine.pdf.PdfTextSpan
import com.example.deskoffice.model.InkPoint
import com.example.deskoffice.model.InkStroke
import com.example.deskoffice.ui.viewmodel.*
import com.example.deskoffice.ui.word.RibbonGroup
import com.example.deskoffice.ui.word.RibbonLargeButton
import com.example.deskoffice.ui.word.RibbonSmallButton
import com.example.deskoffice.ui.word.SimpleTextInputDialog
import com.example.ui.theme.AcrobatRedPrimary
import com.example.ui.theme.AcrobatRedTint

private enum class AcrobatTab(val title: String) {
    READ_VIEW("View & Read"),
    EDIT("Edit PDF"),
    ANNOTATE("Annotate & Sign"),
    ORGANIZE("Organize Pages"),
    OCR_CONVERT("OCR & Convert"),
    PROTECT("Protect & Info")
}

@Composable
fun PdfEditorScreen(
    entity: DocumentEntity,
    password: String?,
    officeVm: OfficeViewModel,
    allFonts: List<OfficeFontDescriptor>,
    onBackHome: () -> Unit,
    pdfVm: PdfEditorViewModel = viewModel()
) {
    LaunchedEffect(entity.id) {
        pdfVm.openPdf(entity, password)
    }
    BackHandler { onBackHome() }

    val pageCount by pdfVm.pageCount.collectAsStateWithLifecycle()
    val pageIndex by pdfVm.currentPageIndex.collectAsStateWithLifecycle()
    val pageBitmap by pdfVm.pageBitmap.collectAsStateWithLifecycle()
    val renderedPages by pdfVm.renderedPages.collectAsStateWithLifecycle()
    val thumbnails by pdfVm.allPageThumbnails.collectAsStateWithLifecycle()
    val passwordRequired by pdfVm.passwordRequired.collectAsStateWithLifecycle()
    val pageDimPt by pdfVm.pageDimensionsPt.collectAsStateWithLifecycle()
    val textSpans by pdfVm.textSpans.collectAsStateWithLifecycle()
    val pageImages by pdfVm.pageImages.collectAsStateWithLifecycle()
    val bookmarks by pdfVm.bookmarks.collectAsStateWithLifecycle()
    val properties by pdfVm.properties.collectAsStateWithLifecycle()
    val searchMatches by pdfVm.searchMatches.collectAsStateWithLifecycle()
    val toolMode by pdfVm.toolMode.collectAsStateWithLifecycle()
    val viewLayout by pdfVm.viewLayout.collectAsStateWithLifecycle()
    val zoomPercent by pdfVm.zoomPercent.collectAsStateWithLifecycle()
    val pdfDarkMode by pdfVm.pdfDarkMode.collectAsStateWithLifecycle()
    val ocrMode by pdfVm.ocrMode.collectAsStateWithLifecycle()
    val ocrResults by pdfVm.ocrResults.collectAsStateWithLifecycle()
    val isBusy by pdfVm.isBusy.collectAsStateWithLifecycle()
    val statusMsg by pdfVm.statusMsg.collectAsStateWithLifecycle()

    val context = LocalContext.current
    var activeTab by remember { mutableStateOf(AcrobatTab.READ_VIEW) }
    var editingSpan by remember { mutableStateOf<PdfTextSpan?>(null) }
    var showAddTextDialog by remember { mutableStateOf(false) }
    var showSearchDialog by remember { mutableStateOf(false) }
    var showPropsDialog by remember { mutableStateOf(false) }
    var showStickyDialog by remember { mutableStateOf<Pair<Float, Float>?>(null) }
    var showStampDialog by remember { mutableStateOf(false) }
    var showEncryptDialog by remember { mutableStateOf(false) }
    var showOcrReviewSheet by remember { mutableStateOf(false) }
    var showImagesDialog by remember { mutableStateOf(false) }
    var showBookmarksDrawer by remember { mutableStateOf(false) }

    val snackbarHost = remember { SnackbarHostState() }
    LaunchedEffect(statusMsg) {
        statusMsg?.let {
            snackbarHost.showSnackbar(it)
            pdfVm.clearStatus()
        }
    }

    val imagePicker = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        uri?.let { pdfVm.insertImage(it) }
    }
    val multiImageToPdfPicker = rememberLauncherForActivityResult(ActivityResultContracts.PickMultipleVisualMedia()) { uris ->
        if (uris.isNotEmpty()) {
            pdfVm.imagesUrisToPdf(uris) { newEntity -> officeVm.openPdfEntity(newEntity) }
        }
    }
    val mergePdfPicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        uri?.let { pdfVm.mergeWithPdfUri(it) }
    }

    Scaffold(
        snackbarHost = { SnackbarHost(snackbarHost) },
        contentWindowInsets = WindowInsets(0, 0, 0, 0)
    ) { padding ->
        Column(modifier = Modifier.fillMaxSize().padding(padding)) {
            // Adobe Acrobat Pro Title Bar
            Surface(color = AcrobatRedPrimary, contentColor = Color.White, modifier = Modifier.fillMaxWidth().statusBarsPadding()) {
                Row(
                    modifier = Modifier.fillMaxWidth().height(48.dp).padding(horizontal = 4.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    IconButton(onClick = onBackHome, modifier = Modifier.testTag("pdf_back_home")) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, "Back to Home", tint = Color.White)
                    }
                    Column(modifier = Modifier.weight(1f)) {
                        Text(entity.title, fontWeight = FontWeight.Bold, fontSize = 14.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Text("Adobe Acrobat Pro Mode • Page ${pageIndex + 1}/$pageCount", fontSize = 10.sp, color = Color.White.copy(alpha = 0.85f))
                    }
                    IconButton(onClick = { showSearchDialog = true }, modifier = Modifier.testTag("pdf_search_btn")) {
                        Icon(Icons.Default.Search, "Search PDF", tint = Color.White)
                    }
                    IconButton(onClick = { showBookmarksDrawer = !showBookmarksDrawer }) {
                        Icon(Icons.Default.Bookmarks, "Bookmarks", tint = Color.White)
                    }
                    IconButton(onClick = { showPropsDialog = true }) {
                        Icon(Icons.Default.Info, "PDF Properties", tint = Color.White)
                    }
                }
            }

            // Acrobat Ribbon Tabs
            Surface(color = MaterialTheme.colorScheme.surface) {
                Row(modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(horizontal = 6.dp, vertical = 4.dp)) {
                    AcrobatTab.entries.forEach { tab ->
                        val sel = tab == activeTab
                        Box(
                            modifier = Modifier
                                .testTag("pdf_tab_${tab.name.lowercase()}")
                                .padding(horizontal = 3.dp)
                                .clip(RoundedCornerShape(4.dp))
                                .background(if (sel) AcrobatRedTint else Color.Transparent)
                                .clickable { activeTab = tab }
                                .padding(horizontal = 10.dp, vertical = 6.dp)
                        ) {
                            Text(
                                tab.title,
                                fontSize = 12.sp,
                                fontWeight = if (sel) FontWeight.Bold else FontWeight.Medium,
                                color = if (sel) AcrobatRedPrimary else MaterialTheme.colorScheme.onSurface
                            )
                        }
                    }
                }
            }
            HorizontalDivider(thickness = 1.dp)

            // Acrobat Ribbon Content
            Surface(color = MaterialTheme.colorScheme.surfaceVariant) {
                Row(modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(4.dp)) {
                    when (activeTab) {
                        AcrobatTab.READ_VIEW -> {
                            RibbonGroup("Page View") {
                                RibbonLargeButton(Icons.Default.CropPortrait, "Single", viewLayout == PdfViewLayout.SINGLE_PAGE) { pdfVm.setViewLayout(PdfViewLayout.SINGLE_PAGE) }
                                RibbonLargeButton(Icons.Default.ViewAgenda, "Continuous", viewLayout == PdfViewLayout.CONTINUOUS) { pdfVm.setViewLayout(PdfViewLayout.CONTINUOUS) }
                                RibbonLargeButton(Icons.Default.AutoStories, "Book View", viewLayout == PdfViewLayout.BOOK_VIEW) { pdfVm.setViewLayout(PdfViewLayout.BOOK_VIEW) }
                                RibbonLargeButton(Icons.Default.FitScreen, "Fit Width", viewLayout == PdfViewLayout.FIT_WIDTH) { pdfVm.setViewLayout(PdfViewLayout.FIT_WIDTH) }
                                RibbonLargeButton(Icons.Default.Fullscreen, "Fit Page", viewLayout == PdfViewLayout.FIT_PAGE) { pdfVm.setViewLayout(PdfViewLayout.FIT_PAGE) }
                                RibbonLargeButton(Icons.Default.DarkMode, "Dark PDF", pdfDarkMode) { pdfVm.toggleDarkMode() }
                            }
                            RibbonGroup("Navigate & Copy") {
                                RibbonLargeButton(Icons.Default.NavigateBefore, "Prev Page") { pdfVm.goToPage(pageIndex - 1) }
                                RibbonLargeButton(Icons.Default.NavigateNext, "Next Page") { pdfVm.goToPage(pageIndex + 1) }
                                RibbonLargeButton(Icons.Default.SelectAll, "Copy\nPage Text") {
                                    pdfVm.setToolMode(PdfToolMode.READ)
                                    val txt = pdfVm.getCurrentPageText()
                                    if (txt.isNotEmpty()) {
                                        val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                                        cm.setPrimaryClip(ClipData.newPlainText("PDF Page Text", txt))
                                    }
                                }
                            }
                        }
                        AcrobatTab.EDIT -> {
                            RibbonGroup("Text Objects") {
                                RibbonLargeButton(Icons.Default.Edit, "Edit Text\nObject", toolMode == PdfToolMode.EDIT_TEXT, testTag = "pdf_edit_text_btn") {
                                    pdfVm.setToolMode(PdfToolMode.EDIT_TEXT)
                                }
                                RibbonLargeButton(Icons.Default.TextFields, "Add Text\nBox", testTag = "pdf_add_text_btn") {
                                    showAddTextDialog = true
                                }
                            }
                            RibbonGroup("Images") {
                                RibbonLargeButton(Icons.Default.AddPhotoAlternate, "Insert\nImage") {
                                    imagePicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
                                }
                                RibbonLargeButton(Icons.Default.ImageSearch, "Manage\nImages (${pageImages.size})") {
                                    showImagesDialog = true
                                }
                            }
                        }
                        AcrobatTab.ANNOTATE -> {
                            RibbonGroup("Markup") {
                                RibbonLargeButton(Icons.Default.Highlight, "Highlight", toolMode == PdfToolMode.HIGHLIGHT) { pdfVm.setToolMode(PdfToolMode.HIGHLIGHT) }
                                RibbonLargeButton(Icons.Default.FormatUnderlined, "Underline", toolMode == PdfToolMode.UNDERLINE) { pdfVm.setToolMode(PdfToolMode.UNDERLINE) }
                                RibbonLargeButton(Icons.Default.StrikethroughS, "Strikeout", toolMode == PdfToolMode.STRIKEOUT) { pdfVm.setToolMode(PdfToolMode.STRIKEOUT) }
                                RibbonLargeButton(Icons.Default.AutoFixOff, "Eraser", toolMode == PdfToolMode.ERASER) { pdfVm.setToolMode(PdfToolMode.ERASER) }
                            }
                            RibbonGroup("Draw & Sign") {
                                RibbonLargeButton(Icons.Default.Draw, "Freehand\nPen", toolMode == PdfToolMode.PEN) { pdfVm.setToolMode(PdfToolMode.PEN) }
                                RibbonLargeButton(Icons.Default.Brush, "Marker", toolMode == PdfToolMode.MARKER) { pdfVm.setToolMode(PdfToolMode.MARKER) }
                                RibbonLargeButton(Icons.Default.StickyNote2, "Sticky\nNote", toolMode == PdfToolMode.STICKY_NOTE) { pdfVm.setToolMode(PdfToolMode.STICKY_NOTE) }
                                RibbonLargeButton(Icons.Default.Verified, "Stamp /\nSignature", testTag = "pdf_stamp_btn") { showStampDialog = true }
                            }
                        }
                        AcrobatTab.ORGANIZE -> {
                            RibbonGroup("Pages") {
                                RibbonLargeButton(Icons.Default.NoteAdd, "Blank\nPage") { pdfVm.addBlankPage() }
                                RibbonLargeButton(Icons.Default.ContentCopy, "Duplicate") { pdfVm.duplicateCurrentPage() }
                                RibbonLargeButton(Icons.Default.RotateRight, "Rotate 90°", testTag = "pdf_rotate_btn") { pdfVm.rotateCurrentPage(90) }
                                RibbonLargeButton(Icons.Default.ArrowBack, "Move\nLeft") { pdfVm.movePage(pageIndex, pageIndex - 1) }
                                RibbonLargeButton(Icons.Default.ArrowForward, "Move\nRight") { pdfVm.movePage(pageIndex, pageIndex + 1) }
                                RibbonLargeButton(Icons.Default.Delete, "Delete\nPage") { pdfVm.deleteCurrentPage() }
                                RibbonLargeButton(Icons.Default.Crop, "Crop\nMargin") { pdfVm.cropPage(24f) }
                            }
                            RibbonGroup("Combine & Split") {
                                RibbonLargeButton(Icons.Default.CallSplit, "Split\nPages") { pdfVm.splitIntoSinglePages() }
                                RibbonLargeButton(Icons.Default.Merge, "Merge\nPDF") { mergePdfPicker.launch(arrayOf("application/pdf")) }
                            }
                        }
                        AcrobatTab.OCR_CONVERT -> {
                            RibbonGroup("Offline OCR") {
                                RibbonLargeButton(Icons.Default.DocumentScanner, "OCR This\nPage", testTag = "pdf_ocr_page_btn") {
                                    pdfVm.runOcrCurrentPage()
                                    showOcrReviewSheet = true
                                }
                                RibbonLargeButton(Icons.Default.AutoAwesomeMotion, "Batch OCR\nAll Pages") {
                                    pdfVm.runBatchOcrAllPages()
                                    showOcrReviewSheet = true
                                }
                                Column {
                                    RibbonSmallButton(Icons.Default.Language, ocrMode.label) {
                                        val next = when (ocrMode) {
                                            OcrLanguageMode.MIXED -> OcrLanguageMode.BENGALI
                                            OcrLanguageMode.BENGALI -> OcrLanguageMode.ENGLISH
                                            OcrLanguageMode.ENGLISH -> OcrLanguageMode.MIXED
                                        }
                                        pdfVm.setOcrMode(next)
                                    }
                                    RibbonSmallButton(Icons.Default.RateReview, "Review OCR (${ocrResults.size})") { showOcrReviewSheet = true }
                                }
                            }
                            RibbonGroup("Convert PDF") {
                                RibbonLargeButton(Icons.Default.Description, "PDF ->\nDOCX", testTag = "pdf_to_docx_btn") {
                                    pdfVm.convertPdfToDocx { officeVm.openEntity(it) }
                                }
                                RibbonLargeButton(Icons.Default.TextSnippet, "PDF ->\nTXT") { pdfVm.exportPdfToTextOrRtf(false) }
                                RibbonLargeButton(Icons.Default.Article, "PDF ->\nRTF") { pdfVm.exportPdfToTextOrRtf(true) }
                                RibbonLargeButton(Icons.Default.Image, "Page ->\nPNG") { pdfVm.exportPageAsPng() }
                                RibbonLargeButton(Icons.Default.PhotoLibrary, "Images ->\nPDF") {
                                    multiImageToPdfPicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
                                }
                            }
                        }
                        AcrobatTab.PROTECT -> {
                            RibbonGroup("Security & Properties") {
                                RibbonLargeButton(Icons.Default.Lock, "Encrypt\nPDF") { showEncryptDialog = true }
                                RibbonLargeButton(Icons.Default.VerifiedUser, "Digital\nSeal") { showStampDialog = true }
                                RibbonLargeButton(Icons.Default.Info, "Properties") { showPropsDialog = true }
                            }
                        }
                    }
                }
            }
            HorizontalDivider(thickness = 1.dp)

            if (isBusy) LinearProgressIndicator(modifier = Modifier.fillMaxWidth(), color = AcrobatRedPrimary)

            // Main PDF Workspace
            Box(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .background(if (pdfDarkMode) Color(0xFF141414) else Color(0xFFE0E0E0))
            ) {
                Row(modifier = Modifier.fillMaxSize()) {
                    if (showBookmarksDrawer) {
                        Surface(modifier = Modifier.width(170.dp).fillMaxHeight(), tonalElevation = 3.dp) {
                            Column(modifier = Modifier.padding(8.dp)) {
                                Text("Bookmarks", fontWeight = FontWeight.Bold, fontSize = 13.sp, color = AcrobatRedPrimary)
                                Spacer(Modifier.height(6.dp))
                                if (bookmarks.isEmpty()) {
                                    Text("No outline bookmarks in this PDF.", fontSize = 11.sp, color = Color.Gray)
                                } else {
                                    bookmarks.forEach { bm ->
                                        Text(
                                            "${bm.title} (p.${bm.pageIndex + 1})",
                                            fontSize = 11.sp,
                                            modifier = Modifier.fillMaxWidth().clickable { pdfVm.goToPage(bm.pageIndex) }.padding(vertical = 6.dp)
                                        )
                                    }
                                }
                            }
                        }
                    }

                    // Page Canvas (supporting Single, Continuous, Book/Two-Page, Fit Width, Fit Page)
                    BoxWithConstraints(
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxHeight()
                            .verticalScroll(rememberScrollState())
                            .horizontalScroll(rememberScrollState())
                            .pointerInput(Unit) {
                                detectTransformGestures { _, _, zoom, _ ->
                                    if (zoom != 1f) pdfVm.setZoom((pdfVm.zoomPercent.value * zoom).toInt())
                                }
                            }
                            .padding(16.dp),
                        contentAlignment = Alignment.TopCenter
                    ) {
                        val invertFilter = if (pdfDarkMode) ColorFilter.colorMatrix(ColorMatrix(floatArrayOf(
                            -1f, 0f, 0f, 0f, 255f,
                            0f, -1f, 0f, 0f, 255f,
                            0f, 0f, -1f, 0f, 255f,
                            0f, 0f, 0f, 1f, 0f
                        ))) else null

                        val availW = (maxWidth - 32.dp).coerceAtLeast(240.dp)
                        val availH = (maxHeight - 32.dp).coerceAtLeast(320.dp)

                        when (viewLayout) {
                            PdfViewLayout.CONTINUOUS -> {
                                Column(verticalArrangement = Arrangement.spacedBy(14.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                                    for (pIdx in 0 until pageCount) {
                                        val bmp = renderedPages[pIdx] ?: thumbnails.getOrNull(pIdx)
                                        if (bmp != null) {
                                            val dispW = (340f * zoomPercent / 100f).dp
                                            val aspect = bmp.height.toFloat() / bmp.width.coerceAtLeast(1)
                                            val dispH = dispW * aspect
                                            Box(
                                                modifier = Modifier
                                                    .width(dispW)
                                                    .height(dispH)
                                                    .shadow(6.dp)
                                                    .border(if (pIdx == pageIndex) 2.dp else 0.dp, if (pIdx == pageIndex) AcrobatRedPrimary else Color.Transparent)
                                                    .background(Color.White)
                                                    .clickable { pdfVm.goToPage(pIdx) }
                                            ) {
                                                Image(
                                                    bitmap = bmp.asImageBitmap(),
                                                    contentDescription = "PDF Page ${pIdx + 1}",
                                                    contentScale = ContentScale.FillBounds,
                                                    colorFilter = invertFilter,
                                                    modifier = Modifier.fillMaxSize()
                                                )
                                                Text(
                                                    "Page ${pIdx + 1}",
                                                    fontSize = 9.sp,
                                                    color = Color.White,
                                                    modifier = Modifier.align(Alignment.BottomEnd).padding(6.dp).background(Color(0x88000000), RoundedCornerShape(4.dp)).padding(horizontal = 5.dp, vertical = 2.dp)
                                                )
                                            }
                                        }
                                    }
                                }
                            }
                            PdfViewLayout.TWO_PAGE, PdfViewLayout.BOOK_VIEW -> {
                                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.Top) {
                                    listOf(pageIndex, pageIndex + 1).filter { it in 0 until pageCount }.forEach { pIdx ->
                                        val bmp = renderedPages[pIdx] ?: if (pIdx == pageIndex) pageBitmap else thumbnails.getOrNull(pIdx)
                                        if (bmp != null) {
                                            val spreadW = (240f * zoomPercent / 100f).dp
                                            val aspect = bmp.height.toFloat() / bmp.width.coerceAtLeast(1)
                                            Box(
                                                modifier = Modifier
                                                    .width(spreadW)
                                                    .height(spreadW * aspect)
                                                    .shadow(5.dp)
                                                    .border(if (pIdx == pageIndex) 2.dp else 0.dp, if (pIdx == pageIndex) AcrobatRedPrimary else Color.Transparent)
                                                    .background(Color.White)
                                                    .clickable { pdfVm.goToPage(pIdx) }
                                            ) {
                                                Image(
                                                    bitmap = bmp.asImageBitmap(),
                                                    contentDescription = "PDF Page ${pIdx + 1}",
                                                    contentScale = ContentScale.FillBounds,
                                                    colorFilter = invertFilter,
                                                    modifier = Modifier.fillMaxSize()
                                                )
                                            }
                                        }
                                    }
                                }
                            }
                            else -> {
                                val bmp = pageBitmap
                                if (bmp != null) {
                                    val aspect = bmp.height.toFloat() / bmp.width.coerceAtLeast(1)
                                    val dispW = when (viewLayout) {
                                        PdfViewLayout.FIT_WIDTH -> availW
                                        PdfViewLayout.FIT_PAGE -> {
                                            val maxWByH = availH / aspect.coerceAtLeast(0.2f)
                                            minOf(availW, maxWByH)
                                        }
                                        else -> (340f * zoomPercent / 100f).dp
                                    }
                                    val dispH = dispW * aspect

                                    Box(
                                        modifier = Modifier
                                            .width(dispW)
                                            .height(dispH)
                                            .shadow(6.dp)
                                            .background(Color.White)
                                            .pointerInput(toolMode, pageIndex) {
                                                detectTapGestures { offset ->
                                                    val scaleX = pageDimPt.first / size.width.toFloat().coerceAtLeast(1f)
                                                    val scaleY = pageDimPt.second / size.height.toFloat().coerceAtLeast(1f)
                                                    val tapXPt = offset.x * scaleX
                                                    val tapYPt = offset.y * scaleY

                                                    when (toolMode) {
                                                        PdfToolMode.STICKY_NOTE -> showStickyDialog = tapXPt to tapYPt
                                                        PdfToolMode.ERASER -> pdfVm.eraseAnnotationAt(tapXPt, tapYPt)
                                                        PdfToolMode.EDIT_TEXT, PdfToolMode.HIGHLIGHT, PdfToolMode.UNDERLINE, PdfToolMode.STRIKEOUT -> {
                                                            val hit = textSpans.firstOrNull { sp ->
                                                                tapXPt in (sp.xPt - 6f)..(sp.xPt + sp.widthPt + 6f) &&
                                                                    tapYPt in (sp.yPt - 6f)..(sp.yPt + sp.heightPt + 6f)
                                                            }
                                                            if (hit != null) {
                                                                when (toolMode) {
                                                                    PdfToolMode.EDIT_TEXT -> editingSpan = hit
                                                                    PdfToolMode.HIGHLIGHT -> pdfVm.annotateSpan(hit, "Highlight", 0xFFFFEB3B)
                                                                    PdfToolMode.UNDERLINE -> pdfVm.annotateSpan(hit, "Underline", 0xFF185ABD)
                                                                    PdfToolMode.STRIKEOUT -> pdfVm.annotateSpan(hit, "StrikeOut", 0xFFB30B00)
                                                                    else -> Unit
                                                                }
                                                            }
                                                        }
                                                        PdfToolMode.READ -> {
                                                            val hit = textSpans.firstOrNull { sp ->
                                                                tapXPt in (sp.xPt - 4f)..(sp.xPt + sp.widthPt + 4f) &&
                                                                    tapYPt in (sp.yPt - 4f)..(sp.yPt + sp.heightPt + 4f)
                                                            }
                                                            if (hit != null) {
                                                                val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                                                                cm.setPrimaryClip(ClipData.newPlainText("PDF Text", hit.text))
                                                            }
                                                        }
                                                        else -> Unit
                                                    }
                                                }
                                            }
                                    ) {
                                        Image(
                                            bitmap = bmp.asImageBitmap(),
                                            contentDescription = "PDF Page ${pageIndex + 1}",
                                            contentScale = ContentScale.FillBounds,
                                            colorFilter = invertFilter,
                                            modifier = Modifier.fillMaxSize()
                                        )

                                        // Show subtle bounding guides around editable text objects when Edit Text mode is active
                                        if (toolMode == PdfToolMode.EDIT_TEXT) {
                                            Canvas(modifier = Modifier.fillMaxSize()) {
                                                val sx = size.width / pageDimPt.first.coerceAtLeast(1f)
                                                val sy = size.height / pageDimPt.second.coerceAtLeast(1f)
                                                textSpans.forEach { sp ->
                                                    drawRect(
                                                        color = Color(0x55185ABD),
                                                        topLeft = androidx.compose.ui.geometry.Offset(sp.xPt * sx, sp.yPt * sy),
                                                        size = androidx.compose.ui.geometry.Size(sp.widthPt * sx, sp.heightPt * sy),
                                                        style = Stroke(width = 1.2f)
                                                    )
                                                }
                                            }
                                        }

                                        // Freehand Pen/Marker overlay
                                        if (toolMode == PdfToolMode.PEN || toolMode == PdfToolMode.MARKER) {
                                            var pts by remember { mutableStateOf<List<InkPoint>>(emptyList()) }
                                            Canvas(
                                                modifier = Modifier
                                                    .fillMaxSize()
                                                    .pointerInput(toolMode) {
                                                        detectDragGestures(
                                                            onDragStart = { o -> pts = listOf(InkPoint(o.x, o.y)) },
                                                            onDrag = { ch, _ -> ch.consume(); pts = pts + InkPoint(ch.position.x, ch.position.y) },
                                                            onDragEnd = {
                                                                if (pts.size >= 2) {
                                                                    pdfVm.commitInkStrokes(
                                                                        listOf(InkStroke(points = pts, colorHex = if (toolMode == PdfToolMode.MARKER) 0xFFFFD500 else 0xFFB30B00, strokeWidth = if (toolMode == PdfToolMode.MARKER) 14f else 3f, isHighlighter = toolMode == PdfToolMode.MARKER)),
                                                                        size.width.toFloat(),
                                                                        size.height.toFloat()
                                                                    )
                                                                }
                                                                pts = emptyList()
                                                            }
                                                        )
                                                    }
                                            ) {
                                                if (pts.size >= 2) {
                                                    val path = Path().apply {
                                                        moveTo(pts.first().x, pts.first().y)
                                                        pts.drop(1).forEach { lineTo(it.x, it.y) }
                                                    }
                                                    drawPath(path, color = if (toolMode == PdfToolMode.MARKER) Color(0x66FFD500) else AcrobatRedPrimary, style = Stroke(width = if (toolMode == PdfToolMode.MARKER) 14f else 3f))
                                                }
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }

            // Thumbnail Page Strip & Status Footer
            if (thumbnails.isNotEmpty()) {
                LazyRow(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(64.dp)
                        .background(MaterialTheme.colorScheme.surfaceVariant)
                        .padding(horizontal = 8.dp, vertical = 4.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    itemsIndexed(thumbnails) { idx, thumb ->
                        val sel = idx == pageIndex
                        Box(
                            modifier = Modifier
                                .width(44.dp)
                                .fillMaxHeight()
                                .border(if (sel) 2.dp else 1.dp, if (sel) AcrobatRedPrimary else Color.Gray, RoundedCornerShape(3.dp))
                                .clickable { pdfVm.goToPage(idx) },
                            contentAlignment = Alignment.Center
                        ) {
                            if (thumb != null) {
                                Image(bitmap = thumb.asImageBitmap(), contentDescription = "Page ${idx + 1}", contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
                            }
                            Text("${idx + 1}", fontSize = 10.sp, fontWeight = FontWeight.Bold, color = Color.White, modifier = Modifier.background(Color(0x88000000)).padding(horizontal = 3.dp))
                        }
                    }
                }
            }

            Surface(
                color = MaterialTheme.colorScheme.surface,
                modifier = Modifier.fillMaxWidth().navigationBarsPadding()
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 10.dp, vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text("Tool: ${toolMode.label}", fontSize = 11.sp, fontWeight = FontWeight.Medium)
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        IconButton(onClick = { pdfVm.setZoom(zoomPercent - 20) }, modifier = Modifier.size(28.dp)) {
                            Icon(Icons.Default.ZoomOut, "Zoom Out", modifier = Modifier.size(16.dp))
                        }
                        Text("$zoomPercent%", fontSize = 11.sp)
                        IconButton(onClick = { pdfVm.setZoom(zoomPercent + 20) }, modifier = Modifier.size(28.dp)) {
                            Icon(Icons.Default.ZoomIn, "Zoom In", modifier = Modifier.size(16.dp))
                        }
                    }
                }
            }
        }
    }

    // --- Acrobat Dialogs ---
    if (passwordRequired) {
        SimpleTextInputDialog(
            title = "Protected PDF",
            label = "Enter PDF Password",
            initialValue = "",
            onConfirm = { pw -> pdfVm.submitPassword(pw) },
            onDismiss = { onBackHome() }
        )
    }

    val pdfFontChoices = remember(allFonts) {
        listOf("Noto Sans Bengali", "SolaimanLipi", "Calibri", "Arial", "Times New Roman", "Courier New") +
            allFonts.filter { !it.isBuiltIn && it.embeddable }.map { it.displayName }
    }

    editingSpan?.let { sp ->
        var text by remember(sp.id) { mutableStateOf(sp.text) }
        var fontSize by remember(sp.id) { mutableStateOf(sp.fontSizePt.toInt().toString()) }
        var rotDeg by remember(sp.id) { mutableStateOf("0") }
        var selectedFont by remember(sp.id) { mutableStateOf("Noto Sans Bengali") }
        AlertDialog(
            onDismissRequest = { editingSpan = null },
            title = { Text("Edit PDF Text Object") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(value = text, onValueChange = { text = it }, label = { Text("Text Content") })
                    Row(modifier = Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                        pdfFontChoices.distinct().forEach { fn ->
                            FilterChip(selected = selectedFont == fn, onClick = { selectedFont = fn }, label = { Text(fn, fontSize = 10.sp) })
                        }
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        OutlinedTextField(value = fontSize, onValueChange = { fontSize = it }, label = { Text("Size pt") }, modifier = Modifier.weight(1f))
                        OutlinedTextField(value = rotDeg, onValueChange = { rotDeg = it }, label = { Text("Rotate°") }, modifier = Modifier.weight(1f))
                    }
                }
            },
            confirmButton = {
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    TextButton(onClick = {
                        pdfVm.editOrDeleteSpan(sp, null, selectedFont, sp.fontSizePt, 0xFF000000, sp.xPt, sp.yPt, 0f, allFonts)
                        editingSpan = null
                    }) { Text("Delete", color = AcrobatRedPrimary) }
                    Button(onClick = {
                        pdfVm.editOrDeleteSpan(
                            sp, text, selectedFont,
                            fontSize.toFloatOrNull() ?: sp.fontSizePt,
                            0xFF1A1A1A, sp.xPt, sp.yPt, rotDeg.toFloatOrNull() ?: 0f, allFonts
                        )
                        editingSpan = null
                    }) { Text("Update Object") }
                }
            },
            dismissButton = { TextButton(onClick = { editingSpan = null }) { Text("Cancel") } }
        )
    }

    if (showAddTextDialog) {
        var txt by remember { mutableStateOf("") }
        var xStr by remember { mutableStateOf("72") }
        var yStr by remember { mutableStateOf("120") }
        var selectedFont by remember { mutableStateOf("Noto Sans Bengali") }
        AlertDialog(
            onDismissRequest = { showAddTextDialog = false },
            title = { Text("Add Text Box to PDF") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    OutlinedTextField(value = txt, onValueChange = { txt = it }, label = { Text("Text (English or বাংলা)") })
                    Row(modifier = Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                        pdfFontChoices.distinct().forEach { fn ->
                            FilterChip(selected = selectedFont == fn, onClick = { selectedFont = fn }, label = { Text(fn, fontSize = 10.sp) })
                        }
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        OutlinedTextField(value = xStr, onValueChange = { xStr = it }, label = { Text("X pt") }, modifier = Modifier.weight(1f))
                        OutlinedTextField(value = yStr, onValueChange = { yStr = it }, label = { Text("Y pt") }, modifier = Modifier.weight(1f))
                    }
                }
            },
            confirmButton = {
                Button(onClick = {
                    pdfVm.addTextBox(txt, xStr.toFloatOrNull() ?: 72f, yStr.toFloatOrNull() ?: 120f, selectedFont, 14f, 0xFF1A1A1A, 0f, allFonts)
                    showAddTextDialog = false
                }) { Text("Place Text") }
            },
            dismissButton = { TextButton(onClick = { showAddTextDialog = false }) { Text("Cancel") } }
        )
    }

    if (showSearchDialog) {
        var query by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { showSearchDialog = false },
            title = { Text("Search PDF Text") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        OutlinedTextField(value = query, onValueChange = { query = it }, label = { Text("Keyword") }, modifier = Modifier.weight(1f))
                        Button(onClick = { pdfVm.search(query) }) { Text("Find") }
                    }
                    searchMatches.take(8).forEach { m ->
                        Text(
                            "Page ${m.pageIndex + 1}: ${m.snippet}",
                            fontSize = 12.sp,
                            modifier = Modifier.fillMaxWidth().clickable { pdfVm.goToPage(m.pageIndex); showSearchDialog = false }.padding(vertical = 4.dp)
                        )
                    }
                }
            },
            confirmButton = { TextButton(onClick = { showSearchDialog = false }) { Text("Close") } }
        )
    }

    if (showPropsDialog) {
        val p = properties
        AlertDialog(
            onDismissRequest = { showPropsDialog = false },
            title = { Text("PDF Document Properties") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text("Title: ${p?.title ?: entity.title}")
                    Text("Author: ${p?.author ?: "Unknown"}")
                    Text("Pages: ${p?.pageCount ?: pageCount}")
                    Text("Encrypted: ${if (p?.isEncrypted == true) "Yes (AES/RC4)" else "No"}")
                    Text("Digital Seal: ${p?.digitalSignatureSeal?.take(16) ?: "Not signed"}")
                    Text("Size: ${(p?.fileSizeBytes ?: entity.sizeBytes) / 1024} KB")
                }
            },
            confirmButton = { TextButton(onClick = { showPropsDialog = false }) { Text("OK") } }
        )
    }

    showStickyDialog?.let { (x, y) ->
        SimpleTextInputDialog("Add Sticky Note", "Comment", "", {
            pdfVm.addStickyNote(x, y, it)
        }) { showStickyDialog = null }
    }

    if (showStampDialog) {
        var stamp by remember { mutableStateOf("APPROVED") }
        var signer by remember { mutableStateOf("Authorized Officer") }
        AlertDialog(
            onDismissRequest = { showStampDialog = false },
            title = { Text("Apply Stamp & Digital Signature Seal") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                        listOf("APPROVED", "CONFIDENTIAL", "DRAFT").forEach { s ->
                            FilterChip(selected = stamp == s, onClick = { stamp = s }, label = { Text(s, fontSize = 10.sp) })
                        }
                    }
                    OutlinedTextField(value = signer, onValueChange = { signer = it }, label = { Text("Signer Name") })
                }
            },
            confirmButton = {
                Button(onClick = { pdfVm.applyStampAndSignature(stamp, signer); showStampDialog = false }) { Text("Sign & Stamp") }
            },
            dismissButton = { TextButton(onClick = { showStampDialog = false }) { Text("Cancel") } }
        )
    }

    if (showEncryptDialog) {
        SimpleTextInputDialog("Encrypt PDF with Password", "Enter Protection Password", "", { pw ->
            if (pw.isNotBlank()) pdfVm.encryptPdf(pw)
        }) { showEncryptDialog = false }
    }

    if (showImagesDialog) {
        AlertDialog(
            onDismissRequest = { showImagesDialog = false },
            title = { Text("Images on Page ${pageIndex + 1}") },
            text = {
                if (pageImages.isEmpty()) Text("No embedded images found on this page.")
                else Column {
                    pageImages.forEach { img ->
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                            Text("${img.name} (${img.widthPx}×${img.heightPx})")
                            TextButton(onClick = { pdfVm.deleteImage(img.name) }) { Text("Delete", color = AcrobatRedPrimary) }
                        }
                    }
                }
            },
            confirmButton = { TextButton(onClick = { showImagesDialog = false }) { Text("Close") } }
        )
    }

    if (showOcrReviewSheet) {
        AlertDialog(
            onDismissRequest = { showOcrReviewSheet = false },
            title = { Text("Offline OCR Results (${ocrMode.label})") },
            text = {
                Column(modifier = Modifier.heightIn(max = 340.dp).verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    if (ocrResults.isEmpty()) {
                        Text("Running offline OCR... or no text detected yet.")
                    } else {
                        ocrResults.forEach { res ->
                            Text("Page ${res.pageNumber} (${res.blocks.size} blocks)", fontWeight = FontWeight.Bold, fontSize = 12.sp)
                            OutlinedTextField(
                                value = res.fullText,
                                onValueChange = { pdfVm.updateOcrPageText(res.pageNumber, it) },
                                label = { Text("Review & Correct Recognized Text") },
                                modifier = Modifier.fillMaxWidth(),
                                minLines = 4
                            )
                        }
                    }
                }
            },
            confirmButton = {
                Button(onClick = {
                    pdfVm.createSearchablePdfFromOcr(allFonts) { newEntity ->
                        showOcrReviewSheet = false
                        officeVm.openPdfEntity(newEntity)
                    }
                }) { Text("Create Searchable PDF") }
            },
            dismissButton = { TextButton(onClick = { showOcrReviewSheet = false }) { Text("Close") } }
        )
    }
}
