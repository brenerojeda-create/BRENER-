package com.example.chess

import kotlin.math.abs

/**
 * High-performance chess board with full legal rules, Zobrist hashing, FEN/SAN/UCI support,
 * and make/unmake undo stack suitable for both UI state and alpha-beta engine search.
 */
class ChessBoard {
    // 0 = empty, +1..+6 = White P,N,B,R,Q,K, -1..-6 = Black P,N,B,R,Q,K
    val squares = IntArray(64)
    var sideToMove: PieceColor = PieceColor.WHITE
    // Bitmask: 1=WK, 2=WQ, 4=BK, 8=BQ
    var castlingRights: Int = 0b1111
    var enPassantSquare: Int = -1
    var halfMoveClock: Int = 0
    var fullMoveNumber: Int = 1
    var zobristHash: Long = 0L
    var whiteKingSq: Int = 4
    var blackKingSq: Int = 60

    private val undoStack = ArrayDeque<UndoState>()
    private val positionHashes = ArrayList<Long>()

    private data class UndoState(
        val capturedPiece: Int,
        val castlingRights: Int,
        val enPassantSquare: Int,
        val halfMoveClock: Int,
        val fullMoveNumber: Int,
        val zobristHash: Long,
        val whiteKingSq: Int,
        val blackKingSq: Int
    )

    init {
        reset()
    }

    fun copy(): ChessBoard {
        val clone = ChessBoard()
        squares.copyInto(clone.squares)
        clone.sideToMove = sideToMove
        clone.castlingRights = castlingRights
        clone.enPassantSquare = enPassantSquare
        clone.halfMoveClock = halfMoveClock
        clone.fullMoveNumber = fullMoveNumber
        clone.zobristHash = zobristHash
        clone.whiteKingSq = whiteKingSq
        clone.blackKingSq = blackKingSq
        clone.positionHashes.clear()
        clone.positionHashes.addAll(positionHashes)
        return clone
    }

    fun reset() {
        loadFen(STARTING_FEN)
    }

    fun loadFen(fen: String): Boolean {
        val parts = fen.trim().split(Regex("\\s+"))
        if (parts.isEmpty()) return false
        val rows = parts[0].split("/")
        if (rows.size != 8) return false

        squares.fill(0)
        whiteKingSq = -1
        blackKingSq = -1

        for (r in 0..7) {
            val rank = 7 - r
            var file = 0
            for (ch in rows[r]) {
                if (ch.isDigit()) {
                    file += ch - '0'
                } else {
                    if (file > 7) return false
                    val type = PieceType.fromChar(ch) ?: return false
                    val encoded = if (ch.isUpperCase()) type.code else -type.code
                    val sq = squareIndex(file, rank)
                    squares[sq] = encoded
                    if (encoded == 6) whiteKingSq = sq
                    if (encoded == -6) blackKingSq = sq
                    file++
                }
            }
            if (file != 8) return false
        }

        if (whiteKingSq == -1 || blackKingSq == -1) return false

        sideToMove = if (parts.getOrNull(1) == "b") PieceColor.BLACK else PieceColor.WHITE

        castlingRights = 0
        val castleStr = parts.getOrNull(2) ?: "-"
        if ('K' in castleStr) castlingRights = castlingRights or CASTLE_WK
        if ('Q' in castleStr) castlingRights = castlingRights or CASTLE_WQ
        if ('k' in castleStr) castlingRights = castlingRights or CASTLE_BK
        if ('q' in castleStr) castlingRights = castlingRights or CASTLE_BQ

        val epStr = parts.getOrNull(3) ?: "-"
        enPassantSquare = if (epStr == "-") -1 else algebraicToSquare(epStr)

        halfMoveClock = parts.getOrNull(4)?.toIntOrNull() ?: 0
        fullMoveNumber = parts.getOrNull(5)?.toIntOrNull()?.coerceAtLeast(1) ?: 1

        undoStack.clear()
        zobristHash = computeZobristHash()
        positionHashes.clear()
        positionHashes.add(zobristHash)
        return true
    }

