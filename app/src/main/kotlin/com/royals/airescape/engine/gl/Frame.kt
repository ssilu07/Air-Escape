package com.royals.airescape.engine.gl

import android.opengl.Matrix
import kotlin.math.sqrt

/**
 * Everything needed to draw one picture. The main thread fills it, the GL thread reads it, and the
 * two never share a frame at the same time (see [FrameQueue]).
 */
class Frame {
    // Camera and world
    val viewProj = FloatArray(16)
    val eye = FloatArray(3)
    val right = FloatArray(3)
    val up = FloatArray(3)
    val forward = FloatArray(3)
    var tanX = 1f
    var tanY = 1f
    var theme = 0
    var time = 0f
    var terrain: Terrain? = null

    // Solid and translucent meshes
    var meshCount = 0
    val meshId = IntArray(MAX_MESHES)
    val matrices = FloatArray(MAX_MESHES * 16)
    val tint = FloatArray(MAX_MESHES * 5) // r, g, b, flash, alpha
    val shadowY = FloatArray(MAX_MESHES)

    // Billboards and beams, 6 ints per vertex: x y z u v colour
    val blended = SpriteBatch()
    val additive = SpriteBatch()

    class SpriteBatch {
        var data = IntArray(400 * 36)
        var size = 0
        fun reserve(n: Int) {
            if (size + n > data.size) data = data.copyOf(maxOf(data.size * 2, size + n))
        }
    }

    fun begin(cam: Camera3D, themeId: Int, t: Float, ground: Terrain?) {
        cam.viewProj.copyInto(viewProj); cam.eye.copyInto(eye); cam.right.copyInto(right)
        cam.up.copyInto(up); cam.forward.copyInto(forward)
        tanX = cam.tanX; tanY = cam.tanY
        theme = themeId; time = t; terrain = ground
        meshCount = 0; blended.size = 0; additive.size = 0
    }

    /** Adds a mesh. Angles are radians; [yaw] 0 faces north and [roll] > 0 dips the right side. */
    fun mesh(
        id: Int, x: Float, y: Float, z: Float, yaw: Float = 0f, pitch: Float = 0f, roll: Float = 0f,
        scale: Float = 1f, sx: Float = 1f, sy: Float = 1f, sz: Float = 1f,
        color: Int = -1, flash: Float = 0f, alpha: Float = 1f, shadowOn: Float = NO_SHADOW
    ) {
        if (meshCount >= MAX_MESHES || alpha <= 0.01f) return
        val o = meshCount * 16
        Matrix.setIdentityM(matrices, o)
        Matrix.translateM(matrices, o, x, y, z)
        if (yaw != 0f) Matrix.rotateM(matrices, o, yaw * DEG, 0f, 1f, 0f)
        if (pitch != 0f) Matrix.rotateM(matrices, o, pitch * DEG, 1f, 0f, 0f)
        if (roll != 0f) Matrix.rotateM(matrices, o, -roll * DEG, 0f, 0f, 1f)
        Matrix.scaleM(matrices, o, scale * sx, scale * sy, scale * sz)
        meshId[meshCount] = id
        val t = meshCount * 5
        tint[t] = ((color shr 16) and 255) / 255f
        tint[t + 1] = ((color shr 8) and 255) / 255f
        tint[t + 2] = (color and 255) / 255f
        tint[t + 3] = flash.coerceIn(0f, 1f)
        tint[t + 4] = alpha.coerceIn(0f, 1f)
        shadowY[meshCount] = shadowOn
        meshCount++
    }

    /** Camera-facing square. */
    fun sprite(x: Float, y: Float, z: Float, size: Float, color: Int, alpha: Float, cell: Int = GLOW, glow: Boolean = true) {
        if (alpha <= 0.01f || size <= 0f) return
        val c = MeshBuilder.packColour(color, alpha)
        val rx = right[0] * size; val ry = right[1] * size; val rz = right[2] * size
        val ux = up[0] * size; val uy = up[1] * size; val uz = up[2] * size
        val u0 = (cell % 2) * 0.5f + PAD; val v0 = (cell / 2) * 0.5f + PAD
        val u1 = u0 + 0.5f - 2 * PAD; val v1 = v0 + 0.5f - 2 * PAD
        quad(
            if (glow) additive else blended,
            x - rx - ux, y - ry - uy, z - rz - uz, u0, v1, x + rx - ux, y + ry - uy, z + rz - uz, u1, v1,
            x + rx + ux, y + ry + uy, z + rz + uz, u1, v0, x - rx + ux, y - ry + uy, z - rz + uz, u0, v0, c, c
        )
    }

