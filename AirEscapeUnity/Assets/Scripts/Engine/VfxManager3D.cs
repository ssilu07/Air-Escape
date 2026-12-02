using AirEscape.Visuals;
using System.Collections.Generic;
using UnityEngine;

namespace AirEscape.Engine
{
    public class VfxManager3D : MonoBehaviour
    {
        private class ParticlePiece
        {
            public Transform Tf;
            public Vector3 Vel;
            public float Life;
            public float MaxLife;
        }

        private readonly List<ParticlePiece> _pieces = new();

        public void SpawnExplosion(Vector3 pos, Color color, int count = 16, float speed = 14f, float life = 0.55f)
        {
            var mat = VisualFactory3D.CreateUnlitEmissive(color, 2.2f);
            for (int i = 0; i < count; i++)
            {
                var go = VisualFactory3D.CreatePart(PrimitiveType.Cube, "VfxShard", transform,
                    pos, Random.insideUnitSphere * 360f, Vector3.one * Random.Range(0.28f, 0.58f), mat);
                Vector3 dir = Random.onUnitSphere;
                dir.y = Mathf.Abs(dir.y) * 0.6f;
                _pieces.Add(new ParticlePiece
                {
                    Tf = go.transform,
                    Vel = dir * Random.Range(speed * 0.4f, speed),
                    Life = life,
                    MaxLife = life
                });
            }
        }

        public void Tick(float dt)
        {
            for (int i = _pieces.Count - 1; i >= 0; i--)
            {
                var p = _pieces[i];
                p.Life -= dt;
                if (p.Life <= 0f || p.Tf == null)
                {
                    if (p.Tf != null) Destroy(p.Tf.gameObject);
                    _pieces.RemoveAt(i);
                    continue;
                }
                p.Tf.position += p.Vel * dt;
                p.Tf.Rotate(180f * dt, 240f * dt, 0f);
                float s = Mathf.Clamp01(p.Life / p.MaxLife) * 0.55f;
                p.Tf.localScale = Vector3.one * s;
            }
        }

        public void ClearAll()
        {
            foreach (var p in _pieces)
                if (p.Tf != null) Destroy(p.Tf.gameObject);
            _pieces.Clear();
        }
    }
}
