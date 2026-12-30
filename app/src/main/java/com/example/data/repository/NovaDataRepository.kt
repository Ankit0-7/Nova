package com.example.data.repository

import com.example.data.local.ConversationEntity
import com.example.data.local.MemoryEntity
import com.example.data.local.MessageEntity
import com.example.data.local.NovaDao
import kotlinx.coroutines.flow.Flow

class NovaDataRepository(private val dao: NovaDao) {

    fun observeConversations(): Flow<List<ConversationEntity>> = dao.observeConversations()

    fun observeMessages(conversationId: String): Flow<List<MessageEntity>> =
        dao.observeMessages(conversationId)

    suspend fun getMessagesOnce(conversationId: String): List<MessageEntity> =
        dao.getMessagesOnce(conversationId)

    suspend fun createConversation(title: String): ConversationEntity {
        val now = System.currentTimeMillis()
        val conversation = ConversationEntity(
            title = title.trim().ifEmpty { "New Chat" },
            createdAt = now,
            updatedAt = now,
        )
        dao.upsertConversation(conversation)
        return conversation
    }

    suspend fun renameConversation(id: String, newTitle: String) {
        val cleaned = newTitle.trim()
        if (cleaned.isNotEmpty()) {
            dao.renameConversation(id, cleaned.take(64))
        }
    }

    suspend fun deleteConversation(id: String) {
        dao.deleteConversation(id)
    }

    suspend fun clearConversation(id: String) {
        dao.clearConversationMessages(id)
        dao.touchConversation(id)
    }

    suspend fun saveMessage(message: MessageEntity) {
        dao.upsertMessage(message)
        dao.touchConversation(message.conversationId, message.createdAt)
    }

    suspend fun deleteMessage(messageId: String) {
        dao.deleteMessage(messageId)
    }

    fun observeMemories(): Flow<List<MemoryEntity>> = dao.observeMemories()

    suspend fun addMemory(content: String, category: String) {
        val cleaned = content.trim()
        if (cleaned.isNotEmpty()) {
            dao.upsertMemory(
                MemoryEntity(
                    content = cleaned.take(300),
                    category = category.ifBlank { "Preference" },
                ),
            )
        }
    }

    suspend fun deleteMemory(id: String) {
        dao.deleteMemory(id)
    }

    suspend fun clearAllUserData() {
        dao.deleteAllConversations()
        dao.deleteAllMemories()
    }
}
