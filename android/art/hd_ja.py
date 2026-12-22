"""High-density sample (2x the v0.3 pixel density): the Japanese tower, Kairosoft-style fine detail.

390 px wide instead of 195: tiles, beams, lattice windows with life inside, lanterns, stone walls and
builders 16x24 with faces. Writes a preview PNG (nearest-neighbour upscaled) for review.
usage: python3 hd_ja.py out.png
"""
import math, random, sys
import numpy as np
from clean import Canvas, Layer, hexc, px, rect, blend

OUT = '#3B2340'
W, H = 390, 600
CX, R, FH = 195, 118, 76
GY = 560                     # ground line (bottom of the lowest storey)


def ramp_at(ramp, t):
    """pick from a light→dark ramp by 0..1"""
    return ramp[max(0, min(len(ramp) - 1, int(t * len(ramp))))]


def cyl(x):
    """position on the cylinder: u in -1..1 and the light value 0 (lit) .. 1 (deep shade)"""
    u = max(-0.999, min(0.999, (x + 0.5 - CX) / R))
    light = 0.5 + 0.5 * u            # light from the upper left
    light = light ** 0.9
    return u, light


def dith(x, y, t, n):
    """ordered-dither a shade value into n steps"""
    b = [[0, 8, 2, 10], [12, 4, 14, 6], [3, 11, 1, 9], [15, 7, 13, 5]][y % 4][x % 4] / 16.0
    return max(0, min(n - 1, int(t * n + b - 0.5)))


# ----------------------------------------------------------------------------- backdrop
def sky(cv):
    top, bot = hexc('#7EC4EC'), hexc('#DDF1FA')
    for y in range(H):
        t = min(1, y / 430)
        for x in range(W):
            b = [[0, 8, 2, 10], [12, 4, 14, 6], [3, 11, 1, 9], [15, 7, 13, 5]][y % 4][x % 4] / 16.0
            k = min(1, int(t * 14 + b) / 14)
            cv.a[y, x] = (top * (1 - k) + bot * k).astype(np.uint8)


def cloud(cv, x, y, w, seed):
    rnd = random.Random(seed)
    L = Layer(cv)
    puffs = [(x + i * w / 5 + rnd.randint(-3, 3), y - rnd.randint(0, 7), rnd.randint(7, 11)) for i in range(5)]
    for cx, cy, r in puffs:
        L.ellipse(cx, cy, r, r * 0.8, '#FFFFFF')
    L.rect(int(x - 4), y, int(w + 10), 6, '#FFFFFF')
    for yy in range(cv.h):
        for xx in range(cv.w):
            if L.m[yy, xx] and yy >= y + 1:
                L.col[yy, xx] = hexc('#DCE6F6' if yy >= y + 4 else '#EEF2FB')
    L.comp(outline='#A9BCE0')


def fuji(cv):
    L = Layer(cv)
    base = 470
    for y in range(250, base):
        half = int((y - 250) * 1.55) + 8
        for x in range(150 - half, 150 + half):
            t = (x - (150 - half)) / (2 * half)
            c = ['#7C8FC8', '#6E80BC', '#5E6EA8', '#525F96'][dith(x, y, t, 4)]
            L.px(x, y, c)
    # snow cap with ridges running down
    for y in range(250, 292):
        half = int((y - 250) * 1.55) + 8
        for x in range(150 - half, 150 + half):
            ridge = (x * 7 % 23) < 9
            if y < 274 or (ridge and y < 274 + (x * 13 % 19)):
                t = (x - (150 - half)) / (2 * half)
                L.px(x, y, ['#FFFFFF', '#F2F5FF', '#D9E0F4', '#C2CBE8'][dith(x, y, t, 4)])
    L.comp()


