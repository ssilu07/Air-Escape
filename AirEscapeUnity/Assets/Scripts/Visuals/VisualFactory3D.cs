using AirEscape.Data;
using AirEscape.Entities;
using UnityEngine;

namespace AirEscape.Visuals
{
    /// <summary>
    /// Creates URP-compatible materials and realistic 5th-Gen Stealth Fighter Jet + 5 Missile Variants + Titan Boss.
    /// Zero GameObject.CreatePrimitive calls = zero stripped-collider warnings in WebGL!
    /// </summary>
    public static class VisualFactory3D
    {
        private static Material _litTemplate;
        private static Material _unlitTemplate;

        private static Material GetLitTemplate()
        {
            if (_litTemplate == null)
                _litTemplate = Resources.Load<Material>("Materials/UrpLitTemplate");
            if (_litTemplate == null)
            {
                var shader = Shader.Find("Universal Render Pipeline/Lit") ?? Shader.Find("Standard");
                if (shader != null) _litTemplate = new Material(shader);
            }
            return _litTemplate;
        }

        private static Material GetUnlitTemplate()
        {
            if (_unlitTemplate == null)
                _unlitTemplate = Resources.Load<Material>("Materials/UrpUnlitTemplate");
            if (_unlitTemplate == null)
            {
                var shader = Shader.Find("Universal Render Pipeline/Unlit") ?? Shader.Find("Unlit/Color");
                if (shader != null) _unlitTemplate = new Material(shader);
            }
            return _unlitTemplate != null ? _unlitTemplate : GetLitTemplate();
        }

        public static Material CreateLitMaterial(Color color, float metallic = 0.25f, float smoothness = 0.65f, Color? emission = null, float emissionIntensity = 1.5f, Texture2D mainTex = null)
        {
            var mat = new Material(GetLitTemplate());
            mat.SetColor("_BaseColor", color);
            mat.color = color;
            mat.SetFloat("_Metallic", metallic);
            mat.SetFloat("_Smoothness", smoothness);
            if (mainTex != null)
            {
                mat.SetTexture("_BaseMap", mainTex);
                mat.mainTexture = mainTex;
            }
            if (emission.HasValue)
            {
                mat.EnableKeyword("_EMISSION");
                mat.SetColor("_EmissionColor", emission.Value * emissionIntensity);
            }
            return mat;
        }

        public static Material CreateTransparentMaterial(Color color, float alpha, Color? emission = null, float emissionIntensity = 1.2f)
        {
            var mat = new Material(GetLitTemplate());
            Color c = new Color(color.r, color.g, color.b, alpha);
            mat.SetColor("_BaseColor", c);
            mat.color = c;
            mat.SetFloat("_Surface", 1f);
            mat.SetFloat("_Blend", 0f);
            mat.SetInt("_SrcBlend", (int)UnityEngine.Rendering.BlendMode.SrcAlpha);
            mat.SetInt("_DstBlend", (int)UnityEngine.Rendering.BlendMode.OneMinusSrcAlpha);
            mat.SetInt("_ZWrite", 0);
            mat.EnableKeyword("_SURFACE_TYPE_TRANSPARENT");
            mat.renderQueue = 3000;
            if (emission.HasValue)
            {
                mat.EnableKeyword("_EMISSION");
                mat.SetColor("_EmissionColor", emission.Value * emissionIntensity);
            }
            return mat;
        }

        public static Material CreateUnlitEmissive(Color color, float intensity = 2.0f)
        {
            var mat = new Material(GetUnlitTemplate());
            Color hdr = color * intensity;
            mat.SetColor("_BaseColor", hdr);
            mat.color = hdr;
            return mat;
        }

        public static GameObject CreateMeshPart(Mesh mesh, string name, Transform parent, Vector3 localPos, Vector3 localEuler, Vector3 localScale, Material mat)
        {
            var go = new GameObject(name);
            go.transform.SetParent(parent, false);
            go.transform.localPosition = localPos;
            go.transform.localEulerAngles = localEuler;
            go.transform.localScale = localScale;
            var mf = go.AddComponent<MeshFilter>();
            mf.sharedMesh = mesh;
            var mr = go.AddComponent<MeshRenderer>();
            mr.sharedMaterial = mat;
            return go;
        }

