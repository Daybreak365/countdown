"""짠 취기 효과 그림 4장 (18 x 18, 바닐라 효과 그림처럼 같은 색 계열의 어두운 테두리와 명암).

단계마다 얼굴이 점점 붉어진다: 기분 좋음(웃는 눈) → 알딸딸(풀린 눈) → 어질어질(동그란 눈, 물결 입) → 만취(X 눈, 벌린 입, 딸꾹 방울).
mod 폴더에서:  python tools/jjan/effect_icons.py
→ src/main/resources/assets/newyearcountdown/textures/mob_effect/jjan_{good,tipsy,dizzy,drunk}.png
"""
import math
import os
from PIL import Image

OUT = 'src/main/resources/assets/newyearcountdown/textures/mob_effect'

# 얼굴 14 x 14 안의 눈·입·볼 (얼굴 왼쪽 위가 그림의 (2, 2)). e 눈, m 입, t 혀, c 볼
FEATURES = {
    'good': [
        '..............',
        '..............',
        '..............',
        '..............',
        '....e....e....',
        '...e.e..e.e...',
        '..............',
        '..cc......cc..',
        '....m....m....',
        '.....mmmm.....',
        '..............',
        '..............',
        '..............',
        '..............'],
    'tipsy': [
        '..............',
        '..............',
        '..............',
        '..............',
        '..............',
        '...eee..eee...',
        '....e....e....',
        '.ccc......ccc.',
        '...m......m...',
        '....mmmmmm....',
        '..............',
        '..............',
        '..............',
        '..............'],
    'dizzy': [
        '..............',
        '..............',
        '..............',
        '...eee..eee...',
        '...e.e..e.e...',
        '...eee..eee...',
        '..............',
        '.cc........cc.',
        '..............',
        '...m..mm..m...',
        '....mm..mm....',
        '..............',
        '..............',
        '..............'],
    'drunk': [
        '..............',
        '..............',
        '..............',
        '...e.e..e.e...',
        '....e....e....',
        '...e.e..e.e...',
        '..............',
        '.ccc......ccc.',
        '..............',
        '....mmmmmm....',
        '....mttttm....',
        '.....mmmm.....',
        '..............',
        '..............'],
}

# 피부 · 볼 색: 단계마다 붉어진다
SKIN = {'good': 0xF6D48A, 'tipsy': 0xF5B88A, 'dizzy': 0xF09A82, 'drunk': 0xE8736A}
CHEEK = {'good': 0xF2A08E, 'tipsy': 0xEC7C74, 'dizzy': 0xDE5A54, 'drunk': 0xC8323A}
EYE, MOUTH, TONGUE = 0x3A2418, 0x7A2222, 0xE06A7A
BUBBLE_EDGE, BUBBLE_FILL = 0x6FA8D8, 0xE8F6FF


def mix(c, d, k):
    """색 c 를 색 d 쪽으로 k 만큼."""
    return tuple(round(((c >> s) & 255) * (1 - k) + ((d >> s) & 255) * k) for s in (16, 8, 0)) + (255,)


def rgb(c):
    return ((c >> 16) & 255, (c >> 8) & 255, c & 255, 255)


def icon(name):
    img = Image.new('RGBA', (18, 18), (0, 0, 0, 0))
    skin = SKIN[name]
    cx = cy = 9.0
    r = 7.0
    inside = lambda x, y: math.hypot(x + 0.5 - cx, y + 0.5 - cy) <= r
    for y in range(18):
        for x in range(18):
            if not inside(x, y):
                continue
            edge = not all(inside(x + dx, y + dy) for dx, dy in ((1, 0), (-1, 0), (0, 1), (0, -1)))
            nx, ny = (x + 0.5 - cx) / r, (y + 0.5 - cy) / r
            if edge:
                c = mix(skin, 0x3A1A10, 0.62)          # 같은 색 계열의 어두운 테두리
            elif math.hypot(nx, ny) > 0.62 and nx + ny > 0.5:
                c = mix(skin, 0x5A2010, 0.22)          # 오른쪽 아래 그늘
            elif math.hypot(nx + 0.5, ny + 0.52) < 0.24:
                c = mix(skin, 0xFFFFFF, 0.45)          # 왼쪽 위 빛
            else:
                c = rgb(skin)
            img.putpixel((x, y), c)
    for fy, row in enumerate(FEATURES[name]):
        for fx, ch in enumerate(row):
            col = {'e': EYE, 'm': MOUTH, 't': TONGUE, 'c': CHEEK[name]}.get(ch)
            if col is not None:
                img.putpixel((fx + 2, fy + 2), rgb(col))
    if name == 'drunk':
        # 오른쪽 위에 딸꾹 방울
        for x, y in ((14, 0), (15, 0), (13, 1), (16, 1), (13, 2), (16, 2), (14, 3), (15, 3)):
            img.putpixel((x, y), rgb(BUBBLE_EDGE))
        for x, y in ((14, 1), (15, 1), (14, 2), (15, 2)):
            img.putpixel((x, y), rgb(BUBBLE_FILL))
        img.putpixel((14, 1), (255, 255, 255, 255))
    return img


if __name__ == '__main__':
    os.makedirs(OUT, exist_ok=True)
    for name in FEATURES:
        icon(name).save(os.path.join(OUT, 'jjan_' + name + '.png'))
    print('icons:', ', '.join('jjan_' + n for n in FEATURES))
