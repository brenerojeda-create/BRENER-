package com.example.data

import android.content.Context
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.floatPreferencesKey
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.example.audio.VoiceTeamFilter
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

private val Context.dataStore by preferencesDataStore(name = "neon_chess_prefs")

enum class AnalysisTargetSide(val id: String, val label: String) {
    AUTO("AUTO", "Auto"),
    WHITE("WHITE", "Blancas"),
    BLACK("BLACK", "Rojas"),
    BOTH("BOTH", "Ambos");

    companion object {
        fun fromId(id: String): AnalysisTargetSide =
            entries.firstOrNull { it.id.equals(id, ignoreCase = true) } ?: AUTO
    }
}

data class UserSettings(
    val boardThemeId: String = "celeste",
    val neonIntensity: Float = 0.85f,
    val showCracks: Boolean = true,
    val showCoordinates: Boolean = true,
    val showLegalDots: Boolean = true,
    val soundEnabled: Boolean = true,
    val ambientSoundEnabled: Boolean = true,
    val audioVolume: Float = 0.82f,
    val hapticsEnabled: Boolean = true,
    val playMoveTimeSec: Int = 3,
    val playerMoveTimeSec: Int = 20,
    val arenaMoveTimeSec: Int = 14,
    val analysisMoveTimeSec: Int = 6,
    val analysisMultiPv: Int = 2,
    val primaryEngineId: String = "builtin_pro",
    val secondaryEngineId: String = "builtin_tactical",
    val analysisEngineSlot: Int = 1,
    val pgnReaderMode: Boolean = false,
    val alwaysShowBestMove: Boolean = false,
    val autoplayDelayMs: Int = 1200,
    val analysisTargetSide: String = "AUTO",
    val pieceVoicesEnabled: Boolean = true,
    val voiceTeamFilter: String = VoiceTeamFilter.SOLO_MI_LADO.id,
    val voiceEngineSide: String = "WHITE"
)

class AppPreferences(private val context: Context) {
    private object Keys {
        val BOARD_THEME = stringPreferencesKey("board_theme")
        val NEON_INTENSITY = floatPreferencesKey("neon_intensity")
        val SHOW_CRACKS = booleanPreferencesKey("show_cracks")
        val SHOW_COORDS = booleanPreferencesKey("show_coords")
        val SHOW_LEGAL_DOTS = booleanPreferencesKey("show_legal_dots")
        val SOUND_ENABLED = booleanPreferencesKey("sound_enabled")
        val AMBIENT_SOUND_ENABLED = booleanPreferencesKey("ambient_sound_enabled")
        val AUDIO_VOLUME = floatPreferencesKey("audio_volume")
        val HAPTICS_ENABLED = booleanPreferencesKey("haptics_enabled")
        val PLAY_TIME = intPreferencesKey("play_move_time_sec")
        val PLAYER_TURN_TIME = intPreferencesKey("player_turn_time_sec")
        val ARENA_TIME = intPreferencesKey("arena_move_time_sec")
        val ANALYSIS_TIME = intPreferencesKey("analysis_move_time_sec")
        val ANALYSIS_MULTIPV = intPreferencesKey("analysis_multipv")
        val PRIMARY_ENGINE = stringPreferencesKey("primary_engine_id")
        val SECONDARY_ENGINE = stringPreferencesKey("secondary_engine_id")
        val ANALYSIS_SLOT = intPreferencesKey("analysis_engine_slot")
        val PGN_READER_MODE = booleanPreferencesKey("pgn_reader_mode")
        val ALWAYS_SHOW_BEST = booleanPreferencesKey("always_show_best_move")
        val AUTOPLAY_DELAY_MS = intPreferencesKey("autoplay_delay_ms")
        val ANALYSIS_TARGET_SIDE = stringPreferencesKey("analysis_target_side")
        val PIECE_VOICES_ENABLED = booleanPreferencesKey("piece_voices_enabled")
        val VOICE_TEAM_FILTER = stringPreferencesKey("voice_team_filter")
        val VOICE_ENGINE_SIDE = stringPreferencesKey("voice_engine_side")
    }

