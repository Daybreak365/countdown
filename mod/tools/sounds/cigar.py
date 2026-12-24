"""시가 소리 합성: 녹음 없이 물리·절차 모델로만 만든다.

모델:
- 부딪힘: 헤르츠 접촉력(닿는 시간 tc 의 반사인^1.5) → 물체의 고유 진동 묶음. 단단할수록 tc 가 짧아 밝다.
  나무 상자·탁자는 결 방향이 다른 얇은 판의 고유 진동을 치수에서 계산하고, 금속·유리는 잰 값 언저리의 목록을 쓴다.
- 마른 잎·재의 바스락: 취성 파괴. 크기는 멱법칙(작은 것이 훨씬 많다), 큰 것 뒤에 여진이 몰리고, 울림은 아주 짧다(Q 2~5).
- 마찰: 거친 면의 돌기가 부딪히는 수천 번의 미세 '딱'. 빠를수록 잦고 크고 밝다. 삐걱은 붙었다 미끄러지는 펄스 열.
- 바람·숨·불꽃: 난류 잡음. 세기는 유속의 제곱 남짓, 가운데 주파수는 유속을 따라 움직인다 (시간에 따라 변하는 필터).
- 되풀이 소리: 모든 것을 한 바퀴 도는 시간축 위에서 만들어 이음매가 처음부터 없다.
크기는 K 가중 125 ms 최댓값으로 맞춘다 (JOBS 의 목표 dB). 실제 크기 차이를 조금 좁혀 담았다.

    python tools/sounds/cigar.py [이름...]            # sounds/cigar/*.ogg (ffmpeg 필요)
    python tools/sounds/cigar.py --check 폴더 [이름...]  # 다시 풀어 재고 스펙트로그램을 그린다
"""
import os
import subprocess
import sys
from multiprocessing import Pool

import numpy as np
from scipy.signal import butter, fftconvolve, sosfilt

from clock import OUT, SR, write_ogg
from fireworks import add_at, filt, limit, pulse, scale_to, tt

DIR = os.path.join(OUT, 'cigar')


# ---------------------------------------------------------------- 도구

def N(sec):
    return int(sec * SR)


def db(x):
    return 10 ** (x / 20)


def wob(rng, n, hz):
    """hz 아래로 흔들리는 값 (표준 편차 1, 처음과 끝이 이어진다)."""
    f = np.fft.rfftfreq(n, 1 / SR)
    x = np.fft.irfft(np.fft.rfft(rng.standard_normal(n)) / np.sqrt(1 + (f / hz) ** 4), n)
    x -= x.mean()
    return x / (x.std() + 1e-12)


def curve(n, pts, smooth=0.012):
    """꺾은선 (시각 s, 값) 을 부드럽게."""
    ts, vs = zip(*pts)
    y = np.interp(tt(n), ts, vs)
    k = max(3, N(smooth))
    w = np.hanning(k + 2)[1:-1]
    return np.convolve(np.pad(y, k, mode='edge'), w / w.sum(), mode='same')[k:-k]


def put(dst, src, i, g=1.0, loop=False):
    if loop:
        np.add.at(dst, (i + np.arange(len(src))) % len(dst), src * g)
    else:
        add_at(dst, src, i, g)


def looped(fn, y):
    """앞에서부터 거르는 필터를 되풀이 소리에: 두 바퀴 돌려 둘째 바퀴만 쓴다."""
    return fn(np.tile(y, 2))[len(y):]


def lp1(y, f):
    return sosfilt(butter(1, f, fs=SR, output='sos'), y)


# ---------------------------------------------------------------- 부딪힘

def hertz(tc):
    k = max(3, int(round(tc * SR)))
    p = np.sin(np.pi * (np.arange(k) + 0.5) / k) ** 1.5
    return p / p.sum()


def knock(rng, y, at, modes, tc, g=1.0, click=0.15, jit=0.015, spread=3.0):
    """at 초에 한 번 부딪힘. modes: [(Hz, 세기, 감쇠 s)]. click: 닿는 순간 물체가 멈칫하며 밀어내는 공기."""
    m = N(min(0.7, 7 * max(d for _, _, d in modes))) + 64
    t = tt(m)
    ir = np.zeros(m)
    for f, a, d in modes:
        f *= 1 + rng.normal(0, jit)
        if f < SR * 0.45:
            ir += a * db(rng.normal(0, spread)) * rng.choice((-1, 1)) * np.sin(2 * np.pi * f * t) * np.exp(-t / d)
    s = fftconvolve(ir, hertz(tc))
    top = np.abs(s).max() + 1e-12
    c = pulse(max(tc / 4, 0.00002), tc / 3)
    s /= top
    add_at(s, c, 0, click)
    add_at(y, s, N(at), g)


def dense(modes, seed, k, lo, hi, level):
    """얇은 금속·유리의 촘촘한 잔 진동을 더한다 (물건마다 고정). 몇 줄만 울리면 전자음처럼 들린다."""
    r = np.random.default_rng(seed)
    fs, ds = [m[0] for m in modes], [m[2] for m in modes]
    return modes + [(f, db(level - r.exponential(5)), np.interp(f, fs, ds) * r.uniform(0.3, 0.9)) for f in np.exp(r.uniform(np.log(lo), np.log(hi), k))]


def clack(rng, y, at, modes, tc, g=1.0, click=0.15, jit=0.006, spread=3.0, touch=3, span=0.003):
    """딱딱한 것끼리는 한 번에 닿지 않고 몇 ms 안에 여러 모서리가 잇달아 닿는다."""
    knock(rng, y, at, modes, tc, g, click, jit, spread)
    for d in rng.uniform(0.0003, span, touch):
        knock(rng, y, at + d, modes, tc * rng.uniform(0.8, 1.6), g * rng.uniform(0.12, 0.5) * (1 - 0.5 * d / span), click, jit, spread + 1.5)


def panel(rng, a, b, h, rho=450.0, el=9e9, et=0.7e9, eta=0.045, fmax=4500, spot=None):
    """a×b×h m 나무판의 고유 진동 (결 방향이 더 뻣뻣하다). eta: 손실 (이음매·손·바닥이 먹는 몫까지)."""
    x, z = spot or (rng.uniform(0.2, 0.45), rng.uniform(0.2, 0.45))
    dl, dt = el * h * h / 12 / rho, et * h * h / 12 / rho
    out = []
    for m in range(1, 14):
        for k in range(1, 14):
            f = np.pi / 2 * np.sqrt(dl * (m / a) ** 4 + dt * (k / b) ** 4 + 1.2 * np.sqrt(dl * dt) * (m * k / a / b) ** 2)
            if f < fmax:
                amp = abs(np.sin(m * np.pi * x) * np.sin(k * np.pi * z)) / np.sqrt(m * k) * min(1, f / 500) ** 0.5
                out.append((f, amp, 1 / (np.pi * f * eta * (1 + f / 3500))))
    return out


# ---------------------------------------------------------------- 바스락 · 마찰

def powers(rng, k, b=1.5, top=14.0):
    """멱법칙 크기: 작은 것이 훨씬 많다."""
    return np.minimum(rng.random(k) ** (-1 / b), top)


def snaps(rng, n, rate, f0=3000, q=(1.5, 4), b=1.5, top=14.0, after=0.35, loop=False):
    """취성 파괴 열. rate: 칸마다 초당 개수. 큰 것일수록 낮고, 뒤에 여진이 따른다."""
    y = np.zeros(n)
    at = np.flatnonzero(rng.random(n) < np.maximum(rate, 0) / SR)
    ev = [(i, s) for i, s in zip(at, powers(rng, len(at), b, top))]
    for i, s in list(ev):
        for _ in range(rng.poisson(after * min(s, 6) ** 0.7)):
            j = i + int(rng.exponential(0.009) * SR) + 20
            if loop or j < n:
                ev.append((j, s * rng.uniform(0.1, 0.6)))
    for i, s in ev:
        f = np.clip(f0 * np.exp(rng.normal(0, 0.42)) * s ** -0.22, 250, 15000)
        m = int(SR * 9 / f) + 40
        t = tt(m)
        c = np.zeros(m)
        for _ in range(int(rng.integers(1, 4))):
            fk = f * rng.uniform(0.6, 2.3)
            c += rng.uniform(0.3, 1) * np.sin(2 * np.pi * fk * t) * np.exp(-t * np.pi * fk / rng.uniform(*q))
        c = np.convolve(c, hertz(min(0.35 / f, 0.0004)))[:m]
        add_at(c, pulse(0.12 / f + 0.00001, 0.00003), 0, 0.7 * np.abs(c).max())
        put(y, c / (np.abs(c).max() + 1e-12), int(i), s * rng.choice((-1, 1)), loop)
    return y


