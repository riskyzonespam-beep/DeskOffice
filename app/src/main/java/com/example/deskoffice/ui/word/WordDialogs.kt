package com.example.deskoffice.ui.word

import android.graphics.Paint
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.ContentPaste
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.DeleteSweep
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.deskoffice.data.local.ClipboardItemEntity
import com.example.deskoffice.data.local.DocumentVersionEntity
import com.example.deskoffice.engine.fonts.FontManager
import com.example.deskoffice.engine.fonts.OfficeFontDescriptor
import com.example.deskoffice.engine.math.MathEquationEngine
import com.example.deskoffice.engine.review.OfflineSpellChecker
import com.example.deskoffice.engine.review.SpellIssue
import com.example.deskoffice.model.DocumentFormat
import com.example.deskoffice.model.PageSize
import com.example.deskoffice.model.PasteMode
import com.example.ui.theme.WordBluePrimary
import com.example.ui.theme.WordBlueTint

@Composable
fun EquationEditorDialog(
    initialLatex: String,
    onDismiss: () -> Unit,
    onConfirm: (String) -> Unit
) {
    var latex by remember { mutableStateOf(initialLatex) }
    val presets = listOf(
        "Fraction" to "\\frac{a}{b}",
        "Quadratic" to "\\frac{-b \\pm \\sqrt{b^2 - 4ac}}{2a}",
        "Cube Root" to "\\sqrt[3]{x^2 + y^2}",
        "Integral" to "\\int_{0}^{\\infty} e^{-x} dx",
        "Double Int" to "\\iint_{D} f(x,y) dx dy",
        "Sum" to "\\sum_{i=1}^{n} i^2",
        "Limit" to "\\lim_{x \\to 0} \\frac{\\sin x}{x}",
        "Matrix" to "\\begin{pmatrix} a & b \\\\ c & d \\end{pmatrix}",
        "Det" to "\\begin{vmatrix} 1 & 0 \\\\ 0 & 1 \\end{vmatrix}"
    )

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Mathematical Equation Editor (LaTeX)") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("Live Preview:", fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Surface(
                    color = Color.White,
                    border = androidx.compose.foundation.BorderStroke(1.dp, Color.LightGray),
                    modifier = Modifier.fillMaxWidth().height(90.dp)
                ) {
                    val node = remember(latex) { MathEquationEngine.parse(latex) }
                    Canvas(modifier = Modifier.fillMaxSize()) {
                        drawContext.canvas.nativeCanvas.let { nc ->
                            val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                                color = android.graphics.Color.BLACK
                                textSize = 36f
                            }
                            val m = MathEquationEngine.measure(node, 36f, paint)
                            val x = ((size.width - m.width) / 2f).coerceAtLeast(10f)
                            val y = (size.height + m.ascent - m.descent) / 2f
                            MathEquationEngine.draw(nc, node, x, y, 36f, paint)
                        }
                    }
                }

                Row(modifier = Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    presets.forEach { (label, code) ->
                        AssistChip(onClick = { latex = code }, label = { Text(label, fontSize = 10.sp) })
                    }
                }

                OutlinedTextField(
                    value = latex,
                    onValueChange = { latex = it },
                    label = { Text("LaTeX Expression") },
                    modifier = Modifier.fillMaxWidth(),
                    minLines = 2
                )
            }
        },
        confirmButton = {
            Button(onClick = { onConfirm(latex) }) { Text("Insert / Update") }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        }
    )
}

@Composable
fun FontPickerDialog(
    fonts: List<OfficeFontDescriptor>,
    currentFont: String,
    fontManager: FontManager,
    onImportCustomFont: () -> Unit,
    onSelectFont: (OfficeFontDescriptor) -> Unit,
    onDismiss: () -> Unit
) {
    var query by remember { mutableStateOf("") }
    val filtered = fonts.filter { it.displayName.contains(query, ignoreCase = true) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                Text("Font Library (${fonts.size})")
                TextButton(onClick = onImportCustomFont) { Text("+ Import TTF/OTF") }
            }
        },
        text = {
            Column(modifier = Modifier.height(360.dp)) {
                OutlinedTextField(
                    value = query,
                    onValueChange = { query = it },
                    label = { Text("Search Bengali & English fonts") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                Spacer(Modifier.height(6.dp))
                LazyColumn(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    items(filtered, key = { it.id }) { font ->
                        val ff = remember(font.id) { fontManager.resolveComposeFontFamily(font.displayName, fonts) }
                        val selected = font.displayName.equals(currentFont, ignoreCase = true)
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .background(if (selected) WordBluePrimary.copy(alpha = 0.12f) else Color.Transparent, RoundedCornerShape(6.dp))
                                .clickable { onSelectFont(font) }
                                .padding(8.dp)
                        ) {
                            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                Text(font.displayName, fontWeight = FontWeight.SemiBold, fontSize = 13.sp)
                                Text(font.category.label, fontSize = 10.sp, color = WordBluePrimary)
                            }
                            Text(
                                text = if (font.supportsBengali) "আমার সোনার বাংলা • Sample 123" else "The quick brown fox 0123456789",
                                fontFamily = ff,
                                fontSize = 13.sp
                            )
                        }
                        HorizontalDivider(thickness = 0.5.dp)
                    }
                }
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text("Close") } }
    )
}

