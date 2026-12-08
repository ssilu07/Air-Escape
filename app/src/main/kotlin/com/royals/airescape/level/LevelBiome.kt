package com.royals.airescape.level

enum class BiomeBgEffect {
    COASTAL_CLOUDS,   // Soft sky clouds & ocean breeze
    VOLCANIC_EMBERS,  // Rising glowing volcanic embers & caldera silhouette
    NEON_SYNTHWAVE,   // Cyberpunk neon grid & retro horizon sun bars
    SONAR_BUBBLES,    // Deep-sea pulsing sonar rings & rising bubbles
    RADAR_CITADEL,    // Military rotating radar sweep & tactical range rings
    VORTEX_SWIRL,     // Swirling wind vortex rings & speed dust
    SOLAR_CORONA,     // Pulsing solar corona arcs & golden flare particles
    ARCTIC_SNOW,      // Drifting blizzard snowflakes & glacial mountain peaks
    NEBULA_STARS,     // Glowing multi-hue cosmic nebula & starfield
    HEX_FORTRESS      // Imperial hexagonal energy shield grid
}

enum class WallPattern {
    ENERGY_STRIPES,
    CANYON_ROCK,
    NEON_DUAL_RAIL,
    SONAR_BUOYS,
    STEEL_RIVETS,
    CRYSTAL_SHARDS,
    HEX_BARRIER
}

enum class HudFrameStyle {
    SLEEK_ROUND,      // Classic rounded glass cards
    CYBER_SHARP,      // Sharp high-tech angular HUD corners
    PILL_GLOW,        // Extra-rounded neon pill HUD
    TACTICAL_ARMOR    // Heavy military beveled glass frame
}

/**
 * Complete visual & UI identity for a level.
 * Every level from 1 to 100 gets a unique combination of Sky Palette, Background Effect,
 * Corridor Wall Architecture, HUD Frame Style, HUD Accent, and Laser Color — and
 * consecutive levels NEVER share the same world or UI! After Level 100, it rotates cleanly.
 */
