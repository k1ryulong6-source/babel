"""Rooms of their own for the pages that are not the tower (v0.6): the brick kiln shed (words page) and the archive
room (dictionary). Same pixel grid as the home scene (390 art px wide = 195 world px), same outline colour and wood
ramps, graded by dusk.grade afterwards so the light matches the sunset outside.

    python3 rooms.py [outdir]
"""
import math
import os
import sys

import numpy as np
from PIL import Image

sys.path.insert(0, os.path.dirname(__file__))
from extra import Pix, hx, OL, WD, BRASS, BR, STONE  # noqa: E402
from dusk import grade  # noqa: E402

B4 = np.array([[0, 8, 2, 10], [12, 4, 14, 6], [3, 11, 1, 9], [15, 7, 13, 5]]) / 16.0
FIRE = ['#FFF8D8', '#FFE88A', '#FFC24E', '#F78A36', '#D8542E', '#8E2E2E']
CLAY = ['#FBE6BE', '#EDCB94', '#D3A86E', '#A87C52', '#74523C']
# dark timber of an interior wall (lighter to darker)
DW = ['#9A6448', '#84523A', '#6E4230', '#5A3428', '#462820', '#341C1C']
SKYW = ['#4A4A94', '#6E5CA8', '#9A6CB0', '#C87CAA', '#EC98A0', '#FFC09A']
INK = '#2A1A2E'


