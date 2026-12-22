"""야외: 화로, 장작, 벤치, 가로등, 난로, 표지판, 상점, 식탁, 덤불."""
import random

from blocks import *

b = Block("fire_pit", "야외 원형 화로", "Round Fire Pit", "decor_outdoor", sound="stone", map="stone", light=15, light_prop="lit", toggle="lit", particle="mat/stone", props={"lit": B}, defaults={"lit": "true"}, shapes=[dict(boxes=[[0, 0, 0, 16, 7, 16]])], items=[{"lit": "true"}], tip=["불꽃 장식입니다. 밟아도 다치지 않습니다."])
m = Model()
for i in range(12):
    a = i * 30; t = ("mat/stone", "mat/stone_dark")[i % 2]
    m.box(6.2, 0, .4, 9.8, 5.2 + i % 3 * .4, 3.2, t, rot=("y", a, (8, 0, 8))); m.box(6.3, 5.4 + i % 3 * .3, .2, 9.7, 6.4 + i % 3 * .3, 3.4, "mat/stone", rot=("y", a, (8, 0, 8)))
m.octo(8, 8, 5.4, 0, 1.6, "mat/charcoal")
for i, a in enumerate((20, 80, 140)): m.box(3.4, 1.8 + i * .9, 7.2, 12.6, 3.2 + i * .9, 8.8, "mat/bark", rot=("y", a, (8, 0, 8)))
b.part("pit", m)
m = Model(); m.octo(8, 8, 3.8, 1.5, 2.2, "mat/ember", 13); flame(m, 8, 8, 3.4, 4, 9); flame(m, 6, 9.4, 3, 2.4, 6); flame(m, 10, 6.8, 3, 2.4, 6.6); b.part("fire", m, {"lit": "true"})

b = Block("firewood_stack", "장작더미", "Firewood Stack", "decor_outdoor", sound="wood", map="wood", particle="mat/bark", props={"facing": F, "snowy": B}, defaults={"facing": "north", "snowy": "false"}, shapes=[dict(boxes=[[0, 0, 2, 16, 14, 14]])], items=[{"snowy": "false"}, {"snowy": "true"}], tip=["옆으로 이어 쌓을 수 있습니다."])
m = Model(); R = random.Random(8)
for r in range(4):
    n = 4 if r % 2 == 0 else 3
    for i in range(n):
        x = (2 if n == 4 else 4) + i * 4; y = 1.8 + r * 3.4; z0, z1 = 2.4 + R.uniform(-.5, .5), 13.6 + R.uniform(-.5, .5)
        for a in (0, 45): q = m.box(x - 1.75, y - 1.75, z0 + a * .001, x + 1.75, y + 1.75, z1 - a * .001, "mat/bark", rot=("z", a + .01, (x, y, 8)), skip="ns"); e = m.box(x - 1.75, y - 1.75, z0 + a * .001, x + 1.75, y + 1.75, z1 - a * .001, "mat/log_end", rot=("z", a + .01, (x, y, 8)), faces="ns"); e["uv"] = {"north": [0, 0, 16, 16], "south": [0, 0, 16, 16]}
b.part("logs", m); m = Model(); snow_cap(m, .4, 2.2, 15.6, 13.8, 13.4, 1.4, 2); b.part("snow", m, {"snowy": "true"})

