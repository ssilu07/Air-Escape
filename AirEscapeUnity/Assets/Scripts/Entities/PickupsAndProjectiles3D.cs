using AirEscape.Data;
using AirEscape.Visuals;
using UnityEngine;

namespace AirEscape.Entities
{
    public enum PowerUpType
    {
        Shield,
        SpeedBoost,
        SlowMotion,
        MissileJammer,
        DoubleScore,
        BulletShoot
    }

    public class Star3D : MonoBehaviour
    {
        public float Radius => Constants.StarRadius;
        public bool IsAlive { get; set; } = true;
        private float _timer;
        private Transform _visual;

        public void Initialize()
        {
            IsAlive = true;
            _timer = Random.value * 5f;
            if (_visual != null) Destroy(_visual.gameObject);
            _visual = new GameObject("VisualRoot").transform;
            _visual.SetParent(transform, false);

            var mat = VisualFactory3D.CreateLitMaterial(Palette.StarGold, 0.4f, 0.85f, Palette.StarGold, 1.8f);
            VisualFactory3D.CreatePart(PrimitiveType.Cube, "StarA", _visual, Vector3.zero, new Vector3(45f, 45f, 0f), Vector3.one * 1.15f, mat);
            VisualFactory3D.CreatePart(PrimitiveType.Cube, "StarB", _visual, Vector3.zero, new Vector3(0f, 45f, 45f), Vector3.one * 1.15f, mat);
        }

        public void Tick(float dt)
        {
            if (!IsAlive) return;
            _timer += dt;
            if (_visual != null)
            {
                _visual.localRotation = Quaternion.Euler(_timer * 90f, _timer * 140f, 0f);
                float bob = Mathf.Sin(_timer * 4f) * 0.2f;
                _visual.localPosition = new Vector3(0f, bob, 0f);
            }
        }
    }

    public class PowerUp3D : MonoBehaviour
    {
        public PowerUpType Type { get; private set; }
        public float Radius => Constants.PowerUpRadius;
        public float Lifetime { get; private set; }
        public bool IsAlive { get; set; } = true;

        private float _timer;
        private Transform _visual;
        private Renderer[] _renderers;

        public void Initialize(PowerUpType type)
        {
            Type = type;
            Lifetime = Constants.PowerUpDespawnTime;
            IsAlive = true;
            _timer = 0f;

            if (_visual != null) Destroy(_visual.gameObject);
            _visual = new GameObject("VisualRoot").transform;
            _visual.SetParent(transform, false);

            Color c = type switch
            {
                PowerUpType.Shield => Palette.ShieldBlue,
                PowerUpType.SpeedBoost => Palette.SpeedOrange,
                PowerUpType.SlowMotion => Palette.SlowPurple,
                PowerUpType.MissileJammer => Palette.JammerMagenta,
                PowerUpType.DoubleScore => Palette.DoubleGold,
                PowerUpType.BulletShoot => Palette.GunGreen,
                _ => Palette.ShieldBlue
            };

            var outerMat = VisualFactory3D.CreateTransparentMaterial(c, 0.35f, c, 1.4f);
            var coreMat = VisualFactory3D.CreateUnlitEmissive(c, 2.2f);
            VisualFactory3D.CreatePart(PrimitiveType.Sphere, "Aura", _visual, Vector3.zero, Vector3.zero, Vector3.one * 1.85f, outerMat);
            VisualFactory3D.CreatePart(PrimitiveType.Cube, "Core", _visual, Vector3.zero, new Vector3(35f, 45f, 20f), Vector3.one * 0.9f, coreMat);
            _renderers = _visual.GetComponentsInChildren<Renderer>();
        }

        public void Tick(float dt)
        {
            if (!IsAlive) return;
            _timer += dt;
            Lifetime -= dt;
            if (Lifetime <= 0f) { IsAlive = false; return; }

            if (_visual != null)
            {
                float pulse = 1f + 0.14f * Mathf.Sin(_timer * 5f);
                _visual.localScale = Vector3.one * pulse;
                _visual.localRotation = Quaternion.Euler(0f, _timer * 110f, 0f);
            }

            if (Lifetime < 3f)
            {
                bool show = ((int)(_timer * 8f) % 2) == 0;
                foreach (var r in _renderers) if (r != null) r.enabled = show;
            }
        }
    }

    public class PlayerBullet3D : MonoBehaviour
    {
        public float HeadingAngle { get; private set; }
        public float Radius => Constants.PlayerBulletRadius;
        public bool IsAlive { get; set; } = true;
        private float _life;

        public void Initialize(float heading)
        {
            HeadingAngle = heading;
            IsAlive = true;
            _life = 0f;
            transform.rotation = Quaternion.Euler(0f, heading * Mathf.Rad2Deg, 0f);

            if (transform.childCount == 0)
            {
                var mat = VisualFactory3D.CreateUnlitEmissive(Palette.BulletGreen, 2.4f);
                VisualFactory3D.CreatePart(PrimitiveType.Capsule, "Bolt", transform,
                    Vector3.zero, new Vector3(90f, 0f, 0f), new Vector3(0.22f, 0.45f, 0.22f), mat);
            }
        }

        public void Tick(float dt)
        {
            if (!IsAlive) return;
            _life += dt;
            if (_life > 2.2f) { IsAlive = false; return; }
            Vector3 dir = new Vector3(Mathf.Sin(HeadingAngle), 0f, Mathf.Cos(HeadingAngle));
            transform.position += dir * (Constants.PlayerBulletSpeed * dt);
        }
    }
}
