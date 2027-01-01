package com.example.sensor

import android.content.Context
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import android.hardware.display.DisplayManager
import android.os.SystemClock
import android.view.Display
import android.view.Surface
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.sin

data class CompassReading(
    val azimuthDegrees: Float = 0f,
    val accuracy: Int = SensorManager.SENSOR_STATUS_UNRELIABLE,
    val isSensorAvailable: Boolean = true
)

class QiblaCompassManager(private val context: Context) {

    fun observeAzimuth(): Flow<CompassReading> = callbackFlow {
        val sensorManager = runCatching { context.getSystemService(SensorManager::class.java) }.getOrNull()
        val displayManager = runCatching { context.getSystemService(DisplayManager::class.java) }.getOrNull()
        if (sensorManager == null) {
            trySend(CompassReading(isSensorAvailable = false))
            close()
            return@callbackFlow
        }

        val rotationSensor = runCatching { sensorManager.getDefaultSensor(Sensor.TYPE_ROTATION_VECTOR) }.getOrNull()
        val accelSensor = runCatching { sensorManager.getDefaultSensor(Sensor.TYPE_ACCELEROMETER) }.getOrNull()
        val magnetSensor = runCatching { sensorManager.getDefaultSensor(Sensor.TYPE_MAGNETIC_FIELD) }.getOrNull()

        val hasHardwareCompass = rotationSensor != null || (accelSensor != null && magnetSensor != null)
        if (!hasHardwareCompass) {
            trySend(CompassReading(isSensorAvailable = false))
            close()
            return@callbackFlow
        }

        val gravity = FloatArray(3)
        val geomagnetic = FloatArray(3)
        val safeRotationVector = FloatArray(4)
        val rotationMatrix = FloatArray(9)
        val remappedMatrix = FloatArray(9)
        val orientation = FloatArray(3)
        var hasGravity = false
        var hasMagnet = false
        var currentAccuracy = SensorManager.SENSOR_STATUS_ACCURACY_MEDIUM
        var smoothedSin = 0.0
        var smoothedCos = 1.0
        var initialized = false
        var lastEmittedDeg = Float.NaN
        var lastEmittedAccuracy = Int.MIN_VALUE
        var lastEmitElapsedMs = 0L

        val isLegacyOrLowEnd = com.example.util.DevicePerformanceProfile.isLegacyOrLowEndDevice(context)
        val filterAlpha = if (isLegacyOrLowEnd) 0.14 else 0.16
        val minAngleDeltaDeg = if (isLegacyOrLowEnd) 0.6f else 0.25f
        val minEmitIntervalMs = if (isLegacyOrLowEnd) 55L else 33L

        fun emitMatrixAzimuth() {
            val rotation = runCatching {
                displayManager?.getDisplay(Display.DEFAULT_DISPLAY)?.rotation
            }.getOrNull() ?: Surface.ROTATION_0
            val (axisX, axisY) = when (rotation) {
                Surface.ROTATION_90 -> SensorManager.AXIS_Y to SensorManager.AXIS_MINUS_X
                Surface.ROTATION_180 -> SensorManager.AXIS_MINUS_X to SensorManager.AXIS_MINUS_Y
                Surface.ROTATION_270 -> SensorManager.AXIS_MINUS_Y to SensorManager.AXIS_X
                else -> SensorManager.AXIS_X to SensorManager.AXIS_Y
            }
            val remapped = runCatching {
                SensorManager.remapCoordinateSystem(rotationMatrix, axisX, axisY, remappedMatrix)
            }.getOrDefault(false)
            if (!remapped) return

            runCatching { SensorManager.getOrientation(remappedMatrix, orientation) }
                .onFailure { return }

            val rawRad = orientation[0].toDouble()
            if (!rawRad.isFinite()) return

            if (!initialized) {
                smoothedSin = sin(rawRad)
                smoothedCos = cos(rawRad)
                initialized = true
            } else {
                smoothedSin = smoothedSin * (1.0 - filterAlpha) + sin(rawRad) * filterAlpha
                smoothedCos = smoothedCos * (1.0 - filterAlpha) + cos(rawRad) * filterAlpha
            }
            if (!smoothedSin.isFinite() || !smoothedCos.isFinite()) {
                smoothedSin = 0.0
                smoothedCos = 1.0
                initialized = false
                return
            }
            val smoothedDeg = ((Math.toDegrees(atan2(smoothedSin, smoothedCos)) + 360.0) % 360.0).toFloat()
            if (!smoothedDeg.isFinite()) return

            val nowMs = SystemClock.elapsedRealtime()
            val accuracyChanged = currentAccuracy != lastEmittedAccuracy
            if (!lastEmittedDeg.isNaN() && !accuracyChanged && (nowMs - lastEmitElapsedMs) < minEmitIntervalMs) {
                return
            }

            val angleDelta = if (lastEmittedDeg.isNaN()) {
                Float.MAX_VALUE
            } else {
                val rawDiff = kotlin.math.abs(smoothedDeg - lastEmittedDeg)
                minOf(rawDiff, 360f - rawDiff)
            }
            if (angleDelta < minAngleDeltaDeg && !accuracyChanged) {
                return
            }
            lastEmittedDeg = smoothedDeg
            lastEmittedAccuracy = currentAccuracy
            lastEmitElapsedMs = nowMs
            trySend(
                CompassReading(
                    azimuthDegrees = smoothedDeg,
                    accuracy = currentAccuracy,
                    isSensorAvailable = true
                )
            )
        }

        val listener = object : SensorEventListener {
            override fun onSensorChanged(event: SensorEvent) {
                val values = event.values ?: return
                when (event.sensor?.type) {
                    Sensor.TYPE_ROTATION_VECTOR -> {
                        val copyLen = copySafeRotationVector(values, safeRotationVector)
                        if (copyLen < 3) return
                        val vectorArg = if (copyLen == 4) safeRotationVector else safeRotationVector.copyOf(3)
                        val computed = runCatching {
                            SensorManager.getRotationMatrixFromVector(rotationMatrix, vectorArg)
                            true
                        }.getOrDefault(false)
                        if (computed) {
                            emitMatrixAzimuth()
                        }
                    }
                    Sensor.TYPE_ACCELEROMETER -> {
                        if (!copySafeVec3(values, gravity)) return
                        hasGravity = true
                        val ok = hasMagnet && runCatching {
                            SensorManager.getRotationMatrix(rotationMatrix, null, gravity, geomagnetic)
                        }.getOrDefault(false)
                        if (ok) {
                            emitMatrixAzimuth()
                        }
                    }
                    Sensor.TYPE_MAGNETIC_FIELD -> {
                        if (!copySafeVec3(values, geomagnetic)) return
                        hasMagnet = true
                        val ok = hasGravity && runCatching {
                            SensorManager.getRotationMatrix(rotationMatrix, null, gravity, geomagnetic)
                        }.getOrDefault(false)
                        if (ok) {
                            emitMatrixAzimuth()
                        }
                    }
                }
            }

            override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) {
                if (sensor?.type == Sensor.TYPE_MAGNETIC_FIELD || sensor?.type == Sensor.TYPE_ROTATION_VECTOR) {
                    currentAccuracy = accuracy
                }
            }
        }

