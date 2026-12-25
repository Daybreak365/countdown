"""겨울 축제 장식, 시계탑·창·문, 카지노 천장과 조각, 유리 천장·드레이프. 큰 것은 블록 엔티티 설정대로 클라이언트가 그린다."""
import copy
import math
import random

import numpy as np

import blocks
from blocks import B, F, Block, field
from blocks_arch import LIT, steps
from mesh import Mesh, rot
from tiles import And, Not, Or, at, border

GROUP = [field("Group", "string", "", max=24), field("Order", "int", 0, min=0, max=127)]
LEVEL = {"min": 0, "max": 15}
METALS = ["brass", "gold", "copper", "oxidized", "black", "silver"]


def sign(id, ko, en, tab, light=None, place="wall", mounts=None, fill=False, turn=False, **kw):
    """블록 엔티티 설정으로 그리는 장식. light = 기본 밝기 (없으면 빛나지 않는다)."""
    props, d = {"facing": F}, {"facing": "north"}
    if mounts: props["mount"], d["mount"], place = mounts, mounts[0], "mount"
    if turn: props["turn"], d["turn"] = {"min": 0, "max": 3}, "0"
    if fill: props["piece"], d["piece"] = ["main", "fill"], "main"
    if light is not None: props["light"], d["light"], kw["light_prop"] = dict(LEVEL), str(light), "light"
    kw.setdefault("collision", "none")
    return Block(id, ko, en, tab, kind="sign", place=place, props={**props, **kw.pop("props", {})}, defaults={**d, **kw.pop("defaults", {})}, be_when="piece=main" if fill else None, **kw)


THIN = [dict(boxes=[[1, 1, 14, 15, 15, 16]])]

# ==================================================================== 시계탑

sign("tower_clock", "대형 아날로그 시계판", "Tower Clock", "decor_arch", light=12, sound="metal", map="gold", particle="mat/brass", shapes=THIN,
     tip=["벽에 붙이면 그 칸을 가운데로 둥근 시계판이 걸립니다. 카운트다운과 같은 현실 시각을 가리킵니다", "목표 시각이 가까워지면 테두리와 눈금이 차례로 빛납니다"],
     note="시각은 클라이언트가 카운트다운의 now()·zone()·targetMs() 로 계산하므로 저장하거나 전송하지 않는다. 지름 11 이면 13칸 폭 벽에서 좌우로 한 칸씩 남는다. 짝수 지름은 칸 가운데에 걸친다.",
     data=[field("Size", "int", 11, min=3, max=15), field("Style", "enum", "classic", values=["classic", "arabic", "modern_dial", "astro"]), field("Frame", "enum", "brass", values=METALS), field("Rings", "int", 3, min=1, max=3), field("Depth", "int", 8, min=2, max=24),
           field("FaceColor", "color", "#f4ead2"), field("NumeralColor", "color", "#2a2018"), field("TickColor", "color", "#4a3a24"), field("HandColor", "color", "#1c1814"), field("SecondColor", "color", "#b3202c"),
           field("Backlight", "int", 70, min=0, max=100), field("BackColor", "color", "#ffdf9e"), field("Second", "bool", True), field("Smooth", "bool", False), field("Event", "bool", True)] + GROUP)

# ==================================================================== 아치 창과 문

sign("arched_window", "아치형 창문", "Arched Window", "decor_arch", light=0, place="floor", fill=True, sound="glass", map="none", particle="mat/walnut", collision="same",
     shapes=[dict(boxes=[[0, 0, 6, 16, 16, 10]])], items=[{}],
     tip=["창이 들어갈 구멍의 맨 아래 가운데 칸에 놓습니다. 폭·높이를 정하면 빈칸이 유리로 채워집니다"],
     note="Width×Height 칸의 빈자리에 piece=fill 칸이 저절로 놓여 통과를 막는다 (보이지 않고 블록 엔티티 없음). 크기를 줄이거나 창을 없애면 함께 사라진다. 짝수 폭은 오른쪽(마주 볼 때)으로 반 칸 치우친다.",
     data=[field("Width", "int", 3, min=1, max=9), field("Height", "int", 5, min=1, max=12), field("Arch", "enum", "round", values=["round", "gothic", "segmental"]), field("Frame", "enum", "walnut", values=["walnut", "limestone", "marble", "brass", "black"]),
           field("Glass", "enum", "clear", values=["clear", "frosted", "amber", "blue", "red", "green", "stained"]), field("Lattice", "enum", "grid", values=["none", "cross", "grid", "diamond"]), field("Count", "int", 1, min=1, max=7), field("Sill", "bool", True),
           field("Hood", "bool", True), field("Glow", "int", 0, min=0, max=100), field("GlowColor", "color", "#ffd694")] + GROUP)

sign("arched_doorway", "아치형 문틀", "Arched Doorway", "decor_arch", light=0, place="floor", sound="stone", map="white", particle="wall/limestone", shapes=[dict(boxes=[[0, 0, 4, 16, 1, 12]])],
     tip=["통로 바닥의 가운데 칸에 놓습니다. 폭과 높이는 실제로 지나갈 수 있는 크기입니다"],
     note="Width×Height 는 비워 둔 통로의 크기이고 문틀은 그 바깥 벽면에 그려진다. 통로 안에는 충돌이 없다. Depth 는 벽 두께(칸), Band 는 틀의 폭(1/16칸).",
     data=[field("Width", "int", 5, min=3, max=11), field("Height", "int", 6, min=3, max=14), field("Arch", "enum", "round", values=["round", "gothic", "lintel"]), field("Material", "enum", "limestone", values=["limestone", "marble", "brick", "walnut", "black_stone"]),
           field("Depth", "int", 1, min=1, max=3), field("Band", "int", 14, min=6, max=24), field("Keystone", "bool", True), field("Gold", "bool", True), field("Lit", "bool", False), field("GlowColor", "color", "#ffd694")] + GROUP)

