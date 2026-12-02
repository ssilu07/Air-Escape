using System.Collections.Generic;
using UnityEngine;

namespace AirEscape.Data
{
    public enum PlaneAbility
    {
        None,
        StarMagnet,
        ShieldRegen,
        ScoreBonus,
        ExtraLife
    }

    public enum PlaneChassisStyle
    {
        PropellerTrainer,
        Interceptor,
        HeavyTransport,
        DeltaStealth,
        TwinJet,
        SweptAce
    }

    public class PlaneConfig
    {
        public int Id;
        public string Name;
        public Color ColorPrimary;
        public Color ColorSecondary;
        public float SpeedModifier;
        public int UnlockCost;
        public bool HasGun;
        public PlaneAbility Ability;
        public PlaneChassisStyle Chassis;

        public string AbilityDescription => Ability switch
        {
            PlaneAbility.StarMagnet => "Stars pulled toward you",
            PlaneAbility.ShieldRegen => "Shield regenerates every 45s",
            PlaneAbility.ScoreBonus => "Permanent +20% score bonus",
            PlaneAbility.ExtraLife => "Survive one hit without shield",
            _ => HasGun ? "Built-in twin nose cannons" : "Balanced agile fighter"
        };

        public static readonly List<PlaneConfig> Planes = new()
        {
            new PlaneConfig { Id = 0, Name = "Rookie",    ColorPrimary = Palette.Hex(0x00E676), ColorSecondary = Palette.Hex(0x00C853), SpeedModifier = 1.00f, UnlockCost = 0,    HasGun = false, Ability = PlaneAbility.None,        Chassis = PlaneChassisStyle.PropellerTrainer },
            new PlaneConfig { Id = 1, Name = "Air Force", ColorPrimary = Palette.Hex(0xB0BEC5), ColorSecondary = Palette.Hex(0x78909C), SpeedModifier = 1.05f, UnlockCost = 100,  HasGun = false, Ability = PlaneAbility.None,        Chassis = PlaneChassisStyle.Interceptor },
            new PlaneConfig { Id = 2, Name = "Aircraft",  ColorPrimary = Palette.Hex(0x40C4FF), ColorSecondary = Palette.Hex(0x0091EA), SpeedModifier = 1.10f, UnlockCost = 200,  HasGun = false, Ability = PlaneAbility.None,        Chassis = PlaneChassisStyle.HeavyTransport },
            new PlaneConfig { Id = 3, Name = "Tejas",     ColorPrimary = Palette.Hex(0x69F0AE), ColorSecondary = Palette.Hex(0x00E676), SpeedModifier = 1.15f, UnlockCost = 300,  HasGun = false, Ability = PlaneAbility.None,        Chassis = PlaneChassisStyle.DeltaStealth },
            new PlaneConfig { Id = 4, Name = "Jet",       ColorPrimary = Palette.Hex(0x7C4DFF), ColorSecondary = Palette.Hex(0x6200EA), SpeedModifier = 1.20f, UnlockCost = 400,  HasGun = true,  Ability = PlaneAbility.None,        Chassis = PlaneChassisStyle.TwinJet },
            new PlaneConfig { Id = 5, Name = "Rafale",    ColorPrimary = Palette.Hex(0xFF5252), ColorSecondary = Palette.Hex(0xD50000), SpeedModifier = 1.25f, UnlockCost = 500,  HasGun = true,  Ability = PlaneAbility.None,        Chassis = PlaneChassisStyle.SweptAce },
            new PlaneConfig { Id = 6, Name = "Magnet",    ColorPrimary = Palette.Hex(0xFFD740), ColorSecondary = Palette.Hex(0xFFC400), SpeedModifier = 1.05f, UnlockCost = 600,  HasGun = false, Ability = PlaneAbility.StarMagnet,  Chassis = PlaneChassisStyle.HeavyTransport },
            new PlaneConfig { Id = 7, Name = "Guardian",  ColorPrimary = Palette.Hex(0x4FC3F7), ColorSecondary = Palette.Hex(0x039BE5), SpeedModifier = 1.00f, UnlockCost = 700,  HasGun = false, Ability = PlaneAbility.ShieldRegen, Chassis = PlaneChassisStyle.Interceptor },
            new PlaneConfig { Id = 8, Name = "Fortune",   ColorPrimary = Palette.Hex(0xFF9800), ColorSecondary = Palette.Hex(0xE65100), SpeedModifier = 1.10f, UnlockCost = 800,  HasGun = false, Ability = PlaneAbility.ScoreBonus,  Chassis = PlaneChassisStyle.DeltaStealth },
            new PlaneConfig { Id = 9, Name = "Phoenix",   ColorPrimary = Palette.Hex(0xFF1744), ColorSecondary = Palette.Hex(0xD50000), SpeedModifier = 1.15f, UnlockCost = 1000, HasGun = true,  Ability = PlaneAbility.ExtraLife,   Chassis = PlaneChassisStyle.SweptAce }
        };

        public static PlaneConfig GetById(int id)
        {
            foreach (var p in Planes)
            {
                if (p.Id == id) return p;
            }
            return Planes[0];
        }
    }
}
