"""Golden hour (v10): the low sun at the upper left lights the whole scene.

* `sky(lang)`   sunset bands with calm dithering, a cloud bank on the horizon, mountains / hills / sea lit from the left
* `clouds()`    three drifting clouds, glowing underneath
* `ground(lang)` the near ground: longer than before, with the long evening shadows of the tower and the props
* `floors(a)`   storeys: warm on the sun side, violet on the far side, panes and lanterns lit
* `glow(a)`     the light those panes and lanterns give off (screen-blended over the storey, it flickers)

Everything keeps hard pixels: light is added in a few steps with an ordered dither only where two steps meet.
"""
import math

import numpy as np

B4 = np.array([[0, 8, 2, 10], [12, 4, 14, 6], [3, 11, 1, 9], [15, 7, 13, 5]]) / 16.0 + 1 / 32


def c(h):
    return np.array([int(h[i:i + 2], 16) for i in (1, 3, 5)], float)


def bayer(h, w):
    return np.tile(B4, (h // 4 + 1, w // 4 + 1))[:h, :w]


def steps(t, n, soft=.35):
    """Quantises a 0..1 field to n steps; neighbours are dithered only in a band of width `soft` around the border."""
    h, w = t.shape
    v = np.clip(t, 0, 1) * n
    f = v - np.floor(v)
    g = np.clip((f - .5) / soft + .5, 0, 1)
    return np.clip(np.floor(v) + (g > bayer(h, w)), 0, n) / n


def to(a, col, t, m=None):
    """Blends a[..., :3] towards col by the field t (where m)."""
    if m is not None:
        t = np.where(m, t, 0)
    a[..., :3] += (np.asarray(col, float) - a[..., :3]) * t[..., None]


SUN = (.30, .10, -.26)        # what grazing evening light does to a colour (gain per channel at full strength)
DUSK = (-.36, -.44, -.10)     # and what shade does


def gain(a, g, t, m=None):
    """Lights / shades by multiplying, so the drawing keeps its contrast (a blend would fog it)."""
    if m is not None:
        t = np.where(m, t, 0)
    a[..., :3] = np.clip(a[..., :3] * (1 + np.asarray(g, float) * t[..., None]), 0, 255)


def noise1(n, scale, seed):
    r = np.random.RandomState(seed)
    k = r.rand(int(n / scale) + 3)
    x = np.arange(n) / scale
    i = x.astype(int); f = x - i; f = f * f * (3 - 2 * f)
    return k[i] * (1 - f) + k[i + 1] * f


# ---------------------------------------------------------------- sky
BANDS = [c(x) for x in ['#2C2F6B', '#3B4488', '#5753A0', '#7F64AE', '#A974B0', '#CF83A6', '#EB9896', '#FBB68E', '#FFD497', '#FFEBBE']]
HOR = 660


def sky_field(H, W):
    y = np.arange(H)[:, None] / HOR * (len(BANDS) - 1)
    # the bands sag towards the sun, so the light seems to come from it
    x = np.arange(W)[None, :]
    y = y + .55 * np.exp(-((x - 64) / 150.0) ** 2) * np.exp(-((np.arange(H)[:, None] - 350) / 190.0) ** 2)
    v = np.clip(y, 0, len(BANDS) - 1.0001)
    i = np.floor(v).astype(int); f = v - i
    g = np.clip((f - .5) / .62 + .5, 0, 1)
    i = i + (g > bayer(H, W))
    return np.array(BANDS)[np.clip(i, 0, len(BANDS) - 1)]


def cloud(w, h, seed, pal=None):
    """A cumulus: big soft heaps stacked from the back forward, each a flat tone with a lit crescent towards the sun
    (low on the left) and a shaded one on the far side; flat, warm underneath."""
    pal = pal or CL
    r = np.random.RandomState(seed)
    yy, xx = np.mgrid[0:h, 0:w].astype(float)
    base = h - 3.0
    heaps = []
    peak = .36 + r.rand() * .28
    n = 5 if w > 80 else 4
    for i in range(n):                                   # the crown: high at the peak, falling to both sides
        u = .16 + .68 * i / (n - 1)
        k = max(0.0, 1 - abs(u - peak) / .62)
        rad = h * (.17 + .23 * k) * (.92 + .16 * r.rand())
        heaps.append((w * u, base - h * (.10 + .50 * k ** 1.2), rad))
    heaps.sort(key=lambda q: q[1])
    for u in np.linspace(.09, .91, n + 1):               # the foot: low, wide puffs in front
        rad = h * (.17 + .07 * math.sin(u * math.pi) + .03 * r.rand())
        heaps.append((w * u, base - rad * .62, rad))
    m = np.zeros((h, w), bool); t = np.zeros((h, w))
    for cx, cy, rad in heaps:
        X, Y = (xx - cx) / rad, (yy - cy) / (rad * .94)
        inside = (X * X + Y * Y <= 1) & (yy <= base)
        # crescents: distance to a disc slid away from / towards the light
        lit = np.hypot(X - .30, Y + .06) > .93
        shade = np.hypot(X + .34, Y + .30) > 1.02
        v = 3 - (yy / base) * .0 + np.where(lit & (X < .35), 1.0, 0) - np.where(shade, 1.0, 0)
        v = v + np.where((np.hypot(X - .16, Y + .02) > .95) & (X < 0), 1.0, 0)
        t[inside] = v[inside]
        m |= inside
    # the whole heap darkens away from the sun, the belly glows
    g = xx / w * 1.5 - .5
    t = t - np.clip(g, 0, 1) + np.where(yy > base - 2.5, .9, 0)
    f = t - np.floor(t)
    k = np.clip(np.floor(t) + (np.clip((f - .5) / .5 + .5, 0, 1) > bayer(h, w)), 0, len(pal) - 1).astype(int)
    out = np.zeros((h, w, 4))
    out[..., :3] = np.array(pal)[k]
    out[..., 3] = np.where(m, 255, 0)
    return out


CL = [c(x) for x in ['#A98AC6', '#C79BC6', '#E3AFC4', '#F6CBC4', '#FFE3CC', '#FFF5E2']]


def clouds():
    return [cloud(126, 52, 3), cloud(96, 42, 8), cloud(62, 28, 5)]


def paste(dst, src, x, y, m=None):
    h, w = src.shape[:2]
    for j in range(h):
        Y = y + j
        if not 0 <= Y < dst.shape[0]:
            continue
        for i in range(w):
            X = x + i
            if 0 <= X < dst.shape[1] and src[j, i, 3] > 0 and (m is None or m[Y, X]):
                dst[Y, X, :3] = src[j, i, :3]


def fuji(out, m):
    """Repaints the mountain: evening-red on the sun side, violet on the other, ridges fanning from the peak."""
    H, W = m.shape
    ys, xs = np.where(m)
    top = ys.min(); px = int(np.median(xs[ys <= top + 1]))
    yy, xx = np.mgrid[0:H, 0:W].astype(float)
    dy = np.maximum(yy - top, 0) + 14
    s = (xx - px) / dy                         # which ridge line of the fan
    def ridge(freq, seed):
        r = np.random.RandomState(seed); k = r.rand(400)
        u = s * freq + 200 + np.sin(dy / 23.0 + seed) * .35 + np.sin(dy / 9.0) * .12
        i = np.clip(np.floor(u).astype(int), 0, 398); f = u - i; f = f * f * (3 - 2 * f)
        return k[i] * (1 - f) + k[i + 1] * f
    n = ridge(5.0, 1) * .6 + ridge(12.0, 2) * .4
    lit = np.clip(.5 - s * .62 + (n - .5) * 1.25, 0, 1)
    rock = [c(x) for x in ['#4E4A8A', '#66569A', '#8A669E', '#B5759A', '#DA8592', '#EE9A88']]
    snow = [c(x) for x in ['#A79CD0', '#C4B2DA', '#E6CADA', '#FFE3D2', '#FFF4E2', '#FFFBF0']]
    k = (steps(lit, 5, .3) * 5).round().astype(int)
    col = np.array(rock)[k]
    line = 62 + (n - .5) * 62 + np.sin(s * 40) * 5       # the snow comes down the gullies
    sn = dy < line
    col = np.where(sn[..., None], np.array(snow)[k], col)
    # haze at the foot
    hz = steps(np.clip((yy - (top + 105)) / 110, 0, 1) * .55, 9, .8)
    col = col + (c('#E9A79C') - col) * hz[..., None]
    out[m, :3] = col[m]
    edge = m & (~np.roll(m, 1, axis=0) | ~np.roll(m, 1, axis=1)) & (xx <= px + 2)
    out[edge, :3] = c('#FFD9A8')


def sky(a, skym, lang, raw):
    """a: the dusk-graded v9 sky image (RGBA float), skym: where it is open sky, raw: the daytime picture."""
    H, W = skym.shape
    out = a.astype(float).copy()
    out[..., 3] = 255
    bands = sky_field(H, W)
    out[skym, :3] = bands[skym]
    yy, xx = np.mgrid[0:H, 0:W].astype(float)
    # long thin clouds, lit underneath
    r = np.random.RandomState(4)
    for (x0, y0, w, th) in [(170, 118, 190, 4), (-40, 206, 180, 5), (236, 262, 170, 4), (150, 352, 150, 3), (-20, 404, 120, 3), (250, 432, 150, 4), (20, 492, 130, 2), (180, 520, 190, 3)]:
        prof = noise1(w, 14, y0)
        for i in range(w):
            u = i / w
            k = th * (math.sin(u * math.pi) ** .6) * (.45 + .8 * prof[i])
            for j in range(int(round(k))):
                X, Y = x0 + i, y0 - j
                if 0 <= X < W and 0 <= Y < H and skym[Y, X]:
                    base = bands[Y, X]
                    if j == 0 and (u < .12 or u > .88) and X % 2: continue
                    t = .5 if j == 0 else .4 if j < k * .6 else .22
                    out[Y, X, :3] = base + (c('#FFD2B4') if j == 0 else c('#F2A0A8')) * t - base * t
    # stars, more of them up high
    for _ in range(46):
        y = int(r.rand() ** 1.7 * 230); x = r.randint(0, W)
        if skym[y, x]:
            out[y, x, :3] = bands[y, x] + (c('#FFFFFF') - bands[y, x]) * (.75 if r.rand() < .3 else .4)
    # the sun: a hot disc in rings of light
    sx, sy = 64, 330
    d = np.hypot(xx - sx, yy - sy)
    halo = steps(np.clip(1 - (d - 28) / 74, 0, 1) ** 1.6 * .62, 6, .55)
    to(out, c('#FFE2A2'), halo, skym)
    for rad, col in [(31, '#FFE08E'), (28, '#FFEFB4'), (22, '#FFF8DE')]:
        out[skym & (d < rad), :3] = c(col)
    # cloud bank on the horizon
    pal = [c(x) for x in ['#C583A4', '#DB92A2', '#EFA79B', '#FCC09A', '#FFDAA6', '#FFEFC8']]
    for (x, y, w, h, seed) in {'ja': [(214, 520, 120, 52, 11), (300, 548, 130, 50, 12), (170, 566, 90, 34, 17)],
                               'es': [(-30, 520, 150, 58, 13), (90, 548, 120, 44, 14), (270, 526, 150, 56, 15)],
                               'en': [(-40, 530, 160, 56, 16), (120, 552, 130, 42, 11), (300, 536, 130, 52, 13)]}[lang]:
        paste(out, cloud(w, h, seed, pal), x, y, skym)
    land = ~skym
    lum = out[..., :3] @ np.array([.299, .587, .114])
    R, G, Bl = out[..., 0], out[..., 1], out[..., 2]
    if lang == 'ja':
        # by day the mountain is the only blue thing left of the pagoda; everything above the blue is mountain too (snow)
        r_, b_ = raw[..., 0].astype(int), raw[..., 2].astype(int)
        mtn = _fill(land & (xx < 284) & (yy < 652) & (b_ > r_ + 40) & (b_ > 150), skym)
        fuji(out, mtn)
    else:
        mtn = np.zeros_like(land)
    sea = np.zeros_like(land)
    if lang == 'es':
        sea = land & (Bl > R + 18) & (yy >= 598) & (yy < 672)
        # the water carries the sky upside down: peach at the horizon, rose, then violet-blue
        k = (steps(np.clip((yy - 600) / 62, 0, 1), 5, .7) * 5).round().astype(int)
        water = np.array([c(x) for x in ['#FFC79A', '#F2A6A0', '#CF8FB0', '#9C82BC', '#7480BE', '#5B78B8']])[k]
        foam = sea & (lum > 178)
        out[sea, :3] = water[sea]
        out[foam, :3] = (water + (c('#FFF0D0') - water) * .55)[foam]
        # the sun's path on the water
        w = 10 + (yy - 598) * .5
        g = sea & (np.abs(xx - 84 - np.sin(yy * 1.9) * 5) < w) & ((yy.astype(int) % 3) == 0)
        out[g, :3] = c('#FFE9B0')
    golden(out, land & ~sea & ~mtn & (yy > 590), 590, 760)
    lobes(out, land & ~mtn & (yy > 590) & (yy < 730), lang)
    rim(out, land & ~sea & (yy > 440), skym)
    # the plain between the hills and the near ground sinks into the evening
    t = steps(np.clip((yy - 700) / 220, 0, 1) * .42, 7, .5)
    to(out, c('#4A3F7E'), t, land)
    return out


def _fill(m, skym):
    """The mountain without holes: column by column from where the sky ends down to its last row above the hills."""
    H, W = m.shape
    out = np.zeros_like(m)
    for x in range(W):
        ys = np.where(m[:, x])[0]
        if len(ys) < 1:
            continue
        out[np.where(~skym[:, x])[0].min():ys.max() + 1, x] = True
    return out & ~skym


def golden(a, m, y0, y1):
    """Greens turn to evening gold where the light grazes them and to blue-violet in the hollows."""
    H, W = m.shape
    yy, xx = np.mgrid[0:H, 0:W].astype(float)
    t = steps(np.clip(1.05 - xx / W * .75 - (yy - y0) / (y1 - y0) * .35, 0, 1) * .9, 5, .6)
    gain(a, SUN, t, m)
    t = steps(np.clip(xx / W * .55 + (yy - y0) / (y1 - y0) * .45 - .15, 0, 1) * .75, 5, .6)
    gain(a, DUSK, t, m)
    # air between us and the far hills, thickest where they meet the sky
    air = np.clip(1 - (yy - y0 - 40) / 50, 0, 1) * np.clip((yy - y0) / 26, 0, 1)
    to(a, c('#F2A79A'), steps(air * .30, 5, .6), m & (a[..., 1] > a[..., 2] + 14))


def lobes(a, m, lang):
    """Tree crowns: lit from the left, violet on the right (crowns found by colour, one connected mass at a time)."""
    R, G, Bl = a[..., 0], a[..., 1], a[..., 2]
    if lang == 'ja':
        crown = m & (R > G + 38) & (Bl > G - 6) & (R > 150)
    else:
        crown = m & (np.abs(R - G) < 40) & (G > Bl + 4) & (G < 150)
    for comp in components(crown, 120):
        ys, xs = comp
        if xs.max() - xs.min() > 110 or ys.max() >= 729:      # a meadow, not a tree
            continue
        cx, cy = (xs.min() + xs.max()) / 2, (ys.min() + ys.max()) / 2
        rx, ry = max(4, (xs.max() - xs.min()) / 2), max(4, (ys.max() - ys.min()) / 2)
        shade_ball(a, ys, xs, cx, cy, rx, ry)


def shade_ball(a, ys, xs, cx, cy, rx, ry, k=1.0):
    u, v = (xs - cx) / rx, (ys - cy) / ry
    l = -(u * .8 + v * .45)
    H, W = a.shape[:2]
    f = np.zeros((H, W)); f[ys, xs] = np.clip(l, 0, 1) * .55 * k
    to(a, c('#FFD49A'), steps(f, 6, .5))
    f = np.zeros((H, W)); f[ys, xs] = np.clip(-l + .05, 0, 1) * .55 * k
    to(a, c('#5A3A7C'), steps(f, 6, .5))


def components(m, least):
    H, W = m.shape
    seen = np.zeros_like(m)
    for y0, x0 in zip(*np.where(m)):
        if seen[y0, x0]:
            continue
        st = [(y0, x0)]; seen[y0, x0] = True; ys, xs = [], []
        while st:
            y, x = st.pop(); ys.append(y); xs.append(x)
            for Y, X in ((y + 1, x), (y - 1, x), (y, x + 1), (y, x - 1), (y + 1, x + 1), (y - 1, x - 1), (y + 1, x - 1), (y - 1, x + 1)):
                if 0 <= Y < H and 0 <= X < W and m[Y, X] and not seen[Y, X]:
                    seen[Y, X] = True; st.append((Y, X))
        if len(ys) >= least:
            yield np.array(ys), np.array(xs)


def components4(m):
    """The 4-connected region of m that holds the corner (0, 0)."""
    H, W = m.shape
    seen = np.zeros_like(m); seen[0, 0] = True; st = [(0, 0)]
    while st:
        y, x = st.pop()
        for Y, X in ((y + 1, x), (y - 1, x), (y, x + 1), (y, x - 1)):
            if 0 <= Y < H and 0 <= X < W and m[Y, X] and not seen[Y, X]:
                seen[Y, X] = True; st.append((Y, X))
    yield np.where(seen)


def rim(a, m, skym):
    """One warm pixel on every edge that faces the sky on the sun's side."""
    e = m & (np.roll(skym, 1, axis=1) | (np.roll(skym, 1, axis=0)))
    e[:, 0] = False; e[0] = False
    a[e, :3] += (c('#FFEBB8') - a[e, :3]) * .62


# ---------------------------------------------------------------- the near ground
def ground(a, props, lang, H2=640):
    """a: graded ground (RGBA float, 390x260), props: mask of the standing things. Returns 390 x H2."""
    H, W = a.shape[:2]
    out = np.zeros((H2, W, 4)); out[:H] = a
    # the path keeps widening: read its edges and continue them
    def edges(y):
        t = (y - 85) / (259 - 85.)
        return 169 + (125 - 169) * t, 221 + (264 - 221) * t
    for y in range(H, H2):
        k = (y - 242) % 18 + 242
        g = out[(y - 126) if y - 126 >= 130 else 130 + (y - 126) % 100]
        l, r = edges(y)
        for x in range(W):
            if l <= x <= r:
                X = x
                while X < 135: X += 32
                while X > 254: X -= 32
                out[y, x] = a[k, X]
                if x - l < 1 or r - x < 1:
                    out[y, x, :3] = a[250, 127, :3]
            else:
                out[y, x] = g[x]
        # grass creeps over the edge stones
    r = np.random.RandomState(9)
    solid = out[..., 3] > 0
    grassy = solid.copy(); grassy[:66] = False
    # soft hollows and rises in the lawn
    yy, xx = np.mgrid[0:H2, 0:W].astype(float)
    wave = np.sin(xx / 47 + yy / 31) * .5 + np.sin(xx / 23 - yy / 57 + 2) * .3 + np.sin(yy / 17 + xx / 90) * .2
    pathm = np.zeros((H2, W), bool)
    for y in range(85, H2):
        l, rr = edges(y); pathm[y, int(math.ceil(l)):int(rr) + 1] = True
    lawn = grassy & ~pathm
    lawn[:H] &= ~props
    gain(out, SUN, steps(np.clip(wave, 0, 1) * .55, 4, .6), lawn)
    gain(out, DUSK, steps(np.clip(-wave, 0, 1) * .30, 4, .6), lawn)
    # tufts along the path's edges
    dark = {'ja': '#5F8A5C', 'es': '#B4874E', 'en': '#4F8258'}[lang]; lite = {'ja': '#C6CC7E', 'es': '#FFDF9C', 'en': '#AFCB78'}[lang]
    for y in range(92, H2 - 3):
        for side in (0, 1):
            if r.rand() < .34:
                e = edges(y)[side]; x = int(e) + (r.randint(-2, 3))
                for i in range(-1, 3):
                    hh = r.randint(2, 6)
                    for j in range(hh):
                        if 0 <= y - j < H2 and 0 <= x + i < W and not (y - j < H and props[y - j, x + i]):
                            out[y - j, x + i, :3] = c(lite) if j == hh - 1 else c(dark)
    # long shadows: the sun is low behind the left shoulder of the tower
    sh = np.zeros((H2, W))
    for y in range(70, H2):
        k = y - 70
        x0, x1 = 62 + k * .62, 331 + k * 1.05
        sh[y, max(0, int(x0)):max(0, min(W, int(x1)))] = 1
    ph = np.zeros((H2, W))
    py, px = np.where(props)
    bases = {}
    for comp in components(props, 30):
        ys, xs = comp; b = ys.max()
        for y, x in zip(ys, xs):
            h = b - y
            Y = int(b + h * .42); X = int(x + h * .62)
            for q in range(2):
                if 0 <= Y + q < H2 and 0 <= X < W:
                    ph[Y + q, X] = 1
                    if X + 1 < W: ph[Y + q, X + 1] = 1
    m = grassy.copy(); m[:H] &= ~props
    # fades out with distance
    fade = np.clip(1 - (yy - 70) / 380, .25, 1)
    t = np.maximum(sh * .86, ph * .78) * fade
    t[:70] = 0
    gain(out, DUSK, steps(t, 8, .5), m)
    to(out, c('#5A4A9A'), steps(t * .20, 8, .5), m)
    lit = (sh == 0) & (ph == 0) & (yy >= 66)
    gain(out, SUN, steps(np.clip(.80 - (yy - 66) / 500, 0, 1), 8, .5), m & lit)
    t = steps(np.clip((yy - 200) / 260, 0, 1) * .62, 6, .5)
    gain(out, DUSK, t, grassy)
    # the tree's crown is drawn only as a prop, so it can sway
    crown = np.zeros((H2, W), bool); crown[:72, 300:] = props[:72, 300:]
    out[crown, 3] = 0
    return out


def props(a, full, lang):
    """The standing things themselves: lit from the left, trees round, lamps on."""
    out = a.astype(float).copy()
    m = out[..., 3] > 0
    for ys, xs in components(m, 60):
        # things are solid: holes the cut-out left inside them get the picture back
        y0, y1, x0, x1 = ys.min(), ys.max() + 1, xs.min(), xs.max() + 1
        box = np.zeros((y1 - y0 + 2, x1 - x0 + 2), bool); box[ys - y0 + 1, xs - x0 + 1] = True
        out_side = next(q for q in components4(~box))
        hole = ~box; hole[out_side] = False
        hy, hx = np.where(hole); hy = hy + y0 - 1; hx = hx + x0 - 1
        ok = full[hy, hx, 3] > 0
        out[hy[ok], hx[ok]] = full[hy[ok], hx[ok]]
    m = out[..., 3] > 0
    for ys, xs in components(m, 60):
        w = xs.max() - xs.min()
        cx, cy = (xs.min() + xs.max()) / 2, (ys.min() + ys.max()) / 2
        if w > 50 and ys.min() < 12:           # the tree (cut by the right edge of the picture)
            crown = ys < 74
            shade_ball(out, ys[crown], xs[crown], 362, 34, 44, 40, 1.05)
        else:
            f = np.zeros(m.shape); f[ys, xs] = np.clip(-(xs - cx) / max(4, w / 2), 0, 1) * .34
            gain(out, SUN, steps(f * 2, 4, .5))
            f = np.zeros(m.shape); f[ys, xs] = np.clip((xs - cx) / max(4, w / 2), 0, 1) * .8
            gain(out, DUSK, steps(f, 4, .5))
    return out


# ---------------------------------------------------------------- storeys
def panes(a, lang):
    """Which pixels of a storey sheet (graded) are window panes, paper screens or lamps."""
    R, G, Bl = a[..., 0].astype(int), a[..., 1].astype(int), a[..., 2].astype(int)
    al = a[..., 3] > 0
    row = np.arange(a.shape[0])[:, None] % 120
    if lang == 'ja':
        m = (R > 212) & (G > R * .825) & (row > 60) & (R - Bl > R * .10)
    elif lang == 'es':
        m = (Bl - R > 8) & (Bl - R < 60) & (G > R + 6) & (R + G + Bl > 440) & (row < 104) & (G > 145)
    else:
        m = ((R > 226) & (R - Bl > 78) & (G > 184)) | ((Bl > R + 26) & (G > R + 12) & (R + G + Bl > 430))
    m = m & al & (row > 48)
    out = np.zeros_like(m)
    for ys, xs in components(m, 14):
        out[ys, xs] = True
    return out


def calm(cell):
    """Takes the checkerboard out of the middle, where the drum turns from light to shade."""
    x0, x1 = 178, 226
    z = cell[:, x0 - 1:x1 + 1].astype(float)
    k = np.zeros_like(z); n = np.zeros(z.shape[:2])
    for dy, dx, w in ((0, 0, 4), (0, 1, 2), (0, -1, 2), (1, 0, 2), (-1, 0, 2), (1, 1, 1), (1, -1, 1), (-1, 1, 1), (-1, -1, 1)):
        q = np.roll(np.roll(z, dy, 0), dx, 1)
        near = (np.abs(q[..., :3] - z[..., :3]).sum(-1) < 46) & (q[..., 3] == z[..., 3])
        k += q * (w * near)[..., None]; n += w * near
    out = cell.copy()
    out[:, x0:x1] = (k / n[..., None])[:, 1:-1]
    return out


def floors(a, lang):
    """a: graded storey sheet (3 kinds x 10 rows). Returns (sheet, glow sheet for the finished facades)."""
    out = a.astype(float).copy()
    H = a.shape[0]
    for k in range(3):
        for f in range(H // 120):
            sl = (slice(f * 120, f * 120 + 120), slice(k * 390, k * 390 + 390))
            if k < 2:
                out[sl] = calm(out[sl])
    lit = panes(a[:, :390], lang)
    yy, xx = np.mgrid[0:H, 0:390].astype(float)
    f = yy // 120
    wl = 66 + 4 * f; wr = 323 - 4 * f
    u = (xx - wl) / (wr - wl)
    warm, cool = drum(u)
    for k in range(3):
        s = out[:, k * 390:k * 390 + 390]
        al = s[..., 3] > 0
        keep = al & ~lit if k == 0 else al
        gain(s, SUN, warm, keep)
        gain(s, DUSK, cool, keep)
    s = out[:, :390]
    # panes: amber, hotter in the middle
    to(s, c('#FFD069'), np.full(lit.shape, .62), lit)
    g = blur(lit.astype(float), 3)
    to(s, c('#FFF3BE'), steps(np.clip((g - .55) * 1.6, 0, 1) * .55, 3, .6), lit)
    gl = glow(lit)
    if lang == 'ja':
        for k, x, y in lanterns(a[:, :390]):
            ball(gl, x, y, 15, '#FF7A3C' if k else '#FFB860', .62)
            body = slice(max(0, y - 9), y + 8), slice(max(0, x - 6), x + 7)
            z = s[body]; R, G, B = z[..., 0], z[..., 1], z[..., 2]
            on = (z[..., 3] > 0) & (R > 150) & (R > B)
            to(z, c('#FF8A50' if k else '#FFE9A4'), np.full(on.shape, .38), on)
    return out, gl


def lanterns(a):
    """The lanterns hanging on the Japanese storeys: (red?, x, y) of each, found by the two taken as samples."""
    rgb = a[..., :3].astype(float)
    out = []
    for red, (fx, fy) in LANTERN.items():
        t = rgb[fy - 11:fy + 11, fx - 6:fx + 7]
        th, tw = t.shape[:2]
        for f in range(a.shape[0] // 120):
            for y in range(f * 120 + 42, f * 120 + 80):
                row = np.lib.stride_tricks.sliding_window_view(rgb[y:y + th], (th, tw, 3))[0, :, 0]
                ok = (np.abs(row - t[None]).sum(-1) < 90).mean((1, 2))
                for x in np.where(ok > .84)[0]:
                    q = (red, int(x) + 6, y + 11)
                    if all(abs(q[1] - o[1]) + abs(q[2] - o[2]) > 10 for o in out):
                        out.append(q)
    return out


LANTERN = {1: (137, 3 * 120 + 61), 0: (195, 2 * 120 + 60)}


def ball(gl, cx, cy, r, col, top):
    b = glow_ball(r, col, 1.4, top)
    f = cy // 120 * 120
    for j in range(2 * r):
        y = cy - r + j
        if not f <= y < f + 120:
            continue
        for i in range(2 * r):
            x = cx - r + i
            if 0 <= x < gl.shape[1]:
                gl[y, x] = 255 - (255 - gl[y, x]) * (255 - b[j, i]) / 255


def drum(u):
    """Light round the tower: u = 0 at its left edge, 1 at the right."""
    warm = steps(np.clip(1 - u / .42, 0, 1) * np.clip((u + .10) / .16, 0, 1), 6, .5)
    cool = steps(np.clip((u - .50) / .50, 0, 1) ** 1.2, 7, .5)
    return warm, cool


def base(a, wl=58, wr=331):
    """The foundation / a stone tier: the same light as the storeys."""
    out = a.astype(float).copy()
    H, W = a.shape[:2]
    u = (np.mgrid[0:H, 0:W][1] - wl) / (wr - wl)
    warm, cool = drum(u)
    al = out[..., 3] > 0
    R, Bl = out[..., 0], out[..., 2]
    lamp = al & (R > 235) & (R - Bl > 90) & (np.arange(H)[:, None] > 12)
    gain(out, SUN, warm, al & ~lamp); gain(out, DUSK, cool, al & ~lamp)
    to(out, c('#FFE48C'), np.full((H, W), .6), lamp)
    return out


def blur(m, r, n=2):
    a = m.astype(float)
    for _ in range(n):
        for ax in (0, 1):
            k = np.zeros_like(a)
            for d in range(-r, r + 1):
                k += np.roll(a, d, axis=ax)
            a = k / (2 * r + 1)
    return a


def glow(lit):
    H, W = lit.shape
    out = np.zeros((H, W, 3))
    for f in range(H // 120):
        sl = slice(f * 120, f * 120 + 120)
        pad = np.zeros((160, W + 40)); pad[20:140, 20:-20] = lit[sl]
        b = blur(pad, 5, 3)[20:140, 20:-20]
        t = steps(np.clip(b * 2.3, 0, 1) * .72, 7, .55)
        out[sl] = c('#FF9A4A')[None, None] * t[..., None]
    return out


def glow_ball(r, col, power=1.5, top=.75, n=6):
    """A round light for lanterns, lamps, sparks: rings of light on black, for screen blending."""
    y, x = np.mgrid[-r:r, -r:r] + .5
    t = np.clip(1 - np.hypot(x, y) / r, 0, 1) ** power * top
    return c(col)[None, None] * steps(t, n, .55)[..., None]


# ---------------------------------------------------------------- rooms
def fire(a, y0=0, cx=192, cy=300):
    """The kiln shed at night: the fire is the only light, so the room warms around it and sinks into the corners."""
    out = a.astype(float).copy()
    H, W = a.shape[:2]
    yy, xx = np.mgrid[0:H, 0:W].astype(float)
    d = np.hypot((xx - cx) / 1.0, (yy + y0 - cy) / 1.25)
    lit = (out[..., 0] > 225) & (out[..., 1] > 120)              # flames, lamps, paper keep their own light
    mouth = (np.abs(xx - cx) < 47) & (yy + y0 > 176) & (yy + y0 < 342)
    keep = ~(mouth | (lit & (yy + y0 < 160)))
    night = (xx > 14) & (xx < 98) & (yy + y0 > 46) & (yy + y0 < 112)
    gain(out, (.22, .06, -.22), steps(np.clip(1 - d / 150, 0, 1), 7, .6), keep & ~night)
    gain(out, (-.52, -.56, -.26), steps(np.clip((d - 95) / 230, 0, 1) ** .9, 10, .6), keep & ~night)
    return out


def morning(a, y0=0):
    """The reading room: morning light falls in from the window on the left, the far corners stay cool."""
    out = a.astype(float).copy()
    H, W = a.shape[:2]
    yy, xx = np.mgrid[0:H, 0:W].astype(float)
    Y = yy + y0
    beam = np.clip(1 - np.abs((xx - 70) - (Y - 90) * .55) / 90, 0, 1) * np.clip((Y - 40) / 80, 0, 1)
    gain(out, (.12, .06, -.14), steps(beam, 5, .6))
    gain(out, (-.30, -.30, -.10), steps(np.clip((xx - 150) / 240, 0, 1) * .8 + np.clip((60 - Y) / 60, 0, 1) * .4, 8, .6))
    return out
