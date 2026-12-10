package com.nexusvr.app.vr.tracking

import kotlin.math.abs
import kotlin.math.acos
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * Minimal unit-quaternion implementation (w, x, y, z). Used so head-orientation
 * smoothing (SLERP) and recenter (conjugate + multiply) are done correctly
 * instead of naively lerping rotation matrices, which doesn't produce a valid
 * rotation in general.
 */
data class Quaternion(val w: Float, val x: Float, val y: Float, val z: Float) {

    operator fun times(o: Quaternion): Quaternion = Quaternion(
        w = w * o.w - x * o.x - y * o.y - z * o.z,
        x = w * o.x + x * o.w + y * o.z - z * o.y,
        y = w * o.y - x * o.z + y * o.w + z * o.x,
        z = w * o.z + x * o.y - y * o.x + z * o.w
    )

    /** Conjugate == inverse for a unit quaternion. */
    fun conjugate(): Quaternion = Quaternion(w, -x, -y, -z)

    fun normalized(): Quaternion {
        val n = sqrt(w * w + x * x + y * y + z * z)
        return if (n < 1e-6f) IDENTITY else Quaternion(w / n, x / n, y / n, z / n)
    }

    /** Column-major 4x4 rotation matrix, ready for android.opengl.Matrix. */
    fun toMatrix(): FloatArray {
        val m = FloatArray(16)
        val xx = x * x; val yy = y * y; val zz = z * z
        val xy = x * y; val xz = x * z; val yz = y * z
        val wx = w * x; val wy = w * y; val wz = w * z

        // column 0
        m[0] = 1f - 2f * (yy + zz); m[1] = 2f * (xy + wz); m[2] = 2f * (xz - wy); m[3] = 0f
        // column 1
        m[4] = 2f * (xy - wz); m[5] = 1f - 2f * (xx + zz); m[6] = 2f * (yz + wx); m[7] = 0f
        // column 2
        m[8] = 2f * (xz + wy); m[9] = 2f * (yz - wx); m[10] = 1f - 2f * (xx + yy); m[11] = 0f
        // column 3
        m[12] = 0f; m[13] = 0f; m[14] = 0f; m[15] = 1f
        return m
    }

    companion object {
        val IDENTITY = Quaternion(1f, 0f, 0f, 0f)

        /** Shepperd's method: robust rotation-matrix (column-major, 4x4) -> quaternion. */
        fun fromMatrix(m: FloatArray): Quaternion {
            // m is column-major: m[col*4+row]
            val m00 = m[0]; val m10 = m[1]; val m20 = m[2]
            val m01 = m[4]; val m11 = m[5]; val m21 = m[6]
            val m02 = m[8]; val m12 = m[9]; val m22 = m[10]

            val trace = m00 + m11 + m22
            return if (trace > 0f) {
                val s = sqrt(trace + 1f) * 2f
                Quaternion(
                    w = 0.25f * s,
                    x = (m21 - m12) / s,
                    y = (m02 - m20) / s,
                    z = (m10 - m01) / s
                )
            } else if (m00 > m11 && m00 > m22) {
                val s = sqrt(1f + m00 - m11 - m22) * 2f
                Quaternion(
                    w = (m21 - m12) / s,
                    x = 0.25f * s,
                    y = (m01 + m10) / s,
                    z = (m02 + m20) / s
                )
            } else if (m11 > m22) {
                val s = sqrt(1f + m11 - m00 - m22) * 2f
                Quaternion(
                    w = (m02 - m20) / s,
                    x = (m01 + m10) / s,
                    y = 0.25f * s,
                    z = (m12 + m21) / s
                )
            } else {
                val s = sqrt(1f + m22 - m00 - m11) * 2f
                Quaternion(
                    w = (m10 - m01) / s,
                    x = (m02 + m20) / s,
                    y = (m12 + m21) / s,
                    z = 0.25f * s
                )
            }.normalized()
        }

        /** Spherical linear interpolation, t in [0,1]. t=0 -> a, t=1 -> b. */
        fun slerp(a: Quaternion, b: Quaternion, t: Float): Quaternion {
            var bb = b
            var cosHalfTheta = a.w * bb.w + a.x * bb.x + a.y * bb.y + a.z * bb.z

            // Take the shorter path around the hypersphere.
            if (cosHalfTheta < 0f) {
                bb = Quaternion(-bb.w, -bb.x, -bb.y, -bb.z)
                cosHalfTheta = -cosHalfTheta
            }

            if (cosHalfTheta > 0.9995f) {
                // Nearly identical; linear interpolation avoids a div-by-zero below.
                return Quaternion(
                    a.w + t * (bb.w - a.w),
                    a.x + t * (bb.x - a.x),
                    a.y + t * (bb.y - a.y),
                    a.z + t * (bb.z - a.z)
                ).normalized()
            }

            val halfTheta = acos(cosHalfTheta.coerceIn(-1f, 1f))
            val sinHalfTheta = sqrt(1f - cosHalfTheta * cosHalfTheta)
            val ratioA = sin((1f - t) * halfTheta) / sinHalfTheta
            val ratioB = sin(t * halfTheta) / sinHalfTheta

            return Quaternion(
                a.w * ratioA + bb.w * ratioB,
                a.x * ratioA + bb.x * ratioB,
                a.y * ratioA + bb.y * ratioB,
                a.z * ratioA + bb.z * ratioB
            ).normalized()
        }
    }
}
