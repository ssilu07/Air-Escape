package com.royals.airescape.engine.gl

import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * Collects flat-shaded triangles for upload to a vertex buffer.
 *
 * Vertex layout (20 bytes): position 3 floats, normal 3 signed bytes plus the surface kind,
 * colour 3 unsigned bytes plus an emissive amount.
 *
 * Objects are smoothed afterwards with [smooth]; the landscape supplies its own normals.
 *
 * Every primitive takes a reference point inside the shape so face normals always point outward,
 * which keeps the lighting right without caring about winding order.
 */
class MeshBuilder(initialVertices: Int = 1536) {

    var data: ByteBuffer = ByteBuffer.allocateDirect(initialVertices * STRIDE).order(ByteOrder.nativeOrder())
        private set
    var vertexCount = 0
        private set

    /** Surface kind stored with each vertex; the fragment shader picks its look from it. */
    var material = MATTE

    private fun ensure(extra: Int) {
        val need = (vertexCount + extra) * STRIDE
        if (need <= data.capacity()) return
        val bigger = ByteBuffer.allocateDirect(maxOf(need, data.capacity() * 2)).order(ByteOrder.nativeOrder())
        data.flip()
        bigger.put(data)
        data = bigger
    }

    private fun put(x: Float, y: Float, z: Float, normal: Int, colour: Int) {
        data.putFloat(x).putFloat(y).putFloat(z).putInt(normal).putInt(colour)
    }

    /** Adds a triangle whose normal faces away from ([rx], [ry], [rz]). */
    fun tri(
        ax: Float, ay: Float, az: Float,
        bx: Float, by: Float, bz: Float,
        cx: Float, cy: Float, cz: Float,
        rx: Float, ry: Float, rz: Float,
        color: Int, emissive: Float = 0f
    ) {
        ensure(3)
        val ux = bx - ax; val uy = by - ay; val uz = bz - az
        val vx = cx - ax; val vy = cy - ay; val vz = cz - az
        var nx = uy * vz - uz * vy
        var ny = uz * vx - ux * vz
        var nz = ux * vy - uy * vx
        val len = sqrt(nx * nx + ny * ny + nz * nz)
        if (len < 1e-6f) return
        val outward = nx * ((ax + bx + cx) / 3f - rx) + ny * ((ay + by + cy) / 3f - ry) + nz * ((az + bz + cz) / 3f - rz)
        val s = (if (outward < 0f) -127f else 127f) / len
        nx *= s; ny *= s; nz *= s
        val normal = (nx.toInt() and 0xFF) or ((ny.toInt() and 0xFF) shl 8) or
            ((nz.toInt() and 0xFF) shl 16) or (material shl 24)
        val c = packColour(color, emissive)
        put(ax, ay, az, normal, c)
        put(bx, by, bz, normal, c)
        put(cx, cy, cz, normal, c)
        vertexCount += 3
    }

    fun quad(
        ax: Float, ay: Float, az: Float, bx: Float, by: Float, bz: Float,
        cx: Float, cy: Float, cz: Float, dx: Float, dy: Float, dz: Float,
        rx: Float, ry: Float, rz: Float,
        color: Int, emissive: Float = 0f
    ) {
        tri(ax, ay, az, bx, by, bz, cx, cy, cz, rx, ry, rz, color, emissive)
        tri(ax, ay, az, cx, cy, cz, dx, dy, dz, rx, ry, rz, color, emissive)
    }

    /** Vertex with an explicit normal, for curved surfaces. */
    fun vertex(x: Float, y: Float, z: Float, nx: Float, ny: Float, nz: Float, color: Int, emissive: Float = 0f) {
        ensure(1)
        val s = 127f / sqrt(nx * nx + ny * ny + nz * nz).coerceAtLeast(1e-6f)
        val normal = ((nx * s).toInt() and 0xFF) or (((ny * s).toInt() and 0xFF) shl 8) or
            (((nz * s).toInt() and 0xFF) shl 16) or (material shl 24)
        put(x, y, z, normal, packColour(color, emissive))
        vertexCount++
    }

