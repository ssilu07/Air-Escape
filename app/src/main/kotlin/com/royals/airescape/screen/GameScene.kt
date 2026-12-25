package com.royals.airescape.screen

import com.royals.airescape.data.PlaneAbility
import com.royals.airescape.engine.gl.Camera3D
import com.royals.airescape.engine.gl.Frame
import com.royals.airescape.engine.gl.Meshes
import com.royals.airescape.engine.gl.Palette
import com.royals.airescape.engine.gl.Terrain
import com.royals.airescape.entity.EntityManager
import com.royals.airescape.entity.Explosion
import com.royals.airescape.entity.ExplosionStyle
import com.royals.airescape.entity.Missile
import com.royals.airescape.entity.MissileType
import com.royals.airescape.entity.PowerUpType
import com.royals.airescape.level.MissionType
import com.royals.airescape.level.TurretState
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.max
import kotlin.math.sin
import kotlin.random.Random

/** Turns the simulation in [EntityManager] into a 3D picture. Holds only visual state. */
class GameScene(private val world: EntityManager, private val theme: Int, private val planeId: Int, seed: Int) {

    val camera = Camera3D()
    val terrain = Terrain(theme, world.corridorPath, seed)
    private val palette = Palette.of(theme)
    private var time = 0f
    private var zoom = 1f
    private var introTimer = 0f

    // Trail puffs in a fixed pool, so flying never allocates
    private val puffs = Array(MAX_PUFFS) { Puff() }
    private var nextPuff = 0
    private var emitTimer = 0f

    private class Puff {
        var x = 0f; var y = 0f; var z = 0f
        var vx = 0f; var vz = 0f
        var age = 1f; var life = 0f
        var r0 = 0f; var r1 = 0f
        var color = 0; var alpha = 0f; var glow = false
    }

    private fun puff(x: Float, y: Float, z: Float, vx: Float, vz: Float, life: Float, r0: Float, r1: Float, color: Int, alpha: Float, glow: Boolean) {
        val p = puffs[nextPuff]
        nextPuff = (nextPuff + 1) % MAX_PUFFS
        p.x = x; p.y = y; p.z = z; p.vx = vx; p.vz = vz
        p.age = 0f; p.life = life; p.r0 = r0; p.r1 = r1; p.color = color; p.alpha = alpha; p.glow = glow
    }

    // ---- Per-step visual simulation ----

    fun update(dt: Float) {
        time += dt
        introTimer += dt
        val targetZoom = if (world.player.speedBoostActive) 0.88f else 1f
        zoom += (targetZoom - zoom) * (1f - exp(-4f * dt))
        for (p in puffs) if (p.age < p.life) {
            p.age += dt; p.x += p.vx * dt; p.z += p.vz * dt
        }
        emitTimer += dt
        while (emitTimer >= 0.03f) {
            emitTimer -= 0.03f
            emit()
        }
    }

    private fun emit() {
        for (m in world.missiles) {
            if (!m.alive) continue
            val a = if (m.missileType == MissileType.STEALTH) m.stealthAlpha else 1f
            if (a < 0.2f) continue
            val bx = -cos(m.angle); val bz = -sin(m.angle)
            val s = if (m.isClusterMini) 0.6f else 1f
            val jitter = (Random.nextFloat() - 0.5f) * 30f
            puff(m.position.x + bx * 36f * s, 0f, m.position.y + bz * 36f * s, bx * 45f - bz * jitter, bz * 45f + bx * jitter,
                0.85f, 7f * s, 27f * s, 0xFFF0F2F5.toInt(), 0.42f * a, false)
            puff(m.position.x + bx * 34f * s, 0f, m.position.y + bz * 34f * s, 0f, 0f, 0.16f, 15f * s, 4f, trailColour(m), 0.9f * a, true)
        }
        for (b in world.bosses) {
            if (!b.alive) continue
            for (s in floatArrayOf(-62f, 62f)) {
                val px = b.position.x - cos(b.angle) * 74f - sin(b.angle) * s
                val pz = b.position.y - sin(b.angle) * 74f + cos(b.angle) * s
                puff(px, -8f, pz, 0f, 0f, 0.8f, 12f, 40f, 0xFF4A4048.toInt(), 0.5f, false)
                puff(px, -8f, pz, 0f, 0f, 0.18f, 22f, 8f, 0xFFFF6A2E.toInt(), 0.9f, true)
            }
        }
        val pl = world.player
        if (!world.gameOver) {
            // Wing-tip vapour, stronger in hard turns
            val strong = abs(pl.bankAmount) > 0.35f || pl.speedBoostActive
            val c = cos(pl.angle); val s = sin(pl.angle)
            for (side in floatArrayOf(-1f, 1f)) {
                val px = pl.position.x - s * 54f * side - c * 26f
                val pz = pl.position.y + c * 54f * side - s * 26f
                puff(px, -side * 54f * sin(pl.bankAmount * MAX_BANK), pz, 0f, 0f, if (strong) 0.6f else 0.32f, 9f, 6f,
                    if (pl.speedBoostActive) 0xFF7FC4FF.toInt() else -1, if (strong) 0.55f else 0.22f, true)
            }
            if (world.hull < world.maxHull) {
                val hurt = world.maxHull - world.hull
                puff(pl.position.x - c * 30f, 6f, pl.position.y - s * 30f, 0f, 0f, 0.9f, 8f, 30f, 0xFF35323A.toInt(), 0.28f * hurt, false)
            }
        }
    }

