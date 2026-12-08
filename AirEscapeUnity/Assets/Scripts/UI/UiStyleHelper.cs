using System;
using System.Collections.Generic;
using AirEscape.Engine;
using UnityEngine;
using UnityEngine.Events;
using UnityEngine.EventSystems;
using UnityEngine.UI;

namespace AirEscape.UI
{
    /// <summary>
    /// 8-direction thick outline for bold arcade typography that pops cleanly against the 3D sky.
    /// </summary>
    public class ArcadeOutline : Shadow
    {
        private static readonly Vector2[] Offsets =
        {
            new(-1f, -1f), new(0f, -1f), new(1f, -1f),
            new(-1f,  0f),               new(1f,  0f),
            new(-1f,  1f), new(0f,  1f), new(1f,  1f)
        };

        public override void ModifyMesh(VertexHelper vh)
        {
            if (!IsActive()) return;
            var verts = new List<UIVertex>();
            vh.GetUIVertexStream(verts);

            int baseCount = verts.Count;
            int needed = baseCount * (Offsets.Length + 1);
            if (verts.Capacity < needed) verts.Capacity = needed;

            int start = 0;
            float dx = effectDistance.x;
            float dy = effectDistance.y;
            for (int i = 0; i < Offsets.Length; i++)
            {
                int end = verts.Count;
                ApplyShadowZeroAlloc(verts, effectColor, start, end, Offsets[i].x * dx, Offsets[i].y * dy);
                start = end;
            }

            vh.Clear();
            vh.AddUIVertexTriangleStream(verts);
        }
    }

    /// <summary>
    /// Tactile 3D arcade button press animation: compresses down onto its 3D bottom lip on press,
    /// and triggers a snappy spring overshoot bounce on release using unscaled time.
    /// </summary>
    public class ArcadeButtonJuice : MonoBehaviour, IPointerDownHandler, IPointerUpHandler, IPointerExitHandler
    {
        public float PressDropPixels = 7f;
        public float BounceDuration = 0.22f;

        private RectTransform _rt;
        private Vector3 _restScale = Vector3.one;
        private Vector2 _restPos;
        private bool _capturedRest;
        private bool _isPressed;
        private bool _bouncing;
        private float _bounceTimer;

        private void Awake()
        {
            _rt = GetComponent<RectTransform>();
        }

        private void OnEnable()
        {
            if (_capturedRest && _rt != null)
            {
                _rt.localScale = _restScale;
                _rt.anchoredPosition = _restPos;
            }
            _isPressed = false;
            _bouncing = false;
        }

        private void CaptureRestIfNeeded()
        {
            if (_capturedRest || _rt == null) return;
            _restScale = _rt.localScale;
            if (_restScale.sqrMagnitude < 0.01f) _restScale = Vector3.one;
            _restPos = _rt.anchoredPosition;
            _capturedRest = true;
        }

        public void OnPointerDown(PointerEventData eventData)
        {
            CaptureRestIfNeeded();
            if (_rt == null) return;
            _isPressed = true;
            _bouncing = false;
            _rt.localScale = new Vector3(_restScale.x * 1.02f, _restScale.y * 0.90f, 1f);
            _rt.anchoredPosition = _restPos + new Vector2(0f, -PressDropPixels);
        }

        public void OnPointerUp(PointerEventData eventData)
        {
            if (!_isPressed) return;
            _isPressed = false;
            _bouncing = true;
            _bounceTimer = 0f;
            if (_rt != null) _rt.anchoredPosition = _restPos;
        }

        public void OnPointerExit(PointerEventData eventData)
        {
            if (!_isPressed) return;
            _isPressed = false;
            _bouncing = true;
            _bounceTimer = 0f;
            if (_rt != null) _rt.anchoredPosition = _restPos;
        }

        private void Update()
        {
            if (!_bouncing || _rt == null) return;
            _bounceTimer += Time.unscaledDeltaTime;
            float t = Mathf.Clamp01(_bounceTimer / Mathf.Max(0.05f, BounceDuration));

            const float c1 = 2.1f;
            const float c3 = c1 + 1f;
            float eased = 1f + c3 * Mathf.Pow(t - 1f, 3f) + c1 * Mathf.Pow(t - 1f, 2f);

            float sx = Mathf.LerpUnclamped(_restScale.x * 1.02f, _restScale.x, eased);
            float sy = Mathf.LerpUnclamped(_restScale.y * 0.90f, _restScale.y, eased);
            _rt.localScale = new Vector3(sx, sy, 1f);

            if (t >= 1f)
            {
                _rt.localScale = _restScale;
                _rt.anchoredPosition = _restPos;
                _bouncing = false;
            }
        }
    }

