package com.example.deskoffice.ui.viewmodel

import android.app.Application
import android.net.Uri
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.deskoffice.DeskOfficeApplication
import com.example.deskoffice.data.local.*
import com.example.deskoffice.data.templates.BuiltInTemplates
import com.example.deskoffice.data.templates.DocumentTemplateSpec
import com.example.deskoffice.engine.fonts.OfficeFontDescriptor
import com.example.deskoffice.model.DocumentFormat
import com.example.deskoffice.model.OfficeDocument
import com.example.deskoffice.model.ParagraphBlock
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.launch
import java.io.File
import java.util.UUID

enum class DashboardCategory(val label: String, val bnLabel: String) {
    RECENT("Recent", "সাম্প্রতিক"),
    ALL("All Docs", "সব ফাইল"),
    WORD("Word", "ওয়ার্ড"),
    PDF("PDF", "পিডিএফ"),
    TEXT("Text & Web", "টেক্সট"),
    PINNED("Pinned", "পিন করা"),
    FAVORITES("Favorites", "পছন্দ"),
    RECOVERED("Recovered", "পুনরুদ্ধার"),
    DELETED("Trash", "ট্র্যাশ")
}

enum class SortOption(val label: String) {
    DATE("Date Modified"),
    NAME("Name (A-Z)"),
    SIZE("File Size"),
    TYPE("File Type")
}

data class OpenDocumentTab(
    val id: String,
    val title: String,
    val isPdf: Boolean,
    val filePath: String? = null
)

sealed interface AppDestination {
    data object Home : AppDestination
    data class WordEditor(val document: OfficeDocument) : AppDestination
    data class PdfEditor(val entity: DocumentEntity, val password: String? = null) : AppDestination
    data object FontManagerScreen : AppDestination
    data object TemplatesScreen : AppDestination
    data object BengaliConverterScreen : AppDestination
}

class OfficeViewModel(application: Application) : AndroidViewModel(application) {
    private val app = application as DeskOfficeApplication
    val repo = app.repository
    val fontManager = app.fontManager

    private val _destination = MutableStateFlow<AppDestination>(AppDestination.Home)
    val destination: StateFlow<AppDestination> = _destination.asStateFlow()

    private val _openTabs = MutableStateFlow<List<OpenDocumentTab>>(emptyList())
    val openTabs: StateFlow<List<OpenDocumentTab>> = _openTabs.asStateFlow()

    private val _category = MutableStateFlow(DashboardCategory.ALL)
    val category: StateFlow<DashboardCategory> = _category.asStateFlow()

    private val _sortOption = MutableStateFlow(SortOption.DATE)
    val sortOption: StateFlow<SortOption> = _sortOption.asStateFlow()

    private val _isGridView = MutableStateFlow(false)
    val isGridView: StateFlow<Boolean> = _isGridView.asStateFlow()

    private val _searchQuery = MutableStateFlow("")
    val searchQuery: StateFlow<String> = _searchQuery.asStateFlow()

    private val _selectedFolderId = MutableStateFlow<String?>(null)
    val selectedFolderId: StateFlow<String?> = _selectedFolderId.asStateFlow()

    private val _selectedDocIds = MutableStateFlow<Set<String>>(emptySet())
    val selectedDocIds: StateFlow<Set<String>> = _selectedDocIds.asStateFlow()

    private val _isDarkTheme = MutableStateFlow(false)
    val isDarkTheme: StateFlow<Boolean> = _isDarkTheme.asStateFlow()

    private val _isBengaliUi = MutableStateFlow(false)
    val isBengaliUi: StateFlow<Boolean> = _isBengaliUi.asStateFlow()

    private val _pendingRecoveryDoc = MutableStateFlow<OfficeDocument?>(null)
    val pendingRecoveryDoc: StateFlow<OfficeDocument?> = _pendingRecoveryDoc.asStateFlow()

    private val _statusBanner = MutableStateFlow<String?>(null)
    val statusBanner: StateFlow<String?> = _statusBanner.asStateFlow()

