"""낚싯대 셋과 살림망의 인벤토리 그림, 아이템 모델 JSON.

    python tools/fishing/icons.py [preview.png]
    → assets/newyearcountdown/textures/item/{winter_rod,sturdy_rod,master_rod,keepnet}.png (32×32), models/item/*.json, items/*.json, items/fish.json

낚싯대는 손에 들면 코드로 그린 휘는 낚싯대(newyearcountdown:rod)가 되고, 인벤토리·바닥·액자에서는 이 그림이다.
물고기는 어디서나 복셀 모양(newyearcountdown:fish)이다.
"""
import json
import math
import os
import sys
from PIL import Image

HERE = os.path.dirname(os.path.abspath(__file__))
ASSETS = os.path.abspath(os.path.join(HERE, '..', '..', 'src', 'main', 'resources', 'assets', 'newyearcountdown'))
N = 32


def rgb(h):
    return ((h >> 16) & 255, (h >> 8) & 255, h & 255, 255)


def shade(h, k):
    c = [min(255, max(0, round(((h >> s) & 255) * k))) for s in (16, 8, 0)]
    return (*c, 255)


# 손잡이, 대, 실, 릴 (RodItemModel.SKIN 과 같은 색)
RODS = {
    'winter_rod': (0xC79A64, 0x8A5A32, 0xD94A4A, 0xB8C0C8, 0xE23B3B),
    'sturdy_rod': (0x3A4048, 0x2F6E8E, 0xEAF2F6, 0xC9A04A, 0xF0B92E),
    'master_rod': (0x4A2A20, 0x8E2A34, 0xE8C46A, 0xE8C46A, 0xF4F0E6),
}


def rod(grip, blank, wrap, reel, bob):
    img = Image.new('RGBA', (N, N), (0, 0, 0, 0))
    px = img.load()

    def put(x, y, c):
        if 0 <= x < N and 0 <= y < N:
            px[x, y] = c

    # 왼쪽 아래 손잡이에서 오른쪽 위로, 끝이 조금 휜다
    pts = []
    for i in range(120):
        t = i / 119
        x = 3 + 25 * t
        y = 28 - 25 * t + 2.2 * math.sin(math.pi * t) - 2.6 * max(0, t - 0.55) ** 2 * -4
        pts.append((x, y, t))
    for x, y, t in pts:
        X, Y = int(x), int(y)
        if t < 0.27:
            c = grip
            for dx, dy, k in ((0, 0, 1.0), (1, 0, 0.78), (0, -1, 1.18), (1, 1, 0.62), (0, 1, 0.8)):
                put(X + dx, Y + dy, shade(c, k))
        else:
            c = blank
            put(X, Y + 1, shade(c, 0.62))
            put(X, Y, shade(c, 1.12))
            if t < 0.62:
                put(X + 1, Y, shade(c, 0.85))
    for t0 in (0.29, 0.45, 0.61, 0.77, 0.92):
        x, y, _ = pts[int(t0 * 119)]
        X, Y = int(x), int(y)
        put(X, Y, rgb(wrap))
        put(X, Y + 1, shade(wrap, 0.8))
        put(X + 1, Y + 2, shade(reel, 0.95))
    # 릴
    cx, cy = 13, 24
    for dx in range(-3, 4):
        for dy in range(-3, 4):
            d = math.hypot(dx, dy)
            if d <= 3.2:
                put(cx + dx, cy + dy, shade(reel, 1.15 - 0.10 * (dx + dy) if d > 1.8 else 0.6))
    put(cx, cy, shade(reel, 1.3))
    put(cx + 3, cy + 3, shade(reel, 0.7))
    put(cx + 4, cy + 4, shade(grip, 0.7))
    # 끝에서 늘어진 줄과 찌
    tx, ty = int(pts[-1][0]), int(pts[-1][1])
    for k in range(ty + 1, 17):
        put(tx, k, (235, 242, 248, 255))
    for k, row in enumerate(('.o.', 'ooo', 'ooo', 'www', '.w.')):
        for i, ch in enumerate(row):
            if ch != '.':
                put(tx - 1 + i, 17 + k, shade(bob if ch == 'o' else 0xF6F8FA, 1.0 if i < 2 else 0.78))
    return outline(img)


