package com.example

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.VolumeOff
import androidx.compose.material.icons.automirrored.filled.VolumeUp
import androidx.compose.material.icons.filled.Analytics
import androidx.compose.material.icons.filled.Description
import androidx.compose.material.icons.filled.Memory
import androidx.compose.material.icons.filled.Palette
import androidx.compose.material.icons.filled.RecordVoiceOver
import androidx.compose.material.icons.filled.SmartToy
import androidx.compose.material.icons.filled.SportsEsports
import androidx.compose.material.icons.filled.VoiceOverOff
import androidx.compose.material.icons.outlined.Analytics
import androidx.compose.material.icons.outlined.Description
import androidx.compose.material.icons.outlined.Memory
import androidx.compose.material.icons.outlined.SmartToy
import androidx.compose.material.icons.outlined.SportsEsports
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.ui.AppTab
import com.example.ui.ChessViewModel
import com.example.ui.components.AppearanceSettingsDialog
import com.example.ui.screens.AnalysisScreen
import com.example.ui.screens.ArenaScreen
import com.example.ui.screens.EnginesScreen
import com.example.ui.screens.PgnLibraryScreen
import com.example.ui.screens.PlayScreen
import com.example.ui.theme.JetBrainsMonoFamily
import com.example.ui.theme.NeonBoardTheme
import com.example.ui.theme.NeonChessTheme
import com.example.ui.theme.NeonViolet
import com.example.ui.theme.Obsidian700
import com.example.ui.theme.Obsidian850
import com.example.ui.theme.Obsidian900
import com.example.ui.theme.Obsidian950
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(android.graphics.Color.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.dark(android.graphics.Color.TRANSPARENT)
        )
        setContent {
            NeonChessRoot()
        }
    }
}

private data class NavDestination(
    val tab: AppTab,
    val labelRes: Int,
    val selectedIcon: ImageVector,
    val unselectedIcon: ImageVector,
    val testTag: String
)

