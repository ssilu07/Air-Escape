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
        public int StarStreak { get; private set; }
        public int MissilesDestroyed { get; private set; }
        public int ShieldsCollected { get; private set; }
        public bool PlayerHitTaken { get; private set; }
        public float ActiveWindForceX { get; private set; }
        public bool BossAlive => _bosses.Exists(b => b != null && b.IsAlive);
        public BossMissile3D ActiveBoss => _bosses.Find(b => b != null && b.IsAlive);

        public System.Action<RunState> OnStateChanged;
        public System.Action<string> OnToastMessage;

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
            ClearWorld();
            State = RunState.Menu;
            var theme = ThemeConfig.GetById(GameData.SelectedTheme);
            _environment.SetupSceneLook(theme, null);
            if (_camera != null) _camera.SnapTo(Vector3.zero);
            OnStateChanged?.Invoke(State);
        }

        public void StartGame(bool levelMode, int levelNumber = 1)
        {
            ClearWorld();

            IsLevelMode = levelMode;
            IsHardMode = GameData.HardMode;
            ActiveLevel = levelMode ? LevelManager.GetLevel(levelNumber) : null;

            var theme = ThemeConfig.GetById(ActiveLevel != null ? ActiveLevel.ThemeId : GameData.SelectedTheme);
            _environment.SetupSceneLook(theme, ActiveLevel?.Biome);

            // Spawn Player
            var playerGo = new GameObject("Player3D");
            playerGo.transform.SetParent(_worldRoot, false);
            Player = playerGo.AddComponent<PlayerController3D>();
            Player.Initialize(PlaneConfig.GetById(GameData.SelectedPlane));
            Player.OnFireBullet = SpawnPlayerBullet;
            Player.OnShieldRegenerated = () => OnToastMessage?.Invoke("SHIELD REGENERATED!");

            // Reset stats
            Score = 0;
            StarsCollected = 0;
            SurvivalTime = 0f;
            LevelProgress = 0f;
            StarStreak = 0;
            MissilesDestroyed = 0;
            ShieldsCollected = 0;
            PlayerHitTaken = false;
            ActiveWindForceX = 0f;
            _scoreAccum = 0f;
            _hitInvulnTimer = 0f;
            _wallHitCooldown = 0f;
            _spawnCount = 0;
            _levelBossSpawned = false;
            _levelBossDefeated = false;
            _missileDestroyStreak = 0;

            _currentMissileInterval = ActiveLevel != null ? ActiveLevel.MissileSpawnInterval : Constants.MissileSpawnInitial;
            if (IsHardMode && ActiveLevel == null) _currentMissileInterval /= Constants.HardModeSpawnMultiplier;
            _missileSpawnTimer = 1.0f;
            _starSpawnTimer = 0.5f;
            _powerUpSpawnTimer = 6.0f;
            _bossSpawnTimer = 0f;
            _nextBossTime = Random.Range(Constants.BossSpawnIntervalMin, Constants.BossSpawnIntervalMax);

            if (ActiveLevel != null) BuildLevelEntities(ActiveLevel);

            if (_camera != null) _camera.SnapTo(Player.transform.position);

            State = RunState.Running;
            OnStateChanged?.Invoke(State);
        }

        public void TogglePause()
        {
            if (State == RunState.Running)
            {
                State = RunState.Paused;
                OnStateChanged?.Invoke(State);
            }
            else if (State == RunState.Paused)
            {
                State = RunState.Running;
                OnStateChanged?.Invoke(State);
            }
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
            if (State != RunState.Running || Player == null || !Player.IsAlive) return;

            float dt = Mathf.Min(Time.deltaTime, 0.05f);
            SurvivalTime += dt;
            if (_hitInvulnTimer > 0f) _hitInvulnTimer -= dt;
            if (_wallHitCooldown > 0f) _wallHitCooldown -= dt;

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

            // Level progress & Boss trigger
            if (ActiveLevel != null)
            {
                LevelProgress = Mathf.Clamp01(Player.transform.position.z / ActiveLevel.TargetDistance);
                if (ActiveLevel.HasBoss && !_levelBossSpawned && LevelProgress >= 0.65f)
                {
                    _levelBossSpawned = true;
                    SpawnBoss();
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
                // Endless Boss timer
                if (!BossAlive)
                {
                    _bossSpawnTimer += dt;
                    if (_bossSpawnTimer >= _nextBossTime)
                    {
                        _bossSpawnTimer = 0f;
                        _nextBossTime = Random.Range(Constants.BossSpawnIntervalMin, Constants.BossSpawnIntervalMax);
                        SpawnBoss();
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

            if (_camera != null) _camera.Tick(dt, Player.transform.position, Player.SpeedBoostActive);
            if (_environment != null) _environment.UpdateScenery(Player.transform.position);
            if (_vfx != null) _vfx.Tick(dt);
        }

        private void TickSpawners(float dt)
        {
            // Missiles
            int maxM = ActiveLevel != null ? ActiveLevel.MaxMissiles : (IsHardMode ? Constants.MaxMissilesHard : Constants.MaxMissilesNormal);
            _missileSpawnTimer -= dt;
            if (_missileSpawnTimer <= 0f)
            {
                if (_missiles.Count < maxM) SpawnMissile();
                float minInt = IsHardMode ? Constants.MissileSpawnMin / Constants.HardModeSpawnMultiplier : Constants.MissileSpawnMin;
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
                    AddScore(10);
                    _vfx.SpawnExplosion(s.transform.position, Palette.StarGold, 10, 8f, 0.35f);
                    SoundManager3D.Instance?.PlayStar();
                    if (StarStreak == Constants.StarStreakThreshold) OnToastMessage?.Invoke("STAR STREAK x1.5!");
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

            // Missiles vs Player + Near Miss
            foreach (var m in _missiles)
            {
                if (!m.IsAlive) continue;
                float d = Vector3.Distance(pPos, m.transform.position);
                if (d < pRad + m.Radius)
                {
                    DestroyMissile(m, false);
                    HandlePlayerHit("MISSILE");
                    if (State != RunState.Running) return;
                }
                else if (!m.NearMissTriggered && d < pRad + m.Radius + 1.8f)
                {
                    m.NearMissTriggered = true;
                    AddScore(15);
                    OnToastMessage?.Invoke("NEAR MISS +15");
                }
            }

            // Boss vs Player
            foreach (var boss in _bosses)
            {
                if (boss.IsAlive && Vector3.Distance(pPos, boss.transform.position) < pRad + boss.Radius)
                {
                    HandlePlayerHit("TITAN BOSS");
                    if (State != RunState.Running) return;
                }
            }

            // Level Hazards vs Player
            foreach (var mine in _airMines)
            {
                if (mine.IsAlive && Vector3.Distance(pPos, mine.transform.position) < pRad + mine.Radius)
                {
                    mine.IsAlive = false;
                    mine.gameObject.SetActive(false);
                    _vfx.SpawnExplosion(mine.transform.position, Palette.MissileRed, 18, 14f, 0.5f);
                    HandlePlayerHit("AIR MINE");
                    if (State != RunState.Running) return;
                }
            }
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

        private void HandlePlayerHit(string source)
        {
            if (_hitInvulnTimer > 0f) return;

            if (Player.ShieldActive)
            {
                Player.DeactivateShield();
                _hitInvulnTimer = 0.8f;
                _vfx.SpawnExplosion(Player.transform.position, Palette.ShieldBlue, 18, 12f, 0.45f);
                _camera?.TriggerShake(Constants.ShakeIntensity, Constants.ShakeDuration);
                SoundManager3D.Instance?.PlayShieldHit();
                OnToastMessage?.Invoke("SHIELD ABSORBED HIT!");
                return;
            }

            if (Player.ExtraLifeAvailable)
            {
                Player.ExtraLifeAvailable = false;
                _hitInvulnTimer = 1.5f;
                _vfx.SpawnExplosion(Player.transform.position, Palette.StarGold, 20, 14f, 0.5f);
                _camera?.TriggerShake(Constants.ShakeIntensityStrong, Constants.ShakeDuration);
                SoundManager3D.Instance?.PlayShieldHit();
                OnToastMessage?.Invoke("PHOENIX EXTRA LIFE!");
                return;
            }

            PlayerHitTaken = true;
            StarStreak = 0;
            _missileDestroyStreak = 0;
            Player.IsAlive = false;
            _vfx.SpawnExplosion(Player.transform.position, Palette.MissileRed, 28, 16f, 0.7f);
            _camera?.TriggerShake(Constants.ShakeIntensityStrong, 0.45f);
            SoundManager3D.Instance?.PlayGameOver();

            if (!IsLevelMode && Score > GameData.HighScore) GameData.HighScore = Score;
            GameData.TotalStars += StarsCollected;
            GameData.AddCoins(StarsCollected * Constants.CoinsPerStar);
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

            GameData.SetLevelStars(ActiveLevel.LevelNumber, starsEarned);
            GameData.SetLevelHighScore(ActiveLevel.LevelNumber, Score);
            GameData.HighestLevelUnlocked = Mathf.Min(LevelManager.TotalLevels, ActiveLevel.LevelNumber + 1);
            GameData.TotalStars += StarsCollected;
            GameData.AddCoins(ActiveLevel.RewardCoins + StarsCollected * Constants.CoinsPerStar);
            GameData.SubmitDailyResult(StarsCollected, Mathf.RoundToInt(SurvivalTime), MissilesDestroyed, ShieldsCollected);

            State = RunState.Won;
            OnStateChanged?.Invoke(State);
        }

        private void ApplyPowerUp(PowerUpType type)
        {
            switch (type)
            {
                case PowerUpType.Shield: Player.ActivateShield(); ShieldsCollected++; OnToastMessage?.Invoke("SHIELD ACTIVE"); break;
                case PowerUpType.SpeedBoost: Player.ActivateSpeedBoost(); OnToastMessage?.Invoke("SPEED BOOST!"); break;
                case PowerUpType.SlowMotion: Player.ActivateSlowMotion(); OnToastMessage?.Invoke("SLOW MOTION!"); break;
                case PowerUpType.MissileJammer: Player.ActivateMissileJammer(); OnToastMessage?.Invoke("MISSILES JAMMED!"); break;
                case PowerUpType.DoubleScore: Player.ActivateDoubleScore(); OnToastMessage?.Invoke("2X SCORE!"); break;
                case PowerUpType.BulletShoot: Player.ActivateBulletShoot(); OnToastMessage?.Invoke("CANNONS ONLINE!"); break;
            }
        }

        private void AddScore(int basePoints)
        {
            float mult = 1f;
            if (Player.DoubleScoreActive) mult *= 2f;
            if (StarStreak >= Constants.StarStreakThreshold) mult *= Constants.StarStreakMultiplier;
            if (Player.Ability == PlaneAbility.ScoreBonus) mult *= Constants.ScoreBonusMultiplier;
            Score += Mathf.RoundToInt(basePoints * mult);
        }

        private void SpawnMissile()
        {
            _spawnCount++;
            Vector3 pPos = Player.transform.position;
            // Spawn in the forward/flank 200-degree arc at 44u distance so players clearly see missiles approaching & have time to dodge!
            float angle = Random.Range(-100f, 100f) * Mathf.Deg2Rad;
            Vector3 spawnPos = pPos + new Vector3(Mathf.Sin(angle), 0f, Mathf.Cos(angle)) * 44f;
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
                AddScore(25);
                if (_missileDestroyStreak >= Constants.MissileDestroyStreakForShield)
                {
                    _missileDestroyStreak = 0;
                    AddScore(50);
                    OnToastMessage?.Invoke("COMBO +50!");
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
            _bosses.Add(boss);
        }

        private void DefeatBoss(BossMissile3D boss)
        {
            boss.IsAlive = false;
            _levelBossDefeated = true;
            AddScore(Constants.BossScoreReward);
            _vfx.SpawnExplosion(boss.transform.position, Palette.BossCrimson, 32, 18f, 0.8f);
            _camera?.TriggerShake(Constants.ShakeIntensityStrong, 0.5f);
            SoundManager3D.Instance?.PlayExplosion();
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
            Player = null;
        }
    }
}
