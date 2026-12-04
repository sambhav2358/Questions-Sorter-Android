package com.jeevault.app.ui.screens

import androidx.compose.animation.*
import androidx.compose.foundation.*
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.jeevault.app.data.model.*
import com.jeevault.app.domain.LocalChapterEngine
import com.jeevault.app.ui.Phase2Destination
import com.jeevault.app.ui.VaultUiState
import com.jeevault.app.ui.VaultViewModel
import com.jeevault.app.ui.components.M3ESpringDialogSurface
import com.jeevault.app.ui.components.M3ESwitch
import com.jeevault.app.ui.components.WavyLinearProgressIndicator
import com.jeevault.app.ui.theme.*
import kotlin.math.roundToInt

// ============================================================================
// 1. INLINE EDIT QUESTION DIALOG
// ============================================================================
@Composable
fun QuickEditQuestionDialog(
    q: QuestionRecord,
    onDismiss: () -> Unit,
    onSave: (qNum: String, section: String, ans: String, hint: String, note: String) -> Unit
) {
    val cs = MaterialTheme.colorScheme
    var qNum by remember(q.id) { mutableStateOf(q.questionNumber) }
    var section by remember(q.id) { mutableStateOf(q.section) }
    var ans by remember(q.id) { mutableStateOf(if (q.hasAnswerKey) q.answerKey else "") }
    var hint by remember(q.id) { mutableStateOf(q.hint) }
    var note by remember(q.id) { mutableStateOf(q.mistakeNote) }

    Dialog(onDismissRequest = onDismiss, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        M3ESpringDialogSurface(
            modifier = Modifier.widthIn(max = 520.dp).fillMaxWidth(0.92f)
        ) {
            Column {
                DialogHeader(
                    icon = Icons.Rounded.Edit,
                    shape = Cookie12Shape,
                    title = "Edit Q.${q.questionNumber} (${q.subject})",
                    subtitle = "${q.chapter} • ${q.paperName}",
                    onClose = onDismiss
                )
                Column(
                    modifier = Modifier
                        .padding(16.dp)
                        .verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        OutlinedTextField(
                            value = qNum,
                            onValueChange = { qNum = it },
                            label = { Text("Question #") },
                            singleLine = true,
                            shape = RoundedCornerShape(18.dp),
                            modifier = Modifier.weight(1f)
                        )
                        OutlinedTextField(
                            value = section,
                            onValueChange = { section = it },
                            label = { Text("Section (Optional)") },
                            singleLine = true,
                            shape = RoundedCornerShape(18.dp),
                            modifier = Modifier.weight(1f)
                        )
                    }
                    OutlinedTextField(
                        value = ans,
                        onValueChange = { ans = it },
                        label = { Text("Answer Key (e.g. (B), (A, C), 12.50)") },
                        singleLine = true,
                        shape = RoundedCornerShape(18.dp),
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = hint,
                        onValueChange = { hint = it },
                        label = { Text("1-Line Hint") },
                        minLines = 2,
                        shape = RoundedCornerShape(18.dp),
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = note,
                        onValueChange = { note = it },
                        label = { Text("Personal Mistake / Trick Note") },
                        minLines = 2,
                        shape = RoundedCornerShape(18.dp),
                        modifier = Modifier.fillMaxWidth()
                    )
                }
                Surface(color = cs.surfaceContainer) {
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(horizontal = 18.dp, vertical = 12.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.End)
                    ) {
                        FilledTonalButton(onClick = onDismiss) { Text("Cancel") }
                        Button(onClick = { onSave(qNum, section, ans, hint, note) }) {
                            Icon(Icons.Rounded.Check, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Save Changes")
                        }
                    }
                }
            }
        }
    }
}