    /** Glowing line that always turns its width to the camera. */
    fun beam(
        ax: Float, ay: Float, az: Float, bx: Float, by: Float, bz: Float, width: Float,
        color: Int, alphaA: Float, alphaB: Float = alphaA, glow: Boolean = true
    ) {
        if (alphaA <= 0.01f && alphaB <= 0.01f) return
        val dx = bx - ax; val dy = by - ay; val dz = bz - az
        val vx = eye[0] - (ax + bx) / 2f; val vy = eye[1] - (ay + by) / 2f; val vz = eye[2] - (az + bz) / 2f
        var sx = dy * vz - dz * vy; var sy = dz * vx - dx * vz; var sz = dx * vy - dy * vx
        val l = sqrt(sx * sx + sy * sy + sz * sz)
        if (l < 1e-3f) return
        sx *= width / l; sy *= width / l; sz *= width / l
        quad(
            if (glow) additive else blended,
            ax - sx, ay - sy, az - sz, PAD, 0.25f, ax + sx, ay + sy, az + sz, 0.5f - PAD, 0.25f,
            bx + sx, by + sy, bz + sz, 0.5f - PAD, 0.25f, bx - sx, by - sy, bz - sz, PAD, 0.25f,
            MeshBuilder.packColour(color, alphaA), MeshBuilder.packColour(color, alphaB)
        )
    }

    /** Hot laser: wide coloured glow with a white core. */
    fun laser(ax: Float, ay: Float, az: Float, bx: Float, by: Float, bz: Float, width: Float, color: Int, alpha: Float = 1f) {
        beam(ax, ay, az, bx, by, bz, width * 3.2f, color, 0.55f * alpha)
        beam(ax, ay, az, bx, by, bz, width * 1.5f, color, 0.95f * alpha)
        beam(ax, ay, az, bx, by, bz, width * 0.7f, -1, 0.95f * alpha)
    }

    /** Plain filled quad in world space. */
    fun solid(
        ax: Float, ay: Float, az: Float, bx: Float, by: Float, bz: Float, cx: Float, cy: Float, cz: Float,
        dx: Float, dy: Float, dz: Float, color: Int, alphaAB: Float, alphaCD: Float = alphaAB, glow: Boolean = false
    ) = quad(
        if (glow) additive else blended, ax, ay, az, 0.75f, 0.75f, bx, by, bz, 0.75f, 0.75f,
        cx, cy, cz, 0.75f, 0.75f, dx, dy, dz, 0.75f, 0.75f,
        MeshBuilder.packColour(color, alphaAB), MeshBuilder.packColour(color, alphaCD)
    )

    private fun quad(
        b: SpriteBatch,
        ax: Float, ay: Float, az: Float, au: Float, av: Float, bx: Float, by: Float, bz: Float, bu: Float, bv: Float,
        cx: Float, cy: Float, cz: Float, cu: Float, cv: Float, dx: Float, dy: Float, dz: Float, du: Float, dv: Float,
        colAB: Int, colCD: Int
    ) {
        b.reserve(36)
        put(b, ax, ay, az, au, av, colAB); put(b, bx, by, bz, bu, bv, colAB); put(b, cx, cy, cz, cu, cv, colCD)
        put(b, ax, ay, az, au, av, colAB); put(b, cx, cy, cz, cu, cv, colCD); put(b, dx, dy, dz, du, dv, colCD)
    }

    private fun put(b: SpriteBatch, x: Float, y: Float, z: Float, u: Float, v: Float, c: Int) {
        val d = b.data; val i = b.size
        d[i] = x.toRawBits(); d[i + 1] = y.toRawBits(); d[i + 2] = z.toRawBits()
        d[i + 3] = u.toRawBits(); d[i + 4] = v.toRawBits(); d[i + 5] = c
        b.size = i + 6
    }

    companion object {
        const val MAX_MESHES = 640
        const val NO_SHADOW = -99999f
        const val GLOW = 0
        const val RING = 1
        const val SMOKE = 2
        private const val PAD = 0.008f
        private const val DEG = 57.29578f
    }
}

/** Hands finished frames from the main thread to the GL thread without either one waiting. */
class FrameQueue {
    private val free = ArrayDeque(listOf(Frame(), Frame(), Frame()))
    private var ready: Frame? = null
    private var shown: Frame? = null

    @Synchronized
    fun acquire(): Frame? = free.removeFirstOrNull()

    @Synchronized
    fun publish(frame: Frame) {
        ready?.let { free.addLast(it) }
        ready = frame
    }

    /** Latest frame for drawing; the previous one is released once a newer one exists. */
    @Synchronized
    fun take(): Frame? {
        val next = ready ?: return shown
        shown?.let { free.addLast(it) }
        shown = next
        ready = null
        return next
    }
}
