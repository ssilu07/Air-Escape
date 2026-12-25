package com.royals.airescape.engine.gl

import com.royals.airescape.engine.gl.MeshBuilder.Companion.mix
import com.royals.airescape.engine.gl.MeshBuilder.Companion.shade
import com.royals.airescape.level.CorridorPath
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.floor
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * Generates the landscape in square chunks. Immutable after construction, so chunks can be built
 * on a worker thread. The flight plane is height 0 and the ground lies around [BASE].
 *
 * With a [path] the landscape is a canyon whose rock faces cross height 0 exactly at the
 * collision walls, so what the player sees is what they can hit.
 */
class Terrain(val theme: Int, private val path: CorridorPath?, private val seed: Int) {
    private val pal = Palette.of(theme)

    fun heightAt(x: Float, z: Float): Float {
        if (path != null) {
            val l = path.getLeftWallX(z); val r = path.getRightWallX(z)
            return if (x in l..r) floorHeight(x, z) else WALL_TOP
        }
        return maxOf(openHeight(x, z), if (hasWater()) WATER else -9999f)
    }

    private fun hasWater() = theme == 0 || theme == 4 || theme == 5

    private fun floorHeight(x: Float, z: Float): Float {
        val n = fbm(x / 420f, z / 420f)
        if (!hasWater() || path == null) return BASE + n * if (theme == 2) 10f else 84f
        // A river winds along the valley, with banks rising toward the rock
        val hw = path.halfWidth(z)
        val river = path.centerX(z) + sin(z / 760f + seed) * hw * 0.34f + sin(z / 310f) * hw * 0.10f
        val d = abs(x - river)
        return BASE - 46f + smooth(hw * 0.12f, hw * 0.40f, d) * 52f + smooth(hw * 0.38f, hw * 0.85f, d) * 34f + n * 26f
    }

    private fun openHeight(x: Float, z: Float): Float {
        val broad = fbm(x / 1500f, z / 1500f)
        val fine = fbm(x / 430f + 40f, z / 430f - 17f)
        return when (theme) {
            0 -> BASE - 150f + smooth(0.44f, 0.72f, broad) * 270f + fine * 60f * smooth(0.46f, 0.6f, broad)
            1 -> BASE + fine * 40f + smooth(0.56f, 0.60f, broad) * 130f + smooth(0.68f, 0.71f, broad) * 110f
            2 -> BASE + fine * 8f
            3 -> BASE - 30f + abs(fine - 0.5f) * 210f + smooth(0.6f, 0.75f, broad) * 120f
            4 -> BASE - 170f + smooth(0.60f, 0.66f, broad) * 240f + fine * 50f * smooth(0.6f, 0.66f, broad)
            else -> BASE - 70f + broad * 190f + fine * 60f
        }
    }

    // ---- Colour ----

    /** Natural ground colour with soft borders between sand, grass, rock and snow. [up] is the normal's height. */
    private fun groundColour(x: Float, z: Float, h: Float, up: Float): Int {
        val rel = h - BASE
        val n = fbm(x / 190f + 11f, z / 190f)
        val steep = smooth(0.16f, 0.42f, 1f - up)
        val c = when (theme) {
            0 -> {
                val grass = mix(shade(pal.high, 0.72f), shade(pal.high, 1.10f), n)
                val sand = mix(shade(pal.ground, 0.62f), pal.ground, smooth(-6f, 12f, rel))
                val low = mix(sand, grass, smooth(8f, 30f, rel + (n - 0.5f) * 34f))
                mix(mix(low, pal.peak, smooth(120f, 190f, rel + n * 50f)), shade(pal.peak, 0.8f), steep)
            }
            1 -> {
                val flat = mix(mix(pal.ground, pal.high, n), pal.peak, smooth(130f, 260f, rel) * 0.6f)
                mix(flat, strata(h, x + z), steep)
            }
            2 -> mix(pal.ground, pal.high, n * 0.5f)
            3 -> mix(mix(pal.ground, pal.high, n), pal.peak, (rel - 20f) / 190f)
            4 -> mix(mix(shade(pal.high, 0.92f), pal.peak, n), shade(pal.ground, 0.7f), steep)
            else -> {
                val grass = mix(shade(pal.ground, 0.74f), shade(pal.high, 1.12f), n)
                mix(mix(shade(pal.ground, 0.7f), grass, smooth(-2f, 26f, rel)), pal.wall, steep * 0.8f)
            }
        }
        return shade(c, 0.90f + n * 0.18f)
    }

    /** Layered rock: bands of lighter and darker stone that wander slightly. */
    private fun strata(y: Float, along: Float): Int {
        val v = noise(y / 23f + sin(along / 420f) * 0.8f, along / 1500f) * 0.7f + noise(y / 8f, along / 260f) * 0.3f
        return mix(shade(pal.wall, 0.62f), shade(pal.wall, 1.16f), v)
    }

    /** The landscape of one square, plus soft shadows that are blended over it. */
    class Chunk(val solid: MeshBuilder, val decals: MeshBuilder)

    fun buildChunk(cx: Int, cz: Int): Chunk {
        val c = Chunk(MeshBuilder(if (path != null) 16000 else 12000), MeshBuilder(1500))
        if (path != null) canyon(c, cz) else open(c, cx, cz)
        return c
    }

    val isCanyon get() = path != null

    // ---- Open landscape ----

