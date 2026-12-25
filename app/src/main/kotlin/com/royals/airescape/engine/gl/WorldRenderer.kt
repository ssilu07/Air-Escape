package com.royals.airescape.engine.gl

import android.opengl.EGL14
import android.opengl.GLES20
import android.opengl.GLSurfaceView
import android.util.Log
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.nio.IntBuffer
import java.util.concurrent.ConcurrentLinkedQueue
import java.util.concurrent.Executors
import java.util.concurrent.atomic.AtomicInteger
import javax.microedition.khronos.egl.EGL10
import javax.microedition.khronos.egl.EGLConfig
import javax.microedition.khronos.egl.EGLDisplay
import javax.microedition.khronos.opengles.GL10
import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.floor
import kotlin.math.sin
import kotlin.math.sqrt

/** OpenGL ES 2.0 renderer. Runs entirely on the GL thread and only reads finished [Frame]s. */
class WorldRenderer(private val queue: FrameQueue) : GLSurfaceView.Renderer {

    private class Chunk(val key: Long) {
        var vbo = 0
        var count = 0
        var decalVbo = 0
        var decalCount = 0
        var lastUsed = 0L
    }

    private class Built(val terrain: Terrain, val key: Long, val mesh: Terrain.Chunk)

    private var meshProgram = 0
    private var shadowProgram = 0
    private var skyProgram = 0
    private var spriteProgram = 0
    private var decalProgram = 0
    private var atlas = 0
    private var noise = 0
    private val vbos = IntArray(Meshes.COUNT)
    private val counts = IntArray(Meshes.COUNT)
    private val chunks = HashMap<Long, Chunk>()
    private val built = ConcurrentLinkedQueue<Built>()
    private var builder = Executors.newFixedThreadPool(if (Runtime.getRuntime().availableProcessors() >= 6) 2 else 1) { r -> Thread(r, "Terrain").apply { isDaemon = true; priority = Thread.NORM_PRIORITY - 1 } }
    /** Chunks being generated. Kept low so the queue always reflects what is nearest right now. */
    private val pending = AtomicInteger(0)
    private var terrain: Terrain? = null
    private var tick = 0L
    private var spriteBuffer: IntBuffer = newInts(400 * 36)
    private val skyQuad: ByteBuffer = ByteBuffer.allocateDirect(32).order(ByteOrder.nativeOrder()).apply {
        for (f in floatArrayOf(-1f, -1f, 1f, -1f, -1f, 1f, 1f, 1f)) putFloat(f)
        position(0)
    }
    private val identity = FloatArray(16).also { android.opengl.Matrix.setIdentityM(it, 0) }
    private val single = FloatArray(16)

    /** True once the first picture has been drawn. Until then the surface is black. */
    @Volatile
    var started = false
        private set

    /** The landscape whose nearby chunks are all on the graphics card, if any. */
    @Volatile
    var readyTerrain: Terrain? = null
        private set

    override fun onSurfaceCreated(gl: GL10?, config: EGLConfig?) {
        // A new context invalidates every GL object, so start from scratch
        chunks.clear(); built.clear(); locations.clear(); terrain = null
        vbos.fill(0); counts.fill(0)
        meshProgram = program(MESH_VS, MESH_FS)
        shadowProgram = program(SHADOW_VS, SHADOW_FS)
        skyProgram = program(SKY_VS, SKY_FS)
        spriteProgram = program(SPRITE_VS, SPRITE_FS)
        decalProgram = program(DECAL_VS, DECAL_FS)
        atlas = createAtlas()
        noise = createNoise()
        GLES20.glEnable(GLES20.GL_DEPTH_TEST)
        GLES20.glDisable(GLES20.GL_CULL_FACE)
    }

    override fun onSurfaceChanged(gl: GL10?, width: Int, height: Int) = GLES20.glViewport(0, 0, width, height)

    override fun onDrawFrame(gl: GL10?) {
        val f = queue.take()
        val pal = Palette.of(f?.theme ?: 0)
        GLES20.glDepthMask(true)
        GLES20.glClearColor(r(pal.fog), g(pal.fog), b(pal.fog), 1f)
        GLES20.glClearStencil(0)
        GLES20.glClear(GLES20.GL_COLOR_BUFFER_BIT or GLES20.GL_DEPTH_BUFFER_BIT or GLES20.GL_STENCIL_BUFFER_BIT)
        if (f == null) return
        tick++
        drawSky(f, pal)
        useMeshProgram(f, pal)
        drawTerrain(f)
        drawDecals(f, pal)
        drawShadows(f)
        useMeshProgram(f, pal)
        drawMeshes(f, false)
        GLES20.glEnable(GLES20.GL_BLEND)
        GLES20.glBlendFunc(GLES20.GL_SRC_ALPHA, GLES20.GL_ONE_MINUS_SRC_ALPHA)
        drawMeshes(f, true)
        GLES20.glDepthMask(false)
        drawSprites(f, pal, f.blended)
        GLES20.glBlendFunc(GLES20.GL_SRC_ALPHA, GLES20.GL_ONE)
        drawSprites(f, pal, f.additive)
        GLES20.glDepthMask(true)
        GLES20.glDisable(GLES20.GL_BLEND)
        started = true
    }

