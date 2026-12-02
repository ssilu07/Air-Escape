using AirEscape.Data;
using UnityEngine;

namespace AirEscape.Engine
{
    /// <summary>
    /// Synthesizes retro arcade SFX at runtime using PCM AudioClips (zero external assets required).
    /// </summary>
    public class SoundManager3D : MonoBehaviour
    {
        public static SoundManager3D Instance { get; private set; }

        private AudioSource _sfxSource;
        private AudioClip _explosion;
        private AudioClip _star;
        private AudioClip _powerUp;
        private AudioClip _shieldHit;
        private AudioClip _gameOver;
        private AudioClip _bullet;
        private AudioClip _click;
        private AudioClip _win;

        private const int SampleRate = 22050;

        private void Awake()
        {
            if (Instance != null && Instance != this) { Destroy(gameObject); return; }
            Instance = this;
            _sfxSource = gameObject.AddComponent<AudioSource>();
            _sfxSource.playOnAwake = false;
            _sfxSource.spatialBlend = 0f;

            _explosion = CreateClip("Explosion", 0.30f, 220f, 55f, true, 0.55f);
            _star = CreateClip("Star", 0.12f, 880f, 1760f, false, 0.40f);
            _powerUp = CreateClip("PowerUp", 0.22f, 660f, 1320f, false, 0.45f);
            _shieldHit = CreateClip("ShieldHit", 0.18f, 1200f, 600f, false, 0.50f);
            _gameOver = CreateClip("GameOver", 0.55f, 440f, 130f, true, 0.50f);
            _bullet = CreateClip("Bullet", 0.05f, 1400f, 800f, false, 0.18f);
            _click = CreateClip("Click", 0.03f, 900f, 600f, false, 0.25f);
            _win = CreateClip("Win", 0.45f, 523f, 1046f, false, 0.50f);
        }

        public void PlayExplosion() => Play(_explosion, 0.9f, 1.1f);
        public void PlayStar() => Play(_star, 0.92f, 1.08f);
        public void PlayPowerUp() => Play(_powerUp, 0.96f, 1.04f);
        public void PlayShieldHit() => Play(_shieldHit, 0.95f, 1.05f);
        public void PlayGameOver() => Play(_gameOver, 1f, 1f);
        public void PlayBullet() => Play(_bullet, 0.92f, 1.1f);
        public void PlayClick() => Play(_click, 0.95f, 1.05f);
        public void PlayWin() => Play(_win, 1f, 1f);

        private void Play(AudioClip clip, float minPitch, float maxPitch)
        {
            if (!GameData.SoundEnabled || clip == null || _sfxSource == null) return;
            _sfxSource.pitch = Random.Range(minPitch, maxPitch);
            _sfxSource.PlayOneShot(clip);
        }

        private static AudioClip CreateClip(string name, float duration, float fStart, float fEnd, bool square, float amp)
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

                float sample = square ? (Mathf.Sin(phase) >= 0f ? 1f : -1f) : Mathf.Sin(phase);
                float env = 1f - t * 0.7f;
                if (i < fadeSamples) env *= (float)i / fadeSamples;
                if (i > count - fadeSamples) env *= (float)(count - i) / fadeSamples;
                data[i] = sample * amp * env;
            }

            var clip = AudioClip.Create(name, count, 1, SampleRate, false);
            clip.SetData(data, 0);
            return clip;
        }
    }
}
