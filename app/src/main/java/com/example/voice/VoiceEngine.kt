package com.example.voice

import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import android.util.Log
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.util.Locale
import java.util.UUID

sealed interface VoiceListeningState {
    data object Idle : VoiceListeningState
    data class Listening(
        val partialTranscript: String = "",
        val rmsLevel: Float = 0f
    ) : VoiceListeningState
    data class Error(val message: String) : VoiceListeningState
}

/**
 * Coordinates Android SpeechRecognizer for hands-free voice capture
 * and TextToSpeech for natural, low-latency spoken replies.
 */
class VoiceEngine(context: Context) {

    private val appContext = context.applicationContext
    private val mainHandler = Handler(Looper.getMainLooper())

    private var speechRecognizer: SpeechRecognizer? = null
    private var textToSpeech: TextToSpeech? = null
    private var ttsReady = false
    private var ttsInitFailed = false
    private var activeUtteranceCount = 0
    private var pendingFreshSpeech: Pair<String, String?>? = null

    private var lastPartialTranscript: String = ""
    private var sessionDeliveredResult = false
    private var busyRetryScheduled = false

    private val _listeningState = MutableStateFlow<VoiceListeningState>(VoiceListeningState.Idle)
    val listeningState: StateFlow<VoiceListeningState> = _listeningState.asStateFlow()

    private val _isSpeaking = MutableStateFlow(false)
    val isSpeaking: StateFlow<Boolean> = _isSpeaking.asStateFlow()

    private val _speakingMessageId = MutableStateFlow<String?>(null)
    val speakingMessageId: StateFlow<String?> = _speakingMessageId.asStateFlow()

    private val _speechRate = MutableStateFlow(DEFAULT_SPEECH_RATE)
    val speechRate: StateFlow<Float> = _speechRate.asStateFlow()

    private val _isTtsReady = MutableStateFlow(false)
    val isTtsReady: StateFlow<Boolean> = _isTtsReady.asStateFlow()

    private var onFinalTranscript: ((String) -> Unit)? = null
    private var onListeningFailed: ((String) -> Unit)? = null
    private var onAllSpeechCompleted: (() -> Unit)? = null
    private var onTtsError: ((String) -> Unit)? = null

    init {
        initTts()
    }

    private fun initTts() {
        try {
            textToSpeech = TextToSpeech(appContext) { status ->
                mainHandler.post {
                    if (status == TextToSpeech.SUCCESS) {
                        val tts = textToSpeech ?: return@post
                        val result = tts.setLanguage(Locale.getDefault())
                        if (result == TextToSpeech.LANG_MISSING_DATA ||
                            result == TextToSpeech.LANG_NOT_SUPPORTED
                        ) {
                            val usResult = tts.setLanguage(Locale.US)
                            if (usResult == TextToSpeech.LANG_MISSING_DATA ||
                                usResult == TextToSpeech.LANG_NOT_SUPPORTED
                            ) {
                                Log.w(TAG, "No supported TTS language available.")
                            }
                        }
                        tts.setSpeechRate(_speechRate.value)
                        tts.setPitch(1.0f)
                        tts.setOnUtteranceProgressListener(object : UtteranceProgressListener() {
                            override fun onStart(utteranceId: String?) {
                                mainHandler.post {
                                    _isSpeaking.value = true
                                }
                            }

                            override fun onDone(utteranceId: String?) {
                                mainHandler.post {
                                    activeUtteranceCount = (activeUtteranceCount - 1).coerceAtLeast(0)
                                    if (activeUtteranceCount == 0) {
                                        _isSpeaking.value = false
                                        _speakingMessageId.value = null
                                        onAllSpeechCompleted?.invoke()
                                    }
                                }
                            }

                            @Deprecated("Deprecated in Java")
                            override fun onError(utteranceId: String?) {
                                handleUtteranceError()
                            }

                            override fun onError(utteranceId: String?, errorCode: Int) {
                                handleUtteranceError()
                            }

                            private fun handleUtteranceError() {
                                mainHandler.post {
                                    activeUtteranceCount = (activeUtteranceCount - 1).coerceAtLeast(0)
                                    if (activeUtteranceCount == 0) {
                                        _isSpeaking.value = false
                                        _speakingMessageId.value = null
                                        onAllSpeechCompleted?.invoke()
                                    }
                                }
                            }
                        })
                        ttsReady = true
                        ttsInitFailed = false
                        _isTtsReady.value = true

                        val queued = pendingFreshSpeech
                        pendingFreshSpeech = null
                        if (queued != null) {
                            speakFreshInternal(queued.first, queued.second)
                        }
                    } else {
                        ttsInitFailed = true
                        _isTtsReady.value = false
                        Log.w(TAG, "TextToSpeech initialization failed with status=$status")
                        val hadPending = pendingFreshSpeech != null
                        pendingFreshSpeech = null
                        if (hadPending) {
                            onTtsError?.invoke("Text-to-Speech engine is unavailable on this device.")
                        }
                    }
                }
            }
        } catch (e: Exception) {
            ttsInitFailed = true
            _isTtsReady.value = false
            Log.e(TAG, "Failed to create TextToSpeech engine", e)
        }
    }

