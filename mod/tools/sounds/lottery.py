"""복권 소리 합성 (판매대와 긁는 화면).

lottery_scratch_1~4  은박을 동전으로 긁는 짧은 사각 (0.09~0.13초). 화면이 긁는 빠르기에 맞춰 높이·세기를 바꿔 이어 튼다.
                     거친 대역 잡음(2~9kHz)을 불규칙하게 떨게 하고, 종이 판이 울리는 1.2kHz 언저리를 살짝 더한다.
lottery_reveal       칸 하나가 다 드러날 때의 맑은 '딸랑' (높은 사인 둘, 빠른 감쇠).
lottery_heart        하나만 더 맞으면 되는 순간의 두근 (쿵-쿵, 낮은 울림).
lottery_win          작은 당첨: 종소리 아르페지오 도-미-솔-도.
lottery_big          큰 당첨: 아르페지오 둘 + 반짝이는 화음.
lottery_bell         계산대 탁상 종 '띵~' (금속 종의 어긋난 배음 + 때리는 딸깍).
lottery_tear         복권을 묶음에서 뜯어 건네는 종이 소리 (자잘한 찢김 여러 번).
lottery_stamp        빙고판에 도장 찍는 '탁' (낮은 퉁 + 종이 철썩).

    python tools/sounds/lottery.py   # src/main/resources/assets/newyearcountdown/sounds/lottery_*.ogg (ffmpeg 필요)
"""
import os
import numpy as np
from clock import SR, OUT, bandnoise, write_ogg
from casino import norm
from wheel import burst, ring


def scratch(seed):
    rng = np.random.default_rng(300 + seed)
    dur = 0.09 + 0.012 * seed
    n = int(dur * SR)
    t = np.arange(n) / SR
    y = bandnoise(n, 2000, 9000, rng) * 0.8 + 0.35 * bandnoise(n, 900, 2600, rng)
    # 동전 모서리가 은박 알갱이를 하나씩 튕기는 떨림: 120~220Hz 로 불규칙하게
    rate = 140 + 25 * seed + 40 * rng.standard_normal(n).cumsum() / np.sqrt(n)
    phase = 2 * np.pi * np.cumsum(np.clip(rate, 90, 260)) / SR
    grit = 0.45 + 0.55 * np.abs(np.sin(phase)) ** 3
    y *= grit
    # 종이 판 울림
    y += ring(n, 0.0, 0.12, [(1150 + 60 * seed, 0.03, 1.0), (2300 + 90 * seed, 0.015, 0.4)], rng)
    env = np.clip(t / 0.012, 0, 1) * np.clip((dur - t) / 0.03, 0, 1)
    return norm(y * env, 0.62)


def reveal():
    rng = np.random.default_rng(41)
    n = int(0.45 * SR)
    y = ring(n, 0.0, 1.0, [(2637, 0.12, 1.0), (3951, 0.08, 0.5), (5274, 0.05, 0.25)], rng, attack=0.0008)
    y += ring(n, 0.06, 0.6, [(3520, 0.1, 1.0), (5274, 0.06, 0.3)], rng, attack=0.0008)
    y += 0.12 * burst(n, 0.0, 1.0, (4000, 12000), 0.004, rng)
    return norm(y, 0.6)


def heart():
    rng = np.random.default_rng(52)
    n = int(0.75 * SR)
    t = np.arange(n) / SR
    y = np.zeros(n)
    for at, amp in [(0.0, 1.0), (0.2, 0.7)]:
        s = int(at * SR)
        m = n - s
        tt = np.arange(m) / SR
        f = 62 * (1 + 0.6 * np.exp(-tt / 0.02))
        thump = np.sin(2 * np.pi * np.cumsum(f) / SR) * np.exp(-tt / 0.07) * np.clip(tt / 0.004, 0, 1)
        y[s:] += amp * thump
        y += amp * 0.15 * burst(n, at, 1.0, (80, 400), 0.02, rng)
    y = np.tanh(1.6 * y)
    return norm(y, 0.8)


def chime(n, at, freq, amp, rng, decay=0.35):
    return ring(n, at, amp, [(freq, decay, 1.0), (freq * 2.0, decay * 0.5, 0.35), (freq * 3.01, decay * 0.3, 0.15), (freq * 4.2, decay * 0.2, 0.08)],
                rng, attack=0.002)


def win():
    rng = np.random.default_rng(63)
    n = int(1.1 * SR)
    y = np.zeros(n)
    notes = [1046.5, 1318.5, 1568.0, 2093.0]
    for i, f in enumerate(notes):
        y += chime(n, i * 0.09, f, 0.8 if i < 3 else 1.0, rng, decay=0.4 if i == 3 else 0.25)
    y += 0.08 * burst(n, 0.27, 1.0, (6000, 14000), 0.25, rng, attack=0.01)
    return norm(y, 0.7)