// ============================================================================
// 2. PAPER MANAGER DIALOG
// ============================================================================
@Composable
fun PaperManagerDialog(
    uiState: VaultUiState,
    viewModel: VaultViewModel
) {
    val cs = MaterialTheme.colorScheme
    val summaries = remember(uiState.allQuestions) {
        uiState.allQuestions
            .groupBy { it.paperName.ifBlank { "Default Paper" } }
            .map { (name, list) ->
                PaperSummary(
                    paperName = name,
                    total = list.size,
                    solved = list.count { it.solved },
                    mappedAnswers = list.count { it.hasAnswerKey }
                )
            }
            .sortedByDescending { it.total }
    }
    var renameTarget by remember { mutableStateOf<String?>(null) }
    var renameText by remember { mutableStateOf("") }

    Dialog(
        onDismissRequest = { viewModel.closePaperManager() },
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        M3ESpringDialogSurface(
            modifier = Modifier
                .widthIn(max = 680.dp)
                .fillMaxWidth(0.92f)
                .heightIn(max = 640.dp)
        ) {
            Column(modifier = Modifier.fillMaxSize()) {
                DialogHeader(
                    icon = Icons.Rounded.FolderCopy,
                    shape = Clover8Shape,
                    title = "Paper Manager",
                    subtitle = "${summaries.size} papers • ${uiState.allQuestions.size} total questions",
                    onClose = { viewModel.closePaperManager() }
                )

                Column(
                    modifier = Modifier
                        .weight(1f)
                        .verticalScroll(rememberScrollState())
                        .padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(3.dp)
                ) {
                    if (summaries.isEmpty()) {
                        Surface(color = cs.surfaceContainer, shape = RoundedCornerShape(24.dp), modifier = Modifier.fillMaxWidth()) {
                            Text(
                                "No papers in your vault yet. Import a PDF or photo to begin!",
                                fontSize = 12.5.sp,
                                color = cs.onSurfaceVariant,
                                modifier = Modifier.padding(24.dp)
                            )
                        }
                    } else {
                        summaries.forEachIndexed { idx, p ->
                            val pct = if (p.total > 0) p.solved.toFloat() / p.total else 0f
                            val itemShape = segmentedItemShape(idx, summaries.size)
                            Surface(color = cs.surfaceContainerHighest, shape = itemShape, modifier = Modifier.fillMaxWidth()) {
                                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.SpaceBetween
                                    ) {
                                        Column(modifier = Modifier.weight(1f).padding(end = 8.dp)) {
                                            Text(p.paperName, fontSize = 13.sp, fontWeight = FontWeight.ExtraBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                            Text(
                                                "${p.solved}/${p.total} solved (${(pct * 100).roundToInt()}%) • ${p.mappedAnswers}/${p.total} answers mapped",
                                                fontSize = 11.sp,
                                                fontFamily = FontFamily.Monospace,
                                                color = cs.onSurfaceVariant
                                            )
                                        }
                                        Row(horizontalArrangement = Arrangement.spacedBy(4.dp), verticalAlignment = Alignment.CenterVertically) {
                                            FilledTonalButton(
                                                onClick = {
                                                    viewModel.closePaperManager()
                                                    viewModel.setPaperFilter(p.paperName)
                                                },
                                                contentPadding = PaddingValues(horizontal = 10.dp),
                                                modifier = Modifier.height(32.dp)
                                            ) { Text("Open", fontSize = 11.sp) }

                                            FilledTonalButton(
                                                onClick = {
                                                    viewModel.closePaperManager()
                                                    viewModel.navigatePhase2(Phase2Destination.BulkAnswerKey(p.paperName))
                                                },
                                                contentPadding = PaddingValues(horizontal = 10.dp),
                                                modifier = Modifier.height(32.dp)
                                            ) {
                                                Icon(Icons.Rounded.Key, contentDescription = null, modifier = Modifier.size(13.dp))
                                                Spacer(Modifier.width(4.dp))
                                                Text("Key", fontSize = 11.sp)
                                            }

                                            FilledTonalIconButton(
                                                onClick = { renameTarget = p.paperName; renameText = p.paperName },
                                                modifier = Modifier.size(32.dp)
                                            ) { Icon(Icons.Rounded.Edit, contentDescription = "Rename", modifier = Modifier.size(14.dp)) }

                                            FilledTonalIconButton(
                                                onClick = {
                                                    viewModel.closePaperManager()
                                                    viewModel.navigatePhase2(Phase2Destination.ExportRevisionPdf)
                                                },
                                                modifier = Modifier.size(32.dp)
                                            ) { Icon(Icons.Rounded.PictureAsPdf, contentDescription = "Export PDF", modifier = Modifier.size(14.dp)) }

                                            FilledTonalIconButton(
                                                onClick = { viewModel.deletePaper(p.paperName) },
                                                colors = IconButtonDefaults.filledTonalIconButtonColors(
                                                    containerColor = cs.errorContainer,
                                                    contentColor = cs.onErrorContainer
                                                ),
                                                modifier = Modifier.size(32.dp)
                                            ) { Icon(Icons.Rounded.DeleteOutline, contentDescription = "Delete Paper", modifier = Modifier.size(15.dp)) }
                                        }
                                    }
                                    Box(modifier = Modifier.fillMaxWidth().height(5.dp).clip(CircleShape).background(cs.onSurface.copy(alpha = 0.1f))) {
                                        Box(modifier = Modifier.fillMaxWidth(pct).fillMaxHeight().clip(CircleShape).background(cs.primary))
                                    }
                                }
                            }
                        }
                    }
                }

                Surface(color = cs.surfaceContainer) {
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(horizontal = 18.dp, vertical = 12.dp),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        FilledTonalButton(onClick = {
                            viewModel.closePaperManager()
                            viewModel.navigatePhase2(Phase2Destination.BulkAnswerKey())
                        }) {
                            Icon(Icons.Rounded.Key, contentDescription = null, modifier = Modifier.size(15.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Bulk Answer Key", fontSize = 12.sp)
                        }
                        Button(onClick = { viewModel.closePaperManager() }) {
                            Text("Done", fontSize = 12.sp)
                        }
                    }
                }
            }
        }
    }

    if (renameTarget != null) {
        AlertDialog(
            onDismissRequest = { renameTarget = null },
            title = { Text("Rename Paper") },
            text = {
                OutlinedTextField(
                    value = renameText,
                    onValueChange = { renameText = it },
                    singleLine = true,
                    shape = RoundedCornerShape(16.dp),
                    modifier = Modifier.fillMaxWidth()
                )
            },
            confirmButton = {
                Button(onClick = {
                    val old = renameTarget!!
                    renameTarget = null
                    viewModel.renamePaper(old, renameText)
                }) { Text("Rename") }
            },
            dismissButton = {
                TextButton(onClick = { renameTarget = null }) { Text("Cancel") }
            }
        )
    }
}