sign("roof_spire", "지붕 첨탑 장식", "Roof Spire", "decor_arch", light=0, place="floor", sound="metal", map="gold", particle="mat/gold", shapes=[dict(boxes=[[5, 0, 5, 11, 16, 11]])],
     tip=["용마루나 탑 꼭대기에 놓습니다"], note="놓은 칸의 바닥에서 위로 Height 칸. 가늘어서 충돌이 없다.",
     data=[field("Style", "enum", "spire", values=["spire", "orbs", "spear", "vane", "star"]), field("Metal", "enum", "gold", values=METALS), field("Height", "int", 3, min=1, max=12), field("Thick", "int", 3, min=1, max=5), field("Turn", "int", 0, min=0, max=15), field("Glow", "int", 0, min=0, max=100), field("GlowColor", "color", "#ffd694")] + GROUP)

# ==================================================================== 겨울 축제

FINISH = field("Finish", "enum", "gold", values=["gold", "silver", "white", "custom"])
sign("tree_topper", "대형 트리 별", "Tree Topper Star", "decor_christmas", light=14, place="floor", sound="metal", map="gold", particle="mat/gold", shapes=[dict(boxes=[[4, 0, 4, 12, 16, 12]])],
     tip=["트리 꼭대기 바로 위 칸에 놓습니다. 어느 쪽에서 봐도 두께가 있는 별입니다"], note="별의 아래 끝이 놓은 칸 바닥에 닿고 위로 Size 칸. Turn 은 22.5°씩.",
     data=[field("Size", "int", 3, min=1, max=7), field("Style", "enum", "star5", values=["star5", "star6", "star8", "bethlehem"]), FINISH, field("Color", "color", "#ffcf5a", when="Finish=custom"), field("Turn", "int", 0, min=0, max=15),
           field("Mode", "enum", "breathe", values=["steady", "breathe", "twinkle"]), field("Speed", "int", 2, min=1, max=7), field("Bright", "int", 80, min=0, max=100), field("Particles", "bool", True)] + GROUP)

sign("curtain_lights", "커튼 LED", "Curtain Lights", "decor_christmas", light=9, mounts=["ceiling", "wall"], sound="glass", map="none", particle="mat/white", shapes=[dict(when={"mount": "wall"}, boxes=[[0, 11, 13, 16, 16, 16]]), dict(boxes=[[0, 13, 6, 16, 16, 10]])],
     tip=["위쪽 전선에서 전구 줄이 여러 가닥 내려옵니다. 폭만큼 띄워 놓으면 옆 장식과 간격이 그대로 이어집니다"], note="놓은 칸을 가운데로 가로 Width 칸, 아래로 Length 칸. 줄은 폭을 고르게 나눈 칸의 가운데에 달려 같은 간격의 이웃과 겹치지 않는다.",
     data=[field("Width", "int", 5, min=1, max=16), field("Length", "int", 4, min=1, max=14), field("Spacing", "int", 8, min=4, max=32), field("Irregular", "bool", True), field("Wire", "enum", "black", values=["black", "white", "green", "gold"]),
           field("Tint", "enum", "warm", values=["warm", "gold", "blue", "rainbow", "custom"]), field("Color", "color", "#ffd694", when="Tint=custom"), field("Mode", "enum", "twinkle", values=["steady", "twinkle", "flow", "snowfall", "wave"]), field("Speed", "int", 3, min=1, max=7), field("Bright", "int", 70, min=0, max=100)] + GROUP)

sign("snowflake_light", "대형 눈꽃 조명", "Snowflake Light", "decor_christmas", light=12, mounts=["wall", "ceiling"], sound="glass", map="white", particle="mat/white", shapes=[dict(when={"mount": "wall"}, boxes=[[1, 1, 13, 15, 15, 16]]), dict(boxes=[[1, 1, 6, 15, 16, 10]])],
     tip=["벽에 붙이거나 천장에서 내려 답니다. 앞뒤가 똑같습니다"],
     data=[field("Size", "int", 3, min=1, max=7), field("Design", "enum", "classic_flake", values=["classic_flake", "fern", "crystal_flake", "lace", "arrow", "bloom"]), field("Color", "color", "#cfe8ff"), field("Mode", "enum", "twinkle", values=["steady", "breathe", "twinkle"]), field("Speed", "int", 2, min=1, max=7),
           field("Spin", "int", 0, min=0, max=5), field("Bright", "int", 70, min=0, max=100), field("Drop", "int", 8, min=0, max=80, when="mount=ceiling")] + GROUP)

sign("giant_bow", "대형 리본", "Giant Bow", "decor_christmas", sound="wool", map="red", particle="mat/satin_red", shapes=[dict(boxes=[[1, 1, 11, 15, 15, 16]])],
     tip=["벽이나 기둥에 붙입니다"], note="매듭이 놓은 칸의 가운데. 고리는 좌우로 Size 칸, 늘어진 천은 아래로 Size 칸쯤.",
     data=[field("Size", "int", 3, min=1, max=7), field("Hue", "enum", "red", values=["red", "burgundy", "green", "gold", "white"]), field("Fabric", "enum", "satin", values=["velvet", "satin"]), field("Trim", "bool", True), field("Bell", "bool", True)])

