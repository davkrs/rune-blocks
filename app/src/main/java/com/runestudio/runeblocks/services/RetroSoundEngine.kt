package com.runestudio.runeblocks.services

import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioTrack
import java.util.concurrent.Executors
import kotlin.math.min

/**
 * Лёгкий процедурный 8-bit синтезатор (работает без внешних аудиофайлов).
 */
class RetroSoundEngine {
    var enabled: Boolean = true
    private val executor = Executors.newSingleThreadExecutor()
    private val sampleRate = 22050

    fun playPickup() = playTone(520f, 700f, 0.05f, 0.16f)
    fun playPlace() = playTone(240f, 165f, 0.06f, 0.20f)
    fun playClick() = playTone(660f, 660f, 0.03f, 0.14f)

    fun playClear(comboStreak: Int) {
        val mult = min(1.5f, 1f + (comboStreak - 1).coerceAtLeast(0) * 0.1f)
        playArpeggio(floatArrayOf(440f * mult, 554f * mult, 659f * mult, 880f * mult), 0.05f, 0.20f)
    }

    fun playGameOver() {
        playArpeggio(floatArrayOf(392f, 349f, 311f, 233f), 0.10f, 0.22f)
    }

    private fun playTone(startFreq: Float, endFreq: Float, durationSec: Float, volume: Float) {
        if (!enabled) return
        executor.execute {
            val count = (sampleRate * durationSec).toInt().coerceAtLeast(1)
            val pcm = ShortArray(count)
            var phase = 0f
            for (i in 0 until count) {
                val t = i.toFloat() / count
                val freq = startFreq + (endFreq - startFreq) * t
                phase += freq / sampleRate
                val wave = if ((phase % 1f) < 0.5f) 1f else -1f
                val env = 1f - t
                pcm[i] = (wave * env * volume * Short.MAX_VALUE).toInt().toShort()
            }
            writeAudio(pcm)
        }
    }

    private fun playArpeggio(freqs: FloatArray, stepSec: Float, volume: Float) {
        if (!enabled) return
        executor.execute {
            val stepSamples = (sampleRate * stepSec).toInt().coerceAtLeast(1)
            val pcm = ShortArray(stepSamples * freqs.size)
            for (n in freqs.indices) {
                val freq = freqs[n]
                var phase = 0f
                for (i in 0 until stepSamples) {
                    val t = i.toFloat() / stepSamples
                    phase += freq / sampleRate
                    val wave = if ((phase % 1f) < 0.5f) 1f else -1f
                    val env = 1f - t * 0.6f
                    pcm[n * stepSamples + i] = (wave * env * volume * Short.MAX_VALUE).toInt().toShort()
                }
            }
            writeAudio(pcm)
        }
    }

    private fun writeAudio(pcm: ShortArray) {
        try {
            val byteLen = pcm.size * 2
            val track = AudioTrack.Builder()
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
                .setBufferSizeInBytes(byteLen)
                .setTransferMode(AudioTrack.MODE_STATIC)
                .build()

            track.write(pcm, 0, pcm.size)
            track.play()
            Thread.sleep((pcm.size * 1000L / sampleRate) + 25L)
            track.stop()
            track.release()
        } catch (_: Exception) {
        }
    }

    fun shutdown() {
        executor.shutdownNow()
    }
}
