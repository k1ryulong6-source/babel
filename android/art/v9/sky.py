"""Finds the open sky of the v8 daytime pictures (light.py paints the sunset into it): a flood fill from the top
through the colours sampled on the picture's edges, plus the old sun disc. The rest gets the dusk grade."""
from collections import deque

import numpy as np
from PIL import Image

from dusk import grade

# per language: rows of the left / right edge that are still sky, and the old sun (centre, radius incl. halo)
CFG = {
    'ja': dict(left=430, right=620, sun=(314, 240, 58)),
    'es': dict(left=590, right=590, sun=(304, 190, 66)),
    'en': dict(left=590, right=595, sun=(80, 260, 50)),
}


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
    pale = (a[..., 0] > 250) & (a[..., 1] > 205) & (np.abs(a[..., 1].astype(int) - a[..., 2]) < 12) & (yy > 600)   # the horizon
    ok = np.isin(k, np.array(sorted(S), dtype=np.int64)) | sunm
    if lang != 'es': ok |= pale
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
    return grade(a), sky