sign("fountain", "겨울 분수", "Winter Fountain", "decor_outdoor", light=8, place="floor", fill=True, sound="stone", map="white", particle="wall/white_marble", collision="same", shapes=[dict(when={"piece": "main"}, boxes=[[0, 0, 0, 16, 16, 16]]), dict(boxes=[[0, 0, 0, 16, 11, 16]])], items=[{}],
     tip=["가운데 칸에 놓습니다. 물 블록은 쓰지 않습니다"], note="지름 Size 칸의 둥근 수반이 놓은 칸 둘레의 빈칸에 piece=fill (높이 11/16) 로 채워진다. 물줄기는 모형이고 물 블록·흐름은 바꾸지 않는다.",
     data=[field("Style", "enum", "round_basin", values=["round_basin", "two_tier", "three_tier", "vertical_jet", "parabola"]), field("Size", "int", 7, min=3, max=11), field("Jet", "int", 4, min=1, max=10), field("Flow", "int", 3, min=0, max=5), field("Material", "enum", "marble", values=["marble", "limestone", "brass"]),
           field("Frozen", "bool", False), field("Glow", "int", 60, min=0, max=100), field("GlowColor", "color", "#9fd4ff"), field("Particles", "bool", True)] + GROUP)

sign("searchlight", "회전 서치라이트", "Searchlight", "decor_outdoor", light=6, place="floor", sound="metal", map="metal", particle="mat/black_iron", collision="same", shapes=[dict(boxes=[[2, 0, 2, 14, 16, 14]])],
     tip=["광선은 지붕이나 벽에 막히고, 불꽃놀이가 터지는 동안에는 옅어집니다"], note="Yaw 는 북쪽에서 시계 방향, Tilt 는 수평에서 위로. 빛줄기는 그림일 뿐 월드에 광원을 놓지 않는다.",
     data=[field("Yaw", "int", 0, min=0, max=359), field("Tilt", "int", 60, min=0, max=90), field("Motion", "enum", "sweep", values=["fixed", "sweep", "rotate", "cross"]), field("Range", "int", 50, min=5, max=180), field("Speed", "int", 2, min=1, max=7), field("Phase", "int", 0, min=0, max=100),
           field("Length", "int", 40, min=6, max=96), field("Beam", "int", 6, min=2, max=20), field("Color", "color", "#fff2d0"), field("Bright", "int", 45, min=0, max=100)] + GROUP)

# ==================================================================== 카지노

sign("mirror", "장식 거울", "Decorative Mirror", "decor_casino", sound="glass", map="metal", particle="mat/gold", shapes=THIN,
     tip=["같은 크기의 거울을 폭만큼 띄워 놓고 '왼쪽 이음·오른쪽 이음'을 켜면 한 장처럼 이어집니다"], note="실제 장면을 비추지 않는다. 보는 방향에 따라 움직이는 하늘빛·바닥빛·사선 하이라이트를 셰이더로 흉내 내는 저비용 방식이다. 놓은 칸을 가운데로 Width×Height 칸.",
     data=[field("Width", "int", 2, min=1, max=9), field("Height", "int", 3, min=1, max=8), field("Outline", "enum", "rect", values=["rect", "oval", "arch"]), field("Frame", "enum", "gold", values=["none", "metal", "gold", "deco", "black"]), field("Glass", "enum", "silver", values=["silver", "smoke"]),
           field("Shine", "int", 60, min=0, max=100), field("JoinLeft", "bool", False), field("JoinRight", "bool", False)])

STATUE = ["lion_sitting", "lion_standing", "horse_rearing", "eagle", "goddess", "victory", "angel", "deer", "reindeer", "dice", "lion_shield", "lady_lantern", "harpist", "golden_ram"]
sign("decorative_statue", "장식 조각상", "Decorative Statue", "decor_casino", light=0, place="floor", fill=True, turn=True, sound="stone", map="gold", particle="mat/gold", collision="same", props={"flip": B, "piece": ["main", "fill", "lamp"]}, defaults={"flip": "false"}, shapes=[dict(when={"piece": "lamp"}, boxes=[]), dict(boxes=[[1, 0, 1, 15, 16, 15]])],
     items=[{}], tip=["방향 네 개와 돌리기 네 단계로 16방향입니다. 크기를 키우면 부딪히는 칸이 저절로 채워집니다", "방패를 든 사자, 등불을 든 여인, 하프 연주자, 황금 양을 포함해 열네 가지입니다"], note="방향 = facing + turn×22.5° (시계). flip=true 는 좌우 반전. Tall 은 받침을 뺀 조각의 높이(반 칸 단위). 처음 열 가지는 Tall 이 6 이상이면 가운데 기둥만, lion_shield·lady_lantern·harpist·golden_ram 은 크기·방향·반전에 맞춰 몸과 받침이 있는 칸에 piece=fill 이 놓인다. lady_lantern 의 등불 칸에는 부딪히지 않고 빛만 내는 piece=lamp 가 놓인다.",
     data=[field("Kind", "enum", "lion_sitting", values=STATUE), field("Tall", "int", 4, min=1, max=20), field("Material", "enum", "gold", values=["gold", "silver", "bronze", "oxidized_bronze", "white_marble", "black_marble", "limestone", "ice"]), field("Accent", "enum", "gold", values=["same", "gold", "silver", "black"]),
           field("Pedestal", "enum", "low", values=["none", "low", "high"]), field("Base", "enum", "black_marble", values=["black_marble", "white_marble", "limestone", "walnut", "brass"]), field("Glow", "int", 0, min=0, max=100), field("GlowColor", "color", "#ffd694"),
           field("Engraving", "string", "", max=12, when="Pedestal=low|high"), field("LanternGlow", "int", 80, min=0, max=100, when="Kind=lady_lantern"), field("LanternLight", "int", 12, min=0, max=15, when="Kind=lady_lantern"),
           field("LanternColor", "color", "#ffc46a", when="Kind=lady_lantern")] + GROUP)

