using System.Collections;
using System.Collections.Generic;
using AirEscape.Data;
using AirEscape.Entities;
using AirEscape.Level;
using UnityEngine;

namespace AirEscape.Engine
{
    public enum RunState
    {
        Menu,
        Running,
        Paused,
        Won,
        Lost
    }

    /// <summary>
    /// Central 3D gameplay orchestrator for AirEscape.
    /// Owns run state, entity spawning, level generation, collisions, and win/lose transitions.
    /// </summary>
    public class GameOrchestrator3D : MonoBehaviour
    {
        public static GameOrchestrator3D Instance { get; private set; }

        public RunState State { get; private set; } = RunState.Menu;
        public PlayerController3D Player { get; private set; }
        public LevelConfig ActiveLevel { get; private set; }
        public bool IsLevelMode { get; private set; }
        public bool IsHardMode { get; private set; }

        // Live Run Stats
        public int Score { get; private set; }
        public int StarsCollected { get; private set; }
        public float SurvivalTime { get; private set; }
        public float LevelProgress { get; private set; }
        public int CurrentWave { get; private set; } = 1;
        public float WaveProgress { get; private set; }
        public int StarStreak { get; private set; }
        public int MissilesDestroyed { get; private set; }
        public int ShieldsCollected { get; private set; }
        public bool PlayerHitTaken { get; private set; }
        public float ActiveWindForceX { get; private set; }
        public bool LastRunWasNewBest { get; private set; }
        public int LastRunCoinsEarned { get; private set; }
        public bool BossAlive => _bosses.Exists(b => b != null && b.IsAlive);
        public BossMissile3D ActiveBoss => _bosses.Find(b => b != null && b.IsAlive);
        public IReadOnlyList<Missile3D> ActiveMissiles => _missiles;
        public GameCamera3D CameraRig => _camera;

        public System.Action<RunState> OnStateChanged;
        public System.Action<string> OnToastMessage;
        public System.Action<int, string> OnWaveChanged;
        public System.Action<Vector3, string, Color> OnFloatingPopup;
        public System.Action<int, bool> OnScorePopped;

        private const float EndlessWaveDuration = 22f;
        private const float TakeoffDuration = 0.85f;
        private int _hitStopId;
        private Transform _menuShowcaseJet;
        private Transform _carrierRoot;
        private float _menuShowcaseTime;
        private bool _isHangarPreview;
        private float _takeoffTimer;
        private int _baitStreak;

        private GameCamera3D _camera;
        private BiomeEnvironment3D _environment;
        private VfxManager3D _vfx;
        private Transform _worldRoot;

        private readonly List<Missile3D> _missiles = new();
        private readonly List<BossMissile3D> _bosses = new();
        private readonly List<Star3D> _stars = new();
        private readonly List<PowerUp3D> _powerUps = new();
        private readonly List<PlayerBullet3D> _bullets = new();

        private CorridorWall3D _corridor;
        private FinishLine3D _finishLine;
        private readonly List<AirMine3D> _airMines = new();
        private readonly List<LaserGate3D> _laserGates = new();
        private readonly List<RotatingLaser3D> _rotatingLasers = new();
        private readonly List<WallTurret3D> _wallTurrets = new();
        private readonly List<TurretShot3D> _turretShots = new();
        private readonly List<WindZone3D> _windZones = new();
        private readonly List<LightningHazard3D> _lightning = new();

        private float _missileSpawnTimer;
        private float _currentMissileInterval;
        private float _starSpawnTimer;
        private float _powerUpSpawnTimer;
        private float _scoreAccum;
        private float _bossSpawnTimer;
        private float _nextBossTime;
        private float _hitInvulnTimer;
        private float _wallHitCooldown;
        private int _spawnCount;
        private bool _levelBossSpawned;
        private bool _levelBossDefeated;
        private int _missileDestroyStreak;

        private Vector2 _virtualInput;
        public void SetTouchInput(Vector2 dir) => _virtualInput = dir;

        private void Awake()
        {
            if (Instance != null && Instance != this) { Destroy(gameObject); return; }
            Instance = this;

            if (FindFirstObjectByType<SoundManager3D>() == null)
                new GameObject("SoundManager3D").AddComponent<SoundManager3D>();

            _camera = Camera.main != null ? Camera.main.GetComponent<GameCamera3D>() : null;
            if (_camera == null && Camera.main != null)
                _camera = Camera.main.gameObject.AddComponent<GameCamera3D>();

            _environment = new GameObject("BiomeEnvironment3D").AddComponent<BiomeEnvironment3D>();
            _vfx = new GameObject("VfxManager3D").AddComponent<VfxManager3D>();
            _worldRoot = new GameObject("WorldRoot").transform;

            EnterMenu();
        }

        public void EnterMenu()
        {
            _hitStopId++;
            Time.timeScale = 1f;
            ClearWorld();
            State = RunState.Menu;
            _isHangarPreview = false;
            var theme = ThemeConfig.GetById(GameData.SelectedTheme);
            _environment.SetupSceneLook(theme, null);

            // Live 3D Aircraft Carrier Deck + Hero Fighter Jet on the catapult turntable
            _carrierRoot = Visuals.VisualFactory3D.BuildCarrierDeckVisual(_worldRoot);
            BuildShowcaseJet(GameData.SelectedPlane);
            _menuShowcaseTime = 0f;

            if (_camera != null)
            {
                _camera.SetMode(CameraMode.MenuCarrier);
                _camera.SnapTo(Vector3.zero);
                _camera.TickMenuCarrier(0.016f, Vector3.zero);
            }
            OnStateChanged?.Invoke(State);
        }

        public void EnterHangarPreview()
        {
            if (State != RunState.Menu) return;
            _isHangarPreview = true;
            SetPreviewPlane(GameData.SelectedPlane);
            _camera?.SetMode(CameraMode.HangarOrbit);
        }

        public void ExitHangarPreview()
        {
            _isHangarPreview = false;
            if (State == RunState.Menu)
            {
                SetPreviewPlane(GameData.SelectedPlane);
                _camera?.SetMode(CameraMode.MenuCarrier);
            }
        }

        public void SetPreviewPlane(int planeId)
        {
            if (State != RunState.Menu) return;
            BuildShowcaseJet(planeId);
        }

        public void AddHangarOrbitDelta(float deltaYaw)
        {
            _camera?.OrbitDelta(deltaYaw);
        }

        public void TriggerPlayerBarrelRoll(int dir = 0)
        {
            if (State == RunState.Running && Player != null && Player.IsAlive && _takeoffTimer <= 0f)
                Player.TriggerBarrelRoll(dir);
        }

