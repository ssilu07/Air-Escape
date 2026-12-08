using AirEscape.Visuals;
using System.Collections.Generic;
using UnityEngine;

namespace AirEscape.Engine
{
    /// <summary>
    /// Object-pooled 3D VFX manager: explosive shards, smoke puffs, shockwave rings,
    /// star sparkles, and barrel-roll sonic rings with zero GC/Destroy churn.
    /// </summary>
    public class VfxManager3D : MonoBehaviour
    {
        private class ParticlePiece
        {
            public GameObject Go;
            public Transform Tf;
            public Renderer Rend;
            public Vector3 Vel;
            public float Life;
            public float MaxLife;
            public float StartScale;
            public float EndScale;
            public bool Active;
        }

        private class ShockRing
        {
            public GameObject Go;
            public Transform Tf;
            public Renderer Rend;
            public float Life;
            public float MaxLife;
            public float MaxScale;
            public bool Active;
        }

        private readonly List<ParticlePiece> _pieces = new(96);
        private readonly List<ShockRing> _rings = new(24);
        private readonly Dictionary<Color, Material> _matCache = new();

        private Material GetMat(Color color, float intensity = 2.2f)
        {
            Color key = new(
                Mathf.Round(color.r * 20f) / 20f,
                Mathf.Round(color.g * 20f) / 20f,
                Mathf.Round(color.b * 20f) / 20f,
                Mathf.Round(intensity * 10f) / 10f);
            if (_matCache.TryGetValue(key, out var m) && m != null) return m;
            m = VisualFactory3D.CreateUnlitEmissive(color, intensity);
            _matCache[key] = m;
            return m;
        }

        private ParticlePiece AcquirePiece(PrimitiveType type)
        {
            for (int i = 0; i < _pieces.Count; i++)
            {
                if (!_pieces[i].Active) return _pieces[i];
            }
            var go = VisualFactory3D.CreatePart(type, "VfxShard", transform, Vector3.zero, Vector3.zero, Vector3.one, GetMat(Color.white));
            var p = new ParticlePiece { Go = go, Tf = go.transform, Rend = go.GetComponent<Renderer>() };
            _pieces.Add(p);
            return p;
        }

        private ShockRing AcquireRing()
        {
            for (int i = 0; i < _rings.Count; i++)
            {
                if (!_rings[i].Active) return _rings[i];
            }
            var go = VisualFactory3D.CreatePart(PrimitiveType.Cylinder, "VfxRing", transform, Vector3.zero, Vector3.zero, Vector3.one, GetMat(Color.white));
            var r = new ShockRing { Go = go, Tf = go.transform, Rend = go.GetComponent<Renderer>() };
            _rings.Add(r);
            return r;
        }

        public void SpawnExplosion(Vector3 pos, Color color, int count = 16, float speed = 14f, float life = 0.55f)
        {
            var fireMat = GetMat(color, 2.5f);
            var smokeMat = GetMat(new Color(0.86f, 0.90f, 0.96f), 0.95f);

            for (int i = 0; i < count; i++)
            {
                bool isSmoke = (i % 3 == 2);
                var p = AcquirePiece(PrimitiveType.Cube);
                p.Active = true;
                p.Go.SetActive(true);
                p.Tf.position = pos;
                p.Tf.rotation = Random.rotation;
                p.Rend.sharedMaterial = isSmoke ? smokeMat : fireMat;

                Vector3 dir = Random.onUnitSphere;
                dir.y = Mathf.Abs(dir.y) * 0.65f;
                p.Vel = dir * Random.Range(speed * (isSmoke ? 0.25f : 0.45f), speed * (isSmoke ? 0.55f : 1.0f));
                p.Life = isSmoke ? life * 1.25f : life;
                p.MaxLife = p.Life;
                p.StartScale = isSmoke ? Random.Range(0.45f, 0.85f) : Random.Range(0.28f, 0.60f);
                p.EndScale = isSmoke ? p.StartScale * 1.6f : 0.02f;
                p.Tf.localScale = Vector3.one * p.StartScale;
            }

            if (count >= 12)
                SpawnRingBurst(pos, color, count >= 24 ? 7.5f : 4.6f, 0.36f);
        }