    private val _passwordPromptEntity = MutableStateFlow<DocumentEntity?>(null)
    val passwordPromptEntity: StateFlow<DocumentEntity?> = _passwordPromptEntity.asStateFlow()

    private val cachedWordDocs = mutableMapOf<String, OfficeDocument>()
    private val cachedPdfPasswords = mutableMapOf<String, String>()

    val folders: StateFlow<List<FolderEntity>> = repo.folders
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val userTemplates: StateFlow<List<UserTemplateEntity>> = repo.userTemplates
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val allFonts: StateFlow<List<OfficeFontDescriptor>> = fontManager.observeAllFonts()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), fontManager.builtInFonts)

    val displayedDocuments: StateFlow<List<DocumentEntity>> = combine(
        repo.activeDocuments,
        repo.recentDocuments,
        repo.pinnedDocuments,
        repo.favoriteDocuments,
        repo.recoveredDocuments,
        repo.deletedDocuments,
        _category,
        _sortOption,
        _searchQuery,
        _selectedFolderId
    ) { arr ->
        @Suppress("UNCHECKED_CAST")
        val allActive = arr[0] as List<DocumentEntity>
        @Suppress("UNCHECKED_CAST")
        val recent = arr[1] as List<DocumentEntity>
        @Suppress("UNCHECKED_CAST")
        val pinned = arr[2] as List<DocumentEntity>
        @Suppress("UNCHECKED_CAST")
        val favs = arr[3] as List<DocumentEntity>
        @Suppress("UNCHECKED_CAST")
        val recovered = arr[4] as List<DocumentEntity>
        @Suppress("UNCHECKED_CAST")
        val deleted = arr[5] as List<DocumentEntity>
        val cat = arr[6] as DashboardCategory
        val sort = arr[7] as SortOption
        val query = arr[8] as String
        val folderId = arr[9] as String?

        val base = when (cat) {
            DashboardCategory.RECENT -> recent
            DashboardCategory.ALL -> allActive
            DashboardCategory.WORD -> allActive.filter { it.format in setOf("DOCX", "DOC", "DOTX", "ODT") }
            DashboardCategory.PDF -> allActive.filter { it.format == "PDF" }
            DashboardCategory.TEXT -> allActive.filter { it.format in setOf("TXT", "RTF", "HTML") }
            DashboardCategory.PINNED -> pinned
            DashboardCategory.FAVORITES -> favs
            DashboardCategory.RECOVERED -> recovered
            DashboardCategory.DELETED -> deleted
        }

        val folderFiltered = if (folderId != null && cat != DashboardCategory.DELETED) {
            base.filter { it.folderId == folderId }
        } else base

        val searched = if (query.isBlank()) folderFiltered else {
            folderFiltered.filter {
                it.title.contains(query, ignoreCase = true) ||
                    it.previewSnippet.contains(query, ignoreCase = true) ||
                    it.format.contains(query, ignoreCase = true)
            }
        }

        when (sort) {
            SortOption.DATE -> searched.sortedByDescending { it.modifiedAt }
            SortOption.NAME -> searched.sortedBy { it.title.lowercase() }
            SortOption.SIZE -> searched.sortedByDescending { it.sizeBytes }
            SortOption.TYPE -> searched.sortedBy { it.format }
        }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    init {
        viewModelScope.launch {
            _pendingRecoveryDoc.value = repo.popRecoverySnapshot()
        }
    }

    fun setCategory(cat: DashboardCategory) {
        _category.value = cat
        if (cat == DashboardCategory.DELETED) _selectedFolderId.value = null
    }

    fun setSortOption(sort: SortOption) { _sortOption.value = sort }
    fun toggleGridView() { _isGridView.value = !_isGridView.value }
    fun setSearchQuery(q: String) { _searchQuery.value = q }
    fun selectFolder(id: String?) { _selectedFolderId.value = id }
    fun toggleDarkTheme() { _isDarkTheme.value = !_isDarkTheme.value }
    fun toggleUiLanguage() { _isBengaliUi.value = !_isBengaliUi.value }
    fun clearStatusBanner() { _statusBanner.value = null }
    fun clearPasswordPrompt() { _passwordPromptEntity.value = null }
    fun cacheWordDocument(doc: OfficeDocument) { cachedWordDocs[doc.id] = doc }

    fun toggleDocSelection(id: String) {
        _selectedDocIds.update { cur -> if (id in cur) cur - id else cur + id }
    }
    fun clearSelection() { _selectedDocIds.value = emptySet() }

    fun navigateHome() { _destination.value = AppDestination.Home }
    fun openFontsManager() { _destination.value = AppDestination.FontManagerScreen }
    fun openTemplatesGallery() { _destination.value = AppDestination.TemplatesScreen }
    fun openBengaliConverter() { _destination.value = AppDestination.BengaliConverterScreen }

    fun createNewBlankWordDocument(title: String = "Document_${System.currentTimeMillis() % 10000}") {
        val defaultNormal = fontManager.getDefaultNormalStyle()
        val doc = OfficeDocument(
            id = UUID.randomUUID().toString(),
            title = title,
            format = DocumentFormat.DOCX,
            folderId = _selectedFolderId.value,
            normalStyle = defaultNormal,
            blocks = listOf(
                ParagraphBlock(
                    styleName = "Normal",
                    lineSpacing = defaultNormal.lineSpacing,
                    spaceAfterPt = defaultNormal.spaceAfterPt,
                    runs = listOf(defaultNormal.toBaseTextRun(""))
                )
            )
        )
        openWordDocument(doc)
    }

    fun createNewBlankPdfDocument(title: String = "PDF_Document_${System.currentTimeMillis() % 10000}") {
        viewModelScope.launch {
            val entity = repo.createBlankPdf(title, allFonts.value)
            openPdfEntity(entity)
        }
    }

    fun createFromBuiltInTemplate(spec: DocumentTemplateSpec) {
        val doc = spec.builder().copy(
            id = UUID.randomUUID().toString(),
            folderId = _selectedFolderId.value
        )
        openWordDocument(doc)
    }

    fun openUserTemplate(tpl: UserTemplateEntity) {
        viewModelScope.launch {
            repo.loadUserTemplate(tpl)?.let { openWordDocument(it) }
        }
    }

    fun openEntity(entity: DocumentEntity, password: String? = null) {
        if (entity.format == DocumentFormat.PDF.name) {
            val effectivePw = password ?: cachedPdfPasswords[entity.id]
            if (entity.isSecured && effectivePw.isNullOrEmpty()) {
                _passwordPromptEntity.value = entity
            } else {
                openPdfEntity(entity, effectivePw)
            }
        } else {
            viewModelScope.launch {
                runCatching { repo.loadDocument(entity, password) }
                    .onSuccess {
                        _passwordPromptEntity.value = null
                        openWordDocument(it)
                    }
                    .onFailure { err ->
                        val msg = err.message.orEmpty()
                        if (msg.contains("PASSWORD", ignoreCase = true) || entity.isSecured) {
                            _passwordPromptEntity.value = entity
                            if (!password.isNullOrEmpty()) {
                                _statusBanner.value = "Incorrect password. Please try again."
                            }
                        } else {
                            _statusBanner.value = "Failed to open document: $msg"
                        }
                    }
            }
        }
    }

    fun openWordDocument(doc: OfficeDocument) {
        cachedWordDocs[doc.id] = doc
        registerTab(OpenDocumentTab(doc.id, doc.title, isPdf = false, filePath = doc.filePath))
        _destination.value = AppDestination.WordEditor(doc)
    }

    fun openPdfEntity(entity: DocumentEntity, password: String? = null) {
        if (!password.isNullOrEmpty()) cachedPdfPasswords[entity.id] = password
        registerTab(OpenDocumentTab(entity.id, entity.title, isPdf = true, filePath = entity.filePath))
        _destination.value = AppDestination.PdfEditor(entity, password ?: cachedPdfPasswords[entity.id])
    }

    fun switchToTab(tab: OpenDocumentTab) {
        viewModelScope.launch {
            val entity = repo.activeDocuments.first().firstOrNull { it.id == tab.id }
            if (entity != null) {
                if (tab.isPdf) {
                    openEntity(entity)
                } else {
                    val cached = cachedWordDocs[tab.id]
                    if (cached != null) openWordDocument(cached) else openEntity(entity)
                }
            } else if (!tab.isPdf) {
                cachedWordDocs[tab.id]?.let { openWordDocument(it) }
                    ?: run { _statusBanner.value = "Document tab is no longer available" }
            }
        }
    }

    fun closeTab(tabId: String) {
        cachedWordDocs.remove(tabId)
        cachedPdfPasswords.remove(tabId)
        _openTabs.update { list -> list.filterNot { it.id == tabId } }
    }

    private fun registerTab(tab: OpenDocumentTab) {
        _openTabs.update { list ->
            (list.filterNot { it.id == tab.id } + tab).takeLast(6)
        }
    }

    fun recoverUnsavedDocument() {
        val doc = _pendingRecoveryDoc.value ?: return
        viewModelScope.launch {
            repo.saveDocument(doc, allFonts.value, isRecovered = true)
            _pendingRecoveryDoc.value = null
            openWordDocument(doc)
        }
    }

    fun dismissRecovery() {
        viewModelScope.launch {
            repo.clearRecoverySnapshot()
            _pendingRecoveryDoc.value = null
        }
    }

    fun importFile(uri: Uri) {
        viewModelScope.launch {
            repo.importFromUri(uri)
                .onSuccess { entity ->
                    _statusBanner.value = "Imported ${entity.title}"
                    openEntity(entity)
                }
                .onFailure { _statusBanner.value = "Import error: ${it.message}" }
        }
    }

    fun importCustomFont(uri: Uri) {
        viewModelScope.launch {
            fontManager.importCustomFont(uri)
                .onSuccess { _statusBanner.value = "Installed font: ${it.displayName}" }
                .onFailure { _statusBanner.value = "Font error: ${it.message}" }
        }
    }

    fun createFolder(name: String, isSecure: Boolean) {
        viewModelScope.launch { repo.createFolder(name, isSecure) }
    }

    fun renameDoc(id: String, name: String) {
        viewModelScope.launch { repo.renameDocument(id, name) }
    }

    fun copyDoc(entity: DocumentEntity) {
        viewModelScope.launch { repo.copyDocument(entity) }
    }

    fun moveDoc(docId: String, folderId: String?) {
        viewModelScope.launch { repo.moveToFolder(docId, folderId) }
    }

    fun softDeleteDoc(id: String) {
        viewModelScope.launch { repo.softDeleteDocument(id) }
    }

    fun restoreDoc(id: String) {
        viewModelScope.launch { repo.restoreDocument(id) }
    }

    fun permanentlyDeleteDoc(entity: DocumentEntity) {
        viewModelScope.launch { repo.permanentlyDeleteDocument(entity) }
    }

    fun togglePin(entity: DocumentEntity) {
        viewModelScope.launch { repo.togglePin(entity) }
    }

    fun toggleFavorite(entity: DocumentEntity) {
        viewModelScope.launch { repo.toggleFavorite(entity) }
    }

    fun shareEntity(entity: DocumentEntity) {
        val f = File(entity.filePath)
        val fmt = DocumentFormat.entries.firstOrNull { it.name == entity.format } ?: DocumentFormat.DOCX
        if (f.exists()) repo.shareFile(f, fmt.mimeType)
    }

    fun deleteSelectedDocs() {
        viewModelScope.launch {
            _selectedDocIds.value.forEach { repo.softDeleteDocument(it) }
            clearSelection()
        }
    }

    fun createBackupZip(outUri: Uri) {
        viewModelScope.launch {
            val ok = repo.createLocalBackupZip(outUri)
            _statusBanner.value = if (ok) "Local backup archive created" else "Backup failed"
        }
    }

    val builtInTemplates: List<DocumentTemplateSpec> = BuiltInTemplates.all
}
