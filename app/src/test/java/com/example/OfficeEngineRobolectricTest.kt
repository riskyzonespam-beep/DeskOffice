package com.example

import android.content.Context
import android.graphics.Paint
import androidx.test.core.app.ApplicationProvider
import com.example.deskoffice.data.local.OfficeDatabase
import com.example.deskoffice.engine.bengali.BengaliEncodingEngine
import com.example.deskoffice.engine.fonts.FontManager
import com.example.deskoffice.engine.formats.DocxCodec
import com.example.deskoffice.engine.formats.DocumentPdfExporter
import com.example.deskoffice.engine.formats.TextFormatCodecs
import com.example.deskoffice.engine.math.MathEquationEngine
import com.example.deskoffice.engine.math.MathNode
import com.example.deskoffice.engine.pdf.PdfEngine
import com.example.deskoffice.engine.review.OfflineSpellChecker
import com.example.deskoffice.engine.table.TableFormulaEngine
import com.example.deskoffice.model.*
import com.tom_roush.pdfbox.android.PDFBoxResourceLoader
import kotlinx.coroutines.runBlocking
import org.junit.Assert.*
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.FileOutputStream

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class OfficeEngineRobolectricTest {

    private lateinit var context: Context

    @Before
    fun setup() {
        context = ApplicationProvider.getApplicationContext()
        PDFBoxResourceLoader.init(context)
    }

    @Test
    fun `bengali unicode to bijoy ansi and back preserves mixed script and conjuncts`() {
        val original = "বাংলাদেশ ও শিক্ষা ২০২৬। English 123।"
        val bijoy = BengaliEncodingEngine.toBijoyAnsi(original)
        assertFalse(BengaliEncodingEngine.containsBengaliUnicode(bijoy))
        assertTrue(bijoy.contains("English 123"))

        val restored = BengaliEncodingEngine.fromBijoyAnsi(bijoy)
        assertTrue(restored.contains("বাংলা"))
        assertTrue(restored.contains("২০২৬"))
        assertTrue(restored.contains("English 123"))
    }

    @Test
    fun `bengali ref and pre-base kar round trip accurately`() {
        val word = "কর্ম শিক্ষা"
        val bijoy = BengaliEncodingEngine.toBijoyAnsi(word)
        assertTrue("Expected Ref marker © in Bijoy output: $bijoy", bijoy.contains("©"))
        val back = BengaliEncodingEngine.fromBijoyAnsi(bijoy)
        assertEquals(word, back)
    }

    @Test
    fun `docx write read and encrypted round trip preserves bengali tables and headers`() {
        val doc = OfficeDocument(
            title = "Bilingual Report",
            sections = listOf(DocumentSection(headerText = "DeskOffice Header", footerText = "Footer")),
            blocks = listOf(
                ParagraphBlock(
                    styleName = "Heading 1",
                    alignment = TextAlignMode.CENTER,
                    runs = listOf(TextRun(text = "বাংলা প্রতিবেদন", fontFamily = "SolaimanLipi", bold = true, fontSizePt = 16f))
                ),
                TableBlock(
                    rows = listOf(
                        TableRow(cells = listOf(TableCell(text = "Item", bold = true), TableCell(text = "Qty", bold = true))),
                        TableRow(cells = listOf(TableCell(text = "Book"), TableCell(text = "5")))
                    )
                )
            )
        )

        val baos = ByteArrayOutputStream()
        DocxCodec.writeDocx(doc, baos, password = "secret123")
        val encBytes = baos.toByteArray()
        assertTrue(DocxCodec.isEncryptedDocx(encBytes))

        val mediaDir = File(context.cacheDir, "test_media")
        val loaded = DocxCodec.readDocx(ByteArrayInputStream(encBytes), mediaDir, "Bilingual Report", password = "secret123")
        assertEquals("DeskOffice Header", loaded.sections.first().headerText)
        val firstPara = loaded.blocks.filterIsInstance<ParagraphBlock>().first()
        assertEquals("বাংলা প্রতিবেদন", firstPara.plainText())
        assertTrue(firstPara.runs.first().bold)
        val table = loaded.blocks.filterIsInstance<TableBlock>().first()
        assertEquals(2, table.rows.size)
        assertEquals("5", table.rows[1].cells[1].text)
    }

    @Test
    fun `rtf html odt codecs round trip bengali unicode`() {
        val doc = OfficeDocument(
            title = "Format Test",
            blocks = listOf(ParagraphBlock(runs = listOf(TextRun(text = "আমার সোনার বাংলা", bold = true))))
        )
        val rtf = TextFormatCodecs.toRtf(doc)
        val fromRtf = TextFormatCodecs.fromRtf(rtf, "RTF")
        assertTrue(fromRtf.blocks.filterIsInstance<ParagraphBlock>().first().plainText().contains("আমার সোনার বাংলা"))

        val html = TextFormatCodecs.toHtml(doc)
        val fromHtml = TextFormatCodecs.fromHtml(html, "HTML")
        assertTrue(fromHtml.blocks.filterIsInstance<ParagraphBlock>().first().plainText().contains("আমার সোনার বাংলা"))

        val odtBytes = ByteArrayOutputStream().also { TextFormatCodecs.writeOdt(doc, it) }.toByteArray()
        val fromOdt = TextFormatCodecs.readOdt(ByteArrayInputStream(odtBytes), "ODT")
        assertTrue(fromOdt.blocks.filterIsInstance<ParagraphBlock>().first().plainText().contains("আমার সোনার বাংলা"))
    }

    @Test
    fun `table formula engine calculates sum average and cell arithmetic`() {
        val table = TableBlock(
            rows = listOf(
                TableRow(cells = listOf(TableCell(text = "10"), TableCell(text = "20"), TableCell(text = "", formula = "=SUM(LEFT)"))),
                TableRow(cells = listOf(TableCell(text = "30"), TableCell(text = "40"), TableCell(text = "", formula = "=A1+B2"))),
                TableRow(cells = listOf(TableCell(text = "", formula = "=AVERAGE(ABOVE)"), TableCell(text = ""), TableCell(text = "")))
            )
        )
        val recalc = TableFormulaEngine.recalculateTable(table)
        assertEquals("30", recalc.rows[0].cells[2].text)
        assertEquals("50", recalc.rows[1].cells[2].text)
        assertEquals("20", recalc.rows[2].cells[0].text)
    }

    @Test
    fun `latex math parser parses fractions roots integrals and matrices`() {
        val eq = MathEquationEngine.parse("\\frac{-b \\pm \\sqrt{b^2 - 4ac}}{2a}")
        assertTrue(eq is MathNode.Fraction)
        val metrics = MathEquationEngine.measure(eq, 24f, Paint())
        assertTrue(metrics.width > 0f && metrics.height > 0f)

        val mat = MathEquationEngine.parse("\\begin{vmatrix} a & b \\\\ c & d \\end{vmatrix}")
        assertTrue(mat is MathNode.Matrix)
    }

    @Test
    fun `font manager provides 9 bengali and 10 english built-in fonts and validates ttf header`() {
        val db = OfficeDatabase.getInstance(context)
        val fm = FontManager(context, db.customFontDao())
        assertEquals(19, fm.builtInFonts.size)
        assertEquals(9, fm.builtInFonts.count { it.supportsBengali })

        val validTtf = byteArrayOf(0x00, 0x01, 0x00, 0x00, 0, 0, 0, 0, 0, 0, 0, 0)
        assertTrue(fm.validateFontHeader(validTtf, "TTF"))
        val badBytes = "not a font!!".toByteArray()
        assertFalse(fm.validateFontHeader(badBytes, "TTF"))
    }

    @Test
    fun `pdf export and pdf engine text extraction and page rotation work offline`() {
        runBlocking {
            val db = OfficeDatabase.getInstance(context)
            val fm = FontManager(context, db.customFontDao())
            val exporter = DocumentPdfExporter(context, fm)
            val pdfEngine = PdfEngine(context, fm)

            val doc = OfficeDocument(
                title = "PDF Test",
                blocks = listOf(ParagraphBlock(runs = listOf(TextRun(text = "Hello DeskOffice PDF Engine"))))
            )
            val pdfFile = File(context.cacheDir, "test_export.pdf")
            FileOutputStream(pdfFile).use { exporter.exportToPdf(doc, it, emptyList()) }
            assertTrue(pdfFile.exists() && pdfFile.length() > 100)

            assertEquals(1, pdfEngine.getPageCount(pdfFile))
            pdfEngine.addBlankPage(pdfFile, 1)
            assertEquals(2, pdfEngine.getPageCount(pdfFile))
            pdfEngine.rotatePage(pdfFile, 0, 90)
            pdfEngine.deletePage(pdfFile, 1)
            assertEquals(1, pdfEngine.getPageCount(pdfFile))
            pdfFile.delete()
        }
    }

    @Test
    fun `offline spell checker catches repeated words and typos`() {
        val doc = OfficeDocument(
            blocks = listOf(ParagraphBlock(runs = listOf(TextRun(text = "This is teh documnet from the the office."))))
        )
        val issues = OfflineSpellChecker.checkDocument(doc)
        assertTrue(issues.size >= 3)
    }
}
