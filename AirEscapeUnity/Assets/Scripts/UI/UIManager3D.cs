using System.Collections.Generic;
using AirEscape.Data;
using AirEscape.Engine;
using AirEscape.Level;
using UnityEngine;
using UnityEngine.EventSystems;
using UnityEngine.UI;

namespace AirEscape.UI
{
    /// <summary>
    /// Complete uGUI interface for AirEscape 3D: Menu, HUD, Level Select (500 levels),
    /// Hangar (10 planes), Themes (6), Daily Challenges, Missile Guide, Wallet, Settings, Win & GameOver.
    /// </summary>
    public class UIManager3D : MonoBehaviour
    {
        public static UIManager3D Instance { get; private set; }

        private Canvas _canvas;
        private GameObject _menuPanel;
        private GameObject _hudPanel;
        private GameObject _pausePanel;
        private GameObject _gameOverPanel;
        private GameObject _winPanel;
        private GameObject _subScreenPanel;
        private VirtualJoystickUI _joystick;

        // Menu dynamic labels
        private Text _menuStatsText;
        private Text _menuModeText;
        private Text _menuDiffText;

        // HUD dynamic labels
        private Text _hudScoreText;
        private Text _hudStarsText;
        private Text _hudGoalText;
        private Text _hudPowerUpsText;
        private Text _hudBossText;
        private Text _hudToastText;
        private float _toastTimer;

        // End screens
        private Text _gameOverBodyText;
        private Text _winBodyText;

        private int _levelPageStart = 1;

        private void Awake()
        {
            if (Instance != null && Instance != this) { Destroy(gameObject); return; }
            Instance = this;
            EnsureEventSystem();
            BuildCanvas();
            BuildAllScreens();

            if (GameOrchestrator3D.Instance != null)
            {
                GameOrchestrator3D.Instance.OnStateChanged += HandleStateChanged;
                GameOrchestrator3D.Instance.OnToastMessage += ShowToast;
            }
            ShowMenu();
        }

        private void EnsureEventSystem()
        {
            if (FindFirstObjectByType<EventSystem>() == null)
            {
                var es = new GameObject("EventSystem", typeof(EventSystem), typeof(StandaloneInputModule));
            }
        }

        private void BuildCanvas()
        {
            var go = new GameObject("AirEscapeCanvas", typeof(Canvas), typeof(CanvasScaler), typeof(GraphicRaycaster));
            go.transform.SetParent(transform, false);
            _canvas = go.GetComponent<Canvas>();
            _canvas.renderMode = RenderMode.ScreenSpaceOverlay;
            _canvas.sortingOrder = 10;

            var scaler = go.GetComponent<CanvasScaler>();
            scaler.uiScaleMode = CanvasScaler.ScaleMode.ScaleWithScreenSize;
            scaler.referenceResolution = new Vector2(1080f, 1920f);
            scaler.matchWidthOrHeight = 0.5f;
        }

        private void BuildAllScreens()
        {
            BuildMenuScreen();
            BuildHudScreen();
            BuildPauseScreen();
            BuildGameOverScreen();
            BuildWinScreen();
            _subScreenPanel = UiStyleHelper.CreatePanel(_canvas.transform, "SubScreen", new Color(0.04f, 0.07f, 0.16f, 0.96f));
            _subScreenPanel.SetActive(false);
        }

