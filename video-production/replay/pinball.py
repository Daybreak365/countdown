"""Pinball scene. All units are the mod's blocks, with (x, height, −v) in the
tilted field. PinballSim.run(3064L,13/24f,1) supplies every collision and pose."""
from engine import *
from seq import pinT
import math,json,bisect
from functools import lru_cache
from PIL import Image,ImageDraw,ImageFont
from math import pi, cos,sin, sqrt
import numpy as np
DIR=HERE/'pinball'
parts=json.loads((DIR/'parts.json').read_text())
trace=json.loads((RES/'pinrun.json').read_text())
pts=trace['points']
hits=trace['hits']
CX=-.04; H=.045; BALL=.021; S=pi/20
F=(0,.90,.31)
GOLD='#e8c46a'; ORANGE='#ff9a3c'; STEEL='#c9d2da'; RUBBER='#f1efe8'; RED='#d7263a'; DARK='#10182a'; OFF='#1b2a4c'
BUMPER=['#d7263a','#2f9bd8','#e8a93a']
WHITE='#ffffff'; YELLOW='#ffe27a'; BLUE='#9ee2ff'; LIGHT='#ffeca8'; MINT='#8df7c3'
def xyz(x,v,h=.015):
    return (x,.9+v*sin(S)+h*cos(S),.31-v*cos(S)+h*sin(S))
def rgb(c):
    return tuple(int(c[j:j+2],16) for j in (1,3,5))
def blend(c1,c2,u):
    return tuple(round(a+(b-a)*clamp(u)) for a,b in zip(rgb(c1),rgb(c2)))
@lru_cache(None)
def tex(name,color,nx=1,ny=1):
    raw=np.asarray(Image.open(asset(name+'.png')).convert('RGB'),dtype=np.float32)
    tinted=np.clip(raw*(np.array(rgb(color))/245),0,255).astype(np.uint8)
    return Image.fromarray(np.tile(tinted,(ny,nx,1)))
def timber(m,x,y,z,X,Y,Z,name,c):
    # Transforms for the model's six textured box faces.
    Nx=max(1,round(2*(X-x)));Ny=max(1,round(2*(Y-y)));Nz=max(1,round(2*(Z-z)))
    m.quad((x,Y,z),(X,Y,z),(X,Y,Z),(x,Y,Z),tex(name,c,Nx,Nz))
    m.quad((X,y,z),(x,y,z),(x,y,Z),(X,y,Z),tex(name,c,Nx,Nz),.6)
    m.quad((x,Y,Z),(X,Y,Z),(X,y,Z),(x,y,Z),tex(name,c,Nx,Ny),.95)
    m.quad((X,Y,z),(x,Y,z),(x,y,z),(X,y,z),tex(name,c,Nx,Ny),.72)
    m.quad((X,Y,Z),(X,Y,z),(X,y,z),(X,y,Z),tex(name,c,Nz,Ny),.78)
    m.quad((x,Y,z),(x,Y,Z),(x,y,Z),(x,y,z),tex(name,c,Nz,Ny),.84)
def puck(m,x,v,r,y,h,step,c):
    # The mod deliberately uses stepped discs (PokerTable.eRows) throughout.
    for j in range(math.floor(-r/step), math.ceil(r/step)):
        d=round(sqrt(max(0,r*r-((j+.5)*step)**2))/step)*step
        if d>0:m.box(x-d,y,-v+j*step,x+d,h,-v+(j+1)*step,c)
