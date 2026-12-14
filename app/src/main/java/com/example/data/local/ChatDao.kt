package com.example.data.local

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import kotlinx.coroutines.flow.Flow

@Dao
interface ChatDao {
    @Query("SELECT * FROM chat_sessions ORDER BY updatedAt DESC")
    fun observeSessions(): Flow<List<ChatSessionEntity>>

    @Query("SELECT * FROM chat_messages WHERE sessionId = :sessionId ORDER BY timestamp ASC, id ASC")
    fun observeMessages(sessionId: Long): Flow<List<ChatMessageEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertSession(session: ChatSessionEntity): Long

    @Query("UPDATE chat_sessions SET title = :title, modelName = :modelName, updatedAt = :updatedAt WHERE id = :sessionId")
    suspend fun updateSessionMeta(sessionId: Long, title: String, modelName: String, updatedAt: Long)

    @Query("DELETE FROM chat_sessions WHERE id = :sessionId")
    suspend fun deleteSession(sessionId: Long)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertMessage(message: ChatMessageEntity): Long

    @Query("DELETE FROM chat_messages WHERE sessionId = :sessionId")
    suspend fun clearMessages(sessionId: Long)

    @Query("SELECT COUNT(*) FROM chat_sessions")
    suspend fun getSessionCount(): Int
}

@Dao
interface KnowledgeDao {
    @Query("SELECT * FROM knowledge_articles ORDER BY isPreseeded ASC, updatedAt DESC")
    fun observeAllArticles(): Flow<List<KnowledgeArticleEntity>>

    @Query("SELECT * FROM knowledge_articles")
    suspend fun getAllArticlesOnce(): List<KnowledgeArticleEntity>

    @Query("SELECT COALESCE(SUM(sizeBytes), 0) FROM knowledge_articles")
    fun observeTotalKnowledgeBytes(): Flow<Long>

    @Query("SELECT COUNT(*) FROM knowledge_articles")
    suspend fun countArticles(): Int

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertArticles(articles: List<KnowledgeArticleEntity>)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertArticle(article: KnowledgeArticleEntity): Long

    @Query("DELETE FROM knowledge_articles WHERE id = :id")
    suspend fun deleteArticleById(id: Long)

    @Query("DELETE FROM knowledge_articles WHERE isPreseeded = 0")
    suspend fun clearCachedWebArticles()
}

@Dao
interface TaskDao {
    @Query("SELECT * FROM task_items ORDER BY isCompleted ASC, createdAt DESC")
    fun observeTasks(): Flow<List<TaskItemEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertTask(task: TaskItemEntity): Long

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertTasks(tasks: List<TaskItemEntity>)

    @Query("UPDATE task_items SET isCompleted = :completed WHERE id = :id")
    suspend fun setCompleted(id: Long, completed: Boolean)

    @Query("DELETE FROM task_items WHERE id = :id")
    suspend fun deleteTask(id: Long)

    @Query("DELETE FROM task_items WHERE isCompleted = 1")
    suspend fun clearCompleted()
}

@Dao
interface UserInterestDao {
    @Query("SELECT * FROM user_interests ORDER BY affinityScore DESC, lastInteractedAt DESC")
    fun observeTopInterests(): Flow<List<UserInterestEntity>>

    @Query("SELECT * FROM user_interests ORDER BY affinityScore DESC, lastInteractedAt DESC LIMIT :limit")
    suspend fun getTopInterestsOnce(limit: Int = 20): List<UserInterestEntity>

    @Query("SELECT * FROM user_interests WHERE topicKey = :topicKey LIMIT 1")
    suspend fun findByTopicKey(topicKey: String): UserInterestEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertInterest(interest: UserInterestEntity): Long

    @Query(
        "UPDATE user_interests SET isDownloaded = 1, downloadedArticleTitle = :articleTitle, lastSyncedAt = :syncedAt WHERE id = :id"
    )
    suspend fun markDownloaded(id: Long, articleTitle: String, syncedAt: Long)

    @Query("DELETE FROM user_interests WHERE id = :id")
    suspend fun deleteInterest(id: Long)

    @Query("DELETE FROM user_interests")
    suspend fun clearAllInterests()
}