    /**
     * Averages the normals of faces that meet at less than the crease angle, so curves look round
     * while real edges stay crisp.
     */
    fun smooth(creaseCos: Float = 0.6f) {
        val n = vertexCount
        val groups = HashMap<Long, IntArray>(n)
        val sizes = HashMap<Long, Int>(n)
        fun q(v: Float) = Math.round(v * 20f).toLong() and 0x1FFFFF
        val keys = LongArray(n) { i -> (q(data.getFloat(i * STRIDE)) shl 42) or (q(data.getFloat(i * STRIDE + 4)) shl 21) or q(data.getFloat(i * STRIDE + 8)) }
        for (i in 0 until n) {
            val c = sizes[keys[i]] ?: 0
            var g = groups[keys[i]] ?: IntArray(8).also { groups[keys[i]] = it }
            if (c == g.size) { g = g.copyOf(c * 2); groups[keys[i]] = g }
            g[c] = i; sizes[keys[i]] = c + 1
        }
        val normals = IntArray(n) { data.getInt(it * STRIDE + 12) }
        fun part(v: Int, shift: Int) = (v shr shift).toByte() / 127f
        for (i in 0 until n) {
            val me = normals[i]
            val x = part(me, 0); val y = part(me, 8); val z = part(me, 16)
            var sx = 0f; var sy = 0f; var sz = 0f
            val g = groups[keys[i]] ?: continue
            for (j in 0 until (sizes[keys[i]] ?: 0)) {
                val o = normals[g[j]]
                val ox = part(o, 0); val oy = part(o, 8); val oz = part(o, 16)
                if (ox * x + oy * y + oz * z >= creaseCos) { sx += ox; sy += oy; sz += oz }
            }
            val l = 127f / sqrt(sx * sx + sy * sy + sz * sz).coerceAtLeast(1e-6f)
            data.putInt(i * STRIDE + 12, ((sx * l).toInt() and 0xFF) or (((sy * l).toInt() and 0xFF) shl 8) or
                (((sz * l).toInt() and 0xFF) shl 16) or (me and (0xFF shl 24)))
        }
    }

    /** Box with bevelled edges; after [smooth] the bevels read as rounded corners. */
    fun box(
        cx: Float, cy: Float, cz: Float, sx: Float, sy: Float, sz: Float,
        color: Int, emissive: Float = 0f, topColor: Int = color
    ) {
        val b = minOf(sx, sy, sz) * 0.26f
        val hx = sx / 2f; val hy = sy / 2f; val hz = sz / 2f
        val ix = hx - b; val iy = hy - b; val iz = hz - b
        for (s in SIGNS) {
            quad(cx - ix, cy + s * hy, cz - iz, cx + ix, cy + s * hy, cz - iz, cx + ix, cy + s * hy, cz + iz, cx - ix, cy + s * hy, cz + iz, cx, cy, cz, if (s > 0f) topColor else color, emissive)
            quad(cx - ix, cy - iy, cz + s * hz, cx + ix, cy - iy, cz + s * hz, cx + ix, cy + iy, cz + s * hz, cx - ix, cy + iy, cz + s * hz, cx, cy, cz, color, emissive)
            quad(cx + s * hx, cy - iy, cz - iz, cx + s * hx, cy - iy, cz + iz, cx + s * hx, cy + iy, cz + iz, cx + s * hx, cy + iy, cz - iz, cx, cy, cz, color, emissive)
            for (t in SIGNS) {
                val c = if (s > 0f) topColor else color
                quad(cx - ix, cy + s * hy, cz + t * iz, cx + ix, cy + s * hy, cz + t * iz, cx + ix, cy + s * iy, cz + t * hz, cx - ix, cy + s * iy, cz + t * hz, cx, cy, cz, c, emissive)
                quad(cx + t * ix, cy + s * hy, cz - iz, cx + t * ix, cy + s * hy, cz + iz, cx + t * hx, cy + s * iy, cz + iz, cx + t * hx, cy + s * iy, cz - iz, cx, cy, cz, c, emissive)
                quad(cx + s * hx, cy - iy, cz + t * iz, cx + s * hx, cy + iy, cz + t * iz, cx + s * ix, cy + iy, cz + t * hz, cx + s * ix, cy - iy, cz + t * hz, cx, cy, cz, color, emissive)
                for (v in SIGNS) tri(cx + s * ix, cy + v * hy, cz + t * iz, cx + s * hx, cy + v * iy, cz + t * iz, cx + s * ix, cy + v * iy, cz + t * hz, cx, cy, cz, if (v > 0f) topColor else color, emissive)
            }
        }
    }

