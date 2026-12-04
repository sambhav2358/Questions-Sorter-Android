package com.jeevault.app.ui.screens

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.*
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Circle
import androidx.compose.material.icons.outlined.Label
import androidx.compose.material.icons.outlined.StarOutline
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.jeevault.app.data.model.QUESTION_TAGS
import com.jeevault.app.data.model.QuestionRecord
import com.jeevault.app.data.model.formatTimeSeconds
import com.jeevault.app.ui.Phase2Destination
import com.jeevault.app.ui.VaultUiState
import com.jeevault.app.ui.VaultViewModel
import com.jeevault.app.ui.components.Base64QuestionImage
import com.jeevault.app.ui.components.M3ESpringDialogSurface
import com.jeevault.app.ui.components.m3BounceClickable
import com.jeevault.app.ui.theme.LocalVaultColors
import com.jeevault.app.ui.theme.M3ESprings
import kotlinx.coroutines.launch

@Composable
fun LightboxViewerDialog(
    uiState: VaultUiState,
    viewModel: VaultViewModel
) {
    val activeId = uiState.activeLightboxQuestionId ?: return
    val contextList = remember(uiState.lightboxContextIds, uiState.allQuestions) {
        val byId = uiState.allQuestions.associateBy { it.id }
        uiState.lightboxContextIds.mapNotNull { byId[it] }.ifEmpty { uiState.allQuestions }
    }
    if (contextList.isEmpty()) return

    val initialPage = remember(activeId, contextList) {
        contextList.indexOfFirst { it.id == activeId }.coerceAtLeast(0)
    }
    val pagerState = rememberPagerState(initialPage = initialPage) { contextList.size }
    val scope = rememberCoroutineScope()
    var activeZoom by remember(pagerState.currentPage) { mutableFloatStateOf(1f) }

    LaunchedEffect(pagerState.currentPage) {
        contextList.getOrNull(pagerState.currentPage)?.let { q ->
            viewModel.setActiveLightboxQuestionId(q.id)
        }
    }

    Dialog(
        onDismissRequest = { viewModel.closeLightbox() },
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        val ext = LocalVaultColors.current
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(ext.scrim)
                .clickable(
                    interactionSource = remember { androidx.compose.foundation.interaction.MutableInteractionSource() },
                    indication = null
                ) { viewModel.closeLightbox() },
            contentAlignment = Alignment.Center
        ) {
            HorizontalPager(
                state = pagerState,
                userScrollEnabled = activeZoom <= 1.02f,
                modifier = Modifier.fillMaxSize()
            ) { pageIdx ->
                val q = contextList[pageIdx]
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(16.dp),
                    contentAlignment = Alignment.Center
                ) {
                    LightboxQuestionCard(
                        q = q,
                        index = pageIdx,
                        total = contextList.size,
                        uiState = uiState,
                        onZoomChanged = { if (pageIdx == pagerState.currentPage) activeZoom = it },
                        onNavigate = { delta ->
                            val target = (pageIdx + delta).coerceIn(0, contextList.lastIndex)
                            scope.launch { pagerState.animateScrollToPage(target) }
                        },
                        viewModel = viewModel
                    )
                }
            }
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun LightboxQuestionCard(
    q: QuestionRecord,
    index: Int,
    total: Int,
    uiState: VaultUiState,
    onZoomChanged: (Float) -> Unit,
    onNavigate: (Int) -> Unit,
    viewModel: VaultViewModel
) {
    val cs = MaterialTheme.colorScheme
    val ext = LocalVaultColors.current

    var zoom by remember(q.id) { mutableFloatStateOf(1f) }
    var pan by remember(q.id) { mutableStateOf(Offset.Zero) }
    var stageSize by remember { mutableStateOf(IntSize.Zero) }
    var showTagMenu by remember { mutableStateOf(false) }

    LaunchedEffect(zoom) { onZoomChanged(zoom) }

    fun setZoomClamped(targetZoom: Float, newPan: Offset = pan) {
        val z = targetZoom.coerceIn(1f, 3.2f)
        zoom = z
        if (z <= 1.01f) {
            pan = Offset.Zero
        } else {
            val maxX = (stageSize.width * (z - 1f) * 0.65f).coerceAtLeast(180f)
            val maxY = (stageSize.height * (z - 1f) * 0.85f).coerceAtLeast(180f)
            pan = Offset(newPan.x.coerceIn(-maxX, maxX), newPan.y.coerceIn(-maxY, maxY))
        }
    }

    M3ESpringDialogSurface(
        modifier = Modifier
            .widthIn(max = 1024.dp)
            .fillMaxWidth()
            .fillMaxHeight(0.92f)
            .clickable(
                interactionSource = remember { androidx.compose.foundation.interaction.MutableInteractionSource() },
                indication = null
            ) {}
    ) {
        Column(modifier = Modifier.fillMaxSize()) {
            // TOP HEADER BAR
            Surface(color = cs.surfaceContainer, modifier = Modifier.fillMaxWidth()) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier.weight(1f)
                    ) {
                        // Prev / Q.# / Next Pill Group
                        Row(
                            modifier = Modifier
                                .height(34.dp)
                                .clip(CircleShape)
                                .background(cs.surfaceContainerLow)
                                .padding(2.5.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(2.dp)
                        ) {
                            LightboxGroupBtn(
                                icon = Icons.Rounded.ChevronLeft,
                                enabled = index > 0,
                                startPill = true,
                                endPill = false
                            ) { onNavigate(-1) }
                            Text(
                                text = "Q.${q.questionNumber} (${index + 1}/$total)",
                                fontSize = 11.sp,
                                fontWeight = FontWeight.ExtraBold,
                                fontFamily = FontFamily.Monospace,
                                color = cs.primary,
                                modifier = Modifier.padding(horizontal = 8.dp)
                            )
                            LightboxGroupBtn(
                                icon = Icons.Rounded.ChevronRight,
                                enabled = index < total - 1,
                                startPill = false,
                                endPill = true
                            ) { onNavigate(1) }
                        }

                        Text(
                            text = "${q.subject} • ${q.chapter}",
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f, fill = false)
                        )
                    }

                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        // Option Eliminator A B C D
                        Row(
                            modifier = Modifier
                                .height(34.dp)
                                .clip(CircleShape)
                                .background(cs.surfaceContainerLow)
                                .padding(horizontal = 6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            listOf("A", "B", "C", "D").forEach { opt ->
                                val elim = q.eliminatedOptions.contains(opt)
                                Surface(
                                    color = if (elim) cs.errorContainer else cs.surfaceContainerHighest,
                                    contentColor = if (elim) cs.onErrorContainer else cs.onSurface,
                                    shape = if (elim) RoundedCornerShape(8.dp) else CircleShape,
                                    modifier = Modifier
                                        .size(24.dp)
                                        .alpha(if (elim) 0.78f else 1f)
                                        .clip(if (elim) RoundedCornerShape(8.dp) else CircleShape)
                                        .clickable { viewModel.toggleEliminatedOption(q.id, opt) }
                                ) {
                                    Box(contentAlignment = Alignment.Center) {
                                        Text(
                                            text = opt,
                                            fontSize = 10.5.sp,
                                            fontWeight = FontWeight.ExtraBold,
                                            textDecoration = if (elim) TextDecoration.LineThrough else TextDecoration.None
                                        )
                                    }
                                }
                            }
                        }

                        // Per-Question Timer (Tap: Start/Pause, Long-Press/Double-Tap: Reset)
                        Surface(
                            color = cs.surfaceContainerHighest,
                            shape = CircleShape,
                            modifier = Modifier
                                .height(34.dp)
                                .clip(CircleShape)
                                .combinedClickable(
                                    onClick = { viewModel.toggleTimer() },
                                    onDoubleClick = { viewModel.resetTimer(q.id) }
                                )
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 10.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(5.dp)
                            ) {
                                Icon(
                                    imageVector = if (uiState.timerPaused) Icons.Rounded.PlayArrow else Icons.Rounded.Pause,
                                    contentDescription = null,
                                    tint = if (uiState.timerPaused) ext.success else ext.warning,
                                    modifier = Modifier.size(14.dp)
                                )
                                Text(
                                    text = formatTimeSeconds(q.timeSpent),
                                    fontSize = 11.sp,
                                    fontFamily = FontFamily.Monospace,
                                    fontWeight = FontWeight.ExtraBold
                                )
                            }
                        }

                        // Star / Solved / Tag
                        Row(
                            modifier = Modifier
                                .height(34.dp)
                                .clip(CircleShape)
                                .background(cs.surfaceContainerLow)
                                .padding(2.5.dp),
                            horizontalArrangement = Arrangement.spacedBy(2.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            LightboxGroupBtn(
                                icon = if (q.starred) Icons.Rounded.Star else Icons.Outlined.StarOutline,
                                active = q.starred,
                                startPill = true,
                                endPill = false
                            ) { viewModel.toggleQuestionBool(q.id, toggleStarred = true) }

                            LightboxGroupBtn(
                                icon = if (q.solved) Icons.Rounded.CheckCircle else Icons.Outlined.Circle,
                                active = q.solved,
                                startPill = false,
                                endPill = false
                            ) { viewModel.toggleQuestionBool(q.id, toggleStarred = false) }

                            Box {
                                LightboxGroupBtn(
                                    icon = Icons.Outlined.Label,
                                    active = q.noteTag.isNotBlank(),
                                    startPill = false,
                                    endPill = true
                                ) { showTagMenu = true }
                                DropdownMenu(expanded = showTagMenu, onDismissRequest = { showTagMenu = false }) {
                                    QUESTION_TAGS.forEach { (tagVal, lbl) ->
                                        DropdownMenuItem(
                                            text = { Text(lbl, fontSize = 12.sp) },
                                            onClick = { showTagMenu = false; viewModel.updateQuestionTag(q.id, tagVal) }
                                        )
                                    }
                                }
                            }
                        }

                        // Split / Whiteboard / Close
                        Row(
                            modifier = Modifier
                                .height(34.dp)
                                .clip(CircleShape)
                                .background(cs.surfaceContainerLow)
                                .padding(2.5.dp),
                            horizontalArrangement = Arrangement.spacedBy(2.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            LightboxGroupBtn(
                                icon = Icons.Rounded.ContentCut,
                                startPill = true,
                                endPill = false
                            ) {
                                viewModel.closeLightbox()
                                viewModel.navigatePhase2(Phase2Destination.SplitTrim(q.id))
                            }

                            Surface(
                                color = cs.surfaceContainerHighest,
                                contentColor = cs.onSurfaceVariant,
                                shape = RoundedCornerShape(6.dp),
                                modifier = Modifier
                                    .height(29.dp)
                                    .clip(RoundedCornerShape(6.dp))
                                    .clickable {
                                        viewModel.closeLightbox()
                                        viewModel.navigatePhase2(Phase2Destination.Whiteboard(q.id))
                                    }
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 10.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                                ) {
                                    Icon(Icons.Rounded.Draw, contentDescription = null, modifier = Modifier.size(14.dp))
                                    Text("Whiteboard", fontSize = 11.sp, fontWeight = FontWeight.Bold)
                                }
                            }

                            LightboxGroupBtn(
                                icon = Icons.Rounded.Close,
                                active = true,
                                startPill = false,
                                endPill = true
                            ) { viewModel.closeLightbox() }
                        }
                    }
                }
            }

            // ZOOM & PAN IMAGE STAGE
            Box(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .background(if (uiState.prefs.darkPaperMode) cs.surfaceContainerLowest else Color.White)
                    .onSizeChanged { stageSize = it }
                    .pointerInput(q.id) {
                        detectTapGestures(
                            onDoubleTap = {
                                if (zoom > 1.15f) setZoomClamped(1f, Offset.Zero)
                                else setZoomClamped(2.15f, Offset.Zero)
                            }
                        )
                    }
                    .then(
                        if (zoom > 1.02f) {
                            Modifier.pointerInput(q.id, zoom) {
                                detectTransformGestures { _, panDelta, zoomDelta, _ ->
                                    setZoomClamped(zoom * zoomDelta, pan + panDelta)
                                }
                            }
                        } else {
                            Modifier
                        }
                    )
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .verticalScroll(rememberScrollState(), enabled = zoom <= 1.02f)
                        .padding(16.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Base64QuestionImage(
                        dataUrl = q.imageDataUrl,
                        contentDescription = "Q.${q.questionNumber}",
                        darkPaperEnabled = uiState.prefs.darkPaperMode,
                        contentScale = ContentScale.FillWidth,
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(12.dp))
                            .graphicsLayer {
                                scaleX = zoom
                                scaleY = zoom
                                translationX = pan.x
                                translationY = pan.y
                            }
                    )
                }

                // Bottom-Right Zoom HUD [- | 100% | +]
                Row(
                    modifier = Modifier
                        .align(Alignment.BottomEnd)
                        .padding(14.dp)
                        .height(36.dp)
                        .clip(CircleShape)
                        .background(cs.surfaceContainerHigh.copy(alpha = 0.88f))
                        .padding(3.dp),
                    horizontalArrangement = Arrangement.spacedBy(2.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    LightboxGroupBtn(icon = Icons.Rounded.Remove, startPill = true, endPill = false) {
                        setZoomClamped(zoom - 0.4f)
                    }
                    Surface(
                        color = cs.surfaceContainerHighest,
                        shape = RoundedCornerShape(6.dp),
                        modifier = Modifier
                            .height(30.dp)
                            .clip(RoundedCornerShape(6.dp))
                            .clickable { setZoomClamped(1f, Offset.Zero) }
                    ) {
                        Box(modifier = Modifier.padding(horizontal = 10.dp), contentAlignment = Alignment.Center) {
                            Text("${(zoom * 100).toInt()}%", fontFamily = FontFamily.Monospace, fontSize = 11.sp, fontWeight = FontWeight.ExtraBold)
                        }
                    }
                    LightboxGroupBtn(icon = Icons.Rounded.Add, startPill = false, endPill = true) {
                        setZoomClamped(zoom + 0.4f)
                    }
                }
            }

            // BOTTOM SPOILER-GLASS FOOTER (Edit + Blurred Hint & Answer Pills + Note)
            Surface(
                color = cs.surfaceContainer.copy(alpha = 0.72f),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState())
                        .padding(horizontal = 14.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    FilledTonalButton(
                        onClick = { viewModel.openQuickEdit(q) },
                        contentPadding = PaddingValues(horizontal = 12.dp),
                        modifier = Modifier.height(34.dp)
                    ) {
                        Icon(Icons.Rounded.Edit, contentDescription = null, modifier = Modifier.size(14.dp))
                        Spacer(Modifier.width(5.dp))
                        Text("Edit", fontSize = 11.5.sp, fontWeight = FontWeight.ExtraBold)
                    }

                    if (q.hasHint) {
                        SpoilerGlassPill(
                            label = "Hint",
                            icon = Icons.Rounded.Lightbulb,
                            iconTint = ext.warning,
                            contentText = q.hint,
                            revealed = uiState.revealedHintIds.contains(q.id),
                            monospace = false,
                            onClick = { viewModel.toggleLightboxSpoiler(q.id, isHint = true) }
                        )
                    }

                    if (q.hasAnswerKey) {
                        SpoilerGlassPill(
                            label = "Answer",
                            icon = Icons.Rounded.Key,
                            iconTint = ext.success,
                            contentText = q.answerKey,
                            revealed = uiState.revealedAnswerIds.contains(q.id),
                            monospace = true,
                            onClick = { viewModel.toggleLightboxSpoiler(q.id, isHint = false) }
                        )
                    } else {
                        FilledTonalButton(
                            onClick = { viewModel.solveSingleLightboxQuestion(q) },
                            enabled = !uiState.isSolvingSinglePopup,
                            contentPadding = PaddingValues(horizontal = 14.dp),
                            modifier = Modifier.height(34.dp)
                        ) {
                            if (uiState.isSolvingSinglePopup) {
                                CircularProgressIndicator(modifier = Modifier.size(14.dp), strokeWidth = 2.dp)
                                Spacer(Modifier.width(6.dp))
                                Text("Solving...", fontSize = 11.5.sp, fontWeight = FontWeight.ExtraBold)
                            } else {
                                Icon(Icons.Rounded.AutoAwesome, contentDescription = null, modifier = Modifier.size(14.dp))
                                Spacer(Modifier.width(6.dp))
                                Text("Generate Hint & Answer", fontSize = 11.5.sp, fontWeight = FontWeight.ExtraBold)
                            }
                        }
                    }

                    if (q.hasNote) {
                        Surface(
                            color = cs.primaryContainer,
                            contentColor = cs.onPrimaryContainer,
                            shape = RoundedCornerShape(16.dp)
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Icon(Icons.Rounded.EditNote, contentDescription = null, modifier = Modifier.size(14.dp))
                                Text(q.mistakeNote, fontSize = 11.5.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun LightboxGroupBtn(
    icon: ImageVector,
    enabled: Boolean = true,
    active: Boolean = false,
    startPill: Boolean,
    endPill: Boolean,
    onClick: () -> Unit
) {
    val cs = MaterialTheme.colorScheme
    val shape = when {
        active -> RoundedCornerShape(10.dp)
        startPill && endPill -> CircleShape
        startPill -> RoundedCornerShape(topStart = 999.dp, bottomStart = 999.dp, topEnd = 6.dp, bottomEnd = 6.dp)
        endPill -> RoundedCornerShape(topStart = 6.dp, bottomStart = 6.dp, topEnd = 999.dp, bottomEnd = 999.dp)
        else -> RoundedCornerShape(6.dp)
    }
    Surface(
        color = if (active) cs.primary else cs.surfaceContainerHighest,
        contentColor = if (active) cs.onPrimary else cs.onSurfaceVariant,
        shape = shape,
        modifier = Modifier
            .size(29.dp)
            .alpha(if (enabled) 1f else 0.35f)
            .clip(shape)
            .m3BounceClickable(enabled = enabled, pressedScale = 0.85f, onClick = onClick)
    ) {
        Box(contentAlignment = Alignment.Center) {
            Icon(icon, contentDescription = null, modifier = Modifier.size(16.dp))
        }
    }
}

@Composable
private fun SpoilerGlassPill(
    label: String,
    icon: ImageVector,
    iconTint: Color,
    contentText: String,
    revealed: Boolean,
    monospace: Boolean,
    onClick: () -> Unit
) {
    val cs = MaterialTheme.colorScheme
    val blurDp by animateFloatAsState(
        targetValue = if (revealed) 0f else 8f,
        animationSpec = M3ESprings.effectsFast(),
        label = "spoiler_blur"
    )

    Surface(
        color = if (revealed) cs.surfaceContainerHighest else cs.surfaceContainerLow,
        shape = RoundedCornerShape(18.dp),
        modifier = Modifier
            .heightIn(min = 36.dp)
            .clip(RoundedCornerShape(18.dp))
            .border(
                1.dp,
                if (revealed) cs.primary.copy(alpha = 0.28f) else cs.outlineVariant.copy(alpha = 0.45f),
                RoundedCornerShape(18.dp)
            )
            .m3BounceClickable(pressedScale = 0.94f, onClick = onClick)
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                Icon(icon, contentDescription = null, tint = iconTint, modifier = Modifier.size(15.dp))
                Text(label, fontSize = 11.sp, fontWeight = FontWeight.ExtraBold, color = cs.onSurfaceVariant)
            }

            Box(contentAlignment = Alignment.Center) {
                Text(
                    text = contentText,
                    fontSize = 12.sp,
                    fontWeight = if (monospace) FontWeight.ExtraBold else FontWeight.Medium,
                    fontFamily = if (monospace) FontFamily.Monospace else FontFamily.SansSerif,
                    maxLines = if (revealed) 4 else 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier
                        .widthIn(min = 96.dp, max = if (revealed) 420.dp else 170.dp)
                        .blur(blurDp.dp)
                        .alpha(if (revealed) 1f else 0.36f)
                )
                if (!revealed) {
                    Text(
                        text = "Tap to reveal",
                        fontSize = 11.sp,
                        fontWeight = FontWeight.ExtraBold,
                        color = cs.primary
                    )
                }
            }
        }
    }
}
