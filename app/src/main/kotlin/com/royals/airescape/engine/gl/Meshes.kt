package com.royals.airescape.engine.gl

import com.royals.airescape.data.PlaneConfig
import com.royals.airescape.engine.gl.MeshBuilder.Companion.shade
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

/** Ids and builders for every object model. Models face north (-Z), Y is up, units are world units. */
object Meshes {
    const val PLANE_FIRST = 0
    const val PLANE_COUNT = 10
    const val MISSILE_HOMING = 10
    const val MISSILE_STRAIGHT = 11
    const val MISSILE_BOUNCING = 12
    const val MISSILE_CLUSTER = 13
    const val MISSILE_STEALTH = 14
    const val BOSS = 15
    const val BULLET = 16
    const val MINE = 17
    const val STAR = 18
    const val STAR_BIG = 19
    const val CAPSULE = 20
    const val RING = 21
    const val TURRET_BASE = 22
    const val TURRET_HEAD = 23
    const val DRONE = 24
    const val ORB = 25
    const val PYLON = 26
    const val HUB = 27
    const val CARRIER = 28
    const val PORTAL = 29
    const val RADAR = 30
    const val BOX = 31
    const val SPHERE = 32
    const val CLUSTER_MINI = 33
    /** Rock stack and its cap: footprint -50..50 on both axes, height 0..100. Scaled to fit each barrier. */
    const val ISLAND = 34
    const val ISLAND_TOP = 35
    const val COUNT = 36

    const val ISLAND_POINTS = 24

    private const val WHITE = 0xFFF5F7FA.toInt()
    private const val STEEL = 0xFF9AA6B2.toInt()
    private const val DARK = 0xFF2B323D.toInt()
    private const val GLASS = 0xFF1C3E63.toInt()
    private const val GOLD = 0xFFFFC928.toInt()