def board():
    allm=Mesh();b=Mesh()
    for p in parts['cabinet']:timber(allm,*p)
    allm.text(0,2.277,-1.156,'핀볼',.285,GOLD,'front')
    for p in parts['rails']:timber(b,*p)
    b.top(-.4,0,-1.50,.4,.02,Image.open(asset('pinball_field.png')).convert('RGB'))
    for k in range(19):
        v=1.12+k*.02
        q=sqrt(max(0,.39**2-(v+.01-1.1)**2))+.004
        if .398-q>.01:
            for s in [-1,1]:
                a,d=sorted((s*q,s*.398))
                b.box(a,0,-v-.02,d,H-.004,-v,'#461519')
    for x0,v0,x1,v1,kind,j in parts['walls']:
        if kind==3:continue
        color=RUBBER if kind==2 else GOLD if kind>=0 else ['#54361f',GOLD,'#73292f','#c9a04a',RUBBER][int(j)]
        u=(x1-x0);v=(v1-v0);k=.0036/math.hypot(u,v)
        b.line(x0-u*k,-v0+v*k,x1+u*k,-v1-v*k,.012,0,H-.008 if j==2 and kind<0 else H,color)
    for s in [-1,1]:
        for j in range(11):
            v=.352+j*.01;b0=.135+.07*(v+.005-.345)/.13+.008
            b1=.135+.07*(v+.005-.345)/.03-.006 if v<.375 else .199
            if b1-b0>=.004:
                l,r=sorted((s*b0,s*b1))
                b.box(CX+l,0,-v-.01,CX+r,H-.010,-v,RED)
    for x,v,r,kind,i in parts['posts']:
        if kind<0:
            puck(b,x,v,r,0,H,r/3,GOLD)
            continue
        puck(b,x,v,r,0,.012,r/6,'#b8913a')
        puck(b,x,v,.72*r,.012,.040,r/6,RUBBER)
        puck(b,x,v,.94*r,.040,.056,r/6,BUMPER[int(i)])
        puck(b,x,v,.55*r,.056,.064,r/6,'#f4f8fc')
    puck(b,CX,.985,.03,0,.003,.005,GOLD)
    puck(b,CX,.985,.023,.003,.0035,.004,'#05070c')
    b.box(-.384,.0006,-.085,.304,.0012,.02,DARK)
    allm.add(b,offset=F,pitch=S)
    return allm
def flipper(d):
    p=Mesh()
    for k in range(4):
        w=.017-k*.0025
        x,X=sorted((d*(-.014 if k==0 else .126*k/4),d*.126*(k+1)/4))
        p.box(x,.006,-w,X,.038,w,RED)
        p.box(x,.038,-w+.005,X,.041,w-.005,RUBBER)
    return p
STATIC=board()
FLIPPERS=[flipper(1),flipper(-1)]
@lru_cache(256)
def words(s,color,size):
    face=font(size)
    x,y,u,v=face.getbbox(s)
    im=Image.new('RGBA',(u-x+12,v-y+12))
    ImageDraw.Draw(im).text((6-x,6-y),s,font=face,fill=color,stroke_width=3,stroke_fill='#11162b')
    return im
@lru_cache(None)
def lane_plate(lanes,targets,aim):
    m=Mesh()
    for j,letter in enumerate('2027'):
        x=CX+(j-1.5)*.115
        lit=(lanes>>j)&1 or aim and j==1
        m.box(x-.036,.0008,-1.150,x+.036,.0022,-1.092,(ORANGE if aim and j==1 else GOLD) if lit else OFF)
        m.text(x,.0032,-1.121,letter,.037,'#2a1a10' if lit else '#849aca')
    for x,v,_,V,kind,j in parts['walls']:
        if kind!=3:continue
        on=(targets>>int(j))&1
        m.box(x-.006,0,-V,x+.006,H-.004,-v,'#ffd54f' if on else '#3e8e7e')
        c=x+(.030 if x<0 else -.030)
        m.box(c-.007,.0008,-V+.018,c+.007,.002,-v-.018,'#ffd54f' if on else '#2b4468')
    return m
@lru_cache(None)
def gauge(index):
    m=Mesh()
    for k in range(16):
        v=.24+k*.05
        m.box(.326,.001,-v-.034,.374,.003,-v,blend('#4fc96b','#ff5a3c',k/15) if k<index else OFF)
    return m
def ball(m,x,v):
    r=BALL;a=r*.62;b=r*.86;y=r+.001;z=-v
    m.box(x-r,y-a,z-a,x+r,y+a,z+a,STEEL)
    m.box(x-a,y-a,z-r,x+a,y+a,z+r,STEEL)
    m.box(x-a,y-r,z-a,x+a,y+r,z+a,'#f6faff')
    m.box(x-b,y-a*.7,z-b,x+b,y+a*.7,z+b,'#b4bec8')
    m.box(x-a*.75,y+r,z-a*.75,x-a*.1,y+r+.0015,z-a*.1,WHITE)