    private fun open(ch: Chunk, cx: Int, cz: Int) {
        val m = ch.solid
        val x0 = cx * SIZE; val z0 = cz * SIZE
        val n = 20
        val s = SIZE / n
        // One extra row on every side, so normals match across chunk borders
        val h = Array(n + 3) { i -> FloatArray(n + 3) { k -> openHeight(x0 + (i - 1) * s, z0 + (k - 1) * s) } }
        val nx = Array(n + 1) { i -> FloatArray(n + 1) { k -> h[i][k + 1] - h[i + 2][k + 1] } }
        val nz = Array(n + 1) { i -> FloatArray(n + 1) { k -> h[i + 1][k] - h[i + 1][k + 2] } }
        val col = Array(n + 1) { i -> IntArray(n + 1) { k ->
            val a = nx[i][k]; val b = nz[i][k]
            groundColour(x0 + i * s, z0 + k * s, h[i + 1][k + 1], 2f * s / sqrt(a * a + b * b + 4f * s * s))
        } }
        fun put(i: Int, k: Int) = m.vertex(x0 + i * s, h[i + 1][k + 1], z0 + k * s, nx[i][k], 2f * s, nz[i][k], col[i][k])
        for (i in 0 until n) for (k in 0 until n) {
            if (hasWater() && maxOf(h[i + 1][k + 1], h[i + 2][k + 1], maxOf(h[i + 1][k + 2], h[i + 2][k + 2])) < WATER) continue
            put(i, k); put(i + 1, k); put(i + 1, k + 1)
            put(i, k); put(i + 1, k + 1); put(i, k + 1)
        }
        if (hasWater()) {
            m.material = MeshBuilder.WATER
            fun wet(i: Int, k: Int) = water(m, x0 + i * s, z0 + k * s, h[i + 1][k + 1])
            for (i in 0 until n) for (k in 0 until n) {
                if (minOf(h[i + 1][k + 1], h[i + 2][k + 1], minOf(h[i + 1][k + 2], h[i + 2][k + 2])) > WATER + 6f) continue
                wet(i, k); wet(i + 1, k); wet(i + 1, k + 1)
                wet(i, k); wet(i + 1, k + 1); wet(i, k + 1)
            }
            m.material = MeshBuilder.MATTE
        }
        if (theme == 2) roads(m, x0, z0)
        props(ch, x0, z0, 26)
    }

    /** Deep water is dark, shallows are bright, and foam gathers where the ground comes up. */
    private fun water(m: MeshBuilder, x: Float, z: Float, ground: Float) {
        val depth = WATER - ground
        val v = fbm(x / 900f, z / 900f)
        val deep = shade(pal.low, 0.62f + v * 0.25f)
        val shallow = mix(pal.low, pal.ground, 0.45f)
        m.vertex(x, WATER, z, 0f, 1f, 0f, mix(shallow, deep, smooth(4f, 90f, depth)), 1f - smooth(-4f, 26f, depth))
    }

    private fun roads(m: MeshBuilder, x0: Float, z0: Float) {
        val y = BASE + 12f
        val tar = 0xFF14181F.toInt()
        m.block(x0 + 30f, y, z0 + SIZE / 2, 62f, 2f, SIZE, tar)
        m.block(x0 + SIZE / 2, y + 0.5f, z0 + 30f, SIZE, 2f, 62f, tar)
        val kx = x0.toInt(); val kz = z0.toInt()
        for (k in 0 until 20) {
            m.block(x0 + 30f, y + 2f, z0 + 25f + k * 50f, 2.5f, 1f, 24f, 0xFF8D93A0.toInt())
            m.block(x0 + 25f + k * 50f, y + 2.5f, z0 + 30f, 24f, 1f, 2.5f, 0xFF8D93A0.toInt())
        }
        // Traffic: white lights one way, red the other
        for (k in 0 until 9) {
            val a = 70f + hash(kx + k, kz) * 900f; val b = 70f + hash(kx, kz + k * 3) * 900f
            car(m, x0 + 17f, y, z0 + a, 0f, 1f); car(m, x0 + 43f, y, z0 + b, 0f, -1f)
            car(m, x0 + b, y, z0 + 17f, 1f, 0f); car(m, x0 + a, y, z0 + 43f, -1f, 0f)
        }
    }

    private fun car(m: MeshBuilder, x: Float, y: Float, z: Float, dx: Float, dz: Float) {
        val along = dx != 0f
        val w = if (along) 20f else 9f; val d = if (along) 9f else 20f
        val paint = if (hash(x.toInt(), z.toInt()) < 0.5f) 0xFF3B4252.toInt() else 0xFF8E98A8.toInt()
        m.block(x, y + 5f, z, w, 6f, d, paint)
        m.block(x - dx * 1f, y + 9f, z - dz * 1f, w * 0.55f, 5f, d * 0.55f, 0xFF10151E.toInt())
        for (e in floatArrayOf(-3f, 3f)) {
            val ox = if (along) 0f else e; val oz = if (along) e else 0f
            m.block(x + dx * 10.5f + ox, y + 5f, z + dz * 10.5f + oz, 2.4f, 2.4f, 2.4f, 0xFFFFF2D0.toInt(), 1f)
            m.block(x - dx * 10.5f + ox, y + 5f, z - dz * 10.5f + oz, 2.4f, 2.4f, 2.4f, 0xFFFF2A22.toInt(), 1f)
        }
    }

    private fun props(ch: Chunk, x0: Float, z0: Float, count: Int) {
        val kx = x0.toInt(); val kz = z0.toInt()
        for (i in 0 until count) {
            val x: Float; val z: Float
            if (theme == 2) { // City blocks on a grid
                if (i >= 25) continue
                x = x0 + 155f + (i % 5) * 182f; z = z0 + 155f + (i / 5) * 182f
            } else {
                x = x0 + hash(kx + i * 31, kz + 7) * SIZE; z = z0 + hash(kx + 13, kz + i * 57) * SIZE
            }
            prop(ch, x, openHeight(x, z), z, hash(kx + i * 7, kz + i * 3), hash(kx - i * 5, kz + i * 11), 128f)
        }
    }