class Canvas:
    """Pix with a seeded random and a few drawing helpers."""

    def __init__(self, w, h, seed=1):
        self.P = Pix(w, h)
        self.w, self.h = w, h
        self.rnd = np.random.RandomState(seed)

    def r(self, x, y, w, h, c):
        self.P.r(x, y, w, h, c)

    def p(self, x, y, c):
        self.P.r(x, y, 1, 1, c)

    def box(self, x, y, w, h, fill, light=None, dark=None, out=OL):
        """Outlined box with a lit top/left edge and a dark bottom/right edge."""
        self.r(x, y, w, h, out)
        self.r(x + 1, y + 1, w - 2, h - 2, fill)
        if light:
            self.r(x + 1, y + 1, w - 2, 1, light)
        if dark:
            self.r(x + 1, y + h - 2, w - 2, 1, dark)

    def dith(self, x, y, w, h, c0, c1, t):
        """Fill with c0, ordered-dither c1 over it at density t (0..1)."""
        for yy in range(int(y), int(y + h)):
            for xx in range(int(x), int(x + w)):
                self.p(xx, yy, c1 if B4[yy % 4][xx % 4] < t else c0)

    def planks_v(self, x0, y0, x1, y1, ramp, pw=14):
        """Vertical board wall with grain and knots."""
        x, i = x0, 0
        while x < x1:
            w = min(pw + int(self.rnd.randint(-2, 3)), x1 - x)
            base = ramp[1] if i % 3 == 1 else ramp[2]
            self.r(x, y0, w, y1 - y0, base)
            self.r(x, y0, 1, y1 - y0, ramp[0])
            self.r(x + w - 1, y0, 1, y1 - y0, ramp[4])
            for _ in range(max(1, (y1 - y0) // 40)):
                gx = x + 3 + int(self.rnd.randint(0, max(1, w - 6)))
                gy = y0 + int(self.rnd.randint(0, max(1, y1 - y0 - 20)))
                gl = 8 + int(self.rnd.randint(0, 24))
                self.r(gx, gy, 1, gl, ramp[3])
            if self.rnd.rand() < .35 and w > 8:
                kx = x + 3 + int(self.rnd.randint(0, w - 7)); ky = y0 + 6 + int(self.rnd.randint(0, max(1, y1 - y0 - 14)))
                self.r(kx, ky, 3, 2, ramp[4]); self.p(kx + 1, ky - 1, ramp[0])
            x += w
            i += 1

    def planks_h(self, x0, y0, x1, y1, ramp, ph=10):
        y, i = y0, 0
        while y < y1:
            h = min(ph, y1 - y)
            base = ramp[1] if i % 2 else ramp[2]
            self.r(x0, y, x1 - x0, h, base)
            self.r(x0, y, x1 - x0, 1, ramp[0])
            self.r(x0, y + h - 1, x1 - x0, 1, ramp[4])
            off = int(self.rnd.randint(0, 80))
            for jx in range(x0 - off, x1, 96 + int(self.rnd.randint(-10, 20))):
                if jx > x0:
                    self.r(jx, y, 1, h, ramp[4]); self.r(jx + 1, y + 1, 1, h - 2, ramp[0])
            for _ in range((x1 - x0) // 50):
                gx = x0 + int(self.rnd.randint(0, x1 - x0 - 20)); gy = y + 2 + int(self.rnd.randint(0, max(1, h - 4)))
                self.r(gx, gy, 10 + int(self.rnd.randint(0, 20)), 1, ramp[3])
            y += h
            i += 1

    def bricks(self, x0, y0, x1, y1, B, bw=12, bh=6, mortar=None, seed=0):
        """Running-bond brick fill (B = light, base, mid, dark)."""
        rnd = np.random.RandomState(seed)
        self.r(x0, y0, x1 - x0, y1 - y0, mortar or B[3])
        row, y = 0, y0
        while y < y1:
            x = x0 - (row % 2) * (bw // 2)
            while x < x1:
                a, b = max(x0, x), min(x1, x + bw - 1)
                hh = min(bh - 1, y1 - y)
                if b > a and hh > 0:
                    c = B[1] if rnd.rand() < .7 else (B[2] if rnd.rand() < .6 else B[0])
                    self.r(a, y, b - a, hh, c)
                    self.r(a, y, b - a, 1, B[0])
                    if hh > 2:
                        self.r(a, y + hh - 1, b - a, 1, B[2])
                x += bw
            y += bh
            row += 1

    def disc(self, cx, cy, rx, ry, c, top=None):
        for y in range(int(cy - ry), int(cy + ry) + 1):
            for x in range(int(cx - rx), int(cx + rx) + 1):
                if ((x - cx + .5) / rx) ** 2 + ((y - cy + .5) / ry) ** 2 <= 1 and (top is None or y < top):
                    self.p(x, y, c)


def glow(a, cx, cy, rad, col, k=.55):
    """Warm light pool: blends lit pixels toward col with a soft, dithered falloff."""
    H, W = a.shape[:2]
    out = a.astype(float)
    c = np.array(hx(col), float)
    for y in range(max(0, int(cy - rad)), min(H, int(cy + rad))):
        for x in range(max(0, int(cx - rad)), min(W, int(cx + rad))):
            if out[y, x, 3] == 0:
                continue
            d = math.hypot((x - cx) / rad, (y - cy) / (rad * .8))
            if d >= 1:
                continue
            t = (1 - d) ** 1.8 * k
            t = round(t * 12 + (B4[y % 4][x % 4] - .5) * .9) / 12
            if t > 0:
                out[y, x, :3] += (c - out[y, x, :3]) * min(t, k)
    return out.clip(0, 255).astype(np.uint8)


def shade(a, k=.35, top=0):
    """Darker corners (the room is lit from the fire and the window, not evenly)."""
    H, W = a.shape[:2]
    out = a.astype(float)
    dk = np.array([40, 22, 46.])
    for y in range(top, H):
        for x in range(W):
            dx = abs(x - W / 2) / (W / 2)
            t = (max(0, dx - .5) / .5) ** 1.5 * k
            t = round(t * 12 + (B4[y % 4][x % 4] - .5) * .9) / 12
            if t > 0:
                out[y, x, :3] += (dk - out[y, x, :3]) * t
    return out.clip(0, 255).astype(np.uint8)


# --------------------------------------------------------------------------------------------- kiln shed
def roof(S, W, y0, depth=70):
    """Trusses and rafters under the roof of a shed."""
    S.r(0, 0, W, y0 + depth, DW[5])
    S.planks_h(0, 0, W, y0 + depth, [DW[3], DW[4], DW[4], DW[5], INK], ph=8)
    # a tie beam and two rafters meeting in the middle
    for s in (-1, 1):
        for k in range(0, W // 2 + 10):
            x = W // 2 + s * k
            y = y0 - 8 + int(k * .32)
            S.r(x, y, 1, 9, OL); S.r(x, y + 1, 1, 7, WD[3]); S.p(x, y + 1, WD[1]); S.p(x, y + 6, WD[4])
    S.box(-2, y0 + depth - 14, W + 4, 14, WD[3], WD[1], WD[4])
    for x in range(14, W, 52):
        S.box(x, y0 + depth - 12, 8, 10, WD[2], WD[0], WD[4])            # beam ends
        S.p(x + 3, y0 + depth - 8, BRASS[2])
    S.box(W // 2 - 4, y0 - 6, 8, depth - 6, WD[3], WD[1], WD[4])        # king post


def lantern(S, x, y, lit='#FFD45A'):
    S.r(x + 3, y - 10, 1, 10, OL)
    S.box(x, y, 8, 11, lit, '#FFF1A8', '#E0A436')
    S.r(x - 1, y - 1, 10, 2, OL); S.r(x - 1, y + 10, 10, 2, OL)
    S.r(x + 2, y + 3, 4, 1, '#FFF8D8')


def window(S, x, y, w, h, star=True):
    """A small window onto the dusk sky, with a cross bar."""
    S.box(x - 3, y - 3, w + 6, h + 6, WD[2], WD[0], WD[4])
    for yy in range(h):
        i = min(len(SKYW) - 1, int((yy + B4[yy % 4][0] * 2) / h * len(SKYW)))
        S.r(x, y + yy, w, 1, SKYW[i])
    if star:
        S.p(x + 4, y + 4, '#FFF1C0'); S.p(x + w - 6, y + 7, '#FFE0C0')
    S.r(x + w // 2 - 1, y, 2, h, WD[3]); S.r(x, y + h // 2 - 1, w, 2, WD[3])
    S.r(x - 4, y + h + 2, w + 8, 3, WD[1]); S.r(x - 4, y + h + 5, w + 8, 1, OL)


def raw_brick(S, x, y, w=12, h=6, c=CLAY):
    S.r(x, y, w, h, OL)
    S.r(x + 1, y + 1, w - 2, h - 2, c[1]); S.r(x + 1, y + 1, w - 2, 1, c[0]); S.r(x + 1, y + h - 2, w - 2, 1, c[2])


def fired_brick(S, x, y, B, w=12, h=6, crack=False):
    S.r(x, y, w, h, OL)
    S.r(x + 1, y + 1, w - 2, h - 2, B[1]); S.r(x + 1, y + 1, w - 2, 1, B[0]); S.r(x + 1, y + h - 2, w - 2, 1, B[2])
    if crack:
        cx = x + w // 2
        S.p(cx, y + 1, INK); S.p(cx - 1, y + 2, INK); S.p(cx, y + 3, INK); S.p(cx + 1, y + 4, INK)


def kiln(lang='ja', W=390, H=1200):
    B = BR[lang]
    St = STONE[lang]
    S = Canvas(W, H, seed=5)
    FL = 452                                   # floor line
    # back wall: dark boards, with a stone footing
    S.planks_v(0, 60, W, FL, DW, pw=15)
    S.r(0, FL - 16, W, 16, St[3]); S.bricks(0, FL - 15, W, FL, St, bw=20, bh=5, seed=3)
    roof(S, W, 22, 62)
    # windows either side of the kiln
    window(S, 26, 120, 40, 30)
    window(S, W - 66, 120, 40, 30)
    # ---------------- floor: packed earth with flagstones, lit by the fire
    for y in range(FL, H):
        S.r(0, y, W, 1, '#8E6A54' if (y - FL) < 3 else '#A27A5E')
    rnd = np.random.RandomState(9)
    y, row = FL + 4, 0
    while y < H:
        h = 9 + row * 2
        x = -int(rnd.randint(0, 30))
        while x < W:
            w = 26 + int(rnd.randint(0, 22)) + row * 3
            S.r(x + 1, y, w - 2, h - 2, '#B48A6A'); S.r(x + 1, y, w - 2, 1, '#C8A080'); S.r(x + 1, y + h - 3, w - 2, 1, '#94705A')
            x += w
        y += h
        row += 1
    S.r(0, FL, W, 1, OL)
    # ---------------- the kiln: a domed brick oven with an arched fire mouth and a chimney through the roof
    kx0, kx1, ktop, kbase = 92, 298, 214, FL + 6
    cx = (kx0 + kx1) // 2
    # chimney
    S.box(cx - 14, 0, 28, ktop + 6, B[1])
    S.bricks(cx - 13, 0, cx + 13, ktop + 5, B, bw=10, bh=5, seed=8)
    S.r(cx - 14, 0, 1, ktop + 6, OL); S.r(cx + 13, 0, 1, ktop + 6, OL)
    S.box(cx - 18, 96, 36, 8, St[1], St[0], St[2])                       # chimney collar
    # dome: rows of bricks following an ellipse
    rx, ry = (kx1 - kx0) / 2, 150
    dcy = ktop + ry
    for y in range(ktop - 1, kbase):
        if y < dcy:
            half = rx * math.sqrt(max(0, 1 - ((y - dcy) / ry) ** 2))
        else:
            half = rx
        S.r(cx - half - 1, y, 2 * half + 2, 1, OL)
    for y in range(ktop, kbase - 1):
        half = (rx * math.sqrt(max(0, 1 - ((y - dcy) / ry) ** 2)) if y < dcy else rx) - 1
        if half <= 0:
            continue
        row = (y - ktop) // 6
        yy = (y - ktop) % 6
        for x in range(int(cx - half), int(cx + half) + 1):
            k = (x - cx + (row % 2) * 6 + 600) % 12
            c = B[1]
            if yy == 5 or k == 11:
                c = B[3]
            elif yy == 0:
                c = B[0]
            elif yy == 4:
                c = B[2]
            # a few odd bricks
            if yy not in (0, 5) and k != 11 and ((x - cx + (row % 2) * 6 + 600) // 12 * 7 + row * 3) % 11 == 0:
                c = B[2] if yy != 4 else B[3]
            S.p(x, y, c)
    # drum shading on the dome (darker toward the sides)
    a = S.P.a
    for y in range(ktop, kbase):
        for x in range(kx0, kx1 + 1):
            half = (rx * math.sqrt(max(0, 1 - ((y - dcy) / ry) ** 2)) if y < dcy else rx) - 1
            if a[y, x, 3] == 0 or tuple(a[y, x, :3]) == OL or abs(x - cx) > half:
                continue
            d = abs(x - cx) / rx
            t = .45 * max(0, d - .55) / .45
            if B4[y % 4][x % 4] < (t * 3) % 1:
                t += .12
            a[y, x, :3] = (a[y, x, :3] * (1 - t) + np.array([60, 30, 50]) * t).astype(np.uint8)
    # stone plinth and buttress band
    S.box(kx0 - 10, kbase - 26, kx1 - kx0 + 20, 26, St[1], St[0], St[2])
    S.bricks(kx0 - 9, kbase - 24, kx1 + 10, kbase - 1, St, bw=22, bh=6, seed=11)
    S.r(kx0 - 10, kbase - 26, kx1 - kx0 + 20, 1, OL)
    # fire mouth: stone voussoir arch, glowing interior with dithered flames
    mw, mh = 74, 70
    mx0, my1 = cx - mw // 2, kbase - 18
    my0 = my1 - mh
    acy = my0 + mw // 2
    for y in range(my0 - 9, my1 + 1):
        for x in range(mx0 - 9, mx0 + mw + 9):
            dx = x - cx + .5
            R = mw / 2 + 9
            if y < acy and dx * dx + (y - acy) ** 2 > R * R:
                continue
            S.p(x, y, OL)
    for y in range(my0 - 8, my1 + 1):
        for x in range(mx0 - 8, mx0 + mw + 8):
            dx = x - cx + .5
            R = mw / 2 + 8
            if y < acy and dx * dx + (y - acy) ** 2 > R * R:
                continue
            ang = math.atan2(y - acy, dx)
            seg = int((ang + math.pi) / math.pi * 9) if y < acy else (y // 6)
            S.p(x, y, St[0] if seg % 2 else St[1])
            if y < acy and abs(dx * dx + (y - acy) ** 2 - (R - 1) ** 2) < R:
                S.p(x, y, St[0])
    for y in range(my0, my1):
        for x in range(mx0, mx0 + mw):
            dx = x - cx + .5
            R = mw / 2
            if y < acy and dx * dx + (y - acy) ** 2 > R * R:
                continue
            if y < acy and dx * dx + (y - acy) ** 2 > (R - 1) ** 2:
                S.p(x, y, OL); continue
            # interior: dark top, glow at the bottom, flame tongues
            v = (y - my0) / mh
            fl = 0.5 + 0.5 * math.sin(x * .45) * math.cos(x * .21 + 1)
            heat = v * 1.25 + fl * .35 - .25
            i = 5 - int(min(5, max(0, heat * 5 + B4[y % 4][x % 4] - .5)))
            S.p(x, y, FIRE[i])
    S.r(mx0, my1 - 1, mw, 1, OL)
    # logs in the fire
    for lx, ly in ((cx - 24, my1 - 9), (cx + 2, my1 - 8), (cx - 10, my1 - 13)):
        S.box(lx, ly, 22, 6, '#6A3E2C', '#8E5A36', '#3A2028')
        S.r(lx + 20, ly + 1, 1, 4, '#FFC24E')
    # iron door leaning beside the mouth
    S.box(mx0 + mw + 12, my1 - 40, 20, 40, '#5E5A74', '#8A88A0', '#3A3850')
    for yy in (my1 - 34, my1 - 12):
        S.r(mx0 + mw + 13, yy, 18, 2, '#3A3850')
    S.r(mx0 + mw + 18, my1 - 24, 6, 4, OL); S.r(mx0 + mw + 19, my1 - 23, 4, 2, BRASS[1])
    # ---------------- drying rack of raw (clay) bricks on the left: today's new words wait here
    rx0, rx1 = 8, 96
    for py in (232, 292, 352, 412):
        S.box(rx0, py, rx1 - rx0, 6, WD[2], WD[0], WD[4])
    for px in (rx0, rx1 - 6):
        S.box(px, 222, 6, FL - 222, WD[3], WD[1], WD[4])
    rnd = np.random.RandomState(4)
    for py in (232, 292, 352, 412):
        x = rx0 + 8
        while x < rx1 - 20:
            n = 1 + int(rnd.randint(0, 4))
            for k in range(n):
                raw_brick(S, x, py - 7 - k * 6, 12, 7)
            x += 14 + int(rnd.randint(0, 3))
    # ---------------- right: a stack of fired bricks and a barrow of cracked ones (to repair)
    sx0 = W - 92
    for row in range(8):
        y = FL - 8 - row * 7
        off = (row % 2) * 7
        for k in range(5 - (row // 3)):
            fired_brick(S, sx0 + off + k * 15 + row * 2, y, B, 15, 7)
    # barrow
    bx, by = W - 120, FL + 28
    S.box(bx, by - 26, 66, 22, WD[2], WD[0], WD[4])
    for k in range(5):
        fired_brick(S, bx + 3 + k * 12, by - 33 - (k % 2) * 2, B, 13, 7, crack=k % 2 == 0)
        if k < 4:
            fired_brick(S, bx + 9 + k * 12, by - 39 - (k % 2), B, 13, 7, crack=k == 1)
    S.disc(bx + 14, by + 2, 8, 8, OL); S.disc(bx + 14, by + 2, 6, 6, '#5E5A74'); S.disc(bx + 14, by + 2, 2, 2, '#BDB8D0')
    S.box(bx + 62, by - 12, 26, 4, WD[3], WD[1], WD[4])                  # handles
    S.box(bx + 46, by - 6, 4, 14, WD[3], WD[1], WD[4])
    # brick-mould table (front left) with a slab of clay and a mould
    tx, ty = 18, FL + 56
    S.box(tx, ty, 120, 10, WD[2], WD[0], WD[4])
    S.box(tx + 6, ty + 10, 8, 36, WD[3], WD[1], WD[4]); S.box(tx + 104, ty + 10, 8, 36, WD[3], WD[1], WD[4])
    S.box(tx + 10, ty - 12, 44, 12, CLAY[1], CLAY[0], CLAY[2])
    S.box(tx + 62, ty - 10, 34, 10, WD[1], WD[0], WD[3]); S.r(tx + 66, ty - 8, 26, 6, OL)
    raw_brick(S, tx + 67, ty - 8, 24, 6)
    S.box(tx + 100, ty - 8, 12, 8, '#5E5A74', '#8A88A0', '#3A3850')        # water bucket
    # tools on the wall
    lantern(S, 72, 74); lantern(S, W - 80, 74)
    a = glow(S.P.a, cx, my1 - 20, 190, '#FFB25A', .38)
    a = shade(a, .45, top=0)
    return grade(a), dict(mouth=(cx, my1 - mh // 2), floor=FL)


# --------------------------------------------------------------------------------------------- archive room
BOOKS = ['#C8504A', '#E08A3A', '#4F7BD8', '#4FA85A', '#8A5AC8', '#D9B04A', '#6E8AA8', '#B86A8A', '#5E9E9A']


def shelf_books(S, x0, x1, y, h, rnd, lang):
    """One shelf: books (and for ja, scrolls in a rack) standing with a few lying on their side."""
    x = x0
    while x < x1 - 3:
        k = rnd.rand()
        if k < .12 and x1 - x > 20:                       # a little pile lying flat
            for j in range(3):
                c = BOOKS[int(rnd.randint(0, len(BOOKS)))]
                ww = 16 - j * 2
                S.box(x + j, y - 4 - j * 4, ww, 5, c)
            x += 18
            continue
        if k < .2 and lang == 'ja':                       # rolled scrolls seen end-on
            for j in range(3):
                S.disc(x + 3 + j * 6, y - 4, 3, 3, OL); S.disc(x + 3 + j * 6, y - 4, 2, 2, '#F4E6C8'); S.p(x + 3 + j * 6, y - 4, '#B48A6A')
                S.disc(x + 6 + j * 6, y - 10, 3, 3, OL); S.disc(x + 6 + j * 6, y - 10, 2, 2, '#F4E6C8'); S.p(x + 6 + j * 6, y - 10, '#B48A6A')
            x += 21
            continue
        bw = 4 + int(rnd.randint(0, 4))
        bh = h - 2 - int(rnd.randint(0, 8))
        c = BOOKS[int(rnd.randint(0, len(BOOKS)))]
        S.r(x, y - bh, bw, bh, OL)
        S.r(x + 1, y - bh + 1, bw - 2, bh - 1, c)
        cc = hx(c)
        lt = tuple(min(255, int(v * 1.25 + 20)) for v in cc)
        dk = tuple(int(v * .7) for v in cc)
        S.r(x + 1, y - bh + 1, 1, bh - 1, lt)
        S.r(x + 1, y - bh + 4, bw - 2, 1, '#F4D88A'); S.r(x + 1, y - 5, bw - 2, 1, '#F4D88A')
        if bw > 5:
            S.r(x + bw - 2, y - bh + 1, 1, bh - 1, dk)
        if rnd.rand() < .25:                              # a leaning one
            x += 1
        x += bw


def archive(lang='ja', W=390, H=300):
    St = STONE[lang]
    S = Canvas(W, H, seed=21)
    # back wall: plaster with timber frame (ja) — shelves fill most of it
    S.r(0, 0, W, H, '#E8D2B0')
    S.dith(0, 0, W, H, '#E8D2B0', '#DCC4A0', .3)
    roof(S, W, 6, 40)
    # round window onto the dusk, with a pine branch (centre)
    cx, cy, R0 = W // 2, 118, 38
    S.disc(cx, cy, R0 + 5, R0 + 5, OL); S.disc(cx, cy, R0 + 4, R0 + 4, WD[2]); S.disc(cx, cy, R0 + 1, R0 + 1, OL)
    for y in range(cy - R0, cy + R0 + 1):
        for x in range(cx - R0, cx + R0 + 1):
            if (x - cx + .5) ** 2 + (y - cy + .5) ** 2 <= R0 * R0:
                v = (y - (cy - R0)) / (2 * R0)
                i = min(len(SKYW) - 1, int(v * len(SKYW) + B4[y % 4][x % 4] - .5))
                S.p(x, y, SKYW[max(0, i)])
    # far tower silhouette and sun in the window
    S.disc(cx + 14, cy + 14, 9, 9, '#FFE29A'); S.disc(cx + 14, cy + 14, 7, 7, '#FFF4C8')
    for k, (w, h) in enumerate([(22, 10), (18, 10), (14, 10), (10, 10)]):
        S.r(cx - 16 - w // 2, cy + 30 - k * 10, w, 10, '#5A4A7A'); S.r(cx - 16 - w // 2, cy + 30 - k * 10, w, 1, '#7A6A9A')
    S.r(cx - R0, cy + 22, 2 * R0, 2, '#5A4A7A')
    # shoji lattice over the window's lower half
    for x in range(cx - R0, cx + R0 + 1, 12):
        for y in range(cy + 4, cy + R0 + 1):
            if (x - cx + .5) ** 2 + (y - cy + .5) ** 2 <= R0 * R0:
                S.p(x, y, WD[3])
    for y in range(cy + 4, cy + R0, 12):
        for x in range(cx - R0, cx + R0):
            if (x - cx + .5) ** 2 + (y - cy + .5) ** 2 <= R0 * R0:
                S.p(x, y, WD[3])
    # pine branch across the window
    for k in range(40):
        x = cx - 44 + k * 2; y = cy - 26 + int(math.sin(k * .25) * 3)
        S.r(x, y, 2, 2, WD[4])
        if k % 5 == 0:
            for j in range(-3, 4):
                S.p(x + j, y - 3 + abs(j), '#4E7A4A'); S.p(x + j, y - 2 + abs(j), '#3A5E3E'); S.p(x + j, y - 4 + abs(j), '#6E9A5A')
    # tall shelves left and right
    rnd = np.random.RandomState(31)
    for (x0, x1) in ((0, 128), (W - 128, W)):
        S.box(x0 - 2, 44, x1 - x0 + 4, H - 44, DW[2], DW[1], DW[4])
        S.r(x0 + 4, 50, x1 - x0 - 8, H - 50, DW[5])
        for sy in range(84, H - 10, 44):
            shelf_books(S, x0 + 6, x1 - 6, sy, 36, rnd, lang)
            S.box(x0 + 2, sy, x1 - x0 - 4, 6, WD[2], WD[0], WD[4])
        for px in (x0 + 2, x1 - 8):
            S.box(px, 44, 6, H - 44, WD[3], WD[1], WD[4])
    # a ladder leaning on the left shelf
    for k in range(H - 70):
        y = 70 + k
        x = 104 + int(k * .12)
        S.r(x, y, 3, 1, WD[1]); S.r(x + 20, y, 3, 1, WD[1]); S.p(x, y, OL); S.p(x + 22, y, OL)
        if k % 18 == 0:
            S.r(x + 2, y, 19, 3, WD[2]); S.r(x + 2, y, 19, 1, WD[0])
    # a hanging paper lantern
    lx, ly = cx - 2, 58
    S.r(lx + 1, 40, 1, 18, OL)
    S.disc(lx + 1, ly + 12, 11, 13, OL); S.disc(lx + 1, ly + 12, 10, 12, '#FFE6A8')
    for yy in range(ly + 3, ly + 24, 4):
        S.r(lx - 8, yy, 19, 1, '#F4C470')
    S.r(lx - 5, ly - 1, 13, 3, OL); S.r(lx - 5, ly + 23, 13, 3, OL)
    S.r(lx - 4, ly + 9, 3, 6, '#FFF6D0')
    # the card-catalogue chest under the window: rows of little drawers with brass pulls and paper labels
    cx0, cy0 = cx - 46, 192
    S.box(cx0 - 4, cy0 - 6, 100, 8, WD[2], WD[0], WD[4])
    S.box(cx0, cy0, 92, H - cy0, DW[1], DW[0], DW[3])
    for row in range(5):
        for col in range(4):
            dx, dy = cx0 + 4 + col * 21, cy0 + 5 + row * 21
            if dy + 18 > H:
                continue
            S.box(dx, dy, 20, 18, WD[2], WD[0], WD[4])
            S.r(dx + 5, dy + 4, 10, 5, '#F4E6C8'); S.r(dx + 5, dy + 4, 10, 1, '#FFF6E0')
            S.r(dx + 7, dy + 6, 6, 1, '#B48A6A')
            S.r(dx + 8, dy + 11, 4, 3, BRASS[3]); S.r(dx + 8, dy + 11, 3, 2, BRASS[1])
    # one drawer pulled out a little
    S.box(cx0 + 46, cy0 + 47, 20, 22, WD[1], WD[0], WD[4])
    S.r(cx0 + 48, cy0 + 47, 16, 4, '#FFF6E0'); S.r(cx0 + 50, cy0 + 46, 2, 2, '#FFF6E0'); S.r(cx0 + 56, cy0 + 45, 2, 3, '#FFF6E0')
    # the front edge of the long reading desk the index cards lie on (desk() continues it downward)
    S.r(0, H - 16, W, 16, OL)
    S.r(0, H - 15, W, 10, '#C4885A'); S.r(0, H - 15, W, 2, '#E8B07A'); S.r(0, H - 6, W, 5, '#9C6640'); S.r(0, H - 2, W, 2, '#7E5034')
    for x in range(10, W, 64):
        S.r(x, H - 11, 4, 3, BRASS[3]); S.r(x, H - 11, 3, 2, BRASS[1])
    a = glow(S.P.a, lx, ly + 12, 140, '#FFD48A', .35)
    a = shade(a, .4)
    return grade(a)


def desk(W=390, H=120):
    """Tileable desk top (vertically): wide planks seen from above."""
    S = Canvas(W, H, seed=41)
    ramp = ['#C4885A', '#AE7448', '#9C6640', '#7E5034', '#5E3A28']
    S.planks_h(0, 0, W, H, ramp, ph=30)
    a = shade(S.P.a, .35)
    return grade(a)


def main():
    out = sys.argv[1] if len(sys.argv) > 1 else os.path.join(os.path.dirname(os.path.abspath(__file__)), '..', '..', 'app', 'src', 'main', 'res', 'drawable-nodpi')
    for lang in ('ja', 'es', 'en'):
        k, info = kiln(lang)
        Image.fromarray(k).save(os.path.join(out, f'r_kiln_{lang}.png'), optimize=True)
        Image.fromarray(archive(lang)).save(os.path.join(out, f'r_archive_{lang}.png'), optimize=True)
    Image.fromarray(desk()).save(os.path.join(out, 'r_desk.png'), optimize=True)
    print(info)


if __name__ == '__main__':
    main()
