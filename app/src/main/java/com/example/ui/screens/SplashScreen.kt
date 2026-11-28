package com.example.ui.screens

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.ui.theme.CrispIce
import com.example.ui.theme.ElectricCyan
import com.example.ui.theme.ElevatedGlass
import com.example.ui.theme.HairlineBorder
import com.example.ui.theme.MutedSlate
import com.example.ui.theme.NeuralViolet
import com.example.ui.theme.ObsidianVoid
import com.example.ui.theme.SoftSilver
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/**
 * Modern minimalist splash screen for Arsyx AI with staggered smooth fade-in
 * transitions, prominent logo, subtext, and creative founder signature block.
 */
@Composable
fun SplashScreen(
    onFinished: () -> Unit
) {
    val logoAlpha = remember { Animatable(0f) }
    val logoScale = remember { Animatable(0.88f) }
    val titleAlpha = remember { Animatable(0f) }
    val titleOffsetY = remember { Animatable(20f) }
    val founderAlpha = remember { Animatable(0f) }
    val founderOffsetY = remember { Animatable(14f) }

    val infiniteTransition = rememberInfiniteTransition(label = "splash_aura")
    val auraPulse by infiniteTransition.animateFloat(
        initialValue = 0.65f,
        targetValue = 1.0f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 2200, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "aura_pulse"
    )

    LaunchedEffect(Unit) {
        launch {
            logoAlpha.animateTo(1f, tween(durationMillis = 700, easing = FastOutSlowInEasing))
        }
        launch {
            logoScale.animateTo(1f, tween(durationMillis = 750, easing = FastOutSlowInEasing))
        }
        delay(280L)
        launch {
            titleAlpha.animateTo(1f, tween(durationMillis = 650, easing = FastOutSlowInEasing))
        }
        launch {
            titleOffsetY.animateTo(0f, tween(durationMillis = 650, easing = FastOutSlowInEasing))
        }
        delay(300L)
        launch {
            founderAlpha.animateTo(1f, tween(durationMillis = 650, easing = FastOutSlowInEasing))
        }
        launch {
            founderOffsetY.animateTo(0f, tween(durationMillis = 650, easing = FastOutSlowInEasing))
        }
        delay(1750L)
        onFinished()
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(ObsidianVoid)
            .drawBehind {
                val center = Offset(size.width * 0.5f, size.height * 0.42f)
                drawCircle(
                    brush = Brush.radialGradient(
                        colors = listOf(
                            ElectricCyan.copy(alpha = 0.16f * auraPulse),
                            NeuralViolet.copy(alpha = 0.08f * auraPulse),
                            Color.Transparent
                        ),
                        center = center,
                        radius = size.minDimension * 0.62f
                    ),
                    center = center,
                    radius = size.minDimension * 0.62f
                )
            }
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                onClick = onFinished
            )
            .testTag("splash_continue_surface")
            .statusBarsPadding()
            .navigationBarsPadding()
            .padding(horizontal = 24.dp, vertical = 28.dp)
    ) {
        // Center hero: prominent logo + Arsyx AI wordmark + required subtext
        Column(
            modifier = Modifier
                .align(Alignment.Center)
                .widthIn(max = 460.dp)
                .padding(bottom = 52.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .size(144.dp)
                    .graphicsLayer {
                        alpha = logoAlpha.value
                        scaleX = logoScale.value
                        scaleY = logoScale.value
                    }
            ) {
                Box(
                    modifier = Modifier
                        .size(144.dp)
                        .clip(CircleShape)
                        .background(
                            Brush.radialGradient(
                                colors = listOf(
                                    ElectricCyan.copy(alpha = 0.22f * auraPulse),
                                    Color.Transparent
                                )
                            )
                        )
                )
                Surface(
                    shape = RoundedCornerShape(32.dp),
                    color = ObsidianVoid,
                    border = BorderStroke(
                        width = 1.dp,
                        brush = Brush.linearGradient(
                            colors = listOf(
                                ElectricCyan.copy(alpha = 0.55f),
                                NeuralViolet.copy(alpha = 0.35f)
                            )
                        )
                    ),
                    shadowElevation = 18.dp,
                    modifier = Modifier.size(116.dp)
                ) {
                    Image(
                        painter = painterResource(id = R.drawable.img_arsyx_logo),
                        contentDescription = stringResource(R.string.splash_logo_cd),
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize()
                    )
                }
            }

            Spacer(modifier = Modifier.height(28.dp))

            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                modifier = Modifier.graphicsLayer {
                    alpha = titleAlpha.value
                    translationY = titleOffsetY.value
                }
            ) {
                Text(
                    text = "Arsyx AI",
                    style = MaterialTheme.typography.displayLarge.copy(
                        fontSize = 38.sp,
                        letterSpacing = (-1.0).sp
                    ),
                    color = CrispIce,
                    textAlign = TextAlign.Center
                )

                Spacer(modifier = Modifier.height(10.dp))

                Text(
                    text = stringResource(R.string.splash_subtext),
                    style = MaterialTheme.typography.bodyLarge.copy(
                        fontWeight = FontWeight.Medium,
                        letterSpacing = 0.2.sp
                    ),
                    color = SoftSilver.copy(alpha = 0.88f),
                    textAlign = TextAlign.Center
                )
            }
        }

        // Bottom creative founder signature block
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth()
                .widthIn(max = 420.dp)
                .graphicsLayer {
                    alpha = founderAlpha.value
                    translationY = founderOffsetY.value
                }
                .padding(bottom = 8.dp)
        ) {
            Box(
                modifier = Modifier
                    .width(120.dp)
                    .height(1.dp)
                    .background(
                        Brush.horizontalGradient(
                            colors = listOf(
                                Color.Transparent,
                                ElectricCyan.copy(alpha = 0.65f),
                                NeuralViolet.copy(alpha = 0.65f),
                                Color.Transparent
                            )
                        )
                    )
            )

            Spacer(modifier = Modifier.height(16.dp))

            Surface(
                shape = RoundedCornerShape(50),
                color = ElevatedGlass.copy(alpha = 0.72f),
                border = BorderStroke(1.dp, HairlineBorder.copy(alpha = 0.85f))
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.Center,
                    modifier = Modifier.padding(horizontal = 18.dp, vertical = 10.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .size(7.dp)
                            .clip(CircleShape)
                            .background(ElectricCyan.copy(alpha = auraPulse))
                    )
                    Spacer(modifier = Modifier.width(10.dp))
                    Text(
                        text = stringResource(R.string.splash_founder_signature),
                        style = MaterialTheme.typography.labelLarge.copy(
                            letterSpacing = 0.4.sp
                        ),
                        color = CrispIce
                    )
                }
            }

            Spacer(modifier = Modifier.height(8.dp))

            Text(
                text = "END-TO-END ENCRYPTED • VOICE ENABLED",
                style = MaterialTheme.typography.labelSmall,
                color = MutedSlate.copy(alpha = 0.75f),
                modifier = Modifier.alpha(founderAlpha.value)
            )
        }
    }
}
