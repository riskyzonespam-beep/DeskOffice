package com.example.deskoffice.data.local

import android.content.Context
import androidx.room.Dao
import androidx.room.Database
import androidx.room.Delete
import androidx.room.Entity
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.PrimaryKey
import androidx.room.Query
import androidx.room.Room
import androidx.room.RoomDatabase
import kotlinx.coroutines.flow.Flow

@Entity(tableName = "documents")
data class DocumentEntity(
    @PrimaryKey val id: String,
    val title: String,
    val format: String,
    val filePath: String,
    val folderId: String? = null,
    val sizeBytes: Long = 0L,
    val isPinned: Boolean = false,
    val isFavorite: Boolean = false,
    val isDeleted: Boolean = false,
    val deletedAt: Long? = null,
    val isSecured: Boolean = false,
    val isRecovered: Boolean = false,
    val previewSnippet: String = "",
    val pageCount: Int = 1,
    val wordCount: Int = 0,
    val createdAt: Long = System.currentTimeMillis(),
    val modifiedAt: Long = System.currentTimeMillis(),
    val lastOpenedAt: Long = System.currentTimeMillis()
)

@Entity(tableName = "folders")
data class FolderEntity(
    @PrimaryKey val id: String,
    val name: String,
    val parentId: String? = null,
    val isSecureVault: Boolean = false,
    val createdAt: Long = System.currentTimeMillis()
)

@Entity(tableName = "document_versions")
data class DocumentVersionEntity(
    @PrimaryKey val id: String,
    val documentId: String,
    val label: String,
    val snapshotPath: String,
    val sizeBytes: Long,
    val createdAt: Long = System.currentTimeMillis()
)

@Entity(tableName = "custom_fonts")
data class CustomFontEntity(
    @PrimaryKey val id: String,
    val displayName: String,
    val filePath: String,
    val format: String, // TTF, OTF, TTC
    val category: String, // Bengali, English, Custom
    val isFavorite: Boolean = false,
    val lastUsedAt: Long = 0L,
    val embeddable: Boolean = true,
    val fileSizeBytes: Long = 0L,
    val installedAt: Long = System.currentTimeMillis()
)

@Entity(tableName = "templates")
data class UserTemplateEntity(
    @PrimaryKey val id: String,
    val title: String,
    val category: String,
    val description: String,
    val filePath: String,
    val isBuiltIn: Boolean = false,
    val createdAt: Long = System.currentTimeMillis()
)

@Entity(tableName = "clipboard_history")
data class ClipboardItemEntity(
    @PrimaryKey val id: String,
    val text: String,
    val createdAt: Long = System.currentTimeMillis()
)

@Dao
interface DocumentDao {
    @Query("SELECT * FROM documents WHERE isDeleted = 0 ORDER BY isPinned DESC, modifiedAt DESC")
    fun observeAllActive(): Flow<List<DocumentEntity>>

    @Query("SELECT * FROM documents WHERE isDeleted = 0 ORDER BY lastOpenedAt DESC LIMIT 25")
    fun observeRecent(): Flow<List<DocumentEntity>>

    @Query("SELECT * FROM documents WHERE isDeleted = 0 AND isPinned = 1 ORDER BY modifiedAt DESC")
    fun observePinned(): Flow<List<DocumentEntity>>

    @Query("SELECT * FROM documents WHERE isDeleted = 0 AND isFavorite = 1 ORDER BY modifiedAt DESC")
    fun observeFavorites(): Flow<List<DocumentEntity>>

    @Query("SELECT * FROM documents WHERE isDeleted = 0 AND isRecovered = 1 ORDER BY modifiedAt DESC")
    fun observeRecovered(): Flow<List<DocumentEntity>>

    @Query("SELECT * FROM documents WHERE isDeleted = 1 ORDER BY deletedAt DESC")
    fun observeDeleted(): Flow<List<DocumentEntity>>

    @Query("SELECT * FROM documents WHERE id = :id")
    suspend fun getById(id: String): DocumentEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(doc: DocumentEntity)

    @Query("UPDATE documents SET isDeleted = 1, deletedAt = :now WHERE id = :id")
    suspend fun softDelete(id: String, now: Long = System.currentTimeMillis())

