package com.royals.airescape.engine.gl

import android.opengl.Matrix
import kotlin.math.sqrt

/**
 * Perspective camera shared by the 3D scene and the 2D overlay.
 * World axes: X east, Y up, Z south, so the game's 2D point (x, y) sits at (x, height, y).
 */
class Camera3D {
    val view = FloatArray(16)
    val proj = FloatArray(16)
    val viewProj = FloatArray(16)
    val eye = FloatArray(3)
    val right = FloatArray(3)
    val up = FloatArray(3)
    val forward = FloatArray(3)
    var tanX = 1f
        private set
    var tanY = 1f
        private set
    private var width = 1f
    private var height = 1f
    private val inPoint = FloatArray(4)
    private val outPoint = FloatArray(4)

    fun look(
        ex: Float, ey: Float, ez: Float, tx: Float, ty: Float, tz: Float,
        fovY: Float, w: Float, h: Float
    ) {
        width = w.coerceAtLeast(1f); height = h.coerceAtLeast(1f)
        eye[0] = ex; eye[1] = ey; eye[2] = ez
        Matrix.setLookAtM(view, 0, ex, ey, ez, tx, ty, tz, 0f, 1f, 0f)
        Matrix.perspectiveM(proj, 0, fovY, width / height, NEAR, FAR)
        Matrix.multiplyMM(viewProj, 0, proj, 0, view, 0)
        for (i in 0..2) {
            right[i] = view[i * 4]; up[i] = view[i * 4 + 1]; forward[i] = -view[i * 4 + 2]
        }
        tanY = 1f / proj[5]
        tanX = 1f / proj[0]
    }

    /** Projects a world point to screen pixels. Returns false when it lies behind the camera. */
    fun project(x: Float, y: Float, z: Float, out: FloatArray): Boolean {
        inPoint[0] = x; inPoint[1] = y; inPoint[2] = z; inPoint[3] = 1f
        Matrix.multiplyMV(outPoint, 0, viewProj, 0, inPoint, 0)
        val w = outPoint[3]
        if (w <= 1f) return false
        out[0] = (outPoint[0] / w * 0.5f + 0.5f) * width
        out[1] = (0.5f - outPoint[1] / w * 0.5f) * height
        return true
    }

    /** Pixels covered by one world unit at the given point. */
    fun pixelsPerUnit(x: Float, y: Float, z: Float): Float {
        val dx = x - eye[0]; val dy = y - eye[1]; val dz = z - eye[2]
        val depth = dx * forward[0] + dy * forward[1] + dz * forward[2]
        return height / (2f * tanY * depth.coerceAtLeast(1f))
    }

    fun distanceTo(x: Float, y: Float, z: Float): Float {
        val dx = x - eye[0]; val dy = y - eye[1]; val dz = z - eye[2]
        return sqrt(dx * dx + dy * dy + dz * dz)
    }

    companion object {
        const val NEAR = 40f
        const val FAR = 9000f
    }
}
