package com.example.ui.components

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.chess.MoveClassification
import com.example.chess.MoveRecord
import com.example.data.UserSettings
import com.example.engine.EngineInfoLine
import com.example.engine.EngineProfile
import com.example.ui.theme.JetBrainsMonoFamily
import com.example.ui.theme.LocalBoardTheme
import com.example.ui.theme.NeonAmber
import com.example.ui.theme.NeonBoardTheme
import com.example.ui.theme.NeonCrimson
import com.example.ui.theme.NeonCyan
import com.example.ui.theme.NeonEmerald
import com.example.ui.theme.NeonViolet
import com.example.ui.theme.Obsidian700
import com.example.ui.theme.Obsidian750
import com.example.ui.theme.Obsidian800
import com.example.ui.theme.Obsidian850
import com.example.ui.theme.Obsidian900
import com.example.ui.theme.Obsidian950
import com.example.ui.theme.TextMuted
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary
import kotlin.math.abs
import kotlin.math.tanh

@Composable
fun HorizontalEvalBar(
    scoreCpWhite: Int,
    mateWhite: Int?,
    modifier: Modifier = Modifier
) {
    val evalDesc = stringResource(R.string.content_desc_eval_bar)
    val targetFraction = when {
        mateWhite != null -> if (mateWhite > 0) 0.98f else 0.02f
        else -> (0.5 + 0.48 * tanh(scoreCpWhite / 420.0)).toFloat().coerceIn(0.03f, 0.97f)
    }
    val whiteFraction by animateFloatAsState(
        targetValue = targetFraction,
        animationSpec = tween(260),
        label = "eval_bar_fraction"
    )
    val scoreText = when {
        mateWhite != null -> if (mateWhite > 0) "+M$mateWhite" else "-M${abs(mateWhite)}"
        scoreCpWhite >= 0 -> "+%.2f".format(scoreCpWhite / 100.0)
        else -> "%.2f".format(scoreCpWhite / 100.0)
    }

    Box(
        modifier = modifier
            .fillMaxWidth()
            .height(24.dp)
            .clip(RoundedCornerShape(8.dp))
            .background(Color(0xFF141B29))
            .border(1.dp, Obsidian700, RoundedCornerShape(8.dp))
            .semantics { contentDescription = evalDesc }
    ) {
        Box(
            modifier = Modifier
                .fillMaxHeight()
                .fillMaxWidth(whiteFraction)
                .background(
                    Brush.horizontalGradient(
                        listOf(Color(0xFFE2E8F0), Color(0xFFF8FAFC))
                    )
                )
        )
        // Center marker
        Box(
            modifier = Modifier
                .align(Alignment.Center)
                .width(1.5.dp)
                .fillMaxHeight()
                .background(NeonCyan.copy(alpha = 0.7f))
        )
        Text(
            text = scoreText,
            fontFamily = JetBrainsMonoFamily,
            fontWeight = FontWeight.Bold,
            fontSize = 11.sp,
            color = if (whiteFraction > 0.5f) Obsidian950 else Color(0xFFF8FAFC),
            modifier = Modifier
                .align(if (whiteFraction > 0.5f) Alignment.CenterStart else Alignment.CenterEnd)
                .padding(horizontal = 8.dp)
        )
    }
}

