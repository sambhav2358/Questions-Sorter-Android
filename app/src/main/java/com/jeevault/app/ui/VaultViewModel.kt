package com.jeevault.app.ui

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.jeevault.app.data.local.*
import com.jeevault.app.data.model.*
import com.jeevault.app.data.remote.CloudPushResult
import com.jeevault.app.data.remote.GitHubGistService
import com.jeevault.app.domain.LocalChapterEngine
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.launch
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

sealed interface Phase2Destination {
    data object PdfImporter : Phase2Destination
    data class BulkAnswerKey(val initialPaper: String? = null) : Phase2Destination
    data class Whiteboard(val questionId: Long) : Phase2Destination
    data object CbtSimulator : Phase2Destination
    data object MasteryAnalytics : Phase2Destination
    data class SplitTrim(val questionId: Long) : Phase2Destination
    data object AiSolverConsole : Phase2Destination
    data object ExportRevisionPdf : Phase2Destination
}

data class ToastEvent(val message: String, val isWarning: Boolean = false, val id: Long = System.nanoTime())
data class UndoSnackbarEvent(
    val message: String,
    val actionLabel: String = "Undo",
    val onUndo: () -> Unit,
    val id: Long = System.nanoTime()
)

data class VaultUiState(
    val allQuestions: List<QuestionRecord> = emptyList(),
    val filteredQuestions: List<QuestionRecord> = emptyList(),
    val prefs: VaultPrefs = VaultPrefs(),
    val subjectFilter: String = "ALL",
    val chapterFilter: String = "ALL",
    val statusFilter: StatusFilter = StatusFilter.ALL,
    val paperFilter: String = "ALL",
    val tagFilter: String = "ALL",
    val sortMode: SortMode = SortMode.Q_NUM,
    val searchQuery: String = "",
    val isSyncingCloud: Boolean = true,
    val cloudSyncError: String? = null,
    val multiSelectMode: Boolean = false,
    val selectedIds: Set<Long> = emptySet(),
    val isDrawerOpen: Boolean = false,
    val drawerChapterSearch: String = "",
    val activeLightboxQuestionId: Long? = null,
    val lightboxContextIds: List<Long> = emptyList(),
    val revealedHintIds: Set<Long> = emptySet(),
    val revealedAnswerIds: Set<Long> = emptySet(),
    val isSolvingSinglePopup: Boolean = false,
    val timerPaused: Boolean = true,
    val showSettingsDialog: Boolean = false,
    val settingsPage: SettingsPage = SettingsPage.HOME,
    val showSettingsMissingApiAlert: Boolean = false,
    val showPaperManager: Boolean = false,
    val quickEditQuestion: QuestionRecord? = null,
    val showClearConfirmDialog: Boolean = false,
    val showCustomColorPicker: Boolean = false,
    val conflictContext: CloudConflictContext? = null,
    val rateLimit: RateLimitState = RateLimitState(),
    val planeTransitionDir: Int = 0,
    val planeTransitionKey: Int = 0
)

class VaultViewModel(application: Application) : AndroidViewModel(application) {
    private val dao = VaultDatabase.getInstance(application).questionDao()
    private val imageStore = ImageFileStore(application)
    private val prefsMgr = PreferencesManager(application)
    private val gistService = GitHubGistService()
    private val json = Json { ignoreUnknownKeys = true; encodeDefaults = true; coerceInputValues = true }

    private val _state = MutableStateFlow(VaultUiState())
    val state: StateFlow<VaultUiState> = _state.asStateFlow()

    private val _toast = MutableSharedFlow<ToastEvent>(extraBufferCapacity = 4)
    val toast: SharedFlow<ToastEvent> = _toast.asSharedFlow()

    private val _undoSnackbar = MutableSharedFlow<UndoSnackbarEvent>(extraBufferCapacity = 2)
    val undoSnackbar: SharedFlow<UndoSnackbarEvent> = _undoSnackbar.asSharedFlow()

    private val _phase2Events = MutableSharedFlow<Phase2Destination>(extraBufferCapacity = 4)
    val phase2Events: SharedFlow<Phase2Destination> = _phase2Events.asSharedFlow()

    private var autoSyncJob: Job? = null
    private var timerJob: Job? = null
    private var timerAutoPausedOnPause = false

    init {
        viewModelScope.launch {
            prefsMgr.prefsFlow.collect { p ->
                val rl = runCatching {
                    if (p.rateLimitCacheJson.isNotBlank()) json.decodeFromString<RateLimitState>(p.rateLimitCacheJson)
                    else RateLimitState()
                }.getOrDefault(RateLimitState())
                _state.update { it.copy(prefs = p, rateLimit = rl) }
            }
        }
        bootFromRoomThenSync()
    }

