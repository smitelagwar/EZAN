package com.example.sensor

import android.content.Context
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import android.hardware.display.DisplayManager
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
        val sensorManager = context.getSystemService(SensorManager::class.java)
        val displayManager = context.getSystemService(DisplayManager::class.java)
        if (sensorManager == null) {
            trySend(CompassReading(isSensorAvailable = false))
            close()
            return@callbackFlow
        }

        val rotationSensor = sensorManager.getDefaultSensor(Sensor.TYPE_ROTATION_VECTOR)
        val accelSensor = sensorManager.getDefaultSensor(Sensor.TYPE_ACCELEROMETER)
        val magnetSensor = sensorManager.getDefaultSensor(Sensor.TYPE_MAGNETIC_FIELD)

        val hasHardwareCompass = rotationSensor != null || (accelSensor != null && magnetSensor != null)
        if (!hasHardwareCompass) {
            trySend(CompassReading(isSensorAvailable = false))
            close()
            return@callbackFlow
        }

        val gravity = FloatArray(3)
        val geomagnetic = FloatArray(3)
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

        val isLegacyOrLowEnd = com.example.util.DevicePerformanceProfile.isLegacyOrLowEndDevice(context)
        val filterAlpha = if (isLegacyOrLowEnd) 0.14 else 0.16
        val minAngleDeltaDeg = if (isLegacyOrLowEnd) 0.6f else 0.2f

        fun emitMatrixAzimuth() {
            val rotation = displayManager?.getDisplay(Display.DEFAULT_DISPLAY)?.rotation
                ?: Surface.ROTATION_0
            val (axisX, axisY) = when (rotation) {
                Surface.ROTATION_90 -> SensorManager.AXIS_Y to SensorManager.AXIS_MINUS_X
                Surface.ROTATION_180 -> SensorManager.AXIS_MINUS_X to SensorManager.AXIS_MINUS_Y
                Surface.ROTATION_270 -> SensorManager.AXIS_MINUS_Y to SensorManager.AXIS_X
                else -> SensorManager.AXIS_X to SensorManager.AXIS_Y
            }
            SensorManager.remapCoordinateSystem(rotationMatrix, axisX, axisY, remappedMatrix)
            SensorManager.getOrientation(remappedMatrix, orientation)

            val rawRad = orientation[0].toDouble()
            if (!initialized) {
                smoothedSin = sin(rawRad)
                smoothedCos = cos(rawRad)
                initialized = true
            } else {
                smoothedSin = smoothedSin * (1.0 - filterAlpha) + sin(rawRad) * filterAlpha
                smoothedCos = smoothedCos * (1.0 - filterAlpha) + cos(rawRad) * filterAlpha
            }
            val smoothedDeg = ((Math.toDegrees(atan2(smoothedSin, smoothedCos)) + 360.0) % 360.0).toFloat()
            val angleDelta = if (lastEmittedDeg.isNaN()) {
                Float.MAX_VALUE
            } else {
                val rawDiff = kotlin.math.abs(smoothedDeg - lastEmittedDeg)
                minOf(rawDiff, 360f - rawDiff)
            }
            if (angleDelta < minAngleDeltaDeg && currentAccuracy == lastEmittedAccuracy) {
                return
            }
            lastEmittedDeg = smoothedDeg
            lastEmittedAccuracy = currentAccuracy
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
                when (event.sensor.type) {
                    Sensor.TYPE_ROTATION_VECTOR -> {
                        SensorManager.getRotationMatrixFromVector(rotationMatrix, event.values)
                        emitMatrixAzimuth()
                    }
                    Sensor.TYPE_ACCELEROMETER -> {
                        System.arraycopy(event.values, 0, gravity, 0, 3)
                        hasGravity = true
                        if (hasMagnet && SensorManager.getRotationMatrix(rotationMatrix, null, gravity, geomagnetic)) {
                            emitMatrixAzimuth()
                        }
                    }
                    Sensor.TYPE_MAGNETIC_FIELD -> {
                        System.arraycopy(event.values, 0, geomagnetic, 0, 3)
                        hasMagnet = true
                        if (hasGravity && SensorManager.getRotationMatrix(rotationMatrix, null, gravity, geomagnetic)) {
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

        if (rotationSensor != null) {
            sensorManager.registerListener(listener, rotationSensor, SensorManager.SENSOR_DELAY_UI)
        } else {
            if (accelSensor != null) {
                sensorManager.registerListener(listener, accelSensor, SensorManager.SENSOR_DELAY_UI)
            }
            if (magnetSensor != null) {
                sensorManager.registerListener(listener, magnetSensor, SensorManager.SENSOR_DELAY_UI)
            }
        }

        awaitClose {
            sensorManager.unregisterListener(listener)
        }
    }
}
