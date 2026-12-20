package com.example.ui.components

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.chess.BoardSnapshot
import com.example.chess.ChessMove
import com.example.chess.Piece
import com.example.chess.PieceColor
import com.example.chess.PieceType
import com.example.chess.squareIndex
import com.example.ui.theme.JetBrainsMonoFamily
import com.example.ui.theme.LocalBoardTheme
import com.example.ui.theme.NeonCrimson
import com.example.ui.theme.NeonEmerald
import com.example.ui.theme.NeonViolet
import com.example.ui.theme.Obsidian800
import com.example.ui.theme.Obsidian900
import com.example.ui.theme.Obsidian950
import com.example.ui.theme.TextPrimary
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.sin

data class BoardArrow(
    val fromSq: Int,
    val toSq: Int,
    val color: Color,
    val widthFactor: Float = 0.14f
)

@Composable
fun NeonChessBoard(
    snapshot: BoardSnapshot,
    selectedSquare: Int?,
    legalMoves: List<ChessMove>,
    flipped: Boolean,
    interactive: Boolean,
    neonIntensity: Float,
    showCoordinates: Boolean,
    showLegalDots: Boolean,
    arrows: List<BoardArrow> = emptyList(),
    onSquareTapped: (Int) -> Unit,
    onMoveDrag: (fromSq: Int, toSq: Int) -> Unit,
    modifier: Modifier = Modifier
) {
    val boardTheme = LocalBoardTheme.current
    val textMeasurer = rememberTextMeasurer()
    val boardDescription = stringResource(R.string.content_desc_chessboard)

    val pulseTransition = rememberInfiniteTransition(label = "check_pulse")
    val pulseAlpha by pulseTransition.animateFloat(
        initialValue = 0.45f,
        targetValue = 0.95f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 700, easing = LinearEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "pulse_alpha"
    )

    var draggingFromSq by remember { mutableStateOf<Int?>(null) }
    var dragPosition by remember { mutableStateOf<Offset?>(null) }

    val legalTargetMap = remember(legalMoves) {
        legalMoves.associateBy { it.to }
    }

    val shape = RoundedCornerShape(14.dp)

    Box(
        modifier = modifier
            .aspectRatio(1f)
            .shadow(
                elevation = (16f * neonIntensity).dp,
                shape = shape,
                ambientColor = boardTheme.borderColor,
                spotColor = boardTheme.borderColor
            )
            .clip(shape)
            .background(Obsidian950)
            .border(
                width = 2.dp,
                brush = Brush.linearGradient(
                    colors = listOf(
                        boardTheme.borderColor.copy(alpha = 0.95f * neonIntensity),
                        boardTheme.borderColor.copy(alpha = 0.55f * neonIntensity),
                        NeonViolet.copy(alpha = 0.85f * neonIntensity)
                    )
                ),
                shape = shape
            )
            .padding(4.dp)
            .semantics { contentDescription = boardDescription }
            .testTag("neon_chessboard")
    ) {
        Canvas(
            modifier = Modifier
                .fillMaxSize()
                .pointerInput(interactive, flipped, snapshot.fen) {
                    if (!interactive) return@pointerInput
                    detectTapGestures { offset ->
                        val sq = offsetToSquare(offset, size.width.toFloat(), size.height.toFloat(), flipped)
                        if (sq in 0..63) {
                            onSquareTapped(sq)
                        }
                    }
                }
                .pointerInput(interactive, flipped, snapshot.fen) {
                    if (!interactive) return@pointerInput
                    detectDragGestures(
                        onDragStart = { startOffset ->
                            val sq = offsetToSquare(startOffset, size.width.toFloat(), size.height.toFloat(), flipped)
                            if (sq in 0..63 && snapshot.pieces[sq] != 0) {
                                draggingFromSq = sq
                                dragPosition = startOffset
                                onSquareTapped(sq)
                            }
                        },
                        onDrag = { change, _ ->
                            change.consume()
                            dragPosition = change.position
                        },
                        onDragEnd = {
                            val from = draggingFromSq
                            val pos = dragPosition
                            if (from != null && pos != null) {
                                val to = offsetToSquare(pos, size.width.toFloat(), size.height.toFloat(), flipped)
                                if (to in 0..63 && to != from) {
                                    onMoveDrag(from, to)
                                }
                            }
                            draggingFromSq = null
                            dragPosition = null
                        },
                        onDragCancel = {
                            draggingFromSq = null
                            dragPosition = null
                        }
                    )
                }
        ) {
            val sqSize = size.width / 8f
            val borderGlowW = (2.4f + 2.6f * neonIntensity)
            val borderCoreW = (0.9f + 0.7f * neonIntensity)
            val lastMove = snapshot.lastMove

            // 1. Draw 64 squares with glowing neon grid borders
            for (displayRow in 0..7) {
                for (displayCol in 0..7) {
                    val file = if (flipped) 7 - displayCol else displayCol
                    val rank = if (flipped) displayRow else 7 - displayRow
                    val sq = squareIndex(file, rank)
                    val isLight = ((file + rank) and 1) == 1

                    val left = displayCol * sqSize
                    val top = displayRow * sqSize
                    val inset = 1.2f
                    val rectTopLeft = Offset(left + inset, top + inset)
                    val rectSize = Size(sqSize - inset * 2f, sqSize - inset * 2f)
                    val corner = CornerRadius(sqSize * 0.08f)

                    // Base tile fill
                    drawRoundRect(
                        color = if (isLight) boardTheme.lightSquare else boardTheme.darkSquare,
                        topLeft = rectTopLeft,
                        size = rectSize,
                        cornerRadius = corner
                    )

                    // Last move highlight
                    if (lastMove != null && (lastMove.from == sq || lastMove.to == sq)) {
                        drawRoundRect(
                            color = boardTheme.lastMoveTint,
                            topLeft = rectTopLeft,
                            size = rectSize,
                            cornerRadius = corner
                        )
                    }

                    // Selected square highlight
                    if (selectedSquare == sq) {
                        drawRoundRect(
                            color = boardTheme.selectedTint,
                            topLeft = rectTopLeft,
                            size = rectSize,
                            cornerRadius = corner
                        )
                    }

                    // Check pulsing neon crimson highlight
                    if (snapshot.checkedKingSquare == sq) {
                        drawRoundRect(
                            brush = Brush.radialGradient(
                                colors = listOf(
                                    NeonCrimson.copy(alpha = 0.85f * pulseAlpha),
                                    NeonCrimson.copy(alpha = 0.15f)
                                ),
                                center = Offset(left + sqSize / 2f, top + sqSize / 2f),
                                radius = sqSize * 0.65f
                            ),
                            topLeft = rectTopLeft,
                            size = rectSize,
                            cornerRadius = corner
                        )
                    }

                    // Outer soft neon border glow per square
                    val sqBorderColor = when {
                        snapshot.checkedKingSquare == sq -> NeonCrimson
                        selectedSquare == sq -> NeonEmerald
                        lastMove != null && (lastMove.from == sq || lastMove.to == sq) -> boardTheme.borderColor
                        else -> boardTheme.borderColor.copy(alpha = 0.42f + 0.35f * neonIntensity)
                    }
                    val glowAlpha = when {
                        snapshot.checkedKingSquare == sq -> 0.55f * pulseAlpha
                        selectedSquare == sq -> 0.65f * neonIntensity
                        lastMove != null && (lastMove.from == sq || lastMove.to == sq) -> 0.48f * neonIntensity
                        else -> 0.22f * neonIntensity
                    }

                    drawRoundRect(
                        color = sqBorderColor.copy(alpha = glowAlpha),
                        topLeft = rectTopLeft,
                        size = rectSize,
                        cornerRadius = corner,
                        style = Stroke(width = borderGlowW)
                    )
                    drawRoundRect(
                        color = sqBorderColor.copy(alpha = (if (selectedSquare == sq) 1f else 0.72f) * neonIntensity),
                        topLeft = rectTopLeft,
                        size = rectSize,
                        cornerRadius = corner,
                        style = Stroke(width = borderCoreW)
                    )

                    // Coordinates inside edge squares
                    if (showCoordinates) {
                        val coordColor = boardTheme.borderColor.copy(alpha = 0.78f)
                        if (displayCol == 0) {
                            val rankLabel = "${rank + 1}"
                            drawText(
                                textMeasurer = textMeasurer,
                                text = rankLabel,
                                topLeft = Offset(left + 4f, top + 3f),
                                style = TextStyle(
                                    color = coordColor,
                                    fontFamily = JetBrainsMonoFamily,
                                    fontWeight = FontWeight.Bold,
                                    fontSize = (sqSize * 0.16f).coerceIn(7f, 11f).sp
                                )
                            )
                        }
                        if (displayRow == 7) {
                            val fileLabel = "${'a' + file}"
                            val res = textMeasurer.measure(
                                fileLabel,
                                style = TextStyle(
                                    color = coordColor,
                                    fontFamily = JetBrainsMonoFamily,
                                    fontWeight = FontWeight.Bold,
                                    fontSize = (sqSize * 0.16f).coerceIn(7f, 11f).sp
                                )
                            )
                            drawText(
                                textMeasurer = textMeasurer,
                                text = fileLabel,
                                topLeft = Offset(left + sqSize - res.size.width - 4f, top + sqSize - res.size.height - 2f),
                                style = TextStyle(
                                    color = coordColor,
                                    fontFamily = JetBrainsMonoFamily,
                                    fontWeight = FontWeight.Bold,
                                    fontSize = (sqSize * 0.16f).coerceIn(7f, 11f).sp
                                )
                            )
                        }
                    }

                    // Draw piece (skip if currently being dragged)
                    val encoded = snapshot.pieces[sq]
                    if (encoded != 0 && sq != draggingFromSq) {
                        val piece = Piece.fromEncoded(encoded)
                        if (piece != null) {
                            drawChessPiece(
                                piece = piece,
                                topLeft = Offset(left, top),
                                squareSize = sqSize,
                                neonAccent = boardTheme.borderColor
                            )
                        }
                    }

                    // Legal move indicators
                    if (showLegalDots && sq in legalTargetMap) {
                        val isCap = legalTargetMap[sq]?.isCapture == true || encoded != 0
                        if (isCap) {
                            drawCircle(
                                color = NeonEmerald.copy(alpha = 0.85f),
                                radius = sqSize * 0.41f,
                                center = Offset(left + sqSize / 2f, top + sqSize / 2f),
                                style = Stroke(width = sqSize * 0.08f)
                            )
                        } else {
                            drawCircle(
                                color = NeonEmerald.copy(alpha = 0.35f),
                                radius = sqSize * 0.22f,
                                center = Offset(left + sqSize / 2f, top + sqSize / 2f)
                            )
                            drawCircle(
                                color = NeonEmerald.copy(alpha = 0.92f),
                                radius = sqSize * 0.125f,
                                center = Offset(left + sqSize / 2f, top + sqSize / 2f)
                            )
                        }
                    }
                }
            }

            // 2. Draw engine / hint neon arrows
            for (arrow in arrows) {
                drawNeonArrow(arrow, sqSize, flipped)
            }

            // 3. Draw actively dragged piece under finger
            val dragSq = draggingFromSq
            val pos = dragPosition
            if (dragSq != null && pos != null) {
                val piece = Piece.fromEncoded(snapshot.pieces[dragSq])
                if (piece != null) {
                    val enlarged = sqSize * 1.18f
                    drawChessPiece(
                        piece = piece,
                        topLeft = Offset(pos.x - enlarged / 2f, pos.y - enlarged * 0.7f),
                        squareSize = enlarged,
                        neonAccent = boardTheme.borderColor
                    )
                }
            }
        }
    }
}

