"""Growing-tower assets (v0.3). Usage: python3 export_tower.py <res/drawable-nodpi> <assets/scene> [preview.png]

Per language <l>:
  bg_<l>.png            backdrop (opaque, 195x422, fixed to the screen)
  base_<l>.png          foundation + plaza props (RGBA); its row BASE_TOP sits at the bottom of floor 0
  floor_<l>_<v>.png     one storey, FH tall (RGBA); v = 0,1 alternate, 2 = special (clock etc.)
  cap_<l>_<v>.png       cornice/eaves + outside decorations of a finished storey (RGBA); row CAP_TOP = storey top
  rig_<l>.png           scaffold + crane beam + plank + brick pile around the storey under construction
  people_<l>.png        4 builders x 16 frames + 1 pet row (12x16 cells)
  tower.json            geometry, brick cells per lesson (rects relative to the storey), crane, ramps
"""
import json, math, os, sys
import numpy as np
from PIL import Image
from clean import *
from world import OUT
from towers import STYLES, CX, R, FH, GY, KEY, arc, band_of, ramp_y
import people

RES, ASSETS = sys.argv[1], sys.argv[2]
PREVIEW = sys.argv[3] if len(sys.argv) > 3 else None
os.makedirs(RES, exist_ok=True); os.makedirs(ASSETS, exist_ok=True)
N = 6
CAP_TOP, CAP_H = 14, 52
RIG_UP = 62                      # rig image starts this far above the storey top
BASE_TOP = 40                    # rows of base image above GY (gate tops, trees)


def rgba(cv):
    a = cv.a
    alpha = np.where((a == hexc(KEY)).all(-1), 0, 255).astype(np.uint8)
    return Image.fromarray(np.dstack([a, alpha]), 'RGBA')


def save(img, name):
    img.save(os.path.join(RES, name + '.png'), optimize=True)
    return img


# drifting clouds (shared)
from world import cloud
clouds = [
    (30, 70, [(0, 0, 9), (10, -4, 11), (22, 0, 9), (32, 3, 6), (-9, 3, 6)]),
    (150, 40, [(0, 0, 7), (9, -3, 9), (19, 1, 7), (-7, 2, 5)]),
    (168, 150, [(0, 0, 6), (8, -3, 8), (17, 1, 6)]),
    (18, 190, [(0, 0, 5), (7, -2, 7), (15, 1, 5)]),
]
cloud_meta = []
for i, (x, y, parts) in enumerate(clouds):
    c = Canvas(bg=KEY); cloud(c, x, y, parts)
    im = rgba(c); bb = im.getbbox()
    im.crop(bb).save(os.path.join(RES, f'cloud_{i}.png'), optimize=True)
    cloud_meta.append([bb[0], bb[1], bb[2] - bb[0], bb[3] - bb[1]])

meta = {'clouds': cloud_meta, 'cx': CX, 'r': R, 'fh': FH, 'gy': GY, 'capTop': CAP_TOP, 'rigUp': RIG_UP, 'baseTop': BASE_TOP,
        'cell': [people.CW, people.CH], 'langs': {}}
SURF = {'ja': 3, 'es': 5, 'en': 4}
VARIANTS = 3
prev = {}