b = Block("log_bench", "통나무 벤치", "Log Bench", "decor_outdoor", sound="wood", map="wood", particle="mat/bark", props={"facing": F, "snowy": B}, defaults={"facing": "north", "snowy": "false"}, shapes=[dict(boxes=[[0, 0, 4, 16, 8, 12]])], seats=[[8, 7.8, 7.6]], items=[{"snowy": "false"}, {"snowy": "true"}], tip=["우클릭하면 앉습니다. 옆으로 길게 이어집니다."])
m = Model(); m.box(0, 4.6, 4.2, 16, 7.2, 11.8, "mat/bark"); m.box(0, 7.2, 4.4, 16, 7.9, 11.6, "mat/plank"); m.box(0, 3.6, 5.6, 16, 4.6, 10.4, "mat/bark"); b.part("log", m)
m = Model(); m.box(12, 0, 5, 14.6, 3.8, 11, "mat/bark"); m.box(15.9, 4.6, 4.3, 16.04, 7.2, 11.7, "mat/log_end")["uv"] = {"east": [0, 4, 16, 12]}; b.part("leg_l", m, None, "!left"); b.part("leg_r", mirror(m), None, "!right")
m = Model(); m.box(6.8, 0, 5, 9.2, 3.8, 11, "mat/bark"); b.part("leg_mid", m, None, "left,right"); m = Model(); snow_cap(m, 0, 8.8, 16, 11.6, 7.9, .7, 5); m.box(1, 7.9, 4.5, 5, 8.3, 8.8, "mat/snow"); b.part("snow", m, {"snowy": "true"})

b = Block("park_bench", "야외 벤치", "Park Bench", "decor_outdoor", sound="wood", map="wood", particle="mat/plank", props={"facing": F, "snowy": B}, defaults={"facing": "north", "snowy": "true"}, shapes=[dict(boxes=[[0, 0, 2, 16, 8, 13], [0, 8, 11, 16, 16, 14]])], seats=[[8, 8, 7]], items=[{"snowy": "true"}, {"snowy": "false"}], tip=["우클릭하면 앉습니다. 옆으로 길게 이어집니다."])
m = Model()
for z in (2.2, 4.8, 7.4, 10): m.box(0, 7, z, 16, 7.9, z + 2.1, "mat/plank")
for y in (10, 12.8): m.box(0, y, 11.8, 16, y + 2.1, 12.7, "mat/plank", rot=("x", -9, (8, 8, 12)))
b.part("slats", m); m = Model()
for q in ((14.2, 0, 2.6, 15.4, 7, 3.8), (14.2, 0, 11.4, 15.4, 16, 12.8), (14.2, 6.2, 2.6, 15.4, 7, 12.8), (14, 11, 2.2, 15.6, 11.8, 12), (14.2, 7, 2.6, 15.4, 11, 3.6)): m.box(*q, "mat/iron")
m.box(14, 16, 11.2, 15.6, 16.8, 13, "mat/gold"); b.part("end_l", m, None, "!left"); b.part("end_r", mirror(m), None, "!right")
m = Model(); m.box(7.4, 0, 2.6, 8.6, 7, 3.8, "mat/iron"); m.box(7.4, 0, 11.4, 8.6, 14, 12.4, "mat/iron"); b.part("mid", m, None, "left,right"); m = Model(); snow_cap(m, 0, 2.4, 16, 11.6, 7.9, 1, 9); m.box(0, 15, 11.9, 16, 15.7, 13.3, "mat/snow"); b.part("snow", m, {"snowy": "true"})

b = Block("street_lamp", "빈티지 가로등", "Vintage Street Lamp", "decor_outdoor", cells=[[0, 0, 0], [0, 1, 0], [0, 2, 0]], sound="metal", map="black", light=15, light_when="glow=on", particle="mat/iron", props={"facing": F, "style": ["single", "double"], "snowy": B, "part": {"min": 0, "max": 2}},
          defaults={"facing": "north", "style": "single", "snowy": "true", "part": "0"}, shapes=[dict(when={"part": "2"}, boxes=[[3, 0, 3, 13, 16, 13]]), dict(boxes=[[5, 0, 5, 11, 16, 11]], collision=[[6, 0, 6, 10, 16, 10]])], items=[{"style": "single", "snowy": "true"}, {"style": "double", "snowy": "true"}, {"style": "single", "snowy": "false"}], tip=["높이 3.7칸. 위에 한 칸을 비워 두세요."], note="세로 3칸 구조물이고 등갓은 그 위로 0.7칸 더 올라간다 (위 칸은 비워 둘 것). 빛은 맨 위 칸(part=2)에서 나온다.")
b.opt.update(light_when="part=2")


