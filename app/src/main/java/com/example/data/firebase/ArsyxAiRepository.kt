package com.example.data.firebase

import android.graphics.Bitmap
import android.util.Log
import com.example.data.model.ArsyxPersona
import com.example.data.model.ChatMessage
import com.google.firebase.Firebase
import com.google.firebase.ai.GenerativeModel
import com.google.firebase.ai.ai
import com.google.firebase.ai.type.Content
import com.google.firebase.ai.type.GenerativeBackend
import com.google.firebase.ai.type.ThinkingLevel
import com.google.firebase.ai.type.content
import com.google.firebase.ai.type.generationConfig
import com.google.firebase.ai.type.thinkingConfig
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.timeout
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import kotlin.time.Duration.Companion.milliseconds

class ArsyxAiRepository {

    private val companionModel by lazy { buildPrimaryModel(ArsyxPersona.COMPANION) }
    private val analystModel by lazy { buildPrimaryModel(ArsyxPersona.ANALYST) }
    private val creativeModel by lazy { buildPrimaryModel(ArsyxPersona.CREATIVE) }
    private val coachModel by lazy { buildPrimaryModel(ArsyxPersona.COACH) }

    private val companionFallbackModel by lazy { buildFallbackModel(ArsyxPersona.COMPANION) }
    private val analystFallbackModel by lazy { buildFallbackModel(ArsyxPersona.ANALYST) }
    private val creativeFallbackModel by lazy { buildFallbackModel(ArsyxPersona.CREATIVE) }
    private val coachFallbackModel by lazy { buildFallbackModel(ArsyxPersona.COACH) }

    private val titleModel by lazy {
        Firebase.ai(backend = GenerativeBackend.googleAI()).generativeModel(
            modelName = FAST_MODEL,
            generationConfig = generationConfig {
                maxOutputTokens = 32
                thinkingConfig = thinkingConfig {
                    thinkingLevel = ThinkingLevel.MINIMAL
                }
            }
        )
    }

    private fun buildPrimaryModel(persona: ArsyxPersona): GenerativeModel {
        val level = when (persona) {
            ArsyxPersona.ANALYST -> ThinkingLevel.MEDIUM
            ArsyxPersona.COMPANION,
            ArsyxPersona.CREATIVE,
            ArsyxPersona.COACH -> ThinkingLevel.LOW
        }
        return Firebase.ai(backend = GenerativeBackend.googleAI()).generativeModel(
            modelName = PRIMARY_MODEL,
            generationConfig = generationConfig {
                thinkingConfig = thinkingConfig {
                    thinkingLevel = level
                }
            },
            systemInstruction = content {
                text(persona.systemPrompt)
            }
        )
    }

    private fun buildFallbackModel(persona: ArsyxPersona): GenerativeModel =
        Firebase.ai(backend = GenerativeBackend.googleAI()).generativeModel(
            modelName = FAST_MODEL,
            generationConfig = generationConfig {
                thinkingConfig = thinkingConfig {
                    thinkingLevel = ThinkingLevel.LOW
                }
            },
            systemInstruction = content {
                text(persona.systemPrompt)
            }
        )

    private fun primaryModelFor(persona: ArsyxPersona): GenerativeModel = when (persona) {
        ArsyxPersona.COMPANION -> companionModel
        ArsyxPersona.ANALYST -> analystModel
        ArsyxPersona.CREATIVE -> creativeModel
        ArsyxPersona.COACH -> coachModel
    }

    private fun fallbackModelFor(persona: ArsyxPersona): GenerativeModel = when (persona) {
        ArsyxPersona.COMPANION -> companionFallbackModel
        ArsyxPersona.ANALYST -> analystFallbackModel
        ArsyxPersona.CREATIVE -> creativeFallbackModel
        ArsyxPersona.COACH -> coachFallbackModel
    }

