package com.example

import com.example.deskoffice.data.templates.BuiltInTemplates
import com.example.deskoffice.engine.bengali.BengaliEncodingEngine
import com.example.deskoffice.engine.formats.DocxCodec
import com.example.deskoffice.engine.formats.TextFormatCodecs
import com.example.deskoffice.engine.math.MathEquationEngine
import com.example.deskoffice.engine.math.MathNode
import com.example.deskoffice.engine.review.OfflineSpellChecker
import com.example.deskoffice.engine.table.TableFormulaEngine
import com.example.deskoffice.model.*
import org.junit.Assert.*
import org.junit.Test

class OfficeEngineUnitTest {

    @Test
    fun `bengali unicode to bijoy ansi and back preserves conjuncts and digits`() {
        val original = "বাংলাদেশ ও শিক্ষা ২০২৬।"
        val bijoy = BengaliEncodingEngine.toBijoyAnsi(original)
        assertFalse(BengaliEncodingEngine.containsBengaliUnicode(bijoy))
        assertTrue(BengaliEncodingEngine.isLikelyBijoyAnsi(bijoy))

        val restored = BengaliEncodingEngine.fromBijoyAnsi(bijoy)
        assertTrue(restored.contains("বাংলা"))
        assertTrue(restored.contains("শিক্ষা"))
        assertTrue(restored.contains("২০২৬"))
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
    fun `bengali document conversion updates bengali runs while preserving english runs`() {
        val doc = OfficeDocument(
            title = "Bangla Doc",
            sections = listOf(DocumentSection(headerText = "বাংলা শিরোনাম", footerText = "পৃষ্ঠা ১")),
            blocks = listOf(
                ParagraphBlock(
                    runs = listOf(
                        TextRun(text = "আমার সোনার বাংলা ", fontFamily = "SolaimanLipi"),
                        TextRun(text = "English 123", fontFamily = "Calibri")
                    )
                ),
                TableBlock(rows = listOf(TableRow(cells = listOf(TableCell(text = "শিক্ষা")))))
            )
        )
        val bijoyDoc = BengaliEncodingEngine.convertDocumentEncoding(doc, toBijoy = true)
        val runs = (bijoyDoc.blocks.first() as ParagraphBlock).runs
        assertEquals("SutonnyMJ", runs[0].fontFamily)
        assertFalse(BengaliEncodingEngine.containsBengaliUnicode(runs[0].text))
        assertEquals("English 123", runs[1].text)
        assertEquals("Calibri", runs[1].fontFamily)

        val backDoc = BengaliEncodingEngine.convertDocumentEncoding(bijoyDoc, toBijoy = false)
        val restoredRuns = (backDoc.blocks.first() as ParagraphBlock).runs
        assertEquals("SolaimanLipi", restoredRuns[0].fontFamily)
        assertTrue(restoredRuns[0].text.contains("আমার"))
        assertEquals("English 123", restoredRuns[1].text)
    }

    @Test
    fun `docx aes256 encryption round trips binary payload`() {
        val payload = "OOXML-ZIP-PAYLOAD-বাংলা".toByteArray(Charsets.UTF_8)
        val encrypted = DocxCodec.encryptDocxBytes(payload, "DeskOffice@2026")
        assertTrue(DocxCodec.isEncryptedDocx(encrypted))
        val decrypted = DocxCodec.decryptDocxBytes(encrypted, "DeskOffice@2026")
        assertArrayEquals(payload, decrypted)
    }

    @Test
    fun `rtf html and txt codecs round trip bilingual document`() {
        val doc = OfficeDocument(
            title = "Format Test",
            blocks = listOf(ParagraphBlock(runs = listOf(TextRun(text = "আমার সোনার বাংলা English", bold = true))))
        )
        val rtf = TextFormatCodecs.toRtf(doc)
        val fromRtf = TextFormatCodecs.fromRtf(rtf, "RTF")
        assertTrue(fromRtf.blocks.filterIsInstance<ParagraphBlock>().first().plainText().contains("আমার সোনার বাংলা"))

        val html = TextFormatCodecs.toHtml(doc)
        val fromHtml = TextFormatCodecs.fromHtml(html, "HTML")
        assertTrue(fromHtml.blocks.filterIsInstance<ParagraphBlock>().first().plainText().contains("আমার সোনার বাংলা"))

        val txt = TextFormatCodecs.toPlainText(doc)
        val fromTxt = TextFormatCodecs.fromPlainText(txt, "TXT")
        assertTrue(fromTxt.blocks.filterIsInstance<ParagraphBlock>().first().plainText().contains("English"))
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
    fun `latex math parser parses fractions roots and matrices`() {
        val eq = MathEquationEngine.parse("\\frac{-b \\pm \\sqrt{b^2 - 4ac}}{2a}")
        assertTrue(eq is MathNode.Fraction)

        val mat = MathEquationEngine.parse("\\begin{vmatrix} a & b \\\\ c & d \\end{vmatrix}")
        assertTrue(mat is MathNode.Matrix)
    }

    @Test
    fun `offline spell checker catches repeated words and typos`() {
        val doc = OfficeDocument(
            blocks = listOf(ParagraphBlock(runs = listOf(TextRun(text = "This is teh documnet from the the office."))))
        )
        val issues = OfflineSpellChecker.checkDocument(doc)
        assertTrue(issues.size >= 3)
    }

    @Test
    fun `built in templates include 18 complete templates`() {
        assertEquals(18, BuiltInTemplates.all.size)
        BuiltInTemplates.all.forEach { tpl ->
            val doc = tpl.builder()
            assertTrue("Template ${tpl.title} has no blocks", doc.blocks.isNotEmpty())
        }
    }
}