def lantern(m, cx, y, cz, s, snow):
    m.octo(cx, cz, 2 * s, y, y + .8 * s, "mat/iron"); m.octo(cx, cz, 2.3 * s, y + .8 * s, y + 6.6 * s, "mat/shade_lit", 15)
    for x in (-1, 1):
        for z in (-1, 1): m.box(cx + x * 1.9 * s - .25, y + .8 * s, cz + z * 1.9 * s - .25, cx + x * 1.9 * s + .25, y + 6.6 * s, cz + z * 1.9 * s + .25, "mat/iron")
    m.octo(cx, cz, 3.6 * s, y + 6.6 * s, y + 7.4 * s, "mat/iron"); m.octo(cx, cz, 2.6 * s, y + 7.4 * s, y + 8.4 * s, "mat/iron"); m.octo(cx, cz, 1.2 * s, y + 8.4 * s, y + 9.6 * s, "mat/iron"); m.octo(cx, cz, .5 * s, y + 9.6 * s, y + 10.6 * s, "mat/gold")
    if snow: m.octo(cx, cz, 3.3 * s, y + 7.4 * s, y + 8 * s, "mat/snow"); m.octo(cx, cz, 2.3 * s, y + 8.4 * s, y + 8.9 * s, "mat/snow")


for st in ("single", "double"):
    for sn in (True, False):
        m = Model(); m.lathe(8, 8, 0, [(1.4, 3.8), (2, 3), (1, 3.4, "mat/gold"), (3, 2), (1, 2.4)], "mat/iron", sides=8); m.octo(8, 8, 1.2, 8.4, 36, "mat/iron", caps="")
        for y in (14, 24): m.octo(8, 8, 1.8, y, y + .9, "mat/iron")
        if sn: m.octo(8, 8, 3.6, 1.4, 1.9, "mat/snow")
        if st == "single": m.octo(8, 8, 1.9, 35.4, 36.4, "mat/gold"); lantern(m, 8, 36.4, 8, 1.05, sn)
        else:
            m.box(2, 36, 7.4, 14, 37.2, 8.6, "mat/iron"); m.octo(8, 8, 1.8, 35.4, 37.8, "mat/gold"); m.octo(8, 8, .8, 37.8, 41, "mat/iron"); m.octo(8, 8, 1.1, 41, 42.4, "mat/gold")
            for x in (2.6, 13.4): m.box(x - .3, 34.8, 7.7, x + .3, 36, 8.3, "mat/iron"); lantern(m, x, 27.6, 8, .7, sn)
        m = Model().add(m, s=1.25, about=(8, 0, 8))   # 칸 수는 그대로 두고 크게: 이미 놓은 가로등도 함께 커진다
        b.split(st + ("_snow" if sn else ""), m, {"style": st, "snowy": str(sn).lower()})

b = Block("patio_heater", "겨울 야외 난로", "Patio Heater", "decor_outdoor", cells=[[0, 0, 0], [0, 1, 0]], sound="metal", map="metal", light=12, light_prop="lit", toggle="lit", particle="mat/brushed", props={"lit": B, "part": {"min": 0, "max": 1}}, defaults={"lit": "true", "part": "0"},
          shapes=[dict(when={"part": "0"}, boxes=[[3, 0, 3, 13, 16, 13]]), dict(boxes=[[1, 0, 1, 15, 16, 15]], collision=[[5, 0, 5, 11, 16, 11]])], items=[{"lit": "true"}], note="세로 2칸 구조물.")
for lit in (True, False):
    m = Model(); m.lathe(8, 8, 0, [(1, 4.4), (9, 3.6), (1, 4, "mat/copper")], "mat/brushed", sides=8); m.box(6, 3, 4.2, 10, 8, 4.5, "mat/black"); m.octo(8, 8, .9, 11, 20, "mat/chrome", caps=""); m.octo(8, 8, 2, 19.6, 20.4, "mat/copper"); m.octo(8, 8, 2.5, 20.4, 26, "mat/ember" if lit else "mat/iron", 14 if lit else 0)
    for a in range(8): m.box(7.8, 20.4, 5.1, 8.2, 26, 5.4, "mat/chrome", rot=("y", a * 45, (8, 20, 8)))
    m.lathe(8, 8, 26, [(.8, 6.6), (.8, 5), (.8, 3), (.6, 1)], "mat/copper", sides=8); b.split("heater" + ("" if lit else "_off"), m, {"lit": str(lit).lower()})

