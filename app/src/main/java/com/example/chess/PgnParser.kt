package com.example.chess

data class ParsedPgnGame(
    val headers: Map<String, String>,
    val sanMoves: List<String>,
    val uciMoves: List<String>,
    val initialFen: String,
    val result: String,
    val rawPgn: String
) {
    val event: String get() = headers["Event"] ?: "Partida importada"
    val white: String get() = headers["White"] ?: "Blancas"
    val black: String get() = headers["Black"] ?: "Negras"
    val date: String get() = headers["Date"] ?: ""
    val eco: String get() = headers["ECO"] ?: ""
    val opening: String get() = headers["Opening"] ?: ""
}

object PgnParser {
    private val headerRegex = Regex("""\[([A-Za-z0-9_]+)\s+"([^"]*)"\]""")

    fun parseMultiple(pgnText: String): List<ParsedPgnGame> {
        val cleaned = pgnText.replace("\r\n", "\n").replace("\r", "\n").trim()
        if (cleaned.isEmpty()) return emptyList()

        val blocks = splitIntoGames(cleaned)
        return blocks.mapNotNull { block -> parseSingle(block) }
    }

    private fun splitIntoGames(text: String): List<String> {
        val lines = text.split("\n")
        val games = mutableListOf<String>()
        val current = StringBuilder()
        var sawMovetext = false

        for (line in lines) {
            val trimmed = line.trim()
            val isHeader = trimmed.startsWith("[") && trimmed.endsWith("]") && headerRegex.matches(trimmed)
            if (isHeader && sawMovetext && current.isNotBlank()) {
                games.add(current.toString().trim())
                current.clear()
                sawMovetext = false
            }
            if (!isHeader && trimmed.isNotEmpty()) {
                sawMovetext = true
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
                // Reached movetext; stop early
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

        val sanMoves = mutableListOf<String>()
        val uciMoves = mutableListOf<String>()
        var result = headers["Result"] ?: "*"

        for (token in tokens) {
            when {
                token in RESULT_TOKENS -> {
                    result = token
                    break
                }
                token.startsWith("$") -> continue // NAG
                token.all { it.isDigit() || it == '.' } -> continue // Move number
                else -> {
                    val cleanedToken = token.replace(Regex("""^\d+\.+"""), "")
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
            initialFen = initialFen,
            result = result,
            rawPgn = block.trim()
        )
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

    private val RESULT_TOKENS = setOf("1-0", "0-1", "1/2-1/2", "*")
}
