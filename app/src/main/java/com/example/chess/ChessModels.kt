package com.example.chess

enum class PieceColor {
    WHITE, BLACK;

    fun opposite(): PieceColor = if (this == WHITE) BLACK else WHITE
}

enum class PieceType(val code: Int, val symbol: Char, val value: Int, val spanishName: String) {
    PAWN(1, 'P', 100, "Peón"),
    KNIGHT(2, 'N', 320, "Caballo"),
    BISHOP(3, 'B', 330, "Alfil"),
    ROOK(4, 'R', 500, "Torre"),
    QUEEN(5, 'Q', 900, "Dama"),
    KING(6, 'K', 20000, "Rey");

    companion object {
        fun fromCode(absCode: Int): PieceType? = when (absCode) {
            1 -> PAWN
            2 -> KNIGHT
            3 -> BISHOP
            4 -> ROOK
            5 -> QUEEN
            6 -> KING
            else -> null
        }

        fun fromChar(ch: Char): PieceType? = when (ch.uppercaseChar()) {
            'P' -> PAWN
            'N' -> KNIGHT
            'B' -> BISHOP
            'R' -> ROOK
            'Q' -> QUEEN
            'K' -> KING
            else -> null
        }
    }
}

data class Piece(
    val color: PieceColor,
    val type: PieceType
) {
    fun toEncoded(): Int = if (color == PieceColor.WHITE) type.code else -type.code

    companion object {
        fun fromEncoded(value: Int): Piece? {
            if (value == 0) return null
            val color = if (value > 0) PieceColor.WHITE else PieceColor.BLACK
            val type = PieceType.fromCode(kotlin.math.abs(value)) ?: return null
            return Piece(color, type)
        }
    }
}

data class ChessMove(
    val from: Int, // 0..63 where 0 = a1, 7 = h1, 56 = a8, 63 = h8
    val to: Int,
    val promotion: PieceType? = null,
    val isCapture: Boolean = false,
    val isEnPassant: Boolean = false,
    val isCastleKingSide: Boolean = false,
    val isCastleQueenSide: Boolean = false
) {
    val fromFile: Int get() = from and 7
    val fromRank: Int get() = from ushr 3
    val toFile: Int get() = to and 7
    val toRank: Int get() = to ushr 3

    fun toUci(): String {
        val base = "${squareToAlgebraic(from)}${squareToAlgebraic(to)}"
        return if (promotion != null) "$base${promotion.symbol.lowercaseChar()}" else base
    }

    override fun equals(other: Any?): Boolean {
        if (this === other) return true
        if (other !is ChessMove) return false
        return from == other.from && to == other.to && promotion == other.promotion
    }

    override fun hashCode(): Int = (from shl 10) or (to shl 4) or (promotion?.code ?: 0)
}

enum class GameStatus(val isOver: Boolean, val spanishLabel: String) {
    IN_PROGRESS(false, "En curso"),
    CHECK(false, "Jaque"),
    CHECKMATE_WHITE_WINS(true, "Jaque mate · Ganan Blancas"),
    CHECKMATE_BLACK_WINS(true, "Jaque mate · Ganan Negras"),
    STALEMATE(true, "Ahogado · Tablas"),
    DRAW_FIFTY_MOVES(true, "Tablas · Regla de 50 jugadas"),
    DRAW_REPETITION(true, "Tablas · Triple repetición"),
    DRAW_INSUFFICIENT_MATERIAL(true, "Tablas · Material insuficiente")
}

enum class MoveClassification(val label: String, val glyph: String, val maxCpLoss: Int) {
    BRILLIANT("Brillante", "!!", -1),
    BEST("Mejor jugada", "★", 10),
    EXCELLENT("Excelente", "!", 30),
    GOOD("Buena", "✓", 65),
    INACCURACY("Imprecisión", "?!", 130),
    MISTAKE("Error", "?", 260),
    BLUNDER("Error grave", "??", Int.MAX_VALUE);

    companion object {
        fun fromCpLoss(cpLoss: Int): MoveClassification = when {
            cpLoss <= 10 -> BEST
            cpLoss <= 30 -> EXCELLENT
            cpLoss <= 65 -> GOOD
            cpLoss <= 130 -> INACCURACY
            cpLoss <= 260 -> MISTAKE
            else -> BLUNDER
        }
    }
}

data class MoveRecord(
    val move: ChessMove,
    val san: String,
    val uci: String,
    val fenAfter: String,
    val evalCpWhite: Int? = null,
    val mateWhite: Int? = null,
    val classification: MoveClassification? = null,
    val bestMoveUci: String? = null,
    val cpLoss: Int? = null,
    val depth: Int? = null,
    val comment: String = "",
    val nags: List<Int> = emptyList(),
    val nodeId: String = ""
)

data class BoardSnapshot(
    val pieces: IntArray,
    val sideToMove: PieceColor,
    val castlingRights: Int,
    val enPassantSquare: Int,
    val halfMoveClock: Int,
    val fullMoveNumber: Int,
    val status: GameStatus,
    val checkedKingSquare: Int?,
    val lastMove: ChessMove?,
    val fen: String,
    val capturedByWhite: List<PieceType>,
    val capturedByBlack: List<PieceType>,
    val materialBalanceWhite: Int
) {
    override fun equals(other: Any?): Boolean {
        if (this === other) return true
        if (other !is BoardSnapshot) return false
        return fen == other.fen && lastMove == other.lastMove && status == other.status
    }

    override fun hashCode(): Int = fen.hashCode() * 31 + (lastMove?.hashCode() ?: 0)
}

data class CaptureGhost(
    val piece: Piece,
    val square: Int,
    val id: Long
)

fun squareIndex(file: Int, rank: Int): Int = (rank shl 3) or file
fun squareFile(sq: Int): Int = sq and 7
fun squareRank(sq: Int): Int = sq ushr 3

fun squareToAlgebraic(sq: Int): String {
    val file = ('a' + (sq and 7))
    val rank = ('1' + (sq ushr 3))
    return "$file$rank"
}

fun algebraicToSquare(text: String): Int {
    if (text.length < 2) return -1
    val f = text[0].lowercaseChar() - 'a'
    val r = text[1] - '1'
    if (f !in 0..7 || r !in 0..7) return -1
    return (r shl 3) or f
}
