using System.Collections.Generic;
using UnityEngine;

namespace AirEscape.Visuals
{
    /// <summary>
    /// Native Unity procedural Mesh & Texture2D builder.
    /// Produces Lathe, Extruded Polygon, Cone, Torus, and cached Sphere/Box/Cylinder meshes
    /// WITHOUT calling GameObject.CreatePrimitive (preventing WebGL stripped-collider warnings).
    /// </summary>
    public static class ProceduralMeshBuilder
    {
        private static readonly Dictionary<string, Mesh> MeshCache = new();
        private static Texture2D _jetPanelTex;
        private static Texture2D _hazardStripeTex;

        public static Texture2D GetJetPanelTexture()
        {
            if (_jetPanelTex != null) return _jetPanelTex;
            const int sz = 256;
            var tex = new Texture2D(sz, sz, TextureFormat.RGBA32, true);
            // Clean bright aerospace white-silver paneling (matches promo fighter jet hull)
            Color baseA = new Color(0.84f, 0.88f, 0.93f);
            Color baseB = new Color(0.94f, 0.96f, 0.99f);
            Color seam = new Color(0.32f, 0.40f, 0.50f);
            Color rivet = new Color(1.0f, 1.0f, 1.0f);

            for (int y = 0; y < sz; y++)
            {
                for (int x = 0; x < sz; x++)
                {
                    float t = (x + y) / (float)(sz * 2);
                    Color c = Color.Lerp(baseA, baseB, t);
                    // Subtle angular stealth panel tone shift
                    if ((x + y * 0.6f) < 110 || (x > 160 && y > 140)) c *= 0.92f;
                    // Crisp panel seams every 32px
                    if (x % 32 == 0 || y % 32 == 0) c = seam;
                    // Micro rivets
                    else if ((x % 32 == 4 || x % 32 == 28) && y % 16 == 4) c = Color.Lerp(c, rivet, 0.45f);

                    tex.SetPixel(x, y, c);
                }
            }
            tex.Apply();
            tex.wrapMode = TextureWrapMode.Repeat;
            _jetPanelTex = tex;
            return tex;
        }

        private static Texture2D _oceanTex;
        public static Texture2D GetOceanTexture()
        {
            if (_oceanTex != null) return _oceanTex;
            const int sz = 256;
            var tex = new Texture2D(sz, sz, TextureFormat.RGBA32, true);
            Color deep = new Color(0.03f, 0.36f, 0.56f);
            Color mid = new Color(0.06f, 0.56f, 0.72f);
            Color crest = new Color(0.38f, 0.86f, 0.95f);

            for (int y = 0; y < sz; y++)
            {
                for (int x = 0; x < sz; x++)
                {
                    float u = x / (float)sz;
                    float v = y / (float)sz;
                    float w1 = Mathf.Sin(u * Mathf.PI * 6f + Mathf.Sin(v * Mathf.PI * 4f) * 0.8f);
                    float w2 = Mathf.Sin(v * Mathf.PI * 10f - u * Mathf.PI * 4f);
                    float wave = Mathf.Clamp01(0.5f + 0.30f * w1 + 0.20f * w2);
                    Color c = Color.Lerp(deep, mid, wave);
                    if (wave > 0.78f)
                    {
                        float foam = Mathf.SmoothStep(0.78f, 0.96f, wave);
                        c = Color.Lerp(c, crest, foam * 0.65f);
                    }
                    tex.SetPixel(x, y, c);
                }
            }
            tex.Apply();
            tex.wrapMode = TextureWrapMode.Repeat;
            _oceanTex = tex;
            return tex;
        }

        private static Texture2D _cliffTex;
        public static Texture2D GetCliffTexture()
        {
            if (_cliffTex != null) return _cliffTex;
            const int sz = 128;
            var tex = new Texture2D(sz, sz, TextureFormat.RGBA32, true);
            Color rockDark = new Color(0.20f, 0.24f, 0.28f);
            Color rockWarm = new Color(0.36f, 0.34f, 0.32f);
            Color strata = new Color(0.46f, 0.42f, 0.38f);
            for (int y = 0; y < sz; y++)
            {
                for (int x = 0; x < sz; x++)
                {
                    float band = 0.5f + 0.5f * Mathf.Sin(y * 0.28f + Mathf.Sin(x * 0.14f) * 1.4f);
                    float crag = 0.5f + 0.5f * Mathf.Sin(x * 0.35f + y * 0.12f);
                    Color c = Color.Lerp(rockDark, rockWarm, band);
                    if (crag > 0.75f) c = Color.Lerp(c, strata, (crag - 0.75f) * 2.2f);
                    tex.SetPixel(x, y, c);
                }
            }
            tex.Apply();
            tex.wrapMode = TextureWrapMode.Repeat;
            _cliffTex = tex;
            return tex;
        }

