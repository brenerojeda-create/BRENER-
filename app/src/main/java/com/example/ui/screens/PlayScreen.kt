package com.example.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.material.icons.filled.BookmarkAdd
import androidx.compose.material.icons.filled.ContentPaste
import androidx.compose.material.icons.filled.Lightbulb
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.SwapVert
import androidx.compose.material.icons.outlined.Flag
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.chess.PieceColor
import com.example.chess.algebraicToSquare
import com.example.data.LargePgnDatabaseInfo
import com.example.data.UserSettings
import com.example.engine.EngineProfile
import com.example.ui.PlayModeUiState
import com.example.ui.components.BoardArrow
import com.example.ui.components.FenPasteDialog
import com.example.ui.components.HorizontalEvalBar
import com.example.ui.components.LargePgnRandomStrip
import com.example.ui.components.MoveListStrip
import com.example.ui.components.NeonChessBoard
import com.example.ui.components.PromotionPickerDialog
import com.example.ui.components.RealTimeStatsPanel
import com.example.ui.theme.JetBrainsMonoFamily
import com.example.ui.theme.LocalBoardTheme
import com.example.ui.theme.NeonAmber
import com.example.ui.theme.NeonCrimson
import com.example.ui.theme.NeonEmerald
import com.example.ui.theme.Obsidian700
import com.example.ui.theme.Obsidian800
import com.example.ui.theme.Obsidian850
import com.example.ui.theme.Obsidian900
import com.example.ui.theme.Obsidian950
import com.example.ui.theme.PieceRedFill
import com.example.ui.theme.TextMuted
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary

