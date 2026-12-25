"""소원 AI 비용 분석: 실측 통계, 캐싱 시나리오, 연말 몬테카를로. 유료 호출 없음. 사용법은 README.md."""
import argparse, collections, copy, datetime as dt, json, random, sys
import numpy as np
import dataset as D
from model import ASTRA, PRICE, Tok, Turn, static_states

sys.stdout.reconfigure(encoding="utf8")
HM = "%m-%d %H:%M"


def table(head, rows):
    print("| " + " | ".join(head) + " |\n|" + "---|" * len(head))
    for r in rows:
        print("| " + " | ".join(str(c) for c in r) + " |")
    print()


def pct(v):
    v = np.array(v, float)
    return [v.mean(), np.median(v), v.min(), v.max()] + [np.percentile(v, q) for q in (75, 90, 95, 99)]


def unlogged(ts):
    """usage.json 합계 - 로그 합계 = 로그에 안 남는 턴(도구를 안 쓴 턴·취소·요약). 합계는 실측, 턴별 배분은 균등(추정)."""
    out = []
    now, old = D.load("now", "usage.json")["lifetime"], D.load("legacy", "usage.json")
    d22, life = old["today"], old["lifetime"]
    img = lambda u: ((u["imageCostUsd"] * 1e6 - 5 * u["tokensByModel"].get("gpt-image-2.5-flare", 0)) / 25)
    img_in = lambda u: u["tokensByModel"].get("gpt-image-2.5-flare", 0) - img(u)

    def rest(u, logs, minus=None):
        m = minus or collections.Counter()
        return dict(turns=u["turns"] - len(logs) - m["turns"], n=u["requests"] - u["imageRequests"] - sum(x.n for x in logs) - m["n"],
                    inp=u["inputTokens"] - img_in(u) - sum(x.inp for x in logs) - m["inp"], cached=u["cachedTokens"] - sum(x.cached for x in logs) - m["cached"],
                    out=u["outputTokens"] - img(u) - sum(x.out for x in logs) - m["out"])

    def spread(r, model, t0, I, share=1.0, count=None):
        k = count or max(1, round(r["turns"] * share))
        q = lambda f: r[f] * share / k
        for j in range(k):
            out.append(Turn(t0 + dt.timedelta(seconds=30 * j), "server", model, q("n"), 0, q("inp"), q("cached"), q("out"), I=I, S=D.S_TOOLS, logged=False))

    sv = [x for x in ts if x.src == "server"]
    a = rest(now, [x for x in sv if x.t >= D.SWITCH])
    spread(a, ASTRA, dt.datetime(2026, 12, 25, 5, 20), 5530)
    for x, (t, w) in zip(out, D.META["_unlogged_now"]):
        x.t, x.wish, x.player = t, w, D.META[w]["player"]
    e = rest(d22, [])
    e["turns"] -= d22["errors"]
    spread(e, "gpt-6.2-sol", dt.datetime(2026, 12, 22, 4, 5), 5206)
    e["turns"] += d22["errors"]
    logs = [x for x in sv if x.t < D.SWITCH]
    r = rest(life, logs, e)
    by = collections.Counter()
    for x in logs:
        by[x.model] += x.inp + x.out
    left = {m: life["tokensByModel"][m] - by[m] - (d22["tokensByModel"].get(m, 0)) for m in ("gpt-6.1-sol", ASTRA, "gpt-6.2-sol")}
    tot = sum(left.values())
    for m, v in left.items():
        spread(r, m, dt.datetime(2026, 11, 11, 20) if m == "gpt-6.1-sol" else dt.datetime(2026, 12, 20, 23), 5150, v / tot)
    return out


def scenario_cost(ts, k, gap_scale=None, overflow=1.0, model=ASTRA, conc=None):
    """시간순 재생. gap_scale: 전체를 이 초 안에 압축. overflow: 공통 캐시가 몇 대 기계에 따로 써지는지(배수)."""
    ts = sorted(ts, key=lambda x: x.t)
    s = [(x.t - ts[0].t).total_seconds() for x in ts]
    if gap_scale:
        f = gap_scale / s[-1]
        s = [v * f for v in s]
    st = static_states(s, 43200 if k == "F" else 1800)
    tot, cold = Tok(), 0
    for x, w in zip(ts, st):
        c = x.scenario(k, w)
        cold += w == "cold"
        tot += c
    extra = cold * (overflow - 1)
    if k in "CDF" and extra:
        fix = np.mean([x.S + x.I for x in ts])
        add = Tok(0, -fix * extra, 0 if k == "F" else fix * extra, fix * extra if k == "F" else 0)
        tot += add
    return tot, cold


