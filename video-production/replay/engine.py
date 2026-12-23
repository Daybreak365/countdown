import math,sys,json,ctypes as ct,os,functools,bisect,random
from math import sin,cos,pi
from pathlib import Path as P
from bisect import bisect_right
import numpy as np
from PIL import Image,ImageDraw,ImageFont,ImageColor,ImageFilter
from functools import lru_cache
HERE=P(__file__).resolve().parent;ROOT=HERE.parent;RES=ROOT/'res'
ASSETS=json.loads((ROOT/'assets.local.json').read_text())
def asset(name):
    return P(ASSETS[name])
sys.path.insert(0,str(ROOT))
_lib=ct.CDLL(str(HERE/'paint2.so'))
_lib.render.argtypes=[ct.c_int,ct.c_int,ct.c_void_p,ct.c_void_p,ct.c_void_p,ct.c_void_p,ct.c_int]
_lib.render.restype=None
_lib.downsample.argtypes=[ct.c_int,ct.c_int,ct.c_void_p,ct.c_void_p]
_lib.downsample.restype=None
def clamp(t):return max(0,min(1,t))
def ease(t):
    t=clamp(t);return t*t*(3-2*t)
def lerp(a,b,t):
    if isinstance(a,(tuple,list,np.ndarray)):return tuple(x+(y-x)*t for x,y in zip(a,b))
    return a+(b-a)*t
def _between(t,keys,e):
    if t<=keys[0][0]:return keys[0][1]
    for i in range(1,len(keys)):
        if keys[i][0]>=t:
            a,b=keys[i-1],keys[i]
            f=(t-a[0])/(b[0]-a[0])
            return lerp(a[1],b[1],ease(f) if e else f)
    return keys[-1][1]
def linear(t,keys):return _between(t,keys,False)
def smooth(t,keys):return _between(t,keys,True)
@lru_cache(None)
def font(size):
    return ImageFont.truetype('/usr/share/fonts/opentype/noto/NotoSansCJK-Bold.ttc',int(size),index=1)
@lru_cache(2048)
def rgb(c):
    if isinstance(c,str):return ImageColor.getrgb(c)[:3]
    if isinstance(c,(int,np.integer)):return tuple((int(c)>>k)&255 for k in (16,8,0))
    return tuple(int(x) for x in c[:3])
@lru_cache(512)
def sign(text,color='#ffffff',bg=None,size=56,pad=4):
    text=str(text);f=font(size)
    a,b,c,d=f.getbbox(text)
    img=Image.new('RGBA',(max(1,c-a+pad*2),max(1,d-b+pad*2)),(0,0,0,0) if bg is None else rgb(bg)+(255,))
    ImageDraw.Draw(img).text((pad-a,pad-b),text,fill=rgb(color),font=f)
    return img
@lru_cache(None)
def material(tex):
    if tex in ('jjan_white','white',None):return None
    return Image.open(asset(tex.split('/')[-1].replace('.png','')+'.png')).convert('RGBA')
@lru_cache(None)
def token(kind):
    return Image.open(asset('chip_'+kind+'.png')).convert('RGBA')
_texaddr=[];_free=[]
class _Tex:
    def __init__(self,obj):
        self.ar=np.asarray(obj if obj.mode=='RGBA' else obj.convert('RGBA'),dtype=np.uint8,order='C')
        desc=(self.ar.ctypes.data,obj.width,obj.height)
        if _free:self.idx=_free.pop();_texaddr[self.idx]=desc
        else:self.idx=len(_texaddr);_texaddr.append(desc)
    def __del__(self):
        _free.append(self.idx)
def texinfo(img):
    if not hasattr(img,'_render'):img._render=_Tex(img)
    return img._render