    fun build(id: Int): MeshBuilder {
        val m = MeshBuilder()
        m.material = when (id) {
            in PLANE_FIRST until PLANE_COUNT, BOSS, CARRIER, TURRET_BASE, PYLON, HUB, RADAR, DRONE -> MeshBuilder.METAL
            BOX, ISLAND, ISLAND_TOP -> MeshBuilder.MATTE
            else -> MeshBuilder.GLOSS
        }
        when (id) {
            in PLANE_FIRST until PLANE_COUNT -> plane(m, id)
            MISSILE_HOMING -> missile(m, 0xFFE8313A.toInt(), WHITE, 9f, 60f, 4)
            MISSILE_STRAIGHT -> missile(m, 0xFFFF8A1F.toInt(), 0xFF3A3F4A.toInt(), 7f, 76f, 3)
            MISSILE_BOUNCING -> {
                m.sphere(0f, 0f, 0f, 19f, 0xFF39D98A.toInt(), 8, 6, 0.35f)
                m.torus(23f, 4f, 0xFF0E5F3C.toInt(), 14, 4)
            }
            MISSILE_CLUSTER -> {
                missile(m, 0xFFB14BFF.toInt(), 0xFFFFD24A.toInt(), 13f, 56f, 4)
                for (k in 0 until 3) {
                    val a = k * 2f * PI.toFloat() / 3f + 0.5f
                    m.hull(cos(a) * 14f, arrayOf(
                        floatArrayOf(-20f, 0.1f, 0.1f, sin(a) * 14f), floatArrayOf(-8f, 5f, 5f, sin(a) * 14f),
                        floatArrayOf(18f, 5f, 5f, sin(a) * 14f), floatArrayOf(19f, 0.1f, 0.1f, sin(a) * 14f)
                    ), intArrayOf(0xFFFFD24A.toInt(), 0xFF7A2BC0.toInt()), 6)
                }
            }
            MISSILE_STEALTH -> {
                m.slab(floatArrayOf(0f, -40f, 26f, 26f, 0f, 14f), 0f, 11f, 0xFF3E4A63.toInt())
                m.box(0f, 5f, 8f, 5f, 4f, 22f, 0xFF7FE7FF.toInt(), 0.9f)
            }
            CLUSTER_MINI -> missile(m, 0xFFFFD24A.toInt(), 0xFFB14BFF.toInt(), 5f, 32f, 3)
            BOSS -> boss(m)
            BULLET -> m.hull(0f, arrayOf(
                floatArrayOf(-22f, 0.1f, 0.1f, 0f), floatArrayOf(-8f, 4.5f, 4.5f, 0f), floatArrayOf(18f, 1f, 1f, 0f)
            ), intArrayOf(0xFFC8FFDF.toInt(), 0xFF2BFF8F.toInt()), 6, 1f)
            MINE -> mine(m)
            STAR -> star(m, 25f, 10f, GOLD)
            STAR_BIG -> star(m, 35f, 13f, 0xFFFF9D1E.toInt())
            CAPSULE -> {
                m.torus(27f, 3.5f, WHITE, 22, 5, 0.35f)
                m.sphere(0f, 0f, 0f, 20f, 0xFFFFFFFF.toInt(), 8, 6, 0.45f)
            }
            RING -> {
                m.torus(118f, 10f, 0xFFFFFFFF.toInt(), 32, 6, 0.55f, 0xFF7C8796.toInt())
                for (k in 0 until 4) {
                    val a = k * PI.toFloat() / 2f + PI.toFloat() / 4f
                    m.box(cos(a) * 134f, sin(a) * 134f, 0f, 24f, 24f, 34f, STEEL)
                }
            }
            TURRET_BASE -> {
                m.frustum(0f, -34f, 0f, 40f, 30f, 26f, 0xFF59636F.toInt(), 8, topColor = 0xFF78838F.toInt())
                m.frustum(0f, -420f, 0f, 30f, 24f, 390f, 0xFF3F4853.toInt(), 6)
            }
            TURRET_HEAD -> {
                m.frustum(0f, -8f, 0f, 25f, 17f, 25f, 0xFFB43A3A.toInt(), 8, topColor = 0xFFD65353.toInt())
                m.box(-8f, 6f, -34f, 7f, 7f, 48f, DARK)
                m.box(8f, 6f, -34f, 7f, 7f, 48f, DARK)
                m.box(0f, 18f, -8f, 10f, 5f, 8f, 0xFFFF5252.toInt(), 1f)
            }
            DRONE -> {
                m.frustum(0f, -10f, 0f, 24f, 32f, 12f, 0xFF4A5566.toInt(), 8)
                m.frustum(0f, 2f, 0f, 32f, 15f, 14f, 0xFFEB8A2F.toInt(), 8, topColor = 0xFFFFB45E.toInt())
                m.sphere(0f, 14f, 0f, 9f, 0xFFFF4040.toInt(), 8, 4, 1f)
                for (k in 0 until 4) {
                    val a = k * PI.toFloat() / 2f + PI.toFloat() / 4f
                    m.box(cos(a) * 34f, 4f, sin(a) * 34f, 10f, 5f, 10f, DARK)
                    m.frustum(cos(a) * 46f, 5f, sin(a) * 46f, 18f, 18f, 4f, 0xFF8FA1B5.toInt(), 8)
                }
            }
            ORB -> m.sphere(0f, 0f, 0f, 11f, 0xFFFF6B3D.toInt(), 8, 5, 1f)
            PYLON -> {
                m.frustum(0f, -420f, 0f, 24f, 16f, 400f, 0xFF4A5462.toInt(), 6)
                m.frustum(0f, -22f, 0f, 27f, 27f, 44f, 0xFF6B7684.toInt(), 6, topColor = 0xFF96A3B2.toInt())
                m.sphere(0f, 24f, 0f, 14f, 0xFFFF2F4F.toInt(), 8, 4, 1f)
            }
            HUB -> {
                m.frustum(0f, -420f, 0f, 30f, 20f, 392f, 0xFF4A5462.toInt(), 8)
                m.frustum(0f, -26f, 0f, 38f, 30f, 38f, 0xFF77439A.toInt(), 8, topColor = 0xFFA56BCB.toInt())
                m.sphere(0f, 14f, 0f, 17f, 0xFFFF3D7F.toInt(), 10, 5, 1f)
            }
            CARRIER -> carrier(m)
            PORTAL -> {
                m.torus(150f, 15f, 0xFFFFFFFF.toInt(), 36, 6, 0.8f, 0xFF90A4AE.toInt())
                m.torus(120f, 5f, 0xFFFFFFFF.toInt(), 36, 4, 1f)
            }
            RADAR -> {
                m.frustum(0f, -420f, 0f, 34f, 16f, 396f, 0xFF535E6B.toInt(), 6)
                m.sphere(0f, 0f, 0f, 24f, 0xFFD9E1E8.toInt(), 10, 6)
                m.box(0f, 4f, -20f, 34f, 14f, 12f, 0xFFFF4040.toInt(), 0.8f)
            }
            ISLAND -> island(m)
            ISLAND_TOP -> islandTop(m)
            BOX -> m.block(0f, 0f, 0f, 1f, 1f, 1f, 0xFFFFFFFF.toInt())
            else -> m.sphere(0f, 0f, 0f, 1f, 0xFFFFFFFF.toInt(), 16, 10, 1f)
        }
        if (id != BOX && id != STAR && id != STAR_BIG) m.smooth()
        return m
    }

