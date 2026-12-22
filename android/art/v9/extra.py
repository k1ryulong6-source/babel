"""Pieces the v8 mockup did not have as images: the stone foundation with the tower's door, one stone tier per
finished stage (stacked under the storeys, so the tower keeps growing from stage to stage), and the wooden gate
leaves used for page changes (port of fx8.js gateFor). All at 2 art px per world px (390 wide)."""
import math

import numpy as np

OL = (74, 42, 72)
DK = np.array([74, 40, 84.])
LT = np.array([255, 246, 220.])
WD = ['#FFE0A8', '#F2C27E', '#D9A066', '#B9814E', '#8E5A36', '#6A3E2C']
BRASS = ['#FFF1A8', '#FFD45A', '#E0A436', '#A8702A']
BR = {'ja': ['#F09A6A', '#DB7148', '#B6503F', '#86394A'], 'es': ['#FFE3A6', '#F4C26C', '#D2934A', '#8E5A48'],
      'en': ['#DDE3EA', '#B9C3D0', '#8792A8', '#565E7C']}
# foundation stone per language: light, base, mid, dark
STONE = {'ja': ['#F4EAD8', '#DCCDB4', '#BBA88E', '#8C7666'], 'es': ['#FFF0D2', '#F0D9A8', '#D4B27C', '#9C7656'],
         'en': ['#E8E6EC', '#C9C8D4', '#A4A3B6', '#6E6C84']}


def hx(c):
    if isinstance(c, tuple):
        return c
    return tuple(int(c[i:i + 2], 16) for i in (1, 3, 5))


class Pix:
    def __init__(self, w, h):
        self.a = np.zeros((h, w, 4), np.uint8)
        self.w, self.h = w, h

    def r(self, x, y, w, h, c):
        x0, y0 = max(0, int(round(x))), max(0, int(round(y)))
        x1, y1 = min(self.w, int(round(x + w))), min(self.h, int(round(y + h)))
        if x1 > x0 and y1 > y0:
            self.a[y0:y1, x0:x1, :3] = hx(c)
            self.a[y0:y1, x0:x1, 3] = 255

    def p(self, x, y, c):
        self.r(x, y, 1, 1, c)


def cylinder(a, wl, wr, y0, y1):
    """The same drum shading edges.py puts on the storeys."""
    out = a.astype(float)
    W = wr - wl + 1
    for y in range(y0, y1):
        for x in range(wl, wr + 1):
            p = out[y, x]
            if p[3] == 0:
                continue
            dl, dr = x - wl, wr - x
            t = 0
            if dr < 2: t = .55
            elif dr < 5: t = .36
            elif dr < 9: t = .22 if (dr == 8 and (x + y) % 2) or dr < 8 else .12
            elif dr < 14: t = .1 if dr < 13 or (x + y) % 2 else 0
            if dl < 2: t = max(t, .42)
            elif dl < 4: t = max(t, .24)
            elif dl < 7: t = max(t, .12 if dl < 6 or (x + y) % 2 else 0)
            if t:
                p[:3] += (DK - p[:3]) * t
            u = (x - wl) / W
            if .17 < u < .24 and not t:
                k = .10 if .18 < u < .23 or (x + y) % 2 else 0
                p[:3] += (LT - p[:3]) * k
        for x in (wl, wr):
            if out[y, x, 3] > 0:
                out[y, x, :3] = (90, 52, 80)
    return out.clip(0, 255).astype(np.uint8)