    fun toFen(): String {
        val sb = StringBuilder(80)
        for (rank in 7 downTo 0) {
            var empty = 0
            for (file in 0..7) {
                val p = squares[squareIndex(file, rank)]
                if (p == 0) {
                    empty++
                } else {
                    if (empty > 0) {
                        sb.append(empty)
                        empty = 0
                    }
                    val type = PieceType.fromCode(abs(p))!!
                    sb.append(if (p > 0) type.symbol else type.symbol.lowercaseChar())
                }
            }
            if (empty > 0) sb.append(empty)
            if (rank > 0) sb.append('/')
        }
        sb.append(if (sideToMove == PieceColor.WHITE) " w " else " b ")
        if (castlingRights == 0) {
            sb.append('-')
        } else {
            if ((castlingRights and CASTLE_WK) != 0) sb.append('K')
            if ((castlingRights and CASTLE_WQ) != 0) sb.append('Q')
            if ((castlingRights and CASTLE_BK) != 0) sb.append('k')
            if ((castlingRights and CASTLE_BQ) != 0) sb.append('q')
        }
        sb.append(' ')
        sb.append(if (enPassantSquare == -1) "-" else squareToAlgebraic(enPassantSquare))
        sb.append(' ').append(halfMoveClock).append(' ').append(fullMoveNumber)
        return sb.toString()
    }

    fun pieceAt(sq: Int): Piece? = if (sq in 0..63) Piece.fromEncoded(squares[sq]) else null

    fun isInCheck(color: PieceColor = sideToMove): Boolean {
        val kingSq = if (color == PieceColor.WHITE) whiteKingSq else blackKingSq
        return if (kingSq == -1) false else isSquareAttacked(kingSq, color.opposite())
    }

    fun isSquareAttacked(sq: Int, byColor: PieceColor): Boolean {
        val file = sq and 7
        val rank = sq ushr 3
        val sign = if (byColor == PieceColor.WHITE) 1 else -1

        // Pawns
        val pawnAttackRank = rank - sign
        if (pawnAttackRank in 0..7) {
            if (file > 0 && squares[squareIndex(file - 1, pawnAttackRank)] == sign * 1) return true
            if (file < 7 && squares[squareIndex(file + 1, pawnAttackRank)] == sign * 1) return true
        }

        // Knights
        for (i in 0 until 8) {
            val nf = file + KNIGHT_DF[i]
            val nr = rank + KNIGHT_DR[i]
            if (nf in 0..7 && nr in 0..7 && squares[squareIndex(nf, nr)] == sign * 2) return true
        }

        // King
        for (df in -1..1) {
            for (dr in -1..1) {
                if (df == 0 && dr == 0) continue
                val kf = file + df
                val kr = rank + dr
                if (kf in 0..7 && kr in 0..7 && squares[squareIndex(kf, kr)] == sign * 6) return true
            }
        }

        // Orthogonal sliders (Rook / Queen)
        for (d in 0 until 4) {
            var cf = file + ORTHO_DF[d]
            var cr = rank + ORTHO_DR[d]
            while (cf in 0..7 && cr in 0..7) {
                val p = squares[squareIndex(cf, cr)]
                if (p != 0) {
                    if (p == sign * 4 || p == sign * 5) return true
                    break
                }
                cf += ORTHO_DF[d]
                cr += ORTHO_DR[d]
            }
        }

        // Diagonal sliders (Bishop / Queen)
        for (d in 0 until 4) {
            var cf = file + DIAG_DF[d]
            var cr = rank + DIAG_DR[d]
            while (cf in 0..7 && cr in 0..7) {
                val p = squares[squareIndex(cf, cr)]
                if (p != 0) {
                    if (p == sign * 3 || p == sign * 5) return true
                    break
                }
                cf += DIAG_DF[d]
                cr += DIAG_DR[d]
            }
        }

        return false
    }

    fun generateLegalMoves(capturesOnly: Boolean = false): List<ChessMove> {
        val pseudo = ArrayList<ChessMove>(48)
        generatePseudoLegalMoves(pseudo, capturesOnly)
        val legal = ArrayList<ChessMove>(pseudo.size)
        val movingColor = sideToMove
        for (move in pseudo) {
            makeMoveInternal(move, trackHashList = false)
            val leavesKingInCheck = isInCheck(movingColor)
            unmakeMoveInternal(trackHashList = false)
            if (!leavesKingInCheck) {
                legal.add(move)
            }
        }
        return legal
    }