    /// <summary>
    /// Gentle idle rhythmic pulse for primary CTAs (PLAY button, NEW BEST badge).
    /// </summary>
    public class PulseAnimator : MonoBehaviour
    {
        public float Speed = 3.2f;
        public float Amplitude = 0.042f;

        private RectTransform _rt;
        private ArcadeButtonJuice _juice;

        private void Awake()
        {
            _rt = GetComponent<RectTransform>();
            _juice = GetComponent<ArcadeButtonJuice>();
        }

        private void Update()
        {
            if (_rt == null) return;
            if (_juice != null && Input.GetMouseButton(0)) return;
            float s = 1f + Mathf.Sin(Time.unscaledTime * Speed) * Amplitude;
            _rt.localScale = new Vector3(s, s, 1f);
        }
    }

    /// <summary>
    /// Triggerable spring pop for score counters, coin pills, and modal card entrances.
    /// </summary>
    public class PopAnimator : MonoBehaviour
    {
        private RectTransform _rt;
        private float _timer;
        private float _duration = 0.24f;
        private float _startScale = 1.3f;
        private bool _active;

        private void Awake() => _rt = GetComponent<RectTransform>();

        public void Pop(float startScale = 1.28f, float duration = 0.22f)
        {
            if (_rt == null) _rt = GetComponent<RectTransform>();
            _startScale = startScale;
            _duration = Mathf.Max(0.06f, duration);
            _timer = 0f;
            _active = true;
            _rt.localScale = Vector3.one * _startScale;
        }

        private void Update()
        {
            if (!_active || _rt == null) return;
            _timer += Time.unscaledDeltaTime;
            float t = Mathf.Clamp01(_timer / _duration);
            const float c1 = 1.70158f;
            const float c3 = c1 + 1f;
            float eased = 1f + c3 * Mathf.Pow(t - 1f, 3f) + c1 * Mathf.Pow(t - 1f, 2f);
            float s = Mathf.LerpUnclamped(_startScale, 1f, eased);
            _rt.localScale = new Vector3(s, s, 1f);
            if (t >= 1f)
            {
                _rt.localScale = Vector3.one;
                _active = false;
            }
        }
    }

    /// <summary>
    /// Insets a RectTransform to Screen.safeArea only when resolution or safe area changes.
    /// </summary>
    public class SafeAreaFitter : MonoBehaviour
    {
        private RectTransform _rt;
        private Rect _lastSafe;
        private Vector2Int _lastScreen;

        private void Awake()
        {
            _rt = GetComponent<RectTransform>();
            Apply();
        }

        private void Update()
        {
            if (_lastSafe != Screen.safeArea || _lastScreen.x != Screen.width || _lastScreen.y != Screen.height)
                Apply();
        }

        private void Apply()
        {
            if (_rt == null || Screen.width <= 0 || Screen.height <= 0) return;
            Rect safe = Screen.safeArea;
            _lastSafe = safe;
            _lastScreen = new Vector2Int(Screen.width, Screen.height);

            Vector2 min = safe.position;
            Vector2 max = safe.position + safe.size;
            min.x /= Screen.width;
            min.y /= Screen.height;
            max.x /= Screen.width;
            max.y /= Screen.height;

            _rt.anchorMin = min;
            _rt.anchorMax = max;
            _rt.offsetMin = Vector2.zero;
            _rt.offsetMax = Vector2.zero;
        }
    }

    /// <summary>
    /// High-resolution (256x128 / 256x256) procedural 9-sliced 3D Arcade Sprite factory & UI builder
    /// inspired by Brawl Stars & Ball Blast Mania:
    ///   1) Deep 3px+ dark outer outline
    ///   2) Thick 12-16px raised 3D bottom lip
    ///   3) Vibrant saturated 2-stop vertical gradient face
    ///   4) Glossy curved white top shine highlight (~0.35 alpha)
    ///   + Bundled LilitaOne bold rounded arcade font with thick dark outline & drop shadow.
    /// </summary>
    public static class UiStyleHelper
    {
        private static Font _arcadeFont;
        private static Font _displayFont;
        private static readonly Dictionary<string, Sprite> SpriteCache = new();

        public static Font DefaultFont
        {
            get
            {
                if (_arcadeFont == null)
                    _arcadeFont = Resources.Load<Font>("Fonts/lilita_one");
                if (_arcadeFont == null)
                    _arcadeFont = Resources.Load<Font>("Fonts/russo_one");
                if (_arcadeFont == null)
                    _arcadeFont = Resources.GetBuiltinResource<Font>("LegacyRuntime.ttf");
                return _arcadeFont;
            }
        }

