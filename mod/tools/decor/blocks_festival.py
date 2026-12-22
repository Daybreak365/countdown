"""크리스마스와 한국 전통 장식."""
import random

from blocks import *

BALL = {"red": 0xC81E2E, "green": 0x1F8A4C, "gold": 0xE0AE3E, "silver": 0xC8D0DA, "blue": 0x2C5FC8}
KINDS = ["ball_" + c for c in BALL] + ["matte_" + c for c in BALL] + ["bell", "ribbon", "snowflake", "candy_cane", "star", "light"]
b = Block("tree_ornament", "트리 장식", "Tree Ornament", "decor_christmas", kind="ornament", place="face", collision="none", sound="glass", map="none", light=9, light_when="kind=star|light", particle="mat/gold",
          props={"kind": KINDS, **{d: B for d in ("down", "up", "north", "south", "east", "west")}}, defaults={"kind": "ball_red", "down": "true", "up": "false", "north": "false", "south": "false", "east": "false", "west": "false"},
          items=[{"kind": k} for k in KINDS], tip=["나뭇잎·통나무·벽 등 어느 면에든 붙습니다.", "같은 칸의 다른 면에도 이어 붙일 수 있습니다 (한 칸에 최대 6개)."],
          note="속성 north=true 는 '북쪽 이웃 블록에 붙어 있음'. 한 칸에 여섯 방향까지 동시에 붙는다. 붙은 블록이 사라지면 그 장식만 사라진다. down=true 인 star 는 나무 꼭대기용으로 똑바로 선다.")


def ornament(kind, at):
    """at: side(북쪽 이웃 면 z=0 에 매달림), up(위 블록 아래), down(아래 블록 위)."""
    m = Model()
    cx, cy, cz = {"side": (8, 8, 2.6), "up": (8, 11, 8), "down": (8, 2.4, 8)}[at]
    if kind.startswith(("ball", "matte")):
        c = BALL[kind.split("_")[1]]
        glossy = kind.startswith("ball")
        c2 = mix(c, 0xFFFFFF, .18) if glossy else mix(c, 0x000000, .06)
        m.box(cx - 2.3, cy - 1.4, cz - 1.4, cx + 2.3, cy + 1.4, cz + 1.4, c); m.box(cx - 1.4, cy - 2.3, cz - 1.4, cx + 1.4, cy + 2.3, cz + 1.4, c2); m.box(cx - 1.4, cy - 1.4, cz - 2.3, cx + 1.4, cy + 1.4, cz + 2.3, c); m.box(cx - 1.9, cy - 1.9, cz - 1.9, cx + 1.9, cy + 1.9, cz + 1.9, c)
        if glossy: m.box(cx + .5, cy + .7, cz - 2.42, cx + 1.2, cy + 1.3, cz + 2.42, 0xFFFFFF, faces="ns"); m.box(cx - 2.42, cy + .7, cz - 1.2, cx + 2.42, cy + 1.3, cz - .5, 0xFFFFFF, faces="we")
        else: m.box(cx - 2.36, cy - .25, cz - 1.44, cx + 2.36, cy + .25, cz + 1.44, mix(c, 0xFFFFFF, .4), faces="we"); m.box(cx - 1.44, cy - .25, cz - 2.36, cx + 1.44, cy + .25, cz + 2.36, mix(c, 0xFFFFFF, .4), faces="ns")
        if at != "down": m.box(cx - .6, cy + 2.3, cz - .6, cx + .6, cy + 3, cz + .6, "mat/gold")
        if at == "up": m.box(cx - .15, cy + 3, cz - .15, cx + .15, 16, cz + .15, "mat/gold")
        if at == "side": m.box(cx - .15, cy + 2.8, 0, cx + .15, cy + 3.1, cz, "mat/gold")
    elif kind == "bell":
        y = cy - 2
        m.lathe(cx, cz, y, [(.5, 2.2), (1, 1.9), (1.4, 1.5), (.9, 1.0)], "mat/gold", sides=8); m.box(cx - .5, y - .8, cz - .5, cx + .5, y, cz + .5, "mat/brass"); bow(m, cx, y + 3.8, cz, .55, 0xC81E2E)
        if at == "up": m.box(cx - .15, y + 4.2, cz - .15, cx + .15, 16, cz + .15, "mat/gold")
        if at == "side": m.box(cx - .15, y + 4.2, 0, cx + .15, y + 4.5, cz, "mat/gold")
    elif kind == "ribbon":
        if at == "side": o = Model(); bow_front(o, 8, 9, 16, 1.15, "mat/velvet_red"); m.add(o, turn=2, about=(8, 8, 8))
        elif at == "up": o = Model(); bow_front(o, 8, 12.4, 8.4, 1.15, "mat/velvet_red"); m.add(o); m.box(7.6, 12.4, 8, 8.4, 16, 8.4, "mat/velvet_red")
        else: bow(m, 8, 0, 8, 1.5, "mat/velvet_red")
    elif kind == "snowflake":
        z0, z1 = {"side": (.1, .7), "up": (7.7, 8.3), "down": (7.7, 8.3)}[at]
        y = {"side": 8, "up": 10.4, "down": 4.4}[at]
        for a in range(3):
            r = ("z", a * 60, (8, y, (z0 + z1) / 2)); d = a * .02
            m.box(3.8, y - .35, z0 - d, 12.2, y + .35, z1 + d, 0xE8F4FF, rot=r)
            for x in (5, 10.4): m.box(x, y - 1.1, z0 - d, x + .6, y + 1.1, z1 + d, 0xCFE6FA, rot=r)
        m.box(7.2, y - .8, z0 - .1, 8.8, y + .8, z1 + .1, 0xFFFFFF)
        if at == "up": m.box(7.9, y + 3.6, 7.9, 8.1, 16, 8.1, 0xE8F4FF)
    elif kind == "candy_cane":
        z = {"side": .8, "up": 8, "down": 8}[at]; y = {"side": 4, "up": 7, "down": 0}[at]
        for i in range(6): m.box(8.4, y + i, z - .6, 9.6, y + i + 1, z + .6, 0xD7263A if i % 2 == 0 else 0xF8F4EE)
        for i, (x0, y0, x1, y1) in enumerate(((7.9, 6, 9.1, 7.1), (6.9, 6.5, 7.9, 7.7), (5.9, 6, 6.9, 7.1), (5.4, 4.9, 6.5, 6))): m.box(x0, y + y0, z - .58, x1, y + y1, z + .58, 0xF8F4EE if i % 2 else 0xD7263A)
        m.box(7.6, y + 3, z - .8, 10.4, y + 3.8, z + .8, 0x2F7A3A)
        if at == "up": m.box(7.2, y + 7.6, 7.9, 7.6, 16, 8.1, "mat/gold")
    elif kind == "star":
        big = at == "down"
        y, z, r = (6.2, 8, 5.4) if big else (8, 1, 3.6) if at == "side" else (11, 8, 3.6)
        for a in range(5):
            ro = ("z", a * 72, (8, y, z))
            m.box(8 - r * .24, y, z - .8, 8 + r * .24, y + r * .62, z + .8, 0xFFD75A, 15, ro); m.box(8 - r * .13, y + r * .6, z - .5, 8 + r * .13, y + r, z + .5, 0xFFE99A, 15, ro)
        m.box(8 - r * .26, y - r * .26, z - 1.1, 8 + r * .26, y + r * .26, z + 1.1, 0xFFF2C0, 15)
        if big: m.octo(8, 8, 1.2, 0, 1.6, "mat/gold")
        if at == "up": m.box(7.9, y + r, 7.9, 8.1, 16, 8.1, "mat/gold")
    else:   # light: 가지에 감긴 꼬마전구 다섯
        R = random.Random(7)
        for i in range(5):
            u, v = 3 + i * 2.5, 8 + [2.4, -1.8, 1, -2.6, 2][i]
            if at == "side": p, w = (u, v, .9), None
            elif at == "up": p = (u, 15.1, v)
            else: p = (u, .9, v)
            m.box(p[0] - .55, p[1] - .55, p[2] - .55, p[0] + .55, p[1] + .55, p[2] + .55, f"mat/fairy_{i % 5}", 15)
            q = [3 + (i + 1) * 2.5, 8 + [2.4, -1.8, 1, -2.6, 2, -1][i + 1]]
            if i < 4: m.beam((u, v, .25) if at == "side" else (u, 15.75 if at == "up" else .25, v), (q[0], q[1], .25) if at == "side" else (q[0], 15.75 if at == "up" else .25, q[1]), .22, 0x1E3A24)
    return m


