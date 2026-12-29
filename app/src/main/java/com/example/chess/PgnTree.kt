package com.example.chess

import java.util.Locale
import java.util.concurrent.atomic.AtomicLong
import kotlin.math.abs
import kotlin.math.roundToInt

/**
 * Immutable node in an annotated PGN move tree.
 * Index 0 of [children] is the continuation of the current line (main line at root);
 * indices 1..n are recursive alternative variations (RAVs).
 */
data class PgnMoveNode(
    val id: String,
    val move: ChessMove,
    val san: String,
    val uci: String,
    val fenBefore: String,
    val fenAfter: String,
    val isWhiteMove: Boolean,
    val fullMoveNumber: Int,
    val comment: String = "",
    val evalCpWhite: Int? = null,
    val mateWhite: Int? = null,
    val depth: Int? = null,
    val cpLoss: Int? = null,
    val bestMoveUci: String? = null,
    val classification: MoveClassification? = null,
    val nags: List<Int> = emptyList(),
    val children: List<PgnMoveNode> = emptyList()
) {
    fun formatEvalShort(): String? = PgnTreeUtils.formatEvalShort(evalCpWhite, mateWhite)

    fun toMoveRecord(): MoveRecord = MoveRecord(
        move = move,
        san = san,
        uci = uci,
        fenAfter = fenAfter,
        evalCpWhite = evalCpWhite,
        mateWhite = mateWhite,
        classification = classification ?: PgnTreeUtils.classificationFromNags(nags),
        bestMoveUci = bestMoveUci,
        cpLoss = cpLoss,
        depth = depth,
        comment = comment,
        nags = nags,
        nodeId = id
    )
}

data class TreeStats(
    val totalMoves: Int,
    val variationCount: Int,
    val commentCount: Int,
    val evalCount: Int
) {
    val hasAnnotations: Boolean
        get() = variationCount > 0 || commentCount > 0 || evalCount > 0
}

object PgnTreeUtils {
    private val nodeSeq = AtomicLong(1L)

    fun newNodeId(): String = "n${nodeSeq.getAndIncrement()}"

    private val evalTagRegex = Regex("""\[%eval\s+([#M+-]?[\d.]+)(?:/(\d+))?]""", RegexOption.IGNORE_CASE)
    private val commandTagRegex = Regex("""\[%[a-zA-Z]+\s+[^]]*]""")
    private val bareEvalRegex = Regex("""^\s*([+-]\d+\.\d{1,2}|[+-]?#\d+|[+-]?M\d+)(?:/(\d+))?\s*""")
    private val depthWordRegex = Regex("""\b(?:prof|depth|d)\s*[:=]?\s*(\d{1,3})\b""", RegexOption.IGNORE_CASE)

    fun parseEvalFromComment(rawComment: String): Triple<Int?, Int?, Int?> {
        if (rawComment.isBlank()) return Triple(null, null, null)

        val tagMatch = evalTagRegex.find(rawComment)
        if (tagMatch != null) {
            val token = tagMatch.groupValues[1]
            val slashDepth = tagMatch.groupValues.getOrNull(2)?.toIntOrNull()
            val wordDepth = depthWordRegex.find(rawComment)?.groupValues?.getOrNull(1)?.toIntOrNull()
            val (cp, mate) = parseScoreToken(token)
            return Triple(cp, mate, slashDepth ?: wordDepth)
        }

        val bareMatch = bareEvalRegex.find(rawComment)
        if (bareMatch != null) {
            val token = bareMatch.groupValues[1]
            val slashDepth = bareMatch.groupValues.getOrNull(2)?.toIntOrNull()
            val (cp, mate) = parseScoreToken(token)
            return Triple(cp, mate, slashDepth)
        }

        return Triple(null, null, null)
    }

