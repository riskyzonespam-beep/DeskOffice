package com.example.deskoffice

import android.app.Application
import com.example.deskoffice.data.OfficeRepository
import com.example.deskoffice.data.local.OfficeDatabase
import com.example.deskoffice.engine.fonts.FontManager
import com.example.deskoffice.engine.formats.DocumentPdfExporter
import com.example.deskoffice.engine.ocr.OfflineOcrEngine
import com.example.deskoffice.engine.pdf.PdfEngine
import com.tom_roush.pdfbox.android.PDFBoxResourceLoader

class DeskOfficeApplication : Application() {

    lateinit var database: OfficeDatabase
        private set
    lateinit var fontManager: FontManager
        private set
    lateinit var pdfExporter: DocumentPdfExporter
        private set
    lateinit var pdfEngine: PdfEngine
        private set
    lateinit var ocrEngine: OfflineOcrEngine
        private set
    lateinit var repository: OfficeRepository
        private set

    override fun onCreate() {
        super.onCreate()
        PDFBoxResourceLoader.init(applicationContext)
        database = OfficeDatabase.getInstance(this)
        fontManager = FontManager(this, database.customFontDao())
        pdfExporter = DocumentPdfExporter(this, fontManager)
        pdfEngine = PdfEngine(this, fontManager)
        ocrEngine = OfflineOcrEngine(this)
        repository = OfficeRepository(this, database, fontManager, pdfExporter, pdfEngine)
    }
}
