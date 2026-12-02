package com.example.deskoffice.ui.word

import android.graphics.Color as AndroidColor
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Palette
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.state.ToggleableState
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.BaselineShift
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextGeometricTransform
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.deskoffice.engine.editor.WordFontSizeSteps
import com.example.deskoffice.engine.fonts.FontManager
import com.example.deskoffice.engine.fonts.OfficeFontDescriptor
import com.example.deskoffice.model.CharacterPositionType
import com.example.deskoffice.model.CharacterSpacingType
import com.example.deskoffice.model.NormalStyleConfig
import com.example.deskoffice.model.OpenTypeLigatures
import com.example.deskoffice.model.OpenTypeNumberForms
import com.example.deskoffice.model.OpenTypeNumberSpacing
import com.example.deskoffice.model.SelectionFormatState
import com.example.deskoffice.model.TextEffect
import com.example.deskoffice.model.TextRun
import com.example.deskoffice.model.UnderlineStyle
import com.example.deskoffice.ui.viewmodel.FontDialogApplySpec
import com.example.ui.theme.WordBluePrimary
import com.example.ui.theme.WordBlueTint
import kotlin.math.roundToInt

/**
 * Word Desktop Theme Colors grid: 10 columns x 6 rows (Base color + 5 tints/shades).
 */
val WORD_THEME_COLOR_COLUMNS: List<List<Long>> = listOf(
    listOf(0xFFFFFFFF, 0xFFF2F2F2, 0xFFD9D9D9, 0xFFBFBFBF, 0xFFA6A6A6, 0xFF808080),
    listOf(0xFF000000, 0xFF7F7F7F, 0xFF595959, 0xFF3F3F3F, 0xFF262626, 0xFF0D0D0D),
    listOf(0xFFE7E6E6, 0xFFD0CECE, 0xFFAEAAAA, 0xFF757070, 0xFF3A3838, 0xFF171616),
    listOf(0xFF44546A, 0xFFD6DCE4, 0xFFADB9CA, 0xFF8496B0, 0xFF333F4F, 0xFF222A35),
    listOf(0xFF4472C4, 0xFFD9E2F3, 0xFFB4C6E7, 0xFF8EAADB, 0xFF2F5496, 0xFF1F3864),
    listOf(0xFFED7D31, 0xFFFBE5D5, 0xFFF7CBAC, 0xFFF4B183, 0xFFC55A11, 0xFF833C0B),
    listOf(0xFFA5A5A5, 0xFFEDEDED, 0xFFDBDBDB, 0xFFC9C9C9, 0xFF7B7B7B, 0xFF525252),
    listOf(0xFFFFC000, 0xFFFFF2CC, 0xFFFFE599, 0xFFFFD966, 0xFFBF8F00, 0xFF806000),
    listOf(0xFF5B9BD5, 0xFFDEEBF6, 0xFFBDD7EE, 0xFF9CC2E5, 0xFF2E75B5, 0xFF1E4E79),
    listOf(0xFF70AD47, 0xFFE2EFDA, 0xFFC6E0B4, 0xFFA9D18E, 0xFF548235, 0xFF385723)
)

val WORD_STANDARD_COLORS: List<Pair<String, Long>> = listOf(
    "Dark Red" to 0xFFC00000L,
    "Red" to 0xFFFF0000L,
    "Orange" to 0xFFFFC000L,
    "Yellow" to 0xFFFFFF00L,
    "Light Green" to 0xFF92D050L,
    "Green" to 0xFF00B050L,
    "Light Blue" to 0xFF00B0F0L,
    "Blue" to 0xFF0070C0L,
    "Dark Blue" to 0xFF002060L,
    "Purple" to 0xFF7030A0L
)

/**
 * Word's exact 15 Text Highlight Colors.
 */
val WORD_HIGHLIGHT_COLORS: List<Pair<String, Long>> = listOf(
    "Yellow" to 0xFFFFFF00L,
    "Bright Green" to 0xFF00FF00L,
    "Turquoise" to 0xFF00FFFFL,
    "Pink" to 0xFFFF00FFL,
    "Blue" to 0xFF0000FFL,
    "Red" to 0xFFFF0000L,
    "Dark Blue" to 0xFF000080L,
    "Teal" to 0xFF008080L,
    "Green" to 0xFF008000L,
    "Violet" to 0xFF800080L,
    "Dark Red" to 0xFF800000L,
    "Dark Yellow" to 0xFF808000L,
    "Gray 50%" to 0xFF808080L,
    "Gray 25%" to 0xFFC0C0C0L,
    "Black" to 0xFF000000L
)

@Composable
fun FontColorPaletteContent(
    selectedColorHex: Long?,
    isAutomaticSelected: Boolean,
    recentColors: List<Long>,
    showAutomatic: Boolean = true,
    onSelectColor: (Long?) -> Unit,
    onOpenMoreColors: () -> Unit
) {
    Column(
        modifier = Modifier
            .width(236.dp)
            .padding(horizontal = 10.dp, vertical = 6.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        if (showAutomatic) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("color_option_automatic")
                    .clip(RoundedCornerShape(4.dp))
                    .background(if (isAutomaticSelected) WordBlueTint else Color.Transparent)
                    .border(
                        width = if (isAutomaticSelected) 1.dp else 0.5.dp,
                        color = if (isAutomaticSelected) WordBluePrimary else MaterialTheme.colorScheme.outline,
                        shape = RoundedCornerShape(4.dp)
                    )
                    .clickable { onSelectColor(null) }
                    .padding(horizontal = 8.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Box(
                    modifier = Modifier
                        .size(16.dp)
                        .background(MaterialTheme.colorScheme.onSurface, RoundedCornerShape(2.dp))
                        .border(0.8.dp, Color.Gray, RoundedCornerShape(2.dp))
                )
                Text("Automatic", fontSize = 12.sp, fontWeight = FontWeight.Medium)
            }
        }

        Text("Theme Colors", fontSize = 10.sp, fontWeight = FontWeight.SemiBold, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
            for (rowIdx in 0 until 6) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(2.dp)
                ) {
                    WORD_THEME_COLOR_COLUMNS.forEachIndexed { colIdx, col ->
                        val hex = col[rowIdx]
                        val isSel = !isAutomaticSelected && selectedColorHex == hex
                        Box(
                            modifier = Modifier
                                .size(20.dp)
                                .testTag("theme_color_${colIdx}_$rowIdx")
                                .background(Color(hex), RoundedCornerShape(2.dp))
                                .border(
                                    width = if (isSel) 2.dp else 0.6.dp,
                                    color = if (isSel) WordBluePrimary else Color(0xFFB0B0B0),
                                    shape = RoundedCornerShape(2.dp)
                                )
                                .clickable { onSelectColor(hex) }
                                .semantics { contentDescription = "Theme color ${colIdx}_$rowIdx" }
                        )
                    }
                }
            }
        }

        Text("Standard Colors", fontSize = 10.sp, fontWeight = FontWeight.SemiBold, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(2.dp)
        ) {
            WORD_STANDARD_COLORS.forEach { (name, hex) ->
                val isSel = !isAutomaticSelected && selectedColorHex == hex
                Box(
                    modifier = Modifier
                        .size(20.dp)
                        .testTag("std_color_${name.lowercase().replace(' ', '_')}")
                        .background(Color(hex), RoundedCornerShape(2.dp))
                        .border(
                            width = if (isSel) 2.dp else 0.6.dp,
                            color = if (isSel) WordBluePrimary else Color(0xFFB0B0B0),
                            shape = RoundedCornerShape(2.dp)
                        )
                        .clickable { onSelectColor(hex) }
                        .semantics { contentDescription = name }
                )
            }
        }

        if (recentColors.isNotEmpty()) {
            Text("Recent Colors", fontSize = 10.sp, fontWeight = FontWeight.SemiBold, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(3.dp)
            ) {
                recentColors.take(8).forEachIndexed { idx, hex ->
                    val isSel = !isAutomaticSelected && selectedColorHex == hex
                    Box(
                        modifier = Modifier
                            .size(20.dp)
                            .testTag("recent_color_$idx")
                            .background(Color(hex), RoundedCornerShape(2.dp))
                            .border(
                                width = if (isSel) 2.dp else 0.6.dp,
                                color = if (isSel) WordBluePrimary else Color(0xFFB0B0B0),
                                shape = RoundedCornerShape(2.dp)
                            )
                            .clickable { onSelectColor(hex) }
                            .semantics { contentDescription = "Recent color #${(hex and 0xFFFFFFL).toString(16).uppercase()}" }
                    )
                }
            }
        }

        HorizontalDivider()
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .testTag("btn_more_colors")
                .clip(RoundedCornerShape(4.dp))
                .clickable(onClick = onOpenMoreColors)
                .padding(horizontal = 6.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Icon(Icons.Default.Palette, contentDescription = null, modifier = Modifier.size(16.dp), tint = WordBluePrimary)
            Text("More Colors...", fontSize = 12.sp, fontWeight = FontWeight.Medium)
        }
    }
}