    /** Soft dark patch on the ground, stretched away from the sun. */
    private fun shadow(ch: Chunk, x: Float, y: Float, z: Float, r: Float, height: Float, strength: Float = 0.5f) {
        val m = ch.decals
        val len = sqrt(pal.sunX * pal.sunX + pal.sunZ * pal.sunZ)
        val dx = -pal.sunX / len; val dz = -pal.sunZ / len
        val long = r + (height * len / pal.sunY * 0.42f).coerceAtMost(r * 1.8f)
        val ox = x + dx * (long - r) * 0.75f; val oz = z + dz * (long - r) * 0.75f
        val n = 10
        fun ring(k: Int, f: Float): FloatArray {
            val a = k * 2f * PI.toFloat() / n
            val u = cos(a) * long * f; val v = sin(a) * r * f
            val px = ox + dx * u - dz * v; val pz = oz + dz * u + dx * v
            return floatArrayOf(px, (if (path == null) maxOf(openHeight(px, pz), y - 40f) else y) + 5f, pz)
        }
        fun put(p: FloatArray, a: Float) = m.vertex(p[0], p[1], p[2], 0f, 1f, 0f, 0xFF050A12.toInt(), a)
        val mid = floatArrayOf(ox, y + 5f, oz)
        for (k in 0 until n) {
            val a = ring(k, 0.62f); val b = ring(k + 1, 0.62f); val c = ring(k, 1.25f); val d = ring(k + 1, 1.25f)
            put(mid, strength); put(a, strength * 0.8f); put(b, strength * 0.8f)
            put(a, strength * 0.8f); put(c, 0f); put(d, 0f)
            put(a, strength * 0.8f); put(d, 0f); put(b, strength * 0.8f)
        }
    }

    /** One piece of scenery. Everything stays well below the flight plane. */
    private fun prop(ch: Chunk, x: Float, y: Float, z: Float, r1: Float, r2: Float, room: Float) {
        val m = ch.solid
        val limit = -70f - y
        if (limit < 40f) return
        when (theme) {
            0 -> if (y > WATER + 18f) {
                val s = 0.8f + r2 * 0.7f
                if (r1 < 0.42f) { shadow(ch, x, y, z, 30f * s, 90f * s); conifer(m, x, y, z, s, 0xFF1E4A2C.toInt(), 0xFF4E8148.toInt(), r1) }
                else if (r1 < 0.80f) { shadow(ch, x, y, z, 40f * s, 80f * s); broadleaf(m, x, y, z, s, 0xFF264D22.toInt(), 0xFF7A9C49.toInt(), r1) }
                else { val r = 18f + r2 * 34f; shadow(ch, x, y, z, r, r); rock(m, x, y, z, r, pal.peak, r1) }
            } else if (r1 > 0.93f && y < WATER - 60f) boat(ch, x, z, r2)
            1 -> if (r1 < 0.42f) { val s = 0.7f + r2 * 0.6f; shadow(ch, x, y, z, 15f * s, 75f * s); cactus(m, x, y, z, s) }
                else if (r1 < 0.58f) { val h = minOf(limit, 100f + r2 * 190f); shadow(ch, x, y, z, 74f, h, 0.55f); butte(m, x, y, z, h, 52f + r2 * 30f, r1) }
                else { val r = 10f + r2 * 26f; shadow(ch, x, y, z, r, r); rock(m, x, y, z, r, pal.wall, r1) }
            2 -> building(m, x, y, z, r1, r2, limit, room)
            3 -> if (r1 < 0.6f) { val h = minOf(limit, 60f + r2 * 170f); shadow(ch, x, y, z, 30f, h); crystal(m, x, y, z, h, r1) }
                else { val r = 18f + r2 * 40f; shadow(ch, x, y, z, r, r); rock(m, x, y, z, r, pal.wall, r1) }
            4 -> if (y > WATER + 10f) { val r = 22f + r2 * 42f; shadow(ch, x, y, z, r, r, 0.35f); rock(m, x, y, z, r, 0xFFC9D8E2.toInt(), r1) }
                else if (r1 > 0.86f) iceberg(m, x, z, 34f + r2 * 70f, r1) else if (r1 < 0.05f) boat(ch, x, z, r2)
            else -> if (y > WATER + 12f) {
                val s = 0.8f + r2 * 0.7f
                if (r1 < 0.62f) { shadow(ch, x, y, z, 42f * s, 80f * s); blossom(m, x, y, z, s, r1) }
                else if (r1 < 0.84f) { shadow(ch, x, y, z, 40f * s, 80f * s); broadleaf(m, x, y, z, s, 0xFF33552C.toInt(), 0xFF87A457.toInt(), r1) }
                else { val r = 14f + r2 * 24f; shadow(ch, x, y, z, r, r); rock(m, x, y, z, r, 0xFF8A8286.toInt(), r1) }
            }
        }
    }

    private fun trunk(m: MeshBuilder, x: Float, y: Float, z: Float, r: Float, h: Float, c: Int) =
        m.lathe(x, z, floatArrayOf(y - 8f, y + 6f, y + h), floatArrayOf(r * 1.5f, r, r * 0.7f), intArrayOf(shade(c, 0.6f), c, shade(c, 0.7f)), 6)

