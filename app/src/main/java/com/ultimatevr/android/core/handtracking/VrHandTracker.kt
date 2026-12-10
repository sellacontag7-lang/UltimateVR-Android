package com.ultimatevr.android.core.handtracking

import android.content.Context
import android.graphics.Bitmap
import android.os.SystemClock
import com.google.mediapipe.framework.image.BitmapImageBuilder
import com.google.mediapipe.tasks.core.BaseOptions
import com.google.mediapipe.tasks.core.Delegate
import com.google.mediapipe.tasks.vision.core.RunningMode
import com.google.mediapipe.tasks.vision.handlandmarker.HandLandmarker
import com.google.mediapipe.tasks.vision.handlandmarker.HandLandmarkerResult
import kotlin.math.hypot

data class HandGestureState(
    val isHandDetected: Boolean = false,
    val pointerX: Float = 0.5f,
    val pointerY: Float = 0.5f,
    val isPinching: Boolean = false,
    val isGrabbing: Boolean = false,
    val twoHandScaleDelta: Float = 1.0f
)

class VrHandTracker(
    context: Context,
    private val onGestureUpdated: (HandGestureState) -> Unit
) {
    private var handLandmarker: HandLandmarker? = null
    var isEnabled: Boolean = false
    var isModelAvailable: Boolean = false
        private set
    private var previousTwoHandDistance: Float? = null

    init {
        setupLandmarker(context)
    }

    private fun setupLandmarker(context: Context) {
        try {
            val assetList = context.assets.list("") ?: emptyArray()
            if (!assetList.contains("hand_landmarker.task")) {
                isModelAvailable = false
                return
            }

            val baseOptions = BaseOptions.builder()
                .setModelAssetPath("hand_landmarker.task")
                .setDelegate(Delegate.GPU)
                .build()

            val options = HandLandmarker.HandLandmarkerOptions.builder()
                .setBaseOptions(baseOptions)
                .setRunningMode(RunningMode.LIVE_STREAM)
                .setNumHands(2)
                .setMinHandDetectionConfidence(0.6f)
                .setMinTrackingConfidence(0.6f)
                .setResultListener { result, _ -> processLandmarks(result) }
                .build()

            handLandmarker = HandLandmarker.createFromOptions(context, options)
            isModelAvailable = true
        } catch (_: Exception) {
            isModelAvailable = false
        }
    }

    fun processCameraFrame(bitmap: Bitmap) {
        if (!isEnabled || handLandmarker == null) return
        try {
            val mpImage = BitmapImageBuilder(bitmap).build()
            handLandmarker?.detectAsync(mpImage, SystemClock.uptimeMillis())
        } catch (_: Exception) {
        }
    }

    private fun processLandmarks(result: HandLandmarkerResult) {
        val hands = result.landmarks()
        if (hands.isEmpty()) {
            previousTwoHandDistance = null
            onGestureUpdated(HandGestureState(isHandDetected = false))
            return
        }

        val primaryHand = hands[0]
        val thumbTip = primaryHand[4]
        val indexTip = primaryHand[8]
        val middleTip = primaryHand[12]
        val wrist = primaryHand[0]

        val pinchDistance = hypot(thumbTip.x() - indexTip.x(), thumbTip.y() - indexTip.y())
        val isPinching = pinchDistance < 0.045f

        val indexToWrist = hypot(indexTip.x() - wrist.x(), indexTip.y() - wrist.y())
        val middleToWrist = hypot(middleTip.x() - wrist.x(), middleTip.y() - wrist.y())
        val isGrabbing = indexToWrist < 0.14f && middleToWrist < 0.14f

        var scaleDelta = 1.0f
        if (hands.size == 2) {
            val secondIndex = hands[1][8]
            val currentDist = hypot(indexTip.x() - secondIndex.x(), indexTip.y() - secondIndex.y())
            previousTwoHandDistance?.let { prev ->
                if (prev > 0.05f) scaleDelta = (currentDist / prev).coerceIn(0.88f, 1.12f)
            }
            previousTwoHandDistance = currentDist
        } else {
            previousTwoHandDistance = null
        }

        onGestureUpdated(
            HandGestureState(
                isHandDetected = true,
                pointerX = 1.0f - indexTip.x(),
                pointerY = indexTip.y(),
                isPinching = isPinching,
                isGrabbing = isGrabbing,
                twoHandScaleDelta = scaleDelta
            )
        )
    }

    fun close() {
        isEnabled = false
        handLandmarker?.close()
        handLandmarker = null
    }
}
