import math, random, sys
from clean import *
from world import *

FOREMAN = [
    ".....kkkkkkkk.......",
    "...kkYYYYYYYYkk.....",
    "..kYYwYYYYYYYYYk....",
    "..kYwYYYYYYYYYYk....",
    ".kYYYYYYYYYYYYYYk...",
    "kkkkkkkkkkkkkkkkkk..",
    ".kSSSSSSSSSSSSSSk...",
    ".kSSkkSSSSSSkkSSk...",
    ".kSSweSSSSSSweSSk...",
    "kSSSSSSSnnSSSSSSSk..",
    "kSsSSSSnnnnSSSSsSk..",
    ".kSSMMMMMMMMMMSSk...",
    ".kSSMMMkkkkMMMMSk...",
    "..kSSSSSkkSSSSSk....",
    "...kkSSSSSSSSkk.....",
    "....kBBkkkkkBBk.....",
    "..kkBBBBOOOBBBBkk...",
    ".kBBBBBBOOOBBBBBBk..",
    ".kBBbBBBBOBBBBbBBk..",
    ".kBBbBBBBBBBBBbBBk..",
]
FOREMAN_PAL = {'k': '#3B2340', 'Y': '#FFC93C', 'w': '#FFF3B0', 'S': '#FFC9A0', 's': '#FF9A8A', 'n': '#E89A78',
               'M': '#F4F0EA', 'e': '#2A1830', 'B': '#3E6FC8', 'b': '#6A95E8', 'O': '#F28A2E'}