RANKS = ["net_profit", "biggest_win", "total_wagered", "total_rounds"]
sign("casino_leaderboard", "카지노 순위 전광판", "Casino Leaderboard", "decor_casino", light=11, mounts=["wall", "ceiling", "floor"], sound="metal", map="gold", particle="mat/gold", shapes=blocks.SIGN["shapes"],
     tip=["카지노 손님들의 순위를 실시간으로 보여 줍니다. 처음에는 누적 손익 순위입니다", "정산될 때마다 금액이 구르고, 순위가 바뀌면 줄이 통째로 움직입니다"],
     note="순위는 서버의 카지노 정산 기록에서 읽고 블록에는 모양 설정만 저장한다. 한 판이라도 한 사람만 나오며 접속하지 않아도 남는다. 무료 칩·광물 교환·관리자 지급은 들어가지 않는다. 놓은 칸을 가운데로 Width×Height 칸이 판이고, 틀과 왕관 장식은 그 바깥에 붙는다.",
     data=[field("Width", "int", 9, min=3, max=20), field("Height", "int", 7, min=3, max=16), field("Rows", "int", 10, min=3, max=20), field("Mode", "enum", "net_profit", values=RANKS), field("Title", "string", "", max=24),
           field("Frame", "enum", "gold", values=["gold", "brass", "silver", "black"]), field("Background", "enum", "navy", values=["black", "navy", "burgundy", "walnut"]), field("Accent", "color", "#ffd27a"), field("Bulbs", "bool", True), field("Crown", "bool", True),
           field("ShowHeads", "bool", True), field("ShowChanges", "bool", True), field("Animation", "bool", True), field("Sound", "bool", True), field("DoubleSided", "bool", False), field("AutoCycle", "bool", False),
           field("CycleSeconds", "int", 20, min=5, max=300, when="AutoCycle=true"), blocks.DROP] + GROUP)

sign("balcony_swag", "발코니 벨벳 드레이프", "Balcony Swag", "decor_casino", sound="wool", map="red", particle="mat/velvet_burgundy", shapes=[dict(boxes=[[0, 8, 12, 16, 16, 16]])],
     tip=["난간 아래 바깥면에 붙입니다. 폭만큼 띄워 이으면 매듭은 한 번만 생깁니다"], note="놓은 칸을 가운데로 가로 Width 칸, 윗변은 놓은 칸의 위 끝. 가운데가 Sag(1/16칸)만큼 처진다. 같은 방향·같은 높이의 드레이프가 끝을 맞대면 왼쪽 것이 매듭을 그린다.",
     data=[field("Width", "int", 5, min=3, max=9), field("Sag", "int", 14, min=4, max=48), field("Hue", "enum", "burgundy", values=["burgundy", "emerald", "navy"]), field("Trim", "bool", True), field("Fringe", "bool", True), field("Bow", "bool", True), field("EndLeft", "bool", True), field("EndRight", "bool", True)])

# -------------------------------------------------------------------- 천장 패널 (수천 칸: 칸마다 굽는 정적 모델)

DES = ["gold_lattice", "black_deco", "walnut_panel", "burgundy_gold", "ivory", "coffered", "geometric", "rosette"]
BASE = {"gold_lattice": "mat/satin_ivory", "black_deco": "wall/black_marble", "walnut_panel": "mat/walnut", "burgundy_gold": "mat/velvet_burgundy", "ivory": "mat/plaster", "coffered": "mat/plaster", "geometric": "mat/velvet_navy", "rosette": "mat/plaster"}
EDGE = {d: "mat/walnut_dark" if d == "walnut_panel" else "mat/gold" for d in DES}
b = Block("ceiling_panel", "고급 천장 패널", "Ceiling Panel", "decor_casino", collision="same", sound="wood", map="gold", particle="mat/plaster", light=10, light_prop="lit", toggle="lit", props={"design": DES, "lit": B}, defaults={"design": "coffered", "lit": "false"},
          tex={"$b": ("design", BASE), "$e": ("design", EDGE)}, shapes=steps((0, 12, 0, 16, 16, 16)), items=[{"design": d} for d in DES], tip=["천장 바로 아래에 깝니다. 가장자리 틀은 저절로 생기고 천장 몰딩과 이어집니다"])
A = "mat/gold"
def down(m, x0, z0, x1, z1, y, tex, light=0):
    return m.poly([(x0, y, z1), (x0, y, z0), (x1, y, z0), (x1, y, z1)], tex, light)
def bar(m, x0, z0, x1, z1, y0, y1, tex=A, light=0):
    return m.box(x0, y0, z0, x1, y1, z1, tex, light, skip="u")
