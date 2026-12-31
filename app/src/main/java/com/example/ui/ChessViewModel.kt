package com.example.ui

import android.app.Application
import android.net.Uri
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.NeonChessApp
import com.example.audio.AmbientTrack
import com.example.audio.VoiceEventContext
import com.example.audio.VoiceTeamFilter
import com.example.chess.BoardSnapshot
import com.example.chess.CaptureGhost
import com.example.chess.ChessBoard
import com.example.chess.ChessMove
import com.example.chess.GameStatus
import com.example.chess.MoveClassification
import com.example.chess.MoveRecord
import com.example.chess.ParsedPgnGame
import com.example.chess.PgnMoveNode
import com.example.chess.PgnParser
import com.example.chess.PgnTreeUtils
import com.example.chess.PieceColor
import com.example.chess.PieceType
import com.example.chess.squareIndex
import com.example.data.ActiveSessionRecovery
import com.example.data.AnalysisTargetSide
import com.example.data.LargePgnDatabaseInfo
import com.example.data.LargePgnRepository
import com.example.data.LargePgnSummary
import com.example.data.MatchRecordEntity
import com.example.data.PieceMaterialFilter
import com.example.data.RecoverySnapshot
import com.example.data.SavedPgnEntity
import com.example.data.UserSettings
import kotlin.math.abs
import kotlin.random.Random
import com.example.engine.BuiltinChessEngine
import com.example.engine.ChessEngineSession
import com.example.engine.ConsoleDirection
import com.example.engine.EngineInfoLine
import com.example.engine.EngineInstaller
import com.example.engine.EngineProfile
import com.example.engine.EngineStatus
import com.example.engine.ExternalUciEngine
import com.example.engine.UciConsoleEntry
import com.example.engine.UciOptionDef
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.concurrent.atomic.AtomicLong

enum class AppTab { PLAY, ARENA, ANALYSIS, ENGINES, PGN }

data class PendingPromotion(
    val from: Int,
    val to: Int,
    val color: PieceColor
)

data class GameSessionState(
    val initialFen: String = ChessBoard.STARTING_FEN,
    val snapshot: BoardSnapshot = ChessBoard().snapshot(),
    val moves: List<MoveRecord> = emptyList(),
    val currentPly: Int = 0,
    val selectedSquare: Int? = null,
    val legalMovesForSelected: List<ChessMove> = emptyList(),
    val flipped: Boolean = false,
    val pendingPromotion: PendingPromotion? = null,
    val title: String = "Partida libre",
    val lastCaptureGhost: CaptureGhost? = null
)

data class PlayModeUiState(
    val game: GameSessionState = GameSessionState(),
    val playerColor: PieceColor = PieceColor.WHITE,
    val isEngineThinking: Boolean = false,
    val engineInfo: EngineInfoLine? = null,
    val hintArrowUci: String? = null,
    val resignResult: String? = null,
    val playerRemainingSec: Int = 20,
    val timeoutResult: String? = null,
    val lastMoveByEngine: Boolean = false
)

data class ArenaModeUiState(
    val game: GameSessionState = GameSessionState(),
    val isRunning: Boolean = false,
    val isPaused: Boolean = false,
    val thinkingColor: PieceColor? = null,
    val whiteInfo: EngineInfoLine? = null,
    val blackInfo: EngineInfoLine? = null,
    val whiteEngineWins: Int = 0,
    val blackEngineWins: Int = 0,
    val draws: Int = 0,
    val startFromLoadedFen: Boolean = false,
    val statusBanner: String = "Listo para iniciar duelo UCI"
)

data class AnalysisModeUiState(
    val game: GameSessionState = GameSessionState(),
    val isAnalyzing: Boolean = false,
    val isFullGameSweep: Boolean = false,
    val sweepProgress: Float = 0f,
    val infiniteMode: Boolean = false,
    val lines: List<EngineInfoLine> = emptyList(),
    val selectedEngineSlot: Int = 1,
    val mainLineMoves: List<MoveRecord> = emptyList(),
    val branchFromPly: Int? = null,
    val moveTree: List<PgnMoveNode> = emptyList(),
    val currentNodeId: String? = null,
    val rootComment: String = "",
    val rootEvalCpWhite: Int? = null,
    val rootMateWhite: Int? = null,
    val rootDepth: Int? = null,
    val isAutoplaying: Boolean = false,
    val autoplayBanner: String? = null,
    val autoplayArrow: Pair<Int, Int>? = null,
    val autoplayIsVariation: Boolean = false,
    val whitePlayerName: String = "Blancas",
    val blackPlayerName: String = "Rojas",
    val pgnResult: String = "*"
)

class ChessViewModel(application: Application) : AndroidViewModel(application) {
    private val app = application as NeonChessApp
    private val repository = app.repository
    private val preferences = app.preferences
    private val sound = app.soundManager
    private val voiceEngine = app.pieceVoiceEngine
    private val largePgnRepo = LargePgnRepository(application)
    private val recovery = ActiveSessionRecovery(application)
    private val captureGhostSeq = AtomicLong(1L)
    private var autosaveJob: Job? = null

    private val _largeDatabases = MutableStateFlow<List<LargePgnDatabaseInfo>>(emptyList())
    val largeDatabases: StateFlow<List<LargePgnDatabaseInfo>> = _largeDatabases.asStateFlow()

    private val _activeLargeDb = MutableStateFlow<LargePgnDatabaseInfo?>(null)
    val activeLargeDb: StateFlow<LargePgnDatabaseInfo?> = _activeLargeDb.asStateFlow()

    private val _activeLargeDbGameIndex = MutableStateFlow<Int?>(null)
    val activeLargeDbGameIndex: StateFlow<Int?> = _activeLargeDbGameIndex.asStateFlow()

    private val _activeLargeDbPage = MutableStateFlow<List<LargePgnSummary>>(emptyList())
    val activeLargeDbPage: StateFlow<List<LargePgnSummary>> = _activeLargeDbPage.asStateFlow()

    private val _activeLargeDbPageOffset = MutableStateFlow(0)
    val activeLargeDbPageOffset: StateFlow<Int> = _activeLargeDbPageOffset.asStateFlow()

    private val _isIndexingPgn = MutableStateFlow(false)
    val isIndexingPgn: StateFlow<Boolean> = _isIndexingPgn.asStateFlow()

    private val _pgnIndexProgress = MutableStateFlow<String?>(null)
    val pgnIndexProgress: StateFlow<String?> = _pgnIndexProgress.asStateFlow()

    private val _pgnIndexFraction = MutableStateFlow(0f)
    val pgnIndexFraction: StateFlow<Float> = _pgnIndexFraction.asStateFlow()

    private val _pgnSearchQuery = MutableStateFlow("")
    val pgnSearchQuery: StateFlow<String> = _pgnSearchQuery.asStateFlow()

    private val _pieceFilter = MutableStateFlow(PieceMaterialFilter.EMPTY)
    val pieceFilter: StateFlow<PieceMaterialFilter> = _pieceFilter.asStateFlow()

    private val _isSearchingLargePgn = MutableStateFlow(false)
    val isSearchingLargePgn: StateFlow<Boolean> = _isSearchingLargePgn.asStateFlow()

    private var pgnSearchJob: Job? = null

    private val consoleSeq = AtomicLong(1L)
    private val _consoleLogs = MutableStateFlow<List<UciConsoleEntry>>(emptyList())
    val consoleLogs: StateFlow<List<UciConsoleEntry>> = _consoleLogs.asStateFlow()

    private val _activeTab = MutableStateFlow(AppTab.PLAY)
    val activeTab: StateFlow<AppTab> = _activeTab.asStateFlow()

    private val _bannerMessage = MutableStateFlow<String?>(null)
    val bannerMessage: StateFlow<String?> = _bannerMessage.asStateFlow()

    private val _isInstallingEngine = MutableStateFlow(false)
    val isInstallingEngine: StateFlow<Boolean> = _isInstallingEngine.asStateFlow()

    val settings: StateFlow<UserSettings> = preferences.settingsFlow.stateIn(
        scope = viewModelScope,
        started = SharingStarted.Eagerly,
        initialValue = UserSettings()
    )

    val engines: StateFlow<List<EngineProfile>> = repository.enginesFlow.stateIn(
        scope = viewModelScope,
        started = SharingStarted.Eagerly,
        initialValue = emptyList()
    )

