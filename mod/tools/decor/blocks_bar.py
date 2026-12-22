"""바·라운지: 술 진열장, 바 소품과 세트, 의자·소파·테이블."""
import random

from blocks import *

FR = {"walnut": "mat/walnut", "dark_oak": "mat/dark_oak", "black": "mat/black", "brass": "mat/brass"}
CONT = ["random", "whiskey", "cognac", "wine", "champagne", "vodka", "gin", "rum", "tequila", "liqueur", "soju_sake", "beer", "mixed", "wine_glasses", "cocktail_glasses", "empty"]
b = Block("liquor_shelf", "양주 진열장", "Liquor Display Shelf", "decor_bar", sound="wood", map="wood", light=9, light_prop="lit", toggle="lit", place="wall",
          props={"facing": F, "frame": list(FR), "contents": CONT, "lit": B}, defaults={"facing": "north", "frame": "walnut", "contents": "random", "lit": "true"}, shapes=[dict(boxes=[[0, 0, 3, 16, 16, 16]])],
          items=[{"frame": f, "contents": "random"} for f in FR] + [{"frame": "walnut", "contents": c} for c in CONT[1:]],
          tip=["상하좌우로 붙이면 사이 틀이 사라져 하나의 큰 장이 됩니다.", "도구로 술 종류·틀 색·뒤 조명을 바꿉니다."],
          note="이웃한 같은 블록(틀 색은 달라도)과 이어지면 사이 틀이 사라진다. contents=random 은 위치마다 다른 배열을 고른다. 블록 엔티티 없음.")
for f, t in FR.items():
    w = {"frame": f}
    g = "mat/gold" if f != "brass" else "mat/walnut"
    m = Model(); m.box(0, 0, 4, 16, 1, 16, t); m.box(0, 0.2, 3.7, 16, 0.8, 4, g); m.box(0, 7.9, 5, 16, 8.5, 15, t); m.box(0, 8.0, 4.8, 16, 8.4, 5, g)
    b.part(f + "_boards", m, w)
    m = Model(); m.box(0, 1, 15, 16, 16, 16, "mat/dark_oak"); b.part(f + "_back", m, w)
    m = Model(); m.box(0, 15, 4, 16, 16, 16, t); m.box(0, 14.6, 3.4, 16, 16, 4, t); m.box(0, 14.3, 3.3, 16, 14.7, 4.1, g); b.part(f + "_top", m, w, "!up")
    m = Model(); m.box(0, 0, 3.4, 16, 1.4, 4, t); b.part(f + "_foot", m, w, "!down")
    # 왼쪽(x=16) 옆판
    m = Model(); m.box(15, 0, 3.8, 16, 16, 16, t); m.box(14.7, 0, 3.5, 16, 16, 3.9, t); m.box(14.5, 0, 3.6, 14.8, 16, 4, g)
    b.part(f + "_left", m, w, "!left"); b.part(f + "_right", mirror(m), w, "!right")
glow = Model()
for y0, y1 in ((1, 7.9), (8.5, 16)):
    q = glow.box(0, y0, 14.7, 16, y1, 15, "wall/backlight", 15, faces="n")
    q["uv"] = {"north": [0, 0, 16, 8]}
b.part("backlight", glow, {"lit": "true"})


def row(m, y, specs, seed, wide=1.5):
    r = random.Random(seed)
    n = len(specs)
    step = 14.4 / n
    for i, s in enumerate(specs):
        sc = 6.1 / sum(q[0] for q in SIL[s[0]]) * r.uniform(0.9, 1.0) * (0.86 if s[0] in ("cognac", "tequila", "tokkuri", "liqueur", "square") else 1)
        bottle(m, 0.8 + step * (i + 0.5) + r.uniform(-0.12, 0.12), 9.4 + r.uniform(-1.2, 1.2), y, s, sc, wide, skip="sd")


def glasses_row(m, y, kinds, n, seed):
    """앞뒤로 엇갈린 두 줄. 사이가 떠야 잔 모양이 읽힌다."""
    for i in range(n):
        k = kinds[(i + seed) % len(kinds)]
        glass(m, k, 0.8 + 14.4 / n * (i + 0.5), 7.6 if i % 2 else 11.6, y, 0.98 if k != "martini" else 0.9)


