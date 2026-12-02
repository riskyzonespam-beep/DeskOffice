package com.example.deskoffice.ui.word

import android.graphics.BitmapFactory
import android.graphics.Paint
import androidx.compose.foundation.*
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.input.key.*
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.OffsetMapping
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.input.TransformedText
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.BaselineShift
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextGeometricTransform
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.deskoffice.engine.editor.GraphemeClusterHelper
import com.example.deskoffice.engine.editor.RunEditingEngine
import com.example.deskoffice.engine.fonts.FontManager
import com.example.deskoffice.engine.fonts.OfficeFontDescriptor
import com.example.deskoffice.engine.math.MathEquationEngine
import com.example.deskoffice.model.*
import com.example.deskoffice.ui.viewmodel.DrawTool
import com.example.deskoffice.ui.viewmodel.WordEditorViewModel
import com.example.ui.theme.SuccessGreen
import com.example.ui.theme.WarningAmber
import com.example.ui.theme.WordBluePrimary
import com.example.ui.theme.WordBlueTint
import kotlin.math.max
import kotlin.math.roundToInt

@Composable
fun WordWorkspaceCanvas(
    doc: OfficeDocument,
    vm: WordEditorViewModel,
    fontManager: FontManager,
    allFonts: List<OfficeFontDescriptor>,
    selectedBlockId: String?,
    selectedTableCell: Pair<Int, Int>?,
    zoomPercent: Int,
    viewMode: ViewMode,
    showRuler: Boolean,
    showGridlines: Boolean,
    showFormattingMarks: Boolean,
    showNavPane: Boolean,
    drawTool: DrawTool,
    drawColorHex: Long,
    drawStrokeWidth: Float,
    onOpenEquationEditor: (EquationBlock) -> Unit,
    onOpenFontDialog: () -> Unit = {},
    modifier: Modifier = Modifier
) {
    val sec = doc.sections.firstOrNull() ?: DocumentSection()
    val scaleFactor = zoomPercent / 100f
    val mailMergeIdx by vm.mailMergePreviewIndex.collectAsStateWithLifecycle()
    val mergeRows by vm.mailMergeRows.collectAsStateWithLifecycle()
    val activeMergeRow = mailMergeIdx?.let { mergeRows.getOrNull(it) }
    val activeSelection by vm.selection.collectAsStateWithLifecycle()
    val multiSelection by vm.multiSelection.collectAsStateWithLifecycle()
    val selectionSyncTick by vm.selectionSyncTick.collectAsStateWithLifecycle()
    val fmtState by vm.selectionFormatState.collectAsStateWithLifecycle()

    val blockCoords = remember { mutableStateMapOf<String, LayoutCoordinates>() }
    val blockLayouts = remember { mutableStateMapOf<String, TextLayoutResult>() }

    fun resolveBlockOffsetAtRoot(rootPoint: Offset): Pair<String, Int>? {
        val paras = doc.blocks.filterIsInstance<ParagraphBlock>()
        var bestId: String? = null
        var bestDist = Float.MAX_VALUE
        for (p in paras) {
            val coords = blockCoords[p.id] ?: continue
            if (!coords.isAttached) continue
            val bounds = coords.boundsInRoot()
            val dist = when {
                rootPoint.y < bounds.top -> bounds.top - rootPoint.y
                rootPoint.y > bounds.bottom -> rootPoint.y - bounds.bottom
                else -> 0f
            }
            if (dist < bestDist) {
                bestDist = dist
                bestId = p.id
            }
        }
        val targetId = bestId ?: return null
        val targetPara = paras.firstOrNull { it.id == targetId } ?: return null
        val coords = blockCoords[targetId] ?: return targetId to 0
        val layout = blockLayouts[targetId] ?: return targetId to 0
        val localOffset = rootPoint - coords.positionInRoot()
        val rawOffset = layout.getOffsetForPosition(localOffset).coerceIn(0, targetPara.plainText().length)
        val snapped = GraphemeClusterHelper.snapOffsetToCluster(targetPara.plainText(), rawOffset)
        return targetId to snapped
    }

    Row(
        modifier = modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .pointerInput(Unit) {
                detectTransformGestures { _, _, zoom, _ ->
                    if (zoom != 1f) {
                        vm.setZoom((vm.zoomPercent.value * zoom).toInt())
                    }
                }
            }
    ) {
        // Optional Navigation Pane (Headings & Bookmarks)
        if (showNavPane) {
            Surface(
                color = MaterialTheme.colorScheme.surface,
                tonalElevation = 2.dp,
                modifier = Modifier
                    .width(175.dp)
                    .fillMaxHeight()
            ) {
                Column(modifier = Modifier.padding(8.dp).verticalScroll(rememberScrollState())) {
                    Text("Navigation", fontWeight = FontWeight.Bold, fontSize = 13.sp, color = WordBluePrimary)
                    Spacer(Modifier.height(6.dp))
                    val headings = doc.blocks.filterIsInstance<ParagraphBlock>()
                        .filter { it.styleName.startsWith("Heading") || it.styleName == "Title" }
                    if (headings.isEmpty()) {
                        Text("No headings yet.\nApply Heading 1-4 styles.", fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    } else {
                        headings.forEach { h ->
                            Text(
                                text = h.plainText().ifBlank { "(Empty heading)" },
                                fontSize = 11.sp,
                                maxLines = 2,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable { vm.selectBlock(h.id) }
                                    .padding(vertical = 5.dp)
                            )
                            HorizontalDivider(thickness = 0.5.dp)
                        }
                    }
                    if (doc.bookmarks.isNotEmpty()) {
                        Spacer(Modifier.height(10.dp))
                        Text("Bookmarks", fontWeight = FontWeight.Bold, fontSize = 12.sp, color = WordBluePrimary)
                        Spacer(Modifier.height(4.dp))
                        doc.bookmarks.forEach { bm ->
                            Text(
                                text = "# ${bm.name}",
                                fontSize = 11.sp,
                                color = WordBluePrimary,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable { vm.jumpToBookmark(bm) }
                                    .padding(vertical = 4.dp)
                            )
                        }
                    }
                }
            }
        }

        Column(modifier = Modifier.weight(1f).fillMaxHeight()) {
            // Optional Horizontal Desktop Ruler
            if (showRuler && viewMode == ViewMode.PRINT_LAYOUT) {
                DesktopRulerBar(sec = sec)
            }

            // Scrollable Document Workspace
            val multiPageEnabled by vm.multiPageView.collectAsState()
            val verticalScroll = rememberScrollState()
            val horizontalScroll = rememberScrollState()
            val pages = remember(doc.blocks, viewMode) {
                if (viewMode == ViewMode.WEB_LAYOUT || viewMode == ViewMode.DRAFT_VIEW || viewMode == ViewMode.OUTLINE_VIEW) {
                    listOf(
                        PageSlice(
                            blocks = doc.blocks.filterNot { it is PageBreakBlock },
                            sectionIndex = doc.blocks.firstOrNull()?.sectionIndex ?: 0
                        )
                    )
                } else {
                    splitBlocksIntoPages(doc.blocks)
                }
            }

            Box(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .verticalScroll(verticalScroll)
                    .horizontalScroll(horizontalScroll)
                    .padding(horizontal = 16.dp, vertical = 22.dp),
                contentAlignment = Alignment.TopCenter
            ) {
                if (viewMode == ViewMode.OUTLINE_VIEW) {
                    OutlineViewSurface(
                        doc = doc,
                        vm = vm,
                        selectedBlockId = selectedBlockId,
                        scaleFactor = scaleFactor,
                        fontManager = fontManager,
                        allFonts = allFonts,
                        mergeRow = activeMergeRow
                    )
                } else {
                    val isDraft = viewMode == ViewMode.DRAFT_VIEW
                    val multiScale = if (multiPageEnabled && pages.size > 1) 0.72f else 1f
                    val pageGapDp = if (pages.size > 1) (28f * scaleFactor.coerceAtLeast(0.85f)).dp else 18.dp

                    Column(
                        verticalArrangement = Arrangement.spacedBy(pageGapDp),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        pages.forEachIndexed { pageIdx, pageSlice ->
                            val pageBlocks = pageSlice.blocks
                            val isLastPage = pageIdx == pages.lastIndex
                            val pageSec = doc.sections.getOrElse(pageSlice.sectionIndex) { sec }
                            val basePageWidthDp = when (viewMode) {
                                ViewMode.WEB_LAYOUT, ViewMode.DRAFT_VIEW -> 640f
                                else -> pageSec.effectiveWidthPt() * 0.62f
                            }
                            val pageWidthDp = (basePageWidthDp * scaleFactor * multiScale).dp
                            val minPageHeightDp = if (isDraft || viewMode == ViewMode.WEB_LAYOUT) 420.dp
                            else ((pageSec.effectiveHeightPt() * 0.62f) * scaleFactor * multiScale).dp

                            val paperColor = when {
                                viewMode == ViewMode.READ_MODE -> Color(0xFFFAF6EE)
                                isDraft -> MaterialTheme.colorScheme.surface
                                else -> Color(pageSec.pageColorHex)
                            }
                            val autoTextColor = if (paperColor.luminance() < 0.45f) Color.White else Color(0xFF1A1A1A)

                            Box(
                                modifier = Modifier
                                    .width(pageWidthDp)
                                    .heightIn(min = minPageHeightDp)
                                    .then(if (!isDraft) Modifier.shadow(6.dp, RoundedCornerShape(2.dp)) else Modifier)
                                    .background(paperColor)
                                    .then(
                                        when {
                                            isDraft -> Modifier.border(0.5.dp, MaterialTheme.colorScheme.outline)
                                            pageSec.pageBorder.enabled -> Modifier.border(pageSec.pageBorder.widthPt.dp, Color(pageSec.pageBorder.colorHex))
                                            else -> Modifier.border(0.75.dp, Color(0xFFC8C6C4))
                                        }
                                    )
                                    .drawBehind {
                                        if (showGridlines) {
                                            val step = 20.dp.toPx()
                                            var x = 0f
                                            while (x < size.width) {
                                                drawLine(Color(0x22185ABD), Offset(x, 0f), Offset(x, size.height), 0.7f)
                                                x += step
                                            }
                                            var y = 0f
                                            while (y < size.height) {
                                                drawLine(Color(0x22185ABD), Offset(0f, y), Offset(size.width, y), 0.7f)
                                                y += step
                                            }
                                        }
                                    }
                            ) {
                                // Watermark overlay (hidden in Draft view)
                                if (!isDraft && pageSec.watermark.enabled && pageSec.watermark.text.isNotBlank()) {
                                    Box(
                                        modifier = Modifier.matchParentSize(),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Text(
                                            text = pageSec.watermark.text,
                                            fontSize = 36.sp,
                                            fontWeight = FontWeight.Bold,
                                            color = Color(pageSec.watermark.colorHex),
                                            modifier = Modifier.rotate(pageSec.watermark.angleDeg)
                                        )
                                    }
                                }

                                val marginScale = 0.36f * scaleFactor * multiScale
                                val padLeft = if (isDraft) 16.dp else (pageSec.margins.leftPt * marginScale).dp.coerceIn(14.dp, 64.dp)
                                val padRight = if (isDraft) 16.dp else (pageSec.margins.rightPt * marginScale).dp.coerceIn(14.dp, 64.dp)
                                val padTop = if (isDraft) 16.dp else (pageSec.margins.topPt * marginScale).dp.coerceIn(14.dp, 64.dp)
                                val padBottom = if (isDraft) 16.dp else (pageSec.margins.bottomPt * marginScale).dp.coerceIn(14.dp, 64.dp)

                                // Page Header & Optional Top Page Number anchored inside top margin
                                val effectiveHeader = if (pageIdx == 0 && pageSec.differentFirstPage) {
                                    pageSec.firstPageHeaderText
                                } else pageSec.headerText
                                val showTopNum = !isDraft && pageSec.showPageNumbers && pageSec.pageNumberPosition == "Top"
                                if (!isDraft && (effectiveHeader.isNotBlank() || showTopNum)) {
                                    Row(
                                        modifier = Modifier
                                            .align(Alignment.TopCenter)
                                            .fillMaxWidth()
                                            .padding(
                                                start = padLeft,
                                                end = padRight,
                                                top = (padTop * 0.32f).coerceAtLeast(4.dp)
                                            ),
                                        horizontalArrangement = Arrangement.SpaceBetween
                                    ) {
                                        Text(effectiveHeader, fontSize = 9.5.sp, color = Color.Gray)
                                        if (showTopNum) {
                                            Text(formatPageNumber(pageIdx + 1, pageSec.pageNumberFormat), fontSize = 9.5.sp, color = Color.Gray)
                                        }
                                    }
                                }

                                Column(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(
                                            start = padLeft,
                                            end = padRight,
                                            top = padTop,
                                            bottom = padBottom
                                        )
                                ) {

                                    // Render blocks with multi-column support in Print Layout
                                    if (!isDraft && pageSec.columns > 1 && viewMode == ViewMode.PRINT_LAYOUT) {
                                        val colLanes = distributeIntoColumns(pageBlocks, pageSec.columns)
                                        Row(
                                            modifier = Modifier.fillMaxWidth().height(IntrinsicSize.Min),
                                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                                        ) {
                                            colLanes.forEachIndexed { colIdx, laneBlocks ->
                                                if (colIdx > 0 && pageSec.columnDivider) {
                                                    VerticalDivider(
                                                        modifier = Modifier.fillMaxHeight().padding(vertical = 4.dp),
                                                        thickness = 0.8.dp,
                                                        color = Color(0xFFB0B0B0)
                                                    )
                                                }
                                                Column(modifier = Modifier.weight(1f)) {
                                                    laneBlocks.forEachIndexed { bIdx, block ->
                                                        RenderDocBlock(
                                                            block = block,
                                                            lineIdx = bIdx,
                                                            sec = pageSec,
                                                            doc = doc,
                                                            selectedBlockId = selectedBlockId,
                                                            activeSelection = activeSelection,
                                                            multiSelection = multiSelection,
                                                            selectionSyncTick = selectionSyncTick,
                                                            fmtState = fmtState,
                                                            selectedTableCell = selectedTableCell,
                                                            showFormattingMarks = showFormattingMarks,
                                                            scaleFactor = scaleFactor * multiScale,
                                                            fontManager = fontManager,
                                                            allFonts = allFonts,
                                                            activeMergeRow = activeMergeRow,
                                                            viewMode = viewMode,
                                                            drawTool = drawTool,
                                                            autoTextColor = autoTextColor,
                                                            vm = vm,
                                                            onRegisterCoords = { id, c -> blockCoords[id] = c },
                                                            onRegisterLayout = { id, l -> blockLayouts[id] = l },
                                                            onResolveRootOffset = ::resolveBlockOffsetAtRoot,
                                                            onOpenEquationEditor = onOpenEquationEditor,
                                                            onOpenFontDialog = onOpenFontDialog
                                                        )
                                                    }
                                                }
                                            }
                                        }
                                    } else {
                                        pageBlocks.forEachIndexed { idx, block ->
                                            RenderDocBlock(
                                                block = block,
                                                lineIdx = idx,
                                                sec = pageSec,
                                                doc = doc,
                                                selectedBlockId = selectedBlockId,
                                                activeSelection = activeSelection,
                                                multiSelection = multiSelection,
                                                selectionSyncTick = selectionSyncTick,
                                                fmtState = fmtState,
                                                selectedTableCell = selectedTableCell,
                                                showFormattingMarks = showFormattingMarks,
                                                scaleFactor = scaleFactor * multiScale,
                                                fontManager = fontManager,
                                                allFonts = allFonts,
                                                activeMergeRow = activeMergeRow,
                                                viewMode = viewMode,
                                                drawTool = drawTool,
                                                autoTextColor = autoTextColor,
                                                vm = vm,
                                                onRegisterCoords = { id, c -> blockCoords[id] = c },
                                                onRegisterLayout = { id, l -> blockLayouts[id] = l },
                                                onResolveRootOffset = ::resolveBlockOffsetAtRoot,
                                                onOpenEquationEditor = onOpenEquationEditor,
                                                onOpenFontDialog = onOpenFontDialog
                                            )
                                        }
                                    }

                                    // Footnotes & Endnotes section on last page
                                    if (isLastPage && (doc.footnotes.isNotEmpty() || doc.endnotes.isNotEmpty())) {
                                        HorizontalDivider(modifier = Modifier.padding(top = 16.dp, bottom = 6.dp), color = Color.Gray)
                                        (doc.footnotes + doc.endnotes).forEach { note ->
                                            Row(
                                                modifier = Modifier.fillMaxWidth().padding(vertical = 2.dp),
                                                verticalAlignment = Alignment.CenterVertically,
                                                horizontalArrangement = Arrangement.SpaceBetween
                                            ) {
                                                Text(
                                                    text = "${if (note.isEndnote) "[Endnote ${note.number}]" else "[${note.number}]"} ${note.text}",
                                                    fontSize = 10.sp,
                                                    color = Color(0xFF404040),
                                                    modifier = Modifier.weight(1f)
                                                )
                                                IconButton(
                                                    onClick = { vm.deleteNote(note.id, note.isEndnote) },
                                                    modifier = Modifier.size(22.dp)
                                                ) {
                                                    Icon(Icons.Default.Close, "Remove note", tint = Color.Gray, modifier = Modifier.size(13.dp))
                                                }
                                            }
                                        }
                                    }

                                    // Interactive Comments Card
                                    if (isLastPage && doc.comments.isNotEmpty()) {
                                        Spacer(Modifier.height(10.dp))
                                        Surface(color = Color(0xFFFFF8DC), border = BorderStroke(0.8.dp, Color(0xFFE6C200))) {
                                            Column(modifier = Modifier.fillMaxWidth().padding(8.dp)) {
                                                Text("Review Comments (${doc.comments.size})", fontSize = 10.sp, fontWeight = FontWeight.Bold, color = Color(0xFF8A6D00))
                                                doc.comments.forEach { c ->
                                                    Row(
                                                        modifier = Modifier.fillMaxWidth().padding(vertical = 2.dp),
                                                        verticalAlignment = Alignment.CenterVertically
                                                    ) {
                                                        Text(
                                                            text = "• ${c.author}: ${c.text}" + if (c.resolved) " (Resolved)" else "",
                                                            fontSize = 10.sp,
                                                            color = if (c.resolved) Color.Gray else Color(0xFF333333),
                                                            textDecoration = if (c.resolved) TextDecoration.LineThrough else TextDecoration.None,
                                                            modifier = Modifier.weight(1f)
                                                        )
                                                        IconButton(onClick = { vm.toggleCommentResolved(c.id) }, modifier = Modifier.size(22.dp)) {
                                                            Icon(Icons.Default.Check, "Resolve comment", tint = SuccessGreen, modifier = Modifier.size(13.dp))
                                                        }
                                                        IconButton(onClick = { vm.deleteComment(c.id) }, modifier = Modifier.size(22.dp)) {
                                                            Icon(Icons.Default.Delete, "Delete comment", tint = Color.Gray, modifier = Modifier.size(13.dp))
                                                        }
                                                    }
                                                }
                                            }
                                        }
                                    }

                                }

                                // Page Footer & Accurate Page Number anchored inside bottom margin
                                val effectiveFooter = if (pageIdx == 0 && pageSec.differentFirstPage) {
                                    pageSec.firstPageFooterText
                                } else pageSec.footerText
                                val showBottomNum = !isDraft && pageSec.pageNumberPosition != "Top" && (pageSec.showPageNumbers || pages.size > 1)
                                if (!isDraft && (effectiveFooter.isNotBlank() || showBottomNum)) {
                                    Row(
                                        modifier = Modifier
                                            .align(Alignment.BottomCenter)
                                            .fillMaxWidth()
                                            .padding(
                                                start = padLeft,
                                                end = padRight,
                                                bottom = (padBottom * 0.32f).coerceAtLeast(4.dp)
                                            ),
                                        horizontalArrangement = Arrangement.SpaceBetween
                                    ) {
                                        Text(effectiveFooter, fontSize = 9.5.sp, color = Color.Gray)
                                        if (showBottomNum) {
                                            val numLabel = formatPageNumber(pageIdx + 1, pageSec.pageNumberFormat)
                                            val totalLabel = formatPageNumber(pages.size, pageSec.pageNumberFormat)
                                            Text("Page $numLabel of $totalLabel", fontSize = 9.5.sp, color = Color.Gray)
                                        }
                                    }
                                }

                                // Active Freehand Ink Overlay when Pen/Pencil/Highlighter is selected
                                if (drawTool != DrawTool.NONE && drawTool != DrawTool.ERASER) {
                                    var activePts by remember { mutableStateOf<List<InkPoint>>(emptyList()) }
                                    Canvas(
                                        modifier = Modifier
                                            .matchParentSize()
                                            .pointerInput(drawTool, drawColorHex, drawStrokeWidth) {
                                                detectDragGestures(
                                                    onDragStart = { offset -> activePts = listOf(InkPoint(offset.x, offset.y)) },
                                                    onDrag = { change, _ ->
                                                        change.consume()
                                                        activePts = activePts + InkPoint(change.position.x, change.position.y)
                                                    },
                                                    onDragEnd = {
                                                        if (activePts.size >= 2) {
                                                            vm.addInkStrokeToDocument(
                                                                InkStroke(
                                                                    points = activePts,
                                                                    colorHex = drawColorHex,
                                                                    strokeWidth = drawStrokeWidth,
                                                                    isHighlighter = drawTool == DrawTool.HIGHLIGHTER
                                                                )
                                                            )
                                                        }
                                                        activePts = emptyList()
                                                    }
                                                )
                                            }
                                    ) {
                                        if (activePts.size >= 2) {
                                            val path = Path().apply {
                                                moveTo(activePts.first().x, activePts.first().y)
                                                activePts.drop(1).forEach { lineTo(it.x, it.y) }
                                            }
                                            drawPath(
                                                path = path,
                                                color = Color(drawColorHex).copy(alpha = if (drawTool == DrawTool.HIGHLIGHTER) 0.35f else 1f),
                                                style = Stroke(width = drawStrokeWidth, cap = StrokeCap.Round, join = StrokeJoin.Round)
                                            )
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
}

private data class PageSlice(
    val blocks: List<DocBlock>,
    val sectionIndex: Int
)

private fun splitBlocksIntoPages(blocks: List<DocBlock>): List<PageSlice> {
    val pages = mutableListOf<PageSlice>()
    var current = mutableListOf<DocBlock>()
    var activeSectionIndex = blocks.firstOrNull()?.sectionIndex ?: 0
    blocks.forEach { blk ->
        if (blk is PageBreakBlock) {
            val secIdx = current.firstOrNull()?.sectionIndex ?: activeSectionIndex
            pages.add(PageSlice(current, secIdx))
            activeSectionIndex = (blk.sectionIndex).coerceAtLeast(secIdx)
            current = mutableListOf()
        } else {
            if (current.isEmpty()) activeSectionIndex = blk.sectionIndex
            current.add(blk)
        }
    }
    val lastSecIdx = current.firstOrNull()?.sectionIndex ?: activeSectionIndex
    pages.add(PageSlice(current, lastSecIdx))
    return pages
}

private fun distributeIntoColumns(blocks: List<DocBlock>, columnCount: Int): List<List<DocBlock>> {
    val cols = List(columnCount) { mutableListOf<DocBlock>() }
    val hasExplicitBreaks = blocks.any { it is ColumnBreakBlock }
    if (hasExplicitBreaks) {
        var cIdx = 0
        blocks.forEach { b ->
            if (b is ColumnBreakBlock) {
                cIdx = (cIdx + 1).coerceAtMost(columnCount - 1)
            } else {
                cols[cIdx].add(b)
            }
        }
    } else {
        val perCol = ((blocks.size + columnCount - 1) / columnCount).coerceAtLeast(1)
        blocks.forEachIndexed { idx, b ->
            val target = (idx / perCol).coerceAtMost(columnCount - 1)
            cols[target].add(b)
        }
    }
    return cols
}

@Composable
private fun OutlineViewSurface(
    doc: OfficeDocument,
    vm: WordEditorViewModel,
    selectedBlockId: String?,
    scaleFactor: Float,
    fontManager: FontManager,
    allFonts: List<OfficeFontDescriptor>,
    mergeRow: Map<String, String>?
) {
    Surface(
        color = MaterialTheme.colorScheme.surface,
        shape = RoundedCornerShape(6.dp),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
        modifier = Modifier.widthIn(max = 640.dp).fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text("Document Outline Mode", fontWeight = FontWeight.Bold, fontSize = 13.sp, color = WordBluePrimary)
            HorizontalDivider()
            doc.blocks.filterNot { it is PageBreakBlock }.forEach { block ->
                val isSelected = block.id == selectedBlockId
                val indentDp = if (block is ParagraphBlock) {
                    when (block.styleName) {
                        "Title", "Heading 1" -> 0.dp
                        "Heading 2" -> 14.dp
                        "Heading 3" -> 28.dp
                        "Heading 4" -> 42.dp
                        else -> 48.dp
                    }
                } else 24.dp
                val badge = if (block is ParagraphBlock) {
                    when (block.styleName) {
                        "Title" -> "T"
                        "Heading 1" -> "H1"
                        "Heading 2" -> "H2"
                        "Heading 3" -> "H3"
                        "Heading 4" -> "H4"
                        else -> "¶"
                    }
                } else "•"

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(start = indentDp)
                        .border(if (isSelected) 1.dp else 0.5.dp, if (isSelected) WordBluePrimary else Color(0xFFE0E0E0), RoundedCornerShape(4.dp))
                        .clickable { vm.selectBlock(block.id) }
                        .padding(horizontal = 8.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        badge,
                        fontSize = 10.sp,
                        fontWeight = FontWeight.Bold,
                        color = WordBluePrimary,
                        modifier = Modifier.width(24.dp)
                    )
                    if (block is ParagraphBlock) {
                        val activeSel by vm.selection.collectAsStateWithLifecycle()
                        val syncTick by vm.selectionSyncTick.collectAsStateWithLifecycle()
                        val selFmt by vm.selectionFormatState.collectAsStateWithLifecycle()
                        EditableParagraphView(
                            block = block,
                            lineNumber = null,
                            isSelected = isSelected,
                            activeSelection = if (isSelected) activeSel else TextRange.Zero,
                            multiSelectionRange = vm.getMultiRangeForBlock(block.id),
                            selectionSyncTick = syncTick,
                            fmtState = selFmt,
                            vm = vm,
                            showFormattingMarks = false,
                            scaleFactor = scaleFactor,
                            fontManager = fontManager,
                            allFonts = allFonts,
                            mergeRow = mergeRow,
                            isReadOnly = doc.isReadOnly,
                            onSelect = { vm.selectBlock(block.id) },
                            modifier = Modifier.weight(1f)
                        )
                    } else {
                        Text(block::class.simpleName ?: "Block", fontSize = 12.sp, modifier = Modifier.weight(1f))
                    }
                    IconButton(onClick = { vm.moveBlockUp(block.id) }, modifier = Modifier.size(26.dp)) {
                        Icon(Icons.Default.ArrowUpward, "Move up", modifier = Modifier.size(14.dp))
                    }
                    IconButton(onClick = { vm.moveBlockDown(block.id) }, modifier = Modifier.size(26.dp)) {
                        Icon(Icons.Default.ArrowDownward, "Move down", modifier = Modifier.size(14.dp))
                    }
                }
            }
        }
    }
}

@Composable
private fun RenderDocBlock(
    block: DocBlock,
    lineIdx: Int,
    sec: DocumentSection,
    doc: OfficeDocument,
    selectedBlockId: String?,
    activeSelection: TextRange,
    multiSelection: MultiParagraphSelection?,
    selectionSyncTick: Long,
    fmtState: SelectionFormatState,
    selectedTableCell: Pair<Int, Int>?,
    showFormattingMarks: Boolean,
    scaleFactor: Float,
    fontManager: FontManager,
    allFonts: List<OfficeFontDescriptor>,
    activeMergeRow: Map<String, String>?,
    viewMode: ViewMode,
    drawTool: DrawTool,
    autoTextColor: Color = Color(0xFF1A1A1A),
    vm: WordEditorViewModel,
    onRegisterCoords: (String, LayoutCoordinates) -> Unit,
    onRegisterLayout: (String, TextLayoutResult) -> Unit,
    onResolveRootOffset: (Offset) -> Pair<String, Int>?,
    onOpenEquationEditor: (EquationBlock) -> Unit,
    onOpenFontDialog: () -> Unit = {}
) {
    val isSelected = block.id == selectedBlockId
    val listOrderNumber = remember(doc.blocks, block.id) {
        computeParagraphNumberInSequence(doc.blocks, block.id)
    }
    when (block) {
        is ParagraphBlock -> {
            val multiRange = remember(doc.blocks, multiSelection, block.id) {
                vm.getMultiRangeForBlock(block.id)
            }
            EditableParagraphView(
                block = block,
                lineNumber = if (sec.lineNumbers) lineIdx + 1 else null,
                listOrderNumber = listOrderNumber,
                isSelected = isSelected,
                activeSelection = if (isSelected) activeSelection else TextRange.Zero,
                multiSelection = multiSelection,
                multiSelectionRange = multiRange,
                selectionSyncTick = selectionSyncTick,
                fmtState = fmtState,
                vm = vm,
                showFormattingMarks = showFormattingMarks,
                scaleFactor = scaleFactor,
                fontManager = fontManager,
                allFonts = allFonts,
                mergeRow = activeMergeRow,
                autoTextColor = autoTextColor,
                isReadOnly = doc.isReadOnly || viewMode == ViewMode.READ_MODE,
                onSelect = {
                    vm.selectBlock(block.id)
                },
                onRegisterCoords = onRegisterCoords,
                onRegisterLayout = onRegisterLayout,
                onResolveRootOffset = onResolveRootOffset,
                onBookmarkJump = { bmName ->
                    doc.bookmarks.firstOrNull { it.name.equals(bmName, ignoreCase = true) }?.let { vm.jumpToBookmark(it) }
                },
                onOpenFontDialog = onOpenFontDialog
            )
        }
        is TableBlock -> {
            EditableTableView(
                table = block,
                isSelected = isSelected,
                selectedCell = if (isSelected) selectedTableCell else null,
                onSelectCell = { r, c -> vm.selectTableCell(block.id, r, c) },
                onUpdateCell = { r, c, txt -> vm.updateTableCell(block.id, r, c, txt) }
            )
        }
        is ImageBlock -> {
            ImageBlockView(img = block, isSelected = isSelected, onClick = { vm.selectBlock(block.id) })
        }
        is ShapeBlock -> {
            ShapeBlockView(shape = block, isSelected = isSelected, onClick = { vm.selectBlock(block.id) })
        }
        is EquationBlock -> {
            EquationBlockView(
                eq = block,
                isSelected = isSelected,
                scaleFactor = scaleFactor,
                onClick = { vm.selectBlock(block.id) },
                onDoubleEdit = { onOpenEquationEditor(block) }
            )
        }
        is InkDrawingBlock -> {
            InkDrawingBlockView(
                ink = block,
                isSelected = isSelected,
                eraserActive = drawTool == DrawTool.ERASER,
                onClick = { vm.selectBlock(block.id) },
                onEraseAt = { x, y -> vm.eraseInkNear(block.id, x, y) }
            )
        }
        is PageBreakBlock -> {
            Row(modifier = Modifier.fillMaxWidth().padding(vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                HorizontalDivider(modifier = Modifier.weight(1f), color = WordBluePrimary.copy(alpha = 0.45f))
                Text("  Page Break  ", fontSize = 9.sp, color = WordBluePrimary)
                HorizontalDivider(modifier = Modifier.weight(1f), color = WordBluePrimary.copy(alpha = 0.45f))
            }
        }
        is ColumnBreakBlock -> {
            Text("--- Column Break ---", fontSize = 9.sp, color = WordBluePrimary, modifier = Modifier.padding(vertical = 4.dp))
        }
        is TocBlock -> {
            Surface(
                color = Color(0xFFF6F8FC),
                border = BorderStroke(1.dp, Color(0xFFD0D7DE)),
                modifier = Modifier.fillMaxWidth().padding(vertical = 6.dp)
            ) {
                Column(modifier = Modifier.padding(10.dp)) {
                    Text(block.title, fontWeight = FontWeight.Bold, fontSize = 13.sp, color = WordBluePrimary)
                    Spacer(Modifier.height(4.dp))
                    doc.blocks.filterIsInstance<ParagraphBlock>()
                        .filter { it.styleName.startsWith("Heading") }
                        .forEachIndexed { hIdx, h ->
                            Text("${hIdx + 1}. ${h.plainText()}", fontSize = 11.sp, color = Color(0xFF201F1E))
                        }
                }
            }
        }
    }
}

@Composable
private fun DesktopRulerBar(sec: DocumentSection) {
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .height(20.dp)
            .background(Color(0xFFF3F2F1))
            .border(0.5.dp, Color(0xFFD2D0CE))
            .padding(horizontal = 24.dp),
        contentAlignment = Alignment.CenterStart
    ) {
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            for (i in 0..7) {
                Text("$i", fontSize = 8.sp, color = Color(0xFF605E5C))
            }
        }
    }
}

internal data class CustomUnderlineSegment(
    val start: Int,
    val end: Int,
    val style: UnderlineStyle,
    val color: Color
)

internal data class DoubleStrikeSegment(
    val start: Int,
    val end: Int,
    val color: Color
)

internal data class BuiltParagraphVisual(
    val annotated: AnnotatedString,
    val visualTransformation: VisualTransformation,
    val customUnderlines: List<CustomUnderlineSegment>,
    val doubleStrikes: List<DoubleStrikeSegment>
)

internal fun buildParagraphVisualData(
    runs: List<TextRun>,
    rawText: String,
    styleName: String,
    showFormattingMarks: Boolean,
    multiRange: Pair<Int, Int>?,
    scaleFactor: Float,
    fontManager: FontManager,
    allFonts: List<OfficeFontDescriptor>,
    autoTextColor: Color = Color(0xFF1A1A1A)
): BuiltParagraphVisual {
    val origToTrans = IntArray(rawText.length + 1)
    val transToOrig = mutableListOf<Int>()
    val customUnderlines = mutableListOf<CustomUnderlineSegment>()
    val doubleStrikes = mutableListOf<DoubleStrikeSegment>()
    val isHeadingStyle = styleName.startsWith("Heading") || styleName == "Title"

    val builder = AnnotatedString.Builder()
    var globalOrig = 0

    for (run in runs) {
        if (run.text.isEmpty()) continue
        val runFamily = fontManager.resolveComposeFontFamily(run.fontFamily, allFonts)
        val baseSize = when {
            run.superscript || run.subscript -> run.fontSizePt * 0.68f
            else -> run.fontSizePt
        }
        val effPositionPt = run.effectivePositionPt()
        val baseShift = when {
            run.superscript -> BaselineShift(0.35f)
            run.subscript -> BaselineShift(-0.25f)
            effPositionPt != 0f -> BaselineShift(effPositionPt / run.fontSizePt.coerceAtLeast(1f))
            else -> null
        }

        val effUnderline = when {
            run.effectiveUnderlineStyle() != UnderlineStyle.NONE -> run.effectiveUnderlineStyle()
            run.hyperlinkUrl != null -> UnderlineStyle.SINGLE
            else -> UnderlineStyle.NONE
        }
        val useNativeSingleUnderline = effUnderline == UnderlineStyle.SINGLE && run.underlineColorHex == null

        val baseDeco = buildList {
            if (useNativeSingleUnderline) add(TextDecoration.Underline)
            if (run.strikethrough && !run.doubleStrikethrough) add(TextDecoration.LineThrough)
        }
        val textDeco = if (baseDeco.isEmpty()) TextDecoration.None else TextDecoration.combine(baseDeco)
        val textColor = when {
            run.isTrackedInsertion -> Color(0xFF107C10)
            run.hyperlinkUrl != null -> Color(0xFF0563C1)
            run.colorHex != null -> Color(run.colorHex)
            else -> autoTextColor
        }
        val effColorVal = run.textEffectColorHex
        val runShadow = when (run.textEffect) {
            TextEffect.SHADOW -> Shadow(
                color = Color(effColorVal ?: 0x66000000L),
                offset = Offset(2f, 2f),
                blurRadius = 3f
            )
            TextEffect.GLOW -> Shadow(
                color = Color(effColorVal ?: 0x882B7CD3L),
                offset = Offset.Zero,
                blurRadius = 8f
            )
            TextEffect.OUTLINE -> Shadow(
                color = Color(effColorVal ?: 0xFF185ABDL),
                offset = Offset(1f, 1f),
                blurRadius = 1.2f
            )
            TextEffect.REFLECTION -> Shadow(
                color = Color(effColorVal ?: 0x55185ABDL),
                offset = Offset(0f, 5.5f),
                blurRadius = 1.8f
            )
            TextEffect.NONE -> null
        }
        val effSpacingPt = run.effectiveSpacingPt()
        val runSpacing = if (effSpacingPt != 0f) {
            (effSpacingPt * scaleFactor).sp
        } else TextUnit.Unspecified
        val effScaleTransform = if (run.textScalePercent != 100) {
            TextGeometricTransform(scaleX = (run.textScalePercent / 100f).coerceIn(0.2f, 6f))
        } else null
        val effFeatures = run.buildOpenTypeFeatureSettings()

        val transRunStart = builder.length
        var activeSpanStyle: SpanStyle? = null
        val batchText = StringBuilder()

        fun flushBatch() {
            if (batchText.isNotEmpty() && activeSpanStyle != null) {
                builder.pushStyle(activeSpanStyle!!)
                builder.append(batchText.toString())
                builder.pop()
                batchText.clear()
            }
        }

        for (ch in run.text) {
            if (globalOrig < origToTrans.size) {
                origToTrans[globalOrig] = builder.length + batchText.length
            }
            val isMultiSelected = multiRange != null &&
                globalOrig >= multiRange.first && globalOrig < multiRange.second
            val bgColor = when {
                isMultiSelected -> WordBlueTint
                run.highlightHex != null -> Color(run.highlightHex)
                else -> Color.Unspecified
            }

            val isMark = showFormattingMarks && (ch == ' ' || ch == '\t')
            val isSmallCapLower = !run.allCaps && run.smallCaps && ch.isLowerCase()

            val outStr = when {
                isMark && ch == ' ' -> "·"
                isMark && ch == '\t' -> "→"
                run.allCaps -> ch.uppercase()
                isSmallCapLower -> ch.uppercase()
                else -> ch.toString()
            }

            val effSize = if (isSmallCapLower) (baseSize * 0.8f) else baseSize
            val effColor = if (isMark) Color(0xFF6B8BB8) else textColor
            val spanStyle = SpanStyle(
                fontFamily = runFamily,
                fontSize = (effSize * scaleFactor).sp,
                fontWeight = if (run.bold || isHeadingStyle) FontWeight.Bold else FontWeight.Normal,
                fontStyle = if (run.italic) FontStyle.Italic else FontStyle.Normal,
                color = effColor,
                background = bgColor,
                textDecoration = textDeco,
                baselineShift = baseShift,
                letterSpacing = runSpacing,
                shadow = runShadow,
                textGeometricTransform = effScaleTransform,
                fontFeatureSettings = effFeatures
            )
            if (activeSpanStyle != spanStyle) {
                flushBatch()
                activeSpanStyle = spanStyle
            }
            batchText.append(outStr)
            repeat(outStr.length) { transToOrig.add(globalOrig) }
            globalOrig++
        }
        flushBatch()
        val transRunEnd = builder.length
        if (transRunEnd > transRunStart) {
            if (effUnderline != UnderlineStyle.NONE && !useNativeSingleUnderline) {
                val uCol = run.underlineColorHex?.let { Color(it) } ?: textColor
                customUnderlines.add(CustomUnderlineSegment(transRunStart, transRunEnd, effUnderline, uCol))
            }
            if (run.doubleStrikethrough) {
                doubleStrikes.add(DoubleStrikeSegment(transRunStart, transRunEnd, textColor))
            }
        }
    }

    origToTrans[rawText.length] = builder.length
    if (showFormattingMarks) {
        val markStyle = SpanStyle(
            color = Color(0xFF6B8BB8),
            fontSize = ((runs.lastOrNull()?.fontSizePt ?: 12f) * scaleFactor).sp,
            fontWeight = FontWeight.Normal
        )
        builder.pushStyle(markStyle)
        builder.append("¶")
        builder.pop()
        transToOrig.add(rawText.length)
    }
    transToOrig.add(rawText.length)

    val builtString = builder.toAnnotatedString()
    val offsetMapping = object : OffsetMapping {
        override fun originalToTransformed(offset: Int): Int {
            val clamped = offset.coerceIn(0, rawText.length)
            return origToTrans[clamped]
        }

        override fun transformedToOriginal(offset: Int): Int {
            if (transToOrig.isEmpty()) return 0
            val clamped = offset.coerceIn(0, transToOrig.lastIndex)
            return transToOrig[clamped].coerceIn(0, rawText.length)
        }
    }
    val transformation = VisualTransformation { _ ->
        TransformedText(builtString, offsetMapping)
    }
    return BuiltParagraphVisual(
        annotated = builtString,
        visualTransformation = transformation,
        customUnderlines = customUnderlines,
        doubleStrikes = doubleStrikes
    )
}

@Composable
private fun EditableParagraphView(
    block: ParagraphBlock,
    lineNumber: Int?,
    listOrderNumber: Int = 1,
    isSelected: Boolean,
    activeSelection: TextRange = TextRange.Zero,
    multiSelection: MultiParagraphSelection? = null,
    multiSelectionRange: Pair<Int, Int>? = null,
    selectionSyncTick: Long = 0L,
    fmtState: SelectionFormatState = SelectionFormatState(),
    vm: WordEditorViewModel,
    showFormattingMarks: Boolean,
    scaleFactor: Float,
    fontManager: FontManager,
    allFonts: List<OfficeFontDescriptor>,
    mergeRow: Map<String, String>?,
    autoTextColor: Color = Color(0xFF1A1A1A),
    isReadOnly: Boolean,
    onSelect: () -> Unit,
    onRegisterCoords: (String, LayoutCoordinates) -> Unit = { _, _ -> },
    onRegisterLayout: (String, TextLayoutResult) -> Unit = { _, _ -> },
    onResolveRootOffset: (Offset) -> Pair<String, Int>? = { null },
    onBookmarkJump: (String) -> Unit = {},
    onOpenFontDialog: () -> Unit = {},
    modifier: Modifier = Modifier
) {
    val visibleRuns = remember(block.runs) {
        RunEditingEngine.visibleRuns(block).ifEmpty { listOf(block.runs.firstOrNull() ?: TextRun()) }
    }
    val firstRun = visibleRuns.firstOrNull() ?: TextRun()
    val context = androidx.compose.ui.platform.LocalContext.current
    val firstFontFamily = remember(firstRun.fontFamily, allFonts) {
        fontManager.resolveComposeFontFamily(firstRun.fontFamily, allFonts)
    }

    val rawText = block.plainText()
    val displayRuns = remember(visibleRuns, mergeRow) {
        if (mergeRow == null) {
            visibleRuns
        } else {
            visibleRuns.map { r ->
                var t = r.text
                mergeRow.forEach { (k, v) -> t = t.replace("{{$k}}", v) }
                r.copy(text = t)
            }
        }
    }
    val displayRawText = remember(displayRuns) { displayRuns.joinToString("") { it.text } }

    val builtVisual = remember(
        displayRuns,
        displayRawText,
        block.styleName,
        showFormattingMarks,
        multiSelectionRange,
        scaleFactor,
        allFonts,
        autoTextColor
    ) {
        buildParagraphVisualData(
            runs = displayRuns,
            rawText = displayRawText,
            styleName = block.styleName,
            showFormattingMarks = showFormattingMarks,
            multiRange = multiSelectionRange,
            scaleFactor = scaleFactor,
            fontManager = fontManager,
            allFonts = allFonts,
            autoTextColor = autoTextColor
        )
    }

    val maxRunFontSize = remember(displayRuns) {
        displayRuns.maxOfOrNull { it.fontSizePt } ?: firstRun.fontSizePt
    }
    val textAlign = when (block.alignment) {
        TextAlignMode.LEFT -> TextAlign.Start
        TextAlignMode.CENTER -> TextAlign.Center
        TextAlignMode.RIGHT -> TextAlign.End
        TextAlignMode.JUSTIFY -> TextAlign.Justify
    }

    val baseStyle = TextStyle(
        fontFamily = firstFontFamily,
        fontSize = (firstRun.fontSizePt * scaleFactor).sp,
        fontWeight = if (firstRun.bold || block.styleName.startsWith("Heading") || block.styleName == "Title") FontWeight.Bold else FontWeight.Normal,
        fontStyle = if (firstRun.italic) FontStyle.Italic else FontStyle.Normal,
        color = firstRun.colorHex?.let { Color(it) } ?: autoTextColor,
        textAlign = textAlign,
        lineHeight = (maxRunFontSize * block.lineSpacing * 1.35f * scaleFactor).sp
    )

    val listPrefix = when (block.listType) {
        ListType.BULLET -> "${block.bulletSymbol} "
        ListType.NUMBERED -> "${formatListNumber(listOrderNumber, block.numberingStyle)}. "
        ListType.MULTILEVEL -> {
            val markers = listOf("1.", "a.", "i.", "•", "◦")
            "${markers.getOrElse(block.listLevel) { "•" }} "
        }
        ListType.NONE -> ""
    }

    val borders = block.borders
    val hasCustomBorders = borders.top || borders.bottom || borders.left || borders.right

    var textFieldValue by remember(block.id) {
        mutableStateOf(
            TextFieldValue(
                text = rawText,
                selection = if (isSelected) {
                    TextRange(
                        activeSelection.start.coerceIn(0, rawText.length),
                        activeSelection.end.coerceIn(0, rawText.length)
                    )
                } else TextRange.Zero
            )
        )
    }

    LaunchedEffect(rawText, isSelected, activeSelection, selectionSyncTick) {
        val targetSel = if (isSelected) {
            TextRange(
                activeSelection.start.coerceIn(0, rawText.length),
                activeSelection.end.coerceIn(0, rawText.length)
            )
        } else TextRange.Zero

        if (textFieldValue.text != rawText || (isSelected && textFieldValue.selection != targetSel)) {
            textFieldValue = textFieldValue.copy(
                text = rawText,
                selection = targetSel,
                composition = if (textFieldValue.text == rawText) textFieldValue.composition else null
            )
        }
    }

    val focusRequester = remember(block.id) { FocusRequester() }
    LaunchedEffect(isSelected, selectionSyncTick) {
        if (isSelected && selectionSyncTick > 1L) {
            runCatching { focusRequester.requestFocus() }
        }
    }

    var localLayout by remember(block.id) { mutableStateOf<TextLayoutResult?>(null) }
    var localCoords by remember(block.id) { mutableStateOf<LayoutCoordinates?>(null) }

    Row(
        modifier = modifier
            .fillMaxWidth()
            .padding(
                start = ((block.leftIndentPt + block.listLevel * 14f) * 0.5f).dp,
                top = (block.spaceBeforePt * 0.5f).dp,
                bottom = (block.spaceAfterPt * 0.5f).dp
            )
            .then(if (block.shadingColorHex != null) Modifier.background(Color(block.shadingColorHex)) else Modifier)
            .drawBehind {
                if (hasCustomBorders) {
                    val strokePx = borders.widthPt.dp.toPx().coerceAtLeast(1.5f)
                    val bColor = Color(borders.colorHex)
                    if (borders.top) drawLine(bColor, Offset(0f, 0f), Offset(size.width, 0f), strokePx)
                    if (borders.bottom) drawLine(bColor, Offset(0f, size.height), Offset(size.width, size.height), strokePx)
                    if (borders.left) drawLine(bColor, Offset(0f, 0f), Offset(0f, size.height), strokePx)
                    if (borders.right) drawLine(bColor, Offset(size.width, 0f), Offset(size.width, size.height), strokePx)
                }
            }
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                onClick = onSelect
            )
            .pointerInput(block.id) {
                awaitPointerEventScope {
                    var wasPressed = false
                    while (true) {
                        val event = awaitPointerEvent(PointerEventPass.Final)
                        val anyPressed = event.changes.any { it.pressed }
                        if (anyPressed) {
                            wasPressed = true
                        } else if (wasPressed) {
                            wasPressed = false
                            if (vm.formatPainterStyle.value != null) {
                                vm.applyFormatPainterToCurrentSelection(wholeParagraphIfCollapsed = true)
                            } else if (vm.highlightPainterMode.value && !textFieldValue.selection.collapsed) {
                                vm.applyHighlightPainterIfActive(block.id, textFieldValue.selection)
                            }
                        }
                    }
                }
            }
            .padding(
                horizontal = if (hasCustomBorders || block.shadingColorHex != null) 6.dp else 0.dp,
                vertical = 2.dp
            ),
        verticalAlignment = Alignment.Top
    ) {
        if (lineNumber != null) {
            Text("$lineNumber  ", fontSize = 9.sp, color = Color.Gray, modifier = Modifier.padding(top = 3.dp))
        }
        if (listPrefix.isNotEmpty()) {
            Text(listPrefix, style = baseStyle)
        }
        if (block.dropCap && displayRawText.isNotEmpty()) {
            Text(
                text = displayRawText.take(1),
                fontSize = (firstRun.fontSizePt * 2.4f * scaleFactor).sp,
                fontWeight = FontWeight.Bold,
                fontFamily = firstFontFamily,
                color = WordBluePrimary,
                modifier = Modifier.padding(end = if (block.dropCapInMargin) 10.dp else 4.dp)
            )
        }
        if (isReadOnly || mergeRow != null) {
            val readOnlyText = remember(builtVisual.annotated, block.dropCap, displayRawText) {
                if (block.dropCap && builtVisual.annotated.length > 1) {
                    builtVisual.annotated.subSequence(1, builtVisual.annotated.length)
                } else if (builtVisual.annotated.isEmpty()) {
                    AnnotatedString(" ")
                } else {
                    builtVisual.annotated
                }
            }
            Text(
                text = readOnlyText,
                style = baseStyle,
                modifier = Modifier.weight(1f)
            )
        } else {
            Box(modifier = Modifier.weight(1f)) {
                BasicTextField(
                    value = textFieldValue,
                    onValueChange = { newValue ->
                        val prevValue = textFieldValue
                        textFieldValue = newValue
                        if (!isSelected) {
                            onSelect()
                        }
                        if (newValue.text != prevValue.text) {
                            vm.applyTextEdit(
                                blockId = block.id,
                                oldText = prevValue.text,
                                oldSelection = prevValue.selection,
                                newText = newValue.text,
                                newSelection = newValue.selection,
                                hasImeComposition = newValue.composition != null
                            )
                        } else if (newValue.selection != prevValue.selection || !isSelected) {
                            vm.updateSelection(block.id, newValue.selection)
                        }
                    },
                    textStyle = baseStyle,
                    cursorBrush = SolidColor(WordBluePrimary),
                    visualTransformation = builtVisual.visualTransformation,
                    onTextLayout = { layout ->
                        localLayout = layout
                        onRegisterLayout(block.id, layout)
                    },
                    modifier = Modifier
                        .fillMaxWidth()
                        .focusRequester(focusRequester)
                        .onGloballyPositioned { coords ->
                            localCoords = coords
                            onRegisterCoords(block.id, coords)
                        }
                        .onFocusChanged { focusState ->
                            if (focusState.isFocused && !isSelected) {
                                onSelect()
                            }
                        }
                        .onPreviewKeyEvent { event ->
                            if (event.type != KeyEventType.KeyDown) return@onPreviewKeyEvent false
                            when {
                                event.key == Key.Escape -> {
                                    if (vm.formatPainterStyle.value != null) {
                                        vm.clearFormatPainter()
                                        true
                                    } else if (vm.highlightPainterMode.value) {
                                        vm.stopHighlighting()
                                        true
                                    } else false
                                }
                                event.isCtrlPressed && event.isShiftPressed && event.key == Key.C -> {
                                    vm.copyFormat(); true
                                }
                                event.isCtrlPressed && event.isShiftPressed && event.key == Key.V -> {
                                    vm.pasteFormat(); true
                                }
                                event.isCtrlPressed && !event.isShiftPressed && event.key == Key.C -> {
                                    vm.copySelection(); true
                                }
                                event.isCtrlPressed && !event.isShiftPressed && event.key == Key.X -> {
                                    vm.cutSelection(); true
                                }
                                event.isCtrlPressed && !event.isShiftPressed && event.key == Key.V -> {
                                    vm.pasteFromSystemClipboard(PasteMode.KEEP_SOURCE, context); true
                                }
                                event.isCtrlPressed && event.key == Key.A -> {
                                    vm.selectAll(); true
                                }
                                event.isCtrlPressed && event.key == Key.Z -> {
                                    vm.undo(); true
                                }
                                event.isCtrlPressed && event.key == Key.Y -> {
                                    vm.redo(); true
                                }
                                event.isCtrlPressed && event.key == Key.B -> {
                                    val target = !fmtState.bold
                                    vm.applyCharFormat { it.copy(bold = target) }; true
                                }
                                event.isCtrlPressed && event.key == Key.I -> {
                                    val target = !fmtState.italic
                                    vm.applyCharFormat { it.copy(italic = target) }; true
                                }
                                event.isCtrlPressed && event.key == Key.U -> {
                                    vm.toggleSingleUnderline(); true
                                }
                                event.isCtrlPressed && !event.isShiftPressed && event.key == Key.D -> {
                                    onOpenFontDialog(); true
                                }
                                (event.isCtrlPressed && event.isShiftPressed && event.key == Key.Period) ||
                                    (event.isCtrlPressed && !event.isShiftPressed && event.key == Key.RightBracket) -> {
                                    vm.growFontSize(); true
                                }
                                (event.isCtrlPressed && event.isShiftPressed && event.key == Key.Comma) ||
                                    (event.isCtrlPressed && !event.isShiftPressed && event.key == Key.LeftBracket) -> {
                                    vm.shrinkFontSize(); true
                                }
                                event.isCtrlPressed && event.key == Key.Spacebar -> {
                                    vm.clearFormatting(); true
                                }
                                event.key == Key.Enter || event.key == Key.NumPadEnter -> {
                                    if (event.isShiftPressed) {
                                        vm.insertSoftLineBreak(block.id, textFieldValue.selection)
                                    } else {
                                        vm.splitParagraphAtCursor(block.id, textFieldValue.selection)
                                    }
                                    true
                                }
                                event.key == Key.Backspace -> {
                                    vm.deleteBackward(block.id, textFieldValue.selection)
                                    true
                                }
                                event.key == Key.Delete -> {
                                    vm.deleteForward(block.id, textFieldValue.selection)
                                    true
                                }
                                event.key == Key.DirectionLeft -> {
                                    vm.moveCursorLeft(block.id, extendSelection = event.isShiftPressed)
                                    true
                                }
                                event.key == Key.DirectionRight -> {
                                    vm.moveCursorRight(block.id, extendSelection = event.isShiftPressed)
                                    true
                                }
                                else -> false
                            }
                        }
                        .drawBehind {
                            val layout = localLayout
                            if (layout != null) {
                                val layoutText = layout.layoutInput.text.text
                                val textLen = layoutText.length

                                for (seg in builtVisual.customUnderlines) {
                                    if (seg.start >= seg.end || seg.end > textLen) continue
                                    val startLine = layout.getLineForOffset(seg.start)
                                    val endLine = layout.getLineForOffset((seg.end - 1).coerceAtLeast(seg.start))
                                    for (line in startLine..endLine) {
                                        val ls = maxOf(seg.start, layout.getLineStart(line))
                                        val le = minOf(seg.end, layout.getLineEnd(line, visibleEnd = true))
                                        if (le <= ls) continue
                                        val baseY = layout.getLineBottom(line)
                                        val strokeSingle = 1.1.dp.toPx()

                                        if (seg.style == UnderlineStyle.WORDS_ONLY) {
                                            var idx = ls
                                            while (idx < le) {
                                                while (idx < le && layoutText[idx].isWhitespace()) idx++
                                                val wStart = idx
                                                while (idx < le && !layoutText[idx].isWhitespace()) idx++
                                                val wEnd = idx
                                                if (wEnd > wStart) {
                                                    val x1 = layout.getHorizontalPosition(wStart, usePrimaryDirection = true)
                                                    val x2 = layout.getHorizontalPosition(wEnd, usePrimaryDirection = true)
                                                    drawLine(
                                                        color = seg.color,
                                                        start = Offset(minOf(x1, x2), baseY),
                                                        end = Offset(maxOf(x1, x2), baseY),
                                                        strokeWidth = strokeSingle
                                                    )
                                                }
                                            }
                                            continue
                                        }

                                        val x1 = layout.getHorizontalPosition(ls, usePrimaryDirection = true)
                                        val x2 = layout.getHorizontalPosition(le, usePrimaryDirection = true)
                                        val leftX = minOf(x1, x2)
                                        val rightX = maxOf(x1, x2)

                                        when (seg.style) {
                                            UnderlineStyle.SINGLE -> drawLine(
                                                color = seg.color,
                                                start = Offset(leftX, baseY),
                                                end = Offset(rightX, baseY),
                                                strokeWidth = strokeSingle
                                            )
                                            UnderlineStyle.THICK -> drawLine(
                                                color = seg.color,
                                                start = Offset(leftX, baseY),
                                                end = Offset(rightX, baseY),
                                                strokeWidth = 2.2.dp.toPx()
                                            )
                                            UnderlineStyle.DOUBLE -> {
                                                drawLine(
                                                    color = seg.color,
                                                    start = Offset(leftX, baseY - 0.8.dp.toPx()),
                                                    end = Offset(rightX, baseY - 0.8.dp.toPx()),
                                                    strokeWidth = 1.dp.toPx()
                                                )
                                                drawLine(
                                                    color = seg.color,
                                                    start = Offset(leftX, baseY + 1.6.dp.toPx()),
                                                    end = Offset(rightX, baseY + 1.6.dp.toPx()),
                                                    strokeWidth = 1.dp.toPx()
                                                )
                                            }
                                            UnderlineStyle.DOTTED -> drawLine(
                                                color = seg.color,
                                                start = Offset(leftX, baseY),
                                                end = Offset(rightX, baseY),
                                                strokeWidth = strokeSingle,
                                                pathEffect = PathEffect.dashPathEffect(floatArrayOf(2.dp.toPx(), 2.5.dp.toPx()), 0f)
                                            )
                                            UnderlineStyle.DASHED -> drawLine(
                                                color = seg.color,
                                                start = Offset(leftX, baseY),
                                                end = Offset(rightX, baseY),
                                                strokeWidth = strokeSingle,
                                                pathEffect = PathEffect.dashPathEffect(floatArrayOf(6.dp.toPx(), 3.5.dp.toPx()), 0f)
                                            )
                                            UnderlineStyle.DASH_DOT -> drawLine(
                                                color = seg.color,
                                                start = Offset(leftX, baseY),
                                                end = Offset(rightX, baseY),
                                                strokeWidth = strokeSingle,
                                                pathEffect = PathEffect.dashPathEffect(
                                                    floatArrayOf(7.dp.toPx(), 2.5.dp.toPx(), 2.dp.toPx(), 2.5.dp.toPx()),
                                                    0f
                                                )
                                            )
                                            UnderlineStyle.DOT_DOT_DASH -> drawLine(
                                                color = seg.color,
                                                start = Offset(leftX, baseY),
                                                end = Offset(rightX, baseY),
                                                strokeWidth = strokeSingle,
                                                pathEffect = PathEffect.dashPathEffect(
                                                    floatArrayOf(
                                                        7.dp.toPx(), 2.dp.toPx(),
                                                        1.8.dp.toPx(), 2.dp.toPx(),
                                                        1.8.dp.toPx(), 2.dp.toPx()
                                                    ),
                                                    0f
                                                )
                                            )
                                            UnderlineStyle.WAVY -> {
                                                val amp = 1.3.dp.toPx()
                                                val halfWave = 3.dp.toPx().coerceAtLeast(2f)
                                                val path = Path().apply {
                                                    var x = leftX
                                                    var up = true
                                                    moveTo(x, baseY)
                                                    while (x < rightX) {
                                                        val nx = (x + halfWave).coerceAtMost(rightX)
                                                        val ny = if (up) baseY - amp else baseY + amp
                                                        lineTo(nx, ny)
                                                        x = nx
                                                        up = !up
                                                    }
                                                }
                                                drawPath(path = path, color = seg.color, style = Stroke(width = 1.dp.toPx()))
                                            }
                                            UnderlineStyle.WORDS_ONLY, UnderlineStyle.NONE -> {}
                                        }
                                    }
                                }

                                for (ds in builtVisual.doubleStrikes) {
                                    if (ds.start >= ds.end || ds.end > textLen) continue
                                    val startLine = layout.getLineForOffset(ds.start)
                                    val endLine = layout.getLineForOffset((ds.end - 1).coerceAtLeast(ds.start))
                                    for (line in startLine..endLine) {
                                        val ls = maxOf(ds.start, layout.getLineStart(line))
                                        val le = minOf(ds.end, layout.getLineEnd(line, visibleEnd = true))
                                        if (le <= ls) continue
                                        val x1 = layout.getHorizontalPosition(ls, usePrimaryDirection = true)
                                        val x2 = layout.getHorizontalPosition(le, usePrimaryDirection = true)
                                        val midY = (layout.getLineTop(line) + layout.getLineBottom(line)) / 2f
                                        val gap = 1.4.dp.toPx()
                                        drawLine(ds.color, Offset(minOf(x1, x2), midY - gap), Offset(maxOf(x1, x2), midY - gap), 1.dp.toPx())
                                        drawLine(ds.color, Offset(minOf(x1, x2), midY + gap), Offset(maxOf(x1, x2), midY + gap), 1.dp.toPx())
                                    }
                                }
                            }
                        }
                        .testTag("paragraph_input_${block.id}"),
                    decorationBox = { inner ->
                        Box {
                            if (rawText.isEmpty() && !showFormattingMarks) {
                                Text(
                                    text = "Type here (English or বাংলা)...",
                                    color = Color(0xFFB0B0B0),
                                    fontSize = (firstRun.fontSizePt * scaleFactor).sp
                                )
                            }
                            inner()
                        }
                    }
                )

                // Draggable Start / End Selection Handles for Cross-Paragraph Selection
                val layout = localLayout
                val coords = localCoords
                if (layout != null && coords != null) {
                    val showStartHandle = (multiSelection?.startBlockId == block.id) ||
                        (multiSelection == null && isSelected && !activeSelection.collapsed)
                    val showEndHandle = (multiSelection?.endBlockId == block.id) ||
                        (multiSelection == null && isSelected && !activeSelection.collapsed)

                    if (showStartHandle) {
                        val anchorOffset = if (multiSelection != null) {
                            (multiSelectionRange?.first ?: 0).coerceIn(0, rawText.length)
                        } else {
                            minOf(activeSelection.start, activeSelection.end).coerceIn(0, rawText.length)
                        }
                        val fixedEndBlock = multiSelection?.endBlockId ?: block.id
                        val fixedEndOffset = if (multiSelection != null) {
                            multiSelection.endOffset
                        } else {
                            maxOf(activeSelection.start, activeSelection.end).coerceIn(0, rawText.length)
                        }
                        val rect = layout.getCursorRect(
                            builtVisual.visualTransformation.filter(AnnotatedString(rawText))
                                .offsetMapping.originalToTransformed(anchorOffset)
                                .coerceIn(0, layout.layoutInput.text.length)
                        )
                        CrossParagraphHandleDot(
                            anchorOffset = Offset(rect.left, rect.bottom),
                            coords = coords,
                            onDragToRoot = { rootPos ->
                                val hit = onResolveRootOffset(rootPos)
                                if (hit != null) {
                                    if (hit.first == fixedEndBlock) {
                                        val lo = minOf(hit.second, fixedEndOffset)
                                        val hi = maxOf(hit.second, fixedEndOffset)
                                        vm.updateSelection(hit.first, TextRange(lo, hi), clearMulti = true)
                                    } else {
                                        vm.setMultiParagraphSelection(
                                            MultiParagraphSelection(hit.first, hit.second, fixedEndBlock, fixedEndOffset)
                                        )
                                    }
                                }
                            },
                            onDragEnd = {
                                if (vm.formatPainterStyle.value != null) {
                                    vm.applyFormatPainterToCurrentSelection(wholeParagraphIfCollapsed = false)
                                } else if (vm.highlightPainterMode.value && !textFieldValue.selection.collapsed) {
                                    vm.applyHighlightPainterIfActive(block.id, textFieldValue.selection)
                                }
                            }
                        )
                    }
                    if (showEndHandle) {
                        val anchorOffset = if (multiSelection != null) {
                            (multiSelectionRange?.second ?: rawText.length).coerceIn(0, rawText.length)
                        } else {
                            maxOf(activeSelection.start, activeSelection.end).coerceIn(0, rawText.length)
                        }
                        val fixedStartBlock = multiSelection?.startBlockId ?: block.id
                        val fixedStartOffset = if (multiSelection != null) {
                            multiSelection.startOffset
                        } else {
                            minOf(activeSelection.start, activeSelection.end).coerceIn(0, rawText.length)
                        }
                        val rect = layout.getCursorRect(
                            builtVisual.visualTransformation.filter(AnnotatedString(rawText))
                                .offsetMapping.originalToTransformed(anchorOffset)
                                .coerceIn(0, layout.layoutInput.text.length)
                        )
                        CrossParagraphHandleDot(
                            anchorOffset = Offset(rect.left, rect.bottom),
                            coords = coords,
                            onDragToRoot = { rootPos ->
                                val hit = onResolveRootOffset(rootPos)
                                if (hit != null) {
                                    if (hit.first == fixedStartBlock) {
                                        val lo = minOf(fixedStartOffset, hit.second)
                                        val hi = maxOf(fixedStartOffset, hit.second)
                                        vm.updateSelection(hit.first, TextRange(lo, hi), clearMulti = true)
                                    } else {
                                        vm.setMultiParagraphSelection(
                                            MultiParagraphSelection(fixedStartBlock, fixedStartOffset, hit.first, hit.second)
                                        )
                                    }
                                }
                            },
                            onDragEnd = {
                                if (vm.formatPainterStyle.value != null) {
                                    vm.applyFormatPainterToCurrentSelection(wholeParagraphIfCollapsed = false)
                                } else if (vm.highlightPainterMode.value && !textFieldValue.selection.collapsed) {
                                    vm.applyHighlightPainterIfActive(block.id, textFieldValue.selection)
                                }
                            }
                        )
                    }
                }
            }
        }
        visibleRuns.firstOrNull { it.hyperlinkUrl != null }?.hyperlinkUrl?.let { link ->
            IconButton(
                onClick = {
                    if (link.startsWith("#")) {
                        onBookmarkJump(link.removePrefix("#"))
                    } else {
                        runCatching {
                            val intent = android.content.Intent(android.content.Intent.ACTION_VIEW, android.net.Uri.parse(link))
                            context.startActivity(intent)
                        }
                    }
                },
                modifier = Modifier.size(22.dp)
            ) {
                Icon(Icons.Default.OpenInNew, "Open Link", tint = WordBluePrimary, modifier = Modifier.size(14.dp))
            }
        }
    }
}

@Composable
private fun CrossParagraphHandleDot(
    anchorOffset: Offset,
    coords: LayoutCoordinates,
    onDragToRoot: (Offset) -> Unit,
    onDragEnd: () -> Unit = {}
) {
    val latestOnDrag by rememberUpdatedState(onDragToRoot)
    val latestOnDragEnd by rememberUpdatedState(onDragEnd)
    val latestAnchor by rememberUpdatedState(anchorOffset)
    Box(
        modifier = Modifier
            .offset {
                IntOffset(
                    x = (latestAnchor.x - 8.dp.toPx()).roundToInt(),
                    y = latestAnchor.y.roundToInt()
                )
            }
            .size(16.dp)
            .clip(CircleShape)
            .background(WordBluePrimary)
            .border(1.5.dp, Color.White, CircleShape)
            .pointerInput(coords) {
                var dragRoot = Offset.Zero
                detectDragGestures(
                    onDragStart = {
                        if (coords.isAttached) {
                            dragRoot = coords.positionInRoot() + latestAnchor
                        }
                    },
                    onDrag = { change, dragAmount ->
                        change.consume()
                        dragRoot += dragAmount
                        latestOnDrag(dragRoot)
                    },
                    onDragEnd = {
                        latestOnDragEnd()
                    }
                )
            }
    )
}

@Composable
private fun EditableTableView(
    table: TableBlock,
    isSelected: Boolean,
    selectedCell: Pair<Int, Int>?,
    onSelectCell: (Int, Int) -> Unit,
    onUpdateCell: (Int, Int, String) -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 8.dp)
            .then(if (isSelected) Modifier.border(1.5.dp, WordBluePrimary) else Modifier)
    ) {
        table.rows.forEachIndexed { rIdx, row ->
            Row(modifier = Modifier.fillMaxWidth()) {
                row.cells.forEachIndexed { cIdx, cell ->
                    if (!cell.isMergedPlaceholder) {
                        val isCellSelected = selectedCell == (rIdx to cIdx)
                        Box(
                            modifier = Modifier
                                .weight(cell.colSpan.toFloat())
                                .defaultMinSize(minHeight = 34.dp)
                                .background(cell.backgroundColorHex?.let { Color(it) } ?: Color.White)
                                .border(
                                    width = if (isCellSelected) 1.5.dp else 0.7.dp,
                                    color = if (isCellSelected) WordBluePrimary else Color(cell.borderColorHex)
                                )
                                .clickable { onSelectCell(rIdx, cIdx) }
                                .padding(6.dp)
                        ) {
                            BasicTextField(
                                value = cell.text,
                                onValueChange = { onUpdateCell(rIdx, cIdx, it) },
                                textStyle = TextStyle(
                                    fontSize = 11.5.sp,
                                    fontWeight = if (cell.bold) FontWeight.Bold else FontWeight.Normal,
                                    color = Color(cell.colorHex)
                                ),
                                modifier = Modifier.fillMaxWidth()
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun ImageBlockView(img: ImageBlock, isSelected: Boolean, onClick: () -> Unit) {
    val bmp = remember(img.imagePath) { BitmapFactory.decodeFile(img.imagePath) }
    Box(
        modifier = Modifier
            .padding(vertical = 6.dp)
            .then(if (isSelected) Modifier.border(2.dp, WordBluePrimary) else Modifier)
            .clickable(onClick = onClick)
    ) {
        if (bmp != null) {
            Image(
                bitmap = bmp.asImageBitmap(),
                contentDescription = img.caption ?: "Inserted document image",
                contentScale = ContentScale.Fit,
                modifier = Modifier
                    .width((img.widthPt * 0.7f).dp)
                    .height((img.heightPt * 0.7f).dp)
                    .rotate(img.rotationDeg)
                    .alpha(img.alpha)
                    .graphicsLayer { scaleX = if (img.flipHorizontal) -1f else 1f }
            )
        } else {
            Text("[Image missing: ${img.imagePath}]", fontSize = 11.sp, color = Color.Gray, modifier = Modifier.padding(8.dp))
        }
    }
}

@Composable
private fun ShapeBlockView(shape: ShapeBlock, isSelected: Boolean, onClick: () -> Unit) {
    val isSpecialContainer = shape.shapeType == ShapeType.LINE ||
        shape.shapeType == ShapeType.TRIANGLE ||
        shape.shapeType == ShapeType.STAR ||
        shape.shapeType == ShapeType.ARROW_RIGHT ||
        shape.shapeType == ShapeType.CALLOUT
    Box(
        modifier = Modifier
            .padding(vertical = 6.dp)
            .width((shape.widthPt * 0.85f).dp)
            .height((shape.heightPt * 0.85f).dp)
            .rotate(shape.rotationDeg)
            .then(
                if (isSpecialContainer) {
                    Modifier.then(if (isSelected) Modifier.border(1.5.dp, WordBluePrimary, RoundedCornerShape(4.dp)) else Modifier)
                } else {
                    Modifier
                        .clip(RoundedCornerShape(if (shape.shapeType == ShapeType.OVAL) 50 else 6))
                        .background(Color(shape.fillColorHex))
                        .border(
                            width = if (isSelected) 2.dp else shape.strokeWidthPt.dp,
                            color = if (isSelected) WordBluePrimary else Color(shape.strokeColorHex),
                            shape = RoundedCornerShape(if (shape.shapeType == ShapeType.OVAL) 50 else 6)
                        )
                }
            )
            .clickable(onClick = onClick)
            .padding(8.dp),
        contentAlignment = Alignment.Center
    ) {
        when (shape.shapeType) {
            ShapeType.CHART_BAR -> {
                val maxVal = max(1f, shape.chartData.maxOfOrNull { it.second } ?: 100f)
                Column(modifier = Modifier.fillMaxSize()) {
                    Text(shape.text, fontSize = 10.sp, fontWeight = FontWeight.Bold, color = Color(0xFF1A1A1A))
                    Spacer(Modifier.height(4.dp))
                    Row(
                        modifier = Modifier.weight(1f).fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceEvenly,
                        verticalAlignment = Alignment.Bottom
                    ) {
                        shape.chartData.forEach { (label, value) ->
                            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                Text("${value.toInt()}", fontSize = 7.sp, color = Color(0xFF444444))
                                Box(
                                    modifier = Modifier
                                        .width(22.dp)
                                        .fillMaxHeight((value / maxVal).coerceIn(0.1f, 1f) * 0.72f)
                                        .background(WordBluePrimary, RoundedCornerShape(topStart = 3.dp, topEnd = 3.dp))
                                )
                                Text(label, fontSize = 8.sp, color = Color(0xFF333333))
                            }
                        }
                    }
                }
            }
            ShapeType.CHART_LINE -> {
                val data = shape.chartData.ifEmpty { listOf("A" to 30f, "B" to 65f, "C" to 50f) }
                val maxVal = max(1f, data.maxOf { it.second })
                Column(modifier = Modifier.fillMaxSize()) {
                    Text(shape.text, fontSize = 10.sp, fontWeight = FontWeight.Bold, color = Color(0xFF1A1A1A))
                    Canvas(modifier = Modifier.weight(1f).fillMaxWidth().padding(horizontal = 8.dp, vertical = 6.dp)) {
                        drawLine(Color.Gray, Offset(0f, size.height), Offset(size.width, size.height), 1.5f)
                        drawLine(Color.Gray, Offset(0f, 0f), Offset(0f, size.height), 1.5f)
                        if (data.size >= 2) {
                            val stepX = size.width / (data.size - 1)
                            val pts = data.mapIndexed { i, (_, v) ->
                                Offset(i * stepX, size.height - (v / maxVal).coerceIn(0f, 1f) * (size.height * 0.85f))
                            }
                            for (i in 0 until pts.lastIndex) {
                                drawLine(WordBluePrimary, pts[i], pts[i + 1], 4f)
                            }
                            pts.forEach { p -> drawCircle(Color(0xFFB30B00), 5f, p) }
                        }
                    }
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        data.forEach { (lbl, _) -> Text(lbl, fontSize = 8.sp, color = Color(0xFF333333)) }
                    }
                }
            }
            ShapeType.CHART_PIE -> {
                val data = shape.chartData.ifEmpty { listOf("Q1" to 40f, "Q2" to 60f) }
                val total = max(1f, data.sumOf { it.second.toDouble() }.toFloat())
                val palette = listOf(WordBluePrimary, Color(0xFF107C10), Color(0xFFD83B01), Color(0xFF5C2D91), Color(0xFF008080))
                Row(modifier = Modifier.fillMaxSize(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceEvenly) {
                    Canvas(modifier = Modifier.size(72.dp)) {
                        var startAngle = -90f
                        data.forEachIndexed { i, (_, v) ->
                            val sweep = (v / total) * 360f
                            drawArc(
                                color = palette[i % palette.size],
                                startAngle = startAngle,
                                sweepAngle = sweep,
                                useCenter = true
                            )
                            startAngle += sweep
                        }
                    }
                    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Text(shape.text, fontSize = 9.sp, fontWeight = FontWeight.Bold, color = Color(0xFF1A1A1A))
                        data.forEachIndexed { i, (lbl, v) ->
                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                                Box(Modifier.size(8.dp).background(palette[i % palette.size]))
                                Text("$lbl (${v.toInt()})", fontSize = 8.sp, color = Color(0xFF333333))
                            }
                        }
                    }
                }
            }
            ShapeType.SMART_ART_PROCESS -> {
                val items = shape.text.split("->").map { it.trim() }.filter { it.isNotEmpty() }.ifEmpty { listOf("Step 1", "Step 2", "Step 3") }
                Row(modifier = Modifier.fillMaxSize(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    items.forEachIndexed { idx, item ->
                        Surface(color = WordBluePrimary, shape = RoundedCornerShape(4.dp), modifier = Modifier.weight(1f)) {
                            Text(item, fontSize = 9.sp, color = Color.White, textAlign = TextAlign.Center, modifier = Modifier.padding(4.dp), maxLines = 2)
                        }
                        if (idx < items.lastIndex) Text("▶", fontSize = 10.sp, color = WordBluePrimary)
                    }
                }
            }
            ShapeType.SMART_ART_HIERARCHY -> {
                val items = shape.text.split("->").map { it.trim() }.filter { it.isNotEmpty() }.ifEmpty { listOf("Director", "Team A", "Team B") }
                Column(modifier = Modifier.fillMaxSize(), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.SpaceEvenly) {
                    Surface(color = WordBluePrimary, shape = RoundedCornerShape(4.dp)) {
                        Text(items.first(), fontSize = 9.sp, color = Color.White, modifier = Modifier.padding(horizontal = 10.dp, vertical = 3.dp))
                    }
                    val children = items.drop(1).ifEmpty { listOf("Sub 1", "Sub 2") }
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        children.forEach { ch ->
                            Surface(color = Color.White, border = BorderStroke(1.dp, WordBluePrimary), shape = RoundedCornerShape(4.dp)) {
                                Text(ch, fontSize = 8.5.sp, color = Color(0xFF1A1A1A), modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp))
                            }
                        }
                    }
                }
            }
            ShapeType.LINE -> {
                Canvas(modifier = Modifier.fillMaxSize()) {
                    drawLine(
                        color = Color(shape.strokeColorHex),
                        start = Offset(0f, size.height / 2f),
                        end = Offset(size.width, size.height / 2f),
                        strokeWidth = shape.strokeWidthPt.dp.toPx().coerceAtLeast(3f)
                    )
                }
            }
            ShapeType.TRIANGLE, ShapeType.STAR, ShapeType.ARROW_RIGHT, ShapeType.CALLOUT -> {
                Canvas(modifier = Modifier.fillMaxSize()) {
                    val path = Path()
                    val w = size.width
                    val h = size.height
                    when (shape.shapeType) {
                        ShapeType.TRIANGLE -> {
                            path.moveTo(w / 2f, 0f); path.lineTo(w, h); path.lineTo(0f, h); path.close()
                        }
                        ShapeType.ARROW_RIGHT -> {
                            path.moveTo(0f, h * 0.25f); path.lineTo(w * 0.65f, h * 0.25f)
                            path.lineTo(w * 0.65f, 0f); path.lineTo(w, h * 0.5f)
                            path.lineTo(w * 0.65f, h); path.lineTo(w * 0.65f, h * 0.75f)
                            path.lineTo(0f, h * 0.75f); path.close()
                        }
                        ShapeType.CALLOUT -> {
                            path.addRoundRect(androidx.compose.ui.geometry.RoundRect(0f, 0f, w, h * 0.78f, 12f, 12f))
                            path.moveTo(w * 0.2f, h * 0.78f); path.lineTo(w * 0.12f, h); path.lineTo(w * 0.36f, h * 0.78f); path.close()
                        }
                        else -> { // STAR 5-point
                            val cx = w / 2f; val cy = h / 2f
                            val outer = minOf(w, h) / 2f; val inner = outer * 0.42f
                            for (i in 0 until 10) {
                                val r = if (i % 2 == 0) outer else inner
                                val angle = Math.toRadians((i * 36.0) - 90.0)
                                val px = (cx + r * kotlin.math.cos(angle)).toFloat()
                                val py = (cy + r * kotlin.math.sin(angle)).toFloat()
                                if (i == 0) path.moveTo(px, py) else path.lineTo(px, py)
                            }
                            path.close()
                        }
                    }
                    drawPath(path, Color(shape.fillColorHex))
                    drawPath(path, Color(shape.strokeColorHex), style = Stroke(width = shape.strokeWidthPt.dp.toPx()))
                }
                if (shape.text.isNotBlank()) {
                    Text(shape.text, fontSize = 10.sp, color = Color(0xFF1A1A1A), textAlign = TextAlign.Center)
                }
            }
            ShapeType.SIGNATURE_LINE -> {
                Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Bottom, modifier = Modifier.fillMaxSize()) {
                    Text("X ____________________", fontSize = 11.sp, color = Color(0xFF333333))
                    Text(shape.text, fontSize = 10.sp, fontWeight = FontWeight.Medium, color = Color(0xFF605E5C), textAlign = TextAlign.Center)
                }
            }
            else -> {
                Text(
                    text = shape.text.ifBlank { shape.shapeType.label },
                    fontSize = if (shape.shapeType == ShapeType.WORD_ART) 18.sp else 12.sp,
                    fontWeight = if (shape.shapeType == ShapeType.WORD_ART) FontWeight.ExtraBold else FontWeight.Medium,
                    color = if (shape.shapeType == ShapeType.WORD_ART) Color(shape.strokeColorHex) else Color(0xFF1A1A1A),
                    textAlign = TextAlign.Center
                )
            }
        }
    }
}

@Composable
private fun EquationBlockView(
    eq: EquationBlock,
    isSelected: Boolean,
    scaleFactor: Float,
    onClick: () -> Unit,
    onDoubleEdit: () -> Unit
) {
    val node = remember(eq.latex) { MathEquationEngine.parse(eq.latex) }
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 6.dp)
            .then(if (isSelected) Modifier.border(1.5.dp, WordBluePrimary, RoundedCornerShape(4.dp)) else Modifier)
            .clickable {
                if (isSelected) onDoubleEdit() else onClick()
            }
            .padding(8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Canvas(
            modifier = Modifier
                .weight(1f)
                .height((48 * scaleFactor).dp)
        ) {
            drawIntoCanvas { canvas ->
                val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    color = eq.colorHex.toInt()
                    textSize = eq.fontSizePt * 2.2f * scaleFactor
                }
                val metrics = MathEquationEngine.measure(node, paint.textSize, paint)
                val x = ((size.width - metrics.width) / 2f).coerceAtLeast(8f)
                val baseline = (size.height + metrics.ascent - metrics.descent) / 2f
                MathEquationEngine.draw(canvas.nativeCanvas, node, x, baseline, paint.textSize, paint)
            }
        }
        eq.equationNumber?.let { num ->
            Text("($num)", fontSize = 11.sp, color = Color.Gray, modifier = Modifier.padding(start = 6.dp))
        }
    }
}

@Composable
private fun InkDrawingBlockView(
    ink: InkDrawingBlock,
    isSelected: Boolean,
    eraserActive: Boolean,
    onClick: () -> Unit,
    onEraseAt: (Float, Float) -> Unit
) {
    Canvas(
        modifier = Modifier
            .fillMaxWidth()
            .height(ink.heightPt.dp)
            .then(if (isSelected) Modifier.border(1.5.dp, WordBluePrimary) else Modifier)
            .then(
                if (eraserActive) {
                    Modifier
                        .pointerInput(ink.id) {
                            detectTapGestures { o -> onEraseAt(o.x, o.y) }
                        }
                        .pointerInput(ink.id, "drag") {
                            detectDragGestures { ch, _ ->
                                ch.consume()
                                onEraseAt(ch.position.x, ch.position.y)
                            }
                        }
                } else {
                    Modifier.clickable(onClick = onClick)
                }
            )
    ) {
        ink.strokes.forEach { st ->
            if (st.points.size >= 2) {
                val path = Path().apply {
                    moveTo(st.points.first().x, st.points.first().y)
                    st.points.drop(1).forEach { lineTo(it.x, it.y) }
                }
                drawPath(
                    path = path,
                    color = Color(st.colorHex).copy(alpha = if (st.isHighlighter) 0.35f else 1f),
                    style = Stroke(width = st.strokeWidth, cap = StrokeCap.Round, join = StrokeJoin.Round)
                )
            }
        }
    }
}

@Composable
fun WordStatusBar(
    pageIndex: Int,
    totalPages: Int,
    wordCount: Int,
    charCount: Int,
    languageCode: String,
    spellIssueCount: Int,
    viewMode: ViewMode,
    zoomPercent: Int,
    onToggleLanguage: () -> Unit,
    onSpellClick: () -> Unit,
    onSetViewMode: (ViewMode) -> Unit,
    onZoomChange: (Int) -> Unit
) {
    Surface(
        color = MaterialTheme.colorScheme.surfaceVariant,
        tonalElevation = 2.dp,
        modifier = Modifier
            .fillMaxWidth()
            .navigationBarsPadding()
    ) {
        Column {
            HorizontalDivider(thickness = 1.dp, color = MaterialTheme.colorScheme.outline)
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState())
                    .padding(horizontal = 8.dp, vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text("Page $pageIndex of $totalPages", fontSize = 11.sp)
                Text("$wordCount words", fontSize = 11.sp)
                Text("$charCount chars", fontSize = 11.sp)
                Text(
                    text = if (languageCode.startsWith("bn")) "বাংলা (BN)" else "English (US)",
                    fontSize = 11.sp,
                    color = WordBluePrimary,
                    fontWeight = FontWeight.Medium,
                    modifier = Modifier.clickable(onClick = onToggleLanguage)
                )
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.clickable(onClick = onSpellClick)
                ) {
                    Icon(
                        if (spellIssueCount == 0) Icons.Default.CheckCircle else Icons.Default.ErrorOutline,
                        contentDescription = "Spelling status",
                        tint = if (spellIssueCount == 0) SuccessGreen else WarningAmber,
                        modifier = Modifier.size(14.dp)
                    )
                    Spacer(Modifier.width(3.dp))
                    Text(if (spellIssueCount == 0) "No issues" else "$spellIssueCount issues", fontSize = 11.sp)
                }

                Spacer(Modifier.width(8.dp))

                IconButton(onClick = { onSetViewMode(ViewMode.READ_MODE) }, modifier = Modifier.size(28.dp)) {
                    Icon(Icons.Default.ChromeReaderMode, "Read Mode", tint = if (viewMode == ViewMode.READ_MODE) WordBluePrimary else Color.Gray, modifier = Modifier.size(16.dp))
                }
                IconButton(onClick = { onSetViewMode(ViewMode.PRINT_LAYOUT) }, modifier = Modifier.size(28.dp)) {
                    Icon(Icons.Default.Description, "Print Layout", tint = if (viewMode == ViewMode.PRINT_LAYOUT) WordBluePrimary else Color.Gray, modifier = Modifier.size(16.dp))
                }
                IconButton(onClick = { onSetViewMode(ViewMode.WEB_LAYOUT) }, modifier = Modifier.size(28.dp)) {
                    Icon(Icons.Default.Language, "Web Layout", tint = if (viewMode == ViewMode.WEB_LAYOUT) WordBluePrimary else Color.Gray, modifier = Modifier.size(16.dp))
                }

                IconButton(onClick = { onZoomChange(zoomPercent - 15) }, modifier = Modifier.size(26.dp)) {
                    Icon(Icons.Default.Remove, "Zoom Out", modifier = Modifier.size(15.dp))
                }
                Slider(
                    value = zoomPercent.toFloat(),
                    onValueChange = { onZoomChange(it.toInt()) },
                    valueRange = 50f..250f,
                    modifier = Modifier.width(85.dp).height(24.dp)
                )
                IconButton(onClick = { onZoomChange(zoomPercent + 15) }, modifier = Modifier.size(26.dp)) {
                    Icon(Icons.Default.Add, "Zoom In", modifier = Modifier.size(15.dp))
                }
                Text("$zoomPercent%", fontSize = 11.sp, fontWeight = FontWeight.Medium)
            }
        }
    }
}

internal fun computeParagraphNumberInSequence(blocks: List<DocBlock>, targetId: String): Int {
    var count = 0
    for (blk in blocks) {
        if (blk is ParagraphBlock && blk.listType == ListType.NUMBERED) {
            count++
        } else if (blk !is PageBreakBlock && blk !is ColumnBreakBlock) {
            count = 0
        }
        if (blk.id == targetId) return count.coerceAtLeast(1)
    }
    return 1
}

internal fun formatListNumber(index: Int, style: String): String = when (style) {
    "a" -> ('a' + ((index - 1) % 26)).toString()
    "I" -> toRoman(index)
    "bn" -> index.toString().map { ch -> if (ch in '0'..'9') "০১২৩৪৫৬৭৮৯"[ch - '0'] else ch }.joinToString("")
    else -> index.toString()
}

internal fun formatPageNumber(page: Int, format: String): String = when (format) {
    "i, ii, iii" -> toRoman(page).lowercase()
    "A, B, C" -> ('A' + ((page - 1) % 26)).toString()
    "১, ২, ৩" -> page.toString().map { ch -> if (ch in '0'..'9') "০১২৩৪৫৬৭৮৯"[ch - '0'] else ch }.joinToString("")
    else -> page.toString()
}

private fun toRoman(num: Int): String {
    val values = intArrayOf(1000, 900, 500, 400, 100, 90, 50, 40, 10, 9, 5, 4, 1)
    val symbols = arrayOf("M", "CM", "D", "CD", "C", "XC", "L", "XL", "X", "IX", "V", "IV", "I")
    var n = num.coerceAtLeast(1)
    val sb = StringBuilder()
    for (i in values.indices) {
        while (n >= values[i]) {
            n -= values[i]
            sb.append(symbols[i])
        }
    }
    return sb.toString()
}
