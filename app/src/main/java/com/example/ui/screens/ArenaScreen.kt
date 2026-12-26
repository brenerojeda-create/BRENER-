package com.example.ui.screens

import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ContentPaste
import androidx.compose.material.icons.filled.Description
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.SkipNext
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material.icons.filled.SwapHoriz
import androidx.compose.material.icons.filled.SwapVert
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.chess.PieceColor
import com.example.data.LargePgnDatabaseInfo
import com.example.data.MatchRecordEntity
import com.example.data.UserSettings
import com.example.engine.EngineProfile
import com.example.ui.ArenaModeUiState
import com.example.ui.components.EvalHistoryGraph
import com.example.ui.components.FenPasteDialog
import com.example.ui.components.HorizontalEvalBar
import com.example.ui.components.LargePgnRandomStrip
import com.example.ui.components.MatchPgnDialog
import com.example.ui.components.MoveListStrip
import com.example.ui.components.NeonChessBoard
import com.example.ui.components.RealTimeStatsPanel
import com.example.ui.theme.JetBrainsMonoFamily
import com.example.ui.theme.LocalBoardTheme
import com.example.ui.theme.NeonAmber
import com.example.ui.theme.NeonCyan
import com.example.ui.theme.NeonEmerald
import com.example.ui.theme.NeonViolet
import com.example.ui.theme.Obsidian700
import com.example.ui.theme.Obsidian800
import com.example.ui.theme.Obsidian850
import com.example.ui.theme.Obsidian900
import com.example.ui.theme.Obsidian950
import com.example.ui.theme.TextMuted
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary

@Composable
fun ArenaScreen(
    state: ArenaModeUiState,
    engines: List<EngineProfile>,
    whiteEngine: EngineProfile?,
    blackEngine: EngineProfile?,
    recentMatches: List<MatchRecordEntity>,
    settings: UserSettings,
    onSelectWhiteEngine: (String) -> Unit,
    onSelectBlackEngine: (String) -> Unit,
    onSwapEngines: () -> Unit,
    onStartOrResume: () -> Unit,
    onPause: () -> Unit,
    onStop: () -> Unit,
    onStep: () -> Unit,
    onReset: () -> Unit,
    onFlip: () -> Unit,
    onSelectPly: (Int) -> Unit,
    onMoveTimeChange: (Int) -> Unit,
    onLoadFen: (String) -> Unit,
    onSaveMatchToLibrary: (MatchRecordEntity) -> Unit,
    onAnalyzeMatch: (MatchRecordEntity) -> Unit,
    onExportMatchesPgn: (Uri) -> Unit = {},
    activeLargeDb: LargePgnDatabaseInfo? = null,
    activeLargeDbIndex: Int? = null,
    activeFilterSummary: String = "",
    onNextRandomGame: () -> Unit = {},
    modifier: Modifier = Modifier
) {
    val boardTheme = LocalBoardTheme.current
    var showFenDialog by remember { mutableStateOf(false) }
    var selectedMatch by remember { mutableStateOf<MatchRecordEntity?>(null) }
    val exportMatchesLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("application/x-chess-pgn")
    ) { uri ->
        if (uri != null) onExportMatchesPgn(uri)
    }

    Box(
        modifier = modifier.fillMaxSize(),
        contentAlignment = Alignment.TopCenter
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 640.dp)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 12.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            // Engine vs Engine Matchup Selector Card
            Surface(
                color = Obsidian850,
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .border(1.dp, Obsidian700, RoundedCornerShape(14.dp))
            ) {
                Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        EngineDropdownPill(
                            label = "CLARAS",
                            selected = whiteEngine,
                            engines = engines,
                            accent = NeonCyan,
                            onSelect = onSelectWhiteEngine,
                            modifier = Modifier.weight(1f)
                        )
                        Surface(
                            color = Obsidian800,
                            shape = RoundedCornerShape(10.dp),
                            modifier = Modifier
                                .size(48.dp)
                                .border(1.dp, Obsidian700, RoundedCornerShape(10.dp))
                                .clickable(onClick = onSwapEngines)
                                .testTag("arena_swap_btn")
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(Icons.Default.SwapHoriz, contentDescription = "Intercambiar motores", tint = NeonAmber)
                            }
                        }
                        EngineDropdownPill(
                            label = "ROJAS",
                            selected = blackEngine,
                            engines = engines,
                            accent = Color(0xFFEF4444),
                            onSelect = onSelectBlackEngine,
                            modifier = Modifier.weight(1f)
                        )
                    }

                    // Scoreboard + Status
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = state.statusBanner,
                            style = MaterialTheme.typography.labelSmall,
                            color = if (state.isRunning && !state.isPaused) NeonEmerald else boardTheme.accentColor,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f)
                        )
                        Spacer(Modifier.width(8.dp))
                        Text(
                            text = "${state.whiteEngineWins} - ${state.draws} - ${state.blackEngineWins}",
                            fontFamily = JetBrainsMonoFamily,
                            fontWeight = FontWeight.Bold,
                            fontSize = 12.sp,
                            color = TextPrimary
                        )
                    }
                }
            }

            // Eval bar
            val activeInfo = if (state.thinkingColor == PieceColor.BLACK) state.blackInfo else (state.whiteInfo ?: state.blackInfo)
            HorizontalEvalBar(
                scoreCpWhite = activeInfo?.scoreCpWhite ?: (state.game.snapshot.materialBalanceWhite * 100),
                mateWhite = activeInfo?.mateInWhite
            )

            // Neon Chessboard (un-shrunk for tablets)
            val arenaGhostMs = if (settings.arenaMoveTimeSec < 6) 1000L else 2000L
            NeonChessBoard(
                snapshot = state.game.snapshot,
                selectedSquare = null,
                legalMoves = emptyList(),
                flipped = state.game.flipped,
                interactive = false,
                neonIntensity = settings.neonIntensity,
                showCoordinates = settings.showCoordinates,
                showLegalDots = false,
                showCracks = settings.showCracks,
                captureGhost = state.game.lastCaptureGhost,
                captureGhostDurationMs = arenaGhostMs,
                onSquareTapped = {},
                onMoveDrag = { _, _ -> },
                modifier = Modifier.fillMaxWidth()
            )

            // Move list strip
            MoveListStrip(
                moves = state.game.moves,
                currentPly = state.game.currentPly,
                onSelectPly = onSelectPly
            )

            // Match Controls
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                if (!state.isRunning || state.isPaused) {
                    Button(
                        onClick = onStartOrResume,
                        colors = ButtonDefaults.buttonColors(containerColor = NeonEmerald, contentColor = Obsidian950),
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier
                            .weight(1.5f)
                            .height(48.dp)
                            .testTag("arena_start_btn")
                    ) {
                        Icon(Icons.Default.PlayArrow, contentDescription = null, modifier = Modifier.size(20.dp))
                        Spacer(Modifier.width(4.dp))
                        Text(if (state.isPaused) "Reanudar" else "Iniciar", fontWeight = FontWeight.Bold)
                    }
                } else {
                    Button(
                        onClick = onPause,
                        colors = ButtonDefaults.buttonColors(containerColor = NeonAmber, contentColor = Obsidian950),
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier
                            .weight(1.5f)
                            .height(48.dp)
                            .testTag("arena_pause_btn")
                    ) {
                        Icon(Icons.Default.Pause, contentDescription = null, modifier = Modifier.size(20.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("Pausar", fontWeight = FontWeight.Bold)
                    }
                }
                ActionPillButton(Icons.Default.SkipNext, "Paso", NeonCyan, onStep, Modifier.weight(0.85f))
                ActionPillButton(Icons.Default.Stop, "Parar", Color(0xFFFF3D71), onStop, Modifier.weight(0.85f))
                ActionPillButton(Icons.Default.ContentPaste, "FEN", boardTheme.accentColor, { showFenDialog = true }, Modifier.weight(0.8f).testTag("arena_fen_btn"))
                ActionPillButton(Icons.Default.Refresh, "Reset", TextPrimary, onReset, Modifier.weight(0.8f))
                ActionPillButton(Icons.Default.SwapVert, "Girar", TextPrimary, onFlip, Modifier.weight(0.8f))
            }

            if (activeLargeDb != null) {
                LargePgnRandomStrip(
                    db = activeLargeDb,
                    currentIndex = activeLargeDbIndex,
                    filterSummary = activeFilterSummary,
                    onNextRandom = onNextRandomGame
                )
            }

            // Configurable Time Control (default 14s/move!)
            Surface(
                color = Obsidian850,
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .border(1.dp, Obsidian700, RoundedCornerShape(12.dp))
            ) {
                Column(modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text("Control de tiempo (Duelo UCI)", style = MaterialTheme.typography.labelLarge, color = TextPrimary)
                        Text(
                            "${settings.arenaMoveTimeSec} seg / jugada",
                            fontFamily = JetBrainsMonoFamily,
                            fontWeight = FontWeight.Bold,
                            fontSize = 12.sp,
                            color = NeonCyan
                        )
                    }
                    Slider(
                        value = settings.arenaMoveTimeSec.toFloat(),
                        onValueChange = { onMoveTimeChange(it.toInt()) },
                        valueRange = 1f..60f,
                        steps = 58,
                        colors = SliderDefaults.colors(
                            thumbColor = NeonCyan,
                            activeTrackColor = NeonCyan
                        )
                    )
                    TimePresetRow(
                        title = "Rápidos",
                        presets = listOf(1, 3, 6, 10, 14, 20, 30, 60),
                        selectedSec = settings.arenaMoveTimeSec,
                        onSelect = onMoveTimeChange
                    )
                }
            }

            // Dual Real-Time Engine Stats Panels
            RealTimeStatsPanel(
                engine = whiteEngine,
                info = state.whiteInfo,
                isThinking = state.thinkingColor == PieceColor.WHITE,
                accentColor = NeonCyan,
                compact = true
            )
            RealTimeStatsPanel(
                engine = blackEngine,
                info = state.blackInfo,
                isThinking = state.thinkingColor == PieceColor.BLACK,
                accentColor = NeonViolet,
                compact = true
            )

            // Evaluation Graph
            EvalHistoryGraph(
                moves = state.game.moves,
                currentPly = state.game.currentPly,
                onSelectPly = onSelectPly
            )

            // Recent match results (tap to inspect/copy/share/analyze PGN)
            if (recentMatches.isNotEmpty()) {
                val dateStamp = remember {
                    java.text.SimpleDateFormat("yyyyMMdd", java.util.Locale.US).format(java.util.Date())
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Historial de duelos recientes",
                            style = MaterialTheme.typography.titleSmall,
                            color = TextSecondary
                        )
                        Text(
                            text = "Toca una partida para ver su PGN",
                            style = MaterialTheme.typography.labelSmall,
                            color = boardTheme.accentColor
                        )
                    }
                    OutlinedButton(
                        onClick = { exportMatchesLauncher.launch("neonchess_duelos_$dateStamp.pgn") },
                        shape = RoundedCornerShape(8.dp),
                        modifier = Modifier
                            .height(48.dp)
                            .testTag("arena_export_all_duels_btn")
                    ) {
                        Icon(Icons.Default.Download, contentDescription = "Exportar duelos a PGN", tint = NeonAmber, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("Todo .pgn", color = NeonAmber, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                    }
                }
                recentMatches.take(8).forEach { rec ->
                    Surface(
                        color = Obsidian800,
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .border(1.dp, Obsidian700, RoundedCornerShape(10.dp))
                            .clickable { selectedMatch = rec }
                            .testTag("arena_match_record_${rec.id}")
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 12.dp, vertical = 10.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "${rec.engineWhiteName} vs ${rec.engineBlackName}",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = TextPrimary,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    text = "${rec.movesCount} jugadas · ${rec.moveTimeSec}s/jug · Ver PGN",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = TextMuted
                                )
                            }
                            Spacer(Modifier.width(8.dp))
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Default.Description,
                                    contentDescription = "Ver PGN del duelo",
                                    tint = boardTheme.accentColor,
                                    modifier = Modifier.size(16.dp)
                                )
                                Text(
                                    text = rec.result,
                                    fontFamily = JetBrainsMonoFamily,
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 13.sp,
                                    color = NeonAmber
                                )
                            }
                        }
                    }
                }
            }

            Spacer(Modifier.height(12.dp))
        }
    }

    if (showFenDialog) {
        FenPasteDialog(
            currentFen = state.game.snapshot.fen,
            modeLabel = "Duelo UCI",
            onLoadFen = onLoadFen,
            onDismiss = { showFenDialog = false }
        )
    }

    selectedMatch?.let { match ->
        MatchPgnDialog(
            record = match,
            onSaveToLibrary = { onSaveMatchToLibrary(match) },
            onAnalyze = { onAnalyzeMatch(match) },
            onDismiss = { selectedMatch = null }
        )
    }
}