def show_scenarios(title, ts, other=0.0, gap=None):
    print("###", title)
    base = scenario_cost(ts, "A", gap)[0].usd() + other
    names = {"A": "A 현재 구현", "B": "B 지침만 developer 로 이동", "C": "C explicit 지점만(루프 캐시 없음)", "D": "D/E/G/H implicit+공통 지점 30분 (적용안)", "F": "F implicit+공통 지점 12시간", "X": "이론 한계(입력 전부 읽기)"}
    rows = []
    for k in "ABCDFX":
        t, cold = scenario_cost(ts, k, gap)
        p, w, r, o = t.parts()
        tot = t.usd() + other
        rows.append((names[k], f"${p:.2f}", f"${w:.2f}", f"${r:.2f}", f"${o:.2f}", f"${other:.2f}", f"${tot:.2f}", f"{100 * (1 - tot / base):.1f}%", cold if k in "CDF" else "-"))
    table(("방식", "일반 입력", "캐시 기록", "캐시 읽기", "출력", "기타", "총비용", "절감률", "공통 캐시 기록 횟수"), rows)


def with_static(ts, I, S=None):
    """고정 부분만 지금 크기로 바꾼 사본 (대화·도구 결과·출력은 그대로)."""
    out = []
    for x in ts:
        y = copy.copy(x)
        base = x.inp - x.n * (x.I + x.S)
        loop, tail = x.loop_read - (x.n - 1) * x.S, x.tail - x.S
        S2 = S or D.S_TOOLS
        y.model, y.I, y.S = ASTRA, I, S2
        y.inp = base + x.n * (I + S2)
        y.cached = max(0, loop) + (x.n - 1) * S2
        out.append(y)
    return out


def montecarlo(ts, runs, seed, S=None, demand=1.0, sigma=.35, hours_filter=None, players=(10, 20, 30, 40, 50, 70, 100), concurrency=3, mix=(.50, .35, .15), miss=0.0):
    rng = np.random.default_rng(seed)
    cur = with_static([x for x in ts if x.src == "server" and x.model == ASTRA], 5599, S)
    rnd = random.Random(seed)
    groups = collections.defaultdict(list)
    keys = [x.wish for x in cur if x.wish]
    for x in cur:
        groups[x.wish or rnd.choice(keys)].append(x)
    lost = miss * (5599 + (S or D.S_TOOLS)) * 9.6 / 1e6      # 요청마다 이 확률로 공통 부분을 읽지 못하고 다시 쓴다
    cost = np.array([[sum(x.scenario("A").usd() for x in g), sum(x.scenario("D").usd() + lost * x.n for x in g), len(g)] for g in groups.values()])
    small = np.array([[x.scenario(k).usd() for k in "AD"] for x in cur if x.n <= 3])
    cold = (5599 + (S or D.S_TOOLS)) * 9.6 / 1e6
    latency = 382056 / 24 / 1000
    win = {"10:00~02:00 (16h)": (16, 5.0, .30), "21:00~02:00 (5h)": (5, 3.3, .40), "23:00~01:00 (2h)": (2, 1.7, .60)}
    res = {}
    for wname, (H, online, peak) in win.items():
        for N in players:
            f = demand * rng.lognormal(0, sigma, runs)
            part = rng.binomial(N, .85, runs)
            p = rng.dirichlet(np.array(mix) * 12, runs)
            l = rng.binomial(part, p[:, 0])
            nrm = rng.binomial(part - l, np.minimum(1, p[:, 1] / np.maximum(1e-9, p[:, 1] + p[:, 2])))
            hv = part - l - nrm
            hrs = online * rng.lognormal(-.02, .2, runs)
            k = rng.poisson(f * (l * 1.5 * min(1, H / 4) + nrm * 1.0 * hrs + hv * 4.0 * hrs))
            idx = rng.integers(0, len(cost), k.sum())
            cut = np.concatenate([[0], np.cumsum(k)])
            cs = np.vstack([np.zeros(3), np.cumsum(cost[idx], axis=0)])
            tot = cs[cut[1:]] - cs[cut[:-1]]
            cap = concurrency * 3600 / latency
            busy = tot[:, 2] * peak
            keep = 1 - peak * np.clip(1 - cap / np.maximum(busy, 1), 0, 1)
            au = rng.poisson(rng.uniform(1, 6, runs) * H)
            a_mean = small.mean(0)
            img = k * .11 * .0145
            A = tot[:, 0] * keep + au * a_mean[0] + img
            C = tot[:, 1] * keep + au * a_mean[1] + img + rng.uniform(1, 1 + H * 1.5, runs) * cold
            res[wname, N] = dict(wishes=k, A=A, D=C, capped=float((busy > cap).mean()))
    return res, cost


