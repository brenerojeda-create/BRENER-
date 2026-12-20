package com.example.data

enum class PieceCountRule(val label: String, val spokenLabel: String) {
    ANY("*", "Cualquiera"),
    NONE("0", "0"),
    ONE("1", "1"),
    TWO_OR_MORE("2+", "2+");

    fun matches(count: Int): Boolean = when (this) {
        ANY -> true
        NONE -> count == 0
        ONE -> count == 1
        TWO_OR_MORE -> count >= 2
    }
}

data class PieceSideRule(
    val enabled: Boolean = false,
    val white: PieceCountRule = PieceCountRule.ANY,
    val black: PieceCountRule = PieceCountRule.ANY
) {
    fun isEffectivelyActive(): Boolean =
        enabled && (white != PieceCountRule.ANY || black != PieceCountRule.ANY)

    fun matches(whiteCount: Int, blackCount: Int): Boolean {
        if (!enabled) return true
        return white.matches(whiteCount) && black.matches(blackCount)
    }
}

data class MaterialCounts(
    val wp: Int = 0,
    val wn: Int = 0,
    val wb: Int = 0,
    val wr: Int = 0,
    val wq: Int = 0,
    val bp: Int = 0,
    val bn: Int = 0,
    val bb: Int = 0,
    val br: Int = 0,
    val bq: Int = 0
)

/**
 * Per-side piece filter for large PGN databases (kings are always present and ignored).
 * Supports singular (1), plural (2+, including promotions), none (0), or any (*) per side.
 */
data class PieceMaterialFilter(
    val queens: PieceSideRule = PieceSideRule(),
    val rooks: PieceSideRule = PieceSideRule(),
    val bishops: PieceSideRule = PieceSideRule(),
    val knights: PieceSideRule = PieceSideRule(),
    val pawns: PieceSideRule = PieceSideRule(),
    val allowColorSwap: Boolean = true
) {
    val isActive: Boolean
        get() = queens.isEffectivelyActive() ||
            rooks.isEffectivelyActive() ||
            bishops.isEffectivelyActive() ||
            knights.isEffectivelyActive() ||
            pawns.isEffectivelyActive()

    fun matches(m: MaterialCounts): Boolean {
        if (!isActive) return true
        val direct = queens.matches(m.wq, m.bq) &&
            rooks.matches(m.wr, m.br) &&
            bishops.matches(m.wb, m.bb) &&
            knights.matches(m.wn, m.bn) &&
            pawns.matches(m.wp, m.bp)
        if (direct) return true
        if (!allowColorSwap) return false
        return queens.matches(m.bq, m.wq) &&
            rooks.matches(m.br, m.wr) &&
            bishops.matches(m.bb, m.wb) &&
            knights.matches(m.bn, m.wn) &&
            pawns.matches(m.bp, m.wp)
    }

    fun shortSummary(): String {
        if (!isActive) return ""
        val parts = mutableListOf<String>()
        if (queens.isEffectivelyActive()) parts.add("D:${queens.white.label}/${queens.black.label}")
        if (rooks.isEffectivelyActive()) parts.add("T:${rooks.white.label}/${rooks.black.label}")
        if (bishops.isEffectivelyActive()) parts.add("A:${bishops.white.label}/${bishops.black.label}")
        if (knights.isEffectivelyActive()) parts.add("C:${knights.white.label}/${knights.black.label}")
        if (pawns.isEffectivelyActive()) parts.add("P:${pawns.white.label}/${pawns.black.label}")
        val swap = if (allowColorSwap) " ↔" else ""
        return parts.joinToString(" · ") + swap
    }

    companion object {
        val EMPTY = PieceMaterialFilter()

        fun countFromFen(fen: String): MaterialCounts {
            var wp = 0; var wn = 0; var wb = 0; var wr = 0; var wq = 0
            var bp = 0; var bn = 0; var bb = 0; var br = 0; var bq = 0
            for (ch in fen) {
                if (ch == ' ') break
                when (ch) {
                    'P' -> wp++
                    'N' -> wn++
                    'B' -> wb++
                    'R' -> wr++
                    'Q' -> wq++
                    'p' -> bp++
                    'n' -> bn++
                    'b' -> bb++
                    'r' -> br++
                    'q' -> bq++
                }
            }
            return MaterialCounts(wp, wn, wb, wr, wq, bp, bn, bb, br, bq)
        }
    }
}