def scene(cv, CUR=118, FH=38, lang_pal=None, crack=True, today=True):
    sky(cv, cv.h)
    # sun with flat halo rings
    for r, c in ((26, '#FCEFC8'), (19, '#FFF4D2'), (13, '#FFF8E2')):
        L = Layer(cv); L.ellipse(162, 236, r, r, c); L.comp()
    cloud(cv, 30, 70, [(0, 0, 9), (10, -4, 11), (22, 0, 9), (32, 3, 6), (-9, 3, 6)])
    cloud(cv, 150, 40, [(0, 0, 7), (9, -3, 9), (19, 1, 7), (-7, 2, 5)])
    cloud(cv, 168, 150, [(0, 0, 6), (8, -3, 8), (17, 1, 6)])
    cloud(cv, 18, 190, [(0, 0, 5), (7, -2, 7), (15, 1, 5)])
    bird(cv, 60, 112); bird(cv, 70, 104); bird(cv, 140, 92)
    hills(cv, 262, 10, '#9CC9C4', '#B9DCD2', '#6E9AA8', seed=3, freq=0.03)
    tops = hills(cv, 284, 9, '#7CBF6A', '#A3D97C', '#3F7F4C', seed=5, freq=0.05)
    for x in (6, 22, 40, 150, 168, 186):
        tree(cv, x, tops[x] + 3, 0.9)
    for x in (52, 132):
        house(cv, x, tops[x] + 3)
    tops2 = hills(cv, 310, 6, '#5EA85A', '#86C86A', '#2E6A3E', seed=9, freq=0.07)
    for x in (12, 30, 170, 184):
        tree(cv, x, tops2[x] + 3, 1.3)

    T = Tower(cv, pal=lang_pal)
    cx = T.cx
    L = Layer(cv)
    tops_f = [CUR + FH * k for k in range(1, 9)]
    radii = [60 + 3 * k for k in range(1, 9)]
    for fi, (top, R) in enumerate(zip(tops_f, radii)):
        if top >= cv.h:
            break
        T.wall(L, top, min(cv.h, top + FH), R, fi + 1)
        for k in range(-6, 7):
            sc = k * 30 + fi * 13
            T.window(L, sc, top + 3, R, lit=((k + fi) % 4 == 0), seed=k * 10 + fi)
        T.ramp(L, top, R, fi + 1)
    for top, R in zip(tops_f, radii):
        if top + 4 < cv.h:
            T.ledge(L, top, R)
    R = 60
    def built(u, yb):
        hmax = 36 if u < -0.3 else 36 - int((u + 0.3) * 64) // 4 * 4
        return yb < max(0, hmax)
    T.wall(L, CUR, CUR + FH, R, 0, built)
    L.comp(outline=OUT)

    for fi, (top, R2) in enumerate(zip(tops_f, radii)):
        if top < cv.h:
            T.people_on_ramp(cv, top, R2, fi + 1)

    # vines with flowers climbing the left side
    rng = random.Random(7)
    for k in range(60):
        x, y = cx - 66 + rng.randint(-1, 5), CUR + FH * 2 + rng.randint(0, 110)
        px(cv, x, y, '#3E8E4A' if k % 3 else '#5DB054')
        if k % 7 == 0:
            px(cv, x + 1, y, '#FF6F91')

    # today's brick slot
    if today:
        bx, by = cx + 1, CUR + FH - 17
        S = Layer(cv); S.rect(bx, by, 10, 3, '#FFE27A'); S.rect(bx, by + 3, 10, 1, '#F2A93A'); S.comp(outline='#FFFFFF')
        for (dx, dy) in ((-3, -3), (12, -4), (14, 3), (-4, 4)):
            px(cv, bx + dx, by + dy, '#FFFFFF')

    # bricks waiting + mortar tub
    B = Layer(cv)
    for i in range(4):
        B.rect(cx + 28 + i * 5, CUR + FH - 4, 4, 3, T.pal['b'][1]); B.px(cx + 28 + i * 5, CUR + FH - 4, T.pal['b'][0])
    B.rect(cx + 30, CUR + FH - 7, 8, 3, T.pal['b'][1])
    B.rect(cx + 48, CUR + FH - 5, 7, 4, '#8A5A3A'); B.rect(cx + 49, CUR + FH - 6, 5, 1, '#E8E2D8')
    B.comp(outline=OUT)

    # scaffold + crane
    S = Layer(cv)
    scaffold_pole(S, cx - R - 6, 56, CUR + FH)
    scaffold_pole(S, cx + R + 4, 56, CUR + FH)
    plank(S, cx - R - 8, CUR + 14, 26)
    plank(S, cx + R - 18, CUR + 22, 26)
    for x in range(cx - R - 6, cx + 34):
        S.px(x, 56, '#F2C27E'); S.px(x, 57, '#C98A4E'); S.px(x, 58, '#C98A4E')
    for x in range(cx - R - 4, cx + 30, 6):
        for k in range(4):
            S.px(x + k, 59 + k, '#A86E3E')
    S.rect(cx - R - 4, 62, cx + 32 - (cx - R - 4), 1, '#A86E3E')
    S.comp(outline=OUT)
    # rope + pallet
    for y in range(59, 88):
        px(cv, cx + 28, y, '#F4E2B8')
    P = Layer(cv)
    for j in range(3):
        for i in range(3):
            P.rect(cx + 22 + i * 4, 89 + j * 3, 4, 3, T.pal['b'][1]); P.px(cx + 22 + i * 4, 89 + j * 3, T.pal['b'][0])
    P.rect(cx + 21, 98, 14, 2, '#C98A4E')
    P.comp(outline=OUT)
    for k in range(6):
        px(cv, cx + 28 - k, 88 - k // 2 + 1, '#F4E2B8') if False else None

    chibi(cv, cx - 22, CUR + 1, shirt='#F28A2E', carry=T.pal['b'][1])
    chibi(cv, cx + R - 8, CUR + 21, shirt='#3E6FC8', hair='#2A1830')

    # banners
    for bxx in (cx - 40, cx + 32):
        Bn = Layer(cv)
        for j in range(22):
            Bn.rect(bxx, CUR + FH + 6 + j, 7, 1, '#E2584E' if 1 < 0 else '#D9443F')
            Bn.px(bxx, CUR + FH + 6 + j, '#FF7A6A'); Bn.px(bxx + 6, CUR + FH + 6 + j, '#A8323A')
        Bn.rect(bxx, CUR + FH + 6, 7, 2, '#FFC93C')
        for i in (0, 1, 2, 4, 5, 6):
            Bn.px(bxx + i, CUR + FH + 28, '#D9443F')
        sprite_l = [(3, 9), (2, 10), (3, 10), (4, 10), (1, 11), (2, 11), (3, 11), (4, 11), (5, 11)]
        for (dx, dy) in sprite_l:
            Bn.px(bxx + dx, CUR + FH + 6 + dy, '#FFE27A')
        Bn.comp(outline=OUT)
    torch(cv, cx - 56, CUR + FH + 4)
    torch(cv, cx + 57, CUR + FH + 4)

    if crack:
        rng = random.Random(3)
        for (x, y) in ((cx - 16, CUR + FH * 2 + 13), (cx + 24, CUR + FH * 2 + 19)):
            for _ in range(8):
                px(cv, x, y, '#3B2340'); px(cv, x + 1, y, '#FFD9B8')
                x += rng.choice([-1, 0, 1]); y += 1
    return T


if __name__ == '__main__':
    cv = Canvas()
    T = scene(cv)
    # crack alert bubble
    sprite(cv, 75, 186, [
        ".kkkkk.",
        "kYYkYYk",
        "kYYkYYk",
        "kYYYYYk",
        "kYYkYYk",
        ".kkkkk.",
        "...k...",
    ], {'k': '#3B2340', 'Y': '#FFD34E'})

    # HUD
    panel(cv, 4, 6, 94, 30)
    for i, (c, l, d, act) in enumerate((('#E2584E', '#FF8A7A', '#A8323A', True), ('#F2A23A', '#FFCB6E', '#C2741E', False), ('#4F7BD8', '#86A8F0', '#2E54A8', False))):
        yy = 6 if act else 9
        button(cv, 134 + i * 20, yy, 18, 26 if act else 22, base=c, light=l, dark=d)

    # dialogue
    DY = 296
    panel(cv, 4, DY, cv.w - 8, 96)
    L = Layer(cv); L.rect(11, DY + 8, 24, 24, '#FFE3B0'); L.comp(outline='#3B2340')
    sprite(cv, 13, DY + 10, FOREMAN, FOREMAN_PAL)
    for i in range(8):
        sx, sy = 42 + i * 18, DY + 37
        L = Layer(cv)
        if i < 2:
            L.rect(sx, sy, 16, 6, T.pal['b'][1]); L.rect(sx, sy, 16, 1, T.pal['b'][0]); L.rect(sx, sy + 5, 16, 1, T.pal['b'][2])
            L.comp(outline='#3B2340')
        else:
            for k in range(16):
                if k % 2 == 0:
                    px(cv, sx + k, sy, '#C9A884'); px(cv, sx + k, sy + 5, '#C9A884')
            px(cv, sx, sy + 2, '#C9A884'); px(cv, sx + 15, sy + 2, '#C9A884')
    button(cv, 10, DY + 54, cv.w - 20, 17)
    # hotbar
    button(cv, 4, 396, 46, 22)
    for i in range(1, 4):
        button(cv, 4 + i * 47, 396, 46, 22, base='#FFF3D6', light='#FFFFFF', dark='#E9CFA2')
    cv.save(sys.argv[1] if len(sys.argv) > 1 else 'home4.png')
