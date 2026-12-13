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
        room, _ = kiln_room(lang)
        Image.fromarray(room).save(os.path.join(out, f'k_room_{lang}.png'), optimize=True)
        Image.fromarray(kiln(lang)).save(os.path.join(out, f'p_kiln_{lang}.png'), optimize=True)
        Image.fromarray(archive(lang)).save(os.path.join(out, f'p_archive_{lang}.png'), optimize=True)
    Image.fromarray(bench()).save(os.path.join(out, 'k_bench.png'), optimize=True)
    for n, a in frames().items():
        Image.fromarray(a).save(os.path.join(out, f'ui_{n}.png'), optimize=True)



# ------------------------------------------------------------------------------------------------- kiln room (v0.6b)
NIGHT = ['#1E2048', '#2A2C62', '#3A3C7E', '#525498']
WALLB = ['#E8946A', '#C8704E', '#A8543E', '#7A3A36']          # firelit wall brick
STONEW = ['#E8DCC8', '#C8B8A0', '#A08C78', '#6E5E54']
IRON = ['#9AA0B8', '#6E7490', '#4A4E68', '#2E3048']
COPPER = ['#FFD8A0', '#E8A060', '#C07040', '#8A4A34']
LANT = ['#FFF6C8', '#FFE27A', '#F2A93A']


