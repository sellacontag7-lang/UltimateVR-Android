package com.nexusvr.app.vr.tracking

import android.content.Context
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import android.view.Surface
import kotlin.math.acos
import kotlin.math.cos
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * Converts raw rotation-vector sensor data into a stable head-orientation
 * quaternion usable directly as a VR view-rotation matrix.
 *
 * Pipeline: sensor event -> 4x4 rotation matrix (SensorManager) -> remap for
 * current display rotation (Android's documented axis-remap pattern, so this
 * is correct in both landscape orientations, not just one) -> quaternion ->
 * sensitivity scaling -> smoothing (SLERP) -> recenter offset.
 *
 * Implementation note on matrix convention: SensorManager fills its rotation
 * matrix in row-major order (device -> world). android.opengl.Matrix / our
 * Quaternion utility expect column-major. Reinterpreting the same float array
 * as column-major is equivalent to transposing it — and since this is a pure
 * rotation matrix, the transpose IS the inverse, i.e. exactly the world -> eye
 * rotation a view matrix needs. So we deliberately do NOT transpose again
 * before extracting the quaternion; doing so would undo this and invert the
 * result. This is a standard (if easy-to-miss) trick — documented here so it
 * isn't "fixed" into a bug later.
 */
class HeadTracker(private val context: Context) : SensorEventListener {

    private val sensorManager = context.getSystemService(Context.SENSOR_SERVICE) as SensorManager
    val status: SensorStatus = SensorStatus.query(context)

    private var activeSensor: Sensor? = null
    private val rawRotationMatrix = FloatArray(16)
    private val remappedRotationMatrix = FloatArray(16)

    @Volatile private var targetQuaternion = Quaternion.IDENTITY
    @Volatile private var smoothedQuaternion = Quaternion.IDENTITY
    @Volatile private var recenterOffset = Quaternion.IDENTITY

    var sensitivity: Float = 1.0f       // 0.5 .. 2.0
    var smoothing: Float = 0.15f        // 0.0 (snappy) .. 0.9 (heavy lag)
    var enabled: Boolean = true

    private var displayRotationProvider: () -> Int = { Surface.ROTATION_0 }

    fun setDisplayRotationProvider(provider: () -> Int) {
        displayRotationProvider = provider
    }

    fun start() {
        val sensor = when (status.activeSource) {
            SensorStatus.TrackingSource.ROTATION_VECTOR ->
                sensorManager.getDefaultSensor(Sensor.TYPE_ROTATION_VECTOR)
            SensorStatus.TrackingSource.GAME_ROTATION_VECTOR ->
                sensorManager.getDefaultSensor(Sensor.TYPE_GAME_ROTATION_VECTOR)
            SensorStatus.TrackingSource.NONE -> null
        }
        activeSensor = sensor
        sensor?.let {
            // Fastest reasonable rate for head tracking without flooding the
            // main thread; SENSOR_DELAY_GAME is ~50Hz, enough for the
            // smoothing filter below to produce fluid motion.
            sensorManager.registerListener(this, it, SensorManager.SENSOR_DELAY_GAME)
        }
    }

    fun stop() {
        sensorManager.unregisterListener(this)
    }

    /** Call once per frame from the render thread to advance smoothing. */
    fun update() {
        smoothedQuaternion = Quaternion.slerp(
            smoothedQuaternion,
            targetQuaternion,
            (1f - smoothing).coerceIn(0.02f, 1f)
        )
    }

    /** Zero out current orientation as "forward". */
    fun recenter() {
        recenterOffset = smoothedQuaternion.conjugate()
    }

    /** 4x4 column-major rotation matrix ready to feed the renderer's view matrix. */
    fun getViewRotationMatrix(): FloatArray {
        val effective = recenterOffset * smoothedQuaternion
        return effective.toMatrix()
    }

    /** Forward vector of the current head orientation, in world space — used by the gaze raycaster. */
    fun getForwardVector(): FloatArray {
        val m = getViewRotationMatrix()
        // Camera looks down -Z in eye space; m is world->eye, so forward in
        // world space is the inverse (= transpose, orthogonal) applied to -Z,
        // which is just the third row of m negated.
        return floatArrayOf(-m[2], -m[6], -m[10])
    }

    override fun onSensorChanged(event: SensorEvent) {
        if (!enabled) return
        if (event.sensor != activeSensor) return

        SensorManager.getRotationMatrixFromVector(rawRotationMatrix, event.values)

        val (axisX, axisZ) = axesForDisplayRotation(displayRotationProvider())
        SensorManager.remapCoordinateSystem(rawRotationMatrix, axisX, axisZ, remappedRotationMatrix)

        val raw = Quaternion.fromMatrix(remappedRotationMatrix)
        targetQuaternion = applySensitivity(raw)
    }

    /** Scales the *rotation angle* by sensitivity, not the quaternion components directly. */
    private fun applySensitivity(q: Quaternion): Quaternion {
        if (sensitivity == 1.0f) return q
        val clampedW = q.w.coerceIn(-1f, 1f)
        val halfAngle = acos(clampedW)
        if (halfAngle < 1e-4f) return q // negligible rotation; avoid div-by-zero below

        val sinHalf = sqrt(1f - clampedW * clampedW)
        val axisX = q.x / sinHalf
        val axisY = q.y / sinHalf
        val axisZ = q.z / sinHalf

        val scaledHalf = (halfAngle * sensitivity).coerceIn(0f, Math.PI.toFloat())
        val newW = cos(scaledHalf)
        val newSin = sin(scaledHalf)
        return Quaternion(newW, axisX * newSin, axisY * newSin, axisZ * newSin).normalized()
    }

    override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) {
        // Surfaced via SensorStatus/accuracy callbacks in a future settings
        // screen (e.g. prompting a figure-8 calibration when accuracy is low).
    }

    companion object {
        /**
         * Android's documented remap pair per display rotation, so tracking is
         * correct for both landscape orientations instead of assuming one.
         */
        private fun axesForDisplayRotation(rotation: Int): Pair<Int, Int> = when (rotation) {
            Surface.ROTATION_0 -> SensorManager.AXIS_X to SensorManager.AXIS_Z
            Surface.ROTATION_90 -> SensorManager.AXIS_Z to SensorManager.AXIS_MINUS_X
            Surface.ROTATION_180 -> SensorManager.AXIS_MINUS_X to SensorManager.AXIS_MINUS_Z
            Surface.ROTATION_270 -> SensorManager.AXIS_MINUS_Z to SensorManager.AXIS_X
            else -> SensorManager.AXIS_X to SensorManager.AXIS_Z
        }
    }
}