data class LevelBiome(
    val id: Int,
    val name: String,
    val skyTop: Int,
    val skyMid: Int,
    val skyBottom: Int,
    val wallZoneColor: Int,
    val wallAccentColor: Int,
    val hudAccentColor: Int,
    val laserColor: Int,
    val bgEffect: BiomeBgEffect,
    val wallPattern: WallPattern,
    val hudFrameStyle: HudFrameStyle = HudFrameStyle.SLEEK_ROUND
) {
    fun getSkyColors(): IntArray = intArrayOf(skyTop, skyMid, skyBottom)

    private data class SkyPalette(
        val name: String,
        val top: Int,
        val mid: Int,
        val bottom: Int,
        val zone: Int,
        val wallAccent: Int,
        val hudAccent: Int,
        val laser: Int
    )

    companion object {
        private val PALETTES = listOf(
            SkyPalette("COASTAL DAWN",    0xFF004D40.toInt(), 0xFF00838F.toInt(), 0xFF26C6DA.toInt(), 0xBB001E24.toInt(), 0xFF00E5FF.toInt(), 0xFF00E5FF.toInt(), 0xFFFF1744.toInt()),
            SkyPalette("CRIMSON RIDGE",   0xFF2B0606.toInt(), 0xFF7F1D1D.toInt(), 0xFFD9480F.toInt(), 0xCC2A0B05.toInt(), 0xFFFF6D00.toInt(), 0xFFFF9100.toInt(), 0xFFFFAB00.toInt()),
            SkyPalette("NEON SKYWAY",     0xFF0D0221.toInt(), 0xFF261447.toInt(), 0xFF6B1D57.toInt(), 0xCC16042A.toInt(), 0xFFFF2A85.toInt(), 0xFF00F5D4.toInt(), 0xFFFF007F.toInt()),
            SkyPalette("ABYSSAL TRENCH",  0xFF000B14.toInt(), 0xFF00293C.toInt(), 0xFF005C70.toInt(), 0xCC00131C.toInt(), 0xFF18FFFF.toInt(), 0xFF18FFFF.toInt(), 0xFF00E5FF.toInt()),
            SkyPalette("IRON CITADEL",    0xFF11161B.toInt(), 0xFF263238.toInt(), 0xFF37474F.toInt(), 0xDD1A1F24.toInt(), 0xFFFFD600.toInt(), 0xFFFFD600.toInt(), 0xFFFF3D00.toInt()),
            SkyPalette("VORTEX CANYON",   0xFF022118.toInt(), 0xFF065F46.toInt(), 0xFF10B981.toInt(), 0xCC042419.toInt(), 0xFF69F0AE.toInt(), 0xFF00E676.toInt(), 0xFFAEEA00.toInt()),
            SkyPalette("SOLAR FLARE",     0xFF3D0C02.toInt(), 0xFFB45309.toInt(), 0xFFF59E0B.toInt(), 0xCC2E1002.toInt(), 0xFFFFEA00.toInt(), 0xFFFFD740.toInt(), 0xFFFF5252.toInt()),
            SkyPalette("FROSTFANG PEAK",  0xFF0A1E36.toInt(), 0xFF1D4E89.toInt(), 0xFF7DD3FC.toInt(), 0xCC0D233B.toInt(), 0xFFE0F7FA.toInt(), 0xFF80D8FF.toInt(), 0xFF00B0FF.toInt()),
            SkyPalette("PLASMA NEBULA",   0xFF0A001A.toInt(), 0xFF3B0764.toInt(), 0xFF7E22CE.toInt(), 0xCC19032E.toInt(), 0xFFE040FB.toInt(), 0xFFEA80FC.toInt(), 0xFFD500F9.toInt()),
            SkyPalette("TITAN FORTRESS",  0xFF09090B.toInt(), 0xFF27131A.toInt(), 0xFF451A03.toInt(), 0xDD12090C.toInt(), 0xFFFFC400.toInt(), 0xFFFFD700.toInt(), 0xFFFF1744.toInt()),
            SkyPalette("SAKURA DUSK",     0xFF3A0624.toInt(), 0xFFAD1457.toInt(), 0xFFF48FB1.toInt(), 0xCC2A081C.toInt(), 0xFFFF80AB.toInt(), 0xFFFF80AB.toInt(), 0xFFFF1744.toInt()),
            SkyPalette("DESERT MIRAGE",   0xFF2E1A05.toInt(), 0xFF9A5B13.toInt(), 0xFFE6A23C.toInt(), 0xCC261404.toInt(), 0xFFFFB74D.toInt(), 0xFFFFCA28.toInt(), 0xFFFF5722.toInt())
        )

        private val EFFECTS = BiomeBgEffect.values()
        private val WALLS = WallPattern.values()
        private val HUD_STYLES = HudFrameStyle.values()

        /**
         * Builds a unique visual UI/Biome for EVERY level 1..100 (and rotates cleanly after 100).
         * Uses coprime strides so two consecutive levels NEVER share the same Sky Palette,
         * Background Effect, Wall Architecture, or HUD Frame Style!
         */
        fun forLevel(levelNumber: Int): LevelBiome {
            // Unique cycle across Levels 1-100; rotates identically after Level 100
            val idx = ((levelNumber - 1).coerceAtLeast(0)) % 100

            // Coprime strides guarantee zero consecutive repeats and 100 unique combinations
            val paletteIdx = (idx * 5 + (idx / 12)) % PALETTES.size
            val effectIdx = (idx * 3 + (idx / 10)) % EFFECTS.size
            val wallIdx = (idx * 2 + (idx / 7)) % WALLS.size
            val hudIdx = (idx + (idx / 4)) % HUD_STYLES.size

            val p = PALETTES[paletteIdx]
            return LevelBiome(
                id = idx,
                name = p.name,
                skyTop = p.top,
                skyMid = p.mid,
                skyBottom = p.bottom,
                wallZoneColor = p.zone,
                wallAccentColor = p.wallAccent,
                hudAccentColor = p.hudAccent,
                laserColor = p.laser,
                bgEffect = EFFECTS[effectIdx],
                wallPattern = WALLS[wallIdx],
                hudFrameStyle = HUD_STYLES[hudIdx]
            )
        }
    }
}