def courses(P, x0, x1, y0, y1, S, seed, h=6, bw=22):
    """Ashlar courses: rows of long stones with light top edge and dark joint."""
    rnd = np.random.RandomState(seed)
    P.r(x0, y0, x1 - x0, y1 - y0, S[3])
    row = 0
    y = y0
    while y < y1:
        off = (row % 2) * (bw // 2)
        x = x0 - off
        while x < x1:
            w = bw + int(rnd.randint(-4, 5))
            a, b = max(x0, x), min(x1, x + w - 1)
            if b > a:
                hh = min(h - 1, y1 - y)
                c = S[1] if rnd.rand() < .75 else S[2]
                P.r(a, y, b - a, hh, c)
                P.r(a, y, b - a, 1, S[0])
                if hh > 2:
                    P.r(a, y + hh - 1, b - a, 1, S[2])
                if rnd.rand() < .35 and b - a > 6:
                    P.p(a + 2 + int(rnd.randint(0, b - a - 4)), y + 2, S[2])
            x += w
        y += h
        row += 1


def base_and_tier(lang):
    S, B = STONE[lang], BR[lang]
    # ---- foundation with the door: 390 x 48 (world 24) ----
    H = 48
    P = Pix(390, H)
    wl, wr = 58, 331
    courses(P, wl, wr + 1, 4, H - 6, S, 7)
    # cornice
    P.r(wl - 3, 0, wr - wl + 7, 4, OL)
    P.r(wl - 2, 1, wr - wl + 5, 2, S[0])
    P.r(wl - 2, 3, wr - wl + 5, 1, S[2])
    # brick frieze in the language's brick
    for x in range(wl + 1, wr, 8):
        P.r(x, 5, 7, 3, B[1]); P.r(x, 5, 7, 1, B[0])
    P.r(wl, 8, wr - wl + 1, 1, S[3])
    # plinth course and steps
    P.r(wl - 2, H - 6, wr - wl + 5, 6, OL)
    P.r(wl - 1, H - 5, wr - wl + 3, 5, S[2])
    P.r(wl - 1, H - 5, wr - wl + 3, 1, S[0])
    # door: arched, wooden planks, brass studs and ring, stone voussoirs
    cx, dw, top, bot = 195, 36, 14, H - 6
    for y in range(top - 4, bot):
        for x in range(cx - dw // 2 - 5, cx + dw // 2 + 5):
            dx = x - cx + .5
            ar = dw / 2 + 5
            yy = y - (top + ar * .55)
            if yy < 0 and dx * dx / (ar * ar) + yy * yy / ((ar * .6) ** 2) > 1:
                continue
            P.p(x, y, OL)
    for y in range(top - 3, bot):
        for x in range(cx - dw // 2 - 4, cx + dw // 2 + 4):
            dx = x - cx + .5
            ar = dw / 2 + 4
            yy = y - (top + ar * .55)
            if yy < 0 and dx * dx / (ar * ar) + yy * yy / ((ar * .6) ** 2) > 1:
                continue
            P.p(x, y, S[0] if (int(math.atan2(yy, dx) * 5) % 2) else S[1])
    for y in range(top, bot):
        for x in range(cx - dw // 2, cx + dw // 2):
            dx = x - cx + .5
            ar = dw / 2
            yy = y - (top + ar * .55)
            if yy < 0 and dx * dx / (ar * ar) + yy * yy / ((ar * .6) ** 2) > 1:
                continue
            i = (x - (cx - dw // 2)) // 6
            c = WD[3] if i % 2 else WD[2]
            if (x - (cx - dw // 2)) % 6 == 0:
                c = WD[4]
            P.p(x, y, c)
    P.r(cx - 1, top + 2, 2, bot - top - 2, OL)              # the two leaves meet
    for yb in (top + 8, bot - 6):
        P.r(cx - dw // 2, yb, dw, 2, WD[4])
        for x in range(cx - dw // 2 + 2, cx + dw // 2 - 1, 5):
            P.p(x, yb, BRASS[1])
    for s in (-1, 1):
        rx = cx + s * 4 - (1 if s < 0 else 0)
        P.r(rx - 1, top + 13, 3, 3, BRASS[3]); P.p(rx, top + 13, BRASS[0])
    P.r(cx - dw // 2 - 8, bot, dw + 16, 3, S[0]); P.r(cx - dw // 2 - 8, bot + 3, dw + 16, 3, S[2])
    P.r(cx - dw // 2 - 8, bot, dw + 16, 1, (255, 255, 255))
    # lanterns either side of the door
    for s in (-1, 1):
        lx = cx + s * (dw // 2 + 13) - 3
        P.r(lx, 16, 7, 10, OL)
        P.r(lx + 1, 17, 5, 8, '#FFD45A'); P.r(lx + 1, 17, 5, 2, '#FFF1A8'); P.r(lx + 1, 23, 5, 2, '#E0A436')
        P.r(lx - 1, 15, 9, 2, OL); P.r(lx + 2, 13, 3, 2, OL)
    # arrow-slit windows
    for wx in (98, 132, 252, 286):
        P.r(wx, 17, 5, 16, OL); P.r(wx + 1, 18, 3, 14, '#3A2A4C'); P.p(wx + 1, 18, '#6A5A88')
    base = cylinder(P.a, wl, wr, 4, H - 6)

    # ---- stage tier: 390 x 24 (world 12) ----
    H = 24
    P = Pix(390, H)
    courses(P, wl, wr + 1, 4, H - 3, S, 19 + len(lang))
    P.r(wl - 3, 0, wr - wl + 7, 4, OL)
    P.r(wl - 2, 1, wr - wl + 5, 2, S[0])
    P.r(wl - 2, 3, wr - wl + 5, 1, S[2])
    # a band of the language's bricks with small arched niches
    for x in range(wl + 6, wr - 8, 18):
        P.r(x, 8, 9, 11, OL)
        P.r(x + 1, 9, 7, 10, B[3])
        P.r(x + 2, 10, 5, 9, '#4A3A5C')
        P.p(x + 1, 9, S[1]); P.p(x + 7, 9, S[1])
        P.r(x + 1, 18, 7, 1, B[1])
    P.r(wl - 1, H - 3, wr - wl + 3, 3, OL)
    P.r(wl, H - 2, wr - wl + 1, 1, S[2])
    tier = cylinder(P.a, wl, wr, 4, H - 3)
    return base, tier


def gate(lang):
    """Port of fx8.js gateFor: the two wooden leaves (390x434 each) that close over the page."""
    B = BR[lang]
    W, H = 390, 434

    def mk(top):
        P = Pix(W, H)
        r = P.r
        seed = [11 if top else 23]

        def rnd():
            seed[0] = (seed[0] * 16807) % 2147483647
            return seed[0] / 2147483647

        r(0, 0, W, H, WD[5])
        px, i = 8, 0
        while px < W - 8:
            w = min(24, W - 8 - px)
            base = WD[3] if i % 3 == 1 else WD[2]
            r(px, 0, w, H, base); r(px, 0, 2, H, WD[1]); r(px + w - 2, 0, 2, H, WD[4])
            for _ in range(9):
                gy = int(rnd() * H); gl = 10 + int(rnd() * 40); gx = px + 4 + int(rnd() * (w - 9))
                r(gx, gy, 1, gl, WD[4] if i % 3 == 1 else WD[3])
                r(gx + 1, gy + 2, 1, gl - 4, WD[1] if base == WD[2] else WD[2])
            if rnd() < .6:
                kx = px + 6 + int(rnd() * (w - 14)); ky = 20 + int(rnd() * (H - 80))
                r(kx, ky, 5, 4, WD[4]); r(kx + 1, ky + 1, 3, 2, WD[5]); r(kx, ky - 1, 5, 1, WD[1])
            px += 26; i += 1
        for sx in (0, W - 12):
            r(sx, 0, 12, H, WD[3]); r(sx + 2, 0, 2, H, WD[1]); r(sx + 9, 0, 2, H, WD[4])
            r(11 if sx == 0 else sx, 0, 1, H, OL)
            for y in range(24, H - 30, 46):
                r(sx + 4, y, 4, 4, BRASS[3]); r(sx + 4, y, 3, 3, BRASS[1]); r(sx + 4, y, 1, 1, BRASS[0])
        rails = [70, 250] if top else [150, 330]
        for ry in rails:
            r(8, ry, W - 16, 24, WD[3]); r(8, ry, W - 16, 2, WD[1]); r(8, ry + 21, W - 16, 3, WD[4])
            r(8, ry + 24, W - 16, 2, '#6A3E44')
            for bx in range(20, W - 16, 26):
                r(bx, ry + 9, 5, 5, BRASS[3]); r(bx, ry + 9, 4, 4, BRASS[2]); r(bx, ry + 9, 2, 2, BRASS[0])
        y0, y1, dx = rails[0] + 24, rails[1], W - 40
        n = int(dx * 1.2)
        for k in range(n + 1):
            t = k / n
            X, Y = 20 + dx * t, y1 - (y1 - y0) * t
            r(int(X), int(Y) - 10, 3, 20, WD[3]); r(int(X), int(Y) - 10, 3, 2, WD[1]); r(int(X), int(Y) + 8, 3, 2, WD[4])
        for hy in rails:
            for hx_ in (12, W - 12 - 96):
                r(hx_, hy + 6, 96, 12, BRASS[3]); r(hx_, hy + 6, 96, 10, BRASS[2]); r(hx_, hy + 6, 96, 2, BRASS[0])
                r(hx_, hy + 15, 96, 1, BRASS[3])
                for k in range(10, 96, 22):
                    r(hx_ + k, hy + 9, 4, 4, BRASS[3]); r(hx_ + k, hy + 9, 2, 2, BRASS[0])
        lip = (H - 50, H) if top else (0, 40)
        r(0, lip[0], W, lip[1] - lip[0], '#F4E2C0')
        cy, row = lip[0] + 2, 0
        while cy < lip[1] - 2:
            bx = -((row % 2) * 18)
            while bx < W:
                bw, bh = 34, 14
                X = max(0, bx); w = min(bx + bw, W) - X
                if w > 0:
                    r(X, cy, w, bh, B[1]); r(X, cy, w, 2, B[0]); r(X, cy + bh - 3, w, 3, B[2]); r(X + w - 2, cy + 2, 2, bh - 5, B[2])
                    if (bx // 36) % 3 == row % 2:
                        r(X + 6, cy + 5, 3, 2, B[2]); r(X + w - 12, cy + 8, 2, 1, B[0])
                bx += 36
            cy += 16; row += 1
        r(0, lip[0] - 3 if top else lip[1], W, 3, OL)
        if top:
            r(0, H - 3, W, 3, OL)
        else:
            r(0, 0, W, 2, OL)
        mcx, mcy, R = 195, (H if top else 12), 46
        for y in range(-R, R + 1):
            for xx in range(-R, R + 1):
                d = math.hypot(xx, y)
                if d > R:
                    continue
                Y = mcy + y
                if (Y >= H) if top else (Y < 12):
                    continue
                if d > R - 3: col = OL
                elif d > R - 8: col = BRASS[0] if xx + y < -10 else BRASS[3] if xx + y > 20 else BRASS[1]
                elif d > R - 11: col = BRASS[3]
                else: col = BRASS[1] if xx + y < -14 else BRASS[3] if xx + y > 24 else BRASS[2]
                if R - 16 < d < R - 14:
                    col = BRASS[3]
                r(mcx + xx, Y, 1, 1, col)
        for a in range(12):
            an = a / 12 * math.pi * 2
            X, Y = round(mcx + math.cos(an) * (R - 5)), round(mcy + math.sin(an) * (R - 5))
            if (Y < H - 2) if top else (Y > 14):
                r(X - 1, Y - 1, 3, 3, BRASS[3]); r(X - 1, Y - 1, 2, 2, BRASS[0])
        if top:
            tx, ty = mcx, H - 8
            for j in range(5):
                w = 26 - j * 4; y = ty - 6 - j * 6
                r(tx - w / 2, y, w, 5, BRASS[3]); r(tx - w / 2 + 1, y, w - 2, 1, BRASS[0])
        return P.a

    return mk(True), mk(False)