    /** Plain six-sided box. */
    fun block(
        cx: Float, cy: Float, cz: Float, sx: Float, sy: Float, sz: Float,
        color: Int, emissive: Float = 0f, topColor: Int = color
    ) {
        val x0 = cx - sx / 2; val x1 = cx + sx / 2
        val y0 = cy - sy / 2; val y1 = cy + sy / 2
        val z0 = cz - sz / 2; val z1 = cz + sz / 2
        quad(x0, y1, z0, x1, y1, z0, x1, y1, z1, x0, y1, z1, cx, cy, cz, topColor, emissive)
        quad(x0, y0, z0, x1, y0, z0, x1, y0, z1, x0, y0, z1, cx, cy, cz, color, emissive)
        quad(x0, y0, z1, x1, y0, z1, x1, y1, z1, x0, y1, z1, cx, cy, cz, color, emissive)
        quad(x0, y0, z0, x1, y0, z0, x1, y1, z0, x0, y1, z0, cx, cy, cz, color, emissive)
        quad(x0, y0, z0, x0, y0, z1, x0, y1, z1, x0, y1, z0, cx, cy, cz, color, emissive)
        quad(x1, y0, z0, x1, y0, z1, x1, y1, z1, x1, y1, z0, cx, cy, cz, color, emissive)
    }

    /**
     * Upright turned shape: heights [ys] with radii [rs] and one colour per height, shaded smoothly.
     * [wobble] makes the outline irregular, for foliage and rock.
     */
    fun lathe(
        cx: Float, cz: Float, ys: FloatArray, rs: FloatArray, cols: IntArray, sides: Int,
        wobble: Float = 0f, seed: Int = 0, turn: Float = 0f, emissive: Float = 0f
    ) {
        val n = ys.size
        val step = 2f * PI.toFloat() / sides
        fun rough(i: Int, k: Int): Float {
            if (wobble == 0f) return 1f
            var h = (i * 7919 + (k % sides) * 104729 + seed * 31) * 1274126177
            h = h xor (h ushr 15)
            return 1f + ((h and 0xFFFF) / 65535f - 0.5f) * 2f * wobble
        }
        fun emit(i: Int, k: Int) {
            val a = k * step + turn
            val r = rs[i] * rough(i, k)
            val lo = maxOf(i - 1, 0); val hi = minOf(i + 1, n - 1)
            val dy = (ys[hi] - ys[lo]).let { if (it < 0.01f) 0.01f else it }
            val slope = ((rs[lo] - rs[hi]) / dy).coerceIn(-6f, 6f)
            val lean = if (wobble == 0f) 0f else (rough(i, k + sides - 1) - rough(i, k + 1)) * 0.9f
            val c = cos(a); val s = sin(a)
            vertex(cx + c * r, ys[i], cz + s * r, c - s * lean, slope, s + c * lean, cols[i], emissive)
        }
        for (i in 0 until n - 1) for (k in 0 until sides) {
            emit(i, k); emit(i, k + 1); emit(i + 1, k + 1)
            emit(i, k); emit(i + 1, k + 1); emit(i + 1, k)
        }
    }