def rub(rng, n, v, density=9000, center=2200, width=1.0, grit=0.8, loop=False):
    """거친 면끼리 문지름: v(0~1 빠르기) 에 따라 돌기 부딪힘이 잦고 크고 밝아진다."""
    v = np.maximum(v, 0)
    hits = rng.poisson(density * v / SR) * np.exp(rng.normal(0, grit, n)) * rng.choice((-1.0, 1.0), n) * v ** 0.7

    def mag(f, k):
        fc = center * (0.55 + 0.45 * k ** 0.5)
        x = np.log2(np.maximum(f, 20) / fc)
        return np.exp(-0.5 * (x / width) ** 2) + 0.05 * np.exp(-0.5 * ((x + 1.5) / 1.2) ** 2)
    return shape(hits, mag, v, 512, loop)


def stick_slip(rng, n, t0, t1, f0, f1, modes, jitter=0.12, drop=0.12):
    """삐걱: 붙었다 툭 미끄러지기를 불규칙하게 되풀이하며 몸체를 울린다."""
    exc = np.zeros(n)
    t = t0
    tone = wob(rng, n, 9)
    while t < t1:
        x = (t - t0) / (t1 - t0)
        f = f0 * (f1 / f0) ** x * (1 + 0.12 * tone[min(n - 1, N(t))])
        if rng.random() > drop:
            exc[min(n - 1, N(t))] += np.sin(np.pi * x) ** 0.6 * np.exp(rng.normal(0, 0.35))
        t += max(0.2, 1 + rng.normal(0, jitter)) / f
    m = N(0.06)
    ir = sum(a * np.sin(2 * np.pi * f * tt(m)) * np.exp(-tt(m) / d) for f, a, d in modes)
    return fftconvolve(fftconvolve(exc, hertz(0.0005)), ir)[:n]


# ---------------------------------------------------------------- 바람

