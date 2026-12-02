package com.example

import android.app.Application
import androidx.compose.foundation.layout.Column
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.getValue
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.test.core.app.ApplicationProvider
import com.example.deskoffice.data.local.OfficeDatabase
import com.example.deskoffice.engine.fonts.FontManager
import com.example.deskoffice.model.*
import com.example.deskoffice.ui.viewmodel.WordEditorViewModel
import com.example.deskoffice.ui.word.WordRibbonBar
import com.example.deskoffice.ui.word.WordRibbonTabStrip
import com.tom_roush.pdfbox.android.PDFBoxResourceLoader
import org.junit.Assert.*
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class RibbonRestructureRobolectricTest {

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

    private fun mountRibbonHost() {
        composeRule.setContent {
            MaterialTheme {
                val doc by vm.doc.collectAsStateWithLifecycle()
                val activeTab by vm.activeTab.collectAsStateWithLifecycle()
                val selectedBlockId by vm.selectedBlockId.collectAsStateWithLifecycle()
                val isHeaderFooterActive by vm.isHeaderFooterActive.collectAsStateWithLifecycle()
                val showMarks by vm.showFormattingMarks.collectAsStateWithLifecycle()
                val showRuler by vm.showRuler.collectAsStateWithLifecycle()
                val showGridlines by vm.showGridlines.collectAsStateWithLifecycle()
                val showNavPane by vm.showNavigationPane.collectAsStateWithLifecycle()
                val multiPage by vm.multiPageView.collectAsStateWithLifecycle()

                val selectedBlock = doc.blocks.firstOrNull { it.id == selectedBlockId }
                val currentPara = selectedBlock as? ParagraphBlock
                    ?: doc.blocks.filterIsInstance<ParagraphBlock>().firstOrNull()

                Column {
                    WordRibbonTabStrip(
                        activeTab = activeTab,
                        selectedBlock = selectedBlock,
                        isBengaliUi = false,
                        isHeaderFooterActive = isHeaderFooterActive,
                        onSelectTab = { vm.selectTab(it) }
                    )
                    WordRibbonBar(
                        activeTab = activeTab,
                        doc = doc,
                        currentPara = currentPara,
                        selectedBlock = selectedBlock,
                        allFonts = fm.builtInFonts,
                        vm = vm,
                        showFormattingMarks = showMarks,
                        showRuler = showRuler,
                        showGridlines = showGridlines,
                        showNavPane = showNavPane,
                        multiPageView = multiPage,
                        isDarkTheme = false,
                        onOpenFontPicker = {},
                        onOpenFindOnly = {},
                        onOpenFindReplace = {},
                        onOpenStyleGallery = {},
                        onOpenTableDialog = {},
                        onPickImage = {},
                        onTakeCameraPhoto = {},
                        onOpenShapeGallery = {},
                        onOpenSmartArtGallery = {},
                        onOpenChartDialog = {},
                        onOpenEquationEditor = {},
                        onEditShapeText = {},
                        onOpenSymbolPicker = {},
                        onOpenExportSheet = {},
                        onOpenClipboardHistory = {},
                        onOpenHeaderFooterDialog = {},
                        onOpenHyperlinkDialog = {},
                        onOpenBookmarkDialog = {},
                        onOpenCrossReferenceDialog = {},
                        onOpenSignatureDialog = {},
                        onOpenDateTimeDialog = {},
                        onOpenWatermarkDialog = {},
                        onOpenCustomPageSizeDialog = {},
                        onOpenCitationDialog = {},
                        onOpenNoteDialog = {},
                        onOpenCommentDialog = {},
                        onOpenSpellDialog = {},
                        onOpenThesaurusDialog = {},
                        onOpenSecurityDialog = {},
                        onOpenVersionHistory = {},
                        onOpenHelpDialog = {},
                        onToggleDarkTheme = {},
                        onSaveDoc = {},
                        onPrintDoc = {},
                        fontManager = fm
                    )
                }
            }
        }
        composeRule.waitForIdle()
    }

    private fun assertTagsInLeftToRightOrder(tags: List<String>) {
        val leftPositions = tags.map { tag ->
            val node = composeRule.onNodeWithTag(tag)
            node.assertExists("Expected node with testTag '$tag' to exist")
            tag to node.fetchSemanticsNode().positionInRoot.x
        }
        for (i in 0 until leftPositions.size - 1) {
            val (curTag, curLeft) = leftPositions[i]
            val (nextTag, nextLeft) = leftPositions[i + 1]
            assertTrue(
                "Expected '$curTag' (x=$curLeft) to appear before '$nextTag' (x=$nextLeft)",
                curLeft < nextLeft
            )
        }
        tags.forEach { tag ->
            composeRule.onNodeWithTag(tag).performScrollTo()
        }
    }

    @Test
    fun `visible main tabs are strictly File Home Insert Layout Review View and hidden tabs are unreachable`() {
        assertEquals(
            listOf(
                RibbonTab.FILE,
                RibbonTab.HOME,
                RibbonTab.INSERT,
                RibbonTab.LAYOUT,
                RibbonTab.REVIEW,
                RibbonTab.VIEW
            ),
            RibbonTab.VISIBLE_MAIN_TABS
        )

        val para = ParagraphBlock(runs = listOf(TextRun(text = "Hello")))
        vm.loadDocument(
            OfficeDocument(
                blocks = listOf(para),
                customStyles = listOf(
                    CustomStyleDef("MyHeading", "Calibri", 16f, true, false, null, 6f)
                )
            )
        )
        mountRibbonHost()

        // Main visible tabs exist in exact left-to-right order
        assertTagsInLeftToRightOrder(
            listOf("tab_file", "tab_home", "tab_insert", "tab_layout", "tab_review", "tab_view")
        )

        // Removed tabs do not appear in the tab bar
        listOf("tab_draw", "tab_design", "tab_references", "tab_mailings", "tab_help").forEach { tag ->
            composeRule.onNodeWithTag(tag).assertDoesNotExist()
        }
        listOf("Draw", "Design", "References", "Mailings", "Help").forEach { label ->
            composeRule.onAllNodesWithText(label).assertCountEquals(0)
        }

        // Hidden tabs cannot be selected via ViewModel and do not crash
        listOf(
            RibbonTab.DRAW,
            RibbonTab.DESIGN,
            RibbonTab.REFERENCES,
            RibbonTab.MAILINGS,
            RibbonTab.HELP
        ).forEach { hidden ->
            vm.selectTab(hidden)
            assertEquals(RibbonTab.HOME, vm.activeTab.value)
        }

        // Custom styles preserved in document model for DOCX import/export
        assertEquals(1, vm.doc.value.customStyles.size)
        assertEquals("MyHeading", vm.doc.value.customStyles.first().name)
    }

    @Test
    fun `home tab renders Font Paragraph Editing Clipboard in order and removes Styles`() {
        val para = ParagraphBlock(runs = listOf(TextRun(text = "Sample")))
        vm.loadDocument(OfficeDocument(blocks = listOf(para)))
        mountRibbonHost()

        assertEquals(RibbonTab.HOME, vm.activeTab.value)

        assertTagsInLeftToRightOrder(
            listOf(
                "group_home_font",
                "group_home_paragraph",
                "group_home_editing",
                "group_home_clipboard"
            )
        )

        // Styles and Bengali Tools groups are removed from Home UI
        composeRule.onNodeWithTag("group_home_styles").assertDoesNotExist()
        composeRule.onAllNodesWithText("Styles").assertCountEquals(0)
        composeRule.onAllNodesWithText("Bengali Tools").assertCountEquals(0)

        // Dialog launcher corners exist on Font, Paragraph, Clipboard
        composeRule.onNodeWithTag("btn_font_launcher").assertExists()
        composeRule.onNodeWithTag("btn_paragraph_launcher").assertExists()
        composeRule.onNodeWithTag("btn_clipboard_launcher").assertExists()
    }

    @Test
    fun `insert layout review and view tabs show exact Phase 0 groups in order`() {
        val para = ParagraphBlock(runs = listOf(TextRun(text = "Sample")))
        vm.loadDocument(OfficeDocument(blocks = listOf(para)))
        mountRibbonHost()

        // Insert tab
        composeRule.onNodeWithTag("tab_insert").performScrollTo().performClick()
        composeRule.waitForIdle()
        assertEquals(RibbonTab.INSERT, vm.activeTab.value)
        assertTagsInLeftToRightOrder(
            listOf(
                "group_insert_pages",
                "group_insert_tables",
                "group_insert_illustrations",
                "group_insert_link",
                "group_insert_header_footer",
                "group_insert_watermark",
                "group_insert_page_border",
                "group_insert_text",
                "group_insert_symbols"
            )
        )
        composeRule.onNodeWithTag("group_insert_comments").assertDoesNotExist()

        // Layout tab
        composeRule.onNodeWithTag("tab_layout").performScrollTo().performClick()
        composeRule.waitForIdle()
        assertEquals(RibbonTab.LAYOUT, vm.activeTab.value)
        assertTagsInLeftToRightOrder(
            listOf(
                "group_layout_page_setup",
                "group_layout_paragraph",
                "group_layout_arrange",
                "group_layout_page_color",
                "group_layout_page_border"
            )
        )

        // Review tab
        composeRule.onNodeWithTag("tab_review").performScrollTo().performClick()
        composeRule.waitForIdle()
        assertEquals(RibbonTab.REVIEW, vm.activeTab.value)
        assertTagsInLeftToRightOrder(
            listOf(
                "group_review_proofing",
                "group_review_bengali_encoding",
                "group_review_protect"
            )
        )
        composeRule.onNodeWithTag("group_review_tracking_comments").assertDoesNotExist()

        // View tab
        composeRule.onNodeWithTag("tab_view").performScrollTo().performClick()
        composeRule.waitForIdle()
        assertEquals(RibbonTab.VIEW, vm.activeTab.value)
        assertTagsInLeftToRightOrder(
            listOf(
                "group_view_views",
                "group_view_show",
                "group_view_zoom_window"
            )
        )
    }

    @Test
    fun `selecting table shows Table Design and Table Layout contextual tabs with exact groups`() {
        val para = ParagraphBlock(runs = listOf(TextRun(text = "Intro")))
        val table = TableBlock(
            rows = listOf(
                TableRow(cells = listOf(TableCell(text = "A"), TableCell(text = "B"))),
                TableRow(cells = listOf(TableCell(text = "1"), TableCell(text = "2")))
            )
        )
        val img = ImageBlock(imagePath = "sample.png")
        val shape = ShapeBlock(shapeType = ShapeType.RECTANGLE, text = "Box")
        val eq = EquationBlock(latex = "E = mc^2")
        vm.loadDocument(OfficeDocument(blocks = listOf(para, table, img, shape, eq)))
        mountRibbonHost()

        // Initially paragraph selected -> no contextual tabs visible
        composeRule.onNodeWithTag("tab_table_design").assertDoesNotExist()
        composeRule.onNodeWithTag("tab_table_layout").assertDoesNotExist()
        composeRule.onNodeWithTag("tab_picture_format").assertDoesNotExist()
        composeRule.onNodeWithTag("tab_shape_format").assertDoesNotExist()
        composeRule.onNodeWithTag("tab_equation").assertDoesNotExist()
        composeRule.onNodeWithTag("tab_header_footer").assertDoesNotExist()

        // Select Table -> Table Design + Table Layout appear, active tab switches to TABLE_DESIGN
        composeRule.runOnUiThread { vm.selectTableCell(table.id, 0, 0) }
        composeRule.waitForIdle()
        assertEquals(RibbonTab.TABLE_DESIGN, vm.activeTab.value)
        composeRule.onNodeWithTag("tab_table_design").assertExists()
        composeRule.onNodeWithTag("tab_table_layout").assertExists()

        assertTagsInLeftToRightOrder(
            listOf(
                "group_table_design_table_style_options",
                "group_table_design_table_styles",
                "group_table_design_shading",
                "group_table_design_borders"
            )
        )

        // Switch to Table Layout
        composeRule.onNodeWithTag("tab_table_layout").performScrollTo().performClick()
        composeRule.waitForIdle()
        assertEquals(RibbonTab.TABLE_LAYOUT, vm.activeTab.value)
        assertTagsInLeftToRightOrder(
            listOf(
                "group_table_layout_table",
                "group_table_layout_draw",
                "group_table_layout_rows_columns",
                "group_table_layout_merge",
                "group_table_layout_cell_size",
                "group_table_layout_alignment",
                "group_table_layout_data"
            )
        )

        // Other contextual tabs stay relevant to selected object
        composeRule.runOnUiThread { vm.selectBlock(img.id) }
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("tab_picture_format").assertExists()
        composeRule.onNodeWithTag("tab_table_design").assertDoesNotExist()

        composeRule.runOnUiThread { vm.selectBlock(shape.id) }
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("tab_shape_format").assertExists()

        composeRule.runOnUiThread { vm.selectBlock(eq.id) }
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("tab_equation").assertExists()

        // Header & Footer contextual tab toggles cleanly
        composeRule.runOnUiThread {
            vm.selectBlock(para.id)
            vm.enterHeaderFooterMode()
        }
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("tab_header_footer").assertExists()
        composeRule.runOnUiThread { vm.exitHeaderFooterMode() }
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("tab_header_footer").assertDoesNotExist()
        assertEquals(RibbonTab.HOME, vm.activeTab.value)
    }
}
