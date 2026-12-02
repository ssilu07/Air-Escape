using AirEscape.Data;
using UnityEngine;

namespace AirEscape.Level
{
    public enum LevelArchetype
    {
        OpenRun,
        MinefieldMaze,
        SlalomGates,
        LaserLabyrinth,
        StormSurge,
        SniperCanyon,
        BossArena
    }

    public class LevelConfig
    {
        public int LevelNumber;
        public string Title;
        public string Subtitle;
        public float TargetDistance; // in Unity 3D units (2D px * 0.05)
        public float CorridorWidth;  // in Unity 3D units
        public int ThemeId;
        public float MissileSpawnInterval;
        public int MaxMissiles;
        public int AirMinesCount;
        public int LaserGatesCount;
        public bool HasStorms;
        public bool HasBoss;
        public int TargetStars;
        public int RewardCoins;
        public LevelArchetype Archetype;
        public float CorridorCurveAmplitude;
        public float CorridorCurveFreq;
        public int RotatingLasersCount;
        public int WallTurretsCount;
        public bool HasWindZones;
        public int MineFormationsCount;
        public int WallStyle;
        public int StageInSector;
        public LevelBiome Biome;

        public int DistanceMeters => Mathf.RoundToInt(TargetDistance / (10f * Constants.WorldScale));
        public int SectorNumber => ((Mathf.Max(0, LevelNumber - 1)) / 10) + 1;

        public string ArchetypeBadge => Archetype switch
        {
            LevelArchetype.OpenRun => "FIRST FLIGHT",
            LevelArchetype.MinefieldMaze => "MINEFIELD MAZE",
            LevelArchetype.SlalomGates => "SLALOM RUN",
            LevelArchetype.LaserLabyrinth => "LASER LABYRINTH",
            LevelArchetype.StormSurge => "STORM SURGE",
            LevelArchetype.SniperCanyon => "SNIPER CANYON",
            LevelArchetype.BossArena => "TITAN INTERCEPT",
            _ => "AIR ESCAPE"
        };

        public string ArchetypeTip => Archetype switch
        {
            LevelArchetype.OpenRun => "Stay inside the flight corridor & follow the stars!",
            LevelArchetype.MinefieldMaze => "Weave through orbiting mine rings & clusters!",
            LevelArchetype.SlalomGates => "Zig-zag through full-width shifting laser gaps!",
            LevelArchetype.LaserLabyrinth => "Dodge rotating laser turrets & closing doors!",
            LevelArchetype.StormSurge => "Fight crosswind gusts & watch for lightning!",
            LevelArchetype.SniperCanyon => "Winding canyon! Watch for wall-mounted plasma turrets!",
            LevelArchetype.BossArena => "Defeat the Titan Boss to unlock Extraction!",
            _ => ""
        };
    }

    public static class LevelManager
    {
        public const int TotalLevels = 500;

