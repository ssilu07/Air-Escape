using AirEscape.Data;
using AirEscape.Visuals;
using System.Collections.Generic;
using UnityEngine;
using UnityEngine.Rendering;
using UnityEngine.Rendering.Universal;

namespace AirEscape.Level
{
    /// <summary>
    /// Renders atmospheric deep-cobalt-to-horizon sky gradient, animated shimmering ocean waves,
    /// continuous procedural canyon ridges with waterfalls, soft clouds, and dynamic wave weather.
    /// </summary>
    public class BiomeEnvironment3D : MonoBehaviour
    {
        private Light _keyLight;
        private Volume _volume;
        private Transform _skyBackdrop;
        private Transform _oceanFloor;
        private Material _oceanMat;
        private Material _skyMat;

        private readonly List<Transform> _leftCanyonChunks = new();
        private readonly List<Transform> _rightCanyonChunks = new();
        private readonly List<Transform> _sceneryProps = new();

        private const float ChunkLengthZ = 80f;
        private const int ChunkCount = 4;
        private float _propSpanZ = 210f;
        private float _propSpreadX = 95f;

        private Color _baseHorizonCol;
        private Color _baseMidCol;
        private Color _baseTopCol;
        private Color _currentLightCol;
        private Color _targetLightCol;
        private Color _currentFogCol;
        private Color _targetFogCol;
        private float _flashBoost;

        public void SetupSceneLook(ThemeConfig theme, LevelBiome biome)
        {
            Color themeCol = biome != null ? biome.SkyMid : (theme != null ? theme.SkyColor : Palette.Hex(0x124B8A));
            bool isDefaultTeal = theme != null && theme.Id == 0 && biome == null;

            _baseTopCol = isDefaultTeal
                ? Palette.Hex(0x041232)
                : (biome != null ? biome.SkyTop : Color.Lerp(themeCol, Palette.Hex(0x04102C), 0.80f));
            _baseMidCol = isDefaultTeal
                ? Palette.Hex(0x0F478E)
                : Color.Lerp(themeCol, Palette.Hex(0x104A94), 0.45f);
            _baseHorizonCol = isDefaultTeal
                ? Palette.Hex(0x76E4FF)
                : Color.Lerp(_baseMidCol, new Color(0.70f, 0.94f, 1.0f), 0.60f);

            Color cloudCol = theme != null ? theme.CloudColor : Color.white;
            Color accentCol = biome != null ? biome.HudAccentColor : Palette.UiAccentCyan;

            if (Camera.main != null)
            {
                Camera.main.clearFlags = CameraClearFlags.SolidColor;
                Camera.main.backgroundColor = _baseTopCol;
                var camData = Camera.main.GetComponent<UniversalAdditionalCameraData>();
                if (camData != null) camData.renderPostProcessing = true;
            }

            _targetFogCol = Color.Lerp(_baseMidCol, _baseHorizonCol, 0.55f);
            _currentFogCol = _targetFogCol;
            _targetLightCol = Palette.KeyLightWarm;
            _currentLightCol = _targetLightCol;

            RenderSettings.fog = true;
            RenderSettings.fogMode = FogMode.ExponentialSquared;
            RenderSettings.fogColor = _currentFogCol;
            RenderSettings.fogDensity = 0.0012f;
            RenderSettings.ambientMode = AmbientMode.Trilight;
            RenderSettings.ambientSkyColor = _baseHorizonCol * 0.90f;
            RenderSettings.ambientEquatorColor = _baseMidCol * 0.85f;
            RenderSettings.ambientGroundColor = Palette.Hex(0x0A1626);

            SetupKeyLight();
            SetupVolume();
            RebuildSkyAndOcean(_baseTopCol, _baseMidCol, _baseHorizonCol, accentCol, biome != null ? biome.BgEffect : BiomeBgEffect.CoastalClouds);
            RebuildCanyonAndClouds(cloudCol, accentCol, biome != null ? biome.BgEffect : BiomeBgEffect.CoastalClouds);
        }

