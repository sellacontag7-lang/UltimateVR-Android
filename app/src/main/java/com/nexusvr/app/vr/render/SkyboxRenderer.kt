package com.nexusvr.app.vr.render

import android.graphics.Bitmap
import android.opengl.GLES20
import android.opengl.GLUtils
import com.nexusvr.app.vr.environment.Environment
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.nio.FloatBuffer
import java.nio.ShortBuffer
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin
import kotlin.random.Random

/**
 * Renders the current environment as a large inverted sphere surrounding the
 * camera. Two source modes share one shader:
 *  - PROCEDURAL_GRADIENT: per-vertex color interpolated by latitude (top/bottom),
 *    an honest placeholder for modeled scenes this project doesn't ship assets for.
 *  - EQUIRECT_PHOTO: the same sphere, UV-mapped, sampling a user-imported photo.
 * A tiny separate point-sprite pass adds a starfield for the Space environment.
 */
class SkyboxRenderer {

    private var program = 0
    private var posHandle = 0
    private var uvHandle = 0
    private var mvpUniform = 0
    private var useTextureUniform = 0
    private var brightnessUniform = 0
    private var tintUniform = 0
    private var textureUniform = 0

    private var starProgram = 0
    private var starPosHandle = 0
    private var starMvpUniform = 0

    private lateinit var sphereVertices: FloatBuffer // x,y,z, u,v
    private lateinit var sphereIndices: ShortBuffer
    private var indexCount = 0

    private lateinit var starVertices: FloatBuffer
    private var starCount = 0

    private var panoramaTexture = 0

    fun init() {
        program = ShaderUtils.buildProgram(SKY_VERTEX_SRC, SKY_FRAGMENT_SRC)
        posHandle = GLES20.glGetAttribLocation(program, "aPosition")
        uvHandle = GLES20.glGetAttribLocation(program, "aTexCoord")
        mvpUniform = GLES20.glGetUniformLocation(program, "uMvp")
        useTextureUniform = GLES20.glGetUniformLocation(program, "uUseTexture")
        brightnessUniform = GLES20.glGetUniformLocation(program, "uBrightness")
        tintUniform = GLES20.glGetUniformLocation(program, "uTint")
        textureUniform = GLES20.glGetUniformLocation(program, "uTexture")
        buildSphere(radius = 50f, latBands = 24, lonBands = 24)

        starProgram = ShaderUtils.buildProgram(STAR_VERTEX_SRC, STAR_FRAGMENT_SRC)
        starPosHandle = GLES20.glGetAttribLocation(starProgram, "aPosition")
        starMvpUniform = GLES20.glGetUniformLocation(starProgram, "uMvp")
        buildStarfield(count = 800, radius = 48f)
    }

    private var topColorUniform = 0
    private var bottomColorUniform = 0

    private fun ensureGradientUniforms() {
        if (topColorUniform == 0) topColorUniform = GLES20.glGetUniformLocation(program, "uTopColor")
        if (bottomColorUniform == 0) bottomColorUniform = GLES20.glGetUniformLocation(program, "uBottomColor")
    }

