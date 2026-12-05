package com.example.data.local

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import kotlinx.coroutines.flow.Flow

@Dao
interface MathDao {

    // -------- Accounts --------
    @Query("SELECT * FROM accounts WHERE emailNormalized = :emailNormalized LIMIT 1")
    suspend fun getAccountByEmail(emailNormalized: String): LocalAccountEntity?

    @Query("SELECT * FROM accounts WHERE accountId = :accountId LIMIT 1")
    suspend fun getAccountById(accountId: String): LocalAccountEntity?

    @Query("SELECT * FROM accounts ORDER BY createdAtMs DESC")
    fun observeAccounts(): Flow<List<LocalAccountEntity>>

    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insertAccount(account: LocalAccountEntity)

    // -------- Students --------
    @Query("SELECT * FROM students WHERE ownerUid = :ownerUid ORDER BY updatedAtMs ASC")
    fun observeStudents(ownerUid: String): Flow<List<StudentEntity>>

    @Query("SELECT * FROM students WHERE ownerUid = :ownerUid")
    suspend fun getStudentsOnce(ownerUid: String): List<StudentEntity>

    @Query("SELECT * FROM students WHERE id = :id AND ownerUid = :ownerUid LIMIT 1")
    suspend fun getStudentById(ownerUid: String, id: String): StudentEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertStudent(student: StudentEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertStudents(students: List<StudentEntity>)

    @Query("DELETE FROM students WHERE id = :studentId AND ownerUid = :ownerUid")
    suspend fun deleteStudent(ownerUid: String, studentId: String)

    // -------- Records --------
    @Query("SELECT * FROM records WHERE ownerUid = :ownerUid AND studentId = :studentId ORDER BY playedAtMs DESC")
    fun observeRecordsForStudent(ownerUid: String, studentId: String): Flow<List<RecordEntity>>

    @Query("SELECT * FROM records WHERE ownerUid = :ownerUid ORDER BY playedAtMs DESC")
    fun observeAllRecords(ownerUid: String): Flow<List<RecordEntity>>

    @Query("SELECT * FROM records WHERE ownerUid = :ownerUid")
    suspend fun getAllRecordsOnce(ownerUid: String): List<RecordEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertRecord(record: RecordEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertRecords(records: List<RecordEntity>)

    @Query("DELETE FROM records WHERE ownerUid = :ownerUid AND studentId = :studentId")
    suspend fun clearRecordsForStudent(ownerUid: String, studentId: String)

    // -------- Wrongbook --------
    @Query("SELECT * FROM wrong_items WHERE ownerUid = :ownerUid AND studentId = :studentId ORDER BY lastWrongTs DESC")
    fun observeWrongItemsForStudent(ownerUid: String, studentId: String): Flow<List<WrongItemEntity>>

    @Query("SELECT * FROM wrong_items WHERE ownerUid = :ownerUid")
    suspend fun getAllWrongItemsOnce(ownerUid: String): List<WrongItemEntity>

    @Query("SELECT * FROM wrong_items WHERE id = :id AND ownerUid = :ownerUid LIMIT 1")
    suspend fun getWrongItemById(ownerUid: String, id: String): WrongItemEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertWrongItem(item: WrongItemEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertWrongItems(items: List<WrongItemEntity>)

    @Query("DELETE FROM wrong_items WHERE ownerUid = :ownerUid AND id = :itemId")
    suspend fun deleteWrongItem(ownerUid: String, itemId: String)

    @Query("DELETE FROM wrong_items WHERE ownerUid = :ownerUid AND id IN (:itemIds)")
    suspend fun deleteWrongItemsByIds(ownerUid: String, itemIds: List<String>)

    @Query("DELETE FROM wrong_items WHERE ownerUid = :ownerUid AND studentId = :studentId")
    suspend fun clearWrongItemsForStudent(ownerUid: String, studentId: String)
}
