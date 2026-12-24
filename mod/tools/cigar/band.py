"""설빛 로얄 밴드: 진홍 바탕에 돋을새김 금박, 가운데 설화(눈꽃 + 불꽃) 문장. 띠의 길이 방향이 가로."""
import numpy as np
from PIL import Image, ImageDraw, ImageFont, ImageFilter
from scipy.ndimage import gaussian_filter, distance_transform_edt
OUT='D:/countdown/mod/src/main/resources/assets/newyearcountdown/textures/cigar/'; W,H,S=2048,512,2; w,h=W*S,H*S; rng=np.random.default_rng(7)
def layer(): im=Image.new('L',(w,h),0); return im,ImageDraw.Draw(im)
gold,g=layer(); red2,r2=layer(); cx,cy=w//2,h//2; F=lambda s:ImageFont.truetype('C:/Windows/Fonts/batang.ttc',s*S,index=0)
def star(d,x,y,R,r,n,rot=0,fill=255): d.polygon([(x+np.cos(rot+np.pi*i/n)*(R if i%2==0 else r),y+np.sin(rot+np.pi*i/n)*(R if i%2==0 else r)) for i in range(2*n)],fill=fill)
# 가장자리 줄과 물결 무늬
for y0,t in ((14,10),(30,3),(H-24,10),(H-33,3)): g.rectangle([0,y0*S,w,(y0+t)*S],fill=255)
for i in range(0,W,16):
    for y in (46,H-47): g.ellipse([(i+2)*S,(y-4)*S,(i+10)*S,(y+4)*S],fill=255)
# 당초 무늬: 양옆으로 말리는 덩굴
for side in (-1,1):
    for k in range(5):
        x0=W/2+side*(330+k*132)
        for u in (-1,1):
            p=[]; 
            for a in np.linspace(0,2.35*np.pi,90): q=50*(1-a/(2.6*np.pi)); p.append(((x0+side*q*np.cos(a)*1.05)*S,(H/2+u*(58+q*np.sin(a)*0.9-4))*S))
            g.line(p,fill=255,width=5*S,joint='curve'); g.ellipse([p[-1][0]-7*S,p[-1][1]-7*S,p[-1][0]+7*S,p[-1][1]+7*S],fill=255)
        star(g,x0*S,cy,19*S,7*S,6,np.pi/6)
        g.line([((x0-side*60)*S,cy),((x0-side*24)*S,cy)],fill=255,width=3*S); g.line([((x0+side*24)*S,cy),((x0+side*60)*S,cy)],fill=255,width=3*S)
# 가운데 문장
R=196
r2.ellipse([cx-(R+18)*S,cy-(R+18)*S,cx+(R+18)*S,cy+(R+18)*S],fill=255); g.ellipse([cx-(R+18)*S,cy-(R+18)*S,cx+(R+18)*S,cy+(R+18)*S],fill=255)
g.ellipse([cx-(R+6)*S,cy-(R+6)*S,cx+(R+6)*S,cy+(R+6)*S],fill=0); g.ellipse([cx-R*S,cy-R*S,cx+R*S,cy+R*S],outline=255,width=3*S); g.ellipse([cx-124*S,cy-124*S,cx+124*S,cy+124*S],outline=255,width=4*S)
for i in range(6):
    a=np.pi/6+i*np.pi/3; c,s=np.cos(a),np.sin(a); P=lambda r,t:(cx+(c*r-s*t)*S,cy+(s*r+c*t)*S); g.line([P(0,0),P(112,0)],fill=255,width=9*S)
    for r,t in ((48,24),(72,28),(94,16)):
        for u in (-1,1): g.line([P(r-6,0),P(r+t*0.62,u*t)],fill=255,width=6*S)
    star(g,*P(112,0),10*S,4*S,4,a)
    b=a+np.pi/6
    for q in range(3): e=60+q*20; g.ellipse([cx+np.cos(b)*e*S-(5-q)*S,cy+np.sin(b)*e*S-(5-q)*S,cx+np.cos(b)*e*S+(5-q)*S,cy+np.sin(b)*e*S+(5-q)*S],fill=255)
star(g,cx,cy,26*S,11*S,12)
def ring(text,font,rad,up):
    im=ImageFont.truetype(*font) if isinstance(font,tuple) else font; ws=[im.getlength(ch)+6*S for ch in text]; tot=sum(ws); a=-tot/2/rad
    for ch,l in zip(text,ws):
        m=a+l/2/rad; t=Image.new('L',(120*S,120*S),0); ImageDraw.Draw(t).text((60*S,60*S),ch,font=im,fill=255,anchor='mm'); t=t.rotate(-np.degrees(m) if up else np.degrees(m),resample=Image.BICUBIC)
        x=cx+np.sin(m)*rad; y=cy-np.cos(m)*rad if up else cy+np.cos(m)*rad; gold.paste(255,(int(x-60*S),int(y-60*S)),t); a+=l/rad
ring('SEOLBIT ROYALE',F(44),160*S,True); ring('EST · 2027',F(40),160*S,False)
for side,t in ((-1,'설빛'),(1,'로얄')):
    x=cx+side*262*S; g.rectangle([x-50*S,cy-34*S,x+50*S,cy+34*S],fill=0); g.text((x,cy),t,font=F(46),fill=255,anchor='mm')
G=np.asarray(gold.resize((W,H),Image.LANCZOS)).astype(float)/255; D=np.asarray(red2.resize((W,H),Image.LANCZOS)).astype(float)/255
noise=lambda s: (lambda z:z/z.std())(gaussian_filter(rng.normal(size=(H,W)),s,mode='wrap'))
hgt=gaussian_filter(np.minimum(distance_transform_edt(G>0.5),7)/7,1.2)*0.75+gaussian_filter(D,6)*0.25; hgt+=0.010*noise(1.0)+0.02*noise(9)
sc=np.zeros((H,W))
im=Image.new('L',(W,H),0); d=ImageDraw.Draw(im)
for _ in range(150): x,y,a,l=rng.random()*W,rng.random()*H,rng.normal(0,0.5),rng.random()**2*220+10; d.line([(x,y),(x+np.cos(a)*l,y+np.sin(a)*l)],fill=int(rng.integers(40,190)),width=1)
sc=gaussian_filter(np.asarray(im).astype(float)/255,0.5); wear=np.clip(noise(5)-1.75,0,1)*0.8
foil=np.clip(G-wear-0.15*sc,0,1); base=np.array([0.44,0.035,0.055]); dark=np.array([0.055,0.03,0.045]); c=base*(1-D[...,None])+dark*D[...,None]; c=c*(1+0.05*noise(2)[...,None]+0.04*noise(30)[...,None]); c=c*(1-0.35*gaussian_filter(G,4)[...,None]*(1-G[...,None])); c=c*(1-foil[...,None])+np.array([0.85,0.62,0.28])*foil[...,None]
save=lambda n,a: Image.fromarray((np.clip(a,0,1)*255+0.5).astype(np.uint8)).save(OUT+n+'.png',optimize=True)
save('band_c',np.dstack([c,foil])); gy,gx=np.gradient(hgt); save('band_n',np.dstack([gx*3+0.5,gy*3+0.5,hgt,np.clip(sc+wear,0,1)]))
Image.fromarray((np.clip(c,0,1)*255).astype(np.uint8)).save('C:/Users/User/.claude/jobs/146b6160/tmp/cigar/band.png')