        public void SetWaveMood(int wave)
        {
            if (wave <= 1)
            {
                _targetLightCol = Palette.KeyLightWarm;
                _targetFogCol = Color.Lerp(_baseMidCol, _baseHorizonCol, 0.55f);
            }
            else if (wave == 2)
            {
                // Golden sunset warmth
                _targetLightCol = Color.Lerp(Palette.KeyLightWarm, Palette.Hex(0xFF9E58), 0.45f);
                _targetFogCol = Color.Lerp(_baseHorizonCol, Palette.Hex(0xFF8C42), 0.24f);
            }
            else
            {
                // Storm / overdrive contrast
                _targetLightCol = Color.Lerp(Palette.KeyLightWarm, Palette.Hex(0xA6D8FF), 0.45f);
                _targetFogCol = Color.Lerp(_baseMidCol, Palette.Hex(0x1E2F5A), 0.45f);
                TriggerLightningFlash(0.6f);
            }
        }

        public void TriggerLightningFlash(float intensity = 0.8f)
        {
            _flashBoost = Mathf.Max(_flashBoost, intensity);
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
            _keyLight.color = _currentLightCol;
            _keyLight.intensity = 1.50f;
            _keyLight.shadows = LightShadows.Soft;
            _keyLight.transform.rotation = Quaternion.Euler(40f, -30f, 0f);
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
            bloom.intensity.Override(0.58f);
            bloom.threshold.Override(0.92f);

            var vignette = profile.Add<Vignette>(true);
            vignette.intensity.Override(0.18f);

            var colorAdj = profile.Add<ColorAdjustments>(true);
            colorAdj.saturation.Override(16f);
            colorAdj.contrast.Override(10f);

            _volume.profile = profile;
        }

        private void RebuildSkyAndOcean(Color topCol, Color midCol, Color horizonCol, Color accentCol, BiomeBgEffect effect)
        {
            if (_skyBackdrop != null) Destroy(_skyBackdrop.gameObject);
            if (_oceanFloor != null) Destroy(_oceanFloor.gameObject);

            var skyTex = ProceduralMeshBuilder.GetSkyGradientTexture(topCol, midCol, horizonCol);
            _skyMat = VisualFactory3D.CreateUnlitTextured(skyTex, Color.white);
            var skyGo = VisualFactory3D.CreatePart(PrimitiveType.Cube, "SkyBackdrop", transform,
                new Vector3(0f, 52f, 170f), Vector3.zero, new Vector3(560f, 175f, 1f), _skyMat);
            _skyBackdrop = skyGo.transform;

            var oceanTex = ProceduralMeshBuilder.GetOceanTexture();
            Color waterTint = (effect == BiomeBgEffect.NeonSynthwave || effect == BiomeBgEffect.HexFortress)
                ? Palette.Hex(0x16244C)
                : Color.white;
            _oceanMat = VisualFactory3D.CreateLitMaterial(waterTint, 0.35f, 0.85f,
                (effect == BiomeBgEffect.NeonSynthwave ? accentCol : Palette.Hex(0x0E7490)) * 0.25f, 1.0f, oceanTex);
            _oceanMat.SetTextureScale("_BaseMap", new Vector2(14f, 14f));
            _oceanMat.mainTextureScale = new Vector2(14f, 14f);

            var oceanGo = VisualFactory3D.CreatePart(PrimitiveType.Cube, "OceanFloor", transform,
                new Vector3(0f, -22f, 75f), Vector3.zero, new Vector3(560f, 1f, 380f), _oceanMat);
            _oceanFloor = oceanGo.transform;
        }