        private void BuildMenuScreen()
        {
            _menuPanel = UiStyleHelper.CreatePanel(_canvas.transform, "MenuPanel", new Color(0.04f, 0.07f, 0.16f, 0.88f));

            var title = UiStyleHelper.CreateText(_menuPanel.transform, "Title", "AIR ESCAPE 3D", 72, Palette.UiAccentCyan);
            var trt = title.GetComponent<RectTransform>();
            trt.anchorMin = new Vector2(0.05f, 0.80f); trt.anchorMax = new Vector2(0.95f, 0.92f);
            trt.offsetMin = Vector2.zero; trt.offsetMax = Vector2.zero;

            _menuStatsText = UiStyleHelper.CreateText(_menuPanel.transform, "Stats", "", 28, Palette.StarGold);
            var srt = _menuStatsText.GetComponent<RectTransform>();
            srt.anchorMin = new Vector2(0.05f, 0.74f); srt.anchorMax = new Vector2(0.95f, 0.80f);
            srt.offsetMin = Vector2.zero; srt.offsetMax = Vector2.zero;

            // Mode & Difficulty row
            var modeBtn = UiStyleHelper.CreateButton(_menuPanel.transform, "ModeBtn", "MODE: CAMPAIGN", Palette.UiCardAlt, Color.white, 26, () =>
            {
                GameData.IsLevelMode = !GameData.IsLevelMode;
                RefreshMenuLabels();
            });
            var mrt = modeBtn.GetComponent<RectTransform>();
            mrt.anchorMin = new Vector2(0.10f, 0.65f); mrt.anchorMax = new Vector2(0.48f, 0.72f);
            mrt.offsetMin = Vector2.zero; mrt.offsetMax = Vector2.zero;
            _menuModeText = modeBtn.GetComponentInChildren<Text>();

            var diffBtn = UiStyleHelper.CreateButton(_menuPanel.transform, "DiffBtn", "NORMAL", Palette.UiCardAlt, Color.white, 26, () =>
            {
                GameData.HardMode = !GameData.HardMode;
                RefreshMenuLabels();
            });
            var drt = diffBtn.GetComponent<RectTransform>();
            drt.anchorMin = new Vector2(0.52f, 0.65f); drt.anchorMax = new Vector2(0.90f, 0.72f);
            drt.offsetMin = Vector2.zero; drt.offsetMax = Vector2.zero;
            _menuDiffText = diffBtn.GetComponentInChildren<Text>();

            // PLAY button
            var playBtn = UiStyleHelper.CreateButton(_menuPanel.transform, "PlayBtn", "LAUNCH FLIGHT", Palette.UiAccentGreen, Palette.UiBgDark, 38, () =>
            {
                GameOrchestrator3D.Instance.StartGame(GameData.IsLevelMode, GameData.SelectedLevel);
            });
            var prt = playBtn.GetComponent<RectTransform>();
            prt.anchorMin = new Vector2(0.12f, 0.53f); prt.anchorMax = new Vector2(0.88f, 0.62f);
            prt.offsetMin = Vector2.zero; prt.offsetMax = Vector2.zero;

            // Grid of secondary buttons
            AddMenuGridButton("LEVELS (500)", 0.12f, 0.43f, 0.48f, 0.50f, Palette.UiCard, OpenLevelSelect);
            AddMenuGridButton("HANGAR (PLANES)", 0.52f, 0.43f, 0.88f, 0.50f, Palette.UiCard, OpenPlaneSelect);
            AddMenuGridButton("THEMES", 0.12f, 0.34f, 0.48f, 0.41f, Palette.UiCard, OpenThemeSelect);
            AddMenuGridButton("DAILY QUESTS", 0.52f, 0.34f, 0.88f, 0.41f, Palette.UiCard, OpenDailyChallenges);
            AddMenuGridButton("MISSILE GUIDE", 0.12f, 0.25f, 0.48f, 0.32f, Palette.UiCard, OpenMissileGuide);
            AddMenuGridButton("WALLET", 0.52f, 0.25f, 0.88f, 0.32f, Palette.UiCard, OpenWallet);
            AddMenuGridButton("SETTINGS", 0.25f, 0.15f, 0.75f, 0.22f, Palette.UiCardAlt, OpenSettings);
        }

        private void AddMenuGridButton(string label, float x0, float y0, float x1, float y1, Color col, UnityEngine.Events.UnityAction onClick)
        {
            var btn = UiStyleHelper.CreateButton(_menuPanel.transform, label, label, col, Color.white, 24, onClick);
            var rt = btn.GetComponent<RectTransform>();
            rt.anchorMin = new Vector2(x0, y0); rt.anchorMax = new Vector2(x1, y1);
            rt.offsetMin = Vector2.zero; rt.offsetMax = Vector2.zero;
        }