class Mesh:
    def __init__(self):
        self.q=[];self.arrays=[];self.owned={};self._compiled=None
    def _idx(self,img):
        x=texinfo(img);self.owned[x.idx]=x
        return x.idx
    def compile(self):
        if self._compiled is None:
            a=self.arrays[:]
            if self.q:a.append(np.asarray(self.q,dtype=np.float32).reshape(-1,16))
            self._compiled=np.ascontiguousarray(np.concatenate(a) if len(a)>1 else a[0] if a else np.empty((0,16)),dtype=np.float32)
        return self._compiled
    def quad(self,tl,tr,br,bl,tex,shade=1.0):
        if isinstance(tex,Image.Image):
            tid=self._idx(tex);r=g=b=shade
        else:
            tid=-1;r,g,b=(a*shade/256 for a in rgb(tex))
        self.q.append((*tl,*tr,*br,*bl,tid,r,g,b));self._compiled=None
    def top(self,x0,y,z0,x1,z1,tex):self.quad((x0,y,z0),(x1,y,z0),(x1,y,z1),(x0,y,z1),tex)
    def front(self,x0,y0,z,x1,y1,tex):self.quad((x0,y1,z),(x1,y1,z),(x1,y0,z),(x0,y0,z),tex)
    def box(self,x,y,z,X,Y,Z,color,tex=None):
        if x>X:x,X=X,x
        if y>Y:y,Y=Y,y
        if z>Z:z,Z=Z,z
        texture=tex if isinstance(tex,Image.Image) else material(tex)
        tid=self._idx(texture) if texture is not None else -1
        r,g,b=rgb(color)
        f=1/256 if tid==-1 else 1/241
        r*=f;g*=f;b*=f
        self.q.extend([(x,Y,z,X,Y,z,X,Y,Z,x,Y,Z,tid,r,g,b),
         (x,y,Z,X,y,Z,X,y,z,x,y,z,tid,r*.56,g*.56,b*.59),
         (x,Y,Z,X,Y,Z,X,y,Z,x,y,Z,tid,r*.91,g*.91,b*.93),
         (X,Y,z,x,Y,z,x,y,z,X,y,z,tid,r*.81,g*.81,b*.84),
         (X,Y,Z,X,Y,z,X,y,z,X,y,Z,tid,r*.73,g*.73,b*.77),
         (x,Y,z,x,Y,Z,x,y,Z,x,y,z,tid,r*.83,g*.83,b*.85)])
        self._compiled=None
    def text(self,x,y,z,text,width,color='#ffffff',plane='top',bg=None,**kw):
        img=sign(str(text),color,bg,kw.get('size',56),kw.get('pad',4));a=width/2;b=a*img.height/img.width
        if plane=='front':self.front(x-a,y-b,z,x+a,y+b,img)
        else:self.top(x-a,y,z-b,x+a,z+b,img)
    def add(self,other,offset=(0,0,0),yaw=0,pitch=0,roll=0,scale=1):
        v=other.compile().copy()
        if len(v)==0:return
        a,b=math.cos(yaw),math.sin(yaw);c,d=math.cos(pitch),math.sin(pitch);e,f=math.cos(roll),math.sin(roll)
        mat=np.array([[a*e,b*d*e-c*f,b*c*e+d*f],[a*f,b*d*f+c*e,b*c*f-d*e],[-b,a*d,a*c]],np.float32)*scale
        w=v[:,:12].reshape((-1,4,3))
        w[:]=np.einsum('ijk,lk->ijl',w,mat)+np.array(offset,dtype=np.float32)
        self.arrays.append(v);self.owned.update(other.owned);self._compiled=None
    def line(self,x0,z0,x1,z1,w,y0,y1,color):
        l=math.hypot(x1-x0,z1-z0)
        if not l:return
        ux=(z1-z0)/l*w*.5;uz=(x0-x1)/l*w*.5
        self.poly([(x0-ux,z0-uz),(x1-ux,z1-uz),(x1+ux,z1+uz),(x0+ux,z0+uz)],y0,y1,color)
    def poly(self,pts,y0,y1,color):
        u=[(x,y1,z) for x,z in pts];bot=[(x,y0,z) for x,z in pts]
        for i in range(len(pts)):
            self.quad(u[i-1],u[i],bot[i],bot[i-1],color,.80+.1*sin(i*2*pi/len(pts)))
        for i in range(1,len(u)-1,2):
            j=min(i+2,len(u)-1)
            self.quad(u[0],u[i],u[i+1],u[j],color)
            self.quad(bot[0],bot[i],bot[i+1],bot[j],color,.66)
    def disc(self,x,y0,z,r,y1,color,n=24):
        self.poly([(x+r*cos(2*pi*j/n),z+r*sin(2*pi*j/n)) for j in range(n)],y0,y1,color)
    def chip(self,x,y,z,kind='diamond',r=.08):
        c={'wood':'#976039','iron':'#bfc7d3','gold':'#f4ba37','diamond':'#36d4ce','netherite':'#413649'}[kind]
        self.disc(x,y,z,r*.88,y+r*.31,c,14)
        self.top(x-r,y+r*.32,z-r,x+r,z+r,token(kind))
def view(eye,target,fov,w=1280,h=720):
    eye=np.array(eye);p=np.array(target)-eye;p=p/np.linalg.norm(p)
    right=np.cross(p,[0.,1.,0.])
    if np.linalg.norm(right)<1e-6:right=np.array([1.,0.,0.])
    right/=np.linalg.norm(right);down=np.cross(p,right)
    f=h*.5/math.tan(math.radians(fov)*.5)
    M=np.array([right*f,down*f,p]);M=np.column_stack((M,-M@eye))
    return np.asarray(M,dtype=np.float32,order='C')
def render3d(scene,w=1280,h=720,room=None):
    m=view(scene['eye'],scene['target'],scene['fov'],w,h)
    meshes=scene['meshes']+([room] if room is not None and scene.get('room',True) else [])
    verts=[o.compile() for o in meshes]
    geom=np.asarray([(a.ctypes.data,len(a)) for a in verts],np.int64)
    textures=np.asarray(_texaddr,np.int64)
    img=np.empty((h,w),np.uint32);img.fill(0xff291811)
    _lib.render(w,h,m.ctypes.data,img.ctypes.data,textures.ctypes.data,geom.ctypes.data,len(verts))
    if w==2560 and h==1440:
        tmp=np.empty((720,1280),np.uint32)
        _lib.downsample(1280,720,img.ctypes.data,tmp.ctypes.data)
        img=tmp
    def project(xyz):
        x,y,z=m@(*xyz,1.)
        return (640.+x/(z if z else 1)*1280/w,360.+y/(z if z else 1)*720/h,z)
    return Image.frombuffer('RGBA',(img.shape[1],img.shape[0]),img,'raw','RGBA',0,1).convert('RGB'),project
