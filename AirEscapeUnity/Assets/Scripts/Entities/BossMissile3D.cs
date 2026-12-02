using AirEscape.Data;
using AirEscape.Visuals;
using UnityEngine;

namespace AirEscape.Entities
{
    public class BossMissile3D : MonoBehaviour
    {
        public int Hp { get; private set; }
        public int MaxHp { get; private set; }
        public float HeadingAngle { get; private set; }
        public float Radius => Constants.BossRadius;
        public bool IsAlive { get; set; } = true;

        private Transform _visualRoot;
        private Transform _vaneRing;
        private LineRenderer _laserSight;
        private float _pulseTimer;

        public void Initialize(float initialHeading, int maxHp = Constants.BossHp)
        {
            HeadingAngle = initialHeading;
            MaxHp = maxHp;
            Hp = maxHp;
            IsAlive = true;
            _pulseTimer = 0f;

            if (_visualRoot != null) Destroy(_visualRoot.gameObject);
            _visualRoot = new GameObject("VisualRoot").transform;
            _visualRoot.SetParent(transform, false);

            var armorMat = VisualFactory3D.CreateLitMaterial(Palette.Hex(0x1A1A2E), 0.7f, 0.7f);
            var coreMat = VisualFactory3D.CreateUnlitEmissive(Palette.BossCrimson, 2.5f);
            var vaneMat = VisualFactory3D.CreateLitMaterial(Palette.Hex(0xFF3D00), 0.5f, 0.6f, Palette.Hex(0xFF3D00), 1.2f);

            VisualFactory3D.CreatePart(PrimitiveType.Sphere, "ArmorShell", _visualRoot,
                Vector3.zero, Vector3.zero, Vector3.one * 3.0f, armorMat);
            VisualFactory3D.CreatePart(PrimitiveType.Sphere, "EnergyCore", _visualRoot,
                Vector3.zero, Vector3.zero, Vector3.one * 1.9f, coreMat);

            _vaneRing = new GameObject("VaneRing").transform;
            _vaneRing.SetParent(_visualRoot, false);
            for (int i = 0; i < 4; i++)
            {
                float a = i * 90f;
                var vane = VisualFactory3D.CreatePart(PrimitiveType.Cube, $"Vane_{i}", _vaneRing,
                    Quaternion.Euler(0f, a, 0f) * Vector3.forward * 2.1f,
                    new Vector3(0f, a, 0f),
                    new Vector3(0.35f, 0.5f, 1.3f), vaneMat);
            }

            _laserSight = gameObject.GetComponent<LineRenderer>();
            if (_laserSight == null) _laserSight = gameObject.AddComponent<LineRenderer>();
            _laserSight.positionCount = 2;
            _laserSight.startWidth = 0.08f;
            _laserSight.endWidth = 0.08f;
            _laserSight.sharedMaterial = VisualFactory3D.CreateUnlitEmissive(Palette.MissileRed, 1.8f);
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

            Vector3 toTarget = targetPos - transform.position;
            float desired = Mathf.Atan2(toTarget.x, toTarget.z);
            float diff = Mathf.DeltaAngle(HeadingAngle * Mathf.Rad2Deg, desired * Mathf.Rad2Deg) * Mathf.Deg2Rad;
            HeadingAngle += Mathf.Clamp(diff, -Constants.BossTurnRate * dt, Constants.BossTurnRate * dt);

            Vector3 dir = new Vector3(Mathf.Sin(HeadingAngle), 0f, Mathf.Cos(HeadingAngle));
            Vector3 next = transform.position + dir * (Constants.BossSpeed * dt);
            next.y = 0f;
            transform.position = next;

            if (_vaneRing != null)
                _vaneRing.localRotation = Quaternion.Euler(0f, _pulseTimer * 110f, 0f);

            float pulse = 1f + 0.06f * Mathf.Sin(_pulseTimer * 5f);
            if (_visualRoot != null) _visualRoot.localScale = Vector3.one * pulse;

            if (_laserSight != null)
            {
                _laserSight.SetPosition(0, transform.position);
                _laserSight.SetPosition(1, targetPos);
            }
        }
    }
}
