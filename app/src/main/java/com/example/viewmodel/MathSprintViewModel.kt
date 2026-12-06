package com.example.viewmodel

import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.audio.SoundEffectsEngine
import com.example.data.cloud.MathRepository
import com.example.model.AppSettings
import com.example.model.ChallengeRecord
import com.example.model.Difficulty
import com.example.model.GameMode
import com.example.model.MathProblem
import com.example.model.MathProblemGenerator
import com.example.model.QuestionResult
import com.example.model.StudentProfile
import com.example.model.SyncState
import com.example.model.TransferSummary
import com.example.model.WrongQuestion
import com.google.firebase.firestore.FirebaseFirestoreException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

enum class AppScreen {
    HOME,
    GAME,
    RESULT,
    STATS,
    WRONGBOOK,
    SYNC
}

enum class AnswerFeedback {
    NONE,
    CORRECT,
    WRONG,
    TIMEOUT
}

data class GameUiState(
    val mode: GameMode = GameMode.NORMAL,
    val difficulty: Difficulty = Difficulty.LOW,
    val queue: List<MathProblem> = emptyList(),
    val currentIndex: Int = 0,
    val inputStr: String = "",
    val correctCount: Int = 0,
    val wrongCount: Int = 0,
    val combo: Int = 0,
    val maxCombo: Int = 0,
    val remainingMs: Long = Difficulty.LOW.timeLimitMs,
    val totalTimeMs: Long = Difficulty.LOW.timeLimitMs,
    val isLocked: Boolean = false,
    val isPaused: Boolean = false,
    val feedback: AnswerFeedback = AnswerFeedback.NONE,
    val graduatedLastItem: Boolean = false,
    val questionResults: List<QuestionResult> = emptyList(),
    val graduatedCount: Int = 0,
    val isNewBestScore: Boolean = false
) {
    val currentProblem: MathProblem?
        get() = queue.getOrNull(currentIndex)

    val totalQuestions: Int
        get() = queue.size.coerceAtLeast(1)

    val progressFraction: Float
        get() = (currentIndex.toFloat() / totalQuestions.toFloat()).coerceIn(0f, 1f)

    val timerFraction: Float
        get() = if (totalTimeMs > 0L) (remainingMs.toFloat() / totalTimeMs.toFloat()).coerceIn(0f, 1f) else 0f

    val finalScore: Int
        get() = ((correctCount.toDouble() / totalQuestions.toDouble()) * 100.0).toInt().coerceIn(0, 100)

    val avgResponseMs: Long
        get() = if (questionResults.isEmpty()) 0L else questionResults.map { it.timeSpentMs }.average().toLong()
}

data class TransferUiState(
    val textContent: String = "",
    val lastSummary: TransferSummary? = null,
    val statusMessage: String? = null,
    val isError: Boolean = false
)

