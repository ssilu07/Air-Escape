using UnityEngine;

namespace AirEscape.Engine
{
    public enum CameraMode
    {
        GameplayChase,
        MenuCarrier,
        HangarOrbit,
        TakeoffTransition
    }

    /// <summary>
    /// Multi-mode 3D arcade camera:
    /// - MenuCarrier: cinematic hero framing of the jet idling on the aircraft carrier catapult
    /// - HangarOrbit: interactive turntable inspection framing the jet in the upper viewport
    /// - TakeoffTransition: catapult launch sweep from carrier deck into combat altitude
    /// - GameplayChase: SmoothDamp elastic behind-jet chase cam with threat zoom-out,
    ///   banking tilt, boost FOV, portrait aspect adaptation, and decaying trauma shake.
    /// </summary>
    public class GameCamera3D : MonoBehaviour
    {
        // Wide mobile-first 3D tactical chase camera:
        // Centers the player's jet (~45% height) so front, left, right AND rear flanks
        // are clearly readable on both 9:16 portrait phones and desktop viewports.
        public Vector3 FollowOffset = new(0f, 34f, -24f);
        public Vector3 LookAheadOffset = new(0f, 0f, 4.5f);
        public float BaseFov = 68f;
        public float BoostFov = 76f;
        public float PortraitBaseFov = 82f;
        public float PortraitBoostFov = 90f;

        // Trauma-based shake tuning
        public float TraumaDecay = 1.65f;
        public Vector3 MaxShakeOffset = new(1.15f, 0.65f, 0.95f);
        public float MaxShakeRollDeg = 3.2f;
        public float ShakeStrength = 1.0f;

        public CameraMode Mode { get; private set; } = CameraMode.MenuCarrier;

        private Camera _cam;
        private float _trauma;
        private float _shakeTime;
        private float _fovKick;
        private float _chaseRollDeg;
        private float _threatPullSmooth;
        private float _menuTime;
        private float _hangarYaw = 28f;
        private float _hangarYawVel;
        private Vector3 _smoothedAnchor;
        private Vector3 _anchorVel;
        private Vector3 _activeOffset;
        private Vector3 _activeLookAt;

        private void Awake()
        {
            _cam = GetComponent<Camera>();
            if (_cam == null) _cam = Camera.main;
            FollowOffset = new Vector3(0f, 34f, -24f);
            LookAheadOffset = new Vector3(0f, 0f, 4.5f);
            BaseFov = 68f;
            BoostFov = 76f;
            PortraitBaseFov = 82f;
            PortraitBoostFov = 90f;
            ShakeStrength = PlayerPrefs.GetFloat("ae_shake_strength", 1.0f);
            _activeOffset = FollowOffset;
        }

        public void SetShakeStrength(float strength)
        {
            ShakeStrength = Mathf.Clamp01(strength);
            PlayerPrefs.SetFloat("ae_shake_strength", ShakeStrength);
            PlayerPrefs.Save();
        }

        public void SetMode(CameraMode mode)
        {
            Mode = mode;
            if (mode == CameraMode.HangarOrbit)
            {
                _hangarYaw = 26f;
                _hangarYawVel = 0f;
            }
        }

        public void OrbitDelta(float deltaYaw)
        {
            _hangarYaw += deltaYaw;
            _hangarYawVel = deltaYaw * 18f;
        }

        public void SnapTo(Vector3 targetPos)
        {
            _smoothedAnchor = targetPos;
            _anchorVel = Vector3.zero;
            _trauma = 0f;
            _fovKick = 0f;
            _chaseRollDeg = 0f;
            _threatPullSmooth = 0f;
            _activeOffset = FollowOffset;
            _activeLookAt = targetPos + LookAheadOffset;

            if (_cam != null)
            {
                float portraitFactor = GetPortraitFactor();
                _cam.fieldOfView = Mathf.Lerp(BaseFov, PortraitBaseFov, portraitFactor);
            }
            ApplyCameraTransform(false);
        }

        public void AddTrauma(float amount, float fovKick = 0f)
        {
            _trauma = Mathf.Clamp01(_trauma + amount);
            if (fovKick > 0f) _fovKick = Mathf.Max(_fovKick, fovKick);
        }