        public static LevelConfig GetLevel(int levelNumber)
        {
            int lvl = Mathf.Clamp(levelNumber, 1, TotalLevels);
            var biome = LevelBiome.ForLevel(lvl);
            int stage = ((lvl - 1) % 10) + 1;
            const float s = Constants.WorldScale;

            switch (lvl)
            {
                case 1:
                    return new LevelConfig
                    {
                        LevelNumber = 1, Title = "Level 1: First Flight",
                        Subtitle = "Fly 400m inside the corridor to the Carrier",
                        TargetDistance = 4000f * s, CorridorWidth = 1450f * s, ThemeId = 0,
                        MissileSpawnInterval = 2.9f, MaxMissiles = 2, AirMinesCount = 2, LaserGatesCount = 2,
                        TargetStars = 8, RewardCoins = 30, Archetype = LevelArchetype.OpenRun,
                        WallStyle = 0, StageInSector = stage, Biome = biome
                    };
                case 2:
                    return new LevelConfig
                    {
                        LevelNumber = 2, Title = "Level 2: Minefield Maze",
                        Subtitle = "Weave through orbiting magnetic mine rings",
                        TargetDistance = 5400f * s, CorridorWidth = 1450f * s, ThemeId = 4,
                        MissileSpawnInterval = 2.5f, MaxMissiles = 3, AirMinesCount = 5, MineFormationsCount = 3,
                        TargetStars = 10, RewardCoins = 40, Archetype = LevelArchetype.MinefieldMaze,
                        WallStyle = 4, StageInSector = stage, Biome = biome
                    };
                case 3:
                    return new LevelConfig
                    {
                        LevelNumber = 3, Title = "Level 3: Slalom Run",
                        Subtitle = "Zig-zag through full-width shifting laser gates",
                        TargetDistance = 6800f * s, CorridorWidth = 1280f * s, ThemeId = 1,
                        MissileSpawnInterval = 2.3f, MaxMissiles = 3, AirMinesCount = 2, LaserGatesCount = 6,
                        TargetStars = 12, RewardCoins = 50, Archetype = LevelArchetype.SlalomGates,
                        WallStyle = 1, StageInSector = stage, Biome = biome
                    };
                case 4:
                    return new LevelConfig
                    {
                        LevelNumber = 4, Title = "Level 4: Storm Surge",
                        Subtitle = "Fight crosswind gusts & dodge lightning strikes",
                        TargetDistance = 7600f * s, CorridorWidth = 1380f * s, ThemeId = 2,
                        MissileSpawnInterval = 2.1f, MaxMissiles = 3, AirMinesCount = 4, LaserGatesCount = 2,
                        HasStorms = true, HasWindZones = true,
                        TargetStars = 14, RewardCoins = 60, Archetype = LevelArchetype.StormSurge,
                        WallStyle = 0, StageInSector = stage, Biome = biome
                    };
                case 5:
                    return new LevelConfig
                    {
                        LevelNumber = 5, Title = "Level 5: Titan Intercept",
                        Subtitle = "Defeat the Titan Boss to unlock the Carrier!",
                        TargetDistance = 8800f * s, CorridorWidth = 1520f * s, ThemeId = 3,
                        MissileSpawnInterval = 1.9f, MaxMissiles = 4, AirMinesCount = 4, LaserGatesCount = 3,
                        RotatingLasersCount = 2, HasBoss = true,
                        TargetStars = 18, RewardCoins = 150, Archetype = LevelArchetype.BossArena,
                        WallStyle = 3, StageInSector = stage, Biome = biome
                    };
                case 6:
                    return new LevelConfig
                    {
                        LevelNumber = 6, Title = "Level 6: Sniper Canyon",
                        Subtitle = "Winding canyon lined with plasma wall turrets",
                        TargetDistance = 7800f * s, CorridorWidth = 1140f * s, ThemeId = 1,
                        MissileSpawnInterval = 2.2f, MaxMissiles = 3, AirMinesCount = 3, LaserGatesCount = 2,
                        WallTurretsCount = 6, CorridorCurveAmplitude = 340f * s, CorridorCurveFreq = 0.0014f / s,
                        TargetStars = 14, RewardCoins = 70, Archetype = LevelArchetype.SniperCanyon,
                        WallStyle = 1, StageInSector = stage, Biome = biome
                    };
                case 7:
                    return new LevelConfig
                    {
                        LevelNumber = 7, Title = "Level 7: Laser Labyrinth",
                        Subtitle = "Survive rotating laser spinners & closing doors",
                        TargetDistance = 8400f * s, CorridorWidth = 1320f * s, ThemeId = 5,
                        MissileSpawnInterval = 2.0f, MaxMissiles = 3, AirMinesCount = 2, LaserGatesCount = 4,
                        RotatingLasersCount = 4,
                        TargetStars = 16, RewardCoins = 80, Archetype = LevelArchetype.LaserLabyrinth,
                        WallStyle = 2, StageInSector = stage, Biome = biome
                    };
                case 8:
                    return new LevelConfig
                    {
                        LevelNumber = 8, Title = "Level 8: Abyssal Rings",
                        Subtitle = "Curved trench packed with orbiting mine rings",
                        TargetDistance = 8800f * s, CorridorWidth = 1360f * s, ThemeId = 4,
                        MissileSpawnInterval = 1.9f, MaxMissiles = 4, AirMinesCount = 6, MineFormationsCount = 5,
                        CorridorCurveAmplitude = 290f * s, CorridorCurveFreq = 0.0012f / s,
                        TargetStars = 16, RewardCoins = 85, Archetype = LevelArchetype.MinefieldMaze,
                        WallStyle = 4, StageInSector = stage, Biome = biome
                    };
                case 9:
                    return new LevelConfig
                    {
                        LevelNumber = 9, Title = "Level 9: Tempest Gauntlet",
                        Subtitle = "Crosswinds, lightning & wall turrets in the dark",
                        TargetDistance = 9400f * s, CorridorWidth = 1280f * s, ThemeId = 2,
                        MissileSpawnInterval = 1.85f, MaxMissiles = 4, AirMinesCount = 3, LaserGatesCount = 3,
                        WallTurretsCount = 4, HasStorms = true, HasWindZones = true,
                        CorridorCurveAmplitude = 260f * s, CorridorCurveFreq = 0.0013f / s,
                        TargetStars = 18, RewardCoins = 95, Archetype = LevelArchetype.StormSurge,
                        WallStyle = 0, StageInSector = stage, Biome = biome
                    };
                case 10:
                    return new LevelConfig
                    {
                        LevelNumber = 10, Title = "Level 10: ★ Coastal Dawn Titan ★",
                        Subtitle = "Destroy the Sector Boss & reach the Extraction Deck",
                        TargetDistance = 10200f * s, CorridorWidth = 1520f * s, ThemeId = 3,
                        MissileSpawnInterval = 1.75f, MaxMissiles = 4, AirMinesCount = 4, LaserGatesCount = 3,
                        RotatingLasersCount = 3, WallTurretsCount = 4, HasStorms = true, HasBoss = true,
                        TargetStars = 20, RewardCoins = 180, Archetype = LevelArchetype.BossArena,
                        WallStyle = 3, StageInSector = stage, Biome = biome
                    };
                default:
                    return BuildProceduralLevel(lvl, biome, stage);
            }
        }

