package com.example.deskoffice.engine.formats

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.graphics.*
import android.graphics.pdf.PdfDocument
import android.os.Bundle
import android.os.CancellationSignal
import android.os.ParcelFileDescriptor
import android.print.PageRange
import android.print.PrintAttributes
import android.print.PrintDocumentAdapter
import android.print.PrintDocumentInfo
import android.print.PrintManager
import android.text.Layout
import android.text.SpannableStringBuilder
import android.text.Spanned
import android.text.StaticLayout
import android.text.TextPaint
import android.text.style.BackgroundColorSpan
import android.text.style.MetricAffectingSpan
import com.example.deskoffice.engine.fonts.FontManager
import com.example.deskoffice.engine.fonts.OfficeFontDescriptor
import com.example.deskoffice.engine.math.MathEquationEngine
import com.example.deskoffice.model.*
import com.tom_roush.pdfbox.pdmodel.PDDocument
import com.tom_roush.pdfbox.pdmodel.PDPage
import com.tom_roush.pdfbox.pdmodel.PDPageContentStream
import com.tom_roush.pdfbox.pdmodel.common.PDRectangle
import com.tom_roush.pdfbox.pdmodel.encryption.AccessPermission
import com.tom_roush.pdfbox.pdmodel.encryption.StandardProtectionPolicy
import com.tom_roush.pdfbox.pdmodel.font.PDType1Font
import com.tom_roush.pdfbox.pdmodel.graphics.image.LosslessFactory
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.FileOutputStream
import java.io.OutputStream
import kotlin.math.max

/**
 * Renders OfficeDocuments into multi-page vector PDFs (with HarfBuzz Bengali shaping,
 * custom font Typefaces, equations, tables, images, shapes, watermarks, headers/footers,
 * and optional PDF encryption) and provides native Android PrintManager integration.
 */
