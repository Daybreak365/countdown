"""광물 농사 텍스처: 작물 네 단계(철·금·다이아몬드·네더라이트), 씨앗 아이템, 다이아몬드 조각.

    python tools/farm/farm_textures.py [preview.png]
    → assets/newyearcountdown/textures/block/<광물>_crop_stage0..3.png, textures/item/<광물>_seeds.png, textures/item/diamond_shard.png

작물은 바닐라 crop 모델(# 모양 네 장)에 붙는 16×16 그림이다. 아래(y=15)가 땅. 줄기와 잎은 단계마다 자라고,
2단계부터 줄기 끝에 광물 봉오리가, 3단계(다 자람)에는 반짝이는 광물 덩이가 열린다.
"""
import os, sys
from PIL import Image

HERE = os.path.dirname(os.path.abspath(__file__))
ASSETS = os.path.abspath(os.path.join(HERE, '..', '..', 'src', 'main', 'resources', 'assets', 'newyearcountdown', 'textures'))
_ = (0, 0, 0, 0)


def rgb(h, a=255):
    return ((h >> 16) & 255, (h >> 8) & 255, h & 255, a)


# 광물 색: 덩이 밝은 면, 몸통, 그늘, 테두리 / 줄기, 줄기 그늘, 잎, 잎 밝은 면
ORES = {
    'iron':      dict(hi=0xFFFFFF, mid=0xD8D8D8, lo=0xA8A29C, edge=0x6E6862, stem=0x4E8A2E, stem2=0x3A6A22, leaf=0x5FA83A, leaf2=0x84C85A),
    'gold':      dict(hi=0xFFFFB5, mid=0xFCDB3A, lo=0xDC9613, edge=0x8A5A0E, stem=0x4E8A2E, stem2=0x3A6A22, leaf=0x5FA83A, leaf2=0x84C85A),
    'diamond':   dict(hi=0xD8FFF8, mid=0x4AEDD9, lo=0x1AAAA7, edge=0x0E5E5C, stem=0x3F8A4A, stem2=0x2D6A38, leaf=0x52A85C, leaf2=0x7CCB84),
    'netherite': dict(hi=0x9C8E8E, mid=0x5A4E4E, lo=0x3A3236, edge=0x1E1A1C, stem=0x8A2222, stem2=0x5E1414, leaf=0xA8302A, leaf2=0xD0503E),
}

# 줄기 세 개: (밑동 x, 단계별 높이, 휘는 쪽)
STEMS = [(4, [3, 6, 8, 9], -1), (8, [4, 7, 10, 11], 0), (12, [2, 5, 7, 8], 1)]


def stem_x(base, lean, k, height):
    """밑에서 k 칸 올라간 줄기의 x (윗부분이 lean 쪽으로 한 칸 휜다)."""
    return base + (lean if k > height * 0.6 else 0)


