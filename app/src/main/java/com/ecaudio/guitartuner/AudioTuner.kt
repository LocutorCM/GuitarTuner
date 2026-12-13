package com.ecaudio.guitartuner

import android.media.AudioFormat
import android.media.AudioRecord
import android.media.MediaRecorder
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.coroutines.isActive
import kotlinx.coroutines.currentCoroutineContext

class AudioTuner(
    private val onPitch: (PitchResult?) -> Unit,
    private val onError: (String) -> Unit
) {
    @Volatile private var running = false
    private val engine = TunerEngine()
    private val smoother = PitchSmoother()

    suspend fun start() = withContext(Dispatchers.IO) {
        if (running) return@withContext
        val requestedRate = 48000
        val minBuffer = AudioRecord.getMinBufferSize(
            requestedRate,
            AudioFormat.CHANNEL_IN_MONO,
            AudioFormat.ENCODING_PCM_16BIT
        )
        if (minBuffer <= 0) {
            withContext(Dispatchers.Main) { onError("El micrófono no está disponible") }
            return@withContext
        }

        val size = maxOf(minBuffer * 2, 16384)
        var recorder: AudioRecord? = null
        for (source in listOf(MediaRecorder.AudioSource.UNPROCESSED, MediaRecorder.AudioSource.MIC)) {
            val candidate = try {
                AudioRecord(
                    source,
                    requestedRate,
                    AudioFormat.CHANNEL_IN_MONO,
                    AudioFormat.ENCODING_PCM_16BIT,
                    size
                )
            } catch (_: Throwable) {
                null
            }
            if (candidate?.state == AudioRecord.STATE_INITIALIZED) {
                recorder = candidate
                break
            } else {
                candidate?.release()
            }
        }

        val audio = recorder
        if (audio == null) {
            withContext(Dispatchers.Main) { onError("Android no permitió iniciar el micrófono") }
            return@withContext
        }

        running = true
        val samples = ShortArray(8192)
        try {
            audio.startRecording()
            val actualSampleRate = audio.sampleRate.takeIf { it >= 8000 } ?: requestedRate
            while (running && currentCoroutineContext().isActive) {
                val count = audio.read(samples, 0, samples.size, AudioRecord.READ_BLOCKING)
                if (count > 0) {
                    val frame = if (count == samples.size) samples.copyOf() else samples.copyOf(count)
                    val detected = engine.detect(frame, actualSampleRate)
                    val result = detected?.copy(hz = smoother.push(detected.hz))
                    withContext(Dispatchers.Main) {
                        if (running) onPitch(result)
                    }
                }
            }
        } catch (t: Throwable) {
            withContext(Dispatchers.Main) {
                onError(t.message ?: "Error de captura de audio")
            }
        } finally {
            running = false
            try { audio.stop() } catch (_: Throwable) {}
            audio.release()
            smoother.reset()
        }
    }

    fun stop() {
        running = false
    }
}