for k in KINDS:
    b.part(k + "_side", ornament(k, "side"), {"kind": k, "north": "true"})
    for i, d in enumerate(("east", "south", "west")): b.part(k + "_side", None, {"kind": k, d: "true"}, turn=i + 1)
    b.part(k + "_up", ornament(k, "up"), {"kind": k, "up": "true"}); b.part(k + "_down", ornament(k, "down"), {"kind": k, "down": "true"})

GIFT = {"red": (0xB81E2C, "mat/gold"), "green": (0x1F6B45, 0xD7263A), "gold": (0xD9AE4E, 0xB81E2C), "blue": (0x24489A, 0xE4E8F0), "white": (0xF0ECE4, 0xC81E2E)}


def gift(m, x, y, z, w, h, d, color, s=None, lid=True):
    c, r = GIFT[color]
    x0, z0 = x - w / 2, z - d / 2
    m.box(x0, y, z0, x0 + w, y + h, z0 + d, c)
    rw = max(.8, min(w, d) * .16)
    if lid: m.box(x0 - .3, y + h * .74, z0 - .3, x0 + w + .3, y + h, z0 + d + .3, mix(c, 0xFFFFFF, .1))
    t = y + h
    m.box(x - rw / 2, y, z0 - .45, x + rw / 2, t + .15, z0 + d + .45, r); m.box(x0 - .45, y, z - rw / 2, x0 + w + .45, t + .14, z + rw / 2, r)
    bow(m, x, t + .14, z, s or min(w, d) * .13, r)


b = Block("gift_box", "선물 상자", "Gift Box", "decor_christmas", sound="wool", map="red", particle="mat/velvet_red", props={"facing": F, "size": ["small", "medium", "large", "pile"], "color": list(GIFT)}, defaults={"facing": "north", "size": "medium", "color": "red"},
          shapes=[dict(when={"size": "small"}, boxes=[[4.5, 0, 4.5, 11.5, 7, 11.5]]), dict(when={"size": "medium"}, boxes=[[3, 0, 3, 13, 10, 13]]), dict(when={"size": "large"}, boxes=[[1, 0, 1, 15, 13, 15]]), dict(boxes=[[0, 0, 0, 16, 9, 16]])],
          items=[{"size": s, "color": c} for s in ("small", "medium", "large") for c in GIFT] + [{"size": "pile", "color": c} for c in ("red", "gold")], note="장식용 (물건을 넣을 수 없다). 보관용은 gift_chest.")
names = list(GIFT)
for i, c in enumerate(GIFT):
    for s, (w, h) in {"small": (6.4, 5.4), "medium": (9.4, 7.6), "large": (13.4, 10.6)}.items():
        m = Model(); gift(m, 8, 0, 8, w, h, w, c); b.part(s + "_" + c, m, {"size": s, "color": c})
    m = Model(); k = lambda n: names[(i + n) % 5]
    gift(m, 4.6, 0, 10.6, 8, 7, 8, k(0)); gift(m, 12, 0, 11, 6.4, 5, 6.6, k(1)); gift(m, 11.6, 0, 4.4, 6, 4, 5.4, k(2)); gift(m, 4.4, 0, 3.6, 6.6, 3, 5, k(3)); gift(m, 11.6, 5.2, 11, 4.4, 3.2, 4.4, k(4))
    b.part("pile_" + c, m, {"size": "pile", "color": c})
