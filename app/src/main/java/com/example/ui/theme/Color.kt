package com.example.ui.theme

import androidx.compose.ui.graphics.Color

// Obsidian Dark Foundation
val Obsidian950 = Color(0xFF060910)
val Obsidian900 = Color(0xFF090D16)
val Obsidian850 = Color(0xFF0D1422)
val Obsidian800 = Color(0xFF121B2E)
val Obsidian750 = Color(0xFF17233B)
val Obsidian700 = Color(0xFF1E2D4A)
val Obsidian600 = Color(0xFF2B3F66)

// Neon Accents
val NeonCyan = Color(0xFF00E5FF)
val NeonCyanDim = Color(0xFF007A8C)
val NeonViolet = Color(0xFFA855F7)
val NeonVioletDim = Color(0xFF6B21A8)
val NeonEmerald = Color(0xFF00E676)
val NeonAmber = Color(0xFFFFB300)
val NeonCrimson = Color(0xFFFF3D71)
val NeonBlue = Color(0xFF38BDF8)

// Text Colors
val TextPrimary = Color(0xFFF1F5F9)
val TextSecondary = Color(0xFF94A3B8)
val TextMuted = Color(0xFF64748B)

// Piece Colors
val PieceWhiteFill = Color(0xFFF8FAFC)
val PieceWhiteStroke = Color(0xFF0F172A)
val PieceBlackFill = Color(0xFF141B2D)
val PieceBlackStroke = Color(0xFFE2E8F0)

enum class NeonBoardTheme(
    val id: String,
    val label: String,
    val lightSquare: Color,
    val darkSquare: Color,
    val borderColor: Color,
    val borderGlow: Color,
    val lastMoveTint: Color,
    val selectedTint: Color,
    val accentColor: Color
) {
    CYAN(
        id = "cyan",
        label = "Cian Neón",
        lightSquare = Color(0xFF18263D),
        darkSquare = Color(0xFF0C1322),
        borderColor = Color(0xFF00E5FF),
        borderGlow = Color(0x5500E5FF),
        lastMoveTint = Color(0x3D00E5FF),
        selectedTint = Color(0x5500E676),
        accentColor = NeonCyan
    ),
    VIOLET(
        id = "violet",
        label = "Púrpura",
        lightSquare = Color(0xFF21183A),
        darkSquare = Color(0xFF110C21),
        borderColor = Color(0xFFA855F7),
        borderGlow = Color(0x55A855F7),
        lastMoveTint = Color(0x3DA855F7),
        selectedTint = Color(0x5500E5FF),
        accentColor = NeonViolet
    ),
    EMERALD(
        id = "emerald",
        label = "Esmeralda",
        lightSquare = Color(0xFF122826),
        darkSquare = Color(0xFF091616),
        borderColor = Color(0xFF00E676),
        borderGlow = Color(0x5500E676),
        lastMoveTint = Color(0x3D00E676),
        selectedTint = Color(0x55FFB300),
        accentColor = NeonEmerald
    ),
    AMBER(
        id = "amber",
        label = "Ámbar",
        lightSquare = Color(0xFF2A2018),
        darkSquare = Color(0xFF14100D),
        borderColor = Color(0xFFFFB300),
        borderGlow = Color(0x55FFB300),
        lastMoveTint = Color(0x3DFFB300),
        selectedTint = Color(0x5500E5FF),
        accentColor = NeonAmber
    );

    companion object {
        fun fromId(id: String): NeonBoardTheme =
            entries.firstOrNull { it.id == id } ?: CYAN
    }
}