// ============================================================================
// 3. SETTINGS DIALOG (4-Item Segmented Hub + Subpages)
// ============================================================================
@Composable
fun SettingsDialog(
    uiState: VaultUiState,
    viewModel: VaultViewModel,
    onExportJsonRequested: () -> Unit,
    onImportJsonRequested: () -> Unit
) {
    val cs = MaterialTheme.colorScheme
    val p = uiState.prefs

    var geminiKey by remember(p.geminiApiKey) { mutableStateOf(p.geminiApiKey) }
    var geminiModel by remember(p.geminiModel) { mutableStateOf(p.geminiModel) }
    var githubPat by remember(p.githubPat) { mutableStateOf(p.githubPat) }
    var cloudAutoSync by remember(p.cloudAutoSync) { mutableStateOf(p.cloudAutoSync) }
    var autoSolveHints by remember(p.autoSolveHints) { mutableStateOf(p.autoSolveHints) }
    var padTop by remember(p.padTop) { mutableIntStateOf(p.padTop) }
    var padBottom by remember(p.padBottom) { mutableIntStateOf(p.padBottom) }
    var localAiUrl by remember(p.localAiServerUrl) { mutableStateOf(p.localAiServerUrl) }
    var showGeminiKey by remember { mutableStateOf(false) }
    var showPat by remember { mutableStateOf(false) }
    var showModelMenu by remember { mutableStateOf(false) }

    Dialog(
        onDismissRequest = { viewModel.closeSettingsDialog() },
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        M3ESpringDialogSurface(
            modifier = Modifier
                .widthIn(max = 540.dp)
                .fillMaxWidth(0.92f)
                .heightIn(max = 680.dp)
        ) {
            Column {
                // Header
                Surface(color = cs.surfaceContainer) {
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(horizontal = 18.dp, vertical = 14.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp), modifier = Modifier.weight(1f)) {
                            if (uiState.settingsPage != SettingsPage.HOME) {
                                Surface(
                                    color = cs.surfaceContainerHighest,
                                    shape = CircleShape,
                                    modifier = Modifier.size(36.dp).clip(CircleShape).clickable { viewModel.navigateSettingsPage(SettingsPage.HOME) }
                                ) {
                                    Box(contentAlignment = Alignment.Center) {
                                        Icon(Icons.Rounded.ArrowBack, contentDescription = "Back", modifier = Modifier.size(18.dp))
                                    }
                                }
                            } else {
                                Box(
                                    modifier = Modifier.size(40.dp).clip(Cookie12Shape).background(cs.primaryContainer),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Icon(Icons.Rounded.Settings, contentDescription = null, tint = cs.onPrimaryContainer, modifier = Modifier.size(20.dp))
                                }
                            }
                            Text(
                                text = uiState.settingsPage.title,
                                fontSize = 18.sp,
                                fontWeight = FontWeight.Bold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        Surface(
                            color = cs.secondaryContainer,
                            contentColor = cs.onSecondaryContainer,
                            shape = CircleShape,
                            modifier = Modifier.size(36.dp).clip(CircleShape).clickable { viewModel.closeSettingsDialog() }
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(Icons.Rounded.Close, contentDescription = "Close", modifier = Modifier.size(16.dp))
                            }
                        }
                    }
                }

                // Body
                Column(
                    modifier = Modifier
                        .weight(1f, fill = false)
                        .verticalScroll(rememberScrollState())
                        .padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    if (uiState.showSettingsMissingApiAlert) {
                        Surface(color = cs.primaryContainer, contentColor = cs.onPrimaryContainer, shape = RoundedCornerShape(20.dp)) {
                            Text(
                                "API Key Required for Gemini 3.8 Flash: Enter your Google AI Studio API Key below to generate Answer Keys & 1-Line Hints.",
                                fontSize = 12.sp,
                                modifier = Modifier.padding(14.dp)
                            )
                        }
                    }

                    AnimatedContent(
                        targetState = uiState.settingsPage,
                        transitionSpec = {
                            if (targetState != SettingsPage.HOME) {
                                (slideInHorizontally { it / 3 } + fadeIn()).togetherWith(slideOutHorizontally { -it / 4 } + fadeOut())
                            } else {
                                (slideInHorizontally { -it / 3 } + fadeIn()).togetherWith(slideOutHorizontally { it / 3 } + fadeOut())
                            }
                        },
                        label = "settings_pages"
                    ) { page ->
                        when (page) {
                            SettingsPage.HOME -> {
                                Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                                    SettingsHubRow(
                                        icon = Icons.Rounded.Key,
                                        shape = CircleShape,
                                        bg = cs.primaryContainer,
                                        fg = cs.onPrimaryContainer,
                                        title = "API Keys & Cloud Credentials",
                                        subtitle = "Gemini API Key & GitHub PAT",
                                        itemShape = segmentedItemShape(0, 4)
                                    ) { viewModel.navigateSettingsPage(SettingsPage.KEYS) }

                                    SettingsHubRow(
                                        icon = Icons.Rounded.Palette,
                                        shape = Cookie12Shape,
                                        bg = cs.secondaryContainer,
                                        fg = cs.onSecondaryContainer,
                                        title = "Appearance & Material You Theme",
                                        subtitle = "Dark/Light parity & dynamic M3E color seeds",
                                        itemShape = segmentedItemShape(1, 4)
                                    ) { viewModel.navigateSettingsPage(SettingsPage.THEME) }

                                    SettingsHubRow(
                                        icon = Icons.Rounded.CloudUpload,
                                        shape = Clover8Shape,
                                        bg = cs.tertiaryContainer,
                                        fg = cs.onTertiaryContainer,
                                        title = "Cloud Sync, Export & Vault Tools",
                                        subtitle = "GitHub Gist Sync, JSON Export/Import & Deduplicate",
                                        itemShape = segmentedItemShape(2, 4)
                                    ) { viewModel.navigateSettingsPage(SettingsPage.BACKUP) }

                                    SettingsHubRow(
                                        icon = Icons.Rounded.Lightbulb,
                                        shape = LeafShape,
                                        bg = cs.primaryContainer,
                                        fg = cs.onPrimaryContainer,
                                        title = "Gemini 3.8 Flash Solver & Scanner",
                                        subtitle = "Model Selector, Termux AI Server & Crop Margins",
                                        itemShape = segmentedItemShape(3, 4)
                                    ) { viewModel.navigateSettingsPage(SettingsPage.SCANNER) }
                                }
                            }

                            SettingsPage.KEYS -> {
                                Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                                    Surface(color = cs.surfaceContainerHighest, shape = segmentedItemShape(0, 2)) {
                                        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                            Text("Google AI Studio API Key (Gemini 3.8 Flash)", fontSize = 13.sp, fontWeight = FontWeight.Bold)
                                            OutlinedTextField(
                                                value = geminiKey,
                                                onValueChange = { geminiKey = it },
                                                placeholder = { Text("AIzaSy...") },
                                                singleLine = true,
                                                visualTransformation = if (showGeminiKey) VisualTransformation.None else PasswordVisualTransformation(),
                                                trailingIcon = {
                                                    IconButton(onClick = { showGeminiKey = !showGeminiKey }) {
                                                        Icon(if (showGeminiKey) Icons.Rounded.VisibilityOff else Icons.Rounded.Visibility, contentDescription = null)
                                                    }
                                                },
                                                shape = CircleShape,
                                                modifier = Modifier.fillMaxWidth()
                                            )
                                            Text("Stored locally on this device.", fontSize = 11.sp, color = cs.onSurfaceVariant)
                                        }
                                    }

                                    Surface(color = cs.surfaceContainerHighest, shape = segmentedItemShape(1, 2)) {
                                        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                            Text("GitHub Personal Access Token (gist scope)", fontSize = 13.sp, fontWeight = FontWeight.Bold)
                                            OutlinedTextField(
                                                value = githubPat,
                                                onValueChange = { githubPat = it },
                                                placeholder = { Text("ghp_...") },
                                                singleLine = true,
                                                visualTransformation = if (showPat) VisualTransformation.None else PasswordVisualTransformation(),
                                                trailingIcon = {
                                                    IconButton(onClick = { showPat = !showPat }) {
                                                        Icon(if (showPat) Icons.Rounded.VisibilityOff else Icons.Rounded.Visibility, contentDescription = null)
                                                    }
                                                },
                                                shape = CircleShape,
                                                modifier = Modifier.fillMaxWidth()
                                            )
                                            Text("Linked Gist: $DEFAULT_GIST_ID", fontSize = 11.sp, fontFamily = FontFamily.Monospace, color = cs.onSurfaceVariant)
                                        }
                                    }
                                }
                            }

                            SettingsPage.THEME -> {
                                Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                                    Surface(color = cs.surfaceContainerHighest, shape = segmentedItemShape(0, 4)) {
                                        Row(
                                            modifier = Modifier.fillMaxWidth().padding(16.dp),
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.SpaceBetween
                                        ) {
                                            Column {
                                                Text("Color Mode", fontSize = 13.sp, fontWeight = FontWeight.Bold)
                                                Text("Material 3 Expressive Light & Dark parity", fontSize = 11.sp, color = cs.onSurfaceVariant)
                                            }
                                            Row(
                                                modifier = Modifier.clip(CircleShape).background(cs.surfaceContainerLow).padding(3.dp),
                                                horizontalArrangement = Arrangement.spacedBy(3.dp)
                                            ) {
                                                listOf(true to "Dark", false to "Light").forEach { (darkVal, lbl) ->
                                                    val act = p.isDarkTheme == darkVal
                                                    Surface(
                                                        color = if (act) cs.primary else Color.Transparent,
                                                        contentColor = if (act) cs.onPrimary else cs.onSurfaceVariant,
                                                        shape = CircleShape,
                                                        modifier = Modifier.height(30.dp).clip(CircleShape).clickable { viewModel.setThemeMode(darkVal) }
                                                    ) {
                                                        Box(modifier = Modifier.padding(horizontal = 14.dp), contentAlignment = Alignment.Center) {
                                                            Text(lbl, fontSize = 11.5.sp, fontWeight = FontWeight.ExtraBold)
                                                        }
                                                    }
                                                }
                                            }
                                        }
                                    }

                                    Surface(color = cs.surfaceContainerHighest, shape = segmentedItemShape(1, 4)) {
                                        Row(
                                            modifier = Modifier.fillMaxWidth().padding(16.dp).clickable { viewModel.toggleDarkPaperMode() },
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.SpaceBetween
                                        ) {
                                            Column(modifier = Modifier.weight(1f).padding(end = 12.dp)) {
                                                Text("Soft Dark Paper (Night Study)", fontSize = 13.sp, fontWeight = FontWeight.Bold)
                                                Text("Inverts white question sheets to low-glare dark paper", fontSize = 11.sp, color = cs.onSurfaceVariant)
                                            }
                                            M3ESwitch(checked = p.darkPaperMode, onCheckedChange = { viewModel.toggleDarkPaperMode(it) })
                                        }
                                    }

                                    Surface(color = cs.surfaceContainerHighest, shape = segmentedItemShape(2, 4)) {
                                        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                                            Text("Dynamic Material You Color Seeds", fontSize = 13.sp, fontWeight = FontWeight.Bold)
                                            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                                M3E_SEED_PRESETS.chunked(4).forEach { rowPresets ->
                                                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                                        rowPresets.forEach { preset ->
                                                            val active = p.seedHex.equals(preset.hex, ignoreCase = true)
                                                            val swatchShape = when (preset.shapeIndex) {
                                                                0 -> Cookie12Shape
                                                                1 -> Clover8Shape
                                                                2 -> Flower4Shape
                                                                3 -> GemShape
                                                                else -> Sunny16Shape
                                                            }
                                                            val dotColor = Color(android.graphics.Color.parseColor(preset.hex))
                                                            Surface(
                                                                color = if (active) cs.primaryContainer else cs.surfaceContainer,
                                                                shape = RoundedCornerShape(18.dp),
                                                                modifier = Modifier
                                                                    .weight(1f)
                                                                    .clip(RoundedCornerShape(18.dp))
                                                                    .clickable { viewModel.setSeedColor(preset.hex) }
                                                            ) {
                                                                Column(
                                                                    modifier = Modifier.padding(vertical = 10.dp),
                                                                    horizontalAlignment = Alignment.CenterHorizontally,
                                                                    verticalArrangement = Arrangement.spacedBy(5.dp)
                                                                ) {
                                                                    Box(
                                                                        modifier = Modifier.size(34.dp).clip(swatchShape).background(dotColor),
                                                                        contentAlignment = Alignment.Center
                                                                    ) {
                                                                        if (active) Icon(Icons.Rounded.Check, contentDescription = null, tint = Color.White, modifier = Modifier.size(16.dp))
                                                                    }
                                                                    Text(preset.name, fontSize = 10.sp, fontWeight = FontWeight.Bold)
                                                                }
                                                            }
                                                        }
                                                    }
                                                }
                                            }
                                        }
                                    }

                                    Surface(color = cs.surfaceContainerHighest, shape = segmentedItemShape(3, 4)) {
                                        Row(
                                            modifier = Modifier.fillMaxWidth().padding(16.dp),
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.SpaceBetween
                                        ) {
                                            Column {
                                                Text("Custom Seed Color", fontSize = 13.sp, fontWeight = FontWeight.Bold)
                                                Text("Generate tonal ladder from any hex color", fontSize = 11.sp, color = cs.onSurfaceVariant)
                                            }
                                            Surface(
                                                color = cs.surfaceContainerLow,
                                                shape = CircleShape,
                                                modifier = Modifier.height(40.dp).clip(CircleShape).clickable { viewModel.openCustomColorPicker() }
                                            ) {
                                                Row(
                                                    modifier = Modifier.padding(start = 6.dp, end = 14.dp),
                                                    verticalAlignment = Alignment.CenterVertically,
                                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                                ) {
                                                    Box(
                                                        modifier = Modifier
                                                            .size(28.dp)
                                                            .clip(Clover8Shape)
                                                            .background(Color(android.graphics.Color.parseColor(p.seedHex)))
                                                    )
                                                    Text(p.seedHex.uppercase(), fontFamily = FontFamily.Monospace, fontSize = 11.sp, fontWeight = FontWeight.ExtraBold)
                                                    Icon(Icons.Rounded.Tune, contentDescription = null, tint = cs.onSurfaceVariant, modifier = Modifier.size(14.dp))
                                                }
                                            }
                                        }
                                    }
                                }
                            }

                            SettingsPage.BACKUP -> {
                                val learnedCount = remember(p.learningMemoryJson) {
                                    LocalChapterEngine.parseMemory(p.learningMemoryJson).totalDocs
                                }
                                Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                                    Surface(color = cs.surfaceContainerHighest, shape = segmentedItemShape(0, 3)) {
                                        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                                            Row(
                                                modifier = Modifier.fillMaxWidth(),
                                                verticalAlignment = Alignment.CenterVertically,
                                                horizontalArrangement = Arrangement.SpaceBetween
                                            ) {
                                                Text("GitHub Cloud Synchronization", fontSize = 13.sp, fontWeight = FontWeight.Bold, color = cs.primary)
                                                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                                    Text("Auto-Sync", fontSize = 12.sp, fontWeight = FontWeight.Bold)
                                                    M3ESwitch(checked = cloudAutoSync, onCheckedChange = { cloudAutoSync = it })
                                                }
                                            }
                                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                                Button(onClick = { viewModel.pushToCloud(true) }, modifier = Modifier.weight(1f)) {
                                                    Icon(Icons.Rounded.CloudUpload, contentDescription = null, modifier = Modifier.size(16.dp))
                                                    Spacer(Modifier.width(6.dp))
                                                    Text("Push to Cloud", fontSize = 12.sp)
                                                }
                                                FilledTonalButton(onClick = { viewModel.pullFromCloud(true) }, modifier = Modifier.weight(1f)) {
                                                    Icon(Icons.Rounded.CloudDownload, contentDescription = null, modifier = Modifier.size(16.dp))
                                                    Spacer(Modifier.width(6.dp))
                                                    Text("Pull from Cloud", fontSize = 12.sp)
                                                }
                                            }
                                            if (uiState.isSyncingCloud) WavyLinearProgressIndicator(progress = 0.72f)
                                            val syncLine = buildString {
                                                append(if (p.lastCloudSyncDisplay.isNotBlank()) "Last Cloud Sync: ${p.lastCloudSyncDisplay}" else "Linked Gist ID: $DEFAULT_GIST_ID")
                                                if (learnedCount > 0) append(" • Learned: $learnedCount rules")
                                            }
                                            Text(syncLine, fontSize = 11.sp, fontFamily = FontFamily.Monospace, color = cs.onSurfaceVariant)
                                        }
                                    }

                                    Surface(color = cs.surfaceContainerHighest, shape = segmentedItemShape(1, 3)) {
                                        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                                            Text("JSON BACKUP & DEDUPLICATION", fontSize = 11.sp, fontWeight = FontWeight.ExtraBold, color = cs.onSurfaceVariant)
                                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                                FilledTonalButton(onClick = { viewModel.deduplicateQuestions() }, modifier = Modifier.weight(1f)) {
                                                    Text("Deduplicate", fontSize = 11.5.sp)
                                                }
                                                Button(onClick = onExportJsonRequested, modifier = Modifier.weight(1f)) {
                                                    Text("Export", fontSize = 11.5.sp)
                                                }
                                                FilledTonalButton(onClick = onImportJsonRequested, modifier = Modifier.weight(1f)) {
                                                    Text("Import", fontSize = 11.5.sp)
                                                }
                                            }
                                        }
                                    }

                                    Surface(color = cs.surfaceContainerHighest, shape = segmentedItemShape(2, 3)) {
                                        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                                            Text("PAPERS & OFFLINE CACHE", fontSize = 11.sp, fontWeight = FontWeight.ExtraBold, color = cs.onSurfaceVariant)
                                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                                FilledTonalButton(
                                                    onClick = { viewModel.closeSettingsDialog(); viewModel.openPaperManager() },
                                                    modifier = Modifier.weight(1f)
                                                ) { Text("Manage Papers", fontSize = 11.5.sp) }
                                                Button(
                                                    onClick = { viewModel.closeSettingsDialog(); viewModel.navigatePhase2(Phase2Destination.BulkAnswerKey()) },
                                                    modifier = Modifier.weight(1f)
                                                ) { Text("Bulk Answer Key", fontSize = 11.5.sp) }
                                            }
                                            Text("Offline Room Cache: ${uiState.allQuestions.size} questions stored locally", fontSize = 11.sp, fontFamily = FontFamily.Monospace, color = cs.onSurfaceVariant)
                                        }
                                    }
                                }
                            }

                            SettingsPage.SCANNER -> {
                                Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                                    Surface(color = cs.surfaceContainerHighest, shape = segmentedItemShape(0, 4)) {
                                        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                                            Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween) {
                                                Text("AI Answer Key & Hint Console", fontSize = 13.sp, fontWeight = FontWeight.Bold, color = cs.primary)
                                                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                                    Text("Auto", fontSize = 11.5.sp, fontWeight = FontWeight.Bold)
                                                    M3ESwitch(checked = autoSolveHints, onCheckedChange = { autoSolveHints = it })
                                                }
                                            }
                                            Button(
                                                onClick = { viewModel.closeSettingsDialog(); viewModel.navigatePhase2(Phase2Destination.AiSolverConsole) },
                                                modifier = Modifier.fillMaxWidth()
                                            ) {
                                                Icon(Icons.Rounded.Lightbulb, contentDescription = null, modifier = Modifier.size(16.dp))
                                                Spacer(Modifier.width(6.dp))
                                                Text("Open Batch Solver Console", fontSize = 12.sp)
                                            }
                                            Text("Quota Today: ${uiState.rateLimit.dailyCount}/$MAX_DAILY_REQ_IST req (IST)", fontSize = 11.sp, fontFamily = FontFamily.Monospace, color = cs.onSurfaceVariant)
                                        }
                                    }

                                    Surface(color = cs.surfaceContainerHighest, shape = segmentedItemShape(1, 4)) {
                                        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                            Text("Gemini Model", fontSize = 13.sp, fontWeight = FontWeight.Bold)
                                            Box {
                                                val activeLbl = GEMINI_MODELS.find { it.first == geminiModel }?.second ?: GEMINI_MODELS.first().second
                                                Surface(
                                                    color = cs.surfaceContainerLow,
                                                    shape = CircleShape,
                                                    modifier = Modifier.fillMaxWidth().height(42.dp).clip(CircleShape).clickable { showModelMenu = true }
                                                ) {
                                                    Row(modifier = Modifier.padding(horizontal = 14.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween) {
                                                        Text(activeLbl, fontSize = 12.sp, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
                                                        Icon(Icons.Rounded.KeyboardArrowDown, contentDescription = null)
                                                    }
                                                }
                                                DropdownMenu(expanded = showModelMenu, onDismissRequest = { showModelMenu = false }) {
                                                    GEMINI_MODELS.forEach { (mVal, mLbl) ->
                                                        DropdownMenuItem(text = { Text(mLbl, fontSize = 12.sp) }, onClick = { showModelMenu = false; geminiModel = mVal })
                                                    }
                                                }
                                            }
                                        }
                                    }

                                    Surface(color = cs.surfaceContainerHighest, shape = segmentedItemShape(2, 4)) {
                                        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                            Text("Local AI Border Server URL (Termux)", fontSize = 13.sp, fontWeight = FontWeight.Bold)
                                            OutlinedTextField(
                                                value = localAiUrl,
                                                onValueChange = { localAiUrl = it },
                                                placeholder = { Text("Auto (127.0.0.1:8080 / :9931 / :11434)") },
                                                singleLine = true,
                                                shape = CircleShape,
                                                modifier = Modifier.fillMaxWidth()
                                            )
                                        }
                                    }

                                    Surface(color = cs.surfaceContainerHighest, shape = segmentedItemShape(3, 4)) {
                                        Row(modifier = Modifier.fillMaxWidth().padding(16.dp), horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                                            MarginStepper("Top Safe Margin", padTop, onDelta = { padTop = (padTop + it).coerceIn(0, 40) }, modifier = Modifier.weight(1f))
                                            MarginStepper("Bottom Safe Margin", padBottom, onDelta = { padBottom = (padBottom + it).coerceIn(0, 40) }, modifier = Modifier.weight(1f))
                                        }
                                    }
                                }
                            }
                        }
                    }
                }

                // Footer
                Surface(color = cs.surfaceContainer) {
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 12.dp),
                        horizontalArrangement = Arrangement.End
                    ) {
                        Button(onClick = {
                            viewModel.saveSettings(
                                geminiKey = geminiKey,
                                geminiModel = geminiModel,
                                githubPat = githubPat,
                                cloudAutoSync = cloudAutoSync,
                                autoSolveHints = autoSolveHints,
                                padTop = padTop,
                                padBottom = padBottom,
                                localAiUrl = localAiUrl,
                                closeAfter = true
                            )
                        }) {
                            Icon(Icons.Rounded.Check, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Save & Done", fontSize = 12.5.sp)
                        }
                    }
                }
            }
        }
    }

    if (uiState.showCustomColorPicker) {
        CustomColorPickerDialog(
            initialHex = p.seedHex,
            onDismiss = { viewModel.closeCustomColorPicker() },
            onApply = { hex ->
                viewModel.setSeedColor(hex)
                viewModel.closeCustomColorPicker()
            }
        )
    }
}

