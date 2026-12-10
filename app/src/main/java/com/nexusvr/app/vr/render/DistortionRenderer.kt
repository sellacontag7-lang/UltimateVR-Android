package com.nexusvr.app.vr.render

import android.opengl.GLES20
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.nio.FloatBuffer

/**
 * Draws an eye's offscreen render-target texture to the real screen through a
 * radial (barrel) distortion correction pass, with per-channel chromatic
 * aberration correction. This is the classic Cardboard-style approach:
 * pre-warp the rendered image outward so that, viewed through a convex lens
 * (which pincushions the image), the result looks geometrically correct.
 *
 * uv_source = center + (uv - center) * (1 + k1*r^2 + k2*r^4)
 *
 * Each color channel samples at a very slightly different radial scale to
 * correct the lens's own chromatic aberration (lenses bend different
 * wavelengths by different amounts).
 */
class DistortionRenderer {

    private var program = 0
    private var posHandle = 0
    private var uvHandle = 0
    private var textureUniform = 0
    private var k1Uniform = 0
    private var k2Uniform = 0
    private var chromaUniform = 0
    private var centerUniform = 0

    private val quadVertices = floatArrayOf(
        // x, y,     u, v
        -1f, -1f, 0f, 0f,
         1f, -1f, 1f, 0f,
        -1f,  1f, 0f, 1f,
         1f,  1f, 1f, 1f
    )
    private val vertexBuffer: FloatBuffer = ByteBuffer
        .allocateDirect(quadVertices.size * 4)
        .order(ByteOrder.nativeOrder())
        .asFloatBuffer()
        .apply { put(quadVertices); position(0) }

    fun init() {
        program = ShaderUtils.buildProgram(VERTEX_SRC, FRAGMENT_SRC)
        posHandle = GLES20.glGetAttribLocation(program, "aPosition")
        uvHandle = GLES20.glGetAttribLocation(program, "aTexCoord")
        textureUniform = GLES20.glGetUniformLocation(program, "uEyeTexture")
        k1Uniform = GLES20.glGetUniformLocation(program, "uK1")
        k2Uniform = GLES20.glGetUniformLocation(program, "uK2")
        chromaUniform = GLES20.glGetUniformLocation(program, "uChroma")
        centerUniform = GLES20.glGetUniformLocation(program, "uCenter")
    }

    /** viewportX/Y/W/H are in real screen pixels for this eye's half of the display. */
    fun draw(
        eyeTexture: Int,
        viewportX: Int, viewportY: Int, viewportW: Int, viewportH: Int,
        k1: Float, k2: Float, chromaStrength: Float,
        lensCenterX: Float = 0.5f, lensCenterY: Float = 0.5f
    ) {
        GLES20.glViewport(viewportX, viewportY, viewportW, viewportH)
        GLES20.glUseProgram(program)

        vertexBuffer.position(0)
        GLES20.glVertexAttribPointer(posHandle, 2, GLES20.GL_FLOAT, false, 16, vertexBuffer)
        GLES20.glEnableVertexAttribArray(posHandle)

        vertexBuffer.position(2)
        GLES20.glVertexAttribPointer(uvHandle, 2, GLES20.GL_FLOAT, false, 16, vertexBuffer)
        GLES20.glEnableVertexAttribArray(uvHandle)

        GLES20.glActiveTexture(GLES20.GL_TEXTURE0)
        GLES20.glBindTexture(GLES20.GL_TEXTURE_2D, eyeTexture)
        GLES20.glUniform1i(textureUniform, 0)

        GLES20.glUniform1f(k1Uniform, k1)
        GLES20.glUniform1f(k2Uniform, k2)
        GLES20.glUniform1f(chromaUniform, chromaStrength)
        GLES20.glUniform2f(centerUniform, lensCenterX, lensCenterY)

        GLES20.glDrawArrays(GLES20.GL_TRIANGLE_STRIP, 0, 4)

        GLES20.glDisableVertexAttribArray(posHandle)
        GLES20.glDisableVertexAttribArray(uvHandle)
    }

    fun release() {
        if (program != 0) GLES20.glDeleteProgram(program)
        program = 0
    }

    companion object {
        private const val VERTEX_SRC = """
            attribute vec2 aPosition;
            attribute vec2 aTexCoord;
            varying vec2 vTexCoord;
            void main() {
                vTexCoord = aTexCoord;
                gl_Position = vec4(aPosition, 0.0, 1.0);
            }
        """

        private const val FRAGMENT_SRC = """
            precision mediump float;
            varying vec2 vTexCoord;
            uniform sampler2D uEyeTexture;
            uniform float uK1;
            uniform float uK2;
            uniform float uChroma;
            uniform vec2 uCenter;

            vec2 distort(vec2 uv, float kScale) {
                vec2 d = uv - uCenter;
                float r2 = dot(d, d);
                float factor = 1.0 + (uK1 * kScale) * r2 + (uK2 * kScale) * r2 * r2;
                return uCenter + d * factor;
            }

            void main() {
                // Slightly different radial scale per channel approximates the
                // lens's chromatic aberration so the three channels re-converge
                // after passing through the real lens.
                vec2 uvR = distort(vTexCoord, 1.0 + uChroma * 0.02);
                vec2 uvG = distort(vTexCoord, 1.0);
                vec2 uvB = distort(vTexCoord, 1.0 - uChroma * 0.02);

                bool outOfBounds = any(lessThan(uvG, vec2(0.0))) || any(greaterThan(uvG, vec2(1.0)));

                float r = texture2D(uEyeTexture, uvR).r;
                float g = texture2D(uEyeTexture, uvG).g;
                float b = texture2D(uEyeTexture, uvB).b;

                gl_FragColor = outOfBounds ? vec4(0.0, 0.0, 0.0, 1.0) : vec4(r, g, b, 1.0);
            }
        """
    }
}