    /** Irregular leafy or stony ball, darker underneath. */
    private fun blob(m: MeshBuilder, x: Float, y: Float, z: Float, r: Float, tall: Float, low: Int, top: Int, seed: Int, wobble: Float, sides: Int = 8) {
        val ys = FloatArray(6); val rs = FloatArray(6); val cs = IntArray(6)
        for (i in 0..5) {
            val a = PI.toFloat() * (i / 5f - 0.5f)
            ys[i] = y + sin(a) * r * tall; rs[i] = (cos(a) * r).coerceAtLeast(0.02f)
            cs[i] = mix(low, top, smooth(0.15f, 0.95f, i / 5f))
        }
        m.lathe(x, z, ys, rs, cs, sides, wobble, seed, seed * 0.7f)
    }

    private fun broadleaf(m: MeshBuilder, x: Float, y: Float, z: Float, s: Float, low: Int, top: Int, r: Float) {
        val seed = (r * 9999f).toInt()
        trunk(m, x, y, z, 5f * s, 44f * s, 0xFF5B4330.toInt())
        m.material = MeshBuilder.LEAF
        val turn = r * 40f
        blob(m, x, y + 62f * s, z, 34f * s, 0.80f, low, top, seed, 0.17f, 9)
        for (k in 0 until 3) {
            val a = turn + k * 2.1f
            blob(m, x + cos(a) * 24f * s, y + (48f + k * 6f) * s, z + sin(a) * 24f * s, (22f + k * 2f) * s, 0.78f, low, shade(top, 0.86f + k * 0.08f), seed + k, 0.18f, 7)
        }
        m.material = MeshBuilder.MATTE
    }

    private fun conifer(m: MeshBuilder, x: Float, y: Float, z: Float, s: Float, low: Int, top: Int, r: Float) {
        val seed = (r * 9999f).toInt()
        trunk(m, x, y, z, 5f * s, 30f * s, 0xFF4E3A2A.toInt())
        m.material = MeshBuilder.LEAF
        for (k in 0 until 5) {
            val base = y + (14f + k * 19f) * s; val w = (35f - k * 6.2f) * s
            m.lathe(x, z, floatArrayOf(base - 5f * s, base + 8f * s, base + 34f * s), floatArrayOf(w, w * 0.62f, 0.02f),
                intArrayOf(mix(low, top, 0.25f + k * 0.12f), low, mix(low, top, 0.2f)), 11, 0.24f, seed + k, k * 0.5f)
        }
        m.material = MeshBuilder.MATTE
    }

    private fun blossom(m: MeshBuilder, x: Float, y: Float, z: Float, s: Float, r: Float) {
        val pink = if (r < 0.2f) 0xFFF6CADA.toInt() else if (r < 0.42f) 0xFFF0B2C9.toInt() else 0xFFE59AB6.toInt()
        broadleaf(m, x, y, z, s * 1.05f, mix(shade(pink, 0.55f), 0xFF7A4358.toInt(), 0.4f), pink, r)
    }

    private fun cactus(m: MeshBuilder, x: Float, y: Float, z: Float, s: Float) {
        val lo = 0xFF3B5A34.toInt(); val hi = 0xFF7E9A5E.toInt()
        fun stem(px: Float, pz: Float, y0: Float, y1: Float, r: Float) = m.lathe(px, pz,
            floatArrayOf(y0, y0 + r, y1 - r, y1 - r * 0.3f, y1), floatArrayOf(r * 0.8f, r, r, r * 0.7f, 0.02f), intArrayOf(lo, lo, hi, hi, hi), 9)
        stem(x, z, y - 5f, y + 78f * s, 9f * s)
        m.block(x + 14f * s, y + 36f * s, z, 20f * s, 7f * s, 7f * s, lo)
        stem(x + 24f * s, z, y + 30f * s, y + 64f * s, 6.5f * s)
        m.block(x - 13f * s, y + 28f * s, z, 18f * s, 6f * s, 6f * s, lo)
        stem(x - 22f * s, z, y + 24f * s, y + 50f * s, 5.5f * s)
    }

    private fun rock(m: MeshBuilder, x: Float, y: Float, z: Float, r: Float, c: Int, r1: Float) =
        blob(m, x, y + r * 0.18f, z, r, 0.62f, shade(c, 0.5f), shade(c, 1.08f), (r1 * 9999f).toInt(), 0.17f, 9)

    /** Weathered sandstone tower with visible layers and a rubble skirt. */
    private fun butte(m: MeshBuilder, x: Float, y: Float, z: Float, h: Float, w: Float, r1: Float) {
        val n = 11
        val ys = FloatArray(n); val rs = FloatArray(n); val cs = IntArray(n)
        for (i in 0 until n) {
            val t = i / (n - 1f)
            ys[i] = y - 14f + (h + 8f) * minOf(1f, t * 1.08f)
            val ledge = 0.93f + 0.14f * noise(i * 0.9f + r1 * 50f, 3f)
            rs[i] = w * (0.70f + 0.85f * (1f - smooth(0f, 0.30f, t))) * ledge
            cs[i] = strata(ys[i] * 1.7f, x + z)
        }
        ys[n - 1] = ys[n - 2] + 4f; rs[n - 2] *= 0.92f; rs[n - 1] = 0.02f
        cs[n - 1] = pal.wallTop; cs[n - 2] = shade(pal.wallTop, 0.92f)
        m.lathe(x, z, ys, rs, cs, 13, 0.09f, (r1 * 9999f).toInt())
    }

    private fun iceberg(m: MeshBuilder, x: Float, z: Float, r: Float, r1: Float) {
        val seed = (r1 * 9999f).toInt()
        val ice = 0xFF8FC4DA.toInt(); val snow = 0xFFF3F9FC.toInt()
        m.lathe(x, z, floatArrayOf(WATER - 14f, WATER + 5f, WATER + 20f, WATER + 25f), floatArrayOf(r * 1.35f, r * 1.25f, r * 1.05f, 0.02f), intArrayOf(shade(ice, 0.6f), ice, snow, snow), 13, 0.14f, seed)
        m.lathe(x + r * 0.2f, z, floatArrayOf(WATER + 15f, WATER + 20f + r * 0.4f, WATER + 20f + r * 0.85f, WATER + 20f + r * 1.1f),
            floatArrayOf(r * 0.85f, r * 0.62f, r * 0.30f, 0.02f), intArrayOf(ice, mix(ice, snow, 0.6f), snow, snow), 10, 0.2f, seed + 1)
    }

