package com.example.audio

import android.content.Context
import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioTrack
import android.os.Build
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlin.math.PI
import kotlin.math.exp
import kotlin.math.sin
import kotlin.math.tanh
import kotlin.random.Random

/**
 * 10 distinct instrumental ambient soundtracks (zero vocals/lyrics):
 * 2 nature/rain tracks, 1 city/schoolyard-bells track, and 7 varied gamer/music tracks
 * (Punk, Electro, Light Metal, 8-bit Chiptune, Lo-Fi Chill, Synthwave, Epic RPG).
 */
enum class AmbientTrack(val id: Int, val label: String, val category: String) {
    RAIN(0, "Lluvia suave nocturna", "Naturaleza"),
    FOREST(1, "Bosque y brisa", "Naturaleza"),
    CITY_PLAYGROUND(2, "Ciudad y patio escolar", "Ciudad"),
    PUNK(3, "Punk instrumental", "Gamer"),
    ELECTRO(4, "Electro Pulse", "Gamer"),
    LIGHT_METAL(5, "Metal ligero", "Gamer"),
    CHIPTUNE(6, "Arcade 8-bit", "Gamer"),
    LOFI_CHILL(7, "Lo-Fi Ajedrez", "Gamer"),
    SYNTHWAVE(8, "Synthwave Neón", "Gamer"),
    EPIC_RPG(9, "Mazmorra Épica RPG", "Gamer"),
    VICTORY_PULSE(10, "Pulso de Victoria", "Motivante"),
    CYBER_RUN(11, "Carrera Cibernética", "Motivante"),
    CHAMPION_MARCH(12, "Marcha Campeón", "Motivante")
}

/**
 * Low-latency synthesized chess sound effects AND 10 random instrumental ambient soundtracks
 * using PCM AudioTrack buffers. Slightly boosted volume with configurable gain slider.
 */
