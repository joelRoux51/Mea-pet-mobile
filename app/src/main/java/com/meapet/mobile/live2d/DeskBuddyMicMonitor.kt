package com.meapet.mobile.live2d

import android.annotation.SuppressLint
import android.media.AudioFormat
import android.media.AudioRecord
import android.media.MediaRecorder
import android.util.Log
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlin.math.sqrt

/**
 * Lightweight ambient microphone monitor for Desk Buddy OLED mode.
 *
 * Samples mono 16kHz PCM audio via [AudioRecord] only when the user explicitly
 * enables the Mic chip (and grants `RECORD_AUDIO`), feeding smoothed RMS
 * amplitude (0f..1f) into the OLED equalizer bars and firing [onSoundWake]
 * on voice/clap spikes with a cooldown window.
 */
class DeskBuddyMicMonitor {

    companion object {
        private const val TAG = "DeskBuddyMicMonitor"
        private const val SAMPLE_RATE_HZ = 16_000
        private const val WAKE_RMS_THRESHOLD = 0.24f
        private const val WAKE_COOLDOWN_MS = 8_500L
    }

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private var monitorJob: Job? = null

    @Volatile
    var isRunning: Boolean = false
        private set

    @SuppressLint("MissingPermission")
    fun start(
        onLevel: (Float) -> Unit,
        onSoundWake: () -> Unit,
        onBeat: (Float) -> Unit = {},
        onLoudNoise: () -> Unit = {}
    ) {
        if (isRunning) return
        val minBuf = AudioRecord.getMinBufferSize(
            SAMPLE_RATE_HZ,
            AudioFormat.CHANNEL_IN_MONO,
            AudioFormat.ENCODING_PCM_16BIT
        )
        if (minBuf <= 0) {
            Log.w(TAG, "Unsupported AudioRecord buffer size: $minBuf")
            onLevel(0f)
            onBeat(0f)
            return
        }
        val bufferSize = maxOf(minBuf, SAMPLE_RATE_HZ / 4)
        val recorder = try {
            AudioRecord(
                MediaRecorder.AudioSource.MIC,
                SAMPLE_RATE_HZ,
                AudioFormat.CHANNEL_IN_MONO,
                AudioFormat.ENCODING_PCM_16BIT,
                bufferSize
            )
        } catch (e: SecurityException) {
            Log.w(TAG, "RECORD_AUDIO permission missing", e)
            onLevel(0f)
            onBeat(0f)
            return
        } catch (e: Exception) {
            Log.w(TAG, "Failed to initialize AudioRecord", e)
            onLevel(0f)
            onBeat(0f)
            return
        }

        if (recorder.state != AudioRecord.STATE_INITIALIZED) {
            try {
                recorder.release()
            } catch (_: Exception) {
            }
            onLevel(0f)
            onBeat(0f)
            return
        }

        isRunning = true
        monitorJob = scope.launch {
            val buffer = ShortArray(1024)
            var smoothed = 0f
            var avgEnergy = 0f
            var beatEnv = 0f
            var lastWakeAt = 0L
            var lastLoudAt = 0L
            try {
                recorder.startRecording()
                while (isActive) {
                    val read = recorder.read(buffer, 0, buffer.size)
                    if (read > 0) {
                        var sumSq = 0.0
                        for (i in 0 until read) {
                            val norm = buffer[i] / 32768.0
                            sumSq += norm * norm
                        }
                        val rms = sqrt(sumSq / read).toFloat()
                        val scaled = (rms * 4.2f).coerceIn(0f, 1f)
                        smoothed = smoothed * 0.55f + scaled * 0.45f
                        avgEnergy = avgEnergy * 0.88f + scaled * 0.12f
                        val onset = if (scaled > avgEnergy * 1.38f + 0.04f) {
                            ((scaled - avgEnergy) * 2.4f).coerceIn(0f, 1f)
                        } else {
                            0f
                        }
                        beatEnv = maxOf(beatEnv * 0.72f, onset)

                        onLevel(smoothed)
                        onBeat(beatEnv)

                        val now = android.os.SystemClock.uptimeMillis()
                        if (scaled >= 0.44f && now - lastLoudAt >= 4_500L) {
                            lastLoudAt = now
                            onLoudNoise()
                        }
                        if (scaled >= WAKE_RMS_THRESHOLD && now - lastWakeAt >= WAKE_COOLDOWN_MS) {
                            lastWakeAt = now
                            onSoundWake()
                        }
                    } else if (read < 0) {
                        break
                    }
                }
            } catch (e: Exception) {
                Log.w(TAG, "Mic monitoring loop stopped: ${e.message}")
            } finally {
                isRunning = false
                onLevel(0f)
                onBeat(0f)
                try {
                    if (recorder.recordingState == AudioRecord.RECORDSTATE_RECORDING) {
                        recorder.stop()
                    }
                } catch (_: Exception) {
                }
                try {
                    recorder.release()
                } catch (_: Exception) {
                }
            }
        }
    }

    fun stop() {
        val job = monitorJob
        monitorJob = null
        isRunning = false
        job?.cancel()
    }

    suspend fun stopAndJoin() {
        val job = monitorJob
        monitorJob = null
        isRunning = false
        job?.cancelAndJoin()
    }
}