class DocumentPdfExporter(
    private val context: Context,
    private val fontManager: FontManager
) {

    fun exportToPdf(
        doc: OfficeDocument,
        outputStream: OutputStream,
        customFonts: List<OfficeFontDescriptor>,
        password: String? = null,
        grayscale: Boolean = false
    ) {
        val androidPdfResult = runCatching {
            val pdfDoc = buildAndroidPdfDocument(doc, customFonts, grayscale)
            try {
                if (password.isNullOrBlank()) {
                    pdfDoc.writeTo(outputStream)
                } else {
                    val buffer = ByteArrayOutputStream()
                    pdfDoc.writeTo(buffer)
                    PDDocument.load(ByteArrayInputStream(buffer.toByteArray())).use { pdDoc ->
                        protectAndSave(pdDoc, outputStream, password)
                    }
                }
            } finally {
                runCatching { pdfDoc.close() }
            }
        }
        if (androidPdfResult.isSuccess) return

        val err = androidPdfResult.exceptionOrNull()
        if (err is IllegalStateException || err is UnsatisfiedLinkError) {
            exportWithPdfBoxFallback(doc, outputStream, customFonts, password, grayscale)
        } else if (err != null) {
            throw err
        }
    }

    private fun protectAndSave(pdDoc: PDDocument, outputStream: OutputStream, password: String) {
        val ap = AccessPermission().apply {
            setCanModify(false)
            setCanPrint(true)
        }
        val policy = StandardProtectionPolicy(password, password, ap).apply {
            encryptionKeyLength = 128
        }
        pdDoc.protect(policy)
        pdDoc.save(outputStream)
    }

    private fun exportWithPdfBoxFallback(
        doc: OfficeDocument,
        outputStream: OutputStream,
        customFonts: List<OfficeFontDescriptor>,
        password: String?,
        grayscale: Boolean
    ) {
        val sec = doc.sections.firstOrNull() ?: DocumentSection()
        val pages = paginateBlocks(doc, sec, customFonts)
        val pw = sec.effectiveWidthPt().coerceAtLeast(100f)
        val ph = sec.effectiveHeightPt().coerceAtLeast(100f)
        PDDocument().use { pdDoc ->
            pages.forEachIndexed { pageIndex, pageItems ->
                val pdPage = PDPage(PDRectangle(pw, ph))
                pdDoc.addPage(pdPage)
                val bitmapRendered = runCatching {
                    val bmp = Bitmap.createBitmap(pw.toInt(), ph.toInt(), Bitmap.Config.ARGB_8888)
                    val canvas = Canvas(bmp)
                    drawPage(canvas, doc, sec, pageItems, pageIndex + 1, pages.size, customFonts, grayscale)
                    val pdImage = LosslessFactory.createFromImage(pdDoc, bmp)
                    PDPageContentStream(pdDoc, pdPage).use { cs ->
                        cs.drawImage(pdImage, 0f, 0f, pw, ph)
                    }
                    bmp.recycle()
                }.isSuccess
                if (!bitmapRendered) {
                    PDPageContentStream(pdDoc, pdPage).use { cs ->
                        cs.beginText()
                        cs.setFont(PDType1Font.HELVETICA, 12f)
                        cs.newLineAtOffset(sec.margins.leftPt, ph - sec.margins.topPt)
                        var linesDrawn = 0
                        pageItems.filterIsInstance<ParagraphBlock>().forEach { p ->
                            val safeLine = p.plainText().replace(Regex("[^\\x20-\\x7E]"), " ")
                            if (safeLine.isNotEmpty()) {
                                cs.showText(safeLine.take(100))
                            }
                            cs.newLineAtOffset(0f, -16f)
                            linesDrawn++
                        }
                        if (linesDrawn == 0) {
                            cs.showText(" ")
                        }
                        cs.endText()
                    }
                }
            }
            if (password.isNullOrBlank()) {
                pdDoc.save(outputStream)
            } else {
                protectAndSave(pdDoc, outputStream, password)
            }
        }
    }

    fun exportToPageBitmaps(
        doc: OfficeDocument,
        customFonts: List<OfficeFontDescriptor>,
        scale: Float = 2f
    ): List<Bitmap> {
        val sec = doc.sections.firstOrNull() ?: DocumentSection()
        val w = (sec.effectiveWidthPt() * scale).toInt().coerceAtLeast(100)
        val h = (sec.effectiveHeightPt() * scale).toInt().coerceAtLeast(100)
        val bitmaps = mutableListOf<Bitmap>()
        val pages = paginateBlocks(doc, sec, customFonts)
        pages.forEachIndexed { pageIndex, pageItems ->
            val bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
            val canvas = Canvas(bmp)
            canvas.save()
            canvas.scale(scale, scale)
            drawPage(canvas, doc, sec, pageItems, pageIndex + 1, pages.size, customFonts, false)
            canvas.restore()
            bitmaps.add(bmp)
        }
        return bitmaps
    }

    private tailrec fun Context.findActivity(): Activity? = when (this) {
        is Activity -> this
        is ContextWrapper -> baseContext?.findActivity()
        else -> null
    }

    fun printDocument(
        hostContext: Context,
        doc: OfficeDocument,
        customFonts: List<OfficeFontDescriptor>,
        jobName: String = doc.title
    ): Boolean {
        val activity = hostContext.findActivity() ?: return false
        val printManager = activity.getSystemService(Context.PRINT_SERVICE) as? PrintManager ?: return false
        val safeJobName = jobName.ifBlank { "DeskOffice_Document" }
        val adapter = object : PrintDocumentAdapter() {
            private var pdfDoc: PdfDocument? = null

            override fun onLayout(
                oldAttributes: PrintAttributes?,
                newAttributes: PrintAttributes,
                cancellationSignal: CancellationSignal?,
                callback: LayoutResultCallback,
                extras: Bundle?
            ) {
                if (cancellationSignal?.isCanceled == true) {
                    callback.onLayoutCancelled()
                    return
                }
                val isGray = newAttributes.colorMode == PrintAttributes.COLOR_MODE_MONOCHROME
                pdfDoc?.close()
                pdfDoc = buildAndroidPdfDocument(doc, customFonts, isGray)
                val info = PrintDocumentInfo.Builder("$safeJobName.pdf")
                    .setContentType(PrintDocumentInfo.CONTENT_TYPE_DOCUMENT)
                    .setPageCount(pdfDoc?.pages?.size ?: 1)
                    .build()
                callback.onLayoutFinished(info, true)
            }

            override fun onWrite(
                pages: Array<out PageRange>,
                destination: ParcelFileDescriptor,
                cancellationSignal: CancellationSignal?,
                callback: WriteResultCallback
            ) {
                if (cancellationSignal?.isCanceled == true) {
                    callback.onWriteCancelled()
                    return
                }
                try {
                    FileOutputStream(destination.fileDescriptor).use { out ->
                        pdfDoc?.writeTo(out)
                    }
                    callback.onWriteFinished(arrayOf(PageRange.ALL_PAGES))
                } catch (e: Exception) {
                    callback.onWriteFailed(e.message)
                }
            }

            override fun onFinish() {
                pdfDoc?.close()
                pdfDoc = null
            }
        }
        printManager.print(safeJobName, adapter, PrintAttributes.Builder().build())
        return true
    }

    private fun buildAndroidPdfDocument(
        doc: OfficeDocument,
        customFonts: List<OfficeFontDescriptor>,
        grayscale: Boolean
    ): PdfDocument {
        val pdfDoc = PdfDocument()
        val sec = doc.sections.firstOrNull() ?: DocumentSection()
        val pages = paginateBlocks(doc, sec, customFonts)
        val pw = sec.effectiveWidthPt().toInt()
        val ph = sec.effectiveHeightPt().toInt()

        pages.forEachIndexed { idx, pageItems ->
            val pageInfo = PdfDocument.PageInfo.Builder(pw, ph, idx + 1).create()
            val page = pdfDoc.startPage(pageInfo)
            drawPage(page.canvas, doc, sec, pageItems, idx + 1, pages.size, customFonts, grayscale)
            pdfDoc.finishPage(page)
        }
        return pdfDoc
    }

    private fun paginateBlocks(
        doc: OfficeDocument,
        sec: DocumentSection,
        customFonts: List<OfficeFontDescriptor>
    ): List<List<DocBlock>> {
        val pages = mutableListOf<MutableList<DocBlock>>()
        var current = mutableListOf<DocBlock>()
        val usableH = (sec.effectiveHeightPt() - sec.margins.topPt - sec.margins.bottomPt).coerceAtLeast(120f)
        val usableW = (sec.effectiveWidthPt() - sec.margins.leftPt - sec.margins.rightPt).coerceAtLeast(120f)
        var y = 0f

        doc.blocks.forEach { block ->
            if (block is PageBreakBlock) {
                pages.add(current)
                current = mutableListOf()
                y = 0f
                return@forEach
            }
            val estH = estimateBlockHeight(block, usableW / sec.columns, customFonts)
            if (y + estH > usableH && current.isNotEmpty()) {
                pages.add(current)
                current = mutableListOf()
                y = 0f
            }
            current.add(block)
            y += estH
        }
        if (current.isNotEmpty() || pages.isEmpty()) pages.add(current)
        return pages
    }

    private fun estimateBlockHeight(
        block: DocBlock,
        colW: Float,
        customFonts: List<OfficeFontDescriptor>
    ): Float = when (block) {
        is ParagraphBlock -> {
            val spanned = buildParagraphSpannable(block, 1, customFonts, grayscale = false)
            val firstRun = block.runs.firstOrNull() ?: TextRun()
            val tp = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
                textSize = firstRun.fontSizePt
                typeface = fontManager.resolveAndroidTypeface(firstRun.fontFamily, firstRun.bold, firstRun.italic, customFonts)
            }
            val layout = StaticLayout.Builder.obtain(spanned, 0, spanned.length, tp, colW.toInt().coerceAtLeast(40))
                .setLineSpacing(0f, block.lineSpacing)
                .build()
            layout.height + block.spaceBeforePt + block.spaceAfterPt
        }
        is TableBlock -> (block.rows.size * 34f) + 12f
        is ImageBlock -> block.heightPt + 12f
        is ShapeBlock -> block.heightPt + 12f
        is EquationBlock -> 64f
        is InkDrawingBlock -> block.heightPt + 12f
        is TocBlock -> 80f
        else -> 20f
    }

    private fun drawPage(
        canvas: Canvas,
        doc: OfficeDocument,
        sec: DocumentSection,
        blocks: List<DocBlock>,
        pageNum: Int,
        totalPages: Int,
        customFonts: List<OfficeFontDescriptor>,
        grayscale: Boolean
    ) {
        val pw = sec.effectiveWidthPt()
        val ph = sec.effectiveHeightPt()

        // Page background
        val bgPaint = Paint().apply {
            color = if (grayscale) Color.WHITE else sec.pageColorHex.toInt()
            style = Paint.Style.FILL
        }
        canvas.drawRect(0f, 0f, pw, ph, bgPaint)

        // Page border
        if (sec.pageBorder.enabled) {
            val borderPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = if (grayscale) Color.DKGRAY else sec.pageBorder.colorHex.toInt()
                style = Paint.Style.STROKE
                strokeWidth = sec.pageBorder.widthPt
            }
            canvas.drawRect(24f, 24f, pw - 24f, ph - 24f, borderPaint)
        }

        // Watermark
        if (sec.watermark.enabled && sec.watermark.text.isNotBlank()) {
            val wmPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = sec.watermark.colorHex.toInt()
                textSize = sec.watermark.fontSizePt
                textAlign = Paint.Align.CENTER
                typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            }
            canvas.save()
            canvas.rotate(sec.watermark.angleDeg, pw / 2f, ph / 2f)
            canvas.drawText(sec.watermark.text, pw / 2f, ph / 2f, wmPaint)
            canvas.restore()
        }

        // Header & Footer & Page Numbers
        val hfPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.GRAY
            textSize = 9.5f
        }
        val effectiveHeader = if (pageNum == 1 && sec.differentFirstPage) sec.firstPageHeaderText else sec.headerText
        val topPageNum = if (sec.showPageNumbers && sec.pageNumberPosition == "Top") {
            "Page ${com.example.deskoffice.ui.word.formatPageNumber(pageNum, sec.pageNumberFormat)}"
        } else ""
        val headerLine = listOf(effectiveHeader, topPageNum).filter { it.isNotBlank() }.joinToString("   •   ")
        if (headerLine.isNotBlank()) {
            canvas.drawText(headerLine, sec.margins.leftPt, sec.margins.topPt * 0.55f, hfPaint)
        }
        val effectiveFooter = if (pageNum == 1 && sec.differentFirstPage) sec.firstPageFooterText else sec.footerText
        val footerStr = buildString {
            if (effectiveFooter.isNotBlank()) append(effectiveFooter).append("   ")
            if (sec.showPageNumbers && sec.pageNumberPosition != "Top") {
                val pLbl = com.example.deskoffice.ui.word.formatPageNumber(pageNum, sec.pageNumberFormat)
                val tLbl = com.example.deskoffice.ui.word.formatPageNumber(totalPages, sec.pageNumberFormat)
                append("Page $pLbl of $tLbl")
            }
        }
        if (footerStr.isNotBlank()) {
            canvas.drawText(footerStr, sec.margins.leftPt, ph - sec.margins.bottomPt * 0.45f, hfPaint)
        }

        // Content area (with column support)
        val colCount = sec.columns.coerceIn(1, 3)
        val totalUsableW = pw - sec.margins.leftPt - sec.margins.rightPt
        val colW = (totalUsableW - (colCount - 1) * sec.columnSpacingPt) / colCount
        val maxY = ph - sec.margins.bottomPt

        if (colCount > 1 && sec.columnDivider) {
            val divPaint = Paint().apply { color = Color.LTGRAY; strokeWidth = 0.8f }
            for (c in 1 until colCount) {
                val dx = sec.margins.leftPt + c * colW + (c - 0.5f) * sec.columnSpacingPt
                canvas.drawLine(dx, sec.margins.topPt, dx, maxY, divPaint)
            }
        }

        var currentCol = 0
        var curX = sec.margins.leftPt
        var curY = sec.margins.topPt

        blocks.forEach { block ->
            if (block is ColumnBreakBlock && currentCol < colCount - 1) {
                currentCol++
                curX = sec.margins.leftPt + currentCol * (colW + sec.columnSpacingPt)
                curY = sec.margins.topPt
                return@forEach
            }
            val h = drawBlock(canvas, doc, block, curX, curY, colW, customFonts, grayscale)
            curY += h
            if (curY > maxY - 20f && currentCol < colCount - 1) {
                currentCol++
                curX = sec.margins.leftPt + currentCol * (colW + sec.columnSpacingPt)
                curY = sec.margins.topPt
            }
        }
    }

    private fun drawBlock(
        canvas: Canvas,
        doc: OfficeDocument,
        block: DocBlock,
        x: Float,
        y: Float,
        colW: Float,
        customFonts: List<OfficeFontDescriptor>,
        grayscale: Boolean
    ): Float = when (block) {
        is ParagraphBlock -> {
            val listOrd = com.example.deskoffice.ui.word.computeParagraphNumberInSequence(doc.blocks, block.id)
            val spanned = buildParagraphSpannable(block, listOrd, customFonts, grayscale)
            val firstRun = block.runs.firstOrNull() ?: TextRun()
            val tp = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
                textSize = firstRun.fontSizePt
                color = if (grayscale) Color.BLACK else (firstRun.colorHex ?: 0xFF1A1A1AL).toInt()
                typeface = fontManager.resolveAndroidTypeface(firstRun.fontFamily, firstRun.bold, firstRun.italic, customFonts)
            }
            val align = when (block.alignment) {
                TextAlignMode.CENTER -> Layout.Alignment.ALIGN_CENTER
                TextAlignMode.RIGHT -> Layout.Alignment.ALIGN_OPPOSITE
                TextAlignMode.JUSTIFY -> if (android.os.Build.VERSION.SDK_INT >= 26) Layout.Alignment.ALIGN_NORMAL else Layout.Alignment.ALIGN_NORMAL
                else -> Layout.Alignment.ALIGN_NORMAL
            }
            val indent = block.leftIndentPt + (block.listLevel * 14f)
            val availW = (colW - indent - block.rightIndentPt).toInt().coerceAtLeast(40)
            val layout = StaticLayout.Builder.obtain(spanned, 0, spanned.length, tp, availW)
                .setAlignment(align)
                .setLineSpacing(0f, block.lineSpacing)
                .apply {
                    if (block.alignment == TextAlignMode.JUSTIFY && android.os.Build.VERSION.SDK_INT >= 26) {
                        setJustificationMode(Layout.JUSTIFICATION_MODE_INTER_WORD)
                    }
                }
                .build()
            val topY = y + block.spaceBeforePt
            val boxRect = RectF(x + indent - 2f, topY - 2f, x + indent + availW + 2f, topY + layout.height + 2f)
            if (!grayscale && block.shadingColorHex != null) {
                canvas.drawRect(boxRect, Paint().apply { color = block.shadingColorHex.toInt() })
            }
            val b = block.borders
            if (b.top || b.bottom || b.left || b.right) {
                val bp = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    color = if (grayscale) Color.DKGRAY else b.colorHex.toInt()
                    strokeWidth = b.widthPt
                }
                if (b.top) canvas.drawLine(boxRect.left, boxRect.top, boxRect.right, boxRect.top, bp)
                if (b.bottom) canvas.drawLine(boxRect.left, boxRect.bottom, boxRect.right, boxRect.bottom, bp)
                if (b.left) canvas.drawLine(boxRect.left, boxRect.top, boxRect.left, boxRect.bottom, bp)
                if (b.right) canvas.drawLine(boxRect.right, boxRect.top, boxRect.right, boxRect.bottom, bp)
            }
            canvas.save()
            canvas.translate(x + indent, topY)
            layout.draw(canvas)
            canvas.restore()
            layout.height + block.spaceBeforePt + block.spaceAfterPt
        }
        is TableBlock -> {
            val rowH = 30f
            val colCount = block.rows.firstOrNull()?.cells?.size?.coerceAtLeast(1) ?: 1
            val cellW = colW / colCount
            val strokePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.GRAY
                style = Paint.Style.STROKE
                strokeWidth = 0.8f
            }
            val textPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.BLACK
                textSize = 10.5f
            }
            block.rows.forEachIndexed { rIdx, row ->
                val ry = y + rIdx * rowH
                row.cells.forEachIndexed { cIdx, cell ->
                    if (!cell.isMergedPlaceholder) {
                        val cx = x + cIdx * cellW
                        val spanW = cellW * cell.colSpan
                        cell.backgroundColorHex?.let { bg ->
                            if (!grayscale) {
                                canvas.drawRect(cx, ry, cx + spanW, ry + rowH, Paint().apply { color = bg.toInt() })
                            }
                        }
                        canvas.drawRect(cx, ry, cx + spanW, ry + rowH, strokePaint)
                        textPaint.typeface = fontManager.resolveAndroidTypeface(cell.fontFamily, cell.bold, cell.italic, customFonts)
                        canvas.drawText(cell.text.take(40), cx + 4f, ry + rowH * 0.65f, textPaint)
                    }
                }
            }
            (block.rows.size * rowH) + 10f
        }
        is ImageBlock -> {
            val bmp = BitmapFactory.decodeFile(block.imagePath)
            if (bmp != null) {
                val drawW = minOf(block.widthPt, colW)
                val drawH = block.heightPt * (drawW / block.widthPt.coerceAtLeast(1f))
                val dest = RectF(x, y, x + drawW, y + drawH)
                val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    alpha = (block.alpha * 255).toInt().coerceIn(0, 255)
                }
                canvas.save()
                canvas.rotate(block.rotationDeg, dest.centerX(), dest.centerY())
                canvas.drawBitmap(bmp, null, dest, paint)
                canvas.restore()
                bmp.recycle()
                drawH + 10f
            } else 20f
        }
        is EquationBlock -> {
            val node = MathEquationEngine.parse(block.latex)
            val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = if (grayscale) Color.BLACK else block.colorHex.toInt()
                textSize = block.fontSizePt
            }
            val m = MathEquationEngine.measure(node, block.fontSizePt, paint)
            val eqX = x + max(0f, (colW - m.width) / 2f)
            MathEquationEngine.draw(canvas, node, eqX, y + m.ascent + 8f, block.fontSizePt, paint)
            m.height + 20f
        }
        is ShapeBlock -> {
            val drawW = minOf(block.widthPt, colW)
            val fillP = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = if (grayscale) Color.LTGRAY else block.fillColorHex.toInt()
                style = Paint.Style.FILL
            }
            val strokeP = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = if (grayscale) Color.BLACK else block.strokeColorHex.toInt()
                style = Paint.Style.STROKE
                strokeWidth = block.strokeWidthPt
            }
            val rect = RectF(x, y, x + drawW, y + block.heightPt)
            when (block.shapeType) {
                ShapeType.LINE -> {
                    canvas.drawLine(rect.left, rect.centerY(), rect.right, rect.centerY(), strokeP)
                }
                ShapeType.OVAL -> {
                    canvas.drawOval(rect, fillP)
                    canvas.drawOval(rect, strokeP)
                }
                ShapeType.CHART_BAR -> {
                    canvas.drawRoundRect(rect, 6f, 6f, fillP)
                    canvas.drawRoundRect(rect, 6f, 6f, strokeP)
                    val data = block.chartData.ifEmpty { listOf("A" to 40f, "B" to 70f) }
                    val maxV = max(1f, data.maxOf { it.second })
                    val barP = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = if (grayscale) Color.DKGRAY else 0xFF185ABD.toInt() }
                    val slotW = (drawW - 24f) / data.size
                    data.forEachIndexed { i, (_, v) ->
                        val bh = (v / maxV) * (block.heightPt - 34f)
                        val bx = rect.left + 12f + i * slotW + slotW * 0.2f
                        canvas.drawRect(bx, rect.bottom - 14f - bh, bx + slotW * 0.6f, rect.bottom - 14f, barP)
                    }
                }
                ShapeType.CHART_PIE -> {
                    canvas.drawRoundRect(rect, 6f, 6f, fillP)
                    canvas.drawRoundRect(rect, 6f, 6f, strokeP)
                    val data = block.chartData.ifEmpty { listOf("A" to 40f, "B" to 60f) }
                    val total = max(1f, data.sumOf { it.second.toDouble() }.toFloat())
                    val pieR = minOf(drawW, block.heightPt) * 0.36f
                    val pieOval = RectF(rect.centerX() - pieR, rect.centerY() - pieR, rect.centerX() + pieR, rect.centerY() + pieR)
                    val cols = intArrayOf(0xFF185ABD.toInt(), 0xFF107C10.toInt(), 0xFFD83B01.toInt(), 0xFF5C2D91.toInt())
                    var ang = -90f
                    data.forEachIndexed { i, (_, v) ->
                        val sw = (v / total) * 360f
                        canvas.drawArc(pieOval, ang, sw, true, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = if (grayscale) Color.GRAY else cols[i % cols.size] })
                        ang += sw
                    }
                }
                else -> {
                    canvas.drawRoundRect(rect, 8f, 8f, fillP)
                    canvas.drawRoundRect(rect, 8f, 8f, strokeP)
                }
            }
            if (block.text.isNotBlank() && block.shapeType != ShapeType.LINE && block.shapeType != ShapeType.CHART_PIE && block.shapeType != ShapeType.CHART_BAR) {
                val tp = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    color = Color.BLACK
                    textSize = if (block.shapeType == ShapeType.WORD_ART) 15f else 11f
                    textAlign = Paint.Align.CENTER
                }
                canvas.drawText(block.text.take(45), rect.centerX(), rect.centerY() + 4f, tp)
            }
            block.heightPt + 10f
        }
        is InkDrawingBlock -> {
            block.strokes.forEach { st ->
                val p = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    color = if (grayscale) Color.BLACK else st.colorHex.toInt()
                    strokeWidth = st.strokeWidth
                    style = Paint.Style.STROKE
                    strokeCap = Paint.Cap.ROUND
                    strokeJoin = Paint.Join.ROUND
                    if (st.isHighlighter) alpha = 95
                }
                val path = Path()
                st.points.forEachIndexed { idx, pt ->
                    if (idx == 0) path.moveTo(x + pt.x, y + pt.y) else path.lineTo(x + pt.x, y + pt.y)
                }
                canvas.drawPath(path, p)
            }
            block.heightPt + 10f
        }
        is TocBlock -> {
            val tp = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.BLACK
                textSize = 13f
                typeface = Typeface.DEFAULT_BOLD
            }
            canvas.drawText(block.title, x, y + 16f, tp)
            var cy = y + 34f
            tp.textSize = 10.5f
            tp.typeface = Typeface.DEFAULT
            doc.blocks.filterIsInstance<ParagraphBlock>().filter { it.styleName.startsWith("Heading") }.take(6).forEach { h ->
                canvas.drawText("• ${h.plainText()}", x + 8f, cy, tp)
                cy += 15f
            }
            (cy - y) + 8f
        }
        else -> 12f
    }

    private fun buildParagraphSpannable(
        p: ParagraphBlock,
        listOrderNumber: Int,
        customFonts: List<OfficeFontDescriptor>,
        grayscale: Boolean
    ): SpannableStringBuilder {
        val sb = SpannableStringBuilder()
        val prefix = when (p.listType) {
            ListType.BULLET -> "${p.bulletSymbol} "
            ListType.NUMBERED -> "${com.example.deskoffice.ui.word.formatListNumber(listOrderNumber, p.numberingStyle)}. "
            ListType.MULTILEVEL -> {
                val markers = listOf("1.", "a.", "i.", "•", "◦")
                "${markers.getOrElse(p.listLevel) { "•" }} "
            }
            ListType.NONE -> ""
        }
        val visibleRuns = p.runs.filter { !it.isTrackedDeletion && !it.hidden }
        if (prefix.isNotEmpty()) {
            val firstStyle = visibleRuns.firstOrNull() ?: TextRun()
            val start = sb.length
            sb.append(prefix)
            sb.setSpan(RunSpan(firstStyle, customFonts, grayscale, fontManager), start, sb.length, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
        }
        visibleRuns.forEach { r ->
            if (r.text.isEmpty()) return@forEach
            if (r.smallCaps && !r.allCaps) {
                r.text.forEach { ch ->
                    val start = sb.length
                    val isLower = ch.isLowerCase()
                    sb.append(if (isLower) ch.uppercaseChar() else ch)
                    val charRun = if (isLower) r.copy(fontSizePt = r.fontSizePt * 0.8f) else r
                    sb.setSpan(RunSpan(charRun, customFonts, grayscale, fontManager), start, sb.length, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
                }
            } else {
                val displayText = if (r.allCaps) r.text.uppercase() else r.text
                val start = sb.length
                sb.append(displayText)
                val end = sb.length
                sb.setSpan(RunSpan(r, customFonts, grayscale, fontManager), start, end, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
                if (!grayscale && r.highlightHex != null) {
                    sb.setSpan(BackgroundColorSpan(r.highlightHex.toInt()), start, end, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
                }
            }
        }
        if (sb.isEmpty()) {
            val base = visibleRuns.firstOrNull() ?: TextRun()
            sb.append(" ")
            sb.setSpan(RunSpan(base, customFonts, grayscale, fontManager), 0, 1, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
        }
        return sb
    }

    private class RunSpan(
        private val run: TextRun,
        private val customFonts: List<OfficeFontDescriptor>,
        private val grayscale: Boolean,
        private val fontManager: FontManager
    ) : MetricAffectingSpan() {
        override fun updateMeasureState(tp: TextPaint) {
            applyFontAndMetrics(tp)
        }

        override fun updateDrawState(tp: TextPaint) {
            applyFontAndMetrics(tp)
            tp.color = when {
                grayscale -> Color.BLACK
                run.isTrackedInsertion -> 0xFF107C10.toInt()
                run.hyperlinkUrl != null -> 0xFF0563C1.toInt()
                else -> (run.colorHex ?: 0xFF1A1A1AL).toInt()
            }
            tp.isUnderlineText = run.hasAnyUnderline() || run.hyperlinkUrl != null
            tp.isStrikeThruText = run.strikethrough || run.doubleStrikethrough
            when (run.textEffect) {
                TextEffect.SHADOW -> tp.setShadowLayer(3f, 2f, 2f, (run.textEffectColorHex ?: 0x66000000L).toInt())
                TextEffect.GLOW -> tp.setShadowLayer(8f, 0f, 0f, (run.textEffectColorHex ?: 0x882B7CD3L).toInt())
                TextEffect.OUTLINE -> tp.setShadowLayer(1f, 1f, 1f, (run.textEffectColorHex ?: 0xFF185ABDL).toInt())
                TextEffect.REFLECTION -> tp.setShadowLayer(2f, 0f, 5f, 0x44444444)
                TextEffect.NONE -> tp.clearShadowLayer()
            }
        }

        private fun applyFontAndMetrics(tp: TextPaint) {
            tp.typeface = fontManager.resolveAndroidTypeface(run.fontFamily, run.bold, run.italic, customFonts)
            val scaledSize = if (run.superscript || run.subscript) run.fontSizePt * 0.68f else run.fontSizePt
            tp.textSize = scaledSize
            if (run.textScalePercent != 100) {
                tp.textScaleX = (run.textScalePercent / 100f).coerceIn(0.2f, 6f)
            }
            val effSpacingEm = run.effectiveSpacingEm()
            if (effSpacingEm != 0f) {
                tp.letterSpacing = effSpacingEm
            }
            tp.fontFeatureSettings = run.buildOpenTypeFeatureSettings()
            if (run.superscript) {
                tp.baselineShift -= (run.fontSizePt * 0.35f).toInt()
            } else if (run.subscript) {
                tp.baselineShift += (run.fontSizePt * 0.25f).toInt()
            }
            val effPosPt = run.effectivePositionPt()
            if (effPosPt != 0f) {
                tp.baselineShift -= effPosPt.toInt()
            }
        }
    }
}
