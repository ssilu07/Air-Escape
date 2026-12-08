using AirEscape.Data;
using AirEscape.Visuals;
using UnityEngine;

namespace AirEscape.Entities
{
    /// <summary>
    /// Player-controlled 3D aircraft. Always moves forward in the XZ plane along HeadingAngle
    /// (0 rad = +Z forward, +PI/2 = +X right). Smoothly turns toward InputDirection and banks in 3D.
    /// </summary>
    public class PlayerController3D : MonoBehaviour
    {
        public PlaneConfig Config { get; private set; }
        public float Radius => Constants.PlayerRadius;

        /// <summary>Heading in radians in XZ plane: 0 = +Z forward, +PI/2 = +X right.</summary>
        public float HeadingAngle { get; private set; }

        /// <summary>Normalized 2D steering input (x = right/left, y = forward/back in XZ).</summary>
        public Vector2 InputDirection { get; set; }

        /// <summary>Crosswind lateral force applied externally.</summary>
        public float ExternalWindForceX { get; set; }

        // Active Power-ups
        public bool ShieldActive { get; private set; }
        public bool SpeedBoostActive { get; private set; }
        public float SpeedBoostTimer { get; private set; }
        public bool SlowMotionActive { get; private set; }
        public float SlowMotionTimer { get; private set; }
        public bool MissileJammerActive { get; private set; }
        public float MissileJammerTimer { get; private set; }
        public bool DoubleScoreActive { get; private set; }
        public float DoubleScoreTimer { get; private set; }
        public bool BulletShootActive { get; private set; }
        public float BulletShootTimer { get; private set; }

        public bool HasBuiltInGun => Config != null && Config.HasGun;
        public bool CanFireBullets => BulletShootActive || HasBuiltInGun;
        public PlaneAbility Ability => Config != null ? Config.Ability : PlaneAbility.None;

        public float ShieldRegenTimer { get; private set; }
        public bool ExtraLifeAvailable { get; set; }
        public bool IsAlive { get; set; } = true;
        public float CurrentBank => _currentBank;
        public bool IsRolling => _rollTimer > 0f;
        public bool IsRollInvulnerable => _rollTimer > 0.08f;
        public float RollCooldownFrac => Mathf.Clamp01(_rollCooldown / RollCooldownDuration);

        private const float RollDuration = 0.38f;
        private const float RollCooldownDuration = 1.10f;

        private Transform _visualRoot;
        private GameObject _shieldDome;
        private TrailRenderer _exhaustL;
        private TrailRenderer _exhaustR;
        private TrailRenderer _wingTrailL;
        private TrailRenderer _wingTrailR;
        private float _currentBank;
        private float _animTimer;
        private float _bulletFireAccum;
        private float _rollTimer;
        private float _rollCooldown;
        private int _rollDir = 1;
        private float _altitudeY;

        public System.Action<Vector3, float> OnFireBullet;
        public System.Action OnShieldRegenerated;
        public System.Action<Vector3> OnBarrelRoll;

        public void Initialize(PlaneConfig config)
        {
            Config = config ?? PlaneConfig.Planes[0];
            HeadingAngle = 0f;
            IsAlive = true;
            InputDirection = Vector2.zero;
            ExternalWindForceX = 0f;

            ShieldActive = false;
            SpeedBoostActive = false; SpeedBoostTimer = 0f;
            SlowMotionActive = false; SlowMotionTimer = 0f;
            MissileJammerActive = false; MissileJammerTimer = 0f;
            DoubleScoreActive = false; DoubleScoreTimer = 0f;
            BulletShootActive = false; BulletShootTimer = 0f;
            ShieldRegenTimer = 0f;
            ExtraLifeAvailable = (Ability == PlaneAbility.ExtraLife);
            _rollTimer = 0f;
            _rollCooldown = 0f;
            _altitudeY = 0f;

            if (_visualRoot != null) Destroy(_visualRoot.gameObject);
            _visualRoot = VisualFactory3D.BuildPlaneVisual(transform, Config);

            BuildShieldDome();
            BuildTrail();
        }

        private void BuildShieldDome()
        {
            if (_shieldDome != null) Destroy(_shieldDome);
            var shieldMat = VisualFactory3D.CreateTransparentMaterial(Palette.ShieldBlue, 0.28f, Palette.ShieldBlue, 1.8f);
            _shieldDome = VisualFactory3D.CreatePart(PrimitiveType.Sphere, "ShieldDome", transform, Vector3.zero, Vector3.zero, Vector3.one * 3.4f, shieldMat);
            _shieldDome.SetActive(false);
        }

