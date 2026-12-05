package com.example.model

import android.util.Base64
import org.json.JSONArray
import org.json.JSONObject
import java.nio.charset.StandardCharsets
import java.util.zip.CRC32

/**
 * Local offline export & import codec.
 * Generates a compact, copyable "MS20:..." transfer code (Base64URL-encoded JSON with CRC32 checksum)
 * so users can copy all student roster, score history, and wrongbook data on one device
 * and paste it directly on another device to link and merge records.
 */
object DataTransferCodec {
    private const val PREFIX = "MS20:"
    private const val SCHEMA_VERSION = 2
    private val VALID_ID_REGEX = Regex("^[a-zA-Z0-9_\\-]{1,128}$")

    data class TransferStudent(
        val id: String,
        val name: String,
        val grade: String,
        val avatarIndex: Long,
        val totalGames: Long,
        val bestScore: Long
    )

    data class TransferRecord(
        val id: String,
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
    )

    data class TransferWrongItem(
        val id: String,
        val studentId: String,
        val problemKey: String,
        val a: Long,
        val b: Long,
        val opSym: String,
        val answer: Long,
        val wrongCount: Long,
        val correctStreak: Long,
        val lastWrongTs: Long
    )

    data class TransferPayload(
        val exportedAtMs: Long,
        val students: List<TransferStudent>,
        val records: List<TransferRecord>,
        val wrongItems: List<TransferWrongItem>
    ) {
        fun summary(): TransferSummary = TransferSummary(
            exportedAtMs = exportedAtMs,
            studentCount = students.size,
            recordCount = records.size,
            wrongItemCount = wrongItems.size
        )
    }

    fun encode(
        students: List<StudentProfile>,
        records: List<ChallengeRecord>,
        wrongItems: List<WrongQuestion>,
        exportedAtMs: Long = System.currentTimeMillis()
    ): String {
        val root = JSONObject().apply {
            put("v", SCHEMA_VERSION)
            put("exportedAt", exportedAtMs)
            put("students", JSONArray().apply {
                students.forEach { s ->
                    put(JSONObject().apply {
                        put("id", s.id)
                        put("name", s.name)
                        put("grade", s.grade)
                        put("avatarIndex", s.avatarIndex)
                        put("totalGames", s.totalGames)
                        put("bestScore", s.bestScore)
                    })
                }
            })
            put("records", JSONArray().apply {
                records.forEach { r ->
                    put(JSONObject().apply {
                        put("id", r.id)
                        put("studentId", r.studentId)
                        put("difficulty", r.difficulty)
                        put("mode", r.mode)
                        put("score", r.score)
                        put("correctCount", r.correctCount)
                        put("wrongCount", r.wrongCount)
                        put("totalQuestions", r.totalQuestions)
                        put("accuracy", r.accuracy)
                        put("maxCombo", r.maxCombo)
                        put("avgTimeMs", r.avgTimeMs)
                        put("playedAtMs", r.playedAtMs)
                        put("dateLabel", r.dateLabel)
                    })
                }
            })
            put("wrongItems", JSONArray().apply {
                wrongItems.forEach { w ->
                    put(JSONObject().apply {
                        put("id", w.id)
                        put("studentId", w.studentId)
                        put("problemKey", w.problemKey)
                        put("a", w.a)
                        put("b", w.b)
                        put("opSym", w.opSym)
                        put("answer", w.answer)
                        put("wrongCount", w.wrongCount)
                        put("correctStreak", w.correctStreak)
                        put("lastWrongTs", w.lastWrongTs)
                    })
                }
            })
        }

        val jsonBytes = root.toString().toByteArray(StandardCharsets.UTF_8)
        val checksum = computeCrc32Hex(jsonBytes)
        val encodedBody = Base64.encodeToString(
            jsonBytes,
            Base64.URL_SAFE or Base64.NO_WRAP or Base64.NO_PADDING
        )
        return "$PREFIX$checksum:$encodedBody"
    }