    // ---- Passes ----

    private fun drawSky(f: Frame, p: Palette) {
        GLES20.glUseProgram(skyProgram)
        GLES20.glDepthMask(false)
        GLES20.glDisable(GLES20.GL_DEPTH_TEST)
        vec3(skyProgram, "uForward", f.forward[0], f.forward[1], f.forward[2])
        vec3(skyProgram, "uRight", f.right[0] * f.tanX, f.right[1] * f.tanX, f.right[2] * f.tanX)
        vec3(skyProgram, "uUp", f.up[0] * f.tanY, f.up[1] * f.tanY, f.up[2] * f.tanY)
        colour(skyProgram, "uTop", p.skyTop); colour(skyProgram, "uFog", p.fog); colour(skyProgram, "uSunCol", p.sun)
        sun(skyProgram, p)
        GLES20.glUniform1f(loc(skyProgram, "uStars"), if (f.theme == 2 || f.theme == 3) 1f else 0f)
        val a = GLES20.glGetAttribLocation(skyProgram, "aPos")
        GLES20.glBindBuffer(GLES20.GL_ARRAY_BUFFER, 0)
        GLES20.glEnableVertexAttribArray(a)
        GLES20.glVertexAttribPointer(a, 2, GLES20.GL_FLOAT, false, 8, skyQuad)
        GLES20.glDrawArrays(GLES20.GL_TRIANGLE_STRIP, 0, 4)
        GLES20.glDisableVertexAttribArray(a)
        GLES20.glEnable(GLES20.GL_DEPTH_TEST)
        GLES20.glDepthMask(true)
    }

    private var uModel = 0
    private var uTint = 0
    private var uAlpha = 0
    private var aPos = 0
    private var aNorm = 0
    private var aCol = 0

    private fun useMeshProgram(f: Frame, p: Palette) {
        val s = meshProgram
        GLES20.glUseProgram(s)
        GLES20.glUniformMatrix4fv(loc(s, "uVP"), 1, false, f.viewProj, 0)
        vec3(s, "uEye", f.eye[0], f.eye[1], f.eye[2])
        vec3(s, "uCam", f.eye[0], f.eye[1], f.eye[2])
        sun(s, p)
        // Lighting is computed in linear light, so colours are squared here and rooted in the shader
        fun linear(n: String, c: Int, k: Float) = vec3(s, n, r(c) * r(c) * k, g(c) * g(c) * k, b(c) * b(c) * k)
        linear("uSunCol", p.sun, p.sunPower * 1.9f)
        linear("uAmbSky", p.ambientSky, p.ambientPower * 1.15f)
        linear("uAmbGnd", p.ambientGround, p.ambientPower * 0.75f)
        colour(s, "uSkyTop", p.skyTop)
        GLES20.glActiveTexture(GLES20.GL_TEXTURE0)
        GLES20.glBindTexture(GLES20.GL_TEXTURE_2D, noise)
        GLES20.glUniform1i(loc(s, "uNoise"), 0)
        colour(s, "uFogCol", p.fog)
        GLES20.glUniform2f(loc(s, "uFog"), p.fogStart, p.fogEnd)
        GLES20.glUniform1f(loc(s, "uTime"), f.time)
        uModel = loc(s, "uModel"); uTint = loc(s, "uTint"); uAlpha = loc(s, "uAlpha")
        aPos = GLES20.glGetAttribLocation(s, "aPos")
        aNorm = GLES20.glGetAttribLocation(s, "aNorm")
        aCol = GLES20.glGetAttribLocation(s, "aCol")
    }

    private fun drawBuffer(vbo: Int, count: Int) {
        GLES20.glBindBuffer(GLES20.GL_ARRAY_BUFFER, vbo)
        GLES20.glEnableVertexAttribArray(aPos)
        GLES20.glVertexAttribPointer(aPos, 3, GLES20.GL_FLOAT, false, MeshBuilder.STRIDE, 0)
        if (aNorm >= 0) {
            GLES20.glEnableVertexAttribArray(aNorm)
            GLES20.glVertexAttribPointer(aNorm, 4, GLES20.GL_BYTE, true, MeshBuilder.STRIDE, 12)
        }
        if (aCol >= 0) {
            GLES20.glEnableVertexAttribArray(aCol)
            GLES20.glVertexAttribPointer(aCol, 4, GLES20.GL_UNSIGNED_BYTE, true, MeshBuilder.STRIDE, 16)
        }
        GLES20.glDrawArrays(GLES20.GL_TRIANGLES, 0, count)
        GLES20.glDisableVertexAttribArray(aPos)
        if (aNorm >= 0) GLES20.glDisableVertexAttribArray(aNorm)
        if (aCol >= 0) GLES20.glDisableVertexAttribArray(aCol)
    }