        var registeredAny = false
        if (rotationSensor != null) {
            registeredAny = runCatching {
                sensorManager.registerListener(listener, rotationSensor, SensorManager.SENSOR_DELAY_UI)
            }.getOrDefault(false)
        }
        if (!registeredAny && accelSensor != null && magnetSensor != null) {
            val aOk = runCatching {
                sensorManager.registerListener(listener, accelSensor, SensorManager.SENSOR_DELAY_UI)
            }.getOrDefault(false)
            val mOk = runCatching {
                sensorManager.registerListener(listener, magnetSensor, SensorManager.SENSOR_DELAY_UI)
            }.getOrDefault(false)
            registeredAny = aOk && mOk
        }
        if (!registeredAny) {
            trySend(CompassReading(isSensorAvailable = false))
        }

        awaitClose {
            runCatching { sensorManager.unregisterListener(listener) }
        }
    }

    companion object {
        /**
         * Safely extracts up to 4 finite components from a TYPE_ROTATION_VECTOR array.
         * Many Samsung/Xiaomi/MediaTek devices emit 5 elements (x, y, z, w, headingAccuracy),
         * which crashes `SensorManager.getRotationMatrixFromVector` on older/OEM Android builds.
         * Returns the copied length (3 or 4), or 0 if invalid / non-finite.
         */
        internal fun copySafeRotationVector(values: FloatArray, out4: FloatArray): Int {
            if (values.size < 3 || out4.size < 4) return 0
            val len = minOf(values.size, 4)
            for (i in 0 until len) {
                val v = values[i]
                if (!v.isFinite()) return 0
                out4[i] = v
            }
            return len
        }

        internal fun copySafeVec3(values: FloatArray, out3: FloatArray): Boolean {
            if (values.size < 3 || out3.size < 3) return false
            for (i in 0 until 3) {
                val v = values[i]
                if (!v.isFinite()) return false
                out3[i] = v
            }
            return true
        }
    }
}
