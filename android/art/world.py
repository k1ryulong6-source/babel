"""v4 world pieces: sky, clouds, hills, trees, village, round tower, scaffold, little people."""
import math, random
from clean import *

OUT = '#3B2340'          # universal warm-purple outline

SKY = [(0, '#69B9E0'), (60, '#7EC6E6'), (120, '#96D2EA'), (175, '#B1DDEB'), (220, '#CFE8E6'), (255, '#EDEBCF'), (280, '#F8DDAE')]


def sky(cv, y1=300):
    for y in range(y1):
        c = SKY[0][1]
        for (yy, cc) in SKY:
            if y >= yy:
                c = cc
        hline(cv, 0, y, cv.w, c)


def cloud(cv, x, y, parts, seed=0):
    """parts: list of (dx, dy, r) puffs. 4-tone clean shading with outline"""
    L = Layer(cv)
    for (dx, dy, r) in parts:
        L.ellipse(x + dx, y + dy, r, r * 0.8, '#FFFFFF')
    m = L.m
    ys, xs = m.nonzero()
    if len(ys) == 0:
        return
    bot = ys.max()
    for (yy, xx) in zip(ys, xs):
        # shade by distance from bottom and from upper-left light
        k = (bot - yy)
        if k <= 1:
            L.col[yy, xx] = hexc('#A7A3D3')
        elif k <= 3:
            L.col[yy, xx] = hexc('#D2D0EC')
        elif not m[max(0, yy - 1), xx] or not m[yy, max(0, xx - 1)]:
            L.col[yy, xx] = hexc('#FFFFFF')
        else:
            L.col[yy, xx] = hexc('#F4F3FB')
    L.comp(outline='#8C86BF')


def hills(cv, base_y, amp, color, light, dark, seed, freq=0.045, trees=0, tree_cols=None):
    rng = random.Random(seed)
    L = Layer(cv)
    ph = rng.random() * 6
    tops = []
    for x in range(cv.w):
        t = base_y - amp * (0.55 * math.sin(x * freq + ph) + 0.3 * math.sin(x * freq * 2.3 + ph * 2) + 0.15 * math.sin(x * freq * 5.1))
        t = int(round(t))
        tops.append(t)
        for y in range(t, cv.h):
            c = color
            if y - t < 2:
                c = light
            L.px(x, y, c)
    L.comp(outline=dark)
    return tops


def tree(cv, x, y, s=1.0, cols=('#3E8E4A', '#5DB054', '#8FD36A', '#2B5E3A')):
    """lollipop/bushy tree, feet at (x,y)"""
    L = Layer(cv)
    h = int(5 * s)
    L.rect(x, y - h, 2, h, '#7A4A2E')
    r = 4.5 * s
    cy = y - h - r + 2
    L.ellipse(x + 1, cy, r, r, cols[0])
    L.ellipse(x - 2 * s + 1, cy + 1.5 * s, r * 0.7, r * 0.7, cols[0])
    L.ellipse(x + 3 * s + 1, cy + 1.2 * s, r * 0.7, r * 0.7, cols[0])
    # highlights upper-left
    ys, xs = L.m.nonzero()
    for (yy, xx) in zip(ys, xs):
        if tuple(L.col[yy, xx]) == tuple(hexc(cols[0])):
            dx, dy = xx - (x + 1), yy - cy
            if dx + dy < -r * 0.6:
                L.col[yy, xx] = hexc(cols[2])
            elif dx + dy < r * 0.2:
                L.col[yy, xx] = hexc(cols[1])
    L.comp(outline=cols[3])


def house(cv, x, y, w=12, roof='#E0664A', roofd='#B8483A', wall='#F6E4C2', walld='#D9BE94'):
    L = Layer(cv)
    L.rect(x, y - 7, w, 7, wall)
    L.rect(x + w - 3, y - 7, 3, 7, walld)
    for k in range(4):
        L.rect(x - 1 + k, y - 8 - k, w + 2 - 2 * k, 1, roof if k < 2 else roofd)
    L.rect(x + 2, y - 5, 2, 2, '#5A7FB0')
    L.rect(x + w - 6, y - 4, 2, 4, '#8A5A3A')
    L.comp(outline=OUT)


