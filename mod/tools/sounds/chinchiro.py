"""친치로 소리(손안에서 흔들기, 사발에 던져 도는 소리, 쇼벤)와 바카라의 카드 쪼는 소리.

chinchiro_roll / chinchiro_out 은 ChinchiroRenderer.rolling 의 시간표와 같은 식을 쓴다: ROLL_TICKS(28틱) 가운데 앞 15% 는 손에서 날아가고,
그 뒤 사발 벽을 타고 돌며 (1 - v)^2.1 로 느려진다. 네모난 주사위라 한 면씩 넘어갈 때마다 사발을 '칭' 하고 때린다 (그래서 이름이 친치로링).
chinchiro_shake 는 서버가 흔드는 동안 5틱마다 하나씩 튼다.

    python tools/sounds/chinchiro.py   # src/main/resources/assets/newyearcountdown/sounds/{chinchiro_*,card_squeeze_*}.ogg (ffmpeg 필요)
"""
import os
import numpy as np
from clock import SR, OUT, bandnoise, write_ogg
from casino import norm, tap
from farkle import bone, land
from wheel import ring

ROLL = (28 - 3.5) / 20
LAG, ENTER, LEAVE = 0.45 / 20, 0.15, 0.34
DIE, ENTER_R, REST_R = 0.1, 0.32, 0.1
# 두꺼운 사발의 울림 (방석에 놓여 짧게 끊긴다)
BOWL = [(1180, 0.16, 0.55), (2140, 0.12, 1.0), (3410, 0.075, 0.6), (4870, 0.045, 0.32), (6900, 0.022, 0.16)]


def chime(n, at, amp, rng):
    """주사위 모서리가 사발을 때린다: 때리는 자리마다 울림의 섞임이 조금씩 다르다."""
    modes = [(f * rng.uniform(0.994, 1.006), d * rng.uniform(0.8, 1.1), a * rng.uniform(0.45, 1.25)) for f, d, a in BOWL]
    return ring(n, at, amp * 0.7, modes, rng) + 0.55 * bone(n, at, amp, rng)


def shake(seed):
    rng = np.random.default_rng(seed)
    n = int(0.26 * SR)
    y = np.zeros(n)
    for swing in (0.004, 0.118):
        for _ in range(3):
            y += bone(n, swing + abs(rng.normal(0, 0.014)), rng.uniform(0.35, 1.0), rng)
    # 손바닥에 싸여 높은 소리가 먹먹하다
    f = np.fft.rfftfreq(n, 1 / SR)
    y = np.fft.irfft(np.fft.rfft(y) / np.sqrt(1 + (f / 3100) ** 4), n)
    y += 0.05 * norm(bandnoise(n, 300, 1400, rng), 1.0) * np.hanning(n)
    t = np.arange(n) / SR
    return norm(y * np.clip((t[-1] - t) / 0.03, 0, 1), 0.7)


def roll(seed, out=False):
    rng = np.random.default_rng(seed)
    n = int((ROLL + 0.65) * SR)
    t = np.arange(n) / SR
    y = np.zeros(n)
    gone = 1 if out else -1
    for i in range(3):
        start, span = i * LAG + ENTER * ROLL, (1 - ENTER) * ROLL
        y += chime(n, start, 1.0, rng)
        # 남은 길이가 한 변씩 줄 때마다 한 번씩 부딪힌다
        v = np.linspace(0, 1, 6000)
        left = (1 - v) ** 2.1
        r = REST_R + (ENTER_R - REST_R) * (1 - v) ** 1.25
        turns = 4.6 * np.pi * left * (REST_R + r) / 2 / DIE
        for k in range(int(turns[0]), 0, -1):
            at = v[np.argmax(turns <= k)]
            if i == gone and at > LEAVE:
                break
            speed = (1 - at) ** 1.1
            y += chime(n, start + at * span + rng.uniform(-0.004, 0.004), (0.16 + 0.62 * speed) * rng.uniform(0.6, 1.1), rng)
        if i != gone:
            y += chime(n, start + 0.985 * span, 0.13, rng)
        else:
            # 벽을 넘어 다다미에 툭, 데구루루
            fall = start + (LEAVE + 0.34) * span
            for d, a in ((0, 1.6), (0.16, 0.8), (0.27, 0.45), (0.35, 0.25)):
                y += land(n, fall + d, a, rng)
    # 주사위끼리 딱
    for at in ENTER * ROLL + ROLL * rng.uniform(0.05, 0.5, 5):
        y += bone(n, at, rng.uniform(0.3, 0.6), rng)
    y *= np.clip((t[-1] - t) / 0.15, 0, 1)
    y = np.tanh(1.4 * norm(y, 1.0)) / np.tanh(1.4)
    return norm(y, 0.8)


def squeeze(seed):
    """뻣뻣한 카드가 손끝에서 조금 휘며 나는 '스윽, 틱': 잔 알갱이의 마찰과 끝의 작은 튕김."""
    rng = np.random.default_rng(seed)
    n = int(0.2 * SR)
    t = np.arange(n) / SR
    y = np.zeros(n)
    at = 0.006
    while at < 0.135:
        y += tap(n, at, 0.5 * np.sin(np.pi * min(1, at / 0.15)) * rng.uniform(0.4, 1.0), [(1350 * rng.uniform(0.9, 1.1), 0.004, 0.5), (2900, 0.002, 0.3)], (1500, 6500), 0.0028, rng, 1.0)
        at += rng.exponential(0.0035) + 0.0012
    y += 0.2 * norm(bandnoise(n, 900, 4200, rng), 1.0) * np.clip(t / 0.03, 0, 1) * np.exp(-np.clip(t - 0.08, 0, None) / 0.03)
    y += tap(n, 0.142, 0.7, [(980, 0.006, 0.8), (2250, 0.004, 0.5)], (900, 5200), 0.003, rng, 0.7)
    return norm(y * np.clip((t[-1] - t) / 0.02, 0, 1), 0.6)


if __name__ == '__main__':
    out = {f'chinchiro_shake_{k + 1}': shake(90 + k) for k in range(3)}
    out |= {f'chinchiro_roll_{k + 1}': roll(100 + k) for k in range(3)}
    out |= {'chinchiro_out': roll(110, True)}
    out |= {f'card_squeeze_{k + 1}': squeeze(120 + k) for k in range(3)}
    for name, y in out.items():
        write_ogg(y, os.path.join(OUT, name + '.ogg'))
        e = np.abs(y)
        print(f'{name}: {len(y) / SR:.2f}s peak {e.max():.2f} rms {np.sqrt((y ** 2).mean()):.3f}')