LAY = {}
for c, specs in list(DRINKS.items()) + [("mixed", MIXED)]:
    LAY[c] = []
    for v in range(3 if c != "mixed" else 5):
        m = Model()
        r = random.Random(f"{c}{v}")
        for k, y in enumerate((1, 8.5)):
            pick = [specs[(i * 2 + v * 3 + k * 5 + r.randrange(2)) % len(specs)] for i in range(6)]
            row(m, y, pick, f"{c}{v}{k}", 1.5 if c not in ("cognac", "tequila") else 1.25)
        LAY[c].append(m)
for c, kinds in (("wine_glasses", ["wine", "wine", "flute"]), ("cocktail_glasses", ["martini", "coupe", "highball", "rocks"])):
    LAY[c] = []
    for v in range(2):
        m = Model()
        glasses_row(m, 1, kinds[v:] + kinds[:v], 5, v); glasses_row(m, 8.5, kinds[1 - v:] + kinds[:1 - v], 5, v + 5)
        LAY[c].append(m)
for c, ms in LAY.items():
    for i, m in enumerate(ms): b.part(f"{c}_{i}", m, {"contents": c}, pick=i, of=len(ms))
ALL = [(c, i) for i in range(3) for c in ("whiskey", "mixed", "wine", "gin", "cognac", "mixed", "champagne", "liqueur", "vodka", "rum", "tequila")] + [("cocktail_glasses", 0), ("wine_glasses", 0), ("beer", 0), ("soju_sake", 1)]
for k, (c, i) in enumerate(ALL):
    b.part(f"{c}_{(i + (2 if c == 'mixed' and k % 11 > 3 else 0)) % len(LAY[c])}", None, {"contents": "random"}, pick=k, of=len(ALL))

# ------------------------------------------------------------------ 바 소품


def shaker(m, x, z, y=0, s=1.0):
    m.lathe(x, z, y, [(1 * s, 1.5 * s), (3.4 * s, 1.75 * s), (0.4 * s, 1.95 * s, "mat/gold"), (1.6 * s, 1.6 * s), (1.0 * s, 1.0 * s), (1.0 * s, 0.75 * s, "mat/gold")], "mat/chrome", sides=8)


def ice_bucket(m, x, z, y=0, s=1.0):
    m.lathe(x, z, y, [(0.4 * s, 2.0 * s, "mat/gold"), (4 * s, 2.4 * s), (0.5 * s, 2.7 * s, "mat/gold")], "mat/chrome", sides=8)
    R = random.Random(3)
    for i in range(6):
        a, c = x + R.uniform(-1.3, 1.3) * s, z + R.uniform(-1.3, 1.3) * s
        m.box(a - 0.6 * s, y + 4.5 * s, c - 0.6 * s, a + 0.6 * s, y + (5.2 + 0.1 * i) * s, c + 0.6 * s, "mat/ice", rot=("y", R.uniform(0, 45), (a, y, c)))
    for d in (-0.3, 0.3): m.box(x + d * s - 0.12 * s, y + 4 * s, z - 0.2 * s, x + d * s + 0.12 * s, y + 9 * s, z + 0.2 * s, "mat/gold", rot=("z", -28 + d * 8, (x, y + 4 * s, z)))


def champagne_bucket(m, x, z, y=0, s=1.0):
    bottle(m, x + 0.2 * s, z, y + 1.5 * s, DRINKS["champagne"][0], 0.36 * s, 1.0, 8)
    m.lathe(x, z, y, [(0.6 * s, 1.8 * s, "mat/gold"), (0.6 * s, 1.2 * s, "mat/gold"), (5 * s, 2.7 * s), (0.6 * s, 3.1 * s, "mat/gold")], "mat/chrome", sides=8)
    for d in (1, -1): m.box(x + d * 2.7 * s, y + 4.4 * s, z - 0.8 * s, x + d * 3.4 * s, y + 5 * s, z + 0.8 * s, "mat/gold")
    R = random.Random(5)
    for i in range(5):
        a, c = x + R.uniform(-1.9, 1.9) * s, z + R.uniform(-1.9, 1.9) * s
        m.box(a - 0.6 * s, y + 6.4 * s, c - 0.6 * s, a + 0.6 * s, y + 7.4 * s, c + 0.6 * s, "mat/ice", rot=("y", R.uniform(0, 45), (a, y, c)))


