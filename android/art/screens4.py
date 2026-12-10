import math, random, sys
from clean import *
from world import *
from home4 import scene, FOREMAN, FOREMAN_PAL

BR = ['#F09A6A', '#DB7148', '#B6503F', '#86394A']


def room(cv, seed=1, plants=True):
    """cozy room inside the tower: warm brick wall, beam ceiling, round window, plants, wooden floor"""
    # wall bricks (clean, light warm)
    wb = ['#F3C9A0', '#E8B188', '#D49A76', '#B57D66']
    for y in range(cv.h):
        course, row = y // 6, y % 6
        off = (course % 2) * 8
        for x in range(cv.w):
            joint = (x + off) % 16 == 0
            if row == 5 or joint:
                c = wb[3]
            elif row == 0:
                c = wb[0]
            else:
                h = ((x + off) // 16 * 31 + course * 17) % 11
                c = wb[2] if h == 0 else wb[1]
            # soft vignette bands at the sides
            if x < 6 or x >= cv.w - 6:
                c = wb[2] if c != wb[3] else '#9A6858'
            cv.a[y, x] = hexc(c)
    # ceiling beam + hanging plants + lanterns
    L = Layer(cv)
    L.rect(0, 0, cv.w, 8, '#9A6038'); L.rect(0, 0, cv.w, 2, '#C98A4E'); L.rect(0, 7, cv.w, 1, '#6A3E26')
    for x in range(0, cv.w, 24):
        L.rect(x + 3, 2, 2, 5, '#6A3E26')
    L.comp(outline=OUT)
    for (x, ln) in (((22, 14), (172, 10)) if plants else ()):
        for y in range(8, 8 + ln):
            px(cv, x, y, '#5A3424')
        P = Layer(cv)
        P.rect(x - 4, 8 + ln, 9, 5, '#E2584E'); P.rect(x - 4, 8 + ln, 9, 1, '#FF8A7A'); P.rect(x - 3, 13 + ln, 7, 1, '#A8323A')
        for k in range(-6, 7):
            for j in range(0, 6 + abs(k) % 3 * 3):
                if (k + j) % 2 == 0 and abs(k) > 1:
                    P.px(x + k, 7 + ln - 1 + j - (2 if abs(k) < 4 else 0), '#5DB054' if j % 3 else '#3E8E4A')
        P.comp(outline=OUT)
    # wooden floor
    F = Layer(cv)
    for y in range(cv.h - 36, cv.h):
        for x in range(cv.w):
            r = (y - (cv.h - 36))
            c = '#C98A4E' if (r // 6) % 2 == 0 else '#B87A42'
            if r % 6 == 0:
                c = '#E0A868'
            if (x + (r // 6) * 23) % 41 == 0:
                c = '#8A5530'
            F.px(x, y, c)
    F.comp(outline=OUT)
    # rug
    R = Layer(cv)
    R.rect(30, cv.h - 22, cv.w - 60, 14, '#4F7BD8')
    R.rect(32, cv.h - 20, cv.w - 64, 10, '#E2584E')
    for x in range(34, cv.w - 34, 6):
        R.rect(x, cv.h - 16, 3, 2, '#FFE27A')
    R.comp(outline=OUT)
    floor_props(cv)


def floor_props(cv):
    by = cv.h - 6
    # potted plants in both corners
    for x in (4, cv.w - 16):
        P = Layer(cv)
        P.rect(x + 2, by - 8, 9, 8, '#E07A4A'); P.rect(x + 1, by - 9, 11, 2, '#F29A6A'); P.rect(x + 8, by - 7, 3, 7, '#B8583A')
        for (dx, dy, r) in ((6, -14, 4), (3, -11, 3), (9, -11, 3), (6, -18, 2.5)):
            P.ellipse(x + dx, by + dy, r, r, '#56B85C')
        P.comp(outline=OUT)
        for (dx, dy) in ((4, -16), (7, -14), (3, -12), (8, -19)):
            px(cv, x + dx, by + dy, '#8FE08A')
    # sleeping cat on the rug
    cat = [
        "..k.k.......",
        ".kOkOk......",
        ".kOOOkkkkk..",
        "kOeOeOOOOOk.",
        "kOOOOOwOOOOk",
        ".kkkkkkkkkkk",
    ]
    sprite(cv, 120, cv.h - 22, cat, {'k': '#3B2340', 'O': '#F2A23A', 'e': '#3B2340', 'w': '#FFF3D6'})
    sprite(cv, 133, cv.h - 26, ["z.", ".z"], {'z': '#FFFFFF'})
    # crate of bricks
    by = cv.h - 23
    C = Layer(cv)
    C.rect(40, by - 9, 16, 9, '#C98A4E'); C.rect(40, by - 9, 16, 1, '#F2C27E'); C.rect(47, by - 9, 1, 9, '#8A5530')
    for i in range(3):
        C.rect(41 + i * 5, by - 12, 4, 3, BR[1]); C.px(41 + i * 5, by - 12, BR[0])
    C.comp(outline=OUT)


def brick_row(cv, y, states, x0=10):
    groups = [3, 3, 5, 9, 6, 5, 5]
    shelf = Layer(cv)
    shelf.rect(4, y + 6, cv.w - 8, 3, '#C98A4E'); shelf.rect(4, y + 6, cv.w - 8, 1, '#F2C27E')
    shelf.comp(outline=OUT)
    x, k = x0, 0
    for g in groups:
        for _ in range(g):
            st = states[k] if k < len(states) else 't'
            Lb = Layer(cv)
            if st == 'o':
                Lb.rect(x, y, 4, 5, BR[1]); Lb.rect(x, y, 4, 1, BR[0]); Lb.comp(outline=OUT)
            elif st == 'x':
                Lb.rect(x, y, 4, 5, BR[3]); Lb.px(x + 1, y + 1, '#2A1830'); Lb.px(x + 2, y + 2, '#2A1830'); Lb.px(x + 1, y + 3, '#2A1830'); Lb.comp(outline=OUT)
            elif st == 'r':
                Lb.rect(x, y, 4, 5, '#F7E3B8'); Lb.rect(x, y, 4, 1, '#FFFFFF'); Lb.comp(outline=OUT)
            elif st == 'c':
                Lb.rect(x, y, 4, 5, '#FFE27A'); Lb.rect(x, y, 4, 1, '#FFFFFF'); Lb.comp(outline='#FFFFFF')
            else:
                for j in range(5):
                    if j % 2 == 0:
                        px(cv, x, y + j, '#B57D66'); px(cv, x + 3, y + j, '#B57D66')
            x += 5
            k += 1
        x += 3


def card(cv, x, y, w, h):
    panel(cv, x, y, w, h)


def lesson():
    cv = Canvas()
    room(cv)
    brick_row(cv, 26, 'oxoroo' + 'roo' + 'r' + 'c')
    card(cv, 8, 42, cv.w - 16, 270)
    # "guessed right" tag
    L = Layer(cv); L.rect(20, 84, 28, 9, '#56B85C'); L.rect(20, 84, 28, 1, '#8FE08A'); L.comp(outline=OUT)
    # example box
    L = Layer(cv); L.rect(18, 180, cv.w - 36, 60, '#FFE6BC'); L.rect(18, 180, cv.w - 36, 1, '#FFFFFF'); L.comp(outline='#E0B67E')
    button(cv, 150, 186, 18, 16, base='#E2584E', light='#FF8A7A', dark='#A8323A')
    sprite(cv, 157, 190, ["w..", "ww.", "www", "ww.", "w.."], {'w': '#FFFFFF'})
    button(cv, 10, 322, 74, 22, base='#FFF3D6', light='#FFFFFF', dark='#E9CFA2')
    button(cv, 92, 322, 93, 22, base='#FFF3D6', light='#FFFFFF', dark='#E9CFA2')
    button(cv, 10, 352, cv.w - 20, 26)
    cv.save('lesson4.png')


def question():
    cv = Canvas()
    room(cv)
    brick_row(cv, 26, 'oxoroo' + 'roxro' + 'oxo' + 'c')
    card(cv, 8, 42, cv.w - 16, 66)
    button(cv, 10, 116, cv.w - 20, 22, base='#F27A6A', light='#FFAA9A', dark='#B8483A')
    button(cv, 10, 144, cv.w - 20, 22, base='#6CCB6A', light='#A8EE96', dark='#3E9A4E')
    button(cv, 10, 172, cv.w - 20, 22, base='#FFF3D6', light='#FFFFFF', dark='#E9CFA2')
    # x and check marks
    sprite(cv, cv.w - 26, 122, ["k...k", ".k.k.", "..k..", ".k.k.", "k...k"], {'k': '#FFFFFF'})
    sprite(cv, cv.w - 27, 150, ["....k", "...k.", "k.k..", ".k...", "....."], {'k': '#FFFFFF'})
    DY = 206
    panel(cv, 4, DY, cv.w - 8, 176)
    L = Layer(cv); L.rect(11, DY + 8, 24, 24, '#FFE3B0'); L.comp(outline=OUT)
    sprite(cv, 13, DY + 10, FOREMAN, FOREMAN_PAL)
    L = Layer(cv); L.rect(12, DY + 108, cv.w - 24, 24, '#FFE6BC'); L.comp(outline='#E0B67E')
    button(cv, 12, DY + 142, cv.w - 24, 24)
    cv.save('question4.png')


def outline_screen():
    cv = Canvas()
    room(cv)
    panel(cv, 4, 14, cv.w - 8, 76)
    rows = ['oxo', 'roo', 'roxro', 'oxoctttt', 'tttttt', 'tttt', 'ttttt']
    y0 = 104
    for r, row in enumerate(rows):
        y = y0 + r * 22
        off = 0 if r % 2 == 0 else 8
        for k, st in enumerate(row):
            x = 66 + off + k * 18
            L = Layer(cv)
            if st in 'oxrc':
                col = {'o': BR, 'x': ['#C2704E', '#9A4A44', '#86394A', '#5A2A3A'], 'r': ['#FFFFFF', '#F7E3B8', '#E0C08E', '#B8936A'], 'c': ['#FFFFFF', '#FFE27A', '#F2A93A', '#C27A1E']}[st]
                L.rect(x, y, 16, 18, col[1]); L.rect(x, y, 16, 2, col[0]); L.rect(x, y + 15, 16, 3, col[2])
                L.rect(x + 13, y + 2, 3, 13, col[2])
                if st == 'x':
                    cx_, cy_ = x + 7, y + 1
                    rng = random.Random(r * 9 + k)
                    for _ in range(15):
                        L.px(cx_, cy_, '#2A1830'); cx_ += rng.choice([-1, 0, 1]); cy_ += 1
                L.comp(outline='#FFFFFF' if st == 'c' else OUT)
                if st == 'c':
                    for (dx, dy) in ((-3, -2), (18, -3), (19, 16), (-3, 18)):
                        px(cv, x + dx, y + dy, '#FFFFFF')
            else:
                for i in range(16):
                    if i % 2 == 0:
                        px(cv, x + i, y, '#9A6858'); px(cv, x + i, y + 17, '#9A6858')
                for j in range(18):
                    if j % 2 == 0:
                        px(cv, x, y + j, '#9A6858'); px(cv, x + 15, y + j, '#9A6858')
    L = Layer(cv)
    for r in range(7):
        L.rect(8, y0 + r * 22 + 4, 52, 11, '#FFF3D6')
    L.comp(outline=OUT)
    button(cv, 10, 362, 80, 24, base='#FFF3D6', light='#FFFFFF', dark='#E9CFA2')
    button(cv, 98, 362, cv.w - 108, 24)
    cv.save('outline4.png')


def review():
    cv = Canvas()
    room(cv)
    brick_row(cv, 26, 'oooooo' + 'c')
    # workbench
    L = Layer(cv)
    L.rect(4, 192, cv.w - 8, 8, '#C98A4E'); L.rect(4, 192, cv.w - 8, 2, '#F2C27E'); L.rect(4, 199, cv.w - 8, 1, '#8A5530')
    L.rect(12, 200, 6, 26, '#A86E3E'); L.rect(cv.w - 18, 200, 6, 26, '#A86E3E')
    L.comp(outline=OUT)
    # big brick
    L = Layer(cv)
    L.rect(20, 74, cv.w - 40, 110, BR[1])
    L.rect(20, 74, cv.w - 40, 4, BR[0])
    L.rect(20, 176, cv.w - 40, 8, BR[2])
    L.rect(cv.w - 30, 78, 10, 98, BR[2])
    rng = random.Random(5)
    for _ in range(26):
        L.px(rng.randint(24, cv.w - 34), rng.randint(82, 170), BR[2])
    x, y = 112, 74
    while y < 184:
        L.px(x, y, '#3B2340'); L.px(x + 1, y, '#FFD9B8')
        x += rng.choice([-1, 0, 1]); y += 1
    L.comp(outline=OUT)
    # trowel + mortar bucket
    T = Layer(cv)
    T.rect(150, 184, 22, 8, '#8E96A8'); T.rect(150, 184, 22, 1, '#C9D0DC'); T.rect(152, 183, 18, 2, '#F4F0EA')
    T.rect(28, 187, 16, 3, '#C9D0DC'); T.rect(44, 187, 9, 3, '#C98A4E')
    T.comp(outline=OUT)
    card(cv, 8, 236, cv.w - 16, 92)
    button(cv, 8, 340, 56, 40, base='#F27A6A', light='#FFAA9A', dark='#B8483A')
    button(cv, 70, 340, 56, 40, base='#FFC93C', light='#FFE98A', dark='#D0981E')
    button(cv, 132, 340, 55, 40, base='#6CCB6A', light='#A8EE96', dark='#3E9A4E')
    cv.save('review4.png')


def done():
    cv = Canvas()
    T = scene(cv, crack=False, today=False)
    cx = T.cx
    # glowing brick dropping into the slot + sparkles + confetti
    bx, by = cx - 4, 96
    L = Layer(cv); L.rect(bx, by, 20, 7, '#FFE27A'); L.rect(bx, by, 20, 2, '#FFFFFF'); L.rect(bx, by + 6, 20, 1, '#F2A93A'); L.comp(outline='#FFFFFF')
    for k in range(3):
        rect(cv, bx + 4 + k * 6, by - 12 + k * 2, 1, 8 - k * 2, '#FFFFFF')
    rng = random.Random(2)
    for _ in range(40):
        x, y = rng.randint(20, cv.w - 20), rng.randint(60, 200)
        c = rng.choice(['#FF6F91', '#FFD34E', '#56B85C', '#4F7BD8', '#FFFFFF'])
        px(cv, x, y, c); px(cv, x + 1, y, c)
    panel(cv, 4, 236, cv.w - 8, 144)
    L = Layer(cv); L.rect(11, 244, 24, 24, '#FFE3B0'); L.comp(outline=OUT)
    sprite(cv, 13, 246, FOREMAN, FOREMAN_PAL)
    button(cv, 10, 388, cv.w - 20, 26)
    cv.save('done4.png')


if __name__ == '__main__':
    for f in sys.argv[1:] or ['lesson', 'question', 'outline_screen', 'review', 'done']:
        globals()[f]()
        print(f)
