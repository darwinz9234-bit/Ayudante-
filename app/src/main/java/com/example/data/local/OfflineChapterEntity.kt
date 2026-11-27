package com.example.data.local

import androidx.room.Entity
import androidx.room.PrimaryKey

@Entity(tableName = "offline_chapters")
data class OfflineChapterEntity(
    @PrimaryKey val chapterId: String,
    val userId: String,
    val bookId: String,
    val bookTitle: String,
    val bookAuthor: String,
    val coverKey: String,
    val chapterNumber: Int,
    val title: String,
    val content: String,
    val localAudioPath: String?,
    val fileSizeBytes: Long,
    val durationSeconds: Long,
    val downloadedAtMillis: Long = System.currentTimeMillis()
)