    fun isSpeechRecognitionAvailable(): Boolean =
        SpeechRecognizer.isRecognitionAvailable(appContext)

    fun setOnAllSpeechCompletedListener(listener: (() -> Unit)?) {
        onAllSpeechCompleted = listener
    }

    fun setOnTtsErrorListener(listener: ((String) -> Unit)?) {
        onTtsError = listener
    }

    fun cycleSpeechRate(): Float {
        val current = _speechRate.value
        val idx = SPEECH_RATES.indexOfFirst { kotlin.math.abs(it - current) < 0.05f }
        val next = SPEECH_RATES[(idx + 1) % SPEECH_RATES.size]
        _speechRate.value = next
        mainHandler.post {
            textToSpeech?.setSpeechRate(next)
        }
        return next
    }

    fun startListening(
        onResult: (String) -> Unit,
        onError: (String) -> Unit = {}
    ) {
        mainHandler.post {
            if (!SpeechRecognizer.isRecognitionAvailable(appContext)) {
                val msg = "Speech recognition service is not available on this device."
                _listeningState.value = VoiceListeningState.Error(msg)
                onError(msg)
                return@post
            }

            stopSpeakingInternal()
            onFinalTranscript = onResult
            onListeningFailed = onError
            busyRetryScheduled = false
            startRecognizerSession()
        }
    }

    private fun startRecognizerSession() {
        lastPartialTranscript = ""
        sessionDeliveredResult = false

        try {
            speechRecognizer?.destroy()
            speechRecognizer = SpeechRecognizer.createSpeechRecognizer(appContext).apply {
                setRecognitionListener(createRecognitionListener())
            }

            val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
                putExtra(
                    RecognizerIntent.EXTRA_LANGUAGE_MODEL,
                    RecognizerIntent.LANGUAGE_MODEL_FREE_FORM
                )
                putExtra(RecognizerIntent.EXTRA_LANGUAGE, Locale.getDefault().toLanguageTag())
                putExtra(RecognizerIntent.EXTRA_CALLING_PACKAGE, appContext.packageName)
                putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, true)
                putExtra(RecognizerIntent.EXTRA_MAX_RESULTS, 1)
                putExtra(RecognizerIntent.EXTRA_SPEECH_INPUT_COMPLETE_SILENCE_LENGTH_MILLIS, 1800L)
                putExtra(
                    RecognizerIntent.EXTRA_SPEECH_INPUT_POSSIBLY_COMPLETE_SILENCE_LENGTH_MILLIS,
                    1500L
                )
            }