    val pgnGames: StateFlow<List<SavedPgnEntity>> = repository.pgnGamesFlow.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000),
        initialValue = emptyList()
    )

    val matchRecords: StateFlow<List<MatchRecordEntity>> = repository.matchRecordsFlow.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000),
        initialValue = emptyList()
    )

    private val _playState = MutableStateFlow(PlayModeUiState())
    val playState: StateFlow<PlayModeUiState> = _playState.asStateFlow()

    private val _arenaState = MutableStateFlow(ArenaModeUiState())
    val arenaState: StateFlow<ArenaModeUiState> = _arenaState.asStateFlow()

    private val _analysisState = MutableStateFlow(AnalysisModeUiState())
    val analysisState: StateFlow<AnalysisModeUiState> = _analysisState.asStateFlow()

    private val sessionCache = mutableMapOf<String, ChessEngineSession>()
    private val _engineOptionDefs = MutableStateFlow<Map<String, List<UciOptionDef>>>(emptyMap())
    val engineOptionDefs: StateFlow<Map<String, List<UciOptionDef>>> = _engineOptionDefs.asStateFlow()
    private val _isProbingOptions = MutableStateFlow(false)
    val isProbingOptions: StateFlow<Boolean> = _isProbingOptions.asStateFlow()
    private var playEngineJob: Job? = null
    private var playHintJob: Job? = null
    private var playerTimerJob: Job? = null
    private var arenaJob: Job? = null
    private var analysisJob: Job? = null
    private var sweepJob: Job? = null
    private var autoplayJob: Job? = null

    val currentAmbientTrack: StateFlow<AmbientTrack> = sound.currentTrack

    init {
        restoreActiveSessionIfAny()
        startAutosaveLoop()
        viewModelScope.launch {
            val dbs = withContext(Dispatchers.IO) { largePgnRepo.listDatabases() }
            _largeDatabases.value = dbs
            dbs.firstOrNull()?.let { first ->
                _activeLargeDb.value = first
                _activeLargeDbPage.value = withContext(Dispatchers.IO) {
                    largePgnRepo.readSummariesPage(first, 0, LARGE_PGN_PAGE_SIZE)
                }
            }
        }
        viewModelScope.launch {
            repository.ensureSeedData()
            // Initialize audio settings flow sync
            preferences.settingsFlow.collect { s ->
                val prevPlayerLimit = soundLastPlayerTimeSec
                soundLastPlayerTimeSec = s.playerMoveTimeSec
                sound.soundEnabled = s.soundEnabled
                sound.ambientEnabled = s.ambientSoundEnabled
                sound.audioVolume = s.audioVolume
                sound.hapticsEnabled = s.hapticsEnabled
                voiceEngine.enabled = s.pieceVoicesEnabled
                voiceEngine.volume = s.audioVolume
                sound.updateAmbientState()
                if (prevPlayerLimit != s.playerMoveTimeSec &&
                    _playState.value.game.moves.isEmpty() &&
                    !_playState.value.isEngineThinking &&
                    _playState.value.resignResult == null &&
                    _playState.value.timeoutResult == null
                ) {
                    _playState.update { it.copy(playerRemainingSec = s.playerMoveTimeSec) }
                }
            }
        }
    }

    private var soundLastPlayerTimeSec: Int = -1

    fun selectTab(tab: AppTab) {
        val prev = _activeTab.value
        _activeTab.value = tab
        if (prev == AppTab.PLAY && tab != AppTab.PLAY) {
            cancelPlayerTimer()
        } else if (prev != AppTab.PLAY && tab == AppTab.PLAY) {
            maybeResumePlayerTimer()
        }
        if (prev == AppTab.ANALYSIS && tab != AppTab.ANALYSIS) {
            stopAutoplay()
        }
        voiceEngine.stop()
    }

    fun clearBanner() {
        _bannerMessage.value = null
    }

    fun primaryEngine(): EngineProfile? {
        val list = engines.value
        return list.firstOrNull { it.id == settings.value.primaryEngineId } ?: list.firstOrNull()
    }

    fun secondaryEngine(): EngineProfile? {
        val list = engines.value
        return list.firstOrNull { it.id == settings.value.secondaryEngineId }
            ?: list.getOrNull(1)
            ?: list.firstOrNull()
    }

    private suspend fun getOrCreateSession(profile: EngineProfile): ChessEngineSession {
        val existing = sessionCache[profile.id]
        if (existing != null && existing.profile.binaryPath == profile.binaryPath) {
            if (existing.profile != profile) {
                existing.applyOptions(profile) { dir, msg -> logConsole(profile.name, dir, msg) }
            }
            return existing
        }
        existing?.shutdown()
        val session = if (profile.isBuiltIn) {
            BuiltinChessEngine(profile)
        } else {
            ExternalUciEngine(profile)
        }
        val ok = session.initialize { dir, msg -> logConsole(profile.name, dir, msg) }
        if (ok && session is ExternalUciEngine && session.discoveredOptionDefs.isNotEmpty()) {
            _engineOptionDefs.update { it + (profile.id to session.discoveredOptionDefs.toList()) }
        }
        if (!ok && !profile.isBuiltIn) {
            val fallback = profile.copy(status = EngineStatus.ERROR)
            repository.saveEngine(fallback)
            _bannerMessage.value = "Motor '${profile.name}' no respondió UCI; verifica permisos o usa el motor integrado."
        }
        sessionCache[profile.id] = session
        return session
    }

    private fun logConsole(engineName: String, direction: ConsoleDirection, text: String) {
        val entry = UciConsoleEntry(
            id = consoleSeq.getAndIncrement(),
            engineName = engineName,
            direction = direction,
            text = text
        )
        _consoleLogs.update { current ->
            val next = current + entry
            if (next.size > 220) next.takeLast(220) else next
        }
    }

    fun clearConsole() {
        _consoleLogs.value = emptyList()
    }

    // region Settings & Preferences
    fun setBoardTheme(id: String) = viewModelScope.launch { preferences.setBoardTheme(id) }
    fun setNeonIntensity(v: Float) = viewModelScope.launch { preferences.setNeonIntensity(v) }
    fun setShowCracks(v: Boolean) = viewModelScope.launch { preferences.setShowCracks(v) }
    fun setShowCoordinates(v: Boolean) = viewModelScope.launch { preferences.setShowCoordinates(v) }
    fun setShowLegalDots(v: Boolean) = viewModelScope.launch { preferences.setShowLegalDots(v) }
    fun setSoundEnabled(v: Boolean) = viewModelScope.launch { preferences.setSoundEnabled(v) }
    fun setAmbientSoundEnabled(v: Boolean) = viewModelScope.launch { preferences.setAmbientSoundEnabled(v) }
    fun setAudioVolume(v: Float) {
        sound.audioVolume = v.coerceIn(0.1f, 1.0f)
        viewModelScope.launch { preferences.setAudioVolume(v) }
    }
    fun skipAmbientTrack() { sound.skipToRandomTrack() }
    fun setHapticsEnabled(v: Boolean) = viewModelScope.launch { preferences.setHapticsEnabled(v) }
    fun setAppInForeground(active: Boolean) {
        sound.setForeground(active)
        if (!active) {
            cancelPlayerTimer()
            saveActiveSessionNow(force = true)
        } else if (_activeTab.value == AppTab.PLAY) {
            maybeResumePlayerTimer()
        }
    }
    fun setPlayMoveTimeSec(sec: Int) = viewModelScope.launch { preferences.setPlayMoveTimeSec(sec) }
    fun setPlayerMoveTimeSec(sec: Int) {
        viewModelScope.launch { preferences.setPlayerMoveTimeSec(sec) }
        _playState.update { it.copy(playerRemainingSec = sec) }
        if (sec <= 0) {
            cancelPlayerTimer()
        } else if (_activeTab.value == AppTab.PLAY &&
            !_playState.value.isEngineThinking &&
            !_playState.value.game.snapshot.status.isOver &&
            _playState.value.resignResult == null &&
            _playState.value.timeoutResult == null &&
            _playState.value.game.snapshot.sideToMove == _playState.value.playerColor
        ) {
            resetAndStartPlayerTimer(sec)
        }
    }
    fun setArenaMoveTimeSec(sec: Int) = viewModelScope.launch { preferences.setArenaMoveTimeSec(sec) }
    fun setAnalysisMoveTimeSec(sec: Int) = viewModelScope.launch { preferences.setAnalysisMoveTimeSec(sec) }
    fun setAnalysisMultiPv(pv: Int) = viewModelScope.launch {
        preferences.setAnalysisMultiPv(pv)
        if (_analysisState.value.isAnalyzing) startAnalysis()
    }
    fun setPrimaryEngine(id: String) = viewModelScope.launch { preferences.setPrimaryEngine(id) }
    fun setSecondaryEngine(id: String) = viewModelScope.launch { preferences.setSecondaryEngine(id) }
    fun setAnalysisEngineSlot(slot: Int) = viewModelScope.launch {
        preferences.setAnalysisEngineSlot(slot)
        _analysisState.update { it.copy(selectedEngineSlot = slot) }
        if (_analysisState.value.isAnalyzing) startAnalysis()
    }
    fun setPgnReaderMode(enabled: Boolean) = viewModelScope.launch {
        preferences.setPgnReaderMode(enabled)
        if (enabled && _analysisState.value.isAnalyzing) {
            stopAnalysis()
        }
        _bannerMessage.value = if (enabled) {
            "Modo lectura PGN activado (variantes y comentarios, motor apagado)."
        } else {
            "Modo lectura PGN desactivado."
        }
    }
    fun setAlwaysShowBestMove(enabled: Boolean) = viewModelScope.launch {
        preferences.setAlwaysShowBestMove(enabled)
        _bannerMessage.value = if (enabled) {
            "Estudio profundo ON: se mostrará el mejor movimiento incluso en jugadas buenas/excelentes."
        } else {
            "Modo estudio normal: sugerencias desde +1.0 peón de diferencia."
        }
    }
    fun setAutoplayDelayMs(ms: Int) = viewModelScope.launch {
        preferences.setAutoplayDelayMs(ms)
    }
    fun setAnalysisTargetSide(sideId: String) = viewModelScope.launch {
        val side = AnalysisTargetSide.fromId(sideId)
        preferences.setAnalysisTargetSide(side.id)
        val detail = when (side) {
            AnalysisTargetSide.AUTO -> "Auto (detecta a Brenerjog)"
            AnalysisTargetSide.WHITE -> "Solo Blancas"
            AnalysisTargetSide.BLACK -> "Solo Rojas"
            AnalysisTargetSide.BOTH -> "Ambos bandos"
        }
        _bannerMessage.value = "Análisis PGN Full: $detail."
    }
    fun setPieceVoicesEnabled(enabled: Boolean) = viewModelScope.launch {
        preferences.setPieceVoicesEnabled(enabled)
        voiceEngine.enabled = enabled
        if (!enabled) voiceEngine.stop()
    }
    fun togglePieceVoices() {
        val next = !settings.value.pieceVoicesEnabled
        setPieceVoicesEnabled(next)
        _bannerMessage.value = if (next) "Voces épicas activadas." else "Voces épicas silenciadas."
    }
    fun setVoiceTeamFilter(filterId: String) = viewModelScope.launch {
        val filter = VoiceTeamFilter.fromId(filterId)
        preferences.setVoiceTeamFilter(filter.id)
        val desc = when (filter) {
            VoiceTeamFilter.SOLO_MI_LADO -> "Solo mi lado / motor elegido"
            VoiceTeamFilter.LADO_GANADOR -> "Bando ganador en PGN (ambos en tablas)"
            VoiceTeamFilter.AMBOS_BANDOS -> "Ambos bandos"
        }
        _bannerMessage.value = "Voces: $desc."
    }
    fun setVoiceEngineSide(sideId: String) = viewModelScope.launch {
        val normalized = if (sideId.equals("BLACK", ignoreCase = true)) "BLACK" else "WHITE"
        preferences.setVoiceEngineSide(normalized)
        _bannerMessage.value = if (normalized == "BLACK") "Voces Duelo UCI: Rojas." else "Voces Duelo UCI: Claras."
    }
    fun previewPieceVoice(pieceType: PieceType) {
        voiceEngine.volume = settings.value.audioVolume
        voiceEngine.preview(pieceType, VoiceEventContext.CHECK_OR_MATE)
    }
    val hasCustomRawVoiceClips: Boolean get() = voiceEngine.hasRawClips
    // endregion

    // region Play vs Engine Mode
    private fun cancelPlayerTimer() {
        playerTimerJob?.cancel()
        playerTimerJob = null
    }

    private fun resetAndStartPlayerTimer(overrideSec: Int? = null) {
        cancelPlayerTimer()
        val limit = overrideSec ?: settings.value.playerMoveTimeSec
        _playState.update { it.copy(playerRemainingSec = limit) }
        if (limit <= 0) return
        val st = _playState.value
        if (st.isEngineThinking || st.resignResult != null || st.timeoutResult != null) return
        if (st.game.snapshot.status.isOver || st.game.snapshot.sideToMove != st.playerColor) return
        if (_activeTab.value != AppTab.PLAY) return
        startPlayerTimerLoop(limit)
    }

    private fun maybeResumePlayerTimer() {
        val st = _playState.value
        if (settings.value.playerMoveTimeSec <= 0) return
        if (st.isEngineThinking || st.resignResult != null || st.timeoutResult != null) return
        if (st.game.snapshot.status.isOver || st.game.snapshot.sideToMove != st.playerColor) return
        if (playerTimerJob?.isActive == true) return
        val startAt = st.playerRemainingSec.takeIf { it > 0 } ?: settings.value.playerMoveTimeSec
        startPlayerTimerLoop(startAt)
    }

    private fun startPlayerTimerLoop(startSeconds: Int) {
        cancelPlayerTimer()
        playerTimerJob = viewModelScope.launch {
            var remaining = startSeconds
            _playState.update { it.copy(playerRemainingSec = remaining) }
            while (remaining > 0) {
                delay(1000L)
                val cur = _playState.value
                if (cur.isEngineThinking || cur.resignResult != null || cur.timeoutResult != null ||
                    cur.game.snapshot.status.isOver || cur.game.snapshot.sideToMove != cur.playerColor ||
                    _activeTab.value != AppTab.PLAY
                ) {
                    return@launch
                }
                remaining -= 1
                _playState.update { it.copy(playerRemainingSec = remaining) }
            }
            val finalSt = _playState.value
            if (!finalSt.isEngineThinking && finalSt.resignResult == null &&
                finalSt.timeoutResult == null && !finalSt.game.snapshot.status.isOver
            ) {
                val winner = if (finalSt.playerColor == PieceColor.WHITE) "Rojas (Motor)" else "Claras (Motor)"
                sound.playGameOver()
                recovery.clear()
                _playState.update {
                    it.copy(timeoutResult = "Tiempo agotado · Ganan $winner")
                }
            }
        }
    }

    fun startNewPlayGame(playerColor: PieceColor = _playState.value.playerColor, startFen: String = ChessBoard.STARTING_FEN, title: String = "Partida vs Motor") {
        playEngineJob?.cancel()
        playHintJob?.cancel()
        cancelPlayerTimer()
        if (startFen == ChessBoard.STARTING_FEN) recovery.clear()
        val board = ChessBoard()
        if (!board.loadFen(startFen)) board.reset()

        val limit = settings.value.playerMoveTimeSec
        _playState.value = PlayModeUiState(
            game = GameSessionState(
                initialFen = board.toFen(),
                snapshot = board.snapshot(),
                flipped = playerColor == PieceColor.BLACK,
                title = title
            ),
            playerColor = playerColor,
            playerRemainingSec = limit
        )

        viewModelScope.launch {
            primaryEngine()?.let { p ->
                getOrCreateSession(p).newGame { dir, msg -> logConsole(p.name, dir, msg) }
            }
            if (board.sideToMove != playerColor) {
                triggerPlayEngineMove()
            } else {
                resetAndStartPlayerTimer()
            }
        }
    }

    fun flipPlayBoard() {
        _playState.update { it.copy(game = it.game.copy(flipped = !it.game.flipped)) }
    }

    fun resignPlayGame() {
        playEngineJob?.cancel()
        cancelPlayerTimer()
        val winner = if (_playState.value.playerColor == PieceColor.WHITE) "Rojas (Motor)" else "Claras (Motor)"
        sound.playGameOver()
        recovery.clear()
        _playState.update {
            it.copy(
                isEngineThinking = false,
                resignResult = "Rendición · Ganan $winner"
            )
        }
    }

    fun undoPlayMove() {
        playEngineJob?.cancel()
        playHintJob?.cancel()
        cancelPlayerTimer()
        val current = _playState.value
        if (current.game.moves.isEmpty()) return
        val dropCount = if (current.isEngineThinking || current.game.snapshot.sideToMove != current.playerColor) 1 else 2
        val targetPly = (current.game.currentPly - dropCount).coerceAtLeast(0)
        val newMoves = current.game.moves.take(targetPly)
        val board = rebuildBoard(current.game.initialFen, newMoves)
        val lastMove = newMoves.lastOrNull()?.move
        _playState.update {
            it.copy(
                game = it.game.copy(
                    snapshot = board.snapshot(lastMove),
                    moves = newMoves,
                    currentPly = targetPly,
                    selectedSquare = null,
                    legalMovesForSelected = emptyList()
                ),
                isEngineThinking = false,
                hintArrowUci = null,
                resignResult = null,
                timeoutResult = null,
                playerRemainingSec = settings.value.playerMoveTimeSec
            )
        }
        resetAndStartPlayerTimer()
    }

    fun onPlaySquareTapped(sq: Int) {
        val state = _playState.value
        if (state.isEngineThinking || state.resignResult != null || state.timeoutResult != null) return
        if (state.game.snapshot.status.isOver) return
        if (state.game.snapshot.sideToMove != state.playerColor) return

        val board = rebuildBoard(state.game.initialFen, state.game.moves.take(state.game.currentPly))
        val sel = state.game.selectedSquare
        val clickedPiece = board.pieceAt(sq)

        if (sel != null) {
            val matching = state.game.legalMovesForSelected.filter { it.to == sq }
            if (matching.isNotEmpty()) {
                if (matching.size > 1 && matching.any { it.promotion != null }) {
                    _playState.update {
                        it.copy(game = it.game.copy(pendingPromotion = PendingPromotion(sel, sq, state.playerColor)))
                    }
                } else {
                    commitPlayMove(matching.first())
                }
                return
            }
        }

        if (clickedPiece != null && clickedPiece.color == state.playerColor) {
            val legal = board.legalMovesFrom(sq)
            _playState.update {
                it.copy(game = it.game.copy(selectedSquare = sq, legalMovesForSelected = legal))
            }
        } else {
            _playState.update {
                it.copy(game = it.game.copy(selectedSquare = null, legalMovesForSelected = emptyList()))
            }
        }
    }

    fun onPlayMoveDrag(fromSq: Int, toSq: Int) {
        val state = _playState.value
        if (state.isEngineThinking || state.resignResult != null || state.timeoutResult != null || state.game.snapshot.status.isOver) return
        if (state.game.snapshot.sideToMove != state.playerColor) return
        val board = rebuildBoard(state.game.initialFen, state.game.moves.take(state.game.currentPly))
        val matching = board.legalMovesFrom(fromSq).filter { it.to == toSq }
        if (matching.isNotEmpty()) {
            if (matching.size > 1 && matching.any { it.promotion != null }) {
                _playState.update {
                    it.copy(game = it.game.copy(pendingPromotion = PendingPromotion(fromSq, toSq, state.playerColor)))
                }
            } else {
                commitPlayMove(matching.first())
            }
        }
    }

    fun resolvePlayPromotion(type: PieceType) {
        val pending = _playState.value.game.pendingPromotion ?: return
        val board = rebuildBoard(_playState.value.game.initialFen, _playState.value.game.moves)
        val mv = board.legalMovesFrom(pending.from).firstOrNull { it.to == pending.to && it.promotion == type }
        _playState.update { it.copy(game = it.game.copy(pendingPromotion = null)) }
        if (mv != null) commitPlayMove(mv)
    }

    fun dismissPlayPromotion() {
        _playState.update { it.copy(game = it.game.copy(pendingPromotion = null)) }
    }

    private fun commitPlayMove(move: ChessMove) {
        val current = _playState.value
        val activeMoves = current.game.moves.take(current.game.currentPly)
        val board = rebuildBoard(current.game.initialFen, activeMoves)
        val san = board.toSan(move)
        val uci = move.toUci()
        val ghost = captureGhostFor(board, move)
        val movedPiece = board.pieceAt(move.from)
        board.makeMove(move)
        val snap = board.snapshot(move)
        playSoundForMove(move, snap.status)
        if (movedPiece != null) {
            maybeSpeakMoveForPlay(move, movedPiece.type, movedPiece.color, snap.status)
        }

        val rec = MoveRecord(
            move = move,
            san = san,
            uci = uci,
            fenAfter = snap.fen,
            evalCpWhite = current.engineInfo?.scoreCpWhite
        )
        val nextMoves = activeMoves + rec
        _playState.update {
            it.copy(
                game = it.game.copy(
                    snapshot = snap,
                    moves = nextMoves,
                    currentPly = nextMoves.size,
                    selectedSquare = null,
                    legalMovesForSelected = emptyList(),
                    lastCaptureGhost = ghost
                ),
                hintArrowUci = null,
                lastMoveByEngine = false
            )
        }

        if (snap.status.isOver) {
            recovery.clear()
            cancelPlayerTimer()
        } else if (snap.sideToMove != current.playerColor) {
            saveActiveSessionNow()
            cancelPlayerTimer()
            triggerPlayEngineMove()
        } else {
            saveActiveSessionNow()
            cancelPlayerTimer()
        }
    }

    fun requestPlayHint() {
        val state = _playState.value
        if (state.isEngineThinking || state.game.snapshot.status.isOver || state.resignResult != null || state.timeoutResult != null) return
        val engineProfile = primaryEngine() ?: return
        playHintJob?.cancel()
        cancelPlayerTimer()
        playHintJob = viewModelScope.launch {
            _playState.update { it.copy(isEngineThinking = true) }
            val session = getOrCreateSession(engineProfile)
            val result = session.search(
                fen = state.game.snapshot.fen,
                moveTimeMs = 2000L,
                multiPv = 1,
                infinite = false,
                onInfo = { lines ->
                    _playState.update { it.copy(engineInfo = lines.firstOrNull()) }
                },
                onLog = { dir, msg -> logConsole(engineProfile.name, dir, msg) }
            )
            _playState.update {
                it.copy(
                    isEngineThinking = false,
                    hintArrowUci = result.bestMoveUci
                )
            }
            maybeResumePlayerTimer()
        }
    }

    private fun triggerPlayEngineMove() {
        val engineProfile = primaryEngine() ?: return
        playEngineJob?.cancel()
        cancelPlayerTimer()
        playEngineJob = viewModelScope.launch {
            _playState.update { it.copy(isEngineThinking = true, hintArrowUci = null) }
            val session = getOrCreateSession(engineProfile)
            val fen = _playState.value.game.snapshot.fen
            val moveTimeMs = 3000L

            val result = session.search(
                fen = fen,
                moveTimeMs = moveTimeMs,
                multiPv = 1,
                infinite = false,
                onInfo = { lines ->
                    _playState.update { it.copy(engineInfo = lines.firstOrNull()) }
                },
                onLog = { dir, msg -> logConsole(engineProfile.name, dir, msg) }
            )

            val bestUci = result.bestMoveUci
            val board = rebuildBoard(_playState.value.game.initialFen, _playState.value.game.moves)
            val move = bestUci?.let { board.moveFromUci(it) } ?: board.generateLegalMoves(false).firstOrNull()
            if (move != null && !_playState.value.game.snapshot.status.isOver) {
                val san = board.toSan(move)
                val ghost = captureGhostFor(board, move)
                val movedPiece = board.pieceAt(move.from)
                board.makeMove(move)
                val snap = board.snapshot(move)
                val info = result.lines.firstOrNull()
                playSoundForMove(move, snap.status)
                if (movedPiece != null) {
                    maybeSpeakMoveForPlay(move, movedPiece.type, movedPiece.color, snap.status)
                }
                val rec = MoveRecord(
                    move = move,
                    san = san,
                    uci = move.toUci(),
                    fenAfter = snap.fen,
                    evalCpWhite = info?.scoreCpWhite,
                    mateWhite = info?.mateInWhite
                )
                _playState.update {
                    val nextMoves = it.game.moves + rec
                    it.copy(
                        game = it.game.copy(
                            snapshot = snap,
                            moves = nextMoves,
                            currentPly = nextMoves.size,
                            lastCaptureGhost = ghost
                        ),
                        engineInfo = info ?: it.engineInfo,
                        isEngineThinking = false,
                        lastMoveByEngine = true
                    )
                }
                if (!snap.status.isOver) {
                    saveActiveSessionNow()
                    resetAndStartPlayerTimer()
                } else {
                    recovery.clear()
                }
            } else {
                _playState.update { it.copy(isEngineThinking = false) }
            }
        }
    }

    fun saveCurrentPlayGameToPgn() = viewModelScope.launch {
        val state = _playState.value
        if (state.game.moves.isEmpty()) {
            _bannerMessage.value = "Juega al menos una jugada para guardar el PGN."
            return@launch
        }
        val pgn = buildPgnForSession(
            event = "Partida vs ${primaryEngine()?.name ?: "Motor"}",
            white = if (state.playerColor == PieceColor.WHITE) "Jugador" else (primaryEngine()?.name ?: "Motor"),
            black = if (state.playerColor == PieceColor.BLACK) "Jugador" else (primaryEngine()?.name ?: "Motor"),
            game = state.game,
            resignResult = state.timeoutResult ?: state.resignResult
        )
        PgnParser.parseSingle(pgn)?.let {
            repository.savePgnGame(it)
            _bannerMessage.value = "Partida guardada en tu biblioteca PGN."
        }
    }

    fun loadFenIntoPlay(fen: String) {
        val board = ChessBoard()
        if (!board.loadFen(fen.trim())) {
            _bannerMessage.value = "FEN inválido."
            return
        }
        startNewPlayGame(
            playerColor = board.sideToMove,
            startFen = board.toFen(),
            title = "Posición FEN"
        )
        _bannerMessage.value = "FEN cargado en Jugar (tu turno)."
    }

    fun loadFenIntoArena(fen: String) {
        val board = ChessBoard()
        if (!board.loadFen(fen.trim())) {
            _bannerMessage.value = "FEN inválido."
            return
        }
        stopArenaMatch()
        val normalized = board.toFen()
        _arenaState.update {
            it.copy(
                game = GameSessionState(
                    initialFen = normalized,
                    snapshot = board.snapshot(),
                    title = "Duelo desde FEN"
                ),
                whiteInfo = null,
                blackInfo = null,
                startFromLoadedFen = true,
                statusBanner = "FEN cargado · Pulsa Iniciar duelo"
            )
        }
        _bannerMessage.value = "FEN cargado en Duelo UCI."
    }

    fun loadFenIntoAnalysis(fen: String) {
        val board = ChessBoard()
        if (!board.loadFen(fen.trim())) {
            _bannerMessage.value = "FEN inválido."
            return
        }
        stopAutoplay()
        stopAnalysis()
        val normalized = board.toFen()
        _analysisState.update {
            it.copy(
                game = GameSessionState(
                    initialFen = normalized,
                    snapshot = board.snapshot(),
                    title = "Análisis FEN"
                ),
                lines = emptyList(),
                mainLineMoves = emptyList(),
                branchFromPly = null,
                moveTree = emptyList(),
                currentNodeId = null,
                rootComment = "",
                rootEvalCpWhite = null,
                rootMateWhite = null,
                rootDepth = null,
                whitePlayerName = "Blancas",
                blackPlayerName = "Rojas",
                pgnResult = "*"
            )
        }
        _bannerMessage.value = "FEN cargado en Análisis."
    }

    fun saveMatchRecordToLibrary(record: MatchRecordEntity) = viewModelScope.launch {
        val parsed = PgnParser.parseAnnotatedSingle(record.rawPgn) ?: PgnParser.parseSingle(record.rawPgn)
        if (parsed != null) {
            repository.savePgnGame(parsed)
            _bannerMessage.value = "Duelo guardado en tu biblioteca PGN."
        } else {
            _bannerMessage.value = "El registro no contiene un PGN válido."
        }
    }

    fun loadMatchRecordIntoAnalysis(record: MatchRecordEntity) {
        val parsed = PgnParser.parseAnnotatedSingle(record.rawPgn)
        if (parsed == null) {
            _bannerMessage.value = "No se pudo abrir el PGN de este duelo."
            return
        }
        stopAnalysis()
        loadParsedGameIntoAnalysis(parsed, startAtEnd = !settings.value.pgnReaderMode, prefix = "Duelo")
        _activeTab.value = AppTab.ANALYSIS
    }
    // endregion

    // region Engine vs Engine Arena Mode
    fun startArenaMatch(startFen: String? = null) {
        val whiteProfile = primaryEngine() ?: return
        val blackProfile = secondaryEngine() ?: return
        arenaJob?.cancel()

        val initialFen = startFen ?: _arenaState.value.game.initialFen
        val board = ChessBoard()
        if (!board.loadFen(initialFen)) board.reset()

        val keepExistingMoves = startFen == null && _arenaState.value.isPaused && !_arenaState.value.game.snapshot.status.isOver
        if (!keepExistingMoves) {
            _arenaState.update {
                it.copy(
                    game = GameSessionState(
                        initialFen = board.toFen(),
                        snapshot = board.snapshot(),
                        title = "${whiteProfile.name} vs ${blackProfile.name}"
                    ),
                    whiteInfo = null,
                    blackInfo = null,
                    isRunning = true,
                    isPaused = false,
                    statusBanner = "Duelo en marcha (${settings.value.arenaMoveTimeSec}s/jugada)"
                )
            }
        } else {
            _arenaState.update {
                it.copy(isRunning = true, isPaused = false, statusBanner = "Duelo reanudado")
            }
        }

        arenaJob = viewModelScope.launch {
            val whiteSession = getOrCreateSession(whiteProfile)
            val blackSession = getOrCreateSession(blackProfile)
            if (!keepExistingMoves) {
                whiteSession.newGame { d, m -> logConsole(whiteProfile.name, d, m) }
                blackSession.newGame { d, m -> logConsole(blackProfile.name, d, m) }
            }

            while (_arenaState.value.isRunning && !_arenaState.value.isPaused) {
                val cur = _arenaState.value
                if (cur.game.snapshot.status.isOver || cur.game.moves.size >= 240) {
                    finalizeArenaGame(whiteProfile.name, blackProfile.name)
                    break
                }
                val isWhiteTurn = cur.game.snapshot.sideToMove == PieceColor.WHITE
                val activeProfile = if (isWhiteTurn) whiteProfile else blackProfile
                val activeSession = if (isWhiteTurn) whiteSession else blackSession

                _arenaState.update {
                    it.copy(
                        thinkingColor = cur.game.snapshot.sideToMove,
                        statusBanner = "Turno: ${activeProfile.name} (${settings.value.arenaMoveTimeSec}s)"
                    )
                }

                val moveTimeMs = settings.value.arenaMoveTimeSec * 1000L
                val result = activeSession.search(
                    fen = cur.game.snapshot.fen,
                    moveTimeMs = moveTimeMs,
                    multiPv = 1,
                    infinite = false,
                    onInfo = { lines ->
                        val top = lines.firstOrNull()
                        _arenaState.update { st ->
                            if (isWhiteTurn) st.copy(whiteInfo = top) else st.copy(blackInfo = top)
                        }
                    },
                    onLog = { d, m -> logConsole(activeProfile.name, d, m) }
                )

                if (!_arenaState.value.isRunning || _arenaState.value.isPaused) break

                val b = rebuildBoard(_arenaState.value.game.initialFen, _arenaState.value.game.moves)
                val move = result.bestMoveUci?.let { b.moveFromUci(it) } ?: b.generateLegalMoves(false).firstOrNull()
                if (move == null) {
                    finalizeArenaGame(whiteProfile.name, blackProfile.name)
                    break
                }
                val san = b.toSan(move)
                val ghost = captureGhostFor(b, move)
                val movedPiece = b.pieceAt(move.from)
                b.makeMove(move)
                val snap = b.snapshot(move)
                val info = result.lines.firstOrNull()
                playSoundForMove(move, snap.status)
                if (movedPiece != null) {
                    maybeSpeakMoveForArena(move, movedPiece.type, movedPiece.color, snap.status)
                }
                val rec = MoveRecord(
                    move = move,
                    san = san,
                    uci = move.toUci(),
                    fenAfter = snap.fen,
                    evalCpWhite = info?.scoreCpWhite,
                    mateWhite = info?.mateInWhite
                )

                _arenaState.update { st ->
                    val nextMoves = st.game.moves + rec
                    st.copy(
                        game = st.game.copy(
                            snapshot = snap,
                            moves = nextMoves,
                            currentPly = nextMoves.size,
                            lastCaptureGhost = ghost
                        ),
                        whiteInfo = if (isWhiteTurn) info ?: st.whiteInfo else st.whiteInfo,
                        blackInfo = if (!isWhiteTurn) info ?: st.blackInfo else st.blackInfo,
                        thinkingColor = null
                    )
                }
                if (snap.status.isOver) {
                    finalizeArenaGame(whiteProfile.name, blackProfile.name)
                    break
                } else {
                    saveActiveSessionNow()
                }
                delay(180L)
            }
        }
    }

    fun stepArenaSingleMove() {
        val whiteProfile = primaryEngine() ?: return
        val blackProfile = secondaryEngine() ?: return
        if (_arenaState.value.isRunning && !_arenaState.value.isPaused) return
        if (_arenaState.value.game.snapshot.status.isOver) return

        arenaJob?.cancel()
        arenaJob = viewModelScope.launch {
            val isWhiteTurn = _arenaState.value.game.snapshot.sideToMove == PieceColor.WHITE
            val profile = if (isWhiteTurn) whiteProfile else blackProfile
            val session = getOrCreateSession(profile)
            _arenaState.update { it.copy(thinkingColor = _arenaState.value.game.snapshot.sideToMove, statusBanner = "Calculando jugada única: ${profile.name}") }

            val result = session.search(
                fen = _arenaState.value.game.snapshot.fen,
                moveTimeMs = settings.value.arenaMoveTimeSec * 1000L,
                multiPv = 1,
                infinite = false,
                onInfo = { lines ->
                    val top = lines.firstOrNull()
                    _arenaState.update { st -> if (isWhiteTurn) st.copy(whiteInfo = top) else st.copy(blackInfo = top) }
                },
                onLog = { d, m -> logConsole(profile.name, d, m) }
            )

            val b = rebuildBoard(_arenaState.value.game.initialFen, _arenaState.value.game.moves)
            val move = result.bestMoveUci?.let { b.moveFromUci(it) } ?: b.generateLegalMoves(false).firstOrNull()
            if (move != null) {
                val san = b.toSan(move)
                val ghost = captureGhostFor(b, move)
                val movedPiece = b.pieceAt(move.from)
                b.makeMove(move)
                val snap = b.snapshot(move)
                playSoundForMove(move, snap.status)
                if (movedPiece != null) {
                    maybeSpeakMoveForArena(move, movedPiece.type, movedPiece.color, snap.status)
                }
                val rec = MoveRecord(move, san, move.toUci(), snap.fen, result.lines.firstOrNull()?.scoreCpWhite, result.lines.firstOrNull()?.mateInWhite)
                _arenaState.update { st ->
                    val next = st.game.moves + rec
                    st.copy(
                        game = st.game.copy(snapshot = snap, moves = next, currentPly = next.size, lastCaptureGhost = ghost),
                        thinkingColor = null,
                        statusBanner = "Jugada: $san"
                    )
                }
                saveActiveSessionNow()
            } else {
                _arenaState.update { it.copy(thinkingColor = null) }
            }
        }
    }

    fun pauseArenaMatch() {
        primaryEngine()?.let { sessionCache[it.id]?.stop() }
        secondaryEngine()?.let { sessionCache[it.id]?.stop() }
        _arenaState.update { it.copy(isPaused = true, thinkingColor = null, statusBanner = "Duelo en pausa") }
    }

    fun stopArenaMatch() {
        primaryEngine()?.let { sessionCache[it.id]?.stop() }
        secondaryEngine()?.let { sessionCache[it.id]?.stop() }
        arenaJob?.cancel()
        _arenaState.update {
            it.copy(isRunning = false, isPaused = false, thinkingColor = null, statusBanner = "Duelo detenido")
        }
    }

    fun resetArenaBoard() {
        stopArenaMatch()
        recovery.clear()
        _arenaState.update {
            it.copy(
                game = GameSessionState(title = "Duelo UCI"),
                whiteInfo = null,
                blackInfo = null,
                statusBanner = "Tablero reiniciado"
            )
        }
    }

    fun swapArenaEngines() {
        val p1 = settings.value.primaryEngineId
        val p2 = settings.value.secondaryEngineId
        viewModelScope.launch {
            preferences.setPrimaryEngine(p2)
            preferences.setSecondaryEngine(p1)
            _bannerMessage.value = "Motores intercambiados (Blancas ↔ Negras)."
        }
    }

    fun flipArenaBoard() {
        _arenaState.update { it.copy(game = it.game.copy(flipped = !it.game.flipped)) }
    }

    private suspend fun finalizeArenaGame(whiteName: String, blackName: String) {
        val st = _arenaState.value
        val resultStr = when (st.game.snapshot.status) {
            GameStatus.CHECKMATE_WHITE_WINS -> "1-0"
            GameStatus.CHECKMATE_BLACK_WINS -> "0-1"
            else -> "1/2-1/2"
        }
        val pgn = buildPgnForSession("Duelo UCI (${settings.value.arenaMoveTimeSec}s)", whiteName, blackName, st.game, resultStr)
        repository.recordMatch(whiteName, blackName, resultStr, st.game.moves.size, settings.value.arenaMoveTimeSec, pgn)
        recovery.clear()
        _arenaState.update {
            it.copy(
                isRunning = false,
                isPaused = false,
                thinkingColor = null,
                whiteEngineWins = it.whiteEngineWins + if (resultStr == "1-0") 1 else 0,
                blackEngineWins = it.blackEngineWins + if (resultStr == "0-1") 1 else 0,
                draws = it.draws + if (resultStr == "1/2-1/2") 1 else 0,
                statusBanner = "Finalizado: $resultStr · ${st.game.snapshot.status.spanishLabel}"
            )
        }
    }

    fun selectArenaPly(ply: Int) {
        val st = _arenaState.value
        val safe = ply.coerceIn(0, st.game.moves.size)
        val board = rebuildBoard(st.game.initialFen, st.game.moves.take(safe))
        _arenaState.update {
            it.copy(game = it.game.copy(currentPly = safe, snapshot = board.snapshot(it.game.moves.getOrNull(safe - 1)?.move)))
        }
    }
    // endregion

    // region Full Analysis Mode
    fun toggleAnalysis() {
        if (_analysisState.value.isAnalyzing) stopAnalysis() else startAnalysis()
    }

    fun startAnalysis() {
        val engineProfile = if (_analysisState.value.selectedEngineSlot == 1) primaryEngine() else secondaryEngine()
        if (engineProfile == null) return
        stopAutoplay()
        analysisJob?.cancel()
        sweepJob?.cancel()

        val st = _analysisState.value
        val fen = st.game.snapshot.fen
        val analyzedNodeId = st.currentNodeId
        val multiPv = settings.value.analysisMultiPv
        val timeMs = settings.value.analysisMoveTimeSec * 1000L
        val infinite = st.infiniteMode

        _analysisState.update { it.copy(isAnalyzing = true, isFullGameSweep = false) }
        analysisJob = viewModelScope.launch {
            val session = getOrCreateSession(engineProfile)
            session.search(
                fen = fen,
                moveTimeMs = if (infinite) null else timeMs,
                multiPv = multiPv,
                infinite = infinite,
                onInfo = { lines ->
                    val top = lines.firstOrNull()
                    _analysisState.update { cur ->
                        // Record live engine evaluation into the analyzed node so Save PGN preserves every evaluation
                        if (top == null || cur.currentNodeId != analyzedNodeId) {
                            cur.copy(lines = lines)
                        } else if (analyzedNodeId == null) {
                            cur.copy(
                                lines = lines,
                                rootEvalCpWhite = top.scoreCpWhite,
                                rootMateWhite = top.mateInWhite,
                                rootDepth = top.depth.takeIf { it > 0 } ?: cur.rootDepth
                            )
                        } else {
                            val updatedTree = PgnTreeUtils.updateNode(cur.moveTree, analyzedNodeId) { node ->
                                node.copy(
                                    evalCpWhite = top.scoreCpWhite,
                                    mateWhite = top.mateInWhite,
                                    depth = top.depth.takeIf { it > 0 } ?: node.depth,
                                    bestMoveUci = top.pvUci.firstOrNull() ?: node.bestMoveUci
                                )
                            }
                            val updatedMoves = cur.game.moves.map { rec ->
                                if (rec.nodeId == analyzedNodeId) {
                                    rec.copy(
                                        evalCpWhite = top.scoreCpWhite,
                                        mateWhite = top.mateInWhite,
                                        depth = top.depth.takeIf { it > 0 } ?: rec.depth,
                                        bestMoveUci = top.pvUci.firstOrNull() ?: rec.bestMoveUci
                                    )
                                } else rec
                            }
                            cur.copy(
                                lines = lines,
                                moveTree = updatedTree,
                                game = cur.game.copy(moves = updatedMoves),
                                mainLineMoves = PgnTreeUtils.extractMainLine(updatedTree).map { it.toMoveRecord() }
                            )
                        }
                    }
                },
                onLog = { d, m -> logConsole(engineProfile.name, d, m) }
            )
            _analysisState.update { it.copy(isAnalyzing = false) }
        }
    }

    fun stopAnalysis() {
        val engineProfile = if (_analysisState.value.selectedEngineSlot == 1) primaryEngine() else secondaryEngine()
        engineProfile?.let { sessionCache[it.id]?.stop() }
        analysisJob?.cancel()
        sweepJob?.cancel()
        _analysisState.update { it.copy(isAnalyzing = false, isFullGameSweep = false) }
    }

    fun toggleAnalysisInfinite() {
        _analysisState.update { it.copy(infiniteMode = !it.infiniteMode) }
        if (_analysisState.value.isAnalyzing) startAnalysis()
    }

    fun flipAnalysisBoard() {
        _analysisState.update { it.copy(game = it.game.copy(flipped = !it.game.flipped)) }
    }

    fun onAnalysisSquareTapped(sq: Int) {
        stopAutoplay()
        val st = _analysisState.value
        val board = rebuildBoard(st.game.initialFen, st.game.moves.take(st.game.currentPly))
        val sel = st.game.selectedSquare
        val clicked = board.pieceAt(sq)

        if (sel != null) {
            val matching = st.game.legalMovesForSelected.filter { it.to == sq }
            if (matching.isNotEmpty()) {
                val mv = matching.firstOrNull { it.promotion == null || it.promotion == PieceType.QUEEN } ?: matching.first()
                applyAnalysisMove(mv)
                return
            }
        }
        if (clicked != null && clicked.color == board.sideToMove) {
            _analysisState.update {
                it.copy(game = it.game.copy(selectedSquare = sq, legalMovesForSelected = board.legalMovesFrom(sq)))
            }
        } else {
            _analysisState.update {
                it.copy(game = it.game.copy(selectedSquare = null, legalMovesForSelected = emptyList()))
            }
        }
    }

    fun onAnalysisMoveDrag(fromSq: Int, toSq: Int) {
        stopAutoplay()
        val st = _analysisState.value
        val board = rebuildBoard(st.game.initialFen, st.game.moves.take(st.game.currentPly))
        val mv = board.legalMovesFrom(fromSq).firstOrNull { it.to == toSq && (it.promotion == null || it.promotion == PieceType.QUEEN) }
        if (mv != null) applyAnalysisMove(mv)
    }

    private fun applyAnalysisMove(move: ChessMove) {
        val wasAnalyzing = _analysisState.value.isAnalyzing
        stopAnalysis()
        val st = _analysisState.value
        val curPly = st.game.currentPly
        val baseMoves = st.game.moves.take(curPly)
        val board = rebuildBoard(st.game.initialFen, baseMoves)
        val fenBefore = board.toFen()
        val isWhite = board.sideToMove == PieceColor.WHITE
        val fullMoveNum = board.fullMoveNumber
        val san = board.toSan(move)
        val uci = move.toUci()
        val ghost = captureGhostFor(board, move)
        val movedPiece = board.pieceAt(move.from)
        board.makeMove(move)
        val snap = board.snapshot(move)
        playSoundForMove(move, snap.status)
        if (movedPiece != null) {
            maybeSpeakMoveForAnalysis(move, movedPiece.type, movedPiece.color, snap.status)
        }

        // Ensure moveTree stays synced if analysis started from a linear list
        val ensuredTree = if (st.moveTree.isEmpty() && st.game.moves.isNotEmpty()) {
            PgnTreeUtils.buildLinearTree(st.game.initialFen, st.game.moves)
        } else {
            st.moveTree
        }
        val parentId = st.currentNodeId ?: baseMoves.lastOrNull()?.nodeId?.ifBlank { null }
        val newNode = PgnMoveNode(
            id = PgnTreeUtils.newNodeId(),
            move = move,
            san = san,
            uci = uci,
            fenBefore = fenBefore,
            fenAfter = snap.fen,
            isWhiteMove = isWhite,
            fullMoveNumber = fullMoveNum
        )
        val (nextTree, targetNodeId) = PgnTreeUtils.insertMove(ensuredTree, parentId, newNode)
        val path = PgnTreeUtils.findPathToNode(nextTree, targetNodeId)
        val nextMoves = path.map { it.toMoveRecord() }
        val mainRecords = PgnTreeUtils.extractMainLine(nextTree).map { it.toMoveRecord() }
        val onMain = PgnTreeUtils.isOnMainLine(nextTree, targetNodeId)
        val enteredNewVariation = !onMain && st.branchFromPly == null
        val branchPly = if (onMain) null else (st.branchFromPly ?: curPly)

        _analysisState.update {
            it.copy(
                game = it.game.copy(
                    snapshot = snap,
                    moves = nextMoves,
                    currentPly = nextMoves.size,
                    selectedSquare = null,
                    legalMovesForSelected = emptyList(),
                    lastCaptureGhost = ghost
                ),
                lines = emptyList(),
                mainLineMoves = mainRecords,
                branchFromPly = branchPly,
                moveTree = nextTree,
                currentNodeId = targetNodeId
            )
        }
        if (enteredNewVariation) {
            _bannerMessage.value = "Variante guardada en el árbol · Línea principal intacta."
        }
        saveActiveSessionNow()
        if (wasAnalyzing) startAnalysis()
    }

    fun selectAnalysisNode(nodeId: String?) {
        stopAutoplay()
        selectAnalysisNodeInternal(nodeId)
    }

    private fun selectAnalysisNodeInternal(nodeId: String?) {
        val st = _analysisState.value
        val wasAnalyzing = st.isAnalyzing
        if (wasAnalyzing && !st.isFullGameSweep) stopAnalysis()

        val targetTree = if (st.moveTree.isEmpty() && st.game.moves.isNotEmpty()) {
            PgnTreeUtils.buildLinearTree(st.game.initialFen, st.game.moves)
        } else {
            st.moveTree
        }

        val path = if (nodeId == null) emptyList() else PgnTreeUtils.findPathToNode(targetTree, nodeId)
        if (nodeId != null && path.isEmpty()) return

        val board = ChessBoard()
        if (!board.loadFen(st.game.initialFen)) board.reset()
        path.forEach { board.makeMove(it.move) }
        val lastMove = path.lastOrNull()?.move
        val pathRecords = path.map { it.toMoveRecord() }
        val mainRecords = PgnTreeUtils.extractMainLine(targetTree).map { it.toMoveRecord() }
        val onMain = PgnTreeUtils.isOnMainLine(targetTree, nodeId)
        val divergencePly = if (onMain) {
            null
        } else {
            var matchCount = 0
            while (matchCount < pathRecords.size && matchCount < mainRecords.size &&
                pathRecords[matchCount].nodeId == mainRecords[matchCount].nodeId
            ) {
                matchCount++
            }
            matchCount
        }

        _analysisState.update {
            it.copy(
                game = it.game.copy(
                    snapshot = board.snapshot(lastMove),
                    moves = pathRecords,
                    currentPly = pathRecords.size,
                    selectedSquare = null,
                    legalMovesForSelected = emptyList()
                ),
                lines = emptyList(),
                moveTree = targetTree,
                currentNodeId = nodeId,
                mainLineMoves = mainRecords,
                branchFromPly = divergencePly
            )
        }
        if (wasAnalyzing && !st.isFullGameSweep) startAnalysis()
    }

    fun updateCurrentAnalysisComment(comment: String) {
        val trimmed = comment.trim()
        _analysisState.update { st ->
            val nodeId = st.currentNodeId
            if (nodeId == null) {
                st.copy(rootComment = trimmed)
            } else {
                val updatedTree = PgnTreeUtils.updateNode(st.moveTree, nodeId) { it.copy(comment = trimmed) }
                val updatedMoves = st.game.moves.map { rec ->
                    if (rec.nodeId == nodeId) rec.copy(comment = trimmed) else rec
                }
                st.copy(
                    moveTree = updatedTree,
                    game = st.game.copy(moves = updatedMoves),
                    mainLineMoves = PgnTreeUtils.extractMainLine(updatedTree).map { it.toMoveRecord() }
                )
            }
        }
        _bannerMessage.value = if (trimmed.isEmpty()) "Comentario eliminado." else "Comentario guardado en el análisis."
    }

    fun returnToMainLine() {
        val st = _analysisState.value
        val targetTree = if (st.moveTree.isEmpty() && st.mainLineMoves.isNotEmpty()) {
            PgnTreeUtils.buildLinearTree(st.game.initialFen, st.mainLineMoves)
        } else {
            st.moveTree
        }
        val mainNodes = PgnTreeUtils.extractMainLine(targetTree)
        if (mainNodes.isEmpty()) return
        val wasAnalyzing = st.isAnalyzing
        stopAnalysis()
        val targetPly = (st.branchFromPly ?: mainNodes.size).coerceIn(0, mainNodes.size)
        val board = ChessBoard()
        if (!board.loadFen(st.game.initialFen)) board.reset()
        mainNodes.take(targetPly).forEach { board.makeMove(it.move) }
        val mainRecords = mainNodes.map { it.toMoveRecord() }
        val targetNodeId = mainNodes.getOrNull(targetPly - 1)?.id
        _analysisState.update {
            it.copy(
                game = it.game.copy(
                    moves = mainRecords,
                    currentPly = targetPly,
                    snapshot = board.snapshot(mainNodes.getOrNull(targetPly - 1)?.move),
                    selectedSquare = null,
                    legalMovesForSelected = emptyList(),
                    lastCaptureGhost = null
                ),
                lines = emptyList(),
                moveTree = targetTree,
                currentNodeId = targetNodeId,
                mainLineMoves = mainRecords,
                branchFromPly = null
            )
        }
        _bannerMessage.value = "Volviste a la línea principal (${mainRecords.size} m. jug.)."
        if (wasAnalyzing) startAnalysis()
    }

    fun saveCurrentAnalysisToPgn() = viewModelScope.launch {
        val st = _analysisState.value
        if (st.game.moves.isEmpty() && st.moveTree.isEmpty() &&
            st.game.initialFen == ChessBoard.STARTING_FEN && st.rootComment.isBlank()
        ) {
            _bannerMessage.value = "Mueve al menos una jugada o carga un FEN para guardar el análisis."
            return@launch
        }
        val treeToSave = if (st.moveTree.isNotEmpty()) {
            st.moveTree
        } else {
            PgnTreeUtils.buildLinearTree(st.game.initialFen, st.game.moves)
        }
        val engineName = (if (st.selectedEngineSlot == 1) primaryEngine() else secondaryEngine())?.name ?: "Motor UCI"
        val stats = PgnTreeUtils.computeStats(treeToSave)
        val label = if (stats.variationCount > 0) "Análisis + Variantes ($engineName)" else "Análisis UCI ($engineName)"
        val today = SimpleDateFormat("yyyy.MM.dd", Locale.US).format(Date())
        val result = when (st.game.snapshot.status) {
            GameStatus.CHECKMATE_WHITE_WINS -> "1-0"
            GameStatus.CHECKMATE_BLACK_WINS -> "0-1"
            else -> "*"
        }
        val pgn = PgnTreeUtils.exportTree(
            event = label,
            white = st.game.title.ifBlank { "Análisis" },
            black = engineName,
            result = result,
            initialFen = st.game.initialFen,
            moveTree = treeToSave,
            rootComment = st.rootComment,
            rootEvalCpWhite = st.rootEvalCpWhite,
            rootMateWhite = st.rootMateWhite,
            rootDepth = st.rootDepth,
            date = today
        )
        val parsed = PgnParser.parseAnnotatedSingle(pgn)
        if (parsed != null) {
            repository.savePgnGame(parsed)
            val totalEvals = stats.evalCount + if (st.rootEvalCpWhite != null || st.rootMateWhite != null) 1 else 0
            val details = buildList {
                if (totalEvals > 0) add("$totalEvals eval.")
                if (stats.variationCount > 0) add("${stats.variationCount} var.")
                if (stats.commentCount > 0) add("${stats.commentCount} com.")
            }
            val suffix = if (details.isNotEmpty()) " (${details.joinToString(" · ")})" else ""
            _bannerMessage.value = "Análisis guardado en tu biblioteca PGN$suffix."
        } else {
            _bannerMessage.value = "No se pudo guardar el análisis."
        }
    }

    fun selectAnalysisPly(ply: Int) {
        stopAutoplay()
        val wasAnalyzing = _analysisState.value.isAnalyzing
        if (wasAnalyzing && !_analysisState.value.isFullGameSweep) stopAnalysis()
        val st = _analysisState.value
        val safe = ply.coerceIn(0, st.game.moves.size)
        val board = rebuildBoard(st.game.initialFen, st.game.moves.take(safe))
        val targetNodeId = st.game.moves.getOrNull(safe - 1)?.nodeId?.ifBlank { null }
        _analysisState.update {
            it.copy(
                game = it.game.copy(
                    currentPly = safe,
                    snapshot = board.snapshot(st.game.moves.getOrNull(safe - 1)?.move),
                    selectedSquare = null,
                    legalMovesForSelected = emptyList()
                ),
                currentNodeId = targetNodeId
            )
        }
        if (wasAnalyzing && !_analysisState.value.isFullGameSweep) startAnalysis()
    }

    private fun resolveAnalysisTargetColor(whiteName: String, blackName: String): PieceColor? {
        return when (AnalysisTargetSide.fromId(settings.value.analysisTargetSide)) {
            AnalysisTargetSide.WHITE -> PieceColor.WHITE
            AnalysisTargetSide.BLACK -> PieceColor.BLACK
            AnalysisTargetSide.BOTH -> null
            AnalysisTargetSide.AUTO -> {
                val wIsMe = whiteName.contains("brenerjog", ignoreCase = true)
                val bIsMe = blackName.contains("brenerjog", ignoreCase = true)
                when {
                    wIsMe && !bIsMe -> PieceColor.WHITE
                    bIsMe && !wIsMe -> PieceColor.BLACK
                    else -> null
                }
            }
        }
    }

    private fun isBetterLineFor(candidate: EngineInfoLine, current: EngineInfoLine, side: PieceColor): Boolean {
        val cMate = candidate.mateInWhite
        val bMate = current.mateInWhite
        if (cMate != null || bMate != null) {
            fun mateScore(m: Int?): Int = when {
                m == null -> 0
                m > 0 -> 100_000 - m
                else -> -100_000 - m
            }
            return if (side == PieceColor.WHITE) mateScore(cMate) > mateScore(bMate)
            else mateScore(cMate) < mateScore(bMate)
        }
        return if (side == PieceColor.WHITE) candidate.scoreCpWhite > current.scoreCpWhite
        else candidate.scoreCpWhite < current.scoreCpWhite
    }

    private fun pickBestEngineLine(lines: List<EngineInfoLine>, side: PieceColor): EngineInfoLine? {
        if (lines.isEmpty()) return null
        var best = lines.first()
        for (line in lines.drop(1)) {
            if (isBetterLineFor(line, best, side)) best = line
        }
        return best
    }

    private fun appendAnalysisNote(existing: String, note: String): String {
        val clean = existing.trim()
        if (clean.isEmpty()) return note
        if (clean.contains(note)) return clean
        return "$clean | $note"
    }

    fun analyzeFullPgnGame() {
        val st = _analysisState.value
        if (st.game.moves.isEmpty()) {
            _bannerMessage.value = "Carga o juega una partida antes de analizarla completa."
            return
        }
        val engineProfile = (if (st.selectedEngineSlot == 1) primaryEngine() else secondaryEngine()) ?: return
        stopAutoplay()
        stopAnalysis()
        val perMoveMs = (settings.value.analysisMoveTimeSec.coerceIn(1, 6) * 400L).coerceAtMost(2000L)
        val alwaysShowBest = settings.value.alwaysShowBestMove
        val targetColor = resolveAnalysisTargetColor(st.whitePlayerName, st.blackPlayerName)

        val baseTree = if (st.moveTree.isNotEmpty()) {
            st.moveTree
        } else {
            PgnTreeUtils.buildLinearTree(st.game.initialFen, st.game.moves)
        }
        val baseMoves = st.game.moves.toMutableList()
        _analysisState.update {
            it.copy(
                isAnalyzing = true,
                isFullGameSweep = true,
                sweepProgress = 0f,
                moveTree = baseTree
            )
        }
        sweepJob = viewModelScope.launch {
            val session = getOrCreateSession(engineProfile)
            val board = ChessBoard()
            if (!board.loadFen(st.game.initialFen)) board.reset()
            val updated = baseMoves.toMutableList()
            var liveTree = baseTree
            var prevEvalWhite = 20
            var completedNaturally = true
            var deepLineCount = 0
            var singleSuggestionCount = 0
            var bestCount = 0

            for (idx in updated.indices) {
                if (!_analysisState.value.isFullGameSweep) {
                    completedNaturally = false
                    break
                }
                val rec = updated[idx]
                val fenBeforeMove = board.toFen()
                val sideBeforeMove = board.sideToMove
                val isTargetTurn = targetColor == null || sideBeforeMove == targetColor

                if (!isTargetTurn) {
                    // Opponent move when analyzing strictly Brenerjog/selected side: keep graph eval synced fast.
                    board.makeMove(rec.move)
                    val oppRes = session.search(
                        fen = board.toFen(),
                        moveTimeMs = (perMoveMs * 0.5f).toLong().coerceAtLeast(250L),
                        multiPv = 1,
                        infinite = false,
                        onInfo = { lines -> _analysisState.update { cur -> cur.copy(lines = lines) } },
                        onLog = { d, m -> logConsole(engineProfile.name, d, m) }
                    )
                    val oppInfo = oppRes.lines.firstOrNull()
                    val evalAfterWhite = oppInfo?.scoreCpWhite ?: prevEvalWhite
                    val mateAfter = oppInfo?.mateInWhite
                    val depthAfter = oppInfo?.depth?.takeIf { it > 0 }
                    updated[idx] = rec.copy(
                        evalCpWhite = evalAfterWhite,
                        mateWhite = mateAfter,
                        depth = depthAfter
                    )
                    if (rec.nodeId.isNotBlank()) {
                        liveTree = PgnTreeUtils.updateNode(liveTree, rec.nodeId) { node ->
                            node.copy(
                                evalCpWhite = evalAfterWhite,
                                mateWhite = mateAfter,
                                depth = depthAfter
                            )
                        }
                    }
                    prevEvalWhite = evalAfterWhite
                    _analysisState.update {
                        it.copy(
                            game = it.game.copy(moves = updated.toList()),
                            moveTree = liveTree,
                            mainLineMoves = PgnTreeUtils.extractMainLine(liveTree).map { n -> n.toMoveRecord() },
                            sweepProgress = (idx + 1f) / updated.size.toFloat()
                        )
                    }
                    continue
                }

                // Target side move: evaluate with MultiPV=3 to recognize tied best moves!
                val resBefore = session.search(
                    fen = fenBeforeMove,
                    moveTimeMs = perMoveMs,
                    multiPv = 3,
                    infinite = false,
                    onInfo = { lines -> _analysisState.update { cur -> cur.copy(lines = lines) } },
                    onLog = { d, m -> logConsole(engineProfile.name, d, m) }
                )
                val bestInfo = pickBestEngineLine(resBefore.lines, sideBeforeMove)
                val bestUci = bestInfo?.pvUci?.firstOrNull() ?: resBefore.bestMoveUci
                val bestEvalWhite = bestInfo?.scoreCpWhite ?: prevEvalWhite
                val bestMateWhite = bestInfo?.mateInWhite
                val bestDepth = bestInfo?.depth?.takeIf { it > 0 }

                if (idx == 0 && bestInfo != null) {
                    _analysisState.update {
                        it.copy(
                            rootEvalCpWhite = bestEvalWhite,
                            rootMateWhite = bestMateWhite,
                            rootDepth = bestDepth
                        )
                    }
                }

                // Tied best moves: PV1 + any PV2/PV3 with equal mate or within 5 cp of PV1.
                val tiedBestUcis = mutableSetOf<String>()
                if (!bestUci.isNullOrBlank()) tiedBestUcis.add(bestUci)
                if (!resBefore.bestMoveUci.isNullOrBlank() && bestInfo == null) tiedBestUcis.add(resBefore.bestMoveUci)
                for (line in resBefore.lines) {
                    val firstUci = line.pvUci.firstOrNull() ?: continue
                    val isTie = when {
                        bestMateWhite != null -> line.mateInWhite == bestMateWhite
                        line.mateInWhite != null -> false
                        else -> abs(line.scoreCpWhite - bestEvalWhite) <= 5
                    }
                    if (isTie) tiedBestUcis.add(firstUci)
                }

                val isTiedBest = rec.uci in tiedBestUcis
                val matchingBestLine = resBefore.lines.firstOrNull { it.pvUci.firstOrNull() == rec.uci }

                board.makeMove(rec.move)
                val evalAfterWhite: Int
                val mateAfter: Int?
                val depthAfter: Int?
                if (isTiedBest && matchingBestLine != null) {
                    evalAfterWhite = matchingBestLine.scoreCpWhite
                    mateAfter = matchingBestLine.mateInWhite
                    depthAfter = matchingBestLine.depth.takeIf { it > 0 }
                } else {
                    val afterRes = session.search(
                        fen = board.toFen(),
                        moveTimeMs = (perMoveMs * 0.65f).toLong().coerceAtLeast(350L),
                        multiPv = 1,
                        infinite = false,
                        onInfo = {},
                        onLog = { d, m -> logConsole(engineProfile.name, d, m) }
                    )
                    val afterInfo = afterRes.lines.firstOrNull()
                    evalAfterWhite = afterInfo?.scoreCpWhite ?: bestEvalWhite
                    mateAfter = afterInfo?.mateInWhite
                    depthAfter = afterInfo?.depth?.takeIf { it > 0 }
                }

                val rawCpLoss = if (sideBeforeMove == PieceColor.WHITE) {
                    (bestEvalWhite - evalAfterWhite).coerceAtLeast(0)
                } else {
                    (evalAfterWhite - bestEvalWhite).coerceAtLeast(0)
                }
                val lostForcedMate = when (sideBeforeMove) {
                    PieceColor.WHITE -> (bestMateWhite != null && bestMateWhite > 0 && (mateAfter == null || mateAfter <= 0)) ||
                        (mateAfter != null && mateAfter < 0 && (bestMateWhite == null || bestMateWhite >= 0))
                    PieceColor.BLACK -> (bestMateWhite != null && bestMateWhite < 0 && (mateAfter == null || mateAfter >= 0)) ||
                        (mateAfter != null && mateAfter > 0 && (bestMateWhite == null || bestMateWhite <= 0))
                }
                val cpLoss = if (isTiedBest) 0 else if (lostForcedMate) maxOf(rawCpLoss, 500) else rawCpLoss

                val classification = if (isTiedBest || cpLoss <= 0) {
                    MoveClassification.BEST
                } else {
                    MoveClassification.fromCpLoss(cpLoss)
                }
                if (classification == MoveClassification.BEST) bestCount++

                val mappedNag = listOfNotNull(PgnTreeUtils.classificationToNag(classification))
                var updatedComment = rec.comment

                // Suggestion variation attachment based on Brenerjog's rules
                if (!isTiedBest && classification != MoveClassification.BEST && !bestUci.isNullOrBlank() && rec.nodeId.isNotBlank()) {
                    val tempSanBoard = ChessBoard()
                    val bestSan = if (tempSanBoard.loadFen(fenBeforeMove)) {
                        tempSanBoard.moveFromUci(bestUci)?.let { tempSanBoard.toSan(it) } ?: bestUci
                    } else bestUci
                    val bestEvalShort = PgnTreeUtils.formatEvalShort(bestEvalWhite, bestMateWhite).orEmpty()
                    val evalTag = if (bestEvalShort.isNotEmpty()) " ($bestEvalShort)" else ""

                    if (cpLoss >= 150) {
                        // 7 full turns deep (14 plies) recommended line!
                        val lineMoves = mutableListOf<String>()
                        val seedMoves = bestInfo?.pvUci?.filter { it.length >= 4 }.orEmpty()
                        if (seedMoves.isNotEmpty()) lineMoves.addAll(seedMoves) else lineMoves.add(bestUci)

                        val rolloutBoard = ChessBoard()
                        val validLine = mutableListOf<String>()
                        if (rolloutBoard.loadFen(fenBeforeMove)) {
                            for (uci in lineMoves) {
                                if (validLine.size >= 14) break
                                val mv = rolloutBoard.moveFromUci(uci) ?: break
                                rolloutBoard.makeMove(mv)
                                validLine.add(mv.toUci())
                            }
                            while (validLine.size < 14 && !rolloutBoard.snapshot().status.isOver && _analysisState.value.isFullGameSweep) {
                                val extRes = session.search(
                                    fen = rolloutBoard.toFen(),
                                    moveTimeMs = (perMoveMs / 2).coerceAtLeast(220L),
                                    multiPv = 1,
                                    infinite = false,
                                    onInfo = {},
                                    onLog = { d, m -> logConsole(engineProfile.name, d, m) }
                                )
                                val extMoves = extRes.lines.firstOrNull()?.pvUci?.filter { it.length >= 4 }
                                    ?.ifEmpty { null }
                                    ?: listOfNotNull(extRes.bestMoveUci)
                                if (extMoves.isEmpty()) break
                                var added = 0
                                for (uci in extMoves) {
                                    if (validLine.size >= 14) break
                                    val mv = rolloutBoard.moveFromUci(uci) ?: break
                                    rolloutBoard.makeMove(mv)
                                    validLine.add(mv.toUci())
                                    added++
                                }
                                if (added == 0) break
                            }
                        }
                        val headComment = "Línea recomendada (7 turnos): $bestSan$evalTag"
                        val variationHead = PgnTreeUtils.buildVariationChain(
                            fenBefore = fenBeforeMove,
                            uciMoves = validLine.ifEmpty { listOf(bestUci) },
                            headComment = headComment,
                            headEvalCpWhite = bestEvalWhite,
                            headMateWhite = bestMateWhite,
                            headDepth = bestDepth,
                            maxPlies = 14
                        )
                        if (variationHead != null) {
                            liveTree = PgnTreeUtils.attachSiblingVariation(liveTree, rec.nodeId, variationHead)
                            updatedComment = appendAnalysisNote(updatedComment, "Mejor: $bestSan$evalTag (línea 7t)")
                            deepLineCount++
                        }
                    } else if (cpLoss in 100 until 150) {
                        // 1.0 to <1.5 pawn difference: save 1st recommended move only.
                        val headComment = "Sugerencia: $bestSan$evalTag"
                        val variationHead = PgnTreeUtils.buildVariationChain(
                            fenBefore = fenBeforeMove,
                            uciMoves = listOf(bestUci),
                            headComment = headComment,
                            headEvalCpWhite = bestEvalWhite,
                            headMateWhite = bestMateWhite,
                            headDepth = bestDepth,
                            maxPlies = 1
                        )
                        if (variationHead != null) {
                            liveTree = PgnTreeUtils.attachSiblingVariation(liveTree, rec.nodeId, variationHead)
                            updatedComment = appendAnalysisNote(updatedComment, "Sug: $bestSan$evalTag")
                            singleSuggestionCount++
                        }
                    } else if (alwaysShowBest) {
                        // Deep single-game study mode: show best move even on Good/Excellent moves.
                        val headComment = "Mejor: $bestSan$evalTag"
                        val variationHead = PgnTreeUtils.buildVariationChain(
                            fenBefore = fenBeforeMove,
                            uciMoves = listOf(bestUci),
                            headComment = headComment,
                            headEvalCpWhite = bestEvalWhite,
                            headMateWhite = bestMateWhite,
                            headDepth = bestDepth,
                            maxPlies = 1
                        )
                        if (variationHead != null) {
                            liveTree = PgnTreeUtils.attachSiblingVariation(liveTree, rec.nodeId, variationHead)
                            updatedComment = appendAnalysisNote(updatedComment, "Mejor: $bestSan$evalTag")
                            singleSuggestionCount++
                        }
                    }
                }

                updated[idx] = rec.copy(
                    evalCpWhite = evalAfterWhite,
                    mateWhite = mateAfter,
                    depth = depthAfter,
                    classification = classification,
                    bestMoveUci = bestUci,
                    cpLoss = cpLoss,
                    comment = updatedComment,
                    nags = if (rec.nags.isNotEmpty()) rec.nags else mappedNag
                )
                if (rec.nodeId.isNotBlank()) {
                    liveTree = PgnTreeUtils.updateNode(liveTree, rec.nodeId) { node ->
                        node.copy(
                            evalCpWhite = evalAfterWhite,
                            mateWhite = mateAfter,
                            depth = depthAfter,
                            classification = classification,
                            bestMoveUci = bestUci,
                            cpLoss = cpLoss,
                            comment = updatedComment,
                            nags = if (node.nags.isNotEmpty()) node.nags else mappedNag
                        )
                    }
                }
                prevEvalWhite = evalAfterWhite

                _analysisState.update {
                    it.copy(
                        game = it.game.copy(moves = updated.toList()),
                        moveTree = liveTree,
                        mainLineMoves = PgnTreeUtils.extractMainLine(liveTree).map { n -> n.toMoveRecord() },
                        sweepProgress = (idx + 1f) / updated.size.toFloat()
                    )
                }
            }
            _analysisState.update {
                it.copy(isAnalyzing = false, isFullGameSweep = false, sweepProgress = if (completedNaturally) 1f else it.sweepProgress)
            }
            if (completedNaturally) {
                val sideLabel = when (targetColor) {
                    PieceColor.WHITE -> "Blancas"
                    PieceColor.BLACK -> "Rojas"
                    null -> "ambos bandos"
                }
                _bannerMessage.value = "Análisis ($sideLabel): $bestCount mejor · $singleSuggestionCount sug. · $deepLineCount líneas 7t. Iniciando TV..."
                if (liveTree.isNotEmpty()) {
                    startAutoplay(fromStart = true)
                }
            }
        }
    }

    // region TV-Style PGN Autoplay
    private data class AutoplayStep(
        val nodeId: String?,
        val banner: String,
        val isVariation: Boolean,
        val isReturn: Boolean,
        val arrow: Pair<Int, Int>?,
        val delayFactor: Float
    )

    private fun formatMoveHeader(node: PgnMoveNode): String {
        val num = if (node.isWhiteMove) "${node.fullMoveNumber}." else "${node.fullMoveNumber}..."
        return "$num ${node.san}"
    }

    private fun buildAutoplayPlaylist(moveTree: List<PgnMoveNode>): List<AutoplayStep> {
        if (moveTree.isEmpty()) return emptyList()
        val steps = mutableListOf<AutoplayStep>()
        var siblings = moveTree
        while (siblings.isNotEmpty()) {
            val main = siblings.first()
            val clsSuffix = main.classification?.let { " ${it.glyph}" }.orEmpty()
            val evalStr = main.formatEvalShort()?.let { " [$it]" }.orEmpty()
            steps.add(
                AutoplayStep(
                    nodeId = main.id,
                    banner = "Principal · ${formatMoveHeader(main)}$clsSuffix$evalStr",
                    isVariation = false,
                    isReturn = false,
                    arrow = main.move.from to main.move.to,
                    delayFactor = 1.0f
                )
            )
            val variations = siblings.drop(1)
            for (varHead in variations) {
                var cur: PgnMoveNode? = varHead
                var count = 0
                val isDeep = varHead.comment.contains("7 turnos", ignoreCase = true)
                while (cur != null && count < 30) {
                    val vEval = cur.formatEvalShort()?.let { " [$it]" }.orEmpty()
                    val prefix = when {
                        count == 0 && isDeep -> "Línea 7t"
                        count == 0 -> "Sugerencia"
                        isDeep -> "Línea 7t"
                        else -> "Variante"
                    }
                    val hasNext = cur.children.isNotEmpty() && count < 29
                    steps.add(
                        AutoplayStep(
                            nodeId = cur.id,
                            banner = "$prefix · ${formatMoveHeader(cur)}$vEval",
                            isVariation = true,
                            isReturn = false,
                            arrow = cur.move.from to cur.move.to,
                            delayFactor = if (hasNext) 1.0f else 1.25f
                        )
                    )
                    cur = cur.children.firstOrNull()
                    count++
                }
                // Return to the main line move cleanly before continuing
                steps.add(
                    AutoplayStep(
                        nodeId = main.id,
                        banner = "↩ Volviendo · ${formatMoveHeader(main)}$evalStr",
                        isVariation = false,
                        isReturn = true,
                        arrow = main.move.from to main.move.to,
                        delayFactor = 0.85f
                    )
                )
            }
            siblings = main.children
        }
        return steps
    }

    fun toggleAutoplay() {
        if (_analysisState.value.isAutoplaying) stopAutoplay() else startAutoplay(fromStart = false)
    }

    fun startAutoplay(fromStart: Boolean = false) {
        val st = _analysisState.value
        val ensuredTree = if (st.moveTree.isNotEmpty()) {
            st.moveTree
        } else if (st.game.moves.isNotEmpty()) {
            PgnTreeUtils.buildLinearTree(st.game.initialFen, st.game.moves)
        } else {
            _bannerMessage.value = "Carga o juega una partida para iniciar Autoplay TV."
            return
        }
        if (ensuredTree.isEmpty()) return
        stopAutoplay()
        if (st.isAnalyzing) stopAnalysis()
        val playlist = buildAutoplayPlaylist(ensuredTree)
        if (playlist.isEmpty()) return

        val startIdx = if (fromStart) {
            0
        } else {
            val curId = st.currentNodeId
            val foundIdx = if (curId != null) playlist.indexOfFirst { it.nodeId == curId && !it.isReturn } else -1
            if (foundIdx in 0 until playlist.lastIndex) foundIdx + 1 else 0
        }

        _analysisState.update {
            it.copy(
                moveTree = ensuredTree,
                isAutoplaying = true,
                autoplayBanner = "Modo TV iniciado...",
                autoplayArrow = null,
                autoplayIsVariation = false
            )
        }

        autoplayJob = viewModelScope.launch {
            for (i in startIdx until playlist.size) {
                val step = playlist[i]
                selectAnalysisNodeInternal(step.nodeId)
                val movedRecord = _analysisState.value.game.moves.lastOrNull()
                if (!step.isReturn && movedRecord != null) {
                    val snapStatus = _analysisState.value.game.snapshot.status
                    playSoundForMove(movedRecord.move, snapStatus)
                    val curNode = PgnTreeUtils.findNodeById(_analysisState.value.moveTree, step.nodeId)
                    val movedColor = if (curNode?.isWhiteMove == true) PieceColor.WHITE else PieceColor.BLACK
                    val preBoard = ChessBoard()
                    val pieceType = if (curNode != null && preBoard.loadFen(curNode.fenBefore)) {
                        preBoard.pieceAt(movedRecord.move.from)?.type
                    } else {
                        null
                    }
                    if (pieceType != null) {
                        maybeSpeakMoveForAnalysis(movedRecord.move, pieceType, movedColor, snapStatus)
                    }
                }
                _analysisState.update {
                    it.copy(
                        isAutoplaying = true,
                        autoplayBanner = step.banner,
                        autoplayArrow = step.arrow,
                        autoplayIsVariation = step.isVariation
                    )
                }
                val baseMs = settings.value.autoplayDelayMs.coerceIn(500, 4000)
                delay((baseMs * step.delayFactor).toLong().coerceAtLeast(250L))
            }
            _analysisState.update {
                it.copy(
                    isAutoplaying = false,
                    autoplayBanner = null,
                    autoplayArrow = null,
                    autoplayIsVariation = false
                )
            }
            _bannerMessage.value = "Autoplay TV finalizado."
        }
    }

    fun stopAutoplay() {
        autoplayJob?.cancel()
        autoplayJob = null
        voiceEngine.stop()
        if (_analysisState.value.isAutoplaying || _analysisState.value.autoplayBanner != null) {
            _analysisState.update {
                it.copy(
                    isAutoplaying = false,
                    autoplayBanner = null,
                    autoplayArrow = null,
                    autoplayIsVariation = false
                )
            }
        }
    }
    // endregion
    // endregion

    // region PGN Import & Dispatch (Small Room Library + Large 50MB+ Indexed DB)
    fun importPgnFromUri(uri: Uri) = viewModelScope.launch(Dispatchers.IO) {
        try {
            val (_, reportedSize) = largePgnRepo.resolveDisplayNameAndSize(uri)
            val isLargeOrUnknown = reportedSize < 0L || reportedSize >= 2L * 1024L * 1024L
            if (isLargeOrUnknown) {
                indexLargePgnUri(uri)
                return@launch
            }
            val content = app.contentResolver.openInputStream(uri)?.bufferedReader()?.use { it.readText() }
                ?: run {
                    _bannerMessage.value = "No se pudo leer el archivo PGN."
                    return@launch
                }
            importPgnText(content)
        } catch (e: Exception) {
            _bannerMessage.value = "Error leyendo PGN: ${e.message}"
        }
    }

    /**
     * Opens a small/medium PGN file (up to ~50 MB) specifically for reading/analysis with full
     * variations, comments, NAGs and [%eval] annotations — leaving the engine OFF.
     */
    fun openSmallPgnForReading(uri: Uri) = viewModelScope.launch(Dispatchers.IO) {
        try {
            val (displayName, reportedSize) = largePgnRepo.resolveDisplayNameAndSize(uri)
            if (reportedSize < 0L || reportedSize > 5L * 1024L * 1024L) {
                // Index safely on disk (supports up to 50MB+) and immediately open game #1 annotated
                withContext(Dispatchers.Main) { _isIndexingPgn.value = true; _pgnIndexProgress.value = "Abriendo PGN para lectura..." }
                val info = largePgnRepo.importFromUri(uri) { bytesRead, totalBytes, gamesFound ->
                    val frac = if (totalBytes > 0L) (bytesRead.toFloat() / totalBytes.toFloat()).coerceIn(0f, 1f) else 0f
                    _pgnIndexFraction.value = frac
                    _pgnIndexProgress.value = "Indexando lectura · $gamesFound partidas"
                }
                _largeDatabases.value = largePgnRepo.listDatabases()
                _activeLargeDb.value = info
                _activeLargeDbPageOffset.value = 0
                _pgnSearchQuery.value = ""
                _activeLargeDbPage.value = largePgnRepo.readSummariesPage(info, 0, LARGE_PGN_PAGE_SIZE)
                val firstRaw = largePgnRepo.readGameRaw(info, 0)
                val firstParsed = firstRaw?.let { PgnParser.parseAnnotatedSingle(it) }
                withContext(Dispatchers.Main) {
                    _isIndexingPgn.value = false
                    _pgnIndexProgress.value = null
                    _pgnIndexFraction.value = 0f
                    if (firstParsed != null) {
                        _activeLargeDbGameIndex.value = 0
                        stopAnalysis()
                        loadParsedGameIntoAnalysis(firstParsed, startAtEnd = false, prefix = "Lectura '$displayName' #1")
                        _activeTab.value = AppTab.ANALYSIS
                    } else {
                        _bannerMessage.value = "Base indexada (${info.gameCount} partidas)."
                    }
                }
                return@launch
            }

            val content = app.contentResolver.openInputStream(uri)?.bufferedReader()?.use { it.readText() }
                ?: run {
                    _bannerMessage.value = "No se pudo leer el archivo PGN."
                    return@launch
                }
            val parsedGames = PgnParser.parseMultiple(content, parseAnnotations = true)
            if (parsedGames.isEmpty()) {
                _bannerMessage.value = "No se encontraron partidas válidas en el archivo PGN."
                return@launch
            }
            // Save up to 25 games from small files into the Room library so user keeps them
            parsedGames.take(25).forEach { repository.savePgnGame(it) }
            val first = parsedGames.first()
            withContext(Dispatchers.Main) {
                stopAnalysis()
                loadParsedGameIntoAnalysis(first, startAtEnd = false, prefix = "Lectura PGN")
                _activeTab.value = AppTab.ANALYSIS
                if (parsedGames.size > 1) {
                    _bannerMessage.value = "Abierta partida 1/${parsedGames.size} en modo lectura (con variantes y comentarios)."
                }
            }
        } catch (e: Exception) {
            _isIndexingPgn.value = false
            _pgnIndexProgress.value = null
            _bannerMessage.value = "Error abriendo PGN de lectura: ${e.message}"
        }
    }

    fun indexLargePgnUri(uri: Uri) = viewModelScope.launch(Dispatchers.IO) {
        if (_isIndexingPgn.value) return@launch
        _isIndexingPgn.value = true
        _pgnIndexFraction.value = 0f
        _pgnIndexProgress.value = "Preparando índice rápido..."
        try {
            val info = largePgnRepo.importFromUri(uri) { bytesRead, totalBytes, gamesFound ->
                val frac = if (totalBytes > 0L) (bytesRead.toFloat() / totalBytes.toFloat()).coerceIn(0f, 1f) else 0f
                _pgnIndexFraction.value = frac
                val readStr = LargePgnRepository.formatFileSize(bytesRead)
                val totalStr = if (totalBytes > 0L) " / ${LargePgnRepository.formatFileSize(totalBytes)}" else ""
                _pgnIndexProgress.value = "Indexando $readStr$totalStr · $gamesFound partidas"
            }
            val updatedList = largePgnRepo.listDatabases()
            _largeDatabases.value = updatedList
            _activeLargeDb.value = info
            _activeLargeDbPageOffset.value = 0
            _pgnSearchQuery.value = ""
            _activeLargeDbPage.value = largePgnRepo.readSummariesPage(info, 0, LARGE_PGN_PAGE_SIZE)
            _bannerMessage.value = "Base PGN lista: ${info.gameCount} partidas (${LargePgnRepository.formatFileSize(info.fileSizeBytes)})."
        } catch (e: Exception) {
            _bannerMessage.value = "Error indexando PGN: ${e.message}"
        } finally {
            _isIndexingPgn.value = false
            _pgnIndexProgress.value = null
            _pgnIndexFraction.value = 0f
        }
    }

    fun selectLargePgnDb(db: LargePgnDatabaseInfo) = viewModelScope.launch(Dispatchers.IO) {
        _activeLargeDb.value = db
        _activeLargeDbPageOffset.value = 0
        _pgnSearchQuery.value = ""
        _activeLargeDbPage.value = largePgnRepo.readSummariesPage(db, 0, LARGE_PGN_PAGE_SIZE)
    }

    fun deleteLargePgnDb(id: String) = viewModelScope.launch(Dispatchers.IO) {
        largePgnRepo.deleteDatabase(id)
        val remaining = largePgnRepo.listDatabases()
        _largeDatabases.value = remaining
        if (_activeLargeDb.value?.id == id) {
            val next = remaining.firstOrNull()
            _activeLargeDb.value = next
            _activeLargeDbGameIndex.value = null
            _activeLargeDbPageOffset.value = 0
            _pgnSearchQuery.value = ""
            _activeLargeDbPage.value = if (next != null) {
                largePgnRepo.readSummariesPage(next, 0, LARGE_PGN_PAGE_SIZE)
            } else emptyList()
        }
        _bannerMessage.value = "Base PGN eliminada."
    }

    fun applyPieceFilter(filter: PieceMaterialFilter) {
        _pieceFilter.value = filter
        val db = _activeLargeDb.value ?: return
        pgnSearchJob?.cancel()
        pgnSearchJob = viewModelScope.launch(Dispatchers.IO) {
            _isSearchingLargePgn.value = true
            try {
                val query = _pgnSearchQuery.value
                _activeLargeDbPage.value = if (query.isBlank() && !filter.isActive) {
                    largePgnRepo.readSummariesPage(db, _activeLargeDbPageOffset.value, LARGE_PGN_PAGE_SIZE)
                } else {
                    largePgnRepo.searchGames(db, query, filter, 50)
                }
                if (filter.isActive) {
                    val count = _activeLargeDbPage.value.size
                    _bannerMessage.value = if (count == 0) {
                        "Sin partidas con filtro ${filter.shortSummary()}."
                    } else {
                        "Filtro activo (${filter.shortSummary()}): $count resultados mostrados."
                    }
                } else {
                    _bannerMessage.value = "Filtro de piezas limpiado."
                }
            } finally {
                _isSearchingLargePgn.value = false
            }
        }
    }

    fun clearPieceFilter() {
        applyPieceFilter(PieceMaterialFilter.EMPTY)
    }

    fun loadLargePgnPage(offset: Int) = viewModelScope.launch(Dispatchers.IO) {
        val db = _activeLargeDb.value ?: return@launch
        val safeOffset = offset.coerceIn(0, (db.gameCount - 1).coerceAtLeast(0))
        _activeLargeDbPageOffset.value = safeOffset
        _pgnSearchQuery.value = ""
        _pieceFilter.value = PieceMaterialFilter.EMPTY
        _activeLargeDbPage.value = largePgnRepo.readSummariesPage(db, safeOffset, LARGE_PGN_PAGE_SIZE)
    }

    fun searchLargePgn(query: String) {
        _pgnSearchQuery.value = query
        pgnSearchJob?.cancel()
        val db = _activeLargeDb.value ?: return
        val filter = _pieceFilter.value
        pgnSearchJob = viewModelScope.launch(Dispatchers.IO) {
            delay(280L)
            _isSearchingLargePgn.value = true
            try {
                _activeLargeDbPage.value = if (query.isBlank() && !filter.isActive) {
                    largePgnRepo.readSummariesPage(db, _activeLargeDbPageOffset.value, LARGE_PGN_PAGE_SIZE)
                } else {
                    largePgnRepo.searchGames(db, query, filter, 50)
                }
            } finally {
                _isSearchingLargePgn.value = false
            }
        }
    }

    fun loadLargePgnGame(index: Int, targetTab: AppTab) = viewModelScope.launch(Dispatchers.IO) {
        val db = _activeLargeDb.value ?: return@launch
        val safeIdx = index.coerceIn(0, (db.gameCount - 1).coerceAtLeast(0))
        val raw = largePgnRepo.readGameRaw(db, safeIdx)
        if (raw == null) {
            _bannerMessage.value = "No se pudo leer la partida #${safeIdx + 1}."
            return@launch
        }
        val parsed = if (targetTab == AppTab.ANALYSIS) {
            PgnParser.parseAnnotatedSingle(raw)
        } else {
            PgnParser.parseSingle(raw)
        }
        if (parsed == null) {
            _bannerMessage.value = "Partida #${safeIdx + 1} sin jugadas ni cabecera válida."
            return@launch
        }
        val session = buildGameSessionFromPgn(parsed, startAtEnd = false)
        withContext(Dispatchers.Main) {
            _activeLargeDbGameIndex.value = safeIdx
            dispatchSessionToTab(session, parsed, targetTab, "#${safeIdx + 1}")
        }
    }

    fun loadRandomGameFromLargeDb(targetTab: AppTab = _activeTab.value) = viewModelScope.launch(Dispatchers.IO) {
        val db = _activeLargeDb.value ?: run {
            _bannerMessage.value = "Carga primero una base PGN grande en la pestaña PGN."
            return@launch
        }
        if (db.gameCount <= 0) return@launch
        val prev = _activeLargeDbGameIndex.value
        val filter = _pieceFilter.value
        val dest = if (targetTab == AppTab.PLAY || targetTab == AppTab.ARENA || targetTab == AppTab.ANALYSIS) {
            targetTab
        } else AppTab.ANALYSIS

        var loadedParsed: ParsedPgnGame? = null
        var chosenIdx: Int? = null
        for (attempt in 0 until 4) {
            val candidate = largePgnRepo.findRandomMatchingIndex(db, filter, if (attempt == 0) prev else chosenIdx)
            if (candidate == null) break
            val raw = largePgnRepo.readGameRaw(db, candidate)
            val parsed = raw?.let {
                if (dest == AppTab.ANALYSIS) PgnParser.parseAnnotatedSingle(it) else PgnParser.parseSingle(it)
            }
            if (parsed != null) {
                loadedParsed = parsed
                chosenIdx = candidate
                break
            }
            chosenIdx = candidate
        }
        val parsed = loadedParsed ?: run {
            _bannerMessage.value = if (filter.isActive) {
                "No se encontraron partidas que cumplan el filtro ${filter.shortSummary()}."
            } else {
                "No se encontró una partida válida al azar."
            }
            return@launch
        }
        val finalIdx = chosenIdx ?: 0
        val session = buildGameSessionFromPgn(parsed, startAtEnd = false)
        withContext(Dispatchers.Main) {
            _activeLargeDbGameIndex.value = finalIdx
            val tag = if (filter.isActive) "Azar [${filter.shortSummary()}] #${finalIdx + 1}" else "Azar #${finalIdx + 1}"
            dispatchSessionToTab(session, parsed, dest, tag)
        }
    }

    private fun dispatchSessionToTab(
        session: GameSessionState,
        parsed: ParsedPgnGame,
        targetTab: AppTab,
        prefix: String
    ) {
        when (targetTab) {
            AppTab.PLAY -> {
                playEngineJob?.cancel()
                playHintJob?.cancel()
                cancelPlayerTimer()
                val limit = settings.value.playerMoveTimeSec
                _playState.value = PlayModeUiState(
                    game = session,
                    playerColor = session.snapshot.sideToMove,
                    playerRemainingSec = limit
                )
                resetAndStartPlayerTimer()
                _bannerMessage.value = "$prefix · ${parsed.white} vs ${parsed.black} (${parsed.sanMoves.size} m. jug.)"
            }
            AppTab.ARENA -> {
                stopArenaMatch()
                _arenaState.update {
                    it.copy(
                        game = session,
                        whiteInfo = null,
                        blackInfo = null,
                        startFromLoadedFen = true,
                        statusBanner = "$prefix: ${parsed.white} vs ${parsed.black}"
                    )
                }
                _bannerMessage.value = "$prefix · ${parsed.white} vs ${parsed.black} (${parsed.sanMoves.size} m. jug.)"
            }
            AppTab.ANALYSIS -> {
                stopAnalysis()
                val openAtStart = settings.value.pgnReaderMode || parsed.hasAnnotations || session.currentPly == 0
                loadParsedGameIntoAnalysis(parsed, startAtEnd = !openAtStart, prefix = prefix)
            }
            else -> Unit
        }
        _activeTab.value = targetTab
    }

    private fun loadParsedGameIntoAnalysis(
        parsed: ParsedPgnGame,
        startAtEnd: Boolean,
        prefix: String
    ) {
        stopAutoplay()
        val tree = parsed.moveTree.ifEmpty {
            val linearSession = buildGameSessionFromPgn(parsed, startAtEnd = true)
            PgnTreeUtils.buildLinearTree(linearSession.initialFen, linearSession.moves)
        }
        val mainNodes = PgnTreeUtils.extractMainLine(tree)
        val mainRecords = mainNodes.map { it.toMoveRecord() }
        val targetPly = if (startAtEnd) mainRecords.size else 0
        val board = ChessBoard()
        if (!board.loadFen(parsed.initialFen)) board.reset()
        val normInitialFen = board.toFen()
        mainNodes.take(targetPly).forEach { board.makeMove(it.move) }
        val targetNodeId = mainNodes.getOrNull(targetPly - 1)?.id
        val stats = PgnTreeUtils.computeStats(tree)
        val isBrenerBlack = parsed.black.contains("brenerjog", ignoreCase = true) &&
            !parsed.white.contains("brenerjog", ignoreCase = true)

        _analysisState.update {
            it.copy(
                game = GameSessionState(
                    initialFen = normInitialFen,
                    snapshot = board.snapshot(mainNodes.getOrNull(targetPly - 1)?.move),
                    moves = mainRecords,
                    currentPly = targetPly,
                    flipped = isBrenerBlack,
                    title = "${parsed.white} vs ${parsed.black}"
                ),
                lines = emptyList(),
                mainLineMoves = mainRecords,
                branchFromPly = null,
                moveTree = tree,
                currentNodeId = targetNodeId,
                rootComment = parsed.rootComment,
                rootEvalCpWhite = parsed.rootEvalCpWhite,
                rootMateWhite = parsed.rootMateWhite,
                rootDepth = parsed.rootDepth,
                whitePlayerName = parsed.white,
                blackPlayerName = parsed.black,
                pgnResult = parsed.result.ifBlank { "*" }
            )
        }
        val extra = buildList {
            if (stats.variationCount > 0) add("${stats.variationCount} var.")
            if (stats.commentCount > 0) add("${stats.commentCount} com.")
            if (stats.evalCount > 0) add("${stats.evalCount} eval.")
        }
        val extraStr = if (extra.isNotEmpty()) " · ${extra.joinToString(", ")}" else ""
        val povHint = when {
            isBrenerBlack -> " · Vista: Brenerjog (Rojas)"
            parsed.white.contains("brenerjog", ignoreCase = true) &&
                !parsed.black.contains("brenerjog", ignoreCase = true) -> " · Vista: Brenerjog (Blancas)"
            else -> ""
        }
        _bannerMessage.value = "$prefix · ${parsed.white} vs ${parsed.black} (${mainRecords.size} m. jug.$extraStr)$povHint"
    }

    fun importPgnText(rawText: String) = viewModelScope.launch(Dispatchers.IO) {
        val games = PgnParser.parseMultiple(rawText, parseAnnotations = true)
        if (games.isEmpty()) {
            _bannerMessage.value = "No se encontraron partidas válidas en el texto PGN."
            return@launch
        }
        games.forEach { repository.savePgnGame(it) }
        _bannerMessage.value = if (games.size == 1) {
            "1 partida PGN importada: ${games.first().white} vs ${games.first().black}"
        } else {
            "${games.size} partidas PGN importadas."
        }
    }

    fun deletePgnGame(id: Long) = viewModelScope.launch { repository.deletePgnGame(id) }

    fun loadPgnIntoMode(entity: SavedPgnEntity, targetTab: AppTab) {
        val parsed = if (targetTab == AppTab.ANALYSIS) {
            PgnParser.parseAnnotatedSingle(entity.rawPgn)
        } else {
            PgnParser.parseSingle(entity.rawPgn)
        } ?: return
        val session = buildGameSessionFromPgn(parsed, startAtEnd = targetTab != AppTab.ANALYSIS && !settings.value.pgnReaderMode)
        dispatchSessionToTab(session, parsed, targetTab, "Cargada '${parsed.event}'")
    }

    /**
     * Exports all saved PGN library games and/or all UCI duel history records into a single .pgn file
     * so users can load their own games as a database for random position training.
     */
    fun exportPgnBundleToUri(uri: Uri, includeLibrary: Boolean, includeMatches: Boolean) = viewModelScope.launch(Dispatchers.IO) {
        try {
            val blocks = mutableListOf<String>()
            var libCount = 0
            var matchCount = 0
            if (includeLibrary) {
                val allSaved = repository.getAllPgnGames()
                for (g in allSaved) {
                    if (g.rawPgn.isNotBlank()) {
                        blocks.add(g.rawPgn.trim())
                        libCount++
                    }
                }
            }
            if (includeMatches) {
                val allMatches = repository.getAllMatchRecords()
                for (m in allMatches) {
                    if (m.rawPgn.isNotBlank()) {
                        blocks.add(m.rawPgn.trim())
                        matchCount++
                    }
                }
            }
            if (blocks.isEmpty()) {
                _bannerMessage.value = "No hay partidas guardadas para exportar."
                return@launch
            }
            val payload = blocks.joinToString("\n\n") + "\n"
            val out = app.contentResolver.openOutputStream(uri)
            if (out == null) {
                _bannerMessage.value = "No se pudo crear el archivo PGN en esa ubicación."
                return@launch
            }
            out.bufferedWriter(Charsets.UTF_8).use { it.write(payload) }
            val parts = buildList {
                if (libCount > 0) add("$libCount biblioteca")
                if (matchCount > 0) add("$matchCount duelos")
            }
            _bannerMessage.value = "Exportadas ${blocks.size} partidas a PGN (${parts.joinToString(" + ")})."
        } catch (e: Exception) {
            _bannerMessage.value = "Error exportando historial PGN: ${e.message}"
        }
    }

    private fun buildGameSessionFromPgn(parsed: ParsedPgnGame, startAtEnd: Boolean = true): GameSessionState {
        val board = ChessBoard()
        if (!board.loadFen(parsed.initialFen)) board.reset()
        val initialFen = board.toFen()
        val startSnapshot = board.snapshot()
        val mainNodes = PgnTreeUtils.extractMainLine(parsed.moveTree)
        val records = if (mainNodes.isNotEmpty()) {
            mainNodes.map { it.toMoveRecord() }
        } else {
            val tmp = mutableListOf<MoveRecord>()
            for (uci in parsed.uciMoves) {
                val mv = board.moveFromUci(uci) ?: break
                val san = board.toSan(mv)
                board.makeMove(mv)
                tmp.add(MoveRecord(mv, san, mv.toUci(), board.toFen()))
            }
            tmp
        }
        val targetPly = if (startAtEnd) records.size else 0
        val targetBoard = rebuildBoard(initialFen, records.take(targetPly))
        val targetSnapshot = if (startAtEnd) targetBoard.snapshot(records.lastOrNull()?.move) else startSnapshot
        return GameSessionState(
            initialFen = initialFen,
            snapshot = targetSnapshot,
            moves = records,
            currentPly = targetPly,
            title = "${parsed.white} vs ${parsed.black}"
        )
    }

    companion object {
        const val LARGE_PGN_PAGE_SIZE = 40
    }
    // endregion

    // region Engine Manager
    fun installEngineFromUri(uri: Uri) {
        viewModelScope.launch {
            _isInstallingEngine.value = true
            val result = EngineInstaller.importFromUri(app, uri)
            if (result.profile != null) {
                repository.saveEngine(result.profile)
                logConsole(result.profile.name, ConsoleDirection.SYS, result.message)
            }
            _bannerMessage.value = result.message
            _isInstallingEngine.value = false
        }
    }

    fun scanOexEngines() {
        viewModelScope.launch {
            _isInstallingEngine.value = true
            val found = withContext(Dispatchers.IO) { EngineInstaller.scanInstalledOexEngines(app) }
            if (found.isEmpty()) {
                _bannerMessage.value = "No se detectaron APKs OEX (Stockfish/etc.) instalados en este dispositivo."
            } else {
                found.forEach { repository.saveEngine(it) }
                _bannerMessage.value = "Se detectaron ${found.size} motores OEX."
            }
            _isInstallingEngine.value = false
        }
    }

    fun probeEngineOptions(profile: EngineProfile) {
        if (profile.isBuiltIn) return
        val active = sessionCache[profile.id] as? ExternalUciEngine
        if (active != null && active.discoveredOptionDefs.isNotEmpty()) {
            _engineOptionDefs.update { it + (profile.id to active.discoveredOptionDefs.toList()) }
            return
        }
        if (_isProbingOptions.value) return
        viewModelScope.launch {
            _isProbingOptions.value = true
            try {
                val defs = ExternalUciEngine.probeOptions(profile) { d, m -> logConsole(profile.name, d, m) }
                if (defs.isNotEmpty()) {
                    _engineOptionDefs.update { it + (profile.id to defs) }
                } else {
                    _bannerMessage.value = "No se detectaron opciones UCI extra para ${profile.name}."
                }
            } finally {
                _isProbingOptions.value = false
            }
        }
    }

    fun updateEngineConfig(updated: EngineProfile) {
        viewModelScope.launch {
            repository.saveEngine(updated)
            sessionCache[updated.id]?.applyOptions(updated) { d, m -> logConsole(updated.name, d, m) }
            _bannerMessage.value = "Configuración UCI guardada para ${updated.name}."
        }
    }

    fun deleteEngine(profile: EngineProfile) {
        if (profile.isBuiltIn) return
        viewModelScope.launch {
            sessionCache.remove(profile.id)?.shutdown()
            repository.deleteEngine(profile.id)
            _bannerMessage.value = "Motor '${profile.name}' eliminado."
        }
    }

    fun clearMatchRecords() = viewModelScope.launch { repository.clearMatches() }
    // endregion

    // region Helpers
    private fun rebuildBoard(initialFen: String, moves: List<MoveRecord>): ChessBoard {
        val board = ChessBoard()
        if (!board.loadFen(initialFen)) board.reset()
        moves.forEach { board.makeMove(it.move) }
        return board
    }

    private fun playSoundForMove(move: ChessMove, status: GameStatus) {
        when {
            status.isOver -> sound.playGameOver()
            status == GameStatus.CHECK -> sound.playCheck()
            move.promotion != null -> sound.playPromotion()
            move.isCastleKingSide || move.isCastleQueenSide -> sound.playCastle()
            move.isCapture -> sound.playCapture()
            else -> sound.playMove()
        }
    }

    private fun maybeSpeakMoveForPlay(move: ChessMove, pieceType: PieceType, color: PieceColor, statusAfter: GameStatus) {
        val s = settings.value
        if (!s.pieceVoicesEnabled) return
        val filter = VoiceTeamFilter.fromId(s.voiceTeamFilter)
        val allow = when (filter) {
            VoiceTeamFilter.AMBOS_BANDOS -> true
            VoiceTeamFilter.SOLO_MI_LADO, VoiceTeamFilter.LADO_GANADOR -> color == _playState.value.playerColor
        }
        if (allow) voiceEngine.speakMove(pieceType, VoiceEventContext.fromMove(move, statusAfter))
    }

    private fun maybeSpeakMoveForArena(move: ChessMove, pieceType: PieceType, color: PieceColor, statusAfter: GameStatus) {
        val s = settings.value
        if (!s.pieceVoicesEnabled) return
        val filter = VoiceTeamFilter.fromId(s.voiceTeamFilter)
        val chosenColor = if (s.voiceEngineSide.equals("BLACK", ignoreCase = true)) PieceColor.BLACK else PieceColor.WHITE
        val allow = when (filter) {
            VoiceTeamFilter.AMBOS_BANDOS -> true
            VoiceTeamFilter.SOLO_MI_LADO -> color == chosenColor
            VoiceTeamFilter.LADO_GANADOR -> when (statusAfter) {
                GameStatus.CHECKMATE_WHITE_WINS -> color == PieceColor.WHITE
                GameStatus.CHECKMATE_BLACK_WINS -> color == PieceColor.BLACK
                else -> color == chosenColor
            }
        }
        if (allow) voiceEngine.speakMove(pieceType, VoiceEventContext.fromMove(move, statusAfter))
    }

    private fun maybeSpeakMoveForAnalysis(move: ChessMove, pieceType: PieceType, color: PieceColor, statusAfter: GameStatus) {
        val s = settings.value
        if (!s.pieceVoicesEnabled) return
        val st = _analysisState.value
        val filter = VoiceTeamFilter.fromId(s.voiceTeamFilter)
        val allow = when (filter) {
            VoiceTeamFilter.AMBOS_BANDOS -> true
            VoiceTeamFilter.LADO_GANADOR -> when (st.pgnResult.trim()) {
                "1-0" -> color == PieceColor.WHITE
                "0-1" -> color == PieceColor.BLACK
                else -> true // Tablas o partida abierta: ambos bandos para disfrutar el juego completo
            }
            VoiceTeamFilter.SOLO_MI_LADO -> {
                val target = resolveAnalysisTargetColor(st.whitePlayerName, st.blackPlayerName)
                    ?: if (st.game.flipped) PieceColor.BLACK else PieceColor.WHITE
                color == target
            }
        }
        if (allow) voiceEngine.speakMove(pieceType, VoiceEventContext.fromMove(move, statusAfter))
    }

    fun buildPgnForSession(
        event: String,
        white: String,
        black: String,
        game: GameSessionState,
        resignResult: String? = null
    ): String {
        val result = when {
            resignResult != null && resignResult.contains("1-0") -> "1-0"
            resignResult != null && resignResult.contains("0-1") -> "0-1"
            game.snapshot.status == GameStatus.CHECKMATE_WHITE_WINS -> "1-0"
            game.snapshot.status == GameStatus.CHECKMATE_BLACK_WINS -> "0-1"
            game.snapshot.status.isOver -> "1/2-1/2"
            else -> "*"
        }
        val today = SimpleDateFormat("yyyy.MM.dd", Locale.US).format(Date())
        return PgnParser.exportPgn(
            event = event,
            white = white,
            black = black,
            result = result,
            initialFen = game.initialFen,
            sanMoves = game.moves.map { it.san },
            date = today
        )
    }

    // region Capture Ghost & Autosave Recovery ("papelera momentánea")
    private fun captureGhostFor(boardBefore: ChessBoard, move: ChessMove): CaptureGhost? {
        if (!move.isCapture && !move.isEnPassant) return null
        val capturedSq = if (move.isEnPassant) {
            squareIndex(move.toFile, move.fromRank)
        } else {
            move.to
        }
        val capturedPiece = boardBefore.pieceAt(capturedSq) ?: return null
        return CaptureGhost(
            piece = capturedPiece,
            square = capturedSq,
            id = captureGhostSeq.getAndIncrement()
        )
    }

    private fun startAutosaveLoop() {
        autosaveJob?.cancel()
        autosaveJob = viewModelScope.launch(Dispatchers.IO) {
            while (true) {
                delay(10_000L)
                saveActiveSessionNow(force = false)
            }
        }
    }

    private fun saveActiveSessionNow(force: Boolean = false) {
        val snap = buildRecoverySnapshot()
        if (snap == null) {
            // Do not wipe a fresh restore before user interacts, only wipe when no active unfinished game exists
            return
        }
        recovery.save(snap, force = force)
    }

    private fun buildRecoverySnapshot(): RecoverySnapshot? {
        val play = _playState.value
        val arena = _arenaState.value
        val analysis = _analysisState.value
        val playActive = !play.game.snapshot.status.isOver && play.resignResult == null && play.timeoutResult == null &&
            (play.game.moves.isNotEmpty() || play.game.initialFen != ChessBoard.STARTING_FEN)
        val arenaActive = !arena.game.snapshot.status.isOver &&
            (arena.game.moves.isNotEmpty() || arena.game.initialFen != ChessBoard.STARTING_FEN)
        val analysisActive = analysis.game.moves.isNotEmpty() || analysis.game.initialFen != ChessBoard.STARTING_FEN

        return when (_activeTab.value) {
            AppTab.ARENA -> when {
                arenaActive -> RecoverySnapshot(
                    mode = "ARENA",
                    initialFen = arena.game.initialFen,
                    uciMoves = arena.game.moves.map { it.uci },
                    currentPly = arena.game.currentPly,
                    title = arena.game.title,
                    playerColor = "WHITE",
                    flipped = arena.game.flipped
                )
                playActive -> RecoverySnapshot(
                    mode = "PLAY",
                    initialFen = play.game.initialFen,
                    uciMoves = play.game.moves.map { it.uci },
                    currentPly = play.game.currentPly,
                    title = play.game.title,
                    playerColor = play.playerColor.name,
                    flipped = play.game.flipped
                )
                else -> null
            }
            AppTab.PLAY -> when {
                playActive -> RecoverySnapshot(
                    mode = "PLAY",
                    initialFen = play.game.initialFen,
                    uciMoves = play.game.moves.map { it.uci },
                    currentPly = play.game.currentPly,
                    title = play.game.title,
                    playerColor = play.playerColor.name,
                    flipped = play.game.flipped
                )
                arenaActive -> RecoverySnapshot(
                    mode = "ARENA",
                    initialFen = arena.game.initialFen,
                    uciMoves = arena.game.moves.map { it.uci },
                    currentPly = arena.game.currentPly,
                    title = arena.game.title,
                    playerColor = "WHITE",
                    flipped = arena.game.flipped
                )
                else -> null
            }
            AppTab.ANALYSIS -> when {
                analysisActive -> RecoverySnapshot(
                    mode = "ANALYSIS",
                    initialFen = analysis.game.initialFen,
                    uciMoves = analysis.game.moves.map { it.uci },
                    currentPly = analysis.game.currentPly,
                    title = analysis.game.title,
                    playerColor = "WHITE",
                    flipped = analysis.game.flipped,
                    mainLineUci = analysis.mainLineMoves.map { it.uci },
                    branchFromPly = analysis.branchFromPly
                )
                arenaActive -> RecoverySnapshot(
                    mode = "ARENA",
                    initialFen = arena.game.initialFen,
                    uciMoves = arena.game.moves.map { it.uci },
                    currentPly = arena.game.currentPly,
                    title = arena.game.title,
                    playerColor = "WHITE",
                    flipped = arena.game.flipped
                )
                playActive -> RecoverySnapshot(
                    mode = "PLAY",
                    initialFen = play.game.initialFen,
                    uciMoves = play.game.moves.map { it.uci },
                    currentPly = play.game.currentPly,
                    title = play.game.title,
                    playerColor = play.playerColor.name,
                    flipped = play.game.flipped
                )
                else -> null
            }
            else -> when {
                arenaActive -> RecoverySnapshot(
                    mode = "ARENA",
                    initialFen = arena.game.initialFen,
                    uciMoves = arena.game.moves.map { it.uci },
                    currentPly = arena.game.currentPly,
                    title = arena.game.title,
                    playerColor = "WHITE",
                    flipped = arena.game.flipped
                )
                playActive -> RecoverySnapshot(
                    mode = "PLAY",
                    initialFen = play.game.initialFen,
                    uciMoves = play.game.moves.map { it.uci },
                    currentPly = play.game.currentPly,
                    title = play.game.title,
                    playerColor = play.playerColor.name,
                    flipped = play.game.flipped
                )
                else -> null
            }
        }
    }

    private fun restoreActiveSessionIfAny() {
        val saved = recovery.load() ?: return
        val session = rebuildSessionFromUci(saved.initialFen, saved.uciMoves, saved.currentPly, saved.title, saved.flipped)
        if (session.moves.isEmpty() && session.initialFen == ChessBoard.STARTING_FEN) {
            recovery.clear()
            return
        }
        when (saved.mode) {
            "ARENA" -> {
                _arenaState.value = ArenaModeUiState(
                    game = session,
                    isRunning = false,
                    isPaused = session.moves.isNotEmpty(),
                    statusBanner = "Partida recuperada (${session.moves.size} m. jug.) · Pulsa Reanudar"
                )
                _activeTab.value = AppTab.ARENA
                _bannerMessage.value = "Duelo recuperado automáticamente (${session.moves.size} m. jug.). Pulsa Reanudar."
            }
            "PLAY" -> {
                val pColor = if (saved.playerColor == "BLACK") PieceColor.BLACK else PieceColor.WHITE
                _playState.value = PlayModeUiState(
                    game = session,
                    playerColor = pColor,
                    playerRemainingSec = settings.value.playerMoveTimeSec
                )
                _activeTab.value = AppTab.PLAY
                _bannerMessage.value = "Partida recuperada automáticamente (${session.moves.size} m. jug.)."
            }
            "ANALYSIS" -> {
                val mainMoves = if (saved.mainLineUci.isNotEmpty()) {
                    rebuildSessionFromUci(saved.initialFen, saved.mainLineUci, saved.mainLineUci.size, saved.title, saved.flipped).moves
                } else {
                    session.moves
                }
                val tree = PgnTreeUtils.buildLinearTree(session.initialFen, mainMoves)
                val treeMain = PgnTreeUtils.extractMainLine(tree)
                val mainRecords = if (treeMain.isNotEmpty()) treeMain.map { it.toMoveRecord() } else mainMoves
                val restoredNodeId = treeMain.getOrNull(session.currentPly - 1)?.id
                _analysisState.value = AnalysisModeUiState(
                    game = session.copy(moves = mainRecords.take(session.moves.size).ifEmpty { session.moves }),
                    mainLineMoves = mainRecords,
                    branchFromPly = saved.branchFromPly?.takeIf { it <= mainRecords.size },
                    moveTree = tree,
                    currentNodeId = restoredNodeId
                )
                _activeTab.value = AppTab.ANALYSIS
                _bannerMessage.value = "Análisis recuperado automáticamente (${session.moves.size} m. jug.)."
            }
        }
    }

    private fun rebuildSessionFromUci(
        initialFen: String,
        uciMoves: List<String>,
        targetPly: Int,
        title: String,
        flipped: Boolean
    ): GameSessionState {
        val board = ChessBoard()
        if (!board.loadFen(initialFen)) board.reset()
        val normFen = board.toFen()
        val records = mutableListOf<MoveRecord>()
        for (uci in uciMoves) {
            val mv = board.moveFromUci(uci) ?: break
            val san = board.toSan(mv)
            board.makeMove(mv)
            records.add(MoveRecord(mv, san, mv.toUci(), board.toFen()))
        }
        val safePly = targetPly.coerceIn(0, records.size)
        val snapBoard = rebuildBoard(normFen, records.take(safePly))
        return GameSessionState(
            initialFen = normFen,
            snapshot = snapBoard.snapshot(records.getOrNull(safePly - 1)?.move),
            moves = records,
            currentPly = safePly,
            flipped = flipped,
            title = title
        )
    }

    override fun onCleared() {
        super.onCleared()
        saveActiveSessionNow(force = true)
        autosaveJob?.cancel()
        stopAutoplay()
        voiceEngine.stop()
        cancelPlayerTimer()
        sound.setForeground(false)
        sessionCache.values.forEach { it.shutdown() }
        sessionCache.clear()
    }
    // endregion
}
