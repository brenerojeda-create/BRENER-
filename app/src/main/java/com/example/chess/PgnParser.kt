package com.example.chess

data class ParsedPgnGame(
    val headers: Map<String, String>,
    val sanMoves: List<String>,
    val uciMoves: List<String>,
    val initialFen: String,
    val result: String,
    val rawPgn: String,
    val rootComment: String = "",
    val rootEvalCpWhite: Int? = null,
    val rootMateWhite: Int? = null,
    val rootDepth: Int? = null,
    val moveTree: List<PgnMoveNode> = emptyList()
) {
    val event: String get() = headers["Event"] ?: "Partida importada"
    val white: String get() = headers["White"] ?: "Blancas"
    val black: String get() = headers["Black"] ?: "Negras"
    val date: String get() = headers["Date"] ?: ""
    val eco: String get() = headers["ECO"] ?: ""
    val opening: String get() = headers["Opening"] ?: ""
    val hasAnnotations: Boolean
        get() = rootComment.isNotBlank() ||
            rootEvalCpWhite != null ||
            rootMateWhite != null ||
            PgnTreeUtils.computeStats(moveTree).hasAnnotations
}

object PgnParser {
    private val headerRegex = Regex("""\[([A-Za-z0-9_]+)\s+"([^"]*)"\]""")
    private val RESULT_TOKENS = setOf("1-0", "0-1", "1/2-1/2", "*")

    fun parseMultiple(pgnText: String, parseAnnotations: Boolean = true): List<ParsedPgnGame> {
        val cleaned = pgnText.replace("\r\n", "\n").replace("\r", "\n").trim()
        if (cleaned.isEmpty()) return emptyList()

        val blocks = splitIntoGames(cleaned)
        return blocks.mapNotNull { block ->
            if (parseAnnotations) parseAnnotatedSingle(block) else parseSingle(block)
        }
    }

    fun splitIntoGames(text: String): List<String> {
        val cleaned = text.replace("\r\n", "\n").replace("\r", "\n").trim()
        if (cleaned.isEmpty()) return emptyList()
        val lines = cleaned.split("\n")
        val games = mutableListOf<String>()
        val current = StringBuilder()
        var sawMovetext = false
        var inBrace = false

        for (line in lines) {
            val trimmed = line.trim()
            val isHeader = !inBrace && trimmed.startsWith("[") && trimmed.endsWith("]") && headerRegex.matches(trimmed)
            if (isHeader && sawMovetext && current.isNotBlank()) {
                games.add(current.toString().trim())
                current.clear()
                sawMovetext = false
            }
            if (!isHeader && trimmed.isNotEmpty()) {
                sawMovetext = true
            }
            // Track multi-line { ... } comment state so headers inside comments never split a game
            for (ch in line) {
                if (ch == '{') inBrace = true
                else if (ch == '}') inBrace = false
            }
            current.append(line).append('\n')
        }
        if (current.isNotBlank()) {
            games.add(current.toString().trim())
        }
        return games
    }

    fun extractHeadersOnly(block: String): Map<String, String> {
        val headers = LinkedHashMap<String, String>()
        for (line in block.split("\n")) {
            val trimmed = line.trim()
            if (trimmed.isEmpty()) continue
            if (!trimmed.startsWith("[")) {
                if (headers.isNotEmpty()) break
                continue
            }
            val match = headerRegex.matchEntire(trimmed)
            if (match != null) {
                headers[match.groupValues[1]] = match.groupValues[2]
            }
        }
        return headers
    }