        public static Font DisplayFont
        {
            get
            {
                if (_displayFont == null)
                    _displayFont = Resources.Load<Font>("Fonts/lilita_one") ?? DefaultFont;
                return _displayFont;
            }
        }

        // ── Procedural Sprite Generators ──

        private static string ColorKey(Color c) =>
            $"{Mathf.RoundToInt(c.r * 255)}_{Mathf.RoundToInt(c.g * 255)}_{Mathf.RoundToInt(c.b * 255)}_{Mathf.RoundToInt(c.a * 255)}";

        /// <summary>
        /// Generates a crisp 256x128 9-sliced glossy raised 3D arcade pill/squircle button sprite
        /// with 4 distinct layers: dark outline, thick 3D bottom lip, 2-stop gradient face,
        /// and curved glossy top specular shine.
        /// </summary>
        public static Sprite GetArcadeButtonSprite(Color baseColor, float lipRatio = 0.16f, float cornerRadius = 48f)
        {
            float clampedRadius = Mathf.Clamp(cornerRadius, 24f, 58f);
            float clampedLip = Mathf.Clamp(lipRatio, 0.11f, 0.22f);
            string key = $"btn256_{ColorKey(baseColor)}_{Mathf.RoundToInt(clampedLip * 100)}_{Mathf.RoundToInt(clampedRadius)}";
            if (SpriteCache.TryGetValue(key, out var cached) && cached != null) return cached;

            const int w = 256;
            const int h = 128;
            var tex = new Texture2D(w, h, TextureFormat.RGBA32, false)
            {
                wrapMode = TextureWrapMode.Clamp,
                filterMode = FilterMode.Bilinear
            };

            // Layer 1: Deep dark outer outline (~3.5px)
            Color outlineCol = new Color(0.025f, 0.045f, 0.11f, baseColor.a);

            // Layer 2: Thick raised 3D bottom lip (darker, saturated shadow tone)
            Color lipBase = new Color(
                baseColor.r * 0.42f,
                baseColor.g * 0.40f,
                baseColor.b * 0.46f,
                baseColor.a);
            Color lipDark = Color.Lerp(lipBase, new Color(0.03f, 0.05f, 0.12f, baseColor.a), 0.35f);

            // Layer 3: Vibrant saturated 2-stop vertical gradient face
            Color faceTop = Color.Lerp(baseColor, Color.white, 0.22f);
            Color faceBot = Color.Lerp(baseColor, Color.black, 0.16f);
            faceTop.a = baseColor.a;
            faceBot.a = baseColor.a;

            const float borderW = 4.0f;
            float lipH = h * clampedLip; // ~16-20 texels (~14px in UI)
            float faceH = h - lipH;
            float faceRadius = Mathf.Max(18f, clampedRadius - 3f);

            var pixels = new Color32[w * h];

            for (int y = 0; y < h; y++)
            {
                for (int x = 0; x < w; x++)
                {
                    float px = x + 0.5f;
                    float py = y + 0.5f;

                    float distOuter = RoundedRectSDF(px, py, w, h, clampedRadius);
                    float alphaOuter = Mathf.Clamp01(0.5f - distOuter);
                    if (alphaOuter <= 0.001f)
                    {
                        pixels[y * w + x] = new Color32(0, 0, 0, 0);
                        continue;
                    }

                    float innerMask = Mathf.Clamp01(0.5f - (distOuter + borderW));

                    // Raised button face is offset upward by lipH, exposing the thick 3D lip below
                    float distFace = RoundedRectSDF(px, py - lipH * 0.5f, w, faceH, faceRadius) + borderW;
                    // Align face top flush with inner top border
                    float faceCenterOffset = lipH * 0.5f;
                    distFace = RoundedRectSDF(px, py - faceCenterOffset, w, faceH, faceRadius) + borderW;
                    float faceMask = Mathf.Clamp01(0.5f - distFace);

                    // Subtle bevel shading along the 3D bottom lip
                    float lipT = Mathf.Clamp01((py - borderW) / Mathf.Max(1f, lipH));
                    Color lipCol = Color.Lerp(lipDark, lipBase, lipT);

                    // 2-stop vertical gradient on the button face
                    float faceMinY = lipH + borderW;
                    float faceMaxY = h - borderW;
                    float fy = Mathf.Clamp01((py - faceMinY) / Mathf.Max(1f, faceMaxY - faceMinY));
                    Color bodyCol = Color.Lerp(faceBot, faceTop, Mathf.SmoothStep(0f, 1f, fy));

                    // Crisp 2px inner rim shine along the top edge of the face
                    float distToTopRim = Mathf.Abs(distFace);
                    if (fy > 0.65f && distToTopRim < 2.2f)
                    {
                        float rimFactor = (1f - distToTopRim / 2.2f) * Mathf.SmoothStep(0.65f, 0.92f, fy);
                        bodyCol = Color.Lerp(bodyCol, Color.white, 0.34f * rimFactor);
                    }

                    // Layer 4: Glossy curved white top shine highlight (~0.35 alpha)
                    float edgeDist = -(distFace);
                    if (fy > 0.50f && edgeDist > 3.5f)
                    {
                        // Curved specular arc: slightly higher in the middle, hugging the upper capsule curve
                        float nx = (px - w * 0.5f) / (w * 0.44f);
                        float curveDip = 0.08f * nx * nx;
                        float shineBottom = 0.54f + curveDip;
                        if (fy > shineBottom)
                        {
                            float horizFade = Mathf.Clamp01(1f - Mathf.Pow(Mathf.Abs(nx), 4f));
                            float bottomEdge = Mathf.SmoothStep(shineBottom, shineBottom + 0.05f, fy);
                            float topTaper = Mathf.Lerp(0.28f, 0.38f, Mathf.SmoothStep(shineBottom, 0.96f, fy));
                            float shineAlpha = topTaper * bottomEdge * horizFade;
                            bodyCol = Color.Lerp(bodyCol, Color.white, shineAlpha);
                        }
                    }

                    // Thin dark divider crease between face and 3D bottom lip
                    if (faceMask > 0.05f && faceMask < 0.55f && fy < 0.25f)
                    {
                        bodyCol = Color.Lerp(bodyCol, outlineCol, 0.35f);
                    }

                    Color fill = Color.Lerp(lipCol, bodyCol, faceMask);
                    Color finalCol = Color.Lerp(outlineCol, fill, innerMask);
                    finalCol.a *= alphaOuter;
                    pixels[y * w + x] = finalCol;
                }
            }

            tex.SetPixels32(pixels);
            tex.Apply();

            float bX = Mathf.Clamp(clampedRadius + 6f, 36f, 68f);
            float bTop = Mathf.Clamp(clampedRadius * 0.72f + 4f, 28f, 48f);
            float bBot = Mathf.Clamp(clampedRadius * 0.72f + lipH, 36f, 62f);
            var sprite = Sprite.Create(tex, new Rect(0, 0, w, h), new Vector2(0.5f, 0.5f), 100f, 0, SpriteMeshType.FullRect, new Vector4(bX, bBot, bX, bTop));
            SpriteCache[key] = sprite;
            return sprite;
        }