@Composable
private fun EngineDropdownPill(
    label: String,
    selected: EngineProfile?,
    engines: List<EngineProfile>,
    accent: Color,
    onSelect: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    var expanded by remember { mutableStateOf(false) }

    Box(modifier = modifier) {
        Surface(
            color = Obsidian800,
            shape = RoundedCornerShape(10.dp),
            modifier = Modifier
                .fillMaxWidth()
                .height(48.dp)
                .border(1.dp, accent.copy(alpha = 0.55f), RoundedCornerShape(10.dp))
                .clickable { expanded = true }
        ) {
            Column(
                modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                verticalArrangement = Arrangement.Center
            ) {
                Text(
                    text = label,
                    fontFamily = JetBrainsMonoFamily,
                    fontSize = 8.sp,
                    fontWeight = FontWeight.Bold,
                    color = accent
                )
                Text(
                    text = selected?.name ?: "Elegir",
                    style = MaterialTheme.typography.labelMedium,
                    color = TextPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
        DropdownMenu(
            expanded = expanded,
            onDismissRequest = { expanded = false },
            containerColor = Obsidian900
        ) {
            engines.forEach { eng ->
                DropdownMenuItem(
                    text = {
                        Column {
                            Text(eng.name, color = TextPrimary, style = MaterialTheme.typography.bodyMedium)
                            Text("H:${eng.hashMb}MB · T:${eng.threads} · ${eng.kind.spanishLabel}", color = TextMuted, style = MaterialTheme.typography.labelSmall)
                        }
                    },
                    onClick = {
                        expanded = false
                        onSelect(eng.id)
                    }
                )
            }
        }
    }
}