for d in DES:
    w, m = {"design": d}, Mesh()
    lamp = Mesh()
    if d == "coffered":            # 오목한 격자천장: 깊은 속판과 두 단 틀
        down(m, 3, 3, 13, 13, 15.6, "$b")
        for k in range(4):
            q = Mesh().poly([(0, 12.4, 0), (16, 12.4, 0), (14, 12.4, 2), (2, 12.4, 2)], "$b").poly([(2, 12.4, 2), (14, 12.4, 2), (14, 13.8, 2), (2, 13.8, 2)], "$b").poly([(2, 13.8, 2), (14, 13.8, 2), (13, 13.8, 3), (3, 13.8, 3)], A).poly([(3, 13.8, 3), (13, 13.8, 3), (13, 15.6, 3), (3, 15.6, 3)], "$b")
            m.add(q.turned(k))
            lamp.add(Mesh().poly([(3.02, 14.6, 3.05), (12.98, 14.6, 3.05), (12.98, 15.4, 3.05), (3.02, 15.4, 3.05)], LIT, 1).turned(k))
        m.add(Mesh().lathe([(14.4, .3), (15, 1.4), (15.6, 2.2)], A, 8, (8, 8), caps=False))
    else:
        down(m, 0, 0, 16, 16, 14, "$b")
        if d == "gold_lattice":
            for k in (0, 1):
                m.add(Mesh().add(Mesh().box(-11.3, 13.3 + k * .06, -.4, 11.3, 14, .4, A, skip="uew"), (8, 0, 8), turn=rot("y", 45 + 90 * k)))
            m.add(Mesh().lathe([(12.7, .3), (13.2, 1.7), (13.7, 2.1)], A, 8, (8, 8), caps=False))
            lamp.box(0, 13.7, .1, 16, 14, .5, LIT, 1, skip="uwe").box(0, 13.7, 15.5, 16, 14, 15.9, LIT, 1, skip="uwe")
        elif d == "black_deco":    # 부채꼴 계단선
            for i, r in enumerate((3, 6, 9, 12)):
                bar(m, 0, r, r, r + .6, 13.4, 14); bar(m, r, 0, r + .6, r + .6, 13.4, 14)
            bar(m, 0, 0, 1.2, 1.2, 13, 14); bar(m, 13.6, 13.6, 16, 16, 13.2, 14)
            bar(lamp, 14.2, 14.2, 15.4, 15.4, 13, 13.2, LIT, 1)
        elif d == "walnut_panel":
            for x0, z0, x1, z1 in ((1.4, 1.4, 14.6, 2.6), (1.4, 13.4, 14.6, 14.6), (1.4, 2.6, 2.6, 13.4), (13.4, 2.6, 14.6, 13.4)): bar(m, x0, z0, x1, z1, 13, 14, "mat/walnut_dark")
            for x0, z0, x1, z1 in ((3.2, 3.2, 12.8, 3.6), (3.2, 12.4, 12.8, 12.8), (3.2, 3.6, 3.6, 12.4), (12.4, 3.6, 12.8, 12.4)): bar(m, x0, z0, x1, z1, 13.6, 14, "mat/brass")
            for x0, z0, x1, z1 in ((2.65, 2.65, 13.35, 3.0), (2.65, 13.0, 13.35, 13.35)): bar(lamp, x0, z0, x1, z1, 13.7, 14, LIT, 1)
        elif d == "burgundy_gold":
            for x0, z0, x1, z1 in ((0, 0, 16, .7), (0, 15.3, 16, 16), (0, .7, .7, 15.3), (15.3, .7, 16, 15.3)): bar(m, x0, z0, x1, z1, 13.1, 14)
            for k in range(4): m.add(Mesh().add(Mesh().box(-2.6, 13.5, -.28, 2.6, 14, .28, A, skip="u"), (4.9, 0, 4.9), turn=rot("y", -45)).turned(k))
            m.add(Mesh().ball((8, 13.9, 8), (1.5, .9, 1.5), A, 8, 4))
            bar(lamp, .7, .7, 15.3, 1.0, 13.6, 14, LIT, 1); bar(lamp, .7, 15.0, 15.3, 15.3, 13.6, 14, LIT, 1)
        elif d == "ivory":
            for x0, z0, x1, z1, t in ((1, 1, 15, 2, "$b"), (1, 14, 15, 15, "$b"), (1, 2, 2, 14, "$b"), (14, 2, 15, 14, "$b"), (4, 4, 12, 4.6, "$b"), (4, 11.4, 12, 12, "$b"), (4, 4.6, 4.6, 11.4, "$b"), (11.4, 4.6, 12, 11.4, "$b")): bar(m, x0, z0, x1, z1, 13.3, 14, t)
            bar(lamp, 2, 2, 14, 2.4, 13.7, 14, LIT, 1); bar(lamp, 2, 13.6, 14, 14, 13.7, 14, LIT, 1)
        elif d == "geometric":     # 팔각·마름모가 네 칸에 걸쳐 이어진다
            for k in range(4):
                m.add(Mesh().add(Mesh().box(-5.66, 13.3, -.35, 5.66, 14, .35, A, skip="uew"), (4, 0, 4), turn=rot("y", 45)).turned(k))
                m.add(Mesh().box(7.65, 13.36, 0, 8.35, 14, 3.4, A, skip="us").turned(k))
            m.add(Mesh().poly([(8, 13.5, 4.6), (11.4, 13.5, 8), (8, 13.5, 11.4), (4.6, 13.5, 8)], "mat/brass"))
            lamp.poly([(8, 13.4, 6.4), (9.6, 13.4, 8), (8, 13.4, 9.6), (6.4, 13.4, 8)], LIT, 1)
        else:                      # 샹들리에 자리의 장미 장식
            m.lathe([(12.2, 1.2), (12.4, 2.2), (13, 2.6), (13.1, 4.6), (13.5, 5.0), (13.5, 6.8), (14, 7.2)], "$b", 16, (8, 8), texs=[A, A, "$b", A, "$b", A, "$b"][:6])
            for i in range(8):
                a = math.pi * i / 4
                m.add(Mesh().ball((0, 0, 0), (1.5, .5, .75), A, 6, 4), (8 + math.cos(a) * 4, 13.1, 8 + math.sin(a) * 4), turn=rot("y", -math.degrees(a)))
            lamp.lathe([(13.75, 7.25), (13.76, 7.7)], LIT, 16, (8, 8), light=1, caps=False)
    b.tile(m, w).tile(lamp, dict(w, lit="true"))
join = lambda k: Or(*[at(*[(0, 0, -1), (1, 0, 0), (0, 0, 1), (-1, 0, 0)][k & 3], *c) for c in ((), ("#ceiling_moulding",), ("solid",))])
border(b, [(0, 12), (1.0, 12), (1.6, 12.8), (1.6, 14), (0, 14)], {}, join, tex="$e", corners=False)
for k in range(4): b.tile(Mesh().poly([(16, 16, 0), (16, 13.9, 0), (0, 13.9, 0), (0, 16, 0)], "$e").turned(k), {}, Not(join(k)))

# -------------------------------------------------------------------- 유리 천장