def hills(cv, y0, amp, cols, seed, freq):
    rnd = random.Random(seed)
    ph = rnd.random() * 6
    for x in range(W):
        top = int(y0 - amp * (0.6 * math.sin(x * freq + ph) + 0.4 * math.sin(x * freq * 2.3 + ph * 2)))
        for y in range(top, H):
            d = y - top
            c = cols[0] if d < 2 else cols[1] if d < 9 else cols[2]
            px(cv, x, y, c)
        px(cv, x, top - 1, OUT if x % 1 == 0 else None) if False else None


def pine(cv, x, y, s=1):
    L = Layer(cv)
    L.rect(x - 1, y - 5, 3, 6, '#6E4430')
    for k, (w, yy) in enumerate([(13, -9), (11, -14), (8, -19), (5, -23)]):
        for i in range(-w // 2, w // 2 + 1):
            for j in range(4):
                c = '#2F6B44' if i < 0 else '#245638'
                if j == 0 and i < 1:
                    c = '#4F9A5E'
                L.px(x + i, y + yy + j, c)
    L.comp(outline='#1E3A2C')


def sakura(cv, x, y, seed):
    rnd = random.Random(seed)
    L = Layer(cv)
    for k in range(12):
        L.px(x, y - k, '#6E4430'); L.px(x + 1, y - k, '#563224')
    L.px(x - 1, y - 8, '#6E4430'); L.px(x - 2, y - 9, '#6E4430'); L.px(x + 2, y - 9, '#563224'); L.px(x + 3, y - 10, '#563224')
    for i in range(26):
        cx = x + rnd.randint(-11, 12); cy = y - 14 + rnd.randint(-8, 5)
        r = rnd.randint(3, 5)
        for yy in range(cy - r, cy + r + 1):
            for xx in range(cx - r, cx + r + 1):
                if (xx - cx) ** 2 + (yy - cy) ** 2 <= r * r:
                    t = (xx - x + 12) / 26 * 0.6 + (yy - y + 22) / 20 * 0.4
                    L.px(xx, yy, ['#FFE4EE', '#FFC9DC', '#F7A8C4', '#E58AAE'][dith(xx, yy, t, 4)])
    L.comp(outline='#B45A86')
    for i in range(7):   # a few blossoms with white centres
        px(cv, x + rnd.randint(-10, 10), y - 14 + rnd.randint(-7, 4), '#FFFFFF')


def village_house(cv, x, y, w=16, lit=True):
    L = Layer(cv)
    L.rect(x, y - 8, w, 8, '#F4EAD6')
    L.rect(x, y - 2, w, 2, '#C9B48E')
    for i in range(-2, w + 2):
        L.px(x + i, y - 9, '#4E5A78')
        L.px(x + i, y - 10, '#5E6B8A')
    for i in range(0, w):
        L.px(x + i, y - 11, '#6E7B9A')
    L.rect(x + 3, y - 6, 3, 3, '#FFE39A' if lit else '#3E3450')
    L.rect(x + w - 7, y - 6, 4, 4, '#7A4E36')
    L.comp(outline=OUT)


def torii(cv, x, y):
    L = Layer(cv)
    for dx in (0, 18):
        L.rect(x + dx, y - 22, 2, 22, '#D9443A'); L.px(x + dx + 1, y - 22, '#A82E2C')
        for k in range(22):
            L.px(x + dx + 1, y - 22 + k, '#A82E2C')
    L.rect(x - 4, y - 25, 28, 2, '#2A2230')
    L.rect(x - 3, y - 23, 26, 2, '#D9443A')
    L.rect(x - 1, y - 17, 22, 2, '#D9443A')
    L.px(x - 4, y - 26, '#2A2230'); L.px(x + 23, y - 26, '#2A2230')
    L.rect(x + 8, y - 21, 4, 4, '#F2D9A0')
    L.comp(outline=OUT)


def stone_lantern(cv, x, y):
    L = Layer(cv)
    G = ['#D8D4CC', '#B9B4AA', '#9A9488', '#7A7468']
    L.rect(x - 4, y - 3, 9, 3, G[1]); L.rect(x - 1, y - 10, 3, 7, G[2])
    L.rect(x - 4, y - 12, 9, 2, G[1]); L.rect(x - 3, y - 17, 7, 5, G[0])
    L.rect(x - 1, y - 16, 3, 3, '#FFD86A')
    L.rect(x - 5, y - 19, 11, 2, G[1]); L.rect(x - 3, y - 21, 7, 2, G[2]); L.px(x, y - 22, G[2])
    L.comp(outline=OUT)


# ----------------------------------------------------------------------------- the storey
WOOD = ['#A2704C', '#8A5A3E', '#6E4430', '#563224', '#3E2218']
PLAST = ['#FFFEF8', '#F7F2E6', '#EAE2D2', '#D6CCBA', '#BDB2A0']
SLATE = ['#6C7896', '#5A6584', '#485270', '#38405A', '#2A3046']


def storey(cv, top, people=True, seed=0):
    """one castle storey whose top is at y=top; FH tall"""
    rnd = random.Random(seed)
    L = Layer(cv)
    x0, x1 = CX - R, CX + R
    posts = set()
    # vertical posts at equal angles
    for k in range(-5, 6):
        ang = k / 5.5 * math.pi / 2
        posts.add(int(round(CX + R * math.sin(ang))))
    for x in range(x0, x1):
        u, t = cyl(x)
        for y in range(top, top + FH):
            d = y - top
            if d < 5:                                  # top beam with grain
                c = WOOD[dith(x, y, t * 0.8 + (0.15 if (x + d * 3) % 11 == 0 else 0), 5)]
            elif d < 54:                               # white plaster
                c = PLAST[dith(x, y, t, 5)]
            elif d < 58:                               # mid beam
                c = WOOD[dith(x, y, t * 0.8 + 0.1, 5)]
                if d == 54:
                    c = WOOD[0] if t < 0.6 else WOOD[2]
            elif d < FH - 2:                           # namako: slate tiles with white crossed joints
                c = SLATE[dith(x, y, t, 5)]
                dd = d - 58
                if (x + dd) % 6 == 0 or (x - dd) % 6 == 0:
                    c = '#F4F1EA' if t < 0.7 else '#CFC9BE'
            else:
                c = '#3E2218'
            L.px(x, y, c)
    # posts
    for p in posts:
        if not (x0 + 2 < p < x1 - 3):
            continue
        u, t = cyl(p)
        w = max(2, int(4 * math.sqrt(1 - u * u)) + 1)
        for y in range(top + 5, top + 54):
            for i in range(w):
                c = WOOD[1] if i == 0 else WOOD[3] if i == w - 1 else WOOD[2]
                L.px(p + i, y, c)
    # windows between posts
    ps = sorted(p for p in posts if x0 + 2 < p < x1 - 3)
    for a, b in zip(ps, ps[1:]):
        if b - a < 14:
            continue
        u, t = cyl((a + b) // 2)
        ww = int((b - a) * 0.56)
        wx = (a + b) // 2 - ww // 2 + 2
        wy, wh = top + 20, 24
        kind = rnd.choice(['bars', 'room', 'bars', 'shoji', 'room'])
        # frame
        for y in range(wy - 2, wy + wh + 3):
            for x in range(wx - 2, wx + ww + 2):
                L.px(x, y, WOOD[2] if (y in (wy - 2, wy + wh + 2) or x in (wx - 2, wx + ww + 1)) else WOOD[3])
        # sill with a flower box now and then
        for x in range(wx - 3, wx + ww + 3):
            L.px(x, wy + wh + 3, WOOD[1]); L.px(x, wy + wh + 4, WOOD[3])
        if kind == 'room':
            # a lit room: warm wall, lamp, a tiny person at a desk
            for y in range(wy, wy + wh):
                for x in range(wx, wx + ww):
                    L.px(x, y, '#FFE6AE' if y < wy + wh - 6 else '#E2B070')
            # shelf with books on the back wall, a lamp, a plant
            L.rect(wx, wy + 4, ww, 1, '#B07A44')
            for i in range(0, ww - 6, 2):
                L.rect(wx + 1 + i, wy + 1, 1, 3, rnd.choice(['#D9504A', '#4F7BD8', '#4FA85A', '#F2C84E']))
            L.rect(wx + ww - 4, wy + 6, 3, 3, '#FFF6C8'); L.px(wx + ww - 3, wy + 9, '#8A5A3E'); L.px(wx + ww - 3, wy + 10, '#8A5A3E')
            # a person at the desk: hair, face with eyes, kimono
            mx = wx + ww // 2 - 1 + rnd.randint(-1, 1)
            hair = rnd.choice(['#2A1830', '#5A3424', '#3E2A50'])
            L.rect(mx - 3, wy + 7, 7, 3, hair)
            L.rect(mx - 3, wy + 10, 7, 4, '#FFDDBA'); L.px(mx - 3, wy + 10, hair); L.px(mx + 3, wy + 10, hair)
            L.px(mx - 1, wy + 11, '#2A1830'); L.px(mx + 1, wy + 11, '#2A1830'); L.px(mx - 2, wy + 12, '#FF9E9A'); L.px(mx + 2, wy + 12, '#FF9E9A')
            kc = rnd.choice([('#4F7BD8', '#2E54A8'), ('#D9504A', '#A8323A'), ('#4FA85A', '#2E7A3E'), ('#8A5AC8', '#5E3A96')])
            L.rect(mx - 4, wy + 14, 9, 5, kc[0]); L.px(mx, wy + 14, '#FFFFFF'); L.px(mx + 4, wy + 15, kc[1]); L.px(mx + 4, wy + 16, kc[1])
            L.rect(wx, wy + wh - 5, ww, 2, '#8A5A3E'); L.rect(wx, wy + wh - 3, ww, 3, '#C98A4E')     # desk
            L.rect(mx + 2, wy + wh - 7, 4, 2, '#FFFFFF'); L.px(mx + 4, wy + wh - 7, '#D9D2C2')       # open book
            L.px(wx + 1, wy + wh - 7, '#4F9A5E'); L.px(wx + 2, wy + wh - 8, '#4F9A5E'); L.px(wx + 1, wy + wh - 6, '#B07A44')
            # noren half curtain
            for x in range(wx, wx + ww):
                if x % 4 != 3:
                    L.px(x, wy, '#2E4E8A'); L.px(x, wy + 1, '#2E4E8A'); L.px(x, wy + 2, '#3A5EA0')
        elif kind == 'shoji':
            for y in range(wy, wy + wh):
                for x in range(wx, wx + ww):
                    grid = (x - wx) % 5 == 4 or (y - wy) % 6 == 5
                    L.px(x, y, WOOD[1] if grid else ('#FFF8E8' if (x + y) % 7 else '#FFF1D8'))
            # a shadow puppet: someone behind the paper
            sx = wx + ww // 2
            for y in range(wy + 6, wy + wh):
                for x in range(sx - 3, sx + 4):
                    if (y < wy + 11 and abs(x - sx) <= 2) or y >= wy + 11:
                        if not ((x - wx) % 5 == 4 or (y - wy) % 6 == 5):
                            L.px(x, y, '#E8D2B0')
        else:
            for y in range(wy, wy + wh):
                for x in range(wx, wx + ww):
                    L.px(x, y, '#2A2236')
                    if (x - wx) % 3 == 1:
                        L.px(x, y, '#C9935A' if y > wy + 1 else '#8A5A3E')
            L.rect(wx, wy + wh - 2, ww, 2, WOOD[2])
        if rnd.random() < 0.4:                                  # flower box
            for x in range(wx - 1, wx + ww + 1):
                L.px(x, wy + wh + 2, '#4F9A5E' if x % 2 else '#2F6B44')
                if x % 3 == 0:
                    L.px(x, wy + wh + 1, rnd.choice(['#F2584A', '#FFD34E', '#FFFFFF']))
    L.comp(outline=OUT)
    # shading overlay on the far right (the cylinder turning away)
    for x in range(x0, x1):
        u, t = cyl(x)
        if t > 0.86:
            blend(cv, x, top, 1, FH, '#2A2046', 0.18)


def eave(cv, top):
    """kawara roof over a storey, seen from the front: a sloping band of tile rows, wider at the lip,
    with upturned tips, a white ridge and gold ornaments"""
    L = Layer(cv)
    over, hgt = 16, 18
    TILE = ['#8C98B8', '#7480A2', '#5E6A8C', '#4A5476', '#383F5C']
    for row in range(hgt):
        k = row / (hgt - 1)
        half = int(R - 2 + k * over)
        y = top - hgt + row
        for x in range(CX - half, CX + half + 1):
            e = abs(x - CX) / (R + over)
            lift = int(max(0, e - 0.88) * 70 * k)
            u, t = cyl(min(max(x, CX - R + 1), CX + R - 1))
            col = ((x - CX) * (R + over) // max(1, half) + 400) % 6   # tile columns fan out toward the lip
            tt = t * 0.75 + (0.28 if col == 5 else 0) - (0.18 if col == 0 else 0) + (0.1 if row % 4 == 3 else 0)
            c = TILE[dith(x, y, max(0, tt), 5)]
            if row < 3:
                c = ['#FFFFFF', '#E6E8F0', '#C9CEDC'][row]          # white plaster ridge
            L.px(x, y - lift, c)
            if row == hgt - 1:                                       # round tile ends along the lip
                L.px(x, y + 1 - lift, TILE[3] if col in (1, 2, 3) else TILE[4])
                if col == 2:
                    L.px(x, y + 1 - lift, '#B4C0DC'); L.px(x, y + 2 - lift, TILE[4])
    for side in (-1, 1):                                             # gold ornaments on the tips
        tx = CX + side * (R + over) - (2 if side > 0 else 0)
        L.rect(tx, top - 11, 3, 4, '#F2C84E'); L.px(tx + 1, top - 12, '#FFE9A0'); L.px(tx + (0 if side < 0 else 2), top - 13, '#F2C84E')
    L.comp(outline=OUT)
    for x in range(CX - R, CX + R):                                  # rafters in the shadow under the eave
        blend(cv, x, top + 1, 1, 4, '#2A1830', 0.28)
        if x % 6 == 0:
            px(cv, x, top + 1, '#6E4430'); px(cv, x, top + 2, '#5A3A2A')


def lantern(cv, x, y, sway=0):
    L = Layer(cv)
    for k in range(4):
        L.px(x + 2, y + k, '#3E2218')
    L.rect(x, y + 4, 5, 1, '#3E2218')
    for j in range(7):
        w = [3, 5, 5, 5, 5, 5, 3][j]
        for i in range(w):
            c = '#F2584A' if i < w - 1 else '#B8332E'
            if i == 0:
                c = '#FF8A7A'
            L.px(x + (5 - w) // 2 + i, y + 5 + j, c)
    L.px(x + 2, y + 7, '#2A1830'); L.px(x + 2, y + 9, '#2A1830'); L.px(x + 3, y + 8, '#2A1830')   # a brush stroke
    L.rect(x, y + 12, 5, 1, '#3E2218'); L.px(x + 2, y + 13, '#F2C84E'); L.px(x + 2, y + 14, '#F2C84E')
    L.comp(outline=OUT)


def ramp(cv, top):
    """the red-railed wooden ramp spiralling across the storey"""
    L = Layer(cv)
    for x in range(CX - R + 6, CX + R - 6):
        u, t = cyl(x)
        y = int(top + FH - 8 - (u + 1) / 2 * (FH - 24))
        for d in range(4):
            L.px(x, y + d, WOOD[1] if d == 0 else WOOD[2] if d < 3 else WOOD[4])
        if x % 3 == 0:
            L.px(x, y + 1, WOOD[3])
        L.px(x, y - 6, '#E2463C'); L.px(x, y - 5, '#B8332E')
        if x % 9 == 0:
            for d in range(-5, 0):
                L.px(x, y + d, '#C9382F')
            L.px(x, y - 7, '#F2C84E')
    L.comp(outline=OUT)


# ----------------------------------------------------------------------------- base
def base(cv, y):
    """ishigaki: battered stone wall with a gate, from y (storey bottom) down to H"""
    L = Layer(cv)
    rnd = random.Random(4)
    G = ['#E6E0D2', '#CFC7B6', '#B4AC9A', '#958D7C', '#766E62']
    top, bot = y, y + 34
    for yy in range(top, bot):
        k = (yy - top) / (bot - top)
        half = int(R + 4 + k * 14)
        for x in range(CX - half, CX + half):
            u = (x - CX) / half
            L.px(x, yy, G[dith(x, yy, 0.5 + 0.45 * u, 5)])
    # stones: irregular blocks with highlights and dark joints
    yy = top
    row = 0
    while yy < bot:
        h = rnd.randint(5, 7)
        k = (yy - top) / (bot - top)
        half = int(R + 4 + k * 14)
        x = CX - half + (row % 2) * 4
        while x < CX + half:
            w = rnd.randint(9, 15)
            for i in range(w):
                if CX - half <= x + i < CX + half:
                    L.px(x + i, yy, G[4]);
                    if i < w - 1:
                        L.px(x + i, yy + 1, G[0] if (x + i) < CX + half * 0.3 else G[1])
            for j in range(h):
                L.px(x, yy + j, G[4])
                L.px(x + 1, yy + j, G[1] if (x < CX) else G[2])
            x += w
        yy += h; row += 1
    # gate
    gx, gw = CX - 15, 30
    L.rect(gx - 3, top - 2, gw + 6, 4, WOOD[3])
    for yy in range(top + 2, bot):
        for x in range(gx, gx + gw):
            c = WOOD[1] if (x - gx) % 7 else WOOD[3]
            if x == gx + gw // 2:
                c = WOOD[4]
            if (yy - top) % 9 == 4 and (x - gx) % 7 in (2, 4):
                c = '#E2C062'            # iron studs
            L.px(x, yy, c)
    L.rect(gx - 4, top - 6, gw + 8, 4, SLATE[1]); L.rect(gx - 5, top - 7, gw + 10, 1, SLATE[0])
    L.comp(outline=OUT)
    # gravel plaza
    for yy in range(bot, H):
        for x in range(W):
            n = (x * 37 + yy * 91) % 17
            c = '#D9CBA8' if n > 3 else '#C2B28E' if n > 1 else '#EFE4C8'
            px(cv, x, yy, c)
    for x in range(W):
        px(cv, x, bot, '#9A8A6A')


# ----------------------------------------------------------------------------- builders 16x24
SKIN, SKIN_D, BLUSH = '#FFDDBA', '#F2B88E', '#FF9E9A'


def builder(cv, x, feet, kind, flip=False, frame=0):
    """x = centre, feet = row of the soles. kind: hachimaki, kasa, foreman, girl"""
    g = {}

    def p(i, j, c):
        if c:
            g[(i, j)] = c

    def rows(i0, j0, rs, pal):
        for j, r in enumerate(rs):
            for i, ch in enumerate(r):
                if ch in pal:
                    p(i0 + i, j0 + j, pal[ch])

    hair = {'hachimaki': '#2A1830', 'kasa': '#3E2A20', 'foreman': '#6A6A72', 'girl': '#3A2030'}[kind]
    coat = {'hachimaki': ('#3E6FC8', '#2E54A8', '#86A8F0'), 'kasa': ('#8A7A5A', '#6A5A40', '#B0A07A'),
            'foreman': ('#D9504A', '#A8323A', '#FF8A7A'), 'girl': ('#F2A6C0', '#D97A9E', '#FFD0E0')}[kind]
    # head (big, round) rows 0..11
    head = [
        "....hhhhhh....",
        "..hhhhhhhhhh..",
        ".hhhhhhhhhhhh.",
        ".hhhhhhhhhhhh.",
        "hhssssssssshhh",
        "hsssssssssssh.",
        "ssseesssseess.",
        "sssEesssseEss.",
        "sbsssssssssbs.",
        ".sssssmmsssss.",
        "..sssssssss...",
        "....ssssss....",
    ]
    rows(1, 0, head, {'h': hair, 's': SKIN, 'e': '#2A1830', 'E': '#FFFFFF', 'b': BLUSH, 'm': '#C25A5A'})
    if kind == 'hachimaki':
        rows(1, 3, ["wwwwwwwwwwwwww"], {'w': '#FFFFFF'}); p(1, 3, '#E2463C'); p(15, 2, '#FFFFFF'); p(15, 4, '#FFFFFF'); p(16, 5, '#FFFFFF')
    if kind == 'kasa':   # straw hat wider than the head
        rows(-1, -2, ["......kkkk......", "....kKKKKKKk....", "..kKKKKKKKKKKk..", "kKKKKKKKKKKKKKKk", ".kkkkkkkkkkkkkk."],
             {'k': '#B08A3E', 'K': '#E2C068'})
    if kind == 'foreman':   # towel round the head, moustache, a scroll
        rows(1, 2, ["tttttttttttttt", "tTtTtTtTtTtTtt"], {'t': '#FFFFFF', 'T': '#DCE4F2'})
        rows(5, 9, ["mmmmmm"], {'m': '#6A6A72'})
    if kind == 'girl':      # bun with a red kanzashi
        rows(4, -3, ["..hhhh..", ".hhhhhh.", "..hhhh.."], {'h': hair}); p(10, -2, '#F2584A'); p(11, -3, '#F2584A')
    # body rows 12..20: coat with collar
    c0, c1, c2 = coat
    body = [
        "...cccccccc...",
        "..cCcwwwwcccc.",
        ".ccCccwwcccccc",
        ".cCccccccccccd",
        ".sCccccccccccd",
        ".s.oooooooooo.",
        "...cccccccccd.",
        "...cccc.cccd..",
    ]
    rows(1, 12, body, {'c': c0, 'C': c2, 'd': c1, 'w': '#FFFFFF', 's': SKIN, 'o': '#3E2218' if kind != 'girl' else '#F2C84E'})
    if kind in ('hachimaki', 'foreman'):
        p(9, 15, '#FFFFFF'); p(10, 15, '#FFFFFF'); p(9, 16, '#FFFFFF')   # crest on the happi
    # legs & tabi boots
    if frame % 2 == 0:
        rows(4, 20, ["pp..pp", "pp..pp", "kk..kk", "KK..KK"], {'p': '#3B3550', 'k': '#2A1830', 'K': '#4A4060'})
    else:
        rows(4, 20, [".pppp.", "pp..pp", "k....k", "K....K"], {'p': '#3B3550', 'k': '#2A1830', 'K': '#4A4060'})
    # tool
    if kind == 'hachimaki':     # raised hammer
        rows(14, 6, ["kkkk", "kGGk", "kkkk", ".Wk.", ".Wk.", ".Wk.", ".Wk."], {'k': '#3B3550', 'G': '#B9C2D6', 'W': '#C9935A'})
    if kind == 'kasa':          # a brick on the shoulder
        rows(-1, 9, ["rrrrrr", "rRRRRr", "rrrrrr"], {'r': '#86394A', 'R': '#DB7148'})
    if kind == 'foreman':       # rolled plans
        rows(13, 13, ["bbbb", "bBBb", "bbbb"], {'b': '#4F7BD8', 'B': '#F4F0EA'})
    L = Layer(cv)
    for (i, j), c in g.items():
        ii = 15 - i if flip else i
        L.px(x - 8 + ii, feet - 23 + j, c)
    L.comp(outline=OUT)


def scaffold(cv, top, h):
    L = Layer(cv)
    for x in (CX - R - 8, CX + R + 6):
        for y in range(top, top + h):
            L.px(x, y, '#D9B066'); L.px(x + 1, y, '#B08A3E')
            if (y - top) % 12 == 0:      # bamboo node
                L.px(x, y, '#F2D79A'); L.px(x + 1, y, '#E2C068')
            if (y - top) % 24 == 6:      # rope lashing
                for d in range(3):
                    L.px(x - 1, y + d, '#8A5A3E'); L.px(x + 2, y + d, '#6E4430')
    # plank across
    py = top + h - 30
    L.rect(CX + R - 30, py, 40, 3, '#C9935A'); L.rect(CX + R - 30, py + 3, 40, 1, '#8A5A3E')
    L.comp(outline=OUT)
    return py


def main(out):
    cv = Canvas(W, H, '#7EC4EC')
    sky(cv)
    # sun and birds
    L = Layer(cv); L.ellipse(330, 120, 14, 14, '#FFF6D0'); L.comp()
    for i in range(14):
        for j in range(14):
            pass
    for bx, by, f in [(90, 150, 0), (104, 144, 1), (250, 230, 0)]:
        for i, row in enumerate([["k...k", ".k.k.", "..k.."], ["kk.kk", "..k.."]][f]):
            for j, ch in enumerate(row):
                if ch == 'k':
                    px(cv, bx + j, by + i, OUT)
    cloud(cv, 20, 80, 60, 1); cloud(cv, 280, 50, 70, 2); cloud(cv, 230, 180, 46, 3)
    fuji(cv)
    hills(cv, 470, 10, ['#8FCB7A', '#6FB066', '#5A9A58'], 5, 0.03)
    for x, y in [(30, 478), (52, 470), (326, 474), (352, 480), (300, 468)]:
        pine(cv, x, y)
    for x, y, lit in [(12, 500, True), (40, 506, False), (322, 502, True), (350, 508, True)]:
        village_house(cv, x, y, 16, lit)
    hills(cv, 512, 6, ['#A6DA88', '#86C470', '#6FB066'], 7, 0.05)
    # tower: base + two finished storeys + one under construction
    base(cv, GY)
    tops = [GY - FH, GY - 2 * FH - 4]
    for i, t in enumerate(tops):
        storey(cv, t, seed=10 + i)
        ramp(cv, t)
    for i, t in enumerate(tops):
        eave(cv, t)
    for t in tops:
        for lx in (CX - 70, CX - 20, CX + 40, CX + 88):
            lantern(cv, lx, t + 4)
    # storey under construction: lower half laid, upper half faint
    t3 = tops[-1] - FH - 4
    tmp = Canvas(W, H, '#000000'); tmp.a[:] = cv.a
    storey(tmp, t3, seed=20)
    for y in range(t3, t3 + FH):
        for x in range(CX - R - 1, CX + R + 2):
            if y > t3 + 40 or x < CX - 40:
                cv.a[y, x] = tmp.a[y, x]
            else:
                cv.a[y, x] = (cv.a[y, x] * 0.72 + tmp.a[y, x] * 0.28).astype(np.uint8)
    py = scaffold(cv, t3 - 40, FH + 44)
    # builders
    builder(cv, CX - 30, t3 + 39, 'hachimaki')
    builder(cv, CX + 20, t3 + 39, 'kasa', flip=True, frame=1)
    builder(cv, CX + R - 12, py - 1, 'foreman', flip=True)
    builder(cv, 80, H - 8, 'girl')
    builder(cv, CX + 2, tops[0] + 50, 'kasa', frame=1)
    torii(cv, 300, H - 6); stone_lantern(cv, 52, H - 6); stone_lantern(cv, 338, H - 6)
    sakura(cv, 22, H - 4, 1); sakura(cv, 372, H - 6, 2)
    img = __import__('PIL.Image', fromlist=['Image']).fromarray(cv.a)
    img.resize((W * 2, H * 2), 0).save(out)


if __name__ == '__main__':
    main(sys.argv[1])