for lang, st in STYLES.items():
    m = {'surf': SURF[lang], 'brick': st.brick, 'variants': VARIANTS}
    # backdrop
    cv = Canvas(); cv.a[:] = hexc('#6DB46A')
    st.backdrop(cv)
    save(Image.fromarray(cv.a), f'bg_{lang}')
    prev[('bg', lang)] = Image.fromarray(cv.a).convert('RGBA')
    # base
    full = Canvas(bg=KEY)
    st.base(full)
    base = rgba(full).crop((0, GY - BASE_TOP, 195, 422))
    prev[('base', lang)] = save(base, f'base_{lang}')
    # storeys
    cells_all = None
    for v in range(VARIANTS):
        cv = Canvas(h=FH, bg=KEY)
        L = Layer(cv)
        cells = {}
        for x in range(CX - R, CX + R):
            u, s = arc(x)
            b = band_of(u)
            for y in range(FH):
                c, cell = st.wall_px(s, y, b, v)
                L.px(x, y, c)
                cells.setdefault(cell, []).append((x, y))
        st.windows(L, v)
        st.ramp(L)
        L.comp(outline=OUT)
        prev[('floor', lang, v)] = save(rgba(cv), f'floor_{lang}_{v}')
        if v == 0:
            cells_all = cells
        cap = Canvas(h=CAP_H, bg=KEY)
        Lc = Layer(cap)
        st.cap(Lc, v, top=CAP_TOP)
        Lc.comp(outline=OUT)
        prev[('cap', lang, v)] = save(rgba(cap), f'cap_{lang}_{v}')
    # lesson chunks: masonry cells in a staircase order (bottom-left first), split into 6
    def key(item):
        pts = item[1]
        xm = sum(p[0] for p in pts) / len(pts); ym = sum(p[1] for p in pts) / len(pts)
        return (1 - ym / FH) + (xm - (CX - R)) / (2 * R) * 1.1
    order = sorted(cells_all.items(), key=key)
    total = len(order)
    chunks = []
    for k in range(N):
        a, b = round(total * k / N), round(total * (k + 1) / N)
        rects = []
        for (_, pts) in order[a:b]:
            xs = [p[0] for p in pts]; ys = [p[1] for p in pts]
            rects.append([min(xs) - 1, min(ys) - 1, max(xs) - min(xs) + 3, max(ys) - min(ys) + 3])
        chunks.append(rects)
    m['chunks'] = chunks
    # rig: scaffold poles, crane beam, plank, brick pile, mortar tub
    rig = Canvas(h=RIG_UP + FH, bg=KEY)
    S = Layer(rig)
    st.scaffold(S, CX - R - 6, 0, RIG_UP + FH)
    st.scaffold(S, CX + R + 4, 0, RIG_UP + FH)
    for x in range(CX - R - 6, CX + 34):
        S.px(x, 0, '#F2C27E'); S.px(x, 1, '#C98A4E'); S.px(x, 2, '#C98A4E')
    for x in range(CX - R - 4, CX + 30, 6):
        for k in range(4):
            S.px(x + k, 3 + k, '#A86E3E')
    S.rect(CX - R - 4, 6, CX + 32 - (CX - R - 4), 1, '#A86E3E')
    S.rect(CX + R - 18, RIG_UP + 22, 26, 1, '#F2C27E'); S.rect(CX + R - 18, RIG_UP + 23, 26, 2, '#C98A4E')
    S.comp(outline=OUT)
    B = Layer(rig)
    by = RIG_UP + FH - 4
    for i in range(4):
        B.rect(CX + 34 + i * 5, by, 4, 3, st.brick[1]); B.px(CX + 34 + i * 5, by, st.brick[0])
    B.rect(CX + 36, by - 3, 8, 3, st.brick[1]); B.rect(CX + 36, by - 3, 8, 1, st.brick[0])
    B.rect(CX + 52, by - 1, 6, 4, '#8A5A3A'); B.rect(CX + 53, by - 2, 4, 1, '#E8E2D8')
    B.comp(outline=OUT)
    prev[('rig', lang)] = save(rgba(rig), f'rig_{lang}')
    m['crane'] = {'x': CX + 28, 'y0': 3, 'hook': 32}     # relative to the rig top
    m['pile'] = CX + 32
    # people
    sh = people.sheet(lang, KEY)
    prev[('people', lang)] = save(rgba(sh), f'people_{lang}')
    meta['langs'][lang] = m

json.dump(meta, open(os.path.join(ASSETS, 'tower.json'), 'w'), separators=(',', ':'))
print('ok', {l: [len(c) for c in v['chunks']] for l, v in meta['langs'].items()})

if PREVIEW:
    # a quick composite per language: 4 finished storeys, one half built, rig on top
    outs = []
    for lang in STYLES:
        im = prev[('bg', lang)].copy()
        base = prev[('base', lang)]
        im.alpha_composite(base, (0, GY - BASE_TOP))
        nf = 5
        tops = [GY - (i + 1) * FH for i in range(nf)]
        chunks = meta['langs'][lang]['chunks']
        for i, t in enumerate(tops):
            fl = prev[('floor', lang, 2 if i == 2 else i % 2)]
            if i < nf - 1:
                im.alpha_composite(fl, (0, t))
            else:
                ghost = fl.copy(); a = np.array(ghost); a[..., 3] = (a[..., 3] * 0.22).astype(np.uint8)
                im.alpha_composite(Image.fromarray(a), (0, t))
                for k in range(3):
                    for (x, y, w, h) in chunks[k]:
                        im.alpha_composite(fl.crop((x, y, x + w, y + h)), (x, t + y))
        for i, t in enumerate(tops[:-1]):
            im.alpha_composite(prev[('cap', lang, 2 if i == 2 else i % 2)], (0, t - CAP_TOP))
        im.alpha_composite(prev[('rig', lang)], (0, tops[-1] - RIG_UP))
        pp = prev[('people', lang)]
        for r in range(5):
            for f in (0, 2, 6, 10, 13):
                cell = pp.crop((f * 12, r * 16, f * 12 + 12, r * 16 + 16))
                im.alpha_composite(cell, (8 + f * 11, 380 - (4 - r) * 0 + 0 if False else 360 + (r % 2) * 0))
        outs.append(im)
    W = Image.new('RGBA', (195 * 3, 422))
    for i, im in enumerate(outs):
        W.alpha_composite(im, (195 * i, 0))
    W = W.resize((195 * 3 * 2, 422 * 2), Image.NEAREST)
    W.save(PREVIEW)
    # sprite sheets enlarged
    for lang in STYLES:
        pp = prev[('people', lang)]
        bg = Image.new('RGBA', pp.size, (120, 180, 220, 255)); bg.alpha_composite(pp)
        bg.resize((pp.width * 4, pp.height * 4), Image.NEAREST).save(PREVIEW.replace('.png', f'_people_{lang}.png'))