SKY = ["clear", "milk", "champagne", "deco"]
b = Block("luminous_skylight", "조명 유리 천장", "Luminous Skylight", "decor_casino", kind="sign", be_when="piece=rosette", collision="same", sound="glass", map="gold", particle="mat/brass", light=13, light_prop="lit", toggle="lit",
          props={"facing": F, "piece": ["panel", "beam", "rosette"], "glass": SKY, "lit": B}, defaults={"facing": "north", "piece": "panel", "glass": "champagne", "lit": "true"}, tex={"$l": ("glass", {g: f"sky/{g}_lit" for g in SKY}), "$g": ("glass", {g: f"sky/{g}" for g in SKY})},
          shapes=steps((0, 10, 0, 16, 16, 16)), items=[{"piece": "panel", "glass": g} for g in SKY] + [{"piece": "beam"}, {"piece": "rosette"}],
          tip=["넓게 이어 깔면 가장자리와 모서리 틀이 저절로 생깁니다", "가운데 한 칸을 '장미 장식'으로 하면 여러 칸에 걸친 황동 무늬가 그려지고 그 아래에 샹들리에를 답니다"],
          note="lit=true 는 지붕 밑에서도 빛나는 백라이트형, false 는 실제 하늘이 비치는 채광형. 무늬(Pattern)는 piece=rosette 인 칸의 블록 엔티티 하나가 가로 Width × 세로 Length 칸에 그린다. 다른 칸에는 블록 엔티티가 없다.",
          data=[field("Width", "int", 9, min=3, max=31), field("Length", "int", 15, min=3, max=31), field("Pattern", "enum", "deco_fan", values=["none", "deco_fan", "rays", "rings"]), field("Metal", "enum", "brass", values=["brass", "gold", "black"])])
for lit, gl in (("true", "$l"), ("false", "$g")):
    m = down(Mesh(), 0, 0, 16, 16, 12.5, gl, 1 if lit == "true" else 0)
    m.poly([(0, 13, 0), (0, 13, 16), (16, 13, 16), (16, 13, 0)], gl if lit == "false" else "mat/brushed")
    b.tile(m, {"lit": lit})
c = Mesh()
for k in range(4): c.add(Mesh().poly([(0, 11.6, 0), (16, 11.6, 0), (15.2, 11.6, .8), (.8, 11.6, .8)], "mat/brass").poly([(.8, 11.6, .8), (15.2, 11.6, .8), (15.2, 12.5, .8), (.8, 12.5, .8)], "mat/brass").poly([(0, 14, 0), (.8, 14, .8), (15.2, 14, .8), (16, 14, 0)], "mat/brass").poly([(.8, 13, .8), (15.2, 13, .8), (15.2, 14, .8), (.8, 14, .8)], "mat/brass").turned(k))
b.tile(c)
side = lambda k: at(*[(0, 0, -1), (1, 0, 0), (0, 0, 1), (-1, 0, 0)][k & 3])
border(b, [(0, 10), (2.2, 10), (2.8, 11), (2.8, 15), (2.2, 16), (0, 16)], {}, side, tex="mat/brass")
for k in range(4):                 # 바깥 구석의 장식 판
    q = Mesh().poly([(16, 10.7, 0), (16, 10.7, 7), (14.4, 10.7, 4.8), (11.2, 10.7, 1.6), (9, 10.7, 0)][::-1], "mat/brass")
    b.tile(q.turned(k), {}, And(Not(side(k)), Not(side(k + 1))))
beam = Mesh().box(0, 8, 5, 16, 12.4, 11, "mat/brass", skip="uwe").box(0, 7.2, 6.2, 16, 8, 9.8, "mat/gold", skip="uwe")
b.tile(beam, {"piece": "beam"})
b.tile(Mesh().lathe([(9.4, 1.4), (9.8, 3.4), (10.6, 4), (10.9, 6.6), (11.6, 7.4), (12.45, 7.8)], "mat/gold", 16, (8, 8), texs=["mat/gold", "mat/brass", "mat/gold", "mat/brass", "mat/gold"]), {"piece": "rosette"})

# -------------------------------------------------------------------- 카드 슈

b = Block("card_shoe", "카드 슈 장식", "Card Shoe", "decor_casino", collision="none", sound="glass", map="none", particle="mat/black", props={"facing": F, "body": ["acrylic", "wood"], "back": ["red", "blue"], "fill": {"min": 0, "max": 3}, "stand": B},
          defaults={"facing": "north", "body": "acrylic", "back": "red", "fill": "3", "stand": "false"}, tex={"$c": ("back", {"red": "mat/card_red", "blue": "mat/card_blue"})},
          shapes=[dict(when={"stand": "true"}, boxes=[[2, 0, 1, 14, 16, 15]]), dict(boxes=[[4, 0, 2, 12, 6, 14]])], items=[{"body": "acrylic"}, {"body": "wood", "back": "blue"}, {"body": "acrylic", "stand": "true"}], tip=["장식일 뿐이라 게임의 카드와는 상관없습니다"])
def shoe(body, n, y):
    m, side_, t = Mesh(), "mat/pane" if body == "acrylic" else "mat/walnut", "mat/brass"
    prof = [(2.6, .8), (2.6, 2.2), (6, 4.4), (13.4, 5.6), (13.4, .8)]        # 옆모습 (z, y): 앞이 낮다
    for x in (4.4, 11.2): m.prism([(z, yy + y) for z, yy in prof], x, x + .4, side_, "x", True)
    m.box(4, y, 2, 12, y + .8, 14, "mat/black" if body == "acrylic" else "mat/walnut_dark").box(4.8, y + .8, 13, 11.2, y + 5.6, 13.4, side_)
    m.box(4.8, y + .8, 2.4, 11.2, y + 1.5, 2.8, t).box(4.2, y + .8, 1.8, 11.8, y + 1.0, 2.2, t)
    ln = [0, 2.6, 5.4, 8.6][n]
    if n:
        tilt = rot("x", -14)
        q = Mesh().box(-3, 0, 0, 3, 3.6, ln, "mat/card_edge", skip="n").poly([(3, 3.6, 0), (3, 0, 0), (-3, 0, 0), (-3, 3.6, 0)], "$c", uv=[(0, 0), (0, 16), (16, 16), (16, 0)])
        m.add(q, (8, y + 1.0, 3.6), turn=tilt)
        m.poly([(11, y + 1.05, 0.6), (11, y + 1.3, 3.4), (5, y + 1.3, 3.4), (5, y + 1.05, .6)][::-1], "$c", uv=[(0, 0), (0, 16), (16, 16), (16, 0)][::-1])
        m.poly([(11, y + 1.02, 0.6), (11, y + 1.27, 3.4), (5, y + 1.27, 3.4), (5, y + 1.02, .6)], "mat/porcelain")
    m.box(4.9, y + 2.2, 13.0 - (13 - 3.6 - ln) * .98, 11.1, y + 4.2, 13.0 - (13 - 3.6 - ln) * .98 + .7, "mat/black")      # 카드를 미는 추
    m.box(4.3, y + 5.55, 12.6, 11.7, y + 5.95, 13.6, t)
    return m
