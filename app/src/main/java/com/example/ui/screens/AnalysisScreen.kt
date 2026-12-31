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
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Undo
import androidx.compose.material.icons.filled.AllInclusive
import androidx.compose.material.icons.filled.AutoGraph
import androidx.compose.material.icons.filled.BookmarkAdd
import androidx.compose.material.icons.filled.ChevronLeft
import androidx.compose.material.icons.filled.ChevronRight
import androidx.compose.material.icons.filled.ContentPaste
import androidx.compose.material.icons.filled.FirstPage
import androidx.compose.material.icons.filled.LastPage
import androidx.compose.material.icons.filled.LiveTv
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material.icons.filled.SwapVert
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import com.example.chess.algebraicToSquare
import com.example.data.LargePgnDatabaseInfo
import com.example.data.UserSettings
import com.example.engine.EngineProfile
import com.example.ui.AnalysisModeUiState
import com.example.ui.components.AnnotatedPgnTreePanel
import com.example.ui.components.BoardArrow
import com.example.ui.components.EvalHistoryGraph
import com.example.ui.components.FenPasteDialog
import com.example.ui.components.HorizontalEvalBar
import com.example.ui.components.LargePgnRandomStrip
import com.example.ui.components.MoveListStrip
import com.example.ui.components.NeonChessBoard
import com.example.ui.components.RealTimeStatsPanel
import com.example.ui.components.classificationColor
import com.example.ui.theme.JetBrainsMonoFamily
import com.example.ui.theme.LocalBoardTheme
import com.example.ui.theme.NeonAmber
import com.example.ui.theme.NeonCyan
import com.example.ui.theme.NeonEmerald
import com.example.ui.theme.NeonViolet
import com.example.ui.theme.Obsidian700
import com.example.ui.theme.Obsidian800
import com.example.ui.theme.Obsidian850
import com.example.ui.theme.Obsidian950
import com.example.ui.theme.TextMuted
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary

@Composable
fun AnalysisScreen(
    state: AnalysisModeUiState,
    engine1: EngineProfile?,
    engine2: EngineProfile?,
    settings: UserSettings,
    onSelectEngineSlot: (Int) -> Unit,
    onToggleAnalysis: () -> Unit,
    onToggleInfinite: () -> Unit,
    onFullGameSweep: () -> Unit,
    onMoveTimeChange: (Int) -> Unit,
    onMultiPvChange: (Int) -> Unit,
    onSquareTapped: (Int) -> Unit,
    onMoveDrag: (Int, Int) -> Unit,
    onSelectPly: (Int) -> Unit,
    onSelectNode: (String?) -> Unit,
    onUpdateComment: (String) -> Unit,
    onOpenPgnForReading: (Uri) -> Unit,
    onFlip: () -> Unit,
    onLoadFen: (String) -> Unit,
    onReturnToMainLine: () -> Unit,
    onSaveAnalysisPgn: () -> Unit,
    onToggleAutoplay: () -> Unit = {},
    onSelectTargetSide: (String) -> Unit = {},
    onTogglePieceVoices: () -> Unit = {},
    activeLargeDb: LargePgnDatabaseInfo? = null,
    activeLargeDbIndex: Int? = null,
    activeFilterSummary: String = "",
    onNextRandomGame: () -> Unit = {},
    modifier: Modifier = Modifier
) {
    val activeEngine = if (state.selectedEngineSlot == 1) engine1 else engine2
    val accent = if (state.selectedEngineSlot == 1) NeonCyan else NeonViolet
    var showFenDialog by remember { mutableStateOf(false) }
    val readerPgnPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) onOpenPgnForReading(uri)
    }

    val pvArrows = remember(state.lines, state.autoplayArrow, state.autoplayIsVariation) {
        val base = if (state.autoplayArrow != null) {
            listOf(
                BoardArrow(
                    fromSq = state.autoplayArrow.first,
                    toSq = state.autoplayArrow.second,
                    color = if (state.autoplayIsVariation) NeonAmber else NeonEmerald,
                    widthFactor = 0.145f
                )
            )
        } else {
            emptyList()
        }
        val colors = listOf(NeonEmerald, NeonCyan, NeonViolet)
        val engineArrows = state.lines.take(3).mapIndexedNotNull { idx, line ->
            val first = line.pvUci.firstOrNull() ?: return@mapIndexedNotNull null
            if (first.length < 4) return@mapIndexedNotNull null
            val from = algebraicToSquare(first.substring(0, 2))
            val to = algebraicToSquare(first.substring(2, 4))
            if (from in 0..63 && to in 0..63) {
                BoardArrow(from, to, colors.getOrElse(idx) { NeonCyan }, widthFactor = if (idx == 0) 0.14f else 0.095f)
            } else null
        }
        base + engineArrows
    }

    val topLine = state.lines.firstOrNull()
    val currentMoveRec = state.game.moves.getOrNull(state.game.currentPly - 1)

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
            // Engine 1 / Engine 2 Selector
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                SlotSelectorCard(
                    slotLabel = "MOTOR 1",
                    engineName = engine1?.name ?: "Principal",
                    selected = state.selectedEngineSlot == 1,
                    accent = NeonCyan,
                    onClick = { onSelectEngineSlot(1) },
                    modifier = Modifier.weight(1f).testTag("analysis_engine1_btn")
                )
                SlotSelectorCard(
                    slotLabel = "MOTOR 2",
                    engineName = engine2?.name ?: "Secundario",
                    selected = state.selectedEngineSlot == 2,
                    accent = NeonViolet,
                    onClick = { onSelectEngineSlot(2) },
                    modifier = Modifier.weight(1f).testTag("analysis_engine2_btn")
                )
            }

            // Eval bar
            HorizontalEvalBar(
                scoreCpWhite = topLine?.scoreCpWhite
                    ?: currentMoveRec?.evalCpWhite
                    ?: (if (state.game.currentPly == 0) state.rootEvalCpWhite else null)
                    ?: (state.game.snapshot.materialBalanceWhite * 100),
                mateWhite = topLine?.mateInWhite
                    ?: currentMoveRec?.mateWhite
                    ?: (if (state.game.currentPly == 0) state.rootMateWhite else null)
            )

            // Interactive Board with MultiPV Arrows (full width, un-shrunk)
            val analysisGhostMs = if (settings.analysisMoveTimeSec < 6) 1000L else 2000L
            NeonChessBoard(
                snapshot = state.game.snapshot,
                selectedSquare = state.game.selectedSquare,
                legalMoves = state.game.legalMovesForSelected,
                flipped = state.game.flipped,
                interactive = true,
                neonIntensity = settings.neonIntensity,
                showCoordinates = settings.showCoordinates,
                showLegalDots = settings.showLegalDots,
                showCracks = settings.showCracks,
                arrows = pvArrows,
                captureGhost = state.game.lastCaptureGhost,
                captureGhostDurationMs = analysisGhostMs,
                onSquareTapped = onSquareTapped,
                onMoveDrag = onMoveDrag,
                modifier = Modifier.fillMaxWidth()
            )

            // Compact TV Autoplay strip directly below the board (keeps board full-size)
            if (state.isAutoplaying && !state.autoplayBanner.isNullOrBlank()) {
                val tvColor = if (state.autoplayIsVariation) NeonAmber else NeonEmerald
                Surface(
                    color = tvColor.copy(alpha = 0.16f),
                    shape = RoundedCornerShape(10.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .border(1.2.dp, tvColor.copy(alpha = 0.65f), RoundedCornerShape(10.dp))
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 10.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Default.LiveTv,
                            contentDescription = "Autoplay TV",
                            tint = tvColor,
                            modifier = Modifier.size(16.dp)
                        )
                        Text(
                            text = state.autoplayBanner,
                            fontFamily = JetBrainsMonoFamily,
                            fontWeight = FontWeight.Bold,
                            fontSize = 11.sp,
                            color = tvColor,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f)
                        )
                        Text(
                            text = "Parar",
                            fontFamily = JetBrainsMonoFamily,
                            fontWeight = FontWeight.Bold,
                            fontSize = 11.sp,
                            color = TextPrimary,
                            modifier = Modifier
                                .clickable(onClick = onToggleAutoplay)
                                .padding(horizontal = 6.dp, vertical = 2.dp)
                        )
                    }
                }
            }

            // Full Game Analysis Sweep Progress
            if (state.isFullGameSweep) {
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text("Analizando partida PGN completa...", style = MaterialTheme.typography.labelSmall, color = NeonAmber)
                        Text("${(state.sweepProgress * 100).toInt()}%", fontFamily = JetBrainsMonoFamily, fontSize = 11.sp, color = NeonAmber)
                    }
                    LinearProgressIndicator(
                        progress = { state.sweepProgress },
                        modifier = Modifier.fillMaxWidth().height(6.dp).clip(RoundedCornerShape(3.dp)),
                        color = NeonAmber,
                        trackColor = Obsidian700
                    )
                }
            }

            // Current move classification banner
            if (currentMoveRec?.classification != null) {
                val c = currentMoveRec.classification
                val color = classificationColor(c)
                Surface(
                    color = color.copy(alpha = 0.14f),
                    shape = RoundedCornerShape(10.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .border(1.dp, color.copy(alpha = 0.55f), RoundedCornerShape(10.dp))
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "${currentMoveRec.san} ${c.glyph} · ${c.label}",
                            fontFamily = JetBrainsMonoFamily,
                            fontWeight = FontWeight.Bold,
                            fontSize = 12.sp,
                            color = color
                        )
                        if (currentMoveRec.cpLoss != null && currentMoveRec.cpLoss > 0) {
                            Text(
                                text = "-${"%.2f".format(currentMoveRec.cpLoss / 100.0)} cp",
                                fontFamily = JetBrainsMonoFamily,
                                fontSize = 11.sp,
                                color = TextSecondary
                            )
                        }
                    }
                }
            }

            // Variation active banner: lets user return to the preserved main line with 1 tap
            if (state.branchFromPly != null) {
                Surface(
                    color = NeonAmber.copy(alpha = 0.14f),
                    shape = RoundedCornerShape(10.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .border(1.dp, NeonAmber.copy(alpha = 0.6f), RoundedCornerShape(10.dp))
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(start = 10.dp, end = 6.dp, top = 4.dp, bottom = 4.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Variante desde jug. ${(state.branchFromPly + 2) / 2}",
                                fontFamily = JetBrainsMonoFamily,
                                fontWeight = FontWeight.Bold,
                                fontSize = 11.sp,
                                color = NeonAmber
                            )
                            Text(
                                text = "Principal guardada (${state.mainLineMoves.size} m. jug.)",
                                style = MaterialTheme.typography.labelSmall,
                                color = TextSecondary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        Spacer(Modifier.width(6.dp))
                        Button(
                            onClick = onReturnToMainLine,
                            colors = ButtonDefaults.buttonColors(containerColor = NeonAmber, contentColor = Obsidian950),
                            shape = RoundedCornerShape(8.dp),
                            modifier = Modifier
                                .height(48.dp)
                                .testTag("analysis_return_mainline_btn")
                        ) {
                            Icon(Icons.AutoMirrored.Filled.Undo, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("Principal", fontWeight = FontWeight.Bold, fontSize = 12.sp)
                        }
                    }
                }
            }

            // Scrubber + Navigation buttons
            MoveListStrip(
                moves = state.game.moves,
                currentPly = state.game.currentPly,
                onSelectPly = onSelectPly
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(5.dp)
            ) {
                ActionPillButton(Icons.Default.FirstPage, "Inicio", TextPrimary, { onSelectPly(0) }, Modifier.weight(1f))
                ActionPillButton(Icons.Default.ChevronLeft, "Ant", TextPrimary, { onSelectPly(state.game.currentPly - 1) }, Modifier.weight(1f))
                ActionPillButton(Icons.Default.ChevronRight, "Sig", TextPrimary, { onSelectPly(state.game.currentPly + 1) }, Modifier.weight(1f))
                ActionPillButton(Icons.Default.LastPage, "Fin", TextPrimary, { onSelectPly(state.game.moves.size) }, Modifier.weight(1f))
                ActionPillButton(Icons.Default.ContentPaste, "FEN", accent, { showFenDialog = true }, Modifier.weight(1f).testTag("analysis_fen_btn"))
                ActionPillButton(Icons.Default.SwapVert, "Girar", TextPrimary, onFlip, Modifier.weight(1f))
            }

            // Primary Analysis Action Controls
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Button(
                    onClick = onToggleAnalysis,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = if (state.isAnalyzing) androidx.compose.ui.graphics.Color(0xFFFF3D71) else accent,
                        contentColor = Obsidian950
                    ),
                    shape = RoundedCornerShape(10.dp),
                    modifier = Modifier
                        .weight(1.35f)
                        .height(48.dp)
                        .testTag("analysis_toggle_btn")
                ) {
                    Icon(if (state.isAnalyzing) Icons.Default.Stop else Icons.Default.PlayArrow, contentDescription = null)
                    Spacer(Modifier.width(4.dp))
                    Text(if (state.isAnalyzing) "Detener" else "Analizar (${settings.analysisMoveTimeSec}s)", fontWeight = FontWeight.Bold, maxLines = 1, fontSize = 12.sp)
                }
                ActionPillButton(
                    icon = Icons.Default.AllInclusive,
                    label = if (state.infiniteMode) "Inf: ON" else "Infinito",
                    color = if (state.infiniteMode) NeonEmerald else TextSecondary,
                    onClick = onToggleInfinite,
                    modifier = Modifier.weight(0.68f)
                )
                ActionPillButton(
                    icon = Icons.Default.AutoGraph,
                    label = "PGN Full",
                    color = NeonAmber,
                    onClick = onFullGameSweep,
                    modifier = Modifier.weight(0.74f).testTag("analysis_sweep_btn")
                )
                ActionPillButton(
                    icon = Icons.Default.BookmarkAdd,
                    label = "Guardar",
                    color = NeonCyan,
                    onClick = onSaveAnalysisPgn,
                    modifier = Modifier.weight(0.72f).testTag("analysis_save_pgn_btn")
                )
            }

            if (activeLargeDb != null) {
                LargePgnRandomStrip(
                    db = activeLargeDb,
                    currentIndex = activeLargeDbIndex,
                    filterSummary = activeFilterSummary,
                    onNextRandom = onNextRandomGame
                )
            }

            // Annotated PGN Tree Viewer (variations, comments, evals, NAGs, reader mode, TV autoplay)
            AnnotatedPgnTreePanel(
                moveTree = state.moveTree,
                currentNodeId = state.currentNodeId,
                rootComment = state.rootComment,
                rootEvalCpWhite = state.rootEvalCpWhite,
                rootMateWhite = state.rootMateWhite,
                rootDepth = state.rootDepth,
                readerModeEnabled = settings.pgnReaderMode,
                isEngineRunning = state.isAnalyzing,
                onSelectNode = onSelectNode,
                onOpenPgnForReading = { readerPgnPicker.launch(arrayOf("*/*")) },
                onUpdateCurrentComment = onUpdateComment,
                isAutoplaying = state.isAutoplaying,
                autoplayBanner = state.autoplayBanner,
                autoplayIsVariation = state.autoplayIsVariation,
                autoplayDelayMs = settings.autoplayDelayMs,
                analysisTargetSide = settings.analysisTargetSide,
                whitePlayerName = state.whitePlayerName,
                blackPlayerName = state.blackPlayerName,
                onToggleAutoplay = onToggleAutoplay,
                onSelectTargetSide = onSelectTargetSide,
                pieceVoicesEnabled = settings.pieceVoicesEnabled,
                onTogglePieceVoices = onTogglePieceVoices
            )

            // Time control (default 6s configurable) + MultiPV selector
            Surface(
                color = Obsidian850,
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .border(1.dp, Obsidian700, RoundedCornerShape(12.dp))
            ) {
                Column(modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text("Tiempo de análisis", style = MaterialTheme.typography.labelLarge, color = TextPrimary)
                        Text(
                            if (state.infiniteMode) "∞ Infinito" else "${settings.analysisMoveTimeSec} seg / pos",
                            fontFamily = JetBrainsMonoFamily,
                            fontWeight = FontWeight.Bold,
                            fontSize = 12.sp,
                            color = accent
                        )
                    }
                    Slider(
                        value = settings.analysisMoveTimeSec.toFloat(),
                        onValueChange = { onMoveTimeChange(it.toInt()) },
                        valueRange = 1f..60f,
                        steps = 58,
                        enabled = !state.infiniteMode,
                        colors = SliderDefaults.colors(thumbColor = accent, activeTrackColor = accent)
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text("Líneas MultiPV:", style = MaterialTheme.typography.labelSmall, color = TextMuted)
                        listOf(1, 2, 3).forEach { pv ->
                            val selected = settings.analysisMultiPv == pv
                            Surface(
                                color = if (selected) accent.copy(alpha = 0.22f) else Obsidian800,
                                shape = RoundedCornerShape(8.dp),
                                modifier = Modifier
                                    .height(48.dp)
                                    .weight(1f)
                                    .border(
                                        width = if (selected) 1.5.dp else 1.dp,
                                        color = if (selected) accent else Obsidian700,
                                        shape = RoundedCornerShape(8.dp)
                                    )
                                    .clickable { onMultiPvChange(pv) }
                            ) {
                                Box(contentAlignment = Alignment.Center) {
                                    Text(
                                        text = "$pv PV",
                                        fontFamily = JetBrainsMonoFamily,
                                        fontWeight = FontWeight.Bold,
                                        fontSize = 12.sp,
                                        color = if (selected) accent else TextSecondary
                                    )
                                }
                            }
                        }
                    }
                }
            }

            // MultiPV Principal Variation Cards
            if (state.lines.isNotEmpty()) {
                val colors = listOf(NeonEmerald, NeonCyan, NeonViolet)
                state.lines.forEachIndexed { idx, line ->
                    val pvColor = colors.getOrElse(idx) { NeonCyan }
                    Surface(
                        color = Obsidian800,
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .border(1.dp, pvColor.copy(alpha = 0.45f), RoundedCornerShape(10.dp))
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Surface(
                                color = pvColor.copy(alpha = 0.16f),
                                shape = RoundedCornerShape(6.dp)
                            ) {
                                Text(
                                    text = line.formatScore(),
                                    fontFamily = JetBrainsMonoFamily,
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 12.sp,
                                    color = pvColor,
                                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 3.dp)
                                )
                            }
                            Spacer(Modifier.width(8.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "PV${line.multiPvIndex} · Prof ${line.depth}",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = TextMuted
                                )
                                Text(
                                    text = line.pvSan.joinToString(" ").ifBlank { line.pvUci.joinToString(" ") },
                                    fontFamily = JetBrainsMonoFamily,
                                    fontSize = 12.sp,
                                    color = TextPrimary,
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                    }
                }
            }

            // Real-time Stats Panel
            RealTimeStatsPanel(
                engine = activeEngine,
                info = topLine,
                isThinking = state.isAnalyzing,
                accentColor = accent
            )

            // Evaluation Graph
            EvalHistoryGraph(
                moves = state.game.moves,
                currentPly = state.game.currentPly,
                onSelectPly = onSelectPly
            )

            Spacer(Modifier.height(12.dp))
        }
    }

    if (showFenDialog) {
        FenPasteDialog(
            currentFen = state.game.snapshot.fen,
            modeLabel = "Análisis",
            onLoadFen = onLoadFen,
            onDismiss = { showFenDialog = false }
        )
    }
}

@Composable
private fun SlotSelectorCard(
    slotLabel: String,
    engineName: String,
    selected: Boolean,
    accent: androidx.compose.ui.graphics.Color,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        color = if (selected) accent.copy(alpha = 0.16f) else Obsidian850,
        shape = RoundedCornerShape(12.dp),
        modifier = modifier
            .height(52.dp)
            .border(
                width = if (selected) 1.8.dp else 1.dp,
                color = if (selected) accent else Obsidian700,
                shape = RoundedCornerShape(12.dp)
            )
            .clickable(onClick = onClick)
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
            verticalArrangement = Arrangement.Center
        ) {
            Text(
                text = slotLabel,
                fontFamily = JetBrainsMonoFamily,
                fontSize = 9.sp,
                fontWeight = FontWeight.Bold,
                color = if (selected) accent else TextMuted
            )
            Text(
                text = engineName,
                style = MaterialTheme.typography.labelLarge,
                color = TextPrimary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}
