package com.example.deskoffice.ui.word

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.deskoffice.model.*
import com.example.ui.theme.WordBluePrimary
import com.example.ui.theme.WordBlueTint
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
fun InsertTableGalleryDialog(
    onInsertDimensions: (Int, Int) -> Unit,
    onQuickTable: (String) -> Unit,
    onConvertTextToTable: () -> Unit,
    onDismiss: () -> Unit
) {
    var selR by remember { mutableIntStateOf(3) }
    var selC by remember { mutableIntStateOf(3) }
    var customR by remember { mutableStateOf("4") }
    var customC by remember { mutableStateOf("3") }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Insert Table ($selR × $selC)") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.verticalScroll(rememberScrollState())) {
                Text("Tap grid size:", fontSize = 12.sp, fontWeight = FontWeight.Medium)
                Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                    for (r in 1..8) {
                        Row(horizontalArrangement = Arrangement.spacedBy(3.dp)) {
                            for (c in 1..8) {
                                val active = r <= selR && c <= selC
                                Box(
                                    modifier = Modifier
                                        .size(26.dp)
                                        .background(if (active) WordBlueTint else MaterialTheme.colorScheme.surface)
                                        .border(1.dp, if (active) WordBluePrimary else Color.Gray, RoundedCornerShape(2.dp))
                                        .clickable {
                                            selR = r
                                            selC = c
                                            customR = r.toString()
                                            customC = c.toString()
                                        }
                                )
                            }
                        }
                    }
                }
                Button(
                    onClick = { onInsertDimensions(selR, selC); onDismiss() },
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text("Insert ${selR}×${selC} Table")
                }
                HorizontalDivider()
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                    OutlinedTextField(value = customR, onValueChange = { customR = it }, label = { Text("Rows") }, singleLine = true, modifier = Modifier.weight(1f))
                    OutlinedTextField(value = customC, onValueChange = { customC = it }, label = { Text("Cols") }, singleLine = true, modifier = Modifier.weight(1f))
                    OutlinedButton(onClick = {
                        onInsertDimensions(customR.toIntOrNull() ?: 4, customC.toIntOrNull() ?: 3)
                        onDismiss()
                    }) { Text("Go") }
                }
                HorizontalDivider()
                Text("Quick Tables & Tools", fontSize = 12.sp, fontWeight = FontWeight.Medium)
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    AssistChip(onClick = { onQuickTable("Draw"); onDismiss() }, label = { Text("Draw 1×1") })
                    AssistChip(onClick = { onQuickTable("Calendar"); onDismiss() }, label = { Text("Calendar") })
                }
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    AssistChip(onClick = { onQuickTable("Comparison"); onDismiss() }, label = { Text("Comparison") })
                    AssistChip(onClick = { onQuickTable("Matrix"); onDismiss() }, label = { Text("Matrix") })
                    AssistChip(onClick = { onConvertTextToTable(); onDismiss() }, label = { Text("Text→Table") })
                }
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text("Close") } }
    )
}

@Composable
fun ShapesGalleryDialog(
    onSelectShape: (ShapeType) -> Unit,
    onDismiss: () -> Unit
) {
    val groups = listOf(
        "Rectangles & Lines" to listOf(ShapeType.RECTANGLE, ShapeType.ROUNDED_RECT, ShapeType.LINE),
        "Basic Shapes" to listOf(ShapeType.OVAL, ShapeType.TRIANGLE, ShapeType.STAR),
        "Arrows & Callouts" to listOf(ShapeType.ARROW_RIGHT, ShapeType.CALLOUT)
    )
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Shapes Gallery") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.verticalScroll(rememberScrollState())) {
                groups.forEach { (title, items) ->
                    Text(title, fontSize = 12.sp, fontWeight = FontWeight.Bold, color = WordBluePrimary)
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.fillMaxWidth()) {
                        items.forEach { st ->
                            OutlinedButton(
                                onClick = { onSelectShape(st); onDismiss() },
                                modifier = Modifier.weight(1f),
                                contentPadding = PaddingValues(horizontal = 6.dp, vertical = 8.dp)
                            ) {
                                Text(st.label, fontSize = 11.sp, maxLines = 1)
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
fun SmartArtGalleryDialog(
    onInsertSmartArt: (ShapeType, String) -> Unit,
    onDismiss: () -> Unit
) {
    var nodesText by remember { mutableStateOf("Step 1 -> Step 2 -> Step 3") }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Choose a SmartArt Graphic") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(
                    value = nodesText,
                    onValueChange = { nodesText = it },
                    label = { Text("Nodes (separated by ->)") },
                    modifier = Modifier.fillMaxWidth()
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button(
                        onClick = { onInsertSmartArt(ShapeType.SMART_ART_PROCESS, nodesText); onDismiss() },
                        modifier = Modifier.weight(1f)
                    ) { Text("Process") }
                    Button(
                        onClick = { onInsertSmartArt(ShapeType.SMART_ART_HIERARCHY, nodesText); onDismiss() },
                        modifier = Modifier.weight(1f)
                    ) { Text("Hierarchy") }
                }
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text("Cancel") } }
    )
}

