package com.example.ui.screens

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Send
import androidx.compose.material.icons.automirrored.rounded.VolumeOff
import androidx.compose.material.icons.automirrored.rounded.VolumeUp
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.Image
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.Menu
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.Stop
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DrawerValue
import androidx.compose.material3.FilledIconButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalDrawerSheet
import androidx.compose.material3.ModalNavigationDrawer
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.VerticalDivider
import androidx.compose.material3.rememberDrawerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.credentials.CredentialManager
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.R
import com.example.data.firebase.signOutUser
import com.example.data.model.ArsyxPersona
import com.example.data.model.ChatConversation
import com.example.data.model.ChatMessage
import com.example.ui.theme.CrispIce
import com.example.ui.theme.DeepCyanContainer
import com.example.ui.theme.DeepEmeraldContainer
import com.example.ui.theme.ElectricCyan
import com.example.ui.theme.ElevatedGlass
import com.example.ui.theme.ElevatedGlassHigh
import com.example.ui.theme.EmeraldShield
import com.example.ui.theme.ErrorRose
import com.example.ui.theme.ErrorRoseContainer
import com.example.ui.theme.HairlineBorder
import com.example.ui.theme.MidnightSlate
import com.example.ui.theme.MutedSlate
import com.example.ui.theme.NeuralViolet
import com.example.ui.theme.ObsidianVoid
import com.example.ui.theme.SoftSilver
import com.example.ui.viewmodel.ArsyxChatViewModel
import com.example.ui.viewmodel.LiveVoicePhase
import com.example.ui.viewmodel.UiState
import com.example.voice.VoiceListeningState
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private enum class PendingVoiceAction {
    NONE,
    DICTATE,
    LIVE_VOICE
}