    private fun bootFromRoomThenSync() {
        viewModelScope.launch {
            val loadedPrefs = prefsMgr.current()
            val rl = runCatching {
                if (loadedPrefs.rateLimitCacheJson.isNotBlank()) {
                    json.decodeFromString<RateLimitState>(loadedPrefs.rateLimitCacheJson)
                } else RateLimitState()
            }.getOrDefault(RateLimitState())
            _state.update { it.copy(prefs = loadedPrefs, rateLimit = rl) }

            val cached = runCatching { dao.getAllOnce().map { it.toDomain() } }.getOrDefault(emptyList())
            if (cached.isNotEmpty()) {
                applySortedQuestions(cached, syncing = false)
                pullFromCloud(manualNotify = false, silentBackground = true)
            } else {
                _state.update { it.copy(isSyncingCloud = true) }
                pullFromCloud(manualNotify = false, silentBackground = false)
            }
        }
    }

    private fun applySortedQuestions(list: List<QuestionRecord>, syncing: Boolean = _state.value.isSyncingCloud) {
        val sortMode = _state.value.sortMode
        val paperDupMap = mutableMapOf<String, Boolean>()
        val seenPerPaper = mutableMapOf<String, MutableSet<String>>()
        for (q in list) {
            val pKey = q.paperName.ifBlank { "Default Paper" }
            val qKey = q.questionNumber.trim()
            val set = seenPerPaper.getOrPut(pKey) { mutableSetOf() }
            if (!set.add(qKey)) paperDupMap[pKey] = true
        }

        val sorted = list.sortedWith { a, b ->
            when (sortMode) {
                SortMode.TIME_DESC -> {
                    val td = b.timeSpent.compareTo(a.timeSpent)
                    if (td != 0) return@sortedWith td
                }
                SortMode.NEWEST -> {
                    val cd = b.createdAt.compareTo(a.createdAt)
                    if (cd != 0) return@sortedWith cd
                }
                SortMode.Q_NUM -> Unit
            }
            val samePaper = a.paperName == b.paperName
            val pKey = a.paperName.ifBlank { "Default Paper" }
            if (samePaper && (paperDupMap[pKey] == true || (a.paperOrder > 0 && b.paperOrder > 0))) {
                if (a.paperOrder > 0 && b.paperOrder > 0 && a.paperOrder != b.paperOrder) {
                    return@sortedWith a.paperOrder.compareTo(b.paperOrder)
                }
                val pd = a.page.compareTo(b.page)
                if (pd != 0) return@sortedWith pd
                val cd = a.createdAt.compareTo(b.createdAt)
                if (cd != 0) return@sortedWith cd
            }
            val nA = a.questionNumber.replace(Regex("[^\\d.]"), "").toDoubleOrNull() ?: 9999.0
            val nB = b.questionNumber.replace(Regex("[^\\d.]"), "").toDoubleOrNull() ?: 9999.0
            if (nA != nB) nA.compareTo(nB) else a.questionNumber.compareTo(b.questionNumber)
        }

        _state.update { s ->
            val updated = s.copy(allQuestions = sorted, isSyncingCloud = syncing)
            updated.copy(filteredQuestions = computeFiltered(updated))
        }
    }

    private fun computeFiltered(s: VaultUiState): List<QuestionRecord> {
        val tokens = s.searchQuery
            .lowercase()
            .replace(Regex("[^\\w\\s.]"), " ")
            .replace(Regex("\\s+"), " ")
            .trim()
            .split(" ")
            .filter { it.isNotBlank() }

        return s.allQuestions.filter { q ->
            if (s.subjectFilter != "ALL" && q.subject != s.subjectFilter) return@filter false
            if (s.chapterFilter != "ALL" && q.chapter != s.chapterFilter) return@filter false
            if (s.paperFilter != "ALL" && q.paperName != s.paperFilter) return@filter false
            if (s.tagFilter != "ALL" && q.noteTag != s.tagFilter) return@filter false
            when (s.statusFilter) {
                StatusFilter.UNSOLVED -> if (q.solved) return@filter false
                StatusFilter.SOLVED -> if (!q.solved) return@filter false
                StatusFilter.STARRED -> if (!q.starred) return@filter false
                StatusFilter.ALL -> Unit
            }
            if (tokens.isNotEmpty()) {
                val hay = "q.${q.questionNumber} ${q.questionNumber} ${q.subject} ${q.chapter} ${q.paperName} ${q.noteTag} ${q.mistakeNote} ${q.ocrText} ${q.hint} ${q.firstLineSnippet} ${q.lastLineSnippet}"
                    .lowercase()
                if (tokens.any { !hay.contains(it) }) return@filter false
            }
            true
        }
    }

    private fun updateFilters(transform: (VaultUiState) -> VaultUiState) {
        _state.update { current ->
            val next = transform(current)
            next.copy(filteredQuestions = computeFiltered(next))
        }
    }

    private suspend fun saveQuestionsToRoomWithFiles(questions: List<QuestionRecord>): List<QuestionRecord> {
        val seenIds = mutableSetOf<Long>()
        val seenUids = mutableSetOf<String>()
        val fileBacked = questions.map { rawQ ->
            val safeId = if (seenIds.add(rawQ.id)) rawQ.id else generateUniqueId().also { seenIds.add(it) }
            val safeUid = if (rawQ.uid.isNotBlank() && seenUids.add(rawQ.uid)) rawQ.uid else generateQuestionUid().also { seenUids.add(it) }
            val q = rawQ.copy(id = safeId, uid = safeUid)
            if (q.imageDataUrl.startsWith("data:")) {
                val path = imageStore.persistImage(q.uid, q.imageDataUrl)
                q.copy(imageDataUrl = path)
            } else {
                q
            }
        }
        dao.replaceAll(fileBacked.map { it.toEntity() })
        imageStore.pruneUnused(fileBacked.mapNotNull { it.imageDataUrl.takeIf { p -> p.isNotBlank() && !p.startsWith("data:") } }.toSet())
        return fileBacked
    }

