"""새해 네컷 포토부스 아이템 모델: 겨울밤의 아르데코 사진관 (블록 모델 client/PhotoBoothModel.java 를 줄인 것).
검은 옻칠 몸체 + 금 띠·모서리 기둥, 눈 덮인 지붕 위 전구 마키 간판(PHOTO), 금 문틀 안 벨벳 커튼,
정면 소나무 가랜드와 리본, 문 양옆 벽등과 견본 사진 띠 라이트박스, 옆면 리스."""
import math
from core import Box, Model, Mat
from lib import *

K = 13 / 7                       # 블록 → 모델 단위 (7 블록 폭 = 13 단위)
S, FRONT, TOP, ROOF, BASE = 3.5, 3.3, 4.0, 4.3, 0.22


def X(b):
    return 8 + b * K


def Y(b):
    return b * K


GOLD = '#e9c873'
SAMPLE = ['#c22b36', '#e6f0fa', '#f2dda0', '#1f2756']


def build(name='photo_booth'):
    B = []
    lac = lacquer('#1b1d25', bevel=0.03)
    stone = Mat('#26252b', bevel=0.03, spec=0.2)
    gld = gold(GOLD, bevel=0.03)
    snow = Mat('#f5f9ff', base=b_wool('#f5f9ff', 0.94), spec=0.12, bevel=0.06, noise=0.01)
    velvet = Mat('#8e1b2b', base=b_cloth('#8e1b2b', 0.35, vgrad=0.25), bevel=0.0, spec=0.1)
    pine = Mat('#3f6c49', base=b_wool('#3f6c49', 0.72), bevel=0.06, spec=0.05)
    pine2 = Mat('#2f5539', base=b_wool('#2f5539', 0.72), bevel=0.06, spec=0.05)
    warm = Mat('#ffe6b0', emit=0.7, spec=0.0, bevel=0.0, noise=0.0)

    x0, x1, zb, zf = X(-S), X(S), X(-S), X(FRONT)
    # 받침 + 몸체 (옆면: 금 몰딩 패널 안에 리스)
    B.append(Box((x0, 0, zb), (x1, Y(BASE), zf), stone))
    side_w, side_h = zf - zb, Y(TOP) - Y(BASE)

    def side_decal(d, ctx, k):
        g = rgba(GOLD)
        for a, b in ((0.5, side_w / 2 - 0.3), (side_w / 2 + 0.3, side_w - 0.5)):
            d.rectangle([a * k, 1.0 * k, b * k, (side_h - 0.7) * k], outline=g, width=max(1, int(0.12 * k)))
        cx, cy, r = side_w * 0.25, side_h * 0.42, 1.0
        d.ellipse([(cx - r) * k, (cy - r) * k, (cx + r) * k, (cy + r) * k], outline=rgba('#3f6c49'), width=int(0.42 * k))
        for i in range(8):
            a = i / 8 * math.tau
            px, py = cx + math.cos(a) * r * 0.95, cy + math.sin(a) * r * 0.95
            d.ellipse([(px - 0.09) * k, (py - 0.09) * k, (px + 0.09) * k, (py + 0.09) * k], fill=rgba('#ffe6b0'))
        d.rectangle([(cx - 0.3) * k, (cy + r - 0.15) * k, (cx + 0.3) * k, (cy + r + 0.15) * k], fill=rgba('#9a1c2e'))
        px = side_w * 0.75
        d.rectangle([(px - 1.4) * k, 1.9 * k, (px + 1.4) * k, (side_h - 1.4) * k], fill=rgba('#0f1530'), outline=g, width=max(1, int(0.1 * k)))
        d.text((px * k, (side_h / 2 - 0.4) * k), '2027', font=font(1.1 * k), fill=rgba('#f2cf79'), anchor='mm')

    body = lac.decal(side_decal)
    B.append(Box((x0, Y(BASE), zb), (x1, Y(TOP), zf), {'east': body, 'west': body, '*': lac}))
    # 금 띠 (받침 위, 처마)
    for y_a, y_b in ((BASE, BASE + 0.06), (3.6, 3.68), (TOP - 0.07, TOP)):
        B.append(Box((x0 - 0.05, Y(y_a), zb - 0.05), (x1 + 0.05, Y(y_b), zf + 0.05), gld))
    # 모서리 금 기둥
    for cx in (x0, x1):
        for cz in (zb, zf):
            B.append(Box((cx - 0.2, Y(BASE), cz - 0.2), (cx + 0.2, Y(TOP), cz + 0.2), gld))

    # 정면: 금 문틀 + 벨벳 커튼(주름)
    def pleats(d, ctx, k):
        w = X(1.5) - X(-1.5)
        for i in range(6):
            if i % 2 == 0:
                d.rectangle([(i * w / 6) * k, 0, ((i + 1) * w / 6) * k, 100 * k], fill=rgba('#6e1220', 150))
    B.append(Box((X(-1.5), 0, zf), (X(1.5), Y(3.0), zf + 0.06), {'south': velvet.decal(pleats), '*': velvet}))
    B.append(Box((X(-1.66), 0, zf), (X(-1.5), Y(3.04), zf + 0.2), gld))
    B.append(Box((X(1.5), 0, zf), (X(1.66), Y(3.04), zf + 0.2), gld))
    B.append(Box((X(-1.72), Y(3.0), zf), (X(1.72), Y(3.12), zf + 0.22), gld))
    B.append(Box((X(-1.05), Y(3.17), zf), (X(1.05), Y(3.52), zf + 0.1), {'south': lac.decal(
        lambda d, ctx, k: d.rectangle([0.12 * k, 0.12 * k, (X(1.05) - X(-1.05) - 0.12) * k, (Y(3.52) - Y(3.17) - 0.12) * k],
                                      outline=rgba(GOLD), width=max(1, int(0.08 * k)))), '*': lac}))
    # 벽등
    for s in (-1, 1):
        B.append(Box((X(s * 1.86) - 0.13, Y(2.42), zf), (X(s * 1.86) + 0.13, Y(2.62), zf + 0.4), warm))
    # 견본 사진 띠 라이트박스
    for s, paper in ((-1, '#141418'), (1, '#f7f5f0')):
        cx = X(s * 2.6)
        w2, hh = 0.5 * K, Y(3.3) - Y(0.95)

        def strip(d, ctx, k, paper=paper, s=s):
            ww = 2 * w2
            d.rectangle([0, 0, ww * k, hh * k], outline=rgba(GOLD), width=max(1, int(0.12 * k)))
            sx0, sx1 = ww * 0.22, ww * 0.78
            d.rectangle([sx0 * k, 0.3 * k, sx1 * k, (hh - 0.3) * k], fill=rgba(paper))
            ch = (hh - 0.9) / 4
            for i in range(4):
                top = 0.42 + i * (ch + 0.05)
                d.rectangle([(sx0 + 0.1) * k, top * k, (sx1 - 0.1) * k, (top + ch - 0.05) * k], fill=rgba(SAMPLE[(i + (s > 0) * 2) % 4]))

        B.append(Box((cx - w2, Y(0.95), zf), (cx + w2, Y(3.3), zf + 0.08),
                     {'south': Mat('#20232d', emit=0.3, bevel=0.0).decal(strip), '*': lac}))

    # 가랜드: 세 번 늘어진 솔잎 줄 + 전구, 이음매에 리본
    xs = [-3.3, -1.15, 1.15, 3.3]
    for i in range(3):
        a, b = xs[i], xs[i + 1]
        n = 9
        for j in range(n + 1):
            t = j / n
            bx = a + (b - a) * t
            by = 3.86 - 0.3 * math.sin(t * math.pi)
            r = 0.12 * K
            B.append(Box((X(bx) - r, Y(by) - r, zf + 0.12), (X(bx) + r, Y(by) + r, zf + 0.12 + 2 * r), pine if j % 2 == 0 else pine2))
            if j % 2 == 1:
                B.append(Box((X(bx) - 0.08, Y(by) - 0.08, zf + 0.12 + 2 * r), (X(bx) + 0.08, Y(by) + 0.08, zf + 0.22 + 2 * r), warm))
    bow = Mat('#9a1c2e', base=b_cloth('#9a1c2e', 0.3), bevel=0.05, spec=0.15)
    for x in xs:
        B.append(Box((X(x) - 0.35, Y(3.8), zf + 0.4), (X(x) + 0.35, Y(3.98), zf + 0.55), bow))
        B.append(Box((X(x) - 0.08, Y(3.45), zf + 0.4), (X(x) + 0.08, Y(3.8), zf + 0.5), bow))

    # 지붕: 옻칠 덮개 + 금 테 + 눈
    o = 0.08 * K
    B.append(Box((x0 - o, Y(TOP), zb - o), (x1 + o, Y(ROOF), zf + o), lac))
    B.append(Box((x0 - o - 0.03, Y(TOP), zb - o - 0.03), (x1 + o + 0.03, Y(TOP) + 0.1, zf + o + 0.03), gld))
    B.append(Box((x0 - o + 0.05, Y(ROOF), zb - o + 0.05), (x1 + o - 0.05, Y(ROOF + 0.11), zf + o - 0.05), snow))
    for i in range(9):
        bx = -3.2 + i * 0.8
        dr = 0.06 + 0.06 * ((i * 7) % 3)
        B.append(Box((X(bx) - 0.4, Y(ROOF - dr), zf + o - 0.12), (X(bx) + 0.4, Y(ROOF + 0.13), zf + o + 0.06), snow))

    # 마키 간판: 옻칠 판에 금 테두리·전구·PHOTO, 눈 덮인 머리, 계단 장식
    sx, sy0, sy1, sz0, sz1 = 2.35, ROOF + 0.1, ROOF + 1.0, FRONT - 0.52, FRONT - 0.26
    sw, sh = X(sx) - X(-sx), Y(sy1) - Y(sy0)

    def sign(d, ctx, k):
        d.rectangle([0, 0, sw * k, sh * k], outline=rgba(GOLD), width=max(1, int(0.13 * k)))
        for row in (0.3, sh - 0.3):
            for i in range(15):
                bx = 0.45 + i * (sw - 0.9) / 14
                d.ellipse([(bx - 0.14) * k, (row - 0.14) * k, (bx + 0.14) * k, (row + 0.14) * k], fill=rgba('#fff6dc'))
        d.text((sw / 2 * k, sh * 0.5 * k), 'PHOTO', font=font(1.05 * k), fill=rgba('#fff0c8'), anchor='mm')

    B.append(Box((X(-sx), Y(sy0), X(sz0)), (X(sx), Y(sy1), X(sz1)), {'south': Mat('#1d2029', emit=0.45, bevel=0.0).decal(sign), '*': lac}))
    B.append(Box((X(-sx) - 0.04, Y(sy1), X(sz0) - 0.04), (X(sx) + 0.04, Y(sy1 + 0.07), X(sz1) + 0.06), snow))
    yy = sy1 + 0.07
    for half, hgt in ((0.95, 0.07), (0.62, 0.08), (0.3, 0.09)):
        B.append(Box((X(-half), Y(yy), X(sz0 + 0.05)), (X(half), Y(yy + hgt), X(sz1 - 0.02)), gld))
        yy += hgt
    return Model(name, B, density=5, gui=(20, 30, 0), ground_scale=0.34)