@Composable
fun PlayScreen(
    state: PlayModeUiState,
    engine: EngineProfile?,
    settings: UserSettings,
    onSquareTapped: (Int) -> Unit,
    onMoveDrag: (Int, Int) -> Unit,
    onPromote: (com.example.chess.PieceType) -> Unit,
    onDismissPromotion: () -> Unit,
    onNewGame: (PieceColor) -> Unit,
    onUndo: () -> Unit,
    onFlip: () -> Unit,
    onHint: () -> Unit,
    onResign: () -> Unit,
    onSavePgn: () -> Unit,
    onLoadFen: (String) -> Unit,
    onPlayerTimeChange: (Int) -> Unit,
    activeLargeDb: LargePgnDatabaseInfo? = null,
    activeLargeDbIndex: Int? = null,
    activeFilterSummary: String = "",
    onNextRandomGame: () -> Unit = {},
    modifier: Modifier = Modifier
) {
    val boardTheme = LocalBoardTheme.current
    var showNewGamePicker by remember { mutableStateOf(false) }
    var showFenDialog by remember { mutableStateOf(false) }
    var showPlayerTimerDialog by remember { mutableStateOf(false) }

    val arrows = remember(state.hintArrowUci) {
        val uci = state.hintArrowUci
        if (uci != null && uci.length >= 4) {
            val from = algebraicToSquare(uci.substring(0, 2))
            val to = algebraicToSquare(uci.substring(2, 4))
            if (from in 0..63 && to in 0..63) {
                listOf(BoardArrow(from, to, NeonEmerald))
            } else emptyList()
        } else emptyList()
    }

    val isGameEnded = state.game.snapshot.status.isOver || state.resignResult != null || state.timeoutResult != null
    val statusText = when {
        state.timeoutResult != null -> state.timeoutResult
        state.resignResult != null -> state.resignResult
        state.game.snapshot.status.isOver -> state.game.snapshot.status.spanishLabel
        state.isEngineThinking -> "${engine?.name ?: "Motor"} pensando (3s)..."
        state.game.snapshot.status == com.example.chess.GameStatus.CHECK -> "¡Jaque! Tu turno"
        state.game.snapshot.sideToMove == state.playerColor -> "Tu turno (${if (state.playerColor == PieceColor.WHITE) "Claras" else "Rojas"})"
        else -> "Turno del motor"
    }

    val timerLimit = settings.playerMoveTimeSec
    val remaining = state.playerRemainingSec
    val isPlayerTurnActive = !isGameEnded && !state.isEngineThinking && state.game.snapshot.sideToMove == state.playerColor
    val timerColor = when {
        timerLimit <= 0 -> boardTheme.accentColor
        remaining <= 4 -> NeonCrimson
        remaining <= 7 -> NeonAmber
        isPlayerTurnActive -> NeonEmerald
        else -> TextSecondary
    }

    Box(
        modifier = modifier.fillMaxSize(),
        contentAlignment = Alignment.TopCenter
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 620.dp)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 12.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            // Engine header strip
            Surface(
                color = Obsidian850,
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .border(1.dp, Obsidian700, RoundedCornerShape(12.dp))
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp, vertical = 8.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = engine?.name ?: "Motor UCI",
                            style = MaterialTheme.typography.titleSmall,
                            color = TextPrimary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = statusText,
                            style = MaterialTheme.typography.labelSmall,
                            color = when {
                                state.isEngineThinking -> NeonEmerald
                                state.game.snapshot.status == com.example.chess.GameStatus.CHECK -> NeonCrimson
                                isGameEnded -> NeonAmber
                                else -> boardTheme.accentColor
                            },
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Spacer(Modifier.height(2.dp))
                        Text(
                            text = "Motor: 3s fijo/jug",
                            fontFamily = JetBrainsMonoFamily,
                            fontSize = 10.sp,
                            color = TextMuted
                        )
                    }
                    Spacer(Modifier.width(8.dp))
                    // Medium square countdown button for player turn (tap to type any seconds)
                    Surface(
                        color = timerColor.copy(alpha = if (isPlayerTurnActive && timerLimit > 0) 0.18f else 0.10f),
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier
                            .size(width = 72.dp, height = 56.dp)
                            .border(
                                width = if (isPlayerTurnActive && timerLimit > 0 && remaining <= 7) 2.dp else 1.5.dp,
                                color = timerColor.copy(alpha = if (isPlayerTurnActive) 0.95f else 0.55f),
                                shape = RoundedCornerShape(12.dp)
                            )
                            .clickable { showPlayerTimerDialog = true }
                            .testTag("player_countdown_btn")
                    ) {
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.Center,
                            modifier = Modifier.fillMaxSize()
                        ) {
                            Text(
                                text = "TÚ ✎",
                                fontFamily = JetBrainsMonoFamily,
                                fontSize = 9.sp,
                                fontWeight = FontWeight.Bold,
                                color = timerColor.copy(alpha = 0.9f)
                            )
                            Text(
                                text = if (timerLimit <= 0) "∞" else "${remaining}s",
                                fontFamily = JetBrainsMonoFamily,
                                fontWeight = FontWeight.Bold,
                                fontSize = 18.sp,
                                color = timerColor
                            )
                        }
                    }
                }
            }

            // Eval bar
            HorizontalEvalBar(
                scoreCpWhite = state.engineInfo?.scoreCpWhite ?: (state.game.snapshot.materialBalanceWhite * 100),
                mateWhite = state.engineInfo?.mateInWhite
            )

            // Interactive Neon Chessboard (full width, un-shrunk for tablets)
            val playGhostMs = if (state.lastMoveByEngine || settings.playerMoveTimeSec in 1..5) 1000L else 2000L
            NeonChessBoard(
                snapshot = state.game.snapshot,
                selectedSquare = state.game.selectedSquare,
                legalMoves = state.game.legalMovesForSelected,
                flipped = state.game.flipped,
                interactive = !state.isEngineThinking && !isGameEnded,
                neonIntensity = settings.neonIntensity,
                showCoordinates = settings.showCoordinates,
                showLegalDots = settings.showLegalDots,
                showCracks = settings.showCracks,
                arrows = arrows,
                captureGhost = state.game.lastCaptureGhost,
                captureGhostDurationMs = playGhostMs,
                onSquareTapped = onSquareTapped,
                onMoveDrag = onMoveDrag,
                modifier = Modifier.fillMaxWidth()
            )

            // Move list strip
            MoveListStrip(
                moves = state.game.moves,
                currentPly = state.game.currentPly,
                onSelectPly = { /* Live play stays on current board */ }
            )

            // Quick action controls bar
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(5.dp)
            ) {
                ActionPillButton(
                    icon = Icons.Default.Refresh,
                    label = "Nueva",
                    color = boardTheme.accentColor,
                    onClick = { showNewGamePicker = !showNewGamePicker },
                    modifier = Modifier.weight(1f).testTag("play_new_game_btn")
                )
                ActionPillButton(
                    icon = Icons.AutoMirrored.Filled.Undo,
                    label = "Atrás",
                    color = TextPrimary,
                    onClick = onUndo,
                    modifier = Modifier.weight(1f).testTag("play_undo_btn")
                )
                ActionPillButton(
                    icon = Icons.Default.Lightbulb,
                    label = "Pista",
                    color = NeonEmerald,
                    onClick = onHint,
                    modifier = Modifier.weight(1f).testTag("play_hint_btn")
                )
                ActionPillButton(
                    icon = Icons.Default.ContentPaste,
                    label = "FEN",
                    color = boardTheme.accentColor,
                    onClick = { showFenDialog = true },
                    modifier = Modifier.weight(1f).testTag("play_fen_btn")
                )
                ActionPillButton(
                    icon = Icons.Default.SwapVert,
                    label = "Girar",
                    color = TextPrimary,
                    onClick = onFlip,
                    modifier = Modifier.weight(1f).testTag("play_flip_btn")
                )
                ActionPillButton(
                    icon = Icons.Default.BookmarkAdd,
                    label = "Guardar",
                    color = NeonAmber,
                    onClick = onSavePgn,
                    modifier = Modifier.weight(1f).testTag("play_save_pgn_btn")
                )
            }

            if (isGameEnded && state.game.moves.isNotEmpty()) {
                Button(
                    onClick = onSavePgn,
                    colors = ButtonDefaults.buttonColors(containerColor = NeonAmber, contentColor = Obsidian950),
                    shape = RoundedCornerShape(10.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(48.dp)
                        .testTag("play_end_save_pgn_btn")
                ) {
                    Icon(Icons.Default.BookmarkAdd, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Guardar partida en historial PGN", fontWeight = FontWeight.Bold)
                }
            }

            if (showNewGamePicker) {
                Surface(
                    color = Obsidian800,
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .border(1.dp, boardTheme.accentColor.copy(alpha = 0.45f), RoundedCornerShape(12.dp))
                ) {
                    Column(
                        modifier = Modifier.padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Text(
                            text = "Elegir color y comenzar",
                            style = MaterialTheme.typography.titleSmall,
                            color = TextPrimary
                        )
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Button(
                                onClick = {
                                    showNewGamePicker = false
                                    onNewGame(PieceColor.WHITE)
                                },
                                colors = ButtonDefaults.buttonColors(containerColor = Color(0xFFF1F5F9), contentColor = Obsidian950),
                                modifier = Modifier.weight(1f).height(48.dp)
                            ) {
                                Text("Claras", fontWeight = FontWeight.Bold)
                            }
                            Button(
                                onClick = {
                                    showNewGamePicker = false
                                    onNewGame(PieceColor.BLACK)
                                },
                                colors = ButtonDefaults.buttonColors(containerColor = PieceRedFill, contentColor = Color.White),
                                modifier = Modifier
                                    .weight(1f)
                                    .height(48.dp)
                            ) {
                                Text("Rojas", fontWeight = FontWeight.Bold)
                            }
                            OutlinedButton(
                                onClick = {
                                    showNewGamePicker = false
                                    onResign()
                                },
                                modifier = Modifier.height(48.dp)
                            ) {
                                Icon(Icons.Outlined.Flag, contentDescription = "Rendirse", tint = NeonCrimson, modifier = Modifier.size(18.dp))
                            }
                        }
                    }
                }
            }

            if (activeLargeDb != null) {
                LargePgnRandomStrip(
                    db = activeLargeDb,
                    currentIndex = activeLargeDbIndex,
                    filterSummary = activeFilterSummary,
                    onNextRandom = onNextRandomGame
                )
            }

            // Real-time engine stats panel
            RealTimeStatsPanel(
                engine = engine,
                info = state.engineInfo,
                isThinking = state.isEngineThinking,
                accentColor = boardTheme.accentColor
            )

            Spacer(Modifier.height(12.dp))
        }
    }

    val pending = state.game.pendingPromotion
    if (pending != null) {
        PromotionPickerDialog(
            color = pending.color,
            onSelect = onPromote,
            onDismiss = onDismissPromotion
        )
    }

    if (showFenDialog) {
        FenPasteDialog(
            currentFen = state.game.snapshot.fen,
            modeLabel = "Jugar",
            onLoadFen = onLoadFen,
            onDismiss = { showFenDialog = false }
        )
    }

    if (showPlayerTimerDialog) {
        PlayerTimeInputDialog(
            currentSeconds = timerLimit,
            onSave = { sec ->
                onPlayerTimeChange(sec)
                showPlayerTimerDialog = false
            },
            onDismiss = { showPlayerTimerDialog = false }
        )
    }
}