def tray(m, x, z, y, r=4.4):
    m.octo(x, z, r, y, y + 0.35, "mat/chrome"); m.octo(x, z, r - 0.5, y + 0.35, y + 0.42, "mat/brushed", caps="u"); m.octo(x, z, r + 0.2, y + 0.2, y + 0.5, "mat/gold", caps="d")


WINE, WHITE, AMBER, ROSE = 0x6B1220, 0xE8D9A0, 0xC87820, 0xE68AA0
KINDS = ["shaker", "ice_bucket", "champagne_bucket", "wine", "whiskey", "cocktails", "beer_tap", "bottles", "tray", "menu"]
b = Block("bar_prop", "바 소품", "Bar Prop", "decor_bar", collision="none", sound="glass", map="none", particle="mat/chrome", props={"facing": F, "kind": KINDS}, defaults={"facing": "north", "kind": "shaker"},
          shapes=[dict(when={"kind": "beer_tap"}, boxes=[[2, 0, 4, 14, 15, 12]]), dict(boxes=[[3, 0, 3, 13, 10, 13]])], items=[{"kind": k} for k in KINDS],
          note="카운터·테이블 위 한 칸에 놓는 소품. 충돌 없음.")
P = {k: Model() for k in KINDS}
shaker(P["shaker"], 6.4, 8); m = P["shaker"]; m.lathe(10.6, 7, 0, [(1.2, 0.9), (0.3, 0.35), (1.0, 0.7)], "mat/gold", sides=8); m.box(9, 0, 10.6, 9.4, 0.4, 15.6, "mat/chrome", rot=("y", 40, (9, 0, 11))); m.octo(9.2, 10.8, 0.7, 0, 0.5, "mat/chrome")
ice_bucket(P["ice_bucket"], 8, 8, 0, 1.25); champagne_bucket(P["champagne_bucket"], 8, 8, 0, 1.15)
bottle(P["wine"], 10.6, 9, 0, DRINKS["wine"][0], 0.4, 1, 8); glass(P["wine"], "wine", 6.4, 6.6, 0, 1.25, WINE, 8); glass(P["wine"], "wine", 4.4, 10.4, 0, 1.25, WHITE, 8)
bottle(P["whiskey"], 10.4, 9, 0, DRINKS["whiskey"][0], 0.42, 1, 8); glass(P["whiskey"], "glencairn", 6.2, 6.4, 0, 1.2, AMBER, 8); glass(P["whiskey"], "rocks", 4.6, 10.2, 0, 1.2, AMBER, 8); P["whiskey"].box(4.1, 1.2, 9.6, 5.2, 2.2, 10.7, "mat/ice")
glass(P["cocktails"], "martini", 5, 6, 0, 1.3, 0x59C8E8, 8); glass(P["cocktails"], "coupe", 11, 7, 0, 1.25, 0xE8607A, 8); glass(P["cocktails"], "highball", 7.6, 11, 0, 1.3, 0x8FD06A, 8)
m = P["cocktails"]; m.box(4.7, 3.2, 5.7, 5.3, 6.6, 6.3, "mat/gold", rot=("z", 35, (5, 3.2, 6))); m.octo(6.2, 5.8, 0.45, 5.2, 6, 0x7A9A3A); m.box(8.4, 4.2, 10.7, 8.7, 7.4, 11, 0xD7263A, rot=("z", -14, (8.5, 4.2, 11))); m.octo(11, 7, 0.5, 4.1, 4.9, 0xC8142A)
m = P["beer_tap"]; m.box(3, 0, 6, 13, 0.8, 11, "mat/black"); m.box(4, 0.8, 5, 12, 1.2, 8, "mat/brushed"); m.octo(8, 9.4, 1.6, 0.8, 9, "mat/brass"); m.box(3, 9, 8, 13, 11.6, 10.8, "mat/brass"); m.octo(8, 9.4, 1.0, 11.6, 13, "mat/gold")
for i, c in enumerate((0xC42A2A, 0x1F6B45, 0x22356B)):
    x = 4.6 + i * 3.4
    m.box(x - 0.4, 9.6, 6, x + 0.4, 10.4, 8, "mat/chrome"); m.box(x - 0.4, 8, 6, x + 0.4, 9.6, 6.8, "mat/chrome"); m.box(x - 0.6, 11.6, 8.8, x + 0.6, 15, 9.8, c); m.box(x - 0.7, 14, 8.7, x + 0.7, 14.6, 9.9, "mat/gold")