TXT = dict(kind="sign", place="floor", sound="wood", map="wood", particle="mat/walnut", props={"facing": F}, defaults={"facing": "north"})
Block("aframe_sign", "A형 입간판", "A-Frame Sign", "decor_outdoor", icon="aframe_sign", shapes=[dict(boxes=[[1, 0, 2, 15, 16, 14]])], **TXT, tip=["앞뒤로 글이 보이는 칠판 입간판. 놓으면 설정 창이 열립니다."],
      data=[field("Text", "string", "오늘의 메뉴\n뱅쇼 · 핫초코\n군밤 · 어묵", max=80), field("Color", "color", "#f4ead2")])
Block("signpost", "목제 이정표", "Wooden Signpost", "decor_outdoor", icon="signpost", shapes=[dict(boxes=[[5, 0, 5, 11, 16, 11]], collision=[[6.5, 0, 6.5, 9.5, 16, 9.5]])], **TXT, tip=["방향 팻말을 네 개까지 답니다. 높이 2.4칸."],
      note="블록은 맨 아래 한 칸이고 팻말은 위로 2.4칸까지 그려진다 (위 칸은 비워 둘 것). left/right 는 이정표를 마주 볼 때 기준.",
      data=sum([[field(f"Text{i}", "string", t, max=16), field(f"Dir{i}", "enum", d, values=["right", "left", "front", "back"])] for i, t, d in ((1, "카지노", "right"), (2, "보신각", "left"), (3, "아이스링크", "right"), (4, "", "left"))], []) + [field("Color", "color", "#f4ead2")])

AW = ["red", "green", "navy"]
b = Block("stall_awning", "상점 차양", "Stall Awning", "decor_outdoor", place="wall", collision="none", sound="wool", map="red", particle="mat/awning_red", props={"facing": F, "color": AW, "snowy": B}, defaults={"facing": "north", "color": "red", "snowy": "true"}, shapes=[dict(boxes=[[0, 4, 0, 16, 16, 16]])], items=[{"color": c, "snowy": "true"} for c in AW] + [{"color": "red", "snowy": "false"}], tip=["벽에 붙이고 옆으로 이어 답니다."])


def awning(m, c, x0, x1, back, front, y0, y1, snow, seed=0):
    """뒤(back, y1) 에서 앞(front, y0) 으로 내려오는 천막."""
    ln = math.hypot(back - front, y1 - y0); an = math.degrees(math.atan2(y1 - y0, back - front)); mid = ((x0 + x1) / 2, (y0 + y1) / 2, (back + front) / 2)
    n = max(1, round((x1 - x0) / 16))
    for i in range(n):
        a, e = x0 + (x1 - x0) * i / n, x0 + (x1 - x0) * (i + 1) / n
        o = (mid[0], mid[1], mid[2])
        m.box(a, mid[1] - .3, mid[2] - ln / 2, e, mid[1] + .3, mid[2] + ln / 2, "mat/awning_" + c, rot=("x", -an, o))
        if snow: m.box(a, mid[1] + .3, mid[2] - ln * .1, e, mid[1] + 1.2, mid[2] + ln / 2, "mat/snow", rot=("x", -an, o)); m.box(a + 1.4 * (i + 1), mid[1] + .3, mid[2] - ln * .28, e - 3, mid[1] + .9, mid[2] - ln * .1, "mat/snow", rot=("x", -an, o))
        for k in range(8):   # 물결 끝단
            u = a + (e - a) * k / 8; w = (e - a) / 8
            m.box(u, y0 - (2.6 if k % 2 == 0 else 2.0), front - .2, u + w, y0 + .2, front + .3, {"red": 0xB3202C, "green": 0x1F6B45, "navy": 0x22386E}[c] if k % 4 < 2 else 0xF3EDE0)


