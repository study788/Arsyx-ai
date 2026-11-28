package com.example.ui.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.unit.dp

private val ArsyxDarkColorScheme = darkColorScheme(
    primary = ElectricCyan,
    onPrimary = ObsidianVoid,
    primaryContainer = DeepCyanContainer,
    onPrimaryContainer = CrispIce,
    secondary = NeuralViolet,
    onSecondary = ObsidianVoid,
    secondaryContainer = DeepVioletContainer,
    onSecondaryContainer = CrispIce,
    tertiary = EmeraldShield,
    onTertiary = ObsidianVoid,
    tertiaryContainer = DeepEmeraldContainer,
    onTertiaryContainer = CrispIce,
    background = ObsidianVoid,
    onBackground = CrispIce,
    surface = MidnightSlate,
    onSurface = CrispIce,
    surfaceVariant = ElevatedGlass,
    onSurfaceVariant = SoftSilver,
    surfaceContainerLowest = ObsidianVoid,
    surfaceContainerLow = MidnightSlate,
    surfaceContainer = ElevatedGlass,
    surfaceContainerHigh = ElevatedGlassHigh,
    outline = HairlineBorder,
    outlineVariant = HairlineBorder,
    error = ErrorRose,
    onError = ObsidianVoid,
    errorContainer = ErrorRoseContainer,
    onErrorContainer = CrispIce
)

private val ArsyxShapes = Shapes(
    extraSmall = RoundedCornerShape(8.dp),
    small = RoundedCornerShape(12.dp),
    medium = RoundedCornerShape(16.dp),
    large = RoundedCornerShape(22.dp),
    extraLarge = RoundedCornerShape(28.dp)
)

@Composable
fun ArsyxAiTheme(
    content: @Composable () -> Unit
) {
    MaterialTheme(
        colorScheme = ArsyxDarkColorScheme,
        typography = ArsyxTypography,
        shapes = ArsyxShapes,
        content = content
    )
}
