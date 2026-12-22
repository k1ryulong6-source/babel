"""Chibi builders and pets, 12x16 cells, per-language costumes (v0.3).

Each character row has 16 frames:
  0 idle, 1 blink, 2-5 walk, 6-9 carry (brick on the shoulder), 10-12 hammer (up, mid, hit),
  13 jump/cheer, 14 wave, 15 talk
Pets row (one per language), 16 frames:
  0 idle, 1 blink, 2-3 tail/idle detail, 4-7 walk, 8 call (meow/clatter/coo), 9-10 hop/flap, 11 sleep ...
"""
from clean import *
from world import OUT

CW, CH = 12, 16
SKIN = {'f': '#FFD9B0', 'F': '#F2B88A'}


def frame(char, f):
    """returns dict (x,y)->colour for one frame, feet at row 15, centred at x=6"""
    g = {}

    def p(x, y, c):
        if c and 0 <= x < CW and 0 <= y < CH:
            g[(x, y)] = c

    def rows(x0, y0, rs, pal):
        for j, r in enumerate(rs):
            for i, ch in enumerate(r):
                if ch in pal:
                    p(x0 + i, y0 + j, pal[ch])

    walk = f in (2, 3, 4, 5, 6, 7, 8, 9)
    wph = (f - 2) % 4 if walk else 0
    bob = 1 if walk and wph in (1, 3) else 0
    if f == 13:
        bob = -1
    hy = 1 + bob            # head top row
    by = 8 + bob            # body top row
    c = char
    # ---- legs
    pants, shoe = c['pants'], '#2A1830'
    if f == 13:     # jump: knees tucked
        rows(3, 12, ["pp..pp", ".k..k."], {'p': pants, 'k': shoe})
    elif walk:
        legs = [["pp..pp", "pp..pp", "kk..kk"], [".pppp.", ".pp.p.", ".kk.k."], ["pp..pp", "pp..pp", "kk..kk"], [".pppp.", ".p.pp.", ".k.kk."]][wph]
        if wph == 0:
            legs = ["pp..pp", "p....p", "k....k"]
        if wph == 2:
            legs = [".pppp.", "pp..pp", "k....k"]
        rows(3, 13, legs, {'p': pants, 'k': shoe})
    else:
        rows(3, 13, [".pppp.", ".p..p.", ".k..k."], {'p': pants, 'k': shoe})
    # ---- body
    S, Sd = c['shirt'], c['shirt_d']
    body = ["..SSSS..", ".SSSSSS.", ".SSSSSS.", ".SdddSS.", "..SSSS.."]
    rows(2, by, body, {'S': S, 'd': Sd})
    if c.get('pattern') == 'stripes':
        for x in range(3, 9):
            p(x, by + 2, c['accent']); p(x, by + 4, c['accent']) if 4 <= x <= 7 else None
    if c.get('pattern') == 'happi':          # white collar band down the front
        for y in range(by, by + 5):
            p(5, y, '#FFFFFF'); p(6, y, '#FFFFFF') if y < by + 2 else None
        p(7, by + 3, c['accent']); p(4, by + 3, c['accent'])
    if c.get('pattern') == 'vest':
        for y in range(by + 1, by + 5):
            p(3, y, c['accent']); p(8, y, c['accent'])
        p(4, by + 1, c['accent']); p(7, by + 1, c['accent'])
    if c.get('pattern') == 'sash':
        for x in range(3, 9):
            p(x, by + 3, c['accent'])
    if c.get('pattern') == 'dress':
        rows(2, by + 3, [".SSSSSS.", "SSSSSSSS"], {'S': S})
    # ---- arms (skin hands, sleeves)
    hand = SKIN['f']
    if f in (6, 7, 8, 9):                    # carry: brick on the right shoulder, both hands up
        p(8, by, S); p(9, by - 1, hand); p(3, by, S); p(2, by + 1, hand)
        rows(7, by - 3 + 0, ["bbbb", "BBBB"], {'b': c['brick'][0], 'B': c['brick'][1]})
    elif f in (10, 11, 12):                  # hammer
        if f == 10:
            p(9, by, S); p(10, by - 1, hand); rows(9, by - 5, ["mmm", ".w.", ".w.", ".w."], {'m': '#8E96A8', 'w': '#8A5A3E'})
        elif f == 11:
            p(9, by + 1, S); p(10, by + 1, hand); rows(10, by - 2, ["m", "m", "w"], {'m': '#8E96A8', 'w': '#8A5A3E'}); p(11, by, '#8A5A3E')
        else:
            p(9, by + 2, S); p(10, by + 3, hand); rows(9, by + 3, ["..m", "www"], {'m': '#8E96A8', 'w': '#8A5A3E'}); p(11, by + 4, '#8E96A8')
        p(2, by + 2, S); p(2, by + 3, hand)
    elif f == 13:                            # jump: both arms up
        p(2, by, S); p(1, by - 1, hand); p(9, by, S); p(10, by - 1, hand)
    elif f == 14:                            # wave
        p(9, by, S); p(10, by - 1, hand); p(10, by - 2, hand); p(2, by + 2, S); p(2, by + 3, hand)
    elif f == 15:                            # talk: one hand out
        p(9, by + 1, S); p(10, by + 1, hand); p(2, by + 2, S); p(2, by + 3, hand)
    else:
        swing = (wph in (1,)) if walk else False
        p(1 if swing else 2, by + 2, S); p(1 if swing else 2, by + 3, hand)
        p(9, by + 2, S); p(9 if not walk or wph != 3 else 10, by + 3, hand)
    if c.get('prop') == 'scroll' and f in (0, 1, 15):
        rows(9, by + 1, ["W", "W", "w"], {'W': '#FFF4D2', 'w': '#C9A04A'})
    # ---- head
    hair = c['hair']
    head = ["..hhhh..", ".hhhhhh.", "hhhhhhhh", "hhffffhh", "hfeffefh", "hcffffch", ".ffffff.", "..ffff.."]
    if c.get('hairstyle') == 'bob':
        head = ["..hhhh..", ".hhhhhh.", "hhhhhhhh", "hhhffhhh", "hfeffefh", "hcffffch", "hffffffh", "h.ffff.h"]
    if c.get('hairstyle') == 'spiky':
        head = [".h.hh.h.", ".hhhhhh.", "hhhhhhhh", "hhffffhh", "hfeffefh", "hcffffch", ".ffffff.", "..ffff.."]
    blink = f == 1
    talk = f == 15 or f == 13
    pal = {'h': hair, 'f': SKIN['f'], 'e': '#FFD9B0' if blink else '#2A1830', 'c': '#FF9C9C'}
    rows(2, hy - 1, head, pal)
    if blink:
        p(4, hy + 3, '#C98A6E'); p(7, hy + 3, '#C98A6E')
    else:
        p(4, hy + 2, '#FFFFFF') if False else None
    if talk:
        p(5, hy + 5, '#8A2A3A'); p(6, hy + 5, '#8A2A3A')
    if c.get('mustache'):
        p(4, hy + 5, c['hair']); p(5, hy + 5, c['hair']); p(6, hy + 5, c['hair']); p(7, hy + 5, c['hair'])
    if c.get('hairstyle') == 'bun':
        rows(4, hy - 3, ["hhhh", ".hh."], {'h': hair})
        p(9, hy - 1, c.get('accent', '#FF6F91'))
    # ---- hats / headwear
    hat = c.get('hat')
    if hat == 'hachimaki':
        for x in range(2, 10):
            p(x, hy + 1, '#FFFFFF')
        p(1, hy + 2, '#FFFFFF'); p(0, hy + 3, '#FFFFFF')
        p(5, hy + 1, '#E2384E')
    elif hat == 'towel':
        for x in range(2, 10):
            p(x, hy, '#FFFFFF'); p(x, hy + 1, '#E6EEF8')
        p(1, hy + 1, '#FFFFFF')
    elif hat == 'kasa':      # conical straw hat
        rows(0, hy - 1, ["....yyyy....", "..yyYYYYyy..", "yyyyyyyyyyyy"], {'y': '#E2B860', 'Y': '#F4D48A'})
        p(0, hy + 2, '#2A1830') if False else None
    elif hat == 'beret':
        rows(2, hy - 1, [".bbbbbb.", "bbbbbbbbb"], {'b': c['hatc']})
        p(6, hy - 2, c['hatc'])
    elif hat == 'cordobes':  # flat-brimmed hat
        rows(3, hy - 2, ["kkkkkk", "kkkkkk"], {'k': '#2A2232'})
        rows(0, hy, ["kkkkkkkkkkkk"], {'k': '#3A3242'})
        p(4, hy - 1, '#E2384E'); p(5, hy - 1, '#E2384E')
    elif hat == 'flatcap':
        rows(2, hy - 1, [".cccccc.", "cccccccccc"], {'c': c['hatc']})
    elif hat == 'hardhat':
        rows(2, hy - 2, ["..yyyy..", ".yyYYyy.", "yyyyyyyyyy"], {'y': '#F2C230', 'Y': '#FFE27A'})
    elif hat == 'bowler':
        rows(3, hy - 3, [".kkkk.", "kkkkkk", "kkkkkk"], {'k': '#2A2232'})
        rows(1, hy, ["kkkkkkkkkk"], {'k': '#3A3242'})
    if c.get('flower'):
        p(8, hy, '#E2384E'); p(9, hy, '#FF6F91'); p(8, hy - 1, '#FF6F91')
    return g


