using AirEscape.Data;
using AirEscape.Engine;
using UnityEngine;
using UnityEngine.EventSystems;
using UnityEngine.UI;

namespace AirEscape.UI
{
    /// <summary>
    /// Sleek 3D arcade Virtual Joystick (translucent glowing ring + glossy thumbstick),
    /// Touch-Drag, and 3D arcade Left/Right Button controls for the Gameplay HUD.
    /// </summary>
    public class VirtualJoystickUI : MonoBehaviour, IPointerDownHandler, IDragHandler, IPointerUpHandler
    {
        private RectTransform _bg;
        private Image _bgImg;
        private RectTransform _knob;
        private Image _knobImg;
        private RectTransform _knobGlow;
        private GameObject _buttonRow;

        private bool _leftHeld;
        private bool _rightHeld;
        private bool _dragging;
        private bool _flickTriggered;
        private float _buttonSteerAngle;
        private float _lastTapTime = -10f;
        private float _pointerDownTime;
        private Vector2 _lastTapPos;
        private Vector2 _dragOrigin;
        private Vector2 _homeAnchoredPos = new(0f, 165f);
        private float _maxRadius = 74f;
        private float _visualAlpha = 0.42f;

        public void Build(Transform parent)
        {
            var rt = gameObject.AddComponent<RectTransform>();
            UiStyleHelper.Stretch(rt);

            // Transparent full-screen touch catcher
            var catcher = gameObject.AddComponent<Image>();
            catcher.color = new Color(0f, 0f, 0f, 0.001f);

            // Sleek translucent glowing outer ring
            var bgGo = new GameObject("JoystickRing", typeof(RectTransform), typeof(Image));
            bgGo.transform.SetParent(transform, false);
            _bg = bgGo.GetComponent<RectTransform>();
            _bg.sizeDelta = new Vector2(188f, 188f);
            _bg.anchorMin = new Vector2(0.5f, 0f);
            _bg.anchorMax = new Vector2(0.5f, 0f);
            _bg.anchoredPosition = _homeAnchoredPos;
            _bgImg = bgGo.GetComponent<Image>();
            _bgImg.sprite = UiStyleHelper.GetRingSprite(new Color(0.10f, 0.90f, 1f, 0.95f), 0.075f);
            _bgImg.color = new Color(1f, 1f, 1f, _visualAlpha);
            _bgImg.raycastTarget = false;

            // Soft cyan halo behind thumbstick
            var glowGo = new GameObject("ThumbGlow", typeof(RectTransform), typeof(Image));
            glowGo.transform.SetParent(bgGo.transform, false);
            _knobGlow = glowGo.GetComponent<RectTransform>();
            _knobGlow.sizeDelta = new Vector2(96f, 96f);
            _knobGlow.anchoredPosition = Vector2.zero;
            var glowImg = glowGo.GetComponent<Image>();
            glowImg.sprite = UiStyleHelper.GetRingSprite(new Color(0f, 0.92f, 1f, 0.55f), 0.35f);
            glowImg.color = new Color(1f, 1f, 1f, 0.55f);
            glowImg.raycastTarget = false;

            // Glossy glowing 3D thumbstick
            var knobGo = new GameObject("JoystickThumbstick", typeof(RectTransform), typeof(Image));
            knobGo.transform.SetParent(bgGo.transform, false);
            _knob = knobGo.GetComponent<RectTransform>();
            _knob.sizeDelta = new Vector2(72f, 72f);
            _knob.anchoredPosition = Vector2.zero;
            _knobImg = knobGo.GetComponent<Image>();
            _knobImg.sprite = UiStyleHelper.GetCircleSprite(Palette.UiAccentCyan, true);
            _knobImg.color = Color.white;
            _knobImg.raycastTarget = false;

            // Glossy 3D Left / Right Steer Buttons mode
            _buttonRow = new GameObject("SteerButtons", typeof(RectTransform));
            _buttonRow.transform.SetParent(transform, false);
            var brt = _buttonRow.GetComponent<RectTransform>();
            brt.anchorMin = new Vector2(0f, 0f);
            brt.anchorMax = new Vector2(1f, 0f);
            brt.offsetMin = new Vector2(28f, 44f);
            brt.offsetMax = new Vector2(-28f, 168f);

            var leftBtn = UiStyleHelper.CreateButton(_buttonRow.transform, "LeftBtn", "<  LEFT", new Color(0.11f, 0.42f, 0.78f, 0.88f), Color.white, 28, null, 0.17f, 56f);
            var lrt = leftBtn.GetComponent<RectTransform>();
            lrt.anchorMin = new Vector2(0f, 0f); lrt.anchorMax = new Vector2(0.36f, 1f);
            lrt.offsetMin = Vector2.zero; lrt.offsetMax = Vector2.zero;
            AddHoldEvents(leftBtn.gameObject, held => _leftHeld = held);

            var rightBtn = UiStyleHelper.CreateButton(_buttonRow.transform, "RightBtn", "RIGHT  >", new Color(0.11f, 0.42f, 0.78f, 0.88f), Color.white, 28, null, 0.17f, 56f);
            var rrt = rightBtn.GetComponent<RectTransform>();
            rrt.anchorMin = new Vector2(0.64f, 0f); rrt.anchorMax = new Vector2(1f, 1f);
            rrt.offsetMin = Vector2.zero; rrt.offsetMax = Vector2.zero;
            AddHoldEvents(rightBtn.gameObject, held => _rightHeld = held);

            RefreshControlMode();
        }

