"""Makes every sound and the music of the game (assets/sound/*.ogg). Nothing is recorded or taken from elsewhere: wool, wood, steel, bells and a small band (toy piano, accordion, bass) are worked out here.

python tools/sound.py [name ...]     (needs numpy, scipy and ffmpeg)
"""
import subprocess, sys
from pathlib import Path
import numpy as np
from scipy.signal import butter, sosfilt, fftconvolve
R = 44100; OUT = Path(__file__).resolve().parent.parent / "assets/sound"; rng = np.random.default_rng(3)

def t(s): return np.arange(int(R * s)) / R
def noise(s): return rng.standard_normal(int(R * s))
def band(x, lo, hi, order=2):
    lo = max(lo, 20); hi = min(hi, R / 2 - 200); return sosfilt(butter(order, [lo, hi], "band", fs=R, output="sos"), x)
def low(x, f, order=2): return sosfilt(butter(order, f, "low", fs=R, output="sos"), x)
def high(x, f, order=2): return sosfilt(butter(order, f, "high", fs=R, output="sos"), x)
def decay(s, k, attack=.001): x = t(s); return np.exp(-k * x) * np.minimum(1, x / attack)
def mix(*parts):
    """(when, sound, how loud) laid over one another."""
    n = max(int(R * a) + len(x) for a, x, _ in parts); out = np.zeros(n)
    for a, x, g in parts: i = int(R * a); out[i:i + len(x)] += x * g
    return out
def room(x, s=.5, wet=.25, tone=3500):
    ir = low(noise(s) * np.exp(-6.5 / s * t(s)), tone); ir /= np.sqrt((ir ** 2).sum()); return mix((0, x, 1), (.012, fftconvolve(x, ir), wet))
def grains(s, count, lo, hi, k, shape=lambda u: 1):
    """Many tiny clicks: thick at first, then thinning out."""
    out = np.zeros(int(R * s))
    for _ in range(count):
        u = rng.random() ** 1.8; at = int(u * s * R * .9); f = rng.uniform(lo, hi); d = rng.uniform(.01, .05); g = np.sin(2 * np.pi * f * t(d) + rng.random() * 6) * decay(d, k / d, .0004) * rng.uniform(.3, 1) * shape(u); end = min(len(out), at + len(g)); out[at:end] += g[:end - at]
    return out
def boom(f0, f1, s, k): x = t(s); f = f1 + (f0 - f1) * np.exp(-x * 14); return np.sin(2 * np.pi * np.cumsum(f) / R) * decay(s, k, .003)
def pluck(f, s, bright=.5, damp=.996):
    """A string, plucked (Karplus and Strong)."""
    n = int(R / f); buf = low(rng.uniform(-1, 1, n), 800 + bright * 7000); out = np.empty(int(R * s)); prev = 0.0
    whole = len(out) // n + 1; line = buf.copy(); parts = []
    for _ in range(whole): parts.append(line); line = damp * .5 * (line + np.roll(line, 1))
    return np.concatenate(parts)[:len(out)] * np.minimum(1, t(s)[:len(out)] / .001)
def bar(f, s, k=7): x = t(s); return (np.sin(2 * np.pi * f * x) * np.exp(-k * x) + .35 * np.sin(2 * np.pi * f * 3.93 * x) * np.exp(-k * 3 * x) + .1 * np.sin(2 * np.pi * f * 9.2 * x) * np.exp(-k * 7 * x)) * np.minimum(1, x / .0015)
def hz(n): return 440 * 2 ** ((n - 69) / 12)

def save(name, x, peak=.85, loop=False, quality=4):
    x = np.asarray(x, float); x = x / max(1e-9, np.abs(x).max()) * peak
    if not loop: n = min(len(x), 900); x[-n:] *= np.linspace(1, 0, n)
    raw = (np.clip(np.tanh(x * 1.05), -1, 1) * 32000).astype("<i2").tobytes(); path = OUT / f"{name}.ogg"
    subprocess.run(["ffmpeg", "-loglevel", "error", "-y", "-f", "s16le", "-ar", str(R), "-ac", "1", "-i", "-", "-c:a", "libvorbis", "-q:a", str(quality), "-map_metadata", "-1", str(path)], input=raw, check=True)
    print(f"{name:10} {len(x) / R:5.2f} s {path.stat().st_size // 1024:4} KB")