glass(m, "highball", 4.6, 6.4, 1.2, 1.35, 0xE8A62A, 8); m.octo(4.6, 6.4, 1.2, 5.8, 6.8, 0xFFF8E8)
for i, (s, x, z, h) in enumerate(((DRINKS["whiskey"][1], 4, 9, .4), (DRINKS["vodka"][0], 6.8, 10, .42), (DRINKS["gin"][0], 9.6, 9.4, .4), (DRINKS["cognac"][0], 12.2, 9.8, .38), (DRINKS["liqueur"][0], 5.6, 6.6, .4), (DRINKS["tequila"][0], 8.6, 6.4, .38), (DRINKS["liqueur"][2 % len(DRINKS["liqueur"])], 11.2, 6.6, .4))): bottle(P["bottles"], x, z, 0, s, h, 1, 8 if i < 4 else 4)
tray(P["tray"], 8, 8, 0, 5); glass(P["tray"], "flute", 6, 6.4, 0.45, 1.2, 0xF0CE6A, 8); glass(P["tray"], "flute", 10, 6.6, 0.45, 1.2, 0xF0CE6A, 8); glass(P["tray"], "flute", 8, 10, 0.45, 1.2, 0xF0CE6A, 8); P["tray"].box(4, 0.45, 9, 6, 0.7, 11, "mat/linen", rot=("y", 20, (5, 0, 10)))
m = P["menu"]; m.box(4.4, 0, 7, 11.6, 0.6, 10, "mat/walnut")
for q in ((4.8, 0.6, 8.2, 11.2, 10, 8.8, "mat/walnut_dark"), (5.3, 1.2, 8.05, 10.7, 9.4, 8.2, 0xF3EAD2)): m.box(*q, rot=("x", 12, (8, 0.6, 8.5)))
for i in range(6): m.box(6.0, 7.2 - i * 1.0, 7.98, 10.0 - (i % 3) * 0.7, 7.5 - i * 1.0, 8.05, 0x5A3A24, faces="n", rot=("x", 12, (8, 0.6, 8.5)))
m.box(6.6, 8.3, 7.98, 9.4, 8.8, 8.05, 0xB3202C, faces="n", rot=("x", 12, (8, 0.6, 8.5)))
for k in KINDS: b.part(k, P[k], {"kind": k})

SETS = ["whiskey", "cocktail", "champagne", "wine", "sake"]
b = Block("bar_set", "바 세팅 세트", "Bar Setting", "decor_bar", collision="none", sound="glass", map="none", particle="mat/chrome", props={"facing": F, "kind": SETS}, defaults={"facing": "north", "kind": "whiskey"},
          shapes=[dict(boxes=[[1, 0, 2, 15, 11, 14]])], items=[{"kind": k} for k in SETS], tip=["소품 여러 개를 한 칸에 모은 세트입니다."])