        private void RebuildCanyonAndClouds(Color cloudColor, Color accentColor, BiomeBgEffect effect)
        {
            foreach (var p in _sceneryProps) if (p != null) Destroy(p.gameObject);
            foreach (var c in _leftCanyonChunks) if (c != null) Destroy(c.gameObject);
            foreach (var c in _rightCanyonChunks) if (c != null) Destroy(c.gameObject);
            _sceneryProps.Clear();
            _leftCanyonChunks.Clear();
            _rightCanyonChunks.Clear();

            bool isCyber = effect == BiomeBgEffect.NeonSynthwave || effect == BiomeBgEffect.HexFortress;
            var cloudMat = VisualFactory3D.CreateTransparentMaterial(cloudColor, 0.28f, cloudColor, 0.10f);
            var accentMat = VisualFactory3D.CreateUnlitEmissive(accentColor, 1.25f);
            var cliffMat = VisualFactory3D.CreateLitMaterial(
                isCyber ? Palette.Hex(0x1B1F3A) : Color.white, 0.12f, 0.35f,
                isCyber ? accentColor * 0.15f : null, 0.8f, ProceduralMeshBuilder.GetCliffTexture());
            var foliageMat = VisualFactory3D.CreateLitMaterial(
                isCyber ? Palette.Hex(0x241B4B) : Palette.Hex(0x2F8540), 0.08f, 0.42f);
            var waterfallMat = VisualFactory3D.CreateUnlitEmissive(Palette.Hex(0xA5F3FC), 1.60f);

            var leftMesh = ProceduralMeshBuilder.BuildCanyonWallChunk("CanyonChunk_L", ChunkLengthZ, 52f, 22f, -1f);
            var rightMesh = ProceduralMeshBuilder.BuildCanyonWallChunk("CanyonChunk_R", ChunkLengthZ, 52f, 22f, 1f);

            for (int i = 0; i < ChunkCount; i++)
            {
                float z = -40f + i * ChunkLengthZ;

                var lChunk = new GameObject($"CanyonL_{i}").transform;
                lChunk.SetParent(transform, false);
                lChunk.position = new Vector3(-38f, -21.8f, z);
                VisualFactory3D.CreateMeshPart(leftMesh, "Ridge", lChunk, Vector3.zero, Vector3.zero, Vector3.one, cliffMat);
                VisualFactory3D.CreatePart(PrimitiveType.Cube, "GrassBand", lChunk, new Vector3(-22f, 21f, ChunkLengthZ * 0.5f),
                    Vector3.zero, new Vector3(26f, 1.8f, ChunkLengthZ), isCyber ? accentMat : foliageMat);
                if (!isCyber && i % 2 == 0)
                    VisualFactory3D.CreatePart(PrimitiveType.Cube, "Waterfall", lChunk, new Vector3(-3f, 9f, ChunkLengthZ * 0.45f),
                        Vector3.zero, new Vector3(0.6f, 18f, 3.2f), waterfallMat);
                _leftCanyonChunks.Add(lChunk);

                var rChunk = new GameObject($"CanyonR_{i}").transform;
                rChunk.SetParent(transform, false);
                rChunk.position = new Vector3(38f, -21.8f, z);
                VisualFactory3D.CreateMeshPart(rightMesh, "Ridge", rChunk, Vector3.zero, Vector3.zero, Vector3.one, cliffMat);
                VisualFactory3D.CreatePart(PrimitiveType.Cube, "GrassBand", rChunk, new Vector3(22f, 21f, ChunkLengthZ * 0.5f),
                    Vector3.zero, new Vector3(26f, 1.8f, ChunkLengthZ), isCyber ? accentMat : foliageMat);
                if (!isCyber && i % 2 == 1)
                    VisualFactory3D.CreatePart(PrimitiveType.Cube, "Waterfall", rChunk, new Vector3(3f, 9f, ChunkLengthZ * 0.55f),
                        Vector3.zero, new Vector3(0.6f, 18f, 3.2f), waterfallMat);
                _rightCanyonChunks.Add(rChunk);
            }

            // Soft misty valley clouds floating around the canyon sides/depths
            for (int i = 0; i < 24; i++)
            {
                var go = new GameObject($"Cloud_{i}");
                go.transform.SetParent(transform, false);
                float x = Random.Range(-_propSpreadX, _propSpreadX);
                float y = (Mathf.Abs(x) < 28f) ? Random.Range(-15.5f, -8.5f) : Random.Range(-13f, 4f);
                float z = Random.Range(-25f, _propSpanZ);
                go.transform.position = new Vector3(x, y, z);

                if (isCyber)
                {
                    VisualFactory3D.CreatePart(PrimitiveType.Cube, "GridNode", go.transform, Vector3.zero,
                        new Vector3(0f, 45f, 0f), new Vector3(Random.Range(2.5f, 6f), 0.45f, Random.Range(2.5f, 6f)), accentMat);
                }
                else
                {
                    float s = Random.Range(5.5f, 11.5f);
                    VisualFactory3D.CreatePart(PrimitiveType.Sphere, "CloudA", go.transform, Vector3.zero, Vector3.zero,
                        new Vector3(s * 1.8f, s * 0.34f, s * 1.2f), cloudMat);
                    VisualFactory3D.CreatePart(PrimitiveType.Sphere, "CloudB", go.transform, new Vector3(s * 0.5f, s * 0.12f, 0.3f), Vector3.zero,
                        new Vector3(s * 1.1f, s * 0.28f, s * 0.9f), cloudMat);
                }
                _sceneryProps.Add(go.transform);
            }
        }

