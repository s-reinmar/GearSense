package com.gearsense.app.data

import android.content.Context
import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioTrack
import android.os.Build
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import kotlin.math.PI
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext

enum class StereoChannel {
  Left,
  Right,
}

/**
 * Lightweight, zero-dependency hardware test engine for stereo 440 Hz AudioTrack synthesis
 * and safe Android 8–15 haptic/vibration patterns.
 */
class HardwareTestEngine(
  context: Context,
) {
  private val appContext = context.applicationContext

  private val vibrator: Vibrator? by lazy {
    resolveVibrator(appContext)
  }

  fun hasVibrator(): Boolean {
    return runCatching { vibrator?.hasVibrator() == true }.getOrDefault(false)
  }

  /**
   * Generates and plays a pure 440 Hz stereo sine wave hard-panned to [channel]
   * with smooth fade-in/fade-out edges to prevent click artifacts.
   */
  suspend fun playStereoTone(
    channel: StereoChannel,
    frequencyHz: Double = 440.0,
    durationMs: Int = 650,
  ) = withContext(Dispatchers.Default) {
    val sampleRate = 44_100
    val frameCount = ((sampleRate.toLong() * durationMs.toLong()) / 1_000L).toInt().coerceAtLeast(1)
    val pcmStereo = ShortArray(frameCount * 2)
    val fadeFrames = min((sampleRate * 0.02).toInt(), frameCount / 4).coerceAtLeast(1)
    val peakAmplitude = Short.MAX_VALUE * 0.45

    for (frame in 0 until frameCount) {
      val envelope = when {
        frame < fadeFrames -> frame.toDouble() / fadeFrames.toDouble()
        frame > frameCount - fadeFrames -> (frameCount - frame).toDouble() / fadeFrames.toDouble()
        else -> 1.0
      }
      val angle = 2.0 * PI * frequencyHz * frame.toDouble() / sampleRate.toDouble()
      val sample = (sin(angle) * peakAmplitude * envelope).roundToInt()
        .coerceIn(Short.MIN_VALUE.toInt(), Short.MAX_VALUE.toInt())
        .toShort()

      val baseIndex = frame * 2
      when (channel) {
        StereoChannel.Left -> {
          pcmStereo[baseIndex] = sample
          pcmStereo[baseIndex + 1] = 0
        }
        StereoChannel.Right -> {
          pcmStereo[baseIndex] = 0
          pcmStereo[baseIndex + 1] = sample
        }
      }
    }

    val bufferSizeBytes = pcmStereo.size * Short.SIZE_BYTES
    val audioTrack = runCatching {
      AudioTrack.Builder()
        .setAudioAttributes(
          AudioAttributes.Builder()
            .setUsage(AudioAttributes.USAGE_MEDIA)
            .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
            .build(),
        )
        .setAudioFormat(
          AudioFormat.Builder()
            .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
            .setSampleRate(sampleRate)
            .setChannelMask(AudioFormat.CHANNEL_OUT_STEREO)
            .build(),
        )
        .setBufferSizeInBytes(bufferSizeBytes)
        .setTransferMode(AudioTrack.MODE_STATIC)
        .build()
    }.getOrNull() ?: return@withContext

    try {
      audioTrack.write(pcmStereo, 0, pcmStereo.size)
      audioTrack.play()
      delay(durationMs.toLong() + 45L)
    } finally {
      runCatching {
        if (audioTrack.playState == AudioTrack.PLAYSTATE_PLAYING) {
          audioTrack.stop()
        }
      }
      runCatching { audioTrack.release() }
    }
  }

  /**
   * Triggers a crisp short click impulse, using predefined click haptics where supported
   * with a safe fallback to one-shot vibration across Android 8–15.
   */
  fun triggerShortClick() {
    val activeVibrator = vibrator ?: return
    if (!hasVibrator()) return

    runCatching {
      activeVibrator.cancel()
      val effect = if (
        Build.VERSION.SDK_INT >= Build.VERSION_CODES.R &&
        activeVibrator.areEffectsSupported(VibrationEffect.EFFECT_CLICK)
          .firstOrNull() == Vibrator.VIBRATION_EFFECT_SUPPORT_YES
      ) {
        VibrationEffect.createPredefined(VibrationEffect.EFFECT_CLICK)
      } else {
        VibrationEffect.createOneShot(45L, VibrationEffect.DEFAULT_AMPLITUDE)
      }
      activeVibrator.vibrate(effect)
    }
  }

  /**
   * Triggers a multi-pulse escalating vibration pattern across Android 8–15.
   */
  fun triggerLongPattern() {
    val activeVibrator = vibrator ?: return
    if (!hasVibrator()) return

    runCatching {
      activeVibrator.cancel()
      val timings = longArrayOf(0L, 180L, 95L, 260L, 95L, 380L)
      val effect = if (activeVibrator.hasAmplitudeControl()) {
        val amplitudes = intArrayOf(0, 140, 0, 205, 0, 255)
        VibrationEffect.createWaveform(timings, amplitudes, -1)
      } else {
        VibrationEffect.createWaveform(timings, -1)
      }
      activeVibrator.vibrate(effect)
    }
  }

  fun cancelVibration() {
    runCatching { vibrator?.cancel() }
  }

  private fun resolveVibrator(context: Context): Vibrator? {
    return runCatching {
      if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
        context.getSystemService(VibratorManager::class.java)?.defaultVibrator
      } else {
        @Suppress("DEPRECATION")
        context.getSystemService(Vibrator::class.java)
      }
    }.getOrNull()
  }
}
