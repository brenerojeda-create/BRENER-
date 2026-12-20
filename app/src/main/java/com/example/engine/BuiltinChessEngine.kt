package com.example.engine

import com.example.chess.ChessBoard
import com.example.chess.ChessMove
import com.example.chess.PieceColor
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicLong
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import kotlin.random.Random

/**
 * Real multi-threaded alpha-beta UCI-compatible chess engine written in pure Kotlin.
 * Supports Iterative Deepening, PVS, Null-Move Pruning, Quiescence Search, Transposition Table
 * sized safely relative to configured Hash MB, Killer/History heuristics, MultiPV, and two
 * distinct evaluation personalities so Engine vs Engine duels work immediately out of the box.
 */
class BuiltinChessEngine(
    initialProfile: EngineProfile
) : ChessEngineSession {
    @Volatile
    override var profile: EngineProfile = initialProfile
        private set

    private val tacticalStyle = initialProfile.kind == EngineKind.BUILT_IN_TACTICAL
    private val stopFlag = AtomicBoolean(false)
    private val nodeCounter = AtomicLong(0L)

    // Safe fixed transposition table power-of-two capacity scaled to Hash MB (max 2^19 entries ~12MB RAM)
    private var ttSize = 1 shl 17
    private var ttMask = ttSize - 1
    private var ttKeys = LongArray(ttSize)
    private var ttScores = IntArray(ttSize)
    private var ttDepths = ByteArray(ttSize)
    private var ttFlags = ByteArray(ttSize) // 0=empty, 1=EXACT, 2=LOWER, 3=UPPER
    private var ttMoves = IntArray(ttSize)
    private var ttFilled = AtomicLong(0L)

    private var killerMoves = Array(MAX_PLY) { IntArray(2) }
    private var historyTable = Array(2) { Array(64) { IntArray(64) } }

    private fun allocateTable(hashMb: Int) {
        val targetShift = when {
            hashMb >= 256 -> 19 // 524,288 entries
            hashMb >= 128 -> 18 // 262,144 entries
            hashMb >= 64 -> 17  // 131,072 entries
            hashMb >= 32 -> 16  // 65,536 entries
            else -> 15          // 32,768 entries
        }
        val newSize = 1 shl targetShift
        if (newSize != ttSize) {
            ttSize = newSize
            ttMask = newSize - 1
            ttKeys = LongArray(ttSize)
            ttScores = IntArray(ttSize)
            ttDepths = ByteArray(ttSize)
            ttFlags = ByteArray(ttSize)
            ttMoves = IntArray(ttSize)
            ttFilled.set(0L)
        }
    }

    override suspend fun initialize(onLog: (ConsoleDirection, String) -> Unit): Boolean {
        allocateTable(profile.hashMb)
        onLog(ConsoleDirection.OUT, "uci")
        onLog(ConsoleDirection.IN, "id name ${profile.name}")
        onLog(ConsoleDirection.IN, "id author ${profile.author}")
        onLog(ConsoleDirection.IN, "option name Hash type spin default 128 min 16 max 512")
        onLog(ConsoleDirection.IN, "option name Threads type spin default 2 min 1 max 8")
        onLog(ConsoleDirection.IN, "option name Ponder type check default false")
        onLog(ConsoleDirection.IN, "option name MultiPV type spin default 1 min 1 max 4")
        onLog(ConsoleDirection.IN, "option name Skill Level type spin default 20 min 0 max 20")
        onLog(ConsoleDirection.IN, "option name Contempt type spin default 0 min -100 max 100")
        onLog(ConsoleDirection.IN, "uciok")
        applyOptions(profile, onLog)
        return true
    }

    override suspend fun applyOptions(updated: EngineProfile, onLog: (ConsoleDirection, String) -> Unit) {
        profile = updated
        allocateTable(updated.hashMb)
        onLog(ConsoleDirection.OUT, "setoption name Hash value ${updated.hashMb}")
        onLog(ConsoleDirection.OUT, "setoption name Threads value ${updated.threads}")
        onLog(ConsoleDirection.OUT, "setoption name Ponder value ${updated.ponder}")
        onLog(ConsoleDirection.OUT, "setoption name MultiPV value ${updated.multiPv}")
        onLog(ConsoleDirection.OUT, "setoption name Skill Level value ${updated.skillLevel}")
        onLog(ConsoleDirection.OUT, "setoption name Contempt value ${updated.contempt}")
        updated.customOptions.forEach { (k, v) ->
            onLog(ConsoleDirection.OUT, "setoption name $k value $v")
        }
        onLog(ConsoleDirection.OUT, "isready")
        onLog(ConsoleDirection.IN, "readyok")
    }

    override suspend fun newGame(onLog: (ConsoleDirection, String) -> Unit) {
        ttKeys.fill(0L)
        ttFlags.fill(0)
        ttFilled.set(0L)
        for (i in 0 until MAX_PLY) killerMoves[i].fill(0)
        for (c in 0..1) for (f in 0..63) historyTable[c][f].fill(0)
        onLog(ConsoleDirection.OUT, "ucinewgame")
        onLog(ConsoleDirection.OUT, "isready")
        onLog(ConsoleDirection.IN, "readyok")
    }

    override fun stop() {
        stopFlag.set(true)
    }

    override fun shutdown() {
        stopFlag.set(true)
    }

    override suspend fun search(
        fen: String,
        moveTimeMs: Long?,
        multiPv: Int,
        infinite: Boolean,
        onInfo: (List<EngineInfoLine>) -> Unit,
        onLog: (ConsoleDirection, String) -> Unit
    ): EngineSearchResult = withContext(Dispatchers.Default) {
        stopFlag.set(false)
        nodeCounter.set(0L)

        val rootBoard = ChessBoard()
        if (!rootBoard.loadFen(fen)) {
            onLog(ConsoleDirection.ERR, "FEN inválido: $fen")
            return@withContext EngineSearchResult(null, null, emptyList(), 0L, 0, 0L)
        }

        val side = rootBoard.sideToMove
        val legalMoves = rootBoard.generateLegalMoves(false)
        if (legalMoves.isEmpty()) {
            onLog(ConsoleDirection.IN, "bestmove (none)")
            return@withContext EngineSearchResult(null, null, emptyList(), 0L, 0, 0L)
        }

        val safeMultiPv = multiPv.coerceIn(1, min(4, legalMoves.size))
        val budgetMs = when {
            infinite -> 180_000L
            moveTimeMs != null -> moveTimeMs.coerceIn(200L, 120_000L)
            else -> 3_000L
        }
        val goCmd = if (infinite) "go infinite" else "go movetime $budgetMs"
        onLog(ConsoleDirection.OUT, "position fen $fen")
        onLog(ConsoleDirection.OUT, goCmd)

        val startMs = System.currentTimeMillis()
        val deadlineMs = startMs + budgetMs

        // If only 1 legal move and not infinite, return immediately after reporting depth 1
        if (legalMoves.size == 1 && !infinite) {
            val only = legalMoves.first()
            val scoreCp = evaluate(rootBoard) * (if (side == PieceColor.WHITE) 1 else -1)
            val line = EngineInfoLine(
                multiPvIndex = 1,
                depth = 1,
                selDepth = 1,
                scoreCpWhite = scoreCp,
                mateInWhite = null,
                nodes = 1L,
                nps = 1000L,
                hashFullPerMille = hashFullPerMille(),
                timeMs = 1L,
                wdlWhite = computeWdlFromCp(scoreCp, null),
                pvUci = listOf(only.toUci()),
                pvSan = uciPvToSan(fen, listOf(only.toUci()))
            )
            onInfo(listOf(line))
            onLog(ConsoleDirection.IN, line.toDisplayUciString(side))
            onLog(ConsoleDirection.IN, "bestmove ${only.toUci()}")
            return@withContext EngineSearchResult(only.toUci(), null, listOf(line), 1L, 1, 1L)
        }

        // Launch helper Lazy-SMP coroutine threads sharing the TT if Threads > 1
        val helperCount = (profile.threads - 1).coerceIn(0, 3)
        var lastLines: List<EngineInfoLine> = emptyList()
        var bestMove: ChessMove = legalMoves.first()
        var bestDepth = 1

        coroutineScope {
            val helperJobs = mutableListOf<Job>()
            repeat(helperCount) { idx ->
                helperJobs += launch(Dispatchers.Default) {
                    val helperBoard = rootBoard.copy()
                    var hd = 2 + (idx % 2)
                    while (isActive && !stopFlag.get() && System.currentTimeMillis() < deadlineMs && hd <= 10) {
                        val hMoves = orderMoves(helperBoard, helperBoard.generateLegalMoves(false), 0, idx)
                        for (m in hMoves) {
                            if (stopFlag.get() || System.currentTimeMillis() >= deadlineMs) break
                            helperBoard.makeMove(m)
                            alphaBeta(helperBoard, hd - 1, -INF, INF, 1, deadlineMs, allowNull = true, isHelper = true)
                            helperBoard.unmakeMove(m)
                        }
                        hd++
                    }
                }
            }

            // Main iterative deepening loop
            val orderedRoot = legalMoves.toMutableList()
            for (depth in 1..MAX_SEARCH_DEPTH) {
                if (stopFlag.get() || System.currentTimeMillis() >= deadlineMs) break

                val scoredMoves = mutableListOf<Pair<ChessMove, Int>>()
                val excluded = mutableSetOf<Int>()
                var completedDepth = true

                // Search up to safeMultiPv distinct lines at this depth
                for (pvIdx in 0 until safeMultiPv) {
                    if (stopFlag.get() || System.currentTimeMillis() >= deadlineMs) {
                        completedDepth = false
                        break
                    }
                    var bestScore = -INF
                    var pvBest: ChessMove? = null

                    val candidates = orderedRoot.filter { packMove(it) !in excluded }
                    val sortedCandidates = if (depth == 1) {
                        orderMoves(rootBoard, candidates, 0, 0)
                    } else {
                        candidates
                    }

                    for ((idx, move) in sortedCandidates.withIndex()) {
                        if (stopFlag.get() || System.currentTimeMillis() >= deadlineMs) {
                            completedDepth = false
                            break
                        }
                        rootBoard.makeMove(move)
                        val score: Int = if (idx == 0) {
                            -alphaBeta(rootBoard, depth - 1, -INF, INF, 1, deadlineMs, allowNull = true, isHelper = false)
                        } else {
                            var s = -alphaBeta(rootBoard, depth - 1, -bestScore - 1, -bestScore, 1, deadlineMs, allowNull = true, isHelper = false)
                            if (s > bestScore && !stopFlag.get() && System.currentTimeMillis() < deadlineMs) {
                                s = -alphaBeta(rootBoard, depth - 1, -INF, -bestScore, 1, deadlineMs, allowNull = true, isHelper = false)
                            }
                            s
                        }
                        rootBoard.unmakeMove(move)

                        if (stopFlag.get() || System.currentTimeMillis() >= deadlineMs) {
                            completedDepth = false
                            break
                        }

                        if (score > bestScore) {
                            bestScore = score
                            pvBest = move
                        }
                    }

                    if (pvBest != null && completedDepth) {
                        scoredMoves.add(pvBest to bestScore)
                        excluded.add(packMove(pvBest))
                    }
                }

                if (scoredMoves.isNotEmpty() && (completedDepth || depth == 1)) {
                    // Reorder root moves by score for next iteration
                    val sortedByScore = scoredMoves.sortedByDescending { it.second }
                    val rest = orderedRoot.filter { m -> sortedByScore.none { it.first == m } }
                    orderedRoot.clear()
                    orderedRoot.addAll(sortedByScore.map { it.first })
                    orderedRoot.addAll(rest)

                    bestMove = sortedByScore.first().first
                    bestDepth = depth

                    val elapsed = max(1L, System.currentTimeMillis() - startMs)
                    val totalNodes = max(1L, nodeCounter.get())
                    val nps = (totalNodes * 1000L) / elapsed
                    val hashFull = hashFullPerMille()

                    val infoLines = sortedByScore.mapIndexed { idx, (mv, rawScore) ->
                        val whiteScore = if (side == PieceColor.WHITE) rawScore else -rawScore
                        val mate = scoreToMateMoves(whiteScore)
                        val cpWhite = if (mate != null) {
                            if (mate > 0) 9900 else -9900
                        } else {
                            whiteScore.coerceIn(-9000, 9000)
                        }
                        val pvList = extractPv(rootBoard, mv, min(8, depth + 2))
                        EngineInfoLine(
                            multiPvIndex = idx + 1,
                            depth = depth,
                            selDepth = depth + 2,
                            scoreCpWhite = cpWhite,
                            mateInWhite = mate,
                            nodes = totalNodes,
                            nps = nps,
                            hashFullPerMille = hashFull,
                            timeMs = elapsed,
                            wdlWhite = computeWdlFromCp(cpWhite, mate),
                            pvUci = pvList,
                            pvSan = uciPvToSan(fen, pvList)
                        )
                    }

                    lastLines = infoLines
                    onInfo(infoLines)
                    infoLines.forEach { onLog(ConsoleDirection.IN, it.toDisplayUciString(side)) }

                    // Stop early if forced mate found within depth (when not infinite)
                    val topMate = infoLines.firstOrNull()?.mateInWhite
                    if (!infinite && topMate != null && abs(topMate) <= depth) {
                        break
                    }
                }
            }

            stopFlag.set(true)
            helperJobs.forEach { it.cancel() }
        }

        // Skill Level softening when skillLevel < 20
        val chosenMove = if (profile.skillLevel < 20 && lastLines.size > 1 && !infinite) {
            val chance = (20 - profile.skillLevel) * 4
            if (Random.nextInt(100) < chance) {
                val pick = lastLines[Random.nextInt(1, lastLines.size)].pvUci.firstOrNull()
                legalMoves.firstOrNull { it.toUci() == pick } ?: bestMove
            } else {
                bestMove
            }
        } else {
            bestMove
        }

        val elapsed = max(1L, System.currentTimeMillis() - startMs)
        val totalNodes = nodeCounter.get()
        val ponderUci = lastLines.firstOrNull()?.pvUci?.getOrNull(1)
        val bestMsg = if (ponderUci != null && profile.ponder) {
            "bestmove ${chosenMove.toUci()} ponder $ponderUci"
        } else {
            "bestmove ${chosenMove.toUci()}"
        }
        onLog(ConsoleDirection.IN, bestMsg)

        EngineSearchResult(
            bestMoveUci = chosenMove.toUci(),
            ponderMoveUci = ponderUci,
            lines = lastLines,
            elapsedMs = elapsed,
            finalDepth = bestDepth,
            totalNodes = totalNodes
        )
    }

    private fun alphaBeta(
        board: ChessBoard,
        depth: Int,
        alphaInit: Int,
        beta: Int,
        ply: Int,
        deadlineMs: Long,
        allowNull: Boolean,
        isHelper: Boolean
    ): Int {
        val nodes = nodeCounter.incrementAndGet()
        if ((nodes and 1023L) == 0L) {
            if (stopFlag.get() || System.currentTimeMillis() >= deadlineMs) return 0
        }

        if (ply >= MAX_PLY - 1) return evaluate(board)

        val inCheck = board.isInCheck(board.sideToMove)
        val adjustedDepth = if (inCheck) depth + 1 else depth
        if (adjustedDepth <= 0) {
            return quiescence(board, alphaInit, beta, ply, deadlineMs)
        }

        // Draw checks
        if (board.halfMoveClock >= 100) return 0

        // TT probe
        val key = board.zobristHash
        val ttIdx = (key.toInt() and ttMask)
        var ttBestMove = 0
        if (ttKeys[ttIdx] == key) {
            ttBestMove = ttMoves[ttIdx]
            val ttDepth = ttDepths[ttIdx].toInt()
            if (ttDepth >= adjustedDepth && !isHelper) {
                var ttScore = ttScores[ttIdx]
                if (ttScore > MATE_THRESHOLD) ttScore -= ply
                else if (ttScore < -MATE_THRESHOLD) ttScore += ply
                when (ttFlags[ttIdx].toInt()) {
                    1 -> return ttScore
                    2 -> if (ttScore >= beta) return ttScore
                    3 -> if (ttScore <= alphaInit) return ttScore
                }
            }
        }

        // Null-move pruning
        if (allowNull && !inCheck && adjustedDepth >= 3 && hasNonPawnMaterial(board)) {
            val oldEp = board.makeNullMove()
            val reduction = if (adjustedDepth >= 6) 3 else 2
            val score = -alphaBeta(board, adjustedDepth - 1 - reduction, -beta, -beta + 1, ply + 1, deadlineMs, allowNull = false, isHelper = isHelper)
            board.unmakeNullMove(oldEp)
            if (stopFlag.get() || System.currentTimeMillis() >= deadlineMs) return 0
            if (score >= beta) return beta
        }

        val legalMoves = board.generateLegalMoves(false)
        if (legalMoves.isEmpty()) {
            return if (inCheck) -MATE_SCORE + ply else 0
        }

        val ordered = orderMoves(board, legalMoves, ply, ttBestMove)
        var alpha = alphaInit
        var bestScore = -INF
        var bestMovePacked = 0
        var flag = 3 // UPPER

        for ((idx, move) in ordered.withIndex()) {
            board.makeMove(move)
            val score: Int = if (idx == 0) {
                -alphaBeta(board, adjustedDepth - 1, -beta, -alpha, ply + 1, deadlineMs, allowNull = true, isHelper = isHelper)
            } else {
                var r = 0
                if (idx >= 4 && adjustedDepth >= 3 && !inCheck && !move.isCapture && move.promotion == null) {
                    r = 1
                }
                var s = -alphaBeta(board, adjustedDepth - 1 - r, -alpha - 1, -alpha, ply + 1, deadlineMs, allowNull = true, isHelper = isHelper)
                if (s > alpha && r > 0) {
                    s = -alphaBeta(board, adjustedDepth - 1, -alpha - 1, -alpha, ply + 1, deadlineMs, allowNull = true, isHelper = isHelper)
                }
                if (s > alpha && s < beta) {
                    s = -alphaBeta(board, adjustedDepth - 1, -beta, -alpha, ply + 1, deadlineMs, allowNull = true, isHelper = isHelper)
                }
                s
            }
            board.unmakeMove(move)

            if (stopFlag.get() || System.currentTimeMillis() >= deadlineMs) return 0

            if (score > bestScore) {
                bestScore = score
                bestMovePacked = packMove(move)
            }
            if (score > alpha) {
                alpha = score
                flag = 1 // EXACT
            }
            if (alpha >= beta) {
                flag = 2 // LOWER
                if (!move.isCapture && move.promotion == null) {
                    if (killerMoves[ply][0] != bestMovePacked) {
                        killerMoves[ply][1] = killerMoves[ply][0]
                        killerMoves[ply][0] = bestMovePacked
                    }
                    val cIdx = if (board.sideToMove == PieceColor.WHITE) 0 else 1
                    historyTable[cIdx][move.from][move.to] =
                        (historyTable[cIdx][move.from][move.to] + adjustedDepth * adjustedDepth).coerceAtMost(20_000)
                }
                break
            }
        }

        // Store in TT
        if (ttFlags[ttIdx].toInt() == 0) ttFilled.incrementAndGet()
        var storedScore = bestScore
        if (storedScore > MATE_THRESHOLD) storedScore += ply
        else if (storedScore < -MATE_THRESHOLD) storedScore -= ply
        ttKeys[ttIdx] = key
        ttScores[ttIdx] = storedScore
        ttDepths[ttIdx] = adjustedDepth.toByte()
        ttFlags[ttIdx] = flag.toByte()
        ttMoves[ttIdx] = bestMovePacked

        return bestScore
    }

    private fun quiescence(
        board: ChessBoard,
        alphaInit: Int,
        beta: Int,
        ply: Int,
        deadlineMs: Long
    ): Int {
        val nodes = nodeCounter.incrementAndGet()
        if ((nodes and 1023L) == 0L) {
            if (stopFlag.get() || System.currentTimeMillis() >= deadlineMs) return 0
        }
        val standPat = evaluate(board)
        if (standPat >= beta) return beta
        var alpha = max(alphaInit, standPat)
        if (ply >= MAX_PLY - 1) return standPat

        val captures = board.generateLegalMoves(capturesOnly = true)
        val ordered = captures.sortedByDescending { mvvLva(board, it) }
        for (move in ordered) {
            board.makeMove(move)
            val score = -quiescence(board, -beta, -alpha, ply + 1, deadlineMs)
            board.unmakeMove(move)
            if (stopFlag.get() || System.currentTimeMillis() >= deadlineMs) return 0
            if (score >= beta) return beta
            if (score > alpha) alpha = score
        }
        return alpha
    }

    private fun orderMoves(
        board: ChessBoard,
        moves: List<ChessMove>,
        ply: Int,
        ttBestPacked: Int
    ): List<ChessMove> {
        val cIdx = if (board.sideToMove == PieceColor.WHITE) 0 else 1
        val k0 = if (ply < MAX_PLY) killerMoves[ply][0] else 0
        val k1 = if (ply < MAX_PLY) killerMoves[ply][1] else 0
        return moves.sortedByDescending { m ->
            val packed = packMove(m)
            when {
                packed == ttBestPacked && ttBestPacked != 0 -> 1_000_000
                m.promotion != null -> 900_000 + (m.promotion.value * 10)
                m.isCapture -> 100_000 + mvvLva(board, m)
                packed == k0 && k0 != 0 -> 90_000
                packed == k1 && k1 != 0 -> 85_000
                else -> historyTable[cIdx][m.from][m.to]
            }
        }
    }

    private fun mvvLva(board: ChessBoard, move: ChessMove): Int {
        val victim = if (move.isEnPassant) 100 else PIECE_VALUES[abs(board.squares[move.to])]
        val attacker = PIECE_VALUES[abs(board.squares[move.from])]
        return victim * 10 - attacker
    }

    private fun hasNonPawnMaterial(board: ChessBoard): Boolean {
        val sign = if (board.sideToMove == PieceColor.WHITE) 1 else -1
        for (sq in 0..63) {
            val p = board.squares[sq]
            if (p * sign in 2..5) return true
        }
        return false
    }

    private fun extractPv(root: ChessBoard, firstMove: ChessMove, maxLen: Int): List<String> {
        val clone = root.copy()
        val pv = mutableListOf<String>()
        val seen = mutableSetOf<Long>()
        var current: ChessMove? = firstMove
        while (current != null && pv.size < maxLen && seen.add(clone.zobristHash)) {
            pv.add(current.toUci())
            clone.makeMove(current)
            val key = clone.zobristHash
            val idx = key.toInt() and ttMask
            if (ttKeys[idx] != key || ttMoves[idx] == 0) break
            val packed = ttMoves[idx]
            val from = packed and 63
            val to = (packed ushr 6) and 63
            val promoCode = (packed ushr 12) and 7
            current = clone.generateLegalMoves(false).firstOrNull {
                it.from == from && it.to == to && (it.promotion?.code ?: 0) == promoCode
            }
        }
        return pv
    }

    private fun evaluate(board: ChessBoard): Int {
        var score = 0
        var whiteBishops = 0
        var blackBishops = 0
        var nonPawnMaterial = 0
        val whitePawnsOnFile = IntArray(8)
        val blackPawnsOnFile = IntArray(8)

        for (sq in 0..63) {
            val p = board.squares[sq]
            if (p == 0) continue
            val isWhite = p > 0
            val type = abs(p)
            val pstSq = if (isWhite) sq else (sq xor 56) // flip rank for black

            var valScore = PIECE_VALUES[type]
            if (type in 2..5) nonPawnMaterial += valScore
            val pst = when (type) {
                1 -> PST_PAWN[pstSq]
                2 -> PST_KNIGHT[pstSq]
                3 -> {
                    if (isWhite) whiteBishops++ else blackBishops++
                    PST_BISHOP[pstSq]
                }
                4 -> PST_ROOK[pstSq]
                5 -> PST_QUEEN[pstSq]
                6 -> PST_KING_MID[pstSq]
                else -> 0
            }
            valScore += pst

            if (type == 1) {
                val f = sq and 7
                if (isWhite) whitePawnsOnFile[f]++ else blackPawnsOnFile[f]++
            }

            if (tacticalStyle) {
                // Tactical engine values center control and forward activity higher
                val rank = sq ushr 3
                val file = sq and 7
                val centerDist = abs(file - 3.5) + abs(rank - 3.5)
                if (type in 2..5) valScore += ((7.0 - centerDist) * 2.5).toInt()
            }

            score += if (isWhite) valScore else -valScore
        }

        // Bishop pair bonus
        if (whiteBishops >= 2) score += if (tacticalStyle) 45 else 35
        if (blackBishops >= 2) score -= if (tacticalStyle) 45 else 35

        // Doubled & isolated pawn penalty
        for (f in 0..7) {
            if (whitePawnsOnFile[f] > 1) score -= 14 * (whitePawnsOnFile[f] - 1)
            if (blackPawnsOnFile[f] > 1) score += 14 * (blackPawnsOnFile[f] - 1)
            val leftW = if (f > 0) whitePawnsOnFile[f - 1] else 0
            val rightW = if (f < 7) whitePawnsOnFile[f + 1] else 0
            if (whitePawnsOnFile[f] > 0 && leftW == 0 && rightW == 0) score -= 12
            val leftB = if (f > 0) blackPawnsOnFile[f - 1] else 0
            val rightB = if (f < 7) blackPawnsOnFile[f + 1] else 0
            if (blackPawnsOnFile[f] > 0 && leftB == 0 && rightB == 0) score += 12
        }

        // Endgame king centralization bonus
        if (nonPawnMaterial < 2600) {
            val wk = board.whiteKingSq
            val bk = board.blackKingSq
            val wDist = abs((wk and 7) - 3.5) + abs((wk ushr 3) - 3.5)
            val bDist = abs((bk and 7) - 3.5) + abs((bk ushr 3) - 3.5)
            score += ((bDist - wDist) * 8).toInt()
        }

        // Tempo + Contempt
        val contempt = profile.contempt.coerceIn(-100, 100)
        val sideScore = if (board.sideToMove == PieceColor.WHITE) score + 10 else -score + 10
        return sideScore + contempt
    }

    private fun hashFullPerMille(): Int =
        ((ttFilled.get().coerceAtMost(ttSize.toLong()) * 1000L) / ttSize).toInt().coerceIn(0, 999)

    private fun scoreToMateMoves(score: Int): Int? {
        if (abs(score) < MATE_THRESHOLD) return null
        val plies = MATE_SCORE - abs(score)
        val moves = (plies + 1) / 2
        return if (score > 0) moves.coerceAtLeast(1) else -moves.coerceAtLeast(1)
    }

    private fun packMove(m: ChessMove): Int =
        (m.from) or (m.to shl 6) or ((m.promotion?.code ?: 0) shl 12)

    companion object {
        private const val INF = 32_000
        private const val MATE_SCORE = 29_000
        private const val MATE_THRESHOLD = 28_000
        private const val MAX_PLY = 64
        private const val MAX_SEARCH_DEPTH = 14

        private val PIECE_VALUES = intArrayOf(0, 100, 320, 335, 500, 900, 20000)

        // Indexed from a1 (0) to h8 (63)
        private val PST_PAWN = intArrayOf(
            0,  0,  0,  0,  0,  0,  0,  0,
            5, 10, 10,-20,-20, 10, 10,  5,
            5, -5,-10,  0,  0,-10, -5,  5,
            0,  0,  0, 22, 22,  0,  0,  0,
            5,  5, 12, 27, 27, 12,  5,  5,
            10, 10, 20, 32, 32, 20, 10, 10,
            50, 50, 50, 50, 50, 50, 50, 50,
            0,  0,  0,  0,  0,  0,  0,  0
        )

        private val PST_KNIGHT = intArrayOf(
            -50,-40,-30,-30,-30,-30,-40,-50,
            -40,-20,  0,  5,  5,  0,-20,-40,
            -30,  5, 12, 16, 16, 12,  5,-30,
            -30,  0, 16, 22, 22, 16,  0,-30,
            -30,  5, 16, 22, 22, 16,  5,-30,
            -30,  0, 12, 16, 16, 12,  0,-30,
            -40,-20,  0,  0,  0,  0,-20,-40,
            -50,-40,-30,-30,-30,-30,-40,-50
        )

        private val PST_BISHOP = intArrayOf(
            -20,-10,-10,-10,-10,-10,-10,-20,
            -10,  5,  0,  0,  0,  0,  5,-10,
            -10, 10, 10, 10, 10, 10, 10,-10,
            -10,  0, 12, 12, 12, 12,  0,-10,
            -10,  5,  8, 12, 12,  8,  5,-10,
            -10,  0,  8, 10, 10,  8,  0,-10,
            -10,  0,  0,  0,  0,  0,  0,-10,
            -20,-10,-10,-10,-10,-10,-10,-20
        )

        private val PST_ROOK = intArrayOf(
            0,  0,  2,  6,  6,  2,  0,  0,
            -5,  0,  0,  0,  0,  0,  0, -5,
            -5,  0,  0,  0,  0,  0,  0, -5,
            -5,  0,  0,  0,  0,  0,  0, -5,
            -5,  0,  0,  0,  0,  0,  0, -5,
            -5,  0,  0,  0,  0,  0,  0, -5,
            5, 10, 10, 10, 10, 10, 10,  5,
            0,  0,  0,  5,  5,  0,  0,  0
        )

        private val PST_QUEEN = intArrayOf(
            -20,-10,-10, -5, -5,-10,-10,-20,
            -10,  0,  5,  0,  0,  0,  0,-10,
            -10,  5,  5,  5,  5,  5,  0,-10,
            0,  0,  5,  5,  5,  5,  0, -5,
            -5,  0,  5,  5,  5,  5,  0, -5,
            -10,  0,  5,  5,  5,  5,  0,-10,
            -10,  0,  0,  0,  0,  0,  0,-10,
            -20,-10,-10, -5, -5,-10,-10,-20
        )

        private val PST_KING_MID = intArrayOf(
            20, 30, 10,  0,  0, 10, 30, 20,
            20, 20,  0,  0,  0,  0, 20, 20,
            -10,-20,-20,-20,-20,-20,-20,-10,
            -20,-30,-30,-40,-40,-30,-30,-20,
            -30,-40,-40,-50,-50,-40,-40,-30,
            -30,-40,-40,-50,-50,-40,-40,-30,
            -30,-40,-40,-50,-50,-40,-40,-30,
            -30,-40,-40,-50,-50,-40,-40,-30
        )
    }
}
