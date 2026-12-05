package com.example.data.local

import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey
import com.example.model.AccountSession
import com.example.model.ChallengeRecord
import com.example.model.StudentProfile
import com.example.model.WrongQuestion

@Entity(
    tableName = "accounts",
    indices = [Index(value = ["emailNormalized"], unique = true)]
)
data class LocalAccountEntity(
    @PrimaryKey val accountId: String,
    val emailNormalized: String,
    val displayName: String,
    val passwordSaltBase64: String,
    val passwordHashBase64: String,
    val createdAtMs: Long
) {
    fun toSession(): AccountSession = AccountSession(
        accountId = accountId,
        email = emailNormalized,
        displayName = displayName,
        createdAtMs = createdAtMs
    )
}

@Entity(tableName = "students")
data class StudentEntity(
    @PrimaryKey val id: String,
    val ownerUid: String,
    val name: String,
    val grade: String,
    val avatarIndex: Long,
    val totalGames: Long,
    val bestScore: Long,
    val updatedAtMs: Long
) {
    fun toDomain(): StudentProfile = StudentProfile(
        id = id,
        userId = ownerUid,
        name = name,
        grade = grade,
        avatarIndex = avatarIndex,
        totalGames = totalGames,
        bestScore = bestScore
    )
}

@Entity(tableName = "records")
data class RecordEntity(
    @PrimaryKey val id: String,
    val ownerUid: String,
    val studentId: String,
    val difficulty: String,
    val mode: String,
    val score: Long,
    val correctCount: Long,
    val wrongCount: Long,
    val totalQuestions: Long,
    val accuracy: Long,
    val maxCombo: Long,
    val avgTimeMs: Long,
    val playedAtMs: Long,
    val dateLabel: String
) {
    fun toDomain(): ChallengeRecord = ChallengeRecord(
        id = id,
        userId = ownerUid,
        studentId = studentId,
        difficulty = difficulty,
        mode = mode,
        score = score,
        correctCount = correctCount,
        wrongCount = wrongCount,
        totalQuestions = totalQuestions,
        accuracy = accuracy,
        maxCombo = maxCombo,
        avgTimeMs = avgTimeMs,
        playedAtMs = playedAtMs,
        dateLabel = dateLabel
    )
}

@Entity(tableName = "wrong_items")
data class WrongItemEntity(
    @PrimaryKey val id: String,
    val ownerUid: String,
    val studentId: String,
    val problemKey: String,
    val a: Long,
    val b: Long,
    val opSym: String,
    val answer: Long,
    val wrongCount: Long,
    val correctStreak: Long,
    val lastWrongTs: Long
) {
    fun toDomain(): WrongQuestion = WrongQuestion(
        id = id,
        userId = ownerUid,
        studentId = studentId,
        problemKey = problemKey,
        a = a,
        b = b,
        opSym = opSym,
        answer = answer,
        wrongCount = wrongCount,
        correctStreak = correctStreak,
        lastWrongTs = lastWrongTs
    )
}
