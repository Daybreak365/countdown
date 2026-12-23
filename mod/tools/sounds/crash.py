"""불꽃 크래시: 불꽃이 오르는 동안 이어지는 소리 (끊김 없이 되풀이되는 2초).

타는 화약의 쉬익 + 작은 불티가 튀는 소리 + 아주 옅은 떨림음. 클라이언트가 배수만큼 0.6 ~ 2.0 배로 높여 튼다.

    python tools/sounds/crash.py   # src/main/resources/assets/newyearcountdown/sounds/crash_rise.ogg (ffmpeg 필요)
"""
import os
import numpy as np
from clock import SR, OUT, write_ogg
from casino import norm

if __name__ == '__main__':
    rng = np.random.default_rng(2027)
    n = 2 * SR
    f = np.fft.rfftfreq(n, 1 / SR)
    t = np.arange(n) / SR

    def band(lo, hi, slope=0.0):
        """주파수 영역에서 만든 잡음은 처음과 끝이 저절로 이어진다."""
        spec = rng.normal(size=f.size) + 1j * rng.normal(size=f.size)
        shape = 1 / (1 + (lo / np.maximum(f, 1)) ** 6) / (1 + (f / hi) ** 6) * np.maximum(f, 50) ** slope
        return norm(np.fft.irfft(spec * shape, n), 1.0)

    wobble = 1 + 0.25 * np.sin(2 * np.pi * 7 * t) * np.sin(2 * np.pi * 1.5 * t) ** 2
    y = 0.55 * band(1800, 5200, -0.4) * wobble + 0.35 * band(220, 700, -0.5)
    for k, a in ((440, 0.10), (660, 0.07), (880, 0.035)):
        y += a * np.sin(2 * np.pi * k * t + 1.5 * np.sin(2 * np.pi * 5 * t))
    for _ in range(46):
        at, d = rng.integers(n), rng.uniform(0.002, 0.006)
        m = int(d * 6 * SR)
        click = np.exp(-np.arange(m) / (d * SR)) * rng.normal(size=m) * rng.uniform(0.3, 1.0)
        y[(at + np.arange(m)) % n] += 0.8 * click
    y = np.tanh(1.2 * norm(y, 1.0))
    write_ogg(norm(y, 0.6), os.path.join(OUT, 'crash_rise.ogg'))
    print('crash_rise', len(y) / SR, 'rms', np.sqrt((y ** 2).mean()))