def moving(t,at,charging,flying,pull):
    m=Mesh()
    lanes=targets=0
    age=999; cents=0; first=False; fx=[99]*3;flip=[99]*2;sling=[99]*2;queued=[];litspots=[]
    for idx,(sample,kind,j,num) in enumerate(hits):
        if sample>at:break
        dt=(at-sample)/4
        if kind in (0,7):
            lanes|=1<<j;first=True
        elif kind==8:lanes=0
        elif kind==3:targets|=1<<j
        elif kind==9:targets=0
        elif kind==1:fx[j]=dt
        elif kind==2:sling[j]=dt
        elif kind in (4,5):flip[j]=dt
        if num>cents:
            age=dt
            if age<13:
                x,v=pts[sample]
                queued.append((max(-.3,min(x,.22)),v+.06+age*.004,age,num-cents))
        cents=num
    on=(charging or flying) and not first and int(t*3.5)%2==0
    m.add(lane_plate(lanes,targets,on))
    for j,elapsed in enumerate(fx):
        if elapsed<5:
            x,v,r,_,_=parts['posts'][j]
            puck(m,x,v,r*1.02,.036,.060,r/6,blend(WHITE,BUMPER[j],elapsed/5))
            litspots.append((x,v,elapsed,j))
    for s in [0,1]:
        d=1 if s==0 else -1
        if sling[s]<3:
            x=CX-d*.168
            m.box(x-.012,H-.008,-.43,x+.012,H+.003,-.40,'#fff0b8')
        e=flip[s]
        up=e/.8 if e<.8 else 1 if e<3 else 1-(e-3)/2 if e<5 else 0
        m.add(FLIPPERS[s],offset=(CX-d*.148,0,-.215),yaw=d*(-.5+1.02*up))
    head=.16-BALL-pull*.075
    m.box(.328,.004,-head,.372,.040,-head+.014,STEEL)
    m.box(.343,.014,-head+.014,.357,.028,.028,'#8a949e')
    if charging:m.add(gauge(min(16,math.ceil(16*pull+.5))))
    x=.35; v=.16-pull*.075
    if flying:
        j=int(at); frac=at-j
        x=(1-frac)*pts[j][0]+frac*pts[j+1][0]
        v=(1-frac)*pts[j][1]+frac*pts[j+1][1]
    ball(m,x,v)
    # Existing in-world +0.0x billboards rise from hit positions. Slightly
    # stagger nearby labels so the ball remains visible at slow motion.
    placed=[]
    for cx,vv,dt,value in reversed(queued):
        if any(abs(px-cx)<.105 and abs(pv-vv)<.05 for px,pv in placed):continue
        lit=LIGHT if value>=8 else WHITE
        txt=words(f'+{value/100:.2f}',lit,54)
        w=.14;h=w*txt.height/txt.width
        m.top(cx-w/2,.075+dt*.0004,-vv-h/2,cx+w/2,-vv+h/2,txt)
        placed.append((cx,vv))
    return m,cents,age,(x,v),litspots
def cabinet(m,t,bet,pull,charging,flying,settled,cents,age,hover,click):
    def upright(x,y,s,width,c,z=-1.156):
        m.text(x,y,z,s,width,c,'front')
    if flying or settled:
        d=min(1,age/6)
        c=blend(WHITE,'#ffd54f' if cents>=100 else '#7fd4f0',d)
        upright(0,1.872,f'{cents/100:.2f}배',.637*(1+.08*max(0,1-age/5)),c)
        upright(0,1.587,f'칩 {cents}개',.405,'#ffe9a8')
    else:
        upright(0,1.806,'나' if charging else f'판돈 {bet}',.147 if charging else .484,WHITE if charging else GOLD)
    for b,s,x in [(0,'−',-.33),(1,'+',.09)]:
        focused=b==1 and hover
        bg='#4a5560' if charging or flying else '#ffde93' if focused else GOLD
        z=.424-(.008 if focused and 0<click<.12 else 0)
        m.box(x-.055,.62,.410,x+.055,.74,z,bg)
        upright(x,.68,s,.078,'#2a1a10',z+.001)
    upright(-.12,.680,str(bet),.143 if bet<100 else .202,'#ffe9a8',.4140)
    e=.455+pull*.075
    m.box(.340,.670,.420,.360,.690,e,'#8a949e')
    m.box(.318,.648,e,.382,.712,e+.03,RED)
    m.box(.330,.660,e+.03,.370,.700,e+.036,'#ef5a66')