        private void BuildShowcaseJet(int planeId)
        {
            if (_menuShowcaseJet != null) Destroy(_menuShowcaseJet.gameObject);
            var showcaseGo = new GameObject("MenuShowcaseJet");
            showcaseGo.transform.SetParent(_worldRoot, false);
            Visuals.VisualFactory3D.BuildPlaneVisual(showcaseGo.transform, PlaneConfig.GetById(planeId));
            showcaseGo.transform.localScale = Vector3.one * 1.15f;
            showcaseGo.transform.position = new Vector3(0f, 0.05f, 0f);
            _menuShowcaseJet = showcaseGo.transform;
        }

        public void StartGame(bool levelMode, int levelNumber = 1)
        {
            _hitStopId++;
            Time.timeScale = 1f;
            ClearWorld();

            IsLevelMode = levelMode;
            IsHardMode = GameData.HardMode;
            ActiveLevel = levelMode ? LevelManager.GetLevel(levelNumber) : null;
            _isHangarPreview = false;

            var theme = ThemeConfig.GetById(ActiveLevel != null ? ActiveLevel.ThemeId : GameData.SelectedTheme);
            _environment.SetupSceneLook(theme, ActiveLevel?.Biome);

            // Carrier deck at start runway for seamless catapult takeoff!
            _carrierRoot = Visuals.VisualFactory3D.BuildCarrierDeckVisual(_worldRoot);

            // Spawn Player on catapult deck
            var playerGo = new GameObject("Player3D");
            playerGo.transform.SetParent(_worldRoot, false);
            Player = playerGo.AddComponent<PlayerController3D>();
            Player.Initialize(PlaneConfig.GetById(GameData.SelectedPlane));
            Player.transform.position = new Vector3(0f, 0.05f, 0f);
            Player.OnFireBullet = SpawnPlayerBullet;
            Player.OnShieldRegenerated = () => OnToastMessage?.Invoke("SHIELD REGENERATED!");
            Player.OnBarrelRoll = pos =>
            {
                _vfx?.SpawnRingBurst(pos, Palette.UiAccentCyan, 5.2f, 0.36f, 90f);
                _camera?.AddTrauma(0.18f, 3.0f);
                SoundManager3D.Instance?.PlayBarrelRoll();
            };

            // Reset stats
            Score = 0;
            StarsCollected = 0;
            SurvivalTime = 0f;
            LevelProgress = 0f;
            CurrentWave = 1;
            WaveProgress = 0f;
            StarStreak = 0;
            MissilesDestroyed = 0;
            ShieldsCollected = 0;
            PlayerHitTaken = false;
            ActiveWindForceX = 0f;
            LastRunWasNewBest = false;
            LastRunCoinsEarned = 0;
            _scoreAccum = 0f;
            _hitInvulnTimer = 0f;
            _wallHitCooldown = 0f;
            _spawnCount = 0;
            _levelBossSpawned = false;
            _levelBossDefeated = false;
            _missileDestroyStreak = 0;
            _baitStreak = 0;
            _takeoffTimer = TakeoffDuration;

            _currentMissileInterval = ActiveLevel != null ? ActiveLevel.MissileSpawnInterval : Constants.MissileSpawnInitial;
            if (IsHardMode && ActiveLevel == null) _currentMissileInterval /= Constants.HardModeSpawnMultiplier;
            _missileSpawnTimer = 1.9f;
            _starSpawnTimer = 0.6f;
            _powerUpSpawnTimer = 6.0f;
            _bossSpawnTimer = 0f;
            _nextBossTime = Random.Range(Constants.BossSpawnIntervalMin, Constants.BossSpawnIntervalMax);

            if (ActiveLevel != null) BuildLevelEntities(ActiveLevel);

            if (_camera != null)
            {
                _camera.SetMode(CameraMode.TakeoffTransition);
                _camera.TickTakeoff(0.016f, 0f, Player.transform.position);
            }

            State = RunState.Running;
            OnStateChanged?.Invoke(State);
            OnWaveChanged?.Invoke(1, ActiveLevel != null ? ActiveLevel.ArchetypeBadge : "CARRIER LAUNCH");
        }

        public void TogglePause()
        {
            if (State == RunState.Running)
            {
                _hitStopId++;
                Time.timeScale = 1f;
                State = RunState.Paused;
                OnStateChanged?.Invoke(State);
            }
            else if (State == RunState.Paused)
            {
                Time.timeScale = 1f;
                State = RunState.Running;
                OnStateChanged?.Invoke(State);
            }
        }

        private void TriggerHitStop(float duration, float slowScale = 0.06f)
        {
            StartCoroutine(HitStopRoutine(duration, slowScale));
        }

        private IEnumerator HitStopRoutine(float duration, float slowScale)
        {
            int myId = ++_hitStopId;
            Time.timeScale = slowScale;
            yield return new WaitForSecondsRealtime(duration);
            if (myId == _hitStopId)
                Time.timeScale = 1f;
        }

        private string GetWaveSubtitle(int wave)
        {
            if (ActiveLevel != null)
            {
                return wave switch
                {
                    1 => ActiveLevel.ArchetypeBadge,
                    2 => "INCOMING SQUADRON!",
                    _ => ActiveLevel.HasBoss ? "TITAN BOSS WAVE!" : "FINAL APPROACH!"
                };
            }

            return wave switch
            {
                1 => "SKY PATROL",
                2 => "INCOMING!",
                3 => "INTERCEPTORS!",
                4 => "CLUSTER STORM!",
                5 => "ACE SQUADRON!",
                _ => "OVERDRIVE!"
            };
        }