private val navItems = listOf(
    NavDestination(AppTab.PLAY, R.string.nav_play, Icons.Filled.SportsEsports, Icons.Outlined.SportsEsports, "nav_play"),
    NavDestination(AppTab.ARENA, R.string.nav_arena, Icons.Filled.SmartToy, Icons.Outlined.SmartToy, "nav_arena"),
    NavDestination(AppTab.ANALYSIS, R.string.nav_analysis, Icons.Filled.Analytics, Icons.Outlined.Analytics, "nav_analysis"),
    NavDestination(AppTab.ENGINES, R.string.nav_engines, Icons.Filled.Memory, Icons.Outlined.Memory, "nav_engines"),
    NavDestination(AppTab.PGN, R.string.nav_pgn, Icons.Filled.Description, Icons.Outlined.Description, "nav_pgn")
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun NeonChessRoot(
    vm: ChessViewModel = viewModel()
) {
    val settings by vm.settings.collectAsStateWithLifecycle()
    val boardTheme = remember(settings.boardThemeId) { NeonBoardTheme.fromId(settings.boardThemeId) }
    val activeTab by vm.activeTab.collectAsStateWithLifecycle()
    val engines by vm.engines.collectAsStateWithLifecycle()
    val pgnGames by vm.pgnGames.collectAsStateWithLifecycle()
    val recentMatches by vm.matchRecords.collectAsStateWithLifecycle()
    val consoleLogs by vm.consoleLogs.collectAsStateWithLifecycle()
    val isInstalling by vm.isInstallingEngine.collectAsStateWithLifecycle()
    val playState by vm.playState.collectAsStateWithLifecycle()
    val arenaState by vm.arenaState.collectAsStateWithLifecycle()
    val analysisState by vm.analysisState.collectAsStateWithLifecycle()
    val bannerMessage by vm.bannerMessage.collectAsStateWithLifecycle()
    val currentTrack by vm.currentAmbientTrack.collectAsStateWithLifecycle()
    val largeDatabases by vm.largeDatabases.collectAsStateWithLifecycle()
    val activeLargeDb by vm.activeLargeDb.collectAsStateWithLifecycle()
    val activeLargeDbGameIndex by vm.activeLargeDbGameIndex.collectAsStateWithLifecycle()
    val activeLargeDbPage by vm.activeLargeDbPage.collectAsStateWithLifecycle()
    val activeLargeDbPageOffset by vm.activeLargeDbPageOffset.collectAsStateWithLifecycle()
    val isIndexingPgn by vm.isIndexingPgn.collectAsStateWithLifecycle()
    val pgnIndexProgress by vm.pgnIndexProgress.collectAsStateWithLifecycle()
    val pgnIndexFraction by vm.pgnIndexFraction.collectAsStateWithLifecycle()
    val pgnSearchQuery by vm.pgnSearchQuery.collectAsStateWithLifecycle()
    val isSearchingLargePgn by vm.isSearchingLargePgn.collectAsStateWithLifecycle()
    val pieceFilter by vm.pieceFilter.collectAsStateWithLifecycle()
    val activeFilterSummary = remember(pieceFilter) { pieceFilter.shortSummary() }
    val engineOptionDefs by vm.engineOptionDefs.collectAsStateWithLifecycle()
    val isProbingOptions by vm.isProbingOptions.collectAsStateWithLifecycle()

    var showAppearanceDialog by remember { mutableStateOf(false) }
    val snackbarHostState = remember { SnackbarHostState() }

    val lifecycleOwner = LocalLifecycleOwner.current
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_START, Lifecycle.Event.ON_RESUME -> vm.setAppInForeground(true)
                Lifecycle.Event.ON_STOP, Lifecycle.Event.ON_DESTROY -> vm.setAppInForeground(false)
                else -> Unit
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
            vm.setAppInForeground(false)
        }
    }

    LaunchedEffect(bannerMessage) {
        bannerMessage?.let { msg ->
            snackbarHostState.showSnackbar(msg)
            vm.clearBanner()
        }
    }

    // Back handler returns to Play tab from secondary screens
    BackHandler(enabled = activeTab != AppTab.PLAY) {
        vm.selectTab(AppTab.PLAY)
    }

    val engine1 = engines.firstOrNull { it.id == settings.primaryEngineId } ?: engines.firstOrNull()
    val engine2 = engines.firstOrNull { it.id == settings.secondaryEngineId } ?: engines.getOrNull(1) ?: engines.firstOrNull()

    NeonChessTheme(boardTheme = boardTheme) {
        Scaffold(
            modifier = Modifier
                .fillMaxSize()
                .background(
                    Brush.verticalGradient(
                        listOf(Obsidian950, Obsidian900, Obsidian950)
                    )
                ),
            containerColor = Color.Transparent,
            contentWindowInsets = WindowInsets.safeDrawing,
            snackbarHost = { SnackbarHost(snackbarHostState) },
            topBar = {
                TopAppBar(
                    colors = TopAppBarDefaults.topAppBarColors(
                        containerColor = Obsidian950.copy(alpha = 0.92f),
                        titleContentColor = TextPrimary
                    ),
                    title = {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Surface(
                                color = boardTheme.accentColor.copy(alpha = 0.16f),
                                shape = RoundedCornerShape(8.dp),
                                modifier = Modifier
                                    .size(30.dp)
                                    .border(1.2.dp, boardTheme.accentColor, RoundedCornerShape(8.dp))
                            ) {
                                Box(contentAlignment = Alignment.Center) {
                                    Text(
                                        text = "♞",
                                        fontSize = 18.sp,
                                        color = boardTheme.accentColor
                                    )
                                }
                            }
                            Text(
                                text = "BrenerandNeonChess2028Worldchampion",
                                style = MaterialTheme.typography.titleSmall,
                                fontSize = 12.sp,
                                letterSpacing = (-0.3).sp,
                                fontWeight = FontWeight.Bold,
                                color = TextPrimary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f)
                            )
                        }
                    },
                    actions = {
                        IconButton(
                            onClick = vm::togglePieceVoices,
                            modifier = Modifier.testTag("toggle_voice_btn")
                        ) {
                            Icon(
                                imageVector = if (settings.pieceVoicesEnabled) Icons.Default.RecordVoiceOver else Icons.Default.VoiceOverOff,
                                contentDescription = stringResource(R.string.action_voice_toggle),
                                tint = if (settings.pieceVoicesEnabled) NeonViolet else TextSecondary
                            )
                        }
                        IconButton(
                            onClick = { vm.setSoundEnabled(!settings.soundEnabled) },
                            modifier = Modifier.testTag("toggle_sound_btn")
                        ) {
                            Icon(
                                imageVector = if (settings.soundEnabled) Icons.AutoMirrored.Filled.VolumeUp else Icons.AutoMirrored.Filled.VolumeOff,
                                contentDescription = stringResource(R.string.action_sound_toggle),
                                tint = if (settings.soundEnabled) boardTheme.accentColor else TextSecondary
                            )
                        }
                        IconButton(
                            onClick = { showAppearanceDialog = true },
                            modifier = Modifier.testTag("appearance_btn")
                        ) {
                            Icon(
                                imageVector = Icons.Default.Palette,
                                contentDescription = stringResource(R.string.action_neon_settings),
                                tint = boardTheme.accentColor
                            )
                        }
                        Spacer(Modifier.width(2.dp))
                    }
                )
            },
            bottomBar = {
                NavigationBar(
                    containerColor = Obsidian950,
                    tonalElevation = 0.dp,
                    modifier = Modifier.border(width = 0.5.dp, color = Obsidian700)
                ) {
                    navItems.forEach { dest ->
                        val selected = activeTab == dest.tab
                        NavigationBarItem(
                            selected = selected,
                            onClick = { vm.selectTab(dest.tab) },
                            icon = {
                                Icon(
                                    imageVector = if (selected) dest.selectedIcon else dest.unselectedIcon,
                                    contentDescription = stringResource(dest.labelRes)
                                )
                            },
                            label = {
                                Text(
                                    text = stringResource(dest.labelRes),
                                    style = MaterialTheme.typography.labelSmall,
                                    fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                                    maxLines = 1
                                )
                            },
                            colors = NavigationBarItemDefaults.colors(
                                selectedIconColor = boardTheme.accentColor,
                                selectedTextColor = boardTheme.accentColor,
                                unselectedIconColor = TextSecondary,
                                unselectedTextColor = TextSecondary,
                                indicatorColor = boardTheme.accentColor.copy(alpha = 0.16f)
                            ),
                            modifier = Modifier.testTag(dest.testTag)
                        )
                    }
                }
            }
        ) { innerPadding ->
            Crossfade(
                targetState = activeTab,
                animationSpec = tween(180),
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding),
                label = "tab_crossfade"
            ) { tab ->
                when (tab) {
                    AppTab.PLAY -> PlayScreen(
                        state = playState,
                        engine = engine1,
                        settings = settings,
                        onSquareTapped = vm::onPlaySquareTapped,
                        onMoveDrag = vm::onPlayMoveDrag,
                        onPromote = vm::resolvePlayPromotion,
                        onDismissPromotion = vm::dismissPlayPromotion,
                        onNewGame = { color -> vm.startNewPlayGame(playerColor = color) },
                        onUndo = vm::undoPlayMove,
                        onFlip = vm::flipPlayBoard,
                        onHint = vm::requestPlayHint,
                        onResign = vm::resignPlayGame,
                        onSavePgn = vm::saveCurrentPlayGameToPgn,
                        onLoadFen = vm::loadFenIntoPlay,
                        onPlayerTimeChange = vm::setPlayerMoveTimeSec,
                        activeLargeDb = activeLargeDb,
                        activeLargeDbIndex = activeLargeDbGameIndex,
                        activeFilterSummary = activeFilterSummary,
                        onNextRandomGame = { vm.loadRandomGameFromLargeDb(AppTab.PLAY) }
                    )
                    AppTab.ARENA -> ArenaScreen(
                        state = arenaState,
                        engines = engines,
                        whiteEngine = engine1,
                        blackEngine = engine2,
                        recentMatches = recentMatches,
                        settings = settings,
                        onSelectWhiteEngine = vm::setPrimaryEngine,
                        onSelectBlackEngine = vm::setSecondaryEngine,
                        onSwapEngines = vm::swapArenaEngines,
                        onStartOrResume = { vm.startArenaMatch() },
                        onPause = vm::pauseArenaMatch,
                        onStop = vm::stopArenaMatch,
                        onStep = vm::stepArenaSingleMove,
                        onReset = vm::resetArenaBoard,
                        onFlip = vm::flipArenaBoard,
                        onSelectPly = vm::selectArenaPly,
                        onMoveTimeChange = vm::setArenaMoveTimeSec,
                        onLoadFen = vm::loadFenIntoArena,
                        onSaveMatchToLibrary = vm::saveMatchRecordToLibrary,
                        onAnalyzeMatch = vm::loadMatchRecordIntoAnalysis,
                        onExportMatchesPgn = { uri -> vm.exportPgnBundleToUri(uri, includeLibrary = false, includeMatches = true) },
                        activeLargeDb = activeLargeDb,
                        activeLargeDbIndex = activeLargeDbGameIndex,
                        activeFilterSummary = activeFilterSummary,
                        onNextRandomGame = { vm.loadRandomGameFromLargeDb(AppTab.ARENA) }
                    )
                    AppTab.ANALYSIS -> AnalysisScreen(
                        state = analysisState,
                        engine1 = engine1,
                        engine2 = engine2,
                        settings = settings,
                        onSelectEngineSlot = vm::setAnalysisEngineSlot,
                        onToggleAnalysis = vm::toggleAnalysis,
                        onToggleInfinite = vm::toggleAnalysisInfinite,
                        onFullGameSweep = vm::analyzeFullPgnGame,
                        onMoveTimeChange = vm::setAnalysisMoveTimeSec,
                        onMultiPvChange = vm::setAnalysisMultiPv,
                        onSquareTapped = vm::onAnalysisSquareTapped,
                        onMoveDrag = vm::onAnalysisMoveDrag,
                        onSelectPly = vm::selectAnalysisPly,
                        onSelectNode = vm::selectAnalysisNode,
                        onUpdateComment = vm::updateCurrentAnalysisComment,
                        onOpenPgnForReading = vm::openSmallPgnForReading,
                        onFlip = vm::flipAnalysisBoard,
                        onLoadFen = vm::loadFenIntoAnalysis,
                        onReturnToMainLine = vm::returnToMainLine,
                        onSaveAnalysisPgn = vm::saveCurrentAnalysisToPgn,
                        onToggleAutoplay = vm::toggleAutoplay,
                        onSelectTargetSide = vm::setAnalysisTargetSide,
                        onTogglePieceVoices = vm::togglePieceVoices,
                        activeLargeDb = activeLargeDb,
                        activeLargeDbIndex = activeLargeDbGameIndex,
                        activeFilterSummary = activeFilterSummary,
                        onNextRandomGame = { vm.loadRandomGameFromLargeDb(AppTab.ANALYSIS) }
                    )
                    AppTab.ENGINES -> EnginesScreen(
                        engines = engines,
                        settings = settings,
                        consoleLogs = consoleLogs,
                        isInstalling = isInstalling,
                        engineOptionDefs = engineOptionDefs,
                        isProbingOptions = isProbingOptions,
                        onInstallFromUri = vm::installEngineFromUri,
                        onScanOex = vm::scanOexEngines,
                        onAssignPrimary = vm::setPrimaryEngine,
                        onAssignSecondary = vm::setSecondaryEngine,
                        onSaveEngineConfig = vm::updateEngineConfig,
                        onProbeEngineOptions = vm::probeEngineOptions,
                        onDeleteEngine = vm::deleteEngine,
                        onClearConsole = vm::clearConsole
                    )
                    AppTab.PGN -> PgnLibraryScreen(
                        games = pgnGames,
                        largeDatabases = largeDatabases,
                        activeLargeDb = activeLargeDb,
                        activeLargeDbPage = activeLargeDbPage,
                        activeLargeDbPageOffset = activeLargeDbPageOffset,
                        isIndexingPgn = isIndexingPgn,
                        pgnIndexProgress = pgnIndexProgress,
                        pgnIndexFraction = pgnIndexFraction,
                        pgnSearchQuery = pgnSearchQuery,
                        isSearchingLargePgn = isSearchingLargePgn,
                        pieceFilter = pieceFilter,
                        onImportPgnUri = vm::importPgnFromUri,
                        onIndexLargePgnUri = vm::indexLargePgnUri,
                        onImportPgnText = vm::importPgnText,
                        onLoadIntoMode = vm::loadPgnIntoMode,
                        onDeleteGame = vm::deletePgnGame,
                        onSelectLargeDb = vm::selectLargePgnDb,
                        onDeleteLargeDb = vm::deleteLargePgnDb,
                        onLoadLargePage = vm::loadLargePgnPage,
                        onSearchLargePgn = vm::searchLargePgn,
                        onApplyPieceFilter = vm::applyPieceFilter,
                        onClearPieceFilter = vm::clearPieceFilter,
                        onLoadLargeGame = vm::loadLargePgnGame,
                        onLoadRandomLargeGame = vm::loadRandomGameFromLargeDb,
                        matchesCount = recentMatches.size,
                        onExportHistoryPgn = { uri, incLib, incMatches -> vm.exportPgnBundleToUri(uri, incLib, incMatches) }
                    )
                }
            }
        }

        if (showAppearanceDialog) {
            AppearanceSettingsDialog(
                settings = settings,
                currentTrackLabel = currentTrack.label,
                currentTrackCategory = currentTrack.category,
                onThemeSelect = vm::setBoardTheme,
                onIntensityChange = vm::setNeonIntensity,
                onVolumeChange = vm::setAudioVolume,
                onNextTrack = vm::skipAmbientTrack,
                onCracksToggle = vm::setShowCracks,
                onCoordinatesToggle = vm::setShowCoordinates,
                onLegalDotsToggle = vm::setShowLegalDots,
                onSoundToggle = vm::setSoundEnabled,
                onAmbientToggle = vm::setAmbientSoundEnabled,
                onHapticsToggle = vm::setHapticsEnabled,
                onPgnReaderToggle = vm::setPgnReaderMode,
                onOpenPgnForReading = vm::openSmallPgnForReading,
                onAlwaysShowBestToggle = vm::setAlwaysShowBestMove,
                onAutoplayDelayChange = vm::setAutoplayDelayMs,
                onAnalysisTargetSideSelect = vm::setAnalysisTargetSide,
                onPieceVoicesToggle = vm::setPieceVoicesEnabled,
                onVoiceTeamFilterSelect = vm::setVoiceTeamFilter,
                onVoiceEngineSideSelect = vm::setVoiceEngineSide,
                onPreviewPieceVoice = vm::previewPieceVoice,
                hasCustomRawVoiceClips = vm.hasCustomRawVoiceClips,
                onDismiss = { showAppearanceDialog = false }
            )
        }
    }
}
