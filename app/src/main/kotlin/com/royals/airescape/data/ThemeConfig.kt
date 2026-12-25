package com.royals.airescape.data

data class ThemeConfig(
    val id: Int,
    val name: String,
    val skyColor: Long,
    val cloudColor: Long,
    val cloudAlpha: Int,
    val unlockCost: Int,
    val horizonColor: Long = 0xFF004D40,
    val horizonSecondaryColor: Long = 0xFF00695C,
    val cloudUndersideColor: Long = 0xFFB2EBF2
) {
    companion object {
        val THEMES: List<ThemeConfig> = listOf(
            ThemeConfig(0, "Teal Sky", 0xFF80DEEA, 0xFFFFFFFF, 35, 0, 0xFF004D40, 0xFF00695C, 0xFFB2EBF2),
            ThemeConfig(1, "Sunset", 0xFFFF8A65, 0xFFFFE082, 40, 200, 0xFF2A0845, 0xFF4A148C, 0xFFFF8A65),
            ThemeConfig(2, "Night", 0xFF1A237E, 0xFF9FA8DA, 25, 300, 0xFF050D1A, 0xFF0F1E36, 0xFF3949AB),
            ThemeConfig(3, "Space", 0xFF0D020D, 0xFFB388FF, 15, 500, 0xFF311B92, 0xFF6A1B9A, 0xFF4A148C),
            ThemeConfig(4, "Ocean", 0xFF006064, 0xFF80E8EA, 30, 400, 0xFF002B36, 0xFF004754, 0xFF26C6DA),
            ThemeConfig(5, "Sakura", 0xFFF8BBD0, 0xFFFFFFFF, 40, 350, 0xFF6A1B4D, 0xFFAD1457, 0xFFF48FB1)
        )
    }
}
