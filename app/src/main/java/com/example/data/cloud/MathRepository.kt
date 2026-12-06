package com.example.data.cloud

import android.content.Context
import com.example.R
import com.example.data.local.MathDao
import com.example.data.local.MathDatabase
import com.example.data.local.RecordEntity
import com.example.data.local.SettingsStore
import com.example.data.local.StudentEntity
import com.example.data.local.WrongItemEntity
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
import com.google.firebase.Firebase
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.auth
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreException
import com.google.firebase.firestore.snapshots
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.tasks.await
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.UUID

class MathRepository(
    private val db: FirebaseFirestore,
    private val dao: MathDao,
    private val settingsStore: SettingsStore,
    private val auth: FirebaseAuth = Firebase.auth
) {
    constructor(context: Context) : this(
        db = FirebaseFirestore.getInstance(
            context.applicationContext.getString(R.string.firestore_database_id)
        ),
        dao = MathDatabase.getInstance(context.applicationContext).mathDao(),
        settingsStore = SettingsStore(context.applicationContext)
    )

    companion object {
        const val LOCAL_GUEST_UID = "local_guest"
        private const val GUEST_DEFAULT_STUDENT_ID = "stu_guest_default"
        private const val CLOUD_DEFAULT_STUDENT_ID = "stu_default"
    }

    private fun isCloudUser(uid: String): Boolean {
        val currentUid = auth.currentUser?.uid
        return uid != LOCAL_GUEST_UID && !currentUid.isNullOrBlank() && currentUid == uid
    }

    /**
     * Seamlessly migrates any local guest students, records, and wrong items into the newly
     * signed-in user's local Room partition before cloud sync uploads them.
     */
    suspend fun migrateGuestDataToUser(targetUid: String) {
        if (!isCloudUser(targetUid)) return

        val guestStudents = dao.getStudentsOnce(LOCAL_GUEST_UID)
        val guestRecords = dao.getAllRecordsOnce(LOCAL_GUEST_UID)
        val guestWrongs = dao.getAllWrongItemsOnce(LOCAL_GUEST_UID)
        if (guestStudents.isEmpty() && guestRecords.isEmpty() && guestWrongs.isEmpty()) return

        val hasRealGuestData = guestRecords.isNotEmpty() ||
            guestWrongs.isNotEmpty() ||
            guestStudents.any {
                it.id != GUEST_DEFAULT_STUDENT_ID ||
                    it.name != "本地学员" ||
                    it.grade != "默认档案" ||
                    it.avatarIndex != 0L
            }

        if (!hasRealGuestData) {
            guestStudents.forEach { dao.deleteStudent(LOCAL_GUEST_UID, it.id) }
            return
        }

        val nowMs = System.currentTimeMillis()

        // 1. Migrate students (mapping default guest placeholder to stu_default)
        for (stu in guestStudents) {
            if (stu.id == GUEST_DEFAULT_STUDENT_ID) {
                val existingDefault = dao.getStudentById(targetUid, CLOUD_DEFAULT_STUDENT_ID)
                val migrated = if (existingDefault != null) {
                    val keepGuestName = stu.name.isNotBlank() && stu.name != "本地学员" && stu.name != "默认学员"
                    existingDefault.copy(
                        name = if (keepGuestName) stu.name else existingDefault.name,
                        grade = if (stu.grade.isNotBlank() && stu.grade != "默认档案") stu.grade else existingDefault.grade,
                        totalGames = (existingDefault.totalGames + stu.totalGames).coerceAtMost(100000L),
                        bestScore = maxOf(existingDefault.bestScore, stu.bestScore),
                        updatedAtMs = nowMs
                    )
                } else {
                    stu.copy(
                        id = CLOUD_DEFAULT_STUDENT_ID,
                        ownerUid = targetUid,
                        updatedAtMs = nowMs
                    )
                }
                dao.upsertStudent(migrated)
                dao.deleteStudent(LOCAL_GUEST_UID, GUEST_DEFAULT_STUDENT_ID)
            } else {
                dao.upsertStudent(stu.copy(ownerUid = targetUid, updatedAtMs = nowMs))
            }
        }

        // 2. Migrate records
        if (guestRecords.isNotEmpty()) {
            val migratedRecords = guestRecords.map { rec ->
                val mappedStudentId = if (rec.studentId == GUEST_DEFAULT_STUDENT_ID) {
                    CLOUD_DEFAULT_STUDENT_ID
                } else {
                    rec.studentId
                }
                rec.copy(ownerUid = targetUid, studentId = mappedStudentId)
            }
            dao.upsertRecords(migratedRecords)
        }

        // 3. Migrate wrong items
        for (w in guestWrongs) {
            val mappedStudentId = if (w.studentId == GUEST_DEFAULT_STUDENT_ID) {
                CLOUD_DEFAULT_STUDENT_ID
            } else {
                w.studentId
            }
            val mappedId = if (w.studentId == GUEST_DEFAULT_STUDENT_ID) {
                "${mappedStudentId}__${w.problemKey}"
            } else {
                w.id
            }
            val existing = dao.getWrongItemById(targetUid, mappedId)
            val migrated = if (existing != null) {
                existing.copy(
                    wrongCount = (existing.wrongCount + w.wrongCount).coerceAtMost(9999L),
                    correctStreak = if (existing.lastWrongTs >= w.lastWrongTs) existing.correctStreak else w.correctStreak,
                    lastWrongTs = maxOf(existing.lastWrongTs, w.lastWrongTs)
                )
            } else {
                w.copy(
                    id = mappedId,
                    ownerUid = targetUid,
                    studentId = mappedStudentId
                )
            }
            dao.upsertWrongItem(migrated)
            if (mappedId != w.id) {
                dao.deleteWrongItem(LOCAL_GUEST_UID, w.id)
            }
        }
    }

    private fun requireUserId(expectedUid: String): String {
        val uid = auth.currentUser?.uid
            ?: throw IllegalStateException("请先使用 Google 账号登录")
        check(uid == expectedUid) { "登录账号已变更，拒绝跨账号写入" }
        return uid
    }

    private fun studentsCol(uid: String) =
        db.collection("users").document(uid).collection("students")

    private fun recordsCol(uid: String) =
        db.collection("users").document(uid).collection("records")

    private fun wrongItemsCol(uid: String) =
        db.collection("users").document(uid).collection("wrongItems")

    // ==================== LOCAL OBSERVERS (Instant Offline-First UI) ====================

    fun observeLocalStudents(uid: String): Flow<List<StudentProfile>> =
        dao.observeStudents(uid).map { list -> list.map { it.toDomain() } }

    fun observeLocalRecords(uid: String, studentId: String): Flow<List<ChallengeRecord>> =
        dao.observeRecordsForStudent(uid, studentId).map { list -> list.map { it.toDomain() } }

    fun observeLocalAllRecords(uid: String): Flow<List<ChallengeRecord>> =
        dao.observeAllRecords(uid).map { list -> list.map { it.toDomain() } }

    fun observeLocalWrongItems(uid: String, studentId: String): Flow<List<WrongQuestion>> =
        dao.observeWrongItemsForStudent(uid, studentId).map { list -> list.map { it.toDomain() } }

    fun observeSettings(uid: String): Flow<AppSettings> = settingsStore.observeSettings(uid)

    suspend fun setActiveStudent(uid: String, studentId: String) =
        settingsStore.setActiveStudent(uid, studentId)

    suspend fun setSoundEnabled(enabled: Boolean) = settingsStore.setSoundEnabled(enabled)
    suspend fun setAutoSubmitEnabled(enabled: Boolean) = settingsStore.setAutoSubmitEnabled(enabled)
    suspend fun setStrictCarryBorrowOnly(strict: Boolean) = settingsStore.setStrictCarryBorrowOnly(strict)
    suspend fun setQuestionCount(count: Int) = settingsStore.setQuestionCount(count)

    // ==================== REALTIME CLOUD SNAPSHOT LISTENERS ====================

    fun observeCloudStudents(uid: String): Flow<List<StudentProfile>> = flow {
        val checkedUid = requireUserId(uid)
        val path = "users/$checkedUid/students"
        emitAll(
            studentsCol(checkedUid)
                .snapshots()
                .map { snapshot ->
                    snapshot.toObjects(
                        StudentProfile::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                    )
                }
                .catch { error ->
                    val fsErr = generateSequence(error) { it.cause }
                        .filterIsInstance<FirebaseFirestoreException>()
                        .firstOrNull()
                    if (fsErr == null && error is CancellationException) throw error
                    val toLog = fsErr ?: (error as? Exception)
                    if (toLog != null && auth.currentUser?.uid == checkedUid) {
                        handleFirestoreError(toLog, OperationType.LIST, path)
                    }
                    throw error
                }
        )
    }

    fun observeCloudRecords(uid: String): Flow<List<ChallengeRecord>> = flow {
        val checkedUid = requireUserId(uid)
        val path = "users/$checkedUid/records"
        emitAll(
            recordsCol(checkedUid)
                .snapshots()
                .map { snapshot ->
                    snapshot.toObjects(
                        ChallengeRecord::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                    )
                }
                .catch { error ->
                    val fsErr = generateSequence(error) { it.cause }
                        .filterIsInstance<FirebaseFirestoreException>()
                        .firstOrNull()
                    if (fsErr == null && error is CancellationException) throw error
                    val toLog = fsErr ?: (error as? Exception)
                    if (toLog != null && auth.currentUser?.uid == checkedUid) {
                        handleFirestoreError(toLog, OperationType.LIST, path)
                    }
                    throw error
                }
        )
    }

    fun observeCloudWrongItems(uid: String): Flow<List<WrongQuestion>> = flow {
        val checkedUid = requireUserId(uid)
        val path = "users/$checkedUid/wrongItems"
        emitAll(
            wrongItemsCol(checkedUid)
                .snapshots()
                .map { snapshot ->
                    snapshot.toObjects(
                        WrongQuestion::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                    )
                }
                .catch { error ->
                    val fsErr = generateSequence(error) { it.cause }
                        .filterIsInstance<FirebaseFirestoreException>()
                        .firstOrNull()
                    if (fsErr == null && error is CancellationException) throw error
                    val toLog = fsErr ?: (error as? Exception)
                    if (toLog != null && auth.currentUser?.uid == checkedUid) {
                        handleFirestoreError(toLog, OperationType.LIST, path)
                    }
                    throw error
                }
        )
    }

    // ==================== STUDENT ROSTER OPERATIONS ====================

    suspend fun ensureDefaultStudent(uid: String, defaultDisplayName: String?): StudentProfile {
        val existing = dao.getStudentsOnce(uid)
        if (existing.isNotEmpty()) {
            return existing.first().toDomain()
        }
        val cleanName = defaultDisplayName?.trim()?.take(24).takeIf { !it.isNullOrBlank() } ?: "默认学员"
        val studentId = if (uid == LOCAL_GUEST_UID) GUEST_DEFAULT_STUDENT_ID else CLOUD_DEFAULT_STUDENT_ID
        val entity = StudentEntity(
            id = studentId,
            ownerUid = uid,
            name = cleanName,
            grade = "默认档案",
            avatarIndex = 0L,
            totalGames = 0L,
            bestScore = 0L,
            updatedAtMs = System.currentTimeMillis()
        )
        dao.upsertStudent(entity)
        settingsStore.setActiveStudent(uid, studentId)
        upsertStudentToCloud(uid, entity)
        return entity.toDomain()
    }

    suspend fun addStudent(
        uid: String,
        name: String,
        grade: String,
        avatarIndex: Long
    ): Result<StudentProfile> {
        val trimmedName = name.trim().take(30)
        if (trimmedName.isEmpty()) {
            return Result.failure(IllegalArgumentException("请输入学员姓名"))
        }
        val trimmedGrade = grade.trim().take(20)
        val safeAvatar = avatarIndex.coerceIn(0L, 7L)
        val studentId = "stu_${UUID.randomUUID().toString().replace("-", "").take(12)}"
        val entity = StudentEntity(
            id = studentId,
            ownerUid = uid,
            name = trimmedName,
            grade = trimmedGrade,
            avatarIndex = safeAvatar,
            totalGames = 0L,
            bestScore = 0L,
            updatedAtMs = System.currentTimeMillis()
        )
        dao.upsertStudent(entity)
        settingsStore.setActiveStudent(uid, studentId)
        val cloudResult = upsertStudentToCloud(uid, entity)
        return if (cloudResult.isSuccess) {
            Result.success(entity.toDomain())
        } else {
            // Local save succeeded; return success so user isn't blocked offline
            Result.success(entity.toDomain())
        }
    }

    suspend fun updateStudentInfo(
        uid: String,
        studentId: String,
        name: String,
        grade: String,
        avatarIndex: Long
    ): Result<Unit> {
        val trimmedName = name.trim().take(30)
        if (trimmedName.isEmpty()) return Result.failure(IllegalArgumentException("学员姓名不能为空"))
        val existing = dao.getStudentById(uid, studentId)
            ?: return Result.failure(IllegalArgumentException("未找到该学员"))
        val updated = existing.copy(
            name = trimmedName,
            grade = grade.trim().take(20),
            avatarIndex = avatarIndex.coerceIn(0L, 7L),
            updatedAtMs = System.currentTimeMillis()
        )
        dao.upsertStudent(updated)
        return upsertStudentToCloud(uid, updated)
    }

    suspend fun deleteStudent(uid: String, studentId: String): Result<Unit> {
        val allStudents = dao.getStudentsOnce(uid)
        if (allStudents.size <= 1) {
            return Result.failure(IllegalArgumentException("至少需要保留一名学员档案"))
        }
        val studentRecords = dao.getAllRecordsOnce(uid).filter { it.studentId == studentId }
        val studentWrongs = dao.getAllWrongItemsOnce(uid).filter { it.studentId == studentId }

        dao.clearRecordsForStudent(uid, studentId)
        dao.clearWrongItemsForStudent(uid, studentId)
        dao.deleteStudent(uid, studentId)

        val remaining = dao.getStudentsOnce(uid)
        if (remaining.isNotEmpty()) {
            settingsStore.setActiveStudent(uid, remaining.first().id)
        }

        if (!isCloudUser(uid)) return Result.success(Unit)

        return try {
            val checkedUid = requireUserId(uid)
            studentRecords.forEach { rec ->
                recordsCol(checkedUid).document(rec.id).delete().await()
            }
            studentWrongs.forEach { wrong ->
                wrongItemsCol(checkedUid).document(wrong.id).delete().await()
            }
            studentsCol(checkedUid).document(studentId).delete().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, "users/$uid/students/$studentId")
            Result.failure(e)
        }
    }

    // ==================== GAME RECORD & WRONGBOOK OPERATIONS ====================

    suspend fun saveCompletedChallenge(
        uid: String,
        studentId: String,
        difficulty: Difficulty,
        mode: GameMode,
        correctCount: Int,
        wrongCount: Int,
        totalQuestions: Int,
        maxCombo: Int,
        avgTimeMs: Long
    ): Result<ChallengeRecord> {
        val safeTotal = totalQuestions.coerceIn(1, 200)
        val safeCorrect = correctCount.coerceIn(0, safeTotal)
        val safeWrong = wrongCount.coerceIn(0, safeTotal)
        val score = ((safeCorrect.toDouble() / safeTotal.toDouble()) * 100.0).toInt().coerceIn(0, 100)
        val nowMs = System.currentTimeMillis()
        val dateLabel = SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Date(nowMs))
        val recId = "rec_${nowMs}_${UUID.randomUUID().toString().take(6)}"

        val entity = RecordEntity(
            id = recId,
            ownerUid = uid,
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

        // Update student aggregate stats
        val student = dao.getStudentById(uid, studentId)
        if (student != null) {
            val updatedStudent = student.copy(
                totalGames = (student.totalGames + 1L).coerceAtMost(100000L),
                bestScore = maxOf(student.bestScore, score.toLong()),
                updatedAtMs = nowMs
            )
            dao.upsertStudent(updatedStudent)
            upsertStudentToCloud(uid, updatedStudent)
        }

        // Write record to cloud
        createRecordInCloud(uid, entity)
        return Result.success(entity.toDomain())
    }

    suspend fun recordWrongAnswer(uid: String, studentId: String, problem: MathProblem): Result<Unit> {
        val itemId = problem.docIdForStudent(studentId)
        val nowMs = System.currentTimeMillis()
        val existing = dao.getWrongItemById(uid, itemId)
        val entity = if (existing != null) {
            existing.copy(
                wrongCount = (existing.wrongCount + 1L).coerceAtMost(9999L),
                correctStreak = 0L,
                lastWrongTs = nowMs
            )
        } else {
            WrongItemEntity(
                id = itemId,
                ownerUid = uid,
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
        return upsertWrongItemToCloud(uid, entity)
    }

    suspend fun recordCorrectInReview(uid: String, studentId: String, problem: MathProblem): Result<Boolean> {
        val itemId = problem.docIdForStudent(studentId)
        val existing = dao.getWrongItemById(uid, itemId) ?: return Result.success(false)
        val nextStreak = (existing.correctStreak + 1L).coerceAtMost(10L)
        return if (nextStreak >= MASTER_THRESHOLD) {
            dao.deleteWrongItem(uid, itemId)
            deleteWrongItemFromCloud(uid, itemId)
            Result.success(true) // Graduated!
        } else {
            val updated = existing.copy(correctStreak = nextStreak)
            dao.upsertWrongItem(updated)
            upsertWrongItemToCloud(uid, updated)
            Result.success(false)
        }
    }

    suspend fun deleteWrongItems(uid: String, itemIds: List<String>): Result<Unit> {
        if (itemIds.isEmpty()) return Result.success(Unit)
        dao.deleteWrongItemsByIds(uid, itemIds)
        if (!isCloudUser(uid)) return Result.success(Unit)
        return try {
            val checkedUid = requireUserId(uid)
            itemIds.forEach { id ->
                wrongItemsCol(checkedUid).document(id).delete().await()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, "users/$uid/wrongItems")
            Result.failure(e)
        }
    }

    suspend fun clearWrongBookForStudent(uid: String, studentId: String): Result<Unit> {
        val items = dao.getAllWrongItemsOnce(uid).filter { it.studentId == studentId }
        dao.clearWrongItemsForStudent(uid, studentId)
        if (!isCloudUser(uid)) return Result.success(Unit)
        return try {
            val checkedUid = requireUserId(uid)
            items.forEach { item ->
                wrongItemsCol(checkedUid).document(item.id).delete().await()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, "users/$uid/wrongItems")
            Result.failure(e)
        }
    }

    suspend fun clearRecordsForStudent(uid: String, studentId: String): Result<Unit> {
        val items = dao.getAllRecordsOnce(uid).filter { it.studentId == studentId }
        dao.clearRecordsForStudent(uid, studentId)
        val student = dao.getStudentById(uid, studentId)
        if (student != null) {
            val resetStudent = student.copy(totalGames = 0L, bestScore = 0L, updatedAtMs = System.currentTimeMillis())
            dao.upsertStudent(resetStudent)
            upsertStudentToCloud(uid, resetStudent)
        }
        if (!isCloudUser(uid)) return Result.success(Unit)
        return try {
            val checkedUid = requireUserId(uid)
            items.forEach { rec ->
                recordsCol(checkedUid).document(rec.id).delete().await()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, "users/$uid/records")
            Result.failure(e)
        }
    }

    // ==================== ONE-TAP BIDIRECTIONAL CLOUD SYNC ====================

    /**
     * Merges local Room data and remote Firestore data for the signed-in user's fixed student roster.
     * Guarantees zero duplicates and preserves highest progress across devices.
     */
    suspend fun syncWithCloud(uid: String): Result<String> {
        if (!isCloudUser(uid)) {
            return Result.failure(IllegalStateException("请先登录 Google 账号以开启云端同步"))
        }
        var activePath = "users/$uid"
        return try {
            val checkedUid = requireUserId(uid)

            // 1. Fetch all 3 remote collections concurrently for fast multi-device sync
            activePath = "users/$checkedUid"
            val (remoteStudents, remoteRecords, remoteWrongs) = coroutineScope {
                val studentsDeferred = async {
                    studentsCol(checkedUid).get().await().toObjects(
                        StudentProfile::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                    ).associateBy { it.id }
                }
                val recordsDeferred = async {
                    recordsCol(checkedUid).get().await().toObjects(
                        ChallengeRecord::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                    ).associateBy { it.id }
                }
                val wrongsDeferred = async {
                    wrongItemsCol(checkedUid).get().await().toObjects(
                        WrongQuestion::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                    ).associateBy { it.id }
                }
                Triple(
                    studentsDeferred.await(),
                    recordsDeferred.await(),
                    wrongsDeferred.await()
                )
            }

            // 2. Fetch local Room data
            val localStudents = dao.getStudentsOnce(checkedUid).associateBy { it.id }
            val localRecords = dao.getAllRecordsOnce(checkedUid).associateBy { it.id }
            val localWrongs = dao.getAllWrongItemsOnce(checkedUid).associateBy { it.id }

            val cloudUploadTasks = mutableListOf<suspend () -> Unit>()

            // 3. Merge Students
            val allStudentIds = (localStudents.keys + remoteStudents.keys)
            val mergedStudents = mutableListOf<StudentEntity>()
            for (sId in allStudentIds) {
                val local = localStudents[sId]
                val remote = remoteStudents[sId]
                when {
                    local != null && remote == null -> {
                        mergedStudents.add(local)
                        cloudUploadTasks.add { upsertStudentToCloud(checkedUid, local) }
                    }
                    local == null && remote != null -> {
                        val entity = StudentEntity(
                            id = remote.id,
                            ownerUid = checkedUid,
                            name = remote.name.ifBlank { "云端学员" },
                            grade = remote.grade,
                            avatarIndex = remote.avatarIndex.coerceIn(0L, 7L),
                            totalGames = remote.totalGames.coerceAtLeast(0L),
                            bestScore = remote.bestScore.coerceIn(0L, 100L),
                            updatedAtMs = remote.updatedAt?.toDate()?.time ?: System.currentTimeMillis()
                        )
                        mergedStudents.add(entity)
                    }
                    local != null && remote != null -> {
                        val remoteMs = remote.updatedAt?.toDate()?.time ?: 0L
                        val useRemoteMeta = remoteMs > local.updatedAtMs
                        val merged = StudentEntity(
                            id = sId,
                            ownerUid = checkedUid,
                            name = if (useRemoteMeta) remote.name else local.name,
                            grade = if (useRemoteMeta) remote.grade else local.grade,
                            avatarIndex = if (useRemoteMeta) remote.avatarIndex else local.avatarIndex,
                            totalGames = maxOf(local.totalGames, remote.totalGames),
                            bestScore = maxOf(local.bestScore, remote.bestScore),
                            updatedAtMs = maxOf(local.updatedAtMs, remoteMs)
                        )
                        mergedStudents.add(merged)
                        if (merged.name != remote.name ||
                            merged.grade != remote.grade ||
                            merged.avatarIndex != remote.avatarIndex ||
                            merged.totalGames != remote.totalGames ||
                            merged.bestScore != remote.bestScore
                        ) {
                            cloudUploadTasks.add { updateStudentInCloud(checkedUid, merged) }
                        }
                    }
                }
            }
            if (mergedStudents.isNotEmpty()) {
                dao.upsertStudents(mergedStudents)
            }

            // 4. Merge Records (immutable by ID)
            val recordsToCache = mutableListOf<RecordEntity>()
            for ((rId, local) in localRecords) {
                if (!remoteRecords.containsKey(rId)) {
                    cloudUploadTasks.add { createRecordInCloud(checkedUid, local) }
                }
            }
            for ((rId, remote) in remoteRecords) {
                if (!localRecords.containsKey(rId)) {
                    recordsToCache.add(
                        RecordEntity(
                            id = remote.id,
                            ownerUid = checkedUid,
                            studentId = remote.studentId,
                            difficulty = remote.difficulty,
                            mode = remote.mode,
                            score = remote.score,
                            correctCount = remote.correctCount,
                            wrongCount = remote.wrongCount,
                            totalQuestions = remote.totalQuestions,
                            accuracy = remote.accuracy,
                            maxCombo = remote.maxCombo,
                            avgTimeMs = remote.avgTimeMs,
                            playedAtMs = remote.playedAtMs,
                            dateLabel = remote.dateLabel
                        )
                    )
                }
            }
            if (recordsToCache.isNotEmpty()) {
                dao.upsertRecords(recordsToCache)
            }

            // 5. Merge WrongItems
            val allWrongIds = (localWrongs.keys + remoteWrongs.keys)
            val wrongsToCache = mutableListOf<WrongItemEntity>()
            for (wId in allWrongIds) {
                val local = localWrongs[wId]
                val remote = remoteWrongs[wId]
                when {
                    local != null && remote == null -> {
                        cloudUploadTasks.add { upsertWrongItemToCloud(checkedUid, local) }
                    }
                    local == null && remote != null -> {
                        wrongsToCache.add(
                            WrongItemEntity(
                                id = remote.id,
                                ownerUid = checkedUid,
                                studentId = remote.studentId,
                                problemKey = remote.problemKey,
                                a = remote.a,
                                b = remote.b,
                                opSym = remote.opSym,
                                answer = remote.answer,
                                wrongCount = remote.wrongCount,
                                correctStreak = remote.correctStreak,
                                lastWrongTs = remote.lastWrongTs
                            )
                        )
                    }
                    local != null && remote != null -> {
                        val merged = local.copy(
                            wrongCount = maxOf(local.wrongCount, remote.wrongCount),
                            correctStreak = if (local.lastWrongTs >= remote.lastWrongTs) local.correctStreak else remote.correctStreak,
                            lastWrongTs = maxOf(local.lastWrongTs, remote.lastWrongTs)
                        )
                        wrongsToCache.add(merged)
                        if (merged.wrongCount != remote.wrongCount ||
                            merged.correctStreak != remote.correctStreak ||
                            merged.lastWrongTs != remote.lastWrongTs
                        ) {
                            cloudUploadTasks.add { updateWrongItemInCloud(checkedUid, merged) }
                        }
                    }
                }
            }
            if (wrongsToCache.isNotEmpty()) {
                dao.upsertWrongItems(wrongsToCache)
            }

            // 6. Execute pending cloud uploads concurrently in bounded batches of 8
            if (cloudUploadTasks.isNotEmpty()) {
                coroutineScope {
                    cloudUploadTasks.chunked(8).forEach { batch ->
                        batch.map { task -> async { task() } }.awaitAll()
                    }
                }
            }

            val finalStudents = dao.getStudentsOnce(checkedUid)
            val finalRecords = dao.getAllRecordsOnce(checkedUid)
            val finalWrongs = dao.getAllWrongItemsOnce(checkedUid)
            val nowMs = System.currentTimeMillis()
            settingsStore.setLastSyncMs(checkedUid, nowMs)

            Result.success("同步完成：${finalStudents.size} 位学员 · ${finalRecords.size} 条成绩 · ${finalWrongs.size} 道错题")
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, activePath)
            Result.failure(e)
        }
    }

    /**
     * Merges a live cloud snapshot into local Room without overwriting newer local state.
     */
    suspend fun mergeCloudStudentsToLocal(uid: String, remoteList: List<StudentProfile>) {
        if (remoteList.isEmpty()) return
        val localMap = dao.getStudentsOnce(uid).associateBy { it.id }
        val toUpsert = remoteList.map { remote ->
            val local = localMap[remote.id]
            if (local == null) {
                StudentEntity(
                    id = remote.id,
                    ownerUid = uid,
                    name = remote.name.ifBlank { "云端学员" },
                    grade = remote.grade,
                    avatarIndex = remote.avatarIndex.coerceIn(0L, 7L),
                    totalGames = remote.totalGames.coerceAtLeast(0L),
                    bestScore = remote.bestScore.coerceIn(0L, 100L),
                    updatedAtMs = remote.updatedAt?.toDate()?.time ?: System.currentTimeMillis()
                )
            } else {
                val remoteMs = remote.updatedAt?.toDate()?.time ?: 0L
                val useRemoteMeta = remoteMs >= local.updatedAtMs
                local.copy(
                    name = if (useRemoteMeta) remote.name else local.name,
                    grade = if (useRemoteMeta) remote.grade else local.grade,
                    avatarIndex = if (useRemoteMeta) remote.avatarIndex else local.avatarIndex,
                    totalGames = maxOf(local.totalGames, remote.totalGames),
                    bestScore = maxOf(local.bestScore, remote.bestScore),
                    updatedAtMs = maxOf(local.updatedAtMs, remoteMs)
                )
            }
        }
        dao.upsertStudents(toUpsert)
    }

    suspend fun mergeCloudRecordsToLocal(uid: String, remoteList: List<ChallengeRecord>) {
        if (remoteList.isEmpty()) return
        val localIds = dao.getAllRecordsOnce(uid).map { it.id }.toSet()
        val missing = remoteList.filter { it.id.isNotBlank() && it.id !in localIds }.map { r ->
            RecordEntity(
                id = r.id,
                ownerUid = uid,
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
        if (missing.isNotEmpty()) dao.upsertRecords(missing)
    }

    suspend fun mergeCloudWrongItemsToLocal(uid: String, remoteList: List<WrongQuestion>) {
        if (remoteList.isEmpty()) return
        val localMap = dao.getAllWrongItemsOnce(uid).associateBy { it.id }
        val toUpsert = remoteList.filter { it.id.isNotBlank() }.map { r ->
            val local = localMap[r.id]
            if (local == null) {
                WrongItemEntity(
                    id = r.id,
                    ownerUid = uid,
                    studentId = r.studentId,
                    problemKey = r.problemKey,
                    a = r.a,
                    b = r.b,
                    opSym = r.opSym,
                    answer = r.answer,
                    wrongCount = r.wrongCount,
                    correctStreak = r.correctStreak,
                    lastWrongTs = r.lastWrongTs
                )
            } else {
                local.copy(
                    wrongCount = maxOf(local.wrongCount, r.wrongCount),
                    correctStreak = if (local.lastWrongTs >= r.lastWrongTs) local.correctStreak else r.correctStreak,
                    lastWrongTs = maxOf(local.lastWrongTs, r.lastWrongTs)
                )
            }
        }
        if (toUpsert.isNotEmpty()) dao.upsertWrongItems(toUpsert)
    }

    // ==================== LOCAL COPY/PASTE EXPORT & IMPORT ====================

    suspend fun exportTransferCode(uid: String): Pair<String, TransferSummary> {
        val students = dao.getStudentsOnce(uid).map { it.toDomain() }
        val records = dao.getAllRecordsOnce(uid).map { it.toDomain() }
        val wrongs = dao.getAllWrongItemsOnce(uid).map { it.toDomain() }
        val nowMs = System.currentTimeMillis()
        val code = DataTransferCodec.encode(students, records, wrongs, nowMs)
        val summary = TransferSummary(
            exportedAtMs = nowMs,
            studentCount = students.size,
            recordCount = records.size,
            wrongItemCount = wrongs.size
        )
        return code to summary
    }

    suspend fun importTransferCode(uid: String, rawInput: String): Result<TransferSummary> {
        val parsed = DataTransferCodec.decode(rawInput).getOrElse { return Result.failure(it) }
        val nowMs = System.currentTimeMillis()

        // 1. Merge Students
        val localStudents = dao.getStudentsOnce(uid).associateBy { it.id }
        val mergedStudents = parsed.students.map { s ->
            val existing = localStudents[s.id]
            if (existing == null) {
                StudentEntity(
                    id = s.id,
                    ownerUid = uid,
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
        if (mergedStudents.isNotEmpty()) {
            dao.upsertStudents(mergedStudents)
        }

        // 2. Merge Records
        val localRecordIds = dao.getAllRecordsOnce(uid).map { it.id }.toSet()
        val newRecords = parsed.records.filter { it.id !in localRecordIds }.map { r ->
            RecordEntity(
                id = r.id,
                ownerUid = uid,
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
        if (newRecords.isNotEmpty()) {
            dao.upsertRecords(newRecords)
        }

        // 3. Merge WrongItems
        val localWrongs = dao.getAllWrongItemsOnce(uid).associateBy { it.id }
        val mergedWrongs = parsed.wrongItems.map { w ->
            val existing = localWrongs[w.id]
            if (existing == null) {
                WrongItemEntity(
                    id = w.id,
                    ownerUid = uid,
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
        if (mergedWrongs.isNotEmpty()) {
            dao.upsertWrongItems(mergedWrongs)
        }

        // If first imported student exists and user hasn't switched, keep active valid
        val allAfter = dao.getStudentsOnce(uid)
        if (mergedStudents.isNotEmpty() && allAfter.isNotEmpty()) {
            settingsStore.setActiveStudent(uid, mergedStudents.first().id)
        }

        // Push merged data to cloud automatically when signed in
        if (isCloudUser(uid)) {
            syncWithCloud(uid)
        }

        return Result.success(parsed.summary())
    }

    // ==================== PRIVATE FIRESTORE WRITE HELPERS (1:1 RULE PARITY) ====================

    private suspend fun upsertStudentToCloud(uid: String, entity: StudentEntity): Result<Unit> {
        if (!isCloudUser(uid)) return Result.success(Unit)
        val path = "users/$uid/students/${entity.id}"
        return try {
            val checkedUid = requireUserId(uid)
            val docRef = studentsCol(checkedUid).document(entity.id)
            val snap = docRef.get().await()
            if (snap.exists()) {
                updateStudentInCloud(checkedUid, entity)
            } else {
                val payload = mapOf(
                    "userId" to checkedUid,
                    "name" to entity.name.take(30),
                    "grade" to entity.grade.take(20),
                    "avatarIndex" to entity.avatarIndex.coerceIn(0L, 7L),
                    "totalGames" to entity.totalGames.coerceIn(0L, 100000L),
                    "bestScore" to entity.bestScore.coerceIn(0L, 100L),
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
                docRef.set(payload).await()
                Result.success(Unit)
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, path)
            Result.failure(e)
        }
    }

    private suspend fun updateStudentInCloud(uid: String, entity: StudentEntity): Result<Unit> {
        if (!isCloudUser(uid)) return Result.success(Unit)
        val path = "users/$uid/students/${entity.id}"
        return try {
            val checkedUid = requireUserId(uid)
            val docRef = studentsCol(checkedUid).document(entity.id)
            val updates = mapOf(
                "name" to entity.name.take(30),
                "grade" to entity.grade.take(20),
                "avatarIndex" to entity.avatarIndex.coerceIn(0L, 7L),
                "totalGames" to entity.totalGames.coerceIn(0L, 100000L),
                "bestScore" to entity.bestScore.coerceIn(0L, 100L),
                "updatedAt" to FieldValue.serverTimestamp()
            )
            docRef.update(updates).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    private suspend fun createRecordInCloud(uid: String, entity: RecordEntity): Result<Unit> {
        if (!isCloudUser(uid)) return Result.success(Unit)
        val path = "users/$uid/records/${entity.id}"
        return try {
            val checkedUid = requireUserId(uid)
            val docRef = recordsCol(checkedUid).document(entity.id)
            val payload = mapOf(
                "userId" to checkedUid,
                "studentId" to entity.studentId,
                "difficulty" to Difficulty.fromId(entity.difficulty).id,
                "mode" to GameMode.fromId(entity.mode).id,
                "score" to entity.score.coerceIn(0L, 100L),
                "correctCount" to entity.correctCount.coerceIn(0L, 200L),
                "wrongCount" to entity.wrongCount.coerceIn(0L, 200L),
                "totalQuestions" to entity.totalQuestions.coerceIn(1L, 200L),
                "accuracy" to entity.accuracy.coerceIn(0L, 100L),
                "maxCombo" to entity.maxCombo.coerceIn(0L, 200L),
                "avgTimeMs" to entity.avgTimeMs.coerceIn(0L, 60000L),
                "playedAtMs" to entity.playedAtMs.coerceAtLeast(1L),
                "dateLabel" to entity.dateLabel.ifBlank { "2026-01-01" }.take(20),
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp()
            )
            docRef.set(payload).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, path)
            Result.failure(e)
        }
    }

    private suspend fun upsertWrongItemToCloud(uid: String, entity: WrongItemEntity): Result<Unit> {
        if (!isCloudUser(uid)) return Result.success(Unit)
        val path = "users/$uid/wrongItems/${entity.id}"
        return try {
            val checkedUid = requireUserId(uid)
            val docRef = wrongItemsCol(checkedUid).document(entity.id)
            val snap = docRef.get().await()
            if (snap.exists()) {
                updateWrongItemInCloud(checkedUid, entity)
            } else {
                val payload = mapOf(
                    "userId" to checkedUid,
                    "studentId" to entity.studentId,
                    "problemKey" to entity.problemKey.take(20),
                    "a" to entity.a.coerceIn(0L, 30L),
                    "b" to entity.b.coerceIn(0L, 30L),
                    "opSym" to if (entity.opSym == "+") "+" else "−",
                    "answer" to entity.answer.coerceIn(0L, 40L),
                    "wrongCount" to entity.wrongCount.coerceIn(1L, 9999L),
                    "correctStreak" to entity.correctStreak.coerceIn(0L, 10L),
                    "lastWrongTs" to entity.lastWrongTs.coerceAtLeast(1L),
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
                docRef.set(payload).await()
                Result.success(Unit)
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, path)
            Result.failure(e)
        }
    }

    private suspend fun updateWrongItemInCloud(uid: String, entity: WrongItemEntity): Result<Unit> {
        if (!isCloudUser(uid)) return Result.success(Unit)
        val path = "users/$uid/wrongItems/${entity.id}"
        return try {
            val checkedUid = requireUserId(uid)
            val docRef = wrongItemsCol(checkedUid).document(entity.id)
            val updates = mapOf(
                "wrongCount" to entity.wrongCount.coerceIn(1L, 9999L),
                "correctStreak" to entity.correctStreak.coerceIn(0L, 10L),
                "lastWrongTs" to entity.lastWrongTs.coerceAtLeast(1L),
                "updatedAt" to FieldValue.serverTimestamp()
            )
            docRef.update(updates).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    private suspend fun deleteWrongItemFromCloud(uid: String, itemId: String): Result<Unit> {
        if (!isCloudUser(uid)) return Result.success(Unit)
        val path = "users/$uid/wrongItems/$itemId"
        return try {
            val checkedUid = requireUserId(uid)
            wrongItemsCol(checkedUid).document(itemId).delete().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, path)
            Result.failure(e)
        }
    }
}