    private suspend fun hydrateQuestionsForCloud(questions: List<QuestionRecord>): List<QuestionRecord> {
        return questions.map { q ->
            if (q.imageDataUrl.isNotBlank() && !q.imageDataUrl.startsWith("data:")) {
                q.copy(imageDataUrl = imageStore.toDataUrl(q.imageDataUrl))
            } else {
                q
            }
        }
    }

    private fun persistRoomAndScheduleSync(questions: List<QuestionRecord>, allowEmptyPush: Boolean = false) {
        viewModelScope.launch {
            saveQuestionsToRoomWithFiles(questions)
        }
        val p = _state.value.prefs
        if (p.githubPat.isNotBlank() && p.cloudAutoSync) {
            autoSyncJob?.cancel()
            autoSyncJob = viewModelScope.launch {
                delay(1200L)
                pushToCloud(manualNotify = false, allowEmptyPush = allowEmptyPush)
            }
        }
    }

    private fun emitToast(msg: String, isWarn: Boolean = false) {
        _toast.tryEmit(ToastEvent(msg, isWarn))
    }

    // =========================================================================
    // FILTER & NAVIGATION ACTIONS
    // =========================================================================
    fun selectSubjectChapter(subject: String, chapter: String) {
        updateFilters {
            it.copy(
                subjectFilter = subject,
                chapterFilter = chapter,
                isDrawerOpen = false,
                planeTransitionDir = 0,
                planeTransitionKey = it.planeTransitionKey + 1
            )
        }
    }

    fun clearActiveChapterFilter() {
        updateFilters { it.copy(chapterFilter = "ALL") }
    }

    fun setStatusFilter(status: StatusFilter) {
        updateFilters { cur ->
            if (cur.statusFilter == status) return@updateFilters cur
            val dir = if (status.ordinal > cur.statusFilter.ordinal) 1 else -1
            cur.copy(
                statusFilter = status,
                planeTransitionDir = dir,
                planeTransitionKey = cur.planeTransitionKey + 1
            )
        }
    }

    fun setPaperFilter(paper: String) {
        updateFilters { it.copy(paperFilter = paper) }
    }

    fun setTagFilter(tag: String) {
        updateFilters { it.copy(tagFilter = tag) }
    }

    fun setSearchQuery(query: String) {
        updateFilters { it.copy(searchQuery = query) }
    }

    fun setSortMode(mode: SortMode) {
        _state.update { it.copy(sortMode = mode) }
        applySortedQuestions(_state.value.allQuestions)
    }

    fun resetAllFilters() {
        updateFilters {
            it.copy(
                subjectFilter = "ALL",
                chapterFilter = "ALL",
                paperFilter = "ALL",
                tagFilter = "ALL",
                statusFilter = StatusFilter.ALL,
                searchQuery = ""
            )
        }
    }

    fun toggleDrawer(open: Boolean? = null) {
        _state.update { it.copy(isDrawerOpen = open ?: !it.isDrawerOpen) }
    }

    fun setDrawerChapterSearch(query: String) {
        _state.update { it.copy(drawerChapterSearch = query) }
    }

    // =========================================================================
    // QUESTION MUTATIONS (STAR, SOLVED, TAG, SUBJECT/CHAPTER, DELETE + UNDO)
    // =========================================================================
    fun toggleQuestionBool(id: Long, toggleStarred: Boolean) {
        val next = _state.value.allQuestions.map { q ->
            if (q.id != id) q
            else if (toggleStarred) q.copy(starred = !q.starred)
            else q.copy(solved = !q.solved)
        }
        applySortedQuestions(next)
        persistRoomAndScheduleSync(next)
    }

    fun updateQuestionTag(id: Long, tag: String) {
        val next = _state.value.allQuestions.map { q ->
            if (q.id == id) q.copy(noteTag = tag) else q
        }
        applySortedQuestions(next)
        persistRoomAndScheduleSync(next)
    }

    fun updateQuestionSubjectOrChapter(id: Long, newSubject: String, newChapter: String) {
        val oldQ = _state.value.allQuestions.find { it.id == id } ?: return
        val next = _state.value.allQuestions.map { q ->
            if (q.id == id) q.copy(subject = newSubject, chapter = newChapter) else q
        }
        applySortedQuestions(next)

        // Train CRDT LocalChapterEngine memory just like app.js
        val sampleText = "${oldQ.ocrText} ${oldQ.firstLineSnippet} ${oldQ.lastLineSnippet}".trim()
        if (sampleText.isNotBlank() && (oldQ.subject != newSubject || oldQ.chapter != newChapter)) {
            viewModelScope.launch {
                val updatedMem = LocalChapterEngine.learnCorrection(
                    currentMemoryJson = _state.value.prefs.learningMemoryJson,
                    rawText = sampleText,
                    subject = newSubject,
                    chapter = newChapter,
                    wrongSubject = oldQ.subject,
                    wrongChapter = oldQ.chapter
                )
                if (updatedMem != null) {
                    prefsMgr.saveLearningMemoryJson(LocalChapterEngine.serializeMemory(updatedMem))
                }
            }
        }
        persistRoomAndScheduleSync(next)
    }

