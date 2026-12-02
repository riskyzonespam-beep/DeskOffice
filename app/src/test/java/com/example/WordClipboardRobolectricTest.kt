package com.example

import android.app.Application
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.net.Uri
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.text.TextRange
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.test.core.app.ApplicationProvider
import com.example.deskoffice.data.local.OfficeDatabase
import com.example.deskoffice.engine.editor.WordClipboardHelper
import com.example.deskoffice.engine.fonts.FontManager
import com.example.deskoffice.model.*
import com.example.deskoffice.ui.viewmodel.DrawTool
import com.example.deskoffice.ui.viewmodel.WordEditorViewModel
import com.example.deskoffice.ui.word.ClipboardPaneContent
import com.example.deskoffice.ui.word.HomeRibbonGroups
import com.example.deskoffice.ui.word.PasteSpecialDialog
import com.example.deskoffice.ui.word.WordWorkspaceCanvas
import com.tom_roush.pdfbox.android.PDFBoxResourceLoader
import kotlinx.coroutines.runBlocking
import org.junit.Assert.*
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class WordClipboardRobolectricTest {

    @get:Rule
    val composeRule = createComposeRule()

    private lateinit var app: Application
    private lateinit var vm: WordEditorViewModel

    @Before
    fun setup() {
        app = ApplicationProvider.getApplicationContext()
        PDFBoxResourceLoader.init(app)
        WordClipboardHelper.clearSystemClipboard(app)
        runBlocking<Unit> {
            OfficeDatabase.getInstance(app).clipboardDao().clear()
        }
        vm = WordEditorViewModel(app)
    }

    @Test
    fun `empty selection copy and cut do nothing and leave text intact`() {
        val p = ParagraphBlock(runs = listOf(TextRun(text = "Hello World")))
        vm.loadDocument(OfficeDocument(blocks = listOf(p)))
        vm.updateSelection(p.id, TextRange(5))

        assertFalse(vm.hasTextSelection.value)
        assertEquals("", vm.copySelection())
        assertEquals("", vm.cutSelection())
        assertEquals("Hello World", vm.currentParagraph()!!.plainText())
    }

    @Test
    fun `cut and copy operate on selection across runs and write html flavor to system clipboard`() {
        val p = ParagraphBlock(
            runs = listOf(
                TextRun(text = "Bold", bold = true, colorHex = 0xFFB30B00),
                TextRun(text = "Italic", italic = true, fontSizePt = 16f)
            )
        )
        vm.loadDocument(OfficeDocument(blocks = listOf(p)))
        vm.updateSelection(p.id, TextRange(2, 8)) // "ldItal"

        assertTrue(vm.hasTextSelection.value)
        val copied = vm.copySelection()
        assertEquals("ldItal", copied)

        val cm = app.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
        val html = cm.primaryClip?.getItemAt(0)?.htmlText
        assertNotNull(html)
        assertTrue(html!!.contains("font-weight:bold"))
        assertTrue(html.contains("font-style:italic"))

        val cut = vm.cutSelection()
        assertEquals("ldItal", cut)
        assertEquals("Boic", vm.currentParagraph()!!.plainText())
        assertEquals(TextRange(2), vm.selection.value)
    }

    @Test
    fun `cross-paragraph copy cut and paste preserves paragraph structure and splits target at cursor`() {
        val p1 = ParagraphBlock(
            alignment = TextAlignMode.RIGHT,
            runs = listOf(TextRun(text = "AlphaOne", bold = true))
        )
        val p2 = ParagraphBlock(
            alignment = TextAlignMode.CENTER,
            runs = listOf(TextRun(text = "BetaTwo", italic = true, colorHex = 0xFF185ABD))
        )
        val p3 = ParagraphBlock(runs = listOf(TextRun(text = "StartEnd")))
        vm.loadDocument(OfficeDocument(blocks = listOf(p1, p2, p3)))

        vm.setMultiParagraphSelection(MultiParagraphSelection(p1.id, 5, p2.id, 4))
        val copied = vm.copySelection()
        assertEquals("One\nBeta", copied)

        vm.updateSelection(p3.id, TextRange(5))
        vm.pasteWithMode(PasteMode.KEEP_SOURCE)

        val paras = vm.doc.value.blocks.filterIsInstance<ParagraphBlock>()
        assertEquals(4, paras.size)
        assertEquals("StartOne", paras[2].plainText())
        assertEquals("BetaEnd", paras[3].plainText())
        assertTrue(paras[2].runs.any { it.text == "One" && it.bold })
        assertTrue(paras[3].runs.any { it.text == "Beta" && it.italic && it.colorHex == 0xFF185ABDL })
    }

    @Test
    fun `paste modes preserve source formatting merge full destination style keep text only and html`() {
        val srcPara = ParagraphBlock(
            alignment = TextAlignMode.CENTER,
            runs = listOf(
                TextRun(text = "RedBold", fontFamily = "Georgia", fontSizePt = 18f, bold = true, colorHex = 0xFFB30B00),
                TextRun(text = "\nSub", subscript = true)
            )
        )
        val destPara = ParagraphBlock(
            runs = listOf(
                TextRun(
                    text = "StartEnd",
                    fontFamily = "Times New Roman",
                    fontSizePt = 15f,
                    bold = false,
                    italic = true,
                    colorHex = 0xFF107C10
                )
            )
        )
        val doc = OfficeDocument(blocks = listOf(srcPara, destPara))
        vm.loadDocument(doc)

        // Copy first run ("RedBold") from srcPara
        vm.updateSelection(srcPara.id, TextRange(0, 7))
        assertEquals("RedBold", vm.copySelection())

        // 1. Keep Source Formatting at offset 5 of destPara ("Start|End")
        vm.updateSelection(destPara.id, TextRange(5))
        vm.pasteWithMode(PasteMode.KEEP_SOURCE)
        var updatedDest = vm.currentParagraph()!!
        assertEquals("StartRedBoldEnd", updatedDest.plainText())
        val pastedSourceRun = updatedDest.runs.first { it.text == "RedBold" }
        assertTrue(pastedSourceRun.bold)
        assertEquals(0xFFB30B00L, pastedSourceRun.colorHex)
        assertEquals("Georgia", pastedSourceRun.fontFamily)
        assertEquals(18f, pastedSourceRun.fontSizePt)

        // 2. Merge Formatting adopts ALL destination formatting (font, size, color, italic, not source bold/red)
        vm.undo()
        vm.updateSelection(destPara.id, TextRange(5))
        vm.pasteWithMode(PasteMode.MERGE_FORMATTING)
        updatedDest = vm.currentParagraph()!!
        assertEquals("StartRedBoldEnd", updatedDest.plainText())
        assertTrue(updatedDest.runs.all { it.fontFamily == "Times New Roman" && it.fontSizePt == 15f && it.italic && !it.bold && it.colorHex == 0xFF107C10L })

        // 3. Keep Text Only strips all formatting to default TextRun()
        vm.undo()
        vm.updateSelection(destPara.id, TextRange(5))
        vm.pasteWithMode(PasteMode.KEEP_TEXT_ONLY)
        updatedDest = vm.currentParagraph()!!
        assertEquals("StartRedBoldEnd", updatedDest.plainText())
        val plainRun = updatedDest.runs.first { it.text == "RedBold" }
        assertFalse(plainRun.bold)
        assertFalse(plainRun.italic)
        assertEquals("Calibri", plainRun.fontFamily)
        assertEquals(12f, plainRun.fontSizePt)
        assertNull(plainRun.colorHex)

        // 4. External HTML paste
        val htmlRuns = WordClipboardHelper.fromHtml("<p><b>Hello</b> <i>World</i></p>")
        assertEquals(1, htmlRuns.size)
        assertTrue(htmlRuns[0].runs.any { it.text == "Hello" && it.bold })
        assertTrue(htmlRuns[0].runs.any { it.text == "World" && it.italic })
    }

    @Test
    fun `format painter captures all char and paragraph props and distinguishes tap vs drag vs double tap lock`() {
        val src = ParagraphBlock(
            styleName = "Heading 2",
            alignment = TextAlignMode.RIGHT,
            lineSpacing = 2.0f,
            spaceBeforePt = 12f,
            spaceAfterPt = 16f,
            leftIndentPt = 24f,
            shadingColorHex = 0xFFE8F1FB,
            borders = ParagraphBorders(bottom = true, colorHex = 0xFF185ABD),
            listType = ListType.BULLET,
            runs = listOf(
                TextRun(
                    text = "Source",
                    fontFamily = "Georgia",
                    fontSizePt = 16f,
                    bold = true,
                    doubleUnderline = true,
                    superscript = true,
                    allCaps = true,
                    characterSpacingEm = 0.12f,
                    highlightHex = 0xFFFFFF66,
                    textEffect = TextEffect.SHADOW,
                    colorHex = 0xFF185ABD
                )
            )
        )
        val p2 = ParagraphBlock(alignment = TextAlignMode.LEFT, runs = listOf(TextRun(text = "Alpha Beta")))
        val p3 = ParagraphBlock(alignment = TextAlignMode.LEFT, runs = listOf(TextRun(text = "Gamma")))

        vm.loadDocument(OfficeDocument(blocks = listOf(src, p2, p3)))
        vm.updateSelection(src.id, TextRange(0, 6))

        // Single-use Format Painter
        vm.captureFormatPainter(persistent = false)
        assertNotNull(vm.formatPainterStyle.value)
        assertFalse(vm.formatPainterPersistent.value)

        // Dragged sub-range on p2 ("Beta", 6..10) -> applies ONLY char format, NOT paragraph format
        vm.updateSelection(p2.id, TextRange(6, 10))
        vm.applyFormatPainterToCurrentSelection(wholeParagraphIfCollapsed = true)

        val afterP2 = vm.doc.value.blocks.filterIsInstance<ParagraphBlock>()[1]
        assertEquals(TextAlignMode.LEFT, afterP2.alignment) // paragraph alignment untouched
        assertEquals(ListType.NONE, afterP2.listType)
        val betaRun = afterP2.runs.last()
        assertEquals("Beta", betaRun.text)
        assertTrue(betaRun.bold && betaRun.doubleUnderline && betaRun.superscript && betaRun.allCaps)
        assertEquals(0.12f, betaRun.characterSpacingEm, 0.001f)
        assertEquals(0xFFFFFF66L, betaRun.highlightHex)
        assertEquals(TextEffect.SHADOW, betaRun.textEffect)
        // Single-use Format Painter automatically cleared
        assertNull(vm.formatPainterStyle.value)

        // Double-tap locked Format Painter applies to multiple targets until cleared
        vm.updateSelection(src.id, TextRange(0, 6))
        vm.captureFormatPainter(persistent = true)
        assertTrue(vm.formatPainterPersistent.value)

        // Tap (collapsed cursor) on p3 -> applies BOTH char AND paragraph format
        vm.updateSelection(p3.id, TextRange(2))
        vm.applyFormatPainterToCurrentSelection(wholeParagraphIfCollapsed = true)

        val afterP3 = vm.doc.value.blocks.filterIsInstance<ParagraphBlock>()[2]
        assertEquals(TextAlignMode.RIGHT, afterP3.alignment)
        assertEquals(2.0f, afterP3.lineSpacing, 0.001f)
        assertEquals(12f, afterP3.spaceBeforePt, 0.001f)
        assertEquals(24f, afterP3.leftIndentPt, 0.001f)
        assertEquals(0xFFE8F1FBL, afterP3.shadingColorHex)
        assertTrue(afterP3.borders.bottom)
        assertEquals(ListType.BULLET, afterP3.listType)
        assertTrue(afterP3.runs.first().superscript)
        // Locked stays active
        assertNotNull(vm.formatPainterStyle.value)

        // Clear / Esc turns it off
        vm.clearFormatPainter()
        assertNull(vm.formatPainterStyle.value)
        assertFalse(vm.formatPainterPersistent.value)
    }

    @OptIn(ExperimentalTestApi::class)
    @Test
    fun `ribbon button disabled states keyboard shortcuts Esc Ctrl+Shift+C V and clipboard pane work in UI`() {
        val db = OfficeDatabase.getInstance(app)
        val fm = FontManager(app, db.customFontDao())
        val p1 = ParagraphBlock(
            alignment = TextAlignMode.CENTER,
            runs = listOf(TextRun(text = "StyledText", bold = true, colorHex = 0xFFB30B00))
        )
        val p2 = ParagraphBlock(runs = listOf(TextRun(text = "TargetLine")))
        vm.loadDocument(OfficeDocument(blocks = listOf(p1, p2)))

        var clipboardPaneOpened = 0
        var pasteSpecialOpened = 0

        composeRule.setContent {
            MaterialTheme {
                val doc by vm.doc.collectAsStateWithLifecycle()
                val selId by vm.selectedBlockId.collectAsStateWithLifecycle()
                val marks by vm.showFormattingMarks.collectAsStateWithLifecycle()
                val history by vm.clipboardHistory.collectAsStateWithLifecycle()
                val richKeys by vm.richClipboardKeys.collectAsStateWithLifecycle()
                var showPane by remember { mutableStateOf(false) }

                Column {
                    Row(
                        modifier = ModifierCompat
                    ) {
                        HomeRibbonGroups(
                            doc = doc,
                            para = doc.blocks.firstOrNull { it.id == selId } as? ParagraphBlock,
                            vm = vm,
                            showFormattingMarks = marks,
                            onOpenFontPicker = {},
                            onOpenClipboardHistory = {
                                clipboardPaneOpened++
                                showPane = true
                            },
                            onOpenPasteSpecial = { pasteSpecialOpened++ },
                            onOpenFindOnly = {},
                            onOpenFindReplace = {},
                            onOpenStyleGallery = {}
                        )
                    }
                    if (showPane) {
                        ClipboardPaneContent(
                            items = history,
                            richKeys = richKeys,
                            onPasteItem = { item ->
                                vm.pasteClipboardHistoryItem(item)
                                showPane = false
                            },
                            onDeleteItem = { vm.deleteClipboardHistoryItem(it) },
                            onClearAll = { vm.clearClipboardHistory() },
                            onClose = { showPane = false }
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
                        drawTool = DrawTool.NONE,
                        drawColorHex = 0xFF185ABD,
                        drawStrokeWidth = 4f,
                        onOpenEquationEditor = {}
                    )
                }
            }
        }

        // Initially: Cut, Copy, Paste, Paste Format are disabled
        composeRule.onNodeWithTag("btn_cut").assertIsNotEnabled()
        composeRule.onNodeWithTag("btn_copy").assertIsNotEnabled()
        composeRule.onNodeWithTag("btn_paste").assertIsNotEnabled()
        composeRule.onNodeWithTag("btn_paste_format").assertIsNotEnabled()

        // Selecting range enables Cut & Copy
        composeRule.runOnUiThread {
            vm.updateSelection(p1.id, TextRange(0, 6))
        }
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("btn_cut").assertIsEnabled()
        composeRule.onNodeWithTag("btn_copy").assertIsEnabled()

        // Click Copy -> enables Paste
        composeRule.onNodeWithTag("btn_copy").performScrollTo().performClick()
        composeRule.waitForIdle()
        assertEquals("Styled", vm.internalClipboard.value)
        composeRule.onNodeWithTag("btn_paste").assertIsEnabled()

        // Paste menu -> Paste Special...
        composeRule.onNodeWithTag("btn_paste_arrow").performScrollTo().performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("paste_option_special").performClick()
        composeRule.waitForIdle()
        assertEquals(1, pasteSpecialOpened)

        // Ctrl+Shift+C on p1, Esc on locked Format Painter, Ctrl+Shift+V on p2
        val p1Input = composeRule.onNodeWithTag("paragraph_input_${p1.id}")
        p1Input.requestFocus()
        composeRule.waitForIdle()
        p1Input.performKeyInput {
            keyDown(Key.CtrlLeft)
            keyDown(Key.ShiftLeft)
            pressKey(Key.C)
            keyUp(Key.ShiftLeft)
            keyUp(Key.CtrlLeft)
        }
        composeRule.waitForIdle()
        assertNotNull(vm.copiedFormatStyle.value)
        composeRule.onNodeWithTag("btn_paste_format").assertIsEnabled()

        // Double tap Format Painter -> Locked; then Esc cancels it
        composeRule.onNodeWithTag("btn_format_painter").performScrollTo().performTouchInput { doubleClick() }
        composeRule.waitForIdle()
        assertTrue(vm.formatPainterPersistent.value)
        p1Input.performKeyInput { pressKey(Key.Escape) }
        composeRule.waitForIdle()
        assertNull(vm.formatPainterStyle.value)

        // Paste Format onto p2 via button
        composeRule.runOnUiThread { vm.updateSelection(p2.id, TextRange(0, 10)) }
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("btn_paste_format").performScrollTo().performClick()
        composeRule.waitForIdle()
        val formattedP2 = vm.doc.value.blocks.filterIsInstance<ParagraphBlock>()[1]
        assertTrue(formattedP2.runs.first().bold)
        assertEquals(0xFFB30B00L, formattedP2.runs.first().colorHex)
        assertEquals(TextAlignMode.CENTER, formattedP2.alignment)

        // Open Clipboard Pane via group corner launcher icon
        composeRule.onNodeWithTag("btn_clipboard_launcher").performScrollTo().performClick()
        composeRule.waitForIdle()
        assertEquals(1, clipboardPaneOpened)

        // Clear All disables Paste
        composeRule.onNodeWithTag("btn_clipboard_clear_all").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("btn_paste").assertIsNotEnabled()
    }

    @Test
    fun `paste special dialog hides picture when no image and shows picture when image present`() {
        var chosenMode: PasteMode? = null
        var hasImageState by mutableStateOf(false)
        composeRule.setContent {
            MaterialTheme {
                PasteSpecialDialog(
                    hasHtml = true,
                    hasImage = hasImageState,
                    onConfirm = { chosenMode = it },
                    onDismiss = {}
                )
            }
        }
        composeRule.onNodeWithTag("paste_special_picture").assertDoesNotExist()
        composeRule.onNodeWithTag("paste_special_formatted").assertExists()
        composeRule.onNodeWithTag("paste_special_unformatted").assertExists()
        composeRule.onNodeWithTag("paste_special_html").assertExists()

        hasImageState = true
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("paste_special_picture").assertExists()
        composeRule.onNodeWithTag("paste_special_unformatted").performClick()
        composeRule.onNodeWithTag("btn_paste_special_ok").performClick()
        assertEquals(PasteMode.KEEP_TEXT_ONLY, chosenMode)
    }

    @Test
    fun `clipboard pane supports tapping item to paste and deleting individual item`() {
        val db = OfficeDatabase.getInstance(app)
        val item1 = com.example.deskoffice.data.local.ClipboardItemEntity(id = "clip_1", text = "FirstClip")
        val item2 = com.example.deskoffice.data.local.ClipboardItemEntity(id = "clip_2", text = "SecondClip")
        runBlocking {
            db.clipboardDao().insert(item1)
            db.clipboardDao().insert(item2)
        }
        val p = ParagraphBlock(runs = listOf(TextRun(text = "Base")))
        vm.loadDocument(OfficeDocument(blocks = listOf(p)))
        vm.updateSelection(p.id, TextRange(4))

        composeRule.setContent {
            MaterialTheme {
                val items by vm.clipboardHistory.collectAsStateWithLifecycle()
                val richKeys by vm.richClipboardKeys.collectAsStateWithLifecycle()
                ClipboardPaneContent(
                    items = items,
                    richKeys = richKeys,
                    onPasteItem = { vm.pasteClipboardHistoryItem(it) },
                    onDeleteItem = { vm.deleteClipboardHistoryItem(it) },
                    onClearAll = { vm.clearClipboardHistory() },
                    onClose = {}
                )
            }
        }
        composeRule.waitUntil(timeoutMillis = 3000) {
            composeRule.onAllNodesWithTag("clipboard_item_clip_1").fetchSemanticsNodes().isNotEmpty()
        }
        composeRule.onNodeWithTag("clipboard_item_clip_1").assertExists()
        composeRule.onNodeWithTag("clipboard_item_clip_2").assertExists()

        // Delete item 1
        composeRule.onNodeWithTag("btn_clipboard_delete_clip_1").performClick()
        composeRule.waitUntil(timeoutMillis = 3000) {
            composeRule.onAllNodesWithTag("clipboard_item_clip_1").fetchSemanticsNodes().isEmpty()
        }
        composeRule.onNodeWithTag("clipboard_item_clip_1").assertDoesNotExist()
        composeRule.onNodeWithTag("clipboard_item_clip_2").assertExists()

        // Tap item 2 to paste at cursor
        composeRule.onNodeWithTag("clipboard_item_clip_2").performClick()
        composeRule.waitForIdle()
        assertEquals("BaseSecondClip", vm.currentParagraph()!!.plainText())
    }
}

private val ModifierCompat: androidx.compose.ui.Modifier
    @androidx.compose.runtime.Composable
    get() = androidx.compose.ui.Modifier
        .fillMaxWidth()
        .horizontalScroll(rememberScrollState())
