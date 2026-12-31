package com.example.audio

import android.content.Context
import android.media.AudioAttributes
import android.media.SoundPool
import android.os.Bundle
import android.speech.tts.TextToSpeech
import android.util.Log
import com.example.chess.ChessMove
import com.example.chess.GameStatus
import com.example.chess.PieceType
import java.util.Locale
import java.util.concurrent.atomic.AtomicBoolean

/**
 * Filter determining which side(s) trigger Epic Piece Voices.
 */
enum class VoiceTeamFilter(val id: String, val label: String) {
    SOLO_MI_LADO("SOLO_MI_LADO", "Mi lado"),
    LADO_GANADOR("LADO_GANADOR", "Ganador"),
    AMBOS_BANDOS("AMBOS_BANDOS", "Ambos");

    companion object {
        fun fromId(id: String): VoiceTeamFilter =
            entries.firstOrNull { it.id.equals(id, ignoreCase = true) } ?: SOLO_MI_LADO
    }
}

/**
 * Strictly ordered event contexts for piece voice lines:
 * 1. CHECK_OR_MATE  2. CAPTURE  3. MOVE
 */
enum class VoiceEventContext(val rawSuffix: String) {
    CHECK_OR_MATE("check"),
    CAPTURE("capture"),
    MOVE("move");

    companion object {
        fun fromMove(move: ChessMove, statusAfter: GameStatus): VoiceEventContext = when {
            statusAfter == GameStatus.CHECK ||
                statusAfter == GameStatus.CHECKMATE_WHITE_WINS ||
                statusAfter == GameStatus.CHECKMATE_BLACK_WINS -> CHECK_OR_MATE
            move.isCapture -> CAPTURE
            else -> MOVE
        }
    }
}

data class PieceVoiceProfile(
    val pieceType: PieceType,
    val rawPrefix: String,
    val pitch: Float,
    val speechRate: Float,
    val moveLine: String,
    val captureLine: String,
    val checkOrMateLine: String
) {
    fun lineFor(context: VoiceEventContext): String = when (context) {
        VoiceEventContext.CHECK_OR_MATE -> checkOrMateLine
        VoiceEventContext.CAPTURE -> captureLine
        VoiceEventContext.MOVE -> moveLine
    }

    fun rawResourceName(context: VoiceEventContext): String = "${rawPrefix}_${context.rawSuffix}"
}

/**
 * Canonical 18-line epic Spanish voice dictionary & acoustic pitch/rate profiles.
 * Shared identically for White and Black/Red pieces.
 */
object EpicPieceVoiceCatalog {
    val profiles: Map<PieceType, PieceVoiceProfile> = mapOf(
        PieceType.PAWN to PieceVoiceProfile(
            pieceType = PieceType.PAWN,
            rawPrefix = "pawn",
            pitch = 1.15f,
            speechRate = 1.10f,
            moveLine = "¡Un paso más!",
            captureLine = "¡Cayó!",
            checkOrMateLine = "¡Por la corona!"
        ),
        PieceType.KNIGHT to PieceVoiceProfile(
            pieceType = PieceType.KNIGHT,
            rawPrefix = "knight",
            pitch = 1.05f,
            speechRate = 1.15f,
            moveLine = "Por las sombras.",
            captureLine = "¡Sorpresa!",
            checkOrMateLine = "¡No lo viste venir!"
        ),
        PieceType.BISHOP to PieceVoiceProfile(
            pieceType = PieceType.BISHOP,
            rawPrefix = "bishop",
            pitch = 0.95f,
            speechRate = 1.00f,
            moveLine = "Línea despejada.",
            captureLine = "¡Blanco exacto!",
            checkOrMateLine = "Sentencia diagonal."
        ),
        PieceType.ROOK to PieceVoiceProfile(
            pieceType = PieceType.ROOK,
            rawPrefix = "rook",
            pitch = 0.75f,
            speechRate = 0.95f,
            moveLine = "Abran paso.",
            captureLine = "¡Aplastado!",
            checkOrMateLine = "¡Muro de hierro!"
        ),
        PieceType.QUEEN to PieceVoiceProfile(
            pieceType = PieceType.QUEEN,
            rawPrefix = "queen",
            pitch = 1.10f,
            speechRate = 0.95f,
            moveLine = "Es mi turno.",
            captureLine = "¡Fuera de mi camino!",
            checkOrMateLine = "¡Se acabó el juego!"
        ),
        PieceType.KING to PieceVoiceProfile(
            pieceType = PieceType.KING,
            rawPrefix = "king",
            pitch = 0.70f,
            speechRate = 0.88f,
            moveLine = "Mantengan la línea.",
            captureLine = "¡Yo mismo me encargo!",
            checkOrMateLine = "¡Mi trono no cae!"
        )
    )

