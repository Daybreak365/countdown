"""배포 뒤의 요청별 기록(월드/newyearcountdown_ai/usage-log/*.jsonl)을 요약한다. 읽기 전용, API 호출 없음.
python usage_log.py [usage-log 폴더]   (기본: server/world)"""
import collections, datetime as dt, json, sys
from pathlib import Path

sys.stdout.reconfigure(encoding="utf8")
ROOT = Path(__file__).resolve().parents[3]
d = Path(sys.argv[1]) if len(sys.argv) > 1 else ROOT / "server/world/newyearcountdown_ai/usage-log"
rows = [json.loads(l) for p in sorted(d.glob("*.jsonl")) for l in p.read_text(encoding="utf8").splitlines() if l.strip()] if d.is_dir() else []
req, turns = [r for r in rows if r["k"] == "req"], [r for r in rows if r["k"] == "turn"]
if not req:
    sys.exit(f"기록이 없습니다: {d}")


def show(title, key):
    g = collections.defaultdict(list)
    for r in req:
        g[key(r) or "-"].append(r)
    print(f"\n### {title}\n| 구분 | 요청 | 일반 | 읽기 | 쓰기 30분 | 쓰기 12시간 | 출력 | 적중률 | 비용 | 캐시 없을 때 | 순절감 |\n|" + "---|" * 11)
    for k, v in sorted(g.items(), key=lambda kv: str(kv[0])):
        s = lambda c: sum(r[c] for r in v)
        i, c, usd, no = s("in"), s("cached"), s("usd"), s("nocache")
        print(f"| {k} | {len(v)} | {i - c - s('w30') - s('w12'):,} | {c:,} | {s('w30'):,} | {s('w12'):,} | {s('out'):,} | {100 * c / max(1, i):.1f}% | ${usd:.4f} | ${no:.4f} | {100 * (1 - usd / no) if no else 0:.1f}% |")


show("날짜", lambda r: dt.datetime.fromtimestamp(r["t"] / 1000).strftime("%m-%d"))
show("시각", lambda r: dt.datetime.fromtimestamp(r["t"] / 1000).strftime("%m-%d %H시"))
show("기능", lambda r: r.get("feature"))
show("모델·방식", lambda r: r["model"] + " " + r.get("layout", "-"))
first = {}
for r in req:
    if r.get("turn") and r.get("feature") != "image":
        first.setdefault(r["turn"], r)
f = [r for r in first.values() if r.get("layout") == "shared"]
if f:
    hit = [r for r in f if r["cached"] > 0]
    print(f"\n공통 앞부분: 턴의 첫 요청 {len(f)}개 가운데 {len(hit)}개({100 * len(hit) / len(f):.0f}%)가 캐시에서 읽음"
          + (f", 평균 {sum(r['cached'] for r in hit) / len(hit):,.0f}토큰" if hit else ""))
w = collections.Counter()
for r in req:
    if r.get("wish"):
        w[r["wish"]] += r["usd"]
if w:
    print(f"소원 {len(w)}개, 소원당 평균 ${sum(w.values()) / len(w):.4f}, 최대 ${max(w.values()):.4f}")
if turns:
    print(f"턴 {len(turns)}개, 평균 {sum(t['ms'] for t in turns) / len(turns) / 1000:.1f}초, 오류 {sum('error' in t for t in turns)}개")
