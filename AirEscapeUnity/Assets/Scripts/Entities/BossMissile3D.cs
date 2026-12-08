using AirEscape.Data;
using AirEscape.Visuals;
using UnityEngine;

namespace AirEscape.Entities
{
    /// <summary>
    /// Multi-engine Crimson Sky-Fortress Titan Dreadnought that flies ahead in formation,
    /// sweeps a crimson targeting beam, and launches seeker salvos.
    /// </summary>
    public class BossMissile3D : MonoBehaviour
    {
        public int Hp { get; private set; }
        public int MaxHp { get; private set; }
        public float HeadingAngle { get; private set; }
        public float Radius => Constants.BossRadius * 1.15f;
        public bool IsAlive { get; set; } = true;

        public System.Action<Vector3, float> OnFireSalvo;

        private Transform _visualRoot;
        private Transform _vaneRing;
        private LineRenderer _laserSight;
        private float _pulseTimer;
        private float _salvoTimer = 2.6f;

        public void Initialize(float initialHeading, int maxHp = Constants.BossHp)
        {
            HeadingAngle = initialHeading;
            MaxHp = maxHp;
            Hp = maxHp;
            IsAlive = true;
            _pulseTimer = 0f;
            _salvoTimer = 2.6f;

            if (_visualRoot != null) Destroy(_visualRoot.gameObject);
            _visualRoot = new GameObject("VisualRoot").transform;
            _visualRoot.SetParent(transform, false);

            var armorMat = VisualFactory3D.CreateLitMaterial(Palette.Hex(0x8E1220), 0.65f, 0.75f, Palette.BossCrimson, 0.40f);
            var darkMat = VisualFactory3D.CreateLitMaterial(Palette.Hex(0x161B26), 0.78f, 0.65f);
            var coreMat = VisualFactory3D.CreateUnlitEmissive(Palette.BossCrimson, 2.8f);
            var flameMat = VisualFactory3D.CreateUnlitEmissive(Palette.Hex(0xFF7B00), 2.8f);

            // Central Dreadnought Warhead + Armored Wing Pods (3 glowing weak-point cores)
            var hullMesh = ProceduralMeshBuilder.BuildLatheZ("Boss_FortressHull", new[]
            {
                new Vector2(0.01f,  3.6f),
                new Vector2(0.75f,  2.4f),
                new Vector2(1.45f,  0.9f),
                new Vector2(1.60f, -0.8f),
                new Vector2(1.38f, -2.2f),
                new Vector2(0.95f, -2.7f)
            }, 24);
            VisualFactory3D.CreateMeshPart(hullMesh, "Hull", _visualRoot, Vector3.zero, Vector3.zero, Vector3.one, armorMat);

            // Twin Armored Wing Nacelles + Engines
            var wingMesh = ProceduralMeshBuilder.BuildExtrudedWingXZ("Boss_Wing", new[]
            {
                new Vector2(1.1f,  1.2f),
                new Vector2(4.4f, -0.8f),
                new Vector2(4.2f, -2.0f),
                new Vector2(1.1f, -1.6f)
            }, 0.22f);
            VisualFactory3D.CreateMeshPart(wingMesh, "WingR", _visualRoot, Vector3.zero, Vector3.zero, Vector3.one, darkMat);
            VisualFactory3D.CreateMeshPart(wingMesh, "WingL", _visualRoot, Vector3.zero, Vector3.zero, new Vector3(-1f, 1f, 1f), darkMat);

            var ringMesh = ProceduralMeshBuilder.BuildTorusZ("Boss_Ring", 1.56f, 0.13f, 24, 10);
            VisualFactory3D.CreateMeshPart(ringMesh, "RingFront", _visualRoot, new Vector3(0f, 0f, 0.8f), Vector3.zero, Vector3.one, coreMat);
            VisualFactory3D.CreateMeshPart(ringMesh, "RingBack", _visualRoot, new Vector3(0f, 0f, -0.9f), Vector3.zero, Vector3.one, coreMat);

            // 3 Engine Cores (Left, Center, Right)
            VisualFactory3D.CreatePart(PrimitiveType.Sphere, "CoreC", _visualRoot, new Vector3(0f, 0.2f, 2.0f), Vector3.zero, Vector3.one * 0.9f, coreMat);
            VisualFactory3D.CreatePart(PrimitiveType.Sphere, "CoreL", _visualRoot, new Vector3(-2.9f, 0.1f, -0.8f), Vector3.zero, Vector3.one * 0.78f, flameMat);
            VisualFactory3D.CreatePart(PrimitiveType.Sphere, "CoreR", _visualRoot, new Vector3(2.9f, 0.1f, -0.8f), Vector3.zero, Vector3.one * 0.78f, flameMat);

            var plumeMesh = ProceduralMeshBuilder.BuildConeZ("Boss_Plume", 0.92f, 2.5f, 16, false);
            VisualFactory3D.CreateMeshPart(plumeMesh, "ThrusterFlame", _visualRoot, new Vector3(0f, 0f, -3.7f), Vector3.zero, Vector3.one, flameMat);

            _vaneRing = new GameObject("VaneRing").transform;
            _vaneRing.SetParent(_visualRoot, false);
            var finMesh = ProceduralMeshBuilder.BuildExtrudedWingXZ("Boss_Fin", new[]
            {
                new Vector2(1.1f, -0.4f),
                new Vector2(2.6f, -1.6f),
                new Vector2(2.5f, -2.4f),
                new Vector2(1.1f, -2.1f)
            }, 0.14f);
            for (int i = 0; i < 4; i++)
            {
                float a = i * 90f + 45f;
                VisualFactory3D.CreateMeshPart(finMesh, $"Vane_{i}", _vaneRing, Vector3.zero, new Vector3(0f, 0f, a), Vector3.one, darkMat);
            }

            _laserSight = gameObject.GetComponent<LineRenderer>();
            if (_laserSight == null) _laserSight = gameObject.AddComponent<LineRenderer>();
            _laserSight.positionCount = 2;
            _laserSight.startWidth = 0.12f;
            _laserSight.endWidth = 0.06f;
            _laserSight.sharedMaterial = VisualFactory3D.CreateUnlitEmissive(Palette.MissileRed, 2.2f);
        }