def pet_frame(kind, f):
    g = {}

    def rows(x0, y0, rs, pal):
        for j, r in enumerate(rs):
            for i, ch in enumerate(r):
                if ch in pal and 0 <= x0 + i < CW and 0 <= y0 + j < CH:
                    g[(x0 + i, y0 + j)] = pal[ch]

    if kind == 'cat':   # calico cat
        pal = {'w': '#FFFFFF', 'o': '#F2A23A', 'k': '#3A2E3A', 'e': '#2A1830', 'n': '#FF9C9C', 'g': '#9AD06A'}
        blink = f == 1
        eye = 'w' if blink else 'e'
        body_y = 9
        if f in (4, 5, 6, 7):     # walk
            legs = ["w.w..w.w", ".w.w.w.w"][f % 2]
        else:
            legs = "w.w...ww"
        tail = [["..k", ".k.", "k.."], ["k..", "k..", ".k."], [".k.", "k..", "k.."]][f % 3 if f in (2, 3) else 0]
        if f == 11:     # sleeping loaf
            rows(1, 11, ["..oooww...", ".owwwwwwk.", "owwwkwwwwk", "kkkkkkkkkk"], {**pal})
            rows(2, 9, ["z.", ".z"], {'z': '#8C86BF'})
            return g
        if f == 9:      # hop
            body_y -= 2
        rows(2, body_y - 6, ["k...k.", "ok.kw.", "owwwww", "w" + eye + "ww" + eye + "w", "wwnnww", ".wwww."], {**pal, 'e': pal[eye] if eye in pal else '#2A1830'})
        if f == 8:      # meow
            g[(4, body_y - 1)] = '#8A2A3A'
        rows(2, body_y, [".owwwwwo..", "wwwwkkwwww", legs], pal)
        rows(10, body_y - 3, tail, pal)
    elif kind == 'stork':   # white stork with red beak, black wing tips
        pal = {'w': '#FFFFFF', 'g': '#D2D0EC', 'k': '#2A2232', 'r': '#E2584E', 'R': '#B8303A', 'e': '#2A1830'}
        up = f == 8 or f == 9
        if f == 1:
            pal['e'] = '#FFFFFF'
        head = [".www", "weww", ".ww."] if not up else ["..ww", ".wew", ".ww."]
        beak = ["rrrr", "RRR."] if not up else ["r...", "r...", "R..."]
        rows(1, 0, head, pal)
        if up:
            rows(3, -3 + 3, beak, pal)
        else:
            rows(5, 1, beak, pal)
        rows(1, 3, [".ww.", ".ww.", "wwwwgg", "wwwwwkk", ".wwwkkk", "..ggkk"], pal)
        legs = ["..r.r.", "..r.r.", "..r.r.", ".rr.rr"] if f not in (4, 5, 6, 7) else [["..r..r", "..r.r.", ".r..r.", ".rr.rr"], [".r.r..", "..r.r.", "..r..r", ".rr.rr"]][f % 2]
        rows(1, 9, legs, pal)
        if f == 10:   # flap
            rows(5, 2, ["kkkk", "kwww"], pal)
    else:   # pigeon
        pal = {'g': '#9AA2BE', 'G': '#7A82A0', 'n': '#6EC2A0', 'p': '#B07ACE', 'k': '#2A2232', 'o': '#F2A23A', 'w': '#D8DCEC', 'e': '#E2584E'}
        peck = f in (2, 3)
        if f == 1:
            pal['e'] = '#9AA2BE'
        y0 = 9 if not peck else 10
        if f == 9:
            y0 -= 2
        head = [".gg.", "gegg", "ogg."] if not peck else ["....", ".gg.", "geggo"]
        rows(2, y0 - 3, head, pal)
        rows(2, y0, ["nnpg...", "gGGGGgg", ".wwGGGk", "..o.o.."], pal)
        if f == 10:
            rows(4, y0 - 3, ["GGGG", "gGGG"], pal)
        if f in (4, 5, 6, 7) and f % 2:
            g.pop((4, y0 + 3), None); g[(5, y0 + 3)] = '#F2A23A'
    return g