    fun toggleEliminatedOption(id: Long, option: String) {
        val next = _state.value.allQuestions.map { q ->
            if (q.id != id) q else {
                val updated = if (q.eliminatedOptions.contains(option)) {
                    q.eliminatedOptions - option
                } else {
                    q.eliminatedOptions + option
                }
                q.copy(eliminatedOptions = updated)
            }
        }
        applySortedQuestions(next)
        persistRoomAndScheduleSync(next)
    }

    fun deleteQuestion(id: Long) {
        val current = _state.value.allQuestions
        val idx = current.indexOfFirst { it.id == id }
        if (idx < 0) return
        val removed = current[idx]
        val next = current.filterNot { it.id == id }
        applySortedQuestions(next)
        persistRoomAndScheduleSync(next, allowEmptyPush = next.isEmpty())

        _undoSnackbar.tryEmit(
            UndoSnackbarEvent(
                message = "Question Q.${removed.questionNumber} deleted",
                onUndo = {
                    val restored = _state.value.allQuestions.toMutableList()
                    restored.add(idx.coerceIn(0, restored.size), removed)
                    applySortedQuestions(restored)
                    persistRoomAndScheduleSync(restored)
                    emitToast("Restored Q.${removed.questionNumber}")
                }
            )
        )
    }

    fun deduplicateQuestions() {
        val seen = mutableSetOf<String>()
        val unique = mutableListOf<QuestionRecord>()
        var removed = 0
        for (q in _state.value.allQuestions) {
            val key = "${q.paperName.lowercase()}::${q.subject}::${q.questionNumber.trim()}"
            if (seen.add(key)) unique.add(q) else removed++
        }
        if (removed > 0) {
            applySortedQuestions(unique)
            persistRoomAndScheduleSync(unique)
            emitToast("Removed $removed duplicate questions!")
        } else {
            emitToast("No duplicate questions found ✓")
        }
    }

    fun openClearConfirmDialog() {
        if (_state.value.allQuestions.isEmpty()) {
            emitToast("Question vault is already empty!")
            return
        }
        _state.update { it.copy(showClearConfirmDialog = true) }
    }

    fun closeClearConfirmDialog() {
        _state.update { it.copy(showClearConfirmDialog = false) }
    }

    fun executeClearAllVault() {
        _state.update { it.copy(showClearConfirmDialog = false, isDrawerOpen = false) }
        applySortedQuestions(emptyList())
        persistRoomAndScheduleSync(emptyList(), allowEmptyPush = true)
        emitToast("Deleted all questions & synced to Cloud", isWarn = true)
    }

    // =========================================================================
    // MULTI-SELECT MODE
    // =========================================================================
    fun toggleMultiSelectMode(force: Boolean? = null) {
        _state.update { s ->
            val next = force ?: !s.multiSelectMode
            s.copy(
                multiSelectMode = next,
                selectedIds = if (next) s.selectedIds else emptySet()
            )
        }
    }

    fun toggleSelectQuestion(id: Long) {
        _state.update { s ->
            val nextSet = if (s.selectedIds.contains(id)) s.selectedIds - id else s.selectedIds + id
            s.copy(multiSelectMode = true, selectedIds = nextSet)
        }
    }

    fun toggleSelectAllVisible() {
        _state.update { s ->
            val visibleIds = s.filteredQuestions.map { it.id }.toSet()
            val allSelected = visibleIds.isNotEmpty() && visibleIds.all { s.selectedIds.contains(it) }
            s.copy(selectedIds = if (allSelected) emptySet() else visibleIds)
        }
    }

    fun bulkToggleSolved() {
        val ids = _state.value.selectedIds
        if (ids.isEmpty()) return emitToast("Select at least 1 question first.", isWarn = true)
        val targets = _state.value.allQuestions.filter { ids.contains(it.id) }
        val markSolved = targets.any { !it.solved }
        val next = _state.value.allQuestions.map { q ->
            if (ids.contains(q.id)) q.copy(solved = markSolved) else q
        }
        applySortedQuestions(next)
        toggleMultiSelectMode(false)
        persistRoomAndScheduleSync(next)
        emitToast("Marked ${targets.size} questions as ${if (markSolved) "Solved ✓" else "Unsolved"}")
    }

    fun bulkApplyTag(tag: String) {
        val ids = _state.value.selectedIds
        if (ids.isEmpty()) return emitToast("Select at least 1 question first.", isWarn = true)
        val next = _state.value.allQuestions.map { q ->
            if (ids.contains(q.id)) q.copy(noteTag = tag) else q
        }
        applySortedQuestions(next)
        toggleMultiSelectMode(false)
        persistRoomAndScheduleSync(next)
        emitToast(if (tag.isNotBlank()) "Tagged ${ids.size} questions as \"$tag\"" else "Cleared tags on ${ids.size} questions")
    }

