package com.example.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import com.example.chess.Piece
import com.example.chess.PieceColor
import com.example.chess.PieceType
import com.example.ui.theme.LocalBoardTheme

@Composable
fun ChessPieceIcon(
    piece: Piece,
    modifier: Modifier = Modifier,
    neonAccent: Color = LocalBoardTheme.current.accentColor
) {
    Canvas(modifier = modifier) {
        drawChessPiece(piece = piece, topLeft = Offset.Zero, squareSize = size.minDimension, neonAccent = neonAccent)
    }
}

/**
 * Draws crisp, Staunton-inspired geometric chess pieces onto a Canvas DrawScope.
 * White pieces use bright pearl-silver gradients with dark slate outlines;
 * Black pieces use deep midnight-graphite fills with luminous rim strokes so both sides
 * remain unmistakably distinct on dark neon-bordered boards.
 */
fun DrawScope.drawChessPiece(
    piece: Piece,
    topLeft: Offset,
    squareSize: Float,
    neonAccent: Color,
    alpha: Float = 1f
) {
    val a = alpha.coerceIn(0f, 1f)
    val s = squareSize
    val ox = topLeft.x
    val oy = topLeft.y
    val px = { x: Float -> ox + x * s }
    val py = { y: Float -> oy + y * s }

    val isWhite = piece.color == PieceColor.WHITE
    val fillBrush = if (isWhite) {
        Brush.verticalGradient(
            colors = listOf(
                Color(0xFFFFFFFF).copy(alpha = a),
                Color(0xFFF1F5F9).copy(alpha = a),
                Color(0xFFCBD5E1).copy(alpha = a)
            ),
            startY = oy + s * 0.10f,
            endY = oy + s * 0.90f
        )
    } else {
        Brush.verticalGradient(
            colors = listOf(
                Color(0xFFEF4444).copy(alpha = a),
                Color(0xFFBE123C).copy(alpha = a),
                Color(0xFF7F1D1D).copy(alpha = a)
            ),
            startY = oy + s * 0.10f,
            endY = oy + s * 0.90f
        )
    }

    val strokeColor = (if (isWhite) Color(0xFF1E293B) else Color(0xFF450A0A)).copy(alpha = a)
    val innerHighlight = if (isWhite) {
        Color(0xFF475569).copy(alpha = 0.72f * a)
    } else {
        Color(0xFFFFD8DB).copy(alpha = 0.80f * a)
    }
    val strokeW = (s * 0.038f).coerceAtLeast(1.5f)
    val detailW = (s * 0.026f).coerceAtLeast(1f)

    // Soft drop shadow for board elevation (skip heavy shadow on translucent ghosts)
    if (a > 0.6f) {
        drawOval(
            color = Color.Black.copy(alpha = (if (isWhite) 0.28f else 0.36f) * a),
            topLeft = Offset(px(0.18f), py(0.80f)),
            size = Size(s * 0.64f, s * 0.14f)
        )
    }

    val strokeStyle = Stroke(width = strokeW, cap = StrokeCap.Round, join = StrokeJoin.Round)
    val detailStyle = Stroke(width = detailW, cap = StrokeCap.Round, join = StrokeJoin.Round)

    when (piece.type) {
        PieceType.PAWN -> {
            // Compact, rounded, unmistakably shorter than the Bishop
            val body = Path().apply {
                moveTo(px(0.26f), py(0.86f))
                lineTo(px(0.74f), py(0.86f))
                quadraticTo(px(0.73f), py(0.74f), px(0.61f), py(0.69f))
                lineTo(px(0.58f), py(0.57f))
                lineTo(px(0.63f), py(0.53f))
                lineTo(px(0.56f), py(0.49f))
                lineTo(px(0.44f), py(0.49f))
                lineTo(px(0.37f), py(0.53f))
                lineTo(px(0.42f), py(0.57f))
                lineTo(px(0.39f), py(0.69f))
                quadraticTo(px(0.27f), py(0.74f), px(0.26f), py(0.86f))
                close()
            }
            drawPath(body, brush = fillBrush)
            drawPath(body, color = strokeColor, style = strokeStyle)
            // Classic round pawn head
            drawCircle(
                brush = fillBrush,
                radius = s * 0.14f,
                center = Offset(px(0.50f), py(0.38f))
            )
            drawCircle(
                color = strokeColor,
                radius = s * 0.14f,
                center = Offset(px(0.50f), py(0.38f)),
                style = strokeStyle
            )
            drawLine(innerHighlight, Offset(px(0.39f), py(0.53f)), Offset(px(0.61f), py(0.53f)), detailW)
            drawLine(innerHighlight, Offset(px(0.32f), py(0.80f)), Offset(px(0.68f), py(0.80f)), detailW)
        }

        PieceType.ROOK -> {
            val path = Path().apply {
                // Base
                moveTo(px(0.20f), py(0.86f))
                lineTo(px(0.80f), py(0.86f))
                lineTo(px(0.76f), py(0.74f))
                lineTo(px(0.66f), py(0.68f))
                lineTo(px(0.63f), py(0.38f))
                lineTo(px(0.74f), py(0.31f))
                lineTo(px(0.74f), py(0.16f))
                lineTo(px(0.63f), py(0.16f))
                lineTo(px(0.63f), py(0.25f))
                lineTo(px(0.55f), py(0.25f))
                lineTo(px(0.55f), py(0.16f))
                lineTo(px(0.45f), py(0.16f))
                lineTo(px(0.45f), py(0.25f))
                lineTo(px(0.37f), py(0.25f))
                lineTo(px(0.37f), py(0.16f))
                lineTo(px(0.26f), py(0.16f))
                lineTo(px(0.26f), py(0.31f))
                lineTo(px(0.37f), py(0.38f))
                lineTo(px(0.34f), py(0.68f))
                lineTo(px(0.24f), py(0.74f))
                close()
            }
            drawPath(path, brush = fillBrush)
            drawPath(path, color = strokeColor, style = strokeStyle)
            drawLine(innerHighlight, Offset(px(0.32f), py(0.34f)), Offset(px(0.68f), py(0.34f)), detailW)
            drawLine(innerHighlight, Offset(px(0.34f), py(0.68f)), Offset(px(0.66f), py(0.68f)), detailW)
            drawLine(innerHighlight, Offset(px(0.25f), py(0.78f)), Offset(px(0.75f), py(0.78f)), detailW)
        }

        PieceType.KNIGHT -> {
            val path = Path().apply {
                moveTo(px(0.22f), py(0.86f))
                lineTo(px(0.78f), py(0.86f))
                lineTo(px(0.75f), py(0.75f))
                cubicTo(px(0.73f), py(0.55f), px(0.74f), py(0.36f), px(0.61f), py(0.23f))
                lineTo(px(0.55f), py(0.14f))
                lineTo(px(0.47f), py(0.21f))
                lineTo(px(0.40f), py(0.16f))
                lineTo(px(0.38f), py(0.26f))
                cubicTo(px(0.29f), py(0.34f), px(0.21f), py(0.45f), px(0.22f), py(0.54f))
                lineTo(px(0.30f), py(0.57f))
                lineTo(px(0.42f), py(0.48f))
                lineTo(px(0.47f), py(0.48f))
                cubicTo(px(0.42f), py(0.57f), px(0.33f), py(0.65f), px(0.26f), py(0.75f))
                close()
            }
            drawPath(path, brush = fillBrush)
            drawPath(path, color = strokeColor, style = strokeStyle)
            // Eye & mane detail
            drawCircle(
                color = (if (isWhite) Color(0xFF0F172A) else neonAccent).copy(alpha = a),
                radius = s * 0.028f,
                center = Offset(px(0.37f), py(0.35f))
            )
            drawLine(innerHighlight, Offset(px(0.26f), py(0.78f)), Offset(px(0.74f), py(0.78f)), detailW)
            val mane = Path().apply {
                moveTo(px(0.54f), py(0.25f))
                quadraticTo(px(0.66f), py(0.42f), px(0.64f), py(0.68f))
            }
            drawPath(mane, color = innerHighlight, style = detailStyle)
        }

        PieceType.BISHOP -> {
            // Tall, pointed classic Staunton mitre with pronounced diagonal notch & collar
            val baseAndMitre = Path().apply {
                // Wide winged plinth
                moveTo(px(0.18f), py(0.86f))
                lineTo(px(0.82f), py(0.86f))
                quadraticTo(px(0.77f), py(0.76f), px(0.65f), py(0.73f))
                // Slender waist
                lineTo(px(0.59f), py(0.59f))
                // Distinct wide collar ridge
                lineTo(px(0.68f), py(0.55f))
                lineTo(px(0.68f), py(0.51f))
                lineTo(px(0.60f), py(0.48f))
                // Right side of pointed mitre with sharp diagonal cut-out notch
                cubicTo(px(0.72f), py(0.40f), px(0.71f), py(0.29f), px(0.66f), py(0.23f))
                // Deep diagonal mitre slit notch
                lineTo(px(0.52f), py(0.35f))
                lineTo(px(0.49f), py(0.32f))
                lineTo(px(0.62f), py(0.19f))
                // Pointed mitre tip
                quadraticTo(px(0.56f), py(0.13f), px(0.50f), py(0.12f))
                // Left smooth almond curve of mitre
                cubicTo(px(0.30f), py(0.20f), px(0.26f), py(0.39f), px(0.40f), py(0.48f))
                lineTo(px(0.32f), py(0.51f))
                lineTo(px(0.32f), py(0.55f))
                lineTo(px(0.41f), py(0.59f))
                lineTo(px(0.35f), py(0.73f))
                quadraticTo(px(0.23f), py(0.76f), px(0.18f), py(0.86f))
                close()
            }
            drawPath(baseAndMitre, brush = fillBrush)
            drawPath(baseAndMitre, color = strokeColor, style = strokeStyle)
            // Small pointed finial bead at very top
            drawCircle(brush = fillBrush, radius = s * 0.048f, center = Offset(px(0.50f), py(0.085f)))
            drawCircle(color = strokeColor, radius = s * 0.048f, center = Offset(px(0.50f), py(0.085f)), style = strokeStyle)
            // Subtle cross emblem on mitre front
            drawLine(innerHighlight, Offset(px(0.44f), py(0.27f)), Offset(px(0.44f), py(0.40f)), detailW * 1.15f)
            drawLine(innerHighlight, Offset(px(0.39f), py(0.33f)), Offset(px(0.49f), py(0.33f)), detailW * 1.15f)
            // Collar & plinth accent lines
            drawLine(innerHighlight, Offset(px(0.33f), py(0.53f)), Offset(px(0.67f), py(0.53f)), detailW)
            drawLine(innerHighlight, Offset(px(0.34f), py(0.73f)), Offset(px(0.66f), py(0.73f)), detailW)
            drawLine(innerHighlight, Offset(px(0.24f), py(0.81f)), Offset(px(0.76f), py(0.81f)), detailW)
        }

        PieceType.QUEEN -> {
            val crown = Path().apply {
                moveTo(px(0.22f), py(0.86f))
                lineTo(px(0.78f), py(0.86f))
                lineTo(px(0.74f), py(0.73f))
                lineTo(px(0.83f), py(0.31f))
                lineTo(px(0.64f), py(0.52f))
                lineTo(px(0.66f), py(0.23f))
                lineTo(px(0.54f), py(0.47f))
                lineTo(px(0.50f), py(0.19f))
                lineTo(px(0.46f), py(0.47f))
                lineTo(px(0.34f), py(0.23f))
                lineTo(px(0.36f), py(0.52f))
                lineTo(px(0.17f), py(0.31f))
                lineTo(px(0.26f), py(0.73f))
                close()
            }
            drawPath(crown, brush = fillBrush)
            drawPath(crown, color = strokeColor, style = strokeStyle)
            // Jewels at crown tips
            val tips = listOf(
                Offset(px(0.17f), py(0.28f)),
                Offset(px(0.34f), py(0.20f)),
                Offset(px(0.50f), py(0.16f)),
                Offset(px(0.66f), py(0.20f)),
                Offset(px(0.83f), py(0.28f))
            )
            tips.forEach { pt ->
                drawCircle(brush = fillBrush, radius = s * 0.042f, center = pt)
                drawCircle(color = strokeColor, radius = s * 0.042f, center = pt, style = detailStyle)
            }
            drawLine(innerHighlight, Offset(px(0.26f), py(0.70f)), Offset(px(0.74f), py(0.70f)), detailW)
            drawLine(innerHighlight, Offset(px(0.24f), py(0.79f)), Offset(px(0.76f), py(0.79f)), detailW)
        }

        PieceType.KING -> {
            // Cross on top
            val crossW = s * 0.06f
            drawRoundRect(
                brush = fillBrush,
                topLeft = Offset(px(0.47f), py(0.10f)),
                size = Size(crossW, s * 0.19f),
                cornerRadius = CornerRadius(s * 0.015f)
            )
            drawRoundRect(
                color = strokeColor,
                topLeft = Offset(px(0.47f), py(0.10f)),
                size = Size(crossW, s * 0.19f),
                cornerRadius = CornerRadius(s * 0.015f),
                style = detailStyle
            )
            drawRoundRect(
                brush = fillBrush,
                topLeft = Offset(px(0.39f), py(0.15f)),
                size = Size(s * 0.22f, s * 0.055f),
                cornerRadius = CornerRadius(s * 0.015f)
            )
            drawRoundRect(
                color = strokeColor,
                topLeft = Offset(px(0.39f), py(0.15f)),
                size = Size(s * 0.22f, s * 0.055f),
                cornerRadius = CornerRadius(s * 0.015f),
                style = detailStyle
            )

            // Crown lobes
            val body = Path().apply {
                moveTo(px(0.23f), py(0.86f))
                lineTo(px(0.77f), py(0.86f))
                lineTo(px(0.74f), py(0.72f))
                cubicTo(px(0.87f), py(0.55f), px(0.85f), py(0.30f), px(0.65f), py(0.31f))
                cubicTo(px(0.57f), py(0.31f), px(0.53f), py(0.36f), px(0.50f), py(0.41f))
                cubicTo(px(0.47f), py(0.36f), px(0.43f), py(0.31f), px(0.35f), py(0.31f))
                cubicTo(px(0.15f), py(0.30f), px(0.13f), py(0.55f), px(0.26f), py(0.72f))
                close()
            }
            drawPath(body, brush = fillBrush)
            drawPath(body, color = strokeColor, style = strokeStyle)
            drawLine(innerHighlight, Offset(px(0.50f), py(0.42f)), Offset(px(0.50f), py(0.68f)), detailW)
            drawLine(innerHighlight, Offset(px(0.27f), py(0.70f)), Offset(px(0.73f), py(0.70f)), detailW)
            drawLine(innerHighlight, Offset(px(0.25f), py(0.79f)), Offset(px(0.75f), py(0.79f)), detailW)
        }
    }
}