b = Block("gift_chest", "선물 보관함", "Gift Storage Box", "decor_christmas", kind="storage", sound="wool", map="red", particle="mat/velvet_red", props={"facing": F, "color": list(GIFT)}, defaults={"facing": "north", "color": "red"}, shapes=[dict(boxes=[[1, 0, 1, 15, 14, 15]])],
          items=[{"color": c} for c in GIFT], tip=["우클릭하면 27칸 보관함이 열립니다."], note="바닐라 상자와 같은 27칸, 같은 Items NBT. 부수면 안에 든 것이 사라지지 않게 먼저 비울 것 (크리에이티브 전용 블록).")
for c in GIFT:
    m = Model(); gift(m, 8, 0, 8, 13.4, 11.4, 13.4, c); m.box(7, 7.4, .3, 9, 9.6, .9, "mat/gold"); m.box(7.6, 8, .1, 8.4, 8.8, .3, "mat/black"); b.part(c, m, {"color": c})


def pine_ring(m, cx, cy, z, r, n, lit):
    for i in range(n):
        a = 360 / n * i
        o = (cx, cy, z)
        m.box(cx - r * .3, cy + r - 1.9, z - 1.5, cx + r * .3, cy + r + 1.1, z + 1.1, "mat/pine_solid", rot=("z", a, o)); m.box(cx - r * .42, cy + r - 2.7, z - 2.1, cx + r * .42, cy + r + 1.9, z + 1.4, "mat/pine", rot=("z", a + 180 / n, o))
        k = math.radians(a + 90 / n)
        x, y = cx - math.sin(k) * r, cy + math.cos(k) * r
        if i % 3 == 0:
            for dx, dy in ((-.5, 0), (.5, .2), (0, -.7)): m.box(x + dx - .45, y + dy - .45, z - 2.8, x + dx + .45, y + dy + .45, z - 1.9, 0xC81E2E)
        elif i % 3 == 1: m.box(x - .7, y - 1, z - 3, x + .7, y + 1, z - 1.6, 0x6B4A2C); m.box(x - .95, y - .5, z - 2.8, x + .95, y + .6, z - 1.8, 0x7D5836)
        if lit: m.box(x - .4 + math.cos(k) * 1.5, y - .4 + math.sin(k) * 1.5, z - 2.7, x + .4 + math.cos(k) * 1.5, y + .4 + math.sin(k) * 1.5, z - 1.9, f"mat/fairy_{0 if i % 2 else 4}", 15)


b = Block("wreath", "크리스마스 리스", "Christmas Wreath", "decor_christmas", place="wall", support=True, collision="none", sound="leaves", map="green", light=8, light_prop="lit", toggle="lit", particle="mat/pine_solid",
          props={"facing": F, "ribbon": ["red", "gold", "none"], "lit": B}, defaults={"facing": "north", "ribbon": "red", "lit": "true"}, shapes=[dict(boxes=[[1, 1, 12.5, 15, 15, 16]])], items=[{"ribbon": "red", "lit": "true"}, {"ribbon": "gold", "lit": "true"}, {"ribbon": "red", "lit": "false"}], tip=["벽이나 문에 겁니다. 전구를 켜고 끌 수 있습니다."])
for lit in (True, False):
    m = Model(); pine_ring(m, 8, 8, 14.8, 5, 12, lit); b.part("ring" + ("_lit" if lit else ""), m, {"lit": str(lit).lower()})
for r in ("red", "gold"):
    m = Model(); bow_front(m, 8, 3.4, 12.2, 1.1, "mat/velvet_" + r); b.part("ribbon_" + r, m, {"ribbon": r})

b = Block("pine_garland", "솔가지 가랜드", "Pine Garland", "decor_christmas", place="wall", collision="none", sound="leaves", map="green", light=8, light_prop="lit", toggle="lit", particle="mat/pine_solid", props={"facing": F, "style": ["swag", "straight", "rail"], "lit": B},
          defaults={"facing": "north", "style": "swag", "lit": "true"}, shapes=[dict(when={"style": "rail"}, boxes=[[0, 0, 5, 16, 6, 11]]), dict(boxes=[[0, 7, 11, 16, 16, 16]])],
          items=[{"style": s, "lit": l} for s in ("swag", "straight", "rail") for l in ("true", "false")], tip=["벽·처마를 따라 이어 붙입니다. '난간' 모양은 울타리 위 칸에 놓으세요.", "자유로운 길이로 늘어뜨리려면 솔가지 줄 아이템을 쓰세요."])
for s in ("swag", "straight", "rail"):
    for lit in (True, False):
        m = Model()
        n = 8
        for i in range(n):
            x = i * 2 + 1
            y = {"swag": 13.4 - 4.6 * math.sin(math.pi * x / 16), "straight": 13, "rail": 2}[s]
            z = 8 if s == "rail" else 14.2
            sl = -math.degrees(math.atan(4.6 * math.pi / 16 * math.cos(math.pi * x / 16))) if s == "swag" else 0
            o = (x, y, z)
            m.box(x - 1.5, y - 1.2, z - 1.2, x + 1.5, y + 1.2, z + 1.2, "mat/pine_solid", rot=("z", sl, o)); m.box(x - 1.7, y - 2.3 + i % 2 * .3, z - 1.9, x + 1.7, y + 2 + i % 2 * .3, z + 1.7, "mat/pine", rot=("z", sl + (8 if i % 2 else -8), o))
            if i in (1, 6):
                for dx, dy in ((-.5, -.2), (.5, 0), (0, -.9)): m.box(x + dx - .42, y + dy - .42, z - 2.5, x + dx + .42, y + dy + .42, z - 1.6, 0xC81E2E)
            if i == 4: m.box(x - .8, y - 2.4, z - 2.6, x + .8, y - .2, z - 1.2, 0x6B4A2C); m.box(x - 1.05, y - 1.8, z - 2.4, x + 1.05, y - .8, z - 1.4, 0x7D5836)
            if lit and i % 2 == 1: m.box(x + .4, y - .9, z - 2.7, x + 1.2, y - .1, z - 1.9, f"mat/fairy_{[0, 1, 2, 3][i // 2]}", 15)
        if s == "swag": bow_front(m, 0.2, 13.4, 12.4, .8, "mat/velvet_red")
        b.part(s + ("_lit" if lit else ""), m, {"style": s, "lit": str(lit).lower()})