def wood(f, s=.12): return mix((0, bar(f, s, 26), .9), (0, band(noise(.02), 600, 3200) * decay(.02, 200, .0004), .7))
def reed(f, s, soft=.5):
    """A note of an accordion: two reeds a little apart, swelling and falling."""
    x = t(s); env = np.minimum(1, x / .05) * np.minimum(1, (s - x) / .09).clip(0, 1); out = np.zeros(len(x))
    for d in (-.0024, .0031):
        for k in range(1, 9): out += np.sin(2 * np.pi * f * (1 + d) * k * x + k * d * 900) * (.62 if k % 2 else .4) / k ** (1.15 + soft)
    return out * env * (1 + .06 * np.sin(2 * np.pi * 5.1 * x))
def vibe(f, s=1.2, hard=.5):
    """A bar of a vibraphone: a clear tone and its fourth harmonic, wavering slowly."""
    x = t(s); return (np.sin(2 * np.pi * f * x) * np.exp(-2.6 * x) + hard * .5 * np.sin(2 * np.pi * f * 4 * x) * np.exp(-9 * x) + hard * .22 * np.sin(2 * np.pi * f * 9.9 * x) * np.exp(-26 * x)) * (1 + .22 * np.sin(2 * np.pi * 5.4 * x)) * np.minimum(1, x / .002) * np.minimum(1, (s - x) / .03)
def upright(f, s=.5):
    """A double bass, plucked: soft at first, then the string's growl."""
    x = t(s); y = sum(a * np.sin(2 * np.pi * f * k * x + k) * np.exp(-(2.2 + k * 1.6) * x) for k, a in ((1, 1), (2, .55), (3, .32), (4, .16), (5, .1))); return (y * np.minimum(1, x / .006) + low(noise(s), 500) * np.exp(-60 * x) * .5) * np.minimum(1, (s - x) / .04)
def swish(s=.22, up=1.0): x = t(s); return band(noise(s), 2200, 7800) * np.sin(np.pi * np.minimum(1, x / s) ** up) ** 1.5
def tick(): return high(noise(.05), 6500) * decay(.05, 80)
def toy(f, s=.9, hard=.6):
    """A toy piano: small steel rods struck by plastic hammers, never quite in tune."""
    x = t(s); return (np.sin(2 * np.pi * f * x) * np.exp(-4.2 * x) + .5 * hard * np.sin(2 * np.pi * f * 2.005 * x + 1) * np.exp(-6 * x) + .32 * hard * np.sin(2 * np.pi * f * 5.43 * x) * np.exp(-13 * x) + .16 * hard * np.sin(2 * np.pi * f * 9.1 * x) * np.exp(-28 * x) + band(noise(s), 1800, 5200) * np.exp(-160 * x) * .22) * np.minimum(1, x / .0012) * np.minimum(1, (s - x) / .03)
def steel(f, s, k=8): x = t(s); return sum(a * np.sin(2 * np.pi * f * m * x + m) * np.exp(-k * q * x) for m, a, q in ((1, 1, 1), (1.51, .7, 1.4), (2.31, .6, 1.8), (3.17, .4, 2.6), (4.83, .3, 3.5))) * np.minimum(1, x / .0008)
def cloth(s, tone=700, k=26): return low(noise(s), tone) * decay(s, k, .004)
def ratchet(n, s, up=0.0): return mix(*[(i * s / n, wood(520 * (1 + up * i / n), .035), .5 + .5 * i / n) for i in range(n)])

