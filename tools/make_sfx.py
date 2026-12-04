"""Synthesizes every sound and both music loops for Fare Game.
22050 Hz mono 16-bit WAV into assets/sfx and assets/music. Run from the project root:
    python tools/make_sfx.py
Replace any file with your own using the same name."""
import os
import numpy as np
from scipy.io import wavfile
from scipy.signal import butter, lfilter

SR = 22050
rng = np.random.default_rng(3)
os.makedirs("assets/sfx", exist_ok=True)
os.makedirs("assets/music", exist_ok=True)

def t(d): return np.arange(int(SR * d)) / SR
def env(n, a=0.005, r=0.2):
    e = np.ones(n); ai = max(1, int(a * SR)); ri = max(1, int(r * SR))
    e[:ai] = np.linspace(0, 1, ai); e[-ri:] *= np.linspace(1, 0, ri); return e
def lp(x, f): b, a = butter(2, f / (SR / 2), 'low'); return lfilter(b, a, x)
def hp(x, f): b, a = butter(2, f / (SR / 2), 'high'); return lfilter(b, a, x)
def bp(x, lo, hi): b, a = butter(2, [lo / (SR / 2), hi / (SR / 2)], 'band'); return lfilter(b, a, x)
def saw(f, tt): return 2 * ((f * tt) % 1) - 1
def sq(f, tt): return np.sign(np.sin(2 * np.pi * f * tt))
def save(name, x, vol=0.8):
    x = np.asarray(x, dtype=float); m = np.max(np.abs(x)) or 1
    wavfile.write(name, SR, (x / m * vol * 32767).astype(np.int16))
def loopify(x, fade=0.25):
    n = int(fade * SR); head = x[:n].copy(); body = x[n:].copy()
    body[-n:] = body[-n:] * np.linspace(1, 0, n) + head * np.linspace(0, 1, n); return body

# engine: low hum, loops seamlessly (whole cycles of every partial in 2 s)
tt = t(2.0)
eng = 0.5 * saw(60, tt) + 0.3 * np.sin(2 * np.pi * 120 * tt) + 0.2 * saw(90, tt) + 0.15 * np.sin(2 * np.pi * 240 * tt)
eng = lp(eng, 700) + 0.08 * lp(rng.standard_normal(len(tt)), 900)
save("assets/sfx/engine.wav", loopify(eng, 0.1), 0.6)

# rain: filtered noise bed with a few droplet ticks
tt = t(4.0)
r = lp(hp(rng.standard_normal(len(tt)), 400), 5000) * 0.6
for _ in range(220):
    i = rng.integers(0, len(tt) - 300); r[i:i + 300] += np.exp(-np.arange(300) / 40) * rng.uniform(0.3, 1) * np.sin(np.arange(300) * rng.uniform(0.6, 1.4))
save("assets/sfx/rain.wav", loopify(r), 0.5)

def chime(notes, d=0.12, decay=0.35, wave=np.sin):
    out = []
    for f in notes:
        tt = t(d + decay); x = (wave(2 * np.pi * f * tt) + 0.3 * wave(2 * np.pi * f * 2 * tt)) * np.exp(-tt / decay * 3)
        out.append(x)
    total = np.zeros(int(SR * (d * len(notes) + decay + 0.1)))
    for k, x in enumerate(out):
        s = int(k * d * SR); total[s:s + len(x)] += x
    return total

save("assets/sfx/pickup.wav", chime([659, 880, 1175]))
save("assets/sfx/fare.wav", chime([988, 1319], 0.09, 0.25))
tt = t(0.6)
cash = chime([523, 659, 784, 1047], 0.07, 0.3) ; ding = np.zeros(len(cash)); 
save("assets/sfx/dropoff.wav", cash + 0.3 * lp(rng.standard_normal(len(cash)), 3000) * np.exp(-np.arange(len(cash)) / SR * 30))
save("assets/sfx/late.wav", chime([440, 415, 392], 0.15, 0.3, wave=lambda x: np.sign(np.sin(x)) * 0.5))
save("assets/sfx/lost.wav", chime([392, 330, 262], 0.16, 0.4))
save("assets/sfx/shiftend.wav", chime([523, 659, 784, 659, 1047], 0.13, 0.6))
tt = t(0.06); save("assets/sfx/click.wav", np.sin(2 * np.pi * 1400 * tt) * np.exp(-tt * 70), 0.5)