    private fun trailColour(m: Missile) = when (m.missileType) {
        MissileType.STRAIGHT -> 0xFFFFB347.toInt()
        MissileType.BOUNCING -> 0xFF4DFFA8.toInt()
        MissileType.CLUSTER -> 0xFFD07BFF.toInt()
        MissileType.STEALTH -> 0xFF7FE7FF.toInt()
        else -> 0xFFFF6B3A.toInt()
    }

    // ---- Camera ----

    private fun aimCamera(w: Float, h: Float) {
        val aspect = w / h
        val tanY = 0.466f
        // Same visible width on every portrait phone; landscape falls back to a fixed visible depth
        val dist = max(VIEW_WIDTH / (2f * tanY * aspect), 1150f / (2f * tanY)) / zoom
        val settle = 1f - (introTimer / 1.6f).coerceIn(0f, 1f)
        val ease = settle * settle * settle
        val pitch = 0.92f - ease * 0.42f
        val d = dist * (1f - ease * 0.45f)
        val fx = world.cameraX + world.screenWidth / 2f + world.shakeOffsetX
        val fz = world.cameraY + world.screenHeight * EntityManager.VIEW_ANCHOR_Y + world.shakeOffsetY - 150f * (1f - ease)
        camera.look(fx, sin(pitch) * d, fz + cos(pitch) * d, fx, 0f, fz, 50f, w, h)
    }

    // ---- Scene ----

    fun build(f: Frame, w: Float, h: Float) {
        aimCamera(w, h)
        f.begin(camera, theme, time, terrain)
        val pz = world.player.position.y
        clouds(f)
        if (world.isLevelMode) level(f, pz)
        pickups(f)
        for (m in world.missiles) if (m.alive) missile(f, m)
        for (b in world.bosses) if (b.alive) {
            val yaw = yawOf(b.angle)
            f.mesh(Meshes.BOSS, b.position.x, 0f, b.position.y, yaw, roll = sin(time * 1.8f) * 0.25f, flash = b.hitFlashTimer * 5f, shadowOn = ground(b.position.x, b.position.y))
        }
        for (b in world.playerBullets) if (b.alive) {
            val c = cos(b.angle); val s = sin(b.angle)
            f.beam(b.position.x - c * 46f, 0f, b.position.y - s * 46f, b.position.x + c * 16f, 0f, b.position.y + s * 16f, 9f, 0xFF3DFF9A.toInt(), 0f, 0.95f)
            f.sprite(b.position.x, 0f, b.position.y, 13f, 0xFFD9FFE9.toInt(), 0.9f)
        }
        if (!world.gameOver) player(f)
        for (p in puffs) if (p.age < p.life) {
            val t = p.age / p.life
            f.sprite(p.x, p.y, p.z, p.r0 + (p.r1 - p.r0) * t, p.color, p.alpha * (1f - t), if (p.glow) Frame.GLOW else Frame.SMOKE, p.glow)
        }
        for (e in world.explosions) if (e.alive) explosion(f, e)
        if (world.nearMissFlashTimer > 0f) {
            val t = 1f - world.nearMissFlashTimer / world.nearMissFlashDuration
            f.sprite(world.nearMissWhooshPos.x, 0f, world.nearMissWhooshPos.y, 50f + t * 130f, 0xFF7FEBFF.toInt(), 0.8f * (1f - t), Frame.RING)
        }
    }

