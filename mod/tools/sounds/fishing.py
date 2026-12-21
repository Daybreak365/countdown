"""낚시 소리 합성 (물리 모형): 물방울은 공기방울의 울림(민나에르 진동수, 방울이 수면으로 오르며 음이 올라감), 릴은 톱니에 걸리는 멈춤쇠,
줄은 뜯은 줄, 방울은 낚싯대 끝에 단 놋쇠 방울.

    python tools/sounds/fishing.py   # src/main/resources/assets/newyearcountdown/sounds/fish_*.ogg 와 sounds.json 의 fish_* 항목 (ffmpeg 필요)

fish_drag · fish_creak 는 되풀이해서 트는 소리라 앞뒤가 이어진다.
"""
import json
import os
import numpy as np
from clock import SR, OUT, bandnoise, write_ogg
from casino import norm, chip
from wheel import burst, ring


def bubble(n, at, r_mm, amp, rng, xi=0.06):
    """반지름 r_mm 공기방울 하나: 진동수 3.26/r, 물에 잃는 힘으로 잦아들고, 떠오르며 음이 올라간다."""
    y = np.zeros(n)
    s = int(at * SR)
    if s >= n:
        return y
    r = r_mm / 1000
    f, d = 3.26 / r, 0.13 / r + 0.0072 * r ** -1.5
    t = np.arange(n - s) / SR
    y[s:] = amp * np.sin(2 * np.pi * f * (1 + 0.5 * xi * d * t) * t) * np.exp(-d * t) * np.clip(t / 0.0006, 0, 1)
    return y


def fizz(n, at, dur, count, amp, rng, lo=0.8, hi=5.0):
    """물이 튄 뒤 크고 작은 방울이 잇달아 터진다."""
    y = np.zeros(n)
    for _ in range(count):
        r = lo * (hi / lo) ** (rng.uniform() ** 1.6)
        y += bubble(n, at + dur * rng.uniform() ** 1.5, r, amp * (r / hi) ** 0.6 * rng.uniform(0.3, 1), rng, rng.uniform(0, 0.1))
    return y


def fade(y, sec=0.06):
    n = len(y)
    t = np.arange(n) / SR
    return y * np.clip((n / SR - t) / sec, 0, 1)


def loop(y, cross):
    """앞뒤를 cross 초 겹쳐 이어지는 되풀이 소리로."""
    c = int(cross * SR)
    w = np.sin(np.linspace(0, np.pi / 2, c)) ** 2
    head = y[:c] * w + y[-c:] * (1 - w)
    return np.concatenate([head, y[c:-c]])


def whoosh(n, at, dur, lo, hi, amp, rng):
    """대가 공기를 가르는 소리: 빨라질수록 높아지는 바람."""
    t = np.arange(n) / SR
    u = np.clip((t - at) / dur, 0, 1)
    env = np.sin(np.pi * u) ** 2
    y = np.zeros(n)
    bands = np.geomspace(lo, hi, 5)
    for k in range(4):
        w = np.exp(-((u * 3.4 - k) / 0.9) ** 2)
        y += w * bandnoise(n, bands[k], bands[k + 1] + 700, rng)
    return amp * env * y


def plop(seed):
    rng = np.random.default_rng(seed)
    n = int(0.55 * SR)
    y = burst(n, 0.0, 0.5, (700, 5200), 0.018, rng, 0.001)
    y += bubble(n, 0.028, rng.uniform(5.2, 6.4), 1.0, rng, 0.09) + bubble(n, 0.075, 3.4, 0.45, rng, 0.08)
    y += fizz(n, 0.05, 0.28, 22, 0.22, rng, 0.8, 3)
    return norm(fade(y), 0.7)


def nibble(seed):
    rng = np.random.default_rng(seed)
    n = int(0.28 * SR)
    y = bubble(n, 0.0, 2.7, 0.8, rng, 0.08) + bubble(n, 0.055, 2.1, 0.5, rng, 0.08)
    y += burst(n, 0.0, 0.18, (1200, 5000), 0.01, rng)
    y += bell(n, 0.01, 0.16, rng)
    return norm(fade(y), 0.55)


def bell(n, at, amp, rng):
    """낚싯대 끝의 작은 놋쇠 방울: 안의 구슬이 두어 번 부딪힌다."""
    y = np.zeros(n)
    for k, d in enumerate((0, 0.045, 0.10)):
        y += ring(n, at + d + rng.uniform(0, 0.006), amp * (0.9 - 0.25 * k),
                  [(3180, 0.16, 1.0), (4710, 0.10, 0.6), (6930, 0.05, 0.35), (8850, 0.03, 0.2)], rng, attack=0.0004)
    return y


