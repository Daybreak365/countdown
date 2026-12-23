from engine import *
import importlib,time,subprocess
from lounge import interior
from seq import subs,labels
from PIL import ImageEnhance
H=720; W=1280;FPS=24
white='#fffdff';amber='#ffdc69';cream='#ffeda9';purple='#e2d2ff'
meta=json.loads((ROOT/'out/meta.json').read_text())
@lru_cache(16)
def parts(k):
    return importlib.import_module(k),interior(k)
@lru_cache(2048)
def banner(s,col,fs,padx,pady,alpha):
    segments=[(s,col)]
    for pre in ['우클릭','Shift + 우클릭','Shift+우클릭','우클릭 유지','우클릭 놓기']:
        if s.startswith(pre):segments=[(pre,amber),(s[len(pre):],white)];break
    f=font(fs)
    sizes=[f.getlength(a) for a,_ in segments]
    size=(round(sum(sizes))+2*padx,fs+2*pady)
    im=Image.new('RGBA',size,(5,2,10,alpha));d=ImageDraw.Draw(im)
    x=padx
    for (seg,c),w in zip(segments,sizes):
        y=pady+fs*.862
        d.text((round(x)+2,round(y)+2),seg,anchor='ls',font=f,fill=(14,10,17,235))
        d.text((round(x),round(y)),seg,anchor='ls',font=f,fill=rgb(c))
        x+=w
    return im
def label(im,x,y,text,col=white,size=26,padx=10,pady=6,alpha=177,align='c',cap=1180):
    if not text:return
    if isinstance(text,(tuple,list)):text,col=text
    v=banner(str(text),col,size,padx,pady,alpha)
    if v.width>cap:v=banner(str(text),col,max(14,int((cap-2*padx)*size/(v.width-2*padx))),padx,pady,alpha)
    x=round(x-{'l':0,'r':v.width,'c':v.width/2}[align])
    im.paste(v,(x,round(y)),v)
@lru_cache(16)
def hotbar(slot):
    base=Image.new('RGBA',(388,54));d=ImageDraw.Draw(base)
    d.rectangle((3,4,385,49),fill=(5,4,12,220))
    for i in range(9):
        x=i*42+5
        d.rectangle((x,6,x+41,47),fill=(141,138,146,220))
        d.rectangle((x+3,9,x+38,44),fill=(16,12,24,248))
        if i<5:
            chip=token(['wood','iron','gold','diamond','netherite'][i]).resize((32,32),0)
            base.paste(chip,(x+5,11),chip)
    x=slot*42+2;d.rectangle((x,3,x+47,51),outline='#242124',width=5);d.rectangle((x,3,x+47,51),outline='#ffffff',width=2);d.rectangle((x+2,5,x+45,49),outline='#d4d4d8',width=2)
    return base
@lru_cache(80)
def hotcard(j,mode):
    a=Image.open(asset('hwatu.png'));x=j%7*48;y=j//7*72
    face=a.crop((x,y,x+48,y+72)).resize((44,66),Image.Resampling.LANCZOS).convert('RGB')
    if mode=='dim':face=ImageEnhance.Brightness(face).enhance(.37)
    r=Image.new('RGB',(50,72),'#ffd95a' if mode=='gold' else '#18101a');r.paste(face,(3,3))
    return r
@lru_cache(None)
def caption(k,i):
    s=subs[k].splitlines()[i]
    if k=='pinball' and i==7:s='자, 지금 손을 뗍니다!'
    if k=='seotda' and i==11:s='두 번째 베팅에선 둘 다 체크. 양쪽 모두 칩을 추가하지 않습니다.'
    if len(s)<=24:return (s,)
    choices=[(abs(j-len(s)*.5)-(4 if s[j-1] in ',.?!' else 0),j) for j in range(1,len(s)) if s[j]==' ']
    j=min(choices)[1]
    return (s[:j],s[j+1:])
def hud(img,scene,k,t,i,proj,poster=False):
    dr=ImageDraw.Draw(img)
    title=scene.get('title','')
    label(img,14,9,labels[k]+('   ·   '+title if title else ''),cream,27,16,10,193,'l',605)
    label(img,1267,9,scene.get('action',''),white,27,16,10,193,'r',601)
    for idx,v in enumerate(scene.get('scores',[])):
        label(img,1271,60+34*idx,v,[purple,amber,cream,white,white,white][min(idx,5)],23,9,5,155,'r',407)
    for pos,txt,col in scene.get('marks',[]):
        x,y,z=proj(pos)
        if z>0 and 0<x<1280 and 0<y<720:
            w=banner(str(txt),col,26,9,6,177).width
            label(img,min(1272-w/2,max(8+w/2,x)),min(488,max(64,y-18)),txt,col,26,9,6)
    x,y=640,360
    for w,c in [(6,'#15121a'),(3,'#ffffff')]:
        dr.line((x-13,y,x+13,y),c,w);dr.line((x,y-13,x,y+13),c,w)
    click=scene.get('click') or 0
    if 0<click<.4:
        r=20+click*67
        dr.ellipse((x-r,y-r,x+r,y+r),outline='#382818',width=5)
        dr.ellipse((x-r+1,y-r+1,x+r-1,y+r-1),outline=amber,width=3)
    if scene.get('hint') and not poster:label(img,640,scene.get('hint_y',490),scene['hint'],amber,29,13,8,187,cap=1010)
    bar=hotbar(int(scene.get('slot',5)));img.paste(bar,(446,666),bar)
    cards=scene.get('hotcards',[])
    for j,(cid,mode) in enumerate(cards):
        img.paste(hotcard(cid,mode),(1267-(len(cards)-j)*52,644))
    if not poster and t>.15:
        lines=caption(k,i)
        if scene.get('sub'):lines=scene['sub'].split('\n')
        for j,v in enumerate(reversed(lines)):
            label(img,640,607-49*j,v,white,35,20,8,186,cap=913 if cards else 1190)
    return img
def make(k,t,poster=False,aa=1):
    T=meta[k]['starts'];t=max(0.,min(t,T[-1]-.0001));i=bisect_right(T,t)-1
    obj,room=parts(k);scene=obj.scene(t,T)
    img,proj=render3d(scene,round(W*aa),round(H*aa),room=room)
    if img.width!=W:img=img.resize((W,H),Image.Resampling.LANCZOS)
    if scene.get('overlay'):scene['overlay'](img,proj)
    return hud(img,scene,k,t,i,proj,poster)
def sheet(k,frac=.5):
    T=meta[k]['starts'];big=Image.new('RGB',(4*454,math.ceil((len(T)-1)/4)*256))
    for i,st in enumerate(T[:-1]):
        t=st+(T[i+1]-st)*frac
        im=make(k,t)
        big.paste(im.resize((454,256)),(i%4*454,i//4*256))
    big.save(HERE/(k+'-sheet.jpg'),quality=91)
if __name__=='__main__':
    cmd,k=sys.argv[1:3];a=time.time()
    if cmd=='sheet':sheet(k,float(sys.argv[3]) if len(sys.argv)>3 else .5)
    elif cmd=='sample':
        for t in sys.argv[3:]:make(k,float(t)).save(HERE/(k+'-'+t+'.png'))
    print(k,round(time.time()-a,3))