@Composable
private fun PlayerTimeInputDialog(
    currentSeconds: Int,
    onSave: (Int) -> Unit,
    onDismiss: () -> Unit
) {
    val accent = LocalBoardTheme.current.accentColor
    var textValue by remember(currentSeconds) { mutableStateOf(if (currentSeconds > 0) currentSeconds.toString() else "") }
    val parsed = textValue.trim().toIntOrNull()
    val isValid = textValue.trim().isEmpty() || (parsed != null && parsed in 0..600)

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = Obsidian900,
        title = {
            Text(
                text = "Tu tiempo por jugada",
                style = MaterialTheme.typography.titleLarge,
                color = TextPrimary
            )
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text(
                    text = "Escribe los segundos que quieres para pensar (de 1 a 600, o 0 para sin límite). El motor juega siempre en 3s.",
                    style = MaterialTheme.typography.bodySmall,
                    color = TextSecondary
                )
                OutlinedTextField(
                    value = textValue,
                    onValueChange = { raw ->
                        if (raw.length <= 3 && raw.all { it.isDigit() }) {
                            textValue = raw
                        }
                    },
                    label = { Text("Segundos (ej. 20)") },
                    placeholder = { Text("0 = sin límite") },
                    singleLine = true,
                    isError = !isValid,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    suffix = { Text("seg", fontFamily = JetBrainsMonoFamily, color = accent) },
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = accent,
                        unfocusedBorderColor = Obsidian700,
                        focusedTextColor = TextPrimary,
                        unfocusedTextColor = TextPrimary,
                        focusedLabelColor = accent,
                        unfocusedLabelColor = TextSecondary
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("player_time_input_field")
                )
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    listOf(10, 15, 20, 30, 45, 60, 0).forEach { sec ->
                        val active = (parsed ?: if (textValue.isBlank()) 0 else -1) == sec
                        Surface(
                            color = if (active) accent.copy(alpha = 0.22f) else Obsidian800,
                            shape = RoundedCornerShape(8.dp),
                            modifier = Modifier
                                .height(48.dp)
                                .border(
                                    width = if (active) 1.5.dp else 1.dp,
                                    color = if (active) accent else Obsidian700,
                                    shape = RoundedCornerShape(8.dp)
                                )
                                .clickable { textValue = if (sec == 0) "0" else sec.toString() }
                                .padding(horizontal = 12.dp)
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Text(
                                    text = if (sec == 0) "∞" else "${sec}s",
                                    fontFamily = JetBrainsMonoFamily,
                                    fontWeight = if (active) FontWeight.Bold else FontWeight.Medium,
                                    fontSize = 12.sp,
                                    color = if (active) accent else TextSecondary
                                )
                            }
                        }
                    }
                }
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Cancelar", color = TextSecondary)
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    val value = textValue.trim().toIntOrNull()?.coerceIn(0, 600) ?: 0
                    onSave(value)
                },
                enabled = isValid,
                colors = ButtonDefaults.buttonColors(containerColor = accent, contentColor = Obsidian950),
                modifier = Modifier
                    .height(48.dp)
                    .testTag("player_time_save_btn")
            ) {
                Text("Guardar", fontWeight = FontWeight.Bold)
            }
        }
    )
}