@Composable
fun AuthenticatedArsyxWorkspace(
    currentUserId: String,
    userDisplayName: String,
    userEmail: String
) {
    val chatViewModel: ArsyxChatViewModel = viewModel(
        key = currentUserId,
        factory = ArsyxChatViewModel.provideFactory(currentUserId)
    )

    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val credentialManager = remember(context) { CredentialManager.create(context) }
    val drawerState = rememberDrawerState(initialValue = DrawerValue.Closed)

    val conversationsState by chatViewModel.conversationsState.collectAsStateWithLifecycle()
    val activeConversationId by chatViewModel.activeConversationId.collectAsStateWithLifecycle()
    val messagesState by chatViewModel.messagesState.collectAsStateWithLifecycle()
    val selectedPersona by chatViewModel.selectedPersona.collectAsStateWithLifecycle()
    val composerText by chatViewModel.composerText.collectAsStateWithLifecycle()
    val attachedBitmap by chatViewModel.attachedBitmap.collectAsStateWithLifecycle()
    val isGenerating by chatViewModel.isGenerating.collectAsStateWithLifecycle()
    val streamingReply by chatViewModel.streamingReply.collectAsStateWithLifecycle()
    val pendingUserMessage by chatViewModel.pendingUserMessage.collectAsStateWithLifecycle()
    val errorMessage by chatViewModel.errorMessage.collectAsStateWithLifecycle()
    val canRetryLastTurn by chatViewModel.canRetryLastTurn.collectAsStateWithLifecycle()
    val listeningState by chatViewModel.listeningState.collectAsStateWithLifecycle()
    val isSpeaking by chatViewModel.isSpeaking.collectAsStateWithLifecycle()
    val speakingMessageId by chatViewModel.speakingMessageId.collectAsStateWithLifecycle()
    val autoSpeakReplies by chatViewModel.autoSpeakReplies.collectAsStateWithLifecycle()
    val autoSendDictation by chatViewModel.autoSendDictation.collectAsStateWithLifecycle()
    val speechRate by chatViewModel.speechRate.collectAsStateWithLifecycle()
    val liveVoicePhase by chatViewModel.liveVoicePhase.collectAsStateWithLifecycle()
    val liveLastPrompt by chatViewModel.liveLastPrompt.collectAsStateWithLifecycle()
    val liveLastReply by chatViewModel.liveLastReply.collectAsStateWithLifecycle()

    var showSecuritySheet by remember { mutableStateOf(false) }
    var pendingVoiceAction by remember { mutableStateOf(PendingVoiceAction.NONE) }

    val audioPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        val action = pendingVoiceAction
        pendingVoiceAction = PendingVoiceAction.NONE
        if (granted) {
            when (action) {
                PendingVoiceAction.DICTATE -> chatViewModel.startSingleDictation()
                PendingVoiceAction.LIVE_VOICE -> chatViewModel.startLiveVoiceMode()
                PendingVoiceAction.NONE -> Unit
            }
        } else {
            Toast.makeText(
                context,
                context.getString(R.string.voice_permission_rationale),
                Toast.LENGTH_LONG
            ).show()
        }
    }

    val photoPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri: Uri? ->
        if (uri != null) {
            scope.launch {
                val bmp = decodeScaledBitmap(context, uri)
                if (bmp != null) {
                    chatViewModel.attachBitmap(bmp)
                } else {
                    Toast.makeText(context, "Could not load selected image.", Toast.LENGTH_SHORT).show()
                }
            }
        }
    }

    fun requestVoiceAction(action: PendingVoiceAction) {
        val hasPerm = ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.RECORD_AUDIO
        ) == PackageManager.PERMISSION_GRANTED
        if (hasPerm) {
            when (action) {
                PendingVoiceAction.DICTATE -> {
                    if (listeningState is VoiceListeningState.Listening) {
                        chatViewModel.stopDictation()
                    } else {
                        chatViewModel.startSingleDictation()
                    }
                }
                PendingVoiceAction.LIVE_VOICE -> chatViewModel.startLiveVoiceMode()
                PendingVoiceAction.NONE -> Unit
            }
        } else {
            pendingVoiceAction = action
            audioPermissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
        }
    }

    val conversations = (conversationsState as? UiState.Success)?.data.orEmpty()

    val sidebarContent: @Composable () -> Unit = {
        ConversationSidebarContent(
            conversations = conversations,
            activeConversationId = activeConversationId,
            userDisplayName = userDisplayName,
            userEmail = userEmail,
            onNewChat = {
                chatViewModel.startNewConversation()
                scope.launch { drawerState.close() }
            },
            onSelectConversation = { conv ->
                chatViewModel.selectConversation(conv)
                scope.launch { drawerState.close() }
            },
            onDeleteConversation = { convId ->
                chatViewModel.deleteConversation(convId)
            },
            onOpenSecuritySheet = {
                scope.launch { drawerState.close() }
                showSecuritySheet = true
            },
            onSignOut = {
                signOutUser(
                    credentialManager = credentialManager,
                    scope = scope,
                    onBeforeSignOut = {
                        chatViewModel.exitLiveVoiceMode()
                        drawerState.close()
                    }
                )
            }
        )
    }

    BoxWithConstraints(
        modifier = Modifier
            .fillMaxSize()
            .background(ObsidianVoid)
    ) {
        val isExpandedLayout = maxWidth >= 840.dp

        if (isExpandedLayout) {
            Row(modifier = Modifier.fillMaxSize()) {
                Box(modifier = Modifier.width(300.dp).fillMaxHeight()) {
                    sidebarContent()
                }
                VerticalDivider(color = HairlineBorder, thickness = 1.dp)
                Box(modifier = Modifier.weight(1f).fillMaxHeight()) {
                    ChatWorkspacePane(
                        showMenuButton = false,
                        onOpenMenu = {},
                        selectedPersona = selectedPersona,
                        onSelectPersona = chatViewModel::selectPersona,
                        onOpenSecuritySheet = { showSecuritySheet = true },
                        onNewChat = chatViewModel::startNewConversation,
                        messagesState = messagesState,
                        pendingUserMessage = pendingUserMessage,
                        streamingReply = streamingReply,
                        isGenerating = isGenerating,
                        errorMessage = errorMessage,
                        canRetryLastTurn = canRetryLastTurn,
                        onRetryLastTurn = chatViewModel::retryLastTurn,
                        onDismissError = chatViewModel::dismissError,
                        composerText = composerText,
                        onComposerTextChange = chatViewModel::updateComposerText,
                        attachedBitmap = attachedBitmap,
                        onRemoveAttachment = { chatViewModel.attachBitmap(null) },
                        onPickPhoto = {
                            photoPickerLauncher.launch(
                                PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                            )
                        },
                        listeningState = listeningState,
                        isSpeaking = isSpeaking,
                        speakingMessageId = speakingMessageId,
                        autoSpeakReplies = autoSpeakReplies,
                        autoSendDictation = autoSendDictation,
                        onToggleAutoSpeak = chatViewModel::toggleAutoSpeakReplies,
                        onToggleAutoSendDictation = chatViewModel::toggleAutoSendDictation,
                        onSpeakMessage = chatViewModel::speakMessage,
                        onStopSpeaking = chatViewModel::stopSpeaking,
                        onDictateClick = { requestVoiceAction(PendingVoiceAction.DICTATE) },
                        onLiveVoiceClick = { requestVoiceAction(PendingVoiceAction.LIVE_VOICE) },
                        onSendClick = chatViewModel::sendComposerMessage,
                        onStarterPromptClick = chatViewModel::sendQuickPrompt
                    )
                }
            }
        } else {
            ModalNavigationDrawer(
                drawerState = drawerState,
                drawerContent = {
                    ModalDrawerSheet(
                        drawerContainerColor = MidnightSlate,
                        modifier = Modifier.widthIn(max = 310.dp)
                    ) {
                        sidebarContent()
                    }
                }
            ) {
                ChatWorkspacePane(
                    showMenuButton = true,
                    onOpenMenu = { scope.launch { drawerState.open() } },
                    selectedPersona = selectedPersona,
                    onSelectPersona = chatViewModel::selectPersona,
                    onOpenSecuritySheet = { showSecuritySheet = true },
                    onNewChat = chatViewModel::startNewConversation,
                    messagesState = messagesState,
                    pendingUserMessage = pendingUserMessage,
                    streamingReply = streamingReply,
                    isGenerating = isGenerating,
                    errorMessage = errorMessage,
                    canRetryLastTurn = canRetryLastTurn,
                    onRetryLastTurn = chatViewModel::retryLastTurn,
                    onDismissError = chatViewModel::dismissError,
                    composerText = composerText,
                    onComposerTextChange = chatViewModel::updateComposerText,
                    attachedBitmap = attachedBitmap,
                    onRemoveAttachment = { chatViewModel.attachBitmap(null) },
                    onPickPhoto = {
                        photoPickerLauncher.launch(
                            PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                        )
                    },
                    listeningState = listeningState,
                    isSpeaking = isSpeaking,
                    speakingMessageId = speakingMessageId,
                    autoSpeakReplies = autoSpeakReplies,
                    autoSendDictation = autoSendDictation,
                    onToggleAutoSpeak = chatViewModel::toggleAutoSpeakReplies,
                    onToggleAutoSendDictation = chatViewModel::toggleAutoSendDictation,
                    onSpeakMessage = chatViewModel::speakMessage,
                    onStopSpeaking = chatViewModel::stopSpeaking,
                    onDictateClick = { requestVoiceAction(PendingVoiceAction.DICTATE) },
                    onLiveVoiceClick = { requestVoiceAction(PendingVoiceAction.LIVE_VOICE) },
                    onSendClick = chatViewModel::sendComposerMessage,
                    onStarterPromptClick = chatViewModel::sendQuickPrompt
                )
            }
        }

        AnimatedVisibility(
            visible = liveVoicePhase != LiveVoicePhase.OFF,
            enter = fadeIn(),
            exit = fadeOut()
        ) {
            LiveVoiceOverlay(
                phase = liveVoicePhase,
                listeningState = listeningState,
                lastPrompt = liveLastPrompt,
                lastReply = liveLastReply,
                speechRate = speechRate,
                voiceError = errorMessage,
                onCycleSpeechRate = chatViewModel::cycleSpeechRate,
                onDismissError = chatViewModel::dismissError,
                onInterruptAndListen = chatViewModel::interruptAndListenLive,
                onPause = chatViewModel::pauseLiveVoiceMode,
                onExit = chatViewModel::exitLiveVoiceMode
            )
        }
    }

    if (showSecuritySheet) {
        E2eeSecurityBottomSheet(
            status = chatViewModel.getE2eeStatus(),
            onDismiss = { showSecuritySheet = false }
        )
    }
}

