package com.example.audio

import android.annotation.SuppressLint
import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioRecord
import android.media.AudioTrack
import android.media.MediaRecorder
import android.util.Base64
import android.util.Log
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream
import kotlin.math.sqrt

data class RecordedVoicePacket(
    val durationMs: Long,
    val audioBase64: String,
)

/**
 * Real Push-to-Talk voice radio engine using Android AudioRecord / AudioTrack
 * with compact 8kHz G.711 mu-law compression (~8 KB/sec) suitable for real-time
 * Firestore room packet delivery without third-party voice servers.
 */
class VoiceRadioManager {
    private val sampleRate = 8000
    private val maxDurationMs = 5500L

    private var audioRecord: AudioRecord? = null
    private var recording = false
    private var outputStream: ByteArrayOutputStream? = null
    private var recordStartTimeMs = 0L

    private val _isTransmitting = MutableStateFlow(false)
    val isTransmitting: StateFlow<Boolean> = _isTransmitting.asStateFlow()

    private val _micLevel = MutableStateFlow(0f)
    val micLevel: StateFlow<Float> = _micLevel.asStateFlow()

    private val _activeSpeakerName = MutableStateFlow<String?>(null)
    val activeSpeakerName: StateFlow<String?> = _activeSpeakerName.asStateFlow()

    private val _isDeafened = MutableStateFlow(false)
    val isDeafened: StateFlow<Boolean> = _isDeafened.asStateFlow()

    private val playedClipIds = LinkedHashSet<String>()

    fun toggleDeafen() {
        _isDeafened.value = !_isDeafened.value
    }

    @SuppressLint("MissingPermission")
    suspend fun startRecordingAndCapture(): RecordedVoicePacket? = withContext(Dispatchers.IO) {
        if (recording) return@withContext null
        val minBuf = AudioRecord.getMinBufferSize(
            sampleRate,
            AudioFormat.CHANNEL_IN_MONO,
            AudioFormat.ENCODING_PCM_16BIT,
        ).coerceAtLeast(2048)

        val rec = try {
            AudioRecord(
                MediaRecorder.AudioSource.VOICE_COMMUNICATION,
                sampleRate,
                AudioFormat.CHANNEL_IN_MONO,
                AudioFormat.ENCODING_PCM_16BIT,
                minBuf * 2,
            )
        } catch (e: Exception) {
            Log.w("VoiceRadio", "Failed to initialize AudioRecord: ${e.message}")
            return@withContext null
        }

        if (rec.state != AudioRecord.STATE_INITIALIZED) {
            rec.release()
            return@withContext null
        }

        audioRecord = rec
        val stream = ByteArrayOutputStream()
        outputStream = stream
        recording = true
        recordStartTimeMs = System.currentTimeMillis()
        _isTransmitting.value = true

        val pcmBuffer = ShortArray(640)
        try {
            rec.startRecording()
            while (recording && (System.currentTimeMillis() - recordStartTimeMs) < maxDurationMs) {
                val read = rec.read(pcmBuffer, 0, pcmBuffer.size)
                if (read > 0) {
                    var sumSq = 0.0
                    for (i in 0 until read) {
                        val s = pcmBuffer[i].toInt()
                        sumSq += (s * s).toDouble()
                        stream.write(linearToMuLaw(pcmBuffer[i]).toInt() and 0xFF)
                    }
                    val rms = sqrt(sumSq / read) / 12000.0
                    _micLevel.value = rms.toFloat().coerceIn(0f, 1f)
                }
            }
        } catch (e: Exception) {
            Log.w("VoiceRadio", "Recording error: ${e.message}")
        } finally {
            recording = false
            _isTransmitting.value = false
            _micLevel.value = 0f
            try {
                rec.stop()
            } catch (_: Exception) {
            }
            rec.release()
            audioRecord = null
        }

        val duration = (System.currentTimeMillis() - recordStartTimeMs).coerceAtLeast(0L)
        val rawMuLaw = stream.toByteArray()
        outputStream = null
        if (duration < 250L || rawMuLaw.size < 2000) return@withContext null
        val b64 = Base64.encodeToString(rawMuLaw, Base64.NO_WRAP)
        if (b64.length > 98000) return@withContext null
        RecordedVoicePacket(durationMs = duration, audioBase64 = b64)
    }

    fun stopRecording() {
        recording = false
    }

    suspend fun playClipOnce(clipId: String, senderName: String, base64Audio: String) =
        withContext(Dispatchers.IO) {
            if (_isDeafened.value) return@withContext
            if (!playedClipIds.add(clipId)) return@withContext
            if (playedClipIds.size > 60) {
                playedClipIds.iterator().let { it.next(); it.remove() }
            }
            val muLawBytes = try {
                Base64.decode(base64Audio, Base64.NO_WRAP)
            } catch (_: Exception) {
                return@withContext
            }
            if (muLawBytes.isEmpty()) return@withContext
            val pcm = ShortArray(muLawBytes.size) { i -> muLawToLinear(muLawBytes[i]) }
            val minBuf = AudioTrack.getMinBufferSize(
                sampleRate,
                AudioFormat.CHANNEL_OUT_MONO,
                AudioFormat.ENCODING_PCM_16BIT,
            ).coerceAtLeast(2048)

            val track = try {
                AudioTrack.Builder()
                    .setAudioAttributes(
                        AudioAttributes.Builder()
                            .setUsage(AudioAttributes.USAGE_VOICE_COMMUNICATION)
                            .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
                            .build()
                    )
                    .setAudioFormat(
                        AudioFormat.Builder()
                            .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                            .setSampleRate(sampleRate)
                            .setChannelMask(AudioFormat.CHANNEL_OUT_MONO)
                            .build()
                    )
                    .setTransferMode(AudioTrack.MODE_STATIC)
                    .setBufferSizeInBytes(maxOf(minBuf, pcm.size * 2))
                    .build()
            } catch (e: Exception) {
                Log.w("VoiceRadio", "Failed to create AudioTrack: ${e.message}")
                return@withContext
            }

            try {
                _activeSpeakerName.value = senderName
                track.write(pcm, 0, pcm.size)
                track.play()
                val playMs = (pcm.size * 1000L / sampleRate) + 120L
                kotlinx.coroutines.delay(playMs)
            } catch (_: Exception) {
            } finally {
                _activeSpeakerName.value = null
                try {
                    track.stop()
                } catch (_: Exception) {
                }
                track.release()
            }
        }

    // Standard ITU-T G.711 mu-law compression (16-bit PCM -> 8-bit)
    private fun linearToMuLaw(sample: Short): Byte {
        val bias = 0x84
        val clip = 32635
        var pcm = sample.toInt()
        val sign = (pcm shr 8) and 0x80
        if (sign != 0) pcm = -pcm
        if (pcm > clip) pcm = clip
        pcm += bias
        var exponent = 7
        var expMask = 0x4000
        while ((pcm and expMask) == 0 && exponent > 0) {
            exponent--
            expMask = expMask shr 1
        }
        val mantissa = (pcm shr (exponent + 3)) and 0x0F
        return (sign or (exponent shl 4) or mantissa).inv().toByte()
    }

    private fun muLawToLinear(muLawByte: Byte): Short {
        val mu = muLawByte.toInt().inv() and 0xFF
        val sign = mu and 0x80
        val exponent = (mu shr 4) and 0x07
        val mantissa = mu and 0x0F
        var sample = ((mantissa shl 3) + 0x84) shl exponent
        sample -= 0x84
        return (if (sign != 0) -sample else sample).toShort()
    }
}