        private void BuildHudScreen()
        {
            _hudPanel = UiStyleHelper.CreatePanel(_canvas.transform, "HudPanel", Color.clear);

            var joyGo = new GameObject("VirtualControls");
            joyGo.transform.SetParent(_hudPanel.transform, false);
            _joystick = joyGo.AddComponent<VirtualJoystickUI>();
            _joystick.Build(_hudPanel.transform);

            _hudScoreText = UiStyleHelper.CreateText(_hudPanel.transform, "HudScore", "0", 48, Color.white, TextAnchor.UpperCenter);
            var srt = _hudScoreText.GetComponent<RectTransform>();
            srt.anchorMin = new Vector2(0.25f, 0.89f); srt.anchorMax = new Vector2(0.75f, 0.96f);
            srt.offsetMin = Vector2.zero; srt.offsetMax = Vector2.zero;

            _hudStarsText = UiStyleHelper.CreateText(_hudPanel.transform, "HudStars", "* 0", 30, Palette.StarGold, TextAnchor.UpperRight);
            var stRt = _hudStarsText.GetComponent<RectTransform>();
            stRt.anchorMin = new Vector2(0.65f, 0.90f); stRt.anchorMax = new Vector2(0.95f, 0.96f);
            stRt.offsetMin = Vector2.zero; stRt.offsetMax = Vector2.zero;

            _hudGoalText = UiStyleHelper.CreateText(_hudPanel.transform, "HudGoal", "", 24, Palette.UiAccentCyan, TextAnchor.UpperCenter);
            var grt = _hudGoalText.GetComponent<RectTransform>();
            grt.anchorMin = new Vector2(0.10f, 0.84f); grt.anchorMax = new Vector2(0.90f, 0.89f);
            grt.offsetMin = Vector2.zero; grt.offsetMax = Vector2.zero;

            _hudPowerUpsText = UiStyleHelper.CreateText(_hudPanel.transform, "HudPowerUps", "", 22, Palette.UiAccentGold, TextAnchor.UpperLeft);
            var prt = _hudPowerUpsText.GetComponent<RectTransform>();
            prt.anchorMin = new Vector2(0.04f, 0.72f); prt.anchorMax = new Vector2(0.55f, 0.84f);
            prt.offsetMin = Vector2.zero; prt.offsetMax = Vector2.zero;

            _hudBossText = UiStyleHelper.CreateText(_hudPanel.transform, "HudBoss", "", 28, Palette.UiAccentRed, TextAnchor.MiddleCenter);
            var brt = _hudBossText.GetComponent<RectTransform>();
            brt.anchorMin = new Vector2(0.15f, 0.78f); brt.anchorMax = new Vector2(0.85f, 0.83f);
            brt.offsetMin = Vector2.zero; brt.offsetMax = Vector2.zero;

            _hudToastText = UiStyleHelper.CreateText(_hudPanel.transform, "HudToast", "", 30, Palette.UiAccentGold, TextAnchor.MiddleCenter);
            var trt = _hudToastText.GetComponent<RectTransform>();
            trt.anchorMin = new Vector2(0.1f, 0.65f); trt.anchorMax = new Vector2(0.9f, 0.72f);
            trt.offsetMin = Vector2.zero; trt.offsetMax = Vector2.zero;

            var pauseBtn = UiStyleHelper.CreateButton(_hudPanel.transform, "PauseBtn", "||", new Color(0f, 0f, 0f, 0.45f), Color.white, 28, () =>
            {
                GameOrchestrator3D.Instance?.TogglePause();
            });
            var pzRt = pauseBtn.GetComponent<RectTransform>();
            pzRt.anchorMin = new Vector2(0.04f, 0.90f); pzRt.anchorMax = new Vector2(0.15f, 0.96f);
            pzRt.offsetMin = Vector2.zero; pzRt.offsetMax = Vector2.zero;
        }

        private void BuildPauseScreen()
        {
            _pausePanel = UiStyleHelper.CreatePanel(_canvas.transform, "PausePanel", new Color(0f, 0f, 0f, 0.78f));
            var t = UiStyleHelper.CreateText(_pausePanel.transform, "Title", "PAUSED", 54, Color.white);
            t.GetComponent<RectTransform>().anchorMin = new Vector2(0.1f, 0.65f);
            t.GetComponent<RectTransform>().anchorMax = new Vector2(0.9f, 0.78f);

            var resume = UiStyleHelper.CreateButton(_pausePanel.transform, "Resume", "RESUME", Palette.UiAccentGreen, Palette.UiBgDark, 32, () => GameOrchestrator3D.Instance.TogglePause());
            var rrt = resume.GetComponent<RectTransform>();
            rrt.anchorMin = new Vector2(0.2f, 0.48f); rrt.anchorMax = new Vector2(0.8f, 0.57f);
            rrt.offsetMin = Vector2.zero; rrt.offsetMax = Vector2.zero;

            var quit = UiStyleHelper.CreateButton(_pausePanel.transform, "Quit", "MAIN MENU", Palette.UiAccentRed, Color.white, 30, () => GameOrchestrator3D.Instance.EnterMenu());
            var qrt = quit.GetComponent<RectTransform>();
            qrt.anchorMin = new Vector2(0.2f, 0.35f); qrt.anchorMax = new Vector2(0.8f, 0.44f);
            qrt.offsetMin = Vector2.zero; qrt.offsetMax = Vector2.zero;
        }