        public void RefreshControlMode()
        {
            int mode = GameData.ControlType;
            if (_bg != null)
            {
                _bg.gameObject.SetActive(mode == 0);
                _bg.anchoredPosition = _homeAnchoredPos;
            }
            if (_knob != null) _knob.anchoredPosition = Vector2.zero;
            if (_knobGlow != null) _knobGlow.anchoredPosition = Vector2.zero;
            if (_buttonRow != null) _buttonRow.SetActive(mode == 2);

            _leftHeld = false;
            _rightHeld = false;
            _dragging = false;
            _buttonSteerAngle = 0f;
            if (GameOrchestrator3D.Instance != null)
                GameOrchestrator3D.Instance.SetTouchInput(Vector2.zero);
        }

        private void AddHoldEvents(GameObject go, System.Action<bool> onChanged)
        {
            var trigger = go.AddComponent<EventTrigger>();
            var down = new EventTrigger.Entry { eventID = EventTriggerType.PointerDown };
            down.callback.AddListener(_ => onChanged(true));
            var up = new EventTrigger.Entry { eventID = EventTriggerType.PointerUp };
            up.callback.AddListener(_ => onChanged(false));
            var exit = new EventTrigger.Entry { eventID = EventTriggerType.PointerExit };
            exit.callback.AddListener(_ => onChanged(false));
            trigger.triggers.Add(down);
            trigger.triggers.Add(up);
            trigger.triggers.Add(exit);
        }

        private void Update()
        {
            float dt = Time.unscaledDeltaTime;

            // Smooth joystick ring fade & return-to-center spring
            if (GameData.ControlType == 0 && _bg != null)
            {
                float targetAlpha = _dragging ? 0.94f : 0.40f;
                _visualAlpha = Mathf.Lerp(_visualAlpha, targetAlpha, dt * 12f);
                if (_bgImg != null) _bgImg.color = new Color(1f, 1f, 1f, _visualAlpha);

                if (!_dragging)
                {
                    _knob.anchoredPosition = Vector2.Lerp(_knob.anchoredPosition, Vector2.zero, dt * 18f);
                    if (_knobGlow != null) _knobGlow.anchoredPosition = _knob.anchoredPosition;
                    _bg.anchoredPosition = Vector2.Lerp(_bg.anchoredPosition, _homeAnchoredPos, dt * 10f);
                }
            }

            if (GameData.ControlType == 2 && GameOrchestrator3D.Instance != null)
            {
                if (_leftHeld) _buttonSteerAngle -= 2.8f * Time.deltaTime;
                else if (_rightHeld) _buttonSteerAngle += 2.8f * Time.deltaTime;
                else _buttonSteerAngle = Mathf.Lerp(_buttonSteerAngle, 0f, Time.deltaTime * 4f);

                _buttonSteerAngle = Mathf.Clamp(_buttonSteerAngle, -1.2f, 1.2f);
                Vector2 dir = new Vector2(Mathf.Sin(_buttonSteerAngle), Mathf.Cos(_buttonSteerAngle));
                GameOrchestrator3D.Instance.SetTouchInput(dir);
            }
        }