    fun legalMovesFrom(fromSq: Int): List<ChessMove> =
        generateLegalMoves(false).filter { it.from == fromSq }

    private fun generatePseudoLegalMoves(out: MutableList<ChessMove>, capturesOnly: Boolean) {
        val color = sideToMove
        val sign = if (color == PieceColor.WHITE) 1 else -1
        val enemySign = -sign

        for (sq in 0..63) {
            val piece = squares[sq]
            if (piece == 0 || (if (color == PieceColor.WHITE) piece < 0 else piece > 0)) continue
            val typeCode = abs(piece)
            val file = sq and 7
            val rank = sq ushr 3

            when (typeCode) {
                1 -> { // Pawn
                    val forward = rank + sign
                    val startRank = if (color == PieceColor.WHITE) 1 else 6
                    val promoRank = if (color == PieceColor.WHITE) 7 else 0

                    if (!capturesOnly && forward in 0..7) {
                        val oneStep = squareIndex(file, forward)
                        if (squares[oneStep] == 0) {
                            if (forward == promoRank) {
                                addPromotions(out, sq, oneStep, false)
                            } else {
                                out.add(ChessMove(sq, oneStep))
                                if (rank == startRank) {
                                    val twoStep = squareIndex(file, rank + 2 * sign)
                                    if (squares[twoStep] == 0) {
                                        out.add(ChessMove(sq, twoStep))
                                    }
                                }
                            }
                        }
                    }

                    if (forward in 0..7) {
                        for (df in intArrayOf(-1, 1)) {
                            val tf = file + df
                            if (tf !in 0..7) continue
                            val targetSq = squareIndex(tf, forward)
                            val targetPiece = squares[targetSq]
                            if (targetPiece != 0 && (if (color == PieceColor.WHITE) targetPiece < 0 else targetPiece > 0)) {
                                if (forward == promoRank) {
                                    addPromotions(out, sq, targetSq, true)
                                } else {
                                    out.add(ChessMove(sq, targetSq, isCapture = true))
                                }
                            } else if (targetSq == enPassantSquare) {
                                out.add(ChessMove(sq, targetSq, isCapture = true, isEnPassant = true))
                            }
                        }
                    }
                }
                2 -> { // Knight
                    for (i in 0 until 8) {
                        val tf = file + KNIGHT_DF[i]
                        val tr = rank + KNIGHT_DR[i]
                        if (tf !in 0..7 || tr !in 0..7) continue
                        val targetSq = squareIndex(tf, tr)
                        val target = squares[targetSq]
                        if (target == 0) {
                            if (!capturesOnly) out.add(ChessMove(sq, targetSq))
                        } else if ((target > 0) == (enemySign > 0)) {
                            out.add(ChessMove(sq, targetSq, isCapture = true))
                        }
                    }
                }
                3 -> generateSliding(out, sq, file, rank, DIAG_DF, DIAG_DR, enemySign, capturesOnly)
                4 -> generateSliding(out, sq, file, rank, ORTHO_DF, ORTHO_DR, enemySign, capturesOnly)
                5 -> {
                    generateSliding(out, sq, file, rank, DIAG_DF, DIAG_DR, enemySign, capturesOnly)
                    generateSliding(out, sq, file, rank, ORTHO_DF, ORTHO_DR, enemySign, capturesOnly)
                }
                6 -> { // King
                    for (df in -1..1) {
                        for (dr in -1..1) {
                            if (df == 0 && dr == 0) continue
                            val tf = file + df
                            val tr = rank + dr
                            if (tf !in 0..7 || tr !in 0..7) continue
                            val targetSq = squareIndex(tf, tr)
                            val target = squares[targetSq]
                            if (target == 0) {
                                if (!capturesOnly) out.add(ChessMove(sq, targetSq))
                            } else if ((target > 0) == (enemySign > 0)) {
                                out.add(ChessMove(sq, targetSq, isCapture = true))
                            }
                        }
                    }
                    if (!capturesOnly) {
                        if (color == PieceColor.WHITE && sq == 4) {
                            if ((castlingRights and CASTLE_WK) != 0 &&
                                squares[5] == 0 && squares[6] == 0 && squares[7] == 4 &&
                                !isSquareAttacked(4, PieceColor.BLACK) &&
                                !isSquareAttacked(5, PieceColor.BLACK) &&
                                !isSquareAttacked(6, PieceColor.BLACK)
                            ) {
                                out.add(ChessMove(4, 6, isCastleKingSide = true))
                            }
                            if ((castlingRights and CASTLE_WQ) != 0 &&
                                squares[3] == 0 && squares[2] == 0 && squares[1] == 0 && squares[0] == 4 &&
                                !isSquareAttacked(4, PieceColor.BLACK) &&
                                !isSquareAttacked(3, PieceColor.BLACK) &&
                                !isSquareAttacked(2, PieceColor.BLACK)
                            ) {
                                out.add(ChessMove(4, 2, isCastleQueenSide = true))
                            }
                        } else if (color == PieceColor.BLACK && sq == 60) {
                            if ((castlingRights and CASTLE_BK) != 0 &&
                                squares[61] == 0 && squares[62] == 0 && squares[63] == -4 &&
                                !isSquareAttacked(60, PieceColor.WHITE) &&
                                !isSquareAttacked(61, PieceColor.WHITE) &&
                                !isSquareAttacked(62, PieceColor.WHITE)
                            ) {
                                out.add(ChessMove(60, 62, isCastleKingSide = true))
                            }
                            if ((castlingRights and CASTLE_BQ) != 0 &&
                                squares[59] == 0 && squares[58] == 0 && squares[57] == 0 && squares[56] == -4 &&
                                !isSquareAttacked(60, PieceColor.WHITE) &&
                                !isSquareAttacked(59, PieceColor.WHITE) &&
                                !isSquareAttacked(58, PieceColor.WHITE)
                            ) {
                                out.add(ChessMove(60, 58, isCastleQueenSide = true))
                            }
                        }
                    }
                }
            }
        }
    }