        public void TriggerShake(float intensity, float duration)
        {
            float mapped = Mathf.Clamp01(intensity * 0.85f);
            AddTrauma(mapped, intensity >= 0.7f ? 4.5f : 0f);
        }

        public void TickMenuCarrier(float dt, Vector3 pivot)
        {
            _menuTime += dt;
            _trauma = 0f;
            _fovKick = 0f;
            _chaseRollDeg = Mathf.Sin(_menuTime * 0.55f) * 0.8f;

            // Hero low-three-quarter angle on carrier catapult, placing jet nicely above bottom dock
            float swayX = Mathf.Sin(_menuTime * 0.35f) * 1.4f;
            float swayY = Mathf.Sin(_menuTime * 0.5f) * 0.35f;
            Vector3 desiredCam = pivot + new Vector3(-5.2f + swayX, 4.8f + swayY, -9.8f);
            Vector3 desiredLook = pivot + new Vector3(0.4f, -0.55f, 3.8f);

            _smoothedAnchor = Vector3.Lerp(_smoothedAnchor, pivot, Mathf.Clamp01(dt * 4f));
            _activeOffset = Vector3.Lerp(_activeOffset, desiredCam - _smoothedAnchor, Mathf.Clamp01(dt * 4f));
            _activeLookAt = Vector3.Lerp(_activeLookAt, desiredLook, Mathf.Clamp01(dt * 4f));

            UpdateFov(dt, 48f, 56f, false, 0f);
            ApplyCameraTransform(false);
        }

        public void TickHangarOrbit(float dt, Vector3 pivot)
        {
            _trauma = 0f;
            _fovKick = 0f;
            _chaseRollDeg = 0f;

            if (Mathf.Abs(_hangarYawVel) > 0.2f)
            {
                _hangarYaw += _hangarYawVel * dt;
                _hangarYawVel = Mathf.Lerp(_hangarYawVel, 0f, Mathf.Clamp01(dt * 5f));
            }
            else
            {
                _hangarYaw += dt * 16f;
            }

            float rad = _hangarYaw * Mathf.Deg2Rad;
            float radius = 8.4f;
            Vector3 desiredCam = pivot + new Vector3(Mathf.Sin(rad) * radius, 3.6f, -Mathf.Cos(rad) * radius);
            // Look slightly below jet pivot so the 3D jet sits cleanly in the open top half above the Hangar UI card
            Vector3 desiredLook = pivot + new Vector3(0f, -1.35f, 0.3f);

            _smoothedAnchor = Vector3.Lerp(_smoothedAnchor, pivot, Mathf.Clamp01(dt * 8f));
            _activeOffset = Vector3.Lerp(_activeOffset, desiredCam - _smoothedAnchor, Mathf.Clamp01(dt * 8f));
            _activeLookAt = Vector3.Lerp(_activeLookAt, desiredLook, Mathf.Clamp01(dt * 8f));

            UpdateFov(dt, 46f, 54f, false, 0f);
            ApplyCameraTransform(false);
        }

        public void TickTakeoff(float dt, float progress01, Vector3 jetPos)
        {
            float t = Mathf.SmoothStep(0f, 1f, Mathf.Clamp01(progress01));
            _smoothedAnchor = jetPos;

            Vector3 startOffset = new(-4.2f, 5.2f, -10.5f);
            Vector3 startLook = jetPos + new Vector3(0.2f, -0.3f, 6f);
            Vector3 endLook = jetPos + LookAheadOffset;

            _activeOffset = Vector3.Lerp(startOffset, FollowOffset, t);
            _activeLookAt = Vector3.Lerp(startLook, endLook, t);
            _chaseRollDeg = Mathf.Lerp(1.5f, 0f, t);

            TickTrauma(Time.unscaledDeltaTime);
            if (_cam != null)
            {
                float portraitFactor = GetPortraitFactor();
                float startFov = Mathf.Lerp(54f, 62f, portraitFactor);
                float endFov = Mathf.Lerp(BaseFov, PortraitBaseFov, portraitFactor);
                _cam.fieldOfView = Mathf.Lerp(startFov, endFov, t) + _fovKick;
            }

            ApplyCameraTransform(true);
        }