    /**
     * Body of revolution along Z. Each ring is `z, radiusX, radiusY, centreY`; one colour per segment.
     */
    fun hull(cx: Float, rings: Array<FloatArray>, colors: IntArray, sides: Int = 10, emissive: Float = 0f) {
        val around = maxOf(sides, 10) * 2
        val step = 2f * PI.toFloat() / around
        val cuts = 4
        // Curved through the given rings without bulging past them
        fun at(i: Int, t: Float, part: Int): Float {
            val p1 = rings[i][part]; val p2 = rings[i + 1][part]
            val p0 = rings[maxOf(i - 1, 0)][part]; val p3 = rings[minOf(i + 2, rings.size - 1)][part]
            val m1 = if ((p1 - p0) * (p2 - p1) <= 0f) 0f else (p2 - p0) / 2f
            val m2 = if ((p2 - p1) * (p3 - p2) <= 0f) 0f else (p3 - p1) / 2f
            val t2 = t * t; val t3 = t2 * t
            val v = p1 * (2 * t3 - 3 * t2 + 1) + m1 * (t3 - 2 * t2 + t) + p2 * (3 * t2 - 2 * t3) + m2 * (t3 - t2)
            return v.coerceIn(minOf(p1, p2), maxOf(p1, p2))
        }
        for (i in 0 until rings.size - 1) for (j in 0 until cuts) {
            // Denser near a pointed tip, which makes it round instead of conical
            fun warp(t: Float) = if (rings[i][1] < 0.2f) t * t else t
            fun ring(t: Float) = FloatArray(4) { part ->
                if (part in 1..2 && rings[i][1] < 0.2f && i == 0) rings[1][part] * sqrt(warp(t)) .coerceAtLeast(0.01f)
                else at(i, warp(t), part)
            }
            val a = ring(j / cuts.toFloat()); val b = ring((j + 1) / cuts.toFloat())
            val color = colors[minOf(i, colors.size - 1)]
            val mz = (a[0] + b[0]) / 2f; val my = (a[3] + b[3]) / 2f
            for (k in 0 until around) {
                val c0 = cos(k * step); val s0 = sin(k * step)
                val c1 = cos((k + 1) * step); val s1 = sin((k + 1) * step)
                quad(
                    cx + c0 * a[1], a[3] + s0 * a[2], a[0], cx + c1 * a[1], a[3] + s1 * a[2], a[0],
                    cx + c1 * b[1], b[3] + s1 * b[2], b[0], cx + c0 * b[1], b[3] + s0 * b[2], b[0],
                    cx, my, mz, color, emissive
                )
            }
        }
    }

    /** Leading and trailing edge of a convex outline (`span, chord` pairs) at one span position. */
    private fun chordAt(outline: FloatArray, at: Float, spanFirst: Boolean): FloatArray {
        val n = outline.size / 2
        var lo = Float.MAX_VALUE; var hi = -Float.MAX_VALUE
        val a = if (spanFirst) 0 else 1
        for (i in 0 until n) {
            val j = (i + 1) % n
            val s0 = outline[i * 2 + a]; val s1 = outline[j * 2 + a]
            val c0 = outline[i * 2 + 1 - a]; val c1 = outline[j * 2 + 1 - a]
            if (at < minOf(s0, s1) - 0.001f || at > maxOf(s0, s1) + 0.001f) continue
            if (kotlin.math.abs(s1 - s0) < 0.01f) { lo = minOf(lo, c0, c1); hi = maxOf(hi, c0, c1) }
            else { val c = c0 + (c1 - c0) * (at - s0) / (s1 - s0); lo = minOf(lo, c); hi = maxOf(hi, c) }
        }
        return floatArrayOf(lo, hi)
    }