    private fun generateSliding(
        out: MutableList<ChessMove>,
        sq: Int,
        file: Int,
        rank: Int,
        dfs: IntArray,
        drs: IntArray,
        enemySign: Int,
        capturesOnly: Boolean
    ) {
        for (d in 0 until 4) {
            var cf = file + dfs[d]
            var cr = rank + drs[d]
            while (cf in 0..7 && cr in 0..7) {
                val targetSq = squareIndex(cf, cr)
                val target = squares[targetSq]
                if (target == 0) {
                    if (!capturesOnly) out.add(ChessMove(sq, targetSq))
                } else {
                    if ((target > 0) == (enemySign > 0)) {
                        out.add(ChessMove(sq, targetSq, isCapture = true))
                    }
                    break
                }
                cf += dfs[d]
                cr += drs[d]
            }
        }
    }

    private fun addPromotions(out: MutableList<ChessMove>, from: Int, to: Int, capture: Boolean) {
        out.add(ChessMove(from, to, PieceType.QUEEN, isCapture = capture))
        out.add(ChessMove(from, to, PieceType.ROOK, isCapture = capture))
        out.add(ChessMove(from, to, PieceType.BISHOP, isCapture = capture))
        out.add(ChessMove(from, to, PieceType.KNIGHT, isCapture = capture))
    }

    fun makeMove(move: ChessMove) {
        makeMoveInternal(move, trackHashList = true)
    }

    fun unmakeMove(move: ChessMove) {
        unmakeMoveInternal(move, trackHashList = true)
    }

    private var lastUndoMove: ChessMove? = null
    private val moveStack = ArrayDeque<ChessMove>()

