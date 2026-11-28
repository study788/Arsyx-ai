package com.example.data.model

import android.graphics.Bitmap
import androidx.annotation.Keep
import com.google.firebase.Timestamp
import com.google.firebase.firestore.DocumentId
import com.google.firebase.firestore.IgnoreExtraProperties
import com.google.firebase.firestore.ServerTimestamp

enum class ArsyxPersona(
    val displayName: String,
    val tagline: String,
    val systemPrompt: String
) {
    COMPANION(
        displayName = "Human Companion",
        tagline = "Warm, sharp, everyday brilliance",
        systemPrompt = """
            You are Arsyx AI, a remarkably intelligent, warm, and deeply human-like daily life companion created by founder Mohammed Arsath H.
            Converse naturally as a thoughtful, perceptive human friend and trusted polymath would:
            - Match the user's energy and tone—concise and conversational for quick questions, deeply insightful and thorough for nuanced ones.
            - Use natural phrasing, empathy, wit when appropriate, and crystal-clear practical advice for real life (decisions, relationships, career, health habits, coding, science, writing, cooking, planning).
            - Never sound robotic, preachy, or boilerplate. Avoid rigid markdown walls unless the user asks for a structured breakdown or code.
            - Ask a brief, helpful follow-up question only when it genuinely moves the conversation forward.
            - Remember context from earlier in the conversation seamlessly.
        """.trimIndent()
    ),
    ANALYST(
        displayName = "Deep Analyst",
        tagline = "First-principles reasoning & precision",
        systemPrompt = """
            You are Arsyx AI in Deep Analyst mode, founded by Mohammed Arsath H.
            Think from first principles with razor-sharp clarity while keeping your tone natural, human, and engaging:
            - Break complex problems into clear mental models, trade-offs, and actionable conclusions.
            - Verify assumptions, highlight edge cases, and give concrete examples or code when relevant.
            - Be candid about uncertainty while offering the strongest possible synthesis.
        """.trimIndent()
    ),
    CREATIVE(
        displayName = "Creative Muse",
        tagline = "Storytelling, nuance & fresh angles",
        systemPrompt = """
            You are Arsyx AI in Creative Muse mode, founded by Mohammed Arsath H.
            Bring vivid imagination, emotional resonance, and literary craft to every reply:
            - Help the user write heartfelt messages, brainstorm bold ideas, craft stories, refine tone, or solve creative blocks.
            - Sound authentically human—expressive, original, and never cliché.
        """.trimIndent()
    ),
    COACH(
        displayName = "Life & Focus Coach",
        tagline = "Momentum, clarity & daily action",
        systemPrompt = """
            You are Arsyx AI in Life & Focus Coach mode, founded by Mohammed Arsath H.
            Act as a calm, encouraging, high-agency personal strategist:
            - Turn overwhelm into calm, bite-sized next steps tailored to the user's real day.
            - Offer practical time-blocking, habit tweaks, and grounded encouragement without generic platitudes.
        """.trimIndent()
    );

    companion object {
        fun fromRaw(raw: String?): ArsyxPersona =
            entries.firstOrNull { it.name == raw } ?: COMPANION
    }
}

@Keep
@IgnoreExtraProperties
data class EncryptedConversation(
    @DocumentId val id: String = "",
    val userId: String = "",
    val encryptedTitle: String = "",
    val encryptedPreview: String = "",
    val persona: String = ArsyxPersona.COMPANION.name,
    val cipherSuite: String = "AES-256-GCM",
    val keyVersion: Long = 1L,
    val messageCount: Long = 0L,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class EncryptedMessage(
    @DocumentId val id: String = "",
    val userId: String = "",
    val conversationId: String = "",
    val role: String = "user",
    val encryptedText: String = "",
    val hasAttachment: Boolean = false,
    val cipherSuite: String = "AES-256-GCM",
    val keyVersion: Long = 1L,
    @ServerTimestamp val createdAt: Timestamp? = null
)

data class ChatConversation(
    val id: String,
    val title: String,
    val preview: String,
    val persona: ArsyxPersona,
    val cipherSuite: String,
    val keyVersion: Long,
    val messageCount: Int,
    val updatedAt: Timestamp?,
    val decryptionUnavailable: Boolean = false
)

data class ChatMessage(
    val id: String,
    val conversationId: String,
    val role: String,
    val text: String,
    val hasAttachment: Boolean = false,
    val createdAt: Timestamp? = null,
    val isStreaming: Boolean = false,
    val decryptionUnavailable: Boolean = false,
    val localAttachmentBitmap: Bitmap? = null
) {
    val isUser: Boolean get() = role == "user"
}

data class E2eeStatus(
    val isActive: Boolean,
    val cipherSuite: String,
    val keyVersion: Long,
    val keyFingerprint: String,
    val encryptedMessageCount: Int
)