@Composable
fun RealTimeStatsPanel(
    engine: EngineProfile?,
    info: EngineInfoLine?,
    isThinking: Boolean,
    accentColor: Color = LocalBoardTheme.current.accentColor,
    compact: Boolean = false,
    modifier: Modifier = Modifier
) {
    val wdl = info?.wdlWhite ?: Triple(333, 334, 333)
    val npsText = formatNodes(info?.nps ?: 0L)
    val nodesText = formatNodes(info?.nodes ?: 0L)
    val hashPct = ((info?.hashFullPerMille ?: 0) / 10.0)
    val timeSec = "%.1fs".format((info?.timeMs ?: 0L) / 1000.0)

    Surface(
        color = Obsidian850,
        shape = RoundedCornerShape(14.dp),
        modifier = modifier
            .fillMaxWidth()
            .border(1.dp, accentColor.copy(alpha = if (isThinking) 0.75f else 0.3f), RoundedCornerShape(14.dp))
    ) {
        Column(modifier = Modifier.padding(if (compact) 10.dp else 12.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.weight(1f)
                ) {
                    Box(
                        modifier = Modifier
                            .size(8.dp)
                            .clip(CircleShape)
                            .background(if (isThinking) NeonEmerald else accentColor.copy(alpha = 0.6f))
                    )
                    Spacer(Modifier.width(6.dp))
                    Text(
                        text = engine?.name ?: "Sin motor",
                        style = MaterialTheme.typography.titleSmall,
                        color = TextPrimary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                Spacer(Modifier.width(8.dp))
                Text(
                    text = info?.formatScore() ?: "0.00",
                    fontFamily = JetBrainsMonoFamily,
                    fontWeight = FontWeight.Bold,
                    fontSize = 14.sp,
                    color = when {
                        info?.mateInWhite != null -> NeonAmber
                        (info?.scoreCpWhite ?: 0) > 60 -> NeonEmerald
                        (info?.scoreCpWhite ?: 0) < -60 -> NeonCrimson
                        else -> accentColor
                    }
                )
            }

            Spacer(Modifier.height(6.dp))

            // Spec badges row (Hash, Threads, Ponder)
            Row(
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                StatChip("H:${engine?.hashMb ?: 128}MB", accentColor)
                StatChip("T:${engine?.threads ?: 2}", NeonViolet)
                StatChip(if (engine?.ponder == true) "Ponder ON" else "Sin Ponder", TextSecondary)
                if (isThinking) {
                    StatChip("CALC", NeonEmerald)
                }
            }

            Spacer(Modifier.height(8.dp))

            // Telemetry grid
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                StatMetric("PROF", "${info?.depth ?: 0}/${info?.selDepth ?: 0}")
                StatMetric("NODOS", nodesText)
                StatMetric("NPS", npsText)
                StatMetric("HASH", "%.0f%%".format(hashPct))
                StatMetric("TIEMPO", timeSec)
            }

            // WDL bar
            Spacer(Modifier.height(8.dp))
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(6.dp)
                    .clip(RoundedCornerShape(3.dp))
                    .background(Obsidian700)
            ) {
                val wF = (wdl.first / 1000f).coerceAtLeast(0.01f)
                val dF = (wdl.second / 1000f).coerceAtLeast(0.01f)
                val lF = (wdl.third / 1000f).coerceAtLeast(0.01f)
                Box(Modifier.weight(wF).fillMaxHeight().background(Color(0xFFE2E8F0)))
                Box(Modifier.weight(dF).fillMaxHeight().background(Color(0xFF64748B)))
                Box(Modifier.weight(lF).fillMaxHeight().background(Color(0xFF0F172A)))
            }
            if (!compact) {
                Spacer(Modifier.height(3.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text("G ${wdl.first / 10}%", style = MaterialTheme.typography.labelSmall, color = TextPrimary)
                    Text("T ${wdl.second / 10}%", style = MaterialTheme.typography.labelSmall, color = TextSecondary)
                    Text("P ${wdl.third / 10}%", style = MaterialTheme.typography.labelSmall, color = TextMuted)
                }
            }

            // Best PV line
            if (info != null && info.pvSan.isNotEmpty()) {
                Spacer(Modifier.height(6.dp))
                Text(
                    text = "PV: ${info.pvSan.joinToString(" ")}",
                    fontFamily = JetBrainsMonoFamily,
                    fontSize = 11.sp,
                    color = accentColor.copy(alpha = 0.9f),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}

@Composable
private fun StatChip(label: String, color: Color) {
    Surface(
        color = color.copy(alpha = 0.12f),
        shape = RoundedCornerShape(6.dp),
        modifier = Modifier.border(0.75.dp, color.copy(alpha = 0.4f), RoundedCornerShape(6.dp))
    ) {
        Text(
            text = label,
            fontFamily = JetBrainsMonoFamily,
            fontSize = 9.sp,
            fontWeight = FontWeight.Bold,
            color = color,
            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
        )
    }
}

@Composable
private fun StatMetric(label: String, value: String) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = TextMuted,
            fontSize = 9.sp
        )
        Text(
            text = value,
            fontFamily = JetBrainsMonoFamily,
            fontWeight = FontWeight.Bold,
            fontSize = 12.sp,
            color = TextPrimary
        )
    }
}

@Composable
fun EvalHistoryGraph(
    moves: List<MoveRecord>,
    currentPly: Int,
    onSelectPly: (Int) -> Unit,
    modifier: Modifier = Modifier
) {
    val accent = LocalBoardTheme.current.accentColor
    val points = moves.mapIndexedNotNull { idx, m ->
        m.evalCpWhite?.let { idx + 1 to it }
    }

    Surface(
        color = Obsidian850,
        shape = RoundedCornerShape(12.dp),
        modifier = modifier
            .fillMaxWidth()
            .height(92.dp)
            .border(1.dp, Obsidian700, RoundedCornerShape(12.dp))
    ) {
        if (points.size < 2) {
            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                Text(
                    text = "Gráfica de evaluación en tiempo real (se llena al jugar o analizar)",
                    style = MaterialTheme.typography.bodySmall,
                    color = TextMuted,
                    modifier = Modifier.padding(horizontal = 16.dp)
                )
            }
        } else {
            Canvas(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(horizontal = 10.dp, vertical = 10.dp)
                    .clickable {
                        // Simple click steps through graph if desired
                        val next = if (currentPly < moves.size) currentPly + 1 else 0
                        onSelectPly(next)
                    }
            ) {
                val w = size.width
                val h = size.height
                val midY = h / 2f

                // Zero line
                drawLine(
                    color = Obsidian600Color,
                    start = Offset(0f, midY),
                    end = Offset(w, midY),
                    strokeWidth = 1.5f
                )

                val total = (moves.size).coerceAtLeast(1)
                val linePath = Path()
                val fillPath = Path()

                points.forEachIndexed { i, (ply, cp) ->
                    val x = (ply.toFloat() / total) * w
                    val norm = tanh(cp / 400.0).toFloat()
                    val y = midY - norm * (h * 0.44f)
                    if (i == 0) {
                        linePath.moveTo(x, y)
                        fillPath.moveTo(x, midY)
                        fillPath.lineTo(x, y)
                    } else {
                        linePath.lineTo(x, y)
                        fillPath.lineTo(x, y)
                    }
                    if (ply == currentPly) {
                        drawCircle(color = NeonEmerald, radius = 6f, center = Offset(x, y))
                    }
                }
                val lastX = (points.last().first.toFloat() / total) * w
                fillPath.lineTo(lastX, midY)
                fillPath.close()

                drawPath(
                    path = fillPath,
                    brush = Brush.verticalGradient(
                        listOf(accent.copy(alpha = 0.28f), accent.copy(alpha = 0.04f))
                    )
                )
                drawPath(
                    path = linePath,
                    color = accent,
                    style = Stroke(width = 2.6f, cap = StrokeCap.Round)
                )
            }
        }
    }
}

