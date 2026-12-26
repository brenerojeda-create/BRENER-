package com.example.ui.screens

import android.content.Intent
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Analytics
import androidx.compose.material.icons.filled.ChevronLeft
import androidx.compose.material.icons.filled.ChevronRight
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.ContentPaste
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Description
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.FilterList
import androidx.compose.material.icons.filled.FolderOpen
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.Shuffle
import androidx.compose.material.icons.filled.SportsEsports
import androidx.compose.material.icons.filled.Storage
import androidx.compose.material.icons.filled.UploadFile
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.LargePgnDatabaseInfo
import com.example.data.LargePgnRepository
import com.example.data.LargePgnSummary
import com.example.data.PieceMaterialFilter
import com.example.data.SavedPgnEntity
import com.example.ui.AppTab
import com.example.ui.ChessViewModel
import com.example.ui.components.PieceMaterialFilterDialog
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

@Composable
fun PgnLibraryScreen(
    games: List<SavedPgnEntity>,
    largeDatabases: List<LargePgnDatabaseInfo>,
    activeLargeDb: LargePgnDatabaseInfo?,
    activeLargeDbPage: List<LargePgnSummary>,
    activeLargeDbPageOffset: Int,
    isIndexingPgn: Boolean,
    pgnIndexProgress: String?,
    pgnIndexFraction: Float,
    pgnSearchQuery: String,
    isSearchingLargePgn: Boolean,
    pieceFilter: PieceMaterialFilter,
    onImportPgnUri: (android.net.Uri) -> Unit,
    onIndexLargePgnUri: (android.net.Uri) -> Unit,
    onImportPgnText: (String) -> Unit,
    onLoadIntoMode: (SavedPgnEntity, AppTab) -> Unit,
    onDeleteGame: (Long) -> Unit,
    onSelectLargeDb: (LargePgnDatabaseInfo) -> Unit,
    onDeleteLargeDb: (String) -> Unit,
    onLoadLargePage: (Int) -> Unit,
    onSearchLargePgn: (String) -> Unit,
    onApplyPieceFilter: (PieceMaterialFilter) -> Unit,
    onClearPieceFilter: () -> Unit,
    onLoadLargeGame: (Int, AppTab) -> Unit,
    onLoadRandomLargeGame: (AppTab) -> Unit,
    matchesCount: Int = 0,
    onExportHistoryPgn: (android.net.Uri, Boolean, Boolean) -> Unit = { _, _, _ -> },
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val boardTheme = LocalBoardTheme.current
    var showPasteDialog by remember { mutableStateOf(false) }
    var showJumpDialog by remember { mutableStateOf(false) }
    var showFilterDialog by remember { mutableStateOf(false) }
    var showExportDialog by remember { mutableStateOf(false) }
    var pendingExportChoice by remember { mutableStateOf(Pair(true, true)) }
    var showBrowser by remember { mutableStateOf(true) }

    val pgnPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) onImportPgnUri(uri)
    }

    val largePgnPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) onIndexLargePgnUri(uri)
    }

    val exportPgnLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("application/x-chess-pgn")
    ) { uri ->
        if (uri != null) {
            onExportHistoryPgn(uri, pendingExportChoice.first, pendingExportChoice.second)
        }
    }

    Box(
        modifier = modifier.fillMaxSize(),
        contentAlignment = Alignment.TopCenter
    ) {
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 660.dp)
                .padding(horizontal = 12.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            // Hero Upload / Index Card
            item {
                Surface(
                    color = Obsidian850,
                    shape = RoundedCornerShape(16.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .border(1.5.dp, boardTheme.accentColor.copy(alpha = 0.5f), RoundedCornerShape(16.dp))
                ) {
                    Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Default.Description, contentDescription = null, tint = boardTheme.accentColor)
                            Spacer(Modifier.width(8.dp))
                            Text("Biblioteca y Bases PGN (50MB+)", style = MaterialTheme.typography.titleMedium, color = TextPrimary)
                        }
                        Text(
                            text = "Soporta archivos gigantes de 50-100 MB (100,000+ partidas o posiciones) con lectura indexada instantánea estilo PGN Master y salto aleatorio.",
                            style = MaterialTheme.typography.bodySmall,
                            color = TextSecondary
                        )
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Button(
                                onClick = { largePgnPicker.launch(arrayOf("*/*")) },
                                enabled = !isIndexingPgn,
                                colors = ButtonDefaults.buttonColors(containerColor = boardTheme.accentColor, contentColor = Obsidian950),
                                shape = RoundedCornerShape(10.dp),
                                modifier = Modifier
                                    .weight(1.25f)
                                    .height(48.dp)
                                    .testTag("index_large_pgn_btn")
                            ) {
                                Icon(Icons.Default.Storage, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(5.dp))
                                Text("Base 50MB+", fontWeight = FontWeight.Bold, maxLines = 1, fontSize = 12.sp)
                            }
                            OutlinedButton(
                                onClick = { pgnPicker.launch(arrayOf("*/*")) },
                                enabled = !isIndexingPgn,
                                shape = RoundedCornerShape(10.dp),
                                modifier = Modifier
                                    .weight(0.95f)
                                    .height(48.dp)
                                    .testTag("upload_pgn_btn")
                            ) {
                                Icon(Icons.Default.UploadFile, contentDescription = null, tint = NeonEmerald, modifier = Modifier.size(17.dp))
                                Spacer(Modifier.width(4.dp))
                                Text("Subir", color = NeonEmerald, maxLines = 1, fontSize = 12.sp)
                            }
                            OutlinedButton(
                                onClick = { showPasteDialog = true },
                                shape = RoundedCornerShape(10.dp),
                                modifier = Modifier
                                    .weight(0.85f)
                                    .height(48.dp)
                                    .testTag("paste_pgn_btn")
                            ) {
                                Icon(Icons.Default.ContentPaste, contentDescription = null, tint = NeonAmber, modifier = Modifier.size(17.dp))
                                Spacer(Modifier.width(4.dp))
                                Text("Pegar", color = NeonAmber, maxLines = 1, fontSize = 12.sp)
                            }
                        }

                        if (isIndexingPgn) {
                            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                Text(
                                    text = pgnIndexProgress ?: "Indexando archivo PGN...",
                                    fontFamily = JetBrainsMonoFamily,
                                    fontSize = 11.sp,
                                    color = NeonAmber
                                )
                                if (pgnIndexFraction > 0.01f) {
                                    LinearProgressIndicator(
                                        progress = { pgnIndexFraction },
                                        modifier = Modifier.fillMaxWidth().height(6.dp).clip(RoundedCornerShape(3.dp)),
                                        color = NeonAmber,
                                        trackColor = Obsidian700
                                    )
                                } else {
                                    LinearProgressIndicator(
                                        modifier = Modifier.fillMaxWidth().height(6.dp).clip(RoundedCornerShape(3.dp)),
                                        color = NeonAmber,
                                        trackColor = Obsidian700
                                    )
                                }
                            }
                        }
                    }
                }
            }

            // Large Indexed Databases Section
            if (largeDatabases.isNotEmpty()) {
                item {
                    Text(
                        text = "Bases PGN indexadas (${largeDatabases.size})",
                        style = MaterialTheme.typography.titleSmall,
                        color = boardTheme.accentColor
                    )
                }

                items(largeDatabases, key = { "db_${it.id}" }) { db ->
                    val isSelected = activeLargeDb?.id == db.id
                    Surface(
                        color = if (isSelected) Obsidian800 else Obsidian850,
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .border(
                                width = if (isSelected) 1.5.dp else 1.dp,
                                color = if (isSelected) boardTheme.accentColor else Obsidian700,
                                shape = RoundedCornerShape(14.dp)
                            )
                            .clickable { onSelectLargeDb(db) }
                    ) {
                        Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = db.displayName,
                                        style = MaterialTheme.typography.titleSmall,
                                        fontWeight = FontWeight.Bold,
                                        color = TextPrimary,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Text(
                                        text = "${"%,d".format(db.gameCount)} partidas/pos. · ${LargePgnRepository.formatFileSize(db.fileSizeBytes)}",
                                        fontFamily = JetBrainsMonoFamily,
                                        fontSize = 11.sp,
                                        color = NeonEmerald
                                    )
                                }
                                IconButton(onClick = { onDeleteLargeDb(db.id) }) {
                                    Icon(Icons.Default.Delete, contentDescription = "Eliminar base PGN", tint = NeonCrimson, modifier = Modifier.size(18.dp))
                                }
                            }

                            // Instant Random Game Launchers
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                PgnActionChip(
                                    icon = Icons.Default.Shuffle,
                                    label = "Azar Jugar",
                                    color = NeonCyan,
                                    onClick = {
                                        onSelectLargeDb(db)
                                        onLoadRandomLargeGame(AppTab.PLAY)
                                    },
                                    modifier = Modifier.weight(1f).testTag("random_pgn_play_btn")
                                )
                                PgnActionChip(
                                    icon = Icons.Default.Shuffle,
                                    label = "Azar Duelo",
                                    color = NeonViolet,
                                    onClick = {
                                        onSelectLargeDb(db)
                                        onLoadRandomLargeGame(AppTab.ARENA)
                                    },
                                    modifier = Modifier.weight(1f).testTag("random_pgn_arena_btn")
                                )
                                PgnActionChip(
                                    icon = Icons.Default.Shuffle,
                                    label = "Azar Anal.",
                                    color = NeonEmerald,
                                    onClick = {
                                        onSelectLargeDb(db)
                                        onLoadRandomLargeGame(AppTab.ANALYSIS)
                                    },
                                    modifier = Modifier.weight(1f).testTag("random_pgn_analysis_btn")
                                )
                            }
                        }
                    }
                }

                // Active DB Explorer (Search + Pagination + Jump to #)
                if (activeLargeDb != null) {
                    item {
                        Surface(
                            color = Obsidian850,
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .border(1.dp, Obsidian700, RoundedCornerShape(14.dp))
                        ) {
                            Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        text = "Explorar: ${activeLargeDb.displayName}",
                                        style = MaterialTheme.typography.titleSmall,
                                        color = TextPrimary,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        modifier = Modifier.weight(1f)
                                    )
                                    TextButton(
                                        onClick = { showBrowser = !showBrowser },
                                        modifier = Modifier.height(48.dp)
                                    ) {
                                        Text(if (showBrowser) "Ocultar" else "Mostrar", color = boardTheme.accentColor, fontSize = 12.sp)
                                    }
                                }

                                if (showBrowser) {
                                    OutlinedTextField(
                                        value = pgnSearchQuery,
                                        onValueChange = onSearchLargePgn,
                                        placeholder = { Text("Buscar jugador, evento o ECO...") },
                                        leadingIcon = { Icon(Icons.Default.Search, contentDescription = null, tint = boardTheme.accentColor) },
                                        singleLine = true,
                                        colors = OutlinedTextFieldDefaults.colors(
                                            focusedBorderColor = boardTheme.accentColor,
                                            unfocusedBorderColor = Obsidian700,
                                            focusedTextColor = TextPrimary,
                                            unfocusedTextColor = TextPrimary
                                        ),
                                        modifier = Modifier.fillMaxWidth().testTag("large_pgn_search_field")
                                    )
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        OutlinedButton(
                                            onClick = { showFilterDialog = true },
                                            shape = RoundedCornerShape(10.dp),
                                            modifier = Modifier
                                                .weight(1f)
                                                .height(48.dp)
                                                .testTag("open_piece_filter_btn")
                                        ) {
                                            Icon(
                                                imageVector = Icons.Default.FilterList,
                                                contentDescription = null,
                                                tint = if (pieceFilter.isActive) NeonAmber else boardTheme.accentColor,
                                                modifier = Modifier.size(18.dp)
                                            )
                                            Spacer(Modifier.width(6.dp))
                                            Text(
                                                text = if (pieceFilter.isActive) "Filtro piezas activo" else "Filtrar piezas (Claras/Rojas)",
                                                color = if (pieceFilter.isActive) NeonAmber else boardTheme.accentColor,
                                                fontWeight = if (pieceFilter.isActive) FontWeight.Bold else FontWeight.Medium,
                                                fontSize = 12.sp,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                        }
                                        if (pieceFilter.isActive) {
                                            OutlinedButton(
                                                onClick = onClearPieceFilter,
                                                shape = RoundedCornerShape(10.dp),
                                                modifier = Modifier
                                                    .height(48.dp)
                                                    .testTag("clear_piece_filter_btn")
                                            ) {
                                                Icon(
                                                    imageVector = Icons.Default.Close,
                                                    contentDescription = "Limpiar filtro de piezas",
                                                    tint = NeonCrimson,
                                                    modifier = Modifier.size(16.dp)
                                                )
                                                Spacer(Modifier.width(4.dp))
                                                Text("Limpiar", color = NeonCrimson, fontSize = 12.sp, maxLines = 1)
                                            }
                                        }
                                    }

                                    if (pieceFilter.isActive) {
                                        Surface(
                                            color = NeonAmber.copy(alpha = 0.14f),
                                            shape = RoundedCornerShape(10.dp),
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .border(1.dp, NeonAmber.copy(alpha = 0.55f), RoundedCornerShape(10.dp))
                                        ) {
                                            Row(
                                                modifier = Modifier
                                                    .fillMaxWidth()
                                                    .padding(start = 12.dp, end = 4.dp, top = 2.dp, bottom = 2.dp),
                                                horizontalArrangement = Arrangement.SpaceBetween,
                                                verticalAlignment = Alignment.CenterVertically
                                            ) {
                                                Text(
                                                    text = "Filtro: ${pieceFilter.shortSummary()}",
                                                    fontFamily = JetBrainsMonoFamily,
                                                    fontSize = 11.sp,
                                                    color = NeonAmber,
                                                    maxLines = 2,
                                                    overflow = TextOverflow.Ellipsis,
                                                    modifier = Modifier.weight(1f)
                                                )
                                                IconButton(onClick = onClearPieceFilter) {
                                                    Icon(
                                                        imageVector = Icons.Default.Close,
                                                        contentDescription = "Quitar filtro",
                                                        tint = NeonAmber,
                                                        modifier = Modifier.size(18.dp)
                                                    )
                                                }
                                            }
                                        }
                                    }

                                    if (isSearchingLargePgn) {
                                        LinearProgressIndicator(
                                            modifier = Modifier.fillMaxWidth().height(4.dp).clip(RoundedCornerShape(2.dp)),
                                            color = boardTheme.accentColor,
                                            trackColor = Obsidian700
                                        )
                                    }

                                    // Pagination bar
                                    if (pgnSearchQuery.isBlank() && !pieceFilter.isActive) {
                                        val pageEnd = (activeLargeDbPageOffset + ChessViewModel.LARGE_PGN_PAGE_SIZE)
                                            .coerceAtMost(activeLargeDb.gameCount)
                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            horizontalArrangement = Arrangement.SpaceBetween,
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            OutlinedButton(
                                                onClick = { onLoadLargePage(activeLargeDbPageOffset - ChessViewModel.LARGE_PGN_PAGE_SIZE) },
                                                enabled = activeLargeDbPageOffset > 0,
                                                modifier = Modifier.height(48.dp)
                                            ) {
                                                Icon(Icons.Default.ChevronLeft, contentDescription = "Anterior")
                                                Text("Ant", fontSize = 12.sp)
                                            }
                                            Surface(
                                                color = Obsidian800,
                                                shape = RoundedCornerShape(8.dp),
                                                modifier = Modifier
                                                    .height(48.dp)
                                                    .border(1.dp, boardTheme.accentColor.copy(alpha = 0.5f), RoundedCornerShape(8.dp))
                                                    .clickable { showJumpDialog = true }
                                                    .padding(horizontal = 10.dp)
                                            ) {
                                                Box(contentAlignment = Alignment.Center) {
                                                    Text(
                                                        text = "${activeLargeDbPageOffset + 1}-$pageEnd / ${activeLargeDb.gameCount}",
                                                        fontFamily = JetBrainsMonoFamily,
                                                        fontSize = 11.sp,
                                                        color = boardTheme.accentColor
                                                    )
                                                }
                                            }
                                            OutlinedButton(
                                                onClick = { onLoadLargePage(activeLargeDbPageOffset + ChessViewModel.LARGE_PGN_PAGE_SIZE) },
                                                enabled = pageEnd < activeLargeDb.gameCount,
                                                modifier = Modifier.height(48.dp)
                                            ) {
                                                Text("Sig", fontSize = 12.sp)
                                                Icon(Icons.Default.ChevronRight, contentDescription = "Siguiente")
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }

                    if (showBrowser) {
                        if (activeLargeDbPage.isEmpty() && !isSearchingLargePgn && (pgnSearchQuery.isNotBlank() || pieceFilter.isActive)) {
                            item {
                                Surface(
                                    color = Obsidian800,
                                    shape = RoundedCornerShape(12.dp),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .border(1.dp, Obsidian700, RoundedCornerShape(12.dp))
                                ) {
                                    Text(
                                        text = "No se encontraron partidas con esa búsqueda o filtro de piezas.",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = TextMuted,
                                        modifier = Modifier.padding(14.dp)
                                    )
                                }
                            }
                        } else {
                            items(activeLargeDbPage, key = { "sum_${activeLargeDb.id}_${it.index}" }) { summary ->
                                LargePgnSummaryCard(
                                    summary = summary,
                                    onPlay = { onLoadLargeGame(summary.index, AppTab.PLAY) },
                                    onArena = { onLoadLargeGame(summary.index, AppTab.ARENA) },
                                    onAnalyze = { onLoadLargeGame(summary.index, AppTab.ANALYSIS) }
                                )
                            }
                        }
                    }
                }
            }

            // Small saved games in Room + Export All History button
            item {
                Spacer(Modifier.height(4.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "Partidas guardadas (${games.size})",
                        style = MaterialTheme.typography.titleSmall,
                        color = TextSecondary,
                        modifier = Modifier.weight(1f)
                    )
                    OutlinedButton(
                        onClick = { showExportDialog = true },
                        enabled = games.isNotEmpty() || matchesCount > 0,
                        shape = RoundedCornerShape(8.dp),
                        modifier = Modifier
                            .height(48.dp)
                            .testTag("export_all_history_pgn_btn")
                    ) {
                        Icon(
                            imageVector = Icons.Default.Download,
                            contentDescription = "Exportar historial en PGN",
                            tint = NeonAmber,
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(Modifier.width(4.dp))
                        Text(
                            text = "Guardar todo (.pgn)",
                            color = NeonAmber,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1
                        )
                    }
                }
            }

            if (games.isEmpty()) {
                item {
                    Box(
                        modifier = Modifier.fillMaxWidth().padding(vertical = 24.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = "Aún no hay partidas sueltas guardadas.\nSube un archivo .pgn o pega una partida.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = TextMuted
                        )
                    }
                }
            } else {
                items(games, key = { it.id }) { game ->
                    PgnGameCard(
                        game = game,
                        onPlay = { onLoadIntoMode(game, AppTab.PLAY) },
                        onArena = { onLoadIntoMode(game, AppTab.ARENA) },
                        onAnalyze = { onLoadIntoMode(game, AppTab.ANALYSIS) },
                        onShare = {
                            val sendIntent = Intent().apply {
                                action = Intent.ACTION_SEND
                                putExtra(Intent.EXTRA_TEXT, game.rawPgn)
                                type = "text/plain"
                            }
                            context.startActivity(Intent.createChooser(sendIntent, "Compartir PGN"))
                        },
                        onDelete = { onDeleteGame(game.id) }
                    )
                }
            }

            item { Spacer(Modifier.height(14.dp)) }
        }
    }

    if (showPasteDialog) {
        var text by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { showPasteDialog = false },
            containerColor = Obsidian900,
            title = { Text("Pegar texto PGN", color = TextPrimary, style = MaterialTheme.typography.titleLarge) },
            text = {
                OutlinedTextField(
                    value = text,
                    onValueChange = { text = it },
                    placeholder = { Text("1. e4 e5 2. Nf3 Nc6 3. Bb5 a6 ...", fontFamily = JetBrainsMonoFamily, fontSize = 12.sp) },
                    modifier = Modifier.fillMaxWidth().height(180.dp)
                )
            },
            dismissButton = {
                TextButton(onClick = { showPasteDialog = false }) {
                    Text("Cancelar", color = TextSecondary)
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        if (text.isNotBlank()) {
                            onImportPgnText(text)
                            showPasteDialog = false
                        }
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = NeonCyan, contentColor = Obsidian950)
                ) {
                    Text("Importar", fontWeight = FontWeight.Bold)
                }
            }
        )
    }

    if (showJumpDialog && activeLargeDb != null) {
        var jumpText by remember { mutableStateOf((activeLargeDbPageOffset + 1).toString()) }
        AlertDialog(
            onDismissRequest = { showJumpDialog = false },
            containerColor = Obsidian900,
            title = { Text("Ir a partida #", color = TextPrimary, style = MaterialTheme.typography.titleLarge) },
            text = {
                OutlinedTextField(
                    value = jumpText,
                    onValueChange = { raw -> if (raw.all { it.isDigit() } && raw.length <= 7) jumpText = raw },
                    label = { Text("Número (1 a ${activeLargeDb.gameCount})") },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    modifier = Modifier.fillMaxWidth()
                )
            },
            dismissButton = {
                TextButton(onClick = { showJumpDialog = false }) {
                    Text("Cancelar", color = TextSecondary)
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        val n = jumpText.toIntOrNull()?.coerceIn(1, activeLargeDb.gameCount) ?: 1
                        onLoadLargePage(n - 1)
                        showJumpDialog = false
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = boardTheme.accentColor, contentColor = Obsidian950)
                ) {
                    Text("Ir", fontWeight = FontWeight.Bold)
                }
            }
        )
    }

    if (showFilterDialog) {
        PieceMaterialFilterDialog(
            current = pieceFilter,
            onApply = { filter ->
                onApplyPieceFilter(filter)
                showFilterDialog = false
            },
            onDismiss = { showFilterDialog = false }
        )
    }

    if (showExportDialog) {
        val dateStamp = remember {
            java.text.SimpleDateFormat("yyyyMMdd", java.util.Locale.US).format(java.util.Date())
        }
        AlertDialog(
            onDismissRequest = { showExportDialog = false },
            containerColor = Obsidian900,
            title = {
                Text("Exportar historial a PGN", color = TextPrimary, style = MaterialTheme.typography.titleLarge)
            },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = "Guarda tus partidas en un único archivo .pgn para cargarlo luego como tu propia base de entrenamiento aleatorio.",
                        style = MaterialTheme.typography.bodySmall,
                        color = TextSecondary
                    )
                    Button(
                        onClick = {
                            pendingExportChoice = true to true
                            showExportDialog = false
                            exportPgnLauncher.launch("neonchess_todo_$dateStamp.pgn")
                        },
                        colors = ButtonDefaults.buttonColors(containerColor = boardTheme.accentColor, contentColor = Obsidian950),
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier.fillMaxWidth().height(48.dp).testTag("export_combined_pgn_btn")
                    ) {
                        Text("Todo combinado (${games.size + matchesCount})", fontWeight = FontWeight.Bold)
                    }
                    OutlinedButton(
                        onClick = {
                            pendingExportChoice = true to false
                            showExportDialog = false
                            exportPgnLauncher.launch("neonchess_biblioteca_$dateStamp.pgn")
                        },
                        enabled = games.isNotEmpty(),
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier.fillMaxWidth().height(48.dp).testTag("export_library_pgn_btn")
                    ) {
                        Text("Solo biblioteca guardada (${games.size})", color = NeonEmerald)
                    }
                    OutlinedButton(
                        onClick = {
                            pendingExportChoice = false to true
                            showExportDialog = false
                            exportPgnLauncher.launch("neonchess_duelos_$dateStamp.pgn")
                        },
                        enabled = matchesCount > 0,
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier.fillMaxWidth().height(48.dp).testTag("export_duels_pgn_btn")
                    ) {
                        Text("Solo historial de duelos UCI ($matchesCount)", color = NeonAmber)
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { showExportDialog = false }) {
                    Text("Cancelar", color = TextSecondary)
                }
            }
        )
    }
}

