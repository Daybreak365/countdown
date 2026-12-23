"""CrashTable and CrashFlight replay. Distances in blocks, time in seconds."""
from engine import *
from math import pi, sin, cos, sqrt, exp, hypot, atan2
from bisect import bisect_right
from functools import lru_cache
import math, random
from PIL import Image, ImageDraw

DATA = HERE/'crash'
BRASS=0xffe8c46a
GOLD='#ffd54f'; LOSS='#ff9e6b'; COLD='#9fb4cc'; RED='#ff6b5e'; WHITE='#ffffff'
OWNERS=['#7fffd4','#ffcb6c','#e4b1ff']
POSITION=[(1.26*sin(a),1.26*cos(a)) for a in (-.385,0,.385)]
PATH=[tuple(map(float,p.split())) for p in (DATA/'rocket.txt').read_text().splitlines()]
CAP=math.asin(.74/.78)
def cap(u):
    return (2.34+.78*sin(u*CAP),1.05*cos(u*CAP))

def table():
    m=Mesh()
    pieces=[]
    layers={}
    for line in (DATA/'parts.txt').read_text().splitlines():
        _,*coords,tex,c=line.split()
        x,y,z,X,Y,Z=map(float,coords)
        x,X=sorted((x,X))
        z,Z=sorted((z,Z))
        pieces.append((x,y,z,X,Y,Z,int(c,16),tex))
        layers.setdefault((y,Y,z),[]).append((x,X))
    # Nearest first. The Java discs consist of dozens of touching slices;
    # cull their hidden seams before they enter the software depth buffer.
    for x,y,z,X,Y,Z,c,tex in sorted(pieces,key=lambda p:-p[5]):
        m.box(x,y,z,X,Y,Z,c,tex=tex)
        top,bottom,front,back,right,left=m.q[-6:]
        del m.q[-6:]
        if Y<1.8:m.q.append(top)
        if y>1.6:m.q.append(bottom)
        if X<1.45:m.q.append(right)
        if x>-.70:m.q.append(left)
        runs=[(x,X)]
        for a,b in layers.get((y,Y,Z),[]):
            runs=[(l,r) for p,q in runs for l,r in ((p,min(a,q)),(max(b,p),q)) if l<r]
        for l,r in runs:
            m.q.append((l,Y,Z,r,Y,Z,r,y,Z,l,y,Z,*front[12:]))
    rib=Mesh()
    rib.box(-.009,.98,1.038,.009,2.34,1.056,BRASS,tex='jjan_metal')
    for k in range(9):
        y,z=cap(k/9)
        Y,Z=cap((k+1)/9)
        seg=Mesh()
        seg.box(-.009,0,-.012,.009,hypot(Y-y,Z-z)+.004,.006,BRASS,tex='jjan_metal')
        rib.add(seg,offset=(0,y,z),pitch=atan2(Z-z,Y-y))
    half=1.05*math.tan(pi/24)+.002
    band=Mesh()
    band.box(-half,2.328,1.04,half,2.352,1.06,BRASS,tex='jjan_metal')
    for k in range(24):
        m.add(band,yaw=k*pi/12)
        if k%2:m.add(rib,yaw=k*pi/12)
    return m

def rocket():
    m=Mesh()
    m.box(-.02,0,-.02,.02,.085,.02,0xffc8313a,tex='jjan_fabric')
    for r,y,Y in ((.022,.012,.02),(.022,.066,.074),(.014,.085,.1),(.007,.1,.116)):
        m.box(-r,y,-r,r,Y,r,BRASS,tex='jjan_metal')
    m.box(.021,-.1,-.004,.028,.05,.004,0xffc9a26b,tex='jjan_wood')
    return m

TABLE=table()
ROCKET=rocket()
def path(v):
    x=max(0,min(1880,200*v))
    j=min(1879,int(x))
    return tuple(a+(b-a)*(x-j) for a,b in zip(PATH[j],PATH[j+1]))

