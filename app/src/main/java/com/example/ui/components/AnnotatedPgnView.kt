package com.example.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.EditNote
import androidx.compose.material.icons.filled.FolderOpen
import androidx.compose.material.icons.filled.LiveTv
import androidx.compose.material.icons.filled.MenuBook
import androidx.compose.material.icons.filled.PersonSearch
import androidx.compose.material.icons.filled.RecordVoiceOver
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material.icons.filled.VoiceOverOff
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
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.chess.PgnMoveNode
import com.example.chess.PgnTreeUtils
import com.example.data.AnalysisTargetSide
import com.example.ui.theme.JetBrainsMonoFamily
import com.example.ui.theme.LocalBoardTheme
import com.example.ui.theme.NeonAmber
import com.example.ui.theme.NeonCrimson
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

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun AnnotatedPgnTreePanel(
    moveTree: List<PgnMoveNode>,
    currentNodeId: String?,
    rootComment: String,
    rootEvalCpWhite: Int?,
    rootMateWhite: Int?,
    rootDepth: Int?,
    readerModeEnabled: Boolean,
    isEngineRunning: Boolean,
    onSelectNode: (String?) -> Unit,
    onOpenPgnForReading: () -> Unit,
    onUpdateCurrentComment: (String) -> Unit,
    isAutoplaying: Boolean = false,
    autoplayBanner: String? = null,
    autoplayIsVariation: Boolean = false,
    autoplayDelayMs: Int = 1200,
    analysisTargetSide: String = "AUTO",
    whitePlayerName: String = "Blancas",
    blackPlayerName: String = "Rojas",
    onToggleAutoplay: () -> Unit = {},
    onSelectTargetSide: (String) -> Unit = {},
    pieceVoicesEnabled: Boolean = true,
    onTogglePieceVoices: () -> Unit = {},
    modifier: Modifier = Modifier
) {
    val accent = LocalBoardTheme.current.accentColor
    val stats = remember(moveTree, rootComment, rootEvalCpWhite, rootMateWhite) {
        val base = PgnTreeUtils.computeStats(moveTree)
        val rootEval = if (rootEvalCpWhite != null || rootMateWhite != null) 1 else 0
        base.copy(evalCount = base.evalCount + rootEval)
    }
    var showCommentDialog by remember { mutableStateOf(false) }

    val currentCommentText = remember(moveTree, currentNodeId, rootComment) {
        if (currentNodeId == null) rootComment
        else PgnTreeUtils.findNodeById(moveTree, currentNodeId)?.comment.orEmpty()
    }

    Surface(
        color = Obsidian850,
        shape = RoundedCornerShape(14.dp),
        modifier = modifier
            .fillMaxWidth()
            .border(
                width = 1.2.dp,
                color = if (readerModeEnabled || stats.hasAnnotations) accent.copy(alpha = 0.55f) else Obsidian700,
                shape = RoundedCornerShape(14.dp)
            )
    ) {
        Column(
            modifier = Modifier.padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            // Header row
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.weight(1f)
                ) {
                    Icon(
                        imageVector = Icons.Default.MenuBook,
                        contentDescription = null,
                        tint = if (readerModeEnabled) NeonEmerald else accent,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(Modifier.width(6.dp))
                    Column {
                        Text(
                            text = if (readerModeEnabled && !isEngineRunning) "Lectura PGN · Motor apagado" else "Árbol PGN · Variantes y eval.",
                            style = MaterialTheme.typography.titleSmall,
                            color = TextPrimary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        val meta = buildList {
                            if (stats.evalCount > 0) add("${stats.evalCount} eval")
                            if (stats.variationCount > 0) add("${stats.variationCount} var")
                            if (stats.commentCount > 0) add("${stats.commentCount} com")
                        }
                        if (meta.isNotEmpty()) {
                            Text(
                                text = meta.joinToString(" · "),
                                fontFamily = JetBrainsMonoFamily,
                                fontSize = 10.sp,
                                color = NeonEmerald
                            )
                        }
                    }
                }
                val currentSide = remember(analysisTargetSide) { AnalysisTargetSide.fromId(analysisTargetSide) }
                val nextSide = remember(currentSide) {
                    val vals = AnalysisTargetSide.entries
                    vals[(currentSide.ordinal + 1) % vals.size]
                }
                val sideChipLabel = remember(currentSide, whitePlayerName, blackPlayerName) {
                    if (currentSide == AnalysisTargetSide.AUTO) {
                        val wMe = whitePlayerName.contains("brenerjog", ignoreCase = true)
                        val bMe = blackPlayerName.contains("brenerjog", ignoreCase = true)
                        when {
                            wMe && !bMe -> "Brenerjog (B)"
                            bMe && !wMe -> "Brenerjog (R)"
                            else -> "Auto"
                        }
                    } else {
                        currentSide.label
                    }
                }
                IconButton(
                    onClick = onTogglePieceVoices,
                    modifier = Modifier.testTag("pgn_reader_voice_mute_btn")
                ) {
                    Icon(
                        imageVector = if (pieceVoicesEnabled) Icons.Default.RecordVoiceOver else Icons.Default.VoiceOverOff,
                        contentDescription = if (pieceVoicesEnabled) "Silenciar voces" else "Activar voces",
                        tint = if (pieceVoicesEnabled) NeonViolet else TextMuted,
                        modifier = Modifier.size(19.dp)
                    )
                }
                Surface(
                    color = if (currentSide == AnalysisTargetSide.AUTO) accent.copy(alpha = 0.14f) else Obsidian800,
                    shape = RoundedCornerShape(8.dp),
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .border(1.dp, if (currentSide == AnalysisTargetSide.AUTO) accent.copy(alpha = 0.55f) else Obsidian700, RoundedCornerShape(8.dp))
                        .clickable { onSelectTargetSide(nextSide.id) }
                        .testTag("analysis_target_side_chip")
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 5.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(3.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Default.PersonSearch,
                            contentDescription = "Bando a analizar",
                            tint = if (currentSide == AnalysisTargetSide.AUTO) accent else TextSecondary,
                            modifier = Modifier.size(13.dp)
                        )
                        Text(
                            text = sideChipLabel,
                            fontFamily = JetBrainsMonoFamily,
                            fontSize = 10.sp,
                            fontWeight = FontWeight.Bold,
                            color = if (currentSide == AnalysisTargetSide.AUTO) accent else TextPrimary,
                            maxLines = 1
                        )
                    }
                }
            }

            // TV Autoplay live indicator inside the tree panel
            if (isAutoplaying && !autoplayBanner.isNullOrBlank()) {
                val tvColor = if (autoplayIsVariation) NeonAmber else NeonEmerald
                Surface(
                    color = tvColor.copy(alpha = 0.14f),
                    shape = RoundedCornerShape(8.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .border(1.dp, tvColor.copy(alpha = 0.55f), RoundedCornerShape(8.dp))
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 9.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Icon(Icons.Default.LiveTv, contentDescription = null, tint = tvColor, modifier = Modifier.size(15.dp))
                        Text(
                            text = autoplayBanner,
                            fontFamily = JetBrainsMonoFamily,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Bold,
                            color = tvColor,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f)
                        )
                    }
                }
            }

            // Action row: open small PGN to read + TV Autoplay + edit comment on current move
            val tvSpeedLabel = remember(autoplayDelayMs) { "%.1fs".format(autoplayDelayMs / 1000.0) }
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                OutlinedButton(
                    onClick = onOpenPgnForReading,
                    shape = RoundedCornerShape(8.dp),
                    contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 8.dp),
                    modifier = Modifier
                        .weight(1.05f)
                        .height(48.dp)
                        .testTag("analysis_open_pgn_reader_btn")
                ) {
                    Icon(Icons.Default.FolderOpen, contentDescription = null, tint = NeonEmerald, modifier = Modifier.size(15.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("Abrir PGN", color = NeonEmerald, fontSize = 11.sp, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
                Button(
                    onClick = onToggleAutoplay,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = if (isAutoplaying) NeonCrimson else NeonViolet,
                        contentColor = if (isAutoplaying) Color.White else Obsidian950
                    ),
                    shape = RoundedCornerShape(8.dp),
                    contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 8.dp),
                    modifier = Modifier
                        .weight(0.95f)
                        .height(48.dp)
                        .testTag("analysis_autoplay_tv_btn")
                ) {
                    Icon(
                        imageVector = if (isAutoplaying) Icons.Default.Stop else Icons.Default.LiveTv,
                        contentDescription = if (isAutoplaying) "Detener TV" else "Iniciar Autoplay TV",
                        modifier = Modifier.size(15.dp)
                    )
                    Spacer(Modifier.width(4.dp))
                    Text(
                        text = if (isAutoplaying) "Parar" else "TV $tvSpeedLabel",
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                OutlinedButton(
                    onClick = { showCommentDialog = true },
                    shape = RoundedCornerShape(8.dp),
                    contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 8.dp),
                    modifier = Modifier
                        .weight(0.9f)
                        .height(48.dp)
                        .testTag("analysis_comment_btn")
                ) {
                    Icon(Icons.Default.EditNote, contentDescription = null, tint = NeonAmber, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(3.dp))
                    Text("Comentar", color = NeonAmber, fontSize = 11.sp, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
            }

            // Root comment & eval (position before move 1)
            val rootEvalLabel = PgnTreeUtils.formatEvalShort(rootEvalCpWhite, rootMateWhite)
            if (rootComment.isNotBlank() || rootEvalLabel != null) {
                Surface(
                    color = Obsidian800,
                    shape = RoundedCornerShape(8.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .border(
                            width = if (currentNodeId == null) 1.5.dp else 1.dp,
                            color = if (currentNodeId == null) accent else Obsidian700,
                            shape = RoundedCornerShape(8.dp)
                        )
                        .clickable { onSelectNode(null) }
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 7.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        if (rootEvalLabel != null) {
                            EvalBadge(
                                text = if (rootDepth != null && rootDepth > 0) "$rootEvalLabel/$rootDepth" else rootEvalLabel,
                                cpWhite = rootEvalCpWhite,
                                mateWhite = rootMateWhite
                            )
                        }
                        Text(
                            text = rootComment.ifBlank { "Posición inicial evaluada" },
                            style = MaterialTheme.typography.bodySmall,
                            fontStyle = FontStyle.Italic,
                            color = TextSecondary,
                            modifier = Modifier.weight(1f)
                        )
                    }
                }
            }

            if (moveTree.isEmpty()) {
                Text(
                    text = "Abre un PGN chico (con variantes, comentarios y valoraciones) o mueve piezas en el tablero para armar tu árbol de análisis.",
                    style = MaterialTheme.typography.bodySmall,
                    color = TextMuted
                )
            } else {
                // Recursive move tree rendered cleanly with clickable main line + indented variations
                MoveSequenceBlock(
                    siblings = moveTree,
                    currentNodeId = currentNodeId,
                    depth = 0,
                    forceFirstNumber = true,
                    onSelectNode = onSelectNode
                )
            }
        }
    }

    if (showCommentDialog) {
        var draft by remember(currentCommentText) { mutableStateOf(currentCommentText) }
        val activeMove = remember(moveTree, currentNodeId) {
            PgnTreeUtils.findNodeById(moveTree, currentNodeId)
        }
        AlertDialog(
            onDismissRequest = { showCommentDialog = false },
            containerColor = Obsidian900,
            title = {
                Text(
                    text = if (activeMove != null) {
                        "Comentario · ${activeMove.fullMoveNumber}${if (activeMove.isWhiteMove) "." else "..."} ${activeMove.san}"
                    } else {
                        "Comentario · Posición inicial"
                    },
                    style = MaterialTheme.typography.titleMedium,
                    color = TextPrimary
                )
            },
            text = {
                OutlinedTextField(
                    value = draft,
                    onValueChange = { draft = it },
                    placeholder = { Text("Escribe una idea, plan o nota...") },
                    minLines = 3,
                    maxLines = 6,
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = NeonAmber,
                        unfocusedBorderColor = Obsidian700,
                        focusedTextColor = TextPrimary,
                        unfocusedTextColor = TextPrimary
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("analysis_comment_input")
                )
            },
            dismissButton = {
                TextButton(onClick = { showCommentDialog = false }) {
                    Text("Cancelar", color = TextSecondary)
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        onUpdateCurrentComment(draft)
                        showCommentDialog = false
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = NeonAmber, contentColor = Obsidian950),
                    modifier = Modifier
                        .height(48.dp)
                        .testTag("analysis_comment_save_btn")
                ) {
                    Text("Guardar", fontWeight = FontWeight.Bold)
                }
            }
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun MoveSequenceBlock(
    siblings: List<PgnMoveNode>,
    currentNodeId: String?,
    depth: Int,
    forceFirstNumber: Boolean,
    onSelectNode: (String?) -> Unit
) {
    // Flatten contiguous main-line runs until a comment or variation interrupts flow
    val items = remember(siblings, forceFirstNumber) {
        buildList<LineSegment> {
            var curList = siblings
            var forceNum = forceFirstNumber
            var pendingRun = mutableListOf<Pair<PgnMoveNode, Boolean>>()

            fun flushRun() {
                if (pendingRun.isNotEmpty()) {
                    add(LineSegment.MoveRun(pendingRun.toList()))
                    pendingRun = mutableListOf()
                }
            }

            while (curList.isNotEmpty()) {
                val main = curList.first()
                pendingRun.add(main to forceNum)

                val hasComment = PgnTreeUtils.stripTagsAndCleanComment(main.comment).isNotBlank()
                val hasVariations = curList.size > 1
                var interrupted = false

                if (hasComment) {
                    flushRun()
                    add(LineSegment.CommentBlock(PgnTreeUtils.stripTagsAndCleanComment(main.comment), main.id))
                    interrupted = true
                }
                if (hasVariations) {
                    flushRun()
                    for (i in 1 until curList.size) {
                        add(LineSegment.VariationBlock(curList[i]))
                    }
                    interrupted = true
                }

                curList = main.children
                forceNum = interrupted
            }
            flushRun()
        }
    }

    Column(verticalArrangement = Arrangement.spacedBy(5.dp)) {
        for (segment in items) {
            when (segment) {
                is LineSegment.MoveRun -> {
                    FlowRow(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        segment.entries.forEach { (node, showNum) ->
                            TreeMoveChip(
                                node = node,
                                showNumber = node.isWhiteMove || showNum,
                                selected = node.id == currentNodeId,
                                isVariation = depth > 0,
                                onClick = { onSelectNode(node.id) }
                            )
                        }
                    }
                }
                is LineSegment.CommentBlock -> {
                    Surface(
                        color = if (depth == 0) NeonCyan.copy(alpha = 0.08f) else Obsidian800,
                        shape = RoundedCornerShape(8.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .border(0.75.dp, NeonCyan.copy(alpha = 0.28f), RoundedCornerShape(8.dp))
                            .clickable { onSelectNode(segment.ownerNodeId) }
                    ) {
                        Text(
                            text = segment.text,
                            style = MaterialTheme.typography.bodySmall,
                            fontStyle = FontStyle.Italic,
                            color = TextPrimary.copy(alpha = 0.92f),
                            lineHeight = 17.sp,
                            modifier = Modifier.padding(horizontal = 9.dp, vertical = 6.dp)
                        )
                    }
                }
                is LineSegment.VariationBlock -> {
                    val railColor = when (depth % 3) {
                        0 -> NeonAmber
                        1 -> NeonViolet
                        else -> NeonCyan
                    }
                    val visualIndent = if (depth < 3) 10.dp else 4.dp
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(start = visualIndent)
                            .background(railColor.copy(alpha = 0.06f), RoundedCornerShape(8.dp))
                            .border(0.75.dp, railColor.copy(alpha = 0.28f), RoundedCornerShape(8.dp))
                            .padding(start = 2.dp, end = 6.dp, top = 5.dp, bottom = 5.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .width(2.5.dp)
                                .heightIn(min = 24.dp)
                                .background(railColor, RoundedCornerShape(2.dp))
                        )
                        Spacer(Modifier.width(6.dp))
                        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                            Text(
                                text = "Variante (${segment.head.fullMoveNumber}${if (segment.head.isWhiteMove) "." else "..."} ${segment.head.san})",
                                fontFamily = JetBrainsMonoFamily,
                                fontSize = 9.sp,
                                fontWeight = FontWeight.Bold,
                                color = railColor
                            )
                            val subLine = remember(segment.head) {
                                listOf(segment.head)
                            }
                            VariationChainBlock(
                                head = segment.head,
                                currentNodeId = currentNodeId,
                                depth = depth + 1,
                                onSelectNode = onSelectNode
                            )
                        }
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun VariationChainBlock(
    head: PgnMoveNode,
    currentNodeId: String?,
    depth: Int,
    onSelectNode: (String?) -> Unit
) {
    data class ChainSplit(
        val inlineMoves: List<PgnMoveNode>,
        val stopNodeId: String,
        val stopComment: String,
        val tailSiblings: List<PgnMoveNode>,
        val forceTailNumber: Boolean
    )

    val split = remember(head) {
        val run = mutableListOf(head)
        var cur = head
        var curCmt = PgnTreeUtils.stripTagsAndCleanComment(cur.comment)
        while (curCmt.isBlank() && cur.children.size == 1) {
            cur = cur.children.first()
            run.add(cur)
            curCmt = PgnTreeUtils.stripTagsAndCleanComment(cur.comment)
        }
        ChainSplit(
            inlineMoves = run,
            stopNodeId = cur.id,
            stopComment = curCmt,
            tailSiblings = cur.children,
            forceTailNumber = curCmt.isNotBlank() || cur.children.size > 1
        )
    }

    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(4.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            split.inlineMoves.forEachIndexed { idx, node ->
                TreeMoveChip(
                    node = node,
                    showNumber = idx == 0 || node.isWhiteMove,
                    selected = node.id == currentNodeId,
                    isVariation = true,
                    onClick = { onSelectNode(node.id) }
                )
            }
        }
        if (split.stopComment.isNotBlank()) {
            Text(
                text = split.stopComment,
                style = MaterialTheme.typography.bodySmall,
                fontStyle = FontStyle.Italic,
                color = TextSecondary,
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable { onSelectNode(split.stopNodeId) }
                    .padding(horizontal = 4.dp, vertical = 2.dp)
            )
        }
        if (split.tailSiblings.isNotEmpty()) {
            MoveSequenceBlock(
                siblings = split.tailSiblings,
                currentNodeId = currentNodeId,
                depth = depth,
                forceFirstNumber = split.forceTailNumber,
                onSelectNode = onSelectNode
            )
        }
    }
}

private sealed class LineSegment {
    data class MoveRun(val entries: List<Pair<PgnMoveNode, Boolean>>) : LineSegment()
    data class CommentBlock(val text: String, val ownerNodeId: String) : LineSegment()
    data class VariationBlock(val head: PgnMoveNode) : LineSegment()
}

@Composable
private fun TreeMoveChip(
    node: PgnMoveNode,
    showNumber: Boolean,
    selected: Boolean,
    isVariation: Boolean,
    onClick: () -> Unit
) {
    val accent = LocalBoardTheme.current.accentColor
    val bg = when {
        selected -> accent.copy(alpha = 0.28f)
        isVariation -> Obsidian850
        else -> Obsidian800
    }
    val borderCol = when {
        selected -> accent
        isVariation -> Obsidian700.copy(alpha = 0.85f)
        else -> Obsidian700
    }
    val prefix = if (showNumber) {
        if (node.isWhiteMove) "${node.fullMoveNumber}." else "${node.fullMoveNumber}..."
    } else ""
    val nagGlyph = remember(node.nags, node.classification) {
        val fromNag = node.nags.firstNotNullOfOrNull { PgnTreeUtils.nagToGlyph(it).ifBlank { null } }
        fromNag ?: node.classification?.takeIf { it != com.example.chess.MoveClassification.GOOD && it != com.example.chess.MoveClassification.BEST }?.glyph.orEmpty()
    }
    val evalText = remember(node.evalCpWhite, node.mateWhite) { node.formatEvalShort() }

    Surface(
        color = bg,
        shape = RoundedCornerShape(7.dp),
        modifier = Modifier
            .minimumInteractiveComponentSize()
            .border(if (selected) 1.5.dp else 0.75.dp, borderCol, RoundedCornerShape(7.dp))
            .clickable(onClick = onClick)
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 7.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(3.dp)
        ) {
            if (prefix.isNotEmpty()) {
                Text(
                    text = prefix,
                    fontFamily = JetBrainsMonoFamily,
                    fontSize = 10.sp,
                    color = TextMuted
                )
            }
            Text(
                text = node.san,
                fontFamily = JetBrainsMonoFamily,
                fontSize = 12.sp,
                fontWeight = if (selected) FontWeight.Bold else if (isVariation) FontWeight.Normal else FontWeight.Medium,
                color = if (selected) TextPrimary else if (isVariation) TextSecondary else TextPrimary
            )
            if (nagGlyph.isNotEmpty()) {
                Text(
                    text = nagGlyph,
                    fontFamily = JetBrainsMonoFamily,
                    fontSize = 10.sp,
                    fontWeight = FontWeight.Bold,
                    color = classificationColor(node.classification ?: PgnTreeUtils.classificationFromNags(node.nags))
                )
            }
            if (evalText != null) {
                EvalBadge(
                    text = evalText,
                    cpWhite = node.evalCpWhite,
                    mateWhite = node.mateWhite
                )
            }
        }
    }
}

@Composable
private fun EvalBadge(
    text: String,
    cpWhite: Int?,
    mateWhite: Int?
) {
    val color = when {
        mateWhite != null -> NeonAmber
        (cpWhite ?: 0) >= 60 -> NeonEmerald
        (cpWhite ?: 0) <= -60 -> NeonCrimson
        else -> TextSecondary
    }
    Surface(
        color = color.copy(alpha = 0.14f),
        shape = RoundedCornerShape(4.dp)
    ) {
        Text(
            text = text,
            fontFamily = JetBrainsMonoFamily,
            fontSize = 9.sp,
            fontWeight = FontWeight.Bold,
            color = color,
            modifier = Modifier.padding(horizontal = 4.dp, vertical = 1.dp)
        )
    }
}
