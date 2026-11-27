package com.example.data.local

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase

@Database(
    entities = [OfflineChapterEntity::class],
    version = 1,
    exportSchema = false
)
abstract class VozLibroDatabase : RoomDatabase() {
    abstract fun offlineChapterDao(): OfflineChapterDao

    companion object {
        @Volatile
        private var INSTANCE: VozLibroDatabase? = null

        fun getInstance(context: Context): VozLibroDatabase {
            return INSTANCE ?: synchronized(this) {
                INSTANCE ?: Room.databaseBuilder(
                    context.applicationContext,
                    VozLibroDatabase::class.java,
                    "vozlibro_offline.db"
                ).build().also { INSTANCE = it }
            }
        }
    }
}
