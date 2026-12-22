package com.example.ui.screens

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
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Memory
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Terminal
import androidx.compose.material.icons.filled.UploadFile
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.UserSettings
import com.example.engine.ConsoleDirection
import com.example.engine.EngineProfile
import com.example.engine.EngineStatus
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.text.input.KeyboardType
import com.example.engine.UciConsoleEntry
import com.example.engine.UciOptionDef
import com.example.ui.theme.JetBrainsMonoFamily
import com.example.ui.theme.LocalBoardTheme
import com.example.ui.theme.NeonAmber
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

@Composable
fun EnginesScreen(
    engines: List<EngineProfile>,
    settings: UserSettings,
    consoleLogs: List<UciConsoleEntry>,
    isInstalling: Boolean,
    engineOptionDefs: Map<String, List<UciOptionDef>>,
    isProbingOptions: Boolean,
    onInstallFromUri: (android.net.Uri) -> Unit,
    onScanOex: () -> Unit,
    onAssignPrimary: (String) -> Unit,
    onAssignSecondary: (String) -> Unit,
    onSaveEngineConfig: (EngineProfile) -> Unit,
    onProbeEngineOptions: (EngineProfile) -> Unit,
    onDeleteEngine: (EngineProfile) -> Unit,
    onClearConsole: () -> Unit,
    modifier: Modifier = Modifier
) {
    val boardTheme = LocalBoardTheme.current
    var editingEngine by remember { mutableStateOf<EngineProfile?>(null) }

    val filePicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) onInstallFromUri(uri)
    }

    Box(
        modifier = modifier.fillMaxSize(),
        contentAlignment = Alignment.TopCenter
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 660.dp)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 12.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            // Import Stockfish 19 / ARM64 / APK Hero Card
            Surface(
                color = Obsidian850,
                shape = RoundedCornerShape(16.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .border(1.5.dp, boardTheme.accentColor.copy(alpha = 0.5f), RoundedCornerShape(16.dp))
            ) {
                Column(
                    modifier = Modifier.padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Default.Memory, contentDescription = null, tint = boardTheme.accentColor, modifier = Modifier.size(22.dp))
                        Spacer(Modifier.width(8.dp))
                        Text("Motores UCI (Stockfish 19 / ARM64 / APK)", style = MaterialTheme.typography.titleMedium, color = TextPrimary)
                    }
                    Text(
                        text = "Sube un binario ejecutable ARM64/ARMv7 (ELF) o un APK de Stockfish/OEX para extraer su motor nativo, o escanea APKs OEX ya instalados. Todos los motores permiten configurar Hash, Núcleos, Ponder OFF y opciones UCI personalizadas.",
                        style = MaterialTheme.typography.bodySmall,
                        color = TextSecondary
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Button(
                            onClick = { filePicker.launch(arrayOf("*/*")) },
                            enabled = !isInstalling,
                            colors = ButtonDefaults.buttonColors(containerColor = boardTheme.accentColor, contentColor = Obsidian950),
                            shape = RoundedCornerShape(10.dp),
                            modifier = Modifier
                                .weight(1.2f)
                                .height(48.dp)
                                .testTag("install_engine_btn")
                        ) {
                            if (isInstalling) {
                                CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp, color = Obsidian950)
                            } else {
                                Icon(Icons.Default.UploadFile, contentDescription = null, modifier = Modifier.size(18.dp))
                            }
                            Spacer(Modifier.width(6.dp))
                            Text("Subir Binario/APK", fontWeight = FontWeight.Bold, maxLines = 1)
                        }
                        OutlinedButton(
                            onClick = onScanOex,
                            enabled = !isInstalling,
                            shape = RoundedCornerShape(10.dp),
                            modifier = Modifier
                                .weight(0.95f)
                                .height(48.dp)
                                .testTag("scan_oex_btn")
                        ) {
                            Icon(Icons.Default.Search, contentDescription = null, tint = NeonViolet, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("Buscar OEX", color = NeonViolet, maxLines = 1)
                        }
                    }
                }
            }

            // Installed Engines List
            Text(
                text = "Motores registrados (${engines.size})",
                style = MaterialTheme.typography.titleSmall,
                color = TextSecondary
            )

            engines.forEach { eng ->
                val isSlot1 = eng.id == settings.primaryEngineId
                val isSlot2 = eng.id == settings.secondaryEngineId
                EngineCard(
                    profile = eng,
                    isSlot1 = isSlot1,
                    isSlot2 = isSlot2,
                    onAssignSlot1 = { onAssignPrimary(eng.id) },
                    onAssignSlot2 = { onAssignSecondary(eng.id) },
                    onConfigure = { editingEngine = eng },
                    onDelete = { onDeleteEngine(eng) }
                )
            }

            // Live UCI Console Viewer
            Surface(
                color = Obsidian950,
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .border(1.dp, Obsidian700, RoundedCornerShape(14.dp))
            ) {
                Column(modifier = Modifier.padding(10.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Default.Terminal, contentDescription = null, tint = NeonEmerald, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Consola UCI en vivo", style = MaterialTheme.typography.titleSmall, color = TextPrimary)
                        }
                        TextButton(onClick = onClearConsole) {
                            Text("Limpiar", color = TextSecondary, fontSize = 11.sp)
                        }
                    }
                    Spacer(Modifier.height(4.dp))
                    if (consoleLogs.isEmpty()) {
                        Text(
                            text = "Sin tráfico UCI todavía. Inicia una partida, duelo o análisis para inspeccionar comandos uci/setoption/info/bestmove.",
                            fontFamily = JetBrainsMonoFamily,
                            fontSize = 10.sp,
                            color = TextMuted,
                            modifier = Modifier.padding(vertical = 8.dp)
                        )
                    } else {
                        LazyColumn(
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 100.dp, max = 210.dp),
                            reverseLayout = true,
                            verticalArrangement = Arrangement.spacedBy(2.dp)
                        ) {
                            items(consoleLogs.asReversed(), key = { it.id }) { entry ->
                                val prefixColor = when (entry.direction) {
                                    ConsoleDirection.OUT -> NeonCyan
                                    ConsoleDirection.IN -> NeonEmerald
                                    ConsoleDirection.SYS -> NeonAmber
                                    ConsoleDirection.ERR -> NeonCrimson
                                }
                                val arrow = when (entry.direction) {
                                    ConsoleDirection.OUT -> ">>"
                                    ConsoleDirection.IN -> "<<"
                                    ConsoleDirection.SYS -> "!!"
                                    ConsoleDirection.ERR -> "ERR"
                                }
                                Text(
                                    text = "$arrow [${entry.engineName.take(10)}] ${entry.text}",
                                    fontFamily = JetBrainsMonoFamily,
                                    fontSize = 9.5.sp,
                                    color = prefixColor,
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                    }
                }
            }

            Spacer(Modifier.height(12.dp))
        }
    }

    editingEngine?.let { target ->
        UciConfigDialog(
            profile = target,
            detectedOptions = engineOptionDefs[target.id].orEmpty(),
            isProbingOptions = isProbingOptions,
            onProbeOptions = { onProbeEngineOptions(target) },
            onSave = { updated ->
                editingEngine = null
                onSaveEngineConfig(updated)
            },
            onDismiss = { editingEngine = null }
        )
    }
}

