package com.example

import android.app.Application
import android.content.Context
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.getValue
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.text.TextRange
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.test.core.app.ApplicationProvider
import com.example.deskoffice.data.local.OfficeDatabase
import com.example.deskoffice.engine.fonts.FontManager
import com.example.deskoffice.engine.formats.DocumentPdfExporter
import com.example.deskoffice.model.*
import com.example.deskoffice.ui.viewmodel.WordEditorViewModel
import com.example.deskoffice.ui.word.HomeRibbonGroups
import com.example.deskoffice.ui.word.WordWorkspaceCanvas
import com.tom_roush.pdfbox.android.PDFBoxResourceLoader
import org.junit.Assert.*
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.ByteArrayOutputStream

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class WordEditorCoreRobolectricTest {

    @get:Rule
    val composeRule = createComposeRule()

    private lateinit var app: Application
    private lateinit var vm: WordEditorViewModel

    @Before
    fun setup() {
        app = ApplicationProvider.getApplicationContext()
        PDFBoxResourceLoader.init(app)
        vm = WordEditorViewModel(app)
    }

    @Test
    fun `pending style on collapsed cursor applies to next typed character`() {
        val p = ParagraphBlock(runs = listOf(TextRun(text = "Hello")))
        vm.loadDocument(OfficeDocument(blocks = listOf(p)))
        vm.updateSelection(p.id, TextRange(5))

        vm.applyCharFormat { it.copy(bold = true, italic = true) }
        assertTrue(vm.selectionFormatState.value.bold)
        assertTrue(vm.selectionFormatState.value.italic)

        vm.applyTextEdit(
            blockId = p.id,
            oldText = "Hello",
            oldSelection = TextRange(5),
            newText = "Hello!",
            newSelection = TextRange(6)
        )

        val updated = vm.currentParagraph()!!
        assertEquals("Hello!", updated.plainText())
        assertEquals(2, updated.runs.size)
        assertFalse(updated.runs[0].bold)
        assertTrue(updated.runs[1].bold)
        assertTrue(updated.runs[1].italic)
    }

    @Test
    fun `multi-line paste creates multiple paragraphs at cursor position`() {
        val p = ParagraphBlock(
            alignment = TextAlignMode.JUSTIFY,
            runs = listOf(
                TextRun(text = "Start", bold = true),
                TextRun(text = "End", italic = true)
            )
        )
        vm.loadDocument(OfficeDocument(blocks = listOf(p)))
        vm.updateSelection(p.id, TextRange(5))

        vm.pasteText("Middle1\nMiddle2\nMiddle3")

        val paras = vm.doc.value.blocks.filterIsInstance<ParagraphBlock>()
        assertEquals(3, paras.size)
        assertEquals("StartMiddle1", paras[0].plainText())
        assertEquals("Middle2", paras[1].plainText())
        assertEquals("Middle3End", paras[2].plainText())
        assertEquals(TextAlignMode.JUSTIFY, paras[1].alignment)
        assertEquals(TextAlignMode.JUSTIFY, paras[2].alignment)
        assertEquals(paras[2].id, vm.selectedBlockId.value)
        assertEquals(TextRange(7), vm.selection.value)
    }

    @Test
    fun `enter splits paragraph empty list exits list and backspace merges paragraphs`() {
        val p = ParagraphBlock(
            listType = ListType.BULLET,
            runs = listOf(TextRun(text = "AlphaBeta"))
        )
        vm.loadDocument(OfficeDocument(blocks = listOf(p)))
        vm.updateSelection(p.id, TextRange(5))

        vm.splitParagraphAtCursor()
        var paras = vm.doc.value.blocks.filterIsInstance<ParagraphBlock>()
        assertEquals(2, paras.size)
        assertEquals("Alpha", paras[0].plainText())
        assertEquals("Beta", paras[1].plainText())
        assertEquals(ListType.BULLET, paras[1].listType)
        assertEquals(TextRange(0), vm.selection.value)

        // Backspace at start merges back with cursor at join offset 5
        vm.deleteBackward()
        paras = vm.doc.value.blocks.filterIsInstance<ParagraphBlock>()
        assertEquals(1, paras.size)
        assertEquals("AlphaBeta", paras[0].plainText())
        assertEquals(TextRange(5), vm.selection.value)

        // Enter on an empty list item exits the list
        val emptyBullet = ParagraphBlock(listType = ListType.BULLET, runs = listOf(TextRun(text = "")))
        vm.loadDocument(OfficeDocument(blocks = listOf(emptyBullet)))
        vm.splitParagraphAtCursor()
        val afterExit = vm.currentParagraph()!!
        assertEquals(ListType.NONE, afterExit.listType)
    }

    @Test
    fun `delete at end merges with next paragraph and shift enter adds line break`() {
        val p1 = ParagraphBlock(runs = listOf(TextRun(text = "One")))
        val p2 = ParagraphBlock(runs = listOf(TextRun(text = "Two")))
        vm.loadDocument(OfficeDocument(blocks = listOf(p1, p2)))
        vm.updateSelection(p1.id, TextRange(3))

        vm.insertSoftLineBreak()
        assertEquals("One\n", vm.currentParagraph()!!.plainText())
        assertEquals(TextRange(4), vm.selection.value)

        vm.deleteForward()
        val paras = vm.doc.value.blocks.filterIsInstance<ParagraphBlock>()
        assertEquals(1, paras.size)
        assertEquals("One\nTwo", paras[0].plainText())
        assertEquals(TextRange(4), vm.selection.value)
    }

    @Test
    fun `undo coalesces typing within 1 second and restores both doc and selection`() {
        var fakeTime = 10_000L
        vm.timeProvider = { fakeTime }

        val p = ParagraphBlock(runs = listOf(TextRun(text = "")))
        vm.loadDocument(OfficeDocument(blocks = listOf(p)))
        vm.updateSelection(p.id, TextRange(0))

        // Typing burst: 'a', 'b', 'c' within 400ms -> 1 undo step
        vm.applyTextEdit(p.id, "", TextRange(0), "a", TextRange(1))
        fakeTime += 200L
        vm.applyTextEdit(p.id, "a", TextRange(1), "ab", TextRange(2))
        fakeTime += 200L
        vm.applyTextEdit(p.id, "ab", TextRange(2), "abc", TextRange(3))

        // Pause > 1000ms -> starts a second undo group
        fakeTime += 1500L
        vm.applyTextEdit(p.id, "abc", TextRange(3), "abcd", TextRange(4))

        assertEquals("abcd", vm.currentParagraph()!!.plainText())
        assertEquals(TextRange(4), vm.selection.value)

        vm.undo()
        assertEquals("abc", vm.currentParagraph()!!.plainText())
        assertEquals(TextRange(3), vm.selection.value)

        vm.undo()
        assertEquals("", vm.currentParagraph()!!.plainText())
        assertEquals(TextRange(0), vm.selection.value)

        vm.redo()
        assertEquals("abc", vm.currentParagraph()!!.plainText())
        assertEquals(TextRange(3), vm.selection.value)
    }

    @Test
    fun `selectAll and rich clipboard copy paste preserve multi-paragraph formatting`() {
        val p1 = ParagraphBlock(runs = listOf(TextRun(text = "First", bold = true)))
        val p2 = ParagraphBlock(runs = listOf(TextRun(text = "Second", colorHex = 0xFFB30B00)))
        vm.loadDocument(OfficeDocument(blocks = listOf(p1, p2)))

        vm.selectAll()
        assertNotNull(vm.multiSelection.value)
        val fmt = vm.selectionFormatState.value
        assertTrue(fmt.isMixed)
        assertFalse(fmt.bold)

        val copied = vm.copySelection()
        assertEquals("First\nSecond", copied)

        // Toggle bold uniformly across the entire multi-paragraph selection
        vm.applyCharFormat { it.copy(bold = true) }
        val allParas = vm.doc.value.blocks.filterIsInstance<ParagraphBlock>()
        assertTrue(allParas[0].runs.all { it.bold })
        assertTrue(allParas[1].runs.all { it.bold })
    }

    @Test
    fun `pdf exporter renders multi-run paragraph without error`() {
        val context: Context = app
        val db = OfficeDatabase.getInstance(context)
        val fm = FontManager(context, db.customFontDao())
        val exporter = DocumentPdfExporter(context, fm)
        val doc = OfficeDocument(
            title = "MultiRunPDF",
            blocks = listOf(
                ParagraphBlock(
                    runs = listOf(
                        TextRun(text = "BoldRed ", bold = true, colorHex = 0xFFB30B00),
                        TextRun(text = "Highlighted", highlightHex = 0xFFFFFF66, italic = true, doubleUnderline = true),
                        TextRun(text = " বাংলাদেশ", fontFamily = "SolaimanLipi")
                    )
                )
            )
        )
        val baos = ByteArrayOutputStream()
        exporter.exportToPdf(doc, baos, fm.builtInFonts)
        assertTrue(baos.size() > 300)
    }

    @Test
    fun `snapshot codec round trips multi-run mixed formatting and paragraph fields`() {
        val doc = OfficeDocument(
            title = "SnapshotMixed",
            blocks = listOf(
                ParagraphBlock(
                    rightIndentPt = 18f,
                    hangingIndentPt = 12f,
                    runs = listOf(
                        TextRun(text = "Alpha ", bold = true, textEffect = TextEffect.GLOW, baselineShiftPt = 3f),
                        TextRun(text = "Beta", doubleUnderline = true, allCaps = true, smallCaps = true)
                    )
                )
            )
        )
        val json = com.example.deskoffice.engine.formats.DocumentSnapshotCodec.toJson(doc)
        val decoded = com.example.deskoffice.engine.formats.DocumentSnapshotCodec.fromJson(json)
        val sp = decoded.blocks.filterIsInstance<ParagraphBlock>().first()
        assertEquals(18f, sp.rightIndentPt)
        assertEquals(12f, sp.hangingIndentPt)
        assertEquals(2, sp.runs.size)
        assertEquals(TextEffect.GLOW, sp.runs[0].textEffect)
        assertEquals(3f, sp.runs[0].baselineShiftPt)
        assertTrue(sp.runs[1].doubleUnderline)
        assertTrue(sp.runs[1].allCaps)
    }

    @Test
    fun `docx codec round trips multi-run mixed formatting with soft breaks and double underline`() {
        val doc = OfficeDocument(
            title = "MixedDocx",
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
        com.example.deskoffice.engine.formats.DocxCodec.writeDocx(doc, baos)
        val mediaDir = java.io.File(app.cacheDir, "docx_test_media").apply { mkdirs() }
        val loaded = com.example.deskoffice.engine.formats.DocxCodec.readDocx(
            java.io.ByteArrayInputStream(baos.toByteArray()),
            mediaDir,
            "MixedDocx"
        )
        val p = loaded.blocks.filterIsInstance<ParagraphBlock>().first()
        assertEquals("Bold DoubleU Caps\nLine22", p.plainText())
        assertEquals(TextAlignMode.RIGHT, p.alignment)
        assertEquals(0xFFE8F1FBL, p.shadingColorHex)
        assertTrue(p.borders.bottom)
        assertTrue(p.runs.size >= 4)
        assertTrue(p.runs[0].bold)
        assertEquals("Georgia", p.runs[0].fontFamily)
        assertEquals(14f, p.runs[0].fontSizePt)
        assertTrue(p.runs[1].doubleUnderline)
        assertTrue(p.runs[1].italic)
        assertNotNull(p.runs[1].highlightHex)
        assertTrue(p.runs[2].allCaps)
        assertTrue(p.runs[2].strikethrough)
        assertEquals(TextEffect.SHADOW, p.runs[2].textEffect)
        assertTrue(p.runs[3].superscript)
    }

    @Test
    fun `compose ui keeps showFormattingMarks editable reflects mixed selection state and removes new paragraph button`() {
        val db = OfficeDatabase.getInstance(app)
        val fm = FontManager(app, db.customFontDao())

        val para = ParagraphBlock(
            runs = listOf(
                TextRun(text = "Hello", fontFamily = "Calibri", fontSizePt = 12f, bold = true),
                TextRun(text = "World", fontFamily = "Georgia", fontSizePt = 16f, bold = false)
            )
        )
        vm.loadDocument(OfficeDocument(blocks = listOf(para)))
        vm.updateSelection(para.id, TextRange(0, 10))

        composeRule.setContent {
            MaterialTheme {
                val doc by vm.doc.collectAsStateWithLifecycle()
                val selId by vm.selectedBlockId.collectAsStateWithLifecycle()
                val marks by vm.showFormattingMarks.collectAsStateWithLifecycle()
                androidx.compose.foundation.layout.Column {
                    val scroll = androidx.compose.foundation.rememberScrollState()
                    androidx.compose.foundation.layout.Row(
                        modifier = androidx.compose.ui.Modifier
                            .fillMaxWidth()
                            .horizontalScroll(scroll)
                    ) {
                        HomeRibbonGroups(
                            doc = doc,
                            para = doc.blocks.firstOrNull { it.id == selId } as? ParagraphBlock,
                            vm = vm,
                            showFormattingMarks = marks,
                            onOpenFontPicker = {},
                            onOpenClipboardHistory = {},
                            onOpenFindOnly = {},
                            onOpenFindReplace = {},
                            onOpenStyleGallery = {}
                        )
                    }
                    WordWorkspaceCanvas(
                        doc = doc,
                        vm = vm,
                        fontManager = fm,
                        allFonts = fm.builtInFonts,
                        selectedBlockId = selId,
                        selectedTableCell = null,
                        zoomPercent = 100,
                        viewMode = ViewMode.PRINT_LAYOUT,
                        showRuler = false,
                        showGridlines = false,
                        showFormattingMarks = marks,
                        showNavPane = false,
                        drawTool = com.example.deskoffice.ui.viewmodel.DrawTool.NONE,
                        drawColorHex = 0xFF185ABD,
                        drawStrokeWidth = 4f,
                        onOpenEquationEditor = {}
                    )
                }
            }
        }

        // + New Paragraph button was removed
        composeRule.onNodeWithTag("btn_new_paragraph").assertDoesNotExist()

        // Mixed selection makes editable font & size combo inputs blank
        composeRule.onNodeWithTag("input_font_family").performScrollTo().assert(hasText(""))
        composeRule.onNodeWithTag("input_font_size").performScrollTo().assert(hasText(""))
        composeRule.onNodeWithTag("btn_bold").performScrollTo().performClick()
        composeRule.waitForIdle()
        assertTrue(vm.currentParagraph()!!.runs.all { it.bold })

        // Toggle Show/Hide ¶ and verify the paragraph input remains editable
        composeRule.onNodeWithTag("btn_show_marks").performScrollTo().performClick()
        composeRule.waitForIdle()
        assertTrue(vm.showFormattingMarks.value)
        val inputNode = composeRule.onNodeWithTag("paragraph_input_${para.id}")
        inputNode.assertExists()
        inputNode.performTextReplacement("HelloWorld!")
        composeRule.waitForIdle()
        assertEquals("HelloWorld!", vm.currentParagraph()!!.plainText())
    }

    @Test
    fun `selecting one word bolds only that word and ribbon updates as cursor moves across mixed runs`() {
        val db = OfficeDatabase.getInstance(app)
        val fm = FontManager(app, db.customFontDao())

        val para = ParagraphBlock(
            runs = listOf(
                TextRun(text = "Alpha ", fontFamily = "Calibri", fontSizePt = 12f),
                TextRun(text = "Beta", fontFamily = "Georgia", fontSizePt = 18f)
            )
        )
        vm.loadDocument(OfficeDocument(blocks = listOf(para)))
        vm.updateSelection(para.id, TextRange(0, 5)) // Select only "Alpha"

        composeRule.setContent {
            MaterialTheme {
                val doc by vm.doc.collectAsStateWithLifecycle()
                val selId by vm.selectedBlockId.collectAsStateWithLifecycle()
                val marks by vm.showFormattingMarks.collectAsStateWithLifecycle()
                androidx.compose.foundation.layout.Column {
                    val scroll = androidx.compose.foundation.rememberScrollState()
                    androidx.compose.foundation.layout.Row(
                        modifier = androidx.compose.ui.Modifier
                            .fillMaxWidth()
                            .horizontalScroll(scroll)
                    ) {
                        HomeRibbonGroups(
                            doc = doc,
                            para = doc.blocks.firstOrNull { it.id == selId } as? ParagraphBlock,
                            vm = vm,
                            showFormattingMarks = marks,
                            onOpenFontPicker = {},
                            onOpenClipboardHistory = {},
                            onOpenFindOnly = {},
                            onOpenFindReplace = {},
                            onOpenStyleGallery = {}
                        )
                    }
                    WordWorkspaceCanvas(
                        doc = doc,
                        vm = vm,
                        fontManager = fm,
                        allFonts = fm.builtInFonts,
                        selectedBlockId = selId,
                        selectedTableCell = null,
                        zoomPercent = 100,
                        viewMode = ViewMode.PRINT_LAYOUT,
                        showRuler = false,
                        showGridlines = false,
                        showFormattingMarks = marks,
                        showNavPane = false,
                        drawTool = com.example.deskoffice.ui.viewmodel.DrawTool.NONE,
                        drawColorHex = 0xFF185ABD,
                        drawStrokeWidth = 4f,
                        onOpenEquationEditor = {}
                    )
                }
            }
        }

        // Bold only "Alpha"
        composeRule.onNodeWithTag("btn_bold").performScrollTo().performClick()
        composeRule.waitForIdle()

        val updated = vm.currentParagraph()!!
        assertEquals(3, updated.runs.size)
        assertEquals("Alpha", updated.runs[0].text)
        assertTrue(updated.runs[0].bold)
        assertEquals(" ", updated.runs[1].text)
        assertFalse(updated.runs[1].bold)
        assertEquals("Beta", updated.runs[2].text)
        assertFalse(updated.runs[2].bold)

        // Move cursor to "Alpha" -> Calibri 12
        vm.updateSelection(para.id, TextRange(3))
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("input_font_family").performScrollTo().assert(hasText("Calibri"))
        composeRule.onNodeWithTag("input_font_size").performScrollTo().assert(hasText("12"))

        // Move cursor into "Beta" -> Georgia 18
        vm.updateSelection(para.id, TextRange(8))
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("input_font_family").performScrollTo().assert(hasText("Georgia"))
        composeRule.onNodeWithTag("input_font_size").performScrollTo().assert(hasText("18"))

        // Typing right after bold "Alpha" inherits bold formatting and preserves adjacent runs
        vm.updateSelection(para.id, TextRange(5))
        vm.applyTextEdit(
            blockId = para.id,
            oldText = "Alpha Beta",
            oldSelection = TextRange(5),
            newText = "AlphaX Beta",
            newSelection = TextRange(6)
        )
        val afterType = vm.currentParagraph()!!
        assertEquals("AlphaX", afterType.runs[0].text)
        assertTrue(afterType.runs[0].bold)
        assertEquals("Beta", afterType.runs[2].text)
        assertEquals("Georgia", afterType.runs[2].fontFamily)
        assertFalse(afterType.runs[2].bold)
    }

    @Test
    fun `show formatting marks visual transformation renders pilcrow middle dot and tab arrow without breaking spans`() {
        val db = OfficeDatabase.getInstance(app)
        val fm = FontManager(app, db.customFontDao())
        val raw = "Hi there\tক্ষে"
        val runs = listOf(TextRun(text = raw, fontFamily = "SolaimanLipi"))

        val visual = com.example.deskoffice.ui.word.buildParagraphVisualData(
            runs = runs,
            rawText = raw,
            styleName = "Normal",
            showFormattingMarks = true,
            multiRange = null,
            scaleFactor = 1f,
            fontManager = fm,
            allFonts = fm.builtInFonts
        )
        val transformed = visual.visualTransformation.filter(androidx.compose.ui.text.AnnotatedString(raw))
        assertEquals("Hi·there→ক্ষে¶", transformed.text.text)
        assertEquals(0, transformed.offsetMapping.originalToTransformed(0))
        assertEquals(raw.length, transformed.offsetMapping.transformedToOriginal(transformed.text.text.length))

        // Without formatting marks, the Bengali run keeps a single batched SpanStyle so conjunct shaping is preserved
        val plainVisual = com.example.deskoffice.ui.word.buildParagraphVisualData(
            runs = runs,
            rawText = raw,
            styleName = "Normal",
            showFormattingMarks = false,
            multiRange = null,
            scaleFactor = 1f,
            fontManager = fm,
            allFonts = fm.builtInFonts
        )
        assertEquals(1, plainVisual.annotated.spanStyles.size)
    }

    @Test
    fun `bengali conjunct cursor navigation and ime backspace never split clusters`() {
        val text = "ধর্ম ক্ষ" // [ধ](0..1), [র্ম](1..4), [ ](4..5), [ক্ষ](5..8)
        val p = ParagraphBlock(runs = listOf(TextRun(text = text, fontFamily = "SolaimanLipi")))
        vm.loadDocument(OfficeDocument(blocks = listOf(p)))
        vm.updateSelection(p.id, TextRange(text.length))

        // Move left across [ক্ষ] in one step
        vm.moveCursorLeft()
        assertEquals(TextRange(5), vm.selection.value)

        // Move left across space, then across [র্ম] in one step
        vm.moveCursorLeft()
        assertEquals(TextRange(4), vm.selection.value)
        vm.moveCursorLeft()
        assertEquals(TextRange(1), vm.selection.value)

        // Simulate IME trying to delete only the final character of [র্ম] (offset 3..4 inside 1..4)
        vm.applyTextEdit(
            blockId = p.id,
            oldText = text,
            oldSelection = TextRange(4),
            newText = text.removeRange(3, 4),
            newSelection = TextRange(3),
            hasImeComposition = false
        )
        assertEquals("ধ ক্ষ", vm.currentParagraph()!!.plainText())
        assertEquals(TextRange(1), vm.selection.value)
    }
}