    private fun missile(m: MeshBuilder, body: Int, nose: Int, r: Float, len: Float, fins: Int) {
        val f = -len / 2f; val b = len / 2f
        m.hull(0f, arrayOf(
            floatArrayOf(f, 0.1f, 0.1f, 0f), floatArrayOf(f + r * 1.1f, r * 0.7f, r * 0.7f, 0f), floatArrayOf(f + r * 2f, r, r, 0f),
            floatArrayOf(f + len * 0.45f, r, r, 0f), floatArrayOf(f + len * 0.55f, r, r, 0f),
            floatArrayOf(b, r * 0.9f, r * 0.9f, 0f), floatArrayOf(b + 3f, r * 0.55f, r * 0.55f, 0f)
        ), intArrayOf(nose, nose, body, shade(body, 0.6f), body, DARK), 8)
        val step = 2f * PI.toFloat() / fins
        for (k in 0 until fins) {
            val a = k * step + (if (fins == 4) PI.toFloat() / 4f else PI.toFloat() / 2f)
            val c = cos(a); val s = sin(a)
            val o = r * 2.2f
            for (side in floatArrayOf(-50f, 50f)) {
                m.quad(
                    c * r * 0.8f, s * r * 0.8f, b - len * 0.30f, c * o, s * o, b - len * 0.06f,
                    c * o, s * o, b + 4f, c * r * 0.8f, s * r * 0.8f, b,
                    -s * side, c * side, b, shade(body, 0.8f)
                )
            }
        }
    }