# ------------------------------------------------------------------ the tower

class Tower:
    """round brick tower with hue-shifted flat bands"""
    def __init__(self, cv, cx=97, pal=None):
        self.cv, self.cx = cv, cx
        self.pal = pal or {
            'b': ['#F09A6A', '#DB7148', '#B6503F', '#86394A'],      # brick: light, mid, shadow, deep
            'm': ['#F7D2A8', '#E6AE86', '#B07668', '#6E3A50'],      # mortar per band
            's': ['#FFF1D2', '#F2D7A6', '#CDA678', '#93705E'],      # stone trim per band
        }

    def band(self, u):
        if u < -0.62:
            return 0
        if u < 0.28:
            return 1
        if u < 0.72:
            return 2
        return 3

    def arc(self, x, R):
        u = max(-0.999, min(0.999, (x + 0.5 - self.cx) / R))
        return u, math.asin(u) * R

    def wall(self, L, top, bot, R, fid, built=None):
        L_BR = 9.0
        for x in range(self.cx - R, self.cx + R):
            u, s = self.arc(x, R)
            _, sp = self.arc(x - 1, R)
            b = self.band(u)
            for y in range(top, bot):
                yr = y - top
                if built and not built(u, bot - 1 - y):
                    continue
                course, row = yr // 4, yr % 4
                off = (course % 2) * 4.5 + fid * 3
                bi = math.floor((s + off) / L_BR)
                joint = math.floor((sp + off) / L_BR) != bi
                if row == 3 or joint:
                    c = self.pal['m'][b]
                else:
                    h = (bi * 7919 + course * 104729 + fid * 31) % 17
                    bb = b
                    if h == 0 and b < 3:
                        bb = b + 1
                    elif h == 1 and b > 0:
                        bb = b - 1
                    c = self.pal['b'][bb]
                    if row == 0 and bb > 0 and b < 2:
                        c = self.pal['b'][bb - 1]
                L.px(x, y, c)

    def ledge(self, L, y, R, h=4):
        R2 = R + 3
        for x in range(self.cx - R2, self.cx + R2):
            u, s = self.arc(x, R2)
            b = self.band(u)
            st = self.pal['s']
            L.px(x, y, st[max(0, b - 1)])
            L.px(x, y + 1, st[b])
            L.px(x, y + 2, st[min(3, b + 1)] if int(s) % 4 else self.pal['m'][3])
            L.px(x, y + 3, self.pal['m'][3])

    def window(self, L, sc, top, R, lit=False, flowers=True, seed=0):
        th = sc / R
        if abs(th) > 1.0:
            return
        x1 = self.cx + math.sin((sc - 5) / R) * R
        x2 = self.cx + math.sin((sc + 5) / R) * R
        xa, xb = int(round(x1)), int(round(x2))
        w = xb - xa
        if w < 4:
            return
        b = self.band(math.sin(th))
        wt, wb = top + 9, top + 28
        rad = w / 2
        frame = ['#B27848', '#9A6038', '#7A4A2E', '#5A3424'][b]
        for y in range(wt - 2, wb + 1):
            for x in range(xa - 1, xb + 1):
                if y >= wt + rad:
                    inside = xa <= x < xb
                    ring = x in (xa - 1, xb)
                else:
                    d = math.hypot(x + 0.5 - (xa + rad), y + 0.5 - (wt + rad))
                    inside, ring = d < rad - 0.2, rad - 0.2 <= d < rad + 1.1
                if inside:
                    t = (y - wt) / (wb - wt)
                    if lit:
                        c = '#FFE9A0' if t > 0.6 else ('#FFD070' if t > 0.3 else '#F2A65A')
                    else:
                        c = '#BFE8F4' if t < 0.25 else ('#7FC4E0' if t < 0.7 else '#5C9CC8')
                        if (x - xa) - (y - wt) * 0.6 in (1, 2) and t < 0.7:
                            c = '#FFFFFF'
                    L.px(x, y, c)
                elif ring:
                    L.px(x, y, frame)
        mid = (xa + xb) // 2
        for y in range(int(wt + rad), wb):
            L.px(mid, y, frame)
        L.rect(xa, int(wt + rad) + 5, w, 1, frame)
        # sill + flower box
        L.rect(xa - 2, wb, w + 4, 1, self.pal['s'][b])
        if flowers:
            L.rect(xa - 1, wb + 1, w + 2, 3, ['#C9844E', '#AE6A3C', '#8A5030', '#663A26'][b])
            rng = random.Random(seed)
            for i in range(w + 2):
                L.px(xa - 1 + i, wb, '#5DB054' if i % 2 else '#3E8E4A')
                if rng.random() < 0.45:
                    L.px(xa - 1 + i, wb - 1, rng.choice(['#FF6F91', '#FFD34E', '#FFFFFF', '#FF8A5C']))

    def ramp(self, L, top, R, fid, people=True):
        for x in range(self.cx - R, self.cx + R):
            u, s = self.arc(x, R)
            b = self.band(u)
            yb = int(top + 33 - (s / R + 1.0) * 14)
            st = self.pal['s']
            L.px(x, yb - 5, st[max(0, b - 1)])
            L.px(x, yb - 4, st[b])
            L.px(x, yb - 3, st[b])
            L.px(x, yb - 2, st[min(3, b + 1)])
            L.px(x, yb - 1, self.pal['m'][3])
            L.px(x, yb, self.pal['b'][3])
            if int(s) % 5 == 0:
                L.px(x, yb - 6, st[b]); L.px(x, yb - 7, st[max(0, b - 1)])
        return

    def people_on_ramp(self, cv, top, R, fid, every=58):
        for k, x in enumerate(range(self.cx - R + 10, self.cx + R - 8)):
            u, s = self.arc(x, R)
            if int(s + fid * 11) % every == 0:
                yb = int(top + 33 - (s / R + 1.0) * 14) - 6
                chibi(cv, x, yb, ['#4F7BD8', '#E2584E', '#56B85C', '#B061C9', '#F2A23A'][(k + fid) % 5])


