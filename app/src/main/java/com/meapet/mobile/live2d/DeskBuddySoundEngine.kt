package com.meapet.mobile.live2d

import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioTrack
import android.os.SystemClock
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import kotlin.math.PI
import kotlin.math.min
import kotlin.math.sin

enum class DeskBuddyBeepType {
    WINK,
    SURPRISE,
    AFFECTION,
    CURIOUS,
    ANGRY,
    SLEEPY,
    FOCUS_DONE,
    MIC_WAKE,
    GUARD_ALARM,
    WELLNESS
}

internal data class BeepToneSegment(
    val startHz: Float,
    val endHz: Float,
    val durationMs: Int,
    val squareMix: Float = 0.35f,
    val gain: Float = 0.24f
)

/**
 * Lightweight offline PCM synthesizer generating Vector / EMO style retro robotic bleeps
 * via Android [AudioTrack] without bundling external sound assets.
 */
object DeskBuddySoundEngine {

    private const val SAMPLE_RATE = 22_050
    private const val MIN_GAP_MS = 520L

    @Volatile
    var enabled: Boolean = true

    @Volatile
    private var lastPlayedMs: Long = 0L

    private val audioScope = CoroutineScope(SupervisorJob() + Dispatchers.Default)

    fun playForEmotion(rawEmotion: String) {
        if (!enabled) return
        val type = beepForEmotion(rawEmotion) ?: return
        play(type)
    }

    fun beepForEmotion(rawEmotion: String): DeskBuddyBeepType? {
        return when (Live2dEmotion.normalizeEmotionName(rawEmotion)) {
            Live2dEmotion.EMOTION_CLIN_DOEIL -> DeskBuddyBeepType.WINK
            Live2dEmotion.EMOTION_SURPRISE,
            Live2dEmotion.EMOTION_GROS_YEUX -> DeskBuddyBeepType.SURPRISE
            Live2dEmotion.EMOTION_ROUGIR,
            Live2dEmotion.EMOTION_JOIE -> DeskBuddyBeepType.AFFECTION
            Live2dEmotion.EMOTION_CURIOSITE -> DeskBuddyBeepType.CURIOUS
            Live2dEmotion.EMOTION_COLERE -> DeskBuddyBeepType.ANGRY
            Live2dEmotion.EMOTION_FATIGUE -> DeskBuddyBeepType.SLEEPY
            else -> null
        }
    }

    fun play(type: DeskBuddyBeepType, bypassCooldown: Boolean = false) {
        if (!enabled) return
        val now = try {
            SystemClock.uptimeMillis()
        } catch (_: Throwable) {
            System.currentTimeMillis()
        }
        val minGap = if (bypassCooldown) 180L else MIN_GAP_MS
        if (now - lastPlayedMs < minGap) return
        lastPlayedMs = now

        audioScope.launch {
            playSync(type)
        }
    }

    private fun playSync(type: DeskBuddyBeepType) {
        val samples = generateBeepPcm(type, SAMPLE_RATE)
        if (samples.isEmpty()) return
        var track: AudioTrack? = null
        try {
            val byteSize = samples.size * 2
            track = AudioTrack.Builder()
                .setAudioAttributes(
                    AudioAttributes.Builder()
                        .setUsage(AudioAttributes.USAGE_ASSISTANCE_SONIFICATION)
                        .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                        .build()
                )
                .setAudioFormat(
                    AudioFormat.Builder()
                        .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                        .setSampleRate(SAMPLE_RATE)
                        .setChannelMask(AudioFormat.CHANNEL_OUT_MONO)
                        .build()
                )
                .setBufferSizeInBytes(byteSize)
                .setTransferMode(AudioTrack.MODE_STATIC)
                .build()
            track.write(samples, 0, samples.size)
            track.play()
            val durationMs = (samples.size * 1000L) / SAMPLE_RATE + 40L
            Thread.sleep(durationMs)
        } catch (_: Throwable) {
            // Audio device unavailable or unit test host environment
        } finally {
            try {
                track?.stop()
            } catch (_: Throwable) {}
            try {
                track?.release()
            } catch (_: Throwable) {}
        }
    }