        public static Texture2D GetHazardStripeTexture()
        {
            if (_hazardStripeTex != null) return _hazardStripeTex;
            const int sz = 128;
            var tex = new Texture2D(sz, sz, TextureFormat.RGBA32, true);
            Color dark = new Color(0.12f, 0.16f, 0.23f);
            Color yellow = new Color(0.98f, 0.80f, 0.08f);
            for (int y = 0; y < sz; y++)
            {
                for (int x = 0; x < sz; x++)
                {
                    bool band = (((x + y) / 16) % 2) == 0;
                    tex.SetPixel(x, y, band ? yellow : dark);
                }
            }
            tex.Apply();
            tex.wrapMode = TextureWrapMode.Repeat;
            _hazardStripeTex = tex;
            return tex;
        }

        /// <summary>Revolves a 2D profile (radius = x, zPos = y) around the +Z axis.</summary>
        public static Mesh BuildLatheZ(string key, Vector2[] profile, int segments = 24, float scaleX = 1f, float scaleY = 1f)
        {
            if (MeshCache.TryGetValue(key, out var cached)) return cached;

            int rings = profile.Length;
            var verts = new List<Vector3>(rings * (segments + 1));
            var uvs = new List<Vector2>(rings * (segments + 1));
            var tris = new List<int>((rings - 1) * segments * 6);

            for (int r = 0; r < rings; r++)
            {
                float rad = profile[r].x;
                float z = profile[r].y;
                float v = r / (float)(rings - 1);
                for (int s = 0; s <= segments; s++)
                {
                    float u = s / (float)segments;
                    float ang = u * Mathf.PI * 2f;
                    verts.Add(new Vector3(Mathf.Cos(ang) * rad * scaleX, Mathf.Sin(ang) * rad * scaleY, z));
                    uvs.Add(new Vector2(u * 2f, v * 2f));
                }
            }

            int stride = segments + 1;
            for (int r = 0; r < rings - 1; r++)
            {
                for (int s = 0; s < segments; s++)
                {
                    int i0 = r * stride + s;
                    int i1 = i0 + 1;
                    int i2 = (r + 1) * stride + s;
                    int i3 = i2 + 1;
                    tris.Add(i0); tris.Add(i1); tris.Add(i2);
                    tris.Add(i1); tris.Add(i3); tris.Add(i2);
                }
            }

            var mesh = new Mesh { name = key };
            mesh.SetVertices(verts);
            mesh.SetUVs(0, uvs);
            mesh.SetTriangles(tris, 0);
            mesh.RecalculateNormals();
            mesh.RecalculateBounds();
            MeshCache[key] = mesh;
            return mesh;
        }

        /// <summary>Builds a solid extruded prism from a convex 2D polygon in XZ (extruded along Y).</summary>
        public static Mesh BuildExtrudedWingXZ(string key, Vector2[] polyXZ, float thickness)
        {
            if (MeshCache.TryGetValue(key, out var cached)) return cached;

            int n = polyXZ.Length;
            float halfT = thickness * 0.5f;
            var verts = new List<Vector3>();
            var uvs = new List<Vector2>();
            var tris = new List<int>();

            // Top face
            int topStart = verts.Count;
            for (int i = 0; i < n; i++)
            {
                verts.Add(new Vector3(polyXZ[i].x, halfT, polyXZ[i].y));
                uvs.Add(new Vector2(polyXZ[i].x * 0.4f, polyXZ[i].y * 0.4f));
            }
            for (int i = 1; i < n - 1; i++)
            {
                tris.Add(topStart); tris.Add(topStart + i + 1); tris.Add(topStart + i);
            }

            // Bottom face
            int botStart = verts.Count;
            for (int i = 0; i < n; i++)
            {
                verts.Add(new Vector3(polyXZ[i].x, -halfT, polyXZ[i].y));
                uvs.Add(new Vector2(polyXZ[i].x * 0.4f, polyXZ[i].y * 0.4f));
            }
            for (int i = 1; i < n - 1; i++)
            {
                tris.Add(botStart); tris.Add(botStart + i); tris.Add(botStart + i + 1);
            }

            // Side walls
            for (int i = 0; i < n; i++)
            {
                int next = (i + 1) % n;
                int s = verts.Count;
                verts.Add(new Vector3(polyXZ[i].x, halfT, polyXZ[i].y));
                verts.Add(new Vector3(polyXZ[next].x, halfT, polyXZ[next].y));
                verts.Add(new Vector3(polyXZ[next].x, -halfT, polyXZ[next].y));
                verts.Add(new Vector3(polyXZ[i].x, -halfT, polyXZ[i].y));
                uvs.Add(new Vector2(0, 1)); uvs.Add(new Vector2(1, 1)); uvs.Add(new Vector2(1, 0)); uvs.Add(new Vector2(0, 0));
                tris.Add(s); tris.Add(s + 1); tris.Add(s + 2);
                tris.Add(s); tris.Add(s + 2); tris.Add(s + 3);
            }

            var mesh = new Mesh { name = key };
            mesh.SetVertices(verts);
            mesh.SetUVs(0, uvs);
            mesh.SetTriangles(tris, 0);
            mesh.RecalculateNormals();
            mesh.RecalculateBounds();
            MeshCache[key] = mesh;
            return mesh;
        }