    private fun makeMoveInternal(move: ChessMove, trackHashList: Boolean) {
        val moving = squares[move.from]
        val captured = if (move.isEnPassant) {
            val capSq = if (sideToMove == PieceColor.WHITE) move.to - 8 else move.to + 8
            squares[capSq]
        } else {
            squares[move.to]
        }

        undoStack.addLast(
            UndoState(
                capturedPiece = captured,
                castlingRights = castlingRights,
                enPassantSquare = enPassantSquare,
                halfMoveClock = halfMoveClock,
                fullMoveNumber = fullMoveNumber,
                zobristHash = zobristHash,
                whiteKingSq = whiteKingSq,
                blackKingSq = blackKingSq
            )
        )
        moveStack.addLast(move)

        var h = zobristHash
        // Remove old castling & enPassant
        h = h xor ZOBRIST_CASTLING[castlingRights]
        if (enPassantSquare != -1) h = h xor ZOBRIST_EP[enPassantSquare and 7]

        // Remove moving piece from origin
        h = h xor zobristPiece(moving, move.from)
        squares[move.from] = 0

        // Remove captured piece
        if (move.isEnPassant) {
            val capSq = if (sideToMove == PieceColor.WHITE) move.to - 8 else move.to + 8
            h = h xor zobristPiece(captured, capSq)
            squares[capSq] = 0
        } else if (captured != 0) {
            h = h xor zobristPiece(captured, move.to)
        }

        // Place moved/promoted piece
        val placed = if (move.promotion != null) {
            if (sideToMove == PieceColor.WHITE) move.promotion.code else -move.promotion.code
        } else {
            moving
        }
        squares[move.to] = placed
        h = h xor zobristPiece(placed, move.to)

        // Update king square & castling rook
        if (moving == 6) whiteKingSq = move.to
        else if (moving == -6) blackKingSq = move.to

        if (move.isCastleKingSide) {
            val rf = if (sideToMove == PieceColor.WHITE) 7 else 63
            val rt = if (sideToMove == PieceColor.WHITE) 5 else 61
            val r = squares[rf]
            h = h xor zobristPiece(r, rf) xor zobristPiece(r, rt)
            squares[rf] = 0
            squares[rt] = r
        } else if (move.isCastleQueenSide) {
            val rf = if (sideToMove == PieceColor.WHITE) 0 else 56
            val rt = if (sideToMove == PieceColor.WHITE) 3 else 59
            val r = squares[rf]
            h = h xor zobristPiece(r, rf) xor zobristPiece(r, rt)
            squares[rf] = 0
            squares[rt] = r
        }

        // Update castling rights
        castlingRights = castlingRights and CASTLE_MASK[move.from] and CASTLE_MASK[move.to]

        // Update en passant square
        enPassantSquare = -1
        if (abs(moving) == 1 && abs(move.to - move.from) == 16) {
            enPassantSquare = (move.from + move.to) ushr 1
        }

        // Update clocks
        if (abs(moving) == 1 || captured != 0) halfMoveClock = 0 else halfMoveClock++
        if (sideToMove == PieceColor.BLACK) fullMoveNumber++

        // Toggle side
        sideToMove = sideToMove.opposite()
        h = h xor ZOBRIST_SIDE
        h = h xor ZOBRIST_CASTLING[castlingRights]
        if (enPassantSquare != -1) h = h xor ZOBRIST_EP[enPassantSquare and 7]
        zobristHash = h

        if (trackHashList) positionHashes.add(h)
    }

    private fun unmakeMoveInternal(move: ChessMove? = null, trackHashList: Boolean) {
        val m = move ?: moveStack.removeLast()
        if (move != null && moveStack.isNotEmpty()) moveStack.removeLast()
        val state = undoStack.removeLast()

        sideToMove = sideToMove.opposite()
        val movedPiece = squares[m.to]
        val originalPiece = if (m.promotion != null) {
            if (sideToMove == PieceColor.WHITE) 1 else -1
        } else {
            movedPiece
        }
        squares[m.from] = originalPiece

        if (m.isEnPassant) {
            squares[m.to] = 0
            val capSq = if (sideToMove == PieceColor.WHITE) m.to - 8 else m.to + 8
            squares[capSq] = state.capturedPiece
        } else {
            squares[m.to] = state.capturedPiece
        }

        if (m.isCastleKingSide) {
            val rf = if (sideToMove == PieceColor.WHITE) 7 else 63
            val rt = if (sideToMove == PieceColor.WHITE) 5 else 61
            squares[rf] = squares[rt]
            squares[rt] = 0
        } else if (m.isCastleQueenSide) {
            val rf = if (sideToMove == PieceColor.WHITE) 0 else 56
            val rt = if (sideToMove == PieceColor.WHITE) 3 else 59
            squares[rf] = squares[rt]
            squares[rt] = 0
        }

        castlingRights = state.castlingRights
        enPassantSquare = state.enPassantSquare
        halfMoveClock = state.halfMoveClock
        fullMoveNumber = state.fullMoveNumber
        zobristHash = state.zobristHash
        whiteKingSq = state.whiteKingSq
        blackKingSq = state.blackKingSq

        if (trackHashList && positionHashes.isNotEmpty()) {
            positionHashes.removeAt(positionHashes.lastIndex)
        }
    }

