package com.example.data.local

import android.content.Context
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.example.model.AppSettings
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

private val Context.mathSettingsDataStore by preferencesDataStore(name = "math_sprint_prefs")

class SettingsStore(private val context: Context) {
    private val keySignedInAccountId = stringPreferencesKey("signed_in_account_id")
    private val keySound = booleanPreferencesKey("sound_enabled")
    private val keyAutoSubmit = booleanPreferencesKey("auto_submit_enabled")
    private val keyStrictCarry = booleanPreferencesKey("strict_carry_borrow")
    private val keyQuestionCount = intPreferencesKey("question_count")

    private fun keyActiveStudent(uid: String) = stringPreferencesKey("active_student_$uid")
    private fun keyLastBackup(uid: String) = longPreferencesKey("last_backup_$uid")

    fun observeSignedInAccountId(): Flow<String?> =
        context.mathSettingsDataStore.data.map { prefs ->
            prefs[keySignedInAccountId]?.takeIf { it.isNotBlank() }
        }

    suspend fun setSignedInAccountId(accountId: String?) {
        context.mathSettingsDataStore.edit { prefs ->
            if (accountId.isNullOrBlank()) {
                prefs.remove(keySignedInAccountId)
            } else {
                prefs[keySignedInAccountId] = accountId
            }
        }
    }

    fun observeSettings(uid: String): Flow<AppSettings> =
        context.mathSettingsDataStore.data.map { prefs ->
            AppSettings(
                activeStudentId = prefs[keyActiveStudent(uid)] ?: "",
                soundEnabled = prefs[keySound] ?: true,
                autoSubmitEnabled = prefs[keyAutoSubmit] ?: false,
                strictCarryBorrowOnly = prefs[keyStrictCarry] ?: true,
                questionCount = (prefs[keyQuestionCount] ?: 20).coerceIn(10, 30),
                lastBackupMs = prefs[keyLastBackup(uid)] ?: 0L
            )
        }

    suspend fun setActiveStudent(uid: String, studentId: String) {
        context.mathSettingsDataStore.edit { it[keyActiveStudent(uid)] = studentId }
    }

    suspend fun setSoundEnabled(enabled: Boolean) {
        context.mathSettingsDataStore.edit { it[keySound] = enabled }
    }

    suspend fun setAutoSubmitEnabled(enabled: Boolean) {
        context.mathSettingsDataStore.edit { it[keyAutoSubmit] = enabled }
    }

    suspend fun setStrictCarryBorrowOnly(strict: Boolean) {
        context.mathSettingsDataStore.edit { it[keyStrictCarry] = strict }
    }

    suspend fun setQuestionCount(count: Int) {
        context.mathSettingsDataStore.edit { it[keyQuestionCount] = count.coerceIn(10, 30) }
    }

    suspend fun setLastBackupMs(uid: String, ts: Long) {
        context.mathSettingsDataStore.edit { it[keyLastBackup(uid)] = ts }
    }
}
