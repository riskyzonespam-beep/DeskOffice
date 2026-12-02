package com.example.deskoffice.ui.screens

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.deskoffice.engine.bengali.BengaliEncodingEngine
import com.example.deskoffice.engine.fonts.FontCategory
import com.example.deskoffice.engine.fonts.FontManager
import com.example.deskoffice.engine.fonts.OfficeFontDescriptor
import com.example.deskoffice.model.DocumentFormat
import com.example.deskoffice.model.OfficeDocument
import com.example.deskoffice.model.ParagraphBlock
import com.example.deskoffice.model.TextRun
import com.example.deskoffice.ui.viewmodel.OfficeViewModel
import com.example.ui.theme.WordBluePrimary
import kotlinx.coroutines.launch

@Composable
fun TemplatesGalleryScreen(
    vm: OfficeViewModel,
    onBack: () -> Unit
) {
    BackHandler { onBack() }
    val userTemplates by vm.userTemplates.collectAsStateWithLifecycle()
    val categories = remember { listOf("All") + vm.builtInTemplates.map { it.category }.distinct() }
    var selectedCat by remember { mutableStateOf("All") }

    val filtered = remember(selectedCat) {
        if (selectedCat == "All") vm.builtInTemplates else vm.builtInTemplates.filter { it.category == selectedCat }
    }

    Scaffold(
        topBar = {
            Surface(color = WordBluePrimary, contentColor = Color.White, modifier = Modifier.fillMaxWidth().statusBarsPadding()) {
                Row(modifier = Modifier.height(52.dp).padding(horizontal = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                    IconButton(onClick = onBack, modifier = Modifier.testTag("templates_back")) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, "Back", tint = Color.White)
                    }
                    Text("Document Templates (${vm.builtInTemplates.size + userTemplates.size})", fontWeight = FontWeight.Bold, fontSize = 16.sp)
                }
            }
        }
    ) { padding ->
        Column(modifier = Modifier.fillMaxSize().padding(padding).navigationBarsPadding()) {
            LazyRow(
                modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 8.dp),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                items(categories) { cat ->
                    FilterChip(
                        selected = cat == selectedCat,
                        onClick = { selectedCat = cat },
                        label = { Text(cat, fontSize = 11.sp) }
                    )
                }
            }

            if (userTemplates.isNotEmpty()) {
                Text("My Saved Templates", fontWeight = FontWeight.Bold, fontSize = 13.sp, modifier = Modifier.padding(horizontal = 12.dp, vertical = 4.dp))
                LazyRow(
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    items(userTemplates, key = { it.id }) { tpl ->
                        ElevatedCard(
                            modifier = Modifier.width(150.dp).clickable { vm.openUserTemplate(tpl) }
                        ) {
                            Column(modifier = Modifier.padding(10.dp)) {
                                Text(tpl.title, fontWeight = FontWeight.SemiBold, fontSize = 13.sp, maxLines = 1)
                                Text(tpl.category, fontSize = 11.sp, color = WordBluePrimary)
                            }
                        }
                    }
                }
                Spacer(Modifier.height(8.dp))
            }

            LazyVerticalGrid(
                columns = GridCells.Adaptive(minSize = 165.dp),
                contentPadding = PaddingValues(12.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                modifier = Modifier.weight(1f)
            ) {
                items(filtered, key = { it.id }) { spec ->
                    ElevatedCard(
                        modifier = Modifier
                            .testTag("template_${spec.id}")
                            .fillMaxWidth()
                            .clickable { vm.createFromBuiltInTemplate(spec) }
                    ) {
                        Column(modifier = Modifier.padding(12.dp)) {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(6.dp)
                                    .background(Color(spec.accentColorHex), RoundedCornerShape(3.dp))
                            )
                            Spacer(Modifier.height(8.dp))
                            Text(spec.category, fontSize = 10.sp, fontWeight = FontWeight.Bold, color = Color(spec.accentColorHex))
                            Text(spec.title, fontWeight = FontWeight.SemiBold, fontSize = 14.sp, maxLines = 1)
                            Spacer(Modifier.height(4.dp))
                            Text(spec.description, fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 2)
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun FontManagerScreen(
    vm: OfficeViewModel,
    fontManager: FontManager,
    allFonts: List<OfficeFontDescriptor>,
    onBack: () -> Unit
) {
    BackHandler { onBack() }
    val scope = rememberCoroutineScope()
    var search by remember { mutableStateOf("") }
    var category by remember { mutableStateOf(FontCategory.ALL) }
    var previewSampleBn by remember { mutableStateOf("আমার সোনার বাংলা — যুক্তাক্ষর: ক্ষ, জ্ঞ, ত্ত, শ্র, ১২৩") }
    var previewSampleEn by remember { mutableStateOf("The quick brown fox jumps over the lazy dog 0123456789") }

    val fontPicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        uri?.let { vm.importCustomFont(it) }
    }

    val filtered = remember(allFonts, search, category) {
        allFonts.filter { font ->
            val matchCat = when (category) {
                FontCategory.ALL -> true
                FontCategory.FAVORITES -> font.isFavorite
                FontCategory.RECENT -> font.lastUsedAt > 0L
                else -> font.category == category
            }
            matchCat && font.displayName.contains(search, ignoreCase = true)
        }
    }

    Scaffold(
        topBar = {
            Surface(color = Color(0xFF038387), contentColor = Color.White, modifier = Modifier.fillMaxWidth().statusBarsPadding()) {
                Row(modifier = Modifier.height(52.dp).padding(horizontal = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                    IconButton(onClick = onBack, modifier = Modifier.testTag("fonts_back")) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, "Back", tint = Color.White)
                    }
                    Text("Bengali & English Font Manager", fontWeight = FontWeight.Bold, fontSize = 15.sp, modifier = Modifier.weight(1f))
                    TextButton(onClick = { fontPicker.launch(arrayOf("*/*")) }, modifier = Modifier.testTag("import_font_btn")) {
                        Text("+ Import TTF/OTF", color = Color.White, fontWeight = FontWeight.Bold)
                    }
                }
            }
        }
    ) { padding ->
        Column(modifier = Modifier.fillMaxSize().padding(padding).padding(12.dp).navigationBarsPadding()) {
            OutlinedTextField(
                value = search,
                onValueChange = { search = it },
                label = { Text("Search fonts (SolaimanLipi, Calibri, Custom...)") },
                leadingIcon = { Icon(Icons.Default.Search, "Search") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )
            Spacer(Modifier.height(6.dp))
            LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                items(FontCategory.entries) { cat ->
                    FilterChip(selected = cat == category, onClick = { category = cat }, label = { Text(cat.label, fontSize = 11.sp) })
                }
            }
            Spacer(Modifier.height(6.dp))
            OutlinedTextField(
                value = previewSampleBn,
                onValueChange = { previewSampleBn = it },
                label = { Text("Live Preview Text") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )
            Spacer(Modifier.height(8.dp))

            LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.weight(1f)) {
                items(filtered, key = { it.id }) { font ->
                    val ff = remember(font.id, font.customFilePath) {
                        fontManager.resolveComposeFontFamily(font.displayName, allFonts)
                    }
                    ElevatedCard(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { scope.launch { fontManager.markFontUsed(font) } }
                    ) {
                        Column(modifier = Modifier.padding(12.dp)) {
                            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(font.displayName, fontWeight = FontWeight.Bold, fontSize = 15.sp)
                                    Text("${font.category.label} • ${font.format} • ${font.license}", fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                }
                                IconButton(onClick = { scope.launch { fontManager.toggleFavorite(font) } }) {
                                    Icon(
                                        if (font.isFavorite) Icons.Default.Star else Icons.Default.StarBorder,
                                        "Favorite",
                                        tint = if (font.isFavorite) Color(0xFFFFB900) else MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                                if (!font.isBuiltIn) {
                                    IconButton(onClick = { scope.launch { fontManager.removeCustomFont(font) } }) {
                                        Icon(Icons.Default.Delete, "Remove Font", tint = Color(0xFFB30B00))
                                    }
                                }
                            }
                            Spacer(Modifier.height(6.dp))
                            Text(
                                text = if (font.supportsBengali) previewSampleBn else previewSampleEn,
                                fontFamily = ff,
                                fontSize = 16.sp
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun BengaliConverterScreen(
    vm: OfficeViewModel,
    onBack: () -> Unit
) {
    BackHandler { onBack() }
    val context = LocalContext.current
    var inputText by remember { mutableStateOf("আমার সোনার বাংলা, আমি তোমায় ভালোবাসি। শিক্ষা, বিজ্ঞান ও প্রযুক্তি ২০২৬।") }
    var outputText by remember { mutableStateOf(BengaliEncodingEngine.toBijoyAnsi(inputText)) }
    val detectedAnsi = remember(inputText) { BengaliEncodingEngine.isLikelyBijoyAnsi(inputText) }

    Scaffold(
        topBar = {
            Surface(color = Color(0xFFD83B01), contentColor = Color.White, modifier = Modifier.fillMaxWidth().statusBarsPadding()) {
                Row(modifier = Modifier.height(52.dp).padding(horizontal = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                    IconButton(onClick = onBack, modifier = Modifier.testTag("converter_back")) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, "Back", tint = Color.White)
                    }
                    Text("Bengali Unicode <-> Bijoy ANSI Engine", fontWeight = FontWeight.Bold, fontSize = 15.sp)
                }
            }
        }
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .padding(14.dp)
                .verticalScroll(rememberScrollState())
                .navigationBarsPadding(),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            if (detectedAnsi) {
                AssistChip(
                    onClick = { outputText = BengaliEncodingEngine.fromBijoyAnsi(inputText) },
                    label = { Text("Legacy Bijoy / SutonnyMJ ANSI detected — Tap to convert to Unicode") }
                )
            }

            OutlinedTextField(
                value = inputText,
                onValueChange = { inputText = it },
                label = { Text("Input Text (Unicode or Bijoy / SutonnyMJ ANSI)") },
                modifier = Modifier.fillMaxWidth().testTag("converter_input"),
                minLines = 5
            )

            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Button(
                    onClick = { outputText = BengaliEncodingEngine.toBijoyAnsi(inputText) },
                    modifier = Modifier.weight(1f).testTag("convert_to_bijoy")
                ) {
                    Text("Unicode -> Bijoy")
                }
                Button(
                    onClick = { outputText = BengaliEncodingEngine.fromBijoyAnsi(inputText) },
                    modifier = Modifier.weight(1f).testTag("convert_to_unicode")
                ) {
                    Text("Bijoy -> Unicode")
                }
            }

            OutlinedTextField(
                value = outputText,
                onValueChange = { outputText = it },
                label = { Text("Converted Output") },
                modifier = Modifier.fillMaxWidth().testTag("converter_output"),
                minLines = 5
            )

            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton(
                    onClick = {
                        val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                        cm.setPrimaryClip(ClipData.newPlainText("Converted Bengali", outputText))
                    },
                    modifier = Modifier.weight(1f)
                ) {
                    Text("Copy Output")
                }
                Button(
                    onClick = {
                        val isUni = BengaliEncodingEngine.containsBengaliUnicode(outputText)
                        val doc = OfficeDocument(
                            title = "Converted_Bengali_Doc",
                            format = DocumentFormat.DOCX,
                            languageCode = "bn-BD",
                            blocks = listOf(
                                ParagraphBlock(
                                    runs = listOf(
                                        TextRun(
                                            text = outputText,
                                            fontFamily = if (isUni) "SolaimanLipi" else "Calibri",
                                            fontSizePt = 13f
                                        )
                                    )
                                )
                            )
                        )
                        vm.openWordDocument(doc)
                    },
                    modifier = Modifier.weight(1f)
                ) {
                    Text("Open in Word")
                }
            }
        }
    }
}