        private void BuildLevelEntities(LevelConfig cfg)
        {
            _corridor = new GameObject("CorridorWall3D").AddComponent<CorridorWall3D>();
            _corridor.transform.SetParent(_worldRoot, false);
            _corridor.Initialize(cfg);

            _finishLine = new GameObject("FinishLine3D").AddComponent<FinishLine3D>();
            _finishLine.transform.SetParent(_worldRoot, false);
            _finishLine.Initialize(cfg.TargetDistance, cfg.CorridorWidth, cfg.HasBoss);

            Color laserCol = cfg.Biome != null ? cfg.Biome.LaserColor : Palette.MissileRed;

            // Laser Gates
            for (int i = 0; i < cfg.LaserGatesCount; i++)
            {
                float frac = (i + 1f) / (cfg.LaserGatesCount + 1f);
                float z = cfg.TargetDistance * Mathf.Lerp(0.12f, 0.88f, frac);
                float lx = _corridor.GetLeftX(z);
                float rx = _corridor.GetRightX(z);
                var mode = cfg.Archetype == LevelArchetype.SlalomGates
                    ? (i % 2 == 0 ? LaserGateMode.StaticGap : LaserGateMode.SlidingGap)
                    : (LaserGateMode)(i % 4);

                var gate = new GameObject($"LaserGate_{i}").AddComponent<LaserGate3D>();
                gate.transform.SetParent(_worldRoot, false);
                gate.Initialize(z, lx, rx, mode, laserCol, (i % 3) * 0.3f + 0.2f, i * 0.8f);
                _laserGates.Add(gate);
            }

            // Air Mines
            for (int i = 0; i < cfg.AirMinesCount; i++)
            {
                float z = Random.Range(25f, cfg.TargetDistance - 25f);
                float cx = _corridor.GetCenterX(z);
                float halfW = _corridor.HalfWidth * 0.78f;
                var mine = new GameObject($"AirMine_{i}").AddComponent<AirMine3D>();
                mine.transform.SetParent(_worldRoot, false);
                mine.Initialize(new Vector3(cx + Random.Range(-halfW, halfW), 0f, z));
                _airMines.Add(mine);
            }

            // Orbiting Mine Formations
            for (int f = 0; f < cfg.MineFormationsCount; f++)
            {
                float z = cfg.TargetDistance * ((f + 1f) / (cfg.MineFormationsCount + 1f));
                Vector3 center = new Vector3(_corridor.GetCenterX(z), 0f, z);
                float orbitR = Mathf.Min(9f, _corridor.HalfWidth * 0.35f);
                for (int m = 0; m < 4; m++)
                {
                    var mine = new GameObject($"RingMine_{f}_{m}").AddComponent<AirMine3D>();
                    mine.transform.SetParent(_worldRoot, false);
                    mine.Initialize(center, true, center, orbitR, (f % 2 == 0 ? 1.2f : -1.2f), m * Mathf.PI * 0.5f);
                    _airMines.Add(mine);
                }
            }

            // Rotating Lasers
            for (int i = 0; i < cfg.RotatingLasersCount; i++)
            {
                float z = cfg.TargetDistance * Mathf.Lerp(0.18f, 0.85f, (i + 1f) / (cfg.RotatingLasersCount + 1f));
                Vector3 center = new Vector3(_corridor.GetCenterX(z) + Random.Range(-8f, 8f), 0f, z);
                var rl = new GameObject($"RotatingLaser_{i}").AddComponent<RotatingLaser3D>();
                rl.transform.SetParent(_worldRoot, false);
                rl.Initialize(center, 12f, i % 2 == 0 ? 2 : 3, (i % 2 == 0 ? 1.15f : -1.15f), i * 0.7f, laserCol);
                _rotatingLasers.Add(rl);
            }

            // Wall Turrets
            for (int i = 0; i < cfg.WallTurretsCount; i++)
            {
                float z = cfg.TargetDistance * Mathf.Lerp(0.15f, 0.88f, (i + 1f) / (cfg.WallTurretsCount + 1f));
                bool left = i % 2 == 0;
                float x = left ? _corridor.GetLeftX(z) + 1.5f : _corridor.GetRightX(z) - 1.5f;
                var turret = new GameObject($"WallTurret_{i}").AddComponent<WallTurret3D>();
                turret.transform.SetParent(_worldRoot, false);
                turret.Initialize(new Vector3(x, 0f, z), left);
                _wallTurrets.Add(turret);
            }

            // Wind Zones
            if (cfg.HasWindZones)
            {
                int windCount = 3;
                for (int i = 0; i < windCount; i++)
                {
                    float zBack = cfg.TargetDistance * (0.2f + i * 0.25f);
                    float zFront = zBack + 24f;
                    float cx = _corridor.GetCenterX((zBack + zFront) * 0.5f);
                    var wz = new GameObject($"WindZone_{i}").AddComponent<WindZone3D>();
                    wz.transform.SetParent(_worldRoot, false);
                    wz.Initialize(zBack, zFront, cx, cfg.CorridorWidth, (i % 2 == 0 ? 1f : -1f) * 6.5f);
                    _windZones.Add(wz);
                }
            }

            // Lightning Storms
            if (cfg.HasStorms)
            {
                int stormCount = 4;
                for (int i = 0; i < stormCount; i++)
                {
                    float z = cfg.TargetDistance * (0.18f + i * 0.2f);
                    float lx = _corridor.GetLeftX(z);
                    float rx = _corridor.GetRightX(z);
                    var lh = new GameObject($"Lightning_{i}").AddComponent<LightningHazard3D>();
                    lh.transform.SetParent(_worldRoot, false);
                    lh.Initialize(new Vector3(lx, 0f, z), new Vector3(rx, 0f, z + Random.Range(-6f, 6f)));
                    _lightning.Add(lh);
                }
            }
        }

