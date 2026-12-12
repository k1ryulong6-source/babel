"""Buildings that stand where the tower stands, for the pages that have a place of their own (v0.6): the brick kiln
(words page) and the archive (dictionary). Drawn like the tower's base and tiers in extra.py (same outline colour,
stone and brick ramps per language, drum shading), on a transparent 390-wide sheet whose bottom row is the ground
line (world y G + 8, like the base under the door), and dusk-graded like the rest of the scene.

    python3 places.py [outdir]
"""
import math
import os
import sys

import numpy as np
from PIL import Image

sys.path.insert(0, os.path.dirname(__file__))
from extra import Pix, hx, OL, WD, BRASS, BR, STONE, courses  # noqa: E402
from dusk import grade  # noqa: E402

B4 = np.array([[0, 8, 2, 10], [12, 4, 14, 6], [3, 11, 1, 9], [15, 7, 13, 5]]) / 16.0
FIRE = ['#FFF8D8', '#FFE88A', '#FFC24E', '#F78A36', '#D8542E', '#7A2E3A']
CLAY = ['#FFEFCF', '#F4D6A2', '#DDB078', '#B4865A']
# roof tiles per language: light, base, mid, dark, ridge accent
ROOF = {'ja': ['#A8B8D8', '#6E82B0', '#55688F', '#3E4A72', '#FFD45A'],
        'es': ['#FFB28A', '#E8764E', '#C85A3E', '#94403A', '#FFE3A6'],
        'en': ['#9AA4C0', '#6E7898', '#565E7C', '#3E4462', '#DDE3EA']}
PLASTER = {'ja': ['#FFF8EA', '#F2E4CC', '#D8C4A6'], 'es': ['#FFFBF0', '#F6ECD8', '#DCCBB0'], 'en': ['#F4ECE0', '#E2D4C0', '#C2AE96']}
BOOKS = ['#E8483F', '#F2A93A', '#4F7BD8', '#4FA85A', '#8A5AC8', '#FFCF45', '#5FB4D4', '#E86A9A']


class P(Pix):
    def box(self, x, y, w, h, fill, light=None, dark=None):
        self.r(x, y, w, h, OL)
        self.r(x + 1, y + 1, w - 2, h - 2, fill)
        if light:
            self.r(x + 1, y + 1, w - 2, 1, light)
        if dark:
            self.r(x + 1, y + h - 2, w - 2, 1, dark)

    def disc(self, cx, cy, rx, ry, c):
        for y in range(int(cy - ry) - 1, int(cy + ry) + 2):
            for x in range(int(cx - rx) - 1, int(cx + rx) + 2):
                if ((x - cx + .5) / rx) ** 2 + ((y - cy + .5) / ry) ** 2 <= 1:
                    self.p(x, y, c)


def drum(a, cx, rx, y0, y1, k=.42):
    """Darken toward the left and right edges of a round body (like the tower's storeys), light strip at left."""
    out = a.astype(float)
    dk = np.array([90, 52, 96.])
    lt = np.array([255, 246, 220.])
    for y in range(y0, y1):
        for x in range(int(cx - rx), int(cx + rx) + 1):
            p = out[y, x]
            if p[3] == 0 or tuple(p[:3].astype(int)) == OL:
                continue
            u = (x - cx) / rx
            t = 0
            if u > .55:
                t = (u - .55) / .45 * k
            elif u < -.75:
                t = (-u - .75) / .25 * k * .8
            if t and B4[y % 4][x % 4] < (t * 4) % 1:
                t += .06
            if t:
                p[:3] += (dk - p[:3]) * min(t, .6)
            if -.62 < u < -.5 and not t:
                p[:3] += (lt - p[:3]) * (.16 if (x + y) % 2 else .1)
    return out.clip(0, 255).astype(np.uint8)


