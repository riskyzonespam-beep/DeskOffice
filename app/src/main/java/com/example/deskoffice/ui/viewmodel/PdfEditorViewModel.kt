package com.example.deskoffice.ui.viewmodel

import android.app.Application
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.RectF
import android.net.Uri
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.deskoffice.DeskOfficeApplication
import com.example.deskoffice.data.local.DocumentEntity
import com.example.deskoffice.engine.fonts.OfficeFontDescriptor
import com.example.deskoffice.engine.ocr.OcrLanguageMode
import com.example.deskoffice.engine.ocr.OcrPageResult
import com.example.deskoffice.engine.pdf.PdfBookmarkNode
import com.example.deskoffice.engine.pdf.PdfImageItem
import com.example.deskoffice.engine.pdf.PdfProperties
import com.example.deskoffice.engine.pdf.PdfSearchMatch
import com.example.deskoffice.engine.pdf.PdfTextSpan
import com.example.deskoffice.model.InkStroke
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.launch
import java.io.File
import java.io.FileOutputStream

enum class PdfViewLayout(val label: String) {
    SINGLE_PAGE("Single Page"),
    CONTINUOUS("Continuous"),
    TWO_PAGE("Two Page"),
    BOOK_VIEW("Book View"),
    FIT_WIDTH("Fit Width"),
    FIT_PAGE("Fit Page")
}

enum class PdfToolMode(val label: String) {
    READ("Select / Read"),
    EDIT_TEXT("Edit Text"),
    ADD_TEXT("Add Text Box"),
    IMAGE_EDIT("Edit Images"),
    HIGHLIGHT("Highlight"),
    UNDERLINE("Underline"),
    STRIKEOUT("Strikethrough"),
    PEN("Freehand Pen"),
    MARKER("Marker"),
    ERASER("Eraser"),
    STICKY_NOTE("Sticky Note"),
    STAMP("Stamp / Sign"),
    OCR("Offline OCR"),
    ORGANIZE_PAGES("Organize Pages")
}

class PdfEditorViewModel(application: Application) : AndroidViewModel(application) {
    private val app = application as DeskOfficeApplication
    private val repo = app.repository
    private val pdfEngine = app.pdfEngine
    private val ocrEngine = app.ocrEngine

    private val _pdfEntity = MutableStateFlow<DocumentEntity?>(null)
    val pdfEntity: StateFlow<DocumentEntity?> = _pdfEntity.asStateFlow()

    private val _pdfFile = MutableStateFlow<File?>(null)
    private var currentPassword: String? = null

    private val _pageCount = MutableStateFlow(1)
    val pageCount: StateFlow<Int> = _pageCount.asStateFlow()

    private val _currentPageIndex = MutableStateFlow(0)
    val currentPageIndex: StateFlow<Int> = _currentPageIndex.asStateFlow()

    private val _pageBitmap = MutableStateFlow<Bitmap?>(null)
    val pageBitmap: StateFlow<Bitmap?> = _pageBitmap.asStateFlow()

    private val _renderedPages = MutableStateFlow<Map<Int, Bitmap>>(emptyMap())
    val renderedPages: StateFlow<Map<Int, Bitmap>> = _renderedPages.asStateFlow()

    private val _allPageThumbnails = MutableStateFlow<List<Bitmap?>>(emptyList())
    val allPageThumbnails: StateFlow<List<Bitmap?>> = _allPageThumbnails.asStateFlow()

    private val _passwordRequired = MutableStateFlow(false)
    val passwordRequired: StateFlow<Boolean> = _passwordRequired.asStateFlow()

    private val _pageDimensionsPt = MutableStateFlow(595f to 842f)
    val pageDimensionsPt: StateFlow<Pair<Float, Float>> = _pageDimensionsPt.asStateFlow()

    private val _textSpans = MutableStateFlow<List<PdfTextSpan>>(emptyList())
    val textSpans: StateFlow<List<PdfTextSpan>> = _textSpans.asStateFlow()

