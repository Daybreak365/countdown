from movie import *
import multiprocessing as mp,ctypes
from collections import deque
adj=json.load(open(HERE/'meta.json'))
out=ROOT/'masters'
out.mkdir(exist_ok=True)
games=sys.argv[1:]
thumb={'crash':46.65,'pinball':37.73,'seotda':61.18}
def preload(k):
    obj,room=parts(k)
    if k=='seotda':
        obj.TABLE._compiled=np.ascontiguousarray(obj.TABLE.compile()[::-1])
    (ROOT/"web").mkdir(exist_ok=True)
    make(k,thumb[k],poster=True,aa=2).save(ROOT/"web"/(k+".webp"),quality=91,method=6)
def record(frame):
    t=frame/FPS
    source=float(np.interp(t,dst,src))
    v=make(game,source,aa=2)
    np.copyto(frames[frame%nslots],np.asarray(v))
    return frame
def encode(k):
    global src,dst,game
    preload(k);game=k
    m=adj[k];N=m['duration']*FPS
    dst=m.get('dst',m['starts']);src=m.get('src',m['starts'])
    key=','.join(str(t) for t,name in m['chapters'])
    tmp=HERE/(k+'-encode.mp4')
    cmd=['ffmpeg','-hide_banner','-loglevel','warning','-y','-f','rawvideo','-pix_fmt','rgb24','-s','1280x720','-r',str(FPS),'-i','pipe:0','-i',str(HERE/(k+'.wav')),'-vf','scale=out_color_matrix=bt709:in_range=full:out_range=tv,format=yuv420p','-c:v','libx264','-threads','3','-preset','fast','-crf','21','-maxrate','2800k','-bufsize','4500k','-colorspace','bt709','-color_primaries','bt709','-color_trc','bt709','-force_key_frames',key,'-g','120','-c:a','aac','-b:a','112k','-ar','44100','-movflags','+faststart','-metadata','title='+labels[k]+' · 겨울 카지노 규칙 영상','-metadata','comment=모드의 모델과 규칙을 활용한 플레이어 시점 3D 재현 · 한국어 AI 음성 및 자막',str(tmp)]
    t=time.time()
    with mp.get_context('fork').Pool(6) as pool:
        proc=subprocess.Popen(cmd,stdin=subprocess.PIPE,bufsize=2*1024**2)
        outstanding=deque()
        try:
            for i in range(N+nslots):
                if i>=nslots:
                    f=outstanding.popleft().get(timeout=90)
                    assert f==i-nslots
                    proc.stdin.write(memoryview(frames[f%nslots]).cast('B'))
                    if f%120==0:
                        print(k,f,N,round(time.time()-t,1),round(tmp.stat().st_size/1048576,2) if tmp.exists() else 'start',flush=True)
                if i<N:
                    outstanding.append(pool.apply_async(record,(i,)))
            proc.stdin.close()
            assert proc.wait()==0
        finally:
            if proc.poll() is None:proc.kill()
    assert tmp.stat().st_size>2000000
    tmp.replace(out/(k+'-master.mp4'))
    print(k,'DONE',N,round(time.time()-t,1),flush=True)
if __name__=='__main__':
    nslots=30
    frames=np.frombuffer(mp.RawArray(ctypes.c_ubyte,nslots*720*1280*3),np.uint8).reshape(nslots,720,1280,3)
    if not games:games=list(labels)
    if not all(k in labels for k in games):raise SystemExit('crash / pinball / seotda 중 선택하세요.')
    for k in dict.fromkeys(games):encode(k)
