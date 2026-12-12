"""Exports the v9 home-scene art (v8 scene + sunset) into the app.

    python3 build.py            # writes ../../app/src/main/res/drawable-nodpi/w_*.png

Sources in src/ are the v8 images (floors already edge-shaded by edges.py, props cut by props.py).
Everything is graded to dusk (dusk.py); skies are rebuilt by sky.py; the stage tiers, the door at the tower's foot
and the wooden gate leaves are drawn here.
"""
import os
import sys

import numpy as np
from PIL import Image

sys.path.insert(0, os.path.dirname(__file__))
from dusk import grade  # noqa: E402
import sky  # noqa: E402
import extra  # noqa: E402

HERE = os.path.dirname(os.path.abspath(__file__))
SRC = os.path.join(HERE, 'src')
OUT = os.path.join(HERE, '..', '..', 'app', 'src', 'main', 'res', 'drawable-nodpi')
LANGS = ['ja', 'es', 'en']


def rgba(p):
    return np.array(Image.open(p).convert('RGBA'))


def save(a, name):
    im = a if isinstance(a, Image.Image) else Image.fromarray(a)
    im.save(os.path.join(OUT, name + '.png'), optimize=True)


def seam_cut(row, w):
    """Narrows one floor row (RGBA, 390 wide cell) by w px: removes the w columns whose removal leaves the least
    visible seam, searched in the middle third, so the edges (and their cylinder shading) stay intact."""
    H, W = row.shape[:2]
    best, bx = None, None
    a = row.astype(int)
    for x in range(W // 3, 2 * W // 3 - w):
        d = np.abs(a[:, x - 1] - a[:, x + w]).sum()
        if best is None or d < best:
            best, bx = d, x
    out = np.zeros_like(row)
    left = row[:, :bx]
    right = row[:, bx + w:]
    joined = np.concatenate([left, right], axis=1)
    off = w // 2
    out[:, off:off + joined.shape[1]] = joined
    return out


def floors(lang):
    a = rgba(os.path.join(SRC, f'floors_{lang}.png'))   # 1170 x 960: 3 kinds x 8 rows of 120
    rows = [a]
    last = a[7 * 120:8 * 120]
    for extra_w in (8, 16):                              # rows 9 and 10 (radius 48, 46 world px)
        r = np.zeros_like(last)
        for k in range(3):
            cell = last[:, k * 390:(k + 1) * 390]
            r[:, k * 390:(k + 1) * 390] = seam_cut(cell, extra_w)
        rows.append(r)
    return grade(np.concatenate(rows, axis=0))


def main():
    os.makedirs(OUT, exist_ok=True)
    for l in LANGS:
        save(sky.make(os.path.join(SRC, f'sky_{l}.png'), l), f'w_sky_{l}')
        save(floors(l), f'w_floors_{l}')
        save(grade(rgba(os.path.join(SRC, f'ground_{l}.png'))), f'w_ground_{l}')
        save(grade(rgba(os.path.join(SRC, f'props_{l}.png'))), f'w_props_{l}')
        base, tier = extra.base_and_tier(l)
        save(grade(base), f'w_base_{l}')
        save(grade(tier), f'w_tier_{l}')
        top, bot = extra.gate(l)
        save(top, f'w_gate_t_{l}')
        save(bot, f'w_gate_b_{l}')
    for i in range(3):
        save(grade(rgba(os.path.join(SRC, f'cloud_{i}.png'))), f'w_cloud_{i}')
    for n in ['cream', 'white', 'paper', 'orange', 'green', 'gold', 'good', 'bad', 'dark', 'wood', 'pop', 'ja', 'es', 'en']:
        save(rgba(os.path.join(SRC, 'ui', f'{n}.png')), f'ui_{n}')


if __name__ == '__main__':
    main()
