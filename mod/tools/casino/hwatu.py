"""화투 그림: 1월 ~ 10월 두 장씩 스무 장과 뒷면 (섯다 테이블).

카드 번호 = (월 - 1) * 2 + (0 광·열끗, 1 띠; 8월은 0 광, 1 열끗). 한 장 48x72, 가로 7장 x 세로 3줄, 스물한 번째가 뒷면.
여덟 배로 크게 그린 뒤 줄인다. 왼쪽 위에 월, 광에는 붉은 동그라미.

    python tools/casino/hwatu.py    # textures/entity/casino/hwatu.png, textures/item/seotda_table_cards.png
"""
import math
import os
import random
from PIL import Image, ImageDraw, ImageFont

HERE = os.path.dirname(os.path.abspath(__file__))
TEX = os.path.join(HERE, "..", "..", "src", "main", "resources", "assets", "newyearcountdown", "textures")
W, H, S, COLS = 48, 72, 8, 7
PAPER, INK, RED, DARK = (247, 240, 222), (24, 22, 26), (206, 38, 44), (34, 32, 40)
GREEN, LEAF, BLUE, YEL, PINK, WHITE = (38, 104, 62), (74, 140, 70), (44, 66, 150), (240, 188, 50), (238, 130, 150), (255, 255, 252)

DIGIT = {"0": "111101101101111", "1": "010110010010111", "2": "111001111100111", "3": "111001111001111", "4": "101101111001001",
         "5": "111100111001111", "6": "111100111101111", "7": "111001010010010", "8": "111101111101111", "9": "111101111001111"}


class Card:
    """좌표는 카드의 픽셀 (0..48, 0..72), 소수 가능."""

    def __init__(self, bg=PAPER):
        self.im = Image.new("RGBA", (W * S, H * S), bg + (255,))
        self.d = ImageDraw.Draw(self.im)

    def e(self, x, y, rx, ry=None, c=INK):
        ry = rx if ry is None else ry
        self.d.ellipse([(x - rx) * S, (y - ry) * S, (x + rx) * S, (y + ry) * S], fill=c)

    def p(self, pts, c):
        self.d.polygon([(x * S, y * S) for x, y in pts], fill=c)

    def l(self, pts, w, c):
        self.d.line([(x * S, y * S) for x, y in pts], fill=c, width=max(1, int(w * S)), joint="curve")
        for x, y in pts:
            self.e(x, y, w / 2, c=c)

    def r(self, x0, y0, x1, y1, c):
        self.d.rectangle([x0 * S, y0 * S, x1 * S, y1 * S], fill=c)

    def flower(self, x, y, r, c, eye=YEL, n=5, turn=0.0):
        for i in range(n):
            a = turn + i * math.tau / n - math.pi / 2
            self.e(x + math.cos(a) * r * 0.62, y + math.sin(a) * r * 0.62, r * 0.52, c=c)
        self.e(x, y, r * 0.30, c=eye)

    def leaf(self, x, y, a, n, w, c):
        """(x, y) 에서 각 a 로 뻗은 길이 n 의 잎."""
        dx, dy = math.cos(a), math.sin(a)
        self.p([(x, y), (x + dx * n * 0.45 - dy * w, y + dy * n * 0.45 + dx * w), (x + dx * n, y + dy * n), (x + dx * n * 0.45 + dy * w, y + dy * n * 0.45 - dx * w)], c)

    def ribbon(self, c, x=24, text=False):
        """비스듬히 매단 띠."""
        a = [(x - 6, 17), (x + 5, 15), (x + 8, 56), (x - 3, 58)]
        self.p([(q[0] + 1.2, q[1] + 1.2) for q in a], DARK)
        self.p(a, c)
        if text:
            for k in range(3):
                # 흘려 쓴 글씨처럼 꺾인 획
                y, q = 21 + k * 11, x + k * 0.9
                self.l([(q - 2, y), (q + 3, y - 0.6), (q - 1.4, y + 3.4), (q + 3.4, y + 3.0), (q + 0.6, y + 7)], 1.0, INK)

    def bird(self, x, y, k, body, wing, flip=1):
        self.e(x, y, 6 * k, 3.6 * k, body)
        self.e(x + 6 * k * flip, y - 2.6 * k, 2.7 * k, c=body)
        self.p([(x + 8.4 * k * flip, y - 3.4 * k), (x + 11.5 * k * flip, y - 2.2 * k), (x + 8.4 * k * flip, y - 1.4 * k)], YEL)
        self.p([(x - 4 * k * flip, y), (x - 12 * k * flip, y + 3 * k), (x - 5 * k * flip, y + 3 * k)], wing)
        self.p([(x - 3 * k * flip, y - 1 * k), (x + 3 * k * flip, y - 1 * k), (x - 5 * k * flip, y - 9 * k)], wing)
        self.e(x + 6.8 * k * flip, y - 3.2 * k, 0.6 * k, c=INK)