        private void BuildGameOverScreen()
        {
            _gameOverPanel = UiStyleHelper.CreatePanel(_canvas.transform, "GameOverPanel", new Color(0.05f, 0.02f, 0.05f, 0.88f));
            var t = UiStyleHelper.CreateText(_gameOverPanel.transform, "Title", "MISSION FAILED", 56, Palette.UiAccentRed);
            t.GetComponent<RectTransform>().anchorMin = new Vector2(0.1f, 0.72f);
            t.GetComponent<RectTransform>().anchorMax = new Vector2(0.9f, 0.84f);

            _gameOverBodyText = UiStyleHelper.CreateText(_gameOverPanel.transform, "Body", "", 30, Color.white);
            var brt = _gameOverBodyText.GetComponent<RectTransform>();
            brt.anchorMin = new Vector2(0.1f, 0.46f); brt.anchorMax = new Vector2(0.9f, 0.70f);
            brt.offsetMin = Vector2.zero; brt.offsetMax = Vector2.zero;

            var retry = UiStyleHelper.CreateButton(_gameOverPanel.transform, "Retry", "RETRY", Palette.UiAccentGreen, Palette.UiBgDark, 34, () =>
            {
                var g = GameOrchestrator3D.Instance;
                g.StartGame(g.IsLevelMode, GameData.SelectedLevel);
            });
            var rrt = retry.GetComponent<RectTransform>();
            rrt.anchorMin = new Vector2(0.18f, 0.32f); rrt.anchorMax = new Vector2(0.82f, 0.41f);
            rrt.offsetMin = Vector2.zero; rrt.offsetMax = Vector2.zero;

            var menu = UiStyleHelper.CreateButton(_gameOverPanel.transform, "Menu", "MAIN MENU", Palette.UiCardAlt, Color.white, 30, () => GameOrchestrator3D.Instance.EnterMenu());
            var mrt = menu.GetComponent<RectTransform>();
            mrt.anchorMin = new Vector2(0.18f, 0.20f); mrt.anchorMax = new Vector2(0.82f, 0.29f);
            mrt.offsetMin = Vector2.zero; mrt.offsetMax = Vector2.zero;
        }

        private void BuildWinScreen()
        {
            _winPanel = UiStyleHelper.CreatePanel(_canvas.transform, "WinPanel", new Color(0.02f, 0.08f, 0.14f, 0.90f));
            var t = UiStyleHelper.CreateText(_winPanel.transform, "Title", "MISSION COMPLETE!", 54, Palette.UiAccentGreen);
            t.GetComponent<RectTransform>().anchorMin = new Vector2(0.08f, 0.72f);
            t.GetComponent<RectTransform>().anchorMax = new Vector2(0.92f, 0.84f);

            _winBodyText = UiStyleHelper.CreateText(_winPanel.transform, "Body", "", 30, Color.white);
            var brt = _winBodyText.GetComponent<RectTransform>();
            brt.anchorMin = new Vector2(0.1f, 0.46f); brt.anchorMax = new Vector2(0.9f, 0.70f);
            brt.offsetMin = Vector2.zero; brt.offsetMax = Vector2.zero;

            var next = UiStyleHelper.CreateButton(_winPanel.transform, "Next", "NEXT LEVEL", Palette.UiAccentGreen, Palette.UiBgDark, 34, () =>
            {
                GameData.SelectedLevel = Mathf.Min(LevelManager.TotalLevels, GameData.SelectedLevel + 1);
                GameOrchestrator3D.Instance.StartGame(true, GameData.SelectedLevel);
            });
            var nrt = next.GetComponent<RectTransform>();
            nrt.anchorMin = new Vector2(0.18f, 0.32f); nrt.anchorMax = new Vector2(0.82f, 0.41f);
            nrt.offsetMin = Vector2.zero; nrt.offsetMax = Vector2.zero;

            var menu = UiStyleHelper.CreateButton(_winPanel.transform, "Menu", "MAIN MENU", Palette.UiCardAlt, Color.white, 30, () => GameOrchestrator3D.Instance.EnterMenu());
            var mrt = menu.GetComponent<RectTransform>();
            mrt.anchorMin = new Vector2(0.18f, 0.20f); mrt.anchorMax = new Vector2(0.82f, 0.29f);
            mrt.offsetMin = Vector2.zero; mrt.offsetMax = Vector2.zero;
        }

