package com.example.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material3.FilledIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.ui.theme.CrispIce
import com.example.ui.theme.ElectricCyan
import com.example.ui.theme.ElevatedGlass
import com.example.ui.theme.EmeraldShield
import com.example.ui.theme.ErrorRose
import com.example.ui.theme.HairlineBorder
import com.example.ui.theme.MutedSlate
import com.example.ui.theme.NeuralViolet
import com.example.ui.theme.ObsidianVoid
import com.example.ui.theme.SoftSilver
import com.example.ui.viewmodel.LiveVoicePhase
import com.example.voice.VoiceListeningState

@Composable
fun LiveVoiceOverlay(
    phase: LiveVoicePhase,
    listeningState: VoiceListeningState,
    lastPrompt: String,
    lastReply: String,
    speechRate: Float,
    voiceError: String?,
    onCycleSpeechRate: () -> Unit,
    onDismissError: () -> Unit,
    onInterruptAndListen: () -> Unit,
    onPause: () -> Unit,
    onExit: () -> Unit
) {
    BackHandler(onBack = onExit)

    val rms = (listeningState as? VoiceListeningState.Listening)?.rmsLevel ?: 0.15f
    val partial = (listeningState as? VoiceListeningState.Listening)?.partialTranscript.orEmpty()
    val animatedRms by animateFloatAsState(
        targetValue = rms,
        animationSpec = tween(120),
        label = "voice_rms"
    )

    val infiniteTransition = rememberInfiniteTransition(label = "voice_orb")
    val phasePulse by infiniteTransition.animateFloat(
        initialValue = 0.85f,
        targetValue = 1.15f,
        animationSpec = infiniteRepeatable(
            animation = tween(1400, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "orb_pulse"
    )
    val rotationDeg by infiniteTransition.animateFloat(
        initialValue = 0f,
        targetValue = 360f,
        animationSpec = infiniteRepeatable(
            animation = tween(9000, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "orb_spin"
    )

    val orbColor = when (phase) {
        LiveVoicePhase.LISTENING -> ElectricCyan
        LiveVoicePhase.THINKING -> NeuralViolet
        LiveVoicePhase.SPEAKING -> EmeraldShield
        else -> MutedSlate
    }

    val statusText = when (phase) {
        LiveVoicePhase.LISTENING -> stringResource(R.string.live_voice_listening)
        LiveVoicePhase.THINKING -> stringResource(R.string.live_voice_thinking)
        LiveVoicePhase.SPEAKING -> stringResource(R.string.live_voice_speaking)
        else -> stringResource(R.string.live_voice_idle)
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(ObsidianVoid.copy(alpha = 0.98f))
            .statusBarsPadding()
            .navigationBarsPadding()
            .padding(horizontal = 24.dp, vertical = 20.dp)
    ) {
        // Header bar
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
            modifier = Modifier
                .fillMaxWidth()
                .align(Alignment.TopCenter)
        ) {
            Surface(
                shape = RoundedCornerShape(50),
                color = ElevatedGlass,
                border = BorderStroke(1.dp, EmeraldShield.copy(alpha = 0.45f))
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Lock,
                        contentDescription = null,
                        tint = EmeraldShield,
                        modifier = Modifier.size(14.dp)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = stringResource(R.string.live_voice_title),
                        style = MaterialTheme.typography.labelMedium,
                        color = CrispIce
                    )
                }
            }

            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                val speedLabel = if (kotlin.math.abs(speechRate - 1.02f) < 0.05f) {
                    "1.0x"
                } else {
                    String.format(java.util.Locale.US, "%.2gx", speechRate)
                }
                Surface(
                    shape = RoundedCornerShape(50),
                    color = ElevatedGlass,
                    border = BorderStroke(1.dp, HairlineBorder),
                    modifier = Modifier
                        .clip(RoundedCornerShape(50))
                        .clickable(onClick = onCycleSpeechRate)
                        .testTag("live_voice_speed_button")
                ) {
                    Text(
                        text = speedLabel,
                        style = MaterialTheme.typography.labelLarge,
                        color = ElectricCyan,
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp)
                    )
                }

                FilledIconButton(
                    onClick = onExit,
                    colors = IconButtonDefaults.filledIconButtonColors(
                        containerColor = ElevatedGlass,
                        contentColor = CrispIce
                    ),
                    modifier = Modifier
                        .size(48.dp)
                        .testTag("live_voice_close_button")
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Close,
                        contentDescription = "Exit live voice mode"
                    )
                }
            }
        }

        // Center Neural Voice Orb + Live Transcript
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            modifier = Modifier
                .align(Alignment.Center)
                .fillMaxWidth()
                .widthIn(max = 520.dp)
        ) {
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .size(220.dp)
                    .clip(CircleShape)
                    .clickable(onClick = onInterruptAndListen)
                    .testTag("live_voice_orb")
            ) {
                Canvas(modifier = Modifier.fillMaxSize()) {
                    val center = Offset(size.width / 2f, size.height / 2f)
                    val baseRadius = size.minDimension * 0.27f
                    val dynamicBoost = if (phase == LiveVoicePhase.LISTENING) {
                        animatedRms * 34.dp.toPx()
                    } else if (phase == LiveVoicePhase.SPEAKING) {
                        (phasePulse - 0.85f) * 44.dp.toPx()
                    } else {
                        0f
                    }

                    // Outer atmospheric aura
                    drawCircle(
                        brush = Brush.radialGradient(
                            colors = listOf(
                                orbColor.copy(alpha = 0.28f),
                                NeuralViolet.copy(alpha = 0.12f),
                                Color.Transparent
                            ),
                            center = center,
                            radius = size.minDimension * 0.48f
                        ),
                        center = center,
                        radius = size.minDimension * 0.48f
                    )

                    // Outer resonant ring
                    drawCircle(
                        color = orbColor.copy(alpha = 0.35f),
                        radius = baseRadius * phasePulse + dynamicBoost * 0.7f,
                        center = center,
                        style = Stroke(width = 2.dp.toPx())
                    )

                    // Rotating orbital arc
                    drawArc(
                        color = orbColor.copy(alpha = 0.8f),
                        startAngle = rotationDeg,
                        sweepAngle = 110f,
                        useCenter = false,
                        style = Stroke(width = 3.dp.toPx())
                    )

                    // Core glowing sphere
                    drawCircle(
                        brush = Brush.radialGradient(
                            colors = listOf(
                                CrispIce.copy(alpha = 0.9f),
                                orbColor,
                                orbColor.copy(alpha = 0.35f)
                            ),
                            center = center,
                            radius = baseRadius + dynamicBoost * 0.35f
                        ),
                        radius = baseRadius + dynamicBoost * 0.35f,
                        center = center
                    )
                }
            }

            Spacer(modifier = Modifier.height(20.dp))

            AnimatedContent(targetState = statusText, label = "status_text") { label ->
                Text(
                    text = label,
                    style = MaterialTheme.typography.titleLarge,
                    color = orbColor,
                    textAlign = TextAlign.Center
                )
            }

            Spacer(modifier = Modifier.height(16.dp))

            val transcriptDisplay = when {
                partial.isNotBlank() -> "\"$partial\""
                phase == LiveVoicePhase.SPEAKING && lastReply.isNotBlank() -> lastReply
                lastPrompt.isNotBlank() && phase == LiveVoicePhase.THINKING -> "\"$lastPrompt\""
                else -> "Speak naturally—Arsyx listens, understands, and replies in real time."
            }

            Surface(
                shape = RoundedCornerShape(20.dp),
                color = ElevatedGlass.copy(alpha = 0.75f),
                border = BorderStroke(1.dp, HairlineBorder),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(148.dp)
            ) {
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier
                        .fillMaxSize()
                        .verticalScroll(rememberScrollState())
                        .padding(18.dp)
                ) {
                    Text(
                        text = transcriptDisplay,
                        style = MaterialTheme.typography.bodyLarge,
                        color = if (partial.isNotBlank() || lastReply.isNotBlank()) CrispIce else SoftSilver,
                        textAlign = TextAlign.Center
                    )
                }
            }
            if (voiceError != null) {
                Spacer(modifier = Modifier.height(12.dp))
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = ErrorRose.copy(alpha = 0.16f),
                    border = BorderStroke(1.dp, ErrorRose.copy(alpha = 0.45f)),
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable(onClick = onDismissError)
                ) {
                    Text(
                        text = voiceError,
                        style = MaterialTheme.typography.bodySmall,
                        color = CrispIce,
                        textAlign = TextAlign.Center,
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp)
                    )
                }
            }
        }

        // Bottom Hands-Free Controls
        Row(
            horizontalArrangement = Arrangement.spacedBy(24.dp),
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .padding(bottom = 12.dp)
        ) {
            FilledIconButton(
                onClick = onPause,
                colors = IconButtonDefaults.filledIconButtonColors(
                    containerColor = ElevatedGlass,
                    contentColor = CrispIce
                ),
                modifier = Modifier
                    .size(56.dp)
                    .testTag("live_voice_pause_button")
            ) {
                Icon(Icons.Rounded.Pause, contentDescription = "Pause live voice")
            }

            FilledIconButton(
                onClick = onInterruptAndListen,
                colors = IconButtonDefaults.filledIconButtonColors(
                    containerColor = ElectricCyan,
                    contentColor = ObsidianVoid
                ),
                modifier = Modifier
                    .size(72.dp)
                    .testTag("live_voice_speak_button")
            ) {
                Icon(
                    imageVector = Icons.Rounded.Mic,
                    contentDescription = "Speak now",
                    modifier = Modifier.size(30.dp)
                )
            }

            FilledIconButton(
                onClick = onExit,
                colors = IconButtonDefaults.filledIconButtonColors(
                    containerColor = ErrorRose.copy(alpha = 0.22f),
                    contentColor = ErrorRose
                ),
                modifier = Modifier
                    .size(56.dp)
                    .testTag("live_voice_end_button")
            ) {
                Icon(Icons.Rounded.Close, contentDescription = "End conversation")
            }
        }
    }
}