        /// <summary>
        /// Generates a 256x256 9-sliced rounded-corner dark-navy glass card with glowing rim,
        /// subtle inner glow, top specular sheen, and bottom depth lip.
        /// </summary>
        public static Sprite GetArcadeCardSprite(Color baseColor, Color rimColor, float cornerRadius = 36f)
        {
            float r = Mathf.Clamp(cornerRadius, 28f, 56f);
            string key = $"card256_{ColorKey(baseColor)}_{ColorKey(rimColor)}_{Mathf.RoundToInt(r)}";
            if (SpriteCache.TryGetValue(key, out var cached) && cached != null) return cached;

            const int size = 256;
            var tex = new Texture2D(size, size, TextureFormat.RGBA32, false)
            {
                wrapMode = TextureWrapMode.Clamp,
                filterMode = FilterMode.Bilinear
            };

            Color outerOutline = new Color(0.02f, 0.04f, 0.10f, baseColor.a);
            Color topCol = Color.Lerp(baseColor, Color.white, 0.14f);
            Color botCol = Color.Lerp(baseColor, Color.black, 0.28f);
            Color lipCol = Color.Lerp(baseColor, Color.black, 0.54f);
            topCol.a = baseColor.a;
            botCol.a = baseColor.a;
            lipCol.a = baseColor.a;

            const float outerW = 2.5f;
            const float rimW = 4.5f;
            const float lipH = 12f;
            var pixels = new Color32[size * size];

            for (int y = 0; y < size; y++)
            {
                for (int x = 0; x < size; x++)
                {
                    float px = x + 0.5f;
                    float py = y + 0.5f;
                    float distOuter = RoundedRectSDF(px, py, size, size, r);
                    float alphaOuter = Mathf.Clamp01(0.5f - distOuter);
                    if (alphaOuter <= 0.001f)
                    {
                        pixels[y * size + x] = new Color32(0, 0, 0, 0);
                        continue;
                    }

                    float insideOuter = Mathf.Clamp01(0.5f - (distOuter + outerW));
                    float distRim = distOuter + outerW + rimW;
                    float insideRim = Mathf.Clamp01(0.5f - distRim);

                    float distFace = RoundedRectSDF(px, py - lipH * 0.5f, size, size - lipH, r - 3f) + outerW + rimW;
                    float faceMask = Mathf.Clamp01(0.5f - distFace);

                    float fy = Mathf.Clamp01((py - lipH) / (size - lipH));
                    Color body = Color.Lerp(botCol, topCol, fy);

                    // Subtle inner rim glow right inside the border
                    float innerDist = -distRim;
                    if (innerDist > 0f && innerDist < 16f)
                    {
                        float glow = Mathf.Pow(1f - innerDist / 16f, 2f) * 0.22f;
                        body = Color.Lerp(body, rimColor, glow);
                    }

                    // Soft glass specular sheen across upper 26%
                    if (fy > 0.74f)
                    {
                        float sheen = Mathf.SmoothStep(0.74f, 0.98f, fy);
                        body = Color.Lerp(body, Color.white, 0.16f * sheen);
                    }

                    Color fill = Color.Lerp(lipCol, body, faceMask);
                    Color withRim = Color.Lerp(rimColor, fill, insideRim);
                    Color finalCol = Color.Lerp(outerOutline, withRim, insideOuter);
                    finalCol.a *= alphaOuter;
                    pixels[y * size + x] = finalCol;
                }
            }

            tex.SetPixels32(pixels);
            tex.Apply();

            float b = Mathf.Clamp(r + 12f, 40f, 70f);
            float bBot = Mathf.Clamp(r + lipH + 8f, 48f, 78f);
            var sprite = Sprite.Create(tex, new Rect(0, 0, size, size), new Vector2(0.5f, 0.5f), 100f, 0, SpriteMeshType.FullRect, new Vector4(b, bBot, b, b));
            SpriteCache[key] = sprite;
            return sprite;
        }

