using System;
using System.Collections.Generic;
using UnityEngine;

namespace AirEscape.Data
{
    public enum ChallengeType
    {
        CollectStars,
        SurviveSeconds,
        DestroyMissiles,
        CollectShields
    }

    [Serializable]
    public class DailyChallenge
    {
        public ChallengeType Type;
        public int Target;
        public int Progress;
        public bool Rewarded;

        public bool IsCompleted => Progress >= Target;
        public int RewardStars => Mathf.Max(5, Target / 2);

        public string Description => Type switch
        {
            ChallengeType.CollectStars => $"Collect {Target} stars",
            ChallengeType.SurviveSeconds => $"Survive for {Target} seconds",
            ChallengeType.DestroyMissiles => $"Destroy {Target} missiles",
            ChallengeType.CollectShields => $"Collect {Target} shields",
            _ => ""
        };
    }

    /// <summary>
    /// Persists player progress, unlocks, settings, wallet, and daily challenges via PlayerPrefs.
    /// </summary>
    public static class GameData
    {
        private const string KeyPlayerId = "ae_player_id";
        private const string KeyTotalStars = "ae_total_stars";
        private const string KeyTotalCoins = "ae_total_coins";
        private const string KeyHighScore = "ae_high_score";
        private const string KeySelectedPlane = "ae_selected_plane";
        private const string KeySelectedTheme = "ae_selected_theme";
        private const string KeyControlType = "ae_control_type";
        private const string KeyHardMode = "ae_hard_mode";
        private const string KeySoundEnabled = "ae_sound_enabled";
        private const string KeyColorblind = "ae_colorblind_mode";
        private const string KeyHighestLevel = "ae_highest_level";
        private const string KeySelectedLevel = "ae_selected_level";
        private const string KeyIsLevelMode = "ae_is_level_mode";
        private const string KeyUpiId = "ae_saved_upi";
        private const string KeyUnlockedPlanes = "ae_unlocked_planes";
        private const string KeyUnlockedThemes = "ae_unlocked_themes";
        private const string KeyDailyDay = "ae_daily_day";
        private const string KeyDailyJson = "ae_daily_json";

        public static string PlayerId
        {
            get
            {
                string id = PlayerPrefs.GetString(KeyPlayerId, "");
                if (string.IsNullOrEmpty(id))
                {
                    id = "usr_" + Guid.NewGuid().ToString("N").Substring(0, 12);
                    PlayerPrefs.SetString(KeyPlayerId, id);
                    PlayerPrefs.Save();
                }
                return id;
            }
        }

        public static int TotalStars
        {
            get => PlayerPrefs.GetInt(KeyTotalStars, 0);
            set { PlayerPrefs.SetInt(KeyTotalStars, Mathf.Max(0, value)); PlayerPrefs.Save(); }
        }

        public static int TotalCoins
        {
            get => PlayerPrefs.GetInt(KeyTotalCoins, 0);
            set { PlayerPrefs.SetInt(KeyTotalCoins, Mathf.Max(0, value)); PlayerPrefs.Save(); }
        }

        public static void AddCoins(int amount)
        {
            if (amount <= 0) return;
            TotalCoins += amount;
        }

        public static bool DeductCoins(int amount)
        {
            if (amount <= 0 || TotalCoins < amount) return false;
            TotalCoins -= amount;
            return true;
        }

        public static int HighScore
        {
            get => PlayerPrefs.GetInt(KeyHighScore, 0);
            set { PlayerPrefs.SetInt(KeyHighScore, Mathf.Max(0, value)); PlayerPrefs.Save(); }
        }

        public static int SelectedPlane
        {
            get => PlayerPrefs.GetInt(KeySelectedPlane, 0);
            set { PlayerPrefs.SetInt(KeySelectedPlane, value); PlayerPrefs.Save(); }
        }

        public static int SelectedTheme
        {
            get => PlayerPrefs.GetInt(KeySelectedTheme, 0);
            set { PlayerPrefs.SetInt(KeySelectedTheme, value); PlayerPrefs.Save(); }
        }

        // 0 = Joystick (+WASD), 1 = Touch/Mouse, 2 = Buttons (+A/D)
        public static int ControlType
        {
            get => PlayerPrefs.GetInt(KeyControlType, 0);
            set { PlayerPrefs.SetInt(KeyControlType, Mathf.Clamp(value, 0, 2)); PlayerPrefs.Save(); }
        }

        public static bool HardMode
        {
            get => PlayerPrefs.GetInt(KeyHardMode, 0) == 1;
            set { PlayerPrefs.SetInt(KeyHardMode, value ? 1 : 0); PlayerPrefs.Save(); }
        }

        public static bool SoundEnabled
        {
            get => PlayerPrefs.GetInt(KeySoundEnabled, 1) == 1;
            set { PlayerPrefs.SetInt(KeySoundEnabled, value ? 1 : 0); PlayerPrefs.Save(); }
        }

        public static bool ColorblindMode
        {
            get => PlayerPrefs.GetInt(KeyColorblind, 0) == 1;
            set { PlayerPrefs.SetInt(KeyColorblind, value ? 1 : 0); PlayerPrefs.Save(); }
        }

        public static int HighestLevelUnlocked
        {
            get => Mathf.Max(1, PlayerPrefs.GetInt(KeyHighestLevel, 1));
            set
            {
                if (value > HighestLevelUnlocked)
                {
                    PlayerPrefs.SetInt(KeyHighestLevel, value);
                    PlayerPrefs.Save();
                }
            }
        }

        public static int SelectedLevel
        {
            get => Mathf.Max(1, PlayerPrefs.GetInt(KeySelectedLevel, 1));
            set { PlayerPrefs.SetInt(KeySelectedLevel, Mathf.Max(1, value)); PlayerPrefs.Save(); }
        }

