package com.example.ui.theme

import androidx.compose.ui.graphics.Color

// Obsidian & Frost Slate Foundation
val Obsidian950 = Color(0xFF060B12)
val Obsidian900 = Color(0xFF0A121D)
val Obsidian850 = Color(0xFF0F1A29)
val Obsidian800 = Color(0xFF142336)
val Obsidian750 = Color(0xFF1B2E46)
val Obsidian700 = Color(0xFF243B59)
val Obsidian600 = Color(0xFF33527A)

// Neon & Accent Colors
val NeonCyan = Color(0xFF38BDF8)
val NeonCyanDim = Color(0xFF0284C7)
val NeonViolet = Color(0xFFA855F7)
val NeonVioletDim = Color(0xFF6B21A8)
val NeonEmerald = Color(0xFF00E676)
val NeonAmber = Color(0xFFFFB300)
val NeonCrimson = Color(0xFFEF4444)
val NeonBlue = Color(0xFF38BDF8)

// Text Colors
val TextPrimary = Color(0xFFF1F5F9)
val TextSecondary = Color(0xFF9FB4CC)
val TextMuted = Color(0xFF6D839E)

// Piece Colors (Light Pearl vs Rich Crimson Red)
val PieceWhiteFill = Color(0xFFFAFBFD)
val PieceWhiteStroke = Color(0xFF1E293B)
val PieceRedFill = Color(0xFFC81E28)
val PieceRedStroke = Color(0xFFFFD8DB)

enum class NeonBoardTheme(
    val id: String,
    val label: String,
    val lightSquare: Color,
    val darkSquare: Color,
    val crackColor: Color,
    val borderColor: Color,
    val borderGlow: Color,
    val lastMoveTint: Color,
    val selectedTint: Color,
    val accentColor: Color,
    val coordColor: Color
) {
    CELESTE(
        id = "celeste",
        label = "Celeste",
        lightSquare = Color(0xFFF0F7FC),
        darkSquare = Color(0xFF6EC1E4),
        crackColor = Color(0xFF1F4C68),
        borderColor = Color(0xFF00D4FF),
        borderGlow = Color(0x5500D4FF),
        lastMoveTint = Color(0x44FFB300),
        selectedTint = Color(0x5500E676),
        accentColor = Color(0xFF38BDF8),
        coordColor = Color(0xFF0E3A55)
    ),
    CYAN(
        id = "cyan",
        label = "Cian Neón",
        lightSquare = Color(0xFF18263D),
        darkSquare = Color(0xFF0C1322),
        crackColor = Color(0xFF3B668D),
        borderColor = Color(0xFF00E5FF),
        borderGlow = Color(0x5500E5FF),
        lastMoveTint = Color(0x3D00E5FF),
        selectedTint = Color(0x5500E676),
        accentColor = Color(0xFF00E5FF),
        coordColor = Color(0xFF7DD3FC)
    ),
    VIOLET(
        id = "violet",
        label = "Púrpura",
        lightSquare = Color(0xFF21183A),
        darkSquare = Color(0xFF110C21),
        crackColor = Color(0xFF5D4391),
        borderColor = Color(0xFFA855F7),
        borderGlow = Color(0x55A855F7),
        lastMoveTint = Color(0x3DA855F7),
        selectedTint = Color(0x5500E5FF),
        accentColor = NeonViolet,
        coordColor = Color(0xFFD8B4FE)
    ),
    EMERALD(
        id = "emerald",
        label = "Esmeralda",
        lightSquare = Color(0xFF122826),
        darkSquare = Color(0xFF091616),
        crackColor = Color(0xFF2C6B5E),
        borderColor = Color(0xFF00E676),
        borderGlow = Color(0x5500E676),
        lastMoveTint = Color(0x3D00E676),
        selectedTint = Color(0x55FFB300),
        accentColor = NeonEmerald,
        coordColor = Color(0xFF6EE7B7)
    );

    companion object {
        fun fromId(id: String): NeonBoardTheme =
            entries.firstOrNull { it.id == id } ?: CELESTE
    }
}