        public void SpawnStarSparkle(Vector3 pos, Color color)
        {
            var mat = GetMat(color, 2.8f);
            for (int i = 0; i < 8; i++)
            {
                float angle = (i / 8f) * Mathf.PI * 2f;
                Vector3 dir = new Vector3(Mathf.Cos(angle), 0.7f, Mathf.Sin(angle)).normalized;
                var p = AcquirePiece(PrimitiveType.Cube);
                p.Active = true;
                p.Go.SetActive(true);
                p.Tf.position = pos;
                p.Tf.rotation = Random.rotation;
                p.Rend.sharedMaterial = mat;
                p.Vel = dir * Random.Range(6f, 11f);
                p.Life = 0.32f;
                p.MaxLife = 0.32f;
                p.StartScale = 0.32f;
                p.EndScale = 0.02f;
                p.Tf.localScale = Vector3.one * p.StartScale;
            }
            SpawnRingBurst(pos, color, 3.2f, 0.24f);
        }

        public void SpawnSmokePuff(Vector3 pos, Color tint, float scale = 0.65f, float life = 0.42f)
        {
            var p = AcquirePiece(PrimitiveType.Cube);
            p.Active = true;
            p.Go.SetActive(true);
            p.Tf.position = pos + Random.insideUnitSphere * 0.25f;
            p.Tf.rotation = Random.rotation;
            p.Rend.sharedMaterial = GetMat(tint, 1.0f);
            p.Vel = new Vector3(Random.Range(-1.2f, 1.2f), Random.Range(0.5f, 1.8f), Random.Range(-1.5f, 0.5f));
            p.Life = life;
            p.MaxLife = life;
            p.StartScale = scale;
            p.EndScale = scale * 1.9f;
            p.Tf.localScale = Vector3.one * scale;
        }

        public void SpawnRingBurst(Vector3 pos, Color color, float maxScale = 4.5f, float life = 0.34f, float tiltZ = 0f)
        {
            var r = AcquireRing();
            r.Active = true;
            r.Go.SetActive(true);
            r.Tf.position = pos;
            r.Tf.rotation = Quaternion.Euler(0f, 0f, tiltZ);
            r.Rend.sharedMaterial = GetMat(color, 2.4f);
            r.Life = life;
            r.MaxLife = life;
            r.MaxScale = maxScale;
            r.Tf.localScale = new Vector3(0.6f, 0.08f, 0.6f);
        }

        public void Tick(float dt)
        {
            for (int i = 0; i < _pieces.Count; i++)
            {
                var p = _pieces[i];
                if (!p.Active) continue;
                p.Life -= dt;
                if (p.Life <= 0f || p.Tf == null)
                {
                    p.Active = false;
                    if (p.Go != null) p.Go.SetActive(false);
                    continue;
                }
                p.Tf.position += p.Vel * dt;
                p.Tf.Rotate(190f * dt, 240f * dt, 0f);
                float u = 1f - Mathf.Clamp01(p.Life / p.MaxLife);
                float s = Mathf.Lerp(p.StartScale, p.EndScale, u);
                p.Tf.localScale = Vector3.one * s;
            }

            for (int i = 0; i < _rings.Count; i++)
            {
                var r = _rings[i];
                if (!r.Active) continue;
                r.Life -= dt;
                if (r.Life <= 0f || r.Tf == null)
                {
                    r.Active = false;
                    if (r.Go != null) r.Go.SetActive(false);
                    continue;
                }
                float progress = 1f - Mathf.Clamp01(r.Life / r.MaxLife);
                float eased = 1f - Mathf.Pow(1f - progress, 3f);
                float diameter = Mathf.Lerp(0.6f, r.MaxScale, eased);
                float thickness = Mathf.Lerp(0.16f, 0.01f, progress);
                r.Tf.localScale = new Vector3(diameter, thickness, diameter);
            }
        }

        public void ClearAll()
        {
            for (int i = 0; i < _pieces.Count; i++)
            {
                _pieces[i].Active = false;
                if (_pieces[i].Go != null) _pieces[i].Go.SetActive(false);
            }
            for (int i = 0; i < _rings.Count; i++)
            {
                _rings[i].Active = false;
                if (_rings[i].Go != null) _rings[i].Go.SetActive(false);
            }
        }
    }
}
