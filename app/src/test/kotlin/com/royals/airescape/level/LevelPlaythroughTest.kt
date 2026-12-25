package com.royals.airescape.level

import com.royals.airescape.data.Loadout
import com.royals.airescape.data.PlaneConfig
import com.royals.airescape.data.Upgrade
import com.royals.airescape.entity.EntityManager
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.concurrent.Callable
import java.util.concurrent.Executors

class LevelPlaythroughTest {
    private fun load(level: Int) = EntityManager().apply {
        init(screenWidth = 1200f, screenHeight = 2800f, planeType = 0, planeColor = 0, hardMode = false, levelConfig = LevelManager.getLevel(level))
    }

    private fun unbeatable(levels: List<Int>, loadout: Loadout = Loadout(), tries: Int = 5): List<Int> {
        val pool = Executors.newFixedThreadPool(4)
        try {
            // Missiles are random, so a level only counts as broken when several flights all fail
            return levels.map { l -> pool.submit(Callable { if ((1..tries).any { PilotBot(LevelManager.getLevel(l), loadout).play().won }) null else l }) }.mapNotNull { it.get() }
        } finally { pool.shutdown() }
    }

    @Test
    fun `campaign levels can be finished`() {
        val all = System.getenv("ALL_LEVELS") != null
        val levels = if (all) (1..500).toList() else (1..40).toList() + (50..500 step 25).toList()
        assertEquals("Levels the pilot could not finish", emptyList<Int>(), unbeatable(levels))
    }

    @Test
    // The last arenas are hard for a fast plane without armour (about one win in two), so it gets more tries
    fun `the fastest fully upgraded plane can finish them too`() {
        val fastest = Loadout.of(PlaneConfig.PLANES.maxBy { it.speedModifier }) { if (it == Upgrade.ENGINE) Upgrade.MAX else 0 }
        val levels = if (System.getenv("ALL_LEVELS") != null) (1..500).toList() else (1..40 step 2).toList() + (50..500 step 50).toList()
        assertEquals("Levels too tight for a fast plane", emptyList<Int>(), unbeatable(levels, fastest, tries = 12))
    }

    @Test
    fun `layout is identical on every attempt and fits the corridor`() {
        for (l in 1..500 step 7) {
            val a = load(l); val b = load(l)
            assertEquals(a.airMines.map { it.position.x to it.position.y }, b.airMines.map { it.position.x to it.position.y })
            assertEquals(a.stars.size, b.stars.size)
            val cfg = a.levelConfig!!
            assertEquals(cfg.reconRingsCount, a.checkpointRings.size)
            assertEquals(cfg.targetDronesCount, a.targetDrones.size)
            assertEquals(cfg.radarConesCount, a.radarCones.size)
            assertEquals("Level $l walls", cfg.mode == LevelMode.CANYON_RUN, a.corridorPath != null)
            a.corridorPath?.let { p ->
                assertTrue("Level $l mines in rock", a.airMines.all { p.isInsideCorridor(it.position, 20f) })
                assertTrue("Level $l stars in rock", a.stars.all { p.isInsideCorridor(it.position, 10f) })
                assertTrue("Level $l rings in rock", a.checkpointRings.all { p.isInsideCorridor(it.position, 20f) })
            }
            assertTrue("Level $l has stars", a.starsAvailable > 10)
        }
    }
}