    /**
     * Fast pure-movetext parser (ignores comments/variations). Used for quick metadata/play loading.
     */
    fun parseSingle(block: String): ParsedPgnGame? {
        val headers = LinkedHashMap<String, String>()
        val movetextBuilder = StringBuilder()

        for (line in block.split("\n")) {
            val trimmed = line.trim()
            val match = headerRegex.matchEntire(trimmed)
            if (match != null) {
                headers[match.groupValues[1]] = match.groupValues[2]
            } else if (!trimmed.startsWith("%")) {
                val strippedLine = trimmed.substringBefore(';').trim()
                if (strippedLine.isNotEmpty()) {
                    movetextBuilder.append(strippedLine).append(' ')
                }
            }
        }

        val initialFen = headers["FEN"] ?: ChessBoard.STARTING_FEN
        val moveText = stripCommentsAndVariations(movetextBuilder.toString())
        val tokens = moveText.split(Regex("\\s+")).filter { it.isNotBlank() }

        val board = ChessBoard()
        if (!board.loadFen(initialFen)) {
            board.reset()
        }
        val normalizedInitialFen = board.toFen()

        val sanMoves = mutableListOf<String>()
        val uciMoves = mutableListOf<String>()
        var result = headers["Result"] ?: "*"

        for (token in tokens) {
            when {
                token in RESULT_TOKENS -> {
                    result = token
                    break
                }
                token.startsWith("$") -> continue
                token.all { it.isDigit() || it == '.' } -> continue
                else -> {
                    val cleanedToken = stripMoveNumberAndGlyphs(token).first
                    if (cleanedToken.isEmpty() || cleanedToken in RESULT_TOKENS) {
                        if (cleanedToken in RESULT_TOKENS) result = cleanedToken
                        continue
                    }
                    val move = board.parseSan(cleanedToken) ?: board.moveFromUci(cleanedToken)
                    if (move != null) {
                        sanMoves.add(board.toSan(move))
                        uciMoves.add(move.toUci())
                        board.makeMove(move)
                    } else {
                        break
                    }
                }
            }
        }

        if (sanMoves.isEmpty() && headers.isEmpty()) return null

        return ParsedPgnGame(
            headers = headers,
            sanMoves = sanMoves,
            uciMoves = uciMoves,
            initialFen = normalizedInitialFen,
            result = result,
            rawPgn = block.trim()
        )
    }