CHARS = {
    'ja': [
        dict(hair='#2A2232', hat='hachimaki', shirt='#3E5CA8', shirt_d='#2E4688', pattern='happi', accent='#FFFFFF', pants='#2E3448', brick=['#6C7896', '#454E68']),
        dict(hair='#2A2232', hat='kasa', shirt='#8A6A4A', shirt_d='#6E5238', pants='#4A3A30', brick=['#6C7896', '#454E68']),
        dict(hair='#4A3A3A', hat='towel', shirt='#D23C36', shirt_d='#A82A2C', pattern='happi', accent='#FFE27A', pants='#2E3448', mustache=True, prop='scroll', brick=['#6C7896', '#454E68']),
        dict(hair='#2A2232', hairstyle='bun', accent='#FF6F91', shirt='#F7A8C4', shirt_d='#E07CA0', pattern='sash', pants='#7A4A6A', brick=['#6C7896', '#454E68']),
    ],
    'es': [
        dict(hair='#4A2E22', hat='beret', hatc='#2A2232', shirt='#FFFFFF', shirt_d='#D2D6E6', pattern='stripes', accent='#2E5CB0', pants='#3A3A4A', brick=['#F7B27A', '#E0874E']),
        dict(hair='#2A2232', hat='cordobes', shirt='#FFF4E0', shirt_d='#E2D2B8', pattern='sash', accent='#D8303A', pants='#2A2232', brick=['#F7B27A', '#E0874E']),
        dict(hair='#3A2A2A', hat='flatcap', hatc='#7A5A3A', shirt='#F2C230', shirt_d='#C8901E', pattern='vest', accent='#8A5A3E', pants='#4A3A30', mustache=True, prop='scroll', brick=['#F7B27A', '#E0874E']),
        dict(hair='#2A2232', hairstyle='bun', flower=True, accent='#E2384E', shirt='#D8303A', shirt_d='#A8242E', pattern='dress', pants='#D8303A', brick=['#F7B27A', '#E0874E']),
    ],
    'en': [
        dict(hair='#8A5A3A', hat='flatcap', hatc='#6E6A5A', shirt='#E6E2D6', shirt_d='#C4BEAE', pattern='vest', accent='#6A4E3A', pants='#4A4658', brick=['#E6E2D6', '#C8C2B2']),
        dict(hair='#C9843E', hat='hardhat', shirt='#F28A2E', shirt_d='#C8621E', pattern='stripes', accent='#F4F0A0', pants='#3A4A6A', brick=['#E6E2D6', '#C8C2B2']),
        dict(hair='#5A4A4A', hat='bowler', shirt='#6E5A4A', shirt_d='#54443A', pattern='vest', accent='#C9A04A', pants='#3A3442', mustache=True, prop='scroll', brick=['#E6E2D6', '#C8C2B2']),
        dict(hair='#E2A04A', hairstyle='bob', shirt='#4E9A5A', shirt_d='#3A7A44', pattern='dress', pants='#4E9A5A', brick=['#E6E2D6', '#C8C2B2']),
    ],
}
PETS = {'ja': 'cat', 'es': 'stork', 'en': 'pigeon'}


def sheet(lang, key='#FF00FF'):
    rows_ = CHARS[lang]
    cv = Canvas(w=CW * 16, h=CH * (len(rows_) + 1), bg=key)
    for r, ch in enumerate(rows_ + [None]):
        for f in range(16):
            g = frame(ch, f) if ch else pet_frame(PETS[lang], f)
            L = Layer(cv)
            for (x, y), c in g.items():
                L.px(f * CW + x, r * CH + y, c)
            # outline only within the cell
            sub = Canvas(w=CW + 2, h=CH + 2, bg=key)
            Ls = Layer(sub)
            for (x, y), c in g.items():
                Ls.px(x + 1, y + 1, c)
            Ls.comp(outline=OUT)
            for y in range(CH):
                for x in range(CW):
                    v = sub.a[y + 1, x + 1]
                    if tuple(v) != tuple(hexc(key)):
                        cv.a[r * CH + y, f * CW + x] = v
    return cv
