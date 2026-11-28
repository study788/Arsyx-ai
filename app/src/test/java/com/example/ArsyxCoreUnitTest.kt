package com.example

import com.example.data.model.ArsyxPersona
import com.example.data.model.ChatMessage
import com.example.security.CryptoManager
import com.example.voice.VoiceEngine
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ArsyxCoreUnitTest {

    @Test
    fun `persona enum falls back safely on unknown value`() {
        assertEquals(ArsyxPersona.ANALYST, ArsyxPersona.fromRaw("ANALYST"))
        assertEquals(ArsyxPersona.COMPANION, ArsyxPersona.fromRaw("UNKNOWN_MODE"))
        assertEquals(ArsyxPersona.COMPANION, ArsyxPersona.fromRaw(null))
    }

    @Test
    fun `chat message role helper identifies user vs model`() {
        val userMsg = ChatMessage(id = "1", conversationId = "c1", role = "user", text = "Hi")
        val modelMsg = ChatMessage(id = "2", conversationId = "c1", role = "model", text = "Hello")
        assertTrue(userMsg.isUser)
        assertFalse(modelMsg.isUser)
    }

    @Test
    fun `crypto manager rejects malformed ciphertext safely`() {
        val crypto = CryptoManager()
        val result = crypto.decrypt("uid_1", "malformed_payload", "uid_1:c1:m1")
        assertTrue(result is CryptoManager.DecryptedResult.Unavailable)
    }

    @Test
    fun `sanitizeForSpeech strips markdown code blocks and URLs`() {
        val raw = "**Hello** there! Check https://example.com/docs and:\n```kotlin\nprintln(1)\n```"
        val cleaned = VoiceEngine.sanitizeForSpeech(raw)
        assertEquals("Hello there! Check link and: code snippet", cleaned)
    }

    @Test
    fun `chunkForSpeech splits long responses cleanly under limit`() {
        val sentence = "Arsyx AI helps you organize your day smoothly. "
        val longText = sentence.repeat(100)
        val chunks = VoiceEngine.chunkForSpeech(longText, maxChunkLength = 200)
        assertTrue(chunks.size > 1)
        assertTrue(chunks.all { it.length <= 200 })
    }
}