@OptIn(ExperimentalCoroutinesApi::class)
class MathSprintViewModel(
    private val repository: MathRepository,
    private val currentUserId: String,
    val isSignedIn: Boolean,
    private val userDisplayName: String?,
    val userEmail: String?
) : ViewModel() {

    private val soundEngine = SoundEffectsEngine()

    private val _currentScreen = MutableStateFlow(AppScreen.HOME)
    val currentScreen: StateFlow<AppScreen> = _currentScreen.asStateFlow()

    private val _selectedDifficulty = MutableStateFlow(Difficulty.LOW)
    val selectedDifficulty: StateFlow<Difficulty> = _selectedDifficulty.asStateFlow()

    private val _gameState = MutableStateFlow(GameUiState())
    val gameState: StateFlow<GameUiState> = _gameState.asStateFlow()

    private val _syncState = MutableStateFlow<SyncState>(SyncState.Idle)
    val syncState: StateFlow<SyncState> = _syncState.asStateFlow()

    private val _transferState = MutableStateFlow(TransferUiState())
    val transferState: StateFlow<TransferUiState> = _transferState.asStateFlow()

    private val _toastMessage = MutableStateFlow<String?>(null)
    val toastMessage: StateFlow<String?> = _toastMessage.asStateFlow()

    val settings: StateFlow<AppSettings> = repository.observeSettings(currentUserId)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), AppSettings())

    val students: StateFlow<List<StudentProfile>> = repository.observeLocalStudents(currentUserId)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), emptyList())

    val activeStudent: StateFlow<StudentProfile?> = combine(students, settings) { list, prefs ->
        list.firstOrNull { it.id == prefs.activeStudentId } ?: list.firstOrNull()
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), null)

    val activeRecords: StateFlow<List<ChallengeRecord>> = activeStudent
        .flatMapLatest { stu ->
            if (stu == null) flowOf(emptyList())
            else repository.observeLocalRecords(currentUserId, stu.id)
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), emptyList())

    val allRecords: StateFlow<List<ChallengeRecord>> = repository.observeLocalAllRecords(currentUserId)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), emptyList())

    val activeWrongItems: StateFlow<List<WrongQuestion>> = activeStudent
        .flatMapLatest { stu ->
            if (stu == null) flowOf(emptyList())
            else repository.observeLocalWrongItems(currentUserId, stu.id)
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), emptyList())

    private var timerJob: Job? = null
    private var advanceJob: Job? = null
    private var questionStartedAtMs: Long = 0L

    init {
        viewModelScope.launch {
            settings.collect { soundEngine.enabled = it.soundEnabled }
        }
        viewModelScope.launch {
            if (isSignedIn) {
                repository.migrateGuestDataToUser(currentUserId)
            }
            repository.ensureDefaultStudent(currentUserId, userDisplayName)
            if (isSignedIn) {
                triggerCloudSync(silent = true)
            }
        }
        if (isSignedIn) {
            startCloudObservers()
        }
    }

    private fun startCloudObservers() {
        viewModelScope.launch {
            repository.observeCloudStudents(currentUserId)
                .catch { error ->
                    val fsErr = generateSequence(error) { it.cause }
                        .filterIsInstance<FirebaseFirestoreException>()
                        .firstOrNull()
                    if (fsErr == null && error is CancellationException) throw error
                    Log.w(TAG, "Cloud students observer error", fsErr ?: error)
                }
                .collect { remoteStudents ->
                    repository.mergeCloudStudentsToLocal(currentUserId, remoteStudents)
                }
        }
        viewModelScope.launch {
            repository.observeCloudRecords(currentUserId)
                .catch { error ->
                    val fsErr = generateSequence(error) { it.cause }
                        .filterIsInstance<FirebaseFirestoreException>()
                        .firstOrNull()
                    if (fsErr == null && error is CancellationException) throw error
                    Log.w(TAG, "Cloud records observer error", fsErr ?: error)
                }
                .collect { remoteRecords ->
                    repository.mergeCloudRecordsToLocal(currentUserId, remoteRecords)
                }
        }
        viewModelScope.launch {
            repository.observeCloudWrongItems(currentUserId)
                .catch { error ->
                    val fsErr = generateSequence(error) { it.cause }
                        .filterIsInstance<FirebaseFirestoreException>()
                        .firstOrNull()
                    if (fsErr == null && error is CancellationException) throw error
                    Log.w(TAG, "Cloud wrongItems observer error", fsErr ?: error)
                }
                .collect { remoteWrongs ->
                    repository.mergeCloudWrongItemsToLocal(currentUserId, remoteWrongs)
                }
        }
    }

    // ==================== NAVIGATION ====================

    fun navigateTo(screen: AppScreen) {
        if (_currentScreen.value == AppScreen.GAME && screen != AppScreen.GAME && screen != AppScreen.RESULT) {
            cancelTimers()
        }
        _currentScreen.value = screen
    }

    fun selectDifficulty(difficulty: Difficulty) {
        soundEngine.playKeyTap()
        _selectedDifficulty.value = difficulty
    }

    fun clearToast() {
        _toastMessage.value = null
    }

    private fun showToast(msg: String) {
        _toastMessage.value = msg
    }

    // ==================== SETTINGS ====================

    fun toggleSound(enabled: Boolean) {
        viewModelScope.launch { repository.setSoundEnabled(enabled) }
    }

    fun toggleAutoSubmit(enabled: Boolean) {
        viewModelScope.launch { repository.setAutoSubmitEnabled(enabled) }
    }

    fun toggleStrictCarryBorrow(strict: Boolean) {
        viewModelScope.launch { repository.setStrictCarryBorrowOnly(strict) }
    }

    fun updateQuestionCount(count: Int) {
        viewModelScope.launch { repository.setQuestionCount(count) }
    }

    // ==================== STUDENT ROSTER ====================

    fun selectStudent(studentId: String) {
        soundEngine.playKeyTap()
        viewModelScope.launch {
            repository.setActiveStudent(currentUserId, studentId)
            val stu = students.value.firstOrNull { it.id == studentId }
            if (stu != null) showToast("已切换学员：${stu.name}")
        }
    }

    fun addStudent(name: String, grade: String, avatarIndex: Long) {
        viewModelScope.launch {
            val res = repository.addStudent(currentUserId, name, grade, avatarIndex)
            res.onSuccess {
                val msg = if (isSignedIn) "已添加学员「${it.name}」并关联至云端名单" else "已添加本地学员「${it.name}」"
                showToast(msg)
            }.onFailure { showToast(it.localizedMessage ?: "添加学员失败") }
        }
    }

    fun updateStudent(studentId: String, name: String, grade: String, avatarIndex: Long) {
        viewModelScope.launch {
            val res = repository.updateStudentInfo(currentUserId, studentId, name, grade, avatarIndex)
            res.onSuccess { showToast("已更新学员资料") }
                .onFailure { showToast(it.localizedMessage ?: "更新失败") }
        }
    }

    fun deleteStudent(studentId: String) {
        viewModelScope.launch {
            val res = repository.deleteStudent(currentUserId, studentId)
            res.onSuccess { showToast("已删除该学员及其记录") }
                .onFailure { showToast(it.localizedMessage ?: "无法删除学员") }
        }
    }

    // ==================== CLOUD SYNC & LOCAL DATA TRANSFER ====================

    fun triggerCloudSync(silent: Boolean = false) {
        if (!isSignedIn) {
            if (!silent) {
                showToast("当前为本地离线模式，登录 Google 账号即可开启云端同步")
                _currentScreen.value = AppScreen.SYNC
            }
            return
        }
        if (_syncState.value is SyncState.Syncing) return
        viewModelScope.launch {
            _syncState.value = SyncState.Syncing
            val res = repository.syncWithCloud(currentUserId)
            res.onSuccess { summaryMsg ->
                _syncState.value = SyncState.Success(summaryMsg, System.currentTimeMillis())
                if (!silent) showToast(summaryMsg)
            }.onFailure { err ->
                val msg = err.localizedMessage ?: "云端同步失败，请检查网络连接"
                _syncState.value = SyncState.Error(msg)
                if (!silent) showToast(msg)
            }
        }
    }

    fun updateTransferText(text: String) {
        _transferState.update { it.copy(textContent = text, statusMessage = null, isError = false) }
    }

    fun generateLocalExportCode(onReadyToCopy: (String) -> Unit) {
        viewModelScope.launch {
            val (code, summary) = repository.exportTransferCode(currentUserId)
            _transferState.value = TransferUiState(
                textContent = code,
                lastSummary = summary,
                statusMessage = "已生成数据码：${summary.studentCount} 位学员 · ${summary.recordCount} 条记录 · ${summary.wrongItemCount} 道错题",
                isError = false
            )
            onReadyToCopy(code)
            showToast("数据已生成并复制到剪贴板，可在另一台设备粘贴导入")
        }
    }

    fun importFromTransferBox() {
        val raw = _transferState.value.textContent
        viewModelScope.launch {
            val res = repository.importTransferCode(currentUserId, raw)
            res.onSuccess { summary ->
                val msg = "导入并关联成功：${summary.studentCount} 位学员 · ${summary.recordCount} 条记录 · ${summary.wrongItemCount} 道错题"
                _transferState.value = TransferUiState(
                    textContent = "",
                    lastSummary = summary,
                    statusMessage = msg,
                    isError = false
                )
                showToast(msg)
            }.onFailure { err ->
                val msg = err.localizedMessage ?: "导入失败，请检查粘贴的内容"
                _transferState.update { it.copy(statusMessage = msg, isError = true) }
                showToast(msg)
            }
        }
    }

    // ==================== GAME ENGINE (BUG-FREE COROUTINE LIFECYCLE) ====================

    fun startNormalChallenge() {
        soundEngine.playKeyTap()
        val cfg = settings.value
        val diff = _selectedDifficulty.value
        val deck = MathProblemGenerator.generateDeck(
            count = cfg.questionCount,
            strictCarryBorrowOnly = cfg.strictCarryBorrowOnly
        )
        beginSession(GameMode.NORMAL, diff, deck)
    }

    fun startWrongBookPractice(items: List<WrongQuestion>, difficulty: Difficulty) {
        if (items.isEmpty()) {
            showToast("请先选择需要复习的错题")
            return
        }
        soundEngine.playKeyTap()
        val deck = items.map { it.toMathProblem() }.shuffled()
        beginSession(GameMode.WRONGBOOK, difficulty, deck)
    }

    fun restartCurrentSession() {
        val prev = _gameState.value
        if (prev.mode == GameMode.NORMAL) {
            startNormalChallenge()
        } else {
            val remainingProblems = activeWrongItems.value
                .filter { w -> prev.queue.any { it.problemKey == w.problemKey } }
                .ifEmpty { activeWrongItems.value }
            if (remainingProblems.isEmpty()) {
                showToast("错题已全部掌握！")
                navigateTo(AppScreen.WRONGBOOK)
            } else {
                startWrongBookPractice(remainingProblems, prev.difficulty)
            }
        }
    }

    /**
     * Immediately drills only the missed/timed-out questions from the session just finished.
     */
    fun practiceSessionMistakes() {
        val prev = _gameState.value
        val missed = prev.questionResults
            .filter { !it.isCorrect }
            .map { it.problem }
            .distinctBy { it.problemKey }
        if (missed.isEmpty()) {
            showToast("本场全对，没有错题需要重练！")
            return
        }
        soundEngine.playKeyTap()
        beginSession(GameMode.WRONGBOOK, prev.difficulty, missed.shuffled())
    }

    private fun beginSession(mode: GameMode, difficulty: Difficulty, deck: List<MathProblem>) {
        cancelTimers()
        _gameState.value = GameUiState(
            mode = mode,
            difficulty = difficulty,
            queue = deck,
            currentIndex = 0,
            inputStr = "",
            correctCount = 0,
            wrongCount = 0,
            combo = 0,
            maxCombo = 0,
            remainingMs = difficulty.timeLimitMs,
            totalTimeMs = difficulty.timeLimitMs,
            isLocked = false,
            isPaused = false,
            feedback = AnswerFeedback.NONE,
            graduatedLastItem = false,
            questionResults = emptyList(),
            graduatedCount = 0
        )
        _currentScreen.value = AppScreen.GAME
        startQuestionTimer()
    }

    fun onKeypadDigit(digit: String) {
        val state = _gameState.value
        if (state.isLocked || state.isPaused || state.currentProblem == null) return
        if (state.inputStr.length >= 2) return
        soundEngine.playKeyTap()
        val nextInput = state.inputStr + digit
        _gameState.update { it.copy(inputStr = nextInput) }

        // Optional instant auto-submit when typed length matches expected answer digits
        val expectedDigits = state.currentProblem!!.answer.toString().length
        if (settings.value.autoSubmitEnabled && nextInput.length == expectedDigits) {
            submitCurrentAnswer()
        }
    }

    fun onKeypadDelete() {
        val state = _gameState.value
        if (state.isLocked || state.isPaused || state.inputStr.isEmpty()) return
        soundEngine.playKeyTap()
        _gameState.update { it.copy(inputStr = it.inputStr.dropLast(1)) }
    }

    fun submitCurrentAnswer() {
        val state = _gameState.value
        val problem = state.currentProblem ?: return
        if (state.isLocked || state.isPaused || state.inputStr.isEmpty()) return

        cancelTimers()
        val parsed = state.inputStr.toIntOrNull()
        val isCorrect = parsed == problem.answer
        val spentMs = (System.currentTimeMillis() - questionStartedAtMs).coerceIn(50L, state.totalTimeMs)
        val result = QuestionResult(problem, parsed, isCorrect, spentMs)

        val nextCombo = if (isCorrect) state.combo + 1 else 0
        val nextMaxCombo = maxOf(state.maxCombo, nextCombo)

        _gameState.update {
            it.copy(
                isLocked = true,
                correctCount = if (isCorrect) it.correctCount + 1 else it.correctCount,
                wrongCount = if (isCorrect) it.wrongCount else it.wrongCount + 1,
                combo = nextCombo,
                maxCombo = nextMaxCombo,
                feedback = if (isCorrect) AnswerFeedback.CORRECT else AnswerFeedback.WRONG,
                graduatedLastItem = false,
                questionResults = it.questionResults + result
            )
        }

        val studentId = activeStudent.value?.id ?: "stu_default"
        if (isCorrect) {
            soundEngine.playCorrect(nextCombo)
            if (state.mode == GameMode.WRONGBOOK) {
                viewModelScope.launch {
                    val graduated = repository.recordCorrectInReview(currentUserId, studentId, problem)
                        .getOrDefault(false)
                    if (graduated) {
                        _gameState.update {
                            it.copy(graduatedLastItem = true, graduatedCount = it.graduatedCount + 1)
                        }
                    }
                }
            }
        } else {
            soundEngine.playWrong()
            viewModelScope.launch {
                repository.recordWrongAnswer(currentUserId, studentId, problem)
            }
        }

        // Shorter celebratory delay for correct; longer educational delay for wrong so kids see answer
        scheduleAdvance(delayMs = if (isCorrect) 480L else 1050L)
    }

    private fun handleTimeout() {
        val state = _gameState.value
        val problem = state.currentProblem ?: return
        if (state.isLocked || state.isPaused) return

        cancelTimers()
        val result = QuestionResult(problem, null, false, state.totalTimeMs)
        _gameState.update {
            it.copy(
                isLocked = true,
                remainingMs = 0L,
                wrongCount = it.wrongCount + 1,
                combo = 0,
                feedback = AnswerFeedback.TIMEOUT,
                graduatedLastItem = false,
                questionResults = it.questionResults + result
            )
        }
        soundEngine.playWrong()
        val studentId = activeStudent.value?.id ?: "stu_default"
        viewModelScope.launch {
            repository.recordWrongAnswer(currentUserId, studentId, problem)
        }
        scheduleAdvance(delayMs = 1100L)
    }

    fun togglePause() {
        val state = _gameState.value
        if (state.isLocked) return
        if (state.isPaused) {
            _gameState.update { it.copy(isPaused = false) }
            startQuestionTimer(resumeFromMs = state.remainingMs)
        } else {
            cancelTimers()
            _gameState.update { it.copy(isPaused = true) }
        }
    }

    fun pauseIfRunning() {
        val state = _gameState.value
        if (_currentScreen.value == AppScreen.GAME && !state.isPaused && !state.isLocked) {
            cancelTimers()
            _gameState.update { it.copy(isPaused = true) }
        }
    }

    fun abandonGame() {
        cancelTimers()
        _currentScreen.value = AppScreen.HOME
    }

    private fun startQuestionTimer(resumeFromMs: Long? = null) {
        timerJob?.cancel()
        val state = _gameState.value
        val total = state.difficulty.timeLimitMs
        val initialRemaining = resumeFromMs ?: total
        questionStartedAtMs = System.currentTimeMillis() - (total - initialRemaining)

        timerJob = viewModelScope.launch {
            val startWall = System.currentTimeMillis()
            while (true) {
                val elapsed = System.currentTimeMillis() - startWall
                val left = (initialRemaining - elapsed).coerceAtLeast(0L)
                _gameState.update { it.copy(remainingMs = left) }
                if (left <= 0L) {
                    handleTimeout()
                    break
                }
                delay(40L)
            }
        }
    }

    private fun scheduleAdvance(delayMs: Long) {
        advanceJob?.cancel()
        advanceJob = viewModelScope.launch {
            delay(delayMs)
            val state = _gameState.value
            val nextIdx = state.currentIndex + 1
            if (nextIdx >= state.queue.size) {
                finishSession()
            } else {
                _gameState.update {
                    it.copy(
                        currentIndex = nextIdx,
                        inputStr = "",
                        isLocked = false,
                        feedback = AnswerFeedback.NONE,
                        graduatedLastItem = false,
                        remainingMs = it.difficulty.timeLimitMs,
                        totalTimeMs = it.difficulty.timeLimitMs
                    )
                }
                startQuestionTimer()
            }
        }
    }

    private fun finishSession() {
        cancelTimers()
        soundEngine.playFinish()
        val state = _gameState.value
        val studentId = activeStudent.value?.id ?: "stu_default"
        val prevBest = activeRecords.value.maxOfOrNull { it.score } ?: -1L
        val beatRecord = state.mode == GameMode.NORMAL && state.finalScore > 0 && state.finalScore.toLong() > prevBest

        if (beatRecord) {
            _gameState.update { it.copy(isNewBestScore = true) }
        }

        if (state.mode == GameMode.NORMAL) {
            viewModelScope.launch {
                repository.saveCompletedChallenge(
                    uid = currentUserId,
                    studentId = studentId,
                    difficulty = state.difficulty,
                    mode = state.mode,
                    correctCount = state.correctCount,
                    wrongCount = state.wrongCount,
                    totalQuestions = state.totalQuestions,
                    maxCombo = state.maxCombo,
                    avgTimeMs = state.avgResponseMs
                )
            }
        }
        _currentScreen.value = AppScreen.RESULT
    }

    private fun cancelTimers() {
        timerJob?.cancel()
        timerJob = null
        advanceJob?.cancel()
        advanceJob = null
    }

    // ==================== STATS & WRONGBOOK ACTIONS ====================

    fun clearActiveStudentRecords() {
        val studentId = activeStudent.value?.id ?: return
        viewModelScope.launch {
            repository.clearRecordsForStudent(currentUserId, studentId)
            showToast("已清除当前学员的历史成绩")
        }
    }

    fun deleteWrongItems(ids: List<String>) {
        if (ids.isEmpty()) return
        viewModelScope.launch {
            repository.deleteWrongItems(currentUserId, ids)
            showToast("已删除 ${ids.size} 道错题")
        }
    }

    fun clearActiveWrongBook() {
        val studentId = activeStudent.value?.id ?: return
        viewModelScope.launch {
            repository.clearWrongBookForStudent(currentUserId, studentId)
            showToast("已清空当前学员错题本")
        }
    }

    override fun onCleared() {
        super.onCleared()
        cancelTimers()
        soundEngine.release()
    }

    companion object {
        private const val TAG = "MathSprintVM"
    }
}