        /// <summary>
        /// Generates a crisp 256x128 9-sliced capsule pill sprite for HUD counters, badges, and progress tracks.
        /// </summary>
        public static Sprite GetPillSprite(Color fillColor, Color borderColor)
        {
            string key = $"pill256_{ColorKey(fillColor)}_{ColorKey(borderColor)}";
            if (SpriteCache.TryGetValue(key, out var cached) && cached != null) return cached;

            const int w = 256;
            const int h = 128;
            const float radius = 56f;
            const float borderW = 5.0f;

            var tex = new Texture2D(w, h, TextureFormat.RGBA32, false)
            {
                wrapMode = TextureWrapMode.Clamp,
                filterMode = FilterMode.Bilinear
            };

            Color topCol = Color.Lerp(fillColor, Color.white, 0.20f);
            Color botCol = Color.Lerp(fillColor, Color.black, 0.16f);
            topCol.a = fillColor.a;
            botCol.a = fillColor.a;
            var pixels = new Color32[w * h];

            for (int y = 0; y < h; y++)
            {
                float fy = y / (float)(h - 1);
                for (int x = 0; x < w; x++)
                {
                    float d = RoundedRectSDF(x + 0.5f, y + 0.5f, w, h, radius);
                    float a = Mathf.Clamp01(0.5f - d);
                    if (a <= 0.001f)
                    {
                        pixels[y * w + x] = new Color32(0, 0, 0, 0);
                        continue;
                    }

                    float inner = Mathf.Clamp01(0.5f - (d + borderW));
                    Color body = Color.Lerp(botCol, topCol, fy);

                    // Glossy pill highlight
                    if (fy > 0.56f)
                    {
                        float gloss = Mathf.SmoothStep(0.56f, 0.94f, fy);
                        body = Color.Lerp(body, Color.white, 0.24f * gloss);
                    }

                    Color col = Color.Lerp(borderColor, body, inner);
                    col.a *= a;
                    pixels[y * w + x] = col;
                }
            }

            tex.SetPixels32(pixels);
            tex.Apply();

            var sprite = Sprite.Create(tex, new Rect(0, 0, w, h), new Vector2(0.5f, 0.5f), 100f, 0, SpriteMeshType.FullRect, new Vector4(60f, 48f, 60f, 48f));
            SpriteCache[key] = sprite;
            return sprite;
        }