    fun bulkMoveToChapter(subject: String, chapter: String) {
        val ids = _state.value.selectedIds
        if (ids.isEmpty()) return emitToast("Select at least 1 question first.", isWarn = true)
        val next = _state.value.allQuestions.map { q ->
            if (ids.contains(q.id)) q.copy(subject = subject, chapter = chapter) else q
        }
        applySortedQuestions(next)
        toggleMultiSelectMode(false)
        persistRoomAndScheduleSync(next)
        emitToast("Moved ${ids.size} questions to $subject • $chapter")
    }

    fun bulkDeleteSelected() {
        val ids = _state.value.selectedIds
        if (ids.isEmpty()) return emitToast("Select at least 1 question first.", isWarn = true)
        val snapshot = _state.value.allQuestions
        val removedCount = snapshot.count { ids.contains(it.id) }
        val next = snapshot.filterNot { ids.contains(it.id) }
        applySortedQuestions(next)
        toggleMultiSelectMode(false)
        persistRoomAndScheduleSync(next, allowEmptyPush = next.isEmpty())
        _undoSnackbar.tryEmit(
            UndoSnackbarEvent(
                message = "Deleted $removedCount questions",
                onUndo = {
                    applySortedQuestions(snapshot)
                    persistRoomAndScheduleSync(snapshot)
                    emitToast("Restored $removedCount questions ✓")
                }
            )
        )
    }

    // =========================================================================
    // LIGHTBOX VIEWER & PER-QUESTION TIMER
    // =========================================================================
    fun openLightbox(questionId: Long) {
        val s = _state.value
        val ctxList = if (s.filteredQuestions.any { it.id == questionId }) s.filteredQuestions else s.allQuestions
        stopTimer()
        _state.update {
            it.copy(
                activeLightboxQuestionId = questionId,
                lightboxContextIds = ctxList.map { q -> q.id },
                timerPaused = true
            )
        }
    }

    fun pickRandomQuestion() {
        val pool = _state.value.filteredQuestions
        if (pool.isEmpty()) {
            emitToast("No questions in the current filter.", isWarn = true)
            return
        }
        openLightbox(pool.random().id)
    }

    fun setActiveLightboxQuestionId(questionId: Long) {
        if (_state.value.activeLightboxQuestionId == questionId) return
        stopTimer()
        _state.update { it.copy(activeLightboxQuestionId = questionId, timerPaused = true) }
    }

    fun closeLightbox() {
        stopTimer()
        _state.update { it.copy(activeLightboxQuestionId = null, timerPaused = true) }
        persistRoomAndScheduleSync(_state.value.allQuestions)
    }

    fun toggleLightboxSpoiler(questionId: Long, isHint: Boolean) {
        _state.update { s ->
            if (isHint) {
                val next = if (s.revealedHintIds.contains(questionId)) s.revealedHintIds - questionId else s.revealedHintIds + questionId
                s.copy(revealedHintIds = next)
            } else {
                val next = if (s.revealedAnswerIds.contains(questionId)) s.revealedAnswerIds - questionId else s.revealedAnswerIds + questionId
                s.copy(revealedAnswerIds = next)
            }
        }
    }

    fun toggleTimer() {
        val currentlyPaused = _state.value.timerPaused
        if (currentlyPaused) {
            _state.update { it.copy(timerPaused = false) }
            timerJob?.cancel()
            timerJob = viewModelScope.launch {
                while (true) {
                    delay(1000L)
                    val activeId = _state.value.activeLightboxQuestionId ?: break
                    if (_state.value.timerPaused) break
                    val next = _state.value.allQuestions.map { q ->
                        if (q.id == activeId) q.copy(timeSpent = q.timeSpent + 1L) else q
                    }
                    applySortedQuestions(next)
                }
            }
        } else {
            stopTimer()
        }
    }

    fun resetTimer(questionId: Long) {
        stopTimer()
        val next = _state.value.allQuestions.map { q ->
            if (q.id == questionId) q.copy(timeSpent = 0L) else q
        }
        applySortedQuestions(next)
    }

    private fun stopTimer() {
        timerJob?.cancel()
        timerJob = null
        _state.update { it.copy(timerPaused = true) }
    }

    fun onAppBackgrounded() {
        if (!_state.value.timerPaused && _state.value.activeLightboxQuestionId != null) {
            timerAutoPausedOnPause = true
            stopTimer()
        }
    }

    fun onAppResumed() {
        if (timerAutoPausedOnPause) {
            timerAutoPausedOnPause = false
            if (_state.value.activeLightboxQuestionId != null) {
                emitToast("Timer auto-paused while away — tap ▶ to resume")
            }
        }
    }

