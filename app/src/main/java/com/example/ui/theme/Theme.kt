package com.example.ui.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.unit.dp

private val LightColorScheme = lightColorScheme(
    primary = ChalkboardGreen,
    onPrimary = ChalkWhite,
    primaryContainer = ChalkboardElevated,
    onPrimaryContainer = ChalkWhite,
    secondary = ChalkGold,
    onSecondary = ChalkboardDeep,
    secondaryContainer = ChalkGoldSoft,
    onSecondaryContainer = ChalkboardDeep,
    tertiary = MintCorrect,
    onTertiary = PaperSurface,
    tertiaryContainer = MintSoft,
    onTertiaryContainer = MintDeep,
    error = CoralWrong,
    onError = PaperSurface,
    errorContainer = CoralSoft,
    onErrorContainer = CoralDeep,
    background = PaperBg,
    onBackground = InkPrimary,
    surface = PaperSurface,
    onSurface = InkPrimary,
    surfaceVariant = PaperBg,
    onSurfaceVariant = InkSecondary,
    outline = PaperLine,
    outlineVariant = PaperLine
)

private val DarkColorScheme = darkColorScheme(
    primary = ChalkGold,
    onPrimary = ChalkboardDeep,
    primaryContainer = ChalkboardElevated,
    onPrimaryContainer = ChalkWhite,
    secondary = MintCorrect,
    onSecondary = ChalkboardDeep,
    secondaryContainer = ChalkboardGreen,
    onSecondaryContainer = ChalkWhite,
    tertiary = SkyAccent,
    onTertiary = ChalkWhite,
    error = CoralWrong,
    onError = ChalkWhite,
    errorContainer = CoralDeep,
    onErrorContainer = ChalkWhite,
    background = ChalkboardDeep,
    onBackground = ChalkWhite,
    surface = ChalkboardGreen,
    onSurface = ChalkWhite,
    surfaceVariant = ChalkboardElevated,
    onSurfaceVariant = ChalkMuted,
    outline = ChalkMuted.copy(alpha = 0.28f)
)

val AppShapes = Shapes(
    small = RoundedCornerShape(12.dp),
    medium = RoundedCornerShape(16.dp),
    large = RoundedCornerShape(22.dp),
    extraLarge = RoundedCornerShape(28.dp)
)

@Composable
fun MathSprintTheme(
    darkTheme: Boolean = false,
    content: @Composable () -> Unit
) {
    val colorScheme = if (darkTheme) DarkColorScheme else LightColorScheme
    MaterialTheme(
        colorScheme = colorScheme,
        typography = AppTypography,
        shapes = AppShapes,
        content = content
    )
}