private val Obsidian600Color = Color(0xFF2B3F66)

@Composable
fun MoveListStrip(
    moves: List<MoveRecord>,
    currentPly: Int,
    onSelectPly: (Int) -> Unit,
    modifier: Modifier = Modifier
) {
    val scrollState = rememberScrollState()
    val accent = LocalBoardTheme.current.accentColor

    LaunchedEffect(moves.size, currentPly) {
        if (currentPly >= moves.size - 1) {
            scrollState.animateScrollTo(scrollState.maxValue)
        }
    }

    Row(
        modifier = modifier
            .fillMaxWidth()
            .horizontalScroll(scrollState)
            .padding(vertical = 4.dp),
        horizontalArrangement = Arrangement.spacedBy(4.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        if (moves.isEmpty()) {
            Text(
                text = "Sin jugadas todavía — toca una pieza o carga un PGN",
                style = MaterialTheme.typography.bodySmall,
                color = TextMuted,
                modifier = Modifier.padding(horizontal = 8.dp, vertical = 10.dp)
            )
        } else {
            moves.forEachIndexed { idx, rec ->
                val ply = idx + 1
                val isSelected = ply == currentPly
                val moveNumPrefix = if (idx % 2 == 0) "${idx / 2 + 1}." else ""
                val badgeColor = classificationColor(rec.classification)

                Surface(
                    color = if (isSelected) accent.copy(alpha = 0.22f) else Obsidian800,
                    shape = RoundedCornerShape(8.dp),
                    modifier = Modifier
                        .border(
                            width = if (isSelected) 1.5.dp else 0.75.dp,
                            color = if (isSelected) accent else Obsidian700,
                            shape = RoundedCornerShape(8.dp)
                        )
                        .clickable { onSelectPly(ply) }
                        .padding(horizontal = 9.dp, vertical = 6.dp)
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        if (moveNumPrefix.isNotEmpty()) {
                            Text(
                                text = "$moveNumPrefix ",
                                fontFamily = JetBrainsMonoFamily,
                                fontSize = 11.sp,
                                color = TextMuted
                            )
                        }
                        Text(
                            text = rec.san,
                            fontFamily = JetBrainsMonoFamily,
                            fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
                            fontSize = 12.sp,
                            color = if (isSelected) TextPrimary else TextSecondary
                        )
                        if (rec.classification != null && rec.classification != MoveClassification.GOOD) {
                            Spacer(Modifier.width(3.dp))
                            Text(
                                text = rec.classification.glyph,
                                fontFamily = JetBrainsMonoFamily,
                                fontWeight = FontWeight.Bold,
                                fontSize = 10.sp,
                                color = badgeColor
                            )
                        }
                    }
                }
            }
        }
    }
}