def month(n, main):
    rng = random.Random(n * 10 + main)
    c = Card()
    if n == 1:      # 솔: 학과 해 / 홍단
        if main:
            c.e(33, 20, 10, c=RED)
        for x, y, r in ((9, 60, 11), (26, 64, 12), (41, 57, 11), (14, 44, 9) if not main else (43, 42, 8)):
            c.e(x, y, r, r * 0.72, GREEN)
            for i in range(9):
                a = math.pi + i * math.pi / 8
                c.l([(x, y + r * 0.3), (x + math.cos(a) * r * 0.92, y + r * 0.1 + math.sin(a) * r * 0.68)], 0.7, LEAF)
        if main:
            c.e(19, 42, 9.5, 5.6, WHITE)
            c.p([(11, 40), (3, 47), (13, 46)], DARK)
            c.p([(13, 38), (24, 38), (10, 27)], WHITE)
            c.p([(10, 27), (13.5, 31), (8, 33)], DARK)
            c.l([(26, 39), (30, 32), (29, 25)], 2.6, WHITE)
            c.e(29.4, 24, 2.7, c=WHITE)
            c.e(29.2, 22.2, 1.7, 1.1, RED)
            c.p([(31.5, 23.2), (37.5, 24.6), (31.5, 25.6)], INK)
            c.l([(17, 47), (16, 58)], 0.9, INK)
            c.l([(21, 47), (22, 58)], 0.9, INK)
        else:
            c.ribbon(RED, 26, True)
    elif n == 2:    # 매화: 꾀꼬리 / 홍단
        c.l([(4, 68), (14, 52), (12, 38), (24, 26), (22, 12)], 3.0, (92, 58, 40))
        c.l([(14, 52), (30, 48), (42, 54)], 2.2, (92, 58, 40))
        c.l([(24, 26), (38, 18)], 1.8, (92, 58, 40))
        for x, y in ((12, 40), (24, 24), (38, 18), (31, 48), (43, 55), (7, 62), (20, 57), (22, 12), (36, 62)):
            c.flower(x, y, 5.4, RED if (x + y) % 3 else PINK)
        if main:
            c.bird(28, 36, 1.0, (150, 160, 48), (92, 110, 40))
        else:
            c.ribbon(RED, 28, True)
    elif n == 3:    # 벚꽃: 장막 / 홍단
        for i in range(17 if main else 24):
            x, y = 4 + i % 5 * 10 + rng.uniform(-2, 2), 14 + i // 5 * (9 if main else 12) + rng.uniform(-2, 2)
            c.flower(x, y, 5.6, PINK if i % 3 else (250, 178, 190), turn=rng.random())
        if main:
            c.p([(0, 45), (12, 49), (24, 45), (36, 49), (48, 45), (48, 72), (0, 72)], RED)
            for x in (3, 15, 27, 39):
                c.p([(x, 47.5), (x + 6, 47.5), (x + 6, 72), (x, 72)], WHITE)
            c.l([(0, 45), (12, 49), (24, 45), (36, 49), (48, 45)], 2.0, YEL)
            for x in (12, 36):
                c.e(x, 58, 4, c=BLUE)
                c.e(x, 58, 1.8, c=WHITE)
        else:
            c.ribbon(RED, 24, True)
    elif n == 4:    # 흑싸리: 두견새 / 초단
        if main:
            c.e(34, 17, 8, c=RED)
        for x0 in (8, 20, 32, 42):
            top, n2 = rng.uniform(6, 12) + (18 if main and x0 > 24 else 0), 9
            c.l([(x0, top - 3), (x0 + 1, 68)], 0.8, INK)
            for k in range(n2):
                y = top + k * (66 - top) / n2
                w = 5.2 * (1 - 0.06 * k)
                c.leaf(x0, y, math.radians(35), w, 1.8, DARK)
                c.leaf(x0, y, math.radians(145), w, 1.8, DARK if k % 3 else GREEN)
        if main:
            c.bird(22, 34, 1.0, (214, 150, 60), (150, 70, 40), 1)
        else:
            c.ribbon(RED, 25)
    elif n == 5:    # 난초: 다리 / 초단
        for x, a, m in ((6, -80, 46), (12, -70, 40), (18, -98, 48), (26, -84, 44), (33, -102, 46), (40, -78, 44), (44, -96, 36)):
            c.leaf(x, 70, math.radians(a), m, 2.0, GREEN if x % 4 else LEAF)
        for x, y in ((14, 26), (32, 20), (24, 40)):
            for a in (-150, -90, -30, 30, 150):
                c.leaf(x, y, math.radians(a), 8.5, 2.6, (96, 60, 160) if a != -90 else (140, 104, 200))
            c.e(x, y, 1.8, c=YEL)
        if main:
            for k in range(3):
                x, y = 2 + k * 15, 62 - (k % 2) * 7
                c.p([(x, y), (x + 17, y - 4), (x + 17, y + 1), (x, y + 5)], (168, 112, 60))
                c.l([(x + 5, y - 1), (x + 5, y + 4)], 0.7, INK)
                c.l([(x + 11, y - 2.4), (x + 11, y + 2.6)], 0.7, INK)
        else:
            c.ribbon(RED, 25)
    elif n == 6:    # 모란: 나비 / 청단
        for a in range(0, 360, 40):
            c.leaf(24, 48, math.radians(a), 22, 4.2, GREEN if a % 80 else LEAF)
        for x, y, r in ((14, 56, 11), (34, 52, 12)) + (() if main else ((38, 26, 8),)):
            c.flower(x, y, r, RED, n=7)
            c.flower(x, y, r * 0.62, (236, 84, 92), n=6, turn=0.4)
        if main:
            for x, y, k, col in ((30, 22, 1.0, YEL), (14, 32, 0.75, (240, 150, 60))):
                for f in (-1, 1):
                    c.e(x + f * 5 * k, y - 3 * k, 4.6 * k, 4.2 * k, col)
                    c.e(x + f * 4 * k, y + 3 * k, 3.2 * k, 3.2 * k, RED)
                    c.e(x + f * 5 * k, y - 3 * k, 1.6 * k, c=BLUE)
                c.l([(x, y - 5 * k), (x, y + 5 * k)], 1.5 * k, INK)
        else:
            c.ribbon(BLUE, 21, True)
    elif n == 7:    # 홍싸리: 멧돼지 / 초단
        for x0, lean in ((6, 6), (18, -4), (30, 6), (42, -5)):
            c.l([(x0, 70), (x0 + lean, 10)], 1.0, (110, 50, 40))
            for k in range(8):
                y = 13 + k * 7
                x = x0 + lean * (1 - (y - 10) / 60)
                for f in (-1, 1):
                    c.e(x + f * 3.2, y + (f > 0) * 2, 2.9, 1.9, RED if (k + (f > 0)) % 3 else GREEN)
        if main:
            c.e(25, 56, 14, 8, (62, 56, 66))
            c.e(39, 57, 6, 5, (62, 56, 66))
            c.e(44, 58.5, 2.4, 2.2, (190, 120, 110))
            c.p([(34, 53), (36, 46), (40, 52)], (40, 36, 44))
            c.p([(40, 60), (43, 55.5), (43.6, 60)], WHITE)
            c.e(39.5, 55.5, 1, c=WHITE)
            for x in (15, 21, 30, 35):
                c.r(x, 61, x + 2.6, 68, (40, 36, 44))
            c.l([(14, 49.5), (20, 46.5), (28, 47)], 1.8, (110, 96, 100))
        else:
            c.ribbon(RED, 25)
    elif n == 8:    # 공산: 달 / 기러기
        c.r(0, 0, 48, 72, RED if main else PAPER)
        if main:
            c.e(25, 25, 16, c=WHITE)
        else:
            c.r(0, 0, 48, 26, (226, 96, 60))
            for x, y, k in ((14, 22, 1.0), (30, 14, 0.9), (34, 30, 1.0)):
                c.p([(x, y), (x - 9 * k, y - 6 * k), (x - 3 * k, y + 1 * k)], INK)
                c.p([(x, y), (x + 9 * k, y - 5 * k), (x + 3 * k, y + 1 * k)], INK)
                c.e(x, y + 1.0 * k, 4.2 * k, 1.9 * k, (90, 84, 96))
                c.e(x + 4.4 * k, y + 0.6 * k, 1.3 * k, c=WHITE)
        c.e(20, 74, 38, 28, DARK)
        c.e(46, 78, 20, 24, (50, 48, 58))
        for i in range(34):
            x = rng.uniform(1, 47)
            y = 74 - 28 * math.sqrt(max(0, 1 - ((x - 20) / 38) ** 2)) + rng.uniform(1, 15)
            c.l([(x, y + 3.6), (x + rng.uniform(-1.6, 1.6), y)], 0.7, (150, 146, 150))
    elif n == 9:    # 국화: 술잔 / 청단
        for a in range(0, 360, 36):
            c.leaf(24, 50, math.radians(a), 21, 4.6, GREEN if a % 72 else LEAF)
        for x, y, r, col in ((13, 40, 9.5, YEL), (35, 47, 10.5, (244, 206, 70)), (17, 61, 8.5, RED)) + (() if main else ((37, 23, 7.5, YEL),)):
            for i in range(16):
                a = i * math.tau / 16
                c.leaf(x, y, a, r, 1.7, col)
            c.e(x, y, r * 0.30, c=(190, 110, 30))
        if main:
            c.e(33, 18, 11, 4.2, (150, 22, 28))
            c.p([(22, 18), (44, 18), (37, 27), (29, 27)], RED)
            c.r(30, 26, 36, 30, (150, 22, 28))
            c.e(33, 17.6, 9, 3.0, YEL)
            c.e(33, 17.8, 7.6, 2.3, (250, 232, 180))
        else:
            c.ribbon(BLUE, 23, True)
    else:           # 단풍: 사슴 / 청단
        for i in range(17 if main else 22):
            x, y = 5 + i % 4 * 12.5 + rng.uniform(-3, 3), 12 + i // 4 * (8.5 if main else 11) + rng.uniform(-2, 2)
            col = (RED, (232, 120, 40), YEL)[i % 3]
            turn = rng.uniform(-0.6, 0.6)
            for a in (-90, -25, -155, 35, 145):
                c.leaf(x, y, math.radians(a) + turn, 6.6, 1.9, col)
        if main:
            body = (178, 116, 62)
            c.e(22, 53, 11, 5.8, body)
            c.l([(31, 50), (35, 41)], 4.4, body)
            c.e(37, 39, 4.2, 2.9, body)
            for x in (13, 18, 27, 31):
                c.l([(x, 56), (x + 0.4, 68)], 2.0, body)
            for f in (0, 3):
                c.l([(35 + f, 37), (33 + f * 1.4, 30), (30 + f * 2.2, 27)], 1.0, (90, 56, 34))
                c.l([(33 + f * 1.4, 31), (36 + f * 1.4, 27)], 1.0, (90, 56, 34))
            for x, y in ((16, 51), (21, 50), (26, 51), (19, 54), (24, 55)):
                c.e(x, y, 1.0, c=WHITE)
            c.e(38, 38.4, 0.7, c=INK)
        else:
            c.ribbon(BLUE, 24, True)
    return c