    fun makeNullMove(): Int {
        val oldEp = enPassantSquare
        var h = zobristHash
        if (enPassantSquare != -1) h = h xor ZOBRIST_EP[enPassantSquare and 7]
        enPassantSquare = -1
        sideToMove = sideToMove.opposite()
        h = h xor ZOBRIST_SIDE
        zobristHash = h
        return oldEp
    }

    fun unmakeNullMove(oldEp: Int) {
        var h = zobristHash
        sideToMove = sideToMove.opposite()
        h = h xor ZOBRIST_SIDE
        enPassantSquare = oldEp
        if (enPassantSquare != -1) h = h xor ZOBRIST_EP[enPassantSquare and 7]
        zobristHash = h
    }

    fun getGameStatus(): GameStatus {
        val legal = generateLegalMoves(false)
        val inCheck = isInCheck(sideToMove)
        if (legal.isEmpty()) {
            return if (inCheck) {
                if (sideToMove == PieceColor.WHITE) GameStatus.CHECKMATE_BLACK_WINS
                else GameStatus.CHECKMATE_WHITE_WINS
            } else {
                GameStatus.STALEMATE
            }
        }
        if (halfMoveClock >= 100) return GameStatus.DRAW_FIFTY_MOVES
        if (isThreefoldRepetition()) return GameStatus.DRAW_REPETITION
        if (isInsufficientMaterial()) return GameStatus.DRAW_INSUFFICIENT_MATERIAL
        return if (inCheck) GameStatus.CHECK else GameStatus.IN_PROGRESS
    }

    private fun isThreefoldRepetition(): Boolean {
        if (positionHashes.size < 5) return false
        var count = 0
        val current = zobristHash
        val start = (positionHashes.size - 1 - halfMoveClock).coerceAtLeast(0)
        for (i in start until positionHashes.size) {
            if (positionHashes[i] == current) {
                count++
                if (count >= 3) return true
            }
        }
        return false
    }

    private fun isInsufficientMaterial(): Boolean {
        var whiteMinor = 0
        var blackMinor = 0
        var whiteBishopColors = 0
        var blackBishopColors = 0
        for (sq in 0..63) {
            val p = squares[sq]
            if (p == 0 || abs(p) == 6) continue
            when (abs(p)) {
                1, 4, 5 -> return false
                2 -> if (p > 0) whiteMinor++ else blackMinor++
                3 -> {
                    val sqColor = ((sq and 7) + (sq ushr 3)) and 1
                    if (p > 0) {
                        whiteMinor++
                        whiteBishopColors = whiteBishopColors or (1 shl sqColor)
                    } else {
                        blackMinor++
                        blackBishopColors = blackBishopColors or (1 shl sqColor)
                    }
                }
            }
        }
        if (whiteMinor == 0 && blackMinor == 0) return true
        if ((whiteMinor == 1 && blackMinor == 0) || (whiteMinor == 0 && blackMinor == 1)) return true
        if (whiteMinor == 1 && blackMinor == 1 &&
            whiteBishopColors != 0 && whiteBishopColors == blackBishopColors
        ) return true
        return false
    }

    fun moveFromUci(uci: String): ChessMove? {
        val clean = uci.trim().lowercase()
        if (clean.length < 4) return null
        val from = algebraicToSquare(clean.substring(0, 2))
        val to = algebraicToSquare(clean.substring(2, 4))
        if (from == -1 || to == -1) return null
        val promo = if (clean.length >= 5) PieceType.fromChar(clean[4]) else null
        return generateLegalMoves(false).firstOrNull {
            it.from == from && it.to == to && it.promotion == promo
        }
    }