@Composable
private fun EngineCard(
    profile: EngineProfile,
    isSlot1: Boolean,
    isSlot2: Boolean,
    onAssignSlot1: () -> Unit,
    onAssignSlot2: () -> Unit,
    onConfigure: () -> Unit,
    onDelete: () -> Unit
) {
    val statusColor = when (profile.status) {
        EngineStatus.READY -> NeonEmerald
        EngineStatus.THINKING -> NeonCyan
        EngineStatus.TESTING -> NeonAmber
        EngineStatus.ERROR -> NeonCrimson
    }
    val borderColor = when {
        isSlot1 -> NeonCyan.copy(alpha = 0.7f)
        isSlot2 -> NeonViolet.copy(alpha = 0.7f)
        else -> Obsidian700
    }

    Surface(
        color = Obsidian850,
        shape = RoundedCornerShape(14.dp),
        modifier = Modifier
            .fillMaxWidth()
            .border(1.3.dp, borderColor, RoundedCornerShape(14.dp))
    ) {
        Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = profile.name,
                        style = MaterialTheme.typography.titleMedium,
                        color = TextPrimary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = "${profile.kind.spanishLabel} · ${profile.abi} · ${profile.status.spanishLabel}",
                        style = MaterialTheme.typography.labelSmall,
                        color = statusColor
                    )
                }
                Row {
                    IconButton(onClick = onConfigure, modifier = Modifier.testTag("config_engine_${profile.id}")) {
                        Icon(Icons.Default.Settings, contentDescription = "Configurar UCI", tint = NeonCyan)
                    }
                    if (!profile.isBuiltIn) {
                        IconButton(onClick = onDelete) {
                            Icon(Icons.Default.Delete, contentDescription = "Eliminar motor", tint = NeonCrimson)
                        }
                    }
                }
            }

            // Config summary badges
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                MiniTag("Hash ${profile.hashMb} MB", NeonCyan)
                MiniTag("${profile.threads} Núcleos", NeonViolet)
                MiniTag(if (profile.ponder) "Ponder ON" else "Sin Ponder", TextSecondary)
                MiniTag("Skill ${profile.skillLevel}", NeonAmber)
            }

            if (profile.diagnosticNote.isNotBlank()) {
                Text(
                    text = profile.diagnosticNote,
                    style = MaterialTheme.typography.bodySmall,
                    color = TextMuted
                )
            }

            // Assign to Slot 1 / Slot 2
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Surface(
                    color = if (isSlot1) NeonCyan.copy(alpha = 0.22f) else Obsidian800,
                    shape = RoundedCornerShape(8.dp),
                    modifier = Modifier
                        .weight(1f)
                        .height(48.dp)
                        .border(1.dp, if (isSlot1) NeonCyan else Obsidian700, RoundedCornerShape(8.dp))
                        .clickable(onClick = onAssignSlot1)
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Text(
                            text = if (isSlot1) "✓ Motor 1 (Blancas/Jugar)" else "Asignar Motor 1",
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.Bold,
                            color = if (isSlot1) NeonCyan else TextSecondary,
                            maxLines = 1
                        )
                    }
                }
                Surface(
                    color = if (isSlot2) NeonViolet.copy(alpha = 0.22f) else Obsidian800,
                    shape = RoundedCornerShape(8.dp),
                    modifier = Modifier
                        .weight(1f)
                        .height(48.dp)
                        .border(1.dp, if (isSlot2) NeonViolet else Obsidian700, RoundedCornerShape(8.dp))
                        .clickable(onClick = onAssignSlot2)
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Text(
                            text = if (isSlot2) "✓ Motor 2 (Negras/Duelo)" else "Asignar Motor 2",
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.Bold,
                            color = if (isSlot2) NeonViolet else TextSecondary,
                            maxLines = 1
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun MiniTag(text: String, color: androidx.compose.ui.graphics.Color) {
    Surface(
        color = color.copy(alpha = 0.12f),
        shape = RoundedCornerShape(6.dp)
    ) {
        Text(
            text = text,
            fontFamily = JetBrainsMonoFamily,
            fontSize = 10.sp,
            color = color,
            modifier = Modifier.padding(horizontal = 6.dp, vertical = 3.dp)
        )
    }
}

@Composable
private fun UciConfigDialog(
    profile: EngineProfile,
    detectedOptions: List<UciOptionDef>,
    isProbingOptions: Boolean,
    onProbeOptions: () -> Unit,
    onSave: (EngineProfile) -> Unit,
    onDismiss: () -> Unit
) {
    val maxCores = remember { Runtime.getRuntime().availableProcessors().coerceIn(2, 12) }
    var hashMb by remember { mutableIntStateOf(profile.hashMb) }
    var threads by remember { mutableIntStateOf(profile.threads.coerceIn(1, maxCores)) }
    var ponder by remember { mutableStateOf(profile.ponder) }
    var multiPv by remember { mutableIntStateOf(profile.multiPv) }
    var skillLevel by remember { mutableIntStateOf(profile.skillLevel) }
    var contempt by remember { mutableIntStateOf(profile.contempt) }
    var overhead by remember { mutableIntStateOf(profile.moveOverheadMs) }
    var customOpts by remember { mutableStateOf(profile.customOptions.toMutableMap()) }
    var newOptName by remember { mutableStateOf("") }
    var newOptVal by remember { mutableStateOf("") }
    var optionFilter by remember { mutableStateOf("") }

    val standardNames = remember {
        setOf("hash", "threads", "ponder", "multipv", "skill level", "contempt", "move overhead")
    }
    val extraOptions = remember(detectedOptions, optionFilter) {
        detectedOptions
            .filter { it.type != "button" && it.name.lowercase() !in standardNames }
            .filter { optionFilter.isBlank() || it.name.contains(optionFilter.trim(), ignoreCase = true) }
    }

    LaunchedEffect(profile.id) {
        if (!profile.isBuiltIn && detectedOptions.isEmpty()) {
            onProbeOptions()
        }
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = Obsidian900,
        title = {
            Text(
                text = "Opciones UCI · ${profile.name}",
                style = MaterialTheme.typography.titleMedium,
                color = TextPrimary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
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
                // Hash MB presets
                Text("Hash (Memoria Tabla Transposición): $hashMb MB", style = MaterialTheme.typography.labelLarge, color = NeonCyan)
                Row(horizontalArrangement = Arrangement.spacedBy(4.dp), modifier = Modifier.fillMaxWidth()) {
                    listOf(32, 64, 128, 256, 512).forEach { mb ->
                        val active = hashMb == mb
                        Surface(
                            color = if (active) NeonCyan.copy(alpha = 0.25f) else Obsidian800,
                            shape = RoundedCornerShape(8.dp),
                            modifier = Modifier
                                .weight(1f)
                                .height(48.dp)
                                .border(1.dp, if (active) NeonCyan else Obsidian700, RoundedCornerShape(8.dp))
                                .clickable { hashMb = mb }
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Text("$mb", fontFamily = JetBrainsMonoFamily, fontSize = 11.sp, fontWeight = FontWeight.Bold, color = if (active) NeonCyan else TextSecondary)
                            }
                        }
                    }
                }

                // Threads
                Column {
                    Text("Núcleos / Threads: $threads (máx $maxCores)", style = MaterialTheme.typography.labelLarge, color = NeonViolet)
                    Slider(
                        value = threads.toFloat(),
                        onValueChange = { threads = it.toInt() },
                        valueRange = 1f..maxCores.toFloat(),
                        steps = (maxCores - 2).coerceAtLeast(0),
                        colors = SliderDefaults.colors(thumbColor = NeonViolet, activeTrackColor = NeonViolet)
                    )
                }

                // Ponder switch (default OFF / Sin ponder)
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text("Ponder", style = MaterialTheme.typography.bodyMedium, color = TextPrimary)
                        Text(if (ponder) "Pensar en el turno rival" else "Desactivado (recomendado)", style = MaterialTheme.typography.labelSmall, color = TextMuted)
                    }
                    Switch(
                        checked = ponder,
                        onCheckedChange = { ponder = it },
                        colors = SwitchDefaults.colors(checkedThumbColor = Obsidian950, checkedTrackColor = NeonCyan, uncheckedTrackColor = Obsidian750)
                    )
                }

                // Skill level
                Column {
                    Text("Skill Level: $skillLevel / 20", style = MaterialTheme.typography.bodyMedium, color = TextPrimary)
                    Slider(
                        value = skillLevel.toFloat(),
                        onValueChange = { skillLevel = it.toInt() },
                        valueRange = 0f..20f,
                        colors = SliderDefaults.colors(thumbColor = NeonAmber, activeTrackColor = NeonAmber)
                    )
                }

                // Contempt
                Column {
                    Text("Contempt: $contempt cp", style = MaterialTheme.typography.bodyMedium, color = TextPrimary)
                    Slider(
                        value = contempt.toFloat(),
                        onValueChange = { contempt = it.toInt() },
                        valueRange = -100f..100f,
                        colors = SliderDefaults.colors(thumbColor = NeonEmerald, activeTrackColor = NeonEmerald)
                    )
                }

                // MultiPV
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("MultiPV por defecto:", style = MaterialTheme.typography.bodyMedium, color = TextPrimary)
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        listOf(1, 2, 3).forEach { pv ->
                            val sel = multiPv == pv
                            Surface(
                                color = if (sel) NeonCyan.copy(alpha = 0.25f) else Obsidian800,
                                shape = RoundedCornerShape(8.dp),
                                modifier = Modifier
                                    .size(48.dp)
                                    .border(1.dp, if (sel) NeonCyan else Obsidian700, RoundedCornerShape(8.dp))
                                    .clickable { multiPv = pv }
                            ) {
                                Box(contentAlignment = Alignment.Center) {
                                    Text("$pv", fontFamily = JetBrainsMonoFamily, fontWeight = FontWeight.Bold, color = if (sel) NeonCyan else TextSecondary)
                                }
                            }
                        }
                    }
                }

                // Detected native UCI options from the engine (e.g. ShashChess Tal/Capablanca/Petrosian!)
                if (!profile.isBuiltIn) {
                    Spacer(Modifier.height(4.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "Opciones del motor UCI (${detectedOptions.count { it.type != "button" && it.name.lowercase() !in standardNames }})",
                            style = MaterialTheme.typography.labelLarge,
                            color = NeonEmerald,
                            modifier = Modifier.weight(1f)
                        )
                        OutlinedButton(
                            onClick = onProbeOptions,
                            enabled = !isProbingOptions,
                            shape = RoundedCornerShape(8.dp),
                            modifier = Modifier
                                .height(48.dp)
                                .testTag("probe_uci_options_btn")
                        ) {
                            if (isProbingOptions) {
                                CircularProgressIndicator(modifier = Modifier.size(14.dp), strokeWidth = 2.dp, color = NeonEmerald)
                            } else {
                                Icon(Icons.Default.Refresh, contentDescription = "Detectar opciones UCI", tint = NeonEmerald, modifier = Modifier.size(16.dp))
                            }
                            Spacer(Modifier.width(4.dp))
                            Text(if (detectedOptions.isEmpty()) "Detectar" else "Recargar", fontSize = 11.sp, color = NeonEmerald)
                        }
                    }

                    if (detectedOptions.isNotEmpty()) {
                        OutlinedTextField(
                            value = optionFilter,
                            onValueChange = { optionFilter = it },
                            placeholder = { Text("Filtrar: Tal, Petrosian, Capablanca, NNUE...", fontSize = 11.sp) },
                            leadingIcon = { Icon(Icons.Default.Search, contentDescription = null, tint = NeonCyan, modifier = Modifier.size(18.dp)) },
                            singleLine = true,
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("uci_options_filter_field")
                        )

                        extraOptions.forEach { opt ->
                            val currentVal = customOpts[opt.name] ?: opt.defaultValue
                            val isModified = customOpts.containsKey(opt.name) && customOpts[opt.name] != opt.defaultValue
                            Surface(
                                color = if (isModified) NeonAmber.copy(alpha = 0.08f) else Obsidian800,
                                shape = RoundedCornerShape(8.dp),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .border(
                                        width = 1.dp,
                                        color = if (isModified) NeonAmber.copy(alpha = 0.6f) else Obsidian700,
                                        shape = RoundedCornerShape(8.dp)
                                    )
                            ) {
                                when (opt.type) {
                                    "check" -> {
                                        val checked = currentVal.equals("true", ignoreCase = true)
                                        Row(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .clickable {
                                                    val next = (!checked).toString()
                                                    customOpts = customOpts.toMutableMap().apply {
                                                        if (next.equals(opt.defaultValue, ignoreCase = true)) remove(opt.name) else put(opt.name, next)
                                                    }
                                                }
                                                .padding(horizontal = 10.dp, vertical = 4.dp),
                                            horizontalArrangement = Arrangement.SpaceBetween,
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            Column(modifier = Modifier.weight(1f)) {
                                                Text(
                                                    text = opt.name,
                                                    fontFamily = JetBrainsMonoFamily,
                                                    fontSize = 11.sp,
                                                    fontWeight = if (checked) FontWeight.Bold else FontWeight.Normal,
                                                    color = if (isModified) NeonAmber else TextPrimary
                                                )
                                                Text(
                                                    text = "check · defecto: ${opt.defaultValue.ifBlank { "false" }}",
                                                    fontSize = 9.5.sp,
                                                    color = TextMuted
                                                )
                                            }
                                            Switch(
                                                checked = checked,
                                                onCheckedChange = { nextBool ->
                                                    val next = nextBool.toString()
                                                    customOpts = customOpts.toMutableMap().apply {
                                                        if (next.equals(opt.defaultValue, ignoreCase = true)) remove(opt.name) else put(opt.name, next)
                                                    }
                                                },
                                                colors = SwitchDefaults.colors(
                                                    checkedThumbColor = Obsidian950,
                                                    checkedTrackColor = if (isModified) NeonAmber else NeonEmerald,
                                                    uncheckedTrackColor = Obsidian750
                                                )
                                            )
                                        }
                                    }
                                    "combo" -> {
                                        Column(
                                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
                                            verticalArrangement = Arrangement.spacedBy(6.dp)
                                        ) {
                                            Text(
                                                text = "${opt.name} (combo)",
                                                fontFamily = JetBrainsMonoFamily,
                                                fontSize = 11.sp,
                                                color = if (isModified) NeonAmber else TextPrimary
                                            )
                                            Row(
                                                modifier = Modifier
                                                    .fillMaxWidth()
                                                    .horizontalScroll(rememberScrollState()),
                                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                                            ) {
                                                opt.vars.forEach { v ->
                                                    val sel = currentVal.equals(v, ignoreCase = true)
                                                    Surface(
                                                        color = if (sel) NeonCyan.copy(alpha = 0.25f) else Obsidian850,
                                                        shape = RoundedCornerShape(6.dp),
                                                        modifier = Modifier
                                                            .height(48.dp)
                                                            .border(1.dp, if (sel) NeonCyan else Obsidian700, RoundedCornerShape(6.dp))
                                                            .clickable {
                                                                customOpts = customOpts.toMutableMap().apply {
                                                                    if (v.equals(opt.defaultValue, ignoreCase = true)) remove(opt.name) else put(opt.name, v)
                                                                }
                                                            }
                                                            .padding(horizontal = 10.dp)
                                                    ) {
                                                        Box(contentAlignment = Alignment.Center) {
                                                            Text(v, fontFamily = JetBrainsMonoFamily, fontSize = 10.5.sp, color = if (sel) NeonCyan else TextSecondary)
                                                        }
                                                    }
                                                }
                                            }
                                        }
                                    }
                                    "spin" -> {
                                        Row(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .padding(horizontal = 10.dp, vertical = 6.dp),
                                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            Column(modifier = Modifier.weight(1f)) {
                                                Text(
                                                    text = opt.name,
                                                    fontFamily = JetBrainsMonoFamily,
                                                    fontSize = 11.sp,
                                                    color = if (isModified) NeonAmber else TextPrimary
                                                )
                                                Text(
                                                    text = "spin (${opt.min ?: "?"}..${opt.max ?: "?"}) · def: ${opt.defaultValue}",
                                                    fontSize = 9.5.sp,
                                                    color = TextMuted
                                                )
                                            }
                                            OutlinedTextField(
                                                value = currentVal,
                                                onValueChange = { raw ->
                                                    if (raw.all { it.isDigit() || it == '-' }) {
                                                        customOpts = customOpts.toMutableMap().apply {
                                                            if (raw.isBlank() || raw == opt.defaultValue) remove(opt.name) else put(opt.name, raw)
                                                        }
                                                    }
                                                },
                                                singleLine = true,
                                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                                                modifier = Modifier.width(96.dp)
                                            )
                                        }
                                    }
                                    else -> {
                                        Column(
                                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                                            verticalArrangement = Arrangement.spacedBy(4.dp)
                                        ) {
                                            Text(
                                                text = "${opt.name} (${opt.type})",
                                                fontFamily = JetBrainsMonoFamily,
                                                fontSize = 11.sp,
                                                color = if (isModified) NeonAmber else TextPrimary
                                            )
                                            OutlinedTextField(
                                                value = currentVal,
                                                onValueChange = { raw ->
                                                    customOpts = customOpts.toMutableMap().apply {
                                                        if (raw == opt.defaultValue) remove(opt.name) else put(opt.name, raw)
                                                    }
                                                },
                                                singleLine = true,
                                                modifier = Modifier.fillMaxWidth()
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    } else if (!isProbingOptions) {
                        Text(
                            text = "Pulsa 'Detectar' para cargar automáticamente todas las opciones UCI reales de este motor (ej. High/Middle/Low Tal, Capablanca, Petrosian).",
                            style = MaterialTheme.typography.labelSmall,
                            color = TextMuted
                        )
                    }
                }

                // Custom UCI options
                Spacer(Modifier.height(4.dp))
                Text("Opciones UCI personalizadas (setoption)", style = MaterialTheme.typography.labelLarge, color = TextSecondary)
                customOpts.forEach { (k, v) ->
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text("$k = $v", fontFamily = JetBrainsMonoFamily, fontSize = 11.sp, color = NeonCyan, modifier = Modifier.weight(1f))
                        IconButton(onClick = { customOpts = customOpts.toMutableMap().apply { remove(k) } }) {
                            Icon(Icons.Default.Delete, contentDescription = "Quitar opción", tint = NeonCrimson, modifier = Modifier.size(18.dp))
                        }
                    }
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    OutlinedTextField(
                        value = newOptName,
                        onValueChange = { newOptName = it },
                        label = { Text("Nombre", fontSize = 10.sp) },
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                    OutlinedTextField(
                        value = newOptVal,
                        onValueChange = { newOptVal = it },
                        label = { Text("Valor", fontSize = 10.sp) },
                        singleLine = true,
                        modifier = Modifier.weight(0.8f)
                    )
                    IconButton(
                        onClick = {
                            if (newOptName.isNotBlank() && newOptVal.isNotBlank()) {
                                customOpts = customOpts.toMutableMap().apply { put(newOptName.trim(), newOptVal.trim()) }
                                newOptName = ""
                                newOptVal = ""
                            }
                        }
                    ) {
                        Icon(Icons.Default.Add, contentDescription = "Añadir opción UCI", tint = NeonEmerald)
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
                    onSave(
                        profile.copy(
                            hashMb = hashMb,
                            threads = threads,
                            ponder = ponder,
                            multiPv = multiPv,
                            skillLevel = skillLevel,
                            contempt = contempt,
                            moveOverheadMs = overhead,
                            customOptions = customOpts.toMap()
                        )
                    )
                },
                colors = ButtonDefaults.buttonColors(containerColor = NeonCyan, contentColor = Obsidian950)
            ) {
                Text("Guardar UCI", fontWeight = FontWeight.Bold)
            }
        }
    )
}
