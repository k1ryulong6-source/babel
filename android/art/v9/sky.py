"""Dusk skies (style v9 = v8 scene + the sunset sky of style B).

The v8 daytime sky is found by flood-filling from the top through colours sampled on the image edges (plus the old
sun disc), replaced by B's sunset bands (Bayer-dithered), and everything else (mountains, sea, hills) gets the dusk
grade. A low sun sits at the upper left, with a few pink streak clouds and early stars.
"""
import math
from collections import deque

import numpy as np
from PIL import Image

from dusk import grade

B4 = np.array([[0, 8, 2, 10], [12, 4, 14, 6], [3, 11, 1, 9], [15, 7, 13, 5]]) / 16.0
SKY = ['#2E3470', '#3E4C8C', '#5E5CA4', '#8A6CB0', '#B97AAE', '#E2939E', '#F7B096', '#FFD39A', '#FFE9BE']
SK = [np.array([int(c[1:3], 16), int(c[3:5], 16), int(c[5:7], 16)]) for c in SKY]
HOR = 660
# per language: rows of the left / right edge that are still sky, and the old sun (centre, radius incl. halo)
CFG = {
    'ja': dict(left=430, right=620, sun=(314, 240, 58)),
    'es': dict(left=590, right=590, sun=(304, 190, 66)),
    'en': dict(left=590, right=595, sun=(80, 260, 50)),
}


def band(y, x):
    v = min(len(SK) - 1.0001, max(0, y / HOR * (len(SK) - 1)))
    i = int(v) + (1 if v % 1 > B4[y % 4][x % 4] else 0)
    return SK[min(i, len(SK) - 1)]


def make(src, lang):
    cfg = CFG[lang]
    a = np.array(Image.open(src).convert('RGBA'))
    H, W = a.shape[:2]
    key = lambda p: (int(p[0]) << 16) | (int(p[1]) << 8) | int(p[2])
    S = set()
    for y in range(cfg['left']):
        S.add(key(a[y, 2])); S.add(key(a[y, 3]))
    for y in range(cfg['right']):
        S.add(key(a[y, W - 2])); S.add(key(a[y, W - 1]))
    sx, sy, sr = cfg['sun']
    yy, xx = np.mgrid[0:H, 0:W]
    sunm = (xx - sx) ** 2 + (yy - sy) ** 2 <= sr * sr
    k = (a[..., 0].astype(np.int64) << 16) | (a[..., 1].astype(np.int64) << 8) | a[..., 2].astype(np.int64)
    ok = np.isin(k, np.array(sorted(S), dtype=np.int64)) | sunm
    sky = np.zeros((H, W), bool)
    q = deque()
    for x in range(W):
        if ok[0, x]:
            sky[0, x] = True; q.append((0, x))
    while q:
        y, x = q.popleft()
        for dy, dx in ((1, 0), (-1, 0), (0, 1), (0, -1)):
            Y, X = y + dy, x + dx
            if 0 <= Y < H and 0 <= X < W and not sky[Y, X] and ok[Y, X]:
                sky[Y, X] = True; q.append((Y, X))
    out = grade(a)
    for y in range(H):
        for x in range(W):
            if sky[y, x]:
                out[y, x, :3] = band(y, x); out[y, x, 3] = 255

    def put(x, y, c):
        if 0 <= x < W and 0 <= y < H and sky[y, x]:
            out[y, x, :3] = c

    def streak(x0, y0, w):
        for i in range(w):
            th = 2 + int(3 * math.sin(i / w * math.pi))
            for j in range(th):
                put(x0 + i, y0 - j, (242, 168, 176) if j < th - 1 else (255, 208, 192))

    for (x0, y0, w) in [(150, 120, 170), (-30, 210, 160), (220, 300, 150), (40, 380, 120), (260, 430, 110), (10, 470, 80)]:
        streak(x0, y0, w)
    for (x, y) in [(30, 20), (120, 44), (210, 14), (300, 60), (360, 30), (170, 90), (60, 110)]:
        put(x, y, (200, 208, 255))
    # the low sun, upper left
    sx, sy, sr = 64, 330, 28
    for y in range(sy - sr - 22, sy + sr + 22):
        for x in range(max(0, sx - sr - 22), sx + sr + 22):
            if not (0 <= y < H and x < W and sky[y, x]):
                continue
            d = math.hypot(x - sx, y - sy)
            if d < sr:
                out[y, x, :3] = (255, 246, 218) if d < sr - 7 or (x + y) % 2 else (255, 233, 168)
            elif d < sr + 4:
                out[y, x, :3] = (255, 233, 168)
            elif d < sr + 20 and B4[y % 4][x % 4] < (1 - (d - sr - 4) / 16) * .5:
                out[y, x, :3] = (255, 216, 160)
    return Image.fromarray(out).convert('RGB')
