"""Minecraft-item-style 16x16 anju icons. Renders a preview sheet and prints Java string arrays."""
import sys
from PIL import Image

ICONS = {}

# 후라이드 치킨: 바삭한 닭다리 (뼈는 왼쪽 아래)
ICONS['chicken'] = ({
    'D': 0x6b3a12, 'B': 0x9c5a1c, 'O': 0xc47a2c, 'Y': 0xe3a446, 'L': 0xf6d27e,
    'w': 0xf7f0de, 'g': 0xd4c8aa, 'k': 0x8d8070,
}, [
    "................",
    "........DDDD....",
    "......DDOYYOD...",
    ".....DOYLLYYOD..",
    "....DOYLYYOYOD..",
    "....DOYYYOYYOBD.",
    "...DBOYOYYYOYBD.",
    "...DBOYYYOYYOBD.",
    "...DBBOOYOOOBD..",
    "....DBBOOOOBBD..",
    "...kgDDBBBBDD...",
    "..kgwgkDDDD.....",
    ".kgwwgk.........",
    "kgwwgk..........",
    "kggkk...........",
    ".kk.............",
])

# 계란말이: 썬 계란말이 두 조각 (단면에 소용돌이, 파 송송)
ICONS['eggroll'] = ({
    'D': 0x9a6f14, 'B': 0xc99a22, 'Y': 0xf0cc44, 'L': 0xfae79a, 'W': 0xfff6d0,
    'g': 0x4f9a3a, 'G': 0x2f6e2a,
}, [
    "................",
    "................",
    "...DDDDDD.......",
    "..DLLLLLYD......",
    ".DLWYYYYLYD.....",
    ".DLYBBBBYLD.....",
    ".DLYBgLBYLDDDDD.",
    ".DLYBLLBYLDLLLYD",
    ".DLYBBBBYDLWYYLD",
    ".DLYYYgYLDLYBBYD",
    ".DYLLLLLYDLYBGBD",
    "..DYYYYYDDLYBBYD",
    "...DDDDDD.DYYgYD",
    "..........DYYYYD",
    "...........DDDD.",
    "................",
])

# 땅콩: 껍질째 땅콩 세 알
ICONS['peanuts'] = ({
    'D': 0x6e4a22, 'B': 0xa7793f, 'T': 0xc99a5e, 'L': 0xe4bf84, 'W': 0xf2d9a8,
}, [
    "................",
    "...DDDD.........",
    "..DLWLTD........",
    "..DLTBTD..DDDD..",
    "..DTTTBD.DLWLTD.",
    "...DTBD..DLTBTD.",
    "...DLTD..DTTTBD.",
    "..DLTTBD..DTBD..",
    "..DTBTBD..DLTD..",
    "..DTTTBD.DLTTBD.",
    "...DBBD..DTBTBD.",
    "....DD...DTTTBD.",
    "..........DBBD..",
    "...........DD...",
    "................",
    "................",
])

# 감자튀김: 빨간 종이 상자에 감자튀김
ICONS['fries'] = ({
    'f': 0xc9952a, 'F': 0xf2c94c, 'L': 0xfbe38a,
    'r': 0x8e2219, 'R': 0xc0392b, 'P': 0xe0574a, 'w': 0xf4e7d0,
}, [
    "....f..f...f....",
    "...fLf.Lf.fLf...",
    "...fLffLffLFf...",
    "..fLFfLFffLFff..",
    "..fLFfLFfLFFLf..",
    "..fLFfLFfLFFLf..",
    ".rRPPfLFfLFfRRr.",
    ".rRPPPPPPPPPRRr.",
    ".rRPPRRRRRRPRRr.",
    "..rRPRwwwwRPRr..",
    "..rRPRwRRwRPRr..",
    "..rRPRwwwwRPRr..",
    "..rRPRRRRRRPRr..",
    "...rRPPPPPPRr...",
    "...rRRRRRRRRr...",
    "....rrrrrrrr....",
])