def crop(ore, stage):
    c = ORES[ore]
    img = Image.new('RGBA', (16, 16), _)
    px = img.load()

    def put(x, y, col):
        if 0 <= x < 16 and 0 <= y < 16:
            px[x, y] = rgb(col)

    tips = []
    for base, heights, lean in STEMS:
        h = heights[stage]
        for k in range(h):
            x, y = stem_x(base, lean, k, h), 15 - k
            put(x, y, c['stem'] if k % 3 else c['stem2'])
            # 잎: 세 칸마다 번갈아 양옆으로 (밑동 쪽은 짙고 끝은 밝게)
            if k >= 1 and k % 3 == 1 and k < h - 1:
                side = 1 if (k // 3 + base) % 2 else -1
                put(x + side, y, c['leaf'])
                put(x + side, y - 1, c['leaf'])
                put(x + 2 * side, y - 1, c['leaf2'])
                put(x + 2 * side, y - 2, c['leaf2'])
        tips.append((stem_x(base, lean, h - 1, h), 15 - (h - 1)))

    if stage == 2:
        # 봉오리: 줄기 끝에 광물 한두 칸
        for i, (x, y) in enumerate(tips):
            put(x, y - 1, c['mid'])
            if i != 1:
                put(x, y, c['lo'])
            else:
                put(x + 1, y - 1, c['lo'])
    elif stage == 3:
        # 다 자람: 줄기 끝마다 광물 덩이 (가운데가 가장 크다) + 줄기 중간에 달린 작은 알 둘
        for fx, fy in ((STEMS[0][0] - 2, 10), (STEMS[2][0] + 1, 11)):
            for dx, dy, key in ((0, 0, 'hi'), (1, 0, 'mid'), (0, 1, 'mid'), (1, 1, 'lo')):
                put(fx + dx, fy + dy, c[key])
        for i, (x, y) in enumerate(tips):
            big = i == 1
            if big:
                shape = [".eee.", "ehhme", "ehmml", "emmll", ".ell."]
                ox, oy = x - 2, y - 4
            else:
                shape = [".ee.", "ehme", "emle", ".ee."]
                ox, oy = x - 2 if i == 0 else x - 1, y - 3
            for dy, row in enumerate(shape):
                for dx, ch in enumerate(row):
                    if ch == '.':
                        continue
                    put(ox + dx, oy + dy, {'e': c['edge'], 'h': c['hi'], 'm': c['mid'], 'l': c['lo']}[ch])
    return img


def seeds(ore):
    """씨앗: 광물 빛이 도는 낟알 다섯 개."""
    c = ORES[ore]
    img = Image.new('RGBA', (16, 16), _)
    px = img.load()
    grains = [(4, 5), (9, 3), (7, 8), (11, 9), (5, 11)]
    for gx, gy in grains:
        shape = [".ee.", "ehme", "emle", ".ee."]
        for dy, row in enumerate(shape):
            for dx, ch in enumerate(row):
                if ch == '.':
                    continue
                col = {'e': c['edge'], 'h': c['hi'], 'm': c['mid'], 'l': c['lo']}[ch]
                x, y = gx + dx, gy + dy
                if 0 <= x < 16 and 0 <= y < 16:
                    px[x, y] = rgb(col)
    # 낟알 하나에 작은 싹
    px[6, 10] = rgb(c['leaf2'])
    px[7, 9] = rgb(c['leaf'])
    return img


def diamond_shard():
    c = ORES['diamond']
    shape = [
        "................",
        "................",
        "................",
        "........e.......",
        ".......ehe......",
        "......ehhme.....",
        "......ehmme.....",
        ".....ehmmlle....",
        ".....ehmmle.....",
        "....ehmmlle.....",
        "....emmlle......",
        "....emlle.......",
        ".....elle.......",
        "......ee........",
        "................",
        "................",
    ]
    img = Image.new('RGBA', (16, 16), _)
    px = img.load()
    for y, row in enumerate(shape):
        for x, ch in enumerate(row):
            if ch != '.':
                px[x, y] = rgb({'e': c['edge'], 'h': c['hi'], 'm': c['mid'], 'l': c['lo']}[ch])
    return img


def main():
    block = os.path.join(ASSETS, 'block')
    item = os.path.join(ASSETS, 'item')
    os.makedirs(block, exist_ok=True)
    os.makedirs(item, exist_ok=True)
    made = []
    for ore in ORES:
        for s in range(4):
            im = crop(ore, s)
            im.save(os.path.join(block, f'{ore}_crop_stage{s}.png'))
            made.append(im)
        sd = seeds(ore)
        sd.save(os.path.join(item, f'{ore}_seeds.png'))
        made.append(sd)
    sh = diamond_shard()
    sh.save(os.path.join(item, 'diamond_shard.png'))
    made.append(sh)
    if len(sys.argv) > 1:
        cols = 5
        rows = (len(made) + cols - 1) // cols
        prev = Image.new('RGBA', (cols * 18, rows * 18), (70, 110, 60, 255))
        for i, im in enumerate(made):
            prev.alpha_composite(im, ((i % cols) * 18 + 1, (i // cols) * 18 + 1))
        prev.resize((prev.width * 8, prev.height * 8), Image.NEAREST).save(sys.argv[1])
    print('ok', len(made))


if __name__ == '__main__':
    main()