def tiled_roof(S, x0, x1, y, h, R, eave=8, curl=True):
    """A tiled roof band seen from the front: rows of round tiles, a ridge, eaves that curl up at the ends (ja)."""
    w = x1 - x0
    for k in range(h):
        yy = y + k
        inset = max(0, (h - k) // 2 - 2)
        S.r(x0 - eave + inset, yy, w + 2 * eave - 2 * inset, 1, OL)
        S.r(x0 - eave + inset + 1, yy, w + 2 * eave - 2 * inset - 2, 1, R[1] if (k % 4) else R[3])
        for x in range(x0 - eave + inset + 2, x1 + eave - inset - 2, 6):
            if k % 4 in (1, 2):
                S.p(x, yy, R[0])
            if k % 4 == 3:
                S.p(x + 3, yy, R[2])
    S.r(x0 - eave - 2, y + h, w + 2 * eave + 4, 6, OL)
    S.r(x0 - eave - 1, y + h, w + 2 * eave + 2, 1, R[0])
    S.r(x0 - eave - 1, y + h + 1, w + 2 * eave + 2, 3, R[2])
    for x in range(x0 - eave + 3, x1 + eave - 2, 7):          # fascia studs, as on the tower's eaves
        S.r(x, y + h + 2, 2, 1, R[4])
    # ridge
    S.r(x0 + h // 2 - 4, y - 4, w - h + 8, 5, OL)
    S.r(x0 + h // 2 - 3, y - 3, w - h + 6, 2, R[0]); S.r(x0 + h // 2 - 3, y - 1, w - h + 6, 1, R[2])
    if curl:
        for s in (-1, 1):
            ex = x0 - eave - 2 if s < 0 else x1 + eave + 1
            for j in range(6):
                S.r(ex + s * j // 2, y + h - j, 2, 2, OL)
            S.disc(ex + s * 3, y + h - 8, 4, 4, OL); S.disc(ex + s * 3, y + h - 8, 3, 3, BRASS[1]); S.p(ex + s * 3 - 1, y + h - 10, BRASS[0])


# ------------------------------------------------------------------------------------------------- kiln
def kiln(lang):
    B = BR[lang]
    St = STONE[lang]
    R = ROOF[lang]
    W, H = 390, 300
    S = P(W, H)
    cx = 196
    gy = H                     # ground line
    # --- drying shed on the left: posts, a tiled roof, shelves of clay bricks
    sx0, sx1, sy = 6, 112, 168
    for px in (sx0 + 4, sx1 - 10):
        S.box(px, sy + 10, 7, gy - sy - 10, WD[2], WD[0], WD[4])
    for k, py in enumerate((sy + 40, sy + 74, sy + 108)):
        S.box(sx0 + 2, py, sx1 - sx0 - 4, 5, WD[1], WD[0], WD[3])
        x = sx0 + 12
        while x < sx1 - 22:
            for j in range(2 + (x // 13 + k) % 2):
                S.box(x, py - 6 - j * 5, 12, 6, CLAY[1], CLAY[0], CLAY[2])
            x += 14
    tiled_roof(S, sx0 + 4, sx1 - 4, sy - 6, 14, R, eave=6, curl=lang == 'ja')
    # --- chimney behind the dome, with a stone collar and cap
    chx = cx + 36
    S.box(chx, 20, 26, 140, B[1])
    for y in range(22, 158, 6):
        off = 0 if (y // 6) % 2 else 6
        for x in range(chx + 1 - off, chx + 25, 12):
            a, b = max(chx + 1, x), min(chx + 25, x + 11)
            if b > a:
                S.r(a, y, b - a, 5, B[1]); S.r(a, y, b - a, 1, B[0]); S.r(a, y + 4, b - a, 1, B[2])
        S.r(chx + 1, y + 5, 24, 1, B[3])
    S.box(chx - 4, 12, 34, 10, St[1], St[0], St[2])
    S.box(chx - 2, 6, 30, 7, St[0], '#FFFFFF', St[2])
    S.r(chx + 21, 22, 4, 136, B[3])
    # --- the beehive dome
    rx, top, bot = 98, 92, gy - 28
    ry = 130
    dcy = top + ry
    def half(y):
        return rx * math.sqrt(max(0, 1 - ((y - dcy) / ry) ** 2)) if y < dcy else rx
    for y in range(top, bot):
        h = half(y)
        if h < 1:
            continue
        S.r(cx - h - 1, y, 2 * h + 2, 1, OL)
    for y in range(top + 1, bot):
        h = half(y) - 1
        if h < 1:
            continue
        row = (y - top - 1) // 7
        yy = (y - top - 1) % 7
        for x in range(int(cx - h), int(cx + h) + 1):
            k = (x - cx + (row % 2) * 8 + 640) % 16
            c = B[1]
            if yy == 6 or k == 15:
                c = B[3]
            elif yy == 0:
                c = B[0]
            elif yy == 5:
                c = B[2]
            elif ((x - cx + (row % 2) * 8 + 640) // 16 * 5 + row * 3) % 9 == 0:
                c = B[2]
            S.p(x, y, c)
    # crown ring of stone at the top of the dome
    S.box(cx - 22, top - 4, 44, 8, St[1], St[0], St[2])
    S.a = drum(S.a, cx, rx, top - 4, bot)
    # --- stone plinth and steps
    courses(S, cx - rx - 12, cx + rx + 13, bot, gy - 6, St, 5, h=6, bw=24)
    S.r(cx - rx - 13, bot - 1, 2 * rx + 27, 2, OL)
    S.r(cx - rx - 12, bot, 2 * rx + 25, 1, St[0])
    S.r(cx - rx - 14, gy - 6, 2 * rx + 29, 6, OL); S.r(cx - rx - 13, gy - 5, 2 * rx + 27, 5, St[2]); S.r(cx - rx - 13, gy - 5, 2 * rx + 27, 1, St[0])
    # --- fire mouth: stone arch, glowing inside, logs
    mw, mtop, mbot = 62, bot - 64, bot + 2
    acy = mtop + mw // 2
    def inside(x, y, r):
        dx = x - cx + .5
        return not (y < acy and dx * dx + (y - acy) ** 2 > r * r) and abs(dx) <= r
    for y in range(mtop - 10, mbot):
        for x in range(cx - mw // 2 - 10, cx + mw // 2 + 10):
            if inside(x, y, mw / 2 + 9):
                S.p(x, y, OL)
    for y in range(mtop - 9, mbot):
        for x in range(cx - mw // 2 - 9, cx + mw // 2 + 9):
            if inside(x, y, mw / 2 + 8):
                ang = math.atan2(y - acy, x - cx + .5)
                seg = int((ang + math.pi) / math.pi * 11) if y < acy else (y // 7)
                S.p(x, y, St[0] if seg % 2 else St[1])
    for y in range(mtop, mbot):
        for x in range(cx - mw // 2, cx + mw // 2):
            if inside(x, y, mw / 2 - 1):
                v = (y - mtop) / (mbot - mtop)
                fl = .5 + .5 * math.sin(x * .55) * math.cos(x * .23 + 1)
                heat = v * 1.3 + fl * .35 - .3
                i = 5 - int(min(5, max(0, heat * 5 + B4[y % 4][x % 4] - .5)))
                S.p(x, y, FIRE[i])
            elif inside(x, y, mw / 2):
                S.p(x, y, OL)
    for lx, ly in ((cx - 20, mbot - 8), (cx + 1, mbot - 7), (cx - 9, mbot - 12)):
        S.box(lx, ly, 20, 6, '#8E5A36', '#C98A4E', '#5A3426')
        S.r(lx + 18, ly + 1, 1, 4, '#FFC24E')
    # keystone with the language's brick and a brass plate
    S.box(cx - 7, mtop - 12, 14, 10, St[0], '#FFFFFF', St[2])
    S.box(cx - 5, mtop - 10, 10, 5, BRASS[1], BRASS[0], BRASS[2])
    # --- right: stacks of fired bricks on pallets, and a barrow of cracked ones
    def fired(x, y, crack=False):
        S.box(x, y, 14, 7, B[1], B[0], B[2])
        if crack:
            S.p(x + 7, y + 1, '#3A2030'); S.p(x + 6, y + 2, '#3A2030'); S.p(x + 7, y + 3, '#3A2030'); S.p(x + 8, y + 4, '#3A2030'); S.p(x + 7, y + 5, '#3A2030')
    px0 = 300
    S.box(px0 - 4, gy - 8, 84, 6, WD[2], WD[0], WD[4])
    for row in range(7):
        n = 6 - row // 2
        for k in range(n):
            fired(px0 + (row % 2) * 7 + k * 13 - row // 2 * -3, gy - 15 - row * 6)
    # barrow in front-left of the stacks
    bx, by = 262, gy - 4
    S.disc(bx + 4, by - 6, 7, 7, OL); S.disc(bx + 4, by - 6, 5, 5, '#6E7898'); S.disc(bx + 4, by - 6, 2, 2, '#DDE3EA')
    S.box(bx - 4, by - 26, 46, 16, WD[2], WD[0], WD[4])
    for k in range(4):
        fired(bx - 2 + k * 10, by - 32 - (k % 2), crack=k % 2 == 0)
    for k in range(3):
        fired(bx + 3 + k * 10, by - 38, crack=k == 1)
    S.box(bx + 40, by - 18, 22, 4, WD[3], WD[1], WD[4]); S.box(bx + 30, by - 12, 4, 10, WD[3], WD[1], WD[4])
    # --- a little hanging sign on the shed post
    S.r(sx1 - 7, sy + 14, 1, 6, OL)
    return grade(S.a)


# ------------------------------------------------------------------------------------------------- archive
def archive(lang):
    St = STONE[lang]
    R = ROOF[lang]
    PL = PLASTER[lang]
    W, H = 390, 300
    S = P(W, H)
    cx, gy = 195, H
    x0, x1 = 58, 332
    # plinth with steps in the middle
    courses(S, x0 - 10, x1 + 11, gy - 30, gy - 6, St, 13, h=6, bw=24)
    S.r(x0 - 11, gy - 31, x1 - x0 + 23, 2, OL); S.r(x0 - 10, gy - 30, x1 - x0 + 21, 1, St[0])
    S.r(x0 - 12, gy - 6, x1 - x0 + 25, 6, OL); S.r(x0 - 11, gy - 5, x1 - x0 + 23, 5, St[2]); S.r(x0 - 11, gy - 5, x1 - x0 + 23, 1, St[0])
    for k in range(3):
        S.box(cx - 30 - k * 5, gy - 30 + k * 8, 60 + k * 10, 9, St[0], '#FFFFFF', St[2])
    # ground storey: plaster wall between red (ja) / wood posts, a wide open door with shelves inside
    post = {'ja': ['#F0584E', '#C8423E', '#8E2E34'], 'es': ['#C98A4E', '#A8703E', '#7A4632'], 'en': ['#8E5A36', '#6A3E2C', '#4A2A22']}[lang]
    fy0, fy1 = 150, gy - 30
    S.box(x0, fy0, x1 - x0, fy1 - fy0, PL[1], PL[0], PL[2])
    for px in range(x0, x1, 45):
        S.box(px, fy0, 8, fy1 - fy0, post[0], '#FFFFFF' if lang == 'ja' else post[0], post[2])
        S.r(px + 6, fy0 + 1, 1, fy1 - fy0 - 2, post[1])
    S.box(x1 - 8, fy0, 8, fy1 - fy0, post[0], None, post[2])
    # wooden wainscot along the foot of the wall
    S.box(x0, fy1 - 18, x1 - x0, 18, WD[3], WD[1], WD[4])
    for x in range(x0 + 4, x1 - 2, 9):
        S.r(x, fy1 - 16, 1, 15, WD[4])
    # tie beam with brass studs
    S.box(x0 - 4, fy0 - 2, x1 - x0 + 8, 10, WD[2], WD[0], WD[4])
    for x in range(x0 + 6, x1 - 2, 22):
        S.r(x, fy0 + 2, 3, 3, BRASS[2]); S.p(x, fy0 + 2, BRASS[0])
    # open door: shelves of books inside
    dx0, dx1 = cx - 34, cx + 34
    S.box(dx0, fy0 + 14, dx1 - dx0, fy1 - fy0 - 14, '#4A3A5C')
    rnd = np.random.RandomState(7)
    for sy in range(fy0 + 34, fy1 - 2, 22):
        x = dx0 + 3
        while x < dx1 - 6:
            bw = 3 + int(rnd.randint(0, 3)); bh = 14 + int(rnd.randint(0, 5))
            c = BOOKS[int(rnd.randint(0, len(BOOKS)))]
            S.r(x, sy - bh, bw, bh, OL); S.r(x + 1, sy - bh + 1, bw - 1, bh - 1, c); S.r(x + 1, sy - bh + 3, bw - 1, 1, '#FFE6A8')
            x += bw + (1 if rnd.rand() < .2 else 0)
        S.box(dx0 + 1, sy, dx1 - dx0 - 2, 4, WD[1], WD[0], WD[3])
    # door leaves folded open
    for s in (-1, 1):
        lx = dx0 - 14 if s < 0 else dx1 + 2
        S.box(lx, fy0 + 14, 12, fy1 - fy0 - 14, WD[2], WD[0], WD[4])
        for y in range(fy0 + 20, fy1 - 4, 10):
            S.r(lx + 2, y, 8, 1, WD[3])
    # lattice windows either side, with a glimpse of scrolls/books
    for wx in (x0 + 18, x1 - 18 - 56):
        S.box(wx, fy0 + 20, 56, 44, '#6A5A88')
        for x in range(wx + 3, wx + 54, 5):
            bh = 10 + (x * 7) % 8
            c = BOOKS[(x * 3) % len(BOOKS)]
            S.r(x, fy0 + 58 - bh, 4, bh, c); S.r(x, fy0 + 58 - bh, 4, 1, '#FFE6A8')
        for x in range(wx + 1, wx + 55, 9):
            S.r(x, fy0 + 21, 1, 42, WD[1])
        for y in range(fy0 + 21, fy0 + 63, 9):
            S.r(wx + 1, y, 54, 1, WD[1])
        S.box(wx - 3, fy0 + 62, 62, 5, WD[2], WD[0], WD[4])
    # signboard over the door
    S.box(cx - 30, fy0 + 2, 60, 14, WD[3], WD[1], WD[4])
    S.box(cx - 27, fy0 + 4, 54, 10, '#3A2A4C')
    for x in range(cx - 20, cx + 20, 9):
        S.r(x, fy0 + 7, 6, 4, BRASS[1]); S.r(x, fy0 + 7, 6, 1, BRASS[0])
    # upper storey: smaller, with a balcony rail and round window
    uy0, uy1 = 92, fy0 - 14
    ux0, ux1 = x0 + 34, x1 - 34
    tiled_roof(S, x0 + 6, x1 - 6, fy0 - 24, 12, R, eave=14, curl=lang == 'ja')
    S.box(ux0, uy0, ux1 - ux0, uy1 - uy0 - 6, PL[1], PL[0], PL[2])
    for px in range(ux0, ux1, 52):
        S.box(px, uy0, 7, uy1 - uy0 - 6, post[0], None, post[2])
    S.box(ux1 - 7, uy0, 7, uy1 - uy0 - 6, post[0], None, post[2])
    S.disc(cx, uy0 + 20, 13, 13, OL); S.disc(cx, uy0 + 20, 12, 12, WD[2]); S.disc(cx, uy0 + 20, 10, 10, '#FFE29A')
    for k in range(-9, 10, 4):
        S.r(cx + k, uy0 + 11, 1, 19, WD[3])
    S.r(cx - 10, uy0 + 20, 21, 1, WD[3])
    # roof of the upper storey
    tiled_roof(S, ux0 + 6, ux1 - 6, uy0 - 26, 18, R, eave=18, curl=lang == 'ja')
    # finial
    S.box(cx - 3, uy0 - 40, 6, 12, BRASS[2], BRASS[0], BRASS[3])
    S.disc(cx, uy0 - 42, 4, 4, OL); S.disc(cx, uy0 - 42, 3, 3, BRASS[1])
    # lanterns (ja) / pots by the door
    for s in (-1, 1):
        lx = cx + s * 50 - 4
        S.r(lx + 4, fy0 + 8, 1, 8, OL)
        S.box(lx, fy0 + 16, 9, 13, '#F0584E' if lang == 'ja' else BRASS[1], '#FF9A90' if lang == 'ja' else BRASS[0], '#8E2E34' if lang == 'ja' else BRASS[3])
        S.r(lx + 2, fy0 + 21, 5, 1, '#FFE27A')
    a = drum(S.a, cx, (x1 - x0) / 2 + 12, 0, H, k=.3)
    return grade(a)


def main():
    out = sys.argv[1] if len(sys.argv) > 1 else os.path.join(os.path.dirname(os.path.abspath(__file__)), '..', '..', 'app', 'src', 'main', 'res', 'drawable-nodpi')
    for lang in ('ja', 'es', 'en'):
        Image.fromarray(kiln(lang)).save(os.path.join(out, f'p_kiln_{lang}.png'), optimize=True)
        Image.fromarray(archive(lang)).save(os.path.join(out, f'p_archive_{lang}.png'), optimize=True)


if __name__ == '__main__':
    main()
