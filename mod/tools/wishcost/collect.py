"""서버·개발 로그에서 소원 AI 턴 기록을 읽기 전용으로 모은다. 소원 본문·이름·키는 다루지 않는다."""
import glob, gzip, os, re, datetime as dt
from pathlib import Path

ROOT = Path(__file__).resolve().parents[3]
TURN = re.compile(r"turn (t-\w+) done: (\d+) api calls, (\d+) tool calls, usage in=(\d+) cached=(\d+) out=(\d+)")
START = re.compile(r"engine started: model=([\w.\-]+)")
FAIL = re.compile(r"turn failed \((\w+)\)")
STAMP = re.compile(r"^\[(\d\d):(\d\d):(\d\d)\]")
NAME = re.compile(r"(\d{4})-(\d\d)-(\d\d)-(\d+)\.log\.gz$")

SOURCES = {"server": ROOT / "server/logs", "dev": ROOT / "mod/run/logs"}


def _files(d):
    fs = []
    for p in glob.glob(str(d / "*.log.gz")):
        m = NAME.search(p)
        if m:
            fs.append((dt.date(int(m[1]), int(m[2]), int(m[3])), int(m[4]), p))
    fs.sort()
    latest = d / "latest.log"
    if latest.exists():
        # latest.log 의 날짜: 파일을 마지막으로 쓴 날에서, 파일 안에서 자정을 넘긴 횟수만큼 뺀다
        fs.append((None, 0, str(latest)))
    return fs


def _lines(p):
    op = gzip.open if p.endswith(".gz") else open
    with op(p, "rt", encoding="utf8", errors="replace") as f:
        return f.readlines()


def events(extra=()):
    """[(시각, 출처, 종류, 값)] — 종류: start(모델) · model(설정에서 모델 변경) · turn · fail"""
    out = []
    for src, d in list(SOURCES.items()) + [("extra", Path(x)) for x in extra]:
        if not d.is_dir():
            continue
        for day, _, p in _files(d):
            rows, last, wraps = [], None, 0
            for line in _lines(p):
                s = STAMP.match(line)
                if not s:
                    continue
                sec = int(s[1]) * 3600 + int(s[2]) * 60 + int(s[3])
                if last is not None and sec < last - 3600:
                    wraps += 1
                last = sec
                if "[WishAI]" not in line:
                    continue
                if m := TURN.search(line):
                    rows.append((wraps, sec, "turn", dict(id=m[1], calls=int(m[2]), tools=int(m[3]), inp=int(m[4]), cached=int(m[5]), out=int(m[6]))))
                elif m := START.search(line):
                    rows.append((wraps, sec, "start", m[1]))
                elif "updated settings:" in line and re.search(r"\[[^\]]*\bmodel\b", line.split("updated settings:")[1]):
                    rows.append((wraps, sec, "model", None))
                elif m := FAIL.search(line):
                    rows.append((wraps, sec, "fail", m[1]))
            base = day or dt.date.fromtimestamp(os.path.getmtime(p)) - dt.timedelta(days=wraps)
            for w, sec, kind, v in rows:
                out.append((dt.datetime.combine(base, dt.time()) + dt.timedelta(days=w, seconds=sec), src, kind, v))
    out.sort(key=lambda e: e[0])
    return out


if __name__ == "__main__":
    import collections
    ev = events()
    seg = 0
    cur = None
    agg = collections.OrderedDict()
    for t, src, kind, v in ev:
        if kind in ("start", "model"):
            seg += 1
            cur = v if kind == "start" else "?"
        elif kind == "turn":
            a = agg.setdefault((src, seg, cur), [t, t, 0, 0, 0, 0, 0, 0])
            a[1] = t; a[2] += 1; a[3] += v["calls"]; a[4] += v["inp"]; a[5] += v["cached"]; a[6] += v["out"]; a[7] += v["tools"]
    for k, a in agg.items():
        print(k, a[0].strftime("%m-%d %H:%M"), a[1].strftime("%m-%d %H:%M"), "turns", a[2], "calls", a[3], "in", a[4], "cached", a[5], "(%.0f%%)" % (100 * a[5] / a[4]), "out", a[6], "tools", a[7])
    print("fails", collections.Counter((s, v) for _, s, k, v in ev if k == "fail"))