@Composable
private fun MarginStepper(label: String, value: Int, onDelta: (Int) -> Unit, modifier: Modifier = Modifier) {
    val cs = MaterialTheme.colorScheme
    Column(modifier = modifier, verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Text(label, fontSize = 11.sp, fontWeight = FontWeight.Bold, color = cs.onSurfaceVariant)
        Row(
            modifier = Modifier.height(36.dp).clip(CircleShape).background(cs.surfaceContainerLow).padding(3.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(2.dp)
        ) {
            Surface(
                color = cs.surfaceContainer,
                shape = RoundedCornerShape(topStart = 999.dp, bottomStart = 999.dp, topEnd = 6.dp, bottomEnd = 6.dp),
                modifier = Modifier.size(30.dp).clickable { onDelta(-2) }
            ) { Box(contentAlignment = Alignment.Center) { Icon(Icons.Rounded.Remove, contentDescription = null, modifier = Modifier.size(14.dp)) } }
            Text(value.toString(), fontFamily = FontFamily.Monospace, fontWeight = FontWeight.ExtraBold, fontSize = 12.sp, modifier = Modifier.padding(horizontal = 12.dp))
            Surface(
                color = cs.surfaceContainer,
                shape = RoundedCornerShape(topStart = 6.dp, bottomStart = 6.dp, topEnd = 999.dp, bottomEnd = 999.dp),
                modifier = Modifier.size(30.dp).clickable { onDelta(2) }
            ) { Box(contentAlignment = Alignment.Center) { Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(14.dp)) } }
        }
    }
}