@Composable
fun MoreColorsDialog(
    initialColorHex: Long,
    title: String = "More Colors",
    onConfirm: (Long) -> Unit,
    onDismiss: () -> Unit
) {
    val initHsv = remember(initialColorHex) {
        val out = FloatArray(3)
        AndroidColor.colorToHSV(initialColorHex.toInt(), out)
        out
    }
    var hue by remember(initialColorHex) { mutableFloatStateOf(initHsv[0]) }
    var sat by remember(initialColorHex) { mutableFloatStateOf(initHsv[1]) }
    var value by remember(initialColorHex) { mutableFloatStateOf(initHsv[2]) }

    fun currentArgb(): Long {
        val argbInt = AndroidColor.HSVToColor(0xFF, floatArrayOf(hue, sat, value))
        return argbInt.toLong() and 0xFFFFFFFFL
    }

    val curArgb = currentArgb()
    val r = ((curArgb shr 16) and 0xFFL).toInt()
    val g = ((curArgb shr 8) and 0xFFL).toInt()
    val b = (curArgb and 0xFFL).toInt()
    var hexInput by remember(curArgb) {
        mutableStateOf(String.format("#%02X%02X%02X", r, g, b))
    }

    fun updateFromRgb(nr: Int, ng: Int, nb: Int) {
        val out = FloatArray(3)
        AndroidColor.RGBToHSV(nr.coerceIn(0, 255), ng.coerceIn(0, 255), nb.coerceIn(0, 255), out)
        hue = out[0]
        sat = out[1]
        value = out[2]
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        modifier = Modifier.testTag("more_colors_dialog"),
        title = { Text(title, fontSize = 16.sp, fontWeight = FontWeight.SemiBold) },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                // Interactive Saturation & Value Spectrum Box
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(140.dp)
                        .clip(RoundedCornerShape(6.dp))
                        .border(1.dp, MaterialTheme.colorScheme.outline, RoundedCornerShape(6.dp))
                ) {
                    Canvas(
                        modifier = Modifier
                            .fillMaxSize()
                            .testTag("hsv_spectrum_pad")
                            .pointerInput(hue) {
                                detectTapGestures { pos ->
                                    sat = (pos.x / size.width).coerceIn(0f, 1f)
                                    value = 1f - (pos.y / size.height).coerceIn(0f, 1f)
                                }
                            }
                            .pointerInput(hue) {
                                detectDragGestures { change, _ ->
                                    change.consume()
                                    sat = (change.position.x / size.width).coerceIn(0f, 1f)
                                    value = 1f - (change.position.y / size.height).coerceIn(0f, 1f)
                                }
                            }
                    ) {
                        val huePure = Color(AndroidColor.HSVToColor(floatArrayOf(hue, 1f, 1f)))
                        drawRect(brush = Brush.horizontalGradient(listOf(Color.White, huePure)))
                        drawRect(brush = Brush.verticalGradient(listOf(Color.Transparent, Color.Black)))
                        val cx = sat * size.width
                        val cy = (1f - value) * size.height
                        drawCircle(Color.White, radius = 7.dp.toPx(), center = Offset(cx, cy), style = Stroke(width = 2.dp.toPx()))
                        drawCircle(Color.Black, radius = 5.dp.toPx(), center = Offset(cx, cy), style = Stroke(width = 1.dp.toPx()))
                    }
                }

                Text("Hue (${hue.roundToInt()}°)", fontSize = 11.sp)
                Slider(
                    value = hue,
                    onValueChange = { hue = it },
                    valueRange = 0f..360f,
                    modifier = Modifier.testTag("slider_color_hue")
                )

                // RGB Sliders
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text("R", fontSize = 11.sp, modifier = Modifier.width(16.dp))
                    Slider(value = r.toFloat(), onValueChange = { updateFromRgb(it.roundToInt(), g, b) }, valueRange = 0f..255f, modifier = Modifier.weight(1f))
                    Text("$r", fontSize = 11.sp, modifier = Modifier.width(28.dp))
                }
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text("G", fontSize = 11.sp, modifier = Modifier.width(16.dp))
                    Slider(value = g.toFloat(), onValueChange = { updateFromRgb(r, it.roundToInt(), b) }, valueRange = 0f..255f, modifier = Modifier.weight(1f))
                    Text("$g", fontSize = 11.sp, modifier = Modifier.width(28.dp))
                }
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text("B", fontSize = 11.sp, modifier = Modifier.width(16.dp))
                    Slider(value = b.toFloat(), onValueChange = { updateFromRgb(r, g, it.roundToInt()) }, valueRange = 0f..255f, modifier = Modifier.weight(1f))
                    Text("$b", fontSize = 11.sp, modifier = Modifier.width(28.dp))
                }

                // Hex input & New/Current Preview
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    OutlinedTextField(
                        value = hexInput,
                        onValueChange = { raw ->
                            hexInput = raw
                            val cleaned = raw.trim().removePrefix("#")
                            if (cleaned.length == 6) {
                                val parsed = cleaned.toLongOrNull(16)
                                if (parsed != null) {
                                    val nr = ((parsed shr 16) and 0xFF).toInt()
                                    val ng = ((parsed shr 8) and 0xFF).toInt()
                                    val nb = (parsed and 0xFF).toInt()
                                    updateFromRgb(nr, ng, nb)
                                }
                            }
                        },
                        label = { Text("Hex (#RRGGBB)") },
                        singleLine = true,
                        modifier = Modifier
                            .weight(1f)
                            .testTag("input_more_color_hex")
                    )
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Text("New", fontSize = 10.sp)
                        Box(
                            modifier = Modifier
                                .size(38.dp, 22.dp)
                                .background(Color(curArgb))
                                .border(0.8.dp, Color.Gray)
                        )
                        Box(
                            modifier = Modifier
                                .size(38.dp, 22.dp)
                                .background(Color(initialColorHex))
                                .border(0.8.dp, Color.Gray)
                        )
                        Text("Current", fontSize = 10.sp)
                    }
                }
            }
        },
        confirmButton = {
            Button(
                onClick = { onConfirm(curArgb) },
                modifier = Modifier.testTag("btn_more_color_ok")
            ) { Text("OK") }
        },
        dismissButton = {
            TextButton(
                onClick = onDismiss,
                modifier = Modifier.testTag("btn_more_color_cancel")
            ) { Text("Cancel") }
        }
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun FontPropertiesDialog(
    initialState: SelectionFormatState,
    samplePreviewText: String,
    allFonts: List<OfficeFontDescriptor>,
    fontManager: FontManager,
    onApply: (FontDialogApplySpec) -> Unit,
    onSetAsDefault: (NormalStyleConfig, Boolean) -> Unit,
    onDismiss: () -> Unit
) {
    var activeTab by remember { mutableIntStateOf(0) } // 0 = Font, 1 = Advanced

    var fontFamily by remember { mutableStateOf(initialState.fontFamily) }
    var fontQuery by remember { mutableStateOf(initialState.fontFamily ?: "") }
    var bold by remember { mutableStateOf<Boolean?>(if (initialState.boldMixed) null else initialState.bold) }
    var italic by remember { mutableStateOf<Boolean?>(if (initialState.italicMixed) null else initialState.italic) }
    var fontSizePt by remember { mutableStateOf(initialState.fontSizePt) }
    var fontSizeText by remember { mutableStateOf(initialState.fontSizePt?.let { WordFontSizeSteps.format(it) } ?: "") }

    var colorHex by remember { mutableStateOf(initialState.colorHex) }
    var updateColor by remember { mutableStateOf(false) }

    var underlineStyle by remember { mutableStateOf(initialState.underlineStyle) }
    var underlineColorHex by remember { mutableStateOf(initialState.underlineColorHex) }
    var updateUnderlineColor by remember { mutableStateOf(false) }
    var showUnderlineDropdown by remember { mutableStateOf(false) }
    var showFontColorDropdown by remember { mutableStateOf(false) }
    var showUnderlineColorDropdown by remember { mutableStateOf(false) }
    var showMoreColorTarget by remember { mutableStateOf<String?>(null) } // "font" or "underline"

    var strikethrough by remember { mutableStateOf<Boolean?>(if (initialState.strikethroughMixed) null else initialState.strikethrough) }
    var doubleStrikethrough by remember { mutableStateOf<Boolean?>(if (initialState.doubleStrikethroughMixed) null else initialState.doubleStrikethrough) }
    var superscript by remember { mutableStateOf<Boolean?>(if (initialState.superscriptMixed) null else initialState.superscript) }
    var subscript by remember { mutableStateOf<Boolean?>(if (initialState.subscriptMixed) null else initialState.subscript) }
    var smallCaps by remember { mutableStateOf<Boolean?>(if (initialState.smallCapsMixed) null else initialState.smallCaps) }
    var allCaps by remember { mutableStateOf<Boolean?>(if (initialState.allCapsMixed) null else initialState.allCaps) }
    var hidden by remember { mutableStateOf<Boolean?>(if (initialState.hiddenMixed) null else initialState.hidden) }

    // Text Effects state (from bottom-bar "Text Effects..." button)
    var textEffect by remember { mutableStateOf(initialState.textEffect) }
    var textEffectPreset by remember { mutableStateOf(initialState.textEffectPreset) }
    var textEffectColorHex by remember { mutableStateOf(initialState.textEffectColorHex) }
    var updateTextEffect by remember { mutableStateOf(false) }
    var showTextEffectsDialog by remember { mutableStateOf(false) }

    // Advanced tab: Character Spacing
    var scalePercent by remember { mutableStateOf(initialState.textScalePercent) }
    var scaleText by remember { mutableStateOf(initialState.textScalePercent?.toString() ?: "") }

    val initSpacingType = initialState.spacingType ?: when {
        initialState.characterSpacingEm == null -> null
        (initialState.characterSpacingEm * (initialState.fontSizePt ?: 12f)) > 0.05f -> CharacterSpacingType.EXPANDED
        (initialState.characterSpacingEm * (initialState.fontSizePt ?: 12f)) < -0.05f -> CharacterSpacingType.CONDENSED
        else -> CharacterSpacingType.NORMAL
    }
    var spacingType by remember { mutableStateOf(initSpacingType) }
    val initSpacingMag = initialState.spacingByPt
        ?: kotlin.math.abs((initialState.characterSpacingEm ?: 0f) * (initialState.fontSizePt ?: 12f))
    var spacingByPt by remember {
        mutableStateOf(
            if (initSpacingType == null) "" else WordFontSizeSteps.format(initSpacingMag.takeIf { it > 0.05f } ?: 1f)
        )
    }

    val initPosType = initialState.positionType ?: when {
        initialState.baselineShiftPt == null -> null
        initialState.baselineShiftPt > 0.05f -> CharacterPositionType.RAISED
        initialState.baselineShiftPt < -0.05f -> CharacterPositionType.LOWERED
        else -> CharacterPositionType.NORMAL
    }
    var positionType by remember { mutableStateOf(initPosType) }
    val initPosMag = initialState.positionByPt ?: kotlin.math.abs(initialState.baselineShiftPt ?: 0f)
    var positionByPt by remember {
        mutableStateOf(
            if (initPosType == null) "" else WordFontSizeSteps.format(initPosMag.takeIf { it > 0.05f } ?: 3f)
        )
    }

    var kerningEnabled by remember {
        mutableStateOf<Boolean?>(
            if (initialState.kerningMixed) null else (initialState.kerningEnabled ?: (initialState.kerningMinPt != null))
        )
    }
    var kerningPtText by remember {
        mutableStateOf(WordFontSizeSteps.format(initialState.kerningMinPt ?: 12f))
    }
    var dirtyKerning by remember { mutableStateOf(false) }

    // Advanced tab: OpenType Features
    var ligatures by remember { mutableStateOf(initialState.ligatures) }
    var numberSpacing by remember { mutableStateOf(initialState.numberSpacing) }
    var numberForms by remember { mutableStateOf(initialState.numberForms) }
    var stylisticSet by remember { mutableStateOf(initialState.stylisticSet) }
    var contextualAlternates by remember { mutableStateOf(initialState.contextualAlternates) }

    var showLigaturesMenu by remember { mutableStateOf(false) }
    var showNumberSpacingMenu by remember { mutableStateOf(false) }
    var showNumberFormsMenu by remember { mutableStateOf(false) }
    var showStylisticSetMenu by remember { mutableStateOf(false) }

    var showDefaultChoiceDialog by remember { mutableStateOf(false) }

    fun effectiveSpacingPtValue(): Float {
        val mag = spacingByPt.toFloatOrNull()?.coerceIn(0f, 1584f) ?: 0f
        return when (spacingType) {
            CharacterSpacingType.EXPANDED -> mag
            CharacterSpacingType.CONDENSED -> -mag
            else -> 0f
        }
    }

    fun effectivePositionPtValue(): Float {
        val mag = positionByPt.toFloatOrNull()?.coerceIn(0f, 1584f) ?: 0f
        return when (positionType) {
            CharacterPositionType.RAISED -> mag
            CharacterPositionType.LOWERED -> -mag
            else -> 0f
        }
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Surface(
            modifier = Modifier
                .fillMaxWidth(0.95f)
                .widthIn(max = 540.dp)
                .heightIn(max = 680.dp)
                .testTag("font_properties_dialog"),
            shape = RoundedCornerShape(12.dp),
            color = MaterialTheme.colorScheme.surface,
            tonalElevation = 6.dp
        ) {
            Column(modifier = Modifier.padding(14.dp)) {
                Text("Font", fontSize = 17.sp, fontWeight = FontWeight.SemiBold)
                Spacer(Modifier.height(6.dp))

                PrimaryTabRow(selectedTabIndex = activeTab) {
                    Tab(
                        selected = activeTab == 0,
                        onClick = { activeTab = 0 },
                        modifier = Modifier.testTag("tab_font_main"),
                        text = { Text("Font") }
                    )
                    Tab(
                        selected = activeTab == 1,
                        onClick = { activeTab = 1 },
                        modifier = Modifier.testTag("tab_font_advanced"),
                        text = { Text("Advanced") }
                    )
                }

                Spacer(Modifier.height(8.dp))

                Column(
                    modifier = Modifier
                        .weight(1f)
                        .verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    if (activeTab == 0) {
                        // Font Family
                        OutlinedTextField(
                            value = fontQuery,
                            onValueChange = { q ->
                                fontQuery = q
                                val trimmed = q.trim()
                                val exact = allFonts.firstOrNull { it.displayName.equals(trimmed, ignoreCase = true) }
                                if (exact != null) {
                                    fontFamily = exact.displayName
                                } else if (trimmed.isNotEmpty()) {
                                    fontFamily = trimmed
                                }
                            },
                            label = { Text(if (fontFamily == null) "Font (Mixed)" else "Font") },
                            placeholder = { Text("Mixed / Type font name") },
                            singleLine = true,
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("input_dialog_font_family")
                        )

                        val filteredFonts = remember(allFonts, fontQuery) {
                            val q = fontQuery.trim()
                            if (q.isEmpty()) allFonts
                            else allFonts.filter { it.displayName.contains(q, ignoreCase = true) }
                        }
                        LazyColumn(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(104.dp)
                                .border(1.dp, MaterialTheme.colorScheme.outline, RoundedCornerShape(6.dp))
                                .padding(4.dp)
                        ) {
                            items(filteredFonts, key = { it.id }) { fd ->
                                val ff = remember(fd.id) { fontManager.resolveComposeFontFamily(fd.displayName, allFonts) }
                                val isSel = fontFamily != null && fd.displayName.equals(fontFamily, ignoreCase = true)
                                Text(
                                    text = fd.displayName,
                                    fontFamily = ff,
                                    fontSize = 13.sp,
                                    color = if (isSel) WordBluePrimary else MaterialTheme.colorScheme.onSurface,
                                    fontWeight = if (isSel) FontWeight.Bold else FontWeight.Normal,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .background(if (isSel) WordBlueTint else Color.Transparent, RoundedCornerShape(4.dp))
                                        .clickable {
                                            fontFamily = fd.displayName
                                            fontQuery = fd.displayName
                                        }
                                        .padding(horizontal = 8.dp, vertical = 5.dp)
                                )
                            }
                        }

                        // Font Style & Size
                        Text("Font style", fontSize = 11.sp, fontWeight = FontWeight.Medium)
                        Row(
                            modifier = Modifier.horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            val styles = listOf(
                                Triple("Regular", false, false) to "font_style_regular",
                                Triple("Italic", false, true) to "font_style_italic",
                                Triple("Bold", true, false) to "font_style_bold",
                                Triple("Bold Italic", true, true) to "font_style_bold_italic"
                            )
                            styles.forEach { (triple, tag) ->
                                val (lbl, bFlag, iFlag) = triple
                                val selected = bold == bFlag && italic == iFlag
                                FilterChip(
                                    selected = selected,
                                    onClick = { bold = bFlag; italic = iFlag },
                                    label = {
                                        Text(
                                            lbl,
                                            fontWeight = if (bFlag) FontWeight.Bold else FontWeight.Normal,
                                            fontStyle = if (iFlag) FontStyle.Italic else FontStyle.Normal,
                                            fontSize = 11.sp
                                        )
                                    },
                                    modifier = Modifier.testTag(tag)
                                )
                            }
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            OutlinedTextField(
                                value = fontSizeText,
                                onValueChange = { raw ->
                                    fontSizeText = raw
                                    raw.toFloatOrNull()?.let { parsed ->
                                        if (parsed in 1f..1638f) fontSizePt = parsed
                                    }
                                },
                                label = { Text(if (fontSizePt == null) "Size (Mixed)" else "Size (pt)") },
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                                singleLine = true,
                                modifier = Modifier
                                    .width(114.dp)
                                    .testTag("input_dialog_font_size")
                            )
                            Row(
                                modifier = Modifier
                                    .weight(1f)
                                    .horizontalScroll(rememberScrollState()),
                                horizontalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                WordFontSizeSteps.DROPDOWN_SIZES.forEach { sz ->
                                    val isSelected = fontSizePt != null && kotlin.math.abs((fontSizePt ?: 0f) - sz) < 0.05f
                                    FilterChip(
                                        selected = isSelected,
                                        onClick = {
                                            fontSizePt = sz
                                            fontSizeText = WordFontSizeSteps.format(sz)
                                        },
                                        label = { Text(WordFontSizeSteps.format(sz), fontSize = 11.sp) }
                                    )
                                }
                            }
                        }

                        // Font color & Underline style & Underline color
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Box(modifier = Modifier.weight(1f)) {
                                val effectiveIsAuto = colorHex == null && !initialState.isColorMixed
                                OutlinedButton(
                                    onClick = { showFontColorDropdown = true },
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .testTag("btn_dialog_font_color")
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .size(14.dp)
                                            .background(colorHex?.let { Color(it) } ?: MaterialTheme.colorScheme.onSurface, CircleShape)
                                            .border(0.8.dp, Color.Gray, CircleShape)
                                    )
                                    Spacer(Modifier.width(6.dp))
                                    Text(
                                        when {
                                            !updateColor && initialState.isColorMixed -> "Mixed Color"
                                            colorHex == null -> "Automatic"
                                            else -> "Font Color"
                                        },
                                        fontSize = 11.sp,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                                DropdownMenu(expanded = showFontColorDropdown, onDismissRequest = { showFontColorDropdown = false }) {
                                    FontColorPaletteContent(
                                        selectedColorHex = colorHex,
                                        isAutomaticSelected = effectiveIsAuto || (updateColor && colorHex == null),
                                        recentColors = emptyList(),
                                        showAutomatic = true,
                                        onSelectColor = { hex ->
                                            colorHex = hex
                                            updateColor = true
                                            showFontColorDropdown = false
                                        },
                                        onOpenMoreColors = {
                                            showFontColorDropdown = false
                                            showMoreColorTarget = "font"
                                        }
                                    )
                                }
                            }

                            Box(modifier = Modifier.weight(1f)) {
                                OutlinedButton(
                                    onClick = { showUnderlineDropdown = true },
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .testTag("btn_dialog_underline_style")
                                ) {
                                    Text(
                                        underlineStyle?.label ?: "Mixed",
                                        fontSize = 11.sp,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                                DropdownMenu(expanded = showUnderlineDropdown, onDismissRequest = { showUnderlineDropdown = false }) {
                                    UnderlineStyle.entries.forEach { st ->
                                        DropdownMenuItem(
                                            text = { Text(st.label) },
                                            trailingIcon = if (underlineStyle == st) {
                                                { Icon(Icons.Default.Check, null, modifier = Modifier.size(16.dp)) }
                                            } else null,
                                            modifier = Modifier.testTag("dialog_underline_${st.name.lowercase()}"),
                                            onClick = {
                                                underlineStyle = st
                                                showUnderlineDropdown = false
                                            }
                                        )
                                    }
                                }
                            }
                        }

                        if (underlineStyle != UnderlineStyle.NONE) {
                            Box {
                                OutlinedButton(
                                    onClick = { showUnderlineColorDropdown = true },
                                    modifier = Modifier.testTag("btn_dialog_underline_color")
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .size(14.dp)
                                            .background(underlineColorHex?.let { Color(it) } ?: MaterialTheme.colorScheme.onSurface, CircleShape)
                                            .border(0.8.dp, Color.Gray, CircleShape)
                                    )
                                    Spacer(Modifier.width(6.dp))
                                    Text(
                                        when {
                                            !updateUnderlineColor && initialState.underlineColorMixed -> "Underline Color: Mixed"
                                            underlineColorHex == null -> "Underline Color: Automatic"
                                            else -> "Underline Color"
                                        },
                                        fontSize = 11.sp
                                    )
                                }
                                DropdownMenu(expanded = showUnderlineColorDropdown, onDismissRequest = { showUnderlineColorDropdown = false }) {
                                    FontColorPaletteContent(
                                        selectedColorHex = underlineColorHex,
                                        isAutomaticSelected = underlineColorHex == null && (!initialState.underlineColorMixed || updateUnderlineColor),
                                        recentColors = emptyList(),
                                        showAutomatic = true,
                                        onSelectColor = { hex ->
                                            underlineColorHex = hex
                                            updateUnderlineColor = true
                                            showUnderlineColorDropdown = false
                                        },
                                        onOpenMoreColors = {
                                            showUnderlineColorDropdown = false
                                            showMoreColorTarget = "underline"
                                        }
                                    )
                                }
                            }
                        }

                        // Effects (7 Word tri-state checkboxes)
                        Text("Effects", fontSize = 11.sp, fontWeight = FontWeight.Medium)
                        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                            Row(Modifier.fillMaxWidth()) {
                                EffectCheckboxRow(
                                    label = "Strikethrough",
                                    state = strikethrough,
                                    testTag = "chk_effect_strike",
                                    modifier = Modifier.weight(1f)
                                ) { v ->
                                    strikethrough = v
                                    if (v) doubleStrikethrough = false
                                }
                                EffectCheckboxRow(
                                    label = "Small caps",
                                    state = smallCaps,
                                    testTag = "chk_effect_small_caps",
                                    modifier = Modifier.weight(1f)
                                ) { v ->
                                    smallCaps = v
                                    if (v) allCaps = false
                                }
                            }
                            Row(Modifier.fillMaxWidth()) {
                                EffectCheckboxRow(
                                    label = "Double strikethrough",
                                    state = doubleStrikethrough,
                                    testTag = "chk_effect_double_strike",
                                    modifier = Modifier.weight(1f)
                                ) { v ->
                                    doubleStrikethrough = v
                                    if (v) strikethrough = false
                                }
                                EffectCheckboxRow(
                                    label = "All caps",
                                    state = allCaps,
                                    testTag = "chk_effect_all_caps",
                                    modifier = Modifier.weight(1f)
                                ) { v ->
                                    allCaps = v
                                    if (v) smallCaps = false
                                }
                            }
                            Row(Modifier.fillMaxWidth()) {
                                EffectCheckboxRow(
                                    label = "Superscript",
                                    state = superscript,
                                    testTag = "chk_effect_superscript",
                                    modifier = Modifier.weight(1f)
                                ) { v ->
                                    superscript = v
                                    if (v) subscript = false
                                }
                                EffectCheckboxRow(
                                    label = "Hidden",
                                    state = hidden,
                                    testTag = "chk_effect_hidden",
                                    modifier = Modifier.weight(1f)
                                ) { v -> hidden = v }
                            }
                            Row(Modifier.fillMaxWidth()) {
                                EffectCheckboxRow(
                                    label = "Subscript",
                                    state = subscript,
                                    testTag = "chk_effect_subscript",
                                    modifier = Modifier.weight(1f)
                                ) { v ->
                                    subscript = v
                                    if (v) superscript = false
                                }
                                Spacer(Modifier.weight(1f))
                            }
                        }
                    } else {
                        // ADVANCED TAB
                        Text("Character Spacing", fontSize = 12.sp, fontWeight = FontWeight.SemiBold)

                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            OutlinedTextField(
                                value = scaleText,
                                onValueChange = { raw ->
                                    scaleText = raw
                                    raw.toIntOrNull()?.let { scalePercent = it.coerceIn(1, 600) }
                                },
                                label = { Text(if (scalePercent == null) "Scale (Mixed)" else "Scale (%)") },
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                                singleLine = true,
                                modifier = Modifier
                                    .width(108.dp)
                                    .testTag("input_dialog_scale")
                            )
                            Row(
                                modifier = Modifier
                                    .weight(1f)
                                    .horizontalScroll(rememberScrollState()),
                                horizontalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                listOf(200, 150, 100, 90, 80, 66, 50, 33).forEach { pct ->
                                    FilterChip(
                                        selected = scalePercent == pct,
                                        onClick = { scalePercent = pct; scaleText = pct.toString() },
                                        label = { Text("$pct%", fontSize = 11.sp) },
                                        modifier = Modifier.testTag("chip_scale_$pct")
                                    )
                                }
                            }
                        }

                        // Spacing mode + By (pt)
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text("Spacing", fontSize = 11.sp)
                                Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                                    CharacterSpacingType.entries.forEach { mode ->
                                        FilterChip(
                                            selected = spacingType == mode,
                                            onClick = {
                                                spacingType = mode
                                                if (mode != CharacterSpacingType.NORMAL && spacingByPt.isBlank()) {
                                                    spacingByPt = "1"
                                                }
                                            },
                                            label = { Text(mode.label, fontSize = 10.sp) },
                                            modifier = Modifier.testTag("chip_spacing_${mode.label.lowercase()}")
                                        )
                                    }
                                }
                            }
                            if (spacingType == CharacterSpacingType.EXPANDED || spacingType == CharacterSpacingType.CONDENSED) {
                                OutlinedTextField(
                                    value = spacingByPt,
                                    onValueChange = { spacingByPt = it },
                                    label = { Text("By (pt)") },
                                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                                    singleLine = true,
                                    modifier = Modifier
                                        .width(86.dp)
                                        .testTag("input_dialog_spacing_pt")
                                )
                            }
                        }

                        // Position mode + By (pt)
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text("Position", fontSize = 11.sp)
                                Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                                    CharacterPositionType.entries.forEach { mode ->
                                        FilterChip(
                                            selected = positionType == mode,
                                            onClick = {
                                                positionType = mode
                                                if (mode != CharacterPositionType.NORMAL && positionByPt.isBlank()) {
                                                    positionByPt = "3"
                                                }
                                            },
                                            label = { Text(mode.label, fontSize = 10.sp) },
                                            modifier = Modifier.testTag("chip_position_${mode.label.lowercase()}")
                                        )
                                    }
                                }
                            }
                            if (positionType == CharacterPositionType.RAISED || positionType == CharacterPositionType.LOWERED) {
                                OutlinedTextField(
                                    value = positionByPt,
                                    onValueChange = { positionByPt = it },
                                    label = { Text("By (pt)") },
                                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                                    singleLine = true,
                                    modifier = Modifier
                                        .width(86.dp)
                                        .testTag("input_dialog_position_pt")
                                )
                            }
                        }

                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            TriStateCheckbox(
                                state = when (kerningEnabled) {
                                    true -> ToggleableState.On
                                    false -> ToggleableState.Off
                                    null -> ToggleableState.Indeterminate
                                },
                                onClick = {
                                    kerningEnabled = !(kerningEnabled ?: false)
                                    dirtyKerning = true
                                },
                                modifier = Modifier.testTag("chk_dialog_kerning")
                            )
                            Text("Kerning for fonts", fontSize = 12.sp, modifier = Modifier.weight(1f))
                            if (kerningEnabled == true) {
                                OutlinedTextField(
                                    value = kerningPtText,
                                    onValueChange = {
                                        kerningPtText = it
                                        dirtyKerning = true
                                    },
                                    label = { Text("Points and above") },
                                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                                    singleLine = true,
                                    modifier = Modifier
                                        .width(114.dp)
                                        .testTag("input_dialog_kerning_pt")
                                )
                            }
                        }

                        HorizontalDivider()
                        Text("OpenType Features", fontSize = 12.sp, fontWeight = FontWeight.SemiBold)

                        // Ligatures + Number spacing
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Box(modifier = Modifier.weight(1f)) {
                                OutlinedButton(
                                    onClick = { showLigaturesMenu = true },
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .testTag("btn_dialog_ligatures")
                                ) {
                                    Text(
                                        "Ligatures: ${ligatures?.label ?: "Mixed"}",
                                        fontSize = 11.sp,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                                DropdownMenu(expanded = showLigaturesMenu, onDismissRequest = { showLigaturesMenu = false }) {
                                    OpenTypeLigatures.entries.forEach { entry ->
                                        DropdownMenuItem(
                                            text = { Text(entry.label, fontSize = 12.sp) },
                                            trailingIcon = if (ligatures == entry) {
                                                { Icon(Icons.Default.Check, null, modifier = Modifier.size(16.dp)) }
                                            } else null,
                                            modifier = Modifier.testTag("dialog_ligature_${entry.name.lowercase()}"),
                                            onClick = {
                                                ligatures = entry
                                                showLigaturesMenu = false
                                            }
                                        )
                                    }
                                }
                            }
                            Box(modifier = Modifier.weight(1f)) {
                                OutlinedButton(
                                    onClick = { showNumberSpacingMenu = true },
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .testTag("btn_dialog_number_spacing")
                                ) {
                                    Text(
                                        "Num spacing: ${numberSpacing?.label ?: "Mixed"}",
                                        fontSize = 11.sp,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                                DropdownMenu(expanded = showNumberSpacingMenu, onDismissRequest = { showNumberSpacingMenu = false }) {
                                    OpenTypeNumberSpacing.entries.forEach { entry ->
                                        DropdownMenuItem(
                                            text = { Text(entry.label, fontSize = 12.sp) },
                                            trailingIcon = if (numberSpacing == entry) {
                                                { Icon(Icons.Default.Check, null, modifier = Modifier.size(16.dp)) }
                                            } else null,
                                            modifier = Modifier.testTag("dialog_num_spacing_${entry.name.lowercase()}"),
                                            onClick = {
                                                numberSpacing = entry
                                                showNumberSpacingMenu = false
                                            }
                                        )
                                    }
                                }
                            }
                        }

                        // Number forms + Stylistic sets
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Box(modifier = Modifier.weight(1f)) {
                                OutlinedButton(
                                    onClick = { showNumberFormsMenu = true },
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .testTag("btn_dialog_number_forms")
                                ) {
                                    Text(
                                        "Num forms: ${numberForms?.label ?: "Mixed"}",
                                        fontSize = 11.sp,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                                DropdownMenu(expanded = showNumberFormsMenu, onDismissRequest = { showNumberFormsMenu = false }) {
                                    OpenTypeNumberForms.entries.forEach { entry ->
                                        DropdownMenuItem(
                                            text = { Text(entry.label, fontSize = 12.sp) },
                                            trailingIcon = if (numberForms == entry) {
                                                { Icon(Icons.Default.Check, null, modifier = Modifier.size(16.dp)) }
                                            } else null,
                                            modifier = Modifier.testTag("dialog_num_forms_${entry.name.lowercase()}"),
                                            onClick = {
                                                numberForms = entry
                                                showNumberFormsMenu = false
                                            }
                                        )
                                    }
                                }
                            }
                            Box(modifier = Modifier.weight(1f)) {
                                OutlinedButton(
                                    onClick = { showStylisticSetMenu = true },
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .testTag("btn_dialog_stylistic_sets")
                                ) {
                                    val ssLabel = when (val ss = stylisticSet) {
                                        null -> "Mixed"
                                        0 -> "Default"
                                        else -> ss.toString()
                                    }
                                    Text(
                                        "Stylistic set: $ssLabel",
                                        fontSize = 11.sp,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                                DropdownMenu(expanded = showStylisticSetMenu, onDismissRequest = { showStylisticSetMenu = false }) {
                                    (0..20).forEach { ss ->
                                        DropdownMenuItem(
                                            text = { Text(if (ss == 0) "Default" else "$ss", fontSize = 12.sp) },
                                            trailingIcon = if (stylisticSet == ss) {
                                                { Icon(Icons.Default.Check, null, modifier = Modifier.size(16.dp)) }
                                            } else null,
                                            modifier = Modifier.testTag("dialog_stylistic_set_$ss"),
                                            onClick = {
                                                stylisticSet = ss
                                                showStylisticSetMenu = false
                                            }
                                        )
                                    }
                                }
                            }
                        }

                        EffectCheckboxRow(
                            label = "Use Contextual Alternates",
                            state = contextualAlternates,
                            testTag = "chk_dialog_contextual_alternates",
                            modifier = Modifier.fillMaxWidth()
                        ) { v -> contextualAlternates = v }
                    }

                    // Live Preview Box (visible on both tabs like Word Desktop!)
                    Text("Preview", fontSize = 11.sp, fontWeight = FontWeight.Medium)
                    val effFontFamilyName = fontFamily ?: "Calibri"
                    val effSizePt = fontSizePt ?: 12f
                    val effBold = bold ?: false
                    val effItalic = italic ?: false
                    val effUnderlineStyle = underlineStyle ?: UnderlineStyle.NONE
                    val effStrike = strikethrough ?: false
                    val effDoubleStrike = doubleStrikethrough ?: false
                    val effSup = superscript ?: false
                    val effSub = subscript ?: false
                    val effSmallCaps = smallCaps ?: false
                    val effAllCaps = allCaps ?: false
                    val effHidden = hidden ?: false
                    val effScale = scalePercent ?: 100

                    val previewFf = remember(effFontFamilyName, allFonts) {
                        fontManager.resolveComposeFontFamily(effFontFamilyName, allFonts)
                    }
                    val previewRunForOpenType = remember(ligatures, numberSpacing, numberForms, stylisticSet, contextualAlternates, kerningEnabled, effSizePt) {
                        TextRun(
                            fontSizePt = effSizePt,
                            ligatures = ligatures ?: OpenTypeLigatures.NONE,
                            numberSpacing = numberSpacing ?: OpenTypeNumberSpacing.DEFAULT,
                            numberForms = numberForms ?: OpenTypeNumberForms.DEFAULT,
                            stylisticSet = stylisticSet ?: 0,
                            contextualAlternates = contextualAlternates ?: false,
                            kerningEnabled = kerningEnabled ?: false
                        )
                    }
                    val previewFeatureSettings = remember(previewRunForOpenType) {
                        previewRunForOpenType.buildOpenTypeFeatureSettings()
                    }
                    val previewScaleTransform = remember(effScale) {
                        if (effScale != 100) TextGeometricTransform(scaleX = (effScale / 100f).coerceIn(0.33f, 2.5f)) else null
                    }
                    val effShadow = remember(textEffect, textEffectColorHex) {
                        when (textEffect) {
                            TextEffect.SHADOW -> Shadow(
                                color = Color(textEffectColorHex ?: 0x66000000L),
                                offset = Offset(3f, 3f),
                                blurRadius = 4f
                            )
                            TextEffect.GLOW -> Shadow(
                                color = Color(textEffectColorHex ?: 0xAA4472C4L),
                                offset = Offset.Zero,
                                blurRadius = 10f
                            )
                            TextEffect.OUTLINE -> Shadow(
                                color = Color(textEffectColorHex ?: 0xFF185ABDL),
                                offset = Offset(1.2f, 1.2f),
                                blurRadius = 1f
                            )
                            TextEffect.REFLECTION -> Shadow(
                                color = Color(textEffectColorHex ?: 0x44000000L),
                                offset = Offset(0f, 5f),
                                blurRadius = 3f
                            )
                            else -> null
                        }
                    }

                    val rawSample = samplePreviewText.ifBlank { "AaBbCc বাংলা ১২৩" }.take(28)
                    val previewText = buildAnnotatedString {
                        val sizeMod = if (effSup || effSub) effSizePt * 0.68f else effSizePt
                        val shiftMod = when {
                            effSup -> BaselineShift(0.35f)
                            effSub -> BaselineShift(-0.25f)
                            effectivePositionPtValue() != 0f -> BaselineShift(effectivePositionPtValue() / effSizePt.coerceAtLeast(1f))
                            else -> null
                        }
                        val effColor = colorHex?.let { Color(it) } ?: Color(0xFF1A1A1A)
                        val deco = buildList {
                            if (effUnderlineStyle == UnderlineStyle.SINGLE || effUnderlineStyle == UnderlineStyle.WORDS_ONLY) {
                                add(TextDecoration.Underline)
                            }
                            if (effStrike) add(TextDecoration.LineThrough)
                        }
                        val effLetterSpacing = if (effectiveSpacingPtValue() != 0f) effectiveSpacingPtValue().sp else TextUnit.Unspecified
                        for (ch in rawSample) {
                            val isSmallLower = !effAllCaps && effSmallCaps && ch.isLowerCase()
                            val outStr = if (effAllCaps || isSmallLower) ch.uppercase() else ch.toString()
                            val effSize = if (isSmallLower) sizeMod * 0.8f else sizeMod
                            pushStyle(
                                SpanStyle(
                                    fontFamily = previewFf,
                                    fontSize = effSize.coerceIn(7f, 44f).sp,
                                    fontWeight = if (effBold) FontWeight.Bold else FontWeight.Normal,
                                    fontStyle = if (effItalic) FontStyle.Italic else FontStyle.Normal,
                                    color = if (effHidden) effColor.copy(alpha = 0.35f) else effColor,
                                    textDecoration = if (deco.isEmpty()) TextDecoration.None else TextDecoration.combine(deco),
                                    baselineShift = shiftMod,
                                    letterSpacing = effLetterSpacing,
                                    textGeometricTransform = previewScaleTransform,
                                    fontFeatureSettings = previewFeatureSettings,
                                    shadow = effShadow
                                )
                            )
                            append(outStr)
                            pop()
                        }
                    }
                    Surface(
                        color = Color.White,
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                        shape = RoundedCornerShape(6.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(64.dp)
                            .testTag("font_dialog_preview")
                    ) {
                        Box(contentAlignment = Alignment.Center, modifier = Modifier.fillMaxSize().padding(horizontal = 8.dp)) {
                            val uColor = Color(underlineColorHex ?: colorHex ?: 0xFF1A1A1AL)
                            val strikeColor = Color(colorHex ?: 0xFF1A1A1AL)
                            Text(
                                text = previewText,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.drawBehind {
                                    if (effUnderlineStyle != UnderlineStyle.NONE &&
                                        effUnderlineStyle != UnderlineStyle.SINGLE &&
                                        effUnderlineStyle != UnderlineStyle.WORDS_ONLY
                                    ) {
                                        val y = size.height - 2.dp.toPx()
                                        val strokeW = if (effUnderlineStyle == UnderlineStyle.THICK) 2.2.dp.toPx() else 1.2.dp.toPx()
                                        val pe = when (effUnderlineStyle) {
                                            UnderlineStyle.DOTTED -> PathEffect.dashPathEffect(floatArrayOf(2.dp.toPx(), 2.dp.toPx()), 0f)
                                            UnderlineStyle.DASHED -> PathEffect.dashPathEffect(floatArrayOf(6.dp.toPx(), 3.dp.toPx()), 0f)
                                            UnderlineStyle.DASH_DOT -> PathEffect.dashPathEffect(floatArrayOf(6.dp.toPx(), 2.dp.toPx(), 2.dp.toPx(), 2.dp.toPx()), 0f)
                                            UnderlineStyle.DOT_DOT_DASH -> PathEffect.dashPathEffect(floatArrayOf(6.dp.toPx(), 2.dp.toPx(), 1.6.dp.toPx(), 2.dp.toPx(), 1.6.dp.toPx(), 2.dp.toPx()), 0f)
                                            else -> null
                                        }
                                        drawLine(uColor, Offset(0f, y), Offset(size.width, y), strokeWidth = strokeW, pathEffect = pe)
                                        if (effUnderlineStyle == UnderlineStyle.DOUBLE) {
                                            drawLine(uColor, Offset(0f, y - 2.8.dp.toPx()), Offset(size.width, y - 2.8.dp.toPx()), strokeWidth = 1.dp.toPx())
                                        }
                                    }
                                    if (effDoubleStrike) {
                                        val midY = size.height * 0.52f
                                        drawLine(strikeColor, Offset(0f, midY - 1.5.dp.toPx()), Offset(size.width, midY - 1.5.dp.toPx()), strokeWidth = 1.dp.toPx())
                                        drawLine(strikeColor, Offset(0f, midY + 1.5.dp.toPx()), Offset(size.width, midY + 1.5.dp.toPx()), strokeWidth = 1.dp.toPx())
                                    }
                                }
                            )
                        }
                    }
                }

                Spacer(Modifier.height(10.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(horizontalArrangement = Arrangement.spacedBy(2.dp)) {
                        TextButton(
                            onClick = { showDefaultChoiceDialog = true },
                            contentPadding = PaddingValues(horizontal = 6.dp, vertical = 4.dp),
                            modifier = Modifier.testTag("btn_font_dialog_default")
                        ) { Text("Set As Default...", fontSize = 11.sp, maxLines = 1) }

                        TextButton(
                            onClick = { showTextEffectsDialog = true },
                            contentPadding = PaddingValues(horizontal = 6.dp, vertical = 4.dp),
                            modifier = Modifier.testTag("btn_font_dialog_effects")
                        ) { Text("Text Effects...", fontSize = 11.sp, maxLines = 1) }
                    }

                    Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                        TextButton(
                            onClick = onDismiss,
                            contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp),
                            modifier = Modifier.testTag("btn_font_dialog_cancel")
                        ) { Text("Cancel", fontSize = 12.sp) }
                        Button(
                            onClick = {
                                val parsedSpacingMag = spacingByPt.toFloatOrNull()?.coerceIn(0f, 1584f)
                                val parsedPositionMag = positionByPt.toFloatOrNull()?.coerceIn(0f, 1584f)
                                val kernPt = if (kerningEnabled == true) {
                                    kerningPtText.toFloatOrNull()?.coerceIn(1f, 1638f) ?: 12f
                                } else null
                                onApply(
                                    FontDialogApplySpec(
                                        fontFamily = fontFamily,
                                        fontSizePt = fontSizePt,
                                        bold = bold,
                                        italic = italic,
                                        colorHex = colorHex,
                                        updateColor = updateColor,
                                        underlineStyle = underlineStyle,
                                        underlineColorHex = underlineColorHex,
                                        updateUnderlineColor = updateUnderlineColor,
                                        strikethrough = strikethrough,
                                        doubleStrikethrough = doubleStrikethrough,
                                        superscript = superscript,
                                        subscript = subscript,
                                        smallCaps = smallCaps,
                                        allCaps = allCaps,
                                        hidden = hidden,
                                        textScalePercent = scalePercent,
                                        characterSpacingPt = if (spacingType != null) effectiveSpacingPtValue() else null,
                                        spacingType = spacingType,
                                        spacingByPt = if (spacingType == CharacterSpacingType.NORMAL) 0f else parsedSpacingMag,
                                        baselineShiftPt = if (positionType != null) effectivePositionPtValue() else null,
                                        positionType = positionType,
                                        positionByPt = if (positionType == CharacterPositionType.NORMAL) 0f else parsedPositionMag,
                                        kerningEnabled = kerningEnabled,
                                        kerningMinPt = kernPt,
                                        updateKerning = dirtyKerning,
                                        ligatures = ligatures,
                                        numberSpacing = numberSpacing,
                                        numberForms = numberForms,
                                        stylisticSet = stylisticSet,
                                        contextualAlternates = contextualAlternates,
                                        textEffect = textEffect,
                                        textEffectPreset = textEffectPreset,
                                        textEffectColorHex = textEffectColorHex,
                                        updateTextEffect = updateTextEffect
                                    )
                                )
                                onDismiss()
                            },
                            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 4.dp),
                            modifier = Modifier.testTag("btn_font_dialog_ok")
                        ) { Text("OK", fontSize = 12.sp) }
                    }
                }
            }
        }
    }

    if (showTextEffectsDialog) {
        val effectOptions = listOf(
            Triple(TextEffect.NONE, "None (Clear Text Effects)", null to "dialog_effect_none"),
            Triple(TextEffect.OUTLINE, "Outline - Blue Accent 1", 0xFF185ABDL to "dialog_effect_outline"),
            Triple(TextEffect.SHADOW, "Shadow - Offset Bottom Right", 0x80000000L to "dialog_effect_shadow"),
            Triple(TextEffect.REFLECTION, "Reflection - Tight", 0x66185ABDL to "dialog_effect_reflection"),
            Triple(TextEffect.GLOW, "Glow - Blue Accent 1", 0xAA4472C4L to "dialog_effect_glow")
        )
        AlertDialog(
            onDismissRequest = { showTextEffectsDialog = false },
            modifier = Modifier.testTag("font_text_effects_dialog"),
            title = { Text("Format Text Effects", fontSize = 15.sp, fontWeight = FontWeight.SemiBold) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    effectOptions.forEach { (eff, label, pair) ->
                        val (effColor, tag) = pair
                        val isSel = textEffect == eff
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(6.dp))
                                .background(if (isSel) WordBlueTint else Color.Transparent)
                                .clickable {
                                    textEffect = eff
                                    textEffectPreset = if (eff == TextEffect.NONE) null else label
                                    textEffectColorHex = effColor
                                    updateTextEffect = true
                                    showTextEffectsDialog = false
                                }
                                .padding(horizontal = 10.dp, vertical = 8.dp)
                                .testTag(tag),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text(label, fontSize = 12.sp)
                            if (isSel) {
                                Icon(Icons.Default.Check, null, tint = WordBluePrimary, modifier = Modifier.size(16.dp))
                            }
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { showTextEffectsDialog = false }) { Text("Close") }
            }
        )
    }

    if (showDefaultChoiceDialog) {
        val normConfig = NormalStyleConfig(
            fontFamily = fontFamily ?: "Calibri",
            fontSizePt = WordFontSizeSteps.clamp(fontSizePt ?: 12f),
            bold = bold ?: false,
            italic = italic ?: false,
            colorHex = colorHex,
            underlineStyle = underlineStyle ?: UnderlineStyle.NONE
        )
        AlertDialog(
            onDismissRequest = { showDefaultChoiceDialog = false },
            modifier = Modifier.testTag("set_default_font_dialog"),
            title = { Text("Set Default Font") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("Do you want to set ${normConfig.fontFamily} (${WordFontSizeSteps.format(normConfig.fontSizePt)} pt) as the default font for:")
                    OutlinedButton(
                        onClick = {
                            onSetAsDefault(normConfig, false)
                            showDefaultChoiceDialog = false
                            onDismiss()
                        },
                        modifier = Modifier.fillMaxWidth().testTag("btn_default_this_doc")
                    ) { Text("This document only") }
                    Button(
                        onClick = {
                            onSetAsDefault(normConfig, true)
                            showDefaultChoiceDialog = false
                            onDismiss()
                        },
                        modifier = Modifier.fillMaxWidth().testTag("btn_default_all_docs")
                    ) { Text("All documents based on the Normal template") }
                }
            },
            confirmButton = {},
            dismissButton = {
                TextButton(onClick = { showDefaultChoiceDialog = false }) { Text("Cancel") }
            }
        )
    }

    showMoreColorTarget?.let { target ->
        MoreColorsDialog(
            initialColorHex = (if (target == "underline") underlineColorHex else colorHex) ?: 0xFF185ABDL,
            title = if (target == "underline") "More Underline Colors" else "More Font Colors",
            onConfirm = { hex ->
                if (target == "underline") {
                    underlineColorHex = hex
                    updateUnderlineColor = true
                } else {
                    colorHex = hex
                    updateColor = true
                }
                showMoreColorTarget = null
            },
            onDismiss = { showMoreColorTarget = null }
        )
    }
}

