"""Layered, animatable tower scene for the app (v4 daytime style).

Writes into <res>/drawable-nodpi and <assets>/scene:
  scene_bg.png              sky, sun, hills, trees, village (opaque)
  cloud_0..3.png            drifting clouds (RGBA, cropped)
  tower_<lang>.png          finished floors below the build floor (RGBA, full 195x422)
  top_<lang>_<k>.png        the floor under construction after k of 6 lessons (RGBA, full size)
  front_<lang>.png          scaffold, crane beam, brick pile drawn over the build floor (RGBA)
  sprites.png               chibi frames (walk/carry/hammer x 5 shirts), 7x10 cells
  scene.json                brick rects per lesson chunk (build order), geometry for the animations
"""
import json, math, os, random, sys
import numpy as np
from PIL import Image
from clean import *
from world import *
from export_app import PALS

RES, ASSETS = sys.argv[1], sys.argv[2]
os.makedirs(RES, exist_ok=True); os.makedirs(ASSETS, exist_ok=True)
KEY = '#FF00FF'
CUR, FH = 118, 38
N = 6


def rgba(cv):
    a = cv.a
    alpha = np.where((a == hexc(KEY)).all(-1), 0, 255).astype(np.uint8)
    return Image.fromarray(np.dstack([a, alpha]), 'RGBA')


def save(img, name):
    img.save(os.path.join(RES, name + '.png'), optimize=True)


# ---------------------------------------------------------------- background
cv = Canvas()
sky(cv, cv.h)
for r, c in ((26, '#FCEFC8'), (19, '#FFF4D2'), (13, '#FFF8E2')):
    L = Layer(cv); L.ellipse(162, 236, r, r, c); L.comp()
hills(cv, 262, 10, '#9CC9C4', '#B9DCD2', '#6E9AA8', seed=3, freq=0.03)
tops = hills(cv, 284, 9, '#7CBF6A', '#A3D97C', '#3F7F4C', seed=5, freq=0.05)
for x in (6, 22, 40, 150, 168, 186):
    tree(cv, x, tops[x] + 3, 0.9)
for x in (52, 132):
    house(cv, x, tops[x] + 3)
tops2 = hills(cv, 310, 6, '#5EA85A', '#86C86A', '#2E6A3E', seed=9, freq=0.07)
for x in (12, 30, 170, 184):
    tree(cv, x, tops2[x] + 3, 1.3)
Image.fromarray(cv.a).save(os.path.join(RES, 'scene_bg.png'), optimize=True)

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
    cloud_meta.append({'x': bb[0], 'y': bb[1], 'w': bb[2] - bb[0], 'h': bb[3] - bb[1]})

# ---------------------------------------------------------------- tower floors
meta = {'cur': CUR, 'fh': FH, 'cx': 97, 'clouds': cloud_meta, 'langs': {}}
tops_f = [CUR + FH * k for k in range(1, 9)]
radii = [60 + 3 * k for k in range(1, 9)]
R0 = 60
L_BR = 9.0


def brick_of(T, x, y, top, R, fid):
    u, s = T.arc(x, R)
    yr = y - top
    course, row = yr // 4, yr % 4
    off = (course % 2) * 4.5 + fid * 3
    bi = math.floor((s + off) / L_BR)
    sc = (bi + 0.5) * L_BR - off
    uc = max(-1, min(1, math.sin(sc / R)))
    return course, bi, uc


def key_of(course_from_bottom, uc, courses):
    # diagonal build front: left side rises first (staircase like the design)
    S = float(courses)
    return (course_from_bottom + (uc + 1) / 2 * S) / (courses + S)


