import sys
from PIL import Image
import numpy as np
src,dst=sys.argv[1],sys.argv[2]
a=np.array(Image.open(src).convert('RGBA')).astype(float)
DK=np.array([74,40,84.]);LT=np.array([255,246,220.])
def shade(px,t,to):px[:3]=px[:3]+(to-px[:3])*t
out=a.copy()
for f in range(8):
  y0=f*120
  cell=a[y0:y0+120,0:390]; al=cell[:,:,3]>0
  wl=67+4*f; wr=322-4*f
  # wall top: first row with no overhang at wl-3 but wall at wl+2
  top=None
  for y in range(30,120):
    if al[y,wl+2] and not al[y,wl-3] and al[y,wr-2] and not al[y,wr+3]: top=y;break
  bot=max(y for y in range(120) if al[y].any())
  W=wr-wl+1
  for kind in (0,1):
    x0=kind*390
    for y in range(top,bot+1):
      for x in range(wl,wr+1):
        p=out[y0+y,x0+x]
        if p[3]==0: continue
        dl=x-wl; dr=wr-x
        # curvature: right side (away from light) darker, left a bit darker
        t=0
        if dr<2:t=.55
        elif dr<5:t=.36
        elif dr<9:t=.22 if (dr==8 and (x+y)%2) or dr<8 else .12
        elif dr<14:t=.1 if dr<13 or (x+y)%2 else 0
        if dl<2:t=max(t,.42)
        elif dl<4:t=max(t,.24)
        elif dl<7:t=max(t,.12 if dl<6 or (x+y)%2 else 0)
        if t: shade(p,t,DK)
        # soft highlight band on the lit side
        u=(x-wl)/W
        if .17<u<.24 and not t: shade(p,.10 if .18<u<.23 or (x+y)%2 else 0,LT)
      # 1px outline on the silhouette
      for x in (wl,wr):
        p=out[y0+y,x0+x]
        if p[3]>0: p[:3]=np.array([90,52,80.])
Image.fromarray(out.clip(0,255).astype(np.uint8)).save(dst)
print('ok')