private fun DrawScope.drawNeonArrow(arrow: BoardArrow, sqSize: Float, flipped: Boolean) {
    val start = squareCenter(arrow.fromSq, sqSize, flipped)
    val end = squareCenter(arrow.toSq, sqSize, flipped)
    val angle = atan2(end.y - start.y, end.x - start.x)
    val headLen = sqSize * 0.34f
    val shaftEnd = Offset(end.x - cos(angle) * headLen * 0.65f, end.y - sin(angle) * headLen * 0.65f)
    val strokeW = sqSize * arrow.widthFactor

    // Glow under-stroke
    drawLine(
        color = arrow.color.copy(alpha = 0.32f),
        start = start,
        end = shaftEnd,
        strokeWidth = strokeW * 2.1f,
        cap = StrokeCap.Round
    )
    // Core shaft
    drawLine(
        color = arrow.color.copy(alpha = 0.88f),
        start = start,
        end = shaftEnd,
        strokeWidth = strokeW,
        cap = StrokeCap.Round
    )
    // Arrow head
    val perp = angle + (Math.PI / 2.0).toFloat()
    val halfW = sqSize * (arrow.widthFactor * 1.45f)
    val p1 = end
    val p2 = Offset(shaftEnd.x + cos(perp) * halfW, shaftEnd.y + sin(perp) * halfW)
    val p3 = Offset(shaftEnd.x - cos(perp) * halfW, shaftEnd.y - sin(perp) * halfW)
    val head = Path().apply {
        moveTo(p1.x, p1.y)
        lineTo(p2.x, p2.y)
        lineTo(p3.x, p3.y)
        close()
    }
    drawPath(head, color = arrow.color.copy(alpha = 0.92f))
}

