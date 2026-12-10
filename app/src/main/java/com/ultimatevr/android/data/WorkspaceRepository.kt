package com.ultimatevr.android.data

import android.content.Context
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.google.gson.Gson
import kotlinx.coroutines.flow.first

private val Context.vrDataStore by preferencesDataStore(name = "ultimate_vr_workspaces")

data class VrSettingsState(
    val isArabic: Boolean = true,
    val envMode: Int = 1,
    val isVrStereoscopic: Boolean = true,
    val gyroEnabled: Boolean = true,
    val gyroSensitivity: Float = 1.0f,
    val motionSmoothing: Float = 0.28f,
    val handTrackingEnabled: Boolean = false,
    val cameraPassthroughEnabled: Boolean = false,
    val fovDegrees: Float = 82f,
    val ipdMeters: Float = 0.064f,
    val brightness: Float = 1.0f,
    val batterySaver: Boolean = false
)

class WorkspaceRepository(private val context: Context) {
    private val gson = Gson()
    private val settingsKey = stringPreferencesKey("vr_settings_json")

    suspend fun saveSettings(state: VrSettingsState) {
        context.vrDataStore.edit { prefs ->
            prefs[settingsKey] = gson.toJson(state)
        }
    }

    suspend fun loadSettings(): VrSettingsState {
        val prefs = context.vrDataStore.data.first()
        val json = prefs[settingsKey] ?: return VrSettingsState()
        return try {
            gson.fromJson(json, VrSettingsState::class.java)
        } catch (_: Exception) {
            VrSettingsState()
        }
    }
}