    private fun ground(x: Float, z: Float) = terrain.heightAt(x, z) + 4f

    private fun yawOf(angle: Float) = atan2(-cos(angle), -sin(angle))

    private fun clouds(f: Frame) {
        // Repeating field anchored to the world, below the flight plane
        val spanX = 2600f; val spanZ = 4200f
        val ox = world.cameraX + world.screenWidth / 2f; val oz = world.player.position.y - 900f
        for (i in 0 until 16) {
            val bx = (i * 811) % 2600 + time * 14f; val bz = ((i * 1373) % 4200).toFloat()
            val x = ox - spanX / 2 + mod(bx - ox, spanX); val z = oz - spanZ / 2 + mod(bz - oz, spanZ)
            if (world.corridorPath?.let { x < it.getLeftWallX(z) + 120f || x > it.getRightWallX(z) - 120f } == true) continue
            val edge = (1f - abs(z - oz) / (spanZ / 2)).coerceIn(0f, 0.25f) * 4f
            f.sprite(x, -230f - (i % 4) * 30f, z, 150f + (i % 5) * 34f, palette.cloud, palette.cloudAlpha * edge, Frame.SMOKE, false)
        }
    }

    private fun mod(a: Float, b: Float) = ((a % b) + b) % b

    private fun player(f: Frame) {
        val p = world.player
        val x = p.position.x; val z = p.position.y
        val yaw = yawOf(p.angle)
        val roll = p.bankAmount * MAX_BANK
        // Blink while immune after a hit
        val blink = p.invulnerableTimer > 0f && sin(p.invulnerableTimer * 38f) > 0f
        f.mesh(Meshes.PLANE_FIRST + planeId, x, 0f, z, yaw, roll = roll, flash = if (blink) 0.65f else 0f, shadowOn = ground(x, z))
        PlaneFx.exhaust(f, planeId, x, 0f, z, yaw, roll, time, p.speedBoostActive)
        if (p.shieldActive) {
            val s = 80f + sin(time * 5f) * 3f
            f.sprite(x, 0f, z, s * 1.22f, 0xFF4FC3F7.toInt(), 0.85f, Frame.RING)
            f.sprite(x, 0f, z, s * 1.25f, 0xFF2A8FD8.toInt(), 0.30f)
        }
        if (p.ability == PlaneAbility.STAR_MAGNET || p.loadout.magnetRadius > 0f) {
            f.sprite(x, 0f, z, 60f + mod(time * 90f, 120f), 0xFFFFD740.toInt(), 0.35f * (1f - mod(time * 90f, 120f) / 120f), Frame.RING)
        }
    }

    private fun missile(f: Frame, m: Missile) {
        val x = m.position.x; val z = m.position.y
        val alpha = if (m.missileType == MissileType.STEALTH) 0.10f + 0.90f * m.stealthAlpha else 1f
        val frozen = world.player.missileJammerActive
        val spin = if (frozen) 0f else m.spawnTime * 5f
        val id = when {
            m.isClusterMini -> Meshes.CLUSTER_MINI
            m.missileType == MissileType.STRAIGHT -> Meshes.MISSILE_STRAIGHT
            m.missileType == MissileType.BOUNCING -> Meshes.MISSILE_BOUNCING
            m.missileType == MissileType.CLUSTER -> Meshes.MISSILE_CLUSTER
            m.missileType == MissileType.STEALTH -> Meshes.MISSILE_STEALTH
            else -> Meshes.MISSILE_HOMING
        }
        f.mesh(id, x, 0f, z, yawOf(m.angle), roll = if (m.missileType == MissileType.STEALTH) sin(spin) * 0.3f else spin,
            pitch = if (m.missileType == MissileType.BOUNCING) spin else 0f, scale = 1.12f, alpha = alpha,
            color = if (frozen) 0xFF9FD8FF.toInt() else -1, shadowOn = if (alpha > 0.5f) ground(x, z) else Frame.NO_SHADOW)
        if (frozen) f.sprite(x, 0f, z, 46f, 0xFFB56BFF.toInt(), 0.5f, Frame.RING)
        // Soft halo keeps threats readable against any landscape
        f.sprite(x, 0f, z, 44f, trailColour(m), 0.30f * alpha)
    }