# A human-height eye approaches the arcade. Board shots are parameterized
# in field coordinates. The final pan stops at the physical score display.
def orbit(goal,height,dip,dist,yaw=0):
    p=math.radians(dip);s=math.radians(yaw)
    x,y,z=goal
    return (x+dist*cos(p)*sin(s),y+dist*sin(p),z+dist*cos(p)*cos(s),x,y,z,math.degrees(2*math.atan(height/(2*dist))))
def boardcam(x,v,h,dip=48,r=1.42,yaw=0):
    return orbit(xyz(x,v,.027),h,dip,r,yaw)
def camera(t,T):
    A=T[7]+.43;B=T[15]+1.82
    # Close-up of the chosen bet before pressing on the playfield.
    keys=[
      (0,orbit((0,1.29,-.56),2.84,9,2.95,-22)),
      (T[0]+2.72,orbit((0,1.35,-.59),2.32,12,2.08,-7)),
      (T[1]+.42,boardcam(0,.84,1.32,34,1.69,1)),
      (T[2]-.84,boardcam(-.04,1.09,.74,35,1.66,4)),
      (T[2]+.56,orbit((-.114,.688,.424),.704,34,1.12,-4)),
      (T[2]+1.44,orbit((.09,.680,.424),.554,22,1.04,0)),
      (T[2]+3.23,orbit((.09,.680,.424),.548,21,1.05,0)),
      (T[3]-1.8,orbit((-.107,.687,.418),.637,28,1.12,4)),
      (T[3]-.16,boardcam(.008,.495,1.30,42,1.24,2)),
      (T[3]+2.09,boardcam(.008,.495,1.25,43,1.24,2)),
      (T[3]+3.53,orbit((.302,.705,.441),.758,28,1.12,19)),
      (T[4]-.41,orbit((.326,.724,.435),.738,26,1.09,17)),
      (T[4]+.82,boardcam(-.045,.558,1.145,56,1.24,4)),
      (T[5]-.23,boardcam(-.048,.572,1.122,59,1.20,2)),
      (T[5]+1.05,boardcam(.082,.86,1.256,55,1.32,-1)),
      (T[6]-.14,boardcam(.022,.932,1.375,51,1.48,-1)),
      (T[6]+1.05,boardcam(CX-.053,1.052,.612,46,1.54,2)),
      (T[6]+3.76,boardcam(CX-.053,1.048,.555,47,1.56,2)),
      (A-.22,boardcam(.04,.551,1.68,55,1.32,0)),
      (A+.78,boardcam(.041,.827,1.44,57,1.29,1)),
      (T[8]-.05,boardcam(-.036,1.055,.73,52,1.53,1)),
      (T[8]+1.69,boardcam(-.039,1.015,.663,52,1.54,2)),
      (T[8]+3.86,boardcam(-.06,.841,.694,53,1.41,3)),
      (T[9]+.22,boardcam(.005,.721,.81,56,1.28,2)),
      (T[9]+1.45,boardcam(.013,.486,.895,55,1.24,0)),
      (T[10]-.85,boardcam(-.078,.245,.579,58,1.09,-2)),
      (T[10]+1.69,boardcam(-.092,.25,.582,58,1.09,-2)),
      (T[10]+2.84,boardcam(-.095,.415,.976,52,1.25,1)),
      (T[11]-.44,boardcam(-.017,1.041,1.011,52,1.59,1)),
      (T[11]+2.85,boardcam(-.008,.955,1.083,51,1.55,-2)),
      (T[12]-.20,boardcam(-.004,.59,1.696,58,1.51,-2)),
      (T[12]+.44,boardcam(-.008,.607,1.62,59,1.47,0)),
      (T[13]-.86,boardcam(.008,1.027,1.076,54,1.58,3)),
      (T[13]+2.13,boardcam(-.023,1.072,.832,51,1.56,3)),
      (T[13]+3.80,boardcam(-.023,.478,1.55,57,1.49,0)),
      (T[13]+5.76,boardcam(-.014,.705,1.585,56,1.56,-2)),
      (T[14]-.47,boardcam(-.04,.597,1.533,54,1.52,-2)),
      (T[14]+1.49,boardcam(CX,.94,.994,54,1.55,0)),
      (T[15]-.74,boardcam(CX,.94,.796,51,1.50,1)),
      (T[15]+.41,boardcam(-.02,.369,1.01,53,1.24,2)),
      (B-.31,boardcam(-.037,.182,.565,58,1.10,2)),
      (B+.36,boardcam(-.037,.165,.583,58,1.10,2)),
      (T[16]+.17,orbit((0,1.82,-1.158),1.733,2,1.92,1)),
      (T[17]-.40,orbit((0,1.717,-1.158),1.205,0,1.88,0)),
      (T[17]+2,orbit((0,1.717,-1.158),1.225,0,1.88,0)),
      (T[-1]-1.64,orbit((0,1.45,-.78),2.11,9,2.15,12)),
      (T[-1],orbit((0,1.41,-.71),2.17,10,2.22,14))]
    k=smooth(t,keys)
    return k[:3],k[3:6],k[-1]

