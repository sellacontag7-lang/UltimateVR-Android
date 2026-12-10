package com.nexusvr.app.ui.settings

import android.os.Bundle
import android.widget.SeekBar
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity
import com.nexusvr.app.databinding.ActivitySettingsBinding
import com.nexusvr.app.settings.SettingsRepository
import com.nexusvr.app.settings.VRSettings

/**
 * All sliders write straight through to SettingsRepository on every change —
 * VRRenderer observes the same StateFlow, so adjustments apply live if a VR
 * session is already running in the background, and persist automatically.
 */
class SettingsActivity : AppCompatActivity() {

    private lateinit var binding: ActivitySettingsBinding
    private lateinit var settingsRepo: SettingsRepository
    private var isLoadingInitialState = true

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        binding = ActivitySettingsBinding.inflate(layoutInflater)
        setContentView(binding.root)
        settingsRepo = SettingsRepository.getInstance(this)

        loadCurrentValues(settingsRepo.current())
        wireListeners()
        isLoadingInitialState = false
    }

    private fun loadCurrentValues(s: VRSettings) {
        binding.headTrackingSwitch.isChecked = s.headTrackingEnabled
        binding.sensitivitySeekBar.progress = sensitivityToProgress(s.trackingSensitivity)
        binding.smoothingSeekBar.progress = (s.trackingSmoothing * 100).toInt()

        binding.pointerSwitch.isChecked = s.pointerEnabled
        binding.pointerSizeSeekBar.progress = s.pointerSizeDp.toInt()
        binding.selectionDelaySeekBar.progress = s.selectionDelayMs.toInt()

        binding.ipdSeekBar.progress = rangeToProgress(s.ipdMeters, VRSettings.IPD_MIN, VRSettings.IPD_MAX)
        binding.fovSeekBar.progress = rangeToProgress(s.fovDegrees, VRSettings.FOV_MIN, VRSettings.FOV_MAX)
        binding.distortionSeekBar.progress = (s.distortionK1 / MAX_DISTORTION_K1 * 100).toInt()
        binding.brightnessSeekBar.progress = rangeToProgress(s.brightness, BRIGHTNESS_MIN, BRIGHTNESS_MAX)
        binding.renderQualitySeekBar.progress = rangeToProgress(s.renderScale, RENDER_SCALE_MIN, RENDER_SCALE_MAX)
    }

    private fun wireListeners() {
        binding.headTrackingSwitch.setOnCheckedChangeListener { _, checked ->
            if (!isLoadingInitialState) settingsRepo.update { it.copy(headTrackingEnabled = checked) }
        }
        binding.pointerSwitch.setOnCheckedChangeListener { _, checked ->
            if (!isLoadingInitialState) settingsRepo.update { it.copy(pointerEnabled = checked) }
        }

        binding.sensitivitySeekBar.onChange { progress ->
            settingsRepo.update { it.copy(trackingSensitivity = progressToSensitivity(progress)) }
        }
        binding.smoothingSeekBar.onChange { progress ->
            settingsRepo.update { it.copy(trackingSmoothing = progress / 100f) }
        }
        binding.pointerSizeSeekBar.onChange { progress ->
            settingsRepo.update { it.copy(pointerSizeDp = progress.coerceAtLeast(4).toFloat()) }
        }
        binding.selectionDelaySeekBar.onChange { progress ->
            settingsRepo.update { it.copy(selectionDelayMs = progress.coerceAtLeast(200).toLong()) }
        }
        binding.ipdSeekBar.onChange { progress ->
            settingsRepo.update { it.copy(ipdMeters = progressToRange(progress, VRSettings.IPD_MIN, VRSettings.IPD_MAX)) }
        }
        binding.fovSeekBar.onChange { progress ->
            settingsRepo.update { it.copy(fovDegrees = progressToRange(progress, VRSettings.FOV_MIN, VRSettings.FOV_MAX)) }
        }
        binding.distortionSeekBar.onChange { progress ->
            val k1 = (progress / 100f) * MAX_DISTORTION_K1
            settingsRepo.update { it.copy(distortionK1 = k1, distortionK2 = k1 * 0.55f) }
        }
        binding.brightnessSeekBar.onChange { progress ->
            settingsRepo.update { it.copy(brightness = progressToRange(progress, BRIGHTNESS_MIN, BRIGHTNESS_MAX)) }
        }
        binding.renderQualitySeekBar.onChange { progress ->
            settingsRepo.update { it.copy(renderScale = progressToRange(progress, RENDER_SCALE_MIN, RENDER_SCALE_MAX)) }
        }

        binding.recenterInfoButton.setOnClickListener {
            Toast.makeText(this, "Tap anywhere inside VR to recenter", Toast.LENGTH_SHORT).show()
        }
    }

    private fun SeekBar.onChange(action: (Int) -> Unit) {
        setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
            override fun onProgressChanged(seekBar: SeekBar?, progress: Int, fromUser: Boolean) {
                if (fromUser) action(progress)
            }
            override fun onStartTrackingTouch(seekBar: SeekBar?) {}
            override fun onStopTrackingTouch(seekBar: SeekBar?) {}
        })
    }

    private fun rangeToProgress(value: Float, min: Float, max: Float): Int =
        (((value - min) / (max - min)) * 100).toInt().coerceIn(0, 100)

    private fun progressToRange(progress: Int, min: Float, max: Float): Float =
        min + (progress / 100f) * (max - min)

    private fun sensitivityToProgress(sensitivity: Float): Int =
        (((sensitivity - 0.5f) / 1.5f) * 150).toInt().coerceIn(0, 150)

    private fun progressToSensitivity(progress: Int): Float =
        0.5f + (progress / 150f) * 1.5f

    companion object {
        private const val MAX_DISTORTION_K1 = 0.5f
        private const val BRIGHTNESS_MIN = 0.2f
        private const val BRIGHTNESS_MAX = 1.5f
        private const val RENDER_SCALE_MIN = 0.5f
        private const val RENDER_SCALE_MAX = 1.0f
    }
}