    private fun pickups(f: Frame) {
        val zNear = world.player.position.y + 1100f; val zFar = world.player.position.y - 3000f
        for (s in world.stars) {
            if (!s.alive || s.position.y > zNear || s.position.y < zFar) continue
            val big = s.isHighValue
            f.mesh(if (big) Meshes.STAR_BIG else Meshes.STAR, s.position.x, Terrain.bob(time, s.position.x), s.position.y,
                yaw = sin(time * 2.4f + s.position.y * 0.01f) * 0.8f, pitch = -0.7f, scale = 1.1f)
            f.sprite(s.position.x, 0f, s.position.y, if (big) 62f else 42f, if (big) 0xFFFF9A1F.toInt() else 0xFFFFC928.toInt(), 0.32f)
        }
        for (p in world.powerUps) {
            if (!p.alive || p.position.y > zNear || p.position.y < zFar) continue
            val ending = p.lifetime < 3f && sin(p.lifetime * 14f) > 0.3f
            val c = powerColour(p.type)
            f.mesh(Meshes.CAPSULE, p.position.x, Terrain.bob(time, p.position.y), p.position.y, yaw = time * 1.6f, scale = 1.25f, color = c, alpha = if (ending) 0.35f else 1f)
            f.sprite(p.position.x, 0f, p.position.y, 66f, c, 0.42f)
        }
    }

    private fun explosion(f: Frame, e: Explosion) {
        val x = e.center.x; val z = e.center.y
        val s = e.scale
        if (e.style == ExplosionStyle.BLAST) {
            val t = e.elapsed
            if (t < 0.16f) f.sprite(x, 0f, z, (70f + t * 700f) * s, 0xFFFFF6DC.toInt(), 1f - t / 0.16f)
            val fire = (t / 0.5f).coerceIn(0f, 1f)
            val smoke = (t / Explosion.DURATION).coerceIn(0f, 1f)
            for (i in 0 until 5) {
                val a = i * 1.257f + x * 0.01f
                val d = (12f + 46f * smoke) * s
                val px = x + cos(a) * d; val pz = z + sin(a) * d; val py = 40f * smoke * s + (i % 2) * 14f
                f.sprite(px, py, pz, (26f + 48f * smoke) * s, 0xFF3A3640.toInt(), 0.62f * (1f - smoke), Frame.SMOKE, false)
                f.sprite(px, py, pz, (30f + 40f * fire) * s, if (i % 2 == 0) 0xFFFF7A22.toInt() else 0xFFFFC04A.toInt(), 0.75f * (1f - fire))
            }
            val ring = (t / 0.42f).coerceIn(0f, 1f)
            f.sprite(x, 0f, z, (36f + 170f * ring) * s, e.baseColor, 0.8f * (1f - ring), Frame.RING)
        }
        for (p in e.particles) if (p.lifetime > 0f) {
            f.sprite(p.x, p.h, p.y, p.radius * 1.7f, e.baseColor, p.fade)
            f.sprite(p.x, p.h, p.y, p.radius * 0.7f, -1, p.fade)
        }
    }

    // ---- Level objects ----