for c in AW:
    for sn in (True, False): m = Model(); awning(m, c, 0, 16, 16, 1, 7, 14.6, sn); m.box(0, 14, 15.2, 16, 15, 16, "mat/walnut_dark"); b.part(c + ("_snow" if sn else ""), m, {"color": c, "snowy": str(sn).lower()})
m = Model(); m.beam((15.4, 14, 15.6), (15.4, 7, 1.6), .6, "mat/iron"); m.beam((15.4, 6, 15.6), (15.4, 7.2, 2), .6, "mat/iron"); b.part("arm_l", m, None, "!left"); b.part("arm_r", mirror(m), None, "!right")

b = Block("market_stall", "소형 상점", "Market Stall", "decor_outdoor", cells=CELLS33, sound="wood", map="wood", light=11, light_when="part=6|7|8", particle="mat/plank", props={"facing": F, "goods": ["chestnut", "cocoa", "ornament", "empty"], "part": {"min": 0, "max": 8}}, defaults={"facing": "north", "goods": "chestnut", "part": "0"},
          shapes=[dict(when={"part": p}, boxes=[[0, 0, 0, 16, 16, 16]]) for p in "012"] + [dict(when={"part": p}, boxes=[[0, 0, 0, 16, 16, 16]], collision=[[0, 0, 13, 16, 16, 16]]) for p in "345"] + [dict(boxes=[[0, 0, 0, 16, 16, 16]])],
          items=[{"goods": g} for g in ("chestnut", "cocoa", "ornament", "empty")], tip=["유럽 크리스마스 마켓 풍의 작은 가게. 가로 3칸, 세로 3칸."], note="3×3칸 구조물. 지붕이 앞으로 반 칸 나온다.")
base = Model()
base.box(-15, 0, 2, 31, 13, 15, "mat/plank"); base.box(-16, 13, .6, 32, 14.6, 16, "mat/walnut")
for i in range(12): base.box(-14.6 + i * 3.85, .6, 1.5, -11.6 + i * 3.85, 13, 2, ("mat/plank", "mat/walnut")[i % 2])
for x in (-16, 30):
    for z in (1, 14): base.box(x, 0, z, x + 2, 40 if z == 1 else 46, z + 2, "mat/walnut_dark")
base.box(-14, 14.6, 15, 30, 44, 16, "mat/plank"); base.box(-14, 28, 11, 30, 28.8, 15, "mat/walnut")
awning(base, "red", -16, 32, 16, -5, 39, 47.4, True)
for i in range(9): base.box(-13.6 + i * 5.4, 35 - (i % 2) * .8, -4.6, -12.6 + i * 5.4, 36.2 - (i % 2) * .8, -3.6, f"mat/fairy_{i % 5}", 15)
base.box(-16, 36.4, -4.4, 32, 36.7, -4.1, 0x1E3A24); base.box(-13, 38, 6, 29, 38.6, 10, 0xFFDFA0, 15)
b.split("stall", base)
m = Model(); R = random.Random(12)
m.octo(0, 7, 5, 14.6, 17, "mat/iron"); m.octo(0, 7, 4.4, 17, 17.1, "mat/charcoal", caps="u")
for i in range(14): x, z = R.uniform(-3, 3), R.uniform(4, 10); m.box(x - .7, 17.1, z - .7, x + .7, 18.2, z + .7, 0x5A2A14, rot=("y", R.uniform(-45, 45), (x, 17, z)))
for i in range(5):
    x = 9 + i * 3.6; m.box(x, 14.6, 5, x + 2.2, 18.4, 7.2, 0xD8C49A); m.box(x + .3, 18.4, 5.3, x + 1.9, 19.2, 6.9, 0x5A2A14)