    private fun parseScoreToken(token: String): Pair<Int?, Int?> {
        val clean = token.trim()
        if (clean.contains('#') || clean.contains('M', ignoreCase = true)) {
            val negative = clean.startsWith("-")
            val num = clean.filter { it.isDigit() }.toIntOrNull() ?: return null to null
            val signed = if (negative) -num else num
            val cpApprox = if (signed >= 0) 9900 - signed.coerceAtMost(50) * 10 else -9900 + abs(signed).coerceAtMost(50) * 10
            return cpApprox to signed
        }
        val d = clean.toDoubleOrNull() ?: return null to null
        return (d * 100.0).roundToInt() to null
    }

    fun stripTagsAndCleanComment(rawComment: String): String {
        if (rawComment.isBlank()) return ""
        var text = commandTagRegex.replace(rawComment, " ")
        // Remove standalone "prof 20" / "depth 20" duplicate if it was only wrapping [%eval]
        text = text.replace(Regex("""^\s*(?:prof|depth)\s+\d+\s*$""", RegexOption.IGNORE_CASE), "")
        text = text.replace(Regex("""\s{2,}"""), " ").trim()
        return text
    }

    fun formatEvalShort(evalCpWhite: Int?, mateWhite: Int?): String? = when {
        mateWhite != null -> if (mateWhite >= 0) "+M$mateWhite" else "-M${abs(mateWhite)}"
        evalCpWhite != null -> String.format(Locale.US, "%+.2f", evalCpWhite / 100.0)
        else -> null
    }

    fun formatEvalTag(evalCpWhite: Int?, mateWhite: Int?): String? = when {
        mateWhite != null -> if (mateWhite >= 0) "[%eval #$mateWhite]" else "[%eval #-${abs(mateWhite)}]"
        evalCpWhite != null -> String.format(Locale.US, "[%%eval %+.2f]", evalCpWhite / 100.0)
        else -> null
    }

    fun buildExportComment(
        evalCpWhite: Int?,
        mateWhite: Int?,
        depth: Int?,
        comment: String
    ): String {
        val parts = mutableListOf<String>()
        formatEvalTag(evalCpWhite, mateWhite)?.let { parts.add(it) }
        val clean = stripTagsAndCleanComment(comment)
        if (depth != null && depth > 0 && !clean.contains("prof", ignoreCase = true) && !clean.contains("depth", ignoreCase = true)) {
            parts.add("prof $depth")
        }
        if (clean.isNotBlank()) parts.add(clean)
        return parts.joinToString(" ").trim()
    }

    fun nagToGlyph(nag: Int): String = when (nag) {
        1 -> "!"
        2 -> "?"
        3 -> "!!"
        4 -> "??"
        5 -> "!?"
        6 -> "?!"
        10 -> "="
        13 -> "∞"
        14 -> "⩲"
        15 -> "⩱"
        16 -> "±"
        17 -> "∓"
        18 -> "+−"
        19 -> "−+"
        else -> ""
    }

    fun suffixToNag(suffix: String): Int? = when (suffix) {
        "!" -> 1
        "?" -> 2
        "!!" -> 3
        "??" -> 4
        "!?" -> 5
        "?!" -> 6
        else -> null
    }

    fun classificationToNag(c: MoveClassification?): Int? = when (c) {
        MoveClassification.BRILLIANT -> 3
        MoveClassification.EXCELLENT -> 1
        MoveClassification.INACCURACY -> 6
        MoveClassification.MISTAKE -> 2
        MoveClassification.BLUNDER -> 4
        else -> null
    }

    fun classificationFromNags(nags: List<Int>): MoveClassification? = when {
        3 in nags -> MoveClassification.BRILLIANT
        4 in nags -> MoveClassification.BLUNDER
        2 in nags -> MoveClassification.MISTAKE
        6 in nags -> MoveClassification.INACCURACY
        1 in nags -> MoveClassification.EXCELLENT
        else -> null
    }