        /// <summary>
        /// Generates a crisp anti-aliased glossy 3D circle sprite (round buttons, badges, joystick thumbstick).
        /// </summary>
        public static Sprite GetCircleSprite(Color baseColor, bool glossy3D = true)
        {
            string key = $"circ256_{ColorKey(baseColor)}_{(glossy3D ? 1 : 0)}";
            if (SpriteCache.TryGetValue(key, out var cached) && cached != null) return cached;

            const int size = 192;
            float half = size * 0.5f;
            float r = half - 3f;
            var tex = new Texture2D(size, size, TextureFormat.RGBA32, false)
            {
                wrapMode = TextureWrapMode.Clamp,
                filterMode = FilterMode.Bilinear
            };

            Color borderCol = new Color(0.025f, 0.045f, 0.11f, baseColor.a);
            Color lipCol = new Color(baseColor.r * 0.42f, baseColor.g * 0.40f, baseColor.b * 0.46f, baseColor.a);
            var pixels = new Color32[size * size];

            for (int y = 0; y < size; y++)
            {
                for (int x = 0; x < size; x++)
                {
                    float dx = (x + 0.5f) - half;
                    float dy = (y + 0.5f) - half;
                    float dist = Mathf.Sqrt(dx * dx + dy * dy) - r;
                    float a = Mathf.Clamp01(0.5f - dist);
                    if (a <= 0.001f)
                    {
                        pixels[y * size + x] = new Color32(0, 0, 0, 0);
                        continue;
                    }

                    Color col = baseColor;
                    if (glossy3D)
                    {
                        float inner = Mathf.Clamp01(0.5f - (dist + 6.0f));
                        // Face shifted up for visible 3D bottom lip
                        float faceDist = Mathf.Sqrt(dx * dx + (dy - 9f) * (dy - 9f)) - (r - 8f);
                        float faceMask = Mathf.Clamp01(0.5f - faceDist);
                        float fy = Mathf.Clamp01((y - 9f) / (size - 18f));
                        Color body = Color.Lerp(Color.Lerp(baseColor, Color.black, 0.16f), Color.Lerp(baseColor, Color.white, 0.24f), fy);

                        // Gloss highlight oval near top
                        float gx = dx / (r * 0.52f);
                        float gy = (dy - r * 0.38f) / (r * 0.24f);
                        float gloss = Mathf.Clamp01(1f - (gx * gx + gy * gy));
                        body = Color.Lerp(body, Color.white, gloss * 0.42f);

                        col = Color.Lerp(borderCol, Color.Lerp(lipCol, body, faceMask), inner);
                    }

                    col.a *= a;
                    pixels[y * size + x] = col;
                }
            }

            tex.SetPixels32(pixels);
            tex.Apply();

            var sprite = Sprite.Create(tex, new Rect(0, 0, size, size), new Vector2(0.5f, 0.5f), 100f);
            SpriteCache[key] = sprite;
            return sprite;
        }

        /// <summary>
        /// Generates a sleek glowing translucent ring sprite for the virtual joystick outer ring.
        /// </summary>
        public static Sprite GetRingSprite(Color ringColor, float thicknessRatio = 0.09f)
        {
            string key = $"ring_{ColorKey(ringColor)}_{Mathf.RoundToInt(thicknessRatio * 1000)}";
            if (SpriteCache.TryGetValue(key, out var cached) && cached != null) return cached;

            const int size = 256;
            float half = size * 0.5f;
            float outerR = half - 6f;
            float thick = size * thicknessRatio;
            float innerR = outerR - thick;

            var tex = new Texture2D(size, size, TextureFormat.RGBA32, false)
            {
                wrapMode = TextureWrapMode.Clamp,
                filterMode = FilterMode.Bilinear
            };

            var pixels = new Color32[size * size];
            for (int y = 0; y < size; y++)
            {
                for (int x = 0; x < size; x++)
                {
                    float dx = (x + 0.5f) - half;
                    float dy = (y + 0.5f) - half;
                    float d = Mathf.Sqrt(dx * dx + dy * dy);

                    float discMask = Mathf.Clamp01(outerR - d);
                    float ringMask = Mathf.Clamp01(outerR - d) * Mathf.Clamp01(d - innerR);
                    float halo = Mathf.Exp(-Mathf.Abs(d - (outerR - thick * 0.5f)) * 0.14f) * 0.35f;

                    Color col = ringColor;
                    float alpha = discMask * 0.12f + ringMask * 0.85f + halo * ringColor.a;
                    if (ringMask > 0.5f)
                        col = Color.Lerp(ringColor, Color.white, 0.35f);

                    col.a = Mathf.Clamp01(alpha) * ringColor.a;
                    pixels[y * size + x] = col;
                }
            }

            tex.SetPixels32(pixels);
            tex.Apply();

            var sprite = Sprite.Create(tex, new Rect(0, 0, size, size), new Vector2(0.5f, 0.5f), 100f);
            SpriteCache[key] = sprite;
            return sprite;
        }

