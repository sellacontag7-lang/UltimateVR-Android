package com.nexusvr.app.vr.render

import android.content.Context
import android.graphics.Bitmap
import android.opengl.GLES20
import android.opengl.GLSurfaceView
import android.opengl.Matrix
import com.nexusvr.app.settings.VRSettings
import com.nexusvr.app.vr.environment.Environment
import com.nexusvr.app.vr.environment.EnvironmentCatalog
import com.nexusvr.app.vr.pointer.GazeSelectionManager
import com.nexusvr.app.vr.tracking.HeadTracker
import javax.microedition.khronos.egl.EGLConfig
import javax.microedition.khronos.opengles.GL10

/**
 * Owns the whole per-frame pipeline: head tracking update -> render each eye's
 * scene into its own offscreen texture -> composite both through the lens
 * distortion pass -> overlay the gaze reticle. One instance per VRActivity.
 */
class VRRenderer(
    private val context: Context,
    private val headTracker: HeadTracker,
    private val gazeSelection: GazeSelectionManager
) : GLSurfaceView.Renderer {

    interface Listener {
        fun onFpsUpdated(fps: Float)
    }
    var listener: Listener? = null

    @Volatile var settings: VRSettings = VRSettings()
    @Volatile private var currentEnvironment: Environment = EnvironmentCatalog.DARK_ROOM
    @Volatile private var pendingPanorama: Bitmap? = null

    private val leftEyeFb = EyeFramebuffer()
    private val rightEyeFb = EyeFramebuffer()
    private val distortionRenderer = DistortionRenderer()
    private val skyboxRenderer = SkyboxRenderer()
    private val gazePointerRenderer = GazePointerRenderer()
    private val worldMarkerRenderer = WorldMarkerRenderer()

    @Volatile private var markers: List<WorldMarker> = emptyList()
    fun setMarkers(newMarkers: List<WorldMarker>) { markers = newMarkers }

    private var screenWidth = 0
    private var screenHeight = 0

    private val projectionMatrix = FloatArray(16)
    private val eyeTranslation = FloatArray(16)
    private val viewMatrix = FloatArray(16)
    private val mvpMatrix = FloatArray(16)

    // FPS bookkeeping
    private var frameCount = 0
    private var fpsWindowStartNs = 0L

    fun setEnvironment(env: Environment) {
        currentEnvironment = env
    }

    /** Must be followed by the GLSurfaceView queuing this on the GL thread (see VRActivity). */
    fun setPanoramaBitmap(bitmap: Bitmap) {
        pendingPanorama = bitmap
    }

    fun recenter() = headTracker.recenter()

    override fun onSurfaceCreated(gl: GL10?, config: EGLConfig?) {
        GLES20.glClearColor(0f, 0f, 0f, 1f)
        GLES20.glEnable(GLES20.GL_DEPTH_TEST)
        GLES20.glEnable(GLES20.GL_CULL_FACE)
        GLES20.glCullFace(GLES20.GL_BACK)

        distortionRenderer.init()
        skyboxRenderer.init()
        gazePointerRenderer.init()
        worldMarkerRenderer.init()

        fpsWindowStartNs = System.nanoTime()
    }

    override fun onSurfaceChanged(gl: GL10?, width: Int, height: Int) {
        screenWidth = width
        screenHeight = height
        resizeEyeBuffers()
    }

    private fun resizeEyeBuffers() {
        if (screenWidth == 0 || screenHeight == 0) return
        val eyeW = (screenWidth / 2 * settings.renderScale).toInt().coerceAtLeast(1)
        val eyeH = (screenHeight * settings.renderScale).toInt().coerceAtLeast(1)
        leftEyeFb.ensureSize(eyeW, eyeH)
        rightEyeFb.ensureSize(eyeW, eyeH)
    }

    override fun onDrawFrame(gl: GL10?) {
        // Render scale may have changed since the last frame (settings screen is live).
        val desiredEyeW = (screenWidth / 2 * settings.renderScale).toInt().coerceAtLeast(1)
        if (desiredEyeW != leftEyeFb.width) resizeEyeBuffers()

        pendingPanorama?.let {
            skyboxRenderer.setPanoramaBitmap(it)
            pendingPanorama = null
        }

        headTracker.update()
        val forward = headTracker.getForwardVector()
        gazeSelection.selectionDelayMs = settings.selectionDelayMs
        gazeSelection.enabled = settings.pointerEnabled
        val dwellProgress = gazeSelection.update(forward, System.currentTimeMillis())

        renderEye(leftEyeFb, eyeSign = -1f)
        renderEye(rightEyeFb, eyeSign = 1f)

        // Composite both eyes to the real screen through the distortion pass.
        GLES20.glBindFramebuffer(GLES20.GL_FRAMEBUFFER, 0)
        GLES20.glViewport(0, 0, screenWidth, screenHeight)
        GLES20.glClear(GLES20.GL_COLOR_BUFFER_BIT or GLES20.GL_DEPTH_BUFFER_BIT)

        val halfWidth = screenWidth / 2
        distortionRenderer.draw(
            leftEyeFb.texture, 0, 0, halfWidth, screenHeight,
            settings.distortionK1, settings.distortionK2, settings.chromaticAberrationStrength
        )
        distortionRenderer.draw(
            rightEyeFb.texture, halfWidth, 0, screenWidth - halfWidth, screenHeight,
            settings.distortionK1, settings.distortionK2, settings.chromaticAberrationStrength
        )

        if (settings.pointerEnabled) {
            val sizePx = settings.pointerSizeDp * (context.resources.displayMetrics.density)
            gazePointerRenderer.draw(0, 0, halfWidth, screenHeight, sizePx, settings.pointerStyle, dwellProgress)
            gazePointerRenderer.draw(halfWidth, 0, screenWidth - halfWidth, screenHeight, sizePx, settings.pointerStyle, dwellProgress)
        }

        trackFps()
    }

    private fun renderEye(fb: EyeFramebuffer, eyeSign: Float) {
        fb.bindForDrawing()
        GLES20.glClearColor(0f, 0f, 0f, 1f)
        GLES20.glClear(GLES20.GL_COLOR_BUFFER_BIT or GLES20.GL_DEPTH_BUFFER_BIT)

        val aspect = fb.width.toFloat() / fb.height.toFloat()
        Matrix.perspectiveM(projectionMatrix, 0, settings.fovDegrees, aspect, NEAR_PLANE, FAR_PLANE)

        Matrix.setIdentityM(eyeTranslation, 0)
        Matrix.translateM(eyeTranslation, 0, eyeSign * (settings.ipdMeters / 2f), 0f, 0f)

        val headRotation = headTracker.getViewRotationMatrix()
        Matrix.multiplyMM(viewMatrix, 0, eyeTranslation, 0, headRotation, 0)
        Matrix.multiplyMM(mvpMatrix, 0, projectionMatrix, 0, viewMatrix, 0)

        skyboxRenderer.draw(currentEnvironment, mvpMatrix, settings.brightness, settings.ambientTint)

        if (markers.isNotEmpty()) {
            GLES20.glClear(GLES20.GL_DEPTH_BUFFER_BIT) // markers render on top of the infinite skybox
            worldMarkerRenderer.draw(markers, mvpMatrix)
        }
    }

    private fun trackFps() {
        frameCount++
        val now = System.nanoTime()
        val elapsedNs = now - fpsWindowStartNs
        if (elapsedNs >= 1_000_000_000L) {
            val fps = frameCount * 1_000_000_000f / elapsedNs
            listener?.onFpsUpdated(fps)
            frameCount = 0
            fpsWindowStartNs = now
        }
    }

    fun release() {
        leftEyeFb.release()
        rightEyeFb.release()
        distortionRenderer.release()
        skyboxRenderer.release()
        gazePointerRenderer.release()
        worldMarkerRenderer.release()
    }

    companion object {
        private const val NEAR_PLANE = 0.1f
        private const val FAR_PLANE = 100f
    }
}
