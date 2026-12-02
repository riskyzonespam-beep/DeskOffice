package com.example.deskoffice.ui.viewmodel

import android.app.Application
import android.content.Context
import android.net.Uri
import androidx.compose.ui.text.TextRange
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.deskoffice.DeskOfficeApplication
import com.example.deskoffice.data.local.ClipboardItemEntity
import com.example.deskoffice.data.local.DocumentVersionEntity
import com.example.deskoffice.engine.bengali.BengaliEncodingEngine
import com.example.deskoffice.engine.editor.GraphemeClusterHelper
import com.example.deskoffice.engine.editor.RunEditingEngine
import com.example.deskoffice.engine.editor.SystemClipboardSnapshot
import com.example.deskoffice.engine.editor.WordClipboardHelper
import com.example.deskoffice.engine.editor.WordFontSizeSteps
import com.example.deskoffice.engine.fonts.OfficeFontDescriptor
import com.example.deskoffice.engine.review.OfflineSpellChecker
import com.example.deskoffice.engine.review.SpellIssue
import com.example.deskoffice.engine.table.TableFormulaEngine
import com.example.deskoffice.model.*
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.launch
import java.util.UUID

enum class DrawTool(val label: String) {
    NONE("Select"),
    PEN("Pen"),
    PENCIL("Pencil"),
    HIGHLIGHTER("Highlighter"),
    ERASER("Eraser"),
    LASSO("Lasso")
}

data class EditorUndoEntry(
    val doc: OfficeDocument,
    val selectedBlockId: String?,
    val selection: TextRange,
    val multiSelection: MultiParagraphSelection?
)

data class FontDialogApplySpec(
    val fontFamily: String? = null,
    val fontSizePt: Float? = null,
    val bold: Boolean? = null,
    val italic: Boolean? = null,
    val colorHex: Long? = null,
    val updateColor: Boolean = false,
    val underlineStyle: UnderlineStyle? = null,
    val underlineColorHex: Long? = null,
    val updateUnderlineColor: Boolean = false,
    val strikethrough: Boolean? = null,
    val doubleStrikethrough: Boolean? = null,
    val superscript: Boolean? = null,
    val subscript: Boolean? = null,
    val smallCaps: Boolean? = null,
    val allCaps: Boolean? = null,
    val hidden: Boolean? = null,
    val textScalePercent: Int? = null,
    val characterSpacingPt: Float? = null,
    val spacingType: CharacterSpacingType? = null,
    val spacingByPt: Float? = null,
    val baselineShiftPt: Float? = null,
    val positionType: CharacterPositionType? = null,
    val positionByPt: Float? = null,
    val kerningEnabled: Boolean? = null,
    val kerningMinPt: Float? = null,
    val updateKerning: Boolean = false,
    val ligatures: OpenTypeLigatures? = null,
    val numberSpacing: OpenTypeNumberSpacing? = null,
    val numberForms: OpenTypeNumberForms? = null,
    val stylisticSet: Int? = null,
    val contextualAlternates: Boolean? = null,
    val textEffect: TextEffect? = null,
    val textEffectPreset: String? = null,
    val textEffectColorHex: Long? = null,
    val updateTextEffect: Boolean = false
)

class WordEditorViewModel(application: Application) : AndroidViewModel(application) {
    private val app = application as DeskOfficeApplication
    private val repo = app.repository

    private val _doc = MutableStateFlow(OfficeDocument())
    val doc: StateFlow<OfficeDocument> = _doc.asStateFlow()

    private val _activeTab = MutableStateFlow(RibbonTab.HOME)
    val activeTab: StateFlow<RibbonTab> = _activeTab.asStateFlow()

    private val _isHeaderFooterActive = MutableStateFlow(false)
    val isHeaderFooterActive: StateFlow<Boolean> = _isHeaderFooterActive.asStateFlow()

    private val _isRibbonCollapsed = MutableStateFlow(false)
    val isRibbonCollapsed: StateFlow<Boolean> = _isRibbonCollapsed.asStateFlow()

    private val _selectedBlockId = MutableStateFlow<String?>(null)
    val selectedBlockId: StateFlow<String?> = _selectedBlockId.asStateFlow()

    private val _selection = MutableStateFlow(TextRange.Zero)
    val selection: StateFlow<TextRange> = _selection.asStateFlow()

    private val _multiSelection = MutableStateFlow<MultiParagraphSelection?>(null)
    val multiSelection: StateFlow<MultiParagraphSelection?> = _multiSelection.asStateFlow()

    private val _pendingCharStyle = MutableStateFlow<TextRun?>(null)
    val pendingCharStyle: StateFlow<TextRun?> = _pendingCharStyle.asStateFlow()
    private var pendingStyleAnchor: Pair<String?, Int>? = null

    private val _selectionSyncTick = MutableStateFlow(0L)
    val selectionSyncTick: StateFlow<Long> = _selectionSyncTick.asStateFlow()

    private val _selectedTableCell = MutableStateFlow<Pair<Int, Int>?>(null)
    val selectedTableCell: StateFlow<Pair<Int, Int>?> = _selectedTableCell.asStateFlow()

    private val _saveStatus = MutableStateFlow("Saved")
    val saveStatus: StateFlow<String> = _saveStatus.asStateFlow()

    private val _viewMode = MutableStateFlow(ViewMode.PRINT_LAYOUT)
    val viewMode: StateFlow<ViewMode> = _viewMode.asStateFlow()

    private val _zoomPercent = MutableStateFlow(100)
    val zoomPercent: StateFlow<Int> = _zoomPercent.asStateFlow()

    private val _showRuler = MutableStateFlow(true)
    val showRuler: StateFlow<Boolean> = _showRuler.asStateFlow()

    private val _showGridlines = MutableStateFlow(false)
    val showGridlines: StateFlow<Boolean> = _showGridlines.asStateFlow()

    private val _showFormattingMarks = MutableStateFlow(false)
    val showFormattingMarks: StateFlow<Boolean> = _showFormattingMarks.asStateFlow()

    private val _showNavigationPane = MutableStateFlow(false)
    val showNavigationPane: StateFlow<Boolean> = _showNavigationPane.asStateFlow()

    private val _multiPageView = MutableStateFlow(false)
    val multiPageView: StateFlow<Boolean> = _multiPageView.asStateFlow()

    private val _fullScreen = MutableStateFlow(false)
    val fullScreen: StateFlow<Boolean> = _fullScreen.asStateFlow()

    // Draw tab
    private val _drawTool = MutableStateFlow(DrawTool.NONE)
    val drawTool: StateFlow<DrawTool> = _drawTool.asStateFlow()

    private val _drawColorHex = MutableStateFlow(0xFF185ABD)
    val drawColorHex: StateFlow<Long> = _drawColorHex.asStateFlow()

    private val _drawStrokeWidth = MutableStateFlow(4f)
    val drawStrokeWidth: StateFlow<Float> = _drawStrokeWidth.asStateFlow()

    // Format Painter, Copy/Paste Format & Rich Clipboard
    private val _formatPainterStyle = MutableStateFlow<CopiedFormatStyle?>(null)
    val formatPainterStyle: StateFlow<CopiedFormatStyle?> = _formatPainterStyle.asStateFlow()
    private val _formatPainterRun = MutableStateFlow<TextRun?>(null)
    val formatPainterRun: StateFlow<TextRun?> = _formatPainterRun.asStateFlow()
    private val _formatPainterPersistent = MutableStateFlow(false)
    val formatPainterPersistent: StateFlow<Boolean> = _formatPainterPersistent.asStateFlow()

    private val _copiedFormatStyle = MutableStateFlow<CopiedFormatStyle?>(null)
    val copiedFormatStyle: StateFlow<CopiedFormatStyle?> = _copiedFormatStyle.asStateFlow()

    private val _internalClipboard = MutableStateFlow("")
    val internalClipboard: StateFlow<String> = _internalClipboard.asStateFlow()
    private val _internalClipboardPayload = MutableStateFlow<RichClipboardPayload?>(null)
    val internalClipboardPayload: StateFlow<RichClipboardPayload?> = _internalClipboardPayload.asStateFlow()
    private val richClipboardHistoryCache = LinkedHashMap<String, RichClipboardPayload>()
    private val _richClipboardKeys = MutableStateFlow<Set<String>>(emptySet())
    val richClipboardKeys: StateFlow<Set<String>> = _richClipboardKeys.asStateFlow()

    private val _hasTextSelection = MutableStateFlow(false)
    val hasTextSelection: StateFlow<Boolean> = _hasTextSelection.asStateFlow()
    private val _canPaste = MutableStateFlow(false)
    val canPaste: StateFlow<Boolean> = _canPaste.asStateFlow()
    private val _systemClipboardHasImage = MutableStateFlow(false)
    val systemClipboardHasImage: StateFlow<Boolean> = _systemClipboardHasImage.asStateFlow()
    private val _systemClipboardHasHtml = MutableStateFlow(false)
    val systemClipboardHasHtml: StateFlow<Boolean> = _systemClipboardHasHtml.asStateFlow()

    val clipboardHistory: StateFlow<List<ClipboardItemEntity>> = repo.clipboardHistory
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    // Review / Spellcheck
    private val _spellIssues = MutableStateFlow<List<SpellIssue>>(emptyList())
    val spellIssues: StateFlow<List<SpellIssue>> = _spellIssues.asStateFlow()

    // Undo / Redo with 1-second typing coalescing & selection restoration
    internal var timeProvider: () -> Long = { System.currentTimeMillis() }
    private val undoStack = ArrayDeque<EditorUndoEntry>()
    private val redoStack = ArrayDeque<EditorUndoEntry>()
    private var lastTypingUndoTimeMs: Long = 0L
    private var lastTypingUndoBlockId: String? = null
    private val _canUndo = MutableStateFlow(false)
    val canUndo: StateFlow<Boolean> = _canUndo.asStateFlow()
    private val _canRedo = MutableStateFlow(false)
    val canRedo: StateFlow<Boolean> = _canRedo.asStateFlow()

    // Mail Merge data
    private val _mailMergeRows = MutableStateFlow<List<Map<String, String>>>(
        listOf(
            mapOf("Name" to "Ananya Rahman", "Role" to "Senior Analyst", "City" to "Dhaka"),
            mapOf("Name" to "Karim Ahmed", "Role" to "Project Lead", "City" to "Chattogram")
        )
    )
    val mailMergeRows: StateFlow<List<Map<String, String>>> = _mailMergeRows.asStateFlow()
    private val _mailMergePreviewIndex = MutableStateFlow<Int?>(null)
    val mailMergePreviewIndex: StateFlow<Int?> = _mailMergePreviewIndex.asStateFlow()

    private val _snackbarMsg = MutableStateFlow<String?>(null)
    val snackbarMsg: StateFlow<String?> = _snackbarMsg.asStateFlow()

    // Font group split-button & palette states
    private val _lastFontColorHex = MutableStateFlow(0xFFB30B00L)
    val lastFontColorHex: StateFlow<Long> = _lastFontColorHex.asStateFlow()

    private val _lastHighlightHex = MutableStateFlow(0xFFFFFF00L)
    val lastHighlightHex: StateFlow<Long> = _lastHighlightHex.asStateFlow()

    private val _recentFontColors = MutableStateFlow<List<Long>>(emptyList())
    val recentFontColors: StateFlow<List<Long>> = _recentFontColors.asStateFlow()

    private val _highlightPainterMode = MutableStateFlow(false)
    val highlightPainterMode: StateFlow<Boolean> = _highlightPainterMode.asStateFlow()

    private var autoSaveJob: Job? = null

    private val _selectionFormatState = MutableStateFlow(SelectionFormatState())
    val selectionFormatState: StateFlow<SelectionFormatState> = _selectionFormatState.asStateFlow()

    private fun refreshSelectionFormatState() {
        val doc = _doc.value
        val selId = _selectedBlockId.value
        val sel = _selection.value
        val multi = _multiSelection.value
        _selectionFormatState.value = computeSelectionFormatStateInternal(
            doc = doc,
            selectedBlockId = selId,
            sel = sel,
            multi = multi,
            pending = _pendingCharStyle.value
        )
        val hasMulti = if (multi != null) {
            val norm = normalizeMultiSelection(doc, multi)
            norm != null && (norm.paragraphs.size > 1 || norm.ranges.values.any { it.second > it.first })
        } else false
        val activePara = (doc.blocks.firstOrNull { it.id == selId } as? ParagraphBlock)
            ?: doc.blocks.filterIsInstance<ParagraphBlock>().firstOrNull()
        val hasSingle = activePara != null && !sel.collapsed &&
            maxOf(sel.start, sel.end).coerceIn(0, activePara.plainText().length) >
            minOf(sel.start, sel.end).coerceIn(0, activePara.plainText().length)
        _hasTextSelection.value = hasMulti || hasSingle
    }

    fun refreshClipboardAvailability(context: Context = app) {
        val snap = WordClipboardHelper.readSystemClipboard(context)
        _systemClipboardHasImage.value = snap.hasImage
        _systemClipboardHasHtml.value = !snap.htmlText.isNullOrEmpty() || !(_internalClipboardPayload.value?.htmlText.isNullOrEmpty())
        _canPaste.value = _internalClipboard.value.isNotEmpty() ||
            _internalClipboardPayload.value != null ||
            snap.hasAnyContent
    }

    private fun computeSelectionFormatStateInternal(
        doc: OfficeDocument,
        selectedBlockId: String?,
        sel: TextRange,
        multi: MultiParagraphSelection?,
        pending: TextRun?
    ): SelectionFormatState {
        if (multi != null) {
            val resolved = normalizeMultiSelection(doc, multi)
            if (resolved != null && resolved.paragraphs.isNotEmpty()) {
                return RunEditingEngine.computeSelectionFormatState(
                    paragraphs = resolved.paragraphs,
                    blockRanges = resolved.ranges,
                    pendingStyle = null
                )
            }
        }
        val para = (doc.blocks.firstOrNull { it.id == selectedBlockId } as? ParagraphBlock)
            ?: doc.blocks.filterIsInstance<ParagraphBlock>().firstOrNull()
            ?: return SelectionFormatState()
        val len = para.plainText().length
        val lo = minOf(sel.start, sel.end).coerceIn(0, len)
        val hi = maxOf(sel.start, sel.end).coerceIn(0, len)
        return RunEditingEngine.computeSelectionFormatState(
            paragraphs = listOf(para),
            blockRanges = mapOf(para.id to (lo to hi)),
            pendingStyle = if (lo == hi) pending else null
        )
    }

    private data class NormalizedMultiSelection(
        val startIdx: Int,
        val endIdx: Int,
        val paragraphs: List<ParagraphBlock>,
        val ranges: Map<String, Pair<Int, Int>>
    )

    private fun normalizeMultiSelection(
        doc: OfficeDocument,
        multi: MultiParagraphSelection
    ): NormalizedMultiSelection? {
        val idxA = doc.blocks.indexOfFirst { it.id == multi.startBlockId }
        val idxB = doc.blocks.indexOfFirst { it.id == multi.endBlockId }
        if (idxA < 0 || idxB < 0) return null

        val (startIdx, rawStartOff, endIdx, rawEndOff) = when {
            idxA < idxB -> Quad(idxA, multi.startOffset, idxB, multi.endOffset)
            idxA > idxB -> Quad(idxB, multi.endOffset, idxA, multi.startOffset)
            else -> {
                val lo = minOf(multi.startOffset, multi.endOffset)
                val hi = maxOf(multi.startOffset, multi.endOffset)
                Quad(idxA, lo, idxB, hi)
            }
        }
        val paras = mutableListOf<ParagraphBlock>()
        val ranges = mutableMapOf<String, Pair<Int, Int>>()
        for (i in startIdx..endIdx) {
            val b = doc.blocks[i] as? ParagraphBlock ?: continue
            val len = b.plainText().length
            val s = if (i == startIdx) rawStartOff.coerceIn(0, len) else 0
            val e = if (i == endIdx) rawEndOff.coerceIn(0, len) else len
            paras.add(b)
            ranges[b.id] = minOf(s, e) to maxOf(s, e)
        }
        return NormalizedMultiSelection(startIdx, endIdx, paras, ranges)
    }

    private data class Quad(val a: Int, val b: Int, val c: Int, val d: Int)

    private fun bumpSelectionSync() {
        _selectionSyncTick.value = _selectionSyncTick.value + 1L
        refreshSelectionFormatState()
    }

    fun breakUndoCoalescing() {
        lastTypingUndoTimeMs = 0L
        lastTypingUndoBlockId = null
    }

