package com.example.audio

import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioTrack
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlin.math.PI
import kotlin.math.exp
import kotlin.math.sin

/**
 * Synthesized, zero-asset low-latency sound engine modeled after the original web chimes.
 * Uses a bounded concurrency semaphore and cancels stale rapid key taps so Android's
 * AudioTrack hardware pool is never exhausted on physical devices.
 */
class SoundEffectsEngine {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val trackSemaphore = Semaphore(permits = 2)
    private var lastKeyTapJob: Job? = null

    @Volatile
    var enabled: Boolean = true

    fun playKeyTap() {
        if (!enabled) return
        lastKeyTapJob?.cancel()
        lastKeyTapJob = playNotes(listOf(Note(680.0, 38, 0.22)))
    }

    fun playCorrect(combo: Int = 1) {
        if (!enabled) return
        val boost = (combo.coerceAtMost(8) - 1) * 35.0
        playNotes(
            listOf(
                Note(840.0 + boost, 80, 0.34),
                Note(1120.0 + boost, 125, 0.32)
            )
        )
    }

    fun playWrong() {
        if (!enabled) return
        playNotes(
            listOf(
                Note(230.0, 125, 0.32),
                Note(175.0, 165, 0.28)
            )
        )
    }

    fun playFinish() {
        if (!enabled) return
        playNotes(
            listOf(
                Note(659.25, 95, 0.30),
                Note(783.99, 95, 0.32),
                Note(1046.50, 200, 0.36)
            )
        )
    }

    fun release() {
        lastKeyTapJob?.cancel()
        scope.cancel()
    }

    private data class Note(val freqHz: Double, val durationMs: Int, val volume: Double)

    private fun playNotes(notes: List<Note>): Job {
        return scope.launch {
            trackSemaphore.withPermit {
                var track: AudioTrack? = null
                try {
                    val sampleRate = 22050
                    val totalSamples = notes.sumOf { (sampleRate * it.durationMs) / 1000 }
                    if (totalSamples <= 0) return@withPermit
                    val pcm = ShortArray(totalSamples)
                    var offset = 0
                    for (note in notes) {
                        val count = (sampleRate * note.durationMs) / 1000
                        for (i in 0 until count) {
                            val t = i.toDouble() / sampleRate
                            val attack = (i.toDouble() / (sampleRate * 0.008)).coerceAtMost(1.0)
                            val decay = exp(-4.5 * i.toDouble() / count.coerceAtLeast(1))
                            val env = attack * decay
                            val sample = sin(2.0 * PI * note.freqHz * t) * note.volume * env
                            pcm[offset + i] = (sample * Short.MAX_VALUE).toInt().coerceIn(
                                Short.MIN_VALUE.toInt(),
                                Short.MAX_VALUE.toInt()
                            ).toShort()
                        }
                        offset += count
                    }

                    val bufferBytes = pcm.size * 2
                    val minBuf = AudioTrack.getMinBufferSize(
                        sampleRate,
                        AudioFormat.CHANNEL_OUT_MONO,
                        AudioFormat.ENCODING_PCM_16BIT
                    ).coerceAtLeast(bufferBytes)

                    track = AudioTrack.Builder()
                        .setAudioAttributes(
                            AudioAttributes.Builder()
                                .setUsage(AudioAttributes.USAGE_GAME)
                                .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                                .build()
                        )
                        .setAudioFormat(
                            AudioFormat.Builder()
                                .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                                .setSampleRate(sampleRate)
                                .setChannelMask(AudioFormat.CHANNEL_OUT_MONO)
                                .build()
                        )
                        .setBufferSizeInBytes(maxOf(bufferBytes, minBuf))
                        .setTransferMode(AudioTrack.MODE_STATIC)
                        .build()

                    if (track.state != AudioTrack.STATE_INITIALIZED) return@withPermit
                    track.write(pcm, 0, pcm.size)
                    track.play()
                    val playMs = notes.sumOf { it.durationMs }.toLong() + 50L
                    delay(playMs)
                } catch (_: Throwable) {
                    // Sound is decorative and must never crash gameplay.
                } finally {
                    try {
                        track?.stop()
                    } catch (_: Throwable) {
                    }
                    try {
                        track?.release()
                    } catch (_: Throwable) {
                    }
                }
            }
        }
    }
}