    private fun boat(ch: Chunk, x: Float, z: Float, r: Float) {
        val m = ch.solid
        val paint = if (r < 0.5f) 0xFFA8322A.toInt() else 0xFF27406F.toInt()
        // Hull outline from bow to stern, flared toward the deck
        val zs = floatArrayOf(-40f, -30f, -14f, 10f, 34f); val ws = floatArrayOf(0.3f, 6f, 11f, 12f, 9.5f)
        val top = WATER + 13f
        for (i in 0 until zs.size - 1) {
            for (s in floatArrayOf(-1f, 1f)) m.quad(x + s * ws[i] * 0.7f, WATER - 3f, z + zs[i], x + s * ws[i + 1] * 0.7f, WATER - 3f, z + zs[i + 1],
                x + s * ws[i + 1], top, z + zs[i + 1], x + s * ws[i], top, z + zs[i], x, WATER, z + (zs[i] + zs[i + 1]) / 2f, paint)
            m.quad(x - ws[i], top - 1f, z + zs[i], x + ws[i], top - 1f, z + zs[i], x + ws[i + 1], top - 1f, z + zs[i + 1], x - ws[i + 1], top - 1f, z + zs[i + 1], x, -900f, z, 0xFFB79B74.toInt())
        }
        m.block(x, top + 7f, z + 10f, 14f, 14f, 22f, 0xFFE9ECEE.toInt())
        m.block(x, top + 10f, z + 5f, 14.6f, 5f, 13f, 0xFF1D2A38.toInt())
        m.lathe(x, z + 14f, floatArrayOf(top + 13f, top + 26f), floatArrayOf(2f, 1.6f), intArrayOf(paint, 0xFF22262C.toInt()), 7)
        // Wake
        val d = ch.decals
        val white = 0xFFFFFFFF.toInt()
        for (s in floatArrayOf(-1f, 1f)) {
            fun p(px: Float, pz: Float, a: Float) = d.vertex(x + px, WATER + 3f, z + pz, 0f, 1f, 0f, white, a)
            p(0f, -34f, 0.5f); p(s * 13f, 10f, 0.5f); p(s * 46f, 150f, 0f)
            p(0f, 34f, 0.55f); p(s * 10f, 34f, 0.45f); p(s * 20f, 170f, 0f)
        }
    }

    private fun crystal(m: MeshBuilder, x: Float, y: Float, z: Float, h: Float, r: Float) {
        val c = if (r < 0.2f) 0xFF38B8D8.toInt() else if (r < 0.4f) 0xFFB04FDB.toInt() else 0xFF6C5CE0.toInt()
        m.material = MeshBuilder.GLOSS
        fun shard(px: Float, pz: Float, w: Float, tall: Float, turn: Float, tone: Float) {
            val n = 6; val y0 = y - 8f; val y1 = y0 + tall * 0.74f; val y2 = y0 + tall
            for (k in 0 until n) {
                val a = turn + k * 2f * PI.toFloat() / n; val b = a + 2f * PI.toFloat() / n
                val col = shade(c, tone * (0.8f + 0.3f * hash(k, (turn * 100f).toInt())))
                m.quad(px + cos(a) * w * 0.8f, y0, pz + sin(a) * w * 0.8f, px + cos(b) * w * 0.8f, y0, pz + sin(b) * w * 0.8f,
                    px + cos(b) * w, y1, pz + sin(b) * w, px + cos(a) * w, y1, pz + sin(a) * w, px, y0 + tall * 0.3f, pz, shade(col, 0.75f), 0.12f)
                m.tri(px + cos(a) * w, y1, pz + sin(a) * w, px + cos(b) * w, y1, pz + sin(b) * w, px + w * 0.25f, y2, pz, px, y1 - 20f, pz, shade(col, 1.2f), 0.3f)
            }
        }
        val w = 11f + h * 0.10f
        shard(x, z, w, h, r * 9f, 1f)
        shard(x + w * 1.3f, z + 6f, w * 0.6f, h * 0.55f, r * 5f, 0.85f)
        shard(x - w * 1.0f, z + w, w * 0.5f, h * 0.40f, r * 7f, 0.9f)
        m.material = MeshBuilder.MATTE
    }

    // ---- City ----