    @Query("UPDATE documents SET isDeleted = 0, deletedAt = NULL WHERE id = :id")
    suspend fun restore(id: String)

    @Query("DELETE FROM documents WHERE id = :id")
    suspend fun deletePermanently(id: String)

    @Query("UPDATE documents SET isPinned = :pinned WHERE id = :id")
    suspend fun setPinned(id: String, pinned: Boolean)

    @Query("UPDATE documents SET isFavorite = :favorite WHERE id = :id")
    suspend fun setFavorite(id: String, favorite: Boolean)

    @Query("UPDATE documents SET folderId = :folderId WHERE id = :id")
    suspend fun moveToFolder(id: String, folderId: String?)

    @Query("UPDATE documents SET title = :title, modifiedAt = :now WHERE id = :id")
    suspend fun rename(id: String, title: String, now: Long = System.currentTimeMillis())
}

@Dao
interface FolderDao {
    @Query("SELECT * FROM folders ORDER BY isSecureVault DESC, name ASC")
    fun observeFolders(): Flow<List<FolderEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(folder: FolderEntity)

    @Delete
    suspend fun delete(folder: FolderEntity)
}

@Dao
interface VersionDao {
    @Query("SELECT * FROM document_versions WHERE documentId = :docId ORDER BY createdAt DESC")
    fun observeVersions(docId: String): Flow<List<DocumentVersionEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(version: DocumentVersionEntity)
}

@Dao
interface CustomFontDao {
    @Query("SELECT * FROM custom_fonts ORDER BY isFavorite DESC, lastUsedAt DESC, displayName ASC")
    fun observeAll(): Flow<List<CustomFontEntity>>

    @Query("SELECT * FROM custom_fonts")
    suspend fun getAllOnce(): List<CustomFontEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(font: CustomFontEntity)

    @Query("DELETE FROM custom_fonts WHERE id = :id")
    suspend fun deleteById(id: String)

    @Query("UPDATE custom_fonts SET isFavorite = :fav WHERE id = :id")
    suspend fun setFavorite(id: String, fav: Boolean)

    @Query("UPDATE custom_fonts SET lastUsedAt = :ts WHERE id = :id")
    suspend fun markUsed(id: String, ts: Long = System.currentTimeMillis())
}

@Dao
interface TemplateDao {
    @Query("SELECT * FROM templates ORDER BY isBuiltIn ASC, createdAt DESC")
    fun observeUserTemplates(): Flow<List<UserTemplateEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(template: UserTemplateEntity)

    @Query("DELETE FROM templates WHERE id = :id")
    suspend fun deleteById(id: String)
}

@Dao
interface ClipboardDao {
    @Query("SELECT * FROM clipboard_history ORDER BY createdAt DESC LIMIT 20")
    fun observeHistory(): Flow<List<ClipboardItemEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(item: ClipboardItemEntity)

    @Query("DELETE FROM clipboard_history WHERE id = :id")
    suspend fun deleteById(id: String)

    @Query("DELETE FROM clipboard_history")
    suspend fun clear()
}

@Database(
    entities = [
        DocumentEntity::class,
        FolderEntity::class,
        DocumentVersionEntity::class,
        CustomFontEntity::class,
        UserTemplateEntity::class,
        ClipboardItemEntity::class
    ],
    version = 1,
    exportSchema = false
)
abstract class OfficeDatabase : RoomDatabase() {
    abstract fun documentDao(): DocumentDao
    abstract fun folderDao(): FolderDao
    abstract fun versionDao(): VersionDao
    abstract fun customFontDao(): CustomFontDao
    abstract fun templateDao(): TemplateDao
    abstract fun clipboardDao(): ClipboardDao

    companion object {
        @Volatile
        private var INSTANCE: OfficeDatabase? = null

        fun getInstance(context: Context): OfficeDatabase {
            return INSTANCE ?: synchronized(this) {
                INSTANCE ?: Room.databaseBuilder(
                    context.applicationContext,
                    OfficeDatabase::class.java,
                    "desk_office_db"
                ).build().also { INSTANCE = it }
            }
        }
    }
}