    fun draw(
        environment: Environment,
        mvpMatrix: FloatArray,
        brightness: Float,
        ambientTint: Float
    ) {
        ensureGradientUniforms()
        GLES20.glDepthMask(false) // skybox is always "infinitely" far; don't let it fight real depth
        GLES20.glUseProgram(program)

        sphereVertices.position(0)
        GLES20.glVertexAttribPointer(posHandle, 3, GLES20.GL_FLOAT, false, 20, sphereVertices)
        GLES20.glEnableVertexAttribArray(posHandle)

        sphereVertices.position(3)
        GLES20.glVertexAttribPointer(uvHandle, 2, GLES20.GL_FLOAT, false, 20, sphereVertices)
        GLES20.glEnableVertexAttribArray(uvHandle)

        GLES20.glUniformMatrix4fv(mvpUniform, 1, false, mvpMatrix, 0)
        GLES20.glUniform1f(brightnessUniform, brightness)
        GLES20.glUniform1f(tintUniform, ambientTint)

        val useTexture = environment.kind == Environment.Kind.EQUIRECT_PHOTO && panoramaTexture != 0
        GLES20.glUniform1f(useTextureUniform, if (useTexture) 1f else 0f)

        if (useTexture) {
            GLES20.glActiveTexture(GLES20.GL_TEXTURE0)
            GLES20.glBindTexture(GLES20.GL_TEXTURE_2D, panoramaTexture)
            GLES20.glUniform1i(textureUniform, 0)
        } else {
            GLES20.glUniform3f(topColorUniform, environment.topColor[0], environment.topColor[1], environment.topColor[2])
            GLES20.glUniform3f(bottomColorUniform, environment.bottomColor[0], environment.bottomColor[1], environment.bottomColor[2])
        }

        sphereIndices.position(0)
        GLES20.glDrawElements(GLES20.GL_TRIANGLES, indexCount, GLES20.GL_UNSIGNED_SHORT, sphereIndices)

        GLES20.glDisableVertexAttribArray(posHandle)
        GLES20.glDisableVertexAttribArray(uvHandle)

        if (environment.starfield) {
            drawStarfield(mvpMatrix)
        }

        GLES20.glDepthMask(true)
    }

    private fun drawStarfield(mvpMatrix: FloatArray) {
        GLES20.glUseProgram(starProgram)
        starVertices.position(0)
        GLES20.glVertexAttribPointer(starPosHandle, 3, GLES20.GL_FLOAT, false, 12, starVertices)
        GLES20.glEnableVertexAttribArray(starPosHandle)
        GLES20.glUniformMatrix4fv(starMvpUniform, 1, false, mvpMatrix, 0)
        GLES20.glDrawArrays(GLES20.GL_POINTS, 0, starCount)
        GLES20.glDisableVertexAttribArray(starPosHandle)
    }

