"""Clean, saturated, outlined pixel art helpers (v4 style: flat hue-shifted ramps, no noise, chunky outlines)."""
import math, random
import numpy as np
from PIL import Image

W, H = 195, 422


def hexc(h):
    h = h.lstrip('#')
    return np.array([int(h[i:i + 2], 16) for i in (0, 2, 4)], dtype=np.uint8)


class Canvas:
    def __init__(self, w=W, h=H, bg='#000000'):
        self.w, self.h = w, h
        self.a = np.zeros((h, w, 3), np.uint8)
        self.a[:] = hexc(bg)

    def save(self, path, scale=2):
        img = Image.fromarray(self.a)
        img.resize((self.w * scale, self.h * scale), Image.NEAREST).save(path, optimize=True)


class Layer:
    """an object drawn with colours + mask, composited with an auto outline"""
    def __init__(self, cv):
        self.cv = cv
        self.col = np.zeros_like(cv.a)
        self.m = np.zeros((cv.h, cv.w), bool)

    def px(self, x, y, c):
        if 0 <= x < self.cv.w and 0 <= y < self.cv.h:
            self.col[y, x] = hexc(c) if isinstance(c, str) else c
            self.m[y, x] = True

    def rect(self, x, y, w, h, c):
        x0, y0, x1, y1 = max(0, x), max(0, y), min(self.cv.w, x + w), min(self.cv.h, y + h)
        if x1 > x0 and y1 > y0:
            self.col[y0:y1, x0:x1] = hexc(c)
            self.m[y0:y1, x0:x1] = True

    def ellipse(self, cx, cy, rx, ry, c):
        for y in range(int(cy - ry) - 1, int(cy + ry) + 2):
            for x in range(int(cx - rx) - 1, int(cx + rx) + 2):
                if ((x + 0.5 - cx) / rx) ** 2 + ((y + 0.5 - cy) / ry) ** 2 <= 1:
                    self.px(x, y, c)

    def comp(self, outline=None, inner_only=False, thick=1):
        a = self.cv.a
        if outline:
            m = self.m
            d = m.copy()
            for _ in range(thick):
                e = d.copy()
                e[1:, :] |= d[:-1, :]; e[:-1, :] |= d[1:, :]; e[:, 1:] |= d[:, :-1]; e[:, :-1] |= d[:, 1:]
                d = e
            ring = d & ~m
            a[ring] = hexc(outline)
        a[self.m] = self.col[self.m]


def px(cv, x, y, c):
    if 0 <= x < cv.w and 0 <= y < cv.h:
        cv.a[y, x] = hexc(c) if isinstance(c, str) else c


def rect(cv, x, y, w, h, c):
    x0, y0, x1, y1 = max(0, x), max(0, y), min(cv.w, x + w), min(cv.h, y + h)
    if x1 > x0 and y1 > y0:
        cv.a[y0:y1, x0:x1] = hexc(c)


def hline(cv, x, y, w, c):
    rect(cv, x, y, w, 1, c)


def sprite(cv, x, y, rows, pal):
    for j, row in enumerate(rows):
        for i, ch in enumerate(row):
            if ch in pal:
                px(cv, x + i, y + j, pal[ch])


def blend(cv, x, y, w, h, c, k):
    x0, y0, x1, y1 = max(0, x), max(0, y), min(cv.w, x + w), min(cv.h, y + h)
    if x1 > x0 and y1 > y0:
        cv.a[y0:y1, x0:x1] = (cv.a[y0:y1, x0:x1] * (1 - k) + hexc(c) * k).astype(np.uint8)


# ------------------------------------------------------------------ chunky UI

def panel(cv, x, y, w, h, fill='#FFF3D6', edge='#E9CFA2', dark='#3B2340', light='#FFFFFF', shadow=True):
    """Nitrome-ish chunky panel: 2px dark outline with stepped corners, bevel, drop shadow"""
    if shadow:
        for j in range(h):
            for i in range(w):
                if not corner_cut(i, j, w, h, 3):
                    px(cv, x + i + 2, y + j + 3, '#1C1028')
    for j in range(h):
        for i in range(w):
            c = corner_cut(i, j, w, h, 3)
            if c:
                continue
            ring = corner_cut(i, j, w, h, 3, inset=2)
            if ring:
                px(cv, x + i, y + j, dark)
            else:
                px(cv, x + i, y + j, fill)
    # bevel
    hline(cv, x + 4, y + 2, w - 8, light)
    hline(cv, x + 4, y + h - 4, w - 8, edge)
    hline(cv, x + 4, y + h - 3, w - 8, edge)


def corner_cut(i, j, w, h, r, inset=0):
    """True if (i,j) is outside a stepped-rounded rect shrunk by inset"""
    ii, jj = i - inset, j - inset
    ww, hh = w - 2 * inset, h - 2 * inset
    if ii < 0 or jj < 0 or ii >= ww or jj >= hh:
        return True
    cut = [3, 1, 1] if r == 3 else [2, 1]
    for k, c in enumerate(cut):
        for (cy, flip) in ((k, False), (hh - 1 - k, False)):
            if jj == cy and (ii < c or ii >= ww - c):
                return True
    return False


def button(cv, x, y, w, h, base='#F28A2E', light='#FFC15E', dark='#C25A1E', outline='#3B2340'):
    for j in range(h):
        for i in range(w):
            if corner_cut(i, j, w, h, 2):
                continue
            if corner_cut(i, j, w, h, 2, inset=2):
                px(cv, x + i, y + j, outline)
            elif j < h - 6:
                px(cv, x + i, y + j, base)
            else:
                px(cv, x + i, y + j, dark)
    hline(cv, x + 4, y + 3, w - 8, light)
    hline(cv, x + 3, y + 4, 2, light)
    # shine dots
    px(cv, x + w - 6, y + 4, '#FFFFFF'); px(cv, x + w - 8, y + 4, '#FFFFFF')
    for i in range(w - 2):
        px(cv, x + 1 + i, y + h, '#1C1028')