def shape(x, mag, ctl, size=1024, loop=False):
    """시간에 따라 모양이 변하는 필터. mag(f, ctl 값) → 크기."""
    n, hop = len(x), size // 4
    w = np.sqrt(0.5 - 0.5 * np.cos(2 * np.pi * np.arange(size) / size))
    pad = 0 if loop else size
    y = x if loop else np.pad(x, pad)
    c = ctl if loop else np.pad(ctl, pad, mode='edge')
    L = len(y)
    k = np.arange(0, L if loop else L - size, hop)
    idx = (k[:, None] + np.arange(size)[None]) % L
    f = np.fft.rfftfreq(size, 1 / SR)[None]
    M = mag(f, c[(k + size // 2) % L][:, None])
    fr = np.fft.irfft(np.fft.rfft(y[idx] * w, axis=1) * M, size, axis=1) * w / 2
    out = np.zeros(L)
    np.add.at(out, idx, fr)
    return out if loop else out[pad:pad + n]


def jet(f, fp, lo=1.0, hi=1.0):
    """난류 제트 잡음의 완만한 봉우리."""
    x = np.maximum(f, 5) / fp
    return (lo + hi) * x ** lo / (hi + lo * x ** (lo + hi))


def formant(f, fc, bw):
    return fc * bw / np.sqrt((fc * fc - f * f) ** 2 + (f * bw) ** 2)


def wind(rng, n, u, mag, power=2.0, size=1024, rough=0.12, loop=False):
    """유속 u(0~1) 의 난류 잡음. rough: 소용돌이가 만드는 빠른 크기 흔들림."""
    a = np.maximum(u, 0) ** power * np.exp(rough * wob(rng, n, 35) + rough * 0.7 * wob(rng, n, 7))
    return shape(rng.standard_normal(n), mag, np.clip(u, 0.02, 2), size, loop) * a


# ---------------------------------------------------------------- 둘레 (방 안, 바로 앞)

def room(rng, y, wet=-21.0, t60=0.28, cut=5000, loop=False):
    """몸·탁자·벽의 잔반사와 짧은 울림. wet: 바로 온 소리에 견준 전체 에너지."""
    m = N(t60 * 0.9)
    t = tt(m)
    ir = rng.standard_normal(m) * np.exp(-6.9 * t / t60) * np.clip((t - 0.004) / 0.012, 0, 1)
    for _ in range(14):
        ir[N(rng.uniform(0.0015, 0.02))] += rng.normal(0, 1) * 3.0
    ir = filt(filt(ir, 'lowpass', cut, 1), 'highpass', 150, 1)
    ir *= db(wet) / np.sqrt(np.sum(ir ** 2))
    ir[0] += 1

    def go(x):
        return fftconvolve(x, ir)[:len(x)]
    return looped(go, y) if loop else go(y)


# ---------------------------------------------------------------- 가죽 케이스 · 나무 상자

def leather_creak(rng, n, t0, t1, f0, f1):
    k = rng.uniform(0.85, 1.15)
    return stick_slip(rng, n, t0, t1, f0, f1, [(520 * k, 1, 0.004), (980 * k, 0.8, 0.0028), (1750 * k, 0.5, 0.0016), (2900 * k, 0.25, 0.0009)], 0.2, 0.2)


def case_open(rng, i):
    n = N([0.58, 0.68, 0.62][i])
    end = [0.33, 0.43, 0.37][i]
    v = curve(n, [(0, 0), (0.04, 0.5), (end * 0.45, rng.uniform(0.35, 0.6)), (end * 0.8, 1), (end, 0.7), (end + 0.03, 0)], 0.03)
    v *= np.exp(0.2 * wob(rng, n, 12))
    y = rub(rng, n, v, 11000, rng.uniform(1100, 1500), 0.95, 0.7)
    y += scale_to(rub(rng, n, v, 5000, 420, 0.7, 0.5), y, -6)
    c = leather_creak(rng, n, 0.05, end * 0.7, rng.uniform(75, 105), rng.uniform(120, 170))
    y += scale_to(c, y, [-7, -4, -9][i])
    # 뚜껑이 빠지며 안의 공기가 '퐁'
    m = N(0.08)
    t = tt(m)
    f = rng.uniform(330, 430) * (1 + 0.35 * (1 - np.exp(-t / 0.012)))
    pop = np.sin(2 * np.pi * np.cumsum(f) / SR) * np.exp(-t / 0.010) * (1 - np.exp(-t / 0.0012))
    pk = np.abs(y).max()
    add_at(y, pop, N(end), 0.75 * pk)
    u = curve(n, [(0, 0), (end - 0.004, 0), (end + 0.006, 1), (end + 0.05, 0.4), (end + 0.14, 0)], 0.008)
    y += 0.30 * pk * wind(rng, n, u, lambda f, k: jet(f, 700 * k + 200, 1, 1.9), 1.5, 512)
    return room(rng, y)


def case_close(rng, i):
    n = N([0.5, 0.56][i])
    end = [0.27, 0.33][i]
    v = curve(n, [(0, 0), (0.03, 0.8), (end * 0.6, 0.6), (end, 0.35), (end + 0.02, 0)], 0.025) * np.exp(0.2 * wob(rng, n, 12))
    y = rub(rng, n, v, 11000, rng.uniform(1000, 1300), 0.95, 0.7)
    y += scale_to(rub(rng, n, v, 5000, 400, 0.7, 0.5), y, -5)
    y += scale_to(leather_creak(rng, n, end * 0.4, end, 150, rng.uniform(80, 100)), y, -8)
    u = curve(n, [(0, 0), (end * 0.5, 0.3), (end * 0.95, 1), (end + 0.04, 0)], 0.02)        # 눌려 새는 공기
    y += scale_to(wind(rng, n, u, lambda f, k: jet(f, 1100 * k + 300, 1, 1.8), 2, 512), y, -7)
    pk = np.abs(y).max()
    knock(rng, y, end, [(135, 1, 0.014), (290, 0.7, 0.008), (640, 0.35, 0.004), (1250, 0.15, 0.002)], 0.0028, 1.1 * pk, 0.2, 0.05)
    return room(rng, y)


BRASS = dense([(3150, 0.8, 0.007), (4870, 1, 0.006), (7300, 0.7, 0.004), (10100, 0.4, 0.0025)], 11, 14, 1900, 12500, -4)


def cedar(rng):
    lid = panel(rng, 0.25, 0.18, 0.0055, 400, 8e9, 0.55e9, 0.06)
    side = panel(rng, 0.25, 0.075, 0.0065, 400, 8e9, 0.55e9, 0.07)
    return lid + [(f, a * 0.5, d) for f, a, d in side] + [(rng.uniform(205, 235), 0.9, 0.018)]   # 끝은 속 빈 상자의 공기


def box_open(rng, i):
    n = N([0.8, 0.86][i])
    y = np.zeros(n)
    wood = cedar(rng)
    gap = [0.034, 0.047][i]
    clack(rng, y, 0.003, BRASS, 0.00012, 0.55, 0.3)                                       # 걸쇠
    knock(rng, y, 0.003, wood, 0.0009, 0.32, 0.05)
    knock(rng, y, 0.003 + gap, BRASS, 0.0002, 0.30, 0.3, 0.03, 5)
    knock(rng, y, 0.003 + gap, wood, 0.0012, 0.22, 0.05)
    a, b = [(0.16, 0.46), (0.18, 0.56)][i]
    hinge = [(740, 0.7, 0.006), (1320, 1, 0.005), (2150, 0.8, 0.0035), (3400, 0.4, 0.002)]
    c = stick_slip(rng, n, a, b, *[(95, 170), (150, 88)][i], hinge, 0.16, 0.15)
    y += c / np.abs(c).max() * 0.17
    v = curve(n, [(0, 0), (a - 0.03, 0), (a + 0.05, 1), (b, 0.6), (b + 0.05, 0)], 0.04)
    r = rub(rng, n, v, 6000, 900, 0.9)
    y += r / np.abs(r).max() * 0.05
    stop = b + [0.10, 0.09][i]                                                               # 뚜껑이 다 젖혀져 멈춤
    clack(rng, y, stop, wood, 0.0009, 0.5, 0.15, 0.015, 3, 3, 0.006)
    knock(rng, y, stop + 0.045, wood, 0.0028, 0.13, 0.05)
    return room(rng, y, -19)


def box_close(rng, i):
    n = N([0.5, 0.58][i])
    y = np.zeros(n)
    wood = cedar(rng)
    u = curve(n, [(0, 0.2), (0.04, 1), (0.055, 0)], 0.012)                                   # 뚜껑이 밀어내는 공기
    y += 0.05 * wind(rng, n, u, lambda f, k: jet(f, 500 * k + 100), 1.5, 512)
    clack(rng, y, 0.05, wood, 0.00045, 1.0, 0.25, 0.015, 3, 5, 0.007)                          # 판과 판이 여러 군데서 닿는다
    slap = np.exp(-np.maximum(tt(n) - 0.05, 0) / 0.005) * (tt(n) > 0.05)
    y += 0.30 * wind(rng, n, slap, lambda f, k: jet(f, 1500, 1.2, 1.5), 1, 256)
    knock(rng, y, 0.05, [(98, 1, 0.028), (155, 0.7, 0.02)], 0.003, 0.42, 0)
    k = 0.05 + [0.011, 0.019][i]                                                               # 반대쪽 모서리
    clack(rng, y, k, cedar(rng), 0.0004, 0.5, 0.2, 0.015, 3, 3, 0.005)
    knock(rng, y, k + rng.uniform(0.035, 0.05), wood, 0.0016, 0.14, 0.1)
    k = [0.19, 0.24][i]                                                                       # 걸쇠
    clack(rng, y, k, BRASS, 0.00015, 0.20, 0.3)
    knock(rng, y, k, wood, 0.0010, 0.14, 0.05)
    return room(rng, y, -19)


# ---------------------------------------------------------------- 시가 만지기

def leaf(rng, n, v, rate, f0, rustle_db, loop=False, **kw):
    """마른 잎: 부서지는 미세 딱 + 부드러운 스침."""
    s = snaps(rng, n, rate * v, f0, loop=loop, **kw)
    return s + scale_to(rub(rng, n, v, 9000, 2700, 1.05, 0.9, loop), s, rustle_db)


def cigar_take(rng, i):
    n = N([0.42, 0.46, 0.38][i])
    e = [0.33, 0.37, 0.29][i]
    pts = [[(0, 0), (0.05, 0.8), (0.16, 0.5), (e * 0.85, 1), (e, 0)],
           [(0, 0), (0.09, 0.45), (0.2, 0.9), (e * 0.9, 0.7), (e, 0)],
           [(0, 0), (0.03, 1), (0.12, 0.6), (e * 0.9, 0.5), (e, 0)]][i]
    v = curve(n, pts, 0.03) * np.exp(0.25 * wob(rng, n, 18))
    y = leaf(rng, n, v, 130, 2600, 5, top=7)
    y += scale_to(rub(rng, n, v, 7000, 750, 0.8, 0.6), y, -7)                                 # 나무·가죽 통이 받아 울림
    knock(rng, y, e - 0.01, [(310, 1, 0.006), (700, 0.6, 0.004), (1500, 0.3, 0.002)], 0.0016, 0.5 * np.abs(y).max(), 0.1, 0.06)
    return room(rng, y)


def cigar_roll(rng, i):
    n = N([0.5, 0.56, 0.46, 0.54][i])
    pts = [[(0, 0), (0.06, 1), (0.17, 0.35), (0.27, 0.9), (0.42, 0)],
           [(0, 0), (0.1, 0.7), (0.24, 1), (0.36, 0.4), (0.48, 0)],
           [(0, 0), (0.04, 0.9), (0.12, 0.3), (0.2, 0.8), (0.27, 0.3), (0.33, 0.6), (0.4, 0)],
           [(0, 0), (0.12, 1), (0.3, 0.25), (0.38, 0.6), (0.47, 0)]][i]
    v = curve(n, pts, 0.035) * np.exp(0.3 * wob(rng, n, 25))
    y = leaf(rng, n, v, [340, 260, 420, 220][i], [3300, 2900, 3700, 3100][i], -3, b=1.7, top=8, after=0.5)
    y += scale_to(rub(rng, n, v, 5000, 500, 0.8, 0.5), y, -13)
    return room(rng, y, -23)


STEEL = dense([(2650, 0.7, 0.010), (3920, 1, 0.009), (5630, 0.9, 0.007), (7900, 0.6, 0.005), (10800, 0.35, 0.003)], 12, 18, 1500, 13500, -3)


def cutter_open(rng, i):
    n = N([0.36, 0.42][i])
    y = np.zeros(n)
    clack(rng, y, 0.003, STEEL, 0.00012, 0.6, 0.3)
    knock(rng, y, 0.003, [(480, 1, 0.006), (1050, 0.8, 0.004)], 0.0007, 0.35, 0.05)
    e = [0.10, 0.15][i]
    v = curve(n, [(0, 0), (0.012, 0), (0.03, 1), (e, 0.8), (e + 0.008, 0)], 0.01)
    s = rub(rng, n, v, 12000, 4600, 0.75, 0.8)
    y += s / np.abs(s).max() * 0.17
    clack(rng, y, e, STEEL, 0.00016, 0.8, 0.3)                                               # 용수철이 끝까지 밀어 멈춤
    knock(rng, y, e, [(430, 1, 0.007), (900, 0.8, 0.005)], 0.0008, 0.5, 0.05)
    knock(rng, y, e + rng.uniform(0.014, 0.02), STEEL, 0.0002, 0.22, 0.3, 0.02, 5)
    m = N(0.12)                                                                                 # 용수철 떨림
    t = tt(m)
    f = rng.uniform(1250, 1500)
    add_at(y, np.sin(2 * np.pi * f * t + 2.2 * np.sin(2 * np.pi * 61 * t)) * np.exp(-t / 0.022) * np.clip(t / 0.002, 0, 1), N(e), 0.05)
    return room(rng, y)


def cut(rng, i):
    n = N([0.30, 0.34, 0.27][i])
    a, b = [(0.055, 0.125), (0.075, 0.165), (0.045, 0.10)][i]                                 # 잎에 닿음, 다 자름
    v = curve(n, [(0, 0), (0.012, 1), (a, 0.9), (b, 0.6), (b + 0.006, 0)], 0.01)
    y = rub(rng, n, v, 14000, rng.uniform(4800, 5800), 0.7, 0.7)                               # 강철 날이 미끄러짐
    y *= 0.16 / np.abs(y).max()
    c = curve(n, [(0, 0), (a, 0), (a + 0.012, 1), ((a + b) / 2, 0.75), (b - 0.01, 1), (b + 0.004, 0)], 0.006)
    crunch = snaps(rng, n, 1500 * c, rng.uniform(2300, 2900), (1.2, 3), 1.6, 6, 0.4)
    crunch += scale_to(rub(rng, n, c, 14000, 850, 0.8, 0.9), crunch, -3)                       # 속잎 뭉치가 눌려 갈라짐
    y += crunch * 0.62 / np.abs(crunch).max()
    clack(rng, y, b, STEEL, 0.00014, 0.75, 0.25)
    knock(rng, y, b, [(390, 1, 0.007), (820, 0.9, 0.005), (1500, 0.5, 0.003)], 0.0009, 0.6, 0.05)
    knock(rng, y, b + rng.uniform(0.012, 0.022), STEEL, 0.0002, 0.2, 0.25, 0.02, 5)
    return room(rng, y)


def cap_drop(rng, i):
    n = N(0.32)
    y = np.zeros(n)
    table = panel(rng, 0.5, 0.35, 0.018, 600, 1e10, 0.9e9, 0.06, 3500)
    t, gap, g = 0.004, [0.062, 0.048, 0.075][i], 1.0
    for _ in range([3, 4, 3][i]):
        knock(rng, y, t, [(1500, 0.8, 0.0012), (2700, 1, 0.0009), (4400, 0.5, 0.0006)], rng.uniform(0.00025, 0.0005), g, 0.3, 0.12)
        knock(rng, y, t, table, 0.0008, 0.35 * g, 0)
        t += gap * rng.uniform(0.85, 1.1)
        gap *= rng.uniform(0.42, 0.6)
        g *= rng.uniform(0.35, 0.55)
    v = curve(n, [(0, 0), (t, 0), (t + 0.015, 1), (t + 0.05, 0)], 0.01)                       # 살짝 굴러 멈춤
    y += 0.025 * snaps(rng, n, 300 * v, 2600, top=4)
    return room(rng, y)


def band_tear(rng, i):
    n = N([0.6, 0.66][i])
    e = [0.40, 0.46][i]
    v = curve(n, [[(0, 0), (0.03, 0.5), (0.12, 0.35), (0.2, 0.9), (0.27, 0.5), (e, 1), (e + 0.008, 0)],
                  [(0, 0), (0.05, 0.8), (0.15, 0.3), (0.26, 0.4), (0.33, 1), (e, 0.8), (e + 0.008, 0)]][i], 0.02)
    v *= np.exp(0.3 * wob(rng, n, 20))
    # 풀이 붙었다 떨어지기를 되풀이하고, 종이가 받아 울린다
    y = snaps(rng, n, 900 * v, 2500, (1.5, 4), 1.9, 5, 0.3)
    y += scale_to(rub(rng, n, v, 14000, 3000, 0.95, 0.8), y, 0)
    y += scale_to(rub(rng, n, v, 9000, 700, 0.6, 0.6), y, -9)
    pk = np.abs(y).max()
    for d, g in ((0, 0.9), (rng.uniform(0.05, 0.07), 0.35), (rng.uniform(0.10, 0.13), 0.16)):   # 떨어진 띠가 팔락
        knock(rng, y, e + d, [(620, 0.8, 0.003), (1300, 1, 0.002), (2500, 0.8, 0.0013), (4300, 0.4, 0.0008)], 0.0006, g * pk, 0.2, 0.1)
    v2 = curve(n, [(0, 0), (e, 0), (e + 0.03, 0.5), (e + 0.1, 0.25), (e + 0.17, 0)], 0.02)
    r = rub(rng, n, v2, 6000, 2400, 1.0)
    y += r / np.abs(r).max() * 0.18 * pk
    return room(rng, y)


# ---------------------------------------------------------------- 라이터

# 놋쇠 뚜껑: 작은 상자라 높고, 모서리마다 조금 다른 두 음이 겹쳐 가늘게 맥놀이한다
LID = dense([(3380, 0.75, 0.034), (3425, 0.45, 0.030), (4960, 1.0, 0.040), (5035, 0.55, 0.034), (6720, 0.75, 0.027), (8350, 0.6, 0.021),
       (8440, 0.35, 0.019), (10650, 0.4, 0.014), (13100, 0.22, 0.009), (15400, 0.12, 0.006)], 13, 26, 2100, 16500, -5)
CASE = [(1180, 0.6, 0.007), (1720, 1, 0.009), (2390, 0.9, 0.008), (3100, 0.5, 0.007)]          # 속이 찬 몸통


def damp(modes, k):
    return [(f, a, d * k) for f, a, d in modes]


def lighter_open(rng, i):
    n = N(0.36)
    y = np.zeros(n)
    gap = [0.046, 0.061, 0.038][i]
    t0 = 0.003
    clack(rng, y, t0, damp(LID, 0.45), 0.00009, 0.50, 0.25, 0.006, 4)                         # 캠 용수철이 넘어가며 '칫'
    knock(rng, y, t0, CASE, 0.0004, 0.30, 0.05)
    v = curve(n, [(0, 0), (t0 + 0.004, 0.6), (t0 + gap - 0.004, 1), (t0 + gap, 0)], 0.006)
    s = rub(rng, n, v, 9000, 5200, 0.7)
    y += s / np.abs(s).max() * 0.05
    clack(rng, y, t0 + gap, LID, 0.00007, 1.0, 0.2, 0.006, 3)                                 # 뚜껑이 끝까지 젖혀져 '챙'
    knock(rng, y, t0 + gap, CASE, 0.0003, 0.35, 0.05)
    k = t0 + gap + [0.021, 0.027, 0.018][i]
    knock(rng, y, k, LID, 0.0001, [0.30, 0.22, 0.36][i], 0.2, 0.006, 4)
    knock(rng, y, k + rng.uniform(0.010, 0.016), LID, 0.00012, 0.10, 0.2, 0.006, 4)
    return room(rng, y, -22, 0.25, 9000)


def lighter_close(rng, i):
    n = N(0.27)
    y = np.zeros(n)
    t0 = [0.012, 0.018, 0.009][i]
    knock(rng, y, 0.002, damp(LID, 0.25), 0.00015, 0.10, 0.2, 0.006, 4)                       # 캠이 넘어감
    clack(rng, y, t0, CASE + [(640, 0.8, 0.008), (880, 0.6, 0.006)], 0.00022, 1.0, 0.15, 0.012)
    knock(rng, y, t0, damp(LID, [0.36, 0.30, 0.42][i]), 0.00012, 0.42, 0.1, 0.006)
    knock(rng, y, t0, [(290, 1, 0.009), (430, 0.6, 0.006)], 0.0012, 0.40, 0)                   # 손안의 묵직함
    knock(rng, y, t0 + rng.uniform(0.005, 0.009), damp(LID, 0.3) + CASE, 0.00015, 0.35, 0.1, 0.006, 4)
    knock(rng, y, t0 + rng.uniform(0.018, 0.026), CASE, 0.0003, 0.09, 0.1)
    return room(rng, y, -22, 0.25, 8000)


def lighter_strike(rng, i):
    n = N([0.18, 0.20, 0.17, 0.19][i])
    e = [0.085, 0.105, 0.070, 0.095][i]
    w = curve(n, [(0, 0.1), (0.015, 0.7), (e * 0.7, 1), (e, 0.75), (e + 0.012, 0)], 0.008)     # 바퀴 빠르기
    w *= np.exp(0.12 * wob(rng, n, 40))
    # 톱니마다 부싯돌을 긁는다: 이가 고르지 않아 음으로 들리지 않는다
    ph = np.cumsum(w) / SR * rng.uniform(430, 520)
    y = np.zeros(n)
    last = 0
    teeth = np.exp(rng.normal(0, 0.45, 400))
    grit = [(2600, 0.45, 0.0009), (3900, 1, 0.0008), (5900, 1, 0.0006), (8600, 0.7, 0.0004)]
    for j in range(n):
        if ph[j] - last > 1:
            last = int(ph[j])
            at = j / SR + rng.normal(0, 0.00035)
            if at > 0:
                knock(rng, y, at, grit, rng.uniform(0.00006, 0.00014), teeth[last % 400] * w[j], 0.35, 0.12, 5)
    r = snaps(rng, n, 5000 * w, 5200, (1.2, 2.5), 2.2, 5, 0)                                   # 떨어져 나가는 쇳가루
    y += scale_to(r, y, -2)
    y += scale_to(rub(rng, n, w, 16000, 1700, 0.7, 0.8), y, -13)
    pk = np.abs(y).max()
    knock(rng, y, e + 0.004, [(1650, 1, 0.004), (2700, 0.7, 0.004), (4300, 0.4, 0.003)], 0.0004, 0.30 * pk, 0.1)   # 엄지가 떨어짐
    t = tt(n)
    glow = np.where(t > e * 0.3, np.exp(-np.maximum(t - e * 0.8, 0) / 0.022), 0) * np.clip((t - e * 0.3) / 0.02, 0, 1)
    s = snaps(rng, n, 1400 * glow, 7000, (1, 2), 1.8, 5, 0) * np.sqrt(glow)                    # 불티가 타며 톡톡
    y += s / (np.abs(s).max() + 1e-9) * 0.16 * pk
    return room(rng, y, -23)


def flame_mag(f, k):
    return jet(f, 230 + 200 * k, 1.2, 1.55) + 0.010 * jet(f, 3800, 1, 1.2)


def lighter_ignite(rng, i):
    n = N([0.42, 0.48, 0.38][i])
    a = [0.022, 0.030, 0.016][i]
    d = [0.055, 0.075, 0.045][i]
    t = tt(n)
    u = np.clip(t / a, 0, 1) ** 1.5 * (0.18 + 0.82 * np.exp(-np.maximum(t - a, 0) / d))
    u *= curve(n, [(0, 1), (n / SR - 0.2, 1), (n / SR - 0.02, 0)], 0.03)
    # 고인 가스가 한꺼번에 타며 부풂: 낮은 '훕' + 끝에 작은 펄럭임
    y = wind(rng, n, u, lambda f, k: jet(f, 230 + 420 * k, 1.1, 1.6), 1.3, 512, 0.18)
    pk = np.abs(y).max()
    p = pulse(rng.uniform(0.0016, 0.0024), 0.004)
    add_at(y, p, N(a * 0.4), 0.8 * pk)
    y += scale_to(wind(rng, n, u, lambda f, k: jet(f, 3600, 1, 1.4), 1.0, 512, 0.2), y, -19)   # 새어 나오는 가스
    flap = np.exp(-((t - a - d * 1.5) / 0.018) ** 2) * wind(rng, n, np.ones(n), flame_mag, 1, 512)
    y += flap / np.abs(flap).max() * 0.2 * pk
    return room(rng, y)


def flame_loop(rng, i):
    n = 3072 * 43                                                                              # 3.0 s
    # 작은 불꽃은 1초에 열 번 남짓 불규칙하게 일렁인다
    ph = 2 * np.pi * (31 * np.arange(n) / n) + 0.9 * wob(rng, n, 2.5)
    u = np.clip(0.75 + 0.10 * np.sin(ph) * np.exp(0.4 * wob(rng, n, 1.5)) + 0.09 * wob(rng, n, 5), 0.3, 1.4)
    y = wind(rng, n, u, flame_mag, 1.6, 1024, 0.13, True)
    gas = wind(rng, n, np.ones(n), lambda f, k: jet(f, 5200, 1.4, 1.2), 1, 1024, 0.05, True)
    y += scale_to(gas, y, -17)
    pops = snaps(rng, n, np.full(n, 1.2), 1500, (1, 2), 1.8, 3, 0, True)
    y += pops / np.abs(pops).max() * 0.35 * np.abs(y).max()
    return room(rng, y, -24, loop=True)


# ---------------------------------------------------------------- 토치

def torch_mag(f, k):
    """세 갈래 센 불꽃: 노즐에서 뿜는 치익 + 타며 도는 낮은 으르렁."""
    return (0.55 * jet(f, 4000 * k ** 0.8, 1.1, 1.15) + 0.40 * jet(f, 2100 * k ** 0.8, 1.2, 1.1) + 0.75 * jet(f, 420 * k ** 0.6, 1.2, 1.1))


def torch_ignite(rng, i):
    n = N([0.62, 0.70][i])
    y = np.zeros(n)
    t1 = [0.026, 0.038][i]
    plastic = [(890, 0.7, 0.004), (1650, 1, 0.0035), (2900, 0.8, 0.0025), (4700, 0.4, 0.0015)]
    knock(rng, y, 0.003, plastic, 0.0005, 0.22, 0.1)                                         # 단추 눌림
    knock(rng, y, t1, plastic + damp(STEEL, 0.5), 0.00012, 0.85, 0.3)                          # 압전 망치 '딱'
    add_at(y, pulse(0.00003, 0.00002), N(t1 + 0.0006), 0.35)                                 # 전기 불꽃
    t = tt(n) - t1 - 0.004
    on = np.clip(t / 0.018, 0, 1) ** 1.4
    u = on * (1 + 0.45 * np.exp(-np.maximum(t, 0) / 0.05))
    u *= np.where(t > 0, 1, 0)
    j = wind(rng, n, u, torch_mag, 1.5, 256, 0.1) * curve(n, [(0, 1), (n / SR - 0.22, 1), (n / SR - 0.01, 0)], 0.03)
    y += j / np.sqrt(np.mean(j[N(0.2):N(0.35)] ** 2)) * 0.085
    add_at(y, pulse(0.0013, 0.0012), N(t1 + 0.012), 0.42)                                    # 불붙는 '퍽'
    return room(rng, y)


def torch_loop(rng, i):
    n = 1024 * 108                                                                             # 2.5 s
    u = np.clip(1 + 0.035 * wob(rng, n, 4) + 0.02 * wob(rng, n, 18), 0.7, 1.3)
    y = wind(rng, n, u, torch_mag, 2.0, 1024, 0.05, True)
    low = wind(rng, n, np.ones(n), lambda f, k: jet(f, 260, 1.5, 1.6), 1, 1024, 0.28, True)      # 불길이 도는 으르렁
    return room(rng, y + scale_to(low, y, -9), -24, loop=True)


def torch_off(rng, i):
    n = N(0.4)
    t = tt(n)
    u = np.clip(t / 0.004, 0, 1) * np.where(t < 0.03, 1, np.exp(-(t - 0.03) / 0.045))
    y = wind(rng, n, u, torch_mag, 1.6, 256, 0.1)
    y *= curve(n, [(0, 1), (0.28, 1), (0.39, 0)], 0.02)
    pk = np.abs(y).max()
    add_at(y, pulse(0.0015, 0.0025), N(0.034), 0.8 * pk)                                     # 불이 꺼지며 '풉'
    knock(rng, y, 0.028, [(890, 0.7, 0.004), (1650, 1, 0.0035), (2900, 0.6, 0.002)], 0.0004, 1.1 * pk, 0.1)
    return room(rng, y)


# ---------------------------------------------------------------- 타는 소리

def burn_loop(rng, i):
    n = 1024 * 258                                                                             # 6.0 s
    lull = np.exp(0.75 * wob(rng, n, 1.2) + 0.35 * wob(rng, n, 5))
    fine = snaps(rng, n, 27 * lull, 5200, (1.2, 3), 2.0, 5, 0.3, True)
    big = snaps(rng, n, 3.6 * lull, 2700, (1.5, 4), 1.5, 7, 1.2, True)
    y = 0.55 * fine + big
    y = looped(lambda x: limit(x, 7), y)
    u = np.clip(0.85 + 0.07 * wob(rng, n, 1.0) + 0.04 * wob(rng, n, 9), 0.4, 1.3)
    a = wind(rng, n, u, lambda f, k: jet(f, 1500 * k, 0.8, 0.8), 2, 1024, 0.08, True)
    return room(rng, y + scale_to(a, y, -7), -21, loop=True)


def burn_idle(rng, i):
    n = N([0.42, 0.62, 0.8, 0.36][i])
    y = np.zeros(n)
    k = [2, 3, 4, 1][i]
    for j, t in enumerate(np.sort(rng.uniform(0.0, n / SR - 0.2, k))):
        t = 0.004 if j == 0 else t
        r = np.zeros(n)
        r[N(t):N(t) + N(0.02)] = 1
        c = snaps(rng, n, r * [90, 60, 80, 170][i], 3300, (1.5, 4), 1.6, 5, 0.8)
        put(c, pulse(0.00006, 0.00004), N(t), 2.0)
        y += c / np.abs(c).max() * db(rng.uniform(-9, 0))
    return room(rng, y, -20)


# ---------------------------------------------------------------- 숨

def inhale(rng, i):
    dur = [1.6, 1.75, 1.5][i]
    n = N(dur)
    pts = [[(0, 0), (0.05, 0.1), (0.35, 0.85), (0.9, 1), (1.2, 0.8), (1.5, 0.1), (1.6, 0)],
           [(0, 0), (0.05, 0.08), (0.5, 0.7), (1.1, 1), (1.4, 0.75), (1.65, 0.1), (1.75, 0)],
           [(0, 0), (0.04, 0.15), (0.25, 1), (0.8, 0.85), (1.15, 0.7), (1.4, 0.1), (1.5, 0)]][i]
    u = curve(n, pts, 0.12) * np.exp(0.035 * wob(rng, n, 6))
    k0 = rng.uniform(0.94, 1.06)

    def mag(f, k):
        # 빽빽한 속잎 사이를 비집고 오는 바람(완만한 잡음)에 시가 길이의 옅은 울림, 오므린 입안의 울림
        s = jet(f, 2300 * k0 * (0.45 + 0.55 * k), 0.9, 1.15)
        tube = 1 + 0.16 * np.cos(2 * np.pi * f / (1240 * k0)) * np.exp(-f / 3500)
        mouth = 0.55 + 0.9 * formant(f, 620 * k0 + 120 * k, 260) + 0.6 * formant(f, 1550 * k0 + 250 * k, 420)
        return s * tube * mouth / (1 + (f / 6000) ** 1.8)
    y = wind(rng, n, u, mag, 1.8, 1024, 0.10)
    pk = np.abs(y).max()
    knock(rng, y, 0.012, [(480, 1, 0.004), (1100, 0.6, 0.002)], 0.002, 0.28 * pk, 0.1, 0.08)     # 입술이 닿음
    knock(rng, y, dur - 0.16, [(420, 1, 0.005), (900, 0.5, 0.002)], 0.003, 0.14 * pk, 0.05, 0.08)
    return room(rng, y, -24)


def breath(rng, n, u, k0, glide):
    """둥글게 오므린 입술로 내쉼: 입안 울림(천천히 움직인다)을 지난 숨 + 입술 앞 난류."""
    g = np.interp(np.arange(n), [0, n], [0, 1])

    def mag(f, c):
        k, x = c.real, c.imag
        f1 = k0 * (430 + glide[0] * x)
        f2 = k0 * (980 + glide[1] * x)
        tract = 1.0 * formant(f, f1, 210) + 0.75 * formant(f, f2, 300) + 0.30 * formant(f, k0 * 2450, 480) + 0.16 * formant(f, k0 * 3500, 700)
        src = 1 / (1 + (f / (1500 * k ** 0.6 + 300)) ** 1.2)
        lips = 0.13 * jet(f, 2200 * k ** 0.8 + 200, 1, 1.4)
        return ((tract + 0.06) * src * (f / (f + 160)) + lips) / (1 + (f / 4200) ** 1.6)
    a = np.maximum(u, 0) ** 1.8 * np.exp(0.10 * wob(rng, n, 32) + 0.08 * wob(rng, n, 5))
    return shape(rng.standard_normal(n), mag, np.clip(u, 0.03, 2) + 1j * g, 1024) * a


def exhale(rng, i):
    dur = [2.2, 2.45, 2.05, 2.3][i]
    n = N(dur)
    pts = [[(0, 0), (0.22, 0.75), (0.6, 1), (1.2, 0.78), (1.75, 0.42), (2.1, 0.08), (2.2, 0)],
           [(0, 0), (0.35, 0.6), (0.9, 1), (1.5, 0.8), (2.0, 0.4), (2.35, 0.07), (2.45, 0)],
           [(0, 0), (0.15, 0.9), (0.4, 1), (0.95, 0.7), (1.5, 0.45), (1.95, 0.08), (2.05, 0)],
           [(0, 0), (0.25, 0.8), (0.7, 0.9), (1.15, 1), (1.7, 0.55), (2.2, 0.06), (2.3, 0)]][i]
    u = curve(n, pts, 0.16) * np.exp(0.04 * wob(rng, n, 3))
    y = breath(rng, n, u, rng.uniform(0.93, 1.07), [(-60, 180), (50, -160), (-30, -120), (40, 220)][i])
    return room(rng, y, -23)


def exhale_short(rng, i):
    dur = [0.9, 0.98][i]
    n = N(dur)
    u = curve(n, [[(0, 0), (0.1, 0.95), (0.25, 1), (0.55, 0.5), (0.82, 0.05), (0.9, 0)],
                  [(0, 0), (0.17, 0.8), (0.35, 1), (0.65, 0.5), (0.9, 0.05), (0.98, 0)]][i], 0.08)
    return room(rng, breath(rng, n, u, rng.uniform(0.95, 1.08), [(-50, 150), (60, -120)][i]), -23)


def lip_part(rng, i):
    n = N([0.16, 0.19, 0.14][i])
    y = np.zeros(n)
    # 마른 입술이 떨어지며 입안이 열린다: 울림이 짧게 올라가는 아주 작은 '프'
    for t0, g in [[(0.006, 1)], [(0.006, 0.55), (0.031, 1)], [(0.005, 1), (0.019, 0.4)]][i]:
        m = N(0.04)
        t = tt(m)
        f = rng.uniform(520, 680) * (1 + rng.uniform(0.5, 0.9) * (1 - np.exp(-t / 0.006)))
        s = np.sin(2 * np.pi * np.cumsum(f) / SR) * np.exp(-t / 0.0045) * (1 - np.exp(-t / 0.0007))
        s += 0.35 * np.sin(2 * np.pi * np.cumsum(f * 2.6) / SR) * np.exp(-t / 0.0022) * (1 - np.exp(-t / 0.0005))
        add_at(y, s, N(t0), g)
    u = curve(n, [(0, 0), (0.012, 0.3), (0.045, 1), (n / SR - 0.03, 0.1), (n / SR, 0)], 0.02)
    a = wind(rng, n, u, lambda f, k: jet(f, 1100, 1, 1.1), 1.4, 512)
    y += a / np.abs(a).max() * 0.22
    return room(rng, y, -24)


# ---------------------------------------------------------------- 재 · 재떨이

def ash_tap(rng, i):
    n = N(0.24)
    y = np.zeros(n)
    k = rng.uniform(0.88, 1.14)
    body = [(185 * k, 0.9, 0.009), (340 * k, 1, 0.006), (610 * k, 0.9, 0.0035), (1150 * k, 0.65, 0.0018), (2100 * k, 0.4, 0.001)]
    tc = [0.0016, 0.0021, 0.0013, 0.0018][i]
    knock(rng, y, 0.004, body, tc, 1, 0.15, 0.03)                                               # 살이 두꺼운 손끝이라 무디다
    gap = [0.052, 0, 0.041, 0.066][i]
    if gap:
        knock(rng, y, 0.004 + gap, body, tc * 1.2, [0.18, 0, 0.3, 0.12][i], 0.1, 0.05)
    v = curve(n, [(0, 0.3), (0.005, 1), (0.03, 0.35), (0.09, 0)], 0.006)
    s = snaps(rng, n, 260 * v, 3000, top=5)                                                     # 겉잎이 살짝 바스락
    y += s / (np.abs(s).max() + 1e-9) * rng.uniform(0.05, 0.09)
    r = rub(rng, n, v, 14000, 1500, 0.9)                                                       # 살갗이 스침
    y += r / np.abs(r).max() * 0.16
    return room(rng, y, -22)


def ash_break(rng, i):
    n = N([0.3, 0.36, 0.26][i])
    t0 = [0.004, 0.03, 0.004][i]
    v = curve(n, [[(0, 1), (0.03, 0.7), (0.1, 0.25), (0.22, 0)],
                  [(0, 0.15), (0.03, 1), (0.08, 0.5), (0.16, 0.4), (0.3, 0)],
                  [(0, 1), (0.05, 0.9), (0.09, 0.2), (0.18, 0)]][i], 0.01)
    y = snaps(rng, n, [420, 330, 520][i] * v, 2700, (1, 2.2), 1.8, 4, 0.5)                    # 여린 재 알갱이
    pk = np.abs(y).max()
    knock(rng, y, t0, [(900, 0.7, 0.0018), (1700, 1, 0.0013), (3100, 0.7, 0.0008)], 0.0004, 1.5 * pk, 0.25, 0.1)   # 기둥이 똑
    y += scale_to(rub(rng, n, v, 12000, 1500, 1.0, 0.9), y, -5)                              # 부슬부슬
    return room(rng, lp1(y, 7000), -22)


CRYSTAL = dense([(1320, 0.5, 0.030), (2480, 1, 0.036), (2530, 0.4, 0.03), (3910, 0.8, 0.026), (5480, 0.55, 0.018), (7650, 0.3, 0.011), (9900, 0.15, 0.007)], 14, 14, 1500, 10500, -7)


def ash_fall(rng, n, glass, count, soft):
    """재 덩이: 부드러운 '푹' + 흩어지는 알갱이."""
    y = np.zeros(n)
    knock(rng, y, 0.004, [(150 * soft, 0.9, 0.007), (320 * soft, 1, 0.005), (680 * soft, 0.45, 0.003)], 0.0042, 1.0, 0.1, 0.06)
    t = tt(n)
    u = np.clip(t / 0.006, 0, 1) * np.exp(-t / 0.032)
    p = wind(rng, n, u, lambda f, k: jet(f, 650 * soft, 1, 1.05), 1, 256, 0.15)
    y += p / np.abs(p).max() * 0.55
    for a in 0.006 + rng.gamma(1.5, 0.03, count):
        if a < n / SR - 0.06:
            g = 0.09 * powers(rng, 1, 1.8, 4)[0]
            knock(rng, y, a, [(2300, 0.8, 0.0012), (3900, 1, 0.0008), (6200, 0.5, 0.0005)], 0.0002, g, 0.2, 0.15)
            if glass:
                knock(rng, y, a, damp(CRYSTAL, 0.25), 0.0002, g * 0.5, 0, 0.004, 5)
    return y


def ash_land(rng, i):
    y = ash_fall(rng, N([0.26, 0.3, 0.24][i]), True, [9, 14, 6][i], [1.0, 0.85, 1.2][i])
    return room(rng, lp1(y, 8000), -22)


def ash_floor(rng, i):
    y = ash_fall(rng, N([0.24, 0.28][i]), False, [7, 12][i], [0.95, 0.8][i])
    return room(rng, lp1(y, 5000), -20)


def put_down(rng, i):
    n = N([0.3, 0.34, 0.28][i])
    y = np.zeros(n)
    k = rng.uniform(0.9, 1.12)
    body = [(290 * k, 0.9, 0.007), (560 * k, 1, 0.005), (1080 * k, 0.9, 0.003), (1900 * k, 0.6, 0.0016), (3100 * k, 0.3, 0.001)]
    t = 0.004
    for d, g in zip([0, [0.058, 0.082, 0.047][i], rng.uniform(0.024, 0.036)], [1, [0.42, 0.55, 0.3][i], 0.12]):
        t += d
        knock(rng, y, t, body, rng.uniform(0.0006, 0.0010), g, 0.2, 0.04)
        knock(rng, y, t, damp(CRYSTAL, 0.4), 0.0005, 0.16 * g, 0, 0.004, 4)                   # 유리가 옅게 받는다
    v = curve(n, [(0, 0), (0.01, 0.8), (0.07, 0.4), (t + 0.05, 0)], 0.02)
    s = leaf(rng, n, v, 160, 2800, 2, top=4)
    y += s / np.abs(s).max() * 0.12
    return room(rng, y, -21)


def ashtray_place(rng, i):
    n = N([0.5, 0.58][i])
    y = np.zeros(n)
    table = panel(rng, 0.95, 0.55, 0.022, 620, 1.1e10, 1.0e9, 0.085, 3500)
    gap = [0.030, 0.049][i]
    for t, g, tc in ((0.004, 0.55, 0.0008), (0.004 + gap, 1.0, 0.0011), (0.004 + gap * 1.55, 0.22, 0.0009)):   # 모서리 먼저, 이어 바닥 전체
        knock(rng, y, t, table, tc, g, 0.08)
        knock(rng, y, t, [(82, 1, 0.03), (128, 0.8, 0.022), (190, 0.5, 0.016)], 0.0035, 0.7 * g, 0)
        clack(rng, y, t, damp(CRYSTAL, 0.8 if t < 0.01 else 0.5), 0.00024, 0.60 * g, 0.1, 0.004)
    v = curve(n, [(0, 0), (gap, 0), (gap + 0.02, 1), (gap + [0.07, 0.11][i], 0)], 0.015)
    r = rub(rng, n, v, 8000, 1100, 0.9)
    y += r / np.abs(r).max() * 0.06
    return room(rng, y, -19)


def stub_out(rng, i):
    n = N([1.1, 1.2, 1.05][i])
    t = tt(n)
    press = [[(0.02, 1), (0.36, 0.7), (0.62, 0.55)], [(0.03, 0.8), (0.27, 0.9), (0.5, 0.6), (0.74, 0.45)], [(0.02, 1), (0.42, 0.85)]][i]
    v = np.zeros(n)
    for a, g in press:                                                                          # 누르고 비틀 때마다
        w = rng.uniform(0.15, 0.22)
        v += g * curve(n, [(0, 0), (a, 0), (a + 0.025, 1), (a + w * 0.6, 0.55), (a + w, 0)], 0.018)
    v *= np.exp(0.3 * wob(rng, n, 22))
    y = snaps(rng, n, 700 * v, 2300, (1.2, 3.2), 1.6, 8, 0.5)                                # 잎이 뭉개지고
    y += scale_to(rub(rng, n, v, 12000, 1100, 1.0, 1.0), y, 0)                                # 재가 바닥에 갈리고
    pk = np.abs(y).max()
    g2 = snaps(rng, n, 160 * v, 5000, (3, 8), 1.8, 4, 0)                                        # 굵은 알갱이가 유리를 긁고
    y += g2 / (np.abs(g2).max() + 1e-9) * 0.22 * pk
    for a, g in press:
        knock(rng, y, a + 0.012, [(210, 0.8, 0.009), (390, 1, 0.006), (820, 0.7, 0.004)], 0.003, 0.42 * g * pk, 0.05, 0.08)
    h = np.clip((t - 0.03) / 0.05, 0, 1) * np.exp(-t / [0.33, 0.4, 0.28][i]) * np.clip((n / SR - t) / 0.2, 0, 1)
    s = wind(rng, n, h, lambda f, k: jet(f, 5200 * (0.6 + 0.4 * k), 1.3, 1.1), 1, 512, 0.2)     # 불씨가 숨 막혀 쉬익
    y += scale_to(s, y, -9)
    f = snaps(rng, n, 60 * h, 3500, top=5)
    y += f / (np.abs(f).max() + 1e-9) * 0.25 * pk
    return room(rng, limit(y, 6), -21)


def extinguish_wet(rng, i):
    n = N([0.85, 1.0][i])
    t = tt(n)
    tau = [0.15, 0.20][i]
    h = np.clip(t / 0.010, 0, 1) * (np.exp(-t / tau) + 0.25 * np.exp(-t / (tau * 2.2))) / 1.25
    if i:
        h += 0.55 * np.clip((t - 0.13) / 0.012, 0, 1) * np.exp(-np.maximum(t - 0.13, 0) / 0.1)   # 한 번 더 닿음
    h *= np.clip((n / SR - t) / 0.2, 0, 1)
    # 물이 순식간에 끓어 김이 터져 나온다: 셀수록 밝다
    y = wind(rng, n, h, lambda f, k: jet(f, 1900 + 3400 * k ** 0.5, 1.2, 1.35), 1, 256, 0.22)
    y += scale_to(snaps(rng, n, 2600 * h, 5500, (1, 2.5), 2.0, 5, 0) * np.sqrt(h), y, -5)        # 터지는 김방울
    pk = np.abs(y).max()
    for a in rng.gamma(1.4, tau * 0.8, [9, 14][i]):                                               # 물속 거품 (반지름이 작을수록 높다)
        if a < n / SR - 0.1:
            m = N(0.03)
            f = 3.26 / rng.uniform(0.0009, 0.0028)
            tb = tt(m)
            b = np.sin(2 * np.pi * f * tb * (1 + 1.2 * tb / 0.03 * 0.15)) * np.exp(-tb * f / 12) * np.clip(tb / 0.0006, 0, 1)
            add_at(y, b, N(a), pk * rng.uniform(0.05, 0.16))
    knock(rng, y, 0.004, [(260, 1, 0.008), (540, 0.6, 0.005)], 0.003, 0.35 * pk, 0.1)
    return room(rng, y, -22)


def cloth_move(rng, i):
    n = N([0.42, 0.48, 0.38, 0.45][i])
    pts = [[(0, 0), (0.12, 1), (0.22, 0.5), (0.36, 0)],
           [(0, 0), (0.08, 0.6), (0.18, 0.3), (0.29, 1), (0.43, 0)],
           [(0, 0), (0.07, 1), (0.2, 0.45), (0.33, 0)],
           [(0, 0), (0.18, 0.8), (0.27, 0.9), (0.4, 0)]][i]
    v = curve(n, pts, 0.07) * np.exp(0.22 * wob(rng, n, 14))
    y = rub(rng, n, v, 16000, [1500, 1250, 1750, 1350][i], 1.1, 0.5)
    y += scale_to(rub(rng, n, v, 9000, 380, 0.7, 0.4), y, -6)
    folds = snaps(rng, n, 22 * v, 900, (1, 2), 2, 3, 0)                                        # 주름이 접힘
    y += folds / (np.abs(folds).max() + 1e-9) * 0.08 * np.abs(y).max()
    return room(rng, y, -24)


# ---------------------------------------------------------------- 마무리

# 이름: (함수, 가짓수, 목표 크기 dB, 들리는 거리)
JOBS = {
    'case_open': (case_open, 3, -25, 10), 'case_close': (case_close, 2, -23, 10),
    'box_open': (box_open, 2, -22, 12), 'box_close': (box_close, 2, -18, 14),
    'cigar_take': (cigar_take, 3, -29, 8), 'cigar_roll': (cigar_roll, 4, -30, 8),
    'cutter_open': (cutter_open, 2, -23, 10), 'cut': (cut, 3, -20, 12), 'cap_drop': (cap_drop, 3, -34, 8),
    'lighter_open': (lighter_open, 3, -16, 16), 'lighter_close': (lighter_close, 3, -17, 16),
    'lighter_strike': (lighter_strike, 4, -20, 14), 'lighter_ignite': (lighter_ignite, 3, -25, 10),
    'flame_loop': (flame_loop, 1, -36, 8),
    'torch_ignite': (torch_ignite, 2, -19, 14), 'torch_loop': (torch_loop, 1, -23, 12), 'torch_off': (torch_off, 1, -23, 12),
    'burn_loop': (burn_loop, 1, -30, 8), 'burn_idle': (burn_idle, 4, -38, 6),
    'inhale': (inhale, 3, -30, 8), 'exhale': (exhale, 4, -27, 10), 'exhale_short': (exhale_short, 2, -28, 10),
    'lip_part': (lip_part, 3, -37, 6),
    'ash_tap': (ash_tap, 4, -28, 8), 'ash_break': (ash_break, 3, -33, 8), 'ash_land': (ash_land, 3, -33, 8), 'ash_floor': (ash_floor, 2, -34, 8),
    'band_tear': (band_tear, 2, -26, 10), 'put_down': (put_down, 3, -27, 10), 'ashtray_place': (ashtray_place, 2, -18, 14),
    'stub_out': (stub_out, 3, -24, 10), 'extinguish_wet': (extinguish_wet, 2, -24, 10), 'cloth_move': (cloth_move, 4, -36, 6),
}


def k_weight(y):
    """BS.1770 K 가중 (주파수 영역 크기)."""
    f = np.fft.rfftfreq(2 * len(y), 1 / SR)
    w = np.maximum(f, 1e-3)
    hp = (w / 38.1) ** 2 / np.sqrt((1 - (w / 38.1) ** 2) ** 2 + (w / 38.1 / 0.5) ** 2)
    shelf = np.sqrt((1 + (w / 1500) ** 4 * db(4) ** 2) / (1 + (w / 1500) ** 4))
    return np.fft.irfft(np.fft.rfft(y, 2 * len(y)) * hp * shelf)[:len(y)]


def loud(y):
    """K 가중 125 ms 창의 최댓값 (LUFS 와 같은 잣대)."""
    w = N(0.125)
    p = np.convolve(np.pad(k_weight(y) ** 2, w), np.ones(w) / w, mode='same')
    return -0.691 + 10 * np.log10(p.max() + 1e-20)


def master(name, i):
    fn, _, goal, _ = JOBS[name]
    y = fn(np.random.default_rng([2027, sum(map(ord, name)), len(name), i]), i)
    loop = name.endswith('_loop')

    def clean(x):
        return lp1(filt(x, 'highpass', 45), 15000)
    if loop:
        y = looped(clean, y)
        y -= y.mean()
    else:
        y = clean(y)
        a, b = N(0.0015), min(N(0.06), len(y) // 4)
        y[:a] *= np.linspace(0, 1, a)
        y[-b:] *= 0.5 + 0.5 * np.cos(np.pi * np.linspace(0, 1, b))
    for _ in range(4):                                                                         # 크기를 맞추고, 드문 꼭대기만 둥글게
        y *= db(goal - loud(y))
        x = np.abs(y)
        y = np.where(x > 0.6, np.sign(y) * (0.6 + 0.28 * np.tanh((x - 0.6) / 0.28)), y)
    return y


def render(job):
    name, i = job
    y = master(name, i)
    write_ogg(y, os.path.join(DIR, f'{name}_{i + 1}.ogg'))
    return name


# ---------------------------------------------------------------- 재기

def decode(path):
    raw = subprocess.run(['ffmpeg', '-loglevel', 'error', '-i', path, '-f', 'f32le', '-ac', '1', '-'], capture_output=True, check=True).stdout
    return np.frombuffer(raw, np.float32).astype(float)


def measure(job):
    name, i = job
    y = decode(os.path.join(DIR, f'{name}_{i + 1}.ogg'))
    P = np.abs(np.fft.rfft(y * 1.0, 2 * len(y))) ** 2
    f = np.fft.rfftfreq(2 * len(y), 1 / SR)
    edges = [45, 180, 355, 710, 1400, 2800, 5600, 11200, 20000]
    b = np.array([P[(f >= lo) & (f < hi)].sum() for lo, hi in zip(edges, edges[1:])])
    b = 10 * np.log10(b / b.max() + 1e-12)
    line = (f'{name}_{i + 1:<2} {len(y) / SR:5.2f}s peak {20 * np.log10(np.abs(y).max()):6.1f} loud {loud(y):6.1f} '
            f'dc {y.mean():+.0e} edge {abs(y[0]):.0e}/{abs(y[-1]):.0e} cen {(P * f).sum() / P.sum():5.0f} | ' + ' '.join(f'{v:4.0f}' for v in b))
    if name.endswith('_loop'):
        # 이음매: 이어 붙인 자리의 튐과 스펙트럼 변화가 안쪽의 보통 자리보다 크지 않아야 한다
        z = np.tile(y, 2)
        d = np.abs(np.diff(z, 2))
        seam = d[len(y) - 3:len(y) + 1].max()
        w = 1024
        F = [np.log(np.abs(np.fft.rfft(z[k:k + w] * np.hanning(w)))[4:400] + 1e-6) for k in range(0, len(y) + w, w // 2)]
        flux = np.array([np.mean(np.abs(p - q)) for p, q in zip(F, F[1:])])
        c = len(y) // (w // 2) - 1
        line += f' | seam d2 {seam:.1e} (99% {np.percentile(d, 99):.1e}) flux {flux[c - 1:c + 2].max():.2f} (mean {flux.mean():.2f} max {flux.max():.2f})'
    return line, y


def check(folder, names):
    import matplotlib
    matplotlib.use('Agg')
    import matplotlib.pyplot as plt
    os.makedirs(folder, exist_ok=True)
    jobs = [(k, i) for k in names for i in range(JOBS[k][1])]
    with Pool(12) as p:
        res = p.map(measure, jobs)
    for line, _ in res:
        print(line)
    for page in range(0, len(jobs), 12):
        fig, ax = plt.subplots(6, 4, figsize=(20, 18), gridspec_kw={'height_ratios': [1, 2.4] * 3})
        for a in ax.flat:
            a.axis('off')
        for j, ((k, i), (_, y)) in enumerate(zip(jobs[page:page + 12], res[page:page + 12])):
            r, c = j // 4 * 2, j % 4
            ax[r, c].axis('on')
            ax[r + 1, c].axis('on')
            ax[r, c].plot(tt(len(y)), y, lw=0.4)
            ax[r, c].set_xlim(0, len(y) / SR)
            ax[r, c].set_title(f'{k}_{i + 1}')
            ax[r + 1, c].specgram(y + 1e-9, NFFT=256, noverlap=192, Fs=SR, vmin=-150, vmax=-50, cmap='magma')
            ax[r + 1, c].set_ylim(0, 16000)
        fig.tight_layout()
        fig.savefig(os.path.join(folder, f'sheet_{names[0]}_{page // 12 + 1}.png'), dpi=60)
        plt.close(fig)


if __name__ == '__main__':
    args = sys.argv[1:]
    if args[:1] == ['--check']:
        check(args[1], args[2:] or list(JOBS))
    else:
        os.makedirs(DIR, exist_ok=True)
        with Pool(12) as p:
            for _ in p.imap_unordered(render, [(k, i) for k in args or JOBS for i in range(JOBS[k][1])]):
                pass
        print('ok', DIR)