for body in ("acrylic", "wood"):
    for n in range(4):
        for st, y in (("false", 0), ("true", 10.2)):
            b.tile(shoe(body, n, y), {"body": body, "fill": str(n), "stand": st})
b.tile(Mesh().lathe([(0, 5.6), (.8, 5.6), (1.4, 2), (2, 1.2), (8.4, 1.1), (9, 2.4)], "mat/brass", 12, (8, 8)).box(2.4, 9, 1.4, 13.6, 10.2, 14.6, "mat/walnut").box(2.2, 9.5, 1.2, 13.8, 9.9, 14.8, "mat/brass"), {"stand": "true"})

# -------------------------------------------------------------------- 신문지 자리

b = Block("newspaper_seat", "신문지 자리", "Newspaper Seat", "decor_casino", collision="none", sound="wool", map="wool", particle="mat/newspaper", props={"facing": F, "litter": B}, defaults={"facing": "north", "litter": "false"},
          shapes=[dict(boxes=[[0, 0, 0, 16, 1.5, 16]])], seats=[[8, 0.7, 12]], items=[{"litter": "false"}, {"litter": "true"}], tip=["우클릭하면 앉습니다. 전 재산을 잃은 분께.", "앉아 있는 동안 쓸쓸한 노래가 흐릅니다."],
          note="바닥에 까는 신문지. 앉으면 힘없이 다리를 뻗고 늘어진 자세가 되고 본인에게 노래가 들린다(가까운 사람에게는 작게). litter=true 면 빈 병·빈 깡통·구긴 신문이 함께 놓인다. 가장자리가 칸 밖으로 조금 나간다.")
def paper(w, d, yaw, move, base, amp, seed, uv, curl=(0, 0, 0, 0), nx=12, nz=9):
    """구겨진 종이 한 장. 앞(-z)에서 읽히게 글의 위쪽이 뒤(+z)로 간다. curl = 네 모서리가 말려 올라간 높이 (앞오른, 앞왼, 뒤오른, 뒤왼)."""
    R, m, T = random.Random(seed), Mesh(), rot("y", yaw)
    P, U = {}, {}
    for i in range(nx + 1):
        for j in range(nz + 1):
            s, t = i / nx, j / nz
            rim = i in (0, nx) or j in (0, nz)
            x, z = (s - .5) * w + R.uniform(-.28, .28), (t - .5) * d + R.uniform(-.28, .28)
            y = base + R.uniform(0, amp) * (1.25 if rim else 1) + amp * .9 * max(0, 1 - abs(s - .5) * 9)      # 가운데 접힌 자리가 솟는다
            for c, (cs, ct) in zip(curl, ((0, 0), (1, 0), (0, 1), (1, 1))):
                q = max(0, 1 - math.hypot((s - cs) * w, (t - ct) * d) / 5.2)
                y += c * q * q
            P[i, j] = T @ np.array([x, 0, z]) + np.array([move[0], y, move[1]])
            U[i, j] = (uv[0] + (uv[2] - uv[0]) * (1 - s), uv[1] + (uv[3] - uv[1]) * (1 - t))
    for i in range(nx):
        for j in range(nz):
            q = [(i, j), (i, j + 1), (i + 1, j + 1), (i + 1, j)]
            for tri in ((q[0], q[1], q[2]), (q[0], q[2], q[3])) if (i + j) % 2 else ((q[0], q[1], q[3]), (q[1], q[2], q[3])):
                m.poly([P[k] for k in tri], "mat/newspaper", uv=[U[k] for k in tri])
                m.poly([P[k] for k in tri[::-1]], "mat/newspaper", uv=[U[k] for k in tri[::-1]])
    return m
b.tile(paper(26, 19, -4, (8, 6.6), .1, .5, 11, (0, 0, 16, 11), (1.5, 2.2, 1.0, .7), 15, 11))
def crumple(c, r, seed):
    """구겨서 던진 신문 뭉치."""
    R, m = random.Random(seed), Mesh().ball((0, 0, 0), 1, "mat/newspaper", 7, 5)
    f = {}
    out = Mesh()
    for p, t, l, uv, k in m.polys:
        g = []
        for v in p:
            key = tuple(round(float(x), 3) for x in v)
            f.setdefault(key, R.uniform(.72, 1.12))
            g.append(np.asarray(c, float) + v * f[key] * r)
        u, w = R.uniform(0, 12), R.uniform(5, 8)
        out.poly(g, t, uv=[(u, w), (u + 1.6, w), (u + 1.6, w + 1.6), (u, w + 1.6)][:len(g)])
    return out
