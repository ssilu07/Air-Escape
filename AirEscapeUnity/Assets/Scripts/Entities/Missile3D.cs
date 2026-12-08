using AirEscape.Data;
using AirEscape.Engine;
using AirEscape.Visuals;
using UnityEngine;

namespace AirEscape.Entities
{
    public enum MissileType
    {
        Homing,
        Straight,
        Bouncing,
        Cluster,
        Stealth
    }

    public class Missile3D : MonoBehaviour
    {
        public MissileType Type { get; private set; }
        public float HeadingAngle { get; private set; }
        public float Speed { get; private set; }
        public float TurnRate { get; private set; }
        public float Radius => IsClusterMini ? Constants.ClusterMiniRadius : Constants.MissileRadius;
        public bool IsClusterMini { get; private set; }
        public bool NearMissTriggered { get; set; }
        public bool IsAlive { get; set; } = true;
        public bool StealthVisible { get; private set; } = true;
        public bool IsArmed => _spawnTime >= 0.45f;

        private float _spawnTime;
        private float _remainingLifetime = float.MaxValue;
        private float _stealthTimer;
        private int _bounceCount;
        private bool _hardMode;
        private Transform _visualRoot;
        private Renderer[] _renderers;
        private LineRenderer _telegraphRay;
        private const float TelegraphDuration = 0.60f;

        public void Initialize(MissileType type, float initialHeading, bool hardMode, bool isClusterMini = false)
        {
            Type = type;
            HeadingAngle = initialHeading;
            _hardMode = hardMode;
            IsClusterMini = isClusterMini;
            IsAlive = true;
            NearMissTriggered = false;
            _spawnTime = 0f;
            _bounceCount = 0;
            _stealthTimer = 0f;
            StealthVisible = true;
            _remainingLifetime = isClusterMini ? Constants.ClusterMiniLifetime : float.MaxValue;

            Speed = type switch
            {
                MissileType.Straight => Constants.StraightMissileSpeed,
                MissileType.Bouncing => Constants.BouncingMissileSpeed,
                _ => isClusterMini ? Constants.ClusterMiniSpeed : Constants.MissileInitialSpeed
            };
            if (hardMode) Speed *= Constants.HardModeMissileSpeedMult;

            TurnRate = type == MissileType.Straight ? 0f : Constants.MissileTurnRate * (hardMode ? Constants.HardModeTurnRateMult : 1f);

            BuildVisual();
            if (!isClusterMini) SoundManager3D.Instance?.PlayLockBeep();
        }

        private void BuildVisual()
        {
            if (_visualRoot != null) Destroy(_visualRoot.gameObject);
            _visualRoot = VisualFactory3D.BuildMissileVisual(transform, Type, IsClusterMini);

            Color bodyColor = Type switch
            {
                MissileType.Straight => Palette.MissileStraight,
                MissileType.Bouncing => Palette.MissileBouncing,
                MissileType.Cluster => Palette.MissileCluster,
                MissileType.Stealth => Palette.MissileStealth,
                _ => Palette.MissileRed
            };
            float s = IsClusterMini ? 0.65f : 1.0f;

            var trail = gameObject.GetComponent<TrailRenderer>();
            if (trail == null) trail = gameObject.AddComponent<TrailRenderer>();
            trail.time = 0.65f;
            trail.startWidth = 0.28f * s;
            trail.endWidth = 0.56f * s;
            trail.sharedMaterial = VisualFactory3D.CreateUnlitEmissive(Color.white, 1.35f);

            // Fiery exhaust fading into soft white smoke plume
            Color smokeStart = Type == MissileType.Bouncing ? Palette.MissileBouncing
                             : (Type == MissileType.Cluster ? Palette.MissileCluster
                             : new Color(1f, 0.55f, 0.12f, 1f));
            var grad = new Gradient();
            grad.SetKeys(
                new[]
                {
                    new GradientColorKey(smokeStart, 0f),
                    new GradientColorKey(new Color(0.95f, 0.95f, 0.98f), 0.25f),
                    new GradientColorKey(new Color(0.82f, 0.88f, 0.96f), 1f)
                },
                new[]
                {
                    new GradientAlphaKey(0.88f, 0f),
                    new GradientAlphaKey(0.45f, 0.45f),
                    new GradientAlphaKey(0f, 1f)
                });
            trail.colorGradient = grad;
            trail.Clear();

            // 3D Telegraph Lock-On Laser Sight during initial 0.60s
            _telegraphRay = gameObject.GetComponent<LineRenderer>();
            if (_telegraphRay == null) _telegraphRay = gameObject.AddComponent<LineRenderer>();
            _telegraphRay.positionCount = 2;
            _telegraphRay.startWidth = 0.08f;
            _telegraphRay.endWidth = 0.04f;
            _telegraphRay.sharedMaterial = VisualFactory3D.CreateUnlitEmissive(bodyColor, 2.2f);
            _telegraphRay.enabled = !IsClusterMini;

            _renderers = _visualRoot.GetComponentsInChildren<Renderer>();
        }

