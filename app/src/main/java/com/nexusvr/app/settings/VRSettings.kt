package com.nexusvr.app.settings

/**
 * All user-adjustable VR parameters in one immutable snapshot. The renderer and
 * head tracker each read the fields they care about on every settings change —
 * nothing here requires an activity restart to take effect.
 */
data class VRSettings(
    // Display
    val ipdMeters: Float = DEFAULT_IPD_METERS,
    val fovDegrees: Float = DEFAULT_FOV_DEGREES,
    val distortionK1: Float = DEFAULT_DISTORTION_K1,
    val distortionK2: Float = DEFAULT_DISTORTION_K2,
    val chromaticAberrationStrength: Float = DEFAULT_CHROMATIC_ABERRATION,
    val renderScale: Float = DEFAULT_RENDER_SCALE, // 0.7 - 1.0, quality/perf tradeoff

    // Head tracking
    val headTrackingEnabled: Boolean = true,
    val trackingSensitivity: Float = 1.0f,   // 0.5 - 2.0
    val trackingSmoothing: Float = 0.15f,    // 0.0 (none) - 0.9 (heavy)

    // Gaze pointer
    val pointerEnabled: Boolean = true,
    val pointerSizeDp: Float = 10f,
    val selectionDelayMs: Long = 1500L,
    val pointerStyle: PointerStyle = PointerStyle.RING,

    // Environment
    val environmentId: String = "dark_room",
    val brightness: Float = 1.0f,       // 0.2 - 1.5
    val ambientTint: Float = 0f,        // -1.0 (cool) .. 1.0 (warm)
    val customPanoramaUri: String? = null,

    // Performance
    val fpsLimit: Int = 60,
    val batterySaving: Boolean = false
) {
    enum class PointerStyle { DOT, RING, CROSSHAIR }

    companion object {
        const val DEFAULT_IPD_METERS = 0.064f
        const val DEFAULT_FOV_DEGREES = 90f
        const val DEFAULT_DISTORTION_K1 = 0.22f
        const val DEFAULT_DISTORTION_K2 = 0.12f
        const val DEFAULT_CHROMATIC_ABERRATION = 0.35f
        const val DEFAULT_RENDER_SCALE = 1.0f

        const val IPD_MIN = 0.054f
        const val IPD_MAX = 0.074f
        const val FOV_MIN = 70f
        const val FOV_MAX = 110f
    }
}
