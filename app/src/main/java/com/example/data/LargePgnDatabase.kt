package com.example.data

import android.content.Context
import android.net.Uri
import android.provider.OpenableColumns
import com.example.chess.ChessBoard
import com.example.chess.PgnParser
import org.json.JSONArray
import org.json.JSONObject
import java.io.BufferedInputStream
import java.io.BufferedOutputStream
import java.io.DataOutputStream
import java.io.File
import java.io.FileOutputStream
import java.io.RandomAccessFile
import java.nio.charset.Charset
import java.util.UUID
import kotlin.math.min
import kotlin.random.Random

data class LargePgnDatabaseInfo(
    val id: String,
    val displayName: String,
    val fileName: String,
    val indexFileName: String,
    val fileSizeBytes: Long,
    val gameCount: Int,
    val createdAt: Long
)

data class LargePgnSummary(
    val index: Int,
    val white: String,
    val black: String,
    val event: String,
    val eco: String,
    val result: String,
    val hasFen: Boolean
)

/**
 * High-performance streaming PGN database indexer inspired by PGN Master.
 * Copies large .pgn files (50-200+ MB, 100,000+ games/positions) to app-private storage
 * and builds a compact binary byte-offset index (.idx: 8 bytes per game).
 * Uses RandomAccessFile to read any single game in < 1 ms with minimal RAM.
 */
class LargePgnRepository(private val context: Context) {

    private val baseDir: File by lazy {
        File(context.filesDir, "pgn_dbs").apply { mkdirs() }
    }
    private val catalogFile: File by lazy { File(baseDir, "catalog.json") }

    private val utf8: Charset = Charsets.UTF_8
    private val latin1: Charset = Charsets.ISO_8859_1

    fun listDatabases(): List<LargePgnDatabaseInfo> {
        if (!catalogFile.exists()) return emptyList()
        return try {
            val arr = JSONArray(catalogFile.readText(utf8))
            buildList {
                for (i in 0 until arr.length()) {
                    val o = arr.getJSONObject(i)
                    val pgn = File(baseDir, o.getString("fileName"))
                    val idx = File(baseDir, o.getString("indexFileName"))
                    if (pgn.exists() && idx.exists()) {
                        add(
                            LargePgnDatabaseInfo(
                                id = o.getString("id"),
                                displayName = o.getString("displayName"),
                                fileName = o.getString("fileName"),
                                indexFileName = o.getString("indexFileName"),
                                fileSizeBytes = o.getLong("fileSizeBytes"),
                                gameCount = o.getInt("gameCount"),
                                createdAt = o.getLong("createdAt")
                            )
                        )
                    }
                }
            }.sortedByDescending { it.createdAt }
        } catch (_: Exception) {
            emptyList()
        }
    }

    private fun saveCatalog(list: List<LargePgnDatabaseInfo>) {
        val arr = JSONArray()
        for (db in list) {
            val o = JSONObject()
                .put("id", db.id)
                .put("displayName", db.displayName)
                .put("fileName", db.fileName)
                .put("indexFileName", db.indexFileName)
                .put("fileSizeBytes", db.fileSizeBytes)
                .put("gameCount", db.gameCount)
                .put("createdAt", db.createdAt)
            arr.put(o)
        }
        catalogFile.writeText(arr.toString(), utf8)
    }

