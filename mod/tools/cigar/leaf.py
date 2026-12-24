"""담뱃잎·재·단면 텍스처. 전부 식으로 만든다 (사진 없음). 실행: python leaf.py
  leaf_c : rgb 잎 색의 결(평균 0.5), a 높이        가로 160mm × 세로 40mm, 네 변이 이어진다
  leaf_n : rg 기울기, b 거칠기, a 잎맥
  ash    : r 밝기, g 높이, b 금(균열), a 큰 덩이 높이   축 40mm × 둘레 60mm, 이어진다
  foot   : rgb 단면 색, a 높이                      지름 1.1배 정사각
"""
import numpy as np, sys
from PIL import Image
from scipy.ndimage import gaussian_filter, map_coordinates
from scipy.spatial import cKDTree
OUT='D:/countdown/mod/src/main/resources/assets/newyearcountdown/textures/cigar/'
rng=np.random.default_rng(20270101)
def fbm(h,w,mm_h,mm_w,lo,hi,beta=1.6,aniso=1.0):
    """파장 lo~hi mm 의 이어지는 잡음 (평균 0, 표준편차 1). aniso>1 이면 가로로 길쭉하다"""
    fy=np.fft.fftfreq(h,mm_h/h)[:,None]; fx=np.fft.rfftfreq(w,mm_w/w)[None]*aniso; f=np.hypot(fy,fx)
    a=np.where((f>1/hi)&(f<1/lo),np.maximum(f,1e-6)**(-beta),0); z=np.fft.irfft2(a*np.exp(2j*np.pi*rng.random(a.shape)),(h,w)); return z/z.std()
def warp(img,dy,dx):
    h,w=img.shape; y,x=np.mgrid[0:h,0:w]; return map_coordinates(img,[y+dy,x+dx],order=1,mode='grid-wrap')
def voronoi(h,w,mm_h,mm_w,cell,sy=1,sx=1,dy=0,dx=0):
    n=int(mm_h*mm_w/cell**2/(sy*sx)); p=rng.random((n,2))*[mm_h,mm_w]; q=np.concatenate([p+[i*mm_h,j*mm_w] for i in(-1,0,1) for j in(-1,0,1)])/[sy,sx]
    y,x=np.mgrid[0:h,0:w]; pts=np.stack([(y*mm_h/h+dy)/sy,(x*mm_w/w+dx)/sx],-1).reshape(-1,2); d,i=cKDTree(q).query(pts,3,workers=-1)
    return d.reshape(h,w,3),(i%n)[:,:1].reshape(h,w),n
def save(n,*ch): Image.fromarray((np.clip(np.stack(ch,-1),0,1)*255+0.5).astype(np.uint8)).save(OUT+n+'.png',optimize=True)

def leaf():
    H,W,mh,mw=640,2560,40.,160.; px=mw/W; y,x=np.mgrid[0:H,0:W]*px
    wx,wy=fbm(H,W,mh,mw,8,80,2)*1.6+fbm(H,W,mh,mw,1.5,8,1.5)*0.16, fbm(H,W,mh,mw,8,80,2)*1.6+fbm(H,W,mh,mw,1.5,8,1.5)*0.16
    X,Y=x+wx,y+wy
    def lines(kx,ky,keep,width,seed):
        """k·x = 정수인 선들. 선마다 굵기와 있고 없음을 달리한다"""
        ph=(kx*X/mw+ky*Y/mh); i=np.round(ph); r=np.random.default_rng(seed); t=r.random(4096); g=1/np.hypot(kx/mw,ky/mh); d=np.abs(ph-i)*g
        q=t[(i.astype(int)*7919)%997]; wd=width*(0.55+0.9*q)*(1+0.35*fbm(H,W,mh,mw,10,60)); on=(t[1000+(i.astype(int)*104729)%997]<keep)
        return np.exp(-(d/np.maximum(wd,0.03))**2)*on*(0.5+0.5*q)
    v1=lines(9,3,0.8,0.34,1); v2=lines(-22,9,0.45,0.13,2)*np.clip(0.55+0.5*fbm(H,W,mh,mw,4,25),0,1); v3=lines(34,14,0.5,0.09,3)*np.clip(0.4+0.6*fbm(H,W,mh,mw,3,18),0,1)
    d,i,n=voronoi(H,W,mh,mw,1.25,0.8,1.5,wy*0.6,wx*0.6); net=np.exp(-((d[...,1]-d[...,0])/0.075)**2); d2,_,_=voronoi(H,W,mh,mw,0.42,0.8,1.3); net2=np.exp(-((d2[...,1]-d2[...,0])/0.05)**2)
    cell=rng.random(n)[i]; veins=np.clip(v1+0.6*v2+0.45*v3,0,1.3)
    fib=fbm(H,W,mh,mw,0.16,1.2,0.8,0.16); tooth=np.clip(fbm(H,W,mh,mw,0.22,0.6,0.3)-0.9,0,2)     # 잎 결, 이(tooth) 같은 잔 돌기
    wr=fbm(H,W,mh,mw,1.2,9,1.4,0.35); wr=-np.exp(-(wr/0.10)**2)*np.clip(fbm(H,W,mh,mw,6,30),0,1.4)    # 잔주름은 골로 접힌다
    height=0.110*v1+0.045*v2+0.03*v3+0.016*net+0.006*net2+0.006*fib+0.014*tooth+0.020*wr+0.012*fbm(H,W,mh,mw,1,6)+0.03*fbm(H,W,mh,mw,6,40)    # mm
    oil=np.clip(0.5+0.28*fbm(H,W,mh,mw,3,50)+0.12*fbm(H,W,mh,mw,0.5,3),0,1); mott=fbm(H,W,mh,mw,3,60,1.4); fine=fbm(H,W,mh,mw,0.3,3,0.9)
    spots=np.clip(fbm(H,W,mh,mw,0.5,2.2,0.6)-2.1,0,1)
    l=0.5*(1+0.17*mott+0.07*fine+0.05*fib+0.10*(cell-0.5)-0.10*net-0.05*net2+0.10*v1-0.10*np.clip(gaussian_filter(v1,10,mode='wrap')*2-v1,0,1)-0.05*v2+0.25*wr-0.5*spots-0.08*oil)
    red=1+0.018*fbm(H,W,mh,mw,5,60); blue=1-0.03*mott+0.02*fbm(H,W,mh,mw,2,20)
    hs=(height-height.min())/(height.max()-height.min()); save('leaf_c',l*red,l,l*blue,hs)
    gy,gx=(np.roll(height,-1,0)-np.roll(height,1,0))/(2*px),(np.roll(height,-1,1)-np.roll(height,1,1))/(2*px); print('slope',np.abs(gx).mean(),np.percentile(np.abs(gx),99))
    rough=np.clip(0.62-0.26*oil+0.05*fine+0.10*np.clip(veins,0,1)-0.2*wr*0.3,0.2,1); save('leaf_n',gx*0.9+0.5,gy*0.9+0.5,rough,np.clip(veins,0,1))