@Composable
private fun SettingsHubRow(
    icon: ImageVector,
    shape: Shape,
    bg: Color,
    fg: Color,
    title: String,
    subtitle: String,
    itemShape: Shape,
    onClick: () -> Unit
) {
    val cs = MaterialTheme.colorScheme
    Surface(
        color = cs.surfaceContainerHighest,
        shape = itemShape,
        modifier = Modifier.fillMaxWidth().clip(itemShape).clickable(onClick = onClick)
    ) {
        Row(
            modifier = Modifier.padding(16.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp), modifier = Modifier.weight(1f)) {
                Box(modifier = Modifier.size(44.dp).clip(shape).background(bg), contentAlignment = Alignment.Center) {
                    Icon(icon, contentDescription = null, tint = fg, modifier = Modifier.size(20.dp))
                }
                Column {
                    Text(title, fontSize = 13.5.sp, fontWeight = FontWeight.Bold)
                    Text(subtitle, fontSize = 11.5.sp, color = cs.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
            }
            Icon(Icons.Rounded.ChevronRight, contentDescription = null, tint = cs.onSurfaceVariant)
        }
    }
}

// ============================================================================
// 4. CUSTOM HSV + HEX SEED COLOR PICKER DIALOG
// ============================================================================
@Composable
fun CustomColorPickerDialog(
    initialHex: String,
    onDismiss: () -> Unit,
    onApply: (String) -> Unit
) {
    val cs = MaterialTheme.colorScheme
    val initHsv = remember(initialHex) {
        val colorInt = runCatching { android.graphics.Color.parseColor(initialHex) }.getOrDefault(0xFF4F46E5.toInt())
        FloatArray(3).also { android.graphics.Color.colorToHSV(colorInt, it) }
    }
    var hue by remember { mutableFloatStateOf(initHsv[0]) }
    var sat by remember { mutableFloatStateOf(initHsv[1]) }
    var valBright by remember { mutableFloatStateOf(initHsv[2].coerceAtLeast(0.18f)) }
    var svSize by remember { mutableStateOf(IntSize.Zero) }
    var hueSize by remember { mutableStateOf(IntSize.Zero) }

    val currentColor = remember(hue, sat, valBright) {
        Color(android.graphics.Color.HSVToColor(floatArrayOf(hue, sat, valBright)))
    }
    val currentHex = remember(currentColor) {
        val r = (currentColor.red * 255f).roundToInt().coerceIn(0, 255)
        val g = (currentColor.green * 255f).roundToInt().coerceIn(0, 255)
        val b = (currentColor.blue * 255f).roundToInt().coerceIn(0, 255)
        "#%02X%02X%02X".format(r, g, b)
    }
    var hexInput by remember(currentHex) { mutableStateOf(currentHex) }

    Dialog(onDismissRequest = onDismiss) {
        M3ESpringDialogSurface(modifier = Modifier.widthIn(max = 360.dp).fillMaxWidth()) {
            Column {
                DialogHeader(Icons.Rounded.Colorize, Cookie12Shape, "Custom Theme Color", "Live Material 3 Expressive seed", onDismiss)
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    // 2D Saturation x Value Canvas
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(176.dp)
                            .clip(RoundedCornerShape(20.dp))
                            .onSizeChanged { svSize = it }
                            .pointerInput(Unit) {
                                detectTapGestures { offset ->
                                    if (svSize.width > 0 && svSize.height > 0) {
                                        sat = (offset.x / svSize.width).coerceIn(0f, 1f)
                                        valBright = (1f - offset.y / svSize.height).coerceIn(0.08f, 1f)
                                    }
                                }
                            }
                            .pointerInput(Unit) {
                                detectDragGestures { change, _ ->
                                    change.consume()
                                    if (svSize.width > 0 && svSize.height > 0) {
                                        sat = (change.position.x / svSize.width).coerceIn(0f, 1f)
                                        valBright = (1f - change.position.y / svSize.height).coerceIn(0.08f, 1f)
                                    }
                                }
                            }
                    ) {
                        Canvas(modifier = Modifier.fillMaxSize()) {
                            val hueColor = Color(android.graphics.Color.HSVToColor(floatArrayOf(hue, 1f, 1f)))
                            drawRect(Brush.horizontalGradient(listOf(Color.White, hueColor)))
                            drawRect(Brush.verticalGradient(listOf(Color.Transparent, Color.Black)))
                            val tx = sat * size.width
                            val ty = (1f - valBright) * size.height
                            drawCircle(currentColor, radius = 10.dp.toPx(), center = Offset(tx, ty))
                            drawCircle(Color.White, radius = 10.dp.toPx(), center = Offset(tx, ty), style = androidx.compose.ui.graphics.drawscope.Stroke(3.dp.toPx()))
                        }
                    }

                    // Hue Strip
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(22.dp)
                            .clip(CircleShape)
                            .onSizeChanged { hueSize = it }
                            .pointerInput(Unit) {
                                detectTapGestures { offset ->
                                    if (hueSize.width > 0) hue = ((offset.x / hueSize.width).coerceIn(0f, 0.999f)) * 360f
                                }
                            }
                            .pointerInput(Unit) {
                                detectDragGestures { change, _ ->
                                    change.consume()
                                    if (hueSize.width > 0) hue = ((change.position.x / hueSize.width).coerceIn(0f, 0.999f)) * 360f
                                }
                            }
                    ) {
                        Canvas(modifier = Modifier.fillMaxSize()) {
                            val rainbow = (0..6).map { Color.hsl(it * 60f % 360f, 1f, 0.5f) }
                            drawRect(Brush.horizontalGradient(rainbow))
                            val tx = (hue / 360f) * size.width
                            drawCircle(Color.hsl(hue, 1f, 0.5f), radius = 9.dp.toPx(), center = Offset(tx, size.height / 2f))
                            drawCircle(Color.White, radius = 9.dp.toPx(), center = Offset(tx, size.height / 2f), style = androidx.compose.ui.graphics.drawscope.Stroke(2.5.dp.toPx()))
                        }
                    }

                    // Live Swatch + Hex Input
                    Surface(color = cs.surfaceContainer, shape = RoundedCornerShape(20.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth().padding(12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            Box(modifier = Modifier.size(38.dp).clip(Cookie12Shape).background(currentColor))
                            OutlinedTextField(
                                value = hexInput,
                                onValueChange = { raw ->
                                    hexInput = raw.uppercase()
                                    val clean = if (raw.startsWith("#")) raw else "#$raw"
                                    if (Regex("^#[0-9A-Fa-f]{6}$").matches(clean)) {
                                        val hsv = FloatArray(3)
                                        android.graphics.Color.colorToHSV(android.graphics.Color.parseColor(clean), hsv)
                                        hue = hsv[0]; sat = hsv[1]; valBright = hsv[2]
                                    }
                                },
                                singleLine = true,
                                label = { Text("Seed Hex") },
                                shape = RoundedCornerShape(14.dp),
                                modifier = Modifier.weight(1f)
                            )
                        }
                    }
                }
                Surface(color = cs.surfaceContainer) {
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(14.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.End)
                    ) {
                        FilledTonalButton(onClick = onDismiss) { Text("Cancel") }
                        Button(onClick = { onApply(currentHex) }) { Text("Apply Color") }
                    }
                }
            }
        }
    }
}

