using AirEscape.Data;
using AirEscape.Visuals;
using UnityEngine;

namespace AirEscape.Level
{
    public class AirMine3D : MonoBehaviour
    {
        public float Radius => 1.3f;
        public bool IsAlive { get; set; } = true;
        public bool Triggered { get; private set; }

        private Vector3 _orbitCenter;
        private float _orbitRadius;
        private float _orbitSpeed;
        private float _orbitAngle;
        private bool _isOrbiting;
        private float _timer;
        private Renderer _coreRenderer;

        public void Initialize(Vector3 startPos, bool isOrbiting = false, Vector3 orbitCenter = default, float orbitRadius = 0f, float orbitSpeed = 0f, float initialAngle = 0f)
        {
            _isOrbiting = isOrbiting;
            _orbitCenter = orbitCenter;
            _orbitRadius = orbitRadius;
            _orbitSpeed = orbitSpeed;
            _orbitAngle = initialAngle;
            IsAlive = true;
            _timer = 0f;

            if (_isOrbiting)
            {
                transform.position = _orbitCenter + new Vector3(Mathf.Cos(_orbitAngle), 0f, Mathf.Sin(_orbitAngle)) * _orbitRadius;
            }
            else
            {
                transform.position = startPos;
            }

            if (transform.childCount == 0)
            {
                var bodyMat = VisualFactory3D.CreateLitMaterial(Palette.Hex(0x263238), 0.82f, 0.65f);
                var spikeMat = VisualFactory3D.CreateLitMaterial(Palette.Hex(0x475569), 0.85f, 0.7f);
                var coreMat = VisualFactory3D.CreateUnlitEmissive(Palette.MissileRed, 2.5f);

                VisualFactory3D.CreatePart(PrimitiveType.Sphere, "Shell", transform, Vector3.zero, Vector3.zero, Vector3.one * 2.15f, bodyMat);
                // Glowing red center sensor eyes front & back
                var eye = VisualFactory3D.CreatePart(PrimitiveType.Sphere, "Eye", transform, Vector3.zero, Vector3.zero, new Vector3(1.1f, 1.1f, 2.25f), coreMat);
                _coreRenderer = eye.GetComponent<Renderer>();

                // 10 radial spikes (matching Image 2 spiked mines!)
                var spikeMesh = ProceduralMeshBuilder.BuildConeZ("Mine_Spike", 0.22f, 0.65f, 8, true);
                Vector3[] dirs =
                {
                    Vector3.up, Vector3.down, Vector3.left, Vector3.right,
                    new Vector3(1f, 1f, 0f).normalized, new Vector3(-1f, 1f, 0f).normalized,
                    new Vector3(1f, -1f, 0f).normalized, new Vector3(-1f, -1f, 0f).normalized,
                    new Vector3(0f, 1f, 1f).normalized, new Vector3(0f, 1f, -1f).normalized
                };
                for (int i = 0; i < dirs.Length; i++)
                {
                    var rot = Quaternion.LookRotation(dirs[i]).eulerAngles;
                    VisualFactory3D.CreateMeshPart(spikeMesh, $"Spike_{i}", transform, dirs[i] * 1.0f, rot, Vector3.one, spikeMat);
                }
            }
        }

        public void Tick(float dt, Vector3 playerPos)
        {
            if (!IsAlive) return;
            _timer += dt;

            if (_isOrbiting && _orbitRadius > 0f)
            {
                _orbitAngle += _orbitSpeed * dt;
                transform.position = _orbitCenter + new Vector3(Mathf.Cos(_orbitAngle), 0f, Mathf.Sin(_orbitAngle)) * _orbitRadius;
                Triggered = Vector3.Distance(transform.position, playerPos) < 12f;
            }
            else
            {
                float dist = Vector3.Distance(transform.position, playerPos);
                if (dist < 13f)
                {
                    Triggered = true;
                    Vector3 dir = (playerPos - transform.position).normalized;
                    transform.position += dir * (3.4f * dt);
                }
                else
                {
                    Triggered = false;
                    transform.position += new Vector3(Mathf.Cos(_timer * 2f), 0f, Mathf.Sin(_timer * 2f)) * (0.6f * dt);
                }
            }

            transform.Rotate(0f, (Triggered ? 180f : 60f) * dt, 0f);
        }
    }