# 노가리: 말린 명태 한 마리 (머리는 오른쪽)
ICONS['nogari'] = ({
    'D': 0x6e5a3e, 'B': 0xa88c64, 'T': 0xc9b089, 'L': 0xe4d3b2, 'W': 0xf2e8d2, 'k': 0x2a2018,
}, [
    "................",
    "................",
    "................",
    "DD..............",
    "DBD....DDDDDD...",
    ".DBD.DDLWWWWLDD.",
    ".DBTDLWLLLLLLWLD",
    "..DBTLLTLTLTLLkD",
    "..DBTTTLTLTLTLLD",
    ".DBTDTTTTTTTTTD.",
    ".DBD.DDTBBBBTD..",
    "DBD....DDDDDD...",
    "DD..............",
    "................",
    "................",
    "................",
])

# 파전: 노릇한 동그란 전에 파와 고추
ICONS['pajeon'] = ({
    'D': 0x7c5220, 'B': 0xb07a30, 'Y': 0xe0b05a, 'L': 0xf0cd80, 'W': 0xf8e2a8,
    'g': 0x4f9a3a, 'G': 0x2f6e2a, 'r': 0xc0392b,
}, [
    "................",
    "................",
    ".....DDDDDD.....",
    "...DDLWWLLYDD...",
    "..DLWLgGYYrYBD..",
    ".DLWLLYgGLYYYBD.",
    ".DLLYrYYgGYLYBD.",
    "DLWYYYLYYYgGYYBD",
    "DLYgGYYYrLYYYYBD",
    "DLYYgGLYYYYgGYBD",
    ".DYYYYgGYLYYgGD.",
    ".DBYrYYYYYYYYBD.",
    "..DBBYYYgGYBBD..",
    "...DDBBBBBBDD...",
    ".....DDDDDD.....",
    "................",
])

# 떡볶이: 하얀 접시에 빨간 양념과 떡
ICONS['tteokbokki'] = ({
    'D': 0x8e1f12, 'R': 0xc8321e, 'P': 0xe2553a, 'L': 0xf07a5a,
    'w': 0xe9ddc8, 'W': 0xfbf5ea, 's': 0xc9b8a0, 'p': 0x9a948c, 'q': 0xc7c2ba,
}, [
    "................",
    "................",
    "................",
    "....DDDDDDDD....",
    "...DRWWWWWsRD...",
    "..DRPwwwwwsRRD..",
    "..DRRRRRRRRRPRD.",
    ".DRWWWWsRWWWWsD.",
    ".DRPwwwsRPwwwsRD",
    ".DRRRRLRRRRRRRD.",
    "..DRLWWWWWsRPD..",
    "..pDRwwwwwsRDp..",
    "pqqqDDDDDDDDqqqp",
    ".pqWWWWWWWWWWqp.",
    "..ppqqqqqqqqpp..",
    "....pppppppp....",
])

# 치즈 플래터: 구멍 난 치즈 한 조각
ICONS['cheese'] = ({
    'D': 0xa37a1a, 'B': 0xd6a52a, 'Y': 0xf7cf4a, 'L': 0xfde59a, 'h': 0xc9951f,
}, [
    "................",
    "................",
    "............DD..",
    "..........DDLD..",
    "........DDLLYD..",
    "......DDLLYYYD..",
    "....DDLLYYYhYD..",
    "..DDLLYYhYYYYD..",
    ".DLLLYYYYYYYBD..",
    ".DBYYYYYYYhYBD..",
    ".DBYhhYYYYYYBD..",
    ".DBYhYYYYhhYBD..",
    ".DBYYYYYYYhYBD..",
    ".DBBBBBBBBBBBD..",
    ".DDDDDDDDDDDDD..",
    "................",
])

