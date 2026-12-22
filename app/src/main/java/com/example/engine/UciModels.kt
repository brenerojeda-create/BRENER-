package com.example.engine

import com.example.chess.ChessBoard
import com.example.chess.PieceColor

enum class EngineKind(val spanishLabel: String) {
    BUILT_IN_PRO("Integrado Pro"),
    BUILT_IN_TACTICAL("Integrado Táctico"),
    EXTERNAL_BINARY("Binario UCI"),
    OEX_APK("APK OEX / Stockfish")
}

enum class EngineStatus(val spanishLabel: String) {
    READY("Listo"),
    THINKING("Calculando"),
    ERROR("Error / Restringido"),
    TESTING("Verificando UCI")
}

data class EngineProfile(
    val id: String,
    val name: String,
    val author: String = "Desconocido",
    val kind: EngineKind,
    val binaryPath: String? = null,
    val packageName: String? = null,
    val abi: String = "kotlin-vm",
    val hashMb: Int = 128,
    val threads: Int = 2,
    val ponder: Boolean = false,
    val multiPv: Int = 1,
    val skillLevel: Int = 20,
    val contempt: Int = 0,
    val moveOverheadMs: Int = 15,
    val customOptions: Map<String, String> = emptyMap(),
    val status: EngineStatus = EngineStatus.READY,
    val diagnosticNote: String = ""
) {
    val isBuiltIn: Boolean get() = kind == EngineKind.BUILT_IN_PRO || kind == EngineKind.BUILT_IN_TACTICAL
}

data class EngineInfoLine(
    val multiPvIndex: Int = 1,
    val depth: Int = 0,
    val selDepth: Int = 0,
    val scoreCpWhite: Int = 0,
    val mateInWhite: Int? = null,
    val nodes: Long = 0L,
    val nps: Long = 0L,
    val hashFullPerMille: Int = 0,
    val timeMs: Long = 0L,
    val wdlWhite: Triple<Int, Int, Int>? = null, // win, draw, loss out of 1000
    val pvUci: List<String> = emptyList(),
    val pvSan: List<String> = emptyList()
) {
    fun formatScore(): String = when {
        mateInWhite != null -> if (mateInWhite > 0) "+M$mateInWhite" else "-M${kotlin.math.abs(mateInWhite)}"
        scoreCpWhite >= 0 -> "+%.2f".format(scoreCpWhite / 100.0)
        else -> "%.2f".format(scoreCpWhite / 100.0)
    }

    fun toDisplayUciString(sideToMove: PieceColor): String {
        val scorePart = if (mateInWhite != null) {
            val m = if (sideToMove == PieceColor.WHITE) mateInWhite else -mateInWhite
            "mate $m"
        } else {
            val cp = if (sideToMove == PieceColor.WHITE) scoreCpWhite else -scoreCpWhite
            "cp $cp"
        }
        return "info depth $depth seldepth $selDepth multipv $multiPvIndex score $scorePart nodes $nodes nps $nps hashfull $hashFullPerMille time $timeMs pv ${pvUci.joinToString(" ")}"
    }
}

data class EngineSearchResult(
    val bestMoveUci: String?,
    val ponderMoveUci: String?,
    val lines: List<EngineInfoLine>,
    val elapsedMs: Long,
    val finalDepth: Int,
    val totalNodes: Long
)

enum class ConsoleDirection { OUT, IN, SYS, ERR }

data class UciConsoleEntry(
    val id: Long,
    val engineName: String,
    val direction: ConsoleDirection,
    val text: String,
    val timestampMs: Long = System.currentTimeMillis()
)

data class UciOptionDef(
    val name: String,
    val type: String, // check, spin, combo, string, button
    val defaultValue: String = "",
    val min: Int? = null,
    val max: Int? = null,
    val vars: List<String> = emptyList()
)

