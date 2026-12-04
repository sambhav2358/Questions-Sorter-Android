package com.jeevault.app.ui.screens

import androidx.compose.animation.*
import androidx.compose.animation.core.*
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.staggeredgrid.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.*
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.jeevault.app.data.model.*
import com.jeevault.app.ui.*
import com.jeevault.app.ui.components.*
import com.jeevault.app.ui.theme.*
import dev.chrisbanes.haze.HazeProgressive
import dev.chrisbanes.haze.HazeState
import dev.chrisbanes.haze.HazeStyle
import dev.chrisbanes.haze.HazeTint
import dev.chrisbanes.haze.hazeEffect
import dev.chrisbanes.haze.hazeSource
import dev.chrisbanes.haze.rememberHazeState
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

@Composable
fun MainWorkspaceScreen(
    uiState: VaultUiState,
    viewModel: VaultViewModel,
    toastEvent: ToastEvent?,
    undoEvent: UndoSnackbarEvent?
) {
    val cs = MaterialTheme.colorScheme
    val ext = LocalVaultColors.current
    val gridState = rememberLazyStaggeredGridState()
    var fabMenuOpen by remember { mutableStateOf(false) }

    // Three layered HazeStates:
    // 1. ambientHazeState -> captures dual radial glow canvas behind Left Navigation Rail
    // 2. feedHazeState -> captures scrolling masonry feed behind floating TopBar & BulkBar
    // 3. workspaceHazeState -> captures whole workspace behind floating frosted Chapters Drawer
    val ambientHazeState = rememberHazeState()
    val feedHazeState = rememberHazeState()
    val workspaceHazeState = rememberHazeState()

    val isScrolled by remember {
        derivedStateOf { gridState.firstVisibleItemIndex > 0 || gridState.firstVisibleItemScrollOffset > 14 }
    }

    val hasDialogOverlay = uiState.activeLightboxQuestionId != null ||
        uiState.showSettingsDialog ||
        uiState.showPaperManager ||
        uiState.quickEditQuestion != null ||
        uiState.showClearConfirmDialog ||
        uiState.conflictContext != null

    val bgBlurDp by animateDpAsState(
        targetValue = if (hasDialogOverlay) 9.dp else 0.dp,
        animationSpec = M3ESprings.effectsFast(),
        label = "workspace_bg_blur"
    )

    val outerBaseBg = if (ext.isDark) cs.surfaceContainerLowest else lerp(cs.surface, cs.primaryContainer, 0.36f)
    val glowPrimary = cs.primary.copy(alpha = if (ext.isDark) 0.28f else 0.24f)
    val glowTertiary = cs.tertiary.copy(alpha = if (ext.isDark) 0.22f else 0.18f)

    Box(modifier = Modifier.fillMaxSize()) {
        // LAYER 0: Ambient Outer Frame with Soft Dual Radial Glows (Matches styles.css #10!)
        Box(
            modifier = Modifier
                .fillMaxSize()
                .hazeSource(state = ambientHazeState)
                .background(outerBaseBg)
                .drawBehind {
                    drawRect(
                        brush = Brush.radialGradient(
                            colors = listOf(glowPrimary, Color.Transparent),
                            center = Offset(56.dp.toPx(), size.height * 0.18f),
                            radius = 280.dp.toPx()
                        )
                    )
                    drawRect(
                        brush = Brush.radialGradient(
                            colors = listOf(glowTertiary, Color.Transparent),
                            center = Offset(48.dp.toPx(), size.height * 0.85f),
                            radius = 250.dp.toPx()
                        )
                    )
                }
        )

        // LAYER 1: Main Tablet Frame (Left Frosted Rail + Rounded 32dp Workspace Sheet)
        Box(
            modifier = Modifier
                .fillMaxSize()
                .hazeSource(state = workspaceHazeState)
                .then(if (bgBlurDp > 0.5.dp) Modifier.blur(bgBlurDp) else Modifier)
                .statusBarsPadding()
                .navigationBarsPadding()
                .padding(10.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxSize(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                // 1. FLOATING 84dp FROSTED GLASS EXPRESSIVE NAVIGATION RAIL
                TabletNavigationRail(
                    uiState = uiState,
                    ambientHazeState = ambientHazeState,
                    onOpenDrawer = { viewModel.toggleDrawer(true) },
                    onAddPdf = { viewModel.navigatePhase2(Phase2Destination.PdfImporter) },
                    onSelectSubject = { subj -> viewModel.selectSubjectChapter(subj, "ALL") },
                    onToggleDarkPaper = { viewModel.toggleDarkPaperMode() },
                    onToggleTheme = { viewModel.toggleQuickThemeMode() },
                    onOpenSettings = { viewModel.openSettingsDialog() }
                )

                // 2. MAIN ROUNDED 32dp WORKSPACE SHEET
                val sheetShape = RoundedCornerShape(32.dp)
                val sheetRim = if (ext.isDark) ext.subtleRim else cs.primary.copy(alpha = 0.12f)
                Surface(
                    color = cs.surface,
                    shape = sheetShape,
                    shadowElevation = 2.dp,
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxHeight()
                        .clip(sheetShape)
                        .border(1.dp, sheetRim, sheetShape)
                ) {
                    Box(modifier = Modifier.fillMaxSize()) {
                        // SCROLLING FEED (Scrolls right underneath the Floating Frosted TopBar!)
                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .hazeSource(state = feedHazeState)
                        ) {
                            AnimatedContent(
                                targetState = uiState.planeTransitionKey,
                                transitionSpec = {
                                    val dir = uiState.planeTransitionDir
                                    if (dir > 0) {
                                        (slideInHorizontally(M3ESprings.spatialFast()) { it / 16 } + fadeIn(tween(170)))
                                            .togetherWith(slideOutHorizontally(tween(150)) { -it / 20 } + fadeOut(tween(120)))
                                    } else if (dir < 0) {
                                        (slideInHorizontally(M3ESprings.spatialFast()) { -it / 16 } + fadeIn(tween(170)))
                                            .togetherWith(slideOutHorizontally(tween(150)) { it / 20 } + fadeOut(tween(120)))
                                    } else {
                                        (slideInVertically(M3ESprings.spatialFast()) { 28 } + fadeIn(tween(190)))
                                            .togetherWith(fadeOut(tween(110)))
                                    }
                                },
                                label = "workspace_plane_transition"
                            ) { _ ->
                                QuestionFeedContent(
                                    uiState = uiState,
                                    gridState = gridState,
                                    viewModel = viewModel
                                )
                            }
                        }

                        // FLOATING PROGRESSIVE-BLUR TOP COMMAND BAR (Exact match to styles.css #mainTopAppBar!)
                        TopCommandBar(
                            uiState = uiState,
                            isScrolled = isScrolled,
                            feedHazeState = feedHazeState,
                            viewModel = viewModel,
                            modifier = Modifier.align(Alignment.TopCenter)
                        )

                        // FLOATING FROSTED MULTI-SELECT BULK ACTION BAR
                        androidx.compose.animation.AnimatedVisibility(
                            visible = uiState.multiSelectMode,
                            enter = fadeIn(tween(160)) + slideInVertically(M3ESprings.spatialFast()) { it / 2 } + scaleIn(M3ESprings.spatialFast(), initialScale = 0.90f),
                            exit = fadeOut(tween(140)) + slideOutVertically(tween(160)) { it / 2 },
                            modifier = Modifier
                                .align(Alignment.BottomCenter)
                                .padding(bottom = 20.dp)
                        ) {
                            BulkActionFloatingBar(
                                selectedCount = uiState.selectedIds.size,
                                allVisibleSelected = uiState.filteredQuestions.isNotEmpty() &&
                                    uiState.filteredQuestions.all { uiState.selectedIds.contains(it.id) },
                                feedHazeState = feedHazeState,
                                onToggleSelectAll = { viewModel.toggleSelectAllVisible() },
                                onBulkMove = { s, c -> viewModel.bulkMoveToChapter(s, c) },
                                onBulkTag = { t -> viewModel.bulkApplyTag(t) },
                                onBulkToggleSolved = { viewModel.bulkToggleSolved() },
                                onBulkPdf = { viewModel.navigatePhase2(Phase2Destination.ExportRevisionPdf) },
                                onBulkDelete = { viewModel.bulkDeleteSelected() },
                                onExit = { viewModel.toggleMultiSelectMode(false) }
                            )
                        }

                        // STAGGERED FAB MENU SCRIM + EXTENDED SPRING FAB
                        androidx.compose.animation.AnimatedVisibility(
                            visible = fabMenuOpen,
                            enter = fadeIn(tween(160)),
                            exit = fadeOut(tween(140))
                        ) {
                            Box(
                                modifier = Modifier
                                    .fillMaxSize()
                                    .background(ext.scrim)
                                    .clickable(
                                        interactionSource = remember { androidx.compose.foundation.interaction.MutableInteractionSource() },
                                        indication = null
                                    ) { fabMenuOpen = false }
                            )
                        }

                        if (!uiState.multiSelectMode) {
                            StaggeredFabMenuHost(
                                expanded = fabMenuOpen,
                                isCollapsed = isScrolled && !fabMenuOpen,
                                onToggle = { fabMenuOpen = !fabMenuOpen },
                                onAction = { dest ->
                                    fabMenuOpen = false
                                    when (dest) {
                                        "BULK_AK" -> viewModel.navigatePhase2(Phase2Destination.BulkAnswerKey())
                                        "CBT" -> viewModel.navigatePhase2(Phase2Destination.CbtSimulator)
                                        "PDF_EXP" -> viewModel.navigatePhase2(Phase2Destination.ExportRevisionPdf)
                                        "RANDOM" -> viewModel.pickRandomQuestion()
                                        "SOLVER" -> viewModel.navigatePhase2(Phase2Destination.AiSolverConsole)
                                        "IMPORT" -> viewModel.navigatePhase2(Phase2Destination.PdfImporter)
                                    }
                                },
                                modifier = Modifier
                                    .align(Alignment.BottomEnd)
                                    .padding(end = 20.dp, bottom = 22.dp)
                            )
                        }
                    }
                }
            }
        }

        // LAYER 2: FLOATING FROSTED CHAPTERS DRAWER OVERLAY (Blurs Workspace Underneath!)
        ChaptersDrawerOverlay(
            visible = uiState.isDrawerOpen,
            uiState = uiState,
            viewModel = viewModel,
            workspaceHazeState = workspaceHazeState
        )

        // LAYER 3: ANDROID SYSTEM TOAST & M3 UNDO SNACKBAR HOSTS
        ToastAndSnackbarOverlay(
            toastEvent = toastEvent,
            undoEvent = undoEvent,
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .navigationBarsPadding()
                .padding(bottom = 26.dp)
        )
    }
}