    private fun drawMeshes(f: Frame, translucent: Boolean) {
        for (i in 0 until f.meshCount) {
            val alpha = f.tint[i * 5 + 4]
            if ((alpha < 0.99f) != translucent) continue
            val id = f.meshId[i]
            ensureMesh(id)
            f.matrices.copyInto(single, 0, i * 16, i * 16 + 16)
            GLES20.glUniformMatrix4fv(uModel, 1, false, single, 0)
            GLES20.glUniform4f(uTint, f.tint[i * 5], f.tint[i * 5 + 1], f.tint[i * 5 + 2], f.tint[i * 5 + 3])
            GLES20.glUniform1f(uAlpha, alpha)
            drawBuffer(vbos[id], counts[id])
        }
    }

    /** Soft shadows of trees and rocks, and boat wakes, blended onto the ground. */
    private fun drawDecals(f: Frame, p: Palette) {
        val s = decalProgram
        GLES20.glUseProgram(s)
        GLES20.glUniformMatrix4fv(loc(s, "uVP"), 1, false, f.viewProj, 0)
        vec3(s, "uEye", f.eye[0], f.eye[1], f.eye[2])
        GLES20.glUniform2f(loc(s, "uFog"), p.fogStart, p.fogEnd)
        aPos = GLES20.glGetAttribLocation(s, "aPos"); aNorm = -1; aCol = GLES20.glGetAttribLocation(s, "aCol")
        GLES20.glEnable(GLES20.GL_BLEND)
        GLES20.glBlendFunc(GLES20.GL_SRC_ALPHA, GLES20.GL_ONE_MINUS_SRC_ALPHA)
        GLES20.glDepthMask(false)
        for (c in chunks.values) if (c.decalVbo != 0 && c.lastUsed == tick) drawBuffer(c.decalVbo, c.decalCount)
        GLES20.glDepthMask(true)
        GLES20.glDisable(GLES20.GL_BLEND)
    }

    private fun drawShadows(f: Frame) {
        GLES20.glUseProgram(shadowProgram)
        GLES20.glUniformMatrix4fv(loc(shadowProgram, "uVP"), 1, false, f.viewProj, 0)
        GLES20.glUniform1f(loc(shadowProgram, "uAlpha"), if (f.theme == 2 || f.theme == 3) 0.42f else 0.30f)
        uModel = loc(shadowProgram, "uModel")
        val uGround = loc(shadowProgram, "uGround")
        aPos = GLES20.glGetAttribLocation(shadowProgram, "aPos"); aNorm = -1; aCol = -1
        GLES20.glEnable(GLES20.GL_BLEND)
        GLES20.glBlendFunc(GLES20.GL_SRC_ALPHA, GLES20.GL_ONE_MINUS_SRC_ALPHA)
        GLES20.glDisable(GLES20.GL_DEPTH_TEST)
        // The stencil makes overlapping triangles darken the ground only once
        GLES20.glEnable(GLES20.GL_STENCIL_TEST)
        GLES20.glStencilFunc(GLES20.GL_EQUAL, 0, 0xFF)
        GLES20.glStencilOp(GLES20.GL_KEEP, GLES20.GL_KEEP, GLES20.GL_INCR)
        for (i in 0 until f.meshCount) {
            if (f.shadowY[i] == Frame.NO_SHADOW) continue
            val id = f.meshId[i]
            ensureMesh(id)
            f.matrices.copyInto(single, 0, i * 16, i * 16 + 16)
            GLES20.glUniformMatrix4fv(uModel, 1, false, single, 0)
            GLES20.glUniform1f(uGround, f.shadowY[i])
            drawBuffer(vbos[id], counts[id])
        }
        GLES20.glDisable(GLES20.GL_STENCIL_TEST)
        GLES20.glEnable(GLES20.GL_DEPTH_TEST)
        GLES20.glDisable(GLES20.GL_BLEND)
    }

    private fun drawSprites(f: Frame, p: Palette, batch: Frame.SpriteBatch) {
        if (batch.size == 0) return
        if (spriteBuffer.capacity() < batch.size) spriteBuffer = newInts(batch.data.size)
        spriteBuffer.clear()
        spriteBuffer.put(batch.data, 0, batch.size)
        val s = spriteProgram
        GLES20.glUseProgram(s)
        GLES20.glUniformMatrix4fv(loc(s, "uVP"), 1, false, f.viewProj, 0)
        vec3(s, "uEye", f.eye[0], f.eye[1], f.eye[2])
        GLES20.glUniform2f(loc(s, "uFog"), p.fogStart, p.fogEnd)
        GLES20.glActiveTexture(GLES20.GL_TEXTURE0)
        GLES20.glBindTexture(GLES20.GL_TEXTURE_2D, atlas)
        GLES20.glUniform1i(loc(s, "uTex"), 0)
        GLES20.glBindBuffer(GLES20.GL_ARRAY_BUFFER, 0)
        val pos = GLES20.glGetAttribLocation(s, "aPos")
        val uv = GLES20.glGetAttribLocation(s, "aUv")
        val col = GLES20.glGetAttribLocation(s, "aCol")
        GLES20.glEnableVertexAttribArray(pos); GLES20.glEnableVertexAttribArray(uv); GLES20.glEnableVertexAttribArray(col)
        spriteBuffer.position(0); GLES20.glVertexAttribPointer(pos, 3, GLES20.GL_FLOAT, false, 24, spriteBuffer)
        spriteBuffer.position(3); GLES20.glVertexAttribPointer(uv, 2, GLES20.GL_FLOAT, false, 24, spriteBuffer)
        spriteBuffer.position(5); GLES20.glVertexAttribPointer(col, 4, GLES20.GL_UNSIGNED_BYTE, true, 24, spriteBuffer)
        GLES20.glDrawArrays(GLES20.GL_TRIANGLES, 0, batch.size / 6)
        GLES20.glDisableVertexAttribArray(pos); GLES20.glDisableVertexAttribArray(uv); GLES20.glDisableVertexAttribArray(col)
    }