        public void UpdateScenery(Vector3 focusPos)
        {
            if (_skyBackdrop != null)
                _skyBackdrop.position = new Vector3(focusPos.x, 52f, focusPos.z + 170f);
            if (_oceanFloor != null)
                _oceanFloor.position = new Vector3(focusPos.x, -22f, focusPos.z + 75f);

            // Smooth wave lighting + ocean shimmer scroll
            float dt = Time.deltaTime;
            _currentLightCol = Color.Lerp(_currentLightCol, _targetLightCol, dt * 1.8f);
            _currentFogCol = Color.Lerp(_currentFogCol, _targetFogCol, dt * 1.8f);
            if (_flashBoost > 0f) _flashBoost = Mathf.Max(0f, _flashBoost - dt * 3.5f);

            if (_keyLight != null)
            {
                _keyLight.color = _currentLightCol;
                _keyLight.intensity = 1.50f + _flashBoost * 1.2f;
            }
            RenderSettings.fogColor = Color.Lerp(_currentFogCol, Color.white, _flashBoost * 0.35f);

            if (_oceanMat != null)
            {
                Vector2 off = new Vector2(Mathf.Sin(Time.time * 0.3f) * 0.12f, -Time.time * 0.08f);
                _oceanMat.SetTextureOffset("_BaseMap", off);
                _oceanMat.mainTextureOffset = off;
            }

            // Recycle continuous canyon chunks cleanly
            float totalSpan = ChunkLengthZ * ChunkCount;
            for (int i = 0; i < _leftCanyonChunks.Count; i++)
            {
                var lc = _leftCanyonChunks[i];
                if (lc != null && lc.position.z + ChunkLengthZ < focusPos.z - 35f)
                    lc.position = new Vector3(focusPos.x - 38f, lc.position.y, lc.position.z + totalSpan);
            }
            for (int i = 0; i < _rightCanyonChunks.Count; i++)
            {
                var rc = _rightCanyonChunks[i];
                if (rc != null && rc.position.z + ChunkLengthZ < focusPos.z - 35f)
                    rc.position = new Vector3(focusPos.x + 38f, rc.position.y, rc.position.z + totalSpan);
            }

            foreach (var p in _sceneryProps)
            {
                if (p == null) continue;
                if (p.position.z < focusPos.z - 28f)
                {
                    float x = focusPos.x + Random.Range(-_propSpreadX, _propSpreadX);
                    float y = (Mathf.Abs(x - focusPos.x) < 28f) ? Random.Range(-15.5f, -8.5f) : Random.Range(-13f, 4f);
                    p.position = new Vector3(x, y, focusPos.z + Random.Range(125f, _propSpanZ));
                }
            }
        }
    }
}