@Composable
private fun TabletNavigationRail(
    uiState: VaultUiState,
    ambientHazeState: HazeState,
    onOpenDrawer: () -> Unit,
    onAddPdf: () -> Unit,
    onSelectSubject: (String) -> Unit,
    onToggleDarkPaper: () -> Unit,
    onToggleTheme: () -> Unit,
    onOpenSettings: () -> Unit
) {
    val cs = MaterialTheme.colorScheme
    val ext = LocalVaultColors.current
    val all = uiState.allQuestions
    val counts = remember(all) {
        mapOf(
            "ALL" to all.size,
            "Physics" to all.count { it.subject == "Physics" },
            "Chemistry" to all.count { it.subject == "Chemistry" },
            "Mathematics" to all.count { it.subject == "Mathematics" }
        )
    }

    val railShape = RoundedCornerShape(32.dp)
    val railTint = if (ext.isDark) {
        cs.surfaceContainerLow.copy(alpha = 0.62f)
    } else {
        lerp(Color.White, cs.primaryContainer, 0.10f).copy(alpha = 0.80f)
    }
    val railRim = Brush.verticalGradient(
        if (ext.isDark) {
            listOf(Color.White.copy(alpha = 0.18f), Color.White.copy(alpha = 0.08f))
        } else {
            listOf(Color.White.copy(alpha = 0.94f), cs.primary.copy(alpha = 0.14f))
        }
    )

    Box(
        modifier = Modifier
            .width(84.dp)
            .fillMaxHeight()
            .clip(railShape)
            .hazeEffect(
                state = ambientHazeState,
                style = HazeStyle(
                    backgroundColor = cs.surfaceContainerLow,
                    tint = HazeTint(railTint),
                    blurRadius = 30.dp,
                    noiseFactor = 0.03f
                )
            )
            .border(1.dp, railRim, railShape)
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(vertical = 12.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            // Drawer Trigger
            val btnChipBg = if (ext.isDark) cs.surfaceContainerHigh.copy(alpha = 0.65f) else Color.White.copy(alpha = 0.92f)
            Surface(
                color = btnChipBg,
                shape = RoundedCornerShape(16.dp),
                modifier = Modifier
                    .size(48.dp)
                    .m3BounceClickable(pressedScale = 0.88f, onClick = onOpenDrawer)
                    .clip(RoundedCornerShape(16.dp))
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(Icons.Rounded.Menu, contentDescription = "Open Chapters Drawer", tint = cs.onSurface)
                }
            }

            Spacer(Modifier.height(10.dp))

            // Squircle Add PDF Button
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                modifier = Modifier
                    .m3BounceClickable(pressedScale = 0.90f, onClick = onAddPdf)
                    .clip(RoundedCornerShape(16.dp))
                    .padding(horizontal = 6.dp, vertical = 4.dp)
            ) {
                Surface(
                    color = cs.primaryContainer,
                    contentColor = cs.onPrimaryContainer,
                    shape = RoundedCornerShape(18.dp),
                    modifier = Modifier.size(50.dp)
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(Icons.Rounded.PictureAsPdf, contentDescription = "Add PDF", modifier = Modifier.size(22.dp))
                    }
                }
                Spacer(Modifier.height(4.dp))
                Text(
                    text = "Add PDF",
                    fontSize = 10.5.sp,
                    fontWeight = FontWeight.ExtraBold,
                    color = cs.primary
                )
            }

            Spacer(Modifier.height(8.dp))

            // Subject Destinations
            Column(
                modifier = Modifier
                    .weight(1f)
                    .verticalScroll(rememberScrollState()),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                RailDestination(
                    label = "Vault",
                    icon = Icons.Rounded.GridView,
                    count = counts["ALL"] ?: 0,
                    active = uiState.subjectFilter == "ALL",
                    onClick = { onSelectSubject("ALL") }
                )
                RailDestination(
                    label = "Physics",
                    icon = Icons.Rounded.Science,
                    count = counts["Physics"] ?: 0,
                    active = uiState.subjectFilter == "Physics",
                    onClick = { onSelectSubject("Physics") }
                )
                RailDestination(
                    label = "Chem",
                    icon = Icons.Rounded.Biotech,
                    count = counts["Chemistry"] ?: 0,
                    active = uiState.subjectFilter == "Chemistry",
                    onClick = { onSelectSubject("Chemistry") }
                )
                RailDestination(
                    label = "Maths",
                    icon = Icons.Rounded.Functions,
                    count = counts["Mathematics"] ?: 0,
                    active = uiState.subjectFilter == "Mathematics",
                    onClick = { onSelectSubject("Mathematics") }
                )
            }

            // Bottom Theme & Settings Controls
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                val dpActive = uiState.prefs.darkPaperMode
                val dpCorner by animateDpAsState(
                    targetValue = if (dpActive) 14.dp else 22.dp,
                    animationSpec = M3ESprings.spatialBouncy(),
                    label = "dp_corner"
                )
                Surface(
                    color = if (dpActive) cs.primary else btnChipBg,
                    contentColor = if (dpActive) cs.onPrimary else cs.onSurface,
                    shape = RoundedCornerShape(dpCorner),
                    modifier = Modifier
                        .size(44.dp)
                        .m3BounceClickable(pressedScale = 0.88f, onClick = onToggleDarkPaper)
                        .clip(RoundedCornerShape(dpCorner))
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(Icons.Rounded.NightsStay, contentDescription = "Soft Dark Paper", modifier = Modifier.size(19.dp))
                    }
                }

                Surface(
                    color = btnChipBg,
                    contentColor = cs.onSurface,
                    shape = CircleShape,
                    modifier = Modifier
                        .size(44.dp)
                        .m3BounceClickable(pressedScale = 0.88f, onClick = onToggleTheme)
                        .clip(CircleShape)
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            if (uiState.prefs.isDarkTheme) Icons.Rounded.LightMode else Icons.Rounded.DarkMode,
                            contentDescription = "Toggle Theme",
                            modifier = Modifier.size(19.dp)
                        )
                    }
                }

                Surface(
                    color = btnChipBg,
                    contentColor = cs.onSurface,
                    shape = CircleShape,
                    modifier = Modifier
                        .size(44.dp)
                        .m3BounceClickable(pressedScale = 0.88f, onClick = onOpenSettings)
                        .clip(CircleShape)
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(Icons.Rounded.Settings, contentDescription = "Settings", modifier = Modifier.size(20.dp))
                    }
                }
            }
        }
    }
}

@Composable
private fun RailDestination(
    label: String,
    icon: ImageVector,
    count: Int,
    active: Boolean,
    onClick: () -> Unit
) {
    val cs = MaterialTheme.colorScheme
    val pillWidth by animateDpAsState(
        targetValue = if (active) 56.dp else 36.dp,
        animationSpec = M3ESprings.spatialBouncy(),
        label = "rail_pill_w"
    )
    val pillBg by animateColorAsState(
        targetValue = if (active) cs.secondaryContainer else Color.Transparent,
        animationSpec = M3ESprings.effectsFast(),
        label = "rail_pill_bg"
    )

    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = Modifier
            .width(68.dp)
            .m3BounceClickable(pressedScale = 0.90f, onClick = onClick)
            .clip(RoundedCornerShape(16.dp))
            .padding(vertical = 4.dp)
    ) {
        Box(modifier = Modifier.width(60.dp).height(34.dp), contentAlignment = Alignment.Center) {
            Box(
                modifier = Modifier
                    .width(pillWidth)
                    .height(32.dp)
                    .clip(CircleShape)
                    .background(pillBg),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = label,
                    tint = if (active) cs.onSecondaryContainer else cs.onSurfaceVariant,
                    modifier = Modifier.size(20.dp)
                )
            }
            Box(
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .offset(x = (-1).dp, y = (-2).dp)
                    .clip(CircleShape)
                    .background(if (active) cs.primary else cs.primaryContainer)
                    .padding(horizontal = 5.dp, vertical = 1.dp)
            ) {
                Text(
                    text = count.toString(),
                    fontSize = 9.sp,
                    fontWeight = FontWeight.ExtraBold,
                    fontFamily = FontFamily.Monospace,
                    color = if (active) cs.onPrimary else cs.onPrimaryContainer
                )
            }
        }
        Spacer(Modifier.height(2.dp))
        Text(
            text = label,
            fontSize = 11.sp,
            fontWeight = if (active) FontWeight.ExtraBold else FontWeight.SemiBold,
            color = if (active) cs.onSurface else cs.onSurfaceVariant,
            maxLines = 1
        )
    }
}