    public enum LaserGateMode
    {
        PulsingFull,
        StaticGap,
        SlidingGap,
        ClosingDoors
    }

    public class LaserGate3D : MonoBehaviour
    {
        public LaserGateMode Mode { get; private set; }
        public float ZPosition { get; private set; }
        public float XStart { get; private set; }
        public float XEnd { get; private set; }
        public bool IsBeamActive { get; private set; } = true;
        public bool IsAlive { get; set; } = true;

        private float _cyclePeriod = 3.6f;
        private float _activeRatio = 0.62f;
        private float _gapCenterFrac = 0.5f;
        private float _gapWidth = 15.5f;
        private float _slideSpeed = 0.9f;
        private float _timer;
        private float _gapLeft;
        private float _gapRight;

        private GameObject _leftBeam;
        private GameObject _rightBeam;
        private GameObject _leftBeacon;
        private GameObject _rightBeacon;

        public void Initialize(float zPos, float xStart, float xEnd, LaserGateMode mode, Color beamColor, float gapCenterFrac = 0.5f, float phaseOffset = 0f)
        {
            ZPosition = zPos;
            XStart = xStart;
            XEnd = xEnd;
            Mode = mode;
            _gapCenterFrac = gapCenterFrac;
            _timer = phaseOffset;
            IsAlive = true;
            transform.position = new Vector3((xStart + xEnd) * 0.5f, 0f, zPos);

            var pylonMat = VisualFactory3D.CreateLitMaterial(Palette.Hex(0x334155), 0.75f, 0.6f);
            var hazardMat = VisualFactory3D.CreateLitMaterial(Color.white, 0.35f, 0.65f, null, 0f, ProceduralMeshBuilder.GetHazardStripeTexture());
            var beamMat = VisualFactory3D.CreateUnlitEmissive(beamColor, 2.8f);
            var guideMat = VisualFactory3D.CreateUnlitEmissive(Palette.PlayerDefault, 2.2f);

            float lx = xStart - transform.position.x;
            float rx = xEnd - transform.position.x;
            float spanW = Mathf.Max(4f, rx - lx);

            // Tall armored pylons + yellow-black hazard blocks + overhead gantry arch (Image 2 style)
            VisualFactory3D.CreatePart(PrimitiveType.Cube, "PylonL", transform,
                new Vector3(lx, 1.8f, 0f), Vector3.zero, new Vector3(1.8f, 8.2f, 1.8f), pylonMat);
            VisualFactory3D.CreatePart(PrimitiveType.Cube, "PylonHazardL", transform,
                new Vector3(lx, 3.0f, 0f), Vector3.zero, new Vector3(1.96f, 2.2f, 1.96f), hazardMat);
            VisualFactory3D.CreatePart(PrimitiveType.Cube, "PylonR", transform,
                new Vector3(rx, 1.8f, 0f), Vector3.zero, new Vector3(1.8f, 8.2f, 1.8f), pylonMat);
            VisualFactory3D.CreatePart(PrimitiveType.Cube, "PylonHazardR", transform,
                new Vector3(rx, 3.0f, 0f), Vector3.zero, new Vector3(1.96f, 2.2f, 1.96f), hazardMat);
            VisualFactory3D.CreatePart(PrimitiveType.Cube, "ArchTop", transform,
                new Vector3((lx + rx) * 0.5f, 5.9f, 0f), Vector3.zero, new Vector3(spanW + 2.2f, 1.1f, 1.4f), pylonMat);
            VisualFactory3D.CreatePart(PrimitiveType.Cube, "EmitterL", transform,
                new Vector3(lx + 0.9f, 0f, 0f), Vector3.zero, new Vector3(0.6f, 1.1f, 1.1f), beamMat);
            VisualFactory3D.CreatePart(PrimitiveType.Cube, "EmitterR", transform,
                new Vector3(rx - 0.9f, 0f, 0f), Vector3.zero, new Vector3(0.6f, 1.1f, 1.1f), beamMat);

            _leftBeam = VisualFactory3D.CreatePart(PrimitiveType.Cube, "BeamL", transform, Vector3.zero, Vector3.zero, Vector3.one, beamMat);
            _rightBeam = VisualFactory3D.CreatePart(PrimitiveType.Cube, "BeamR", transform, Vector3.zero, Vector3.zero, Vector3.one, beamMat);

            _leftBeacon = VisualFactory3D.CreatePart(PrimitiveType.Sphere, "GuideL", transform, Vector3.zero, Vector3.zero, Vector3.one * 0.9f, guideMat);
            _rightBeacon = VisualFactory3D.CreatePart(PrimitiveType.Sphere, "GuideR", transform, Vector3.zero, Vector3.zero, Vector3.one * 0.9f, guideMat);

            RecomputeGap();
            UpdateVisuals();
        }