        public void Tick(float dt, Vector3 targetPos, float viewHalfWidth, float viewHalfDepth, Vector3 camFocus)
        {
            if (!IsAlive) return;
            _spawnTime += dt;

            if (_telegraphRay != null)
            {
                if (!IsClusterMini && _spawnTime < TelegraphDuration)
                {
                    _telegraphRay.enabled = ((int)(_spawnTime * 22f) % 2) == 0;
                    _telegraphRay.SetPosition(0, transform.position);
                    _telegraphRay.SetPosition(1, targetPos);
                }
                else
                {
                    _telegraphRay.enabled = false;
                }
            }

            if (IsClusterMini)
            {
                _remainingLifetime -= dt;
                if (_remainingLifetime <= 0f) { IsAlive = false; return; }
            }

            if (Type == MissileType.Homing || Type == MissileType.Cluster || Type == MissileType.Stealth)
            {
                if (!IsClusterMini)
                {
                    float t = Mathf.Clamp01(_spawnTime / Constants.MissileSpeedRampTime);
                    float maxS = Constants.MissileMaxSpeed * (_hardMode ? Constants.HardModeMissileSpeedMult : 1f);
                    float initS = Constants.MissileInitialSpeed * (_hardMode ? Constants.HardModeMissileSpeedMult : 1f);
                    Speed = Mathf.Lerp(initS, maxS, t);
                }

                Vector3 toTarget = targetPos - transform.position;
                float desiredAngle = Mathf.Atan2(toTarget.x, toTarget.z);
                float diff = Mathf.DeltaAngle(HeadingAngle * Mathf.Rad2Deg, desiredAngle * Mathf.Rad2Deg) * Mathf.Deg2Rad;
                float effectiveTurn = TurnRate * (Constants.MissileInitialSpeed / Mathf.Max(Constants.MissileInitialSpeed, Speed));
                HeadingAngle += Mathf.Clamp(diff, -effectiveTurn * dt, effectiveTurn * dt);
            }

            if (Type == MissileType.Stealth)
            {
                _stealthTimer += dt;
                float cycle = _stealthTimer % (Constants.StealthVisibleTime + Constants.StealthInvisibleTime);
                bool vis = cycle < Constants.StealthVisibleTime;
                if (vis != StealthVisible)
                {
                    StealthVisible = vis;
                    foreach (var r in _renderers)
                        if (r != null) r.enabled = vis;
                }
            }

            Vector3 dir = new Vector3(Mathf.Sin(HeadingAngle), 0f, Mathf.Cos(HeadingAngle));
            Vector3 nextPos = transform.position + dir * (Speed * dt);

            if (Type == MissileType.Bouncing)
            {
                float left = camFocus.x - viewHalfWidth;
                float right = camFocus.x + viewHalfWidth;
                float back = camFocus.z - viewHalfDepth;
                float front = camFocus.z + viewHalfDepth;
                bool bounced = false;
                if (nextPos.x < left || nextPos.x > right)
                {
                    HeadingAngle = -HeadingAngle;
                    nextPos.x = Mathf.Clamp(nextPos.x, left, right);
                    bounced = true;
                }
                if (nextPos.z < back || nextPos.z > front)
                {
                    HeadingAngle = Mathf.PI - HeadingAngle;
                    nextPos.z = Mathf.Clamp(nextPos.z, back, front);
                    bounced = true;
                }
                if (bounced)
                {
                    _bounceCount++;
                    if (_bounceCount > Constants.BouncingMissileMaxBounces)
                    {
                        IsAlive = false;
                        return;
                    }
                }
            }

            nextPos.y = 0f;
            transform.position = nextPos;
            transform.rotation = Quaternion.Euler(0f, HeadingAngle * Mathf.Rad2Deg, _spawnTime * 240f);
        }
    }
}
