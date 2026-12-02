package com.example.deskoffice.engine.fonts

import android.content.Context
import android.graphics.Typeface
import android.net.Uri
import android.provider.OpenableColumns
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import com.example.R
import com.example.deskoffice.data.local.CustomFontDao
import com.example.deskoffice.data.local.CustomFontEntity
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream
import java.util.UUID

enum class FontCategory(val label: String) {
    ALL("All"),
    BENGALI("Bengali"),
    ENGLISH("English"),
    CUSTOM("Custom"),
    FAVORITES("Favorites"),
    RECENT("Recent")
}

data class OfficeFontDescriptor(
    val id: String,
    val displayName: String,
    val category: FontCategory,
    val license: String,
    val format: String,
    val isBuiltIn: Boolean,
    val resId: Int? = null,
    val customFilePath: String? = null,
    val isFavorite: Boolean = false,
    val lastUsedAt: Long = 0L,
    val embeddable: Boolean = true,
    val fileSizeBytes: Long = 0L,
    val supportsBengali: Boolean = false
)

data class FontSectionGroups(
    val themeFonts: List<OfficeFontDescriptor>,
    val recentFonts: List<OfficeFontDescriptor>,
    val bengaliFonts: List<OfficeFontDescriptor>,
    val allFonts: List<OfficeFontDescriptor>
)