        public void Tick(float dt)
        {
            if (!IsAlive) return;
            _timer += dt;
            if (Mode == LaserGateMode.PulsingFull)
            {
                float cycle = _timer % _cyclePeriod;
                IsBeamActive = cycle < (_cyclePeriod * _activeRatio);
            }
            else
            {
                IsBeamActive = true;
                RecomputeGap();
            }
            UpdateVisuals();
        }

        private void RecomputeGap()
        {
            float totalW = Mathf.Max(20f, XEnd - XStart);
            float clampedGap = Mathf.Clamp(_gapWidth, 10.5f, totalW * 0.55f);
            float margin = clampedGap * 0.5f + 2.5f;

            if (Mode == LaserGateMode.StaticGap)
            {
                float cx = Mathf.Clamp(XStart + totalW * _gapCenterFrac, XStart + margin, XEnd - margin);
                _gapLeft = cx - clampedGap * 0.5f;
                _gapRight = cx + clampedGap * 0.5f;
            }
            else if (Mode == LaserGateMode.SlidingGap)
            {
                float t = 0.5f + 0.5f * Mathf.Sin(_timer * _slideSpeed);
                float cx = Mathf.Lerp(XStart + margin, XEnd - margin, t);
                _gapLeft = cx - clampedGap * 0.5f;
                _gapRight = cx + clampedGap * 0.5f;
            }
            else if (Mode == LaserGateMode.ClosingDoors)
            {
                float openFrac = 0.5f + 0.5f * Mathf.Sin(_timer * 1.4f);
                float curGap = Mathf.Lerp(2.5f, totalW * 0.48f, openFrac);
                float cx = (XStart + XEnd) * 0.5f;
                _gapLeft = cx - curGap * 0.5f;
                _gapRight = cx + curGap * 0.5f;
            }
        }

        private void UpdateVisuals()
        {
            float cx = transform.position.x;
            if (Mode == LaserGateMode.PulsingFull)
            {
                _leftBeacon.SetActive(false);
                _rightBeacon.SetActive(false);
                _rightBeam.SetActive(false);
                _leftBeam.SetActive(IsBeamActive);
                if (IsBeamActive)
                {
                    float w = XEnd - XStart;
                    _leftBeam.transform.localPosition = Vector3.zero;
                    _leftBeam.transform.localScale = new Vector3(w, 0.45f, 0.45f);
                }
            }
            else
            {
                _leftBeacon.SetActive(true);
                _rightBeacon.SetActive(true);
                _leftBeacon.transform.localPosition = new Vector3(_gapLeft - cx, 0f, 0f);
                _rightBeacon.transform.localPosition = new Vector3(_gapRight - cx, 0f, 0f);

                float lw = Mathf.Max(0.1f, _gapLeft - XStart);
                _leftBeam.SetActive(lw > 0.2f);
                _leftBeam.transform.localPosition = new Vector3((XStart + _gapLeft) * 0.5f - cx, 0f, 0f);
                _leftBeam.transform.localScale = new Vector3(lw, 0.45f, 0.45f);

                float rw = Mathf.Max(0.1f, XEnd - _gapRight);
                _rightBeam.SetActive(rw > 0.2f);
                _rightBeam.transform.localPosition = new Vector3((_gapRight + XEnd) * 0.5f - cx, 0f, 0f);
                _rightBeam.transform.localScale = new Vector3(rw, 0.45f, 0.45f);
            }
        }

        public bool CheckCollision(Vector3 pos, float radius)
        {
            if (!IsAlive || !IsBeamActive) return false;
            if (Mathf.Abs(pos.z - ZPosition) > radius + 0.45f) return false;
            if (Mode == LaserGateMode.PulsingFull) return true;
            return pos.x - radius < _gapLeft || pos.x + radius > _gapRight;
        }
    }

    public class RotatingLaser3D : MonoBehaviour
    {
        public float ArmLength { get; private set; }
        public int ArmCount { get; private set; }
        public float AngularSpeed { get; private set; }
        public float Radius => 1.4f;
        public bool IsAlive { get; set; } = true;