@Composable
fun FindReplaceDialog(
    onFindReplace: (String, String, Boolean) -> Unit,
    onDismiss: () -> Unit
) {
    var find by remember { mutableStateOf("") }
    var replace by remember { mutableStateOf("") }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Find and Replace") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(value = find, onValueChange = { find = it }, label = { Text("Find text") }, singleLine = true)
                OutlinedTextField(value = replace, onValueChange = { replace = it }, label = { Text("Replace with") }, singleLine = true)
            }
        },
        confirmButton = {
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                OutlinedButton(onClick = { onFindReplace(find, replace, false) }) { Text("Replace Next") }
                Button(onClick = { onFindReplace(find, replace, true); onDismiss() }) { Text("Replace All") }
            }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } }
    )
}

@Composable
fun InsertTableDialog(
    onConfirm: (Int, Int) -> Unit,
    onDismiss: () -> Unit
) {
    var rows by remember { mutableStateOf("4") }
    var cols by remember { mutableStateOf("3") }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Insert Table") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(value = rows, onValueChange = { rows = it }, label = { Text("Rows (1-20)") }, singleLine = true)
                OutlinedTextField(value = cols, onValueChange = { cols = it }, label = { Text("Columns (1-10)") }, singleLine = true)
            }
        },
        confirmButton = {
            Button(onClick = { onConfirm(rows.toIntOrNull() ?: 4, cols.toIntOrNull() ?: 3); onDismiss() }) { Text("Insert") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } }
    )
}

@Composable
fun SymbolPickerDialog(
    onInsertSymbol: (String) -> Unit,
    onDismiss: () -> Unit
) {
    val symbols = listOf(
        "α", "β", "γ", "δ", "θ", "λ", "μ", "π", "σ", "φ", "ω", "Ω", "Σ", "Δ",
        "±", "×", "÷", "≠", "≤", "≥", "≈", "∞", "√", "∫", "∂", "∇", "∀", "∃", "∈", "⊂", "∪", "∩", "→", "⇒",
        "©", "®", "™", "°", "•", "—", "–", "…", "§", "¶", "৳", "।", "॥", "ঃ", "ঁ", "ং", "ৎ"
    )
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Symbols, Greek & Bengali Characters") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                symbols.chunked(7).forEach { row ->
                    Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                        row.forEach { sym ->
                            Box(
                                modifier = Modifier
                                    .size(36.dp)
                                    .border(1.dp, Color.LightGray, RoundedCornerShape(4.dp))
                                    .clickable { onInsertSymbol(sym); onDismiss() },
                                contentAlignment = Alignment.Center
                            ) {
                                Text(sym, fontSize = 15.sp)
                            }
                        }
                    }
                }
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text("Close") } }
    )
}

@Composable
fun ExportFormatDialog(
    onExport: (DocumentFormat, Boolean) -> Unit,
    onDismiss: () -> Unit
) {
    val formats = listOf(DocumentFormat.DOCX, DocumentFormat.PDF, DocumentFormat.RTF, DocumentFormat.TXT, DocumentFormat.ODT, DocumentFormat.HTML, DocumentFormat.DOTX)
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Export / Share Document") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                formats.forEach { fmt ->
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(vertical = 2.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(fmt.label, fontSize = 13.sp, modifier = Modifier.weight(1f))
                        TextButton(onClick = { onExport(fmt, false); onDismiss() }) { Text("Save") }
                        TextButton(onClick = { onExport(fmt, true); onDismiss() }) { Text("Share") }
                    }
                }
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text("Close") } }
    )
}