b = Block("countdown_board", "새해 카운트다운 전광판", "New Year Countdown Board", "decor_christmas", icon="countdown_board", defaults={"facing": "north", "mount": "wall", "light": "12"}, **{k: (dict(v) if isinstance(v, dict) else v) for k, v in SIGN.items()},
          tip=["모드의 카운트다운 시각을 그대로 따릅니다. 놓으면 설정 창이 열립니다.", "마지막 10초는 큰 숫자, 자정에는 새해 인사로 바뀝니다."],
          note="목표 시각·시간대는 모드 설정(카운트다운)을 그대로 읽으므로 블록에는 저장하지 않는다. 1초에 한 번, 보이는 글자가 바뀔 때만 다시 그린다.",
          data=[field("Style", "enum", "led", values=["led", "clock"]), field("Width", "int", 7, min=2, max=16), field("Height", "int", 3, min=1, max=8), field("Color", "color", "#ff8a2a"), field("SubColor", "color", "#ffd694"),
                field("Frame", "enum", "black", values=["gold", "brass", "chrome", "black"]), field("DoubleSided", "bool", False), DROP])

b = Block("potted_fir", "화분 전나무", "Potted Fir", "decor_christmas", sound="leaves", map="green", light=8, light_prop="lit", toggle="lit", particle="mat/pine_solid", props={"pot": ["terracotta", "basket", "black"], "snowy": B, "lit": B},
          defaults={"pot": "terracotta", "snowy": "false", "lit": "false"}, shapes=[dict(boxes=[[3, 0, 3, 13, 16, 13]])], items=[{"snowy": "false", "lit": "false"}, {"snowy": "true", "lit": "false"}, {"snowy": "false", "lit": "true"}, {"snowy": "true", "lit": "true"}], tip=["높이 1.5칸. 전구와 눈은 도구로 바꿉니다."])
TIERS = [(5.6, 6), (8.6, 5.1), (11.6, 4.2), (14.6, 3.2), (17.6, 2.2), (20.4, 1.2)]
m = Model(); m.box(7.2, 4, 7.2, 8.8, 7, 8.8, "mat/bark")
for i, (y, r) in enumerate(TIERS):
    m.octo(8, 8, r * .8, y, y + 2.2, "mat/pine_solid"); m.octo(8, 8, r, y - .4, y + 1.2, "mat/pine"); m.octo(8, 8, r * .62, y + 2.1, y + 3.1, "mat/pine_solid")
b.part("tree", m)
for p, t in (("terracotta", "mat/terracotta"), ("basket", "mat/plank"), ("black", "mat/black")):
    m = Model(); m.lathe(8, 8, 0, [(3.4, 2.7), (1.1, 3.3), (.02, 2.7, "mat/soil")], t, sides=8)
    if p == "basket": m.octo(8, 8, 3, 1.4, 2.2, "mat/velvet_red", caps="")
    b.part("pot_" + p, m, {"pot": p})
m = Model()
for i, (y, r) in enumerate(TIERS):
    for k in range(4 if r > 2 else 2):
        a = k * 1.57 + i * .8; x, z = 8 + math.cos(a) * r * .72, 8 + math.sin(a) * r * .72; q = r * .3
        m.box(x - q, y + 1.1, z - q, x + q, y + 1.9 + k * .1, z + q, "mat/snow")
m.box(7.2, 23.4, 7.2, 8.8, 24, 8.8, "mat/snow"); b.part("snow", m, {"snowy": "true"})
m = Model()
for i, (y, r) in enumerate(TIERS):
    n = max(2, int(r * 1.4))
    for k in range(n):
        a = k * 6.283 / n + i * .9; x, z = 8 + math.cos(a) * r * 1.0, 8 + math.sin(a) * r * 1.0
        m.box(x - .4, y + .1, z - .4, x + .4, y + .9, z + .4, f"mat/fairy_{(i + k) % 5}", 15)
for a in range(5): m.box(7.5, 24, 7.6, 8.5, 25.8, 8.4, 0xFFD75A, 15, ("z", a * 72, (8, 24.4, 8)))
b.part("lights", m, {"lit": "true"})

b = Block("poinsettia", "포인세티아 화분", "Poinsettia", "decor_christmas", collision="none", sound="leaves", map="red", particle="mat/leaf_red", props={"color": ["red", "white", "pink"]}, defaults={"color": "red"}, shapes=[dict(boxes=[[4, 0, 4, 12, 11, 12]])], items=[{"color": c} for c in ("red", "white", "pink")])
for c in ("red", "white", "pink"):
    m = Model(); m.lathe(8, 8, 0, [(3.2, 2.2), (.9, 2.7), (.02, 2.2, "mat/soil")], "mat/terracotta", sides=8); m.octo(8, 8, 2.4, 1.6, 2.2, "mat/gold", caps="")

    def rosette(x, y, z, r, tex, n, tilt, off=0):
        for i in range(n):
            q = m.box(x - r * .32, y, z - r, x + r * .32, y, z, tex, rot=("y", off + i * 360 / n, (x, y, z)), faces="ud"); q["a"][1] = y + (i % 3) * .12; q["b"][1] = q["a"][1]; q["uv"] = {"up": [2, 0, 14, 16], "down": [2, 0, 14, 16]}
    rosette(8, 5.2, 8, 5, "mat/leaf", 7, 0, 10); rosette(8, 6.2, 8, 4.4, "mat/leaf", 6, 0, 30)
    for x, y, z, r in ((8, 8.6, 8, 4), (5.4, 7.4, 6.4, 3), (10.6, 7.6, 6, 3), (6.4, 7.8, 10.8, 3), (10.8, 7.2, 10.2, 3)):
        m.box(x - .2, 4, z - .2, x + .2, y, z + .2, 0x3B7440); rosette(x, y, z, r, "mat/leaf_" + c, 6, 0, x * 13); rosette(x, y + .5, z, r * .7, "mat/leaf_" + c, 5, 0, x * 29); m.box(x - .5, y + .5, z - .5, x + .5, y + 1.1, z + .5, 0xE8C23A)
    b.part(c, m, {"color": c})

