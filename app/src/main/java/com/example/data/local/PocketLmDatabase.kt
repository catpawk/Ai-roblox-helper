package com.example.data.local

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase

@Database(
    entities = [
        ChatSessionEntity::class,
        ChatMessageEntity::class,
        KnowledgeArticleEntity::class,
        TaskItemEntity::class,
        UserInterestEntity::class
    ],
    version = 4,
    exportSchema = false
)
abstract class PocketLmDatabase : RoomDatabase() {
    abstract fun chatDao(): ChatDao
    abstract fun knowledgeDao(): KnowledgeDao
    abstract fun taskDao(): TaskDao
    abstract fun userInterestDao(): UserInterestDao

    companion object {
        @Volatile
        private var INSTANCE: PocketLmDatabase? = null

        fun getInstance(context: Context): PocketLmDatabase {
            return INSTANCE ?: synchronized(this) {
                INSTANCE ?: Room.databaseBuilder(
                    context.applicationContext,
                    PocketLmDatabase::class.java,
                    "pocketlm.db"
                )
                    .fallbackToDestructiveMigration(dropAllTables = true)
                    .build()
                    .also { INSTANCE = it }
            }
        }
    }
}