    fun profileFor(pieceType: PieceType): PieceVoiceProfile =
        profiles[pieceType] ?: profiles.getValue(PieceType.PAWN)
}

/**
 * Lightweight, non-blocking interface for epic piece voice playback.
 */
interface PieceVoiceEngine {
    var enabled: Boolean
    var volume: Float
    val hasRawClips: Boolean

    fun speakMove(pieceType: PieceType, context: VoiceEventContext)
    fun preview(pieceType: PieceType, context: VoiceEventContext = VoiceEventContext.CHECK_OR_MATE)
    fun stop()
    fun shutdown()
}

/**
 * Native Android TextToSpeech implementation with QUEUE_FLUSH so rapid moves
 * immediately interrupt any previous utterance with zero backlog or lag.
 */
class TtsPieceVoiceEngine(context: Context) : PieceVoiceEngine {
    private val appContext = context.applicationContext
    private val ready = AtomicBoolean(false)
    private var tts: TextToSpeech? = null
    private var lastSpokenAtMs: Long = 0L

    @Volatile
    override var enabled: Boolean = true

    @Volatile
    override var volume: Float = 0.9f

    override val hasRawClips: Boolean = false

    init {
        initTts()
    }

    private fun initTts() {
        try {
            tts = TextToSpeech(appContext) { status ->
                if (status == TextToSpeech.SUCCESS) {
                    val engine = tts ?: return@TextToSpeech
                    val esEs = Locale("es", "ES")
                    val esAny = Locale("es")
                    val res = engine.setLanguage(esEs)
                    if (res == TextToSpeech.LANG_MISSING_DATA || res == TextToSpeech.LANG_NOT_SUPPORTED) {
                        val fallbackRes = engine.setLanguage(esAny)
                        if (fallbackRes == TextToSpeech.LANG_MISSING_DATA || fallbackRes == TextToSpeech.LANG_NOT_SUPPORTED) {
                            engine.language = Locale.getDefault()
                        }
                    }
                    engine.setAudioAttributes(
                        AudioAttributes.Builder()
                            .setUsage(AudioAttributes.USAGE_GAME)
                            .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
                            .build()
                    )
                    ready.set(true)
                } else {
                    Log.w("PieceVoice", "TextToSpeech init failed with status=$status")
                }
            }
        } catch (e: Exception) {
            Log.w("PieceVoice", "TextToSpeech unavailable: ${e.message}")
        }
    }

    override fun speakMove(pieceType: PieceType, context: VoiceEventContext) {
        if (!enabled) return
        val now = System.currentTimeMillis()
        // Mild anti-saturation guard for ultra-fast engine bursts while letting check/mate cut through
        if (context == VoiceEventContext.MOVE && now - lastSpokenAtMs < 180L) return
        lastSpokenAtMs = now
        speakInternal(pieceType, context)
    }

    override fun preview(pieceType: PieceType, context: VoiceEventContext) {
        lastSpokenAtMs = System.currentTimeMillis()
        speakInternal(pieceType, context, ignoreEnabled = true)
    }

    private fun speakInternal(pieceType: PieceType, context: VoiceEventContext, ignoreEnabled: Boolean = false) {
        if (!ignoreEnabled && !enabled) return
        if (!ready.get()) return
        val engine = tts ?: return
        val profile = EpicPieceVoiceCatalog.profileFor(pieceType)
        val phrase = profile.lineFor(context)

        try {
            // Dramatic cinematic boost: slight pitch/rate punch on CHECK_OR_MATE and CAPTURE
            val pitch = when (context) {
                VoiceEventContext.CHECK_OR_MATE -> (profile.pitch * 0.96f).coerceIn(0.60f, 1.35f)
                VoiceEventContext.CAPTURE -> (profile.pitch * 1.03f).coerceIn(0.60f, 1.35f)
                VoiceEventContext.MOVE -> profile.pitch
            }
            val rate = when (context) {
                VoiceEventContext.CHECK_OR_MATE -> (profile.speechRate * 0.95f).coerceIn(0.75f, 1.35f)
                VoiceEventContext.CAPTURE -> (profile.speechRate * 1.04f).coerceIn(0.75f, 1.35f)
                VoiceEventContext.MOVE -> profile.speechRate
            }
            engine.setPitch(pitch)
            engine.setSpeechRate(rate)

            val params = Bundle().apply {
                putFloat(TextToSpeech.Engine.KEY_PARAM_VOLUME, volume.coerceIn(0.1f, 1.0f))
            }
            engine.speak(phrase, TextToSpeech.QUEUE_FLUSH, params, "piece_${profile.rawPrefix}_${context.rawSuffix}")
        } catch (e: Exception) {
            Log.w("PieceVoice", "TTS speak error: ${e.message}")
        }
    }