    /**
     * Streams tokens from Firebase AI Logic off the main thread with per-chunk stall protection
     * and automatic unary Flash-Lite fallback if streaming stalls before emitting any output.
     */
    @OptIn(FlowPreview::class)
    fun streamReply(
        history: List<ChatMessage>,
        userPrompt: String,
        imageBitmap: Bitmap?,
        persona: ArsyxPersona
    ): Flow<String> = flow {
        val sdkHistory: List<Content> = history
            .filter { !it.isStreaming && !it.decryptionUnavailable && it.text.isNotBlank() }
            .takeLast(24)
            .map { msg ->
                content(role = if (msg.isUser) "user" else "model") {
                    text(msg.text)
                }
            }

        val inputContent = content("user") {
            if (imageBitmap != null) {
                image(imageBitmap)
            }
            text(userPrompt)
        }

        val accumulated = StringBuilder()
        var timedOutBeforeCompletion = false

        try {
            val chat = primaryModelFor(persona).startChat(history = sdkHistory)
            withTimeout(PRIMARY_TOTAL_TIMEOUT_MS) {
                chat.sendMessageStream(inputContent)
                    .timeout(CHUNK_IDLE_TIMEOUT_MS.milliseconds)
                    .collect { chunk ->
                        val chunkText = chunk.text.orEmpty()
                        if (chunkText.isNotEmpty()) {
                            accumulated.append(chunkText)
                            emit(accumulated.toString())
                        }
                    }
            }
        } catch (e: TimeoutCancellationException) {
            timedOutBeforeCompletion = true
            Log.w(
                TAG,
                "Primary stream timed out (accumulatedChars=${accumulated.length}): ${e.message}"
            )
            if (accumulated.isNotBlank()) {
                // Keep partial streamed response rather than discarding already-received text.
                return@flow
            }
        }

        if (accumulated.isBlank()) {
            // Fall back to unary fast Gemini 3.x Flash-Lite if primary stream stalled or returned empty.
            if (timedOutBeforeCompletion) {
                Log.i(TAG, "Falling back to $FAST_MODEL unary generation after primary stream stall.")
            }
            val fallbackChat = fallbackModelFor(persona).startChat(history = sdkHistory)
            val response = withTimeout(FALLBACK_TIMEOUT_MS) {
                fallbackChat.sendMessage(inputContent)
            }
            val fallbackText = response.text?.trim().orEmpty()
            if (fallbackText.isBlank()) {
                throw IllegalStateException("Arsyx AI returned an empty response.")
            }
            emit(fallbackText)
        }
    }.flowOn(Dispatchers.IO)

    suspend fun suggestShortTitle(firstPrompt: String): String = withContext(Dispatchers.IO) {
        try {
            withTimeout(TITLE_TIMEOUT_MS) {
                val response = titleModel.generateContent(
                    "Summarize this message into a crisp 3 to 5 word conversation title with no quotes or punctuation: $firstPrompt"
                )
                response.text?.trim()?.replace("\"", "")?.take(50)
                    ?.ifBlank { fallbackTitle(firstPrompt) }
                    ?: fallbackTitle(firstPrompt)
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.w(TAG, "Title suggestion fell back to local truncation: ${e.message}")
            fallbackTitle(firstPrompt)
        }
    }

    private fun fallbackTitle(prompt: String): String {
        val cleaned = prompt.trim().replace(Regex("\\s+"), " ")
        return if (cleaned.length <= 42) cleaned else "${cleaned.take(39)}…"
    }

    companion object {
        private const val TAG = "ArsyxAiRepository"
        private const val PRIMARY_MODEL = "gemini-3.8-flash"
        private const val FAST_MODEL = "gemini-3.5-flash-lite"
        private const val CHUNK_IDLE_TIMEOUT_MS = 30_000L
        private const val PRIMARY_TOTAL_TIMEOUT_MS = 45_000L
        private const val FALLBACK_TIMEOUT_MS = 30_000L
        private const val TITLE_TIMEOUT_MS = 15_000L
    }
}
