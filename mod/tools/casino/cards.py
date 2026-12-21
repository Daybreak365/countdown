"""블랙잭·포커·바카라 카드 그림 묶음 (픽셀아트): textures/entity/casino/cards.png (512 x 256).
cards_squeeze.png 는 배치가 같고 귀퉁이의 끗수가 없다: 바카라에서 카드를 쪼는 동안 쓴다 (무늬의 자리로 끗수를 짐작한다).

한 칸 32 x 48, 카드는 칸 위쪽 32 x 44. 13 열 = 끗수 (A, 2 … 10, J, Q, K), 4 줄 = 무늬 (♠ ♥ ♦ ♣), 다섯째 줄 첫 칸 = 뒷면.
BlackjackRenderer.uv 와 같은 배치를 쓴다.

- 앞면: 크림색 바탕, 둥근 모서리, 왼쪽 위·오른쪽 아래(거꾸로)에 5x7 끗수 글자와 5x5 무늬.
- 숫자 카드는 전통 배치의 무늬(2~6 은 7x7, 7~10 은 5x5, 아래쪽 반은 거꾸로), A 는 큰 무늬 하나.
- J·Q·K 는 금테 액자 안에 왕관(K)·티아라(Q)·깃털 모자(J), 큰 글자, 무늬.
- 뒷면: 겨울 카지노 남색 바탕에 금 테, 마름모 격자, 가운데 눈꽃.

    python tools/casino/cards.py
"""
import os
from PIL import Image

OUT = os.path.join(os.path.dirname(__file__), "..", "..", "src", "main", "resources", "assets", "newyearcountdown", "textures", "entity", "casino", "cards.png")
CW, CH, CELL_H = 32, 44, 48

CREAM = (247, 243, 234, 255)
EDGE = (206, 198, 181, 255)
RED = (200, 32, 46, 255)
BLACK = (28, 28, 38, 255)
GOLD = (201, 160, 74, 255)
GOLD_HI = (240, 206, 120, 255)
NAVY = (28, 46, 92, 255)
NAVY_HI = (40, 64, 120, 255)
ICE = (214, 232, 248, 255)

SUIT7 = [
    ["...#...", "..###..", ".#####.", "#######", "##.#.##", "...#...", "..###.."],   # ♠
    [".##.##.", "#######", "#######", "#######", ".#####.", "..###..", "...#..."],   # ♥
    ["...#...", "..###..", ".#####.", "#######", ".#####.", "..###..", "...#..."],   # ♦
    ["..###..", "..###..", "##.#.##", "#######", "##.#.##", "...#...", "..###.."],   # ♣
]
SUIT5 = [
    ["..#..", ".###.", "#####", "#.#.#", "..#.."],
    [".#.#.", "#####", "#####", ".###.", "..#.."],
    ["..#..", ".###.", "#####", ".###.", "..#.."],
    [".###.", ".###.", "#####", "##.##", "..#.."],
]
GLYPH = {
    "A": [".###.", "#...#", "#...#", "#####", "#...#", "#...#", "#...#"],
    "2": [".###.", "#...#", "....#", "...#.", "..#..", ".#...", "#####"],
    "3": ["####.", "....#", "....#", ".###.", "....#", "....#", "####."],
    "4": ["...#.", "..##.", ".#.#.", "#..#.", "#####", "...#.", "...#."],
    "5": ["#####", "#....", "####.", "....#", "....#", "#...#", ".###."],
    "6": [".###.", "#....", "#....", "####.", "#...#", "#...#", ".###."],
    "7": ["#####", "....#", "...#.", "..#..", "..#..", ".#...", ".#..."],
    "8": [".###.", "#...#", "#...#", ".###.", "#...#", "#...#", ".###."],
    "9": [".###.", "#...#", "#...#", ".####", "....#", "....#", ".###."],
    "10": [".#..##.", "##.#..#", ".#.#..#", ".#.#..#", ".#.#..#", ".#.#..#", ".#..##."],
    "J": ["..###", "...#.", "...#.", "...#.", "#..#.", "#..#.", ".##.."],
    "Q": [".###.", "#...#", "#...#", "#...#", "#.#.#", "#..#.", ".##.#"],
    "K": ["#...#", "#..#.", "#.#..", "##...", "#.#..", "#..#.", "#...#"],
}
RANKS = ["A", "2", "3", "4", "5", "6", "7", "8", "9", "10", "J", "Q", "K"]
CROWN = ["#.#.#.#.#", "#########", "#.#.#.#.#", "#########"]
TIARA = ["..#.#.#..", ".#######.", "#########"]
CAP = ["......##.", "....###..", ".#######.", "#########"]


def put(img, x0, y0, pattern, color, flip=False, scale=1):
    h = len(pattern)
    w = len(pattern[0])
    for r in range(h):
        for c in range(w):
            if pattern[r][c] != "#":
                continue
            rr, cc = (h - 1 - r, w - 1 - c) if flip else (r, c)
            for sy in range(scale):
                for sx in range(scale):
                    x, y = x0 + cc * scale + sx, y0 + rr * scale + sy
                    if 0 <= x < img.width and 0 <= y < img.height:
                        img.putpixel((x, y), color)