        private static float RoundedRectSDF(float px, float py, float w, float h, float r)
        {
            float cx = w * 0.5f;
            float cy = h * 0.5f;
            float bx = cx - r;
            float by = cy - r;
            float qx = Mathf.Abs(px - cx) - bx;
            float qy = Mathf.Abs(py - cy) - by;
            float outside = Mathf.Sqrt(Mathf.Max(qx, 0f) * Mathf.Max(qx, 0f) + Mathf.Max(qy, 0f) * Mathf.Max(qy, 0f));
            float inside = Mathf.Min(Mathf.Max(qx, qy), 0f);
            return outside + inside - r;
        }

        // ── UI Element Builders ──

        public static GameObject CreatePanel(Transform parent, string name, Color bgColor, bool stretch = true)
        {
            var go = new GameObject(name, typeof(RectTransform), typeof(Image));
            go.transform.SetParent(parent, false);
            var img = go.GetComponent<Image>();
            img.color = bgColor;
            if (stretch) Stretch(go.GetComponent<RectTransform>());
            return go;
        }

        public static GameObject CreateArcadeCard(Transform parent, string name, Color bgColor, Color rimColor, float cornerRadius = 36f)
        {
            var go = new GameObject(name, typeof(RectTransform), typeof(Image));
            go.transform.SetParent(parent, false);
            var img = go.GetComponent<Image>();
            img.sprite = GetArcadeCardSprite(bgColor, rimColor, cornerRadius);
            img.type = Image.Type.Sliced;
            img.pixelsPerUnitMultiplier = 1.0f;
            img.color = Color.white;
            return go;
        }

        public static GameObject CreatePill(Transform parent, string name, Color fillColor, Color borderColor)
        {
            var go = new GameObject(name, typeof(RectTransform), typeof(Image));
            go.transform.SetParent(parent, false);
            var img = go.GetComponent<Image>();
            img.sprite = GetPillSprite(fillColor, borderColor);
            img.type = Image.Type.Sliced;
            img.pixelsPerUnitMultiplier = 1.15f;
            img.color = Color.white;
            return go;
        }

        public static RectTransform CreateRect(Transform parent, string name, Vector2 anchorMin, Vector2 anchorMax, Vector2 offsetMin, Vector2 offsetMax)
        {
            var go = new GameObject(name, typeof(RectTransform));
            go.transform.SetParent(parent, false);
            var rt = go.GetComponent<RectTransform>();
            rt.anchorMin = anchorMin;
            rt.anchorMax = anchorMax;
            rt.offsetMin = offsetMin;
            rt.offsetMax = offsetMax;
            return rt;
        }

        public static Text CreateText(
            Transform parent,
            string name,
            string content,
            int fontSize,
            Color color,
            TextAnchor align = TextAnchor.MiddleCenter,
            FontStyle style = FontStyle.Normal,
            bool addArcadeOutline = true,
            float outlineThickness = 2.6f)
        {
            var go = new GameObject(name, typeof(RectTransform), typeof(Text));
            go.transform.SetParent(parent, false);
            var t = go.GetComponent<Text>();
            t.font = DefaultFont;
            t.text = content;
            t.fontSize = fontSize;
            t.color = color;
            t.alignment = align;
            // LilitaOne is already an ultra-bold display font; avoid synthetic Bold distortion on custom TTF
            t.fontStyle = (t.font != null && t.font.name.Contains("LegacyRuntime")) ? FontStyle.Bold : style;
            t.horizontalOverflow = HorizontalWrapMode.Wrap;
            t.verticalOverflow = VerticalWrapMode.Overflow;
            t.raycastTarget = false;

            if (addArcadeOutline)
            {
                var outline = go.AddComponent<ArcadeOutline>();
                outline.effectColor = new Color(0.02f, 0.04f, 0.11f, 0.96f);
                outline.effectDistance = new Vector2(outlineThickness, outlineThickness);

                var drop = go.AddComponent<Shadow>();
                drop.effectColor = new Color(0f, 0f, 0f, 0.72f);
                drop.effectDistance = new Vector2(0f, -Mathf.Max(3.5f, outlineThickness * 1.6f));
            }

            return t;
        }