    fun versionHistoryFlow(docId: String): StateFlow<List<DocumentVersionEntity>> =
        repo.observeVersions(docId).stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    fun loadDocument(document: OfficeDocument) {
        undoStack.clear()
        redoStack.clear()
        breakUndoCoalescing()
        _doc.value = document
        val firstBlock = document.blocks.firstOrNull()
        _selectedBlockId.value = firstBlock?.id
        _selection.value = TextRange.Zero
        _multiSelection.value = null
        _pendingCharStyle.value = null
        pendingStyleAnchor = null
        _selectedTableCell.value = null
        _isHeaderFooterActive.value = false
        _drawTool.value = DrawTool.NONE
        if (_activeTab.value.isHidden || _activeTab.value.isContextual) {
            _activeTab.value = RibbonTab.HOME
        }
        _canUndo.value = false
        _canRedo.value = false
        _saveStatus.value = "Saved"
        bumpSelectionSync()
        refreshClipboardAvailability()
        runSpellCheck()
    }

    fun selectTab(tab: RibbonTab) {
        if (tab.isHidden || tab in RibbonTab.HIDDEN_TABS) return
        _activeTab.value = tab
    }

    fun enterHeaderFooterMode() {
        _isHeaderFooterActive.value = true
        _activeTab.value = RibbonTab.HEADER_FOOTER
    }

    fun exitHeaderFooterMode() {
        _isHeaderFooterActive.value = false
        if (_activeTab.value == RibbonTab.HEADER_FOOTER) {
            _activeTab.value = RibbonTab.HOME
        }
    }

    fun toggleRibbonCollapse() { _isRibbonCollapsed.value = !_isRibbonCollapsed.value }
    fun setViewMode(mode: ViewMode) { _viewMode.value = mode }
    fun setZoom(pct: Int) { _zoomPercent.value = pct.coerceIn(50, 250) }
    fun toggleRuler() { _showRuler.value = !_showRuler.value }
    fun toggleGridlines() { _showGridlines.value = !_showGridlines.value }
    fun toggleFormattingMarks() { _showFormattingMarks.value = !_showFormattingMarks.value }
    fun toggleNavigationPane() { _showNavigationPane.value = !_showNavigationPane.value }
    fun toggleMultiPageView() { _multiPageView.value = !_multiPageView.value }
    fun toggleFullScreen() { _fullScreen.value = !_fullScreen.value }
    fun setDrawTool(tool: DrawTool) { _drawTool.value = tool }
    fun setDrawColor(hex: Long) { _drawColorHex.value = hex }
    fun setDrawStrokeWidth(w: Float) { _drawStrokeWidth.value = w }
    fun clearSnackbar() { _snackbarMsg.value = null }

    fun selectBlock(blockId: String?) {
        val blockChanged = blockId != _selectedBlockId.value
        _selectedBlockId.value = blockId
        _selectedTableCell.value = null
        if (blockChanged) {
            _multiSelection.value = null
            _pendingCharStyle.value = null
            pendingStyleAnchor = null
            breakUndoCoalescing()
            val p = _doc.value.blocks.firstOrNull { it.id == blockId } as? ParagraphBlock
            if (p != null) {
                val len = p.plainText().length
                _selection.value = TextRange(_selection.value.start.coerceIn(0, len))
            } else {
                _selection.value = TextRange.Zero
            }
        }
        val blk = _doc.value.blocks.firstOrNull { it.id == blockId }
        when (blk) {
            is TableBlock -> if (_activeTab.value != RibbonTab.TABLE_DESIGN && _activeTab.value != RibbonTab.TABLE_LAYOUT) {
                _activeTab.value = RibbonTab.TABLE_DESIGN
            }
            is ImageBlock -> _activeTab.value = RibbonTab.PICTURE_FORMAT
            is ShapeBlock -> _activeTab.value = RibbonTab.SHAPE_FORMAT
            is EquationBlock -> _activeTab.value = RibbonTab.EQUATION_TOOLS
            else -> if (_activeTab.value.isContextual && !(_activeTab.value == RibbonTab.HEADER_FOOTER && _isHeaderFooterActive.value)) {
                _activeTab.value = RibbonTab.HOME
            }
        }
        refreshSelectionFormatState()
    }

    fun selectTableCell(blockId: String, rowIdx: Int, colIdx: Int) {
        if (_selectedBlockId.value != blockId) selectBlock(blockId)
        _selectedTableCell.value = rowIdx to colIdx
    }

    fun updateSelection(blockId: String, newRange: TextRange, clearMulti: Boolean = true) {
        val para = _doc.value.blocks.firstOrNull { it.id == blockId } as? ParagraphBlock
        val text = para?.plainText() ?: ""
        val rawStart = newRange.start.coerceIn(0, text.length)
        val rawEnd = newRange.end.coerceIn(0, text.length)
        val snapped = if (rawStart == rawEnd) {
            val s = GraphemeClusterHelper.snapOffsetToCluster(text, rawStart)
            TextRange(s, s)
        } else {
            val (lo, hi) = GraphemeClusterHelper.snapRangeToClusters(text, rawStart, rawEnd)
            if (rawStart <= rawEnd) TextRange(lo, hi) else TextRange(hi, lo)
        }
        val blockChanged = _selectedBlockId.value != blockId
        val selChanged = snapped != _selection.value
        if (clearMulti && _multiSelection.value != null) {
            _multiSelection.value = null
        }
        if (blockChanged || !snapped.collapsed || (pendingStyleAnchor != null && pendingStyleAnchor != (blockId to snapped.start))) {
            _pendingCharStyle.value = null
            pendingStyleAnchor = null
        }
        if (blockChanged || selChanged) {
            breakUndoCoalescing()
        }
        if (blockChanged) {
            _selectedBlockId.value = blockId
            _selectedTableCell.value = null
            if (_activeTab.value.isContextual && !(_activeTab.value == RibbonTab.HEADER_FOOTER && _isHeaderFooterActive.value)) {
                _activeTab.value = RibbonTab.HOME
            }
        }
        _selection.value = snapped
        refreshSelectionFormatState()
    }

    fun setMultiParagraphSelection(sel: MultiParagraphSelection?) {
        _multiSelection.value = sel
        _pendingCharStyle.value = null
        pendingStyleAnchor = null
        breakUndoCoalescing()
        if (sel != null) {
            _selectedBlockId.value = sel.startBlockId
            val p = _doc.value.blocks.firstOrNull { it.id == sel.startBlockId } as? ParagraphBlock
            val len = p?.plainText()?.length ?: 0
            val endOff = if (sel.startBlockId == sel.endBlockId) sel.endOffset.coerceIn(0, len) else len
            _selection.value = TextRange(sel.startOffset.coerceIn(0, len), endOff)
        }
        refreshSelectionFormatState()
    }

    fun selectAll() {
        val paras = _doc.value.blocks.filterIsInstance<ParagraphBlock>()
        if (paras.isEmpty()) return
        val first = paras.first()
        val last = paras.last()
        breakUndoCoalescing()
        _pendingCharStyle.value = null
        pendingStyleAnchor = null
        if (paras.size == 1) {
            val len = first.plainText().length
            _multiSelection.value = null
            _selectedBlockId.value = first.id
            _selection.value = TextRange(0, len)
        } else {
            val multi = MultiParagraphSelection(
                startBlockId = first.id,
                startOffset = 0,
                endBlockId = last.id,
                endOffset = last.plainText().length
            )
            _multiSelection.value = multi
            _selectedBlockId.value = first.id
            _selection.value = TextRange(0, first.plainText().length)
        }
        bumpSelectionSync()
    }

    fun getMultiRangeForBlock(blockId: String): Pair<Int, Int>? {
        val multi = _multiSelection.value ?: return null
        val norm = normalizeMultiSelection(_doc.value, multi) ?: return null
        return norm.ranges[blockId]
    }

    private fun mutateDoc(
        recordUndo: Boolean = true,
        coalesceTypingKey: String? = null,
        transform: (OfficeDocument) -> OfficeDocument
    ) {
        val current = _doc.value
        if (current.isReadOnly) {
            _snackbarMsg.value = "Document is Read-Only"
            return
        }
        val beforeEntry = EditorUndoEntry(
            doc = current,
            selectedBlockId = _selectedBlockId.value,
            selection = _selection.value,
            multiSelection = _multiSelection.value
        )
        val next = transform(current).copy(modifiedAt = timeProvider())
        if (next.blocks == current.blocks &&
            next.sections == current.sections &&
            next.title == current.title &&
            next.bookmarks == current.bookmarks &&
            next.comments == current.comments &&
            next.footnotes == current.footnotes &&
            next.endnotes == current.endnotes &&
            next.sources == current.sources &&
            next.customStyles == current.customStyles &&
            next.themeName == current.themeName &&
            next.languageCode == current.languageCode &&
            next.trackChangesEnabled == current.trackChangesEnabled
        ) return

        if (recordUndo) {
            val now = timeProvider()
            val canCoalesce = coalesceTypingKey != null &&
                coalesceTypingKey == lastTypingUndoBlockId &&
                (now - lastTypingUndoTimeMs) <= 1000L &&
                undoStack.isNotEmpty()
            if (canCoalesce) {
                lastTypingUndoTimeMs = now
                redoStack.clear()
                _canUndo.value = true
                _canRedo.value = false
            } else {
                if (undoStack.size >= 60) undoStack.removeFirst()
                undoStack.addLast(beforeEntry)
                redoStack.clear()
                _canUndo.value = true
                _canRedo.value = false
                if (coalesceTypingKey != null) {
                    lastTypingUndoTimeMs = now
                    lastTypingUndoBlockId = coalesceTypingKey
                } else {
                    breakUndoCoalescing()
                }
            }
        }
        _doc.value = next
        _saveStatus.value = "Unsaved changes"
        refreshSelectionFormatState()
        scheduleAutoSave(next)
    }

    private fun scheduleAutoSave(snapshot: OfficeDocument) {
        autoSaveJob?.cancel()
        autoSaveJob = viewModelScope.launch {
            delay(3500)
            repo.writeRecoverySnapshot(snapshot)
            _saveStatus.value = "AutoSaved"
        }
    }

    fun undo() {
        val prev = undoStack.removeLastOrNull() ?: return
        redoStack.addLast(
            EditorUndoEntry(
                doc = _doc.value,
                selectedBlockId = _selectedBlockId.value,
                selection = _selection.value,
                multiSelection = _multiSelection.value
            )
        )
        _doc.value = prev.doc
        _selectedBlockId.value = prev.selectedBlockId ?: prev.doc.blocks.firstOrNull()?.id
        _selection.value = prev.selection
        _multiSelection.value = prev.multiSelection
        _pendingCharStyle.value = null
        pendingStyleAnchor = null
        breakUndoCoalescing()
        _canUndo.value = undoStack.isNotEmpty()
        _canRedo.value = true
        bumpSelectionSync()
    }

    fun redo() {
        val next = redoStack.removeLastOrNull() ?: return
        undoStack.addLast(
            EditorUndoEntry(
                doc = _doc.value,
                selectedBlockId = _selectedBlockId.value,
                selection = _selection.value,
                multiSelection = _multiSelection.value
            )
        )
        _doc.value = next.doc
        _selectedBlockId.value = next.selectedBlockId ?: next.doc.blocks.firstOrNull()?.id
        _selection.value = next.selection
        _multiSelection.value = next.multiSelection
        _pendingCharStyle.value = null
        pendingStyleAnchor = null
        breakUndoCoalescing()
        _canUndo.value = true
        _canRedo.value = redoStack.isNotEmpty()
        bumpSelectionSync()
    }

    fun saveDocument(customFonts: List<OfficeFontDescriptor>, password: String? = null, labelVersion: String? = null) {
        viewModelScope.launch {
            _saveStatus.value = "Saving..."
            repo.saveDocument(_doc.value, customFonts, password)
            if (!labelVersion.isNullOrBlank()) {
                repo.saveVersionSnapshot(_doc.value, labelVersion)
            }
            _saveStatus.value = "Saved"
            _snackbarMsg.value = "Document saved"
        }
    }

    fun updateTitle(newTitle: String) {
        mutateDoc { it.copy(title = newTitle) }
    }

    fun toggleLanguage() {
        val next = if (_doc.value.languageCode.startsWith("bn")) "en-US" else "bn-BD"
        val targetFont = if (next == "bn-BD") "SolaimanLipi" else "Calibri"
        breakUndoCoalescing()
        mutateDoc { d ->
            val targetId = currentParagraph()?.id
            d.copy(
                languageCode = next,
                blocks = d.blocks.map { blk ->
                    if (blk.id == targetId && blk is ParagraphBlock) {
                        blk.copy(runs = blk.runs.map { it.copy(fontFamily = targetFont) })
                    } else blk
                }
            )
        }
        _snackbarMsg.value = if (next == "bn-BD") "Language: বাংলা (SolaimanLipi)" else "Language: English (Calibri)"
    }

    fun applyTheme(themeName: String) {
        val (font, accentHex, headingHex) = when (themeName) {
            "Academic Serif" -> Triple("Times New Roman", 0xFF1A1A1A, 0xFF2B2B2B)
            "Bengali Editorial" -> Triple("SolaimanLipi", 0xFF1A1A1A, 0xFF0B5394)
            else -> Triple("Calibri", 0xFF1A1A1A, 0xFF185ABD)
        }
        mutateDoc { d ->
            d.copy(
                themeName = themeName,
                languageCode = if (themeName == "Bengali Editorial") "bn-BD" else d.languageCode,
                blocks = d.blocks.map { blk ->
                    if (blk is ParagraphBlock) {
                        val isHead = blk.styleName.startsWith("Heading") || blk.styleName == "Title"
                        blk.copy(runs = blk.runs.map { r ->
                            r.copy(
                                fontFamily = font,
                                colorHex = if (isHead) headingHex else accentHex
                            )
                        })
                    } else blk
                }
            )
        }
        _snackbarMsg.value = "Applied theme: $themeName"
    }

    fun getPageIndexForBlock(blockId: String?): Int {
        if (blockId == null) return 1
        var page = 1
        for (blk in _doc.value.blocks) {
            if (blk.id == blockId) return page
            if (blk is PageBreakBlock) page++
        }
        return 1
    }

    // --- Run-Based Paragraph & Font Editing ---

    fun currentParagraph(): ParagraphBlock? {
        val id = _selectedBlockId.value
        return _doc.value.blocks.firstOrNull { it.id == id } as? ParagraphBlock
            ?: _doc.value.blocks.filterIsInstance<ParagraphBlock>().firstOrNull()
    }

    fun updateParagraphText(blockId: String, newText: String) {
        val para = _doc.value.blocks.firstOrNull { it.id == blockId } as? ParagraphBlock ?: return
        val oldText = para.plainText()
        if (oldText == newText) return
        val oldSel = if (_selectedBlockId.value == blockId) _selection.value else TextRange(oldText.length)
        applyTextEdit(
            blockId = blockId,
            oldText = oldText,
            oldSelection = oldSel,
            newText = newText,
            newSelection = TextRange(newText.length),
            hasImeComposition = false
        )
    }