@Composable
fun ChartCreatorDialog(
    initialShape: ShapeBlock? = null,
    onConfirm: (ShapeType, String, List<Pair<String, Float>>) -> Unit,
    onDismiss: () -> Unit
) {
    var selectedType by remember { mutableStateOf(initialShape?.shapeType ?: ShapeType.CHART_BAR) }
    var chartTitle by remember { mutableStateOf(initialShape?.text ?: "Quarterly Performance") }
    var rawPairs by remember {
        mutableStateOf(
            (initialShape?.chartData ?: listOf("Q1" to 42f, "Q2" to 68f, "Q3" to 55f, "Q4" to 89f))
                .joinToString(", ") { "${it.first}:${it.second.toInt()}" }
        )
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (initialShape == null) "Insert Chart" else "Edit Chart Data") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    listOf(
                        ShapeType.CHART_BAR to "Column/Bar",
                        ShapeType.CHART_LINE to "Line",
                        ShapeType.CHART_PIE to "Pie"
                    ).forEach { (type, lbl) ->
                        FilterChip(
                            selected = selectedType == type,
                            onClick = { selectedType = type },
                            label = { Text(lbl, fontSize = 11.sp) }
                        )
                    }
                }
                OutlinedTextField(value = chartTitle, onValueChange = { chartTitle = it }, label = { Text("Chart Title") }, singleLine = true)
                OutlinedTextField(
                    value = rawPairs,
                    onValueChange = { rawPairs = it },
                    label = { Text("Data (Label:Value, ...)") },
                    minLines = 2
                )
            }
        },
        confirmButton = {
            Button(onClick = {
                val parsed = rawPairs.split(",").mapNotNull { entry ->
                    val parts = entry.split(":").map { it.trim() }
                    val v = parts.getOrNull(1)?.toFloatOrNull()
                    if (parts.isNotEmpty() && parts[0].isNotBlank() && v != null) parts[0] to v else null
                }.ifEmpty { listOf("A" to 40f, "B" to 70f, "C" to 55f) }
                onConfirm(selectedType, chartTitle, parsed)
                onDismiss()
            }) { Text(if (initialShape == null) "Insert" else "Update") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } }
    )
}

@Composable
fun HyperlinkInsertDialog(
    bookmarks: List<BookmarkItem>,
    onConfirm: (String, String) -> Unit,
    onRemoveLink: () -> Unit,
    onDismiss: () -> Unit
) {
    var display by remember { mutableStateOf("") }
    var url by remember { mutableStateOf("https://") }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Insert Hyperlink") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(value = display, onValueChange = { display = it }, label = { Text("Text to display") }, singleLine = true)
                OutlinedTextField(value = url, onValueChange = { url = it }, label = { Text("Address / URL or #bookmark") }, singleLine = true)
                if (bookmarks.isNotEmpty()) {
                    Text("Place in This Document:", fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                        bookmarks.take(4).forEach { bm ->
                            AssistChip(onClick = {
                                if (display.isBlank()) display = bm.name
                                url = "#${bm.name}"
                            }, label = { Text(bm.name, fontSize = 10.sp) })
                        }
                    }
                }
            }
        },
        confirmButton = {
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                TextButton(onClick = { onRemoveLink(); onDismiss() }) { Text("Remove") }
                Button(onClick = { onConfirm(display, url); onDismiss() }) { Text("OK") }
            }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } }
    )
}

