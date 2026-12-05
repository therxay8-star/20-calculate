package com.example.data.local

import android.content.Context
import com.example.model.AccountSession
import com.example.model.AppSettings
import com.example.model.ChallengeRecord
import com.example.model.DataTransferCodec
import com.example.model.Difficulty
import com.example.model.GameMode
import com.example.model.MASTER_THRESHOLD
import com.example.model.MathProblem
import com.example.model.StudentProfile
import com.example.model.TransferSummary
import com.example.model.WrongQuestion
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.UUID

class MathLocalRepository(
    private val dao: MathDao,
    private val settingsStore: SettingsStore
) {
    constructor(context: Context) : this(
        dao = MathDatabase.getInstance(context.applicationContext).mathDao(),
        settingsStore = SettingsStore(context.applicationContext)
    )

    companion object {
        private val EMAIL_REGEX = Regex("^[A-Za-z0-9+_.-]+@[A-Za-z0-9.-]+\\.[A-Za-z]{2,}$")
    }

    // ==================== EMAIL + PASSWORD ACCOUNT AUTH ====================

    @OptIn(ExperimentalCoroutinesApi::class)
    fun observeCurrentSession(): Flow<AccountSession?> =
        settingsStore.observeSignedInAccountId().flatMapLatest { accountId ->
            if (accountId == null) {
                flowOf(null)
            } else {
                dao.observeAccounts().map { accounts ->
                    accounts.firstOrNull { it.accountId == accountId }?.toSession()
                }
            }
        }

    fun observeSavedAccounts(): Flow<List<AccountSession>> =
        dao.observeAccounts().map { list -> list.map { it.toSession() } }

    /**
     * Signs in if the email already exists on this device, or automatically creates a new
     * password-protected account on first use (with salted PBKDF2 hashing).
     */
    suspend fun signInOrCreateAccount(
        rawEmail: String,
        rawPassword: String,
        requireRegisterOnly: Boolean = false
    ): Result<Pair<AccountSession, Boolean>> = withContext(Dispatchers.IO) {
        val email = rawEmail.trim().lowercase(Locale.US)
        if (!EMAIL_REGEX.matches(email)) {
            return@withContext Result.failure(IllegalArgumentException("请输入有效的邮箱地址（例如 student@example.com）"))
        }
        if (rawPassword.length < 6) {
            return@withContext Result.failure(IllegalArgumentException("密码长度至少为 6 位"))
        }
        if (rawPassword.length > 64) {
            return@withContext Result.failure(IllegalArgumentException("密码长度不能超过 64 位"))
        }

        val existing = dao.getAccountByEmail(email)
        val passwordChars = rawPassword.toCharArray()
        try {
            if (existing != null) {
                if (requireRegisterOnly) {
                    return@withContext Result.failure(IllegalArgumentException("该邮箱已在本设备注册，请直接登录"))
                }
                val valid = PasswordHasher.verifyPassword(
                    password = passwordChars,
                    saltBase64 = existing.passwordSaltBase64,
                    expectedHashBase64 = existing.passwordHashBase64
                )
                if (!valid) {
                    return@withContext Result.failure(IllegalArgumentException("密码不正确，请检查后重试"))
                }
                settingsStore.setSignedInAccountId(existing.accountId)
                Result.success(existing.toSession() to false)
            } else {
                val accountId = PasswordHasher.deriveAccountId(email)
                val hashed = PasswordHasher.hashPassword(passwordChars)
                val displayName = email.substringBefore("@").take(24).ifBlank { "学员账号" }
                val entity = LocalAccountEntity(
                    accountId = accountId,
                    emailNormalized = email,
                    displayName = displayName,
                    passwordSaltBase64 = hashed.saltBase64,
                    passwordHashBase64 = hashed.hashBase64,
                    createdAtMs = System.currentTimeMillis()
                )
                dao.insertAccount(entity)
                ensureDefaultStudent(accountId, displayName)
                settingsStore.setSignedInAccountId(accountId)
                Result.success(entity.toSession() to true)
            }
        } finally {
            passwordChars.fill('\u0000')
        }
    }

    suspend fun signOut() {
        settingsStore.setSignedInAccountId(null)
    }

    // ==================== OBSERVERS & SETTINGS ====================

    fun observeStudents(accountId: String): Flow<List<StudentProfile>> =
        dao.observeStudents(accountId).map { list -> list.map { it.toDomain() } }

    fun observeRecords(accountId: String, studentId: String): Flow<List<ChallengeRecord>> =
        dao.observeRecordsForStudent(accountId, studentId).map { list -> list.map { it.toDomain() } }

    fun observeWrongItems(accountId: String, studentId: String): Flow<List<WrongQuestion>> =
        dao.observeWrongItemsForStudent(accountId, studentId).map { list -> list.map { it.toDomain() } }

    fun observeSettings(accountId: String): Flow<AppSettings> = settingsStore.observeSettings(accountId)

    suspend fun setActiveStudent(accountId: String, studentId: String) =
        settingsStore.setActiveStudent(accountId, studentId)

    suspend fun setSoundEnabled(enabled: Boolean) = settingsStore.setSoundEnabled(enabled)
    suspend fun setAutoSubmitEnabled(enabled: Boolean) = settingsStore.setAutoSubmitEnabled(enabled)
    suspend fun setStrictCarryBorrowOnly(strict: Boolean) = settingsStore.setStrictCarryBorrowOnly(strict)
    suspend fun setQuestionCount(count: Int) = settingsStore.setQuestionCount(count)

    // ==================== FIXED STUDENT ROSTER ====================

    suspend fun ensureDefaultStudent(accountId: String, defaultDisplayName: String?): StudentProfile {
        val existing = dao.getStudentsOnce(accountId)
        if (existing.isNotEmpty()) {
            return existing.first().toDomain()
        }
        val cleanName = defaultDisplayName?.trim()?.take(24).takeIf { !it.isNullOrBlank() } ?: "默认学员"
        val studentId = "stu_default"
        val entity = StudentEntity(
            id = studentId,
            ownerUid = accountId,
            name = cleanName,
            grade = "默认档案",
            avatarIndex = 0L,
            totalGames = 0L,
            bestScore = 0L,
            updatedAtMs = System.currentTimeMillis()
        )
        dao.upsertStudent(entity)
        settingsStore.setActiveStudent(accountId, studentId)
        return entity.toDomain()
    }

    suspend fun addStudent(
        accountId: String,
        name: String,
        grade: String,
        avatarIndex: Long
    ): Result<StudentProfile> {
        val trimmedName = name.trim().take(30)
        if (trimmedName.isEmpty()) return Result.failure(IllegalArgumentException("请输入学员姓名"))
        val studentId = "stu_${UUID.randomUUID().toString().replace("-", "").take(12)}"
        val entity = StudentEntity(
            id = studentId,
            ownerUid = accountId,
            name = trimmedName,
            grade = grade.trim().take(20),
            avatarIndex = avatarIndex.coerceIn(0L, 7L),
            totalGames = 0L,
            bestScore = 0L,
            updatedAtMs = System.currentTimeMillis()
        )
        dao.upsertStudent(entity)
        settingsStore.setActiveStudent(accountId, studentId)
        return Result.success(entity.toDomain())
    }

    suspend fun updateStudentInfo(
        accountId: String,
        studentId: String,
        name: String,
        grade: String,
        avatarIndex: Long
    ): Result<Unit> {
        val trimmedName = name.trim().take(30)
        if (trimmedName.isEmpty()) return Result.failure(IllegalArgumentException("学员姓名不能为空"))
        val existing = dao.getStudentById(accountId, studentId)
            ?: return Result.failure(IllegalArgumentException("未找到该学员"))
        dao.upsertStudent(
            existing.copy(
                name = trimmedName,
                grade = grade.trim().take(20),
                avatarIndex = avatarIndex.coerceIn(0L, 7L),
                updatedAtMs = System.currentTimeMillis()
            )
        )
        return Result.success(Unit)
    }

    suspend fun deleteStudent(accountId: String, studentId: String): Result<Unit> {
        val all = dao.getStudentsOnce(accountId)
        if (all.size <= 1) return Result.failure(IllegalArgumentException("至少需要保留一名学员档案"))
        dao.clearRecordsForStudent(accountId, studentId)
        dao.clearWrongItemsForStudent(accountId, studentId)
        dao.deleteStudent(accountId, studentId)
        val remaining = dao.getStudentsOnce(accountId)
        if (remaining.isNotEmpty()) {
            settingsStore.setActiveStudent(accountId, remaining.first().id)
        }
        return Result.success(Unit)
    }

    // ==================== RECORDS & WRONGBOOK ====================

    suspend fun saveCompletedChallenge(
        accountId: String,
        studentId: String,
        difficulty: Difficulty,
        mode: GameMode,
        correctCount: Int,
        wrongCount: Int,
        totalQuestions: Int,
        maxCombo: Int,
        avgTimeMs: Long
    ): ChallengeRecord {
        val safeTotal = totalQuestions.coerceIn(1, 200)
        val safeCorrect = correctCount.coerceIn(0, safeTotal)
        val safeWrong = wrongCount.coerceIn(0, safeTotal)
        val score = ((safeCorrect.toDouble() / safeTotal.toDouble()) * 100.0).toInt().coerceIn(0, 100)
        val nowMs = System.currentTimeMillis()
        val dateLabel = SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Date(nowMs))
        val recId = "rec_${nowMs}_${UUID.randomUUID().toString().take(6)}"

        val entity = RecordEntity(
            id = recId,
            ownerUid = accountId,
            studentId = studentId,
            difficulty = difficulty.id,
            mode = mode.id,
            score = score.toLong(),
            correctCount = safeCorrect.toLong(),
            wrongCount = safeWrong.toLong(),
            totalQuestions = safeTotal.toLong(),
            accuracy = score.toLong(),
            maxCombo = maxCombo.coerceIn(0, 200).toLong(),
            avgTimeMs = avgTimeMs.coerceIn(0L, 60000L),
            playedAtMs = nowMs,
            dateLabel = dateLabel
        )
        dao.upsertRecord(entity)

        val student = dao.getStudentById(accountId, studentId)
        if (student != null) {
            dao.upsertStudent(
                student.copy(
                    totalGames = (student.totalGames + 1L).coerceAtMost(100000L),
                    bestScore = maxOf(student.bestScore, score.toLong()),
                    updatedAtMs = nowMs
                )
            )
        }
        return entity.toDomain()
    }

    suspend fun recordWrongAnswer(accountId: String, studentId: String, problem: MathProblem) {
        val itemId = problem.docIdForStudent(studentId)
        val nowMs = System.currentTimeMillis()
        val existing = dao.getWrongItemById(accountId, itemId)
        val entity = if (existing != null) {
            existing.copy(
                wrongCount = (existing.wrongCount + 1L).coerceAtMost(9999L),
                correctStreak = 0L,
                lastWrongTs = nowMs
            )
        } else {
            WrongItemEntity(
                id = itemId,
                ownerUid = accountId,
                studentId = studentId,
                problemKey = problem.problemKey,
                a = problem.a.toLong(),
                b = problem.b.toLong(),
                opSym = problem.opSym,
                answer = problem.answer.toLong(),
                wrongCount = 1L,
                correctStreak = 0L,
                lastWrongTs = nowMs
            )
        }
        dao.upsertWrongItem(entity)
    }

    suspend fun recordCorrectInReview(accountId: String, studentId: String, problem: MathProblem): Boolean {
        val itemId = problem.docIdForStudent(studentId)
        val existing = dao.getWrongItemById(accountId, itemId) ?: return false
        val nextStreak = (existing.correctStreak + 1L).coerceAtMost(10L)
        return if (nextStreak >= MASTER_THRESHOLD) {
            dao.deleteWrongItem(accountId, itemId)
            true
        } else {
            dao.upsertWrongItem(existing.copy(correctStreak = nextStreak))
            false
        }
    }

    suspend fun deleteWrongItems(accountId: String, itemIds: List<String>) {
        if (itemIds.isNotEmpty()) dao.deleteWrongItemsByIds(accountId, itemIds)
    }

    suspend fun clearWrongBookForStudent(accountId: String, studentId: String) {
        dao.clearWrongItemsForStudent(accountId, studentId)
    }

    suspend fun clearRecordsForStudent(accountId: String, studentId: String) {
        dao.clearRecordsForStudent(accountId, studentId)
        val student = dao.getStudentById(accountId, studentId)
        if (student != null) {
            dao.upsertStudent(student.copy(totalGames = 0L, bestScore = 0L, updatedAtMs = System.currentTimeMillis()))
        }
    }

    // ==================== CROSS-DEVICE COPY/PASTE TRANSFER ENGINE ====================

    suspend fun exportTransferCode(accountId: String): Pair<String, TransferSummary> {
        val students = dao.getStudentsOnce(accountId).map { it.toDomain() }
        val records = dao.getAllRecordsOnce(accountId).map { it.toDomain() }
        val wrongs = dao.getAllWrongItemsOnce(accountId).map { it.toDomain() }
        val nowMs = System.currentTimeMillis()
        val code = DataTransferCodec.encode(students, records, wrongs, nowMs)
        settingsStore.setLastBackupMs(accountId, nowMs)
        val summary = TransferSummary(
            exportedAtMs = nowMs,
            studentCount = students.size,
            recordCount = records.size,
            wrongItemCount = wrongs.size
        )
        return code to summary
    }

    suspend fun importTransferCode(accountId: String, rawInput: String): Result<TransferSummary> {
        val parsed = DataTransferCodec.decode(rawInput).getOrElse { return Result.failure(it) }
        val nowMs = System.currentTimeMillis()

        val localStudents = dao.getStudentsOnce(accountId).associateBy { it.id }
        val mergedStudents = parsed.students.map { s ->
            val existing = localStudents[s.id]
            if (existing == null) {
                StudentEntity(
                    id = s.id,
                    ownerUid = accountId,
                    name = s.name,
                    grade = s.grade,
                    avatarIndex = s.avatarIndex,
                    totalGames = s.totalGames,
                    bestScore = s.bestScore,
                    updatedAtMs = nowMs
                )
            } else {
                existing.copy(
                    name = s.name,
                    grade = s.grade.ifBlank { existing.grade },
                    totalGames = maxOf(existing.totalGames, s.totalGames),
                    bestScore = maxOf(existing.bestScore, s.bestScore),
                    updatedAtMs = nowMs
                )
            }
        }
        if (mergedStudents.isNotEmpty()) dao.upsertStudents(mergedStudents)

        val localRecordIds = dao.getAllRecordsOnce(accountId).map { it.id }.toSet()
        val newRecords = parsed.records.filter { it.id !in localRecordIds }.map { r ->
            RecordEntity(
                id = r.id,
                ownerUid = accountId,
                studentId = r.studentId,
                difficulty = r.difficulty,
                mode = r.mode,
                score = r.score,
                correctCount = r.correctCount,
                wrongCount = r.wrongCount,
                totalQuestions = r.totalQuestions,
                accuracy = r.accuracy,
                maxCombo = r.maxCombo,
                avgTimeMs = r.avgTimeMs,
                playedAtMs = r.playedAtMs,
                dateLabel = r.dateLabel
            )
        }
        if (newRecords.isNotEmpty()) dao.upsertRecords(newRecords)

        val localWrongs = dao.getAllWrongItemsOnce(accountId).associateBy { it.id }
        val mergedWrongs = parsed.wrongItems.map { w ->
            val existing = localWrongs[w.id]
            if (existing == null) {
                WrongItemEntity(
                    id = w.id,
                    ownerUid = accountId,
                    studentId = w.studentId,
                    problemKey = w.problemKey,
                    a = w.a,
                    b = w.b,
                    opSym = w.opSym,
                    answer = w.answer,
                    wrongCount = w.wrongCount,
                    correctStreak = w.correctStreak,
                    lastWrongTs = w.lastWrongTs
                )
            } else {
                existing.copy(
                    wrongCount = maxOf(existing.wrongCount, w.wrongCount),
                    correctStreak = if (existing.lastWrongTs >= w.lastWrongTs) existing.correctStreak else w.correctStreak,
                    lastWrongTs = maxOf(existing.lastWrongTs, w.lastWrongTs)
                )
            }
        }
        if (mergedWrongs.isNotEmpty()) dao.upsertWrongItems(mergedWrongs)

        if (mergedStudents.isNotEmpty()) {
            settingsStore.setActiveStudent(accountId, mergedStudents.first().id)
        }
        settingsStore.setLastBackupMs(accountId, nowMs)
        return Result.success(parsed.summary())
    }
}