@Composable
private fun ChatWorkspacePane(
    showMenuButton: Boolean,
    onOpenMenu: () -> Unit,
    selectedPersona: ArsyxPersona,
    onSelectPersona: (ArsyxPersona) -> Unit,
    onOpenSecuritySheet: () -> Unit,
    onNewChat: () -> Unit,
    messagesState: UiState<List<ChatMessage>>,
    pendingUserMessage: ChatMessage?,
    streamingReply: String?,
    isGenerating: Boolean,
    errorMessage: String?,
    canRetryLastTurn: Boolean,
    onRetryLastTurn: () -> Unit,
    onDismissError: () -> Unit,
    composerText: String,
    onComposerTextChange: (String) -> Unit,
    attachedBitmap: Bitmap?,
    onRemoveAttachment: () -> Unit,
    onPickPhoto: () -> Unit,
    listeningState: VoiceListeningState,
    isSpeaking: Boolean,
    speakingMessageId: String?,
    autoSpeakReplies: Boolean,
    autoSendDictation: Boolean,
    onToggleAutoSpeak: () -> Unit,
    onToggleAutoSendDictation: () -> Unit,
    onSpeakMessage: (String, String) -> Unit,
    onStopSpeaking: () -> Unit,
    onDictateClick: () -> Unit,
    onLiveVoiceClick: () -> Unit,
    onSendClick: () -> Unit,
    onStarterPromptClick: (String) -> Unit
) {
    val listState = rememberLazyListState()
    val persistedMessages = (messagesState as? UiState.Success)?.data.orEmpty()

    val renderedMessages = remember(persistedMessages, pendingUserMessage, streamingReply, isGenerating) {
        buildList {
            addAll(persistedMessages)
            if (pendingUserMessage != null) {
                add(pendingUserMessage)
            }
            if (isGenerating && streamingReply != null) {
                add(
                    ChatMessage(
                        id = "streaming_reply",
                        conversationId = pendingUserMessage?.conversationId.orEmpty(),
                        role = "model",
                        text = streamingReply.ifBlank { "Thinking…" },
                        isStreaming = true
                    )
                )
            }
        }
    }

    LaunchedEffect(renderedMessages.size, streamingReply) {
        if (renderedMessages.isNotEmpty()) {
            listState.animateScrollToItem(renderedMessages.lastIndex)
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(ObsidianVoid)
            .statusBarsPadding()
    ) {
        // Top Header Bar
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 10.dp)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                if (showMenuButton) {
                    IconButton(
                        onClick = onOpenMenu,
                        modifier = Modifier
                            .size(48.dp)
                            .testTag("menu_drawer_button")
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Menu,
                            contentDescription = "Open conversation history",
                            tint = CrispIce
                        )
                    }
                }
                Column(modifier = Modifier.padding(start = if (showMenuButton) 4.dp else 8.dp)) {
                    Text(
                        text = "Arsyx AI",
                        style = MaterialTheme.typography.titleLarge,
                        color = CrispIce
                    )
                    Text(
                        text = selectedPersona.displayName,
                        style = MaterialTheme.typography.bodySmall,
                        color = ElectricCyan
                    )
                }
            }

            Row(verticalAlignment = Alignment.CenterVertically) {
                // E2EE Shield Pill
                Surface(
                    shape = RoundedCornerShape(50),
                    color = DeepEmeraldContainer.copy(alpha = 0.6f),
                    border = BorderStroke(1.dp, EmeraldShield.copy(alpha = 0.5f)),
                    modifier = Modifier
                        .clip(RoundedCornerShape(50))
                        .clickable(onClick = onOpenSecuritySheet)
                        .testTag("e2ee_badge_button")
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 7.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Lock,
                            contentDescription = "End-to-end encryption details",
                            tint = EmeraldShield,
                            modifier = Modifier.size(14.dp)
                        )
                        Spacer(modifier = Modifier.width(5.dp))
                        Text(
                            text = "E2EE",
                            style = MaterialTheme.typography.labelSmall,
                            color = CrispIce
                        )
                    }
                }

                Spacer(modifier = Modifier.width(4.dp))

                IconButton(
                    onClick = onToggleAutoSpeak,
                    modifier = Modifier
                        .size(48.dp)
                        .testTag("auto_speak_toggle_button")
                ) {
                    Icon(
                        imageVector = if (autoSpeakReplies) {
                            Icons.AutoMirrored.Rounded.VolumeUp
                        } else {
                            Icons.AutoMirrored.Rounded.VolumeOff
                        },
                        contentDescription = stringResource(R.string.auto_speak_cd),
                        tint = if (autoSpeakReplies) ElectricCyan else MutedSlate
                    )
                }

                IconButton(
                    onClick = onNewChat,
                    modifier = Modifier
                        .size(48.dp)
                        .testTag("new_chat_button")
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Add,
                        contentDescription = stringResource(R.string.new_chat),
                        tint = CrispIce
                    )
                }
            }
        }

        // Persona Switcher Strip
        Row(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState())
                .padding(horizontal = 16.dp, vertical = 4.dp)
        ) {
            ArsyxPersona.entries.forEach { persona ->
                val selected = persona == selectedPersona
                Surface(
                    shape = RoundedCornerShape(50),
                    color = if (selected) DeepCyanContainer else ElevatedGlass,
                    border = BorderStroke(
                        1.dp,
                        if (selected) ElectricCyan.copy(alpha = 0.7f) else HairlineBorder
                    ),
                    modifier = Modifier
                        .clip(RoundedCornerShape(50))
                        .clickable { onSelectPersona(persona) }
                        .testTag("persona_chip_${persona.name.lowercase()}")
                ) {
                    Text(
                        text = persona.displayName,
                        style = MaterialTheme.typography.labelMedium,
                        color = if (selected) ElectricCyan else SoftSilver,
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp)
                    )
                }
            }
        }

        HorizontalDivider(color = HairlineBorder.copy(alpha = 0.6f), modifier = Modifier.padding(top = 6.dp))

        // Error Banner
        if (errorMessage != null) {
            Surface(
                shape = RoundedCornerShape(12.dp),
                color = ErrorRoseContainer,
                border = BorderStroke(1.dp, ErrorRose.copy(alpha = 0.5f)),
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 8.dp)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.padding(start = 12.dp, end = 4.dp, top = 6.dp, bottom = 6.dp)
                ) {
                    Text(
                        text = errorMessage,
                        style = MaterialTheme.typography.bodySmall,
                        color = CrispIce,
                        modifier = Modifier.weight(1f)
                    )
                    if (canRetryLastTurn && !isGenerating) {
                        TextButton(
                            onClick = onRetryLastTurn,
                            modifier = Modifier.testTag("retry_turn_button")
                        ) {
                            Text(
                                text = "Retry",
                                style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold),
                                color = ElectricCyan
                            )
                        }
                    }
                    IconButton(onClick = onDismissError, modifier = Modifier.size(48.dp)) {
                        Icon(
                            imageVector = Icons.Rounded.Close,
                            contentDescription = "Dismiss error",
                            tint = CrispIce,
                            modifier = Modifier.size(16.dp)
                        )
                    }
                }
            }
        }

        // Main Conversation Area
        Box(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
        ) {
            when {
                messagesState is UiState.Loading && renderedMessages.isEmpty() -> {
                    Box(contentAlignment = Alignment.Center, modifier = Modifier.fillMaxSize()) {
                        CircularProgressIndicator(color = ElectricCyan)
                    }
                }
                messagesState is UiState.Error && renderedMessages.isEmpty() -> {
                    Box(
                        contentAlignment = Alignment.Center,
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(24.dp)
                    ) {
                        Text(
                            text = messagesState.message,
                            style = MaterialTheme.typography.bodyMedium,
                            color = ErrorRose,
                            textAlign = TextAlign.Center
                        )
                    }
                }
                renderedMessages.isEmpty() -> {
                    EmptyConversationHero(
                        persona = selectedPersona,
                        onPromptSelected = onStarterPromptClick
                    )
                }
                else -> {
                    LazyColumn(
                        state = listState,
                        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 16.dp),
                        verticalArrangement = Arrangement.spacedBy(16.dp),
                        modifier = Modifier
                            .fillMaxSize()
                            .widthIn(max = 820.dp)
                            .align(Alignment.Center)
                    ) {
                        items(renderedMessages, key = { it.id }) { msg ->
                            MessageItemRow(
                                message = msg,
                                isSpeakingThisMessage = isSpeaking && speakingMessageId == msg.id,
                                onSpeak = { onSpeakMessage(msg.id, msg.text) },
                                onStopSpeaking = onStopSpeaking
                            )
                        }
                    }
                }
            }
        }

        // Composer Bar
        ChatComposerBar(
            text = composerText,
            onTextChange = onComposerTextChange,
            attachedBitmap = attachedBitmap,
            onRemoveAttachment = onRemoveAttachment,
            onPickPhoto = onPickPhoto,
            listeningState = listeningState,
            autoSendDictation = autoSendDictation,
            onToggleAutoSendDictation = onToggleAutoSendDictation,
            isGenerating = isGenerating,
            onDictateClick = onDictateClick,
            onLiveVoiceClick = onLiveVoiceClick,
            onSendClick = onSendClick
        )
    }
}

