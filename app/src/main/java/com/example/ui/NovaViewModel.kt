package com.example.ui

import android.app.Application
import android.util.Log
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.ai.AiRepository
import com.example.data.ai.AiRequest
import com.example.data.ai.FirebaseAiRepository
import com.example.data.local.ConversationEntity
import com.example.data.local.LanguageMode
import com.example.data.local.MemoryEntity
import com.example.data.local.MessageEntity
import com.example.data.local.NovaDatabase
import com.example.data.local.NovaPersonality
import com.example.data.local.NovaSettings
import com.example.data.local.PreferencesRepository
import com.example.data.local.ThemeMode
import com.example.data.local.VoiceLocaleOption
import com.example.data.repository.NovaDataRepository
import com.example.voice.NovaVoiceController
import com.example.voice.VoiceUiState
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.Job
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.util.UUID

private const val TAG = "NovaViewModel"

enum class NovaScreen {
    CHAT,
    MEMORIES,
    SETTINGS,
    ABOUT,
}

data class StreamingState(
    val isGenerating: Boolean = false,
    val messageId: String? = null,
    val partialText: String = "",
    val conversationId: String? = null,
)

class NovaViewModel @JvmOverloads constructor(
    application: Application,
) : AndroidViewModel(application) {

    private val database = NovaDatabase.getInstance(application)
    private val dataRepository = NovaDataRepository(database.novaDao())
    private val preferencesRepository = PreferencesRepository(application)
    val aiRepository: AiRepository = FirebaseAiRepository()
    val voiceController = NovaVoiceController(application)

    private val _currentScreen = MutableStateFlow(NovaScreen.CHAT)
    val currentScreen: StateFlow<NovaScreen> = _currentScreen.asStateFlow()

    private val _activeConversationId = MutableStateFlow<String?>(null)
    val activeConversationId: StateFlow<String?> = _activeConversationId.asStateFlow()

    private val _streamingState = MutableStateFlow(StreamingState())
    val streamingState: StateFlow<StreamingState> = _streamingState.asStateFlow()

    private val _composerText = MutableStateFlow("")
    val composerText: StateFlow<String> = _composerText.asStateFlow()

    private val _snackbarEvents = MutableSharedFlow<String>(extraBufferCapacity = 4)
    val snackbarEvents: SharedFlow<String> = _snackbarEvents.asSharedFlow()

    private var generationJob: Job? = null

    val settings: StateFlow<NovaSettings> = preferencesRepository.settingsFlow
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5_000L),
            initialValue = NovaSettings(),
        )

    val conversations: StateFlow<List<ConversationEntity>> = dataRepository.observeConversations()
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5_000L),
            initialValue = emptyList(),
        )

    @OptIn(ExperimentalCoroutinesApi::class)
    val messages: StateFlow<List<MessageEntity>> = _activeConversationId
        .flatMapLatest { id ->
            if (id == null) flowOf(emptyList()) else dataRepository.observeMessages(id)
        }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5_000L),
            initialValue = emptyList(),
        )

    val memories: StateFlow<List<MemoryEntity>> = dataRepository.observeMemories()
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5_000L),
            initialValue = emptyList(),
        )

    val voiceState: StateFlow<VoiceUiState> = voiceController.state

    fun navigateTo(screen: NovaScreen) {
        _currentScreen.value = screen
    }

    fun navigateBack(): Boolean {
        return when (_currentScreen.value) {
            NovaScreen.ABOUT -> {
                _currentScreen.value = NovaScreen.SETTINGS
                true
            }
            NovaScreen.SETTINGS, NovaScreen.MEMORIES -> {
                _currentScreen.value = NovaScreen.CHAT
                true
            }
            NovaScreen.CHAT -> false
        }
    }

    fun updateComposerText(value: String) {
        _composerText.value = value
    }

    fun startNewChat() {
        stopGeneration(persistPartial = true)
        voiceController.stopSpeaking()
        _activeConversationId.value = null
        _composerText.value = ""
        _currentScreen.value = NovaScreen.CHAT
    }

    fun openConversation(conversationId: String) {
        stopGeneration(persistPartial = true)
        voiceController.stopSpeaking()
        _activeConversationId.value = conversationId
        _currentScreen.value = NovaScreen.CHAT
    }

    fun sendMessage(rawPrompt: String? = null) {
        val text = (rawPrompt ?: _composerText.value).trim()
        if (text.isEmpty() || _streamingState.value.isGenerating) return

        _composerText.value = ""
        _currentScreen.value = NovaScreen.CHAT
        voiceController.stopListening()

        viewModelScope.launch {
            try {
                val convId = _activeConversationId.value ?: run {
                    val created = dataRepository.createConversation(deriveTitle(text))
                    _activeConversationId.value = created.id
                    created.id
                }
                val userMsg = MessageEntity(
                    id = UUID.randomUUID().toString(),
                    conversationId = convId,
                    role = "user",
                    content = text,
                    createdAt = System.currentTimeMillis(),
                    isPlaceholder = false,
                )
                dataRepository.saveMessage(userMsg)
                generateReply(convId, text)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "Failed to send message", e)
                _snackbarEvents.tryEmit("Couldn't send message. Please try again.")
            }
        }
    }

    fun regenerateLastResponse() {
        if (_streamingState.value.isGenerating) return
        val convId = _activeConversationId.value ?: return

        viewModelScope.launch {
            try {
                val currentMessages = dataRepository.getMessagesOnce(convId)
                val lastUserMsg = currentMessages.lastOrNull { it.role == "user" } ?: return@launch
                val lastMsg = currentMessages.lastOrNull()
                if (lastMsg != null && lastMsg.role == "assistant") {
                    dataRepository.deleteMessage(lastMsg.id)
                }
                generateReply(convId, lastUserMsg.content)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "Failed to regenerate response", e)
                _snackbarEvents.tryEmit("Couldn't regenerate response.")
            }
        }
    }

    private fun generateReply(conversationId: String, userPrompt: String) {
        generationJob?.cancel()
        val assistantMsgId = UUID.randomUUID().toString()
        _streamingState.value = StreamingState(
            isGenerating = true,
            messageId = assistantMsgId,
            partialText = "",
            conversationId = conversationId,
        )

        generationJob = viewModelScope.launch {
            var lastText = ""
            var lastPlaceholder = !aiRepository.isLiveAiConnected
            try {
                val history = dataRepository.getMessagesOnce(conversationId)
                val currentSettings = settings.value
                val activeMemories = if (currentSettings.memoryEnabled) memories.value else emptyList()
                val request = AiRequest(
                    userPrompt = userPrompt,
                    history = history,
                    memories = activeMemories,
                    languageMode = currentSettings.languageMode,
                    personality = currentSettings.personality,
                )

                aiRepository.streamReply(request).collect { chunk ->
                    lastText = chunk.fullText
                    lastPlaceholder = chunk.isPlaceholder
                    _streamingState.value = StreamingState(
                        isGenerating = true,
                        messageId = assistantMsgId,
                        partialText = chunk.fullText,
                        conversationId = conversationId,
                    )
                }

                if (lastText.isNotBlank()) {
                    val assistantMsg = MessageEntity(
                        id = assistantMsgId,
                        conversationId = conversationId,
                        role = "assistant",
                        content = lastText,
                        createdAt = System.currentTimeMillis(),
                        isPlaceholder = lastPlaceholder,
                    )
                    dataRepository.saveMessage(assistantMsg)
                    if (currentSettings.autoSpeak) {
                        voiceController.speak(
                            messageId = assistantMsg.id,
                            rawText = assistantMsg.content,
                            localeOption = currentSettings.voiceLocale,
                            speechRate = currentSettings.speechRate,
                        )
                    }
                }
            } catch (e: TimeoutCancellationException) {
                Log.e(TAG, "AI generation timed out after fallback attempt", e)
                _snackbarEvents.tryEmit("NOVA took too long to respond. Please check your connection and try again.")
            } catch (e: CancellationException) {
                if (lastText.isNotBlank()) {
                    val partialMsg = MessageEntity(
                        id = assistantMsgId,
                        conversationId = conversationId,
                        role = "assistant",
                        content = lastText.trimEnd() + "\n\n*Generation stopped.*",
                        createdAt = System.currentTimeMillis(),
                        isPlaceholder = lastPlaceholder,
                    )
                    try {
                        dataRepository.saveMessage(partialMsg)
                    } catch (ignored: Exception) {
                        Log.w(TAG, "Could not save partial message after stop", ignored)
                    }
                }
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "AI generation failed", e)
                _snackbarEvents.tryEmit(e.localizedMessage ?: "Failed to generate response.")
            } finally {
                _streamingState.value = StreamingState()
            }
        }
    }

    fun stopGeneration(persistPartial: Boolean = true) {
        val current = _streamingState.value
        if (!current.isGenerating) return
        if (!persistPartial) {
            _streamingState.value = StreamingState()
        }
        generationJob?.cancel()
        generationJob = null
    }

    fun renameConversation(id: String, newTitle: String) {
        viewModelScope.launch {
            dataRepository.renameConversation(id, newTitle)
            _snackbarEvents.tryEmit("Conversation renamed.")
        }
    }

    fun deleteConversation(id: String) {
        viewModelScope.launch {
            if (_activeConversationId.value == id) {
                stopGeneration(persistPartial = false)
                _activeConversationId.value = null
            }
            dataRepository.deleteConversation(id)
            _snackbarEvents.tryEmit("Conversation deleted.")
        }
    }

    fun clearCurrentConversation() {
        val convId = _activeConversationId.value ?: return
        stopGeneration(persistPartial = false)
        voiceController.stopSpeaking()
        viewModelScope.launch {
            dataRepository.clearConversation(convId)
            _snackbarEvents.tryEmit("Conversation cleared.")
        }
    }

    fun addMemory(content: String, category: String) {
        viewModelScope.launch {
            if (content.isBlank()) {
                _snackbarEvents.tryEmit("Please enter a memory to save.")
                return@launch
            }
            dataRepository.addMemory(content, category)
            _snackbarEvents.tryEmit("Memory saved locally.")
        }
    }

    fun deleteMemory(id: String) {
        viewModelScope.launch {
            dataRepository.deleteMemory(id)
            _snackbarEvents.tryEmit("Memory deleted.")
        }
    }

    fun setThemeMode(mode: ThemeMode) {
        viewModelScope.launch { preferencesRepository.setThemeMode(mode) }
    }

    fun setLanguageMode(mode: LanguageMode) {
        viewModelScope.launch { preferencesRepository.setLanguageMode(mode) }
    }

    fun setPersonality(personality: NovaPersonality) {
        viewModelScope.launch { preferencesRepository.setPersonality(personality) }
    }

    fun setAutoSpeak(enabled: Boolean) {
        viewModelScope.launch { preferencesRepository.setAutoSpeak(enabled) }
    }

    fun setSpeechRate(rate: Float) {
        viewModelScope.launch { preferencesRepository.setSpeechRate(rate) }
    }

    fun setVoiceLocale(locale: VoiceLocaleOption) {
        viewModelScope.launch { preferencesRepository.setVoiceLocale(locale) }
    }

    fun setMemoryEnabled(enabled: Boolean) {
        viewModelScope.launch { preferencesRepository.setMemoryEnabled(enabled) }
    }

    fun clearAllUserData() {
        stopGeneration(persistPartial = false)
        voiceController.stopSpeaking()
        voiceController.stopListening()
        viewModelScope.launch {
            dataRepository.clearAllUserData()
            preferencesRepository.resetAll()
            _activeConversationId.value = null
            _currentScreen.value = NovaScreen.CHAT
            _snackbarEvents.tryEmit("All local chats, memories, and settings cleared.")
        }
    }

    fun startVoiceInput() {
        voiceController.startListening(settings.value.voiceLocale) { spoken ->
            val current = _composerText.value
            _composerText.value = if (current.isBlank()) spoken else "$current $spoken"
        }
    }

    fun toggleSpeakMessage(messageId: String, content: String) {
        voiceController.speak(
            messageId = messageId,
            rawText = content,
            localeOption = settings.value.voiceLocale,
            speechRate = settings.value.speechRate,
        )
    }

    fun notifyMessage(message: String) {
        _snackbarEvents.tryEmit(message)
    }

    private fun deriveTitle(prompt: String): String {
        val cleaned = prompt.replace(Regex("\\s+"), " ").trim()
        return if (cleaned.length <= 36) cleaned else cleaned.take(36).trimEnd() + "…"
    }

    override fun onCleared() {
        super.onCleared()
        generationJob?.cancel()
        voiceController.release()
    }
}