# 과일 한 접시: 사과, 포도, 오렌지 조각
ICONS['fruit'] = ({
    'r': 0x8e1f1a, 'R': 0xc8302a, 'P': 0xec6a5a, 'b': 0x5a3a1a, 'l': 0x4f9a3a,
    'v': 0x3e1f4e, 'V': 0x6e3a8a, 'U': 0x9a68b8,
    'o': 0xb8661a, 'O': 0xf0922e, 'Q': 0xfcc06a, 'w': 0xfff0d0,
}, [
    "................",
    "......b.l.......",
    ".....rbll.......",
    "...rrRbRrr......",
    "..rRPPRRRRr.....",
    "..rRPRRRRRr..v..",
    "..rRRRRRRRr.vVv.",
    "..rRRRRRRRrvVUVv",
    "...rRRRRRr.vVVvU",
    "....rrrrr.vUVvVv",
    "...ooooooovVUVv.",
    "..oOQQQQQOovVv..",
    ".oOQwQwQwQOo.v..",
    ".oOQQwQwQQOo....",
    "..oOOOOOOOo.....",
    "...ooooooo......",
])

# 어묵탕: 나무 그릇 국물에 꼬치 어묵
ICONS['odeng'] = ({
    'k': 0x8a6a3a, 'K': 0xc9a46a, 'D': 0x8a5a26, 'B': 0xc48a4a, 'T': 0xdcaa6c, 'L': 0xf0cf98,
    'b': 0x4e3420, 'n': 0x6e4a2c, 'N': 0x8e643c, 'y': 0xd8b46a, 'Y': 0xecd08e,
}, [
    "..........kK....",
    ".........kK.....",
    "....DDDDDDDDD...",
    "...DLLLLLTTTBD..",
    "....DDDTkKBBDD..",
    "...DDDDDDDDDD...",
    "..DLLLLLTTTBD...",
    "...DDDTkKBBDD...",
    "..DDDDDDDDDD....",
    ".DLLLLLTTTBD....",
    "..DDDTkKBBDD....",
    "bbbbbbbbbbbbbbbb",
    "bNYYYYYYYYYYYYNb",
    ".bnNyYyYyYyYNnb.",
    "..bnnnnnnnnnnb..",
    "...bbbbbbbbbb...",
])

# 꼬치 모둠: 양념 구이 꼬치 둘 (고기와 파)
ICONS['yakitori'] = ({
    'k': 0x9a7a4a, 'K': 0xd8c094, 'd': 0x4a220c, 'D': 0x6e3414, 'M': 0x9a4c20, 'H': 0xd6904a,
    'g': 0x3e7a2e, 'G': 0x6aa84f, 'E': 0xb8dc8a,
}, [
    "............dd..",
    "...........dMHd.",
    "..........dMHMd.",
    "...........dMd..",
    ".........gGEg...",
    "........gGEg....",
    ".......dMHd.....",
    "......dMHMd.dd..",
    ".......dMdkdMHd.",
    "......kKk.dMHMd.",
    ".....kKk...dMd..",
    "....kKk...gGEg..",
    "...kKk...gGEg...",
    "..kKk...dMHd....",
    ".kKk...dMHMd....",
    "kKk.....dMd.....",
])

# 컵라면: 뚜껑을 반쯤 연 컵에 꼬불 면, 김
ICONS['cupramen'] = ({
    's': 0xe8e6e0, 'S': 0xffffff, 'r': 0x8e2219, 'R': 0xc0392b, 'P': 0xe0574a,
    'w': 0xc9c2b4, 'W': 0xf0ece4, 'n': 0xc9a24a, 'N': 0xf2d27a, 'L': 0xfbe7a8,
    'l': 0x9a948c, 'f': 0xd6d2c8,
}, [
    "....s....s......",
    ".....s..s..s....",
    "....s..s..s.....",
    "........ll......",
    "..lllllllfl.....",
    "..lNLNnNLNfl....",
    "..lLNnLNnNNfl...",
    "..wWWWWWWWWWw...",
    "..wRPPPPPPPRw...",
    "...wRPRRRPRw....",
    "...wRRWWWRRw....",
    "...wRRWRWRRw....",
    "...wWWWWWWWw....",
    "....wWWWWWw.....",
    "....wwwwwww.....",
    "................",
])