    // ---- Landscape streaming ----

    private fun drawTerrain(f: Frame) {
        val t = f.terrain
        if (t !== terrain) {
            for (c in chunks.values) { deleteBuffer(c.vbo); deleteBuffer(c.decalVbo) }
            chunks.clear()
            terrain = t
            readyTerrain = null
        }
        if (t == null) return
        var uploads = 0
        while (uploads < 3) {
            val b = built.poll() ?: break
            if (b.terrain !== t) continue
            val c = chunks[b.key] ?: continue
            c.vbo = upload(b.mesh.solid); c.count = b.mesh.solid.vertexCount
            if (b.mesh.decals.vertexCount > 0) { c.decalVbo = upload(b.mesh.decals); c.decalCount = b.mesh.decals.vertexCount }
            uploads++
        }
        GLES20.glUniformMatrix4fv(uModel, 1, false, identity, 0)
        GLES20.glUniform4f(uTint, 1f, 1f, 1f, 0f)
        GLES20.glUniform1f(uAlpha, 1f)
        val size = Terrain.SIZE
        val reach = 6
        val ez = floor(f.eye[2] / size).toInt(); val ex = floor(f.eye[0] / size).toInt()
        var waiting = 0
        // Nearest rows first, so what is close to the camera is generated first
        for (d in 0..reach) for (cz in if (d == 0) intArrayOf(ez) else intArrayOf(ez - d, ez + d)) {
            for (i in 0..if (t.isCanyon) 0 else reach * 2) {
                // Middle first, then alternating outward
                val cx = if (t.isCanyon) 0 else ex + if (i % 2 == 0) i / 2 else -(i + 1) / 2
                if (!visible(f, t, cx, cz)) continue
                val key = (cx.toLong() shl 32) or (cz.toLong() and 0xFFFFFFFFL)
                var c = chunks[key]
                if (c == null) {
                    if (pending.get() >= MAX_PENDING) { if (d <= NEAR_ROWS) waiting++; continue }
                    pending.incrementAndGet()
                    c = Chunk(key); chunks[key] = c
                    builder.execute {
                        try {
                            built.add(Built(t, key, t.buildChunk(cx, cz)))
                        } finally { pending.decrementAndGet() }
                    }
                }
                c.lastUsed = tick
                if (c.vbo != 0) drawBuffer(c.vbo, c.count) else if (d <= NEAR_ROWS) waiting++
            }
        }
        if (waiting == 0) readyTerrain = t
        if (tick % 60L == 0L) {
            val it = chunks.values.iterator()
            while (it.hasNext()) {
                val c = it.next()
                if (c.vbo != 0 && tick - c.lastUsed > 240) { deleteBuffer(c.vbo); deleteBuffer(c.decalVbo); it.remove() }
            }
        }
    }

    private fun visible(f: Frame, t: Terrain, cx: Int, cz: Int): Boolean {
        val s = Terrain.SIZE
        val z = (cz + 0.5f) * s - f.eye[2]
        if (t.isCanyon) return z * f.forward[2] > -1500f && abs(z) < FOG_REACH
        val x = (cx + 0.5f) * s - f.eye[0]
        val y = Terrain.BASE + 60f - f.eye[1]
        val radius = 800f
        val depth = x * f.forward[0] + y * f.forward[1] + z * f.forward[2]
        if (depth < -radius || depth > FOG_REACH) return false
        val side = abs(x * f.right[0] + y * f.right[1] + z * f.right[2])
        val vertical = abs(x * f.up[0] + y * f.up[1] + z * f.up[2])
        val d = depth.coerceAtLeast(0f)
        return side < d * f.tanX + radius * 1.35f && vertical < d * f.tanY + radius * 1.35f
    }

    // ---- GL helpers ----

    private fun ensureMesh(id: Int) {
        if (vbos[id] != 0) return
        val m = Meshes.build(id)
        vbos[id] = upload(m); counts[id] = m.vertexCount
    }

