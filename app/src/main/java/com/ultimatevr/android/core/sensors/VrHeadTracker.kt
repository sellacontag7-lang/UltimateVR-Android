package com.ultimatevr.android.core.sensors

import android.content.Context
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import android.opengl.Matrix
import kotlin.math.atan2
import kotlin.math.sqrt

class VrHeadTracker(context: Context) : SensorEventListener {

    private val sensorManager = context.getSystemService(Context.SENSOR_SERVICE) as SensorManager

    private val primarySensor: Sensor? =
        sensorManager.getDefaultSensor(Sensor.TYPE_GAME_ROTATION_VECTOR)
            ?: sensorManager.getDefaultSensor(Sensor.TYPE_ROTATION_VECTOR)
            ?: sensorManager.getDefaultSensor(Sensor.TYPE_ACCELEROMETER)

    val hasGyroscope: Boolean = sensorManager.getDefaultSensor(Sensor.TYPE_GYROSCOPE) != null
    val hasAnyTrackingSensor: Boolean = primarySensor != null

    var isEnabled: Boolean = true
    var sensitivity: Float = 1.0f
    var smoothingFactor: Float = 0.28f

    private val rawRotationMatrix = FloatArray(16).apply { Matrix.setIdentityM(this, 0) }
    private val smoothedQuat = floatArrayOf(0f, 0f, 0f, 1f)
    private var yawCalibrationOffset: Float = 0f
    private var needsRecenter: Boolean = true
    private val headViewMatrix = FloatArray(16).apply { Matrix.setIdentityM(this, 0) }

    // Manual touch/controller drag fallback offset
    var manualYawOffset: Float = 0f
    var manualPitchOffset: Float = 0f

    fun start() {
        primarySensor?.let {
            sensorManager.registerListener(this, it, SensorManager.SENSOR_DELAY_FASTEST)
        }
    }

    fun stop() {
        sensorManager.unregisterListener(this)
    }

    fun recenter() {
        needsRecenter = true
        manualYawOffset = 0f
        manualPitchOffset = 0f
    }

    override fun onSensorChanged(event: SensorEvent) {
        if (!isEnabled) return

        when (event.sensor.type) {
            Sensor.TYPE_GAME_ROTATION_VECTOR,
            Sensor.TYPE_ROTATION_VECTOR -> {
                val targetQuat = FloatArray(4)
                SensorManager.getQuaternionFromVector(targetQuat, event.values)
                val q = floatArrayOf(targetQuat[1], targetQuat[2], targetQuat[3], targetQuat[0])
                applySlerpSmoothing(q)
            }
            Sensor.TYPE_ACCELEROMETER -> {
                val ax = event.values[0]
                val ay = event.values[1]
                val az = event.values[2]
                val pitch = atan2(-ax.toDouble(), sqrt((ay * ay + az * az).toDouble())).toFloat()
                val roll = atan2(ay.toDouble(), az.toDouble()).toFloat()
                Matrix.setIdentityM(rawRotationMatrix, 0)
                Matrix.rotateM(rawRotationMatrix, 0, Math.toDegrees(pitch.toDouble()).toFloat() * sensitivity, 1f, 0f, 0f)
                Matrix.rotateM(rawRotationMatrix, 0, Math.toDegrees(roll.toDouble()).toFloat() * sensitivity, 0f, 0f, 1f)
                buildHeadMatrix()
            }
        }
    }

    private fun applySlerpSmoothing(target: FloatArray) {
        val alpha = smoothingFactor.coerceIn(0.05f, 1.0f)
        var dot = smoothedQuat[0] * target[0] + smoothedQuat[1] * target[1] +
                  smoothedQuat[2] * target[2] + smoothedQuat[3] * target[3]

        val t = if (dot < 0f) {
            dot = -dot
            floatArrayOf(-target[0], -target[1], -target[2], -target[3])
        } else target

        for (i in 0..3) {
            smoothedQuat[i] += alpha * (t[i] - smoothedQuat[i])
        }
        val norm = sqrt(
            smoothedQuat[0] * smoothedQuat[0] + smoothedQuat[1] * smoothedQuat[1] +
            smoothedQuat[2] * smoothedQuat[2] + smoothedQuat[3] * smoothedQuat[3]
        )
        if (norm > 0f) {
            for (i in 0..3) smoothedQuat[i] /= norm
        }

        val androidQuat = floatArrayOf(smoothedQuat[3], smoothedQuat[0], smoothedQuat[1], smoothedQuat[2])
        SensorManager.getRotationMatrixFromVector(rawRotationMatrix, androidQuat)

        val orientation = FloatArray(3)
        SensorManager.getOrientation(rawRotationMatrix, orientation)
        val currentYawDeg = Math.toDegrees(orientation[0].toDouble()).toFloat()

        if (needsRecenter) {
            yawCalibrationOffset = currentYawDeg
            needsRecenter = false
        }
        buildHeadMatrix()
    }

    private fun buildHeadMatrix() {
        Matrix.setIdentityM(headViewMatrix, 0)
        Matrix.rotateM(headViewMatrix, 0, manualPitchOffset, 1f, 0f, 0f)
        Matrix.rotateM(headViewMatrix, 0, (-yawCalibrationOffset * sensitivity) + manualYawOffset, 0f, 1f, 0f)
        if (isEnabled && hasAnyTrackingSensor) {
            Matrix.multiplyMM(headViewMatrix, 0, headViewMatrix, 0, rawRotationMatrix, 0)
        }
    }

    fun getHeadViewMatrix(): FloatArray {
        if (!isEnabled || !hasAnyTrackingSensor) {
            buildHeadMatrix()
        }
        return headViewMatrix
    }

    override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) = Unit
}