private fun squareCenter(sq: Int, sqSize: Float, flipped: Boolean): Offset {
    val file = sq and 7
    val rank = sq ushr 3
    val col = if (flipped) 7 - file else file
    val row = if (flipped) rank else 7 - rank
    return Offset((col + 0.5f) * sqSize, (row + 0.5f) * sqSize)
}

private fun offsetToSquare(offset: Offset, width: Float, height: Float, flipped: Boolean): Int {
    if (width <= 0f || height <= 0f) return -1
    val col = ((offset.x / width) * 8f).toInt().coerceIn(0, 7)
    val row = ((offset.y / height) * 8f).toInt().coerceIn(0, 7)
    val file = if (flipped) 7 - col else col
    val rank = if (flipped) row else 7 - row
    return squareIndex(file, rank)
}

@Composable
fun PromotionPickerDialog(
    color: PieceColor,
    onSelect: (PieceType) -> Unit,
    onDismiss: () -> Unit
) {
    val boardTheme = LocalBoardTheme.current
    val options = listOf(PieceType.QUEEN, PieceType.ROOK, PieceType.BISHOP, PieceType.KNIGHT)

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = Obsidian900,
        title = {
            Text(
                text = "Coronación de peón",
                style = MaterialTheme.typography.titleLarge,
                color = TextPrimary
            )
        },
        text = {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceEvenly
            ) {
                options.forEach { type ->
                    Surface(
                        color = Obsidian800,
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier
                            .size(64.dp)
                            .border(1.5.dp, boardTheme.borderColor.copy(alpha = 0.7f), RoundedCornerShape(12.dp))
                            .clickable { onSelect(type) }
                            .testTag("promote_${type.symbol.lowercaseChar()}")
                    ) {
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.Center,
                            modifier = Modifier.padding(4.dp)
                        ) {
                            ChessPieceIcon(
                                piece = Piece(color, type),
                                modifier = Modifier.size(40.dp),
                                neonAccent = boardTheme.borderColor
                            )
                            Spacer(modifier = Modifier.height(2.dp))
                            Text(
                                text = type.spanishName.take(3),
                                style = MaterialTheme.typography.labelSmall,
                                color = boardTheme.accentColor
                            )
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) {
                Text("Cancelar", color = boardTheme.accentColor)
            }
        }
    )
}