def big():
    rng = np.random.default_rng(74)
    n = int(2.4 * SR)
    y = np.zeros(n)
    up = [784.0, 1046.5, 1318.5, 1568.0, 2093.0, 2637.0]
    for i, f in enumerate(up):
        y += chime(n, i * 0.08, f, 0.7, rng, decay=0.3)
    for i, f in enumerate([1046.5, 1318.5, 1568.0, 2093.0]):
        y += chime(n, 0.6 + i * 0.012, f, 0.9, rng, decay=0.9)
        y += chime(n, 1.15 + i * 0.012, f * 1.0, 0.7, rng, decay=1.0)
    # 반짝이 (높은 딸랑 여럿)
    for k in range(18):
        at = 0.55 + rng.uniform(0, 1.4)
        y += chime(n, at, rng.choice([3136.0, 3520.0, 4186.0, 4699.0]), 0.18, rng, decay=0.12)
    y += 0.06 * burst(n, 0.55, 1.0, (7000, 15000), 0.8, rng, attack=0.05)
    t = np.arange(n) / SR
    y *= np.clip((2.4 - t) / 0.4, 0, 1)
    return norm(y, 0.75)


def desk_bell():
    rng = np.random.default_rng(85)
    n = int(1.8 * SR)
    # 탁상 종: 어긋난 배음 (돔 종) + 누름쇠 딸깍
    y = ring(n, 0.004, 1.0, [(2180, 0.9, 1.0), (5320, 0.45, 0.45), (8930, 0.22, 0.2), (2192, 0.9, 0.5), (11800, 0.1, 0.08)], rng, attack=0.0006)
    y += 0.5 * burst(n, 0.0, 1.0, (3000, 12000), 0.0025, rng, attack=0.0001)
    y += ring(n, 0.0, 0.2, [(420, 0.02, 1.0)], rng)
    t = np.arange(n) / SR
    y *= 1 + 0.08 * np.sin(2 * np.pi * 5.5 * t) * np.clip(t / 0.2, 0, 1)    # 살짝 맥놀이
    return norm(y, 0.7)


def tear():
    rng = np.random.default_rng(96)
    n = int(0.42 * SR)
    t = np.arange(n) / SR
    y = np.zeros(n)
    at = 0.0
    while at < 0.28:
        y += rng.uniform(0.3, 1.0) * burst(n, at, 1.0, (1500, 9000), rng.uniform(0.002, 0.006), rng, attack=0.0002)
        at += rng.uniform(0.006, 0.02)
    y += 0.35 * bandnoise(n, 800, 5000, rng) * np.clip(t / 0.02, 0, 1) * np.clip((0.3 - t) / 0.05, 0, 1)
    # 마지막에 종이를 탁 건네는 소리
    y += 0.5 * burst(n, 0.31, 1.0, (300, 3000), 0.02, rng)
    return norm(y, 0.6)


def stamp():
    rng = np.random.default_rng(107)
    n = int(0.3 * SR)
    t = np.arange(n) / SR
    f = 120 * (1 + 0.8 * np.exp(-t / 0.01))
    y = np.sin(2 * np.pi * np.cumsum(f) / SR) * np.exp(-t / 0.05) * np.clip(t / 0.002, 0, 1)
    y += 0.6 * burst(n, 0.0, 1.0, (600, 6000), 0.012, rng, attack=0.0003)
    y += 0.15 * burst(n, 0.03, 1.0, (1500, 7000), 0.03, rng)    # 인주가 떨어지는 쩍
    return norm(np.tanh(1.5 * y), 0.75)


if __name__ == '__main__':
    for i in range(1, 5):
        write_ogg(scratch(i), os.path.join(OUT, 'lottery_scratch_%d.ogg' % i))
    write_ogg(reveal(), os.path.join(OUT, 'lottery_reveal.ogg'))
    write_ogg(heart(), os.path.join(OUT, 'lottery_heart.ogg'))
    write_ogg(win(), os.path.join(OUT, 'lottery_win.ogg'))
    write_ogg(big(), os.path.join(OUT, 'lottery_big.ogg'))
    write_ogg(desk_bell(), os.path.join(OUT, 'lottery_bell.ogg'))
    write_ogg(tear(), os.path.join(OUT, 'lottery_tear.ogg'))
    write_ogg(stamp(), os.path.join(OUT, 'lottery_stamp.ogg'))
    print('ok', OUT)
