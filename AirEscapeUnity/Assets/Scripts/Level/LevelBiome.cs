using UnityEngine;

namespace AirEscape.Level
{
    public enum BiomeBgEffect
    {
        CoastalClouds,
        VolcanicEmbers,
        NeonSynthwave,
        SonarBubbles,
        RadarCitadel,
        VortexSwirl,
        SolarCorona,
        ArcticSnow,
        NebulaStars,
        HexFortress
    }

    public enum WallPattern
    {
        EnergyStripes,
        CanyonRock,
        NeonDualRail,
        SonarBuoys,
        SteelRivets,
        CrystalShards,
        HexBarrier
    }

    public enum HudFrameStyle
    {
        SleekRound,
        CyberSharp,
        PillGlow,
        TacticalArmor
    }

    public class LevelBiome
    {
        public int Id;
        public string Name;
        public Color SkyTop;
        public Color SkyMid;
        public Color SkyBottom;
        public Color WallZoneColor;
        public Color WallAccentColor;
        public Color HudAccentColor;
        public Color LaserColor;
        public BiomeBgEffect BgEffect;
        public WallPattern WallPattern;
        public HudFrameStyle HudFrameStyle;

        private struct SkyPalette
        {
            public string Name;
            public uint Top, Mid, Bottom, Zone, WallAccent, HudAccent, Laser;
            public SkyPalette(string n, uint t, uint m, uint b, uint z, uint wa, uint ha, uint l)
            {
                Name = n; Top = t; Mid = m; Bottom = b; Zone = z; WallAccent = wa; HudAccent = ha; Laser = l;
            }
        }

        private static readonly SkyPalette[] Palettes =
        {
            new("COASTAL DAWN",   0xFF004D40, 0xFF00838F, 0xFF26C6DA, 0xBB001E24, 0xFF00E5FF, 0xFF00E5FF, 0xFFFF1744),
            new("CRIMSON RIDGE",  0xFF2B0606, 0xFF7F1D1D, 0xFFD9480F, 0xCC2A0B05, 0xFFFF6D00, 0xFFFF9100, 0xFFFFAB00),
            new("NEON SKYWAY",    0xFF0D0221, 0xFF261447, 0xFF6B1D57, 0xCC16042A, 0xFFFF2A85, 0xFF00F5D4, 0xFFFF007F),
            new("ABYSSAL TRENCH", 0xFF000B14, 0xFF00293C, 0xFF005C70, 0xCC00131C, 0xFF18FFFF, 0xFF18FFFF, 0xFF00E5FF),
            new("IRON CITADEL",   0xFF11161B, 0xFF263238, 0xFF37474F, 0xDD1A1F24, 0xFFFFD600, 0xFFFFD600, 0xFFFF3D00),
            new("VORTEX CANYON",  0xFF022118, 0xFF065F46, 0xFF10B981, 0xCC042419, 0xFF69F0AE, 0xFF00E676, 0xFFAEEA00),
            new("SOLAR FLARE",    0xFF3D0C02, 0xFFB45309, 0xFFF59E0B, 0xCC2E1002, 0xFFFFEA00, 0xFFFFD740, 0xFFFF5252),
            new("FROSTFANG PEAK", 0xFF0A1E36, 0xFF1D4E89, 0xFF7DD3FC, 0xCC0D233B, 0xFFE0F7FA, 0xFF80D8FF, 0xFF00B0FF),
            new("PLASMA NEBULA",  0xFF0A001A, 0xFF3B0764, 0xFF7E22CE, 0xCC19032E, 0xFFE040FB, 0xFFEA80FC, 0xFFD500F9),
            new("TITAN FORTRESS", 0xFF09090B, 0xFF27131A, 0xFF451A03, 0xDD12090C, 0xFFFFC400, 0xFFFFD700, 0xFFFF1744),
            new("SAKURA DUSK",    0xFF3A0624, 0xFFAD1457, 0xFFF48FB1, 0xCC2A081C, 0xFFFF80AB, 0xFFFF80AB, 0xFFFF1744),
            new("DESERT MIRAGE",  0xFF2E1A05, 0xFF9A5B13, 0xFFE6A23C, 0xCC261404, 0xFFFFB74D, 0xFFFFCA28, 0xFFFF5722)
        };

        public static LevelBiome ForLevel(int levelNumber)
        {
            int idx = Mathf.Max(0, levelNumber - 1) % 100;
            int paletteIdx = (idx * 5 + (idx / 12)) % Palettes.Length;
            int effectIdx = (idx * 3 + (idx / 10)) % 10;
            int wallIdx = (idx * 2 + (idx / 7)) % 7;
            int hudIdx = (idx + (idx / 4)) % 4;

            var p = Palettes[paletteIdx];
            return new LevelBiome
            {
                Id = idx,
                Name = p.Name,
                SkyTop = Data.Palette.Hex(p.Top),
                SkyMid = Data.Palette.Hex(p.Mid),
                SkyBottom = Data.Palette.Hex(p.Bottom),
                WallZoneColor = Data.Palette.Hex(p.Zone),
                WallAccentColor = Data.Palette.Hex(p.WallAccent),
                HudAccentColor = Data.Palette.Hex(p.HudAccent),
                LaserColor = Data.Palette.Hex(p.Laser),
                BgEffect = (BiomeBgEffect)effectIdx,
                WallPattern = (WallPattern)wallIdx,
                HudFrameStyle = (HudFrameStyle)hudIdx
            };
        }
    }
}
