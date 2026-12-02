using AirEscape.Data;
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

        private float _spawnTime;
        private float _remainingLifetime = float.MaxValue;
        private float _stealthTimer;
        private int _bounceCount;
        private bool _hardMode;
        private Transform _visualRoot;
        private Renderer[] _renderers;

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
        }

        private void BuildVisual()
        {
            if (_visualRoot != null) Destroy(_visualRoot.gameObject);
            _visualRoot = new GameObject("VisualRoot").transform;
            _visualRoot.SetParent(transform, false);

            Color bodyColor = Type switch
            {
                MissileType.Straight => Palette.MissileStraight,
                MissileType.Bouncing => Palette.MissileBouncing,
                MissileType.Cluster => Palette.MissileCluster,
                MissileType.Stealth => Palette.MissileStealth,
                _ => Palette.MissileRed
            };

            float s = IsClusterMini ? 0.65f : 1.0f;
            var bodyMat = VisualFactory3D.CreateLitMaterial(bodyColor, 0.5f, 0.7f, bodyColor, 0.8f);
            var tipMat = VisualFactory3D.CreateUnlitEmissive(Color.white, 1.5f);
            var finMat = VisualFactory3D.CreateLitMaterial(Palette.Hex(0x263238), 0.6f, 0.5f);

            VisualFactory3D.CreatePart(PrimitiveType.Cylinder, "Body", _visualRoot,
                Vector3.zero, new Vector3(90f, 0f, 0f), new Vector3(0.35f * s, 0.7f * s, 0.35f * s), bodyMat);
            VisualFactory3D.CreatePart(PrimitiveType.Sphere, "Warhead", _visualRoot,
                new Vector3(0f, 0f, 0.75f * s), Vector3.zero, new Vector3(0.32f * s, 0.32f * s, 0.45f * s), tipMat);
            VisualFactory3D.CreatePart(PrimitiveType.Cube, "FinsH", _visualRoot,
                new Vector3(0f, 0f, -0.55f * s), Vector3.zero, new Vector3(0.95f * s, 0.05f * s, 0.35f * s), finMat);
            VisualFactory3D.CreatePart(PrimitiveType.Cube, "FinsV", _visualRoot,
                new Vector3(0f, 0f, -0.55f * s), Vector3.zero, new Vector3(0.05f * s, 0.95f * s, 0.35f * s), finMat);

            var trail = gameObject.GetComponent<TrailRenderer>();
            if (trail == null) trail = gameObject.AddComponent<TrailRenderer>();
            trail.time = 0.45f;
            trail.startWidth = 0.22f * s;
            trail.endWidth = 0.02f;
            trail.sharedMaterial = VisualFactory3D.CreateUnlitEmissive(bodyColor, 1.2f);
            trail.Clear();

            _renderers = _visualRoot.GetComponentsInChildren<Renderer>();
        }

        public void Tick(float dt, Vector3 targetPos, float viewHalfWidth, float viewHalfDepth, Vector3 camFocus)
        {
            if (!IsAlive) return;
            _spawnTime += dt;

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