# ==================================================================== 한국 전통


def tassel(m, x, y, z, l, c, s=1.0):
    m.box(x - .5 * s, y - .8 * s, z - .5 * s, x + .5 * s, y, z + .5 * s, "mat/gold")
    for dx, dz in ((-.3, -.3), (.3, -.3), (-.3, .3), (.3, .3)): m.box(x + (dx - .22) * s, y - l - abs(dx + dz) * .5, z + (dz - .22) * s, x + (dx + .22) * s, y - .8 * s, z + (dz + .22) * s, c)


HUNG = {"facing": F, "mount": ["ceiling", "wall", "floor"]}
b = Block("cheongsachorong", "청사초롱", "Cheongsachorong Lantern", "decor_korean", place="mount", collision="none", sound="lantern", map="red", light=13, light_prop="lit", toggle="lit", particle="mat/hanji", props={**HUNG, "lit": B}, defaults={"facing": "north", "mount": "ceiling", "lit": "true"},
          shapes=[dict(boxes=[[3.5, 0, 3.5, 12.5, 16, 12.5]])], tip=["천장에 매달거나, 벽에 걸거나, 바닥에 세웁니다."])
for lit in (True, False):
    L = 13 if lit else 0; sfx = "" if lit else "_off"; k = {"lit": str(lit).lower()}
    m = Model()
    # 가운데 불빛이 비치는 붉고 푸른 비단
    for y0, y1, c in ((3.2, 7, 0x2A56B0), (7.4, 11.2, 0xC42A30)):
        m.octo(8, 8, 3.6, y0, y1, mix(c, 0xFFB070, .22) if lit else c, L)
    for y in (2.8, 7, 11.2): m.octo(8, 8, 3.9, y, y + .5, "mat/walnut_dark")
    m.octo(8, 8, 2.4, 11.7, 12.3, "mat/gold"); m.octo(8, 8, 2.6, 2.2, 2.8, "mat/gold"); tassel(m, 8, 2.2, 8, 2.1, 0xC42A30)
    b.part("body" + sfx, m, k)
m = Model(); m.box(7.8, 12.3, 7.8, 8.2, 16, 8.2, 0xC42A30); m.box(7.3, 12.6, 7.5, 8.7, 13.4, 8.5, "mat/gold"); b.part("cord", m, {"mount": "ceiling"})
m = Model(); m.box(7.4, 13.4, 7, 8.6, 14.4, 16, "mat/walnut_dark"); m.box(6.6, 11, 15.2, 9.4, 15.6, 16, "mat/walnut_dark"); m.box(7.8, 12.3, 7.8, 8.2, 13.4, 8.2, 0xC42A30); m.box(7.3, 13.3, 6.4, 8.7, 14.6, 7, "mat/gold"); b.part("arm", m, {"mount": "wall"})
m = Model(); m.octo(8, 8, 3, 0, .5, "mat/walnut_dark"); m.box(12.4, 0, 7.5, 13.4, 15, 8.5, "mat/walnut_dark"); m.box(7.5, 14, 7.5, 13.4, 15, 8.5, "mat/walnut_dark"); m.box(11, 0, 6, 14.6, .8, 10, "mat/walnut_dark"); m.box(7.8, 12.3, 7.8, 8.2, 14, 8.2, 0xC42A30); b.part("stand", m, {"mount": "floor"})

b = Block("hanji_lantern", "한지 등불", "Hanji Lantern", "decor_korean", place="mount", sound="lantern", map="white", light=12, light_prop="lit", toggle="lit", collision="none", particle="mat/hanji", props={"facing": F, "mount": ["floor", "ceiling"], "shape": ["square", "round", "lotus"], "lit": B},
          defaults={"facing": "north", "mount": "floor", "shape": "square", "lit": "true"}, shapes=[dict(boxes=[[3, 0, 3, 13, 14, 13]])], items=[{"shape": s} for s in ("square", "round", "lotus")])
