"""8-bit sound effects synthesised from square/noise waves -> res/raw/*.wav (22.05 kHz mono 16-bit)."""
import math, random, struct, sys, wave, os
SR = 22050
OUT = sys.argv[1]


def sq(f, t, duty=0.5):
    return 1.0 if (t * f) % 1.0 < duty else -1.0


def env(i, n, a=0.005, r=0.6):
    t = i / SR
    att = min(1.0, t / a) if a > 0 else 1.0
    return att * max(0.0, 1 - (i / n)) ** (1 / max(r, 0.01))


def write(name, samples, vol=0.35):
    with wave.open(os.path.join(OUT, name + '.wav'), 'wb') as w:
        w.setnchannels(1); w.setsampwidth(2); w.setframerate(SR)
        w.writeframes(b''.join(struct.pack('<h', int(max(-1, min(1, s)) * vol * 32767)) for s in samples))


def tone(freqs, dur, duty=0.5, slide=None):
    out = []
    per = dur / len(freqs)
    for f in freqs:
        n = int(per * SR)
        for i in range(n):
            ff = f if slide is None else f * (1 + slide * i / n)
            out.append(sq(ff, i / SR, duty) * env(i, n, r=0.8))
    return out


rnd = random.Random(1)
# button tap: tiny high blip
write('sfx_tap', tone([1320], 0.035, 0.25), 0.25)
# page turn: soft noise tick
write('sfx_page', [rnd.uniform(-1, 1) * env(i, 900, r=0.3) for i in range(900)], 0.2)
# correct: two notes up
write('sfx_correct', tone([988, 1319], 0.16, 0.25))
# wrong: low buzz down
write('sfx_wrong', tone([196, 147], 0.22, 0.5, slide=-0.15), 0.3)
# brick: thunk (low square drop) + click of noise
n = int(0.09 * SR)
write('sfx_brick', [0.7 * sq(180 * (1 - 0.5 * i / n), i / SR) * env(i, n, r=0.5) + 0.5 * rnd.uniform(-1, 1) * env(i, 400, r=0.3) for i in range(n)], 0.32)
# laid: little fanfare arpeggio
write('sfx_laid', tone([523, 659, 784, 1047, 784, 1047], 0.48, 0.25), 0.3)
# repair: sparkle up
write('sfx_repair', tone([1568, 1760, 2093, 2637], 0.2, 0.125), 0.22)
# whoosh for scene changes: filtered noise sweep
n = int(0.28 * SR); prev = 0.0; out = []
for i in range(n):
    k = 0.05 + 0.5 * math.sin(math.pi * i / n)
    prev = prev + k * (rnd.uniform(-1, 1) - prev)
    out.append(prev * math.sin(math.pi * i / n))
write('sfx_whoosh', out, 0.5)
# hiss: hydraulic/pneumatic release - high-passed noise, quick attack, long tail
n = int(0.34 * SR); lp = 0.0; out = []
for i in range(n):
    x = rnd.uniform(-1, 1); lp = lp + 0.35 * (x - lp)
    out.append((x - lp) * min(1.0, i / 300) * (1 - i / n) ** 1.6)
write('sfx_hiss', out, 0.45)
# clunk: steel latch locking - two clicks over a low thump
n = int(0.12 * SR); out = []
for i in range(n):
    t = i / SR
    v = 0.8 * sq(110 * (1 - 0.4 * i / n), t) * env(i, n, r=0.4)
    if i < 260 or 900 < i < 1100: v += 0.6 * sq(2400, t, 0.3)
    out.append(v)
write('sfx_clunk', out, 0.3)
print('ok')