def chibi(cv, x, y, shirt='#4F7BD8', hair='#5A3424', carry=None):
    """Nitrome-ish tiny person, 5x8, feet at (x, y)"""
    rows = [
        ".hhh.",
        "hhhhh",
        "hfeff",
        ".fff.",
        "sSSSs",
        ".SSS.",
        ".p.p.",
        ".k.k.",
    ]
    pal = {'h': hair, 'f': '#FFD2A6', 'e': '#2A1830', 'S': shirt, 's': '#FFD2A6', 'p': '#4A3A5A', 'k': '#2A1830'}
    L = Layer(cv)
    for j, row in enumerate(rows):
        for i, ch in enumerate(row):
            if ch in pal:
                L.px(x - 2 + i, y - 7 + j, pal[ch])
    if carry:
        L.rect(x + 2, y - 4, 3, 2, carry)
    L.comp(outline=OUT)


def scaffold_pole(L, x, y0, y1):
    for y in range(y0, y1):
        L.px(x, y, '#D9A066'); L.px(x + 1, y, '#A86E3E')
        if (y - y0) % 14 == 0:
            L.rect(x - 1, y, 4, 2, '#F2D79A')


def plank(L, x, y, w):
    L.rect(x, y, w, 1, '#F2C27E'); L.rect(x, y + 1, w, 2, '#C98A4E')
    for i in range(0, w, 8):
        L.px(x + i, y + 1, '#9A6038')


def torch(cv, x, y):
    sprite(cv, x - 1, y - 6, [
        ".y.",
        "yoy",
        "oro",
        ".o.",
        "bbb",
        ".w.",
        ".w.",
    ], {'y': '#FFF2A0', 'o': '#FFB43A', 'r': '#FF6A3A', 'b': '#5A5A70', 'w': '#7A4A2E'})


def bird(cv, x, y):
    sprite(cv, x, y, ["k...k", ".k.k.", "..k.."], {'k': '#3B2340'})