        private static LevelArchetype PickArchetype(int lvl)
        {
            if (lvl % 10 == 0) return LevelArchetype.BossArena;
            LevelArchetype[] pool =
            {
                LevelArchetype.SlalomGates,
                LevelArchetype.MinefieldMaze,
                LevelArchetype.SniperCanyon,
                LevelArchetype.LaserLabyrinth,
                LevelArchetype.StormSurge
            };
            int idx = (lvl * 7 + (lvl / 3) * 2 + (lvl / 11)) % pool.Length;
            int prevLvl = lvl - 1;
            int prevIdx = prevLvl % 10 == 0 ? -1 : (prevLvl * 7 + (prevLvl / 3) * 2 + (prevLvl / 11)) % pool.Length;
            if (idx == prevIdx) idx = (idx + 1) % pool.Length;
            return pool[idx];
        }

        private static LevelConfig BuildProceduralLevel(int lvl, LevelBiome biome, int stage)
        {
            const float s = Constants.WorldScale;
            bool isBossLevel = (lvl % 10 == 0);
            bool isMajorBoss = (lvl % 50 == 0);
            var rng = new System.Random(lvl * 31337 + 997);
            var archetype = PickArchetype(lvl);

            int[] waves = { -90, 0, 130 };
            int pacingWave = waves[rng.Next(3)];
            int baseMeters = Mathf.Min(2450, (int)(660 + (lvl - 10) * 3.8f));
            int distanceMeters = Mathf.Clamp(baseMeters + pacingWave, 540, 2600);
            float targetDist = distanceMeters * 10f * s;

            float baseCorridor = archetype switch
            {
                LevelArchetype.SniperCanyon => 1080f + rng.Next(140),
                LevelArchetype.SlalomGates => 1180f + rng.Next(160),
                LevelArchetype.LaserLabyrinth => 1240f + rng.Next(160),
                LevelArchetype.StormSurge => 1280f + rng.Next(180),
                LevelArchetype.MinefieldMaze => 1360f + rng.Next(180),
                LevelArchetype.BossArena => 1480f + rng.Next(120),
                _ => 1440f
            };
            float corridorWidth = Mathf.Max(1000f, baseCorridor - lvl * 0.20f) * s;

            bool hasCurve = (archetype == LevelArchetype.SniperCanyon) || (rng.NextDouble() < 0.48);
            float curveAmp = hasCurve ? (230f + (float)rng.NextDouble() * 210f) * s : 0f;
            float curveFreq = (0.0010f + (float)rng.NextDouble() * 0.0007f) / s;

            float baseInterval = Mathf.Clamp(2.15f - (lvl - 10) * 0.0026f, 0.90f, 2.15f);
            float interval = Mathf.Clamp(baseInterval + ((float)rng.NextDouble() - 0.5f) * 0.25f, 0.85f, 2.3f);
            int maxM = Mathf.Clamp(3 + (lvl / 85) + (rng.NextDouble() < 0.25 ? 1 : 0), 3, 7);

            int tier = Mathf.Min(12, lvl / 22);
            int twist = rng.Next(4);

            int laserGates = archetype switch
            {
                LevelArchetype.SlalomGates => 6 + tier + rng.Next(2),
                LevelArchetype.LaserLabyrinth => 4 + tier / 2 + rng.Next(2),
                LevelArchetype.MinefieldMaze => rng.Next(3),
                LevelArchetype.SniperCanyon => 2 + tier / 3 + rng.Next(2),
                LevelArchetype.StormSurge => 2 + tier / 3 + rng.Next(2),
                LevelArchetype.BossArena => 3 + tier / 2,
                _ => 2
            };

            int rotatingLasers = archetype switch
            {
                LevelArchetype.LaserLabyrinth => 4 + tier / 2 + rng.Next(2),
                LevelArchetype.BossArena => 3 + tier / 3,
                _ => twist == 1 ? 2 + tier / 4 : 0
            };

            int wallTurrets = archetype switch
            {
                LevelArchetype.SniperCanyon => 6 + tier + rng.Next(2),
                LevelArchetype.BossArena => 4 + tier / 2,
                _ => twist == 0 ? 3 + tier / 3 : 0
            };

            int mineFormations = archetype switch
            {
                LevelArchetype.MinefieldMaze => 4 + tier / 2 + rng.Next(2),
                LevelArchetype.BossArena => 2,
                _ => twist == 2 ? 2 + tier / 4 : 0
            };

            int looseMines = archetype == LevelArchetype.MinefieldMaze
                ? 6 + tier
                : 1 + rng.Next(3) + tier / 3;

            bool hasStorms = archetype == LevelArchetype.StormSurge || isMajorBoss || (twist == 3 && lvl >= 14);
            bool hasWindZones = archetype == LevelArchetype.StormSurge || (twist == 3 && rng.Next(2) == 1);

            var cfg = new LevelConfig
            {
                LevelNumber = lvl,
                ThemeId = lvl % 6,
                TargetDistance = targetDist,
                CorridorWidth = corridorWidth,
                MissileSpawnInterval = interval,
                MaxMissiles = maxM,
                AirMinesCount = looseMines,
                LaserGatesCount = laserGates,
                HasStorms = hasStorms,
                HasBoss = isBossLevel,
                TargetStars = Mathf.Clamp((int)(10 + lvl * 0.08f), 10, 45),
                RewardCoins = isMajorBoss ? 300 + lvl * 3 : (isBossLevel ? 150 + lvl * 2 : 45 + (int)(lvl * 0.7f)),
                Archetype = archetype,
                CorridorCurveAmplitude = curveAmp,
                CorridorCurveFreq = curveFreq,
                RotatingLasersCount = rotatingLasers,
                WallTurretsCount = wallTurrets,
                HasWindZones = hasWindZones,
                MineFormationsCount = mineFormations,
                WallStyle = (int)biome.WallPattern,
                StageInSector = stage,
                Biome = biome
            };

            cfg.Title = isMajorBoss
                ? $"Level {lvl}: ★ APEX TITAN: {biome.Name} ★"
                : isBossLevel
                    ? $"Level {lvl}: Titan Nemesis - {biome.Name}"
                    : $"Level {lvl}: {biome.Name} - {cfg.ArchetypeBadge}";

            cfg.Subtitle = isMajorBoss
                ? $"DEFEAT APEX BOSS & REACH CARRIER ({distanceMeters}m)"
                : isBossLevel
                    ? $"Destroy the Sector Titan to unlock Carrier ({distanceMeters}m)"
                    : $"{cfg.ArchetypeTip} ({distanceMeters}m)";

            return cfg;
        }
    }
}