@Composable
private fun TopCommandBar(
    uiState: VaultUiState,
    isScrolled: Boolean,
    feedHazeState: HazeState,
    viewModel: VaultViewModel,
    modifier: Modifier = Modifier
) {
    val cs = MaterialTheme.colorScheme
    val ext = LocalVaultColors.current
    val scoped = remember(uiState.allQuestions, uiState.subjectFilter, uiState.chapterFilter) {
        uiState.allQuestions.filter {
            (uiState.subjectFilter == "ALL" || it.subject == uiState.subjectFilter) &&
                (uiState.chapterFilter == "ALL" || it.chapter == uiState.chapterFilter)
        }
    }
    val unsolvedCount = remember(scoped) { scoped.count { !it.solved } }
    val solvedCount = remember(scoped) { scoped.count { it.solved } }
    val starredCount = remember(scoped) { scoped.count { it.starred } }

    var showPapersMenu by remember { mutableStateOf(false) }
    var showCloudMenu by remember { mutableStateOf(false) }

    // Matches styles.css v6.5 whisper-tinted progressive frosted top bar fading into the feed!
    val tintedBase = if (ext.isDark) {
        lerp(cs.surfaceContainer, cs.primaryContainer, 0.08f)
    } else {
        lerp(cs.surface, cs.primaryContainer, 0.07f)
    }
    val topAlpha = if (isScrolled) (if (ext.isDark) 0.72f else 0.84f) else (if (ext.isDark) 0.56f else 0.74f)
    val glassChipBg = if (ext.isDark) cs.surfaceContainerHighest.copy(alpha = 0.62f) else Color.White.copy(alpha = 0.90f)

    Box(modifier = modifier.fillMaxWidth()) {
        // Extended 92dp Progressive Blur Layer (Solid blur at top -> smoothly dissolves to 0 at bottom!)
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(92.dp)
                .hazeEffect(
                    state = feedHazeState,
                    style = HazeStyle(
                        backgroundColor = tintedBase,
                        tint = HazeTint(tintedBase.copy(alpha = topAlpha)),
                        blurRadius = 30.dp,
                        noiseFactor = 0.02f
                    )
                ) {
                    progressive = HazeProgressive.verticalGradient(
                        startIntensity = 1f,
                        endIntensity = 0f
                    )
                }
                .background(
                    Brush.verticalGradient(
                        0.0f to tintedBase.copy(alpha = topAlpha),
                        0.58f to tintedBase.copy(alpha = topAlpha * 0.62f),
                        0.82f to tintedBase.copy(alpha = topAlpha * 0.22f),
                        1.0f to Color.Transparent
                    )
                )
        )

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            // Active Chapter Chip + Expressive Status ButtonGroup
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.horizontalScroll(rememberScrollState())
            ) {
                if (uiState.chapterFilter != "ALL") {
                    Surface(
                        color = cs.primaryContainer,
                        contentColor = cs.onPrimaryContainer,
                        shape = CircleShape
                    ) {
                        Row(
                            modifier = Modifier.height(34.dp).padding(start = 12.dp, end = 6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Icon(
                                Icons.Rounded.AccountTree,
                                contentDescription = null,
                                modifier = Modifier
                                    .size(15.dp)
                                    .m3BounceClickable { viewModel.toggleDrawer(true) }
                            )
                            Text(
                                text = uiState.chapterFilter,
                                fontSize = 11.5.sp,
                                fontWeight = FontWeight.ExtraBold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier
                                    .widthIn(max = 140.dp)
                                    .m3BounceClickable { viewModel.toggleDrawer(true) }
                            )
                            Box(
                                modifier = Modifier
                                    .size(22.dp)
                                    .m3BounceClickable(pressedScale = 0.85f) { viewModel.clearActiveChapterFilter() }
                                    .clip(CircleShape),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(Icons.Rounded.Close, contentDescription = "Clear chapter", modifier = Modifier.size(13.dp))
                            }
                        }
                    }
                }

                ExpressiveButtonGroup(
                    options = listOf(
                        ExpressiveGroupOption(StatusFilter.ALL, "All", null, Icons.Rounded.GridView),
                        ExpressiveGroupOption(StatusFilter.UNSOLVED, "Unsolved", unsolvedCount, Icons.Outlined.Circle),
                        ExpressiveGroupOption(StatusFilter.SOLVED, "Solved", solvedCount, Icons.Rounded.CheckCircle),
                        ExpressiveGroupOption(StatusFilter.STARRED, "Starred", starredCount, Icons.Rounded.Star)
                    ),
                    selected = uiState.statusFilter,
                    onSelect = { viewModel.setStatusFilter(it) }
                )
            }

            // Frosted Search Capsule
            Surface(
                color = glassChipBg,
                shape = CircleShape,
                modifier = Modifier
                    .weight(1f)
                    .height(38.dp)
                    .border(1.dp, ext.subtleRim, CircleShape)
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(horizontal = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(Icons.Rounded.Search, contentDescription = null, tint = cs.onSurfaceVariant, modifier = Modifier.size(17.dp))
                    Box(modifier = Modifier.weight(1f), contentAlignment = Alignment.CenterStart) {
                        if (uiState.searchQuery.isEmpty()) {
                            Text(
                                text = "Search questions, chapters, notes...",
                                fontSize = 12.sp,
                                color = cs.onSurfaceVariant.copy(alpha = 0.7f),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        BasicTextField(
                            value = uiState.searchQuery,
                            onValueChange = { viewModel.setSearchQuery(it) },
                            singleLine = true,
                            textStyle = TextStyle(color = cs.onSurface, fontSize = 12.sp, fontWeight = FontWeight.Medium),
                            cursorBrush = SolidColor(cs.primary),
                            modifier = Modifier.fillMaxWidth()
                        )
                    }
                    if (uiState.searchQuery.isNotEmpty()) {
                        Box(
                            modifier = Modifier
                                .size(24.dp)
                                .m3BounceClickable(pressedScale = 0.85f) { viewModel.setSearchQuery("") }
                                .clip(CircleShape)
                                .background(cs.surfaceContainerHigh),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(Icons.Rounded.Close, contentDescription = "Clear search", tint = cs.onSurfaceVariant, modifier = Modifier.size(14.dp))
                        }
                    }
                }
            }

            // Papers Dropdown (natural numeric sort + compact drawer-style progress rows!)
            val paperStats = remember(uiState.allQuestions) {
                val map = linkedMapOf<String, Pair<Int, Int>>()
                for (q in uiState.allQuestions) {
                    val p = q.paperName.ifBlank { "Default Paper" }
                    val cur = map[p] ?: (0 to 0)
                    map[p] = (cur.first + if (q.solved) 1 else 0) to (cur.second + 1)
                }
                map.entries.sortedWith { a, b ->
                    val nA = Regex("\\d+").find(a.key)?.value?.toIntOrNull()
                    val nB = Regex("\\d+").find(b.key)?.value?.toIntOrNull()
                    if (nA != null && nB != null && a.key.replace(Regex("\\d+"), "") == b.key.replace(Regex("\\d+"), "")) {
                        nA.compareTo(nB)
                    } else {
                        a.key.compareTo(b.key, ignoreCase = true)
                    }
                }
            }
            val totalSolvedAll = remember(uiState.allQuestions) { uiState.allQuestions.count { it.solved } }

            Box {
                val paperShape = if (showPapersMenu) RoundedCornerShape(12.dp) else CircleShape
                Surface(
                    color = glassChipBg,
                    shape = paperShape,
                    modifier = Modifier
                        .height(38.dp)
                        .widthIn(max = 160.dp)
                        .m3BounceClickable(pressedScale = 0.92f) { showPapersMenu = true }
                        .clip(paperShape)
                        .border(1.dp, ext.subtleRim, paperShape)
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 13.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Text(
                            text = if (uiState.paperFilter == "ALL") "All Papers (${paperStats.size})" else uiState.paperFilter,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Bold,
                            color = cs.onSurface,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Icon(
                            Icons.Rounded.KeyboardArrowDown,
                            contentDescription = null,
                            tint = cs.onSurfaceVariant,
                            modifier = Modifier
                                .size(16.dp)
                                .rotate(if (showPapersMenu) 180f else 0f)
                        )
                    }
                }

                DropdownMenu(
                    expanded = showPapersMenu,
                    onDismissRequest = { showPapersMenu = false },
                    shape = RoundedCornerShape(20.dp),
                    containerColor = cs.surfaceContainerHighest.copy(alpha = 0.92f),
                    modifier = Modifier.width(268.dp).heightIn(max = 380.dp)
                ) {
                    RichPaperDropdownItem(
                        title = "All Papers",
                        solved = totalSolvedAll,
                        total = uiState.allQuestions.size,
                        selected = uiState.paperFilter == "ALL",
                        onClick = {
                            showPapersMenu = false
                            viewModel.setPaperFilter("ALL")
                        }
                    )
                    paperStats.forEach { (pName, counts) ->
                        RichPaperDropdownItem(
                            title = pName,
                            solved = counts.first,
                            total = counts.second,
                            selected = uiState.paperFilter == pName,
                            onClick = {
                                showPapersMenu = false
                                viewModel.setPaperFilter(pName)
                            }
                        )
                    }
                    HorizontalDivider(color = cs.outlineVariant.copy(alpha = 0.5f), modifier = Modifier.padding(vertical = 4.dp))
                    DropdownMenuItem(
                        leadingIcon = { Icon(Icons.Rounded.Tune, contentDescription = null, modifier = Modifier.size(16.dp)) },
                        text = { Text("Manage Papers...", fontSize = 12.5.sp, fontWeight = FontWeight.Bold) },
                        onClick = {
                            showPapersMenu = false
                            viewModel.openPaperManager()
                        }
                    )
                }
            }

            // Cloud Sync SplitButton [ ☁ 373 | ▾ ]
            Box {
                Row(
                    modifier = Modifier.height(38.dp),
                    horizontalArrangement = Arrangement.spacedBy(2.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    val leadShape = RoundedCornerShape(topStart = 999.dp, bottomStart = 999.dp, topEnd = 6.dp, bottomEnd = 6.dp)
                    val trailShape = RoundedCornerShape(topStart = 6.dp, bottomStart = 6.dp, topEnd = 999.dp, bottomEnd = 999.dp)
                    val btnBg = if (uiState.isSyncingCloud) cs.primary else cs.primaryContainer
                    val btnFg = if (uiState.isSyncingCloud) cs.onPrimary else cs.onPrimaryContainer

                    Surface(
                        color = btnBg,
                        contentColor = btnFg,
                        shape = leadShape,
                        modifier = Modifier
                            .fillMaxHeight()
                            .m3BounceClickable(pressedScale = 0.91f) { viewModel.handleCloudBadgeClick() }
                            .clip(leadShape)
                    ) {
                        Row(
                            modifier = Modifier.padding(start = 14.dp, end = 12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            when {
                                uiState.isSyncingCloud -> {
                                    MorphingOrbLoader(modifier = Modifier.size(16.dp), color = btnFg)
                                    Text("Sync", fontSize = 12.sp, fontWeight = FontWeight.ExtraBold, fontFamily = FontFamily.Monospace)
                                }
                                uiState.cloudSyncError != null -> {
                                    Icon(Icons.Rounded.CloudOff, contentDescription = null, tint = cs.error, modifier = Modifier.size(16.dp))
                                    Text("Err", fontSize = 12.sp, fontWeight = FontWeight.ExtraBold, fontFamily = FontFamily.Monospace)
                                }
                                else -> {
                                    Icon(Icons.Rounded.CloudDone, contentDescription = null, tint = cs.primary, modifier = Modifier.size(16.dp))
                                    Text(
                                        text = uiState.allQuestions.size.toString(),
                                        fontSize = 12.sp,
                                        fontWeight = FontWeight.ExtraBold,
                                        fontFamily = FontFamily.Monospace
                                    )
                                }
                            }
                        }
                    }

                    Surface(
                        color = btnBg,
                        contentColor = btnFg,
                        shape = trailShape,
                        modifier = Modifier
                            .fillMaxHeight()
                            .width(36.dp)
                            .m3BounceClickable(pressedScale = 0.88f) { showCloudMenu = true }
                            .clip(trailShape)
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                Icons.Rounded.KeyboardArrowDown,
                                contentDescription = "Cloud actions",
                                modifier = Modifier
                                    .size(16.dp)
                                    .rotate(if (showCloudMenu) 180f else 0f)
                            )
                        }
                    }
                }

                DropdownMenu(
                    expanded = showCloudMenu,
                    onDismissRequest = { showCloudMenu = false },
                    shape = RoundedCornerShape(20.dp),
                    containerColor = cs.surfaceContainerHighest.copy(alpha = 0.92f)
                ) {
                    DropdownMenuItem(text = { Text("Push to Cloud", fontWeight = FontWeight.SemiBold, fontSize = 12.5.sp) }, onClick = { showCloudMenu = false; viewModel.pushToCloud(true) })
                    DropdownMenuItem(text = { Text("Pull from Cloud", fontWeight = FontWeight.SemiBold, fontSize = 12.5.sp) }, onClick = { showCloudMenu = false; viewModel.pullFromCloud(true) })
                    DropdownMenuItem(text = { Text("Bulk Answer Key Importer", fontWeight = FontWeight.SemiBold, fontSize = 12.5.sp) }, onClick = { showCloudMenu = false; viewModel.navigatePhase2(Phase2Destination.BulkAnswerKey()) })
                    DropdownMenuItem(text = { Text("Manage Papers", fontWeight = FontWeight.SemiBold, fontSize = 12.5.sp) }, onClick = { showCloudMenu = false; viewModel.openPaperManager() })
                    DropdownMenuItem(text = { Text("Export as PDF", fontWeight = FontWeight.SemiBold, fontSize = 12.5.sp) }, onClick = { showCloudMenu = false; viewModel.navigatePhase2(Phase2Destination.ExportRevisionPdf) })
                    DropdownMenuItem(text = { Text("Remove Duplicates", fontWeight = FontWeight.SemiBold, fontSize = 12.5.sp) }, onClick = { showCloudMenu = false; viewModel.deduplicateQuestions() })
                }
            }
        }
    }
}

