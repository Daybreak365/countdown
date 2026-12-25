"""로그 + 월드 저장 파일 → 턴 목록. 읽기 전용. 결과에는 소원 본문·이름·UUID 를 넣지 않는다 (P1, W01 처럼 익명 번호)."""
import collections, datetime as dt, json, re
from collect import ROOT, events
from model import Turn, UNCACHED_INSTRUCTIONS

S_TOOLS = 2585          # 도구 34개 + 응답 스키마 (o200k 근사 ±20%: 실제 렌더링은 공개되지 않음)
WORLDS = {"legacy": ROOT / "server/world_legacy/newyearcountdown_ai", "now": ROOT / "server/world/newyearcountdown_ai"}
SWITCH = dt.datetime(2026, 12, 22)
# 설정에서 모델을 바꾼 뒤 새 값은 로그에 없다. 다음 시작 줄의 모델과 usage.json 의 모델별 토큰 합으로 하나로 정해진다.
FORCED = {"2026-12-20 22:51": "gpt-6.2-sol", "2026-12-20 23:53": "gpt-6.3-astra", "2026-12-20 23:56": "gpt-6.2-sol", "2026-12-21 00:09": "gpt-6.3-astra"}


def load(world, name):
    return json.loads((WORLDS[world] / name).read_text(encoding="utf8"))


def instructions_tokens(t):
    """청구 기록에서 잰 instructions 크기 (usage.json 비용에서 캐시 쓰기를 되짚어 계산): 12-22 = 5206, 12-25 = 5530."""
    return 5530 if t >= dt.datetime(2026, 12, 22, 18) else 5206


def turns():
    out, ev = [], events()
    for i, (t, src, kind, v) in enumerate(ev):
        if kind != "turn":
            continue
        model = None
        for t0, s0, k0, v0 in reversed(ev[:i]):
            if s0 == src and k0 in ("start", "model"):
                model = v0 or FORCED.get(t0.strftime("%Y-%m-%d %H:%M"))
                if model is None:
                    model = next(v1 for _, s1, k1, v1 in ev[i:] + [(None, src, "start", _config_model())] if s1 == src and k1 == "start")
                break
        x = Turn(t, src, model, v["calls"], v["tools"], v["inp"], v["cached"], v["out"], id=v["id"], S=S_TOOLS)
        if model in UNCACHED_INSTRUCTIONS:
            x.I = instructions_tokens(t)
            if x.n > 1:      # P_n 은 앞 요청들의 평균보다 작을 수 없다
                x.I = min(x.I, (x.inp - x.cached - x.cached / (x.n - 1)) / x.n)
        elif src == "server":
            x.I = 5150
        else:                # 10월 개발판: 지침이 훨씬 짧았다 (Git 이전이라 복원 불가 → 요청당 최소 크기에서 추정)
            x.I = min(5000, .5 * x.inp / x.n)
            x.S = min(S_TOOLS, .25 * x.inp / x.n)
        out.append(x)
    _attach(out)
    return out


def _config_model():
    return json.loads((ROOT / "server/config/newyearcountdown-ai.json").read_text(encoding="utf8"))["model"]


KINDS = [("건축·지형", r"집|건물|지어|만들어.*(성|탑|다리)|건축|산을|호수|트리|블록|동상"), ("아이템", r"검|칼|활|지팡이|방패|모자|갑옷|아이템|도구|곡괭이|마이크|망치|총"),
         ("능력·효과", r"능력|날|점프|속도|순간이동|투명|스킬|쿨|키|효과|힘"), ("생물·동료", r"늑대|고양이|펫|동물|몹|크리퍼|좀비|소환|친구|드래곤|골렘"),
         ("연출·날씨", r"불꽃|눈|비|날씨|밤|낮|폭죽|음악|노래"), ("기타·미분류", r"")]


def kind_of(text):
    return next(k for k, r in KINDS if re.search(r, text or ""))


def _attach(ts):
    """턴 → 소원·플레이어. now: 대화 저장 시각과 일치(실측). legacy: 기억의 소원·결과 시각으로 추정."""
    f = lambda ms: dt.datetime.fromtimestamp(ms / 1000)
    names = {}
    anon = lambda u: names.setdefault(u, "P%d" % (len(names) + 1))
    pts, meta = [], {}
    for i, w in load("now", "state.json")["wishes"].items():
        meta[i] = dict(player=anon(w["player"]), kind=kind_of(w["text"]), turns=w["turns"], state=w["state"], exact=True)
        pts += [(f(l["time"]), i) for l in w["conversation"] if l["role"] == "spirit"]
    used = set()
    for x in ts:
        if x.src != "server" or x.t < SWITCH:
            continue
        c = min(pts, key=lambda p: abs((p[0] - x.t).total_seconds()))
        x.wish, x.player = c[1], meta[c[1]]["player"]
        used.add(c)
    meta["_unlogged_now"] = [(t, i) for t, i in sorted(pts) if (t, i) not in used]
    W = {}
    for m in load("legacy", "memory.json"):
        if not m["wishId"]:
            continue
        w = W.setdefault(m["wishId"], dict(owner=None, start=None, end=None, text=""))
        w["owner"] = w["owner"] or m["owner"]
        if m["kind"] == "wish":
            w["start"], w["text"] = f(m["created"]), m["text"]
        elif m["kind"] == "outcome":
            w["end"] = f(m["created"])
    for i, w in W.items():
        if w["owner"]:
            meta[i] = dict(player=anon(w["owner"]), kind=kind_of(w["text"]), turns=None, state=None, exact=False)
    for x in ts:
        if x.src != "server" or x.t >= SWITCH:
            continue
        best = None
        for i, w in W.items():
            if i not in meta or not w["start"]:
                continue
            a = (x.t - w["start"]).total_seconds()
            if a < 1 or a > 1800:
                continue
            e = None if w["end"] is None else (x.t - w["end"]).total_seconds()
            if e is not None and e > 120:
                continue
            score = abs(e) if e is not None and e >= -2 else 60 + a / 10
            if best is None or score < best[0]:
                best = (score, i)
        if best:
            x.wish, x.player = best[1], meta[best[1]]["player"]
    global META
    META = meta


META = {}
