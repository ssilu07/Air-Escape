package com.royals.airescape.level

import com.royals.airescape.data.Constants
import com.royals.airescape.data.Loadout
import com.royals.airescape.entity.EntityManager
import com.royals.airescape.entity.MissileType
import com.royals.airescape.util.Vector2
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.sin

/**
 * Plays a level without a screen, to show that it can be finished. It looks about a second ahead
 * along a fan of headings and takes the safest one that still leads to the objective.
 */
class PilotBot(private val config: LevelConfig, private val loadout: Loadout = Loadout()) {
    class Result(val won: Boolean, val time: Float, val hits: Int, val progress: Float, val stars: Int, val available: Int, val reasons: List<String>)

    fun play(limitSeconds: Float = 240f): Result {
        val w = EntityManager()
        w.init(screenWidth = 1200f, screenHeight = 2800f, planeType = 0, planeColor = 0, hardMode = false, levelConfig = config, loadout = loadout)
        if (config.mode == LevelMode.TARGET_STRIKE) w.player.hasBuiltInGun = true
        val dt = 1f / 60f
        var tick = 0
        var hull = w.hull
        var hits = 0
        val reasons = ArrayList<String>()
        while (!w.gameOver && !w.levelWon && w.survivalTime < limitSeconds) {
            if (tick++ % 6 == 0) w.player.inputDirection = steer(w)
            w.update(dt)
            if (w.hull < hull) {
                hits++
                val why = w.floatingTexts.lastOrNull { !it.text.startsWith("+") }?.text ?: "destroyed"
                reasons.add("$why@${(-w.player.position.y).toInt()}")
            }
            hull = w.hull
        }
        return Result(w.levelWon, w.survivalTime, hits, w.levelProgress, w.starsCollected, w.starsAvailable, reasons)
    }

    private fun goal(w: EntityManager): Vector2 {
        val p = w.player.position
        val boss = w.bosses.firstOrNull { it.alive }
        if (boss != null && boss.guard) return boss.position
        when (config.mode) {
            LevelMode.CHECKPOINT_RECON -> w.checkpointRings.firstOrNull { !it.cleared }?.let { return it.position }
            LevelMode.TARGET_STRIKE -> w.targetDrones.filter { it.alive }.minByOrNull { it.position.distance(p) }?.let { return it.position }
            LevelMode.LOCKDOWN_SURVIVAL -> {
                if (w.lockdownTimer <= 0f && !w.isExtractionLocked) return Vector2(0f, 0f)
                // Circle with the rotating beams, midway between two of them
                val a = w.lockdownBeamAngle + PI.toFloat() / 4f + 0.2f
                val base = atan2(p.y, p.x)
                val k = Math.round((base - a) / (PI.toFloat() / 2f))
                val t = a + k * PI.toFloat() / 2f + 0.35f
                return Vector2(cos(t) * 480f, sin(t) * 480f)
            }
            else -> {}
        }
        val y = p.y - 420f
        return Vector2(w.corridorPath?.centerX(y) ?: 0f, y)
    }

    private fun steer(w: EntityManager): Vector2 {
        val p = w.player.position
        val g = goal(w)
        val want = atan2(g.y - p.y, g.x - p.x)
        var bestA = want
        var best = -1e9f
        for (i in 0 until 24) {
            val a = want + (i / 2 + i % 2) * (if (i % 2 == 0) 1 else -1) * (PI.toFloat() / 12f)
            var danger = 0f
            // Follow the real turning behaviour: the plane cannot change heading at once
            var h = w.player.angle; var x = p.x; var y = p.y
            for (s in 1..12) {
                val t = s * 0.1f
                var d = a - h
                while (d > PI) d -= 2 * PI.toFloat()
                while (d < -PI) d += 2 * PI.toFloat()
                h += d.coerceIn(-0.8f * loadout.turning, 0.8f * loadout.turning)
                x += cos(h) * 40f * loadout.speed; y += sin(h) * 40f * loadout.speed
                danger += threat(w, x, y, t) * (1.4f - t * 0.6f)
            }
            val score = cos(a - want) * 1.2f - danger
            if (score > best) { best = score; bestA = a }
        }
        return Vector2(cos(bestA), sin(bestA))
    }

