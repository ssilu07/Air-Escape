using AirEscape.Data;
using AirEscape.Visuals;
using System.Collections.Generic;
using UnityEngine;
using UnityEngine.Rendering;
using UnityEngine.Rendering.Universal;

namespace AirEscape.Level
{
    /// <summary>
    /// Manages 3D lighting, URP post-processing Volume, biome sky/fog, and scrolling 3D clouds/props.
    /// </summary>
    public class BiomeEnvironment3D : MonoBehaviour
    {
        private Light _keyLight;
        private Volume _volume;
        private readonly List<Transform> _sceneryProps = new();
        private float _propSpanZ = 140f;
        private float _propSpreadX = 75f;

        public void SetupSceneLook(ThemeConfig theme, LevelBiome biome)
        {
            Color skyCol = biome != null ? biome.SkyMid : (theme != null ? theme.SkyColor : Palette.SkyMid);
            Color topCol = biome != null ? biome.SkyTop : (theme != null ? theme.SkyColor * 0.6f : Palette.SkyDeep);
            Color cloudCol = theme != null ? theme.CloudColor : Color.white;
            Color accentCol = biome != null ? biome.HudAccentColor : Palette.UiAccentCyan;

            // Camera background & exponential fog
            if (Camera.main != null)
            {
                Camera.main.clearFlags = CameraClearFlags.SolidColor;
                Camera.main.backgroundColor = topCol;
                var camData = Camera.main.GetComponent<UniversalAdditionalCameraData>();
                if (camData != null) camData.renderPostProcessing = true;
            }

            RenderSettings.fog = true;
            RenderSettings.fogMode = FogMode.ExponentialSquared;
            RenderSettings.fogColor = skyCol;
            RenderSettings.fogDensity = 0.0040f;
            RenderSettings.ambientMode = AmbientMode.Trilight;
            RenderSettings.ambientSkyColor = skyCol * 1.15f;
            RenderSettings.ambientEquatorColor = skyCol * 0.75f;
            RenderSettings.ambientGroundColor = Palette.ShadowCool;

            SetupKeyLight();
            SetupVolume();
            RebuildScenery(cloudCol, accentCol, biome != null ? biome.BgEffect : BiomeBgEffect.CoastalClouds);
        }

        private void SetupKeyLight()
        {
            if (_keyLight == null)
            {
                _keyLight = FindFirstObjectByType<Light>();
                if (_keyLight == null)
                {
                    var go = new GameObject("DirectionalKeyLight");
                    go.transform.SetParent(transform, false);
                    _keyLight = go.AddComponent<Light>();
                    _keyLight.type = LightType.Directional;
                }
            }
            _keyLight.color = Palette.KeyLightWarm;
            _keyLight.intensity = 1.25f;
            _keyLight.shadows = LightShadows.Soft;
            _keyLight.transform.rotation = Quaternion.Euler(45f, -35f, 0f);
        }

        private void SetupVolume()
        {
            if (_volume == null)
            {
                _volume = FindFirstObjectByType<Volume>();
                if (_volume == null)
                {
                    var go = new GameObject("GlobalPostVolume");
                    go.transform.SetParent(transform, false);
                    _volume = go.AddComponent<Volume>();
                    _volume.isGlobal = true;
                }
            }

            var profile = ScriptableObject.CreateInstance<VolumeProfile>();
            var tone = profile.Add<Tonemapping>(true);
            tone.mode.Override(TonemappingMode.ACES);

            var bloom = profile.Add<Bloom>(true);
            bloom.intensity.Override(0.45f);
            bloom.threshold.Override(1.0f);

            var vignette = profile.Add<Vignette>(true);
            vignette.intensity.Override(0.22f);

            var colorAdj = profile.Add<ColorAdjustments>(true);
            colorAdj.saturation.Override(12f);
            colorAdj.contrast.Override(8f);

            _volume.profile = profile;
        }

        private void RebuildScenery(Color cloudColor, Color accentColor, BiomeBgEffect effect)
        {
            foreach (var p in _sceneryProps)
                if (p != null) Destroy(p.gameObject);
            _sceneryProps.Clear();

            var cloudMat = VisualFactory3D.CreateTransparentMaterial(cloudColor, 0.42f);
            var accentMat = VisualFactory3D.CreateUnlitEmissive(accentColor, 1.1f);

            for (int i = 0; i < 36; i++)
            {
                var go = new GameObject($"Scenery_{i}");
                go.transform.SetParent(transform, false);
                float x = Random.Range(-_propSpreadX, _propSpreadX);
                float y = Random.Range(-18f, -6f);
                float z = Random.Range(-30f, _propSpanZ);
                go.transform.position = new Vector3(x, y, z);

                if (effect == BiomeBgEffect.NeonSynthwave || effect == BiomeBgEffect.HexFortress)
                {
                    VisualFactory3D.CreatePart(PrimitiveType.Cube, "GridNode", go.transform, Vector3.zero,
                        new Vector3(0f, 45f, 0f), new Vector3(Random.Range(2f, 5f), 0.4f, Random.Range(2f, 5f)), accentMat);
                }
                else
                {
                    float s = Random.Range(3f, 8f);
                    VisualFactory3D.CreatePart(PrimitiveType.Sphere, "CloudA", go.transform, Vector3.zero, Vector3.zero,
                        new Vector3(s * 1.4f, s * 0.55f, s), cloudMat);
                    VisualFactory3D.CreatePart(PrimitiveType.Sphere, "CloudB", go.transform, new Vector3(s * 0.5f, 0.2f, 0.3f), Vector3.zero,
                        new Vector3(s * 0.9f, s * 0.45f, s * 0.8f), cloudMat);
                }
                _sceneryProps.Add(go.transform);
            }
        }

        public void UpdateScenery(Vector3 focusPos)
        {
            foreach (var p in _sceneryProps)
            {
                if (p == null) continue;
                if (p.position.z < focusPos.z - 35f)
                {
                    p.position = new Vector3(
                        focusPos.x + Random.Range(-_propSpreadX, _propSpreadX),
                        p.position.y,
                        focusPos.z + Random.Range(80f, _propSpanZ)
                    );
                }
            }
        }
    }
}
