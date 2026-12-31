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
import android.content.Intent
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Analytics
import androidx.compose.material.icons.filled.BookmarkAdd
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.FolderOpen
import androidx.compose.material.icons.filled.RecordVoiceOver
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.Shuffle
import androidx.compose.material.icons.filled.SkipNext
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.AnnotatedString
import com.example.R
import com.example.audio.VoiceTeamFilter
import com.example.chess.ChessBoard
import com.example.chess.MoveClassification
import com.example.chess.MoveRecord
import com.example.chess.PieceType
import com.example.data.AnalysisTargetSide
import com.example.data.LargePgnDatabaseInfo
import com.example.data.MatchRecordEntity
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
import kotlin.math.roundToInt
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
                Box(Modifier.weight(lF).fillMaxHeight().background(Color(0xFFC81E28)))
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
    currentTrackLabel: String,
    currentTrackCategory: String,
    onThemeSelect: (String) -> Unit,
    onIntensityChange: (Float) -> Unit,
    onVolumeChange: (Float) -> Unit,
    onNextTrack: () -> Unit,
    onCracksToggle: (Boolean) -> Unit,
    onCoordinatesToggle: (Boolean) -> Unit,
    onLegalDotsToggle: (Boolean) -> Unit,
    onSoundToggle: (Boolean) -> Unit,
    onAmbientToggle: (Boolean) -> Unit,
    onHapticsToggle: (Boolean) -> Unit,
    onPgnReaderToggle: (Boolean) -> Unit,
    onOpenPgnForReading: (android.net.Uri) -> Unit,
    onAlwaysShowBestToggle: (Boolean) -> Unit,
    onAutoplayDelayChange: (Int) -> Unit,
    onAnalysisTargetSideSelect: (String) -> Unit,
    onPieceVoicesToggle: (Boolean) -> Unit,
    onVoiceTeamFilterSelect: (String) -> Unit,
    onVoiceEngineSideSelect: (String) -> Unit,
    onPreviewPieceVoice: (PieceType) -> Unit,
    hasCustomRawVoiceClips: Boolean,
    onDismiss: () -> Unit
) {
    val activeTheme = LocalBoardTheme.current
    val readerPgnPicker = androidx.activity.compose.rememberLauncherForActivityResult(
        contract = androidx.activity.result.contract.ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            onOpenPgnForReading(uri)
            onDismiss()
        }
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = Obsidian900,
        title = {
            Text(
                text = "Estilo, Tablero y Sonidos",
                style = MaterialTheme.typography.titleLarge,
                color = TextPrimary
            )
        },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 460.dp)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text(
                    text = "Tema del tablero",
                    style = MaterialTheme.typography.titleSmall,
                    color = TextSecondary
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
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
                            Box(contentAlignment = Alignment.Center, modifier = Modifier.padding(horizontal = 2.dp)) {
                                Text(
                                    text = preset.label.substringBefore(' '),
                                    style = MaterialTheme.typography.labelSmall,
                                    fontWeight = FontWeight.Bold,
                                    color = if (selected) preset.borderColor else TextSecondary,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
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

                Column {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text("Volumen general", style = MaterialTheme.typography.bodyMedium, color = TextPrimary)
                        Text(
                            "${(settings.audioVolume * 100).toInt()}%",
                            fontFamily = JetBrainsMonoFamily,
                            color = activeTheme.accentColor,
                            fontSize = 12.sp
                        )
                    }
                    Slider(
                        value = settings.audioVolume,
                        onValueChange = onVolumeChange,
                        valueRange = 0.1f..1.0f,
                        colors = SliderDefaults.colors(
                            thumbColor = activeTheme.accentColor,
                            activeTrackColor = activeTheme.accentColor
                        )
                    )
                }

                // Current ambient soundtrack row + random skip
                Surface(
                    color = Obsidian800,
                    shape = RoundedCornerShape(10.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .border(1.dp, activeTheme.accentColor.copy(alpha = 0.35f), RoundedCornerShape(10.dp))
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 10.dp, vertical = 6.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Pista actual ($currentTrackCategory · sin voz)",
                                style = MaterialTheme.typography.labelSmall,
                                color = TextMuted,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = currentTrackLabel,
                                style = MaterialTheme.typography.bodySmall,
                                fontWeight = FontWeight.Bold,
                                color = activeTheme.accentColor,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        Spacer(Modifier.width(8.dp))
                        Surface(
                            color = activeTheme.accentColor.copy(alpha = 0.18f),
                            shape = RoundedCornerShape(8.dp),
                            modifier = Modifier
                                .height(48.dp)
                                .border(1.dp, activeTheme.accentColor.copy(alpha = 0.6f), RoundedCornerShape(8.dp))
                                .clickable(onClick = onNextTrack)
                                .testTag("skip_ambient_track_btn")
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier.padding(horizontal = 10.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Default.SkipNext,
                                    contentDescription = "Cambiar pista",
                                    tint = activeTheme.accentColor,
                                    modifier = Modifier.size(18.dp)
                                )
                                Spacer(Modifier.width(2.dp))
                                Text(
                                    text = "Cambiar",
                                    style = MaterialTheme.typography.labelSmall,
                                    fontWeight = FontWeight.Bold,
                                    color = activeTheme.accentColor
                                )
                            }
                        }
                    }
                }

                ToggleRow("Grietas de piso usado", settings.showCracks, onCracksToggle)
                ToggleRow("Sonidos de movimiento", settings.soundEnabled, onSoundToggle)
                ToggleRow("Música ambiental aleatoria (13 pistas)", settings.ambientSoundEnabled, onAmbientToggle)
                ToggleRow("Vibración háptica", settings.hapticsEnabled, onHapticsToggle)
                ToggleRow("Coordenadas (a-h, 1-8)", settings.showCoordinates, onCoordinatesToggle)
                ToggleRow("Indicadores de jugadas legales", settings.showLegalDots, onLegalDotsToggle)

                Spacer(Modifier.height(4.dp))
                // Epic Piece Voices Settings Card
                Surface(
                    color = Obsidian800,
                    shape = RoundedCornerShape(10.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .border(1.dp, NeonViolet.copy(alpha = 0.45f), RoundedCornerShape(10.dp))
                ) {
                    Column(
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Default.RecordVoiceOver,
                                contentDescription = null,
                                tint = NeonViolet,
                                modifier = Modifier.size(16.dp)
                            )
                            Text(
                                text = "Voces Épicas de Piezas",
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.Bold,
                                color = NeonViolet
                            )
                        }
                        ToggleRow("Activar voces de película/anime", settings.pieceVoicesEnabled, onPieceVoicesToggle)
                        Text(
                            text = "Mismos perfiles épicos para claras y rojas. Jugar siempre suena tu lado; en Duelo UCI y PGN/Autoplay elige el filtro:",
                            style = MaterialTheme.typography.labelSmall,
                            color = TextMuted
                        )
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(5.dp)
                        ) {
                            VoiceTeamFilter.entries.forEach { filter ->
                                val selected = VoiceTeamFilter.fromId(settings.voiceTeamFilter) == filter
                                Surface(
                                    color = if (selected) NeonViolet.copy(alpha = 0.24f) else Obsidian850,
                                    shape = RoundedCornerShape(8.dp),
                                    modifier = Modifier
                                        .weight(1f)
                                        .height(48.dp)
                                        .border(
                                            width = if (selected) 1.5.dp else 1.dp,
                                            color = if (selected) NeonViolet else Obsidian700,
                                            shape = RoundedCornerShape(8.dp)
                                        )
                                        .clickable { onVoiceTeamFilterSelect(filter.id) }
                                        .testTag("settings_voice_filter_${filter.id.lowercase()}")
                                ) {
                                    Box(contentAlignment = Alignment.Center, modifier = Modifier.padding(horizontal = 2.dp)) {
                                        Text(
                                            text = filter.label,
                                            fontSize = 11.sp,
                                            fontWeight = FontWeight.Bold,
                                            color = if (selected) NeonViolet else TextSecondary,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                }
                            }
                        }
                        if (VoiceTeamFilter.fromId(settings.voiceTeamFilter) != VoiceTeamFilter.AMBOS_BANDOS) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(5.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text("Duelo UCI:", style = MaterialTheme.typography.labelSmall, color = TextSecondary)
                                listOf("WHITE" to "Claras", "BLACK" to "Rojas").forEach { (id, label) ->
                                    val selected = settings.voiceEngineSide.equals(id, ignoreCase = true)
                                    Surface(
                                        color = if (selected) activeTheme.accentColor.copy(alpha = 0.22f) else Obsidian850,
                                        shape = RoundedCornerShape(8.dp),
                                        modifier = Modifier
                                            .weight(1f)
                                            .height(48.dp)
                                            .border(
                                                width = if (selected) 1.5.dp else 1.dp,
                                                color = if (selected) activeTheme.accentColor else Obsidian700,
                                                shape = RoundedCornerShape(8.dp)
                                            )
                                            .clickable { onVoiceEngineSideSelect(id) }
                                            .testTag("settings_voice_engine_${id.lowercase()}")
                                    ) {
                                        Box(contentAlignment = Alignment.Center) {
                                            Text(
                                                text = label,
                                                fontSize = 11.sp,
                                                fontWeight = FontWeight.Bold,
                                                color = if (selected) activeTheme.accentColor else TextSecondary,
                                                maxLines = 1
                                            )
                                        }
                                    }
                                }
                            }
                        }
                        Text("Probar voz (jaque):", style = MaterialTheme.typography.labelSmall, color = TextSecondary)
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            val pieces = listOf(
                                PieceType.PAWN to "♙",
                                PieceType.KNIGHT to "♘",
                                PieceType.BISHOP to "♗",
                                PieceType.ROOK to "♖",
                                PieceType.QUEEN to "♕",
                                PieceType.KING to "♔"
                            )
                            pieces.forEach { (type, glyph) ->
                                Surface(
                                    color = Obsidian850,
                                    shape = RoundedCornerShape(8.dp),
                                    modifier = Modifier
                                        .weight(1f)
                                        .height(48.dp)
                                        .border(1.dp, Obsidian700, RoundedCornerShape(8.dp))
                                        .clickable { onPreviewPieceVoice(type) }
                                        .testTag("settings_voice_preview_${type.name.lowercase()}")
                                ) {
                                    Box(contentAlignment = Alignment.Center) {
                                        Text(text = glyph, fontSize = 18.sp, color = TextPrimary)
                                    }
                                }
                            }
                        }
                        Text(
                            text = if (hasCustomRawVoiceClips) {
                                "Audio: clips res/raw/ (SoundPool cero lag) + fallback TTS"
                            } else {
                                "Audio: TTS nativo (QUEUE_FLUSH cero lag) · listo para clips res/raw/"
                            },
                            fontFamily = JetBrainsMonoFamily,
                            fontSize = 9.sp,
                            color = TextMuted
                        )
                    }
                }

                Spacer(Modifier.height(4.dp))
                Surface(
                    color = Obsidian800,
                    shape = RoundedCornerShape(10.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .border(1.dp, Obsidian700, RoundedCornerShape(10.dp))
                ) {
                    Column(
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Text(
                            text = "Lectura / Análisis PGN (avanzado)",
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.Bold,
                            color = TextSecondary
                        )
                        ToggleRow("Solo lectura (variantes y com.)", settings.pgnReaderMode, onPgnReaderToggle)
                        ToggleRow("Mostrar siempre el mejor movimiento", settings.alwaysShowBestMove, onAlwaysShowBestToggle)
                        Text(
                            text = "Si se activa, muestra la mejor jugada incluso en movimientos buenos o excelentes.",
                            style = MaterialTheme.typography.labelSmall,
                            color = TextMuted
                        )
                        Spacer(Modifier.height(2.dp))
                        Column {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Text("Velocidad Autoplay TV", style = MaterialTheme.typography.bodySmall, color = TextPrimary)
                                Text(
                                    text = "%.1fs / mov".format(settings.autoplayDelayMs / 1000.0),
                                    fontFamily = JetBrainsMonoFamily,
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 11.sp,
                                    color = NeonEmerald
                                )
                            }
                            Slider(
                                value = (settings.autoplayDelayMs / 1000f).coerceIn(0.5f, 4.0f),
                                onValueChange = { onAutoplayDelayChange((it * 1000f).roundToInt()) },
                                valueRange = 0.5f..4.0f,
                                steps = 34,
                                colors = SliderDefaults.colors(
                                    thumbColor = NeonEmerald,
                                    activeTrackColor = NeonEmerald
                                ),
                                modifier = Modifier.testTag("settings_autoplay_speed_slider")
                            )
                        }
                        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Text("Bando a analizar (PGN Full)", style = MaterialTheme.typography.bodySmall, color = TextPrimary)
                            Text(
                                text = "Auto detecta a Brenerjog en el PGN.",
                                style = MaterialTheme.typography.labelSmall,
                                color = TextMuted
                            )
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(5.dp)
                            ) {
                                AnalysisTargetSide.entries.forEach { side ->
                                    val selected = AnalysisTargetSide.fromId(settings.analysisTargetSide) == side
                                    Surface(
                                        color = if (selected) activeTheme.accentColor.copy(alpha = 0.22f) else Obsidian850,
                                        shape = RoundedCornerShape(8.dp),
                                        modifier = Modifier
                                            .weight(1f)
                                            .height(48.dp)
                                            .border(
                                                width = if (selected) 1.5.dp else 1.dp,
                                                color = if (selected) activeTheme.accentColor else Obsidian700,
                                                shape = RoundedCornerShape(8.dp)
                                            )
                                            .clickable { onAnalysisTargetSideSelect(side.id) }
                                            .testTag("settings_target_side_${side.id.lowercase()}")
                                    ) {
                                        Box(contentAlignment = Alignment.Center, modifier = Modifier.padding(horizontal = 2.dp)) {
                                            Text(
                                                text = side.label,
                                                fontSize = 11.sp,
                                                fontWeight = FontWeight.Bold,
                                                color = if (selected) activeTheme.accentColor else TextSecondary,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                        }
                                    }
                                }
                            }
                        }
                        OutlinedButton(
                            onClick = { readerPgnPicker.launch(arrayOf("*/*")) },
                            shape = RoundedCornerShape(8.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(48.dp)
                                .testTag("settings_open_pgn_reader_btn")
                        ) {
                            Icon(
                                imageVector = Icons.Default.FolderOpen,
                                contentDescription = null,
                                tint = NeonEmerald,
                                modifier = Modifier.size(16.dp)
                            )
                            Spacer(Modifier.width(6.dp))
                            Text(
                                text = "Abrir PGN chico para leer",
                                color = NeonEmerald,
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Bold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }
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
fun FenPasteDialog(
    currentFen: String,
    modeLabel: String,
    onLoadFen: (String) -> Unit,
    onDismiss: () -> Unit
) {
    val activeTheme = LocalBoardTheme.current
    val clipboard = LocalClipboardManager.current
    var fenInput by remember { mutableStateOf("") }
    var copiedFeedback by remember { mutableStateOf(false) }

    val trimmed = fenInput.trim()
    val isValidFen = remember(trimmed) {
        if (trimmed.isEmpty()) false
        else ChessBoard().loadFen(trimmed)
    }

    val presets = listOf(
        "Inicial" to ChessBoard.STARTING_FEN,
        "Final R+P" to "8/4k3/8/8/4P3/4K3/8/8 w - - 0 1",
        "Mate en 2" to "r1bqkb1r/pppp1ppp/2n2n2/4p2Q/2B1P3/8/PPPP1PPP/RNB1K1NR w KQkq - 4 4"
    )

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = Obsidian900,
        title = {
            Text(
                text = "Posición FEN · $modeLabel",
                style = MaterialTheme.typography.titleLarge,
                color = TextPrimary
            )
        },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 420.dp)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text("FEN actual:", style = MaterialTheme.typography.labelSmall, color = TextSecondary)
                Surface(
                    color = Obsidian800,
                    shape = RoundedCornerShape(8.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .border(1.dp, Obsidian700, RoundedCornerShape(8.dp))
                ) {
                    Row(
                        modifier = Modifier.padding(start = 10.dp, end = 4.dp, top = 4.dp, bottom = 4.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = currentFen,
                            fontFamily = JetBrainsMonoFamily,
                            fontSize = 10.sp,
                            color = TextPrimary,
                            modifier = Modifier.weight(1f),
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis
                        )
                        TextButton(
                            onClick = {
                                clipboard.setText(AnnotatedString(currentFen))
                                copiedFeedback = true
                            },
                            modifier = Modifier.height(48.dp)
                        ) {
                            Icon(Icons.Default.ContentCopy, contentDescription = "Copiar FEN", tint = activeTheme.accentColor, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(4.dp))
                            Text(if (copiedFeedback) "Copiado" else "Copiar", color = activeTheme.accentColor, fontSize = 11.sp)
                        }
                    }
                }

                OutlinedTextField(
                    value = fenInput,
                    onValueChange = { fenInput = it },
                    label = { Text("Pegar FEN universal") },
                    placeholder = { Text("rnbqkbnr/pppppppp/...", fontFamily = JetBrainsMonoFamily, fontSize = 11.sp) },
                    singleLine = false,
                    maxLines = 3,
                    isError = trimmed.isNotEmpty() && !isValidFen,
                    supportingText = {
                        when {
                            trimmed.isEmpty() -> Text("Pega cualquier FEN o toca un ejemplo rápido.", color = TextMuted)
                            isValidFen -> Text("FEN válido ✓", color = NeonEmerald)
                            else -> Text("FEN inválido. Verifica las 8 filas y el turno.", color = NeonCrimson)
                        }
                    },
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = activeTheme.accentColor,
                        unfocusedBorderColor = Obsidian700,
                        focusedTextColor = TextPrimary,
                        unfocusedTextColor = TextPrimary,
                        focusedLabelColor = activeTheme.accentColor,
                        unfocusedLabelColor = TextSecondary
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("fen_input_field")
                )

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    OutlinedButton(
                        onClick = {
                            val pasted = clipboard.getText()?.text?.trim().orEmpty()
                            if (pasted.isNotEmpty()) fenInput = pasted
                        },
                        modifier = Modifier.height(48.dp)
                    ) {
                        Text("Pegar", color = activeTheme.accentColor, fontSize = 12.sp)
                    }
                    Row(
                        modifier = Modifier
                            .weight(1f)
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        presets.forEach { (label, fen) ->
                            Surface(
                                color = Obsidian800,
                                shape = RoundedCornerShape(8.dp),
                                modifier = Modifier
                                    .height(48.dp)
                                    .border(1.dp, Obsidian700, RoundedCornerShape(8.dp))
                                    .clickable { fenInput = fen }
                                    .padding(horizontal = 10.dp)
                            ) {
                                Box(contentAlignment = Alignment.Center) {
                                    Text(label, style = MaterialTheme.typography.labelSmall, color = TextPrimary, maxLines = 1)
                                }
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
                    if (isValidFen) {
                        onLoadFen(trimmed)
                        onDismiss()
                    }
                },
                enabled = isValidFen,
                colors = ButtonDefaults.buttonColors(containerColor = activeTheme.accentColor, contentColor = Obsidian950),
                modifier = Modifier
                    .height(48.dp)
                    .testTag("fen_load_confirm_btn")
            ) {
                Text("Cargar FEN", fontWeight = FontWeight.Bold)
            }
        }
    )
}

@Composable
fun MatchPgnDialog(
    record: MatchRecordEntity,
    onSaveToLibrary: () -> Unit,
    onAnalyze: () -> Unit,
    onDismiss: () -> Unit
) {
    val activeTheme = LocalBoardTheme.current
    val clipboard = LocalClipboardManager.current
    val context = LocalContext.current
    var copied by remember { mutableStateOf(false) }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = Obsidian900,
        title = {
            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(
                    text = "${record.engineWhiteName} vs ${record.engineBlackName}",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    color = TextPrimary,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = "Resultado: ${record.result} · ${record.movesCount} jugadas · ${record.moveTimeSec}s/jug",
                    fontFamily = JetBrainsMonoFamily,
                    fontSize = 11.sp,
                    color = NeonAmber
                )
            }
        },
        text = {
            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Surface(
                    color = Obsidian950,
                    shape = RoundedCornerShape(10.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 120.dp, max = 260.dp)
                        .border(1.dp, Obsidian700, RoundedCornerShape(10.dp))
                ) {
                    Text(
                        text = record.rawPgn.ifBlank { "(Sin jugadas registradas en este duelo)" },
                        fontFamily = JetBrainsMonoFamily,
                        fontSize = 11.sp,
                        lineHeight = 16.sp,
                        color = TextPrimary,
                        modifier = Modifier
                            .fillMaxWidth()
                            .verticalScroll(rememberScrollState())
                            .padding(10.dp)
                    )
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Surface(
                        color = Obsidian800,
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier
                            .weight(1f)
                            .height(48.dp)
                            .border(1.dp, activeTheme.accentColor.copy(alpha = 0.55f), RoundedCornerShape(10.dp))
                            .clickable {
                                clipboard.setText(AnnotatedString(record.rawPgn))
                                copied = true
                            }
                            .testTag("match_pgn_copy_btn")
                    ) {
                        Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) {
                            Icon(Icons.Default.ContentCopy, contentDescription = "Copiar PGN", tint = activeTheme.accentColor, modifier = Modifier.size(16.dp))
                            Text(if (copied) "Copiado" else "Copiar", fontSize = 10.sp, color = TextPrimary, maxLines = 1)
                        }
                    }
                    Surface(
                        color = Obsidian800,
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier
                            .weight(1f)
                            .height(48.dp)
                            .border(1.dp, Obsidian700, RoundedCornerShape(10.dp))
                            .clickable {
                                val sendIntent = Intent(Intent.ACTION_SEND).apply {
                                    type = "text/plain"
                                    putExtra(Intent.EXTRA_SUBJECT, "${record.engineWhiteName} vs ${record.engineBlackName} (${record.result})")
                                    putExtra(Intent.EXTRA_TEXT, record.rawPgn)
                                }
                                context.startActivity(Intent.createChooser(sendIntent, "Compartir PGN"))
                            }
                            .testTag("match_pgn_share_btn")
                    ) {
                        Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) {
                            Icon(Icons.Default.Share, contentDescription = "Compartir PGN", tint = TextPrimary, modifier = Modifier.size(16.dp))
                            Text("Compartir", fontSize = 10.sp, color = TextPrimary, maxLines = 1)
                        }
                    }
                    Surface(
                        color = Obsidian800,
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier
                            .weight(1f)
                            .height(48.dp)
                            .border(1.dp, NeonAmber.copy(alpha = 0.55f), RoundedCornerShape(10.dp))
                            .clickable {
                                onSaveToLibrary()
                                onDismiss()
                            }
                            .testTag("match_pgn_save_btn")
                    ) {
                        Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) {
                            Icon(Icons.Default.BookmarkAdd, contentDescription = "Guardar en PGN", tint = NeonAmber, modifier = Modifier.size(16.dp))
                            Text("Guardar", fontSize = 10.sp, color = TextPrimary, maxLines = 1)
                        }
                    }
                    Surface(
                        color = Obsidian800,
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier
                            .weight(1f)
                            .height(48.dp)
                            .border(1.dp, NeonEmerald.copy(alpha = 0.55f), RoundedCornerShape(10.dp))
                            .clickable {
                                onAnalyze()
                                onDismiss()
                            }
                            .testTag("match_pgn_analyze_btn")
                    ) {
                        Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) {
                            Icon(Icons.Default.Analytics, contentDescription = "Analizar duelo", tint = NeonEmerald, modifier = Modifier.size(16.dp))
                            Text("Analizar", fontSize = 10.sp, color = TextPrimary, maxLines = 1)
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) {
                Text("Cerrar", color = activeTheme.accentColor, fontWeight = FontWeight.Bold)
            }
        }
    )
}