        private void BuildTrail()
        {
            // Twin clean afterburner ribbons emerging from each nozzle (no center blob!)
            if (_exhaustL == null) _exhaustL = CreateRibbonTrail("ExhaustL", new Vector3(-0.22f, -0.02f, -2.55f), 0.22f, 0.02f, 0.32f, Palette.Hex(0x00C8FF), 2.3f);
            if (_exhaustR == null) _exhaustR = CreateRibbonTrail("ExhaustR", new Vector3(0.22f, -0.02f, -2.55f), 0.22f, 0.02f, 0.32f, Palette.Hex(0x00C8FF), 2.3f);

            // Delicate curving wingtip vapor ribbons
            if (_wingTrailL == null) _wingTrailL = CreateRibbonTrail("WingTrailL", new Vector3(-2.30f, 0.02f, -0.90f), 0.08f, 0.01f, 0.52f, Palette.Hex(0xB8F3FF), 1.65f);
            if (_wingTrailR == null) _wingTrailR = CreateRibbonTrail("WingTrailR", new Vector3(2.30f, 0.02f, -0.90f), 0.08f, 0.01f, 0.52f, Palette.Hex(0xB8F3FF), 1.65f);

            _exhaustL?.Clear();
            _exhaustR?.Clear();
            _wingTrailL?.Clear();
            _wingTrailR?.Clear();
        }

        private TrailRenderer CreateRibbonTrail(string name, Vector3 localPos, float startW, float endW, float time, Color color, float intensity)
        {
            var go = new GameObject(name);
            go.transform.SetParent(transform, false);
            go.transform.localPosition = localPos;
            var tr = go.AddComponent<TrailRenderer>();
            tr.time = time;
            tr.startWidth = startW;
            tr.endWidth = endW;
            tr.sharedMaterial = VisualFactory3D.CreateUnlitEmissive(color, intensity);
            var grad = new Gradient();
            grad.SetKeys(
                new[] { new GradientColorKey(Color.white, 0f), new GradientColorKey(color, 0.35f), new GradientColorKey(color, 1f) },
                new[] { new GradientAlphaKey(0.85f, 0f), new GradientAlphaKey(0.45f, 0.5f), new GradientAlphaKey(0f, 1f) });
            tr.colorGradient = grad;
            return tr;
        }

        public float GetSpeed()
        {
            float s = Constants.PlayerSpeed * (Config != null ? Config.SpeedModifier : 1f);
            if (SpeedBoostActive) s *= Constants.SpeedBoostMultiplier;
            return s;
        }

        public void ActivateShield()
        {
            ShieldActive = true;
            if (_shieldDome != null) _shieldDome.SetActive(true);
        }

        public void DeactivateShield()
        {
            ShieldActive = false;
            if (_shieldDome != null) _shieldDome.SetActive(false);
        }

        public void ActivateSpeedBoost() { SpeedBoostActive = true; SpeedBoostTimer = Constants.SpeedBoostDuration; }
        public void ActivateSlowMotion() { SlowMotionActive = true; SlowMotionTimer = Constants.SlowMotionDuration; }
        public void ActivateMissileJammer() { MissileJammerActive = true; MissileJammerTimer = Constants.MissileJammerDuration; }
        public void ActivateDoubleScore() { DoubleScoreActive = true; DoubleScoreTimer = Constants.DoubleScoreDuration; }
        public void ActivateBulletShoot() { BulletShootActive = true; BulletShootTimer = Constants.BulletShootDuration; }

        public bool TriggerBarrelRoll(int dir = 0)
        {
            if (!IsAlive || _rollTimer > 0f || _rollCooldown > 0f) return false;
            _rollDir = dir != 0 ? (dir > 0 ? 1 : -1) : (InputDirection.x < -0.05f ? -1 : 1);
            _rollTimer = RollDuration;
            _rollCooldown = RollCooldownDuration;
            OnBarrelRoll?.Invoke(transform.position);
            return true;
        }

