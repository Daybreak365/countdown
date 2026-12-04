"""카지노(룰렛) 소리 합성: 칩 놓는 소리, 휠 스핀(공이 구르다 떨어져 튀고 칸에 앉기까지), 당첨 차임.

roulette_spin 은 RouletteSpin 의 시간표(RISE·DROP·LAND·튀는 시각)와 맞춰 만든다. 그 값을 바꾸면 여기도 고친다.

    python3 tools/sounds/casino.py   # src/main/resources/assets/newyearcountdown/sounds/casino_*.ogg, roulette_spin.ogg (ffmpeg 필요)
"""
import os
import numpy as np
from clock import SR, OUT, bandnoise, write_ogg

# RouletteSpin 과 같은 값
RISE, DROP, LAND, SETTLE = 0.35, 4.6, 5.6, 7.2
BOUNCE_LEN, BOUNCE_K, BOUNCES = 0.40, 0.72, 6


def norm(y, peak=0.85):
    return peak * y / max(1e-9, np.abs(y).max())


def tap(n, start, amp, modes, noise_band, noise_decay, rng, noise_amp=0.8):
    """start 초에 짧게 부딪히는 소리 하나를 더한 배열을 돌려준다."""
    y = np.zeros(n)
    s = int(start * SR)
    if s >= n:
        return y
    m = n - s
    t = np.arange(m) / SR
    seg = np.zeros(m)
    for f, d, a in modes:
        seg += a * np.sin(2 * np.pi * f * t + rng.uniform(0, 6.28)) * np.exp(-t / d)
    seg += noise_amp * bandnoise(m, noise_band[0], noise_band[1], rng) * np.exp(-t / noise_decay)
    seg *= np.clip(t / 0.0006, 0, 1)
    y[s:] = amp * seg
    return y


def chip():
    """점토 칩 두 장이 탁, 탁: 둔한 플라스틱성 딸깍 두 번 (두 번째는 살짝 작고 높게)."""
    rng = np.random.default_rng(31)
    n = int(0.28 * SR)
    modes = [(2650, 0.012, 1.0), (4100, 0.008, 0.6), (6300, 0.005, 0.35)]
    y = tap(n, 0.004, 1.0, modes, (1500, 9000), 0.004, rng)
    y += tap(n, 0.052, 0.55, [(f * 1.06, d, a) for f, d, a in modes], (1800, 10000), 0.003, rng)
    y += tap(n, 0.078, 0.22, [(f * 1.1, d * 0.7, a) for f, d, a in modes], (2000, 10000), 0.002, rng)
    return norm(y)


def spin():
    rng = np.random.default_rng(41)
    dur = 7.6
    n = int(dur * SR)
    t = np.arange(n) / SR
    y = np.zeros(n)
    # 로터가 도는 낮은 바람 소리: 처음에 세게, 끝으로 갈수록 느리고 조용하게
    k = np.clip(1 - t / dur, 0, 1)
    whirr = bandnoise(n, 60, 420, rng) * (0.25 + 0.75 * k ** 2)
    y += 0.35 * whirr * np.clip(t / 0.3, 0, 1)
    # 공을 튕겨 넣는 소리
    y += tap(n, 0.0, 0.9, [(1900, 0.02, 1.0), (3700, 0.012, 0.5)], (1000, 8000), 0.01, rng)
    # 트랙을 구르는 공: 공의 회전 속도(점점 느려짐)로 울렁이는 거친 구름 소리
    roll_env = np.clip((t - RISE * 0.5) / 0.3, 0, 1) * np.clip((DROP + 0.25 - t) / 0.5, 0, 1)
    speed = 2.8 * np.clip(1 - t / SETTLE, 0, 1) ** 2 + 0.25      # 초당 바퀴
    phase = 2 * np.pi * np.cumsum(speed) / SR
    wobble = 0.55 + 0.45 * np.sin(phase)
    rumble = bandnoise(n, 900, 4500, rng) * 0.7 + bandnoise(n, 250, 900, rng) * 0.5
    grain = bandnoise(n, 3000, 9000, rng) * (rng.random(n) < 0.004) * 6
    y += 0.55 * (rumble + grain) * wobble * roll_env * (0.6 + 0.4 * np.clip(1 - t / DROP, 0, 1))
    # 내려오다 디플렉터에 부딪히는 소리 두 번
    metal = [(2400, 0.03, 1.0), (5300, 0.02, 0.6), (8100, 0.012, 0.3)]
    y += tap(n, DROP + 0.32, 0.7, metal, (2000, 10000), 0.004, rng)
    y += tap(n, DROP + 0.71, 0.45, [(f * 1.08, d, a) for f, d, a in metal], (2000, 10000), 0.004, rng)
    # 칸 사이를 튀는 공: LAND 부터 점점 작고 빠르게 (나무 칸막이 딸깍)
    pocket = [(1500, 0.018, 1.0), (3300, 0.01, 0.55), (5600, 0.006, 0.3)]
    tt, ln, amp = LAND, BOUNCE_LEN, 1.0
    for i in range(BOUNCES + 1):
        y += tap(n, tt, amp, [(f * (1 + 0.03 * i), d, a) for f, d, a in pocket], (900, 7000), 0.005, rng)
        # 칸막이에 스치는 작은 딸깍
        if i < BOUNCES:
            y += tap(n, tt + ln * 0.45, amp * 0.25, pocket, (1500, 9000), 0.003, rng)
        tt += ln
        ln *= BOUNCE_K
        amp *= 0.62
    # 칸에 앉은 뒤 로터와 함께 도는 작은 구름 소리
    settle = np.clip((t - tt) / 0.1, 0, 1) * np.clip((dur - t) / 0.35, 0, 1)
    y += 0.08 * bandnoise(n, 500, 2500, rng) * settle
    y *= np.clip((dur - t) / 0.2, 0, 1)
    return norm(y, 0.8)


def win():
    """당첨: 썰매 방울 반짝임 위로 올라가는 차임 (도-미-솔-도), 마지막 음은 길게."""
    rng = np.random.default_rng(51)
    dur = 1.9
    n = int(dur * SR)
    t = np.arange(n) / SR
    y = np.zeros(n)
    notes = [(1046.5, 0.0), (1318.5, 0.09), (1568.0, 0.18), (2093.0, 0.29)]
    for i, (f, s) in enumerate(notes):
        decay = 0.25 if i < 3 else 0.75
        for mult, a in ((1, 1.0), (2.76, 0.35), (5.4, 0.12)):
            y += tap(n, s, 0.6 if i < 3 else 0.85, [(f * mult, decay / mult ** 0.5, a)], (4000, 9000), 0.002, rng, noise_amp=0.05)
    # 썰매 방울: 작은 금속 딸랑이 여러 번
    bell = [(4200, 0.05, 1.0), (6100, 0.035, 0.7), (8900, 0.02, 0.4)]
    for j in range(14):
        s = 0.02 + j * 0.075 + rng.uniform(-0.01, 0.01)
        y += tap(n, s, 0.22 * (1 - j / 16), [(f * rng.uniform(0.97, 1.04), d, a) for f, d, a in bell], (5000, 12000), 0.003, rng)
    y *= np.clip((dur - t) / 0.3, 0, 1)
    return norm(y, 0.8)


if __name__ == '__main__':
    write_ogg(chip(), os.path.join(OUT, 'casino_chip.ogg'))
    write_ogg(spin(), os.path.join(OUT, 'roulette_spin.ogg'))
    write_ogg(win(), os.path.join(OUT, 'casino_win.ogg'))
    print('ok', OUT)
