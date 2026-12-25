package com.royals.airescape.screen

import com.royals.airescape.engine.gl.Frame
import kotlin.math.cos
import kotlin.math.sin

/** Engine flames and propeller discs, shared by gameplay and the menus. */
object PlaneFx {
    /** Exhaust offsets per plane id: x of each nozzle, then height and tail position. */
    private val nozzles = arrayOf(
        floatArrayOf(), floatArrayOf(-28f, 28f, -50f, 50f), floatArrayOf(-18f, 18f), floatArrayOf(0f), floatArrayOf(-8f, 8f),
        floatArrayOf(-7f, 7f), floatArrayOf(0f), floatArrayOf(-18f, 18f), floatArrayOf(0f), floatArrayOf(-7f, 7f)
    )
    private val tail = floatArrayOf(46f, 20f, 44f, 60f, 62f, 62f, 42f, 42f, 62f, 64f)
    private val lift = floatArrayOf(0f, 0f, 6f, 0f, 0f, 0f, 0f, 12f, 0f, 0f)

    fun exhaust(f: Frame, id: Int, x: Float, y: Float, z: Float, yaw: Float, roll: Float, t: Float, boost: Boolean) {
        val fx = -sin(yaw); val fz = -cos(yaw) // forward
        val rx = cos(yaw); val rz = -sin(yaw) // right
        if (id == 0) {
            f.sprite(x + fx * 52f, y, z + fz * 52f, 30f, -1, 0.35f + 0.1f * sin(t * 70f), Frame.RING, false)
            f.sprite(x + fx * 52f, y, z + fz * 52f, 26f, 0xFFB0C4D8.toInt(), 0.22f, Frame.GLOW, false)
            if (!boost) return
        }
        val flicker = 0.85f + 0.15f * sin(t * 61f) * sin(t * 37f)
        val len = (if (boost) 95f else 44f) * flicker
        val outer = if (boost) 0xFF4FA8FF.toInt() else 0xFFFF7A2E.toInt()
        for (n in if (id == 0) floatArrayOf(0f) else nozzles[id.coerceIn(0, 9)]) {
            val h = y - n * sin(roll) + lift[id] * cos(roll)
            val px = x + rx * n * cos(roll) - fx * tail[id]
            val pz = z + rz * n * cos(roll) - fz * tail[id]
            f.beam(px, h, pz, px - fx * len, h, pz - fz * len, if (boost) 13f else 9f, outer, 0.95f, 0f)
            f.beam(px, h, pz, px - fx * len * 0.55f, h, pz - fz * len * 0.55f, 5f, 0xFFFFF3D0.toInt(), 1f, 0f)
            f.sprite(px, h, pz, if (boost) 24f else 15f, outer, 0.6f)
        }
    }
}