        private void HandleStateChanged(RunState state)
        {
            _subScreenPanel.SetActive(false);
            _menuPanel.SetActive(state == RunState.Menu);
            _hudPanel.SetActive(state == RunState.Running || state == RunState.Paused);
            _pausePanel.SetActive(state == RunState.Paused);
            _gameOverPanel.SetActive(state == RunState.Lost);
            _winPanel.SetActive(state == RunState.Won);

            if (state == RunState.Menu) RefreshMenuLabels();
            if (state == RunState.Running) _joystick?.RefreshControlMode();

            var g = GameOrchestrator3D.Instance;
            if (state == RunState.Lost && g != null)
            {
                _gameOverBodyText.text = $"SCORE: {g.Score}\nBEST: {GameData.HighScore}\nSTARS: {g.StarsCollected}\nTIME: {g.SurvivalTime:F1}s";
            }
            if (state == RunState.Won && g != null && g.ActiveLevel != null)
            {
                int starsEarned = GameData.GetLevelStars(g.ActiveLevel.LevelNumber);
                _winBodyText.text = $"{g.ActiveLevel.Title}\nSTARS EARNED: {starsEarned} / 3\nSCORE: {g.Score}\nREWARD: +{g.ActiveLevel.RewardCoins + g.StarsCollected} COINS";
            }
        }

        private void ShowMenu() => HandleStateChanged(RunState.Menu);

        private void RefreshMenuLabels()
        {
            if (_menuStatsText != null)
                _menuStatsText.text = $"COINS: {GameData.TotalCoins}   |   BEST: {GameData.HighScore}   |   LVL {GameData.SelectedLevel}";
            if (_menuModeText != null)
                _menuModeText.text = GameData.IsLevelMode ? $"CAMPAIGN (LVL {GameData.SelectedLevel})" : "ENDLESS MODE";
            if (_menuDiffText != null)
                _menuDiffText.text = GameData.HardMode ? "HARD MODE" : "NORMAL MODE";
        }

        private void ShowToast(string msg)
        {
            if (_hudToastText == null) return;
            _hudToastText.text = msg;
            _toastTimer = 2.0f;
        }

        private void Update()
        {
            var g = GameOrchestrator3D.Instance;
            if (g == null || g.State != RunState.Running || g.Player == null) return;

            _hudScoreText.text = g.Score.ToString();
            _hudStarsText.text = $"* {g.StarsCollected}";

            if (g.ActiveLevel != null)
                _hudGoalText.text = $"{g.ActiveLevel.Title}  ({Mathf.RoundToInt(g.LevelProgress * 100f)}%)";
            else
                _hudGoalText.text = $"SURVIVAL  {g.SurvivalTime:F0}s";

            // Power-up bars summary
            var p = g.Player;
            List<string> active = new();
            if (p.ShieldActive) active.Add("SHIELD: ON");
            if (p.SpeedBoostActive) active.Add($"BOOST: {p.SpeedBoostTimer:F1}s");
            if (p.SlowMotionActive) active.Add($"SLOW-MO: {p.SlowMotionTimer:F1}s");
            if (p.MissileJammerActive) active.Add($"JAMMER: {p.MissileJammerTimer:F1}s");
            if (p.DoubleScoreActive) active.Add($"2X SCORE: {p.DoubleScoreTimer:F1}s");
            if (p.BulletShootActive) active.Add($"CANNONS: {p.BulletShootTimer:F1}s");
            _hudPowerUpsText.text = string.Join("\n", active);

            var boss = g.ActiveBoss;
            _hudBossText.text = boss != null ? $"TITAN BOSS HP: {boss.Hp} / {boss.MaxHp}" : "";

            if (_toastTimer > 0f)
            {
                _toastTimer -= Time.deltaTime;
                if (_toastTimer <= 0f) _hudToastText.text = "";
            }
        }

        // ── Sub-Screens (Levels, Planes, Themes, Quests, Guide, Wallet, Settings) ──

