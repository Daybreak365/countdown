"""다이사이와 크랩스의 소리: 옻칠한 통 흔들기, 뚜껑 들기, 펠트와 고무 벽에 튕기는 주사위 둘.

sicbo_shake 는 SicboBlockEntity.SHAKE_TICKS(46틱) 동안의 SicboRenderer.cup 과 맞춘다: 5틱부터 흔들어 39틱에 멎고 46틱에 내려놓는다.
craps_roll 은 CrapsRenderer.path 의 시간표(BOUNCE·WALL·STOP·LAG)와 같다: 펠트에 튀고, 벽을 때리고, 되돌아와 구르다 멈춘다.

    python tools/sounds/tables.py   # src/main/resources/assets/newyearcountdown/sounds/{sicbo_*,craps_roll_*}.ogg (ffmpeg 필요)
"""
import os
import numpy as np
from clock import SR, OUT, bandnoise, write_ogg
from casino import norm
from farkle import bone, land
from wheel import burst, ring

TICK = 1 / 20
BOUNCE, WALL, STOP, LAG = 9 * TICK, 14 * TICK, 27 * TICK, 1.2 * TICK
# 얇은 옻칠 나무통의 울림
CUP = [(410, 0.030, 1.0), (760, 0.020, 0.7), (1290, 0.011, 0.4), (2300, 0.006, 0.2)]


def lacquer(n, at, amp, rng):
    k = rng.uniform(0.93, 1.08)
    return ring(n, at, amp, [(f * k, d, a) for f, d, a in CUP], rng)


def shake(seed):
    rng = np.random.default_rng(seed)
    n = int(2.6 * SR)
    t = np.arange(n) / SR
    y = np.zeros(n)
    # sin(1.25 e) 가 끝에 닿을 때마다 주사위 셋이 벽에 몰린다
    e = 5 + (np.pi / 2 - 5 * 1.25 % np.pi) / 1.25
    while e < 39:
        if e > 5:
            hard = min(1, (e - 4) / 4, (41 - e) / 4)
            for _ in range(3):
                at = e * TICK + abs(rng.normal(0, 0.012))
                y += bone(n, at, hard * rng.uniform(0.25, 0.6), rng) + lacquer(n, at, hard * rng.uniform(0.3, 0.6), rng)
        e += np.pi / 1.25
    f = np.fft.rfftfreq(n, 1 / SR)
    y = np.fft.irfft(np.fft.rfft(y) / np.sqrt(1 + (f / 4200) ** 4), n)
    # 상에 내려놓는다
    y += land(n, 45 * TICK, 0.9, rng) + lacquer(n, 45 * TICK, 0.5, rng)
    return norm(y * np.clip((t[-1] - t) / 0.1, 0, 1), 0.75)


def lid():
    rng = np.random.default_rng(300)
    n = int(0.6 * SR)
    t = np.arange(n) / SR
    y = lacquer(n, 0.10, 0.8, rng) + 0.5 * bone(n, 0.10, 0.6, rng)
    # 통이 비면서 바람이 스치는 소리
    y += 0.10 * norm(bandnoise(n, 500, 2600, rng), 1.0) * np.exp(-((t - 0.22) / 0.09) ** 2)
    y += ring(n, 0.13, 0.12, [(1760, 0.20, 1.0), (2640, 0.14, 0.5)], rng)
    return norm(y * np.clip((t[-1] - t) / 0.1, 0, 1), 0.6)


def craps(seed):
    rng = np.random.default_rng(seed)
    n = int((STOP + LAG + 0.45) * SR)
    t = np.arange(n) / SR
    y = np.zeros(n)
    for i in range(2):
        s = i * LAG
        y += land(n, s + BOUNCE, 1.0, rng)
        # 고무 돌기 벽: 둔하고 묵직하다
        y += ring(n, s + WALL, 0.9, [(150, 0.045, 1.0), (290, 0.025, 0.6), (620, 0.010, 0.3)], rng) + 0.35 * burst(n, s + WALL, 1.0, (200, 1800), 0.008, rng) + 0.35 * bone(n, s + WALL, 1.0, rng)
        span = STOP - WALL
        for u, a in ((0.3, 0.7), (0.55, 0.42)):
            y += land(n, s + WALL + u * span, a * rng.uniform(0.8, 1.0), rng)
        at, gap = WALL + 0.6 * span, 0.045
        while at < STOP * 0.99:
            y += land(n, s + at, 0.2 * rng.uniform(0.6, 1.2), rng)
            at += gap
            gap *= 1.35
        y += land(n, s + STOP - 0.01, 0.16, rng)
    y += bone(n, WALL + rng.uniform(0.05, 0.2), 0.4, rng)
    y = np.tanh(1.3 * norm(y, 1.0)) / np.tanh(1.3)
    return norm(y * np.clip((t[-1] - t) / 0.12, 0, 1), 0.8)


if __name__ == '__main__':
    out = {f'sicbo_shake_{k + 1}': shake(310 + k) for k in range(2)}
    out |= {'sicbo_lid': lid()}
    out |= {f'craps_roll_{k + 1}': craps(320 + k) for k in range(3)}
    for name, y in out.items():
        write_ogg(y, os.path.join(OUT, name + '.ogg'))
        print(f'{name}: {len(y) / SR:.2f}s peak {np.abs(y).max():.2f} rms {np.sqrt((y ** 2).mean()):.3f}')