    private val _pageImages = MutableStateFlow<List<PdfImageItem>>(emptyList())
    val pageImages: StateFlow<List<PdfImageItem>> = _pageImages.asStateFlow()

    private val _bookmarks = MutableStateFlow<List<PdfBookmarkNode>>(emptyList())
    val bookmarks: StateFlow<List<PdfBookmarkNode>> = _bookmarks.asStateFlow()

    private val _properties = MutableStateFlow<PdfProperties?>(null)
    val properties: StateFlow<PdfProperties?> = _properties.asStateFlow()

    private val _searchMatches = MutableStateFlow<List<PdfSearchMatch>>(emptyList())
    val searchMatches: StateFlow<List<PdfSearchMatch>> = _searchMatches.asStateFlow()

    private val _toolMode = MutableStateFlow(PdfToolMode.READ)
    val toolMode: StateFlow<PdfToolMode> = _toolMode.asStateFlow()

    private val _viewLayout = MutableStateFlow(PdfViewLayout.SINGLE_PAGE)
    val viewLayout: StateFlow<PdfViewLayout> = _viewLayout.asStateFlow()

    private val _zoomPercent = MutableStateFlow(100)
    val zoomPercent: StateFlow<Int> = _zoomPercent.asStateFlow()

    private val _pdfDarkMode = MutableStateFlow(false)
    val pdfDarkMode: StateFlow<Boolean> = _pdfDarkMode.asStateFlow()

    private val _ocrMode = MutableStateFlow(OcrLanguageMode.MIXED)
    val ocrMode: StateFlow<OcrLanguageMode> = _ocrMode.asStateFlow()

    private val _ocrResults = MutableStateFlow<List<OcrPageResult>>(emptyList())
    val ocrResults: StateFlow<List<OcrPageResult>> = _ocrResults.asStateFlow()

    private val _isBusy = MutableStateFlow(false)
    val isBusy: StateFlow<Boolean> = _isBusy.asStateFlow()

    private val _statusMsg = MutableStateFlow<String?>(null)
    val statusMsg: StateFlow<String?> = _statusMsg.asStateFlow()

    fun openPdf(entity: DocumentEntity, password: String? = null) {
        _pdfEntity.value = entity
        val file = File(entity.filePath)
        _pdfFile.value = file
        currentPassword = password
        _currentPageIndex.value = 0
        refreshDocument()
    }

    fun submitPassword(pw: String) {
        currentPassword = pw
        _passwordRequired.value = false
        refreshDocument()
    }

    fun setToolMode(mode: PdfToolMode) { _toolMode.value = mode }

    fun setViewLayout(layout: PdfViewLayout) {
        _viewLayout.value = layout
        if (layout == PdfViewLayout.CONTINUOUS || layout == PdfViewLayout.TWO_PAGE || layout == PdfViewLayout.BOOK_VIEW) {
            preloadPagesForLayout(layout)
        }
    }

    fun setZoom(pct: Int) { _zoomPercent.value = pct.coerceIn(50, 250) }
    fun toggleDarkMode() { _pdfDarkMode.value = !_pdfDarkMode.value }
    fun setOcrMode(mode: OcrLanguageMode) { _ocrMode.value = mode }
    fun clearStatus() { _statusMsg.value = null }

    fun goToPage(index: Int) {
        val clamped = index.coerceIn(0, (_pageCount.value - 1).coerceAtLeast(0))
        _currentPageIndex.value = clamped
        loadCurrentPage()
        if (_viewLayout.value == PdfViewLayout.TWO_PAGE || _viewLayout.value == PdfViewLayout.BOOK_VIEW) {
            preloadPagesForLayout(_viewLayout.value)
        }
    }