        private void Update()
        {
            if (State == RunState.Menu && _menuShowcaseJet != null)
            {
                float mdt = Mathf.Min(Time.unscaledDeltaTime, 0.05f);
                _menuShowcaseTime += mdt;
                Vector3 idlePos = new Vector3(0f, 0.05f + Mathf.Sin(_menuShowcaseTime * 1.9f) * 0.05f, 0f);
                _menuShowcaseJet.position = idlePos;
                _menuShowcaseJet.rotation = Quaternion.Euler(-2.5f + Mathf.Sin(_menuShowcaseTime * 1.2f) * 1.2f, 0f, Mathf.Sin(_menuShowcaseTime * 0.9f) * 2.2f);
                if (_isHangarPreview)
                    _camera?.TickHangarOrbit(mdt, idlePos);
                else
                    _camera?.TickMenuCarrier(mdt, idlePos);
                _environment?.UpdateScenery(idlePos);
                _vfx?.Tick(mdt);
                SoundManager3D.Instance?.UpdateFlightAudio(false, 0f, 0f, false);
                return;
            }

            if (State != RunState.Running || Player == null || !Player.IsAlive)
            {
                SoundManager3D.Instance?.UpdateFlightAudio(false, 0f, 0f, false);
                return;
            }

            float dt = Mathf.Min(Time.deltaTime, 0.05f);

            // Carrier Catapult Takeoff Transition (~0.85s) before combat starts
            if (_takeoffTimer > 0f)
            {
                _takeoffTimer = Mathf.Max(0f, _takeoffTimer - dt);
                float u = 1f - (_takeoffTimer / TakeoffDuration);
                float ease = u * u;
                float prevZ = Player.transform.position.z;
                float targetZ = ease * 24f;
                Player.InputDirection = new Vector2(0f, 1f);
                Player.transform.position = new Vector3(0f, Mathf.Lerp(0.05f, 0f, ease) + Mathf.Sin(u * Mathf.PI) * 0.45f, targetZ);
                Player.transform.rotation = Quaternion.Euler(Mathf.Lerp(-2f, -9f, Mathf.Sin(u * Mathf.PI)), 0f, 0f);
                if (prevZ < 14f && targetZ >= 14f)
                {
                    _vfx?.SpawnRingBurst(Player.transform.position, Palette.UiAccentCyan, 6.2f, 0.40f, 90f);
                    _camera?.AddTrauma(0.24f, 4.0f);
                }
                _camera?.TickTakeoff(dt, u, Player.transform.position);
                _environment?.UpdateScenery(Player.transform.position);
                _vfx?.Tick(dt);
                SoundManager3D.Instance?.UpdateFlightAudio(true, u * 0.85f, 0f, true);

                if (_takeoffTimer <= 0f)
                {
                    _camera?.SetMode(CameraMode.GameplayChase);
                    OnToastMessage?.Invoke("AIRBORNE! DODGE & BAIT MISSILES!");
                }
                return;
            }

            SurvivalTime += dt;
            if (_hitInvulnTimer > 0f) _hitInvulnTimer -= dt;
            if (_wallHitCooldown > 0f) _wallHitCooldown -= dt;

            if (Input.GetKeyDown(KeyCode.Space) || Input.GetKeyDown(KeyCode.LeftShift) || Input.GetKeyDown(KeyCode.RightShift))
                TriggerPlayerBarrelRoll(0);

            // Combine keyboard (WASD / Arrows) + on-screen touch/joystick input
            Vector2 kb = new Vector2(Input.GetAxisRaw("Horizontal"), Input.GetAxisRaw("Vertical"));
            Vector2 input = kb.sqrMagnitude > 0.01f ? kb.normalized : _virtualInput;
            Player.InputDirection = input;

            // Wind check
            ActiveWindForceX = 0f;
            foreach (var wz in _windZones)
            {
                if (wz != null && wz.IsAlive && wz.ContainsZ(Player.transform.position.z))
                {
                    ActiveWindForceX = wz.ForceX;
                    break;
                }
            }
            Player.ExternalWindForceX = ActiveWindForceX;
            Player.Tick(dt);

            // Corridor bounds clamp & wall damage
            if (_corridor != null)
            {
                Vector3 p = Player.transform.position;
                float lx = _corridor.GetLeftX(p.z) + Player.Radius;
                float rx = _corridor.GetRightX(p.z) - Player.Radius;
                if (p.x < lx || p.x > rx)
                {
                    p.x = Mathf.Clamp(p.x, lx, rx);
                    Player.transform.position = p;
                    if (_wallHitCooldown <= 0f)
                    {
                        _wallHitCooldown = 0.7f;
                        HandlePlayerHit("CORRIDOR WALL");
                        if (State != RunState.Running) return;
                    }
                }
            }

            // Level progress, Waves & Boss trigger
            if (ActiveLevel != null)
            {
                LevelProgress = Mathf.Clamp01(Player.transform.position.z / ActiveLevel.TargetDistance);
                int targetWave = LevelProgress >= 0.70f ? 3 : (LevelProgress >= 0.35f ? 2 : 1);
                WaveProgress = LevelProgress;
                if (targetWave > CurrentWave)
                {
                    CurrentWave = targetWave;
                    _environment?.SetWaveMood(CurrentWave);
                    _vfx?.SpawnRingBurst(Player.transform.position, Palette.UiAccentCyan, 6.5f, 0.45f);
                    _camera?.AddTrauma(0.28f, 2.5f);
                    SoundManager3D.Instance?.PlayPowerUp();
                    OnWaveChanged?.Invoke(CurrentWave, GetWaveSubtitle(CurrentWave));
                }

                if (ActiveLevel.HasBoss && !_levelBossSpawned && LevelProgress >= 0.65f)
                {
                    _levelBossSpawned = true;
                    SpawnBoss();
                    _camera?.AddTrauma(0.45f, 3.5f);
                    OnToastMessage?.Invoke("WARNING: TITAN BOSS INCOMING!");
                }
                if (_finishLine != null && _finishLine.HasPlayerReached(Player.transform.position))
                {
                    WinLevel();
                    return;
                }
            }
            else
            {
                // Endless Wave escalation every EndlessWaveDuration seconds
                int targetWave = 1 + Mathf.FloorToInt(SurvivalTime / EndlessWaveDuration);
                WaveProgress = (SurvivalTime % EndlessWaveDuration) / EndlessWaveDuration;
                if (targetWave > CurrentWave)
                {
                    CurrentWave = targetWave;
                    AddScore(50);
                    _environment?.SetWaveMood(CurrentWave);
                    _vfx?.SpawnRingBurst(Player.transform.position, Palette.UiAccentCyan, 7.0f, 0.48f);
                    _camera?.AddTrauma(0.32f, 3.0f);
                    SoundManager3D.Instance?.PlayPowerUp();
                    OnWaveChanged?.Invoke(CurrentWave, GetWaveSubtitle(CurrentWave));
                    OnFloatingPopup?.Invoke(Player.transform.position, $"WAVE {CurrentWave}  +50!", Palette.UiAccentCyan);
                }

                // Endless Boss timer
                if (!BossAlive)
                {
                    _bossSpawnTimer += dt;
                    if (_bossSpawnTimer >= _nextBossTime)
                    {
                        _bossSpawnTimer = 0f;
                        _nextBossTime = Random.Range(Constants.BossSpawnIntervalMin, Constants.BossSpawnIntervalMax);
                        SpawnBoss();
                        _camera?.AddTrauma(0.45f, 3.5f);
                        OnToastMessage?.Invoke("TITAN BOSS DETECTED!");
                    }
                }
            }

            // Survival score (10 pts/sec)
            _scoreAccum += dt;
            while (_scoreAccum >= 0.1f)
            {
                _scoreAccum -= 0.1f;
                AddScore(1);
            }

            TickSpawners(dt);
            TickEntities(dt);
            CheckCollisions();

            float minMissileDist = float.MaxValue;
            Vector3 pPosNow = Player.transform.position;
            for (int i = 0; i < _missiles.Count; i++)
            {
                if (_missiles[i] != null && _missiles[i].IsAlive)
                {
                    float md = Vector3.Distance(pPosNow, _missiles[i].transform.position);
                    if (md < minMissileDist) minMissileDist = md;
                }
            }
            float threatZoom = minMissileDist < 22f ? Mathf.Clamp01((22f - minMissileDist) / 14f) : 0f;

            if (_camera != null) _camera.Tick(dt, pPosNow, Player.SpeedBoostActive || Player.IsRolling, Player.CurrentBank, threatZoom);
            if (_environment != null) _environment.UpdateScenery(pPosNow);
            if (_vfx != null) _vfx.Tick(dt);
            SoundManager3D.Instance?.UpdateFlightAudio(
                true,
                Mathf.Clamp01((Player.GetSpeed() - 12f) / 14f),
                Mathf.Abs(Player.CurrentBank) / 45f,
                Player.SpeedBoostActive || Player.IsRolling);
        }

