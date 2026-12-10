package com.ultimatevr.android.ui

import android.Manifest
import android.annotation.SuppressLint
import android.content.pm.PackageManager
import android.graphics.ImageDecoder
import android.os.Bundle
import android.view.MotionEvent
import android.view.Surface
import android.view.WindowManager
import android.widget.FrameLayout
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.camera.core.CameraSelector
import androidx.camera.core.ImageAnalysis
import androidx.camera.core.Preview
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import com.ultimatevr.android.core.handtracking.VrHandTracker
import com.ultimatevr.android.core.sensors.VrHeadTracker
import com.ultimatevr.android.data.SocialCatalog
import com.ultimatevr.android.data.VrSettingsState
import com.ultimatevr.android.data.WorkspaceRepository
import com.ultimatevr.android.engine.SpatialWebWindow
import com.ultimatevr.android.engine.VrGLSurfaceView
import kotlinx.coroutines.runBlocking
import java.util.concurrent.Executors

class VrActivity : ComponentActivity() {

    private lateinit var headTracker: VrHeadTracker
    private lateinit var vrSurfaceView: VrGLSurfaceView
    private var handTracker: VrHandTracker? = null
    private val cameraExecutor = Executors.newSingleThreadExecutor()

    @SuppressLint("ClickableViewAccessibility")
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        hideSystemBars()

        val repo = WorkspaceRepository(this)
        val initialSettings = runBlocking { repo.loadSettings() }
        val selectedIds = intent.getStringArrayListExtra("SELECTED_PLATFORMS") ?: arrayListOf("youtube")

        headTracker = VrHeadTracker(this).apply {
            isEnabled = initialSettings.gyroEnabled
            sensitivity = initialSettings.gyroSensitivity
            smoothingFactor = initialSettings.motionSmoothing
        }

        vrSurfaceView = VrGLSurfaceView(this, headTracker).apply {
            isStereoscopicVrMode = initialSettings.isVrStereoscopic
            environmentMode = initialSettings.envMode
            fovDegrees = initialSettings.fovDegrees
            ipdMeters = initialSettings.ipdMeters
            brightness = initialSettings.brightness
        }

        // Touch drag fallback & spatial depth control
        var lastX = 0f
        var lastY = 0f
        vrSurfaceView.setOnTouchListener { _, event ->
            when (event.action) {
                MotionEvent.ACTION_DOWN -> {
                    lastX = event.x
                    lastY = event.y
                }
                MotionEvent.ACTION_MOVE -> {
                    val dx = event.x - lastX
                    val dy = event.y - lastY
                    headTracker.manualYawOffset += dx * 0.15f
                    headTracker.manualPitchOffset = (headTracker.manualPitchOffset + dy * 0.15f).coerceIn(-80f, 80f)
                    lastX = event.x
                    lastY = event.y
                }
            }
            true
        }

        // Spawn requested floating social windows in a curved spatial arc
        vrSurfaceView.queueEvent {
            val chosen = SocialCatalog.platforms.filter { selectedIds.contains(it.id) }
            chosen.forEachIndexed { index, item ->
                val texId = vrSurfaceView.createWindowTextureId()
                runOnUiThread {
                    val win = SpatialWebWindow(
                        context = this,
                        id = item.id,
                        title = item.name,
                        initialUrl = item.url,
                        oesTextureId = texId
                    )
                    val offsetAngle = (index - (chosen.size - 1) / 2f)
                    win.posX = offsetAngle * 1.65f
                    win.posZ = -2.3f - kotlin.math.abs(offsetAngle) * 0.25f
                    win.rotationY = -offsetAngle * 18f
                    win.saveAnchor()
                    synchronized(vrSurfaceView.windows) {
                        vrSurfaceView.windows.add(win)
                    }
                }
            }
        }

        if (initialSettings.handTrackingEnabled || initialSettings.envMode == 6) {
            startCameraPipeline(initialSettings.handTrackingEnabled)
        }