@Composable
private fun RichPaperDropdownItem(
    title: String,
    solved: Int,
    total: Int,
    selected: Boolean,
    onClick: () -> Unit
) {
    val cs = MaterialTheme.colorScheme
    val pct = if (total > 0) solved.toFloat() / total else 0f
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 6.dp, vertical = 2.dp)
            .m3BounceClickable(pressedScale = 0.96f, onClick = onClick)
            .clip(RoundedCornerShape(if (selected) 14.dp else 12.dp))
            .background(if (selected) cs.secondaryContainer else cs.surfaceContainerHigh.copy(alpha = 0.55f))
            .padding(horizontal = 11.dp, vertical = 8.dp)
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(5.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = title,
                    fontSize = 12.sp,
                    fontWeight = if (selected) FontWeight.ExtraBold else FontWeight.SemiBold,
                    color = if (selected) cs.onSecondaryContainer else cs.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f).padding(end = 8.dp)
                )
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                    Box(
                        modifier = Modifier
                            .clip(CircleShape)
                            .background(if (selected) cs.primaryContainer else cs.surfaceContainerLowest.copy(alpha = 0.65f))
                            .padding(horizontal = 7.dp, vertical = 1.5.dp)
                    ) {
                        Text(
                            text = "$solved/$total",
                            fontSize = 10.sp,
                            fontWeight = FontWeight.Bold,
                            fontFamily = FontFamily.Monospace,
                            color = if (selected) cs.onPrimaryContainer else cs.onSurfaceVariant
                        )
                    }
                    if (selected) {
                        Icon(Icons.Rounded.Check, contentDescription = null, tint = cs.onSecondaryContainer, modifier = Modifier.size(14.dp))
                    }
                }
            }
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(2.5.dp)
                    .clip(CircleShape)
                    .background(cs.onSurface.copy(alpha = 0.12f))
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

