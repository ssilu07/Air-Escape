package com.royals.airescape.data

data class ThemeConfig(
    val id: Int,
    val name: String,
    val skyColor: Long,
    val cloudColor: Long,
    val cloudAlpha: Int,
    val unlockCost: Int,
    val skyTopColor: Long = skyColor,
    val skyMidColor: Long = skyColor,
    val skyBottomColor: Long = skyColor,
    val horizonGlowColor: Long = 0x44FFFFFF,
    val hasStars: Boolean = false
) {
    companion object {
        val THEMES: List<ThemeConfig> = listOf(
            ThemeConfig(
                id = 0, name = "Teal Sky",
                skyColor = 0xFF26C6DA, cloudColor = 0xFFFFFFFF, cloudAlpha = 45, unlockCost = 0,
                skyTopColor = 0xFF0B4F6C, skyMidColor = 0xFF1481BA, skyBottomColor = 0xFF56CFE1,
                horizonGlowColor = 0x55A8F9FF, hasStars = false
            ),
            ThemeConfig(
                id = 1, name = "Sunset",
                skyColor = 0xFFFF8A65, cloudColor = 0xFFFFE082, cloudAlpha = 50, unlockCost = 200,
                skyTopColor = 0xFF2B1055, skyMidColor = 0xFFC0392B, skyBottomColor = 0xFFFF9F43,
                horizonGlowColor = 0x66FFD166, hasStars = false
            ),
            ThemeConfig(
                id = 2, name = "Night",
                skyColor = 0xFF1A237E, cloudColor = 0xFF9FA8DA, cloudAlpha = 32, unlockCost = 300,
                skyTopColor = 0xFF060B23, skyMidColor = 0xFF121F52, skyBottomColor = 0xFF283B8A,
                horizonGlowColor = 0x4438BDF8, hasStars = true
            ),
            ThemeConfig(
                id = 3, name = "Space",
                skyColor = 0xFF0D020D, cloudColor = 0xFFB388FF, cloudAlpha = 26, unlockCost = 500,
                skyTopColor = 0xFF05010E, skyMidColor = 0xFF1D0B3B, skyBottomColor = 0xFF4C1D95,
                horizonGlowColor = 0x55E040FB, hasStars = true
            ),
            ThemeConfig(
                id = 4, name = "Ocean",
                skyColor = 0xFF006064, cloudColor = 0xFF80E8EA, cloudAlpha = 38, unlockCost = 400,
                skyTopColor = 0xFF002533, skyMidColor = 0xFF005F73, skyBottomColor = 0xFF0A9396,
                horizonGlowColor = 0x5594D2BD, hasStars = false
            ),
            ThemeConfig(
                id = 5, name = "Sakura",
                skyColor = 0xFFF8BBD0, cloudColor = 0xFFFFFFFF, cloudAlpha = 48, unlockCost = 350,
                skyTopColor = 0xFF590D3D, skyMidColor = 0xFFC9184A, skyBottomColor = 0xFFFFB3C1,
                horizonGlowColor = 0x55FFE5EC, hasStars = false
            )
        )
    }
}