for i in range(6): m.box(-11 + i * 6.6, 28.8, 12, -7 + i * 6.6, 31.6, 14.6, "mat/plank"); m.box(-10.6 + i * 6.6, 31.6, 12.4, -7.4 + i * 6.6, 32.2, 14.2, 0x5A2A14)
b.split("chestnut", m, {"goods": "chestnut"})
m = Model(); m.lathe(-6, 8, 14.6, [(1, 3.6, "mat/copper"), (7, 3.2), (.8, 3.5, "mat/copper"), (1, 1.4)], "mat/copper", sides=8); m.box(-6.5, 17, 3.2, -5.5, 18, 5, "mat/gold")
for i in range(6): x = 4 + i % 3 * 4.4; z = 5 + i // 3 * 4; m.octo(x, z, 1.3, 14.6, 17.4, (0xC42A2A, 0xF0ECE4, 0x1F6B45)[i % 3]); m.octo(x, z, 1.1, 17.4, 17.6, 0x4A2412, caps="u"); m.box(x + 1.2, 15.2, z - .3, x + 2, 16.8, z + .3, (0xC42A2A, 0xF0ECE4, 0x1F6B45)[i % 3]); m.box(x - .5, 17.6, z - .5, x + .4, 18.1, z + .4, 0xFFFFFF)
m.octo(22, 7, 2.6, 14.6, 20, "mat/glass"); m.octo(22, 7, 2.2, 14.8, 18, 0xF8F0F0); m.octo(22, 7, 2.7, 20, 20.8, "mat/gold")
for i in range(8): bottle(m, -10 + i * 5, 13, 28.8, DRINKS["wine"][i % len(DRINKS["wine"])], .24, 1.3)
b.split("cocoa", m, {"goods": "cocoa"})
m = Model(); cs = [0xC81E2E, 0x1F8A4C, 0xE0AE3E, 0xC8D0DA, 0x2C5FC8]
for i in range(4):
    x = -12 + i * 10.6; m.box(x, 14.6, 4, x + 8.4, 16.4, 12, "mat/walnut"); m.box(x + .6, 16.3, 4.6, x + 7.8, 16.45, 11.4, "mat/velvet_burgundy", faces="u")
    for k in range(6): a, c = x + 1.9 + k % 3 * 2.3, 6 + k // 3 * 3.6; m.octo(a, c, 1, 16.4, 18.3, cs[(i + k) % 5]); m.box(a - .3, 18.3, c - .3, a + .3, 18.8, c + .3, "mat/gold")
for i in range(8): x = -11 + i * 5.2; m.box(x - .1, 34, 12.6, x + .1, 38, 12.8, "mat/gold"); m.octo(x, 12.7, 1.2, 31.6, 34, cs[i % 5]); m.box(x - 1.4, 28.8, 11.8, x + 1.4, 30.6, 14.4, (0xB81E2C, 0x1F6B45)[i % 2]); m.box(x - .3, 28.8, 11.7, x + .3, 30.7, 14.5, "mat/gold")
b.split("ornament", m, {"goods": "ornament"})

b = Block("picnic_table", "야외 식탁", "Picnic Table", "decor_outdoor", cells=[[0, 0, 0], [1, 0, 0], [0, 0, 1], [1, 0, 1]], sound="wood", map="wood", particle="mat/plank", props={"facing": F, "snowy": B, "part": {"min": 0, "max": 3}}, defaults={"facing": "north", "snowy": "false", "part": "0"},
          shapes=[dict(when={"part": p}, boxes=[[0, 6, 0, 16, 8, 5], [0, 12, 6, 16, 14, 16]]) for p in "01"] + [dict(when={"part": p}, boxes=[[0, 6, 11, 16, 8, 16], [0, 12, 0, 16, 14, 10]]) for p in "23"], seats=[[8, 8, 2.6, 0], [8, 8, 2.6, 1], [8, 8, 13.4, 2], [8, 8, 13.4, 3]], items=[{"snowy": "false"}, {"snowy": "true"}], tip=["2×2칸, 네 명이 앉습니다. 놓은 칸의 오른쪽 뒤로 펼쳐집니다."], note="2×2칸 구조물. 자리는 앞줄(part 0·1)과 뒷줄(part 2·3)에 하나씩.")
