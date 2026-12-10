package com.nexusvr.app.vr.pointer

import kotlin.math.sqrt

/** A world-space object the gaze pointer can select, e.g. a floating menu panel. */
data class GazeTarget(
    val id: String,
    val position: FloatArray, // world space, camera is always at origin (rotation-only tracking)
    val radius: Float,
    val onSelect: () -> Unit
)

/**
 * Raycasts the head's forward vector (origin = camera, always at world origin
 * since Phase 1 has no positional/6DoF tracking) against registered targets,
 * and fires [GazeTarget.onSelect] after the gaze dwells on one target for
 * [selectionDelayMs]. Switching targets resets the dwell timer, matching the
 * spec's "configurable selection delay" requirement.
 */
class GazeSelectionManager {

    private val targets = mutableListOf<GazeTarget>()
    private var currentTargetId: String? = null
    private var dwellStartMs: Long = 0L
    var selectionDelayMs: Long = 1500L
    var enabled: Boolean = true

    fun setTargets(newTargets: List<GazeTarget>) {
        targets.clear()
        targets.addAll(newTargets)
        currentTargetId = null
    }

    /** Returns 0..1 dwell progress on the currently gazed target, or 0 if none. */
    fun update(forward: FloatArray, nowMs: Long): Float {
        if (!enabled || targets.isEmpty()) return 0f

        val hit = raycastClosest(forward)
        if (hit == null) {
            currentTargetId = null
            return 0f
        }

        if (hit.id != currentTargetId) {
            currentTargetId = hit.id
            dwellStartMs = nowMs
        }

        val elapsed = nowMs - dwellStartMs
        val progress = (elapsed.toFloat() / selectionDelayMs.toFloat()).coerceIn(0f, 1f)

        if (progress >= 1f) {
            hit.onSelect()
            // Require the gaze to leave and return before re-triggering, rather
            // than firing every frame once dwell completes.
            currentTargetId = null
        }

        return progress
    }

    private fun raycastClosest(forward: FloatArray): GazeTarget? {
        var closest: GazeTarget? = null
        var closestDist = Float.MAX_VALUE

        for (target in targets) {
            val dist = raySphereIntersection(forward, target.position, target.radius) ?: continue
            if (dist < closestDist) {
                closestDist = dist
                closest = target
            }
        }
        return closest
    }

    /** Ray from origin in direction [dir] (normalized) vs. sphere at [center] with [radius]. */
    private fun raySphereIntersection(dir: FloatArray, center: FloatArray, radius: Float): Float? {
        // Origin is (0,0,0); standard ray-sphere quadratic with that simplification:
        // |O + t*D - C|^2 = r^2  =>  t^2 - 2t(D.C) + |C|^2 - r^2 = 0
        val b = -2f * (dir[0] * center[0] + dir[1] * center[1] + dir[2] * center[2])
        val c = (center[0] * center[0] + center[1] * center[1] + center[2] * center[2]) - radius * radius
        val discriminant = b * b - 4f * c
        if (discriminant < 0f) return null
        val sqrtDisc = sqrt(discriminant)
        val t1 = (-b - sqrtDisc) / 2f
        val t2 = (-b + sqrtDisc) / 2f
        val t = if (t1 > 0f) t1 else t2
        return if (t > 0f) t else null
    }
}
