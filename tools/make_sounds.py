"""Makes every sound and piece of music in the game. No samples, so no licences.
Run from the android folder:  python tools/make_sounds.py   (needs numpy, scipy and ffmpeg)
"""
import os, subprocess, sys
import numpy as np
from scipy.signal import butter, resample, sosfilt

R = 44100
OUT = 'app/src/main/assets/audio'
TAU = 2 * np.pi
rng = np.random.default_rng(7)

# ---------- helpers ----------
def band(x, lo=None, hi=None, order=2):
    """Filter that treats the sound as a loop, so its ends keep fitting together."""
    if lo and hi: s = butter(order, [lo, hi], 'band', fs=R, output='sos')
    elif lo: s = butter(order, lo, 'high', fs=R, output='sos')
    else: s = butter(order, hi, 'low', fs=R, output='sos')
    return sosfilt(s, np.concatenate([x, x], -1))[..., x.shape[-1]:]

def once(x, lo=None, hi=None, order=2):
    if lo and hi: s = butter(order, [lo, hi], 'band', fs=R, output='sos')
    elif lo: s = butter(order, lo, 'high', fs=R, output='sos')
    else: s = butter(order, hi, 'low', fs=R, output='sos')
    return sosfilt(s, x)

def t_(sec): return np.arange(int(sec * R)) / R
def noise(n): return rng.standard_normal(n)
def unit(x): return x / (np.abs(x).max() + 1e-9)
def edges(x, a=0.0008, r=0.02):
    n = x.shape[-1]; na, nr = max(1, int(a * R)), int(r * R)
    e = np.ones(n); e[:na] = np.linspace(0, 1, na); e[-nr:] *= np.linspace(1, 0, nr); return x * e
def sweep(f): return np.sin(TAU * np.cumsum(f) / R)

def tilt(x, low, high, f1=170, f2=2600):
    """Less of what a phone speaker cannot play, more of what makes a sound clear."""
    lo = band(x, None, f1, 1); hi = band(x, f2, None, 1); return lo * low + (x - lo - hi) + hi * high