    private fun level(f: Frame, pz: Float) {
        val near = pz + 1200f; val far = pz - 3600f
        fun off(z: Float) = z > near || z < far

        if (world.levelConfig?.missionType == MissionType.LOCKDOWN_SURVIVAL) arena(f, world.levelConfig!!.arenaRadius)
        finish(f, off(world.finishLine?.yPosition ?: far - 1f))

        for (w in world.windZones) {
            if (w.top > near || w.bottom < far) continue
            val dx = w.windForce.x; val dz = w.windForce.y
            val len = max(1f, abs(dx) + abs(dz))
            val help = dz < 0f
            val c = if (help) 0xFF6BFFD0.toInt() else 0xFF9FE4FF.toInt()
            val ww = w.right - w.left; val hh = w.bottom - w.top
            // Haze that fades out toward every edge
            val cx = (w.left + w.right) / 2f; val cz = (w.top + w.bottom) / 2f
            f.beam(cx, -26f, w.top, cx, -26f, cz, ww * 1.2f, c, 0f, 0.13f)
            f.beam(cx, -26f, cz, cx, -26f, w.bottom, ww * 1.2f, c, 0.13f, 0f)
            for (i in 0 until 22) {
                val u = mod((i * 0.618f) + time * 0.9f * dx / len * 500f / ww, 1f)
                val v = mod((i * 0.381f) + time * 0.9f * dz / len * 700f / hh, 1f)
                val x = w.left + u * ww; val z = w.top + v * hh
                f.beam(x, 0f, z, x - dx / len * 90f, 0f, z - dz / len * 90f, 5f, c, 0.6f, 0f)
            }
        }

        for (b in world.splitBarriers) {
            if (off(b.yCenter)) continue
            val h = Terrain.WALL_TOP - Terrain.BASE
            f.mesh(Meshes.ISLAND, b.centerX, Terrain.BASE - 10f, b.yCenter, sx = b.islandWidth / 100f, sy = (h + 10f) / 100f, sz = b.height / 100f, color = palette.wall)
            f.mesh(Meshes.ISLAND_TOP, b.centerX, Terrain.WALL_TOP, b.yCenter, sx = b.islandWidth / 100f, sy = 0.22f, sz = b.height / 100f, color = palette.wallTop)
            val y = Terrain.WALL_TOP + 3f
            for (i in 0 until Meshes.ISLAND_POINTS) {
                val p = Meshes.islandEdge(i); val n = Meshes.islandEdge(i + 1)
                f.beam(b.centerX + p[0] * b.islandWidth, y, b.yCenter + p[1] * b.height, b.centerX + n[0] * b.islandWidth, y, b.yCenter + n[1] * b.height, 6f, palette.neon, 0.8f)
            }
        }

        for (g in world.laserGates) {
            if (off(g.yPosition)) continue
            f.mesh(Meshes.PYLON, g.xStart, 0f, g.yPosition); f.mesh(Meshes.PYLON, g.xEnd, 0f, g.yPosition)
            if (g.isBeamActive) {
                f.laser(g.xStart, 0f, g.yPosition, g.xEnd, 0f, g.yPosition, 8f + sin(time * 30f), 0xFFFF1F4B.toInt())
            } else {
                // Thin line closes in from both posts as the beam recharges
                val k = g.rechargeProgress; val half = (g.xEnd - g.xStart) / 2f * k
                val c = if (k > 0.7f) 0xFFFF9A3D.toInt() else 0xFF4DFFA0.toInt()
                f.beam(g.xStart, 0f, g.yPosition, g.xStart + half, 0f, g.yPosition, 5f, c, 0.8f)
                f.beam(g.xEnd, 0f, g.yPosition, g.xEnd - half, 0f, g.yPosition, 5f, c, 0.8f)
            }
        }

        for (l in world.rotatingLasers) {
            if (off(l.position.y)) continue
            f.mesh(Meshes.HUB, l.position.x, 0f, l.position.y, yaw = -l.angle)
            for (arm in 0 until l.armCount) {
                val a = l.angle + arm * 2f * PI.toFloat() / l.armCount
                f.laser(l.position.x + cos(a) * 30f, 4f, l.position.y + sin(a) * 30f, l.position.x + cos(a) * l.armLength, 4f, l.position.y + sin(a) * l.armLength, 8f, 0xFFFF2F86.toInt())
            }
            f.sprite(l.position.x, 0f, l.position.y, l.armLength * 1.28f, 0xFFFF2F86.toInt(), 0.16f, Frame.RING)
        }

        for (h in world.lightningHazards) {
            if (off(h.position.y)) continue
            if (h.isStriking) {
                for (i in 0 until h.boltX.size - 1) f.laser(h.boltX[i], 0f, h.boltY[i], h.boltX[i + 1], 0f, h.boltY[i + 1], 9f, 0xFF62C8FF.toInt())
                f.sprite(h.position.x, 0f, h.position.y, 420f, 0xFF8FD4FF.toInt(), 0.35f)
            } else if (h.isWarning) {
                val k = 0.35f + 0.65f * h.warningProgress
                f.beam(h.xStart, 0f, h.yStart, h.xEnd, 0f, h.yEnd, 22f, 0xFFFFC23D.toInt(), 0.55f * k)
                f.beam(h.xStart, 0f, h.yStart, h.xEnd, 0f, h.yEnd, 4f, 0xFFFFF0C0.toInt(), 0.9f * k)
            }
            for ((x, z) in listOf(h.xStart to h.yStart, h.xEnd to h.yEnd)) {
                f.sprite(x, 10f, z, 70f, 0xFF39435A.toInt(), 0.85f, Frame.SMOKE, false)
                f.sprite(x + 30f, 16f, z + 12f, 52f, 0xFF4A5670.toInt(), 0.8f, Frame.SMOKE, false)
                f.sprite(x, 4f, z, 40f, 0xFF62C8FF.toInt(), if (h.isWarning) 0.7f else 0.25f)
            }
        }

        for (t in world.wallTurrets) {
            if (!t.alive || off(t.position.y)) continue
            f.mesh(Meshes.TURRET_BASE, t.position.x, 0f, t.position.y)
            f.mesh(Meshes.TURRET_HEAD, t.position.x, 0f, t.position.y, yaw = yawOf(t.aimAngle), flash = t.muzzleFlashTimer * 5f)
            if (t.state == TurretState.AIMING) {
                val c = cos(t.aimAngle); val s = sin(t.aimAngle)
                f.beam(t.position.x + c * 50f, 8f, t.position.y + s * 50f, t.position.x + c * 1000f, 0f, t.position.y + s * 1000f, 4f, 0xFFFF3040.toInt(), 0.85f, 0.15f)
            }
        }
        for (p in world.turretProjectiles) if (p.alive) {
            f.mesh(Meshes.ORB, p.position.x, 0f, p.position.y)
            f.sprite(p.position.x, 0f, p.position.y, 34f, 0xFFFF5A36.toInt(), 0.8f)
            f.beam(p.position.x, 0f, p.position.y, p.position.x - p.velocity.x * 0.08f, 0f, p.position.y - p.velocity.y * 0.08f, 11f, 0xFFFF5A36.toInt(), 0.8f, 0f)
        }

        for (m in world.airMines) {
            if (!m.alive || off(m.position.y)) continue
            val pulse = if (m.triggered) 0.5f + 0.5f * sin(time * 16f) else 0f
            f.mesh(Meshes.MINE, m.position.x, Terrain.bob(time, m.position.x) * 0.5f, m.position.y, yaw = time * 0.7f, flash = pulse * 0.45f, shadowOn = ground(m.position.x, m.position.y))
            f.sprite(m.position.x, 18f, m.position.y, if (m.triggered) 70f else 36f, 0xFFFF2A40.toInt(), 0.35f + pulse * 0.5f)
        }

        for (r in world.radarCones) {
            if (off(r.position.y)) continue
            f.mesh(Meshes.RADAR, r.position.x, 0f, r.position.y, yaw = yawOf(r.angle))
            val c = if (r.isPlayerInside) 0xFFFF2F45.toInt() else 0xFFFFB52E.toInt()
            val steps = 10
            for (i in 0 until steps) {
                val a0 = r.angle - r.coneHalfAngle + 2f * r.coneHalfAngle * i / steps
                val a1 = r.angle - r.coneHalfAngle + 2f * r.coneHalfAngle * (i + 1) / steps
                val x0 = r.position.x + cos(a0) * r.range; val z0 = r.position.y + sin(a0) * r.range
                val x1 = r.position.x + cos(a1) * r.range; val z1 = r.position.y + sin(a1) * r.range
                f.solid(r.position.x, -14f, r.position.y, r.position.x, -14f, r.position.y, x1, -14f, z1, x0, -14f, z0, c, 0.50f, if (r.isPlayerInside) 0.42f else 0.26f)
                f.beam(x0, -14f, z0, x1, -14f, z1, 5f, c, 0.8f)
            }
            for (e in floatArrayOf(-r.coneHalfAngle, r.coneHalfAngle)) {
                f.beam(r.position.x, -14f, r.position.y, r.position.x + cos(r.angle + e) * r.range, -14f, r.position.y + sin(r.angle + e) * r.range, 5f, c, 0.85f)
            }
        }

        for (r in world.checkpointRings) {
            if (r.cleared || off(r.position.y)) continue
            val c = if (r.isActive) 0xFF35E6FF.toInt() else 0xFF8C98A8.toInt()
            f.mesh(Meshes.RING, r.position.x, 0f, r.position.y, roll = time * 0.5f, color = c, alpha = if (r.isActive) 1f else 0.5f)
            if (r.isActive) {
                f.sprite(r.position.x, 0f, r.position.y, 190f + 12f * sin(time * 5f), c, 0.5f, Frame.RING)
                f.sprite(r.position.x, 0f, r.position.y, 130f, 0xFFFFD75A.toInt(), 0.16f)
            }
        }

        for (d in world.targetDrones) {
            if (!d.alive) continue
            if (!off(d.position.y)) {
                f.mesh(Meshes.DRONE, d.position.x, Terrain.bob(time, 1f), d.position.y, yaw = time * 1.4f, scale = 1.2f, flash = d.hitFlashTimer * 6f, shadowOn = ground(d.position.x, d.position.y))
                f.sprite(d.position.x, 0f, d.position.y, 90f + 8f * sin(time * 6f), 0xFFFF6A2E.toInt(), 0.7f, Frame.RING)
            }
        }
    }

