using AirEscape.Visuals;
using UnityEngine;

namespace AirEscape.Level
{
    /// <summary>
    /// 3D curved flight corridor boundaries along +Z.
    /// Generates visible 3D energy rails and pylons that follow the S-curve.
    /// </summary>
    public class CorridorWall3D : MonoBehaviour
    {
        public float TargetDistance { get; private set; }
        public float CorridorWidth { get; private set; }
        public float HalfWidth => CorridorWidth * 0.5f;
        public float CurveAmplitude { get; private set; }
        public float CurveFreq { get; private set; }

        public void Initialize(LevelConfig cfg)
        {
            TargetDistance = cfg.TargetDistance;
            CorridorWidth = cfg.CorridorWidth;
            CurveAmplitude = cfg.CorridorCurveAmplitude;
            CurveFreq = cfg.CorridorCurveFreq;

            BuildCorridorGeometry(cfg.Biome);
        }

        public float GetCenterX(float z)
        {
            if (CurveAmplitude <= 0.001f || TargetDistance <= 0.001f) return 0f;
            float progress = Mathf.Clamp01(z / TargetDistance);
            float env = Mathf.Sin(progress * Mathf.PI);
            return Mathf.Sin(z * CurveFreq) * CurveAmplitude * env * env;
        }

        public float GetLeftX(float z) => GetCenterX(z) - HalfWidth;
        public float GetRightX(float z) => GetCenterX(z) + HalfWidth;

        private void BuildCorridorGeometry(LevelBiome biome)
        {
            Color accent = biome != null ? biome.WallAccentColor : Data.Palette.UiAccentCyan;
            Color wallCol = biome != null ? biome.WallZoneColor : Data.Palette.SkyDeep;
            wallCol.a = 1f;

            var railMat = VisualFactory3D.CreateUnlitEmissive(accent, 2.0f);
            var pylonMat = VisualFactory3D.CreateLitMaterial(wallCol, 0.5f, 0.6f, accent, 0.4f);

            var leftLine = new GameObject("LeftRail").AddComponent<LineRenderer>();
            leftLine.transform.SetParent(transform, false);
            var rightLine = new GameObject("RightRail").AddComponent<LineRenderer>();
            rightLine.transform.SetParent(transform, false);

            SetupRail(leftLine, railMat);
            SetupRail(rightLine, railMat);

            float step = 6f;
            float zStart = -25f;
            float zEnd = TargetDistance + 25f;
            int count = Mathf.CeilToInt((zEnd - zStart) / step) + 1;

            leftLine.positionCount = count;
            rightLine.positionCount = count;

            for (int i = 0; i < count; i++)
            {
                float z = zStart + i * step;
                float lx = GetLeftX(z);
                float rx = GetRightX(z);
                leftLine.SetPosition(i, new Vector3(lx, 0f, z));
                rightLine.SetPosition(i, new Vector3(rx, 0f, z));

                // Place 3D pylons every 24 units
                if (i % 4 == 0)
                {
                    VisualFactory3D.CreatePart(PrimitiveType.Cube, $"PylonL_{i}", transform,
                        new Vector3(lx - 1.2f, -0.5f, z), Vector3.zero, new Vector3(1.6f, 4.5f, 1.6f), pylonMat);
                    VisualFactory3D.CreatePart(PrimitiveType.Cube, $"PylonR_{i}", transform,
                        new Vector3(rx + 1.2f, -0.5f, z), Vector3.zero, new Vector3(1.6f, 4.5f, 1.6f), pylonMat);
                }
            }
        }

        private void SetupRail(LineRenderer lr, Material mat)
        {
            lr.startWidth = 0.45f;
            lr.endWidth = 0.45f;
            lr.sharedMaterial = mat;
            lr.useWorldSpace = true;
        }
    }
}