// ============================================================================
// 5. MULTI-DEVICE CLOUD CONFLICT GUARD & CLEAR ALL DIALOGS
// ============================================================================
@Composable
fun CloudConflictDialog(
    ctx: CloudConflictContext,
    onResolve: (String) -> Unit
) {
    val cs = MaterialTheme.colorScheme
    val ext = LocalVaultColors.current
    Dialog(onDismissRequest = { onResolve("CANCEL") }) {
        M3ESpringDialogSurface(modifier = Modifier.widthIn(max = 440.dp).fillMaxWidth()) {
            Column(
                modifier = Modifier.padding(24.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                Box(modifier = Modifier.size(56.dp).clip(Cookie12Shape).background(ext.warningContainer), contentAlignment = Alignment.Center) {
                    Icon(Icons.Rounded.CloudSync, contentDescription = null, tint = ext.onWarningContainer, modifier = Modifier.size(28.dp))
                }
                Text("Newer Cloud Changes Detected", fontSize = 18.sp, fontWeight = FontWeight.Bold)
                Text(
                    "Another device pushed updates to your GitHub Cloud Vault since your last pull.",
                    fontSize = 12.sp,
                    color = cs.onSurfaceVariant
                )
                Surface(color = cs.surfaceContainer, shape = RoundedCornerShape(20.dp), modifier = Modifier.fillMaxWidth()) {
                    Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text("Cloud Updated: ${ctx.remoteUpdatedAt}", fontSize = 11.sp, fontFamily = FontFamily.Monospace, color = ext.warning)
                        Text("Cloud Questions: ${ctx.remoteCount}", fontSize = 11.sp, fontFamily = FontFamily.Monospace)
                        Text("Your Last Pull: ${ctx.localLastPullAt}", fontSize = 11.sp, fontFamily = FontFamily.Monospace)
                        Text("Local Questions: ${ctx.localCount}", fontSize = 11.sp, fontFamily = FontFamily.Monospace)
                    }
                }
                Button(onClick = { onResolve("MERGE") }, modifier = Modifier.fillMaxWidth()) {
                    Text("Pull & Smart-Merge (Recommended)", fontSize = 12.sp)
                }
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FilledTonalButton(
                        onClick = { onResolve("OVERWRITE") },
                        colors = ButtonDefaults.filledTonalButtonColors(containerColor = cs.errorContainer, contentColor = cs.onErrorContainer),
                        modifier = Modifier.weight(1f)
                    ) { Text("Overwrite Cloud", fontSize = 11.5.sp) }
                    FilledTonalButton(onClick = { onResolve("CANCEL") }, modifier = Modifier.weight(1f)) {
                        Text("Cancel", fontSize = 11.5.sp)
                    }
                }
            }
        }
    }
}