@Composable
fun BookmarkManagerDialog(
    bookmarks: List<BookmarkItem>,
    onAdd: (String) -> Unit,
    onJump: (BookmarkItem) -> Unit,
    onDelete: (String) -> Unit,
    onDismiss: () -> Unit
) {
    var name by remember { mutableStateOf("") }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Bookmark") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                    OutlinedTextField(value = name, onValueChange = { name = it }, label = { Text("Bookmark name") }, singleLine = true, modifier = Modifier.weight(1f))
                    Button(onClick = { if (name.isNotBlank()) { onAdd(name); name = "" } }) { Text("Add") }
                }
                HorizontalDivider()
                if (bookmarks.isEmpty()) {
                    Text("No bookmarks yet.", fontSize = 12.sp, color = Color.Gray)
                } else {
                    LazyColumn(modifier = Modifier.heightIn(max = 180.dp)) {
                        items(bookmarks, key = { it.id }) { bm ->
                            Row(
                                modifier = Modifier.fillMaxWidth().clickable { onJump(bm); onDismiss() }.padding(vertical = 6.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Text(bm.name, fontSize = 13.sp, color = WordBluePrimary, modifier = Modifier.weight(1f))
                                IconButton(onClick = { onDelete(bm.id) }, modifier = Modifier.size(24.dp)) {
                                    Icon(Icons.Default.Close, "Delete", modifier = Modifier.size(14.dp))
                                }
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
fun CrossReferenceDialog(
    doc: OfficeDocument,
    onInsertRef: (String) -> Unit,
    onDismiss: () -> Unit
) {
    val headings = doc.blocks.filterIsInstance<ParagraphBlock>().filter { it.styleName.startsWith("Heading") || it.styleName == "Title" }
    val equations = doc.blocks.filterIsInstance<EquationBlock>()
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Cross-reference") },
        text = {
            LazyColumn(modifier = Modifier.heightIn(max = 260.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                items(headings) { h ->
                    val label = "See \"${h.plainText()}\""
                    Text(label, modifier = Modifier.fillMaxWidth().clickable { onInsertRef(label); onDismiss() }.padding(8.dp), fontSize = 12.sp)
                    HorizontalDivider(thickness = 0.5.dp)
                }
                items(doc.bookmarks) { bm ->
                    val label = "See Bookmark [${bm.name}]"
                    Text(label, modifier = Modifier.fillMaxWidth().clickable { onInsertRef(label); onDismiss() }.padding(8.dp), fontSize = 12.sp)
                    HorizontalDivider(thickness = 0.5.dp)
                }
                items(equations) { eq ->
                    val label = "Equation (${eq.equationNumber ?: 1})"
                    Text(label, modifier = Modifier.fillMaxWidth().clickable { onInsertRef(label); onDismiss() }.padding(8.dp), fontSize = 12.sp)
                    HorizontalDivider(thickness = 0.5.dp)
                }
                items(doc.footnotes) { fn ->
                    val label = "Footnote [${fn.number}]"
                    Text(label, modifier = Modifier.fillMaxWidth().clickable { onInsertRef(label); onDismiss() }.padding(8.dp), fontSize = 12.sp)
                    HorizontalDivider(thickness = 0.5.dp)
                }
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text("Close") } }
    )
}

@Composable
fun HeaderFooterConfigDialog(
    section: DocumentSection,
    onSave: (String, String, String, String, Boolean) -> Unit,
    onDismiss: () -> Unit
) {
    var header by remember { mutableStateOf(section.headerText) }
    var footer by remember { mutableStateOf(section.footerText) }
    var firstHeader by remember { mutableStateOf(section.firstPageHeaderText) }
    var firstFooter by remember { mutableStateOf(section.firstPageFooterText) }
    var diffFirst by remember { mutableStateOf(section.differentFirstPage) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Header & Footer") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.verticalScroll(rememberScrollState())) {
                OutlinedTextField(value = header, onValueChange = { header = it }, label = { Text("Header Text") }, singleLine = true)
                OutlinedTextField(value = footer, onValueChange = { footer = it }, label = { Text("Footer Text") }, singleLine = true)
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Checkbox(checked = diffFirst, onCheckedChange = { diffFirst = it })
                    Text("Different First Page", fontSize = 12.sp)
                }
                if (diffFirst) {
                    OutlinedTextField(value = firstHeader, onValueChange = { firstHeader = it }, label = { Text("First Page Header") }, singleLine = true)
                    OutlinedTextField(value = firstFooter, onValueChange = { firstFooter = it }, label = { Text("First Page Footer") }, singleLine = true)
                }
            }
        },
        confirmButton = {
            Button(onClick = { onSave(header, footer, firstHeader, firstFooter, diffFirst); onDismiss() }) { Text("Apply") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } }
    )
}

@Composable
fun DateTimePickerDialog(
    onSelectFormat: (String, Boolean) -> Unit,
    onDismiss: () -> Unit
) {
    val now = remember { Date() }
    val patterns = listOf(
        Triple("dd/MM/yyyy", false, "Short Date"),
        Triple("EEEE, dd MMMM yyyy", false, "Full Date"),
        Triple("dd MMM yyyy, hh:mm a", false, "Date & Time"),
        Triple("yyyy-MM-dd", false, "ISO Date"),
        Triple("hh:mm a", false, "Time Only"),
        Triple("dd MMMM yyyy", true, "বাংলা তারিখ (Digits)")
    )
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Date and Time") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                patterns.forEach { (pat, bn, label) ->
                    val raw = SimpleDateFormat(pat, Locale.getDefault()).format(now)
                    val preview = if (!bn) raw else raw.map { ch -> if (ch in '0'..'9') "০১২৩৪৫৬৭৮৯"[ch - '0'] else ch }.joinToString("")
                    Row(
                        modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(4.dp)).clickable { onSelectFormat(pat, bn); onDismiss() }.padding(8.dp),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(preview, fontSize = 13.sp, fontWeight = FontWeight.Medium)
                        Text(label, fontSize = 10.sp, color = Color.Gray)
                    }
                    HorizontalDivider(thickness = 0.5.dp)
                }
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text("Cancel") } }
    )
}