        public void OnPointerDown(PointerEventData eventData)
        {
            if (GameData.ControlType == 2) return;
            _dragging = true;
            _flickTriggered = false;
            _pointerDownTime = Time.unscaledTime;
            _dragOrigin = eventData.position;

            // Double-tap anywhere triggers Barrel Roll evade
            if (_pointerDownTime - _lastTapTime <= 0.28f && Vector2.Distance(eventData.position, _lastTapPos) < 60f)
            {
                _lastTapTime = -10f;
                GameOrchestrator3D.Instance?.TriggerPlayerBarrelRoll(0);
            }
            else
            {
                _lastTapTime = _pointerDownTime;
                _lastTapPos = eventData.position;
            }

            // Move floating joystick ring to touch point for responsive mobile feel
            if (GameData.ControlType == 0 && _bg != null)
            {
                var parentRt = _bg.parent as RectTransform;
                if (parentRt != null && RectTransformUtility.ScreenPointToLocalPointInRectangle(parentRt, eventData.position, eventData.pressEventCamera, out Vector2 localPt))
                {
                    float halfH = parentRt.rect.height * 0.5f;
                    float yFromBottom = localPt.y + halfH;
                    float clampedX = Mathf.Clamp(localPt.x, -parentRt.rect.width * 0.36f, parentRt.rect.width * 0.36f);
                    float clampedY = Mathf.Clamp(yFromBottom, 110f, parentRt.rect.height * 0.55f);
                    _bg.anchoredPosition = new Vector2(clampedX, clampedY);
                }
            }

            UpdateDrag(eventData.position);
        }

        public void OnDrag(PointerEventData eventData)
        {
            if (GameData.ControlType == 2) return;
            if (!_flickTriggered && (Time.unscaledTime - _pointerDownTime) < 0.18f)
            {
                Vector2 flick = eventData.position - _dragOrigin;
                if (Mathf.Abs(flick.x) > 84f && Mathf.Abs(flick.x) > Mathf.Abs(flick.y) * 1.45f)
                {
                    _flickTriggered = true;
                    GameOrchestrator3D.Instance?.TriggerPlayerBarrelRoll(flick.x > 0f ? 1 : -1);
                }
            }
            UpdateDrag(eventData.position);
        }

        public void OnPointerUp(PointerEventData eventData)
        {
            if (GameData.ControlType == 2) return;
            _dragging = false;
            _flickTriggered = false;
            GameOrchestrator3D.Instance?.SetTouchInput(Vector2.zero);
        }

        private void UpdateDrag(Vector2 pointerPos)
        {
            Vector2 delta = pointerPos - _dragOrigin;

            if (delta.sqrMagnitude < 36f)
            {
                if (_knob != null && GameData.ControlType == 0)
                {
                    _knob.anchoredPosition = Vector2.zero;
                    if (_knobGlow != null) _knobGlow.anchoredPosition = Vector2.zero;
                }
                GameOrchestrator3D.Instance?.SetTouchInput(Vector2.zero);
                return;
            }

            Vector2 clamped = Vector2.ClampMagnitude(delta, _maxRadius);
            if (_knob != null && GameData.ControlType == 0)
            {
                _knob.anchoredPosition = clamped;
                if (_knobGlow != null) _knobGlow.anchoredPosition = clamped;
            }
            Vector2 scaled = Vector2.ClampMagnitude(delta / (_maxRadius * 0.60f), 1f);
            GameOrchestrator3D.Instance?.SetTouchInput(scaled);
        }
    }
}