    /**
     * Full annotated PGN parser preserving nested variations ( ... ),
     * multi-line { ... } / ; comments, [%eval ...] scores/depth, and $NAG glyphs.
     */
    fun parseAnnotatedSingle(block: String): ParsedPgnGame? {
        val headers = LinkedHashMap<String, String>()
        val movetextBuilder = StringBuilder()
        var inBraceHeader = false

        for (line in block.replace("\r\n", "\n").replace("\r", "\n").split("\n")) {
            val trimmed = line.trim()
            val match = if (!inBraceHeader) headerRegex.matchEntire(trimmed) else null
            if (match != null) {
                headers[match.groupValues[1]] = match.groupValues[2]
            } else if (inBraceHeader || !trimmed.startsWith("%")) {
                for (ch in line) {
                    if (ch == '{') inBraceHeader = true
                    else if (ch == '}') inBraceHeader = false
                }
                movetextBuilder.append(line).append('\n')
            }
        }

        val initialFen = headers["FEN"] ?: ChessBoard.STARTING_FEN
        val startBoard = ChessBoard()
        if (!startBoard.loadFen(initialFen)) {
            startBoard.reset()
        }
        val normalizedInitialFen = startBoard.toFen()
        var result = headers["Result"] ?: "*"

        val tokens = tokenizeAnnotated(movetextBuilder.toString())

        // Mutable builder node used while constructing the recursive tree, then frozen into immutable PgnMoveNode
        class MutableNode(
            val id: String,
            val move: ChessMove,
            val san: String,
            val uci: String,
            val fenBefore: String,
            val fenAfter: String,
            val isWhiteMove: Boolean,
            val fullMoveNumber: Int,
            val parent: MutableNode?,
            var comment: String = "",
            var evalCpWhite: Int? = null,
            var mateWhite: Int? = null,
            var depth: Int? = null,
            var nags: MutableList<Int> = mutableListOf(),
            val children: MutableList<MutableNode> = mutableListOf()
        ) {
            fun freeze(): PgnMoveNode = PgnMoveNode(
                id = id,
                move = move,
                san = san,
                uci = uci,
                fenBefore = fenBefore,
                fenAfter = fenAfter,
                isWhiteMove = isWhiteMove,
                fullMoveNumber = fullMoveNumber,
                comment = comment.trim(),
                evalCpWhite = evalCpWhite,
                mateWhite = mateWhite,
                depth = depth,
                classification = PgnTreeUtils.classificationFromNags(nags),
                nags = nags.toList(),
                children = children.map { it.freeze() }
            )
        }

        val rootChildren = mutableListOf<MutableNode>()
        var rootComment = ""
        var rootEvalCp: Int? = null
        var rootMate: Int? = null
        var rootDepth: Int? = null

        class Frame(
            var boardFen: String,
            var parentNode: MutableNode?, // null = root
            var lastNode: MutableNode?
        )

        val stack = ArrayDeque<Frame>()
        var currentBoardFen = normalizedInitialFen
        var parentNode: MutableNode? = null
        var lastNode: MutableNode? = null
        val board = ChessBoard()

        fun attachComment(rawComment: String) {
            val trimmed = rawComment.trim()
            if (trimmed.isEmpty()) return
            val (cp, mate, depth) = PgnTreeUtils.parseEvalFromComment(trimmed)
            val clean = PgnTreeUtils.stripTagsAndCleanComment(trimmed)
            val target = lastNode
            if (target != null) {
                if (cp != null && target.evalCpWhite == null) target.evalCpWhite = cp
                if (mate != null && target.mateWhite == null) target.mateWhite = mate
                if (depth != null && target.depth == null) target.depth = depth
                if (clean.isNotBlank()) {
                    target.comment = if (target.comment.isBlank()) clean else "${target.comment} $clean"
                }
            } else if (stack.isEmpty()) {
                if (cp != null && rootEvalCp == null) rootEvalCp = cp
                if (mate != null && rootMate == null) rootMate = mate
                if (depth != null && rootDepth == null) rootDepth = depth
                if (clean.isNotBlank()) {
                    rootComment = if (rootComment.isBlank()) clean else "$rootComment $clean"
                }
            }
        }

        for (tok in tokens) {
            when (tok.kind) {
                TokenKind.COMMENT -> attachComment(tok.text)
                TokenKind.OPEN_PAREN -> {
                    // Save current line state and rewind to before lastNode so this variation branches as sibling of lastNode
                    stack.addLast(Frame(currentBoardFen, parentNode, lastNode))
                    val branchFrom = lastNode
                    if (branchFrom != null) {
                        currentBoardFen = branchFrom.fenBefore
                        parentNode = branchFrom.parent
                        lastNode = null
                    }
                }
                TokenKind.CLOSE_PAREN -> {
                    if (stack.isNotEmpty()) {
                        val restored = stack.removeLast()
                        currentBoardFen = restored.boardFen
                        parentNode = restored.parentNode
                        lastNode = restored.lastNode
                    }
                }
                TokenKind.NAG -> {
                    val nagNum = tok.text.removePrefix("$").toIntOrNull()
                    if (nagNum != null && lastNode != null) {
                        if (nagNum !in lastNode!!.nags) lastNode!!.nags.add(nagNum)
                    }
                }
                TokenKind.WORD -> {
                    val rawWord = tok.text
                    if (rawWord in RESULT_TOKENS) {
                        if (stack.isEmpty()) result = rawWord
                        if (stack.isEmpty()) break
                        continue
                    }
                    if (rawWord.all { it.isDigit() || it == '.' }) continue

                    val (moveStr, inlineNag) = stripMoveNumberAndGlyphs(rawWord)
                    if (moveStr.isEmpty()) continue
                    if (moveStr in RESULT_TOKENS) {
                        if (stack.isEmpty()) result = moveStr
                        if (stack.isEmpty()) break
                        continue
                    }

                    board.loadFen(currentBoardFen)
                    val mv = board.parseSan(moveStr) ?: board.moveFromUci(moveStr) ?: continue
                    val san = board.toSan(mv)
                    val isWhite = board.sideToMove == PieceColor.WHITE
                    val fullMoveNum = board.fullMoveNumber
                    val fenBefore = currentBoardFen
                    board.makeMove(mv)
                    val fenAfter = board.toFen()

                    val newNode = MutableNode(
                        id = PgnTreeUtils.newNodeId(),
                        move = mv,
                        san = san,
                        uci = mv.toUci(),
                        fenBefore = fenBefore,
                        fenAfter = fenAfter,
                        isWhiteMove = isWhite,
                        fullMoveNumber = fullMoveNum,
                        parent = parentNode
                    )
                    if (inlineNag != null) newNode.nags.add(inlineNag)

                    if (parentNode == null) {
                        rootChildren.add(newNode)
                    } else {
                        parentNode!!.children.add(newNode)
                    }
                    parentNode = newNode
                    lastNode = newNode
                    currentBoardFen = fenAfter
                }
            }
        }

        val frozenTree = rootChildren.map { it.freeze() }
        val mainNodes = PgnTreeUtils.extractMainLine(frozenTree)
        if (mainNodes.isEmpty() && headers.isEmpty() && rootComment.isBlank()) return null

        return ParsedPgnGame(
            headers = headers,
            sanMoves = mainNodes.map { it.san },
            uciMoves = mainNodes.map { it.uci },
            initialFen = normalizedInitialFen,
            result = result,
            rawPgn = block.trim(),
            rootComment = rootComment.trim(),
            rootEvalCpWhite = rootEvalCp,
            rootMateWhite = rootMate,
            rootDepth = rootDepth,
            moveTree = frozenTree
        )
    }

