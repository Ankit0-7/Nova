package com.example.data.ai

import com.example.data.local.LanguageMode
import com.example.data.local.MemoryEntity
import com.example.data.local.MessageEntity
import com.example.data.local.NovaPersonality
import kotlinx.coroutines.flow.Flow

data class AiRequest(
    val userPrompt: String,
    val history: List<MessageEntity>,
    val memories: List<MemoryEntity>,
    val languageMode: LanguageMode,
    val personality: NovaPersonality,
)

data class AiStreamChunk(
    val fullText: String,
    val isPlaceholder: Boolean,
)

/**
 * Single gateway for all AI generation in NOVA, backed by [FirebaseAiRepository].
 */
interface AiRepository {
    val isLiveAiConnected: Boolean
    fun streamReply(request: AiRequest): Flow<AiStreamChunk>
}
