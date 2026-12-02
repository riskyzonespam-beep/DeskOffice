package com.example.deskoffice.ui.screens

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
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.deskoffice.data.local.DocumentEntity
import com.example.deskoffice.data.local.FolderEntity
import com.example.deskoffice.ui.viewmodel.*
import com.example.deskoffice.ui.word.SimpleTextInputDialog
import com.example.ui.theme.*
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
fun HomeDashboardScreen(
    vm: OfficeViewModel,
    isDarkTheme: Boolean,
    isBengaliUi: Boolean
) {
    val docs by vm.displayedDocuments.collectAsStateWithLifecycle()
    val folders by vm.folders.collectAsStateWithLifecycle()
    val openTabs by vm.openTabs.collectAsStateWithLifecycle()
    val category by vm.category.collectAsStateWithLifecycle()
    val sortOption by vm.sortOption.collectAsStateWithLifecycle()
    val isGridView by vm.isGridView.collectAsStateWithLifecycle()
    val searchQuery by vm.searchQuery.collectAsStateWithLifecycle()
    val selectedFolderId by vm.selectedFolderId.collectAsStateWithLifecycle()
    val selectedIds by vm.selectedDocIds.collectAsStateWithLifecycle()
    val pendingRecovery by vm.pendingRecoveryDoc.collectAsStateWithLifecycle()
    val statusBanner by vm.statusBanner.collectAsStateWithLifecycle()
    val vmPasswordPrompt by vm.passwordPromptEntity.collectAsStateWithLifecycle()

    var showCreateFolderDialog by remember { mutableStateOf(false) }
    var renameTarget by remember { mutableStateOf<DocumentEntity?>(null) }
    var moveTarget by remember { mutableStateOf<DocumentEntity?>(null) }
    var previewTarget by remember { mutableStateOf<DocumentEntity?>(null) }
    var passwordPromptDoc by remember { mutableStateOf<DocumentEntity?>(null) }

    LaunchedEffect(vmPasswordPrompt) {
        if (vmPasswordPrompt != null) passwordPromptDoc = vmPasswordPrompt
    }

    val openFileLauncher = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        uri?.let { vm.importFile(it) }
    }
    val backupZipLauncher = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/zip")) { uri ->
        uri?.let { vm.createBackupZip(it) }
    }

    val snackbarHost = remember { SnackbarHostState() }
    LaunchedEffect(statusBanner) {
        statusBanner?.let {
            snackbarHost.showSnackbar(it)
            vm.clearStatusBanner()
        }
    }

    Scaffold(
        snackbarHost = { SnackbarHost(snackbarHost) },
        contentWindowInsets = WindowInsets(0, 0, 0, 0)
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .background(MaterialTheme.colorScheme.background)
        ) {
            // Office Desktop Brand Header
            Surface(color = WordBluePrimary, contentColor = Color.White, modifier = Modifier.fillMaxWidth().statusBarsPadding()) {
                Column(modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
                        Icon(Icons.Default.Description, "DeskOffice", tint = Color.White, modifier = Modifier.size(26.dp))
                        Spacer(Modifier.width(8.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(if (isBengaliUi) "ডেস্কঅফিস স্যুইট" else "DeskOffice Suite", fontWeight = FontWeight.Bold, fontSize = 18.sp)
                            Text("100% Offline • Word Desktop + Acrobat Pro", fontSize = 11.sp, color = Color.White.copy(alpha = 0.85f))
                        }
                        IconButton(onClick = { vm.toggleUiLanguage() }, modifier = Modifier.testTag("toggle_ui_lang")) {
                            Icon(Icons.Default.Translate, "Switch Bengali/English UI", tint = Color.White)
                        }
                        IconButton(onClick = { vm.toggleDarkTheme() }, modifier = Modifier.testTag("toggle_theme")) {
                            Icon(if (isDarkTheme) Icons.Default.LightMode else Icons.Default.DarkMode, "Toggle Theme", tint = Color.White)
                        }
                    }

                    // Multi-Document Tabs strip
                    if (openTabs.isNotEmpty()) {
                        Spacer(Modifier.height(6.dp))
                        LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            items(openTabs, key = { it.id }) { tab ->
                                Surface(
                                    color = if (tab.isPdf) AcrobatRedPrimary else WordBlueDark,
                                    shape = RoundedCornerShape(6.dp),
                                    modifier = Modifier.clickable { vm.switchToTab(tab) }
                                ) {
                                    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)) {
                                        Text(tab.title, fontSize = 11.sp, color = Color.White, maxLines = 1)
                                        Spacer(Modifier.width(4.dp))
                                        Icon(
                                            Icons.Default.Close,
                                            "Close tab",
                                            tint = Color.White,
                                            modifier = Modifier.size(14.dp).clickable { vm.closeTab(tab.id) }
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }

            // AutoSave Crash Recovery Banner
            pendingRecovery?.let { recDoc ->
                Surface(color = Color(0xFFFFF4CE), modifier = Modifier.fillMaxWidth()) {
                    Row(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(Icons.Default.Restore, "Recovery", tint = WarningAmber)
                        Spacer(Modifier.width(8.dp))
                        Text("Recover unsaved document \"${recDoc.title}\"?", fontSize = 12.sp, fontWeight = FontWeight.Medium, modifier = Modifier.weight(1f), color = Color(0xFF333333))
                        TextButton(onClick = { vm.dismissRecovery() }) { Text("Discard") }
                        Button(onClick = { vm.recoverUnsavedDocument() }) { Text("Recover") }
                    }
                }
            }

            // Primary Quick Actions Ribbon
            LazyRow(
                modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 10.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                item {
                    DashboardActionCard(
                        icon = Icons.Default.NoteAdd,
                        title = if (isBengaliUi) "নতুন ডকুমেন্ট" else "Blank Word",
                        subtitle = "DOCX Editor",
                        accent = WordBluePrimary,
                        testTag = "action_new_word"
                    ) { vm.createNewBlankWordDocument() }
                }
                item {
                    DashboardActionCard(
                        icon = Icons.Default.PictureAsPdf,
                        title = if (isBengaliUi) "নতুন পিডিএফ" else "New PDF",
                        subtitle = "Acrobat Pro",
                        accent = AcrobatRedPrimary,
                        testTag = "action_new_pdf"
                    ) { vm.createNewBlankPdfDocument() }
                }
                item {
                    DashboardActionCard(
                        icon = Icons.Default.DashboardCustomize,
                        title = if (isBengaliUi) "টেমপ্লেট (১৮+)" else "Templates",
                        subtitle = "18+ Presets",
                        accent = Color(0xFF5C2D91),
                        testTag = "action_templates"
                    ) { vm.openTemplatesGallery() }
                }
                item {
                    DashboardActionCard(
                        icon = Icons.Default.FolderOpen,
                        title = if (isBengaliUi) "ফাইল খুলুন" else "Open File",
                        subtitle = "DOCX/PDF/RTF",
                        accent = SuccessGreen,
                        testTag = "action_open_file"
                    ) { openFileLauncher.launch(arrayOf("*/*")) }
                }
                item {
                    DashboardActionCard(
                        icon = Icons.Default.FontDownload,
                        title = if (isBengaliUi) "ফন্ট ম্যানেজার" else "Fonts",
                        subtitle = "বাংলা & Custom",
                        accent = Color(0xFF038387),
                        testTag = "action_font_manager"
                    ) { vm.openFontsManager() }
                }
                item {
                    DashboardActionCard(
                        icon = Icons.Default.Translate,
                        title = "Bijoy <->\nUnicode",
                        subtitle = "ANSI Engine",
                        accent = WarningAmber,
                        testTag = "action_bengali_converter"
                    ) { vm.openBengaliConverter() }
                }
                item {
                    DashboardActionCard(
                        icon = Icons.Default.Backup,
                        title = "Backup ZIP",
                        subtitle = "Local Archive",
                        accent = Color(0xFF605E5C),
                        testTag = "action_backup"
                    ) { backupZipLauncher.launch("DeskOffice_Backup.zip") }
                }
            }

            // Search & Toolbar Row
            Row(
                modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                OutlinedTextField(
                    value = searchQuery,
                    onValueChange = { vm.setSearchQuery(it) },
                    placeholder = { Text(if (isBengaliUi) "ডকুমেন্ট খুঁজুন..." else "Search documents...", fontSize = 13.sp) },
                    leadingIcon = { Icon(Icons.Default.Search, "Search") },
                    singleLine = true,
                    modifier = Modifier.weight(1f).testTag("dashboard_search")
                )
                IconButton(onClick = { vm.toggleGridView() }, modifier = Modifier.testTag("toggle_grid_list")) {
                    Icon(if (isGridView) Icons.Default.ViewList else Icons.Default.GridView, "Toggle Grid/List View")
                }
                var sortExpanded by remember { mutableStateOf(false) }
                Box {
                    IconButton(onClick = { sortExpanded = true }) {
                        Icon(Icons.Default.Sort, "Sort Documents")
                    }
                    DropdownMenu(expanded = sortExpanded, onDismissRequest = { sortExpanded = false }) {
                        SortOption.entries.forEach { opt ->
                            DropdownMenuItem(
                                text = { Text(opt.label) },
                                onClick = { vm.setSortOption(opt); sortExpanded = false }
                            )
                        }
                    }
                }
            }

            // Multi-Select Batch Action Bar
            if (selectedIds.isNotEmpty()) {
                Surface(color = WordBlueTint, modifier = Modifier.fillMaxWidth().padding(top = 6.dp)) {
                    Row(modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                        Text("${selectedIds.size} selected", fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f), color = WordBlueDark)
                        TextButton(onClick = { vm.deleteSelectedDocs() }) { Text("Delete Selected", color = AcrobatRedPrimary) }
                        TextButton(onClick = { vm.clearSelection() }) { Text("Cancel") }
                    }
                }
            }

            // Category Chips
            LazyRow(
                modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 8.dp),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                items(DashboardCategory.entries) { cat ->
                    FilterChip(
                        selected = cat == category,
                        onClick = { vm.setCategory(cat) },
                        label = { Text(if (isBengaliUi) cat.bnLabel else cat.label, fontSize = 12.sp) }
                    )
                }
            }

            // Folders Bar
            LazyRow(
                modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 2.dp),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                item {
                    AssistChip(
                        onClick = { showCreateFolderDialog = true },
                        leadingIcon = { Icon(Icons.Default.CreateNewFolder, "New Folder", modifier = Modifier.size(16.dp)) },
                        label = { Text("New Folder", fontSize = 11.sp) }
                    )
                }
                if (selectedFolderId != null) {
                    item {
                        FilterChip(
                            selected = false,
                            onClick = { vm.selectFolder(null) },
                            label = { Text("All Folders", fontSize = 11.sp) }
                        )
                    }
                }
                items(folders, key = { it.id }) { folder ->
                    FilterChip(
                        selected = selectedFolderId == folder.id,
                        onClick = { vm.selectFolder(if (selectedFolderId == folder.id) null else folder.id) },
                        leadingIcon = { Icon(if (folder.isSecureVault) Icons.Default.Lock else Icons.Default.Folder, folder.name, modifier = Modifier.size(15.dp)) },
                        label = { Text(folder.name, fontSize = 11.sp) }
                    )
                }
            }

            // Document List / Grid
            Box(modifier = Modifier.weight(1f).fillMaxWidth().padding(horizontal = 12.dp).navigationBarsPadding()) {
                if (docs.isEmpty()) {
                    Column(
                        modifier = Modifier.fillMaxSize().padding(24.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.Center
                    ) {
                        Icon(Icons.Default.LibraryBooks, "No documents", modifier = Modifier.size(56.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.5f))
                        Spacer(Modifier.height(10.dp))
                        Text(
                            text = if (isBengaliUi) "কোনো ডকুমেন্ট নেই। নতুন ওয়ার্ড বা পিডিএফ তৈরি করুন।" else "No documents in this view.\nCreate a Blank Word doc, PDF, or choose a Template above.",
                            fontSize = 13.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                } else if (isGridView) {
                    LazyVerticalGrid(
                        columns = GridCells.Adaptive(minSize = 160.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        contentPadding = PaddingValues(vertical = 8.dp)
                    ) {
                        items(docs, key = { it.id }) { doc ->
                            DocumentCard(
                                doc = doc,
                                isSelected = doc.id in selectedIds,
                                isTrash = category == DashboardCategory.DELETED,
                                onOpen = {
                                    if (doc.isSecured) passwordPromptDoc = doc else vm.openEntity(doc)
                                },
                                onPreview = { previewTarget = doc },
                                onToggleSelect = { vm.toggleDocSelection(doc.id) },
                                onPin = { vm.togglePin(doc) },
                                onFavorite = { vm.toggleFavorite(doc) },
                                onRename = { renameTarget = doc },
                                onCopy = { vm.copyDoc(doc) },
                                onMove = { moveTarget = doc },
                                onShare = { vm.shareEntity(doc) },
                                onDelete = { vm.softDeleteDoc(doc.id) },
                                onRestore = { vm.restoreDoc(doc.id) },
                                onPermanentDelete = { vm.permanentlyDeleteDoc(doc) }
                            )
                        }
                    }
                } else {
                    LazyColumn(
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                        contentPadding = PaddingValues(vertical = 8.dp)
                    ) {
                        items(docs, key = { it.id }) { doc ->
                            DocumentCard(
                                doc = doc,
                                isSelected = doc.id in selectedIds,
                                isTrash = category == DashboardCategory.DELETED,
                                onOpen = {
                                    if (doc.isSecured) passwordPromptDoc = doc else vm.openEntity(doc)
                                },
                                onPreview = { previewTarget = doc },
                                onToggleSelect = { vm.toggleDocSelection(doc.id) },
                                onPin = { vm.togglePin(doc) },
                                onFavorite = { vm.toggleFavorite(doc) },
                                onRename = { renameTarget = doc },
                                onCopy = { vm.copyDoc(doc) },
                                onMove = { moveTarget = doc },
                                onShare = { vm.shareEntity(doc) },
                                onDelete = { vm.softDeleteDoc(doc.id) },
                                onRestore = { vm.restoreDoc(doc.id) },
                                onPermanentDelete = { vm.permanentlyDeleteDoc(doc) }
                            )
                        }
                    }
                }
            }
        }
    }

    if (showCreateFolderDialog) {
        var name by remember { mutableStateOf("") }
        var isVault by remember { mutableStateOf(false) }
        AlertDialog(
            onDismissRequest = { showCreateFolderDialog = false },
            title = { Text("Create Folder") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(value = name, onValueChange = { name = it }, label = { Text("Folder Name") })
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Checkbox(checked = isVault, onCheckedChange = { isVault = it })
                        Text("Mark as Secure Folder")
                    }
                }
            },
            confirmButton = {
                Button(onClick = { if (name.isNotBlank()) vm.createFolder(name, isVault); showCreateFolderDialog = false }) { Text("Create") }
            },
            dismissButton = { TextButton(onClick = { showCreateFolderDialog = false }) { Text("Cancel") } }
        )
    }

    renameTarget?.let { target ->
        SimpleTextInputDialog("Rename Document", "New Name", target.title, { vm.renameDoc(target.id, it) }) { renameTarget = null }
    }

    moveTarget?.let { target ->
        AlertDialog(
            onDismissRequest = { moveTarget = null },
            title = { Text("Move to Folder") },
            text = {
                Column {
                    Text("Root (No Folder)", modifier = Modifier.fillMaxWidth().clickable { vm.moveDoc(target.id, null); moveTarget = null }.padding(10.dp))
                    folders.forEach { f ->
                        Text(f.name, modifier = Modifier.fillMaxWidth().clickable { vm.moveDoc(target.id, f.id); moveTarget = null }.padding(10.dp))
                    }
                }
            },
            confirmButton = { TextButton(onClick = { moveTarget = null }) { Text("Close") } }
        )
    }

    previewTarget?.let { doc ->
        val dateStr = remember(doc.modifiedAt) {
            SimpleDateFormat("dd MMM yyyy, HH:mm", Locale.getDefault()).format(Date(doc.modifiedAt))
        }
        AlertDialog(
            onDismissRequest = { previewTarget = null },
            title = { Text("${doc.title}.${doc.format.lowercase()}") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text("Format: ${doc.format} • Size: ${doc.sizeBytes / 1024} KB • ${doc.wordCount} words", fontSize = 12.sp, color = WordBluePrimary)
                    Text("Modified: $dateStr", fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    HorizontalDivider()
                    Text(
                        text = doc.previewSnippet.ifBlank { if (doc.isSecured) "Encrypted document — enter password to open." else "No text preview available." },
                        fontSize = 13.sp
                    )
                }
            },
            confirmButton = {
                Button(onClick = {
                    val target = doc
                    previewTarget = null
                    if (target.isSecured) passwordPromptDoc = target else vm.openEntity(target)
                }) { Text("Open Document") }
            },
            dismissButton = { TextButton(onClick = { previewTarget = null }) { Text("Close") } }
        )
    }

    passwordPromptDoc?.let { doc ->
        SimpleTextInputDialog("Encrypted Document", "Enter Password", "", { pw ->
            vm.clearPasswordPrompt()
            vm.openEntity(doc, pw)
        }) {
            vm.clearPasswordPrompt()
            passwordPromptDoc = null
        }
    }
}

@Composable
private fun DashboardActionCard(
    icon: ImageVector,
    title: String,
    subtitle: String,
    accent: Color,
    testTag: String,
    onClick: () -> Unit
) {
    Surface(
        color = MaterialTheme.colorScheme.surface,
        tonalElevation = 2.dp,
        shape = RoundedCornerShape(10.dp),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
        modifier = Modifier
            .testTag(testTag)
            .width(108.dp)
            .height(92.dp)
            .clickable(onClick = onClick)
    ) {
        Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.SpaceBetween) {
            Icon(icon, title, tint = accent, modifier = Modifier.size(24.dp))
            Column {
                Text(title, fontWeight = FontWeight.SemiBold, fontSize = 12.sp, lineHeight = 14.sp, maxLines = 2)
                Text(subtitle, fontSize = 10.sp, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1)
            }
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun DocumentCard(
    doc: DocumentEntity,
    isSelected: Boolean,
    isTrash: Boolean,
    onOpen: () -> Unit,
    onPreview: () -> Unit,
    onToggleSelect: () -> Unit,
    onPin: () -> Unit,
    onFavorite: () -> Unit,
    onRename: () -> Unit,
    onCopy: () -> Unit,
    onMove: () -> Unit,
    onShare: () -> Unit,
    onDelete: () -> Unit,
    onRestore: () -> Unit,
    onPermanentDelete: () -> Unit
) {
    var menuExpanded by remember { mutableStateOf(false) }
    val isPdf = doc.format == "PDF"
    val badgeColor = if (isPdf) AcrobatRedPrimary else WordBluePrimary
    val dateStr = remember(doc.modifiedAt) {
        SimpleDateFormat("dd MMM, HH:mm", Locale.getDefault()).format(Date(doc.modifiedAt))
    }

    Surface(
        color = if (isSelected) WordBlueTint else MaterialTheme.colorScheme.surface,
        tonalElevation = 1.dp,
        shape = RoundedCornerShape(8.dp),
        border = BorderStroke(1.dp, if (isSelected) WordBluePrimary else MaterialTheme.colorScheme.outline),
        modifier = Modifier
            .fillMaxWidth()
            .combinedClickable(onClick = onOpen, onLongClick = onToggleSelect)
    ) {
        Row(modifier = Modifier.padding(10.dp), verticalAlignment = Alignment.CenterVertically) {
            Box(
                modifier = Modifier
                    .size(40.dp)
                    .clip(RoundedCornerShape(6.dp))
                    .background(badgeColor.copy(alpha = 0.12f)),
                contentAlignment = Alignment.Center
            ) {
                Text(doc.format, fontSize = 10.sp, fontWeight = FontWeight.Bold, color = badgeColor)
            }
            Spacer(Modifier.width(10.dp))
            Column(modifier = Modifier.weight(1f)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    if (doc.isPinned) Icon(Icons.Default.PushPin, "Pinned", tint = GoldPin, modifier = Modifier.size(13.dp))
                    if (doc.isSecured) Icon(Icons.Default.Lock, "Protected", tint = AcrobatRedPrimary, modifier = Modifier.size(13.dp))
                    Text(doc.title, fontWeight = FontWeight.SemiBold, fontSize = 14.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
                if (doc.previewSnippet.isNotBlank()) {
                    Text(doc.previewSnippet, fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
                Text("$dateStr • ${doc.sizeBytes / 1024} KB • ${doc.wordCount} words", fontSize = 10.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }

            IconButton(onClick = onFavorite, modifier = Modifier.size(36.dp)) {
                Icon(if (doc.isFavorite) Icons.Default.Star else Icons.Default.StarBorder, "Favorite", tint = if (doc.isFavorite) GoldPin else Color.Gray, modifier = Modifier.size(18.dp))
            }

            Box {
                IconButton(onClick = { menuExpanded = true }, modifier = Modifier.size(36.dp)) {
                    Icon(Icons.Default.MoreVert, "Document Menu", modifier = Modifier.size(18.dp))
                }
                DropdownMenu(expanded = menuExpanded, onDismissRequest = { menuExpanded = false }) {
                    if (isTrash) {
                        DropdownMenuItem(text = { Text("Restore") }, onClick = { onRestore(); menuExpanded = false })
                        DropdownMenuItem(text = { Text("Delete Forever", color = AcrobatRedPrimary) }, onClick = { onPermanentDelete(); menuExpanded = false })
                    } else {
                        DropdownMenuItem(text = { Text("Preview") }, onClick = { onPreview(); menuExpanded = false })
                        DropdownMenuItem(text = { Text(if (doc.isPinned) "Unpin" else "Pin to Top") }, onClick = { onPin(); menuExpanded = false })
                        DropdownMenuItem(text = { Text("Rename") }, onClick = { onRename(); menuExpanded = false })
                        DropdownMenuItem(text = { Text("Copy") }, onClick = { onCopy(); menuExpanded = false })
                        DropdownMenuItem(text = { Text("Move to Folder") }, onClick = { onMove(); menuExpanded = false })
                        DropdownMenuItem(text = { Text("Share") }, onClick = { onShare(); menuExpanded = false })
                        DropdownMenuItem(text = { Text("Select Multiple") }, onClick = { onToggleSelect(); menuExpanded = false })
                        DropdownMenuItem(text = { Text("Move to Trash", color = AcrobatRedPrimary) }, onClick = { onDelete(); menuExpanded = false })
                    }
                }
            }
        }
    }
}
