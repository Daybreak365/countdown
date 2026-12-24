"""청색 잡음 128x128 (void-and-cluster, Ulichney 1993). 연기 광선의 시작점을 흩뜨리는 데 쓴다."""
import numpy as np, sys
from PIL import Image
N=128; rng=np.random.default_rng(2027); s=1.9
d=np.minimum(np.arange(N),N-np.arange(N)); g=np.exp(-(d[:,None]**2+d[None]**2)/(2*s*s))
roll=lambda i:np.roll(np.roll(g,i//N,0),i%N,1)
pat=np.zeros(N*N,bool); e=np.zeros((N,N))
for i in rng.choice(N*N,N*N//10,replace=False): pat[i]=True; e+=roll(i)
while True:
    c=np.where(pat,e.ravel(),-1).argmax(); pat[c]=False; e-=roll(c); v=np.where(pat,1e9,e.ravel()).argmin(); pat[v]=True; e+=roll(v)
    if v==c: break
rank=np.zeros(N*N,int); ones=pat.sum(); p=pat.copy(); q=e.copy()
for r in range(ones-1,-1,-1): c=np.where(p,q.ravel(),-1).argmax(); p[c]=False; q-=roll(c); rank[c]=r
p=pat.copy(); q=e.copy()
for r in range(ones,N*N): v=np.where(p,1e9,q.ravel()).argmin(); p[v]=True; q+=roll(v); rank[v]=r
im=(rank.reshape(N,N)*256//(N*N)).astype(np.uint8); Image.fromarray(np.dstack([im]*3)).save(sys.argv[1])
f=np.abs(np.fft.fft2(im-im.mean())); print('low/high spectrum',f[:6,:6].mean()/f[40:80,40:80].mean())