class ChessSoundManager(private val context: Context) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val sampleRate = 22050 // Crisp & fast synthesis for long musical loops
    private val sfxSampleRate = 44100

    @Volatile
    var soundEnabled: Boolean = true

    @Volatile
    var ambientEnabled: Boolean = true

    @Volatile
    var audioVolume: Float = 0.82f

    @Volatile
    var hapticsEnabled: Boolean = true

    @Volatile
    private var inForeground: Boolean = false

    private var ambientJob: Job? = null
    @Volatile
    private var skipRequested: Boolean = false

    private val _currentTrack = MutableStateFlow(AmbientTrack.entries.random())
    val currentTrack: StateFlow<AmbientTrack> = _currentTrack.asStateFlow()

    private val moveBuffer: ShortArray by lazy { synthMove() }
    private val captureBuffer: ShortArray by lazy { synthCapture() }
    private val checkBuffer: ShortArray by lazy { synthCheck() }
    private val castleBuffer: ShortArray by lazy { synthCastle() }
    private val promoBuffer: ShortArray by lazy { synthPromotion() }
    private val gameOverBuffer: ShortArray by lazy { synthGameOver() }

    fun setForeground(active: Boolean) {
        inForeground = active
        updateAmbientState()
    }

    fun updateAmbientState() {
        val shouldPlay = inForeground && ambientEnabled
        if (shouldPlay) {
            if (ambientJob?.isActive != true) {
                startAmbientLoop()
            }
        } else {
            ambientJob?.cancel()
            ambientJob = null
        }
    }

    fun skipToRandomTrack() {
        val others = AmbientTrack.entries.filter { it != _currentTrack.value }
        _currentTrack.value = others.random()
        skipRequested = true
        if (inForeground && ambientEnabled) {
            ambientJob?.cancel()
            startAmbientLoop(keepCurrentTrack = true)
        }
    }

    private fun startAmbientLoop(keepCurrentTrack: Boolean = false) {
        ambientJob?.cancel()
        if (!keepCurrentTrack) {
            _currentTrack.value = AmbientTrack.entries.random()
        }
        ambientJob = scope.launch {
            while (isActive && inForeground && ambientEnabled) {
                skipRequested = false
                val track = _currentTrack.value
                val pcm = synthesizeTrack(track)
                val vol = (audioVolume * 0.34f).coerceIn(0.05f, 0.50f)
                playAmbientBufferInterruptible(pcm, vol)
                if (!isActive || !inForeground || !ambientEnabled) break
                if (!skipRequested) {
                    delay(450L)
                    val others = AmbientTrack.entries.filter { it != track }
                    _currentTrack.value = others.random()
                }
            }
        }
    }

    fun release() {
        ambientJob?.cancel()
        scope.cancel()
    }

    fun playMove() {
        playSfx(moveBuffer, 1.0f)
        vibrate(18L, 75)
    }

    fun playCapture() {
        playSfx(captureBuffer, 1.0f)
        vibrate(42L, 170)
    }

    fun playCheck() {
        playSfx(checkBuffer, 1.0f)
        vibrate(50L, 165)
    }

    fun playCastle() {
        playSfx(castleBuffer, 1.0f)
        vibrate(28L, 95)
    }

    fun playPromotion() {
        playSfx(promoBuffer, 1.0f)
        vibrate(40L, 130)
    }

    fun playGameOver() {
        playSfx(gameOverBuffer, 1.0f)
        vibrate(85L, 190)
    }

    private fun playSfx(pcm: ShortArray, baseVol: Float) {
        if (!soundEnabled) return
        // Boost SFX headroom so the most recent move always stands out clearly over ambient tracks
        val vol = (baseVol * (0.35f + 0.65f * audioVolume)).coerceIn(0.25f, 1.0f)
        scope.launch {
            var track: AudioTrack? = null
            try {
                track = buildTrack(pcm.size * 2, sfxSampleRate, AudioAttributes.CONTENT_TYPE_SONIFICATION)
                track.setVolume(vol)
                track.write(pcm, 0, pcm.size)
                track.play()
                delay((pcm.size * 1000L) / sfxSampleRate + 80L)
            } catch (_: Exception) {
            } finally {
                try {
                    track?.stop()
                    track?.release()
                } catch (_: Exception) { }
            }
        }
    }

    private suspend fun playAmbientBufferInterruptible(pcm: ShortArray, volume: Float) {
        var track: AudioTrack? = null
        try {
            track = buildTrack(pcm.size * 2, sampleRate, AudioAttributes.CONTENT_TYPE_MUSIC)
            track.setVolume(volume)
            track.write(pcm, 0, pcm.size)
            track.play()
            val totalMs = (pcm.size * 1000L) / sampleRate
            var elapsed = 0L
            while (elapsed < totalMs && inForeground && ambientEnabled && !skipRequested) {
                track.setVolume((audioVolume * 0.34f).coerceIn(0.05f, 0.50f))
                val step = 180L
                delay(step)
                elapsed += step
            }
        } catch (_: Exception) {
        } finally {
            try {
                track?.stop()
                track?.release()
            } catch (_: Exception) { }
        }
    }

    private fun buildTrack(byteCount: Int, rate: Int, contentType: Int): AudioTrack =
        AudioTrack.Builder()
            .setAudioAttributes(
                AudioAttributes.Builder()
                    .setUsage(AudioAttributes.USAGE_GAME)
                    .setContentType(contentType)
                    .build()
            )
            .setAudioFormat(
                AudioFormat.Builder()
                    .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                    .setSampleRate(rate)
                    .setChannelMask(AudioFormat.CHANNEL_OUT_MONO)
                    .build()
            )
            .setBufferSizeInBytes(byteCount)
            .setTransferMode(AudioTrack.MODE_STATIC)
            .build()

    private fun vibrate(ms: Long, amplitude: Int) {
        if (!hapticsEnabled) return
        try {
            val vibrator = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                context.getSystemService(VibratorManager::class.java)?.defaultVibrator
            } else {
                @Suppress("DEPRECATION")
                context.getSystemService(Context.VIBRATOR_SERVICE) as? Vibrator
            } ?: return
            if (!vibrator.hasVibrator()) return
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                vibrator.vibrate(VibrationEffect.createOneShot(ms, amplitude.coerceIn(1, 255)))
            } else {
                @Suppress("DEPRECATION")
                vibrator.vibrate(ms)
            }
        } catch (_: Exception) { }
    }

    private fun synthesizeTrack(track: AmbientTrack): ShortArray = when (track) {
        AmbientTrack.RAIN -> synthRain(9.0)
        AmbientTrack.FOREST -> synthForest(9.0)
        AmbientTrack.CITY_PLAYGROUND -> synthCityPlayground(9.5)
        AmbientTrack.PUNK -> synthPunkLoop(7.5)
        AmbientTrack.ELECTRO -> synthElectroLoop(7.8)
        AmbientTrack.LIGHT_METAL -> synthLightMetalLoop(8.0)
        AmbientTrack.CHIPTUNE -> synthChiptuneLoop(7.6)
        AmbientTrack.LOFI_CHILL -> synthLoFiLoop(9.0)
        AmbientTrack.SYNTHWAVE -> synthSynthwaveLoop(8.5)
        AmbientTrack.EPIC_RPG -> synthEpicRpgLoop(9.5)
        AmbientTrack.VICTORY_PULSE -> synthVictoryPulseLoop(8.4)
        AmbientTrack.CYBER_RUN -> synthCyberRunLoop(8.0)
        AmbientTrack.CHAMPION_MARCH -> synthChampionMarchLoop(8.8)
    }

    private fun fadeEnvelope(i: Int, len: Int, fadeSamples: Int = sampleRate / 2): Double {
        return when {
            i < fadeSamples -> i.toDouble() / fadeSamples
            i > len - fadeSamples -> (len - i).toDouble() / fadeSamples
            else -> 1.0
        }.coerceIn(0.0, 1.0)
    }

    private fun squareWave(phase: Double): Double = if (sin(2 * PI * phase) >= 0.0) 1.0 else -1.0
    private fun sawWave(phase: Double): Double = 2.0 * (phase - kotlin.math.floor(phase + 0.5))
    private fun triWave(phase: Double): Double = 2.0 * kotlin.math.abs(sawWave(phase)) - 1.0

    // 1. Soft Rain & Water Droplets (Nature)
    private fun synthRain(dur: Double): ShortArray {
        val len = (sampleRate * dur).toInt()
        val rng = Random(System.nanoTime())
        var lp1 = 0.0
        var lp2 = 0.0
        var dropFreq = 900.0
        var dropAge = 999999
        return ShortArray(len) { i ->
            val white = rng.nextDouble(-1.0, 1.0)
            lp1 += (white - lp1) * 0.08
            lp2 += (lp1 - lp2) * 0.04
            val rain = lp2 * 1.9 + (white * 0.09)
            if (rng.nextInt(14_000) == 0) {
                dropAge = 0
                dropFreq = rng.nextDouble(650.0, 1550.0)
            }
            val drop = if (dropAge < sampleRate / 5) {
                val dt = dropAge.toDouble() / sampleRate
                dropAge++
                sin(2 * PI * (dropFreq + dt * 500.0) * dt) * exp(-dt * 26.0) * 0.35
            } else 0.0
            val thunder = sin(2 * PI * 54.0 * (i.toDouble() / sampleRate)) * 0.08 * (0.5 + 0.5 * sin(2 * PI * 0.14 * i / sampleRate))
            val env = fadeEnvelope(i, len)
            ((rain + drop + thunder) * env * 13500).toInt().coerceIn(-32767, 32767).toShort()
        }
    }

    // 2. Forest Breeze & Airy Bird Chimes (Nature)
    private fun synthForest(dur: Double): ShortArray {
        val len = (sampleRate * dur).toInt()
        val rng = Random(System.nanoTime())
        var windLp = 0.0
        val birdNotes = doubleArrayOf(1318.5, 1568.0, 1760.0, 2093.0)
        var chirpT = 999999
        var chirpF = 1568.0
        return ShortArray(len) { i ->
            val t = i.toDouble() / sampleRate
            val noise = rng.nextDouble(-1.0, 1.0)
            windLp += (noise - windLp) * 0.025
            val swell = 0.55 + 0.45 * sin(2 * PI * 0.18 * t)
            if (rng.nextInt(28_000) == 0) {
                chirpT = 0
                chirpF = birdNotes[rng.nextInt(birdNotes.size)]
            }
            val chirp = if (chirpT < sampleRate / 3) {
                val dt = chirpT.toDouble() / sampleRate
                chirpT++
                val glide = chirpF * (1.0 + 0.18 * sin(2 * PI * 14.0 * dt))
                sin(2 * PI * glide * dt) * exp(-dt * 8.5) * 0.24
            } else 0.0
            val warmPad = (sin(2 * PI * 196.0 * t) + 0.6 * sin(2 * PI * 293.66 * t)) * 0.12
            val env = fadeEnvelope(i, len)
            (((windLp * 2.2 * swell) + chirp + warmPad) * env * 13000).toInt().coerceIn(-32767, 32767).toShort()
        }
    }

    // 3. City Distant Hum & Playful Playground Chimes/Bells (Instrumental, zero recordings)
    private fun synthCityPlayground(dur: Double): ShortArray {
        val len = (sampleRate * dur).toInt()
        val rng = Random(System.nanoTime())
        var cityLp = 0.0
        // Cheerful playful C-major glockenspiel / bell pattern reminiscent of a sunny schoolyard
        val bellSeq = doubleArrayOf(523.25, 659.25, 783.99, 659.25, 880.0, 783.99, 698.46, 659.25, 587.33, 783.99, 1046.5, 880.0)
        val stepLen = (sampleRate * 0.42).toInt()
        return ShortArray(len) { i ->
            val t = i.toDouble() / sampleRate
            cityLp += (rng.nextDouble(-1.0, 1.0) - cityLp) * 0.015
            val hum = cityLp * 1.15 + sin(2 * PI * 75.0 * t) * 0.05
            val stepIdx = (i / stepLen)
            val localT = (i % stepLen).toDouble() / sampleRate
            val noteFreq = bellSeq[stepIdx % bellSeq.size]
            val bell = (sin(2 * PI * noteFreq * localT) + 0.35 * sin(2 * PI * noteFreq * 2.0 * localT)) *
                exp(-localT * 6.5) * 0.30
            // Soft cheerful counter-chime every 3 beats
            val accent = if (stepIdx % 3 == 0) {
                sin(2 * PI * (noteFreq * 1.25) * localT) * exp(-localT * 9.0) * 0.16
            } else 0.0
            val warmChord = (sin(2 * PI * 261.63 * t) + sin(2 * PI * 329.63 * t)) * 0.08
            val env = fadeEnvelope(i, len)
            ((hum + bell + accent + warmChord) * env * 13500).toInt().coerceIn(-32767, 32767).toShort()
        }
    }

    // 4. Punk Instrumental (~162 BPM palm-muted power chords + kick/snare pulse)
    private fun synthPunkLoop(dur: Double): ShortArray {
        val len = (sampleRate * dur).toInt()
        val rng = Random(7)
        val beatSec = 60.0 / 162.0
        val stepSec = beatSec / 2.0 // eighth notes
        val roots = doubleArrayOf(110.0, 110.0, 146.83, 146.83, 164.81, 164.81, 130.81, 146.83) // A-D-E-C-D
        return ShortArray(len) { i ->
            val t = i.toDouble() / sampleRate
            val step = (t / stepSec).toInt()
            val st = t % stepSec
            val barChord = roots[(step / 4) % roots.size]
            // Power chord (root + 5th + octave) with soft overdrive tanh
            val rawGtr = sawWave(barChord * t) * 0.45 + sawWave(barChord * 1.498 * t) * 0.35 + squareWave(barChord * 2.0 * t) * 0.15
            val gtrEnv = exp(-st * 11.5) * 0.85
            val guitar = tanh(rawGtr * 2.1) * gtrEnv * 0.32
            val bass = squareWave(barChord * 0.5 * t) * exp(-st * 8.0) * 0.22
            val kick = if (step % 4 == 0) sin(2 * PI * (120.0 * exp(-st * 18.0)) * st) * exp(-st * 18.0) * 0.52 else 0.0
            val snare = if (step % 4 == 2) rng.nextDouble(-1.0, 1.0) * exp(-st * 26.0) * 0.28 else 0.0
            val env = fadeEnvelope(i, len)
            ((guitar + bass + kick + snare) * env * 13500).toInt().coerceIn(-32767, 32767).toShort()
        }
    }

    // 5. Electro Pulse (126 BPM arpeggiator + four-on-the-floor kick)
    private fun synthElectroLoop(dur: Double): ShortArray {
        val len = (sampleRate * dur).toInt()
        val beatSec = 60.0 / 126.0
        val stepSec = beatSec / 4.0
        val arp = doubleArrayOf(220.0, 261.63, 329.63, 392.0, 440.0, 392.0, 329.63, 261.63)
        return ShortArray(len) { i ->
            val t = i.toDouble() / sampleRate
            val step = (t / stepSec).toInt()
            val st = t % stepSec
            val bt = t % beatSec
            val freq = arp[step % arp.size] * (if ((step / 16) % 2 == 0) 1.0 else 0.8909)
            val lead = sawWave(freq * t) * exp(-st * 14.0) * 0.22
            val bass = sawWave(freq * 0.25 * t) * exp(-st * 8.0) * 0.24
            val kick = sin(2 * PI * (115.0 * exp(-bt * 16.0)) * bt) * exp(-bt * 13.0) * 0.50
            val env = fadeEnvelope(i, len)
            ((lead + bass + kick) * env * 13500).toInt().coerceIn(-32767, 32767).toShort()
        }
    }

    // 6. Light Metal Instrumental (Melodic driving fifths + crisp double-time pulse)
    private fun synthLightMetalLoop(dur: Double): ShortArray {
        val len = (sampleRate * dur).toInt()
        val rng = Random(13)
        val stepSec = 60.0 / 140.0 / 2.0
        val riff = doubleArrayOf(82.41, 82.41, 98.0, 82.41, 110.0, 82.41, 123.47, 110.0) // E minor melodic
        return ShortArray(len) { i ->
            val t = i.toDouble() / sampleRate
            val step = (t / stepSec).toInt()
            val st = t % stepSec
            val f = riff[step % riff.size]
            val chord = tanh((sawWave(f * t) + 0.7 * sawWave(f * 1.498 * t) + 0.4 * sawWave(f * 2.0 * t)) * 2.6) * exp(-st * 8.5) * 0.30
            val hihat = rng.nextDouble(-1.0, 1.0) * exp(-st * 38.0) * 0.14
            val kick = if (step % 2 == 0) sin(2 * PI * (95.0 * exp(-st * 22.0)) * st) * exp(-st * 19.0) * 0.40 else 0.0
            val leadNote = f * 4.0
            val lead = if (step % 4 == 3) sin(2 * PI * leadNote * t) * exp(-st * 7.0) * 0.18 else 0.0
            val env = fadeEnvelope(i, len)
            ((chord + hihat + kick + lead) * env * 13200).toInt().coerceIn(-32767, 32767).toShort()
        }
    }

    // 7. Chiptune 8-bit Gamer
    private fun synthChiptuneLoop(dur: Double): ShortArray {
        val len = (sampleRate * dur).toInt()
        val stepSec = 0.14
        val melody = doubleArrayOf(523.25, 659.25, 783.99, 1046.5, 880.0, 783.99, 659.25, 587.33, 523.25, 659.25, 783.99, 698.46, 659.25, 587.33, 523.25, 392.0)
        val bassLine = doubleArrayOf(130.81, 130.81, 164.81, 196.0, 174.61, 174.61, 196.0, 146.83)
        return ShortArray(len) { i ->
            val t = i.toDouble() / sampleRate
            val step = (t / stepSec).toInt()
            val st = t % stepSec
            val lead = squareWave(melody[step % melody.size] * t) * exp(-st * 7.5) * 0.18
            val bass = triWave(bassLine[(step / 2) % bassLine.size] * t) * 0.30
            val env = fadeEnvelope(i, len)
            ((lead + bass) * env * 12500).toInt().coerceIn(-32767, 32767).toShort()
        }
    }

    // 8. Lo-Fi Chess Chill (Warm Rhodes chords + soft vinyl crackle)
    private fun synthLoFiLoop(dur: Double): ShortArray {
        val len = (sampleRate * dur).toInt()
        val rng = Random(29)
        val chords = arrayOf(
            doubleArrayOf(220.0, 261.63, 329.63, 392.0),   // Am7
            doubleArrayOf(174.61, 220.0, 261.63, 329.63),  // Fmaj7
            doubleArrayOf(196.0, 246.94, 293.66, 349.23),  // G7
            doubleArrayOf(130.81, 196.0, 246.94, 329.63)   // Cmaj7
        )
        val chordLen = (sampleRate * 2.25).toInt()
        return ShortArray(len) { i ->
            val t = i.toDouble() / sampleRate
            val cIdx = (i / chordLen) % chords.size
            val ct = (i % chordLen).toDouble() / sampleRate
            val ch = chords[cIdx]
            var keys = 0.0
            for (f in ch) {
                keys += sin(2 * PI * f * t) * 0.25 + sin(2 * PI * (f * 2.001) * t) * 0.06
            }
            val keyEnv = (1.0 - exp(-ct * 12.0)) * exp(-ct * 1.1)
            val vinyl = if (rng.nextInt(1900) == 0) rng.nextDouble(-0.5, 0.5) else rng.nextDouble(-0.015, 0.015)
            val beatT = t % 0.75
            val kick = sin(2 * PI * (80.0 * exp(-beatT * 14.0)) * beatT) * exp(-beatT * 12.0) * 0.22
            val env = fadeEnvelope(i, len)
            ((keys * keyEnv * 0.65 + kick + vinyl * 0.35) * env * 13500).toInt().coerceIn(-32767, 32767).toShort()
        }
    }

    // 9. Synthwave Neon (80s analog lush pad + sweeping fifths)
    private fun synthSynthwaveLoop(dur: Double): ShortArray {
        val len = (sampleRate * dur).toInt()
        val bassNotes = doubleArrayOf(65.41, 73.42, 87.31, 98.0)
        val barLen = (sampleRate * 2.1).toInt()
        return ShortArray(len) { i ->
            val t = i.toDouble() / sampleRate
            val bIdx = (i / barLen) % bassNotes.size
            val root = bassNotes[bIdx]
            val pulse = 0.55 + 0.45 * sin(2 * PI * 4.0 * t)
            val bass = (sawWave(root * t) + 0.5 * sawWave(root * 1.005 * t)) * 0.22 * pulse
            val pad = (sin(2 * PI * (root * 4.0) * t) + sin(2 * PI * (root * 6.0) * t) + sin(2 * PI * (root * 5.0) * t)) * 0.14
            val shimmer = sin(2 * PI * (root * 8.0) * t) * (0.5 + 0.5 * sin(2 * PI * 0.6 * t)) * 0.08
            val env = fadeEnvelope(i, len)
            ((bass + pad + shimmer) * env * 13500).toInt().coerceIn(-32767, 32767).toShort()
        }
    }

    // 10. Epic Dungeon RPG (Harp arpeggio + deep timpani swell)
    private fun synthEpicRpgLoop(dur: Double): ShortArray {
        val len = (sampleRate * dur).toInt()
        val harp = doubleArrayOf(146.83, 220.0, 293.66, 349.23, 440.0, 349.23, 293.66, 220.0, 130.81, 196.0, 261.63, 329.63)
        val stepLen = (sampleRate * 0.38).toInt()
        return ShortArray(len) { i ->
            val t = i.toDouble() / sampleRate
            val idx = i / stepLen
            val lt = (i % stepLen).toDouble() / sampleRate
            val hf = harp[idx % harp.size]
            val pluck = (sin(2 * PI * hf * lt) + 0.3 * sin(2 * PI * hf * 2.0 * lt)) * exp(-lt * 4.5) * 0.32
            val timpT = t % 2.4
            val timpani = sin(2 * PI * (68.0 * exp(-timpT * 2.5)) * timpT) * exp(-timpT * 2.8) * 0.34
            val choir = (sin(2 * PI * 146.83 * t) + sin(2 * PI * 220.0 * t)) * 0.12
            val env = fadeEnvelope(i, len)
            ((pluck + timpani + choir) * env * 13500).toInt().coerceIn(-32767, 32767).toShort()
        }
    }

    // 11. Victory Pulse (Motivating uplifting synth arpeggio + randomized bright chord progression)
    private fun synthVictoryPulseLoop(dur: Double): ShortArray {
        val len = (sampleRate * dur).toInt()
        val rng = Random(System.nanoTime())
        val progressions = arrayOf(
            doubleArrayOf(261.63, 329.63, 392.0, 293.66), // C - E - G - D
            doubleArrayOf(220.0, 261.63, 329.63, 392.0),  // Am - C - E - G
            doubleArrayOf(293.66, 369.99, 440.0, 329.63)  // D - F# - A - E
        )
        val prog = progressions[rng.nextInt(progressions.size)]
        val beatSec = 60.0 / 132.0
        val stepSec = beatSec / 2.0
        val mults = doubleArrayOf(1.0, 1.25, 1.5, 2.0, 1.5, 1.25, 1.5, 2.0)
        return ShortArray(len) { i ->
            val t = i.toDouble() / sampleRate
            val step = (t / stepSec).toInt()
            val st = t % stepSec
            val bt = t % beatSec
            val root = prog[(step / 8) % prog.size]
            val arpFreq = root * mults[step % mults.size]
            val lead = (sawWave(arpFreq * t) * 0.24 + sin(2 * PI * arpFreq * t) * 0.34) * exp(-st * 7.5)
            val pad = (sin(2 * PI * (root * 0.5) * t) + sin(2 * PI * (root * 0.75) * t)) * 0.16
            val kick = sin(2 * PI * (128.0 * exp(-bt * 18.0)) * bt) * exp(-bt * 14.0) * 0.48
            val snare = if (step % 4 == 2) rng.nextDouble(-1.0, 1.0) * exp(-st * 24.0) * 0.18 else 0.0
            val env = fadeEnvelope(i, len)
            (tanh((lead + pad + kick + snare) * 1.15) * env * 14200).toInt().coerceIn(-32767, 32767).toShort()
        }
    }

    // 12. Cyber Run (High-energy inspiring bassline + randomized fifth lead motif)
    private fun synthCyberRunLoop(dur: Double): ShortArray {
        val len = (sampleRate * dur).toInt()
        val rng = Random(System.nanoTime())
        val baseSet = doubleArrayOf(110.0, 123.47, 130.81, 146.83)
        val rootBase = baseSet[rng.nextInt(baseSet.size)]
        val pattern = DoubleArray(8) { idx ->
            val choices = doubleArrayOf(1.0, 1.189, 1.335, 1.498, 1.782, 2.0)
            if (idx == 0) 1.0 else choices[rng.nextInt(choices.size)]
        }
        val stepSec = 60.0 / 146.0 / 2.0
        return ShortArray(len) { i ->
            val t = i.toDouble() / sampleRate
            val step = (t / stepSec).toInt()
            val st = t % stepSec
            val barShift = when ((step / 16) % 4) {
                0 -> 1.0
                1 -> 1.189
                2 -> 1.335
                else -> 1.498
            }
            val bassF = rootBase * 0.5 * barShift
            val leadF = rootBase * 2.0 * barShift * pattern[step % pattern.size]
            val bass = sawWave(bassF * t) * exp(-st * 9.0) * 0.28
            val lead = (squareWave(leadF * t) * 0.14 + sawWave(leadF * 1.003 * t) * 0.18) * exp(-st * 8.5)
            val kick = if (step % 2 == 0) sin(2 * PI * (120.0 * exp(-st * 20.0)) * st) * exp(-st * 16.0) * 0.45 else 0.0
            val env = fadeEnvelope(i, len)
            (tanh((bass + lead + kick) * 1.2) * env * 13800).toInt().coerceIn(-32767, 32767).toShort()
        }
    }

    // 13. Champion March (Heroic energetic fanfare chimes + driving timpani rhythm)
    private fun synthChampionMarchLoop(dur: Double): ShortArray {
        val len = (sampleRate * dur).toInt()
        val rng = Random(System.nanoTime())
        val fanfare = doubleArrayOf(261.63, 329.63, 392.0, 523.25, 440.0, 392.0, 349.23, 392.0, 523.25, 587.33, 659.25, 523.25)
        val transpose = if (rng.nextBoolean()) 1.0 else 1.12246 // C major or D major
        val beatSec = 60.0 / 124.0
        val stepLen = (sampleRate * beatSec * 0.75).toInt()
        return ShortArray(len) { i ->
            val t = i.toDouble() / sampleRate
            val idx = i / stepLen
            val lt = (i % stepLen).toDouble() / sampleRate
            val f = fanfare[idx % fanfare.size] * transpose
            val brass = (sawWave(f * t) * 0.16 + sin(2 * PI * f * t) * 0.28 + sin(2 * PI * f * 1.5 * t) * 0.14) *
                (1.0 - exp(-lt * 22.0)) * exp(-lt * 3.8)
            val bt = t % beatSec
            val timp = if ((t / beatSec).toInt() % 2 == 0) {
                sin(2 * PI * (82.0 * exp(-bt * 6.0)) * bt) * exp(-bt * 5.0) * 0.42
            } else {
                sin(2 * PI * (110.0 * exp(-bt * 8.0)) * bt) * exp(-bt * 7.5) * 0.24
            }
            val cymbal = if ((t / beatSec).toInt() % 4 == 0) {
                rng.nextDouble(-1.0, 1.0) * exp(-bt * 26.0) * 0.12
            } else 0.0
            val env = fadeEnvelope(i, len)
            (tanh((brass + timp + cymbal) * 1.15) * env * 14400).toInt().coerceIn(-32767, 32767).toShort()
        }
    }

    // Brief (~78ms), punchy, LOUD move sound so every recent move pops audibly above soundtracks
    private fun synthMove(): ShortArray {
        val len = (sfxSampleRate * 0.078).toInt()
        return ShortArray(len) { i ->
            val t = i.toDouble() / sfxSampleRate
            val env = exp(-t * 48.0) * (1.0 - exp(-t * 2400.0))
            val punch = sin(2 * PI * (420.0 - 260.0 * t * 9.0) * t) * 0.92
            val snap = sin(2 * PI * 1240.0 * t) * exp(-t * 95.0) * 0.56
            val click = sin(2 * PI * 2450.0 * t) * exp(-t * 190.0) * 0.34
            val raw = tanh((punch + snap + click) * 1.95)
            (raw * env * 32600).toInt().coerceIn(-32767, 32767).toShort()
        }
    }

    // Dramatically distinct capture sound: sharp metallic sword-clash + crystalline crack + deep impact
    private fun synthCapture(): ShortArray {
        val len = (sfxSampleRate * 0.24).toInt()
        val rng = Random(42)
        var prevNoise = 0.0
        return ShortArray(len) { i ->
            val t = i.toDouble() / sfxSampleRate
            // 1. Heavy sub-bass impact thump
            val impactEnv = exp(-t * 24.0) * (1.0 - exp(-t * 2000.0))
            val sub = sin(2 * PI * (155.0 * exp(-t * 16.0) + 48.0) * t) * impactEnv * 0.78
            // 2. Crisp high-passed shatter/crack transient
            val white = rng.nextDouble(-1.0, 1.0)
            val hpNoise = white - prevNoise
            prevNoise = white * 0.65
            val crack = hpNoise * exp(-t * 55.0) * 0.58
            // 3. Bright metallic ring / blade clash (dual inharmonic partials sweeping slightly)
            val metalEnv = exp(-t * 16.5) * (1.0 - exp(-t * 1800.0))
            val clash = (
                sin(2 * PI * (1620.0 - 190.0 * t) * t) * 0.42 +
                sin(2 * PI * (2435.0 - 310.0 * t) * t) * 0.32 +
                sin(2 * PI * (3180.0 - 420.0 * t) * t) * 0.20
            ) * metalEnv
            // 4. Secondary echo snap 45ms later ("toma!")
            val echo = if (t > 0.045) {
                val et = t - 0.045
                sin(2 * PI * 980.0 * et) * exp(-et * 40.0) * 0.25
            } else 0.0
            val mixed = tanh((sub + crack + clash + echo) * 1.55)
            (mixed * 32400).toInt().coerceIn(-32767, 32767).toShort()
        }
    }

    private fun synthCheck(): ShortArray {
        val len = (sfxSampleRate * 0.26).toInt()
        return ShortArray(len) { i ->
            val t = i.toDouble() / sfxSampleRate
            val env = exp(-t * 14.0) * (1.0 - exp(-t * 600.0))
            val s = sin(2 * PI * 740.0 * t) * 0.5 +
                sin(2 * PI * 1110.0 * t) * 0.35 +
                sin(2 * PI * 1480.0 * t) * exp(-t * 25.0) * 0.2
            (s * env * 25000).toInt().coerceIn(-32767, 32767).toShort()
        }
    }

    private fun synthCastle(): ShortArray {
        val len = (sfxSampleRate * 0.22).toInt()
        val gap = (sfxSampleRate * 0.095).toInt()
        val tap = synthMove()
        return ShortArray(len) { i ->
            val a = if (i < tap.size) tap[i].toInt() else 0
            val b = if (i >= gap && i - gap < tap.size) (tap[i - gap] * 0.85f).toInt() else 0
            (a + b).coerceIn(-32767, 32767).toShort()
        }
    }

    private fun synthPromotion(): ShortArray {
        val len = (sfxSampleRate * 0.34).toInt()
        val notes = doubleArrayOf(523.25, 659.25, 783.99, 1046.5)
        return ShortArray(len) { i ->
            val t = i.toDouble() / sfxSampleRate
            var sample = 0.0
            notes.forEachIndexed { idx, freq ->
                val start = idx * 0.055
                if (t >= start) {
                    val lt = t - start
                    sample += sin(2 * PI * freq * lt) * exp(-lt * 11.0) * 0.32
                }
            }
            (sample * 25000).toInt().coerceIn(-32767, 32767).toShort()
        }
    }

    private fun synthGameOver(): ShortArray {
        val len = (sfxSampleRate * 0.55).toInt()
        val notes = doubleArrayOf(440.0, 554.37, 659.25, 880.0)
        return ShortArray(len) { i ->
            val t = i.toDouble() / sfxSampleRate
            var sample = 0.0
            notes.forEachIndexed { idx, freq ->
                val start = idx * 0.08
                if (t >= start) {
                    val lt = t - start
                    sample += sin(2 * PI * freq * lt) * exp(-lt * 6.5) * 0.28
                }
            }
            (sample * 25000).toInt().coerceIn(-32767, 32767).toShort()
        }
    }
}
