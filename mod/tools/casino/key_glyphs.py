"""게임 조작 안내 아이콘 글리프: 마우스(왼쪽/오른쪽 버튼 눌림, 휠), 키보드 키(SHIFT·WASD·SPACE), 카지노 칩, 채팅의 시스템 메시지 아이콘.

기본 글꼴(minecraft:default)에 사용자 영역 문자로 더해, 말(lang) 문자열 안에 그대로 쓴다:
    \\ue9a0 왼쪽 클릭   \\ue9a1 오른쪽 클릭   \\ue9a2 SHIFT 키   \\ue9a3 칩 (들고 있기)
    \\ue9a4 마우스 휠   \\ue9a5 WASD 키   \\ue9a6 SPACE 키
    \\ue9a7 윷가락 (놀이)   \\ue9a8 불꽃 (행사)   \\ue9a9 느낌표 (기본 알림)      … 채팅 시스템 메시지 앞 (SystemChat)
    \\ue9aa 불꽃과 소리 물결 (불꽃놀이 소리)   \\ue9ab 반짝이는 음표 (불꽃놀이 음악)   … '음악 및 소리'의 불꽃 음량 슬라이더
    \\ue9ac 사람 + 초록 더하기 (서버 입장)   \\ue9ad 사람 + 빨강 빼기 (서버 퇴장)   … 채팅 입장·퇴장 메시지 앞 (SystemChat)
    \\ue9ae 색 글자가 적힌 이름표 (표시 이름)   … ESC 메뉴의 표시 이름 설정 버튼
    \\ue9af 재생 표시가 있는 슬레이트 (하이라이트 영상)   \\ue9b0 톱니 시계 (카운트다운 설정)   … ESC 메뉴의 두 버튼
    \\ue9b1 스패너 (관리자 도구)   … ESC 메뉴      \\ue9b2 거품 넘치는 맥주잔 (해피아워)   … 짠 화면의 남은 시간
    \\ue9b3 해골 (사망 메시지)   … 채팅 (SystemChat)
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

# 휠 굴리기: 두 버튼 사이 홈에 주황 휠
WHEEL_MOUSE = [
    "..OOOOO..",
    ".OwOHOwO.",
    "OwwOAOwwO",
    "OwwOAOwwO",
    "OOOOOOOOO",
    "OwwwwwwwO",
    "OwwwwwwwO",
    "OssssssSO",
    ".OsssssO.",
    "..OOOOO..",
]

# 금 칩 윗면: 테두리 무늬 8점, 안쪽 고리, 가운데 상감 (색은 CasinoChips 금 칩)
CHIP = [
    "...OOOO...",
    ".OObPPbOO.",
    ".OPRRRRPO.",
    "ObRiiiiRbO",
    "OPRiiiiRPO",
    "ObRiiiiRdO",
    ".OPRRRRPO.",
    ".OOdPPdOO.",
    "...OOOO...",
]
CHIP_COL = {
    'O': O,
    'b': (0xF4, 0xCB, 0x3C, 255),   # 몸통
    'P': (0xFF, 0xF8, 0xD2, 255),   # 테두리 무늬
    'R': (0xE0, 0xB0, 0x2E, 255),   # 안쪽 고리
    'i': (0xC9, 0x97, 0x1E, 255),   # 상감
    'd': (0xB0, 0x84, 0x1C, 255),   # 오른쪽 아래 그늘
}

# 채팅 시스템 메시지 아이콘 (10x10)
NOTE_ICONS = {
    # 윷가락 둘: 밝은 배 하나, 어두운 등 하나
    'yut': [
        "..........",
        ".OOO..OOO.",
        ".OyO..OnO.",
        ".OyO..OxO.",
        ".OzO..OnO.",
        ".OyO..OxO.",
        ".OzO..OnO.",
        ".OyO..OxO.",
        ".OyO..OnO.",
        ".OOO..OOO.",
    ],
    # 터지는 불꽃
    'burst': [
        "....r.....",
        ".g..r..g..",
        "..g...g...",
        "....W.....",
        "rr.WhW.rr.",
        "....W.....",
        "..g...g...",
        ".g..r..g..",
        "....r.....",
        "..........",
    ],
    # 회색 동그라미 속 느낌표
    'info': [
        "..........",
        "..mmmmm...",
        ".mmmWmmm..",
        "mmmmWmmmm.",
        "mmmmWmmmm.",
        "mmmmWmmmm.",
        "mmmmmmmmm.",
        ".mmmWmmm..",
        "..mmmmm...",
        "..........",
    ],
}
NOTE_COL = {
    'O': O, 'W': W, 'h': H,
    'y': (0xF1, 0xD9, 0xA4, 255), 'z': (0xD8, 0xB8, 0x78, 255),
    'n': (0x8A, 0x5A, 0x32, 255), 'x': (0x5E, 0x3A, 0x1E, 255),
    'r': (0xFF, 0x6F, 0x7D, 255), 'g': (0xFF, 0xD2, 0x4A, 255),
    'm': (0x7C, 0x87, 0x96, 255),
}

# '음악 및 소리' 불꽃 음량 슬라이더 아이콘 (11x10 칸)
VOLUME_ICONS = {
    # 터지는 불꽃 + 오른쪽으로 퍼지는 소리 물결 두 겹
    'fw_sound': [
        "...........",
        "...r.......",
        ".g.r.g...v.",
        "..gWg..v..v",
        "rrWhWrr.v.v",
        "..gWg..v..v",
        ".g.r.g...v.",
        "...r.......",
        "...........",
        "...........",
    ],
    # 이어진 두 음표 + 왼쪽 위 작은 불꽃
    'fw_music': [
        ".p.nnnnnn..",
        "pPpnnnnnn..",
        ".p.n....n..",
        "...n....n..",
        "...n....n..",
        ".nnn..nnn..",
        "nnnn.nnnn..",
        "nnnn.nnnn..",
        ".nn...nn...",
        "...........",
    ],
}
VOLUME_COL = {
    'W': W, 'h': H,
    'r': (0xFF, 0x6F, 0x7D, 255), 'g': (0xFF, 0xD2, 0x4A, 255),
    'v': (0xC8, 0xD2, 0xE0, 255),
    'n': (0xFF, 0xD2, 0x4A, 255),
    'p': (0xFF, 0x6F, 0x7D, 255), 'P': (0xFF, 0xF0, 0xF2, 255),
}

# 채팅 입장·퇴장 메시지 아이콘 (11x10 칸): 사람 + 오른쪽 아래 둥근 표 (입장 초록 +, 퇴장 빨강 -)
PEOPLE_ICONS = {
    'join': [
        "..www......",
        ".wwwww.....",
        ".wwwww.....",
        "..www......",
        "...........",
        ".wwwww.GGG.",
        "wwwwwwGGWGG",
        "wwwwwwGWWWG",
        "wwwwwwGGWGG",
        ".......GGG.",
    ],
    'leave': [
        "..www......",
        ".wwwww.....",
        ".wwwww.....",
        "..www......",
        "...........",
        ".wwwww.RRR.",
        "wwwwwwRRRRR",
        "wwwwwwRWWWR",
        "wwwwwwRRRRR",
        ".......RRR.",
    ],
}
# 채팅 사망 메시지 아이콘 (11x10 칸): 해골, 붉은 눈빛
DEATH_ICON = [
    "...........",
    "..wwwwwww..",
    ".wwwwwwwww.",
    ".wkkwwwkkw.",
    ".wkrwwwrkw.",
    ".wwwwkwwws.",
    "..wwwwwws..",
    "...wkwkw...",
    "...skwks...",
    "...........",
]
DEATH_COL = {
    'w': (0xEC, 0xEF, 0xF4, 255), 's': (0xB4, 0xBD, 0xCB, 255), 'k': (0x2B, 0x2F, 0x3B, 255), 'r': (0xE5, 0x4B, 0x5A, 255),
}

PEOPLE_COL = {
    'w': (0xC8, 0xD0, 0xDC, 255), 'W': W,
    'G': (0x5F, 0xC4, 0x6A, 255), 'R': (0xE5, 0x60, 0x6E, 255),
}

LETTERS = {
    'S': ["###", "#..", "###", "..#", "###"],
    'H': ["#.#", "#.#", "###", "#.#", "#.#"],
    'I': ["###", ".#.", ".#.", ".#.", "###"],
    'F': ["###", "#..", "##.", "#..", "#.."],
    'T': ["###", ".#.", ".#.", ".#.", ".#."],
    'A': [".#.", "#.#", "###", "#.#", "#.#"],
    'D': ["##.", "#.#", "#.#", "#.#", "##."],
    'P': ["##.", "#.#", "##.", "#..", "#.."],
    'C': [".##", "#..", "#..", "#..", ".##"],
    'E': ["###", "#..", "##.", "#..", "###"],
    'W': ["#...#", "#...#", "#.#.#", "#.#.#", ".#.#."],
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


def wheel_mouse():
    img = Image.new('RGBA', (9, 10), _)
    col = {'O': O, 'w': W, 's': S, 'S': S, 'A': A, 'H': H}
    for y, row in enumerate(WHEEL_MOUSE):
        for x, ch in enumerate(row):
            if ch != '.':
                img.putpixel((x, y), col[ch])
    return img


def shift_key():
    return keycap("SHIFT")


def keycap(word):
    """글자를 새긴 키보드 키 (높이 10, 아래 한 줄은 옆면)."""
    tw = sum(len(LETTERS[ch][0]) + 1 for ch in word) - 1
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
    for ch in word:
        for yy, row in enumerate(LETTERS[ch]):
            for xx, p in enumerate(row):
                if p == '#':
                    img.putpixel((x0 + xx, 2 + yy), O)
        x0 += len(LETTERS[ch][0]) + 1
    return img


def chip():
    img = Image.new('RGBA', (10, 10), _)
    for y, row in enumerate(CHIP):
        for x, ch in enumerate(row):
            if ch != '.':
                img.putpixel((x, y + 1), CHIP_COL[ch])   # 9줄짜리라 한 칸 내려 마우스 아이콘과 아래를 맞춘다
    return img


def note_icon(name):
    img = Image.new('RGBA', (10, 10), _)
    for y, row in enumerate(NOTE_ICONS[name]):
        for x, ch in enumerate(row):
            if ch != '.':
                img.putpixel((x, y), NOTE_COL[ch])
    return img


def volume_icon(name):
    img = Image.new('RGBA', (11, 10), _)
    for y, row in enumerate(VOLUME_ICONS[name]):
        for x, ch in enumerate(row):
            if ch != '.':
                img.putpixel((x, y), VOLUME_COL[ch])
    return img


NAME_ICONS = {
    # 왼쪽이 뾰족한 이름표: 끈 구멍 + 무지개빛으로 물든 이름 두 줄
    'name_tag': [
        "...........",
        "...wwwwwwww",
        "..wwwwwwwww",
        ".wwwpprgaaw",
        "ww.wwwwwwww",
        ".wwwpprgaww",
        "..wwwwwwwww",
        "...ssssssss",
        "...........",
        "...........",
    ],
}
NAME_COL = {
    'w': (0xE6, 0xEA, 0xF0, 255), 's': (0xA8, 0xB0, 0xBE, 255),
    'p': (0xFF, 0x6F, 0xA8, 255), 'r': (0xFF, 0x9F, 0x5A, 255), 'g': (0xFF, 0xD0, 0x40, 255), 'a': (0x5F, 0xD0, 0xE8, 255),
}


def name_icon(name):
    img = Image.new('RGBA', (11, 10), _)
    for y, row in enumerate(NAME_ICONS[name]):
        for x, ch in enumerate(row):
            if ch != '.':
                img.putpixel((x, y), NAME_COL[ch])
    return img


MENU_ICONS = {
    # 줄무늬 막대를 연 촬영 슬레이트 + 재생 세모
    'clapper': [
        ".......rrww",
        "...rrwwrrw.",
        "rwwrrww....",
        "rrwwrrwwrrw",
        "bbbbpbbbbbb",
        "bbbbpphbbbb",
        "bbbbpppbbbb",
        "bbbbppbbbbb",
        "ddddpdddddd",
        "...........",
    ],
    # 톱니가 달린 시계: 카운트다운 + 설정
    'gear_clock': [
        "....ggg....",
        "..g.ggg.g..",
        "..ggwwwgg..",
        "...wwkww...",
        ".ggwwkwwgg.",
        ".ggwwkkwgg.",
        "...wwwww...",
        "..oowwwoo..",
        "..o.ooo.o..",
        "....ooo....",
    ],
    # 비스듬한 스패너
    'wrench': [
        "......ll...",
        ".....ll....",
        ".....ll..l.",
        ".....lllll.",
        "....lllll..",
        "...lll.....",
        "..lll......",
        ".lsl.......",
        ".ss........",
        "...........",
    ],
    # 거품이 넘치는 맥주잔
    'beer': [
        "..ww.ww....",
        ".wwwwwww...",
        ".wwwwwwwoo.",
        ".gwghgwg.o.",
        ".gghgggg.o.",
        ".gghgggg.o.",
        ".gghggggoo.",
        ".gggggog...",
        ".ooooooo...",
        "...........",
    ],
}
MENU_COL = {
    'r': (0xE8, 0x4B, 0x4B, 255), 'w': (0xF4, 0xF6, 0xFA, 255), 'b': (0x4A, 0x6F, 0xB8, 255), 'd': (0x35, 0x52, 0x8E, 255),
    'p': (0xFF, 0xD8, 0x4A, 255), 'h': (0xFF, 0xF2, 0xB8, 255),
    'l': (0xD2, 0xDA, 0xE6, 255), 's': (0x9A, 0xA6, 0xB8, 255),
    'g': (0xFF, 0xC4, 0x3C, 255), 'o': (0xD8, 0x8E, 0x1E, 255), 'k': (0xC8, 0x32, 0x3C, 255),
}


def menu_icon(name):
    img = Image.new('RGBA', (11, 10), _)
    for y, row in enumerate(MENU_ICONS[name]):
        for x, ch in enumerate(row):
            if ch != '.':
                img.putpixel((x, y), MENU_COL[ch])
    return img


def people_icon(name):
    img = Image.new('RGBA', (11, 10), _)
    for y, row in enumerate(PEOPLE_ICONS[name]):
        for x, ch in enumerate(row):
            if ch != '.':
                img.putpixel((x, y), PEOPLE_COL[ch])
    return img


def death_icon():
    img = Image.new('RGBA', (11, 10), _)
    for y, row in enumerate(DEATH_ICON):
        for x, ch in enumerate(row):
            if ch != '.':
                img.putpixel((x, y), DEATH_COL[ch])
    return img


def main():
    os.makedirs(TEX, exist_ok=True)
    m = Image.new('RGBA', (18, 10), _)
    m.paste(mouse('left'), (0, 0))
    m.paste(mouse('right'), (9, 0))
    m.save(os.path.join(TEX, 'keys_mouse.png'))
    s = shift_key()
    s.save(os.path.join(TEX, 'keys_shift.png'))
    c = chip()
    c.save(os.path.join(TEX, 'keys_chip.png'))
    wheel_mouse().save(os.path.join(TEX, 'keys_wheel.png'))
    wasd = keycap("WASD")
    wasd.save(os.path.join(TEX, 'keys_wasd.png'))
    space = keycap("SPACE")
    space.save(os.path.join(TEX, 'keys_space.png'))
    notes = [note_icon(n) for n in NOTE_ICONS]
    n = Image.new('RGBA', (30, 10), _)
    for i, g in enumerate(notes):
        n.paste(g, (i * 10, 0))
    n.save(os.path.join(TEX, 'keys_notes.png'))
    vols = [volume_icon(n) for n in VOLUME_ICONS]
    v = Image.new('RGBA', (11 * len(vols), 10), _)
    for i, g in enumerate(vols):
        v.paste(g, (i * 11, 0))
    v.save(os.path.join(TEX, 'keys_volume.png'))
    people = [people_icon(n) for n in PEOPLE_ICONS]
    pp = Image.new('RGBA', (11 * len(people), 10), _)
    for i, g in enumerate(people):
        pp.paste(g, (i * 11, 0))
    pp.save(os.path.join(TEX, 'keys_people.png'))
    tag = name_icon('name_tag')
    tag.save(os.path.join(TEX, 'keys_name.png'))
    menu = [menu_icon(n) for n in MENU_ICONS]
    mm = Image.new('RGBA', (11 * len(menu), 10), _)
    for i, g in enumerate(menu):
        mm.paste(g, (i * 11, 0))
    mm.save(os.path.join(TEX, 'keys_menu.png'))
    death = death_icon()
    death.save(os.path.join(TEX, 'keys_death.png'))
    font = {"providers": [
        {"type": "bitmap", "file": "newyearcountdown:font/keys_mouse.png", "ascent": 8, "height": 10, "chars": ["\ue9a0\ue9a1"]},
        {"type": "bitmap", "file": "newyearcountdown:font/keys_shift.png", "ascent": 8, "height": 10, "chars": ["\ue9a2"]},
        {"type": "bitmap", "file": "newyearcountdown:font/keys_chip.png", "ascent": 8, "height": 10, "chars": ["\ue9a3"]},
        {"type": "bitmap", "file": "newyearcountdown:font/keys_wheel.png", "ascent": 8, "height": 10, "chars": ["\ue9a4"]},
        {"type": "bitmap", "file": "newyearcountdown:font/keys_wasd.png", "ascent": 8, "height": 10, "chars": ["\ue9a5"]},
        {"type": "bitmap", "file": "newyearcountdown:font/keys_space.png", "ascent": 8, "height": 10, "chars": ["\ue9a6"]},
        {"type": "bitmap", "file": "newyearcountdown:font/keys_notes.png", "ascent": 8, "height": 10, "chars": ["\ue9a7\ue9a8\ue9a9"]},
        {"type": "bitmap", "file": "newyearcountdown:font/keys_volume.png", "ascent": 8, "height": 10, "chars": ["\ue9aa\ue9ab"]},
        {"type": "bitmap", "file": "newyearcountdown:font/keys_people.png", "ascent": 8, "height": 10, "chars": ["\ue9ac\ue9ad"]},
        {"type": "bitmap", "file": "newyearcountdown:font/keys_name.png", "ascent": 8, "height": 10, "chars": ["\ue9ae"]},
        {"type": "bitmap", "file": "newyearcountdown:font/keys_menu.png", "ascent": 8, "height": 10, "chars": ["\ue9af\ue9b0\ue9b1\ue9b2"]},
        {"type": "bitmap", "file": "newyearcountdown:font/keys_death.png", "ascent": 8, "height": 10, "chars": ["\ue9b3"]},
    ]}
    fdir = os.path.join(RES, 'minecraft', 'font')
    os.makedirs(fdir, exist_ok=True)
    with open(os.path.join(fdir, 'default.json'), 'w', encoding='utf-8') as f:
        f.write(json.dumps(font, indent=2) + '\n')
    if len(sys.argv) < 2:
        print('ok', s.size)
        return
    # 미리보기 (8배)
    row = [mouse('left'), mouse('right'), wheel_mouse(), s, c, wasd, space] + notes + vols + people + [tag] + menu + [death]
    prev = Image.new('RGBA', (sum(g.width + 4 for g in row) + 2, 14), (60, 64, 72, 255))
    x = 3
    for g in row:
        prev.alpha_composite(g, (x, 2))
        x += g.width + 4
    prev.resize((prev.width * 8, prev.height * 8), Image.NEAREST).save(sys.argv[1])
    print('ok', s.size)


if __name__ == '__main__':
    main()
