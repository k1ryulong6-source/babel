import sys, os, numpy as np
from PIL import Image
from clean import *
from world import *
from home4 import scene
from screens4 import room, BR
PALS = {
 'ja': None,
 'es': {'b': ['#FAD08A', '#E8A852', '#BE7A3E', '#82503E'], 'm': ['#FBE2B4', '#EEC48E', '#B98A68', '#70465A'], 's': ['#FFF4DA', '#F4DDB0', '#D0AC80', '#957460']},
 'en': {'b': ['#CFD8E6', '#A2B0C6', '#74809C', '#4C5272'], 'm': ['#E8EEF4', '#C4CEDC', '#8C96AE', '#565A78'], 's': ['#FFF8EA', '#F0E2C4', '#CCB48E', '#90786A']},
}


if __name__ == '__main__':
    OUTD = sys.argv[1]
    os.makedirs(OUTD, exist_ok=True)
    def save1(cv, name):
        Image.fromarray(cv.a).save(os.path.join(OUTD, name + '.png'), optimize=True)
    for lang, pal in PALS.items():
        cv = Canvas(); scene(cv, lang_pal=pal); save1(cv, 'scene_home_' + lang)
        cv = Canvas(); scene(cv, lang_pal=pal, crack=False, today=False); save1(cv, 'scene_done_' + lang)
    cv = Canvas(); room(cv, plants=False); save1(cv, 'room_wall')
    # big cracked brick on a workbench, transparent background
    cv = Canvas(bg='#FF00FF')
    import random
    L = Layer(cv)
    L.rect(4, 192, cv.w - 8, 8, '#C98A4E'); L.rect(4, 192, cv.w - 8, 2, '#F2C27E'); L.rect(4, 199, cv.w - 8, 1, '#8A5530')
    L.rect(12, 200, 6, 26, '#A86E3E'); L.rect(cv.w - 18, 200, 6, 26, '#A86E3E')
    L.comp(outline=OUT)
    L = Layer(cv)
    L.rect(20, 74, cv.w - 40, 110, BR[1]); L.rect(20, 74, cv.w - 40, 4, BR[0]); L.rect(20, 176, cv.w - 40, 8, BR[2]); L.rect(cv.w - 30, 78, 10, 98, BR[2])
    rng = random.Random(5)
    for _ in range(26):
        L.px(rng.randint(24, cv.w - 34), rng.randint(82, 170), BR[2])
    x, y = 112, 74
    while y < 184:
        L.px(x, y, '#3B2340'); L.px(x + 1, y, '#FFD9B8'); x += rng.choice([-1, 0, 1]); y += 1
    L.comp(outline=OUT)
    T = Layer(cv)
    T.rect(150, 184, 22, 8, '#8E96A8'); T.rect(150, 184, 22, 1, '#C9D0DC'); T.rect(152, 183, 18, 2, '#F4F0EA')
    T.rect(28, 187, 16, 3, '#C9D0DC'); T.rect(44, 187, 9, 3, '#C98A4E')
    T.comp(outline=OUT)
    a = cv.a[70:228]
    rgba = np.dstack([a, np.where((a == [255, 0, 255]).all(-1), 0, 255).astype(np.uint8)])
    Image.fromarray(rgba, 'RGBA').save(os.path.join(OUTD, 'workbench_brick.png'), optimize=True)
    print('ok')
