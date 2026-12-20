"""shiroikuma fork: draws a language-picker flag in the waving style of the existing ones.

usage: python3 tools/flags/warp.py app/src/main/res/drawable-nodpi/tenki_flag_cz.png <flat.png> <out.png>

The wave outline and the shading are taken from the Czech flag: its flat drawing is rebuilt here,
the template is divided by it, and what is left (light, fold shadows, edge) is laid over the new
flag, mapped into the same outline. The flat flags are our own SVGs beside this script
(rsvg-convert <x>.svg -o <x>-flat.png). Used for mk, si and pk.
"""
import sys, numpy as np
from PIL import Image
T=np.array(Image.open(sys.argv[1]).convert('RGBA')).astype(float)
h,w=T.shape[:2]; A=T[:,:,3]
top=np.zeros(w); bot=np.zeros(w)
m=h//2
for x in range(w):
    # sub-pixel outline from the alpha coverage, so the stripes do not step from column to column
    top[x]=np.sum(1-A[:m,x]/255.0); bot[x]=h-np.sum(1-A[m:,x]/255.0)
# flat Czech, to recover the template's shading
def cz(u,v):
    out=np.where(v[...,None]<0.5,[255,255,255],[215,20,26]).astype(float)
    tri=(u<0.5*(1-abs(2*v-1)))
    out[tri]=[17,69,126]
    return out
def lum(c): return 0.299*c[...,0]+0.587*c[...,1]+0.114*c[...,2]
ys,xs=np.mgrid[0:h,0:w].astype(float)
U=np.clip((xs+0.5)/w,0,1); V=np.clip((ys+0.5-top[None,:])/(bot-top)[None,:],0,1)
# supersample the flat Czech warp to compare like with like
def sample(img,U,V):
    ih,iw=img.shape[:2]
    return img[np.clip((V*ih).astype(int),0,ih-1),np.clip((U*iw).astype(int),0,iw-1)]
shade=lum(T[:,:,:3])/np.maximum(lum(cz(U,V)),1)
shade=np.clip(shade,0,1.3)
# the template's own colour edges are not shading: drop pixels near them and fill from the rest
C=cz(U,V); key=C[...,0]*65536+C[...,1]*256+C[...,2]
edge=np.zeros_like(key,bool)
for dy in (-2,-1,0,1,2):
    for dx in (-2,-1,0,1,2):
        edge|=np.roll(np.roll(key,dy,0),dx,1)!=key
inside=(A>250)
wgt=(~edge&inside).astype(float)

def blur(a,r):
    k=np.exp(-0.5*(np.arange(-6,7)/r)**2); k/=k.sum()
    a=np.apply_along_axis(lambda m: np.convolve(m,k,'same'),0,a)
    return np.apply_along_axis(lambda m: np.convolve(m,k,'same'),1,a)
fill=blur(shade*wgt,2.0)/np.maximum(blur(wgt,2.0),1e-6)
shade=np.where(wgt>0,shade,np.where(inside,fill,shade))
F=np.array(Image.open(sys.argv[2]).convert('RGB')).astype(float)
# 4x4 supersampling of the new flag
acc=np.zeros((h,w,3))
for dy in range(4):
    for dx in range(4):
        Ux=np.clip((xs+(dx+0.5)/4)/w,0,1); Vy=np.clip((ys+(dy+0.5)/4-top[None,:])/(bot-top)[None,:],0,1)
        acc+=sample(F,Ux,Vy)
acc/=16
out=np.clip(acc*shade[...,None],0,255)
res=np.dstack([out,A]).astype(np.uint8)
Image.fromarray(res,'RGBA').save(sys.argv[3])
