package com.nexusvr.app.settings

import android.content.Context
import android.content.SharedPreferences
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.update

/**
 * Single source of truth for persisted VR settings. Backed by SharedPreferences
 * (small, simple key/value data — no need for DataStore/Room at this scale).
 * Exposes a StateFlow so the renderer, the dashboard, and the settings screens
 * all observe the same live state instead of polling or re-reading prefs.
 */
class SettingsRepository private constructor(context: Context) {

    private val prefs: SharedPreferences =
        context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    private val _settings = MutableStateFlow(loadFromPrefs())
    val settings: StateFlow<VRSettings> = _settings

    fun current(): VRSettings = _settings.value

    fun update(transform: (VRSettings) -> VRSettings) {
        _settings.update { transform(it) }
        persist(_settings.value)
    }

    private fun loadFromPrefs(): VRSettings {
        val defaults = VRSettings()
        return VRSettings(
            ipdMeters = prefs.getFloat(KEY_IPD, defaults.ipdMeters),
            fovDegrees = prefs.getFloat(KEY_FOV, defaults.fovDegrees),
            distortionK1 = prefs.getFloat(KEY_DIST_K1, defaults.distortionK1),
            distortionK2 = prefs.getFloat(KEY_DIST_K2, defaults.distortionK2),
            chromaticAberrationStrength = prefs.getFloat(KEY_CHROMA, defaults.chromaticAberrationStrength),
            renderScale = prefs.getFloat(KEY_RENDER_SCALE, defaults.renderScale),
            headTrackingEnabled = prefs.getBoolean(KEY_HEAD_TRACKING_ENABLED, defaults.headTrackingEnabled),
            trackingSensitivity = prefs.getFloat(KEY_SENSITIVITY, defaults.trackingSensitivity),
            trackingSmoothing = prefs.getFloat(KEY_SMOOTHING, defaults.trackingSmoothing),
            pointerEnabled = prefs.getBoolean(KEY_POINTER_ENABLED, defaults.pointerEnabled),
            pointerSizeDp = prefs.getFloat(KEY_POINTER_SIZE, defaults.pointerSizeDp),
            selectionDelayMs = prefs.getLong(KEY_SELECTION_DELAY, defaults.selectionDelayMs),
            pointerStyle = runCatching {
                VRSettings.PointerStyle.valueOf(prefs.getString(KEY_POINTER_STYLE, defaults.pointerStyle.name)!!)
            }.getOrDefault(defaults.pointerStyle),
            environmentId = prefs.getString(KEY_ENVIRONMENT, defaults.environmentId)!!,
            brightness = prefs.getFloat(KEY_BRIGHTNESS, defaults.brightness),
            ambientTint = prefs.getFloat(KEY_AMBIENT_TINT, defaults.ambientTint),
            customPanoramaUri = prefs.getString(KEY_CUSTOM_PANORAMA, null),
            fpsLimit = prefs.getInt(KEY_FPS_LIMIT, defaults.fpsLimit),
            batterySaving = prefs.getBoolean(KEY_BATTERY_SAVING, defaults.batterySaving)
        )
    }

    private fun persist(s: VRSettings) {
        prefs.edit().apply {
            putFloat(KEY_IPD, s.ipdMeters)
            putFloat(KEY_FOV, s.fovDegrees)
            putFloat(KEY_DIST_K1, s.distortionK1)
            putFloat(KEY_DIST_K2, s.distortionK2)
            putFloat(KEY_CHROMA, s.chromaticAberrationStrength)
            putFloat(KEY_RENDER_SCALE, s.renderScale)
            putBoolean(KEY_HEAD_TRACKING_ENABLED, s.headTrackingEnabled)
            putFloat(KEY_SENSITIVITY, s.trackingSensitivity)
            putFloat(KEY_SMOOTHING, s.trackingSmoothing)
            putBoolean(KEY_POINTER_ENABLED, s.pointerEnabled)
            putFloat(KEY_POINTER_SIZE, s.pointerSizeDp)
            putLong(KEY_SELECTION_DELAY, s.selectionDelayMs)
            putString(KEY_POINTER_STYLE, s.pointerStyle.name)
            putString(KEY_ENVIRONMENT, s.environmentId)
            putFloat(KEY_BRIGHTNESS, s.brightness)
            putFloat(KEY_AMBIENT_TINT, s.ambientTint)
            s.customPanoramaUri?.let { putString(KEY_CUSTOM_PANORAMA, it) } ?: remove(KEY_CUSTOM_PANORAMA)
            putInt(KEY_FPS_LIMIT, s.fpsLimit)
            putBoolean(KEY_BATTERY_SAVING, s.batterySaving)
            apply()
        }
    }

    companion object {
        private const val PREFS_NAME = "nexus_vr_settings"
        private const val KEY_IPD = "ipd_meters"
        private const val KEY_FOV = "fov_degrees"
        private const val KEY_DIST_K1 = "distortion_k1"
        private const val KEY_DIST_K2 = "distortion_k2"
        private const val KEY_CHROMA = "chromatic_aberration"
        private const val KEY_RENDER_SCALE = "render_scale"
        private const val KEY_HEAD_TRACKING_ENABLED = "head_tracking_enabled"
        private const val KEY_SENSITIVITY = "tracking_sensitivity"
        private const val KEY_SMOOTHING = "tracking_smoothing"
        private const val KEY_POINTER_ENABLED = "pointer_enabled"
        private const val KEY_POINTER_SIZE = "pointer_size_dp"
        private const val KEY_SELECTION_DELAY = "selection_delay_ms"
        private const val KEY_POINTER_STYLE = "pointer_style"
        private const val KEY_ENVIRONMENT = "environment_id"
        private const val KEY_BRIGHTNESS = "brightness"
        private const val KEY_AMBIENT_TINT = "ambient_tint"
        private const val KEY_CUSTOM_PANORAMA = "custom_panorama_uri"
        private const val KEY_FPS_LIMIT = "fps_limit"
        private const val KEY_BATTERY_SAVING = "battery_saving"

        @Volatile private var instance: SettingsRepository? = null

        fun getInstance(context: Context): SettingsRepository =
            instance ?: synchronized(this) {
                instance ?: SettingsRepository(context).also { instance = it }
            }
    }
}
