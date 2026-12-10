import glob, os, sys
from fontTools.ttLib import TTFont
from fontTools.merge import Merger
src='/tmp/claude-0/fpf/x/package/dist/12px/proportional/zh_hans/'
pre='Fusion-Pixel-12px-Proportional-Simplified-Chinese.'
want=['Basic-Latin','Latin-1-Supplement','Latin-Extended-A','General-Punctuation','CJK-Symbols-and-Punctuation','Hiragana','Katakana','Halfwidth-and-Fullwidth-Forms','Arrows','Geometric-Shapes','Number-Forms','Letterlike-Symbols','Mathematical-Operators','Enclosed-Alphanumerics','Box-Drawing','Block-Elements','Miscellaneous-Symbols']
files=[src+pre+w+'.woff2' for w in want if os.path.exists(src+pre+w+'.woff2')]
files+=sorted(glob.glob(src+pre+'CJK-Unified-Ideographs-0*.woff2'))
ttfs=[]
for f in files:
    t=TTFont(f); t.flavor=None
    out=os.path.basename(f).replace('.woff2','.ttf'); t.save(out); ttfs.append(out)
print(len(ttfs))
m=Merger()
font=m.merge(ttfs)
font.save('fusion_pixel.ttf')
print(os.path.getsize('fusion_pixel.ttf'))
