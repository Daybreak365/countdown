"""포켓볼 공과 다트판 그림 (PIL).

    python tools/casino/pool_darts.py
    textures/entity/casino/pool_balls.png   공 열여섯: 4x4 칸, 한 칸(64x32)이 공 하나를 감는 그림 (가운데가 앞, 번호는 앞뒤 둘)
    textures/entity/casino/dart_board.png   다트판 (512x512, 숫자까지). 반지름 FACE 가 그림의 끝
"""
import math
import os
from PIL import Image, ImageDraw, ImageFont

ROOT = os.path.join(os.path.dirname(__file__), '..', '..', 'src', 'main', 'resources', 'assets', 'newyearcountdown', 'textures')
OUT = os.path.join(ROOT, 'entity', 'casino')
COLORS = [(244, 241, 232), (242, 184, 32), (30, 84, 178), (210, 38, 46), (98, 48, 140), (238, 118, 30), (22, 122, 72), (134, 28, 40), (22, 23, 28)]
IVORY = (244, 241, 232)


def font(size):
    for f in ('arialbd.ttf', 'DejaVuSans-Bold.ttf'):
        try:
            return ImageFont.truetype(f, size)
        except OSError:
            pass
    return ImageFont.load_default()


def ball(n):
    """equirect 한 칸을 4배로 그려 줄인다."""
    s = 8
    w, h = 64 * s, 32 * s
    stripe = n > 8
    c = COLORS[n - 8 if stripe else n]
    img = Image.new('RGB', (w, h), IVORY if stripe else c)
    d = ImageDraw.Draw(img)
    if stripe:
        d.rectangle([0, int(h * 0.27), w, int(h * 0.73)], fill=c)
    if n == 0:   # 큐볼: 구르는 것이 보이게 붉은 점 여섯
        for u in (0.0, 0.25, 0.5, 0.75, 1.0):
            d.ellipse([u * w - 2.2 * s, h / 2 - 2.2 * s, u * w + 2.2 * s, h / 2 + 2.2 * s], fill=(200, 40, 48))
        d.rectangle([0, 0, w, 1.6 * s], fill=(200, 40, 48))
        d.rectangle([0, h - 1.6 * s, w, h], fill=(200, 40, 48))
    else:
        f = font(int(8.6 * s) if n < 10 else int(7.2 * s))
        for u in (0.0, 0.5, 1.0):
            x, y, r = u * w, h / 2, 6.2 * s
            d.ellipse([x - r, y - r, x + r, y + r], fill=IVORY)
            d.text((x, y), str(n), font=f, fill=(20, 20, 24), anchor='mm')
    return img.resize((64, 32), Image.LANCZOS)


def balls():
    img = Image.new('RGB', (256, 128))
    for n in range(16):
        img.paste(ball(n), (n % 4 * 64, n // 4 * 32))
    img.convert('RGBA').save(os.path.join(OUT, 'pool_balls.png'))


ORDER = [20, 1, 18, 4, 13, 6, 10, 15, 2, 17, 3, 19, 7, 16, 8, 11, 14, 9, 12, 5]
FACE, OUTER, DOUBLE_IN, TRIPLE_IN, TRIPLE_OUT, BULL, BULLSEYE = 0.465, 0.400, 0.370, 0.226, 0.258, 0.046, 0.021


def board():
    size, s = 512, 3
    n = size * s
    img = Image.new('RGBA', (n, n), (0, 0, 0, 0))
    d = ImageDraw.Draw(img)
    c = n / 2
    k = c / FACE

    def ring(r, fill):
        d.ellipse([c - r * k, c - r * k, c + r * k, c + r * k], fill=fill)

    def wedges(r, a, b):
        for i in range(20):
            m = i * 18 - 90
            d.pieslice([c - r * k, c - r * k, c + r * k, c + r * k], m - 9, m + 9, fill=a if i % 2 == 0 else b)

    ring(FACE, (18, 20, 28, 255))
    dark, light, red, blue = (26, 28, 36, 255), (238, 230, 210, 255), (206, 42, 50, 255), (32, 112, 168, 255)
    wedges(OUTER, red, blue)
    wedges(DOUBLE_IN, dark, light)
    wedges(TRIPLE_OUT, red, blue)
    wedges(TRIPLE_IN, dark, light)
    ring(BULL, blue)
    ring(BULLSEYE, red)
    wire = (196, 204, 212, 255)
    for i in range(20):
        a = math.radians(i * 18 + 9)
        d.line([c + math.sin(a) * BULL * k, c - math.cos(a) * BULL * k, c + math.sin(a) * OUTER * k, c - math.cos(a) * OUTER * k], fill=wire, width=s)
    for r in (OUTER, DOUBLE_IN, TRIPLE_OUT, TRIPLE_IN, BULL, BULLSEYE):
        d.ellipse([c - r * k, c - r * k, c + r * k, c + r * k], outline=wire, width=s)
    f = font(int(0.052 * k))
    for i, num in enumerate(ORDER):
        a = math.radians(i * 18)
        d.text((c + math.sin(a) * 0.4325 * k, c - math.cos(a) * 0.4325 * k), str(num), font=f, fill=(244, 238, 224, 255), anchor='mm')
    img.resize((size, size), Image.LANCZOS).save(os.path.join(OUT, 'dart_board.png'))


if __name__ == '__main__':
    balls()
    board()