        public static Mesh BuildTorusZ(string key, float majorR, float minorR, int majSeg = 20, int minSeg = 10)
        {
            if (MeshCache.TryGetValue(key, out var cached)) return cached;

            var verts = new List<Vector3>();
            var uvs = new List<Vector2>();
            var tris = new List<int>();

            for (int i = 0; i <= majSeg; i++)
            {
                float u = i / (float)majSeg;
                float theta = u * Mathf.PI * 2f;
                float ct = Mathf.Cos(theta), st = Mathf.Sin(theta);
                for (int j = 0; j <= minSeg; j++)
                {
                    float v = j / (float)minSeg;
                    float phi = v * Mathf.PI * 2f;
                    float cp = Mathf.Cos(phi), sp = Mathf.Sin(phi);
                    float r = majorR + minorR * cp;
                    verts.Add(new Vector3(r * ct, r * st, minorR * sp));
                    uvs.Add(new Vector2(u, v));
                }
            }

            int stride = minSeg + 1;
            for (int i = 0; i < majSeg; i++)
            {
                for (int j = 0; j < minSeg; j++)
                {
                    int a = i * stride + j;
                    int b = (i + 1) * stride + j;
                    int c = (i + 1) * stride + j + 1;
                    int d = i * stride + j + 1;
                    tris.Add(a); tris.Add(b); tris.Add(c);
                    tris.Add(a); tris.Add(c); tris.Add(d);
                }
            }

            var mesh = new Mesh { name = key };
            mesh.SetVertices(verts);
            mesh.SetUVs(0, uvs);
            mesh.SetTriangles(tris, 0);
            mesh.RecalculateNormals();
            mesh.RecalculateBounds();
            MeshCache[key] = mesh;
            return mesh;
        }

        public static Mesh BuildConeZ(string key, float radius, float length, int segs = 16, bool pointForward = true)
        {
            if (MeshCache.TryGetValue(key, out var cached)) return cached;
            float zBase = pointForward ? -length * 0.5f : length * 0.5f;
            float zTip = pointForward ? length * 0.5f : -length * 0.5f;
            return BuildLatheZ(key, new[]
            {
                new Vector2(0.001f, zBase),
                new Vector2(radius, zBase),
                new Vector2(0.001f, zTip)
            }, segs);
        }

        public static Mesh GetPrimitiveMesh(PrimitiveType type)
        {
            string key = "Prim_" + type;
            if (MeshCache.TryGetValue(key, out var cached)) return cached;

            if (type == PrimitiveType.Cube)
                return BuildBox(key);
            if (type == PrimitiveType.Cylinder || type == PrimitiveType.Capsule)
            {
                var m = BuildLatheZ(key, new[]
                {
                    new Vector2(0.001f, -0.5f),
                    new Vector2(0.5f, -0.5f),
                    new Vector2(0.5f, 0.5f),
                    new Vector2(0.001f, 0.5f)
                }, 16);
                // Rotate so Y is axis (matching Unity Cylinder/Capsule convention)
                var v = m.vertices;
                for (int i = 0; i < v.Length; i++) v[i] = new Vector3(v[i].x, v[i].z, -v[i].y);
                m.vertices = v;
                m.RecalculateNormals();
                m.RecalculateBounds();
                return m;
            }
            // Sphere
            return BuildSphere(key, 14, 10);
        }

