package com.nexusvr.app

import android.content.Intent
import android.net.Uri
import android.os.Bundle
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.appcompat.app.AppCompatActivity
import com.nexusvr.app.databinding.ActivityMainBinding
import com.nexusvr.app.settings.SettingsRepository
import com.nexusvr.app.ui.dashboard.DashboardViewModel
import com.nexusvr.app.ui.settings.SettingsActivity
import com.nexusvr.app.vr.VRActivity
import com.nexusvr.app.vr.environment.EnvironmentCatalog
import com.nexusvr.app.vr.tracking.SensorStatus

class MainActivity : AppCompatActivity() {

    private lateinit var binding: ActivityMainBinding
    private val viewModel: DashboardViewModel by viewModels()
    private lateinit var settingsRepo: SettingsRepository

    private val pickPanorama = registerForActivityResult(ActivityResultContracts.GetContent()) { uri: Uri? ->
        uri?.let {
            val custom = EnvironmentCatalog.customPanorama(it.toString())
            settingsRepo.update { s -> s.copy(environmentId = custom.id, customPanoramaUri = it.toString()) }
            viewModel.refreshEnvironmentName()
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        binding = ActivityMainBinding.inflate(layoutInflater)
        setContentView(binding.root)
        settingsRepo = SettingsRepository.getInstance(this)

        binding.enterVrButton.setOnClickListener {
            startActivity(Intent(this, VRActivity::class.java))
        }
        binding.settingsButton.setOnClickListener {
            startActivity(Intent(this, SettingsActivity::class.java))
        }
        binding.importPhotoButton.setOnClickListener {
            pickPanorama.launch("image/*")
        }

        bindStatus()
    }

    override fun onResume() {
        super.onResume()
        viewModel.refreshBattery()
        viewModel.refreshEnvironmentName()
    }

    private fun bindStatus() {
        val status = viewModel.sensorStatus
        binding.trackingStatusText.text = if (status.canTrack) {
            getString(R.string.tracking_ok) + " (" + sourceLabel(status) + ")"
        } else {
            getString(R.string.tracking_unavailable)
        }

        viewModel.batteryPercent.observe(this) { pct ->
            binding.batteryStatusText.text = if (pct >= 0) "Battery: $pct%" else "Battery: unavailable"
        }
        viewModel.currentEnvironmentName.observe(this) { name ->
            binding.currentEnvironmentText.text = "Environment: $name"
        }
    }

    private fun sourceLabel(status: SensorStatus): String = when (status.activeSource) {
        SensorStatus.TrackingSource.ROTATION_VECTOR -> "full 9-axis"
        SensorStatus.TrackingSource.GAME_ROTATION_VECTOR -> "6-axis, no compass"
        SensorStatus.TrackingSource.NONE -> "none"
    }
}
