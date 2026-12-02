package com.example

import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.deskoffice.ui.pdf.PdfEditorScreen
import com.example.deskoffice.ui.screens.BengaliConverterScreen
import com.example.deskoffice.ui.screens.FontManagerScreen
import com.example.deskoffice.ui.screens.HomeDashboardScreen
import com.example.deskoffice.ui.screens.TemplatesGalleryScreen
import com.example.deskoffice.ui.viewmodel.AppDestination
import com.example.deskoffice.ui.viewmodel.OfficeViewModel
import com.example.deskoffice.ui.word.WordEditorScreen
import com.example.ui.theme.DeskOfficeTheme

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        val incomingUri = if (intent?.action == Intent.ACTION_VIEW) intent.data else null

        setContent {
            val officeVm: OfficeViewModel = viewModel()
            val destination by officeVm.destination.collectAsStateWithLifecycle()
            val isDarkTheme by officeVm.isDarkTheme.collectAsStateWithLifecycle()
            val isBengaliUi by officeVm.isBengaliUi.collectAsStateWithLifecycle()
            val allFonts by officeVm.allFonts.collectAsStateWithLifecycle()

            LaunchedEffect(incomingUri) {
                incomingUri?.let { officeVm.importFile(it) }
            }

            DeskOfficeTheme(darkTheme = isDarkTheme) {
                when (val dest = destination) {
                    AppDestination.Home -> {
                        HomeDashboardScreen(
                            vm = officeVm,
                            isDarkTheme = isDarkTheme,
                            isBengaliUi = isBengaliUi
                        )
                    }
                    is AppDestination.WordEditor -> {
                        WordEditorScreen(
                            initialDocument = dest.document,
                            officeVm = officeVm,
                            allFonts = allFonts,
                            fontManager = officeVm.fontManager,
                            isDarkTheme = isDarkTheme,
                            isBengaliUi = isBengaliUi,
                            onBackHome = { officeVm.navigateHome() }
                        )
                    }
                    is AppDestination.PdfEditor -> {
                        PdfEditorScreen(
                            entity = dest.entity,
                            password = dest.password,
                            officeVm = officeVm,
                            allFonts = allFonts,
                            onBackHome = { officeVm.navigateHome() }
                        )
                    }
                    AppDestination.FontManagerScreen -> {
                        FontManagerScreen(
                            vm = officeVm,
                            fontManager = officeVm.fontManager,
                            allFonts = allFonts,
                            onBack = { officeVm.navigateHome() }
                        )
                    }
                    AppDestination.TemplatesScreen -> {
                        TemplatesGalleryScreen(
                            vm = officeVm,
                            onBack = { officeVm.navigateHome() }
                        )
                    }
                    AppDestination.BengaliConverterScreen -> {
                        BengaliConverterScreen(
                            vm = officeVm,
                            onBack = { officeVm.navigateHome() }
                        )
                    }
                }
            }
        }
    }
}