@Composable
private fun QuestionFeedContent(
    uiState: VaultUiState,
    gridState: LazyStaggeredGridState,
    viewModel: VaultViewModel
) {
    val cs = MaterialTheme.colorScheme

    if (uiState.allQuestions.isEmpty() && uiState.isSyncingCloud) {
        Column(
            modifier = Modifier.fillMaxSize().padding(top = 80.dp, start = 24.dp, end = 24.dp, bottom = 24.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center
        ) {
            Surface(
                color = cs.surfaceContainerHigh,
                shape = RoundedCornerShape(28.dp),
                modifier = Modifier.widthIn(max = 460.dp)
            ) {
                Column(
                    modifier = Modifier.padding(28.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .size(56.dp)
                            .clip(CircleShape)
                            .background(cs.primaryContainer),
                        contentAlignment = Alignment.Center
                    ) {
                        MorphingOrbLoader(modifier = Modifier.size(30.dp), color = cs.onPrimaryContainer)
                    }
                    Text("Syncing Vault from GitHub Cloud...", fontSize = 18.sp, fontWeight = FontWeight.Bold)
                    WavyLinearProgressIndicator(progress = 0.72f)
                    Text(
                        "Pulling your questions, whiteboard notes, and synced chapter memory...",
                        fontSize = 12.sp,
                        color = cs.onSurfaceVariant
                    )
                }
            }
        }
        return
    }

    LazyVerticalStaggeredGrid(
        columns = StaggeredGridCells.Fixed(2),
        state = gridState,
        // Top padding clears the floating frosted TopCommandBar while letting cards scroll right under it!
        contentPadding = PaddingValues(start = 18.dp, end = 18.dp, top = 72.dp, bottom = 104.dp),
        horizontalArrangement = Arrangement.spacedBy(14.dp),
        verticalItemSpacing = 14.dp,
        modifier = Modifier.fillMaxSize()
    ) {
        if (uiState.allQuestions.isNotEmpty()) {
            item(span = StaggeredGridItemSpan.FullLine, key = "hero_bento") {
                ExpressiveHeroBento(uiState = uiState, viewModel = viewModel)
            }
        }

        if (uiState.filteredQuestions.isEmpty()) {
            item(span = StaggeredGridItemSpan.FullLine, key = "empty_card") {
                EmptyFilterStateCard(uiState = uiState, viewModel = viewModel)
            }
        } else {
            items(
                items = uiState.filteredQuestions,
                key = { it.id }
            ) { q ->
                QuestionBentoCard(
                    q = q,
                    isMultiSelectMode = uiState.multiSelectMode,
                    isSelected = uiState.selectedIds.contains(q.id),
                    darkPaperEnabled = uiState.prefs.darkPaperMode,
                    onClickCard = {
                        if (uiState.multiSelectMode) viewModel.toggleSelectQuestion(q.id)
                        else viewModel.openLightbox(q.id)
                    },
                    onLongPressCard = { viewModel.toggleSelectQuestion(q.id) },
                    onToggleStar = { viewModel.toggleQuestionBool(q.id, toggleStarred = true) },
                    onToggleSolved = { viewModel.toggleQuestionBool(q.id, toggleStarred = false) },
                    onChangeSubject = { subj ->
                        val defChap = SyllabusTaxonomy.SUBJECT_CHAPTERS[subj]?.firstOrNull() ?: "General"
                        viewModel.updateQuestionSubjectOrChapter(q.id, subj, defChap)
                    },
                    onChangeChapter = { chap -> viewModel.updateQuestionSubjectOrChapter(q.id, q.subject, chap) },
                    onChangeTag = { tag -> viewModel.updateQuestionTag(q.id, tag) },
                    onSplit = { viewModel.navigatePhase2(Phase2Destination.SplitTrim(q.id)) },
                    onDelete = { viewModel.deleteQuestion(q.id) },
                    onOpenWhiteboard = { viewModel.navigatePhase2(Phase2Destination.Whiteboard(q.id)) }
                )
            }
        }
    }
}

@Composable
private fun ExpressiveHeroBento(
    uiState: VaultUiState,
    viewModel: VaultViewModel
) {
    val cs = MaterialTheme.colorScheme
    val ext = LocalVaultColors.current
    val scoped = remember(uiState.allQuestions, uiState.subjectFilter, uiState.chapterFilter, uiState.paperFilter) {
        uiState.allQuestions.filter {
            (uiState.subjectFilter == "ALL" || it.subject == uiState.subjectFilter) &&
                (uiState.chapterFilter == "ALL" || it.chapter == uiState.chapterFilter) &&
                (uiState.paperFilter == "ALL" || it.paperName == uiState.paperFilter)
        }
    }
    val total = scoped.size
    val solved = remember(scoped) { scoped.count { it.solved } }
    val pct = if (total > 0) (solved * 100f / total).toInt() else 0

    val scopeTitle = when {
        uiState.chapterFilter != "ALL" -> uiState.chapterFilter
        uiState.subjectFilter != "ALL" -> uiState.subjectFilter
        else -> "Question Vault"
    }
    val scopeEyebrow = when {
        uiState.chapterFilter != "ALL" -> "${uiState.subjectFilter} • Chapter"
        uiState.subjectFilter != "ALL" -> "Subject Focus"
        else -> "JEE Master Workspace"
    }
    val hasAnyFilter = uiState.subjectFilter != "ALL" || uiState.chapterFilter != "ALL" ||
        uiState.paperFilter != "ALL" || uiState.tagFilter != "ALL" ||
        uiState.statusFilter != StatusFilter.ALL || uiState.searchQuery.isNotBlank()

    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        // Left 8/12 Editorial Hero Tile
        Box(
            modifier = Modifier
                .weight(8f)
                .clip(RoundedCornerShape(26.dp))
                .background(
                    Brush.linearGradient(
                        listOf(
                            cs.primaryContainer.copy(alpha = 0.78f),
                            cs.surfaceContainer
                        )
                    )
                )
                .border(1.dp, cs.primary.copy(alpha = 0.22f), RoundedCornerShape(26.dp))
                .padding(horizontal = 18.dp, vertical = 14.dp)
        ) {
            Box(
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .offset(x = 24.dp, y = (-20).dp)
                    .size(96.dp)
                    .clip(subjectShape(uiState.subjectFilter))
                    .background(cs.primary.copy(alpha = 0.16f))
            )

            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    modifier = Modifier.horizontalScroll(rememberScrollState())
                ) {
                    Surface(color = cs.primaryContainer, contentColor = cs.onPrimaryContainer, shape = CircleShape) {
                        Row(
                            modifier = Modifier.padding(horizontal = 9.dp, vertical = 3.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Icon(Icons.Rounded.AutoAwesome, contentDescription = null, modifier = Modifier.size(11.dp))
                            Text(scopeEyebrow.uppercase(), fontSize = 10.sp, fontWeight = FontWeight.ExtraBold)
                        }
                    }

                    Surface(color = cs.surfaceContainer, shape = CircleShape) {
                        Text(
                            text = "${uiState.filteredQuestions.size} / $total",
                            fontSize = 10.5.sp,
                            fontWeight = FontWeight.Bold,
                            fontFamily = FontFamily.Monospace,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                        )
                    }

                    if (uiState.paperFilter != "ALL") {
                        Surface(color = cs.secondaryContainer, contentColor = cs.onSecondaryContainer, shape = CircleShape) {
                            Text(
                                text = uiState.paperFilter,
                                fontSize = 10.5.sp,
                                fontWeight = FontWeight.Bold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.widthIn(max = 150.dp).padding(horizontal = 8.dp, vertical = 3.dp)
                            )
                        }
                    }

                    if (hasAnyFilter) {
                        Surface(
                            color = cs.secondaryContainer,
                            contentColor = cs.onSecondaryContainer,
                            shape = CircleShape,
                            modifier = Modifier
                                .m3BounceClickable(pressedScale = 0.90f) { viewModel.resetAllFilters() }
                                .clip(CircleShape)
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 9.dp, vertical = 3.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                Icon(Icons.Rounded.RestartAlt, contentDescription = null, modifier = Modifier.size(11.dp))
                                Text("Reset", fontSize = 10.sp, fontWeight = FontWeight.ExtraBold)
                            }
                        }
                    }

                    Surface(
                        color = if (uiState.multiSelectMode) cs.primary else cs.secondaryContainer,
                        contentColor = if (uiState.multiSelectMode) cs.onPrimary else cs.onSecondaryContainer,
                        shape = CircleShape,
                        modifier = Modifier
                            .m3BounceClickable(pressedScale = 0.90f) { viewModel.toggleMultiSelectMode() }
                            .clip(CircleShape)
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 3.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Icon(Icons.Rounded.DoneAll, contentDescription = null, modifier = Modifier.size(11.dp))
                            Text(
                                text = if (uiState.multiSelectMode) "Selecting (${uiState.selectedIds.size})" else "Select",
                                fontSize = 10.sp,
                                fontWeight = FontWeight.ExtraBold
                            )
                        }
                    }
                }

                Text(
                    text = scopeTitle,
                    fontSize = 22.sp,
                    fontWeight = FontWeight.ExtraBold,
                    color = cs.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }

        // Right 4/12 Clickable Mastery Tile with WavyCircularProgressIndicator
        Surface(
            color = cs.surfaceContainerHigh,
            shape = RoundedCornerShape(26.dp),
            modifier = Modifier
                .weight(4f)
                .m3BounceClickable(pressedScale = 0.95f) { viewModel.navigatePhase2(Phase2Destination.MasteryAnalytics) }
                .clip(RoundedCornerShape(26.dp))
                .border(1.dp, ext.subtleRim, RoundedCornerShape(26.dp))
        ) {
            Row(
                modifier = Modifier.padding(horizontal = 18.dp, vertical = 14.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text(
                            text = if (uiState.chapterFilter != "ALL") "CHAPTER MASTERY" else "MASTERY",
                            fontSize = 10.sp,
                            fontWeight = FontWeight.ExtraBold,
                            color = cs.onSurfaceVariant
                        )
                        Icon(Icons.Rounded.ArrowOutward, contentDescription = null, tint = cs.onSurfaceVariant, modifier = Modifier.size(11.dp))
                    }
                    Spacer(Modifier.height(4.dp))
                    Row(verticalAlignment = Alignment.Bottom, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text(
                            text = "$pct%",
                            fontSize = 22.sp,
                            fontWeight = FontWeight.ExtraBold,
                            fontFamily = FontFamily.Monospace,
                            color = cs.primary
                        )
                        Text(
                            text = "$solved / $total solved",
                            fontSize = 11.sp,
                            fontFamily = FontFamily.Monospace,
                            color = cs.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
                WavyCircularProgressIndicator(progress = pct / 100f, size = 52.dp)
            }
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun QuestionBentoCard(
    q: QuestionRecord,
    isMultiSelectMode: Boolean,
    isSelected: Boolean,
    darkPaperEnabled: Boolean,
    onClickCard: () -> Unit,
    onLongPressCard: () -> Unit,
    onToggleStar: () -> Unit,
    onToggleSolved: () -> Unit,
    onChangeSubject: (String) -> Unit,
    onChangeChapter: (String) -> Unit,
    onChangeTag: (String) -> Unit,
    onSplit: () -> Unit,
    onDelete: () -> Unit,
    onOpenWhiteboard: () -> Unit
) {
    val cs = MaterialTheme.colorScheme
    val ext = LocalVaultColors.current

    var showSubjMenu by remember { mutableStateOf(false) }
    var showChapMenu by remember { mutableStateOf(false) }
    var showTagMenu by remember { mutableStateOf(false) }
    var openPeekKind by remember(q.id) { mutableStateOf<String?>(null) }

    val cardBg by animateColorAsState(
        targetValue = when {
            isSelected -> cs.primaryContainer.copy(alpha = 0.54f)
            q.starred -> cs.primaryContainer.copy(alpha = 0.36f)
            q.solved -> ext.successContainer.copy(alpha = 0.34f)
            else -> cs.surfaceContainer
        },
        animationSpec = M3ESprings.effectsFast(),
        label = "card_bg"
    )
    val borderColor = if (isSelected) cs.primary else ext.subtleRim
    val borderWidth = if (isSelected) 2.dp else 1.dp

    val (subjBg, subjFg) = when (q.subject) {
        "Physics" -> ext.physicsBadgeBg to ext.physicsBadgeFg
        "Chemistry" -> ext.chemistryBadgeBg to ext.chemistryBadgeFg
        "Mathematics" -> ext.mathsBadgeBg to ext.mathsBadgeFg
        else -> cs.primaryContainer to cs.onPrimaryContainer
    }

    Surface(
        color = cardBg,
        shape = RoundedCornerShape(30.dp),
        modifier = Modifier
            .fillMaxWidth()
            .animateContentSize(animationSpec = M3ESprings.spatialFast())
            .clip(RoundedCornerShape(30.dp))
            .border(borderWidth, borderColor, RoundedCornerShape(30.dp))
            .combinedClickable(onClick = onClickCard, onLongClick = onLongPressCard)
    ) {
        Column(
            modifier = Modifier.padding(7.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            // TOP SEGMENT (22dp top, 6dp bottom)
            Surface(
                color = cs.surfaceContainerHigh,
                shape = RoundedCornerShape(topStart = 22.dp, topEnd = 22.dp, bottomStart = 6.dp, bottomEnd = 6.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 7.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(
                        modifier = Modifier.weight(1f),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(5.dp)
                    ) {
                        if (isMultiSelectMode) {
                            Box(
                                modifier = Modifier
                                    .size(22.dp)
                                    .clip(RoundedCornerShape(7.dp))
                                    .background(if (isSelected) cs.primary else cs.surfaceContainerLowest.copy(alpha = 0.7f))
                                    .border(if (isSelected) 0.dp else 1.5.dp, cs.outline, RoundedCornerShape(7.dp)),
                                contentAlignment = Alignment.Center
                            ) {
                                if (isSelected) Icon(Icons.Rounded.Check, contentDescription = null, tint = cs.onPrimary, modifier = Modifier.size(14.dp))
                            }
                        }

                        // Expressive Shape Q.# Badge
                        Box(
                            modifier = Modifier
                                .size(28.dp)
                                .clip(subjectShape(q.subject))
                                .background(cs.primary),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = "Q.${q.questionNumber}",
                                fontSize = 9.sp,
                                fontWeight = FontWeight.ExtraBold,
                                fontFamily = FontFamily.Monospace,
                                color = cs.onPrimary,
                                maxLines = 1
                            )
                        }

                        // Connected Dropdown Group [ Subject ▾ | Chapter ▾ ]
                        Row(
                            modifier = Modifier
                                .weight(1f, fill = false)
                                .clip(CircleShape)
                                .background(cs.surfaceContainerLow)
                                .padding(2.5.dp),
                            horizontalArrangement = Arrangement.spacedBy(2.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Box {
                                Surface(
                                    color = subjBg,
                                    contentColor = subjFg,
                                    shape = RoundedCornerShape(topStart = 999.dp, bottomStart = 999.dp, topEnd = 6.dp, bottomEnd = 6.dp),
                                    modifier = Modifier
                                        .height(25.dp)
                                        .m3BounceClickable(pressedScale = 0.92f) { showSubjMenu = true }
                                ) {
                                    Row(
                                        modifier = Modifier.padding(horizontal = 8.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(3.dp)
                                    ) {
                                        Text(q.shortSubject, fontSize = 11.sp, fontWeight = FontWeight.ExtraBold)
                                        Icon(Icons.Rounded.KeyboardArrowDown, contentDescription = null, modifier = Modifier.size(12.dp))
                                    }
                                }
                                DropdownMenu(expanded = showSubjMenu, onDismissRequest = { showSubjMenu = false }) {
                                    listOf("Physics", "Chemistry", "Mathematics").forEach { s ->
                                        DropdownMenuItem(
                                            text = { Text(s, fontWeight = if (s == q.subject) FontWeight.ExtraBold else FontWeight.Medium) },
                                            onClick = { showSubjMenu = false; onChangeSubject(s) }
                                        )
                                    }
                                }
                            }

                            Box(modifier = Modifier.weight(1f, fill = false)) {
                                Surface(
                                    color = cs.surfaceContainerHighest,
                                    contentColor = cs.onSurface,
                                    shape = RoundedCornerShape(topStart = 6.dp, bottomStart = 6.dp, topEnd = 999.dp, bottomEnd = 999.dp),
                                    modifier = Modifier
                                        .height(25.dp)
                                        .m3BounceClickable(pressedScale = 0.94f) { showChapMenu = true }
                                ) {
                                    Row(
                                        modifier = Modifier.padding(horizontal = 8.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(3.dp)
                                    ) {
                                        Text(
                                            text = q.chapter,
                                            fontSize = 11.sp,
                                            fontWeight = FontWeight.Bold,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                            modifier = Modifier.widthIn(max = 150.dp)
                                        )
                                        Icon(Icons.Rounded.KeyboardArrowDown, contentDescription = null, modifier = Modifier.size(12.dp))
                                    }
                                }
                                DropdownMenu(
                                    expanded = showChapMenu,
                                    onDismissRequest = { showChapMenu = false },
                                    modifier = Modifier.heightIn(max = 320.dp)
                                ) {
                                    (SyllabusTaxonomy.SUBJECT_CHAPTERS[q.subject] ?: emptyList()).forEach { c ->
                                        DropdownMenuItem(
                                            text = { Text(c, fontSize = 12.sp, fontWeight = if (c == q.chapter) FontWeight.ExtraBold else FontWeight.Medium) },
                                            onClick = { showChapMenu = false; onChangeChapter(c) }
                                        )
                                    }
                                }
                            }
                        }

                        if (q.noteTag.isNotBlank()) {
                            Surface(color = cs.primaryContainer, contentColor = cs.onPrimaryContainer, shape = CircleShape) {
                                Text(q.noteTag, fontSize = 9.5.sp, fontWeight = FontWeight.ExtraBold, modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp))
                            }
                        }
                        if (q.timeSpent > 0L) {
                            Surface(color = cs.surfaceContainerLow, shape = CircleShape) {
                                Text(formatTimeSeconds(q.timeSpent), fontSize = 9.5.sp, fontFamily = FontFamily.Monospace, fontWeight = FontWeight.Bold, color = cs.onSurfaceVariant, modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp))
                            }
                        }
                        if (q.hasSavedRoughWork) {
                            Surface(color = cs.secondaryContainer, contentColor = cs.onSecondaryContainer, shape = CircleShape) {
                                Icon(Icons.Rounded.Edit, contentDescription = "Rough Work", modifier = Modifier.padding(4.dp).size(10.dp))
                            }
                        }
                    }

                    Spacer(Modifier.width(4.dp))

                    // Bouncy Connected Icon Group [ ☆ | ○ | 🏷 | ✂ | 🗑 ]
                    Row(
                        modifier = Modifier
                            .clip(CircleShape)
                            .background(cs.surfaceContainerLow)
                            .padding(2.5.dp),
                        horizontalArrangement = Arrangement.spacedBy(2.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        CardIconGroupBtn(
                            icon = if (q.starred) Icons.Rounded.Star else Icons.Outlined.StarOutline,
                            active = q.starred,
                            cornerStart = 999.dp,
                            cornerEnd = 6.dp,
                            onClick = onToggleStar
                        )
                        CardIconGroupBtn(
                            icon = if (q.solved) Icons.Rounded.CheckCircle else Icons.Outlined.Circle,
                            active = q.solved,
                            cornerStart = 6.dp,
                            cornerEnd = 6.dp,
                            onClick = onToggleSolved
                        )
                        Box {
                            CardIconGroupBtn(
                                icon = Icons.Outlined.Label,
                                active = q.noteTag.isNotBlank(),
                                cornerStart = 6.dp,
                                cornerEnd = 6.dp,
                                onClick = { showTagMenu = true }
                            )
                            DropdownMenu(expanded = showTagMenu, onDismissRequest = { showTagMenu = false }) {
                                QUESTION_TAGS.forEach { (valTag, lbl) ->
                                    DropdownMenuItem(
                                        text = { Text(lbl, fontSize = 12.sp, fontWeight = if (valTag == q.noteTag) FontWeight.ExtraBold else FontWeight.Medium) },
                                        onClick = { showTagMenu = false; onChangeTag(valTag) }
                                    )
                                }
                            }
                        }
                        CardIconGroupBtn(
                            icon = Icons.Rounded.ContentCut,
                            active = false,
                            cornerStart = 6.dp,
                            cornerEnd = 6.dp,
                            onClick = onSplit
                        )
                        CardIconGroupBtn(
                            icon = Icons.Outlined.Delete,
                            active = false,
                            cornerStart = 6.dp,
                            cornerEnd = 999.dp,
                            onClick = onDelete
                        )
                    }
                }
            }

            // QUESTION IMAGE STAGE (6dp top, 22dp bottom)
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(topStart = 6.dp, topEnd = 6.dp, bottomStart = 22.dp, bottomEnd = 22.dp))
                    .background(if (darkPaperEnabled) cs.surfaceContainerLowest else Color.White)
                    .padding(10.dp)
            ) {
                Base64QuestionImage(
                    dataUrl = q.imageDataUrl,
                    contentDescription = "Q.${q.questionNumber}",
                    darkPaperEnabled = darkPaperEnabled,
                    modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)),
                    contentScale = ContentScale.FillWidth
                )

                if (!isMultiSelectMode) {
                    Surface(
                        color = cs.inverseSurface.copy(alpha = 0.88f),
                        contentColor = cs.inverseOnSurface,
                        shape = CircleShape,
                        modifier = Modifier
                            .align(Alignment.BottomEnd)
                            .padding(4.dp)
                            .m3BounceClickable(pressedScale = 0.88f, onClick = onOpenWhiteboard)
                            .clip(CircleShape)
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 9.dp, vertical = 4.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Icon(Icons.Rounded.Draw, contentDescription = null, modifier = Modifier.size(12.dp))
                            Text("Board", fontSize = 10.sp, fontWeight = FontWeight.ExtraBold)
                        }
                    }
                }
            }

            // PEEK HINT / ANSWER / NOTE FOOTER
            if (q.hasHint || q.hasAnswerKey || q.hasNote) {
                Column(
                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        if (q.hasHint) {
                            PeekTriggerChip(
                                label = "Peek Hint",
                                icon = Icons.Rounded.Lightbulb,
                                iconTint = ext.warning,
                                isOpen = openPeekKind == "hint",
                                onClick = { openPeekKind = if (openPeekKind == "hint") null else "hint" }
                            )
                        }
                        if (q.hasAnswerKey) {
                            PeekTriggerChip(
                                label = "Peek Answer",
                                icon = Icons.Rounded.Key,
                                iconTint = ext.success,
                                isOpen = openPeekKind == "ans",
                                onClick = { openPeekKind = if (openPeekKind == "ans") null else "ans" }
                            )
                        }
                        if (q.hasNote) {
                            PeekTriggerChip(
                                label = "Note",
                                icon = Icons.Rounded.EditNote,
                                iconTint = cs.primary,
                                isOpen = openPeekKind == "note",
                                onClick = { openPeekKind = if (openPeekKind == "note") null else "note" }
                            )
                        }
                    }

                    AnimatedVisibility(
                        visible = openPeekKind != null,
                        enter = expandVertically(M3ESprings.spatialFast()) + fadeIn(tween(140)),
                        exit = shrinkVertically(tween(150)) + fadeOut(tween(110))
                    ) {
                        val (title, bodyText, icTint) = when (openPeekKind) {
                            "hint" -> Triple("Hint:", q.hint, ext.warning)
                            "ans" -> Triple("Answer:", q.answerKey, ext.success)
                            else -> Triple("Personal Note:", q.mistakeNote, cs.primary)
                        }
                        Surface(
                            color = cs.surfaceContainerLow.copy(alpha = 0.85f),
                            shape = RoundedCornerShape(16.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalAlignment = Alignment.Top
                            ) {
                                Icon(
                                    imageVector = when (openPeekKind) {
                                        "hint" -> Icons.Rounded.Lightbulb
                                        "ans" -> Icons.Rounded.Key
                                        else -> Icons.Rounded.EditNote
                                    },
                                    contentDescription = null,
                                    tint = icTint,
                                    modifier = Modifier.size(15.dp).padding(top = 1.dp)
                                )
                                Text(
                                    text = "$title $bodyText",
                                    fontSize = 11.5.sp,
                                    fontWeight = if (openPeekKind == "ans") FontWeight.ExtraBold else FontWeight.Medium,
                                    fontFamily = if (openPeekKind == "ans") FontFamily.Monospace else FontFamily.SansSerif,
                                    color = cs.onSurface
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun CardIconGroupBtn(
    icon: ImageVector,
    active: Boolean,
    cornerStart: androidx.compose.ui.unit.Dp,
    cornerEnd: androidx.compose.ui.unit.Dp,
    onClick: () -> Unit
) {
    val cs = MaterialTheme.colorScheme
    val bg by animateColorAsState(
        targetValue = if (active) cs.primary else cs.surfaceContainerHighest,
        animationSpec = M3ESprings.effectsFast(),
        label = "cbtn_bg"
    )
    val fg by animateColorAsState(
        targetValue = if (active) cs.onPrimary else cs.onSurfaceVariant,
        animationSpec = M3ESprings.effectsFast(),
        label = "cbtn_fg"
    )
    val shape = if (active) RoundedCornerShape(10.dp) else RoundedCornerShape(
        topStart = cornerStart, bottomStart = cornerStart, topEnd = cornerEnd, bottomEnd = cornerEnd
    )
    Surface(
        color = bg,
        contentColor = fg,
        shape = shape,
        modifier = Modifier
            .size(width = 27.dp, height = 25.dp)
            .m3BounceClickable(pressedScale = 0.84f, onClick = onClick)
            .clip(shape)
    ) {
        Box(contentAlignment = Alignment.Center) {
            Icon(icon, contentDescription = null, modifier = Modifier.size(14.dp))
        }
    }
}

@Composable
private fun PeekTriggerChip(
    label: String,
    icon: ImageVector,
    iconTint: Color,
    isOpen: Boolean,
    onClick: () -> Unit
) {
    val cs = MaterialTheme.colorScheme
    val bg by animateColorAsState(
        targetValue = if (isOpen) cs.primaryContainer else cs.surfaceContainerHighest.copy(alpha = 0.72f),
        animationSpec = M3ESprings.effectsFast(),
        label = "peek_bg"
    )
    val fg by animateColorAsState(
        targetValue = if (isOpen) cs.onPrimaryContainer else cs.onSurfaceVariant,
        animationSpec = M3ESprings.effectsFast(),
        label = "peek_fg"
    )
    Surface(
        color = bg,
        contentColor = fg,
        shape = CircleShape,
        modifier = Modifier
            .height(26.dp)
            .m3BounceClickable(pressedScale = 0.90f, onClick = onClick)
            .clip(CircleShape)
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(5.dp)
        ) {
            Icon(icon, contentDescription = null, tint = iconTint, modifier = Modifier.size(13.dp))
            Text(label, fontSize = 10.5.sp, fontWeight = FontWeight.ExtraBold)
        }
    }
}

@Composable
private fun EmptyFilterStateCard(uiState: VaultUiState, viewModel: VaultViewModel) {
    val cs = MaterialTheme.colorScheme
    Box(
        modifier = Modifier.fillMaxWidth().padding(vertical = 48.dp),
        contentAlignment = Alignment.Center
    ) {
        Surface(
            color = cs.surfaceContainerHigh,
            shape = RoundedCornerShape(28.dp),
            modifier = Modifier.widthIn(max = 460.dp)
        ) {
            Column(
                modifier = Modifier.padding(28.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Box(
                    modifier = Modifier.size(56.dp).clip(CircleShape).background(cs.primaryContainer),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        if (uiState.cloudSyncError != null) Icons.Rounded.CloudOff else Icons.Rounded.FilterAltOff,
                        contentDescription = null,
                        tint = cs.onPrimaryContainer,
                        modifier = Modifier.size(28.dp)
                    )
                }
                Text(
                    text = if (uiState.allQuestions.isEmpty()) "JEE Questions Vault Ready" else "Nothing Found Here",
                    fontSize = 18.sp,
                    fontWeight = FontWeight.Bold
                )
                Text(
                    text = when {
                        uiState.cloudSyncError != null -> "Cloud Pull Error: ${uiState.cloudSyncError}"
                        uiState.allQuestions.isEmpty() -> "Tap Pull Cloud or add your GitHub PAT in Settings → API Keys to sync your questions."
                        else -> "No questions match your current status, chapter, tag, or search filter."
                    },
                    fontSize = 12.5.sp,
                    color = if (uiState.cloudSyncError != null) cs.error else cs.onSurfaceVariant
                )
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    if (uiState.statusFilter != StatusFilter.ALL) {
                        Button(onClick = { viewModel.setStatusFilter(StatusFilter.ALL) }) {
                            Text("Show All")
                        }
                    }
                    if (uiState.allQuestions.isEmpty()) {
                        Button(onClick = { viewModel.pullFromCloud(true) }) {
                            Text("Retry Cloud Pull")
                        }
                        FilledTonalButton(onClick = { viewModel.openSettingsDialog(initialPage = SettingsPage.KEYS) }) {
                            Text("API / GitHub PAT")
                        }
                    } else {
                        FilledTonalButton(onClick = { viewModel.resetAllFilters() }) {
                            Text("Reset Filters")
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun BulkActionFloatingBar(
    selectedCount: Int,
    allVisibleSelected: Boolean,
    feedHazeState: HazeState,
    onToggleSelectAll: () -> Unit,
    onBulkMove: (String, String) -> Unit,
    onBulkTag: (String) -> Unit,
    onBulkToggleSolved: () -> Unit,
    onBulkPdf: () -> Unit,
    onBulkDelete: () -> Unit,
    onExit: () -> Unit
) {
    val cs = MaterialTheme.colorScheme
    val ext = LocalVaultColors.current
    var showMoveSubjMenu by remember { mutableStateOf(false) }
    var moveTargetSubj by remember { mutableStateOf<String?>(null) }
    var showTagMenu by remember { mutableStateOf(false) }

    val glassTint = if (ext.isDark) cs.surfaceContainerHighest.copy(alpha = 0.70f) else Color.White.copy(alpha = 0.84f)
    Box(
        modifier = Modifier
            .padding(horizontal = 12.dp)
            .clip(CircleShape)
            .hazeEffect(
                state = feedHazeState,
                style = HazeStyle(
                    backgroundColor = cs.surfaceContainerHighest,
                    tint = HazeTint(glassTint),
                    blurRadius = 26.dp,
                    noiseFactor = 0.03f
                )
            )
            .border(1.dp, ext.subtleRim, CircleShape)
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Surface(color = cs.primaryContainer, contentColor = cs.onPrimaryContainer, shape = CircleShape) {
                Row(
                    modifier = Modifier.height(32.dp).padding(horizontal = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Icon(Icons.Rounded.CheckBox, contentDescription = null, modifier = Modifier.size(15.dp))
                    Text(selectedCount.toString(), fontFamily = FontFamily.Monospace, fontWeight = FontWeight.ExtraBold, fontSize = 12.sp)
                }
            }
            Surface(
                color = cs.secondaryContainer,
                contentColor = cs.onSecondaryContainer,
                shape = CircleShape,
                modifier = Modifier.height(32.dp).m3BounceClickable(pressedScale = 0.90f, onClick = onToggleSelectAll).clip(CircleShape)
            ) {
                Box(modifier = Modifier.padding(horizontal = 12.dp), contentAlignment = Alignment.Center) {
                    Text(if (allVisibleSelected) "None" else "All", fontSize = 11.sp, fontWeight = FontWeight.ExtraBold)
                }
            }

            Box {
                TextButton(onClick = { showMoveSubjMenu = true }, modifier = Modifier.height(34.dp)) {
                    Icon(Icons.Rounded.DriveFileMove, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("Move", fontSize = 11.5.sp, fontWeight = FontWeight.Bold)
                }
                DropdownMenu(expanded = showMoveSubjMenu, onDismissRequest = { showMoveSubjMenu = false }) {
                    listOf("Physics", "Chemistry", "Mathematics").forEach { s ->
                        DropdownMenuItem(text = { Text("Move to $s →") }, onClick = { showMoveSubjMenu = false; moveTargetSubj = s })
                    }
                }
                DropdownMenu(
                    expanded = moveTargetSubj != null,
                    onDismissRequest = { moveTargetSubj = null },
                    modifier = Modifier.heightIn(max = 320.dp)
                ) {
                    val s = moveTargetSubj ?: "Physics"
                    (SyllabusTaxonomy.SUBJECT_CHAPTERS[s] ?: emptyList()).forEach { c ->
                        DropdownMenuItem(text = { Text(c, fontSize = 12.sp) }, onClick = { moveTargetSubj = null; onBulkMove(s, c) })
                    }
                }
            }

            Box {
                TextButton(onClick = { showTagMenu = true }, modifier = Modifier.height(34.dp)) {
                    Icon(Icons.Outlined.Label, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("Tag", fontSize = 11.5.sp, fontWeight = FontWeight.Bold)
                }
                DropdownMenu(expanded = showTagMenu, onDismissRequest = { showTagMenu = false }) {
                    QUESTION_TAGS.forEach { (t, lbl) ->
                        DropdownMenuItem(text = { Text(lbl, fontSize = 12.sp) }, onClick = { showTagMenu = false; onBulkTag(t) })
                    }
                }
            }

            TextButton(onClick = onBulkToggleSolved, modifier = Modifier.height(34.dp)) {
                Icon(Icons.Rounded.CheckCircle, contentDescription = null, modifier = Modifier.size(16.dp))
                Spacer(Modifier.width(4.dp))
                Text("Solved", fontSize = 11.5.sp, fontWeight = FontWeight.Bold)
            }

            Surface(
                color = cs.primary,
                contentColor = cs.onPrimary,
                shape = CircleShape,
                modifier = Modifier.height(34.dp).m3BounceClickable(pressedScale = 0.90f, onClick = onBulkPdf).clip(CircleShape)
            ) {
                Row(modifier = Modifier.padding(horizontal = 12.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    Icon(Icons.Rounded.PictureAsPdf, contentDescription = null, modifier = Modifier.size(15.dp))
                    Text("PDF", fontSize = 11.5.sp, fontWeight = FontWeight.ExtraBold)
                }
            }

            Box(
                modifier = Modifier.size(34.dp).m3BounceClickable(pressedScale = 0.85f, onClick = onBulkDelete).clip(CircleShape),
                contentAlignment = Alignment.Center
            ) {
                Icon(Icons.Outlined.Delete, contentDescription = "Delete Selected", tint = cs.error, modifier = Modifier.size(18.dp))
            }
            Box(
                modifier = Modifier.size(34.dp).m3BounceClickable(pressedScale = 0.85f, onClick = onExit).clip(CircleShape),
                contentAlignment = Alignment.Center
            ) {
                Icon(Icons.Rounded.Close, contentDescription = "Exit Multi-Select", modifier = Modifier.size(18.dp))
            }
        }
    }
}

@Composable
private fun StaggeredFabMenuHost(
    expanded: Boolean,
    isCollapsed: Boolean,
    onToggle: () -> Unit,
    onAction: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    val cs = MaterialTheme.colorScheme
    val iconRotation by animateFloatAsState(
        targetValue = if (expanded) 45f else 0f,
        animationSpec = M3ESprings.spatialBouncy(),
        label = "fab_rot"
    )

    val items = listOf(
        Triple("BULK_AK", "Bulk Answer Key", Icons.Rounded.Key),
        Triple("CBT", "JEE CBT Practice Test", Icons.Rounded.Quiz),
        Triple("PDF_EXP", "Export Revision PDF", Icons.Rounded.Print),
        Triple("RANDOM", "Random Question", Icons.Rounded.Shuffle),
        Triple("SOLVER", "AI Answer & Hints", Icons.Rounded.Lightbulb),
        Triple("IMPORT", "Import PDF / Photo", Icons.Rounded.PictureAsPdf)
    )

    Column(
        modifier = modifier,
        horizontalAlignment = Alignment.End,
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        if (expanded) {
            Column(
                horizontalAlignment = Alignment.End,
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                items.forEachIndexed { idx, (key, label, icon) ->
                    val reverseIdx = items.lastIndex - idx
                    val animScale = remember { Animatable(0.75f) }
                    val animAlpha = remember { Animatable(0f) }
                    val animOffsetY = remember { Animatable(22f) }
                    LaunchedEffect(expanded) {
                        delay(reverseIdx * 28L)
                        launch { animScale.animateTo(1f, spring(dampingRatio = 0.52f, stiffness = 560f)) }
                        launch { animAlpha.animateTo(1f, tween(130)) }
                        launch { animOffsetY.animateTo(0f, spring(dampingRatio = 0.58f, stiffness = 560f)) }
                    }
                    val isHero = key == "IMPORT"
                    FabMenuPill(
                        label = label,
                        icon = icon,
                        bg = if (isHero) cs.primary else cs.primaryContainer,
                        fg = if (isHero) cs.onPrimary else cs.onPrimaryContainer,
                        modifier = Modifier.graphicsLayer {
                            scaleX = animScale.value
                            scaleY = animScale.value
                            alpha = animAlpha.value
                            translationY = animOffsetY.value
                        },
                        onClick = { onAction(key) }
                    )
                }
            }
        }

        Surface(
            color = cs.primary,
            contentColor = cs.onPrimary,
            shape = CircleShape,
            shadowElevation = 6.dp,
            modifier = Modifier
                .height(56.dp)
                .m3BounceClickable(pressedScale = 0.89f, onClick = onToggle)
                .clip(CircleShape)
        ) {
            Row(
                modifier = Modifier
                    .animateContentSize(animationSpec = M3ESprings.spatialFast())
                    .padding(horizontal = if (isCollapsed) 16.dp else 22.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Icon(
                    imageVector = Icons.Rounded.Add,
                    contentDescription = "Add Questions",
                    modifier = Modifier.size(22.dp).rotate(iconRotation)
                )
                if (!isCollapsed) {
                    Text("Add Questions", fontSize = 13.5.sp, fontWeight = FontWeight.ExtraBold)
                }
            }
        }
    }
}

@Composable
private fun FabMenuPill(
    label: String,
    icon: ImageVector,
    bg: Color,
    fg: Color,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    Surface(
        color = bg,
        contentColor = fg,
        shape = CircleShape,
        shadowElevation = 4.dp,
        modifier = modifier
            .height(48.dp)
            .m3BounceClickable(pressedScale = 0.91f, onClick = onClick)
            .clip(CircleShape)
    ) {
        Row(
            modifier = Modifier.padding(start = 16.dp, end = 20.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Icon(icon, contentDescription = null, modifier = Modifier.size(19.dp))
            Text(label, fontSize = 13.sp, fontWeight = FontWeight.Bold)
        }
    }
}

@Composable
private fun ToastAndSnackbarOverlay(
    toastEvent: ToastEvent?,
    undoEvent: UndoSnackbarEvent?,
    modifier: Modifier = Modifier
) {
    val cs = MaterialTheme.colorScheme
    var visibleToast by remember { mutableStateOf<ToastEvent?>(null) }
    var visibleUndo by remember { mutableStateOf<UndoSnackbarEvent?>(null) }

    LaunchedEffect(toastEvent) {
        if (toastEvent != null) {
            visibleToast = toastEvent
            delay(if (toastEvent.isWarning) 3800L else 2500L)
            if (visibleToast?.id == toastEvent.id) visibleToast = null
        }
    }

    LaunchedEffect(undoEvent) {
        if (undoEvent != null) {
            visibleUndo = undoEvent
            delay(5000L)
            if (visibleUndo?.id == undoEvent.id) visibleUndo = null
        }
    }

    Column(
        modifier = modifier,
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        AnimatedVisibility(
            visible = visibleToast != null,
            enter = fadeIn(tween(150)) + slideInVertically(M3ESprings.spatialBouncy()) { it / 2 } + scaleIn(M3ESprings.spatialBouncy(), initialScale = 0.86f),
            exit = fadeOut(tween(150)) + scaleOut(tween(150), targetScale = 0.90f)
        ) {
            visibleToast?.let { t ->
                Surface(
                    color = if (t.isWarning) cs.errorContainer.copy(alpha = 0.92f) else cs.surfaceContainerHighest.copy(alpha = 0.90f),
                    contentColor = if (t.isWarning) cs.onErrorContainer else cs.onSurface,
                    shape = CircleShape,
                    shadowElevation = 10.dp,
                    modifier = Modifier
                        .m3BounceClickable(pressedScale = 0.94f, haptic = false) { visibleToast = null }
                        .border(1.dp, Color.White.copy(alpha = 0.14f), CircleShape)
                ) {
                    Row(
                        modifier = Modifier.padding(start = 10.dp, end = 16.dp, top = 8.dp, bottom = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(24.dp)
                                .clip(CircleShape)
                                .background(if (t.isWarning) cs.error else cs.primary),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = if (t.isWarning) Icons.Rounded.ErrorOutline else Icons.Rounded.AutoAwesome,
                                contentDescription = null,
                                tint = if (t.isWarning) cs.onError else cs.onPrimary,
                                modifier = Modifier.size(14.dp)
                            )
                        }
                        Text(t.message, fontSize = 12.5.sp, fontWeight = FontWeight.SemiBold, maxLines = 2, overflow = TextOverflow.Ellipsis)
                    }
                }
            }
        }

        AnimatedVisibility(
            visible = visibleUndo != null,
            enter = fadeIn(tween(150)) + slideInVertically(M3ESprings.spatialBouncy()) { it / 2 },
            exit = fadeOut(tween(150))
        ) {
            visibleUndo?.let { u ->
                Surface(
                    color = cs.inverseSurface.copy(alpha = 0.92f),
                    contentColor = cs.inverseOnSurface,
                    shape = RoundedCornerShape(16.dp),
                    shadowElevation = 10.dp
                ) {
                    Row(
                        modifier = Modifier.padding(start = 18.dp, end = 12.dp, top = 10.dp, bottom = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(14.dp)
                    ) {
                        Text(u.message, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                        Surface(
                            color = cs.inversePrimary.copy(alpha = 0.20f),
                            contentColor = cs.inversePrimary,
                            shape = CircleShape,
                            modifier = Modifier
                                .height(32.dp)
                                .m3BounceClickable(pressedScale = 0.90f) {
                                    visibleUndo = null
                                    u.onUndo()
                                }
                                .clip(CircleShape)
                        ) {
                            Box(modifier = Modifier.padding(horizontal = 14.dp), contentAlignment = Alignment.Center) {
                                Text(u.actionLabel, fontSize = 12.5.sp, fontWeight = FontWeight.ExtraBold)
                            }
                        }
                    }
                }
            }
        }
    }
}
