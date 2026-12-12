import json
from PIL import Image
import numpy as np
P={'ja':[(5,19,70,100),(312,48,346,101),(70,98,104,117),(290,101,311,117),(314,0,390,101)],
   'en':[(17,26,57,104),(59,73,83,106),(308,0,347,104),(320,8,390,100)],
   'es':[(10,45,73,104),(72,92,104,107),(303,45,345,104),(323,8,390,109)]}
out={}
for l,boxes in P.items():
  a=np.array(Image.open(f'/tmp/claude-0/v8/img/ground_{l}.png').convert('RGBA'))
  key=lambda p:(int(p[0])<<16)|(int(p[1])<<8)|int(p[2])
  samp=set()
  for y in list(range(118,258))+list(range(60,92)):
    for x in range(0,390):
      if y<92 and not (74<=x<303): continue
      if y>=118 and (120<=x<270): continue
      if y<92 and any(x0<=x<x1 and y0<=y<y1 for (x0,y0,x1,y1) in boxes): continue
      p=a[y,x]
      if p[3]>0: samp.add(key(p))
  wall=np.array([[ (k>>16)&255,(k>>8)&255,k&255] for k in samp_wall]) if (samp_wall:=set(key(a[y,x]) for y in range(62,82) for x in range(120,270) if a[y,x,3]>0)) else None
  m=np.zeros_like(a)
  res=[]
  for (x0,y0,x1,y1) in boxes:
    for y in range(y0,y1):
      for x in range(x0,x1):
        p=a[y,x]
        if p[3]==0 or key(p) in samp: continue
        r,g_,b=int(p[0]),int(p[1]),int(p[2]);mx,mn=max(r,g_,b),min(r,g_,b)
        if 74<=y<=88 and g_>r and g_>=b and mx>150 and g_-r>20 and not (x0>=290 and y<84): continue
        if x0>=290 and 60<=y<=90 and np.min(np.abs(wall-np.array([r,g_,b])).sum(1))<36: continue
        m[y,x]=p
    sub=m[y0:y1,x0:x1,3]>0
    ys=np.where(sub.any(1))[0]; base=y0+ys.max()+1
    res.append([x0,y0,x1-x0,y1-y0,int(base)])
  Image.fromarray(m).save(f'/tmp/claude-0/v8/img/props_{l}.png')
  Image.fromarray(m).resize((780,520),Image.NEAREST).save(f'/tmp/claude-0/shot/props_{l}.png')
  out[l]=res
print(json.dumps(out))