    private fun arena(f: Frame, radius: Float) {
        val n = 36
        for (i in 0 until n) {
            val a0 = i * 2f * PI.toFloat() / n; val a1 = (i + 1) * 2f * PI.toFloat() / n
            val x0 = cos(a0) * radius; val z0 = sin(a0) * radius; val x1 = cos(a1) * radius; val z1 = sin(a1) * radius
            f.solid(x0, -60f, z0, x1, -60f, z1, x1, 80f, z1, x0, 80f, z0, 0xFF2BD9FF.toInt(), 0.34f, 0.02f, glow = true)
            f.beam(x0, 0f, z0, x1, 0f, z1, 9f, 0xFF35E6FF.toInt(), 0.95f)
            if (i % 6 == 0) f.mesh(Meshes.PYLON, x0, 0f, z0, color = 0xFFB8F1FF.toInt())
        }
        if (world.levelWon || world.lockdownTimer <= 0f) return
        for (k in 0 until 4) {
            val a = world.lockdownBeamAngle + k * PI.toFloat() / 2f
            f.laser(cos(a) * 140f, 0f, sin(a) * 140f, cos(a) * radius, 0f, sin(a) * radius, 8f, 0xFFFF1F4B.toInt())
        }
    }

    private fun finish(f: Frame, hidden: Boolean) {
        val line = world.finishLine ?: return
        val open = !line.isLocked
        val c = if (open) 0xFF3DFF9A.toInt() else 0xFFFF3B52.toInt()
        if (line.isPortal) {
            f.mesh(Meshes.PORTAL, line.xPosition, 0f, line.yPosition, pitch = PI.toFloat() / 2f, yaw = 0f, roll = time * (if (open) 1.6f else 0.3f), color = c, scale = 0.86f)
            f.sprite(line.xPosition, 0f, line.yPosition, if (open) 190f + 20f * sin(time * 6f) else 130f, c, if (open) 0.7f else 0.25f)
            return
        }
        if (hidden) return
        val z = line.yPosition
        f.mesh(Meshes.CARRIER, 0f, 0f, z - 120f)
        val half = line.corridorWidth / 2f
        // Curtain of light across the finish: red while sealed, green when open
        val top = if (open) 70f else 150f
        f.solid(-half, -20f, z, half, -20f, z, half, top, z, -half, top, z, c, if (open) 0.30f else 0.42f, 0.02f, glow = true)
        f.beam(-half, 0f, z, half, 0f, z, if (open) 9f else 13f, c, 0.95f)
        if (open) for (i in 0 until 5) {
            val zz = z + 520f - mod(time * 260f + i * 130f, 650f)
            f.beam(-70f, -20f, zz + 46f, 0f, -20f, zz, 8f, c, 0.7f); f.beam(70f, -20f, zz + 46f, 0f, -20f, zz, 8f, c, 0.7f)
        }
    }

    companion object {
        private const val MAX_PUFFS = 700
        private const val MAX_BANK = 1.0f
        private const val VIEW_WIDTH = 1040f

        fun powerColour(t: PowerUpType): Int = when (t) {
            PowerUpType.SHIELD -> 0xFF36B4FF.toInt()
            PowerUpType.SPEED_BOOST -> 0xFFFF8A2B.toInt()
            PowerUpType.SLOW_MOTION -> 0xFF8E6BFF.toInt()
            PowerUpType.MISSILE_JAMMER -> 0xFFEC4DFF.toInt()
            PowerUpType.DOUBLE_SCORE -> 0xFFFFCB2E.toInt()
            PowerUpType.BULLET_SHOOT -> 0xFF2BE38A.toInt()
        }
    }
}
