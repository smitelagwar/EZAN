package com.example.sensor

import android.content.Context
import android.os.Build
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import kotlin.math.abs

enum class QiblaProximityZone {
    FAR,
    APPROACHING,
    VERY_CLOSE,
    ALIGNED
}

/**
 * Graduated proximity haptic engine for the Qibla compass.
 * Gives subtle rhythmic ticks as the phone approaches Qibla (<= 20° and <= 10°)
 * and a distinct celebratory double-pulse once upon exact alignment (<= 4.5°).
 * Uses only the standard normal VIBRATE permission; safe across API 24-37+.
 */
class QiblaHapticEngine(context: Context) {

    private val appContext = context.applicationContext
    private var lastTickMillis: Long = 0L
    private var wasAligned: Boolean = false

    private val vibrator: Vibrator? by lazy {
        runCatching {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                appContext.getSystemService(VibratorManager::class.java)?.defaultVibrator
            } else {
                @Suppress("DEPRECATION")
                appContext.getSystemService(Context.VIBRATOR_SERVICE) as? Vibrator
            }
        }.getOrNull()
    }

    fun onBearingDelta(
        absDiffDegrees: Float,
        sensorAvailable: Boolean,
        enabled: Boolean = true,
        nowMillis: Long = System.currentTimeMillis()
    ): QiblaProximityZone {
        val zone = classifyZone(absDiffDegrees, sensorAvailable)
        if (!enabled || !sensorAvailable) {
            wasAligned = false
            return zone
        }

        when (zone) {
            QiblaProximityZone.ALIGNED -> {
                if (!wasAligned) {
                    triggerAlignedDoublePulse()
                    lastTickMillis = nowMillis
                }
                wasAligned = true
            }

            QiblaProximityZone.VERY_CLOSE -> {
                wasAligned = false
                if (nowMillis - lastTickMillis >= VERY_CLOSE_INTERVAL_MS) {
                    triggerSoftTick(durationMs = 20L, amplitude = 115)
                    lastTickMillis = nowMillis
                }
            }

            QiblaProximityZone.APPROACHING -> {
                wasAligned = false
                if (nowMillis - lastTickMillis >= APPROACHING_INTERVAL_MS) {
                    triggerSoftTick(durationMs = 14L, amplitude = 58)
                    lastTickMillis = nowMillis
                }
            }

            QiblaProximityZone.FAR -> {
                wasAligned = false
            }
        }
        return zone
    }

    fun reset() {
        wasAligned = false
        lastTickMillis = 0L
        runCatching { vibrator?.cancel() }
    }

    private fun triggerSoftTick(durationMs: Long, amplitude: Int) {
        val v = vibrator ?: return
        if (!v.hasVibrator()) return
        runCatching {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                v.vibrate(VibrationEffect.createOneShot(durationMs, amplitude.coerceIn(1, 255)))
            } else {
                @Suppress("DEPRECATION")
                v.vibrate(durationMs)
            }
        }
    }

    private fun triggerAlignedDoublePulse() {
        val v = vibrator ?: return
        if (!v.hasVibrator()) return
        runCatching {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                val timings = longArrayOf(0L, 28L, 65L, 48L)
                val amplitudes = intArrayOf(0, 175, 0, 235)
                v.vibrate(VibrationEffect.createWaveform(timings, amplitudes, -1))
            } else {
                @Suppress("DEPRECATION")
                v.vibrate(longArrayOf(0L, 30L, 65L, 50L), -1)
            }
        }
    }

    companion object {
        const val ALIGNED_THRESHOLD_DEG = 4.5f
        const val VERY_CLOSE_THRESHOLD_DEG = 10.0f
        const val APPROACHING_THRESHOLD_DEG = 20.0f

        private const val VERY_CLOSE_INTERVAL_MS = 300L
        private const val APPROACHING_INTERVAL_MS = 650L

        fun classifyZone(absDiffDegrees: Float, sensorAvailable: Boolean): QiblaProximityZone {
            if (!sensorAvailable || !absDiffDegrees.isFinite()) return QiblaProximityZone.FAR
            val d = abs(absDiffDegrees)
            return when {
                d <= ALIGNED_THRESHOLD_DEG -> QiblaProximityZone.ALIGNED
                d <= VERY_CLOSE_THRESHOLD_DEG -> QiblaProximityZone.VERY_CLOSE
                d <= APPROACHING_THRESHOLD_DEG -> QiblaProximityZone.APPROACHING
                else -> QiblaProximityZone.FAR
            }
        }
    }
}
