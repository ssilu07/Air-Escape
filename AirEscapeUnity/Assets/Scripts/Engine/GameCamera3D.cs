using UnityEngine;

namespace AirEscape.Engine
{
    /// <summary>
    /// Smooth 3D chase/angled overhead camera with speed-boost FOV and impact shake.
    /// </summary>
    public class GameCamera3D : MonoBehaviour
    {
        // Tactical 3D angled chase camera: showcases the 5th-gen fighter jet in the lower third
        // while revealing 60+ units of forward corridor so incoming missiles & hazards are easy to read and dodge.
        public Vector3 FollowOffset = new(0f, 22f, -24f);
        public Vector3 LookAheadOffset = new(0f, 0f, 18f);
        public float BaseFov = 52f;
        public float BoostFov = 62f;

        private Camera _cam;
        private float _shakeTimer;
        private float _shakeIntensity;
        private Vector3 _smoothedAnchor;

        private void Awake()
        {
            _cam = GetComponent<Camera>();
            if (_cam == null) _cam = Camera.main;
        }

        public void SnapTo(Vector3 targetPos)
        {
            _smoothedAnchor = targetPos;
            ApplyCameraTransform(false);
        }

        public void TriggerShake(float intensity, float duration)
        {
            _shakeIntensity = Mathf.Max(_shakeIntensity, intensity);
            _shakeTimer = Mathf.Max(_shakeTimer, duration);
        }

        public void Tick(float dt, Vector3 targetPos, bool speedBoostActive)
        {
            _smoothedAnchor = Vector3.Lerp(_smoothedAnchor, targetPos, Mathf.Clamp01(dt * 9f));
            if (_shakeTimer > 0f)
            {
                _shakeTimer -= dt;
                if (_shakeTimer <= 0f) _shakeIntensity = 0f;
            }

            if (_cam != null)
            {
                float targetFov = speedBoostActive ? BoostFov : BaseFov;
                _cam.fieldOfView = Mathf.Lerp(_cam.fieldOfView, targetFov, dt * 6f);
            }

            ApplyCameraTransform(true);
        }

        private void ApplyCameraTransform(bool allowShake)
        {
            Vector3 shake = Vector3.zero;
            if (allowShake && _shakeTimer > 0f)
            {
                shake = new Vector3(
                    Random.Range(-_shakeIntensity, _shakeIntensity),
                    Random.Range(-_shakeIntensity * 0.5f, _shakeIntensity * 0.5f),
                    Random.Range(-_shakeIntensity, _shakeIntensity)
                );
            }

            transform.position = _smoothedAnchor + FollowOffset + shake;
            transform.LookAt(_smoothedAnchor + LookAheadOffset);
        }
    }
}