@lru_cache(None)
def panel(status,burst):
    p=Image.new('RGB',(620,230),'#101720')
    d=ImageDraw.Draw(p)
    d.text((20,24),'지난 불꽃',fill='#9fb0c2',font=font(24),anchor='lm')
    vals=[1.51,.86,3.21,1.13,.98,2.49]
    if burst:vals.insert(0,.96)
    for j,val in enumerate(vals[:6]):
        x=20+(j%3)*197
        y=51+(j//3)*58
        d.rectangle((x,y,x+184,y+50),fill='#1e2732' if j else '#2b3a50')
        d.text((x+92,y+23),f'{val:.2f}배',fill=LOSS if val<1 else COLD if val<2 else '#7fe3a0',font=font(30),anchor='mm')
    d.text((310,192),status,fill='#ffe9a8',font=font(27),anchor='mm')
    return p

@lru_cache(256)
def display(text,color,status,burst):
    m=Mesh()
    width=.92 if len(text)>4 else .65 if len(text)>2 else .49
    m.text(0,3.47,.533,text,width,color,'front')
    m.front(-.62,.24,1.347,.62,.70,panel(status,burst))
    return m

def panes():
    rows=[(.99,1.05)]+[cap(k/6) for k in range(7)]
    for j in range(36):
        a=j*pi/18
        b=(j+1)*pi/18
        L=[(r*sin(a),y,r*cos(a)) for y,r in rows]
        R=[(r*sin(b),y,r*cos(b)) for y,r in rows]
        yield sin((a+b)/2),cos((a+b)/2),j%9 in (2,4),L,R
GLASS=list(panes())
def glass(d,project,eye):
    for nx,nz,streak,L,R in GLASS:
        vx,vz=eye[0]-nx*1.05,eye[2]-nz*1.05
        face=(nx*vx+nz*vz)/hypot(vx,vz)
        if face<=0:continue
        alpha=int(7+58*(1-face)**2.2+16*streak)
        def side(row):
            return [project(p) for p in row]
        l,r=side(L),side(R)
        for j in range(7):
            quad=l[j],r[j],r[j+1],l[j+1]
            if min(p[2] for p in quad)<.1:continue
            d.polygon([p[:2] for p in quad],(214,236,255,alpha))

# Screen-space billboards at the projected world positions of the firework particles.
rng=random.Random(82)
RAND=[[rng.random() for _ in range(6)] for _ in range(1024)]
@lru_cache(240)
def bloom(r,rgb,alpha):
    a=np.arange(-r,r+1,dtype=np.float32)/r
    p=np.exp(-6*(a*a+(a*a)[:,None]))
    sprite=Image.new('RGBA',(r*2+1,r*2+1),rgb)
    sprite.putalpha(Image.fromarray((alpha*p).astype('uint8')))
    return sprite
def glow(img,x,y,r,rgb,alpha):
    if not (-r<x<1280+r and -r<y<720+r) or alpha<4:return
    r=max(3,round(r)) if r<22 else min(330,round(r/6)*6)
    s=bloom(r,rgb,max(8,round(min(alpha,248)/8)*8))
    img.paste(s,(int(x)-r,int(y)-r),s)

def fire(img,d,project,eye,fov,t,v,flight,fuse,burst,events):
    focal=360/math.tan(fov*pi/360)
    if flight>0 and burst<1:
        # Stars flow in reverse at the dip.
        ticks=20*v
        show=clamp((ticks-40)/60)*clamp(1-burst)
        scroll=.010*ticks+.011*ticks*min(1,ticks/700)-.7*clamp((ticks-152)/14)
        for depth,h,a,r,s,_ in RAND[:70]:
            dep=.45+.55*depth
            y=(h*1.62-scroll*dep)%1.62
            radius=(.28+.68*sqrt(r))*.97*sqrt(max(0,1-(max(0,y-.99)/.78)**2))
            x=cos(a*2*pi)*radius
            z=sin(a*2*pi)*radius
            length=(.010+.022*min(1,ticks/700))*dep*1.6
            px,py,n=project((x,1.35+y,z))
            qx,qy,_=project((x,1.35+y+length,z))
            intensity=show*(.45+.75*s)*min(1,min(y,1.62-y)/.22)
            if n>.1 and intensity>0:
                d.line((px,py,qx,qy),(189,222,255,round(193*intensity)),width=max(1,round(.005*focal/n)))
    if fuse:
        for i, (a,s,h,*_) in enumerate(RAND[:14]):
            u=(12*t+i/14)%1
            r=(.05+.07*s)*u
            x,y,z=project((cos(a*2*pi)*r,1.08+(.05+.09*h)*u-.08*u*u,sin(a*2*pi)*r))
            glow(img,x,y,.019*focal/z,(255,194,85),200*(1-u))
            d.rectangle((x-1,y-1,x+1,y+1),(255,235,180,round(250*(1-u))))
    if flight>=0 and burst<.75:
        # The replay can slow down during narration. Keep the combustion alive.
        last=int((flight-max(0,burst))*150)
        for j in range(max(0,last-112),last+1):
            h,a,r,f,s,_=RAND[j%1024]
            age=flight-j/150
            life=.75*(.35+.65*h)
            if age>life:continue
            u=age/life
            a*=pi*2
            fall=.32+.3*f
            x,y,z=path(v-max(0,age-max(0,burst)))
            x+=cos(a)*.045*r*u
            z+=sin(a)*.045*r*u
            y-=.043+fall*age+.25*age*age
            if y<1:continue
            px,py,n=project((x,y,z))
            qx,qy,_=project((x,y+(.5*age+fall)*.045,z))
            if n<.1:continue
            intensity=clamp((1-u)*(.55+.7*s))
            color=(255,int(209-110*u),int(123-85*u))
            d.line((px,py,qx,qy),(*color,round(238*intensity)),width=max(1,round(.004*focal/n)))
            if j%3==0:glow(img,px,py,.025*focal/n,(255,143,36),110*intensity)
        if burst<0:
            x,y,z=path(v)
            px,py,n=project((x,y-.047,z))
            if n>.1:
                size=focal/n
                glow(img,px,py,.19*size,(255,131,38),58)
                glow(img,px,py,.055*size,(255,185,73),226)
                glow(img,px,py,.025*size,(255,248,197),244)
    for origin,age,color,count,duration,size in events:
        if not 0<=age<duration:continue
        x0,y0,z0=origin
        x,y,n=project(origin)
        if n<=.1:continue
        u=age/duration
        is_final=count>80
        glow(img,x,y,focal/n*(.24+size*u),color,175*exp(-u*5))
        glow(img,x,y,focal/n*(.10+size*u*.33),(255,249,205),230*exp(-u*14))
        for i,(a,b,r,h,s,o) in enumerate(RAND[210:210+count]):
            if u>.59+.41*h:continue
            upward=b*2-1
            side=sqrt(1-upward**2)
            dx,dy,dz=cos(a*2*pi)*side,upward,sin(a*2*pi)*side
            radius=size*(.54+.58*r)
            def pt(w):
                dist=radius*(1-exp(-w*4.9))
                return (x0+dx*dist,y0+dy*dist-(.44 if is_final else .13)*w*w,z0+dz*dist)
            q=pt(u)
            if q[1]<1.01:continue
            sx,sy,sz=project(q)
            xp,yp,_=project(pt(max(0,u-.075-.05*s)))
            if sz<.1:continue
            intensity=clamp((.59+.41*h-u)*3.5)
            if is_final and u>.21:
                intensity*=.58+.42*cos(44*age+o*2*pi)
            width=max(1,round(focal/sz*.005))
            d.line((sx,sy,xp,yp),(*color,round(170*intensity)),width=width)
            glow(img,sx,sy,.022*focal/sz,color,140*intensity)
            d.rectangle((sx-width/2,sy-width/2,sx+width/2,sy+width/2),(255,245,213,round(255*intensity)))

def camera(t,T):
    # Pose keys are eye, crosshair and vertical field of view.
    x,z=POSITION[0]
    if t<T[1]:
        keys=[(0,(1.45,1.72,4.4,0,1.89,0,53)),(.84,(.9,1.72,4.22,0,1.9,0,51)),
              (2.12,(-.32,1.75,2.82,0,1.045,1.21,38)),(T[1],(-.1,1.77,2.47,0,1.026,1.2,35))]
    elif t<T[2]:
        keys=[(T[1],(.24,1.76,2.35,-.18,1.56,.19,24)),(T[1]+1.25,(.34,1.77,2.48,-.18,1.49,.22,26)),
              (T[1]+3.15,(.18,1.71,2.56,-.08,1.00,1.20,33)),(T[2],(-.04,1.71,2.59,.02,1.00,1.21,33))]
    elif t<T[3]:
        keys=[(T[2],(-.51,1.76,3.32,-.04,3.35,.55,26)),(T[2]+1.7,(-.21,1.76,3.41,0,3.38,.55,25)),
              (T[2]+3.55,(-.31,1.65,3.4,0,1.87,0,52)),(T[3],(-.42,1.65,3.38,0,1.84,0,53))]
    elif t<T[7]:
        keys=[(T[3],(-.42,1.65,3.38,0,1.84,0,53)),(T[3]+1.5,(-.69,1.68,2.2,x,.962,z,36)),
              (T[4],(-.62,1.71,2.13,x,.962,z,34)),(T[4]+2.42,(-.57,1.69,2.02,x,.962,z,33)),
              (T[4]+4,(-.64,1.68,2.30,x,.962,z,36)),(T[5]+.45,(-.45,1.70,2.76,0,1.03,1.20,38)),
              (T[5]+2.10,(-.23,1.70,3.62,0,3.34,.49,29)),(T[5]+3.02,(-.23,1.70,3.62,0,3.34,.49,29)),
              (T[6]+.12,(-.25,1.68,3,0,1.59,1.05,51)),(T[6]+2.02,(-.20,1.73,2.79,.01,1.46,1.05,43)),
              (T[7]-.15,(.04,1.63,2.15,.035,1.12,.02,22)),(T[7],(.04,1.63,2.15,.035,1.12,.02,22))]
    elif t<T[13]:
        keys=[(T[7],(.04,1.63,2.15,.035,1.12,.02,22)),(T[7]+2,(.06,1.66,2.02,.045,1.30,.02,21)),
              (T[8],(.12,1.68,2.15,.05,1.45,.03,23)),(T[8]+1.6,(.17,1.68,3.42,.0,3.29,.53,32)),
              (T[9]-.58,(.22,1.68,3.4,.0,3.32,.53,31)),(T[9]+.9,(.26,1.71,2.55,.09,.99,1.16,36)),
              (T[10]-.68,(.19,1.74,2.50,.09,.99,1.18,36)),(T[10]+.25,(.20,1.72,2.80,-.08,1.51,.45,38)),
              (T[11]-.28,(.14,1.75,2.61,-.09,1.58,.48,31)),(T[11]+1.06,(.13,1.75,2.61,-.10,1.59,.48,31)),
              (T[11]+2.46,(.11,1.76,2.51,-.13,1.62,.48,30)),(T[12]+.38,(-.52,1.75,2.4,x,1.005,z,27)),
              (T[13],(-.34,1.74,2.36,x+.04,1.0,z,29))]
    elif t<T[15]:
        keys=[(T[13],(.25,1.71,3.58,0,3.30,.54,33)),(T[13]+1.26,(.18,1.71,3.51,0,3.32,.54,32)),
              (T[13]+2.06,(.07,1.75,2.45,-.045,1.68,.04,25)),(T[13]+3.59,(.17,1.77,2.42,-.07,1.56,.09,25)),
              (T[14]+.14,(.08,1.73,2.33,0,.96,1.26,33)),(T[14]+.50,(.06,1.73,2.33,0,.96,1.26,33)),
              (T[14]+1.20,(.08,1.74,2.72,-.13,1.29,.91,34)),(T[14]+2.27,(.02,1.73,2.52,-.11,1.02,1.26,29)),(T[15],(.01,1.76,2.42,.0,1.0,1.25,28))]
    else:
        keys=[(T[15],(.01,1.76,2.42,.0,1.0,1.25,28)),(T[15]+.85,(.20,1.72,2.32,-.15,1.46,.1,27)),
              (T[16],(.41,1.75,2.24,-.16,1.53,.03,23)),(T[16]+1.42,(.39,1.74,2.31,-.16,1.52,.04,25)),
              (T[16]+2.72,(.32,1.74,3.65,0,3.28,.52,35)),(T[17],(.32,1.74,3.66,0,3.30,.52,34)),
              (T[17]+1.44,(.16,1.78,2.78,0,1.01,1.20,33)),(T[-1],(-.17,1.74,2.66,.0,1.00,1.19,32))]
    a,b,c,x,y,z,fov=smooth(t,keys)
    return (a,b,c),(x,y,z),fov

@lru_cache(512)
def tag(txt,color,size):
    img=sign(txt,color,size=size,pad=3)
    out=Image.new('RGBA',(img.width+10,img.height+3),(11,15,23,177))
    out.alpha_composite(img,(5,0))
    return out

def chip_labels(img,project,t,stakes,taken,amount,flying,fov):
    # Match CrashRenderer.drawLabels, always facing the viewer.
    for j,(x,z) in enumerate(POSITION):
        if stakes[j]>t:continue
        paid=t>=taken[j]
        px,py,depth=project((x,1.061,z))
        if depth<.15 or px<0 or px>1280 or py>805 or py<70:continue
        scale=min(1.22,max(.68,360/math.tan(fov*pi/360)/depth*.0012))
        def draw(text,col,top,n=23):
            tile=tag(text,col,round(n*scale))
            img.paste(tile,(round(px-tile.width/2),round(top-tile.height)),tile)
            return tile.height
        if paid:
            received=[150,90,0][j]
            h=draw(f'+{received}' if received else '0칩',GOLD if received else RED,py)
            draw(['1.50배','0.90배','폭발'][j],[COLD,LOSS,RED][j],py-h-2,27)
        else:draw(str(amount if flying else 100),OWNERS[j],py)

def scene(t,T):
    i=bisect_right(T,t)-1
    bet,undo,redo=T[3]+1.95,T[4]+1.55,T[4]+4
    votes=[T[6]+s for s in (.44,1.17,1.94)]
    cash1,dip,cash2,end=T[11]+1.05,T[13]+2.19,T[14]+.45,T[16]
    eye,target,fov=camera(t,T)
    v=linear(t,[(T[7],0),(T[8],2.35),(T[10],2.5),(T[11],6.34),(cash1-.29,6.90),
                (T[13],6.90),(T[13]+1.17,7.55),(dip-.05,7.55),(dip,7.60),(cash2-.26,8.75),(T[15],8.75),(end,9.4)])
    stakes=[bet if t<undo else redo,redo+.5,redo+.88]
    taken=[cash1,cash2,end]
    launch=T[7]
    if t<T[2]:
        stakes=[1.82,2.36,2.89]
        if i==1:
            launch=T[1]-9
            v=9.4
            taken=[0,0,T[1]+.12]
    flight=t-launch
    burst=t-taken[2]
    fuse=T[7]-1.2<=t<T[7]
    flying=flight>=0 and burst<0
    cents=int(.5*exp(math.log(.97/.5)*min(v/2.5,1)+.10*max(0,v-2.5))*(.5 if v>=7.6 else 1)*100+1e-5)
    mult=f'{cents/100:.2f}배'
    count=sum(s<=t for s in stakes)
    ready=sum(s<=t for s in votes)
    left=sum(s>t for s in taken)
    deadline=max(0,math.ceil(stakes[0]+15-t))
    m=Mesh()
    if burst>=0:
        big,color,status='0.96배',RED,'0.96배에서 터졌습니다 · 최고 1.60배'
    elif flying:
        big,color,status=mult,LOSS if cents<100 else COLD,f'{left}명 남음 · 건 사람 3명'
        if 0<=t-dip<=1.27:big,color='▼ '+mult,RED
    elif fuse:
        big,color,status='발사!',GOLD,'발사!'
    elif count:
        big,color,status=f'{deadline}초',WHITE,f'{deadline}초 뒤 발사'+(f' · 준비 {ready}/{count}' if count>1 else '')
    else:big,color,status='불꽃 크래시',GOLD,'칩 들고 난간에 우클릭'
    board=display(big,color,status,burst>=0)
    if abs(eye[0])>.56:m.add(board,yaw=pi/2 if eye[0]>0 else -pi/2)
    if burst<0:
        x,y,z=path(v)
        xp,yp,zp=path(v-.075)
        dx,dy,dz=x-xp,y-yp+.02,z-zp
        r=Mesh()
        r.add(ROCKET,yaw=v*1.2)
        m.add(r,offset=(x,y-.045,z),pitch=atan2(dz,hypot(dx,dy)),roll=atan2(-dx,dy))
    for j,(x,z) in enumerate(POSITION):
        placed=t-stakes[j]
        fade=t-taken[j]-(.6 if j==2 else 0)
        if placed>=0 and fade<.7:
            y=.962+.35*max(0,1-placed/.25)**2
            radius=.092*(1-ease(fade/.7))
            m.disc(x,.9605,z,1.02*radius,.962,OWNERS[j])
            m.chip(x,y,z,'diamond',radius)
    events=[]
    for j,(a,c) in enumerate(((cash1,6.9),(cash2,8.75))):
        x,z=POSITION[j]
        events.append(((x*.52/1.26,max(1.45,path(c)[1]-.12),z*.52/1.26),t-a,rgb(OWNERS[j]),46,1.1,.25))
    events.extend([(path(7.6),t-dip,(255,69,40),34,.84,.32),
                   (path(9.4),burst,(255,177,58),172,2.07,.45)])
    def overlay(img,project):
        d=ImageDraw.Draw(img,'RGBA')
        glass(d,project,eye)
        fire(img,d,project,eye,fov,t,v,flight,fuse,burst,events)
        chip_labels(img,project,t,stakes,taken,cents,flying,fov)
        if flying and i>=7 and (t<cash1 or T[13]<=t<cash2 or t>=T[15]):
            falling=0<=t-dip<=1.2
            color=WHITE if falling and int((t-dip)/.15)%2 else RED if cents<100 else '#7fe3a0'
            number=tag(('▼ ' if falling else '')+str(cents),color,38)
            img.paste(number,((1280-number.width)//2,486-number.height),number)
    click=max((t-s for s in [bet,undo,redo,*votes,cash1,cash2] if 0<t-s<.39),default=0)
    slot=3 if i in [0,3,4,5] else 5
    title=['세 사람의 베팅','세 사람의 결과','내리는 순간','칩 놓기','칩 되찾기','베팅 마감','발사 준비',
           '불꽃 발사','처음 2.5초','1배 미만','지금 내리기','첫 번째 참가자','첫 번째 참가자',
           '배수 급락','두 번째 참가자','마지막 참가자','불꽃 폭발','세 사람의 결과'][min(17,i)]
    action='';scores=[];hint=''
    if i in (1,17):
        action='한 사람당 100칩'
        scores=[(f'{name}   {n}칩',color) for name,n,color in zip(['첫 번째','두 번째','세 번째'],[150,90,0],OWNERS)]
    elif i<=2:
        action='다이아몬드 칩   100칩' if i==0 else '유리 돔과 난간'
        if i==0 and count:scores=[f'건 사람  {count}명',f'합계  {count*100}칩']
    elif i<7:
        action=['우클릭   칩 놓기','Shift + 우클릭   되찾기','첫 칩부터 15초','우클릭   발사 준비'][i-3]
        scores=[f'내가 건 칩   {100 if count else 0}',f'건 사람   {count}명']
        if i in [3,4]:
            hint='우클릭   칩 100개 걸기' if not count else 'Shift + 우클릭   칩 되찾기'
            if undo<=t<undo+1.4:hint='100칩을 되찾았습니다'
            elif t>redo:hint='다시 100칩을 걸었습니다'
            if undo<=t<redo:action='우클릭   칩 놓기'
        if i>=5:
            scores=[f'건 사람   {count}명',('발사!' if fuse else f'준비   {ready}/{count}',GOLD)]
            hint='발사!' if fuse else f'{deadline}초 뒤 발사' if i==5 else '유리 돔 우클릭   발사 준비'
    elif i<17:
        action='우클릭   지금 내리기'
        if i==16:action='0.96배에서 폭발'
        elif cash1<=t<T[13]:action='1.50배에서 내림'
        elif cash2<=t<T[15]:action='0.90배에서 내림'
        elif i==13 and t>=dip:action='1.60배 → 0.80배'
        scores=[('현재   '+mult,RED if i==16 or 0<=t-dip<1.2 else LOSS if cents<100 else '#a1eaff'),f'남은 사람   {left}명']
        hint=f'우클릭   지금 내리기 · {mult} = 칩 {cents}개'
        if cash1<=t<T[13]:hint='1.50배에서 내림 · 150칩 받음'
        elif cash2<=t<T[15]:hint='0.90배에서 내림 · 90칩 받음'
        elif i==16:hint='0.96배에서 터짐 · 받은 칩 0개'
    return dict(meshes=[TABLE,board,m],eye=eye,target=target,fov=fov,title=title,action=action,scores=scores,
                slot=slot,hint=hint,click=click,overlay=overlay)