    private fun boss(m: MeshBuilder) {
        val red = 0xFFB3202C.toInt(); val dark = 0xFF33131A.toInt()
        m.hull(0f, arrayOf(
            floatArrayOf(-105f, 0.1f, 0.1f, 0f), floatArrayOf(-82f, 20f, 17f, 0f), floatArrayOf(-45f, 34f, 27f, 0f),
            floatArrayOf(30f, 38f, 30f, 0f), floatArrayOf(72f, 28f, 23f, 0f), floatArrayOf(84f, 18f, 15f, 0f)
        ), intArrayOf(0xFFFFD0C4.toInt(), red, red, dark, DARK), 12)
        m.slab(floatArrayOf(20f, -25f, 98f, 48f, 98f, 74f, 20f, 52f), 0f, 13f, red)
        m.slab(floatArrayOf(60f, 14f, 104f, 48f, 104f, 58f, 60f, 32f), 5f, 9f, GOLD)
        m.fin(0f, floatArrayOf(18f, 24f, 78f, 24f, 88f, 82f, 66f, 82f), 8f, dark)
        for (s in floatArrayOf(-1f, 1f)) {
            m.box(s * 17f, 20f, -48f, 11f, 8f, 20f, 0xFFFFE24A.toInt(), 1f)
            m.hull(s * 62f, arrayOf(
                floatArrayOf(-10f, 0.1f, 0.1f, -10f), floatArrayOf(4f, 9f, 9f, -10f), floatArrayOf(66f, 9f, 9f, -10f), floatArrayOf(70f, 5f, 5f, -10f)
            ), intArrayOf(GOLD, dark, DARK), 8)
        }
    }

    private fun mine(m: MeshBuilder) {
        m.sphere(0f, 0f, 0f, 23f, 0xFF3A4250.toInt(), 10, 6, topColor = 0xFF515C6E.toInt())
        m.frustum(0f, 19f, 0f, 9f, 7f, 8f, 0xFFFF3040.toInt(), 8, 1f)
        for (k in 0 until 8) {
            val a = k * PI.toFloat() / 4f
            val y = if (k % 2 == 0) 6f else -8f
            val c = cos(a); val s = sin(a)
            for (t in intArrayOf(0, 1)) {
                val w = 6f
                m.tri(
                    c * 19f - s * w, y - w * t, s * 19f + c * w, c * 19f + s * w, y - w * t, s * 19f - c * w,
                    c * 38f, y, s * 38f, c * 19f, if (t == 0) y - 40f else y + 40f, s * 19f, 0xFFD3465A.toInt(), 0.25f
                )
            }
        }
    }

    private fun star(m: MeshBuilder, outer: Float, depth: Float, color: Int) {
        val n = 10
        for (i in 0 until n) {
            val a0 = i * 2f * PI.toFloat() / n + PI.toFloat() / 2f
            val a1 = (i + 1) * 2f * PI.toFloat() / n + PI.toFloat() / 2f
            val r0 = if (i % 2 == 0) outer else outer * 0.46f
            val r1 = if (i % 2 == 0) outer * 0.46f else outer
            for (s in floatArrayOf(-1f, 1f)) {
                m.tri(0f, 0f, depth * s, cos(a0) * r0, sin(a0) * r0, 0f, cos(a1) * r1, sin(a1) * r1, 0f, 0f, 0f, 0f,
                    if (i % 2 == 0) color else shade(color, 1.35f), 0.45f)
            }
        }
    }

    private fun carrier(m: MeshBuilder) {
        val hull = 0xFF55606E.toInt(); val deck = 0xFF39424E.toInt()
        // Deck sits just under the flight plane and extends north of the finish line.
        m.prism(floatArrayOf(0f, -760f, 90f, -700f, 190f, -480f, 210f, 90f, 0f, 90f), -46f, 26f, deck)
        m.prism(floatArrayOf(0f, -700f, 60f, -650f, 130f, -450f, 150f, 60f, 0f, 60f), -190f, 250f, hull)
        for (k in 0 until 9) m.box(0f, -31f, 40f - k * 82f, 9f, 3f, 44f, WHITE, 0.6f)
        for (s in floatArrayOf(-1f, 1f)) {
            for (k in 0 until 8) m.box(s * 176f, -28f, 60f - k * 74f, 9f, 9f, 9f, if (s < 0) 0xFFFF5252.toInt() else 0xFF37F29A.toInt(), 1f)
            m.box(s * 120f, -31f, -200f, 5f, 3f, 520f, 0xFFFFD24A.toInt(), 0.5f)
        }
        m.box(158f, 10f, -300f, 52f, 90f, 130f, STEEL, topColor = WHITE)
        m.box(158f, 70f, -290f, 36f, 40f, 60f, shade(STEEL, 0.8f), topColor = WHITE)
        m.box(158f, 36f, -238f, 54f, 10f, 8f, 0xFF7FE7FF.toInt(), 1f)
        m.frustum(158f, 90f, -290f, 5f, 2f, 70f, DARK, 5)
    }