    internal fun segmentsFor(type: DeskBuddyBeepType): List<BeepToneSegment> = when (type) {
        DeskBuddyBeepType.WINK -> listOf(
            BeepToneSegment(680f, 820f, 55, squareMix = 0.30f, gain = 0.22f),
            BeepToneSegment(980f, 1140f, 70, squareMix = 0.25f, gain = 0.24f)
        )
        DeskBuddyBeepType.SURPRISE -> listOf(
            BeepToneSegment(480f, 1360f, 125, squareMix = 0.40f, gain = 0.26f)
        )
        DeskBuddyBeepType.AFFECTION -> listOf(
            BeepToneSegment(523f, 540f, 65, squareMix = 0.18f, gain = 0.22f),
            BeepToneSegment(659f, 675f, 65, squareMix = 0.18f, gain = 0.23f),
            BeepToneSegment(784f, 880f, 95, squareMix = 0.18f, gain = 0.24f)
        )
        DeskBuddyBeepType.CURIOUS -> listOf(
            BeepToneSegment(420f, 760f, 115, squareMix = 0.28f, gain = 0.22f)
        )
        DeskBuddyBeepType.ANGRY -> listOf(
            BeepToneSegment(280f, 190f, 80, squareMix = 0.65f, gain = 0.24f),
            BeepToneSegment(240f, 155f, 95, squareMix = 0.65f, gain = 0.24f)
        )
        DeskBuddyBeepType.SLEEPY -> listOf(
            BeepToneSegment(440f, 260f, 145, squareMix = 0.10f, gain = 0.17f)
        )
        DeskBuddyBeepType.FOCUS_DONE -> listOf(
            BeepToneSegment(523f, 523f, 75, squareMix = 0.25f, gain = 0.25f),
            BeepToneSegment(659f, 659f, 75, squareMix = 0.25f, gain = 0.25f),
            BeepToneSegment(784f, 784f, 75, squareMix = 0.25f, gain = 0.25f),
            BeepToneSegment(1046f, 1046f, 140, squareMix = 0.22f, gain = 0.27f)
        )
        DeskBuddyBeepType.MIC_WAKE -> listOf(
            BeepToneSegment(880f, 1220f, 85, squareMix = 0.25f, gain = 0.24f)
        )
        DeskBuddyBeepType.GUARD_ALARM -> listOf(
            BeepToneSegment(1120f, 1480f, 95, squareMix = 0.55f, gain = 0.30f),
            BeepToneSegment(760f, 600f, 80, squareMix = 0.50f, gain = 0.26f),
            BeepToneSegment(1180f, 1540f, 110, squareMix = 0.55f, gain = 0.30f)
        )
        DeskBuddyBeepType.WELLNESS -> listOf(
            BeepToneSegment(587f, 600f, 85, squareMix = 0.08f, gain = 0.20f),
            BeepToneSegment(880f, 900f, 130, squareMix = 0.08f, gain = 0.22f)
        )
    }

    fun generateBeepPcm(type: DeskBuddyBeepType, sampleRate: Int = SAMPLE_RATE): ShortArray {
        val segments = segmentsFor(type)
        val gapSamples = (sampleRate * 0.018).toInt()
        val totalSamples = segments.sumOf { (sampleRate * it.durationMs) / 1000 } +
            (segments.size - 1).coerceAtLeast(0) * gapSamples
        val out = ShortArray(totalSamples)

        var cursor = 0
        var phase = 0.0
        for ((idx, seg) in segments.withIndex()) {
            val count = (sampleRate * seg.durationMs) / 1000
            val fadeIn = min(count / 4, (sampleRate * 0.008).toInt()).coerceAtLeast(1)
            val fadeOut = min(count / 3, (sampleRate * 0.014).toInt()).coerceAtLeast(1)

            for (i in 0 until count) {
                val progress = i.toFloat() / count.coerceAtLeast(1).toFloat()
                val freq = seg.startHz + (seg.endHz - seg.startHz) * progress
                phase += (2.0 * PI * freq) / sampleRate.toDouble()

                val sine = sin(phase).toFloat()
                val softSquare = if (sine >= 0f) 0.85f else -0.85f
                val wave = sine * (1f - seg.squareMix) + softSquare * seg.squareMix

                val envIn = if (i < fadeIn) i.toFloat() / fadeIn else 1f
                val envOut = if (i >= count - fadeOut) (count - 1 - i).coerceAtLeast(0).toFloat() / fadeOut else 1f
                val amp = wave * seg.gain * min(envIn, envOut)
                out[cursor++] = (amp * Short.MAX_VALUE).toInt()
                    .coerceIn(Short.MIN_VALUE.toInt(), Short.MAX_VALUE.toInt())
                    .toShort()
            }
            if (idx < segments.lastIndex) {
                cursor += gapSamples
            }
        }
        return out
    }
}
