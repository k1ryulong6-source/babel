"""Per-language tower pieces for the growing tower (v0.3).

One unit = one floor. A floor is a band FH px tall on a cylinder of radius R. Each language has its own
architecture (materials, windows, cornice/eaves, base, backdrop). Everything is drawn in the v4 clean style:
flat hue-shifted ramps, warm purple outline, light from the upper left.
"""
import math, random
import numpy as np
from clean import *
from world import OUT, cloud, hills, tree

CX, R, FH = 97, 60, 38
GY = 346                 # screen y of the top of the base (bottom of floor 0) when the camera is at rest
KEY = '#FF00FF'


def band_of(u):
    """4 light bands across the cylinder: 0 lit edge, 1 mid, 2 shade, 3 deep shade"""
    if u < -0.62:
        return 0
    if u < 0.28:
        return 1
    if u < 0.72:
        return 2
    return 3


def arc(x, r=R):
    u = max(-0.999, min(0.999, (x + 0.5 - CX) / r))
    return u, math.asin(u) * r


def shade(ramp, b, d=0):
    return ramp[max(0, min(len(ramp) - 1, b + d))]


# ============================================================================ materials
# A material returns (colour, cell) for a wall pixel: cell is the masonry unit id used for the lesson chunks.

class Style:
    name = ''
    brick = ['#F09A6A', '#DB7148', '#B6503F', '#86394A']   # brick colours used by the crane pallet in the app

    def wall_px(self, s, y, b, v):
        raise NotImplementedError

    def windows(self, L, v):
        pass

    def ramp(self, L):
        pass

    def cap(self, L, v):
        pass

    def base(self, cv):
        pass

    def backdrop(self, cv):
        pass

    def scaffold(self, L, x, y0, y1):
        for y in range(y0, y1):
            L.px(x, y, '#D9A066'); L.px(x + 1, y, '#A86E3E')
            if (y - y0) % 14 == 0:
                L.rect(x - 1, y, 4, 2, '#F2D79A')


def ramp_y(s, r=R):
    """the spiral ramp crosses each floor diagonally: low on the left, high on the right"""
    return int(33 - (s / r + 1.0) * 14)