    val settingsFlow: Flow<UserSettings> = context.dataStore.data.map { prefs ->
        UserSettings(
            boardThemeId = prefs[Keys.BOARD_THEME] ?: "celeste",
            neonIntensity = prefs[Keys.NEON_INTENSITY] ?: 0.85f,
            showCracks = prefs[Keys.SHOW_CRACKS] ?: true,
            showCoordinates = prefs[Keys.SHOW_COORDS] ?: true,
            showLegalDots = prefs[Keys.SHOW_LEGAL_DOTS] ?: true,
            soundEnabled = prefs[Keys.SOUND_ENABLED] ?: true,
            ambientSoundEnabled = prefs[Keys.AMBIENT_SOUND_ENABLED] ?: true,
            audioVolume = prefs[Keys.AUDIO_VOLUME] ?: 0.82f,
            hapticsEnabled = prefs[Keys.HAPTICS_ENABLED] ?: true,
            playMoveTimeSec = prefs[Keys.PLAY_TIME] ?: 3,
            playerMoveTimeSec = prefs[Keys.PLAYER_TURN_TIME] ?: 20,
            arenaMoveTimeSec = prefs[Keys.ARENA_TIME] ?: 14,
            analysisMoveTimeSec = prefs[Keys.ANALYSIS_TIME] ?: 6,
            analysisMultiPv = prefs[Keys.ANALYSIS_MULTIPV] ?: 2,
            primaryEngineId = prefs[Keys.PRIMARY_ENGINE] ?: "builtin_pro",
            secondaryEngineId = prefs[Keys.SECONDARY_ENGINE] ?: "builtin_tactical",
            analysisEngineSlot = prefs[Keys.ANALYSIS_SLOT] ?: 1,
            pgnReaderMode = prefs[Keys.PGN_READER_MODE] ?: false,
            alwaysShowBestMove = prefs[Keys.ALWAYS_SHOW_BEST] ?: false,
            autoplayDelayMs = prefs[Keys.AUTOPLAY_DELAY_MS] ?: 1200,
            analysisTargetSide = prefs[Keys.ANALYSIS_TARGET_SIDE] ?: "AUTO",
            pieceVoicesEnabled = prefs[Keys.PIECE_VOICES_ENABLED] ?: true,
            voiceTeamFilter = prefs[Keys.VOICE_TEAM_FILTER] ?: VoiceTeamFilter.SOLO_MI_LADO.id,
            voiceEngineSide = prefs[Keys.VOICE_ENGINE_SIDE] ?: "WHITE"
        )
    }

    suspend fun setBoardTheme(id: String) = context.dataStore.edit { it[Keys.BOARD_THEME] = id }
    suspend fun setNeonIntensity(value: Float) = context.dataStore.edit { it[Keys.NEON_INTENSITY] = value.coerceIn(0.2f, 1.0f) }
    suspend fun setShowCracks(show: Boolean) = context.dataStore.edit { it[Keys.SHOW_CRACKS] = show }
    suspend fun setShowCoordinates(show: Boolean) = context.dataStore.edit { it[Keys.SHOW_COORDS] = show }
    suspend fun setShowLegalDots(show: Boolean) = context.dataStore.edit { it[Keys.SHOW_LEGAL_DOTS] = show }
    suspend fun setSoundEnabled(enabled: Boolean) = context.dataStore.edit { it[Keys.SOUND_ENABLED] = enabled }
    suspend fun setAmbientSoundEnabled(enabled: Boolean) = context.dataStore.edit { it[Keys.AMBIENT_SOUND_ENABLED] = enabled }
    suspend fun setAudioVolume(volume: Float) = context.dataStore.edit { it[Keys.AUDIO_VOLUME] = volume.coerceIn(0.1f, 1.0f) }
    suspend fun setHapticsEnabled(enabled: Boolean) = context.dataStore.edit { it[Keys.HAPTICS_ENABLED] = enabled }
    suspend fun setPlayMoveTimeSec(sec: Int) = context.dataStore.edit { it[Keys.PLAY_TIME] = sec.coerceIn(1, 60) }
    suspend fun setPlayerMoveTimeSec(sec: Int) = context.dataStore.edit { it[Keys.PLAYER_TURN_TIME] = sec.coerceIn(0, 600) } // 0 = sin límite
    suspend fun setArenaMoveTimeSec(sec: Int) = context.dataStore.edit { it[Keys.ARENA_TIME] = sec.coerceIn(1, 60) }
    suspend fun setAnalysisMoveTimeSec(sec: Int) = context.dataStore.edit { it[Keys.ANALYSIS_TIME] = sec.coerceIn(1, 60) }
    suspend fun setAnalysisMultiPv(pv: Int) = context.dataStore.edit { it[Keys.ANALYSIS_MULTIPV] = pv.coerceIn(1, 3) }
    suspend fun setPrimaryEngine(id: String) = context.dataStore.edit { it[Keys.PRIMARY_ENGINE] = id }
    suspend fun setSecondaryEngine(id: String) = context.dataStore.edit { it[Keys.SECONDARY_ENGINE] = id }
    suspend fun setAnalysisEngineSlot(slot: Int) = context.dataStore.edit { it[Keys.ANALYSIS_SLOT] = slot.coerceIn(1, 2) }
    suspend fun setPgnReaderMode(enabled: Boolean) = context.dataStore.edit { it[Keys.PGN_READER_MODE] = enabled }
    suspend fun setAlwaysShowBestMove(enabled: Boolean) = context.dataStore.edit { it[Keys.ALWAYS_SHOW_BEST] = enabled }
    suspend fun setAutoplayDelayMs(ms: Int) = context.dataStore.edit { it[Keys.AUTOPLAY_DELAY_MS] = ms.coerceIn(500, 4000) }
    suspend fun setAnalysisTargetSide(sideId: String) = context.dataStore.edit { it[Keys.ANALYSIS_TARGET_SIDE] = sideId }
    suspend fun setPieceVoicesEnabled(enabled: Boolean) = context.dataStore.edit { it[Keys.PIECE_VOICES_ENABLED] = enabled }
    suspend fun setVoiceTeamFilter(filterId: String) = context.dataStore.edit { it[Keys.VOICE_TEAM_FILTER] = filterId }
    suspend fun setVoiceEngineSide(sideId: String) = context.dataStore.edit { it[Keys.VOICE_ENGINE_SIDE] = sideId }
}