    private fun near(d: Float, hit: Float, margin: Float) = if (d < hit) 10f else if (d < hit + margin) 1.5f * (1f - (d - hit) / margin) else 0f

    private fun threat(w: EntityManager, x: Float, y: Float, t: Float): Float {
        val r = Constants.PLAYER_RADIUS
        val pos = Vector2(x, y)
        var v = 0f
        w.corridorPath?.let { v += near(it.getWallDistance(pos), r, 60f) }
        for (b in w.splitBarriers) if (abs(b.yCenter - y) < 500f && b.containsPoint(pos, r + 45f)) v += if (b.containsPoint(pos, r + 6f)) 10f else 1f
        for (m in w.airMines) if (m.alive) v += near(hypot(m.position.x - x, m.position.y - y), 62f, 50f)
        for (m in w.missiles) if (m.alive) {
            // Homing missiles are assumed to keep closing in
            val sp = m.speed * m.speedScale
            var mx = m.position.x + cos(m.angle) * sp * t; var my = m.position.y + sin(m.angle) * sp * t
            if (m.missileType != MissileType.STRAIGHT && m.missileType != MissileType.BOUNCING) {
                val dx = w.player.position.x - m.position.x; val dy = w.player.position.y - m.position.y
                val l = hypot(dx, dy).coerceAtLeast(1f)
                val f = (t * 0.7f).coerceAtMost(0.8f)
                mx = mx * (1 - f) + (m.position.x + dx / l * sp * t) * f; my = my * (1 - f) + (m.position.y + dy / l * sp * t) * f
            }
            v += near(hypot(mx - x, my - y), r + m.radius + 8f, 70f)
        }
        for (q in w.turretProjectiles) if (q.alive) v += near(hypot(q.position.x + q.velocity.x * t - x, q.position.y + q.velocity.y * t - y), 34f, 50f)
        for (l in w.rotatingLasers) {
            val dx = x - l.position.x; val dy = y - l.position.y; val d = hypot(dx, dy)
            if (d > l.armLength + 50f) continue
            v += near(d, 45f, 30f)
            for (k in 0 until l.armCount) {
                val a = l.angle + l.angularSpeed * t + k * 2f * PI.toFloat() / l.armCount
                if (cos(a) * dx + sin(a) * dy > 0f) v += near(abs(-sin(a) * dx + cos(a) * dy), 32f, 60f)
            }
        }
        for (l in w.laserGates) if (abs(l.yPosition - y) < 60f && x > l.xStart - 45f && x < l.xEnd + 45f) {
            v += if (l.isBeamActive) 6f else if (l.rechargeProgress > 0.55f) 3f else 0f
        }
        for (z in w.lightningHazards) if (z.isWarning || z.isStriking) {
            val lx = z.xEnd - z.xStart; val ly = z.yEnd - z.yStart
            val k = (((x - z.xStart) * lx + (y - z.yStart) * ly) / (lx * lx + ly * ly)).coerceIn(0f, 1f)
            v += near(hypot(z.xStart + lx * k - x, z.yStart + ly * k - y), 45f, 60f)
        }
        for (c in w.radarCones) if (hypot(c.position.x - x, c.position.y - y) < c.range + 30f && c.isPointInCone(pos)) v += 1.2f
        for (b in w.bosses) if (b.alive) v += near(hypot(b.position.x - x, b.position.y - y), 70f, if (b.guard) 330f else 120f)
        if (config.mode == LevelMode.LOCKDOWN_SURVIVAL && w.lockdownTimer > 0f) {
            val d = hypot(x, y)
            if (d > 120f) for (k in 0 until 4) {
                val a = w.lockdownBeamAngle + 0.52f * t + k * PI.toFloat() / 2f
                if (cos(a) * x + sin(a) * y > 0f) v += near(abs(-sin(a) * x + cos(a) * y), 34f, 70f)
            }
            v += near(config.arenaRadius - d, 30f, 60f)
        }
        return v
    }
}
