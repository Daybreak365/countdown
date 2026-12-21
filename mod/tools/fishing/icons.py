"""살림망의 인벤토리 그림과 아이템 모델 JSON.

    python tools/fishing/icons.py [preview.png]
    → assets/newyearcountdown/textures/item/keepnet.png (32×32), models/item/keepnet.json, items/keepnet.json, items/fish.json

낚싯대는 바닐라 그림을 그대로 쓰고(client/fishing/BendingRodModel), 물고기는 어디서나 복셀 모양(newyearcountdown:fish)이다.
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