@Composable
fun ClearVaultConfirmDialog(
    questionCount: Int,
    onDismiss: () -> Unit,
    onConfirm: () -> Unit
) {
    val cs = MaterialTheme.colorScheme
    var doubleChecked by remember { mutableStateOf(false) }

    Dialog(onDismissRequest = onDismiss) {
        M3ESpringDialogSurface(modifier = Modifier.widthIn(max = 420.dp).fillMaxWidth()) {
            Column(
                modifier = Modifier.padding(24.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                Box(modifier = Modifier.size(56.dp).clip(Cookie12Shape).background(cs.errorContainer), contentAlignment = Alignment.Center) {
                    Icon(Icons.Rounded.WarningAmber, contentDescription = null, tint = cs.onErrorContainer, modifier = Modifier.size(28.dp))
                }
                Text("Delete All Questions?", fontSize = 18.sp, fontWeight = FontWeight.Bold)
                Text(
                    "This permanently removes every question from your vault and syncs the deletion to GitHub Cloud.",
                    fontSize = 12.sp,
                    color = cs.onSurfaceVariant
                )
                Surface(
                    color = cs.surfaceContainer,
                    shape = RoundedCornerShape(20.dp),
                    modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(20.dp)).clickable { doubleChecked = !doubleChecked }
                ) {
                    Row(modifier = Modifier.padding(14.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        Checkbox(checked = doubleChecked, onCheckedChange = { doubleChecked = it })
                        Text("Yes, permanently delete all $questionCount questions.", fontSize = 12.sp, fontWeight = FontWeight.Bold)
                    }
                }
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.End)) {
                    FilledTonalButton(onClick = onDismiss) { Text("Cancel") }
                    Button(
                        onClick = onConfirm,
                        enabled = doubleChecked,
                        colors = ButtonDefaults.buttonColors(containerColor = cs.error, contentColor = cs.onError)
                    ) { Text("Delete Everything") }
                }
            }
        }
    }
}

