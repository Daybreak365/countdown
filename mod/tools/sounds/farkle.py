"""파클 소리 합성: 컵을 흔들어 던지는 소리(주사위 넷 이상 / 셋 이하), 주사위 하나를 놓는 소리, 파클(꽝), 핫 다이스.

dice_roll*: FarkleBlockEntity 의 시간표에 맞춘다 — SHAKE 9틱(0.45초) 동안 가죽 컵 안에서 달그락거리고, 그 뒤 FLY 20틱(1초) 동안
주사위가 펠트에 떨어져 튀고 구르다 하나씩 멈춘다. FarkleRenderer.hop 의 튀는 때(던지기의 28%·56%·76%)에 부딪히는 소리를 놓는다.
서버는 컵을 드는 때(rollAt)에 튼다.

    python tools/sounds/farkle.py   # src/main/resources/assets/newyearcountdown/sounds/dice_*.ogg (ffmpeg 필요)
"""
import os
import numpy as np
from clock import SR, OUT, bandnoise, write_ogg
from casino import norm, tap
from wheel import burst, ring

SHAKE, FLY = 9 / 20, (20 - 3.2) / 20
LAG = 0.45 / 20
# 단단한 뿔 주사위끼리 부딪히는 울림
BONE = [(2150, 0.010, 1.0), (3480, 0.007, 0.7), (5250, 0.004, 0.4)]
# 펠트를 깐 나무 판에 떨어지는 둔한 몸통
WOOD = [(210, 0.030, 1.0), (430, 0.016, 0.55), (820, 0.008, 0.3)]


def bone(n, at, amp, rng):
    k = rng.uniform(0.88, 1.16)
    return tap(n, at, amp, [(f * k, d, a) for f, d, a in BONE], (1800, 9000), 0.0022, rng, 0.5)


def land(n, at, amp, rng):
    k = rng.uniform(0.9, 1.12)
    y = tap(n, at, amp, [(f * k, d, a) for f, d, a in WOOD], (250, 2600), 0.007, rng, 0.7)
    return y + 0.45 * bone(n, at, amp, rng)


def roll(count, seed):
    rng = np.random.default_rng(seed)
    n = int((SHAKE + FLY + 0.35) * SR)
    t = np.arange(n) / SR
    y = np.zeros(n)
    # 컵 흔들기: 손목이 오갈 때마다(약 8번/초) 주사위가 벽에 몰려 부딪힌다. 가죽 컵이라 조금 먹먹하다
    cup = np.zeros(n)
    for swing in np.arange(0.05, SHAKE - 0.03, 0.115):
        for _ in range(count):
            cup += bone(n, swing + abs(rng.normal(0, 0.016)), rng.uniform(0.25, 0.6), rng)
        cup += ring(n, swing, 0.5, [(330, 0.02, 1.0), (560, 0.012, 0.5)], rng)
    spec = np.fft.rfft(cup)
    f = np.fft.rfftfreq(n, 1 / SR)
    y += 0.75 * np.fft.irfft(spec / np.sqrt(1 + (f / 3600) ** 4), n)
    # 쏟아져 떨어지고, 튀고, 구르다 멈춘다
    for i in range(count):
        s = SHAKE + i * LAG
        for u, a in ((0.28, 1.0), (0.56, 0.55), (0.76, 0.32)):
            y += land(n, s + u * FLY + rng.uniform(-0.012, 0.012), a * rng.uniform(0.75, 1.0), rng)
        # 모서리로 구르는 잔소리: 점점 느려진다
        at, gap = s + 0.34 * FLY, 0.05
        while at < s + FLY * 0.97:
            y += land(n, at, 0.16 * rng.uniform(0.6, 1.2), rng)
            at += gap
            gap *= 1.32
        # 이웃 주사위와 딱
        if i and rng.uniform() < 0.6:
            y += bone(n, s + rng.uniform(0.32, 0.62) * FLY, 0.4, rng)
    y *= np.clip((t[-1] - t) / 0.08, 0, 1)
    y = np.tanh(1.5 * norm(y, 1.0)) / np.tanh(1.5)
    return norm(y, 0.8)


def place(seed):
    rng = np.random.default_rng(seed)
    n = int(0.2 * SR)
    return norm(land(n, 0.003, 1.0, rng) + 0.3 * land(n, 0.045, 1.0, rng), 0.8)


def farkle():
    """점수를 잃었다: 나무판을 두 번 두드리는 '툭, 툭' 뒤로 낮게 미끄러지는 목관 두 음. 우스꽝스럽되 짧게."""
    rng = np.random.default_rng(77)
    n = int(1.05 * SR)
    t = np.arange(n) / SR
    y = 0.9 * land(n, 0.0, 1.0, rng)
    for at, f0, f1, d in ((0.10, 262, 247, 0.26), (0.38, 233, 174, 0.55)):
        s = np.clip(t - at, 0, None)
        on = (t >= at) & (t < at + d)
        f = f0 + (f1 - f0) * np.clip(s / d, 0, 1) ** 1.6
        ph = 2 * np.pi * np.cumsum(np.where(on, f, 0)) / SR
        env = np.clip(s / 0.018, 0, 1) * np.clip((at + d - t) / 0.09, 0, 1) * on
        y += 0.5 * env * (np.sin(ph) + 0.35 * np.sin(3 * ph) + 0.12 * np.sin(5 * ph) + 0.05 * bandnoise(n, 500, 3000, rng))
    return norm(y, 0.75)


def hot():
    """핫 다이스: 성냥이 확 붙는 바람 소리 위로 밝은 종 셋이 올라간다."""
    rng = np.random.default_rng(78)
    n = int(1.1 * SR)
    t = np.arange(n) / SR
    y = 0.5 * bandnoise(n, 500, 5200, rng) * np.clip(t / 0.09, 0, 1) * np.exp(-np.clip(t - 0.09, 0, None) / 0.13)
    for i, f in enumerate((784, 988, 1319)):
        y += ring(n, 0.05 + 0.085 * i, 0.55, [(f, 0.30, 1.0), (2 * f, 0.16, 0.35), (3.01 * f, 0.07, 0.16)], rng, attack=0.002)
    y *= np.clip((t[-1] - t) / 0.12, 0, 1)
    return norm(y, 0.75)


if __name__ == '__main__':
    out = {f'dice_roll_{k + 1}': roll(6, 60 + k) for k in range(3)}
    out |= {f'dice_roll_few_{k + 1}': roll(2, 70 + k) for k in range(2)}
    out |= {f'dice_set_{k + 1}': place(80 + k) for k in range(2)}
    out |= {'dice_farkle': farkle(), 'dice_hot': hot()}
    for name, y in out.items():
        write_ogg(y, os.path.join(OUT, name + '.ogg'))
    print('ok', len(out), OUT)
