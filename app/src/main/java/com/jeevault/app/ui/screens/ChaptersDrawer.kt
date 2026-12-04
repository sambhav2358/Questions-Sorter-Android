package com.jeevault.app.ui.screens

import androidx.compose.animation.*
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.jeevault.app.ui.VaultUiState
import com.jeevault.app.ui.VaultViewModel
import com.jeevault.app.ui.components.WavyLinearProgressIndicator
import com.jeevault.app.ui.components.m3BounceClickable
import com.jeevault.app.ui.theme.*
import dev.chrisbanes.haze.HazeState
import dev.chrisbanes.haze.HazeStyle
import dev.chrisbanes.haze.HazeTint
import dev.chrisbanes.haze.hazeEffect

@Composable
fun ChaptersDrawerOverlay(
    visible: Boolean,
    uiState: VaultUiState,
    viewModel: VaultViewModel,
    workspaceHazeState: HazeState
) {
    val cs = MaterialTheme.colorScheme
    val ext = LocalVaultColors.current
    val drawerShape = RoundedCornerShape(32.dp)

    val glassTint = if (ext.isDark) {
        lerp(cs.surfaceContainerLow, cs.primaryContainer, 0.08f).copy(alpha = 0.64f)
    } else {
        lerp(Color.White, cs.primaryContainer, 0.10f).copy(alpha = 0.78f)
    }
    val rimBrush = Brush.verticalGradient(
        if (ext.isDark) {
            listOf(Color.White.copy(alpha = 0.22f), cs.primary.copy(alpha = 0.14f), Color.White.copy(alpha = 0.06f))
        } else {
            listOf(Color.White.copy(alpha = 0.94f), cs.primary.copy(alpha = 0.14f), Color(0x140F172A))
        }
    )

    Box(modifier = Modifier.fillMaxSize()) {
        AnimatedVisibility(
            visible = visible,
            enter = fadeIn(animationSpec = tween(170)),
            exit = fadeOut(animationSpec = tween(150))
        ) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(ext.scrim)
                    .clickable(
                        interactionSource = remember { androidx.compose.foundation.interaction.MutableInteractionSource() },
                        indication = null
                    ) { viewModel.toggleDrawer(false) }
            )
        }

        AnimatedVisibility(
            visible = visible,
            enter = slideInHorizontally(
                initialOffsetX = { -it },
                animationSpec = M3ESprings.spatialFast()
            ) + fadeIn(tween(130)),
            exit = slideOutHorizontally(
                targetOffsetX = { -it },
                animationSpec = tween(180)
            ) + fadeOut(tween(130))
        ) {
            Box(
                modifier = Modifier
                    .statusBarsPadding()
                    .navigationBarsPadding()
                    .padding(10.dp)
                    .width(352.dp)
                    .fillMaxHeight()
                    .clip(drawerShape)
                    .hazeEffect(
                        state = workspaceHazeState,
                        style = HazeStyle(
                            backgroundColor = cs.surfaceContainerLow,
                            tint = HazeTint(glassTint),
                            blurRadius = 32.dp,
                            noiseFactor = 0.04f
                        )
                    )
                    .border(1.dp, rimBrush, drawerShape)
            ) {
                Column(modifier = Modifier.fillMaxSize()) {
                    // Header
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(start = 20.dp, end = 16.dp, top = 20.dp, bottom = 12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                            Box(
                                modifier = Modifier
                                    .size(44.dp)
                                    .clip(Cookie12Shape)
                                    .background(cs.primaryContainer),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(Icons.Rounded.FolderCopy, contentDescription = null, tint = cs.onPrimaryContainer, modifier = Modifier.size(20.dp))
                            }
                            Column {
                                Text("Subjects & Chapters", fontSize = 15.5.sp, fontWeight = FontWeight.Bold, color = cs.onSurface)
                                Text("Expressive Syllabus Navigator", fontSize = 11.sp, color = cs.onSurfaceVariant)
                            }
                        }

                        Surface(
                            color = cs.secondaryContainer.copy(alpha = 0.85f),
                            contentColor = cs.onSecondaryContainer,
                            shape = CircleShape,
                            modifier = Modifier
                                .size(36.dp)
                                .m3BounceClickable(pressedScale = 0.88f) { viewModel.toggleDrawer(false) }
                                .clip(CircleShape)
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(Icons.Rounded.Close, contentDescription = "Close Drawer", modifier = Modifier.size(16.dp))
                            }
                        }
                    }

                    // Mastery Mini-Banner with Wavy Linear Progress
                    val totalAll = uiState.allQuestions.size
                    val solvedAll = remember(uiState.allQuestions) { uiState.allQuestions.count { it.solved } }
                    val solvedPct = if (totalAll > 0) (solvedAll * 100f / totalAll).toInt() else 0

                    Surface(
                        color = cs.surfaceContainer.copy(alpha = if (ext.isDark) 0.58f else 0.78f),
                        shape = RoundedCornerShape(22.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp)
                            .border(1.dp, ext.subtleRim, RoundedCornerShape(22.dp))
                    ) {
                        Column(
                            modifier = Modifier.padding(14.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = "Solved: $solvedAll / $totalAll",
                                    fontFamily = FontFamily.Monospace,
                                    fontWeight = FontWeight.ExtraBold,
                                    fontSize = 12.sp,
                                    color = cs.primary
                                )
                                Surface(color = cs.primaryContainer, contentColor = cs.onPrimaryContainer, shape = CircleShape) {
                                    Text(
                                        text = "$solvedPct%",
                                        fontFamily = FontFamily.Monospace,
                                        fontWeight = FontWeight.ExtraBold,
                                        fontSize = 10.5.sp,
                                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp)
                                    )
                                }
                            }
                            WavyLinearProgressIndicator(progress = solvedPct / 100f)
                        }
                    }

                    Spacer(Modifier.height(10.dp))

                    // Shape-Morphing Bouncy Tag Filter Chips
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState())
                            .padding(horizontal = 16.dp),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        val tags = listOf("ALL" to "All Tags", "Concept" to "Concept", "Formula" to "Formula", "Calc" to "Calc", "Trap" to "Trap", "Redo" to "Redo")
                        tags.forEach { (tagVal, label) ->
                            val selected = uiState.tagFilter == tagVal
                            val corner by animateDpAsState(
                                targetValue = if (selected) 12.dp else 20.dp,
                                animationSpec = M3ESprings.spatialBouncy(),
                                label = "chip_corner"
                            )
                            val chipShape = RoundedCornerShape(corner)
                            Surface(
                                color = if (selected) cs.secondaryContainer else cs.surfaceContainerHighest.copy(alpha = 0.65f),
                                contentColor = if (selected) cs.onSecondaryContainer else cs.onSurfaceVariant,
                                shape = chipShape,
                                modifier = Modifier
                                    .height(32.dp)
                                    .m3BounceClickable(pressedScale = 0.90f) { viewModel.setTagFilter(tagVal) }
                                    .clip(chipShape)
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 12.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(5.dp)
                                ) {
                                    if (selected) {
                                        Icon(Icons.Rounded.Check, contentDescription = null, tint = cs.primary, modifier = Modifier.size(13.dp))
                                    }
                                    Text(label, fontSize = 11.5.sp, fontWeight = if (selected) FontWeight.ExtraBold else FontWeight.Bold)
                                }
                            }
                        }
                    }

                    Spacer(Modifier.height(10.dp))

                    // Chapter Search Input
                    Surface(
                        color = cs.surfaceContainerHighest.copy(alpha = 0.65f),
                        shape = CircleShape,
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp)
                            .height(40.dp)
                            .border(1.dp, ext.subtleRim, CircleShape)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxSize().padding(horizontal = 14.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(Icons.Rounded.Search, contentDescription = null, tint = cs.onSurfaceVariant, modifier = Modifier.size(15.dp))
                            Box(modifier = Modifier.weight(1f)) {
                                if (uiState.drawerChapterSearch.isEmpty()) {
                                    Text("Filter chapters...", fontSize = 12.sp, color = cs.onSurfaceVariant.copy(alpha = 0.7f))
                                }
                                BasicTextField(
                                    value = uiState.drawerChapterSearch,
                                    onValueChange = { viewModel.setDrawerChapterSearch(it) },
                                    singleLine = true,
                                    textStyle = TextStyle(color = cs.onSurface, fontSize = 12.sp),
                                    cursorBrush = SolidColor(cs.primary),
                                    modifier = Modifier.fillMaxWidth()
                                )
                            }
                        }
                    }

                    Spacer(Modifier.height(10.dp))

                    // Subject & Chapter Segmented List
                    val filterQuery = uiState.drawerChapterSearch.trim().lowercase()
                    Column(
                        modifier = Modifier
                            .weight(1f)
                            .verticalScroll(rememberScrollState())
                            .padding(horizontal = 16.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        val subjects = listOf(
                            Triple("Physics", Icons.Rounded.Science, Clover8Shape),
                            Triple("Chemistry", Icons.Rounded.Biotech, Cookie12Shape),
                            Triple("Mathematics", Icons.Rounded.Functions, GemShape)
                        )

                        subjects.forEach { (subj, icon, shape) ->
                            val subjQs = uiState.allQuestions.filter { it.subject == subj }
                            val chapStats = subjQs
                                .groupBy { it.chapter.ifBlank { "General" } }
                                .mapValues { (_, list) ->
                                    Triple(list.size, list.count { it.solved }, list.count { it.starred })
                                }
                                .entries
                                .filter { it.key.lowercase().contains(filterQuery) }
                                .sortedByDescending { it.value.first }

                            if (filterQuery.isNotEmpty() && chapStats.isEmpty()) return@forEach

                            val isSubjAllActive = uiState.subjectFilter == subj && uiState.chapterFilter == "ALL"

                            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                Surface(
                                    color = if (isSubjAllActive) cs.secondaryContainer else cs.surfaceContainer.copy(alpha = 0.64f),
                                    contentColor = if (isSubjAllActive) cs.onSecondaryContainer else cs.onSurface,
                                    shape = CircleShape,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .m3BounceClickable(pressedScale = 0.96f) { viewModel.selectSubjectChapter(subj, "ALL") }
                                        .clip(CircleShape)
                                ) {
                                    Row(
                                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.SpaceBetween
                                    ) {
                                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                            Box(
                                                modifier = Modifier.size(24.dp).clip(shape).background(cs.primaryContainer),
                                                contentAlignment = Alignment.Center
                                            ) {
                                                Icon(icon, contentDescription = null, tint = cs.onPrimaryContainer, modifier = Modifier.size(13.dp))
                                            }
                                            Text(subj.uppercase(), fontSize = 12.sp, fontWeight = FontWeight.ExtraBold)
                                        }
                                        Surface(
                                            color = if (isSubjAllActive) cs.primaryContainer else cs.surfaceContainerHigh.copy(alpha = 0.72f),
                                            shape = CircleShape
                                        ) {
                                            Text(
                                                text = subjQs.size.toString(),
                                                fontSize = 11.sp,
                                                fontWeight = FontWeight.Bold,
                                                fontFamily = FontFamily.Monospace,
                                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp)
                                            )
                                        }
                                    }
                                }

                                if (chapStats.isEmpty()) {
                                    Surface(color = cs.surfaceContainerHigh.copy(alpha = 0.60f), shape = RoundedCornerShape(24.dp), modifier = Modifier.fillMaxWidth()) {
                                        Text("No questions yet", fontSize = 11.sp, color = cs.onSurfaceVariant, modifier = Modifier.padding(14.dp))
                                    }
                                } else {
                                    Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                                        chapStats.forEachIndexed { idx, (chapName, stats) ->
                                            val (total, solved, starred) = stats
                                            val active = uiState.subjectFilter == subj && uiState.chapterFilter == chapName
                                            val itemShape = when {
                                                active -> RoundedCornerShape(20.dp)
                                                chapStats.size == 1 -> RoundedCornerShape(24.dp)
                                                idx == 0 -> RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp, bottomStart = 6.dp, bottomEnd = 6.dp)
                                                idx == chapStats.lastIndex -> RoundedCornerShape(topStart = 6.dp, topEnd = 6.dp, bottomStart = 24.dp, bottomEnd = 24.dp)
                                                else -> RoundedCornerShape(6.dp)
                                            }
                                            val pct = if (total > 0) solved.toFloat() / total else 0f

                                            Surface(
                                                color = if (active) cs.secondaryContainer else cs.surfaceContainerHigh.copy(alpha = 0.62f),
                                                contentColor = if (active) cs.onSecondaryContainer else cs.onSurface,
                                                shape = itemShape,
                                                modifier = Modifier
                                                    .fillMaxWidth()
                                                    .m3BounceClickable(pressedScale = 0.96f) { viewModel.selectSubjectChapter(subj, chapName) }
                                                    .clip(itemShape)
                                            ) {
                                                Column(modifier = Modifier.padding(horizontal = 16.dp, vertical = 10.dp)) {
                                                    Row(
                                                        modifier = Modifier.fillMaxWidth(),
                                                        verticalAlignment = Alignment.CenterVertically,
                                                        horizontalArrangement = Arrangement.SpaceBetween
                                                    ) {
                                                        Text(
                                                            text = chapName,
                                                            fontSize = 12.sp,
                                                            fontWeight = if (active) FontWeight.ExtraBold else FontWeight.SemiBold,
                                                            maxLines = 1,
                                                            overflow = TextOverflow.Ellipsis,
                                                            modifier = Modifier.weight(1f).padding(end = 6.dp)
                                                        )
                                                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                                            if (starred > 0) {
                                                                Text(
                                                                    text = "★$starred",
                                                                    fontSize = 10.5.sp,
                                                                    fontFamily = FontFamily.Monospace,
                                                                    fontWeight = FontWeight.ExtraBold,
                                                                    color = if (active) cs.onSecondaryContainer else cs.primary
                                                                )
                                                            }
                                                            Surface(
                                                                color = if (active) cs.primaryContainer else cs.surfaceContainer.copy(alpha = 0.72f),
                                                                shape = CircleShape
                                                            ) {
                                                                Text(
                                                                    text = "$solved/$total",
                                                                    fontSize = 10.5.sp,
                                                                    fontWeight = FontWeight.Bold,
                                                                    fontFamily = FontFamily.Monospace,
                                                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp)
                                                                )
                                                            }
                                                        }
                                                    }
                                                    Spacer(Modifier.height(5.dp))
                                                    Box(
                                                        modifier = Modifier
                                                            .fillMaxWidth()
                                                            .height(3.dp)
                                                            .clip(CircleShape)
                                                            .background(cs.onSurface.copy(alpha = 0.11f))
                                                    ) {
                                                        Box(
                                                            modifier = Modifier
                                                                .fillMaxWidth(pct)
                                                                .fillMaxHeight()
                                                                .clip(CircleShape)
                                                                .background(cs.primary)
                                                        )
                                                    }
                                                }
                                            }
                                        }
                                    }
                                }
                            }
                        }
                        Spacer(Modifier.height(8.dp))
                    }

                    // Bottom Drawer Actions
                    Surface(color = cs.surfaceContainer.copy(alpha = 0.56f), modifier = Modifier.fillMaxWidth()) {
                        Row(
                            modifier = Modifier.fillMaxWidth().padding(14.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Surface(
                                color = cs.secondaryContainer,
                                contentColor = cs.onSecondaryContainer,
                                shape = CircleShape,
                                modifier = Modifier
                                    .height(36.dp)
                                    .m3BounceClickable(pressedScale = 0.91f) {
                                        viewModel.toggleDrawer(false)
                                        viewModel.openSettingsDialog()
                                    }
                                    .clip(CircleShape)
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 14.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    Icon(Icons.Rounded.Settings, contentDescription = null, modifier = Modifier.size(15.dp))
                                    Text("Settings", fontSize = 12.sp, fontWeight = FontWeight.Bold)
                                }
                            }

                            Surface(
                                color = cs.secondaryContainer,
                                contentColor = cs.onSecondaryContainer,
                                shape = CircleShape,
                                modifier = Modifier
                                    .height(36.dp)
                                    .m3BounceClickable(pressedScale = 0.91f) { viewModel.openClearConfirmDialog() }
                                    .clip(CircleShape)
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 14.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    Icon(Icons.Rounded.DeleteOutline, contentDescription = null, modifier = Modifier.size(15.dp))
                                    Text("Clear All", fontSize = 12.sp, fontWeight = FontWeight.Bold)
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}