def blank():
    img = Image.new("RGBA", (CW, CH), CREAM)
    for x in range(CW):
        img.putpixel((x, 0), EDGE)
        img.putpixel((x, CH - 1), EDGE)
    for y in range(CH):
        img.putpixel((0, y), EDGE)
        img.putpixel((CW - 1, y), EDGE)
    for (x, y) in [(0, 0), (1, 0), (0, 1), (CW - 1, 0), (CW - 2, 0), (CW - 1, 1), (0, CH - 1), (1, CH - 1), (0, CH - 2),
                   (CW - 1, CH - 1), (CW - 2, CH - 1), (CW - 1, CH - 2)]:
        img.putpixel((x, y), (0, 0, 0, 0))
    for (x, y) in [(1, 1), (CW - 2, 1), (1, CH - 2), (CW - 2, CH - 2)]:
        img.putpixel((x, y), EDGE)
    return img


# 무늬 자리: 열 L/C/R 의 가운데 x, 줄 가운데 y
LX, CX, RX = 11, 16, 21
ROWS4 = [8, 17, 26, 35]
LAYOUT = {
    2: [(CX, 9), (CX, 34)],
    3: [(CX, 9), (CX, 21), (CX, 34)],
    4: [(LX, 9), (RX, 9), (LX, 34), (RX, 34)],
    5: [(LX, 9), (RX, 9), (CX, 21), (LX, 34), (RX, 34)],
    6: [(LX, 9), (RX, 9), (LX, 21), (RX, 21), (LX, 34), (RX, 34)],
    7: [(LX, 8), (RX, 8), (CX, 14), (LX, 21), (RX, 21), (LX, 35), (RX, 35)],
    8: [(LX, 8), (RX, 8), (CX, 14), (LX, 21), (RX, 21), (CX, 29), (LX, 35), (RX, 35)],
    9: [(LX, y) for y in ROWS4] + [(RX, y) for y in ROWS4] + [(CX, 21)],
    10: [(LX, y) for y in ROWS4] + [(RX, y) for y in ROWS4] + [(CX, 12), (CX, 31)],
}


def face(rank, suit, corners=True):
    img = blank()
    color = RED if suit in (1, 2) else BLACK
    label = RANKS[rank]
    g = GLYPH[label]
    gw = len(g[0])
    # 모서리: 끗수와 작은 무늬 (오른쪽 아래는 거꾸로)
    if corners:
        put(img, 2 if gw == 5 else 1, 2, g, color)
        put(img, 2, 10, SUIT5[suit], color)
        put(img, CW - 2 - gw if gw == 5 else CW - 1 - gw, CH - 2 - 7, g, color, flip=True)
        put(img, CW - 7, CH - 10 - 5, SUIT5[suit], color, flip=True)
    if rank == 0:
        put(img, 16 - 7, 22 - 7, SUIT7[suit], color, scale=2)
    elif rank <= 9:
        n = rank + 1
        big = n <= 6
        pat = SUIT7[suit] if big else SUIT5[suit]
        half = 3 if big else 2
        for (cx, cy) in LAYOUT[n]:
            put(img, cx - half, cy - half, pat, color, flip=cy > 22)
    else:
        # 금테 액자, 연한 바탕, 머리 장식, 큰 글자, 무늬
        tint = (246, 221, 224, 255) if color == RED else (221, 227, 240, 255)
        for y in range(5, 39):
            for x in range(8, 24):
                edge = x in (8, 23) or y in (5, 38)
                img.putpixel((x, y), GOLD if edge else tint)
        top = {10: CAP, 11: TIARA, 12: CROWN}[rank]
        put(img, 16 - 4, 8, top, GOLD)
        for x in range(16 - 4, 16 + 5, 2):
            img.putpixel((x, 8), GOLD_HI)
        put(img, 16 - 5, 14, g, color, scale=2)
        put(img, 16 - 3, 30, SUIT7[suit], color)
    return img


def back():
    img = blank()
    for y in range(2, CH - 2):
        for x in range(2, CW - 2):
            img.putpixel((x, y), NAVY)
    # 금 테 (안쪽 한 줄)
    for x in range(3, CW - 3):
        img.putpixel((x, 3), GOLD)
        img.putpixel((x, CH - 4), GOLD)
    for y in range(3, CH - 3):
        img.putpixel((3, y), GOLD)
        img.putpixel((CW - 4, y), GOLD)
    # 마름모 격자
    for y in range(5, CH - 5):
        for x in range(5, CW - 5):
            if (x + y) % 6 == 0 or (x - y) % 6 == 0:
                img.putpixel((x, y), NAVY_HI)
    # 가운데 눈꽃 (9 x 9)
    flake = ["....#....", ".#..#..#.", "..#.#.#..", "...###...", "#########", "...###...", "..#.#.#..", ".#..#..#.", "....#...."]
    for y in range(17, 28):
        for x in range(11, 22):
            img.putpixel((x, y), NAVY)
    put(img, 12, 18, flake, ICE)
    img.putpixel((16, 22), GOLD_HI)
    return img


def make(path, corners):
    atlas = Image.new("RGBA", (512, 256), (0, 0, 0, 0))
    for suit in range(4):
        for rank in range(13):
            atlas.paste(face(rank, suit, corners), (rank * CW, suit * CELL_H))
    atlas.paste(back(), (0, 4 * CELL_H))
    os.makedirs(os.path.dirname(path), exist_ok=True)
    atlas.save(path)
    print("cards:", os.path.abspath(path))


def main():
    make(OUT, True)
    make(OUT.replace("cards.png", "cards_squeeze.png"), False)


if __name__ == "__main__":
    main()