    fun applyTextEdit(
        blockId: String,
        oldText: String,
        oldSelection: TextRange,
        newText: String,
        newSelection: TextRange,
        hasImeComposition: Boolean = false
    ) {
        val para = _doc.value.blocks.firstOrNull { it.id == blockId } as? ParagraphBlock ?: return
        val actualOldText = para.plainText()
        if (actualOldText == newText) {
            updateSelection(blockId, newSelection)
            return
        }

        // Clear multi-selection if user begins typing in a paragraph
        if (_multiSelection.value != null) {
            deleteMultiSelection()
            val refreshed = _doc.value.blocks.firstOrNull { it.id == _selectedBlockId.value } as? ParagraphBlock ?: return
            val diff = RunEditingEngine.computeTextDiff(
                actualOldText,
                oldSelection.start,
                oldSelection.end,
                newText,
                newSelection.start,
                newSelection.end
            )
            val ins = diff.third
            if (ins.isNotEmpty()) {
                if (ins.contains("\n")) {
                    pasteTextAt(refreshed.id, _selection.value, ins)
                } else {
                    val cur = _selection.value
                    val activeStyle = _pendingCharStyle.value
                        ?: RunEditingEngine.effectiveRunAt(refreshed, cur.start)
                    val res = RunEditingEngine.applySplice(
                        para = refreshed,
                        deleteStart = cur.start,
                        deleteEnd = cur.end,
                        insertedRuns = listOf(activeStyle.copy(id = UUID.randomUUID().toString(), text = ins)),
                        fallbackStyle = activeStyle,
                        consumedPending = _pendingCharStyle.value != null
                    )
                    mutateDoc(coalesceTypingKey = refreshed.id) { d ->
                        d.copy(blocks = d.blocks.map { if (it.id == refreshed.id) res.paragraph else it })
                    }
                    _selection.value = TextRange(res.newCursor)
                    _pendingCharStyle.value = null
                    pendingStyleAnchor = null
                    bumpSelectionSync()
                }
            }
            return
        }

        val (rawDelStart, rawDelEnd, inserted) = RunEditingEngine.computeTextDiff(
            oldText = actualOldText,
            oldSelStart = oldSelection.start,
            oldSelEnd = oldSelection.end,
            newText = newText,
            newSelStart = newSelection.start,
            newSelEnd = newSelection.end
        )

        // Intercept soft-keyboard Enter insertion ("\n") -> split paragraph cleanly
        if (!hasImeComposition && inserted == "\n") {
            splitParagraphAtCursor(blockId, TextRange(rawDelStart, rawDelEnd))
            return
        }

        // Intercept multi-line paste via BasicTextField menu or IME
        if (!hasImeComposition && inserted.contains("\n")) {
            pasteTextAt(blockId, TextRange(rawDelStart, rawDelEnd), inserted)
            return
        }

        // Handle IME single-code-unit backspace that tries to break a Bengali conjunct cluster
        if (!hasImeComposition && inserted.isEmpty() && rawDelEnd > rawDelStart) {
            val boundaries = GraphemeClusterHelper.clusterBoundaries(actualOldText)
            if (!boundaries.contains(rawDelStart) || !boundaries.contains(rawDelEnd)) {
                val (snappedStart, snappedEnd) = GraphemeClusterHelper.snapRangeToClusters(actualOldText, rawDelStart, rawDelEnd)
                val res = RunEditingEngine.applySplice(
                    para = para,
                    deleteStart = snappedStart,
                    deleteEnd = snappedEnd,
                    insertedRuns = emptyList(),
                    fallbackStyle = RunEditingEngine.effectiveRunAt(para, snappedEnd)
                )
                val snappedCursor = GraphemeClusterHelper.snapOffsetToCluster(res.paragraph.plainText(), res.newCursor)
                mutateDoc(coalesceTypingKey = blockId) { d ->
                    d.copy(blocks = d.blocks.map { if (it.id == blockId) res.paragraph else it })
                }
                _selectedBlockId.value = blockId
                _selection.value = TextRange(snappedCursor)
                _pendingCharStyle.value = null
                pendingStyleAnchor = null
                bumpSelectionSync()
                return
            }
        }

        val activePending = if (pendingStyleAnchor == null || pendingStyleAnchor == (blockId to oldSelection.start) || oldSelection.start != oldSelection.end) {
            _pendingCharStyle.value
        } else null

        val result = RunEditingEngine.applyTextEdit(
            para = para,
            oldText = actualOldText,
            oldSelStart = oldSelection.start,
            oldSelEnd = oldSelection.end,
            newText = newText,
            newSelStart = newSelection.start,
            newSelEnd = newSelection.end,
            pendingStyle = activePending,
            trackChanges = _doc.value.trackChangesEnabled
        )

        mutateDoc(coalesceTypingKey = blockId) { d ->
            d.copy(blocks = d.blocks.map { if (it.id == blockId) result.paragraph else it })
        }

        _selectedBlockId.value = blockId
        val resultText = result.paragraph.plainText()
        val targetCursor = if (inserted.isEmpty()) {
            GraphemeClusterHelper.snapOffsetToCluster(resultText, result.newCursor)
        } else {
            newSelection.start.coerceIn(0, resultText.length)
        }
        _selection.value = if (newSelection.collapsed) {
            TextRange(targetCursor)
        } else {
            TextRange(
                newSelection.start.coerceIn(0, resultText.length),
                newSelection.end.coerceIn(0, resultText.length)
            )
        }

        if (result.consumedPendingStyle) {
            _pendingCharStyle.value = null
            pendingStyleAnchor = null
        } else if (_pendingCharStyle.value != null) {
            pendingStyleAnchor = blockId to _selection.value.start
        }
        refreshSelectionFormatState()
    }

    fun applyCharFormat(
        selection: TextRange = _selection.value,
        transform: (TextRun) -> TextRun
    ) {
        val current = _doc.value
        if (current.isReadOnly) {
            _snackbarMsg.value = "Document is Read-Only"
            return
        }
        breakUndoCoalescing()

        val multi = _multiSelection.value
        if (multi != null) {
            val norm = normalizeMultiSelection(current, multi)
            if (norm != null) {
                mutateDoc { d ->
                    d.copy(blocks = d.blocks.mapIndexed { idx, blk ->
                        if (idx in norm.startIdx..norm.endIdx && blk is ParagraphBlock) {
                            val r = norm.ranges[blk.id] ?: (0 to blk.plainText().length)
                            if (r.first < r.second || blk.plainText().isEmpty()) {
                                RunEditingEngine.applyCharFormat(blk, r.first, r.second, transform)
                            } else blk
                        } else blk
                    })
                }
                _pendingCharStyle.value = null
                pendingStyleAnchor = null
                refreshSelectionFormatState()
                return
            }
        }

        val para = currentParagraph() ?: return
        val text = para.plainText()
        val lo = minOf(selection.start, selection.end).coerceIn(0, text.length)
        val hi = maxOf(selection.start, selection.end).coerceIn(0, text.length)

        if (lo < hi) {
            val updatedPara = RunEditingEngine.applyCharFormat(para, lo, hi, transform)
            mutateDoc { d ->
                d.copy(blocks = d.blocks.map { if (it.id == para.id) updatedPara else it })
            }
            _pendingCharStyle.value = null
            pendingStyleAnchor = null
            refreshSelectionFormatState()
        } else {
            val base = _pendingCharStyle.value ?: RunEditingEngine.effectiveRunAt(para, lo, null)
            val nextPending = transform(base).copy(text = "")
            _pendingCharStyle.value = nextPending
            pendingStyleAnchor = para.id to lo
            if (text.isEmpty()) {
                mutateDoc { d ->
                    d.copy(blocks = d.blocks.map { blk ->
                        if (blk.id == para.id && blk is ParagraphBlock) {
                            blk.copy(runs = listOf(nextPending))
                        } else blk
                    })
                }
            } else {
                refreshSelectionFormatState()
            }
        }
    }

    fun transformCurrentRun(transform: (TextRun) -> TextRun) {
        applyCharFormat(_selection.value, transform)
    }

    fun transformCurrentParagraph(transform: (ParagraphBlock) -> ParagraphBlock) {
        breakUndoCoalescing()
        val multi = _multiSelection.value
        if (multi != null) {
            val norm = normalizeMultiSelection(_doc.value, multi)
            if (norm != null) {
                mutateDoc { d ->
                    d.copy(blocks = d.blocks.mapIndexed { idx, blk ->
                        if (idx in norm.startIdx..norm.endIdx && blk is ParagraphBlock) {
                            transform(blk)
                        } else blk
                    })
                }
                return
            }
        }
        val targetId = currentParagraph()?.id ?: return
        mutateDoc { d ->
            d.copy(blocks = d.blocks.map { blk ->
                if (blk.id == targetId && blk is ParagraphBlock) transform(blk) else blk
            })
        }
    }

    fun insertNewParagraphAfter(blockId: String? = _selectedBlockId.value) {
        breakUndoCoalescing()
        val sourcePara = _doc.value.blocks.firstOrNull { it.id == blockId } as? ParagraphBlock
        val baseStyle = sourcePara?.let { RunEditingEngine.effectiveRunAt(it, it.plainText().length) } ?: TextRun()
        val newPara = (sourcePara?.copy(
            id = UUID.randomUUID().toString(),
            dropCap = false,
            dropCapInMargin = false,
            runs = listOf(baseStyle.copy(id = UUID.randomUUID().toString(), text = ""))
        ) ?: ParagraphBlock(runs = listOf(baseStyle.copy(text = ""))))
        mutateDoc { d ->
            val list = d.blocks.toMutableList()
            val idx = list.indexOfFirst { it.id == blockId }
            if (idx >= 0) list.add(idx + 1, newPara) else list.add(newPara)
            d.copy(blocks = list)
        }
        _selectedBlockId.value = newPara.id
        _selection.value = TextRange.Zero
        _multiSelection.value = null
        _pendingCharStyle.value = null
        bumpSelectionSync()
    }

    fun splitParagraphAtCursor(
        blockId: String? = _selectedBlockId.value,
        cursorRange: TextRange = _selection.value
    ) {
        if (_doc.value.isReadOnly) {
            _snackbarMsg.value = "Document is Read-Only"
            return
        }
        breakUndoCoalescing()

        if (_multiSelection.value != null) {
            deleteMultiSelection()
        }

        val targetId = blockId ?: _selectedBlockId.value ?: currentParagraph()?.id ?: return
        val para = _doc.value.blocks.firstOrNull { it.id == targetId } as? ParagraphBlock ?: return

        // Enter on empty list item exits the list cleanly (Word behavior)
        if (para.listType != ListType.NONE && para.plainText().isEmpty()) {
            mutateDoc { d ->
                d.copy(blocks = d.blocks.map { b ->
                    if (b.id == para.id && b is ParagraphBlock) {
                        b.copy(
                            listType = ListType.NONE,
                            listLevel = 0,
                            leftIndentPt = 0f,
                            firstLineIndentPt = 0f,
                            hangingIndentPt = 0f
                        )
                    } else b
                })
            }
            _selectedBlockId.value = para.id
            _selection.value = TextRange.Zero
            _pendingCharStyle.value = null
            pendingStyleAnchor = null
            bumpSelectionSync()
            return
        }

        val (firstPara, secondPara) = RunEditingEngine.splitParagraphAt(
            para = para,
            selStart = cursorRange.start,
            selEnd = cursorRange.end,
            pendingStyle = _pendingCharStyle.value
        )

        mutateDoc { d ->
            val updated = mutableListOf<DocBlock>()
            d.blocks.forEach { b ->
                if (b.id == para.id) {
                    updated.add(firstPara)
                    updated.add(secondPara)
                } else {
                    updated.add(b)
                }
            }
            d.copy(blocks = updated)
        }

        _selectedBlockId.value = secondPara.id
        _selection.value = TextRange.Zero
        _multiSelection.value = null
        _pendingCharStyle.value = null
        pendingStyleAnchor = null
        bumpSelectionSync()
    }

    fun insertSoftLineBreak(
        blockId: String? = _selectedBlockId.value,
        cursorRange: TextRange = _selection.value
    ) {
        val targetId = blockId ?: _selectedBlockId.value ?: currentParagraph()?.id ?: return
        val para = _doc.value.blocks.firstOrNull { it.id == targetId } as? ParagraphBlock ?: return
        breakUndoCoalescing()
        val style = _pendingCharStyle.value ?: RunEditingEngine.effectiveRunAt(para, cursorRange.start)
        val res = RunEditingEngine.applySplice(
            para = para,
            deleteStart = cursorRange.start,
            deleteEnd = cursorRange.end,
            insertedRuns = listOf(style.copy(id = UUID.randomUUID().toString(), text = "\n")),
            fallbackStyle = style,
            consumedPending = _pendingCharStyle.value != null
        )
        mutateDoc { d ->
            d.copy(blocks = d.blocks.map { if (it.id == para.id) res.paragraph else it })
        }
        _selectedBlockId.value = para.id
        _selection.value = TextRange(res.newCursor)
        _pendingCharStyle.value = null
        pendingStyleAnchor = null
        bumpSelectionSync()
    }

    fun mergeWithPreviousParagraph(blockId: String? = _selectedBlockId.value) {
        val targetId = blockId ?: _selectedBlockId.value ?: return
        val blocks = _doc.value.blocks
        val idx = blocks.indexOfFirst { it.id == targetId }
        if (idx <= 0) return
        val curPara = blocks[idx] as? ParagraphBlock ?: return
        val prev = blocks[idx - 1]
        breakUndoCoalescing()

        if (prev is ParagraphBlock) {
            val (merged, joinOffset) = RunEditingEngine.mergeParagraphs(prev, curPara)
            mutateDoc { d ->
                val list = d.blocks.toMutableList()
                list[idx - 1] = merged
                list.removeAt(idx)
                d.copy(blocks = list)
            }
            _selectedBlockId.value = merged.id
            _selection.value = TextRange(joinOffset)
            _multiSelection.value = null
            _pendingCharStyle.value = null
            pendingStyleAnchor = null
            bumpSelectionSync()
        } else if (prev is PageBreakBlock || prev is ColumnBreakBlock) {
            mutateDoc { d ->
                val list = d.blocks.toMutableList()
                list.removeAt(idx - 1)
                d.copy(blocks = list)
            }
            _selectedBlockId.value = curPara.id
            _selection.value = TextRange.Zero
            bumpSelectionSync()
        }
    }

    fun mergeWithNextParagraph(blockId: String? = _selectedBlockId.value) {
        val targetId = blockId ?: _selectedBlockId.value ?: return
        val blocks = _doc.value.blocks
        val idx = blocks.indexOfFirst { it.id == targetId }
        if (idx < 0 || idx >= blocks.lastIndex) return
        val curPara = blocks[idx] as? ParagraphBlock ?: return
        val next = blocks[idx + 1]
        breakUndoCoalescing()

        if (next is ParagraphBlock) {
            val (merged, joinOffset) = RunEditingEngine.mergeParagraphs(curPara, next)
            mutateDoc { d ->
                val list = d.blocks.toMutableList()
                list[idx] = merged
                list.removeAt(idx + 1)
                d.copy(blocks = list)
            }
            _selectedBlockId.value = merged.id
            _selection.value = TextRange(joinOffset)
            _multiSelection.value = null
            _pendingCharStyle.value = null
            pendingStyleAnchor = null
            bumpSelectionSync()
        } else if (next is PageBreakBlock || next is ColumnBreakBlock) {
            mutateDoc { d ->
                val list = d.blocks.toMutableList()
                list.removeAt(idx + 1)
                d.copy(blocks = list)
            }
            _selectedBlockId.value = curPara.id
            _selection.value = TextRange(curPara.plainText().length)
            bumpSelectionSync()
        }
    }

    fun deleteMultiSelection() {
        val multi = _multiSelection.value ?: return
        val current = _doc.value
        val norm = normalizeMultiSelection(current, multi) ?: return
        val startBlock = current.blocks.getOrNull(norm.startIdx) as? ParagraphBlock
        val endBlock = current.blocks.getOrNull(norm.endIdx) as? ParagraphBlock
        if (startBlock == null || endBlock == null) {
            _multiSelection.value = null
            return
        }
        breakUndoCoalescing()
        val sOff = (norm.ranges[startBlock.id]?.first ?: 0).coerceIn(0, startBlock.plainText().length)
        val eOff = (norm.ranges[endBlock.id]?.second ?: endBlock.plainText().length).coerceIn(0, endBlock.plainText().length)

        if (startBlock.id == endBlock.id) {
            val res = RunEditingEngine.applySplice(startBlock, sOff, eOff, emptyList())
            mutateDoc { d ->
                d.copy(blocks = d.blocks.map { if (it.id == startBlock.id) res.paragraph else it })
            }
            _multiSelection.value = null
            _selectedBlockId.value = startBlock.id
            _selection.value = TextRange(res.newCursor)
            _pendingCharStyle.value = null
            bumpSelectionSync()
            return
        }

        val headPara = RunEditingEngine.applySplice(startBlock, sOff, startBlock.plainText().length, emptyList()).paragraph
        val tailPara = RunEditingEngine.applySplice(endBlock, 0, eOff, emptyList()).paragraph
        val (merged, joinOffset) = RunEditingEngine.mergeParagraphs(headPara, tailPara)

        mutateDoc { d ->
            val newBlocks = mutableListOf<DocBlock>()
            d.blocks.forEachIndexed { idx, blk ->
                when {
                    idx < norm.startIdx || idx > norm.endIdx -> newBlocks.add(blk)
                    idx == norm.startIdx -> newBlocks.add(merged)
                    // blocks strictly between and endIdx are removed
                }
            }
            d.copy(blocks = newBlocks.ifEmpty { listOf(ParagraphBlock()) })
        }
        _multiSelection.value = null
        _selectedBlockId.value = merged.id
        _selection.value = TextRange(joinOffset)
        _pendingCharStyle.value = null
        pendingStyleAnchor = null
        bumpSelectionSync()
    }

    fun deleteBackward(
        blockId: String? = _selectedBlockId.value,
        cursorRange: TextRange = _selection.value
    ) {
        if (_multiSelection.value != null) {
            deleteMultiSelection()
            return
        }
        val targetId = blockId ?: _selectedBlockId.value ?: return
        val para = _doc.value.blocks.firstOrNull { it.id == targetId } as? ParagraphBlock ?: return
        val lo = minOf(cursorRange.start, cursorRange.end).coerceIn(0, para.plainText().length)
        val hi = maxOf(cursorRange.start, cursorRange.end).coerceIn(0, para.plainText().length)

        if (lo == 0 && hi == 0) {
            mergeWithPreviousParagraph(targetId)
            return
        }
        val res = RunEditingEngine.deleteBackwardCluster(para, lo, hi)
        mutateDoc(coalesceTypingKey = if (lo == hi) targetId else null) { d ->
            d.copy(blocks = d.blocks.map { if (it.id == targetId) res.paragraph else it })
        }
        _selectedBlockId.value = targetId
        _selection.value = TextRange(res.newCursor)
        _pendingCharStyle.value = null
        pendingStyleAnchor = null
        bumpSelectionSync()
    }

