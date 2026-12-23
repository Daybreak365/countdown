from engine import *
def interior(game):
    rnd=random.Random(273);m=Mesh()
    # Dark oak parquet. One pixel is 1/16 of a block.
    im=Image.new('RGB',(320,320),'#35242a');p=ImageDraw.Draw(im)
    for j in range(80):
        for i in range(-1,20):
            x=i*16+8*(j%2);y=j*4;r=rnd.randint(0,16)
            p.rectangle((x,y,x+15,y+3),(69+r,41+r,32+r));p.line((x,y,x+15,y),(54+r,36+r,28+r))
            p.line((x,y+1,x+15,y+1),(80+r,50+r,34+r));p.point((x+1,y+2),'#35242a')
            p.line((x+3,y+2,x+rnd.randint(4,15),y+2),(62+r,38+r,29+r))
    m.top(-10,-.008,-10,10,10,im)
    # Fine woven rug and a woven gold motif around the edge.
    a=192;rug=Image.new('RGB',(a,a));pd=ImageDraw.Draw(rug)
    for y in range(a):
        for x in range(a):
            v=rnd.randrange(9);f=min(x,y,191-x,191-y);c=(62+v,19+v,31+v)
            if f<1 or f in (5,6,16):c=(167,119,58)
            elif f<16:c=(39+v,19+v,36+v)
            if 7<=f<16 and abs(((max(abs(x-96),abs(y-96)) if False else min(abs(x-96),abs(y-96)))%12)-6)+abs(11-f)<=3:c=(148,96,45)
            pd.point((x,y),c)
    sx=1.67 if game=='pinball' else 2.48
    m.top(-sx,-.003,-2.5,sx,2.45,rug)
    # Contact shade on the rug
    shade=rug.copy();px=shade.load()
    for y in range(a):
        for x in range(a):
            dd=math.hypot((x-96)*sx/96,(y-96)*2.47/96+(.47 if game=='pinball' else 0))
            q=1-.62*clamp((1.78-dd)*1.3);px[x,y]=tuple(int(v*q) for v in px[x,y])
    m.top(-sx,-.001,-2.5,sx,2.45,shade)
    night=Image.new('RGB',(120,95));dr=ImageDraw.Draw(night)
    for y in range(95):dr.line((0,y,120,y),(11+y//4,23+y//3,55+y//2))
    for j in range(21):
        x=rnd.randrange(-5,124);y=rnd.randrange(48,88)
        dr.rectangle((x-8,y,x+8,96),'#142238')
        dr.rectangle((x-9,y-1,x+9,y+1),'#8ba6c0')
        for xx in range(x-6,x+6,4):
            for yy in range(y+4,94,5):
                if rnd.random()>.73:dr.rectangle((xx,yy,xx+1,yy+1),'#ffd080')
    for j in range(4):
        x=[6,19,90,116][j];y=rnd.randrange(32,60)
        for n in range(6):
            w=n*2+1;ey=y+n*6
            dr.rectangle((x-w,ey,x+w,ey+9),'#102533');dr.rectangle((x-w,ey,x+w,ey+1),'#93badb')
    for i in range(96):dr.point((rnd.randrange(120),rnd.randrange(95)),rnd.choice(['#7293b6','#e1efff','#a9bcd6']))
    for k in range(4):
        wall=Mesh()
        def box(x,y,z,X,Y,Z,c,tex=None):wall.box(x,y,z,X,Y,Z,c,tex=tex)
        box(-8.,0,-6.64,8,6.9,-6.51,'#351c1d','jjan_plank')
        box(-8,.18,-6.5,8,.9,-6.39,'#593122','jjan_wood')
        for yy in (.17,.93,4.49,5.7):
            box(-8,yy,-6.51,8,yy+.085,-6.33,'#a2713d','jjan_metal')
        for x in (-6,-3,0,3,6):
            wall.front(x-1.21,1.15,-6.33,x+1.21,4.28,night)
            for y in (1.07,2.17,3.23,4.28):
                box(x-1.31,y,-6.33,x+1.31,y+.08,-6.22,'#41211c')
            for dx in (-1.27,-.42,.42,1.27):
                box(x+dx-.038,1.11,-6.33,x+dx+.038,4.33,-6.22,'#41211c')
            for dx in (-1.2,1.2):box(x+dx-.14,1.04,-6.26,x+dx+.14,4.39,-6.08,'#732134','jjan_fabric')
            box(x+1.35,0,-6.32,x+1.65,6,-6.,'#45271b','jjan_wood')
            for y in (.26,1.05,3.03,4.35):box(x+1.32,y,-6.35,x+1.68,y+.10,-5.95,'#c79549')
            box(x+1.37,2.24,-6.05,x+1.63,2.71,-5.76,'#e49343')
            box(x+1.395,2.28,-6,x+1.605,2.67,-5.75,'#ffda83')
            for y in (2.2,2.71):box(x+1.32,y,-6.02,x+1.68,y+.065,-5.71,'#4c2a19')
            for i in range(17):
                xx=x+(i-8)*.165;yy=3.67+.009*(i-8)**2
                box(xx-.10,yy,-6.13,xx+.1,yy+.15,-6.02,'#153d30')
                if not i%2:
                    c=['#eebc5e','#bb4242','#ffd173','#ddb85d'][i//2%4]
                    box(xx-.039,yy-.08,-6.04,xx+.039,yy+.016,-5.95,c)
        m.add(wall,yaw=k*pi/2)
    m.top(-9,6.15,-9,9,9,im)
    for j in range(-3,4):
        m.box(j*2-.13,5.8,-7,j*2+.13,6.12,7,'#2b1a1c','jjan_wood')
    return m