        public static GameObject CreatePart(PrimitiveType type, string name, Transform parent, Vector3 localPos, Vector3 localEuler, Vector3 localScale, Material mat)
        {
            var mesh = ProceduralMeshBuilder.GetPrimitiveMesh(type);
            return CreateMeshPart(mesh, name, parent, localPos, localEuler, localScale, mat);
        }

        /// <summary>
        /// Builds the realistic 5th-Gen Stealth Fighter Jet (F-22 / Rafale / Su-57 inspired) facing +Z.
        /// Tinted with the selected PlaneConfig squadron accent while preserving metallic stealth realism.
        /// </summary>
        public static Transform BuildPlaneVisual(Transform parent, PlaneConfig cfg)
        {
            var root = new GameObject("VisualRoot").transform;
            root.SetParent(parent, false);
            root.localScale = Vector3.one * 0.72f; // Sized crisply for 3D flight readability

            var panelTex = ProceduralMeshBuilder.GetJetPanelTexture();
            Color hullTint = Color.Lerp(new Color(0.85f, 0.90f, 0.95f), cfg.ColorPrimary, 0.25f);
            var matAirframe = CreateLitMaterial(hullTint, 0.62f, 0.68f, null, 0f, panelTex);
            var matStealthDark = CreateLitMaterial(Palette.Hex(0x1E293B), 0.72f, 0.60f);
            var matAccent = CreateLitMaterial(cfg.ColorPrimary, 0.45f, 0.80f, cfg.ColorPrimary, 0.35f);
            var matRadome = CreateLitMaterial(Palette.Hex(0x0F172A), 0.25f, 0.45f);
            var matNozzle = CreateLitMaterial(Palette.Hex(0x334155), 0.92f, 0.75f);
            var matGoldGlass = CreateTransparentMaterial(Palette.Hex(0xF59E0B), 0.78f, Palette.Hex(0xF59E0B), 0.45f);
            var matTitanium = CreateLitMaterial(Palette.Hex(0x94A3B8), 0.85f, 0.75f);
            var matGlowOrange = CreateUnlitEmissive(Palette.Hex(0xFF6D00), 2.4f);
            var matGlowCyan = CreateUnlitEmissive(Palette.Hex(0x38BDF8), 2.2f);
            var matGlowCore = CreateUnlitEmissive(Palette.Hex(0xFFEDD5), 2.8f);
            var matGlowRed = CreateUnlitEmissive(Palette.MissileRed, 2.2f);
            var matGlowGreen = CreateUnlitEmissive(Palette.PlayerDefault, 2.2f);

            // 1. Sculpted Lathe Fuselage (+Z forward)
            var fuseMesh = ProceduralMeshBuilder.BuildLatheZ("Jet_Fuselage", new[]
            {
                new Vector2(0.001f, 2.75f),
                new Vector2(0.10f,  2.40f),
                new Vector2(0.21f,  1.92f),
                new Vector2(0.33f,  1.32f),
                new Vector2(0.42f,  0.60f),
                new Vector2(0.46f, -0.15f),
                new Vector2(0.44f, -1.08f),
                new Vector2(0.38f, -1.78f),
                new Vector2(0.30f, -2.02f)
            }, 24, 1.16f, 0.62f);
            CreateMeshPart(fuseMesh, "Fuselage", root, Vector3.zero, Vector3.zero, Vector3.one, matAirframe);

            // Radome Nose Cone + Pitot Tube
            var radomeMesh = ProceduralMeshBuilder.BuildConeZ("Jet_Radome", 0.165f, 0.72f, 20, true);
            CreateMeshPart(radomeMesh, "Radome", root, new Vector3(0f, 0f, 2.44f), Vector3.zero, new Vector3(1.14f, 0.64f, 1f), matRadome);
            CreatePart(PrimitiveType.Cylinder, "Pitot", root, new Vector3(0f, 0f, 2.94f), new Vector3(90f, 0f, 0f), new Vector3(0.025f, 0.34f, 0.025f), matTitanium);

            // Dorsal Spine + Twin Engine Nacelles
            CreatePart(PrimitiveType.Cube, "DorsalSpine", root, new Vector3(0f, 0.22f, -0.85f), Vector3.zero, new Vector3(0.36f, 0.22f, 2.1f), matAirframe);
            CreatePart(PrimitiveType.Cylinder, "NacelleL", root, new Vector3(-0.24f, -0.02f, -0.88f), new Vector3(90f, 0f, 0f), new Vector3(0.42f, 1.85f, 0.34f), matAirframe);
            CreatePart(PrimitiveType.Cylinder, "NacelleR", root, new Vector3(0.24f, -0.02f, -0.88f), new Vector3(90f, 0f, 0f), new Vector3(0.42f, 1.85f, 0.34f), matAirframe);

            // Side DSI Air Intakes
            CreatePart(PrimitiveType.Cube, "IntakeL", root, new Vector3(-0.52f, -0.04f, 0.14f), new Vector3(0f, 5f, 0f), new Vector3(0.34f, 0.24f, 1.48f), matStealthDark);
            CreatePart(PrimitiveType.Cube, "IntakeR", root, new Vector3(0.52f, -0.04f, 0.14f), new Vector3(0f, -5f, 0f), new Vector3(0.34f, 0.24f, 1.48f), matStealthDark);

            // 2. Cockpit Interior + Gold-Iridium Stealth Canopy + HUD
            CreatePart(PrimitiveType.Cube, "CockpitTub", root, new Vector3(0f, 0.16f, 0.88f), Vector3.zero, new Vector3(0.34f, 0.14f, 1.0f), matRadome);
            CreatePart(PrimitiveType.Sphere, "PilotHelmet", root, new Vector3(0f, 0.34f, 0.68f), Vector3.zero, Vector3.one * 0.18f, matTitanium);
            CreatePart(PrimitiveType.Cube, "HudCombiner", root, new Vector3(0f, 0.31f, 1.22f), new Vector3(-30f, 0f, 0f), new Vector3(0.14f, 0.12f, 0.02f), matGlowGreen);
            CreatePart(PrimitiveType.Sphere, "CanopyGold", root, new Vector3(0f, 0.26f, 0.84f), Vector3.zero, new Vector3(0.48f, 0.38f, 1.38f), matGoldGlass);

            // 3. Swept Airfoil Delta Wings + Squadron Stripes + Forward Canards
            var wingRMesh = ProceduralMeshBuilder.BuildExtrudedWingXZ("Jet_WingR", new[]
            {
                new Vector2(0.40f,  0.65f),
                new Vector2(2.65f, -0.62f),
                new Vector2(2.65f, -1.08f),
                new Vector2(0.40f, -0.92f)
            }, 0.085f);
            CreateMeshPart(wingRMesh, "WingR", root, new Vector3(0f, -0.02f, 0f), Vector3.zero, Vector3.one, matAirframe);
            CreateMeshPart(wingRMesh, "WingL", root, new Vector3(0f, -0.02f, 0f), Vector3.zero, new Vector3(-1f, 1f, 1f), matAirframe);

            // Squadron Accent Wing Stripes
            CreatePart(PrimitiveType.Cube, "StripeL", root, new Vector3(-1.42f, 0.03f, -0.45f), new Vector3(0f, -25f, 0f), new Vector3(0.95f, 0.02f, 0.16f), matAccent);
            CreatePart(PrimitiveType.Cube, "StripeR", root, new Vector3(1.42f, 0.03f, -0.45f), new Vector3(0f, 25f, 0f), new Vector3(0.95f, 0.02f, 0.16f), matAccent);

            // Forward Maneuver Canards
            var canardMesh = ProceduralMeshBuilder.BuildExtrudedWingXZ("Jet_CanardR", new[]
            {
                new Vector2(0.36f, 1.38f),
                new Vector2(0.98f, 1.02f),
                new Vector2(0.95f, 0.86f),
                new Vector2(0.36f, 0.96f)
            }, 0.045f);
            CreateMeshPart(canardMesh, "CanardR", root, new Vector3(0f, 0.04f, 0f), Vector3.zero, Vector3.one, matStealthDark);
            CreateMeshPart(canardMesh, "CanardL", root, new Vector3(0f, 0.04f, 0f), Vector3.zero, new Vector3(-1f, 1f, 1f), matStealthDark);

            // Wingtip Sidewinder Missiles + Nav Lights
            for (int side = -1; side <= 1; side += 2)
            {
                float wx = side * 2.68f;
                CreatePart(PrimitiveType.Cube, "Rail", root, new Vector3(wx, -0.01f, -0.82f), Vector3.zero, new Vector3(0.06f, 0.07f, 0.95f), matStealthDark);
                CreatePart(PrimitiveType.Cylinder, "TipMissile", root, new Vector3(wx + side * 0.06f, -0.01f, -0.78f), new Vector3(90f, 0f, 0f), new Vector3(0.08f, 0.88f, 0.08f), matTitanium);
                CreatePart(PrimitiveType.Sphere, "NavLight", root, new Vector3(wx, 0.04f, -0.45f), Vector3.zero, Vector3.one * 0.09f, side < 0 ? matGlowRed : matGlowGreen);
            }

            // 4. Twin Canted Stealth Vertical Tails + Horizontal Stabilators
            var vTailMesh = ProceduralMeshBuilder.BuildExtrudedWingXZ("Jet_VTail", new[]
            {
                new Vector2(0f,  0.0f),
                new Vector2(0.95f, -0.45f),
                new Vector2(0.95f, -0.85f),
                new Vector2(0f, -1.05f)
            }, 0.055f);
            CreateMeshPart(vTailMesh, "VTailR", root, new Vector3(0.42f, 0.14f, -1.05f), new Vector3(0f, 0f, 70f), Vector3.one, matAirframe);
            CreateMeshPart(vTailMesh, "VTailL", root, new Vector3(-0.42f, 0.14f, -1.05f), new Vector3(0f, 0f, 110f), Vector3.one, matAirframe);

            var stabMesh = ProceduralMeshBuilder.BuildExtrudedWingXZ("Jet_StabR", new[]
            {
                new Vector2(0.32f, -1.28f),
                new Vector2(1.42f, -1.78f),
                new Vector2(1.38f, -2.08f),
                new Vector2(0.32f, -1.94f)
            }, 0.05f);
            CreateMeshPart(stabMesh, "StabR", root, Vector3.zero, Vector3.zero, Vector3.one, matAirframe);
            CreateMeshPart(stabMesh, "StabL", root, Vector3.zero, Vector3.zero, new Vector3(-1f, 1f, 1f), matAirframe);

            // 5. Twin Vectored-Thrust Nozzles (10 Titanium Petals Each + Dual Shock-Diamond Afterburner)
            var plumeOuterMesh = ProceduralMeshBuilder.BuildConeZ("Jet_PlumeOuter", 0.14f, 0.90f, 14, false);
            var plumeCoreMesh = ProceduralMeshBuilder.BuildConeZ("Jet_PlumeCore", 0.08f, 0.55f, 12, false);
            for (int side = -1; side <= 1; side += 2)
            {
                var noz = new GameObject($"Nozzle_{(side < 0 ? "L" : "R")}").transform;
                noz.SetParent(root, false);
                noz.localPosition = new Vector3(side * 0.24f, -0.02f, -1.98f);

                CreatePart(PrimitiveType.Cylinder, "Shroud", noz, Vector3.zero, new Vector3(90f, 0f, 0f), new Vector3(0.40f, 0.24f, 0.40f), matNozzle);
                for (int p = 0; p < 10; p++)
                {
                    float a = p * (360f / 10f);
                    float rad = a * Mathf.Deg2Rad;
                    CreatePart(PrimitiveType.Cube, $"Petal_{p}", noz,
                        new Vector3(Mathf.Cos(rad) * 0.165f, Mathf.Sin(rad) * 0.165f, -0.18f),
                        new Vector3(0f, 0f, a + 90f), new Vector3(0.07f, 0.022f, 0.32f), matNozzle);
                }
                CreatePart(PrimitiveType.Cylinder, "CoreGlow", noz, new Vector3(0f, 0f, -0.16f), new Vector3(90f, 0f, 0f), new Vector3(0.24f, 0.08f, 0.24f), matGlowOrange);
                CreateMeshPart(plumeOuterMesh, "PlumeOuter", noz, new Vector3(0f, 0f, -0.68f), Vector3.zero, Vector3.one, matGlowCyan);
                CreateMeshPart(plumeCoreMesh, "PlumeCore", noz, new Vector3(0f, 0f, -0.52f), Vector3.zero, Vector3.one, matGlowCore);
            }

            if (cfg.HasGun)
            {
                for (int side = -1; side <= 1; side += 2)
                    CreatePart(PrimitiveType.Cylinder, "Cannon", root, new Vector3(side * 1.05f, -0.18f, 0.25f), new Vector3(90f, 0f, 0f), new Vector3(0.09f, 0.65f, 0.09f), matGlowGreen);
            }

            return root;
        }

