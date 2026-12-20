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
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlin.math.PI
import kotlin.math.exp
import kotlin.math.sin
import kotlin.random.Random

/**
 * Low-latency synthesized chess sound effects AND random atmospheric neon ambient soundscape
 * using PCM AudioTrack buffers. Zero external audio assets required.
 */
class ChessSoundManager(private val context: Context) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val sampleRate = 44100

    @Volatile
    var soundEnabled: Boolean = true

    @Volatile
    var ambientEnabled: Boolean = true

    @Volatile
    var hapticsEnabled: Boolean = true

    @Volatile
    private var inForeground: Boolean = false

    private var ambientJob: Job? = null

    private val moveBuffer: ShortArray by lazy { synthMove() }
    private val captureBuffer: ShortArray by lazy { synthCapture() }
    private val checkBuffer: ShortArray by lazy { synthCheck() }
    private val castleBuffer: ShortArray by lazy { synthCastle() }
    private val promoBuffer: ShortArray by lazy { synthPromotion() }
    private val gameOverBuffer: ShortArray by lazy { synthGameOver() }

    // Warm C-minor / Dorian neon pentatonic frequencies for random ambient atmosphere
    private val ambientChimeNotes = doubleArrayOf(
        196.00, // G3
        233.08, // Bb3
        261.63, // C4
        293.66, // D4
        311.13, // Eb4
        392.00, // G4
        466.16, // Bb4
        523.25, // C5
        587.33  // D5
    )

    private val ambientPadChords = arrayOf(
        doubleArrayOf(65.41, 98.00, 155.56),  // C2 + G2 + Eb3
        doubleArrayOf(58.27, 87.31, 130.81),  // Bb1 + F2 + C3
        doubleArrayOf(73.42, 110.00, 146.83), // D2 + A2 + D3
        doubleArrayOf(51.91, 77.78, 130.81)   // Ab1 + Eb2 + C3
    )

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

    private fun startAmbientLoop() {
        ambientJob?.cancel()
        ambientJob = scope.launch {
            var nextPadAt = System.currentTimeMillis() + 600L
            while (isActive && inForeground && ambientEnabled) {
                val now = System.currentTimeMillis()
                if (now >= nextPadAt) {
                    val chord = ambientPadChords[Random.nextInt(ambientPadChords.size)]
                    val padPcm = synthAmbientPad(chord, durationSec = 5.2 + Random.nextDouble(0.0, 2.5))
                    playAmbientBuffer(padPcm, volume = 0.24f)
                    nextPadAt = now + Random.nextLong(9_000L, 16_000L)
                } else {
                    val freq = ambientChimeNotes[Random.nextInt(ambientChimeNotes.size)]
                    val detune = 1.0 + Random.nextDouble(-0.004, 0.004)
                    val chimePcm = synthAmbientChime(
                        baseFreq = freq * detune,
                        durationSec = 2.6 + Random.nextDouble(0.0, 1.8)
                    )
                    playAmbientBuffer(chimePcm, volume = (0.14f + Random.nextFloat() * 0.10f))
                }
                val waitMs = Random.nextLong(3_200L, 7_600L)
                delay(waitMs)
            }
        }
    }

    fun release() {
        ambientJob?.cancel()
        scope.cancel()
    }

    fun playMove() {
        playBuffer(moveBuffer, 0.85f)
        vibrate(14L, 50)
    }

    fun playCapture() {
        playBuffer(captureBuffer, 1.0f)
        vibrate(28L, 110)
    }

    fun playCheck() {
        playBuffer(checkBuffer, 0.95f)
        vibrate(45L, 140)
    }

    fun playCastle() {
        playBuffer(castleBuffer, 0.9f)
        vibrate(22L, 70)
    }

    fun playPromotion() {
        playBuffer(promoBuffer, 0.9f)
        vibrate(35L, 100)
    }

    fun playGameOver() {
        playBuffer(gameOverBuffer, 0.95f)
        vibrate(80L, 160)
    }

    private fun playBuffer(pcm: ShortArray, volume: Float) {
        if (!soundEnabled) return
        scope.launch {
            playStaticTrack(pcm, volume, AudioAttributes.CONTENT_TYPE_SONIFICATION)
        }
    }

    private suspend fun playAmbientBuffer(pcm: ShortArray, volume: Float) {
        if (!inForeground || !ambientEnabled) return
        playStaticTrack(pcm, volume, AudioAttributes.CONTENT_TYPE_MUSIC)
    }

    private suspend fun playStaticTrack(pcm: ShortArray, volume: Float, contentType: Int) {
        var track: AudioTrack? = null
        try {
            val byteCount = pcm.size * 2
            track = AudioTrack.Builder()
                .setAudioAttributes(
                    AudioAttributes.Builder()
                        .setUsage(AudioAttributes.USAGE_GAME)
                        .setContentType(contentType)
                        .build()
                )
                .setAudioFormat(
                    AudioFormat.Builder()
                        .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                        .setSampleRate(sampleRate)
                        .setChannelMask(AudioFormat.CHANNEL_OUT_MONO)
                        .build()
                )
                .setBufferSizeInBytes(byteCount)
                .setTransferMode(AudioTrack.MODE_STATIC)
                .build()

            track.setVolume(volume)
            track.write(pcm, 0, pcm.size)
            track.play()
            val durationMs = (pcm.size * 1000L) / sampleRate + 80L
            delay(durationMs)
        } catch (_: Exception) {
            // Ignore audio hardware failures on emulators without audio sinks
        } finally {
            try {
                track?.stop()
                track?.release()
            } catch (_: Exception) { }
        }
    }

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

    private fun synthAmbientChime(baseFreq: Double, durationSec: Double): ShortArray {
        val len = (sampleRate * durationSec).toInt()
        val hasSoftSparkle = Random.nextBoolean()
        return ShortArray(len) { i ->
            val t = i.toDouble() / sampleRate
            // Smooth gentle attack and long airy decay
            val attack = (1.0 - exp(-t * 3.8))
            val decay = exp(-t * (1.35 / (durationSec / 3.0)))
            val env = attack * decay
            var s = sin(2 * PI * baseFreq * t) * 0.65 +
                sin(2 * PI * (baseFreq * 2.0) * t) * 0.16 * exp(-t * 2.2)
            if (hasSoftSparkle) {
                s += sin(2 * PI * (baseFreq * 1.498) * t) * 0.19 * exp(-t * 1.4)
            }
            (s * env * 14000).toInt().coerceIn(-32767, 32767).toShort()
        }
    }

    private fun synthAmbientPad(freqs: DoubleArray, durationSec: Double): ShortArray {
        val len = (sampleRate * durationSec).toInt()
        val invDur = 1.0 / durationSec
        return ShortArray(len) { i ->
            val t = i.toDouble() / sampleRate
            val progress = t * invDur
            // Raised sine bell swell envelope so pad breathes in and out smoothly
            val env = sin(PI * progress).let { it * it }
            val lfo = 0.85 + 0.15 * sin(2 * PI * 0.25 * t)
            var sum = 0.0
            for (f in freqs) {
                sum += sin(2 * PI * f * t) + 0.22 * sin(2 * PI * (f * 2.002) * t)
            }
            val norm = sum / (freqs.size * 1.25)
            (norm * env * lfo * 11000).toInt().coerceIn(-32767, 32767).toShort()
        }
    }

    private fun synthMove(): ShortArray {
        val len = (sampleRate * 0.085).toInt()
        return ShortArray(len) { i ->
            val t = i.toDouble() / sampleRate
            val env = exp(-t * 58.0) * (1.0 - exp(-t * 800.0))
            val tone = sin(2 * PI * (310.0 - 180.0 * t * 8.0) * t) * 0.72 +
                sin(2 * PI * 920.0 * t) * exp(-t * 140.0) * 0.28
            (tone * env * 24000).toInt().coerceIn(-32767, 32767).toShort()
        }
    }

    private fun synthCapture(): ShortArray {
        val len = (sampleRate * 0.13).toInt()
        return ShortArray(len) { i ->
            val t = i.toDouble() / sampleRate
            val env = exp(-t * 36.0) * (1.0 - exp(-t * 1100.0))
            val thud = sin(2 * PI * (190.0 * exp(-t * 12.0)) * t) * 0.7
            val snap = sin(2 * PI * 680.0 * t) * exp(-t * 95.0) * 0.35
            val click = sin(2 * PI * 1450.0 * t) * exp(-t * 190.0) * 0.2
            ((thud + snap + click) * env * 28000).toInt().coerceIn(-32767, 32767).toShort()
        }
    }

    private fun synthCheck(): ShortArray {
        val len = (sampleRate * 0.26).toInt()
        return ShortArray(len) { i ->
            val t = i.toDouble() / sampleRate
            val env = exp(-t * 14.0) * (1.0 - exp(-t * 600.0))
            val s = sin(2 * PI * 740.0 * t) * 0.5 +
                sin(2 * PI * 1110.0 * t) * 0.35 +
                sin(2 * PI * 1480.0 * t) * exp(-t * 25.0) * 0.2
            (s * env * 22000).toInt().coerceIn(-32767, 32767).toShort()
        }
    }

    private fun synthCastle(): ShortArray {
        val len = (sampleRate * 0.22).toInt()
        val gap = (sampleRate * 0.095).toInt()
        val tap = synthMove()
        return ShortArray(len) { i ->
            val a = if (i < tap.size) tap[i].toInt() else 0
            val b = if (i >= gap && i - gap < tap.size) (tap[i - gap] * 0.85f).toInt() else 0
            (a + b).coerceIn(-32767, 32767).toShort()
        }
    }

    private fun synthPromotion(): ShortArray {
        val len = (sampleRate * 0.34).toInt()
        val notes = doubleArrayOf(523.25, 659.25, 783.99, 1046.5)
        return ShortArray(len) { i ->
            val t = i.toDouble() / sampleRate
            var sample = 0.0
            notes.forEachIndexed { idx, freq ->
                val start = idx * 0.055
                if (t >= start) {
                    val lt = t - start
                    sample += sin(2 * PI * freq * lt) * exp(-lt * 11.0) * 0.32
                }
            }
            (sample * 22000).toInt().coerceIn(-32767, 32767).toShort()
        }
    }

    private fun synthGameOver(): ShortArray {
        val len = (sampleRate * 0.55).toInt()
        val notes = doubleArrayOf(440.0, 554.37, 659.25, 880.0)
        return ShortArray(len) { i ->
            val t = i.toDouble() / sampleRate
            var sample = 0.0
            notes.forEachIndexed { idx, freq ->
                val start = idx * 0.08
                if (t >= start) {
                    val lt = t - start
                    sample += sin(2 * PI * freq * lt) * exp(-lt * 6.5) * 0.28
                }
            }
            (sample * 22000).toInt().coerceIn(-32767, 32767).toShort()
        }
    }
}