        private void TickSpawners(float dt)
        {
            // Missiles — smoothly escalate with CurrentWave
            int waveBonus = Mathf.Max(0, CurrentWave - 1);
            int baseMax = ActiveLevel != null ? ActiveLevel.MaxMissiles : (IsHardMode ? Constants.MaxMissilesHard : Constants.MaxMissilesNormal);
            int maxM = baseMax + Mathf.Min(6, waveBonus);
            _missileSpawnTimer -= dt;
            if (_missileSpawnTimer <= 0f)
            {
                if (_missiles.Count < maxM) SpawnMissile();
                float minInt = IsHardMode ? Constants.MissileSpawnMin / Constants.HardModeSpawnMultiplier : Constants.MissileSpawnMin;
                minInt = Mathf.Max(0.55f, minInt - waveBonus * 0.08f);
                _currentMissileInterval = Mathf.Max(minInt, _currentMissileInterval - Constants.MissileSpawnDecreaseRate);
                _missileSpawnTimer = _currentMissileInterval;
            }

            // Stars
            _starSpawnTimer -= dt;
            if (_starSpawnTimer <= 0f)
            {
                _starSpawnTimer = Constants.StarSpawnInterval;
                SpawnStar();
            }

            // PowerUps
            _powerUpSpawnTimer -= dt;
            if (_powerUpSpawnTimer <= 0f)
            {
                _powerUpSpawnTimer = Constants.PowerUpSpawnInterval;
                SpawnPowerUp();
            }
        }

        private void TickEntities(float dt)
        {
            float missileDt = Player.MissileJammerActive ? 0f : (Player.SlowMotionActive ? dt * Constants.SlowMotionMultiplier : dt);
            Vector3 pPos = Player.transform.position;

            for (int i = _missiles.Count - 1; i >= 0; i--)
            {
                var m = _missiles[i];
                if (m == null || !m.IsAlive) { if (m != null) Destroy(m.gameObject); _missiles.RemoveAt(i); continue; }
                m.Tick(missileDt, pPos, 24f, 22f, pPos);
            }

            for (int i = _bosses.Count - 1; i >= 0; i--)
            {
                var b = _bosses[i];
                if (b == null || !b.IsAlive) { if (b != null) Destroy(b.gameObject); _bosses.RemoveAt(i); continue; }
                b.Tick(missileDt, pPos);
            }

            for (int i = _stars.Count - 1; i >= 0; i--)
            {
                var s = _stars[i];
                if (s == null || !s.IsAlive) { if (s != null) Destroy(s.gameObject); _stars.RemoveAt(i); continue; }
                if (Player.Ability == PlaneAbility.StarMagnet)
                {
                    float d = Vector3.Distance(s.transform.position, pPos);
                    if (d < Constants.StarMagnetRadius && d > 0.1f)
                        s.transform.position += (pPos - s.transform.position).normalized * (Constants.StarMagnetForce * dt);
                }
                s.Tick(dt);
            }

            for (int i = _powerUps.Count - 1; i >= 0; i--)
            {
                var p = _powerUps[i];
                if (p == null || !p.IsAlive) { if (p != null) Destroy(p.gameObject); _powerUps.RemoveAt(i); continue; }
                p.Tick(dt);
            }

            for (int i = _bullets.Count - 1; i >= 0; i--)
            {
                var b = _bullets[i];
                if (b == null || !b.IsAlive) { if (b != null) Destroy(b.gameObject); _bullets.RemoveAt(i); continue; }
                b.Tick(dt);
            }

            foreach (var m in _airMines) if (m != null && m.IsAlive) m.Tick(dt, pPos);
            foreach (var g in _laserGates) if (g != null && g.IsAlive) g.Tick(dt);
            foreach (var r in _rotatingLasers) if (r != null && r.IsAlive) r.Tick(dt);
            foreach (var l in _lightning) if (l != null && l.IsAlive) l.Tick(dt);

            foreach (var t in _wallTurrets)
            {
                if (t != null && t.IsAlive && t.Tick(dt, pPos, out Vector3 sp, out float ang))
                {
                    var shot = new GameObject("TurretShot").AddComponent<TurretShot3D>();
                    shot.transform.SetParent(_worldRoot, false);
                    shot.Initialize(sp, ang);
                    _turretShots.Add(shot);
                }
            }

            for (int i = _turretShots.Count - 1; i >= 0; i--)
            {
                var ts = _turretShots[i];
                if (ts == null || !ts.IsAlive) { if (ts != null) Destroy(ts.gameObject); _turretShots.RemoveAt(i); continue; }
                ts.Tick(dt);
            }
        }

