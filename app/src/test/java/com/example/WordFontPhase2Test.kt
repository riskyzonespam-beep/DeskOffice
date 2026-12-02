package com.example

import android.app.Application
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.getValue
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.text.TextRange
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.test.core.app.ApplicationProvider
import com.example.deskoffice.data.local.OfficeDatabase
import com.example.deskoffice.engine.editor.RunEditingEngine
import com.example.deskoffice.engine.editor.WordFontSizeSteps
import com.example.deskoffice.engine.fonts.FontManager
import com.example.deskoffice.engine.formats.DocumentSnapshotCodec
import com.example.deskoffice.engine.formats.DocxCodec
import com.example.deskoffice.model.*
import com.example.deskoffice.ui.viewmodel.FontDialogApplySpec
import com.example.deskoffice.ui.viewmodel.OfficeViewModel
import com.example.deskoffice.ui.viewmodel.WordEditorViewModel
import com.example.deskoffice.ui.word.WORD_HIGHLIGHT_COLORS
import com.example.deskoffice.ui.word.WordEditorScreen
import com.tom_roush.pdfbox.android.PDFBoxResourceLoader
import org.junit.Assert.*
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.File

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class WordFontPhase2Test {

    @get:Rule
    val composeRule = createComposeRule()

    private lateinit var app: Application
    private lateinit var vm: WordEditorViewModel
    private lateinit var fm: FontManager

    @Before
    fun setup() {
        app = ApplicationProvider.getApplicationContext()
        PDFBoxResourceLoader.init(app)
        val db = OfficeDatabase.getInstance(app)
        fm = FontManager(app, db.customFontDao())
        vm = WordEditorViewModel(app)
    }

    @Test
    fun `font size step table matches Word desktop grow and shrink steps`() {
        assertEquals(9f, WordFontSizeSteps.grow(8f))
        assertEquals(11f, WordFontSizeSteps.grow(10.5f))
        assertEquals(12f, WordFontSizeSteps.grow(11f))
        assertEquals(28f, WordFontSizeSteps.grow(26f))
        assertEquals(36f, WordFontSizeSteps.grow(28f))
        assertEquals(80f, WordFontSizeSteps.grow(72f))
        assertEquals(104f, WordFontSizeSteps.grow(96f))
        assertEquals(1638f, WordFontSizeSteps.grow(1635f))

        assertEquals(10f, WordFontSizeSteps.shrink(10.5f))
        assertEquals(10f, WordFontSizeSteps.shrink(11f))
        assertEquals(8f, WordFontSizeSteps.shrink(9f))
        assertEquals(7f, WordFontSizeSteps.shrink(8f))
        assertEquals(72f, WordFontSizeSteps.shrink(80f))
        assertEquals(1f, WordFontSizeSteps.shrink(1f))
        assertEquals(1638f, WordFontSizeSteps.clamp(2000f))
        assertEquals(1f, WordFontSizeSteps.clamp(0.5f))
    }

    @Test
    fun `change case handles sentence rules decimal dots standalone i and Bengali safely`() {
        assertEquals(
            "The value is 3.14. Next I'm sure I saw বাংলা ok!",
            RunEditingEngine.transformCaseString(
                "the value is 3.14. next I'm sure i saw বাংলা OK!",
                "Sentence"
            )
        )
        assertEquals(
            "hello world বাংলা",
            RunEditingEngine.transformCaseString("Hello WORLD বাংলা", "lower")
        )
        assertEquals(
            "HELLO WORLD বাংলা",
            RunEditingEngine.transformCaseString("Hello world বাংলা", "UPPER")
        )
        assertEquals(
            "Hello World বাংলা Test",
            RunEditingEngine.transformCaseString("hello WORLD বাংলা test", "Title")
        )
        assertEquals(
            "hELLO wORLD বাংলা",
            RunEditingEngine.transformCaseString("Hello World বাংলা", "tOGGLE")
        )

        val p = ParagraphBlock(
            runs = listOf(
                TextRun(text = "hello ", bold = true),
                TextRun(text = "world", italic = true)
            )
        )
        val cased = RunEditingEngine.applyCaseToRuns(p, 0, 11, "Title")
        assertEquals("Hello World", cased.plainText())
        assertTrue(cased.runs[0].bold)
        assertFalse(cased.runs[0].italic)
        assertTrue(cased.runs[1].italic)
        assertFalse(cased.runs[1].bold)
    }

    @Test
    fun `OpenType feature settings and effective spacing position helpers work accurately`() {
        val run = TextRun(
            fontSizePt = 12f,
            spacingType = CharacterSpacingType.EXPANDED,
            spacingByPt = 2f,
            positionType = CharacterPositionType.RAISED,
            positionByPt = 3f,
            kerningEnabled = true,
            kerningMinPt = 10f,
            ligatures = OpenTypeLigatures.ALL,
            numberSpacing = OpenTypeNumberSpacing.TABULAR,
            numberForms = OpenTypeNumberForms.OLD_STYLE,
            stylisticSet = 7,
            contextualAlternates = true
        )
        assertEquals(2f, run.effectiveSpacingPt(), 0.01f)
        assertEquals(3f, run.effectivePositionPt(), 0.01f)
        val features = run.buildOpenTypeFeatureSettings()!!
        assertTrue(features.contains("\"liga\" 1"))
        assertTrue(features.contains("\"clig\" 1"))
        assertTrue(features.contains("\"dlig\" 1"))
        assertTrue(features.contains("\"hlig\" 1"))
        assertTrue(features.contains("\"tnum\" 1"))
        assertTrue(features.contains("\"onum\" 1"))
        assertTrue(features.contains("\"ss07\" 1"))
        assertTrue(features.contains("\"calt\" 1"))
        assertTrue(features.contains("\"kern\" 1"))
    }

    @Test
    fun `mixed selection in Font dialog preserves untouched properties when OK is clicked`() {
        val p = ParagraphBlock(
            runs = listOf(
                TextRun(text = "BoldRed", bold = true, colorHex = 0xFFFF0000L, fontFamily = "Arial", fontSizePt = 12f),
                TextRun(text = "ItalicBlue", italic = true, colorHex = 0xFF0000FFL, fontFamily = "Georgia", fontSizePt = 16f)
            )
        )
        vm.loadDocument(OfficeDocument(blocks = listOf(p)))
        vm.updateSelection(p.id, TextRange(0, 17))

        val state = vm.selectionFormatState.value
        assertTrue(state.boldMixed)
        assertTrue(state.italicMixed)
        assertTrue(state.isColorMixed)
        assertNull(state.fontFamily)
        assertNull(state.fontSizePt)

        // Apply only spacing & underline without touching mixed fontFamily/bold/color
        vm.applyFontDialog(
            FontDialogApplySpec(
                underlineStyle = UnderlineStyle.DOT_DOT_DASH,
                spacingType = CharacterSpacingType.EXPANDED,
                spacingByPt = 2f
            )
        )

        val updated = vm.currentParagraph()!!
        assertEquals("Arial", updated.runs[0].fontFamily)
        assertTrue(updated.runs[0].bold)
        assertEquals(0xFFFF0000L, updated.runs[0].colorHex)
        assertEquals("Georgia", updated.runs[1].fontFamily)
        assertTrue(updated.runs[1].italic)
        assertEquals(0xFF0000FFL, updated.runs[1].colorHex)
        assertEquals(UnderlineStyle.DOT_DOT_DASH, updated.runs[0].effectiveUnderlineStyle())
        assertEquals(UnderlineStyle.DOT_DOT_DASH, updated.runs[1].effectiveUnderlineStyle())
        assertEquals(CharacterSpacingType.EXPANDED, updated.runs[0].spacingType)
        assertEquals(2f, updated.runs[0].spacingByPt, 0.01f)
    }

    @Test
    fun `docx and snapshot codecs round-trip all Phase 2 font advanced and highlight fields`() {
        val runs = mutableListOf(
            TextRun(
                text = "Acceptance",
                fontFamily = "Times New Roman",
                fontSizePt = 14f,
                bold = true,
                underlineStyle = UnderlineStyle.DOT_DOT_DASH,
                underlineColorHex = 0xFFCC2200L,
                doubleStrikethrough = true,
                textScalePercent = 120,
                spacingType = CharacterSpacingType.EXPANDED,
                spacingByPt = 2f,
                characterSpacingEm = 2f / 14f,
                positionType = CharacterPositionType.RAISED,
                positionByPt = 3f,
                baselineShiftPt = 3f,
                kerningEnabled = true,
                kerningMinPt = 10f,
                ligatures = OpenTypeLigatures.ALL,
                numberSpacing = OpenTypeNumberSpacing.TABULAR,
                numberForms = OpenTypeNumberForms.OLD_STYLE,
                stylisticSet = 12,
                contextualAlternates = true,
                textEffect = TextEffect.GLOW
            ),
            TextRun(
                text = "SecretNote",
                hidden = true
            )
        )
        WORD_HIGHLIGHT_COLORS.forEach { (name, hex) ->
            runs.add(TextRun(text = name, highlightHex = hex))
        }

        val doc = OfficeDocument(
            title = "Phase2Codec",
            blocks = listOf(ParagraphBlock(runs = runs))
        )

        // Snapshot JSON round-trip
        val json = DocumentSnapshotCodec.toJson(doc)
        val fromSnap = DocumentSnapshotCodec.fromJson(json)
        val snapRuns = (fromSnap.blocks.first() as ParagraphBlock).runs
        val snapAcc = snapRuns[0]
        assertEquals(120, snapAcc.textScalePercent)
        assertEquals(CharacterSpacingType.EXPANDED, snapAcc.spacingType)
        assertEquals(2f, snapAcc.spacingByPt, 0.01f)
        assertEquals(CharacterPositionType.RAISED, snapAcc.positionType)
        assertEquals(3f, snapAcc.positionByPt, 0.01f)
        assertTrue(snapAcc.kerningEnabled)
        assertEquals(10f, snapAcc.kerningMinPt!!, 0.01f)
        assertEquals(OpenTypeLigatures.ALL, snapAcc.ligatures)
        assertEquals(OpenTypeNumberSpacing.TABULAR, snapAcc.numberSpacing)
        assertEquals(OpenTypeNumberForms.OLD_STYLE, snapAcc.numberForms)
        assertEquals(12, snapAcc.stylisticSet)
        assertTrue(snapAcc.contextualAlternates)
        assertEquals(UnderlineStyle.DOT_DOT_DASH, snapAcc.effectiveUnderlineStyle())
        assertTrue(snapAcc.doubleStrikethrough)
        assertTrue(snapRuns[1].hidden)

        // DOCX OOXML ZIP round-trip
        val baos = ByteArrayOutputStream()
        DocxCodec.writeDocx(doc, baos)
        val tempMedia = File(app.cacheDir, "phase2_media_test").apply { mkdirs() }
        val fromDocx = DocxCodec.readDocx(ByteArrayInputStream(baos.toByteArray()), tempMedia, "Phase2Codec")
        val docxRuns = (fromDocx.blocks.first() as ParagraphBlock).runs
        val docxAcc = docxRuns[0]
        assertEquals("Times New Roman", docxAcc.fontFamily)
        assertEquals(14f, docxAcc.fontSizePt, 0.1f)
        assertEquals(120, docxAcc.textScalePercent)
        assertEquals(CharacterSpacingType.EXPANDED, docxAcc.spacingType)
        assertEquals(2f, docxAcc.spacingByPt, 0.1f)
        assertEquals(CharacterPositionType.RAISED, docxAcc.positionType)
        assertEquals(3f, docxAcc.positionByPt, 0.1f)
        assertTrue(docxAcc.kerningEnabled)
        assertEquals(10f, docxAcc.kerningMinPt!!, 0.1f)
        assertEquals(OpenTypeLigatures.ALL, docxAcc.ligatures)
        assertEquals(OpenTypeNumberSpacing.TABULAR, docxAcc.numberSpacing)
        assertEquals(OpenTypeNumberForms.OLD_STYLE, docxAcc.numberForms)
        assertEquals(12, docxAcc.stylisticSet)
        assertTrue(docxAcc.contextualAlternates)
        assertEquals(UnderlineStyle.DOT_DOT_DASH, docxAcc.effectiveUnderlineStyle())
        assertEquals(0xFFCC2200L, docxAcc.underlineColorHex)
        assertTrue(docxAcc.doubleStrikethrough)
        assertTrue(docxRuns[1].hidden)
        WORD_HIGHLIGHT_COLORS.forEachIndexed { idx, (_, hex) ->
            assertEquals(hex, docxRuns[2 + idx].highlightHex)
        }
    }

    @Test
    fun `highlight painter mode applies last highlight to selection and stops cleanly`() {
        val p = ParagraphBlock(runs = listOf(TextRun(text = "Alpha Beta Gamma")))
        vm.loadDocument(OfficeDocument(blocks = listOf(p)))
        vm.updateSelection(p.id, TextRange(0, 5))

        vm.applyHighlightColor(0xFF00FF00L)
        assertTrue(vm.highlightPainterMode.value)
        assertEquals(0xFF00FF00L, vm.currentParagraph()!!.runs[0].highlightHex)

        // Apply painter to a second range "Gamma" (11..16)
        vm.applyHighlightPainterIfActive(p.id, TextRange(11, 16))
        val runsAfter = vm.currentParagraph()!!.runs
        assertEquals("Alpha", runsAfter[0].text)
        assertEquals(0xFF00FF00L, runsAfter[0].highlightHex)
        assertNull(runsAfter[1].highlightHex)
        assertEquals("Gamma", runsAfter[2].text)
        assertEquals(0xFF00FF00L, runsAfter[2].highlightHex)

        vm.stopHighlighting()
        assertFalse(vm.highlightPainterMode.value)
    }

    @Test
    fun `ui acceptance test sets Spacing Expanded 2pt Scale 120pct Raised 3pt Ligatures All via Font dialog and persists to DOCX`() {
        val p = ParagraphBlock(runs = listOf(TextRun(text = "fi fl Typographic Preview")))
        val doc = OfficeDocument(id = "doc-p2-accept", title = "AcceptDoc", blocks = listOf(p))
        vm.loadDocument(doc)
        vm.updateSelection(p.id, TextRange(0, p.plainText().length))
        val officeVm = OfficeViewModel(app)

        composeRule.setContent {
            MaterialTheme {
                WordEditorScreen(
                    initialDocument = doc,
                    officeVm = officeVm,
                    allFonts = fm.builtInFonts,
                    fontManager = fm,
                    isDarkTheme = false,
                    isBengaliUi = false,
                    onBackHome = {},
                    wordVm = vm
                )
            }
        }
        composeRule.waitForIdle()
        composeRule.runOnIdle {
            vm.updateSelection(p.id, TextRange(0, p.plainText().length))
        }
        composeRule.waitForIdle()
        assertFalse("Selection should not be collapsed: ${vm.selection.value}", vm.selection.value.collapsed)

        // Verify Home Font group and Bengali integration live inside group_home_font (no extra group)
        composeRule.onNodeWithTag("group_home_font").assertExists()
        composeRule.onNodeWithTag("home_font_bengali_convert").assertExists()
        composeRule.onNodeWithTag("home_font_bengali_font").assertExists()
        composeRule.onNodeWithTag("group_home_styles").assertDoesNotExist()
        composeRule.onAllNodesWithText("Bengali Tools").assertCountEquals(0)

        // Test DOT_DOT_DASH in Underline dropdown
        composeRule.onNodeWithTag("btn_underline_arrow").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("underline_opt_dot_dot_dash").performScrollTo().performClick()
        composeRule.waitForIdle()
        assertEquals(
            UnderlineStyle.DOT_DOT_DASH,
            vm.currentParagraph()!!.runs.first().effectiveUnderlineStyle()
        )

        // Open Font Dialog via launcher
        composeRule.onNodeWithTag("btn_font_launcher").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("font_properties_dialog").assertExists()
        composeRule.onNodeWithTag("font_dialog_preview").assertExists()

        // Switch to Advanced tab
        composeRule.onNodeWithTag("tab_font_advanced").performClick()
        composeRule.waitForIdle()

        // Scale 120%
        composeRule.onNodeWithTag("input_dialog_scale").performScrollTo().performTextReplacement("120")

        // Spacing Expanded 2 pt
        composeRule.onNodeWithTag("chip_spacing_expanded").performScrollTo().performClick()
        composeRule.onNodeWithTag("input_dialog_spacing_pt").performScrollTo().performTextReplacement("2")

        // Position Raised 3 pt
        composeRule.onNodeWithTag("chip_position_raised").performScrollTo().performClick()
        composeRule.onNodeWithTag("input_dialog_position_pt").performScrollTo().performTextReplacement("3")

        // OpenType Ligatures All
        composeRule.onNodeWithTag("btn_dialog_ligatures").performScrollTo().performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("dialog_ligature_all").performClick()
        composeRule.waitForIdle()

        // Preview remains visible on Advanced tab
        composeRule.onNodeWithTag("font_dialog_preview").performScrollTo().assertExists()

        // Confirm OK
        composeRule.onNodeWithTag("btn_font_dialog_ok").performClick()
        composeRule.waitForIdle()

        val appliedRun = vm.currentParagraph()!!.runs.first()
        assertEquals(120, appliedRun.textScalePercent)
        assertEquals(CharacterSpacingType.EXPANDED, appliedRun.spacingType)
        assertEquals(2f, appliedRun.spacingByPt, 0.01f)
        assertEquals(CharacterPositionType.RAISED, appliedRun.positionType)
        assertEquals(3f, appliedRun.positionByPt, 0.01f)
        assertEquals(OpenTypeLigatures.ALL, appliedRun.ligatures)

        // Verify persistence after save/reload through DOCX and Snapshot JSON
        val baos = ByteArrayOutputStream()
        DocxCodec.writeDocx(vm.doc.value, baos)
        val reloadedDocx = DocxCodec.readDocx(
            ByteArrayInputStream(baos.toByteArray()),
            File(app.cacheDir, "accept_reload").apply { mkdirs() },
            "AcceptDoc"
        )
        val reloadedRun = (reloadedDocx.blocks.first() as ParagraphBlock).runs.first()
        assertEquals(120, reloadedRun.textScalePercent)
        assertEquals(CharacterSpacingType.EXPANDED, reloadedRun.spacingType)
        assertEquals(2f, reloadedRun.spacingByPt, 0.1f)
        assertEquals(CharacterPositionType.RAISED, reloadedRun.positionType)
        assertEquals(3f, reloadedRun.positionByPt, 0.1f)
        assertEquals(OpenTypeLigatures.ALL, reloadedRun.ligatures)
    }

    @Test
    fun `disabled states hold at size bounds empty paragraph and readOnly document`() {
        // Test max font size 1638 disables Grow, min size 1 disables Shrink, empty paragraph disables Change Case
        val pEmptyMax = ParagraphBlock(runs = listOf(TextRun(text = "", fontSizePt = 1638f)))
        val officeVm = OfficeViewModel(app)
        val doc = OfficeDocument(id = "doc-bounds", title = "Bounds", blocks = listOf(pEmptyMax))
        vm.loadDocument(doc)

        composeRule.setContent {
            MaterialTheme {
                WordEditorScreen(
                    initialDocument = doc,
                    officeVm = officeVm,
                    allFonts = fm.builtInFonts,
                    fontManager = fm,
                    isDarkTheme = false,
                    isBengaliUi = false,
                    onBackHome = {},
                    wordVm = vm
                )
            }
        }
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("btn_font_inc").assertIsNotEnabled()
        composeRule.onNodeWithTag("btn_font_dec").assertIsEnabled()
        composeRule.onNodeWithTag("btn_change_case").assertIsNotEnabled()

        // Switch to 1pt & read-only check
        vm.setFontSize(1f)
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("btn_font_dec").assertIsNotEnabled()
        composeRule.onNodeWithTag("btn_font_inc").assertIsEnabled()

        vm.toggleReadOnly()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("btn_bold").assertIsNotEnabled()
        composeRule.onNodeWithTag("btn_font_launcher").assertIsNotEnabled()
    }
}