@Composable
private fun LargePgnSummaryCard(
    summary: LargePgnSummary,
    onPlay: () -> Unit,
    onArena: () -> Unit,
    onAnalyze: () -> Unit
) {
    Surface(
        color = Obsidian800,
        shape = RoundedCornerShape(12.dp),
        modifier = Modifier
            .fillMaxWidth()
            .border(1.dp, Obsidian700, RoundedCornerShape(12.dp))
    ) {
        Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "#${summary.index + 1} · ${summary.white} vs ${summary.black}",
                        style = MaterialTheme.typography.bodySmall,
                        fontWeight = FontWeight.Bold,
                        color = TextPrimary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = buildString {
                            append(summary.event)
                            if (summary.eco.isNotBlank()) append(" · ${summary.eco}")
                            if (summary.hasFen) append(" · FEN")
                        },
                        style = MaterialTheme.typography.labelSmall,
                        color = TextMuted,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                Spacer(Modifier.width(6.dp))
                Surface(color = NeonAmber.copy(alpha = 0.14f), shape = RoundedCornerShape(6.dp)) {
                    Text(
                        text = summary.result,
                        fontFamily = JetBrainsMonoFamily,
                        fontWeight = FontWeight.Bold,
                        fontSize = 11.sp,
                        color = NeonAmber,
                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 3.dp)
                    )
                }
            }
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                PgnActionChip(Icons.Default.SportsEsports, "Jugar", NeonCyan, onPlay, Modifier.weight(1f))
                PgnActionChip(Icons.Default.PlayArrow, "Duelo", NeonViolet, onArena, Modifier.weight(1f))
                PgnActionChip(Icons.Default.Analytics, "Analizar", NeonEmerald, onAnalyze, Modifier.weight(1f))
            }
        }
    }
}