    fun solveSingleLightboxQuestion(q: QuestionRecord) {
        val prefs = _state.value.prefs
        if (prefs.geminiApiKey.isBlank()) {
            openSettingsDialog(showMissingApiAlert = true, initialPage = SettingsPage.KEYS)
            emitToast("Save your Gemini API Key first!", isWarn = true)
            return
        }
        viewModelScope.launch {
            _state.update { it.copy(isSolvingSinglePopup = true) }
            val qForApi = if (q.imageDataUrl.isNotBlank() && !q.imageDataUrl.startsWith("data:")) {
                q.copy(imageDataUrl = imageStore.toDataUrl(q.imageDataUrl))
            } else q
            val result = gistService.solveSingleQuestionWithGemini(
                apiKey = prefs.geminiApiKey,
                preferredModel = prefs.geminiModel,
                q = qForApi,
                currentRateLimit = _state.value.rateLimit
            )
            result.onSuccess { (ans, hint, newRl) ->
                prefsMgr.saveRateLimitJson(json.encodeToString(newRl))
                val next = _state.value.allQuestions.map { item ->
                    if (item.id == q.id) item.copy(answerKey = ans, hint = hint) else item
                }
                applySortedQuestions(next)
                _state.update {
                    it.copy(
                        isSolvingSinglePopup = false,
                        revealedHintIds = it.revealedHintIds + q.id,
                        revealedAnswerIds = it.revealedAnswerIds + q.id
                    )
                }
                persistRoomAndScheduleSync(next)
                emitToast("Generated Hint & Answer ($ans) ✓")
            }.onFailure { err ->
                _state.update { it.copy(isSolvingSinglePopup = false) }
                emitToast("Solver error: ${err.message}", isWarn = true)
            }
        }
    }

    // =========================================================================
    // INLINE EDIT QUESTION DIALOG
    // =========================================================================
    fun openQuickEdit(q: QuestionRecord) {
        _state.update { it.copy(quickEditQuestion = q) }
    }

    fun closeQuickEdit() {
        _state.update { it.copy(quickEditQuestion = null) }
    }

    fun saveQuickEdit(id: Long, qNum: String, section: String, answerKey: String, hint: String, mistakeNote: String) {
        val next = _state.value.allQuestions.map { q ->
            if (q.id != id) q else q.copy(
                questionNumber = qNum.trim().ifBlank { q.questionNumber },
                section = section.trim(),
                answerKey = answerKey.trim(),
                hint = hint.trim(),
                mistakeNote = mistakeNote.trim()
            )
        }
        _state.update { it.copy(quickEditQuestion = null) }
        applySortedQuestions(next)
        persistRoomAndScheduleSync(next)
        emitToast("Saved edits to Q.${qNum.ifBlank { "?" }}!")
    }

    // =========================================================================
    // PAPER MANAGER
    // =========================================================================
    fun openPaperManager() {
        _state.update { it.copy(showPaperManager = true) }
    }

    fun closePaperManager() {
        _state.update { it.copy(showPaperManager = false) }
    }

    fun renamePaper(oldName: String, newName: String) {
        val clean = newName.trim()
        if (clean.isBlank() || clean == oldName) return
        val next = _state.value.allQuestions.map { q ->
            if (q.paperName.ifBlank { "Default Paper" } == oldName) q.copy(paperName = clean) else q
        }
        if (_state.value.paperFilter == oldName) {
            _state.update { it.copy(paperFilter = clean) }
        }
        applySortedQuestions(next)
        persistRoomAndScheduleSync(next)
        emitToast("Renamed \"$oldName\" → \"$clean\"")
    }

    fun deletePaper(paperName: String) {
        val removed = _state.value.allQuestions.filter { it.paperName.ifBlank { "Default Paper" } == paperName }
        if (removed.isEmpty()) return
        val snapshot = _state.value.allQuestions
        val next = snapshot.filterNot { it.paperName.ifBlank { "Default Paper" } == paperName }
        if (_state.value.paperFilter == paperName) {
            _state.update { it.copy(paperFilter = "ALL") }
        }
        applySortedQuestions(next)
        persistRoomAndScheduleSync(next, allowEmptyPush = next.isEmpty())
        _undoSnackbar.tryEmit(
            UndoSnackbarEvent(
                message = "Deleted \"$paperName\" (${removed.size} questions)",
                onUndo = {
                    applySortedQuestions(snapshot)
                    persistRoomAndScheduleSync(snapshot)
                    emitToast("Restored \"$paperName\"!")
                }
            )
        )
    }

    // =========================================================================
    // SETTINGS & DYNAMIC THEME
    // =========================================================================
    fun openSettingsDialog(showMissingApiAlert: Boolean = false, initialPage: SettingsPage = SettingsPage.HOME) {
        _state.update {
            it.copy(
                showSettingsDialog = true,
                settingsPage = initialPage,
                showSettingsMissingApiAlert = showMissingApiAlert
            )
        }
    }

    fun navigateSettingsPage(page: SettingsPage) {
        _state.update { it.copy(settingsPage = page) }
    }

    fun closeSettingsDialog() {
        _state.update { it.copy(showSettingsDialog = false) }
    }

    fun toggleQuickThemeMode() {
        viewModelScope.launch {
            val nextDark = !_state.value.prefs.isDarkTheme
            prefsMgr.updateThemeMode(nextDark)
            emitToast("Switched to Material 3 Expressive ${if (nextDark) "Dark" else "Light"} Mode")
        }
    }