    private fun upload(m: MeshBuilder): Int {
        val ids = IntArray(1)
        GLES20.glGenBuffers(1, ids, 0)
        m.data.position(0)
        GLES20.glBindBuffer(GLES20.GL_ARRAY_BUFFER, ids[0])
        GLES20.glBufferData(GLES20.GL_ARRAY_BUFFER, m.vertexCount * MeshBuilder.STRIDE, m.data, GLES20.GL_STATIC_DRAW)
        return ids[0]
    }

    private fun deleteBuffer(id: Int) {
        if (id != 0) GLES20.glDeleteBuffers(1, intArrayOf(id), 0)
    }

    private val locations = HashMap<String, Int>()
    private fun loc(p: Int, name: String): Int = locations.getOrPut("$p$name") { GLES20.glGetUniformLocation(p, name) }
    private fun vec3(p: Int, n: String, x: Float, y: Float, z: Float) = GLES20.glUniform3f(loc(p, n), x, y, z)
    private fun colour(p: Int, n: String, c: Int) = vec3(p, n, r(c), g(c), b(c))
    private fun sun(p: Int, pal: Palette) {
        val l = sqrt(pal.sunX * pal.sunX + pal.sunY * pal.sunY + pal.sunZ * pal.sunZ)
        vec3(p, "uSun", pal.sunX / l, pal.sunY / l, pal.sunZ / l)
    }

    private fun r(c: Int) = ((c shr 16) and 255) / 255f
    private fun g(c: Int) = ((c shr 8) and 255) / 255f
    private fun b(c: Int) = (c and 255) / 255f

    private fun program(vs: String, fs: String): Int {
        locations.clear()
        val p = GLES20.glCreateProgram()
        for ((type, src) in listOf(GLES20.GL_VERTEX_SHADER to vs, GLES20.GL_FRAGMENT_SHADER to fs)) {
            val s = GLES20.glCreateShader(type)
            GLES20.glShaderSource(s, src)
            GLES20.glCompileShader(s)
            val ok = IntArray(1)
            GLES20.glGetShaderiv(s, GLES20.GL_COMPILE_STATUS, ok, 0)
            if (ok[0] == 0) Log.e(TAG, "Shader failed: ${GLES20.glGetShaderInfoLog(s)}")
            GLES20.glAttachShader(p, s)
        }
        GLES20.glLinkProgram(p)
        val ok = IntArray(1)
        GLES20.glGetProgramiv(p, GLES20.GL_LINK_STATUS, ok, 0)
        if (ok[0] == 0) Log.e(TAG, "Link failed: ${GLES20.glGetProgramInfoLog(p)}")
        return p
    }

