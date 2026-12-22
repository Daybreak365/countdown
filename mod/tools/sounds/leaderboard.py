"""순위 전광판 소리 합성.

leaderboard_first: 1위가 바뀔 때의 짧은 팡파르 (약 2초). 부드러운 금관 화음이 한 번 부풀고, 첼레스타가 위로 네 음을 굴린 뒤
  마지막 화음 위에 유리 같은 잔향이 남는다. 카지노 소음 위에서도 들리되 귀를 찌르지 않게 높은 대역은 짧게 끊는다.

    python tools/sounds/leaderboard.py   # src/main/resources/assets/newyearcountdown/sounds/leaderboard_first.ogg (ffmpeg 필요)
"""
import os
import numpy as np
from clock import SR, OUT, bandnoise, write_ogg
from casino import norm


def brass(n, at, dur, freq, amp, rng):
    """배음이 세기를 따라 밝아지는 금관 한 음."""
    y = np.zeros(n)
    s, m = int(at * SR), int(dur * SR)
    m = min(m, n - s)
    t = np.arange(m) / SR
    env = np.clip(t / 0.05, 0, 1) ** 1.3 * np.where(t < 0.14, 1, np.exp(-(t - 0.14) / (dur * 0.42)))
    env *= np.clip((dur - t) / 0.08, 0, 1)
    vib = 1 + 0.0025 * np.sin(2 * np.pi * 5.4 * t) * np.clip((t - 0.15) / 0.2, 0, 1)
    for d in (-0.0016, 0.0013):
        ph = 2 * np.pi * np.cumsum(freq * (1 + d) * vib) / SR + rng.uniform(0, 6.28)
        for k in range(1, 9):
            y[s:s + m] += amp * 0.5 * env ** (1 + 0.32 * (k - 1)) * np.sin(k * ph) / k ** 1.25
    return y


def celesta(n, at, freq, amp, decay, rng):
    y = np.zeros(n)
    s = int(at * SR)
    t = np.arange(n - s) / SR
    seg = sum(a * np.sin(2 * np.pi * freq * r * t + rng.uniform(0, 6.28)) * np.exp(-t / (decay * d)) for r, a, d in ((1, 1, 1), (2.0, 0.32, 0.6), (4.02, 0.16, 0.25), (6.9, 0.05, 0.1)))
    y[s:] = amp * seg * np.clip(t / 0.002, 0, 1)
    return y


def first():
    rng = np.random.default_rng(2027)
    n = int(2.1 * SR)
    y = np.zeros(n)
    for f, a in ((196.0, 0.55), (293.66, 0.45), (392.0, 0.42), (493.88, 0.30)):        # 솔 장조 화음, 짧게
        y += brass(n, 0.0, 0.42, f, a, rng)
    for f, a in ((261.63, 0.5), (392.0, 0.5), (523.25, 0.45), (659.25, 0.36), (783.99, 0.22)):   # 도 장조로 풀린다
        y += brass(n, 0.30, 1.35, f, a, rng)
    for i, f in enumerate((783.99, 1046.5, 1318.5, 1568.0)):
        y += celesta(n, 0.30 + i * 0.075, f, 0.42 - 0.02 * i, 0.42, rng)
    y += celesta(n, 0.62, 2093.0, 0.34, 0.6, rng)
    m = int(0.9 * SR)                                                                  # 옅은 심벌
    s = int(0.29 * SR)
    t = np.arange(m) / SR
    y[s:s + m] += 0.05 * bandnoise(m, 5500, 12000, rng) * np.clip(t / 0.02, 0, 1) * np.exp(-t / 0.28)
    # 넓은 방의 짧은 울림
    wet = np.zeros(n)
    for d, g in ((0.031, 0.26), (0.047, 0.22), (0.071, 0.18), (0.103, 0.14), (0.149, 0.1), (0.211, 0.07)):
        k = int(d * SR)
        wet[k:] += g * y[:-k]
    y = (y + wet) * np.clip((2.1 - np.arange(n) / SR) / 0.35, 0, 1)
    return norm(y, 0.72)


if __name__ == '__main__':
    write_ogg(first(), os.path.join(OUT, 'leaderboard_first.ogg'))
    print('leaderboard_first.ogg')