        private void CheckCollisions()
        {
            Vector3 pPos = Player.transform.position;
            float pRad = Player.Radius;

            // Stars
            foreach (var s in _stars)
            {
                if (!s.IsAlive) continue;
                if (Vector3.Distance(pPos, s.transform.position) < pRad + s.Radius)
                {
                    s.IsAlive = false;
                    StarsCollected++;
                    StarStreak++;
                    int gained = AddScore(10, true);
                    _vfx.SpawnStarSparkle(s.transform.position, Palette.StarGold);
                    _camera?.AddTrauma(0.10f);
                    SoundManager3D.Instance?.PlayStar();
                    OnFloatingPopup?.Invoke(s.transform.position, $"+{gained}", Palette.StarGold);
                    if (StarStreak == Constants.StarStreakThreshold)
                    {
                        OnToastMessage?.Invoke("STAR STREAK x1.5!");
                        OnFloatingPopup?.Invoke(pPos, "STREAK x1.5!", Palette.UiAccentCyan);
                    }
                }
            }

            // PowerUps
            foreach (var pu in _powerUps)
            {
                if (!pu.IsAlive) continue;
                if (Vector3.Distance(pPos, pu.transform.position) < pRad + pu.Radius)
                {
                    pu.IsAlive = false;
                    ApplyPowerUp(pu.Type);
                    _vfx.SpawnRingBurst(pu.transform.position, Palette.UiAccentCyan, 4.8f, 0.35f);
                    _camera?.AddTrauma(0.22f, 2.0f);
                    SoundManager3D.Instance?.PlayPowerUp();
                }
            }

            // Player Bullets vs Missiles / Boss / Turrets / Mines
            foreach (var b in _bullets)
            {
                if (!b.IsAlive) continue;
                foreach (var m in _missiles)
                {
                    if (!m.IsAlive) continue;
                    if (Vector3.Distance(b.transform.position, m.transform.position) < b.Radius + m.Radius)
                    {
                        b.IsAlive = false;
                        DestroyMissile(m, true);
                        break;
                    }
                }
                if (!b.IsAlive) continue;

                foreach (var boss in _bosses)
                {
                    if (!boss.IsAlive) continue;
                    if (Vector3.Distance(b.transform.position, boss.transform.position) < b.Radius + boss.Radius)
                    {
                        b.IsAlive = false;
                        if (boss.TakeHit()) DefeatBoss(boss);
                        else { _vfx.SpawnExplosion(b.transform.position, Palette.BossCrimson, 8, 9f, 0.3f); SoundManager3D.Instance?.PlayShieldHit(); }
                        break;
                    }
                }
                if (!b.IsAlive) continue;

                foreach (var mine in _airMines)
                {
                    if (!mine.IsAlive) continue;
                    if (Vector3.Distance(b.transform.position, mine.transform.position) < b.Radius + mine.Radius)
                    {
                        b.IsAlive = false;
                        mine.IsAlive = false;
                        mine.gameObject.SetActive(false);
                        AddScore(20);
                        _vfx.SpawnExplosion(mine.transform.position, Palette.SpeedOrange, 14, 12f, 0.45f);
                        SoundManager3D.Instance?.PlayExplosion();
                        break;
                    }
                }
            }

            // Missile Baiting: Missile-vs-Missile mid-air crashes + Missile-vs-AirMine collisions!
            for (int i = 0; i < _missiles.Count; i++)
            {
                var m1 = _missiles[i];
                if (m1 == null || !m1.IsAlive || !m1.IsArmed) continue;

                for (int j = i + 1; j < _missiles.Count; j++)
                {
                    var m2 = _missiles[j];
                    if (m2 == null || !m2.IsAlive || !m2.IsArmed) continue;
                    if (Vector3.Distance(m1.transform.position, m2.transform.position) < m1.Radius + m2.Radius + 0.55f)
                    {
                        Vector3 mid = (m1.transform.position + m2.transform.position) * 0.5f;
                        m1.IsAlive = false;
                        m2.IsAlive = false;
                        MissilesDestroyed += 2;
                        _baitStreak++;
                        int gained = AddScore(40 + (_baitStreak - 1) * 15, true);
                        _vfx.SpawnExplosion(mid, Palette.SpeedOrange, 24, 16f, 0.55f);
                        _camera?.AddTrauma(0.45f, 3.2f);
                        TriggerHitStop(0.045f, 0.08f);
                        SoundManager3D.Instance?.PlayExplosion();
                        SoundManager3D.Instance?.PlayCombo(_baitStreak);
                        string label = _baitStreak > 1 ? $"BAIT x{_baitStreak}! +{gained}" : $"BAITED! +{gained}";
                        OnFloatingPopup?.Invoke(mid, label, Palette.UiAccentGold);
                        break;
                    }
                }

                if (!m1.IsAlive) continue;
                foreach (var mine in _airMines)
                {
                    if (!mine.IsAlive) continue;
                    if (Vector3.Distance(m1.transform.position, mine.transform.position) < m1.Radius + mine.Radius)
                    {
                        Vector3 mid = (m1.transform.position + mine.transform.position) * 0.5f;
                        m1.IsAlive = false;
                        mine.IsAlive = false;
                        mine.gameObject.SetActive(false);
                        MissilesDestroyed++;
                        _baitStreak++;
                        int gained = AddScore(30, true);
                        _vfx.SpawnExplosion(mid, Palette.SpeedOrange, 20, 14f, 0.50f);
                        _camera?.AddTrauma(0.36f, 2.5f);
                        SoundManager3D.Instance?.PlayExplosion();
                        SoundManager3D.Instance?.PlayCombo(_baitStreak);
                        OnFloatingPopup?.Invoke(mid, $"MINE BAIT! +{gained}", Palette.UiAccentGold);
                        break;
                    }
                }
            }

            // Missiles vs Player + Barrel Roll Evade + Near Miss
            bool rollInvuln = Player.IsRollInvulnerable;
            foreach (var m in _missiles)
            {
                if (!m.IsAlive) continue;
                float d = Vector3.Distance(pPos, m.transform.position);
                if (d < pRad + m.Radius)
                {
                    if (rollInvuln)
                    {
                        if (!m.NearMissTriggered)
                        {
                            m.NearMissTriggered = true;
                            int gained = AddScore(25, true);
                            SoundManager3D.Instance?.PlayWhoosh();
                            _vfx?.SpawnRingBurst(pPos, Palette.UiAccentCyan, 3.8f, 0.26f, 90f);
                            OnFloatingPopup?.Invoke(pPos, $"+{gained} BARREL DODGE!", Palette.UiAccentCyan);
                        }
                        continue;
                    }
                    DestroyMissile(m, false);
                    HandlePlayerHit("MISSILE");
                    if (State != RunState.Running) return;
                }
                else if (!m.NearMissTriggered && d < pRad + m.Radius + 2.4f)
                {
                    m.NearMissTriggered = true;
                    int gained = AddScore(rollInvuln ? 25 : 15, true);
                    _camera?.AddTrauma(0.16f);
                    SoundManager3D.Instance?.PlayWhoosh();
                    _vfx?.SpawnRingBurst(pPos, Palette.UiAccentCyan, 2.8f, 0.22f);
                    OnFloatingPopup?.Invoke(pPos, rollInvuln ? $"+{gained} BARREL DODGE!" : $"+{gained} CLOSE CALL!", Palette.UiAccentCyan);
                }
            }

            // Boss vs Player
            foreach (var boss in _bosses)
            {
                if (!rollInvuln && boss.IsAlive && Vector3.Distance(pPos, boss.transform.position) < pRad + boss.Radius)
                {
                    HandlePlayerHit("TITAN BOSS");
                    if (State != RunState.Running) return;
                }
            }

            // Level Hazards vs Player
            foreach (var mine in _airMines)
            {
                if (!rollInvuln && mine.IsAlive && Vector3.Distance(pPos, mine.transform.position) < pRad + mine.Radius)
                {
                    mine.IsAlive = false;
                    mine.gameObject.SetActive(false);
                    _vfx.SpawnExplosion(mine.transform.position, Palette.MissileRed, 18, 14f, 0.5f);
                    HandlePlayerHit("AIR MINE");
                    if (State != RunState.Running) return;
                }
            }
            if (!rollInvuln)
            {
                foreach (var gate in _laserGates)
                    if (gate.CheckCollision(pPos, pRad)) { HandlePlayerHit("LASER GATE"); if (State != RunState.Running) return; }
                foreach (var rl in _rotatingLasers)
                    if (rl.CheckCollision(pPos, pRad)) { HandlePlayerHit("ROTATING LASER"); if (State != RunState.Running) return; }
                foreach (var lh in _lightning)
                    if (lh.CheckCollision(pPos, pRad)) { HandlePlayerHit("LIGHTNING"); if (State != RunState.Running) return; }
                foreach (var ts in _turretShots)
                {
                    if (ts.IsAlive && Vector3.Distance(pPos, ts.transform.position) < pRad + ts.Radius)
                    {
                        ts.IsAlive = false;
                        HandlePlayerHit("PLASMA TURRET");
                        if (State != RunState.Running) return;
                    }
                }
            }
        }

