package com.nexusvr.app.vr.render

import android.opengl.GLES20
import android.opengl.Matrix
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.nio.FloatBuffer

/** One flat-colored cube drawn at a world position — doubles as the visible
 *  representation of a [com.nexusvr.app.vr.pointer.GazeTarget]. */
data class WorldMarker(
    val position: FloatArray,
    val color: FloatArray, // r,g,b
    val scale: Float = 0.3f,
    val highlighted: Boolean = false
)

/**
 * Renders simple unit cubes (scaled/translated/colored per marker) so gaze
 * targets — environment switches, exit, etc. — are visible without needing
 * any 3D asset files. A cube needs no billboarding to read correctly from any
 * angle, unlike a flat quad, which keeps this simple.
 */
class WorldMarkerRenderer {

    private var program = 0
    private var posHandle = 0
    private var mvpUniform = 0
    private var colorUniform = 0
    private lateinit var vertexBuffer: FloatBuffer
    private val modelMatrix = FloatArray(16)
    private val mvpMatrix = FloatArray(16)

    fun init() {
        program = ShaderUtils.buildProgram(VERTEX_SRC, FRAGMENT_SRC)
        posHandle = GLES20.glGetAttribLocation(program, "aPosition")
        mvpUniform = GLES20.glGetUniformLocation(program, "uMvp")
        colorUniform = GLES20.glGetUniformLocation(program, "uColor")
        buildCube()
    }

    fun draw(markers: List<WorldMarker>, viewProjectionMatrix: FloatArray) {
        GLES20.glUseProgram(program)
        vertexBuffer.position(0)
        GLES20.glVertexAttribPointer(posHandle, 3, GLES20.GL_FLOAT, false, 12, vertexBuffer)
        GLES20.glEnableVertexAttribArray(posHandle)

        for (marker in markers) {
            Matrix.setIdentityM(modelMatrix, 0)
            Matrix.translateM(modelMatrix, 0, marker.position[0], marker.position[1], marker.position[2])
            val s = if (marker.highlighted) marker.scale * 1.25f else marker.scale
            Matrix.scaleM(modelMatrix, 0, s, s, s)
            Matrix.multiplyMM(mvpMatrix, 0, viewProjectionMatrix, 0, modelMatrix, 0)

            GLES20.glUniformMatrix4fv(mvpUniform, 1, false, mvpMatrix, 0)
            val brightness = if (marker.highlighted) 1f else 0.75f
            GLES20.glUniform4f(colorUniform, marker.color[0] * brightness, marker.color[1] * brightness, marker.color[2] * brightness, 1f)
            GLES20.glDrawArrays(GLES20.GL_TRIANGLES, 0, 36)
        }

        GLES20.glDisableVertexAttribArray(posHandle)
    }

    private fun buildCube() {
        // 6 faces * 2 tris * 3 verts, unit cube centered at origin.
        val faces = arrayOf(
            // front, back, left, right, top, bottom — each as 6 verts (2 tris)
            floatArrayOf(-0.5f,-0.5f,0.5f, 0.5f,-0.5f,0.5f, 0.5f,0.5f,0.5f,  -0.5f,-0.5f,0.5f, 0.5f,0.5f,0.5f, -0.5f,0.5f,0.5f),
            floatArrayOf(0.5f,-0.5f,-0.5f, -0.5f,-0.5f,-0.5f, -0.5f,0.5f,-0.5f,  0.5f,-0.5f,-0.5f, -0.5f,0.5f,-0.5f, 0.5f,0.5f,-0.5f),
            floatArrayOf(-0.5f,-0.5f,-0.5f, -0.5f,-0.5f,0.5f, -0.5f,0.5f,0.5f,  -0.5f,-0.5f,-0.5f, -0.5f,0.5f,0.5f, -0.5f,0.5f,-0.5f),
            floatArrayOf(0.5f,-0.5f,0.5f, 0.5f,-0.5f,-0.5f, 0.5f,0.5f,-0.5f,  0.5f,-0.5f,0.5f, 0.5f,0.5f,-0.5f, 0.5f,0.5f,0.5f),
            floatArrayOf(-0.5f,0.5f,0.5f, 0.5f,0.5f,0.5f, 0.5f,0.5f,-0.5f,  -0.5f,0.5f,0.5f, 0.5f,0.5f,-0.5f, -0.5f,0.5f,-0.5f),
            floatArrayOf(-0.5f,-0.5f,-0.5f, 0.5f,-0.5f,-0.5f, 0.5f,-0.5f,0.5f,  -0.5f,-0.5f,-0.5f, 0.5f,-0.5f,0.5f, -0.5f,-0.5f,0.5f)
        )
        val all = faces.flatMap { it.toList() }
        vertexBuffer = ByteBuffer.allocateDirect(all.size * 4).order(ByteOrder.nativeOrder()).asFloatBuffer()
        all.forEach { vertexBuffer.put(it) }
        vertexBuffer.position(0)
    }

    fun release() {
        if (program != 0) GLES20.glDeleteProgram(program)
    }

    companion object {
        private const val VERTEX_SRC = """
            attribute vec3 aPosition;
            uniform mat4 uMvp;
            void main() { gl_Position = uMvp * vec4(aPosition, 1.0); }
        """
        private const val FRAGMENT_SRC = """
            precision mediump float;
            uniform vec4 uColor;
            void main() { gl_FragColor = uColor; }
        """
    }
}