@Composable
fun PageSizePickerDialog(
    currentSize: PageSize,
    onSelect: (PageSize, Float, Float) -> Unit,
    onDismiss: () -> Unit
) {
    var customW by remember { mutableStateOf("595") }
    var customH by remember { mutableStateOf("842") }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Select Page Size") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                PageSize.entries.filter { it != PageSize.CUSTOM }.forEach { sz ->
                    Row(
                        modifier = Modifier.fillMaxWidth().clickable { onSelect(sz, sz.widthPt, sz.heightPt); onDismiss() }.padding(8.dp),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(sz.label, fontWeight = if (sz == currentSize) FontWeight.Bold else FontWeight.Normal)
                        Text("${sz.widthPt.toInt()} × ${sz.heightPt.toInt()} pt", fontSize = 11.sp, color = Color.Gray)
                    }
                }
                HorizontalDivider()
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                    OutlinedTextField(value = customW, onValueChange = { customW = it }, label = { Text("W pt") }, modifier = Modifier.weight(1f))
                    OutlinedTextField(value = customH, onValueChange = { customH = it }, label = { Text("H pt") }, modifier = Modifier.weight(1f))
                    Button(onClick = {
                        onSelect(PageSize.CUSTOM, customW.toFloatOrNull() ?: 595f, customH.toFloatOrNull() ?: 842f)
                        onDismiss()
                    }) { Text("Set") }
                }
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text("Close") } }
    )
}

@Composable
fun SpellAndThesaurusDialog(
    issues: List<SpellIssue>,
    onApplyFix: (SpellIssue, String) -> Unit,
    onDismiss: () -> Unit
) {
    var thesaurusWord by remember { mutableStateOf("") }
    val synonyms = remember(thesaurusWord) { OfflineSpellChecker.lookupSynonyms(thesaurusWord) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Spelling, Grammar & Thesaurus") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                if (issues.isEmpty()) {
                    Text("No spelling or grammar issues found.", color = Color(0xFF107C10), fontWeight = FontWeight.Medium)
                } else {
                    issues.take(5).forEach { issue ->
                        Surface(color = Color(0xFFFFF4CE), modifier = Modifier.fillMaxWidth()) {
                            Column(modifier = Modifier.padding(8.dp)) {
                                Text(issue.message, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                    issue.suggestions.forEach { sug ->
                                        AssistChip(onClick = { onApplyFix(issue, sug) }, label = { Text("Fix: $sug") })
                                    }
                                }
                            }
                        }
                    }
                }
                HorizontalDivider()
                OutlinedTextField(
                    value = thesaurusWord,
                    onValueChange = { thesaurusWord = it },
                    label = { Text("Thesaurus lookup (e.g. good, important, সুন্দর)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                if (synonyms.isNotEmpty()) {
                    Text("Synonyms: ${synonyms.joinToString(", ")}", fontSize = 12.sp, color = WordBluePrimary)
                }
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text("Close") } }
    )
}

@Composable
fun PasteSpecialDialog(
    hasHtml: Boolean,
    hasImage: Boolean,
    onConfirm: (PasteMode) -> Unit,
    onDismiss: () -> Unit
) {
    val options = buildList {
        add(Triple(PasteMode.KEEP_SOURCE, "Formatted Text (Source Formatting)", "paste_special_formatted"))
        add(Triple(PasteMode.KEEP_TEXT_ONLY, "Unformatted Text", "paste_special_unformatted"))
        if (hasImage) {
            add(Triple(PasteMode.PICTURE, "Picture (Image from Clipboard)", "paste_special_picture"))
        }
        add(Triple(PasteMode.HTML_FORMAT, if (hasHtml) "HTML Format (Clipboard)" else "HTML Format", "paste_special_html"))
    }
    var selected by remember { mutableStateOf(PasteMode.KEEP_SOURCE) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Paste Special") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text("As:", fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                options.forEach { (mode, label, tag) ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag(tag)
                            .clickable { selected = mode }
                            .padding(vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        RadioButton(
                            selected = selected == mode,
                            onClick = { selected = mode }
                        )
                        Spacer(Modifier.width(6.dp))
                        Text(label, fontSize = 13.sp)
                    }
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    onConfirm(selected)
                    onDismiss()
                },
                modifier = Modifier.testTag("btn_paste_special_ok")
            ) {
                Text("OK")
            }
        },
        dismissButton = {
            TextButton(
                onClick = onDismiss,
                modifier = Modifier.testTag("btn_paste_special_cancel")
            ) {
                Text("Cancel")
            }
        }
    )
}

