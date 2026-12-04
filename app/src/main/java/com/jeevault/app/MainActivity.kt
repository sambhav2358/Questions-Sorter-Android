package com.jeevault.app

import android.os.Bundle
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.compose.runtime.*
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.jeevault.app.ui.*
import com.jeevault.app.ui.screens.*
import com.jeevault.app.ui.theme.VaultTheme
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

class MainActivity : ComponentActivity() {
    private val viewModel: VaultViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()

        setContent {
            val uiState by viewModel.state.collectAsStateWithLifecycle()
            var latestToast by remember { mutableStateOf<ToastEvent?>(null) }
            var latestUndo by remember { mutableStateOf<UndoSnackbarEvent?>(null) }

            LaunchedEffect(Unit) {
                viewModel.toast.collect { latestToast = it }
            }
            LaunchedEffect(Unit) {
                viewModel.undoSnackbar.collect { latestUndo = it }
            }

            // Phase 2 Navigation Hook Dispatcher
            LaunchedEffect(Unit) {
                viewModel.phase2Events.collect { dest ->
                    val label = when (dest) {
                        Phase2Destination.PdfImporter -> "Phase 2 Hook → PDF Importer"
                        is Phase2Destination.BulkAnswerKey -> "Phase 2 Hook → Bulk Answer Key (${dest.initialPaper ?: "All"})"
                        is Phase2Destination.Whiteboard -> "Phase 2 Hook → Whiteboard (Q ID ${dest.questionId})"
                        Phase2Destination.CbtSimulator -> "Phase 2 Hook → JEE CBT Simulator"
                        Phase2Destination.MasteryAnalytics -> "Phase 2 Hook → Mastery & Mistake Analytics"
                        is Phase2Destination.SplitTrim -> "Phase 2 Hook → Split / Trim (Q ID ${dest.questionId})"
                        Phase2Destination.AiSolverConsole -> "Phase 2 Hook → AI Solver Console"
                        Phase2Destination.ExportRevisionPdf -> "Phase 2 Hook → Revision PDF Exporter"
                    }
                    Toast.makeText(this@MainActivity, label, Toast.LENGTH_SHORT).show()
                }
            }

            // Auto-Pause Per-Question Timer when Tablet Screen Locks / App Switches
            LifecycleEventEffect(Lifecycle.Event.ON_STOP) {
                viewModel.onAppBackgrounded()
            }
            LifecycleEventEffect(Lifecycle.Event.ON_START) {
                viewModel.onAppResumed()
            }

            // Android Storage Access Framework (SAF) JSON Backup Export / Import
            val exportLauncher = rememberLauncherForActivityResult(
                ActivityResultContracts.CreateDocument("application/json")
            ) { uri ->
                uri?.let {
                    runCatching {
                        val payload = viewModel.buildExportJsonString(selectedOnly = false)
                        contentResolver.openOutputStream(it)?.use { out ->
                            out.write(payload.toByteArray(Charsets.UTF_8))
                        }
                        Toast.makeText(this@MainActivity, "Exported JSON backup!", Toast.LENGTH_SHORT).show()
                    }
                }
            }

            val importLauncher = rememberLauncherForActivityResult(
                ActivityResultContracts.OpenDocument()
            ) { uri ->
                uri?.let {
                    runCatching {
                        val text = contentResolver.openInputStream(it)?.bufferedReader()?.use { r -> r.readText() }
                        if (!text.isNullOrBlank()) viewModel.importBackupJsonString(text)
                    }
                }
            }

            VaultTheme(
                seedHex = uiState.prefs.seedHex,
                isDark = uiState.prefs.isDarkTheme
            ) {
                MainWorkspaceScreen(
                    uiState = uiState,
                    viewModel = viewModel,
                    toastEvent = latestToast,
                    undoEvent = latestUndo
                )

                if (uiState.activeLightboxQuestionId != null) {
                    LightboxViewerDialog(uiState = uiState, viewModel = viewModel)
                }

                uiState.quickEditQuestion?.let { editQ ->
                    QuickEditQuestionDialog(
                        q = editQ,
                        onDismiss = { viewModel.closeQuickEdit() },
                        onSave = { qNum, sec, ans, hint, note ->
                            viewModel.saveQuickEdit(editQ.id, qNum, sec, ans, hint, note)
                        }
                    )
                }

                if (uiState.showPaperManager) {
                    PaperManagerDialog(uiState = uiState, viewModel = viewModel)
                }

                if (uiState.showSettingsDialog) {
                    SettingsDialog(
                        uiState = uiState,
                        viewModel = viewModel,
                        onExportJsonRequested = {
                            val date = SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Date())
                            exportLauncher.launch("jee-questions-backup-$date.json")
                        },
                        onImportJsonRequested = {
                            importLauncher.launch(arrayOf("application/json", "text/plain"))
                        }
                    )
                }

                uiState.conflictContext?.let { ctx ->
                    CloudConflictDialog(
                        ctx = ctx,
                        onResolve = { choice -> viewModel.resolveCloudConflict(choice) }
                    )
                }

                if (uiState.showClearConfirmDialog) {
                    ClearVaultConfirmDialog(
                        questionCount = uiState.allQuestions.size,
                        onDismiss = { viewModel.closeClearConfirmDialog() },
                        onConfirm = { viewModel.executeClearAllVault() }
                    )
                }
            }
        }
    }
}