    fun resolveDisplayNameAndSize(uri: Uri): Pair<String, Long> {
        var name = "Base PGN"
        var size = -1L
        try {
            context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME, OpenableColumns.SIZE), null, null, null)?.use { c ->
                if (c.moveToFirst()) {
                    val nameIdx = c.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                    if (nameIdx >= 0 && !c.isNull(nameIdx)) name = c.getString(nameIdx)
                    val sizeIdx = c.getColumnIndex(OpenableColumns.SIZE)
                    if (sizeIdx >= 0 && !c.isNull(sizeIdx)) size = c.getLong(sizeIdx)
                }
            }
        } catch (_: Exception) { }
        return name to size
    }

    /**
     * Streams a PGN URI straight into private storage while building the binary byte-offset
     * index in a single pass. Zero full-file String allocation.
     */
    fun importFromUri(
        uri: Uri,
        onProgress: (bytesRead: Long, totalBytes: Long, gamesFound: Int) -> Unit
    ): LargePgnDatabaseInfo {
        val (displayName, reportedSize) = resolveDisplayNameAndSize(uri)
        val id = UUID.randomUUID().toString().take(10)
        val fileName = "$id.pgn"
        val indexFileName = "$id.idx"
        val pgnFile = File(baseDir, fileName)
        val idxFile = File(baseDir, indexFileName)

        var gameCount = 0
        var totalBytesRead = 0L

        try {
            val input = context.contentResolver.openInputStream(uri)
                ?: throw IllegalStateException("No se pudo abrir el archivo PGN.")

            input.use { rawIn ->
                BufferedInputStream(rawIn, 64 * 1024).use { bis ->
                    BufferedOutputStream(FileOutputStream(pgnFile), 64 * 1024).use { pgnOut ->
                        DataOutputStream(BufferedOutputStream(FileOutputStream(idxFile), 32 * 1024)).use { idxOut ->
                            val readBuf = ByteArray(64 * 1024)
                            val lineBuf = ByteArray(512)
                            var lineLen = 0
                            var lineStartOffset = 0L
                            var sawMovetext = false
                            var sawAnyHeader = false
                            var sawResultToken = false
                            var lastProgressBytes = 0L

                            fun processLine() {
                                // Determine first non-whitespace byte (skipping UTF-8 BOM at offset 0)
                                var start = 0
                                if (lineStartOffset == 0L && lineLen >= 3 &&
                                    (lineBuf[0].toInt() and 0xFF) == 0xEF &&
                                    (lineBuf[1].toInt() and 0xFF) == 0xBB &&
                                    (lineBuf[2].toInt() and 0xFF) == 0xBF
                                ) {
                                    start = 3
                                }
                                while (start < lineLen) {
                                    val b = lineBuf[start].toInt() and 0xFF
                                    if (b == ' '.code || b == '\t'.code || b == '\r'.code) start++ else break
                                }
                                var end = lineLen
                                while (end > start) {
                                    val b = lineBuf[end - 1].toInt() and 0xFF
                                    if (b == ' '.code || b == '\t'.code || b == '\r'.code) end-- else break
                                }

                                if (start >= end) {
                                    // Blank line: for headerless PGNs, blank after result ends previous game
                                    if (!sawAnyHeader && sawMovetext && sawResultToken) {
                                        sawMovetext = false
                                        sawResultToken = false
                                    }
                                    return
                                }

                                val first = lineBuf[start].toInt() and 0xFF
                                val last = lineBuf[end - 1].toInt() and 0xFF
                                val isCommentLine = first == '%'.code

                                var isHeader = false
                                if (first == '['.code && (end - start) >= 5) {
                                    // Must look like [TagName "..."]
                                    var hasQuote = false
                                    var hasSpace = false
                                    val scanEnd = min(end, start + 256)
                                    for (k in start + 1 until scanEnd) {
                                        val c = lineBuf[k].toInt() and 0xFF
                                        if (c == ' '.code) hasSpace = true
                                        if (c == '"'.code && hasSpace) {
                                            hasQuote = true
                                            break
                                        }
                                    }
                                    if (hasQuote && (last == ']'.code || lineLen >= lineBuf.size)) {
                                        isHeader = true
                                    }
                                }

                                if (gameCount == 0) {
                                    idxOut.writeLong(lineStartOffset)
                                    gameCount = 1
                                    if (isHeader) {
                                        sawAnyHeader = true
                                    } else if (!isCommentLine) {
                                        sawMovetext = true
                                    }
                                } else if (isHeader && sawMovetext) {
                                    idxOut.writeLong(lineStartOffset)
                                    gameCount++
                                    sawMovetext = false
                                    sawResultToken = false
                                    sawAnyHeader = true
                                } else if (!sawAnyHeader && !sawMovetext && !isCommentLine) {
                                    // Headerless new game after previous blank+result
                                    idxOut.writeLong(lineStartOffset)
                                    gameCount++
                                    sawMovetext = true
                                } else if (isHeader) {
                                    sawAnyHeader = true
                                } else if (!isCommentLine) {
                                    sawMovetext = true
                                    if (!sawAnyHeader && endsWithResult(lineBuf, start, end)) {
                                        sawResultToken = true
                                    }
                                }
                            }

                            while (true) {
                                val n = bis.read(readBuf)
                                if (n <= 0) break
                                pgnOut.write(readBuf, 0, n)

                                for (i in 0 until n) {
                                    val b = readBuf[i]
                                    totalBytesRead++
                                    if (b == '\n'.code.toByte()) {
                                        processLine()
                                        lineStartOffset = totalBytesRead
                                        lineLen = 0
                                    } else if (lineLen < lineBuf.size) {
                                        lineBuf[lineLen++] = b
                                    }
                                }

                                if (totalBytesRead - lastProgressBytes >= 1024 * 1024L) {
                                    lastProgressBytes = totalBytesRead
                                    onProgress(totalBytesRead, reportedSize, gameCount)
                                }
                            }

                            if (lineLen > 0) {
                                processLine()
                            }
                        }
                    }
                }
            }

            if (gameCount <= 0) {
                pgnFile.delete()
                idxFile.delete()
                throw IllegalStateException("No se encontraron partidas en el archivo PGN.")
            }

            val info = LargePgnDatabaseInfo(
                id = id,
                displayName = displayName,
                fileName = fileName,
                indexFileName = indexFileName,
                fileSizeBytes = totalBytesRead,
                gameCount = gameCount,
                createdAt = System.currentTimeMillis()
            )
            saveCatalog(listOf(info) + listDatabases())
            onProgress(totalBytesRead, totalBytesRead, gameCount)
            return info
        } catch (e: Exception) {
            pgnFile.delete()
            idxFile.delete()
            throw e
        }
    }

    private fun endsWithResult(buf: ByteArray, start: Int, end: Int): Boolean {
        val len = end - start
        if (len >= 1 && buf[end - 1].toInt() == '*'.code) return true
        if (len >= 3) {
            val a = buf[end - 3].toInt()
            val b = buf[end - 2].toInt()
            val c = buf[end - 1].toInt()
            if ((a == '1'.code && b == '-'.code && c == '0'.code) ||
                (a == '0'.code && b == '-'.code && c == '1'.code)
            ) return true
        }
        if (len >= 7) {
            val s = String(buf, end - 7, 7, latin1)
            if (s == "1/2-1/2") return true
        }
        return false
    }

    fun deleteDatabase(id: String) {
        val current = listDatabases()
        val target = current.firstOrNull { it.id == id }
        if (target != null) {
            File(baseDir, target.fileName).delete()
            File(baseDir, target.indexFileName).delete()
            saveCatalog(current.filterNot { it.id == id })
        }
    }

    fun readGameRaw(db: LargePgnDatabaseInfo, index: Int): String? {
        if (index !in 0 until db.gameCount) return null
        val pgnFile = File(baseDir, db.fileName)
        val idxFile = File(baseDir, db.indexFileName)
        if (!pgnFile.exists() || !idxFile.exists()) return null

        return try {
            val (startOffset, endOffset) = RandomAccessFile(idxFile, "r").use { idxRaf ->
                idxRaf.seek(index.toLong() * 8L)
                val start = idxRaf.readLong()
                val end = if (index + 1 < db.gameCount) idxRaf.readLong() else pgnFile.length()
                start to end
            }
            val rawLen = (endOffset - startOffset).coerceIn(0L, MAX_SINGLE_GAME_BYTES).toInt()
            if (rawLen <= 0) return null
            val bytes = ByteArray(rawLen)
            RandomAccessFile(pgnFile, "r").use { raf ->
                raf.seek(startOffset)
                raf.readFully(bytes)
            }
            decodeSmart(bytes).trimStart('\uFEFF').trim()
        } catch (_: Exception) {
            null
        }
    }

    fun readGameSummary(db: LargePgnDatabaseInfo, index: Int): LargePgnSummary? {
        if (index !in 0 until db.gameCount) return null
        val pgnFile = File(baseDir, db.fileName)
        val idxFile = File(baseDir, db.indexFileName)
        if (!pgnFile.exists() || !idxFile.exists()) return null

        return try {
            val (startOffset, endOffset) = RandomAccessFile(idxFile, "r").use { idxRaf ->
                idxRaf.seek(index.toLong() * 8L)
                val start = idxRaf.readLong()
                val end = if (index + 1 < db.gameCount) idxRaf.readLong() else pgnFile.length()
                start to end
            }
            // Headers fit almost always in the first 1.5 KB
            val sliceLen = (endOffset - startOffset).coerceIn(0L, 1536L).toInt()
            if (sliceLen <= 0) return null
            val bytes = ByteArray(sliceLen)
            RandomAccessFile(pgnFile, "r").use { raf ->
                raf.seek(startOffset)
                raf.readFully(bytes)
            }
            val headers = PgnParser.extractHeadersOnly(decodeSmart(bytes))
            LargePgnSummary(
                index = index,
                white = headers["White"] ?: "Claras",
                black = headers["Black"] ?: "Rojas",
                event = headers["Event"] ?: "Partida #${index + 1}",
                eco = headers["ECO"] ?: "",
                result = headers["Result"] ?: "*",
                hasFen = headers.containsKey("FEN")
            )
        } catch (_: Exception) {
            null
        }
    }

    fun readSummariesPage(db: LargePgnDatabaseInfo, startIndex: Int, count: Int): List<LargePgnSummary> {
        val safeStart = startIndex.coerceIn(0, (db.gameCount - 1).coerceAtLeast(0))
        val safeEnd = (safeStart + count).coerceAtMost(db.gameCount)
        if (safeStart >= safeEnd) return emptyList()

        val pgnFile = File(baseDir, db.fileName)
        val idxFile = File(baseDir, db.indexFileName)
        if (!pgnFile.exists() || !idxFile.exists()) return emptyList()

        val results = mutableListOf<LargePgnSummary>()
        try {
            val fileLen = pgnFile.length()
            RandomAccessFile(idxFile, "r").use { idxRaf ->
                RandomAccessFile(pgnFile, "r").use { pgnRaf ->
                    val offsetsCount = safeEnd - safeStart
                    val offsets = LongArray(offsetsCount + 1)
                    idxRaf.seek(safeStart.toLong() * 8L)
                    for (i in 0 until offsetsCount) {
                        offsets[i] = idxRaf.readLong()
                    }
                    offsets[offsetsCount] = if (safeEnd < db.gameCount) idxRaf.readLong() else fileLen

                    val headerBuf = ByteArray(1536)
                    for (i in 0 until offsetsCount) {
                        val start = offsets[i]
                        val len = (offsets[i + 1] - start).coerceIn(0L, headerBuf.size.toLong()).toInt()
                        if (len <= 0) continue
                        pgnRaf.seek(start)
                        pgnRaf.readFully(headerBuf, 0, len)
                        val headers = PgnParser.extractHeadersOnly(decodeSmart(headerBuf, len))
                        val gameIdx = safeStart + i
                        results.add(
                            LargePgnSummary(
                                index = gameIdx,
                                white = headers["White"] ?: "Claras",
                                black = headers["Black"] ?: "Rojas",
                                event = headers["Event"] ?: "Partida #${gameIdx + 1}",
                                eco = headers["ECO"] ?: "",
                                result = headers["Result"] ?: "*",
                                hasFen = headers.containsKey("FEN")
                            )
                        )
                    }
                }
            }
        } catch (_: Exception) { }
        return results
    }

    fun searchGames(
        db: LargePgnDatabaseInfo,
        query: String,
        materialFilter: PieceMaterialFilter = PieceMaterialFilter.EMPTY,
        limit: Int = 50
    ): List<LargePgnSummary> {
        val needle = query.trim().lowercase()
        val hasText = needle.isNotEmpty()
        val hasMaterial = materialFilter.isActive
        if (!hasText && !hasMaterial) return readSummariesPage(db, 0, limit)
        val pgnFile = File(baseDir, db.fileName)
        val idxFile = File(baseDir, db.indexFileName)
        if (!pgnFile.exists() || !idxFile.exists()) return emptyList()

        val matches = mutableListOf<LargePgnSummary>()
        var fullReplays = 0
        try {
            val fileLen = pgnFile.length()
            RandomAccessFile(idxFile, "r").use { idxRaf ->
                RandomAccessFile(pgnFile, "r").use { pgnRaf ->
                    val headerBuf = ByteArray(1536)
                    val total = db.gameCount
                    var nextOffset = if (total > 0) idxRaf.readLong() else fileLen
                    for (i in 0 until total) {
                        val start = nextOffset
                        nextOffset = if (i + 1 < total) idxRaf.readLong() else fileLen
                        val fullLen = (nextOffset - start).coerceIn(0L, MAX_SINGLE_GAME_BYTES).toInt()
                        if (fullLen <= 0) continue
                        val hdrLen = min(fullLen, headerBuf.size)
                        pgnRaf.seek(start)
                        pgnRaf.readFully(headerBuf, 0, hdrLen)
                        val snippet = String(headerBuf, 0, hdrLen, latin1)

                        if (hasText && !snippet.lowercase().contains(needle)) continue

                        if (hasMaterial) {
                            val fenInHeader = extractFenFromSnippet(snippet)
                            val ok = if (fenInHeader != null) {
                                materialFilter.matches(PieceMaterialFilter.countFromFen(fenInHeader))
                            } else {
                                if (fullReplays >= MAX_FULL_REPLAYS_SEARCH) continue
                                fullReplays++
                                val gameBytes = ByteArray(fullLen)
                                pgnRaf.seek(start)
                                pgnRaf.readFully(gameBytes)
                                matchesByFinalPosition(decodeSmart(gameBytes), materialFilter)
                            }
                            if (!ok) continue
                        }

                        val headers = PgnParser.extractHeadersOnly(decodeSmart(headerBuf, hdrLen))
                        matches.add(
                            LargePgnSummary(
                                index = i,
                                white = headers["White"] ?: "Claras",
                                black = headers["Black"] ?: "Rojas",
                                event = headers["Event"] ?: "Partida #${i + 1}",
                                eco = headers["ECO"] ?: "",
                                result = headers["Result"] ?: "*",
                                hasFen = headers.containsKey("FEN")
                            )
                        )
                        if (matches.size >= limit) break
                    }
                }
            }
        } catch (_: Exception) { }
        return matches
    }

    /**
     * Picks a random game index matching [materialFilter] by starting from a random offset
     * and scanning circularly. Near-instant on 100k+ FEN-tagged databases.
     */
    fun findRandomMatchingIndex(
        db: LargePgnDatabaseInfo,
        materialFilter: PieceMaterialFilter,
        avoidIndex: Int? = null
    ): Int? {
        if (db.gameCount <= 0) return null
        if (!materialFilter.isActive) {
            var idx = Random.nextInt(db.gameCount)
            if (db.gameCount > 1 && idx == avoidIndex) {
                idx = (idx + 1 + Random.nextInt(db.gameCount - 1)) % db.gameCount
            }
            return idx
        }

        val pgnFile = File(baseDir, db.fileName)
        val idxFile = File(baseDir, db.indexFileName)
        if (!pgnFile.exists() || !idxFile.exists()) return null

        val total = db.gameCount
        val startOffsetIdx = Random.nextInt(total)
        var fullReplays = 0
        try {
            val fileLen = pgnFile.length()
            RandomAccessFile(idxFile, "r").use { idxRaf ->
                RandomAccessFile(pgnFile, "r").use { pgnRaf ->
                    val headerBuf = ByteArray(1536)
                    for (step in 0 until total) {
                        val i = (startOffsetIdx + step) % total
                        if (total > 1 && i == avoidIndex && step == 0) continue
                        idxRaf.seek(i.toLong() * 8L)
                        val start = idxRaf.readLong()
                        val end = if (i + 1 < total) idxRaf.readLong() else fileLen
                        val fullLen = (end - start).coerceIn(0L, MAX_SINGLE_GAME_BYTES).toInt()
                        if (fullLen <= 0) continue
                        val hdrLen = min(fullLen, headerBuf.size)
                        pgnRaf.seek(start)
                        pgnRaf.readFully(headerBuf, 0, hdrLen)
                        val snippet = String(headerBuf, 0, hdrLen, latin1)
                        val fenInHeader = extractFenFromSnippet(snippet)
                        val matched = if (fenInHeader != null) {
                            materialFilter.matches(PieceMaterialFilter.countFromFen(fenInHeader))
                        } else {
                            if (fullReplays >= MAX_FULL_REPLAYS_RANDOM) {
                                return null
                            }
                            fullReplays++
                            val gameBytes = ByteArray(fullLen)
                            pgnRaf.seek(start)
                            pgnRaf.readFully(gameBytes)
                            matchesByFinalPosition(decodeSmart(gameBytes), materialFilter)
                        }
                        if (matched) return i
                    }
                }
            }
        } catch (_: Exception) { }
        return null
    }

    private fun extractFenFromSnippet(snippet: String): String? {
        val marker = "[FEN \""
        val idx = snippet.indexOf(marker)
        if (idx < 0) return null
        val start = idx + marker.length
        val end = snippet.indexOf('"', start)
        if (end <= start) return null
        return snippet.substring(start, end)
    }

    private fun matchesByFinalPosition(rawGame: String, filter: PieceMaterialFilter): Boolean {
        val parsed = PgnParser.parseSingle(rawGame) ?: return false
        val board = ChessBoard()
        if (!board.loadFen(parsed.initialFen)) board.reset()
        for (uci in parsed.uciMoves) {
            val mv = board.moveFromUci(uci) ?: break
            board.makeMove(mv)
        }
        return filter.matches(PieceMaterialFilter.countFromFen(board.toFen()))
    }

    private fun decodeSmart(bytes: ByteArray, length: Int = bytes.size): String {
        val str = String(bytes, 0, length, utf8)
        // If replacement character appears (older chess databases often use Windows-1252/Latin-1), fallback
        return if (str.contains('\uFFFD')) String(bytes, 0, length, latin1) else str
    }

    companion object {
        private const val MAX_SINGLE_GAME_BYTES = 256L * 1024L
        private const val MAX_FULL_REPLAYS_SEARCH = 2500
        private const val MAX_FULL_REPLAYS_RANDOM = 600

        fun formatFileSize(bytes: Long): String = when {
            bytes >= 1024L * 1024L -> "%.1f MB".format(bytes / (1024.0 * 1024.0))
            bytes >= 1024L -> "%.0f KB".format(bytes / 1024.0)
            else -> "$bytes B"
        }
    }
}