S = {}
S["thump"] = lambda: (mix((0, boom(130, 70, .12, 30), 1), (0, cloth(.12, 900), .9)), .7)
S["note"] = lambda: (mix((0, toy(hz(81), .6), 1), (0, cloth(.05, 1400, 60), .2)), .65)
S["tick"] = lambda: (wood(760, .05), .5)
S["down"] = lambda: (mix((0, ratchet(9, .34, -.4), .8), (0, band(noise(.4), 300, 1500) * np.sin(np.pi * t(.4) / .4), .35)), .55)
S["clamp"] = lambda: (mix((0, steel(410, .28, 13), .8), (0, band(noise(.03), 1200, 6000) * decay(.03, 130, .0004), .9), (.012, boom(170, 90, .1, 32), .8), (.05, steel(620, .16, 22), .3)), .8)
S["creak"] = lambda: (band(np.sign(np.sin(2 * np.pi * np.cumsum(46 + 34 * np.sin(2 * np.pi * 3.1 * t(.26)) + 60 * t(.26)) / R)) * 1.0, 500, 2600) * np.sin(np.pi * t(.26) / .26) ** .6, .5)
S["slip"] = lambda: (mix((0, np.sin(2 * np.pi * np.cumsum(520 - 330 * (t(.2) / .2) ** .7) / R) * np.sin(np.pi * t(.2) / .2) ** .8, .7), (0, cloth(.14, 1600, 24), .7)), .6)
S["total"] = lambda: (room(mix(*[(i * .045, toy(hz(n), 1.0), .5) for i, n in enumerate((69, 74, 77, 81))], (0, boom(150, 84, .14, 24), .8), (0, tick(), .3)), .5, .2), .8)
S["jackpot"] = lambda: (room(mix((0, boom(120, 40, .8, 5), 1.4), (0, swish(.5, .4), .6), *[(.05 + i * .06, toy(hz(n), 1.6, .9), .45) for i, n in enumerate((62, 69, 74, 77, 81, 86, 89, 93))], *[(.55 + i * .09, toy(hz(93 + (i % 2) * 3), .5), .25) for i in range(8)], (.05, reed(hz(62), .9), .12), (.05, reed(hz(69), .9), .10)), .8, .28), .97)
S["empty"] = lambda: (mix((0, reed(hz(58), .16), .5), (.17, reed(hz(53), .3), .55), (0, wood(300, .06), .3)), .55)
S["bang"] = lambda: (mix((0, steel(230, .5, 9), .7), (0, np.sin(2 * np.pi * np.cumsum(90 + 260 * (t(.32) / .32) ** .6 * (1 + .15 * np.sin(2 * np.pi * 24 * t(.32)))) / R) * decay(.32, 8, .003), .9), (0, boom(160, 60, .2, 16), 1)), .85)
S["clear"] = lambda: (room(mix(*[(a, toy(hz(n), 1.2, .8), .5) for a, n in ((0, 74), (.12, 77), (.24, 81), (.36, 86), (.36, 81), (.36, 77))], *[(.36, reed(hz(n), .8), .12) for n in (62, 69, 74)], (.36, boom(130, 62, .25, 14), 1), *[(.36 + i * .05, tick(), .3) for i in range(6)]), .7, .25), .9)
S["ticket"] = lambda: (mix((0, ratchet(6, .2, .6), .6), (.05, band(noise(.2), 2400, 8000) * np.sin(np.pi * t(.2) / .2) ** 2, .5)), .5)
S["visit"] = lambda: (mix((0, reed(hz(45), .13), .7), (.15, reed(hz(48), .13), .7), (.3, reed(hz(44), .3), .7), (0, cloth(.1, 600), .5)), .55)
S["lost"] = lambda: (room(mix(*[(i * .26, reed(hz(n), .3 if i < 3 else .9), .5) for i, n in enumerate((62, 61, 60, 57))], (.78, boom(110, 44, .8, 5), 1), (.78, toy(hz(57), 1.2), .4)), .7, .25), .85)
S["over"] = lambda: (room(mix(*[(a, toy(hz(n), 1.8), .5) for a, n in ((0, 81), (.2, 77), (.4, 74), (.6, 69), (.6, 65), (.6, 62))], (.6, upright(hz(38), 1.4), .9)), .8, .25), .8)
S["button"] = lambda: (mix((0, wood(480, .06), .8), (0, cloth(.05, 1200, 60), .6)), .5)