def outline(img):
    px = img.load()
    out = img.copy()
    o = out.load()
    for x in range(N):
        for y in range(N):
            if px[x, y][3]:
                continue
            near = [px[x + dx, y + dy] for dx, dy in ((1, 0), (-1, 0), (0, 1), (0, -1)) if 0 <= x + dx < N and 0 <= y + dy < N and px[x + dx, y + dy][3]]
            if near:
                r, g, b, _ = min(near, key=sum)
                o[x, y] = (round(r * 0.35), round(g * 0.35), round(b * 0.38), 255)
    return out


def keepnet():
    """둥근 테를 단 그물 망태에서 물고기 꼬리 둘이 삐죽 나온다."""
    img = Image.new('RGBA', (N, N), (0, 0, 0, 0))
    px = img.load()

    def put(x, y, c):
        if 0 <= x < N and 0 <= y < N:
            px[x, y] = c

    def tail(cx, cy, c, lean):
        for k in range(8):
            x = cx + lean * k * 0.35
            for dx in range(-1, 2):
                put(int(x + dx), cy - k, shade(c, 1.1 - 0.16 * (dx + 1)))
        x = cx + lean * 8 * 0.35
        for k in range(4):
            for dx in range(-1 - k, 2 + k):
                if abs(dx) >= k - 1:
                    put(int(x + dx), cy - 8 - k, shade(c, 0.95 if dx > 0 else 1.15))

    tail(12, 13, 0x8FB6CC, -0.8)
    tail(20, 13, 0xE08A5A, 0.8)
    # 그물 자루
    for y in range(13, 30):
        half = 10.5 * math.sqrt(max(0, 1 - ((y - 13) / 17.2) ** 2.4))
        for x in range(int(16 - half), int(16 + half) + 1):
            grid = (x + y) % 4 == 0 or (x - y) % 4 == 0
            body = 0x2C4658 if (x + y) % 8 < 4 else 0x35546A
            put(x, y, shade(0xE6D9B8, 1.0 - 0.018 * (x - 8)) if grid else shade(body, 1.0 - 0.02 * (x - 8)))
    # 테와 손잡이
    for a in range(0, 360, 4):
        x, y = 16 + 11 * math.cos(math.radians(a)), 13 + 2.4 * math.sin(math.radians(a))
        front = math.sin(math.radians(a)) > -0.2
        if front:
            put(int(round(x)), int(round(y)), shade(0xC79A64, 1.15))
            put(int(round(x)), int(round(y)) + 1, shade(0xC79A64, 0.75))
    return outline(img)


def save(img, name):
    p = os.path.join(ASSETS, 'textures', 'item', name + '.png')
    img.save(p)


def text(rel, obj):
    p = os.path.join(ASSETS, rel)
    os.makedirs(os.path.dirname(p), exist_ok=True)
    with open(p, 'w', encoding='utf8', newline='\n') as f:
        json.dump(obj, f, indent=1)
        f.write('\n')


if __name__ == '__main__':
    all_ = {}
    for name, c in RODS.items():
        all_[name] = rod(*c)
        text(f'items/{name}.json', {'model': {
            'type': 'minecraft:select', 'property': 'minecraft:display_context',
            'cases': [{'when': ['firstperson_righthand', 'firstperson_lefthand', 'thirdperson_righthand', 'thirdperson_lefthand'],
                       'model': {'type': 'newyearcountdown:rod'}}],
            'fallback': {'type': 'minecraft:model', 'model': f'newyearcountdown:item/{name}'}}})
    all_['keepnet'] = keepnet()
    text('items/keepnet.json', {'model': {'type': 'minecraft:model', 'model': 'newyearcountdown:item/keepnet'}})
    text('items/fish.json', {'model': {'type': 'newyearcountdown:fish'}})
    for name, img in all_.items():
        save(img, name)
        text(f'models/item/{name}.json', {'parent': 'minecraft:item/generated', 'textures': {'layer0': f'newyearcountdown:item/{name}'}})
    if len(sys.argv) > 1:
        sheet = Image.new('RGBA', (N * 8 * len(all_), N * 8), (70, 76, 84, 255))
        for i, img in enumerate(all_.values()):
            big = img.resize((N * 8, N * 8), Image.NEAREST)
            sheet.paste(big, (i * N * 8, 0), big)
        sheet.save(sys.argv[1])
    print('ok', ', '.join(all_))
