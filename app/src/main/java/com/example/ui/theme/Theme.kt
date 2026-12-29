package com.example.ui.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.unit.dp

private val ColorBorderSubtle = AsphaltStroke.copy(alpha = 0.55f)

private val CerroBravoColorScheme = darkColorScheme(
    primary = RaceAmber,
    onPrimary = AsphaltObsidian,
    primaryContainer = RaceAmberContainer,
    onPrimaryContainer = RaceAmberBright,
    secondary = RaceCrimson,
    onSecondary = TextPrimary,
    secondaryContainer = RaceCrimsonContainer,
    onSecondaryContainer = TextPrimary,
    tertiary = ArgentinaSky,
    onTertiary = AsphaltObsidian,
    tertiaryContainer = ArgentinaSkyContainer,
    onTertiaryContainer = TextPrimary,
    background = AsphaltObsidian,
    onBackground = TextPrimary,
    surface = AsphaltNight,
    onSurface = TextPrimary,
    surfaceVariant = AsphaltSlate,
    onSurfaceVariant = TextSecondary,
    surfaceContainerLowest = AsphaltObsidian,
    surfaceContainerLow = AsphaltNight,
    surfaceContainer = AsphaltSlate,
    surfaceContainerHigh = AsphaltRaised,
    surfaceContainerHighest = AsphaltStroke,
    outline = AsphaltStroke,
    outlineVariant = ColorBorderSubtle,
    error = RaceCrimson,
    onError = TextPrimary,
)

val CerroBravoShapes = Shapes(
    small = RoundedCornerShape(8.dp),
    medium = RoundedCornerShape(14.dp),
    large = RoundedCornerShape(20.dp),
    extraLarge = RoundedCornerShape(28.dp),
)

@Composable
fun CerroBravoTheme(
    content: @Composable () -> Unit,
) {
    MaterialTheme(
        colorScheme = CerroBravoColorScheme,
        typography = CerroBravoTypography,
        shapes = CerroBravoShapes,
        content = content,
    )
}
