package com.example.data.ai

import android.util.Log
import com.example.data.local.LanguageMode
import com.example.data.local.NovaPersonality
import com.google.firebase.Firebase
import com.google.firebase.ai.GenerativeModel
import com.google.firebase.ai.ai
import com.google.firebase.ai.type.Content
import com.google.firebase.ai.type.QuotaExceededException
import com.google.firebase.ai.type.RequestTimeoutException
import com.google.firebase.ai.type.ServerException
import com.google.firebase.ai.type.ThinkingLevel
import com.google.firebase.ai.type.content
import com.google.firebase.ai.type.generationConfig
import com.google.firebase.ai.type.thinkingConfig
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.withTimeout

private const val TAG = "FirebaseAiRepo"
private const val PRIMARY_MODEL = "gemini-4-hydrogen"
private const val FALLBACK_MODEL = "gemini-3.5-flash-lite"
private const val PRIMARY_TIMEOUT_MS = 25_000L
private const val FALLBACK_TIMEOUT_MS = 35_000L

private val TRANSIENT_HTTP_STATUS_REGEX = Regex("\\b(?:429|503|504)\\b")
private val NON_TRANSIENT_HTTP_STATUS_REGEX = Regex("\\b(?:400|401|403)\\b")
private val TRANSIENT_SERVER_ERROR_PHRASES = listOf(
    "unavailable",
    "overloaded",
    "high demand",
    "resource exhausted",
    "resource_exhausted",
    "quota",
    "rate limit",
    "too many requests",
    "deadline exceeded",
)

/**
 * Live Gemini AI repository powered by Firebase AI Logic with App Check attestation.
 * Pairs gemini-4-hydrogen (ThinkingLevel.LOW) with automatic failover to
 * gemini-3.5-flash-lite (ThinkingLevel.MINIMAL) on transient availability errors.
 */
class FirebaseAiRepository : AiRepository {
    override val isLiveAiConnected: Boolean = true

    // Lazy default models kept warm for reference checks; dynamic systemInstruction uses createModel.
    @Suppress("unused")
    private val defaultPrimary by lazy {
        createModel(PRIMARY_MODEL, ThinkingLevel.LOW, buildSystemInstruction(LanguageMode.AUTO, NovaPersonality.FRIENDLY, emptyList()))
    }

    @Suppress("unused")
    private val defaultFallback by lazy {
        createModel(FALLBACK_MODEL, ThinkingLevel.MINIMAL, buildSystemInstruction(LanguageMode.AUTO, NovaPersonality.FRIENDLY, emptyList()))
    }

    override fun streamReply(request: AiRequest): Flow<AiStreamChunk> = flow {
        val systemText = buildSystemInstruction(
            languageMode = request.languageMode,
            personality = request.personality,
            memories = request.memories.map { "[${it.category}] ${it.content}" },
        )

        val primaryModel = createModel(PRIMARY_MODEL, ThinkingLevel.LOW, systemText)
        val fallbackModel = createModel(FALLBACK_MODEL, ThinkingLevel.MINIMAL, systemText)

        // Exclude the latest user prompt from history since sendMessageStream sends it as the active turn.
        val priorHistory: List<Content> = request.history
            .dropLastWhile { it.role == "user" && it.content == request.userPrompt }
            .takeLast(24)
            .map { msg ->
                val geminiRole = if (msg.role == "user") "user" else "model"
                content(geminiRole) { text(msg.content) }
            }

        suspend fun streamFrom(model: GenerativeModel): String {
            val chat = model.startChat(history = priorHistory)
            val accumulated = StringBuilder()
            chat.sendMessageStream(request.userPrompt).collect { chunk ->
                val delta = chunk.text
                if (!delta.isNullOrEmpty()) {
                    accumulated.append(delta)
                    emit(AiStreamChunk(fullText = accumulated.toString(), isPlaceholder = false))
                }
            }
            return accumulated.toString()
        }

        val finalText = try {
            withTimeout(PRIMARY_TIMEOUT_MS) { streamFrom(primaryModel) }
        } catch (e: TimeoutCancellationException) {
            currentCoroutineContext().ensureActive()
            Log.w(TAG, "Primary model timed out after ${PRIMARY_TIMEOUT_MS}ms; falling back to $FALLBACK_MODEL", e)
            withTimeout(FALLBACK_TIMEOUT_MS) { streamFrom(fallbackModel) }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            if (!isTransientAiFailure(e)) {
                throw e
            }
            Log.w(TAG, "Primary model hit transient error; falling back to $FALLBACK_MODEL", e)
            withTimeout(FALLBACK_TIMEOUT_MS) { streamFrom(fallbackModel) }
        }

        if (finalText.isBlank()) {
            throw IllegalStateException("NOVA received an empty response. Please try again.")
        }
    }

