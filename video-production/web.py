"""마스터에서 사이트용 MP4와 챕터 시각을 추출한다. 네트워크 요청이나 배포는 하지 않는다."""
import json
import math
import subprocess
import sys
import tempfile
from pathlib import Path

BASE = Path(__file__).resolve().parent
WEB = BASE / "web"
ANALYSIS = {"crash": 1450, "pinball": 1340, "seotda": 920}
RATE = {"crash": 1080, "pinball": 1000, "seotda": 920}
CHAPTERS = {"crash": [3,7,11,13], "pinball": [2,4,10,15], "seotda": [4,7,12,18]}

def run(args):
    subprocess.run(["ffmpeg","-v","error","-y",*args], check=True)

def export(k, m):
    master = BASE / "masters" / (k+"-master.mp4")
    track = BASE / "replay" / (k+".wav")
    if not master.is_file() or not track.is_file():
        raise SystemExit(f"먼저 bash build.sh {k} 명령으로 마스터와 믹스 음원을 만드세요.")
    keys = ",".join(str(t) for t, _ in m["chapters"])
    with tempfile.TemporaryDirectory(dir=WEB) as tmp:
        buf = Path(tmp) / "encoded.mp4"
        def options(q, threads):
            return ["-threads","2","-i",master,"-force_key_frames",keys,"-g","120",
                  "-c:v","libx264","-threads",str(threads),
                  "-preset","medium","-b:v",f"{q}k","-maxrate",f"{round(q*1.65)}k",
                  "-bufsize",f"{round(q*2.5)}k","-passlogfile",str(Path(tmp)/"stats")]
        run(options(ANALYSIS[k], 7 if k=="seotda" else 3)+["-pass","1","-an","-f","null","-"])
        run(options(RATE[k], 7 if k=="seotda" else 4)+["-pass","2","-c:a","copy","-movflags","+faststart",buf])
        gain = "-1.2" if k=="crash" else "-1.4"
        final = Path(tmp) / (k+".mp4")
        run(["-i",buf,"-i",track,"-map","0:v:0","-map","1:a:0","-map_metadata","0",
             "-c:v","copy","-c:a","aac","-af",f"volume={gain}dB","-b:a","112k","-ar","44100",
             "-movflags","+faststart",final])
        final.replace(WEB / final.name)
    starts = (m["starts"][i] for i in CHAPTERS[k])
    times = [math.ceil(math.ceil(max(t,round(t,2))*24)*100/24)/100 for t in starts]
    (WEB / (k+"-chapters.json")).write_text(json.dumps({"duration":m["duration"],"seek":times},indent=2)+"\n")
    print(k, "완료", m["duration"],"초",times)

if __name__=="__main__":
    keys = list(dict.fromkeys(sys.argv[1:] or RATE))
    if not set(keys).issubset(RATE):
        raise SystemExit("crash / pinball / seotda 중 선택하세요.")
    timing = json.loads((BASE/"replay"/"meta.json").read_text())
    WEB.mkdir(exist_ok=True)
    for game in keys:
        export(game, timing[game])