        /// <summary>
        /// Builds all 5 distinct high-detail 3D Missiles matching our 3D Asset Forge Studio.
        /// </summary>
        public static Transform BuildMissileVisual(Transform parent, MissileType type, bool isClusterMini)
        {
            var root = new GameObject("VisualRoot").transform;
            root.SetParent(parent, false);
            float s = isClusterMini ? 0.55f : 0.85f;
            root.localScale = Vector3.one * s;

            var matDark = CreateLitMaterial(Palette.Hex(0x1E293B), 0.8f, 0.6f);
            var matTi = CreateLitMaterial(Palette.Hex(0x94A3B8), 0.85f, 0.72f);
            var matWhite = CreateLitMaterial(Palette.Hex(0xF1F5F9), 0.45f, 0.75f);
            var matHazard = CreateLitMaterial(Color.white, 0.3f, 0.6f, null, 0f, ProceduralMeshBuilder.GetHazardStripeTexture());

            var finMesh = ProceduralMeshBuilder.BuildExtrudedWingXZ("Missile_Fin", new[]
            {
                new Vector2(0f, 0f),
                new Vector2(0.65f, -0.22f),
                new Vector2(0.65f, -0.55f),
                new Vector2(0f, -0.48f)
            }, 0.04f);

            void AddFins(int count, float zPos, float finScale, Material finMat)
            {
                for (int i = 0; i < count; i++)
                {
                    float deg = i * (360f / count) + 45f;
                    CreateMeshPart(finMesh, $"Fin_{i}", root, new Vector3(0f, 0f, zPos), new Vector3(0f, 0f, deg), Vector3.one * finScale, finMat);
                }
            }

            switch (type)
            {
                case MissileType.Straight:
                {
                    var matOrange = CreateLitMaterial(Palette.MissileStraight, 0.5f, 0.8f, Palette.MissileStraight, 0.4f);
                    var matGlow = CreateUnlitEmissive(Palette.MissileStraight, 2.5f);
                    var dartMesh = ProceduralMeshBuilder.BuildLatheZ("Missile_Dart", new[]
                    {
                        new Vector2(0.001f, 1.95f), new Vector2(0.12f, 1.35f),
                        new Vector2(0.21f, 0.65f), new Vector2(0.21f, -1.15f), new Vector2(0.16f, -1.45f)
                    }, 18);
                    CreateMeshPart(dartMesh, "DartHull", root, Vector3.zero, Vector3.zero, Vector3.one, matDark);
                    CreatePart(PrimitiveType.Cylinder, "Booster", root, new Vector3(0f, 0f, -0.25f), new Vector3(90f, 0f, 0f), new Vector3(0.45f, 0.95f, 0.45f), matOrange);
                    AddFins(4, -0.78f, 1.0f, matOrange);
                    var flameMesh = ProceduralMeshBuilder.BuildConeZ("Missile_FlameLong", 0.15f, 0.90f, 12, false);
                    CreateMeshPart(flameMesh, "Flame", root, new Vector3(0f, 0f, -1.85f), Vector3.zero, Vector3.one, matGlow);
                    break;
                }
                case MissileType.Bouncing:
                {
                    var matCyan = CreateLitMaterial(Palette.MissileBouncing, 0.55f, 0.82f, Palette.MissileBouncing, 0.45f);
                    var matGlow = CreateUnlitEmissive(Palette.MissileBouncing, 2.4f);
                    CreatePart(PrimitiveType.Cylinder, "Body", root, Vector3.zero, new Vector3(90f, 0f, 0f), new Vector3(0.56f, 1.65f, 0.56f), matCyan);
                    CreatePart(PrimitiveType.Sphere, "Cap", root, new Vector3(0f, 0f, 0.88f), Vector3.zero, Vector3.one * 0.52f, matGlow);
                    var torusMesh = ProceduralMeshBuilder.BuildTorusZ("Missile_Bumper", 0.34f, 0.06f, 18, 8);
                    CreateMeshPart(torusMesh, "BumperFront", root, new Vector3(0f, 0f, 0.58f), Vector3.zero, Vector3.one, matDark);
                    CreateMeshPart(torusMesh, "BumperMid", root, Vector3.zero, Vector3.zero, Vector3.one, matGlow);
                    AddFins(4, -0.62f, 0.85f, matTi);
                    break;
                }
                case MissileType.Cluster:
                {
                    var matPurple = CreateLitMaterial(Palette.MissileCluster, 0.55f, 0.72f, Palette.MissileCluster, 0.4f);
                    var matGlow = CreateUnlitEmissive(Palette.MissileCluster, 2.4f);
                    CreatePart(PrimitiveType.Cylinder, "Core", root, Vector3.zero, new Vector3(90f, 0f, 0f), new Vector3(0.62f, 1.85f, 0.62f), matDark);
                    var coneMesh = ProceduralMeshBuilder.BuildConeZ("Cluster_Nose", 0.34f, 0.65f, 8, true);
                    CreateMeshPart(coneMesh, "Nose", root, new Vector3(0f, 0f, 1.22f), Vector3.zero, Vector3.one, matPurple);
                    for (int i = 0; i < 3; i++)
                    {
                        float a = i * (Mathf.PI * 2f / 3f);
                        Vector3 p = new Vector3(Mathf.Cos(a) * 0.36f, Mathf.Sin(a) * 0.36f, 0.15f);
                        CreatePart(PrimitiveType.Cylinder, $"SubPod_{i}", root, p, new Vector3(90f, 0f, 0f), new Vector3(0.22f, 0.82f, 0.22f), matPurple);
                        CreatePart(PrimitiveType.Sphere, $"SubTip_{i}", root, p + new Vector3(0f, 0f, 0.44f), Vector3.zero, Vector3.one * 0.21f, matGlow);
                    }
                    AddFins(6, -0.58f, 1.0f, matPurple);
                    break;
                }
                case MissileType.Stealth:
                {
                    var matGlow = CreateUnlitEmissive(Palette.UiAccentCyan, 2.0f);
                    CreatePart(PrimitiveType.Cube, "ChineHull", root, Vector3.zero, new Vector3(0f, 0f, 45f), new Vector3(0.52f, 0.32f, 2.0f), matDark);
                    var noseMesh = ProceduralMeshBuilder.BuildConeZ("Stealth_Nose", 0.35f, 0.80f, 4, true);
                    CreateMeshPart(noseMesh, "Nose", root, new Vector3(0f, 0f, 1.38f), new Vector3(0f, 0f, 45f), new Vector3(1f, 0.6f, 1f), matTi);
                    CreatePart(PrimitiveType.Cube, "SlitL", root, new Vector3(-0.20f, 0.15f, 0.1f), Vector3.zero, new Vector3(0.06f, 0.04f, 0.95f), matGlow);
                    CreatePart(PrimitiveType.Cube, "SlitR", root, new Vector3(0.20f, 0.15f, 0.1f), Vector3.zero, new Vector3(0.06f, 0.04f, 0.95f), matGlow);
                    AddFins(2, -0.40f, 1.15f, matDark);
                    break;
                }
                default: // Homing (Red/White Heat-Seeker with IR Dome + Hazard Collar)
                {
                    var matRed = CreateLitMaterial(Palette.MissileRed, 0.45f, 0.78f, Palette.MissileRed, 0.35f);
                    var matGlowR = CreateUnlitEmissive(Palette.MissileRed, 2.5f);
                    var matGlowO = CreateUnlitEmissive(Palette.SpeedOrange, 2.5f);
                    CreatePart(PrimitiveType.Cylinder, "Body", root, Vector3.zero, new Vector3(90f, 0f, 0f), new Vector3(0.48f, 2.15f, 0.48f), matWhite);
                    CreatePart(PrimitiveType.Cylinder, "Hazard", root, new Vector3(0f, 0f, 0.62f), new Vector3(90f, 0f, 0f), new Vector3(0.51f, 0.24f, 0.51f), matHazard);
                    var coneMesh = ProceduralMeshBuilder.BuildConeZ("Homing_Cone", 0.24f, 0.55f, 16, true);
                    CreateMeshPart(coneMesh, "Cone", root, new Vector3(0f, 0f, 1.34f), Vector3.zero, Vector3.one, matRed);
                    CreatePart(PrimitiveType.Sphere, "IRSeeker", root, new Vector3(0f, 0f, 1.62f), Vector3.zero, Vector3.one * 0.24f, matGlowR);
                    AddFins(4, -0.58f, 1.0f, matRed);
                    var flameMesh = ProceduralMeshBuilder.BuildConeZ("Homing_Flame", 0.16f, 0.65f, 12, false);
                    CreateMeshPart(flameMesh, "Flame", root, new Vector3(0f, 0f, -1.48f), Vector3.zero, Vector3.one, matGlowO);
                    break;
                }
            }

            return root;
        }
    }
}
