"""요금표와 요청 구조 모형. 단위: 토큰, USD. 요금 출처: developers.openai.com/api/docs/pricing (2026-12-25 확인)."""
from dataclasses import dataclass

# 입력, 캐시 읽기, 30분 쓰기, 12시간 쓰기, 출력 (1M 토큰당, 표준·272K 이하)
PRICE = {
    "gpt-6.3-astra": (8, .40, 10, 20, 40),
    "gpt-6.2-sol": (2, .10, 2.5, 5, 10),
    "gpt-6.1-sol": (2, .10, 2.5, 5, 10),
    "gpt-6.1-terra": (1, .05, 1.25, 2.5, 5),
    "gpt-6-astra": (10, 1.0, 12.5, 25, 50),
}
ASTRA = "gpt-6.3-astra"
# 6.2 부터 최상위 instructions 는 input 뒤에 붙고 캐시되지 않는다 (prompt-caching 안내)
UNCACHED_INSTRUCTIONS = {"gpt-6.2-sol", "gpt-6.3-astra"}


@dataclass
class Tok:
    plain: float = 0
    read: float = 0
    w30: float = 0
    w12: float = 0
    out: float = 0

    def __add__(s, o):
        return Tok(s.plain + o.plain, s.read + o.read, s.w30 + o.w30, s.w12 + o.w12, s.out + o.out)

    @property
    def inp(s):
        return s.plain + s.read + s.w30 + s.w12

    def parts(s, model=ASTRA):
        p = PRICE[model]
        return (s.plain * p[0] / 1e6, (s.w30 * p[2] + s.w12 * p[3]) / 1e6, s.read * p[1] / 1e6, s.out * p[4] / 1e6)

    def usd(s, model=ASTRA):
        return sum(s.parts(model))


@dataclass
class Turn:
    """한 턴. n=요청 수, inp/cached/out=기록된 합계, I=instructions 토큰, S=도구+스키마 토큰."""
    t: object
    src: str
    model: str
    n: int
    tools: int
    inp: int
    cached: int
    out: int
    I: float = 0
    S: float = 0
    id: str = ""
    wish: str = None
    player: str = None
    logged: bool = True

    @property
    def tail(s):
        """마지막 요청에서 instructions 를 뺀 나머지 (P_n). 6.2 이후 기록에서 in - cached = n*I + P_n."""
        if s.model in UNCACHED_INSTRUCTIONS:
            return s.inp - s.cached - s.n * s.I
        return s.inp - s.cached - s.I

    @property
    def actual(s):
        """그때 실제로 청구된 토큰 종류."""
        if s.model in UNCACHED_INSTRUCTIONS:
            return Tok(s.n * s.I, s.cached, s.tail, 0, s.out)
        return Tok(0, s.cached, s.inp - s.cached, 0, s.out)

    # ---- 같은 내용을 6.2+ 모델에 보냈을 때의 구조별 토큰
    @property
    def loop_read(s):
        """instructions 를 뺀 앞부분을 도구 루프 안에서 다시 읽은 양."""
        return s.cached if s.model in UNCACHED_INSTRUCTIONS else max(0, s.cached - (s.n - 1) * s.I)

    def scenario(s, k, static="warm"):
        """k: A 현재 · B 지침만 이동(implicit) · C explicit 만 · D implicit+explicit(30분) · F 고정 12시간 · X 이론 한계.
        static: 공통 앞부분(S+I)이 warm(읽기) 또는 cold(첫 요청에서 기록)."""
        n, I, S, r, tail = s.n, s.I, s.S, s.loop_read, s.tail
        if k == "A":
            return Tok(n * I, r, tail, 0, s.out)
        if k == "B":
            return Tok(0, r + (n - 1) * I, tail + I, 0, s.out)
        fix = S + I
        if k == "C":
            dyn = max(0, n * I + r + tail - n * fix)
            reads = (n if static == "warm" else n - 1) * fix
            return Tok(dyn, reads, 0 if static == "warm" else fix, 0, s.out)
        if k in ("D", "F"):
            t = Tok(0, r + n * I + S, tail - S, 0, s.out)
            if static == "cold":
                t.read -= fix
                if k == "D":
                    t.w30 += fix
                else:
                    t.w12 += fix
            return t
        if k == "X":
            return Tok(0, n * I + r + tail, 0, 0, s.out)
        raise KeyError(k)


def static_states(times, ttl_s, refresh=True):
    """요청 시각 목록 → 각 턴이 공통 앞부분을 읽는지(warm)·새로 쓰는지(cold)."""
    out, expires = [], None
    for t in times:
        warm = expires is not None and t < expires
        out.append("warm" if warm else "cold")
        if not warm:
            expires = t + ttl_s
        elif refresh:
            expires = max(expires, t + 1800)   # 읽으면 최소 30분 연장 (12시간 기록도 30분까지만 연장)
    return out