def small(c):
    return c.im.resize((W, H), Image.LANCZOS)


def digits(im, text, x, y, color, back):
    """3x5 숫자: 흰 바탕 칸 위에 월을 적는다."""
    d = ImageDraw.Draw(im)
    w = len(text) * 4 + 1
    d.rectangle([x, y, x + w * 2 - 1, y + 13], fill=back)
    for i, ch in enumerate(text):
        for k, bit in enumerate(DIGIT[ch]):
            if bit == "1":
                px, py = x + 2 + i * 8 + k % 3 * 2, y + 2 + k // 3 * 2
                d.rectangle([px, py, px + 1, py + 1], fill=color)


def finish(im, n=0, bright=False, picture=False):
    d = ImageDraw.Draw(im)
    if n:
        digits(im, str(n), 3, 3, INK, WHITE + (255,))
        if bright:
            # 광: 붉은 동그라미 속 光
            s = Image.new("RGBA", (16 * S, 16 * S))
            q = ImageDraw.Draw(s)
            q.ellipse([0, 0, 16 * S - 1, 16 * S - 1], fill=WHITE)
            q.ellipse([S, S, 15 * S, 15 * S], fill=RED)
            for a, b in (((8, 3), (8, 7.6)), ((4.6, 4.4), (5.8, 6.6)), ((11.4, 4.4), (10.2, 6.6)), ((3.6, 8), (12.4, 8)), ((6.6, 8), (4.4, 12.6)), ((9.4, 8), (9.6, 12)), ((9.6, 12), (12.4, 11.6))):
                q.line([a[0] * S, a[1] * S, b[0] * S, b[1] * S], fill=WHITE, width=int(1.35 * S))
            s = s.resize((16, 16), Image.LANCZOS)
            im.alpha_composite(s, (29, 53))
        elif picture:
            # 열끗: 푸른 네모에 "열"
            s = Image.new("RGBA", (16 * S, 16 * S), WHITE + (255,))
            q = ImageDraw.Draw(s)
            q.rectangle([S, S, 15 * S - 1, 15 * S - 1], fill=BLUE)
            q.text((8 * S, 8 * S), "열", font=ImageFont.truetype("malgunbd.ttf", 13 * S), fill=WHITE, anchor="mm")
            im.alpha_composite(s.resize((16, 16), Image.LANCZOS), (29, 53))
    d.rectangle([0, 0, W - 1, H - 1], outline=(150, 24, 30))
    d.rectangle([1, 1, W - 2, H - 2], outline=(28, 24, 28) if n else (120, 16, 22))
    return im


