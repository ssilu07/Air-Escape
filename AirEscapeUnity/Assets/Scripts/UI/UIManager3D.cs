using System.Collections;
using System.Collections.Generic;
using AirEscape.Data;
using AirEscape.Engine;
using AirEscape.Entities;
using AirEscape.Level;
using UnityEngine;
using UnityEngine.EventSystems;
using UnityEngine.UI;

namespace AirEscape.UI
{
    /// <summary>
    /// Vibrant glossy 3D Mobile Arcade UI for AirEscape 3D (inspired by Brawl Stars & Sky Force).
    /// Responsive for 9:16 mobile & WebGL, with safe-area insets, spring-juiced 3D buttons,
    /// event-driven HUD pills, wave banners, floating combat popups, and animated result modals.
    /// </summary>
    public class UIManager3D : MonoBehaviour
    {
        public static UIManager3D Instance { get; private set; }

        private Canvas _canvas;
        private RectTransform _safeRoot;

        // Screen Roots
        private GameObject _menuPanel;
        private GameObject _hudPanel;
        private GameObject _pausePanel;
        private GameObject _gameOverPanel;
        private GameObject _winPanel;
        private GameObject _subScreenPanel;
        private VirtualJoystickUI _joystick;

        // Menu Dynamic Controls
        private Text _menuCoinsText;
        private Text _menuStarsText;
        private Text _menuBestBadgeText;
        private Button _menuModeBtn;
        private Text _menuModeText;
        private Button _menuNormalBtn;
        private Button _menuHardBtn;
        private Button _menuPlayBtn;
        private Text _menuPlaySubText;

        // HUD Dynamic Controls
        private Text _hudScoreText;
        private PopAnimator _hudScorePop;
        private GameObject _hudComboChip;
        private Text _hudComboText;
        private Text _hudCoinsText;
        private PopAnimator _hudCoinsPop;
        private Image _hudProgressFill;
        private Text _hudProgressLabel;
        private GameObject _hudPowerUpRoot;
        private Text _hudPowerUpsText;
        private GameObject _hudBossRoot;
        private Image _hudBossFill;
        private Text _hudBossText;
        private Button _hudRollBtn;
        private Text _hudRollText;
        private int _hangarIndex;

        // Wave Banner & Toast
        private GameObject _waveBannerRoot;
        private CanvasGroup _waveBannerCg;
        private RectTransform _waveBannerRt;
        private Text _waveBannerTitle;
        private Text _waveBannerSub;
        private Coroutine _waveBannerCo;

        private Text _hudToastText;
        private float _toastTimer;

        // Floating Combat Popups
        private RectTransform _popupLayer;
        private class FloatingPopup
        {
            public GameObject Go;
            public RectTransform Rt;
            public Text Label;
            public float Age;
            public float Duration;
            public Vector2 StartPos;
            public Color BaseColor;
        }
        private readonly List<FloatingPopup> _popups = new();

        // Off-Screen Missile Warning Indicators (pulsing edge badges pointing to incoming threats)
        private RectTransform _warningLayer;
        private class ThreatIndicator
        {
            public GameObject Go;
            public RectTransform Rt;
            public Image Bg;
            public Text Glyph;
        }
        private readonly List<ThreatIndicator> _threatIndicators = new();
        private const int MaxThreatIndicators = 8;

        // Game Over Modal Controls
        private PopAnimator _gameOverCardPop;
        private Text _gameOverScoreText;
        private GameObject _gameOverNewBestBadge;
        private Text _gameOverBestText;
        private Text _gameOverCoinsText;
        private Text _gameOverMetaText;
        private Button _gameOverRetryBtn;

        // Level Complete Modal Controls
        private PopAnimator _winCardPop;
        private Text _winSubtitleText;
        private Text _winStarsRowText;
        private Text _winScoreText;
        private GameObject _winNewBestBadge;
        private Text _winCoinsText;
        private Button _winNextBtn;

        private Coroutine _scoreCountCo;
        private int _levelPageStart = 1;
        private int _lastHudStars = -1;

        // Arcade Color Tokens (Vibrant Brawl Stars / Ball Blast Mania style)
        private static readonly Color ArcadeGreen = Palette.Hex(0x1EE868);
        private static readonly Color ArcadeCyan = Palette.Hex(0x00C4FF);
        private static readonly Color ArcadeBlue = Palette.Hex(0x287BFF);
        private static readonly Color ArcadeGold = Palette.Hex(0xFFBE00);
        private static readonly Color ArcadeOrange = Palette.Hex(0xFF7A00);
        private static readonly Color ArcadeRed = Palette.Hex(0xFF3355);
        private static readonly Color ArcadePurple = Palette.Hex(0x8C3BFF);
        private static readonly Color ArcadeSlate = Palette.Hex(0x2A3F66);
        private static readonly Color CardDark = new(0.07f, 0.13f, 0.26f, 0.95f);
        private static readonly Color CardRim = new(0.24f, 0.68f, 0.98f, 0.95f);
        private static readonly Color PillGlass = new(0.05f, 0.10f, 0.22f, 0.78f);
        private static readonly Color PillRim = new(0.32f, 0.82f, 1.0f, 0.78f);

        private void Awake()
        {
            if (Instance != null && Instance != this) { Destroy(gameObject); return; }
            Instance = this;
            EnsureEventSystem();
            BuildCanvas();
            BuildAllScreens();

            var g = GameOrchestrator3D.Instance;
            if (g != null)
            {
                g.OnStateChanged += HandleStateChanged;
                g.OnToastMessage += ShowToast;
                g.OnWaveChanged += ShowWaveBanner;
                g.OnFloatingPopup += SpawnFloatingPopup;
                g.OnScorePopped += HandleScorePopped;
            }
            ShowMenu();
        }

        private void OnDestroy()
        {
            var g = GameOrchestrator3D.Instance;
            if (g != null)
            {
                g.OnStateChanged -= HandleStateChanged;
                g.OnToastMessage -= ShowToast;
                g.OnWaveChanged -= ShowWaveBanner;
                g.OnFloatingPopup -= SpawnFloatingPopup;
                g.OnScorePopped -= HandleScorePopped;
            }
        }

