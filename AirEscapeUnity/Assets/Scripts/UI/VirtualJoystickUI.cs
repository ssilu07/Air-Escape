using AirEscape.Data;
using AirEscape.Engine;
using UnityEngine;
using UnityEngine.EventSystems;
using UnityEngine.UI;

namespace AirEscape.UI
{
    /// <summary>
    /// Handles Joystick, Touch-Steer, and Left/Right Button controls on the Gameplay HUD.
    /// </summary>
    public class VirtualJoystickUI : MonoBehaviour, IPointerDownHandler, IDragHandler, IPointerUpHandler
    {
        private RectTransform _bg;
        private RectTransform _knob;
        private GameObject _buttonRow;
        private bool _leftHeld;
        private bool _rightHeld;
        private float _buttonSteerAngle;
        private Vector2 _dragOrigin;
        private float _maxRadius = 70f;

        public void Build(Transform parent)
        {
            var rt = gameObject.AddComponent<RectTransform>();
            UiStyleHelper.Stretch(rt);

            // Transparent full-screen touch catcher
            var catcher = gameObject.AddComponent<Image>();
            catcher.color = new Color(0f, 0f, 0f, 0.001f);

            // Joystick visuals
            var bgGo = UiStyleHelper.CreatePanel(transform, "JoystickBg", new Color(1f, 1f, 1f, 0.14f), false);
            _bg = bgGo.GetComponent<RectTransform>();
            _bg.sizeDelta = new Vector2(160f, 160f);
            _bg.anchorMin = new Vector2(0.5f, 0f);
            _bg.anchorMax = new Vector2(0.5f, 0f);
            _bg.anchoredPosition = new Vector2(0f, 140f);
            bgGo.GetComponent<Image>().raycastTarget = false;

            var knobGo = UiStyleHelper.CreatePanel(bgGo.transform, "JoystickKnob", new Color(0f, 0.9f, 1f, 0.65f), false);
            _knob = knobGo.GetComponent<RectTransform>();
            _knob.sizeDelta = new Vector2(64f, 64f);
            knobGo.GetComponent<Image>().raycastTarget = false;

            // Left / Right Buttons mode
            _buttonRow = new GameObject("SteerButtons", typeof(RectTransform));
            _buttonRow.transform.SetParent(transform, false);
            var brt = _buttonRow.GetComponent<RectTransform>();
            brt.anchorMin = new Vector2(0f, 0f);
            brt.anchorMax = new Vector2(1f, 0f);
            brt.offsetMin = new Vector2(30f, 40f);
            brt.offsetMax = new Vector2(-30f, 170f);

            var leftBtn = UiStyleHelper.CreateButton(_buttonRow.transform, "LeftBtn", "< LEFT", new Color(0.1f, 0.2f, 0.35f, 0.7f), Color.white, 24, null);
            var lrt = leftBtn.GetComponent<RectTransform>();
            lrt.anchorMin = new Vector2(0f, 0f); lrt.anchorMax = new Vector2(0.32f, 1f);
            lrt.offsetMin = Vector2.zero; lrt.offsetMax = Vector2.zero;
            AddHoldEvents(leftBtn.gameObject, held => _leftHeld = held);

            var rightBtn = UiStyleHelper.CreateButton(_buttonRow.transform, "RightBtn", "RIGHT >", new Color(0.1f, 0.2f, 0.35f, 0.7f), Color.white, 24, null);
            var rrt = rightBtn.GetComponent<RectTransform>();
            rrt.anchorMin = new Vector2(0.68f, 0f); rrt.anchorMax = new Vector2(1f, 1f);
            rrt.offsetMin = Vector2.zero; rrt.offsetMax = Vector2.zero;
            AddHoldEvents(rightBtn.gameObject, held => _rightHeld = held);

            RefreshControlMode();
        }

        public void RefreshControlMode()
        {
            int mode = GameData.ControlType;
            if (_bg != null) _bg.gameObject.SetActive(mode == 0);
            if (_buttonRow != null) _buttonRow.SetActive(mode == 2);
            _leftHeld = false;
            _rightHeld = false;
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
            trigger.triggers.Add(down);
            trigger.triggers.Add(up);
        }

        private void Update()
        {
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
            _dragOrigin = eventData.position;
            UpdateDrag(eventData.position);
        }

        public void OnDrag(PointerEventData eventData)
        {
            if (GameData.ControlType == 2) return;
            UpdateDrag(eventData.position);
        }

        public void OnPointerUp(PointerEventData eventData)
        {
            if (GameData.ControlType == 2) return;
            if (_knob != null) _knob.anchoredPosition = Vector2.zero;
            GameOrchestrator3D.Instance?.SetTouchInput(Vector2.zero);
        }

        private void UpdateDrag(Vector2 pointerPos)
        {
            Vector2 delta = GameData.ControlType == 0
                ? pointerPos - _dragOrigin
                : pointerPos - new Vector2(Screen.width * 0.5f, Screen.height * 0.35f);

            if (delta.sqrMagnitude < 16f)
            {
                GameOrchestrator3D.Instance?.SetTouchInput(Vector2.zero);
                return;
            }

            Vector2 clamped = Vector2.ClampMagnitude(delta, _maxRadius);
            if (_knob != null && GameData.ControlType == 0) _knob.anchoredPosition = clamped;
            GameOrchestrator3D.Instance?.SetTouchInput(clamped.normalized);
        }
    }
}