# 두부김치: 하얀 두부 세 쪽과 빨간 볶음김치
ICONS['dubu'] = ({
    'a': 0xa9a08a, 'A': 0xd9d2bf, 'T': 0xf6f2e6, 'W': 0xffffff,
    'D': 0x8e1f12, 'R': 0xc8321e, 'P': 0xe86a4a, 'g': 0x3e7a2e,
    'p': 0x9a948c, 'q': 0xc7c2ba,
}, [
    "................",
    "................",
    ".....DDDD.......",
    "...DDRPRRDD.....",
    "..DRPRRgRPRD....",
    "..DRRPRRRPRD....",
    "...DDRRDRRD.....",
    ".aaaa.aaaa.aaaa.",
    "aWTTAaWTTAaWTTAa",
    "aTTTAaTTTAaTTTAa",
    "aTTTAaTTTAaTTTAa",
    "aAAAAaAAAAaAAAAa",
    ".aaaa.aaaa.aaaa.",
    "pqqqqqqqqqqqqqqp",
    ".ppppppppppppp..",
    "................",
])

# 나초: 삼각 칩 셋과 살사
ICONS['nachos'] = ({
    'D': 0x8e5a1a, 'B': 0xc9852a, 'Y': 0xf0b13a, 'L': 0xf8d06a, 'W': 0xfce6a0,
    'r': 0x8e1f12, 'R': 0xc0392b, 'P': 0xe8654a, 'g': 0x4f9a3a,
}, [
    "................",
    "......D.........",
    ".....DWD........",
    ".....DLLD.......",
    "....DLYYD.......",
    "....DLYBYD..D...",
    "...DLYYYYD.DWD..",
    "...DLYBYYYDDLLD.",
    "..DLYYYYYBDLYYD.",
    "..DDDDDDDDDLYYYD",
    ".DD.rrrrr.DLYBYD",
    "DWDrRPRgRrDDDDDD",
    "DLLDrRRRRr......",
    "DLYYDrrrr.......",
    "DDDDD...........",
    "................",
])

ORDER = ['chicken', 'eggroll', 'peanuts', 'fries', 'nogari', 'pajeon', 'tteokbokki', 'cheese',
         'fruit', 'odeng', 'yakitori', 'cupramen', 'dubu', 'nachos']


def check():
    ok = True
    for name in ORDER:
        pal, rows = ICONS[name]
        if len(rows) != 16:
            print(name, 'rows', len(rows)); ok = False
        for i, r in enumerate(rows):
            if len(r) != 16:
                print(name, 'row', i, 'len', len(r), repr(r)); ok = False
            for ch in r:
                if ch != '.' and ch not in pal:
                    print(name, 'row', i, 'unknown', ch); ok = False
    return ok


def sheet(path, scale=10):
    cols = 7
    W = cols * (16 * scale + 20) + 20
    H = 2 * (16 * scale + 20) + 20
    img = Image.new('RGB', (W, H), (0xf4, 0xe7, 0xd0))
    for i, name in enumerate(ORDER):
        pal, rows = ICONS[name]
        ox = 20 + (i % cols) * (16 * scale + 20)
        oy = 20 + (i // cols) * (16 * scale + 20)
        for y, r in enumerate(rows):
            for x, ch in enumerate(r):
                if ch == '.':
                    continue
                c = pal[ch]
                rgb = (c >> 16 & 255, c >> 8 & 255, c & 255)
                for yy in range(scale):
                    for xx in range(scale):
                        img.putpixel((ox + x * scale + xx, oy + y * scale + yy), rgb)
    img.save(path)


def java():
    out = []
    for name in ORDER:
        pal, rows = ICONS[name]
        p = ', '.join(f"'{k}', 0x{v:06x}" for k, v in pal.items())
        r = ', '.join(f'"{x}"' for x in rows)
        out.append(f'            Map.entry("{name}", icon(new Object[]{{{p}}},\n                    {r})),')
    return '\n'.join(out)


if __name__ == '__main__':
    if not check():
        sys.exit(1)
    sheet(sys.argv[1])
    if len(sys.argv) > 2:
        open(sys.argv[2], 'w', encoding='utf-8').write(java())
    print('ok')