    /** One storey block of a tower. Windows come from the shader; walls glow faintly near the street. */
    private fun tower(m: MeshBuilder, x: Float, y0: Float, z: Float, w: Float, d: Float, h: Float, c: Int, street: Boolean) {
        val y1 = y0 + h
        val low = if (street) mix(c, 0xFFB98A55.toInt(), 0.35f) else shade(c, 0.8f)
        m.material = MeshBuilder.BUILDING
        fun wall(ax: Float, az: Float, bx: Float, bz: Float, nx: Float, nz: Float) {
            val mid = y0 + minOf(60f, h * 0.5f)
            fun v(px: Float, py: Float, pz: Float, col: Int) = m.vertex(px, py, pz, nx, 0f, nz, col)
            v(ax, y0, az, low); v(bx, y0, bz, low); v(bx, mid, bz, c); v(ax, y0, az, low); v(bx, mid, bz, c); v(ax, mid, az, c)
            v(ax, mid, az, c); v(bx, mid, bz, c); v(bx, y1, bz, c); v(ax, mid, az, c); v(bx, y1, bz, c); v(ax, y1, az, c)
        }
        val l = x - w / 2f; val r = x + w / 2f; val b = z - d / 2f; val f = z + d / 2f
        wall(l, b, r, b, 0f, -1f); wall(l, f, r, f, 0f, 1f); wall(l, b, l, f, -1f, 0f); wall(r, b, r, f, 1f, 0f)
        m.material = MeshBuilder.MATTE
        // Roof with a raised parapet
        val roof = mix(shade(c, 0.55f), 0xFF20242C.toInt(), 0.5f)
        m.quad(l, y1, b, r, y1, b, r, y1, f, l, y1, f, x, y0, z, roof)
        val p = shade(c, 0.95f)
        m.block(x, y1 + 2f, b + 1.5f, w, 5f, 3f, p); m.block(x, y1 + 2f, f - 1.5f, w, 5f, 3f, p)
        m.block(l + 1.5f, y1 + 2f, z, 3f, 5f, d, p); m.block(r - 1.5f, y1 + 2f, z, 3f, 5f, d, p)
    }

    private fun building(m: MeshBuilder, x: Float, y: Float, z: Float, r1: Float, r2: Float, limit: Float, room: Float) {
        val h = minOf(limit - 20f, 46f + r1 * r1 * 300f)
        val w = room * (0.62f + r2 * 0.34f); val d = room * (0.62f + (r2 * 7f % 1f) * 0.34f)
        val c = when ((r2 * 37f).toInt() % 5) {
            0 -> 0xFF4A5160.toInt(); 1 -> 0xFF5B5048.toInt(); 2 -> 0xFF2F3C52.toInt(); 3 -> 0xFF66625E.toInt(); else -> 0xFF3A4450.toInt()
        }
        var top = y + h; var tw = w; var td = d
        if (h > 170f && r2 > 0.72f) { // Round glass tower
            val r = minOf(w, d) * 0.5f
            m.material = MeshBuilder.BUILDING
            m.lathe(x, z, floatArrayOf(y, y + 50f, y + h), floatArrayOf(r, r, r), intArrayOf(mix(c, 0xFFB98A55.toInt(), 0.3f), c, c), 20)
            m.material = MeshBuilder.MATTE
            m.lathe(x, z, floatArrayOf(y + h, y + h + 5f, y + h + 5.1f, y + h + 6f), floatArrayOf(r * 1.02f, r * 1.02f, r * 0.9f, 0.02f), intArrayOf(c, c, 0xFF20242C.toInt(), 0xFF272C35.toInt()), 20)
            tw = r; td = r
        } else if (h > 130f) { // Stepped tower
            val cut = 0.55f + r2 * 0.2f
            tower(m, x, y, z, w, d, h * cut, c, true)
            tw = w * 0.7f; td = d * 0.7f
            tower(m, x, y + h * cut, z, tw, td, h * (1f - cut), c, false)
        } else tower(m, x, y, z, w, d, h, c, true)
        // Roof machinery
        val grey = 0xFF5A616C.toInt()
        m.block(x + tw * 0.18f, top + 7f, z - td * 0.16f, tw * 0.26f, 14f, td * 0.22f, grey, topColor = shade(grey, 0.7f))
        m.block(x - tw * 0.22f, top + 4f, z + td * 0.2f, tw * 0.2f, 8f, td * 0.26f, shade(grey, 0.8f))
        m.lathe(x - tw * 0.2f, z - td * 0.22f, floatArrayOf(top, top + 11f, top + 15f), floatArrayOf(5f, 5f, 0.02f), intArrayOf(grey, grey, shade(grey, 1.1f)), 8)
        if (h > 150f) { // Mast with aircraft warning light
            m.lathe(x, z, floatArrayOf(top, top + 34f), floatArrayOf(1.6f, 0.7f), intArrayOf(grey, grey), 5)
            m.block(x, top + 35f, z, 4.5f, 4.5f, 4.5f, 0xFFFF2B2B.toInt(), 1f)
        }
        if (r2 in 0.40f..0.52f) { // A few lit signs instead of neon on every roof
            val sign = if (r1 < 0.33f) 0xFFFF4F86.toInt() else if (r1 < 0.66f) 0xFF4BC6F0.toInt() else 0xFFFFB04A.toInt()
            m.block(x, top + 12f, z + td * 0.48f, tw * 0.6f, 14f, 2.5f, sign, 0.9f)
        }
    }

    // ---- Canyon ----