@Composable
private fun PgnGameCard(
    game: SavedPgnEntity,
    onPlay: () -> Unit,
    onArena: () -> Unit,
    onAnalyze: () -> Unit,
    onShare: () -> Unit,
    onDelete: () -> Unit
) {
    Surface(
        color = Obsidian850,
        shape = RoundedCornerShape(14.dp),
        modifier = Modifier
            .fillMaxWidth()
            .border(1.dp, Obsidian700, RoundedCornerShape(14.dp))
    ) {
        Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "${game.white} vs ${game.black}",
                        style = MaterialTheme.typography.titleSmall,
                        color = TextPrimary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = buildString {
                            append(game.event)
                            if (game.eco.isNotBlank()) append(" · ${game.eco}")
                            append(" · ${game.movesCount} medias jug.")
                        },
                        style = MaterialTheme.typography.labelSmall,
                        color = TextMuted,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Surface(
                        color = NeonAmber.copy(alpha = 0.14f),
                        shape = RoundedCornerShape(6.dp)
                    ) {
                        Text(
                            text = game.result,
                            fontFamily = JetBrainsMonoFamily,
                            fontWeight = FontWeight.Bold,
                            fontSize = 11.sp,
                            color = NeonAmber,
                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 3.dp)
                        )
                    }
                    IconButton(onClick = onShare) {
                        Icon(Icons.Default.Share, contentDescription = "Compartir PGN", tint = TextSecondary, modifier = Modifier.size(18.dp))
                    }
                    IconButton(onClick = onDelete) {
                        Icon(Icons.Default.Delete, contentDescription = "Eliminar PGN", tint = NeonCrimson, modifier = Modifier.size(18.dp))
                    }
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                PgnActionChip(Icons.Default.SportsEsports, "Jugar", NeonCyan, onPlay, Modifier.weight(1f))
                PgnActionChip(Icons.Default.PlayArrow, "Duelo UCI", NeonViolet, onArena, Modifier.weight(1f))
                PgnActionChip(Icons.Default.Analytics, "Analizar", NeonEmerald, onAnalyze, Modifier.weight(1f))
            }
        }
    }
}

@Composable
private fun PgnActionChip(
    icon: ImageVector,
    label: String,
    color: Color,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        color = color.copy(alpha = 0.13f),
        shape = RoundedCornerShape(8.dp),
        modifier = modifier
            .height(48.dp)
            .border(1.dp, color.copy(alpha = 0.45f), RoundedCornerShape(8.dp))
            .clickable(onClick = onClick)
    ) {
        Row(
            horizontalArrangement = Arrangement.Center,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(icon, contentDescription = null, tint = color, modifier = Modifier.size(16.dp))
            Spacer(Modifier.width(4.dp))
            Text(label, style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Bold, color = color, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
    }
}