    fun toSan(move: ChessMove, legalMoves: List<ChessMove> = generateLegalMoves(false)): String {
        if (move.isCastleKingSide) {
            makeMoveInternal(move, false)
            val suffix = checkSuffix()
            unmakeMoveInternal(move, false)
            return "O-O$suffix"
        }
        if (move.isCastleQueenSide) {
            makeMoveInternal(move, false)
            val suffix = checkSuffix()
            unmakeMoveInternal(move, false)
            return "O-O-O$suffix"
        }

        val movingPiece = squares[move.from]
        val type = PieceType.fromCode(abs(movingPiece)) ?: return move.toUci()
        val sb = StringBuilder()

        if (type == PieceType.PAWN) {
            if (move.isCapture) {
                sb.append('a' + move.fromFile)
                sb.append('x')
            }
        } else {
            sb.append(type.symbol)
            val ambiguous = legalMoves.filter {
                it.to == move.to && it.from != move.from && squares[it.from] == movingPiece
            }
            if (ambiguous.isNotEmpty()) {
                val sameFile = ambiguous.any { it.fromFile == move.fromFile }
                val sameRank = ambiguous.any { it.fromRank == move.fromRank }
                if (!sameFile) {
                    sb.append('a' + move.fromFile)
                } else if (!sameRank) {
                    sb.append('1' + move.fromRank)
                } else {
                    sb.append('a' + move.fromFile)
                    sb.append('1' + move.fromRank)
                }
            }
            if (move.isCapture) sb.append('x')
        }

        sb.append(squareToAlgebraic(move.to))
        if (move.promotion != null) {
            sb.append('=').append(move.promotion.symbol)
        }

        makeMoveInternal(move, false)
        sb.append(checkSuffix())
        unmakeMoveInternal(move, false)

        return sb.toString()
    }

    private fun checkSuffix(): String {
        val inCheck = isInCheck(sideToMove)
        if (!inCheck) return ""
        return if (generateLegalMoves(false).isEmpty()) "#" else "+"
    }

    fun parseSan(rawSan: String): ChessMove? {
        var san = rawSan.trim()
            .replace("+", "")
            .replace("#", "")
            .replace("!", "")
            .replace("?", "")
            .replace("0-0-0", "O-O-O")
            .replace("0-0", "O-O")
        if (san.isEmpty()) return null

        val legal = generateLegalMoves(false)
        if (san == "O-O") return legal.firstOrNull { it.isCastleKingSide }
        if (san == "O-O-O") return legal.firstOrNull { it.isCastleQueenSide }

        var promo: PieceType? = null
        val eqIdx = san.indexOf('=')
        if (eqIdx != -1 && eqIdx + 1 < san.length) {
            promo = PieceType.fromChar(san[eqIdx + 1])
            san = san.substring(0, eqIdx)
        } else if (san.length >= 3 && san.last().uppercaseChar() in charArrayOf('Q', 'R', 'B', 'N') &&
            san[san.length - 2].isDigit()
        ) {
            promo = PieceType.fromChar(san.last())
            san = san.dropLast(1)
        }

        san = san.replace("x", "").replace("e.p.", "")
        if (san.length < 2) return null

        val targetStr = san.takeLast(2)
        val targetSq = algebraicToSquare(targetStr)
        if (targetSq == -1) return null

        var prefix = san.dropLast(2)
        val pieceType: PieceType
        if (prefix.isNotEmpty() && prefix[0].isUpperCase()) {
            pieceType = PieceType.fromChar(prefix[0]) ?: return null
            prefix = prefix.drop(1)
        } else {
            pieceType = PieceType.PAWN
        }

        var fromFile: Int? = null
        var fromRank: Int? = null
        for (ch in prefix) {
            when (ch) {
                in 'a'..'h' -> fromFile = ch - 'a'
                in '1'..'8' -> fromRank = ch - '1'
            }
        }

        return legal.firstOrNull { move ->
            val p = squares[move.from]
            abs(p) == pieceType.code &&
                move.to == targetSq &&
                move.promotion == promo &&
                (fromFile == null || move.fromFile == fromFile) &&
                (fromRank == null || move.fromRank == fromRank)
        }
    }