def save(name, x, rms=None, peak=0.89):
    x = np.atleast_2d(x); music = name.startswith('music'); rate = 32000
    x = resample(x, x.shape[1] * rate // R, axis=1)  # Before the level is set, because sharp attacks grow a little here
    if rms:
        x = x * (rms / np.sqrt((x ** 2).mean()))
        x = np.tanh(x / peak * 0.9) * peak  # rounds off peaks instead of clipping
    else: x = unit(x) * peak
    pcm = (x.T * 32767).astype('<i2').tobytes()
    path = f'{OUT}/{name}.wav'
    # Music is ADPCM: a quarter of the size, and the game opens a minute of it in a moment
    enc = ['-c:a', 'adpcm_ima_wav', '-trellis', '5', '-bitexact'] if music else ['-c:a', 'pcm_s16le', '-ar', '32000', '-bitexact']
    subprocess.run(['ffmpeg', '-y', '-loglevel', 'error', '-f', 's16le', '-ar', str(rate), '-ac', str(x.shape[0]), '-i', '-', *enc, path], input=pcm, check=True)
    print(name, round(x.shape[1] / rate, 2), 's', os.path.getsize(path) // 1024, 'KB')

# ---------- plane ----------
def engine_prop():
    """Four cylinders firing 88 times a second, each a short burst ringing in the exhaust, plus propeller wash."""
    n = 4 * R; out = np.zeros(n); fire = 88; count = fire * 4
    t = t_(0.09)
    cyl = [1.0, 0.82, 0.93, 0.76]
    modes = [(92, 26, 1.0), (178, 34, .85), (318, 48, .7), (530, 70, .5), (870, 110, .32), (1420, 170, .16)]
    for i in range(count):
        a = cyl[i % 4] * (1 + 0.10 * rng.standard_normal()); p = int((i / fire + 0.0004 * rng.standard_normal()) * R)
        b = sum(g * np.exp(-t * d) * np.sin(TAU * f * (1 + .006 * rng.standard_normal()) * t) for f, d, g in modes)
        b += 0.35 * noise(len(t)) * np.exp(-t * 160)
        np.add.at(out, (p + np.arange(len(t))) % n, edges(b, .0006, .01) * a)
    T = np.arange(n) / R
    blade = (0.5 + 0.5 * np.cos(TAU * fire * T + 1)) ** 2
    wash = band(noise(n), 250, 1500) * (0.35 + blade) * 0.9
    out = out / out.std() + wash / wash.std() * 0.38
    out *= 1 + 0.05 * np.sin(TAU * 0.5 * T) + 0.04 * np.sin(TAU * 1.25 * T)
    out = np.tanh(out * 0.55)
    return tilt(band(band(out, 60), None, 5200), .42, 1.3, 200)

def engine_jet():
    n = 5 * R; T = np.arange(n) / R
    roar = band(noise(n), 45, 420); rush = band(noise(n), 420, 1900); hiss = band(noise(n), 1900, 6500)
    flutter = 1 + 0.16 * unit(band(noise(n), 1.5, 9))
    whine = sum(g * np.sin(TAU * f * T + 1.6 * np.sin(TAU * .4 * T)) for f, g in [(1460, .5), (2190, 1), (2920, .35), (4380, .22)])
    x = roar / roar.std() + 0.55 * rush / rush.std() + 0.13 * hiss / hiss.std()
    return np.tanh(x * flutter * .5) + 0.035 * whine

def gun():
    t = t_(0.2)
    crack = once(noise(len(t)), 1500) * np.exp(-t * 95)
    body = once(noise(len(t)), 280, 1500) * np.exp(-t * 34)
    thump = sweep(70 + 190 * np.exp(-t * 55)) * np.exp(-t * 24)
    return edges(np.tanh(1.5 * (crack * 1.25 + body * 2.1 + thump * .5)), .0004, .04)

def explosion(sec=1.7, size=1.0):
    t = t_(sec); n = len(t); w = noise(n)
    blast = once(w, 700) * np.exp(-t * 38)
    # Noise that gets darker as the fireball fades
    parts = [(None, 160, .8, 2.4), (160, 520, 1.35, 3.6), (520, 1800, 1.15, 6), (1800, 6000, .6, 11)]
    fire = sum(g * unit(once(noise(n), a, b)) * np.exp(-t * d / size) for a, b, g, d in parts)
    boom = np.tanh(2.4 * sweep(34 + 95 * np.exp(-t * 9)) * np.exp(-t * 4.2 / size))
    debris = np.zeros(n)
    for _ in range(int(26 * size)):
        p = int((0.12 + rng.random() ** 1.6 * (sec - .4)) * R); k = min(n - p, int(.03 * R)); q = np.arange(k) / R
        debris[p:p + k] += noise(k) * np.exp(-q * rng.uniform(120, 400)) * rng.uniform(.1, .6) * np.exp(-p / R * 1.5)
    x = blast * .9 + fire + boom * .42 + once(debris, 900, 5000) * .8
    return edges(np.tanh(once(x, 48) * 1.1), .0008, .25)

def near_miss():
    t = t_(0.62); n = len(t); c = 0.24
    s = 1 / (1 + np.exp((t - c) * 26))                      # 1 while approaching, 0 once it has gone past
    env = np.exp(-((t - c) / np.where(t < c, .085, .15)) ** 2)
    hi = once(noise(n), 1300, 4200); lo = once(noise(n), 350, 1300)
    tone = sweep(330 + 300 * s) + .6 * sweep(495 + 450 * s) + .3 * sweep(825 + 750 * s)
    return edges((hi / hi.std() * s * .55 + lo / lo.std() * (1.15 - .5 * s) + tone * .45) * env, .003, .06)

def warning():
    x = np.zeros(int(.34 * R))
    for at, f in [(0, 1175), (.15, 1568)]:
        t = t_(.11); e = np.minimum(1, t / .004) * np.minimum(1, (.11 - t) / .03)
        b = (np.sin(TAU * f * t) + .28 * np.sin(TAU * 2 * f * t) + .12 * np.sin(TAU * 3 * f * t)) * e
        x[int(at * R):int(at * R) + len(b)] += b
    return x

def shield_hit():
    t = t_(.75); n = len(t)
    ring = sum(g * np.sin(TAU * f * t + 2.2 * np.exp(-t * 14) * np.sin(TAU * f * 1.41 * t)) * np.exp(-t * d) for f, g, d in [(620, 1, 7), (935, .6, 9), (1490, .35, 12)])
    zap = once(noise(n), 1800, 6000) * np.exp(-t * 26) * (0.6 + .4 * np.sign(np.sin(TAU * 74 * t)))
    thump = sweep(60 + 130 * np.exp(-t * 30)) * np.exp(-t * 13)
    return edges(ring * .5 + zap * .45 + thump * 1.1, .001, .12)

# ---------- music ----------
def hz(m): return 440 * 2 ** ((m - 69) / 12)

class Song:
    def __init__(s, bpm, bars):
        s.beat = 60 / bpm; s.n = round(bars * 4 * s.beat * R); s.bars = bars
        s.bus = {k: np.zeros((2, s.n)) for k in ('pad', 'lead', 'low', 'drum')}; s.kicks = []
    def put(s, bus, at, x, amp, pan=0.0):
        p = (int(at * s.beat * R) + np.arange(len(x))) % s.n
        for c, g in enumerate((np.cos((pan + 1) * np.pi / 4), np.sin((pan + 1) * np.pi / 4))): np.add.at(s.bus[bus][c], p, x * amp * g)
    def mix(s, duck, wet, space=2.2, levels=None):
        lv = dict(pad=1, lead=1, low=1, drum=1); lv.update(levels or {})
        env = np.ones(s.n); k = 1 - duck * np.exp(-t_(.32) / .10)
        for at in s.kicks:
            p = (int(at * s.beat * R) + np.arange(len(k))) % s.n; env[p] = np.minimum(env[p], k)
        dry = s.bus['drum'] * lv['drum'] + env * (s.bus['pad'] * lv['pad'] + s.bus['low'] * lv['low'] + s.bus['lead'] * lv['lead'])
        send = band(s.bus['pad'] * lv['pad'] * .7 + s.bus['lead'] * lv['lead'] + s.bus['drum'] * lv['drum'] * .16, 220)
        t = t_(space); ir = np.random.default_rng(3).standard_normal((2, len(t))) * np.exp(-t * 6.9 / space) * np.minimum(1, t / .012)
        ir = once(ir, 250, 6500, 1); ir /= np.sqrt((ir ** 2).sum(-1, keepdims=True))
        rev = np.fft.irfft(np.fft.rfft(send) * np.fft.rfft(ir, s.n), s.n)   # circular: the tail wraps to the start
        return band(dry + rev * wet, 32)

def adsr(n, a, r, hold=None, decay=None):
    t = np.arange(n) / R; e = np.minimum(1, t / a) * np.clip((n / R - t) / r, 0, 1)
    return e * (np.exp(-t / decay) if decay else 1)

def saw(f, n, phase=0.0, top=9000):
    """Clean sawtooth: only harmonics below [top]."""
    ph = (np.arange(n) * f / R + phase) % 1; k = np.arange(1, max(2, int(min(top, R * .45) / f)) + 1)[:60]
    table = (np.sin(TAU * np.outer(np.arange(2049) / 2048, k)) / k * np.exp(-(k * f / top) ** 2)).sum(1)
    return np.interp(ph * 2048, np.arange(2049), table)

def supersaw(m, sec, top, a, r, voices=5, spread=.11, **k):
    n = int(sec * R); f = hz(m)
    x = sum(saw(f * 2 ** (d * spread / 12), n, rng.random(), top) for d in np.linspace(-1, 1, voices)) / voices ** .5
    return x * adsr(n, a, r, **k)

def pluck(m, sec, bright=1.0):
    n = int(sec * R); return .75 * saw(hz(m), n, 0, 1300) * adsr(n, .002, .05, decay=.30) + .5 * bright * saw(hz(m), n, 0, 7000) * adsr(n, .001, .05, decay=.055)

def piano(m, sec, vel=1.0):
    n = int(sec * R); t = np.arange(n) / R; f = hz(m); x = np.zeros(n)
    for k in range(1, 11):
        fk = f * k * (1 + .00035 * k * k) ** .5
        if fk > 9000: break
        for det in (-.35, .3): x += np.sin(TAU * (fk + det * .4) * t + k) / k ** (1.75 - .35 * vel) * np.exp(-t * (.55 + .38 * k) * (f / 262) ** .45)
    hammer = once(noise(n), 900, 3500) * np.exp(-t * 130) * .10
    return (x * .55 + hammer) * adsr(n, .002, .12)

def string(m, sec, damp=.996):
    """Plucked string: a burst of noise going round a slowly darkening loop."""
    n = int(sec * R); N = int(R / hz(m)); b = once(noise(N), None, 5000); out = np.empty(n)
    for i in range(0, n, N):
        k = min(N, n - i); out[i:i + k] = b[:k]; b = damp * .5 * (b + np.roll(b, 1))
    return unit(out) * adsr(n, .001, .1)

def bell(m, sec):
    n = int(sec * R); t = np.arange(n) / R; f = hz(m)
    return sum(g * np.sin(TAU * f * r * t) * np.exp(-t * d) for r, g, d in [(1, 1, 2.2), (2.76, .22, 5), (4.07, .10, 8)]) * adsr(n, .003, .1)

def lead(m, sec, top=4200, vib=.14):
    n = int(sec * R); t = np.arange(n) / R; f = hz(m) * 2 ** (vib / 12 * np.sin(TAU * 5.4 * t) * np.clip((t - .18) / .25, 0, 1)); x = np.zeros(n)
    for d in (-.07, 0, .07):
        ph = np.cumsum(f * 2 ** (d / 12)) / R
        for k in range(1, 26):
            if k * hz(m) > 9000: break
            x += np.sin(TAU * k * (ph + d)) / k * np.exp(-(k * hz(m) / top) ** 2)
    return x / 2 * adsr(n, .014, .07)

def choir(m, sec):
    n = int(sec * R); x = sum(saw(hz(m) * 2 ** (d / 12), n, rng.random(), 6000) for d in (-.13, -.05, .06, .12))
    return (once(x, 420, 800) * 1.2 + once(x, 950, 1300) * .8 + once(x, 2400, 3000) * .22) * adsr(n, .16, .3)

def guitar(m, sec, mute=False):
    """Two overdriven strings a fifth apart through a speaker."""
    n = int(sec * R); e = adsr(n, .002, .03, decay=.085 if mute else 1.6)
    x = sum(saw(hz(k), n, rng.random(), 5000) for k in (m, m + 7, m + 12)) * e
    return once(once(np.tanh(once(x, 110) * 3.4), 95), None, 3900, 4) * np.minimum(1, e * 3)

def kick(hard=1.0):
    t = t_(.3); return np.tanh(1.7 * sweep(47 + 150 * np.exp(-t * 34)) * np.exp(-t * 11)) + hard * .28 * once(noise(len(t)), 1800, 6000) * np.exp(-t * 220)
def snare():
    t = t_(.26); return .55 * (np.sin(TAU * 188 * t) + .6 * np.sin(TAU * 281 * t)) * np.exp(-t * 26) + .62 * once(noise(len(t)), 1300, 9000) * np.exp(-t * 17)
def clap():
    t = t_(.24); w = once(noise(len(t)), 900, 5200); return w * sum(np.where(t >= d, np.exp(-(t - d) * k), 0) for d, k in ((0, 160), (.011, 160), (.023, 22)))
def hat(sec=.05): t = t_(sec * 5); return once(noise(len(t)), 6800, None, 4) * np.exp(-t / sec)
def shaker(): t = t_(.12); return once(noise(len(t)), 4500, 11000) * np.minimum(1, t / .02) * np.exp(-t * 34)
def tom(f): t = t_(.42); return np.tanh(1.5 * sweep(f * (1 + .7 * np.exp(-t * 22))) * np.exp(-t * 9)) + .12 * once(noise(len(t)), 600, 3000) * np.exp(-t * 40)
def crash(): t = t_(2.0); return once(noise(len(t)), 3200, 13000) * np.exp(-t * 2.4) * np.minimum(1, t / .003)
def riser(sec): t = t_(sec); return sum(once(noise(len(t)), a, b) * np.interp(t / sec, [0, c, 1], [0, .2, 1]) for a, b, c in ((400, 1200, .3), (1200, 4000, .6), (4000, 10000, .8)))

def menu():
    s = Song(84, 16); B = s.beat
    #        Cmaj9          Am7            Fmaj7          G6      | second half climbs a little
    ch = [(48,(64,67,71,74)),(45,(60,64,67,72)),(41,(60,64,65,69)),(43,(59,62,64,67)),
          (48,(64,67,71,74)),(40,(59,62,67,71)),(41,(60,64,65,69)),(43,(60,62,67,71)),
          (45,(60,64,67,71)),(41,(60,64,65,69)),(48,(60,64,67,74)),(43,(59,62,67,71)),
          (45,(60,64,67,72)),(41,(60,65,69,72)),(38,(60,62,65,69)),(43,(59,62,65,67))]
    tune = [(0,79,1.5),(1.5,76,.5),(2,74,2),(4,72,1.5),(5.5,74,.5),(6,76,2),(8,77,1.5),(9.5,76,.5),(10,72,2),(12,74,3),
            (16,79,1.5),(17.5,83,.5),(18,81,1),(19,79,1),(20,76,2),(22,79,2),(24,81,1.5),(25.5,79,.5),(26,76,2),(28,74,3),
            (32,76,1),(33,79,1),(34,84,2),(36,81,1.5),(37.5,79,.5),(38,76,2),(40,79,1),(41,76,1),(42,74,2),(44,71,1),(45,74,2.5),
            (48,76,1),(49,79,1),(50,84,2),(52,86,1.5),(53.5,84,.5),(54,81,2),(56,77,1.5),(57.5,76,.5),(58,74,2),(60,74,1.5),(61.5,71,.5),(62,74,1.5)]
    for at, m, d in tune: s.put('lead', at + .012 * rng.random(), piano(m, d * B + 1.2, .8), .30, .1)
    for b, (root, c) in enumerate(ch):
        at = b * 4
        n = int(3.9 * B * R); t = np.arange(n) / R
        s.put('low', at, (np.sin(TAU * hz(root) * t) + .35 * np.sin(TAU * 2 * hz(root) * t) + .12 * np.sin(TAU * 3 * hz(root) * t)) * adsr(n, .03, .5, decay=2.6), .22)
        for i, m in enumerate(c): s.put('pad', at, supersaw(m, 4 * B + .5, 1500, .5, .6), .045, (i - 1.5) * .5)
        for k in range(8):
            if k == 0 and b % 2: continue
            m = (root + 12, c[0], c[1], c[2], c[3], c[2], c[1], c[0])[k]
            s.put('lead', at + k * .5 + .008 * rng.random(), string(m, 1.6), .085 + .02 * (k % 4 == 0), -.45 if k % 2 else .35)
        if b >= 4:
            for k in range(8): s.put('drum', at + k * .5, shaker(), .035 + .025 * (k % 2), .3)
            for k in (0, 2.5): s.put('drum', at + k, kick(.1), .17)
        if b % 4 == 3:
            for k, m in enumerate((79, 83, 86, 91)): s.put('lead', at + 2 + k * .25, bell(m, 2), .035, -.6 + .4 * k)
    return tilt(s.mix(.12, .55, 2.8, dict(pad=1.5, low=.9)), .85, 1.9), s

A, F, C, G, E, D = 45, 41, 48, 43, 40, 38
CH = {A: (57, 60, 64), F: (57, 60, 65), C: (55, 60, 64), G: (55, 59, 62), E: (56, 59, 64), D: (57, 62, 65)}
PROG = [A, F, C, G, A, F, C, G, A, F, C, G, D, F, G, E, F, G, A, C, F, G, A, A, A, F, C, G, D, F, G, E]

def flight(danger=False):
    global rng; rng = np.random.default_rng(11)
    s = Song(128, 32); B = s.beat
    hook = [(0,76,.75),(.75,76,.25),(1,74,.5),(1.5,72,.5),(2,74,1),(3,69,1),(4,72,.75),(4.75,72,.25),(5,74,.5),(5.5,76,.5),(6,77,1),(7,76,1),
            (8,79,1.5),(9.5,76,.5),(10,74,1),(11,72,1),(12,74,2.5),(14.5,71,.5),(15,74,1)]
    end = [(0,77,1),(1,76,.5),(1.5,74,.5),(2,72,1),(3,69,1),(4,69,.75),(4.75,72,.25),(5,74,.5),(5.5,76,.5),(6,77,1),(7,81,1),(8,79,1.5),(9.5,77,.5),(10,76,1),(11,74,1),(12,76,3),(15,80,1)]
    high = [(0,81,1.5),(1.5,79,.5),(2,77,2),(4,79,1.5),(5.5,77,.5),(6,74,2),(8,76,1),(9,81,1.5),(10.5,79,.5),(11,76,1),(12,79,3),(15,76,1),
            (16,81,1.5),(17.5,84,.5),(18,81,2),(20,83,1.5),(21.5,81,.5),(22,79,2),(24,81,4),(28.5,76,.5),(29,79,.5),(29.5,81,.5),(30,84,1),(31,83,1)]
    tune = [(32 + a, m, d) for a, m, d in hook] + [(48 + a, m, d) for a, m, d in end] + [(64 + a, m, d) for a, m, d in high] + [(96 + a, m, d) for a, m, d in hook] + [(112 + a, m, d) for a, m, d in end]
    for a, m, d in tune:
        y = lead(m, d * B * .96)
        s.put('lead', a, y, .125, .05); s.put('lead', a + .75, y, .035, -.6); s.put('lead', a + 1.5, y, .018, .6)
        if a >= 96: s.put('lead', a, lead(m - 12, d * B * .96, 2500), .07, -.1)
    for b, root in enumerate(PROG):
        at = b * 4; c = CH[root]; full = b >= 8
        for i, m in enumerate(c + (c[0] + 12,)): s.put('pad', at, supersaw(m, 4 * B + .12, 3200 if 16 <= b < 24 else 2300, .05, .12), .05, (i - 1.5) * .55)
        for k in range(8):
            if k % 2 == 0 and full: continue                      # off-beats leave room for the kick
            m = root - 12 + (12 if k in (3, 7) else 0)
            s.put('low', at + k * .5, saw(hz(m), int(.46 * B * R), 0, 900) * adsr(int(.46 * B * R), .004, .03), .20)
        s.put('low', at, np.sin(TAU * hz(root - 12) * t_(4 * B)) * adsr(int(4 * B * R), .01, .05), .14)
        pat = (0, 1, 2, 3, 1, 2, 3, 2, 0, 1, 2, 3, 2, 3, 1, 2); tones = c + (c[0] + 12,)
        for k in range(16):
            s.put('lead', at + k * .25, pluck(tones[pat[k]] + 12, .5, .5 + .5 * (b / 32)), .070 if k % 4 == 0 else .05, .6 * (-1) ** k)
        for k in range(4):
            if b >= 4: s.put('drum', at + k, kick(), .40); s.kicks.append(at + k)
            s.put('drum', at + k + .5, hat(.045), .085, .2)
            if full:
                for q in (.25, .75): s.put('drum', at + k + q, hat(.014), .045, -.3)
        if full:
            for k in (1, 3): s.put('drum', at + k, clap(), .17); s.put('drum', at + k, snare(), .12)
        if b % 8 == 0 and b: s.put('drum', at, crash(), .10, .3)
        if b % 8 == 7:
            for k in range(4): s.put('drum', at + 3 + k * .25, snare(), .07 + .03 * k)
            s.put('drum', at, riser(4 * B), .035)
    if danger:
        for b, root in enumerate(PROG):
            at = b * 4
            for k in range(16):
                m = root + (12 if k % 8 in (3, 6) else 0)
                s.put('low', at + k * .25, saw(hz(m), int(.2 * B * R), 0, 2600) * adsr(int(.2 * B * R), .002, .02), .15 if k % 4 else .10, .25 * (-1) ** k)
                s.put('drum', at + k * .25, hat(.02), .07, .25)
            for k in range(8):                                    # nervous strings, a semitone apart
                m = CH[root][2] + 12 + (1 if k % 4 == 3 else 0); s.put('lead', at + k * .5, supersaw(m, .2 * B, 5200, .004, .05, 3), .075, -.4 if k % 2 else .4)
            for k in (0, 2): s.put('lead', at + k, lead(CH[root][0] + 24, .22 * B, 5000, 0), .05, .5); s.put('lead', at + k + .25, lead(CH[root][0] + 24, .22 * B, 5000, 0), .05, -.5)
            for k in range(4):
                if b < 4: s.put('drum', at + k, kick(), .40); s.kicks.append(at + k)
                s.put('drum', at + k + .75, kick(.5), .17)
            if b < 8:
                for k in (1, 3): s.put('drum', at + k, snare(), .19)
            s.put('drum', at + 3.75, snare(), .11)
            for k, f in ((2.5, 150), (2.75, 125), (3.25, 100)): s.put('drum', at + k, tom(f), .12, .3)
        return tilt(s.mix(.42, .20, 1.3, dict(pad=.9, lead=1.3, low=.9)), .55, 1.9), s
    return tilt(s.mix(.42, .30, 1.8, dict(pad=1.25, lead=1.25, low=.9)), .55, 1.9), s

def boss():
    global rng; rng = np.random.default_rng(23)
    s = Song(144, 24); B = s.beat
    prog = [38, 38, 34, 33, 38, 38, 39, 33, 38, 41, 34, 36, 38, 41, 43, 33, 34, 36, 38, 38, 34, 36, 33, 33]
    third = {38: 3, 34: 4, 33: 4, 39: 4, 41: 4, 36: 4, 43: 3}
    riff = [(0,74,1.5),(1.5,77,.5),(2,76,1),(3,73,1),(4,74,2),(6,69,2),(8,70,1.5),(9.5,74,.5),(10,77,1),(11,74,1),(12,76,3),(15,72,1),
            (16,74,1.5),(17.5,77,.5),(18,81,2),(20,79,1.5),(21.5,77,.5),(22,74,2),(24,82,1.5),(25.5,81,.5),(26,79,1),(27,77,1),(28,76,3),(31,73,1)]
    for a, m, d in riff:
        for base, g in ((32, .11), (64, .13)):
            if base + a >= 96: continue
            s.put('lead', base + a, lead(m, d * B * .96, 5000), g); s.put('lead', base + a, lead(m - 12, d * B * .96, 3000), g * .7, -.2)
    for b, root in enumerate(prog):
        at = b * 4; th = third[root]
        for i, m in enumerate((root + 12, root + 19, root + 24, root + 24 + th)): s.put('pad', at, choir(m, 4 * B + .2), .17, (i - 1.5) * .5)
        for k in range(4):
            for q, mute, d in ((0, k > 0, .46), (.5, True, .22), (.75, True, .22)):
                if k == 0 and q: continue
                open_ = k == 0; dd = 1.0 if open_ else d
                for pan in (-.8, .8): s.put('low', at + k + q + .004 * (pan > 0), guitar(root + 12 if root < 40 else root, dd * B, not open_), .105, pan)
                s.put('low', at + k + q, saw(hz(root), int(dd * B * R), 0, 700) * adsr(int(dd * B * R), .004, .03), .20)
        for k in (0, .75, 1.5, 2, 2.75, 3.5): s.put('drum', at + k, kick(), .40); s.kicks.append(at + k)
        for k in (1, 3): s.put('drum', at + k, snare(), .36)
        for k in range(8): s.put('drum', at + k * .5, hat(.03 if k % 2 else .06), .085, .25)
        for i, m in enumerate((root + 24, root + 31, root + 36)): s.put('lead', at, supersaw(m, .5 * B, 4200, .01, .08), .07, (i - 1) * .5)
        if b % 4 == 3:
            for k, f in enumerate((190, 190, 150, 150, 115, 115, 85, 85)): s.put('drum', at + 2 + k * .25, tom(f), .24, .6 - k * .17)
        if b % 4 == 0: s.put('drum', at, crash(), .12, -.3)
    return tilt(s.mix(.28, .26, 1.9, dict(drum=1.15)), .8, 1.9), s

def loop_file(name, made, rms):
    x, _ = made
    # A little of the start is repeated at the end: the player blends the two, whatever the decoder adds
    save(name, np.concatenate([x, x[:, :R // 2]], 1), rms)

JOBS = {
    'engine_prop': lambda: save('engine_prop', engine_prop(), .22), 'engine_jet': lambda: save('engine_jet', engine_jet(), .22),
    'gun': lambda: save('gun', gun(), peak=.8), 'explosion': lambda: save('explosion', explosion()),
    'explosion_small': lambda: save('explosion_small', explosion(.8, .55), peak=.8),
    'near_miss': lambda: save('near_miss', near_miss(), peak=.8), 'warning': lambda: save('warning', warning(), peak=.4),
    'shield_hit': lambda: save('shield_hit', shield_hit(), peak=.8),
    'music_menu': lambda: loop_file('music_menu', menu(), .13), 'music_flight': lambda: loop_file('music_flight', flight(), .14),
    'music_danger': lambda: loop_file('music_danger', flight(True), .155), 'music_boss': lambda: loop_file('music_boss', boss(), .16),
}
if __name__ == '__main__':
    os.makedirs(OUT, exist_ok=True)
    for k in sys.argv[1:] or JOBS: JOBS[k]()