for lang, pal in PALS.items():
    # finished floors + people-free ramps, vines, banners, torch poles
    cv = Canvas(bg=KEY)
    T = Tower(cv, pal=pal)
    cx = T.cx
    L = Layer(cv)
    for fi, (top, R) in enumerate(zip(tops_f, radii)):
        if top >= cv.h:
            break
        T.wall(L, top, min(cv.h, top + FH), R, fi + 1)
        for k in range(-6, 7):
            T.window(L, k * 30 + fi * 13, top + 3, R, lit=((k + fi) % 4 == 0), seed=k * 10 + fi)
        T.ramp(L, top, R, fi + 1)
    for top, R in zip(tops_f, radii):
        if top + 4 < cv.h:
            T.ledge(L, top, R)
    L.comp(outline=OUT)
    rng = random.Random(7)
    for k in range(60):
        x, y = cx - 66 + rng.randint(-1, 5), CUR + FH * 2 + rng.randint(0, 110)
        px(cv, x, y, '#3E8E4A' if k % 3 else '#5DB054')
        if k % 7 == 0:
            px(cv, x + 1, y, '#FF6F91')
    for bxx in (cx - 40, cx + 32):
        Bn = Layer(cv)
        for j in range(22):
            Bn.rect(bxx, CUR + FH + 6 + j, 7, 1, '#D9443F')
            Bn.px(bxx, CUR + FH + 6 + j, '#FF7A6A'); Bn.px(bxx + 6, CUR + FH + 6 + j, '#A8323A')
        Bn.rect(bxx, CUR + FH + 6, 7, 2, '#FFC93C')
        for i in (0, 1, 2, 4, 5, 6):
            Bn.px(bxx + i, CUR + FH + 28, '#D9443F')
        for (dx, dy) in [(3, 9), (2, 10), (3, 10), (4, 10), (1, 11), (2, 11), (3, 11), (4, 11), (5, 11)]:
            Bn.px(bxx + dx, CUR + FH + 6 + dy, '#FFE27A')
        Bn.comp(outline=OUT)
    for tx in (cx - 56, cx + 57):  # torch poles; flames are animated in the app
        sprite(cv, tx - 1, CUR + FH + 4 - 2, ["bbb", ".w.", ".w."], {'b': '#5A5A70', 'w': '#7A4A2E'})
    save(rgba(cv), f'tower_{lang}')

    # floor under construction: brick ids, build order, 7 stages
    top, bot = CUR, CUR + FH
    courses = FH // 4 + 1
    bricks = {}
    for x in range(cx - R0, cx + R0):
        for y in range(top, bot):
            course, bi, uc = brick_of(T, x, y, top, R0, 0)
            cfb = (bot - 1 - top) // 4 - course
            bricks.setdefault((course, bi), {'k': key_of(cfb, uc, courses), 'px': []})['px'].append((x, y))
    order = sorted(bricks.items(), key=lambda kv: kv[1]['k'])
    total = len(order)
    chunks = []
    for k in range(N):
        a, b = round(total * k / N), round(total * (k + 1) / N)
        rects = []
        for (_, v) in order[a:b]:
            xs = [p[0] for p in v['px']]; ys = [p[1] for p in v['px']]
            rects.append([min(xs) - 1, min(ys) - 1, max(xs) - min(xs) + 3, max(ys) - min(ys) + 3])
        chunks.append(rects)
    meta['langs'][lang] = {'chunks': chunks}
    for k in range(N + 1):
        built = set(id_ for (id_, _) in order[:round(total * k / N)])
        cv = Canvas(bg=KEY)
        T = Tower(cv, pal=pal)
        L = Layer(cv)
        def pred(u, yb, _x=[0]):
            return True
        # draw pixel by pixel through wall() using a per-pixel lookup
        lookup = {}
        for id_ in built:
            for p in bricks[id_]['px']:
                lookup[p] = True
        full = Canvas(bg=KEY); Tf = Tower(full, pal=pal); Lf = Layer(full)
        Tf.wall(Lf, top, bot, R0, 0)
        for (x, y) in lookup:
            L.px(x, y, full.a[y, x] if not Lf.m[y, x] else Lf.col[y, x])
        if k == N:
            T.ledge(L, top, R0)
        L.comp(outline=OUT)
        save(rgba(cv), f'top_{lang}_{k}')

    # front: scaffold, crane, plank, brick pile, mortar tub
    cv = Canvas(bg=KEY)
    R = R0
    S = Layer(cv)
    scaffold_pole(S, cx - R - 6, 56, CUR + FH)
    scaffold_pole(S, cx + R + 4, 56, CUR + FH)
    plank(S, cx + R - 18, CUR + 22, 26)
    for x in range(cx - R - 6, cx + 34):
        S.px(x, 56, '#F2C27E'); S.px(x, 57, '#C98A4E'); S.px(x, 58, '#C98A4E')
    for x in range(cx - R - 4, cx + 30, 6):
        for k in range(4):
            S.px(x + k, 59 + k, '#A86E3E')
    S.rect(cx - R - 4, 62, cx + 32 - (cx - R - 4), 1, '#A86E3E')
    S.comp(outline=OUT)
    B = Layer(cv)
    for i in range(4):
        B.rect(cx + 34 + i * 5, CUR + FH - 4, 4, 3, T.pal['b'][1]); B.px(cx + 34 + i * 5, CUR + FH - 4, T.pal['b'][0])
    B.rect(cx + 36, CUR + FH - 7, 8, 3, T.pal['b'][1])
    B.rect(cx + 52, CUR + FH - 5, 6, 4, '#8A5A3A'); B.rect(cx + 53, CUR + FH - 6, 4, 1, '#E8E2D8')
    B.comp(outline=OUT)
    save(rgba(cv), f'front_{lang}')
    meta['langs'][lang]['brick'] = T.pal['b']