@Composable
private fun DialogHeader(
    icon: ImageVector,
    shape: Shape,
    title: String,
    subtitle: String,
    onClose: () -> Unit
) {
    val cs = MaterialTheme.colorScheme
    Surface(color = cs.surfaceContainer) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 18.dp, vertical = 14.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp), modifier = Modifier.weight(1f)) {
                Box(modifier = Modifier.size(40.dp).clip(shape).background(cs.primaryContainer), contentAlignment = Alignment.Center) {
                    Icon(icon, contentDescription = null, tint = cs.onPrimaryContainer, modifier = Modifier.size(20.dp))
                }
                Column {
                    Text(title, fontSize = 16.sp, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Text(subtitle, fontSize = 11.sp, color = cs.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
            }
            Surface(
                color = cs.secondaryContainer,
                contentColor = cs.onSecondaryContainer,
                shape = CircleShape,
                modifier = Modifier.size(36.dp).clip(CircleShape).clickable(onClick = onClose)
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(Icons.Rounded.Close, contentDescription = "Close", modifier = Modifier.size(16.dp))
                }
            }
        }
    }
}

private fun segmentedItemShape(index: Int, total: Int): Shape = when {
    total <= 1 -> RoundedCornerShape(24.dp)
    index == 0 -> RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp, bottomStart = 6.dp, bottomEnd = 6.dp)
    index == total - 1 -> RoundedCornerShape(topStart = 6.dp, topEnd = 6.dp, bottomStart = 24.dp, bottomEnd = 24.dp)
    else -> RoundedCornerShape(6.dp)
}