@Composable
fun ClipboardPaneContent(
    items: List<ClipboardItemEntity>,
    richKeys: Set<String>,
    onPasteItem: (ClipboardItemEntity) -> Unit,
    onDeleteItem: (String) -> Unit,
    onClearAll: () -> Unit,
    onClose: () -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 10.dp)
            .navigationBarsPadding(),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column {
                Text("Office Clipboard", fontWeight = FontWeight.Bold, fontSize = 16.sp)
                Text(
                    "${items.size} item(s) • Tap an item to paste at cursor",
                    fontSize = 11.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            Row(horizontalArrangement = Arrangement.spacedBy(4.dp), verticalAlignment = Alignment.CenterVertically) {
                TextButton(
                    onClick = onClearAll,
                    enabled = items.isNotEmpty(),
                    modifier = Modifier.testTag("btn_clipboard_clear_all")
                ) {
                    Icon(Icons.Default.DeleteSweep, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("Clear All")
                }
                IconButton(
                    onClick = onClose,
                    modifier = Modifier.testTag("btn_clipboard_close")
                ) {
                    Icon(Icons.Default.Close, contentDescription = "Close Clipboard pane")
                }
            }
        }
        HorizontalDivider()
        if (items.isEmpty()) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = 28.dp),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    "Clipboard is empty. Cut or copy text to keep items here.",
                    fontSize = 12.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        } else {
            LazyColumn(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 120.dp, max = 340.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                items(items, key = { it.id }) { item ->
                    val isRich = richKeys.contains(item.text)
                    Surface(
                        shape = RoundedCornerShape(6.dp),
                        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f),
                        border = androidx.compose.foundation.BorderStroke(0.75.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.6f)),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("clipboard_item_${item.id}")
                            .clickable { onPasteItem(item) }
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(
                                Icons.Default.ContentPaste,
                                contentDescription = null,
                                tint = WordBluePrimary,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(Modifier.width(8.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = item.text,
                                    fontSize = 13.sp,
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis
                                )
                                if (isRich) {
                                    Surface(
                                        color = WordBlueTint,
                                        shape = RoundedCornerShape(4.dp),
                                        modifier = Modifier.padding(top = 3.dp)
                                    ) {
                                        Text(
                                            text = "Rich Format",
                                            fontSize = 9.sp,
                                            color = WordBluePrimary,
                                            modifier = Modifier.padding(horizontal = 5.dp, vertical = 1.dp)
                                        )
                                    }
                                }
                            }
                            IconButton(
                                onClick = { onDeleteItem(item.id) },
                                modifier = Modifier
                                    .size(36.dp)
                                    .testTag("btn_clipboard_delete_${item.id}")
                            ) {
                                Icon(
                                    Icons.Default.Delete,
                                    contentDescription = "Delete clipboard item",
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun ClipboardHistoryDialog(
    items: List<ClipboardItemEntity>,
    onPaste: (String) -> Unit,
    onDismiss: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Clipboard History") },
        text = {
            if (items.isEmpty()) {
                Text("Clipboard history is empty.")
            } else {
                LazyColumn(modifier = Modifier.heightIn(max = 260.dp)) {
                    items(items) { item ->
                        Text(
                            text = item.text,
                            maxLines = 2,
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { onPaste(item.text); onDismiss() }
                                .padding(vertical = 8.dp)
                        )
                        HorizontalDivider(thickness = 0.5.dp)
                    }
                }
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text("Close") } }
    )
}

@Composable
fun VersionHistoryDialog(
    versions: List<DocumentVersionEntity>,
    onRestore: (DocumentVersionEntity) -> Unit,
    onSaveSnapshot: (String) -> Unit,
    onDismiss: () -> Unit
) {
    var label by remember { mutableStateOf("Manual Checkpoint") }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Local Version History") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                    OutlinedTextField(value = label, onValueChange = { label = it }, label = { Text("Label") }, modifier = Modifier.weight(1f))
                    Button(onClick = { onSaveSnapshot(label) }) { Text("Save") }
                }
                if (versions.isEmpty()) {
                    Text("No saved versions yet.", fontSize = 12.sp, color = Color.Gray)
                } else {
                    versions.forEach { v ->
                        Row(
                            modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(v.label, fontSize = 12.sp)
                            TextButton(onClick = { onRestore(v); onDismiss() }) { Text("Restore") }
                        }
                    }
                }
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text("Close") } }
    )
}

@Composable
fun SimpleTextInputDialog(
    title: String,
    label: String,
    initialValue: String = "",
    onConfirm: (String) -> Unit,
    onDismiss: () -> Unit
) {
    var value by remember { mutableStateOf(initialValue) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = {
            OutlinedTextField(value = value, onValueChange = { value = it }, label = { Text(label) }, modifier = Modifier.fillMaxWidth())
        },
        confirmButton = {
            Button(onClick = { onConfirm(value); onDismiss() }) { Text("Apply") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } }
    )
}
