using UnityEngine;

namespace AirEscape.Data
{
    /// <summary>
    /// Single source of truth for AirEscape 3D's art bible palette and color utilities.
    /// </summary>
    public static class Palette
    {
        // Core Art Bible: High-Contrast Stylized Arcade Sky
        public static readonly Color SkyDeep = Hex(0x0D1B2A);
        public static readonly Color SkyMid = Hex(0x1B3A4B);
        public static readonly Color SkyHorizon = Hex(0x26C6DA);
        public static readonly Color KeyLightWarm = Hex(0xFFF2DC);
        public static readonly Color ShadowCool = Hex(0x101828);

        // Gameplay & Entities
        public static readonly Color PlayerDefault = Hex(0x00E676);
        public static readonly Color MissileRed = Hex(0xFF1744);
        public static readonly Color MissileStraight = Hex(0xFF9100);
        public static readonly Color MissileBouncing = Hex(0x00E5FF);
        public static readonly Color MissileCluster = Hex(0xD500F9);
        public static readonly Color MissileStealth = Hex(0xB0BEC5);
        public static readonly Color BossCrimson = Hex(0xD50000);
        public static readonly Color StarGold = Hex(0xFFD700);
        public static readonly Color BulletGreen = Hex(0x00E676);

        // Power-Ups
        public static readonly Color ShieldBlue = Hex(0x4FC3F7);
        public static readonly Color SpeedOrange = Hex(0xFF9800);
        public static readonly Color SlowPurple = Hex(0x7C4DFF);
        public static readonly Color JammerMagenta = Hex(0xE040FB);
        public static readonly Color DoubleGold = Hex(0xFFD740);
        public static readonly Color GunGreen = Hex(0x00E676);

        // UI Shell
        public static readonly Color UiBgDark = Hex(0x0B132B);
        public static readonly Color UiCard = Hex(0x16213E);
        public static readonly Color UiCardAlt = Hex(0x0F3460);
        public static readonly Color UiTextWhite = Hex(0xFFFFFF);
        public static readonly Color UiTextMuted = Hex(0xB0BEC5);
        public static readonly Color UiAccentCyan = Hex(0x00E5FF);
        public static readonly Color UiAccentGreen = Hex(0x00E676);
        public static readonly Color UiAccentGold = Hex(0xFFD700);
        public static readonly Color UiAccentRed = Hex(0xFF1744);

        public static Color Hex(uint argbOrRgb)
        {
            // Support both 0xRRGGBB and 0xAARRGGBB
            if (argbOrRgb <= 0xFFFFFF)
            {
                float r = ((argbOrRgb >> 16) & 0xFF) / 255f;
                float g = ((argbOrRgb >> 8) & 0xFF) / 255f;
                float b = (argbOrRgb & 0xFF) / 255f;
                return new Color(r, g, b, 1f);
            }
            else
            {
                float a = ((argbOrRgb >> 24) & 0xFF) / 255f;
                float r = ((argbOrRgb >> 16) & 0xFF) / 255f;
                float g = ((argbOrRgb >> 8) & 0xFF) / 255f;
                float b = (argbOrRgb & 0xFF) / 255f;
                return new Color(r, g, b, a);
            }
        }
    }
}