fun classificationColor(c: MoveClassification?): Color = when (c) {
    MoveClassification.BRILLIANT -> NeonCyan
    MoveClassification.BEST -> NeonEmerald
    MoveClassification.EXCELLENT -> Color(0xFF4ADE80)
    MoveClassification.GOOD -> TextSecondary
    MoveClassification.INACCURACY -> NeonAmber
    MoveClassification.MISTAKE -> Color(0xFFFF8A00)
    MoveClassification.BLUNDER -> NeonCrimson
    null -> TextSecondary
}

fun formatNodes(n: Long): String = when {
    n >= 1_000_000L -> "%.1fM".format(n / 1_000_000.0)
    n >= 1_000L -> "%.1fK".format(n / 1_000.0)
    else -> "$n"
}

@Composable
fun AppearanceSettingsDialog(
    settings: UserSettings,
    onThemeSelect: (String) -> Unit,
    onIntensityChange: (Float) -> Unit,
    onCoordinatesToggle: (Boolean) -> Unit,
    onLegalDotsToggle: (Boolean) -> Unit,
    onSoundToggle: (Boolean) -> Unit,
    onAmbientToggle: (Boolean) -> Unit,
    onHapticsToggle: (Boolean) -> Unit,
    onDismiss: () -> Unit
) {
    val activeTheme = LocalBoardTheme.current

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = Obsidian900,
        title = {
            Text(
                text = "Estilo Neón y Sonidos",
                style = MaterialTheme.typography.titleLarge,
                color = TextPrimary
            )
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text(
                    text = "Color de bordes neón",
                    style = MaterialTheme.typography.titleSmall,
                    color = TextSecondary
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    NeonBoardTheme.entries.forEach { preset ->
                        val selected = preset.id == settings.boardThemeId
                        Surface(
                            color = if (selected) preset.borderColor.copy(alpha = 0.22f) else Obsidian800,
                            shape = RoundedCornerShape(10.dp),
                            modifier = Modifier
                                .weight(1f)
                                .height(48.dp)
                                .border(
                                    width = if (selected) 2.dp else 1.dp,
                                    color = if (selected) preset.borderColor else Obsidian700,
                                    shape = RoundedCornerShape(10.dp)
                                )
                                .clickable { onThemeSelect(preset.id) }
                                .testTag("theme_${preset.id}")
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Text(
                                    text = preset.label.substringBefore(' '),
                                    style = MaterialTheme.typography.labelSmall,
                                    fontWeight = FontWeight.Bold,
                                    color = if (selected) preset.borderColor else TextSecondary,
                                    maxLines = 1
                                )
                            }
                        }
                    }
                }

                Column {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text("Intensidad de brillo neón", style = MaterialTheme.typography.bodyMedium, color = TextPrimary)
                        Text(
                            "${(settings.neonIntensity * 100).toInt()}%",
                            fontFamily = JetBrainsMonoFamily,
                            color = activeTheme.accentColor,
                            fontSize = 12.sp
                        )
                    }
                    Slider(
                        value = settings.neonIntensity,
                        onValueChange = onIntensityChange,
                        valueRange = 0.25f..1.0f,
                        colors = SliderDefaults.colors(
                            thumbColor = activeTheme.accentColor,
                            activeTrackColor = activeTheme.accentColor
                        )
                    )
                }

                ToggleRow("Sonidos de movimiento", settings.soundEnabled, onSoundToggle)
                ToggleRow("Sonido ambiental aleatorio", settings.ambientSoundEnabled, onAmbientToggle)
                ToggleRow("Vibración háptica", settings.hapticsEnabled, onHapticsToggle)
                ToggleRow("Coordenadas (a-h, 1-8)", settings.showCoordinates, onCoordinatesToggle)
                ToggleRow("Indicadores de jugadas legales", settings.showLegalDots, onLegalDotsToggle)
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) {
                Text("Listo", color = activeTheme.accentColor, fontWeight = FontWeight.Bold)
            }
        }
    )
}

@Composable
private fun ToggleRow(label: String, checked: Boolean, onChange: (Boolean) -> Unit) {
    val active = LocalBoardTheme.current.accentColor
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(label, style = MaterialTheme.typography.bodyMedium, color = TextPrimary, modifier = Modifier.weight(1f))
        Switch(
            checked = checked,
            onCheckedChange = onChange,
            colors = SwitchDefaults.colors(
                checkedThumbColor = Obsidian950,
                checkedTrackColor = active,
                uncheckedThumbColor = TextSecondary,
                uncheckedTrackColor = Obsidian750
            )
        )
    }
}
