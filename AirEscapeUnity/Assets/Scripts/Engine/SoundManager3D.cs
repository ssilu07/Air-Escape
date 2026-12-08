using AirEscape.Data;
using UnityEngine;

namespace AirEscape.Engine
{
    /// <summary>
    /// Procedural 3D arcade audio engine:
    /// - Continuous jet turbine + wind bed with dynamic pitch/volume tied to speed & bank
    /// - Doppler missile whoosh, barrel roll sonic sweep, lock-on warning beep, ascending combo chimes
    /// - Clean 5ms anti-click envelopes on every synthesized PCM clip.
    /// </summary>
    public class SoundManager3D : MonoBehaviour
    {
        public static SoundManager3D Instance { get; private set; }

        private AudioSource _sfxSource;
        private AudioSource _engineSource;
        private AudioSource _ambientSource;

        private AudioClip _explosion;
        private AudioClip _star;
        private AudioClip _powerUp;
        private AudioClip _shieldHit;
        private AudioClip _gameOver;
        private AudioClip _bullet;
        private AudioClip _click;
        private AudioClip _win;
        private AudioClip _barrelRoll;
        private AudioClip _whoosh;
        private AudioClip _lockBeep;
        private AudioClip _comboChime;
        private AudioClip _engineLoop;
        private AudioClip _windLoop;

        private const int SampleRate = 22050;
        private float _lastLockBeepTime;

        private void Awake()
        {
            if (Instance != null && Instance != this) { Destroy(gameObject); return; }
            Instance = this;

            _sfxSource = gameObject.AddComponent<AudioSource>();
            _sfxSource.playOnAwake = false;
            _sfxSource.spatialBlend = 0f;

            _engineSource = gameObject.AddComponent<AudioSource>();
            _engineSource.playOnAwake = false;
            _engineSource.loop = true;
            _engineSource.spatialBlend = 0f;
            _engineSource.volume = 0f;

            _ambientSource = gameObject.AddComponent<AudioSource>();
            _ambientSource.playOnAwake = false;
            _ambientSource.loop = true;
            _ambientSource.spatialBlend = 0f;
            _ambientSource.volume = 0f;

            _explosion = CreateNoiseBurst("Explosion", 0.34f, 180f, 45f, 0.55f);
            _star = CreateToneClip("Star", 0.11f, 880f, 1480f, false, 0.38f);
            _powerUp = CreateTriadClip("PowerUp", 0.28f, new[] { 523.25f, 659.25f, 783.99f }, 0.40f);
            _shieldHit = CreateToneClip("ShieldHit", 0.20f, 1200f, 480f, false, 0.48f);
            _gameOver = CreateToneClip("GameOver", 0.60f, 420f, 110f, true, 0.48f);
            _bullet = CreateToneClip("Bullet", 0.055f, 1450f, 720f, false, 0.16f);
            _click = CreateNoiseBurst("Click", 0.025f, 1200f, 900f, 0.22f);
            _win = CreateTriadClip("Win", 0.45f, new[] { 523.25f, 659.25f, 1046.5f }, 0.48f);
            _barrelRoll = CreateNoiseBurst("BarrelRoll", 0.28f, 340f, 1100f, 0.38f);
            _whoosh = CreateNoiseBurst("Whoosh", 0.18f, 950f, 280f, 0.34f);
            _lockBeep = CreateToneClip("LockBeep", 0.07f, 1760f, 1760f, false, 0.22f);
            _comboChime = CreateTriadClip("ComboChime", 0.24f, new[] { 587.33f, 739.99f, 880f }, 0.42f);

            _engineLoop = CreateEngineLoop("EngineLoop", 2.0f);
            _windLoop = CreateWindLoop("WindLoop", 4.0f);

            _engineSource.clip = _engineLoop;
            _ambientSource.clip = _windLoop;
            _engineSource.Play();
            _ambientSource.Play();
        }