    // ---- Planes ----

    private fun canopy(m: MeshBuilder, z: Float, y: Float, len: Float, w: Float, h: Float) {
        m.hull(0f, arrayOf(
            floatArrayOf(z - len / 2f, 0.1f, 0.1f, y), floatArrayOf(z - len * 0.2f, w * 0.85f, h * 0.85f, y),
            floatArrayOf(z + len * 0.1f, w, h, y), floatArrayOf(z + len / 2f, 0.1f, 0.1f, y)
        ), intArrayOf(0xFF6FB7E8.toInt(), GLASS, GLASS), 8, 0.12f)
    }

    private fun fuselage(m: MeshBuilder, main: Int, accent: Int, len: Float, w: Float, h: Float, noseLen: Float = 0.24f) {
        val f = -len / 2f
        m.hull(0f, arrayOf(
            floatArrayOf(f, 0.1f, 0.1f, -h * 0.15f), floatArrayOf(f + len * noseLen * 0.45f, w * 0.48f, h * 0.45f, -h * 0.1f),
            floatArrayOf(f + len * noseLen, w * 0.86f, h * 0.85f, 0f), floatArrayOf(f + len * 0.45f, w, h, 0f),
            floatArrayOf(f + len * 0.8f, w * 0.85f, h * 0.85f, 0f), floatArrayOf(f + len, w * 0.5f, h * 0.55f, h * 0.1f)
        ), intArrayOf(accent, main, main, main, shade(main, 0.85f)), 10)
    }

    private fun engine(m: MeshBuilder, x: Float, y: Float, z0: Float, z1: Float, r: Float, color: Int) {
        m.hull(x, arrayOf(
            floatArrayOf(z0, r * 0.7f, r * 0.7f, y), floatArrayOf(z0 + 5f, r, r, y), floatArrayOf(z1 - 7f, r, r, y),
            floatArrayOf(z1, r * 0.72f, r * 0.72f, y), floatArrayOf(z1 - 3f, 0.1f, 0.1f, y)
        ), intArrayOf(DARK, color, DARK, 0xFFFFA23C.toInt()), 8)
        // Dull dark intake with a fan hub
        val before = m.material
        m.material = MeshBuilder.MATTE
        m.hull(x, arrayOf(floatArrayOf(z0 + 1f, 0.1f, 0.1f, y), floatArrayOf(z0 + 2.5f, r * 0.76f, r * 0.76f, y)), intArrayOf(0xFF0C0F14.toInt()), 8)
        m.sphere(x, y, z0 + 0.5f, r * 0.22f, STEEL, 6, 3)
        m.material = before
    }

    /**
     * Point [k] of [ISLAND_POINTS] on the outline of a barrier, as x and z in -0.5..0.5. It never
     * falls inside the bevelled outline used for collisions.
     */
    fun islandEdge(k: Int): FloatArray {
        val per = ISLAND_POINTS / 4
        val corner = (k % ISLAND_POINTS) / per; val a = ((k % per) / (per - 1f) + corner) * PI.toFloat() / 2f
        val sx = if (corner == 0 || corner == 3) 1f else -1f; val sz = if (corner < 2) 1f else -1f
        return floatArrayOf(sx * 0.36f + cos(a) * 0.14f, sz * 0.43f + sin(a) * 0.07f)
    }

    private fun wobble(k: Int, i: Int): Float {
        var h = ((k % ISLAND_POINTS) * 7919 + i * 104729 + 17) * 1274126177
        h = h xor (h ushr 15)
        return (h and 0xFFFF) / 65535f
    }