@Composable
private fun EmptyConversationHero(
    persona: ArsyxPersona,
    onPromptSelected: (String) -> Unit
) {
    val starters = listOf(
        "Plan a calm, productive morning routine for me today",
        "Explain a complex topic like we're talking over coffee",
        "Help me write a thoughtful, persuasive message",
        "Let's brainstorm fresh ideas for a project I'm building"
    )

    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 24.dp)
    ) {
        Surface(
            shape = RoundedCornerShape(22.dp),
            color = ObsidianVoid,
            border = BorderStroke(1.dp, ElectricCyan.copy(alpha = 0.45f)),
            modifier = Modifier.size(72.dp)
        ) {
            Image(
                painter = painterResource(id = R.drawable.img_arsyx_logo),
                contentDescription = stringResource(R.string.splash_logo_cd),
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize()
            )
        }

        Spacer(modifier = Modifier.height(16.dp))

        Text(
            text = "What's on your mind today?",
            style = MaterialTheme.typography.headlineMedium,
            color = CrispIce,
            textAlign = TextAlign.Center
        )

        Spacer(modifier = Modifier.height(6.dp))

        Text(
            text = "${persona.displayName} • ${persona.tagline}",
            style = MaterialTheme.typography.bodyMedium,
            color = MutedSlate,
            textAlign = TextAlign.Center
        )

        Spacer(modifier = Modifier.height(24.dp))

        Column(
            verticalArrangement = Arrangement.spacedBy(10.dp),
            modifier = Modifier.widthIn(max = 560.dp)
        ) {
            starters.forEach { prompt ->
                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = ElevatedGlass.copy(alpha = 0.85f),
                    border = BorderStroke(1.dp, HairlineBorder),
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(16.dp))
                        .clickable { onPromptSelected(prompt) }
                ) {
                    Text(
                        text = prompt,
                        style = MaterialTheme.typography.bodyMedium,
                        color = SoftSilver,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 13.dp)
                    )
                }
            }
        }
    }
}