    fun deleteForward(
        blockId: String? = _selectedBlockId.value,
        cursorRange: TextRange = _selection.value
    ) {
        if (_multiSelection.value != null) {
            deleteMultiSelection()
            return
        }
        val targetId = blockId ?: _selectedBlockId.value ?: return
        val para = _doc.value.blocks.firstOrNull { it.id == targetId } as? ParagraphBlock ?: return
        val textLen = para.plainText().length
        val lo = minOf(cursorRange.start, cursorRange.end).coerceIn(0, textLen)
        val hi = maxOf(cursorRange.start, cursorRange.end).coerceIn(0, textLen)

        if (lo == textLen && hi == textLen) {
            mergeWithNextParagraph(targetId)
            return
        }
        val res = RunEditingEngine.deleteForwardCluster(para, lo, hi)
        mutateDoc(coalesceTypingKey = if (lo == hi) targetId else null) { d ->
            d.copy(blocks = d.blocks.map { if (it.id == targetId) res.paragraph else it })
        }
        _selectedBlockId.value = targetId
        _selection.value = TextRange(res.newCursor)
        _pendingCharStyle.value = null
        pendingStyleAnchor = null
        bumpSelectionSync()
    }

    fun moveCursorLeft(blockId: String? = _selectedBlockId.value, extendSelection: Boolean = false) {
        val targetId = blockId ?: _selectedBlockId.value ?: return
        val para = _doc.value.blocks.firstOrNull { it.id == targetId } as? ParagraphBlock ?: return
        val text = para.plainText()
        val cur = _selection.value
        val activeEnd = cur.end.coerceIn(0, text.length)

        if (!extendSelection && !cur.collapsed) {
            val lo = minOf(cur.start, cur.end)
            updateSelection(targetId, TextRange(lo))
            bumpSelectionSync()
            return
        }
        if (activeEnd > 0) {
            val prev = GraphemeClusterHelper.previousClusterStart(text, activeEnd)
            val nextRange = if (extendSelection) TextRange(cur.start, prev) else TextRange(prev)
            updateSelection(targetId, nextRange)
            bumpSelectionSync()
        } else if (!extendSelection) {
            val blocks = _doc.value.blocks
            val idx = blocks.indexOfFirst { it.id == targetId }
            val prevPara = blocks.subList(0, idx.coerceAtLeast(0)).filterIsInstance<ParagraphBlock>().lastOrNull()
            if (prevPara != null) {
                _selectedBlockId.value = prevPara.id
                _selection.value = TextRange(prevPara.plainText().length)
                _pendingCharStyle.value = null
                pendingStyleAnchor = null
                breakUndoCoalescing()
                bumpSelectionSync()
            }
        }
    }

    fun moveCursorRight(blockId: String? = _selectedBlockId.value, extendSelection: Boolean = false) {
        val targetId = blockId ?: _selectedBlockId.value ?: return
        val para = _doc.value.blocks.firstOrNull { it.id == targetId } as? ParagraphBlock ?: return
        val text = para.plainText()
        val cur = _selection.value
        val activeEnd = cur.end.coerceIn(0, text.length)

        if (!extendSelection && !cur.collapsed) {
            val hi = maxOf(cur.start, cur.end)
            updateSelection(targetId, TextRange(hi))
            bumpSelectionSync()
            return
        }
        if (activeEnd < text.length) {
            val next = GraphemeClusterHelper.nextClusterEnd(text, activeEnd)
            val nextRange = if (extendSelection) TextRange(cur.start, next) else TextRange(next)
            updateSelection(targetId, nextRange)
            bumpSelectionSync()
        } else if (!extendSelection) {
            val blocks = _doc.value.blocks
            val idx = blocks.indexOfFirst { it.id == targetId }
            val nextPara = if (idx >= 0 && idx < blocks.lastIndex) {
                blocks.subList(idx + 1, blocks.size).filterIsInstance<ParagraphBlock>().firstOrNull()
            } else null
            if (nextPara != null) {
                _selectedBlockId.value = nextPara.id
                _selection.value = TextRange.Zero
                _pendingCharStyle.value = null
                pendingStyleAnchor = null
                breakUndoCoalescing()
                bumpSelectionSync()
            }
        }
    }

    fun applyStyle(styleName: String) {
        breakUndoCoalescing()
        val custom = _doc.value.customStyles.firstOrNull { it.name.equals(styleName, ignoreCase = true) }
        if (custom != null) {
            transformCurrentParagraph { p ->
                p.copy(
                    styleName = custom.name,
                    spaceAfterPt = custom.spaceAfterPt,
                    runs = p.runs.map {
                        it.copy(
                            fontFamily = custom.fontFamily,
                            fontSizePt = custom.fontSizePt,
                            bold = custom.bold,
                            italic = custom.italic,
                            colorHex = custom.colorHex
                        )
                    }
                )
            }
            return
        }
        data class StyleSpec(
            val size: Float,
            val bold: Boolean,
            val italic: Boolean,
            val color: Long,
            val spaceAfter: Float = 8f,
            val leftIndent: Float = 0f,
            val borderLeft: Boolean = false,
            val borderBottom: Boolean = false,
            val alignment: TextAlignMode? = null,
            val listType: ListType? = null
        )
        val spec = when (styleName) {
            "Title" -> StyleSpec(26f, true, false, 0xFF185ABD, spaceAfter = 10f)
            "Subtitle" -> StyleSpec(14f, false, true, 0xFF595959, spaceAfter = 10f)
            "Heading 1" -> StyleSpec(18f, true, false, 0xFF185ABD, spaceAfter = 6f)
            "Heading 2" -> StyleSpec(15f, true, false, 0xFF103F91, spaceAfter = 6f)
            "Heading 3" -> StyleSpec(13f, true, false, 0xFF201F1E, spaceAfter = 4f)
            "Heading 4" -> StyleSpec(12f, true, true, 0xFF2B579A, spaceAfter = 4f)
            "No Spacing" -> StyleSpec(11.5f, false, false, 0xFF1A1A1A, spaceAfter = 0f)
            "Subtle Emphasis" -> StyleSpec(12f, false, true, 0xFF595959)
            "Emphasis" -> StyleSpec(12f, false, true, 0xFF1A1A1A)
            "Intense Emphasis" -> StyleSpec(12f, true, true, 0xFF185ABD)
            "Strong" -> StyleSpec(12f, true, false, 0xFF1A1A1A)
            "Quote" -> StyleSpec(12f, false, true, 0xFF404040, spaceAfter = 8f, leftIndent = 24f, borderLeft = true)
            "Intense Quote" -> StyleSpec(12.5f, true, true, 0xFF185ABD, spaceAfter = 10f, leftIndent = 24f, borderLeft = true, borderBottom = true, alignment = TextAlignMode.CENTER)
            "List Paragraph" -> StyleSpec(12f, false, false, 0xFF1A1A1A, spaceAfter = 4f, leftIndent = 18f, listType = ListType.BULLET)
            else -> StyleSpec(12f, false, false, 0xFF1A1A1A)
        }
        transformCurrentParagraph { p ->
            p.copy(
                styleName = styleName,
                spaceAfterPt = spec.spaceAfter,
                leftIndentPt = if (spec.leftIndent > 0f) spec.leftIndent else p.leftIndentPt,
                alignment = spec.alignment ?: p.alignment,
                listType = spec.listType ?: p.listType,
                borders = if (spec.borderLeft || spec.borderBottom) {
                    p.borders.copy(left = spec.borderLeft, bottom = spec.borderBottom, colorHex = 0xFF185ABD)
                } else p.borders,
                runs = p.runs.map {
                    it.copy(
                        fontSizePt = spec.size,
                        bold = spec.bold,
                        italic = spec.italic,
                        colorHex = spec.color
                    )
                }
            )
        }
    }

    fun saveCurrentAsCustomStyle(name: String) {
        val cleanName = name.trim()
        if (cleanName.isEmpty()) return
        val p = currentParagraph() ?: return
        val r = RunEditingEngine.runsInRange(p, _selection.value.start, _selection.value.end, _pendingCharStyle.value).firstOrNull() ?: TextRun()
        val def = CustomStyleDef(
            name = cleanName,
            fontFamily = r.fontFamily,
            fontSizePt = r.fontSizePt,
            bold = r.bold,
            italic = r.italic,
            colorHex = r.colorHex,
            spaceAfterPt = p.spaceAfterPt
        )
        mutateDoc { d ->
            val updated = d.customStyles.filterNot { it.name.equals(cleanName, ignoreCase = true) } + def
            d.copy(customStyles = updated)
        }
        applyStyle(cleanName)
        _snackbarMsg.value = "Saved style \"$cleanName\""
    }

    fun changeCase(mode: String) {
        breakUndoCoalescing()
        val multi = _multiSelection.value
        if (multi != null) {
            val norm = normalizeMultiSelection(_doc.value, multi)
            if (norm != null) {
                mutateDoc { d ->
                    d.copy(blocks = d.blocks.mapIndexed { idx, blk ->
                        if (idx in norm.startIdx..norm.endIdx && blk is ParagraphBlock) {
                            val r = norm.ranges[blk.id] ?: (0 to blk.plainText().length)
                            RunEditingEngine.applyCaseToRuns(blk, r.first, r.second, mode)
                        } else blk
                    })
                }
                return
            }
        }
        val p = currentParagraph() ?: return
        val sel = _selection.value
        val updated = RunEditingEngine.applyCaseToRuns(p, sel.start, sel.end, mode)
        mutateDoc { d ->
            d.copy(blocks = d.blocks.map { if (it.id == p.id) updated else it })
        }
    }

    private fun clearRunToNormal(tr: TextRun, norm: NormalStyleConfig): TextRun =
        norm.toBaseTextRun(tr.text).copy(
            id = tr.id,
            hyperlinkUrl = tr.hyperlinkUrl,
            bookmarkName = tr.bookmarkName,
            isTrackedInsertion = tr.isTrackedInsertion,
            isTrackedDeletion = tr.isTrackedDeletion,
            author = tr.author
        )

    private fun clearParagraphToNormal(p: ParagraphBlock, norm: NormalStyleConfig): ParagraphBlock {
        val clearedRuns = p.runs.map { r ->
            if (r.isTrackedDeletion || r.hidden) r else clearRunToNormal(r, norm)
        }
        val visible = clearedRuns.filter { !it.isTrackedDeletion && !it.hidden }
        val hidden = clearedRuns.filter { it.isTrackedDeletion || it.hidden }
        return p.copy(
            styleName = "Normal",
            alignment = TextAlignMode.LEFT,
            lineSpacing = norm.lineSpacing,
            spaceBeforePt = 0f,
            spaceAfterPt = norm.spaceAfterPt,
            leftIndentPt = 0f,
            rightIndentPt = 0f,
            firstLineIndentPt = 0f,
            hangingIndentPt = 0f,
            listType = ListType.NONE,
            listLevel = 0,
            borders = ParagraphBorders(),
            shadingColorHex = null,
            dropCap = false,
            dropCapInMargin = false,
            runs = RunEditingEngine.mergeAdjacentRuns(visible, norm.toBaseTextRun()) + hidden
        )
    }

    fun clearFormatting() {
        if (_doc.value.isReadOnly) {
            _snackbarMsg.value = "Document is Read-Only"
            return
        }
        breakUndoCoalescing()
        val norm = _doc.value.normalStyle
        val multi = _multiSelection.value
        if (multi != null) {
            val normalized = normalizeMultiSelection(_doc.value, multi)
            if (normalized != null) {
                mutateDoc { d ->
                    d.copy(blocks = d.blocks.mapIndexed { idx, blk ->
                        if (idx in normalized.startIdx..normalized.endIdx && blk is ParagraphBlock) {
                            val r = normalized.ranges[blk.id] ?: (0 to blk.plainText().length)
                            if (r.first == 0 && r.second == blk.plainText().length) {
                                clearParagraphToNormal(blk, norm)
                            } else {
                                RunEditingEngine.applyCharFormat(blk, r.first, r.second) { tr ->
                                    clearRunToNormal(tr, norm)
                                }
                            }
                        } else blk
                    })
                }
                _pendingCharStyle.value = null
                pendingStyleAnchor = null
                refreshSelectionFormatState()
                return
            }
        }

        val p = currentParagraph() ?: return
        val text = p.plainText()
        val sel = _selection.value
        val lo = minOf(sel.start, sel.end).coerceIn(0, text.length)
        val hi = maxOf(sel.start, sel.end).coerceIn(0, text.length)

        if (lo < hi && !(lo == 0 && hi == text.length)) {
            applyCharFormat(sel) { tr -> clearRunToNormal(tr, norm) }
        } else {
            mutateDoc { d ->
                d.copy(blocks = d.blocks.map { blk ->
                    if (blk.id == p.id && blk is ParagraphBlock) {
                        clearParagraphToNormal(blk, norm)
                    } else blk
                })
            }
            _pendingCharStyle.value = null
            pendingStyleAnchor = null
            refreshSelectionFormatState()
        }
    }

    // --- Phase 3 Font Group Operations ---

    fun setFontFamily(familyName: String) {
        val clean = familyName.trim()
        if (clean.isEmpty()) return
        applyCharFormat { it.copy(fontFamily = clean) }
        viewModelScope.launch {
            runCatching { app.fontManager.markFontUsedByName(clean) }
        }
    }

    fun setFontSize(pt: Float) {
        val clamped = WordFontSizeSteps.clamp(pt)
        applyCharFormat { it.copy(fontSizePt = clamped) }
    }

    fun growFontSize() {
        applyCharFormat { it.copy(fontSizePt = WordFontSizeSteps.grow(it.fontSizePt)) }
    }

    fun shrinkFontSize() {
        applyCharFormat { it.copy(fontSizePt = WordFontSizeSteps.shrink(it.fontSizePt)) }
    }

    fun toggleSingleUnderline() {
        val curStyle = selectionFormatState.value.underlineStyle
        val isActive = curStyle != null && curStyle != UnderlineStyle.NONE
        val target = if (isActive) UnderlineStyle.NONE else UnderlineStyle.SINGLE
        applyCharFormat { it.withUnderlineStyle(target) }
    }

    fun setUnderlineStyle(style: UnderlineStyle, colorHex: Long? = null, keepExistingColor: Boolean = true) {
        applyCharFormat { tr ->
            val col = if (keepExistingColor) tr.underlineColorHex else colorHex
            tr.withUnderlineStyle(style, col)
        }
    }

    fun setUnderlineColor(colorHex: Long?) {
        applyCharFormat { tr ->
            val cur = tr.effectiveUnderlineStyle()
            val targetStyle = if (cur == UnderlineStyle.NONE) UnderlineStyle.SINGLE else cur
            tr.withUnderlineStyle(targetStyle, colorHex)
        }
    }

    fun toggleDoubleStrikethrough() {
        val target = !selectionFormatState.value.doubleStrikethrough
        applyCharFormat {
            it.copy(
                doubleStrikethrough = target,
                strikethrough = if (target) false else it.strikethrough
            )
        }
    }

    fun toggleSingleStrikethrough() {
        val target = !selectionFormatState.value.strikethrough
        applyCharFormat {
            it.copy(
                strikethrough = target,
                doubleStrikethrough = if (target) false else it.doubleStrikethrough
            )
        }
    }

    fun setTextEffect(effect: TextEffect, presetName: String? = null, effectColorHex: Long? = null) {
        applyTextEffectPreset(effect, presetName, effectColorHex)
    }

    fun applyTextEffectPreset(effect: TextEffect, presetName: String?, effectColorHex: Long? = null) {
        applyCharFormat {
            it.copy(
                textEffect = effect,
                textEffectPreset = if (effect == TextEffect.NONE) null else presetName,
                textEffectColorHex = if (effect == TextEffect.NONE) null else effectColorHex
            )
        }
    }

    fun clearTextEffects() {
        applyTextEffectPreset(TextEffect.NONE, null, null)
    }

    fun applyHighlightColor(hex: Long?) {
        if (hex != null) {
            _lastHighlightHex.value = hex
            _highlightPainterMode.value = true
        }
        applyCharFormat { it.copy(highlightHex = hex) }
    }

    fun applyHighlightPainterIfActive(blockId: String, range: TextRange) {
        if (!_highlightPainterMode.value || range.collapsed || _doc.value.isReadOnly) return
        _selectedBlockId.value = blockId
        _selection.value = range
        applyCharFormat(range) { it.copy(highlightHex = _lastHighlightHex.value) }
    }

    fun reapplyLastHighlight() {
        applyHighlightColor(_lastHighlightHex.value)
    }

    fun stopHighlighting() {
        _highlightPainterMode.value = false
        _snackbarMsg.value = "Highlighting stopped"
    }

    fun applyFontColor(hex: Long?) {
        if (hex != null) {
            _lastFontColorHex.value = hex
            _recentFontColors.update { prev ->
                (listOf(hex) + prev.filterNot { it == hex }).take(10)
            }
        }
        applyCharFormat { it.copy(colorHex = hex) }
    }