        private void HandlePlayerHit(string source)
        {
            if (_hitInvulnTimer > 0f) return;

            if (Player.ShieldActive)
            {
                Player.DeactivateShield();
                _hitInvulnTimer = 0.8f;
                _vfx.SpawnExplosion(Player.transform.position, Palette.ShieldBlue, 18, 12f, 0.45f);
                _camera?.AddTrauma(0.50f, 3.0f);
                TriggerHitStop(0.055f, 0.08f);
                SoundManager3D.Instance?.PlayShieldHit();
                OnFloatingPopup?.Invoke(Player.transform.position, "SHIELD BLOCK!", Palette.ShieldBlue);
                OnToastMessage?.Invoke("SHIELD ABSORBED HIT!");
                return;
            }

            if (Player.ExtraLifeAvailable)
            {
                Player.ExtraLifeAvailable = false;
                _hitInvulnTimer = 1.5f;
                _vfx.SpawnExplosion(Player.transform.position, Palette.StarGold, 22, 14f, 0.5f);
                _camera?.AddTrauma(0.75f, 4.5f);
                TriggerHitStop(0.09f, 0.06f);
                SoundManager3D.Instance?.PlayShieldHit();
                OnFloatingPopup?.Invoke(Player.transform.position, "PHOENIX REVIVE!", Palette.StarGold);
                OnToastMessage?.Invoke("PHOENIX EXTRA LIFE!");
                return;
            }

            PlayerHitTaken = true;
            StarStreak = 0;
            _missileDestroyStreak = 0;
            Player.IsAlive = false;
            _vfx.SpawnExplosion(Player.transform.position, Palette.MissileRed, 32, 17f, 0.72f);
            _camera?.AddTrauma(1.0f, 6.0f);
            TriggerHitStop(0.11f, 0.05f);
            SoundManager3D.Instance?.PlayGameOver();

            LastRunWasNewBest = !IsLevelMode && Score > GameData.HighScore;
            if (LastRunWasNewBest) GameData.HighScore = Score;
            LastRunCoinsEarned = StarsCollected * Constants.CoinsPerStar;
            GameData.TotalStars += StarsCollected;
            GameData.AddCoins(LastRunCoinsEarned);
            GameData.SubmitDailyResult(StarsCollected, Mathf.RoundToInt(SurvivalTime), MissilesDestroyed, ShieldsCollected);

            State = RunState.Lost;
            OnStateChanged?.Invoke(State);
        }

        private void WinLevel()
        {
            if (State != RunState.Running) return;
            SoundManager3D.Instance?.PlayWin();

            int starsEarned = 1;
            if (StarsCollected >= Mathf.RoundToInt(ActiveLevel.TargetStars * 0.5f)) starsEarned++;
            if (!PlayerHitTaken || StarsCollected >= ActiveLevel.TargetStars) starsEarned++;
            starsEarned = Mathf.Clamp(starsEarned, 1, 3);

            LastRunWasNewBest = Score > GameData.GetLevelHighScore(ActiveLevel.LevelNumber);
            GameData.SetLevelStars(ActiveLevel.LevelNumber, starsEarned);
            GameData.SetLevelHighScore(ActiveLevel.LevelNumber, Score);
            GameData.HighestLevelUnlocked = Mathf.Min(LevelManager.TotalLevels, ActiveLevel.LevelNumber + 1);
            LastRunCoinsEarned = ActiveLevel.RewardCoins + StarsCollected * Constants.CoinsPerStar;
            GameData.TotalStars += StarsCollected;
            GameData.AddCoins(LastRunCoinsEarned);
            GameData.SubmitDailyResult(StarsCollected, Mathf.RoundToInt(SurvivalTime), MissilesDestroyed, ShieldsCollected);

            State = RunState.Won;
            OnStateChanged?.Invoke(State);
        }

        private void ApplyPowerUp(PowerUpType type)
        {
            Vector3 pPos = Player != null ? Player.transform.position : Vector3.zero;
            switch (type)
            {
                case PowerUpType.Shield: Player.ActivateShield(); ShieldsCollected++; OnFloatingPopup?.Invoke(pPos, "SHIELD ON!", Palette.ShieldBlue); OnToastMessage?.Invoke("SHIELD ACTIVE"); break;
                case PowerUpType.SpeedBoost: Player.ActivateSpeedBoost(); OnFloatingPopup?.Invoke(pPos, "SPEED BOOST!", Palette.SpeedOrange); OnToastMessage?.Invoke("SPEED BOOST!"); break;
                case PowerUpType.SlowMotion: Player.ActivateSlowMotion(); OnFloatingPopup?.Invoke(pPos, "SLOW-MO!", Palette.SlowPurple); OnToastMessage?.Invoke("SLOW MOTION!"); break;
                case PowerUpType.MissileJammer: Player.ActivateMissileJammer(); OnFloatingPopup?.Invoke(pPos, "JAMMER!", Palette.JammerMagenta); OnToastMessage?.Invoke("MISSILES JAMMED!"); break;
                case PowerUpType.DoubleScore: Player.ActivateDoubleScore(); OnFloatingPopup?.Invoke(pPos, "2X SCORE!", Palette.DoubleGold); OnToastMessage?.Invoke("2X SCORE!"); break;
                case PowerUpType.BulletShoot: Player.ActivateBulletShoot(); OnFloatingPopup?.Invoke(pPos, "CANNONS!", Palette.GunGreen); OnToastMessage?.Invoke("CANNONS ONLINE!"); break;
            }
        }

        private int AddScore(int basePoints, bool popHud = false)
        {
            float mult = 1f;
            if (Player.DoubleScoreActive) mult *= 2f;
            if (StarStreak >= Constants.StarStreakThreshold) mult *= Constants.StarStreakMultiplier;
            if (Player.Ability == PlaneAbility.ScoreBonus) mult *= Constants.ScoreBonusMultiplier;
            int gained = Mathf.RoundToInt(basePoints * mult);
            Score += gained;
            if (popHud) OnScorePopped?.Invoke(gained, gained >= 20);
            return gained;
        }