    private fun refreshDocument() {
        val file = _pdfFile.value ?: return
        viewModelScope.launch {
            _isBusy.value = true
            runCatching {
                _pageCount.value = pdfEngine.getPageCount(file, currentPassword)
                _properties.value = pdfEngine.extractProperties(file, currentPassword)
                _bookmarks.value = pdfEngine.extractBookmarks(file, currentPassword)
                _renderedPages.value = emptyMap()
                loadCurrentPageInternal(file)
                loadThumbnails(file, _pageCount.value)
                if (_viewLayout.value != PdfViewLayout.SINGLE_PAGE) {
                    preloadPagesForLayout(_viewLayout.value)
                }
            }.onFailure { err ->
                val msg = err.message.orEmpty()
                if (msg.contains("password", ignoreCase = true) || msg.contains("decrypt", ignoreCase = true)) {
                    _passwordRequired.value = true
                    _statusMsg.value = "Password required to open this PDF"
                } else {
                    _statusMsg.value = "PDF error: $msg"
                }
            }
            _isBusy.value = false
        }
    }

    private fun loadCurrentPage() {
        val file = _pdfFile.value ?: return
        viewModelScope.launch { loadCurrentPageInternal(file) }
    }

    private suspend fun loadCurrentPageInternal(file: File) {
        val idx = _currentPageIndex.value
        val bmp = pdfEngine.renderPageBitmap(file, idx, scale = 2f, password = currentPassword)
        _pageBitmap.value = bmp
        if (bmp != null) {
            _renderedPages.update { it + (idx to bmp) }
        }
        _pageDimensionsPt.value = pdfEngine.getPageDimensionsPt(file, idx, currentPassword)
        _textSpans.value = pdfEngine.extractPageTextSpans(file, idx, currentPassword)
        _pageImages.value = pdfEngine.listPageImages(file, idx, currentPassword)
    }

    private fun preloadPagesForLayout(layout: PdfViewLayout) {
        val file = _pdfFile.value ?: return
        viewModelScope.launch {
            val indices = when (layout) {
                PdfViewLayout.CONTINUOUS -> (0 until _pageCount.value.coerceAtMost(20)).toList()
                PdfViewLayout.TWO_PAGE, PdfViewLayout.BOOK_VIEW -> {
                    val cur = _currentPageIndex.value
                    listOfNotNull(cur, (cur + 1).takeIf { it < _pageCount.value })
                }
                else -> listOf(_currentPageIndex.value)
            }
            indices.forEach { p ->
                if (!_renderedPages.value.containsKey(p)) {
                    pdfEngine.renderPageBitmap(file, p, scale = 1.6f, password = currentPassword)?.let { bmp ->
                        _renderedPages.update { it + (p to bmp) }
                    }
                }
            }
        }
    }

    private suspend fun loadThumbnails(file: File, count: Int) {
        val list = (0 until count.coerceAtMost(24)).map { idx ->
            pdfEngine.renderPageBitmap(file, idx, scale = 0.45f, password = currentPassword)
        }
        _allPageThumbnails.value = list
    }

    fun search(query: String) {
        val file = _pdfFile.value ?: return
        viewModelScope.launch {
            _isBusy.value = true
            _searchMatches.value = pdfEngine.searchText(file, query, currentPassword)
            _isBusy.value = false
        }
    }

    fun editOrDeleteSpan(
        span: PdfTextSpan,
        newText: String?,
        fontName: String,
        fontSizePt: Float,
        colorHex: Long,
        newXPt: Float,
        newYPt: Float,
        rotationDeg: Float,
        customFonts: List<OfficeFontDescriptor>
    ) {
        val file = _pdfFile.value ?: return
        viewModelScope.launch {
            _isBusy.value = true
            pdfEngine.editOrDeleteTextSpan(
                file, _currentPageIndex.value, span, newText, fontName, fontSizePt,
                colorHex, newXPt, newYPt, rotationDeg, customFonts, currentPassword
            )
            loadCurrentPageInternal(file)
            _statusMsg.value = if (newText == null) "Text object deleted" else "PDF text object updated"
            _isBusy.value = false
        }
    }

