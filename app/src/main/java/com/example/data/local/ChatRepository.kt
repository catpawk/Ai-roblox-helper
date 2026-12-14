package com.example.data.local

import kotlinx.coroutines.flow.Flow

class ChatRepository(private val chatDao: ChatDao) {
    val sessions: Flow<List<ChatSessionEntity>> = chatDao.observeSessions()

    fun observeMessages(sessionId: Long): Flow<List<ChatMessageEntity>> =
        chatDao.observeMessages(sessionId)

    suspend fun createSession(title: String, modelName: String): Long {
        val now = System.currentTimeMillis()
        return chatDao.insertSession(
            ChatSessionEntity(
                title = title,
                modelName = modelName,
                createdAt = now,
                updatedAt = now
            )
        )
    }

    suspend fun ensureInitialSession(defaultModelName: String): Long {
        return createSession(title = "New On-Device Chat", modelName = defaultModelName)
    }

    suspend fun updateSessionMeta(sessionId: Long, title: String, modelName: String) {
        chatDao.updateSessionMeta(
            sessionId = sessionId,
            title = title,
            modelName = modelName,
            updatedAt = System.currentTimeMillis()
        )
    }

    suspend fun deleteSession(sessionId: Long) {
        chatDao.deleteSession(sessionId)
    }

    suspend fun appendMessage(message: ChatMessageEntity): Long {
        return chatDao.insertMessage(message)
    }

    suspend fun clearSessionMessages(sessionId: Long) {
        chatDao.clearMessages(sessionId)
    }
}