# crash: metal thud + noise burst + low boom
tt = t(0.7)
crash = lp(rng.standard_normal(len(tt)), 2500) * np.exp(-tt * 9) + 0.8 * np.sin(2 * np.pi * (70 - 30 * tt) * tt) * np.exp(-tt * 6)
crash += 0.3 * np.sin(2 * np.pi * 410 * tt) * np.exp(-tt * 12) + 0.2 * np.sin(2 * np.pi * 633 * tt) * np.exp(-tt * 10)
save("assets/sfx/crash.wav", crash, 0.9)
tt = t(0.25); save("assets/sfx/scrape.wav", bp(rng.standard_normal(len(tt)), 1500, 5000) * env(len(tt), 0.01, 0.15), 0.5)

# honk: two-tone synth horn
tt = t(0.45)
honk = (sq(311, tt) + sq(370, tt)) * env(len(tt), 0.01, 0.08)
save("assets/sfx/honk.wav", lp(honk, 1800), 0.6)

# boost: rising whoosh
tt = t(0.8)
sweep = np.sin(2 * np.pi * np.cumsum(200 + 900 * tt / 0.8) / SR)
save("assets/sfx/boost.wav", (0.4 * sweep + bp(rng.standard_normal(len(tt)), 600, 4000)) * env(len(tt), 0.05, 0.4), 0.6)

# towed: power-down
tt = t(1.4)
f = 400 * np.exp(-tt * 2.2)
save("assets/sfx/towed.wav", saw(1, np.cumsum(f) / SR) * env(len(tt), 0.01, 0.5) + 0.3 * crash[:len(tt)] if len(crash) >= len(tt) else saw(1, np.cumsum(f) / SR), 0.7)


# ---------------- combat sounds ----------------
def ns(d): return rng.standard_normal(int(SR * d))
tt = t(0.11)
gun = lp(ns(0.11), 3500) * np.exp(-tt * 45) + 0.9 * np.sin(2 * np.pi * (150 - 600 * tt) * tt) * np.exp(-tt * 35)
save("assets/sfx/gun.wav", gun, 0.7)
tt = t(0.12)
save("assets/sfx/enemygun.wav", (sq(880 - 2500 * tt, tt) * 0.4 + bp(ns(0.12), 1500, 6000)) * np.exp(-tt * 30), 0.5)
tt = t(1.0)
roar = bp(ns(1.0), 300, 3000) * np.minimum(1, tt * 20) * np.exp(-tt * 2.2)
save("assets/sfx/rocket.wav", roar + 0.5 * lp(ns(1.0), 200) * np.exp(-tt * 6), 0.7)
tt = t(1.6)
boom = lp(ns(1.6), 900) * np.exp(-tt * 3.2) + 1.2 * np.sin(2 * np.pi * (55 * np.exp(-tt * 1.5) + 25) * tt) * np.exp(-tt * 2.8)
boom += 0.4 * bp(ns(1.6), 2000, 7000) * np.exp(-tt * 14)
save("assets/sfx/explode.wav", boom, 0.95)
kill = boom.copy()
for _ in range(40):
    i = rng.integers(int(0.2 * SR), len(kill) - 400); kill[i:i + 400] += np.exp(-np.arange(400) / 60) * rng.uniform(0.1, 0.4) * np.sin(np.arange(400) * rng.uniform(0.3, 1.5))
save("assets/sfx/kill.wav", kill, 0.95)
tt = t(0.18)
save("assets/sfx/hit.wav", (np.sin(2 * np.pi * 1800 * tt) * 0.5 + np.sin(2 * np.pi * 2650 * tt) * 0.4 + bp(ns(0.18), 2000, 8000) * 0.5) * np.exp(-tt * 28), 0.55)
tt = t(0.08)
save("assets/sfx/impact.wav", bp(ns(0.08), 800, 4000) * np.exp(-tt * 60), 0.4)
tt = t(0.9)
sweep_f = 300 + 2500 * np.exp(-((tt - 0.35) ** 2) / 0.02)
wh = np.zeros(len(tt)); y = ns(0.9)
for k in range(0, len(tt), 512):
    f = sweep_f[k]; seg = y[k:k + 512]
    wh[k:k + 512] = bp(np.concatenate([y[max(0, k - 512):k], seg]), max(100, f * 0.6), min(10000, f * 1.6))[-len(seg):]
