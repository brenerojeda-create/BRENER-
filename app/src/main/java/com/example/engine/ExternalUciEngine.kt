package com.example.engine

import com.example.chess.ChessBoard
import com.example.chess.PieceColor
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import java.io.BufferedReader
import java.io.BufferedWriter
import java.io.File
import java.io.InputStreamReader
import java.io.OutputStreamWriter
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.atomic.AtomicBoolean

/**
 * Communicates with a standalone native UCI chess engine executable (e.g., Stockfish 19 ARM64
 * binary or an Open Exchange OEX engine binary) via standard stdin/stdout pipes.
 */
class ExternalUciEngine(
    initialProfile: EngineProfile
) : ChessEngineSession {
    @Volatile
    override var profile: EngineProfile = initialProfile
        private set

    private var process: Process? = null
    private var writer: BufferedWriter? = null
    private var reader: BufferedReader? = null
    private val stopping = AtomicBoolean(false)

    var detectedName: String = initialProfile.name
        private set
    var detectedAuthor: String = initialProfile.author
        private set
    val discoveredOptions: MutableList<String> = mutableListOf()
    val discoveredOptionDefs: MutableList<UciOptionDef> = mutableListOf()

    override suspend fun initialize(onLog: (ConsoleDirection, String) -> Unit): Boolean = withContext(Dispatchers.IO) {
        val path = profile.binaryPath
        if (path.isNullOrBlank()) {
            onLog(ConsoleDirection.ERR, "No se especificó ruta del binario UCI.")
            return@withContext false
        }
        val file = File(path)
        if (!file.exists()) {
            onLog(ConsoleDirection.ERR, "No existe el binario: $path")
            return@withContext false
        }
        if (!file.canExecute()) {
            file.setExecutable(true, false)
        }

        try {
            val pb = ProcessBuilder(file.absolutePath)
                .directory(file.parentFile)
                .redirectErrorStream(true)
            val proc = pb.start()
            process = proc
            writer = BufferedWriter(OutputStreamWriter(proc.outputStream))
            reader = BufferedReader(InputStreamReader(proc.inputStream))

            sendLine("uci", onLog)
            val ok = withTimeoutOrNull(5_000L) {
                while (true) {
                    val line = reader?.readLine() ?: return@withTimeoutOrNull false
                    onLog(ConsoleDirection.IN, line)
                    when {
                        line.startsWith("id name ") -> detectedName = line.removePrefix("id name ").trim()
                        line.startsWith("id author ") -> detectedAuthor = line.removePrefix("id author ").trim()
                        line.startsWith("option name ") -> {
                            val parsed = parseUciOptionLine(line)
                            if (parsed != null) {
                                if (parsed.name !in discoveredOptions) {
                                    discoveredOptions.add(parsed.name)
                                }
                                if (discoveredOptionDefs.none { it.name.equals(parsed.name, ignoreCase = true) }) {
                                    discoveredOptionDefs.add(parsed)
                                }
                            } else {
                                val namePart = line.substringAfter("option name ").substringBefore(" type ").trim()
                                if (namePart.isNotEmpty() && namePart !in discoveredOptions) {
                                    discoveredOptions.add(namePart)
                                }
                            }
                        }
                        line.trim() == "uciok" -> return@withTimeoutOrNull true
                    }
                }
                false
            } ?: false

            if (!ok) {
                onLog(ConsoleDirection.ERR, "Tiempo agotado esperando 'uciok' del motor.")
                shutdown()
                return@withContext false
            }

            profile = profile.copy(
                name = detectedName.ifBlank { profile.name },
                author = detectedAuthor.ifBlank { profile.author },
                status = EngineStatus.READY
            )
            applyOptions(profile, onLog)
            true
        } catch (e: Exception) {
            val msg = e.message ?: "Error al ejecutar binario UCI"
            onLog(ConsoleDirection.ERR, "Fallo al iniciar motor externo: $msg")
            shutdown()
            false
        }
    }

    override suspend fun applyOptions(updated: EngineProfile, onLog: (ConsoleDirection, String) -> Unit) = withContext(Dispatchers.IO) {
        profile = updated
        if (writer == null) return@withContext
        try {
            sendOptionIfSafe("Hash", updated.hashMb.toString(), onLog)
            sendOptionIfSafe("Threads", updated.threads.toString(), onLog)
            sendOptionIfSafe("Ponder", updated.ponder.toString(), onLog)
            sendOptionIfSafe("MultiPV", updated.multiPv.toString(), onLog)
            sendOptionIfSafe("Skill Level", updated.skillLevel.toString(), onLog)
            sendOptionIfSafe("Contempt", updated.contempt.toString(), onLog)
            sendOptionIfSafe("Move Overhead", updated.moveOverheadMs.toString(), onLog)
            updated.customOptions.forEach { (k, v) ->
                if (k.isNotBlank() && v.isNotBlank()) {
                    sendLine("setoption name $k value $v", onLog)
                }
            }
            sendLine("isready", onLog)
            withTimeoutOrNull(3_000L) {
                while (true) {
                    val line = reader?.readLine() ?: break
                    onLog(ConsoleDirection.IN, line)
                    if (line.trim() == "readyok") break
                }
            }
        } catch (e: Exception) {
            onLog(ConsoleDirection.ERR, "Error aplicando opciones UCI: ${e.message}")
        }
    }

    private fun sendOptionIfSafe(name: String, value: String, onLog: (ConsoleDirection, String) -> Unit) {
        if (discoveredOptions.isEmpty() || discoveredOptions.any { it.equals(name, ignoreCase = true) }) {
            sendLine("setoption name $name value $value", onLog)
        }
    }

    override suspend fun newGame(onLog: (ConsoleDirection, String) -> Unit) = withContext(Dispatchers.IO) {
        if (writer == null) return@withContext
        try {
            sendLine("ucinewgame", onLog)
            sendLine("isready", onLog)
            withTimeoutOrNull(3_000L) {
                while (true) {
                    val line = reader?.readLine() ?: break
                    onLog(ConsoleDirection.IN, line)
                    if (line.trim() == "readyok") break
                }
            }
        } catch (e: Exception) {
            onLog(ConsoleDirection.ERR, "Error en ucinewgame: ${e.message}")
        }
    }

    override suspend fun search(
        fen: String,
        moveTimeMs: Long?,
        multiPv: Int,
        infinite: Boolean,
        onInfo: (List<EngineInfoLine>) -> Unit,
        onLog: (ConsoleDirection, String) -> Unit
    ): EngineSearchResult = withContext(Dispatchers.IO) {
        if (process == null || writer == null || reader == null) {
            val ok = initialize(onLog)
            if (!ok) {
                return@withContext EngineSearchResult(null, null, emptyList(), 0L, 0, 0L)
            }
        }

        stopping.set(false)
        val board = ChessBoard()
        board.loadFen(fen)
        val side = board.sideToMove

        val startMs = System.currentTimeMillis()
        val linesByPv = ConcurrentHashMap<Int, EngineInfoLine>()
        var bestMove: String? = null
        var ponderMove: String? = null
        var lastEmitMs = 0L

        try {
            sendOptionIfSafe("MultiPV", multiPv.coerceIn(1, 4).toString(), onLog)
            sendLine("position fen $fen", onLog)
            val goCmd = if (infinite) {
                "go infinite"
            } else {
                "go movetime ${(moveTimeMs ?: 3000L).coerceIn(100L, 120_000L)}"
            }
            sendLine(goCmd, onLog)

            while (true) {
                val rawLine = reader?.readLine() ?: break
                val line = rawLine.trim()
                if (line.isEmpty()) continue

                if (line.startsWith("info ")) {
                    val parsed = parseInfoLine(line, fen, side)
                    if (parsed != null) {
                        linesByPv[parsed.multiPvIndex] = parsed
                        val now = System.currentTimeMillis()
                        if (now - lastEmitMs > 120L || parsed.depth <= 3) {
                            lastEmitMs = now
                            onInfo(linesByPv.values.sortedBy { it.multiPvIndex })
                        }
                    }
                    onLog(ConsoleDirection.IN, line)
                } else if (line.startsWith("bestmove ")) {
                    onLog(ConsoleDirection.IN, line)
                    val parts = line.split(Regex("\\s+"))
                    bestMove = parts.getOrNull(1)?.takeIf { it != "(none)" && it != "0000" }
                    val ponderIdx = parts.indexOf("ponder")
                    if (ponderIdx != -1) {
                        ponderMove = parts.getOrNull(ponderIdx + 1)
                    }
                    break
                } else {
                    onLog(ConsoleDirection.IN, line)
                }
            }
        } catch (e: Exception) {
            onLog(ConsoleDirection.ERR, "Error durante búsqueda UCI: ${e.message}")
        }

        val finalLines = linesByPv.values.sortedBy { it.multiPvIndex }
        if (finalLines.isNotEmpty()) onInfo(finalLines)
        val elapsed = (System.currentTimeMillis() - startMs).coerceAtLeast(1L)
        EngineSearchResult(
            bestMoveUci = bestMove,
            ponderMoveUci = ponderMove,
            lines = finalLines,
            elapsedMs = elapsed,
            finalDepth = finalLines.firstOrNull()?.depth ?: 0,
            totalNodes = finalLines.firstOrNull()?.nodes ?: 0L
        )
    }

    override fun stop() {
        stopping.set(true)
        try {
            writer?.apply {
                write("stop\n")
                flush()
            }
        } catch (_: Exception) { }
    }

    override fun shutdown() {
        stopping.set(true)
        try {
            writer?.apply {
                write("quit\n")
                flush()
            }
        } catch (_: Exception) { }
        try { reader?.close() } catch (_: Exception) { }
        try { writer?.close() } catch (_: Exception) { }
        try { process?.destroy() } catch (_: Exception) { }
        process = null
        writer = null
        reader = null
    }

    private fun sendLine(cmd: String, onLog: (ConsoleDirection, String) -> Unit) {
        onLog(ConsoleDirection.OUT, cmd)
        writer?.apply {
            write(cmd)
            write("\n")
            flush()
        }
    }

    private fun parseInfoLine(line: String, fen: String, side: PieceColor): EngineInfoLine? {
        val tokens = line.split(Regex("\\s+"))
        var depth = 0
        var selDepth = 0
        var multiPv = 1
        var nodes = 0L
        var nps = 0L
        var hashFull = 0
        var timeMs = 0L
        var scoreCp: Int? = null
        var mate: Int? = null
        var wdl: Triple<Int, Int, Int>? = null
        var pvUci: List<String> = emptyList()

        var i = 1
        while (i < tokens.size) {
            when (tokens[i]) {
                "depth" -> depth = tokens.getOrNull(i + 1)?.toIntOrNull() ?: depth
                "seldepth" -> selDepth = tokens.getOrNull(i + 1)?.toIntOrNull() ?: selDepth
                "multipv" -> multiPv = tokens.getOrNull(i + 1)?.toIntOrNull() ?: multiPv
                "nodes" -> nodes = tokens.getOrNull(i + 1)?.toLongOrNull() ?: nodes
                "nps" -> nps = tokens.getOrNull(i + 1)?.toLongOrNull() ?: nps
                "hashfull" -> hashFull = tokens.getOrNull(i + 1)?.toIntOrNull() ?: hashFull
                "time" -> timeMs = tokens.getOrNull(i + 1)?.toLongOrNull() ?: timeMs
                "wdl" -> {
                    val w = tokens.getOrNull(i + 1)?.toIntOrNull()
                    val d = tokens.getOrNull(i + 2)?.toIntOrNull()
                    val l = tokens.getOrNull(i + 3)?.toIntOrNull()
                    if (w != null && d != null && l != null) {
                        wdl = if (side == PieceColor.WHITE) Triple(w, d, l) else Triple(l, d, w)
                    }
                    i += 3
                }
                "score" -> {
                    val kind = tokens.getOrNull(i + 1)
                    val value = tokens.getOrNull(i + 2)?.toIntOrNull()
                    if (value != null) {
                        when (kind) {
                            "cp" -> scoreCp = if (side == PieceColor.WHITE) value else -value
                            "mate" -> mate = if (side == PieceColor.WHITE) value else -value
                        }
                    }
                    i += 2
                }
                "pv" -> {
                    pvUci = tokens.subList(i + 1, tokens.size)
                    break
                }
            }
            i++
        }

        if (depth == 0 && pvUci.isEmpty()) return null
        val cpWhite = scoreCp ?: (mate?.let { if (it > 0) 9900 else -9900 } ?: 0)
        return EngineInfoLine(
            multiPvIndex = multiPv,
            depth = depth,
            selDepth = selDepth,
            scoreCpWhite = cpWhite,
            mateInWhite = mate,
            nodes = nodes,
            nps = nps,
            hashFullPerMille = hashFull,
            timeMs = timeMs,
            wdlWhite = wdl ?: computeWdlFromCp(cpWhite, mate),
            pvUci = pvUci,
            pvSan = uciPvToSan(fen, pvUci)
        )
    }

    companion object {
        suspend fun probeOptions(
            profile: EngineProfile,
            onLog: (ConsoleDirection, String) -> Unit
        ): List<UciOptionDef> = withContext(Dispatchers.IO) {
            val path = profile.binaryPath ?: return@withContext emptyList()
            val file = File(path)
            if (!file.exists()) return@withContext emptyList()
            if (!file.canExecute()) file.setExecutable(true, false)

            var proc: Process? = null
            var writer: BufferedWriter? = null
            var reader: BufferedReader? = null
            val defs = mutableListOf<UciOptionDef>()
            try {
                proc = ProcessBuilder(file.absolutePath)
                    .directory(file.parentFile)
                    .redirectErrorStream(true)
                    .start()
                writer = BufferedWriter(OutputStreamWriter(proc.outputStream))
                reader = BufferedReader(InputStreamReader(proc.inputStream))
                onLog(ConsoleDirection.OUT, "uci")
                writer.write("uci\n")
                writer.flush()

                withTimeoutOrNull(5_000L) {
                    while (true) {
                        val line = reader.readLine() ?: break
                        if (line.startsWith("option name ")) {
                            val parsed = parseUciOptionLine(line)
                            if (parsed != null && defs.none { it.name.equals(parsed.name, ignoreCase = true) }) {
                                defs.add(parsed)
                            }
                        } else if (line.trim() == "uciok") {
                            onLog(ConsoleDirection.IN, "uciok (${defs.size} opciones UCI detectadas)")
                            break
                        }
                    }
                }
            } catch (e: Exception) {
                onLog(ConsoleDirection.ERR, "Error leyendo opciones UCI: ${e.message}")
            } finally {
                try { writer?.write("quit\n"); writer?.flush() } catch (_: Exception) {}
                try { reader?.close() } catch (_: Exception) {}
                try { writer?.close() } catch (_: Exception) {}
                try { proc?.destroy() } catch (_: Exception) {}
            }
            defs
        }
    }
}
