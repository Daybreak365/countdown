"""카지노 조작 안내 아이콘 글리프: 마우스(왼쪽/오른쪽 버튼 눌림)와 키보드 SHIFT 키.

기본 글꼴(minecraft:default)에 사용자 영역 문자로 더해, 말(lang) 문자열 안에 그대로 쓴다:
    \\ue9a0 왼쪽 클릭   \\ue9a1 오른쪽 클릭   \\ue9a2 SHIFT 키
글리프 색은 글자색과 곱해지므로 안내 글자는 흰색으로 그린다.

    python tools/casino/key_glyphs.py [preview.png]   # assets/newyearcountdown/textures/font/keys_*.png 와 assets/minecraft/font/default.json
"""
import json, os, sys
from PIL import Image

HERE = os.path.dirname(os.path.abspath(__file__))
RES = os.path.abspath(os.path.join(HERE, '..', '..', 'src', 'main', 'resources', 'assets'))
TEX = os.path.join(RES, 'newyearcountdown', 'textures', 'font')

O = (38, 42, 52, 255)        # 테두리
W = (242, 244, 248, 255)     # 몸통·안 눌린 버튼
S = (196, 203, 214, 255)     # 몸통 아래 그늘
A = (255, 178, 32, 255)      # 눌린 버튼
H = (255, 226, 150, 255)     # 눌린 버튼 반짝임
D = (150, 158, 172, 255)     # 키 옆면
_ = (0, 0, 0, 0)

MOUSE = [
    "..OOOOO..",
    ".OaaOrrO.",
    "OaaaOrrrO",
    "OaaaOrrrO",
    "OOOOOOOOO",
    "OwwwwwwwO",
    "OwwwwwwwO",
    "OssssssSO",
    ".OsssssO.",
    "..OOOOO..",
]

LETTERS = {
    'S': ["###", "#..", "###", "..#", "###"],
    'H': ["#.#", "#.#", "###", "#.#", "#.#"],
    'I': ["###", ".#.", ".#.", ".#.", "###"],
    'F': ["###", "#..", "##.", "#..", "#.."],
    'T': ["###", ".#.", ".#.", ".#.", ".#."],
}


def mouse(active):
    img = Image.new('RGBA', (9, 10), _)
    for y, row in enumerate(MOUSE):
        for x, ch in enumerate(row):
            if ch == '.':
                continue
            if ch == 'O':
                c = O
            elif ch in 'ar':
                on = (ch == 'a') == (active == 'left')
                c = A if on else W
                # 눌린 버튼 왼쪽 위 한 점 반짝
                if on and ((ch == 'a' and (x, y) == (2, 2)) or (ch == 'r' and (x, y) == (5, 2))):
                    c = H
            elif ch == 'w':
                c = W
            else:
                c = S
            img.putpixel((x, y), c)
    return img


def shift_key():
    word = "SHIFT"
    tw = len(word) * 4 - 1
    w = tw + 6
    img = Image.new('RGBA', (w, 10), _)
    for x in range(w):
        for y in range(10):
            edge_x = x in (0, w - 1)
            corner = (x in (0, w - 1)) and (y in (0, 9))
            if corner:
                continue
            if y == 0 or y == 9 or edge_x:
                img.putpixel((x, y), O)
            elif y == 8:
                img.putpixel((x, y), D)
            else:
                img.putpixel((x, y), W)
    x0 = 3
    for i, ch in enumerate(word):
        for yy, row in enumerate(LETTERS[ch]):
            for xx, p in enumerate(row):
                if p == '#':
                    img.putpixel((x0 + i * 4 + xx, 2 + yy), O)
    return img


def main():
    os.makedirs(TEX, exist_ok=True)
    m = Image.new('RGBA', (18, 10), _)
    m.paste(mouse('left'), (0, 0))
    m.paste(mouse('right'), (9, 0))
    m.save(os.path.join(TEX, 'keys_mouse.png'))
    s = shift_key()
    s.save(os.path.join(TEX, 'keys_shift.png'))
    font = {"providers": [
        {"type": "bitmap", "file": "newyearcountdown:font/keys_mouse.png", "ascent": 8, "height": 10, "chars": [""]},
        {"type": "bitmap", "file": "newyearcountdown:font/keys_shift.png", "ascent": 8, "height": 10, "chars": [""]},
    ]}
    fdir = os.path.join(RES, 'minecraft', 'font')
    os.makedirs(fdir, exist_ok=True)
    with open(os.path.join(fdir, 'default.json'), 'w', encoding='utf-8') as f:
        f.write(json.dumps(font, indent=2) + '\n')
    if len(sys.argv) < 2:
        print('ok', s.size)
        return
    # 미리보기 (8배)
    prev = Image.new('RGBA', (60, 14), (60, 64, 72, 255))
    prev.alpha_composite(mouse('right'), (2, 2))
    prev.alpha_composite(s, (14, 2))
    prev.alpha_composite(mouse('left'), (14 + s.width + 3, 2))
    prev.resize((prev.width * 8, prev.height * 8), Image.NEAREST).save(sys.argv[1])
    print('ok', s.size)


if __name__ == '__main__':
    main()