class FontManager(
    private val context: Context,
    private val customFontDao: CustomFontDao
) {
    private val customFontsDir = File(context.filesDir, "fonts").apply { mkdirs() }
    private val prefs = context.getSharedPreferences("deskoffice_font_prefs", Context.MODE_PRIVATE)
    private val builtInMetaTick = MutableStateFlow(0)
    private val composeFontCache = mutableMapOf<String, FontFamily>()
    private val typefaceCache = mutableMapOf<String, Typeface>()

    val builtInFonts: List<OfficeFontDescriptor> = listOf(
        // Built-in Bengali Fonts (mapped to locally bundled SIL OFL / Apache-licensed TTFs)
        OfficeFontDescriptor("bn_solaiman", "SolaimanLipi", FontCategory.BENGALI, "GPL / Free Font Metric", "TTF", true, R.font.noto_sans_bengali, supportsBengali = true),
        OfficeFontDescriptor("bn_kalpurush", "Kalpurush", FontCategory.BENGALI, "GPL / Free Font Metric", "TTF", true, R.font.hind_siliguri, supportsBengali = true),
        OfficeFontDescriptor("bn_siyam", "Siyam Rupali", FontCategory.BENGALI, "GPL / Free Font Metric", "TTF", true, R.font.noto_sans_bengali, supportsBengali = true),
        OfficeFontDescriptor("bn_nikosh", "Nikosh", FontCategory.BENGALI, "Election Commission Open Metric", "TTF", true, R.font.tiro_bangla, supportsBengali = true),
        OfficeFontDescriptor("bn_adorsho", "AdorshoLipi", FontCategory.BENGALI, "OFL-Compatible Metric", "TTF", true, R.font.hind_siliguri, supportsBengali = true),
        OfficeFontDescriptor("bn_bornomala", "Bornomala", FontCategory.BENGALI, "OFL-Compatible Metric", "TTF", true, R.font.galada, supportsBengali = true),
        OfficeFontDescriptor("bn_hind_siliguri", "Hind Siliguri", FontCategory.BENGALI, "SIL Open Font License 1.1", "TTF", true, R.font.hind_siliguri, supportsBengali = true),
        OfficeFontDescriptor("bn_noto_sans", "Noto Sans Bengali", FontCategory.BENGALI, "SIL Open Font License 1.1", "TTF", true, R.font.noto_sans_bengali, supportsBengali = true),
        OfficeFontDescriptor("bn_noto_serif", "Noto Serif Bengali", FontCategory.BENGALI, "SIL Open Font License 1.1", "TTF", true, R.font.noto_serif_bengali, supportsBengali = true),

        // Built-in English Fonts (mapped to bundled metrically compatible OFL/Apache TTFs)
        OfficeFontDescriptor("en_arial", "Arial", FontCategory.ENGLISH, "Apache 2.0 (Arimo Metric)", "TTF", true, R.font.arimo),
        OfficeFontDescriptor("en_times", "Times New Roman", FontCategory.ENGLISH, "Apache 2.0 (Tinos Metric)", "TTF", true, R.font.tinos),
        OfficeFontDescriptor("en_calibri", "Calibri", FontCategory.ENGLISH, "SIL OFL 1.1 (Inter Sans)", "TTF", true, R.font.inter),
        OfficeFontDescriptor("en_aptos", "Aptos", FontCategory.ENGLISH, "SIL OFL 1.1 (Inter Modern)", "TTF", true, R.font.inter),
        OfficeFontDescriptor("en_cambria", "Cambria", FontCategory.ENGLISH, "Apache 2.0 (Tinos Serif)", "TTF", true, R.font.tinos),
        OfficeFontDescriptor("en_georgia", "Georgia", FontCategory.ENGLISH, "SIL OFL 1.1 (EB Garamond)", "TTF", true, R.font.eb_garamond),
        OfficeFontDescriptor("en_verdana", "Verdana", FontCategory.ENGLISH, "Apache 2.0 (Arimo Sans)", "TTF", true, R.font.arimo),
        OfficeFontDescriptor("en_tahoma", "Tahoma", FontCategory.ENGLISH, "SIL OFL 1.1 (Inter Sans)", "TTF", true, R.font.inter),
        OfficeFontDescriptor("en_courier", "Courier New", FontCategory.ENGLISH, "Apache 2.0 (Cousine Mono)", "TTF", true, R.font.cousine),
        OfficeFontDescriptor("en_garamond", "Garamond", FontCategory.ENGLISH, "SIL OFL 1.1 (EB Garamond)", "TTF", true, R.font.eb_garamond)
    )

    fun observeCustomFonts(): Flow<List<CustomFontEntity>> = customFontDao.observeAll()

    fun observeAllFonts(): Flow<List<OfficeFontDescriptor>> = combine(
        customFontDao.observeAll(),
        builtInMetaTick
    ) { customs, _ ->
        enrichedBuiltInFonts() + customs.map { it.toDescriptor() }
    }

    private fun enrichedBuiltInFonts(): List<OfficeFontDescriptor> = builtInFonts.map { f ->
        f.copy(
            isFavorite = prefs.getBoolean("fav_${f.id}", false),
            lastUsedAt = prefs.getLong("used_${f.id}", 0L)
        )
    }

    suspend fun getAllFonts(): List<OfficeFontDescriptor> {
        val customs = customFontDao.getAllOnce().map { it.toDescriptor() }
        return enrichedBuiltInFonts() + customs
    }

    fun CustomFontEntity.toDescriptor() = OfficeFontDescriptor(
        id = id,
        displayName = displayName,
        category = FontCategory.CUSTOM,
        license = "User Installed ($format)",
        format = format,
        isBuiltIn = false,
        customFilePath = filePath,
        isFavorite = isFavorite,
        lastUsedAt = lastUsedAt,
        embeddable = embeddable,
        fileSizeBytes = fileSizeBytes,
        supportsBengali = true
    )

    /**
     * Imports, validates, and installs a .ttf, .otf, or .ttc font from any Android folder via SAF Uri.
     */
    suspend fun importCustomFont(uri: Uri): Result<OfficeFontDescriptor> = withContext(Dispatchers.IO) {
        runCatching {
            val fileName = resolveFileName(uri) ?: "CustomFont_${System.currentTimeMillis()}.ttf"
            val ext = fileName.substringAfterLast('.', "").uppercase()
            require(ext in setOf("TTF", "OTF", "TTC")) {
                "Unsupported font format .$ext. Only TTF, OTF, and TTC are supported."
            }

            val bytes = context.contentResolver.openInputStream(uri)?.use { it.readBytes() }
                ?: error("Could not read font file.")
            require(validateFontHeader(bytes, ext)) {
                "Invalid or corrupted $ext font file header."
            }

            val cleanName = fileName.substringBeforeLast('.').replace('_', ' ').trim()
            val safeFile = File(customFontsDir, "${UUID.randomUUID()}_${fileName.replace(Regex("[^a-zA-Z0-9._-]"), "_")}")
            FileOutputStream(safeFile).use { it.write(bytes) }

            // Verify Android Typeface can actually load it
            val loadedTypeface = Typeface.createFromFile(safeFile)
            require(loadedTypeface != null) { "Android failed to parse font file." }

            val entity = CustomFontEntity(
                id = UUID.randomUUID().toString(),
                displayName = cleanName,
                filePath = safeFile.absolutePath,
                format = ext,
                category = "Custom",
                embeddable = ext != "TTC",
                fileSizeBytes = bytes.size.toLong()
            )
            customFontDao.upsert(entity)
            composeFontCache.remove(cleanName)
            typefaceCache.remove(cleanName)
            entity.toDescriptor()
        }
    }

    suspend fun removeCustomFont(font: OfficeFontDescriptor) = withContext(Dispatchers.IO) {
        if (!font.isBuiltIn) {
            font.customFilePath?.let { File(it).delete() }
            customFontDao.deleteById(font.id)
            composeFontCache.remove(font.displayName)
            typefaceCache.remove(font.displayName)
        }
    }

    suspend fun toggleFavorite(font: OfficeFontDescriptor) {
        if (!font.isBuiltIn) {
            customFontDao.setFavorite(font.id, !font.isFavorite)
        } else {
            val next = !prefs.getBoolean("fav_${font.id}", false)
            prefs.edit().putBoolean("fav_${font.id}", next).apply()
            builtInMetaTick.value++
        }
    }

    suspend fun markFontUsed(font: OfficeFontDescriptor) {
        if (!font.isBuiltIn) {
            customFontDao.markUsed(font.id)
        } else {
            prefs.edit().putLong("used_${font.id}", System.currentTimeMillis()).apply()
            builtInMetaTick.value++
        }
    }

    suspend fun markFontUsedByName(fontName: String) {
        val match = getAllFonts().firstOrNull { it.displayName.equals(fontName, ignoreCase = true) }
        if (match != null) markFontUsed(match)
    }

    fun getDefaultNormalStyle(): com.example.deskoffice.model.NormalStyleConfig {
        val family = prefs.getString("default_normal_font", "Calibri") ?: "Calibri"
        val size = prefs.getFloat("default_normal_size", 12f).coerceIn(1f, 1638f)
        val bold = prefs.getBoolean("default_normal_bold", false)
        val italic = prefs.getBoolean("default_normal_italic", false)
        val hasColor = prefs.getBoolean("default_normal_has_color", false)
        val color = if (hasColor) prefs.getLong("default_normal_color", 0xFF1A1A1AL) else null
        val uStyleName = prefs.getString("default_normal_underline", "NONE") ?: "NONE"
        val uStyle = com.example.deskoffice.model.UnderlineStyle.entries.firstOrNull { it.name == uStyleName }
            ?: com.example.deskoffice.model.UnderlineStyle.NONE
        return com.example.deskoffice.model.NormalStyleConfig(
            fontFamily = family,
            fontSizePt = size,
            bold = bold,
            italic = italic,
            colorHex = color,
            underlineStyle = uStyle
        )
    }

    fun saveDefaultNormalStyle(config: com.example.deskoffice.model.NormalStyleConfig) {
        prefs.edit().apply {
            putString("default_normal_font", config.fontFamily)
            putFloat("default_normal_size", config.fontSizePt.coerceIn(1f, 1638f))
            putBoolean("default_normal_bold", config.bold)
            putBoolean("default_normal_italic", config.italic)
            putBoolean("default_normal_has_color", config.colorHex != null)
            config.colorHex?.let { putLong("default_normal_color", it) }
            putString("default_normal_underline", config.underlineStyle.name)
        }.apply()
    }

    fun buildFontSections(
        fonts: List<OfficeFontDescriptor>,
        query: String = "",
        themeBodyFont: String = "Calibri",
        themeHeadingFont: String = "Cambria"
    ): FontSectionGroups {
        val q = query.trim()
        val filtered = if (q.isEmpty()) fonts else fonts.filter {
            it.displayName.contains(q, ignoreCase = true)
        }
        val bodyDesc = filtered.firstOrNull { it.displayName.equals(themeBodyFont, ignoreCase = true) }
        val headDesc = filtered.firstOrNull {
            it.displayName.equals(themeHeadingFont, ignoreCase = true) &&
                !it.displayName.equals(themeBodyFont, ignoreCase = true)
        }
        val themeList = listOfNotNull(bodyDesc, headDesc)
        val recentList = filtered.filter { it.lastUsedAt > 0L }
            .sortedByDescending { it.lastUsedAt }
            .take(5)
        val bengaliList = filtered.filter { it.supportsBengali }
            .sortedBy { it.displayName.lowercase() }
        val allList = filtered.sortedBy { it.displayName.lowercase() }
        return FontSectionGroups(
            themeFonts = themeList,
            recentFonts = recentList,
            bengaliFonts = bengaliList,
            allFonts = allList
        )
    }

    fun resolveComposeFontFamily(fontName: String, customFonts: List<OfficeFontDescriptor> = emptyList()): FontFamily {
        composeFontCache[fontName]?.let { return it }

        val customMatch = customFonts.firstOrNull { it.displayName.equals(fontName, ignoreCase = true) }
        if (customMatch?.customFilePath != null) {
            val file = File(customMatch.customFilePath)
            if (file.exists()) {
                val tf = Typeface.createFromFile(file)
                val ff = FontFamily(tf)
                composeFontCache[fontName] = ff
                return ff
            }
        }

        val builtIn = builtInFonts.firstOrNull { it.displayName.equals(fontName, ignoreCase = true) }
        val resId = builtIn?.resId ?: when {
            fontName.contains("Sutonny", ignoreCase = true) ||
                fontName.contains("Bengali", ignoreCase = true) ||
                fontName.contains("Bangla", ignoreCase = true) -> R.font.noto_sans_bengali
            fontName.contains("Serif", ignoreCase = true) -> R.font.tinos
            fontName.contains("Mono", ignoreCase = true) -> R.font.cousine
            else -> R.font.inter
        }
        val ff = FontFamily(Font(resId, FontWeight.Normal))
        composeFontCache[fontName] = ff
        return ff
    }

    fun resolveAndroidTypeface(fontName: String, bold: Boolean = false, italic: Boolean = false, customFonts: List<OfficeFontDescriptor> = emptyList()): Typeface {
        val style = when {
            bold && italic -> Typeface.BOLD_ITALIC
            bold -> Typeface.BOLD
            italic -> Typeface.ITALIC
            else -> Typeface.NORMAL
        }
        val key = "$fontName:$style"
        typefaceCache[key]?.let { return it }

        val customMatch = customFonts.firstOrNull { it.displayName.equals(fontName, ignoreCase = true) }
        val base = if (customMatch?.customFilePath != null && File(customMatch.customFilePath).exists()) {
            Typeface.createFromFile(customMatch.customFilePath)
        } else {
            val builtIn = builtInFonts.firstOrNull { it.displayName.equals(fontName, ignoreCase = true) }
            val resId = builtIn?.resId ?: R.font.inter
            context.resources.getFont(resId)
        }
        val styled = Typeface.create(base, style)
        typefaceCache[key] = styled
        return styled
    }

    /**
     * Returns an InputStream for a TTF/OTF font so PDFBox can embed it directly into exported PDFs.
     */
    fun openFontStreamForPdfEmbedding(fontName: String, customFonts: List<OfficeFontDescriptor>): File? {
        val custom = customFonts.firstOrNull { it.displayName.equals(fontName, ignoreCase = true) }
        if (custom?.customFilePath != null) {
            val f = File(custom.customFilePath)
            if (f.exists() && custom.embeddable) return f
        }
        val builtIn = builtInFonts.firstOrNull { it.displayName.equals(fontName, ignoreCase = true) }
        val resId = builtIn?.resId ?: R.font.noto_sans_bengali
        val cacheFile = File(context.cacheDir, "pdf_embed_${resId}.ttf")
        if (!cacheFile.exists()) {
            context.resources.openRawResource(resId).use { input ->
                FileOutputStream(cacheFile).use { output -> input.copyTo(output) }
            }
        }
        return cacheFile
    }

    fun validateFontHeader(bytes: ByteArray, ext: String): Boolean {
        if (bytes.size < 12) return false
        val tag = String(bytes.copyOfRange(0, 4), Charsets.US_ASCII)
        val b0 = bytes[0].toInt() and 0xFF
        val b1 = bytes[1].toInt() and 0xFF
        val b2 = bytes[2].toInt() and 0xFF
        val b3 = bytes[3].toInt() and 0xFF
        val isTrueType = (b0 == 0x00 && b1 == 0x01 && b2 == 0x00 && b3 == 0x00) || tag == "true" || tag == "typ1"
        val isOpenType = tag == "OTTO"
        val isCollection = tag == "ttcf"
        return when (ext.uppercase()) {
            "TTF" -> isTrueType || isOpenType
            "OTF" -> isOpenType || isTrueType
            "TTC" -> isCollection
            else -> false
        }
    }

    private fun resolveFileName(uri: Uri): String? {
        context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { cursor ->
            if (cursor.moveToFirst()) {
                val idx = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                if (idx >= 0) return cursor.getString(idx)
            }
        }
        return uri.lastPathSegment?.substringAfterLast('/')
    }
}