def bite():
    """찌가 쑥 끌려 들어가는 꼴깍 소리와 방울 딸랑딸랑: 다른 데를 보고 있어도 안다."""
    rng = np.random.default_rng(5)
    n = int(1.0 * SR)
    y = bubble(n, 0.0, 9.5, 1.0, rng, 0.11) + bubble(n, 0.07, 6.2, 0.7, rng, 0.1) + burst(n, 0.0, 0.5, (500, 4200), 0.03, rng, 0.002)
    y += fizz(n, 0.05, 0.4, 30, 0.25, rng, 0.9, 4)
    for at in (0.02, 0.21, 0.40):
        y += bell(n, at, 0.62, rng)
    return norm(fade(y, 0.15), 0.85)


def pluck(n, at, f, decay, amp, rng, bright=0.5):
    """뜯은 줄 (카플러스-스트롱)."""
    y = np.zeros(n)
    s = int(at * SR)
    m = n - s
    p = max(2, int(SR / f))
    buf = rng.uniform(-1, 1, p)
    out = np.empty(m)
    g = 10 ** (-3 * p / SR / decay)
    for i in range(m):
        k = i % p
        out[i] = buf[k]
        buf[k] = g * ((1 - bright * 0.5) * buf[k] + bright * 0.5 * buf[(k + 1) % p])
    y[s:] = amp * out
    return y


def hook():
    rng = np.random.default_rng(7)
    n = int(0.5 * SR)
    y = whoosh(n, 0.0, 0.13, 600, 3600, 0.8, rng)
    y += pluck(n, 0.075, 196, 0.35, 0.55, rng) + ring(n, 0.075, 0.35, [(2400, 0.012, 1), (5200, 0.006, 0.6)], rng)
    return norm(fade(y), 0.7)


def ratchet(rate, count, modes, noise, wob, seed):
    """톱니를 넘는 멈춤쇠 count 번. 이음매에서 끊기지 않게 꼬리를 앞으로 감는다."""
    rng = np.random.default_rng(seed)
    n = int(count / rate * SR)
    y = np.zeros(n * 2)
    for k in range(count):
        a = 0.75 + 0.25 * np.sin(2 * np.pi * k / count * wob) + rng.uniform(-0.12, 0.12)
        at = (k + rng.uniform(-0.05, 0.05) + 0.1) / rate
        f = rng.uniform(0.97, 1.03)
        y += ring(n * 2, at, a, [(m * f, d, g) for m, d, g in modes], rng, attack=0.0002)
        y += burst(n * 2, at, a * noise, (2500, 9500), 0.0018, rng)
    return y[:n] + y[n:]


def heave(seed):
    """한 번 당기기: 낚싯대가 휙 올라가고, 릴이 드르륵 감기고, 물고기 무게가 손에 턱 걸린다."""
    rng = np.random.default_rng(seed)
    n = int(0.42 * SR)
    y = whoosh(n, 0.0, 0.14, 420, 2300, 0.55, rng)
    y += ring(n, 0.012, 0.75, [(92, 0.05, 1.0), (171, 0.03, 0.55), (318, 0.018, 0.3)], rng, attack=0.002)
    at, gap = 0.035, 0.017
    for k in range(9):   # 멈춤쇠가 톱니를 넘는다: 빨리 시작해 느려진다
        f = rng.uniform(0.96, 1.04)
        y += ring(n, at, 0.55 * (1 - 0.07 * k), [(1650 * f, 0.007, 1.0), (2980 * f, 0.004, 0.7), (640 * f, 0.012, 0.6)], rng, attack=0.0002)
        y += burst(n, at, 0.3 * (1 - 0.07 * k), (2500, 9500), 0.0018, rng)
        at += gap
        gap *= 1.13
    return norm(fade(y), 0.7)


def tick():
    """박자가 맞았다: 짧고 맑은 나무 막대 하나. 이어서 맞으면 음을 올려서 튼다."""
    rng = np.random.default_rng(43)
    n = int(0.22 * SR)
    return norm(fade(ring(n, 0.0, 1, [(1046.5, 0.055, 1.0), (2.76 * 1046.5, 0.02, 0.35), (3140 * 1.9, 0.007, 0.2)], rng, attack=0.0005)), 0.5)