    private fun canyon(ch: Chunk, cz: Int) {
        val p = path ?: return
        val m = ch.solid
        val z0 = cz * SIZE
        val rows = 20
        val dz = SIZE / rows
        val cols = 18

        // Floor, with one extra row on both ends for matching normals
        val left = FloatArray(rows + 3) { p.getLeftWallX(z0 + (it - 1) * dz) }
        val right = FloatArray(rows + 3) { p.getRightWallX(z0 + (it - 1) * dz) }
        fun fx(r: Int, c: Int) = left[r + 1] - 70f + (right[r + 1] - left[r + 1] + 140f) * c / cols
        val h = Array(rows + 3) { r -> FloatArray(cols + 1) { c -> floorHeight(fx(r - 1, c), z0 + (r - 1) * dz) } }
        val fnx = Array(rows + 1) { FloatArray(cols + 1) }; val fnz = Array(rows + 1) { FloatArray(cols + 1) }
        val fc = Array(rows + 1) { IntArray(cols + 1) }
        for (r in 0..rows) for (c in 0..cols) {
            val a = maxOf(c - 1, 0); val b = minOf(c + 1, cols)
            val sx = (h[r + 1][a] - h[r + 1][b]) / (fx(r, b) - fx(r, a)); val sz = (h[r][c] - h[r + 2][c]) / (2f * dz)
            fnx[r][c] = sx; fnz[r][c] = sz
            val x = fx(r, c)
            val near = minOf(x - left[r + 1], right[r + 1] - x)
            val shadeByWall = 0.50f + 0.50f * smooth(20f, 210f, near)
            fc[r][c] = shade(groundColour(x, z0 + r * dz, h[r + 1][c], 1f / sqrt(sx * sx + sz * sz + 1f)), shadeByWall)
        }
        fun floor(r: Int, c: Int) = m.vertex(fx(r, c), h[r + 1][c], z0 + r * dz, fnx[r][c], 1f, fnz[r][c], fc[r][c])
        fun wet(r: Int, c: Int) = water(m, fx(r, c), z0 + r * dz, h[r + 1][c])
        for (r in 0 until rows) for (c in 0 until cols) {
            floor(r, c); floor(r, c + 1); floor(r + 1, c + 1)
            floor(r, c); floor(r + 1, c + 1); floor(r + 1, c)
            if (hasWater() && minOf(h[r + 1][c], h[r + 1][c + 1], minOf(h[r + 2][c], h[r + 2][c + 1])) < WATER + 6f) {
                m.material = MeshBuilder.WATER
                wet(r, c); wet(r, c + 1); wet(r + 1, c + 1)
                wet(r, c); wet(r + 1, c + 1); wet(r + 1, c)
                m.material = MeshBuilder.MATTE
            }
        }

        for (side in intArrayOf(-1, 1)) {
            val wall = if (side < 0) left else right
            // Rock face
            val ny = LEVELS.size
            val off = Array(rows + 3) { r -> FloatArray(ny) { k -> wall[r] + wallOffset(LEVELS[k], z0 + (r - 1) * dz, side) } }
            fun face(r: Int, k: Int) {
                val z = z0 + r * dz; val y = LEVELS[k]
                val a = maxOf(k - 1, 0); val b = minOf(k + 1, ny - 1)
                val dxdy = (off[r + 1][b] - off[r + 1][a]) / (LEVELS[b] - LEVELS[a])
                val dxdz = (off[r + 2][k] - off[r][k]) / (2f * dz)
                val depth = 0.52f + 0.48f * smooth(BASE, -120f, y)
                val rockCol = shade(if (theme == 2) mix(pal.wall, strata(y, z), 0.5f) else strata(y, z + side * 700f), depth)
                val c = if (y >= WALL_TOP) mix(rockCol, pal.wallTop, 0.75f) else rockCol
                m.vertex(off[r + 1][k], y, z, -side.toFloat(), side * dxdy, side * dxdz, c)
            }
            for (r in 0 until rows) for (k in 0 until ny - 1) {
                face(r, k); face(r + 1, k); face(r + 1, k + 1)
                face(r, k); face(r + 1, k + 1); face(r, k + 1)
            }

            // Plateau behind the rim
            fun rim(r: Int) = off[r + 1][ny - 1]
            fun ph(r: Int, k: Int): Float {
                if (k <= 0) return WALL_TOP
                val o = OUTS[k]; val x = wall[r + 1] + side * o
                return WALL_TOP + 6f - 38f * smooth(0f, 700f, o) + fbm(x / 300f, (z0 + r * dz) / 300f) * 34f - 14f
            }
            val top = Array(rows + 1) { r -> FloatArray(OUTS.size) { k -> ph(r, k) } }
            fun flat(r: Int, k: Int) {
                val x = rim(r) + side * OUTS[k]; val z = z0 + r * dz
                val a = maxOf(k - 1, 0); val b = minOf(k + 1, OUTS.size - 1)
                val slope = (top[r][a] - top[r][b]) / (OUTS[b] - OUTS[a]) * side
                val n = fbm(x / 150f, z / 150f)
                val c = mix(mix(shade(pal.wallTop, 0.72f), shade(pal.wallTop, 1.12f), n), strata(20f, z), if (k == 0) 0.6f else 0f)
                m.vertex(x, top[r][k], z, slope, 1f, 0f, c)
            }
            for (r in 0 until rows) for (k in 0 until OUTS.size - 1) {
                flat(r, k); flat(r + 1, k); flat(r + 1, k + 1)
                flat(r, k); flat(r + 1, k + 1); flat(r, k + 1)
            }
            // Thin marker on the rim shows the exact edge
            for (r in 0 until rows) {
                val a = rim(r); val b = rim(r + 1); val za = z0 + r * dz; val y = WALL_TOP + 2.5f
                m.quad(a - side * 1f, y, za, b - side * 1f, y, za + dz, b + side * 4f, y, za + dz, a + side * 4f, y, za, a, -900f, za, pal.neon, 0.75f)
            }
            for (r in 0 until 5) {
                val h1 = hash(cz * 31 + r * 2, side * 17); val h2 = hash(cz * 13 - r * 2, side * 29)
                val row = r * 4; val z = z0 + row * dz + h2 * 90f
                plateauProp(ch, rim(row) + side * (80f + h1 * 240f), WALL_TOP - 12f, z, h1, h2)
                plateauProp(ch, rim(row) + side * (360f + h2 * 380f), WALL_TOP - 26f, z0 + row * dz + h1 * 90f, h2, h1)
            }
        }

        // Scenery on the floor
        for (r in 0 until 10) {
            val za = z0 + r * 100f
            val l = p.getLeftWallX(za); val w = p.getRightWallX(za) - l
            if (theme == 2) cityRow(ch, cz, r, l, w, za)
            else for (i in 0 until 7) {
                // Denser toward the rock, so the middle of the valley stays open
                val h1 = hash(cz * 71 + r * 3, i * 19 + 5).let { if (i < 4) it * it * 0.45f * (if (i % 2 == 0) 1f else -1f) + (if (i % 2 == 0) 0f else 1f) else it }
                val x = l + 70f + (w - 140f) * h1
                val z = za + hash(cz * 37 + r, i * 41 + 2) * 100f
                prop(ch, x, floorHeight(x, z), z, hash(cz * 53 + r, i * 23 + 9), hash(cz * 19 + r, i * 67), 100f)
            }
        }
    }

