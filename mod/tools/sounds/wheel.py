"""돌림판 소리 합성: 가죽 바늘이 휠의 금 못에 걸렸다 튕기는 '딱'(네 가지)과 레버를 당기는 소리.

fortune_wheel_tick_{1..4}: 못 하나가 지날 때마다 클라이언트(WheelClient.tick)가 넷 중 하나를 높이를 조금씩 바꿔 튼다.
찰지게 들리도록 (1) 0.3ms 안에 솟는 단단한 '딱'(높은 대역 잡음 + 짧은 나무 울림), (2) 그 밑을 받치는 짧은 저음 '톡'(무게),
(3) 18~24ms 뒤 바늘 끝이 못을 넘어 판을 '틱' 하고 치는 작은 되튐을 겹친다. 빨리 돌 때 촘촘히 겹쳐도 뭉개지지 않게 75ms 안에 끝낸다.
마지막에 살짝 눌러(tanh) 소리를 단단하게 만든다.

wheel_lever: 레버를 당기면 톱니가 드르륵 걸리고, 바닥에 '덜컥' 걸쇠가 물리고, 용수철이 '도잉' 하고 감기며 되돌아가 '톡' 멈춘다.
WheelBlockEntity 의 LEVER_DELAY(5틱 = 0.25초)에 맞춰 덜컥이 0.22초에 온다.

    python tools/sounds/wheel.py   # src/main/resources/assets/newyearcountdown/sounds/{fortune_wheel_tick_1..4,wheel_lever}.ogg (ffmpeg 필요)
"""
import os
import numpy as np
from clock import SR, OUT, bandnoise, write_ogg
from casino import norm


def burst(n, start, amp, band, decay, rng, attack=0.0003):
    """start 초에 band 대역 잡음 한 번 (지수 감쇠)."""
    y = np.zeros(n)
    s = int(start * SR)
    if s >= n:
        return y
    t = np.arange(n - s) / SR
    y[s:] = amp * bandnoise(n - s, band[0], band[1], rng) * np.exp(-t / decay) * np.clip(t / attack, 0, 1)
    return y


def ring(n, start, amp, modes, rng, attack=0.0003, glide=0.0):
    """start 초에 감쇠 사인파 묶음 [(주파수, 감쇠초, 세기)]. glide 는 초당 주파수 비율 변화(음이면 내려감)."""
    y = np.zeros(n)
    s = int(start * SR)
    if s >= n:
        return y
    t = np.arange(n - s) / SR
    for f, d, a in modes:
        ph = rng.uniform(0, 6.28)
        inst = f * (1 + glide * t)
        y[s:] += a * np.sin(2 * np.pi * np.cumsum(inst) / SR + ph) * np.exp(-t / d)
    y[s:] *= np.clip(t / attack, 0, 1)
    return amp * y


def tick(seed, body, snap_band):
    rng = np.random.default_rng(seed)
    n = int(0.075 * SR)
    t = np.arange(n) / SR
    # 1) 단단한 '딱': 높은 대역 잡음이 2ms 안에 꺼지고, 그 위에 짧은 나무 울림 셋
    y = burst(n, 0.0, 1.0, snap_band, 0.0019, rng, attack=0.00012)
    y += ring(n, 0.0, 0.85, [(body, 0.0085, 1.0), (body * 2.07, 0.0045, 0.45), (body * 3.3, 0.0022, 0.25)], rng, attack=0.0002)
    # 2) 밑을 받치는 저음 '톡' (가죽이 못을 누르는 무게)
    y += ring(n, 0.0004, 0.55, [(185 + body * 0.04, 0.011, 1.0)], rng, attack=0.0008)
    # 3) 바늘 끝이 못을 넘어 판을 치는 작은 되튐 '틱'
    back = 0.018 + rng.uniform(0, 0.006)
    y += 0.1 * burst(n, back, 1.0, (2500, 9000), 0.0012, rng, attack=0.0001)
    y += ring(n, back, 0.06, [(body * 1.4, 0.004, 1.0)], rng)
    y *= np.clip((0.075 - t) / 0.02, 0, 1)
    y = np.tanh(1.7 * norm(y, 1.0)) / np.tanh(1.7)
    return norm(y, 0.9)


def lever():
    rng = np.random.default_rng(2027)
    n = int(0.95 * SR)
    t = np.arange(n) / SR
    y = np.zeros(n)
    # 손잡이를 잡아 내리는 가죽·나무 마찰 (약하게)
    y += 0.12 * bandnoise(n, 400, 3000, rng) * np.exp(-((t - 0.09) / 0.08) ** 2)
    # 톱니 드르륵: 점점 빨라지는 다섯 번
    for i, at in enumerate([0.015, 0.07, 0.115, 0.155, 0.19]):
        y += 0.42 * burst(n, at, 1.0, (2800, 11000), 0.0016, rng, attack=0.0001)
        y += ring(n, at, 0.28, [(3350 + 140 * i, 0.006, 1.0), (5100, 0.003, 0.5)], rng)
        y += ring(n, at, 0.22, [(640, 0.006, 1.0)], rng)
    # 바닥에 걸쇠가 물리는 '덜컥': 묵직한 저음 + 짧은 쇠 울림
    clunk = 0.22
    y += ring(n, clunk, 1.0, [(96, 0.07, 1.0), (210, 0.035, 0.7), (430, 0.018, 0.45)], rng, attack=0.0006)
    y += 0.75 * burst(n, clunk, 1.0, (180, 2600), 0.012, rng)
    y += ring(n, clunk + 0.002, 0.3, [(1180, 0.09, 1.0), (2710, 0.05, 0.6), (4020, 0.03, 0.35)], rng)
    # 용수철이 감기며 되돌아가는 '도잉' (가까운 두 음이 맥놀이, 조금씩 내려간다)
    spring = 0.30
    y += ring(n, spring, 0.2, [(470, 0.18, 1.0), (478, 0.18, 0.8), (940, 0.08, 0.3)], rng, attack=0.01, glide=-0.35)
    y += 0.08 * bandnoise(n, 1500, 6000, rng) * np.exp(-np.clip(t - spring, 0, None) / 0.05) * (t > spring)
    # 멈춤쇠에 '톡'
    stop = 0.58
    y += ring(n, stop, 0.45, [(170, 0.03, 1.0), (520, 0.012, 0.5)], rng, attack=0.0005)
    y += 0.3 * burst(n, stop, 1.0, (600, 5000), 0.004, rng)
    y *= np.clip((0.95 - t) / 0.12, 0, 1)
    y = np.tanh(1.6 * norm(y, 1.0)) / np.tanh(1.6)
    return norm(y, 0.88)


if __name__ == '__main__':
    variants = [(61, 1720, (3000, 12000)), (67, 1610, (2800, 11000)), (71, 1840, (3200, 12500)), (73, 1550, (2600, 10500))]
    for i, (seed, body, band) in enumerate(variants, 1):
        write_ogg(tick(seed, body, band), os.path.join(OUT, f'fortune_wheel_tick_{i}.ogg'))
    write_ogg(lever(), os.path.join(OUT, 'wheel_lever.ogg'))
    print('ok', OUT)
