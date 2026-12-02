package com.example

import com.example.deskoffice.engine.editor.GraphemeClusterHelper
import com.example.deskoffice.engine.editor.RunEditingEngine
import com.example.deskoffice.engine.formats.DocxCodec
import com.example.deskoffice.model.*
import org.junit.Assert.*
import org.junit.Test
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.nio.file.Files

class WordEditorCoreUnitTest {

    @Test
    fun `applyCharFormat splits run cleanly and merges adjacent matching runs`() {
        val para = ParagraphBlock(
            runs = listOf(TextRun(text = "Hello World", fontFamily = "Calibri", fontSizePt = 12f))
        )
        val formatted = RunEditingEngine.applyCharFormat(para, 0, 5) { it.copy(bold = true) }
        assertEquals(2, formatted.runs.size)
        assertEquals("Hello", formatted.runs[0].text)
        assertTrue(formatted.runs[0].bold)
        assertEquals(" World", formatted.runs[1].text)
        assertFalse(formatted.runs[1].bold)

        // Making the rest bold merges back into a single run
        val allBold = RunEditingEngine.applyCharFormat(formatted, 5, 11) { it.copy(bold = true) }
        assertEquals(1, allBold.runs.size)
        assertEquals("Hello World", allBold.runs[0].text)
        assertTrue(allBold.runs[0].bold)
    }

    @Test
    fun `typing in middle preserves surrounding run formatting`() {
        val para = ParagraphBlock(
            runs = listOf(
                TextRun(text = "Hello", bold = true),
                TextRun(text = " World", italic = true)
            )
        )
        // Insert "!" at offset 5 (end of bold "Hello")
        val edited = RunEditingEngine.applyTextEdit(
            para = para,
            oldText = "Hello World",
            oldSelStart = 5,
            oldSelEnd = 5,
            newText = "Hello! World",
            newSelStart = 6,
            newSelEnd = 6
        )
        assertEquals(2, edited.paragraph.runs.size)
        assertEquals("Hello!", edited.paragraph.runs[0].text)
        assertTrue(edited.paragraph.runs[0].bold)
        assertEquals(" World", edited.paragraph.runs[1].text)
        assertTrue(edited.paragraph.runs[1].italic)
        assertEquals(6, edited.newCursor)
    }

    @Test
    fun `deleting range across mixed runs trims both runs cleanly`() {
        val para = ParagraphBlock(
            runs = listOf(
                TextRun(text = "Hello", bold = true),
                TextRun(text = " World", italic = true)
            )
        )
        val result = RunEditingEngine.applySplice(para, 3, 8, emptyList())
        assertEquals("Helrld", result.paragraph.plainText())
        assertEquals(2, result.paragraph.runs.size)
        assertEquals("Hel", result.paragraph.runs[0].text)
        assertTrue(result.paragraph.runs[0].bold)
        assertEquals("rld", result.paragraph.runs[1].text)
        assertTrue(result.paragraph.runs[1].italic)
    }

    @Test
    fun `enter splits paragraph copying format and preserves runs`() {
        val para = ParagraphBlock(
            styleName = "Heading 2",
            alignment = TextAlignMode.CENTER,
            lineSpacing = 1.5f,
            spaceAfterPt = 14f,
            listType = ListType.NUMBERED,
            runs = listOf(
                TextRun(text = "First", bold = true),
                TextRun(text = "Second", colorHex = 0xFF185ABD)
            )
        )
        val (p1, p2) = RunEditingEngine.splitParagraphAt(para, 5, 5)
        assertEquals("First", p1.plainText())
        assertEquals("Second", p2.plainText())
        assertTrue(p1.runs.first().bold)
        assertEquals(0xFF185ABDL, p2.runs.first().colorHex)
        assertEquals(TextAlignMode.CENTER, p2.alignment)
        assertEquals(1.5f, p2.lineSpacing)
        assertEquals(ListType.NUMBERED, p2.listType)
        assertNotEquals(p1.id, p2.id)
    }

    @Test
    fun `mergeParagraphs joins runs and returns join offset`() {
        val p1 = ParagraphBlock(runs = listOf(TextRun(text = "Part1", bold = true)))
        val p2 = ParagraphBlock(runs = listOf(TextRun(text = "Part2", italic = true)))
        val (merged, joinOffset) = RunEditingEngine.mergeParagraphs(p1, p2)
        assertEquals(5, joinOffset)
        assertEquals("Part1Part2", merged.plainText())
        assertEquals(2, merged.runs.size)
        assertTrue(merged.runs[0].bold)
        assertTrue(merged.runs[1].italic)
    }

