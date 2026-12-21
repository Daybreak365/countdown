"""겨울 낚시 물고기의 복셀 모델을 만든다 (이 세상 물고기 + 없는 물고기 + 물건).

  python -X utf8 tools/fishing/fish.py            # assets/newyearcountdown/fish/<id>.json
  python -X utf8 tools/fishing/fish.py --sheet 파일.png [id ...]   # 미리보기만
"""
import math
import os
import random
import sys

sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
from voxel import Model, glow, hsv, mix, ramp, render, shade  # noqa: E402

OUT = os.path.join(os.path.dirname(os.path.abspath(__file__)), "..", "..", "src", "main", "resources", "assets", "newyearcountdown", "fish")
WHITE, INK = (246, 248, 250), (20, 20, 26)


def noise(x, y, z=0, seed=0):
    n = (x * 374761393 + y * 668265263 + z * 1274126177 + seed * 974711) & 0xFFFFFFFF
    n = ((n ^ (n >> 13)) * 1274126177) & 0xFFFFFFFF
    return ((n ^ (n >> 16)) & 1023) / 1023


def scales(c, x, y, k=0.07):
    """비늘 결: 어긋난 바둑판으로 살짝 밝고 어둡게."""
    return shade(c, 1 + k if (x + (y // 1) * 1) % 3 == 0 else 1 - k * 0.4 if (x + y) % 3 == 1 else 1)


def countershade(back, side, belly, k=0.07, line=None):
    """등은 짙고 배는 흰 보통 물고기 색."""
    def f(u, v, s, x, y, z):
        c = ramp([(-1, belly), (-0.45, belly), (-0.05, side), (0.45, mix(side, back, 0.6)), (0.75, back)], v)
        if line and abs(v - 0.08) < 0.09 and 0.22 < u:
            c = line
        return scales(c, x, y, k)
    return f


def rays(root, tip, step=2, dark=0.86):
    """지느러미 줄기."""
    def f(a, x, y):
        c = mix(root, tip, a)
        return shade(c, dark) if x % step == 0 else c
    return f


def tail(m, x, y, up, down, back, notch, root, tip, thick=0):
    """꼬리지느러미: (x, y) 에서 뒤로 back, 위로 up, 아래로 down, 가운데가 notch 만큼 파인다."""
    def paint(a, xx, yy):
        t = (xx - x) / max(1, back)
        c = mix(root, tip, t)
        return shade(c, 0.86) if (yy - y) % 2 == 0 else c
    m.fin([(x, y + 1.2), (x + back * 0.55, y + up * 0.8), (x + back, y + up), (x + back - notch, y), (x + back, y - down), (x + back * 0.55, y - down * 0.8), (x, y - 1.2)],
          paint, thick=thick)


def gill(m, x, y0, y1, c):
    """아가미 줄."""
    for y in range(int(y0), int(y1) + 1):
        dx = 1 if abs(y - (y0 + y1) / 2) < (y1 - y0) / 4 else 0
        z = m.side(x + dx, y)
        if z > 0:
            m.pair(x + dx, y, z, c)


def mouth(m, x, y, c, n=2):
    for i in range(n):
        z = m.side(x + i, y)
        if z >= 0:
            m.pair(x + i, y, z, c)


# ==================================================================== 이 세상 물고기

def smelt():
    m = Model()
    back, side, belly = (120, 138, 128), (196, 210, 210), (236, 242, 242)
    m.body([(0, 4.4, 5.6, 0.6), (4, 3, 7, 1.6), (12, 2, 8.4, 2.2), (22, 2.6, 7.6, 1.8), (30, 4.2, 6.2, 0.8)],
           lambda u, v, s, x, y, z: (222, 232, 240) if abs(v - 0.1) < 0.14 else countershade(back, side, belly)(u, v, s, x, y, z))
    m.eye(3, 6, size=1)
    tail(m, 30, 5, 5, 5, 6, 3, (190, 200, 196), (160, 172, 170))
    m.fin([(14, 8), (16, 12), (19, 8)], rays((190, 200, 196), (150, 160, 156)))
    m.fin([(25, 7), (26, 9), (28, 7)], rays((190, 200, 196), (150, 160, 156)))
    m.fin([(19, 2), (21, -1), (26, 3)], rays((170, 180, 176), (210, 218, 216)))
    m.side_fin([(8, 0), (9, 3), (12, 0)], rays((200, 208, 206), (170, 180, 180)), 4)
    return m


def chub():
    m = Model()
    back, belly = (92, 112, 104), (240, 240, 232)

    def paint(u, v, s, x, y, z):
        c = countershade(back, (150, 196, 200), belly)(u, v, s, x, y, z)
        if 0.24 < u < 0.92 and -0.5 < v < 0.6 and (x // 3) % 2 == 0:
            c = mix(c, (80, 170, 190) if v > 0 else (238, 140, 104), 0.72)
        return c
    m.body([(0, 4, 6, 0.7), (4, 2.4, 7.8, 1.9), (12, 1, 9.4, 2.6), (21, 2, 8, 2), (29, 4, 6.4, 0.9)], paint)
    m.eye(3, 6, size=1)
    tail(m, 29, 5, 6, 6, 7, 4, (210, 170, 130), (150, 160, 150))
    m.fin([(12, 9), (14, 14), (19, 8)], rays((236, 160, 110), (150, 150, 140)))
    m.fin([(16, 1), (17, -5), (24, -4), (25, 2)], rays((240, 170, 120), (236, 120, 84)))
    m.side_fin([(8, 0), (9, 4), (12, 0)], rays((236, 170, 120), (230, 200, 170)), 4)
    return m


def crucian():
    m = Model()
    back, side, belly = (92, 90, 60), (168, 154, 92), (230, 214, 158)
    m.body([(0, 6, 8, 0.8), (4, 3.4, 11, 2.6), (12, 1, 15.6, 3.8), (20, 1.6, 14, 3.4), (28, 5, 10, 1.4)], countershade(back, side, belly, 0.12))
    m.eye(4, 8, size=2)
    gill(m, 8, 5, 12, (120, 108, 64))
    mouth(m, 0, 6, (120, 90, 60))
    tail(m, 28, 7.5, 7, 7, 8, 3, (140, 124, 72), (108, 96, 60))
    m.fin([(10, 15), (12, 20), (18, 18), (24, 12)], rays((140, 126, 74), (98, 90, 58)))
    m.fin([(20, 2), (21, -2), (25, 2), (24, 4)], rays((150, 130, 76), (120, 104, 64)))
    m.fin([(12, 1), (13, -3), (16, 1)], rays((150, 130, 76), (120, 104, 64)))
    m.side_fin([(9, 0), (10, 4), (14, 0)], rays((160, 140, 84), (130, 114, 70)), 5)
    return m


def saury():
    m = Model()
    back, belly = (30, 58, 92), (232, 240, 246)

    def paint(u, v, s, x, y, z):
        c = countershade(back, (150, 178, 200), belly, 0.05)(u, v, s, x, y, z)
        return (236, 214, 110) if u < 0.04 else c
    m.body([(0, 4.6, 5.2, 0.4), (4, 4, 6.2, 0.9), (12, 2.6, 7.8, 1.8), (26, 2.2, 8, 2), (38, 3.6, 6.6, 1.2), (44, 4.6, 5.6, 0.6)], paint)
    m.eye(6, 5, size=1)
    tail(m, 44, 5, 5, 5, 6, 4, (72, 100, 130), (44, 70, 104))
    m.fin([(31, 7), (32, 10), (35, 7)], rays((80, 108, 140), (50, 78, 110)))
    m.fin([(30, 3), (31, 0), (34, 3)], rays((170, 190, 204), (130, 150, 170)))
    for x in (37, 40):
        m.set(x, m.top(x) + 1, 0, (60, 90, 120))
        m.set(x, m.bottom(x) - 1, 0, (150, 170, 186))
    m.side_fin([(13, 0), (14, 3), (17, 0)], rays((150, 176, 196), (110, 140, 170)), 5)
    return m


def sandfish():
    m = Model()
    back, side, belly = (150, 116, 72), (214, 192, 146), (244, 238, 224)

    def paint(u, v, s, x, y, z):
        c = countershade(back, side, belly, 0.05)(u, v, s, x, y, z)
        if v > 0.25 and noise(x // 2, y // 2, 0, 3) > 0.62:
            c = (104, 76, 46)
        return c
    m.body([(0, 4, 7.4, 0.9), (4, 2, 9.6, 2.4), (11, 1.2, 10.4, 2.8), (20, 3, 8.6, 2), (30, 4.8, 6.8, 0.8)], paint)
    m.eye(3, 8, size=1)
    mouth(m, 0, 6, (90, 60, 40), 3)
    tail(m, 30, 6, 5, 5, 6, 1, (214, 190, 140), (180, 150, 104))
    m.fin([(9, 10), (11, 15), (15, 10)], rays((210, 184, 130), (140, 108, 66)))
    m.fin([(20, 8), (22, 12), (25, 7)], rays((210, 184, 130), (140, 108, 66)))
    m.fin([(14, 2), (16, -2), (26, 2), (27, 4)], rays((236, 226, 200), (214, 196, 160)))
    m.side_fin([(7, 0), (8, 5), (12, 5), (12, 0)], rays((230, 206, 150), (206, 176, 120)), 5, 0.3)
    return m


def trout():
    m = Model()
    back, side, belly = (84, 98, 70), (190, 180, 150), (240, 236, 222)

    def paint(u, v, s, x, y, z):
        c = countershade(back, side, belly, 0.06)(u, v, s, x, y, z)
        if abs(v + 0.02) < 0.26 and u > 0.12:
            c = mix(c, (222, 112, 122), 0.62)
        if v > -0.1 and u > 0.16 and noise(x, y, z, 5) > 0.84:
            c = (40, 44, 36)
        return c
    m.body([(0, 5, 7.6, 0.8), (5, 2.6, 10.4, 2.4), (14, 1, 12, 3.4), (26, 2, 11, 2.8), (37, 4.6, 8.4, 1.2)], paint)
    m.eye(4, 8, size=2)
    gill(m, 9, 4, 10, (150, 110, 96))
    mouth(m, 0, 5, (96, 70, 56), 4)
    tail(m, 37, 6.5, 7, 7, 7, 2, (150, 146, 110), (110, 112, 84))
    m.fin([(16, 12), (18, 17), (24, 15), (25, 11)], rays((150, 150, 112), (100, 104, 76)))
    m.fin([(31, 10), (32, 12), (34, 9)], rays((170, 150, 110), (190, 110, 90)))
    m.fin([(27, 2), (29, -2), (32, 3)], rays((214, 170, 140), (230, 150, 130)))
    m.fin([(17, 1), (19, -2), (22, 1)], rays((214, 170, 140), (230, 150, 130)))
    m.side_fin([(10, 0), (11, 5), (15, 0)], rays((210, 176, 140), (190, 150, 120)), 4)
    return m


def catfish():
    m = Model()
    back, side, belly = (58, 58, 48), (104, 100, 80), (212, 200, 170)

    def paint(u, v, s, x, y, z):
        c = countershade(back, side, belly, 0.04)(u, v, s, x, y, z)
        if v > -0.3 and noise(x // 2, y // 2, z // 2, 11) > 0.66:
            c = shade(c, 0.78)
        return c
    m.body([(0, 3, 6.6, 3.4), (4, 1.6, 9, 5), (10, 1, 10.4, 4.6), (20, 1.6, 9.6, 3), (34, 3.4, 8.2, 1.6), (44, 4.6, 7.4, 0.8)], paint, 2.3)
    m.eye(4, 7, size=1, white=(220, 200, 110))
    for x in (0, 1):
        for z in range(0, 4):
            if (x, 4, z) in m.vox:
                m.pair(x, 4, z, (60, 34, 32))
    whisk = (40, 40, 34)
    m.line((1, 6, 4), (-6, 8, 8), whisk, mirror=True)
    m.line((1, 4, 3), (-4, 0, 6), whisk, mirror=True)
    m.line((2, 2, 2), (-1, -2, 3), whisk, mirror=True)
    m.fin([(13, 10), (14, 14), (17, 10)], rays((84, 82, 64), (58, 56, 44)))
    m.fin([(20, 2), (22, -2), (40, 1), (43, 5)], rays((110, 104, 80), (74, 72, 56)))
    tail(m, 44, 6, 5, 5, 6, 0, (88, 84, 64), (62, 60, 46))
    m.side_fin([(9, 0), (10, 6), (14, 4), (14, 0)], rays((100, 96, 74), (70, 68, 52)), 3, 0.15)
    return m


def mackerel():
    m = Model()
    back, side, belly = (28, 84, 96), (176, 204, 204), (244, 248, 246)

    def paint(u, v, s, x, y, z):
        c = countershade(back, side, belly, 0.04)(u, v, s, x, y, z)
        if v > 0.12 and u > 0.16 and (x + int(1.6 * math.sin(y * 1.7))) % 4 < 2:
            c = (14, 36, 48)
        return c
    m.body([(0, 5, 6.6, 0.6), (5, 3, 9, 2.2), (14, 1.4, 11, 3.4), (26, 2.4, 9.8, 2.8), (37, 5, 7.4, 0.9)], paint)
    m.eye(4, 7, size=2)
    gill(m, 9, 4, 9, (130, 160, 164))
    tail(m, 37, 6, 7, 7, 7, 5, (70, 116, 120), (36, 76, 88))
    m.fin([(14, 11), (15, 15), (19, 11)], rays((70, 110, 118), (40, 78, 90)))
    m.fin([(23, 10), (24, 12), (27, 9)], rays((70, 110, 118), (40, 78, 90)))
    m.fin([(23, 2), (24, 0), (27, 3)], rays((190, 206, 206), (150, 176, 180)))
    for x in (29, 31, 33, 35):
        m.set(x, round(m.top(x)) + 1, 0, (40, 90, 100))
        m.set(x, round(m.bottom(x)) - 1, 0, (170, 190, 190))
    m.side_fin([(10, 0), (11, 4), (14, 0)], rays((110, 150, 156), (80, 120, 128)), 6)
    return m


def pollock():
    m = Model()
    back, side, belly = (92, 86, 66), (178, 168, 138), (238, 236, 226)

    def paint(u, v, s, x, y, z):
        c = countershade(back, side, belly, 0.05)(u, v, s, x, y, z)
        if v > 0 and noise(x // 3, y // 2, 0, 8) > 0.56:
            c = shade(c, 0.72)
        return c
    m.body([(0, 4, 6.4, 0.8), (5, 2, 9.4, 2.6), (13, 0.8, 10.6, 3.2), (24, 2, 9.4, 2.4), (40, 4.6, 7, 0.8)], paint)
    m.eye(4, 7, size=2, white=(236, 226, 190))
    mouth(m, 0, 4, (110, 80, 64), 3)
    m.set(1, 2, 0, (120, 110, 84))
    fin = rays((140, 130, 100), (96, 88, 66))
    m.fin([(11, 10), (13, 14), (17, 10)], fin)
    m.fin([(19, 10), (21, 13), (27, 9)], fin)
    m.fin([(29, 8), (31, 11), (36, 7)], fin)
    m.fin([(17, 1), (19, -2), (25, 2)], rays((200, 192, 170), (150, 142, 116)))
    m.fin([(27, 3), (29, 0), (35, 4)], rays((200, 192, 170), (150, 142, 116)))
    tail(m, 40, 6, 5, 5, 5, 1, (150, 140, 110), (104, 96, 72))
    m.side_fin([(9, 0), (10, 5), (14, 0)], rays((170, 160, 130), (130, 122, 96)), 5)
    return m


def squid_body(m, skin, spot, eye_white=(240, 236, 214), n=36):
    """오징어: 지느러미 쪽이 꼬리(x 큰 쪽), 다리가 앞. 헤엄치는 방향은 반대지만 낚인 모습은 다리가 위로."""
    m.body([(14, 2.6, 9.4, 3.2), (17, 1, 11, 4.4), (24, 1, 11, 4.4), (32, 2.4, 9.6, 3), (38, 5.4, 6.6, 0.7)], skin)
    m.fin([(26, 11), (30, 17), (38, 7), (38, 5), (30, -5), (26, 1)], lambda a, x, y: skin(0.9, 0.2, 0, x, y, 0))
    # 머리
    m.body([(9, 3.4, 8.6, 2.4), (11, 2.6, 9.4, 3), (14, 3, 9, 2.8)], skin)
    m.points = [(9, 3.4, 8.6, 2.4), (14, 3, 9, 2.8)]
    m.eye(10, 5, size=2, white=eye_white)
    rng = random.Random(4)
    for i, (y, z) in enumerate([(3, 1), (4, 2), (6, 2), (8, 1)]):
        for sgn in (1, -1):
            dy = (y - 6) * 0.55
            m.line((9, y, z * sgn), (0 + (i % 2) * 2, y + dy + rng.random(), z * sgn * 1.7), lambda t: spot if t > 0.5 and int(t * 20) % 2 else skin(0.1, 0.4, 0, 0, 0, 0))
    for sgn in (1, -1):
        m.line((9, 5, sgn), (-8, 4, 2 * sgn), skin(0.1, 0.4, 0, 0, 0, 0))
        m.box(-10, 3, 2 * sgn if sgn > 0 else -3, -8, 4, 3 if sgn > 0 else -2, spot)


def squid():
    m = Model()

    def skin(u, v, s, x, y, z):
        c = ramp([(-1, (238, 214, 200)), (0.1, (226, 160, 140)), (1, (176, 86, 78))], v)
        if noise(x, y, z, 2) > 0.8:
            c = (150, 62, 62)
        return c
    squid_body(m, skin, (244, 224, 214))
    return m


def masu():
    m = Model()
    back, side, belly = (76, 96, 84), (196, 196, 170), (244, 240, 230)

    def paint(u, v, s, x, y, z):
        c = countershade(back, side, belly, 0.05)(u, v, s, x, y, z)
        # 산천어의 파마크: 옆구리의 짙은 타원 무늬
        if u > 0.18 and ((x - 8) % 5 - 2) ** 2 / 3.2 + (v + 0.02) ** 2 / 0.3 < 1:
            c = mix(c, (70, 96, 112), 0.8)
        elif v > 0.35 and noise(x, y, z, 21) > 0.8:
            c = (34, 40, 36)
        elif abs(v + 0.05) < 0.12 and u > 0.2:
            c = mix(c, (236, 140, 110), 0.7)
        return c
    m.body([(0, 5, 7.4, 0.8), (5, 2.4, 10.6, 2.4), (13, 0.8, 12, 3.4), (25, 2, 10.8, 2.6), (35, 4.8, 8.2, 1.1)], paint)
    m.eye(4, 8, size=2)
    gill(m, 9, 4, 10, (190, 120, 100))
    mouth(m, 0, 5, (96, 70, 56), 4)
    tail(m, 35, 6.5, 7, 7, 7, 3, (190, 170, 120), (222, 130, 84))
    m.fin([(15, 12), (17, 17), (22, 15), (23, 11)], rays((170, 164, 124), (110, 116, 90)))
    m.fin([(29, 10), (30, 12), (32, 9)], rays((210, 160, 110), (230, 110, 80)))
    m.fin([(25, 2), (27, -2), (30, 3)], rays((236, 180, 130), (244, 250, 250)))
    m.fin([(16, 1), (18, -3), (21, 1)], rays((236, 180, 130), (244, 250, 250)))
    m.side_fin([(10, 0), (11, 5), (15, 0)], rays((236, 180, 130), (240, 150, 100)), 4)
    return m


def mandarin():
    m = Model()
    back, side, belly = (96, 78, 38), (196, 164, 78), (240, 226, 184)

    def paint(u, v, s, x, y, z):
        c = countershade(back, side, belly, 0.06)(u, v, s, x, y, z)
        n = noise(x // 3, (y + x // 6) // 3, 0, 31)
        if v > -0.55 and n > 0.5 and u > 0.12:
            c = (62, 44, 22)
        if v > 0.2 and u < 0.35 and abs((x - 2) - (y - 8)) < 1.2:
            c = (50, 36, 20)
        return c
    m.body([(0, 4, 6.6, 0.9), (6, 1.8, 11.6, 3), (14, 0.6, 14.4, 3.8), (24, 1.8, 12.4, 3), (34, 4.6, 8.8, 1.2)], paint)
    m.eye(6, 9, size=2, white=(230, 190, 90))
    mouth(m, 0, 5, (80, 50, 30), 5)
    spiny = lambda a, x, y: (72, 52, 26) if x % 2 == 0 else (176, 140, 66)
    m.fin([(9, 13), (11, 19), (20, 17), (21, 13)], lambda a, x, y: (222, 190, 110) if x % 2 == 0 else (120, 92, 44) if a < 0.75 else None)
    m.fin([(23, 12), (25, 17), (29, 15), (30, 10)], spiny)
    m.fin([(23, 3), (25, -3), (29, 1), (30, 5)], spiny)
    m.fin([(13, 1), (15, -4), (18, 1)], spiny)
    tail(m, 34, 6.7, 6, 6, 7, -1, (190, 156, 74), (100, 76, 36))
    m.side_fin([(10, 0), (11, 5), (15, 4), (15, 0)], rays((210, 180, 100), (160, 130, 66)), 5)
    return m


def cod():
    m = Model()
    back, side, belly = (112, 88, 54), (184, 156, 108), (244, 238, 222)

    def paint(u, v, s, x, y, z):
        c = countershade(back, side, belly, 0.05)(u, v, s, x, y, z)
        if v > -0.3 and noise(x // 2, y // 2, z // 2, 41) > 0.62:
            c = mix(c, (92, 62, 34), 0.7)
        if abs(v - (0.3 - 0.35 * u)) < 0.07 and u > 0.25:
            c = (238, 226, 196)
        return c
    m.body([(0, 3, 7, 1.6), (6, 0.6, 12, 4.6), (14, -1.6, 13.4, 5.2), (24, 0.4, 11.6, 3.8), (42, 5, 8, 1)], paint)
    m.eye(6, 9, size=2, white=(240, 226, 180))
    mouth(m, 0, 4, (120, 70, 60), 5)
    m.line((3, 0, 0), (2, -3, 0), (220, 200, 160))
    fin = rays((176, 146, 98), (112, 86, 52))
    m.fin([(12, 13), (15, 19), (20, 12)], fin)
    m.fin([(21, 12), (23, 17), (30, 10)], fin)
    m.fin([(31, 10), (33, 14), (38, 8)], fin)
    m.fin([(20, 0), (22, -4), (28, 2)], fin)
    m.fin([(30, 3), (32, -1), (37, 5)], fin)
    m.fin([(11, -1), (12, -4), (14, -1)], fin)
    tail(m, 42, 6.5, 6, 6, 6, 0, (176, 146, 98), (112, 86, 52))
    m.side_fin([(11, 0), (12, 6), (17, 4), (17, 0)], rays((196, 166, 116), (140, 110, 70)), 5)
    return m


def flounder():
    """광어: 납작하게 누운 몸. 눈은 둘 다 위(왼쪽 몸)에 있다."""
    m = Model()
    top, dark, belly = (150, 124, 80), (104, 82, 50), (246, 242, 230)
    L = 40
    for x in range(0, L + 1):
        u = x / L
        w = 13.5 * math.sin(math.pi * min(1, u ** 0.8)) ** 0.75 if 0 < u < 1 else 1
        w = max(w, 2.2 if u > 0.9 else 1.2)
        h = 1.6 + 1.6 * math.sin(math.pi * min(1, u * 0.95))
        for z in range(-int(w), int(w) + 1):
            r = abs(z) / max(1, w)
            hh = h * (1 - r ** 3)
            for y in range(0, int(round(hh)) + 1):
                n = noise(x // 2, z // 2, 0, 9)
                c = dark if n > 0.68 else shade(top, 1.18) if n < 0.12 else scales(top, x, z)
                if abs(z) < 1 and u > 0.2:
                    c = shade(top, 1.25)
                m.set(x, y, z, belly if y == 0 else c)
        if 0.12 < u < 0.9:
            for k in range(1, 4):
                for sgn in (1, -1):
                    m.set(x, 0, sgn * (int(w) + k), shade((166, 140, 94), 0.82 if x % 2 else 1.05), over=False)
    for x in range(L, L + 8):
        r = 2.5 + (x - L) * 0.7
        for z in range(-int(r), int(r) + 1):
            m.set(x, 0 if x > L + 3 else 1, z, shade((166, 140, 94), 0.82 if z % 2 else 1.05))
    for x, z in ((6, 3), (7, -2)):
        m.box(x, 3, z, x + 1, 4, z + 1, (236, 214, 120))
        m.box(x, 4, z, x + 1, 5, z + 1, INK)
        m.set(x, 5, z, WHITE)
    for z in range(-1, 3):
        m.set(0, 1, z, (90, 60, 44))
    return m


def snow_crab():
    """대게: 넓적한 등딱지와 긴 다리. x 앞쪽이 집게."""
    m = Model()
    shell, light, dark, tip = (214, 96, 52), (240, 150, 96), (168, 62, 34), (92, 40, 30)
    m.ball(16, 5, 0, 8.4, lambda x, y, z, d: ((248, 226, 204) if y < 4 else light if noise(x, z, y, 6) > 0.84 else dark if noise(x // 2, z // 2, 0, 7) > 0.78 else shell), squash=0.42)
    for sgn in (1, -1):
        for i, (a, r) in enumerate([(62, 17), (84, 19), (106, 18), (128, 15)]):
            ca, sa = math.cos(math.radians(a)), math.sin(math.radians(a))
            k0 = (16 - ca * 7, 5, sgn * sa * 7)
            k1 = (16 - ca * 7 - ca * r * 0.45, 10, sgn * (sa * 7 + sa * r * 0.45))
            k2 = (16 - ca * 7 - ca * r, 1, sgn * (sa * 7 + sa * r))
            m.line(k0, k1, shell)
            m.line((k0[0], k0[1] - 1, k0[2]), (k1[0], k1[1] - 1, k1[2]), light)
            m.line(k1, k2, lambda t: tip if t > 0.8 else light if t < 0.12 else shell)
        # 집게다리
        m.line((10, 5, sgn * 5), (4, 8, sgn * 9), shell)
        m.line((10, 4, sgn * 5), (4, 7, sgn * 9), light)
        m.line((4, 8, sgn * 9), (-2, 6, sgn * 6), shell)
        z0 = sgn * 6
        m.box(-5, 5, min(z0, z0 - sgn * 2), -2, 7, max(z0, z0 - sgn * 2), lambda x, y, z: light if y == 7 else shell)
        m.box(-9, 7, z0 - (1 if sgn > 0 else 0), -6, 7, z0 + (0 if sgn > 0 else 1), lambda x, y, z: tip if x < -7 else shell)
        m.box(-8, 5, z0 - (1 if sgn > 0 else 0), -6, 5, z0 + (0 if sgn > 0 else 1), lambda x, y, z: tip if x < -7 else light)
        m.line((8, 7, sgn * 2), (6, 9, sgn * 2), dark)
        m.box(6, 9, sgn * 2, 6, 10, sgn * 2, INK)
    for x, z in ((13, 3), (13, -3), (18, 4), (18, -4), (16, 0)):
        y = max(k[1] for k in m.vox if k[0] == x and k[2] == z)
        m.set(x, y + 1, z, light)
    return m


def yellowtail():
    m = Model()
    back, side, belly = (34, 74, 104), (170, 194, 204), (244, 246, 244)

    def paint(u, v, s, x, y, z):
        c = countershade(back, side, belly, 0.03)(u, v, s, x, y, z)
        if abs(v - 0.05) < 0.1:
            c = (236, 200, 74)
        return c
    m.body([(0, 5.6, 7.6, 0.8), (6, 2.4, 11.6, 3.2), (16, 0, 15, 5), (28, 0.6, 14, 4.6), (40, 4, 10.4, 2.2), (47, 6, 8.6, 0.9)], paint)
    m.eye(5, 8, size=2)
    gill(m, 11, 4, 12, (120, 150, 164))
    mouth(m, 0, 6, (90, 100, 110), 4)
    yel = rays((236, 206, 90), (206, 160, 40))
    tail(m, 47, 7, 9, 9, 8, 6, (226, 190, 70), (190, 148, 40))
    m.fin([(17, 15), (18, 18), (22, 15)], rays((70, 104, 120), (44, 78, 100)))
    m.fin([(23, 15), (25, 19), (30, 15), (43, 10), (42, 9)], rays((120, 140, 110), (206, 170, 60)))
    m.fin([(28, 1), (30, -3), (34, 1), (43, 5)], yel)
    m.side_fin([(12, 0), (13, 6), (17, 0)], yel, 6)
    m.fin([(15, 0), (17, -4), (20, 0)], yel)
    return m


def sturgeon():
    m = Model()
    back, side, belly = (72, 76, 80), (138, 140, 138), (232, 226, 210)
    m.body([(0, 4, 5, 0.6), (7, 2.8, 7, 2.2), (13, 1.4, 10, 3.8), (24, 1, 11.4, 4.2), (38, 2.4, 9.6, 2.8), (52, 5, 8, 0.9)], countershade(back, side, belly, 0.05))
    m.eye(10, 6, size=1)
    plate = (206, 204, 190)
    for x in range(15, 50, 4):          # 등·옆구리의 마름모 비늘판
        t = round(m.top(x))
        m.box(x, t, 0, x + 1, t + 1, 0, plate)
        m.set(x, t + 2, 0, plate)
        ym = round((m.top(x) + m.bottom(x)) / 2)
        z = m.side(x, ym)
        for d in ((0, 0), (1, 0), (0, 1), (0, -1)):
            m.pair(x + d[0], ym + d[1], max(1, z), plate)
        yb = round(m.bottom(x)) + 1
        zz = m.side(x, yb)
        m.pair(x, yb, max(0, zz), plate)
    for z in (1, 2):
        m.line((6, 3, z), (4, 0, z), (170, 160, 140), mirror=True)
    m.box(9, 1, -1, 11, 2, 1, (214, 180, 160))
    fin = rays((104, 106, 106), (70, 72, 76))
    m.fin([(40, 9), (43, 15), (47, 13), (48, 8)], fin)
    m.fin([(41, 3), (43, -1), (46, 1), (47, 5)], fin)
    m.fin([(52, 8), (57, 11), (65, 18), (63, 12), (57, 6), (56, 1), (52, 5)], fin)
    m.side_fin([(15, 0), (17, 8), (22, 6), (22, 0)], fin, 3, 0.2)
    m.side_fin([(35, 0), (37, 4), (40, 0)], fin, 3, 0.4)
    return m


# ==================================================================== 이 세상에 없는 물고기

def snowflake():
    """눈꽃치: 꼬리와 등지느러미가 육각 눈송이."""
    m = Model()
    m.body([(0, 5.6, 7, 0.7), (4, 3.4, 9.6, 2), (11, 2, 11, 2.8), (19, 3.6, 9.6, 2), (25, 5.6, 7.6, 0.8)],
           lambda u, v, s, x, y, z: scales(ramp([(-1, (255, 255, 255)), (0, (214, 236, 252)), (1, (142, 196, 236))], v), x, y, 0.05))
    m.eye(3, 7, size=2, pupil=(30, 60, 110))
    m.pair(5, 5, max(1, m.side(5, 5)), (250, 190, 206))

    def flake(cx, cy, r, z=0):
        for k in range(6):
            a = math.radians(60 * k + 90)
            ca, sa = math.cos(a), math.sin(a)
            m.line((cx, cy, z), (cx + ca * r, cy + sa * r, z), lambda t: glow((226, 244, 255)) if t > 0.55 else (240, 250, 255))
            for q in (0.5, 0.78):
                bx, by = cx + ca * r * q, cy + sa * r * q
                for d in (55, -55):
                    b = a + math.radians(d)
                    n = r * (0.34 if q == 0.5 else 0.24)
                    m.line((bx, by, z), (bx + math.cos(b) * n, by + math.sin(b) * n, z), (190, 226, 250))
    flake(34, 6.5, 9)
    flake(12, 14, 4.4)
    m.side_fin([(8, 0), (9, 4), (12, 0)], rays((214, 236, 252), (255, 255, 255)), 5)
    m.fin([(14, 3), (15, -1), (18, 3)], rays((190, 226, 250), (240, 250, 255)))
    return m


def hoppang():
    """호빵복어: 김 오르는 흰 호빵 몸, 밑은 종이, 등에 접힌 배꼽."""
    m = Model()
    bun, warm, shadow = (252, 246, 234), (246, 224, 190), (232, 214, 186)

    def paint(x, y, z, d):
        a = math.atan2(z, x - 13)
        c = bun
        if y > 13:
            c = shadow if (int((a + math.pi) / math.pi * 6) % 2 == 0 and d > 0.5) else bun
        if y < 4:
            c = (240, 232, 214) if (x + z) % 2 else (222, 208, 184)
        elif y < 6:
            c = warm
        return c
    m.ball(13, 8, 0, 10.2, paint, squash=0.92)
    bean = lambda q: (96, 34, 38) if q > 0.55 else (132, 50, 50)
    for (x, y, z) in list(m.vox):                 # 등 뒤쪽 한 입: 겉은 빵, 속은 팥
        d = math.sqrt((x - 21) ** 2 + (y - 17.5) ** 2 + (z * 0.8) ** 2)
        if d < 6.2:
            m.clear(x, y, z)
        elif d < 7.3 and math.sqrt((x - 13) ** 2 + ((y - 8) / 0.92) ** 2 + z * z) < 8.2:
            m.set(x, y, z, bean(noise(x, y, z, 5)))
    for k in range(5):                            # 김
        m.set(9 + round(math.sin(k * 1.3)), 19 + k, 0, (255, 255, 255))
        m.set(13 + round(math.sin(k * 1.3 + 2)), 20 + k, 2, (236, 242, 248))
    m.x0, m.x1 = 3, 23
    m.eye(5, 10, size=2)
    m.pair(6, 7, m.side(6, 7), (250, 170, 160))
    m.pair(7, 7, m.side(7, 7), (250, 170, 160))
    for z in (-1, 0, 1):
        m.set(2, 7, z, (222, 120, 110))
    m.set(2, 6, 0, (190, 90, 84))
    m.set(2, 8, 0, (222, 120, 110))
    tail(m, 23, 8, 4, 4, 6, 2, (246, 224, 190), (236, 176, 120))
    m.side_fin([(11, 0), (12, 4), (15, 0)], rays((246, 224, 190), (236, 186, 130)), 7, 0.1)
    return m


def icicle():
    """고드름치: 주둥이가 긴 고드름, 등에도 고드름이 거꾸로 섰다."""
    m = Model()
    ice = lambda u, v, s, x, y, z: scales(ramp([(-1, (236, 250, 255)), (-0.1, (170, 222, 244)), (1, (84, 158, 206))], v), x, y, 0.08)
    m.body([(12, 4.4, 7.6, 1), (16, 2.8, 9.4, 2.2), (24, 1.8, 10.2, 2.8), (33, 3.4, 8.8, 1.9), (40, 5.2, 7.2, 0.8)], ice)
    for x in range(-6, 13):
        r = 0.2 + (x + 6) / 19 * 1.3
        for y in range(-2, 3):
            for z in range(-2, 3):
                if math.hypot(y, z) <= r:
                    m.set(x, 6 + y, z, glow((226, 248, 255)) if x < -3 else (206, 240, 252) if (x + y) % 3 else (150, 212, 240))
    m.eye(15, 7, size=2, pupil=(16, 40, 80))
    for x, h in ((20, 7), (23, 5), (26, 8), (29, 4), (32, 6)):
        t = round(m.top(x))
        for k in range(h):
            m.set(x, t + k, 0, (228, 248, 255) if k > h - 3 else (170, 222, 244))
            if k < h // 2:
                m.set(x + 1, t + k, 0, (140, 204, 236))
    tail(m, 40, 6, 6, 6, 7, 5, (150, 210, 240), (228, 248, 255))
    m.fin([(26, 2), (27, -2), (31, 3)], rays((150, 210, 240), (228, 248, 255)))
    m.side_fin([(20, 0), (21, 4), (24, 0)], rays((150, 210, 240), (228, 248, 255)), 5)
    return m


def injeolmi():
    """인절미장어: 콩고물 묻힌 인절미가 줄줄이 이어진 몸. 잘린 틈으로 흰 떡이 보인다."""
    m = Model()
    powder, dark, rice = (222, 184, 112), (190, 146, 78), (252, 246, 232)
    n, w = 8, 7
    for i in range(n):
        x0 = 8 + i * w
        r = 4 if i < 5 else 3 if i < 7 else 2
        cy = 5
        for x in range(x0, x0 + w - 1):
            for y in range(cy - r, cy + r + 1):
                for z in range(-r, r + 1):
                    edge = (abs(y - cy) == r) + (abs(z) == r) + (x in (x0, x0 + w - 2))
                    if edge >= 3:
                        continue
                    q = noise(x, y, z, 14)
                    c = dark if q > 0.8 else (240, 212, 150) if q < 0.2 else powder
                    if x in (x0, x0 + w - 2) and abs(y - cy) < r and abs(z) < r:
                        c = rice
                    m.set(x, y, z, c)
        m.box(x0 + w - 1, cy - r + 1, -r + 1, x0 + w - 1, cy + r - 1, r - 1, rice)
    # 머리
    m.body([(0, 3, 6, 1.6), (4, 1.4, 8.4, 3.2), (9, 1, 9, 3.8)], lambda u, v, s, x, y, z: dark if noise(x, y, z, 15) > 0.82 else powder if v > -0.5 else (244, 226, 184), 2.6)
    m.eye(3, 6, size=2)
    m.pair(5, 4, m.side(5, 4), (244, 160, 130))
    mouth(m, 0, 4, (150, 90, 60), 3)
    x1 = 8 + n * w
    m.fin([(12, 9), (13, 12), (x1 - 8, 10), (x1 + 8, 5), (x1 - 2, 0), (x1 - 30, 0)], lambda a, x, y: (236, 206, 140) if x % 2 else (206, 164, 96))
    for i in range(7):                    # 떨어지는 콩고물
        m.set(14 + i * 7, 11 + (i % 2), (-1) ** i * 2, (240, 212, 150))
    return m


def star_smelt():
    """별빙어: 밤하늘 몸에 별이 총총."""
    m = Model()

    def paint(u, v, s, x, y, z):
        c = ramp([(-1, (120, 110, 200)), (-0.2, (58, 58, 140)), (1, (20, 22, 66))], v)
        c = mix(c, (150, 90, 190), max(0, 0.5 - abs(u - 0.6) * 1.4) if v < 0.3 else 0)
        n = noise(x, y, z, 77)
        if n > 0.93:
            return glow((255, 246, 200))
        if n > 0.88:
            return glow((190, 210, 255))
        return c
    m.body([(0, 4.6, 6, 0.6), (5, 2.8, 8, 1.8), (13, 1.6, 9.4, 2.6), (24, 2.4, 8.4, 2), (33, 4.4, 6.6, 0.8)], paint)
    m.eye(4, 6, size=2, pupil=(250, 240, 180), white=(90, 90, 170), glint=False)
    # 꼬리는 별똥별
    for k in range(20):
        t = k / 19
        spread = 1 + t * 6
        for y in range(-int(spread), int(spread) + 1):
            if noise(k, y, 0, 5) > 0.25 + t * 0.55:
                m.set(33 + k, 5 + y, 0, glow(mix((255, 244, 190), (130, 130, 230), t)))
    m.fin([(13, 9), (16, 14), (20, 9)], lambda a, x, y: glow((255, 244, 190)) if noise(x, y, 1, 3) > 0.8 else (72, 70, 160))
    m.fin([(20, 2), (22, -2), (27, 3)], lambda a, x, y: (92, 88, 180))
    m.side_fin([(8, 0), (9, 4), (12, 0)], rays((92, 88, 180), (150, 146, 230)), 4)
    # 머리 위 작은 별
    for dx, dy in ((0, 0), (1, 0), (-1, 0), (0, 1), (0, -1)):
        m.set(5 + dx, 12 + dy, 0, glow((255, 232, 130)))
    m.line((5, 8, 0), (5, 10, 0), (120, 118, 200))
    return m


def bell_puffer():
    """종복어: 보신각종을 닮은 청동 복어. 종유(돌기)와 당좌, 용뉴 지느러미."""
    m = Model()
    bronze, dark, light, patina = (124, 112, 70), (84, 76, 50), (176, 160, 100), (92, 138, 118)

    def paint(u, v, s, x, y, z):
        return bronze
    # 종은 x 축으로 눕는다: 아가리가 꼬리 쪽, 용뉴가 등 위
    for x in range(0, 27):
        u = x / 26
        r = 6 + 4.6 * math.sin(min(1, u * 1.35) * math.pi / 2) + (1 if x > 23 else 0)
        if x < 3:
            r = [4.2, 6, 7][x]
        for y in range(-13, 14):
            for z in range(-13, 14):
                d = math.hypot(y, z)
                if d <= r and (d > r - 2.6 or x < 24):
                    c = bronze
                    if x in (4, 5, 21, 22):
                        c = light if (x + y + z) % 2 else bronze
                    elif x in (6, 20):
                        c = dark
                    elif 8 <= x <= 13 and d > r - 1.2:
                        a = math.atan2(z, y)
                        k = (a / (2 * math.pi) * 16) % 1
                        if x in (9, 12) and 0.3 < k < 0.75:
                            c = light
                    if noise(x // 2, y // 2, z // 2, 19) > 0.8:
                        c = mix(c, patina, 0.65)
                    m.set(x, 12 + y, z, c)
    m.points = [(0, 1, 23, 5), (26, 0, 24, 11)]
    for sgn in (1, -1):                      # 당좌: 옆구리의 둥근 연꽃 무늬
        for dx in range(-2, 3):
            for dy in range(-2, 3):
                if abs(dx) + abs(dy) <= 3:
                    z = m.side(16 + dx, 12 + dy)
                    m.set(16 + dx, 12 + dy, sgn * z, light if (dx + dy) % 2 == 0 else (212, 190, 118))
    m.eye(4, 13, size=2, white=(236, 226, 190))
    for z in (-1, 0, 1):
        m.set(-1, 10, z, (212, 150, 110))
    m.box(-1, 9, 0, -1, 9, 0, (170, 110, 80))
    for i in range(9):                       # 용뉴
        a = math.pi * i / 8
        m.box(int(10 + 4 * math.cos(a)), int(23 + 5 * math.sin(a)), -1, int(11 + 4 * math.cos(a)), int(24 + 5 * math.sin(a)), 0, light)
    tail(m, 27, 12, 7, 7, 8, 3, (150, 136, 84), (92, 138, 118), thick=1)
    m.side_fin([(10, 0), (11, 5), (16, 4), (16, 0)], rays((150, 136, 84), (92, 138, 118)), 9, 0.4)
    return m


def moon_squid():
    """달토끼오징어: 토끼 귀 지느러미, 이마에 보름달."""
    m = Model()

    def skin(u, v, s, x, y, z):
        c = ramp([(-1, (255, 250, 246)), (0.2, (244, 232, 244)), (1, (206, 190, 226))], v)
        return glow((255, 240, 170)) if noise(x, y, z, 13) > 0.965 else c
    m.body([(14, 2.6, 9.4, 3.4), (18, 0.4, 11.6, 5), (26, 0.4, 11.6, 5), (33, 2, 10, 3.8), (36, 4.4, 7.6, 1.6)], skin)
    m.body([(8, 2.6, 9.4, 3), (11, 1.6, 10.4, 4), (15, 2, 10, 3.6)], skin)
    m.eye(10, 5, size=2, pupil=(180, 40, 70))
    m.pair(12, 3, m.side(12, 3), (250, 176, 190))
    for sgn in (1, -1):                      # 귀
        for k in range(16):
            t = k / 15
            w = 1.6 * math.sin(math.pi * min(1, 0.25 + t * 0.75)) + 0.6
            for d in range(-int(round(w)), int(round(w)) + 1):
                y, z = 9 + k * 0.86, sgn * (2 + k * 0.34)
                m.set(33 + d + t * 5, y, z, (255, 252, 250))
                if abs(d) < w - 0.8 and 0.1 < t < 0.9:
                    m.set(33 + d + t * 5 - 0, y, z + sgn, (250, 182, 198))
    rng = random.Random(3)
    for i, (y, z) in enumerate([(3, 1), (4, 3), (6, 3), (8, 1)]):
        for sgn in (1, -1):
            m.line((8, y, z * sgn), (-1 + (i % 2) * 2, y + (y - 6) * 0.6 + rng.random(), z * sgn * 1.6), lambda t: (250, 200, 214) if int(t * 14) % 3 == 0 else (250, 244, 248))
    for sgn in (1, -1):                      # 떡메 치는 두 팔
        m.line((8, 5, sgn), (-7, 5, 2 * sgn), (244, 232, 244))
        m.box(-10, 4, 2 if sgn > 0 else -3, -7, 6, 3 if sgn > 0 else -2, (196, 150, 96))
    for dx in range(-3, 4):                  # 등의 보름달
        for dy in range(-3, 4):
            if math.hypot(dx, dy) <= 3.2:
                for sgn in (1, -1):
                    z = m.side(24 + dx, 6 + dy)
                    m.set(24 + dx, 6 + dy, sgn * z, glow((255, 224, 130) if noise(dx, dy, 0, 2) > 0.22 else (232, 190, 96)))
    return m


def cloud_ray():
    """구름가오리: 뭉게구름으로 된 넓은 날개, 꼬리 끝에 작은 번개."""
    m = Model()
    white, blue, low = (252, 253, 255), (208, 222, 242), (164, 184, 216)

    def puff(cx, cy, cz, r, sq=0.6):
        def p(x, y, z, d):
            if d < 0.45:
                return None if (x, y, z) in m.vox else white
            return low if y < cy - r * sq * 0.45 else blue if y < cy or noise(x, y, z, 6) > 0.86 else white
        m.ball(cx, cy, cz, r, p, squash=sq, over=True, mirror=cz != 0)
    puffs = [(3, 6, 0, 3.4), (6, 6, 4, 3.8), (9, 7, 0, 5.2), (10, 6, 8, 4.2), (15, 7, 0, 6), (14, 7, 6, 5.2), (13, 6, 12, 4),
             (15, 6, 17, 3.6), (18, 6, 11, 4.2), (17, 6, 21, 2.9), (19, 6, 24, 2.1), (20, 6, 5, 4.8), (21, 6, 16, 2.8), (24, 6, 0, 3.6), (26, 6, 3, 2.6)]
    for cx, cy, cz, r in puffs:
        puff(cx, cy, cz, r, 0.5)
    top = lambda x, z: max([k[1] for k in m.vox if k[0] == x and k[2] == z] or [6])
    for sgn in (1, -1):
        for dx in (0, 1):
            for dy in (0, 1):
                m.set(4 + dx, top(4, 3) + dy, sgn * 3, (40, 60, 110))
        m.set(4, top(4, 3) , sgn * 3, WHITE)
        m.set(5, 6, sgn * 6, (250, 190, 200))
    for i in range(20):
        m.box(27 + i, 6, -1 if i < 6 else 0, 27 + i, 7 if i < 10 else 6, 1 if i < 6 else 0, blue if i % 4 else white)
    bolt = glow((255, 226, 96))
    for x, y in ((46, 6), (47, 7), (48, 8), (48, 7), (49, 7), (50, 7), (49, 6), (50, 5), (51, 4), (50, 6), (47, 6)):
        m.set(x, y, 0, bolt)
    return m


def lantern_angler():
    """청사초롱아귀: 이마 낚싯대에 청사초롱을 달고 다닌다."""
    m = Model()
    skin, dark, belly = (86, 52, 66), (52, 30, 44), (150, 96, 104)

    def paint(u, v, s, x, y, z):
        c = ramp([(-1, belly), (-0.3, skin), (1, dark)], v)
        return shade(c, 0.8) if noise(x // 2, y // 2, z // 2, 23) > 0.7 else c
    m.body([(0, 3, 14, 5), (5, 0, 18, 8), (13, 0, 18.6, 8.6), (22, 3.4, 15, 5), (31, 7, 11, 1.2)], paint, 2.2)
    # 입: 벌어진 턱과 이빨
    for x in range(-1, 6):
        for z in range(-7, 8):
            for y in range(5, 10):
                if (x, y, z) in m.vox and x < 5 - abs(z) * 0.25:
                    m.clear(x, y, z)
    for z in range(-6, 7):
        for x in range(0, 6):
            if (x, 7, z) in m.vox:
                m.set(x, 7, z, (150, 40, 60))
        if z % 2 == 0:
            fx = min([k[0] for k in m.vox if k[2] == z and k[1] == 4] or [0])
            m.box(fx, 5, z, fx, 6, z, (244, 240, 220))
            gx = min([k[0] for k in m.vox if k[2] == z and k[1] == 10] or [0])
            m.box(gx, 8, z, gx, 9, z, (244, 240, 220))
    m.eye(6, 13, size=2, white=(240, 226, 150))
    # 낚싯대와 청사초롱 (위 파랑, 아래 빨강, 노란 술)
    for a, b in (((9, 18, 0), (5, 25, 0)), ((5, 25, 0), (-4, 27, 0)), ((-4, 27, 0), (-9, 24, 0))):
        m.line(a, b, (120, 84, 60))
    cx = -9
    m.box(cx - 2, 22, -2, cx + 2, 22, 2, (206, 160, 70))
    m.box(cx - 2, 18, -2, cx + 2, 21, 2, lambda x, y, z: glow((60, 110, 230)) if (abs(x - cx) == 2) != (abs(z) == 2) or abs(x - cx) < 2 and abs(z) < 2 else (30, 60, 150))
    m.box(cx - 2, 13, -2, cx + 2, 17, 2, lambda x, y, z: glow((240, 60, 60)) if (abs(x - cx) == 2) != (abs(z) == 2) or abs(x - cx) < 2 and abs(z) < 2 else (150, 24, 34))
    m.box(cx - 2, 12, -2, cx + 2, 12, 2, (206, 160, 70))
    for z in (-1, 0, 1):
        m.box(cx, 9, z, cx, 11, z, glow((255, 214, 90)))
    tail(m, 31, 9, 6, 6, 8, 1, (110, 66, 80), (150, 96, 104))
    m.fin([(18, 16), (20, 22), (24, 20), (27, 12)], rays((110, 66, 80), (150, 96, 104)))
    m.fin([(21, 4), (23, -1), (27, 6)], rays((110, 66, 80), (150, 96, 104)))
    m.side_fin([(13, 0), (14, 6), (19, 5), (19, 0)], rays((110, 66, 80), (160, 104, 110)), 7, 0.3)
    return m


def tteokguk_whale():
    """떡국고래: 등에 떡국 한 그릇. 물 대신 김을 뿜는다."""
    m = Model()
    back, belly = (70, 104, 148), (236, 240, 244)

    def paint(u, v, s, x, y, z):
        if v < -0.25:
            return (206, 214, 224) if y % 2 == 0 and u < 0.62 else belly
        return shade(mix((104, 140, 184), back, (v + 0.25) * 1.2), 1.05 if noise(x, y, z, 3) > 0.85 else 1)
    m.body([(0, 3, 12, 4.6), (5, 0.6, 16, 8), (15, 0, 17.4, 9.4), (27, 1.6, 15, 7), (38, 6, 11.4, 2.6), (43, 8, 10.6, 1.4)], paint, 2.4)
    m.eye(5, 7, size=2)
    m.pair(8, 5, m.side(8, 5), (250, 170, 170))
    for x in range(0, 6):
        z = m.side(x, 5)
        m.pair(x, 5, z, (90, 100, 120))
        for q in range(-z, z + 1) if x == 0 else ():
            m.set(x, 5, q, (90, 100, 120))
    # 그릇: 흰 사기에 푸른 띠
    cx, cy = 15, 17
    for y in range(0, 7):
        r = 5.2 + y * 0.62
        for x in range(-10, 11):
            for z in range(-10, 11):
                d = math.hypot(x, z)
                if d <= r and (d > r - 1.5 or y == 0):
                    m.set(cx + x, cy + y, z, (60, 100, 180) if y == 4 else (250, 250, 246) if y != 6 else (232, 236, 238))
                elif d <= r and y == 5:
                    m.set(cx + x, cy + y, z, (244, 226, 176))          # 국물
    for x, z in ((-4, -2), (-1, 3), (2, -4), (4, 1), (-3, 3), (1, 0), (-5, 0), (3, 4), (0, -3)):       # 떡
        for a in (0, 1):
            m.box(cx + x, cy + 6, z, cx + x + 1, cy + 6, z + 1, (255, 255, 252))
    for x, z, c in ((-2, 0, (250, 200, 70)), (-2, 1, (250, 200, 70)), (2, 2, (250, 200, 70)), (3, -1, (70, 140, 70)), (-1, -1, (70, 140, 70)), (0, 5, (70, 140, 70)), (-3, -4, (40, 40, 44)), (-2, -4, (40, 40, 44)), (5, -2, (40, 40, 44)), (0, 2, (170, 84, 56)), (1, 2, (170, 84, 56))):
        m.set(cx + x, cy + 7, z, c)
    for i in range(3):                       # 김
        for k in range(6):
            m.set(cx - 4 + i * 4, cy + 9 + k + i, round(math.sin(k * 1.2 + i * 2) * 1.6), (255, 255, 255) if k < 4 else (226, 234, 244))
    # 꼬리: 가로로 펼친 두 갈래
    for k in range(9):
        for sgn in (1, -1):
            for w in range(0, max(1, 6 - k // 2)):
                m.set(43 + k * 0.7 + w * 0.9, 10 + k * 0.45, sgn * (1 + k), shade(back, 0.94 if w % 2 else 1.08))
    m.box(43, 9, -1, 47, 10, 1, back)
    m.side_fin([(12, 0), (14, 8), (19, 6), (19, 0)], rays((84, 118, 162), (60, 92, 136)), 4, 0.5)
    return m


def aurora():
    """오로라갈치: 띠처럼 긴 몸에 오로라가 흐른다."""
    m = Model()
    L = 72

    def col(u, v, x, y):
        h = 0.40 + 0.42 * (0.5 + 0.5 * math.sin(u * 7.0 + v * 0.9))
        return h
    for x in range(0, L):
        u = x / L
        hh = (1.2 + min(1, x / 9) * 3.4) * (1 if u < 0.55 else 1 - (u - 0.55) / 0.45 * 0.86)
        cy = 8 + 1.8 * math.sin(u * 5.6)
        lo, hi = round(cy - hh), round(cy + hh)
        for y in range(lo, hi + 1):
            v = (y - cy) / max(1, hh)
            zz = 1 if abs(v) < 0.6 and u < 0.8 else 0
            for z in range(-zz, zz + 1):
                if v < -0.35:
                    c = shade((226, 236, 246), 1 - 0.05 * (x % 2))
                else:
                    c = hsv(col(u, v, x, y), 0.55, 0.96)
                    c = glow(c) if (x + y) % 3 else c
                m.set(x, y, z, c)
        fh = round((2 + 2.4 * abs(math.sin(u * 16))) * (1 - 0.6 * u)) if x > 7 else 0
        for k in range(1, fh + 1):
            m.set(x, hi + k, 0, glow(hsv(col(u + 0.05, 0.6 + k * 0.4, x, 0), 0.62 - 0.1 * k, 1.0)))
    m.points = [(0, 5, 11, 1), (L, 6, 10, 1)]
    m.box(-3, 6, 0, 0, 7, 0, (200, 216, 232))
    m.box(-2, 9, 0, 0, 9, 0, (150, 220, 200))
    m.set(-2, 8, 0, WHITE)
    m.eye(4, 9, size=2, pupil=(16, 30, 60))
    return m


def moon_sunfish():
    """보름달개복치: 둥근 달 그대로. 분화구가 있고 뒤쪽은 그늘."""
    m = Model()
    R = 13
    craters = [(-4, 5, 3), (4, -5, 3.6), (5, 5, 2.2), (-6, -5, 2), (0, -1, 1.6), (9, 0, 1.6)]

    for x in range(-R, R + 1):
        for y in range(-R, R + 1):
            d = math.hypot(x, y)
            if d > R + 0.3:
                continue
            w = 5.2 * math.sqrt(max(0, 1 - (d / (R + 0.3)) ** 2)) ** 0.8
            for z in range(0, int(round(w)) + 1):
                c = ramp([(-1, (255, 240, 190)), (0.4, (250, 226, 156)), (1, (214, 184, 112))], (x - y * 0.3) / R)
                for ax, ay, ar in craters:
                    q = math.hypot(x - ax, y - ay)
                    if q < ar:
                        c = shade(c, 0.82)
                    elif q < ar + 1 and x + y > ax + ay:
                        c = shade(c, 1.1)
                if noise(x, y, z, 8) > 0.9:
                    c = shade(c, 0.93)
                m.pair(14 + x, 20 + y, z, glow(c))
    m.points = [(1, 7, 33, 5), (27, 7, 33, 5)]
    m.eye(5, 22, size=2)
    m.pair(6, 18, m.side(6, 18), (246, 170, 130))
    for z in (-1, 0, 1):
        m.set(0, 19, z, (214, 140, 100))
    fin = lambda a, x, y: (240, 214, 146) if x % 2 else (206, 176, 108)
    m.fin([(17, 31), (20, 44), (24, 44), (25, 28)], fin, thick=1)
    m.fin([(17, 9), (20, -4), (24, -4), (25, 12)], fin, thick=1)
    m.fin([(26, 12), (31, 13), (32, 20), (31, 27), (26, 28)], lambda a, x, y: (240, 214, 146) if y % 2 else (206, 176, 108), thick=1)
    m.side_fin([(11, 0), (12, 4), (16, 3), (16, 0)], rays((236, 208, 140), (200, 170, 104)), 20, -0.3)
    return m


def golden_carp():
    """황금잉어: 온몸이 금빛, 긴 수염, 지느러미 끝은 붉다."""
    m = Model()
    gold, light, deep = (246, 190, 52), (255, 232, 140), (196, 124, 20)

    def paint(u, v, s, x, y, z):
        c = ramp([(-1, (255, 240, 180)), (-0.2, light), (0.4, gold), (1, deep)], v)
        if u > 0.22 and (x + 2 * (y % 2)) % 4 == 0:
            c = shade(c, 0.8)
        elif u > 0.22 and (x + 2 * (y % 2)) % 4 == 1:
            return glow(mix(c, (255, 255, 220), 0.45))
        return c
    m.body([(0, 5, 8, 1.2), (6, 1.8, 13, 4), (16, -0.6, 17, 5.6), (28, 1, 15, 4.6), (40, 5.6, 10.6, 1.6)], paint)
    m.eye(5, 9, size=2)
    gill(m, 10, 5, 13, (206, 140, 30))
    for z in (-1, 0, 1):
        m.set(-1, 6, z, (240, 140, 90))
    m.line((1, 5, 2), (-3, 1, 4), (255, 226, 120), mirror=True)
    m.line((2, 4, 2), (0, 0, 3), (255, 226, 120), mirror=True)
    red = rays((250, 190, 60), (226, 60, 44))
    tail(m, 40, 8, 11, 11, 13, 7, (250, 190, 60), (226, 60, 44))
    m.fin([(12, 16), (15, 24), (22, 21), (33, 13)], red)
    m.fin([(28, 1), (30, -6), (35, -2), (35, 3)], lambda a, x, y: red(1 - a, x, y))
    m.fin([(16, 0), (18, -7), (23, -3), (23, 0)], lambda a, x, y: red(1 - a, x, y))
    m.side_fin([(11, 0), (13, 8), (18, 6), (18, 0)], red, 5, 0.5)
    m.box(4, 13, -1, 6, 13, 1, (226, 60, 44))                 # 이마의 붉은 점
    m.set(5, 14, 0, (226, 60, 44))
    return m


def sunrise_bream():
    """해돋이참돔: 등에서 배로 새벽 하늘이 붉게 물들고, 등지느러미가 햇살이다."""
    m = Model()
    sky = [(-1, (255, 244, 214)), (-0.5, (255, 214, 120)), (-0.05, (255, 150, 74)), (0.45, (236, 80, 84)), (1, (120, 50, 120))]

    def paint(u, v, s, x, y, z):
        c = scales(ramp(sky, v + 0.12 * math.sin(x * 0.5)), x, y, 0.06)
        if v > 0.1 and noise(x, y, z, 55) > 0.93:
            return glow((130, 220, 255))
        return c
    m.body([(0, 5, 8, 1), (5, 2, 15, 3.6), (14, -0.4, 20.4, 5), (25, 1.6, 17, 4), (35, 6, 11, 1.4)], paint)
    m.eye(5, 11, size=2)
    gill(m, 10, 5, 15, (240, 110, 80))
    mouth(m, 0, 6, (160, 60, 60), 3)
    # 옆구리의 떠오르는 해
    for dx in range(-4, 5):
        for dy in range(0, 5):
            if math.hypot(dx, dy) <= 4.2:
                for sgn in (1, -1):
                    z = m.side(18 + dx, 7 + dy)
                    m.set(18 + dx, 7 + dy, sgn * z, glow((255, 240, 150) if math.hypot(dx, dy) < 3 else (255, 206, 90)))
    for k in range(9):                       # 햇살 등지느러미
        x0 = 9 + k * 2.4
        h = 9 - abs(k - 3.4) * 1.05
        t = m.top(x0)
        m.line((x0, t, 0), (x0 + 2 + (k - 3.4) * 0.7, t + h, 0), lambda q: glow(mix((255, 130, 70), (255, 240, 150), q)))
        m.line((x0 + 1, t, 0), (x0 + 2.6 + (k - 3.4) * 0.5, t + h * 0.55, 0), (240, 100, 80))
    fin = rays((255, 180, 90), (236, 80, 84))
    tail(m, 35, 8.5, 9, 9, 10, 6, (255, 190, 100), (226, 64, 84))
    m.fin([(22, 2), (24, -3), (30, 2), (31, 5)], fin)
    m.fin([(12, 0), (14, -6), (18, 0)], fin)
    m.side_fin([(10, 0), (11, 8), (15, 6), (15, 0)], fin, 7, 0.5)
    return m


def firework_goldfish():
    """불꽃금붕어: 꼬리가 펑 터지는 국화 불꽃."""
    m = Model()

    def paint(u, v, s, x, y, z):
        c = ramp([(-1, (255, 226, 190)), (-0.3, (255, 150, 70)), (0.5, (236, 56, 48)), (1, (150, 24, 56))], v)
        return glow((255, 236, 150)) if noise(x, y, z, 71) > 0.95 else scales(c, x, y, 0.06)
    m.body([(0, 6, 9, 1.4), (5, 2.4, 14, 4.8), (12, 1, 16, 6.4), (19, 3, 14, 4.8), (26, 7, 11, 1.6)], paint)
    m.eye(4, 10, size=2)
    m.pair(6, 7, m.side(6, 7), (255, 200, 190))
    for z in (-1, 0, 1):
        m.set(-1, 7, z, (200, 60, 50))
    hues = [(255, 220, 110), (255, 120, 190), (110, 210, 255), (170, 255, 150), (255, 160, 80)]
    rng = random.Random(8)
    cx, cy = 30, 9
    for i in range(46):                      # 꼬리에서 퍼지는 불꽃 줄기
        a = rng.uniform(-1.25, 1.25)
        b = rng.uniform(-0.95, 0.95)
        r = rng.uniform(13, 21)
        dx, dy, dz = math.cos(a) * math.cos(b), math.sin(a), math.cos(a) * math.sin(b)
        c = hues[i % 5]
        m.line((cx, cy, 0), (cx + dx * r, cy + dy * r - r * 0.06, dz * r * 0.7),
               lambda t, c=c: glow(mix((255, 236, 170), c, t)) if t > 0.72 or int(t * 26) % 2 == 0 else mix((230, 90, 60), c, t))
        m.set(cx + dx * (r + 1.5), cy + dy * (r + 1.5), dz * (r + 1) * 0.7, glow((255, 255, 255)))
    m.fin([(9, 15), (12, 22), (17, 19), (21, 13)], lambda a, x, y: glow((255, 220, 110)) if a > 0.8 else (236, 80, 60) if x % 2 else (255, 150, 80))
    m.fin([(16, 3), (18, -3), (22, 5)], lambda a, x, y: (255, 150, 80) if x % 2 else (236, 80, 60))
    m.side_fin([(9, 0), (10, 7), (15, 5), (15, 0)], rays((255, 150, 80), (255, 220, 130)), 6, 0.4)
    return m


def imugi():
    """꼬마이무기: 용이 되기 전의 어린 이무기. 여의주를 물고 구불구불 헤엄친다."""
    m = Model()
    scale, light, belly = (40, 128, 108), (96, 196, 150), (238, 224, 160)
    L = 86
    for x in range(10, L):
        u = (x - 10) / (L - 10)
        r = (4.4 - 0.8 * u) if u < 0.6 else 3.9 * (1 - (u - 0.6) / 0.4) ** 0.8 + 0.3
        cy = 11 + 5.4 * math.sin(u * 8.2 + 0.4) * (0.35 + 0.65 * u)
        for y in range(-6, 7):
            for z in range(-6, 7):
                d = math.hypot(y, z)
                if d <= r:
                    c = belly if y < -r * 0.45 else light if (x + abs(z) + (y % 2)) % 4 == 0 else scale
                    if y < -r * 0.45 and x % 3 == 0:
                        c = (212, 190, 120)
                    m.set(x, round(cy) + y, z, c)
        if x % 3 == 0 and u < 0.94:           # 등갈기
            h = 3 if x % 6 == 0 else 2
            for k in range(1, h + 1):
                m.set(x + k // 2, round(cy + r) + k, 0, glow((255, 170, 90)) if k == h else (226, 96, 70))
    cy = 11 + 5.4 * math.sin(0.4) * 0.35
    m.body([(0, cy - 3, cy + 1.6, 2.6), (5, cy - 4, cy + 4, 4.2), (11, cy - 4, cy + 5, 4.8), (15, cy - 4, cy + 4.6, 4.4)],
           lambda u, v, s, x, y, z: belly if v < -0.5 else light if noise(x, y, z, 31) > 0.8 else scale, 2.6)
    y0 = round(cy)
    m.eye(6, y0 + 1, size=2, white=(255, 226, 110))
    for sgn in (1, -1):
        m.set(0, y0 + 1, sgn, INK)
        m.line((9, y0 + 5, sgn * 2), (13, y0 + 10, sgn * 3), lambda t: (250, 236, 190) if t > 0.5 else (200, 170, 110))   # 작은 뿔
        m.line((1, y0, sgn * 3), (-6, y0 + 4, sgn * 7), (255, 214, 120))                                                        # 수염
        m.line((12, y0 + 1, sgn * 5), (17, y0 + 5, sgn * 7), (226, 96, 70))                                                    # 볼 갈기
        m.line((12, y0 - 1, sgn * 5), (17, y0 + 1, sgn * 7), (226, 96, 70))
    m.ball(-3, y0 - 2, 0, 2.7, lambda x, y, z, d: glow((255, 255, 255)) if (x, y, z) == (-4, y0 - 1, 1) else glow((150, 226, 255) if (x + y + z) % 3 else (206, 170, 255)))
    e = 11 + 5.4 * math.sin(8.2 + 0.4)
    m.fin([(L - 2, e), (L + 4, e + 6), (L + 11, e + 4), (L + 6, e), (L + 11, e - 4), (L + 4, e - 5)], lambda a, x, y: glow((255, 170, 90)) if (x + y) % 3 == 0 else (226, 96, 70))
    for x in (24, 60):                         # 짧은 발
        u = (x - 10) / (L - 10)
        yy = round(11 + 5.4 * math.sin(u * 8.2 + 0.4) * (0.35 + 0.65 * u)) - 4
        for sgn in (1, -1):
            m.line((x, yy + 1, sgn * 3), (x - 2, yy - 3, sgn * 5), scale)
            m.box(x - 4, yy - 4, min(sgn * 4, sgn * 6), x - 2, yy - 4, max(sgn * 4, sgn * 6), (250, 236, 190))
    return m


def red_sheep():
    """붉은양복어: 2027 정미년, 붉은 양의 해. 몽글몽글한 붉은 털과 말린 뿔."""
    m = Model()
    wool, hi, lo = (214, 58, 56), (246, 112, 96), (150, 30, 40)
    rng = random.Random(2027)
    m.ball(16, 11, 0, 9.4, lambda x, y, z, d: wool)
    for i in range(70):                        # 털 뭉치
        a, b = rng.uniform(0, 2 * math.pi), math.asin(rng.uniform(-0.9, 1))
        x, y, z = 16 + 9 * math.cos(b) * math.cos(a), 11 + 9 * math.sin(b), 9 * math.cos(b) * math.sin(a)
        if x < 13:
            continue
        r = rng.uniform(1.7, 2.6)
        m.ball(x, y, z, r, lambda X, Y, Z, d, y=y: hi if Y > y + 0.4 else lo if Y < y - 1 else wool)
    # 얼굴
    m.body([(-3, 6, 11.4, 2.2), (0, 4.8, 13.4, 3.8), (5, 4, 15, 5.2), (11, 4, 15, 5.6)], lambda u, v, s, x, y, z: (255, 236, 216) if v < 0.72 or x < 1 else hi, 2.4)
    m.eye(1, 9, size=2)
    m.pair(3, 7, m.side(3, 7), (250, 150, 140))
    m.pair(4, 7, m.side(4, 7), (250, 150, 140))
    m.box(-4, 9, -1, -4, 9, 1, (120, 60, 60))
    m.set(-4, 8, 0, (120, 60, 60))
    for i in range(9):                         # 앞머리 털
        m.ball(4 + rng.uniform(0, 5), 15 + rng.uniform(-0.5, 1.5), rng.uniform(-3, 3), 1.7, lambda x, y, z, d: hi if y > 15 else wool)
    for sgn in (1, -1):                        # 말린 뿔: 귀 위에서 뒤로 돌아 앞으로 나온다
        for i in range(60):
            t = i / 59
            a = math.radians(100 - 400 * t)
            q = 5.2 * (1 - 0.5 * t)
            x, y, z = 11.5 + math.cos(a) * q, 12.5 + math.sin(a) * q, sgn * (7.4 + 4.4 * t)
            c = (250, 218, 134) if (i // 3) % 2 else (200, 152, 70)
            w = 1.35 * (1 - 0.5 * t)
            m.ball(x, y, z, w, lambda X, Y, Z, d, c=c, t=t: glow((255, 240, 180)) if t > 0.95 else c)
    fin = rays((246, 206, 110), (226, 90, 60))
    tail(m, 25, 11, 8, 8, 9, 3, (246, 206, 110), (226, 90, 60), thick=1)
    m.side_fin([(16, 0), (17, 8), (22, 7), (22, 0)], fin, 6, 0.4)
    m.box(5, 3, -4, 7, 3, 4, (236, 196, 80))                                  # 목걸이와 방울
    m.ball(5, 1, 0, 1.6, lambda x, y, z, d: glow((255, 214, 90)))
    return m


# ==================================================================== 물건

def boot():
    m = Model()
    lea, dark, sole = (112, 76, 46), (78, 50, 30), (44, 40, 40)
    for y in range(0, 24):
        for x in range(0, 26):
            for z in range(-5, 6):
                shaft = 14 <= x <= 24 and y >= 8 and (x - 19) ** 2 / 30 + z * z / 26 <= 1
                hollow = y > 14 and (x - 19) ** 2 / 14 + z * z / 12 <= 1
                foot = y < 10 and x <= 24 and (y - 3) <= 7 * min(1, (x + 3) / 12) and abs(z) <= 4.6 - max(0, 4 - x) * 0.8
                if hollow:
                    continue
                if y < 2 and foot:
                    m.set(x, y, z, sole)
                elif shaft or foot:
                    c = dark if noise(x // 2, y // 2, z // 2, 4) > 0.74 else lea
                    if y in (22, 23):
                        c = shade(lea, 1.25)
                    m.set(x, y, z, c)
    for k in range(4):                          # 구두끈
        m.box(9 + k, 8 + k * 2, -2, 9 + k, 8 + k * 2, 2, (214, 200, 170))
    weed = (56, 128, 72)
    m.line((20, 24, 3), (12, 14, 6), weed)
    m.line((12, 14, 6), (10, 6, 6), shade(weed, 0.8))
    m.line((22, 23, -4), (24, 10, -6), weed)
    m.box(4, 6, 3, 5, 7, 5, (230, 210, 200))     # 따개비
    return m


def bottle():
    m = Model()
    glass, hi = (120, 196, 176), (214, 246, 236)
    prof = [(0, 5), (2, 5.6), (18, 5.6), (22, 4), (25, 2), (31, 2), (33, 2.6)]
    for x in range(0, 34):
        for (x0, r0), (x1, r1) in zip(prof, prof[1:]):
            if x0 <= x <= x1:
                r = r0 + (r1 - r0) * (x - x0) / (x1 - x0)
        for y in range(-7, 8):
            for z in range(-7, 8):
                d = math.hypot(y, z)
                if d <= r and (d > r - 1.1 or x < 1):
                    # 유리 사이로 편지가 보이게 위아래 줄만 채운다
                    if abs(z) > 1.5 and abs(y) < 3 and 4 < x < 17:
                        continue
                    m.set(x, 6 + y, z, hi if y > r * 0.5 and x % 7 < 4 else glass if (x + y) % 5 else shade(glass, 0.86))
    for x in range(4, 18):                       # 두루마리 편지
        for y in range(-2, 3):
            for z in range(-3, 4):
                if math.hypot(y, z) <= 3:
                    m.set(x, 6 + y, z, (248, 236, 206) if x % 4 else (226, 206, 164))
    for x in (10, 11):
        for y in range(-3, 4):
            for z in range(-4, 5):
                if 2.4 <= math.hypot(y, z) <= 3.7:
                    m.set(x, 6 + y, z, (206, 44, 54))
    for x in range(32, 37):
        for y in range(-2, 3):
            for z in range(-2, 3):
                if math.hypot(y, z) <= 2.2:
                    m.set(x, 6 + y, z, (196, 150, 100) if (x + y) % 3 else (160, 116, 72))
    return m


def chip_box():
    m = Model()
    wood, dark, gold = (84, 54, 34), (58, 36, 22), (232, 196, 106)
    m.box(0, 0, -9, 29, 11, 9, lambda x, y, z: gold if (x in (0, 29)) + (y in (0, 11)) + (z in (-9, 9)) >= 2 else dark if y % 4 == 3 else wood)
    m.box(1, 11, -8, 28, 11, 8, (90, 28, 36))
    cols = [(236, 236, 240), (206, 48, 56), (48, 130, 80), (40, 44, 56), (128, 70, 160)]
    rng = random.Random(6)
    for i, cx in enumerate((4, 9, 14, 19, 24)):
        for j, cz in enumerate((-5, 0, 5)):
            h = rng.randint(2, 5)
            c = cols[(i + j * 2) % 5]
            for k in range(h):
                for x in range(-2, 3):
                    for z in range(-2, 3):
                        if abs(x) + abs(z) < 4:
                            edge = (x + z) % 2 == 0 and max(abs(x), abs(z)) == 2
                            m.set(cx + x, 12 + k, cz + z, WHITE if edge else shade(c, 1.0 if k % 2 else 0.86))
            m.set(cx, 12 + h - 1, cz, gold)
    for k in range(14):                          # 열린 뚜껑
        a = math.radians(105)
        m.box(0, 11 + round(k * math.sin(a)), 10 + round(-k * math.cos(a)), 29, 11 + round(k * math.sin(a)), 11 + round(-k * math.cos(a)),
              lambda x, y, z, k=k: gold if x in (0, 29) or k in (0, 13) else dark if k % 4 == 3 else wood)
    m.box(13, 5, -10, 16, 9, -10, gold)
    m.box(14, 6, -11, 15, 7, -11, dark)
    return m


KINDS = ["smelt", "chub", "crucian", "saury", "sandfish", "snowflake", "hoppang", "icicle",
         "trout", "catfish", "mackerel", "pollock", "squid", "injeolmi", "star_smelt",
         "masu", "mandarin", "cod", "flounder", "snow_crab", "bell_puffer", "moon_squid", "cloud_ray",
         "yellowtail", "sturgeon", "lantern_angler", "tteokguk_whale", "aurora", "moon_sunfish",
         "golden_carp", "sunrise_bream", "firework_goldfish", "imugi", "red_sheep",
         "boot", "bottle", "chip_box"]


def build(name):
    return globals()[name]()


def sheet(path, names, cell=(300, 210), cols=5):
    from PIL import Image, ImageDraw
    rows = (len(names) + cols - 1) // cols
    img = Image.new("RGB", (cell[0] * cols, cell[1] * rows), (46, 58, 74))
    d = ImageDraw.Draw(img)
    for i, n in enumerate(names):
        m = build(n)
        x, y = i % cols * cell[0], i // cols * cell[1]
        img.paste(render(m, cell[0] - 4, cell[1] - 20, yaw=-32, pitch=16), (x + 2, y + 2))
        d.text((x + 6, y + cell[1] - 16), f"{n}  {len(m.vox)}", fill=(230, 236, 244))
    img.save(path)


if __name__ == "__main__":
    if len(sys.argv) > 2 and sys.argv[1] == "--sheet":
        sheet(sys.argv[2], sys.argv[3:] or KINDS)
    else:
        os.makedirs(OUT, exist_ok=True)
        for n in KINDS:
            build(n).write(os.path.join(OUT, n + ".json"))
        print(len(KINDS), "models")