wh *= np.exp(-((tt - 0.35) ** 2) / 0.05)
save("assets/sfx/whoosh.wav", wh, 0.7)
tt = t(0.5)
tt = t(len(wh[::2]) / SR)
save("assets/sfx/near.wav", wh[::2][:len(tt)] * 0.8 + 0.25 * np.sin(2 * np.pi * 1760 * tt) * np.exp(-tt * 10), 0.6)
tt = t(0.5)
alarm = np.concatenate([sq(1200, t(0.12)) * 0.5, np.zeros(int(0.06 * SR)), sq(1200, t(0.12)) * 0.5])
save("assets/sfx/alarm.wav", lp(alarm, 3000), 0.5)
tt = t(0.8)
save("assets/sfx/overheat.wav", hp(ns(0.8), 3000) * np.exp(-tt * 3) + 0.3 * sq(220, tt) * np.exp(-tt * 8), 0.5)
tt = t(1.2)
horn = (saw(110, tt) + saw(110.7, tt) + saw(165, tt) * 0.6) * env(len(tt), 0.08, 0.5)
save("assets/sfx/wave.wav", lp(horn, 1200), 0.7)
tt = t(0.25)
save("assets/sfx/mine.wav", np.sin(2 * np.pi * 1500 * tt) * (np.sin(2 * np.pi * 16 * tt) > 0) * np.exp(-tt * 6), 0.5)
lock = np.concatenate([np.sin(2 * np.pi * 1300 * t(0.06)), np.zeros(int(0.04 * SR)), np.sin(2 * np.pi * 1750 * t(0.08))])
save("assets/sfx/lock.wav", lock, 0.5)
tt = t(0.25)
save("assets/sfx/phit.wav", (np.sin(2 * np.pi * (200 - 300 * tt) * tt) + bp(ns(0.25), 500, 3000) * 0.6) * np.exp(-tt * 18), 0.7)

# ---------------- music: lo-fi electro ----------------
def note(m): return 440 * 2 ** ((m - 69) / 12)

def rhodes(f, d, vel=1.0):
    """FM electric piano: sine carrier, decaying modulator, a little tine."""
    tt = t(d)
    idx = 1.6 * np.exp(-tt * 4)
    x = np.sin(2 * np.pi * f * tt + idx * np.sin(2 * np.pi * f * tt))
    x += 0.15 * np.sin(2 * np.pi * f * 14 * tt) * np.exp(-tt * 30)
    return x * np.exp(-tt * 1.3) * vel * env(len(tt), 0.004, 0.08)

def kick(d=0.4):
    tt = t(d); return np.sin(2 * np.pi * (48 + 90 * np.exp(-tt * 25)) * tt) * np.exp(-tt * 7)
def snare(d=0.25):
    tt = t(d); return (bp(ns(d), 900, 5000) * 0.8 + np.sin(2 * np.pi * 185 * tt) * 0.4) * np.exp(-tt * 16)
def hat(d=0.06):
    tt = t(d); return hp(ns(d), 7000) * np.exp(-tt * 70)

def place(buf, x, at):
    i = int(at * SR)
    if i >= len(buf): return
    n = min(len(x), len(buf) - i); buf[i:i + n] += x[:n]

def lofi(x, wow=0.0025, cut=3800, crackle=0.012, crush=0):
    n = len(x); tt = np.arange(n) / SR
    # tape wow: resample against a slow wobble
    pos = np.arange(n) + wow * SR * np.sin(2 * np.pi * 0.45 * tt) / (2 * np.pi * 0.45)
    pos = np.clip(pos, 0, n - 1)
    x = np.interp(pos, np.arange(n), x)
    x = lp(x, cut) + hp(x, 60) * 0
    if crush: x = np.round(x * crush) / crush
    hiss = lp(rng.standard_normal(n), 6000) * 0.006
    pops = np.zeros(n)
    for _ in range(int(n / SR * 9)):
        i = rng.integers(0, n - 40); pops[i:i + 40] += rng.uniform(-1, 1) * np.exp(-np.arange(40) / 6)
    return x + hiss + pops * crackle

def track(bpm, bars, chords, drums, bass_fn, extra=None, swing=0.12):
    beat = 60 / bpm; bar = beat * 4
    total = np.zeros(int(bar * bars * SR) + SR)
    keys = np.zeros_like(total); drum = np.zeros_like(total); bass = np.zeros_like(total)
    for b in range(bars):
        c = chords[b % len(chords)]; b0 = b * bar
        # keys: chord on 1, softer stab on the "and" of 2 or 3
        for m in c: place(keys, rhodes(note(m), bar * 0.95, 0.5), b0 + 0.01 * rng.random())
        stab = b0 + beat * (1.5 if b % 2 == 0 else 2.5)
        for m in c[1:]: place(keys, rhodes(note(m + 12), beat * 1.2, 0.22), stab)
        drums(drum, b0, beat, swing)
        bass_fn(bass, b0, beat, c)
        if extra: extra(keys, b0, beat, c, b)
    mix = keys * 0.55 + drum * 0.9 + bass * 0.75
    n = int(bar * bars * SR)
    return mix[:n]

