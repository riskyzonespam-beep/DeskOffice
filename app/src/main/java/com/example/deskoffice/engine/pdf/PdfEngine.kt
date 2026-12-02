package com.example.deskoffice.engine.pdf

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.RectF
import android.graphics.pdf.PdfRenderer
import android.os.ParcelFileDescriptor
import com.example.deskoffice.engine.fonts.FontManager
import com.example.deskoffice.engine.fonts.OfficeFontDescriptor
import com.example.deskoffice.engine.formats.DocxCodec
import com.example.deskoffice.engine.formats.TextFormatCodecs
import com.example.deskoffice.engine.ocr.OcrPageResult
import com.example.deskoffice.model.*
import com.tom_roush.pdfbox.contentstream.operator.Operator
import com.tom_roush.pdfbox.cos.COSArray
import com.tom_roush.pdfbox.cos.COSName
import com.tom_roush.pdfbox.cos.COSString
import com.tom_roush.pdfbox.multipdf.PDFMergerUtility
import com.tom_roush.pdfbox.pdfparser.PDFStreamParser
import com.tom_roush.pdfbox.pdfwriter.ContentStreamWriter
import com.tom_roush.pdfbox.pdmodel.PDDocument
import com.tom_roush.pdfbox.pdmodel.PDPage
import com.tom_roush.pdfbox.pdmodel.PDPageContentStream
import com.tom_roush.pdfbox.pdmodel.common.PDRectangle
import com.tom_roush.pdfbox.pdmodel.encryption.AccessPermission
import com.tom_roush.pdfbox.pdmodel.encryption.StandardProtectionPolicy
import com.tom_roush.pdfbox.pdmodel.font.PDType0Font
import com.tom_roush.pdfbox.pdmodel.font.PDType1Font
import com.tom_roush.pdfbox.pdmodel.graphics.image.LosslessFactory
import com.tom_roush.pdfbox.pdmodel.graphics.image.PDImageXObject
import com.tom_roush.pdfbox.pdmodel.graphics.state.PDExtendedGraphicsState
import com.tom_roush.pdfbox.pdmodel.graphics.state.RenderingMode
import com.tom_roush.pdfbox.pdmodel.interactive.annotation.PDAnnotationText
import com.tom_roush.pdfbox.pdmodel.interactive.annotation.PDAnnotationTextMarkup
import com.tom_roush.pdfbox.text.PDFTextStripper
import com.tom_roush.pdfbox.text.TextPosition
import com.tom_roush.pdfbox.util.Matrix
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.FileOutputStream
import java.security.MessageDigest
import java.util.UUID

data class PdfTextSpan(
    val id: String = UUID.randomUUID().toString(),
    val pageIndex: Int,
    val text: String,
    val xPt: Float,
    val yPt: Float, // Top-down page coordinate
    val widthPt: Float,
    val heightPt: Float,
    val fontSizePt: Float,
    val fontName: String
)

data class PdfImageItem(
    val id: String = UUID.randomUUID().toString(),
    val name: String,
    val pageIndex: Int,
    val widthPx: Int,
    val heightPx: Int
)

data class PdfBookmarkNode(
    val title: String,
    val pageIndex: Int
)

data class PdfProperties(
    val title: String,
    val author: String,
    val subject: String,
    val creator: String,
    val pageCount: Int,
    val isEncrypted: Boolean,
    val digitalSignatureSeal: String?,
    val fileSizeBytes: Long
)

data class PdfSearchMatch(
    val pageIndex: Int,
    val snippet: String,
    val span: PdfTextSpan
)

/**
 * Adobe Acrobat Pro-inspired Offline PDF Engine powered by PDFBox-Android + Android PdfRenderer.
 * Supports reading, searching, object-level text editing, image editing, annotations,
 * handwritten/digital signatures, page management, encryption, OCR searchable PDF, and format conversions.
 */
