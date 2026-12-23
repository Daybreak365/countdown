import sys
sys.path.insert(0,'.')
from seq import *
assets=json.loads(Path('assets.local.json').read_text())
old=json.load(open('out/meta.json'))
meta={}
# Integer sample offsets keep the original take's frame boundaries after
# splitting it into separate WAV files. The last offset is the end of the take.
cuts = json.loads(Path('vox/cuts.json').read_text())

def assemble(k):
    T=old[k]['starts']
    if k=='crash':
        meta[k]=old[k]
        return T,T,crash_voice(T[-1])
    rate,rec=wavfile.read('vox/'+k+'.wav')
    assert rate==R and rec.ndim==1 and rec.dtype==np.int16
    rec=rec.astype(float)/32768.
    starts=[];parts=[]
    b = cuts[k]
    if len(b) != len(T) or b[0] != 0 or b[-1] != len(rec):
        raise ValueError(f'{k} 녹음 길이와 자막 개수에 맞게 vox/cuts.json을 확인하세요.')
    for i, (start_sample, end_sample) in enumerate(zip(b, b[1:])):
        if end_sample - start_sample < 882:
            raise ValueError(f'{k}의 {i+1}번째 음성 구간이 너무 짧거나 순서가 잘못되었습니다.')
        seg=rec[start_sample:end_sample].copy()
        seg[:441]*=np.linspace(0,1,441);seg[-441:]*=np.linspace(1,0,441)
        start=sum(map(len,parts))
        starts.append(start/R)
        # Give clicks, turns and reactions room to land between sentences.
        pre=(.55 if i==0 else .0)
        tail=1.15 if i==len(b)-2 else 1.05 if k=='pinball' and i==7 else .15 if i+1 in dict(chap[k]) else .03
        hold=max(int(round(.91*(T[i+1]-T[i])*R)),len(seg)+round((pre+tail)*R))
        if i==len(b)-2:hold=int(np.ceil((start+hold)/R))*R-start
        parts.extend([np.zeros(round(pre*R)),seg,np.zeros(hold-len(seg)-round(pre*R))])
    v=np.concatenate(parts)
    starts.append(len(v)//R)
    print(k,'cue times',np.round(starts,2))
    meta[k]={'starts':starts,'chapters':[(round(starts[i],2),name) for i,name in chap[k]],'duration':starts[-1]}
    a=T.copy();b=starts.copy()
    if k=='pinball':
        a.insert(8,T[7]+.43);b.insert(8,starts[7]+1.10)
    meta[k]['src']=a;meta[k]['dst']=b
    return T,starts,v
import functools,subprocess
from scipy.signal import butter,sosfilt
@functools.lru_cache(None)
def fx(name):
    v=np.frombuffer(subprocess.check_output(['ffmpeg','-loglevel','error','-i',assets[name+'.ogg'],'-f','f32le','-ac','1','-ar','44100','-']),np.float32);return v/(np.max(np.abs(v))+.0001)
def mix(k):
    T,N,voice=assemble(k);n=len(voice)
    # Leave the low end for a quiet pizzicato pulse and the native game sounds.
    voice=sosfilt(butter(2,75,'high',fs=R,output='sos'),voice)
    voice*=.078/np.sqrt(np.mean(voice**2));voice=np.tanh(voice*1.45)*.85
    bed=np.zeros(n);game=np.zeros(n);rng=np.random.default_rng(2032)
    def put(buf,at,v,vol):
        a=round(at*R);l=min(n-a,len(v))
        if l>0:buf[a:a+l]+=vol*v[:l]
    def cue(at,s,vol=.15):put(game,float(np.interp(at,meta[k].get('src',T),meta[k].get('dst',N))),fx(s),vol)
    def note(at,midi,dur,vol,piano=False):
        t=np.arange(int(R*dur))/R
        x=2*np.pi*440*2**((midi-69)/12)*t
        a=(np.sin(x)+.48*np.sin(x*2+.021*t)+.16*np.sin(3.008*x+.3))
        a*=np.minimum(1,t*140)*np.exp(-t/dur*(5 if piano else 3.9))*np.minimum(1,(dur-t)*50)
        put(bed,at,a,vol)
    beat=60/{'pinball':111,'seotda':92,'crash':98}[k]
    prog=[[38,45,53,60,64,69],[34,41,53,57,60,65],[31,38,53,58,62,69],[33,40,55,58,61,64]]
    for j in range(int(N[-1]/beat)+1):
        a=j*beat;ch=prog[(j//8)%4];seq=(j//4)%3
        if j%4==0 or j%4==2:
            note(a,ch[0 if j%4==0 else 1],1.1,.021)
        if j%4==3:note(a+.65*beat,ch[0]+12,.46,.008)
        if j%4 in (0,2) and (j//4)%5!=2:
            for o,num in enumerate(ch[2:5]):note(a+beat*(.68 if j%4==2 else 0)+o*.012,num,1.32,.0058,True)
        if j%8 in (3,4,6) and seq!=2:note(a+(.67*beat if j%8==3 else 0),ch[(j+seq)%4+2]+12,.72,.0055,True)
        t=np.arange(int(R*.117))/R
        z=np.diff(rng.normal(size=len(t)+1))*np.exp(-t*45)
        put(bed,a,z,.0016 if j%2==0 else .0036)
    for i,_ in chap[k]:note(N[i]+.04,81,.55,.017,True);note(N[i]+.18,76,.52,.014,True)
    if k=='crash':
        for t in [T[3]+1.95,T[4]+1.55,T[4]+4,T[6]+.44,T[6]+1.17,T[6]+1.94,T[11]+1.05,T[14]+.45]:cue(t,'casino_chip',.19)
        cue(T[7],'crash_rise',.05)
        z=np.arange(int(R*1.35))/R
        put(game,T[13]+2.19,np.sin(2*np.pi*(542*z-232*z*z))*np.exp(-z*5.5),.055)
        boom=np.sin(2*np.pi*(57*z+18*(1-np.exp(-z*12))))+sosfilt(butter(2,1100,'low',fs=R,output='sos'),rng.normal(size=len(z)))*3
        put(game,T[16],boom*np.exp(-4.5*z),.125)
    if k=='seotda':
        for t in [T[2]+2.1,T[3]+2.5,T[7]+.74,T[9]+.5,T[17]+.6]:cue(t,'casino_chip',.15)
        for t in [T[0]+.3,T[0]+.46,T[0]+.62,T[4]+.16,T[4]+.43,T[10]+.38,T[16]+.3,T[16]+.55]:cue(t,'card_deal_1',.19)
        for t in [T[1]+.7,T[6]+.25,T[12]+1.,T[13]+1.75,T[15]+2.,T[18]+.55]:cue(t,'card_flip_1',.17)
        cue(T[2],'card_shuffle',.085)
    if k=='pinball':
        a,b=pinmap(T)
        cue(T[2]+1.7,'casino_chip');cue(T[2]+2.4,'casino_chip');cue(T[3]+.5,'casino_chip')
        cue(a[0],'pinball_launch',.17)
        for sample, event, _, _ in json.loads(Path('res/pinrun.json').read_text())['hits']:
            kind={0:'lane',1:'bumper',2:'bumper',3:'lane',4:'flip',7:'bonus',10:'drain'}.get(event)
            if kind:cue(float(np.interp(sample/80,b,a)),'pinball_'+kind,.13 if event in (7,4,10) else .076)
    for o,m in enumerate([62,69,74]):note(N[-1]-1.42+.14*o,m,.95,.026,True)
    bed[:R]*=np.linspace(0,1,R);bed[-2*R:]*=np.linspace(1,0,2*R)
    out=bed+voice+game
    print(k,round(np.max(np.abs(out)),3),n/R)
    wavfile.write('replay/'+k+'.wav',R,(np.clip(out,-.975,.975)*32767).astype('int16'))
if __name__=='__main__':
    for k in labels:mix(k)
    Path('replay/meta.json').write_text(json.dumps(meta,ensure_ascii=False))