        public void UpdateFlightAudio(bool isFlying, float speedNorm, float bankNorm, bool isBoosting)
        {
            if (_engineSource == null || _ambientSource == null) return;
            if (!GameData.SoundEnabled)
            {
                _engineSource.volume = 0f;
                _ambientSource.volume = 0f;
                return;
            }

            float targetEngVol = isFlying ? Mathf.Lerp(0.08f, 0.18f, speedNorm) + (isBoosting ? 0.06f : 0f) : 0.03f;
            float targetPitch = isFlying ? Mathf.Lerp(0.88f, 1.32f, speedNorm) + bankNorm * 0.10f + (isBoosting ? 0.22f : 0f) : 0.72f;
            float targetWindVol = isFlying ? 0.05f + bankNorm * 0.05f : 0.025f;

            float dt = Time.unscaledDeltaTime * 6f;
            _engineSource.volume = Mathf.Lerp(_engineSource.volume, targetEngVol, dt);
            _engineSource.pitch = Mathf.Lerp(_engineSource.pitch, targetPitch, dt);
            _ambientSource.volume = Mathf.Lerp(_ambientSource.volume, targetWindVol, dt);
        }

        public void PlayExplosion() => Play(_explosion, 0.88f, 1.12f);
        public void PlayStar() => Play(_star, 0.92f, 1.08f);
        public void PlayPowerUp() => Play(_powerUp, 0.98f, 1.04f);
        public void PlayShieldHit() => Play(_shieldHit, 0.95f, 1.05f);
        public void PlayGameOver() => Play(_gameOver, 1f, 1f);
        public void PlayBullet() => Play(_bullet, 0.92f, 1.10f);
        public void PlayClick() => Play(_click, 0.96f, 1.04f);
        public void PlayWin() => Play(_win, 1f, 1f);
        public void PlayBarrelRoll() => Play(_barrelRoll, 0.95f, 1.08f);
        public void PlayWhoosh() => Play(_whoosh, 0.92f, 1.15f);

        public void PlayCombo(int streak)
        {
            float pitch = Mathf.Clamp(0.95f + (streak - 1) * 0.09f, 0.95f, 1.45f);
            Play(_comboChime, pitch, pitch);
        }

        public void PlayLockBeep()
        {
            if (Time.unscaledTime - _lastLockBeepTime < 0.35f) return;
            _lastLockBeepTime = Time.unscaledTime;
            Play(_lockBeep, 0.98f, 1.04f);
        }

        private void Play(AudioClip clip, float minPitch, float maxPitch)
        {
            if (!GameData.SoundEnabled || clip == null || _sfxSource == null) return;
            _sfxSource.pitch = Random.Range(minPitch, maxPitch);
            _sfxSource.PlayOneShot(clip);
        }

        private static AudioClip CreateToneClip(string name, float duration, float fStart, float fEnd, bool square, float amp)
        {
            int count = Mathf.Max(64, Mathf.RoundToInt(SampleRate * duration));
            float[] data = new float[count];
            float phase = 0f;
            int fadeSamples = Mathf.Min(count / 4, Mathf.RoundToInt(SampleRate * 0.005f));

            for (int i = 0; i < count; i++)
            {
                float t = (float)i / count;
                float freq = Mathf.Lerp(fStart, fEnd, t);
                phase += (2f * Mathf.PI * freq) / SampleRate;
                float sample = square ? (Mathf.Sin(phase) >= 0f ? 0.7f : -0.7f) : Mathf.Sin(phase);
                float env = 1f - t * 0.75f;
                if (i < fadeSamples) env *= (float)i / fadeSamples;
                if (i > count - fadeSamples) env *= (float)(count - i) / fadeSamples;
                data[i] = sample * amp * env;
            }

            var clip = AudioClip.Create(name, count, 1, SampleRate, false);
            clip.SetData(data, 0);
            return clip;
        }