    /** Blocks on both sides of a central avenue with traffic. */
    private fun cityRow(ch: Chunk, cz: Int, r: Int, l: Float, w: Float, za: Float) {
        val m = ch.solid
        val slots = 6; val cell = (w - 60f) / slots
        val z = za + 50f
        val mid = l + w / 2f
        val y = BASE + 12f
        m.block(mid, y, z, cell * 0.62f, 2f, 101f, 0xFF14181F.toInt())
        for (k in 0..1) m.block(mid, y + 1.6f, za + 25f + k * 50f, 2.5f, 1f, 24f, 0xFF8D93A0.toInt())
        val q = cell * 0.16f
        if (hash(cz * 5 + r, 3) < 0.7f) car(m, mid + q, y, za + hash(cz + r, 8) * 100f, 0f, -1f)
        if (hash(cz * 5 + r, 4) < 0.7f) car(m, mid - q, y, za + hash(cz - r, 9) * 100f, 0f, 1f)
        if (r % 2 == 1 || r == 8) return // blocks are two rows deep; the last pair is a cross street
        val zb = za + 100f
        for (i in 0 until slots) {
            // The two middle slots give way to the avenue
            val shift = if (i < slots / 2) -cell * 0.36f else cell * 0.36f
            val x = mid + (i - (slots - 1) / 2f) * cell * 0.92f + shift
            building(m, x, floorHeight(x, zb) - 4f, zb, hash(cz * 53 + r, i * 23 + 9), hash(cz * 19 + r, i * 67), 330f, (cell * 0.90f).coerceAtMost(170f))
        }
    }

    /** Rock leans in below the flight plane and is exactly on the collision wall at height 0. */
    private fun wallOffset(y: Float, z: Float, side: Int): Float {
        if (y == 0f) return 0f
        if (y > 0f) return side * (y * 0.22f + noise(z / 60f, side * 9f) * y * 0.2f)
        val bulge = (fbm(z / 130f + side * 31f, y / 90f) - 0.5f) * 110f + (noise(z / 34f, y / 26f + side * 7f) - 0.5f) * 22f
        return -side * (-y * 0.13f) + bulge * smooth(0f, 90f, -y)
    }

    private fun plateauProp(ch: Chunk, x: Float, y: Float, z: Float, r1: Float, r2: Float) {
        val m = ch.solid
        val s = 0.62f + r2 * 0.45f
        when (theme) {
            0 -> if (r1 < 0.5f) conifer(m, x, y, z, s, 0xFF1E4A2C.toInt(), 0xFF4E8148.toInt(), r1) else broadleaf(m, x, y, z, s, 0xFF264D22.toInt(), 0xFF7A9C49.toInt(), r1)
            1 -> if (r1 < 0.5f) cactus(m, x, y, z, s) else rock(m, x, y, z, 14f + r2 * 28f, pal.wall, r1)
            2 -> building(m, x, y, z, r1 * 0.35f, r2, 90f, 80f)
            3 -> crystal(m, x, y, z, 45f + r1 * 65f, r2)
            4 -> rock(m, x, y, z, 20f + r2 * 36f, 0xFFC9D8E2.toInt(), r1)
            else -> blossom(m, x, y, z, s, r1 * 0.6f)
        }
    }

    // ---- Noise ----

    private fun hash(x: Int, z: Int): Float {
        var h = x * 374761393 + z * 668265263 + seed * 1274126177
        h = (h xor (h ushr 13)) * 1274126177
        return ((h xor (h ushr 16)) and 0x7FFFFFFF) / 2147483647f
    }

    private fun noise(x: Float, z: Float): Float {
        val ix = floor(x).toInt(); val iz = floor(z).toInt()
        val fx = x - ix; val fz = z - iz
        val sx = fx * fx * (3f - 2f * fx); val sz = fz * fz * (3f - 2f * fz)
        val a = hash(ix, iz); val b = hash(ix + 1, iz); val c = hash(ix, iz + 1); val d = hash(ix + 1, iz + 1)
        return a + (b - a) * sx + (c - a) * sz + (a - b - c + d) * sx * sz
    }

    private fun fbm(x: Float, z: Float): Float = noise(x, z) * 0.62f + noise(x * 2.1f + 7f, z * 2.1f - 3f) * 0.26f + noise(x * 4.3f, z * 4.3f) * 0.12f

    companion object {
        const val SIZE = 1000f
        const val BASE = -420f
        const val WATER = -424f
        const val WALL_TOP = 46f
        private val LEVELS = floatArrayOf(BASE - 40f, -365f, -305f, -245f, -190f, -140f, -95f, -55f, -24f, 0f, 24f, WALL_TOP)
        private val OUTS = floatArrayOf(0f, 60f, 150f, 280f, 460f, 720f, 1050f, 1500f)

        fun smooth(a: Float, b: Float, v: Float): Float {
            val t = ((v - a) / (b - a)).coerceIn(0f, 1f)
            return t * t * (3f - 2f * t)
        }

        /** Gentle bobbing shared by floating objects. */
        fun bob(t: Float, phase: Float): Float = sin(t * 2.2f + phase) * 7f
    }
}