        public void Tick(float dt)
        {
            if (!IsAlive) return;
            _animTimer += dt;

            // Power-up timers
            if (SpeedBoostActive) { SpeedBoostTimer -= dt; if (SpeedBoostTimer <= 0f) SpeedBoostActive = false; }
            if (SlowMotionActive) { SlowMotionTimer -= dt; if (SlowMotionTimer <= 0f) SlowMotionActive = false; }
            if (MissileJammerActive) { MissileJammerTimer -= dt; if (MissileJammerTimer <= 0f) MissileJammerActive = false; }
            if (DoubleScoreActive) { DoubleScoreTimer -= dt; if (DoubleScoreTimer <= 0f) DoubleScoreActive = false; }
            if (BulletShootActive) { BulletShootTimer -= dt; if (BulletShootTimer <= 0f) BulletShootActive = false; }

            // Passive Shield Regen
            if (Ability == PlaneAbility.ShieldRegen && !ShieldActive)
            {
                ShieldRegenTimer += dt;
                if (ShieldRegenTimer >= Constants.ShieldRegenInterval)
                {
                    ShieldRegenTimer = 0f;
                    ActivateShield();
                    OnShieldRegenerated?.Invoke();
                }
            }

            // Forward-arc chase steering (keeps jet flying forward along +Z corridor while banking cleanly left/right)
            float angularVel = 0f;
            const float maxHeadingRad = 72f * Mathf.Deg2Rad;
            if (InputDirection.sqrMagnitude > 0.01f)
            {
                float targetAngle = Mathf.Clamp(InputDirection.x, -1f, 1f) * maxHeadingRad;
                float diff = Mathf.DeltaAngle(HeadingAngle * Mathf.Rad2Deg, targetAngle * Mathf.Rad2Deg) * Mathf.Deg2Rad;
                float maxTurn = Constants.PlayerTurnRate * dt;
                float delta = Mathf.Clamp(diff, -maxTurn, maxTurn);
                HeadingAngle = Mathf.Clamp(HeadingAngle + delta, -maxHeadingRad, maxHeadingRad);
                angularVel = delta / Mathf.Max(0.0001f, dt);
            }
            else
            {
                // Smoothly level back toward forward (+Z) when stick/keys released
                float prev = HeadingAngle;
                HeadingAngle = Mathf.Lerp(HeadingAngle, 0f, Mathf.Clamp01(dt * 3.2f));
                angularVel = (HeadingAngle - prev) / Mathf.Max(0.0001f, dt);
            }

            // Move in XZ plane + subtle 3D altitude dive/climb + Barrel Roll evade surge
            if (_rollCooldown > 0f) _rollCooldown -= dt;
            float rollSurgeX = 0f;
            float rollSpinZ = 0f;
            if (_rollTimer > 0f)
            {
                _rollTimer = Mathf.Max(0f, _rollTimer - dt);
                float u = 1f - (_rollTimer / RollDuration);
                rollSurgeX = _rollDir * 19f * Mathf.Sin(u * Mathf.PI);
                rollSpinZ = -_rollDir * u * 360f;
            }

            float throttleMult = InputDirection.y > 0.2f ? 1.14f : (InputDirection.y < -0.2f ? 0.84f : 1.0f);
            float speed = GetSpeed() * throttleMult;
            Vector3 forward = new Vector3(Mathf.Sin(HeadingAngle), 0f, Mathf.Cos(HeadingAngle));
            Vector3 pos = transform.position + forward * (speed * dt);
            pos.x += (ExternalWindForceX + rollSurgeX) * dt;
            float targetY = InputDirection.y * 1.15f + Mathf.Sin(_animTimer * 3.5f) * 0.16f + (IsRolling ? 0.45f : 0f);
            _altitudeY = Mathf.Lerp(_altitudeY, targetY, dt * 6f);
            pos.y = _altitudeY;
            transform.position = pos;

            // 3D Yaw + dramatic Wing Bank + subtle Pitch (+ 360 Barrel Roll on visual root)
            float targetBank = Mathf.Clamp(-angularVel * 9f - InputDirection.x * 26f, -45f, 45f);
            _currentBank = Mathf.Lerp(_currentBank, targetBank, dt * 10f);
            float pitch = -4f + InputDirection.y * 6.5f;
            transform.rotation = Quaternion.Euler(pitch, HeadingAngle * Mathf.Rad2Deg, _currentBank);
            if (_visualRoot != null)
                _visualRoot.localRotation = Quaternion.Euler(0f, 0f, rollSpinZ);

            // Shield pulse
            if (_shieldDome != null && ShieldActive)
            {
                float p = 2.85f + 0.15f * Mathf.Sin(_animTimer * 6f);
                _shieldDome.transform.localScale = Vector3.one * p;
            }

            // Auto-fire bullets when active
            if (CanFireBullets)
            {
                _bulletFireAccum += dt;
                while (_bulletFireAccum >= Constants.PlayerBulletFireRate)
                {
                    _bulletFireAccum -= Constants.PlayerBulletFireRate;
                    OnFireBullet?.Invoke(transform.position + forward * 1.2f, HeadingAngle);
                }
            }
        }
    }
}