        private float _angle;
        private Transform _rotor;

        public void Initialize(Vector3 center, float armLength, int armCount, float angularSpeed, float initialAngle, Color beamColor)
        {
            transform.position = center;
            ArmLength = armLength;
            ArmCount = Mathf.Max(2, armCount);
            AngularSpeed = angularSpeed;
            _angle = initialAngle;
            IsAlive = true;

            var hubMat = VisualFactory3D.CreateLitMaterial(Palette.Hex(0x263238), 0.7f, 0.6f, beamColor, 0.8f);
            var beamMat = VisualFactory3D.CreateUnlitEmissive(beamColor, 2.3f);

            VisualFactory3D.CreatePart(PrimitiveType.Cylinder, "Hub", transform, Vector3.zero, Vector3.zero, new Vector3(2.4f, 1.2f, 2.4f), hubMat);

            _rotor = new GameObject("Rotor").transform;
            _rotor.SetParent(transform, false);
            for (int i = 0; i < ArmCount; i++)
            {
                float deg = i * (360f / ArmCount);
                Vector3 dir = Quaternion.Euler(0f, deg, 0f) * Vector3.forward;
                VisualFactory3D.CreatePart(PrimitiveType.Cube, $"Arm_{i}", _rotor,
                    dir * (ArmLength * 0.5f), new Vector3(0f, deg, 0f), new Vector3(0.45f, 0.45f, ArmLength), beamMat);
            }
        }

        public void Tick(float dt)
        {
            if (!IsAlive) return;
            _angle += AngularSpeed * dt;
            if (_rotor != null) _rotor.localRotation = Quaternion.Euler(0f, _angle * Mathf.Rad2Deg, 0f);
        }

        public bool CheckCollision(Vector3 targetPos, float targetRadius)
        {
            if (!IsAlive) return false;
            Vector2 p = new Vector2(targetPos.x, targetPos.z);
            Vector2 c = new Vector2(transform.position.x, transform.position.z);
            if (Vector2.Distance(p, c) < Radius + targetRadius) return true;

            float step = Mathf.PI * 2f / ArmCount;
            for (int i = 0; i < ArmCount; i++)
            {
                float a = _angle + i * step;
                Vector2 end = c + new Vector2(Mathf.Sin(a), Mathf.Cos(a)) * ArmLength;
                Vector2 seg = end - c;
                float lenSq = seg.sqrMagnitude;
                if (lenSq <= 0.001f) continue;
                float u = Mathf.Clamp01(Vector2.Dot(p - c, seg) / lenSq);
                Vector2 nearest = c + seg * u;
                if (Vector2.Distance(p, nearest) < targetRadius + 0.35f) return true;
            }
            return false;
        }
    }

    public class TurretShot3D : MonoBehaviour
    {
        public float HeadingAngle { get; private set; }
        public float Speed { get; private set; } = 23.5f;
        public float Radius => 0.6f;
        public bool IsAlive { get; set; } = true;
        private float _life;

        public void Initialize(Vector3 pos, float heading)
        {
            transform.position = pos;
            HeadingAngle = heading;
            IsAlive = true;
            _life = 0f;
            if (transform.childCount == 0)
            {
                var mat = VisualFactory3D.CreateUnlitEmissive(Palette.MissileCluster, 2.4f);
                VisualFactory3D.CreatePart(PrimitiveType.Sphere, "Plasma", transform, Vector3.zero, Vector3.zero, Vector3.one * 0.95f, mat);
            }
        }

        public void Tick(float dt)
        {
            if (!IsAlive) return;
            _life += dt;
            if (_life >= 3.2f) { IsAlive = false; return; }
            Vector3 dir = new Vector3(Mathf.Sin(HeadingAngle), 0f, Mathf.Cos(HeadingAngle));
            transform.position += dir * (Speed * dt);
        }
    }

    public class WallTurret3D : MonoBehaviour
    {
        public float Radius => 1.4f;
        public bool IsAlive { get; set; } = true;

        private float _fireInterval = 2.6f;
        private float _range = 49f;
        private float _fireTimer;
        private float _aimAngle;
        private Transform _barrel;
        private LineRenderer _sight;

