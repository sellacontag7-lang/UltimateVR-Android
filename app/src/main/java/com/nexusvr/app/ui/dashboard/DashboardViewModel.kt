package com.nexusvr.app.ui.dashboard

import android.app.Application
import android.content.Intent
import android.content.IntentFilter
import android.os.BatteryManager
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.MutableLiveData
import androidx.lifecycle.LiveData
import com.nexusvr.app.settings.SettingsRepository
import com.nexusvr.app.vr.environment.EnvironmentCatalog
import com.nexusvr.app.vr.tracking.SensorStatus

class DashboardViewModel(application: Application) : AndroidViewModel(application) {

    private val settingsRepo = SettingsRepository.getInstance(application)
    val sensorStatus: SensorStatus = SensorStatus.query(application)

    private val _batteryPercent = MutableLiveData<Int>()
    val batteryPercent: LiveData<Int> = _batteryPercent

    private val _currentEnvironmentName = MutableLiveData<String>()
    val currentEnvironmentName: LiveData<String> = _currentEnvironmentName

    init {
        refreshBattery()
        refreshEnvironmentName()
    }

    fun refreshBattery() {
        val app = getApplication<Application>()
        val intent = app.registerReceiver(null, IntentFilter(Intent.ACTION_BATTERY_CHANGED))
        val level = intent?.getIntExtra(BatteryManager.EXTRA_LEVEL, -1) ?: -1
        val scale = intent?.getIntExtra(BatteryManager.EXTRA_SCALE, -1) ?: -1
        _batteryPercent.value = if (level >= 0 && scale > 0) (level * 100 / scale) else -1
    }

    fun refreshEnvironmentName() {
        val id = settingsRepo.current().environmentId
        _currentEnvironmentName.value = if (id.startsWith("custom:")) {
            "Custom Photo"
        } else {
            EnvironmentCatalog.byId(id).displayName
        }
    }
}
