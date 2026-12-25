"""재질·카펫·벽·전구 텍스처를 그린다. 모두 코드로 그리므로 저작권 걱정이 없고 언제든 다시 만들 수 있다."""
import shutil
from pathlib import Path
import json
import math

import numpy as np
from PIL import Image, ImageDraw

from core import ASSETS, PAL

OUT = ASSETS / "textures/block/decor"
ITEM = ASSETS / "textures/item/decor"


def rgb(h):
    return np.array([(h >> 16) & 255, (h >> 8) & 255, h & 255], float)


def save(name, a, root=None):
    p = (root or OUT) / (name + ".png")
    p.parent.mkdir(parents=True, exist_ok=True)
    if isinstance(a, np.ndarray):
        a = Image.fromarray(np.clip(np.round(a), 0, 255).astype(np.uint8), "RGBA" if a.shape[2] == 4 else "RGB")
    a.save(p)


def noise(n, cell, seed, m=None):
    """이음매 없는 부드러운 잡음 (-1~1)."""
    m = m or n
    r = np.random.default_rng(seed)
    gy, gx = max(1, n // cell[0]), max(1, m // cell[1])
    g = r.uniform(-1, 1, (gy, gx))
    y, x = np.arange(n) / cell[0], np.arange(m) / cell[1]
    y0, x0 = np.floor(y).astype(int), np.floor(x).astype(int)
    fy, fx = (y - y0)[:, None], (x - x0)[None]
    fy, fx = fy * fy * (3 - 2 * fy), fx * fx * (3 - 2 * fx)
    a, b = g[y0 % gy][:, x0 % gx], g[y0 % gy][:, (x0 + 1) % gx]
    c, d = g[(y0 + 1) % gy][:, x0 % gx], g[(y0 + 1) % gy][:, (x0 + 1) % gx]
    return (a * (1 - fx) + b * fx) * (1 - fy) + (c * (1 - fx) + d * fx) * fy


def shade(base, v, amt):
    return rgb(base)[None, None] * (1 + v[..., None] * amt)


def grain(n, seed, amt=0.05):
    return np.random.default_rng(seed).uniform(-1, 1, (n, n)) * amt


def wood(base, seed, planks=0):
    v = noise(16, (16, 2), seed) * 0.13 + noise(16, (8, 1), seed + 1) * 0.10 + grain(16, seed + 2, 0.03)
    a = shade(base, v, 1)
    if planks:
        a[:, ::planks] *= 0.72
    return a


def metal(base, seed, brushed=False):
    v = noise(16, (8, 8), seed) * 0.10 + (noise(16, (1, 16), seed + 1) * 0.08 if brushed else 0) + grain(16, seed + 2, 0.02)
    y, x = np.mgrid[0:16, 0:16]
    v = v + 0.08 * np.cos((x + y) / 16 * 2 * math.pi)
    return shade(base, v, 1)


def cloth(base, seed, amt=0.07):
    y, x = np.mgrid[0:16, 0:16]
    return shade(base, ((x + y) % 2 - 0.5) * 0.06 + grain(16, seed, amt) + noise(16, (8, 8), seed + 1) * 0.05, 1)


def leather(base, seed):
    v = noise(16, (4, 4), seed) * 0.07 + noise(16, (2, 2), seed + 1) * 0.06 + grain(16, seed + 2, 0.03)
    return shade(base, v, 1)


def alpha(a, al):
    al = np.full(a.shape[:2], al, float) if np.isscalar(al) else al
    return np.dstack([a, al])


def materials():
    save("mat/walnut", wood(0x5A3A24, 1))
    save("mat/walnut_dark", wood(0x3A2417, 4))
    save("mat/dark_oak", wood(0x2E1D10, 7))
    save("mat/plank", wood(0x8A6238, 10, 8))
    save("mat/gold", metal(0xD9AE4E, 12))
    save("mat/brass", metal(0xB88A3C, 15, True))
    save("mat/copper", metal(0xB0683C, 18))
    save("mat/chrome", metal(0xC4CCD6, 21, True))
    save("mat/brushed", metal(0x6E757E, 24, True))
    save("mat/black", metal(0x1B1B20, 27) * 1.0)
    save("mat/iron", metal(0x3A3D44, 28, True))
    save("mat/white", np.full((16, 16, 3), 252.0) + grain(16, 30, 3)[..., None])
    save("mat/snow", shade(0xF3F8FD, noise(16, (4, 4), 31) * 0.025 + grain(16, 32, 0.012), 1))
    save("mat/porcelain", shade(0xF2EEE6, noise(16, (8, 8), 33) * 0.02, 1))
    save("mat/hanji", shade(0xFBEFD2, noise(16, (2, 8), 34) * 0.05 + noise(16, (8, 2), 35) * 0.05 + grain(16, 36, 0.02), 1))
    save("mat/frosted", shade(0xF8F4EA, noise(16, (16, 2), 37) * 0.05, 1))
    save("mat/socket", metal(0x6B4A20, 38))
    save("mat/marquee_bed", metal(0x3A0F14, 40))
    save("mat/leather_red", leather(0xA3222A, 42))
    save("mat/leather_black", leather(0x25242A, 45))
    save("mat/leather_white", leather(0xDDD5C6, 48))
    for i, (n, c) in enumerate({"red": 0x8E1626, "black": 0x1E1B20, "navy": 0x1B2A5A, "burgundy": 0x6A1528, "emerald": 0x0F5A41, "purple": 0x4A2070, "gold": 0xB98C35, "cream": 0xE4D6BC}.items()):
        save("mat/velvet_" + n, cloth(c, 50 + i))
    save("mat/linen", cloth(0xF1ECE2, 60, 0.03))
    save("mat/stone", shade(0x7C7F86, noise(16, (4, 4), 61) * 0.16 + noise(16, (2, 2), 62) * 0.10 + grain(16, 63, 0.05), 1))
    save("mat/stone_dark", shade(0x4B4E55, noise(16, (4, 4), 64) * 0.16 + grain(16, 65, 0.07), 1))
    save("mat/plaster", shade(0xEDE8DC, noise(16, (8, 8), 66) * 0.02 + grain(16, 67, 0.02), 1))
    save("mat/roof_tile", shade(0x3E444E, noise(16, (4, 2), 68) * 0.12 + grain(16, 69, 0.05), 1))
    save("mat/charcoal", shade(0x2A2523, noise(16, (4, 4), 70) * 0.25 + grain(16, 71, 0.10), 1))
    ember = shade(0x3A1A10, noise(16, (4, 4), 72) * 0.3, 1)
    hot = np.clip(noise(16, (4, 4), 73) * 2, 0, 1)[..., None]
    save("mat/ember", ember * (1 - hot) + rgb(0xFF8A2A) * hot)
    save("mat/soil", shade(0x3E2A1C, noise(16, (2, 2), 74) * 0.2 + grain(16, 75, 0.1), 1))
    save("mat/terracotta", shade(0xA4553A, noise(16, (8, 8), 76) * 0.08 + grain(16, 77, 0.03), 1))
    save("mat/chalkboard", shade(0x23282A, noise(16, (8, 4), 78) * 0.12 + grain(16, 79, 0.05), 1))
    # 통나무: 껍질과 나이테
    v = noise(16, (8, 2), 80) * 0.22 + noise(16, (4, 1), 81) * 0.16
    save("mat/bark", shade(0x5B4632, v, 1))
    y, x = np.mgrid[0:16, 0:16] - 7.5
    r = np.hypot(x, y)
    a = shade(0xC39A66, np.sin(r * 2.6) * 0.12 + grain(16, 82, 0.03), 1)
    a[np.maximum(abs(x), abs(y)) > 7] = rgb(0x5B4632)
    save("mat/log_end", a)
    # 반투명 유리·얼음·술
    g = np.zeros((16, 16, 4))
    g[..., :3] = rgb(0xDCEBF2)
    g[..., 3] = 46
    for i in range(16):
        g[i, (3 - i) % 16, 3] = 90
        g[i, (4 - i) % 16, 3] = 74
    save("mat/glass", g)
    gw = g.copy()
    gw[..., :3] = rgb(0xD5E8F2)
    gw[..., 3] = 84
    for c_ in (2, 3, 9, 14): gw[:, c_, 3] = 150
    save("mat/glassware", gw)
    save("mat/glass_rim", alpha(np.tile(rgb(0xEAF4FA), (16, 16, 1)), 205))
    gy = np.abs(np.mgrid[0:16, 0:16][0] - 9) / 9
    save("mat/shade_lit", rgb(0xFFF0CC) * (1 - gy[..., None] * 0.9) + rgb(0xF0B25E) * gy[..., None] * 0.9)
    save("mat/glass_amber", alpha(np.tile(rgb(0xE0912E), (16, 16, 1)), 190))
    save("mat/liquid", alpha(np.tile(rgb(0xD9822B), (16, 16, 1)), 215))
    save("mat/ice", alpha(shade(0xCFEAF8, noise(16, (4, 4), 83) * 0.12, 1), 190))
    # 크리스털과 전구 유리 (색은 정점이 정한다)
    y, x = np.mgrid[0:16, 0:16]
    save("mat/crystal", np.repeat((205 + 50 * ((x + y) % 5 == 0) + 30 * (x < 3))[..., None], 3, 2).astype(float))
    d = np.hypot(x - 7.5, y - 7.5) / 10.6
    save("mat/glass_bulb", np.repeat((255 - 46 * d ** 2)[..., None], 3, 2))
    led = np.tile(rgb(0x0C0D10), (16, 16, 1))
    led[::1, ::1] += ((x % 2 == 0) & (y % 2 == 0))[..., None] * rgb(0x0A0A0E)
    save("mat/led_off", led)
    # 솔잎·잎사귀 (구멍 뚫린 판)
    im = Image.new("RGBA", (32, 32), (0, 0, 0, 0))
    dr = ImageDraw.Draw(im)
    rng = np.random.default_rng(84)
    dr.line([(0, 16), (31, 16)], fill=(74, 52, 30, 255), width=2)
    for i in range(0, 32, 1):
        for s in (-1, 1):
            c = [(28, 74, 42), (36, 92, 50), (52, 112, 62), (22, 60, 36)][rng.integers(4)]
            ln = rng.integers(8, 15)
            dr.line([(i, 16), (i + 6, 16 + s * ln)], fill=c + (255,), width=1)
    save("mat/pine_sprig", im)
    needle = np.zeros((16, 16, 4))
    r = np.random.default_rng(85)
    cols = np.array([[26, 70, 40], [34, 88, 48], [48, 106, 58], [20, 54, 34]], float)
    needle[..., :3] = cols[r.integers(0, 4, (16, 16))]
    needle[..., 3] = 255
    save("mat/pine_solid", needle[..., :3])
    needle[..., 3] = np.where(r.uniform(0, 1, (16, 16)) < 0.34, 0, 255)
    save("mat/pine", needle)
    for n, cs in {"leaf": [0x2E5E33, 0x3B7440, 0x244C2B], "leaf_red": [0xB81E2C, 0xD2303A, 0x941722], "leaf_white": [0xF4EFE0, 0xE6DEC8, 0xFFFBEF], "leaf_pink": [0xE68AA0, 0xF2A6B6, 0xD06E88]}.items():
        a = np.zeros((16, 16, 4))
        yy, xx = np.mgrid[0:16, 0:16]
        w = 6.8 * np.sin(np.clip((yy + 0.5) / 16, 0, 1) * math.pi) ** 0.8
        on = abs(xx - 7.5) <= w
        pick = np.random.default_rng(86).integers(0, 3, (16, 16))
        for k, c in enumerate(cs):
            a[pick == k, :3] = rgb(c)
        a[abs(xx - 7.5) < 0.6, :3] = rgb(cs[2])
        a[..., 3] = np.where(on, 255, 0)
        save("mat/" + n, a)
    # 천막 줄무늬
    for n, c in {"red": 0xB3202C, "green": 0x1F6B45, "navy": 0x22386E}.items():
        a = cloth(0xF3EDE0, 90)
        a[:, 0:4] = cloth(c, 91)[:, 0:4]
        a[:, 8:12] = cloth(c, 92)[:, 8:12]
        save("mat/awning_" + n, a)
    # 불꽃: 세로로 흐르는 8장
    fr = []
    for f in range(8):
        im = np.zeros((16, 16, 4))
        n1 = np.roll(noise(16, (4, 4), 93), -f * 2, 0)
        yy, xx = np.mgrid[0:16, 0:16]
        h = 1 - yy / 15
        body = 1.15 - h * 1.05 - abs(xx - 7.5) / 9 * (0.6 + h) + n1 * 0.34
        im[..., 0] = 255
        im[..., 1] = np.clip(90 + body * 260, 60, 245)
        im[..., 2] = np.clip(body * 240 - 60, 10, 190)
        im[..., 3] = np.where(body > 0.22, 255, 0)
        fr.append(im)
    save("mat/flame", np.vstack(fr))
    (OUT / "mat/flame.png.mcmeta").write_text(json.dumps({"animation": {"frametime": 2}}), encoding="utf8")
    leds()
    dancheong()


def leds():
    """깜빡이는 꼬마전구 (모델 안에 박힌 것: 트리·리스·솔가지). 색 여섯, 서로 다른 박자."""
    for i, c in enumerate([0xFFD07A, 0xFF4A3D, 0x4BE07A, 0x4AA8FF, 0xFFB52E, 0xFF6FC0]):
        fr = []
        for f in range(8):
            b = 0.55 + 0.45 * math.sin((f + i * 3) / 8 * 2 * math.pi)
            fr.append(np.tile(rgb(c) * (0.35 + 0.65 * b) + 255 * 0.28 * b, (16, 16, 1)))
        save(f"mat/fairy_{i}", np.vstack(fr))
        (OUT / f"mat/fairy_{i}.png.mcmeta").write_text(json.dumps({"animation": {"frametime": 5, "interpolate": True}}), encoding="utf8")


def bulbs():
    """마키 전구: 방식마다 위상별 애니메이션. 밝기만 담고 색은 모델이 곱한다."""
    y, x = np.mgrid[0:16, 0:16]
    glass = 1 - 0.10 * (np.maximum(abs(x - 7.5), abs(y - 7.5)) > 6)
    specs = {
        "steady": (1, 1, lambda p, f: 1.0),
        "chase": (4, 4, lambda p, f: [1, 0.5, 0.2, 0.2][(f - p) % 4]),
        "chase_reverse": (4, 4, lambda p, f: [1, 0.5, 0.2, 0.2][(f + p) % 4]),
        "bounce": (8, 14, lambda p, f: 1.0 if abs((f if f < 8 else 14 - f) - p) < 1 else 0.45 if abs((f if f < 8 else 14 - f) - p) < 2 else 0.18),
        "odd_even": (2, 2, lambda p, f: 1.0 if (f + p) % 2 == 0 else 0.2),
        "twinkle": (8, 16, lambda p, f: [1, 1, .9, .3, .8, 1, .5, .2, .9, 1, 1, .6, .2, .7, 1, .9][(f * 1 + p * 5) % 16]),
        "wave": (8, 8, lambda p, f: 0.2 + 0.8 * (0.5 + 0.5 * math.cos((f - p) / 8 * 2 * math.pi)) ** 1.5),
    }
    time = {"chase": 3, "chase_reverse": 3, "bounce": 2, "odd_even": 10, "twinkle": 4, "wave": 3}
    for mode, (n, frames, fn) in specs.items():
        for p in range(n):
            fr = [np.repeat((glass * (0.22 + 0.78 * fn(p, f)) * 255)[..., None], 3, 2) for f in range(frames)]
            save(f"bulb/{mode}_{p}", np.vstack(fr))
            r = np.clip(1 - np.hypot(x - 7.5, y - 7.5) / 8, 0, 1) ** 1.4
            save(f"bulb/halo_{mode}_{p}", np.vstack([np.dstack([np.full((16, 16, 3), 255.0), r * 235 * max(0, fn(p, f) - 0.15)]) for f in range(frames)]))
            if frames > 1:
                for n_ in (f"{mode}_{p}", f"halo_{mode}_{p}"): (OUT / f"bulb/{n_}.png.mcmeta").write_text(json.dumps({"animation": {"frametime": time[mode], "interpolate": mode in ("wave", "twinkle")}}), encoding="utf8")


# ------------------------------------------------------------------ 카펫

CARPET = {   # 바탕, 어두운 바탕, 무늬(금), 밝은 무늬, 포인트
    "burgundy": (0x5E1220, 0x470C18, 0xC79A45, 0xE6C679, 0x8C2434), "navy": (0x16234E, 0x0F1938, 0xC79A45, 0xE6C679, 0x2C4486),
    "emerald": (0x0D4A37, 0x093628, 0xC79A45, 0xE6C679, 0x1C7356), "purple": (0x3D1A5E, 0x2C1246, 0xC79A45, 0xE6C679, 0x653090),
    "black": (0x1A181C, 0x100F12, 0xBE923F, 0xE0BE70, 0x3A353E), "cream": (0xDCCBA8, 0xCBB78F, 0x7C5530, 0x59391E, 0xB79A6C),
    "red": (0x8E1420, 0x76101A, 0xC79A45, 0xE6C679, 0xAA2430)}
PATTERNS = ["arabesque", "diamond", "suits", "deco", "floral", "chips", "plain"]
S = 4   # 네 배로 그려 줄인다


class Wrap:
    """가장자리를 넘은 그림이 반대쪽에서 이어지는 도화지 (N 픽셀)."""

    def __init__(self, n, bg, wrap=True):
        self.n = n
        self.wrap = wrap
        self.im = Image.new("RGB", (n * S, n * S), bg)
        self.d = ImageDraw.Draw(self.im)

    def each(self, fn):
        k = self.n * S
        if not self.wrap:      # 겹치는 차례가 중요한 무늬는 넉넉히 넓게 직접 그린다
            fn(lambda x, y: (x * S, y * S))
            return
        for ox in (-k, 0, k):
            for oy in (-k, 0, k):
                fn(lambda x, y: (x * S + ox, y * S + oy))

    def line(self, pts, c, w):
        def f(t):
            q = [t(*p) for p in pts]
            self.d.line(q, fill=c, width=max(1, round(w * S)), joint="curve")
            for x, y in (q[0], q[-1]):
                r = w * S / 2
                self.d.ellipse([x - r, y - r, x + r, y + r], fill=c)
        self.each(f)

    def poly(self, pts, c):
        self.each(lambda t: self.d.polygon([t(*p) for p in pts], fill=c))

    def dot(self, x, y, r, c, w=0):
        def f(t):
            a, b = t(x, y)
            if w:
                self.d.ellipse([a - r * S, b - r * S, a + r * S, b + r * S], outline=c, width=max(1, round(w * S)))
            else:
                self.d.ellipse([a - r * S, b - r * S, a + r * S, b + r * S], fill=c)
        self.each(f)

    def done(self):
        return np.asarray(self.im.resize((self.n, self.n), Image.LANCZOS), float)


def tup(h):
    return (h >> 16 & 255, h >> 8 & 255, h & 255)


def spiral(cx, cy, r, a0, turns, flip=1):
    pts = []
    n = 26
    for i in range(n + 1):
        t = i / n
        a = a0 + flip * turns * 2 * math.pi * t
        q = r * (1 - 0.82 * t)
        pts.append((cx + q * math.cos(a), cy + q * math.sin(a)))
    return pts


def leaf(w, x, y, a, ln, wd, c):
    pts = []
    for i in range(9):
        t = i / 8
        pts.append((t * ln, math.sin(t * math.pi) * wd))
    pts += [(p[0], -p[1]) for p in reversed(pts)]
    ca, sa = math.cos(a), math.sin(a)
    w.poly([(x + p[0] * ca - p[1] * sa, y + p[0] * sa + p[1] * ca) for p in pts], c)


SUIT = {
    "diamond": [[(0, -1), (0.72, 0), (0, 1), (-0.72, 0)]],
    "heart": [[(math.copysign(abs(math.sin(t)) ** 3, math.sin(t)) * 0.95, -(13 * math.cos(t) - 5 * math.cos(2 * t) - 2 * math.cos(3 * t) - math.cos(4 * t)) / 16) for t in np.linspace(0, 2 * math.pi, 40)]],
}


def suit(w, name, x, y, r, c):
    if name in ("diamond", "heart"):
        w.poly([(x + p[0] * r, y + p[1] * r) for p in SUIT[name][0]], c)
        return
    if name == "spade":
        w.poly([(x + p[0] * r, y - p[1] * r * 0.92 - r * 0.12) for p in SUIT["heart"][0]], c)
    else:
        for dx, dy in ((0, -0.48), (-0.5, 0.18), (0.5, 0.18)):
            w.dot(x + dx * r, y + dy * r, r * 0.45, c)
    w.poly([(x, y), (x + r * 0.42, y + r), (x - r * 0.42, y + r)], c)


def carpet_pattern(name, cols):
    bg, dark, gold, hi, acc = (tup(c) for c in cols)
    w = Wrap(128, bg)
    if name == "arabesque":
        # 64칸 격자에 엇갈린 메달리온, 사이를 잇는 덩굴
        for cx, cy, main in ((32, 32, 1), (96, 96, 1), (96, 32, 0), (32, 96, 0)):
            if main:
                w.poly([(cx + 27 * math.cos(a) * (1 + 0.16 * math.cos(8 * a)), cy + 27 * math.sin(a) * (1 + 0.16 * math.cos(8 * a))) for a in np.linspace(0, 2 * math.pi, 80)], dark)
                w.line([(cx + 25 * math.cos(a) * (1 + 0.16 * math.cos(8 * a)), cy + 25 * math.sin(a) * (1 + 0.16 * math.cos(8 * a))) for a in np.linspace(0, 2 * math.pi, 80)], gold, 1.3)
                for k in range(8):
                    a = k * math.pi / 4
                    leaf(w, cx + 5 * math.cos(a), cy + 5 * math.sin(a), a, 13, 3.4, gold if k % 2 == 0 else acc)
                    w.dot(cx + 20.5 * math.cos(a + math.pi / 8), cy + 20.5 * math.sin(a + math.pi / 8), 1.3, hi)
                w.dot(cx, cy, 4.4, hi)
                w.dot(cx, cy, 2.4, bg)
            else:
                for k in range(4):
                    a = k * math.pi / 2
                    for fl in (1, -1):
                        w.line(spiral(cx + 13 * math.cos(a + fl * 0.42), cy + 13 * math.sin(a + fl * 0.42), 7.4, a + math.pi, 1.1, fl), gold, 1.4)
                    leaf(w, cx, cy, a + math.pi / 4, 15, 3.2, acc)
                    leaf(w, cx, cy, a, 10, 2.4, hi)
        for cx, cy in ((64, 64), (0, 0), (64, 0), (0, 64)):
            for k in range(4):
                a = k * math.pi / 2 + math.pi / 4
                leaf(w, cx + 2 * math.cos(a), cy + 2 * math.sin(a), a, 9, 2.6, gold)
                w.line([(cx + (9 + t) * math.cos(a) + 3 * math.sin(t / 9 * math.pi) * -math.sin(a), cy + (9 + t) * math.sin(a) + 3 * math.sin(t / 9 * math.pi) * math.cos(a)) for t in range(10)], gold, 0.9)
            w.dot(cx, cy, 2, hi)
    elif name == "diamond":
        for i in range(-1, 5):
            for j in range(-1, 5):
                cx, cy = i * 32 + 16, j * 32 + 16
                if 0 <= i < 4 and 0 <= j < 4:
                    if (i + j) % 2 == 0:
                        w.poly([(cx, cy - 15), (cx + 15, cy), (cx, cy + 15), (cx - 15, cy)], dark)
                    for r, c, t in ((15.5, gold, 1.5), (10.5, acc, 1.0)):
                        w.line([(cx, cy - r), (cx + r, cy), (cx, cy + r), (cx - r, cy), (cx, cy - r)], c, t)
                    w.poly([(cx, cy - 5), (cx + 5, cy), (cx, cy + 5), (cx - 5, cy)], gold if (i + j) % 2 == 0 else hi)
                    w.dot(cx - 16, cy - 16, 2.2, hi)
    elif name == "suits":
        names = ["spade", "heart", "club", "diamond"]
        for i in range(4):
            for j in range(4):
                cx, cy = i * 32 + 16, j * 32 + 16
                w.poly([(cx, cy - 14), (cx + 14, cy), (cx, cy + 14), (cx - 14, cy)], dark)
                w.line([(cx, cy - 14), (cx + 14, cy), (cx, cy + 14), (cx - 14, cy), (cx, cy - 14)], gold, 1.1)
                suit(w, names[(i + j * 2 + j // 2) % 4], cx, cy, 7, gold if (i + j) % 2 == 0 else hi)
                w.dot(cx - 16, cy - 16, 3.2, gold)
                w.dot(cx - 16, cy - 16, 1.7, bg)
    elif name == "deco":
        # 부채꼴 비늘 (아르데코)
        w = Wrap(128, bg, False)
        for row in range(10, -3, -1):
            for i in range(-1, 6):
                cx, cy = i * 32 + (16 if row % 2 else 0), row * 16 + 16
                for r, c in ((16, gold), (14.6, dark if row % 2 else bg), (11, acc), (10, dark if row % 2 else bg), (6.4, gold), (5, bg)):
                    w.dot(cx, cy, r, c)
                for k in range(-3, 4):
                    a = -math.pi / 2 + k * 0.36
                    w.line([(cx + 6 * math.cos(a), cy + 6 * math.sin(a)), (cx + 14.6 * math.cos(a), cy + 14.6 * math.sin(a))], gold, 0.8)
    elif name == "floral":
        for cx, cy, r in ((32, 32, 15), (96, 96, 15), (96, 32, 10), (32, 96, 10)):
            for k in range(6 if r > 12 else 5):
                n = 6 if r > 12 else 5
                a = k * 2 * math.pi / n + 0.3
                leaf(w, cx + 2 * math.cos(a), cy + 2 * math.sin(a), a, r, r * 0.33, gold if r > 12 else acc)
                leaf(w, cx + 2 * math.cos(a), cy + 2 * math.sin(a), a, r * 0.72, r * 0.18, hi if r > 12 else gold)
            w.dot(cx, cy, r * 0.24, dark)
            w.dot(cx, cy, r * 0.15, hi)
        for sx, sy in ((32, 32), (96, 96)):
            for q in range(4):
                a = q * math.pi / 2
                p = [(sx + 17 * math.cos(a) + t * 30 * math.cos(a) + 7 * math.sin(t * 2 * math.pi) * -math.sin(a), sy + 17 * math.sin(a) + t * 30 * math.sin(a) + 7 * math.sin(t * 2 * math.pi) * math.cos(a)) for t in np.linspace(0, 1, 14)]
                w.line(p, gold, 1.1)
                for t in (4, 9):
                    leaf(w, *p[t], a + (0.9 if t == 4 else -0.9), 8, 2.2, acc)
    elif name == "chips":
        for cx, cy, big in ((32, 32, 1), (96, 96, 1), (96, 32, 0), (32, 96, 0)):
            r = 21 if big else 13
            w.dot(cx, cy, r + 1.5, dark)
            w.dot(cx, cy, r, gold if big else acc)
            for k in range(8):
                a0 = k * math.pi / 4 - 0.17
                w.poly([(cx + r * math.cos(a0), cy + r * math.sin(a0)), (cx + r * math.cos(a0 + 0.34), cy + r * math.sin(a0 + 0.34)),
                        (cx + r * 0.72 * math.cos(a0 + 0.34), cy + r * 0.72 * math.sin(a0 + 0.34)), (cx + r * 0.72 * math.cos(a0), cy + r * 0.72 * math.sin(a0))], hi)
            w.dot(cx, cy, r * 0.70, bg)
            w.dot(cx, cy, r * 0.62, gold if big else hi, 1.0)
            suit(w, {(32, 32): "spade", (96, 96): "heart", (96, 32): "club", (32, 96): "diamond"}[(cx, cy)], cx, cy, r * 0.4, hi)
        for i in range(8):
            for j in range(8):
                if (i + j) % 2 == 0 and (i % 4 in (0,) or j % 4 in (0,)):
                    w.dot(i * 16, j * 16, 1.6, gold)
    a = w.done()
    n = 128
    # 털 결: 아주 옅은 잡음과 올 방향
    y, x = np.mgrid[0:n, 0:n]
    v = np.random.default_rng(hash(name) % 1000 if False else sum(map(ord, name))).uniform(-1, 1, (n, n)) * 0.055 + ((x + y) % 2 - 0.5) * 0.035 + noise(n, (32, 32), 5) * 0.03
    return a * (1 + v[..., None])


def carpet_border(cols):
    """32×32: 위 12줄 = 띠, 왼쪽 아래 12×12 = 바깥 모서리, 그 옆 = 안쪽 모서리. 바깥쪽이 위(와 오른쪽)."""
    bg, dark, gold, hi, acc = (rgb(c) for c in cols)
    a = np.tile(bg, (32, 32, 1))

    def band(t):   # t = 바깥에서부터 0~12
        if t < 1: return dark
        if t < 3: return gold
        if t < 3.6: return hi
        if t < 8.6: return dark
        if t < 9.4: return hi
        if t < 11: return gold
        return dark

    for y in range(12):
        for x in range(32):
            c = band(y + 0.5)
            # 띠 가운데: 8픽셀마다 마름모와 점
            dx = abs((x % 8) - 3.5)
            if 4 <= y < 8 and dx + abs(y - 5.5) <= 2.1:
                c = gold
            elif 4 <= y < 8 and (x % 8) in (0, 7) and y in (5, 6):
                c = acc
            a[y, x] = c
    for y in range(12):
        for x in range(12):
            t = min(y, 11 - x)      # 위와 오른쪽이 바깥
            c = band(t + 0.5)
            if abs(x - 5.5) + abs(y - 5.5) <= 2.6:
                c = hi if abs(x - 5.5) + abs(y - 5.5) <= 1.2 else gold
            a[12 + y, x] = c
            t = max(y, 11 - x)      # 안쪽: 구석(오른쪽 위)만 바깥
            c = band(t + 0.5)
            if abs(x - 5.5) + abs(y - 5.5) <= 2.6:
                c = hi if abs(x - 5.5) + abs(y - 5.5) <= 1.2 else gold
            a[12 + y, 12 + x] = c
    r = np.random.default_rng(9).uniform(-1, 1, (32, 32, 1)) * 0.05
    return a * (1 + r)


def medallion(n, cols):
    """n×n 칸 한가운데 큰 둥근 무늬. 가장자리는 바탕색이라 어느 카펫과도 이어진다."""
    bg, dark, gold, hi, acc = (tup(c) for c in cols)
    px = n * 32
    w = Wrap(px, bg)
    c = px / 2
    r = px * 0.485
    k = n * 4 + 4

    def ring(q, col, t):
        w.dot(c, c, q, col, t)

    w.poly([(c + (r + 3 * math.cos(k * a)) * math.cos(a), c + (r + 3 * math.cos(k * a)) * math.sin(a)) for a in np.linspace(0, 2 * math.pi, 400)], dark)
    ring(r - 4, gold, 2.4)
    ring(r - 8, hi, 1)
    for i in range(k):
        a = i * 2 * math.pi / k
        leaf(w, c + (r - 24) * math.cos(a), c + (r - 24) * math.sin(a), a, 13, 4.2, gold if i % 2 == 0 else acc)
    ring(r - 26, gold, 1.8)
    w.dot(c, c, r - 27, bg)
    inner = r - 27
    m = 12
    for i in range(m):
        a = i * 2 * math.pi / m
        for fl in (1, -1):
            w.line(spiral(c + inner * 0.76 * math.cos(a + fl * 0.13), c + inner * 0.76 * math.sin(a + fl * 0.13), inner * 0.12, a + math.pi, 1.15, fl), gold, 1.6)
        leaf(w, c + inner * 0.52 * math.cos(a), c + inner * 0.52 * math.sin(a), a, inner * 0.36, inner * 0.045, acc if i % 2 else hi)
    ring(inner * 0.52, gold, 2)
    w.dot(c, c, inner * 0.50, dark)
    for i in range(16):
        a = i * math.pi / 8
        leaf(w, c + inner * 0.12 * math.cos(a), c + inner * 0.12 * math.sin(a), a, inner * (0.36 if i % 2 == 0 else 0.26), inner * 0.05, gold if i % 2 == 0 else hi)
    for i, s in enumerate(("spade", "heart", "club", "diamond")):
        a = i * math.pi / 2 + math.pi / 4
        w.dot(c + inner * 0.63 * math.cos(a), c + inner * 0.63 * math.sin(a), inner * 0.085, dark)
        w.dot(c + inner * 0.63 * math.cos(a), c + inner * 0.63 * math.sin(a), inner * 0.085, gold, 1.2)
        suit(w, s, c + inner * 0.63 * math.cos(a), c + inner * 0.63 * math.sin(a), inner * 0.05, hi)
    w.dot(c, c, inner * 0.13, hi)
    w.dot(c, c, inner * 0.10, bg)
    w.dot(c, c, inner * 0.05, gold)
    a = w.done()
    v = np.random.default_rng(n).uniform(-1, 1, (px, px)) * 0.055
    return a * (1 + v[..., None])


def carpets():
    for name, cols in CARPET.items():
        for p in PATTERNS:
            save(f"carpet/{name}_{p}", carpet_pattern(p, cols))
        save(f"carpet/{name}_border", carpet_border(cols))
        save(f"carpet/{name}_pile", cloth(cols[0], 7, 0.09))
        save(f"carpet/{name}_medallion5", medallion(5, cols))
        save(f"carpet/{name}_medallion7", medallion(7, cols))


# ------------------------------------------------------------------ 벽

def marble(base, vein, seed, n=128):
    big = noise(n, (64, 64), seed) * 0.9 + noise(n, (32, 32), seed + 1) * 0.5 + noise(n, (16, 16), seed + 2) * 0.25
    y, x = np.mgrid[0:n, 0:n] / n * 2 * math.pi
    v1 = np.exp(-(np.sin(x + y + big * 3.2) / 0.05) ** 2) * np.clip(0.5 + noise(n, (32, 32), seed + 3), 0, 1)
    v2 = np.exp(-(np.sin(2 * x - y + big * 4.4 + 1) / 0.07) ** 2) * np.clip(0.3 + noise(n, (32, 32), seed + 4), 0, 1) * 0.6
    cloud = noise(n, (32, 32), seed + 5) * 0.10 + noise(n, (8, 8), seed + 6) * 0.05
    a = shade(base, cloud, 1)
    t = np.clip(v1 + v2, 0, 1)[..., None]
    a = a * (1 - t) + rgb(vein) * t
    # 32칸(한 블록)마다 두 블록 크기 판의 아주 가는 이음매
    a[::64] *= 0.86
    a[:, ::64] *= 0.86
    return a


def quilt(base, seed):
    y, x = np.mgrid[0:32, 0:32] + 0.5
    # 꿰맨 줄: (4,8) (12,8) (8,0) (0,0) 를 지나는 마름모 (16 단위) → 32 픽셀
    u, v = x / 2, y / 2
    d1 = abs(((u + v / 2 + 0) / 8) % 1 - 0.5) * 2      # 줄에서 1
    d2 = abs(((u - v / 2 + 0) / 8) % 1 - 0.5) * 2
    puff = (1 - d1 ** 3) * (1 - d2 ** 3)
    lightdir = np.gradient(puff)
    v = (puff - 0.55) * 0.42 - (lightdir[0] * 1.3 + lightdir[1] * 0.5) + np.random.default_rng(seed).uniform(-1, 1, (32, 32)) * 0.02
    return shade(base, v, 1)


def walls():
    save("wall/black_marble", marble(0x17171B, 0xB9B2A2, 100))
    save("wall/white_marble", marble(0xEDEAE4, 0x9A9AA2, 110))
    save("wall/burgundy_quilt", quilt(0x6B1626, 1))
    save("wall/emerald_quilt", quilt(0x0F5540, 2))
    save("wall/navy_quilt", quilt(0x1B2A5A, 3))
    save("wall/walnut_panel", wood(0x4E3220, 120))
    a = wood(0x17171B, 121)
    save("wall/gold_stripe", metal(0x1E1B20, 122))
    y = np.abs(((np.arange(16) + 0.5) % 8) / 8)[:, None]
    glow = np.repeat(1 - 0.62 * (1 - y) ** 0.8, 16, 1)
    save("wall/backlight", rgb(0xFFB45E)[None, None] * glow[..., None])


def dancheong():
    """단청: 청록 바탕에 붉은·푸른·노란 띠와 꽃. 32×32."""
    G, R, B, Y, W, K = 0x1F6E5A, 0xA83224, 0x2B4F8E, 0xE0A83A, 0xF2EBDC, 0x1C1A18
    n = 32

    def canvas(c):
        w = Wrap(n, tup(c))
        return w

    w = canvas(G)        # 연꽃
    for r, c in ((14, W), (13.2, R), (10.6, W), (9.8, Y)):
        for k in range(8):
            a = k * math.pi / 4
            w.dot(16 + r * 0.55 * math.cos(a), 16 + r * 0.55 * math.sin(a), r * 0.42, tup(c))
    w.dot(16, 16, 5, tup(W)); w.dot(16, 16, 4.2, tup(B)); w.dot(16, 16, 1.8, tup(Y))
    for x in (0, 32):
        for y in (0, 32):
            w.dot(x, y, 6, tup(W)); w.dot(x, y, 5.2, tup(R)); w.dot(x, y, 2.6, tup(Y))
    save("korean/dancheong_flower", w.done())
    w = canvas(G)        # 머리초: 겹겹의 띠
    a = np.zeros((32, 32, 3))
    seq = [(K, 1), (W, 1), (R, 4), (W, 1), (Y, 2), (W, 1), (B, 4), (W, 1), (G, 7), (W, 1), (R, 4), (W, 1), (K, 1), (G, 3)]
    y = 0
    for c, h in seq:
        a[y:y + h] = rgb(c)
        y += h
    for i in range(32):
        if i % 8 in (3, 4):
            a[17:21, i] = rgb(Y)
        if i % 8 in (0, 7):
            a[4:5, i] = rgb(Y)
    save("korean/dancheong_beam", a)
    w = Wrap(n, tup(B), False)        # 비늘 물결
    for row in range(6, -3, -1):
        for i in range(-1, 4):
            cx, cy = i * 16 + (8 if row % 2 else 0), row * 8
            for r, c in ((8, W), (7, G), (5, W), (4.2, R), (2, Y)):
                w.dot(cx, cy + 8, r, tup(c))
    save("korean/dancheong_wave", w.done())
    a = np.tile(rgb(R), (32, 32, 1))   # 붉은 기둥: 아래위 띠
    for y0, c in ((0, K), (1, W), (2, G), (3, G), (4, W), (27, W), (28, G), (29, G), (30, W), (31, K)):
        a[y0] = rgb(c)
    save("korean/dancheong_pillar", a * (1 + np.random.default_rng(3).uniform(-1, 1, (32, 32, 1)) * 0.03))
    # 단청 마구리 (둥근 서까래 끝)
    w = canvas(G)
    w.dot(16, 16, 14, tup(W)); w.dot(16, 16, 13, tup(R)); w.dot(16, 16, 9, tup(W)); w.dot(16, 16, 8, tup(G)); w.dot(16, 16, 4, tup(Y))
    save("korean/rafter_end", w.done())
    # 막새 기와의 무늬
    w = canvas(0x3E444E)
    w.dot(16, 16, 14, (92, 99, 110)); w.dot(16, 16, 11.5, (52, 57, 66))
    for k in range(6):
        leaf(w, 16, 16, k * math.pi / 3, 10, 3, (108, 116, 128))
    w.dot(16, 16, 2.6, (130, 138, 150))
    save("korean/tile_end", w.done())


def palette():
    a = np.zeros((128, 128, 3))
    for i, c in enumerate(PAL.colors):
        x, y = i % 32 * 4, i // 32 * 4
        a[y:y + 4, x:x + 4] = rgb(c)
    save("mat/palette", a)


# ------------------------------------------------------------------ 신문지 자리

def newspaper():
    """펼친 신문 한 장 (256×176)과 아래쪽 80줄의 빈 종이. 머리기사는 읽히고 나머지는 글줄로만."""
    from PIL import ImageFont, ImageFilter
    S, W, H, r = 4, 256, 176, np.random.default_rng(2027)
    font = lambda n, f="malgunbd.ttf": ImageFont.truetype(f, n * S)
    im = Image.new("L", (W * S, 256 * S), 205)
    d = ImageDraw.Draw(im)
    t = lambda x, y, s, n, c=38, a="lt": d.text((x * S, y * S), s, font=font(n), fill=c, anchor=a)
    box = lambda x0, y0, x1, y1, c: d.rectangle((x0 * S, y0 * S, x1 * S - 1, y1 * S - 1), fill=c)

    def column(x, y0, y1, w=26):
        y = y0
        while y < y1:
            n = int(r.integers(4, 9))
            for i in range(n):
                if y >= y1: break
                end = w if i < n - 1 else w * r.uniform(0.3, 0.8)
                q = x
                while q < x + end - 1:            # 낱말마다 끊긴 글줄
                    k = min(r.uniform(2.5, 7), x + end - q)
                    box(q, y, q + k, y + 1.25, int(r.integers(92, 122)))
                    q += k + 1.1
                y += 2.7
            y += 2
    # 왼쪽 면 (x 6~122): 제호와 머리기사
    t(6, 5, "설빛일보", 11); t(122, 9, "2027년 1월 1일", 5, 80, "rt")
    box(6, 19, 122, 20.4, 40)
    box(6, 24, 82, 82, 34)                    # 사람이 앉아도 가려지지 않게 왼쪽에 두 줄로
    t(44, 39, "전 재산", 22, 226, "mm"); t(44, 66, "탕진", 25, 226, "mm")
    t(6, 87, "“한 판만 더” 하다가…", 9.5, 48)
    column(88, 24, 82, 34)
    for x in (6, 36, 66, 96): column(x, 102, 168)
    # 오른쪽 면 (x 134~250): 사진과 작은 기사들
    box(134, 6, 250, 7.2, 60)
    x0, y0, x1, y1 = 158, 100, 250, 170                # 원본 그림처럼 사진은 오른쪽 아래
    g = np.linspace(150, 84, (y1 - y0) * S)[:, None].repeat((x1 - x0) * S, 1)
    ph = Image.fromarray(g.astype(np.uint8)); e = ImageDraw.Draw(ph)
    P = lambda pts, c: e.polygon([(a * S, b * S) for a, b in pts], fill=c)
    P([(0, 54), (92, 50), (92, 70), (0, 70)], 62)
    e.line([(a * S, b * S) for a, b in [(6, 9), (20, 15), (27, 10), (42, 29), (50, 24), (66, 45), (84, 58)]], fill=222, width=int(2.4 * S), joint="curve")   # 곤두박질치는 그래프
    P([(88, 63), (79.5, 58.5), (86, 51.5)], 222)
    P([(12, 60), (15, 42), (22, 36), (32, 37), (38, 46), (44, 60)], 30); e.ellipse([v * S for v in (24, 25, 40, 41)], fill=30)     # 고개 숙인 사람
    P([(28, 60), (39, 43), (48, 60)], 24)
    ph = ph.filter(ImageFilter.GaussianBlur(S * 0.5)); im.paste(ph, (x0 * S, y0 * S))
    column(134, 100, 168, 20)
    t(134, 12, "칩 한 개도 안 남아", 12.5)
    box(134, 29, 250, 29.8, 90)
    for x in (134, 164): column(x, 34, 94)
    box(194, 34, 250, 94, 60); box(195.2, 35.2, 248.8, 92.8, 190)
    t(222, 50, "구인", 15, 40, "mm"); t(222, 67, "설거지", 9, 60, "mm"); t(222, 80, "당일 지급", 9, 60, "mm")
    a = np.asarray(im.resize((W, 256), Image.LANCZOS), float)
    # 구김: 접힌 금마다 한쪽은 밝고 한쪽은 어둡다
    y, x = np.mgrid[0:256, 0:W].astype(float)
    k = noise(256, (64, 64), 5) * 0.05 + noise(256, (16, 32), 6) * 0.04 + r.uniform(-1, 1, (256, W)) * 0.018
    for _ in range(46):
        th, cx, cy, ln = r.uniform(0, math.pi), r.uniform(0, W), r.uniform(0, 256), r.uniform(18, 62)
        u, v = (x - cx) * math.cos(th) + (y - cy) * math.sin(th), -(x - cx) * math.sin(th) + (y - cy) * math.cos(th)
        k += np.exp(-(u / ln) ** 4) * (np.exp(-((v - 1) / 1.2) ** 2) * 0.13 - np.exp(-((v + 1.2) / 1.8) ** 2) * 0.17)
    for at, ax in ((128, x), (88, y)): k += np.where(y < H, np.exp(-((ax - at) / 1.3) ** 2) * -0.24 + np.exp(-((ax - at - 2.6) / 1.4) ** 2) * 0.09, 0)
    edge = np.minimum(np.minimum(x, W - 1 - x), np.where(y < H, np.minimum(y, H - 1 - y), 99))
    stain = np.clip(noise(256, (64, 64), 9) * 1.6 - 0.35, 0, 1)[..., None]
    ring = np.exp(-((np.hypot(x - 96, y - 128) - 17) / 1.5) ** 2)[..., None] * 0.34          # 컵 자국
    c = a[..., None] / 205 * np.array([208, 198, 186.0]) * (1 + k[..., None]) * (1 - 0.16 * np.exp(-edge / 5))[..., None]
    c = c * (1 - stain * np.array([0.10, 0.15, 0.26])) * (1 - ring * np.array([0.45, 0.65, 0.95]))
    save("mat/newspaper", c)


# ------------------------------------------------------------------ 아이템 그림

def icon(name, draw):
    """32×32 아이템 그림. draw(d) 는 128 좌표에 그린다."""
    made = Path(__file__).parent / "icons" / f"{name}.png"   # 사람이 그린 그림이 있으면 그대로 쓴다
    if made.exists():
        shutil.copyfile(made, ITEM / f"{name}.png")
        return
    im = Image.new("RGBA", (128, 128), (0, 0, 0, 0))
    draw(ImageDraw.Draw(im))
    save(name, im.resize((32, 32), Image.LANCZOS), ITEM)


def icons():
    gold, dark = (217, 174, 78, 255), (27, 27, 32, 255)

    def sign(d, box, rim=gold, fill=dark):
        d.rounded_rectangle(box, 8, fill=fill, outline=rim, width=6)

    def poly(d, pts, c, w=7):
        d.line(pts, fill=c, width=w, joint="curve")

    def neon(d):
        sign(d, (4, 28, 124, 100))
        poly(d, [(24, 50), (44, 50), (30, 82)], (255, 80, 70, 255), 8)
        poly(d, [(54, 50), (74, 50), (60, 82)], (255, 80, 70, 255), 8)
        poly(d, [(84, 50), (104, 50), (90, 82)], (255, 80, 70, 255), 8)
        d.rounded_rectangle((13, 37, 115, 91), 6, outline=(255, 201, 60, 255), width=4)

    def countdown(d):
        sign(d, (4, 24, 124, 104))
        for i, x in enumerate((16, 42, 74, 100)):
            d.rectangle((x, 44, x + 14, 84), outline=(255, 120, 60, 255), width=5)
        d.rectangle((62, 54, 67, 59), fill=(255, 120, 60, 255))
        d.rectangle((62, 70, 67, 75), fill=(255, 120, 60, 255))

    def jackpot(d):
        sign(d, (4, 18, 124, 110))
        for i in range(9):
            for y in (24, 100):
                d.ellipse((12 + i * 12, y - 1, 19 + i * 12, y + 6), fill=(255, 226, 150, 255))
        for x in (26, 54, 82):
            poly(d, [(x, 44), (x + 20, 44), (x + 6, 84)], (255, 70, 60, 255), 9)

    def chandelier(d):
        d.line((64, 4, 64, 40), fill=gold, width=5)
        d.rectangle((44, 2, 84, 10), fill=gold)
        poly(d, [(64, 72), (30, 78), (14, 56)], gold, 6)
        poly(d, [(64, 72), (98, 78), (114, 56)], gold, 6)
        poly(d, [(64, 40), (64, 92)], gold, 10)
        poly(d, [(64, 66), (46, 74), (40, 54)], gold, 5)
        poly(d, [(64, 66), (82, 74), (88, 54)], gold, 5)
        for x, y in ((14, 44), (40, 42), (88, 42), (114, 44)):
            d.ellipse((x - 7, y - 10, x + 7, y + 10), fill=(255, 238, 190, 255))
        for x, y in ((22, 84), (40, 92), (64, 104), (88, 92), (106, 84), (52, 96), (76, 96)):
            d.polygon([(x, y - 8), (x + 5, y), (x, y + 13), (x - 5, y)], fill=(214, 236, 250, 255))

    def plaque(d):
        d.rectangle((6, 34, 122, 94), fill=(156, 42, 30, 255))
        d.rectangle((14, 42, 114, 86), fill=(31, 122, 92, 255))
        d.rectangle((20, 48, 108, 80), fill=(23, 19, 15, 255))
        for x in (30, 58, 86):
            d.line((x, 56, x + 14, 56), fill=gold, width=5)
            d.line((x + 7, 52, x + 7, 76), fill=gold, width=5)

    def aframe(d):
        d.polygon([(30, 8), (98, 8), (116, 120), (12, 120)], fill=(90, 58, 36, 255))
        d.polygon([(38, 18), (90, 18), (102, 104), (26, 104)], fill=(35, 40, 42, 255))
        for i, y in enumerate((36, 54, 72, 88)):
            d.line((42 - i * 2, y, 86 + i * 2, y), fill=(236, 230, 214, 255), width=5)

    def signpost(d):
        d.rectangle((58, 6, 70, 124), fill=(58, 36, 23, 255))
        for y, s in ((16, 1), (44, -1), (72, 1)):
            p = [(24, y), (100, y), (118, y + 11), (100, y + 22), (24, y + 22)]
            d.polygon([(x if s > 0 else 128 - x, yy) for x, yy in p], fill=(122, 82, 50, 255))
            d.line((38, y + 11, 90, y + 11), fill=(240, 232, 212, 255), width=5)

    def lights(d):
        pts = [(4 + i * 6, 20 + 46 * math.sin(i / 20 * math.pi)) for i in range(21)]
        poly(d, pts, (30, 30, 34, 255), 4)
        for i, c in zip((2, 6, 10, 14, 18), ((255, 80, 66), (255, 202, 80), (88, 226, 124), (86, 174, 255), (255, 120, 196))):
            x, y = pts[i]
            d.rectangle((x - 4, y, x + 4, y + 9), fill=(30, 30, 34, 255))
            d.ellipse((x - 10, y + 8, x + 10, y + 32), fill=c + (255,))
            d.ellipse((x - 5, y + 12, x + 1, y + 20), fill=(255, 255, 255, 220))

    def garland(d):
        rng = np.random.default_rng(1)
        for i in range(21):
            x, y = 4 + i * 6, 22 + 50 * math.sin(i / 20 * math.pi)
            for _ in range(9):
                a = rng.uniform(0, 2 * math.pi)
                d.line((x, y, x + 19 * math.cos(a), y + 19 * math.sin(a)), fill=[(28, 74, 42, 255), (42, 100, 54, 255), (58, 122, 70, 255)][rng.integers(3)], width=4)
        for i in (3, 9, 15, 19):
            x, y = 4 + i * 6, 22 + 50 * math.sin(i / 20 * math.pi)
            d.ellipse((x - 6, y - 2, x + 6, y + 10), fill=(206, 44, 44, 255))

    def rope(d):
        for x in (14, 114):
            d.rectangle((x - 5, 20, x + 5, 116), fill=gold)
            d.ellipse((x - 10, 8, x + 10, 28), fill=gold)
            d.rectangle((x - 14, 114, x + 14, 124), fill=gold)
        poly(d, [(14 + i * 5, 34 + 34 * math.sin(i / 20 * math.pi)) for i in range(21)], (150, 24, 40, 255), 13)

    def tool(d):
        d.line((24, 104, 78, 50), fill=(90, 58, 36, 255), width=16)
        d.line((66, 62, 82, 46), fill=gold, width=20)
        d.polygon([(74, 34), (94, 14), (114, 34), (94, 54)], fill=(230, 80, 90, 255))
        d.polygon([(94, 14), (114, 34), (104, 44), (84, 24)], fill=(255, 201, 60, 255))
        for x, y in ((40, 24), (106, 84), (60, 12)):
            d.line((x - 8, y, x + 8, y), fill=(255, 244, 200, 255), width=4)
            d.line((x, y - 8, x, y + 8), fill=(255, 244, 200, 255), width=4)

    for n, f in dict(neon_sign=neon, countdown_board=countdown, jackpot_board=jackpot, chandelier=chandelier, hanok_plaque=plaque, aframe_sign=aframe,
                     signpost=signpost, string_lights=lights, pine_garland_line=garland, velvet_rope=rope, decor_tool=tool).items():
        icon(n, f)


def all():
    import textures_arch
    materials()
    textures_arch.arch()
    bulbs()
    carpets()
    walls()
    newspaper()
    icons()


if __name__ == "__main__":
    all()