    fun reapplyLastFontColor() {
        applyFontColor(_lastFontColorHex.value)
    }

    fun applyFontDialog(spec: FontDialogApplySpec) {
        if (spec.updateColor && spec.colorHex != null) {
            _lastFontColorHex.value = spec.colorHex
            _recentFontColors.update { prev ->
                (listOf(spec.colorHex) + prev.filterNot { it == spec.colorHex }).take(10)
            }
        }
        applyCharFormat { tr ->
            val targetSize = spec.fontSizePt?.let { WordFontSizeSteps.clamp(it) } ?: tr.fontSizePt

            val nextSpacingType = when {
                spec.spacingType != null -> spec.spacingType
                spec.characterSpacingPt != null -> when {
                    spec.characterSpacingPt > 0.05f -> CharacterSpacingType.EXPANDED
                    spec.characterSpacingPt < -0.05f -> CharacterSpacingType.CONDENSED
                    else -> CharacterSpacingType.NORMAL
                }
                else -> tr.spacingType
            }
            val nextSpacingByPt = when {
                spec.spacingType != null -> if (nextSpacingType == CharacterSpacingType.NORMAL) 0f
                else kotlin.math.abs(spec.spacingByPt ?: tr.spacingByPt).coerceIn(0f, 1584f)
                spec.characterSpacingPt != null -> if (nextSpacingType == CharacterSpacingType.NORMAL) 0f
                else kotlin.math.abs(spec.characterSpacingPt).coerceIn(0f, 1584f)
                else -> tr.spacingByPt
            }
            val targetSpacingEm = when {
                spec.spacingType != null -> {
                    val signed = when (nextSpacingType) {
                        CharacterSpacingType.EXPANDED -> nextSpacingByPt
                        CharacterSpacingType.CONDENSED -> -nextSpacingByPt
                        CharacterSpacingType.NORMAL -> 0f
                    }
                    signed / targetSize.coerceAtLeast(1f)
                }
                spec.characterSpacingPt != null -> spec.characterSpacingPt / targetSize.coerceAtLeast(1f)
                else -> tr.characterSpacingEm
            }

            val nextPositionType = when {
                spec.positionType != null -> spec.positionType
                spec.baselineShiftPt != null -> when {
                    spec.baselineShiftPt > 0.05f -> CharacterPositionType.RAISED
                    spec.baselineShiftPt < -0.05f -> CharacterPositionType.LOWERED
                    else -> CharacterPositionType.NORMAL
                }
                else -> tr.positionType
            }
            val nextPositionByPt = when {
                spec.positionType != null -> if (nextPositionType == CharacterPositionType.NORMAL) 0f
                else kotlin.math.abs(spec.positionByPt ?: tr.positionByPt).coerceIn(0f, 1584f)
                spec.baselineShiftPt != null -> if (nextPositionType == CharacterPositionType.NORMAL) 0f
                else kotlin.math.abs(spec.baselineShiftPt).coerceIn(0f, 1584f)
                else -> tr.positionByPt
            }
            val nextBaselineShiftPt = when {
                spec.positionType != null -> when (nextPositionType) {
                    CharacterPositionType.RAISED -> nextPositionByPt
                    CharacterPositionType.LOWERED -> -nextPositionByPt
                    CharacterPositionType.NORMAL -> 0f
                }
                spec.baselineShiftPt != null -> spec.baselineShiftPt
                else -> tr.baselineShiftPt
            }

            val nextKerningEnabled = spec.kerningEnabled ?: if (spec.updateKerning) {
                spec.kerningMinPt != null
            } else tr.kerningEnabled
            val nextKerningMinPt = when {
                spec.kerningEnabled == false -> null
                spec.updateKerning -> spec.kerningMinPt ?: if (nextKerningEnabled) (tr.kerningMinPt ?: 12f) else null
                spec.kerningMinPt != null -> spec.kerningMinPt
                nextKerningEnabled -> tr.kerningMinPt ?: 12f
                else -> tr.kerningMinPt
            }

            val base = tr.copy(
                fontFamily = spec.fontFamily ?: tr.fontFamily,
                fontSizePt = targetSize,
                bold = spec.bold ?: tr.bold,
                italic = spec.italic ?: tr.italic,
                colorHex = if (spec.updateColor) spec.colorHex else tr.colorHex,
                strikethrough = spec.strikethrough ?: tr.strikethrough,
                doubleStrikethrough = spec.doubleStrikethrough ?: tr.doubleStrikethrough,
                superscript = spec.superscript ?: tr.superscript,
                subscript = spec.subscript ?: tr.subscript,
                smallCaps = spec.smallCaps ?: tr.smallCaps,
                allCaps = spec.allCaps ?: tr.allCaps,
                hidden = spec.hidden ?: tr.hidden,
                textScalePercent = spec.textScalePercent?.coerceIn(1, 600) ?: tr.textScalePercent,
                characterSpacingEm = targetSpacingEm,
                spacingType = nextSpacingType,
                spacingByPt = nextSpacingByPt,
                baselineShiftPt = nextBaselineShiftPt,
                positionType = nextPositionType,
                positionByPt = nextPositionByPt,
                kerningEnabled = nextKerningEnabled,
                kerningMinPt = nextKerningMinPt,
                ligatures = spec.ligatures ?: tr.ligatures,
                numberSpacing = spec.numberSpacing ?: tr.numberSpacing,
                numberForms = spec.numberForms ?: tr.numberForms,
                stylisticSet = spec.stylisticSet?.coerceIn(0, 20) ?: tr.stylisticSet,
                contextualAlternates = spec.contextualAlternates ?: tr.contextualAlternates,
                textEffect = if (spec.updateTextEffect) (spec.textEffect ?: TextEffect.NONE) else tr.textEffect,
                textEffectPreset = if (spec.updateTextEffect) {
                    if ((spec.textEffect ?: TextEffect.NONE) == TextEffect.NONE) null else spec.textEffectPreset
                } else tr.textEffectPreset,
                textEffectColorHex = if (spec.updateTextEffect) {
                    if ((spec.textEffect ?: TextEffect.NONE) == TextEffect.NONE) null else spec.textEffectColorHex
                } else tr.textEffectColorHex
            )
            val uStyle = spec.underlineStyle ?: base.effectiveUnderlineStyle()
            val uCol = if (spec.updateUnderlineColor) spec.underlineColorHex else base.underlineColorHex
            base.withUnderlineStyle(uStyle, uCol)
        }
        spec.fontFamily?.let { fam ->
            viewModelScope.launch { runCatching { app.fontManager.markFontUsedByName(fam) } }
        }
    }

    fun setAsDefaultFont(config: NormalStyleConfig, applyToAllFutureDocuments: Boolean) {
        if (_doc.value.isReadOnly) {
            _snackbarMsg.value = "Document is Read-Only"
            return
        }
        breakUndoCoalescing()
        mutateDoc { d ->
            d.copy(normalStyle = config)
        }
        if (applyToAllFutureDocuments) {
            runCatching { app.fontManager.saveDefaultNormalStyle(config) }
        }
        applyCharFormat {
            it.copy(
                fontFamily = config.fontFamily,
                fontSizePt = config.fontSizePt,
                bold = config.bold,
                italic = config.italic,
                colorHex = config.colorHex
            ).withUnderlineStyle(config.underlineStyle)
        }
        _snackbarMsg.value = if (applyToAllFutureDocuments) {
            "Default font set for all new documents (${config.fontFamily} ${WordFontSizeSteps.format(config.fontSizePt)} pt)"
        } else {
            "Default font set for this document (${config.fontFamily} ${WordFontSizeSteps.format(config.fontSizePt)} pt)"
        }
    }

    fun setBulletStyle(symbol: String) {
        transformCurrentParagraph { p ->
            val turningOff = p.listType == ListType.BULLET && p.bulletSymbol == symbol
            p.copy(
                listType = if (turningOff) ListType.NONE else ListType.BULLET,
                bulletSymbol = symbol
            )
        }
    }

    fun setNumberingStyle(style: String) {
        transformCurrentParagraph { p ->
            val turningOff = p.listType == ListType.NUMBERED && p.numberingStyle == style
            p.copy(
                listType = if (turningOff) ListType.NONE else ListType.NUMBERED,
                numberingStyle = style
            )
        }
    }

    fun toggleMultilevelList() {
        transformCurrentParagraph { p ->
            val nextType = if (p.listType == ListType.MULTILEVEL) ListType.NONE else ListType.MULTILEVEL
            p.copy(listType = nextType)
        }
    }

    fun increaseIndent() {
        transformCurrentParagraph { p ->
            val nextIndent = (p.leftIndentPt + 18f).coerceAtMost(144f)
            val nextLvl = if (p.listType != ListType.NONE) (p.listLevel + 1).coerceAtMost(4) else p.listLevel
            p.copy(leftIndentPt = nextIndent, listLevel = nextLvl)
        }
    }

    fun decreaseIndent() {
        transformCurrentParagraph { p ->
            val nextIndent = (p.leftIndentPt - 18f).coerceAtLeast(0f)
            val nextLvl = if (p.listType != ListType.NONE) (p.listLevel - 1).coerceAtLeast(0) else p.listLevel
            p.copy(leftIndentPt = nextIndent, listLevel = nextLvl)
        }
    }

    fun applyParagraphBorder(mode: String) {
        transformCurrentParagraph { p ->
            val nextBorders = when (mode) {
                "Bottom" -> p.borders.copy(bottom = !p.borders.bottom)
                "Top" -> p.borders.copy(top = !p.borders.top)
                "Left" -> p.borders.copy(left = !p.borders.left)
                "Right" -> p.borders.copy(right = !p.borders.right)
                "All", "Outside" -> ParagraphBorders(top = true, bottom = true, left = true, right = true, colorHex = p.borders.colorHex)
                "None" -> ParagraphBorders()
                else -> p.borders
            }
            p.copy(borders = nextBorders)
        }
    }

    fun setDropCap(dropped: Boolean, inMargin: Boolean = false) {
        transformCurrentParagraph { p ->
            p.copy(dropCap = dropped, dropCapInMargin = dropped && inMargin)
        }
    }

    fun setTextEffect(effect: TextEffect) {
        applyTextEffectPreset(effect, null, null)
    }

    fun removeHyperlink() {
        applyCharFormat { it.copy(hyperlinkUrl = null, colorHex = null).withUnderlineStyle(UnderlineStyle.NONE) }
    }

    fun sortParagraphs(ascending: Boolean) {
        breakUndoCoalescing()
        mutateDoc { d ->
            val targetId = _selectedBlockId.value
            val idx = d.blocks.indexOfFirst { it.id == targetId }
            val targetBlock = d.blocks.getOrNull(idx) as? ParagraphBlock
            if (targetBlock != null && targetBlock.listType != ListType.NONE) {
                var start = idx
                while (start > 0 && (d.blocks[start - 1] as? ParagraphBlock)?.listType != ListType.NONE &&
                    (d.blocks[start - 1] as? ParagraphBlock)?.listType != null) {
                    start--
                }
                var end = idx
                while (end < d.blocks.lastIndex && (d.blocks[end + 1] as? ParagraphBlock)?.listType != ListType.NONE &&
                    (d.blocks[end + 1] as? ParagraphBlock)?.listType != null) {
                    end++
                }
                val slice = d.blocks.subList(start, end + 1).filterIsInstance<ParagraphBlock>()
                val sorted = if (ascending) slice.sortedBy { it.plainText().lowercase() }
                else slice.sortedByDescending { it.plainText().lowercase() }
                val newList = d.blocks.toMutableList()
                sorted.forEachIndexed { offset, pb -> newList[start + offset] = pb }
                d.copy(blocks = newList)
            } else {
                val paras = d.blocks.filterIsInstance<ParagraphBlock>()
                    .filter { it.plainText().isNotBlank() && !it.styleName.startsWith("Heading") && it.styleName != "Title" }
                val sorted = if (ascending) paras.sortedBy { it.plainText().lowercase() }
                else paras.sortedByDescending { it.plainText().lowercase() }
                var sIdx = 0
                d.copy(blocks = d.blocks.map { b ->
                    if (b is ParagraphBlock && b.plainText().isNotBlank() && !b.styleName.startsWith("Heading") && b.styleName != "Title") {
                        sorted[sIdx++]
                    } else b
                })
            }
        }
        _snackbarMsg.value = if (ascending) "Sorted A → Z" else "Sorted Z → A"
    }

    // --- Clipboard, Copy/Paste Format & Format Painter ---

    private fun storeRichClipboard(payload: RichClipboardPayload) {
        _internalClipboardPayload.value = payload
        _internalClipboard.value = payload.plainText
        if (payload.plainText.isNotEmpty()) {
            if (richClipboardHistoryCache.size >= 30) {
                val oldestKey = richClipboardHistoryCache.keys.firstOrNull()
                if (oldestKey != null) richClipboardHistoryCache.remove(oldestKey)
            }
            richClipboardHistoryCache[payload.plainText] = payload
            _richClipboardKeys.value = richClipboardHistoryCache.keys.toSet()
            WordClipboardHelper.writeToSystemClipboard(app, payload)
            viewModelScope.launch { repo.addClipboardItem(payload.plainText) }
            _snackbarMsg.value = "Copied to clipboard"
        }
        refreshClipboardAvailability()
    }

    fun copySelection(): String {
        val multi = _multiSelection.value
        if (multi != null) {
            val norm = normalizeMultiSelection(_doc.value, multi)
            if (norm != null && norm.paragraphs.isNotEmpty()) {
                val hasRange = norm.paragraphs.size > 1 || norm.ranges.values.any { it.second > it.first }
                if (!hasRange) return ""
                val copiedParas = norm.paragraphs.map { p ->
                    val r = norm.ranges[p.id] ?: (0 to p.plainText().length)
                    CopiedParagraph(
                        runs = RunEditingEngine.extractRunsSlice(p, r.first, r.second),
                        paragraphFormat = CopiedParagraphFormat.fromParagraph(p),
                        hasParagraphFormat = true
                    )
                }
                val plain = copiedParas.joinToString("\n") { cp -> cp.runs.joinToString("") { it.text } }
                if (plain.isEmpty() && norm.paragraphs.size <= 1) return ""
                val html = WordClipboardHelper.toHtml(copiedParas)
                storeRichClipboard(RichClipboardPayload(plainText = plain, htmlText = html, paragraphs = copiedParas))
                return plain
            }
        }
        val p = currentParagraph() ?: return ""
        val sel = _selection.value
        val len = p.plainText().length
        val lo = minOf(sel.start, sel.end).coerceIn(0, len)
        val hi = maxOf(sel.start, sel.end).coerceIn(0, len)
        if (lo >= hi) {
            // Word behavior: Copy with empty/collapsed selection does nothing
            return ""
        }
        val runs = RunEditingEngine.extractRunsSlice(p, lo, hi)
        val txt = runs.joinToString("") { it.text }
        if (txt.isEmpty()) return ""
        val copied = listOf(CopiedParagraph(runs = runs, paragraphFormat = CopiedParagraphFormat.fromParagraph(p), hasParagraphFormat = true))
        val html = WordClipboardHelper.toHtml(copied)
        storeRichClipboard(RichClipboardPayload(plainText = txt, htmlText = html, paragraphs = copied))
        return txt
    }

    fun cutSelection(): String {
        if (!_hasTextSelection.value) return ""
        val txt = copySelection()
        if (txt.isEmpty() && _multiSelection.value == null) return ""
        breakUndoCoalescing()
        if (_multiSelection.value != null) {
            deleteMultiSelection()
            return txt
        }
        val p = currentParagraph() ?: return txt
        val sel = _selection.value
        val len = p.plainText().length
        val lo = minOf(sel.start, sel.end).coerceIn(0, len)
        val hi = maxOf(sel.start, sel.end).coerceIn(0, len)
        if (lo < hi) {
            val res = RunEditingEngine.applySplice(p, lo, hi, emptyList())
            mutateDoc { d ->
                d.copy(blocks = d.blocks.map { if (it.id == p.id) res.paragraph else it })
            }
            _selection.value = TextRange(res.newCursor)
            bumpSelectionSync()
        }
        return txt
    }

    fun copyCurrentBlock() {
        copySelection()
    }

    fun cutCurrentBlock(): String = cutSelection()

