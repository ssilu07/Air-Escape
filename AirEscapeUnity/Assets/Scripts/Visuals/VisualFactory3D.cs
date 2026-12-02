using AirEscape.Data;
using UnityEngine;

namespace AirEscape.Visuals
{
    /// <summary>
    /// Creates URP-compatible materials and modular 3D procedural meshes/hierarchies.
    /// Every entity uses a VisualRoot child so custom 3D models/prefabs can be swapped in cleanly later.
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
            if (_litTemplate == null)
            {
                // Guaranteed fallback: grab default primitive material from URP
                var tmp = GameObject.CreatePrimitive(PrimitiveType.Cube);
                _litTemplate = new Material(tmp.GetComponent<Renderer>().sharedMaterial);
                Object.Destroy(tmp);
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
            if (_unlitTemplate == null)
                return GetLitTemplate();
            return _unlitTemplate;
        }

        public static Material CreateLitMaterial(Color color, float metallic = 0.25f, float smoothness = 0.65f, Color? emission = null, float emissionIntensity = 1.5f)
        {
            var mat = new Material(GetLitTemplate());
            mat.SetColor("_BaseColor", color);
            mat.color = color;
            mat.SetFloat("_Metallic", metallic);
            mat.SetFloat("_Smoothness", smoothness);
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
            mat.SetFloat("_Surface", 1f); // Transparent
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

        public static GameObject CreatePart(PrimitiveType type, string name, Transform parent, Vector3 localPos, Vector3 localEuler, Vector3 localScale, Material mat)
        {
            var go = GameObject.CreatePrimitive(type);
            go.name = name;
            Object.Destroy(go.GetComponent<Collider>());
            go.transform.SetParent(parent, false);
            go.transform.localPosition = localPos;
            go.transform.localEulerAngles = localEuler;
            go.transform.localScale = localScale;
            go.GetComponent<Renderer>().sharedMaterial = mat;
            return go;
        }

        /// <summary>
        /// Builds a recognizable 3D fighter jet / aircraft silhouette from primitives.
        /// Facing +Z forward. Replace this child VisualRoot with imported FBX/GLB models later!
        /// </summary>
        public static Transform BuildPlaneVisual(Transform parent, PlaneConfig cfg)
        {
            var root = new GameObject("VisualRoot").transform;
            root.SetParent(parent, false);

            var primaryMat = CreateLitMaterial(cfg.ColorPrimary, 0.35f, 0.7f);
            var secondaryMat = CreateLitMaterial(cfg.ColorSecondary, 0.45f, 0.75f);
            var canopyMat = CreateLitMaterial(Palette.Hex(0x80DEEA), 0.1f, 0.95f, Palette.Hex(0x26C6DA), 0.8f);
            var thrusterMat = CreateUnlitEmissive(Palette.Hex(0x00E5FF), 2.5f);

            // Fuselage
            CreatePart(PrimitiveType.Capsule, "Fuselage", root,
                Vector3.zero, new Vector3(90f, 0f, 0f), new Vector3(0.45f, 0.95f, 0.42f), primaryMat);

            // Nose cone
            CreatePart(PrimitiveType.Sphere, "Nose", root,
                new Vector3(0f, 0f, 0.95f), Vector3.zero, new Vector3(0.28f, 0.28f, 0.45f), secondaryMat);

            // Canopy
            CreatePart(PrimitiveType.Sphere, "Canopy", root,
                new Vector3(0f, 0.22f, 0.25f), Vector3.zero, new Vector3(0.28f, 0.22f, 0.58f), canopyMat);

            // Main Wings (varied by chassis style)
            float wingSpan = cfg.Chassis == PlaneChassisStyle.HeavyTransport ? 2.6f :
                             cfg.Chassis == PlaneChassisStyle.DeltaStealth ? 2.1f : 2.3f;
            float wingSweep = cfg.Chassis == PlaneChassisStyle.SweptAce ? 24f :
                              cfg.Chassis == PlaneChassisStyle.DeltaStealth ? 30f : 12f;

            CreatePart(PrimitiveType.Cube, "WingLeft", root,
                new Vector3(-wingSpan * 0.28f, -0.02f, -0.1f), new Vector3(0f, wingSweep, -3f),
                new Vector3(wingSpan * 0.55f, 0.07f, 0.65f), primaryMat);
            CreatePart(PrimitiveType.Cube, "WingRight", root,
                new Vector3(wingSpan * 0.28f, -0.02f, -0.1f), new Vector3(0f, -wingSweep, 3f),
                new Vector3(wingSpan * 0.55f, 0.07f, 0.65f), primaryMat);

            // Tail stabilizers
            CreatePart(PrimitiveType.Cube, "TailFin", root,
                new Vector3(0f, 0.28f, -0.78f), new Vector3(-20f, 0f, 0f),
                new Vector3(0.08f, 0.45f, 0.42f), secondaryMat);
            CreatePart(PrimitiveType.Cube, "TailWing", root,
                new Vector3(0f, 0.02f, -0.82f), Vector3.zero,
                new Vector3(0.95f, 0.06f, 0.32f), secondaryMat);

            // Thrusters
            if (cfg.Chassis == PlaneChassisStyle.TwinJet || cfg.Chassis == PlaneChassisStyle.SweptAce)
            {
                CreatePart(PrimitiveType.Cylinder, "ThrusterL", root,
                    new Vector3(-0.22f, 0f, -0.95f), new Vector3(90f, 0f, 0f), new Vector3(0.18f, 0.12f, 0.18f), thrusterMat);
                CreatePart(PrimitiveType.Cylinder, "ThrusterR", root,
                    new Vector3(0.22f, 0f, -0.95f), new Vector3(90f, 0f, 0f), new Vector3(0.18f, 0.12f, 0.18f), thrusterMat);
            }
            else
            {
                CreatePart(PrimitiveType.Cylinder, "Thruster", root,
                    new Vector3(0f, 0f, -0.95f), new Vector3(90f, 0f, 0f), new Vector3(0.24f, 0.14f, 0.24f), thrusterMat);
            }

            // Optional wingtip gun barrels for gun planes
            if (cfg.HasGun)
            {
                var gunMat = CreateLitMaterial(Palette.Hex(0x263238), 0.7f, 0.5f, Palette.BulletGreen, 1.2f);
                CreatePart(PrimitiveType.Cylinder, "GunL", root,
                    new Vector3(-0.45f, -0.06f, 0.45f), new Vector3(90f, 0f, 0f), new Vector3(0.08f, 0.35f, 0.08f), gunMat);
                CreatePart(PrimitiveType.Cylinder, "GunR", root,
                    new Vector3(0.45f, -0.06f, 0.45f), new Vector3(90f, 0f, 0f), new Vector3(0.08f, 0.35f, 0.08f), gunMat);
            }

            return root;
        }
    }
}