    fun extractMainLine(roots: List<PgnMoveNode>): List<PgnMoveNode> {
        val result = mutableListOf<PgnMoveNode>()
        var current = roots.firstOrNull()
        while (current != null) {
            result.add(current)
            current = current.children.firstOrNull()
        }
        return result
    }

    fun findNodeById(roots: List<PgnMoveNode>, targetId: String?): PgnMoveNode? {
        if (targetId == null) return null
        for (node in roots) {
            if (node.id == targetId) return node
            findNodeById(node.children, targetId)?.let { return it }
        }
        return null
    }

    fun findPathToNode(roots: List<PgnMoveNode>, targetId: String?): List<PgnMoveNode> {
        if (targetId == null) return emptyList()
        fun dfs(list: List<PgnMoveNode>, acc: MutableList<PgnMoveNode>): Boolean {
            for (node in list) {
                acc.add(node)
                if (node.id == targetId) return true
                if (dfs(node.children, acc)) return true
                acc.removeAt(acc.lastIndex)
            }
            return false
        }
        val path = mutableListOf<PgnMoveNode>()
        return if (dfs(roots, path)) path else emptyList()
    }

    /**
     * Checks whether the path ending at [targetId] follows exclusively index-0 continuations.
     */
    fun isOnMainLine(roots: List<PgnMoveNode>, targetId: String?): Boolean {
        if (targetId == null) return true
        val path = findPathToNode(roots, targetId)
        if (path.isEmpty()) return true
        var siblings = roots
        for (step in path) {
            if (siblings.firstOrNull()?.id != step.id) return false
            siblings = step.children
        }
        return true
    }

    fun computeStats(roots: List<PgnMoveNode>): TreeStats {
        var total = 0
        var variations = 0
        var comments = 0
        var evals = 0
        fun walk(list: List<PgnMoveNode>) {
            if (list.size > 1) variations += (list.size - 1)
            for (n in list) {
                total++
                if (stripTagsAndCleanComment(n.comment).isNotBlank()) comments++
                if (n.evalCpWhite != null || n.mateWhite != null) evals++
                walk(n.children)
            }
        }
        walk(roots)
        return TreeStats(total, variations, comments, evals)
    }

    fun updateNode(
        roots: List<PgnMoveNode>,
        targetId: String,
        transform: (PgnMoveNode) -> PgnMoveNode
    ): List<PgnMoveNode> = roots.map { node ->
        if (node.id == targetId) {
            transform(node)
        } else if (node.children.isEmpty()) {
            node
        } else {
            val updatedChildren = updateNode(node.children, targetId, transform)
            if (updatedChildren === node.children) node else node.copy(children = updatedChildren)
        }
    }

    /**
     * Inserts [newNode] under [parentNodeId] (or at root if null).
     * If a sibling with the exact same UCI already exists, returns the existing node's ID without duplicating.
     */
    fun insertMove(
        roots: List<PgnMoveNode>,
        parentNodeId: String?,
        newNode: PgnMoveNode
    ): Pair<List<PgnMoveNode>, String> {
        if (parentNodeId == null) {
            val existing = roots.firstOrNull { it.uci == newNode.uci }
            return if (existing != null) roots to existing.id
            else (roots + newNode) to newNode.id
        }
        var chosenId = newNode.id
        fun attach(list: List<PgnMoveNode>): List<PgnMoveNode> = list.map { node ->
            if (node.id == parentNodeId) {
                val existing = node.children.firstOrNull { it.uci == newNode.uci }
                if (existing != null) {
                    chosenId = existing.id
                    node
                } else {
                    node.copy(children = node.children + newNode)
                }
            } else if (node.children.isEmpty()) {
                node
            } else {
                node.copy(children = attach(node.children))
            }
        }
        val next = attach(roots)
        return next to chosenId
    }