    private enum class TokenKind { WORD, COMMENT, OPEN_PAREN, CLOSE_PAREN, NAG }
    private data class PgnToken(val kind: TokenKind, val text: String)

    private fun tokenizeAnnotated(text: String): List<PgnToken> {
        val out = mutableListOf<PgnToken>()
        val len = text.length
        var i = 0
        while (i < len) {
            val ch = text[i]
            when {
                ch.isWhitespace() -> i++
                ch == '{' -> {
                    val start = i + 1
                    val end = text.indexOf('}', start)
                    if (end == -1) {
                        out.add(PgnToken(TokenKind.COMMENT, text.substring(start)))
                        i = len
                    } else {
                        out.add(PgnToken(TokenKind.COMMENT, text.substring(start, end)))
                        i = end + 1
                    }
                }
                ch == ';' -> {
                    val start = i + 1
                    val end = text.indexOf('\n', start)
                    if (end == -1) {
                        out.add(PgnToken(TokenKind.COMMENT, text.substring(start)))
                        i = len
                    } else {
                        out.add(PgnToken(TokenKind.COMMENT, text.substring(start, end)))
                        i = end + 1
                    }
                }
                ch == '(' -> {
                    out.add(PgnToken(TokenKind.OPEN_PAREN, "("))
                    i++
                }
                ch == ')' -> {
                    out.add(PgnToken(TokenKind.CLOSE_PAREN, ")"))
                    i++
                }
                ch == '$' -> {
                    val start = i
                    i++
                    while (i < len && text[i].isDigit()) i++
                    out.add(PgnToken(TokenKind.NAG, text.substring(start, i)))
                }
                else -> {
                    val start = i
                    while (i < len && !text[i].isWhitespace() && text[i] != '{' && text[i] != '}' &&
                        text[i] != '(' && text[i] != ')' && text[i] != ';' && text[i] != '$'
                    ) {
                        i++
                    }
                    val word = text.substring(start, i).trim()
                    if (word.isNotEmpty()) {
                        out.add(PgnToken(TokenKind.WORD, word))
                    }
                }
            }
        }
        return out
    }

    private fun stripMoveNumberAndGlyphs(raw: String): Pair<String, Int?> {
        var s = raw.replace(Regex("""^\d+\.+"""), "").trim()
        var nag: Int? = null
        val suffixes = listOf("!!", "??", "!?", "?!", "!", "?")
        for (suf in suffixes) {
            if (s.endsWith(suf) && s.length > suf.length) {
                nag = PgnTreeUtils.suffixToNag(suf)
                s = s.removeSuffix(suf)
                break
            }
        }
        return s to nag
    }

    private fun stripCommentsAndVariations(text: String): String {
        val sb = StringBuilder(text.length)
        var inBrace = false
        var parenDepth = 0
        for (ch in text) {
            when {
                ch == '{' -> inBrace = true
                ch == '}' -> inBrace = false
                inBrace -> Unit
                ch == '(' -> parenDepth++
                ch == ')' -> if (parenDepth > 0) parenDepth--
                parenDepth > 0 -> Unit
                else -> sb.append(ch)
            }
        }
        return sb.toString()
    }

    fun exportPgn(
        event: String,
        white: String,
        black: String,
        result: String,
        initialFen: String,
        sanMoves: List<String>,
        date: String = ""
    ): String {
        val sb = StringBuilder()
        sb.append("[Event \"$event\"]\n")
        sb.append("[Site \"NeonChess UCI\"]\n")
        if (date.isNotBlank()) sb.append("[Date \"$date\"]\n")
        sb.append("[White \"$white\"]\n")
        sb.append("[Black \"$black\"]\n")
        sb.append("[Result \"$result\"]\n")
        if (initialFen != ChessBoard.STARTING_FEN) {
            sb.append("[SetUp \"1\"]\n")
            sb.append("[FEN \"$initialFen\"]\n")
        }
        sb.append('\n')
        for (i in sanMoves.indices) {
            if (i % 2 == 0) {
                sb.append("${i / 2 + 1}. ")
            }
            sb.append(sanMoves[i]).append(' ')
        }
        sb.append(result)
        return sb.toString().trim()
    }
}