def back():
    im = Image.new("RGBA", (W, H), (176, 30, 38, 255))
    d = ImageDraw.Draw(im)
    for y in range(H):
        for x in range(W):
            if (x + y) % 6 == 0 or (x - y) % 6 == 0:
                d.point((x, y), fill=(196, 52, 58))
    return finish(im)


def main():
    atlas = Image.new("RGBA", (W * COLS, H * 3))
    for i in range(20):
        n, first = i // 2 + 1, i % 2 == 0
        im = finish(small(month(n, first)), n, first and n in (1, 3, 8), first and n not in (1, 3, 8) or i == 15)
        im.putalpha(255)
        atlas.paste(im, (i % COLS * W, i // COLS * H))
    atlas.paste(back(), (20 % COLS * W, 20 // COLS * H))
    atlas.save(os.path.join(TEX, "entity", "casino", "hwatu.png"))
    # 아이템 모델에 쓰는 삼광·팔광 (정사각 128: 왼쪽 삼광, 오른쪽 팔광)
    icon = Image.new("RGBA", (128, 128))
    for k, i in enumerate((4, 14)):
        icon.paste(atlas.crop((i % COLS * W, i // COLS * H, i % COLS * W + W, i // COLS * H + H)).resize((64, 96), Image.LANCZOS), (k * 64, 0))
    icon.save(os.path.join(TEX, "item", "seotda_table_cards.png"))
    return atlas


if __name__ == "__main__":
    a = main()
    print("hwatu", a.size)