    fun snapshot(lastMove: ChessMove? = null): BoardSnapshot {
        val status = getGameStatus()
        val checkedSq = if (status == GameStatus.CHECK ||
            status == GameStatus.CHECKMATE_WHITE_WINS ||
            status == GameStatus.CHECKMATE_BLACK_WINS
        ) {
            if (sideToMove == PieceColor.WHITE) whiteKingSq else blackKingSq
        } else null

        val whiteCounts = IntArray(7)
        val blackCounts = IntArray(7)
        var materialWhite = 0
        for (p in squares) {
            if (p > 0) {
                whiteCounts[p]++
                if (p != 6) materialWhite += PieceType.fromCode(p)!!.value
            } else if (p < 0) {
                blackCounts[-p]++
                if (p != -6) materialWhite -= PieceType.fromCode(-p)!!.value
            }
        }

        val initial = intArrayOf(0, 8, 2, 2, 2, 1, 1)
        val capturedByWhite = mutableListOf<PieceType>()
        val capturedByBlack = mutableListOf<PieceType>()
        for (code in intArrayOf(5, 4, 3, 2, 1)) {
            val type = PieceType.fromCode(code)!!
            repeat((initial[code] - blackCounts[code]).coerceAtLeast(0)) {
                capturedByWhite.add(type)
            }
            repeat((initial[code] - whiteCounts[code]).coerceAtLeast(0)) {
                capturedByBlack.add(type)
            }
        }

        return BoardSnapshot(
            pieces = squares.copyOf(),
            sideToMove = sideToMove,
            castlingRights = castlingRights,
            enPassantSquare = enPassantSquare,
            halfMoveClock = halfMoveClock,
            fullMoveNumber = fullMoveNumber,
            status = status,
            checkedKingSquare = checkedSq,
            lastMove = lastMove,
            fen = toFen(),
            capturedByWhite = capturedByWhite,
            capturedByBlack = capturedByBlack,
            materialBalanceWhite = materialWhite / 100
        )
    }

    private fun computeZobristHash(): Long {
        var h = 0L
        for (sq in 0..63) {
            val p = squares[sq]
            if (p != 0) h = h xor zobristPiece(p, sq)
        }
        if (sideToMove == PieceColor.BLACK) h = h xor ZOBRIST_SIDE
        h = h xor ZOBRIST_CASTLING[castlingRights]
        if (enPassantSquare != -1) h = h xor ZOBRIST_EP[enPassantSquare and 7]
        return h
    }

    companion object {
        const val STARTING_FEN = "rnbqkbnr/pppppppp/8/8/8/8/PPPPPPPP/RNBQKBNR w KQkq - 0 1"
        const val CASTLE_WK = 1
        const val CASTLE_WQ = 2
        const val CASTLE_BK = 4
        const val CASTLE_BQ = 8

        private val KNIGHT_DF = intArrayOf(-2, -1, 1, 2, 2, 1, -1, -2)
        private val KNIGHT_DR = intArrayOf(1, 2, 2, 1, -1, -2, -2, -1)
        private val ORTHO_DF = intArrayOf(1, -1, 0, 0)
        private val ORTHO_DR = intArrayOf(0, 0, 1, -1)
        private val DIAG_DF = intArrayOf(1, 1, -1, -1)
        private val DIAG_DR = intArrayOf(1, -1, 1, -1)

        private val CASTLE_MASK = IntArray(64) { 0b1111 }.apply {
            this[0] = this[0] and CASTLE_WQ.inv()
            this[4] = this[4] and (CASTLE_WK or CASTLE_WQ).inv()
            this[7] = this[7] and CASTLE_WK.inv()
            this[56] = this[56] and CASTLE_BQ.inv()
            this[60] = this[60] and (CASTLE_BK or CASTLE_BQ).inv()
            this[63] = this[63] and CASTLE_BK.inv()
        }

        private val ZOBRIST_PIECES = LongArray(12 * 64)
        private val ZOBRIST_CASTLING = LongArray(16)
        private val ZOBRIST_EP = LongArray(8)
        private val ZOBRIST_SIDE: Long

        init {
            val rng = kotlin.random.Random(0x44E55123456789ABL)
            for (i in ZOBRIST_PIECES.indices) ZOBRIST_PIECES[i] = rng.nextLong()
            for (i in ZOBRIST_CASTLING.indices) ZOBRIST_CASTLING[i] = rng.nextLong()
            for (i in ZOBRIST_EP.indices) ZOBRIST_EP[i] = rng.nextLong()
            ZOBRIST_SIDE = rng.nextLong()
        }

        private fun zobristPiece(encoded: Int, sq: Int): Long {
            val pieceIdx = if (encoded > 0) encoded - 1 else 6 + (-encoded - 1)
            return ZOBRIST_PIECES[pieceIdx * 64 + sq]
        }
    }
}