# ---------------------------------------------------------------------------- Japan
class Japan(Style):
    """castle / pagoda storey: dark timber frame, white plaster, namako tile skirt, kawara eaves, red lanterns"""
    name = 'ja'
    brick = ['#5E6B86', '#454E68', '#333A52', '#232838']
    WOOD = ['#8A5A3E', '#6E4430', '#563224', '#3E2218']
    PLAST = ['#FFFDF4', '#F3EEDF', '#D9D2C2', '#B5AC9E']
    TILE = ['#6C7896', '#525C78', '#3E4660', '#2C3248']
    JOINT = ['#FFFFFF', '#F0EFF4', '#D2D2DE', '#AEAEC2']
    RED = ['#F2584A', '#D23C36', '#A82A2C', '#7A1E26']

    def wall_px(self, s, y, b, v):
        post = (s + 400 + v * 10) % 20
        if y <= 2 or 21 <= y <= 23:                  # horizontal beams
            c = shade(self.WOOD, b, -1 if y in (0, 21) else 0)
            return c, ('beam', y // 20, int((s + 400) // 10))
        if y >= 24:                                  # namako skirt: dark tiles, white diagonal joints
            d1 = (int(s) + y) % 8; d2 = (int(s) - y) % 8
            if d1 == 0 or d2 == 0:
                c = shade(self.JOINT, b)
            else:
                c = shade(self.TILE, b, -1 if (d1 == 1 or d2 == 1) else 0)
            return c, ('namako', (y - 24) // 7, int((s + 400) // 10))
        if post < 3:                                 # vertical posts
            return shade(self.WOOD, b, 0 if post else -1), ('post', y // 10, int((s + 400) // 10))
        return shade(self.PLAST, b), ('plaster', (y - 3) // 9, int((s + 400) // 10))

    def windows(self, L, v):
        # castle windows: dark frame, vertical bars, set in the plaster between posts
        for k in range(-5, 6):
            sc = k * 20 + 10 + v * 10 - 400 + 400
            th = sc / R
            if abs(th) > 1.25:
                continue
            xa = int(round(CX + math.sin((sc - 5) / R) * R)); xb = int(round(CX + math.sin((sc + 5) / R) * R))
            if xb - xa < 4:
                continue
            b = band_of(math.sin(th))
            for y in range(6, 18):
                for x in range(xa, xb):
                    edge = y in (6, 17) or x in (xa, xb - 1)
                    if edge:
                        L.px(x, y, shade(self.WOOD, b, 1))
                    elif (x - xa) % 2 == 0:
                        L.px(x, y, shade(self.WOOD, b, 0))
                    else:
                        L.px(x, y, ['#FFE7A8', '#F6CF7A', '#D6A55A', '#A87A44'][b] if (k + v) % 3 == 0 else ['#3A4A6A', '#2E3B58', '#243048', '#1A2238'][b])
            # little roof over the window
            for x in range(xa - 1, xb + 1):
                L.px(x, 5, shade(self.TILE, b, 1)); L.px(x, 4, shade(self.TILE, b))

    def ramp(self, L):
        # wooden walkway with a red railing
        for x in range(CX - R, CX + R):
            u, s = arc(x)
            b = band_of(u)
            yb = ramp_y(s)
            L.px(x, yb - 2, shade(self.WOOD, b, -1)); L.px(x, yb - 1, shade(self.WOOD, b)); L.px(x, yb, shade(self.WOOD, b, 2))
            L.px(x, yb - 6, shade(self.RED, b, -1)); L.px(x, yb - 5, shade(self.RED, b))
            if int(s + 400) % 6 == 0:
                L.px(x, yb - 4, shade(self.RED, b)); L.px(x, yb - 3, shade(self.RED, b, 1))

    def cap(self, L, v, top=0):
        """kawara eave skirting the top of the storey; rows relative to the floor's top line"""
        R2 = R + 9
        for x in range(CX - R2, CX + R2):
            u = max(-0.999, min(0.999, (x + 0.5 - CX) / R2))
            s = math.asin(u) * R2
            b = band_of(u)
            edge = 1 - abs(u)
            lift = 2 if edge < 0.06 else (1 if edge < 0.14 else 0)    # upturned eave tips
            y0, y1 = top - 7 - lift, top + 3 - lift
            for y in range(y0, y1):
                k = y - y0
                if k == 0:
                    c = shade(self.TILE, b, -1)
                elif int(s + 400) % 3 == 0:
                    c = shade(self.TILE, b, 1)
                else:
                    c = shade(self.TILE, b, 0 if k < 5 else 1)
                L.px(x, y, c)
            # round tile ends along the eave line
            L.px(x, y1, shade(self.JOINT, b) if int(s + 400) % 3 == 1 else shade(self.TILE, b, 2))
        # ridge cap line at the wall
        for x in range(CX - R, CX + R):
            u, s = arc(x)
            L.px(x, top - 8, shade(self.PLAST, band_of(u)))
        # red paper lanterns under the eave
        for lx in (CX - 38 + v * 10, CX + 30 - v * 6):
            u, _ = arc(lx)
            b = band_of(u)
            L.px(lx + 1, top + 4, '#3B2340')
            for j, row in enumerate([".rrr.", "rRRRr", "rWRRr", "rRRRr", ".rrr.", "..k.."]):
                for i, ch in enumerate(row):
                    col = {'r': shade(self.RED, b, 1), 'R': shade(self.RED, b), 'W': '#FFD9A0', 'k': '#3B2340'}.get(ch)
                    if col:
                        L.px(lx - 1 + i, top + 5 + j, col)

    def scaffold(self, L, x, y0, y1):
        # bamboo with rope lashings
        for y in range(y0, y1):
            L.px(x, y, '#C9D46A'); L.px(x + 1, y, '#8FA040')
            if (y - y0) % 9 == 0:
                L.px(x, y, '#E8EFA0'); L.px(x + 1, y, '#6E7E30')
            if (y - y0) % 14 == 0:
                L.rect(x - 1, y, 4, 2, '#E8D8A8')

    def base(self, cv):
        """ishigaki stone base, raked gravel, torii gate, stone lantern, a sakura tree"""
        L = Layer(cv)
        rng = random.Random(4)
        # ground: raked gravel
        for y in range(GY + 22, cv.h):
            for x in range(cv.w):
                c = '#E8E2D2' if (y + (x // 12) % 2) % 3 else '#D6CEBA'
                L.px(x, y, c)
        L.comp()
        # ishigaki: sloped stone wall, wider at the bottom
        S = Layer(cv)
        for y in range(GY, GY + 26):
            k = y - GY
            r2 = R + 3 + int(k * k / 40)
            for x in range(CX - r2, CX + r2):
                u = max(-0.999, min(0.999, (x + 0.5 - CX) / r2))
                b = band_of(u)
                cell = (int((math.asin(u) * r2 + 400 + (k // 6) * 5) // 11), k // 6)
                h = (cell[0] * 31 + cell[1] * 17) % 7
                ramp = ['#D8D2C8', '#B8B0A6', '#958C84', '#6E6662']
                c = shade(ramp, b, 1 if h < 2 else 0)
                if (k % 6 == 5) or int(math.asin(u) * r2 + 400 + (k // 6) * 5) % 11 == 0:
                    c = shade(ramp, b, 2)
                S.px(x, y, c)
        S.comp(outline=OUT)
        # torii on the left, in front
        T = Layer(cv)
        tx, ty = 14, GY + 46
        T.rect(tx, ty - 30, 34, 3, '#2A1E26'); T.rect(tx - 2, ty - 31, 38, 2, '#2A1E26')
        T.rect(tx + 1, ty - 27, 32, 3, '#D23C36'); T.rect(tx + 4, ty - 21, 26, 2, '#D23C36')
        for px_ in (tx + 6, tx + 26):
            T.rect(px_, ty - 27, 3, 27, '#D23C36'); T.px(px_, ty - 27, '#F2584A')
            T.rect(px_ - 1, ty - 3, 5, 3, '#2A1E26')
        T.rect(tx + 15, ty - 25, 4, 4, '#2A1E26'); T.px(tx + 16, ty - 24, '#FFE27A'); T.px(tx + 17, ty - 23, '#FFE27A')
        T.comp(outline=OUT)
        # stone lantern (toro) on the right
        Tl = Layer(cv)
        lx, ly = 160, GY + 52
        for j, row in enumerate(["..ssssss..", ".SSSSSSSS.", "SSSSSSSSSS", "...pppp...", "...pYYp...", "...pYYp...", "..ssssss..", "....pp....", "....pp....", "....pp....", "...pppp...", "..ssssss.."]):
            for i, ch in enumerate(row):
                col = {'s': '#958C84', 'S': '#B8B0A6', 'p': '#D8D2C8', 'Y': '#FFE27A'}.get(ch)
                if col:
                    Tl.px(lx + i, ly - 12 + j, col)
        Tl.comp(outline=OUT)
        # sakura tree on the right edge
        sakura(cv, 182, GY + 40, 1.3)

    def backdrop(self, cv):
        sky_grad(cv, ['#7CC3EA', '#93CFEC', '#B4DFEE', '#D6ECEC', '#F4E8D6', '#FBDCCB'])
        sun(cv, 40, 200, 15)
        # Mt Fuji
        F = Layer(cv)
        for y in range(150, 300):
            half = int((y - 150) * 1.35) + 6
            for x in range(116 - half, 116 + half):
                if 0 <= x < cv.w:
                    snow = y < 182 + int(4 * math.sin(x * 0.7))
                    F.px(x, y, ('#FFFFFF' if x < 116 else '#E2E6F2') if snow else ('#7C8EC0' if x < 116 else '#6A7AAE'))
        F.comp(outline='#5A6898')
        for c in [(20, 70, [(0, 0, 9), (10, -4, 11), (22, 0, 9), (-9, 3, 6)]), (150, 46, [(0, 0, 7), (9, -3, 9), (19, 1, 7)])]:
            pass  # clouds drift in the app
        hills(cv, 268, 9, '#8FC6A6', '#B2DCBC', '#5E9A88', seed=3, freq=0.03)
        tops = hills(cv, 288, 8, '#6DB46A', '#94D27C', '#3F7F4C', seed=5, freq=0.05)
        for x in (8, 30, 158):
            pine(cv, x, tops[x] + 3)
        for x in (50, 120, 140):
            jhouse(cv, x, tops[x] + 3)
        tops2 = hills(cv, 312, 6, '#5EA85A', '#86C86A', '#2E6A3E', seed=9, freq=0.07)
        for x in (4, 178):
            sakura(cv, x, tops2[x] + 4, 1.0)


# ---------------------------------------------------------------------------- Spain
class Spain(Style):
    """Mudejar storey: warm thin brick, azulejo tile frieze, horseshoe arches, iron balconies with geraniums"""
    name = 'es'
    brick = ['#F7B27A', '#E0874E', '#B8633A', '#86402E']
    BR = ['#F7B27A', '#E0874E', '#B8633A', '#86402E']
    MO = ['#FFE6C4', '#F2CDA0', '#C9A07A', '#8A6656']
    AZ_W = ['#FFFFFF', '#EEF2FA', '#CBD4E8', '#9AA6C4']
    AZ_B = ['#3E78D0', '#2E5CB0', '#244690', '#1A3068']
    AZ_Y = ['#FFD45A', '#F2B63A', '#C9902E', '#94682A']
    STONE = ['#FFF4DA', '#F4DDB0', '#D0AC80', '#957460']

    def wall_px(self, s, y, b, v):
        if 14 <= y <= 20:                            # azulejo frieze
            ty = y - 14
            tx = int(s + 400) % 8
            if ty in (0, 6):
                return shade(self.AZ_B, b, 1), ('az', 0, int((s + 400) // 8))
            cx_, cy_ = tx - 3.5, ty - 3
            d = abs(cx_) + abs(cy_)
            if d < 1.6:
                c = shade(self.AZ_Y, b)
            elif d < 3.1:
                c = shade(self.AZ_B, b)
            else:
                c = shade(self.AZ_W, b)
            return c, ('az', 0, int((s + 400) // 8))
        course = y // 4 if y < 14 else (y - 21) // 4 + 10
        row = y % 4 if y < 14 else (y - 21) % 4
        off = (course % 2) * 4.5
        bi = math.floor((s + 400 + off) / 9.0)
        joint = math.floor((s + 400 + off - 1) / 9.0) != bi
        if row == 3 or joint:
            return shade(self.MO, b), ('br', course, bi)
        h = (bi * 7919 + course * 104729 + v * 31) % 13
        bb = b + (1 if h == 0 else (-1 if h == 1 else 0))
        c = shade(self.BR, bb)
        if row == 0 and b < 2:
            c = shade(self.BR, bb, -1)
        return c, ('br', course, bi)

    def windows(self, L, v):
        for k in range(-5, 6):
            sc = k * 30 + 15 * v
            th = sc / R
            if abs(th) > 1.2:
                continue
            xa = int(round(CX + math.sin((sc - 6) / R) * R)); xb = int(round(CX + math.sin((sc + 6) / R) * R))
            w = xb - xa
            if w < 5:
                continue
            b = band_of(math.sin(th))
            mid = (xa + xb) / 2
            wt, wb = 4, 28
            rad = w / 2 + 1
            for y in range(wt - 2, wb + 1):
                for x in range(xa - 2, xb + 2):
                    # horseshoe arch: circle wider than the jambs
                    if y < wt + rad:
                        d = math.hypot(x + 0.5 - mid, y + 0.5 - (wt + rad))
                        inside = d < rad - 0.3 and y >= wt
                        ring = rad - 0.3 <= d < rad + 1.2
                    else:
                        inside = xa <= x < xb
                        ring = x in (xa - 1, xb)
                    if inside:
                        t = (y - wt) / (wb - wt)
                        lit = (k + v) % 3 == 1
                        if lit:
                            c = '#FFE9A0' if t > 0.55 else '#F6C46A'
                        else:
                            c = '#1E2A48' if t > 0.4 else '#2C3E64'
                        L.px(x, y, c)
                    elif ring:
                        L.px(x, y, shade(self.STONE, b))
            # keystone + jamb shadow
            L.px(int(mid), wt - 2, shade(self.AZ_B, b))

    def ramp(self, L):
        for x in range(CX - R, CX + R):
            u, s = arc(x)
            b = band_of(u)
            yb = ramp_y(s)
            st = self.STONE
            L.px(x, yb - 4, shade(st, b, -1)); L.px(x, yb - 3, shade(st, b)); L.px(x, yb - 2, shade(st, b, 1))
            L.px(x, yb - 1, shade(self.MO, b, 3)); L.px(x, yb, shade(self.BR, b, 2))
            if int(s + 400) % 7 == 0:
                L.px(x, yb - 5, shade(st, b)); L.px(x, yb - 6, shade(st, b, -1))

    def cap(self, L, v, top=0):
        """terracotta tile cornice with white stepped merlons; wrought-iron balconies with geraniums"""
        R2 = R + 4
        for x in range(CX - R2, CX + R2):
            u = max(-0.999, min(0.999, (x + 0.5 - CX) / R2))
            s = math.asin(u) * R2
            b = band_of(u)
            # white parapet with Moorish stepped merlons
            m = int(s + 400) % 12
            hgt = 6 if m < 4 else (4 if m < 6 or m >= 10 else 2)
            for y in range(top - hgt, top):
                L.px(x, y, shade(self.STONE, b, 0 if y > top - hgt else -1))
            for y, d in ((top, 0), (top + 1, 1), (top + 2, 2)):
                L.px(x, y, shade(self.BR, b, d) if int(s + 400) % 3 else shade(self.BR, b, d + 1))
        # iron balconies with red geraniums under two windows
        for k in (-1, 1):
            sc = k * 30 + 15 * v
            if abs(sc / R) > 1.0:
                continue
            xa = int(round(CX + math.sin((sc - 8) / R) * R)); xb = int(round(CX + math.sin((sc + 8) / R) * R))
            yb = top + 30
            for x in range(xa, xb):
                L.px(x, yb, '#2E2638'); L.px(x, yb - 5, '#2E2638')
                if (x - xa) % 2 == 0:
                    for y in range(yb - 4, yb):
                        L.px(x, y, '#3E3448')
            rng = random.Random(k + v * 7)
            for x in range(xa, xb):
                if rng.random() < 0.7:
                    L.px(x, yb - 6, '#3E8E4A')
                    if rng.random() < 0.6:
                        L.px(x, yb - 7, rng.choice(['#E2384E', '#FF5A6A', '#E2384E']))

    def base(self, cv):
        L = Layer(cv)
        # plaza: terracotta and white checker tiles
        for y in range(GY + 22, cv.h):
            for x in range(cv.w):
                c = '#E8B58A' if ((x // 8) + (y // 6)) % 2 else '#F6E2C4'
                L.px(x, y, c)
        L.comp()
        # stone plinth with a horseshoe doorway
        S = Layer(cv)
        for y in range(GY, GY + 26):
            k = y - GY
            r2 = R + 3 + (k // 8) * 2
            for x in range(CX - r2, CX + r2):
                u = max(-0.999, min(0.999, (x + 0.5 - CX) / r2))
                b = band_of(u)
                c = shade(self.STONE, b, 1 if k % 8 == 7 else 0)
                S.px(x, y, c)
        for y in range(GY + 6, GY + 26):
            for x in range(CX - 7, CX + 7):
                d = math.hypot(x + 0.5 - CX, y + 0.5 - (GY + 13))
                if y >= GY + 13 or d < 8:
                    S.px(x, y, '#7A4A2E' if (x - CX + 7) % 3 else '#5A3424')
        S.comp(outline=OUT)
        # octagonal fountain with azulejo, left
        F = Layer(cv)
        fx, fy = 26, GY + 50
        for y in range(fy - 6, fy + 4):
            w2 = 18 if y > fy - 4 else 16
            for x in range(fx - w2, fx + w2):
                F.px(x, y, '#3E78D0' if (x + y) % 4 else '#FFFFFF')
        F.rect(fx - 16, fy - 8, 32, 2, '#F4DDB0')
        F.rect(fx - 2, fy - 18, 4, 10, '#F4DDB0'); F.rect(fx - 5, fy - 20, 10, 2, '#F4DDB0')
        F.comp(outline=OUT)
        # orange trees in pots, right
        for ox in (150, 176):
            orange_tree(cv, ox, GY + 54)

    def backdrop(self, cv):
        sky_grad(cv, ['#5EB2EA', '#7CC2EC', '#A2D4EC', '#D2E6E0', '#F6E2BE', '#FCD39A'])
        sun(cv, 150, 196, 19, cols=('#FFF6D0', '#FFEAA8', '#FFDC80'))
        for c in [(30, 60, [(0, 0, 7), (9, -3, 9), (19, 1, 7)])]:
            pass  # clouds drift in the app
        tops = hills(cv, 262, 10, '#D8B27A', '#EAC892', '#A88250', seed=21, freq=0.028)
        # La Mancha windmills on the far ridge
        for x in (22, 46):
            windmill(cv, x, tops[x] + 2)
        tops = hills(cv, 286, 8, '#B8A060', '#D2BC78', '#7E6E3A', seed=5, freq=0.05)
        # white village on the hill
        for x in (120, 134, 148, 162):
            whitehouse(cv, x, tops[x] + 3)
        tops2 = hills(cv, 310, 6, '#8AA050', '#A8BC66', '#5A6E30', seed=9, freq=0.07)
        for x in (6, 16, 172, 186):
            olive(cv, x, tops2[x] + 3)
        cypress(cv, 100, tops2[100] + 2)


# ---------------------------------------------------------------------------- England
class England(Style):
    """Gothic storey: pale ashlar, pointed traceried windows with leaded glass, battlements, ivy, a clock"""
    name = 'en'
    brick = ['#E6E2D6', '#C8C2B2', '#A09A8C', '#746E68']
    ST = ['#F0ECE0', '#D6D0C0', '#ACA696', '#7A7470']
    MO = ['#C4BEAE', '#A8A292', '#847E74', '#5A5658']
    GLASS = [['#9CD0F0', '#6AA8DC', '#4A80BC', '#34588A'], ['#FFD884', '#F2B656', '#C88A3E', '#8E5E30']]

    def wall_px(self, s, y, b, v):
        if y <= 1:                                   # string course
            return shade(self.ST, b, -1 if y == 0 else 1), ('sc', 0, int((s + 400) // 13))
        yy = y - 2
        course = yy // 7
        row = yy % 7
        off = (course % 2) * 6.5
        bi = math.floor((s + 400 + off) / 13.0)
        joint = math.floor((s + 400 + off - 1) / 13.0) != bi
        if row == 6 or joint:
            return shade(self.MO, b), ('as', course, bi)
        h = (bi * 7919 + course * 104729 + v * 37) % 9
        bb = b + (1 if h == 0 else 0)
        c = shade(self.ST, bb)
        if row == 0 and b < 2:
            c = shade(self.ST, bb, -1)
        if h == 3 and row == 3:
            c = shade(self.ST, bb, 1)               # weathering speck
        return c, ('as', course, bi)

    def windows(self, L, v):
        for k in range(-5, 6):
            sc = k * 28 + 14 * v
            th = sc / R
            if abs(th) > 1.2:
                continue
            b = band_of(math.sin(th))
            if v == 2 and k == 0:
                clock(L, CX, 18, b)
                continue
            xa = int(round(CX + math.sin((sc - 5) / R) * R)); xb = int(round(CX + math.sin((sc + 5) / R) * R))
            w = xb - xa
            if w < 5:
                continue
            mid = (xa + xb) / 2
            wt, wb = 5, 30
            for y in range(wt - 1, wb + 1):
                for x in range(xa - 1, xb + 1):
                    # pointed (lancet) arch: two circles meeting at the top
                    if y < wt + w:
                        r0 = w * 0.95
                        dl = math.hypot(x + 0.5 - (xa + r0 * 0.05 + 0), y + 0.5 - (wt + w))
                        dr = math.hypot(x + 0.5 - (xb - r0 * 0.05), y + 0.5 - (wt + w))
                        inside = dl < r0 - 0.4 and dr < r0 - 0.4 and xa <= x < xb
                        ring = (dl < r0 + 0.8 and dr < r0 + 0.8) and not inside
                    else:
                        inside = xa <= x < xb
                        ring = x in (xa - 1, xb)
                    if inside:
                        g = self.GLASS[(x - xa + y // 3) % 2 if (k + v) % 2 else 0]
                        c = shade(g, b, 0 if (x + y) % 3 else 1)
                        if (x - xa) == w // 2 or (y - wt) % 6 == 5:
                            c = '#3E3A4A'                # lead cames / mullion
                        L.px(x, y, c)
                    elif ring:
                        L.px(x, y, shade(self.ST, b, -1))
            L.rect(xa - 2, wb + 1, w + 4, 1, shade(self.ST, b, -1))

    def ramp(self, L):
        for x in range(CX - R, CX + R):
            u, s = arc(x)
            b = band_of(u)
            yb = ramp_y(s)
            L.px(x, yb - 3, shade(self.ST, b, -1)); L.px(x, yb - 2, shade(self.ST, b)); L.px(x, yb - 1, shade(self.ST, b, 1))
            L.px(x, yb, shade(self.MO, b, 2))
            # iron handrail
            L.px(x, yb - 7, '#4A4658')
            if int(s + 400) % 6 == 0:
                for y in range(yb - 6, yb - 3):
                    L.px(x, y, '#4A4658')

    def cap(self, L, v, top=0):
        """battlements on a moulded cornice, ivy creeping down"""
        R2 = R + 3
        for x in range(CX - R2, CX + R2):
            u = max(-0.999, min(0.999, (x + 0.5 - CX) / R2))
            s = math.asin(u) * R2
            b = band_of(u)
            m = int(s + 400) % 10
            hgt = 7 if m < 5 else 3
            for y in range(top - hgt, top + 1):
                L.px(x, y, shade(self.ST, b, -1 if y == top - hgt else 0))
            L.px(x, top + 1, shade(self.ST, b, 1))
            if m % 3 == 0:
                L.px(x, top + 2, shade(self.MO, b, 2))      # dentils
        # ivy patches
        rng = random.Random(11 + v)
        for patch in range(3):
            px0 = CX + rng.randint(-50, 46)
            u, _ = arc(px0)
            b = band_of(u)
            depth = rng.randint(10, 26)
            for i in range(9):
                x = px0 + i
                for y in range(top + 1, top + depth - abs(i - 4) * 2):
                    if rng.random() < 0.62:
                        L.px(x, y, ['#7CC85A', '#5DB054', '#3E8E4A', '#2B5E3A'][min(3, b + (0 if rng.random() < 0.5 else 1))])

    def scaffold(self, L, x, y0, y1):
        # steel tube scaffold with couplers
        for y in range(y0, y1):
            L.px(x, y, '#B8C0CC'); L.px(x + 1, y, '#7A8494')
            if (y - y0) % 14 == 0:
                L.rect(x - 1, y, 4, 2, '#E2584E')

    def base(self, cv):
        L = Layer(cv)
        # cobbles
        for y in range(GY + 22, cv.h):
            for x in range(cv.w):
                cx_ = (x + (y // 4) % 2 * 3) % 6
                c = '#9A9488' if cx_ == 0 or y % 4 == 0 else ('#B8B2A4' if (x // 6 + y // 4) % 3 else '#ACA698')
                L.px(x, y, c)
        L.comp()
        # rusticated plinth with a gothic door
        S = Layer(cv)
        for y in range(GY, GY + 26):
            k = y - GY
            r2 = R + 4 + (k // 9) * 2
            for x in range(CX - r2, CX + r2):
                u = max(-0.999, min(0.999, (x + 0.5 - CX) / r2))
                b = band_of(u)
                s = math.asin(u) * r2
                joint = k % 9 == 8 or int(s + 400 + (k // 9) * 8) % 16 == 0
                S.px(x, y, shade(self.MO, b, 1) if joint else shade(self.ST, b, 1))
        for y in range(GY + 4, GY + 26):
            for x in range(CX - 7, CX + 7):
                dl = math.hypot(x + 0.5 - (CX - 6), y + 0.5 - (GY + 14)); dr = math.hypot(x + 0.5 - (CX + 6), y + 0.5 - (GY + 14))
                if y >= GY + 14 or (dl < 12 and dr < 12):
                    S.px(x, y, '#5A3A2E' if (x - CX) % 4 else '#3E2620')
        S.comp(outline=OUT)
        # red phone box (left) and a lamp post + bench (right)
        P = Layer(cv)
        bx, by = 18, GY + 56
        P.rect(bx, by - 30, 12, 30, '#D8303A'); P.rect(bx - 1, by - 32, 14, 3, '#B8242E'); P.rect(bx + 1, by - 34, 10, 2, '#D8303A')
        for j in range(4):
            P.rect(bx + 2, by - 26 + j * 6, 8, 4, '#FFF4C8' if j == 0 else '#9CC4E0')
            P.px(bx + 5, by - 26 + j * 6, '#B8242E')
        P.rect(bx + 1, by - 29, 10, 2, '#2A1E26')
        P.comp(outline=OUT)
        Lp = Layer(cv)
        lx, ly = 172, GY + 60
        Lp.rect(lx, ly - 34, 2, 34, '#2E2A3A'); Lp.rect(lx - 3, ly - 40, 8, 6, '#FFE27A'); Lp.rect(lx - 4, ly - 41, 10, 1, '#2E2A3A'); Lp.rect(lx - 2, ly - 42, 6, 1, '#2E2A3A')
        Lp.rect(150, ly - 8, 16, 2, '#7A4A2E'); Lp.rect(150, ly - 12, 16, 2, '#7A4A2E'); Lp.rect(151, ly - 6, 1, 6, '#2E2A3A'); Lp.rect(164, ly - 6, 1, 6, '#2E2A3A')
        Lp.comp(outline=OUT)

    def backdrop(self, cv):
        sky_grad(cv, ['#8CC0E2', '#A2CCE6', '#BEDAEA', '#D6E6EA', '#E8ECE2', '#F0E8D4'])
        for c in [(20, 60, [(0, 0, 10), (12, -5, 13), (26, 0, 10), (38, 3, 7), (-10, 3, 7)]),
                  (140, 36, [(0, 0, 8), (11, -4, 11), (23, 0, 9), (33, 2, 6)]),
                  (100, 120, [(0, 0, 7), (9, -3, 9), (19, 1, 7)])]:
            pass  # clouds drift in the app
        tops = hills(cv, 262, 10, '#8EC08C', '#A8D4A0', '#5E9068', seed=13, freq=0.03)
        church(cv, 150, tops[150] + 2)
        tops = hills(cv, 286, 8, '#6EB062', '#90CA78', '#3F7F4C', seed=5, freq=0.05)
        # patchwork fields with hedgerows
        for x in range(cv.w):
            for y in range(tops[x] + 3, 330):
                if (x + y // 2) % 36 == 0 or (y - tops[x]) % 11 == 0:
                    px(cv, x, y, '#4E8E48')
        for (x, y) in ((30, 300), (38, 304), (150, 298), (160, 302), (172, 300)):
            sheep(cv, x, y)
        tops2 = hills(cv, 312, 6, '#5EA85A', '#86C86A', '#2E6A3E', seed=9, freq=0.07)
        for x in (6, 184):
            tree(cv, x, tops2[x] + 3, 1.5)


# ============================================================================ props

def sky_grad(cv, stops, steps=22):
    """stepped gradient (retro bands) interpolated between the stops, with a 2-row dither at each step"""
    cols = [hexc(c).astype(float) for c in stops]
    band = 330 / steps
    def col_at(k):
        t = k / (steps - 1) * (len(cols) - 1)
        i = min(len(cols) - 2, int(t)); f = t - i
        return (cols[i] * (1 - f) + cols[i + 1] * f).astype(np.uint8)
    for y in range(330):
        k = int(y / band)
        c = col_at(k)
        if y - k * band < 2 and k > 0:
            for x in range(cv.w):
                cv.a[y, x] = c if (x + y) % 2 else col_at(k - 1)
        else:
            cv.a[y, :] = c


def sun(cv, x, y, r, cols=('#FCEFC8', '#FFF4D2', '#FFF8E2')):
    for rr, c in zip((r, int(r * 0.73), int(r * 0.5)), cols):
        L = Layer(cv); L.ellipse(x, y, rr, rr, c); L.comp()


def pine(cv, x, y):
    L = Layer(cv)
    L.rect(x, y - 8, 2, 8, '#7A4A2E')
    for k, (dy, w) in enumerate(((-9, 12), (-14, 9), (-18, 6))):
        L.rect(x - w // 2 + 1, y + dy, w, 3, '#2E7A4E' if k % 2 else '#3E8E5A')
        L.rect(x - w // 2 + 2, y + dy, w - 4, 1, '#5DB06A')
    L.comp(outline='#1E4A32')


def sakura(cv, x, y, s=1.0):
    L = Layer(cv)
    h = int(6 * s)
    L.rect(x, y - h, 2, h, '#6E4430')
    r = 5.5 * s
    cy = y - h - r + 2
    for (dx, dy, k) in ((0, 0, 1), (-3, 1.5, 0.7), (3.5, 1.2, 0.7), (0, -2.5, 0.6)):
        L.ellipse(x + 1 + dx * s, cy + dy * s, r * k, r * k, '#F7B8CE')
    ys, xs = L.m.nonzero()
    rng = random.Random(x)
    for (yy, xx) in zip(ys, xs):
        if tuple(L.col[yy, xx]) == tuple(hexc('#F7B8CE')):
            if (xx - x) + (yy - cy) < -r * 0.5:
                L.col[yy, xx] = hexc('#FFE2EC')
            elif rng.random() < 0.12:
                L.col[yy, xx] = hexc('#E890B0')
    L.comp(outline='#B8607E')


def jhouse(cv, x, y, w=13):
    L = Layer(cv)
    L.rect(x, y - 6, w, 6, '#FFF8EC'); L.rect(x + w - 3, y - 6, 3, 6, '#E2D8C6')
    L.rect(x + 3, y - 4, 2, 3, '#6E4430'); L.rect(x + 8, y - 4, 2, 2, '#6E4430')
    for k in range(3):
        L.rect(x - 2 + k, y - 7 - k, w + 4 - 2 * k, 1, '#45506A' if k else '#5E6B86')
    L.px(x - 2, y - 8, '#45506A'); L.px(x + w + 1, y - 8, '#45506A')
    L.comp(outline=OUT)


def whitehouse(cv, x, y, w=11):
    L = Layer(cv)
    L.rect(x, y - 7, w, 7, '#FFFFFF'); L.rect(x + w - 3, y - 7, 3, 7, '#E6E2EC')
    L.rect(x - 1, y - 9, w + 2, 2, '#E0874E'); L.rect(x, y - 10, w, 1, '#B8633A')
    L.rect(x + 2, y - 5, 2, 2, '#2E5CB0'); L.rect(x + w - 5, y - 4, 2, 4, '#7A4A2E')
    L.comp(outline=OUT)


def windmill(cv, x, y):
    L = Layer(cv)
    for j in range(14):
        w = 3 + j // 4
        L.rect(x - w // 2, y - 14 + j, w, 1, '#FFFFFF' if j > 1 else '#2E2A3A')
    L.rect(x - 2, y - 16, 5, 3, '#2E2A3A')
    L.comp(outline=OUT)
    S = Layer(cv)
    for k in range(4):
        a = k * math.pi / 2 + 0.4
        for r in range(2, 11):
            S.px(int(x + math.cos(a) * r), int(y - 14 + math.sin(a) * r), '#7A4A2E')
    S.comp()


def olive(cv, x, y):
    L = Layer(cv)
    L.rect(x, y - 5, 2, 5, '#6E5A3E')
    L.ellipse(x + 1, y - 8, 6, 4, '#8A9A5A'); L.ellipse(x - 2, y - 7, 3.5, 3, '#8A9A5A')
    L.comp(outline='#4E5A30')


def cypress(cv, x, y):
    L = Layer(cv)
    for j in range(22):
        w = int(1 + 4 * math.sin(math.pi * (j + 1) / 23) ** 0.8)
        L.rect(x - w // 2, y - 22 + j, w + 1, 1, '#3E6E3A' if j % 3 else '#4E8A44')
    L.comp(outline='#22401E')


def orange_tree(cv, x, y):
    L = Layer(cv)
    L.rect(x - 4, y - 6, 9, 6, '#C9623E'); L.rect(x - 5, y - 7, 11, 2, '#E0874E')
    L.rect(x, y - 13, 2, 7, '#6E4430')
    L.ellipse(x + 1, y - 17, 7, 6, '#3E8E4A')
    L.comp(outline=OUT)
    rng = random.Random(x)
    for _ in range(7):
        px(cv, x + 1 + rng.randint(-5, 5), y - 17 + rng.randint(-4, 4), '#FF9A2E')


def church(cv, x, y):
    L = Layer(cv)
    L.rect(x, y - 8, 14, 8, '#D6D0C0'); L.rect(x + 14, y - 14, 6, 14, '#C8C2B2')
    for j in range(10):
        L.rect(x + 17 - j // 4, y - 15 - j, 1 + (j // 4) * 0 + max(1, 3 - j // 4), 1, '#8A8494')
    L.rect(x + 1, y - 10, 12, 2, '#8A8494')
    L.comp(outline=OUT)


def sheep(cv, x, y):
    sprite(cv, x, y, [".ww.", "wwwk", "k.k."], {'w': '#FFFFFF', 'k': '#3B2340'})


def clock(L, cx, cy, b):
    r = 8
    for y in range(cy - r - 1, cy + r + 2):
        for x in range(cx - r - 1, cx + r + 2):
            d = math.hypot(x + 0.5 - cx, y + 0.5 - cy)
            if d < r - 1:
                L.px(x, y, '#FFF8E6')
            elif d < r + 0.4:
                L.px(x, y, '#C9A04A')
            elif d < r + 1.4:
                L.px(x, y, '#3E3A4A')
    for k in range(12):
        a = k * math.pi / 6
        L.px(int(cx + math.cos(a) * (r - 2)), int(cy + math.sin(a) * (r - 2)), '#3E3A4A')
    for i in range(5):
        L.px(cx, cy - i, '#2A2638')
    for i in range(4):
        L.px(cx + i, cy, '#2A2638')


STYLES = {'ja': Japan(), 'es': Spain(), 'en': England()}