    fun addTextBox(
        text: String,
        xPt: Float,
        yPt: Float,
        fontName: String,
        fontSizePt: Float,
        colorHex: Long,
        rotationDeg: Float,
        customFonts: List<OfficeFontDescriptor>
    ) {
        val file = _pdfFile.value ?: return
        viewModelScope.launch {
            _isBusy.value = true
            pdfEngine.addTextBox(
                file, _currentPageIndex.value, text, xPt, yPt,
                fontName, fontSizePt, colorHex, rotationDeg, customFonts, currentPassword
            )
            loadCurrentPageInternal(file)
            _statusMsg.value = "Text box added to PDF"
            _isBusy.value = false
        }
    }

    fun insertImage(uri: Uri, xPt: Float = 72f, yPt: Float = 120f, wPt: Float = 200f, hPt: Float = 140f, alpha: Float = 1f, rotDeg: Float = 0f) {
        val file = _pdfFile.value ?: return
        viewModelScope.launch {
            val bytes = app.contentResolver.openInputStream(uri)?.use { it.readBytes() } ?: return@launch
            _isBusy.value = true
            pdfEngine.insertImage(file, _currentPageIndex.value, bytes, xPt, yPt, wPt, hPt, alpha, rotDeg, currentPassword)
            loadCurrentPageInternal(file)
            _statusMsg.value = "Image embedded on PDF page"
            _isBusy.value = false
        }
    }

    fun deleteImage(xObjName: String) {
        val file = _pdfFile.value ?: return
        viewModelScope.launch {
            _isBusy.value = true
            pdfEngine.deleteImageByName(file, _currentPageIndex.value, xObjName, currentPassword)
            loadCurrentPageInternal(file)
            _statusMsg.value = "Removed image $xObjName"
            _isBusy.value = false
        }
    }

    fun annotateSpan(span: PdfTextSpan, subType: String, colorHex: Long) {
        val file = _pdfFile.value ?: return
        viewModelScope.launch {
            val rect = RectF(span.xPt, span.yPt, span.xPt + span.widthPt, span.yPt + span.heightPt)
            pdfEngine.addMarkupAnnotation(file, _currentPageIndex.value, rect, subType, colorHex, currentPassword)
            loadCurrentPageInternal(file)
            _statusMsg.value = "$subType annotation added"
        }
    }

    fun addStickyNote(xPt: Float, yPt: Float, text: String) {
        val file = _pdfFile.value ?: return
        viewModelScope.launch {
            pdfEngine.addStickyNote(file, _currentPageIndex.value, xPt, yPt, "DeskOffice User", text, currentPassword)
            loadCurrentPageInternal(file)
            _statusMsg.value = "Sticky note attached"
        }
    }

    fun eraseAnnotationAt(xPt: Float, yPt: Float) {
        val file = _pdfFile.value ?: return
        viewModelScope.launch {
            val erased = pdfEngine.eraseAnnotationAtPoint(file, _currentPageIndex.value, xPt, yPt, currentPassword)
            if (erased) {
                loadCurrentPageInternal(file)
                _statusMsg.value = "Annotation erased"
            } else {
                _statusMsg.value = "Tap directly on a highlight, underline, or sticky note to erase"
            }
        }
    }

    fun getCurrentPageText(): String =
        _textSpans.value.joinToString(" ") { it.text }.trim()

    fun commitInkStrokes(strokes: List<InkStroke>, viewW: Float, viewH: Float) {
        val file = _pdfFile.value ?: return
        viewModelScope.launch {
            pdfEngine.addInkStrokes(file, _currentPageIndex.value, strokes, viewW, viewH, currentPassword)
            loadCurrentPageInternal(file)
            _statusMsg.value = "Ink strokes saved to PDF"
        }
    }

    fun applyStampAndSignature(stamp: String, signer: String, xPt: Float = 80f, yPt: Float = 660f) {
        val file = _pdfFile.value ?: return
        viewModelScope.launch {
            val sha = pdfEngine.addStampAndSignature(file, _currentPageIndex.value, stamp, signer, xPt, yPt, currentPassword)
            refreshDocument()
            _statusMsg.value = "Signed & sealed (SHA-256: ${sha.take(10)}...)"
        }
    }

    // --- Page Management ---