def yank():
    """물고기가 확 달아난다: 줄이 물을 가르고, 릴이 점점 빨리 풀린다."""
    rng = np.random.default_rng(47)
    n = int(0.75 * SR)
    y = whoosh(n, 0.0, 0.32, 300, 3400, 0.8, rng) + burst(n, 0.0, 0.7, (200, 3000), 0.05, rng, 0.004)
    y += ring(n, 0.0, 0.8, [(74, 0.09, 1.0), (139, 0.05, 0.5)], rng, attack=0.004)
    at, rate = 0.02, 42.0
    while at < 0.6:
        a = 0.5 * min(1, at / 0.08) * min(1, (0.66 - at) / 0.2)
        y += ring(n, at, a, [(2350, 0.004, 1.0), (3900, 0.003, 0.7), (980, 0.006, 0.4)], rng, attack=0.0002)
        rate = min(105, rate * 1.05)
        at += 1 / rate
    y += fizz(n, 0.03, 0.45, 40, 0.3, rng, 0.7, 5)
    return norm(fade(y, 0.12), 0.8)


def shake():
    """머리를 턴다: 투둑! 줄이 두 번 팽팽하게 뜯긴다."""
    rng = np.random.default_rng(53)
    n = int(0.4 * SR)
    y = np.zeros(n)
    for at, a in ((0.0, 1.0), (0.075, 0.75)):
        y += ring(n, at, a, [(118, 0.035, 1.0), (236, 0.02, 0.5), (880, 0.006, 0.35)], rng, attack=0.001)
        y += pluck(n, at, 147, 0.16, 0.5 * a, rng, 0.6) + burst(n, at, 0.35 * a, (900, 6000), 0.006, rng)
    return norm(fade(y), 0.75)


def drag():
    """물고기가 줄을 끌고 나간다: 지이이익."""
    y = ratchet(74, 60, [(2350, 0.004, 1.0), (3900, 0.003, 0.7), (980, 0.006, 0.4)], 0.6, 2, 12)
    return norm(y, 0.5)


def creak():
    """줄이 끊어질 듯 팽팽하다: 붙었다 미끄러지는 삐걱임."""
    rng = np.random.default_rng(13)
    n = int(1.5 * SR)
    y = np.zeros(n)
    at = 0.0
    while at < 1.48:
        f = 1 + 0.35 * np.sin(2 * np.pi * at / 0.75) + rng.uniform(-0.08, 0.08)
        y += ring(n, at, rng.uniform(0.5, 1), [(410, 0.012, 1.0), (890, 0.008, 0.7), (1720, 0.005, 0.4)], rng, attack=0.0008)
        at += 1 / (92 * f)
    y += 0.10 * bandnoise(n, 900, 3200, rng)
    return norm(loop(y, 0.25), 0.45)


def snap():
    rng = np.random.default_rng(17)
    n = int(0.7 * SR)
    y = burst(n, 0.0, 1.0, (1200, 12000), 0.008, rng) + ring(n, 0.0, 0.7, [(1900, 0.010, 1), (720, 0.02, 0.8)], rng)
    y += pluck(n, 0.004, 110, 0.4, 0.6, rng, 0.7) + whoosh(n, 0.03, 0.24, 500, 3000, 0.5, rng)
    return norm(fade(y), 0.8)


def splash():
    rng = np.random.default_rng(19)
    n = int(1.25 * SR)
    t = np.arange(n) / SR
    y = 0.9 * bandnoise(n, 250, 6500, rng) * np.clip(t / 0.02, 0, 1) * np.exp(-t / 0.12)
    y += 0.4 * bandnoise(n, 1500, 9000, rng) * np.clip((t - 0.05) / 0.12, 0, 1) * np.exp(-np.clip(t - 0.17, 0, None) / 0.22)
    y += bubble(n, 0.02, 11, 0.9, rng, 0.1) + bubble(n, 0.10, 8, 0.6, rng, 0.1)
    y += fizz(n, 0.06, 0.85, 110, 0.35, rng, 0.7, 5)
    return norm(fade(y, 0.2), 0.8)


def flop():
    rng = np.random.default_rng(23)
    n = int(0.6 * SR)
    y = np.zeros(n)
    for at, a in ((0.0, 1.0), (0.14, 0.75), (0.25, 0.55), (0.34, 0.35)):
        y += burst(n, at, a, (250, 2600), 0.016, rng, 0.0012) + ring(n, at, 0.6 * a, [(170, 0.02, 1), (330, 0.012, 0.6)], rng)
        y += fizz(n, at, 0.05, 5, 0.2 * a, rng, 0.8, 2.5)
    return norm(fade(y), 0.65)


def bars(n, at, f, amp, rng, long=1.0):
    """글로켄슈필 막대 하나."""
    return ring(n, at, amp, [(f, 0.42 * long, 1.0), (2.756 * f, 0.13 * long, 0.32), (5.404 * f, 0.05 * long, 0.13)], rng, attack=0.0008)