# ---- menu: slow lo-fi, boom-bap ----
def drums_boombap(buf, b0, beat, swing):
    place(buf, kick(), b0); place(buf, kick() * 0.7, b0 + beat * 2.5)
    place(buf, snare(), b0 + beat); place(buf, snare(), b0 + beat * 3)
    for k in range(8):
        off = (swing * beat if k % 2 else 0)
        place(buf, hat() * (0.35 if k % 2 else 0.5), b0 + k * beat / 2 + off)
def bass_slow(buf, b0, beat, c):
    tt = t(beat * 1.8)
    for at in (0, beat * 2.5):
        place(buf, np.sin(2 * np.pi * note(c[0] - 24) * tt) * np.exp(-tt * 1.2) * env(len(tt), 0.01, 0.1), b0 + at)
menu_ch = [[50, 57, 60, 64, 65], [55, 59, 62, 65, 69], [48, 55, 59, 62, 64], [53, 57, 60, 64, 67]]
menu = track(76, 16, menu_ch, drums_boombap, bass_slow)
save("assets/music/menu.wav", loopify(lofi(menu, 0.003, 3200, 0.015), 0.4), 0.7)

# ---- cruise: lo-fi with a plucked arp on top ----
def pluck(f, d):
    tt = t(d); return (sq(f, tt) * 0.3 + saw(f * 1.005, tt) * 0.3) * np.exp(-tt * 9)
def arp(buf, b0, beat, c, b):
    pat = [0, 2, 1, 3, 2, 4, 3, 1]
    for k in range(8):
        if b % 4 == 3 and k > 5: continue
        place(buf, lp(pluck(note(c[pat[k] % len(c)] + 12), beat * 0.45), 2500) * 0.35, b0 + k * beat / 2)
cruise_ch = [[45, 52, 55, 59, 62], [41, 48, 52, 55, 60], [43, 50, 53, 57, 60], [40, 47, 50, 55, 59]]
cruise = track(84, 16, cruise_ch, drums_boombap, bass_slow, arp, 0.1)
save("assets/music/cruise.wav", loopify(lofi(cruise, 0.0025, 3800, 0.012), 0.4), 0.7)

# ---- fight: electro lo-fi, driving, sidechained saw bass ----
def drums_electro(buf, b0, beat, swing):
    for k in range(4): place(buf, kick() * 1.1, b0 + k * beat)
    place(buf, snare() * 1.1, b0 + beat); place(buf, snare() * 1.1, b0 + beat * 3)
    place(buf, snare() * 0.4, b0 + beat * 3.75)
    for k in range(16):
        place(buf, hat(0.04) * (0.45 if k % 4 == 2 else 0.25), b0 + k * beat / 4 + (swing * beat / 2 if k % 2 else 0))
def bass_saw(buf, b0, beat, c):
    for k in range(16):
        m = c[0] - 24 + (12 if k % 8 in (3, 6) else 0) + (7 if k % 16 == 14 else 0)
        tt = t(beat / 4)
        x = lp(saw(note(m), tt) + saw(note(m) * 1.007, tt), 700 + 500 * (k % 4 == 0)) * env(len(tt), 0.003, 0.03)
        place(buf, x * 0.7, b0 + k * beat / 4)
def lead(buf, b0, beat, c, b):
    if b % 8 < 4: return
    mel = [c[3], c[4], c[2], c[3], c[4] + 2, c[4], c[3], c[1]]
    for k in range(8):
        if (k + b) % 3 == 2: continue
        f = note(mel[k] + 12); tt = t(beat * 0.4)
        x = (sq(f, tt) * 0.5 + sq(f * 1.5, tt) * 0.15) * np.exp(-tt * 6)
        place(buf, lp(x, 2200) * 0.22, b0 + k * beat / 2)
fight_ch = [[45, 52, 57, 60, 64], [41, 48, 53, 57, 60], [48, 55, 60, 64, 67], [43, 50, 55, 59, 62]]
bpm = 104
fight = track(bpm, 16, fight_ch, drums_electro, bass_saw, lead, 0.06)
# sidechain pump on everything but the drums is approximated by ducking the mix on each beat
beat = 60 / bpm; n = len(fight); tt = np.arange(n) / SR
duck = 1 - 0.35 * np.exp(-((tt % beat) / 0.09))
fight = fight * duck
save("assets/music/fight.wav", loopify(lofi(fight, 0.0015, 5200, 0.008, crush=64), 0.3), 0.75)
print("ok")