    fun copyAllText(): String {
        val paras = _doc.value.blocks.filterIsInstance<ParagraphBlock>()
        val copiedParas = paras.map { p ->
            CopiedParagraph(
                runs = RunEditingEngine.visibleRuns(p).map { it.copy(id = UUID.randomUUID().toString()) },
                paragraphFormat = CopiedParagraphFormat.fromParagraph(p),
                hasParagraphFormat = true
            )
        }
        val allText = _doc.value.blocks.joinToString("\n\n") { blk ->
            when (blk) {
                is ParagraphBlock -> blk.plainText()
                is TableBlock -> blk.rows.joinToString("\n") { r -> r.cells.joinToString("\t") { it.text } }
                is EquationBlock -> blk.latex
                is ShapeBlock -> blk.text
                else -> ""
            }
        }.trim()
        if (allText.isNotEmpty()) {
            val html = WordClipboardHelper.toHtml(copiedParas)
            _internalClipboardPayload.value = RichClipboardPayload(allText, html, copiedParas)
            _internalClipboard.value = allText
            richClipboardHistoryCache[allText] = _internalClipboardPayload.value!!
            _richClipboardKeys.value = richClipboardHistoryCache.keys.toSet()
            WordClipboardHelper.writeToSystemClipboard(app, _internalClipboardPayload.value!!)
            viewModelScope.launch { repo.addClipboardItem(allText) }
            refreshClipboardAvailability()
            _snackbarMsg.value = "Copied entire document text"
        }
        return allText
    }

    fun pasteFromSystemClipboard(
        mode: PasteMode = PasteMode.KEEP_SOURCE,
        context: Context = app
    ) {
        val snap = WordClipboardHelper.readSystemClipboard(context)
        if (mode == PasteMode.PICTURE) {
            val uri = snap.imageUri
            if (uri != null) {
                insertImageUri(uri)
                _snackbarMsg.value = "Pasted picture from clipboard"
            } else {
                _snackbarMsg.value = "No picture in clipboard"
            }
            return
        }
        val sysText = snap.plainText
        val payload = _internalClipboardPayload.value
        val resolvedText = when {
            !sysText.isNullOrEmpty() -> sysText
            payload != null && payload.plainText.isNotEmpty() -> payload.plainText
            _internalClipboard.value.isNotEmpty() -> _internalClipboard.value
            else -> ""
        }
        if (resolvedText.isEmpty() && snap.htmlText.isNullOrBlank()) return
        pasteWithMode(
            mode = mode,
            text = resolvedText,
            htmlOverride = snap.htmlText
        )
    }

    fun pasteClipboardHistoryItem(
        item: ClipboardItemEntity,
        mode: PasteMode = PasteMode.KEEP_SOURCE
    ) {
        pasteWithMode(mode = mode, text = item.text)
    }

    fun deleteClipboardHistoryItem(id: String) {
        viewModelScope.launch { repo.deleteClipboardItem(id) }
    }

    fun clearClipboardHistory() {
        richClipboardHistoryCache.clear()
        _richClipboardKeys.value = emptySet()
        _internalClipboardPayload.value = null
        _internalClipboard.value = ""
        WordClipboardHelper.clearSystemClipboard(app)
        viewModelScope.launch { repo.clearClipboardHistory() }
        refreshClipboardAvailability()
    }

    fun pasteText(
        text: String = _internalClipboard.value,
        plainTextOnly: Boolean = false,
        mergeFormatting: Boolean = false
    ) {
        val mode = when {
            plainTextOnly -> PasteMode.KEEP_TEXT_ONLY
            mergeFormatting -> PasteMode.MERGE_FORMATTING
            else -> PasteMode.KEEP_SOURCE
        }
        pasteWithMode(mode = mode, text = text)
    }

    fun pasteWithMode(
        mode: PasteMode,
        text: String = _internalClipboard.value,
        htmlOverride: String? = null
    ) {
        if (mode == PasteMode.PICTURE) {
            val snap = WordClipboardHelper.readSystemClipboard(app)
            snap.imageUri?.let { insertImageUri(it) }
            return
        }
        if (_multiSelection.value != null) {
            deleteMultiSelection()
        }
        val p = currentParagraph()
        if (p == null) {
            if (text.isEmpty() && htmlOverride.isNullOrBlank()) return
            val lines = resolveCopiedParagraphsForPaste(mode, text, htmlOverride, TextRun())
            val newBlocks = lines.map { cp ->
                val para = ParagraphBlock(runs = cp.runs.ifEmpty { listOf(TextRun(text = "")) })
                if ((mode == PasteMode.KEEP_SOURCE || mode == PasteMode.HTML_FORMAT) && cp.hasParagraphFormat) {
                    WordClipboardHelper.applyParagraphFormatFrom(para, cp.paragraphFormat)
                } else para
            }
            mutateDoc { d -> d.copy(blocks = d.blocks + newBlocks) }
            _selectedBlockId.value = newBlocks.last().id
            _selection.value = TextRange(newBlocks.last().plainText().length)
            bumpSelectionSync()
            return
        }
        val curSel = if (_selectedBlockId.value == p.id) _selection.value else TextRange(p.plainText().length)
        pasteTextAt(
            blockId = p.id,
            cursorRange = curSel,
            text = text,
            plainTextOnly = mode == PasteMode.KEEP_TEXT_ONLY,
            mergeFormatting = mode == PasteMode.MERGE_FORMATTING,
            pasteMode = mode,
            htmlOverride = htmlOverride
        )
    }

    private fun resolveCopiedParagraphsForPaste(
        mode: PasteMode,
        text: String,
        htmlOverride: String?,
        destStyle: TextRun
    ): List<CopiedParagraph> {
        val normalized = text.replace("\r\n", "\n").replace("\r", "\n")
        val matchingInternal = _internalClipboardPayload.value?.takeIf {
            it.plainText.replace("\r\n", "\n").replace("\r", "\n") == normalized
        } ?: richClipboardHistoryCache[text] ?: richClipboardHistoryCache[normalized]

        return when (mode) {
            PasteMode.KEEP_TEXT_ONLY -> {
                normalized.split("\n").map { lineText ->
                    CopiedParagraph(
                        runs = if (lineText.isEmpty()) emptyList()
                        else listOf(TextRun(id = UUID.randomUUID().toString(), text = lineText))
                    )
                }
            }
            PasteMode.MERGE_FORMATTING -> {
                normalized.split("\n").map { lineText ->
                    CopiedParagraph(
                        runs = if (lineText.isEmpty()) emptyList()
                        else listOf(destStyle.copy(id = UUID.randomUUID().toString(), text = lineText))
                    )
                }
            }
            PasteMode.HTML_FORMAT -> {
                val html = htmlOverride?.takeIf { it.isNotBlank() }
                    ?: matchingInternal?.htmlText
                    ?: _internalClipboardPayload.value?.htmlText
                val parsed = if (!html.isNullOrBlank()) WordClipboardHelper.fromHtml(html) else emptyList()
                if (parsed.isNotEmpty()) parsed
                else normalized.split("\n").map { lineText ->
                    CopiedParagraph(
                        runs = if (lineText.isEmpty()) emptyList()
                        else listOf(destStyle.copy(id = UUID.randomUUID().toString(), text = lineText))
                    )
                }
            }
            PasteMode.KEEP_SOURCE -> {
                when {
                    matchingInternal != null -> matchingInternal.paragraphs.map { cp ->
                        cp.copy(runs = cp.runs.map { r -> r.copy(id = UUID.randomUUID().toString()) })
                    }
                    !htmlOverride.isNullOrBlank() -> {
                        val parsed = WordClipboardHelper.fromHtml(htmlOverride)
                        if (parsed.isNotEmpty()) parsed else normalized.split("\n").map { lineText ->
                            CopiedParagraph(
                                runs = if (lineText.isEmpty()) emptyList()
                                else listOf(destStyle.copy(id = UUID.randomUUID().toString(), text = lineText))
                            )
                        }
                    }
                    else -> normalized.split("\n").map { lineText ->
                        CopiedParagraph(
                            runs = if (lineText.isEmpty()) emptyList()
                            else listOf(destStyle.copy(id = UUID.randomUUID().toString(), text = lineText))
                        )
                    }
                }
            }
            PasteMode.PICTURE -> emptyList()
        }
    }

    fun pasteTextAt(
        blockId: String,
        cursorRange: TextRange,
        text: String,
        plainTextOnly: Boolean = false,
        mergeFormatting: Boolean = false,
        pasteMode: PasteMode? = null,
        htmlOverride: String? = null
    ) {
        val mode = pasteMode ?: when {
            plainTextOnly -> PasteMode.KEEP_TEXT_ONLY
            mergeFormatting -> PasteMode.MERGE_FORMATTING
            else -> PasteMode.KEEP_SOURCE
        }
        if (text.isEmpty() && (mode != PasteMode.HTML_FORMAT || htmlOverride.isNullOrBlank())) return
        if (_doc.value.isReadOnly) {
            _snackbarMsg.value = "Document is Read-Only"
            return
        }
        val p = _doc.value.blocks.firstOrNull { it.id == blockId } as? ParagraphBlock ?: return
        breakUndoCoalescing()

        val cursorLo = minOf(cursorRange.start, cursorRange.end).coerceIn(0, p.plainText().length)
        val destStyle = when (mode) {
            PasteMode.KEEP_TEXT_ONLY -> TextRun()
            else -> _pendingCharStyle.value ?: RunEditingEngine.effectiveRunAt(p, cursorLo)
        }
        val richParagraphs = resolveCopiedParagraphsForPaste(mode, text, htmlOverride, destStyle)
        if (richParagraphs.isEmpty()) return

        if (richParagraphs.size <= 1) {
            val insRuns = richParagraphs.first().runs
            val res = RunEditingEngine.applySplice(
                para = p,
                deleteStart = cursorRange.start,
                deleteEnd = cursorRange.end,
                insertedRuns = insRuns,
                fallbackStyle = destStyle,
                consumedPending = _pendingCharStyle.value != null
            )
            mutateDoc { d ->
                d.copy(blocks = d.blocks.map { if (it.id == p.id) res.paragraph else it })
            }
            _selectedBlockId.value = p.id
            _selection.value = TextRange(res.newCursor)
            _multiSelection.value = null
            _pendingCharStyle.value = null
            pendingStyleAnchor = null
            bumpSelectionSync()
            return
        }

        // Multi-line paste: splice first line with before-runs, middle lines as new paragraphs,
        // last line with after-runs.
        val (headPara, tailPara) = RunEditingEngine.splitParagraphAt(
            para = p,
            selStart = cursorRange.start,
            selEnd = cursorRange.end,
            pendingStyle = destStyle
        )
        val beforeRuns = RunEditingEngine.visibleRuns(headPara).filter { it.text.isNotEmpty() }
        val afterRuns = RunEditingEngine.visibleRuns(tailPara).filter { it.text.isNotEmpty() }
        val hiddenAndDeleted = p.runs.filter { it.isTrackedDeletion || it.hidden }

        val applySourceParaFmt = mode == PasteMode.KEEP_SOURCE || mode == PasteMode.HTML_FORMAT
        val newParagraphs = mutableListOf<ParagraphBlock>()
        val firstLineRuns = richParagraphs.first().runs
        val firstPara = p.copy(
            runs = RunEditingEngine.mergeAdjacentRuns(beforeRuns + firstLineRuns, destStyle) + hiddenAndDeleted
        )
        newParagraphs.add(firstPara)

        for (i in 1 until richParagraphs.lastIndex) {
            val cp = richParagraphs[i]
            val baseNew = if (applySourceParaFmt && cp.hasParagraphFormat) {
                WordClipboardHelper.applyParagraphFormatFrom(p, cp.paragraphFormat)
            } else p
            newParagraphs.add(
                baseNew.copy(
                    id = UUID.randomUUID().toString(),
                    dropCap = false,
                    dropCapInMargin = false,
                    runs = RunEditingEngine.mergeAdjacentRuns(cp.runs, destStyle)
                )
            )
        }

        val lastCopied = richParagraphs.last()
        val lastLineLen = lastCopied.runs.sumOf { it.text.length }
        val baseLast = if (applySourceParaFmt && lastCopied.hasParagraphFormat && afterRuns.isEmpty()) {
            WordClipboardHelper.applyParagraphFormatFrom(p, lastCopied.paragraphFormat)
        } else p
        val lastPara = baseLast.copy(
            id = UUID.randomUUID().toString(),
            dropCap = false,
            dropCapInMargin = false,
            runs = RunEditingEngine.mergeAdjacentRuns(lastCopied.runs + afterRuns, destStyle)
        )
        newParagraphs.add(lastPara)

        mutateDoc { d ->
            val updated = mutableListOf<DocBlock>()
            d.blocks.forEach { b ->
                if (b.id == p.id) updated.addAll(newParagraphs) else updated.add(b)
            }
            d.copy(blocks = updated)
        }
        _selectedBlockId.value = lastPara.id
        _selection.value = TextRange(lastLineLen)
        _multiSelection.value = null
        _pendingCharStyle.value = null
        pendingStyleAnchor = null
        bumpSelectionSync()
    }

    fun captureFormatPainter(persistent: Boolean = false) {
        if (_formatPainterStyle.value != null && !persistent) {
            clearFormatPainter()
            return
        }
        val p = currentParagraph() ?: return
        val sel = _selection.value
        val style = WordClipboardHelper.captureFormatStyle(p, sel.start, sel.end, _pendingCharStyle.value)
        _formatPainterStyle.value = style
        _formatPainterRun.value = style.charFormat
        _formatPainterPersistent.value = persistent
        _snackbarMsg.value = if (persistent) "Format Painter locked — apply to multiple selections (Esc to stop)"
        else "Format Painter active — tap paragraph or select text"
    }

    fun clearFormatPainter() {
        _formatPainterStyle.value = null
        _formatPainterRun.value = null
        _formatPainterPersistent.value = false
    }

    fun copyFormat() {
        val p = currentParagraph() ?: return
        val sel = _selection.value
        val style = WordClipboardHelper.captureFormatStyle(p, sel.start, sel.end, _pendingCharStyle.value)
        _copiedFormatStyle.value = style
        _snackbarMsg.value = "Formatting copied (Ctrl+Shift+V to paste format)"
    }

    fun pasteFormat(targetBlockId: String? = null, forceWholeParagraph: Boolean? = null) {
        val style = _copiedFormatStyle.value ?: return
        applyCapturedFormatStyle(style, targetBlockId, forceWholeParagraph)
    }

    fun applyFormatPainterIfActive(blockId: String, forceWholeParagraph: Boolean? = null) {
        val fp = _formatPainterStyle.value ?: return
        applyCapturedFormatStyle(fp, blockId, forceWholeParagraph)
        if (!_formatPainterPersistent.value) {
            clearFormatPainter()
        }
    }

    fun applyFormatPainterToCurrentSelection(wholeParagraphIfCollapsed: Boolean = true) {
        val fp = _formatPainterStyle.value ?: return
        val targetId = _selectedBlockId.value ?: currentParagraph()?.id ?: return
        val forceWhole = if (_multiSelection.value != null) {
            null
        } else if (!_selection.value.collapsed) {
            false
        } else {
            wholeParagraphIfCollapsed
        }
        applyCapturedFormatStyle(fp, targetId, forceWhole)
        if (!_formatPainterPersistent.value) {
            clearFormatPainter()
        }
    }

    private fun applyCapturedFormatStyle(
        captured: CopiedFormatStyle,
        targetBlockId: String?,
        forceWholeParagraph: Boolean?
    ) {
        if (_doc.value.isReadOnly) {
            _snackbarMsg.value = "Document is Read-Only"
            return
        }
        breakUndoCoalescing()

        val multi = _multiSelection.value
        if (multi != null) {
            val norm = normalizeMultiSelection(_doc.value, multi)
            if (norm != null) {
                mutateDoc { d ->
                    d.copy(blocks = d.blocks.mapIndexed { idx, b ->
                        if (idx in norm.startIdx..norm.endIdx && b is ParagraphBlock) {
                            val len = b.plainText().length
                            val range = norm.ranges[b.id] ?: (0 to len)
                            val lo = minOf(range.first, range.second).coerceIn(0, len)
                            val hi = maxOf(range.first, range.second).coerceIn(0, len)
                            val charApplied = if (lo < hi || len == 0) {
                                RunEditingEngine.applyCharFormat(b, lo, hi) {
                                    WordClipboardHelper.applyCharStyleFrom(it, captured.charFormat)
                                }
                            } else b
                            val targetsParagraphMark = (lo == 0 && hi == len) || (hi == len && idx < norm.endIdx)
                            if (targetsParagraphMark && forceWholeParagraph != false) {
                                WordClipboardHelper.applyParagraphFormatFrom(charApplied, captured.paragraphFormat)
                            } else {
                                charApplied
                            }
                        } else b
                    })
                }
                return
            }
        }

        val blockId = targetBlockId ?: _selectedBlockId.value ?: currentParagraph()?.id ?: return
        val target = _doc.value.blocks.firstOrNull { it.id == blockId } as? ParagraphBlock ?: return
        val text = target.plainText()
        val sel = if (_selectedBlockId.value == blockId) _selection.value else TextRange(0, text.length)
        val lo = minOf(sel.start, sel.end).coerceIn(0, text.length)
        val hi = maxOf(sel.start, sel.end).coerceIn(0, text.length)
        val isWholeParagraphTargeted = when (forceWholeParagraph) {
            true -> true
            false -> (lo == 0 && hi == text.length && text.isNotEmpty())
            null -> sel.collapsed || (lo == 0 && hi == text.length)
        }

        val charStart = if (isWholeParagraphTargeted) 0 else lo
        val charEnd = if (isWholeParagraphTargeted) text.length else hi

        mutateDoc { d ->
            d.copy(blocks = d.blocks.map { b ->
                if (b.id == blockId && b is ParagraphBlock) {
                    val charApplied = RunEditingEngine.applyCharFormat(b, charStart, charEnd) {
                        WordClipboardHelper.applyCharStyleFrom(it, captured.charFormat)
                    }
                    if (isWholeParagraphTargeted) {
                        WordClipboardHelper.applyParagraphFormatFrom(charApplied, captured.paragraphFormat)
                    } else {
                        charApplied
                    }
                } else b
            })
        }
    }