def catch():
    rng = np.random.default_rng(29)
    n = int(0.9 * SR)
    y = bars(n, 0.0, 1046.5, 0.8, rng) + bars(n, 0.10, 1568.0, 0.9, rng)
    return norm(fade(y, 0.2), 0.5)


def catch_fine():
    rng = np.random.default_rng(31)
    n = int(1.4 * SR)
    y = sum(bars(n, 0.09 * i, f, 0.8, rng, 1.2) for i, f in enumerate((784.0, 1046.5, 1318.5, 1568.0)))
    y += 0.35 * bars(n, 0.36, 2093.0, 0.8, rng)
    return norm(fade(y, 0.3), 0.6)


def catch_legend():
    """귀한 물고기: 낮은 종이 깔리고 막대가 달려 올라가 화음으로 멎는다."""
    rng = np.random.default_rng(37)
    n = int(3.2 * SR)
    t = np.arange(n) / SR
    y = ring(n, 0.0, 0.9, [(196, 1.4, 1.0), (393, 0.9, 0.5), (523, 0.7, 0.35), (786, 0.4, 0.2)], rng, attack=0.004)
    run = (523.25, 659.25, 784.0, 1046.5, 1318.5, 1568.0, 2093.0)
    for i, f in enumerate(run):
        y += bars(n, 0.10 + 0.075 * i, f, 0.55 + 0.03 * i, rng, 1.5)
    for f in (1046.5, 1318.5, 1568.0, 2093.0):
        y += bars(n, 0.74, f, 0.55, rng, 2.6)
    for i in range(46):
        y += ring(n, 0.75 + 1.7 * rng.uniform() ** 1.3, 0.06 * rng.uniform(0.4, 1), [(rng.uniform(4200, 9800), 0.09, 1.0)], rng, attack=0.001)
    y *= np.clip((t[-1] - t) / 0.6, 0, 1)
    return norm(y, 0.7)


def sell():
    """저울 접시에 턱 놓이고, 칩이 우르르."""
    rng = np.random.default_rng(41)
    n = int(1.2 * SR)
    y = ring(n, 0.0, 0.9, [(240, 0.05, 1.0), (610, 0.05, 0.6), (1480, 0.07, 0.35), (2650, 0.05, 0.2)], rng)
    y += 0.7 * burst(n, 0.0, 0.8, (250, 2500), 0.02, rng)
    c = chip()
    for k, at in enumerate((0.26, 0.34, 0.41, 0.49, 0.56, 0.66)):
        s = int(at * SR)
        m = min(len(c), n - s)
        y[s:s + m] += c[:m] * rng.uniform(0.45, 0.8)
    return norm(fade(y, 0.1), 0.75)


# 이름: (만드는 함수들, 들리는 거리)
SOUNDS = {
    'fish_plop': ([lambda: plop(3), lambda: plop(4)], 14), 'fish_nibble': ([lambda: nibble(8), lambda: nibble(9)], 14),
    'fish_bite': ([bite], 20), 'fish_hook': ([hook], 14), 'fish_heave': ([lambda: heave(61), lambda: heave(62), lambda: heave(63)], 10), 'fish_tick': ([tick], 8),
    'fish_yank': ([yank], 12), 'fish_shake': ([shake], 10), 'fish_drag': ([drag], 8), 'fish_creak': ([creak], 8),
    'fish_snap': ([snap], 16), 'fish_splash': ([splash], 20), 'fish_flop': ([flop], 12), 'fish_catch': ([catch], 12),
    'fish_catch_fine': ([catch_fine], 16), 'fish_catch_legend': ([catch_legend], 32), 'fish_sell': ([sell], 14),
}

if __name__ == '__main__':
    path = os.path.join(os.path.dirname(OUT), 'sounds.json')
    with open(path, encoding='utf8') as f:
        table = json.load(f)
    for name in [k for k in table if k.startswith('fish_') and k not in SOUNDS]:
        del table[name]
    for name, (makers, far) in SOUNDS.items():
        files = [name if len(makers) == 1 else f'{name}_{i + 1}' for i in range(len(makers))]
        for file, make in zip(files, makers):
            write_ogg(make(), os.path.join(OUT, file + '.ogg'))
        table[name] = {'sounds': [{'name': f'newyearcountdown:{file}', 'stream': False, 'attenuation_distance': far} for file in files]}
    with open(path, 'w', encoding='utf8', newline='\n') as f:
        json.dump(table, f, ensure_ascii=False, indent=2)
        f.write('\n')
    print('ok', len(SOUNDS), OUT)
