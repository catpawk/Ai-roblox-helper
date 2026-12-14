package com.example.data.local

import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey

@Entity(tableName = "chat_sessions")
data class ChatSessionEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    val title: String,
    val modelName: String,
    val createdAt: Long = System.currentTimeMillis(),
    val updatedAt: Long = System.currentTimeMillis()
)

@Entity(
    tableName = "chat_messages",
    foreignKeys = [
        ForeignKey(
            entity = ChatSessionEntity::class,
            parentColumns = ["id"],
            childColumns = ["sessionId"],
            onDelete = ForeignKey.CASCADE
        )
    ],
    indices = [Index(value = ["sessionId"])]
)
data class ChatMessageEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    val sessionId: Long,
    val role: String, // "user" or "assistant"
    val content: String,
    val timestamp: Long = System.currentTimeMillis(),
    val tokensPerSecond: Float? = null,
    val ttftMs: Long? = null,
    val peakRamMb: Int? = null,
    val groundedSources: String? = null,
    val reasoningStageLabel: String? = null,
    val isError: Boolean = false
)

@Entity(
    tableName = "knowledge_articles",
    indices = [Index(value = ["title"], unique = true)]
)
data class KnowledgeArticleEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    val title: String,
    val category: String,
    val summary: String,
    val content: String,
    val sourceUrl: String,
    val isPreseeded: Boolean = false,
    val sizeBytes: Long = 0L,
    val updatedAt: Long = System.currentTimeMillis()
)

@Entity(tableName = "task_items")
data class TaskItemEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    val title: String,
    val details: String = "",
    val category: String = "General",
    val isCompleted: Boolean = false,
    val createdByAi: Boolean = false,
    val createdAt: Long = System.currentTimeMillis()
)

@Entity(
    tableName = "user_interests",
    indices = [Index(value = ["topicKey"], unique = true)]
)
data class UserInterestEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    val topicKey: String,
    val displayTopic: String,
    val category: String,
    val affinityScore: Int = 1,
    val interactionCount: Int = 1,
    val isDownloaded: Boolean = false,
    val downloadedArticleTitle: String? = null,
    val lastInteractedAt: Long = System.currentTimeMillis(),
    val lastSyncedAt: Long? = null
)
