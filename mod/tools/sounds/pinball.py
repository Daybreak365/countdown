"""핀볼 소리: 발사, 범퍼(종 섞인 퉁), 플리퍼(솔레노이드 딱), 길·과녁(작은 종), 덤(세 음 올라가는 종), 공 빠짐.

    python tools/sounds/pinball.py   # src/main/resources/assets/newyearcountdown/sounds/pinball_*.ogg (ffmpeg 필요)
"""
import os
import numpy as np
from clock import SR, OUT, write_ogg
from casino import norm

rng = np.random.default_rng(1231)


def T(sec):
    return np.arange(int(sec * SR)) / SR


def bell(freq, sec, bright=1.0):
    """작은 종: 막대 종의 배음 (1 : 2.76 : 5.40 : 8.93), 높은 것일수록 빨리 사라진다."""
    t = T(sec)
    y = sum(a * np.exp(-t * d / sec) * np.sin(2 * np.pi * freq * k * t + p)
            for k, a, d, p in ((1, 1.0, 5, 0), (2.76, 0.42 * bright, 9, 1), (5.40, 0.20 * bright, 16, 2), (8.93, 0.08 * bright, 26, 3)))
    return y * np.minimum(1, t / 0.0008)


def thump(f0, f1, sec, decay):
    t = T(sec)
    f = f1 + (f0 - f1) * np.exp(-t * 60)
    return np.sin(2 * np.pi * np.cumsum(f) / SR) * np.exp(-t * decay)


def click(sec, decay, lo, hi):
    n = int(sec * SR)
    spec = np.fft.rfft(rng.normal(size=n))
    f = np.fft.rfftfreq(n, 1 / SR)
    spec *= 1 / (1 + (lo / np.maximum(f, 1)) ** 4) / (1 + (f / hi) ** 4)
    return norm(np.fft.irfft(spec, n), 1.0) * np.exp(-np.arange(n) / SR * decay)


def mix(sec, *parts):
    y = np.zeros(int(sec * SR))
    for at, gain, p in parts:
        i = int(at * SR)
        m = min(len(p), len(y) - i)
        y[i:i + m] += gain * p[:m]
    fade = int(0.01 * SR)
    y[-fade:] *= np.linspace(1, 0, fade)
    return y


def save(name, y, peak):
    y = norm(np.tanh(1.1 * norm(y, 1.0)), peak)
    write_ogg(y, os.path.join(OUT, f'pinball_{name}.ogg'))
    print(name, round(len(y) / SR, 2), 'rms', round(float(np.sqrt((y ** 2).mean())), 3))


if __name__ == '__main__':
    roll = click(0.5, 5, 300, 2600)
    save('launch', mix(0.6, (0, 1.0, thump(220, 90, 0.12, 40)), (0, 0.7, click(0.05, 120, 900, 5000)), (0.02, 0.30, roll)), 0.7)
    save('bumper', mix(0.5, (0, 0.9, thump(260, 120, 0.12, 45)), (0, 0.5, click(0.03, 160, 1200, 6000)), (0.002, 0.55, bell(1046.5, 0.45))), 0.7)
    save('flip', mix(0.16, (0, 0.9, thump(180, 80, 0.1, 55)), (0, 0.9, click(0.04, 140, 700, 4200)), (0.045, 0.35, click(0.03, 170, 900, 5000))), 0.65)
    save('lane', mix(0.6, (0, 1.0, bell(1568, 0.55, 0.7)), (0, 0.25, click(0.02, 220, 1500, 7000))), 0.55)
    save('bonus', mix(1.1, *[(i * 0.085, 0.8, bell(f, 0.7)) for i, f in enumerate((1046.5, 1318.5, 1568, 2093))]), 0.7)
    save('drain', mix(0.7, (0, 0.8, thump(140, 60, 0.2, 18)), (0.03, 0.35, click(0.35, 9, 200, 1500)), (0.16, 0.6, thump(110, 50, 0.2, 20))), 0.65)
