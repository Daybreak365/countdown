"""볼링 소리: 공이 레인에 닿음, 구르는 소리, 핀 하나, 핀이 우르르, 거터, 피트, 핀 세우는 기계, 스트라이크, 스페어.

    python tools/sounds/bowl.py   # src/main/resources/assets/newyearcountdown/sounds/bowl_*.ogg (ffmpeg 필요)
"""
import numpy as np
from clock import SR
from pinball import T, bell, thump, click, mix
from pool import ring, save

rng = np.random.default_rng(12)


def pin(k=1.0, sec=0.20):
    """단풍나무 핀이 부딪치는 속이 찬 나무 소리."""
    return ring([(612 * k, 1.0, 38), (1130 * k, 0.9, 52), (1890 * k, 0.6, 75), (2960 * k, 0.4, 110), (4300 * k, 0.18, 170)], sec) + 0.0


def rumble(sec, lo, hi, wob):
    t = T(sec)
    return click(sec, 0.0, lo, hi)[:len(t)] * (0.75 + 0.25 * np.sin(2 * np.pi * wob * t))


if __name__ == '__main__':
    save('bowl_pin', mix(0.26, (0, 1.0, pin()), (0, 0.4, click(0.02, 240, 900, 6500))), 0.75)
    # 첫 부딪침: 묵직한 한 방 뒤에 핀이 서로 부딪치며 흩어진다
    hits = [(0.0, 1.0, pin(0.92)), (0.004, 0.9, pin(1.08)), (0.0, 0.8, thump(180, 80, 0.2, 22)), (0, 0.7, click(0.05, 80, 500, 7000))]
    for i in range(24):
        at = 0.012 + 0.62 * (i / 24) ** 1.7 + rng.uniform(0, 0.02)
        hits.append((at, float(0.85 * np.exp(-at * 3.4) * rng.uniform(0.5, 1)), pin(rng.uniform(0.84, 1.22), 0.16)))
    save('bowl_crash', mix(1.05, *hits), 0.92)
    save('bowl_drop', mix(0.4, (0, 1.0, thump(120, 55, 0.3, 16)), (0, 0.4, ring([(240, 1, 40), (520, 0.5, 70)], 0.15)), (0, 0.25, click(0.03, 130, 300, 2600)), (0.07, 0.25, thump(110, 60, 0.15, 30))), 0.8)
    # 구르는 소리: 널 위를 지나는 낮은 웅웅거림, 멀어지며 잦아든다
    n = 1.55
    t = T(n)
    roll = (rumble(n, 45, 240, 9.5) + 0.35 * rumble(n, 240, 900, 19)) * np.minimum(1, t / 0.08) * np.exp(-t * 0.55) * np.minimum(1, (n - t) / 0.35)
    save('bowl_roll', roll, 0.6)
    g = 0.9
    t = T(g)
    save('bowl_gutter', mix(1.0, (0, 0.9, thump(150, 70, 0.22, 20)), (0, 0.4, ring([(330, 1, 28), (760, 0.6, 45)], 0.25)), (0.05, 0.6, rumble(g - 0.05, 90, 620, 14) * np.exp(-T(g - 0.05) * 2.6))), 0.7)
    save('bowl_pit', mix(0.5, (0, 1.0, thump(105, 48, 0.35, 13)), (0, 0.35, click(0.12, 32, 90, 700)), (0.1, 0.3, thump(95, 50, 0.2, 24))), 0.75)
    # 기계: 막대가 내려와 쓸고, 핀을 내려놓는다 (62틱에 맞춘다)
    m = 3.0
    t = T(m)
    env = np.clip(np.minimum((t - 0.05) / 0.15, (2.75 - t) / 0.2), 0, 1)
    motor = (0.6 * np.sin(2 * np.pi * 96 * t + 0.8 * np.sin(2 * np.pi * 7 * t)) + 0.25 * np.sin(2 * np.pi * 193 * t) + 0.5 * rumble(m, 120, 900, 23)) * env
    sweep = [(0.55 + i * 0.06 + float(rng.uniform(0, 0.03)), 0.30, pin(float(rng.uniform(0.7, 0.9)), 0.12)) for i in range(7)]
    save('bowl_machine', mix(m, (0, 0.30, motor), (0.36, 0.6, thump(160, 85, 0.2, 24)), *sweep, (1.95, 0.35, thump(210, 120, 0.12, 40)), (2.62, 0.7, thump(150, 90, 0.18, 26)), (2.63, 0.35, pin(0.8, 0.12))), 0.5)
    fan = [(i * 0.085, 0.75, bell(f, 0.9)) for i, f in enumerate((523.25, 659.25, 784, 1046.5))]
    save('bowl_strike', mix(1.7, *fan, *[(0.38, 0.55, bell(f, 1.2)) for f in (1046.5, 1318.5, 1568)], (0.50, 0.4, bell(2093, 1.0))), 0.7)
    save('bowl_spare', mix(1.0, *[(i * 0.09, 0.75, bell(f, 0.8)) for i, f in enumerate((659.25, 880, 1174.7))]), 0.6)