JUNK = {"litter": "true"}
b.tile(crumple((18.2, 1.4, 7.4), 1.3, 3), JUNK).tile(crumple((-2.2, 1.2, 13.4), 1.0, 8), JUNK)
can = Mesh().lathe([(0, 1.2), (.12, 1.28), (.9, 1.2), (1.7, 1.27), (2.5, 1.19), (2.95, 1.27), (3.0, 1.12)], "mat/iron", 12, texs=["mat/chrome", "mat/chrome", 0x8E2F2A, 0x8E2F2A, "mat/chrome", "mat/chrome"], caps=False)
can.poly([(math.cos(a) * 1.12, .3, math.sin(a) * 1.12) for a in [-math.pi * i / 6 for i in range(12)]], 0x3A3D44)                    # 텅 빈 바닥
for i in range(12):
    a0, a1 = math.pi * i / 6, math.pi * (i + 1) / 6
    can.poly([(math.cos(a0) * 1.12, .3, math.sin(a0) * 1.12), (math.cos(a1) * 1.12, .3, math.sin(a1) * 1.12), (math.cos(a1) * 1.12, 3, math.sin(a1) * 1.12), (math.cos(a0) * 1.12, 3, math.sin(a0) * 1.12)], 0x565B63)
can.add(Mesh().lathe([(0, 1.15), (.1, 1.15)], "mat/chrome", 12), (0, 3.9, 1.35), turn=rot("x", -72))                                   # 따다 만 뚜껑
b.tile(Mesh().add(can, (-2.4, .4, 4.6), turn=rot("z", 5) @ rot("y", 150)), JUNK)
soju = Mesh().lathe([(0, .92), (.15, 1.02), (3.5, 1.02), (4.3, .8), (5, .42), (6.3, .36), (6.4, .44), (6.7, .44)], 0x2F7D4A, 10, texs=[0x24663B, 0x2F7D4A, 0x2F7D4A, 0x3A8F58, 0x3A8F58, 0x3A8F58, 0x24663B])
soju.lathe([(1.0, 1.05), (2.9, 1.05)], 0xD9D6C6, 10, caps=False)
b.tile(Mesh().add(soju, (18, 1.5, .6), turn=rot("y", 40) @ rot("x", 90)), JUNK)                                                       # 쓰러진 빈 병

# -------------------------------------------------------------------- 고드름

ICE = {"clear": "mat/clear_ice", "white": "mat/white_ice", "blue": "mat/blue_ice"}
b = Block("icicles", "고드름", "Icicles", "decor_christmas", collision="none", sound="glass", map="none", light=6, light_prop="lit", toggle="lit", particle="mat/white_ice", props={"facing": F, "spread": ["edge", "area"], "size": ["short", "medium", "long"], "density": {"min": 1, "max": 3}, "ice": list(ICE), "lit": B},
          defaults={"facing": "north", "spread": "edge", "size": "medium", "density": "2", "ice": "clear", "lit": "false"}, tex={"$i": ("ice", ICE)}, shapes=[dict(when={"spread": "edge"}, boxes=[[0, 6, 12, 16, 16, 16]]), dict(boxes=[[0, 6, 0, 16, 16, 16]])],
          items=[{"size": "medium"}, {"size": "long", "ice": "blue"}, {"spread": "area", "ice": "white"}], tip=["처마·다리·창틀 바로 아래 칸에 놓습니다. '가장자리'는 뒤쪽 벽에 붙고 '넓게'는 칸 전체에 달립니다", "떨어지거나 다치게 하지 않습니다"])
rng = np.random.default_rng(77)
for sp in ("edge", "area"):
    for s, (lo, hi) in {"short": (2.5, 6), "medium": (5, 12), "long": (9, 24)}.items():
        for n in (1, 2, 3):
            for k in range(4):
                m, glow = Mesh(), Mesh()
                cnt = n * (3 if sp == "edge" else 4)
                xs = (np.arange(cnt) + rng.uniform(.2, .8, cnt)) * 16 / cnt
                for x in xs:
                    z = rng.uniform(13.4, 14.8) if sp == "edge" else rng.uniform(1.5, 14.5)
                    ln = lo + (hi - lo) * rng.uniform(0, 1) ** 1.6
                    r = .5 + ln * .075 + rng.uniform(0, .25)
                    q = Mesh().lathe([(16 - ln, .02), (16 - ln * .7, r * .38), (16 - ln * .35, r * .72), (16, r)], "$i", 6, (x, z), turn=rng.uniform(0, 1), caps=False)
                    m.add(q); glow.add(Mesh().lathe([(16 - ln * .8, .02), (16 - ln * .3, r * .3), (15.9, r * .4)], LIT, 4, (x, z), light=1, caps=False))
                if sp == "edge": m.box(0, 15.4, 13.2, 16, 16, 15.2, "$i", skip="uwe")
                w = {"spread": sp, "size": s, "density": str(n)}
                b.tile(m, w, "", k, 4).tile(glow, dict(w, lit="true"), "", k, 4)

# ==================================================================== 기존 조명: 조명 그룹과 대형 샹들리에

for x in blocks.BLOCKS:
    if x.id in ("neon_sign", "countdown_board", "jackpot_board", "chandelier", "light_hook"): x.data = x.data + copy.deepcopy(GROUP)
    if x.id == "chandelier":
        x.tip[0] = "천장 바로 아래에 놓습니다. 지름 3~9칸 디자인 다섯 가지와, 11~15칸 대형 '그랜드'가 있습니다."
        for f in x.data:
            if f["key"] == "Size": f["max"] = 15
            if f["key"] == "Design": f["values"] = f["values"] + ["grand"]
        x.data[-2:-2] = [field("Body", "int", 0, min=0, max=12, when="Design=grand"), field("Tiers", "int", 3, min=2, max=3, when="Design=grand"), field("SideChains", "bool", True, when="Design=grand")]
        x.note += " 그랜드(Design=grand)는 지름 11·13·15 를 위한 2~3단 대형이다. Length 는 천장에서 장식 꼭대기까지의 사슬, Body 는 장식 몸통의 높이(칸, 0 = 지름에 맞춰 자동 = 지름의 약 0.55배)이고, 최하단은 천장에서 Length/16 + Body 칸 아래다. 다른 디자인은 Size 를 9 까지만 쓴다."
