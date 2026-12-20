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
import androidx.compose.material.icons.filled.Lightbulb
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.SwapVert
import androidx.compose.material.icons.outlined.Flag
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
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
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.chess.PieceColor
import com.example.chess.algebraicToSquare
import com.example.data.UserSettings
import com.example.engine.EngineProfile
import com.example.ui.PlayModeUiState
import com.example.ui.components.BoardArrow
import com.example.ui.components.HorizontalEvalBar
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
import com.example.ui.theme.Obsidian950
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
    onMoveTimeChange: (Int) -> Unit,
    modifier: Modifier = Modifier
) {
    val boardTheme = LocalBoardTheme.current
    var showNewGamePicker by remember { mutableStateOf(false) }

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

    val statusText = when {
        state.resignResult != null -> state.resignResult
        state.game.snapshot.status.isOver -> state.game.snapshot.status.spanishLabel
        state.isEngineThinking -> "${engine?.name ?: "Motor"} pensando (${settings.playMoveTimeSec}s)..."
        state.game.snapshot.status == com.example.chess.GameStatus.CHECK -> "¡Jaque! Tu turno"
        state.game.snapshot.sideToMove == state.playerColor -> "Tu turno (${if (state.playerColor == PieceColor.WHITE) "Blancas" else "Negras"})"
        else -> "Turno del motor"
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
                                state.game.snapshot.status.isOver || state.resignResult != null -> NeonAmber
                                else -> boardTheme.accentColor
                            },
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    Surface(
                        color = boardTheme.accentColor.copy(alpha = 0.14f),
                        shape = RoundedCornerShape(8.dp),
                        modifier = Modifier.border(1.dp, boardTheme.accentColor.copy(alpha = 0.5f), RoundedCornerShape(8.dp))
                    ) {
                        Text(
                            text = "${settings.playMoveTimeSec}s/jug",
                            fontFamily = JetBrainsMonoFamily,
                            fontWeight = FontWeight.Bold,
                            fontSize = 11.sp,
                            color = boardTheme.accentColor,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                        )
                    }
                }
            }

            // Eval bar
            HorizontalEvalBar(
                scoreCpWhite = state.engineInfo?.scoreCpWhite ?: (state.game.snapshot.materialBalanceWhite * 100),
                mateWhite = state.engineInfo?.mateInWhite
            )

            // Interactive Neon Chessboard
            NeonChessBoard(
                snapshot = state.game.snapshot,
                selectedSquare = state.game.selectedSquare,
                legalMoves = state.game.legalMovesForSelected,
                flipped = state.game.flipped,
                interactive = !state.isEngineThinking && !state.game.snapshot.status.isOver && state.resignResult == null,
                neonIntensity = settings.neonIntensity,
                showCoordinates = settings.showCoordinates,
                showLegalDots = settings.showLegalDots,
                arrows = arrows,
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
                horizontalArrangement = Arrangement.spacedBy(6.dp)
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
                    icon = Icons.Default.SwapVert,
                    label = "Girar",
                    color = TextPrimary,
                    onClick = onFlip,
                    modifier = Modifier.weight(1f).testTag("play_flip_btn")
                )
                ActionPillButton(
                    icon = Icons.Default.BookmarkAdd,
                    label = "PGN",
                    color = NeonAmber,
                    onClick = onSavePgn,
                    modifier = Modifier.weight(1f).testTag("play_save_pgn_btn")
                )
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
                                Text("Blancas", fontWeight = FontWeight.Bold)
                            }
                            Button(
                                onClick = {
                                    showNewGamePicker = false
                                    onNewGame(PieceColor.BLACK)
                                },
                                colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF1E293B), contentColor = TextPrimary),
                                modifier = Modifier
                                    .weight(1f)
                                    .height(48.dp)
                                    .border(1.dp, boardTheme.accentColor, RoundedCornerShape(24.dp))
                            ) {
                                Text("Negras", fontWeight = FontWeight.Bold)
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

            // Time control chips (3s default, configurable!)
            TimePresetRow(
                title = "Tiempo/jugada",
                presets = listOf(1, 3, 5, 6, 10, 14, 20),
                selectedSec = settings.playMoveTimeSec,
                onSelect = onMoveTimeChange
            )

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