def trio(calm):
    """A toy piano, an accordion and a plucked bass, with sticks and brushes. The arcade: a sly march in D minor that swings. Closing: a slow waltz in F. The end runs into the beginning."""
    global rng; rng = np.random.default_rng(6 if calm else 9); bpm = 88 if calm else 126; beat = 60 / bpm; per = 3 if calm else 4; bars = 16 if calm else 32; total = int(R * beat * per * bars); out = np.zeros(total + R * 4)
    def at(b, x, g): i = max(0, int((b + rng.normal(0, .006)) * beat * R)); out[i:i + len(x)] += x[:len(out) - i] * g
    def off(b): w = np.floor(b); f = b - w; return w + (.62 if abs(f - .5) < .01 else f)
    if calm:
        for b, (root, notes) in enumerate([(41, (65, 69, 72)), (38, (65, 69, 74)), (43, (65, 70, 74)), (36, (64, 70, 72)), (41, (65, 69, 72)), (45, (64, 69, 72)), (46, (65, 70, 74)), (36, (64, 67, 70)), (46, (62, 65, 70)), (47, (62, 65, 68)), (45, (65, 69, 72)), (38, (66, 69, 72)), (43, (65, 70, 74)), (36, (64, 70, 72)), (41, (65, 69, 72)), (36, (64, 67, 70))]):
            at(b * 3, upright(hz(root), 1.5), .75); [at(b * 3 + k, reed(hz(n), beat * .55, .9), .035) for k in (1, 2) for n in notes]; at(b * 3 + 1, swish(.14), .05); at(b * 3 + 2, swish(.14), .04)
        for b, n, d in ((0, 81, 2), (2, 77, 1), (3, 79, 1), (4, 77, 2), (6, 74, 2), (8, 77, 1), (9, 76, 3), (12, 77, 2), (14, 81, 1), (15, 84, 1), (16, 81, 2), (18, 82, 2), (20, 79, 1), (21, 76, 3), (24, 82, 2), (26, 86, 1), (27, 83, 2), (29, 80, 1), (30, 81, 2), (32, 77, 1), (33, 78, 1), (34, 81, 2), (36, 82, 1), (37, 79, 1), (38, 74, 1), (39, 76, 1), (40, 79, 1), (41, 76, 1), (42, 77, 4)): at(b, toy(hz(n), min(2.2, d * beat + .7), .4), .30)
    else:
        A = ["Dm", "Dm", "Gm", "A", "Dm", "Bb", "E", "Dm"]; B = ["Gm", "C", "F", "Bb", "E", "A", "Dm", "A"]; low_ = {"Dm": (38, 33), "Gm": (43, 38), "A": (45, 40), "Bb": (46, 41), "E": (40, 46), "C": (36, 43), "F": (41, 36)}; high_ = {"Dm": (62, 65, 69), "Gm": (62, 67, 70), "A": (61, 64, 67), "Bb": (62, 65, 70), "E": (62, 64, 70), "C": (64, 67, 70), "F": (60, 65, 69)}
        for b, c in enumerate(A + A + B + A):
            r, f = low_[c]; at(b * 4, upright(hz(r), .42), .9); at(b * 4 + 2, upright(hz(f), .40), .8); (at(off(b * 4 + 3.5), upright(hz(r - 1), .2), .5) if b % 2 else None)
            for k in (1, 3): [at(b * 4 + k, reed(hz(n), .13, .7), .055) for n in high_[c]]; at(b * 4 + k, swish(.10), .12); at(b * 4 + k, wood(430, .06), .12)
            at(b * 4, cloth(.12, 500, 30), .30); at(b * 4 + 2, cloth(.12, 500, 30), .22)
            for k in (.5, 1.5, 2.5, 3.5): at(off(b * 4 + k), tick(), .035)
            if b % 8 == 7: [at(b * 4 + 3 + k / 3, wood(520 + 90 * k, .05), .22) for k in range(3)]
        a = [(0, 74), (1, 77), (1.5, 76), (2, 74), (3, 69), (4, 70), (4.5, 69), (5, 68), (5.5, 69), (6, 74), (8, 79), (9, 82), (9.5, 81), (10, 79), (11, 74), (12, 76), (12.5, 77), (13, 76), (13.5, 73), (14, 69), (16, 74), (17, 77), (17.5, 76), (18, 74), (19, 81), (20, 82), (20.5, 81), (21, 79), (21.5, 77), (22, 74), (24, 76), (24.5, 79), (25, 82), (26, 81), (26.5, 79), (27, 73), (28, 74), (29, 69), (30, 62)]
        b_ = [(0, 82), (1, 79), (1.5, 82), (2, 86), (4, 84), (5, 79), (5.5, 82), (6, 79), (8, 81), (9, 77), (9.5, 81), (10, 84), (12, 82), (13, 77), (13.5, 79), (14, 77), (16, 79), (16.5, 82), (17, 86), (18, 82), (19, 79), (20, 81), (20.5, 79), (21, 76), (22, 73), (23, 76), (24, 77), (25, 74), (25.5, 76), (26, 77), (27, 79), (28, 81), (28.5, 80), (29, 81), (29.5, 80), (30, 81), (31, 73)]
        for start, tune, who in ((0, a, 0), (32, a, 1), (64, b_, 0), (96, a, 2)):
            for j, (b, n) in enumerate(tune):
                d = min(2, (tune[j + 1][0] if j + 1 < len(tune) else 32) - b)
                if who != 1: at(off(start + b), toy(hz(n), min(1.3, d * beat + .45), .7), .30)
                if who >= 1: at(off(start + b), reed(hz(n - 12), max(.1, d * beat * .8), .55), .11)
    ir = low(noise(.7) * np.exp(-7 * t(.7)), 3400); ir /= np.sqrt((ir ** 2).sum()); out = out + fftconvolve(out, ir)[:len(out)] * (.18 if calm else .10); loop = out[:total].copy(); tail = out[total:]; m = min(len(tail), len(loop)); loop[:m] += tail[:m]; return loop
S["closing"] = lambda: (trio(True), .6, True, 3)
S["arcade"] = lambda: (trio(False), .6, True, 3)

if __name__ == "__main__":
    OUT.mkdir(parents=True, exist_ok=True)
    for name in sys.argv[1:] or S: x, peak, *more = S[name](); save(name, x, peak, *more)