    /**
     * Converts a sequence of UCI moves starting from [fenBefore] into a nested linear [PgnMoveNode] chain
     * (used to store 1-move suggestions or 7-full-turn / 14-ply recommended lines as PGN variations).
     */
    fun buildVariationChain(
        fenBefore: String,
        uciMoves: List<String>,
        headComment: String,
        headEvalCpWhite: Int? = null,
        headMateWhite: Int? = null,
        headDepth: Int? = null,
        maxPlies: Int = 14
    ): PgnMoveNode? {
        if (uciMoves.isEmpty()) return null
        val board = ChessBoard()
        if (!board.loadFen(fenBefore)) return null
        val built = mutableListOf<PgnMoveNode>()
        for (rawUci in uciMoves.take(maxPlies)) {
            val mv = board.moveFromUci(rawUci) ?: break
            val curFenBefore = board.toFen()
            val isWhite = board.sideToMove == PieceColor.WHITE
            val fullMove = board.fullMoveNumber
            val san = board.toSan(mv)
            board.makeMove(mv)
            val curFenAfter = board.toFen()
            val isHead = built.isEmpty()
            built.add(
                PgnMoveNode(
                    id = newNodeId(),
                    move = mv,
                    san = san,
                    uci = mv.toUci(),
                    fenBefore = curFenBefore,
                    fenAfter = curFenAfter,
                    isWhiteMove = isWhite,
                    fullMoveNumber = fullMove,
                    comment = if (isHead) headComment else "",
                    evalCpWhite = if (isHead) headEvalCpWhite else null,
                    mateWhite = if (isHead) headMateWhite else null,
                    depth = if (isHead) headDepth else null
                )
            )
        }
        if (built.isEmpty()) return null
        var chain: PgnMoveNode = built.last()
        for (i in built.lastIndex - 1 downTo 0) {
            chain = built[i].copy(children = listOf(chain))
        }
        return chain
    }

    /**
     * Attaches [variationHead] as a sibling variation alongside the node with [targetSiblingId].
     * Replaces any existing sibling with the same starting UCI so re-running analysis never creates duplicates.
     */
    fun attachSiblingVariation(
        roots: List<PgnMoveNode>,
        targetSiblingId: String,
        variationHead: PgnMoveNode
    ): List<PgnMoveNode> {
        fun attachInList(list: List<PgnMoveNode>): List<PgnMoveNode> {
            val hasTarget = list.any { it.id == targetSiblingId }
            if (hasTarget) {
                val filtered = list.filterNot { it.id != targetSiblingId && it.uci == variationHead.uci }
                return filtered + variationHead
            }
            return list.map { node ->
                if (node.children.isEmpty()) node
                else {
                    val updated = attachInList(node.children)
                    if (updated === node.children) node else node.copy(children = updated)
                }
            }
        }
        return attachInList(roots)
    }

    /**
     * Builds a simple linear tree from a list of [MoveRecord]s (used when migrating or recovering linear sessions).
     */
    fun buildLinearTree(initialFen: String, moves: List<MoveRecord>): List<PgnMoveNode> {
        if (moves.isEmpty()) return emptyList()
        val board = ChessBoard()
        if (!board.loadFen(initialFen)) board.reset()
        val nodes = mutableListOf<PgnMoveNode>()
        for (rec in moves) {
            val fenBefore = board.toFen()
            val isWhite = board.sideToMove == PieceColor.WHITE
            val fullMove = board.fullMoveNumber
            board.makeMove(rec.move)
            val id = rec.nodeId.ifBlank { newNodeId() }
            nodes.add(
                PgnMoveNode(
                    id = id,
                    move = rec.move,
                    san = rec.san,
                    uci = rec.uci,
                    fenBefore = fenBefore,
                    fenAfter = rec.fenAfter,
                    isWhiteMove = isWhite,
                    fullMoveNumber = fullMove,
                    comment = rec.comment,
                    evalCpWhite = rec.evalCpWhite,
                    mateWhite = rec.mateWhite,
                    depth = rec.depth,
                    cpLoss = rec.cpLoss,
                    bestMoveUci = rec.bestMoveUci,
                    classification = rec.classification,
                    nags = rec.nags
                )
            )
        }
        var child: List<PgnMoveNode> = emptyList()
        for (i in nodes.lastIndex downTo 0) {
            val current = nodes[i].copy(children = child)
            child = listOf(current)
        }
        return child
    }