meta['crane'] = {'x': 97 + 28, 'y0': 59, 'hook': 88}
meta['ramps'] = [{'top': t, 'R': r} for t, r in zip(tops_f, radii)]

# ---------------------------------------------------------------- chibi sprite sheet
shirts = ['#4F7BD8', '#E2584E', '#56B85C', '#B061C9', '#F2A23A']
BODY = [".hhh.", "hhhhh", "hfeff", ".fff.", "sSSSs", ".SSS."]
LEGS = [[".p.p.", ".k.k."], ["..pp.", "..kk."]]
frames = []
for fr in range(2):  # walk
    frames.append((BODY + LEGS[fr], None, None))
for fr in range(2):  # carry a brick
    frames.append((BODY + LEGS[fr], 'carry', None))
for fr in range(2):  # hammer
    frames.append((BODY + LEGS[0], None, fr))
CW, CH = 9, 11
sheet = Canvas(w=CW * len(frames), h=CH * len(shirts), bg=KEY)
for r, shirt in enumerate(shirts):
    for c, (rows, carry, ham) in enumerate(frames):
        pal = {'h': '#5A3424', 'f': '#FFD2A6', 'e': '#2A1830', 'S': shirt, 's': '#FFD2A6', 'p': '#4A3A5A', 'k': '#2A1830'}
        L = Layer(sheet)
        ox, oy = c * CW + 2, r * CH + 2
        for j, row in enumerate(rows):
            for i, ch in enumerate(row):
                if ch in pal:
                    L.px(ox + i, oy + j, pal[ch])
        if carry:
            L.rect(ox + 4, oy + 3, 3, 2, '#DB7148'); L.px(ox + 4, oy + 3, '#F09A6A')
        if ham is not None:
            if ham == 0:
                L.rect(ox + 5, oy + 1, 1, 3, '#7A4A2E'); L.rect(ox + 4, oy, 3, 1, '#8E96A8')
            else:
                L.rect(ox + 5, oy + 4, 2, 1, '#7A4A2E'); L.rect(ox + 7, oy + 3, 1, 3, '#8E96A8')
        L.comp(outline=OUT)
rgba(sheet).save(os.path.join(RES, 'sprites.png'), optimize=True)
meta['sprite'] = {'w': CW, 'h': CH, 'walk': 0, 'carry': 2, 'hammer': 4, 'foot': 9}
json.dump(meta, open(os.path.join(ASSETS, 'scene.json'), 'w'), separators=(',', ':'))
print('ok', {l: [len(c) for c in m['chunks']] for l, m in meta['langs'].items()})