        private static Mesh BuildBox(string key)
        {
            var m = new Mesh { name = key };
            Vector3[] v = {
                // Front
                new(-0.5f,-0.5f, 0.5f), new( 0.5f,-0.5f, 0.5f), new( 0.5f, 0.5f, 0.5f), new(-0.5f, 0.5f, 0.5f),
                // Back
                new( 0.5f,-0.5f,-0.5f), new(-0.5f,-0.5f,-0.5f), new(-0.5f, 0.5f,-0.5f), new( 0.5f, 0.5f,-0.5f),
                // Top
                new(-0.5f, 0.5f, 0.5f), new( 0.5f, 0.5f, 0.5f), new( 0.5f, 0.5f,-0.5f), new(-0.5f, 0.5f,-0.5f),
                // Bottom
                new(-0.5f,-0.5f,-0.5f), new( 0.5f,-0.5f,-0.5f), new( 0.5f,-0.5f, 0.5f), new(-0.5f,-0.5f, 0.5f),
                // Right
                new( 0.5f,-0.5f, 0.5f), new( 0.5f,-0.5f,-0.5f), new( 0.5f, 0.5f,-0.5f), new( 0.5f, 0.5f, 0.5f),
                // Left
                new(-0.5f,-0.5f,-0.5f), new(-0.5f,-0.5f, 0.5f), new(-0.5f, 0.5f, 0.5f), new(-0.5f, 0.5f,-0.5f)
            };
            int[] t = {
                 0, 2, 1,  0, 3, 2,  4, 6, 5,  4, 7, 6,
                 8,10, 9,  8,11,10, 12,14,13, 12,15,14,
                16,18,17, 16,19,18, 20,22,21, 20,23,22
            };
            m.vertices = v;
            m.triangles = t;
            m.RecalculateNormals();
            m.RecalculateBounds();
            MeshCache[key] = m;
            return m;
        }

        private static Mesh BuildSphere(string key, int lon, int lat)
        {
            var verts = new List<Vector3>();
            var uvs = new List<Vector2>();
            var tris = new List<int>();
            for (int y = 0; y <= lat; y++)
            {
                float v = y / (float)lat;
                float phi = v * Mathf.PI;
                for (int x = 0; x <= lon; x++)
                {
                    float u = x / (float)lon;
                    float theta = u * Mathf.PI * 2f;
                    verts.Add(new Vector3(
                        Mathf.Sin(phi) * Mathf.Cos(theta) * 0.5f,
                        Mathf.Cos(phi) * 0.5f,
                        Mathf.Sin(phi) * Mathf.Sin(theta) * 0.5f));
                    uvs.Add(new Vector2(u, v));
                }
            }
            int stride = lon + 1;
            for (int y = 0; y < lat; y++)
            {
                for (int x = 0; x < lon; x++)
                {
                    int a = y * stride + x;
                    int b = a + 1;
                    int c = (y + 1) * stride + x;
                    int d = c + 1;
                    tris.Add(a); tris.Add(b); tris.Add(c);
                    tris.Add(b); tris.Add(d); tris.Add(c);
                }
            }
            var m = new Mesh { name = key };
            m.SetVertices(verts);
            m.SetUVs(0, uvs);
            m.SetTriangles(tris, 0);
            m.RecalculateNormals();
            m.RecalculateBounds();
            MeshCache[key] = m;
            return m;
        }

        /// <summary>
        /// Builds a crisp 5-pointed faceted 3D arcade Star mesh facing Z with beveled front & back apexes.
        /// </summary>
        public static Mesh BuildStar3D(string key = "Star3D_Faceted", float outerR = 0.85f, float innerR = 0.40f, float depth = 0.28f)
        {
            if (MeshCache.TryGetValue(key, out var cached)) return cached;

            var verts = new List<Vector3>();
            var tris = new List<int>();
            Vector3 frontCenter = new Vector3(0f, 0f, depth);
            Vector3 backCenter = new Vector3(0f, 0f, -depth);

            const int points = 10; // 5 outer + 5 inner
            for (int i = 0; i < points; i++)
            {
                float r = (i % 2 == 0) ? outerR : innerR;
                float ang = (i * 36f + 90f) * Mathf.Deg2Rad;
                Vector3 pCurr = new Vector3(Mathf.Cos(ang) * r, Mathf.Sin(ang) * r, 0f);

                float nextR = ((i + 1) % 2 == 0) ? outerR : innerR;
                float nextAng = (((i + 1) % points) * 36f + 90f) * Mathf.Deg2Rad;
                Vector3 pNext = new Vector3(Mathf.Cos(nextAng) * nextR, Mathf.Sin(nextAng) * nextR, 0f);

                // Separate triangles per facet for crisp faceted gold reflections
                int fBase = verts.Count;
                verts.Add(frontCenter);
                verts.Add(pNext);
                verts.Add(pCurr);
                tris.Add(fBase); tris.Add(fBase + 1); tris.Add(fBase + 2);

                int bBase = verts.Count;
                verts.Add(backCenter);
                verts.Add(pCurr);
                verts.Add(pNext);
                tris.Add(bBase); tris.Add(bBase + 1); tris.Add(bBase + 2);
            }

            var m = new Mesh { name = key };
            m.SetVertices(verts);
            m.SetTriangles(tris, 0);
            m.RecalculateNormals();
            m.RecalculateBounds();
            MeshCache[key] = m;
            return m;
        }

