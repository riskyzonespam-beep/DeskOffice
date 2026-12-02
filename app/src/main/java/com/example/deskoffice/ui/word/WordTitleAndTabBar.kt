package com.example.deskoffice.ui.word

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.Redo
import androidx.compose.material.icons.automirrored.filled.Undo
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.deskoffice.model.*
import com.example.ui.theme.WordBlueDark
import com.example.ui.theme.WordBluePrimary
import com.example.ui.theme.WordBlueTint

@Composable
fun WordTitleBar(
    title: String,
    saveStatus: String,
    canUndo: Boolean,
    canRedo: Boolean,
    isRibbonCollapsed: Boolean,
    onBackHome: () -> Unit,
    onSave: () -> Unit,
    onUndo: () -> Unit,
    onRedo: () -> Unit,
    onRenameClick: () -> Unit,
    onSearchClick: () -> Unit,
    onPrintClick: () -> Unit,
    onMoreClick: () -> Unit,
    onToggleRibbonCollapse: () -> Unit
) {
    Surface(
        color = WordBluePrimary,
        contentColor = Color.White,
        modifier = Modifier
            .fillMaxWidth()
            .statusBarsPadding()
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(48.dp)
                .padding(horizontal = 4.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            IconButton(
                onClick = onBackHome,
                modifier = Modifier.size(44.dp).testTag("word_back_home")
            ) {
                Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Home Dashboard", tint = Color.White, modifier = Modifier.size(20.dp))
            }

            // Quick Access Toolbar
            IconButton(onClick = onSave, modifier = Modifier.size(40.dp).testTag("qat_save")) {
                Icon(Icons.Default.Save, contentDescription = "Quick Save", tint = Color.White, modifier = Modifier.size(19.dp))
            }
            IconButton(onClick = onUndo, enabled = canUndo, modifier = Modifier.size(40.dp).testTag("qat_undo")) {
                Icon(
                    Icons.AutoMirrored.Filled.Undo,
                    contentDescription = "Undo",
                    tint = if (canUndo) Color.White else Color.White.copy(alpha = 0.38f),
                    modifier = Modifier.size(19.dp)
                )
            }
            IconButton(onClick = onRedo, enabled = canRedo, modifier = Modifier.size(40.dp).testTag("qat_redo")) {
                Icon(
                    Icons.AutoMirrored.Filled.Redo,
                    contentDescription = "Redo",
                    tint = if (canRedo) Color.White else Color.White.copy(alpha = 0.38f),
                    modifier = Modifier.size(19.dp)
                )
            }

            // Document Name + Save Status
            Column(
                modifier = Modifier
                    .weight(1f)
                    .clip(RoundedCornerShape(4.dp))
                    .clickable(onClick = onRenameClick)
                    .padding(horizontal = 6.dp, vertical = 2.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Text(
                    text = title,
                    color = Color.White,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = saveStatus,
                    color = Color.White.copy(alpha = 0.82f),
                    fontSize = 10.sp,
                    maxLines = 1
                )
            }

            IconButton(onClick = onSearchClick, modifier = Modifier.size(40.dp).testTag("title_search")) {
                Icon(Icons.Default.Search, contentDescription = "Find and Replace", tint = Color.White, modifier = Modifier.size(19.dp))
            }
            IconButton(onClick = onPrintClick, modifier = Modifier.size(40.dp).testTag("title_print")) {
                Icon(Icons.Default.Print, contentDescription = "Print", tint = Color.White, modifier = Modifier.size(19.dp))
            }
            IconButton(onClick = onToggleRibbonCollapse, modifier = Modifier.size(40.dp).testTag("ribbon_collapse_btn")) {
                Icon(
                    if (isRibbonCollapsed) Icons.Default.KeyboardArrowDown else Icons.Default.KeyboardArrowUp,
                    contentDescription = if (isRibbonCollapsed) "Expand Ribbon" else "Collapse Ribbon",
                    tint = Color.White,
                    modifier = Modifier.size(20.dp)
                )
            }
            IconButton(onClick = onMoreClick, modifier = Modifier.size(40.dp).testTag("title_more")) {
                Icon(Icons.Default.MoreVert, contentDescription = "More Document Options", tint = Color.White, modifier = Modifier.size(19.dp))
            }
        }
    }
}

@Composable
fun WordRibbonTabStrip(
    activeTab: RibbonTab,
    selectedBlock: DocBlock?,
    isBengaliUi: Boolean,
    isHeaderFooterActive: Boolean = false,
    onSelectTab: (RibbonTab) -> Unit
) {
    val standardTabs = RibbonTab.VISIBLE_MAIN_TABS
    val contextualTabs = buildList {
        when (selectedBlock) {
            is TableBlock -> {
                add(RibbonTab.TABLE_DESIGN)
                add(RibbonTab.TABLE_LAYOUT)
            }
            is ImageBlock -> add(RibbonTab.PICTURE_FORMAT)
            is ShapeBlock -> add(RibbonTab.SHAPE_FORMAT)
            is EquationBlock -> add(RibbonTab.EQUATION_TOOLS)
            else -> Unit
        }
        if (isHeaderFooterActive) {
            add(RibbonTab.HEADER_FOOTER)
        }
    }

    val scrollState = rememberScrollState()
    Surface(
        color = MaterialTheme.colorScheme.surface,
        tonalElevation = 1.dp,
        modifier = Modifier.fillMaxWidth()
    ) {
        Column {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(scrollState)
                    .padding(horizontal = 4.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                standardTabs.forEach { tab ->
                    val selected = tab == activeTab
                    val isFile = tab == RibbonTab.FILE
                    Box(
                        modifier = Modifier
                            .testTag("tab_${tab.tabSlug()}")
                            .padding(horizontal = 2.dp, vertical = 4.dp)
                            .clip(RoundedCornerShape(4.dp))
                            .background(
                                when {
                                    isFile -> WordBluePrimary
                                    selected -> WordBlueTint.copy(alpha = 0.55f)
                                    else -> Color.Transparent
                                }
                            )
                            .clickable { onSelectTab(tab) }
                            .padding(horizontal = 11.dp, vertical = 7.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            Text(
                                text = if (isBengaliUi) tab.bnTitle else tab.title,
                                fontSize = 12.sp,
                                fontWeight = if (selected || isFile) FontWeight.Bold else FontWeight.Medium,
                                color = when {
                                    isFile -> Color.White
                                    selected -> WordBlueDark
                                    else -> MaterialTheme.colorScheme.onSurface
                                }
                            )
                            if (selected && !isFile) {
                                Spacer(modifier = Modifier.height(2.dp))
                                Box(
                                    modifier = Modifier
                                        .width(24.dp)
                                        .height(2.5.dp)
                                        .background(WordBluePrimary, RoundedCornerShape(1.dp))
                                )
                            }
                        }
                    }
                }

                if (contextualTabs.isNotEmpty()) {
                    Box(
                        modifier = Modifier
                            .width(1.dp)
                            .height(22.dp)
                            .background(MaterialTheme.colorScheme.outline)
                    )
                    contextualTabs.forEach { cTab ->
                        val selected = cTab == activeTab
                        Box(
                            modifier = Modifier
                                .testTag("tab_${cTab.tabSlug()}")
                                .padding(horizontal = 3.dp, vertical = 4.dp)
                                .clip(RoundedCornerShape(4.dp))
                                .background(
                                    if (selected) Color(0xFFDCEEFB) else Color(0xFFFFF4CE)
                                )
                                .clickable { onSelectTab(cTab) }
                                .padding(horizontal = 10.dp, vertical = 7.dp)
                        ) {
                            Text(
                                text = if (isBengaliUi) cTab.bnTitle else cTab.title,
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Bold,
                                color = Color(0xFF8A3700)
                            )
                        }
                    }
                }
            }
            HorizontalDivider(thickness = 1.dp, color = MaterialTheme.colorScheme.outline)
        }
    }
}
