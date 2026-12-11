package com.forgetless.ai.domain.focus

import android.content.Context
import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioManager
import android.media.AudioTrack
import android.media.ToneGenerator
import android.os.Build
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import java.util.concurrent.atomic.AtomicBoolean
import kotlin.math.PI
import kotlin.math.sin
import kotlin.random.Random

enum class WhiteNoisePreset(val label: String) {
    OFF("Off"),
    RAIN("Soft Rain"),
    FOREST("Forest Wind"),
    CAFE("Warm Cafe"),
    WHITE_NOISE("White Noise"),
    TICK("Clock Tick")
}

/**
 * Lightweight, zero-asset procedural sound engine for Focus To-Do style white noise,
 * gentle mechanical clock ticking, and Pomodoro completion chimes.
 */
class AmbientSoundEngine {

    private val running = AtomicBoolean(false)
    private var audioThread: Thread? = null
    @Volatile
    private var currentPreset: WhiteNoisePreset = WhiteNoisePreset.OFF
    @Volatile
    private var volume: Float = 0.45f

    fun updateVolume(newVolume: Float) {
        volume = newVolume.coerceIn(0.05f, 1.0f)
    }

    fun start(preset: WhiteNoisePreset) {
        currentPreset = preset
        if (preset == WhiteNoisePreset.OFF) {
            stop()
            return
        }
        if (running.get()) {
            // Recreate stream cleanly for the new sound texture
            stop()
            currentPreset = preset
        }

        running.set(true)
        audioThread = Thread {
            val sampleRate = 22050
            val minBuf = AudioTrack.getMinBufferSize(
                sampleRate,
                AudioFormat.CHANNEL_OUT_MONO,
                AudioFormat.ENCODING_PCM_16BIT
            ).coerceAtLeast(2048)

            val track = runCatching {
                AudioTrack.Builder()
                    .setAudioAttributes(
                        AudioAttributes.Builder()
                            .setUsage(AudioAttributes.USAGE_MEDIA)
                            .setContentType(AudioAttributes.CONTENT_TYPE_MUSIC)
                            .build()
                    )
                    .setAudioFormat(
                        AudioFormat.Builder()
                            .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                            .setSampleRate(sampleRate)
                            .setChannelMask(AudioFormat.CHANNEL_OUT_MONO)
                            .build()
                    )
                    .setBufferSizeInBytes(minBuf)
                    .setTransferMode(AudioTrack.MODE_STREAM)
                    .build()
            }.getOrNull() ?: return@Thread

            val buffer = ShortArray(1024)
            var lp1 = 0f
            var lp2 = 0f
            var sampleCounter = 0L
            var phase = 0.0

            try {
                track.play()
                while (running.get() && !Thread.currentThread().isInterrupted) {
                    val activePreset = currentPreset
                    val gain = volume
                    for (i in buffer.indices) {
                        val rawWhite = (Random.nextFloat() * 2f - 1f)
                        val sample = when (activePreset) {
                            WhiteNoisePreset.OFF -> 0f
                            WhiteNoisePreset.WHITE_NOISE -> {
                                lp1 = lp1 * 0.65f + rawWhite * 0.35f
                                lp1 * 0.30f
                            }
                            WhiteNoisePreset.RAIN -> {
                                lp1 = lp1 * 0.84f + rawWhite * 0.16f
                                val drop = if (Random.nextInt(900) == 0) (Random.nextFloat() * 0.25f) else 0f
                                (lp1 * 0.45f) + drop
                            }
                            WhiteNoisePreset.FOREST -> {
                                phase += (2.0 * PI * 0.18) / sampleRate
                                val swell = ((sin(phase) + 1.0) * 0.5).toFloat()
                                lp1 = lp1 * 0.93f + rawWhite * 0.07f
                                lp2 = lp2 * 0.96f + lp1 * 0.04f
                                lp2 * (0.25f + 0.55f * swell)
                            }
                            WhiteNoisePreset.CAFE -> {
                                phase += (2.0 * PI * 0.42) / sampleRate
                                val murmur = ((sin(phase) + 1.0) * 0.5).toFloat()
                                lp1 = lp1 * 0.88f + rawWhite * 0.12f
                                lp1 * (0.28f + 0.22f * murmur)
                            }
                            WhiteNoisePreset.TICK -> {
                                val posInSec = (sampleCounter % sampleRate).toInt()
                                val tickWindow = posInSec < 220
                                val isOddSec = ((sampleCounter / sampleRate) % 2L) == 1L
                                if (tickWindow) {
                                    val decay = 1f - (posInSec / 220f)
                                    val freq = if (isOddSec) 1350.0 else 1650.0
                                    val osc = sin(2.0 * PI * freq * posInSec / sampleRate).toFloat()
                                    osc * decay * 0.55f
                                } else {
                                    0f
                                }
                            }
                        }
                        sampleCounter++
                        val scaled = (sample * gain * Short.MAX_VALUE).toInt()
                            .coerceIn(Short.MIN_VALUE.toInt(), Short.MAX_VALUE.toInt())
                        buffer[i] = scaled.toShort()
                    }
                    track.write(buffer, 0, buffer.size)
                }
            } catch (_: Throwable) {
            } finally {
                runCatching {
                    track.pause()
                    track.flush()
                    track.release()
                }
            }
        }.apply {
            isDaemon = true
            name = "ForgetLessAmbientSound"
            start()
        }
    }

    fun stop() {
        running.set(false)
        audioThread?.interrupt()
        audioThread = null
    }

    fun playCompletionChime(context: Context, isBreakDone: Boolean = false) {
        runCatching {
            val tone = if (isBreakDone) ToneGenerator.TONE_PROP_BEEP else ToneGenerator.TONE_PROP_BEEP2
            val tg = ToneGenerator(AudioManager.STREAM_NOTIFICATION, 80)
            tg.startTone(tone, 420)
            Thread {
                try {
                    Thread.sleep(500)
                } catch (_: InterruptedException) {
                } finally {
                    runCatching { tg.release() }
                }
            }.apply { isDaemon = true; start() }
        }
        runCatching {
            val vibrator = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                context.getSystemService(VibratorManager::class.java)?.defaultVibrator
            } else {
                @Suppress("DEPRECATION")
                context.getSystemService(Context.VIBRATOR_SERVICE) as? Vibrator
            }
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                vibrator?.vibrate(VibrationEffect.createOneShot(220L, VibrationEffect.DEFAULT_AMPLITUDE))
            } else {
                @Suppress("DEPRECATION")
                vibrator?.vibrate(220L)
            }
        }
    }
}