        public bool TakeHit()
        {
            Hp--;
            if (Hp <= 0)
            {
                IsAlive = false;
                return true;
            }
            return false;
        }

        public void Tick(float dt, Vector3 targetPos)
        {
            if (!IsAlive) return;
            _pulseTimer += dt;

            // Fly in formation ahead of the player while weaving across the sky lane
            Vector3 desiredPos = new Vector3(Mathf.Sin(_pulseTimer * 0.75f) * 14f, 0.6f, targetPos.z + 28f);
            Vector3 toDesired = desiredPos - transform.position;
            float desiredHeading = Mathf.Atan2(toDesired.x, Mathf.Max(2f, toDesired.z));
            HeadingAngle = Mathf.Lerp(HeadingAngle, desiredHeading, dt * 4f);

            transform.position = Vector3.Lerp(transform.position, desiredPos, dt * 2.4f);
            transform.rotation = Quaternion.Euler(0f, 180f + Mathf.Sin(_pulseTimer * 0.75f) * 14f, Mathf.Cos(_pulseTimer * 0.75f) * 16f);

            if (_vaneRing != null)
                _vaneRing.localRotation = Quaternion.Euler(0f, 0f, _pulseTimer * 120f);

            float pulse = 1f + 0.05f * Mathf.Sin(_pulseTimer * 5f);
            if (_visualRoot != null) _visualRoot.localScale = Vector3.one * pulse;

            if (_laserSight != null)
            {
                _laserSight.enabled = ((int)(_pulseTimer * 10f) % 4) != 0;
                _laserSight.SetPosition(0, transform.position);
                _laserSight.SetPosition(1, targetPos);
            }

            _salvoTimer -= dt;
            if (_salvoTimer <= 0f)
            {
                _salvoTimer = 3.2f;
                float aim = Mathf.Atan2(targetPos.x - transform.position.x, targetPos.z - transform.position.z);
                OnFireSalvo?.Invoke(transform.position + new Vector3(-2.6f, 0f, -2.0f), aim - 0.18f);
                OnFireSalvo?.Invoke(transform.position + new Vector3(2.6f, 0f, -2.0f), aim + 0.18f);
            }
        }
    }
}