    fun addBlankPage() {
        val file = _pdfFile.value ?: return
        viewModelScope.launch {
            pdfEngine.addBlankPage(file, _currentPageIndex.value + 1, password = currentPassword)
            refreshDocument()
            _statusMsg.value = "Blank page inserted"
        }
    }

    fun deleteCurrentPage() {
        val file = _pdfFile.value ?: return
        if (_pageCount.value <= 1) {
            _statusMsg.value = "Cannot delete the only page"
            return
        }
        viewModelScope.launch {
            pdfEngine.deletePage(file, _currentPageIndex.value, currentPassword)
            _currentPageIndex.update { it.coerceAtMost((_pageCount.value - 2).coerceAtLeast(0)) }
            refreshDocument()
        }
    }

    fun duplicateCurrentPage() {
        val file = _pdfFile.value ?: return
        viewModelScope.launch {
            pdfEngine.duplicatePage(file, _currentPageIndex.value, currentPassword)
            refreshDocument()
        }
    }

    fun rotateCurrentPage(deg: Int = 90) {
        val file = _pdfFile.value ?: return
        viewModelScope.launch {
            pdfEngine.rotatePage(file, _currentPageIndex.value, deg, currentPassword)
            refreshDocument()
        }
    }

    fun movePage(fromIdx: Int, toIdx: Int) {
        val file = _pdfFile.value ?: return
        val order = (0 until _pageCount.value).toMutableList()
        if (fromIdx !in order.indices || toIdx !in order.indices) return
        val item = order.removeAt(fromIdx)
        order.add(toIdx, item)
        viewModelScope.launch {
            pdfEngine.reorderPages(file, order, currentPassword)
            refreshDocument()
        }
    }

    fun splitIntoSinglePages() {
        val file = _pdfFile.value ?: return
        viewModelScope.launch {
            val outDir = File(app.filesDir, "exports/split_${file.nameWithoutExtension}")
            val parts = pdfEngine.splitPdf(file, outDir, currentPassword)
            _statusMsg.value = "Split into ${parts.size} PDF files in exports"
        }
    }

    fun mergeWithPdfUri(otherPdfUri: Uri) {
        val file = _pdfFile.value ?: return
        viewModelScope.launch {
            val tempOther = File(app.cacheDir, "merge_src_${System.currentTimeMillis()}.pdf")
            app.contentResolver.openInputStream(otherPdfUri)?.use { inp ->
                FileOutputStream(tempOther).use { out -> inp.copyTo(out) }
            }
            val mergedOut = File(app.cacheDir, "merged_${System.currentTimeMillis()}.pdf")
            pdfEngine.mergePdfs(listOf(file, tempOther), mergedOut)
            mergedOut.copyTo(file, overwrite = true)
            tempOther.delete()
            mergedOut.delete()
            refreshDocument()
            _statusMsg.value = "Merged PDF pages into current document"
        }
    }

    fun cropPage(insetPt: Float) {
        val file = _pdfFile.value ?: return
        val (w, h) = _pageDimensionsPt.value
        viewModelScope.launch {
            pdfEngine.cropOrResizePage(file, _currentPageIndex.value, w, h, insetPt, currentPassword)
            refreshDocument()
        }
    }

    fun encryptPdf(password: String) {
        val file = _pdfFile.value ?: return
        viewModelScope.launch {
            pdfEngine.encryptPdf(file, password, password, existingPassword = currentPassword)
            currentPassword = password
            refreshDocument()
            _statusMsg.value = "PDF encrypted with password"
        }
    }

    // --- Offline OCR & Conversions ---

    fun runOcrCurrentPage() {
        val bmp = _pageBitmap.value ?: return
        viewModelScope.launch {
            _isBusy.value = true
            val res = ocrEngine.recognizeBitmap(bmp, _ocrMode.value, _currentPageIndex.value + 1)
            _ocrResults.value = listOf(res)
            _isBusy.value = false
            _statusMsg.value = "Offline OCR finished (${res.blocks.size} text block(s))"
        }
    }