    /**
     * Curved aerofoil skin over a convex outline. [place] maps span, thickness offset and chord to
     * a point, so the same code makes wings and fins.
     */
    private fun foil(outline: FloatArray, spanFirst: Boolean, thickness: Float, color: Int, tipColor: Int, tipFrom: Float, place: (Float, Float, Float) -> FloatArray) {
        val a = if (spanFirst) 0 else 1
        val spans = (0 until outline.size / 2).map { outline[it * 2 + a] }
        val s0 = spans.min(); val s1 = spans.max()
        val stations = 9; val chords = CHORD.size
        val far = maxOf(kotlin.math.abs(s0), kotlin.math.abs(s1), 1f)
        val at = FloatArray(stations + 1) { i ->
            // The last stations close in quickly, which rounds off the tip
            val u = i / stations.toFloat()
            s0 + (s1 - s0) * (1f - (1f - u) * (1f - u * 0.35f)).coerceIn(0f, 1f)
        }
        // Move the nearest station onto the paint line so it runs straight along the chord
        if (tipFrom < s1) at[(1 until stations).minBy { kotlin.math.abs(at[it] - tipFrom) }] = tipFrom
        val grid = Array(stations + 1) { i ->
            val u = i / stations.toFloat()
            val s = at[i]
            val e = chordAt(outline, s, spanFirst)
            val tip = if (i == stations) 0.05f else 1f
            val base = if (spanFirst) kotlin.math.abs(s) / far else u
            val th = thickness * 0.78f * (1f - 0.62f * base) * tip
            Array(chords) { c ->
                val z = e[0] + (e[1] - e[0]) * CHORD[c]
                arrayOf(place(s, th * THICK[c], z), place(s, -th * THICK[c], z))
            }
        }
        for (i in 0 until stations) for (c in 0 until chords - 1) for (f in 0..1) {
            val p = grid[i][c][f]; val q = grid[i + 1][c][f]; val r = grid[i + 1][c + 1][f]; val t = grid[i][c + 1][f]
            val o = grid[i][c][1 - f]; val o2 = grid[i + 1][c + 1][1 - f]
            quad(p[0], p[1], p[2], q[0], q[1], q[2], r[0], r[1], r[2], t[0], t[1], t[2],
                (p[0] + r[0] + o[0] + o2[0]) / 4f - (if (spanFirst) 0f else (if (f == 0) 9f else -9f)),
                (p[1] + r[1] + o[1] + o2[1]) / 4f - (if (spanFirst) (if (f == 0) 9f else -9f) else 0f),
                (p[2] + r[2] + o[2] + o2[2]) / 4f, if (at[i] >= tipFrom - 0.01f) tipColor else color)
        }
    }

    /** Pair of wings from a convex outline of `x, z` pairs, painted [tip] beyond [tipFrom]. [dihedral] raises it with distance from the centre line. */
    fun slab(
        outline: FloatArray, y: Float, thickness: Float, color: Int,
        dihedral: Float = 0f, tip: Int = color, tipFrom: Float = Float.MAX_VALUE
    ) {
        for (side in SIGNS) {
            foil(outline, true, thickness, color, tip, tipFrom) { x, t, z -> floatArrayOf(x * side, y + x * dihedral + t, z) }
        }
    }

