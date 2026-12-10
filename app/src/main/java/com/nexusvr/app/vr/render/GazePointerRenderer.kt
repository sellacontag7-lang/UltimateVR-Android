package com.nexusvr.app.vr.render

import android.opengl.GLES20
import com.nexusvr.app.settings.VRSettings
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.nio.FloatBuffer

/**
 * Draws the gaze reticle head-locked at the center of each eye's viewport —
 * it doesn't move with head rotation (it IS the forward direction), only the
 * dwell-fill animation and style/size change, per settings.
 *
 * Rendered as a full-screen-quad-in-a-small-box with a signed-distance shape
 * in the fragment shader, so no bitmap assets are needed for the reticle.
 */
class GazePointerRenderer {

    private var program = 0
    private var posHandle = 0
    private var styleUniform = 0
    private var progressUniform = 0
    private var colorUniform = 0

    private val quad = floatArrayOf(-1f, -1f, 1f, -1f, -1f, 1f, 1f, 1f)
    private val vertexBuffer: FloatBuffer = ByteBuffer.allocateDirect(quad.size * 4)
        .order(ByteOrder.nativeOrder()).asFloatBuffer().apply { put(quad); position(0) }

    fun init() {
        program = ShaderUtils.buildProgram(VERTEX_SRC, FRAGMENT_SRC)
        posHandle = GLES20.glGetAttribLocation(program, "aPosition")
        styleUniform = GLES20.glGetUniformLocation(program, "uStyle")
        progressUniform = GLES20.glGetUniformLocation(program, "uProgress")
        colorUniform = GLES20.glGetUniformLocation(program, "uColor")
    }

    /**
     * [viewportX/Y/W/H] is this eye's half of the real screen; the reticle is
     * drawn as a small square centered in it, sized by [sizeDp] converted to
     * a fraction of the viewport by the caller.
     */
    fun draw(
        viewportX: Int, viewportY: Int, viewportW: Int, viewportH: Int,
        sizePx: Float, style: VRSettings.PointerStyle, dwellProgress: Float
    ) {
        val half = (sizePx / 2f).toInt().coerceAtLeast(4)
        val cx = viewportX + viewportW / 2
        val cy = viewportY + viewportH / 2
        GLES20.glViewport(cx - half, cy - half, half * 2, half * 2)

        GLES20.glEnable(GLES20.GL_BLEND)
        GLES20.glBlendFunc(GLES20.GL_SRC_ALPHA, GLES20.GL_ONE_MINUS_SRC_ALPHA)

        GLES20.glUseProgram(program)
        vertexBuffer.position(0)
        GLES20.glVertexAttribPointer(posHandle, 2, GLES20.GL_FLOAT, false, 8, vertexBuffer)
        GLES20.glEnableVertexAttribArray(posHandle)

        val styleIndex = when (style) {
            VRSettings.PointerStyle.DOT -> 0f
            VRSettings.PointerStyle.RING -> 1f
            VRSettings.PointerStyle.CROSSHAIR -> 2f
        }
        GLES20.glUniform1f(styleUniform, styleIndex)
        GLES20.glUniform1f(progressUniform, dwellProgress.coerceIn(0f, 1f))
        GLES20.glUniform4f(colorUniform, 0f, 0.9f, 1f, 0.9f)

        GLES20.glDrawArrays(GLES20.GL_TRIANGLE_STRIP, 0, 4)
        GLES20.glDisableVertexAttribArray(posHandle)
        GLES20.glDisable(GLES20.GL_BLEND)
    }

    fun release() {
        if (program != 0) GLES20.glDeleteProgram(program)
    }

    companion object {
        private const val VERTEX_SRC = """
            attribute vec2 aPosition;
            varying vec2 vPos;
            void main() {
                vPos = aPosition;
                gl_Position = vec4(aPosition, 0.0, 1.0);
            }
        """

        // Signed-distance-ish shapes in a [-1,1] box; uProgress sweeps an angular
        // fill (0..1 -> 0..360deg) to show gaze-selection dwell time filling up.
        private const val FRAGMENT_SRC = """
            precision mediump float;
            varying vec2 vPos;
            uniform float uStyle;
            uniform float uProgress;
            uniform vec4 uColor;

            void main() {
                float r = length(vPos);
                float angle = atan(vPos.y, vPos.x); // -PI..PI
                float normAngle = (angle + 3.14159265) / (2.0 * 3.14159265); // 0..1

                float alpha = 0.0;
                if (uStyle < 0.5) {
                    // DOT
                    alpha = step(r, 0.35);
                } else if (uStyle < 1.5) {
                    // RING
                    alpha = step(r, 0.9) * step(0.55, r);
                } else {
                    // CROSSHAIR
                    float bar = step(abs(vPos.x), 0.12) + step(abs(vPos.y), 0.12);
                    alpha = step(r, 0.95) * min(bar, 1.0);
                }

                // Dwell progress ring, drawn just outside the core shape.
                float progressRing = step(r, 1.0) * step(0.95, r) * step(normAngle, uProgress);
                vec3 color = mix(uColor.rgb, vec3(1.0, 1.0, 1.0), progressRing);
                alpha = max(alpha, progressRing);

                if (alpha < 0.01) discard;
                gl_FragColor = vec4(color, uColor.a * alpha);
            }
        """
    }
}