    override fun stop() {
        try {
            tts?.stop()
        } catch (_: Exception) {
        }
    }

    override fun shutdown() {
        try {
            ready.set(false)
            tts?.stop()
            tts?.shutdown()
            tts = null
        } catch (_: Exception) {
        }
    }
}

/**
 * Optional zero-latency SoundPool engine that scans `res/raw/` using naming convention:
 *   pawn_move.ogg, knight_capture.ogg, queen_check.ogg, rook_move.ogg, etc.
 * Automatically falls back to [fallback] (TTS) for any clip not bundled in `res/raw/`.
 */
class SoundPoolPieceVoiceEngine(
    context: Context,
    private val fallback: PieceVoiceEngine
) : PieceVoiceEngine {
    private val appContext = context.applicationContext
    private val soundPool: SoundPool
    private val soundIds = mutableMapOf<String, Int>()
    private val loadedIds = mutableSetOf<Int>()
    private var activeStreamId: Int = 0
    private var lastPlayedAtMs: Long = 0L

    @Volatile
    override var enabled: Boolean = true
        set(value) {
            field = value
            fallback.enabled = value
            if (!value) stop()
        }

    @Volatile
    override var volume: Float = 0.9f
        set(value) {
            val clamped = value.coerceIn(0.1f, 1.0f)
            field = clamped
            fallback.volume = clamped
        }

    override val hasRawClips: Boolean
        get() = soundIds.isNotEmpty()

    init {
        soundPool = SoundPool.Builder()
            .setMaxStreams(1)
            .setAudioAttributes(
                AudioAttributes.Builder()
                    .setUsage(AudioAttributes.USAGE_GAME)
                    .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
                    .build()
            )
            .build()
        soundPool.setOnLoadCompleteListener { _, sampleId, status ->
            if (status == 0) {
                synchronized(loadedIds) { loadedIds.add(sampleId) }
            }
        }
        preloadAvailableRawClips()
    }

    private fun preloadAvailableRawClips() {
        val res = appContext.resources
        val pkg = appContext.packageName
        for (profile in EpicPieceVoiceCatalog.profiles.values) {
            for (ctx in VoiceEventContext.entries) {
                val name = profile.rawResourceName(ctx)
                val resId = res.getIdentifier(name, "raw", pkg)
                if (resId != 0) {
                    val sampleId = soundPool.load(appContext, resId, 1)
                    if (sampleId != 0) {
                        soundIds[name] = sampleId
                    }
                }
            }
        }
    }

    override fun speakMove(pieceType: PieceType, context: VoiceEventContext) {
        if (!enabled) return
        val now = System.currentTimeMillis()
        if (context == VoiceEventContext.MOVE && now - lastPlayedAtMs < 180L) return
        lastPlayedAtMs = now
        if (!tryPlayRawClip(pieceType, context)) {
            fallback.speakMove(pieceType, context)
        }
    }

    override fun preview(pieceType: PieceType, context: VoiceEventContext) {
        lastPlayedAtMs = System.currentTimeMillis()
        if (!tryPlayRawClip(pieceType, context)) {
            fallback.preview(pieceType, context)
        }
    }

    private fun tryPlayRawClip(pieceType: PieceType, context: VoiceEventContext): Boolean {
        val key = EpicPieceVoiceCatalog.profileFor(pieceType).rawResourceName(context)
        val sampleId = soundIds[key] ?: return false
        val isReady = synchronized(loadedIds) { loadedIds.contains(sampleId) }
        if (!isReady) return false

        return try {
            // Immediately cut any previous clip so fast play never overlaps
            if (activeStreamId != 0) {
                soundPool.stop(activeStreamId)
            }
            fallback.stop()
            val v = volume.coerceIn(0.1f, 1.0f)
            activeStreamId = soundPool.play(sampleId, v, v, 1, 0, 1.0f)
            activeStreamId != 0
        } catch (_: Exception) {
            false
        }
    }

    override fun stop() {
        try {
            if (activeStreamId != 0) {
                soundPool.stop(activeStreamId)
                activeStreamId = 0
            }
        } catch (_: Exception) {
        }
        fallback.stop()
    }

    override fun shutdown() {
        stop()
        try {
            soundPool.release()
        } catch (_: Exception) {
        }
        fallback.shutdown()
    }
}