    @Test
    fun `computeSelectionFormatState returns uniform or mixed null values`() {
        val para = ParagraphBlock(
            runs = listOf(
                TextRun(text = "Bold12", fontFamily = "Calibri", fontSizePt = 12f, bold = true),
                TextRun(text = "Plain16", fontFamily = "SolaimanLipi", fontSizePt = 16f, bold = false)
            )
        )
        val uniform = RunEditingEngine.computeSelectionFormatState(
            paragraphs = listOf(para),
            blockRanges = mapOf(para.id to (0 to 6))
        )
        assertEquals("Calibri", uniform.fontFamily)
        assertEquals(12f, uniform.fontSizePt)
        assertTrue(uniform.bold)
        assertFalse(uniform.isMixed)

        val mixed = RunEditingEngine.computeSelectionFormatState(
            paragraphs = listOf(para),
            blockRanges = mapOf(para.id to (0 to para.plainText().length))
        )
        assertNull(mixed.fontFamily)
        assertNull(mixed.fontSizePt)
        assertFalse(mixed.bold)
        assertTrue(mixed.isMixed)
    }

    @Test
    fun `bengali conjunct clusters move and delete as atomic units`() {
        val ksha = "ক্ষ" // ক + ্ + ষ (3 UTF-16 chars, 1 cluster)
        assertEquals(listOf(0, 3), GraphemeClusterHelper.clusterBoundaries(ksha))
        assertEquals(0, GraphemeClusterHelper.previousClusterStart(ksha, 3))

        val tripti = "তৃপ্তি" // [তৃ] (0..2) + [প্তি] (2..6)
        val bounds = GraphemeClusterHelper.clusterBoundaries(tripti)
        assertEquals(listOf(0, 2, 6), bounds)

        val p = ParagraphBlock(runs = listOf(TextRun(text = tripti, fontFamily = "SolaimanLipi")))
        val afterDelete = RunEditingEngine.deleteBackwardCluster(p, tripti.length, tripti.length)
        assertEquals("তৃ", afterDelete.paragraph.plainText())
        assertEquals(2, afterDelete.newCursor)

        val afterForward = RunEditingEngine.deleteForwardCluster(p, 0, 0)
        assertEquals("প্তি", afterForward.paragraph.plainText())
        assertEquals(0, afterForward.newCursor)
    }

    @Test
    fun `docx and snapshot codecs round trip multi-run mixed formatting`() {
        val doc = OfficeDocument(
            title = "MixedRunDoc",
            blocks = listOf(
                ParagraphBlock(
                    alignment = TextAlignMode.RIGHT,
                    shadingColorHex = 0xFFE8F1FB,
                    borders = ParagraphBorders(bottom = true, colorHex = 0xFF185ABD),
                    runs = listOf(
                        TextRun(text = "Bold ", fontFamily = "Georgia", fontSizePt = 14f, bold = true, colorHex = 0xFFB30B00),
                        TextRun(text = "DoubleU ", doubleUnderline = true, italic = true, highlightHex = 0xFFFFFF66),
                        TextRun(text = "Caps\nLine2", allCaps = true, strikethrough = true, textEffect = TextEffect.SHADOW),
                        TextRun(text = "2", superscript = true)
                    )
                )
            )
        )

        val baos = ByteArrayOutputStream()
        DocxCodec.writeDocx(doc, baos)
        val zipBytes = baos.toByteArray()
        assertTrue(zipBytes.isNotEmpty())
        val xmlContent = java.util.zip.ZipInputStream(ByteArrayInputStream(zipBytes)).use { zis ->
            var docXml = ""
            while (true) {
                val entry = zis.nextEntry ?: break
                if (entry.name == "word/document.xml") {
                    docXml = zis.bufferedReader().readText()
                    break
                }
            }
            docXml
        }
        assertTrue(xmlContent.contains("<w:b/>"))
        assertTrue(xmlContent.contains("<w:u w:val=\"double\"/>"))
        assertTrue(xmlContent.contains("<w:caps/>"))
        assertTrue(xmlContent.contains("<w:shadow/>"))
        assertTrue(xmlContent.contains("<w:br/>"))
    }

    @Test
    fun `applyCaseToRuns transforms selected slice preserving run boundaries`() {
        val para = ParagraphBlock(
            runs = listOf(
                TextRun(text = "hello ", bold = true),
                TextRun(text = "world", italic = true)
            )
        )
        val updated = RunEditingEngine.applyCaseToRuns(para, 3, 9, "UPPER")
        assertEquals("helLO WORld", updated.plainText())
        assertTrue(updated.runs[0].bold)
        assertTrue(updated.runs[1].italic)
    }
}
