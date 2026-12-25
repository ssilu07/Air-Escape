package com.royals.airescape.engine.gl

/** Lighting and colour set for one visual theme. Ids match `ThemeConfig`. */
class Palette(
    val skyTop: Int, val fog: Int,
    val sunX: Float, val sunY: Float, val sunZ: Float,
    val sun: Int, val sunPower: Float,
    val ambientSky: Int, val ambientGround: Int, val ambientPower: Float,
    val low: Int, val ground: Int, val high: Int, val peak: Int,
    val wall: Int, val wallTop: Int, val neon: Int,
    val cloud: Int, val cloudAlpha: Float,
    val fogStart: Float = 2700f, val fogEnd: Float = 5200f
) {
    companion object {
        private fun c(v: Long) = v.toInt()

        private val ALL = arrayOf(
            // 0 Teal Sky: tropical islands
            Palette(c(0xFF2E8FE0), c(0xFFB9E6F2), 0.45f, 0.75f, 0.35f, c(0xFFFFF3D6), 0.80f, c(0xFFBFE4FF), c(0xFF6E8F7A), 0.55f,
                c(0xFF117E9C), c(0xFFD9C59A), c(0xFF6B8C48), c(0xFF857F74), c(0xFF8C7660), c(0xFF6F8D4A), c(0xFF35E0FF), c(0xFFFFFFFF), 0.34f),
            // 1 Sunset: desert mesas
            Palette(c(0xFF4B2A7B), c(0xFFFFB07A), -0.70f, 0.42f, 0.30f, c(0xFFFFC27A), 0.95f, c(0xFFE8A0A8), c(0xFF7A3F3A), 0.50f,
                c(0xFFA85F3E), c(0xFFC0835A), c(0xFFD09C6E), c(0xFFDDB88C), c(0xFFAE6242), c(0xFFCB9063), c(0xFFFFB52E), c(0xFFFFD2A6), 0.26f),
            // 2 Night: neon city
            Palette(c(0xFF050A1C), c(0xFF18264D), 0.30f, 0.80f, -0.30f, c(0xFF9FB6FF), 0.42f, c(0xFF4A5C9C), c(0xFF26305C), 0.62f,
                c(0xFF1C2230), c(0xFF242A36), c(0xFF343C4A), c(0xFF4A5468), c(0xFF4A4E5C), c(0xFF454D5E), c(0xFFFF3D6E), c(0xFF7D92D6), 0.16f),
            // 3 Space: alien crystal world
            Palette(c(0xFF0B0320), c(0xFF35145E), -0.40f, 0.70f, 0.45f, c(0xFFE3B8FF), 0.62f, c(0xFF7A55C8), c(0xFF3A1D63), 0.60f,
                c(0xFF33225A), c(0xFF4A3570), c(0xFF64488C), c(0xFF9272B4), c(0xFF523C78), c(0xFF6E5296), c(0xFFE44DFF), c(0xFFB48CFF), 0.20f),
            // 4 Ocean: open sea and icebergs
            Palette(c(0xFF0C4A7C), c(0xFF8CC7DA), 0.50f, 0.70f, -0.35f, c(0xFFF2FAFF), 0.72f, c(0xFF9FCDEB), c(0xFF3E6E86), 0.56f,
                c(0xFF10587C), c(0xFF9DB8C4), c(0xFFDDEEF6), c(0xFFFFFFFF), c(0xFF6F98B0), c(0xFFE3F1F8), c(0xFF2BF5E6), c(0xFFEAF7FF), 0.32f),
            // 5 Sakura: blossom hills
            Palette(c(0xFF8E9BE8), c(0xFFFFD9E6), 0.55f, 0.65f, 0.40f, c(0xFFFFF0E0), 0.76f, c(0xFFFFD6EA), c(0xFF8C7F7A), 0.55f,
                c(0xFF4E93A8), c(0xFF93A968), c(0xFF7F9C5A), c(0xFFE8E0E2), c(0xFF8E7C80), c(0xFF93AC68), c(0xFFFF5FA2), c(0xFFFFF1F6), 0.34f)
        )

        fun of(theme: Int): Palette = ALL[theme.coerceIn(0, ALL.size - 1)]
    }
}
