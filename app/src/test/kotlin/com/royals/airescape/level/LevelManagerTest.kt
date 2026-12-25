package com.royals.airescape.level

import com.royals.airescape.data.Constants
import com.royals.airescape.entity.MissileType
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class LevelManagerTest {

    @Test
    fun `handcrafted levels 1 to 10 match milestone design`() {
        val l1 = LevelManager.getLevel(1)
        assertEquals(LevelMode.CANYON_RUN, l1.mode)
        assertTrue(l1.guidedStarArcs)
        assertEquals(listOf(MissileType.HOMING), l1.missileTypes)

        val l2 = LevelManager.getLevel(2)
        assertEquals(LevelMode.CANYON_RUN, l2.mode)
        assertTrue(l2.airMinesCount > 0)
        assertTrue(l2.windZonesCount > 0 && l2.hasTailwind)

        val l3 = LevelManager.getLevel(3)
        assertEquals(LevelMode.CHECKPOINT_RECON, l3.mode)
        assertEquals(3, l3.reconRingsCount)
        assertTrue(l3.subtitle.contains("Recon Rings"))

        val l4 = LevelManager.getLevel(4)
        assertEquals(LevelMode.CANYON_RUN, l4.mode)
        assertTrue(l4.rotatingLasersCount > 0)
        assertTrue(l4.splitBarriersCount > 0)

        val l5 = LevelManager.getLevel(5)
        assertEquals(LevelMode.STEALTH_RADAR, l5.mode)
        assertEquals(2, l5.themeId)
        assertEquals(3, l5.radarConesCount)

        val l6 = LevelManager.getLevel(6)
        assertEquals(LevelMode.CANYON_RUN, l6.mode)
        assertTrue(l6.hasStorms)
        assertTrue(l6.hasCrosswind && l6.windZonesCount > 0)

        val l7 = LevelManager.getLevel(7)
        assertEquals(LevelMode.TARGET_STRIKE, l7.mode)
        assertEquals(3, l7.targetDronesCount)

        val l8 = LevelManager.getLevel(8)
        assertEquals(LevelMode.CANYON_RUN, l8.mode)
        assertTrue(l8.turretsCount > 0)

        val l9 = LevelManager.getLevel(9)
        assertEquals(LevelMode.LOCKDOWN_SURVIVAL, l9.mode)
        assertEquals(30f, l9.lockdownDurationSec, 0.01f)
        assertTrue(l9.missileTypes.size >= 3)

        val l10 = LevelManager.getLevel(10)
        assertEquals(LevelMode.CANYON_RUN, l10.mode)
        assertTrue(l10.hasBoss)
        assertTrue(l10.corridorWidth < 1900f)
    }

    @Test
    fun `all 500 levels are valid solvable and deterministic`() {
        val minCorridor = 4f * Constants.PLAYER_RADIUS
        var previousMode: LevelMode? = null

        for (lvl in 1..LevelManager.TOTAL_LEVELS) {
            val cfg = LevelManager.getLevel(lvl)
            val cfgRepeat = LevelManager.getLevel(lvl)

            // Deterministic generation
            assertEquals("Level $lvl must be deterministic", cfg, cfgRepeat)

            // Solvability checks
            assertTrue(
                "Level $lvl corridorWidth (${cfg.corridorWidth}) must exceed 4 * PLAYER_RADIUS ($minCorridor)",
                cfg.corridorWidth > minCorridor
            )
            assertTrue("Level $lvl targetDistance must be positive", cfg.targetDistance > 0f)
            assertTrue("Level $lvl distanceMeters must be positive", cfg.distanceMeters > 0)
            assertTrue("Level $lvl maxMissiles must be positive", cfg.maxMissiles > 0)
            assertTrue("Level $lvl missileTypes must not be empty", cfg.missileTypes.isNotEmpty())
            assertTrue("Level $lvl themeId must be in 0..5", cfg.themeId in 0..5)
            assertFalse("Level $lvl subtitle must not be blank", cfg.subtitle.isBlank())

            // Mode-specific invariants & subtitle alignment
            when (cfg.mode) {
                LevelMode.CHECKPOINT_RECON -> {
                    assertTrue("Level $lvl reconRingsCount > 0", cfg.reconRingsCount > 0)
                    assertTrue("Level $lvl subtitle mentions Recon Rings", cfg.subtitle.contains("Recon Rings"))
                }
                LevelMode.STEALTH_RADAR -> {
                    assertTrue("Level $lvl radarConesCount > 0", cfg.radarConesCount > 0)
                    assertTrue("Level $lvl subtitle mentions Radar", cfg.subtitle.contains("Radar"))
                }
                LevelMode.TARGET_STRIKE -> {
                    assertTrue("Level $lvl targetDronesCount > 0", cfg.targetDronesCount > 0)
                    assertTrue(
                        "Level $lvl subtitle mentions Target Drones or Jammers",
                        cfg.subtitle.contains("Target Drones") || cfg.subtitle.contains("Jammers")
                    )
                }
                LevelMode.LOCKDOWN_SURVIVAL -> {
                    assertTrue("Level $lvl lockdownDurationSec >= 30s", cfg.lockdownDurationSec >= 30f)
                    assertTrue("Level $lvl subtitle mentions Lockdown", cfg.subtitle.contains("Lockdown"))
                }
                LevelMode.CANYON_RUN -> {
                    // Validated by corridorWidth & targetDistance
                }
            }

            // Boss & specialty cadence checks for procedural levels
            if (lvl >= 11) {
                if (lvl % 10 == 0) {
                    assertTrue("Level $lvl should have a boss", cfg.hasBoss)
                    assertTrue(
                        "Level $lvl should be CANYON_RUN or LOCKDOWN_SURVIVAL",
                        cfg.mode == LevelMode.CANYON_RUN || cfg.mode == LevelMode.LOCKDOWN_SURVIVAL
                    )
                } else if (lvl % 10 == 5) {
                    assertTrue(
                        "Level $lvl should be STEALTH_RADAR or TARGET_STRIKE",
                        cfg.mode == LevelMode.STEALTH_RADAR || cfg.mode == LevelMode.TARGET_STRIKE
                    )
                }

                // No two consecutive procedural levels share the same mode (including transition 10 -> 11)
                if (previousMode != null) {
                    assertNotEquals(
                        "Consecutive levels ${lvl - 1} and $lvl should not share mode $previousMode",
                        previousMode,
                        cfg.mode
                    )
                }
            }

            previousMode = cfg.mode
        }
    }

    @Test
    fun `sector identities apply expected theme and hazard emphasis`() {
        // Thunder Horizon (levels 111-120, sectorIndex = 11)
        val thunderCanyon = LevelManager.getLevel(112)
        assertTrue("Thunder Horizon enables storms", thunderCanyon.hasStorms)
        assertTrue("Thunder Horizon enables WindZones", thunderCanyon.windZonesCount > 0)

        // Iron Citadel (levels 41-50, sectorIndex = 4)
        val ironCitadel = LevelManager.getLevel(42)
        assertEquals(2, ironCitadel.themeId)

        // Phantom Void (levels 201-210, sectorIndex = 20)
        val phantomSpecialty = LevelManager.getLevel(205)
        assertEquals(LevelMode.STEALTH_RADAR, phantomSpecialty.mode)
        assertTrue(phantomSpecialty.missileTypes.contains(MissileType.STEALTH))
    }
}