def glass_and_trail(clock,at,charging,flying,bpos,spots,t,T):
    '''The two streaks of cabinet glass, collision flashes and moving trace
       are alpha faces. Project the actual field vertices under the same lens.'''
    def overlay(img,project):
        def xy(x,v,h):
            px,py,depth=project(xyz(x,v,h))
            if depth<.08:return None
            return round(px),round(py)
        if T[2]-.24<t<T[3]-1.6 or t>T[16]:return
        draw=ImageDraw.Draw(img,'RGBA')
        def poly(seq,color):
            if None not in seq:draw.polygon(seq,color)
        for x,w in [(-.36,.060),(-.24,.020)]:
            poly([xy(x,-.03,.106),xy(x+w,-.03,.106),xy(x+w+.34,1.49,.106),xy(x+.34,1.49,.106)],(227,245,255,13))
        # Native short motion trail; keep all glyphs clear by drawing only on
        # nearby frames in the playfield itself.
        def patch(x,v,r,h,c):
            poly([xy(x+r*cos(a*pi/6),v+r*sin(a*pi/6),h) for a in range(12)],c)
        for x,v,age,j in spots:
            rr=.052*(1.2+age*.18)
            patch(x,v,rr,.009,rgb(BUMPER[j])+(round(71*(1-age/5)),))
        if flying:
            for j in range(9,0,-1):
                i=int(at)-j
                if i<0:continue
                x,v=pts[i]
                if v<.090:continue
                patch(x,v,.021*(1-j*.08),.009,(191,230,255,round(90*(1-j/10))))
        # A slim highlight in the real board coordinates when explaining
        # optional bonuses. It does not change the actual lane or target state.
        def bracket(x,v,w,l,h,c):
            seq=[xy(x+s*w/2,v+r*l/2,h) for s,r in [(-1,-1),(1,-1),(1,1),(-1,1),(-1,-1)]]
            if None not in seq:
                draw.line(seq,fill=(8,18,32,200),width=5)
                draw.line(seq,fill=c,width=3)
        gold=(255,227,124,round(210+41*sin(t*6)))
        if T[4]+.79<t<T[5]-.09:bracket(.35,.625,.064,.829,.015,gold)
        if T[6]+.79<t<T[6]+3.78:bracket(-.0975,1.121,.086,.076,.013,gold)
        if T[13]+.38<t<T[13]+2.8:
            bracket(-.04,1.121,.468,.092,.008,gold)
        if T[13]+3.74<t<T[14]-.18:
            for x in [-.371,.292]:
                for v in [.628,.713,.798]:bracket(x,v,.052,.066,.053,gold)
        if T[14]+.53<t<T[15]-.28:
            seq=[xy(CX+.042*cos(a*pi/14),.985+.042*sin(a*pi/14),.010) for a in range(29)]
            if None not in seq:draw.line(seq,fill=gold,width=3)
    return overlay