def main():
    ap = argparse.ArgumentParser()
    ap.add_argument("--runs", type=int, default=10000)
    ap.add_argument("--seed", type=int, default=2027)
    ap.add_argument("--krw", type=float, default=None, help="1달러 원화")
    ap.add_argument("--section", default="all", choices=["all", "stats", "sim", "event"])
    a = ap.parse_args()
    ts = D.turns()
    un = unlogged(ts)
    sv = [x for x in ts if x.src == "server"] + un
    dev = [x for x in ts if x.src == "dev"]
    usage = {w: D.load(w, "usage.json")["lifetime"] for w in ("legacy", "now")}
    images = sum(u["imageCostUsd"] for u in usage.values())
    emb = sum(u["costByModel"]["text-embedding-3-small"] for u in usage.values())
    real = lambda xs: sum(x.actual.usd(x.model) for x in xs)

    if a.section in ("all", "stats"):
        print("## 실측 통계")
        print("기간", min(x.t for x in ts), "~", max(x.t for x in ts), "| 서버 턴", len(sv), "개발 턴", len(dev), "| 이미지 $%.3f 임베딩 $%.4f" % (images, emb))
        print("서버 비용 $%.2f (이미지·임베딩 포함 $%.2f), 개발 $%.2f, 합계 $%.2f" % (real(sv), real(sv) + images + emb, real(dev), real(sv) + real(dev) + images + emb))
        for w, u in usage.items():
            print(w, "게임 안 누적 표시 $%.2f" % u["costUsd"], "턴", u["turns"], "요청", u["requests"], "오류", u["errorsByKind"], "추론/출력 %.1f%%" % (100 * u["reasoningTokens"] / u["outputTokens"]))
        for title, key, xs in (("날짜별", lambda x: (x.src, x.t.strftime("%Y-%m-%d")), dev + sv), ("모델별", lambda x: (x.src, x.model), dev + sv)):
            g = collections.OrderedDict()
            for x in sorted(xs, key=lambda x: x.t):
                g.setdefault(key(x), []).append(x)
            print("###", title)
            table(("구분", "턴", "요청", "입력", "일반", "캐시 읽기", "캐시 쓰기", "출력", "적중률", "실제 비용", "Astra 환산"), [
                (" ".join(k), len(v), round(sum(x.n for x in v)), f"{sum(x.inp for x in v):,.0f}", *(f"{sum(getattr(x.actual, c) for x in v):,.0f}" for c in ("plain", "read", "w30", "out")),
                 f"{100 * sum(x.cached for x in v) / sum(x.inp for x in v):.1f}%", f"${real(v):.2f}", f"${sum(x.actual.usd() for x in v):.2f}") for k, v in g.items()])
        t = sum((x.actual for x in sv), Tok())
        print("### 서버 비용 구성 (당시 모델 요금)")
        parts = np.sum([x.actual.parts(x.model) for x in sv], axis=0)
        table(("항목", "비용", "비중"), [(n, f"${p:.2f}", f"{100 * p / parts.sum():.1f}%") for n, p in zip(("instructions(미캐시)", "캐시 기록", "캐시 읽기", "출력+추론"), parts)])
        print("### 분포 (서버 턴)")
        rows = []
        log = [x for x in sv if x.logged]
        per_wish = collections.defaultdict(list)
        for x in sv:
            if x.wish: per_wish[x.wish].append(x)
        for n, v in (("턴당 요청", [x.n for x in log]), ("턴당 도구 호출", [x.tools for x in log]), ("턴당 입력 토큰", [x.inp for x in log]), ("턴당 출력 토큰", [x.out for x in log]),
                     ("턴당 비용(당시)", [x.actual.usd(x.model) for x in sv]), ("턴당 비용(Astra 환산)", [x.actual.usd() for x in sv]), ("소원당 턴(연결된 것)", [len(v) for v in per_wish.values()]),
                     ("소원당 요청", [sum(x.n for x in v) for v in per_wish.values()]), ("소원당 비용(당시)", [real(v) for v in per_wish.values()]),
                     ("소원당 비용(Astra 환산)", [sum(x.actual.usd() for x in v) for v in per_wish.values()])):
            q = pct(v)
            rows.append((n, *(f"{z:,.3f}" if max(q) < 50 else f"{z:,.0f}" for z in q)))
        table(("지표", "평균", "중앙", "최소", "최대", "P75", "P90", "P95", "P99"), rows)

        def group(title, key, xs):
            g = collections.defaultdict(list)
            for x in xs: g[key(x)].append(x)
            print("###", title)
            table(("구분", "소원", "턴", "턴당 요청", "비용(당시)", "턴당 Astra 환산", "비중"), [
                (k, len({x.wish for x in v if x.wish}), len(v), f"{np.mean([x.n for x in v]):.1f}", f"${real(v):.2f}", f"${np.mean([x.actual.usd() for x in v]):.3f}", f"{100 * real(v) / real(xs):.0f}%")
                for k, v in sorted(g.items(), key=lambda kv: -real(kv[1]))])
        group("플레이어별(익명, 옛 월드는 추정 연결)", lambda x: x.player or "연결 안 됨", sv)
        group("유형별(키워드 분류)", lambda x: D.META[x.wish]["kind"] if x.wish else "연결 안 됨", sv)
        group("복잡도별(도구 호출 수)", lambda x: "0 (대화만)" if x.tools == 0 and not x.logged else "1-2" if x.tools <= 2 else "3-5" if x.tools <= 5 else "6-10" if x.tools <= 10 else "11+", sv)
        first = {w: min(v, key=lambda x: x.t) for w, v in per_wish.items()}
        group("첫 대답 / 후속", lambda x: "첫 대답" if first[x.wish] is x else "후속", [x for x in sv if x.wish])
        print("### 비용 상위 10 (Astra 환산이 아니라 당시 비용)")
        top = sorted(per_wish.items(), key=lambda kv: -real(kv[1]))[:10]
        table(("번호", "날짜", "플레이어", "모델", "유형", "턴", "요청", "도구", "입력", "출력", "비용", "지침 재전송", "적용 후", "연결"), [
            (f"W{i + 1:02d}", v[0].t.strftime(HM), v[0].player, "/".join(sorted({x.model[4:] for x in v})), D.META[w]["kind"], len(v), round(sum(x.n for x in v)), sum(x.tools for x in v), f"{sum(x.inp for x in v):,.0f}",
             f"{sum(x.out for x in v):,.0f}", f"${real(v):.2f}", f"${sum(x.actual.parts(x.model)[0] for x in v):.2f}", f"${sum(x.scenario('D').usd(x.model) for x in v):.2f}", "실측" if D.META[w]["exact"] else "추정") for i, (w, v) in enumerate(top)])
        d25 = [x for x in sv if x.t >= D.SWITCH and x.t.day == 25]
        print("### 12-25 시험 (두 명)")
        table(("시각", "모델", "요청", "도구", "입력", "캐시 읽기", "캐시 쓰기", "출력", "비용", "적용 후"), [
            (x.t.strftime("%H:%M:%S"), x.model[4:], round(x.n, 1), x.tools, f"{x.inp:,.0f}", f"{x.cached:,.0f}", f"{x.tail:,.0f}", f"{x.out:,.0f}", f"${x.actual.usd(x.model):.3f}", f"${x.scenario('D').usd(x.model):.3f}") for x in sorted(d25, key=lambda x: x.t)])

    if a.section in ("all", "sim"):
        print("## 시나리오 (Astra 요금)")
        d25 = [x for x in sv if x.t >= D.SWITCH and x.t.day == 25]
        show_scenarios("12-25 시험만", d25, .0145)
        show_scenarios("서버 전체, 실제 시간 간격", sv, images + emb)
        for h in (.5, 1, 2, 4, 8, 16):
            show_scenarios(f"서버 전체를 {h}시간에 압축", sv, images + emb, h * 3600)
        cur = with_static(sv + dev, 5599)
        show_scenarios("서버+개발 전체를 지금 프롬프트 크기로 (추정)", cur, images + emb)
        print("### 당시 모델 요금 그대로 적용안을 썼다면")
        st = static_states([(x.t - min(y.t for y in sv)).total_seconds() for x in sorted(sv, key=lambda x: x.t)], 1800)
        n = sum(x.scenario("D", w).usd(x.model) for x, w in zip(sorted(sv, key=lambda x: x.t), st)) + images + emb
        o = real(sv) + images + emb
        print("서버 실제 $%.2f → $%.2f (%.1f%% 절감)" % (o, n, 100 * (1 - n / o)))
        print("### 민감도: 도구 정의 크기 S, 공통 캐시 적중 실패율 (서버 전체, Astra)")
        rows = []
        for S in (1800, 2585, 3500):
            for miss in (0, .1, .25, .5):
                tA = tD = 0
                for x in sv:
                    y = copy.copy(x); y.S = min(S, y.tail)
                    tA += y.scenario("A").usd()
                    d = y.scenario("D").usd() + miss * y.n * (y.S + y.I) * (10 - .4) / 1e6
                    tD += d
                rows.append((S, f"{miss:.0%}", f"${tA:.2f}", f"${tD:.2f}", f"{100 * (1 - tD / tA):.1f}%"))
        table(("S", "요청별 공통 캐시 실패율", "현재", "적용안", "절감률"), rows)

    if a.section in ("all", "event"):
        print("## 연말 몬테카를로", a.runs, "회")
        res, cost = montecarlo(ts + un, a.runs, a.seed)
        print("소원 표본", len(cost), "개, 소원당 현재 $%.3f → 적용안 $%.3f, 소원당 턴 %.2f" % tuple(cost.mean(0)))
        krw = (lambda v: f" ({v * a.krw / 10000:,.1f}만원)") if a.krw else (lambda v: "")
        for w in dict.fromkeys(k[0] for k in res):
            print("###", w)
            rows = []
            for (w2, N), r in res.items():
                if w2 != w: continue
                for lab, k in (("현재", "A"), ("적용안", "D")):
                    v = r[k]; q = np.percentile(v, (50, 75, 90, 95, 99))
                    rows.append((N, lab, f"{r['wishes'].mean():.0f}", f"${v.mean():.1f}{krw(v.mean())}", *(f"${z:.1f}" for z in q), f"${np.ceil(q[3]):.0f}{krw(np.ceil(q[3]))}", *(f"{100 * (v > b).mean():.0f}%" for b in (5, 10, 15, 20, 30, 50, 100)), f"{100 * r['capped']:.0f}%"))
            table(("인원", "방식", "평균 소원", "평균", "중앙", "P75", "P90", "P95", "P99", "추천 예산", ">5", ">10", ">15", ">20", ">30", ">50", ">100", "처리량 포화"), rows)
        print("### 민감도 (50명, 5시간, 적용안 평균 / P95)")
        rows = []
        for lab, kw in (("기준", {}), ("수요 절반", dict(demand=.5)), ("수요 2배", dict(demand=2)), ("수요 2배 + 동시 6", dict(demand=2, concurrency=6)), ("적극 이용자 30%", dict(mix=(.4, .3, .3))), ("도구 정의 3500토큰", dict(S=3500)), ("공통 캐시 10% 놓침", dict(miss=.1)), ("공통 캐시 25% 놓침", dict(miss=.25))):
            r = montecarlo(ts + un, a.runs, a.seed, players=(50,), **kw)[0]["21:00~02:00 (5h)", 50]
            rows.append((lab, f"{r['wishes'].mean():.0f}", f"${r['A'].mean():.1f} / ${np.percentile(r['A'], 95):.1f}", f"${r['D'].mean():.1f} / ${np.percentile(r['D'], 95):.1f}", f"{100 * r['capped']:.0f}%"))
        table(("가정", "평균 소원", "현재", "적용안", "포화"), rows)


if __name__ == "__main__":
    main()