        public void Initialize(Vector3 pos, bool isLeftWall, float fireInterval = 2.6f)
        {
            transform.position = pos;
            _fireInterval = fireInterval;
            _fireTimer = fireInterval * 0.55f;
            _aimAngle = isLeftWall ? Mathf.PI * 0.5f : -Mathf.PI * 0.5f;
            IsAlive = true;

            var baseMat = VisualFactory3D.CreateLitMaterial(Palette.Hex(0x37474F), 0.7f, 0.5f);
            var barrelMat = VisualFactory3D.CreateLitMaterial(Palette.Hex(0x90A4AE), 0.8f, 0.6f, Palette.MissileCluster, 0.8f);
            VisualFactory3D.CreatePart(PrimitiveType.Cylinder, "Base", transform, Vector3.zero, Vector3.zero, new Vector3(2.2f, 1.1f, 2.2f), baseMat);

            _barrel = new GameObject("BarrelPivot").transform;
            _barrel.SetParent(transform, false);
            VisualFactory3D.CreatePart(PrimitiveType.Cube, "Barrel", _barrel, new Vector3(0f, 0.3f, 1.1f), Vector3.zero, new Vector3(0.45f, 0.45f, 1.8f), barrelMat);

            _sight = gameObject.AddComponent<LineRenderer>();
            _sight.positionCount = 2;
            _sight.startWidth = 0.08f;
            _sight.endWidth = 0.08f;
            _sight.sharedMaterial = VisualFactory3D.CreateUnlitEmissive(Palette.MissileRed, 1.8f);
            _sight.enabled = false;
        }

        public bool Tick(float dt, Vector3 playerPos, out Vector3 spawnPos, out float shotAngle)
        {
            spawnPos = transform.position;
            shotAngle = _aimAngle;
            if (!IsAlive) return false;

            float dist = Vector3.Distance(transform.position, playerPos);
            if (dist > _range)
            {
                if (_sight != null) _sight.enabled = false;
                return false;
            }

            Vector3 toP = playerPos - transform.position;
            _aimAngle = Mathf.Atan2(toP.x, toP.z);
            if (_barrel != null) _barrel.localRotation = Quaternion.Euler(0f, _aimAngle * Mathf.Rad2Deg, 0f);

            _fireTimer -= dt;
            bool locking = _fireTimer < 0.65f;
            if (_sight != null)
            {
                _sight.enabled = locking;
                if (locking)
                {
                    _sight.SetPosition(0, transform.position);
                    _sight.SetPosition(1, playerPos);
                }
            }

            if (_fireTimer <= 0f)
            {
                _fireTimer = _fireInterval;
                Vector3 dir = new Vector3(Mathf.Sin(_aimAngle), 0f, Mathf.Cos(_aimAngle));
                spawnPos = transform.position + dir * 1.8f;
                shotAngle = _aimAngle;
                return true;
            }
            return false;
        }
    }

    public class WindZone3D : MonoBehaviour
    {
        public float ZBack { get; private set; }
        public float ZFront { get; private set; }
        public float ForceX { get; private set; }
        public bool IsAlive { get; set; } = true;

        public void Initialize(float zBack, float zFront, float centerX, float width, float forceX)
        {
            ZBack = zBack;
            ZFront = zFront;
            ForceX = forceX;
            IsAlive = true;
            float depth = Mathf.Abs(zFront - zBack);
            transform.position = new Vector3(centerX, -0.5f, (zBack + zFront) * 0.5f);

            var mat = VisualFactory3D.CreateTransparentMaterial(Palette.ShieldBlue, 0.14f, Palette.ShieldBlue, 0.6f);
            VisualFactory3D.CreatePart(PrimitiveType.Cube, "WindVolume", transform, Vector3.zero, Vector3.zero,
                new Vector3(width, 0.2f, depth), mat);
        }

        public bool ContainsZ(float z) => z >= ZBack && z <= ZFront;
    }

    public class LightningHazard3D : MonoBehaviour
    {
        public bool IsAlive { get; set; } = true;
        public bool IsWarning { get; private set; }
        public bool IsStriking { get; private set; }

        private Vector3 _start;
        private Vector3 _end;
        private float _interval;
        private float _timer;
        private LineRenderer _line;
        private Material _warnMat;
        private Material _strikeMat;