        public static bool IsLevelMode
        {
            get => PlayerPrefs.GetInt(KeyIsLevelMode, 1) == 1;
            set { PlayerPrefs.SetInt(KeyIsLevelMode, value ? 1 : 0); PlayerPrefs.Save(); }
        }

        public static string SavedUpiId
        {
            get => PlayerPrefs.GetString(KeyUpiId, "");
            set { PlayerPrefs.SetString(KeyUpiId, (value ?? "").Trim()); PlayerPrefs.Save(); }
        }

        public static int GetLevelStars(int level) => Mathf.Clamp(PlayerPrefs.GetInt($"ae_lvl_stars_{level}", 0), 0, 3);

        public static void SetLevelStars(int level, int stars)
        {
            if (stars > GetLevelStars(level))
            {
                PlayerPrefs.SetInt($"ae_lvl_stars_{level}", Mathf.Clamp(stars, 0, 3));
                PlayerPrefs.Save();
            }
        }

        public static int GetLevelHighScore(int level) => PlayerPrefs.GetInt($"ae_lvl_score_{level}", 0);

        public static void SetLevelHighScore(int level, int score)
        {
            if (score > GetLevelHighScore(level))
            {
                PlayerPrefs.SetInt($"ae_lvl_score_{level}", score);
                PlayerPrefs.Save();
            }
        }

        public static bool IsPlaneUnlocked(int id)
        {
            if (id == 0) return true;
            var raw = PlayerPrefs.GetString(KeyUnlockedPlanes, "0");
            foreach (var part in raw.Split(','))
            {
                if (int.TryParse(part, out int parsed) && parsed == id) return true;
            }
            return false;
        }

        public static void UnlockPlane(int id)
        {
            if (IsPlaneUnlocked(id)) return;
            var raw = PlayerPrefs.GetString(KeyUnlockedPlanes, "0");
            PlayerPrefs.SetString(KeyUnlockedPlanes, $"{raw},{id}");
            PlayerPrefs.Save();
        }

        public static bool IsThemeUnlocked(int id)
        {
            if (id == 0) return true;
            var raw = PlayerPrefs.GetString(KeyUnlockedThemes, "0");
            foreach (var part in raw.Split(','))
            {
                if (int.TryParse(part, out int parsed) && parsed == id) return true;
            }
            return false;
        }

        public static void UnlockTheme(int id)
        {
            if (IsThemeUnlocked(id)) return;
            var raw = PlayerPrefs.GetString(KeyUnlockedThemes, "0");
            PlayerPrefs.SetString(KeyUnlockedThemes, $"{raw},{id}");
            PlayerPrefs.Save();
        }

        [Serializable]
        private class ChallengeListWrapper { public List<DailyChallenge> Items = new(); }

        public static List<DailyChallenge> GetTodayChallenges()
        {
            var now = DateTime.Now;
            int today = now.Year * 1000 + now.DayOfYear;
            if (PlayerPrefs.GetInt(KeyDailyDay, -1) == today)
            {
                string json = PlayerPrefs.GetString(KeyDailyJson, "");
                if (!string.IsNullOrEmpty(json))
                {
                    var wrapper = JsonUtility.FromJson<ChallengeListWrapper>(json);
                    if (wrapper != null && wrapper.Items != null && wrapper.Items.Count > 0)
                        return wrapper.Items;
                }
            }

            var generated = GenerateDailyChallenges(today);
            PlayerPrefs.SetInt(KeyDailyDay, today);
            SaveChallenges(generated);
            return generated;
        }

        public static void SaveChallenges(List<DailyChallenge> list)
        {
            var wrapper = new ChallengeListWrapper { Items = list };
            PlayerPrefs.SetString(KeyDailyJson, JsonUtility.ToJson(wrapper));
            PlayerPrefs.Save();
        }

        public static void SubmitDailyResult(int stars, int seconds, int missilesDestroyed, int shieldsCollected)
        {
            var list = GetTodayChallenges();
            foreach (var ch in list)
            {
                if (ch.IsCompleted) continue;
                int delta = ch.Type switch
                {
                    ChallengeType.CollectStars => stars,
                    ChallengeType.SurviveSeconds => seconds,
                    ChallengeType.DestroyMissiles => missilesDestroyed,
                    ChallengeType.CollectShields => shieldsCollected,
                    _ => 0
                };
                ch.Progress = Mathf.Min(ch.Target, ch.Progress + delta);
                if (ch.IsCompleted && !ch.Rewarded)
                {
                    ch.Rewarded = true;
                    TotalStars += ch.RewardStars;
                    AddCoins(ch.RewardStars);
                }
            }
            SaveChallenges(list);
        }

        private static List<DailyChallenge> GenerateDailyChallenges(int seed)
        {
            var types = (ChallengeType[])Enum.GetValues(typeof(ChallengeType));
            var result = new List<DailyChallenge>();
            var used = new HashSet<ChallengeType>();
            for (int i = 0; i < 3; i++)
            {
                int hash = Mathf.Abs((seed * 31 + i * 73856093) & 0x7FFFFFFF);
                var t = types[hash % types.Length];
                while (used.Contains(t))
                {
                    t = types[((int)t + 1) % types.Length];
                }
                used.Add(t);
                int target = t switch
                {
                    ChallengeType.CollectStars => 20 + (hash % 4) * 10,
                    ChallengeType.SurviveSeconds => 30 + (hash % 5) * 15,
                    ChallengeType.DestroyMissiles => 10 + (hash % 4) * 5,
                    ChallengeType.CollectShields => 3 + (hash % 3),
                    _ => 10
                };
                result.Add(new DailyChallenge { Type = t, Target = target, Progress = 0, Rewarded = false });
            }
            return result;
        }
    }
}
