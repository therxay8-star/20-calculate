package com.example.model

import androidx.annotation.Keep
import com.google.firebase.Timestamp
import com.google.firebase.firestore.DocumentId
import com.google.firebase.firestore.IgnoreExtraProperties
import com.google.firebase.firestore.ServerTimestamp

enum class Difficulty(
    val id: String,
    val label: String,
    val timeLimitMs: Long,
    val hintText: String
) {
    LOW("low", "低难度", 8000L, "每题作答时间 8 秒"),
    MID("mid", "中难度", 5000L, "每题作答时间 5 秒"),
    HIGH("high", "高难度", 3000L, "每题作答时间 3 秒");

    companion object {
        fun fromId(raw: String?): Difficulty =
            entries.firstOrNull { it.id == raw } ?: LOW
    }
}

enum class GameMode(val id: String, val label: String) {
    NORMAL("normal", "标准挑战"),
    WRONGBOOK("wrongbook", "错题复习");

    companion object {
        fun fromId(raw: String?): GameMode =
            entries.firstOrNull { it.id == raw } ?: NORMAL
    }
}

data class MathProblem(
    val a: Int,
    val b: Int,
    val opSym: String, // "+" or "−"
    val answer: Int
) {
    val problemKey: String
        get() = "$a$opSym$b"

    val displayEquation: String
        get() = "$a $opSym $b"

    fun docIdForStudent(studentId: String): String {
        val opCode = if (opSym == "+") "add" else "sub"
        return "${studentId}_${opCode}_${a}_${b}"
    }
}

data class QuestionResult(
    val problem: MathProblem,
    val userAnswer: Int?, // null means timed out
    val isCorrect: Boolean,
    val timeSpentMs: Long
)

@Keep
@IgnoreExtraProperties
data class StudentProfile(
    @DocumentId val id: String = "",
    val userId: String = "",
    val name: String = "",
    val grade: String = "",
    val avatarIndex: Long = 0L,
    val totalGames: Long = 0L,
    val bestScore: Long = 0L,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class ChallengeRecord(
    @DocumentId val id: String = "",
    val userId: String = "",
    val studentId: String = "",
    val difficulty: String = Difficulty.LOW.id,
    val mode: String = GameMode.NORMAL.id,
    val score: Long = 0L,
    val correctCount: Long = 0L,
    val wrongCount: Long = 0L,
    val totalQuestions: Long = 20L,
    val accuracy: Long = 0L,
    val maxCombo: Long = 0L,
    val avgTimeMs: Long = 0L,
    val playedAtMs: Long = 0L,
    val dateLabel: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class WrongQuestion(
    @DocumentId val id: String = "",
    val userId: String = "",
    val studentId: String = "",
    val problemKey: String = "",
    val a: Long = 0L,
    val b: Long = 0L,
    val opSym: String = "+",
    val answer: Long = 0L,
    val wrongCount: Long = 1L,
    val correctStreak: Long = 0L,
    val lastWrongTs: Long = 0L,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    fun toMathProblem(): MathProblem = MathProblem(
        a = a.toInt(),
        b = b.toInt(),
        opSym = if (opSym == "+") "+" else "−",
        answer = answer.toInt()
    )
}

data class AppSettings(
    val activeStudentId: String = "",
    val soundEnabled: Boolean = true,
    val autoSubmitEnabled: Boolean = false,
    val strictCarryBorrowOnly: Boolean = true,
    val questionCount: Int = 20,
    val lastSyncMs: Long = 0L
)

data class TransferSummary(
    val exportedAtMs: Long,
    val studentCount: Int,
    val recordCount: Int,
    val wrongItemCount: Int
)

sealed interface SyncState {
    data object Idle : SyncState
    data object Syncing : SyncState
    data class Success(val message: String, val timestampMs: Long) : SyncState
    data class Error(val message: String) : SyncState
}

sealed interface UiState<out T> {
    data object Loading : UiState<Nothing>
    data class Success<T>(val data: T) : UiState<T>
    data class Error(val message: String) : UiState<Nothing>
}

const val MASTER_THRESHOLD = 3
