package com.example.audio

import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioTrack
import kotlin.concurrent.thread
import kotlin.math.PI
import kotlin.math.sin
import kotlin.random.Random

/**
 * Lightweight procedural racing soundscape:
 * - Dynamic downhill wind rush scaled by speed
 * - Cheering crowd roar & airhorns fading in when racing near spectator zones
 * - Subtle high-speed freehub buzz when coasting fast
 */
class RaceAudioEngine {
    @Volatile private var running = false
    @Volatile private var speedNorm = 0f
    @Volatile private var crowdIntensity = 0f
    @Volatile private var airborne = false
    @Volatile private var onStairs = false
    @Volatile private var driftIntensity = 0f
    @Volatile var muted = false

    private var audioThread: Thread? = null

    fun start() {
        if (running) return
        running = true
        audioThread = thread(start = true, isDaemon = true, name = "RaceAudioEngine") {
            val sampleRate = 16000
            val chunkSize = 800 // 50ms chunks
            val minBuf = AudioTrack.getMinBufferSize(
                sampleRate,
                AudioFormat.CHANNEL_OUT_MONO,
                AudioFormat.ENCODING_PCM_16BIT,
            ).coerceAtLeast(chunkSize * 4)

            val track = try {
                AudioTrack.Builder()
                    .setAudioAttributes(
                        AudioAttributes.Builder()
                            .setUsage(AudioAttributes.USAGE_GAME)
                            .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                            .build()
                    )
                    .setAudioFormat(
                        AudioFormat.Builder()
                            .setSampleRate(sampleRate)
                            .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                            .setChannelMask(AudioFormat.CHANNEL_OUT_MONO)
                            .build()
                    )
                    .setTransferMode(AudioTrack.MODE_STREAM)
                    .setBufferSizeInBytes(minBuf)
                    .build()
            } catch (_: Exception) {
                running = false
                return@thread
            }

            val buf = ShortArray(chunkSize)
            val rng = Random(42)
            var windLp = 0f
            var crowdLp = 0f
            var hubPhase = 0f
            var crowdWavePhase = 0f
            var stairPhase = 0f
            var stairHitEnv = 0f
            var stairBodyPhase = 0f

            try {
                track.play()
                while (running) {
                    val spd = speedNorm
                    val crowd = crowdIntensity
                    val inAir = airborne
                    val stairs = onStairs
                    val drift = driftIntensity
                    val isMuted = muted
                    // Step impacts per second at current speed (~0.667m physical step pitch)
                    val speedMps = spd * (105f / 3.6f)
                    val stepHz = (speedMps / 0.667f).coerceIn(3f, 34f)
                    val stairPhaseInc = stepHz / sampleRate.toFloat()

                    for (i in 0 until chunkSize) {
                        if (isMuted) {
                            buf[i] = 0
                            continue
                        }
                        val white = rng.nextFloat() * 2f - 1f
                        // Filtered pink-ish wind noise
                        windLp += (white - windLp) * (0.04f + spd * 0.16f)
                        val windSample = windLp * (0.04f + spd * spd * 0.24f)

                        // Warm cheering crowd murmur modulated slowly like stadium swells
                        crowdWavePhase += 0.00018f
                        val swell = 0.65f + 0.35f * sin(crowdWavePhase * 2f * PI.toFloat())
                        crowdLp += (white - crowdLp) * 0.12f
                        val cheerSample = (crowdLp - windLp * 0.45f) * crowd * swell * 0.30f

                        // Subtle downhill freehub buzz when moving fast on ground
                        val hubSample = if (!inAir && spd > 0.25f) {
                            hubPhase += 0.04f + spd * 0.06f
                            if (hubPhase > 1f) hubPhase -= 1f
                            val click = if (hubPhase < 0.08f) 1f else 0f
                            click * 0.045f * spd
                        } else 0f

                        // Rhythmic rubber tire thump-slap over concrete staircase edges
                        var stairSample = 0f
                        if (!inAir && stairs && spd > 0.06f) {
                            stairPhase += stairPhaseInc
                            if (stairPhase >= 1f) {
                                stairPhase -= 1f
                                stairHitEnv = (0.55f + spd * 0.45f).coerceAtMost(1f)
                                stairBodyPhase = 0f
                            }
                        }
                        if (stairHitEnv > 0.002f) {
                            stairBodyPhase += (105f + stairHitEnv * 40f) * 2f * PI.toFloat() / sampleRate.toFloat()
                            val thud = sin(stairBodyPhase) * 0.72f
                            val rubberSlap = white * stairHitEnv * 0.28f
                            stairSample = (thud + rubberSlap) * stairHitEnv * 0.34f
                            stairHitEnv *= 0.9965f
                        }

                        // Realistic tire-scrub / gravel drift hiss when carving hard or skidding rear brake
                        val driftSample = if (!inAir && drift > 0.08f && spd > 0.1f) {
                            (white - windLp * 0.7f) * drift * (0.14f + spd * 0.14f)
                        } else 0f

                        val mixed = ((windSample + cheerSample + hubSample + stairSample + driftSample) * 14000f)
                            .toInt()
                            .coerceIn(-32000, 32000)
                        buf[i] = mixed.toShort()
                    }
                    track.write(buf, 0, chunkSize)
                }
            } catch (_: Exception) {
            } finally {
                try {
                    track.stop()
                } catch (_: Exception) {
                }
                track.release()
            }
        }
    }

    fun updateTelemetry(
        speedKmh: Int,
        nearCrowd: Float,
        isAirborne: Boolean,
        isOnStairs: Boolean = false,
        driftAmount: Float = 0f,
    ) {
        speedNorm = (speedKmh / 105f).coerceIn(0f, 1.2f)
        crowdIntensity = nearCrowd.coerceIn(0f, 1f)
        airborne = isAirborne
        onStairs = isOnStairs
        driftIntensity = driftAmount.coerceIn(0f, 1f)
    }

    fun stop() {
        running = false
        audioThread = null
    }
}