@Composable
fun SignatureLineDialog(
    onInsert: (String, String, String) -> Unit,
    onDismiss: () -> Unit
) {
    var signer by remember { mutableStateOf("") }
    var role by remember { mutableStateOf("") }
    var email by remember { mutableStateOf("") }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Signature Setup") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(value = signer, onValueChange = { signer = it }, label = { Text("Suggested signer") }, singleLine = true)
                OutlinedTextField(value = role, onValueChange = { role = it }, label = { Text("Suggested signer's title") }, singleLine = true)
                OutlinedTextField(value = email, onValueChange = { email = it }, label = { Text("Email address (optional)") }, singleLine = true)
            }
        },
        confirmButton = {
            Button(onClick = { onInsert(signer, role, email); onDismiss() }) { Text("Insert") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } }
    )
}

@Composable
fun MoreStylesDialog(
    customStyles: List<CustomStyleDef>,
    currentStyle: String,
    onApplyStyle: (String) -> Unit,
    onCreateStyle: (String) -> Unit,
    onDismiss: () -> Unit
) {
    var newStyleName by remember { mutableStateOf("") }
    val allNames = (listOf(
        "Normal", "No Spacing", "Heading 1", "Heading 2", "Heading 3", "Heading 4",
        "Title", "Subtitle", "Subtle Emphasis", "Emphasis", "Intense Emphasis",
        "Strong", "Quote", "Intense Quote", "List Paragraph"
    ) + customStyles.map { it.name }).distinct()

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Styles Pane") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                    OutlinedTextField(
                        value = newStyleName,
                        onValueChange = { newStyleName = it },
                        label = { Text("Save current format as style") },
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                    Button(onClick = {
                        if (newStyleName.isNotBlank()) {
                            onCreateStyle(newStyleName)
                            onDismiss()
                        }
                    }) { Text("Create") }
                }
                HorizontalDivider()
                LazyColumn(modifier = Modifier.heightIn(max = 260.dp)) {
                    items(allNames) { st ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .background(if (st == currentStyle) WordBlueTint else Color.Transparent)
                                .clickable { onApplyStyle(st); onDismiss() }
                                .padding(horizontal = 8.dp, vertical = 7.dp),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text(st, fontSize = 13.sp, fontWeight = if (st == currentStyle) FontWeight.Bold else FontWeight.Normal)
                            if (customStyles.any { it.name == st }) Text("Custom", fontSize = 10.sp, color = WordBluePrimary)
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
fun FindOnlyDialog(
    onFindNext: (String) -> Unit,
    onDismiss: () -> Unit
) {
    var query by remember { mutableStateOf("") }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Find in Document") },
        text = {
            OutlinedTextField(value = query, onValueChange = { query = it }, label = { Text("Search text") }, singleLine = true, modifier = Modifier.fillMaxWidth())
        },
        confirmButton = {
            Button(onClick = { onFindNext(query) }) { Text("Find Next") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Close") } }
    )
}
