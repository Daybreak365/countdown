"""불꽃놀이 소리 합성.

실제 불꽃 소리는 (1) 발사통에서 포탄을 밀어내는 둔한 '쿵', (2) 공중에서 터지는 날카로운 파열음과
낮게 울리는 폭음, (3) 건물·지형에 부딪혀 돌아오는 긴 메아리로 이루어진다. 멀리서 들으면 높은 소리는
공기에 먹혀 둔해지고 메아리가 더 크게 남는다. 그래서 가까운 소리(burst_near)와 먼 소리(burst_far)를 따로 만들고,
게임은 거리에 따라 골라 튼다(빛은 바로 보이고 소리는 거리/343m 만큼 늦게 온다: FireworksSound).

    python tools/sounds/fireworks.py   # src/main/resources/assets/newyearcountdown/sounds/fw_*.ogg (ffmpeg 필요)
"""
import os
import numpy as np
from scipy.signal import butter, sosfilt, fftconvolve
from clock import SR, OUT, write_ogg


def t_axis(dur):
    return np.arange(int(dur * SR)) / SR


def norm(y, peak=0.9):
    return peak * y / max(1e-9, np.abs(y).max())


def filt(y, kind, f):
    sos = butter(4, f, btype=kind, fs=SR, output='sos')
    return sosfilt(sos, y)


def noise(n, rng):
    return rng.standard_normal(n)


def reverb(y, rng, rt=2.2, wet=0.35, pre=0.02, lowpass=6000, echoes=()):
    """지수 감쇠 잡음 임펄스 응답 + 이른 반사 + 띄엄띄엄 돌아오는 메아리."""
    n = int(rt * SR)
    t = np.arange(n) / SR
    ir = noise(n, rng) * np.exp(-6.9 * t / rt)
    ir = filt(ir, 'lowpass', lowpass)
    ir[: int(pre * SR)] = 0
    for d, g in ((0.031, 0.5), (0.057, 0.35), (0.094, 0.3), (0.13, 0.22)):
        i = int((pre + d) * SR)
        if i < n:
            ir[i] += g * 8
    ir /= np.sqrt(np.sum(ir ** 2)) + 1e-9
    wet_sig = fftconvolve(y, ir)[: len(y) + n]
    out = np.zeros(len(wet_sig))
    out[: len(y)] += y * (1 - wet)
    out += wet_sig * wet * 3.0
    for delay, gain, lp in echoes:   # 먼 산·건물에서 돌아오는 메아리
        i = int(delay * SR)
        e = filt(y, 'lowpass', lp) * gain
        if i < len(out):
            m = min(len(e), len(out) - i)
            out[i:i + m] += e[:m]
    return out


def env(t, attack, decay):
    return np.clip(t / max(attack, 1e-5), 0, 1) * np.exp(-t / decay)


def burst_source(rng, dur, sharp=1.0, boom=1.0, crack_decay=0.012):
    t = t_axis(dur)
    n = len(t)
    # 날카로운 파열음 (넓은 대역 잡음, 아주 짧게)
    crack = filt(noise(n, rng), 'highpass', 250) * env(t, 0.0004, crack_decay) * sharp
    # 몸통 (중간 대역)
    body = filt(noise(n, rng), 'bandpass', [150, 2800]) * env(t, 0.001, 0.07) * 0.8
    # 낮은 폭음: 내려가는 사인 + 저역 잡음
    f = 90 * np.exp(-t / 0.35) + 38
    ph = 2 * np.pi * np.cumsum(f) / SR
    low = (np.sin(ph) * env(t, 0.002, 0.2) * 0.9 + filt(noise(n, rng), 'lowpass', 180) * env(t, 0.003, 0.3) * 0.7) * boom
    y = crack + body + low
    # 터진 뒤 자잘한 별 점화 소리
    for _ in range(rng.integers(8, 20)):
        s = int(rng.uniform(0.05, 0.5) * SR)
        m = int(0.004 * SR)
        if s + m < n:
            y[s:s + m] += filt(noise(m, rng), 'highpass', 1500) * np.exp(-np.arange(m) / (0.0012 * SR)) * rng.uniform(0.05, 0.18)
    return np.tanh(y * 1.6) / 1.6


def burst_near(seed):
    rng = np.random.default_rng(seed)
    y = burst_source(rng, 1.2, sharp=1.0, boom=1.0)
    y = reverb(y, rng, rt=2.4, wet=0.32, lowpass=7000, echoes=((0.42, 0.18, 1800), (0.95, 0.1, 1200)))
    return norm(y)


def burst_far(seed):
    rng = np.random.default_rng(seed)
    y = burst_source(rng, 1.4, sharp=0.5, boom=1.4, crack_decay=0.02)
    y = filt(y, 'lowpass', 850)
    # 먼 소리는 시작이 조금 무르다
    t = np.arange(len(y)) / SR
    y *= np.clip(t / 0.004, 0, 1)
    y = reverb(y, rng, rt=3.4, wet=0.55, pre=0.05, lowpass=1400,
               echoes=((0.38, 0.35, 700), (0.86, 0.25, 600), (1.55, 0.16, 500), (2.3, 0.08, 450)))
    return norm(y, 0.85)