    fun exportTree(
        event: String,
        white: String,
        black: String,
        result: String,
        initialFen: String,
        moveTree: List<PgnMoveNode>,
        rootComment: String = "",
        rootEvalCpWhite: Int? = null,
        rootMateWhite: Int? = null,
        rootDepth: Int? = null,
        date: String = ""
    ): String {
        val sb = StringBuilder()
        sb.append("[Event \"").append(event.replace('"', '\'')).append("\"]\n")
        sb.append("[Site \"NeonChess UCI\"]\n")
        if (date.isNotBlank()) sb.append("[Date \"").append(date).append("\"]\n")
        sb.append("[White \"").append(white.replace('"', '\'')).append("\"]\n")
        sb.append("[Black \"").append(black.replace('"', '\'')).append("\"]\n")
        sb.append("[Result \"").append(result).append("\"]\n")
        if (initialFen != ChessBoard.STARTING_FEN) {
            sb.append("[SetUp \"1\"]\n")
            sb.append("[FEN \"").append(initialFen).append("\"]\n")
        }
        sb.append('\n')

        val rootExportComment = buildExportComment(rootEvalCpWhite, rootMateWhite, rootDepth, rootComment)
        if (rootExportComment.isNotBlank()) {
            sb.append("{ ").append(rootExportComment.replace('}', ')')).append(" } ")
        }

        if (moveTree.isNotEmpty()) {
            writeLine(sb, moveTree, forceNumber = true)
        }
        sb.append(result)
        return sb.toString().trim()
    }

    private fun writeLine(sb: StringBuilder, siblings: List<PgnMoveNode>, forceNumber: Boolean) {
        if (siblings.isEmpty()) return
        val main = siblings.first()
        writeSingleNode(sb, main, forceNumber = forceNumber)

        var wroteInterrupt = main.comment.isNotBlank() || main.evalCpWhite != null || main.mateWhite != null

        // Alternative variations branched from main's parent (siblings of main)
        if (siblings.size > 1) {
            for (i in 1 until siblings.size) {
                val alt = siblings[i]
                sb.append("( ")
                writeSubtree(sb, alt, forceNumber = true)
                sb.append(") ")
                wroteInterrupt = true
            }
        }

        if (main.children.isNotEmpty()) {
            writeLine(sb, main.children, forceNumber = wroteInterrupt)
        }
    }

    private fun writeSubtree(sb: StringBuilder, node: PgnMoveNode, forceNumber: Boolean) {
        writeSingleNode(sb, node, forceNumber = forceNumber)
        val wroteInterrupt = node.comment.isNotBlank() || node.evalCpWhite != null || node.mateWhite != null
        if (node.children.isNotEmpty()) {
            writeLine(sb, node.children, forceNumber = wroteInterrupt)
        }
    }

    private fun writeSingleNode(sb: StringBuilder, node: PgnMoveNode, forceNumber: Boolean) {
        if (node.isWhiteMove) {
            sb.append(node.fullMoveNumber).append(". ")
        } else if (forceNumber) {
            sb.append(node.fullMoveNumber).append("... ")
        }
        sb.append(node.san).append(' ')

        val effectiveNags = if (node.nags.isNotEmpty()) {
            node.nags
        } else {
            listOfNotNull(classificationToNag(node.classification))
        }
        for (nag in effectiveNags) {
            sb.append('$').append(nag).append(' ')
        }

        val cmt = buildExportComment(node.evalCpWhite, node.mateWhite, node.depth, node.comment)
        if (cmt.isNotBlank()) {
            sb.append("{ ").append(cmt.replace('}', ')')).append(" } ")
        }
    }
}