        private static AudioClip CreateTriadClip(string name, float duration, float[] notes, float amp)
        {
            int count = Mathf.Max(128, Mathf.RoundToInt(SampleRate * duration));
            float[] data = new float[count];
            int seg = count / notes.Length;
            int fade = Mathf.RoundToInt(SampleRate * 0.005f);

            for (int n = 0; n < notes.Length; n++)
            {
                int start = n * seg;
                int end = (n == notes.Length - 1) ? count : Mathf.Min(count, start + seg + fade * 2);
                float phase = 0f;
                for (int i = start; i < end; i++)
                {
                    float u = (float)(i - start) / Mathf.Max(1, end - start);
                    phase += (2f * Mathf.PI * notes[n]) / SampleRate;
                    float env = 1f - u * 0.65f;
                    if (i - start < fade) env *= (float)(i - start) / fade;
                    if (end - i < fade) env *= (float)(end - i) / fade;
                    data[i] = Mathf.Clamp(data[i] + Mathf.Sin(phase) * amp * env, -1f, 1f);
                }
            }

            var clip = AudioClip.Create(name, count, 1, SampleRate, false);
            clip.SetData(data, 0);
            return clip;
        }

        private static AudioClip CreateNoiseBurst(string name, float duration, float fStart, float fEnd, float amp)
        {
            int count = Mathf.Max(64, Mathf.RoundToInt(SampleRate * duration));
            float[] data = new float[count];
            float phase = 0f;
            float lp = 0f;
            int fade = Mathf.Min(count / 4, Mathf.RoundToInt(SampleRate * 0.005f));

            for (int i = 0; i < count; i++)
            {
                float t = (float)i / count;
                float freq = Mathf.Lerp(fStart, fEnd, t);
                phase += (2f * Mathf.PI * freq) / SampleRate;
                float noise = Random.Range(-1f, 1f);
                lp = Mathf.Lerp(lp, noise, 0.22f);
                float s = Mathf.Sin(phase) * 0.55f + lp * 0.55f;
                float env = (1f - t) * (1f - t * 0.5f);
                if (i < fade) env *= (float)i / fade;
                if (i > count - fade) env *= (float)(count - i) / fade;
                data[i] = Mathf.Clamp(s * amp * env, -1f, 1f);
            }

            var clip = AudioClip.Create(name, count, 1, SampleRate, false);
            clip.SetData(data, 0);
            return clip;
        }

        private static AudioClip CreateEngineLoop(string name, float duration)
        {
            int count = Mathf.RoundToInt(SampleRate * duration);
            float[] data = new float[count];
            float p1 = 0f, p2 = 0f, lp = 0f;
            for (int i = 0; i < count; i++)
            {
                p1 += (2f * Mathf.PI * 82f) / SampleRate;
                p2 += (2f * Mathf.PI * 164f) / SampleRate;
                lp = Mathf.Lerp(lp, Random.Range(-1f, 1f), 0.08f);
                data[i] = Mathf.Sin(p1) * 0.35f + Mathf.Sin(p2) * 0.20f + lp * 0.35f;
            }
            var clip = AudioClip.Create(name, count, 1, SampleRate, false);
            clip.SetData(data, 0);
            return clip;
        }

        private static AudioClip CreateWindLoop(string name, float duration)
        {
            int count = Mathf.RoundToInt(SampleRate * duration);
            float[] data = new float[count];
            float brown = 0f;
            for (int i = 0; i < count; i++)
            {
                brown = Mathf.Clamp(brown * 0.96f + Random.Range(-0.12f, 0.12f), -0.6f, 0.6f);
                float swell = 0.7f + 0.3f * Mathf.Sin((i / (float)count) * Mathf.PI * 2f);
                data[i] = brown * swell;
            }
            var clip = AudioClip.Create(name, count, 1, SampleRate, false);
            clip.SetData(data, 0);
            return clip;
        }
    }
}