m = Model()
for i in range(6): m.box(0, 12.6, 6.2 + i * 3.3, 32, 13.8, 9.2 + i * 3.3, "mat/plank")
for z in (0, 27.2):
    for k in (0, 2.5): m.box(0, 6.8, z + k, 32, 7.9, z + k + 2.2, "mat/plank")
for x in (3, 27):
    m.box(x, 11.6, 6.4, x + 2, 12.6, 25.6, "mat/walnut"); m.box(x, 5.6, .4, x + 2, 6.8, 31.6, "mat/walnut")
    for s in (1, -1): zc = 16 + s * 7.2; m.box(x + .05, 0, zc - 1, x + 1.95, 13, zc + 1, "mat/walnut", rot=("x", s * -24 if True else 0, (x + 1, 6.5, zc)))
b.split("table", m); m = Model(); snow_cap(m, .6, 6.8, 31.4, 25.2, 13.8, .9, 3); m.box(4, 7.9, .4, 13, 8.3, 4.4, "mat/snow"); m.box(19, 7.9, 27.6, 29, 8.3, 31.4, "mat/snow"); b.split("snow", m, {"snowy": "true"})

b = Block("snowy_bush", "눈 덮인 덤불", "Snowy Bush", "decor_outdoor", sound="leaves", map="snow", particle="mat/pine_solid", props={"kind": ["round", "holly", "hedge", "cone"]}, defaults={"kind": "round"}, shapes=[dict(when={"kind": "hedge"}, boxes=[[0, 0, 0, 16, 15, 16]]), dict(boxes=[[2, 0, 2, 14, 13, 14]])], items=[{"kind": k} for k in ("round", "holly", "hedge", "cone")])
for k in ("round", "holly"):
    m = Model()
    for y, h, r in ((0, 2, 4.4), (2, 3, 6), (5, 3.4, 6.2), (8.4, 2, 4.8)): m.octo(8, 8, r, y, y + h, "mat/pine_solid"); m.octo(8, 8, r + .7, y + .2, y + h - .2, "mat/pine", caps="")
    m.octo(8, 8, 4.4, 10.4, 11.4, "mat/snow"); m.octo(8, 8, 2.8, 11.4, 12.1, "mat/snow")
    for a in range(5): m.box(6.4, 8.3, 1.6, 9.6, 9.1, 4.2, "mat/snow", rot=("y", a * 72, (8, 8, 8)))
    if k == "holly":
        R = random.Random(3)
        for i in range(16): a = R.uniform(0, 6.28); y = R.uniform(1.5, 8); r = 6.9; x, z = 8 + math.cos(a) * r, 8 + math.sin(a) * r; m.box(x - .5, y, z - .5, x + .5, y + 1, z + .5, 0xC81E2E)
    b.part(k, m, {"kind": k})
m = Model(); m.box(0, 0, 0, 16, 13.4, 16, "mat/pine_solid"); m.box(0, 13.4, 0, 16, 14.2, 16, "mat/snow"); m.box(2, 14.2, 3, 9, 14.9, 13, "mat/snow"); m.box(9.6, 14.2, 1, 15, 14.7, 11, "mat/snow"); b.part("hedge", m, {"kind": "hedge"})
m = Model()
for i in range(6): m.octo(8, 8, 5.6 - i * .85, i * 3, i * 3 + 3, "mat/pine_solid"); m.octo(8, 8, 6.1 - i * .85, i * 3 + .2, i * 3 + 2.2, "mat/pine", caps=""); m.box(8 - 2 + i * .2, i * 3 + 3, 3.2 + i * .8, 8 + 2 - i * .2, i * 3 + 3.5, 5 + i * .8, "mat/snow", rot=("y", i * 100, (8, 0, 8)))
m.octo(8, 8, 1.2, 18, 19, "mat/snow"); b.part("cone", m, {"kind": "cone"})