def ash():
    H,W,mh,mw=1024,704,60.,40.; px=mw/W     # 세로 = 둘레, 가로 = 축
    wx,wy=fbm(H,W,mh,mw,2,20)*0.55+fbm(H,W,mh,mw,0.4,2)*0.10,fbm(H,W,mh,mw,2,20)*0.55+fbm(H,W,mh,mw,0.4,2)*0.10
    d,i,n=voronoi(H,W,mh,mw,3.1,1.5,0.8,wy,wx); c1=np.exp(-((d[...,1]-d[...,0])/0.16)**2); big=rng.random(n)[i]
    e,j,m=voronoi(H,W,mh,mw,1.0,1.4,0.75,wy,wx); c2=np.exp(-((e[...,1]-e[...,0])/0.08)**2); small=rng.random(m)[j]
    y,x=np.mgrid[0:H,0:W]*px; k=7; ph=(x+wx*1.6+fbm(H,W,mh,mw,8,60)*0.8)*k/mw; ring=0.5+0.5*np.cos(2*np.pi*ph); ring=ring**6     # 한 모금마다 남는 가는 띠
    gr=fbm(H,W,mh,mw,0.12,0.9,0.5); lay=fbm(H,W,mh,mw,1,10,1.3,0.5)
    height=0.5+0.12*lay+0.20*(big-0.5)+0.11*(small-0.5)-0.30*c1-0.13*c2+0.035*gr-0.09*ring; l=0.72+0.12*(big-0.5)+0.10*(small-0.5)+0.05*lay-0.34*c1-0.16*c2-0.20*ring+0.05*gr
    save('ash',l,height,np.clip(c1+0.5*c2,0,1),np.clip(0.5+0.25*lay+0.5*(big-0.5),0,1))

def foot():
    N=1024; y,x=(np.mgrid[0:N,0:N]+0.5)/N*2.2-1.1; r=np.hypot(x,y); a=np.arctan2(y,x)
    f=lambda lo,hi,b=1.6: fbm(N,N,22,22,lo,hi,b)
    # 속잎은 길이로 접혀 말려 있다: 뒤틀린 결의 등고선이 잎 한 장씩의 단면이 된다
    u=x*3.1+0.55*f(3,14)+0.16*f(0.8,3); v=y*3.1+0.55*f(3,14)+0.16*f(0.8,3); s=np.sin(u*2.1+1.7*np.sin(v*1.3))+np.sin(v*2.3+1.9*np.sin(u*1.1+0.6)); ph=s*5.2+1.4*f(2,9); fr=ph-np.floor(ph); lid=np.floor(ph).astype(int)%251
    t=rng.random(251)[lid]; edge=np.minimum(fr,1-fr); gap=np.exp(-(edge/0.10)**2); hole=np.clip(f(0.7,2.4,1.0)-1.35,0,1)*1.3
    lig=0.40+0.26*(t-0.5)+0.07*f(0.3,2,0.8)-0.26*gap-0.6*hole; h=0.62+0.25*(t-0.5)-0.45*gap-0.8*hole+0.05*f(0.2,1,0.5)
    # 겉: 바인더와 래퍼가 얇은 고리로 감긴다
    rr=r+0.006*f(3,20); ring=((rr-0.90)/0.035); R=(rr>0.90); rf=ring-np.floor(ring); rg=np.exp(-(np.minimum(rf,1-rf)/0.12)**2)
    lig=np.where(R,0.33+0.05*f(0.4,3)-0.2*rg,lig); h=np.where(R,0.66-0.3*rg,h); hue=t*0.5+0.25*f(2,12)
    save('foot',lig*(1.0+0.05*hue),lig*(0.80+0.03*hue),lig*(0.60-0.02*hue),h)
for n in (sys.argv[1:] or ['leaf','ash','foot']): globals()[n]()