S = {k: Model() for k in SETS}
m = S["whiskey"]; tray(m, 5.6, 8, 0, 4.2); bottle(m, 5, 9.4, 0.42, DRINKS["whiskey"][0], .38, 1, 8); glass(m, "rocks", 6.4, 6, 0.42, 1.1, AMBER, 8); glass(m, "rocks", 3.4, 6.4, 0.42, 1.1, AMBER, 8); ice_bucket(m, 12.4, 9.6, 0, .95); bottle(m, 11.8, 5.4, 0, DRINKS["cognac"][1], .34, 1, 8); glass(m, "glencairn", 9.4, 4.4, 0, 1.1, AMBER, 8)
m = S["cocktail"]; shaker(m, 4, 10, 0, .95); bottle(m, 7.2, 11.4, 0, DRINKS["gin"][1], .36, 1, 8); bottle(m, 10.2, 11.2, 0, DRINKS["liqueur"][0], .4, 1, 8); glass(m, "martini", 5.4, 5.4, 0, 1.25, 0x59C8E8, 8); glass(m, "coupe", 9.6, 5.6, 0, 1.2, 0xE8607A, 8); glass(m, "highball", 13, 6.6, 0, 1.2, 0x8FD06A, 8); m.lathe(13, 11, 0, [(1.1, .8), (.3, .3), (.9, .65)], "mat/gold", sides=8); m.box(1.6, 0, 3, 3.6, .3, 6.4, "mat/linen"); m.octo(2.6, 7.6, .8, 0, .9, 0xD8D23A)
m = S["champagne"]; champagne_bucket(m, 10.6, 9.4, 0, 1.0); tray(m, 4.8, 6.6, 0, 3.4)
for x, z in ((3.6, 5.2), (6.2, 5.8), (4.6, 8.4)): glass(m, "flute", x, z, .42, 1.15, 0xF0CE6A, 8)
m.octo(4.4, 12.6, 1.6, 0, .4, "mat/porcelain")
for dx, dz in ((-.6, 0), (.6, .2), (0, -.6)): m.box(4 + dx, .4, 12.2 + dz, 4.9 + dx, 1.3, 13.1 + dz, 0xC8142A); m.box(4.2 + dx, 1.3, 12.4 + dz, 4.7 + dx, 1.45, 12.9 + dz, 0x3B7440)
m = S["wine"]; bottle(m, 9.4, 10.6, 0, DRINKS["wine"][0], .38, 1, 8); bottle(m, 12.2, 9.6, 0, DRINKS["wine"][2 % len(DRINKS["wine"])], .38, 1, 8); glass(m, "wine", 6.6, 5.4, 0, 1.2, WINE, 8); glass(m, "wine", 10.6, 5.4, 0, 1.2, WINE, 8); m.box(1.6, 0, 8, 7.6, .7, 12.6, "mat/walnut")
m.box(2.2, .7, 9, 4.2, 1.9, 11, 0xF0CE6A); m.box(4.6, .7, 8.6, 6.6, 1.3, 9.4, 0xD98A7A); m.box(4.6, .7, 9.8, 6.8, 1.2, 10.4, 0xC8685A)
for i in range(5): m.box(5 + i % 3 * .6, .7 + i // 3 * .5, 11.2 + i % 2 * .5, 5.6 + i % 3 * .6, 1.3 + i // 3 * .5, 11.8 + i % 2 * .5, 0x4A1C48)
m = S["sake"]; m.box(3, 0, 4, 13, .6, 12, "mat/walnut_dark"); bottle(m, 5.4, 9.4, .6, ("tokkuri", (0xE9E1D3, 0x2F5E9C, 0x2F5E9C)), .34, 1, 8); bottle(m, 10.6, 9.6, .6, DRINKS["soju_sake"][0], .34, 1, 8)
for x, z in ((6, 5.8), (8.4, 6.2), (10.8, 5.6)): m.lathe(x, z, .6, [(.3, .55), (1.0, .8)], 0xE9E1D3, sides=8); m.octo(x, z, .6, 1.6, 1.93, 0xDCEBF2, caps="u")
for k in SETS: b.part(k, S[k], {"kind": k})

b = Block("bar_lamp", "바 무드등", "Mood Lamp", "decor_bar", collision="none", sound="lantern", map="none", light=10, light_prop="lit", toggle="lit", particle="mat/brass", props={"facing": F, "design": ["brass", "crystal", "candle"], "lit": B},
          defaults={"facing": "north", "design": "brass", "lit": "true"}, shapes=[dict(boxes=[[4, 0, 4, 12, 11, 12]])], items=[{"design": d} for d in ("brass", "crystal", "candle")])
for lit in (True, False):
    L = 15 if lit else 0; k = {"lit": str(lit).lower()}; sfx = "" if lit else "_off"
    m = Model(); m.octo(8, 8, 2.4, 0, .7, "mat/brass"); m.octo(8, 8, .5, .7, 6, "mat/brass", caps=""); m.octo(8, 8, 3.4, 6, 7, "mat/shade_lit" if lit else "mat/linen", L * 13 // 15); m.octo(8, 8, 2.8, 7, 8.4, "mat/shade_lit" if lit else "mat/linen", L * 13 // 15); m.octo(8, 8, 2.1, 8.4, 9.6, "mat/shade_lit" if lit else "mat/linen", L * 13 // 15); m.octo(8, 8, .6, 9.6, 10.4, "mat/gold"); m.box(9.6, 4, 7.9, 9.8, 6, 8.1, "mat/gold"); m.box(9.45, 3.4, 7.75, 9.95, 4, 8.25, "mat/gold")
    b.part("brass" + sfx, m, dict(k, design="brass"))
    m = Model(); m.octo(8, 8, 2.2, 0, .6, "mat/gold"); m.octo(8, 8, 1.6, .6, 7, "mat/crystal", 11 if lit else 0); m.octo(8, 8, 1.9, 2, 2.4, "mat/gold"); m.octo(8, 8, 1.9, 5.2, 5.6, "mat/gold"); m.octo(8, 8, 1.9, 7, 7.5, "mat/gold"); m.octo(8, 8, .7, 7.5, 8.2, "mat/gold")
    b.part("crystal" + sfx, m, dict(k, design="crystal"))
    m = Model(); m.octo(8, 8, 2.6, 0, .4, "mat/gold"); m.octo(8, 8, 1.3, .4, 3, 0xF4EBD8); m.octo(8, 8, 2.1, .4, 5.4, "mat/glass"); m.box(7.8, 3, 7.8, 8.2, 3.4, 8.2, 0x2A2420)
    if lit: flame(m, 8, 8, 3.2, .7, 1.7)
    b.part("candle" + sfx, m, dict(k, design="candle"))

# ------------------------------------------------------------------ 가구

b = Block("slot_stool", "슬롯머신 스툴", "Slot Stool", "decor_bar", sound="wool", map="red", particle="mat/leather_red", props={"facing": F, "color": ["red", "black", "white"]}, defaults={"facing": "north", "color": "red"},
          shapes=[dict(boxes=[[3, 0, 3, 13, 11, 13]], collision=[[3.5, 0, 3.5, 12.5, 10, 12.5]])], seats=[[8, 10.6, 8]], items=[{"color": c} for c in ("red", "black", "white")], tip=["우클릭하면 앉습니다."])
for c in ("red", "black", "white"):
    t = "mat/leather_" + c
    m = Model(); m.octo(8, 8, 4.2, 0, .7, "mat/chrome"); m.octo(8, 8, 3, .7, 1.2, "mat/brushed"); m.octo(8, 8, .9, 1.2, 8, "mat/chrome", caps=""); m.octo(8, 8, 4.6, 8, 8.6, "mat/gold"); m.octo(8, 8, 4.9, 8.6, 10.2, t); m.octo(8, 8, 4.3, 10.2, 10.8, t)
    m.box(7.6, 10.8, 7.6, 8.4, 10.95, 8.4, "mat/gold"); m.octo(8, 8, 2.6, 3.4, 3.8, "mat/chrome")
    for a in (0, 90): m.box(5.4, 3.4, 7.7, 10.6, 3.8, 8.3, "mat/chrome", rot=("y", a, (8, 3.6, 8)))
    b.part(c, m, {"color": c})

b = Block("swivel_chair", "가죽 회전의자", "Leather Swivel Chair", "decor_bar", sound="wool", map="black", particle="mat/leather_black", props={"facing": F, "color": ["black", "red", "white"]}, defaults={"facing": "north", "color": "black"},
          shapes=[dict(boxes=[[2, 0, 2, 14, 16, 14]], collision=[[3, 0, 3, 13, 9, 13], [3, 9, 11, 13, 16, 14]])], seats=[[8, 8.8, 7.6]], items=[{"color": c} for c in ("black", "red", "white")], tip=["우클릭하면 앉습니다."])
for c in ("black", "red", "white"):
    t = "mat/leather_" + c
    m = Model(); m.octo(8, 8, 1, 1, 6, "mat/chrome", caps="")
    for a in range(5):
        m.box(7.5, .8, 2.4, 8.5, 1.5, 8, "mat/chrome", rot=("y", a * 72, (8, 1, 8))); m.box(7.5, 0, 2.2, 8.5, .8, 3.2, "mat/black", rot=("y", a * 72, (8, 1, 8)))
    m.box(3, 6, 3, 13, 6.6, 13, "mat/black"); m.box(2.8, 6.6, 2.6, 13.2, 8.8, 13, t); m.box(3.4, 8.8, 3.2, 12.6, 9.2, 11.4, t)
    for x in (1.9, 13): m.box(x, 9.2, 4.2, x + 1.1, 11.6, 5, "mat/chrome"); m.box(x, 7, 4.2, x + 1.1, 9.2, 5, "mat/chrome"); m.box(x - .1, 11.6, 3.8, x + 1.2, 12.6, 12.4, t)
    for q in ((3, 8.4, 11.4, 13, 20, 13), (3.4, 12, 10.9, 12.6, 13.6, 11.4), (3.4, 14.2, 10.9, 12.6, 15.8, 11.4), (3.4, 16.4, 10.9, 12.6, 18, 11.4), (4, 20, 11.6, 12, 21, 13)): m.box(*q, t, rot=("x", -8, (8, 8.4, 12)))
    b.part(c, m, {"color": c})

SOFA = ["burgundy", "emerald", "navy", "black", "cream"]
b = Block("velvet_sofa", "벨벳 소파", "Velvet Sofa", "decor_bar", sound="wool", map="red", particle="mat/velvet_burgundy", props={"facing": F, "color": SOFA}, defaults={"facing": "north", "color": "burgundy"},
          shapes=[dict(boxes=[[0, 0, 1, 16, 8, 16], [0, 8, 11, 16, 16, 16]])], seats=[[8, 7.6, 7]], items=[{"color": c} for c in SOFA],
          tip=["옆으로 붙이면 긴 소파, 꺾어 붙이면 코너 소파가 됩니다.", "우클릭하면 앉습니다."], note="좌우 이웃을 보고 팔걸이가 사라진다. 안쪽 모서리 칸(앞 이웃이 옆을 봄)은 코너 등받이가 된다.")
for c in SOFA:
    t, w = "mat/velvet_" + c, {"color": c}
    m = Model(); m.box(0, 1.4, 2, 16, 4.4, 15.6, t); m.box(0, 1.2, 1.7, 16, 1.6, 2.1, "mat/gold"); m.box(.3, 4.4, 1.6, 15.7, 7.6, 11.4, t); m.box(0, 4.4, 11.4, 16, 15, 15.6, t); m.box(0, 15, 11.8, 16, 15.8, 15.2, t); m.box(0, 14.6, 11.1, 16, 15, 11.5, "mat/gold")
    for x in (4, 12): m.box(x - .35, 11.4, 11.1, x + .35, 12.1, 11.5, "mat/gold")
    m.box(7.65, 8.8, 11.1, 8.35, 9.5, 11.5, "mat/gold")
    b.part(c + "_seat", m, w)
    m = Model(); m.box(13.4, 1.4, 1.4, 16, 10, 15.6, t); m.box(13.2, 10, 1.2, 16, 11.2, 15.6, t); m.box(13.5, 9.6, 1.1, 15.8, 10, 1.5, "mat/gold"); m.box(14.2, 0, 2.2, 15.4, 1.4, 3.4, "mat/gold"); m.box(14.2, 0, 13.4, 15.4, 1.4, 14.6, "mat/gold")
    b.part(c + "_arm_l", m, w, "!left,!inner_left"); b.part(c + "_arm_r", mirror(m), w, "!right,!inner_right")
    m = Model(); m.box(0.4, 4.4, 0, 4.6, 15, 11.4, t); m.box(.8, 15, 0, 4.2, 15.8, 11.8, t); m.box(4.5, 14.6, 0, 4.9, 15, 11.2, "mat/gold"); m.box(0.4, 1.4, 0, 4.4, 4.4, 2, t)
    b.part(c + "_corner_r", m, w, "inner_right"); b.part(c + "_corner_l", mirror(m), w, "inner_left")

b = Block("lounge_armchair", "라운지 1인 의자", "Lounge Armchair", "decor_bar", sound="wool", map="green", particle="mat/velvet_emerald", props={"facing": F, "color": SOFA}, defaults={"facing": "north", "color": "emerald"},
          shapes=[dict(boxes=[[1, 0, 1, 15, 8, 15], [1, 8, 10, 15, 16, 15]])], seats=[[8, 7.8, 7]], items=[{"color": c} for c in ["emerald", "burgundy", "navy", "black", "cream"]], tip=["우클릭하면 앉습니다."])
for c in SOFA:
    t = "mat/velvet_" + c
    m = Model()
    for x in (2.4, 12.4):
        for z in (2.4, 12.4): m.box(x, 0, z, x + 1.2, 2.4, z + 1.2, "mat/gold")
    m.box(1.6, 2.4, 1.8, 14.4, 5, 14.6, t); m.box(1.5, 2.2, 1.6, 14.5, 2.6, 14.8, "mat/gold"); m.box(3.2, 5, 1.4, 12.8, 7.8, 11, t)
    for x in (1, 12.8): m.box(x, 5, 2.4, x + 2.2, 10, 14.6, t); m.box(x - .1, 10, 2.2, x + 2.3, 10.8, 14.6, t)
    m.box(1, 5, 11, 15, 15, 14.8, t); m.box(2, 15, 11.4, 14, 16.4, 14.6, t); m.box(4, 16.4, 11.8, 12, 17.2, 14.4, t)
    for x, y in ((5, 9.4), (8, 9.4), (11, 9.4), (6.5, 12), (9.5, 12), (8, 14.4)): m.box(x - .3, y, 10.7, x + .3, y + .6, 11.1, "mat/gold")
    b.part(c, m, {"color": c})

TOP = {"walnut": ("mat/walnut", 1), "black_marble": ("wall/black_marble", .25), "white_marble": ("wall/white_marble", .25), "glass": ("mat/glass", 1)}
b = Block("coffee_table", "소형 원형 커피테이블", "Round Coffee Table", "decor_bar", sound="wood", map="wood", particle="mat/walnut", props={"finish": list(TOP)}, defaults={"finish": "black_marble"}, shapes=[dict(boxes=[[1, 0, 1, 15, 8, 15]])], items=[{"finish": f} for f in TOP])
for f, (t, sc) in TOP.items():
    m = Model(); m.octo(8, 8, 3.6, 0, .6, "mat/gold"); m.octo(8, 8, .9, .6, 6.8, "mat/gold", caps=""); m.octo(8, 8, 2, 6.2, 6.8, "mat/gold"); m.octo(8, 8, 7, 6.8, 7.8, t, scale=sc); m.octo(8, 8, 7.2, 6.9, 7.4, "mat/gold", caps="d"); b.part(f, m, {"finish": f})
b = Block("cocktail_table", "스탠딩 칵테일 테이블", "Standing Cocktail Table", "decor_bar", sound="wood", map="wood", particle="mat/walnut", props={"style": ["walnut", "marble", "white_cloth", "black_cloth", "red_cloth"]}, defaults={"style": "walnut"},
          shapes=[dict(boxes=[[2, 0, 2, 14, 16, 14]])], items=[{"style": s} for s in ("walnut", "marble", "white_cloth", "black_cloth", "red_cloth")])
for s in ("walnut", "marble", "white_cloth", "black_cloth", "red_cloth"):
    m = Model()
    if s.endswith("cloth"):
        t = {"white_cloth": "mat/linen", "black_cloth": "mat/velvet_black", "red_cloth": "mat/velvet_red"}[s]
        m.octo(8, 8, 6.4, 15, 16, t); m.lathe(8, 8, 0, [(1.2, 5.2), (3, 4.4), (3.6, 3.2), (.8, 2.8, "mat/velvet_gold"), (3.4, 3.6), (3, 5)], t, sides=8)
    else:
        m.octo(8, 8, 4, 0, .8, "mat/black"); m.octo(8, 8, .9, .8, 14.6, "mat/chrome", caps=""); m.octo(8, 8, 2.2, 14, 14.8, "mat/chrome"); m.octo(8, 8, 6.4, 14.8, 16, "mat/walnut" if s == "walnut" else "wall/white_marble", scale=1 if s == "walnut" else .25); m.octo(8, 8, 6.6, 14.9, 15.5, "mat/gold", caps="d"); m.octo(8, 8, 2.8, 4, 4.4, "mat/chrome")
    b.part(s, m, {"style": s})