    /** 2x2 atlas drawn in code: soft glow, ring, smoke puff and plain white. */
    private fun createAtlas(): Int {
        val n = 256; val half = n / 2
        val px = ByteBuffer.allocateDirect(n * n * 4)
        for (y in 0 until n) for (x in 0 until n) {
            val u = ((x % half) + 0.5f) / half * 2f - 1f
            val v = ((y % half) + 0.5f) / half * 2f - 1f
            val d = sqrt(u * u + v * v)
            val edge = ((1f - d) * 6f).coerceIn(0f, 1f)
            val a = when ((x / half) + 2 * (y / half)) {
                0 -> exp(-d * d * 4.2f) * edge
                1 -> exp(-(d - 0.78f) * (d - 0.78f) * 130f) * edge
                2 -> {
                    val lump = sin(u * 5f + sin(v * 4f) * 1.6f) * sin(v * 5f + u * 2f) * 0.5f + sin(u * 13f + v * 4f + sin(v * 9f)) * sin(v * 12f - u * 5f) * 0.25f
                    val body = (1.08f - d + lump * 0.30f).coerceIn(0f, 1f)
                    body * body * (3f - 2f * body) * edge
                }
                else -> 1f
            }
            px.put(-1).put(-1).put(-1).put((a * 255f).toInt().toByte())
        }
        px.position(0)
        val ids = IntArray(1)
        GLES20.glGenTextures(1, ids, 0)
        GLES20.glBindTexture(GLES20.GL_TEXTURE_2D, ids[0])
        GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_MIN_FILTER, GLES20.GL_LINEAR)
        GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_MAG_FILTER, GLES20.GL_LINEAR)
        GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_WRAP_S, GLES20.GL_CLAMP_TO_EDGE)
        GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_WRAP_T, GLES20.GL_CLAMP_TO_EDGE)
        GLES20.glTexImage2D(GLES20.GL_TEXTURE_2D, 0, GLES20.GL_RGBA, n, n, 0, GLES20.GL_RGBA, GLES20.GL_UNSIGNED_BYTE, px)
        return ids[0]
    }

    /** Tiling noise: two grain sizes in red and green, and the slope of the red one in blue and alpha. */
    private fun createNoise(): Int {
        val n = 256; val mask = n - 1
        val rnd = java.util.Random(7)
        val lattice = FloatArray(n * n) { rnd.nextFloat() }
        fun value(x: Int, y: Int, cell: Int): Float {
            val gx = x / cell; val gy = y / cell; val wrap = n / cell
            val u = (x % cell) / cell.toFloat(); val v = (y % cell) / cell.toFloat()
            val su = u * u * (3f - 2f * u); val sv = v * v * (3f - 2f * v)
            fun at(i: Int, k: Int) = lattice[((gy + k) % wrap) * n + (gx + i) % wrap + cell]
            return (at(0, 0) * (1f - su) + at(1, 0) * su) * (1f - sv) + (at(0, 1) * (1f - su) + at(1, 1) * su) * sv
        }
        val fine = FloatArray(n * n); val broad = FloatArray(n * n)
        for (y in 0 until n) for (x in 0 until n) {
            fine[y * n + x] = value(x, y, 32) * 0.40f + value(x, y, 16) * 0.28f + value(x, y, 8) * 0.20f + value(x, y, 4) * 0.12f
            broad[y * n + x] = value(x, y, 64) * 0.55f + value(x, y, 32) * 0.30f + value(y, x, 8) * 0.15f
        }
        val px = ByteBuffer.allocateDirect(n * n * 4)
        fun byte(v: Float) = (v.coerceIn(0f, 1f) * 255f).toInt().toByte()
        for (y in 0 until n) for (x in 0 until n) {
            val dx = fine[y * n + ((x + 1) and mask)] - fine[y * n + ((x - 1) and mask)]
            val dy = fine[((y + 1) and mask) * n + x] - fine[((y - 1) and mask) * n + x]
            px.put(byte(fine[y * n + x])).put(byte(broad[y * n + x])).put(byte(0.5f - dx * 2.6f)).put(byte(0.5f - dy * 2.6f))
        }
        px.position(0)
        val ids = IntArray(1)
        GLES20.glGenTextures(1, ids, 0)
        GLES20.glBindTexture(GLES20.GL_TEXTURE_2D, ids[0])
        GLES20.glTexImage2D(GLES20.GL_TEXTURE_2D, 0, GLES20.GL_RGBA, n, n, 0, GLES20.GL_RGBA, GLES20.GL_UNSIGNED_BYTE, px)
        GLES20.glGenerateMipmap(GLES20.GL_TEXTURE_2D)
        GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_MIN_FILTER, GLES20.GL_LINEAR_MIPMAP_LINEAR)
        GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_MAG_FILTER, GLES20.GL_LINEAR)
        GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_WRAP_S, GLES20.GL_REPEAT)
        GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_WRAP_T, GLES20.GL_REPEAT)
        return ids[0]
    }

    private fun newInts(n: Int): IntBuffer = ByteBuffer.allocateDirect(n * 4).order(ByteOrder.nativeOrder()).asIntBuffer()

    /** Prefers smooth edges (4x multisampling) and falls back on phones that lack it. */
    class ConfigChooser : GLSurfaceView.EGLConfigChooser {
        override fun chooseConfig(egl: EGL10, display: EGLDisplay): EGLConfig {
            val attempts = listOf(intArrayOf(8, 24, 8, 4), intArrayOf(8, 16, 8, 4), intArrayOf(8, 24, 8, 0), intArrayOf(8, 16, 8, 0), intArrayOf(5, 16, 0, 0))
            for ((colour, depth, stencil, samples) in attempts) {
                val spec = intArrayOf(
                    EGL10.EGL_RED_SIZE, colour, EGL10.EGL_GREEN_SIZE, colour, EGL10.EGL_BLUE_SIZE, colour,
                    EGL10.EGL_DEPTH_SIZE, depth, EGL10.EGL_STENCIL_SIZE, stencil,
                    EGL10.EGL_RENDERABLE_TYPE, EGL14.EGL_OPENGL_ES2_BIT,
                    EGL10.EGL_SAMPLE_BUFFERS, if (samples > 0) 1 else 0, EGL10.EGL_SAMPLES, samples, EGL10.EGL_NONE
                )
                val configs = arrayOfNulls<EGLConfig>(1)
                val found = IntArray(1)
                if (egl.eglChooseConfig(display, spec, configs, 1, found) && found[0] > 0) configs[0]?.let { return it }
            }
            throw IllegalStateException("No usable OpenGL ES 2 configuration")
        }
    }

    companion object {
        private const val TAG = "WorldRenderer"
        private const val MAX_PENDING = 4
        private const val NEAR_ROWS = 3
        private const val FOG_REACH = 6100f

        private const val PRECISION = """
#ifdef GL_FRAGMENT_PRECISION_HIGH
precision highp float;
#else
precision mediump float;
#endif
"""
        private const val MESH_VS = """
uniform mat4 uVP; uniform mat4 uModel; uniform vec3 uCam; uniform vec2 uFog;
attribute vec3 aPos; attribute vec4 aNorm; attribute vec4 aCol;
varying vec3 vPos; varying vec3 vNorm; varying vec3 vObj; varying vec4 vCol; varying float vKind; varying float vFog;
void main() {
  vec4 wp = uModel * vec4(aPos, 1.0);
  vPos = wp.xyz; vObj = aPos; vCol = aCol; vKind = aNorm.w;
  // Dividing by the squared scale keeps normals upright on unevenly stretched models
  vec3 k = vec3(dot(uModel[0].xyz, uModel[0].xyz), dot(uModel[1].xyz, uModel[1].xyz), dot(uModel[2].xyz, uModel[2].xyz));
  vNorm = normalize(mat3(uModel[0].xyz, uModel[1].xyz, uModel[2].xyz) * (aNorm.xyz / k));
  vFog = clamp((distance(wp.xyz, uCam) - uFog.x) / (uFog.y - uFog.x), 0.0, 1.0);
  gl_Position = uVP * wp;
}"""
        /** One shader for every surface; vKind selects ground, leaves, paint, panelled metal, buildings or water. */
        private const val MESH_FS = PRECISION + """
uniform sampler2D uNoise; uniform vec3 uEye; uniform vec3 uSun; uniform vec3 uSunCol; uniform vec3 uAmbSky; uniform vec3 uAmbGnd;
uniform vec3 uFogCol; uniform vec3 uSkyTop; uniform vec4 uTint; uniform float uAlpha; uniform float uTime;
varying vec3 vPos; varying vec3 vNorm; varying vec3 vObj; varying vec4 vCol; varying float vKind; varying float vFog;
void main() {
  vec3 toEye = uEye - vPos;
  float dist = length(toEye);
  vec3 v = toEye / dist;
  vec3 n = normalize(vNorm);
  vec3 base = vCol.rgb * uTint.rgb;
  base *= base;
  float emit = vCol.a; float shine = 0.05; float power = 12.0; float mirror = 0.0; float wrap = 0.0;
  vec3 extra = vec3(0.0);
  if (vKind > 0.87) {
    vec4 a = texture2D(uNoise, vPos.xz * 0.0019 + uTime * vec2(0.010, 0.007));
    vec4 b = texture2D(uNoise, vPos.xz * 0.0061 - uTime * vec2(0.013, -0.009));
    vec2 slope = (a.ba + b.ba - 1.0);
    n = normalize(vec3(slope.x * 0.85, 1.0, slope.y * 0.85));
    float foam = smoothstep(0.62, 0.95, emit + (a.r + b.r - 1.0) * 0.9) * step(0.02, emit);
    base = mix(base * (0.8 + 0.4 * a.g), vec3(0.72, 0.78, 0.80), foam);
    float edge = 1.0 - max(dot(n, v), 0.0);
    mirror = (0.05 + 0.95 * edge * edge * edge * edge * edge) * (1.0 - foam);
    shine = 1.5 * (1.0 - foam); power = 140.0; emit = 0.0;
  } else if (vKind > 0.65) {
    float along = abs(n.x) > abs(n.z) ? vPos.z : vPos.x;
    vec2 g = vec2(along / 8.5, vPos.y / 12.0);
    vec2 id = floor(g); vec2 f = fract(g);
    vec2 lot = floor(vPos.xz / 60.0);
    float rnd = fract(sin(dot(id, vec2(12.9898, 78.233)) + dot(lot, vec2(3.17, 7.31))) * 43758.5453);
    float pane = step(0.16, f.x) * step(f.x, 0.84) * step(0.22, f.y) * step(f.y, 0.80);
    float lit = step(0.74, rnd) * step(0.25, fract(sin(id.y * 4.7 + dot(lot, vec2(5.3, 1.9))) * 917.3));
    float far = smoothstep(2300.0, 4200.0, dist);
    pane = mix(pane, 0.40, far); lit = mix(lit, 0.20, far);
    vec3 lamp = mix(vec3(1.0, 0.62, 0.26), vec3(0.62, 0.80, 1.0), step(0.90, rnd)) * (0.35 + 0.9 * fract(rnd * 7.3));
    base = mix(base * (0.75 + 0.5 * texture2D(uNoise, vec2(along, vPos.y) * 0.011).r), vec3(0.012, 0.018, 0.028), pane);
    extra = lamp * pane * lit;
    mirror = pane * 0.22; shine = 0.1 + pane * 0.5; power = 40.0;
  } else if (vKind > 0.25) {
    float edge = 1.0 - max(dot(n, v), 0.0);
    mirror = 0.07 + 0.55 * edge * edge * edge;
    shine = 0.75; power = 55.0;
    if (vKind > 0.45) {
      float seam = min(abs(fract(vObj.z / 13.0) - 0.5), abs(fract(vObj.x / 17.0 + 0.5) - 0.5) * 1.3);
      base *= 0.74 + 0.26 * smoothstep(0.012, 0.045, seam);
      base *= 0.86 + 0.28 * texture2D(uNoise, vObj.xz * 0.021).r;
    }
  } else {
    float flatness = smoothstep(0.45, 0.72, abs(n.y));
    float leaf = step(0.08, vKind);
    float scale = mix(0.0085, 0.024, leaf);
    vec4 t = mix(texture2D(uNoise, vec2(vPos.x + vPos.z, vPos.y * 1.6) * scale), texture2D(uNoise, vPos.xz * scale), flatness);
    float broad = texture2D(uNoise, vPos.xz * 0.0013 + 0.37).g;
    float grain = mix(0.55 + 0.62 * t.r + 0.28 * broad, 0.10 + 1.80 * t.r, leaf);
    base *= grain;
    vec2 bump = (t.ba - 0.5) * mix(1.1, 2.2, leaf);
    n = normalize(n + vec3(bump.x, 0.0, bump.y));
    wrap = leaf * 0.35;
  }
  float sun = max((dot(n, uSun) + wrap) / (1.0 + wrap), 0.0);
  vec3 sky = uSkyTop * uSkyTop; vec3 haze = uFogCol * uFogCol;
  vec3 c = base * (mix(uAmbGnd, uAmbSky, n.y * 0.5 + 0.5) + uSunCol * sun);
  vec3 h = normalize(uSun + v);
  c += uSunCol * (pow(max(dot(n, h), 0.0), power) * shine);
  vec3 ref = reflect(-v, n);
  vec3 env = mix(uAmbGnd * 0.5, mix(haze, sky, clamp(ref.y, 0.0, 1.0)), smoothstep(-0.25, 0.1, ref.y));
  c = mix(c, env, mirror);
  c = mix(c, base * 1.7, emit) + extra;
  c = c * 1.16 / (1.0 + c * 0.24);
  c = mix(c, vec3(1.0), uTint.w);
  gl_FragColor = vec4(sqrt(mix(c, haze, vFog * vFog * (3.0 - 2.0 * vFog))), uAlpha);
}"""

        private const val DECAL_VS = """
uniform mat4 uVP; uniform vec3 uEye; uniform vec2 uFog;
attribute vec3 aPos; attribute vec4 aCol; varying vec4 vCol;
void main() {
  float fog = clamp((distance(aPos, uEye) - uFog.x) / (uFog.y - uFog.x), 0.0, 1.0);
  vCol = vec4(aCol.rgb, aCol.a * (1.0 - fog));
  gl_Position = uVP * vec4(aPos, 1.0);
}"""
        private const val DECAL_FS = """
precision mediump float;
varying vec4 vCol;
void main() { gl_FragColor = vCol; }"""

        private const val SHADOW_VS = """
uniform mat4 uVP; uniform mat4 uModel; uniform float uGround;
attribute vec3 aPos;
void main() {
  vec4 p = uModel * vec4(aPos, 1.0);
  float drop = p.y - uGround;
  gl_Position = uVP * vec4(p.x - drop * 0.16, uGround, p.z - drop * 0.10, 1.0);
}"""
        private const val SHADOW_FS = """
precision mediump float;
uniform float uAlpha;
void main() { gl_FragColor = vec4(0.0, 0.02, 0.06, uAlpha); }"""

        private const val SKY_VS = """
uniform vec3 uForward; uniform vec3 uRight; uniform vec3 uUp;
attribute vec2 aPos; varying vec3 vDir;
void main() { vDir = uForward + uRight * aPos.x + uUp * aPos.y; gl_Position = vec4(aPos, 0.0, 1.0); }"""
        private const val SKY_FS = """
#ifdef GL_FRAGMENT_PRECISION_HIGH
precision highp float;
#else
precision mediump float;
#endif
uniform vec3 uTop; uniform vec3 uFog; uniform vec3 uSunCol; uniform vec3 uSun; uniform float uStars;
varying vec3 vDir;
void main() {
  vec3 d = normalize(vDir);
  vec3 c = mix(uFog, uTop, smoothstep(0.0, 0.55, d.y));
  float s = max(dot(d, uSun), 0.0);
  c += uSunCol * (pow(s, 260.0) * 0.9 + pow(s, 14.0) * 0.22);
  if (uStars > 0.5 && d.y > 0.0) {
    vec2 g = d.xz / (d.y + 0.35) * 46.0;
    vec2 id = floor(g);
    float r = fract(sin(dot(id, vec2(12.9898, 78.233))) * 43758.5453);
    float m = 1.0 - smoothstep(0.04, 0.16, length(fract(g) - vec2(0.3 + 0.4 * r)));
    c += vec3(m * step(0.80, r) * smoothstep(0.02, 0.2, d.y));
  }
  gl_FragColor = vec4(c, 1.0);
}"""

        private const val SPRITE_VS = """
uniform mat4 uVP; uniform vec3 uEye; uniform vec2 uFog;
attribute vec3 aPos; attribute vec2 aUv; attribute vec4 aCol;
varying vec2 vUv; varying vec4 vCol;
void main() {
  vUv = aUv;
  float fog = clamp((distance(aPos, uEye) - uFog.x) / (uFog.y - uFog.x), 0.0, 1.0);
  vCol = vec4(aCol.rgb, aCol.a * (1.0 - fog));
  gl_Position = uVP * vec4(aPos, 1.0);
}"""
        private const val SPRITE_FS = """
precision mediump float;
uniform sampler2D uTex; varying vec2 vUv; varying vec4 vCol;
void main() { gl_FragColor = vec4(vCol.rgb, vCol.a * texture2D(uTex, vUv).a); }"""
    }
}