@Composable
fun LargePgnRandomStrip(
    db: LargePgnDatabaseInfo,
    currentIndex: Int?,
    onNextRandom: () -> Unit,
    filterSummary: String = "",
    modifier: Modifier = Modifier
) {
    val accent = LocalBoardTheme.current.accentColor
    Surface(
        color = Obsidian850,
        shape = RoundedCornerShape(10.dp),
        modifier = modifier
            .fillMaxWidth()
            .border(1.dp, accent.copy(alpha = 0.45f), RoundedCornerShape(10.dp))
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
                    text = db.displayName,
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = FontWeight.Bold,
                    color = TextPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = if (currentIndex != null) {
                        "Partida #${"%,d".format(currentIndex + 1)} / ${"%,d".format(db.gameCount)}"
                    } else {
                        "${"%,d".format(db.gameCount)} partidas indexadas"
                    },
                    fontFamily = JetBrainsMonoFamily,
                    fontSize = 10.sp,
                    color = NeonEmerald,
                    maxLines = 1
                )
                if (filterSummary.isNotBlank()) {
                    Text(
                        text = "Filtro: $filterSummary",
                        fontFamily = JetBrainsMonoFamily,
                        fontSize = 9.sp,
                        color = NeonAmber,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
            Spacer(Modifier.width(8.dp))
            Button(
                onClick = onNextRandom,
                colors = ButtonDefaults.buttonColors(containerColor = accent, contentColor = Obsidian950),
                shape = RoundedCornerShape(8.dp),
                modifier = Modifier
                    .height(48.dp)
                    .testTag("next_random_pgn_btn")
            ) {
                Icon(Icons.Default.Shuffle, contentDescription = "Siguiente partida aleatoria", modifier = Modifier.size(16.dp))
                Spacer(Modifier.width(4.dp))
                Text("Sig. aleatoria", fontWeight = FontWeight.Bold, fontSize = 12.sp, maxLines = 1)
            }
        }
    }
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
