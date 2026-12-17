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
        room, _ = classroom(lang)
        Image.fromarray(room).save(os.path.join(out, f'c_room_{lang}.png'), optimize=True)
        room, _ = study_room(lang)
        Image.fromarray(room).save(os.path.join(out, f's_room_{lang}.png'), optimize=True)
        Image.fromarray(kiln(lang)).save(os.path.join(out, f'p_kiln_{lang}.png'), optimize=True)
        Image.fromarray(archive(lang)).save(os.path.join(out, f'p_archive_{lang}.png'), optimize=True)
    Image.fromarray(bench()).save(os.path.join(out, 'k_bench.png'), optimize=True)
    Image.fromarray(desk()).save(os.path.join(out, 's_desk.png'), optimize=True)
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
    # wear on the wall: chipped corners, a few scorched bricks, soot rising over the furnace
    for _ in range(70):
        x, y = int(rnd.randint(0, W)), int(rnd.randint(1, FLOOR // 7)) * 7 - 6
        S.p(x, y, WALLB[3]); S.p(x + 1, y, WALLB[2])
    for _ in range(26):
        row = int(rnd.randint(0, FLOOR // 7)); off = (row % 2) * 9
        x = int(rnd.randint(0, W // 18)) * 18 - off
        S.r(x + 3, row * 7 + 2, 3 + int(rnd.randint(0, 5)), 2, WALLB[2] if rnd.rand() < .6 else '#F2AA80')
    sa = S.a.astype(float)
    for y in range(0, 130):
        for x in range(150, 236):
            t = (1 - abs(x - 192.5) / 44) * (1 - y / 130) * .55
            if t > 0 and B4[y % 4][x % 4] < t * 1.6:
                sa[y, x, :3] *= .74
    S.a[:] = sa.clip(0, 255).astype(np.uint8)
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
    # a red curtain gathered at the left of the window, glints on the panes
    for y in range(wy - 6, wy + wh + 2):
        k = (y - wy + 6) / (wh + 8)
        w = int(9 + 7 * math.sin(k * math.pi) ** 2) if k < .55 else int(7 + 10 * (k - .55))
        for i in range(w):
            c = ['#FF8A78', '#E8483F', '#B8323E'][(i + (y // 6)) % 3 if i < w - 1 else 2]
            S.p(wx - 6 + i, y, c)
        S.p(wx - 6 + w, y, OL)
    S.r(wx - 6, wy + 26, 14, 3, BRASS[1]); S.r(wx - 6, wy + 28, 14, 1, BRASS[3])
    for gx, gy in ((wx + 40, wy + 4), (wx + 6, wy + 32), (wx + 44, wy + 34)):
        for k in range(5):
            S.p(gx + k, gy + k, NIGHT[3])
    S.r(wx - 10, -2, ww + 20, 4, BRASS[2])
    # cobweb in the corner under the beam
    for k in range(12):
        S.p(W - 4 - k, 26 + k // 2, '#C8B8C8'); S.p(W - 4 - k // 2, 26 + k, '#C8B8C8')
    for k in range(4, 12, 4):
        for i in range(k):
            S.p(W - 4 - k + i // 2, 26 + k // 2 + i // 2, '#B0A0B8')
    # a notice pinned to the wall: today's firing, with a red seal
    S.box(298, 100, 34, 40, '#FFF8EA', '#FFFFFF', '#E2D4C0')
    for k in range(5):
        S.r(303, 108 + k * 6, 18 - (k % 3) * 4, 1, '#8A7A8E')
    S.disc(324, 131, 4, 4, '#E8483F'); S.p(323, 130, '#FF8A78')
    S.r(314, 98, 3, 3, BRASS[2])
    # a hank of rope and a straw bundle hanging on the post
    for k in range(14):
        a2 = k / 14 * math.tau
        S.disc(282 + math.cos(a2) * 7, 168 + math.sin(a2) * 9, 1.4, 1.4, '#D9A066' if k % 2 else '#B9814E')
    S.r(280, 156, 3, 4, WD[4])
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
    # rivets round the iron arch
    for k in range(15):
        ang = math.pi + k / 14 * math.pi
        rx, ry = cx + math.cos(ang) * (mw / 2 + 5), acy + math.sin(ang) * (mw / 2 + 5)
        S.p(int(rx), int(ry), IRON[0]); S.p(int(rx) + 1, int(ry) + 1, IRON[3])
    for y in range(acy, mbot, 10):
        for x in (cx - mw // 2 - 6, cx + mw // 2 + 5):
            S.p(x, y, IRON[0]); S.p(x + 1, y + 1, IRON[3])
    # embers spilled on the hearth step
    for k in range(14):
        x = cx - 40 + int(rnd.randint(0, 80)); y = FLOOR - 7 + int(rnd.randint(0, 3))
        S.p(x, y, FIRE[1] if k % 3 == 0 else FIRE[3]); S.p(x + 1, y, FIRE[4])
    # a water bucket by the shelves: staves, iron hoops, water on top
    bx, by = 88, FLOOR - 22
    S.box(bx, by, 20, 22, '#C98A4E', '#E0A866', '#7A4632')
    for x in range(bx + 4, bx + 18, 4):
        S.r(x, by + 2, 1, 18, '#A8703E')
    S.r(bx, by + 5, 20, 2, IRON[2]); S.r(bx, by + 16, 20, 2, IRON[2]); S.r(bx + 1, by + 5, 18, 1, IRON[1])
    S.r(bx + 2, by + 1, 16, 2, '#5FB4D4'); S.r(bx + 4, by + 1, 6, 1, '#BFEFFA')
    S.r(bx - 2, by - 6, 1, 7, IRON[2]); S.r(bx + 21, by - 6, 1, 7, IRON[2]); S.r(bx - 2, by - 7, 24, 1, IRON[2])
    # a broom leaning on the right post
    for k in range(70):
        S.r(262 + k * 14 // 70, FLOOR - 92 + k, 2, 1, '#B07844')
    for i in range(9):
        for k in range(16):
            S.p(270 + i + k // 5, FLOOR - 18 + k, '#F4D68E' if (i + k // 3) % 3 else '#D2A35A')
    S.r(270, FLOOR - 21, 11, 3, '#E8483F')
    # straw scattered on the floor
    for _ in range(40):
        x = int(rnd.randint(0, W)); y = FLOOR + 3 + int(rnd.randint(0, H - FLOOR - 6))
        d = 1 if rnd.rand() < .5 else -1
        for k in range(3):
            S.p(x + k, y + (k * d if rnd.rand() < .5 else 0), '#F4D68E' if k else '#D2A35A')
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
        'book': book_frame(),
        'book_g': book_frame('#3E9A6A', '#2E7A52', '#7CC49A', '#24603E'),
        'book_r': book_frame('#D2504A', '#A83A3A', '#F08A7A', '#862A2E'),
    }


def book_frame(cover='#3E6BBE', spine='#2E4E98', light='#6E92D8', dark='#24407E'):
    """A clothbound book lying on the table: a blue spine with gold bands on the left, cream pages with their edges
    showing along the bottom and right."""
    S = P(36, 40)
    S.r(1, 0, 34, 40, OL); S.r(0, 1, 36, 38, OL)
    S.r(1, 1, 34, 38, cover)                         # the cover, showing round the pages
    S.r(1, 1, 34, 1, light)
    S.r(10, 3, 23, 30, '#FFF8EA')                       # the page block
    S.r(10, 3, 23, 1, '#FFFFFF')
    for y in (33, 35):
        S.r(10, y, 24, 1, '#E8DCC8'); S.r(10, y + 1, 24, 1, '#FFF8EA')
    for x in (33,):
        S.r(x, 3, 1, 32, '#E8DCC8')
    S.r(2, 1, 7, 38, spine)                         # spine
    S.r(2, 1, 1, 38, light)
    for y in (4, 34):
        S.r(2, y, 7, 2, '#FFD45A'); S.r(2, y + 1, 7, 1, '#E0A436')
    S.r(1, 37, 34, 2, dark)
    return S.a


# ------------------------------------------------------------------------------------------------ study room (v0.6c)
SAGE = ['#E4EDCF', '#C8D8AE', '#A9C08E', '#86A276']           # morning-lit plaster
WAL = ['#C98A5A', '#A86A44', '#86503A', '#623A30']            # walnut
SKYM = ['#CFEFFF', '#E6F6FF', '#FFF4D8', '#FFE6B0']           # morning sky, top to horizon
SUN = '#FFF6D2'


def study_room(lang):
    """The reading room in the morning: tall walnut bookcases packed with books, a big arched window letting a beam of
    sunlight across the floor, a reading desk with a lamp and an open book, the card catalogue, a rug, plants. Each
    language hangs its own thing on the wall. 390x480, floor line at FLOOR."""
    W, H = 390, 480
    FLOOR = 420
    S = P(W, H)
    rnd = np.random.RandomState(11)
    # plaster wall with a soft vertical texture, walnut wainscot below
    S.r(0, 0, W, FLOOR, SAGE[1])
    for _ in range(500):
        x, y = int(rnd.randint(0, W)), int(rnd.randint(0, FLOOR))
        S.r(x, y, 1 + int(rnd.randint(0, 3)), 1, SAGE[0] if rnd.rand() < .5 else SAGE[2])
    wy0 = FLOOR - 74
    S.box(-2, wy0, W + 4, 74, WAL[1], WAL[0], WAL[3])
    for x in range(6, W, 48):
        S.box(x, wy0 + 10, 40, 54, WAL[2], WAL[1], WAL[3]); S.r(x + 3, wy0 + 13, 34, 1, WAL[1])
    S.box(-2, wy0 - 4, W + 4, 6, WAL[0], '#FFD8A8', WAL[2])
    # ceiling beam with hanging plants
    S.box(-2, 0, W + 4, 18, WAL[2], WAL[1], WAL[3])
    for x in range(14, W, 52):
        S.p(x, 8, BRASS[1]); S.p(x + 1, 9, BRASS[3])
    def hanging_plant(x, y):
        S.r(x + 5, 18, 1, y - 18, '#8A7A6A')
        S.box(x, y, 12, 9, '#E8946A', '#F7B48A', '#A8543E')
        for k in range(9):
            lx = x + 1 + k * 1.3; ly = y + 4 + (k * 7 % 5) * 3
            S.r(int(lx), int(ly), 2, 3 + k % 3, '#4FA85A' if k % 2 else '#7CC46A')
        S.disc(x + 6, y - 1, 6, 3, '#4FA85A'); S.disc(x + 4, y - 2, 3, 2, '#8AD47A')
    # ---- the arched window (left), morning sky, a branch with leaves
    wx, wy, ww, wh = 20, 40, 112, 190
    acy = wy + ww // 2
    def inw(x, y, r):
        dx = x - (wx + ww / 2) + .5
        return abs(dx) <= r and y <= wy + wh and not (y < acy and dx * dx + (y - acy) ** 2 > r * r)
    for y in range(wy - 8, wy + wh + 8):
        for x in range(wx - 8, wx + ww + 8):
            if inw(x, y, ww / 2 + 7):
                S.p(x, y, OL)
            if inw(x, y, ww / 2 + 6):
                S.p(x, y, WAL[1] if inw(x, y, ww / 2 + 3) else WAL[0])
    for y in range(wy - 2, wy + wh):
        for x in range(wx, wx + ww):
            if inw(x, y, ww / 2 - 1):
                v = (y - wy) / wh
                c = SKYM[min(3, int(v * 4 + B4[y % 4][x % 4] * .9 - .2))] if v > 0 else SKYM[0]
                S.p(x, y, c)
    # far hills and a sun low on the horizon
    for x in range(wx, wx + ww):
        hh = int(14 + 6 * math.sin(x * .07) + 4 * math.sin(x * .19 + 1))
        for y in range(wy + wh - hh, wy + wh):
            if inw(x, y, ww / 2 - 1):
                S.p(x, y, '#A9D08E' if y < wy + wh - hh + 2 else '#86B878')
    S.disc(wx + 78, wy + wh - 30, 9, 9, SUN); S.disc(wx + 78, wy + wh - 30, 6, 6, '#FFFFFF')
    # a branch reaching in from the top right
    for k in range(60):
        bx = wx + ww - 4 - k; by = wy + 30 + int(k * .35 + 3 * math.sin(k * .2))
        if inw(bx, by, ww / 2 - 1):
            S.r(bx, by, 1, 2, '#6A4A3E')
        if k % 9 == 4 and k < 56:
            for (ox, oy, rr) in ((0, -5, 5), (-4, 3, 4), (4, 4, 4), (-1, 0, 4)):
                if inw(bx + ox, by + oy, ww / 2 - 4):
                    S.disc(bx + ox, by + oy, rr, rr * .8, '#4F9E56')
            for (ox, oy, rr) in ((-1, -6, 3), (-4, 2, 2.4), (3, 3, 2.4)):
                if inw(bx + ox, by + oy, ww / 2 - 4):
                    S.disc(bx + ox, by + oy, rr, rr * .8, '#7CC46A')
            S.p(bx - 2, by - 8, '#C8F0A8'); S.p(bx - 5, by + 1, '#C8F0A8')
    # mullions
    mx = wx + ww // 2
    for y in range(wy - 6, wy + wh):
        if inw(mx, y, ww / 2):
            S.r(mx - 1, y, 3, 1, WAL[2]); S.p(mx - 1, y, WAL[1])
    for yy in (wy + 70, wy + 130):
        S.r(wx, yy, ww, 3, WAL[2]); S.r(wx, yy, ww, 1, WAL[1])
    # glints
    for gx, gy in ((wx + 16, wy + 82), (wx + 70, wy + 140), (wx + 20, wy + 146)):
        for k in range(7):
            S.p(gx + k, gy - k, '#FFFFFF')
    # sill
    S.box(wx - 12, wy + wh + 2, ww + 24, 8, WAL[0], '#FFD8A8', WAL[2])
    # a cork board of word cards pinned under the window
    kx, ky = 26, 252
    S.box(kx, ky, 104, 70, WAL[1], WAL[0], WAL[3])
    S.r(kx + 4, ky + 4, 96, 62, '#D9A86E')
    for _ in range(160):
        S.p(kx + 4 + int(rnd.randint(0, 96)), ky + 4 + int(rnd.randint(0, 62)), '#C8945A' if rnd.rand() < .6 else '#E8BC86')
    for (x, y, w, h, c, pin) in ((8, 8, 26, 18, '#FFF8EA', '#E8483F'), (40, 6, 24, 20, '#FFF2A8', '#4F7BD8'), (70, 10, 24, 16, '#FFFFFF', '#4FA85A'),
                                  (12, 34, 22, 22, '#D8F0FF', '#F2A93A'), (42, 34, 28, 18, '#FFF8EA', '#E86A9A'), (76, 32, 18, 24, '#FFE0E8', '#E8483F')):
        S.r(kx + x + 1, ky + y + 1, w, h, '#8A5E40')
        S.r(kx + x, ky + y, w, h, c)
        for k in range(2):
            S.r(kx + x + 3, ky + y + 6 + k * 5, w - 6 - k * 4, 1, '#8A7A8E')
        S.r(kx + x + w // 2 - 1, ky + y - 1, 3, 3, pin); S.p(kx + x + w // 2 - 1, ky + y - 1, '#FFFFFF')
    # ---- reading desk under the window: lamp, open book, stack of books, ink, a cup of tea
    dx0, dy = 12, FLOOR - 52
    S.box(dx0, dy, 140, 10, WAL[1], WAL[0], WAL[3])
    S.box(dx0 + 4, dy + 9, 10, FLOOR - dy - 9, WAL[2], WAL[1], WAL[3]); S.box(dx0 + 126, dy + 9, 10, FLOOR - dy - 9, WAL[2], WAL[1], WAL[3])
    S.box(dx0 + 14, dy + 9, 112, 14, WAL[2], WAL[1], WAL[3]); S.box(dx0 + 62, dy + 13, 16, 6, BRASS[2], BRASS[0], BRASS[3])
    # banker's lamp
    lx = dx0 + 22
    S.box(lx + 6, dy - 26, 3, 26, BRASS[2], BRASS[0], BRASS[3]); S.box(lx, dy - 3, 16, 4, BRASS[2], BRASS[0], BRASS[3])
    for k in range(9):
        S.r(lx - 4 + k // 2, dy - 34 + k, 24 - k, 1, OL)
        S.r(lx - 3 + k // 2, dy - 34 + k, 22 - k, 1, '#4FA85A' if k > 1 else '#8AD47A')
    S.r(lx - 1, dy - 26, 18, 1, '#FFF6C8')
    # open book
    bx = dx0 + 50
    for side in (0, 1):
        S.box(bx + side * 22, dy - 6, 23, 7, '#FFF8EA', '#FFFFFF', '#E2D4C0')
        for k in range(3):
            S.r(bx + side * 22 + 4, dy - 4 + k * 2 - 1, 14, 1, '#B8A8B8')
    S.r(bx + 22, dy - 7, 1, 8, '#C8B8A0'); S.r(bx + 10, dy - 6, 1, 10, '#E8483F')
    # stack of books
    for k, (c, w) in enumerate((('#4F7BD8', 30), ('#E8483F', 26), ('#F2A93A', 28))):
        S.box(dx0 + 102 + (k % 2) * 2, dy - 7 - k * 7, w, 8, c, None, None); S.r(dx0 + 103 + (k % 2) * 2, dy - 6 - k * 7, w - 2, 1, '#FFFFFF')
        S.r(dx0 + 104 + (k % 2) * 2 + w - 8, dy - 5 - k * 7, 3, 4, BRASS[1])
    # cup with steam left for the app; ink pot and quill
    S.box(dx0 + 84, dy - 9, 10, 10, '#FFFFFF', None, '#D8D4E4'); S.r(dx0 + 94, dy - 7, 2, 4, OL); S.r(dx0 + 85, dy - 8, 8, 1, '#A8703E')
    S.box(dx0 + 4, dy - 8, 9, 9, '#3E4A72', '#6E82B0', OL)
    for k in range(14):
        S.p(dx0 + 9 + k // 2, dy - 9 - k, '#FFFFFF' if k > 4 else '#C8C8D8')
    # ---- the card catalogue (centre), many little brass-handled drawers
    cx0, cy0 = 158, FLOOR - 112
    S.box(cx0, cy0, 56, 112, WAL[1], WAL[0], WAL[3])
    S.box(cx0 - 3, cy0 - 6, 62, 8, WAL[0], '#FFD8A8', WAL[2])
    for r_ in range(6):
        for c_ in range(3):
            x, y = cx0 + 4 + c_ * 16, cy0 + 6 + r_ * 17
            S.box(x, y, 16, 15, WAL[2], WAL[1], WAL[3])
            S.r(x + 5, y + 4, 6, 4, '#FFF8EA'); S.r(x + 6, y + 9, 4, 2, BRASS[1]); S.p(x + 6, y + 10, BRASS[3])
    # one drawer pulled out with cards in it
    S.box(cx0 + 20, cy0 + 40, 18, 9, WAL[1], WAL[0], WAL[3])
    for k in range(5):
        S.r(cx0 + 23 + k * 3, cy0 + 36 + (k % 2), 2, 5, '#FFF8EA')
    # a globe on top
    S.disc(cx0 + 28, cy0 - 20, 11, 11, OL); S.disc(cx0 + 28, cy0 - 20, 10, 10, '#5FB4D4')
    for (gx, gy, rx, ry) in ((-4, -4, 4, 3), (3, 2, 4, 5), (-5, 5, 2, 2)):
        S.disc(cx0 + 28 + gx, cy0 - 20 + gy, rx, ry, '#7CC46A')
    S.r(cx0 + 22, cy0 - 26, 3, 2, '#FFFFFF')
    for k in range(26):
        a2 = math.pi * .75 + k / 25 * math.pi * 1.1
        S.p(int(cx0 + 28 + math.cos(a2) * 13), int(cy0 - 20 + math.sin(a2) * 13), BRASS[2])
    S.box(cx0 + 22, cy0 - 7, 12, 3, BRASS[2], BRASS[0], BRASS[3])
    # ---- the language's own thing on the wall, above the catalogue
    if lang == 'ja':
        # hanging scroll with an ink stroke and a red seal
        S.r(cx0 + 4, 24, 48, 4, WAL[3]); S.r(cx0 + 27, 18, 2, 6, '#8A7A6A')
        S.box(cx0 + 8, 28, 40, 120, '#FFF8EA', '#FFFFFF', '#E2D4C0')
        S.r(cx0 + 8, 28, 40, 10, '#6E82B0'); S.r(cx0 + 8, 138, 40, 10, '#6E82B0')
        for k in range(40):
            t = k / 40
            S.r(int(cx0 + 24 + 6 * math.sin(t * 5)), int(48 + t * 70), 3 - int(t * 2), 2, '#2E2A3E')
        S.r(cx0 + 18, 60, 14, 2, '#2E2A3E'); S.r(cx0 + 34, 92, 6, 2, '#2E2A3E')
        S.r(cx0 + 36, 120, 5, 5, '#E8483F')
        S.r(cx0 + 4, 148, 48, 4, WAL[3])
    elif lang == 'es':
        # a panel of blue-and-white azulejos
        S.box(cx0 - 2, 40, 60, 92, '#FFFFFF', None, None)
        for r_ in range(5):
            for c_ in range(3):
                x, y = cx0 + 1 + c_ * 18, 43 + r_ * 17
                S.r(x, y, 17, 16, '#F6FAFF')
                S.disc(x + 8.5, y + 8, 5, 5, '#3E6BBE'); S.disc(x + 8.5, y + 8, 2.5, 2.5, '#FFD45A')
                for q in ((0, 0), (16, 0), (0, 15), (16, 15)):
                    S.r(x + q[0] - (q[0] > 0), y + q[1] - (q[1] > 0), 2, 2, '#3E6BBE')
                S.r(x + 7, y + 1, 3, 2, '#8AB0E8'); S.r(x + 7, y + 13, 3, 2, '#8AB0E8')
    else:
        # a framed old map and a wall clock
        S.box(cx0, 36, 56, 44, BRASS[2], BRASS[0], BRASS[3])
        S.r(cx0 + 4, 40, 48, 36, '#F6E6C0')
        for (gx, gy, rx, ry) in ((16, 14, 8, 6), (34, 22, 10, 7), (24, 30, 5, 3)):
            S.disc(cx0 + 4 + gx, 40 + gy, rx, ry, '#C8B07A')
        for k in range(12):
            S.p(cx0 + 10 + k * 3, 50 + int(4 * math.sin(k)), '#E8483F')
        S.disc(cx0 + 28, 112, 15, 15, OL); S.disc(cx0 + 28, 112, 14, 14, WAL[1]); S.disc(cx0 + 28, 112, 11, 11, '#FFF8EA')
        S.r(cx0 + 28, 103, 1, 9, OL); S.r(cx0 + 28, 112, 6, 1, OL); S.disc(cx0 + 28, 112, 1.5, 1.5, '#E8483F')
    hanging_plant(200, 40)
    # ---- tall bookcases (right) with a rolling ladder
    bx0, bx1, by0 = 226, W + 2, 24
    S.box(bx0, by0, bx1 - bx0, FLOOR - by0, WAL[2], WAL[1], WAL[3])
    S.box(bx0 - 4, by0 - 4, bx1 - bx0 + 8, 10, WAL[1], WAL[0], WAL[3])
    shelves = list(range(by0 + 6, FLOOR - 10, 56))
    for k, sy in enumerate(shelves):
        top, bot = sy, sy + 46
        S.r(bx0 + 5, top, bx1 - bx0 - 10, bot - top, WAL[3])
        S.r(bx0 + 5, top, bx1 - bx0 - 10, 2, '#4A2A28')
        x = bx0 + 7
        while x < bx1 - 10:
            r = rnd.rand()
            if r < .06:                                # a small gap with a pot or bookend
                if rnd.rand() < .5:
                    S.box(x + 1, bot - 9, 9, 9, '#E8946A', '#F7B48A', '#A8543E'); S.disc(x + 5, bot - 12, 5, 4, '#4FA85A'); S.disc(x + 4, bot - 13, 2, 2, '#8AD47A')
                else:
                    S.box(x + 1, bot - 12, 8, 12, BRASS[2], BRASS[0], BRASS[3])
                x += 12
                continue
            if r < .12 and x < bx1 - 30:               # a few lying flat
                for j in range(3):
                    c = BOOKS[int(rnd.randint(0, len(BOOKS)))]
                    S.box(x, bot - 6 - j * 5, 22 - j * 2, 6, c, None, None); S.r(x + 1, bot - 5 - j * 5, 20 - j * 2, 1, '#FFFFFF')
                x += 24
                continue
            w = 4 + int(rnd.randint(0, 4)); h = 26 + int(rnd.randint(0, 16))
            c = BOOKS[int(rnd.randint(0, len(BOOKS)))]
            if rnd.rand() < .25:
                c = ['#6A4A6E', '#3E4A72', '#86503A', '#2E6A5A'][int(rnd.randint(0, 4))]
            S.r(x, bot - h, w + 1, h, OL)
            S.r(x + 1, bot - h + 1, w - 1, h - 1, c)
            S.r(x + 1, bot - h + 1, 1, h - 1, '#FFFFFF' if c in BOOKS[:3] else hx_l(c))
            if rnd.rand() < .6:
                S.r(x + 1, bot - h + 5, w - 1, 1, BRASS[1]); S.r(x + 1, bot - 6, w - 1, 1, BRASS[1])
            if rnd.rand() < .3:
                S.r(x + 2, bot - h + 10, max(1, w - 3), 6, '#FFF8EA')
            x += w + 1
        S.box(bx0 + 3, bot, bx1 - bx0 - 6, 6, WAL[1], WAL[0], WAL[3])
    S.box(bx0, by0, 6, FLOOR - by0, WAL[1], WAL[0], WAL[3])
    # ladder: rail near the top, leaning to the floor
    S.r(bx0, by0 + 8, bx1 - bx0, 2, BRASS[2]); S.r(bx0, by0 + 8, bx1 - bx0, 1, BRASS[0])
    for side in (0, 18):
        for k in range(FLOOR - by0 - 12):
            x = 300 + side + k * 22 // (FLOOR - by0)
            S.r(x, by0 + 10 + k, 3, 1, WAL[1]); S.p(x, by0 + 10 + k, WAL[0]); S.p(x + 2, by0 + 10 + k, WAL[3])
    for y in range(by0 + 30, FLOOR - 4, 22):
        k = y - by0 - 10
        x = 300 + k * 22 // (FLOOR - by0)
        S.r(x + 3, y, 15, 3, WAL[1]); S.r(x + 3, y, 15, 1, WAL[0])
    S.disc(302 + 22, FLOOR - 2, 3, 3, BRASS[2]); S.disc(320 + 22, FLOOR - 2, 3, 3, BRASS[2])
    # ---- floor: oak planks in herringbone-ish courses, a red rug
    S.r(0, FLOOR, W, H - FLOOR, '#C98A5A')
    for row, y in enumerate(range(FLOOR + 1, H, 10)):
        off = (row * 23) % 60
        for x in range(-off, W, 60):
            c = ['#E8B47E', '#D9A066', '#C98A5A'][(x // 60 + row) % 3]
            S.r(x + 1, y, 58, 9, c); S.r(x + 1, y, 58, 1, '#F6CC98'); S.r(x + 1, y + 8, 58, 1, '#A8703E')
    S.r(0, FLOOR, W, 2, OL)
    rx0, ry0, rw, rh = 60, FLOOR + 22, 270, 34
    S.box(rx0, ry0, rw, rh, '#C8404A', '#E8686A', '#8A2A3A')
    S.r(rx0 + 5, ry0 + 5, rw - 10, rh - 10, '#E8B060')
    S.r(rx0 + 7, ry0 + 7, rw - 14, rh - 14, '#C8404A')
    for k in range(rx0 + 20, rx0 + rw - 20, 22):
        for d in range(5):
            S.p(k + d, ry0 + 17 - d, '#FFD45A'); S.p(k + d, ry0 + 17 + d, '#FFD45A'); S.p(k + 10 - d, ry0 + 17 - d, '#FFD45A'); S.p(k + 10 - d, ry0 + 17 + d, '#FFD45A')
    for x in range(rx0 - 2, rx0 + rw + 2, 3):
        S.r(x, ry0 - 2, 1, 2, '#F6E6C0'); S.r(x, ry0 + rh, 1, 2, '#F6E6C0')
    # a cushion for the pet by the desk
    S.disc(176, FLOOR + 10, 16, 5, OL); S.disc(176, FLOOR + 10, 15, 4, '#8A5AC8'); S.disc(172, FLOOR + 8, 7, 2, '#B48AE8')
    # ---- the sunbeam: a slanted shaft from the window across the floor, lighter by dithering
    a = S.a.astype(float)
    sun = np.array([255, 248, 214.])
    for y in range(wy + 20, H):
        for x in range(W):
            # shaft bounded by two lines leaving the window going down-right
            u0 = wx + 10 + (y - wy) * .55; u1 = wx + ww - 10 + (y - wy) * .75
            if u0 <= x <= u1 and a[y, x, 3]:
                if inw(x, y, ww / 2 + 7):
                    continue
                edge = min(x - u0, u1 - x)
                t = .2 if edge > 8 else (.2 if B4[y % 4][x % 4] < edge / 8 else 0)
                if t:
                    a[y, x, :3] += (sun - a[y, x, :3]) * t
    # corners a touch darker (crisp, two steps)
    for y in range(H):
        for x in range(W):
            d = max(abs(x - 150) / 260, abs(y - 260) / 300)
            if d > .82:
                a[y, x, :3] *= .9 if d < .9 or B4[y % 4][x % 4] < .5 else .84
    return a.clip(0, 255).astype(np.uint8), FLOOR


def hx_l(c):
    r, g, b = (int(c[i:i + 2], 16) for i in (1, 3, 5))
    return '#%02X%02X%02X' % tuple(int(v + (255 - v) * .35) for v in (r, g, b))


def desk(W=390, H=96):
    """Below the reading room: the green leather top of the big library table, tileable vertically."""
    S = P(W, H)
    S.r(0, 0, W, H, '#3E7A5A')
    rnd = np.random.RandomState(4)
    for _ in range(260):
        x, y = int(rnd.randint(0, W)), int(rnd.randint(0, H))
        S.r(x, y, 1 + int(rnd.randint(0, 2)), 1, '#4A8A66' if rnd.rand() < .6 else '#346A4E')
    for y in range(0, H, 48):
        S.r(0, y, W, 1, '#5E9A76')
    # tooled gold line along both edges
    for x in (8, W - 10):
        S.r(x, 0, 2, H, '#C8A048'); S.r(x, 0, 1, H, '#F2D27A')
    for y in range(0, H, 12):
        S.p(4, y + 4, '#C8A048'); S.p(W - 5, y + 4, '#C8A048')
    return S.a


# -------------------------------------------------------------------------------------------------- classroom (v0.7)
BUTTER = ['#FFF4D2', '#F6E4B0', '#E8CC8E', '#C8A86E']          # sunny plaster
TEAL = ['#8ED0C8', '#5FA8A8', '#3E8088', '#2A5A66']           # painted wainscot
BOARD = ['#3E6E58', '#2E5A48', '#244A3C', '#1A3A30']          # chalkboard green


def classroom(lang):
    """The lesson's classroom in the afternoon: a big chalkboard (its text is laid over it by the app), the window the
    teacher stands under, a teacher's desk, a poster of the language's letters, a clock. 390x360, floor line FLOOR."""
    W, H = 390, 360
    FLOOR = 300
    S = P(W, H)
    rnd = np.random.RandomState(21)
    S.r(0, 0, W, FLOOR, BUTTER[1])
    for _ in range(420):
        x, y = int(rnd.randint(0, W)), int(rnd.randint(0, FLOOR))
        S.r(x, y, 1 + int(rnd.randint(0, 3)), 1, BUTTER[0] if rnd.rand() < .55 else BUTTER[2])
    # wainscot: vertical painted boards with a rail
    wy0 = FLOOR - 62
    S.r(0, wy0, W, 62, TEAL[1])
    for x in range(0, W, 13):
        S.r(x, wy0, 1, 62, TEAL[2]); S.r(x + 1, wy0, 1, 62, TEAL[0])
    S.box(-2, wy0 - 5, W + 4, 7, WD[1], WD[0], WD[3])
    # ceiling beam
    S.box(-2, 0, W + 4, 14, WD[2], WD[1], WD[4])
    # ---- the window (left), the teacher stands under it
    wx, wy, ww, wh = 12, 40, 58, 104
    S.box(wx - 5, wy - 5, ww + 10, wh + 10, WD[2], WD[0], WD[4])
    for y in range(wh):
        v = y / wh
        S.r(wx, wy + y, ww, 1, SKYM[min(3, int(v * 4 + B4[y % 4][0] * .8 - .2))] if v > 0 else SKYM[0])
    for x in range(wx, wx + ww):
        hh = int(10 + 4 * math.sin(x * .11) + 3 * math.sin(x * .27 + 2))
        S.r(x, wy + wh - hh, 1, hh, '#8CC47A' if True else None); S.p(x, wy + wh - hh, '#B8E09A')
    for (cx0, cy0, rr) in ((wx + 14, wy + 24, 6), (wx + 22, wy + 22, 7), (wx + 30, wy + 25, 5)):
        S.disc(cx0, cy0, rr, rr * .6, '#FFFFFF')
    S.r(wx + ww // 2 - 1, wy, 3, wh, WD[3]); S.r(wx, wy + wh // 2 - 1, ww, 3, WD[3])
    for gx, gy in ((wx + 6, wy + 60), (wx + 38, wy + 16)):
        for k in range(6):
            S.p(gx + k, gy - k, '#FFFFFF')
    S.box(wx - 9, wy + wh + 3, ww + 18, 6, WD[1], WD[0], WD[3])
    # a little cactus on the sill
    S.box(wx + 40, wy + wh - 6, 10, 9, '#E8946A', '#F7B48A', '#A8543E')
    S.box(wx + 42, wy + wh - 18, 6, 13, '#5FB45A', '#8AD47A', '#3E8A44'); S.box(wx + 38, wy + wh - 14, 4, 6, '#5FB45A', '#8AD47A', '#3E8A44')
    S.p(wx + 44, wy + wh - 19, '#FF6F91')
    # ---- the chalkboard
    bx0, by0, bx1, by1 = 84, 34, 334, 190
    S.box(bx0 - 6, by0 - 6, bx1 - bx0 + 12, by1 - by0 + 12, WD[2], WD[0], WD[4])
    S.r(bx0 - 3, by0 - 3, bx1 - bx0 + 6, 1, WD[1])
    for y in range(by0, by1):
        for x in range(bx0, bx1):
            c = BOARD[1]
            if B4[y % 4][x % 4] < .1:
                c = BOARD[2]
            S.p(x, y, c)
    # chalk dust: soft erased swirls and the ghost of yesterday's lesson in the corners
    for k in range(5):
        cx0, cy0 = bx0 + 30 + k * 48, by0 + 20 + (k * 37) % 110
        for t in range(60):
            a2 = t / 60 * math.tau * 1.5
            x = int(cx0 + math.cos(a2) * (10 + t * .3)); y = int(cy0 + math.sin(a2) * (5 + t * .15))
            if bx0 < x < bx1 and by0 < y < by1 and B4[y % 4][x % 4] < .5:
                S.p(x, y, BOARD[0])
    for k in range(3):
        y = by1 - 24 + k * 6
        S.r(bx1 - 70, y, 30 + (k * 13) % 26, 1, '#5E8A76')
    # chalk tray with chalk and an eraser
    S.box(bx0 - 8, by1 + 4, bx1 - bx0 + 16, 7, WD[1], WD[0], WD[3])
    for k, c in enumerate(('#FFFFFF', '#FFE27A', '#FF9CA8', '#8AD8FF')):
        S.box(bx0 + 20 + k * 12, by1 + 1, 9, 4, c, None, None)
    S.box(bx1 - 46, by1 - 2, 22, 7, '#4F7BD8', '#86A8F0', '#2E54A8'); S.r(bx1 - 45, by1 + 3, 20, 2, '#F6EEDC')
    # ---- right wall: a clock and the language's letter chart
    S.disc(363, 34, 15, 15, OL); S.disc(363, 34, 14, 14, WD[1]); S.disc(363, 34, 11, 11, '#FFF8EA')
    for k in range(12):
        a2 = k / 12 * math.tau
        S.p(int(363 + math.cos(a2) * 9), int(34 + math.sin(a2) * 9), '#8A7A8E')
    S.r(363, 26, 1, 8, OL); S.r(363, 34, 6, 1, OL); S.disc(363, 34, 1.4, 1.4, '#E8483F')
    px0, py0 = 344, 62
    S.box(px0, py0, 40, 96, '#FFFFFF', None, '#E2D4C0')
    S.r(px0 + 1, py0 + 1, 38, 9, {'ja': '#E8483F', 'es': '#F2A93A', 'en': '#4F7BD8'}[lang])
    for r_ in range(8):
        for c_ in range(4):
            x, y = px0 + 4 + c_ * 9, py0 + 14 + r_ * 10
            col = ['#E8483F', '#4F7BD8', '#4FA85A', '#8A5AC8'][(r_ + c_) % 4] if lang != 'ja' else '#3A2C4C'
            if lang == 'ja':
                # tiny kana-ish glyphs, each a little different
                g = (r_ * 4 + c_) % 5
                if g == 0: S.r(x + 1, y + 1, 5, 1, col); S.r(x + 3, y, 1, 6, col); S.p(x + 1, y + 4, col); S.p(x + 5, y + 5, col)
                elif g == 1: S.r(x + 1, y, 1, 6, col); S.r(x + 4, y + 1, 1, 4, col); S.p(x + 5, y + 5, col)
                elif g == 2: S.r(x + 1, y + 1, 4, 1, col); S.r(x + 4, y + 2, 1, 2, col); S.r(x + 1, y + 4, 4, 1, col); S.p(x, y + 5, col)
                elif g == 3: S.r(x + 2, y, 1, 6, col); S.r(x, y + 2, 6, 1, col); S.p(x + 4, y + 4, col); S.p(x + 5, y + 5, col)
                else: S.r(x, y + 1, 5, 1, col); S.r(x + 3, y + 1, 1, 3, col); S.r(x + 1, y + 4, 4, 1, col)
            else:
                S.r(x + 1, y, 4, 1, col); S.r(x, y + 1, 1, 5, col); S.r(x + 5, y + 1, 1, 5, col); S.r(x + 1, y + 3, 4, 1, col)
    S.r(px0 + 18, py0 - 2, 4, 3, BRASS[2])
    # ---- the teacher's desk (right front) with an apple, books and a bell
    dx0, dy = 286, FLOOR - 40
    S.box(dx0, dy, 100, 9, WD[1], WD[0], WD[3])
    S.box(dx0 + 4, dy + 8, 92, FLOOR - dy - 8, WD[2], WD[1], WD[4])
    for k in range(2):
        S.box(dx0 + 12 + k * 42, dy + 14, 34, 12, WD[3], WD[2], WD[4]); S.r(dx0 + 26 + k * 42, dy + 19, 6, 2, BRASS[1])
    S.disc(dx0 + 14, dy - 5, 5, 5, '#E8483F'); S.p(dx0 + 12, dy - 7, '#FF9C8C'); S.r(dx0 + 14, dy - 12, 1, 3, '#6A4A3E'); S.r(dx0 + 15, dy - 12, 3, 2, '#5FB45A')
    for k, c in enumerate(('#4F7BD8', '#F2A93A', '#4FA85A')):
        S.box(dx0 + 32 + k, dy - 6 - k * 6, 30 - k * 3, 7, c, None, None); S.r(dx0 + 33 + k, dy - 5 - k * 6, 28 - k * 3, 1, '#FFFFFF')
    S.disc(dx0 + 80, dy - 4, 6, 5, BRASS[2]); S.disc(dx0 + 79, dy - 6, 3, 2, BRASS[0]); S.r(dx0 + 79, dy - 12, 2, 3, WD[4])
    # ---- the low platform in front of the board, and the floor
    S.box(60, FLOOR - 8, 220, 8, WD[1], WD[0], WD[3])
    S.r(0, FLOOR, W, H - FLOOR, WD[2])
    for row, y in enumerate(range(FLOOR + 1, H, 9)):
        off = (row * 31) % 70
        for x in range(-off, W, 70):
            c = [WD[1], WD[2], '#E8B47E'][(x // 70 + row) % 3]
            S.r(x + 1, y, 68, 8, c); S.r(x + 1, y, 68, 1, WD[0]); S.r(x + 1, y + 7, 68, 1, WD[3])
    S.r(0, FLOOR, W, 2, OL)
    # ---- afternoon light from the window across the wall and floor
    a = S.a.astype(float)
    sun = np.array([255, 248, 214.])
    for y in range(wy, H):
        for x in range(W):
            u0 = wx + 6 + (y - wy) * .9; u1 = wx + ww + (y - wy) * 1.15
            if u0 <= x <= u1 and a[y, x, 3] and not (wx - 6 <= x <= wx + ww + 6 and wy - 6 <= y <= wy + wh + 10) and not (bx0 - 6 <= x <= bx1 + 6 and by0 - 6 <= y <= by1 + 12):
                edge = min(x - u0, u1 - x)
                if edge > 6 or B4[y % 4][x % 4] < edge / 6:
                    a[y, x, :3] += (sun - a[y, x, :3]) * .14
    return a.clip(0, 255).astype(np.uint8), FLOOR


if __name__ == '__main__':
    main()