        private Transform ClearAndOpenSubScreen(string titleText)
        {
            for (int i = _subScreenPanel.transform.childCount - 1; i >= 0; i--)
                Destroy(_subScreenPanel.transform.GetChild(i).gameObject);

            _subScreenPanel.SetActive(true);
            var title = UiStyleHelper.CreateText(_subScreenPanel.transform, "SubTitle", titleText, 40, Palette.UiAccentCyan);
            var trt = title.GetComponent<RectTransform>();
            trt.anchorMin = new Vector2(0.18f, 0.90f); trt.anchorMax = new Vector2(0.95f, 0.97f);
            trt.offsetMin = Vector2.zero; trt.offsetMax = Vector2.zero;

            var back = UiStyleHelper.CreateButton(_subScreenPanel.transform, "BackBtn", "< BACK", Palette.UiCardAlt, Color.white, 24, () =>
            {
                _subScreenPanel.SetActive(false);
                RefreshMenuLabels();
            });
            var brt = back.GetComponent<RectTransform>();
            brt.anchorMin = new Vector2(0.03f, 0.905f); brt.anchorMax = new Vector2(0.20f, 0.965f);
            brt.offsetMin = Vector2.zero; brt.offsetMax = Vector2.zero;

            return _subScreenPanel.transform;
        }

        private void OpenLevelSelect()
        {
            var root = ClearAndOpenSubScreen($"CAMPAIGN ({_levelPageStart}-{Mathf.Min(500, _levelPageStart + 19)})");
            int cols = 4;
            for (int i = 0; i < 20; i++)
            {
                int lvl = _levelPageStart + i;
                if (lvl > LevelManager.TotalLevels) break;
                int row = i / cols;
                int col = i % cols;
                bool unlocked = lvl <= GameData.HighestLevelUnlocked;
                int stars = GameData.GetLevelStars(lvl);
                string label = unlocked ? $"L{lvl}\n{new string('*', stars)}" : $"L{lvl}\nLOCK";
                Color c = !unlocked ? Palette.Hex(0x263238) : (lvl == GameData.SelectedLevel ? Palette.UiAccentGreen : Palette.UiCard);

                var btn = UiStyleHelper.CreateButton(root, $"Lvl_{lvl}", label, c, unlocked ? Color.white : Palette.UiTextMuted, 22, () =>
                {
                    if (!unlocked) return;
                    GameData.SelectedLevel = lvl;
                    GameData.IsLevelMode = true;
                    _subScreenPanel.SetActive(false);
                    GameOrchestrator3D.Instance.StartGame(true, lvl);
                });
                var rt = btn.GetComponent<RectTransform>();
                float x0 = 0.05f + col * 0.23f;
                float y1 = 0.86f - row * 0.13f;
                rt.anchorMin = new Vector2(x0, y1 - 0.11f); rt.anchorMax = new Vector2(x0 + 0.21f, y1);
                rt.offsetMin = Vector2.zero; rt.offsetMax = Vector2.zero;
            }

            var prev = UiStyleHelper.CreateButton(root, "Prev", "< PREV 20", Palette.UiCardAlt, Color.white, 24, () =>
            {
                _levelPageStart = Mathf.Max(1, _levelPageStart - 20);
                OpenLevelSelect();
            });
            var prt = prev.GetComponent<RectTransform>();
            prt.anchorMin = new Vector2(0.08f, 0.06f); prt.anchorMax = new Vector2(0.45f, 0.14f);
            prt.offsetMin = Vector2.zero; prt.offsetMax = Vector2.zero;

            var next = UiStyleHelper.CreateButton(root, "Next", "NEXT 20 >", Palette.UiCardAlt, Color.white, 24, () =>
            {
                _levelPageStart = Mathf.Min(481, _levelPageStart + 20);
                OpenLevelSelect();
            });
            var nrt = next.GetComponent<RectTransform>();
            nrt.anchorMin = new Vector2(0.55f, 0.06f); nrt.anchorMax = new Vector2(0.92f, 0.14f);
            nrt.offsetMin = Vector2.zero; nrt.offsetMax = Vector2.zero;
        }

