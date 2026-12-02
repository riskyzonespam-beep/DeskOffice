package com.example.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

private val LightOfficeColorScheme = lightColorScheme(
    primary = WordBluePrimary,
    onPrimary = Color.White,
    primaryContainer = WordBlueTint,
    onPrimaryContainer = WordBlueDark,
    secondary = AcrobatRedPrimary,
    onSecondary = Color.White,
    secondaryContainer = AcrobatRedTint,
    onSecondaryContainer = AcrobatRedDark,
    background = WorkspaceGrayLight,
    onBackground = RibbonTextPrimaryLight,
    surface = RibbonCardLight,
    onSurface = RibbonTextPrimaryLight,
    surfaceVariant = RibbonSurfaceLight,
    onSurfaceVariant = RibbonGroupLabelLight,
    outline = RibbonBorderLight
)

private val DarkOfficeColorScheme = darkColorScheme(
    primary = WordBlueLight,
    onPrimary = Color.White,
    primaryContainer = WordBlueDark,
    onPrimaryContainer = WordBlueTint,
    secondary = AcrobatRedPrimary,
    onSecondary = Color.White,
    secondaryContainer = AcrobatRedDark,
    onSecondaryContainer = AcrobatRedTint,
    background = WorkspaceGrayDark,
    onBackground = RibbonTextPrimaryDark,
    surface = RibbonCardDark,
    onSurface = RibbonTextPrimaryDark,
    surfaceVariant = RibbonSurfaceDark,
    onSurfaceVariant = RibbonGroupLabelDark,
    outline = RibbonBorderDark
)

@Composable
fun DeskOfficeTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    content: @Composable () -> Unit
) {
    val colorScheme = if (darkTheme) DarkOfficeColorScheme else LightOfficeColorScheme
    MaterialTheme(
        colorScheme = colorScheme,
        typography = Typography,
        content = content
    )
}
