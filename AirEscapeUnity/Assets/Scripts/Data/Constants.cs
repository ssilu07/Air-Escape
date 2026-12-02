namespace AirEscape.Data
{
    /// <summary>
    /// Gameplay constants converted from 2D pixel space to 3D Unity world units (1 unit = 20px).
    /// </summary>
    public static class Constants
    {
        public const float WorldScale = 0.05f; // 1px = 0.05 Unity units (20px = 1u)

        // Player
        public const float PlayerSpeed = 20f;           // 400 px/s
        public const float PlayerRadius = 0.85f;        // ~17 px
        public const float PlayerTurnRate = 8.0f;       // rad/s

        // Missiles
        public const float MissileInitialSpeed = 17.5f; // 350 px/s
        public const float MissileMaxSpeed = 32.5f;     // 650 px/s
        public const float MissileTurnRate = 1.6f;      // rad/s
        public const float MissileRadius = 0.65f;       // ~13 px
        public const float MissileSpeedRampTime = 15f;

        // Spawning
        public const float MissileSpawnInitial = 3.5f;
        public const float MissileSpawnMin = 1.2f;
        public const float MissileSpawnDecreaseRate = 0.05f;
        public const int MaxMissilesNormal = 8;
        public const int MaxMissilesHard = 14;

        // Stars
        public const float StarSpawnInterval = 2.0f;
        public const float StarRadius = 1.15f;

        // Power-ups
        public const float PowerUpSpawnInterval = 15.0f;
        public const float PowerUpRadius = 1.0f;
        public const float PowerUpDespawnTime = 10.0f;

        // Durations & Multipliers
        public const float SpeedBoostDuration = 15.0f;
        public const float SpeedBoostMultiplier = 1.8f;
        public const float SlowMotionDuration = 15.0f;
        public const float SlowMotionMultiplier = 0.3f;
        public const float MissileJammerDuration = 15.0f;
        public const float DoubleScoreDuration = 15.0f;
        public const float BulletShootDuration = 15.0f;
        public const float PlayerBulletSpeed = 45.0f;   // 900 px/s
        public const float PlayerBulletFireRate = 0.3f;
        public const float PlayerBulletRadius = 0.5f;

        // Hard mode
        public const float HardModeSpawnMultiplier = 1.6f;
        public const float HardModeMissileSpeedMult = 1.3f;
        public const float HardModeTurnRateMult = 1.2f;

        // Special Missile Variants
        public const float StraightMissileSpeed = 27.5f; // 550 px/s
        public const float BouncingMissileSpeed = 20.0f; // 400 px/s
        public const int BouncingMissileMaxBounces = 4;
        public const int ClusterMiniCount = 3;
        public const float ClusterMiniSpeed = 25.0f;
        public const float ClusterMiniRadius = 0.45f;
        public const float ClusterMiniLifetime = 3.0f;
        public const float StealthVisibleTime = 1.2f;
        public const float StealthInvisibleTime = 0.8f;

        // Combo / Streak
        public const int StarStreakThreshold = 5;
        public const float StarStreakMultiplier = 1.5f;
        public const int MissileDestroyStreakForShield = 3;

        // Boss
        public const float BossSpawnIntervalMin = 60f;
        public const float BossSpawnIntervalMax = 90f;
        public const int BossHp = 5;
        public const float BossRadius = 1.9f;
        public const float BossSpeed = 10.5f;
        public const float BossTurnRate = 1.0f;
        public const int BossScoreReward = 200;

        // Screen Shake
        public const float ShakeDuration = 0.3f;
        public const float ShakeIntensity = 0.45f;
        public const float ShakeIntensityStrong = 0.9f;
        public const float PowerUpWarnTime = 3.0f;

        // Plane Abilities
        public const float StarMagnetRadius = 11.0f;
        public const float StarMagnetForce = 16.0f;
        public const float ShieldRegenInterval = 45.0f;
        public const float ScoreBonusMultiplier = 1.2f;

        // Economy & Coins
        public const int CoinsPerStar = 1;
        public const int CoinsPerRupee = 100;
        public const int MinWithdrawRupees = 100;
        public const int MinWithdrawCoins = MinWithdrawRupees * CoinsPerRupee;
        public const int RewardAdCoins = 20;

        // Cloud
        public const string SupabaseUrl = "https://ugnhfkhsjfkzepsnjiyk.supabase.co";
        public const string SupabaseAnonKey = "eyJhbGciOiJIUzI1NiIsInR5cCI6IkpXVCJ9.eyJpc3MiOiJzdXBhYmFzZSIsInJlZiI6InVnbmhma2hzamZremVwc25qaXlrIiwicm9sZSI6ImFub24iLCJpYXQiOjE3ODU0OTUxNzksImV4cCI6MjEwMTA3MTE3OX0.H9TAR_WGfvzgUTsnxht-n-n7ywxlfQHoMkk65L7oWdo";
        public const string PrivacyPolicyUrl = "https://royal-one.github.io/airescape/privacy_policy.html";
    }
}
