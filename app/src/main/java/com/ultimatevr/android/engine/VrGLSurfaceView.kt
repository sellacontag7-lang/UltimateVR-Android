package com.ultimatevr.android.engine

import android.content.Context
import android.graphics.Bitmap
import android.opengl.GLES11Ext
import android.opengl.GLES30
import android.opengl.GLSurfaceView
import android.opengl.GLUtils
import android.opengl.Matrix
import com.ultimatevr.android.core.sensors.VrHeadTracker
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.nio.FloatBuffer
import javax.microedition.khronos.egl.EGLConfig
import javax.microedition.khronos.opengles.GL10
import kotlin.math.cos
import kotlin.math.sin

class VrGLSurfaceView(
    context: Context,
    private val headTracker: VrHeadTracker
) : GLSurfaceView(context) {

    var isStereoscopicVrMode: Boolean = true
    var environmentMode: Int = 1 // 0: Black, 1: Penthouse, 2: Space, 3: Alpine, 4: City, 5: Custom360, 6: Passthrough
    var brightness: Float = 1.0f
    var fovDegrees: Float = 82f
    var ipdMeters: Float = 0.064f
    var userDepthZ: Float = 0f

    val windows = mutableListOf<SpatialWebWindow>()
    private var pendingCustom360Bitmap: Bitmap? = null
    private var custom360TexId: Int = 0
    var cameraOesTexId: Int = 0
        private set

    private val renderer = PhotorealisticVrRenderer()

    init {
        setEGLContextClientVersion(3)
        setEGLConfigChooser(8, 8, 8, 8, 16, 0)
        setRenderer(renderer)
        renderMode = RENDERMODE_CONTINUOUSLY
    }

    fun setCustom360Image(bitmap: Bitmap) {
        pendingCustom360Bitmap = bitmap
        environmentMode = 5
    }

    fun createWindowTextureId(): Int {
        val tex = IntArray(1)
        GLES30.glGenTextures(1, tex, 0)
        GLES30.glBindTexture(GLES11Ext.GL_TEXTURE_EXTERNAL_OES, tex[0])
        GLES30.glTexParameteri(GLES11Ext.GL_TEXTURE_EXTERNAL_OES, GLES30.GL_TEXTURE_MIN_FILTER, GLES30.GL_LINEAR)
        GLES30.glTexParameteri(GLES11Ext.GL_TEXTURE_EXTERNAL_OES, GLES30.GL_TEXTURE_MAG_FILTER, GLES30.GL_LINEAR)
        GLES30.glTexParameteri(GLES11Ext.GL_TEXTURE_EXTERNAL_OES, GLES30.GL_TEXTURE_WRAP_S, GLES30.GL_CLAMP_TO_EDGE)
        GLES30.glTexParameteri(GLES11Ext.GL_TEXTURE_EXTERNAL_OES, GLES30.GL_TEXTURE_WRAP_T, GLES30.GL_CLAMP_TO_EDGE)
        return tex[0]
    }

    private inner class PhotorealisticVrRenderer : Renderer {
        private var envProgram = 0
        private var winProgram = 0
        private var sphereVao = 0
        private var sphereVertexCount = 0
        private var quadVao = 0
        private var surfaceWidth = 1920
        private var surfaceHeight = 1080
        private val startTime = System.nanoTime()

        override fun onSurfaceCreated(gl: GL10?, config: EGLConfig?) {
            GLES30.glClearColor(0f, 0f, 0f, 1f)
            GLES30.glEnable(GLES30.GL_BLEND)
            GLES30.glBlendFunc(GLES30.GL_SRC_ALPHA, GLES30.GL_ONE_MINUS_SRC_ALPHA)

            envProgram = linkProgram(PhotorealisticShaders.ENV_VERTEX_SHADER, PhotorealisticShaders.ENV_FRAGMENT_SHADER)
            winProgram = linkProgram(PhotorealisticShaders.WINDOW_VERTEX_SHADER, PhotorealisticShaders.WINDOW_FRAGMENT_SHADER)

            // Generate Camera OES Texture
            val camTex = IntArray(1)
            GLES30.glGenTextures(1, camTex, 0)
            cameraOesTexId = camTex[0]
            GLES30.glBindTexture(GLES11Ext.GL_TEXTURE_EXTERNAL_OES, cameraOesTexId)
            GLES30.glTexParameteri(GLES11Ext.GL_TEXTURE_EXTERNAL_OES, GLES30.GL_TEXTURE_MIN_FILTER, GLES30.GL_LINEAR)
            GLES30.glTexParameteri(GLES11Ext.GL_TEXTURE_EXTERNAL_OES, GLES30.GL_TEXTURE_MAG_FILTER, GLES30.GL_LINEAR)

            // Generate Custom 360 Texture
            val cTex = IntArray(1)
            GLES30.glGenTextures(1, cTex, 0)
            custom360TexId = cTex[0]

            buildSphereGeometry()
            buildWindowQuadGeometry()
        }

        override fun onSurfaceChanged(gl: GL10?, width: Int, height: Int) {
            surfaceWidth = width.coerceAtLeast(1)
            surfaceHeight = height.coerceAtLeast(1)
        }

        override fun onDrawFrame(gl: GL10?) {
            GLES30.glClear(GLES30.GL_COLOR_BUFFER_BIT or GLES30.GL_DEPTH_BUFFER_BIT)

            pendingCustom360Bitmap?.let { bmp ->
                GLES30.glBindTexture(GLES30.GL_TEXTURE_2D, custom360TexId)
                GLES30.glTexParameteri(GLES30.GL_TEXTURE_2D, GLES30.GL_TEXTURE_MIN_FILTER, GLES30.GL_LINEAR)
                GLES30.glTexParameteri(GLES30.GL_TEXTURE_2D, GLES30.GL_TEXTURE_MAG_FILTER, GLES30.GL_LINEAR)
                GLUtils.texImage2D(GLES30.GL_TEXTURE_2D, 0, bmp, 0)
                pendingCustom360Bitmap = null
            }

            synchronized(windows) {
                windows.forEach {
                    it.updateSpatialPhysics(userDepthZ)
                    it.renderWebViewToTexture()
                }
            }

            val headMat = headTracker.getHeadViewMatrix()
            val elapsedSec = (System.nanoTime() - startTime) / 1_000_000_000f

            if (isStereoscopicVrMode) {
                val halfW = surfaceWidth / 2
                // Left Eye
                GLES30.glViewport(0, 0, halfW, surfaceHeight)
                renderEye(-ipdMeters * 0.5f, halfW.toFloat() / surfaceHeight, headMat, elapsedSec)
                // Right Eye
                GLES30.glViewport(halfW, 0, halfW, surfaceHeight)
                renderEye(ipdMeters * 0.5f, halfW.toFloat() / surfaceHeight, headMat, elapsedSec)
            } else {
                GLES30.glViewport(0, 0, surfaceWidth, surfaceHeight)
                renderEye(0f, surfaceWidth.toFloat() / surfaceHeight, headMat, elapsedSec)
            }
        }

        private fun renderEye(eyeOffsetX: Float, aspect: Float, headMat: FloatArray, timeSec: Float) {
            val proj = FloatArray(16)
            Matrix.perspectiveM(proj, 0, fovDegrees.coerceIn(55f, 115f), aspect, 0.1f, 100f)

            val view = FloatArray(16)
            Matrix.setIdentityM(view, 0)
            Matrix.translateM(view, 0, -eyeOffsetX, 0f, -userDepthZ)
            Matrix.multiplyMM(view, 0, view, 0, headMat, 0)

            val viewProj = FloatArray(16)
            Matrix.multiplyMM(viewProj, 0, proj, 0, view, 0)

            // 1. Render Photorealistic Environment Sphere
            GLES30.glDepthMask(false)
            GLES30.glUseProgram(envProgram)
            GLES30.glUniformMatrix4fv(GLES30.glGetUniformLocation(envProgram, "uViewProjMatrix"), 1, false, viewProj, 0)
            GLES30.glUniform1i(GLES30.glGetUniformLocation(envProgram, "uEnvMode"), environmentMode)
            GLES30.glUniform1f(GLES30.glGetUniformLocation(envProgram, "uTime"), timeSec)
            GLES30.glUniform1f(GLES30.glGetUniformLocation(envProgram, "uBrightness"), brightness)
            GLES30.glUniform2f(GLES30.glGetUniformLocation(envProgram, "uScreenResolution"), surfaceWidth.toFloat(), surfaceHeight.toFloat())

            GLES30.glActiveTexture(GLES30.GL_TEXTURE0)
            GLES30.glBindTexture(GLES30.GL_TEXTURE_2D, custom360TexId)
            GLES30.glUniform1i(GLES30.glGetUniformLocation(envProgram, "uCustom360Tex"), 0)

            GLES30.glActiveTexture(GLES30.GL_TEXTURE1)
            GLES30.glBindTexture(GLES11Ext.GL_TEXTURE_EXTERNAL_OES, cameraOesTexId)
            GLES30.glUniform1i(GLES30.glGetUniformLocation(envProgram, "uCameraTex"), 1)

            GLES30.glBindVertexArray(sphereVao)
            GLES30.glDrawArrays(GLES30.GL_TRIANGLES, 0, sphereVertexCount)
            GLES30.glDepthMask(true)

            // 2. Render Floating Spatial Glass Windows (Back-to-Front Sorted)
            GLES30.glUseProgram(winProgram)
            GLES30.glBindVertexArray(quadVao)
            synchronized(windows) {
                val sorted = windows.filter { it.isVisibleInFrustum }.sortedBy { it.posZ }
                for (win in sorted) {
                    val model = FloatArray(16)
                    Matrix.setIdentityM(model, 0)
                    Matrix.translateM(model, 0, win.posX, win.posY, win.posZ)
                    Matrix.rotateM(model, 0, win.rotationY, 0f, 1f, 0f)
                    val wAspect = win.widthPx.toFloat() / win.heightPx.toFloat()
                    Matrix.scaleM(model, 0, win.currentComputedScale * wAspect, win.currentComputedScale, 1f)

                    val mvp = FloatArray(16)
                    Matrix.multiplyMM(mvp, 0, viewProj, 0, model, 0)

                    GLES30.glUniformMatrix4fv(GLES30.glGetUniformLocation(winProgram, "uMVPMatrix"), 1, false, mvp, 0)
                    GLES30.glUniformMatrix4fv(GLES30.glGetUniformLocation(winProgram, "uModelMatrix"), 1, false, model, 0)
                    GLES30.glUniform1f(GLES30.glGetUniformLocation(winProgram, "uAlpha"), win.currentAlpha)
                    GLES30.glUniform1f(GLES30.glGetUniformLocation(winProgram, "uIsHovered"), if (win.isHovered) 1f else 0f)
                    GLES30.glUniform3f(GLES30.glGetUniformLocation(winProgram, "uCameraPos"), eyeOffsetX, 0f, userDepthZ)

                    GLES30.glActiveTexture(GLES30.GL_TEXTURE0)
                    GLES30.glBindTexture(GLES11Ext.GL_TEXTURE_EXTERNAL_OES, win.oesTextureId)
                    GLES30.glUniform1i(GLES30.glGetUniformLocation(winProgram, "uWebTexture"), 0)

                    GLES30.glDrawArrays(GLES30.GL_TRIANGLE_STRIP, 0, 4)
                }
            }
        }

        private fun buildSphereGeometry() {
            val stacks = 32
            val slices = 48
            val verts = ArrayList<Float>()
            for (i in 0 until stacks) {
                val phi1 = Math.PI * i / stacks - Math.PI / 2
                val phi2 = Math.PI * (i + 1) / stacks - Math.PI / 2
                for (j in 0 until slices) {
                    val th1 = 2 * Math.PI * j / slices
                    val th2 = 2 * Math.PI * (j + 1) / slices
                    val p1 = spherePt(phi1, th1)
                    val p2 = spherePt(phi2, th1)
                    val p3 = spherePt(phi2, th2)
                    val p4 = spherePt(phi1, th2)
                    verts.addAll(listOf(p1[0], p1[1], p1[2], p2[0], p2[1], p2[2], p3[0], p3[1], p3[2]))
                    verts.addAll(listOf(p1[0], p1[1], p1[2], p3[0], p3[1], p3[2], p4[0], p4[1], p4[2]))
                }
            }
            sphereVertexCount = verts.size / 3
            val buf = createFloatBuffer(verts.toFloatArray())
            val vaos = IntArray(1)
            val vbos = IntArray(1)
            GLES30.glGenVertexArrays(1, vaos, 0)
            GLES30.glGenBuffers(1, vbos, 0)
            sphereVao = vaos[0]
            GLES30.glBindVertexArray(sphereVao)
            GLES30.glBindBuffer(GLES30.GL_ARRAY_BUFFER, vbos[0])
            GLES30.glBufferData(GLES30.GL_ARRAY_BUFFER, verts.size * 4, buf, GLES30.GL_STATIC_DRAW)
            GLES30.glEnableVertexAttribArray(0)
            GLES30.glVertexAttribPointer(0, 3, GLES30.GL_FLOAT, false, 12, 0)
            GLES30.glBindVertexArray(0)
        }

        private fun spherePt(phi: Double, theta: Double): FloatArray {
            val r = 25f
            return floatArrayOf(
                (r * cos(phi) * cos(theta)).toFloat(),
                (r * sin(phi)).toFloat(),
                (r * cos(phi) * sin(theta)).toFloat()
            )
        }

        private fun buildWindowQuadGeometry() {
            // Interleaved X, Y, Z, U, V
            val quadData = floatArrayOf(
                -0.8f,  0.8f, 0f, 0f, 0f,
                -0.8f, -0.8f, 0f, 0f, 1f,
                 0.8f,  0.8f, 0f, 1f, 0f,
                 0.8f, -0.8f, 0f, 1f, 1f
            )
            val buf = createFloatBuffer(quadData)
            val vaos = IntArray(1)
            val vbos = IntArray(1)
            GLES30.glGenVertexArrays(1, vaos, 0)
            GLES30.glGenBuffers(1, vbos, 0)
            quadVao = vaos[0]
            GLES30.glBindVertexArray(quadVao)
            GLES30.glBindBuffer(GLES30.GL_ARRAY_BUFFER, vbos[0])
            GLES30.glBufferData(GLES30.GL_ARRAY_BUFFER, quadData.size * 4, buf, GLES30.GL_STATIC_DRAW)
            GLES30.glEnableVertexAttribArray(0)
            GLES30.glVertexAttribPointer(0, 3, GLES30.GL_FLOAT, false, 20, 0)
            GLES30.glEnableVertexAttribArray(1)
            GLES30.glVertexAttribPointer(1, 2, GLES30.GL_FLOAT, false, 20, 12)
            GLES30.glBindVertexArray(0)
        }

        private fun createFloatBuffer(data: FloatArray): FloatBuffer =
            ByteBuffer.allocateDirect(data.size * 4).order(ByteOrder.nativeOrder()).asFloatBuffer().apply {
                put(data)
                position(0)
            }

        private fun linkProgram(vSrc: String, fSrc: String): Int {
            val vs = compileShader(GLES30.GL_VERTEX_SHADER, vSrc)
            val fs = compileShader(GLES30.GL_FRAGMENT_SHADER, fSrc)
            val prog = GLES30.glCreateProgram()
            GLES30.glAttachShader(prog, vs)
            GLES30.glAttachShader(prog, fs)
            GLES30.glLinkProgram(prog)
            return prog
        }

        private fun compileShader(type: Int, src: String): Int {
            val shader = GLES30.glCreateShader(type)
            GLES30.glShaderSource(shader, src)
            GLES30.glCompileShader(shader)
            return shader
        }
    }
}