@Composable
fun ActionPillButton(
    icon: ImageVector,
    label: String,
    color: Color,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        color = Obsidian800,
        shape = RoundedCornerShape(10.dp),
        modifier = modifier
            .height(48.dp)
            .border(1.dp, Obsidian700, RoundedCornerShape(10.dp))
            .clickable(onClick = onClick)
    ) {
        Column(
            modifier = Modifier.fillMaxSize(),
            verticalArrangement = Arrangement.Center,
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Icon(icon, contentDescription = label, tint = color, modifier = Modifier.size(18.dp))
            Spacer(Modifier.height(1.dp))
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                color = TextSecondary,
                maxLines = 1,
                fontSize = 10.sp
            )
        }
    }
}

@Composable
fun TimePresetRow(
    title: String,
    presets: List<Int>,
    selectedSec: Int,
    onSelect: (Int) -> Unit,
    modifier: Modifier = Modifier
) {
    val accent = LocalBoardTheme.current.accentColor
    Row(
        modifier = modifier
            .fillMaxWidth()
            .horizontalScroll(rememberScrollState()),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        Text(
            text = title,
            style = MaterialTheme.typography.labelSmall,
            color = TextMuted,
            modifier = Modifier.padding(end = 2.dp)
        )
        presets.forEach { sec ->
            val active = sec == selectedSec
            Surface(
                color = if (active) accent.copy(alpha = 0.22f) else Obsidian800,
                shape = RoundedCornerShape(8.dp),
                modifier = Modifier
                    .height(48.dp)
                    .border(
                        width = if (active) 1.5.dp else 1.dp,
                        color = if (active) accent else Obsidian700,
                        shape = RoundedCornerShape(8.dp)
                    )
                    .clickable { onSelect(sec) }
                    .padding(horizontal = 12.dp)
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Text(
                        text = "${sec}s",
                        fontFamily = JetBrainsMonoFamily,
                        fontWeight = if (active) FontWeight.Bold else FontWeight.Medium,
                        fontSize = 12.sp,
                        color = if (active) accent else TextSecondary
                    )
                }
            }
        }
    }
}
