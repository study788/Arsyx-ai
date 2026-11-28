package com.example.ui.viewmodel

import android.content.Context
import android.graphics.Bitmap
import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import androidx.lifecycle.viewModelScope
import com.example.R
import com.example.data.firebase.ArsyxAiRepository
import com.example.data.firebase.ConversationRepository
import com.example.data.model.ArsyxPersona
import com.example.data.model.ChatConversation
import com.example.data.model.ChatMessage
import com.example.data.model.E2eeStatus
import com.example.security.CryptoManager
import com.example.voice.VoiceEngine
import com.example.voice.VoiceListeningState
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.Job
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

sealed interface UiState<out T> {
    data object Loading : UiState<Nothing>
    data class Success<T>(val data: T) : UiState<T>
    data class Error(val message: String) : UiState<Nothing>
}

enum class LiveVoicePhase {
    OFF,
    LISTENING,
    THINKING,
    SPEAKING,
    PAUSED
}

@OptIn(ExperimentalCoroutinesApi::class)
class ArsyxChatViewModel(
    private val conversationRepo: ConversationRepository,
    private val aiRepo: ArsyxAiRepository,
    private val voiceEngine: VoiceEngine,
    private val currentUserId: String
) : ViewModel() {

    private val _activeConversationId = MutableStateFlow<String?>(null)
    val activeConversationId: StateFlow<String?> = _activeConversationId.asStateFlow()

    private val _selectedPersona = MutableStateFlow(ArsyxPersona.COMPANION)
    val selectedPersona: StateFlow<ArsyxPersona> = _selectedPersona.asStateFlow()

    private val _composerText = MutableStateFlow("")
    val composerText: StateFlow<String> = _composerText.asStateFlow()

    private val _attachedBitmap = MutableStateFlow<Bitmap?>(null)
    val attachedBitmap: StateFlow<Bitmap?> = _attachedBitmap.asStateFlow()

    private val _isGenerating = MutableStateFlow(false)
    val isGenerating: StateFlow<Boolean> = _isGenerating.asStateFlow()

    private val _streamingReply = MutableStateFlow<String?>(null)
    val streamingReply: StateFlow<String?> = _streamingReply.asStateFlow()

    private val _pendingUserMessage = MutableStateFlow<ChatMessage?>(null)
    val pendingUserMessage: StateFlow<ChatMessage?> = _pendingUserMessage.asStateFlow()

    private val _errorMessage = MutableStateFlow<String?>(null)
    val errorMessage: StateFlow<String?> = _errorMessage.asStateFlow()

    private val _canRetryLastTurn = MutableStateFlow(false)
    val canRetryLastTurn: StateFlow<Boolean> = _canRetryLastTurn.asStateFlow()

    private val _liveVoicePhase = MutableStateFlow(LiveVoicePhase.OFF)
    val liveVoicePhase: StateFlow<LiveVoicePhase> = _liveVoicePhase.asStateFlow()

    private val _liveLastReply = MutableStateFlow("")
    val liveLastReply: StateFlow<String> = _liveLastReply.asStateFlow()

    private val _liveLastPrompt = MutableStateFlow("")
    val liveLastPrompt: StateFlow<String> = _liveLastPrompt.asStateFlow()

    private val _autoSpeakReplies = MutableStateFlow(false)
    val autoSpeakReplies: StateFlow<Boolean> = _autoSpeakReplies.asStateFlow()

    private val _autoSendDictation = MutableStateFlow(true)
    val autoSendDictation: StateFlow<Boolean> = _autoSendDictation.asStateFlow()

    val listeningState: StateFlow<VoiceListeningState> = voiceEngine.listeningState
    val isSpeaking: StateFlow<Boolean> = voiceEngine.isSpeaking
    val speakingMessageId: StateFlow<String?> = voiceEngine.speakingMessageId
    val speechRate: StateFlow<Float> = voiceEngine.speechRate

    private var activeGenerationJob: Job? = null
    private var retryableTurn: RetryableTurn? = null

    private data class RetryableTurn(
        val conversationId: String,
        val historyBeforeUser: List<ChatMessage>,
        val promptText: String,
        val bitmap: Bitmap?,
        val persona: ArsyxPersona,
        val expectedModelMessageCount: Long,
        val isNewConversation: Boolean,
        val isLiveVoiceTurn: Boolean
    )

    val conversationsState: StateFlow<UiState<List<ChatConversation>>> =
        conversationRepo.observeConversations(currentUserId)
            .map<List<ChatConversation>, UiState<List<ChatConversation>>> { UiState.Success(it) }
            .catch { error ->
                val firestoreError = generateSequence(error) { it.cause }
                    .filterIsInstance<FirebaseFirestoreException>()
                    .firstOrNull()
                if (firestoreError == null && error is CancellationException) throw error
                val rootError = firestoreError ?: error
                Log.w(TAG, "Error observing conversations", rootError)
                emit(UiState.Error(rootError.localizedMessage ?: "Failed to load encrypted chats."))
            }
            .stateIn(
                scope = viewModelScope,
                started = SharingStarted.WhileSubscribed(5_000L),
                initialValue = UiState.Loading
            )

    val messagesState: StateFlow<UiState<List<ChatMessage>>> =
        _activeConversationId.flatMapLatest { convId ->
            if (convId == null) {
                flowOf(UiState.Success(emptyList()))
            } else {
                conversationRepo.observeMessages(currentUserId, convId)
                    .map<List<ChatMessage>, UiState<List<ChatMessage>>> { UiState.Success(it) }
                    .catch { error ->
                        val firestoreError = generateSequence(error) { it.cause }
                            .filterIsInstance<FirebaseFirestoreException>()
                            .firstOrNull()
                        if (firestoreError == null && error is CancellationException) throw error
                        val rootError = firestoreError ?: error
                        Log.w(TAG, "Error observing messages", rootError)
                        emit(UiState.Error(rootError.localizedMessage ?: "Failed to load messages."))
                    }
            }
        }.stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5_000L),
            initialValue = UiState.Success(emptyList())
        )

    init {
        voiceEngine.setOnAllSpeechCompletedListener {
            if (_liveVoicePhase.value == LiveVoicePhase.SPEAKING) {
                startLiveListeningTurn()
            }
        }
        voiceEngine.setOnTtsErrorListener { err ->
            _errorMessage.value = err
        }
    }

    fun getE2eeStatus(): E2eeStatus {
        val convList = (conversationsState.value as? UiState.Success)?.data.orEmpty()
        val totalMessages = convList.sumOf { it.messageCount }
        return E2eeStatus(
            isActive = conversationRepo.isEncryptionReady(currentUserId),
            cipherSuite = CryptoManager.CIPHER_SUITE,
            keyVersion = CryptoManager.KEY_VERSION,
            keyFingerprint = conversationRepo.getEncryptionFingerprint(currentUserId),
            encryptedMessageCount = totalMessages
        )
    }

    fun updateComposerText(text: String) {
        _composerText.value = text
    }

    fun attachBitmap(bitmap: Bitmap?) {
        _attachedBitmap.value = bitmap
    }

    fun dismissError() {
        _errorMessage.value = null
        _canRetryLastTurn.value = false
        retryableTurn = null
    }

    fun retryLastTurn() {
        val turn = retryableTurn ?: return
        if (_isGenerating.value) return
        retryableTurn = null
        _canRetryLastTurn.value = false
        activeGenerationJob?.cancel()
        activeGenerationJob = viewModelScope.launch {
            _errorMessage.value = null
            _isGenerating.value = true
            _streamingReply.value = ""
            streamAndPersistModelReply(turn)
        }
    }

    fun selectConversation(conversation: ChatConversation) {
        if (_activeConversationId.value == conversation.id) return
        cancelGeneration()
        _activeConversationId.value = conversation.id
        _selectedPersona.value = conversation.persona
        _pendingUserMessage.value = null
        _streamingReply.value = null
        retryableTurn = null
        _canRetryLastTurn.value = false
        _errorMessage.value = null
    }

    fun startNewConversation() {
        cancelGeneration()
        _activeConversationId.value = null
        _pendingUserMessage.value = null
        _streamingReply.value = null
        retryableTurn = null
        _canRetryLastTurn.value = false
        _errorMessage.value = null
    }

    fun selectPersona(persona: ArsyxPersona) {
        _selectedPersona.value = persona
        val convId = _activeConversationId.value ?: return
        viewModelScope.launch {
            conversationRepo.updateConversationPersona(currentUserId, convId, persona)
        }
    }

    fun deleteConversation(conversationId: String) {
        viewModelScope.launch {
            val result = conversationRepo.deleteConversation(currentUserId, conversationId)
            result.onFailure { e ->
                _errorMessage.value = e.localizedMessage ?: "Could not delete conversation."
            }
            if (_activeConversationId.value == conversationId) {
                startNewConversation()
            }
        }
    }

    fun sendQuickPrompt(prompt: String) {
        _composerText.value = ""
        sendMessageInternal(promptText = prompt, bitmap = null, isLiveVoiceTurn = false)
    }

    fun sendComposerMessage() {
        val text = _composerText.value.trim()
        val image = _attachedBitmap.value
        if (text.isBlank() && image == null) return
        val effectivePrompt = text.ifBlank { "What can you tell me about this image?" }
        _composerText.value = ""
        _attachedBitmap.value = null
        sendMessageInternal(promptText = effectivePrompt, bitmap = image, isLiveVoiceTurn = false)
    }

    fun toggleAutoSpeakReplies() {
        val next = !_autoSpeakReplies.value
        _autoSpeakReplies.value = next
        if (!next && _liveVoicePhase.value == LiveVoicePhase.OFF) {
            voiceEngine.stopSpeaking()
        }
    }

    fun toggleAutoSendDictation() {
        _autoSendDictation.value = !_autoSendDictation.value
    }

    fun cycleSpeechRate() {
        voiceEngine.cycleSpeechRate()
    }

    fun startSingleDictation() {
        voiceEngine.startListening(
            onResult = { transcript ->
                val current = _composerText.value.trim()
                val combined = if (current.isBlank()) transcript else "$current $transcript"
                if (_autoSendDictation.value && !_isGenerating.value) {
                    val image = _attachedBitmap.value
                    _composerText.value = ""
                    _attachedBitmap.value = null
                    sendMessageInternal(
                        promptText = combined,
                        bitmap = image,
                        isLiveVoiceTurn = false
                    )
                } else {
                    _composerText.value = combined
                }
            },
            onError = { err ->
                _errorMessage.value = err
            }
        )
    }

    fun stopDictation() {
        voiceEngine.stopListening()
    }

    fun speakMessage(messageId: String, text: String) {
        voiceEngine.speakFresh(text, messageId)
    }

    fun stopSpeaking() {
        voiceEngine.stopSpeaking()
    }

    // --- Hands-Free Real-Time Live Voice Mode ---

    fun startLiveVoiceMode() {
        _liveLastPrompt.value = ""
        _liveLastReply.value = ""
        startLiveListeningTurn()
    }

    fun interruptAndListenLive() {
        activeGenerationJob?.cancel()
        _isGenerating.value = false
        _streamingReply.value = null
        voiceEngine.stopSpeaking()
        startLiveListeningTurn()
    }

    fun pauseLiveVoiceMode() {
        voiceEngine.stopListening()
        voiceEngine.stopSpeaking()
        _liveVoicePhase.value = LiveVoicePhase.PAUSED
    }

    fun exitLiveVoiceMode() {
        activeGenerationJob?.cancel()
        _isGenerating.value = false
        _streamingReply.value = null
        voiceEngine.stopListening()
        voiceEngine.stopSpeaking()
        _liveVoicePhase.value = LiveVoicePhase.OFF
    }

    private fun startLiveListeningTurn() {
        _liveVoicePhase.value = LiveVoicePhase.LISTENING
        voiceEngine.startListening(
            onResult = { transcript ->
                if (_liveVoicePhase.value == LiveVoicePhase.OFF) return@startListening
                _liveLastPrompt.value = transcript
                _liveVoicePhase.value = LiveVoicePhase.THINKING
                sendMessageInternal(
                    promptText = transcript,
                    bitmap = null,
                    isLiveVoiceTurn = true
                )
            },
            onError = { err ->
                if (_liveVoicePhase.value != LiveVoicePhase.OFF) {
                    _liveVoicePhase.value = LiveVoicePhase.PAUSED
                    _errorMessage.value = err
                }
            }
        )
    }

    private fun cancelGeneration() {
        activeGenerationJob?.cancel()
        activeGenerationJob = null
        _isGenerating.value = false
        _streamingReply.value = null
    }

    private fun sendMessageInternal(
        promptText: String,
        bitmap: Bitmap?,
        isLiveVoiceTurn: Boolean
    ) {
        activeGenerationJob?.cancel()
        retryableTurn = null
        _canRetryLastTurn.value = false
        activeGenerationJob = viewModelScope.launch {
            _errorMessage.value = null
            _isGenerating.value = true
            _streamingReply.value = ""

            val persona = _selectedPersona.value
            val existingHistory = (messagesState.value as? UiState.Success)?.data.orEmpty()
            var convId = _activeConversationId.value
            val isNewConversation = convId == null

            _pendingUserMessage.value = ChatMessage(
                id = "pending_user",
                conversationId = convId.orEmpty(),
                role = "user",
                text = promptText,
                hasAttachment = bitmap != null,
                localAttachmentBitmap = bitmap
            )

            try {
                // 1. Persist encrypted user turn to Firestore before calling Firebase AI Logic
                if (convId == null) {
                    val quickTitle = promptText.trim().take(42)
                    val createResult = conversationRepo.createConversationWithUserMessage(
                        userId = currentUserId,
                        title = quickTitle,
                        userText = promptText,
                        hasAttachment = bitmap != null,
                        persona = persona
                    )
                    val createdPair = createResult.getOrElse { err ->
                        throw err
                    }
                    convId = createdPair.first
                    _activeConversationId.value = convId
                } else {
                    val nextCount = existingHistory.size.toLong() + 1L
                    conversationRepo.appendMessage(
                        userId = currentUserId,
                        conversationId = convId,
                        role = "user",
                        plainText = promptText,
                        hasAttachment = bitmap != null,
                        newMessageCount = nextCount,
                        persona = persona
                    ).getOrElse { err -> throw err }
                }
                _pendingUserMessage.value = null

                val turn = RetryableTurn(
                    conversationId = convId,
                    historyBeforeUser = existingHistory,
                    promptText = promptText,
                    bitmap = bitmap,
                    persona = persona,
                    expectedModelMessageCount = existingHistory.size.toLong() + 2L,
                    isNewConversation = isNewConversation,
                    isLiveVoiceTurn = isLiveVoiceTurn
                )
                streamAndPersistModelReply(turn)
            } catch (e: CancellationException) {
                _pendingUserMessage.value = null
                _streamingReply.value = null
                _isGenerating.value = false
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "Error saving user turn to Firestore", e)
                _pendingUserMessage.value = null
                _streamingReply.value = null
                _isGenerating.value = false
                _errorMessage.value = e.localizedMessage ?: "Unable to save your message."
                if (isLiveVoiceTurn) _liveVoicePhase.value = LiveVoicePhase.PAUSED
            }
        }
    }

    private suspend fun streamAndPersistModelReply(turn: RetryableTurn) {
        var spokenCursor = 0
        var finalReply = ""
        var hasStartedSpeaking = false

        val shouldSpeakReply = turn.isLiveVoiceTurn || _autoSpeakReplies.value

        try {
            // 2. Stream Firebase AI Logic response with sentence-level TTS when speaking is active
            aiRepo.streamReply(
                history = turn.historyBeforeUser,
                userPrompt = turn.promptText,
                imageBitmap = turn.bitmap,
                persona = turn.persona
            ).collect { accumulated ->
                finalReply = accumulated
                _streamingReply.value = accumulated
                if (turn.isLiveVoiceTurn) {
                    _liveLastReply.value = accumulated
                }
                if (shouldSpeakReply) {
                    val unspoken = accumulated.substring(spokenCursor)
                    val sentenceEnd = findSentenceBoundary(unspoken)
                    if (sentenceEnd > 0) {
                        val sentence = unspoken.substring(0, sentenceEnd).trim()
                        spokenCursor += sentenceEnd
                        if (sentence.isNotBlank()) {
                            if (!hasStartedSpeaking) {
                                hasStartedSpeaking = true
                                if (turn.isLiveVoiceTurn) {
                                    _liveVoicePhase.value = LiveVoicePhase.SPEAKING
                                }
                            }
                            voiceEngine.enqueueSentence(sentence, messageId = "streaming_reply")
                        }
                    }
                }
            }

            if (shouldSpeakReply && spokenCursor < finalReply.length) {
                val tail = finalReply.substring(spokenCursor).trim()
                if (tail.isNotBlank()) {
                    if (!hasStartedSpeaking) {
                        hasStartedSpeaking = true
                        if (turn.isLiveVoiceTurn) {
                            _liveVoicePhase.value = LiveVoicePhase.SPEAKING
                        }
                    }
                    voiceEngine.enqueueSentence(tail, messageId = "streaming_reply")
                }
            }

            // 3. Persist encrypted AI reply to Firestore
            conversationRepo.appendMessage(
                userId = currentUserId,
                conversationId = turn.conversationId,
                role = "model",
                plainText = finalReply,
                hasAttachment = false,
                newMessageCount = turn.expectedModelMessageCount,
                persona = turn.persona
            ).getOrElse { err -> throw err }

            retryableTurn = null
            _canRetryLastTurn.value = false
            _streamingReply.value = null
            _isGenerating.value = false

            // Generate smart conversation title sequentially after reply completes to avoid
            // concurrent Firebase AI / App Check contention on initial launch.
            if (turn.isNewConversation) {
                viewModelScope.launch {
                    val smartTitle = aiRepo.suggestShortTitle(turn.promptText)
                    conversationRepo.updateConversationTitle(
                        currentUserId,
                        turn.conversationId,
                        smartTitle
                    )
                }
            }

            if (turn.isLiveVoiceTurn && !hasStartedSpeaking) {
                startLiveListeningTurn()
            }
        } catch (e: TimeoutCancellationException) {
            Log.e(TAG, "AI generation timed out", e)
            retryableTurn = turn
            _canRetryLastTurn.value = true
            _pendingUserMessage.value = null
            _streamingReply.value = null
            _isGenerating.value = false
            _errorMessage.value = "Arsyx AI took too long to respond. Tap Retry to try again."
            if (turn.isLiveVoiceTurn) _liveVoicePhase.value = LiveVoicePhase.PAUSED
        } catch (e: CancellationException) {
            _pendingUserMessage.value = null
            _streamingReply.value = null
            _isGenerating.value = false
            throw e
        } catch (e: Exception) {
            Log.e(TAG, "Error during Arsyx AI conversation turn", e)
            retryableTurn = turn
            _canRetryLastTurn.value = true
            _pendingUserMessage.value = null
            _streamingReply.value = null
            _isGenerating.value = false
            _errorMessage.value = e.localizedMessage ?: "Unable to complete response."
            if (turn.isLiveVoiceTurn) _liveVoicePhase.value = LiveVoicePhase.PAUSED
        }
    }

    private fun findSentenceBoundary(text: String): Int {
        for (i in text.indices) {
            val ch = text[i]
            if ((ch == '.' || ch == '!' || ch == '?' || ch == '\n') && i >= 18) {
                val nextIsBoundary = i == text.lastIndex || text[i + 1].isWhitespace()
                if (nextIsBoundary) return i + 1
            }
        }
        return -1
    }

    override fun onCleared() {
        super.onCleared()
        activeGenerationJob?.cancel()
        voiceEngine.release()
    }

    companion object {
        private const val TAG = "ArsyxChatVM"

        fun provideFactory(
            currentUserId: String
        ): ViewModelProvider.Factory = viewModelFactory {
            initializer {
                val app = checkNotNull(this[ViewModelProvider.AndroidViewModelFactory.APPLICATION_KEY]) {
                    "APPLICATION_KEY missing from CreationExtras"
                }
                val databaseId = app.getString(R.string.firestore_database_id)
                val db = FirebaseFirestore.getInstance(databaseId)
                val conversationRepo = ConversationRepository(db, CryptoManager())
                val aiRepo = ArsyxAiRepository()
                val voiceEngine = VoiceEngine(app)
                ArsyxChatViewModel(
                    conversationRepo = conversationRepo,
                    aiRepo = aiRepo,
                    voiceEngine = voiceEngine,
                    currentUserId = currentUserId
                )
            }
        }
    }
}