    /** Flat-topped slab with straight sides, from a convex outline of `x, z` pairs. */
    fun prism(
        outline: FloatArray, y: Float, thickness: Float, color: Int,
        dihedral: Float = 0f, emissive: Float = 0f, mirror: Boolean = true
    ) {
        val n = outline.size / 2
        for (side in if (mirror) intArrayOf(1, -1) else intArrayOf(1)) {
            var maxX = 1f
            var mx = 0f; var mz = 0f
            for (i in 0 until n) {
                maxX = maxOf(maxX, kotlin.math.abs(outline[i * 2]))
                mx += outline[i * 2] * side / n; mz += outline[i * 2 + 1] / n
            }
            val my = y + kotlin.math.abs(mx) * dihedral
            fun px(i: Int) = outline[(i % n) * 2] * side
            fun pz(i: Int) = outline[(i % n) * 2 + 1]
            fun half(i: Int) = thickness / 2f * (1f - 0.7f * kotlin.math.abs(px(i)) / maxX)
            fun py(i: Int) = y + kotlin.math.abs(px(i)) * dihedral
            for (i in 1 until n - 1) {
                tri(px(0), py(0) + half(0), pz(0), px(i), py(i) + half(i), pz(i), px(i + 1), py(i + 1) + half(i + 1), pz(i + 1), mx, my - 50f, mz, color, emissive)
                tri(px(0), py(0) - half(0), pz(0), px(i), py(i) - half(i), pz(i), px(i + 1), py(i + 1) - half(i + 1), pz(i + 1), mx, my + 50f, mz, color, emissive)
            }
            for (i in 0 until n) {
                quad(
                    px(i), py(i) + half(i), pz(i), px(i + 1), py(i + 1) + half(i + 1), pz(i + 1),
                    px(i + 1), py(i + 1) - half(i + 1), pz(i + 1), px(i), py(i) - half(i), pz(i),
                    mx, my, mz, color, emissive
                )
            }
        }
    }

    /** Vertical fin from a convex outline of `z, y` pairs at [x]; [cant] leans it outward. */
    fun fin(x: Float, outline: FloatArray, thickness: Float, color: Int, cant: Float = 0f) {
        val base = outline.filterIndexed { i, _ -> i % 2 == 1 }.min()
        val lean = if (x < 0f) -cant else cant
        foil(outline, false, thickness, color, color, Float.MAX_VALUE) { y, t, z -> floatArrayOf(x + (y - base) * lean + t, y, z) }
    }

    fun sphere(
        cx: Float, cy: Float, cz: Float, r: Float, color: Int,
        sides: Int = 10, stacks: Int = 6, emissive: Float = 0f, squashY: Float = 1f, topColor: Int = color
    ) {
        val pi = PI.toFloat()
        @Suppress("NAME_SHADOWING") val sides = maxOf(sides, 8) * 2
        @Suppress("NAME_SHADOWING") val stacks = stacks * 2
        for (i in 0 until stacks) {
            val a0 = pi * i / stacks - pi / 2f; val a1 = pi * (i + 1) / stacks - pi / 2f
            val r0 = cos(a0) * r; val r1 = cos(a1) * r
            val y0 = cy + sin(a0) * r * squashY; val y1 = cy + sin(a1) * r * squashY
            for (k in 0 until sides) {
                val b0 = 2f * pi * k / sides; val b1 = 2f * pi * (k + 1) / sides
                quad(
                    cx + cos(b0) * r0, y0, cz + sin(b0) * r0, cx + cos(b1) * r0, y0, cz + sin(b1) * r0,
                    cx + cos(b1) * r1, y1, cz + sin(b1) * r1, cx + cos(b0) * r1, y1, cz + sin(b0) * r1,
                    cx, cy, cz, if (i >= stacks / 2) topColor else color, emissive
                )
            }
        }
    }

