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

        private Transform _visualRoot;
        private GameObject _shieldDome;
        private TrailRenderer _trail;
        private float _currentBank;
        private float _animTimer;
        private float _bulletFireAccum;

        public System.Action<Vector3, float> OnFireBullet;
        public System.Action OnShieldRegenerated;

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

            if (_visualRoot != null) Destroy(_visualRoot.gameObject);
            _visualRoot = VisualFactory3D.BuildPlaneVisual(transform, Config);

            BuildShieldDome();
            BuildTrail();
        }

        private void BuildShieldDome()
        {
            if (_shieldDome != null) Destroy(_shieldDome);
            _shieldDome = GameObject.CreatePrimitive(PrimitiveType.Sphere);
            _shieldDome.name = "ShieldDome";
            Destroy(_shieldDome.GetComponent<Collider>());
            _shieldDome.transform.SetParent(transform, false);
            _shieldDome.transform.localScale = Vector3.one * 2.9f;
            _shieldDome.GetComponent<Renderer>().sharedMaterial =
                VisualFactory3D.CreateTransparentMaterial(Palette.ShieldBlue, 0.28f, Palette.ShieldBlue, 1.8f);
            _shieldDome.SetActive(false);
        }

        private void BuildTrail()
        {
            _trail = gameObject.GetComponent<TrailRenderer>();
            if (_trail == null) _trail = gameObject.AddComponent<TrailRenderer>();
            _trail.time = 0.35f;
            _trail.startWidth = 0.25f;
            _trail.endWidth = 0.02f;
            _trail.sharedMaterial = VisualFactory3D.CreateUnlitEmissive(Config.ColorPrimary, 1.5f);
            _trail.Clear();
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

            // Steering toward InputDirection (x = +X right, y = +Z forward)
            float angularVel = 0f;
            if (InputDirection.sqrMagnitude > 0.01f)
            {
                float targetAngle = Mathf.Atan2(InputDirection.x, InputDirection.y);
                float diff = Mathf.DeltaAngle(HeadingAngle * Mathf.Rad2Deg, targetAngle * Mathf.Rad2Deg) * Mathf.Deg2Rad;
                float maxTurn = Constants.PlayerTurnRate * dt;
                float delta = Mathf.Clamp(diff, -maxTurn, maxTurn);
                HeadingAngle += delta;
                angularVel = delta / Mathf.Max(0.0001f, dt);
            }

            // Move in XZ plane
            float speed = GetSpeed();
            Vector3 forward = new Vector3(Mathf.Sin(HeadingAngle), 0f, Mathf.Cos(HeadingAngle));
            Vector3 pos = transform.position + forward * (speed * dt);
            pos.x += ExternalWindForceX * dt;
            pos.y = Mathf.Sin(_animTimer * 3.5f) * 0.12f; // Subtle 3D flight hover
            transform.position = pos;

            // 3D Yaw + Bank
            float targetBank = Mathf.Clamp(-angularVel * 8f, -40f, 40f);
            _currentBank = Mathf.Lerp(_currentBank, targetBank, dt * 10f);
            transform.rotation = Quaternion.Euler(0f, HeadingAngle * Mathf.Rad2Deg, _currentBank);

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