    // --- Insert Elements ---

    fun insertBlockAfterSelected(newBlock: DocBlock) {
        breakUndoCoalescing()
        mutateDoc { d ->
            val list = d.blocks.toMutableList()
            val idx = list.indexOfFirst { it.id == _selectedBlockId.value }
            if (idx >= 0) list.add(idx + 1, newBlock) else list.add(newBlock)
            d.copy(blocks = list)
        }
        selectBlock(newBlock.id)
    }

    fun prependCoverPage(templateStyle: String = "Integral") {
        val docTitle = _doc.value.title.ifBlank { "DOCUMENT TITLE" }
        val (accentColor, bgTint, subtitleText, metaText) = when (templateStyle) {
            "Facet" -> listOf(0xFF107C10L, 0xFFE2EFDAL, "Executive Brief & Analysis", "Author • 2026")
            "Ion" -> listOf(0xFFB30B00L, 0xFFFCE4D6L, "Project Proposal & Roadmap", "Prepared by DeskOffice")
            "Austin" -> listOf(0xFF833C0CL, 0xFFFFF4CEL, "Annual Strategy Report", "Confidential Draft")
            "Whisp" -> listOf(0xFF5C2D91L, 0xFFF2E8FFL, "Research Monograph", "Department Edition")
            "Sideline" -> listOf(0xFF201F1EL, 0xFFF3F2F1L, "Formal Documentation", "Version 1.0")
            else -> listOf(0xFF185ABDL, 0xFFE8F1FBL, "Prepared with DeskOffice Suite", "Professional Edition • 2026")
        }
        val coverBlocks = listOf(
            ShapeBlock(
                shapeType = ShapeType.RECTANGLE,
                text = templateStyle.uppercase(),
                fillColorHex = bgTint as Long,
                strokeColorHex = accentColor as Long,
                widthPt = 340f,
                heightPt = 44f
            ),
            ParagraphBlock(
                styleName = "Title",
                alignment = TextAlignMode.CENTER,
                spaceBeforePt = 28f,
                spaceAfterPt = 10f,
                runs = listOf(TextRun(text = docTitle, fontSizePt = 26f, bold = true, colorHex = accentColor))
            ),
            ParagraphBlock(
                styleName = "Subtitle",
                alignment = TextAlignMode.CENTER,
                spaceAfterPt = 16f,
                runs = listOf(TextRun(text = subtitleText as String, fontSizePt = 14f, italic = true, colorHex = 0xFF605E5C))
            ),
            ParagraphBlock(
                styleName = "Normal",
                alignment = TextAlignMode.CENTER,
                spaceAfterPt = 24f,
                runs = listOf(TextRun(text = metaText as String, fontSizePt = 11f, colorHex = 0xFF8A8886))
            ),
            PageBreakBlock()
        )
        mutateDoc { d ->
            d.copy(blocks = coverBlocks + d.blocks)
        }
        selectBlock(coverBlocks[1].id)
        _snackbarMsg.value = "$templateStyle cover page inserted"
    }

    fun insertBlankPage() {
        val blankPara = ParagraphBlock(runs = listOf(TextRun(text = "")))
        mutateDoc { d ->
            val list = d.blocks.toMutableList()
            val idx = list.indexOfFirst { it.id == _selectedBlockId.value }
            val insertAt = if (idx >= 0) idx + 1 else list.size
            val isAtEnd = insertAt >= list.size
            val toInsert = if (isAtEnd) {
                listOf(PageBreakBlock(), blankPara)
            } else {
                listOf(PageBreakBlock(), blankPara, PageBreakBlock())
            }
            list.addAll(insertAt, toInsert)
            d.copy(blocks = list)
        }
        _selectedBlockId.value = blankPara.id
        _selection.value = TextRange.Zero
        bumpSelectionSync()
        _snackbarMsg.value = "Blank page inserted"
    }

    fun insertTable(rows: Int, cols: Int) {
        val tRows = List(rows.coerceIn(1, 20)) { r ->
            TableRow(cells = List(cols.coerceIn(1, 10)) { c ->
                TableCell(
                    text = if (r == 0) "Header ${c + 1}" else "",
                    bold = r == 0,
                    backgroundColorHex = if (r == 0) 0xFFD9E1F2 else null
                )
            })
        }
        insertBlockAfterSelected(TableBlock(rows = tRows))
    }

    fun insertQuickTable(preset: String) {
        val table = when (preset) {
            "Calendar" -> TableBlock(
                styleName = "Quick Calendar",
                rows = listOf(
                    TableRow(cells = listOf("Sun", "Mon", "Tue", "Wed", "Thu", "Fri", "Sat").map {
                        TableCell(text = it, bold = true, backgroundColorHex = 0xFF185ABD, colorHex = 0xFFFFFFFF)
                    }),
                    TableRow(cells = List(7) { TableCell(text = "${it + 1}") }),
                    TableRow(cells = List(7) { TableCell(text = "${it + 8}") }),
                    TableRow(cells = List(7) { TableCell(text = "${it + 15}") })
                )
            )
            "Comparison" -> TableBlock(
                styleName = "Comparison",
                rows = listOf(
                    TableRow(cells = listOf("Criteria", "Option A", "Option B").map {
                        TableCell(text = it, bold = true, backgroundColorHex = 0xFFD9E1F2)
                    }),
                    TableRow(cells = listOf(TableCell("Cost"), TableCell("1200"), TableCell("1500"))),
                    TableRow(cells = listOf(TableCell("Timeline"), TableCell("2 Weeks"), TableCell("1 Week"))),
                    TableRow(cells = listOf(TableCell("Total", bold = true), TableCell("", formula = "=SUM(ABOVE)"), TableCell("", formula = "=SUM(ABOVE)")))
                )
            )
            "Matrix" -> TableBlock(
                styleName = "Matrix",
                rows = listOf(
                    TableRow(cells = listOf(TableCell("Category", bold = true, backgroundColorHex = 0xFFE8F1FB), TableCell("Q1", bold = true, backgroundColorHex = 0xFFD9E1F2), TableCell("Q2", bold = true, backgroundColorHex = 0xFFD9E1F2))),
                    TableRow(cells = listOf(TableCell("Revenue", bold = true, backgroundColorHex = 0xFFF3F2F1), TableCell("450"), TableCell("620"))),
                    TableRow(cells = listOf(TableCell("Growth", bold = true, backgroundColorHex = 0xFFF3F2F1), TableCell("12%"), TableCell("18%")))
                )
            )
            else -> TableBlock(
                styleName = "Draw Table",
                rows = listOf(TableRow(cells = listOf(TableCell(text = ""))))
            )
        }
        insertBlockAfterSelected(TableFormulaEngine.recalculateTable(table))
    }

    fun convertSelectedParagraphToTable() {
        val p = currentParagraph() ?: return
        val lines = p.plainText().split("\n").filter { it.isNotBlank() }
        if (lines.isEmpty()) return
        val rows = lines.map { line ->
            val cols = line.split(Regex("[,\\t|]")).map { it.trim() }
            TableRow(cells = cols.map { TableCell(text = it) })
        }
        mutateDoc { d ->
            d.copy(blocks = d.blocks.map { if (it.id == p.id) TableBlock(rows = rows) else it })
        }
    }

    fun insertHyperlink(displayText: String, url: String) {
        val cleanUrl = url.trim()
        val label = displayText.trim().ifEmpty { cleanUrl }
        if (cleanUrl.isEmpty()) return
        val p = currentParagraph()
        if (p != null) {
            val sel = if (_selectedBlockId.value == p.id) _selection.value else TextRange(p.plainText().length)
            val linkRun = TextRun(text = label, hyperlinkUrl = cleanUrl, underline = true, colorHex = 0xFF0563C1)
            val res = RunEditingEngine.applySplice(p, sel.start, sel.end, listOf(linkRun))
            mutateDoc { d ->
                d.copy(blocks = d.blocks.map { if (it.id == p.id) res.paragraph else it })
            }
            _selection.value = TextRange(res.newCursor)
            bumpSelectionSync()
        } else {
            insertBlockAfterSelected(
                ParagraphBlock(runs = listOf(TextRun(text = label, hyperlinkUrl = cleanUrl, underline = true, colorHex = 0xFF0563C1)))
            )
        }
        _snackbarMsg.value = "Hyperlink added: $label"
    }

    fun addBookmark(name: String) {
        val clean = name.trim().replace(" ", "_")
        val bid = _selectedBlockId.value ?: _doc.value.blocks.firstOrNull()?.id ?: return
        if (clean.isEmpty()) return
        mutateDoc { d ->
            val filtered = d.bookmarks.filterNot { it.name.equals(clean, ignoreCase = true) }
            d.copy(bookmarks = filtered + BookmarkItem(name = clean, blockId = bid))
        }
        _snackbarMsg.value = "Bookmark \"$clean\" added"
    }

    fun jumpToBookmark(bookmark: BookmarkItem) {
        selectBlock(bookmark.blockId)
        _snackbarMsg.value = "Jumped to bookmark: ${bookmark.name}"
    }

    fun deleteBookmark(bookmarkId: String) {
        mutateDoc { d -> d.copy(bookmarks = d.bookmarks.filterNot { it.id == bookmarkId }) }
    }

    fun insertCrossReference(referenceText: String) {
        if (referenceText.isBlank()) return
        val p = currentParagraph()
        if (p != null) {
            val sel = if (_selectedBlockId.value == p.id) _selection.value else TextRange(p.plainText().length)
            val refRun = TextRun(text = referenceText, colorHex = 0xFF185ABD)
            val res = RunEditingEngine.applySplice(p, sel.start, sel.end, listOf(refRun))
            mutateDoc { d ->
                d.copy(blocks = d.blocks.map { if (it.id == p.id) res.paragraph else it })
            }
            _selection.value = TextRange(res.newCursor)
            bumpSelectionSync()
        } else {
            insertBlockAfterSelected(ParagraphBlock(runs = listOf(TextRun(text = referenceText, colorHex = 0xFF185ABD))))
        }
    }

    fun insertQuickPart(partKey: String) {
        when (partKey) {
            "Title" -> pasteText(_doc.value.title)
            "WordCount" -> pasteText("${repo.countWords(_doc.value)} words")
            "Confidential" -> insertBlockAfterSelected(
                ParagraphBlock(
                    borders = ParagraphBorders(top = true, bottom = true, left = true, right = true, colorHex = 0xFFB30B00),
                    shadingColorHex = 0xFFFCE4E2,
                    runs = listOf(TextRun(text = "CONFIDENTIAL — Internal Distribution Only", bold = true, colorHex = 0xFFB30B00))
                )
            )
            "Salutation" -> pasteText("Dear Sir/Madam,\n\nI am writing to formally submit...")
            "BengaliPatra" -> insertBlockAfterSelected(
                ParagraphBlock(
                    runs = listOf(TextRun(text = "বরাবর,\nঅধ্যক্ষ / ব্যবস্থাপক\nবিষয়: আবেদন প্রসঙ্গে।\n\nজনাব,\nবিনীত নিবেদন এই যে,", fontFamily = "SolaimanLipi"))
                )
            )
        }
    }

    fun insertDateTimeFormatted(pattern: String, useBengaliDigits: Boolean = false) {
        val raw = java.text.SimpleDateFormat(pattern, java.util.Locale.getDefault()).format(java.util.Date())
        val formatted = if (!useBengaliDigits) raw else {
            val bn = charArrayOf('০', '১', '২', '৩', '৪', '৫', '৬', '৭', '৮', '৯')
            raw.map { ch -> if (ch in '0'..'9') bn[ch - '0'] else ch }.joinToString("")
        }
        pasteText(formatted)
    }

    fun insertSignatureLine(signerName: String, signerTitle: String, email: String) {
        val label = buildString {
            append(signerName.ifBlank { "Authorized Signatory" })
            if (signerTitle.isNotBlank()) append("\n$signerTitle")
            if (email.isNotBlank()) append("\n$email")
        }
        insertBlockAfterSelected(
            ShapeBlock(
                shapeType = ShapeType.SIGNATURE_LINE,
                text = label,
                fillColorHex = 0xFFFAFAFA,
                strokeColorHex = 0xFF8A8886,
                widthPt = 250f,
                heightPt = 78f
            )
        )
    }

    fun updateHeaderFooter(
        headerText: String,
        footerText: String,
        firstPageHeader: String,
        firstPageFooter: String,
        differentFirstPage: Boolean
    ) {
        updatePrimarySection {
            it.copy(
                headerText = headerText,
                footerText = footerText,
                firstPageHeaderText = firstPageHeader,
                firstPageFooterText = firstPageFooter,
                differentFirstPage = differentFirstPage
            )
        }
        _snackbarMsg.value = "Header & Footer updated"
    }

    fun updatePageNumberConfig(show: Boolean, position: String, format: String) {
        updatePrimarySection {
            it.copy(
                showPageNumbers = show,
                pageNumberPosition = position,
                pageNumberFormat = format
            )
        }
        _snackbarMsg.value = if (show) "Page numbers ($position • $format) enabled" else "Page numbers removed"
    }

    fun insertImageUri(uri: Uri) {
        val path = repo.copyMediaImageToLocal(uri) ?: return
        insertBlockAfterSelected(ImageBlock(imagePath = path))
    }

    fun insertImageFile(filePath: String) {
        insertBlockAfterSelected(ImageBlock(imagePath = filePath))
    }

    fun insertEquation(latex: String = "\\frac{-b \\pm \\sqrt{b^2 - 4ac}}{2a}", displayMode: Boolean = true) {
        val count = _doc.value.blocks.count { it is EquationBlock } + 1
        insertBlockAfterSelected(EquationBlock(latex = latex, displayMode = displayMode, equationNumber = count))
    }

    fun updateEquation(blockId: String, newLatex: String, fontSizePt: Float? = null, displayMode: Boolean? = null) {
        mutateDoc { d ->
            d.copy(blocks = d.blocks.map { b ->
                if (b.id == blockId && b is EquationBlock) {
                    b.copy(
                        latex = newLatex,
                        fontSizePt = fontSizePt ?: b.fontSizePt,
                        displayMode = displayMode ?: b.displayMode
                    )
                } else b
            })
        }
    }

    fun updateImageBlock(blockId: String, transform: (ImageBlock) -> ImageBlock) {
        mutateDoc { d ->
            d.copy(blocks = d.blocks.map { if (it.id == blockId && it is ImageBlock) transform(it) else it })
        }
    }

    fun updateShapeBlock(blockId: String, transform: (ShapeBlock) -> ShapeBlock) {
        mutateDoc { d ->
            d.copy(blocks = d.blocks.map { if (it.id == blockId && it is ShapeBlock) transform(it) else it })
        }
    }

    fun deleteBlock(blockId: String) {
        breakUndoCoalescing()
        mutateDoc { d ->
            val filtered = d.blocks.filterNot { it.id == blockId }.ifEmpty { listOf(ParagraphBlock()) }
            d.copy(blocks = filtered)
        }
        _selectedBlockId.value = _doc.value.blocks.firstOrNull()?.id
        _selection.value = TextRange.Zero
        _multiSelection.value = null
        bumpSelectionSync()
    }

    fun moveBlockUp(blockId: String) {
        mutateDoc { d ->
            val list = d.blocks.toMutableList()
            val idx = list.indexOfFirst { it.id == blockId }
            if (idx > 0) {
                val item = list.removeAt(idx)
                list.add(idx - 1, item)
            }
            d.copy(blocks = list)
        }
    }

    fun moveBlockDown(blockId: String) {
        mutateDoc { d ->
            val list = d.blocks.toMutableList()
            val idx = list.indexOfFirst { it.id == blockId }
            if (idx >= 0 && idx < list.lastIndex) {
                val item = list.removeAt(idx)
                list.add(idx + 1, item)
            }
            d.copy(blocks = list)
        }
    }

    // --- Table Operations ---

    fun updateTableCell(blockId: String, rowIdx: Int, colIdx: Int, text: String, formula: String? = null) {
        mutateDoc { d ->
            d.copy(blocks = d.blocks.map { b ->
                if (b.id == blockId && b is TableBlock) {
                    val newRows = b.rows.mapIndexed { r, row ->
                        if (r == rowIdx) {
                            row.copy(cells = row.cells.mapIndexed { c, cell ->
                                if (c == colIdx) cell.copy(text = text, formula = formula ?: cell.formula) else cell
                            })
                        } else row
                    }
                    TableFormulaEngine.recalculateTable(b.copy(rows = newRows))
                } else b
            })
        }
    }