        private void SpawnMissile()
        {
            _spawnCount++;
            Vector3 pPos = Player.transform.position;
            // Spawn well ahead in the forward 110-degree arc (62u) so players clearly see missiles approaching with ample dodge time!
            float angle = Random.Range(-55f, 55f) * Mathf.Deg2Rad;
            Vector3 spawnPos = pPos + new Vector3(Mathf.Sin(angle), 0f, Mathf.Cos(angle)) * 62f;
            float toPlayer = Mathf.Atan2(pPos.x - spawnPos.x, pPos.z - spawnPos.z);

            MissileType type = MissileType.Homing;
            int roll = Random.Range(0, 100);
            if (_spawnCount > 3)
            {
                if (roll < 20) type = MissileType.Straight;
                else if (roll < 35) type = MissileType.Bouncing;
                else if (roll < 48) type = MissileType.Cluster;
                else if (roll < 60) type = MissileType.Stealth;
            }

            var m = new GameObject($"Missile_{type}").AddComponent<Missile3D>();
            m.transform.SetParent(_worldRoot, false);
            m.transform.position = spawnPos;
            m.Initialize(type, toPlayer, IsHardMode);
            _missiles.Add(m);
        }

        private void DestroyMissile(Missile3D m, bool byPlayer)
        {
            m.IsAlive = false;
            _vfx.SpawnExplosion(m.transform.position, Palette.MissileRed, 14, 12f, 0.45f);
            SoundManager3D.Instance?.PlayExplosion();

            if (byPlayer)
            {
                MissilesDestroyed++;
                _missileDestroyStreak++;
                int gained = AddScore(25, true);
                _camera?.AddTrauma(0.28f);
                OnFloatingPopup?.Invoke(m.transform.position, $"+{gained} KILL!", Palette.SpeedOrange);
                if (_missileDestroyStreak >= Constants.MissileDestroyStreakForShield)
                {
                    _missileDestroyStreak = 0;
                    int bonus = AddScore(50, true);
                    _camera?.AddTrauma(0.38f, 2.5f);
                    OnFloatingPopup?.Invoke(m.transform.position, $"COMBO +{bonus}!", Palette.UiAccentGold);
                    OnToastMessage?.Invoke($"COMBO +{bonus}!");
                }
            }

            if (m.Type == MissileType.Cluster && !m.IsClusterMini)
            {
                for (int i = 0; i < Constants.ClusterMiniCount; i++)
                {
                    float a = m.HeadingAngle + (i - 1) * 0.7f;
                    var mini = new GameObject("ClusterMini").AddComponent<Missile3D>();
                    mini.transform.SetParent(_worldRoot, false);
                    mini.transform.position = m.transform.position;
                    mini.Initialize(MissileType.Homing, a, IsHardMode, true);
                    _missiles.Add(mini);
                }
            }
        }

        private void SpawnBoss()
        {
            Vector3 pPos = Player.transform.position;
            Vector3 pos = pPos + new Vector3(0f, 0f, 34f);
            var boss = new GameObject("TitanBoss3D").AddComponent<BossMissile3D>();
            boss.transform.SetParent(_worldRoot, false);
            boss.transform.position = pos;
            boss.Initialize(Mathf.PI);
            boss.OnFireSalvo += SpawnBossMissile;
            _bosses.Add(boss);
        }

        private void SpawnBossMissile(Vector3 pos, float heading)
        {
            if (State != RunState.Running) return;
            var m = new GameObject("BossSalvoMissile").AddComponent<Missile3D>();
            m.transform.SetParent(_worldRoot, false);
            m.transform.position = pos;
            m.Initialize(MissileType.Homing, heading, IsHardMode);
            _missiles.Add(m);
            SoundManager3D.Instance?.PlayLockBeep();
        }

        private void DefeatBoss(BossMissile3D boss)
        {
            boss.IsAlive = false;
            _levelBossDefeated = true;
            int gained = AddScore(Constants.BossScoreReward, true);
            _vfx.SpawnExplosion(boss.transform.position, Palette.BossCrimson, 36, 19f, 0.85f);
            _camera?.AddTrauma(0.95f, 5.5f);
            TriggerHitStop(0.11f, 0.06f);
            SoundManager3D.Instance?.PlayExplosion();
            OnFloatingPopup?.Invoke(boss.transform.position, $"+{gained} TITAN DOWN!", Palette.UiAccentGold);
            OnToastMessage?.Invoke("TITAN BOSS DESTROYED! +200");

            if (_finishLine != null && _finishLine.IsLocked)
            {
                _finishLine.SetLocked(false);
                OnToastMessage?.Invoke("EXTRACTION DECK UNLOCKED!");
            }
        }

        private void SpawnStar()
        {
            Vector3 pPos = Player.transform.position;
            float z = pPos.z + Random.Range(24f, 42f);
            float x = _corridor != null
                ? _corridor.GetCenterX(z) + Random.Range(-_corridor.HalfWidth * 0.75f, _corridor.HalfWidth * 0.75f)
                : pPos.x + Random.Range(-18f, 18f);

            var star = new GameObject("Star3D").AddComponent<Star3D>();
            star.transform.SetParent(_worldRoot, false);
            star.transform.position = new Vector3(x, 0f, z);
            star.Initialize();
            _stars.Add(star);
        }

        private void SpawnPowerUp()
        {
            Vector3 pPos = Player.transform.position;
            float z = pPos.z + Random.Range(26f, 44f);
            float x = _corridor != null
                ? _corridor.GetCenterX(z) + Random.Range(-_corridor.HalfWidth * 0.7f, _corridor.HalfWidth * 0.7f)
                : pPos.x + Random.Range(-16f, 16f);

            var type = (PowerUpType)Random.Range(0, 6);
            var pu = new GameObject($"PowerUp_{type}").AddComponent<PowerUp3D>();
            pu.transform.SetParent(_worldRoot, false);
            pu.transform.position = new Vector3(x, 0f, z);
            pu.Initialize(type);
            _powerUps.Add(pu);
        }

        private void SpawnPlayerBullet(Vector3 pos, float heading)
        {
            var b = new GameObject("PlayerBullet").AddComponent<PlayerBullet3D>();
            b.transform.SetParent(_worldRoot, false);
            b.transform.position = pos;
            b.Initialize(heading);
            _bullets.Add(b);
            SoundManager3D.Instance?.PlayBullet();
        }

        private void ClearWorld()
        {
            if (_worldRoot != null)
            {
                for (int i = _worldRoot.childCount - 1; i >= 0; i--)
                    Destroy(_worldRoot.GetChild(i).gameObject);
            }
            _missiles.Clear();
            _bosses.Clear();
            _stars.Clear();
            _powerUps.Clear();
            _bullets.Clear();
            _airMines.Clear();
            _laserGates.Clear();
            _rotatingLasers.Clear();
            _wallTurrets.Clear();
            _turretShots.Clear();
            _windZones.Clear();
            _lightning.Clear();
            _corridor = null;
            _finishLine = null;
            _vfx?.ClearAll();
            _menuShowcaseJet = null;
            _carrierRoot = null;
            Player = null;
        }
    }
}