fun parseUciOptionLine(line: String): UciOptionDef? {
    if (!line.startsWith("option name ")) return null
    val typeMarkerIdx = line.indexOf(" type ")
    if (typeMarkerIdx <= 12) return null
    val name = line.substring(12, typeMarkerIdx).trim()
    if (name.isEmpty()) return null
    val rest = line.substring(typeMarkerIdx + 6).trim()
    val tokens = rest.split(Regex("\\s+"))
    val type = tokens.firstOrNull()?.lowercase() ?: return null

    var defaultVal = ""
    var minVal: Int? = null
    var maxVal: Int? = null
    val vars = mutableListOf<String>()

    val keywords = setOf("default", "min", "max", "var")
    var i = 1
    while (i < tokens.size) {
        when (tokens[i].lowercase()) {
            "default" -> {
                val buf = mutableListOf<String>()
                i++
                while (i < tokens.size && tokens[i].lowercase() !in keywords) {
                    buf.add(tokens[i])
                    i++
                }
                defaultVal = buf.joinToString(" ").let { if (it == "<empty>") "" else it }
                continue
            }
            "min" -> minVal = tokens.getOrNull(i + 1)?.toIntOrNull()
            "max" -> maxVal = tokens.getOrNull(i + 1)?.toIntOrNull()
            "var" -> {
                val buf = mutableListOf<String>()
                i++
                while (i < tokens.size && tokens[i].lowercase() !in keywords) {
                    buf.add(tokens[i])
                    i++
                }
                val v = buf.joinToString(" ")
                if (v.isNotEmpty()) vars.add(v)
                continue
            }
        }
        i++
    }
    return UciOptionDef(
        name = name,
        type = type,
        defaultValue = defaultVal,
        min = minVal,
        max = maxVal,
        vars = vars
    )
}

interface ChessEngineSession {
    val profile: EngineProfile
    suspend fun initialize(onLog: (ConsoleDirection, String) -> Unit): Boolean
    suspend fun applyOptions(updated: EngineProfile, onLog: (ConsoleDirection, String) -> Unit)
    suspend fun newGame(onLog: (ConsoleDirection, String) -> Unit)
    suspend fun search(
        fen: String,
        moveTimeMs: Long?,
        multiPv: Int,
        infinite: Boolean,
        onInfo: (List<EngineInfoLine>) -> Unit,
        onLog: (ConsoleDirection, String) -> Unit
    ): EngineSearchResult
    fun stop()
    fun shutdown()
}

fun computeWdlFromCp(cpWhite: Int, mateWhite: Int?): Triple<Int, Int, Int> {
    if (mateWhite != null) {
        return if (mateWhite > 0) Triple(1000, 0, 0) else Triple(0, 0, 1000)
    }
    val clamped = cpWhite.coerceIn(-1200, 1200)
    val winProb = 1.0 / (1.0 + kotlin.math.exp(-clamped / 160.0))
    val lossProb = 1.0 / (1.0 + kotlin.math.exp(clamped / 160.0))
    val drawSpread = kotlin.math.exp(-kotlin.math.abs(clamped) / 360.0)
    val rawWin = winProb * (1.0 - 0.55 * drawSpread)
    val rawLoss = lossProb * (1.0 - 0.55 * drawSpread)
    val rawDraw = (1.0 - rawWin - rawLoss).coerceAtLeast(0.02)
    val sum = rawWin + rawDraw + rawLoss
    val w = ((rawWin / sum) * 1000).toInt()
    val l = ((rawLoss / sum) * 1000).toInt()
    val d = (1000 - w - l).coerceAtLeast(0)
    return Triple(w, d, l)
}

fun uciPvToSan(fen: String, pvUci: List<String>, maxPlies: Int = 8): List<String> {
    val board = ChessBoard()
    if (!board.loadFen(fen)) return pvUci.take(maxPlies)
    val out = mutableListOf<String>()
    for (uci in pvUci.take(maxPlies)) {
        val m = board.moveFromUci(uci) ?: break
        out.add(board.toSan(m))
        board.makeMove(m)
    }
    return out
}