    fun runBatchOcrAllPages() {
        val file = _pdfFile.value ?: return
        viewModelScope.launch {
            _isBusy.value = true
            val list = mutableListOf<OcrPageResult>()
            for (p in 0 until _pageCount.value) {
                val bmp = pdfEngine.renderPageBitmap(file, p, scale = 1.6f, password = currentPassword)
                if (bmp != null) {
                    list.add(ocrEngine.recognizeBitmap(bmp, _ocrMode.value, p + 1))
                    bmp.recycle()
                }
            }
            _ocrResults.value = list
            _isBusy.value = false
            _statusMsg.value = "Batch OCR completed across ${list.size} pages"
        }
    }

    fun updateOcrPageText(pageNumber: Int, editedText: String) {
        _ocrResults.update { list ->
            list.map { if (it.pageNumber == pageNumber) it.copy(fullText = editedText) else it }
        }
    }

    fun createSearchablePdfFromOcr(customFonts: List<OfficeFontDescriptor>, onCreated: (DocumentEntity) -> Unit) {
        val file = _pdfFile.value ?: return
        viewModelScope.launch {
            _isBusy.value = true
            val bitmaps = (0 until _pageCount.value).mapNotNull { pdfEngine.renderPageBitmap(file, it, 1.5f, password = currentPassword) }
            val outFile = File(app.filesDir, "documents/${System.currentTimeMillis()}_searchable.pdf")
            pdfEngine.imagesToPdf(bitmaps, outFile, _ocrResults.value, customFonts)
            bitmaps.forEach { it.recycle() }
            val imported = repo.importFromUri(Uri.fromFile(outFile))
            _isBusy.value = false
            imported.onSuccess {
                _statusMsg.value = "Searchable PDF created"
                onCreated(it)
            }
        }
    }

    fun imagesUrisToPdf(uris: List<Uri>, onCreated: (DocumentEntity) -> Unit) {
        viewModelScope.launch {
            _isBusy.value = true
            val bitmaps = uris.mapNotNull { u ->
                app.contentResolver.openInputStream(u)?.use { BitmapFactory.decodeStream(it) }
            }
            if (bitmaps.isNotEmpty()) {
                val outFile = File(app.filesDir, "documents/Images_${System.currentTimeMillis()}.pdf")
                pdfEngine.imagesToPdf(bitmaps, outFile)
                bitmaps.forEach { it.recycle() }
                repo.importFromUri(Uri.fromFile(outFile)).onSuccess { onCreated(it) }
            }
            _isBusy.value = false
        }
    }

    fun convertPdfToDocx(onOpenDocx: (DocumentEntity) -> Unit) {
        val file = _pdfFile.value ?: return
        viewModelScope.launch {
            _isBusy.value = true
            val outDocx = File(app.cacheDir, "${file.nameWithoutExtension}.docx")
            pdfEngine.pdfToDocx(file, outDocx, currentPassword)
            val res = repo.importFromUri(Uri.fromFile(outDocx), currentPassword)
            outDocx.delete()
            _isBusy.value = false
            res.onSuccess { onOpenDocx(it) }
        }
    }

    fun exportPdfToTextOrRtf(asRtf: Boolean) {
        val file = _pdfFile.value ?: return
        viewModelScope.launch {
            val out = File(app.filesDir, "exports/${file.nameWithoutExtension}.${if (asRtf) "rtf" else "txt"}")
            out.parentFile?.mkdirs()
            if (asRtf) pdfEngine.pdfToRtf(file, out, currentPassword) else pdfEngine.pdfToTxt(file, out, currentPassword)
            repo.shareFile(out, if (asRtf) "application/rtf" else "text/plain")
        }
    }

    fun exportPageAsPng() {
        val bmp = _pageBitmap.value ?: return
        val file = _pdfFile.value ?: return
        viewModelScope.launch {
            val out = File(app.filesDir, "exports/${file.nameWithoutExtension}_p${_currentPageIndex.value + 1}.png")
            out.parentFile?.mkdirs()
            FileOutputStream(out).use { bmp.compress(Bitmap.CompressFormat.PNG, 100, it) }
            repo.shareFile(out, "image/png")
        }
    }
}