    private fun island(m: MeshBuilder) {
        // At and just below flight height the sides are straight, so what is seen is what is hit
        val ys = floatArrayOf(0f, 12f, 24f, 36f, 48f, 60f, 72f, 82f, 90f, 100f)
        fun point(k: Int, i: Int): FloatArray {
            val e = islandEdge(k)
            val out = if (i >= ys.size - 2) 100f else 100f + (1f - ys[i] / 90f) * 16f + (wobble(k / 2, i) - 0.5f) * 13f
            return floatArrayOf(e[0] * out, ys[i], e[1] * out)
        }
        for (i in 0 until ys.size - 1) for (k in 0 until ISLAND_POINTS) {
            val a = point(k, i); val b = point(k + 1, i); val c = point(k + 1, i + 1); val d = point(k, i + 1)
            val tone = (0.42f + 0.5f * ys[i] / 100f) * (0.84f + 0.32f * wobble(i * 3, i))
            m.quad(a[0], a[1], a[2], b[0], b[1], b[2], c[0], c[1], c[2], d[0], d[1], d[2], 0f, ys[i], 0f, shade(WHITE, tone))
        }
    }

    private fun islandTop(m: MeshBuilder) {
        val scale = floatArrayOf(100f, 88f, 64f, 34f, 0f); val rise = floatArrayOf(0f, 36f, 62f, 84f, 92f)
        fun point(k: Int, i: Int): FloatArray {
            val e = islandEdge(k)
            return floatArrayOf(e[0] * scale[i], rise[i] + if (i in 1..3) (wobble(k / 2, i + 20) - 0.5f) * 26f else 0f, e[1] * scale[i])
        }
        for (i in 0 until 4) for (k in 0 until ISLAND_POINTS) {
            val a = point(k, i); val b = point(k + 1, i); val c = point(k + 1, i + 1); val d = point(k, i + 1)
            val col = shade(WHITE, 0.82f + i * 0.05f)
            m.tri(a[0], a[1], a[2], b[0], b[1], b[2], c[0], c[1], c[2], 0f, -900f, 0f, col)
            if (i < 3) m.tri(a[0], a[1], a[2], c[0], c[1], c[2], d[0], d[1], d[2], 0f, -900f, 0f, col)
        }
    }

    /** Streamlined tank or missile. */
    private fun pod(m: MeshBuilder, x: Float, y: Float, z0: Float, z1: Float, r: Float, nose: Int, body: Int) =
        m.hull(x, arrayOf(
            floatArrayOf(z0, 0.1f, 0.1f, y), floatArrayOf(z0 + r * 2f, r, r, y),
            floatArrayOf(z1 - r * 2f, r, r, y), floatArrayOf(z1, r * 0.4f, r * 0.4f, y), floatArrayOf(z1 + 0.5f, 0.1f, 0.1f, y)
        ), intArrayOf(nose, body, body, body))

