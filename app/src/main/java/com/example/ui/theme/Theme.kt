package com.example.ui.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.unit.dp

val LocalBoardTheme = staticCompositionLocalOf { NeonBoardTheme.CYAN }

private val NeonShapes = Shapes(
    small = RoundedCornerShape(8.dp),
    medium = RoundedCornerShape(12.dp),
    large = RoundedCornerShape(16.dp),
    extraLarge = RoundedCornerShape(24.dp)
)

@Composable
fun NeonChessTheme(
    boardTheme: NeonBoardTheme = NeonBoardTheme.CYAN,
    content: @Composable () -> Unit
) {
    val colorScheme = darkColorScheme(
        primary = boardTheme.accentColor,
        onPrimary = Obsidian950,
        primaryContainer = Obsidian750,
        onPrimaryContainer = boardTheme.accentColor,
        secondary = NeonViolet,
        onSecondary = Obsidian950,
        secondaryContainer = Obsidian750,
        onSecondaryContainer = TextPrimary,
        tertiary = NeonEmerald,
        onTertiary = Obsidian950,
        tertiaryContainer = Obsidian800,
        onTertiaryContainer = NeonEmerald,
        background = Obsidian900,
        onBackground = TextPrimary,
        surface = Obsidian850,
        onSurface = TextPrimary,
        surfaceVariant = Obsidian800,
        onSurfaceVariant = TextSecondary,
        surfaceContainerLowest = Obsidian950,
        surfaceContainerLow = Obsidian850,
        surfaceContainer = Obsidian800,
        surfaceContainerHigh = Obsidian750,
        surfaceContainerHighest = Obsidian700,
        outline = Obsidian600,
        outlineVariant = Obsidian700,
        error = NeonCrimson,
        onError = TextPrimary
    )

    CompositionLocalProvider(LocalBoardTheme provides boardTheme) {
        MaterialTheme(
            colorScheme = colorScheme,
            typography = AppTypography,
            shapes = NeonShapes,
            content = content
        )
    }
}