for lit in (True, False):
    L = 14 if lit else 0; sfx = "" if lit else "_off"
    for s in ("square", "round", "lotus"):
        m = Model()
        if s == "square":
            m.box(3.8, 1, 3.8, 12.2, 11, 12.2, "mat/hanji", L)
            for x in (3.4, 11.8):
                for z in (3.4, 11.8): m.box(x, 0, z, x + .8, 12, z + .8, "mat/walnut_dark")
            for y in (.8, 11): m.box(3.2, y, 3.2, 12.8, y + .7, 12.8, "mat/walnut_dark")
            for v in (6.4, 9): m.box(v - .15, 1.5, 3.6, v + .15, 11, 12.4, "mat/walnut_dark", faces="nswe"); m.box(3.6, 1.5, v - .15, 12.4, 11, v + .15, "mat/walnut_dark", faces="nswe")
            m.box(3.6, 6, 3.6, 12.4, 6.3, 12.4, "mat/walnut_dark", faces="nswe"); m.octo(8, 8, 2, 11.7, 12.4, "mat/walnut_dark")
        elif s == "round":
            for y, h, r in ((1.2, 1.4, 3), (2.6, 1.6, 4.3), (4.2, 3.6, 5), (7.8, 1.6, 4.3), (9.4, 1.4, 3)): m.octo(8, 8, r, y, y + h, "mat/hanji", L)
            for y in (2.5, 4.1, 5.9, 7.7, 9.3): m.octo(8, 8, 5.06 if 4 < y < 8 else 4.36, y, y + .2, 0xC9A05A, caps="")
            m.octo(8, 8, 1.8, .4, 1.2, "mat/walnut_dark"); m.octo(8, 8, 1.8, 10.8, 11.6, "mat/walnut_dark"); m.octo(8, 8, 2.6, 0, .5, "mat/walnut_dark")
        else:
            m.octo(8, 8, 2.2, 1, 6, "mat/hanji", L); m.octo(8, 8, 2.8, 0, 1, 0x3B7440)
            for ring, (n, r, y, tl, c) in enumerate(((8, 2.4, 1, 24, 0xF08CA8), (8, 1.8, 1.6, 12, 0xF7B4C6), (6, 1.2, 2.2, 4, 0xFCD8E0))):
                for i in range(n):
                    o = Model(); o.box(8 - 1.5 + ring * .2, y, 8 - r - .5, 8 + 1.5 - ring * .2, y + 5.6, 8 - r, mix(c, 0xFFE0B0, .25) if lit else c, L * 10 // 15, ("x", -tl, (8, y, 8 - r)))
                    # 회전은 한 축만 되므로 네 방향은 그대로, 사이는 45° 로 세운 꽃잎
                    if i % 2 == 0: m.add(o, turn=(i // 2) & 3, about=(8, 0, 8))
                    else: a = math.radians(i * 360 / n); x, z = 8 + math.sin(a) * (r + 1), 8 - math.cos(a) * (r + 1); m.box(x - 1.3, y, z - .3, x + 1.3, y + 4.6, z + .3, mix(c, 0xFFE0B0, .25) if lit else c, L * 10 // 15, ("y", -i * 360 / n, (x, y, z)))
        b.part(s + sfx, m, {"shape": s, "lit": str(lit).lower()})
for s, y in (("square", 12.4), ("round", 11.6), ("lotus", 6)):
    m = Model(); m.box(7.8, y, 7.8, 8.2, 16, 8.2, 0x8A2A24); m.octo(8, 8, 1.4, 15.4, 16, "mat/walnut_dark"); b.part("cord_" + s, m, {"mount": "ceiling", "shape": s})

b = Block("dancheong_block", "단청 장식 블록", "Dancheong Block", "decor_korean", full=True, sound="wood", map="green", particle="korean/dancheong_flower", props={"pattern": ["beam", "flower", "wave", "pillar"]}, defaults={"pattern": "beam"}, items=[{"pattern": p} for p in ("beam", "flower", "wave", "pillar")], tip=["들보·꽃·비늘·기둥 네 무늬. 옆으로 이어집니다."])
for p in ("beam", "flower", "wave", "pillar"): m = Model(); m.box(0, 0, 0, 16, 16, 16, "korean/dancheong_" + p); b.part(p, m, {"pattern": p})

b = Block("giwa_roof", "기와·처마", "Giwa Roof Tile", "decor_korean", sound="stone", map="black", particle="mat/roof_tile", props={"facing": F, "piece": ["slope", "eave", "ridge", "flat"]}, defaults={"facing": "north", "piece": "slope"},
          shapes=[dict(when={"piece": "flat"}, boxes=[[0, 0, 0, 16, 5, 16]]), dict(when={"piece": "ridge"}, boxes=[[0, 0, 3, 16, 14, 13]]), dict(boxes=[[0, 0, 0, 16, 5, 16], [0, 5, 4, 16, 9, 16], [0, 9, 8, 16, 13, 16], [0, 13, 12, 16, 16, 16]])],
          items=[{"piece": p} for p in ("slope", "eave", "ridge", "flat")], tip=["계단처럼 한 칸씩 올려 쌓습니다. facing 쪽이 낮은 처마입니다.", "안쪽·바깥쪽 모서리가 저절로 이어집니다."], note="경사는 1:1. eave = 막새와 서까래가 달린 맨 아랫줄, ridge = 용마루(facing 과 나란히 옆으로), flat = 평평한 기와.")
RT, RT2 = "mat/roof_tile", 0x565E6A


def roof(kind, eave):
    m = Model()
    for i in range(4):
        y, z = i * 4, i * 4
        if kind == "straight": m.box(0, 0 if i == 0 else y - 1, z, 16, y + 3, 16, RT)
        elif kind == "outer": m.box(z, 0 if i == 0 else y - 1, z, 16, y + 3, 16, RT)
        else: m.box(0, 0 if i == 0 else y - 1, z, 16, y + 3, 16, RT); m.box(0, 0 if i == 0 else y - 1, 0, 16 - z, y + 3, 16, RT)
        # 수키와: 볼록한 줄
        for x in (4, 12):
            if kind == "straight" or kind == "outer" and x > z + 1: m.box(x - 1.5, y + 2.8, z - .6, x + 1.5, y + 4.6, z + 4, RT2); m.box(x - 1, y + 4.6, z - .4, x + 1, y + 5.1, z + 4, RT2)
            if kind == "outer" and x > z + 1: m.box(z - .6, y + 2.8, x - 1.5, z + 4, y + 4.6, x + 1.5, RT2); m.box(z - .4, y + 4.6, x - 1, z + 4, y + 5.1, x + 1, RT2)
            if kind == "inner":
                if x > 16 - z: pass
                if x >= 16 - z - 4 or i == 0 and x == 12: m.box(x - 1.5, y + 2.8, z - .6, x + 1.5, y + 4.6, z + 4, RT2)
        if eave and i == 0:
            if kind != "inner":
                for x in (4, 12):
                    m.box(x - 2, 1.8, -1.2, x + 2, 5.6, -.6, "korean/tile_end")["uv"] = {"north": [0, 0, 16, 16]}
                    if kind == "outer": m.box(-1.2, 1.8, x - 2, -.6, 5.6, x + 2, "korean/tile_end")["uv"] = {"west": [0, 0, 16, 16]}
                m.box(0 if kind == "straight" else -.6, .6, -.6, 16, 1.6, 0, 0xE8E2D4)
                if kind == "outer": m.box(-.6, .6, 0, 0, 1.6, 16, 0xE8E2D4)
    if eave:
        for x in (2, 7.3, 12.6):
            if kind == "straight": m.box(x, -2.6, -1, x + 2, -.6, 16, 0x8A3A26); m.box(x, -2.6, -1.2, x + 2, -.6, -1, "korean/rafter_end")["uv"] = {"north": [0, 0, 16, 16]}
        m.box(0, -.6, 0, 16, 0, 16, 0x1F6E5A)
    return m


for p in ("slope", "eave"): corners(b, p, lambda k, p=p: roof(k, p == "eave"), {"piece": p})
m = Model(); m.box(0, 0, 3, 16, 3, 13, RT); m.box(0, 3, 4.4, 16, 5, 11.6, 0xE8E2D4)
for i, (y, w) in enumerate(((5, 4), (6.8, 3.7), (8.6, 3.4), (10.4, 3.1))): m.box(0, y, 8 - w, 16, y + 1.5, 8 + w, RT); m.box(0, y + 1.5, 8 - w + .5, 16, y + 1.8, 8 + w - .5, 0xCFC8B8)
m.box(0, 12.2, 5.6, 16, 13.6, 10.4, RT2); m.box(0, 13.6, 6.4, 16, 14.2, 9.6, RT2)
for x in (4, 12):
    for z0, z1 in ((0, 3), (13, 16)): m.box(x - 1.5, 0, z0, x + 1.5, 2.2, z1, RT2)
b.part("ridge", m, {"piece": "ridge"})
m = Model(); m.box(0, 0, 0, 16, 3, 16, RT)
for x in (4, 12): m.box(x - 1.5, 3, 0, x + 1.5, 4.6, 16, RT2); m.box(x - 1, 4.6, 0, x + 1, 5.1, 16, RT2)
b.part("flat", m, {"piece": "flat"})

b = Block("munsal_window", "문살 창호", "Munsal Lattice Window", "decor_korean", sound="wood", map="white", light=8, light_prop="lit", toggle="lit", particle="mat/hanji", props={"facing": F, "pattern": ["grid", "diamond", "band", "flower"], "lit": B}, defaults={"facing": "north", "pattern": "grid", "lit": "true"},
          shapes=[dict(boxes=[[0, 0, 6.4, 16, 16, 9.6]])], items=[{"pattern": p} for p in ("grid", "diamond", "band", "flower")], tip=["격자·빗살·띠살·꽃살 창. 이어 놓으면 바깥에만 문틀이 남습니다."])
for lit in (True, False):
    m = Model(); m.box(0, 0, 7.8, 16, 16, 8.2, "mat/hanji", 12 if lit else 0, faces="ns"); b.part("paper" + ("" if lit else "_off"), m, {"lit": str(lit).lower()})
W = "mat/walnut_dark"
for p in ("grid", "diamond", "band", "flower"):
    m = Model(); lo, hi = 7.0, 9.0
    if p == "grid":
        for v in (2, 6, 10, 14): m.box(v - .4, 0, lo, v + .4, 16, hi, W); m.box(0, v - .4, lo + .1, 16, v + .4, hi - .1, W)
    elif p == "band":
        for v in (1, 3, 5, 7, 9, 11, 13, 15): m.box(v - .3, 0, lo, v + .3, 16, hi, W)
        for y in (3, 4.2, 5.4, 10.6, 11.8, 13): m.box(0, y - .3, lo + .1, 16, y + .3, hi - .1, W)
    else:
        for c0 in (-8, 0, 8, 16, 24):
            for d in (1, -1):
                # 칸 경계에서 이어지는 대각선을 칸 안쪽만 잘라 만든다: x + d*y = c0
                pts = [(x, (c0 - x) * d) for x in (0, 16)] + [(c0 - d * y, y) for y in (0, 16)]
                ok = sorted({(round(x, 3), round(y, 3)) for x, y in pts if -1e-6 <= x <= 16 + 1e-6 and -1e-6 <= y <= 16 + 1e-6})
                if len(ok) >= 2 and ok[0] != ok[-1]:
                    (xa, ya), (xb, yb) = ok[0], ok[-1]; o = Model(); o.beam((xa, ya, 8), (xb, yb, 8), .8, W); q = o.boxes[0]; e = 0 if d > 0 else .1; q["a"][2], q["b"][2] = lo + e, hi - e; m.boxes.append(q)
        if p == "flower":
            for x, y in ((4, 4), (12, 4), (4, 12), (12, 12), (8, 8)) if True else ():
                for i, a in enumerate((0, 45)): m.box(x - 1.7, y - .7, lo - .4 - i * .03, x + 1.7, y + .7, hi + .4 + i * .03, 0xB8452E, rot=("z", a, (x, y, 8))); m.box(x - .7, y - 1.7, lo - .43 - i * .03, x + .7, y + 1.7, hi + .43 + i * .03, 0xB8452E, rot=("z", a, (x, y, 8)))
                m.box(x - .6, y - .6, lo - .7, x + .6, y + .6, hi + .7, 0xE0A83A)
    b.part(p, m, {"pattern": p})
for n, near, q in (("l", "!left", (14.6, 0, 16, 16)), ("r", "!right", (0, 0, 1.4, 16)), ("t", "!up", (0, 14.6, 16, 16)), ("b", "!down", (0, 0, 16, 1.4))):
    m = Model(); e = 0 if n in "lr" else .1; m.box(q[0], q[1], 6.4 + e, q[2], q[3], 9.6 - e, "mat/walnut"); b.part("frame_" + n, m, None, near)

b = Block("hanok_plaque", "한옥 현판", "Hanok Name Plaque", "decor_korean", icon="hanok_plaque", defaults={"facing": "north", "mount": "wall", "light": "0"}, **{**SIGN, "sound": "wood", "map": "wood", "particle": "mat/walnut_dark"},
          tip=["원하는 글씨를 새기는 현판입니다. 놓으면 설정 창이 열립니다."], note="네온사인과 같은 배치 규칙. 글자는 게임의 유니폰트 점 글씨로 칠한다.",
          data=[field("Text", "string", "보신각", max=40), field("Color", "color", "#e8c46a"), field("Width", "int", 3, min=1, max=9), field("Height", "int", 1, min=1, max=4), field("Back", "enum", "black", values=["black", "blue", "walnut"]), field("Lit", "bool", False), field("DoubleSided", "bool", False), DROP])

BOK = {"red": 0xB81E2C, "blue": 0x2447A0, "gold": 0xC9962E, "green": 0x1F6B45, "pink": 0xD86A8A}
b = Block("bokjumeoni", "복주머니", "Fortune Pouch", "decor_korean", place="mount", collision="none", sound="wool", map="red", particle="mat/velvet_red", props={"facing": F, "mount": ["wall", "ceiling", "floor"], "color": list(BOK)}, defaults={"facing": "north", "mount": "wall", "color": "red"},
          shapes=[dict(when={"mount": "wall"}, boxes=[[3, 1, 11, 13, 15, 16]]), dict(boxes=[[3, 0, 5, 13, 14, 11]])], items=[{"color": c} for c in BOK], tip=["벽에 걸거나 천장에 매달거나 바닥에 놓습니다."])
for c, h in BOK.items():
    m = Model()
    for y, r, d in ((2, 3.4, 1.6), (3, 4.4, 2.1), (4.4, 4.8, 2.3), (7.4, 4.2, 2.0), (8.6, 3, 1.6), (9.6, 2.2, 1.3)): m.box(8 - r, y, 8 - d, 8 + r, y + {2: 1, 3: 1.4, 4.4: 3, 7.4: 1.2, 8.6: 1, 9.6: .8}[y], 8 + d, h if y != 7.4 else mix(h, 0xFFFFFF, .08))
    m.box(5.4, 10.4, 6.8, 10.6, 11.8, 9.2, mix(h, 0xFFFFFF, .18)); m.box(6.2, 11.8, 7, 9.8, 12.3, 9, mix(h, 0xFFFFFF, .3)); m.box(5.6, 9.5, 6.5, 10.4, 10.1, 9.5, "mat/gold")
    m.box(6.2, 4.2, 5.5, 9.8, 7.4, 5.8, "mat/gold")   # 복 자 자리
    # "복": 보는 쪽에서 왼쪽이 x 가 크다
    for x0, y0, x1, y1 in ((8.75, 6.15, 9.1, 7.2), (6.9, 6.15, 7.25, 7.2), (7.25, 6.6, 8.75, 6.85), (7.25, 6.15, 8.75, 6.4), (7.85, 5.7, 8.15, 6.15), (6.5, 5.45, 9.5, 5.7), (6.9, 4.95, 9.1, 5.2), (6.9, 4.4, 7.2, 4.95)): m.box(x0, y0, 5.35, x1, y1, 5.5, h, faces="n")
    for x in (5.2, 10.8): tassel(m, x, 9.4, 6.2, 4, 0xE0A83A if c != "gold" else 0xB81E2C, .8)
    w = Model(); w.add(m, dz=5.6); w.box(7.8, 12, 13.4, 8.2, 15, 13.8, "mat/gold"); w.box(7.4, 14.4, 13.4, 8.6, 15.2, 16, "mat/walnut_dark"); b.part(c + "_wall", w, {"color": c, "mount": "wall"})
    w = Model(); w.add(m, dy=.4); w.box(7.8, 12.4, 7.8, 8.2, 16, 8.2, "mat/gold"); b.part(c + "_ceiling", w, {"color": c, "mount": "ceiling"})
    w = Model(); w.add(m, dy=-2); b.part(c + "_floor", w, {"color": c, "mount": "floor"})

b = Block("norigae_knot", "전통 매듭 장식", "Norigae Knot", "decor_korean", place="mount", collision="none", sound="wool", map="red", particle="mat/velvet_red", props={"facing": F, "mount": ["wall", "ceiling"], "color": list(BOK)}, defaults={"facing": "north", "mount": "wall", "color": "red"},
          shapes=[dict(when={"mount": "wall"}, boxes=[[4, 0, 13, 12, 16, 16]]), dict(boxes=[[4, 0, 6.5, 12, 16, 9.5]])], items=[{"color": c} for c in BOK])
for c, h in BOK.items():
    m = Model(); z = 8; h2 = mix(h, 0xFFFFFF, .15)
    m.box(7.8, 13.6, 7.8, 8.2, 16, 8.2, h)
    for i, d in enumerate((-1.7, 0, 1.7)):    # 엮인 마름모 매듭
        for a in (45, -45): m.box(8 + d * .707 * (1 if a > 0 else -1) - 2.9, 10.4 + d * .707 - .42, z - .5 - i * .06 - (.2 if a > 0 else 0), 8 + d * .707 * (1 if a > 0 else -1) + 2.9, 10.4 + d * .707 + .42, z + .5 + i * .06 + (.2 if a > 0 else 0), h if a > 0 else h2, rot=("z", -a if False else a, (8 + d * .707 * (1 if a > 0 else -1), 10.4 + d * .707, z)))
    for x, y in ((4.6, 10.4), (11.4, 10.4), (8, 13.6)): m.box(x - .7, y - .7, z - .4, x + .7, y + .7, z + .4, h2, rot=("z", 45, (x, y, z)))
    m.octo(8, 8, 1.2, 5.4, 6.8, 0x7FBF9A); m.octo(8, 8, .8, 6.8, 7.3, "mat/gold"); m.octo(8, 8, .8, 4.9, 5.4, "mat/gold")
    for x in (6.5, 8, 9.5): tassel(m, x, 4.9, 8, 4.4, h, .85)
    b.part(c + "_ceiling", m, {"color": c, "mount": "ceiling"}); w = Model(); w.add(m, dz=6.4); w.box(7.3, 15, 14.8, 8.7, 16, 16, "mat/walnut_dark"); b.part(c + "_wall", w, {"color": c, "mount": "wall"})