class PdfEngine(
    private val context: Context,
    private val fontManager: FontManager
) {

    suspend fun getPageCount(pdfFile: File, password: String? = null): Int = withContext(Dispatchers.IO) {
        loadPdDocument(pdfFile, password).use { it.numberOfPages }
    }

    suspend fun renderPageBitmap(pdfFile: File, pageIndex: Int, scale: Float = 2f, password: String? = null): Bitmap? =
        withContext(Dispatchers.IO) {
            val direct = runCatching { renderFileDirect(pdfFile, pageIndex, scale) }.getOrNull()
            if (direct != null) return@withContext direct

            // Fallback for encrypted PDFs: decrypt temporarily via PDFBox and render
            val tempDecrypted = File(context.cacheDir, "render_dec_${System.nanoTime()}.pdf")
            try {
                loadPdDocument(pdfFile, password).use { doc ->
                    doc.isAllSecurityToBeRemoved = true
                    doc.save(tempDecrypted)
                }
                renderFileDirect(tempDecrypted, pageIndex, scale)
            } catch (_: Throwable) {
                null
            } finally {
                tempDecrypted.delete()
            }
        }

    private fun renderFileDirect(file: File, pageIndex: Int, scale: Float): Bitmap? {
        ParcelFileDescriptor.open(file, ParcelFileDescriptor.MODE_READ_ONLY).use { pfd ->
            PdfRenderer(pfd).use { renderer ->
                if (pageIndex !in 0 until renderer.pageCount) return null
                renderer.openPage(pageIndex).use { page ->
                    val w = (page.width * scale).toInt().coerceIn(200, 2400)
                    val h = (page.height * scale).toInt().coerceIn(200, 3200)
                    val bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
                    bmp.eraseColor(android.graphics.Color.WHITE)
                    page.render(bmp, null, null, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY)
                    return bmp
                }
            }
        }
    }

    suspend fun getPageDimensionsPt(pdfFile: File, pageIndex: Int, password: String? = null): Pair<Float, Float> =
        withContext(Dispatchers.IO) {
            loadPdDocument(pdfFile, password).use { doc ->
                val box = doc.getPage(pageIndex.coerceIn(0, doc.numberOfPages - 1)).cropBox
                box.width to box.height
            }
        }

    suspend fun extractProperties(pdfFile: File, password: String? = null): PdfProperties =
        withContext(Dispatchers.IO) {
            loadPdDocument(pdfFile, password).use { doc ->
                val info = doc.documentInformation
                PdfProperties(
                    title = info.title ?: pdfFile.nameWithoutExtension,
                    author = info.author ?: "Unknown",
                    subject = info.subject ?: "",
                    creator = info.creator ?: "DeskOffice",
                    pageCount = doc.numberOfPages,
                    isEncrypted = doc.isEncrypted,
                    digitalSignatureSeal = info.getCustomMetadataValue("DeskOfficeSignatureSHA256"),
                    fileSizeBytes = pdfFile.length()
                )
            }
        }

    suspend fun extractBookmarks(pdfFile: File, password: String? = null): List<PdfBookmarkNode> =
        withContext(Dispatchers.IO) {
            loadPdDocument(pdfFile, password).use { doc ->
                val outline = doc.documentCatalog.documentOutline ?: return@withContext emptyList()
                val list = mutableListOf<PdfBookmarkNode>()
                var item = outline.firstChild
                while (item != null) {
                    val page = runCatching { item.findDestinationPage(doc) }.getOrNull()
                    val idx = if (page != null) doc.pages.indexOf(page).coerceAtLeast(0) else 0
                    list.add(PdfBookmarkNode(item.title ?: "Bookmark", idx))
                    item = item.nextSibling
                }
                list
            }
        }

    suspend fun extractPageTextSpans(pdfFile: File, pageIndex: Int, password: String? = null): List<PdfTextSpan> =
        withContext(Dispatchers.IO) {
            loadPdDocument(pdfFile, password).use { doc ->
                if (pageIndex !in 0 until doc.numberOfPages) return@withContext emptyList()
                val spans = mutableListOf<PdfTextSpan>()
                val stripper = object : PDFTextStripper() {
                    override fun writeString(text: String, textPositions: MutableList<TextPosition>) {
                        if (text.isBlank() || textPositions.isEmpty()) return
                        val first = textPositions.first()
                        val minX = textPositions.minOf { it.xDirAdj }
                        val maxX = textPositions.maxOf { it.xDirAdj + it.widthDirAdj }
                        val minY = textPositions.minOf { it.yDirAdj - it.heightDir }
                        val maxY = textPositions.maxOf { it.yDirAdj }
                        spans.add(
                            PdfTextSpan(
                                pageIndex = pageIndex,
                                text = text,
                                xPt = minX,
                                yPt = minY.coerceAtLeast(0f),
                                widthPt = (maxX - minX).coerceAtLeast(10f),
                                heightPt = (maxY - minY).coerceAtLeast(10f),
                                fontSizePt = first.fontSizeInPt.coerceIn(6f, 72f),
                                fontName = first.font?.name ?: "Helvetica"
                            )
                        )
                    }
                }
                stripper.startPage = pageIndex + 1
                stripper.endPage = pageIndex + 1
                stripper.getText(doc)
                spans
            }
        }

    suspend fun extractAllText(pdfFile: File, password: String? = null): String =
        withContext(Dispatchers.IO) {
            loadPdDocument(pdfFile, password).use { doc ->
                PDFTextStripper().getText(doc)
            }
        }

    suspend fun searchText(pdfFile: File, query: String, password: String? = null): List<PdfSearchMatch> =
        withContext(Dispatchers.IO) {
            if (query.isBlank()) return@withContext emptyList()
            val matches = mutableListOf<PdfSearchMatch>()
            val count = getPageCount(pdfFile, password)
            for (p in 0 until count) {
                val spans = extractPageTextSpans(pdfFile, p, password)
                spans.filter { it.text.contains(query, ignoreCase = true) }.forEach { sp ->
                    matches.add(PdfSearchMatch(p, sp.text.trim(), sp))
                }
            }
            matches
        }

    /**
     * Genuine PDF text object editing:
     * 1. Parses the page's PDF content stream operators (Tj / TJ).
     * 2. Removes or replaces matching literal text operators directly in the stream.
     * 3. Writes the updated text at exact coordinates using an embedded PDType0Font (supporting Bengali & English).
     */
    suspend fun editOrDeleteTextSpan(
        pdfFile: File,
        pageIndex: Int,
        originalSpan: PdfTextSpan,
        newText: String?, // null = delete text object
        fontName: String,
        fontSizePt: Float,
        colorHex: Long,
        newXPt: Float = originalSpan.xPt,
        newYPt: Float = originalSpan.yPt,
        rotationDeg: Float = 0f,
        customFonts: List<OfficeFontDescriptor>,
        password: String? = null
    ) = withContext(Dispatchers.IO) {
        loadPdDocument(pdfFile, password).use { doc ->
            val page = doc.getPage(pageIndex)
            val pageHeight = page.cropBox.height
            val targetTrim = originalSpan.text.trim()

            // Parse & rewrite existing content stream tokens
            val parser = PDFStreamParser(page)
            parser.parse()
            val tokens = parser.tokens
            val updatedTokens = mutableListOf<Any>()
            var removedDirectly = false

            var i = 0
            while (i < tokens.size) {
                val tok = tokens[i]
                if (tok is Operator && (tok.name == "Tj" || tok.name == "TJ") && i > 0) {
                    val arg = tokens[i - 1]
                    val extracted = extractOperatorString(arg)
                    if (!removedDirectly && targetTrim.isNotEmpty() &&
                        (extracted.contains(targetTrim, ignoreCase = true) || targetTrim.contains(extracted.trim(), ignoreCase = true)) &&
                        extracted.trim().length >= 2
                    ) {
                        // Pop the string/array operand just added to updatedTokens
                        if (updatedTokens.isNotEmpty()) updatedTokens.removeAt(updatedTokens.lastIndex)
                        removedDirectly = true
                        i++
                        continue
                    }
                }
                updatedTokens.add(tok)
                i++
            }

            if (removedDirectly) {
                val newStream = com.tom_roush.pdfbox.pdmodel.common.PDStream(doc)
                newStream.createOutputStream().use { out ->
                    ContentStreamWriter(out).writeTokens(updatedTokens)
                }
                page.setContents(newStream)
            }

            // Write new styled text object (or clear bbox if stream used custom glyph mapping)
            PDPageContentStream(doc, page, PDPageContentStream.AppendMode.APPEND, true, true).use { cs ->
                if (!removedDirectly) {
                    // Fallback clear only if glyph-mapped subset prevented literal token match
                    cs.setNonStrokingColor(255, 255, 255)
                    val pdfY = pageHeight - originalSpan.yPt - originalSpan.heightPt
                    cs.addRect(originalSpan.xPt - 1f, pdfY - 2f, originalSpan.widthPt + 4f, originalSpan.heightPt + 4f)
                    cs.fill()
                }
                if (!newText.isNullOrEmpty()) {
                    val fontFile = fontManager.openFontStreamForPdfEmbedding(fontName, customFonts)
                    val pdFont = if (fontFile != null) PDType0Font.load(doc, fontFile) else PDType1Font.HELVETICA
                    val r = ((colorHex shr 16) and 0xFF).toInt()
                    val g = ((colorHex shr 8) and 0xFF).toInt()
                    val b = (colorHex and 0xFF).toInt()
                    cs.beginText()
                    cs.setFont(pdFont, fontSizePt)
                    cs.setNonStrokingColor(r, g, b)
                    val baselinePdfY = pageHeight - newYPt - fontSizePt
                    val rad = Math.toRadians(rotationDeg.toDouble())
                    val matrix = Matrix.getRotateInstance(rad, newXPt, baselinePdfY)
                    cs.setTextMatrix(matrix)
                    cs.showText(newText)
                    cs.endText()
                }
            }
            doc.save(pdfFile)
        }
    }

    private fun extractOperatorString(token: Any): String = when (token) {
        is COSString -> token.string
        is COSArray -> buildString {
            for (el in token) {
                if (el is COSString) append(el.string)
            }
        }
        else -> ""
    }

    suspend fun addTextBox(
        pdfFile: File,
        pageIndex: Int,
        text: String,
        xPt: Float,
        yPt: Float,
        fontName: String,
        fontSizePt: Float,
        colorHex: Long,
        rotationDeg: Float = 0f,
        customFonts: List<OfficeFontDescriptor>,
        password: String? = null
    ) = withContext(Dispatchers.IO) {
        loadPdDocument(pdfFile, password).use { doc ->
            val page = doc.getPage(pageIndex)
            val pageHeight = page.cropBox.height
            val fontFile = fontManager.openFontStreamForPdfEmbedding(fontName, customFonts)
            val pdFont = if (fontFile != null) PDType0Font.load(doc, fontFile) else PDType1Font.HELVETICA
            val r = ((colorHex shr 16) and 0xFF).toInt()
            val g = ((colorHex shr 8) and 0xFF).toInt()
            val b = (colorHex and 0xFF).toInt()

            PDPageContentStream(doc, page, PDPageContentStream.AppendMode.APPEND, true, true).use { cs ->
                val lines = text.split("\n")
                lines.forEachIndexed { idx, line ->
                    cs.beginText()
                    cs.setFont(pdFont, fontSizePt)
                    cs.setNonStrokingColor(r, g, b)
                    val baselineY = pageHeight - yPt - fontSizePt - (idx * fontSizePt * 1.25f)
                    val matrix = Matrix.getRotateInstance(Math.toRadians(rotationDeg.toDouble()), xPt, baselineY)
                    cs.setTextMatrix(matrix)
                    cs.showText(line)
                    cs.endText()
                }
            }
            doc.save(pdfFile)
        }
    }

    suspend fun listPageImages(pdfFile: File, pageIndex: Int, password: String? = null): List<PdfImageItem> =
        withContext(Dispatchers.IO) {
            loadPdDocument(pdfFile, password).use { doc ->
                val page = doc.getPage(pageIndex)
                val res = page.resources ?: return@withContext emptyList()
                val items = mutableListOf<PdfImageItem>()
                res.xObjectNames.forEach { name ->
                    val xobj = runCatching { res.getXObject(name) }.getOrNull()
                    if (xobj is PDImageXObject) {
                        items.add(
                            PdfImageItem(
                                name = name.name,
                                pageIndex = pageIndex,
                                widthPx = xobj.width,
                                heightPx = xobj.height
                            )
                        )
                    }
                }
                items
            }
        }

    suspend fun insertImage(
        pdfFile: File,
        pageIndex: Int,
        imageBytes: ByteArray,
        xPt: Float,
        yPt: Float,
        widthPt: Float,
        heightPt: Float,
        alpha: Float = 1f,
        rotationDeg: Float = 0f,
        password: String? = null
    ) = withContext(Dispatchers.IO) {
        val bmp = BitmapFactory.decodeByteArray(imageBytes, 0, imageBytes.size) ?: return@withContext
        loadPdDocument(pdfFile, password).use { doc ->
            val page = doc.getPage(pageIndex)
            val pageHeight = page.cropBox.height
            val pdImage = LosslessFactory.createFromImage(doc, bmp)
            PDPageContentStream(doc, page, PDPageContentStream.AppendMode.APPEND, true, true).use { cs ->
                cs.saveGraphicsState()
                val gs = PDExtendedGraphicsState().apply { nonStrokingAlphaConstant = alpha }
                cs.setGraphicsStateParameters(gs)
                val pdfY = pageHeight - yPt - heightPt
                if (rotationDeg != 0f) {
                    val cx = xPt + widthPt / 2f
                    val cy = pdfY + heightPt / 2f
                    cs.transform(Matrix.getTranslateInstance(cx, cy))
                    cs.transform(Matrix.getRotateInstance(Math.toRadians(rotationDeg.toDouble()), 0f, 0f))
                    cs.drawImage(pdImage, -widthPt / 2f, -heightPt / 2f, widthPt, heightPt)
                } else {
                    cs.drawImage(pdImage, xPt, pdfY, widthPt, heightPt)
                }
                cs.restoreGraphicsState()
            }
            doc.save(pdfFile)
        }
        bmp.recycle()
    }

    suspend fun deleteImageByName(pdfFile: File, pageIndex: Int, xObjectName: String, password: String? = null) =
        withContext(Dispatchers.IO) {
            loadPdDocument(pdfFile, password).use { doc ->
                val page = doc.getPage(pageIndex)
                val parser = PDFStreamParser(page)
                parser.parse()
                val tokens = parser.tokens
                val updated = mutableListOf<Any>()
                var i = 0
                while (i < tokens.size) {
                    val t = tokens[i]
                    if (t is Operator && t.name == "Do" && i > 0) {
                        val prev = tokens[i - 1]
                        if (prev is COSName && prev.name == xObjectName) {
                            if (updated.isNotEmpty()) updated.removeAt(updated.lastIndex)
                            i++
                            continue
                        }
                    }
                    updated.add(t)
                    i++
                }
                val newStream = com.tom_roush.pdfbox.pdmodel.common.PDStream(doc)
                newStream.createOutputStream().use { ContentStreamWriter(it).writeTokens(updated) }
                page.setContents(newStream)
                doc.save(pdfFile)
            }
        }

    suspend fun addMarkupAnnotation(
        pdfFile: File,
        pageIndex: Int,
        rectTopDown: RectF,
        subType: String, // Highlight, Underline, StrikeOut
        colorHex: Long,
        password: String? = null
    ) = withContext(Dispatchers.IO) {
        loadPdDocument(pdfFile, password).use { doc ->
            val page = doc.getPage(pageIndex)
            val ph = page.cropBox.height
            val pdfRect = PDRectangle(
                rectTopDown.left,
                ph - rectTopDown.bottom,
                rectTopDown.width(),
                rectTopDown.height()
            )
            val markup = PDAnnotationTextMarkup(subType).apply {
                rectangle = pdfRect
                quadPoints = floatArrayOf(
                    pdfRect.lowerLeftX, pdfRect.upperRightY,
                    pdfRect.upperRightX, pdfRect.upperRightY,
                    pdfRect.lowerLeftX, pdfRect.lowerLeftY,
                    pdfRect.upperRightX, pdfRect.lowerLeftY
                )
                setColor(com.tom_roush.pdfbox.pdmodel.graphics.color.PDColor(
                    floatArrayOf(
                        ((colorHex shr 16) and 0xFF) / 255f,
                        ((colorHex shr 8) and 0xFF) / 255f,
                        (colorHex and 0xFF) / 255f
                    ),
                    com.tom_roush.pdfbox.pdmodel.graphics.color.PDDeviceRGB.INSTANCE
                ))
            }
            page.annotations.add(markup)
            doc.save(pdfFile)
        }
    }

    suspend fun addStickyNote(
        pdfFile: File,
        pageIndex: Int,
        xPt: Float,
        yPt: Float,
        author: String,
        comment: String,
        password: String? = null
    ) = withContext(Dispatchers.IO) {
        loadPdDocument(pdfFile, password).use { doc ->
            val page = doc.getPage(pageIndex)
            val ph = page.cropBox.height
            val note = PDAnnotationText().apply {
                rectangle = PDRectangle(xPt, ph - yPt - 24f, 24f, 24f)
                contents = comment
                titlePopup = author
                name = PDAnnotationText.NAME_COMMENT
            }
            page.annotations.add(note)
            doc.save(pdfFile)
        }
    }

    suspend fun eraseAnnotationAtPoint(
        pdfFile: File,
        pageIndex: Int,
        xPt: Float,
        yPt: Float,
        password: String? = null
    ): Boolean = withContext(Dispatchers.IO) {
        loadPdDocument(pdfFile, password).use { doc ->
            if (pageIndex !in 0 until doc.numberOfPages) return@withContext false
            val page = doc.getPage(pageIndex)
            val ph = page.cropBox.height
            val pdfY = ph - yPt
            val pad = 16f
            val anns = page.annotations
            val toRemove = anns.filter { ann ->
                val rect = ann.rectangle ?: return@filter false
                xPt in (rect.lowerLeftX - pad)..(rect.upperRightX + pad) &&
                    pdfY in (rect.lowerLeftY - pad)..(rect.upperRightY + pad)
            }
            if (toRemove.isNotEmpty()) {
                anns.removeAll(toRemove)
                doc.save(pdfFile)
                true
            } else {
                false
            }
        }
    }

    suspend fun addInkStrokes(
        pdfFile: File,
        pageIndex: Int,
        strokes: List<InkStroke>,
        viewWidthPt: Float,
        viewHeightPt: Float,
        password: String? = null
    ) = withContext(Dispatchers.IO) {
        loadPdDocument(pdfFile, password).use { doc ->
            val page = doc.getPage(pageIndex)
            val pw = page.cropBox.width
            val ph = page.cropBox.height
            val sx = pw / viewWidthPt.coerceAtLeast(1f)
            val sy = ph / viewHeightPt.coerceAtLeast(1f)
            PDPageContentStream(doc, page, PDPageContentStream.AppendMode.APPEND, true, true).use { cs ->
                strokes.forEach { st ->
                    if (st.points.size < 2) return@forEach
                    cs.saveGraphicsState()
                    val gs = PDExtendedGraphicsState().apply {
                        strokingAlphaConstant = if (st.isHighlighter) 0.35f else 1f
                    }
                    cs.setGraphicsStateParameters(gs)
                    cs.setStrokingColor(
                        ((st.colorHex shr 16) and 0xFF).toInt(),
                        ((st.colorHex shr 8) and 0xFF).toInt(),
                        (st.colorHex and 0xFF).toInt()
                    )
                    cs.setLineWidth(st.strokeWidth)
                    cs.setLineCapStyle(1)
                    st.points.forEachIndexed { idx, pt ->
                        val px = pt.x * sx
                        val py = ph - (pt.y * sy)
                        if (idx == 0) cs.moveTo(px, py) else cs.lineTo(px, py)
                    }
                    cs.stroke()
                    cs.restoreGraphicsState()
                }
            }
            doc.save(pdfFile)
        }
    }

    suspend fun addStampAndSignature(
        pdfFile: File,
        pageIndex: Int,
        stampText: String,
        signerName: String,
        xPt: Float,
        yPt: Float,
        password: String? = null
    ): String = withContext(Dispatchers.IO) {
        val digest = MessageDigest.getInstance("SHA-256")
            .digest(pdfFile.readBytes())
            .joinToString("") { "%02x".format(it) }
        loadPdDocument(pdfFile, password).use { doc ->
            val page = doc.getPage(pageIndex)
            val ph = page.cropBox.height
            val pdfY = ph - yPt - 48f
            PDPageContentStream(doc, page, PDPageContentStream.AppendMode.APPEND, true, true).use { cs ->
                cs.setStrokingColor(179, 11, 0)
                cs.setLineWidth(1.8f)
                cs.addRect(xPt, pdfY, 175f, 48f)
                cs.stroke()
                cs.beginText()
                cs.setFont(PDType1Font.HELVETICA_BOLD, 12f)
                cs.setNonStrokingColor(179, 11, 0)
                cs.newLineAtOffset(xPt + 10f, pdfY + 28f)
                cs.showText(stampText)
                cs.endText()

                cs.beginText()
                cs.setFont(PDType1Font.HELVETICA, 8.5f)
                cs.setNonStrokingColor(40, 40, 40)
                cs.newLineAtOffset(xPt + 10f, pdfY + 12f)
                cs.showText("Signed: $signerName | ${digest.take(12)}")
                cs.endText()
            }
            doc.documentInformation.setCustomMetadataValue("DeskOfficeSignatureSHA256", digest)
            doc.save(pdfFile)
        }
        digest
    }

    // --- Page Management ---

    suspend fun addBlankPage(pdfFile: File, insertAtIndex: Int, size: PDRectangle = PDRectangle.A4, password: String? = null) =
        withContext(Dispatchers.IO) {
            loadPdDocument(pdfFile, password).use { doc ->
                val blank = PDPage(size)
                if (insertAtIndex in 0 until doc.numberOfPages) {
                    doc.pages.insertBefore(blank, doc.getPage(insertAtIndex))
                } else {
                    doc.addPage(blank)
                }
                doc.save(pdfFile)
            }
        }

    suspend fun deletePage(pdfFile: File, pageIndex: Int, password: String? = null) =
        withContext(Dispatchers.IO) {
            loadPdDocument(pdfFile, password).use { doc ->
                if (doc.numberOfPages > 1 && pageIndex in 0 until doc.numberOfPages) {
                    doc.removePage(pageIndex)
                    doc.save(pdfFile)
                }
            }
        }

    suspend fun duplicatePage(pdfFile: File, pageIndex: Int, password: String? = null) =
        withContext(Dispatchers.IO) {
            loadPdDocument(pdfFile, password).use { doc ->
                if (pageIndex in 0 until doc.numberOfPages) {
                    val src = doc.getPage(pageIndex)
                    val imported = doc.importPage(src)
                    if (pageIndex + 1 < doc.numberOfPages - 1) {
                        doc.pages.remove(imported)
                        doc.pages.insertAfter(imported, doc.getPage(pageIndex))
                    }
                    doc.save(pdfFile)
                }
            }
        }

    suspend fun rotatePage(pdfFile: File, pageIndex: Int, deltaDeg: Int = 90, password: String? = null) =
        withContext(Dispatchers.IO) {
            loadPdDocument(pdfFile, password).use { doc ->
                val page = doc.getPage(pageIndex)
                page.rotation = (page.rotation + deltaDeg + 360) % 360
                doc.save(pdfFile)
            }
        }

    suspend fun reorderPages(pdfFile: File, newOrderIndices: List<Int>, password: String? = null) =
        withContext(Dispatchers.IO) {
            loadPdDocument(pdfFile, password).use { srcDoc ->
                PDDocument().use { destDoc ->
                    newOrderIndices.forEach { idx ->
                        if (idx in 0 until srcDoc.numberOfPages) {
                            destDoc.importPage(srcDoc.getPage(idx))
                        }
                    }
                    destDoc.save(pdfFile)
                }
            }
        }

    suspend fun cropOrResizePage(
        pdfFile: File,
        pageIndex: Int,
        newWidthPt: Float,
        newHeightPt: Float,
        marginInsetPt: Float = 0f,
        password: String? = null
    ) = withContext(Dispatchers.IO) {
        loadPdDocument(pdfFile, password).use { doc ->
            val page = doc.getPage(pageIndex)
            val rect = PDRectangle(
                marginInsetPt,
                marginInsetPt,
                (newWidthPt - 2 * marginInsetPt).coerceAtLeast(100f),
                (newHeightPt - 2 * marginInsetPt).coerceAtLeast(100f)
            )
            page.mediaBox = rect
            page.cropBox = rect
            doc.save(pdfFile)
        }
    }

    suspend fun extractPages(pdfFile: File, pageIndices: List<Int>, outputFile: File, password: String? = null) =
        withContext(Dispatchers.IO) {
            loadPdDocument(pdfFile, password).use { srcDoc ->
                PDDocument().use { dest ->
                    pageIndices.sorted().forEach { idx ->
                        if (idx in 0 until srcDoc.numberOfPages) dest.importPage(srcDoc.getPage(idx))
                    }
                    dest.save(outputFile)
                }
            }
        }

    suspend fun splitPdf(pdfFile: File, outDir: File, password: String? = null): List<File> =
        withContext(Dispatchers.IO) {
            outDir.mkdirs()
            val outFiles = mutableListOf<File>()
            loadPdDocument(pdfFile, password).use { srcDoc ->
                for (i in 0 until srcDoc.numberOfPages) {
                    val part = File(outDir, "${pdfFile.nameWithoutExtension}_page_${i + 1}.pdf")
                    PDDocument().use { single ->
                        single.importPage(srcDoc.getPage(i))
                        single.save(part)
                    }
                    outFiles.add(part)
                }
            }
            outFiles
        }

    suspend fun mergePdfs(inputFiles: List<File>, outputFile: File) = withContext(Dispatchers.IO) {
        val merger = PDFMergerUtility()
        merger.destinationFileName = outputFile.absolutePath
        inputFiles.forEach { merger.addSource(it) }
        merger.mergeDocuments(com.tom_roush.pdfbox.io.MemoryUsageSetting.setupMainMemoryOnly())
    }

    suspend fun encryptPdf(pdfFile: File, ownerPass: String, userPass: String, existingPassword: String? = null) = withContext(Dispatchers.IO) {
        loadPdDocument(pdfFile, existingPassword).use { doc ->
            val ap = AccessPermission().apply {
                setCanPrint(true)
                setCanModify(false)
            }
            val policy = StandardProtectionPolicy(ownerPass, userPass, ap).apply {
                encryptionKeyLength = 128
            }
            doc.protect(policy)
            doc.save(pdfFile)
        }
    }

    // --- Conversions ---

    suspend fun pdfToDocx(pdfFile: File, outputDocx: File, password: String? = null): OfficeDocument =
        withContext(Dispatchers.IO) {
            val text = extractAllText(pdfFile, password)
            val paragraphs = text.split(Regex("\\r?\\n\\s*\\r?\\n"))
                .map { it.trim() }
                .filter { it.isNotEmpty() }
                .map { para ->
                    val isHeading = para.length < 70 && !para.endsWith(".")
                    ParagraphBlock(
                        styleName = if (isHeading) "Heading 2" else "Normal",
                        runs = listOf(TextRun(text = para, bold = isHeading, fontSizePt = if (isHeading) 15f else 11.5f))
                    )
                }.ifEmpty { listOf(ParagraphBlock()) }
            val doc = OfficeDocument(
                title = pdfFile.nameWithoutExtension,
                format = DocumentFormat.DOCX,
                blocks = paragraphs
            )
            FileOutputStream(outputDocx).use { DocxCodec.writeDocx(doc, it) }
            doc
        }

    suspend fun pdfToTxt(pdfFile: File, outputTxt: File, password: String? = null) = withContext(Dispatchers.IO) {
        outputTxt.writeText(extractAllText(pdfFile, password), Charsets.UTF_8)
    }

    suspend fun pdfToRtf(pdfFile: File, outputRtf: File, password: String? = null) = withContext(Dispatchers.IO) {
        val doc = TextFormatCodecs.fromPlainText(extractAllText(pdfFile, password), pdfFile.nameWithoutExtension)
        outputRtf.writeText(TextFormatCodecs.toRtf(doc), Charsets.UTF_8)
    }

    suspend fun imagesToPdf(
        bitmaps: List<Bitmap>,
        outputFile: File,
        ocrResults: List<OcrPageResult>? = null,
        customFonts: List<OfficeFontDescriptor> = emptyList()
    ) = withContext(Dispatchers.IO) {
        PDDocument().use { doc ->
            val fontFile = fontManager.openFontStreamForPdfEmbedding("Noto Sans Bengali", customFonts)
            val pdFont = if (fontFile != null) PDType0Font.load(doc, fontFile) else PDType1Font.HELVETICA

            bitmaps.forEachIndexed { idx, bmp ->
                val page = PDPage(PDRectangle(bmp.width.toFloat(), bmp.height.toFloat()))
                doc.addPage(page)
                val pdImg = LosslessFactory.createFromImage(doc, bmp)
                PDPageContentStream(doc, page).use { cs ->
                    // Draw invisible searchable OCR layer underneath if OCR results are supplied
                    ocrResults?.getOrNull(idx)?.blocks?.forEach { blk ->
                        if (blk.text.isNotBlank()) {
                            runCatching {
                                cs.beginText()
                                cs.setRenderingMode(RenderingMode.NEITHER)
                                cs.setFont(pdFont, 12f)
                                cs.newLineAtOffset(
                                    blk.boundingBox.left.toFloat(),
                                    (bmp.height - blk.boundingBox.bottom).toFloat().coerceAtLeast(10f)
                                )
                                cs.showText(blk.text.replace("\n", " "))
                                cs.endText()
                            }
                        }
                    }
                    cs.drawImage(pdImg, 0f, 0f, bmp.width.toFloat(), bmp.height.toFloat())
                }
            }
            doc.save(outputFile)
        }
    }

    private fun loadPdDocument(file: File, password: String?): PDDocument {
        return if (!password.isNullOrEmpty()) PDDocument.load(file, password) else PDDocument.load(file)
    }
}