        public void Initialize(Vector3 start, Vector3 end, float interval = 5.0f)
        {
            _start = start;
            _end = end;
            _interval = interval;
            _timer = Random.value * 2f;
            IsAlive = true;

            _warnMat = VisualFactory3D.CreateUnlitEmissive(Palette.MissileRed, 1.8f);
            _strikeMat = VisualFactory3D.CreateUnlitEmissive(Palette.UiAccentCyan, 3.0f);

            _line = gameObject.AddComponent<LineRenderer>();
            _line.positionCount = 8;
            _line.enabled = false;
        }

        public void Tick(float dt)
        {
            if (!IsAlive) return;
            _timer += dt;
            float cycle = _timer % _interval;
            IsWarning = cycle >= (_interval - 1.0f) && cycle <= (_interval - 0.25f);
            IsStriking = cycle > (_interval - 0.25f);

            if (IsWarning)
            {
                _line.enabled = ((int)(_timer * 15f) % 2) == 0;
                _line.sharedMaterial = _warnMat;
                _line.startWidth = 0.14f;
                _line.endWidth = 0.14f;
                for (int i = 0; i < 8; i++)
                    _line.SetPosition(i, Vector3.Lerp(_start, _end, i / 7f));
            }
            else if (IsStriking)
            {
                _line.enabled = true;
                _line.sharedMaterial = _strikeMat;
                _line.startWidth = 0.55f;
                _line.endWidth = 0.55f;
                for (int i = 0; i < 8; i++)
                {
                    Vector3 p = Vector3.Lerp(_start, _end, i / 7f);
                    if (i > 0 && i < 7) p.z += Random.Range(-1.4f, 1.4f);
                    _line.SetPosition(i, p);
                }
            }
            else
            {
                _line.enabled = false;
            }
        }

        public bool CheckCollision(Vector3 pos, float radius)
        {
            if (!IsAlive || !IsStriking) return false;
            Vector2 p = new Vector2(pos.x, pos.z);
            Vector2 a = new Vector2(_start.x, _start.z);
            Vector2 b = new Vector2(_end.x, _end.z);
            Vector2 ab = b - a;
            float lenSq = ab.sqrMagnitude;
            if (lenSq <= 0.001f) return false;
            float u = Mathf.Clamp01(Vector2.Dot(p - a, ab) / lenSq);
            return Vector2.Distance(p, a + ab * u) < radius + 1.0f;
        }
    }

    public class FinishLine3D : MonoBehaviour
    {
        public float ZPosition { get; private set; }
        public bool IsLocked { get; set; }

        private Renderer _deckRenderer;
        private Material _lockedMat;
        private Material _openMat;

        public void Initialize(float zPos, float corridorWidth, bool locked)
        {
            ZPosition = zPos;
            IsLocked = locked;
            transform.position = new Vector3(0f, -0.4f, zPos);

            _lockedMat = VisualFactory3D.CreateLitMaterial(Palette.Hex(0x4A0010), 0.4f, 0.6f, Palette.MissileRed, 1.2f);
            _openMat = VisualFactory3D.CreateLitMaterial(Palette.Hex(0x0D47A1), 0.4f, 0.7f, Palette.PlayerDefault, 1.3f);

            var deck = VisualFactory3D.CreatePart(PrimitiveType.Cube, "CarrierDeck", transform,
                Vector3.zero, Vector3.zero, new Vector3(corridorWidth, 0.4f, 7.5f), locked ? _lockedMat : _openMat);
            _deckRenderer = deck.GetComponent<Renderer>();

            // Runway beacon pillars
            var beaconMat = VisualFactory3D.CreateUnlitEmissive(locked ? Palette.MissileRed : Palette.PlayerDefault, 2.2f);
            for (int i = -4; i <= 4; i++)
            {
                float bx = (corridorWidth * 0.45f) * (i / 4f);
                VisualFactory3D.CreatePart(PrimitiveType.Sphere, $"Beacon_{i}", transform,
                    new Vector3(bx, 0.6f, -3.5f), Vector3.zero, Vector3.one * 0.8f, beaconMat);
            }
        }

        public void SetLocked(bool locked)
        {
            IsLocked = locked;
            if (_deckRenderer != null)
                _deckRenderer.sharedMaterial = locked ? _lockedMat : _openMat;
        }

        public bool HasPlayerReached(Vector3 playerPos)
        {
            return !IsLocked && playerPos.z >= (ZPosition - 1.5f);
        }
    }
}
