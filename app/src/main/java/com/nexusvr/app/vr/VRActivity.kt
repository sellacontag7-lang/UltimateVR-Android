package com.nexusvr.app.vr

import android.content.Context
import android.net.Uri
import android.opengl.GLSurfaceView
import android.os.Build
import android.os.Bundle
import android.view.GestureDetector
import android.view.MotionEvent
import android.view.Surface
import android.view.View
import android.view.WindowInsets
import android.view.WindowInsetsController
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AppCompatActivity
import androidx.lifecycle.lifecycleScope
import com.nexusvr.app.settings.SettingsRepository
import com.nexusvr.app.vr.environment.EnvironmentCatalog
import com.nexusvr.app.vr.environment.EnvironmentRepository
import com.nexusvr.app.vr.pointer.GazeSelectionManager
import com.nexusvr.app.vr.pointer.GazeTarget
import com.nexusvr.app.vr.render.VRRenderer
import com.nexusvr.app.vr.render.WorldMarker
import com.nexusvr.app.vr.tracking.HeadTracker
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlin.math.cos
import kotlin.math.sin

class VRActivity : AppCompatActivity() {

    private lateinit var glSurfaceView: GLSurfaceView
    private lateinit var headTracker: HeadTracker
    private lateinit var renderer: VRRenderer
    private lateinit var gazeSelection: GazeSelectionManager
    private lateinit var settingsRepo: SettingsRepository
    private lateinit var environmentRepo: EnvironmentRepository
    private lateinit var gestureDetector: GestureDetector

    private val pickPanorama = registerForActivityResult(ActivityResultContracts.GetContent()) { uri: Uri? ->
        uri?.let { importPanorama(it) }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        applyImmersiveMode()

        settingsRepo = SettingsRepository.getInstance(this)
        environmentRepo = EnvironmentRepository(this)
        headTracker = HeadTracker(this)
        headTracker.setDisplayRotationProvider { currentDisplayRotation() }
        gazeSelection = GazeSelectionManager()

        renderer = VRRenderer(this, headTracker, gazeSelection)
        val initialSettings = settingsRepo.current()
        renderer.settings = initialSettings
        renderer.setEnvironment(environmentRepo.resolve(initialSettings.environmentId))
        initialSettings.customPanoramaUri?.let { savedUri ->
            if (initialSettings.environmentId.startsWith("custom:")) {
                decodeAndUploadPanorama(Uri.parse(savedUri), persist = false)
            }
        }

        glSurfaceView = GLSurfaceView(this).apply {
            setEGLContextClientVersion(2)
            setRenderer(renderer)
            renderMode = GLSurfaceView.RENDERMODE_CONTINUOUSLY
        }
        setContentView(glSurfaceView)

        gestureDetector = GestureDetector(this, object : GestureDetector.SimpleOnGestureListener() {
            override fun onSingleTapUp(e: MotionEvent): Boolean {
                renderer.recenter()
                return true
            }
        })

        setupGazeMenu()

        lifecycleScope.launch {
            settingsRepo.settings.collect { s ->
                renderer.settings = s
                headTracker.sensitivity = s.trackingSensitivity
                headTracker.smoothing = s.trackingSmoothing
                headTracker.enabled = s.headTrackingEnabled
            }
        }
    }

    /** Builds the ring of gaze-selectable environment markers + recenter/exit targets. */
    private fun setupGazeMenu() {
        val radius = 3f
        val environments = EnvironmentCatalog.ALL_BUILTIN
        val targets = mutableListOf<GazeTarget>()
        val markers = mutableListOf<WorldMarker>()

        environments.forEachIndexed { index, env ->
            val angle = (index.toFloat() / environments.size) * 2f * Math.PI.toFloat()
            val pos = floatArrayOf(radius * sin(angle), 0f, -radius * cos(angle))
            val color = colorForEnvironment(env.id)
            targets += GazeTarget(id = env.id, position = pos, radius = 0.5f) {
                settingsRepo.update { it.copy(environmentId = env.id) }
                renderer.setEnvironment(env)
            }
            markers += WorldMarker(position = pos, color = color)
        }

        // Exit target, placed directly "behind" the ring start so it's easy to find.
        val exitPos = floatArrayOf(0f, 1.2f, -radius)
        targets += GazeTarget(id = "exit", position = exitPos, radius = 0.4f) {
            finish()
        }
        markers += WorldMarker(position = exitPos, color = floatArrayOf(1f, 0.3f, 0.4f))

        gazeSelection.setTargets(targets)
        renderer.setMarkers(markers)
    }

    private fun colorForEnvironment(id: String): FloatArray = when (id) {
        "dark_room" -> floatArrayOf(0.4f, 0.4f, 0.45f)
        "minimalist_studio" -> floatArrayOf(0.85f, 0.85f, 0.85f)
        "space" -> floatArrayOf(0.5f, 0.3f, 0.9f)
        "ocean" -> floatArrayOf(0.2f, 0.6f, 0.9f)
        "mountain" -> floatArrayOf(0.6f, 0.8f, 0.5f)
        else -> floatArrayOf(0.7f, 0.7f, 0.7f)
    }

    /** Launches the system photo picker and, once chosen, decodes + uploads the panorama. */
    fun importPanoramaPhoto() {
        pickPanorama.launch("image/*")
    }

    private fun importPanorama(uri: Uri) = decodeAndUploadPanorama(uri, persist = true)

    private fun decodeAndUploadPanorama(uri: Uri, persist: Boolean) {
        lifecycleScope.launch {
            val bitmap = withContext(Dispatchers.IO) { environmentRepo.decodePanorama(uri) }
            if (bitmap != null) {
                renderer.setPanoramaBitmap(bitmap)
                val custom = EnvironmentCatalog.customPanorama(uri.toString())
                renderer.setEnvironment(custom)
                if (persist) {
                    settingsRepo.update { it.copy(environmentId = custom.id, customPanoramaUri = uri.toString()) }
                }
            }
        }
    }

    override fun onTouchEvent(event: MotionEvent): Boolean {
        gestureDetector.onTouchEvent(event)
        return super.onTouchEvent(event)
    }

    override fun onResume() {
        super.onResume()
        glSurfaceView.onResume()
        headTracker.start()
    }

    override fun onPause() {
        headTracker.stop()
        glSurfaceView.onPause()
        super.onPause()
    }

    override fun onDestroy() {
        super.onDestroy()
        renderer.release()
    }

    private fun currentDisplayRotation(): Int {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            display?.rotation ?: Surface.ROTATION_0
        } else {
            @Suppress("DEPRECATION")
            (getSystemService(Context.WINDOW_SERVICE) as android.view.WindowManager).defaultDisplay.rotation
        }
    }

    private fun applyImmersiveMode() {
        window.decorView.systemUiVisibility = (
            View.SYSTEM_UI_FLAG_LAYOUT_STABLE
                or View.SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION
                or View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN
                or View.SYSTEM_UI_FLAG_HIDE_NAVIGATION
                or View.SYSTEM_UI_FLAG_FULLSCREEN
                or View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY
            )
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            window.insetsController?.let {
                it.hide(WindowInsets.Type.statusBars() or WindowInsets.Type.navigationBars())
                it.systemBarsBehavior = WindowInsetsController.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
            }
        }
    }
}