    fun decode(rawInput: String): Result<TransferPayload> {
        return try {
            val trimmed = rawInput.trim().replace("\n", "").replace("\r", "").replace(" ", "")
            if (trimmed.isEmpty()) {
                return Result.failure(IllegalArgumentException("请先粘贴导出的数据内容"))
            }

            val jsonString = when {
                trimmed.startsWith(PREFIX) -> {
                    val rest = trimmed.removePrefix(PREFIX)
                    val colonIdx = rest.indexOf(':')
                    if (colonIdx <= 0 || colonIdx >= rest.length - 1) {
                        return Result.failure(IllegalArgumentException("数据码格式不完整，请确认已复制全部内容"))
                    }
                    val expectedChecksum = rest.substring(0, colonIdx)
                    val base64Body = rest.substring(colonIdx + 1)
                    val decodedBytes = Base64.decode(
                        base64Body,
                        Base64.URL_SAFE or Base64.NO_WRAP or Base64.NO_PADDING
                    )
                    val actualChecksum = computeCrc32Hex(decodedBytes)
                    if (!expectedChecksum.equals(actualChecksum, ignoreCase = true)) {
                        return Result.failure(IllegalArgumentException("数据校验失败：内容可能被截断或修改"))
                    }
                    String(decodedBytes, StandardCharsets.UTF_8)
                }
                rawInput.trim().startsWith("{") -> rawInput.trim()
                else -> return Result.failure(IllegalArgumentException("无法识别的格式，请粘贴以 MS20: 开头的数据码"))
            }

            val root = JSONObject(jsonString)
            val exportedAt = root.optLong("exportedAt", System.currentTimeMillis())

            val students = mutableListOf<TransferStudent>()
            val studentsArr = root.optJSONArray("students") ?: JSONArray()
            for (i in 0 until studentsArr.length()) {
                val obj = studentsArr.optJSONObject(i) ?: continue
                val id = sanitizeId(obj.optString("id"), "stu_import_$i")
                val name = obj.optString("name").trim().take(30)
                if (name.isEmpty()) continue
                students.add(
                    TransferStudent(
                        id = id,
                        name = name,
                        grade = obj.optString("grade", "").trim().take(20),
                        avatarIndex = obj.optLong("avatarIndex", 0L).coerceIn(0L, 7L),
                        totalGames = obj.optLong("totalGames", 0L).coerceIn(0L, 100000L),
                        bestScore = obj.optLong("bestScore", 0L).coerceIn(0L, 100L)
                    )
                )
            }

            val records = mutableListOf<TransferRecord>()
            val recordsArr = root.optJSONArray("records") ?: JSONArray()
            for (i in 0 until recordsArr.length()) {
                val obj = recordsArr.optJSONObject(i) ?: continue
                val id = sanitizeId(obj.optString("id"), "rec_import_${exportedAt}_$i")
                val studentId = sanitizeId(obj.optString("studentId"), "stu_default")
                val diff = Difficulty.fromId(obj.optString("difficulty")).id
                val mode = GameMode.fromId(obj.optString("mode")).id
                val score = obj.optLong("score", 0L).coerceIn(0L, 100L)
                val correct = obj.optLong("correctCount", 0L).coerceIn(0L, 200L)
                val wrong = obj.optLong("wrongCount", 0L).coerceIn(0L, 200L)
                val totalQ = obj.optLong("totalQuestions", (correct + wrong).coerceAtLeast(1L)).coerceIn(1L, 200L)
                val acc = obj.optLong("accuracy", score).coerceIn(0L, 100L)
                val combo = obj.optLong("maxCombo", 0L).coerceIn(0L, 200L)
                val avgMs = obj.optLong("avgTimeMs", 0L).coerceIn(0L, 60000L)
                val playedAt = obj.optLong("playedAtMs", System.currentTimeMillis()).coerceAtLeast(1L)
                val dateLabel = obj.optString("dateLabel", "2026-01-01").trim().ifEmpty { "2026-01-01" }.take(20)
                records.add(
                    TransferRecord(
                        id = id,
                        studentId = studentId,
                        difficulty = diff,
                        mode = mode,
                        score = score,
                        correctCount = correct,
                        wrongCount = wrong,
                        totalQuestions = totalQ,
                        accuracy = acc,
                        maxCombo = combo,
                        avgTimeMs = avgMs,
                        playedAtMs = playedAt,
                        dateLabel = dateLabel
                    )
                )
            }

            val wrongItems = mutableListOf<TransferWrongItem>()
            val wrongArr = root.optJSONArray("wrongItems") ?: JSONArray()
            for (i in 0 until wrongArr.length()) {
                val obj = wrongArr.optJSONObject(i) ?: continue
                val studentId = sanitizeId(obj.optString("studentId"), "stu_default")
                val a = obj.optLong("a", 0L).coerceIn(0L, 30L)
                val b = obj.optLong("b", 0L).coerceIn(0L, 30L)
                val rawOp = obj.optString("opSym", "+")
                val opSym = if (rawOp == "+") "+" else "−"
                val answer = obj.optLong("answer", if (opSym == "+") a + b else (a - b).coerceAtLeast(0L)).coerceIn(0L, 40L)
                val opCode = if (opSym == "+") "add" else "sub"
                val defaultItemId = "${studentId}_${opCode}_${a}_${b}"
                val id = sanitizeId(obj.optString("id"), defaultItemId)
                val problemKey = obj.optString("problemKey", "$a$opSym$b").trim().ifEmpty { "$a$opSym$b" }.take(20)
                val wrongCount = obj.optLong("wrongCount", 1L).coerceIn(1L, 9999L)
                val correctStreak = obj.optLong("correctStreak", 0L).coerceIn(0L, 10L)
                val lastWrongTs = obj.optLong("lastWrongTs", System.currentTimeMillis()).coerceAtLeast(1L)
                wrongItems.add(
                    TransferWrongItem(
                        id = id,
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
                )
            }

            if (students.isEmpty() && records.isEmpty() && wrongItems.isEmpty()) {
                return Result.failure(IllegalArgumentException("解析成功，但数据包中没有可导入的学员或记录"))
            }

            Result.success(
                TransferPayload(
                    exportedAtMs = exportedAt,
                    students = students,
                    records = records,
                    wrongItems = wrongItems
                )
            )
        } catch (e: Exception) {
            Result.failure(IllegalArgumentException("数据解析失败：${e.localizedMessage ?: "格式无效"}"))
        }
    }

    private fun sanitizeId(raw: String, fallback: String): String {
        val cleaned = raw.trim().replace(Regex("[^a-zA-Z0-9_\\-]"), "_").take(128)
        return if (VALID_ID_REGEX.matches(cleaned)) cleaned else fallback
    }

    private fun computeCrc32Hex(bytes: ByteArray): String {
        val crc = CRC32()
        crc.update(bytes)
        return crc.value.toString(16).padStart(8, '0')
    }
}