def kiln_room(lang):
    """Inside the kiln shed at night: firelit brick wall, the furnace with an open iron door and copper hood, drying
    shelves of clay bricks, a window onto the night, stacked fired bricks and a barrow of cracked ones. The floor line
    is at FLOOR; people walk there (drawn by the app). Crisp v8-style shading, no fog."""
    W, H = 390, 420
    FLOOR = 360
    S = P(W, H)
    rnd = np.random.RandomState(3)
    # back wall: running-bond bricks, a few odd ones, mortar lines
    S.r(0, 0, W, FLOOR, '#5A2E34')
    for row, y in enumerate(range(0, FLOOR, 7)):
        off = (row % 2) * 9
        for x in range(-off, W, 18):
            c = WALLB[1] if rnd.rand() < .72 else (WALLB[2] if rnd.rand() < .7 else WALLB[0])
            S.r(x + 1, y + 1, 16, 5, c)
            S.r(x + 1, y + 1, 16, 1, WALLB[0] if c != WALLB[0] else '#FFC8A0')
            S.r(x + 1, y + 5, 16, 1, WALLB[2] if c != WALLB[2] else WALLB[3])
    # timber frame: top beam and two posts
    S.box(-2, 0, W + 4, 26, WD[2], WD[0], WD[4])
    for x in range(10, W, 46):
        S.box(x, 6, 10, 10, WD[3], WD[1], WD[4]); S.p(x + 4, 10, BRASS[1])
    for px in (118, 266):
        S.box(px, 24, 8, FLOOR - 24, WD[2], WD[0], WD[4])
        S.r(px + 6, 25, 1, FLOOR - 26, WD[3])
    # window onto the night (left), with moon and stars
    wx, wy, ww, wh = 22, 52, 70, 56
    S.box(wx - 5, wy - 5, ww + 10, wh + 10, WD[2], WD[0], WD[4])
    for y in range(wh):
        S.r(wx, wy + y, ww, 1, NIGHT[min(3, y * 4 // wh)])
    S.disc(wx + 50, wy + 16, 8, 8, '#FFF6D8'); S.disc(wx + 53, wy + 14, 7, 7, NIGHT[1])
    for sx, sy in ((8, 8), (24, 20), (36, 6), (14, 36), (62, 40), (44, 30)):
        S.p(wx + sx, wy + sy, '#FFF6D8')
    S.r(wx + ww // 2 - 1, wy, 3, wh, WD[3]); S.r(wx, wy + wh // 2 - 1, ww, 3, WD[3])
    S.box(wx - 8, wy + wh + 4, ww + 16, 6, WD[1], WD[0], WD[3])
    # a pot of flowers on the sill
    S.box(wx + 6, wy + wh - 6, 12, 10, '#C8704E', '#E8946A', '#7A3A36')
    for k, c in enumerate(('#FF6F91', '#FFE27A', '#FF6F91')):
        S.disc(wx + 9 + k * 3, wy + wh - 10 - (k % 2) * 2, 2, 2, c)
    # drying shelves (left, under the window): clay bricks
    for k, py in enumerate((180, 232, 284, 336)):
        S.box(10, py, 100, 6, WD[1], WD[0], WD[3])
        x = 16
        while x < 98:
            n = 1 + (x // 13 + k) % 3
            for j in range(n):
                S.box(x, py - 7 - j * 6, 14, 7, CLAY[1], CLAY[0], CLAY[2])
            x += 16
    for px in (8, 104):
        S.box(px, 170, 7, FLOOR - 170, WD[3], WD[1], WD[4])
    # ---- the furnace (centre): stone surround, arched mouth, open iron door, copper hood and flue
    cx = 192
    # flue
    S.box(cx - 16, 0, 32, 70, COPPER[1], COPPER[0], COPPER[3])
    for y in range(6, 70, 12):
        S.r(cx - 15, y, 30, 1, COPPER[2])
        for x in (cx - 12, cx + 10):
            S.p(x, y + 3, COPPER[0])
    # hood
    for k in range(40):
        y = 70 + k
        w = 40 + k * 2
        S.r(cx - w // 2 - 1, y, w + 2, 1, OL)
        S.r(cx - w // 2, y, w, 1, COPPER[1] if k % 10 else COPPER[2])
        S.p(cx - w // 2, y, COPPER[0]); S.p(cx + w // 2 - 1, y, COPPER[3])
    S.box(cx - 64, 108, 128, 8, COPPER[2], COPPER[0], COPPER[3])
    for x in range(cx - 58, cx + 60, 12):
        S.p(x, 111, COPPER[0])
    # stone surround
    sx0, sx1, sy0 = cx - 70, cx + 70, 116
    S.box(sx0, sy0, sx1 - sx0, FLOOR - sy0, STONEW[1], STONEW[0], STONEW[2])
    for row, y in enumerate(range(sy0 + 2, FLOOR - 2, 9)):
        off = (row % 2) * 11
        for x in range(sx0 + 1 - off, sx1 - 1, 22):
            a, b = max(sx0 + 1, x), min(sx1 - 1, x + 21)
            if b > a:
                S.r(a, y, b - a, 8, STONEW[1]); S.r(a, y, b - a, 1, STONEW[0]); S.r(a, y + 7, b - a, 1, STONEW[2])
                S.r(b - 1, y, 1, 8, STONEW[3])
    # mouth
    mw, mtop, mbot = 92, 176, FLOOR - 18
    acy = mtop + mw // 2
    def inside(x, y, r):
        dx = x - cx + .5
        return abs(dx) <= r and not (y < acy and dx * dx + (y - acy) ** 2 > r * r)
    for y in range(mtop - 12, mbot + 1):
        for x in range(cx - mw // 2 - 12, cx + mw // 2 + 12):
            if inside(x, y, mw / 2 + 11):
                S.p(x, y, OL)
    for y in range(mtop - 11, mbot + 1):
        for x in range(cx - mw // 2 - 11, cx + mw // 2 + 11):
            if inside(x, y, mw / 2 + 10):
                ang = math.atan2(y - acy, x - cx + .5)
                seg = int((ang + math.pi) / math.pi * 13) if y < acy else (y // 8)
                S.p(x, y, IRON[1] if seg % 2 else IRON[2])
                if y < acy and inside(x, y, mw / 2 + 10) and not inside(x, y, mw / 2 + 8):
                    S.p(x, y, IRON[0])
    for y in range(mtop, mbot):
        for x in range(cx - mw // 2, cx + mw // 2):
            if inside(x, y, mw / 2 - 1):
                v = (y - mtop) / (mbot - mtop)
                fl = .5 + .5 * math.sin(x * .5) * math.cos(x * .19 + 2)
                heat = v * 1.35 + fl * .4 - .35
                i = 5 - int(min(5, max(0, heat * 5 + B4[y % 4][x % 4] - .5)))
                S.p(x, y, FIRE[i])
            elif inside(x, y, mw / 2):
                S.p(x, y, OL)
    # a tray of bricks being fired, on the grate
    S.box(cx - 36, mbot - 16, 72, 6, IRON[2], IRON[1], IRON[3])
    for k in range(5):
        S.box(cx - 32 + k * 13, mbot - 25, 12, 9, '#F07A4E', '#FFB080', '#B8483A')
    S.r(cx - 40, mbot - 1, 80, 2, OL)
    # hearth step
    S.box(cx - 74, FLOOR - 8, 148, 8, STONEW[0], '#FFFFFF', STONEW[2])
    # open iron door hinged on the right
    dx0 = cx + mw // 2 + 14
    S.box(dx0, mtop + 10, 26, mbot - mtop - 10, IRON[1], IRON[0], IRON[3])
    for y in range(mtop + 18, mbot - 4, 14):
        S.r(dx0 + 2, y, 22, 2, IRON[2]); S.p(dx0 + 4, y, IRON[0]); S.p(dx0 + 20, y, IRON[0])
    S.box(dx0 + 4, (mtop + mbot) // 2 - 4, 8, 8, BRASS[2], BRASS[0], BRASS[3])
    # temperature dial on the surround
    S.disc(cx - 52, 140, 9, 9, OL); S.disc(cx - 52, 140, 8, 8, '#FFF8EA'); S.r(cx - 52, 134, 1, 6, '#E8483F'); S.disc(cx - 52, 140, 2, 2, OL)
    # ---- right: stacked fired bricks, a barrow of cracked ones, tools on pegs
    for row in range(9):
        y = FLOOR - 10 - row * 8
        for k in range(5 - row // 3):
            S.box(284 + (row % 2) * 7 + k * 16 + (row // 3) * 4, y, 16, 8, BR[lang][1], BR[lang][0], BR[lang][2])
    S.box(280, FLOOR - 4, 100, 4, WD[2], WD[0], WD[4])
    # pegs with a trowel and tongs
    S.r(300, 40, 60, 5, WD[3]); S.r(300, 40, 60, 1, WD[1])
    S.r(312, 45, 2, 30, WD[4]); S.box(306, 74, 14, 8, IRON[0], '#FFFFFF', IRON[2])
    S.r(336, 45, 2, 40, IRON[2]); S.r(342, 45, 2, 40, IRON[2]); S.r(334, 84, 4, 4, IRON[2]); S.r(342, 84, 4, 4, IRON[2])
    # lanterns
    for lx in (150, 236):
        S.r(lx + 4, 26, 1, 16, OL)
        S.box(lx, 42, 10, 14, LANT[1], LANT[0], LANT[2])
        S.r(lx - 1, 40, 12, 3, OL); S.r(lx - 1, 55, 12, 3, OL)
    # floor: big stone flags, warm near the fire
    S.r(0, FLOOR, W, H - FLOOR, '#6E4A44')
    for row, y in enumerate(range(FLOOR + 1, H, 14)):
        off = (row % 2) * 30
        for x in range(-off, W, 60):
            d = abs(x + 30 - cx) / 200
            c = ['#D8A47E', '#C28C6E', '#A87862'][min(2, int(d * 3 + row * .25))]
            S.r(x + 1, y, 58, 13, c); S.r(x + 1, y, 58, 1, '#F0C8A0' if c == '#D8A47E' else '#D8A47E')
            S.r(x + 1, y + 12, 58, 1, '#8A5E52')
    S.r(0, FLOOR, W, 2, OL)
    # warm light on the wall around the furnace: two crisp bands, no fog
    a = S.a.astype(float)
    for y in range(0, FLOOR):
        for x in range(W):
            d = math.hypot((x - cx) / 1.4, y - (mtop + 40))
            if 150 < d < 165 and a[y, x, 3] and B4[y % 4][x % 4] < .5:
                pass
            if d > 165:
                a[y, x, :3] *= .82
            elif d > 150:
                a[y, x, :3] *= .91 if B4[y % 4][x % 4] < .5 else .82
    return a.clip(0, 255).astype(np.uint8), FLOOR


def bench(W=390, H=96):
    """The workbench top the word tile lies on: thick planks, nail heads, tileable vertically."""
    S = P(W, H)
    ramp = ['#F2C68A', '#E0A866', '#C98A4E', '#A8703E', '#7A4632']
    for i, y in enumerate(range(0, H, 24)):
        c = ramp[1] if i % 2 else ramp[2]
        S.r(0, y, W, 24, c)
        S.r(0, y, W, 1, ramp[0]); S.r(0, y + 22, W, 2, ramp[4])
        rnd = np.random.RandomState(i + 5)
        for _ in range(9):
            gx = int(rnd.randint(0, W - 40)); gy = y + 4 + int(rnd.randint(0, 15))
            S.r(gx, gy, 16 + int(rnd.randint(0, 40)), 1, ramp[3])
        jx = int(rnd.randint(60, 160)) + i * 37 % 100
        for x in (jx, jx + 190):
            if x < W:
                S.r(x, y, 2, 22, ramp[4]); S.r(x + 2, y + 1, 1, 21, ramp[0])
                S.r(x - 5, y + 4, 2, 2, IRON[2]); S.r(x - 5, y + 16, 2, 2, IRON[2]); S.r(x + 5, y + 4, 2, 2, IRON[2]); S.r(x + 5, y + 16, 2, 2, IRON[2])
    return S.a


def frames():
    """Nine-slice frames (36x40, 12 px borders) for the words page: the clay tablet the word is stamped on, and the
    answer tiles (plain, right, wrong)."""
    def frame(face, hi, rim, rim_dk, inner=None):
        S = P(36, 40)
        S.r(2, 0, 32, 40, OL); S.r(0, 2, 36, 36, OL); S.r(1, 1, 34, 38, OL)
        S.r(2, 2, 32, 36, rim)                              # the thick base the face sits on
        S.r(2, 33, 32, 5, rim_dk); S.r(2, 32, 32, 1, rim)
        S.r(2, 2, 32, 29, face)
        S.r(2, 2, 32, 2, hi); S.r(2, 4, 2, 26, hi)
        S.r(32, 4, 2, 27, rim)
        S.p(2, 2, OL); S.p(33, 2, OL); S.p(2, 37, OL); S.p(33, 37, OL)
        if inner:
            S.r(6, 7, 24, 1, inner); S.r(6, 29, 24, 1, inner); S.r(6, 7, 1, 23, inner); S.r(29, 7, 1, 23, inner)
        return S.a
    return {
        'clay': frame('#F6DAA8', '#FFF2D2', '#D4A06C', '#A8703E', inner='#E4BC86'),
        'tile': frame('#FFF6E2', '#FFFFFF', '#E8946A', '#B8543E'),
        'tile_ok': frame('#A6E68A', '#D8FFC0', '#4FA85A', '#2E7A3E'),
        'tile_bad': frame('#FFC2B2', '#FFE6DC', '#D9504A', '#9A2E34'),
    }


if __name__ == '__main__':
    main()