        /// <summary>
        /// Builds a continuous sculpted 3D canyon ridge chunk (sloped craggy rock wall + plateau)
        /// along Z so flanking canyon walls look organic and seamless rather than floating boxes.
        /// </summary>
        public static Mesh BuildCanyonWallChunk(string key, float lengthZ = 80f, float depthX = 48f, float maxHeight = 24f, float sideSign = 1f)
        {
            if (MeshCache.TryGetValue(key, out var cached)) return cached;

            const int segZ = 16;
            const int segX = 5;
            var verts = new List<Vector3>();
            var uvs = new List<Vector2>();
            var tris = new List<int>();

            for (int iz = 0; iz <= segZ; iz++)
            {
                float vz = iz / (float)segZ;
                float z = vz * lengthZ;
                // Seamless periodic wave along Z so consecutive chunks tile cleanly
                float wave = Mathf.Sin(vz * Mathf.PI * 2f) * 3.5f + Mathf.Sin(vz * Mathf.PI * 4f) * 1.8f;

                for (int ix = 0; ix <= segX; ix++)
                {
                    float ux = ix / (float)segX;
                    float localX = sideSign * (ux * depthX + wave * (1f - ux * 0.5f));
                    // Profile: 0 = shoreline base (-22), 1 = stepped crag, 2+ = lush plateau
                    float hFrac = ix switch
                    {
                        0 => 0.0f,
                        1 => 0.42f + 0.14f * Mathf.Sin(vz * Mathf.PI * 2f),
                        2 => 0.78f + 0.12f * Mathf.Cos(vz * Mathf.PI * 4f),
                        3 => 0.96f + 0.08f * Mathf.Sin(vz * Mathf.PI * 2f),
                        4 => 1.0f,
                        _ => 0.25f
                    };
                    float y = hFrac * maxHeight;
                    verts.Add(new Vector3(localX, y, z));
                    uvs.Add(new Vector2(ux * 3f, vz * 4f));
                }
            }

            int stride = segX + 1;
            for (int iz = 0; iz < segZ; iz++)
            {
                for (int ix = 0; ix < segX; ix++)
                {
                    int a = iz * stride + ix;
                    int b = a + 1;
                    int c = (iz + 1) * stride + ix;
                    int d = c + 1;
                    if (sideSign > 0f)
                    {
                        tris.Add(a); tris.Add(c); tris.Add(b);
                        tris.Add(b); tris.Add(c); tris.Add(d);
                    }
                    else
                    {
                        tris.Add(a); tris.Add(b); tris.Add(c);
                        tris.Add(b); tris.Add(d); tris.Add(c);
                    }
                }
            }

            var m = new Mesh { name = key };
            m.SetVertices(verts);
            m.SetUVs(0, uvs);
            m.SetTriangles(tris, 0);
            m.RecalculateNormals();
            m.RecalculateBounds();
            MeshCache[key] = m;
            return m;
        }

        public static Texture2D GetSkyGradientTexture(Color topColor, Color midColor, Color horizonColor)
        {
            const int w = 64;
            const int h = 128;
            var tex = new Texture2D(w, h, TextureFormat.RGBA32, false)
            {
                wrapMode = TextureWrapMode.Clamp,
                filterMode = FilterMode.Bilinear
            };
            for (int y = 0; y < h; y++)
            {
                float t = y / (float)(h - 1);
                Color baseSky = t < 0.38f
                    ? Color.Lerp(horizonColor, midColor, t / 0.38f)
                    : Color.Lerp(midColor, topColor, (t - 0.38f) / 0.62f);

                for (int x = 0; x < w; x++)
                {
                    float nx = (x / (float)(w - 1) - 0.5f) * 2f;
                    // Soft sunlit atmospheric glow centered above the horizon
                    float sunDx = nx * 1.4f;
                    float sunDy = (t - 0.18f) * 2.4f;
                    float sunDist = Mathf.Sqrt(sunDx * sunDx + sunDy * sunDy);
                    float sunGlow = Mathf.Exp(-sunDist * 2.6f) * 0.45f;
                    Color c = Color.Lerp(baseSky, new Color(0.95f, 0.98f, 1.0f), sunGlow);
                    tex.SetPixel(x, y, c);
                }
            }
            tex.Apply();
            return tex;
        }
    }
}
