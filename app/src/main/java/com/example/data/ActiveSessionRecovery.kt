package com.example.data

import android.content.Context
import java.io.File

/**
 * Lightweight single-slot plain-text autosave ("papelera momentánea") so an active
 * game in progress (especially an Engine vs Engine duel on a tablet) survives app
 * minimization, phone calls, or Android reclaiming the process.
 *
 * Stores ONLY the single current active session in `filesDir/active_recovery.txt`
 * using atomic temp-file replacement, and is automatically cleared once the game
 * finishes or is replaced.
 */
data class RecoverySnapshot(
    val mode: String,             // "PLAY", "ARENA", or "ANALYSIS"
    val initialFen: String,
    val uciMoves: List<String>,
    val currentPly: Int,
    val title: String,
    val playerColor: String,      // "WHITE" or "BLACK"
    val flipped: Boolean,
    val mainLineUci: List<String> = emptyList(),
    val branchFromPly: Int? = null,
    val savedAtMs: Long = System.currentTimeMillis()
)

class ActiveSessionRecovery(context: Context) {
    private val file = File(context.filesDir, "active_recovery.txt")
    private val tmpFile = File(context.filesDir, "active_recovery.txt.tmp")

    @Volatile
    private var lastSignature: String = ""

    fun save(snapshot: RecoverySnapshot, force: Boolean = false) {
        val signature = buildString {
            append(snapshot.mode).append('|')
            append(snapshot.initialFen).append('|')
            append(snapshot.uciMoves.joinToString(",")).append('|')
            append(snapshot.currentPly).append('|')
            append(snapshot.playerColor).append('|')
            append(snapshot.flipped).append('|')
            append(snapshot.mainLineUci.joinToString(",")).append('|')
            append(snapshot.branchFromPly ?: -1)
        }
        if (!force && signature == lastSignature && file.exists()) return
        try {
            val content = buildString {
                appendLine("mode=${snapshot.mode}")
                appendLine("initialFen=${snapshot.initialFen}")
                appendLine("uciMoves=${snapshot.uciMoves.joinToString(",")}")
                appendLine("currentPly=${snapshot.currentPly}")
                appendLine("title=${snapshot.title.replace("\n", " ").replace("\r", " ")}")
                appendLine("playerColor=${snapshot.playerColor}")
                appendLine("flipped=${snapshot.flipped}")
                appendLine("mainLineUci=${snapshot.mainLineUci.joinToString(",")}")
                appendLine("branchFromPly=${snapshot.branchFromPly ?: -1}")
                appendLine("savedAtMs=${snapshot.savedAtMs}")
            }
            tmpFile.writeText(content, Charsets.UTF_8)
            if (!tmpFile.renameTo(file)) {
                file.writeText(content, Charsets.UTF_8)
                tmpFile.delete()
            }
            lastSignature = signature
        } catch (_: Exception) {
            try { tmpFile.delete() } catch (_: Exception) {}
        }
    }

    fun load(): RecoverySnapshot? {
        if (!file.exists()) return null
        return try {
            val map = mutableMapOf<String, String>()
            file.forEachLine(Charsets.UTF_8) { line ->
                val eq = line.indexOf('=')
                if (eq > 0) {
                    map[line.substring(0, eq).trim()] = line.substring(eq + 1)
                }
            }
            val mode = map["mode"]?.trim()?.takeIf { it == "PLAY" || it == "ARENA" || it == "ANALYSIS" }
                ?: return null
            val initialFen = map["initialFen"]?.trim().orEmpty()
            if (initialFen.isBlank()) return null
            val uciMoves = map["uciMoves"]?.split(",")?.map { it.trim() }?.filter { it.length >= 4 } ?: emptyList()
            val mainLineUci = map["mainLineUci"]?.split(",")?.map { it.trim() }?.filter { it.length >= 4 } ?: emptyList()
            val currentPly = map["currentPly"]?.toIntOrNull()?.coerceIn(0, uciMoves.size) ?: uciMoves.size
            val branchRaw = map["branchFromPly"]?.toIntOrNull() ?: -1
            RecoverySnapshot(
                mode = mode,
                initialFen = initialFen,
                uciMoves = uciMoves,
                currentPly = currentPly,
                title = map["title"].orEmpty().ifBlank { "Partida recuperada" },
                playerColor = map["playerColor"]?.trim().takeIf { it == "WHITE" || it == "BLACK" } ?: "WHITE",
                flipped = map["flipped"]?.toBooleanStrictOrNull() ?: false,
                mainLineUci = mainLineUci,
                branchFromPly = branchRaw.takeIf { it >= 0 },
                savedAtMs = map["savedAtMs"]?.toLongOrNull() ?: 0L
            )
        } catch (_: Exception) {
            clear()
            null
        }
    }

    fun clear() {
        lastSignature = ""
        try {
            if (file.exists()) file.delete()
            if (tmpFile.exists()) tmpFile.delete()
        } catch (_: Exception) {}
    }
}