def scene(t,T):
    i=bisect.bisect_right(T,t)-1
    i=min(17,i);u=t-T[i];f=u/(T[i+1]-T[i])
    click=0
    inc1=T[2]+1.70;inc2=T[2]+2.40;press=T[3]+.50;launch=T[7]+.43;end=T[15]+1.82
    for c in [inc1,inc2,press,launch]:
        if 0<=t-c<.4:click=t-c+.001
    bet=25 if t<inc1 else 50 if t<inc2 else 100
    hover=inc1-.44<t<inc2+.98
    charging=press<=t<launch
    flying=launch<=t<end
    settled=t>=end
    # 157 ticks, below the server's automatic 200-tick release. On the last
    # rising cycle the hand lets go exactly at 13/24 travel.
    clock=linear(t,[(press,0),(T[4]-.43,2.4),(T[4]+1.74,3.60),(T[5]+1.27,4.8),(T[6]-.71,6.0),(T[6]+2.73,7.2),(launch,7.85)])
    pull=1-abs((clock/1.2)%2-1) if charging else 0.
    at=pinT(T,t)*80
    if settled:at=hits[-1][0]+(t-end)*24
    dynamic=Mesh()
    field,cents,age,pos,glows=moving(t,at,charging,flying,pull)
    dynamic.add(field,offset=F,pitch=S)
    cabinet(dynamic,t,bet,pull,charging,flying,settled,cents,age,hover,click)
    eye,target,fov=camera(t,T)
    state=['한 판에 공 하나','불 켜진 길 찾기','판돈 고르기','손잡이 당기기','세기 눈금','발사 방향','두 번째 길','발사','불 켜진 길','다른 길','자동 플리퍼','범퍼 배수','플리퍼의 실패','완성 보너스','잭팟 구멍','공이 빠지면','최종 배수','정산'][i]
    held=2000 if t<press else 1900 if t<end else 2050
    scores=[('가진 칩 '+f'{held:,}',LIGHT)]
    hint=''
    if t<press:
        action='우클릭   판돈 늘리기' if hover else '우클릭   꾹 눌러 당기기'
        if i==2:
            action='우클릭   판돈 조절'
            if inc2+.18<=t<T[3]-.70:hint='판돈 100칩'
        scores.append('판돈 '+str(bet))
    elif charging:
        action='놓으면 발사'
        scores.append('판돈 100')
        scores.append(('느린 화면',BLUE))
        if i==3 and u<2.7:hint='우클릭을 누른 채 유지'
        if i==4:hint='끝까지 당기는 시간  1.2초'
        if i==5:hint='약하게  →  오른쪽' if f<.5 else '강하게  →  왼쪽'
        if i==6 and u<4:hint='두 번째 길   0'
    elif flying:
        action='공이 움직이는 중'
        scores.append((f'{cents/100:.2f}배  ·  {cents}칩',YELLOW if cents>=100 else BLUE))
        if i==8 and u<3.5:hint='첫 길 보너스   +0.16배'
        if i==9 and u<1.5:hint='일반 통과   +0.08배'
        if i==10:action='플리퍼   자동 작동'
        if i==11 or i==12:
            saves=sum(1 for j,k,_,_ in hits if k==4 and at>=j)
            scores.append(('범퍼  +0.%02d배'%(saves+1),LIGHT))
            if i==11 and u<1.3:hint='한 번 살릴 때마다  +0.01배씩 증가'
        if i==13 and (u<3.2 or 5.35<u<7.4):
            hint='네 길을 모두 지나면  +2배' if u<3.45 else '과녁 6개를 모두 맞히면  +3배'
        if i==14 and 1<u<3.4:hint='잭팟   +20배'
    else:
        action='핀볼   1.50배'
        scores.extend(['판돈 100   수령 150',('손익  +50칩',MINT)])
        if i==17:hint='100 × 1.50 = 150칩' if f<.55 else '150 − 100 = +50칩'
    return dict(meshes=[STATIC,dynamic],eye=eye,target=target,fov=fov,title=state,action=action,scores=scores,slot=5,hint=hint,click=click,overlay=glass_and_trail(clock,at,charging,flying,pos,glows,t,T))
