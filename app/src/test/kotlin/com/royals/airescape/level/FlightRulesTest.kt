package com.royals.airescape.level

import com.royals.airescape.data.Constants
import com.royals.airescape.data.Loadout
import com.royals.airescape.data.Parts
import com.royals.airescape.data.PlaneConfig
import com.royals.airescape.data.Upgrade
import com.royals.airescape.entity.EntityManager
import com.royals.airescape.entity.Missile
import com.royals.airescape.entity.MissileType
import com.royals.airescape.util.Vector2
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class FlightRulesTest {
    private val dt = 1f / 60f

    private fun world(level: Int?, loadout: Loadout = Loadout()) = EntityManager().apply {
        init(1200f, 2800f, levelConfig = level?.let { LevelManager.getLevel(it) }, loadout = loadout)
    }

    private fun destroy(w: EntityManager) {
        repeat(20) { if (!w.gameOver) { w.player.invulnerableTimer = 0f; w.damagePlayer() } }
        assertTrue(w.gameOver)
    }

    @Test
    fun `a revived plane is always in free sky`() {
        for (level in 1..500 step 3) for (part in 1..9) {
            val w = world(level)
            val cfg = w.levelConfig!!
            if (cfg.mode != LevelMode.LOCKDOWN_SURVIVAL) {
                val y = -cfg.targetDistance * part / 10f
                // Worst places to fall: against the wall, or in the middle where the rocks stand
                val x = w.corridorPath?.let { if (part % 2 == 0) it.getLeftWallX(y) + 5f else it.centerX(y) } ?: 0f
                w.player.position = Vector2(x, y)
            } else w.player.position = Vector2(cfg.arenaRadius * 0.95f, 0f)
            destroy(w)
            w.revive()
            val p = w.player.position; val r = Constants.PLAYER_RADIUS
            val where = "level $level part $part"
            assertFalse(where, w.gameOver)
            assertTrue(where, w.player.shieldActive && w.hull >= 1)
            assertTrue("$where in rock", w.corridorPath?.isInsideCorridor(p, r) != false)
            assertTrue("$where in barrier", w.splitBarriers.none { it.containsPoint(p, r) })
            // The flight goes on, and half a second without steering is survivable
            repeat(30) { w.update(dt) }
            assertTrue("$where lost its shield at once", w.player.shieldActive && !w.gameOver)
        }
    }

    private fun pass(w: EntityManager, gap: Float) {
        // Drops a missile beside the plane that falls behind
        val m = Missile(w.player.position + Vector2(gap, -120f), (Math.PI / 2).toFloat(), missileType = MissileType.STRAIGHT)
        w.missiles.clear(); w.missiles.add(m)
        repeat(40) { w.update(dt) }
    }

    @Test
    fun `close calls raise the multiplier and hits or time end it`() {
        val w = world(null)
        val touch = w.player.radius + Constants.MISSILE_RADIUS
        assertEquals(1, w.dareMultiplier)
        pass(w, touch * 1.9f); assertEquals(2, w.dareMultiplier)
        pass(w, touch * 1.2f); assertEquals(3, w.dareMultiplier)
        pass(w, touch * 1.2f); assertEquals(5, w.dareMultiplier)
        assertEquals(3, w.comboPasses)
        assertTrue(w.focusTimer > 0f)
        pass(w, touch * 4f); assertEquals(3, w.comboPasses)
        w.player.activateShield(); w.damagePlayer()
        assertEquals(1, w.dareMultiplier)
        w.player.invulnerableTimer = 0f
        pass(w, touch * 1.9f); assertEquals(2, w.dareMultiplier)
        w.missiles.clear(); w.player.invulnerableTimer = 100f
        repeat((EntityManager.DARE_TIME / dt).toInt() + 2) { w.missiles.clear(); w.update(dt) }
        assertEquals(1, w.dareMultiplier)
    }

    @Test
    fun `upgrades help and never hurt`() {
        for (plane in PlaneConfig.PLANES) for (up in Upgrade.entries) for (l in 1..Upgrade.MAX) {
            val a = Loadout.of(plane) { if (it == up) l - 1 else 0 }; val b = Loadout.of(plane) { if (it == up) l else 0 }
            assertTrue("${plane.name} $up $l changes nothing", a != b)
            assertTrue(b.speed >= a.speed && b.turning >= a.turning && b.extraHull >= a.extraHull && b.hitImmunity >= a.hitImmunity)
            assertTrue(b.magnetRadius >= a.magnetRadius && b.fireInterval <= a.fireInterval && b.gunTime >= a.gunTime)
        }
        val armoured = world(1, Loadout.of(PlaneConfig.PLANES[0]) { Upgrade.MAX })
        assertEquals(EntityManager.CAMPAIGN_HULL + 1, armoured.hull)
        assertTrue(armoured.player.shieldActive)
        assertTrue(Parts.forLevel(1, true) > Parts.forLevel(1, false))
    }
}
