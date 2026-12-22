import sys, math
import numpy as np
from PIL import Image
PUR=np.array([94,58,106.]);PEA=np.array([255,200,150.])
def grade(a):
    rgb=a[...,:3].astype(float)
    L=(rgb@np.array([.299,.587,.114]))/255.0
    tint=PUR[None,None,:]*(1-L[...,None])+PEA[None,None,:]*L[...,None]
    k=0.26
    out=rgb*(1-k)+tint*k
    out*=np.array([1.0,.95,.93])
    a=a.copy();a[...,:3]=out.clip(0,255).astype(np.uint8);return a
if __name__=='__main__':
    for p in sys.argv[1:]:
        im=np.array(Image.open(p).convert('RGBA'))
        Image.fromarray(grade(im)).save(p)