@Composable
private fun EffectCheckboxRow(
    label: String,
    state: Boolean?,
    testTag: String,
    modifier: Modifier = Modifier,
    onCheckedChange: (Boolean) -> Unit
) {
    val toggleState = when (state) {
        true -> ToggleableState.On
        false -> ToggleableState.Off
        null -> ToggleableState.Indeterminate
    }
    Row(
        modifier = modifier
            .clickable { onCheckedChange(!(state ?: false)) }
            .padding(vertical = 1.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        TriStateCheckbox(
            state = toggleState,
            onClick = { onCheckedChange(!(state ?: false)) },
            modifier = Modifier.size(34.dp).testTag(testTag)
        )
        Text(label, fontSize = 11.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

@Composable
fun HomeBengaliConvertDialog(
    hasTextSelection: Boolean,
    onConfirm: (toBijoy: Boolean, selectionOnly: Boolean) -> Unit,
    onDismiss: () -> Unit
) {
    var toBijoy by remember { mutableStateOf(false) }
    var selectionOnly by remember(hasTextSelection) { mutableStateOf(hasTextSelection) }

    AlertDialog(
        onDismissRequest = onDismiss,
        modifier = Modifier.testTag("bengali_convert_dialog"),
        title = { Text("Bengali Encoding Converter") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("Direction:", fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                Row(
                    modifier = Modifier.fillMaxWidth().clickable { toBijoy = true }.testTag("radio_bn_to_bijoy"),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    RadioButton(selected = toBijoy, onClick = { toBijoy = true })
                    Text("Unicode → Bijoy (SutonnyMJ)", fontSize = 13.sp)
                }
                Row(
                    modifier = Modifier.fillMaxWidth().clickable { toBijoy = false }.testTag("radio_bijoy_to_bn"),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    RadioButton(selected = !toBijoy, onClick = { toBijoy = false })
                    Text("Bijoy ANSI → Bengali Unicode (SolaimanLipi)", fontSize = 13.sp)
                }
                HorizontalDivider()
                Text("Scope:", fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable(enabled = hasTextSelection) { selectionOnly = true }
                        .testTag("radio_bn_scope_selection"),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    RadioButton(selected = selectionOnly && hasTextSelection, enabled = hasTextSelection, onClick = { selectionOnly = true })
                    Text(
                        if (hasTextSelection) "Selected Text Only" else "Selected Text Only (no selection)",
                        fontSize = 13.sp,
                        color = if (hasTextSelection) MaterialTheme.colorScheme.onSurface else Color.Gray
                    )
                }
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { selectionOnly = false }
                        .testTag("radio_bn_scope_doc"),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    RadioButton(selected = !selectionOnly || !hasTextSelection, onClick = { selectionOnly = false })
                    Text("Whole Document", fontSize = 13.sp)
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    onConfirm(toBijoy, selectionOnly && hasTextSelection)
                    onDismiss()
                },
                modifier = Modifier.testTag("btn_bengali_convert_confirm")
            ) { Text("Convert") }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        }
    )
}
