package com.example.deskoffice.data

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.OpenableColumns
import androidx.core.content.FileProvider
import com.example.deskoffice.data.local.*
import com.example.deskoffice.engine.fonts.FontManager
import com.example.deskoffice.engine.fonts.OfficeFontDescriptor
import com.example.deskoffice.engine.formats.DocxCodec
import com.example.deskoffice.engine.formats.DocumentPdfExporter
import com.example.deskoffice.engine.formats.DocumentSnapshotCodec
import com.example.deskoffice.engine.formats.TextFormatCodecs
import com.example.deskoffice.engine.pdf.PdfEngine
import com.example.deskoffice.model.*
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.util.UUID
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

class OfficeRepository(
    private val context: Context,
    private val db: OfficeDatabase,
    val fontManager: FontManager,
    val pdfExporter: DocumentPdfExporter,
    val pdfEngine: PdfEngine
) {
    private val docsDir = File(context.filesDir, "documents").apply { mkdirs() }
    private val versionsDir = File(context.filesDir, "versions").apply { mkdirs() }
    private val recoveryFile = File(context.filesDir, "autosave_recovery.json")
    private val mediaDir = File(context.filesDir, "media").apply { mkdirs() }
    private val exportsDir = File(context.filesDir, "exports").apply { mkdirs() }

    val activeDocuments: Flow<List<DocumentEntity>> = db.documentDao().observeAllActive()
    val recentDocuments: Flow<List<DocumentEntity>> = db.documentDao().observeRecent()
    val pinnedDocuments: Flow<List<DocumentEntity>> = db.documentDao().observePinned()
    val favoriteDocuments: Flow<List<DocumentEntity>> = db.documentDao().observeFavorites()
    val recoveredDocuments: Flow<List<DocumentEntity>> = db.documentDao().observeRecovered()
    val deletedDocuments: Flow<List<DocumentEntity>> = db.documentDao().observeDeleted()
    val folders: Flow<List<FolderEntity>> = db.folderDao().observeFolders()
    val userTemplates: Flow<List<UserTemplateEntity>> = db.templateDao().observeUserTemplates()
    val clipboardHistory: Flow<List<ClipboardItemEntity>> = db.clipboardDao().observeHistory()

    fun observeVersions(docId: String): Flow<List<DocumentVersionEntity>> = db.versionDao().observeVersions(docId)

    suspend fun saveDocument(
        doc: OfficeDocument,
        customFonts: List<OfficeFontDescriptor>,
        password: String? = null,
        isRecovered: Boolean = false
    ): DocumentEntity = withContext(Dispatchers.IO) {
        val updatedDoc = doc.copy(modifiedAt = System.currentTimeMillis())
        val existing = db.documentDao().getById(updatedDoc.id)
        val ext = updatedDoc.format.extension
        val targetFile = if (updatedDoc.filePath != null) File(updatedDoc.filePath)
        else File(docsDir, "${updatedDoc.id}.$ext")

        when (updatedDoc.format) {
            DocumentFormat.DOCX, DocumentFormat.DOTX -> {
                FileOutputStream(targetFile).use { DocxCodec.writeDocx(updatedDoc, it, password) }
            }
            DocumentFormat.RTF -> targetFile.writeText(TextFormatCodecs.toRtf(updatedDoc), Charsets.UTF_8)
            DocumentFormat.TXT -> targetFile.writeText(TextFormatCodecs.toPlainText(updatedDoc), Charsets.UTF_8)
            DocumentFormat.HTML -> targetFile.writeText(TextFormatCodecs.toHtml(updatedDoc), Charsets.UTF_8)
            DocumentFormat.ODT -> FileOutputStream(targetFile).use { TextFormatCodecs.writeOdt(updatedDoc, it) }
            DocumentFormat.DOC -> targetFile.writeText(TextFormatCodecs.toRtf(updatedDoc), Charsets.UTF_8)
            DocumentFormat.PDF -> {
                if (!targetFile.exists() || targetFile.length() == 0L) {
                    FileOutputStream(targetFile).use {
                        pdfExporter.exportToPdf(updatedDoc, it, customFonts, password)
                    }
                }
            }
        }

        // Write lossless sidecar snapshot only for unencrypted non-PDF documents
        val snapFile = File(docsDir, "${updatedDoc.id}.snapshot.json")
        val securedDoc = !password.isNullOrEmpty() || updatedDoc.passwordHash != null || (existing?.isSecured == true)
        if (updatedDoc.format != DocumentFormat.PDF) {
            if (securedDoc) {
                if (snapFile.exists()) snapFile.delete()
            } else {
                snapFile.writeText(DocumentSnapshotCodec.toJson(updatedDoc.copy(filePath = targetFile.absolutePath)), Charsets.UTF_8)
            }
        }

        val plainSnippet = TextFormatCodecs.toPlainText(updatedDoc).take(160).replace("\n", " ")
        val words = countWords(updatedDoc)
        val entity = DocumentEntity(
            id = updatedDoc.id,
            title = updatedDoc.title,
            format = updatedDoc.format.name,
            filePath = targetFile.absolutePath,
            folderId = updatedDoc.folderId ?: existing?.folderId,
            sizeBytes = targetFile.length(),
            isPinned = existing?.isPinned ?: false,
            isFavorite = existing?.isFavorite ?: false,
            isDeleted = false,
            isSecured = securedDoc,
            isRecovered = isRecovered || (existing?.isRecovered ?: false),
            previewSnippet = plainSnippet,
            pageCount = updatedDoc.sections.size.coerceAtLeast(1),
            wordCount = words,
            createdAt = existing?.createdAt ?: updatedDoc.createdAt,
            modifiedAt = updatedDoc.modifiedAt,
            lastOpenedAt = System.currentTimeMillis()
        )
        db.documentDao().upsert(entity)
        clearRecoverySnapshot()
        entity
    }

    suspend fun loadDocument(entity: DocumentEntity, password: String? = null): OfficeDocument =
        withContext(Dispatchers.IO) {
            db.documentDao().upsert(entity.copy(lastOpenedAt = System.currentTimeMillis()))
            val snapFile = File(docsDir, "${entity.id}.snapshot.json")
            val primaryFile = File(entity.filePath)
            val doc = when {
                !entity.isSecured && snapFile.exists() && entity.format != DocumentFormat.PDF.name -> {
                    DocumentSnapshotCodec.fromJson(snapFile.readText(Charsets.UTF_8))
                }
                primaryFile.exists() -> {
                    val fmt = DocumentFormat.entries.firstOrNull { it.name == entity.format } ?: DocumentFormat.DOCX
                    readFromFile(primaryFile, entity.title, fmt, password)
                }
                else -> OfficeDocument(id = entity.id, title = entity.title)
            }
            doc.copy(id = entity.id, title = entity.title, filePath = entity.filePath, folderId = entity.folderId)
        }

    suspend fun importFromUri(uri: Uri, password: String? = null): Result<DocumentEntity> =
        withContext(Dispatchers.IO) {
            runCatching {
                val fileName = resolveFileName(uri) ?: "Imported_${System.currentTimeMillis()}.docx"
                val ext = fileName.substringAfterLast('.', "docx").lowercase()
                val format = DocumentFormat.entries.firstOrNull { it.extension == ext } ?: DocumentFormat.TXT
                val title = fileName.substringBeforeLast('.')
                val id = UUID.randomUUID().toString()
                val destFile = File(docsDir, "$id.${format.extension}")

                context.contentResolver.openInputStream(uri)?.use { input ->
                    FileOutputStream(destFile).use { output -> input.copyTo(output) }
                } ?: error("Unable to open selected file.")

                if (format == DocumentFormat.PDF) {
                    val countRes = runCatching { pdfEngine.getPageCount(destFile, password) }
                    val detectedEncrypted = countRes.exceptionOrNull()?.message?.let {
                        it.contains("password", ignoreCase = true) || it.contains("decrypt", ignoreCase = true)
                    } ?: false
                    val pageCount = countRes.getOrDefault(1)
                    val snippet = runCatching { pdfEngine.extractAllText(destFile, password).take(160).replace("\n", " ") }
                        .getOrDefault(if (detectedEncrypted) "Password-protected PDF" else "PDF Document")
                    val entity = DocumentEntity(
                        id = id,
                        title = title,
                        format = format.name,
                        filePath = destFile.absolutePath,
                        sizeBytes = destFile.length(),
                        previewSnippet = snippet,
                        pageCount = pageCount,
                        isSecured = detectedEncrypted || !password.isNullOrEmpty()
                    )
                    db.documentDao().upsert(entity)
                    entity
                } else {
                    val parsed = readFromFile(destFile, title, format, password).copy(
                        id = id,
                        filePath = destFile.absolutePath
                    )
                    saveDocument(parsed, fontManager.getAllFonts(), password)
                }
            }
        }

    private fun readFromFile(file: File, title: String, format: DocumentFormat, password: String?): OfficeDocument {
        return when (format) {
            DocumentFormat.DOCX, DocumentFormat.DOTX ->
                FileInputStream(file).use { DocxCodec.readDocx(it, mediaDir, title, password) }
            DocumentFormat.RTF -> TextFormatCodecs.fromRtf(file.readText(Charsets.UTF_8), title)
            DocumentFormat.HTML -> TextFormatCodecs.fromHtml(file.readText(Charsets.UTF_8), title)
            DocumentFormat.ODT -> FileInputStream(file).use { TextFormatCodecs.readOdt(it, title) }
            DocumentFormat.DOC -> FileInputStream(file).use { TextFormatCodecs.readLegacyDoc(it, title) }
            DocumentFormat.TXT -> TextFormatCodecs.fromPlainText(file.readText(Charsets.UTF_8), title)
            DocumentFormat.PDF -> OfficeDocument(title = title, format = DocumentFormat.PDF, filePath = file.absolutePath)
        }
    }

    suspend fun exportDocumentToFormat(
        doc: OfficeDocument,
        targetFormat: DocumentFormat,
        outUri: Uri? = null,
        customFonts: List<OfficeFontDescriptor>,
        password: String? = null
    ): File = withContext(Dispatchers.IO) {
        val safeTitle = doc.title.replace(Regex("[^a-zA-Z0-9._\\-\\u0980-\\u09FF ]"), "_").ifBlank { "Document" }
        val outFile = File(exportsDir, "$safeTitle.${targetFormat.extension}")
        when (targetFormat) {
            DocumentFormat.DOCX, DocumentFormat.DOTX -> FileOutputStream(outFile).use { DocxCodec.writeDocx(doc, it, password) }
            DocumentFormat.PDF -> FileOutputStream(outFile).use { pdfExporter.exportToPdf(doc, it, customFonts, password) }
            DocumentFormat.RTF, DocumentFormat.DOC -> outFile.writeText(TextFormatCodecs.toRtf(doc), Charsets.UTF_8)
            DocumentFormat.TXT -> outFile.writeText(TextFormatCodecs.toPlainText(doc), Charsets.UTF_8)
            DocumentFormat.HTML -> outFile.writeText(TextFormatCodecs.toHtml(doc), Charsets.UTF_8)
            DocumentFormat.ODT -> FileOutputStream(outFile).use { TextFormatCodecs.writeOdt(doc, it) }
        }
        outUri?.let { uri ->
            context.contentResolver.openOutputStream(uri)?.use { dest ->
                FileInputStream(outFile).use { src -> src.copyTo(dest) }
            }
        }
        outFile
    }

    suspend fun createBlankPdf(title: String, customFonts: List<OfficeFontDescriptor>): DocumentEntity =
        withContext(Dispatchers.IO) {
            val id = UUID.randomUUID().toString()
            val file = File(docsDir, "$id.pdf")
            val starter = OfficeDocument(
                id = id,
                title = title,
                format = DocumentFormat.PDF,
                filePath = file.absolutePath,
                blocks = listOf(ParagraphBlock(runs = listOf(TextRun(text = title, fontSizePt = 18f, bold = true))))
            )
            FileOutputStream(file).use { pdfExporter.exportToPdf(starter, it, customFonts) }
            val entity = DocumentEntity(
                id = id,
                title = title,
                format = DocumentFormat.PDF.name,
                filePath = file.absolutePath,
                sizeBytes = file.length(),
                previewSnippet = title,
                pageCount = 1
            )
            db.documentDao().upsert(entity)
            entity
        }

    // --- AutoSave & Crash Recovery ---

    suspend fun writeRecoverySnapshot(doc: OfficeDocument) = withContext(Dispatchers.IO) {
        runCatching {
            recoveryFile.writeText(DocumentSnapshotCodec.toJson(doc), Charsets.UTF_8)
        }
    }

    suspend fun popRecoverySnapshot(): OfficeDocument? = withContext(Dispatchers.IO) {
        if (!recoveryFile.exists()) return@withContext null
        runCatching {
            DocumentSnapshotCodec.fromJson(recoveryFile.readText(Charsets.UTF_8))
        }.getOrNull()
    }

    suspend fun clearRecoverySnapshot() = withContext(Dispatchers.IO) {
        if (recoveryFile.exists()) recoveryFile.delete()
    }

    // --- Version History ---

    suspend fun saveVersionSnapshot(doc: OfficeDocument, label: String) = withContext(Dispatchers.IO) {
        val snapId = UUID.randomUUID().toString()
        val snapFile = File(versionsDir, "${doc.id}_$snapId.json")
        snapFile.writeText(DocumentSnapshotCodec.toJson(doc), Charsets.UTF_8)
        db.versionDao().insert(
            DocumentVersionEntity(
                id = snapId,
                documentId = doc.id,
                label = label,
                snapshotPath = snapFile.absolutePath,
                sizeBytes = snapFile.length()
            )
        )
    }

    suspend fun loadVersionSnapshot(version: DocumentVersionEntity): OfficeDocument? =
        withContext(Dispatchers.IO) {
            val f = File(version.snapshotPath)
            if (!f.exists()) null else DocumentSnapshotCodec.fromJson(f.readText(Charsets.UTF_8))
        }

    // --- File Management & Local Backup ---

    suspend fun createFolder(name: String, isSecureVault: Boolean = false) {
        db.folderDao().upsert(FolderEntity(id = UUID.randomUUID().toString(), name = name, isSecureVault = isSecureVault))
    }

    suspend fun renameDocument(id: String, newTitle: String) = db.documentDao().rename(id, newTitle)
    suspend fun softDeleteDocument(id: String) = db.documentDao().softDelete(id)
    suspend fun restoreDocument(id: String) = db.documentDao().restore(id)
    suspend fun permanentlyDeleteDocument(entity: DocumentEntity) = withContext(Dispatchers.IO) {
        File(entity.filePath).delete()
        File(docsDir, "${entity.id}.snapshot.json").delete()
        db.documentDao().deletePermanently(entity.id)
    }
    suspend fun togglePin(entity: DocumentEntity) = db.documentDao().setPinned(entity.id, !entity.isPinned)
    suspend fun toggleFavorite(entity: DocumentEntity) = db.documentDao().setFavorite(entity.id, !entity.isFavorite)
    suspend fun moveToFolder(docId: String, folderId: String?) = db.documentDao().moveToFolder(docId, folderId)

    suspend fun copyDocument(entity: DocumentEntity): DocumentEntity = withContext(Dispatchers.IO) {
        val newId = UUID.randomUUID().toString()
        val srcFile = File(entity.filePath)
        val ext = srcFile.extension.ifBlank { "docx" }
        val dstFile = File(docsDir, "$newId.$ext")
        if (srcFile.exists()) srcFile.copyTo(dstFile, overwrite = true)
        val srcSnap = File(docsDir, "${entity.id}.snapshot.json")
        if (srcSnap.exists()) srcSnap.copyTo(File(docsDir, "$newId.snapshot.json"), overwrite = true)

        val copy = entity.copy(
            id = newId,
            title = "${entity.title} (Copy)",
            filePath = dstFile.absolutePath,
            isPinned = false,
            createdAt = System.currentTimeMillis(),
            modifiedAt = System.currentTimeMillis()
        )
        db.documentDao().upsert(copy)
        copy
    }

    suspend fun saveUserTemplate(doc: OfficeDocument, category: String = "Custom") = withContext(Dispatchers.IO) {
        val id = UUID.randomUUID().toString()
        val f = File(docsDir, "tpl_$id.json")
        f.writeText(DocumentSnapshotCodec.toJson(doc), Charsets.UTF_8)
        db.templateDao().upsert(
            UserTemplateEntity(
                id = id,
                title = doc.title,
                category = category,
                description = "Saved user template",
                filePath = f.absolutePath
            )
        )
    }

    suspend fun loadUserTemplate(tpl: UserTemplateEntity): OfficeDocument? = withContext(Dispatchers.IO) {
        val f = File(tpl.filePath)
        if (!f.exists()) null else DocumentSnapshotCodec.fromJson(f.readText(Charsets.UTF_8)).copy(
            id = UUID.randomUUID().toString(),
            filePath = null
        )
    }

    suspend fun addClipboardItem(text: String) {
        if (text.isNotBlank()) {
            db.clipboardDao().insert(ClipboardItemEntity(UUID.randomUUID().toString(), text))
        }
    }

    suspend fun deleteClipboardItem(id: String) {
        db.clipboardDao().deleteById(id)
    }

    suspend fun clearClipboardHistory() {
        db.clipboardDao().clear()
    }

    suspend fun createLocalBackupZip(outUri: Uri): Boolean = withContext(Dispatchers.IO) {
        runCatching {
            context.contentResolver.openOutputStream(outUri)?.use { out ->
                ZipOutputStream(out).use { zos ->
                    docsDir.listFiles()?.forEach { f ->
                        if (f.isFile) {
                            zos.putNextEntry(ZipEntry("documents/${f.name}"))
                            f.inputStream().use { it.copyTo(zos) }
                            zos.closeEntry()
                        }
                    }
                }
            }
            true
        }.getOrDefault(false)
    }

    fun shareFile(file: File, mimeType: String) {
        val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
        val intent = Intent(Intent.ACTION_SEND).apply {
            type = mimeType
            putExtra(Intent.EXTRA_STREAM, uri)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        context.startActivity(Intent.createChooser(intent, "Share Document").addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
    }

    fun copyMediaImageToLocal(uri: Uri): String? {
        return runCatching {
            val out = File(mediaDir, "${UUID.randomUUID()}.png")
            context.contentResolver.openInputStream(uri)?.use { input ->
                FileOutputStream(out).use { output -> input.copyTo(output) }
            }
            out.absolutePath
        }.getOrNull()
    }

    fun countWords(doc: OfficeDocument): Int {
        var total = 0
        doc.blocks.forEach { b ->
            when (b) {
                is ParagraphBlock -> {
                    val t = b.plainText().trim()
                    if (t.isNotEmpty()) total += t.split(Regex("\\s+")).size
                }
                is TableBlock -> b.rows.forEach { r ->
                    r.cells.forEach { c ->
                        if (c.text.isNotBlank()) total += c.text.trim().split(Regex("\\s+")).size
                    }
                }
                else -> Unit
            }
        }
        return total
    }

    fun countChars(doc: OfficeDocument): Int {
        return doc.blocks.sumOf { b ->
            when (b) {
                is ParagraphBlock -> b.plainText().length
                is TableBlock -> b.rows.sumOf { r -> r.cells.sumOf { it.text.length } }
                else -> 0
            }
        }
    }

    private fun resolveFileName(uri: Uri): String? {
        context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { c ->
            if (c.moveToFirst()) {
                val i = c.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                if (i >= 0) return c.getString(i)
            }
        }
        return uri.lastPathSegment?.substringAfterLast('/')
    }
}
