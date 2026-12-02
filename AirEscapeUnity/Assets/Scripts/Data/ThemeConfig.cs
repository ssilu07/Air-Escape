using System.Collections.Generic;
using UnityEngine;

namespace AirEscape.Data
{
    public class ThemeConfig
    {
        public int Id;
        public string Name;
        public Color SkyColor;
        public Color CloudColor;
        public float CloudAlpha;
        public int UnlockCost;

        public static readonly List<ThemeConfig> Themes = new()
        {
            new ThemeConfig { Id = 0, Name = "Teal Sky", SkyColor = Palette.Hex(0x26A69A), CloudColor = Palette.Hex(0xFFFFFF), CloudAlpha = 0.35f, UnlockCost = 0 },
            new ThemeConfig { Id = 1, Name = "Sunset",   SkyColor = Palette.Hex(0xE65100), CloudColor = Palette.Hex(0xFFE082), CloudAlpha = 0.40f, UnlockCost = 200 },
            new ThemeConfig { Id = 2, Name = "Night",    SkyColor = Palette.Hex(0x1A237E), CloudColor = Palette.Hex(0x9FA8DA), CloudAlpha = 0.25f, UnlockCost = 300 },
            new ThemeConfig { Id = 3, Name = "Space",    SkyColor = Palette.Hex(0x0D020D), CloudColor = Palette.Hex(0xB388FF), CloudAlpha = 0.22f, UnlockCost = 500 },
            new ThemeConfig { Id = 4, Name = "Ocean",    SkyColor = Palette.Hex(0x006064), CloudColor = Palette.Hex(0x80E8EA), CloudAlpha = 0.30f, UnlockCost = 400 },
            new ThemeConfig { Id = 5, Name = "Sakura",   SkyColor = Palette.Hex(0xAD1457), CloudColor = Palette.Hex(0xF8BBD0), CloudAlpha = 0.40f, UnlockCost = 350 }
        };

        public static ThemeConfig GetById(int id)
        {
            foreach (var t in Themes)
            {
                if (t.Id == id) return t;
            }
            return Themes[0];
        }
    }
}