        private void OpenPlaneSelect()
        {
            var root = ClearAndOpenSubScreen($"HANGAR (COINS: {GameData.TotalCoins})");
            for (int i = 0; i < PlaneConfig.Planes.Count; i++)
            {
                var p = PlaneConfig.Planes[i];
                bool unlocked = GameData.IsPlaneUnlocked(p.Id);
                bool selected = GameData.SelectedPlane == p.Id;
                string status = selected ? "EQUIPPED" : (unlocked ? "SELECT" : $"BUY {p.UnlockCost}");
                string label = $"{p.Name} ({p.SpeedModifier:F2}x) - {p.AbilityDescription} [{status}]";
                Color bg = selected ? Palette.UiAccentGreen : (unlocked ? Palette.UiCard : Palette.UiCardAlt);

                var btn = UiStyleHelper.CreateButton(root, $"Plane_{p.Id}", label, bg, selected ? Palette.UiBgDark : Color.white, 20, () =>
                {
                    if (unlocked) GameData.SelectedPlane = p.Id;
                    else if (GameData.DeductCoins(p.UnlockCost))
                    {
                        GameData.UnlockPlane(p.Id);
                        GameData.SelectedPlane = p.Id;
                    }
                    OpenPlaneSelect();
                });
                var rt = btn.GetComponent<RectTransform>();
                float y1 = 0.87f - i * 0.078f;
                rt.anchorMin = new Vector2(0.05f, y1 - 0.068f); rt.anchorMax = new Vector2(0.95f, y1);
                rt.offsetMin = Vector2.zero; rt.offsetMax = Vector2.zero;
            }
        }

        private void OpenThemeSelect()
        {
            var root = ClearAndOpenSubScreen($"SKY THEMES (COINS: {GameData.TotalCoins})");
            for (int i = 0; i < ThemeConfig.Themes.Count; i++)
            {
                var t = ThemeConfig.Themes[i];
                bool unlocked = GameData.IsThemeUnlocked(t.Id);
                bool selected = GameData.SelectedTheme == t.Id;
                string status = selected ? "ACTIVE" : (unlocked ? "SELECT" : $"BUY {t.UnlockCost}");
                var btn = UiStyleHelper.CreateButton(root, $"Theme_{t.Id}", $"{t.Name}  [{status}]",
                    selected ? Palette.UiAccentGreen : t.SkyColor, Color.white, 26, () =>
                {
                    if (unlocked) GameData.SelectedTheme = t.Id;
                    else if (GameData.DeductCoins(t.UnlockCost))
                    {
                        GameData.UnlockTheme(t.Id);
                        GameData.SelectedTheme = t.Id;
                    }
                    OpenThemeSelect();
                });
                var rt = btn.GetComponent<RectTransform>();
                float y1 = 0.82f - i * 0.11f;
                rt.anchorMin = new Vector2(0.10f, y1 - 0.09f); rt.anchorMax = new Vector2(0.90f, y1);
                rt.offsetMin = Vector2.zero; rt.offsetMax = Vector2.zero;
            }
        }

        private void OpenDailyChallenges()
        {
            var root = ClearAndOpenSubScreen("DAILY CHALLENGES");
            var list = GameData.GetTodayChallenges();
            for (int i = 0; i < list.Count; i++)
            {
                var ch = list[i];
                string txt = $"{ch.Description}\nProgress: {ch.Progress}/{ch.Target}  |  Reward: +{ch.RewardStars} Coins {(ch.IsCompleted ? "[DONE]" : "")}";
                var card = UiStyleHelper.CreatePanel(root, $"Quest_{i}", ch.IsCompleted ? Palette.Hex(0x1B5E20) : Palette.UiCard, false);
                var rt = card.GetComponent<RectTransform>();
                float y1 = 0.80f - i * 0.18f;
                rt.anchorMin = new Vector2(0.08f, y1 - 0.15f); rt.anchorMax = new Vector2(0.92f, y1);
                rt.offsetMin = Vector2.zero; rt.offsetMax = Vector2.zero;

                var label = UiStyleHelper.CreateText(card.transform, "Txt", txt, 24, Color.white);
                UiStyleHelper.Stretch(label.GetComponent<RectTransform>(), 12f, 8f);
            }
        }

        private void OpenMissileGuide()
        {
            var root = ClearAndOpenSubScreen("MISSILE & THREAT GUIDE");
            string guide =
                "• HOMING (Red): Tracks your jet and accelerates.\n\n" +
                "• STRAIGHT (Orange): High-speed unguided rocket.\n\n" +
                "• BOUNCING (Cyan): Ricochets off arena edges.\n\n" +
                "• CLUSTER (Purple): Splits into 3 mini-missiles!\n\n" +
                "• STEALTH (Gray): Periodically cloaks invisible.\n\n" +
                "• TITAN BOSS (Crimson): 5 HP armored interceptor. Shoot it down to unlock Carrier Extraction!";
            var txt = UiStyleHelper.CreateText(root, "GuideTxt", guide, 26, Color.white, TextAnchor.UpperLeft, FontStyle.Normal);
            var rt = txt.GetComponent<RectTransform>();
            rt.anchorMin = new Vector2(0.08f, 0.15f); rt.anchorMax = new Vector2(0.92f, 0.85f);
            rt.offsetMin = Vector2.zero; rt.offsetMax = Vector2.zero;
        }

