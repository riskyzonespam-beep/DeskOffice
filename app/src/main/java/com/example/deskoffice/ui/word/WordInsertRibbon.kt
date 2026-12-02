package com.example.deskoffice.ui.word

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.NoteAdd
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import com.example.deskoffice.model.*
import com.example.deskoffice.ui.viewmodel.WordEditorViewModel

@Composable
fun InsertRibbonGroups(
    doc: OfficeDocument,
    vm: WordEditorViewModel,
    onOpenTableGallery: () -> Unit,
    onPickImage: () -> Unit,
    onTakeCameraPhoto: () -> Unit,
    onOpenShapeGallery: () -> Unit,
    onOpenSmartArtGallery: () -> Unit,
    onOpenChartDialog: () -> Unit,
    onOpenHyperlinkDialog: () -> Unit,
    onOpenBookmarkDialog: () -> Unit,
    onOpenCrossReferenceDialog: () -> Unit,
    onOpenHeaderFooterDialog: () -> Unit,
    onOpenWatermarkDialog: () -> Unit = {},
    onOpenSignatureDialog: () -> Unit,
    onOpenDateTimeDialog: () -> Unit,
    onOpenEquationEditor: (EquationBlock?) -> Unit,
    onOpenSymbolPicker: () -> Unit
) {
    val sec = doc.sections.firstOrNull() ?: DocumentSection()

    // --- 1. PAGES GROUP ---
    var showCoverMenu by remember { mutableStateOf(false) }
    RibbonGroup(label = "Pages", tabSlug = "insert") {
        Box {
            RibbonLargeButton(Icons.Default.Description, "Cover\nPage ▾", testTag = "insert_cover_page") {
                showCoverMenu = true
            }
            DropdownMenu(expanded = showCoverMenu, onDismissRequest = { showCoverMenu = false }) {
                listOf("Integral", "Facet", "Ion", "Austin", "Whisp", "Sideline").forEach { style ->
                    DropdownMenuItem(
                        text = { Text("$style Cover Page") },
                        onClick = { showCoverMenu = false; vm.prependCoverPage(style) }
                    )
                }
            }
        }
        RibbonLargeButton(Icons.AutoMirrored.Filled.NoteAdd, "Blank\nPage", testTag = "insert_blank_page") {
            vm.insertBlankPage()
        }
        RibbonLargeButton(Icons.Default.InsertPageBreak, "Page\nBreak", testTag = "insert_page_break") {
            vm.insertBlockAfterSelected(PageBreakBlock())
        }
    }

    // --- 2. TABLES GROUP ---
    RibbonGroup(label = "Tables", tabSlug = "insert") {
        RibbonLargeButton(Icons.Default.TableChart, "Table ▾", testTag = "insert_table_btn") {
            onOpenTableGallery()
        }
    }

    // --- 3. ILLUSTRATIONS GROUP ---
    var showPicMenu by remember { mutableStateOf(false) }
    RibbonGroup(label = "Illustrations", tabSlug = "insert") {
        Box {
            RibbonLargeButton(Icons.Default.Image, "Pictures ▾", testTag = "insert_picture_btn") {
                showPicMenu = true
            }
            DropdownMenu(expanded = showPicMenu, onDismissRequest = { showPicMenu = false }) {
                DropdownMenuItem(
                    text = { Text("This Device (Photo Picker)...") },
                    leadingIcon = { Icon(Icons.Default.PhotoLibrary, null) },
                    onClick = { showPicMenu = false; onPickImage() }
                )
                DropdownMenuItem(
                    text = { Text("Camera Capture...") },
                    leadingIcon = { Icon(Icons.Default.PhotoCamera, null) },
                    onClick = { showPicMenu = false; onTakeCameraPhoto() }
                )
            }
        }
        RibbonLargeButton(Icons.Default.Category, "Shapes ▾", testTag = "insert_shapes_btn") {
            onOpenShapeGallery()
        }
        RibbonLargeButton(Icons.Default.AccountTree, "SmartArt", testTag = "insert_smartart_btn") {
            onOpenSmartArtGallery()
        }
        RibbonLargeButton(Icons.Default.BarChart, "Chart", testTag = "insert_chart_btn") {
            onOpenChartDialog()
        }
    }

    // --- 4. LINK GROUP ---
    RibbonGroup(label = "Link", tabSlug = "insert") {
        RibbonLargeButton(Icons.Default.Link, "Link", testTag = "insert_link_btn") {
            onOpenHyperlinkDialog()
        }
        Column {
            RibbonSmallButton(Icons.Default.Bookmark, "Bookmark", testTag = "insert_bookmark_btn") {
                onOpenBookmarkDialog()
            }
            RibbonSmallButton(Icons.Default.CallMade, "Cross-ref", testTag = "insert_crossref_btn") {
                onOpenCrossReferenceDialog()
            }
        }
    }

    // --- 5. HEADER & FOOTER GROUP ---
    var showPageNumMenu by remember { mutableStateOf(false) }
    RibbonGroup(label = "Header & Footer", tabSlug = "insert") {
        RibbonLargeButton(Icons.Default.VerticalAlignTop, "Header", sec.headerText.isNotBlank()) {
            vm.enterHeaderFooterMode()
            onOpenHeaderFooterDialog()
        }
        RibbonLargeButton(Icons.Default.VerticalAlignBottom, "Footer", sec.footerText.isNotBlank()) {
            vm.enterHeaderFooterMode()
            onOpenHeaderFooterDialog()
        }
        Box {
            RibbonLargeButton(Icons.Default.Numbers, "Page #\n▾", sec.showPageNumbers, testTag = "insert_page_num_btn") {
                showPageNumMenu = true
            }
            DropdownMenu(expanded = showPageNumMenu, onDismissRequest = { showPageNumMenu = false }) {
                DropdownMenuItem(
                    text = { Text("Top of Page (${sec.pageNumberFormat})") },
                    onClick = { showPageNumMenu = false; vm.updatePageNumberConfig(true, "Top", sec.pageNumberFormat) }
                )
                DropdownMenuItem(
                    text = { Text("Bottom of Page (${sec.pageNumberFormat})") },
                    onClick = { showPageNumMenu = false; vm.updatePageNumberConfig(true, "Bottom", sec.pageNumberFormat) }
                )
                HorizontalDivider()
                listOf("1, 2, 3", "i, ii, iii", "A, B, C", "১, ২, ৩").forEach { fmt ->
                    DropdownMenuItem(
                        text = { Text("Format: $fmt") },
                        onClick = { showPageNumMenu = false; vm.updatePageNumberConfig(true, sec.pageNumberPosition, fmt) }
                    )
                }
                HorizontalDivider()
                DropdownMenuItem(
                    text = { Text("Remove Page Numbers") },
                    onClick = { showPageNumMenu = false; vm.updatePageNumberConfig(false, sec.pageNumberPosition, sec.pageNumberFormat) }
                )
            }
        }
    }

    // --- 6. WATERMARK GROUP ---
    RibbonGroup(label = "Watermark", tabSlug = "insert") {
        RibbonLargeButton(
            icon = Icons.Default.BrandingWatermark,
            label = "Watermark",
            selected = sec.watermark.enabled,
            testTag = "insert_watermark_btn"
        ) {
            onOpenWatermarkDialog()
        }
    }

    // --- 7. PAGE BORDER GROUP ---
    RibbonGroup(label = "Page Border", tabSlug = "insert") {
        RibbonLargeButton(
            icon = Icons.Default.BorderOuter,
            label = "Page\nBorders",
            selected = sec.pageBorder.enabled,
            testTag = "insert_page_border_btn"
        ) {
            vm.updatePrimarySection { it.copy(pageBorder = it.pageBorder.copy(enabled = !it.pageBorder.enabled)) }
        }
    }

    // --- 8. TEXT GROUP ---
    var showTextBoxMenu by remember { mutableStateOf(false) }
    var showQuickPartsMenu by remember { mutableStateOf(false) }
    var showWordArtMenu by remember { mutableStateOf(false) }
    var showDropCapMenu by remember { mutableStateOf(false) }

    RibbonGroup(label = "Text", tabSlug = "insert") {
        Box {
            RibbonLargeButton(Icons.Default.TextFields, "Text\nBox ▾", testTag = "insert_textbox_btn") {
                showTextBoxMenu = true
            }
            DropdownMenu(expanded = showTextBoxMenu, onDismissRequest = { showTextBoxMenu = false }) {
                DropdownMenuItem(
                    text = { Text("Simple Text Box") },
                    onClick = {
                        showTextBoxMenu = false
                        vm.insertBlockAfterSelected(ShapeBlock(shapeType = ShapeType.TEXT_BOX, text = "Simple Text Box — tap Edit Text to customize", fillColorHex = 0xFFFFFFFF, strokeColorHex = 0xFF8A8886))
                    }
                )
                DropdownMenuItem(
                    text = { Text("Austin Quote Sidebar") },
                    onClick = {
                        showTextBoxMenu = false
                        vm.insertBlockAfterSelected(ShapeBlock(shapeType = ShapeType.TEXT_BOX, text = "“Key highlight or pull quote.”", fillColorHex = 0xFFFFF4CE, strokeColorHex = 0xFF833C0C, widthPt = 260f, heightPt = 95f))
                    }
                )
                DropdownMenuItem(
                    text = { Text("Banded Callout Box") },
                    onClick = {
                        showTextBoxMenu = false
                        vm.insertBlockAfterSelected(ShapeBlock(shapeType = ShapeType.TEXT_BOX, text = "Important Notice / Summary", fillColorHex = 0xFFE8F1FB, strokeColorHex = 0xFF185ABD, widthPt = 280f, heightPt = 85f))
                    }
                )
            }
        }
        Column {
            Box {
                RibbonSmallButton(Icons.Default.AutoFixHigh, "Quick Parts ▾") { showQuickPartsMenu = true }
                DropdownMenu(expanded = showQuickPartsMenu, onDismissRequest = { showQuickPartsMenu = false }) {
                    DropdownMenuItem(text = { Text("Document Title Field") }, onClick = { showQuickPartsMenu = false; vm.insertQuickPart("Title") })
                    DropdownMenuItem(text = { Text("Word Count Field") }, onClick = { showQuickPartsMenu = false; vm.insertQuickPart("WordCount") })
                    DropdownMenuItem(text = { Text("Confidential Banner") }, onClick = { showQuickPartsMenu = false; vm.insertQuickPart("Confidential") })
                    DropdownMenuItem(text = { Text("Formal Salutation") }, onClick = { showQuickPartsMenu = false; vm.insertQuickPart("Salutation") })
                    DropdownMenuItem(text = { Text("বাংলা আবেদনপত্র (Patra Header)") }, onClick = { showQuickPartsMenu = false; vm.insertQuickPart("BengaliPatra") })
                }
            }
            Box {
                RibbonSmallButton(Icons.Default.FontDownload, "WordArt ▾") { showWordArtMenu = true }
                DropdownMenu(expanded = showWordArtMenu, onDismissRequest = { showWordArtMenu = false }) {
                    DropdownMenuItem(
                        text = { Text("Classic Word Blue") },
                        onClick = { showWordArtMenu = false; vm.insertBlockAfterSelected(ShapeBlock(shapeType = ShapeType.WORD_ART, text = "WordArt Heading", fillColorHex = 0xFFE8F1FB, strokeColorHex = 0xFF185ABD, widthPt = 290f, heightPt = 72f)) }
                    )
                    DropdownMenuItem(
                        text = { Text("Crimson Accent") },
                        onClick = { showWordArtMenu = false; vm.insertBlockAfterSelected(ShapeBlock(shapeType = ShapeType.WORD_ART, text = "Bold Showcase", fillColorHex = 0xFFFCE4E2, strokeColorHex = 0xFFB30B00, widthPt = 290f, heightPt = 72f)) }
                    )
                    DropdownMenuItem(
                        text = { Text("Emerald Gradient") },
                        onClick = { showWordArtMenu = false; vm.insertBlockAfterSelected(ShapeBlock(shapeType = ShapeType.WORD_ART, text = "Modern Title", fillColorHex = 0xFFE2EFDA, strokeColorHex = 0xFF107C10, widthPt = 290f, heightPt = 72f)) }
                    )
                }
            }
        }
        Column {
            Box {
                RibbonSmallButton(Icons.Default.FormatSize, "Drop Cap ▾") { showDropCapMenu = true }
                DropdownMenu(expanded = showDropCapMenu, onDismissRequest = { showDropCapMenu = false }) {
                    DropdownMenuItem(text = { Text("None") }, onClick = { showDropCapMenu = false; vm.setDropCap(false, false) })
                    DropdownMenuItem(text = { Text("Dropped") }, onClick = { showDropCapMenu = false; vm.setDropCap(true, false) })
                    DropdownMenuItem(text = { Text("In Margin") }, onClick = { showDropCapMenu = false; vm.setDropCap(true, true) })
                }
            }
            RibbonSmallButton(Icons.Default.Draw, "Signature") { onOpenSignatureDialog() }
        }
        RibbonLargeButton(Icons.Default.CalendarToday, "Date &\nTime", testTag = "insert_datetime_btn") {
            onOpenDateTimeDialog()
        }
    }

    // --- 9. SYMBOLS GROUP ---
    var showEquationMenu by remember { mutableStateOf(false) }
    var showSymbolQuickMenu by remember { mutableStateOf(false) }
    RibbonGroup(label = "Symbols", tabSlug = "insert") {
        Box {
            RibbonLargeButton(Icons.Default.Functions, "Equation\n▾", testTag = "insert_equation_btn") {
                showEquationMenu = true
            }
            DropdownMenu(expanded = showEquationMenu, onDismissRequest = { showEquationMenu = false }) {
                DropdownMenuItem(
                    text = { Text("Insert New Equation (LaTeX)...") },
                    leadingIcon = { Icon(Icons.Default.Functions, null) },
                    onClick = { showEquationMenu = false; onOpenEquationEditor(null) }
                )
                HorizontalDivider()
                listOf(
                    "Area of Circle" to "A = \\pi r^2",
                    "Pythagorean Theorem" to "a^2 + b^2 = c^2",
                    "Quadratic Formula" to "x = \\frac{-b \\pm \\sqrt{b^2 - 4ac}}{2a}",
                    "Binomial Theorem" to "(x+a)^n = \\sum_{k=0}^{n} \\binom{n}{k} x^k a^{n-k}",
                    "Euler's Identity" to "e^{i\\pi} + 1 = 0"
                ).forEach { (title, latex) ->
                    DropdownMenuItem(
                        text = { Text(title) },
                        onClick = { showEquationMenu = false; vm.insertEquation(latex) }
                    )
                }
            }
        }
        Box {
            RibbonLargeButton(Icons.Default.EmojiSymbols, "Symbol\n▾", testTag = "insert_symbol_btn") {
                showSymbolQuickMenu = true
            }
            DropdownMenu(expanded = showSymbolQuickMenu, onDismissRequest = { showSymbolQuickMenu = false }) {
                listOf("©", "®", "™", "±", "≠", "≤", "≥", "∞", "π", "Ω", "৳", "।").chunked(4).forEach { chunk ->
                    chunk.forEach { sym ->
                        DropdownMenuItem(
                            text = { Text("Insert  $sym") },
                            onClick = { showSymbolQuickMenu = false; vm.pasteText(sym) }
                        )
                    }
                }
                HorizontalDivider()
                DropdownMenuItem(
                    text = { Text("More Symbols...") },
                    leadingIcon = { Icon(Icons.Default.Apps, null) },
                    onClick = { showSymbolQuickMenu = false; onOpenSymbolPicker() }
                )
            }
        }
    }
}