    /** Uploads a user-picked panorama. Call on the GL thread. Replaces any previous one. */
    fun setPanoramaBitmap(bitmap: Bitmap) {
        if (panoramaTexture == 0) {
            val tex = IntArray(1)
            GLES20.glGenTextures(1, tex, 0)
            panoramaTexture = tex[0]
        }
        GLES20.glBindTexture(GLES20.GL_TEXTURE_2D, panoramaTexture)
        GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_MIN_FILTER, GLES20.GL_LINEAR)
        GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_MAG_FILTER, GLES20.GL_LINEAR)
        // Wrap horizontally (longitude) so the seam at the image edges matches up;
        // clamp vertically (latitude) so the poles don't smear.
        GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_WRAP_S, GLES20.GL_REPEAT)
        GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_WRAP_T, GLES20.GL_CLAMP_TO_EDGE)
        GLUtils.texImage2D(GLES20.GL_TEXTURE_2D, 0, bitmap, 0)
    }

    private fun buildSphere(radius: Float, latBands: Int, lonBands: Int) {
        val verts = ArrayList<Float>()
        for (lat in 0..latBands) {
            val theta = lat * PI.toFloat() / latBands
            val sinTheta = sin(theta)
            val cosTheta = cos(theta)
            for (lon in 0..lonBands) {
                val phi = lon * 2f * PI.toFloat() / lonBands
                val sinPhi = sin(phi)
                val cosPhi = cos(phi)
                val x = cosPhi * sinTheta
                val y = cosTheta
                val z = sinPhi * sinTheta
                val u = lon.toFloat() / lonBands
                val v = lat.toFloat() / latBands
                verts.add(x * radius); verts.add(y * radius); verts.add(z * radius)
                verts.add(u); verts.add(v)
            }
        }

        val indices = ArrayList<Short>()
        for (lat in 0 until latBands) {
            for (lon in 0 until lonBands) {
                val first = lat * (lonBands + 1) + lon
                val second = first + lonBands + 1
                // Wind so the visible face points inward (camera is inside the sphere).
                indices.add(first.toShort()); indices.add((first + 1).toShort()); indices.add(second.toShort())
                indices.add(second.toShort()); indices.add((first + 1).toShort()); indices.add((second + 1).toShort())
            }
        }

        sphereVertices = ByteBuffer.allocateDirect(verts.size * 4).order(ByteOrder.nativeOrder()).asFloatBuffer()
        verts.forEach { sphereVertices.put(it) }
        sphereVertices.position(0)

        sphereIndices = ByteBuffer.allocateDirect(indices.size * 2).order(ByteOrder.nativeOrder()).asShortBuffer()
        indices.forEach { sphereIndices.put(it) }
        sphereIndices.position(0)
        indexCount = indices.size
    }

    private fun buildStarfield(count: Int, radius: Float) {
        val rnd = Random(42)
        val data = FloatArray(count * 3)
        for (i in 0 until count) {
            // Uniform-ish distribution on a sphere via rejection-free spherical sampling.
            val u = rnd.nextFloat() * 2f - 1f
            val theta = rnd.nextFloat() * 2f * PI.toFloat()
            val r = kotlin.math.sqrt(1f - u * u)
            data[i * 3] = radius * r * cos(theta)
            data[i * 3 + 1] = radius * u
            data[i * 3 + 2] = radius * r * sin(theta)
        }
        starVertices = ByteBuffer.allocateDirect(data.size * 4).order(ByteOrder.nativeOrder()).asFloatBuffer()
        starVertices.put(data)
        starVertices.position(0)
        starCount = count
    }

    fun release() {
        if (program != 0) GLES20.glDeleteProgram(program)
        if (starProgram != 0) GLES20.glDeleteProgram(starProgram)
        if (panoramaTexture != 0) GLES20.glDeleteTextures(1, intArrayOf(panoramaTexture), 0)
    }

    companion object {
        private const val SKY_VERTEX_SRC = """
            attribute vec3 aPosition;
            attribute vec2 aTexCoord;
            uniform mat4 uMvp;
            varying vec2 vTexCoord;
            varying float vLatitude; // 0 = top (y=+1 dir), 1 = bottom
            void main() {
                vTexCoord = aTexCoord;
                vLatitude = aTexCoord.y;
                gl_Position = uMvp * vec4(aPosition, 1.0);
            }
        """

        private const val SKY_FRAGMENT_SRC = """
            precision mediump float;
            varying vec2 vTexCoord;
            varying float vLatitude;
            uniform float uUseTexture;
            uniform sampler2D uTexture;
            uniform vec3 uTopColor;
            uniform vec3 uBottomColor;
            uniform float uBrightness;
            uniform float uTint;

            void main() {
                vec3 base;
                if (uUseTexture > 0.5) {
                    base = texture2D(uTexture, vTexCoord).rgb;
                } else {
                    base = mix(uTopColor, uBottomColor, vLatitude);
                }
                // Ambient tint: positive = warm (push toward orange), negative = cool (push toward blue).
                vec3 tinted = base + vec3(uTint * 0.08, uTint * 0.03, -uTint * 0.08);
                gl_FragColor = vec4(clamp(tinted * uBrightness, 0.0, 1.0), 1.0);
            }
        """

        private const val STAR_VERTEX_SRC = """
            attribute vec3 aPosition;
            uniform mat4 uMvp;
            void main() {
                gl_Position = uMvp * vec4(aPosition, 1.0);
                gl_PointSize = 2.5;
            }
        """

        private const val STAR_FRAGMENT_SRC = """
            precision mediump float;
            void main() {
                gl_FragColor = vec4(1.0, 1.0, 1.0, 0.9);
            }
        """
    }
}
