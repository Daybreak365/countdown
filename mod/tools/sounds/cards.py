"""블랙잭 카드 소리 합성.

card_deal_{1..4}: 슈 입구에서 카드를 밀어 내 펠트 위로 미끄러뜨리는 소리. 종이가 슈 입구를 긁는 짧은 '스윽'(높은 대역 잡음,
  0.1초 남짓 커졌다 줄어듦) 끝에 카드가 펠트에 닿는 부드러운 '톡'(낮은 대역 잡음 + 짧은 울림)이 붙는다.
card_flip_{1,2}: 카드를 뒤집는 '착' — 종이 가장자리가 튕기는 아주 짧은 높은 잡음 두 번.
card_shuffle: 리플 셔플 — 두 더미의 카드 끝이 차례로 떨어지는 작은 딸깍이 점점 빨라지다 '드르륵' 하고, 마지막에 더미를 탁탁 맞춘다.

    python tools/sounds/cards.py   # src/main/resources/assets/newyearcountdown/sounds/card_*.ogg (ffmpeg 필요)
"""
import os
import numpy as np
from clock import SR, OUT, bandnoise, write_ogg
from casino import norm


def env(n, attack, decay):
    t = np.arange(n) / SR
    return np.clip(t / max(attack, 1e-5), 0, 1) * np.exp(-t / decay)


def place(y, start, part):
    s = int(start * SR)
    if s >= len(y):
        return
    e = min(len(y), s + len(part))
    y[s:e] += part[:e - s]


def deal(seed):
    rng = np.random.default_rng(seed)
    dur = 0.2 + rng.uniform(0, 0.04)
    n = int(dur * SR)
    y = np.zeros(n)
    # 스윽: 0.11 ~ 0.14초 동안 부풀었다 줄어드는 종이 마찰 (대역이 살짝 내려간다)
    slide = 0.11 + rng.uniform(0, 0.03)
    m = int(slide * SR)
    t = np.arange(m) / m
    shape = np.sin(np.pi * t) ** 1.6
    hi = bandnoise(m, 2600, 9000, rng) * 0.8 + bandnoise(m, 1200, 3200, rng) * 0.35
    place(y, 0.0, hi * shape)
    # 톡: 펠트에 닿는 소리
    land = slide - 0.012
    k = int(0.05 * SR)
    thump = bandnoise(k, 180, 900, rng) * env(k, 0.0008, 0.011) * 0.9
    tt = np.arange(k) / SR
    thump += 0.35 * np.sin(2 * np.pi * (240 + rng.uniform(-20, 20)) * tt) * env(k, 0.0006, 0.009)
    place(y, land, thump)
    tail = np.clip((dur - np.arange(n) / SR) / 0.03, 0, 1)
    return norm(y * tail, 0.85)


def flip(seed):
    rng = np.random.default_rng(seed)
    n = int(0.09 * SR)
    y = np.zeros(n)
    k = int(0.02 * SR)
    place(y, 0.0, bandnoise(k, 2000, 8000, rng) * env(k, 0.0004, 0.0035))
    place(y, 0.012 + rng.uniform(0, 0.006), 0.55 * bandnoise(k, 1500, 6000, rng) * env(k, 0.0003, 0.003))
    place(y, 0.03, 0.4 * bandnoise(k, 200, 1200, rng) * env(k, 0.0008, 0.006))
    return norm(y, 0.8)


def shuffle(seed=7):
    rng = np.random.default_rng(seed)
    dur = 1.3
    n = int(dur * SR)
    y = np.zeros(n)
    # 리플: 0.05 ~ 0.85초, 딸깍 간격이 18ms 에서 6ms 로
    t = 0.05
    while t < 0.85:
        gap = 0.018 - 0.012 * (t - 0.05) / 0.8 + rng.uniform(-0.002, 0.002)
        k = int(0.012 * SR)
        amp = 0.35 + 0.4 * rng.random()
        place(y, t, amp * bandnoise(k, 2200, 9000, rng) * env(k, 0.0002, 0.0018))
        t += max(0.004, gap)
    # 드르륵 위로 깔리는 종이 바람
    m = int(0.8 * SR)
    w = np.sin(np.pi * np.arange(m) / m) ** 2
    place(y, 0.05, 0.12 * bandnoise(m, 1500, 6000, rng) * w)
    # 더미 맞추기: 탁, 탁
    for st in (1.0, 1.14):
        k = int(0.05 * SR)
        place(y, st, 0.9 * bandnoise(k, 250, 1600, rng) * env(k, 0.0006, 0.008))
    return norm(y, 0.85)


if __name__ == '__main__':
    os.makedirs(OUT, exist_ok=True)
    for i in range(4):
        write_ogg(deal(100 + i), os.path.join(OUT, f'card_deal_{i + 1}.ogg'))
    for i in range(2):
        write_ogg(flip(200 + i), os.path.join(OUT, f'card_flip_{i + 1}.ogg'))
    write_ogg(shuffle(), os.path.join(OUT, 'card_shuffle.ogg'))
    print('cards: card_deal_1..4, card_flip_1..2, card_shuffle')
