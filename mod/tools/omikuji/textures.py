"""오미쿠지 그림: 운세 종이 앞면·뒷면(물결 테두리), 접힌 종이 여러 장, 종이가 담긴 나무 상자, 앞뒤로 뒤집는 단추의 아이콘, PDF 의 로고.

    python tools/omikuji/textures.py

GUI 1 단위 = 2 픽셀. 자리(칸·줄·테두리)는 client/OmikujiPaper.java 의 상수와 같은 값이다.
글자는 게임이 그린다 (내용은 assets/newyearcountdown/omikuji/papers.json).
"""
import math
import os

import numpy as np
from PIL import Image, ImageDraw, ImageFilter

K = 2          # 단위당 픽셀
SS = 4         # 선을 매끈하게 그리려고 크게 그렸다 줄인다
W, H = 200, 490
OUT = os.path.join(os.path.dirname(__file__), "../../src/main/resources/assets/newyearcountdown/textures/gui/omikuji")
INK = (44, 40, 42)


def noise(rng, w, h, cell):
    small = rng.random((h // cell + 2, w // cell + 2)).astype(np.float32)
    im = Image.fromarray((small * 255).astype(np.uint8)).resize((w + cell, h + cell), Image.BICUBIC)
    return np.asarray(im, np.float32)[:h, :w] / 255 - 0.5


def paper(seed):
    """얇은 종이: 옅은 얼룩과 섬유결, 접었다 편 자국(가로 주름마다 밝기가 바뀐다)."""
    rng = np.random.default_rng(seed)
    w, h = W * K, H * K
    v = np.full((h, w), 0.955, np.float32)
    v += noise(rng, w, h, 60) * 0.02 + noise(rng, w, h, 5) * 0.012 + (rng.random((h, w)) - 0.5) * 0.012
    folds = [int(h * i / 8) for i in range(1, 8)]
    yy = np.arange(h, dtype=np.float32)
    for i, f in enumerate(folds):
        d = yy - f
        s = 1 if i % 2 == 0 else -1
        v += (s * 0.022 * np.exp(-np.abs(d) / 26) * np.sign(d))[:, None]
        v[f - 1:f + 1] -= 0.035
    rgb = np.stack([v * 1.0, v * 0.992, v * 0.965], -1)
    im = Image.fromarray((np.clip(rgb, 0, 1) * 255).astype(np.uint8)).convert("RGBA")
    d = ImageDraw.Draw(im)
    for _ in range(260):       # 섬유
        x, y, a, n = rng.integers(0, w), rng.integers(0, h), rng.random() * math.pi, rng.integers(4, 14)
        c = int(rng.integers(214, 232))
        d.line([x, y, x + math.cos(a) * n, y + math.sin(a) * n], fill=(c, c - 3, c - 10, 255))
    d.rectangle([0, 0, w - 1, h - 1], outline=(205, 198, 184, 255))
    return im


class Lines:
    """단위 좌표로 물결·직선을 그리는 판."""

    def __init__(self):
        self.im = Image.new("L", (W * K * SS // 2, H * K * SS // 2), 0)
        self.d = ImageDraw.Draw(self.im)
        self.s = K * SS / 2

    def line(self, x0, y0, x1, y1, t=0.6):
        s = self.s
        self.d.line([x0 * s, y0 * s, x1 * s, y1 * s], fill=255, width=max(1, round(t * s)))

    def wave(self, x0, y0, x1, y1, amp=1.3, period=5.0, t=0.95):
        s, n = self.s, math.hypot(x1 - x0, y1 - y0)
        ux, uy = (x1 - x0) / n, (y1 - y0) / n
        period = n / round(n / period)     # 귀퉁이에서 물결이 딱 맞게
        pts = []
        for i in range(int(n * 6) + 1):
            q = min(n, i / 6)
            a = amp * math.sin(2 * math.pi * q / period)
            pts.append(((x0 + ux * q - uy * a) * s, (y0 + uy * q + ux * a) * s))
        self.d.line(pts, fill=255, width=max(1, round(t * s)), joint="curve")

    def frame(self, x0, y0, x1, y1):
        for a in ((x0, y0, x1, y0), (x1, y0, x1, y1), (x1, y1, x0, y1), (x0, y1, x0, y0)):
            self.wave(*a)

    def onto(self, im):
        mask = self.im.resize((W * K, H * K), Image.LANCZOS)
        im.paste(Image.new("RGBA", im.size, INK + (255,)), (0, 0), mask)
        return im


def front():
    p = Lines()
    p.frame(10, 34, 190, 475)
    p.line(16, 122, 184, 122)          # 시 | 총운
    p.line(13, 232, 187, 232)          # 총운 | 운세
    p.line(13, 256, 187, 256)          # 운세 | 풀이
    p.line(100, 232, 100, 256)
    p.wave(14, 366, 186, 366)          # 풀이 위 | 아래
    return p.onto(paper(7))


def back():
    p = Lines()
    p.frame(14, 34, 186, 462)
    p.wave(20, 72, 180, 72)
    return p.onto(paper(11).transpose(Image.FLIP_LEFT_RIGHT))


SLIP_W, SLIP_H, SLIPS = 44, 18, 8      # 종이 40x14 + 그림자 여백 2


def slips():
    """길게 접힌 종이 여덟 가지: 접은 줄, 비치는 글씨, 살짝 다른 종이색."""
    sheet = Image.new("RGBA", (SLIP_W * K, SLIP_H * K * SLIPS))
    for i in range(SLIPS):
        rng = np.random.default_rng(100 + i)
        im = Image.new("RGBA", (SLIP_W * K, SLIP_H * K))
        sh = Image.new("L", im.size, 0)
        ImageDraw.Draw(sh).rectangle([4, 5, 85, 33], fill=130)
        im.putalpha(sh.filter(ImageFilter.GaussianBlur(1.4)))
        d = ImageDraw.Draw(im)
        base = 238 + int(rng.integers(0, 12))
        warm = int(rng.integers(6, 20))
        col = lambda v: (max(0, min(255, v)), max(0, min(255, v - warm // 3)), max(0, min(255, v - warm)), 255)
        x0, y0, x1, y1 = 4, 4, 83, 31
        d.rectangle([x0, y0, x1, y1], fill=col(base))
        # 세 겹으로 접힌 띠: 가운데 겹이 위로 올라온다
        a, b = y0 + 8 + int(rng.integers(0, 3)), y1 - 8 - int(rng.integers(0, 3))
        d.rectangle([x0, y0, x1, a - 1], fill=col(base - 12))
        d.rectangle([x0, b + 1, x1, y1], fill=col(base - 20))
        d.line([x0, a, x1, a], fill=col(base + 8))
        d.line([x0, b + 1, x1, b + 1], fill=col(base - 46))
        for _ in range(int(rng.integers(9, 16))):     # 뒤에서 비치는 글씨
            x, y = int(rng.integers(x0 + 6, x1 - 8)), int(rng.integers(a + 2, b - 2))
            d.line([x, y, x + int(rng.integers(1, 4)), y], fill=col(base - 26))
        if i % 2 == 0:                                  # 끝을 붙인 붉은 띠
            x = x0 + 9 if i % 4 == 0 else x1 - 13
            d.rectangle([x, y0, x + 4, y1], fill=(188, 62, 52, 255))
            d.line([x + 4, y0, x + 4, y1], fill=(150, 44, 38, 255))
        if i % 3 == 1:                                  # 접힌 귀퉁이
            d.polygon([(x1 - 9, y0), (x1, y0), (x1, y0 + 9)], fill=(0, 0, 0, 0))
            d.polygon([(x1 - 9, y0), (x1 - 9, y0 + 9), (x1, y0 + 9)], fill=col(base - 34))
        d.line([x0, y1, x1, y1], fill=col(base - 62))
        d.line([x0, y0, x0, y1], fill=col(base - 24))
        px = np.asarray(im).astype(np.int16).copy()
        solid = px[..., 3] == 255
        px[..., :3][solid] += rng.integers(-3, 4, (int(solid.sum()), 1), dtype=np.int16)
        im = Image.fromarray(np.clip(px, 0, 255).astype(np.uint8), "RGBA")
        sheet.paste(im, (0, i * SLIP_H * K))
    return sheet


TRAY_W, TRAY_H, RIM = 320, 184, 12


def wood(rng, w, h, base, along_x=True):
    a, b = (h, w) if along_x else (w, h)
    rows = np.repeat(rng.random((a // 3 + 1, 1)), 3, 0)[:a].astype(np.float32) - 0.5
    grain = rows * 0.10 + noise(rng, b, a, 48) * 0.10 + (rng.random((a, b)).astype(np.float32) - 0.5) * 0.035
    if not along_x:
        grain = grain.T
    c = np.asarray(base, np.float32)[None, None] * (1 + grain[..., None])
    return np.clip(c, 0, 255)


def tray():
    """(바닥, 테두리): 종이 위에 테두리를 덮어 그려 상자 안에 담긴 것처럼 보이게 한다."""
    rng = np.random.default_rng(5)
    w, h, r = TRAY_W * K, TRAY_H * K, RIM * K
    floor = wood(rng, w, h, (92, 38, 32))
    yy, xx = np.mgrid[0:h, 0:w].astype(np.float32)
    edge = np.minimum(np.minimum(xx - r, w - 1 - r - xx), np.minimum((yy - r) * 0.75, h - 1 - r - yy))
    floor *= (0.42 + 0.58 * np.clip(edge / 46, 0, 1))[..., None]
    floor_im = Image.fromarray(np.dstack([floor, np.full((h, w), 255)]).astype(np.uint8), "RGBA")

    top, side = wood(rng, w, h, (164, 52, 42)), wood(rng, w, h, (156, 48, 40), False)
    vertical = np.minimum(xx, w - 1 - xx) < np.minimum(yy, h - 1 - yy)
    rim = np.where(vertical[..., None], side, top)
    d = np.minimum(np.minimum(xx, w - 1 - xx), np.minimum(yy, h - 1 - yy))
    rim *= np.where(d < 2, 0.6, np.where(d < 4, 1.22, np.where(d > r - 3, 0.62, 1.0)))[..., None]
    gold = (d >= r - 9) & (d < r - 5)
    rim[gold] = np.array([214, 168, 84]) * (0.92 + 0.16 * rng.random((int(gold.sum()), 1)))
    alpha = np.where(d < r, 255, 0)
    inner = (d >= r) & (d < r + 12)                    # 테두리가 종이 위에 드리운 그늘
    alpha = np.where(inner, 120 * (1 - (d - r) / 12), alpha)
    rim[inner] = 0
    rim_im = Image.fromarray(np.dstack([np.clip(rim, 0, 255), alpha]).astype(np.uint8), "RGBA")
    dr = ImageDraw.Draw(rim_im)
    for cx in (r / 2, w - r / 2):                      # 귀퉁이 금장식
        for cy in (r / 2, h - r / 2):
            dr.ellipse([cx - 6, cy - 6, cx + 6, cy + 6], fill=(232, 192, 104, 255), outline=(120, 80, 30, 255))
    return floor_im, rim_im


# 뒤집는 단추의 아이콘 (font/icons.json 의 글자 둘): 누르면 보일 면과 뒤집는 화살표
FLIP = {"front": """
oooooooooo.....
orrppppppo.....
orrpppkppo.....
oppppppppoww...
oppkpkpkpo..w..
oppkpkpkpo...w.
oppppkpkpo...w.
oppkpppkpo...w.
oppkpkpppo.w.w.
oppkpkpkpowww..
opppppkppo.w...
oppkkkkkpo.....
oppppppppo.....
oooooooooo.....""", "back": """
oooooooooo.....
obbbbbbbbo.....
obggggggbo.w...
obgbbbbgbowww..
obgbbbbgbo.w.w.
obgbbbbgbo...w.
obgbbbbgbo...w.
obgbbbbgbo...w.
obgbbbooooo.w..
obgbbbopppoww..
obggggoppo.....
obbbbbopo......
obbbbboo.......
ooooooo........"""}


def flip():
    sheet = Image.new("RGBA", (30, 14))
    colors = {"o": (92, 70, 52), "p": (250, 243, 226), "b": (226, 211, 178), "g": (184, 150, 98), "k": (70, 60, 60), "r": (190, 48, 48), "w": (255, 215, 94)}
    for i, art in enumerate((FLIP["front"], FLIP["back"])):
        for y, row in enumerate(art.split()):
            for x, c in enumerate(row):
                if c != ".":
                    sheet.putpixel((i * 15 + x, y), colors[c] + (255,))
    return sheet


# ---- PDF 의 로고 (자리는 client/OmikujiPdfJob.java 의 상수와 같다. 쪽 배경은 client/OmikujiNight.java 가 그린다)
YEAR_X = 45                               # 로고에서 2027 이 시작하는 자리 (pt)


def logo():
    """런처의 로고: 크리스마스트리와 큰 도트 2027 (launcher/tools/create_scene.py 의 숫자와 같은 모양). 3픽셀 = 1pt."""
    tree = Image.open(os.path.join(os.path.dirname(__file__), "../../../launcher/tools/christmas_logo.png")).convert("RGBA")
    tree = tree.crop(tree.getchannel("A").point(lambda v: 255 if v > 24 else 0).getbbox())
    tree = tree.resize((round(tree.width * 198 / tree.height), 198), Image.LANCZOS)
    digits = {"2": "11111 00001 00001 11111 10000 10000 11111", "0": "11111 10001 10001 10001 10001 10001 11111",
              "7": "11111 00001 00010 00100 00100 01000 01000"}
    year = Image.new("RGBA", (114, 37))
    d = ImageDraw.Draw(year)
    for off, color in ((2, (35, 59, 48)), (1, (174, 190, 176)), (0, (233, 240, 221))):
        for j, c in enumerate("2027"):
            for y, row in enumerate(digits[c].split()):
                for x, b in enumerate(row):
                    if b == "1":
                        d.rectangle([j * 29 + x * 5 + off, y * 5 + off, j * 29 + x * 5 + off + 4, y * 5 + off + 4], fill=color)
    out = Image.new("RGBA", (YEAR_X * 3 + 342, 198))
    out.paste(tree, (0, 0))
    out.paste(year.resize((342, 111), Image.NEAREST), (YEAR_X * 3, 24))
    return out


if __name__ == "__main__":
    os.makedirs(OUT, exist_ok=True)
    floor_im, rim_im = tray()
    for name, im in {"front": front(), "back": back(), "slips": slips(), "tray": floor_im, "tray_rim": rim_im,
                     "flip": flip(), "pdf_logo": logo()}.items():
        im.save(os.path.join(OUT, name + ".png"), optimize=True)
        print(name, im.size)
