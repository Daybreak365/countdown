"""유럽 건축·겨울 축제·그랜드 카지노 블록의 재질. 돌은 4칸짜리 큰 장(32픽셀/칸), 지붕은 한 칸 32픽셀, 나머지는 16픽셀."""
import json
import math

import numpy as np

from textures import OUT, alpha, cloth, grain, marble, metal, noise, rgb, save, shade, wood


def stone(base, seed, joint=0.9, speck=0.03):
    """결이 고운 석재 네 칸: 두 칸짜리 판의 가는 이음매."""
    v = noise(128, (32, 32), seed) * 0.045 + noise(128, (8, 16), seed + 1) * 0.03 + grain(128, seed + 2, speck)
    a = shade(base, v, 1)
    if joint < 1:
        a[::64] *= joint
        a[:, ::64] *= joint
    return a


def roof(name, base, kind, seed):
    n = 32
    y, x = np.mgrid[0:n, 0:n]
    v = noise(n, (8, 8), seed) * 0.08 + grain(n, seed + 1, 0.05)
    if kind == "tile":          # 둥근 기와: 두 줄, 줄마다 반 장 어긋난다
        row, r = y // 16, y % 16
        c = ((x + (row % 2) * 4) % 8 + 0.5) / 8
        v = v + 0.34 * (np.sin(c * math.pi) - 0.62) - 0.42 * (r >= 14) + 0.10 * (r < 2)
        v += np.random.default_rng(seed + 2).uniform(-0.12, 0.12, (2, 5))[row, ((x + (row % 2) * 4) // 8) % 4]
    elif kind == "slate":       # 납작한 돌판: 네 줄
        row, r = y // 8, y % 8
        u = x + (row % 2) * 4
        v = v - 0.32 * (r == 7) - 0.22 * (u % 8 == 0) + np.random.default_rng(seed + 2).uniform(-0.14, 0.14, (4, 5))[row, (u // 8) % 4]
    elif kind == "seam":        # 금속판: 세로 돌출 이음
        u = x % 16
        v = v * 0.6 + 0.26 * (u == 0) - 0.30 * (u == 1) - 0.12 * (y % 32 == 31)
    else:                       # 나무 널
        row, r = y // 8, y % 8
        u = x + (row % 3) * 5
        v = v - 0.40 * (r == 7) - 0.26 * (u % 8 == 0) + np.random.default_rng(seed + 2).uniform(-0.16, 0.16, (4, 6))[row, (u // 8) % 4]
    return shade(base, v, 1)


def arch():
    save("wall/limestone", stone(0xE9E2D2, 200))
    save("wall/sandstone", stone(0xD2B27C, 210))
    save("wall/black_stone", stone(0x2B2B30, 220, 0.8))
    save("wall/ivory_marble", marble(0xE9DFC8, 0xB08F55, 230))
    save("wall/brick", bricks(0x8E4436, 240))
    for n, (c, k) in dict(red_tile=(0xA8452F, "tile"), slate=(0x4A5360, "slate"), gray_stone=(0x5F636A, "slate"), copper=(0xB86E42, "seam"), oxidized=(0x5FA48C, "seam"), green_metal=(0x24483A, "seam"), wood=(0x6B4A2E, "shingle")).items():
        save("roof/" + n, roof(n, c, k, 300 + len(n) * 7 + c % 13))
    save("mat/silver", metal(0xBFC5CC, 320))
    save("mat/bronze", metal(0x7A5230, 323, True))
    ox = metal(0x4F8F7C, 326)
    t = np.clip(noise(16, (4, 4), 329) * 1.6 - 0.2, 0, 1)[..., None]
    save("mat/oxidized", ox * (1 - t) + metal(0x7DB9A0, 327) * t)
    save("mat/oxidized_bronze", metal(0x3F7465, 331) * (1 - t * 0.5) + rgb(0x7A5230) * t * 0.5)
    save("mat/black_iron", metal(0x232428, 334, True))
    save("mat/satin_ivory", cloth(0xEFE6D2, 336, 0.02))
    for i, (n, c) in enumerate(dict(red=0xC4202E, burgundy=0x8A1B34, green=0x1C6B45, gold=0xD6A640, white=0xF3EDE2).items()):
        y, x = np.mgrid[0:16, 0:16]
        save("mat/satin_" + n, shade(c, 0.10 * np.sin((x + y * 0.4) / 16 * 4 * math.pi) + noise(16, (16, 4), 340 + i) * 0.05, 1))
    # 얼음: 맑은·흰·푸른
    v = noise(16, (8, 2), 350) * 0.12 + grain(16, 351, 0.03)
    save("mat/clear_ice", alpha(shade(0xDDF2FB, v, 1), 135))
    save("mat/white_ice", alpha(shade(0xF4FAFD, v, 1), 225))
    save("mat/blue_ice", alpha(shade(0x8CC9F0, v, 1), 190))
    # 창유리와 색유리
    y, x = np.mgrid[0:16, 0:16]
    g = np.full((16, 16, 4), 0.0)
    g[..., :3] = rgb(0xC9E0EA)
    g[..., 3] = 58 + 50 * (((x + y) % 16) < 3) + 26 * (((x + y) % 16) == 5)
    save("mat/pane", g)
    save("mat/pane_lit", rgb(0xFFE2A4)[None, None] * (0.93 + 0.07 * np.cos(np.hypot(x - 7.5, y - 7.5) / 5))[..., None])
    for n, c in dict(red=0xC22A34, blue=0x2F5FC4, green=0x2D9A62, amber=0xE8A53A, violet=0x7A3FB0).items():
        a = alpha(shade(c, noise(16, (4, 4), 360 + len(n)) * 0.16, 1), 176)
        save("mat/stained_" + n, a)
    # 천장 유리: 뒤에서 빛나는 것(불투명)과 하늘이 비치는 것
    for i, (n, c, al) in enumerate((("clear", 0xDCEEF6, 60), ("milk", 0xF6F2E8, 150), ("champagne", 0xF0D49A, 150), ("deco", 0x20386E, 170))):
        v = noise(16, (8, 8), 370 + i) * 0.05
        d = np.hypot(x - 7.5, y - 7.5) / 10.6
        save(f"sky/{n}", alpha(shade(c, v, 1), al))
        lit = {"clear": 0xEAF4FA, "milk": 0xFFF6E2, "champagne": 0xFFE0A0, "deco": 0x3C62B8}[n]
        save(f"sky/{n}_lit", shade(lit, v - 0.10 * d ** 2, 1))
    save("sky/amber", alpha(np.tile(rgb(0xF0B848), (16, 16, 1)), 190))
    save("sky/amber_lit", np.tile(rgb(0xFFCB62), (16, 16, 1)))
    # 물: 아래로 흐르는 여덟 장
    fr = []
    n0, n1 = noise(16, (8, 2), 380), noise(16, (4, 4), 381)
    for f in range(8):
        a = np.zeros((16, 16, 4))
        q = np.roll(n0, f * 2, 0) * 0.7 + np.roll(n1, f * 4, 0) * 0.5
        a[..., :3] = np.clip(rgb(0xBFE3F5)[None, None] * (1 + q[..., None] * 0.28), 0, 255)
        a[..., 3] = np.clip(150 + q * 130, 60, 235)
        fr.append(a)
    save("mat/water", np.vstack(fr))
    (OUT / "mat/water.png.mcmeta").write_text(json.dumps({"animation": {"frametime": 2}}), encoding="utf8")
    save("mat/pool", alpha(shade(0x5FB2D8, noise(16, (4, 4), 385) * 0.14, 1), 170))
    # 거울 바탕 (색은 셰이더가 얹는다)
    m = 0.88 + 0.06 * noise(16, (16, 16), 390)
    save("mat/mirror", np.repeat((m * 255)[..., None], 3, 2))
    save("mat/card_red", card(0xB3202C))
    save("mat/card_blue", card(0x2447A0))
    save("mat/card_edge", np.where(((np.mgrid[0:16, 0:16][1]) % 2 == 0)[..., None], rgb(0xF6F3EA), rgb(0xD2CEC2)))
    save("mat/ebony", wood(0x1F1712, 392))


def bricks(base, seed):
    n = 128
    y, x = np.mgrid[0:n, 0:n]
    row = y // 8
    u = (x + (row % 2) * 8) % n
    tone = np.random.default_rng(seed).uniform(-0.16, 0.16, (16, 8))[row, u // 16]
    v = tone + grain(n, seed + 1, 0.05) + noise(n, (4, 4), seed + 2) * 0.05
    a = shade(base, v, 1)
    a[(y % 8 == 7) | (u % 16 == 15)] = rgb(0xB9AFA2)
    return a


def card(c):
    y, x = np.mgrid[0:16, 0:16]
    a = np.where((((x + y) % 4 == 0) | ((x - y) % 4 == 0))[..., None], rgb(0xF2EBDC), rgb(c))
    e = (x < 1) | (x > 14) | (y < 1) | (y > 14)
    a[e] = rgb(0xF6F3EA)
    return a


if __name__ == "__main__":
    arch()