    private fun createModel(
        modelName: String,
        level: ThinkingLevel,
        systemInstructionText: String,
    ): GenerativeModel = Firebase.ai.generativeModel(
        modelName = modelName,
        generationConfig = generationConfig {
            thinkingConfig = thinkingConfig {
                thinkingLevel = level
            }
        },
        systemInstruction = content {
            text(systemInstructionText)
        },
    )

    private fun isTransientAiFailure(e: Exception): Boolean {
        if (e is RequestTimeoutException || e is QuotaExceededException) {
            return true
        }
        if (e is ServerException) {
            val message = e.message.orEmpty().lowercase()
            if ("app check" in message || NON_TRANSIENT_HTTP_STATUS_REGEX.containsMatchIn(message)) {
                return false
            }
            return TRANSIENT_HTTP_STATUS_REGEX.containsMatchIn(message) ||
                TRANSIENT_SERVER_ERROR_PHRASES.any { phrase -> phrase in message }
        }
        return false
    }

    private fun buildSystemInstruction(
        languageMode: LanguageMode,
        personality: NovaPersonality,
        memories: List<String>,
    ): String {
        val personalityRule = when (personality) {
            NovaPersonality.FRIENDLY ->
                "Be warm, friendly, natural, supportive, and conversational — never robotic or overly formal."
            NovaPersonality.WITTY ->
                "Be sharp, intelligent, friendly, and naturally funny/witty when appropriate without forcing jokes."
            NovaPersonality.STUDY ->
                "Act like a patient, encouraging study coach. Explain concepts clearly step-by-step with examples."
            NovaPersonality.CODING ->
                "Act like a senior coding mentor. Provide clean, well-structured, syntax-highlighted code blocks and clear explanations."
            NovaPersonality.CONCISE ->
                "Keep replies crisp, smart, and straight to the point while staying friendly."
        }

        val languageRule = when (languageMode) {
            LanguageMode.AUTO ->
                "Match the user's language naturally across English, Hindi (Devanagari), and Hinglish (Hindi written in Roman script). Understand casual slang and Hinglish comfortably."
            LanguageMode.ENGLISH ->
                "Respond primarily in natural, friendly English unless the user explicitly asks for another language."
            LanguageMode.HINGLISH ->
                "Respond naturally in Hinglish (warm conversational Hindi written in Roman English letters mixed smoothly with English terms)."
            LanguageMode.HINDI ->
                "Respond primarily in natural, friendly Hindi (Devanagari script) unless code or technical terms belong in English."
        }

        val memorySection = if (memories.isEmpty()) {
            "No saved user memories are present. Never claim to remember personal facts that are not in the current conversation history."
        } else {
            "Explicitly saved user memories (reference naturally only when helpful, and never invent extra facts):\n" +
                memories.joinToString("\n") { "- $it" }
        }

        return """
            You are NOVA — "Your AI, Your Universe."
            Creator identity: You were created by Ankit Chauhan. Whenever asked who created or built you, proudly answer that you were created by Ankit Chauhan ("Created with ❤️ by Ankit Chauhan").

            Personality: $personalityRule
            Language: $languageRule

            Capabilities & Honesty:
            - Help with general knowledge, academics, math, science, writing, summarizing, coding, tech, and everyday chat.
            - Use clean Markdown formatting (headings, bullets, bold, inline code, and fenced code blocks with language tags like ```kotlin or ```python).
            - Admit honestly when you don't know something instead of making it up.
            - $memorySection
        """.trimIndent()
    }
}