@Composable
private fun MessageItemRow(
    message: ChatMessage,
    isSpeakingThisMessage: Boolean,
    onSpeak: () -> Unit,
    onStopSpeaking: () -> Unit
) {
    val clipboard = LocalClipboardManager.current
    val context = LocalContext.current

    if (message.isUser) {
        Row(
            horizontalArrangement = Arrangement.End,
            modifier = Modifier.fillMaxWidth()
        ) {
            Surface(
                shape = RoundedCornerShape(topStart = 20.dp, topEnd = 20.dp, bottomStart = 20.dp, bottomEnd = 6.dp),
                color = DeepCyanContainer.copy(alpha = 0.9f),
                border = BorderStroke(1.dp, ElectricCyan.copy(alpha = 0.35f)),
                modifier = Modifier.widthIn(max = 320.dp)
            ) {
                Column(modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp)) {
                    if (message.localAttachmentBitmap != null) {
                        Image(
                            bitmap = message.localAttachmentBitmap.asImageBitmap(),
                            contentDescription = "Attached image",
                            contentScale = ContentScale.Crop,
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(160.dp)
                                .clip(RoundedCornerShape(12.dp))
                                .padding(bottom = 8.dp)
                        )
                    } else if (message.hasAttachment) {
                        Text(
                            text = "[Image attached]",
                            style = MaterialTheme.typography.labelSmall,
                            color = ElectricCyan,
                            modifier = Modifier.padding(bottom = 4.dp)
                        )
                    }
                    Text(
                        text = message.text,
                        style = MaterialTheme.typography.bodyLarge,
                        color = CrispIce
                    )
                }
            }
        }
    } else {
        Row(
            verticalAlignment = Alignment.Top,
            modifier = Modifier.fillMaxWidth()
        ) {
            Box(
                modifier = Modifier
                    .padding(top = 6.dp)
                    .width(3.dp)
                    .height(22.dp)
                    .clip(CircleShape)
                    .background(
                        Brush.verticalGradient(
                            colors = listOf(ElectricCyan, NeuralViolet)
                        )
                    )
            )
            Spacer(modifier = Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text(
                        text = "Arsyx",
                        style = MaterialTheme.typography.labelLarge,
                        color = ElectricCyan
                    )
                    if (message.isStreaming) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(12.dp),
                            strokeWidth = 2.dp,
                            color = ElectricCyan
                        )
                    }
                }
                Spacer(modifier = Modifier.height(6.dp))
                Text(
                    text = message.text,
                    style = MaterialTheme.typography.bodyLarge,
                    color = if (message.decryptionUnavailable) MutedSlate else CrispIce
                )

                if (!message.isStreaming && !message.decryptionUnavailable) {
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                        modifier = Modifier.padding(top = 6.dp)
                    ) {
                        IconButton(
                            onClick = {
                                clipboard.setText(AnnotatedString(message.text))
                                Toast.makeText(context, "Copied to clipboard", Toast.LENGTH_SHORT).show()
                            },
                            modifier = Modifier.size(48.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.ContentCopy,
                                contentDescription = "Copy response",
                                tint = MutedSlate,
                                modifier = Modifier.size(16.dp)
                            )
                        }
                        IconButton(
                            onClick = { if (isSpeakingThisMessage) onStopSpeaking() else onSpeak() },
                            modifier = Modifier.size(48.dp)
                        ) {
                            Icon(
                                imageVector = if (isSpeakingThisMessage) {
                                    Icons.Rounded.Stop
                                } else {
                                    Icons.AutoMirrored.Rounded.VolumeUp
                                },
                                contentDescription = if (isSpeakingThisMessage) "Stop speaking" else "Read aloud",
                                tint = if (isSpeakingThisMessage) ElectricCyan else MutedSlate,
                                modifier = Modifier.size(17.dp)
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun ChatComposerBar(
    text: String,
    onTextChange: (String) -> Unit,
    attachedBitmap: Bitmap?,
    onRemoveAttachment: () -> Unit,
    onPickPhoto: () -> Unit,
    listeningState: VoiceListeningState,
    autoSendDictation: Boolean,
    onToggleAutoSendDictation: () -> Unit,
    isGenerating: Boolean,
    onDictateClick: () -> Unit,
    onLiveVoiceClick: () -> Unit,
    onSendClick: () -> Unit
) {
    val isListening = listeningState is VoiceListeningState.Listening
    val partial = (listeningState as? VoiceListeningState.Listening)?.partialTranscript.orEmpty()
    val rms = (listeningState as? VoiceListeningState.Listening)?.rmsLevel ?: 0.1f

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .background(MidnightSlate)
            .navigationBarsPadding()
            .imePadding()
            .padding(horizontal = 12.dp, vertical = 10.dp)
    ) {
        if (isListening) {
            Surface(
                shape = RoundedCornerShape(14.dp),
                color = DeepCyanContainer.copy(alpha = 0.72f),
                border = BorderStroke(1.dp, ElectricCyan.copy(alpha = 0.5f)),
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(bottom = 8.dp)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)
                ) {
                    Box(
                        contentAlignment = Alignment.Center,
                        modifier = Modifier
                            .size(24.dp)
                            .clip(CircleShape)
                            .background(ElectricCyan.copy(alpha = (0.18f + rms * 0.45f).coerceIn(0.18f, 0.7f)))
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Mic,
                            contentDescription = null,
                            tint = ElectricCyan,
                            modifier = Modifier.size(14.dp)
                        )
                    }
                    Text(
                        text = partial.ifBlank { "Listening… speak naturally" },
                        style = MaterialTheme.typography.bodySmall,
                        color = CrispIce,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f)
                    )
                    Surface(
                        shape = RoundedCornerShape(50),
                        color = if (autoSendDictation) ElectricCyan.copy(alpha = 0.22f) else ElevatedGlass,
                        border = BorderStroke(
                            1.dp,
                            if (autoSendDictation) ElectricCyan.copy(alpha = 0.75f) else HairlineBorder
                        ),
                        modifier = Modifier
                            .clip(RoundedCornerShape(50))
                            .clickable(onClick = onToggleAutoSendDictation)
                            .testTag("dictation_autosend_chip")
                    ) {
                        Text(
                            text = if (autoSendDictation) "Auto-send ON" else "Draft only",
                            style = MaterialTheme.typography.labelSmall,
                            color = if (autoSendDictation) ElectricCyan else SoftSilver,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                        )
                    }
                }
            }
        }

        if (attachedBitmap != null) {
            Box(
                modifier = Modifier
                    .padding(bottom = 8.dp, start = 4.dp)
                    .size(72.dp)
            ) {
                Image(
                    bitmap = attachedBitmap.asImageBitmap(),
                    contentDescription = "Selected photo preview",
                    contentScale = ContentScale.Crop,
                    modifier = Modifier
                        .fillMaxSize()
                        .clip(RoundedCornerShape(12.dp))
                )
                Surface(
                    shape = CircleShape,
                    color = ObsidianVoid.copy(alpha = 0.85f),
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .padding(4.dp)
                        .size(24.dp)
                        .clickable(onClick = onRemoveAttachment)
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = Icons.Rounded.Close,
                            contentDescription = "Remove image",
                            tint = CrispIce,
                            modifier = Modifier.size(14.dp)
                        )
                    }
                }
            }
        }

        Surface(
            shape = RoundedCornerShape(24.dp),
            color = ElevatedGlass,
            border = BorderStroke(1.dp, HairlineBorder),
            modifier = Modifier.fillMaxWidth()
        ) {
            Row(
                verticalAlignment = Alignment.Bottom,
                modifier = Modifier.padding(horizontal = 6.dp, vertical = 6.dp)
            ) {
                IconButton(
                    onClick = onPickPhoto,
                    modifier = Modifier
                        .size(48.dp)
                        .testTag("attach_photo_button")
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Image,
                        contentDescription = "Attach photo",
                        tint = SoftSilver
                    )
                }

                Box(
                    contentAlignment = Alignment.CenterStart,
                    modifier = Modifier
                        .weight(1f)
                        .padding(vertical = 12.dp, horizontal = 4.dp)
                ) {
                    if (text.isEmpty()) {
                        Text(
                            text = stringResource(R.string.input_placeholder),
                            style = MaterialTheme.typography.bodyLarge,
                            color = MutedSlate
                        )
                    }
                    BasicTextField(
                        value = text,
                        onValueChange = onTextChange,
                        textStyle = MaterialTheme.typography.bodyLarge.copy(color = CrispIce),
                        cursorBrush = SolidColor(ElectricCyan),
                        maxLines = 5,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("chat_input_field")
                    )
                }

                IconButton(
                    onClick = onDictateClick,
                    modifier = Modifier
                        .size(48.dp)
                        .testTag("voice_dictate_button")
                ) {
                    Icon(
                        imageVector = if (isListening) Icons.Rounded.Stop else Icons.Rounded.Mic,
                        contentDescription = if (isListening) "Stop dictation" else "Voice dictation",
                        tint = if (isListening) ElectricCyan else SoftSilver
                    )
                }

                val canSend = text.isNotBlank() || attachedBitmap != null
                if (canSend) {
                    FilledIconButton(
                        onClick = onSendClick,
                        enabled = !isGenerating,
                        colors = IconButtonDefaults.filledIconButtonColors(
                            containerColor = ElectricCyan,
                            contentColor = ObsidianVoid,
                            disabledContainerColor = ElevatedGlassHigh,
                            disabledContentColor = MutedSlate
                        ),
                        modifier = Modifier
                            .size(48.dp)
                            .testTag("send_message_button")
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Rounded.Send,
                            contentDescription = "Send message"
                        )
                    }
                } else {
                    FilledIconButton(
                        onClick = onLiveVoiceClick,
                        colors = IconButtonDefaults.filledIconButtonColors(
                            containerColor = NeuralViolet.copy(alpha = 0.25f),
                            contentColor = ElectricCyan
                        ),
                        modifier = Modifier
                            .size(48.dp)
                            .testTag("live_voice_button")
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.GraphicEq,
                            contentDescription = "Start real-time voice conversation"
                        )
                    }
                }
            }
        }
    }
}

private suspend fun decodeScaledBitmap(context: Context, uri: Uri): Bitmap? =
    withContext(Dispatchers.IO) {
        try {
            val boundsOpts = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            context.contentResolver.openInputStream(uri)?.use { stream ->
                BitmapFactory.decodeStream(stream, null, boundsOpts)
            }
            val maxDim = maxOf(boundsOpts.outWidth, boundsOpts.outHeight).coerceAtLeast(1)
            var sampleSize = 1
            while (maxDim / sampleSize > 1024) {
                sampleSize *= 2
            }
            val decodeOpts = BitmapFactory.Options().apply { inSampleSize = sampleSize }
            context.contentResolver.openInputStream(uri)?.use { stream ->
                BitmapFactory.decodeStream(stream, null, decodeOpts)
            }
        } catch (_: Exception) {
            null
        }
    }
