"""First-person, three-card Seotda replay. Coordinates follow the mod's table and seat frames."""
from engine import *
from bisect import bisect_right
from functools import lru_cache
import json

TOP, RAIL, SNOW_Z = .86, .955, -1.8
GOLD, DARK_GOLD = '#e8c46a', '#b8913a'
YELLOW, CREAM, GREEN = '#ffda55', '#ffe9a8', '#9fe0b0'
WOOD, DARK_WOOD, EDGE = '#3b2618', '#2a1a10', '#54361f'
MINE, RIVAL, SNOW = 2, 0, 6
ANGLE = [math.radians(a) for a in (115,69,23,-23,-69,-115,180)]
FELT = Image.open(asset('seotda_felt.png')).convert('RGBA')
ATLAS = Image.open(asset('hwatu.png')).convert('RGBA')
CARDS = [ATLAS.crop((k%7*48,k//7*72,k%7*48+48,k//7*72+72)) for k in range(21)]
LANG = json.loads((asset('ko_kr.json')).read_text())
HANDS = ((0,1), (0,2), (1,2))
ACT = ['#6f7680','#3c7fa0','#2f8a55','#7a6a2c','#b06a26','#b4482e','#9a2440']

def seat(s,x=0,r=.94,y=TOP):
    a=ANGLE[s]
    return x*cos(a)+r*sin(a), y, r*cos(a)-x*sin(a)

def blend(a,b,f):
    return tuple(round((1-f)*int(a[i:i+2],16)+f*int(b[i:i+2],16)) for i in (1,3,5))

def layer(m,outer,inner,y0,y1,material,color,step=1/32):
    # PokerTable.eRows, retaining the stepped edges of the cushion.
    n=math.ceil(outer/step)
    for j in range(-n,n):
        z=(j+.5)*step
        end=int(math.sqrt(max(0,outer**2-z*z))/step+.5)
        a=int(math.sqrt(max(0,inner**2-z*z))/step+.5)
        if a>=end: continue
        for x0,x1 in ([(-end,end)] if not a else [(-end,-a),(a,end)]):
            m.box(x0*step,y0,j*step,x1*step,y1,(j+1)*step,color,tex=material)

def snow(m,x,y,z,w,d,h):
    for q,b,t,c in [(1,0,1,'#f4f8fc'),(.56,1,1.6,'#dde7f1')]:
        m.box(x-w*q,y+b*h,z-d*q,x+w*q,y+t*h,z+d*q,c,tex='jjan_fabric')

def holly(m,x,y,z):
    for k in (-1,0,1):
        u,v=x+sin(k*pi/3)*.05,z+cos(k*pi/3)*.015
        m.box(u-.035,y,v-.014,u+.035,y+.008,v+.014,'#2f7a3a')
    for a,b in ((-.012,-.004),(.004,-.008)):
        m.box(x+a,y+.006,z+b,x+a+.016,y+.02,z+b+.016,'#d7263a')

def board(m):
    for x in (-1.39,-.69):
        m.box(x-.022,.04,-1.69,x+.022,1,-1.646,WOOD,tex='jjan_plank')
        m.box(x-.03,0,-1.7,x+.03,.04,-1.636,DARK_WOOD,tex='jjan_wood')
    m.box(-1.42,.95,-1.65,-.66,.982,-1.604,EDGE,tex='jjan_plank')
    m.box(-1.46,.98,-1.64,-.62,1.86,-1.608,GOLD,tex='jjan_metal')
    m.box(-1.444,.996,-1.609,-.636,1.844,-1.6,'#141a22')
    holly(m,-.72,1.86,-1.62)
    snow(m,-1.25,1.86,-1.624,.19,.014,.018)
    prefix='casino.newyearcountdown.seotda.sign.'
    m.text(-1.04,1.793,-1.598,LANG[prefix+'title'],.434,GOLD,plane='front')
    for r in range(1,11):
        y=1.71-.0705*(r-1)
        name=LANG[prefix+'name.'+str(r)]
        desc=LANG[prefix+'cards.'+str(r)]
        w=min(.286,.045*len(name))
        m.text(-1.41+w/2,y,-1.598,name,w,YELLOW if r<=2 else '#9fd0ff' if r>=8 else '#ffffff',plane='front')
        w=min(.425,.036*len(desc))
        m.text(-.67-w/2,y,-1.598,desc,w,'#d9c9a8',plane='front')

def rack(m):
    m.box(-.26,.856,-1.215,.26,.872,-1.065,DARK_WOOD,tex='jjan_plank')
    for x in (-.26,.248): m.box(x,.872,-1.215,x+.012,.9,-1.065,EDGE,tex='jjan_plank')
    for z in (-1.215,-1.077): m.box(-.26,.872,z,.26,.9,z+.012,EDGE,tex='jjan_plank')
    for k,t in enumerate((4,3,2,2,1,0)):
        x=-.242+k*(.496/6)
        b=['#b07a45','#d9dee3','#f4cb3c','#4ed6ce','#4b4347'][t]
        s=['#f6e7c8','#4f5a66','#fff8d2','#ffffff',GOLD][t]
        m.box(x,.872,-1.197,x+.07067,.894,-1.083,b)
        for j in range(4):
            z=-1.185+j*.024
            m.box(x-.0005,.88,z,x+.07117,.8945,z+.006,s)

def ball(m,cy,z,r,step):
    n=round(2*r/step)
    for k in range(n):
        y=cy-r+k*step
        a=max(.6*step,math.sqrt(max(0,r*r-(y+step*.5-cy)**2)))
        col=blend('#dde7f1','#f4f8fc',min(1,.35+k/n))
        for u,v in [(a,.58*a),(.58*a,a),(.86*a,.86*a)]:
            m.box(-u,y,z-v,u,y+step,z+v,col)

def body(m):
    ball(m,.36,SNOW_Z,.36,.05)
    ball(m,.99,SNOW_Z,.285,1/24)
    for y in (1.12,.99,.86):
        z=SNOW_Z+math.sqrt(.285**2-(y-.99)**2)-.01
        m.box(-.024,y-.024,z,.024,y+.024,z+.026,'#1e1e22')
    m.box(-.022,1.21,-1.63,.022,1.252,-1.58,'#8e1520')
    for x in (-.085,.022): m.box(x,1.195,-1.62,x+.063,1.268,-1.588,'#c2202e')
    m.box(.1,1.04,-1.597,.19,1.085,-1.572,GOLD,tex='jjan_metal')

def head():
    m=Mesh()
    ball(m,0,0,.2,1/28)
    for u in (-.068,.068): m.box(u-.022,.045,.17,u+.022,.09,.212,'#1e1e22')
    for x,y in [(-.09,-.045),(-.05,-.075),(0,-.088),(.05,-.075),(.09,-.045)]:
        z=math.sqrt(.04-x*x-y*y)-.012
        m.box(x-.014,y-.014,z,x+.014,y+.014,z+.022,'#1e1e22')
    for r,z0,z1,col in [(.03,.17,.24,'#e8771e'),(.021,.24,.30,'#f08a2e'),(.012,.30,.35,'#f59a3e')]:
        m.box(-r,-r,z0,r,r,z1,col)
    m.box(-.215,.165,-.215,.215,.193,.215,'#1a1a1f')
    m.box(-.135,.193,-.135,.135,.47,.135,'#1a1a1f')
    m.box(-.139,.199,-.139,.139,.243,.139,'#b0222c')
    m.box(.06,.215,.139,.13,.237,.147,'#2f7a3a')
    m.box(.045,.225,.141,.065,.245,.152,'#d7263a')
    return m

def arm():
    m=Mesh()
    for b in [(0,-.018,-.018,.50,.018,.018),(.275,.007,-.011,.287,.068,.011),
              (.49,-.013,-.013,.57,.013,.013),(.48,.009,-.011,.53,.063,.011),
              (.48,-.011,.009,.535,.011,.058)]:
        m.box(*b,'#5b3a22')
    return m

HEAD, ARM = head(), arm()

def dealer(m,t,look,deals):
    m.add(HEAD,(0,1.43+.006*sin(t*20/22),SNOW_Z),yaw=look)
    for side in (1,-1):
        x,y,z=side*.72,-.5,.48
        if side==1:
            beat=max([max(0,1-abs(t-d-.03)/.18) for d in deals]+[0])
            if beat>0:
                b=ease(beat)
                x,y,z=.72-b*.79,-.5+b*.37,.48+b*.5
        limb=Mesh()
        limb.add(ARM,roll=math.atan2(y,math.hypot(x,z)))
        m.add(limb,(side*.24,1.07,-1.78),yaw=math.atan2(-z,x))

@lru_cache(None)
def tile(card,dim):
    m=Mesh()
    m.box(-.059,-.0035,-.091,.059,.0035,.091,'#481014' if dim else '#8e1a22')
    for y,k in ((.0041,card),(-.0041,20)):
        m.quad((-.059,y,-.091),(.059,y,-.091),(.059,y,.091),(-.059,y,.091),CARDS[k],shade=.49 if dim else 1)
    return m

def table():
    m=Mesh()
    for x in (-.78,.78):
        for z in (-.78,.78):
            for r,y0,y1,c,mat in [(.11,0,.06,DARK_WOOD,'jjan_wood'),(.085,.06,.6,WOOD,'jjan_plank'),(.091,.44,.47,GOLD,'jjan_metal')]:
                m.box(x-r,y0,z-r,x+r,y1,z+r,c,tex=mat)
    layer(m,1.39,0,.60,.785,'jjan_plank',DARK_WOOD)
    layer(m,1.44,1.385,.785,.802,'jjan_metal',DARK_GOLD)
    layer(m,1.44,0,.802,.856,'jjan_plank',WOOD,1/16)
    for r0,r1,h,c in ((1.26,1.30,.933,'#73292f'),(1.30,1.424,.955,'#5c1d24'),(1.424,1.46,.937,'#461519')):
        layer(m,r1,r0,.83,h,'jjan_fabric',c)
    layer(m,1.464,1.448,.815,.830,'jjan_metal',GOLD)
    edge=FELT.width/128
    m.top(-edge,TOP+.0005,-edge,edge,edge,FELT)
    board(m)
    body(m)
    rack(m)
    for side in (-1,1):
        holly(m,side*.638,.955,-1.201)
        snow(m,side*.91,.951,-1.011,.07,.06,.026)
    for k in range(5):
        m.add(tile(20,False),(.22,TOP+.0045+.0082*k,-.80),yaw=.12+k*.015)
    return m

TABLE=table()

@lru_cache(None)
def caption(txt,colour,w):
    m=Mesh()
    m.text(0,0,0,txt,w,colour)
    return m

def rail(m,s,title,paid,turn):
    tone=YELLOW if turn else ('#85ddff' if s==MINE else '#f0b2ee') if title else '#d9c9a8'
    m.add(caption(title or '빈자리',tone,.047*(len(title) if title else 3)),seat(s,0,1.408 if paid else 1.38,RAIL+.0015),yaw=ANGLE[s])
    if paid:
        m.add(caption(str(paid),GOLD,.073),seat(s,0,1.338,RAIL+.0015),yaw=ANGLE[s])

@lru_cache(None)
def button(label,c,hot,preferred,other):
    m=Mesh()
    h=.007 if hot else .011
    col=blend(c,'#ffffff',.28) if hot else blend(c,'#404448',.35) if other else c
    if preferred and not other: m.top(-.092,.0014,-.056,.092,.056,'#b9a46a')
    m.box(-.086,.0008,-.05,.086,.003,.05,'#120e1e')
    m.box(-.080,.003,-.044,.080,h,.044,col)
    w=min(.148,.048*len(label)) if label not in ['+','−'] else .051
    ink='#2a1a08' if label=='참가함' else '#ffffff'
    m.text(0,h+.0006,0,label,w,ink)
    return m

def buttons(m,s,btns,hover):
    for j,(txt,c) in enumerate(btns):
        x=.182*(j-.5*(len(btns)-1))
        pref=txt.startswith(('참가 ','콜','체크','이땡'))
        b=button(txt,c,hover==j,pref,s!=MINE)
        m.add(b,seat(s,x,1.13),yaw=ANGLE[s])

@lru_cache(None)
def glow(c):
    m=Mesh()
    for x in (-.071,.059): m.top(x,.00095,-.103,x+.012,.103,c)
    for z in (-.103,.091): m.top(-.059,.00095,z,.059,z+.012,c)
    return m

def hand(m,t,owner,ids,deals,flips,shown,showtime,chosen=-1,winning=False):
    hot=[]
    for k,(idx,deal,turn) in enumerate(zip(ids,deals,flips)):
        if t<deal: continue
        public=k==shown and t>=showtime
        dim=chosen>=0 and k not in HANDS[chosen]
        if owner==MINE and t>turn+.15:
            hot.append((idx,'dim' if dim else 'gold' if public else 'normal'))
        u=ease(clamp((t-deal)/.35))
        flip=pi*(1-ease(clamp((t-turn)/.3)))
        dx=(1-k if owner==SNOW else k-1)*.128
        r=(.75 if owner==SNOW else .95)-(.055*ease(clamp((t-showtime)/.3)) if public else 0)
        yaw=0 if owner==SNOW else ANGLE[owner]
        x,y,z=seat(owner,dx,r)
        if winning and not dim:
            color=blend('#cb9234','#fff38c',.5+.5*sin(5*t))
            m.add(glow(color),(x,y,z),yaw=yaw)
        x=.22*(1-u)+x*u
        z=-.80*(1-u)+z*u
        y+=.0045+.1*sin(pi*u)+.038*(1-u)+sin(flip)*.079
        yaw+=2.6*(1-u)
        if flip!=0:
            flipped=Mesh()
            flipped.add(tile(idx,dim),roll=flip)
            m.add(flipped,(x,y,z),yaw=yaw)
        else:
            m.add(tile(idx,dim),(x,y,z),yaw=yaw)
    return hot

@lru_cache(None)
def chips(kind,n,owner=None):
    m=Mesh()
    if owner: m.disc(0,0,0,.061,.0019,owner,n=16)
    for j in range(n):
        m.chip(0,.002+j*.0176,0,kind,.055)
    return m

def wager(m,s,t,paid,collect):
    if t<paid or t>=collect+.46: return
    p=ease(clamp((t-collect)/.46))
    pos=seat(s,0,.705*(1-p),TOP+.001)
    fly=.20*(1-clamp((t-paid)/.3))**2
    m.add(chips('iron',1,'#85ddff' if s==MINE else '#f0b2ee'),pos)
    m.add(chips('iron',1),(pos[0],pos[1]+.0176+fly,pos[2]))

def pot(m,amount,go=0):
    x,y,z=seat(MINE,0,.705*go,TOP+.001)
    if amount==20:
        m.add(chips('iron',4),(x,y,z))
    elif amount==40:
        for j,(kind,count) in enumerate([('gold',1),('iron',3)]):
            a=.6+j*pi
            m.add(chips(kind,count),(x+.078*sin(a),y,z+.078*cos(a)))

# Camera targets are in the south player's seat frame. Lean left and right
# with the crosshair, keeping the printed buttons legible at close range.
def camera(t,T):
    def rival(r):
        return (r*sin(ANGLE[RIVAL]-ANGLE[MINE]),r*cos(ANGLE[RIVAL]-ANGLE[MINE]))
    def world(x,z):
        return (x*cos(ANGLE[MINE])-z*sin(ANGLE[MINE]),x*sin(ANGLE[MINE])+z*cos(ANGLE[MINE]))
    keys=[]
    def aim(i,u,x,r,fov,eye_r=1.60,h=1.67,look=.87,lean=None):
        ex=max(-.19,min(.26,x*.78)) if lean is None else lean
        keys.append((T[i]+u,(x,r,fov,ex,eye_r,h,look)))
    if t<T[2]:
        aim(0,0,0,.70,47,1.68,1.75)
        aim(0,1.44,-.04,1.015,29)
        aim(0,2.55,-.116,1.038,30.5)
        aim(0,3.2,-.119,1.038,30.5)
        aim(1,.08,-.18,1.13,33)
        aim(1,.53,-.18,1.13,33)
        aim(1,1.02,.018,1.13,32)
        aim(1,2.36,.023,1.124,31)
        aim(1,3.14,.181,1.13,32)
        aim(1,4.5,.178,1.13,30)
        aim(2,0,.154,1.11,34)
    elif t<T[18]:
        aim(2,0,-.105,.48,57,1.98,1.69,lean=-.10)
        aim(2,.9,-.04,.944,42,1.73)
        aim(2,1.23,-.015,.96,40,1.68)
        aim(2,1.81,.130,1.145,33)
        aim(2,2.75,.124,1.145,32)
        aim(2,3.56,.022,1.124,31)
        aim(3,.5,-.038,1.15,30)
        aim(3,2.67,-.046,1.155,31)
        aim(3,4.3,.22,.45,60,1.78,1.83)
        aim(4,.05,.265,.275,61,1.78,1.86)
        aim(4,1.17,-.062,1.000,36)
        aim(4,2.0,-.079,1.035,30)
        aim(4,3.1,-.125,1.034,29)
        aim(4,4.21,-.008,1.034,29)
        aim(5,.55,-.04,1.037,29)
        aim(5,1.39,.039,1.154,30)
        aim(5,2.15,.038,1.154,30)
        aim(5,3.13,-.141,1.154,30)
        aim(6,.42,-.141,1.154,30)
        aim(6,1.14,-.124,.90,25)
        aim(6,1.9,-.104,.91,26)
        aim(6,3.39,*rival(.91),25,1.54,1.85)
        aim(7,.64,*rival(.906),21,1.54,1.85)
        aim(7,1.27,*rival(.719),23,1.57,1.82)
        aim(7,1.96,*rival(.69),26,1.62,1.82)
        aim(8,.12,-.31,1.095,43)
        aim(8,.53,-.321,1.15,40)
        aim(8,1.44,-.318,1.15,38)
        aim(8,2.3,-.136,1.15,40)
        aim(8,3.84,-.133,1.15,42)
        aim(9,.62,-.138,1.15,41)
        aim(9,1.25,-.025,.73,41)
        aim(9,2.34,0,.07,25,1.54,1.82)
        aim(9,3.41,.012,.021,20,1.54,1.84)
        aim(10,.1,.136,.27,54,1.62,1.86)
        aim(10,.97,.075,.895,33)
        aim(10,1.53,.115,.949,24)
        aim(10,3.32,.128,.946,23)
        aim(11,.37,.28,.61,54,1.66,1.84)
        aim(11,1.38,*rival(.99),28,1.62,1.88)
        aim(11,1.87,*rival(.98),29,1.62,1.88)
        aim(11,2.65,-.132,1.15,41)
        aim(11,3.57,-.127,1.15,41)
        aim(12,.23,-.054,1.022,33)
        aim(12,1.11,-.181,1.13,34)
        aim(12,2.54,-.179,1.13,32)
        aim(12,3.52,0,1.13,29)
        aim(12,5.64,-.02,1.125,30)
        aim(13,.06,-.164,1.129,33)
        aim(13,1.37,-.171,1.13,33)
        aim(13,1.78,.02,1.13,31)
        aim(13,2.23,.178,1.13,33)
        aim(13,3.76,.18,1.13,32)
        aim(14,.63,.066,1.035,30)
        aim(14,2.44,.053,1.033,29)
        aim(15,.03,-.096,1.025,29)
        aim(15,.69,-.10,1.030,30)
        aim(15,1.67,.177,1.128,33)
        aim(15,2.34,.182,1.13,33)
        aim(15,3.47,.066,.954,26)
        aim(15,4.28,.057,.95,26)
        aim(16,.01,*rival(.915),23,1.53,1.96)
        aim(16,1.04,*rival(.91),17,1.52,1.97)
        aim(16,2.39,*rival(.895),16,1.52,1.97)
        aim(17,.18,.07,.14,26,1.53,1.84)
        aim(17,.67,.005,.096,23,1.55,1.84)
        aim(17,1.39,.02,.785,36)
        aim(17,2.76,.015,.867,33)
        aim(17,4.03,.061,.92,27)
        aim(17,5.1,.063,.933,26)
        aim(18,0,.067,.886,30)
    else:
        aim(18,0,*world(-.085,-1.7),34,1.75,1.64,1.41,lean=-.105)
        aim(18,1.32,*world(0,-1.8),23,1.70,1.68,1.36,lean=-.087)
        aim(18,2.09,*world(.03,-1.78),22,1.70,1.68,1.35,lean=-.076)
        aim(19,.08,*world(-.02,-.75),20,1.54,1.92)
        aim(19,1.12,*world(-.081,-.749),16,1.54,1.94)
        aim(19,1.59,*world(-.09,-.75),18,1.54,1.94)
        aim(19,2.81,-.063,.994,33)
        aim(19,3.38,-.148,1.145,31)
        aim(19,4.46,-.146,1.145,31)
        aim(19,5.26,.033,1.145,31)
        aim(19,7.86,.038,1.145,31)
    x,r,fov,ex,er,h,y=smooth(t,keys)
    # Set the reticle just inside the edge of the chosen button, clear of the lettering.
    if (t<T[2] or T[12]<=t<T[15]+3.5) and r>1.05:
        x-=.053*ease((r-1.05)/.072)
        r+=.013*ease((r-1.05)/.072)
        fov+=3.5*ease((r-1.05)/.072)
    eye=seat(MINE,ex+.006*sin(1.8*t),er+.007*cos(1.2*t),h+.005*cos(2.4*t))
    return eye,seat(MINE,x,r,y),fov,x,r

def scene(t,T):
    i=max(0,min(19,bisect_right(T,t)-1))
    intro=i<2
    solo=i>=18
    seat_at=T[2]+1.06
    ante_at=T[2]+2.1
    join=T[3]+2.50
    begin=T[4]-.27
    show=T[6]+.25
    raise_at=T[7]+.74
    call=T[9]+.5
    third=T[10]+.37
    other_check=T[11]+1.67
    check=T[11]+3.43
    decide=T[15]+2.
    reveal=T[16]+.30
    pay=T[17]+.60
    eye,target,fov,x,r=camera(t,T)
    m=Mesh()
    live=intro or t>=begin
    ante=5 if i>=2 and t<ante_at else 10
    paid=10 if solo else 20 if intro or t>=call else 10 if live else 0
    other_paid=20 if intro or t>=raise_at else 10 if live else 0
    amount=paid+other_paid
    purse=2010 if solo else 2020 if t>=pay else 2000-paid
    btns=[]
    opp=[]
    hover=-1
    marks=[]
    hot=[]
    title=['세 장 중 두 장','세 장 중 두 장','자리와 판돈','참가','첫 두 장','한 장 공개','첫 번째 베팅',
           '삥','다이와 콜','콜','세 번째 패','두 번째 베팅','두 장 선택','알리와 이땡','족보 비교',
           '두 장 확정','패 비교','정산','눈사람 대전','다이와 콜'][i]
    action='패를 돌리는 중'
    state=''
    hint=''
    deals=[]
    pick=-1
    look=smooth(t,[(T[6],0),(show+.48,.65),(raise_at,.65),(raise_at+.38,.17),
                   (call,.17),(call+.38,0),(third+.63,0),(third+1.23,.65),
                   (other_check,.65),(other_check+.36,.17),(check,.17),(check+.45,0),
                   (T[18],.17)])
    if not live:
        if t<seat_at:
            action='우클릭  앉기'
            if r>.68:
                for k in (-1,0,1): m.add(glow(CREAM),seat(MINE,k*.128,.95),yaw=ANGLE[MINE])
        else:
            btns=[('−','#4a5560' if ante==5 else '#5a6470'),
                  ('참가함','#d2a33a') if t>=join else ('참가 '+str(ante),ACT[2]),('+','#5a6470')]
            action='우클릭  판돈 늘리기' if x>.091 else '우클릭  참가' if t<join else '참가함'
            if t>=join+1.03:
                opp=[('−','#5a6470'),('참가함','#d2a33a') if t>=begin-.60 else ('참가 10',ACT[2]),('+','#5a6470')]
            if t>=join: state='참가 2 / 2' if t>=begin-.6 else '참가 1 / 2' if opp else '참가 1 / 1'
            else: state=f'참가 조건  {ante*10}칩'
    elif solo:
        a=T[18]
        deals=[a+.02,a+.20,a+.40,a+.60]
        hot=hand(m,t,MINE,[10,15],deals[::2],[a+.37,a+.75],-1,1e4)
        hand(m,t,SNOW,[14,7],deals[1::2],[a+.55,1e4],-1,1e4)
        wager(m,MINE,t,a,1e4)
        if t>=a+1.1:
            btns=[('다이',ACT[0]),('콜 10',ACT[2])]
            action='눈사람  8월 공개'
            state='내 차례 · '+str(math.ceil(20-(t-a-1.1)))+'초'
            if i==19 and t<T[19]+2.02:
                marks.append((seat(SNOW,.128,.75,TOP+.16),'8월',CREAM))
    else:
        if intro:
            deals=[.3,.46,.62]
            my_deals=deals
            my_flips=[v+.35 for v in deals]
            other_deals=[-5,-5,-5]
            show0=1.19
        else:
            my_deals=[T[4]+.16,T[4]+.50,third+.19]
            my_flips=[v+.35 for v in my_deals]
            other_deals=[T[4]-.04,T[4]+.33,third]
            show0=show
            deals=my_deals+other_deals
        if intro or t>=check+.35:
            if intro and t<1.35: pass
            elif t<decide:
                btns=[('알리',ACT[1]),('알리',ACT[1]),('이땡',ACT[2])]
                action='족보 버튼에 조준'
                state=f'쓸 두 장 고르기 · {math.ceil(20-(t-(1.35 if intro else check+.35)))}초'
            elif t<reveal: action='이땡  확정'
            elif t<pay: action='패를 펼칩니다'
            else: action='이땡  승리'
        elif t<show:
            if t>=T[4]+1.19:
                btns=[('1월 공개',ACT[1]),('2월 공개',ACT[1])]
                action='공개할 패 고르기'
                state=f'공개할 패 · {math.ceil(12-t+T[4]+1.19)}초'
        elif t<raise_at:
            opp=[('다이',ACT[0]),('체크',ACT[1]),('삥 10',ACT[3]),('하프 10',ACT[5]),('올인 390',ACT[6])]
            action='친구 차례'
        elif t<call:
            btns=[('다이',ACT[0]),('콜 10',ACT[2]),('따당 20',ACT[4]),('하프 30',ACT[5]),('올인 390',ACT[6])]
            action='베팅 고르기'
            state=f'내 차례 · {math.ceil(20-t+raise_at)}초'
        elif t<third:
            action='콜  10칩'
        elif t>=third+1.03:
            b=[('다이',ACT[0]),('체크',ACT[1]),('삥 10',ACT[3]),('하프 20',ACT[5]),('올인 380',ACT[6])]
            if t<other_check:
                opp=b
                action='친구 차례'
            elif t<check:
                btns=b
                action='베팅 고르기'
                state=f'내 차례 · {math.ceil(20-t+other_check)}초'
            else: action='체크'
        if t>=my_flips[2]+.21:
            pick=2
            if btns and btns[-1][0]=='이땡' and abs(r-1.13)<.062 and abs(x)<.273:
                pick=round(x/.182)+1
        hot=hand(m,t,MINE,[0,2,3],my_deals,my_flips,0,show0,pick,t>=pay)
        hand(m,t,RIVAL,[1,6,17],other_deals,[reveal,show0+.10,1e4],1,show0+.1)
        if intro:
            pot(m,40)
        else:
            wager(m,MINE,t,begin,begin+.12)
            wager(m,RIVAL,t,begin,begin+.12)
            wager(m,RIVAL,t,raise_at,call+.48)
            wager(m,MINE,t,call,call+.48)
            if t>=begin+.58:
                pot(m,20 if t<call+.94 else 40,ease((t-pay)/.70))
            if T[6]+2.66<t<raise_at: marks.append((seat(RIVAL,0,.94,TOP+.15),'4월 공개',CREAM))
            if raise_at<=t<T[8]-.55: marks.append((seat(RIVAL,0,.75,TOP+.16),'삥 10',YELLOW))
            if call+.9<=t<T[10]-.06: marks.append(((0,TOP+.24,0),'모인 칩 40',CREAM))
            if other_check<=t<other_check+.62: marks.append((seat(RIVAL,0,.90,TOP+.17),'체크',GREEN))
            if reveal+.29<t<T[17]-.20: marks.append((seat(RIVAL,0,.88,TOP+.14),'독사',GREEN))
            if t>=pay+1.: marks.append((seat(MINE,-.155,.84,TOP+.182),'이땡   +20',YELLOW))
    if btns and abs(r-1.13)<.062 and abs(x)<len(btns)*.091:
        hover=round(x/.182+(len(btns)-1)*.5)
        sel=btns[hover][0]
        if sel in ('이땡','알리'):
            action='우클릭  '+sel+' 확정'
            hint=('2월 · 2월   이땡' if sel=='이땡' else '1월 · 2월   알리')
        elif sel in ('다이','콜 10','체크','1월 공개','2월 공개'):
            action='우클릭  '+sel
            if sel=='다이': hint='판돈을 잃고 포기합니다' if solo else '이번 판을 포기합니다'
            if sel=='콜 10': hint='10칩을 더 내고 겨룹니다' if solo else '앞사람만큼 10칩을 냅니다'
            if sel=='체크': hint='칩을 더 내지 않고 넘깁니다'
    buttons(m,MINE,btns,hover)
    buttons(m,RIVAL,opp,-1)
    dealer(m,t,look,deals)
    for s in range(6):
        if s==MINE and (live or t>=seat_at): rail(m,s,'나',paid,bool(btns))
        elif s==RIVAL and not solo and (live or opp): rail(m,s,'친구',other_paid,bool(opp))
        else: rail(m,s,'',0,False)
    scores=['섯다  ·  판돈 '+str(ante)]
    if state: scores.append((state,YELLOW))
    if live and not solo: scores.append(('모인 칩 '+str(amount),CREAM))
    scores.append('가진 칩 '+format(purse,','))
    if live:
        scores.append(('나  '+str(paid),YELLOW))
        if not solo: scores.append('친구  '+str(other_paid))
        if t>=reveal+.31 and not solo:
            scores[-2:]=[('나  이땡'+(' +20' if t>=pay else ''),YELLOW), ('친구  독사'+(' −20' if t>=pay else ''),'#ffb1ac')]
    click=max([t-d for d in (seat_at,ante_at,join,show,call,check,decide) if 0<t-d<.40]+[0])
    return dict(meshes=[TABLE,m],eye=eye,target=target,fov=fov,title=title,action=action,scores=scores,
                slot=5,hint=hint,click=click,hotcards=hot,marks=marks)