    private fun plane(m: MeshBuilder, id: Int) {
        val cfg = PlaneConfig.PLANES[id.coerceIn(0, PlaneConfig.PLANES.size - 1)]
        val a = cfg.colorPrimary.toInt()
        val b = shade(cfg.colorSecondary.toInt(), 0.82f)
        when (id) {
            0 -> { // Rookie: friendly propeller trainer
                fuselage(m, WHITE, a, 92f, 11f, 11f)
                m.slab(floatArrayOf(6f, -20f, 62f, -13f, 62f, 5f, 6f, 10f), -2f, 6f, a, 0.08f, tip = b, tipFrom = 44f)
                m.slab(floatArrayOf(2f, 32f, 25f, 36f, 25f, 47f, 2f, 47f), 3f, 4f, a)
                m.fin(0f, floatArrayOf(26f, 6f, 46f, 6f, 50f, 28f, 40f, 28f), 4f, b)
                canopy(m, -6f, 9f, 30f, 7f, 8f)
                m.frustum(0f, -4f, -46f, 4f, 4f, 8f, DARK, 6)
            }
            1 -> { // Air Force: four-engine heavy
                fuselage(m, a, b, 112f, 13f, 13f, 0.18f)
                m.slab(floatArrayOf(8f, -20f, 72f, 14f, 72f, 26f, 8f, 12f), 5f, 7f, a)
                for (s in floatArrayOf(-1f, 1f)) {
                    engine(m, s * 28f, -2f, -20f, 14f, 6f, b); engine(m, s * 50f, 0f, -8f, 24f, 6f, b)
                }
                m.slab(floatArrayOf(2f, 38f, 28f, 50f, 28f, 58f, 2f, 56f), 26f, 4f, b)
                m.fin(0f, floatArrayOf(30f, 8f, 54f, 8f, 58f, 30f, 46f, 30f), 5f, a)
                canopy(m, -40f, 8f, 20f, 8f, 6f)
            }
            2 -> { // Aircraft: swept business jet
                fuselage(m, WHITE, a, 112f, 11f, 11f, 0.28f)
                m.slab(floatArrayOf(6f, -16f, 62f, 22f, 62f, 32f, 6f, 14f), -3f, 6f, a, 0.07f)
                m.box(0f, 0f, 6f, 23f, 4f, 50f, a)
                for (s in floatArrayOf(-1f, 1f)) engine(m, s * 18f, 6f, 16f, 42f, 7f, b)
                m.fin(0f, floatArrayOf(30f, 8f, 54f, 8f, 62f, 34f, 50f, 34f), 4f, a)
                m.slab(floatArrayOf(0f, 48f, 24f, 58f, 24f, 65f, 0f, 62f), 34f, 3.5f, b)
                canopy(m, -34f, 7f, 22f, 7f, 5f)
            }
            3 -> { // Tejas: compound delta
                fuselage(m, a, WHITE, 108f, 10f, 10f, 0.32f)
                m.slab(floatArrayOf(6f, -28f, 22f, -6f, 52f, 34f, 52f, 40f, 6f, 40f), -1f, 6f, b, tip = 0xFFFFA23C.toInt(), tipFrom = 38f)
                m.fin(0f, floatArrayOf(12f, 8f, 48f, 8f, 58f, 38f, 44f, 38f), 4f, a)
                engine(m, 0f, 0f, 34f, 58f, 9f, STEEL)
                canopy(m, -22f, 8f, 30f, 6.5f, 7f)
            }
            4 -> { // Jet: twin-tail stealth fighter
                fuselage(m, shade(a, 0.9f), a, 112f, 15f, 9f, 0.36f)
                m.slab(floatArrayOf(10f, -24f, 56f, 20f, 52f, 34f, 10f, 40f), 0f, 6f, a)
                m.slab(floatArrayOf(10f, 36f, 36f, 52f, 32f, 62f, 10f, 56f), 0f, 4f, b)
                for (s in floatArrayOf(-1f, 1f)) {
                    m.fin(s * 13f, floatArrayOf(22f, 6f, 46f, 6f, 54f, 30f, 42f, 30f), 3.5f, b, 0.45f)
                    engine(m, s * 8f, 0f, 38f, 60f, 7f, STEEL)
                }
                canopy(m, -22f, 7f, 32f, 6.5f, 7f)
            }
            5 -> { // Rafale: delta with canards
                fuselage(m, a, WHITE, 116f, 12f, 10f, 0.32f)
                m.slab(floatArrayOf(8f, -14f, 56f, 36f, 56f, 44f, 8f, 44f), -1f, 6f, a, tip = WHITE, tipFrom = 40f)
                m.slab(floatArrayOf(8f, -34f, 28f, -18f, 28f, -12f, 8f, -18f), 6f, 3.5f, b)
                m.fin(0f, floatArrayOf(14f, 8f, 48f, 8f, 60f, 42f, 46f, 42f), 4f, b)
                for (s in floatArrayOf(-1f, 1f)) engine(m, s * 7f, 0f, 38f, 60f, 6.5f, STEEL)
                canopy(m, -24f, 8f, 30f, 6.5f, 7f)
            }
            6 -> { // Magnet: twin boom with collector ring
                fuselage(m, a, WHITE, 82f, 12f, 11f)
                m.slab(floatArrayOf(6f, -18f, 62f, -8f, 62f, 8f, 6f, 14f), 0f, 6f, a)
                for (s in floatArrayOf(-1f, 1f)) {
                    pod(m, s * 30f, 1f, -15f, 59f, 4.2f, b, b)
                    m.fin(s * 30f, floatArrayOf(40f, 4f, 58f, 4f, 60f, 24f, 50f, 24f), 4f, a)
                    pod(m, s * 60f, 2f, -32f, 6f, 5f, WHITE, 0xFFD8323A.toInt())
                }
                m.slab(floatArrayOf(0f, 46f, 30f, 46f, 30f, 57f, 0f, 57f), 8f, 4f, b)
                canopy(m, -12f, 9f, 28f, 7f, 7f)
            }
            7 -> { // Guardian: armoured attack plane
                fuselage(m, a, WHITE, 104f, 13f, 12f, 0.2f)
                m.slab(floatArrayOf(8f, -14f, 68f, -9f, 68f, 8f, 8f, 14f), -3f, 8f, b, 0.04f, tip = WHITE, tipFrom = 56f)
                for (s in floatArrayOf(-1f, 1f)) {
                    engine(m, s * 18f, 12f, 8f, 40f, 9f, WHITE)
                    m.fin(s * 30f, floatArrayOf(40f, 0f, 58f, 0f, 60f, 26f, 48f, 26f), 4f, b)
                }
                m.slab(floatArrayOf(0f, 42f, 32f, 42f, 32f, 56f, 0f, 56f), 3f, 5f, a)
                canopy(m, -30f, 9f, 24f, 7.5f, 7f)
            }
            8 -> { // Fortune: gilded single-engine fighter
                fuselage(m, a, GOLD, 112f, 11f, 10f, 0.32f)
                m.slab(floatArrayOf(8f, -20f, 54f, 14f, 54f, 24f, 8f, 26f), 0f, 5f, GOLD)
                m.slab(floatArrayOf(8f, 34f, 30f, 48f, 30f, 55f, 8f, 53f), 0f, 4f, a)
                m.box(0f, -9f, -6f, 13f, 8f, 34f, b)
                m.fin(0f, floatArrayOf(20f, 8f, 48f, 8f, 58f, 40f, 46f, 40f), 4f, GOLD)
                engine(m, 0f, 0f, 38f, 60f, 9f, STEEL)
                for (s in floatArrayOf(-1f, 1f)) pod(m, s * 54f, 0f, 0f, 34f, 2.6f, STEEL, WHITE)
                canopy(m, -24f, 8f, 32f, 6.5f, 7.5f)
            }
            else -> { // Phoenix: forward-swept flame wing
                fuselage(m, a, GOLD, 118f, 12f, 10f, 0.34f)
                m.slab(floatArrayOf(8f, 6f, 60f, -26f, 62f, -12f, 8f, 38f), 0f, 6f, a, tip = GOLD, tipFrom = 40f)
                m.slab(floatArrayOf(8f, -34f, 26f, -26f, 26f, -20f, 8f, -20f), 5f, 3.5f, GOLD)
                for (s in floatArrayOf(-1f, 1f)) {
                    m.fin(s * 12f, floatArrayOf(24f, 6f, 48f, 6f, 60f, 34f, 48f, 34f), 3.5f, 0xFFFF9D1E.toInt(), 0.4f)
                    engine(m, s * 7f, 0f, 38f, 62f, 6.5f, STEEL)
                }
                canopy(m, -26f, 8f, 30f, 6.5f, 7f)
            }
        }
    }
}
