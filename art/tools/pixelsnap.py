"""Snap an AI-generated 'pixel art' image onto a true pixel grid.
usage: python pixelsnap.py in.jpg out.png [art_width=270] [colors=32, 0 = no color reduction] [scale=4]
Downscales to the art resolution (median of each cell), reduces to a small
palette without dithering, then upscales with nearest-neighbor."""
import sys
from PIL import Image, ImageFilter
src, dst = sys.argv[1], sys.argv[2]
w = int(sys.argv[3]) if len(sys.argv) > 3 else 270
n = int(sys.argv[4]) if len(sys.argv) > 4 else 32
k = int(sys.argv[5]) if len(sys.argv) > 5 else 4
im = Image.open(src).convert("RGB")
h = round(im.height * w / im.width)
cell = im.width / w
im = im.filter(ImageFilter.MedianFilter(3 if cell < 4 else 5))
small = im.resize((w, h), Image.BOX)
if n > 0: small = small.quantize(colors=n, method=Image.Quantize.FASTOCTREE, dither=Image.Dither.NONE).convert("RGB")
small.resize((w * k, h * k), Image.NEAREST).save(dst)
print(dst, small.size)