    fun setThemeMode(isDark: Boolean) {
        viewModelScope.launch {
            prefsMgr.updateThemeMode(isDark)
            emitToast("Switched to Material 3 Expressive ${if (isDark) "Dark" else "Light"} Mode")
        }
    }

    fun setSeedColor(hex: String) {
        viewModelScope.launch {
            prefsMgr.updateSeedColor(hex)
            emitToast("Applied Material 3 Expressive Theme (${hex.uppercase()})")
        }
    }

    fun toggleDarkPaperMode(enabled: Boolean? = null) {
        viewModelScope.launch {
            val next = enabled ?: !_state.value.prefs.darkPaperMode
            prefsMgr.updateDarkPaperMode(next)
            emitToast("Soft Dark Paper ${if (next) "ON" else "OFF"}")
        }
    }

    fun openCustomColorPicker() {
        _state.update { it.copy(showCustomColorPicker = true) }
    }

    fun closeCustomColorPicker() {
        _state.update { it.copy(showCustomColorPicker = false) }
    }

    fun saveSettings(
        geminiKey: String,
        geminiModel: String,
        githubPat: String,
        cloudAutoSync: Boolean,
        autoSolveHints: Boolean,
        padTop: Int,
        padBottom: Int,
        localAiUrl: String,
        closeAfter: Boolean = true
    ) {
        viewModelScope.launch {
            val hadNoToken = _state.value.prefs.githubPat.isBlank()
            prefsMgr.saveSettings(geminiKey, geminiModel, githubPat, cloudAutoSync, autoSolveHints, padTop, padBottom, localAiUrl)
            if (closeAfter) _state.update { it.copy(showSettingsDialog = false) }
            emitToast("Settings Saved!")
            if (githubPat.isNotBlank() && hadNoToken) {
                if (_state.value.allQuestions.isEmpty()) pullFromCloud(manualNotify = true)
                else if (cloudAutoSync) pushToCloud(manualNotify = false)
            }
        }
    }

    // =========================================================================
    // GITHUB GIST CLOUD SYNC + CONFLICT GUARD + JSON EXPORT/IMPORT
    // =========================================================================
    fun handleCloudBadgeClick() {
        if (_state.value.prefs.githubPat.isBlank()) {
            pullFromCloud(manualNotify = true)
        } else {
            pushToCloud(manualNotify = true)
        }
    }

    fun pullFromCloud(manualNotify: Boolean = true, silentBackground: Boolean = false) {
        viewModelScope.launch {
            val p = prefsMgr.current()
            _state.update { it.copy(prefs = p, isSyncingCloud = !silentBackground, cloudSyncError = null) }
            try {
                val res = gistService.pullFromCloud(
                    token = p.githubPat.ifBlank { null },
                    localLastUpdatedAt = p.lastKnownCloudUpdatedAt,
                    localLearningJson = p.learningMemoryJson,
                    silentBackgroundIfUnchanged = silentBackground,
                    hasLocalQuestions = _state.value.allQuestions.isNotEmpty()
                )
                prefsMgr.saveLearningMemoryJson(LocalChapterEngine.serializeMemory(res.mergedLearningMemory))
                res.manifest?.rateLimit?.let { prefsMgr.saveRateLimitJson(json.encodeToString(it)) }

                if (res.skippedDueToSameTimestamp) {
                    _state.update { it.copy(isSyncingCloud = false) }
                    return@launch
                }

                val fileBacked = saveQuestionsToRoomWithFiles(res.questions)
                val nowTime = SimpleDateFormat("HH:mm:ss", Locale.getDefault()).format(Date())
                prefsMgr.saveCloudSyncMeta(res.manifest?.updatedAt.orEmpty(), nowTime)
                applySortedQuestions(fileBacked, syncing = false)
                if (manualNotify) {
                    val memNote = if (res.learningCorrectionsCount > 0) " & ${res.learningCorrectionsCount} learned rules" else ""
                    emitToast("Pulled ${res.questions.size} questions$memNote from GitHub Cloud!")
                }
            } catch (e: Exception) {
                val msg = e.message ?: e.javaClass.simpleName
                _state.update { it.copy(isSyncingCloud = false, cloudSyncError = msg) }
                if (manualNotify || _state.value.allQuestions.isEmpty()) {
                    emitToast("Cloud Pull failed: $msg", isWarn = true)
                }
            }
        }
    }

