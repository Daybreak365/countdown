"""포켓볼과 다트 소리: 큐, 공끼리(딱), 쿠션(퉁), 구멍 · 다트 던지기, 판에 꽂힘, 벽에 맞음, 트리플, 불.

    python tools/sounds/pool.py   # src/main/resources/assets/newyearcountdown/sounds/{pool,dart}_*.ogg (ffmpeg 필요)
"""
import os
import numpy as np
from clock import SR, OUT, write_ogg
from casino import norm
from pinball import T, bell, thump, click, mix


def ring(freqs, sec):
    """단단한 물건의 짧은 울림: (주파수, 세기, 감쇠)."""
    t = T(sec)
    return sum(a * np.exp(-t * d) * np.sin(2 * np.pi * f * t + i) for i, (f, a, d) in enumerate(freqs)) * np.minimum(1, t / 0.0002)


def save(name, y, peak):
    y = norm(np.tanh(1.05 * norm(y, 1.0)), peak)
    write_ogg(y, os.path.join(OUT, f'{name}.ogg'))
    print(name, round(len(y) / SR, 2), 'rms', round(float(np.sqrt((y ** 2).mean())), 3))


def whoosh(sec):
    n = int(sec * SR)
    y = click(sec, 0, 500, 3200)[:n]
    return y * np.sin(np.pi * np.linspace(0, 1, n)) ** 2


if __name__ == '__main__':
    # 공: 페놀 수지 공 둘이 닿는 높고 짧은 딱
    hard = ring([(2150, 0.9, 170), (3380, 1.0, 210), (5200, 0.55, 300), (7600, 0.25, 420)], 0.09)
    save('pool_ball', mix(0.12, (0, 1.0, hard), (0, 0.35, click(0.02, 260, 1800, 9000)), (0.001, 0.12, ring([(620, 1, 90)], 0.08))), 0.75)
    # 큐: 가죽 팁이 공을 미는 낮은 톡 뒤에 나무 대의 울림
    save('pool_cue', mix(0.22, (0, 0.8, ring([(780, 1, 95), (1240, 0.6, 130), (2350, 0.35, 210)], 0.12)), (0, 0.45, click(0.02, 200, 700, 4200)), (0.003, 0.5, thump(240, 130, 0.12, 42))), 0.7)
    # 쿠션: 고무와 천
    save('pool_rail', mix(0.26, (0, 1.0, thump(170, 82, 0.2, 26)), (0, 0.30, click(0.05, 80, 200, 1500)), (0.004, 0.2, ring([(310, 1, 50)], 0.1))), 0.7)
    # 구멍: 테에 툭, 떨어져서 안쪽 길로 구르다 먼저 온 공에 딱
    roll = click(0.45, 4, 140, 900) * (0.7 + 0.3 * np.sin(2 * np.pi * 17 * T(0.45)))
    save('pool_pocket', mix(0.85, (0, 0.55, thump(190, 95, 0.14, 34)), (0.07, 1.0, thump(150, 70, 0.2, 24)), (0.07, 0.4, click(0.04, 110, 300, 2400)), (0.13, 0.34, roll), (0.58, 0.30, hard)), 0.75)
    # 다트
    save('dart_throw', mix(0.20, (0, 1.0, whoosh(0.18))), 0.5)
    save('dart_hit', mix(0.22, (0, 1.0, thump(320, 150, 0.12, 48)), (0, 0.8, click(0.035, 130, 700, 5200)), (0.002, 0.25, ring([(930, 1, 70), (1480, 0.5, 100)], 0.1))), 0.75)
    save('dart_miss', mix(0.32, (0, 0.8, ring([(420, 1, 45), (980, 0.6, 70), (1720, 0.4, 100)], 0.16)), (0, 0.5, click(0.03, 160, 900, 6000)), (0.12, 0.22, ring([(2900, 1, 120), (4300, 0.5, 160)], 0.08)), (0.18, 0.13, ring([(3100, 1, 130)], 0.07))), 0.7)
    save('dart_triple', mix(0.75, *[(i * 0.07, 0.8, bell(f, 0.5)) for i, f in enumerate((1046.5, 1318.5, 1568))]), 0.6)
    save('dart_bull', mix(1.2, *[(i * 0.075, 0.75, bell(f, 0.8)) for i, f in enumerate((784, 1046.5, 1318.5, 1568, 2093))], (0.30, 0.35, bell(2637, 0.8))), 0.65)
