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
            Color baseA = new Color(0.28f, 0.34f, 0.42f);
            Color baseB = new Color(0.38f, 0.45f, 0.54f);
            Color seam = new Color(0.10f, 0.14f, 0.20f);
            Color rivet = new Color(0.75f, 0.80f, 0.86f);
            Color stripe = new Color(0.06f, 0.72f, 0.50f);

            for (int y = 0; y < sz; y++)
            {
                for (int x = 0; x < sz; x++)
                {
                    float t = (x + y) / (float)(sz * 2);
                    Color c = Color.Lerp(baseA, baseB, t);
                    // Splinter camo facet
                    if ((x + y * 0.6f) < 120 || (x > 150 && y > 130)) c *= 0.85f;
                    // Panel seams every 32px
                    if (x % 32 == 0 || y % 32 == 0) c = seam;
                    // Rivets
                    else if ((x % 32 == 4 || x % 32 == 28) && y % 16 == 4) c = Color.Lerp(c, rivet, 0.35f);
                    // Squadron stripe
                    if (y >= 118 && y <= 134) c = stripe;
                    else if (y == 116 || y == 136) c = Color.white;

                    tex.SetPixel(x, y, c);
                }
            }
            tex.Apply();
            tex.wrapMode = TextureWrapMode.Repeat;
            _jetPanelTex = tex;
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
    }
}
