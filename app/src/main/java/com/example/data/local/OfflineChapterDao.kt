package com.example.data.local

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import kotlinx.coroutines.flow.Flow

@Dao
interface OfflineChapterDao {
    @Query("SELECT * FROM offline_chapters WHERE userId = :userId ORDER BY downloadedAtMillis DESC")
    fun observeAllForUser(userId: String): Flow<List<OfflineChapterEntity>>

    @Query("SELECT * FROM offline_chapters WHERE userId = :userId AND bookId = :bookId ORDER BY chapterNumber ASC")
    fun observeForBook(userId: String, bookId: String): Flow<List<OfflineChapterEntity>>

    @Query("SELECT * FROM offline_chapters WHERE userId = :userId AND chapterId = :chapterId LIMIT 1")
    suspend fun getById(userId: String, chapterId: String): OfflineChapterEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(entity: OfflineChapterEntity)

    @Query("DELETE FROM offline_chapters WHERE userId = :userId AND chapterId = :chapterId")
    suspend fun deleteById(userId: String, chapterId: String)

    @Query("DELETE FROM offline_chapters WHERE userId = :userId AND bookId = :bookId")
    suspend fun deleteByBook(userId: String, bookId: String)

    @Query("SELECT * FROM offline_chapters")
    suspend fun getAllEntries(): List<OfflineChapterEntity>

    @Query("DELETE FROM offline_chapters WHERE userId != :activeUserId")
    suspend fun deleteByUserNotEqual(activeUserId: String): Int

    @Query("DELETE FROM offline_chapters WHERE userId = :userId")
    suspend fun deleteAllForUser(userId: String)
}