        setContent {
            VrOverlayHud(initialSettings)
        }
    }

    @Composable
    private fun VrOverlayHud(initialSettings: VrSettingsState) {
        var hudVisible by remember { mutableStateOf(true) }
        var envMode by remember { mutableIntStateOf(initialSettings.envMode) }
        var isSbs by remember { mutableStateOf(initialSettings.isVrStereoscopic) }
        var depthZ by remember { mutableFloatStateOf(0f) }

        val photoPicker = rememberLauncherForActivityResult(
            ActivityResultContracts.PickVisualMedia()
        ) { uri ->
            uri?.let {
                val src = ImageDecoder.createSource(contentResolver, it)
                val bmp = ImageDecoder.decodeBitmap(src) { decoder, _, _ ->
                    decoder.isMutableRequired = true
                }
                vrSurfaceView.queueEvent {
                    vrSurfaceView.setCustom360Image(bmp)
                }
                envMode = 5
            }
        }

        Box(modifier = Modifier.fillMaxSize()) {
            AndroidView(
                factory = { vrSurfaceView },
                modifier = Modifier.fillMaxSize()
            )

            // Floating Minimalist Control Center Dock
            if (hudVisible) {
                Surface(
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .padding(14.dp),
                    shape = RoundedCornerShape(20.dp),
                    color = Color(0xCC0D131F),
                    border = BorderStroke(1.dp, Color(0x444CC9F0))
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        IconButton(onClick = { headTracker.recenter() }) {
                            Icon(Icons.Default.CenterFocusStrong, "Recenter", tint = Color(0xFF4CC9F0))
                        }
                        IconButton(onClick = {
                            isSbs = !isSbs
                            vrSurfaceView.isStereoscopicVrMode = isSbs
                        }) {
                            Icon(Icons.Default.Visibility, "Toggle SBS", tint = Color.White)
                        }
                        IconButton(onClick = {
                            envMode = (envMode + 1) % 5
                            vrSurfaceView.environmentMode = envMode
                        }) {
                            Icon(Icons.Default.Landscape, "Switch 360 Environment", tint = Color.White)
                        }
                        IconButton(onClick = {
                            photoPicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
                        }) {
                            Icon(Icons.Default.AddPhotoAlternate, "Custom 360 Photo", tint = Color.White)
                        }
                        IconButton(onClick = {
                            depthZ = (depthZ - 0.35f).coerceAtLeast(-2.5f)
                            vrSurfaceView.userDepthZ = depthZ
                        }) {
                            Icon(Icons.Default.ZoomIn, "Move Closer", tint = Color.White)
                        }
                        IconButton(onClick = {
                            depthZ = (depthZ + 0.35f).coerceAtMost(2.5f)
                            vrSurfaceView.userDepthZ = depthZ
                        }) {
                            Icon(Icons.Default.ZoomOut, "Move Back", tint = Color.White)
                        }
                        IconButton(onClick = { hudVisible = false }) {
                            Icon(Icons.Default.VisibilityOff, "Hide HUD", tint = Color(0xFF94A3B8))
                        }
                        IconButton(onClick = { finish() }) {
                            Icon(Icons.Default.Close, "Exit VR", tint = Color(0xFFEF4444))
                        }
                    }
                }
            } else {
                IconButton(
                    onClick = { hudVisible = true },
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .padding(12.dp)
                ) {
                    Icon(Icons.Default.Tune, "Show VR Controls", tint = Color(0x88FFFFFF))
                }
            }
        }
    }

    private fun startCameraPipeline(enableHandTracking: Boolean) {
        if (ContextCompat.checkSelfPermission(this, Manifest.permission.CAMERA) != PackageManager.PERMISSION_GRANTED) {
            return
        }
        if (enableHandTracking) {
            handTracker = VrHandTracker(this) { gesture ->
                if (gesture.isHandDetected && gesture.twoHandScaleDelta != 1.0f) {
                    synchronized(vrSurfaceView.windows) {
                        vrSurfaceView.windows.firstOrNull()?.let { win ->
                            win.baseScale = (win.baseScale * gesture.twoHandScaleDelta).coerceIn(0.5f, 2.5f)
                        }
                    }
                }
            }.apply { isEnabled = true }
        }

        val cameraProviderFuture = ProcessCameraProvider.getInstance(this)
        cameraProviderFuture.addListener({
            val cameraProvider = cameraProviderFuture.get()
            val preview = Preview.Builder().build().also {
                it.setSurfaceProvider { request ->
                    val st = android.graphics.SurfaceTexture(vrSurfaceView.cameraOesTexId)
                    st.setDefaultBufferSize(request.resolution.width, request.resolution.height)
                    val surface = Surface(st)
                    request.provideSurface(surface, cameraExecutor) { surface.release() }
                }
            }

            val analysis = ImageAnalysis.Builder()
                .setBackpressureStrategy(ImageAnalysis.STRATEGY_KEEP_ONLY_LATEST)
                .build().also { imgAnalysis ->
                    imgAnalysis.setAnalyzer(cameraExecutor) { imageProxy ->
                        if (enableHandTracking && handTracker?.isEnabled == true) {
                            val bmp = imageProxy.toBitmap()
                            handTracker?.processCameraFrame(bmp)
                        }
                        imageProxy.close()
                    }
                }

            try {
                cameraProvider.unbindAll()
                cameraProvider.bindToLifecycle(this, CameraSelector.DEFAULT_BACK_CAMERA, preview, analysis)
            } catch (_: Exception) {
            }
        }, ContextCompat.getMainExecutor(this))
    }

    private fun hideSystemBars() {
        WindowCompat.setDecorFitsSystemWindows(window, false)
        val controller = WindowInsetsControllerCompat(window, window.decorView)
        controller.hide(WindowInsetsCompat.Type.systemBars())
        controller.systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
    }

    override fun onResume() {
        super.onResume()
        headTracker.start()
        vrSurfaceView.onResume()
    }

    override fun onPause() {
        super.onPause()
        headTracker.stop()
        vrSurfaceView.onPause()
    }

    override fun onDestroy() {
        super.onDestroy()
        handTracker?.close()
        cameraExecutor.shutdown()
        synchronized(vrSurfaceView.windows) {
            vrSurfaceView.windows.forEach { it.destroy() }
            vrSurfaceView.windows.clear()
        }
    }
}
