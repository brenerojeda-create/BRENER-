package com.example.data

import com.example.chess.ParsedPgnGame
import com.example.engine.EngineKind
import com.example.engine.EngineProfile
import com.example.engine.EngineStatus
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

class ChessRepository(
    private val db: AppDatabase
) {
    private val engineDao = db.engineDao()
    private val pgnDao = db.pgnDao()
    private val matchDao = db.matchRecordDao()

    val enginesFlow: Flow<List<EngineProfile>> = engineDao.observeAll().map { list ->
        list.map { it.toProfile() }
    }

    val pgnGamesFlow: Flow<List<SavedPgnEntity>> = pgnDao.observeAll()
    val matchRecordsFlow: Flow<List<MatchRecordEntity>> = matchDao.observeRecent()

    suspend fun ensureSeedData() {
        if (engineDao.count() == 0) {
            engineDao.upsert(defaultProEngine().toEntity())
            engineDao.upsert(defaultTacticalEngine().toEntity())
        }
        if (pgnDao.count() == 0) {
            seedClassicGames().forEach { pgnDao.insert(it) }
        }
    }

    suspend fun saveEngine(profile: EngineProfile) {
        engineDao.upsert(profile.toEntity())
    }

    suspend fun deleteEngine(id: String) {
        if (id == BUILTIN_PRO_ID || id == BUILTIN_TACTICAL_ID) return
        engineDao.deleteById(id)
    }

    suspend fun savePgnGame(parsed: ParsedPgnGame): Long {
        return pgnDao.insert(
            SavedPgnEntity(
                event = parsed.event,
                white = parsed.white,
                black = parsed.black,
                date = parsed.date,
                result = parsed.result,
                eco = parsed.eco,
                initialFen = parsed.initialFen,
                movesCount = parsed.sanMoves.size,
                rawPgn = parsed.rawPgn
            )
        )
    }

    suspend fun deletePgnGame(id: Long) {
        pgnDao.deleteById(id)
    }

    suspend fun recordMatch(
        whiteName: String,
        blackName: String,
        result: String,
        movesCount: Int,
        moveTimeSec: Int,
        rawPgn: String
    ) {
        matchDao.insert(
            MatchRecordEntity(
                engineWhiteName = whiteName,
                engineBlackName = blackName,
                result = result,
                movesCount = movesCount,
                moveTimeSec = moveTimeSec,
                rawPgn = rawPgn
            )
        )
    }

    suspend fun clearMatches() {
        matchDao.clearAll()
    }

    suspend fun getAllPgnGames(): List<SavedPgnEntity> = pgnDao.getAll()

    suspend fun getAllMatchRecords(): List<MatchRecordEntity> = matchDao.getAll()

    private fun SavedEngineEntity.toProfile(): EngineProfile {
        val kindEnum = runCatching { EngineKind.valueOf(kind) }.getOrDefault(EngineKind.BUILT_IN_PRO)
        val statusEnum = runCatching { EngineStatus.valueOf(status) }.getOrDefault(EngineStatus.READY)
        val options = parseOptions(customOptionsSerialized)
        return EngineProfile(
            id = id,
            name = name,
            author = author,
            kind = kindEnum,
            binaryPath = binaryPath,
            packageName = packageName,
            abi = abi,
            hashMb = hashMb,
            threads = threads,
            ponder = ponder,
            multiPv = multiPv,
            skillLevel = skillLevel,
            contempt = contempt,
            moveOverheadMs = moveOverheadMs,
            customOptions = options,
            status = statusEnum,
            diagnosticNote = diagnosticNote
        )
    }

    private fun EngineProfile.toEntity(): SavedEngineEntity =
        SavedEngineEntity(
            id = id,
            name = name,
            author = author,
            kind = kind.name,
            binaryPath = binaryPath,
            packageName = packageName,
            abi = abi,
            hashMb = hashMb,
            threads = threads,
            ponder = ponder,
            multiPv = multiPv,
            skillLevel = skillLevel,
            contempt = contempt,
            moveOverheadMs = moveOverheadMs,
            customOptionsSerialized = serializeOptions(customOptions),
            status = status.name,
            diagnosticNote = diagnosticNote
        )

    private fun serializeOptions(map: Map<String, String>): String =
        map.entries.joinToString("\n") { "${it.key}=${it.value}" }

    private fun parseOptions(raw: String): Map<String, String> {
        if (raw.isBlank()) return emptyMap()
        val map = LinkedHashMap<String, String>()
        raw.split("\n").forEach { line ->
            val idx = line.indexOf('=')
            if (idx > 0) {
                map[line.substring(0, idx).trim()] = line.substring(idx + 1).trim()
            }
        }
        return map
    }

    companion object {
        const val BUILTIN_PRO_ID = "builtin_pro"
        const val BUILTIN_TACTICAL_ID = "builtin_tactical"

        fun defaultProEngine() = EngineProfile(
            id = BUILTIN_PRO_ID,
            name = "NeonCore Pro UCI",
            author = "Motor Kotlin PVS",
            kind = EngineKind.BUILT_IN_PRO,
            abi = "JVM / ARM64",
            hashMb = 128,
            threads = 2,
            ponder = false,
            multiPv = 2,
            skillLevel = 20,
            contempt = 0,
            moveOverheadMs = 15,
            status = EngineStatus.READY,
            diagnosticNote = "Motor integrado equilibrado (Alfa-Beta + PVS + Tabla de Transposición)."
        )

        fun defaultTacticalEngine() = EngineProfile(
            id = BUILTIN_TACTICAL_ID,
            name = "NeonCore Táctico UCI",
            author = "Motor Kotlin Agresivo",
            kind = EngineKind.BUILT_IN_TACTICAL,
            abi = "JVM / ARM64",
            hashMb = 128,
            threads = 2,
            ponder = false,
            multiPv = 1,
            skillLevel = 20,
            contempt = 15,
            moveOverheadMs = 15,
            status = EngineStatus.READY,
            diagnosticNote = "Perfil táctico centrado en movilidad, pareja de alfiles y presión central."
        )

        private fun seedClassicGames(): List<SavedPgnEntity> = listOf(
            SavedPgnEntity(
                event = "La Partida de la Ópera (París)",
                white = "Paul Morphy",
                black = "Duque de Brunswick / Conde Isouard",
                date = "1858.11.02",
                result = "1-0",
                eco = "C41",
                initialFen = "rnbqkbnr/pppppppp/8/8/8/8/PPPPPPPP/RNBQKBNR w KQkq - 0 1",
                movesCount = 33,
                rawPgn = """
                    [Event "La Partida de la Ópera"]
                    [Site "París"]
                    [Date "1858.11.02"]
                    [White "Paul Morphy"]
                    [Black "Brunswick & Isouard"]
                    [Result "1-0"]
                    [ECO "C41"]

                    1. e4 e5 2. Nf3 d6 3. d4 Bg4 4. dxe5 Bxf3 5. Qxf3 dxe5 6. Bc4 Nf6 7. Qb3 Qe7
                    8. Nc3 c6 9. Bg5 b5 10. Nxb5 cxb5 11. Bxb5+ Nbd7 12. O-O-O Rd8
                    13. Rxd7 Rxd7 14. Rd1 Qe6 15. Bxd7+ Nxd7 16. Qb8+ Nxb8 17. Rd8# 1-0
                """.trimIndent()
            ),
            SavedPgnEntity(
                event = "La Inmortal (Londres)",
                white = "Adolf Anderssen",
                black = "Lionel Kieseritzky",
                date = "1851.06.21",
                result = "1-0",
                eco = "C33",
                initialFen = "rnbqkbnr/pppppppp/8/8/8/8/PPPPPPPP/RNBQKBNR w KQkq - 0 1",
                movesCount = 45,
                rawPgn = """
                    [Event "La Inmortal"]
                    [Site "Londres"]
                    [Date "1851.06.21"]
                    [White "Adolf Anderssen"]
                    [Black "Lionel Kieseritzky"]
                    [Result "1-0"]
                    [ECO "C33"]

                    1. e4 e5 2. f4 exf4 3. Bc4 Qh4+ 4. Kf1 b5 5. Bxb5 Nf6 6. Nf3 Qh6 7. d3 Nh5
                    8. Nh4 Qg5 9. Nf5 c6 10. g4 Nf6 11. Rg1 cxb5 12. h4 Qg6 13. h5 Qg5 14. Qf3 Ng8
                    15. Bxf4 Qf6 16. Nc3 Bc5 17. Nd5 Qxb2 18. Bd6 Bxg1 19. e5 Qxa1+ 20. Ke2 Na6
                    21. Nxg7+ Kd8 22. Qf6+ Nxf6 23. Be7# 1-0
                """.trimIndent()
            )
        )
    }
}