    fun transformSelectedTable(transform: (TableBlock) -> TableBlock) {
        val bid = _selectedBlockId.value ?: return
        mutateDoc { d ->
            d.copy(blocks = d.blocks.map { b ->
                if (b.id == bid && b is TableBlock) transform(b) else b
            })
        }
    }

    // --- Ink Drawing ---

    fun addInkStrokeToDocument(stroke: InkStroke) {
        mutateDoc { d ->
            val existingInk = d.blocks.firstOrNull { it.id == _selectedBlockId.value } as? InkDrawingBlock
                ?: d.blocks.filterIsInstance<InkDrawingBlock>().lastOrNull()
            if (existingInk != null) {
                d.copy(blocks = d.blocks.map {
                    if (it.id == existingInk.id && it is InkDrawingBlock) {
                        it.copy(strokes = it.strokes + stroke)
                    } else it
                })
            } else {
                val newInk = InkDrawingBlock(strokes = listOf(stroke))
                d.copy(blocks = d.blocks + newInk)
            }
        }
    }

    fun eraseInkNear(blockId: String, x: Float, y: Float, radius: Float = 28f) {
        val target = _doc.value.blocks.firstOrNull { it.id == blockId } as? InkDrawingBlock ?: return
        val remaining = target.strokes.filterNot { st ->
            st.points.any { pt ->
                val dx = pt.x - x
                val dy = pt.y - y
                (dx * dx + dy * dy) <= radius * radius
            }
        }
        if (remaining.size == target.strokes.size) return
        mutateDoc { d ->
            val updatedBlocks = if (remaining.isEmpty()) {
                d.blocks.filterNot { it.id == blockId }
            } else {
                d.blocks.map { if (it.id == blockId && it is InkDrawingBlock) it.copy(strokes = remaining) else it }
            }
            d.copy(blocks = updatedBlocks.ifEmpty { listOf(ParagraphBlock()) })
        }
    }

    fun convertLastInkToShape() {
        val ink = _doc.value.blocks.filterIsInstance<InkDrawingBlock>().lastOrNull() ?: return
        val minX = ink.strokes.flatMap { it.points }.minOfOrNull { it.x } ?: 0f
        val maxX = ink.strokes.flatMap { it.points }.maxOfOrNull { it.x } ?: 120f
        val minY = ink.strokes.flatMap { it.points }.minOfOrNull { it.y } ?: 0f
        val maxY = ink.strokes.flatMap { it.points }.maxOfOrNull { it.y } ?: 80f
        val shape = ShapeBlock(
            shapeType = if (kotlin.math.abs((maxX - minX) - (maxY - minY)) < 25f) ShapeType.OVAL else ShapeType.RECTANGLE,
            widthPt = (maxX - minX).coerceIn(80f, 360f),
            heightPt = (maxY - minY).coerceIn(60f, 200f),
            strokeColorHex = ink.strokes.lastOrNull()?.colorHex ?: 0xFF185ABD
        )
        mutateDoc { d ->
            d.copy(blocks = d.blocks.map { if (it.id == ink.id) shape else it })
        }
        _snackbarMsg.value = "Ink converted to vector shape"
    }

    // --- Section & Page Layout ---

    fun updatePrimarySection(transform: (DocumentSection) -> DocumentSection) {
        mutateDoc { d ->
            val updated = d.sections.mapIndexed { idx, s -> if (idx == 0) transform(s) else s }
            d.copy(sections = updated)
        }
    }

    fun addNewSectionBreak() {
        mutateDoc { d ->
            val newSec = (d.sections.lastOrNull() ?: DocumentSection()).copy(id = UUID.randomUUID().toString())
            val secIdx = d.sections.size
            d.copy(
                sections = d.sections + newSec,
                blocks = d.blocks + PageBreakBlock(sectionIndex = secIdx - 1) + ParagraphBlock(sectionIndex = secIdx)
            )
        }
        _snackbarMsg.value = "Added new section with independent layout"
    }

    // --- Bengali Unicode <-> Bijoy ANSI Conversion ---

    fun convertEncoding(toBijoy: Boolean, selectionOnly: Boolean = false) {
        if (_doc.value.isReadOnly) {
            _snackbarMsg.value = "Document is Read-Only"
            return
        }
        breakUndoCoalescing()
        if (selectionOnly && _hasTextSelection.value) {
            applyCharFormat { run ->
                val shouldConvert = if (toBijoy) {
                    BengaliEncodingEngine.containsBengaliUnicode(run.text)
                } else {
                    BengaliEncodingEngine.isLikelyBijoyAnsi(run.text) ||
                        run.fontFamily.contains("Sutonny", ignoreCase = true) ||
                        run.fontFamily.contains("Bijoy", ignoreCase = true)
                }
                if (shouldConvert) BengaliEncodingEngine.convertRunEncoding(run, toBijoy) else run
            }
            _snackbarMsg.value = if (toBijoy) "Converted selection to Bijoy ANSI (SutonnyMJ)" else "Converted selection to Bengali Unicode"
        } else {
            mutateDoc { d -> BengaliEncodingEngine.convertDocumentEncoding(d, toBijoy) }
            _snackbarMsg.value = if (toBijoy) "Converted document to Bijoy ANSI (SutonnyMJ)" else "Converted document to Bengali Unicode"
        }
    }

    fun toggleBengaliDigitsInSelection() {
        if (_doc.value.isReadOnly) {
            _snackbarMsg.value = "Document is Read-Only"
            return
        }
        breakUndoCoalescing()
        if (_hasTextSelection.value) {
            applyCharFormat { r -> r.copy(text = BengaliEncodingEngine.toggleBengaliDigits(r.text)) }
        } else {
            val p = currentParagraph() ?: return
            val converted = RunEditingEngine.applyCharFormat(p, 0, p.plainText().length) { r ->
                r.copy(text = BengaliEncodingEngine.toggleBengaliDigits(r.text))
            }
            mutateDoc { d ->
                d.copy(blocks = d.blocks.map { if (it.id == p.id) converted else it })
            }
        }
        refreshSelectionFormatState()
        _snackbarMsg.value = "Toggled digits (0-9 ↔ ০-৯)"
    }

    // --- Find & Replace & Editing Selection ---

    fun findMatchAndJump(query: String, startAfterSelected: Boolean = true): Int {
        if (query.isBlank()) return 0
        val matches = _doc.value.blocks.filter { b ->
            when (b) {
                is ParagraphBlock -> b.plainText().contains(query, ignoreCase = true)
                is TableBlock -> b.rows.any { r -> r.cells.any { it.text.contains(query, ignoreCase = true) } }
                is ShapeBlock -> b.text.contains(query, ignoreCase = true)
                is EquationBlock -> b.latex.contains(query, ignoreCase = true)
                else -> false
            }
        }
        if (matches.isEmpty()) {
            _snackbarMsg.value = "No matches found for \"$query\""
            return 0
        }
        val curIdx = matches.indexOfFirst { it.id == _selectedBlockId.value }
        val next = if (startAfterSelected && curIdx >= 0) matches[(curIdx + 1) % matches.size] else matches.first()
        selectBlock(next.id)
        if (next is ParagraphBlock) {
            val idx = next.plainText().indexOf(query, ignoreCase = true)
            if (idx >= 0) {
                _selection.value = TextRange(idx, idx + query.length)
                bumpSelectionSync()
            }
        }
        _snackbarMsg.value = "Match ${matches.indexOf(next) + 1} of ${matches.size}"
        return matches.size
    }

    fun selectSimilarFormatting() {
        val style = currentParagraph()?.styleName ?: "Normal"
        val matching = _doc.value.blocks.filterIsInstance<ParagraphBlock>().filter { it.styleName == style }
        _snackbarMsg.value = "Found ${matching.size} paragraph(s) with \"$style\" style"
    }

    fun findAndReplace(find: String, replace: String, replaceAll: Boolean): Int {
        if (find.isEmpty()) return 0
        breakUndoCoalescing()
        var count = 0
        val regex = Regex(Regex.escape(find), RegexOption.IGNORE_CASE)
        mutateDoc { d ->
            val updatedBlocks = d.blocks.map { b ->
                if (b is ParagraphBlock) {
                    var currentPara: ParagraphBlock = b
                    val text = currentPara.plainText()
                    val allMatches = regex.findAll(text).toList()
                    val targetMatches = when {
                        allMatches.isEmpty() -> emptyList()
                        replaceAll -> allMatches
                        count == 0 -> listOf(allMatches.first())
                        else -> emptyList()
                    }
                    // Splice right-to-left so earlier match indices remain valid
                    for (m in targetMatches.asReversed()) {
                        val s = m.range.first
                        val e = m.range.last + 1
                        val style = RunEditingEngine.effectiveRunAt(currentPara, s + 1)
                        val ins = if (replace.isEmpty()) emptyList() else listOf(style.copy(id = UUID.randomUUID().toString(), text = replace))
                        currentPara = RunEditingEngine.applySplice(currentPara, s, e, ins, style).paragraph
                        count++
                    }
                    currentPara
                } else b
            }
            d.copy(blocks = updatedBlocks)
        }
        bumpSelectionSync()
        _snackbarMsg.value = "Replaced $count occurrence(s)"
        return count
    }

    // --- References, Mailings, Review & Security ---

    fun addFootnote(text: String) {
        mutateDoc { d ->
            val num = d.footnotes.size + 1
            d.copy(footnotes = d.footnotes + NoteItem(number = num, text = text, isEndnote = false))
        }
    }

    fun addEndnote(text: String) {
        mutateDoc { d ->
            val num = d.endnotes.size + 1
            d.copy(endnotes = d.endnotes + NoteItem(number = num, text = text, isEndnote = true))
        }
    }

    fun deleteNote(noteId: String, isEndnote: Boolean) {
        mutateDoc { d ->
            if (isEndnote) {
                val updated = d.endnotes.filterNot { it.id == noteId }.mapIndexed { i, n -> n.copy(number = i + 1) }
                d.copy(endnotes = updated)
            } else {
                val updated = d.footnotes.filterNot { it.id == noteId }.mapIndexed { i, n -> n.copy(number = i + 1) }
                d.copy(footnotes = updated)
            }
        }
    }

    fun addCitation(author: String, title: String, year: String, publisher: String, style: String) {
        mutateDoc { d ->
            val src = CitationSource(author = author, title = title, year = year, publisher = publisher, style = style)
            d.copy(sources = d.sources + src)
        }
        insertBlockAfterSelected(ParagraphBlock(runs = listOf(TextRun(text = "($author, $year)"))))
    }

    fun insertBibliography() {
        val sources = _doc.value.sources
        if (sources.isEmpty()) {
            _snackbarMsg.value = "Add at least one citation source first"
            return
        }
        insertBlockAfterSelected(ParagraphBlock(styleName = "Heading 1", runs = listOf(TextRun(text = "Bibliography", bold = true, fontSizePt = 16f))))
        sources.forEach { s ->
            insertBlockAfterSelected(ParagraphBlock(runs = listOf(TextRun(text = "${s.author} (${s.year}). ${s.title}. ${s.publisher}."))))
        }
    }

    fun insertMergeField(fieldName: String) {
        val p = currentParagraph()
        if (p != null) {
            val sel = if (_selectedBlockId.value == p.id) _selection.value else TextRange(p.plainText().length)
            val style = RunEditingEngine.effectiveRunAt(p, sel.start)
            val res = RunEditingEngine.applySplice(p, sel.start, sel.end, listOf(style.copy(id = UUID.randomUUID().toString(), text = "{{$fieldName}}")))
            mutateDoc { d ->
                d.copy(blocks = d.blocks.map { if (it.id == p.id) res.paragraph else it })
            }
            _selection.value = TextRange(res.newCursor)
            bumpSelectionSync()
        } else {
            insertBlockAfterSelected(ParagraphBlock(runs = listOf(TextRun(text = "{{$fieldName}}"))))
        }
    }

    fun toggleMailMergePreview(index: Int?) {
        _mailMergePreviewIndex.value = index
    }

    fun finishMailMergeAndSaveAll(customFonts: List<OfficeFontDescriptor>) {
        viewModelScope.launch {
            val base = _doc.value
            _mailMergeRows.value.forEachIndexed { idx, row ->
                val mergedBlocks = base.blocks.map { b ->
                    if (b is ParagraphBlock) {
                        b.copy(runs = b.runs.map { r ->
                            var t = r.text
                            row.forEach { (k, v) -> t = t.replace("{{$k}}", v) }
                            r.copy(text = t)
                        })
                    } else b
                }
                val mergedDoc = base.copy(
                    id = UUID.randomUUID().toString(),
                    title = "${base.title}_Merged_${idx + 1}",
                    filePath = null,
                    blocks = mergedBlocks
                )
                repo.saveDocument(mergedDoc, customFonts)
            }
            _snackbarMsg.value = "Generated ${_mailMergeRows.value.size} merged documents"
        }
    }

    fun toggleTrackChanges() {
        mutateDoc(recordUndo = false) { it.copy(trackChangesEnabled = !it.trackChangesEnabled) }
    }

    fun acceptAllChanges() {
        mutateDoc { d ->
            d.copy(blocks = d.blocks.map { b ->
                if (b is ParagraphBlock) {
                    b.copy(runs = RunEditingEngine.mergeAdjacentRuns(
                        b.runs.filter { !it.isTrackedDeletion }.map { it.copy(isTrackedInsertion = false) }
                    ))
                } else b
            })
        }
        _snackbarMsg.value = "Accepted all tracked changes"
    }

    fun rejectAllChanges() {
        mutateDoc { d ->
            d.copy(blocks = d.blocks.map { b ->
                if (b is ParagraphBlock) {
                    b.copy(runs = RunEditingEngine.mergeAdjacentRuns(
                        b.runs.filter { !it.isTrackedInsertion }.map { it.copy(isTrackedDeletion = false) }
                    ))
                } else b
            })
        }
        _snackbarMsg.value = "Rejected all tracked changes"
    }

    fun addComment(text: String) {
        val bid = _selectedBlockId.value ?: _doc.value.blocks.firstOrNull()?.id ?: return
        mutateDoc { d ->
            d.copy(comments = d.comments + CommentItem(blockId = bid, text = text))
        }
    }

    fun toggleCommentResolved(commentId: String) {
        mutateDoc { d ->
            d.copy(comments = d.comments.map { if (it.id == commentId) it.copy(resolved = !it.resolved) else it })
        }
    }

    fun deleteComment(commentId: String) {
        mutateDoc { d -> d.copy(comments = d.comments.filterNot { it.id == commentId }) }
    }

    fun runSpellCheck() {
        _spellIssues.value = OfflineSpellChecker.checkDocument(_doc.value)
    }

    fun applySpellFix(issue: SpellIssue, replacement: String) {
        mutateDoc { d ->
            d.copy(blocks = d.blocks.map { b ->
                if (b.id == issue.blockId && b is ParagraphBlock) {
                    b.copy(runs = b.runs.map { r -> r.copy(text = r.text.replaceFirst(issue.word, replacement)) })
                } else b
            })
        }
        runSpellCheck()
    }

    fun toggleReadOnly() {
        _doc.update { it.copy(isReadOnly = !it.isReadOnly) }
    }

    fun setPasswordProtection(password: String, customFonts: List<OfficeFontDescriptor>) {
        viewModelScope.launch {
            val updated = _doc.value.copy(passwordHash = "LOCKED", restrictEditing = true)
            _doc.value = updated
            repo.saveDocument(updated, customFonts, password = password)
            _snackbarMsg.value = "Document encrypted with AES-256 password"
        }
    }

    fun saveAsTemplate() {
        viewModelScope.launch {
            repo.saveUserTemplate(_doc.value)
            _snackbarMsg.value = "Saved as reusable template"
        }
    }

    fun printCurrentDocument(activityContext: Context, customFonts: List<OfficeFontDescriptor>) {
        runCatching {
            repo.pdfExporter.printDocument(activityContext, _doc.value, customFonts, _doc.value.title)
        }.onSuccess { started ->
            if (!started) {
                _snackbarMsg.value = "Printing service is unavailable from this screen"
            }
        }.onFailure { err ->
            _snackbarMsg.value = "Unable to start print job: ${err.message ?: "Unknown error"}"
        }
    }

    fun exportToFormat(format: DocumentFormat, outUri: Uri?, customFonts: List<OfficeFontDescriptor>, share: Boolean = false) {
        viewModelScope.launch {
            val file = repo.exportDocumentToFormat(_doc.value, format, outUri, customFonts)
            if (share) {
                repo.shareFile(file, format.mimeType)
            } else {
                _snackbarMsg.value = "Exported ${file.name}"
            }
        }
    }
}
