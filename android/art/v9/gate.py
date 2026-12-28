"""The page-change gate, one per language (v10, golden hour): a temple gate in vermilion and black iron, a carved
walnut door with a band of azulejos, an oak church door on wrought-iron straps. Both leaves are drawn as one
picture with the seam in the middle, so the crest that locks them is cut exactly in two."""
import math

import numpy as np

from light import DUSK, SUN, bayer, c, gain, steps

W, H = 390, 434
CY = H                       # the seam, in the joined picture
FULL = H * 2 - 12            # the upper leaf hangs 12 px over the lower one
OUT = c('#3A2036')


class Art:
    def __init__(self):
        self.a = np.zeros((FULL, W, 3))
        self.yy, self.xx = np.mgrid[0:FULL, 0:W].astype(float)

    def r(self, x, y, w, h, col):
        x0, y0, x1, y1 = max(0, int(x)), max(0, int(y)), min(W, int(x + w)), min(FULL, int(y + h))
        if x1 > x0 and y1 > y0:
            self.a[y0:y1, x0:x1] = c(col) if isinstance(col, str) else col

    def dim(self, x, y, w, h, k):
        """A cast shadow: whatever is there gets darker and a little violet."""
        x0, y0, x1, y1 = max(0, int(x)), max(0, int(y)), min(W, int(x + w)), min(FULL, int(y + h))
        self.a[y0:y1, x0:x1] *= np.array([1 - k, 1 - k * 1.08, 1 - k * .72])

    def mask(self, m, col):
        self.a[m] = c(col) if isinstance(col, str) else col

    def dome(self, x, y, r, pal):
        """A round-headed stud: shadow, rim, body, light, glint. pal: dark, mid, light, glint."""
        X, Y = self.xx - x, self.yy - y
        sh = np.hypot(X - r * .45, Y - r * .55) <= r + .4
        self.a[sh] *= np.array([.62, .56, .72])
        d = np.hypot(X, Y)
        self.mask(d <= r + .3, OUT)
        self.mask(d <= r - .8, pal[0])
        self.mask((d <= r - .8) & (X * .8 + Y > -r * 1.0) & (np.hypot(X + r * .22, Y + r * .26) <= r * .78), pal[1])
        self.mask(np.hypot(X + r * .26, Y + r * .32) <= r * .46, pal[2])
        self.r(x - r * .45, y - r * .55, max(1, r // 3), max(1, r // 4), pal[3])


def planks(P, pal, w, seed, x0=0, x1=W):
    """Upright boards with running grain, knots and a dark joint. pal: joint, dark, mid, mid2, light."""
    rnd = np.random.RandomState(seed)
    x = x0
    while x < x1:
        ww = min(w + rnd.randint(-2, 3), x1 - x)
        base = c(pal[2]) + (c(pal[3]) - c(pal[2])) * rnd.rand()
        P.r(x, 0, ww, FULL, base)
        for _ in range(max(2, ww // 4)):                         # grain: long wavering lines
            gx = x + 2 + rnd.rand() * (ww - 5); ph = rnd.rand() * 6; f = 40 + rnd.rand() * 60; am = .8 + rnd.rand() * 1.6
            y = int(rnd.rand() * -60)
            while y < FULL:
                ln = rnd.randint(24, 110)
                tone = c(pal[1]) if rnd.rand() < .62 else c(pal[4])
                for yy in range(max(0, y), min(FULL, y + ln)):
                    X = int(gx + math.sin(yy / f + ph) * am)
                    if x + 1 < X < x + ww - 2:
                        P.a[yy, X] += (tone - P.a[yy, X]) * .55
                y += ln + rnd.randint(6, 40)
        for _ in range(3):                                       # knots, the grain parting around them
            if rnd.rand() < .5:
                kx, ky = x + ww / 2 + rnd.randint(-2, 3), rnd.randint(20, FULL - 20)
                d = np.hypot((P.xx - kx) * 1.7, P.yy - ky)
                P.mask((d < 8) & (d >= 6), c(pal[1])); P.mask(d < 4.4, c(pal[1])); P.mask(d < 2.6, c(pal[0]))
        P.r(x, 0, 1, FULL, pal[4]); P.r(x + ww - 3, 0, 1, FULL, pal[1]); P.r(x + ww - 2, 0, 2, FULL, pal[0])
        x += ww


def beam(P, y, h, pal, x0=0, x1=W, drop=9):
    """A rail across the boards, standing proud: lit top edge, dark belly, a shadow under it. pal: dark, mid, light, glint."""
    P.dim(x0, y + h, x1 - x0, drop, .34); P.dim(x0, y + h, x1 - x0, drop // 2, .2)
    P.r(x0, y - 1, x1 - x0, h + 2, OUT)
    P.r(x0, y, x1 - x0, h, pal[1]); P.r(x0, y, x1 - x0, 2, pal[2]); P.r(x0, y, x1 - x0, 1, pal[3])
    P.r(x0, y + h - 5, x1 - x0, 5, c(pal[1]) * .5 + c(pal[0]) * .5); P.r(x0, y + h - 2, x1 - x0, 2, pal[0])


def bricks(P, y0, y1, pal, bw, bh, seed):
    rnd = np.random.RandomState(seed)
    P.r(0, y0, W, y1 - y0, c(pal[3]) * .7 + c('#E9CFA2') * .3)
    y, row = y0, 0
    while y < y1:
        x = -(row % 2) * bw // 2
        while x < W:
            t = rnd.rand()
            base = c(pal[1]) if t < .62 else c(pal[1]) * .6 + c(pal[2]) * .4 if t < .85 else c(pal[1]) * .6 + c(pal[0]) * .4
            w = bw - 2; h = min(bh - 2, y1 - y)
            P.r(x, y, w, h, base); P.r(x, y, w, 1, pal[0]); P.r(x, y, 1, h, c(pal[0]) * .6 + base * .4)
            P.r(x, y + h - 2, w, 2, pal[2]); P.r(x + w - 1, y + 1, 1, h - 1, pal[2])
            for _ in range(3):
                P.r(x + 3 + rnd.randint(0, max(1, w - 8)), y + 3 + rnd.randint(0, max(1, h - 6)), rnd.randint(1, 4), 1, pal[2] if rnd.rand() < .6 else pal[0])
            x += bw
        y += bh; row += 1


def crest(P, lang):
    """The lock: a disc the seam cuts in half."""
    R = 47
    X, Y = P.xx - 195, P.yy - CY
    d = np.hypot(X, Y); an = np.arctan2(Y, X)
    P.a[np.hypot(X - 5, Y - 8) <= R + 1] *= np.array([.6, .54, .7])
    ring = {'ja': ['#7A4A1E', '#C98A2E', '#F2BE4E', '#FFF0B0'], 'es': ['#7A4A1E', '#D0903A', '#F6C65A', '#FFF2B8'], 'en': ['#5A5670', '#8E8CA8', '#C4C6D8', '#F4F4FF']}[lang]
    face = {'ja': ['#231620', '#3A2230'], 'es': ['#2A4E8C', '#3E6CB4'], 'en': ['#6E2436', '#93323E']}[lang]
    P.mask(d <= R + 1, OUT)
    lit = -(X * .6 + Y * .8) / R
    b = bayer(FULL, W)
    k = np.clip(np.floor((lit + 1) / 2 * 3.4 + b * .8), 0, 3).astype(int)
    col = np.array([c(q) for q in ring])[k]
    P.mask(d <= R, col[d <= R])
    P.mask((d <= R - 8), OUT)
    P.mask((d <= R - 9), face[0])
    P.mask((d <= R - 9) & (lit * 1.0 + b * .4 > .25), face[1])
    for i in range(16):                                              # beads on the rim
        q = i / 16 * math.tau + math.tau / 32
        x, y = round(195 + math.cos(q) * (R - 4)), round(CY + math.sin(q) * (R - 4))
        P.r(x - 1, y - 1, 3, 3, ring[0]); P.r(x - 1, y - 1, 2, 2, ring[3])
    if lang == 'ja':                                                 # five petals
        q = (an + math.pi / 2) % (math.tau / 5); q = np.minimum(q, math.tau / 5 - q)
        edge = 32 * np.cos(q * 1.55) ** .55 - np.where(q < .10, (0.10 - q) * 70, 0)
        P.mask(d <= edge, ring[1]); P.mask((d <= edge - 2), ring[2]); P.mask((d <= edge - 2) & (lit > .12), '#FFDC86')
        P.mask((d <= edge + 1) & (np.abs(q - math.tau / 10) < 1.6 / np.maximum(d, 6)), face[0])
        P.mask((q < .055) & (d > 8) & (d < 22), ring[1])
        P.mask(d <= 6.4, face[0]); P.mask(d <= 5, ring[3])
    elif lang == 'es':                                               # a sun
        q = an % (math.tau / 16); q = np.minimum(q, math.tau / 16 - q); i = np.round(an / (math.tau / 16)).astype(int) % 2
        ln = np.where(i == 0, 34, 28)
        P.mask((d <= ln) & (q * d < (ln - d) * .30) & (d > 14), ring[2])
        P.mask((d <= ln) & (q * d < (ln - d) * .30) & (d > 14) & (Y > 4), ring[1])
        P.mask(d <= 18, face[0]); P.mask(d <= 16, ring[1]); P.mask((d <= 16) & (lit > -.12), ring[2]); P.mask(np.hypot(X + 5, Y + 6) <= 6, ring[3])
    else:                                                            # a rose, two rows of petals and a barb between them
        def petal(R0, n, off, cols):
            q = (an + off) % (math.tau / n); q = np.minimum(q, math.tau / n - q)
            e = R0 * (1 - .22 * (q / (math.pi / n)) ** 2.4) - np.where(q < .09, (.09 - q) * 40, 0)
            P.mask(d <= e + 1.5, cols[0]); P.mask(d <= e - .5, cols[1]); P.mask((d <= e - .5) & (lit > .10), cols[2])
            P.mask((d <= e) & (np.abs(q - math.pi / n) < 1.1 / np.maximum(d, 5)), cols[0])
        for k in range(5):
            q = k / 5 * math.tau + math.pi / 2
            P.mask((np.abs(np.angle(np.exp(1j * (an - q)))) * d < (36 - d) * .4) & (d > 20) & (d < 36), '#7FA05A')
        petal(32, 5, math.pi / 2, ['#5A1A2C', '#D8505A', '#F28A84']); petal(18, 5, math.pi / 2 + math.pi / 5, ['#8A5A6E', '#EBD3D6', '#FFF6F0'])
        P.mask(d <= 6, '#A8702A'); P.mask(d <= 5, '#F6C65A'); P.mask(np.hypot(X + 1.5, Y + 2) <= 2, '#FFF2B8')


BLACK = ['#1E1624', '#352A3A', '#5E5068', '#A898B4']
GOLD = ['#8A5620', '#D2952F', '#F7CE62', '#FFF6CC']


def ja():
    P = Art()
    planks(P, ['#3E1A24', '#6E2C2E', '#94403A', '#A64A3E', '#C46A4E'], 28, 3)
    red = ['#8A2430', '#CE4438', '#EE7452', '#FFB07A']
    for y in (54, 236, 560, 742):
        beam(P, y, 40, red)
        for x in range(18, W, 59):
            P.dome(x, y + 20, 9, GOLD)
        for x0 in (0, W - 34):                                        # black iron shoes on the ends
            P.r(x0, y - 2, 34, 44, OUT); P.r(x0 + 1, y, 32, 40, BLACK[1]); P.r(x0 + 1, y, 32, 2, BLACK[2]); P.r(x0 + 1, y + 36, 32, 4, BLACK[0])
            P.r(x0 + 4, y + 5, 26, 1, GOLD[1]); P.r(x0 + 4, y + 33, 26, 1, GOLD[1]); P.r(x0 + 4, y + 5, 1, 29, GOLD[1]); P.r(x0 + 29, y + 5, 1, 29, GOLD[1])
            P.dome(x0 + 17, y + 20, 7, GOLD)
    for y in (166, 672):                                              # a latch bar through iron staples
        beam(P, y, 16, ['#5A3420', '#A06A3E', '#D29A5E', '#F6D29A'], 40, W - 40)
        for x in (92, 298):
            P.dim(x - 8, y + 24, 24, 5, .3); P.r(x - 10, y - 6, 22, 28, OUT); P.r(x - 9, y - 5, 20, 26, BLACK[1]); P.r(x - 9, y - 5, 20, 2, BLACK[2]); P.r(x - 9, y + 17, 20, 4, BLACK[0])
            P.dome(x + 1, y + 1, 3, GOLD); P.dome(x + 1, y + 15, 3, GOLD)
    bricks(P, CY - 48, CY + 48, ['#F5A274', '#D96A46', '#AE4A3E', '#7C3246'], 38, 16, 5)
    lip(P, red)
    crest(P, 'ja')
    return P


def lip(P, pal):
    """The band along the seam: wooden mouldings over and under it, the cut itself."""
    for y in (CY - 56, CY + 46):
        P.dim(0, y + 10, W, 6, .30)
        P.r(0, y - 1, W, 12, OUT); P.r(0, y, W, 10, pal[1]); P.r(0, y, W, 2, pal[2]); P.r(0, y, W, 1, pal[3]); P.r(0, y + 7, W, 3, pal[0])
    # the upper leaf ends at the seam, the lower one begins 12 px higher (behind it)
    P.r(0, CY - 2, W, 2, OUT); P.r(0, CY - 4, W, 2, c(pal[0]) * .8)
    P.r(0, CY, W, 1, '#FFE6B0')


def es():
    P = Art()
    wal = ['#4A2A24', '#7A472E', '#9C6038', '#AE7040', '#D29A5C']
    P.r(0, 0, W, FULL, wal[2])
    for yy in range(0, FULL, 3):                                      # fine horizontal grain on the frame
        rnd = np.random.RandomState(yy); x = rnd.randint(-40, 0)
        while x < W:
            ln = rnd.randint(20, 90); P.r(x, yy, ln, 1, c(wal[2]) * .7 + c(wal[1] if rnd.rand() < .6 else wal[4]) * .3); x += ln + rnd.randint(5, 40)
    cw, ch = 78, 82
    for j, y in enumerate([12, 94, 176, 258, 516, 598, 680, 762]):    # carved coffers
        for i in range(5):
            x = i * cw
            X0, Y0, w, h = x + 9, y + 9, cw - 18, ch - 18
            P.r(X0 - 1, Y0 - 1, w + 2, h + 2, OUT)
            for q, (hi, lo) in enumerate([(wal[0], wal[4]), (wal[0], wal[3]), (wal[1], wal[3]), (wal[1], wal[4])]):  # sunk edge
                P.r(X0 + q, Y0 + q, w - 2 * q, h - 2 * q, lo); P.r(X0 + q, Y0 + q, w - 2 * q - 1, h - 2 * q - 1, hi)
            P.r(X0 + 4, Y0 + 4, w - 8, h - 8, wal[1])
            cx, cy = X0 + w / 2, Y0 + h / 2                           # a raised diamond with four facets
            u, v = P.xx + .5 - cx, P.yy + .5 - cy
            hw, hh = w / 2 - 6, h / 2 - 6
            dia = np.abs(u) / hw + np.abs(v) / hh
            m = dia <= 1.06; P.mask(m, OUT)
            m = dia <= 1
            P.mask(m & (v < 0) & (u < 0), wal[4]); P.mask(m & (v < 0) & (u >= 0), wal[3]); P.mask(m & (v >= 0) & (u < 0), wal[2]); P.mask(m & (v >= 0) & (u >= 0), wal[1])
            P.mask(dia <= .36, wal[0]); P.mask(dia <= .28, wal[3]); P.mask((dia <= .28) & (u + v < 0), '#F2C27E')
    iron = ['#2A2230', '#4A4052', '#7E748C', '#D8D0E4']
    for y in (12, 94, 176, 258, 340, 516, 598, 680, 762):
        for i in range(6):
            P.dome(min(W - 1, max(0, i * cw)), y, 6, iron)
    # azulejos along the seam
    s = 48
    P.r(0, CY - 48, W, 96, '#8E5A48')
    for row in range(2):
        for i in range(-1, W // s + 2):
            x, y = i * s + 3, CY - 48 + row * s
            u, v = P.xx - x - (s - 1) / 2, P.yy - y - (s - 1) / 2
            box = (np.abs(u) <= s / 2 - 1.4) & (np.abs(v) <= s / 2 - 1.4)
            P.mask(box, '#FFF2DC')
            r = np.hypot(u, v); a4 = np.abs(np.abs(u) - np.abs(v)); far = np.hypot(np.abs(u) - 23, np.abs(v) - 23)
            P.mask(box & (far < 15), '#3A66B0'); P.mask(box & (far < 12), '#F6B84A'); P.mask(box & (far < 8), '#FFF2DC'); P.mask(box & (far < 5), '#D2603E')
            P.mask(box & (r < 16) & (a4 > 5) & (np.minimum(np.abs(u), np.abs(v)) < 5), '#2F5AA6')
            P.mask(box & (r < 13) & (a4 < 3.4), '#5E9ACB')
            P.mask(box & (r < 5.4), '#2F5AA6'); P.mask(box & (r < 3.6), '#F6B84A')
            P.mask(box & (v < -s / 2 + 2.6), '#FFFFFF'); P.mask(box & (v > s / 2 - 2.8), '#D9C2A8'); P.mask(box & (u > s / 2 - 2.8), '#E4CFB4')
    lip(P, ['#5A3020', '#A86A3C', '#DDA662', '#FFE0A0'])
    crest(P, 'es')
    return P


def en():
    P = Art()
    planks(P, ['#33283A', '#5E4A44', '#7E6450', '#8C7058', '#B4946E'], 39, 8)
    iron = ['#1E2034', '#3A3E58', '#666C8C', '#B8C0DC']
    def strap(y, flip):
        """A hinge strap: thick at the wall, tapering, ending in a fleur with two curls."""
        sx = (lambda x, w: W - x - w) if flip else (lambda x, w: x)
        for x in range(0, 150):
            h = 11 - int(x / 26)
            P.dim(sx(x, 1), y + h, 1, 7, .32)
        def leaf(m):
            P.mask(m, iron[1])
        u = (W - 1 - P.xx) if flip else P.xx; v = P.yy - y
        body = (u < 150) & (np.abs(v) <= 11 - np.floor(u / 26))
        tip = (np.abs(v) <= (168 - u) * .62) & (u >= 146) & (u < 168) & (np.abs(v) <= (u - 138) * .9)
        curl = np.zeros_like(body)
        for s in (-1, 1):
            r = np.hypot(u - 138, v - s * 17)
            curl |= (r <= 13) & (r >= 8.4) & ~((u > 140) & (v * s < 17) & (v * s > 8))
            curl |= np.hypot(u - 128, v - s * 20) <= 4.4
            r2 = np.hypot(u - 62, v - s * 19)
            curl |= (r2 <= 11.5) & (r2 >= 7.6) & ~((u > 62) & (v * s < 19)) | (np.hypot(u - 70, v - s * 21) <= 3.6)
        m = body | tip | curl
        ed = m | np.roll(m, 1, 0) | np.roll(m, -1, 0) | np.roll(m, 1, 1) | np.roll(m, -1, 1)
        sh = np.roll(np.roll(ed, 4, 0), 3, 1) & ~ed
        P.a[sh] *= np.array([.68, .62, .76])
        P.mask(ed, iron[0]); leaf(m)
        top = m & ~np.roll(m, 1, 0); P.mask(top, iron[3]); P.mask(m & np.roll(top, 1, 0), iron[2])
        P.mask(m & ~np.roll(m, -1, 0), '#2A2C44')
        for x in (14, 44, 84, 114):
            P.dome(W - 1 - x if flip else x, y, 4, iron)
    for y in (70, 262, 580, 772):
        strap(y, False); strap(y, True)
    for y in (166, 676):                                              # rows of square nails
        for x in range(19, W, 39):
            P.dim(x - 2, y + 5, 10, 4, .3); P.r(x - 5, y - 5, 10, 10, OUT); P.r(x - 4, y - 4, 8, 8, iron[1]); P.r(x - 4, y - 4, 8, 2, iron[2]); P.r(x - 4, y - 4, 2, 2, iron[3]); P.r(x - 4, y + 2, 8, 2, iron[0])
    bricks(P, CY - 48, CY + 48, ['#E4E6F0', '#AEB6CC', '#8088A6', '#545A7C'], 46, 16, 6)
    lip(P, ['#3E3236', '#7E6450', '#B4946E', '#F0D8A8'])
    crest(P, 'en')
    return P


def gate(lang):
    """The two leaves (390 x 434 each, RGBA), lit from the upper left like everything else."""
    P = {'ja': ja, 'es': es, 'en': en}[lang]()
    t = 1.02 - P.xx / W * .72 - np.abs(P.yy - CY) / FULL * .75
    gain(P.a, SUN, steps(np.clip(t, 0, 1) * .7, 6, .6))
    t = P.xx / W * .5 + np.abs(P.yy - CY) / FULL * 1.1 - .34
    gain(P.a, DUSK, steps(np.clip(t, 0, 1) * .8, 6, .6))
    rgba = np.dstack([P.a, np.full((FULL, W), 255.0)])
    top, bot = rgba[:H].copy(), rgba[H - 12:].copy()
    # the lower leaf's own upper edge (seen once the leaves part)
    bot[:2, :, :3] = OUT; bot[2:4, :, :3] = c('#FFE6B0')
    return top, bot