    fun pushToCloud(manualNotify: Boolean = true, allowEmptyPush: Boolean = false, forceOverwrite: Boolean = false) {
        viewModelScope.launch {
            val p = prefsMgr.current()
            if (p.githubPat.isBlank()) {
                if (manualNotify) {
                    openSettingsDialog(initialPage = SettingsPage.KEYS)
                    emitToast("Paste your GitHub Personal Access Token (gist scope) first!", isWarn = true)
                }
                return@launch
            }
            val qs = _state.value.allQuestions
            if (qs.isEmpty() && !allowEmptyPush) {
                if (manualNotify) emitToast("Vault is empty — pulling from Cloud instead!")
                pullFromCloud(manualNotify = manualNotify)
                return@launch
            }

            _state.update { it.copy(isSyncingCloud = true, cloudSyncError = null) }
            val cloudQuestions = hydrateQuestionsForCloud(qs)
            when (val res = gistService.pushToCloud(
                token = p.githubPat,
                questions = cloudQuestions,
                rateLimit = _state.value.rateLimit,
                localLastUpdatedAt = p.lastKnownCloudUpdatedAt,
                localLearningJson = p.learningMemoryJson,
                forceOverwrite = forceOverwrite
            )) {
                is CloudPushResult.Success -> {
                    val nowTime = SimpleDateFormat("HH:mm:ss", Locale.getDefault()).format(Date())
                    prefsMgr.saveCloudSyncMeta(res.updatedAtIso, nowTime)
                    _state.update { it.copy(isSyncingCloud = false) }
                    if (manualNotify) emitToast("Synced ${res.syncedCount} questions to GitHub Cloud!")
                }
                is CloudPushResult.Conflict -> {
                    _state.update { it.copy(isSyncingCloud = false, conflictContext = res.context) }
                }
                is CloudPushResult.Failure -> {
                    _state.update { it.copy(isSyncingCloud = false, cloudSyncError = res.message) }
                    if (manualNotify) emitToast("Cloud Push failed: ${res.message}", isWarn = true)
                }
            }
        }
    }

    fun resolveCloudConflict(choice: String) {
        val ctx = _state.value.conflictContext ?: return
        _state.update { it.copy(conflictContext = null) }
        when (choice) {
            "OVERWRITE" -> pushToCloud(manualNotify = true, allowEmptyPush = true, forceOverwrite = true)
            "MERGE" -> {
                val byUid = linkedMapOf<String, QuestionRecord>()
                for (rq in ctx.remoteQuestions) {
                    val k = rq.uid.ifBlank { rq.id.toString() }
                    byUid[k] = rq
                }
                for (lq in _state.value.allQuestions) {
                    val k = lq.uid.ifBlank { lq.id.toString() }
                    val prev = byUid[k]
                    byUid[k] = if (prev == null) lq else lq.copy(
                        solved = prev.solved || lq.solved,
                        starred = prev.starred || lq.starred,
                        timeSpent = maxOf(prev.timeSpent, lq.timeSpent),
                        answerKey = if (lq.hasAnswerKey) lq.answerKey else prev.answerKey,
                        hint = lq.hint.ifBlank { prev.hint },
                        mistakeNote = lq.mistakeNote.ifBlank { prev.mistakeNote },
                        whiteboardData = lq.whiteboardData ?: prev.whiteboardData
                    )
                }
                val merged = byUid.values.toList()
                viewModelScope.launch {
                    val fileBacked = saveQuestionsToRoomWithFiles(merged)
                    applySortedQuestions(fileBacked)
                }
                emitToast("Smart-merged ${merged.size} questions — pushing to Cloud...")
                pushToCloud(manualNotify = true, forceOverwrite = true)
            }
        }
    }

    fun buildExportJsonString(selectedOnly: Boolean = false): String {
        val qs = if (selectedOnly && _state.value.selectedIds.isNotEmpty()) {
            _state.value.allQuestions.filter { _state.value.selectedIds.contains(it.id) }
        } else {
            _state.value.allQuestions
        }
        val memJson = _state.value.prefs.learningMemoryJson.takeIf { it.isNotBlank() }?.let {
            runCatching { json.parseToJsonElement(it) }.getOrNull()
        }
        val bundle = VaultExportBundle(
            exportedAt = java.time.Instant.now().toString(),
            count = qs.size,
            chapterLearningMemory = memJson,
            questions = qs
        )
        return Json { prettyPrint = true; encodeDefaults = true }.encodeToString(bundle)
    }

    fun importBackupJsonString(rawText: String) {
        viewModelScope.launch {
            runCatching {
                val bundle = json.decodeFromString<VaultExportBundle>(rawText)
                if (bundle.chapterLearningMemory != null) {
                    val remoteMem = runCatching {
                        json.decodeFromJsonElement(LearningMemoryPayload.serializer(), bundle.chapterLearningMemory)
                    }.getOrNull()
                    val merged = LocalChapterEngine.mergeLearningMemory(_state.value.prefs.learningMemoryJson, remoteMem)
                    prefsMgr.saveLearningMemoryJson(LocalChapterEngine.serializeMemory(merged.merged))
                }
                val imported = bundle.questions.map {
                    it.copy(id = generateUniqueId(), uid = it.uid.ifBlank { generateQuestionUid() })
                }
                val combined = _state.value.allQuestions + imported
                applySortedQuestions(combined)
                persistRoomAndScheduleSync(combined)
                emitToast("Imported ${imported.size} questions & syncing to Cloud!")
            }.onFailure {
                emitToast("Failed to import JSON: ${it.message}", isWarn = true)
            }
        }
    }

    // =========================================================================
    // PHASE 2 NAVIGATION HOOKS
    // =========================================================================
    fun navigatePhase2(dest: Phase2Destination) {
        _phase2Events.tryEmit(dest)
    }
}