        private void OpenWallet()
        {
            var root = ClearAndOpenSubScreen("EARNING WALLET");
            float rupees = (float)GameData.TotalCoins / Constants.CoinsPerRupee;
            string info = $"PLAYER ID: {GameData.PlayerId}\n\nTOTAL COINS: {GameData.TotalCoins}\nCASH VALUE: Rs. {rupees:F2}\n\nMIN WITHDRAWAL: {Constants.MinWithdrawCoins} Coins (Rs. {Constants.MinWithdrawRupees})\n1 Star Collected = 1 Coin";
            var txt = UiStyleHelper.CreateText(root, "WalletInfo", info, 26, Palette.StarGold, TextAnchor.UpperCenter);
            var rt = txt.GetComponent<RectTransform>();
            rt.anchorMin = new Vector2(0.08f, 0.50f); rt.anchorMax = new Vector2(0.92f, 0.84f);
            rt.offsetMin = Vector2.zero; rt.offsetMax = Vector2.zero;

            var bonusBtn = UiStyleHelper.CreateButton(root, "ClaimBonus", $"+{Constants.RewardAdCoins} DAILY BONUS COINS", Palette.UiAccentGreen, Palette.UiBgDark, 26, () =>
            {
                GameData.AddCoins(Constants.RewardAdCoins);
                OpenWallet();
            });
            var brt = bonusBtn.GetComponent<RectTransform>();
            brt.anchorMin = new Vector2(0.15f, 0.34f); brt.anchorMax = new Vector2(0.85f, 0.44f);
            brt.offsetMin = Vector2.zero; brt.offsetMax = Vector2.zero;
        }

        private void OpenSettings()
        {
            var root = ClearAndOpenSubScreen("SETTINGS");
            string ctrlName = GameData.ControlType switch { 0 => "JOYSTICK", 1 => "TOUCH DRAG", _ => "L/R BUTTONS" };

            var cBtn = UiStyleHelper.CreateButton(root, "Ctrl", $"CONTROLS: {ctrlName}", Palette.UiCard, Color.white, 26, () =>
            {
                GameData.ControlType = (GameData.ControlType + 1) % 3;
                OpenSettings();
            });
            var crt = cBtn.GetComponent<RectTransform>();
            crt.anchorMin = new Vector2(0.12f, 0.72f); crt.anchorMax = new Vector2(0.88f, 0.81f);
            crt.offsetMin = Vector2.zero; crt.offsetMax = Vector2.zero;

            var sBtn = UiStyleHelper.CreateButton(root, "Sound", $"SOUND: {(GameData.SoundEnabled ? "ON" : "OFF")}", Palette.UiCard, Color.white, 26, () =>
            {
                GameData.SoundEnabled = !GameData.SoundEnabled;
                OpenSettings();
            });
            var srt = sBtn.GetComponent<RectTransform>();
            srt.anchorMin = new Vector2(0.12f, 0.59f); srt.anchorMax = new Vector2(0.88f, 0.68f);
            srt.offsetMin = Vector2.zero; srt.offsetMax = Vector2.zero;

            var hBtn = UiStyleHelper.CreateButton(root, "Hard", $"DIFFICULTY: {(GameData.HardMode ? "HARD" : "NORMAL")}", Palette.UiCard, Color.white, 26, () =>
            {
                GameData.HardMode = !GameData.HardMode;
                OpenSettings();
            });
            var hrt = hBtn.GetComponent<RectTransform>();
            hrt.anchorMin = new Vector2(0.12f, 0.46f); hrt.anchorMax = new Vector2(0.88f, 0.55f);
            hrt.offsetMin = Vector2.zero; hrt.offsetMax = Vector2.zero;

            var cbBtn = UiStyleHelper.CreateButton(root, "CB", $"COLORBLIND MODE: {(GameData.ColorblindMode ? "ON" : "OFF")}", Palette.UiCard, Color.white, 26, () =>
            {
                GameData.ColorblindMode = !GameData.ColorblindMode;
                OpenSettings();
            });
            var cbrt = cbBtn.GetComponent<RectTransform>();
            cbrt.anchorMin = new Vector2(0.12f, 0.33f); cbrt.anchorMax = new Vector2(0.88f, 0.42f);
            cbrt.offsetMin = Vector2.zero; cbrt.offsetMax = Vector2.zero;
        }
    }
}
