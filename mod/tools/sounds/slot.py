"""슬롯머신 소리 합성: 릴이 도는 소리와 릴 하나가 멈추는 '철컥'.

slot_spin: 릴 셋이 함께 출발해 SlotBlockEntity.REEL_STOP(26·36·46틱 = 1.3·1.8·2.3초)에 하나씩 멈춘다.
릴마다 (1) 띠가 롤러를 스치는 사각거림(대역 잡음을 무늬가 지나가는 빠르기로 떨게), (2) 작은 모터의 낮은 웅(110Hz 언저리),
(3) 멈추기 직전 느려지는 딸각 몇 번을 겹치고, 멈춘 릴의 몫은 그때 끊는다. 멈추는 '철컥'은 서버가 slot_stop 으로 따로 튼다.
서버는 릴이 출발하는 때(spinStart)에 이 소리를 튼다.

slot_stop: 멈춤쇠가 릴 톱니에 물리는 묵직한 '철컥' — 낮은 몸통 울림 + 쇠 딸깍 + 짧은 덜그럭. 릴마다 높이를 조금 올려 튼다.

    python tools/sounds/slot.py   # src/main/resources/assets/newyearcountdown/sounds/{slot_spin,slot_stop}.ogg (ffmpeg 필요)
"""
import os
import numpy as np
from clock import SR, OUT, bandnoise, write_ogg
from casino import norm
from wheel import burst, ring

STOPS = [1.3, 1.8, 2.3]


def spin():
    rng = np.random.default_rng(2028)
    dur = STOPS[-1] + 0.05
    n = int(dur * SR)
    t = np.arange(n) / SR
    y = np.zeros(n)
    for k, stop in enumerate(STOPS):
        # 출발 0.15초 동안 빨라지고, 멈추기 0.35초 전부터 조금 느려진다
        speed = np.clip(t / 0.15, 0, 1) * np.where(t > stop - 0.35, 1 - 0.45 * np.clip((t - stop + 0.35) / 0.35, 0, 1), 1)
        alive = (t < stop).astype(float) * np.clip((stop - t) / 0.01, 0, 1)
        rate = 26 + 3 * k                      # 초당 지나가는 무늬 수 (다 돌 때)
        phase = 2 * np.pi * np.cumsum(rate * speed) / SR
        flutter = 0.55 + 0.45 * np.cos(phase) ** 8
        y += 0.32 * bandnoise(n, 1400 + 300 * k, 6500, rng) * flutter * speed * alive
        y += 0.18 * np.sin(2 * np.pi * np.cumsum(95 + 18 * k + 30 * speed) / SR) * speed * alive
        y += 0.06 * np.sin(2 * np.pi * np.cumsum(2 * (95 + 18 * k + 30 * speed)) / SR) * speed * alive
        # 멈추기 직전 느려지는 딸각 넷
        for i, dt in enumerate([0.24, 0.15, 0.08, 0.03]):
            at = stop - dt
            y += 0.16 * burst(n, at, 1.0, (2600, 9000), 0.0012, rng, attack=0.0001)
            y += ring(n, at, 0.1, [(1900 + 120 * k + 60 * i, 0.004, 1.0)], rng)
    y *= np.clip(t / 0.03, 0, 1)
    y = np.tanh(1.4 * norm(y, 1.0)) / np.tanh(1.4)
    return norm(y, 0.7)


def stop():
    rng = np.random.default_rng(2029)
    n = int(0.42 * SR)
    t = np.arange(n) / SR
    y = np.zeros(n)
    # 멈춤쇠가 톱니에 물리는 쇠 딸깍
    y += 0.7 * burst(n, 0.0, 1.0, (2200, 11000), 0.0018, rng, attack=0.0001)
    y += ring(n, 0.0, 0.35, [(2870, 0.02, 1.0), (4410, 0.012, 0.6), (6230, 0.006, 0.3)], rng)
    # 릴 몸통이 받는 묵직한 '철'
    y += ring(n, 0.001, 1.0, [(118, 0.06, 1.0), (236, 0.03, 0.55), (410, 0.016, 0.35)], rng, attack=0.0006)
    y += 0.5 * burst(n, 0.001, 1.0, (150, 1800), 0.01, rng)
    # 살짝 되튀는 덜그럭 둘
    for i, at in enumerate([0.045, 0.075]):
        y += 0.22 / (i + 1) * burst(n, at, 1.0, (1800, 7000), 0.0014, rng, attack=0.0001)
        y += ring(n, at, 0.18 / (i + 1), [(160, 0.02, 1.0)], rng)
    y *= np.clip((0.42 - t) / 0.1, 0, 1)
    y = np.tanh(1.8 * norm(y, 1.0)) / np.tanh(1.8)
    return norm(y, 0.9)


if __name__ == '__main__':
    write_ogg(spin(), os.path.join(OUT, 'slot_spin.ogg'))
    write_ogg(stop(), os.path.join(OUT, 'slot_stop.ogg'))
    print('ok', OUT)