        /// <summary>
        /// Creates a raised glossy 3D arcade pill/squircle button with dark outline,
        /// thick 3D bottom lip, vibrant vertical gradient, curved top shine, and spring press juice.
        /// </summary>
        public static Button CreateButton(
            Transform parent,
            string name,
            string label,
            Color bgColor,
            Color textColor,
            int fontSize,
            UnityAction onClick,
            float lipRatio = 0.16f,
            float cornerRadius = 48f)
        {
            var go = new GameObject(name, typeof(RectTransform), typeof(Image), typeof(Button), typeof(ArcadeButtonJuice));
            go.transform.SetParent(parent, false);
            var img = go.GetComponent<Image>();
            img.sprite = GetArcadeButtonSprite(bgColor, lipRatio, cornerRadius);
            img.type = Image.Type.Sliced;
            img.pixelsPerUnitMultiplier = 1.0f;
            img.color = Color.white;

            var btn = go.GetComponent<Button>();
            btn.transition = Selectable.Transition.ColorTint;
            var colors = btn.colors;
            colors.normalColor = Color.white;
            colors.highlightedColor = new Color(1.06f, 1.06f, 1.06f, 1f);
            colors.pressedColor = new Color(0.90f, 0.90f, 0.90f, 1f);
            colors.selectedColor = new Color(1.05f, 1.05f, 1.05f, 1f);
            colors.fadeDuration = 0.06f;
            btn.colors = colors;

            btn.onClick.AddListener(() =>
            {
                SoundManager3D.Instance?.PlayClick();
                onClick?.Invoke();
            });

            if (!string.IsNullOrEmpty(label))
            {
                var txt = CreateText(go.transform, "Label", label, fontSize, textColor, TextAnchor.MiddleCenter, FontStyle.Normal, true, 2.5f);
                var trt = txt.GetComponent<RectTransform>();
                trt.anchorMin = Vector2.zero;
                trt.anchorMax = Vector2.one;
                // Center label on the raised 3D button face above the bottom lip
                trt.offsetMin = new Vector2(14f, 14f);
                trt.offsetMax = new Vector2(-14f, -4f);
            }

            return btn;
        }

        /// <summary>
        /// Creates a round glossy 3D icon button (Settings, Pause, Quests).
        /// </summary>
        public static Button CreateRoundButton(
            Transform parent,
            string name,
            string iconLabel,
            Color bgColor,
            Color textColor,
            int fontSize,
            UnityAction onClick)
        {
            var go = new GameObject(name, typeof(RectTransform), typeof(Image), typeof(Button), typeof(ArcadeButtonJuice));
            go.transform.SetParent(parent, false);
            var img = go.GetComponent<Image>();
            img.sprite = GetCircleSprite(bgColor, true);
            img.color = Color.white;

            var btn = go.GetComponent<Button>();
            var colors = btn.colors;
            colors.normalColor = Color.white;
            colors.highlightedColor = new Color(1.08f, 1.08f, 1.08f, 1f);
            colors.pressedColor = new Color(0.86f, 0.86f, 0.86f, 1f);
            colors.fadeDuration = 0.06f;
            btn.colors = colors;

            btn.onClick.AddListener(() =>
            {
                SoundManager3D.Instance?.PlayClick();
                onClick?.Invoke();
            });

            var txt = CreateText(go.transform, "Icon", iconLabel, fontSize, textColor, TextAnchor.MiddleCenter, FontStyle.Normal, true, 2.2f);
            var trt = txt.GetComponent<RectTransform>();
            trt.anchorMin = Vector2.zero;
            trt.anchorMax = Vector2.one;
            trt.offsetMin = new Vector2(2f, 8f);
            trt.offsetMax = new Vector2(-2f, -2f);

            return btn;
        }

        public static void SetButtonColor(Button btn, Color newBgColor, float lipRatio = 0.16f, float cornerRadius = 48f)
        {
            if (btn == null) return;
            var img = btn.GetComponent<Image>();
            if (img != null)
            {
                img.sprite = GetArcadeButtonSprite(newBgColor, lipRatio, cornerRadius);
                img.type = Image.Type.Sliced;
                img.pixelsPerUnitMultiplier = 1.0f;
                img.color = Color.white;
            }
        }

        public static void Stretch(RectTransform rt, float padX = 0f, float padY = 0f)
        {
            rt.anchorMin = Vector2.zero;
            rt.anchorMax = Vector2.one;
            rt.offsetMin = new Vector2(padX, padY);
            rt.offsetMax = new Vector2(-padX, -padY);
        }
    }
}