    /** Upright frustum: a cone when [r1] is 0, a cylinder when both radii match. */
    fun frustum(
        cx: Float, y0: Float, cz: Float, r0: Float, r1: Float, height: Float,
        color: Int, sides: Int = 6, emissive: Float = 0f, topColor: Int = color, turn: Float = 0f
    ) {
        @Suppress("NAME_SHADOWING") val sides = maxOf(sides, 8) * 2
        val step = 2f * PI.toFloat() / sides
        val y1 = y0 + height
        val my = y0 + height * 0.3f
        for (k in 0 until sides) {
            val c0 = cos(k * step + turn); val s0 = sin(k * step + turn)
            val c1 = cos((k + 1) * step + turn); val s1 = sin((k + 1) * step + turn)
            if (r1 <= 0.01f) {
                tri(cx + c0 * r0, y0, cz + s0 * r0, cx + c1 * r0, y0, cz + s1 * r0, cx, y1, cz, cx, my, cz, color, emissive)
            } else {
                quad(
                    cx + c0 * r0, y0, cz + s0 * r0, cx + c1 * r0, y0, cz + s1 * r0,
                    cx + c1 * r1, y1, cz + s1 * r1, cx + c0 * r1, y1, cz + s0 * r1, cx, my, cz, color, emissive
                )
                tri(cx, y1, cz, cx + c0 * r1, y1, cz + s0 * r1, cx + c1 * r1, y1, cz + s1 * r1, cx, my, cz, topColor, emissive)
            }
        }
    }

    /** Ring standing upright in the XY plane, so it is flown through along Z. */
    fun torus(radius: Float, tube: Float, color: Int, sides: Int = 28, tubeSides: Int = 6, emissive: Float = 0f, altColor: Int = color) {
        @Suppress("NAME_SHADOWING") val sides = sides * 2
        @Suppress("NAME_SHADOWING") val tubeSides = maxOf(tubeSides, 5) * 2
        val sa = 2f * PI.toFloat() / sides; val sb = 2f * PI.toFloat() / tubeSides
        for (i in 0 until sides) {
            val ca = cos(i * sa); val na = sin(i * sa)
            val cb = cos((i + 1) * sa); val nb = sin((i + 1) * sa)
            val col = if ((i / 4) % 2 == 0) color else altColor
            for (k in 0 until tubeSides) {
                val r0 = radius + cos(k * sb) * tube; val z0 = sin(k * sb) * tube
                val r1 = radius + cos((k + 1) * sb) * tube; val z1 = sin((k + 1) * sb) * tube
                quad(
                    ca * r0, na * r0, z0, cb * r0, nb * r0, z0, cb * r1, nb * r1, z1, ca * r1, na * r1, z1,
                    (ca + cb) / 2f * radius, (na + nb) / 2f * radius, 0f, col, emissive
                )
            }
        }
    }

    companion object {
        const val STRIDE = 20

        // Surface kinds, see the mesh fragment shader
        const val MATTE = 0
        const val LEAF = 20
        const val GLOSS = 45
        const val METAL = 70
        const val BUILDING = 95
        const val WATER = 127

        private val SIGNS = floatArrayOf(1f, -1f)
        /** Aerofoil section: chord position and half thickness, blunt in front and thin behind. */
        private val CHORD = floatArrayOf(0f, 0.015f, 0.06f, 0.15f, 0.30f, 0.50f, 0.72f, 0.90f, 1f)
        private val THICK = floatArrayOf(0f, 0.22f, 0.40f, 0.55f, 0.62f, 0.55f, 0.36f, 0.16f, 0.03f)

        fun packColour(argb: Int, alpha: Float): Int {
            val a = (alpha.coerceIn(0f, 1f) * 255f).toInt()
            return ((argb shr 16) and 0xFF) or (argb and 0xFF00) or ((argb and 0xFF) shl 16) or (a shl 24)
        }

        /** Mixes two colours; [t] = 0 gives [a]. */
        fun mix(a: Int, b: Int, t: Float): Int {
            val k = t.coerceIn(0f, 1f)
            fun ch(shift: Int): Int {
                val x = (a shr shift) and 0xFF; val y = (b shr shift) and 0xFF
                return (x + (y - x) * k).toInt() shl shift
            }
            return (0xFF shl 24) or ch(16) or ch(8) or ch(0)
        }

        fun shade(c: Int, f: Float): Int =
            if (f <= 1f) mix(0xFF000000.toInt(), c, f) else mix(c, 0xFFFFFFFF.toInt(), f - 1f)
    }
}