            _listeningState.value = VoiceListeningState.Listening()
            speechRecognizer?.startListening(intent)
        } catch (e: Exception) {
            Log.e(TAG, "Failed to start SpeechRecognizer", e)
            val msg = e.localizedMessage ?: "Unable to start microphone listener."
            _listeningState.value = VoiceListeningState.Error(msg)
            onListeningFailed?.invoke(msg)
        }
    }

    fun stopListening() {
        mainHandler.post {
            busyRetryScheduled = false
            try {
                speechRecognizer?.stopListening()
                speechRecognizer?.cancel()
            } catch (e: Exception) {
                Log.w(TAG, "Ignoring stopListening exception: ${e.message}")
            }
            _listeningState.value = VoiceListeningState.Idle
        }
    }

    fun speakFresh(text: String, messageId: String? = null) {
        val cleaned = sanitizeForSpeech(text)
        if (cleaned.isBlank()) return
        mainHandler.post {
            if (ttsInitFailed) {
                onTtsError?.invoke("Text-to-Speech engine is unavailable on this device.")
                return@post
            }
            if (!ttsReady) {
                pendingFreshSpeech = cleaned to messageId
                return@post
            }
            speakFreshInternal(cleaned, messageId)
        }
    }

    private fun speakFreshInternal(cleanedText: String, messageId: String?) {
        val chunks = chunkForSpeech(cleanedText)
        if (chunks.isEmpty()) return
        activeUtteranceCount = chunks.size
        _isSpeaking.value = true
        _speakingMessageId.value = messageId
        chunks.forEachIndexed { index, chunk ->
            val queueMode = if (index == 0) TextToSpeech.QUEUE_FLUSH else TextToSpeech.QUEUE_ADD
            textToSpeech?.speak(chunk, queueMode, null, UUID.randomUUID().toString())
        }
    }

    fun enqueueSentence(sentence: String, messageId: String? = null) {
        val cleaned = sanitizeForSpeech(sentence)
        if (cleaned.isBlank() || !ttsReady) return
        mainHandler.post {
            val chunks = chunkForSpeech(cleaned)
            if (chunks.isEmpty()) return@post
            activeUtteranceCount += chunks.size
            _isSpeaking.value = true
            if (messageId != null) {
                _speakingMessageId.value = messageId
            }
            chunks.forEach { chunk ->
                textToSpeech?.speak(chunk, TextToSpeech.QUEUE_ADD, null, UUID.randomUUID().toString())
            }
        }
    }

    fun stopSpeaking() {
        mainHandler.post {
            stopSpeakingInternal()
        }
    }

    private fun stopSpeakingInternal() {
        pendingFreshSpeech = null
        activeUtteranceCount = 0
        _isSpeaking.value = false
        _speakingMessageId.value = null
        textToSpeech?.stop()
    }

    private fun createRecognitionListener() = object : RecognitionListener {
        override fun onReadyForSpeech(params: Bundle?) {
            _listeningState.value = VoiceListeningState.Listening()
        }

        override fun onBeginningOfSpeech() = Unit

        override fun onRmsChanged(rmsdB: Float) {
            val current = _listeningState.value
            if (current is VoiceListeningState.Listening) {
                val normalized = ((rmsdB + 2f) / 12f).coerceIn(0f, 1f)
                _listeningState.value = current.copy(rmsLevel = normalized)
            }
        }

        override fun onBufferReceived(buffer: ByteArray?) = Unit

        override fun onEndOfSpeech() = Unit

        override fun onError(error: Int) {
            if (sessionDeliveredResult) return

            // If partial recognition already captured words before a trailing timeout/no-match,
            // deliver the captured transcript rather than discarding the user's speech.
            if ((error == SpeechRecognizer.ERROR_NO_MATCH ||
                    error == SpeechRecognizer.ERROR_SPEECH_TIMEOUT) &&
                lastPartialTranscript.isNotBlank()
            ) {
                sessionDeliveredResult = true
                val recovered = lastPartialTranscript
                lastPartialTranscript = ""
                _listeningState.value = VoiceListeningState.Idle
                onFinalTranscript?.invoke(recovered)
                return
            }

            if (error == SpeechRecognizer.ERROR_RECOGNIZER_BUSY && !busyRetryScheduled) {
                busyRetryScheduled = true
                mainHandler.postDelayed({
                    if (!sessionDeliveredResult) {
                        startRecognizerSession()
                    }
                }, 350L)
                return
            }

            sessionDeliveredResult = true
            val message = when (error) {
                SpeechRecognizer.ERROR_AUDIO -> "Audio recording error."
                SpeechRecognizer.ERROR_INSUFFICIENT_PERMISSIONS -> "Microphone permission is required."
                SpeechRecognizer.ERROR_NETWORK, SpeechRecognizer.ERROR_NETWORK_TIMEOUT ->
                    "Voice recognition needs a network connection."
                SpeechRecognizer.ERROR_NO_MATCH -> "Didn't catch that. Try speaking clearly."
                SpeechRecognizer.ERROR_SPEECH_TIMEOUT -> "No speech detected."
                SpeechRecognizer.ERROR_RECOGNIZER_BUSY -> "Speech recognizer was busy. Please try again."
                else -> "Voice recognition interrupted ($error)."
            }
            _listeningState.value = VoiceListeningState.Error(message)
            onListeningFailed?.invoke(message)
        }

        override fun onResults(results: Bundle?) {
            if (sessionDeliveredResult) return
            sessionDeliveredResult = true
            val matches = results?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
            val transcript = matches?.firstOrNull()?.trim().orEmpty()
                .ifBlank { lastPartialTranscript }
            lastPartialTranscript = ""
            _listeningState.value = VoiceListeningState.Idle
            if (transcript.isNotBlank()) {
                onFinalTranscript?.invoke(transcript)
            } else {
                onListeningFailed?.invoke("No speech detected.")
            }
        }

        override fun onPartialResults(partialResults: Bundle?) {
            val matches = partialResults?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
            val partial = matches?.firstOrNull()?.trim().orEmpty()
            if (partial.isNotBlank()) {
                lastPartialTranscript = partial
                val current = _listeningState.value
                val rms = (current as? VoiceListeningState.Listening)?.rmsLevel ?: 0.3f
                _listeningState.value = VoiceListeningState.Listening(
                    partialTranscript = partial,
                    rmsLevel = rms
                )
            }
        }

        override fun onEvent(eventType: Int, params: Bundle?) = Unit
    }

    fun release() {
        mainHandler.post {
            mainHandler.removeCallbacksAndMessages(null)
            pendingFreshSpeech = null
            onAllSpeechCompleted = null
            onFinalTranscript = null
            onListeningFailed = null
            onTtsError = null
            speechRecognizer?.destroy()
            speechRecognizer = null
            textToSpeech?.stop()
            textToSpeech?.shutdown()
            textToSpeech = null
        }
    }

    companion object {
        private const val TAG = "VoiceEngine"
        private const val DEFAULT_SPEECH_RATE = 1.02f
        private val SPEECH_RATES = listOf(1.02f, 1.25f, 1.45f, 0.85f)
        private const val MAX_TTS_CHUNK_CHARS = 3200

        fun sanitizeForSpeech(raw: String): String {
            return raw
                .replace(Regex("```[\\s\\S]*?```"), " code snippet ")
                .replace(Regex("https?://\\S+"), " link ")
                .replace(Regex("(?m)^\\s*[•\\-*]+\\s+"), "")
                .replace(Regex("[*_`#>]"), "")
                .replace(Regex("\\s+"), " ")
                .trim()
        }

        fun chunkForSpeech(cleanedText: String, maxChunkLength: Int = MAX_TTS_CHUNK_CHARS): List<String> {
            val trimmed = cleanedText.trim()
            if (trimmed.isEmpty()) return emptyList()
            if (trimmed.length <= maxChunkLength) return listOf(trimmed)

            val chunks = mutableListOf<String>()
            var start = 0
            while (start < trimmed.length) {
                val endLimit = (start + maxChunkLength).coerceAtMost(trimmed.length)
                if (endLimit == trimmed.length) {
                    chunks.add(trimmed.substring(start).trim())
                    break
                }
                val window = trimmed.substring(start, endLimit)
                val sentenceCut = maxOf(
                    window.lastIndexOf(". "),
                    window.lastIndexOf("! "),
                    window.lastIndexOf("? ")
                )
                val splitOffset = when {
                    sentenceCut > maxChunkLength / 3 -> sentenceCut + 1
                    else -> {
                        val spaceCut = window.lastIndexOf(' ')
                        if (spaceCut > maxChunkLength / 3) spaceCut else maxChunkLength
                    }
                }
                val piece = trimmed.substring(start, start + splitOffset).trim()
                if (piece.isNotEmpty()) {
                    chunks.add(piece)
                }
                start += splitOffset
                while (start < trimmed.length && trimmed[start].isWhitespace()) {
                    start++
                }
            }
            return chunks
        }
    }
}