        public void Tick(float dt, Vector3 targetPos, bool speedBoostActive, float playerBankDeg = 0f, float threatZoomOut = 0f)
        {
            // Elastic SmoothDamp tracking: responsive lateral/vertical follow, tight forward Z anchor
            float smoothTime = dt > 0f ? 0.11f : 0.01f;
            float nextX = Mathf.SmoothDamp(_smoothedAnchor.x, targetPos.x, ref _anchorVel.x, smoothTime, Mathf.Infinity, Mathf.Max(0.0001f, dt));
            float nextY = Mathf.SmoothDamp(_smoothedAnchor.y, targetPos.y, ref _anchorVel.y, 0.09f, Mathf.Infinity, Mathf.Max(0.0001f, dt));
            float nextZ = Mathf.Lerp(_smoothedAnchor.z, targetPos.z, Mathf.Clamp01(dt * 16f));
            _smoothedAnchor = new Vector3(nextX, nextY, nextZ);

            _threatPullSmooth = Mathf.Lerp(_threatPullSmooth, Mathf.Clamp01(threatZoomOut), Mathf.Clamp01(dt * 3.5f));
            Vector3 dynamicOffset = FollowOffset + new Vector3(0f, _threatPullSmooth * 4.2f, -_threatPullSmooth * 3.2f);
            _activeOffset = Vector3.Lerp(_activeOffset, dynamicOffset, Mathf.Clamp01(dt * 7f));
            _activeLookAt = _smoothedAnchor + LookAheadOffset;

            _chaseRollDeg = Mathf.Lerp(_chaseRollDeg, Mathf.Clamp(-playerBankDeg * 0.15f, -6.5f, 6.5f), Mathf.Clamp01(dt * 6f));

            float realDt = Time.unscaledDeltaTime;
            TickTrauma(realDt);
            UpdateFov(realDt, BaseFov, PortraitBaseFov, speedBoostActive, _threatPullSmooth * 3.2f);
            ApplyCameraTransform(true);
        }

        private float GetPortraitFactor()
        {
            if (_cam == null) return 0f;
            return _cam.aspect < 1f ? Mathf.Clamp01((1f - _cam.aspect) / 0.44f) : 0f;
        }

        private void TickTrauma(float realDt)
        {
            if (_trauma > 0f)
            {
                _trauma = Mathf.Max(0f, _trauma - TraumaDecay * realDt);
                _shakeTime += realDt * 34f;
            }
            if (_fovKick > 0f)
            {
                _fovKick = Mathf.Max(0f, _fovKick - 14f * realDt);
            }
        }

        private void UpdateFov(float dt, float baseLandFov, float basePortFov, bool speedBoostActive, float extraFov)
        {
            if (_cam == null) return;
            float portraitFactor = GetPortraitFactor();
            float activeBase = Mathf.Lerp(baseLandFov, basePortFov, portraitFactor);
            float activeBoost = Mathf.Lerp(BoostFov, PortraitBoostFov, portraitFactor);
            float targetFov = (speedBoostActive ? activeBoost : activeBase) + extraFov + _fovKick;
            _cam.fieldOfView = Mathf.Lerp(_cam.fieldOfView, targetFov, Mathf.Clamp01(dt * 7f));
        }

        private void ApplyCameraTransform(bool allowShake)
        {
            Vector3 shake = Vector3.zero;
            float rollDeg = _chaseRollDeg;

            if (allowShake && _trauma > 0f && ShakeStrength > 0.001f)
            {
                float s = _trauma * _trauma * ShakeStrength;
                shake = new Vector3(
                    MaxShakeOffset.x * s * Mathf.Sin(_shakeTime * 1.7f),
                    MaxShakeOffset.y * s * Mathf.Sin(_shakeTime * 2.3f),
                    MaxShakeOffset.z * s * Mathf.Sin(_shakeTime * 1.3f)
                );
                rollDeg += MaxShakeRollDeg * s * Mathf.Sin(_shakeTime * 1.1f);
            }

            transform.position = _smoothedAnchor + _activeOffset + shake;
            transform.LookAt(_activeLookAt);
            if (Mathf.Abs(rollDeg) > 0.001f)
                transform.Rotate(0f, 0f, rollDeg, Space.Self);
        }
    }
}
