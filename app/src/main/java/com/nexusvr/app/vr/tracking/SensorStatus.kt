package com.nexusvr.app.vr.tracking

import android.content.Context
import android.hardware.Sensor
import android.hardware.SensorManager

/**
 * Reports which orientation-relevant sensors actually exist on this device.
 * The spec requires a "tracking status indicator" that never claims a sensor
 * capability that isn't there — this is that check, done once and cached.
 */
data class SensorStatus(
    val hasRotationVector: Boolean,
    val hasGameRotationVector: Boolean,
    val hasAccelerometer: Boolean,
    val hasMagnetometer: Boolean,
    val hasGyroscope: Boolean
) {
    /** True if we have *any* usable orientation source. */
    val canTrack: Boolean get() = hasRotationVector || hasGameRotationVector

    /** Which concrete sensor HeadTracker will actually use. */
    val activeSource: TrackingSource = when {
        hasRotationVector -> TrackingSource.ROTATION_VECTOR
        hasGameRotationVector -> TrackingSource.GAME_ROTATION_VECTOR
        else -> TrackingSource.NONE
    }

    enum class TrackingSource { ROTATION_VECTOR, GAME_ROTATION_VECTOR, NONE }

    companion object {
        fun query(context: Context): SensorStatus {
            val sm = context.getSystemService(Context.SENSOR_SERVICE) as SensorManager
            return SensorStatus(
                hasRotationVector = sm.getDefaultSensor(Sensor.TYPE_ROTATION_VECTOR) != null,
                hasGameRotationVector = sm.getDefaultSensor(Sensor.TYPE_GAME_ROTATION_VECTOR) != null,
                hasAccelerometer = sm.getDefaultSensor(Sensor.TYPE_ACCELEROMETER) != null,
                hasMagnetometer = sm.getDefaultSensor(Sensor.TYPE_MAGNETIC_FIELD) != null,
                hasGyroscope = sm.getDefaultSensor(Sensor.TYPE_GYROSCOPE) != null
            )
        }
    }
}