def salute(seed):
    rng = np.random.default_rng(seed)
    y = burst_source(rng, 1.4, sharp=1.8, boom=1.8, crack_decay=0.02)
    y = reverb(y, rng, rt=3.2, wet=0.42, lowpass=5000, echoes=((0.45, 0.3, 1500), (1.05, 0.18, 900), (1.8, 0.1, 700)))
    return norm(np.tanh(y * 1.3))


def lift(seed):
    rng = np.random.default_rng(seed)
    t = t_axis(1.3)
    n = len(t)
    f = 75 * np.exp(-t / 0.08) + 38
    thump = np.sin(2 * np.pi * np.cumsum(f) / SR) * env(t, 0.001, 0.09)
    puff = filt(noise(n, rng), 'bandpass', [90, 1400]) * env(t, 0.0008, 0.035) * 0.9
    # 포탄이 공기를 가르며 오르는 쉭 소리
    sw = filt(noise(n, rng), 'bandpass', [900, 5200]) * np.clip(t / 0.05, 0, 1) * np.exp(-t / 0.35) * 0.18
    y = thump + puff + sw
    y = reverb(y, rng, rt=1.6, wet=0.25, lowpass=4000, echoes=((0.4, 0.12, 900),))
    return norm(y, 0.8)


def whistle(seed):
    rng = np.random.default_rng(seed)
    dur = 2.6
    t = t_axis(dur)
    n = len(t)
    f = 1400 + 1900 * (t / dur) ** 0.7 + 35 * np.sin(2 * np.pi * 7.5 * t)
    ph = 2 * np.pi * np.cumsum(f) / SR
    tone = np.sin(ph) + 0.25 * np.sin(2 * ph) + 0.08 * np.sin(3 * ph)
    breath = filt(noise(n, rng), 'bandpass', [1800, 6000]) * 0.25
    a = np.clip(t / 0.12, 0, 1) * np.clip((dur - t) / 0.25, 0, 1) * (0.7 + 0.3 * (t / dur))
    y = (tone * 0.6 + breath) * a
    y = reverb(y, rng, rt=1.8, wet=0.3, lowpass=6000)
    return norm(y, 0.7)


def crackle(seed):
    rng = np.random.default_rng(seed)
    dur = 1.4
    t = t_axis(dur)
    n = len(t)
    y = np.zeros(n)
    for _ in range(rng.integers(60, 95)):
        s = int(min(dur - 0.02, rng.exponential(0.22) + 0.01) * SR)
        m = int(rng.uniform(0.0015, 0.004) * SR)
        pop = filt(noise(m + 64, rng), 'bandpass', [1200, 9000])[:m] * np.exp(-np.arange(m) / (0.0009 * SR))
        g = rng.uniform(0.25, 1.0)
        y[s:s + m] += pop * g
        # 작은 폭음 덩어리
        lm = int(0.02 * SR)
        if s + lm < n:
            y[s:s + lm] += np.sin(2 * np.pi * rng.uniform(140, 260) * np.arange(lm) / SR) * np.exp(-np.arange(lm) / (0.005 * SR)) * g * 0.35
    y = reverb(y, rng, rt=1.8, wet=0.35, lowpass=5000, echoes=((0.4, 0.12, 1500),))
    return norm(y, 0.8)


def hiss(seed):
    rng = np.random.default_rng(seed)
    dur = 3.4
    t = t_axis(dur)
    n = len(t)
    base = filt(noise(n, rng), 'bandpass', [2500, 11000])
    # 지글지글: 짧은 알갱이로 크기가 마구 흔들린다
    grain = np.repeat(rng.uniform(0.2, 1.0, n // 256 + 1), 256)[:n]
    grain = filt(grain, 'lowpass', 60)
    y = base * grain * np.clip(t / 0.25, 0, 1) * np.clip((dur - t) / 1.2, 0, 1) * 0.5
    y = reverb(y, rng, rt=1.6, wet=0.3, lowpass=6000)
    return norm(y, 0.6)


def comet(seed):
    rng = np.random.default_rng(seed)
    dur = 1.8
    t = t_axis(dur)
    n = len(t)
    thump = np.sin(2 * np.pi * (60 * np.exp(-t / 0.06) + 45) * t) * env(t, 0.001, 0.06) * 0.6
    rush = filt(noise(n, rng), 'bandpass', [600, 7000]) * np.clip(t / 0.04, 0, 1) * np.exp(-t / 0.55) * 0.5
    sizzle = filt(noise(n, rng), 'highpass', 4000) * np.clip(t / 0.1, 0, 1) * np.exp(-t / 0.7) * 0.25
    y = reverb(thump + rush + sizzle, rng, rt=1.6, wet=0.28, lowpass=5000)
    return norm(y, 0.75)


if __name__ == '__main__':
    jobs = [('fw_burst_near', burst_near, 4), ('fw_burst_far', burst_far, 3), ('fw_salute', salute, 2),
            ('fw_lift', lift, 3), ('fw_whistle', whistle, 2), ('fw_crackle', crackle, 3),
            ('fw_hiss', hiss, 2), ('fw_comet', comet, 2)]
    for name, fn, count in jobs:
        for i in range(count):
            write_ogg(fn(2027 + i * 101 + len(name)), os.path.join(OUT, f'{name}_{i + 1}.ogg'))
    print('ok', OUT)