        private void EnsureEventSystem()
        {
            if (FindFirstObjectByType<EventSystem>() == null)
            {
                new GameObject("EventSystem", typeof(EventSystem), typeof(StandaloneInputModule));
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

            var safeGo = new GameObject("SafeAreaRoot", typeof(RectTransform), typeof(SafeAreaFitter));
            safeGo.transform.SetParent(_canvas.transform, false);
            _safeRoot = safeGo.GetComponent<RectTransform>();
            UiStyleHelper.Stretch(_safeRoot);
        }

        private void BuildAllScreens()
        {
            BuildMenuScreen();
            BuildHudScreen();
            BuildPauseScreen();
            BuildGameOverScreen();
            BuildWinScreen();

            _subScreenPanel = UiStyleHelper.CreatePanel(_canvas.transform, "SubScreen", new Color(0.03f, 0.06f, 0.14f, 0.86f));
            _subScreenPanel.SetActive(false);
        }

        // ══════════════════════════════════════════════════════════════════════
        // 1. MAIN MENU (Brawl Stars / Sky Force Inspired, Live 3D Sky Behind)
        // ══════════════════════════════════════════════════════════════════════

        private void BuildMenuScreen()
        {
            // Keep screen transparent so live 3D sky, canyon & showcase jet shine behind the arcade chrome!
            _menuPanel = UiStyleHelper.CreatePanel(_safeRoot, "MenuPanel", Color.clear);
            _menuPanel.GetComponent<Image>().raycastTarget = false;

            // ── TOP BAR: Glowing Coin Pill + Star Pill + Quests + Round Settings Button ──
            var topBar = UiStyleHelper.CreateRect(_menuPanel.transform, "TopBar",
                new Vector2(0.03f, 0.905f), new Vector2(0.97f, 0.975f), Vector2.zero, Vector2.zero);

            // Coin Pill (tapping opens Wallet)
            var coinPillGo = UiStyleHelper.CreatePill(topBar, "CoinPill", PillGlass, ArcadeGold);
            var coinBtn = coinPillGo.AddComponent<Button>();
            coinPillGo.AddComponent<ArcadeButtonJuice>();
            coinBtn.onClick.AddListener(() => { SoundManager3D.Instance?.PlayClick(); OpenWallet(); });
            var cprt = coinPillGo.GetComponent<RectTransform>();
            cprt.anchorMin = new Vector2(0f, 0.08f); cprt.anchorMax = new Vector2(0.35f, 0.92f);
            cprt.offsetMin = Vector2.zero; cprt.offsetMax = Vector2.zero;

            var coinBadge = new GameObject("CoinDot", typeof(RectTransform), typeof(Image));
            coinBadge.transform.SetParent(coinPillGo.transform, false);
            coinBadge.GetComponent<Image>().sprite = UiStyleHelper.GetCircleSprite(ArcadeGold, true);
            coinBadge.GetComponent<Image>().raycastTarget = false;
            var cbrt = coinBadge.GetComponent<RectTransform>();
            cbrt.anchorMin = new Vector2(0.05f, 0.16f); cbrt.anchorMax = new Vector2(0.28f, 0.84f);
            cbrt.offsetMin = Vector2.zero; cbrt.offsetMax = Vector2.zero;
            var coinSym = UiStyleHelper.CreateText(coinBadge.transform, "Sym", "$", 26, Palette.UiBgDark, TextAnchor.MiddleCenter, FontStyle.Bold, false);
            UiStyleHelper.Stretch(coinSym.GetComponent<RectTransform>(), 0f, 2f);

            _menuCoinsText = UiStyleHelper.CreateText(coinPillGo.transform, "CoinVal", "0", 30, Color.white, TextAnchor.MiddleLeft);
            var cvrt = _menuCoinsText.GetComponent<RectTransform>();
            cvrt.anchorMin = new Vector2(0.32f, 0f); cvrt.anchorMax = new Vector2(0.95f, 1f);
            cvrt.offsetMin = Vector2.zero; cvrt.offsetMax = Vector2.zero;

            // Star Pill
            var starPillGo = UiStyleHelper.CreatePill(topBar, "StarPill", PillGlass, ArcadeCyan);
            var sprt = starPillGo.GetComponent<RectTransform>();
            sprt.anchorMin = new Vector2(0.37f, 0.08f); sprt.anchorMax = new Vector2(0.67f, 0.92f);
            sprt.offsetMin = Vector2.zero; sprt.offsetMax = Vector2.zero;

            var starBadge = new GameObject("StarDot", typeof(RectTransform), typeof(Image));
            starBadge.transform.SetParent(starPillGo.transform, false);
            starBadge.GetComponent<Image>().sprite = UiStyleHelper.GetCircleSprite(ArcadeCyan, true);
            starBadge.GetComponent<Image>().raycastTarget = false;
            var sbrt = starBadge.GetComponent<RectTransform>();
            sbrt.anchorMin = new Vector2(0.06f, 0.16f); sbrt.anchorMax = new Vector2(0.32f, 0.84f);
            sbrt.offsetMin = Vector2.zero; sbrt.offsetMax = Vector2.zero;
            var starSym = UiStyleHelper.CreateText(starBadge.transform, "Sym", "*", 30, Palette.UiBgDark, TextAnchor.MiddleCenter, FontStyle.Bold, false);
            UiStyleHelper.Stretch(starSym.GetComponent<RectTransform>(), 0f, 0f);

            _menuStarsText = UiStyleHelper.CreateText(starPillGo.transform, "StarVal", "0", 30, Color.white, TextAnchor.MiddleLeft);
            var svrt = _menuStarsText.GetComponent<RectTransform>();
            svrt.anchorMin = new Vector2(0.37f, 0f); svrt.anchorMax = new Vector2(0.95f, 1f);
            svrt.offsetMin = Vector2.zero; svrt.offsetMax = Vector2.zero;

            // Daily Quests Round Button
            var questBtn = UiStyleHelper.CreateRoundButton(topBar, "QuestsBtn", "!", ArcadePurple, Color.white, 36, OpenDailyChallenges);
            var qrt = questBtn.GetComponent<RectTransform>();
            qrt.anchorMin = new Vector2(0.71f, 0.02f); qrt.anchorMax = new Vector2(0.84f, 0.98f);
            qrt.offsetMin = Vector2.zero; qrt.offsetMax = Vector2.zero;

            // Round Settings Button
            var setBtn = UiStyleHelper.CreateRoundButton(topBar, "SettingsBtn", "SET", ArcadeSlate, Color.white, 22, OpenSettings);
            var setRt = setBtn.GetComponent<RectTransform>();
            setRt.anchorMin = new Vector2(0.86f, 0.02f); setRt.anchorMax = new Vector2(0.99f, 0.98f);
            setRt.offsetMin = Vector2.zero; setRt.offsetMax = Vector2.zero;

            // ── UPPER-CENTER: Bold 3D "AIR ESCAPE" Title + Best Pill (leaves center sky completely open for 3D Jet!) ──
            var heroBlock = UiStyleHelper.CreateRect(_menuPanel.transform, "HeroBlock",
                new Vector2(0.06f, 0.725f), new Vector2(0.94f, 0.895f), Vector2.zero, Vector2.zero);

            // Extruded 3D shadow layer behind title
            var titleShadow = UiStyleHelper.CreateText(heroBlock, "Title3DShadow", "AIR ESCAPE", 94, new Color(0.04f, 0.14f, 0.34f, 0.95f), TextAnchor.MiddleCenter, FontStyle.Normal, true, 4.5f);
            var tsrt = titleShadow.GetComponent<RectTransform>();
            tsrt.anchorMin = new Vector2(0f, 0.36f); tsrt.anchorMax = new Vector2(1f, 0.98f);
            tsrt.offsetMin = new Vector2(0f, -10f); tsrt.offsetMax = new Vector2(0f, -10f);

            // Front bright arcade title
            var titleMain = UiStyleHelper.CreateText(heroBlock, "TitleMain", "AIR ESCAPE", 94, Color.white, TextAnchor.MiddleCenter, FontStyle.Normal, true, 3.8f);
            var tmrt = titleMain.GetComponent<RectTransform>();
            tmrt.anchorMin = new Vector2(0f, 0.36f); tmrt.anchorMax = new Vector2(1f, 0.98f);
            tmrt.offsetMin = Vector2.zero; tmrt.offsetMax = Vector2.zero;

            // Golden ribbon badge below title
            var subPill = UiStyleHelper.CreatePill(heroBlock, "SubRibbon", new Color(0.05f, 0.12f, 0.26f, 0.86f), ArcadeGold);
            var subRt = subPill.GetComponent<RectTransform>();
            subRt.anchorMin = new Vector2(0.16f, 0.04f); subRt.anchorMax = new Vector2(0.84f, 0.31f);
            subRt.offsetMin = Vector2.zero; subRt.offsetMax = Vector2.zero;
            _menuBestBadgeText = UiStyleHelper.CreateText(subPill.transform, "BestTxt", "BEST SCORE: 0  •  LVL 1", 25, ArcadeGold);
            UiStyleHelper.Stretch(_menuBestBadgeText.GetComponent<RectTransform>());

            // ── LOWER-MIDDLE (Below Floating Hero Jet): Mode + Normal/Hard Pill Switch ──
            var toggleRow = UiStyleHelper.CreateRect(_menuPanel.transform, "ToggleRow",
                new Vector2(0.04f, 0.335f), new Vector2(0.96f, 0.415f), Vector2.zero, Vector2.zero);

            _menuModeBtn = UiStyleHelper.CreateButton(toggleRow, "ModeToggle", "CAMPAIGN • L1", ArcadeBlue, Color.white, 22, () =>
            {
                GameData.IsLevelMode = !GameData.IsLevelMode;
                RefreshMenuLabels();
            }, 0.17f, 56f);
            var mrt = _menuModeBtn.GetComponent<RectTransform>();
            mrt.anchorMin = new Vector2(0f, 0.04f); mrt.anchorMax = new Vector2(0.42f, 0.96f);
            mrt.offsetMin = Vector2.zero; mrt.offsetMax = Vector2.zero;
            _menuModeText = _menuModeBtn.GetComponentInChildren<Text>();

            _menuNormalBtn = UiStyleHelper.CreateButton(toggleRow, "NormalPill", "NORMAL", ArcadeCyan, Color.white, 24, () =>
            {
                GameData.HardMode = false;
                RefreshMenuLabels();
            }, 0.17f, 56f);
            var nrt = _menuNormalBtn.GetComponent<RectTransform>();
            nrt.anchorMin = new Vector2(0.45f, 0.04f); nrt.anchorMax = new Vector2(0.71f, 0.96f);
            nrt.offsetMin = Vector2.zero; nrt.offsetMax = Vector2.zero;

            _menuHardBtn = UiStyleHelper.CreateButton(toggleRow, "HardPill", "HARD", ArcadeSlate, Color.white, 24, () =>
            {
                GameData.HardMode = true;
                RefreshMenuLabels();
            }, 0.17f, 56f);
            var hrt = _menuHardBtn.GetComponent<RectTransform>();
            hrt.anchorMin = new Vector2(0.73f, 0.04f); hrt.anchorMax = new Vector2(1f, 0.96f);
            hrt.offsetMin = Vector2.zero; hrt.offsetMax = Vector2.zero;

            // ── BOTTOM: ONE HUGE Pulsing 3D PLAY Pill Button + Subtitle + 5-Icon Dock ──
            _menuPlayBtn = UiStyleHelper.CreateButton(_menuPanel.transform, "PlayBtn", "", ArcadeGreen, Color.white, 58, () =>
            {
                GameOrchestrator3D.Instance.StartGame(GameData.IsLevelMode, GameData.SelectedLevel);
            }, 0.19f, 58f);
            var prt = _menuPlayBtn.GetComponent<RectTransform>();
            prt.anchorMin = new Vector2(0.09f, 0.178f); prt.anchorMax = new Vector2(0.91f, 0.312f);
            prt.offsetMin = Vector2.zero; prt.offsetMax = Vector2.zero;

            var playMain = UiStyleHelper.CreateText(_menuPlayBtn.transform, "PlayTitle", "PLAY", 62, Color.white, TextAnchor.MiddleCenter, FontStyle.Normal, true, 3.2f);
            var pmrt = playMain.GetComponent<RectTransform>();
            pmrt.anchorMin = new Vector2(0.05f, 0.34f); pmrt.anchorMax = new Vector2(0.95f, 0.94f);
            pmrt.offsetMin = Vector2.zero; pmrt.offsetMax = Vector2.zero;

            _menuPlaySubText = UiStyleHelper.CreateText(_menuPlayBtn.transform, "PlaySub", "LEVEL 1  •  TAP TO FLY", 22, new Color(0.90f, 1f, 0.92f, 1f), TextAnchor.MiddleCenter, FontStyle.Normal, true, 1.8f);
            var psrt = _menuPlaySubText.GetComponent<RectTransform>();
            psrt.anchorMin = new Vector2(0.05f, 0.14f); psrt.anchorMax = new Vector2(0.95f, 0.40f);
            psrt.offsetMin = Vector2.zero; psrt.offsetMax = Vector2.zero;

            var pulse = _menuPlayBtn.gameObject.AddComponent<PulseAnimator>();
            pulse.Speed = 3.0f;
            pulse.Amplitude = 0.032f;

            // Bottom 5-Icon Arcade Dock Bar (matches MenuScreen.kt: Planes, Themes, Levels, Wallet, Guide)
            var dockBg = UiStyleHelper.CreateArcadeCard(_menuPanel.transform, "BottomDock",
                new Color(0.05f, 0.10f, 0.22f, 0.88f), new Color(0.20f, 0.60f, 0.96f, 0.82f), 40f);
            var dockRt = dockBg.GetComponent<RectTransform>();
            dockRt.anchorMin = new Vector2(0.025f, 0.022f); dockRt.anchorMax = new Vector2(0.975f, 0.150f);
            dockRt.offsetMin = Vector2.zero; dockRt.offsetMax = Vector2.zero;

            AddDockButton(dockBg.transform, "DockPlanes", "JET", "PLANES", ArcadeCyan, 0, 5, OpenPlaneSelect);
            AddDockButton(dockBg.transform, "DockThemes", "SKY", "THEMES", ArcadePurple, 1, 5, OpenThemeSelect);
            AddDockButton(dockBg.transform, "DockLevels", "MAP", "LEVELS", ArcadeGreen, 2, 5, OpenLevelSelect);
            AddDockButton(dockBg.transform, "DockWallet", "$", "WALLET", ArcadeGold, 3, 5, OpenWallet);
            AddDockButton(dockBg.transform, "DockGuide", "OPS", "GUIDE", ArcadeRed, 4, 5, OpenMissileGuide);
        }

        private void AddDockButton(Transform parent, string name, string icon, string label, Color color, int index, int totalCount, UnityEngine.Events.UnityAction onClick)
        {
            float pad = 0.018f;
            float slot = (1f - pad * (totalCount + 1)) / totalCount;
            float x0 = pad + index * (slot + pad);
            float x1 = x0 + slot;

            var btn = UiStyleHelper.CreateButton(parent, name, "", color, Color.white, 20, onClick, 0.17f, 38f);
            var rt = btn.GetComponent<RectTransform>();
            rt.anchorMin = new Vector2(x0, 0.13f); rt.anchorMax = new Vector2(x1, 0.89f);
            rt.offsetMin = Vector2.zero; rt.offsetMax = Vector2.zero;

            var ic = UiStyleHelper.CreateText(btn.transform, "Icon", icon, 28, Color.white, TextAnchor.MiddleCenter, FontStyle.Normal, true, 2.2f);
            var icRt = ic.GetComponent<RectTransform>();
            icRt.anchorMin = new Vector2(0.04f, 0.44f); icRt.anchorMax = new Vector2(0.96f, 0.94f);
            icRt.offsetMin = Vector2.zero; icRt.offsetMax = Vector2.zero;

            var lb = UiStyleHelper.CreateText(btn.transform, "Lbl", label, 18, Color.white, TextAnchor.MiddleCenter, FontStyle.Normal, true, 1.8f);
            var lbRt = lb.GetComponent<RectTransform>();
            lbRt.anchorMin = new Vector2(0.04f, 0.13f); lbRt.anchorMax = new Vector2(0.96f, 0.47f);
            lbRt.offsetMin = Vector2.zero; lbRt.offsetMax = Vector2.zero;
        }

        // ══════════════════════════════════════════════════════════════════════
        // 2. IN-GAME HUD (90%+ Screen Clear for Flying!)
        // ══════════════════════════════════════════════════════════════════════

        private void BuildHudScreen()
        {
            _hudPanel = UiStyleHelper.CreatePanel(_safeRoot, "HudPanel", Color.clear);
            _hudPanel.GetComponent<Image>().raycastTarget = false;

            // Virtual Joystick / Touch controls underneath HUD buttons
            var joyGo = new GameObject("VirtualControls");
            joyGo.transform.SetParent(_hudPanel.transform, false);
            _joystick = joyGo.AddComponent<VirtualJoystickUI>();
            _joystick.Build(_hudPanel.transform);

            // Floating Combat Popup Layer (non-blocking)
            _popupLayer = UiStyleHelper.CreateRect(_hudPanel.transform, "PopupLayer", Vector2.zero, Vector2.one, Vector2.zero, Vector2.zero);

            // Off-Screen Missile Warning Indicator Pool
            _warningLayer = UiStyleHelper.CreateRect(_hudPanel.transform, "WarningLayer", Vector2.zero, Vector2.one, Vector2.zero, Vector2.zero);
            _threatIndicators.Clear();
            for (int i = 0; i < MaxThreatIndicators; i++)
            {
                var indGo = new GameObject($"ThreatInd_{i}", typeof(RectTransform), typeof(Image));
                indGo.transform.SetParent(_warningLayer, false);
                var rt = indGo.GetComponent<RectTransform>();
                rt.anchorMin = new Vector2(0.5f, 0.5f);
                rt.anchorMax = new Vector2(0.5f, 0.5f);
                rt.sizeDelta = new Vector2(54f, 54f);
                var img = indGo.GetComponent<Image>();
                img.sprite = UiStyleHelper.GetCircleSprite(ArcadeRed, true);
                img.raycastTarget = false;

                var glyph = UiStyleHelper.CreateText(indGo.transform, "Glyph", "!", 30, Color.white, TextAnchor.MiddleCenter, FontStyle.Bold, true, 2.0f);
                UiStyleHelper.Stretch(glyph.GetComponent<RectTransform>(), 0f, 3f);

                indGo.SetActive(false);
                _threatIndicators.Add(new ThreatIndicator { Go = indGo, Rt = rt, Bg = img, Glyph = glyph });
            }

            // ── TOP HUD BAR (Compact, translucent floating pills) ──
            // Top-Left: Round Glossy Pause Button
            var pauseBtn = UiStyleHelper.CreateRoundButton(_hudPanel.transform, "PauseBtn", "||", ArcadeSlate, Color.white, 30, () =>
            {
                GameOrchestrator3D.Instance?.TogglePause();
            });
            var pzRt = pauseBtn.GetComponent<RectTransform>();
            pzRt.anchorMin = new Vector2(0.03f, 0.915f); pzRt.anchorMax = new Vector2(0.145f, 0.975f);
            pzRt.offsetMin = Vector2.zero; pzRt.offsetMax = Vector2.zero;

            // Top-Center: Translucent Score Pill + PopAnimator
            var scorePill = UiStyleHelper.CreatePill(_hudPanel.transform, "ScorePill", PillGlass, PillRim);
            scorePill.GetComponent<Image>().raycastTarget = false;
            var scRt = scorePill.GetComponent<RectTransform>();
            scRt.anchorMin = new Vector2(0.24f, 0.918f); scRt.anchorMax = new Vector2(0.70f, 0.978f);
            scRt.offsetMin = Vector2.zero; scRt.offsetMax = Vector2.zero;
            _hudScorePop = scorePill.AddComponent<PopAnimator>();

            _hudScoreText = UiStyleHelper.CreateText(scorePill.transform, "HudScore", "0", 44, Color.white, TextAnchor.MiddleCenter, FontStyle.Bold, true, 2.6f);
            UiStyleHelper.Stretch(_hudScoreText.GetComponent<RectTransform>(), 8f, 2f);

            // Combo Multiplier Chip (appears on right edge of Score Pill when active)
            _hudComboChip = UiStyleHelper.CreatePill(scorePill.transform, "ComboChip", ArcadeGold, Palette.UiBgDark);
            _hudComboChip.GetComponent<Image>().raycastTarget = false;
            var ccRt = _hudComboChip.GetComponent<RectTransform>();
            ccRt.anchorMin = new Vector2(0.76f, -0.18f); ccRt.anchorMax = new Vector2(1.06f, 0.48f);
            ccRt.offsetMin = Vector2.zero; ccRt.offsetMax = Vector2.zero;
            _hudComboText = UiStyleHelper.CreateText(_hudComboChip.transform, "ComboTxt", "x2", 22, Palette.UiBgDark, TextAnchor.MiddleCenter, FontStyle.Bold, false);
            UiStyleHelper.Stretch(_hudComboText.GetComponent<RectTransform>());
            _hudComboChip.SetActive(false);

            // Top-Right: Translucent Coin/Star Counter Pill
            var coinPill = UiStyleHelper.CreatePill(_hudPanel.transform, "HudCoinPill", PillGlass, ArcadeGold);
            coinPill.GetComponent<Image>().raycastTarget = false;
            var hcRt = coinPill.GetComponent<RectTransform>();
            hcRt.anchorMin = new Vector2(0.73f, 0.918f); hcRt.anchorMax = new Vector2(0.97f, 0.978f);
            hcRt.offsetMin = Vector2.zero; hcRt.offsetMax = Vector2.zero;
            _hudCoinsPop = coinPill.AddComponent<PopAnimator>();

            _hudCoinsText = UiStyleHelper.CreateText(coinPill.transform, "HudStars", "* 0", 32, ArcadeGold, TextAnchor.MiddleCenter, FontStyle.Bold, true, 2.2f);
            UiStyleHelper.Stretch(_hudCoinsText.GetComponent<RectTransform>(), 6f, 2f);

            // Wave / Distance Progress Bar directly below Score Pill
            var progTrack = UiStyleHelper.CreatePill(_hudPanel.transform, "ProgressTrack", new Color(0.04f, 0.08f, 0.18f, 0.72f), new Color(0.25f, 0.65f, 0.95f, 0.65f));
            progTrack.GetComponent<Image>().raycastTarget = false;
            var ptRt = progTrack.GetComponent<RectTransform>();
            ptRt.anchorMin = new Vector2(0.20f, 0.875f); ptRt.anchorMax = new Vector2(0.80f, 0.908f);
            ptRt.offsetMin = Vector2.zero; ptRt.offsetMax = Vector2.zero;

            var progFillGo = new GameObject("ProgressFill", typeof(RectTransform), typeof(Image));
            progFillGo.transform.SetParent(progTrack.transform, false);
            _hudProgressFill = progFillGo.GetComponent<Image>();
            _hudProgressFill.sprite = UiStyleHelper.GetPillSprite(ArcadeCyan, Color.clear);
            _hudProgressFill.type = Image.Type.Filled;
            _hudProgressFill.fillMethod = Image.FillMethod.Horizontal;
            _hudProgressFill.fillAmount = 0f;
            _hudProgressFill.raycastTarget = false;
            UiStyleHelper.Stretch(progFillGo.GetComponent<RectTransform>(), 4f, 4f);

            _hudProgressLabel = UiStyleHelper.CreateText(progTrack.transform, "ProgressLabel", "WAVE 1", 20, Color.white, TextAnchor.MiddleCenter, FontStyle.Bold, true, 1.8f);
            UiStyleHelper.Stretch(_hudProgressLabel.GetComponent<RectTransform>());

            // Active Power-Up Chips (Upper-Left, compact, hidden when empty)
            _hudPowerUpRoot = UiStyleHelper.CreateArcadeCard(_hudPanel.transform, "PowerUpBox", PillGlass, ArcadeGold, 32f);
            _hudPowerUpRoot.GetComponent<Image>().raycastTarget = false;
            var puRt = _hudPowerUpRoot.GetComponent<RectTransform>();
            puRt.anchorMin = new Vector2(0.03f, 0.76f); puRt.anchorMax = new Vector2(0.38f, 0.86f);
            puRt.offsetMin = Vector2.zero; puRt.offsetMax = Vector2.zero;
            _hudPowerUpsText = UiStyleHelper.CreateText(_hudPowerUpRoot.transform, "HudPowerUps", "", 20, ArcadeGold, TextAnchor.UpperLeft, FontStyle.Normal, true, 1.8f);
            UiStyleHelper.Stretch(_hudPowerUpsText.GetComponent<RectTransform>(), 14f, 10f);
            _hudPowerUpRoot.SetActive(false);

            // Boss HP Bar (Crimson 3D pill, hidden unless boss active)
            _hudBossRoot = UiStyleHelper.CreatePill(_hudPanel.transform, "BossHpRoot", new Color(0.18f, 0.02f, 0.06f, 0.85f), ArcadeRed);
            _hudBossRoot.GetComponent<Image>().raycastTarget = false;
            var brt = _hudBossRoot.GetComponent<RectTransform>();
            brt.anchorMin = new Vector2(0.16f, 0.82f); brt.anchorMax = new Vector2(0.84f, 0.862f);
            brt.offsetMin = Vector2.zero; brt.offsetMax = Vector2.zero;

            var bossFillGo = new GameObject("BossFill", typeof(RectTransform), typeof(Image));
            bossFillGo.transform.SetParent(_hudBossRoot.transform, false);
            _hudBossFill = bossFillGo.GetComponent<Image>();
            _hudBossFill.sprite = UiStyleHelper.GetPillSprite(ArcadeRed, Color.clear);
            _hudBossFill.type = Image.Type.Filled;
            _hudBossFill.fillMethod = Image.FillMethod.Horizontal;
            _hudBossFill.fillAmount = 1f;
            _hudBossFill.raycastTarget = false;
            UiStyleHelper.Stretch(bossFillGo.GetComponent<RectTransform>(), 5f, 5f);

            _hudBossText = UiStyleHelper.CreateText(_hudBossRoot.transform, "HudBoss", "TITAN DREADNOUGHT", 22, Color.white, TextAnchor.MiddleCenter, FontStyle.Normal, true, 2.0f);
            UiStyleHelper.Stretch(_hudBossText.GetComponent<RectTransform>());
            _hudBossRoot.SetActive(false);

            // Bottom-Right Glossy Round Barrel-Roll Evade Button
            _hudRollBtn = UiStyleHelper.CreateRoundButton(_hudPanel.transform, "RollBtn", "ROLL", ArcadeCyan, Color.white, 24, () =>
            {
                GameOrchestrator3D.Instance?.TriggerPlayerBarrelRoll(0);
            });
            var rbt = _hudRollBtn.GetComponent<RectTransform>();
            rbt.anchorMin = new Vector2(0.78f, 0.145f); rbt.anchorMax = new Vector2(0.96f, 0.238f);
            rbt.offsetMin = Vector2.zero; rbt.offsetMax = Vector2.zero;
            _hudRollText = _hudRollBtn.GetComponentInChildren<Text>();

            // Animated Wave Transition Banner (non-blocking)
            _waveBannerRoot = UiStyleHelper.CreateArcadeCard(_hudPanel.transform, "WaveBanner",
                new Color(0.06f, 0.14f, 0.30f, 0.92f), ArcadeCyan, 40f);
            _waveBannerRoot.GetComponent<Image>().raycastTarget = false;
            _waveBannerCg = _waveBannerRoot.AddComponent<CanvasGroup>();
            _waveBannerCg.blocksRaycasts = false;
            _waveBannerCg.interactable = false;
            _waveBannerRt = _waveBannerRoot.GetComponent<RectTransform>();
            _waveBannerRt.anchorMin = new Vector2(0.10f, 0.67f); _waveBannerRt.anchorMax = new Vector2(0.90f, 0.775f);
            _waveBannerRt.offsetMin = Vector2.zero; _waveBannerRt.offsetMax = Vector2.zero;

            _waveBannerTitle = UiStyleHelper.CreateText(_waveBannerRoot.transform, "WaveTitle", "WAVE 2", 46, ArcadeGold, TextAnchor.MiddleCenter, FontStyle.Bold, true, 3.0f);
            var wtr = _waveBannerTitle.GetComponent<RectTransform>();
            wtr.anchorMin = new Vector2(0.04f, 0.42f); wtr.anchorMax = new Vector2(0.96f, 0.96f);
            wtr.offsetMin = Vector2.zero; wtr.offsetMax = Vector2.zero;

            _waveBannerSub = UiStyleHelper.CreateText(_waveBannerRoot.transform, "WaveSub", "INCOMING!", 26, ArcadeCyan, TextAnchor.MiddleCenter, FontStyle.Bold, true, 2.0f);
            var wsr = _waveBannerSub.GetComponent<RectTransform>();
            wsr.anchorMin = new Vector2(0.04f, 0.10f); wsr.anchorMax = new Vector2(0.96f, 0.46f);
            wsr.offsetMin = Vector2.zero; wsr.offsetMax = Vector2.zero;
            _waveBannerRoot.SetActive(false);

            // Compact Toast Text
            _hudToastText = UiStyleHelper.CreateText(_hudPanel.transform, "HudToast", "", 30, ArcadeGold, TextAnchor.MiddleCenter, FontStyle.Bold, true, 2.4f);
            var trt = _hudToastText.GetComponent<RectTransform>();
            trt.anchorMin = new Vector2(0.10f, 0.60f); trt.anchorMax = new Vector2(0.90f, 0.66f);
            trt.offsetMin = Vector2.zero; trt.offsetMax = Vector2.zero;
        }

        // ══════════════════════════════════════════════════════════════════════
        // 3. PAUSE, GAME OVER & LEVEL COMPLETE MODALS
        // ══════════════════════════════════════════════════════════════════════

        private void BuildPauseScreen()
        {
            _pausePanel = UiStyleHelper.CreatePanel(_canvas.transform, "PausePanel", new Color(0.02f, 0.04f, 0.10f, 0.78f));

            var card = UiStyleHelper.CreateArcadeCard(_pausePanel.transform, "PauseCard", CardDark, CardRim, 42f);
            var crt = card.GetComponent<RectTransform>();
            crt.anchorMin = new Vector2(0.11f, 0.29f); crt.anchorMax = new Vector2(0.89f, 0.71f);
            crt.offsetMin = Vector2.zero; crt.offsetMax = Vector2.zero;

            var title = UiStyleHelper.CreateText(card.transform, "Title", "PAUSED", 58, Color.white, TextAnchor.MiddleCenter, FontStyle.Normal, true, 3.2f);
            var trt = title.GetComponent<RectTransform>();
            trt.anchorMin = new Vector2(0.08f, 0.72f); trt.anchorMax = new Vector2(0.92f, 0.92f);
            trt.offsetMin = Vector2.zero; trt.offsetMax = Vector2.zero;

            var resume = UiStyleHelper.CreateButton(card.transform, "Resume", "RESUME", ArcadeGreen, Color.white, 34, () => GameOrchestrator3D.Instance.TogglePause(), 0.17f, 56f);
            var rrt = resume.GetComponent<RectTransform>();
            rrt.anchorMin = new Vector2(0.11f, 0.45f); rrt.anchorMax = new Vector2(0.89f, 0.65f);
            rrt.offsetMin = Vector2.zero; rrt.offsetMax = Vector2.zero;

            var restart = UiStyleHelper.CreateButton(card.transform, "Restart", "RESTART", ArcadeBlue, Color.white, 28, () =>
            {
                var g = GameOrchestrator3D.Instance;
                g.StartGame(g.IsLevelMode, GameData.SelectedLevel);
            }, 0.17f, 56f);
            var strt = restart.GetComponent<RectTransform>();
            strt.anchorMin = new Vector2(0.11f, 0.24f); strt.anchorMax = new Vector2(0.48f, 0.40f);
            strt.offsetMin = Vector2.zero; strt.offsetMax = Vector2.zero;

            var quit = UiStyleHelper.CreateButton(card.transform, "Quit", "HOME", ArcadeRed, Color.white, 28, () => GameOrchestrator3D.Instance.EnterMenu(), 0.17f, 56f);
            var qrt = quit.GetComponent<RectTransform>();
            qrt.anchorMin = new Vector2(0.52f, 0.24f); qrt.anchorMax = new Vector2(0.89f, 0.40f);
            qrt.offsetMin = Vector2.zero; qrt.offsetMax = Vector2.zero;
        }

        private void BuildGameOverScreen()
        {
            _gameOverPanel = UiStyleHelper.CreatePanel(_canvas.transform, "GameOverPanel", new Color(0.03f, 0.02f, 0.06f, 0.82f));

            var card = UiStyleHelper.CreateArcadeCard(_gameOverPanel.transform, "GameOverCard", CardDark, ArcadeRed, 44f);
            var crt = card.GetComponent<RectTransform>();
            crt.anchorMin = new Vector2(0.08f, 0.20f); crt.anchorMax = new Vector2(0.92f, 0.81f);
            crt.offsetMin = Vector2.zero; crt.offsetMax = Vector2.zero;
            _gameOverCardPop = card.AddComponent<PopAnimator>();

            var title = UiStyleHelper.CreateText(card.transform, "Title", "MISSION FAILED", 52, ArcadeRed, TextAnchor.MiddleCenter, FontStyle.Normal, true, 3.2f);
            var trt = title.GetComponent<RectTransform>();
            trt.anchorMin = new Vector2(0.06f, 0.82f); trt.anchorMax = new Vector2(0.94f, 0.95f);
            trt.offsetMin = Vector2.zero; trt.offsetMax = Vector2.zero;

            // NEW BEST! pulsing gold badge
            _gameOverNewBestBadge = UiStyleHelper.CreatePill(card.transform, "NewBestBadge", ArcadeGold, Palette.UiBgDark);
            var nbrt = _gameOverNewBestBadge.GetComponent<RectTransform>();
            nbrt.anchorMin = new Vector2(0.24f, 0.73f); nbrt.anchorMax = new Vector2(0.76f, 0.81f);
            nbrt.offsetMin = Vector2.zero; nbrt.offsetMax = Vector2.zero;
            var nbTxt = UiStyleHelper.CreateText(_gameOverNewBestBadge.transform, "Txt", "* NEW BEST! *", 24, Palette.UiBgDark, TextAnchor.MiddleCenter, FontStyle.Normal, false);
            UiStyleHelper.Stretch(nbTxt.GetComponent<RectTransform>());
            _gameOverNewBestBadge.AddComponent<PulseAnimator>();

            // Animated Score Display
            var scoreLabel = UiStyleHelper.CreateText(card.transform, "ScoreLbl", "FINAL SCORE", 22, Palette.UiTextMuted);
            var slrt = scoreLabel.GetComponent<RectTransform>();
            slrt.anchorMin = new Vector2(0.1f, 0.65f); slrt.anchorMax = new Vector2(0.9f, 0.72f);
            slrt.offsetMin = Vector2.zero; slrt.offsetMax = Vector2.zero;

            _gameOverScoreText = UiStyleHelper.CreateText(card.transform, "ScoreVal", "0", 72, Color.white, TextAnchor.MiddleCenter, FontStyle.Normal, true, 3.4f);
            var svrt = _gameOverScoreText.GetComponent<RectTransform>();
            svrt.anchorMin = new Vector2(0.08f, 0.52f); svrt.anchorMax = new Vector2(0.92f, 0.66f);
            svrt.offsetMin = Vector2.zero; svrt.offsetMax = Vector2.zero;

            // Coins Earned Pill
            var coinPill = UiStyleHelper.CreatePill(card.transform, "CoinsEarnedPill", new Color(0.12f, 0.18f, 0.34f, 0.95f), ArcadeGold);
            var cprt = coinPill.GetComponent<RectTransform>();
            cprt.anchorMin = new Vector2(0.16f, 0.41f); cprt.anchorMax = new Vector2(0.84f, 0.50f);
            cprt.offsetMin = Vector2.zero; cprt.offsetMax = Vector2.zero;
            _gameOverCoinsText = UiStyleHelper.CreateText(coinPill.transform, "CoinsVal", "+0 COINS EARNED", 28, ArcadeGold);
            UiStyleHelper.Stretch(_gameOverCoinsText.GetComponent<RectTransform>());

            // Best & Survival Meta
            _gameOverBestText = UiStyleHelper.CreateText(card.transform, "BestTxt", "BEST: 0", 24, ArcadeCyan);
            var btrt = _gameOverBestText.GetComponent<RectTransform>();
            btrt.anchorMin = new Vector2(0.08f, 0.33f); btrt.anchorMax = new Vector2(0.50f, 0.40f);
            btrt.offsetMin = Vector2.zero; btrt.offsetMax = Vector2.zero;

            _gameOverMetaText = UiStyleHelper.CreateText(card.transform, "MetaTxt", "WAVE 1  •  0s", 24, Palette.UiTextMuted);
            var mtrt = _gameOverMetaText.GetComponent<RectTransform>();
            mtrt.anchorMin = new Vector2(0.50f, 0.33f); mtrt.anchorMax = new Vector2(0.92f, 0.40f);
            mtrt.offsetMin = Vector2.zero; mtrt.offsetMax = Vector2.zero;

            // Raised 3D Pill PLAY AGAIN & HOME Buttons
            _gameOverRetryBtn = UiStyleHelper.CreateButton(card.transform, "Retry", "PLAY AGAIN", ArcadeGreen, Color.white, 36, () =>
            {
                var g = GameOrchestrator3D.Instance;
                g.StartGame(g.IsLevelMode, GameData.SelectedLevel);
            }, 0.18f, 56f);
            var rrt = _gameOverRetryBtn.GetComponent<RectTransform>();
            rrt.anchorMin = new Vector2(0.10f, 0.17f); rrt.anchorMax = new Vector2(0.90f, 0.305f);
            rrt.offsetMin = Vector2.zero; rrt.offsetMax = Vector2.zero;

            var home = UiStyleHelper.CreateButton(card.transform, "Home", "HOME", ArcadeSlate, Color.white, 28, () => GameOrchestrator3D.Instance.EnterMenu(), 0.17f, 56f);
            var hrt = home.GetComponent<RectTransform>();
            hrt.anchorMin = new Vector2(0.22f, 0.045f); hrt.anchorMax = new Vector2(0.78f, 0.145f);
            hrt.offsetMin = Vector2.zero; hrt.offsetMax = Vector2.zero;
        }

        private void BuildWinScreen()
        {
            _winPanel = UiStyleHelper.CreatePanel(_canvas.transform, "WinPanel", new Color(0.02f, 0.06f, 0.12f, 0.82f));

            var card = UiStyleHelper.CreateArcadeCard(_winPanel.transform, "WinCard", CardDark, ArcadeGreen, 44f);
            var crt = card.GetComponent<RectTransform>();
            crt.anchorMin = new Vector2(0.08f, 0.19f); crt.anchorMax = new Vector2(0.92f, 0.82f);
            crt.offsetMin = Vector2.zero; crt.offsetMax = Vector2.zero;
            _winCardPop = card.AddComponent<PopAnimator>();

            var title = UiStyleHelper.CreateText(card.transform, "Title", "VICTORY!", 60, ArcadeGreen, TextAnchor.MiddleCenter, FontStyle.Normal, true, 3.4f);
            var trt = title.GetComponent<RectTransform>();
            trt.anchorMin = new Vector2(0.06f, 0.83f); trt.anchorMax = new Vector2(0.94f, 0.96f);
            trt.offsetMin = Vector2.zero; trt.offsetMax = Vector2.zero;

            _winSubtitleText = UiStyleHelper.CreateText(card.transform, "Sub", "LEVEL COMPLETE", 24, ArcadeCyan);
            var subRt = _winSubtitleText.GetComponent<RectTransform>();
            subRt.anchorMin = new Vector2(0.08f, 0.76f); subRt.anchorMax = new Vector2(0.92f, 0.83f);
            subRt.offsetMin = Vector2.zero; subRt.offsetMax = Vector2.zero;

            _winStarsRowText = UiStyleHelper.CreateText(card.transform, "StarsRow", "* * *", 66, ArcadeGold, TextAnchor.MiddleCenter, FontStyle.Normal, true, 3.4f);
            var strRt = _winStarsRowText.GetComponent<RectTransform>();
            strRt.anchorMin = new Vector2(0.10f, 0.64f); strRt.anchorMax = new Vector2(0.90f, 0.76f);
            strRt.offsetMin = Vector2.zero; strRt.offsetMax = Vector2.zero;

            _winNewBestBadge = UiStyleHelper.CreatePill(card.transform, "WinNewBest", ArcadeGold, Palette.UiBgDark);
            var nbrt = _winNewBestBadge.GetComponent<RectTransform>();
            nbrt.anchorMin = new Vector2(0.26f, 0.56f); nbrt.anchorMax = new Vector2(0.74f, 0.63f);
            nbrt.offsetMin = Vector2.zero; nbrt.offsetMax = Vector2.zero;
            var nbTxt = UiStyleHelper.CreateText(_winNewBestBadge.transform, "Txt", "* NEW BEST! *", 22, Palette.UiBgDark, TextAnchor.MiddleCenter, FontStyle.Normal, false);
            UiStyleHelper.Stretch(nbTxt.GetComponent<RectTransform>());
            _winNewBestBadge.AddComponent<PulseAnimator>();

            _winScoreText = UiStyleHelper.CreateText(card.transform, "WinScore", "0", 64, Color.white, TextAnchor.MiddleCenter, FontStyle.Normal, true, 3.2f);
            var wsrt = _winScoreText.GetComponent<RectTransform>();
            wsrt.anchorMin = new Vector2(0.08f, 0.43f); wsrt.anchorMax = new Vector2(0.92f, 0.56f);
            wsrt.offsetMin = Vector2.zero; wsrt.offsetMax = Vector2.zero;

            var coinPill = UiStyleHelper.CreatePill(card.transform, "WinCoinsPill", new Color(0.12f, 0.18f, 0.34f, 0.95f), ArcadeGold);
            var cprt = coinPill.GetComponent<RectTransform>();
            cprt.anchorMin = new Vector2(0.16f, 0.33f); cprt.anchorMax = new Vector2(0.84f, 0.42f);
            cprt.offsetMin = Vector2.zero; cprt.offsetMax = Vector2.zero;
            _winCoinsText = UiStyleHelper.CreateText(coinPill.transform, "CoinsVal", "+0 COINS", 28, ArcadeGold);
            UiStyleHelper.Stretch(_winCoinsText.GetComponent<RectTransform>());

            _winNextBtn = UiStyleHelper.CreateButton(card.transform, "NextLevel", "NEXT LEVEL", ArcadeGreen, Color.white, 36, () =>
            {
                GameData.SelectedLevel = Mathf.Min(LevelManager.TotalLevels, GameData.SelectedLevel + 1);
                GameOrchestrator3D.Instance.StartGame(true, GameData.SelectedLevel);
            }, 0.18f, 56f);
            var nrt = _winNextBtn.GetComponent<RectTransform>();
            nrt.anchorMin = new Vector2(0.10f, 0.17f); nrt.anchorMax = new Vector2(0.90f, 0.305f);
            nrt.offsetMin = Vector2.zero; nrt.offsetMax = Vector2.zero;

            var home = UiStyleHelper.CreateButton(card.transform, "WinHome", "HOME", ArcadeSlate, Color.white, 28, () => GameOrchestrator3D.Instance.EnterMenu(), 0.17f, 56f);
            var hrt = home.GetComponent<RectTransform>();
            hrt.anchorMin = new Vector2(0.22f, 0.045f); hrt.anchorMax = new Vector2(0.78f, 0.145f);
            hrt.offsetMin = Vector2.zero; hrt.offsetMax = Vector2.zero;
        }

        // ══════════════════════════════════════════════════════════════════════
        // 4. STATE FLOW, WAVE BANNER, SCORE COUNT-UP & FLOATING POPUPS
        // ══════════════════════════════════════════════════════════════════════

        private void HandleStateChanged(RunState state)
        {
            _subScreenPanel.SetActive(false);
            _menuPanel.SetActive(state == RunState.Menu);
            _hudPanel.SetActive(state == RunState.Running || state == RunState.Paused);
            _pausePanel.SetActive(state == RunState.Paused);
            _gameOverPanel.SetActive(state == RunState.Lost);
            _winPanel.SetActive(state == RunState.Won);

            if (state == RunState.Menu)
            {
                ClearPopups();
                RefreshMenuLabels();
                SelectButton(_menuPlayBtn);
            }
            else if (state == RunState.Running)
            {
                _lastHudStars = -1;
                _joystick?.RefreshControlMode();
            }

            var g = GameOrchestrator3D.Instance;
            if (state == RunState.Lost && g != null)
            {
                _gameOverCardPop?.Pop(0.72f, 0.30f);
                _gameOverNewBestBadge.SetActive(g.LastRunWasNewBest);
                _gameOverBestText.text = $"BEST: {GameData.HighScore}";
                _gameOverMetaText.text = $"WAVE {g.CurrentWave}  •  {g.SurvivalTime:F1}s";
                _gameOverCoinsText.text = $"+{g.LastRunCoinsEarned} COINS EARNED";
                StartScoreCountUp(_gameOverScoreText, g.Score);
                SelectButton(_gameOverRetryBtn);
            }
            else if (state == RunState.Won && g != null && g.ActiveLevel != null)
            {
                _winCardPop?.Pop(0.72f, 0.30f);
                int starsEarned = GameData.GetLevelStars(g.ActiveLevel.LevelNumber);
                _winSubtitleText.text = g.ActiveLevel.Title.ToUpperInvariant();
                _winStarsRowText.text = FormatStarBadges(starsEarned);
                _winNewBestBadge.SetActive(g.LastRunWasNewBest);
                _winCoinsText.text = $"+{g.LastRunCoinsEarned} COINS EARNED";
                StartScoreCountUp(_winScoreText, g.Score);
                SelectButton(_winNextBtn);
            }
        }

        private void SelectButton(Button btn)
        {
            if (btn != null && EventSystem.current != null)
                EventSystem.current.SetSelectedGameObject(btn.gameObject);
        }

        private void StartScoreCountUp(Text targetText, int finalScore)
        {
            if (_scoreCountCo != null) StopCoroutine(_scoreCountCo);
            _scoreCountCo = StartCoroutine(CountUpRoutine(targetText, finalScore));
        }

        private IEnumerator CountUpRoutine(Text targetText, int finalScore)
        {
            if (targetText == null) yield break;
            float elapsed = 0f;
            const float duration = 0.85f;
            while (elapsed < duration)
            {
                elapsed += Time.unscaledDeltaTime;
                float t = Mathf.Clamp01(elapsed / duration);
                float eased = 1f - Mathf.Pow(1f - t, 3f);
                targetText.text = Mathf.RoundToInt(Mathf.Lerp(0f, finalScore, eased)).ToString("N0");
                yield return null;
            }
            targetText.text = finalScore.ToString("N0");
            var pop = targetText.GetComponent<PopAnimator>() ?? targetText.gameObject.AddComponent<PopAnimator>();
            pop.Pop(1.24f, 0.22f);
        }

        private void ShowMenu() => HandleStateChanged(RunState.Menu);

        private void RefreshMenuLabels()
        {
            if (_menuCoinsText != null) _menuCoinsText.text = GameData.TotalCoins.ToString("N0");
            if (_menuStarsText != null) _menuStarsText.text = GameData.TotalStars.ToString("N0");
            if (_menuBestBadgeText != null)
                _menuBestBadgeText.text = $"BEST SCORE: {GameData.HighScore:N0}   •   LVL {GameData.SelectedLevel}";

            if (_menuModeText != null)
                _menuModeText.text = GameData.IsLevelMode ? $"CAMPAIGN • L{GameData.SelectedLevel}" : "ENDLESS";
            UiStyleHelper.SetButtonColor(_menuModeBtn, GameData.IsLevelMode ? ArcadeBlue : ArcadePurple, 0.17f, 56f);

            UiStyleHelper.SetButtonColor(_menuNormalBtn, !GameData.HardMode ? Palette.Hex(0x00A8E8) : ArcadeSlate, 0.17f, 56f);
            UiStyleHelper.SetButtonColor(_menuHardBtn, GameData.HardMode ? ArcadeRed : ArcadeSlate, 0.17f, 56f);

            if (_menuPlaySubText != null)
                _menuPlaySubText.text = GameData.IsLevelMode ? $"LEVEL {GameData.SelectedLevel}  •  TAP TO FLY" : "ENDLESS FLIGHT";
        }

        private void ShowWaveBanner(int wave, string subtitle)
        {
            if (_waveBannerRoot == null) return;
            if (_waveBannerCo != null) StopCoroutine(_waveBannerCo);
            _waveBannerCo = StartCoroutine(WaveBannerRoutine(wave, subtitle));
        }

        private IEnumerator WaveBannerRoutine(int wave, string subtitle)
        {
            _waveBannerTitle.text = $"WAVE {wave}";
            _waveBannerSub.text = string.IsNullOrEmpty(subtitle) ? "INCOMING!" : subtitle;
            _waveBannerRoot.SetActive(true);
            _waveBannerCg.alpha = 0f;
            _waveBannerRt.localScale = Vector3.one * 0.65f;

            // Spring pop in (0.28s)
            float t = 0f;
            while (t < 0.28f)
            {
                t += Time.unscaledDeltaTime;
                float u = Mathf.Clamp01(t / 0.28f);
                const float c1 = 1.9f;
                const float c3 = c1 + 1f;
                float eased = 1f + c3 * Mathf.Pow(u - 1f, 3f) + c1 * Mathf.Pow(u - 1f, 2f);
                _waveBannerRt.localScale = Vector3.one * Mathf.LerpUnclamped(0.65f, 1f, eased);
                _waveBannerCg.alpha = Mathf.Clamp01(u * 2.2f);
                yield return null;
            }
            _waveBannerRt.localScale = Vector3.one;
            _waveBannerCg.alpha = 1f;

            // Hold
            yield return new WaitForSecondsRealtime(1.55f);

            // Fade & drift out
            t = 0f;
            while (t < 0.32f)
            {
                t += Time.unscaledDeltaTime;
                float u = Mathf.Clamp01(t / 0.32f);
                _waveBannerCg.alpha = 1f - u;
                _waveBannerRt.localScale = Vector3.one * Mathf.Lerp(1f, 1.08f, u);
                yield return null;
            }

            _waveBannerRoot.SetActive(false);
        }

        private void HandleScorePopped(int points, bool isBig)
        {
            _hudScorePop?.Pop(isBig ? 1.24f : 1.14f, 0.20f);
        }

        private void SpawnFloatingPopup(Vector3 worldPos, string text, Color color)
        {
            if (_popupLayer == null || !_hudPanel.activeInHierarchy) return;

            Vector2 localPos = new Vector2(Random.Range(-110f, 110f), Random.Range(40f, 180f));
            var cam = Camera.main;
            if (cam != null)
            {
                Vector3 sp = cam.WorldToScreenPoint(worldPos);
                if (sp.z > 0f && RectTransformUtility.ScreenPointToLocalPointInRectangle(_popupLayer, sp, null, out Vector2 projected))
                {
                    localPos = new Vector2(
                        Mathf.Clamp(projected.x, -420f, 420f),
                        Mathf.Clamp(projected.y + 65f, -520f, 620f));
                }
            }

            var lbl = UiStyleHelper.CreateText(_popupLayer, "FloatPop", text, 34, color, TextAnchor.MiddleCenter, FontStyle.Bold, true, 2.6f);
            var rt = lbl.GetComponent<RectTransform>();
            rt.anchorMin = new Vector2(0.5f, 0.5f);
            rt.anchorMax = new Vector2(0.5f, 0.5f);
            rt.sizeDelta = new Vector2(460f, 70f);
            rt.anchoredPosition = localPos;
            rt.localScale = Vector3.one * 0.5f;

            _popups.Add(new FloatingPopup
            {
                Go = lbl.gameObject,
                Rt = rt,
                Label = lbl,
                Age = 0f,
                Duration = 0.92f,
                StartPos = localPos,
                BaseColor = color
            });
        }

        private void TickPopups(float dt)
        {
            for (int i = _popups.Count - 1; i >= 0; i--)
            {
                var p = _popups[i];
                p.Age += dt;
                if (p.Age >= p.Duration || p.Go == null)
                {
                    if (p.Go != null) Destroy(p.Go);
                    _popups.RemoveAt(i);
                    continue;
                }

                float u = p.Age / p.Duration;
                float popScale = u < 0.22f
                    ? Mathf.Lerp(0.55f, 1.22f, u / 0.22f)
                    : Mathf.Lerp(1.22f, 0.96f, (u - 0.22f) / 0.78f);

                p.Rt.localScale = Vector3.one * popScale;
                p.Rt.anchoredPosition = p.StartPos + new Vector2(0f, Mathf.Lerp(0f, 115f, 1f - Mathf.Pow(1f - u, 2f)));

                Color c = p.BaseColor;
                c.a = u > 0.62f ? Mathf.Lerp(1f, 0f, (u - 0.62f) / 0.38f) : 1f;
                p.Label.color = c;
            }
        }

        private void ClearPopups()
        {
            for (int i = _popups.Count - 1; i >= 0; i--)
                if (_popups[i].Go != null) Destroy(_popups[i].Go);
            _popups.Clear();
            HideAllThreatIndicators();
        }

        private void HideAllThreatIndicators()
        {
            for (int i = 0; i < _threatIndicators.Count; i++)
                if (_threatIndicators[i].Go != null) _threatIndicators[i].Go.SetActive(false);
        }

        private void UpdateThreatIndicators(GameOrchestrator3D g)
        {
            var cam = Camera.main;
            if (cam == null || _warningLayer == null || g.Player == null)
            {
                HideAllThreatIndicators();
                return;
            }

            Vector3 pPos = g.Player.transform.position;
            Rect layerRect = _warningLayer.rect;
            float halfW = layerRect.width * 0.5f;
            float halfH = layerRect.height * 0.5f;
            int used = 0;

            void TryShowIndicator(Vector3 worldPos, Color badgeColor, string glyph)
            {
                if (used >= _threatIndicators.Count) return;
                Vector3 vp = cam.WorldToViewportPoint(worldPos);
                bool onScreen = vp.z > 0f && vp.x >= 0.04f && vp.x <= 0.96f && vp.y >= 0.04f && vp.y <= 0.94f;
                if (onScreen) return;

                Vector2 dir = new Vector2(vp.x - 0.5f, vp.y - 0.5f);
                if (vp.z < 0f) dir = -dir;
                if (dir.sqrMagnitude < 0.0001f) dir = Vector2.up;
                dir.Normalize();

                // Intersect ray from screen center with safe inset box so badge hugs the edge cleanly
                float maxX = 0.43f;
                float maxYTop = 0.36f;
                float maxYBot = 0.38f;
                float tx = Mathf.Abs(dir.x) > 0.001f ? maxX / Mathf.Abs(dir.x) : 99f;
                float ty = Mathf.Abs(dir.y) > 0.001f ? (dir.y > 0f ? maxYTop : maxYBot) / Mathf.Abs(dir.y) : 99f;
                float t = Mathf.Min(tx, ty);
                Vector2 edge = dir * t;

                var ind = _threatIndicators[used++];
                ind.Go.SetActive(true);
                ind.Rt.anchoredPosition = new Vector2(edge.x * layerRect.width, edge.y * layerRect.height);
                ind.Bg.sprite = UiStyleHelper.GetCircleSprite(badgeColor, true);
                ind.Glyph.text = glyph;

                float dist = Vector3.Distance(pPos, worldPos);
                float urgency = Mathf.Clamp01(1f - (dist - 14f) / 38f);
                float pulse = 1f + Mathf.Sin(Time.unscaledTime * (7f + urgency * 8f)) * (0.10f + urgency * 0.12f);
                ind.Rt.localScale = Vector3.one * (Mathf.Lerp(0.82f, 1.18f, urgency) * pulse);
            }

            if (g.ActiveBoss != null)
                TryShowIndicator(g.ActiveBoss.transform.position, Palette.BossCrimson, "B!");

            var missiles = g.ActiveMissiles;
            if (missiles != null)
            {
                for (int i = 0; i < missiles.Count && used < _threatIndicators.Count; i++)
                {
                    var m = missiles[i];
                    if (m == null || !m.IsAlive) continue;
                    Color col = m.Type switch
                    {
                        MissileType.Straight => Palette.MissileStraight,
                        MissileType.Bouncing => Palette.MissileBouncing,
                        MissileType.Cluster => Palette.MissileCluster,
                        MissileType.Stealth => Palette.MissileStealth,
                        _ => ArcadeRed
                    };
                    TryShowIndicator(m.transform.position, col, "!");
                }
            }

            for (int i = used; i < _threatIndicators.Count; i++)
                _threatIndicators[i].Go.SetActive(false);
        }

        private void ShowToast(string msg)
        {
            if (_hudToastText == null) return;
            _hudToastText.text = msg;
            _toastTimer = 1.85f;
        }

        private void Update()
        {
            TickPopups(Time.unscaledDeltaTime);

            var g = GameOrchestrator3D.Instance;
            if (g == null || g.State != RunState.Running || g.Player == null) return;

            _hudScoreText.text = g.Score.ToString("N0");

            if (_lastHudStars != g.StarsCollected)
            {
                if (_lastHudStars >= 0) _hudCoinsPop?.Pop(1.26f, 0.20f);
                _lastHudStars = g.StarsCollected;
                _hudCoinsText.text = $"* {g.StarsCollected}";
            }

            // Combo multiplier chip
            var p = g.Player;
            float mult = 1f;
            if (p.DoubleScoreActive) mult *= 2f;
            if (g.StarStreak >= Constants.StarStreakThreshold) mult *= Constants.StarStreakMultiplier;
            if (mult > 1.05f)
            {
                _hudComboChip.SetActive(true);
                _hudComboText.text = $"x{mult:0.#}";
            }
            else
            {
                _hudComboChip.SetActive(false);
            }

            // Wave / Distance progress bar
            if (g.ActiveLevel != null)
            {
                _hudProgressFill.fillAmount = g.LevelProgress;
                _hudProgressLabel.text = $"LVL {g.ActiveLevel.LevelNumber}  •  {Mathf.RoundToInt(g.LevelProgress * 100f)}%";
            }
            else
            {
                _hudProgressFill.fillAmount = g.WaveProgress;
                _hudProgressLabel.text = $"WAVE {g.CurrentWave}  •  {g.SurvivalTime:F0}s";
            }

            // Power-up chips
            List<string> active = new();
            if (p.ShieldActive) active.Add("SHIELD: ON");
            if (p.SpeedBoostActive) active.Add($"BOOST: {p.SpeedBoostTimer:F1}s");
            if (p.SlowMotionActive) active.Add($"SLOW-MO: {p.SlowMotionTimer:F1}s");
            if (p.MissileJammerActive) active.Add($"JAMMER: {p.MissileJammerTimer:F1}s");
            if (p.DoubleScoreActive) active.Add($"2X SCORE: {p.DoubleScoreTimer:F1}s");
            if (p.BulletShootActive) active.Add($"CANNONS: {p.BulletShootTimer:F1}s");
            bool hasPowerUps = active.Count > 0;
            _hudPowerUpRoot.SetActive(hasPowerUps);
            if (hasPowerUps) _hudPowerUpsText.text = string.Join("\n", active);

            // Boss HP bar
            var boss = g.ActiveBoss;
            if (boss != null)
            {
                _hudBossRoot.SetActive(true);
                float hpFrac = Mathf.Clamp01((float)boss.Hp / Mathf.Max(1, boss.MaxHp));
                _hudBossFill.fillAmount = hpFrac;
                _hudBossFill.color = hpFrac > 0.65f ? ArcadeGreen : (hpFrac > 0.30f ? ArcadeGold : ArcadeRed);
                _hudBossText.text = $"TITAN DREADNOUGHT  {boss.Hp} / {boss.MaxHp}";
            }
            else
            {
                _hudBossRoot.SetActive(false);
            }

            // Barrel Roll cooldown feedback on HUD ROLL button
            if (_hudRollBtn != null && _hudRollText != null)
            {
                float cdFrac = p.RollCooldownFrac;
                bool ready = cdFrac <= 0.01f && !p.IsRolling;
                _hudRollText.text = p.IsRolling ? "EVADE!" : (ready ? "ROLL" : $"{(cdFrac * 1.1f):F1}s");
                if (_hudRollBtn.image != null)
                    _hudRollBtn.image.color = ready ? Color.white : new Color(0.50f, 0.62f, 0.78f, 0.78f);
            }

            if (_toastTimer > 0f)
            {
                _toastTimer -= Time.unscaledDeltaTime;
                if (_toastTimer <= 0f) _hudToastText.text = "";
            }

            UpdateThreatIndicators(g);
        }

        // ══════════════════════════════════════════════════════════════════════
        // 5. SUB-SCREENS (Planes, Themes, Levels, Quests, Guide, Wallet, Settings)
        // ══════════════════════════════════════════════════════════════════════

        private void CloseSubScreen()
        {
            if (_subScreenPanel != null)
            {
                var bg = _subScreenPanel.GetComponent<Image>();
                if (bg != null)
                {
                    bg.color = new Color(0.03f, 0.06f, 0.14f, 0.86f);
                    bg.raycastTarget = true;
                }
                _subScreenPanel.SetActive(false);
            }
            GameOrchestrator3D.Instance?.ExitHangarPreview();
            if (GameOrchestrator3D.Instance == null || GameOrchestrator3D.Instance.State == RunState.Menu)
                _menuPanel?.SetActive(true);
            RefreshMenuLabels();
        }

        private RectTransform ClearAndOpenSubScreen(string titleText, bool showCoins = true)
        {
            for (int i = _subScreenPanel.transform.childCount - 1; i >= 0; i--)
                Destroy(_subScreenPanel.transform.GetChild(i).gameObject);

            var bg = _subScreenPanel.GetComponent<Image>();
            if (bg != null)
            {
                bg.color = new Color(0.03f, 0.06f, 0.14f, 0.86f);
                bg.raycastTarget = true;
            }
            _subScreenPanel.SetActive(true);

            var modalCard = UiStyleHelper.CreateArcadeCard(_subScreenPanel.transform, "SubModalCard", CardDark, CardRim, 42f);
            var mcRt = modalCard.GetComponent<RectTransform>();
            mcRt.anchorMin = new Vector2(0.03f, 0.03f); mcRt.anchorMax = new Vector2(0.97f, 0.97f);
            mcRt.offsetMin = Vector2.zero; mcRt.offsetMax = Vector2.zero;
            modalCard.AddComponent<PopAnimator>().Pop(0.90f, 0.22f);

            // Header bar
            var back = UiStyleHelper.CreateButton(modalCard.transform, "BackBtn", "< BACK", ArcadeRed, Color.white, 24, CloseSubScreen, 0.17f, 54f);
            var brt = back.GetComponent<RectTransform>();
            brt.anchorMin = new Vector2(0.03f, 0.915f); brt.anchorMax = new Vector2(0.24f, 0.975f);
            brt.offsetMin = Vector2.zero; brt.offsetMax = Vector2.zero;

            var title = UiStyleHelper.CreateText(modalCard.transform, "SubTitle", titleText, 36, ArcadeCyan, TextAnchor.MiddleCenter, FontStyle.Bold, true, 2.4f);
            var trt = title.GetComponent<RectTransform>();
            trt.anchorMin = new Vector2(0.25f, 0.915f); trt.anchorMax = new Vector2(showCoins ? 0.72f : 0.96f, 0.975f);
            trt.offsetMin = Vector2.zero; trt.offsetMax = Vector2.zero;

            if (showCoins)
            {
                var coinPill = UiStyleHelper.CreatePill(modalCard.transform, "SubCoins", PillGlass, ArcadeGold);
                var cprt = coinPill.GetComponent<RectTransform>();
                cprt.anchorMin = new Vector2(0.73f, 0.920f); cprt.anchorMax = new Vector2(0.97f, 0.972f);
                cprt.offsetMin = Vector2.zero; cprt.offsetMax = Vector2.zero;
                var ct = UiStyleHelper.CreateText(coinPill.transform, "Val", $"$ {GameData.TotalCoins:N0}", 24, ArcadeGold);
                UiStyleHelper.Stretch(ct.GetComponent<RectTransform>());
            }

            var content = UiStyleHelper.CreateRect(modalCard.transform, "SubContent",
                new Vector2(0.03f, 0.03f), new Vector2(0.97f, 0.895f), Vector2.zero, Vector2.zero);
            return content;
        }

        private string FormatStarBadges(int stars)
        {
            return stars switch
            {
                3 => "* * *",
                2 => "* * -",
                1 => "* - -",
                _ => "- - -"
            };
        }

        private void OpenLevelSelect()
        {
            int endLvl = Mathf.Min(LevelManager.TotalLevels, _levelPageStart + 19);
            var root = ClearAndOpenSubScreen($"LEVELS {_levelPageStart}-{endLvl}", true);
            const int cols = 4;
            const int rows = 5;

            for (int i = 0; i < 20; i++)
            {
                int lvl = _levelPageStart + i;
                if (lvl > LevelManager.TotalLevels) break;
                int row = i / cols;
                int col = i % cols;
                bool unlocked = lvl <= GameData.HighestLevelUnlocked;
                bool selected = lvl == GameData.SelectedLevel;
                int stars = GameData.GetLevelStars(lvl);

                Color tileCol = !unlocked
                    ? new Color(0.16f, 0.21f, 0.30f, 1f)
                    : (selected ? ArcadeGreen : (stars >= 3 ? ArcadeGold : ArcadeBlue));

                var btn = UiStyleHelper.CreateButton(root, $"Lvl_{lvl}", "", tileCol, Color.white, 24, () =>
                {
                    if (!unlocked) return;
                    GameData.SelectedLevel = lvl;
                    GameData.IsLevelMode = true;
                    _subScreenPanel.SetActive(false);
                    GameOrchestrator3D.Instance.StartGame(true, lvl);
                }, 0.17f, 40f);

                float padX = 0.02f;
                float cellW = (1f - padX * (cols + 1)) / cols;
                float cellH = 0.145f;
                float x0 = padX + col * (cellW + padX);
                float y1 = 0.98f - row * (cellH + 0.022f);

                var rt = btn.GetComponent<RectTransform>();
                rt.anchorMin = new Vector2(x0, y1 - cellH);
                rt.anchorMax = new Vector2(x0 + cellW, y1);
                rt.offsetMin = Vector2.zero; rt.offsetMax = Vector2.zero;

                var numTxt = UiStyleHelper.CreateText(btn.transform, "Num", $"{lvl}", 34, unlocked ? Color.white : Palette.UiTextMuted);
                var nrt = numTxt.GetComponent<RectTransform>();
                nrt.anchorMin = new Vector2(0.05f, 0.42f); nrt.anchorMax = new Vector2(0.95f, 0.94f);
                nrt.offsetMin = Vector2.zero; nrt.offsetMax = Vector2.zero;

                string badgeStr = unlocked ? FormatStarBadges(stars) : "LOCKED";
                Color badgeCol = !unlocked ? Palette.UiTextMuted : (stars > 0 ? ArcadeGold : new Color(0.85f, 0.95f, 1f, 0.85f));
                var starTxt = UiStyleHelper.CreateText(btn.transform, "Stars", badgeStr, unlocked ? 22 : 17, badgeCol, TextAnchor.MiddleCenter, FontStyle.Bold, true, 1.8f);
                var srt = starTxt.GetComponent<RectTransform>();
                srt.anchorMin = new Vector2(0.05f, 0.12f); srt.anchorMax = new Vector2(0.95f, 0.44f);
                srt.offsetMin = Vector2.zero; srt.offsetMax = Vector2.zero;
            }

            // Pagination Row
            var prev = UiStyleHelper.CreateButton(root, "Prev", "< PREV 20", ArcadeSlate, Color.white, 26, () =>
            {
                _levelPageStart = Mathf.Max(1, _levelPageStart - 20);
                OpenLevelSelect();
            });
            var prt = prev.GetComponent<RectTransform>();
            prt.anchorMin = new Vector2(0.04f, 0.02f); prt.anchorMax = new Vector2(0.46f, 0.115f);
            prt.offsetMin = Vector2.zero; prt.offsetMax = Vector2.zero;

            var next = UiStyleHelper.CreateButton(root, "Next", "NEXT 20 >", ArcadeSlate, Color.white, 26, () =>
            {
                _levelPageStart = Mathf.Min(LevelManager.TotalLevels - 19, _levelPageStart + 20);
                OpenLevelSelect();
            });
            var nrtBtn = next.GetComponent<RectTransform>();
            nrtBtn.anchorMin = new Vector2(0.54f, 0.02f); nrtBtn.anchorMax = new Vector2(0.96f, 0.115f);
            nrtBtn.offsetMin = Vector2.zero; nrtBtn.offsetMax = Vector2.zero;
        }

        private class HangarDragZone : MonoBehaviour, IDragHandler
        {
            public void OnDrag(PointerEventData eventData)
            {
                GameOrchestrator3D.Instance?.AddHangarOrbitDelta(eventData.delta.x * 0.42f);
            }
        }

        private void OpenPlaneSelect()
        {
            _hangarIndex = PlaneConfig.Planes.FindIndex(pl => pl.Id == GameData.SelectedPlane);
            if (_hangarIndex < 0) _hangarIndex = 0;
            BuildInteractiveHangar();
        }

        private void BuildInteractiveHangar()
        {
            for (int i = _subScreenPanel.transform.childCount - 1; i >= 0; i--)
                Destroy(_subScreenPanel.transform.GetChild(i).gameObject);

            // Keep canvas background transparent so the live 3D Aircraft Carrier & Fighter Jet shine above!
            var bg = _subScreenPanel.GetComponent<Image>();
            if (bg != null)
            {
                bg.color = Color.clear;
                bg.raycastTarget = false;
            }
            _menuPanel?.SetActive(false);
            _subScreenPanel.SetActive(true);

            var safeHangar = UiStyleHelper.CreateRect(_subScreenPanel.transform, "HangarSafe",
                new Vector2(0.03f, 0.02f), new Vector2(0.97f, 0.98f), Vector2.zero, Vector2.zero);

            var p = PlaneConfig.Planes[_hangarIndex];
            bool unlocked = GameData.IsPlaneUnlocked(p.Id);
            bool selected = GameData.SelectedPlane == p.Id;

            GameOrchestrator3D.Instance?.EnterHangarPreview();
            GameOrchestrator3D.Instance?.SetPreviewPlane(p.Id);

            // Minimal Top Header (Back, 3D HANGAR badge, Coin Pill)
            var back = UiStyleHelper.CreateButton(safeHangar, "BackBtn", "< BACK", ArcadeRed, Color.white, 24, CloseSubScreen, 0.17f, 54f);
            var brt = back.GetComponent<RectTransform>();
            brt.anchorMin = new Vector2(0f, 0.915f); brt.anchorMax = new Vector2(0.24f, 0.985f);
            brt.offsetMin = Vector2.zero; brt.offsetMax = Vector2.zero;

            var title = UiStyleHelper.CreateText(safeHangar, "HangarTitle", "3D HANGAR", 36, ArcadeCyan, TextAnchor.MiddleCenter, FontStyle.Bold, true, 2.6f);
            var trt = title.GetComponent<RectTransform>();
            trt.anchorMin = new Vector2(0.25f, 0.915f); trt.anchorMax = new Vector2(0.70f, 0.985f);
            trt.offsetMin = Vector2.zero; trt.offsetMax = Vector2.zero;

            var coinPill = UiStyleHelper.CreatePill(safeHangar, "HangarCoins", PillGlass, ArcadeGold);
            var cprt = coinPill.GetComponent<RectTransform>();
            cprt.anchorMin = new Vector2(0.71f, 0.922f); cprt.anchorMax = new Vector2(1f, 0.980f);
            cprt.offsetMin = Vector2.zero; cprt.offsetMax = Vector2.zero;
            var ct = UiStyleHelper.CreateText(coinPill.transform, "Val", $"$ {GameData.TotalCoins:N0}", 24, ArcadeGold);
            UiStyleHelper.Stretch(ct.GetComponent<RectTransform>());

            // Transparent Orbit Touch Zone over the 3D Carrier & Jet
            var orbitGo = new GameObject("HangarOrbitZone", typeof(RectTransform), typeof(Image), typeof(HangarDragZone));
            orbitGo.transform.SetParent(safeHangar, false);
            orbitGo.GetComponent<Image>().color = new Color(0f, 0f, 0f, 0.001f);
            var ort = orbitGo.GetComponent<RectTransform>();
            ort.anchorMin = new Vector2(0f, 0.39f); ort.anchorMax = new Vector2(1f, 0.90f);
            ort.offsetMin = Vector2.zero; ort.offsetMax = Vector2.zero;

            var dragHint = UiStyleHelper.CreateText(safeHangar, "DragHint", "< DRAG TO ROTATE JET >", 20, new Color(0.82f, 0.94f, 1f, 0.78f), TextAnchor.MiddleCenter, FontStyle.Normal, true, 1.8f);
            dragHint.raycastTarget = false;
            var dhrt = dragHint.GetComponent<RectTransform>();
            dhrt.anchorMin = new Vector2(0.15f, 0.395f); dhrt.anchorMax = new Vector2(0.85f, 0.44f);
            dhrt.offsetMin = Vector2.zero; dhrt.offsetMax = Vector2.zero;

            // Sleek Bottom Hangar Control Card (leaves top 60% clear for the 3D Jet)
            Color rimCol = selected ? ArcadeGreen : (unlocked ? p.ColorPrimary : CardRim);
            var card = UiStyleHelper.CreateArcadeCard(safeHangar, "HangarCard", CardDark, rimCol, 42f);
            var crt = card.GetComponent<RectTransform>();
            crt.anchorMin = new Vector2(0f, 0.015f); crt.anchorMax = new Vector2(1f, 0.385f);
            crt.offsetMin = Vector2.zero; crt.offsetMax = Vector2.zero;

            // Plane Emblem Circle + Name + Index Counter
            var emblem = new GameObject("Emblem", typeof(RectTransform), typeof(Image));
            emblem.transform.SetParent(card.transform, false);
            emblem.GetComponent<Image>().sprite = UiStyleHelper.GetCircleSprite(p.ColorPrimary, true);
            emblem.GetComponent<Image>().raycastTarget = false;
            var ert = emblem.GetComponent<RectTransform>();
            ert.anchorMin = new Vector2(0.04f, 0.72f); ert.anchorMax = new Vector2(0.17f, 0.93f);
            ert.offsetMin = Vector2.zero; ert.offsetMax = Vector2.zero;
            var jetGlyph = UiStyleHelper.CreateText(emblem.transform, "Glyph", p.HasGun ? "GUN" : "JET", 18, Palette.UiBgDark, TextAnchor.MiddleCenter, FontStyle.Bold, false);
            UiStyleHelper.Stretch(jetGlyph.GetComponent<RectTransform>());

            var nameTxt = UiStyleHelper.CreateText(card.transform, "Name", p.Name.ToUpperInvariant(), 34, Color.white, TextAnchor.MiddleLeft, FontStyle.Bold, true, 2.4f);
            var nrt = nameTxt.GetComponent<RectTransform>();
            nrt.anchorMin = new Vector2(0.20f, 0.77f); nrt.anchorMax = new Vector2(0.72f, 0.94f);
            nrt.offsetMin = Vector2.zero; nrt.offsetMax = Vector2.zero;

            var idxPill = UiStyleHelper.CreatePill(card.transform, "IdxPill", PillGlass, p.ColorPrimary);
            var iprt = idxPill.GetComponent<RectTransform>();
            iprt.anchorMin = new Vector2(0.74f, 0.77f); iprt.anchorMax = new Vector2(0.95f, 0.92f);
            iprt.offsetMin = Vector2.zero; iprt.offsetMax = Vector2.zero;
            var idxTxt = UiStyleHelper.CreateText(idxPill.transform, "Txt", $"{_hangarIndex + 1} / {PlaneConfig.Planes.Count}", 22, ArcadeCyan);
            UiStyleHelper.Stretch(idxTxt.GetComponent<RectTransform>());

            var spdTxt = UiStyleHelper.CreateText(card.transform, "Spd", $"SPEED {p.SpeedModifier:F2}x   |   {(p.HasGun ? "TWIN CANNONS" : "STEALTH AIRFRAME")}", 21, ArcadeCyan, TextAnchor.MiddleLeft, FontStyle.Normal, true, 1.6f);
            var sprt = spdTxt.GetComponent<RectTransform>();
            sprt.anchorMin = new Vector2(0.20f, 0.63f); sprt.anchorMax = new Vector2(0.95f, 0.77f);
            sprt.offsetMin = Vector2.zero; sprt.offsetMax = Vector2.zero;

            var abilTxt = UiStyleHelper.CreateText(card.transform, "Abil", p.AbilityDescription, 22, Palette.UiTextMuted, TextAnchor.MiddleCenter, FontStyle.Normal, true, 1.8f);
            var art = abilTxt.GetComponent<RectTransform>();
            art.anchorMin = new Vector2(0.05f, 0.36f); art.anchorMax = new Vector2(0.95f, 0.61f);
            art.offsetMin = Vector2.zero; art.offsetMax = Vector2.zero;

            // Prev / Action / Next 3D Buttons
            var prevBtn = UiStyleHelper.CreateButton(card.transform, "PrevJet", "<", ArcadeSlate, Color.white, 34, () =>
            {
                _hangarIndex = (_hangarIndex - 1 + PlaneConfig.Planes.Count) % PlaneConfig.Planes.Count;
                BuildInteractiveHangar();
            }, 0.17f, 48f);
            var pbrt = prevBtn.GetComponent<RectTransform>();
            pbrt.anchorMin = new Vector2(0.04f, 0.08f); pbrt.anchorMax = new Vector2(0.21f, 0.32f);
            pbrt.offsetMin = Vector2.zero; pbrt.offsetMax = Vector2.zero;

            string btnLbl = selected ? "EQUIPPED" : (unlocked ? "SELECT JET" : $"UNLOCK  $ {p.UnlockCost}");
            Color btnCol = selected ? ArcadeGreen : (unlocked ? ArcadeBlue : ArcadeGold);
            var actBtn = UiStyleHelper.CreateButton(card.transform, "ActionBtn", btnLbl, btnCol, Color.white, 26, () =>
            {
                if (unlocked)
                {
                    GameData.SelectedPlane = p.Id;
                }
                else if (GameData.DeductCoins(p.UnlockCost))
                {
                    GameData.UnlockPlane(p.Id);
                    GameData.SelectedPlane = p.Id;
                    SoundManager3D.Instance?.PlayPowerUp();
                }
                else
                {
                    SoundManager3D.Instance?.PlayClick();
                }
                BuildInteractiveHangar();
            }, 0.17f, 54f);
            var abrt = actBtn.GetComponent<RectTransform>();
            abrt.anchorMin = new Vector2(0.24f, 0.08f); abrt.anchorMax = new Vector2(0.76f, 0.32f);
            abrt.offsetMin = Vector2.zero; abrt.offsetMax = Vector2.zero;

            var nextBtn = UiStyleHelper.CreateButton(card.transform, "NextJet", ">", ArcadeSlate, Color.white, 34, () =>
            {
                _hangarIndex = (_hangarIndex + 1) % PlaneConfig.Planes.Count;
                BuildInteractiveHangar();
            }, 0.17f, 48f);
            var nbrt = nextBtn.GetComponent<RectTransform>();
            nbrt.anchorMin = new Vector2(0.79f, 0.08f); nbrt.anchorMax = new Vector2(0.96f, 0.32f);
            nbrt.offsetMin = Vector2.zero; nbrt.offsetMax = Vector2.zero;
        }

        private void OpenThemeSelect()
        {
            var root = ClearAndOpenSubScreen("SKY THEMES", true);
            for (int i = 0; i < ThemeConfig.Themes.Count; i++)
            {
                var t = ThemeConfig.Themes[i];
                bool unlocked = GameData.IsThemeUnlocked(t.Id);
                bool selected = GameData.SelectedTheme == t.Id;

                int row = i / 2;
                int col = i % 2;

                Color rim = selected ? ArcadeGreen : (unlocked ? ArcadeCyan : ArcadeSlate);
                var card = UiStyleHelper.CreateArcadeCard(root, $"ThemeCard_{t.Id}", t.SkyColor, rim, 38f);
                var crt = card.GetComponent<RectTransform>();
                float x0 = col == 0 ? 0.02f : 0.52f;
                float y1 = 0.96f - row * 0.31f;
                crt.anchorMin = new Vector2(x0, y1 - 0.28f);
                crt.anchorMax = new Vector2(x0 + 0.46f, y1);
                crt.offsetMin = Vector2.zero; crt.offsetMax = Vector2.zero;

                var titleTxt = UiStyleHelper.CreateText(card.transform, "Name", t.Name.ToUpperInvariant(), 32, Color.white, TextAnchor.MiddleCenter, FontStyle.Bold, true, 2.6f);
                var trt = titleTxt.GetComponent<RectTransform>();
                trt.anchorMin = new Vector2(0.06f, 0.56f); trt.anchorMax = new Vector2(0.94f, 0.88f);
                trt.offsetMin = Vector2.zero; trt.offsetMax = Vector2.zero;

                string status = selected ? "ACTIVE" : (unlocked ? "SELECT" : $"BUY {t.UnlockCost}");
                Color bCol = selected ? ArcadeGreen : (unlocked ? ArcadeBlue : ArcadeGold);
                Color txtCol = Color.white;

                var btn = UiStyleHelper.CreateButton(card.transform, "Btn", status, bCol, txtCol, 24, () =>
                {
                    if (unlocked) GameData.SelectedTheme = t.Id;
                    else if (GameData.DeductCoins(t.UnlockCost))
                    {
                        GameData.UnlockTheme(t.Id);
                        GameData.SelectedTheme = t.Id;
                        SoundManager3D.Instance?.PlayPowerUp();
                    }
                    OpenThemeSelect();
                }, 0.17f, 54f);
                var brt = btn.GetComponent<RectTransform>();
                brt.anchorMin = new Vector2(0.10f, 0.12f); brt.anchorMax = new Vector2(0.90f, 0.42f);
                brt.offsetMin = Vector2.zero; brt.offsetMax = Vector2.zero;
            }
        }

        private void OpenDailyChallenges()
        {
            var root = ClearAndOpenSubScreen("DAILY QUESTS", true);
            var list = GameData.GetTodayChallenges();
            for (int i = 0; i < list.Count; i++)
            {
                var ch = list[i];
                Color rim = ch.IsCompleted ? ArcadeGreen : ArcadeCyan;
                Color bg = ch.IsCompleted ? new Color(0.08f, 0.25f, 0.16f, 0.96f) : new Color(0.10f, 0.18f, 0.34f, 0.96f);

                var card = UiStyleHelper.CreateArcadeCard(root, $"Quest_{i}", bg, rim, 36f);
                var rt = card.GetComponent<RectTransform>();
                float y1 = 0.94f - i * 0.26f;
                rt.anchorMin = new Vector2(0.03f, y1 - 0.22f); rt.anchorMax = new Vector2(0.97f, y1);
                rt.offsetMin = Vector2.zero; rt.offsetMax = Vector2.zero;

                var desc = UiStyleHelper.CreateText(card.transform, "Desc", ch.Description.ToUpperInvariant(), 28, Color.white, TextAnchor.MiddleLeft);
                var drt = desc.GetComponent<RectTransform>();
                drt.anchorMin = new Vector2(0.05f, 0.56f); drt.anchorMax = new Vector2(0.72f, 0.90f);
                drt.offsetMin = Vector2.zero; drt.offsetMax = Vector2.zero;

                var rew = UiStyleHelper.CreateText(card.transform, "Rew", ch.IsCompleted ? "DONE!" : $"+{ch.RewardStars} $", 26, ch.IsCompleted ? ArcadeGreen : ArcadeGold, TextAnchor.MiddleRight);
                var rrt = rew.GetComponent<RectTransform>();
                rrt.anchorMin = new Vector2(0.70f, 0.56f); rrt.anchorMax = new Vector2(0.95f, 0.90f);
                rrt.offsetMin = Vector2.zero; rrt.offsetMax = Vector2.zero;

                // Progress Bar
                var track = UiStyleHelper.CreatePill(card.transform, "Track", new Color(0.04f, 0.08f, 0.16f, 0.85f), ArcadeSlate);
                var trt = track.GetComponent<RectTransform>();
                trt.anchorMin = new Vector2(0.05f, 0.16f); trt.anchorMax = new Vector2(0.95f, 0.44f);
                trt.offsetMin = Vector2.zero; trt.offsetMax = Vector2.zero;

                var fill = new GameObject("Fill", typeof(RectTransform), typeof(Image));
                fill.transform.SetParent(track.transform, false);
                var fImg = fill.GetComponent<Image>();
                fImg.sprite = UiStyleHelper.GetPillSprite(ch.IsCompleted ? ArcadeGreen : ArcadeCyan, Color.clear);
                fImg.type = Image.Type.Filled;
                fImg.fillMethod = Image.FillMethod.Horizontal;
                fImg.fillAmount = Mathf.Clamp01((float)ch.Progress / Mathf.Max(1, ch.Target));
                UiStyleHelper.Stretch(fill.GetComponent<RectTransform>(), 4f, 4f);

                var progTxt = UiStyleHelper.CreateText(track.transform, "Prog", $"{ch.Progress} / {ch.Target}", 22, Color.white);
                UiStyleHelper.Stretch(progTxt.GetComponent<RectTransform>());
            }
        }

        private void OpenMissileGuide()
        {
            var root = ClearAndOpenSubScreen("THREAT GUIDE", false);
            var entries = new (string title, string desc, Color col)[]
            {
                ("HOMING MISSILE", "Tracks your fighter and ramps speed. Sharp turns break lock!", Palette.MissileRed),
                ("STRAIGHT ROCKET", "High-speed unguided rocket. Sidestep early!", Palette.MissileStraight),
                ("BOUNCING MISSILE", "Ricochets off arena edges for surprise angles.", Palette.MissileBouncing),
                ("CLUSTER WARHEAD", "Splits into 3 mini-missiles when destroyed!", Palette.MissileCluster),
                ("STEALTH SEEKER", "Periodically cloaks invisible — watch its trail.", Palette.MissileStealth),
                ("TITAN BOSS", "5 HP armored interceptor. Destroy it to unlock Extraction!", Palette.BossCrimson)
            };

            for (int i = 0; i < entries.Length; i++)
            {
                var e = entries[i];
                var card = UiStyleHelper.CreateArcadeCard(root, $"Threat_{i}", new Color(0.09f, 0.15f, 0.28f, 0.95f), e.col, 34f);
                var rt = card.GetComponent<RectTransform>();
                float y1 = 0.97f - i * 0.155f;
                rt.anchorMin = new Vector2(0.03f, y1 - 0.135f); rt.anchorMax = new Vector2(0.97f, y1);
                rt.offsetMin = Vector2.zero; rt.offsetMax = Vector2.zero;

                var dot = new GameObject("Dot", typeof(RectTransform), typeof(Image));
                dot.transform.SetParent(card.transform, false);
                dot.GetComponent<Image>().sprite = UiStyleHelper.GetCircleSprite(e.col, true);
                var drt = dot.GetComponent<RectTransform>();
                drt.anchorMin = new Vector2(0.03f, 0.22f); drt.anchorMax = new Vector2(0.13f, 0.78f);
                drt.offsetMin = Vector2.zero; drt.offsetMax = Vector2.zero;

                var t1 = UiStyleHelper.CreateText(card.transform, "Name", e.title, 26, e.col, TextAnchor.MiddleLeft);
                var t1Rt = t1.GetComponent<RectTransform>();
                t1Rt.anchorMin = new Vector2(0.16f, 0.54f); t1Rt.anchorMax = new Vector2(0.95f, 0.90f);
                t1Rt.offsetMin = Vector2.zero; t1Rt.offsetMax = Vector2.zero;

                var t2 = UiStyleHelper.CreateText(card.transform, "Desc", e.desc, 21, Color.white, TextAnchor.MiddleLeft, FontStyle.Normal, true, 1.5f);
                var t2Rt = t2.GetComponent<RectTransform>();
                t2Rt.anchorMin = new Vector2(0.16f, 0.12f); t2Rt.anchorMax = new Vector2(0.95f, 0.54f);
                t2Rt.offsetMin = Vector2.zero; t2Rt.offsetMax = Vector2.zero;
            }
        }

        private void OpenWallet()
        {
            var root = ClearAndOpenSubScreen("WALLET", true);
            float rupees = (float)GameData.TotalCoins / Constants.CoinsPerRupee;

            var card = UiStyleHelper.CreateArcadeCard(root, "WalletCard", new Color(0.09f, 0.16f, 0.30f, 0.96f), ArcadeGold, 38f);
            var crt = card.GetComponent<RectTransform>();
            crt.anchorMin = new Vector2(0.05f, 0.44f); crt.anchorMax = new Vector2(0.95f, 0.92f);
            crt.offsetMin = Vector2.zero; crt.offsetMax = Vector2.zero;

            string info = $"PLAYER ID: {GameData.PlayerId}\n\nTOTAL COINS: {GameData.TotalCoins:N0}\nCASH VALUE: Rs. {rupees:F2}\n\nMIN WITHDRAWAL: {Constants.MinWithdrawCoins:N0} Coins (Rs. {Constants.MinWithdrawRupees})\n1 Star Collected = 1 Coin";
            var txt = UiStyleHelper.CreateText(card.transform, "WalletInfo", info, 26, ArcadeGold, TextAnchor.MiddleCenter);
            UiStyleHelper.Stretch(txt.GetComponent<RectTransform>(), 20f, 16f);

            var bonusBtn = UiStyleHelper.CreateButton(root, "ClaimBonus", $"+{Constants.RewardAdCoins} DAILY BONUS COINS", ArcadeGreen, Color.white, 28, () =>
            {
                GameData.AddCoins(Constants.RewardAdCoins);
                SoundManager3D.Instance?.PlayPowerUp();
                OpenWallet();
            }, 0.18f, 56f);
            var brt = bonusBtn.GetComponent<RectTransform>();
            brt.anchorMin = new Vector2(0.10f, 0.24f); brt.anchorMax = new Vector2(0.90f, 0.37f);
            brt.offsetMin = Vector2.zero; brt.offsetMax = Vector2.zero;
        }

        private void OpenSettings()
        {
            var root = ClearAndOpenSubScreen("SETTINGS", false);
            string ctrlName = GameData.ControlType switch { 0 => "JOYSTICK", 1 => "TOUCH DRAG", _ => "L/R BUTTONS" };

            AddSettingsRow(root, 0, $"CONTROLS: {ctrlName}", ArcadeBlue, () =>
            {
                GameData.ControlType = (GameData.ControlType + 1) % 3;
                OpenSettings();
            });

            AddSettingsRow(root, 1, $"SOUND: {(GameData.SoundEnabled ? "ON" : "OFF")}", GameData.SoundEnabled ? ArcadeGreen : ArcadeSlate, () =>
            {
                GameData.SoundEnabled = !GameData.SoundEnabled;
                OpenSettings();
            });

            AddSettingsRow(root, 2, $"DIFFICULTY: {(GameData.HardMode ? "HARD" : "NORMAL")}", GameData.HardMode ? ArcadeRed : ArcadeCyan, () =>
            {
                GameData.HardMode = !GameData.HardMode;
                OpenSettings();
            });

            AddSettingsRow(root, 3, $"COLORBLIND MODE: {(GameData.ColorblindMode ? "ON" : "OFF")}", GameData.ColorblindMode ? ArcadePurple : ArcadeSlate, () =>
            {
                GameData.ColorblindMode = !GameData.ColorblindMode;
                OpenSettings();
            });

            float shakeVal = GameOrchestrator3D.Instance?.CameraRig != null
                ? GameOrchestrator3D.Instance.CameraRig.ShakeStrength
                : PlayerPrefs.GetFloat("ae_shake_strength", 1f);
            string shakeLbl = shakeVal > 0.75f ? "100%" : (shakeVal > 0.25f ? "50%" : "OFF");
            AddSettingsRow(root, 4, $"SCREEN SHAKE: {shakeLbl}", shakeVal > 0.1f ? ArcadeOrange : ArcadeSlate, () =>
            {
                float next = shakeVal > 0.75f ? 0.5f : (shakeVal > 0.25f ? 0f : 1f);
                if (GameOrchestrator3D.Instance?.CameraRig != null)
                    GameOrchestrator3D.Instance.CameraRig.SetShakeStrength(next);
                else
                {
                    PlayerPrefs.SetFloat("ae_shake_strength", next);
                    PlayerPrefs.Save();
                }
                OpenSettings();
            });
        }

        private void AddSettingsRow(Transform parent, int index, string label, Color color, UnityEngine.Events.UnityAction onClick)
        {
            var btn = UiStyleHelper.CreateButton(parent, $"Set_{index}", label, color, Color.white, 28, onClick, 0.17f, 56f);
            var rt = btn.GetComponent<RectTransform>();
            float y1 = 0.92f - index * 0.155f;
            rt.anchorMin = new Vector2(0.08f, y1 - 0.12f);
            rt.anchorMax = new Vector2(0.92f, y1);
            rt.offsetMin = Vector2.zero;
            rt.offsetMax = Vector2.zero;
        }
    }
}
