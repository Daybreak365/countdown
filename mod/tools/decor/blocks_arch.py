"""유럽풍 건축: 몰딩, 지붕, 기둥, 난간, 대계단, 회랑 마감·받침 (모두 칸마다 굽는 다각형 모델)."""
import math

import numpy as np

from blocks import B, F, Block
from mesh import Mesh, rot
from tiles import And, Not, Or, at, moulding

STONE = {"limestone": "wall/limestone", "sandstone": "wall/sandstone", "marble": "wall/white_marble", "walnut": "mat/walnut", "brass": "mat/brass", "black_stone": "wall/black_stone"}
LIT = "mat/shade_lit"


def steps(*b):
    return [dict(boxes=[list(x) for x in b])]


def curve(a, b, bulge, n=4):
    """두 점 사이의 부푼 곡선 (a 제외, b 포함)."""
    (x0, y0), (x1, y1) = a, b
    out = []
    for i in range(1, n + 1):
        t = i / n
        k = math.sin(t * math.pi) * bulge
        dx, dy = x1 - x0, y1 - y0
        ln = math.hypot(dx, dy) or 1
        out.append((x0 + dx * t - dy / ln * k, y0 + dy * t + dx / ln * k))
    return out


# ==================================================================== 외벽 몰딩

b = Block("facade_moulding", "외벽 장식 몰딩", "Facade Moulding", "decor_arch", place="wall", collision="none", sound="stone", map="white", particle="wall/limestone", light=9, light_prop="lit", toggle="lit",
          props={"facing": F, "style": ["band", "cornice", "sill", "pilaster", "casing"], "material": list(STONE), "depth": ["1", "2", "3"], "lit": B},
          defaults={"facing": "north", "style": "cornice", "material": "limestone", "depth": "2", "lit": "false"}, tex={"$m": ("material", STONE)},
          shapes=[dict(when={"style": "pilaster"}, boxes=[[2, 0, 10, 14, 16, 16]]), dict(when={"style": "band"}, boxes=[[0, 4, 10, 16, 12, 16]]), dict(when={"style": "sill"}, boxes=[[0, 8, 8, 16, 16, 16]]), dict(when={"style": "casing"}, boxes=[[0, 0, 12, 16, 16, 16]]), dict(boxes=[[0, 3, 8, 16, 16, 16]])],
          items=[{"style": s} for s in ("cornice", "band", "sill", "pilaster", "casing")], tip=["벽에 붙이면 안쪽·바깥쪽 모서리가 저절로 이어집니다"])
for d in (1, 2, 3):
    D = {1: 3, 2: 6, 3: 10}[d]
    z = lambda k: 16 - D * k
    prof = {
        "band": [(16, 5), (z(.6), 5), (z(.7), 6), (z(1), 6.6), (z(1), 9.4), (z(.7), 10), (z(.6), 11), (16, 11)],
        "cornice": [(16, 3.5), (z(.22), 3.5), (z(.22), 5.5), *curve((z(.3), 5.5), (z(.62), 9), -0.06 * D, 3), (z(.62), 10.5), (z(.8), 11), (z(1), 12.6), (z(1), 14.6), (z(.92), 16), (16, 16)],
        "sill": [(16, 8.5), (z(.35), 8.5), (z(.45), 10), (z(.7), 11.5), (z(1), 12.2), (z(1), 14.8), (z(.93), 16), (16, 16)],
    }
    low = {"band": 5, "cornice": 3.5, "sill": 8.5}
    for s, p in prof.items():
        back = (len(p) - 1,)
        moulding(b, p, {"style": s, "depth": str(d)}, tex="$m", back=back, same="~style")
        a = (16 - 0.4, 16 - D * {"band": .55, "cornice": .2, "sill": .32}[s])
        moulding(b, [(a[0], low[s] - 0.5), (a[1], low[s] - 0.5), (a[1], low[s]), (a[0], low[s])], {"style": s, "depth": str(d), "lit": "true"}, tex=LIT, back=(2, 3), same="~style")
    # 벽기둥: 세로 홈이 있는 납작한 기둥. 위아래로 이어지면 받침과 머리가 사라진다
    w = {"style": "pilaster", "depth": str(d)}
    body = [(3, 16), (3, z(.55)), (4, z(.7)), (5, z(.7)), (5.6, z(.5)), (6.8, z(.5)), (7.4, z(.7)), (8.6, z(.7)), (9.2, z(.5)), (10.4, z(.5)), (11, z(.7)), (12, z(.7)), (13, z(.55)), (13, 16)]
    up, down = at(0, 1, 0, "~style", "f0"), at(0, -1, 0, "~style", "f0")
    for y0, y1, near in ((0, 16, And(up, down)), (4, 16, And(up, Not(down))), (0, 11.5, And(Not(up), down)), (4, 11.5, And(Not(up), Not(down)))):
        b.tile(Mesh().prism(body, y0, y1, "$m", "y", False, skip=(len(body) - 1,)), w, near)
    foot = Mesh().box(2, 0, z(.95), 14, 2.6, 16, "$m", skip="s").box(2.5, 2.6, z(.82), 13.5, 4, 16, "$m", skip="s")
    head = Mesh().box(2.6, 11.5, z(.8), 13.4, 12.6, 16, "$m", skip="s").box(2.2, 12.6, z(.9), 13.8, 14, 16, "$m", skip="s").box(1.6, 14, z(1), 14.4, 16, 16, "$m", skip="s")
    b.tile(foot, w, Not(down)).tile(head, w, Not(up))
    b.tile(Mesh().box(2.9, 0, 15.4, 1.75, 16, 16, LIT, 1, skip="sud").box(13.1, 0, 15.4, 14.25, 16, 16, LIT, 1, skip="sud"), dict(w, lit="true"))
    # 창문 테두리: 이웃이 있는 쪽으로 팔을 뻗고 모서리는 연귀로 만난다
    w = {"style": "casing", "depth": str(d)}
    c = [(4.5, 16), (4.5, z(.45)), (5.5, z(.62)), (6.5, z(.62)), (7.2, z(.9)), (8.8, z(.9)), (9.5, z(.62)), (10.5, z(.62)), (11.5, z(.45)), (11.5, 16)]
    L_, R_, U_, D_ = at(1, 0, 0, "~style", "f0"), at(-1, 0, 0, "~style", "f0"), at(0, 1, 0, "~style", "f0"), at(0, -1, 0, "~style", "f0")
    arm = {}                       # 팔 하나: 가운데에서 바깥까지. mitre = 45° 로 깎인 안쪽 끝
    for turn in range(4):
        for k in ("flat", "mitre", "mirror", "cap"):
            m = Mesh().prism(c, 8, 16, "$m", "y", "a" if k == "cap" else False, cut=(0, 0) if k in ("flat", "cap") else (1, 0) if k == "mitre" else (-1, 0), skip=(len(c) - 1,)) if k in ("flat", "cap") else \
                Mesh().prism([(x - 8, zz) for x, zz in c], 8, 16, "$m", "y", False, cut=(1, 0) if k == "mitre" else (-1, 0), skip=(len(c) - 1,))
            q = Mesh()
            for p, t, l, uv, kk in m.polys:
                if k in ("mitre", "mirror"): p = p + np.array([8, 0, 0])
                p = (p - [8, 8, 0]) @ rot("z", 90 * turn).T + [8, 8, 0]
                q.polys.append((p, t, l, uv, kk))
            arm[turn, k] = q
    dirs = [U_, R_, D_, L_]        # 90° 씩 돌린 순서 (위 → x 작은 쪽 → 아래 → x 큰 쪽)
    dirs = [U_, at(-1, 0, 0, "~style", "f0"), D_, at(1, 0, 0, "~style", "f0")]
    for t in range(4):
        me, nx, op, pv = dirs[t], dirs[(t + 1) & 3], dirs[(t + 2) & 3], dirs[(t + 3) & 3]
        b.tile(arm[t, "flat"], w, And(me, Or(op, And(nx, pv))))
        b.tile(arm[t, "mirror"], w, And(me, Not(op), Not(pv), nx))
        b.tile(arm[t, "mitre"], w, And(me, Not(op), Not(nx), pv))
        b.tile(arm[t, "cap"], w, And(me, Not(op), Not(nx), Not(pv)))
    lone = Mesh().add(arm[1, "flat"]).add(arm[3, "flat"])
    b.tile(lone, w, And(*[Not(x) for x in dirs]))
    b.tile(Mesh().box(3.8, 3.8, 15.3, 12.2, 12.2, 16, LIT, 1, skip="s"), dict(w, lit="true"))


# ==================================================================== 경사지붕

ROOF = {"red_tile": "roof/red_tile", "slate": "roof/slate", "gray_stone": "roof/gray_stone", "copper": "roof/copper", "oxidized": "roof/oxidized", "green_metal": "roof/green_metal", "wood": "roof/wood"}
TRIM = {"red_tile": "mat/terracotta", "slate": "mat/stone_dark", "gray_stone": "mat/stone", "copper": "mat/copper", "oxidized": "mat/oxidized", "green_metal": "mat/black_iron", "wood": "mat/walnut_dark"}
WALLS = {"red_tile": "wall/limestone", "slate": "wall/limestone", "gray_stone": "wall/limestone", "copper": "wall/sandstone", "oxidized": "wall/limestone", "green_metal": "wall/limestone", "wood": "mat/walnut"}
PITCH = {"gentle_low": (lambda t: t / 2, 0, 16, 4), "gentle_high": (lambda t: 8 + t / 2, 0, 16, 4), "normal": (lambda t: t, 0, 16, 5), "steep_low": (lambda t: 2 * t, 0, 8, 8), "steep_high": (lambda t: 2 * t - 16, 8, 16, 8)}
LOWER = {"gentle_low": (0, -1, -1, "gentle_high"), "gentle_high": (0, 0, -1, "gentle_low"), "normal": (0, -1, -1, "normal"), "steep_low": (0, -1, -1, "steep_high"), "steep_high": (0, -1, 0, "steep_low")}
SLOPES = "piece=slope/gable"


def roof_boxes(p):
    h, z0, z1, t = PITCH[p]
    out = []
    for i in range(4):
        a, c = z0 + (z1 - z0) * i / 4, z0 + (z1 - z0) * (i + 1) / 4
        out.append([0, max(0, h(a) - t), a, 16, max(0.5, min(16, h(c) - (h(c) - h(a)) * 0.25)), c])
    return out


shp = [dict(when={"piece": "flat"}, boxes=[[0, 0, 0, 16, 4, 16]])]
for p in PITCH:
    h = PITCH["steep_low" if p == "steep_high" else p][0]
    top = [min(16, h(2)), min(16, h(5)), min(16, h(8))]
    shp.append(dict(when={"piece": "ridge", "pitch": p}, boxes=[[0, 0, 0, 16, top[0], 16], [0, top[0], 3, 16, top[1], 13], [0, top[1], 6, 16, max(top[1] + 1, top[2]), 10]]))
    shp.append(dict(when={"piece": "gable", "pitch": p}, boxes=[[x[0], 0, *x[2:]] for x in roof_boxes(p)] + ([[0, 0, 8, 16, 16, 16]] if p == "steep_low" else [])))
    shp.append(dict(when={"pitch": p}, boxes=roof_boxes(p)))
b = Block("sloped_roof", "유럽식 경사지붕", "Sloped Roof", "decor_arch", sound="stone", map="red", particle="roof/red_tile",
          props={"facing": F, "piece": ["slope", "gable", "ridge", "flat"], "pitch": list(PITCH), "material": list(ROOF), "snow": ["none", "thin", "thick", "natural"]},
          defaults={"facing": "north", "piece": "slope", "pitch": "normal", "material": "red_tile", "snow": "none"}, tex={"$r": ("material", ROOF), "$t": ("material", TRIM), "$w": ("material", WALLS)}, shapes=shp,
          items=[{"piece": "slope", "pitch": "normal"}, {"piece": "slope", "pitch": "gentle_low"}, {"piece": "slope", "pitch": "gentle_high"}, {"piece": "slope", "pitch": "steep_low"}, {"piece": "slope", "pitch": "steep_high"}, {"piece": "gable"}, {"piece": "ridge"}, {"piece": "flat"}],
          tip=["앞쪽이 낮은 쪽입니다. 모서리·골·처마·옆면은 이웃을 보고 저절로 만들어집니다", "완만·급경사는 아래와 위 조각을 번갈아 놓습니다"])


def surface(p, lift0=0.0, lift1=None, z0=None, z1=None, tex="$r", x0=0, x1=16, cut=(0, 0)):
    """지붕면 한 장 (낮은 쪽 z0 → 높은 쪽 z1). 결의 아래가 낮은 쪽을 본다."""
    h, a, c, _ = PITCH[p]
    a, c = a if z0 is None else z0, c if z1 is None else z1
    lift1 = lift0 if lift1 is None else lift1
    pts = [(x0 + cut[0] * a, h(a) + lift0, a), (x0 + cut[0] * c, h(c) + lift1, c), (x1 + cut[1] * c, h(c) + lift1, c), (x1 + cut[1] * a, h(a) + lift0, a)]
    base, span = PITCH[p][1], PITCH[p][2] - PITCH[p][1]
    v = lambda t: 16 - (t - base) / span * 16
    off = 16 * math.ceil(max(0, v(a) - 16) / 16)
    uv = [(min(16, max(0, q[0])), max(0, min(16, v(q[2]) - (off if a < base else 0) + (0 if a >= base else 16 - 0)))) for q in pts] if a < base else [(q[0], v(q[2])) for q in pts]
    return Mesh().poly(pts, tex, uv=uv)


def slab(p, snow=0.0, z0=None, z1=None, **k):
    """지붕면과 밑면. snow > 0 이면 눈 (윗면만 + 낮은 쪽 도톰한 끝)."""
    h, a, c, t = PITCH[p]
    if snow:
        return surface(p, snow, z0=z0, z1=z1, tex="mat/snow", **k)
    m = surface(p, z0=z0, z1=z1, **k)
    a, c = a if z0 is None else z0, c if z1 is None else z1
    x0, x1 = k.get("x0", 0), k.get("x1", 16)
    cu = k.get("cut", (0, 0))
    m.poly([(x1 + cu[1] * a, h(a) - t, a), (x1 + cu[1] * c, h(c) - t, c), (x0 + cu[0] * c, h(c) - t, c), (x0 + cu[0] * a, h(a) - t, a)], "mat/walnut_dark")
    return m


def corners(mesh, when, extra=""):
    """지붕면 조각 하나를 곧은 자리·바깥 모서리(추녀)·안쪽 모서리(골)로 나눠 단다."""
    bl, br, fl, fr = at(0, 0, 1, "f1", "~pitch", SLOPES), at(0, 0, 1, "f3", "~pitch", SLOPES), at(0, 0, -1, "f1", "~pitch", SLOPES), at(0, 0, -1, "f3", "~pitch", SLOPES)
    b.tile(mesh, when, And(Not(bl), Not(br), Not(fl), Not(fr), extra))
    for near, turn, n, d in ((bl, 1, (1, 0, 1), 16), (br, 3, (-1, 0, 1), 0)):
        b.tile(mesh.clip(n, d).add(mesh.turned(turn).clip((-n[0], 0, -n[2]), -d)), when, And(near, Not(fl), Not(fr), extra))
    for near, turn, n, d in ((fl, 1, (-1, 0, -1), -16), (fr, 3, (1, 0, -1), 0)):
        b.tile(mesh.clip(n, d).add(mesh.turned(turn).clip((-n[0], 0, -n[2]), -d)), when, And(near, extra))       # 골이 추녀보다 먼저: 날개 지붕 밑에 큰 지붕의 줄이 남아 있어도 된다


def roll(path, r=1.7, tex="$t"):
    return Mesh().tube(path, r, tex, 6, caps=False)


BL, BR, FL, FR = (at(0, 0, 1, "f1", "~pitch", SLOPES), at(0, 0, 1, "f3", "~pitch", SLOPES), at(0, 0, -1, "f1", "~pitch", SLOPES), at(0, 0, -1, "f3", "~pitch", SLOPES))
rng = np.random.default_rng(5)
for p, (h, za, zc, T) in PITCH.items():
    w = {"piece": "slope|gable", "pitch": p}
    corners(slab(p), w)
    for s, n in (("thin", 1.0), ("thick", 3.2)):
        corners(slab(p, n), dict(w, snow=s))
    # 자연스러운 눈: 칸 가장자리의 두께는 같고(2) 안쪽만 네 가지로 다르다
    flat = And(*[Not(x) for x in (BL, BR, FL, FR)])
    for k in range(4):
        g = np.full((5, 5), 2.0)
        g[1:4, 1:4] = rng.uniform(1.1, 3.6, (3, 3))
        m = Mesh()
        for i in range(4):
            for j in range(4):
                xs, zs = (i * 4, i * 4 + 4), (za + (zc - za) * j / 4, za + (zc - za) * (j + 1) / 4)
                q = [(xs[0], h(zs[0]) + g[j][i], zs[0]), (xs[0], h(zs[1]) + g[j + 1][i], zs[1]), (xs[1], h(zs[1]) + g[j + 1][i + 1], zs[1]), (xs[1], h(zs[0]) + g[j][i + 1], zs[0])]
                m.poly(q[:3], "mat/snow").poly([q[0], q[2], q[3]], "mat/snow")
        b.tile(m, dict(w, snow="natural"), flat, k, 4)
    corners(slab(p, 2.0), dict(w, snow="natural"), Or(BL, BR, FL, FR))
    # 추녀마루와 골의 물받이
    ln = [(za, h(za)), (zc, h(zc))]
    b.tile(roll([(16 - t, y + 0.5, t) for t, y in ln]), w, And(BL, Not(FL), Not(FR))).tile(roll([(t, y + 0.5, t) for t, y in ln]), w, And(BR, Not(FL), Not(FR)))
    b.tile(Mesh().tube([(16 - t, y + 0.2, t) for t, y in ln], (2.2, 0.5), "$t", 6, caps=False), w, FL)
    b.tile(Mesh().tube([(t, y + 0.2, t) for t, y in ln], (2.2, 0.5), "$t", 6, caps=False), w, FR)
    # 처마: 더 낮은 칸이 없으면 3 만큼 내밀고 물받이 판을 단다
    if za == 0:
        lx, ly, lz, lp = LOWER[p]
        low = lambda k: at(*[(lx, ly, lz), (-lz, ly, lx), (-lx, ly, -lz), (lz, ly, -lx)][k], f"pitch={lp}", SLOPES)
        eave = And(Not(low(0)), Not(at(0, 0, -1)))
        side = lambda k: And(Not(low(k)), Not(at(*[(0, 0, -1), (1, 0, 0), (0, 0, 1), (-1, 0, 0)][k])))
        def lip(c0, c1):
            m = slab(p, z0=-3, z1=0, cut=(c0, c1))
            m.prism([(-3.1, h(-3) + 0.5), (-4.1, h(-3) + 0.5), (-4.1, h(-3) - T - 0.6), (-3.1, h(-3) - T - 0.6)], 0, 16, "$t", "x", True, cut=(c0, c1))
            return m
        def slip(n, c0, c1):
            return Mesh().prism([(-3.6, h(-3) + n * 0.2), (0, h(0)), (0, h(0) + n), (-3.6, h(-3) + n)], 0, 16, "mat/snow", "x", False, cut=(c0, c1), skip=(1,))
        for c0, c1, near in ((0, 0, And(Not(BL), Not(BR))), (0, -1, BL), (1, 0, BR)):
            b.tile(lip(c0, c1), w, And(eave, near))
            for s, n in (("thin", 1.0), ("thick", 3.2), ("natural", 2.0)): b.tile(slip(n, c0, c1), dict(w, snow=s), And(eave, near))
        for turn, near, c0, c1 in ((1, BL, 1, 0), (3, BR, 0, -1)):
            b.tile(lip(c0, c1).turned(turn), w, And(side(turn), near))
            for s, n in (("thin", 1.0), ("thick", 3.2), ("natural", 2.0)): b.tile(slip(n, c0, c1).turned(turn), dict(w, snow=s), And(side(turn), near))
    else:
        eave = "&(0,0,0;!(0,0,0))"
    # 옆 끝: 널(박공널)로 막는다
    for sgn, x0, x1, near in ((1, 16, 17.6, And(Not(at(1, 0, 0)), Not(BL), Not(FR))), (-1, -1.6, 0, And(Not(at(-1, 0, 0)), Not(BR), Not(FL)))):
        for zz, c in ((za, Not(eave)), (-4.1, eave)) if za == 0 else ((za, ""),):
            b.tile(Mesh().prism([(zz, h(zz) + 1), (zc, h(zc) + 1), (zc, h(zc) - T - 1), (zz, h(zz) - T - 1)], x0, x1, "$t", "x", True), w, And(near, c))
    # 박공 채움: 지붕면 아래를 벽으로 메운다
    g = Mesh().prism([(za, 0), (za, max(0.01, h(za) - T)), *([(T * (zc - za) / (h(zc) - h(za)) + za if h(za) < T else za, 0.0)] if False else []), (zc, h(zc) - T), (zc, 0)], 0.02, 15.98, "$w", "x", True, skip=())
    if p == "steep_low": g.box(0.02, 0, 8, 15.98, 16, 16, "$w")
    b.tile(g, {"piece": "gable", "pitch": p})
    # 등을 맞댄 두 경사면의 용마루 (북·동을 보는 쪽이 한 번만 그린다)
    if zc == 16:
        b.tile(roll([(0, h(16) + 0.4, 16), (16, h(16) + 0.4, 16)]), dict(w, facing="north|east"), at(0, 0, 1, "f2", "~pitch", SLOPES))
    # 용마루 조각
    q = "steep_low" if p == "steep_high" else p
    hq, qa, _, Tq = PITCH[q]
    lx, ly, lz, lp = LOWER[q]
    lowf = lambda k: at(*[(lx, ly, lz), (-lz, ly, lx), (-lx, ly, -lz), (lz, ly, -lx)][k], f"f{k}", f"pitch={lp}", SLOPES)
    wr = {"piece": "ridge", "pitch": p}
    for sgn in (1, -1):                    # 왼쪽 절반, 오른쪽 절반
        half = lambda m: m.clip((-sgn, 0, 0), -8 * sgn)
        k = 1 if sgn > 0 else 3
        hip = And(Not(at(sgn, 0, 0, "piece=ridge")), lowf(k))
        n = (sgn, 0, 1), (16 if sgn > 0 else 0)
        for sn, kw in ((0, {}), (1.0, {"snow": "thin"}), (3.2, {"snow": "thick"}), (2.0, {"snow": "natural"})):
            side_ = slab(q, sn, z1=8)
            two = Mesh().add(side_).add(side_.turned(2))
            b.tile(half(two), dict(wr, **kw), Not(hip))
            b.tile(half(Mesh().add(side_.clip(*n)).add(side_.clip((-sgn, 0, 1), 0 if sgn > 0 else 16).turned(2)).add(side_.turned(k).clip((-sgn, 0, -1), -16 if sgn > 0 else 0).clip((-sgn, 0, 1), 0 if sgn > 0 else 16))), dict(wr, **kw), hip)
        top = hq(8) + 0.4
        b.tile(roll([(8, top, 8), (8 + 8 * sgn, top, 8)]), wr, Not(hip))
        b.tile(roll([(8, top, 8), (8 + 8 * sgn, hq(0) + 0.4, 0)]).add(roll([(8, top, 8), (8 + 8 * sgn, hq(0) + 0.4, 16)])).add(Mesh().ball((8, top + 0.6, 8), 2.4, "$t", 8, 5)), wr, hip)
        end = [(0, hq(0) + 1), (8, hq(8) + 1), (16, hq(0) + 1), (16, hq(0) - Tq - 1), (8, hq(8) - Tq - 1), (0, hq(0) - Tq - 1)]
        rake = Mesh()
        for i in (0, 1):
            seg = [end[i], end[i + 1], end[4 - i], end[5 - i]]
            rake.prism(seg, *((16, 17.6) if sgn > 0 else (-1.6, 0)), "$t", "x", True)
        b.tile(rake, wr, And(Not(at(sgn, 0, 0)), Not(lowf(k))))
# 평면 지붕
w = {"piece": "flat"}
b.tile(Mesh().box(0, 0, 0, 16, 4, 16, "$r", skip="nsweud").poly([(0, 4, 0), (0, 4, 16), (16, 4, 16), (16, 4, 0)], "$r", uv=[(0, 0), (0, 16), (16, 16), (16, 0)]).poly([(0, 0, 16), (0, 0, 0), (16, 0, 0), (16, 0, 16)], "mat/walnut_dark"), w)
for k in range(4):
    side = at(*[(0, 0, -1), (1, 0, 0), (0, 0, 1), (-1, 0, 0)][k])
    b.tile(Mesh().box(0, -0.6, -1.2, 16, 5, 0, "$t").turned(k), w, Not(side))
for s, n in (("thin", 1), ("thick", 3.2), ("natural", 2)): b.tile(Mesh().box(0, 4, 0, 16, 4 + n, 16, "mat/snow", skip="d"), dict(w, snow=s))


# ==================================================================== 조립식 기둥

COL = {"marble": "wall/white_marble", "sandstone": "wall/sandstone", "limestone": "wall/limestone", "black_stone": "wall/black_stone", "walnut": "mat/walnut"}
b = Block("classical_column", "고전 기둥", "Classical Column", "decor_arch", sound="stone", map="white", particle="wall/white_marble", props={"shape": ["round", "fluted", "square"], "material": list(COL), "gold": B, "piece": ["auto", "shaft", "base", "capital"]},
          defaults={"shape": "fluted", "material": "marble", "gold": "true", "piece": "auto"}, tex={"$m": ("material", COL), "$g": ("gold", {"true": "mat/gold", "false": None})},
          shapes=steps((2, 0, 2, 14, 16, 14)), items=[{"shape": "fluted"}, {"shape": "round"}, {"shape": "square"}], tip=["쌓으면 맨 아래에 받침, 맨 위에 머리가 저절로 생깁니다"])
UP, DN = at(0, 1, 0), at(0, -1, 0)
for s in ("round", "fluted", "square"):
    r = 5.4
    def shaft(y0, y1):
        if s == "square":
            m = Mesh()
            prof = [(2.8, 4), (2.8, 12), (4, 13.2), (12, 13.2), (13.2, 12), (13.2, 4), (12, 2.8), (4, 2.8)]
            return m.prism(prof, y0, y1, "$m", "y", False)
        return Mesh().lathe([(y0, r), (y1, r)], "$m", 24 if s == "fluted" else 16, (8, 8), flute=0.11 if s == "fluted" else 0, caps=False)
    base = Mesh().box(0.6, 0, 0.6, 15.4, 2.4, 15.4, "$m").lathe([(2.4, 7.2), (3.2, 7.4), (4, 7), (4.4, 6.2), (5, 6.0), (5.6, 6.3), (6.2, 5.9)], "$m", 16, (8, 8))
    base.lathe([(4.35, 6.25), (4.9, 6.12)], "$g", 16, (8, 8), caps=False)
    cap = Mesh().lathe([(9.6, 5.6), (10.1, 6.1), (10.7, 5.7)], "$g", 16, (8, 8), caps=False).lathe([(10.7, 5.5), (12, 5.8), (13.4, 7.2), (13.9, 7.4)], "$m", 16, (8, 8)).box(0.4, 13.9, 0.4, 15.6, 16, 15.6, "$m")
    for i in range(8):             # 잎 장식
        a = 2 * math.pi * i / 8 + math.pi / 8
        c, d = math.cos(a), math.sin(a)
        cap.tube([(8 + c * 5.5, 10.6, 8 + d * 5.5), (8 + c * 6.6, 12.2, 8 + d * 6.6), (8 + c * 7.9, 13.3, 8 + d * 7.9), (8 + c * 7.6, 12.6, 8 + d * 7.6)], [(1.5, .4), (1.6, .4), (1.0, .4), (.3, .3)], "$g", 5)
    for piece, up, dn in (("auto", UP, DN), ("shaft", None, None), ("base", UP, None), ("capital", None, DN)):
        w = {"shape": s, "piece": piece}
        lowq, topq = piece == "base" or piece == "auto", piece == "capital" or piece == "auto"
        bc = Not(DN) if piece == "auto" else ""
        tc = Not(UP) if piece == "auto" else ""
        if piece == "shaft": b.tile(shaft(0, 16), w); continue
        if piece == "base": b.tile(shaft(6, 16), w).tile(base, w); continue
        if piece == "capital": b.tile(shaft(0, 10.7), w).tile(cap, w); continue
        b.tile(shaft(0, 16), w, And(UP, DN)).tile(shaft(6, 16), w, And(UP, Not(DN))).tile(shaft(0, 10.7), w, And(Not(UP), DN)).tile(shaft(6, 10.7), w, And(Not(UP), Not(DN)))
        b.tile(base, w, bc).tile(cap, w, tc)


# ==================================================================== 난간 (평지·계단)

RAIL = ["iron", "gold", "stone", "wood", "brass_bars", "deco", "glass"]
b = Block("balcony_railing", "발코니·계단 난간", "Balcony Railing", "decor_arch", kind="railing", sound="metal", map="gold", particle="mat/gold",
          props={"facing": F, "slope": ["flat", "up_left", "up_right"], "design": RAIL, "snowy": B}, defaults={"facing": "north", "slope": "flat", "design": "brass_bars", "snowy": "false"},
          shapes=[dict(boxes=[[0, 0, 0.5, 16, 16, 3.5]], collision=[[0, 0, 0.5, 16, 24, 3.5]])], items=[{"design": d} for d in RAIL],
          tip=["앞쪽이 바깥(낭떠러지)입니다. 모서리와 끝 기둥은 저절로 생깁니다", "계단 위에서는 기울기를 '왼쪽으로 오름·오른쪽으로 오름'으로 바꾸면 손잡이 높이가 맞습니다"])
LOOK = {  # 손잡이, 기둥, 살 재질
    "iron": ("mat/black_iron", "mat/black_iron"), "gold": ("mat/gold", "mat/gold"), "stone": ("wall/limestone", "wall/limestone"), "wood": ("mat/walnut", "mat/walnut"), "brass_bars": ("mat/brass", "mat/brass"), "deco": ("mat/black_iron", "mat/gold"), "glass": ("mat/brass", "mat/brass")}
Z = 2.0


def handrail(d, x0, x1, y0, y1, c0=0, c1=0):
    """손잡이: (x0,y0) → (x1,y1) 가 윗면의 높이. c0·c1 = 모서리 연귀 (z 비례)."""
    t = LOOK[d][0]
    wide, high = {"stone": (1.7, 2.6), "wood": (1.5, 2.2)}.get(d, (1.1, 1.6))
    prof = [(Z - wide, -high), (Z - wide, -0.6), (Z - wide * 0.6, 0), (Z + wide * 0.6, 0), (Z + wide, -0.6), (Z + wide, -high)]
    A = [(x0 + c0 * (z - Z), y + y0, z) for z, y in prof]
    C = [(x1 + c1 * (z - Z), y + y1, z) for z, y in prof]
    m, n = Mesh(), len(prof)
    for i in range(n): m.poly([A[i], A[(i + 1) % n], C[(i + 1) % n], C[i]], t)
    return m, A, C, t


def rail(d, x0, x1, y0=18, y1=18, c0=0, c1=0, end0=False, end1=False):
    m, A, C, t = handrail(d, x0, x1, y0, y1, c0, c1)
    if end0: m.poly(A[::-1], t)
    if end1: m.poly(C, t)
    return m


def bars(d, x0, x1, foot, top, slope):
    """x0~x1 사이의 살. foot(x), top(x) = 바닥과 손잡이 밑면의 높이."""
    m, t = Mesh(), LOOK[d][1]
    xs = [x for x in np.arange(2, 16, 4) if x0 <= x < x1]
    if d == "stone":
        for x in [q for q in (4, 12) if x0 <= q < x1]:
            f, h = foot(x), top(x) - foot(x)
            m.lathe([(f, 1.5), (f + 0.09 * h, 1.5), (f + 0.12 * h, 0.8), (f + 0.36 * h, 1.75), (f + 0.62 * h, 0.9), (f + 0.84 * h, 0.7), (f + 0.88 * h, 1.4), (f + h, 1.5)], t, 8, (x, Z), caps=False)
    elif d == "wood":
        for x in xs:
            f, u = foot(x), top(x)
            m.box(x - .7, f, Z - .7, x + .7, u, Z + .7, t, skip="du")
            m.box(x - .95, f + (u - f) * .4, Z - .95, x + .95, f + (u - f) * .55, Z + .95, t)
    elif d == "glass":
        a, c = max(x0, x0 + 0.02), x1
        m.poly([(a, top(a), Z - .25), (a, foot(a) + 1, Z - .25), (c, foot(c) + 1, Z - .25), (c, top(c), Z - .25)][::-1], "mat/pane").poly([(a, top(a), Z + .25), (a, foot(a) + 1, Z + .25), (c, foot(c) + 1, Z + .25), (c, top(c), Z + .25)], "mat/pane")
        for x in [q for q in (4, 12) if x0 <= q < x1]: m.box(x - .8, foot(x), Z - .6, x + .8, foot(x) + 2, Z + .6, "mat/brass")
    elif d == "deco":
        for x in xs:
            m.box(x - .35, foot(x), Z - .35, x + .35, top(x), Z + .35, "mat/black_iron", skip="du")
        for x in [q for q in (0, 8) if x0 <= q < x1]:      # 계단꼴 금 장식
            for k in range(3):
                lo, hi = foot(x + 4) + 2.5 + k * 1.4, top(x + 4) - 1.6 - k * 1.8
                if hi - lo > 1: m.box(x + 1.2 + k, lo, Z - .5 - k * .08, x + 1.7 + k, hi, Z + .5 + k * .08, "mat/gold").box(x + 6.3 - k, lo, Z - .5 - k * .08, x + 6.8 - k, hi, Z + .5 + k * .08, "mat/gold")
    else:
        for i, x in enumerate(xs):
            f, u = foot(x), top(x)
            r = 0.32 if d == "brass_bars" else 0.42
            if d == "gold":        # 배가 부른 살
                m.tube([(x, f, Z), (x, f + (u - f) * .18, Z - .9), (x, f + (u - f) * .42, Z - 1.15), (x, f + (u - f) * .72, Z - .2), (x, u, Z)], r, t, 5, caps=False)
            else:
                m.box(x - r, f, Z - r, x + r, u, Z + r, t, skip="du")
            if d == "iron" and i % 2 == 0:
                c, k = (f + u) / 2, 1.5
                m.tube([(x + 2 + math.cos(a) * k, c + math.sin(a) * k * 1.25, Z) for a in np.linspace(0, 2 * math.pi, 9)], 0.28, t, 4, caps=False, up=(0, 0, 1))
            if d == "gold": m.ball((x, f + (u - f) * .5, Z - 1.0), 0.75, t, 6, 4)
    return m


def post(d, x, y0=0, y1=20, z=Z):
    p, _ = LOOK[d]
    r = {"stone": 2, "wood": 1.7}.get(d, 1.25)
    m = Mesh().box(x - r, y0, z - r, x + r, y1 - 1, z + r, p, skip="d").box(x - r - .4, y0, z - r - .4, x + r + .4, y0 + 1.6, z + r + .4, p, skip="d").box(x - r - .35, y1 - 1, z - r - .35, x + r + .35, y1, z + r + .35, p)
    if d in ("iron", "gold", "deco", "brass_bars"): m.ball((x, y1 + 1, z), 1.3, "mat/gold" if d != "brass_bars" else "mat/brass", 8, 5)
    elif d == "stone": m.lathe([(y1, 1.2), (y1 + .5, 1.8), (y1 + 1.6, 1.5), (y1 + 2.2, .2)], p, 8, (x, z), caps=False)
    return m


for d in RAIL:
    w = {"design": d, "slope": "flat"}
    high = {"stone": 2.6, "wood": 2.2}.get(d, 1.6)
    foot, top = (lambda x: 3.4), (lambda x: 18 - high + 0.05)
    for side in (0, 1):                    # 0 = 왼쪽 절반 (x 8~16)
        s = 1 if side == 0 else -1
        mir = (lambda m: m) if side == 0 else (lambda m: m.mirrored())
        near_same, next_up, next_dn = at(s, 0, 0, "f0", "slope=flat"), at(s, 1, 0, "f0", "slope=up_left" if side == 0 else "slope=up_right"), at(s, 0, 0, "f0", "slope=up_right" if side == 0 else "slope=up_left")
        toward, away = ("f1", "f3") if side == 0 else ("f3", "f1")
        outer = at(0, 0, 1, toward, "slope=flat")                       # 뒤 이웃이 옆을 본다: 이 칸이 모서리
        inner = at(s, 0, -1, away, "slope=flat")                        # 가운데가 빈 회랑의 안쪽 모서리
        meets = Or(near_same, next_up, next_dn)
        def half(x1, c1=0, end=False, bx=None):
            m = rail(d, 8, x1, c1=c1, end1=end)
            if d != "glass": m.add(Mesh().box(8, 2, Z - .55, x1 - (0.6 if end else 0), 3.4, Z + .55, LOOK[d][0], skip="w" + ("" if end else "e")))
            m.add(bars(d, 8, bx or min(x1, 16), foot, top, False))
            return m
        b.tile(mir(half(16)), w, And(Not(outer), near_same))
        b.tile(mir(half(16).add(post(d, 14.6))), w, And(Not(outer), Not(near_same), Or(next_up, next_dn)))
        b.tile(mir(half(16, end=True, bx=13).add(post(d, 14.2))), w, And(Not(outer), Not(meets), Not(inner)))
        b.tile(mir(half(18, c1=1, bx=16).add(post(d, 18) if side == 0 else Mesh())), w, And(Not(outer), Not(meets), inner))
        # 바깥 모서리: 앞 난간이 옆 난간으로 꺾인다
        turn = rail(d, 2, 16, c0=-1) if False else Mesh()
        side_run = rail(d, 0, 14, c1=0).polys
        q = rail(d, 2, 16, c0=0)
        q.add(bars(d, 5, 16, foot, top, False))
        if d != "glass": q.add(Mesh().box(2, 2, Z - .55, 16, 3.4, Z + .55, LOOK[d][0], skip="we"))
        # q: 앞 난간의 왼쪽 끝 조각을 돌리면 왼쪽 난간이 된다 (앞을 왼쪽으로)
        sideways = q.turned(1)
        b.tile(mir(half(14, bx=13).add(post(d, 14)).add(sideways)), w, outer)
    b.tile(Mesh().box(0, 18, Z - 1.4, 16, 19.4, Z + 1.4, "mat/snow", skip="dwe"), dict(w, snowy="true"))
    # 비탈: 왼쪽으로 오름. 손잡이 윗면 y = x + 2 → 아래 평지(18)와 위 평지(18)에 정확히 닿는다
    up = Mesh().add(rail(d, 0, 16, 2, 18))
    up.add(bars(d, 0, 16, lambda x: -8.0 if x < 8 else 0.0, lambda x: x + 2 - high * 1.25, True) if d != "glass" else bars(d, 0, 16, lambda x: x - 9.0, lambda x: x + 2 - high, True))
    lo_ok, hi_ok = Or(at(-1, -1, 0, "f0", "slope=up_left"), at(-1, -1, 0, "f0", "slope=flat")), Or(at(1, 1, 0, "f0", "slope=up_left"), at(1, 0, 0, "f0", "slope=flat"))
    lo_or, hi_or = Or(at(1, -1, 0, "f0", "slope=up_right"), at(1, -1, 0, "f0", "slope=flat")), Or(at(-1, 1, 0, "f0", "slope=up_right"), at(-1, 0, 0, "f0", "slope=flat"))
    lowp, highp = post(d, 1.6, -8, 6), post(d, 14.4, 0, 20)
    snow = Mesh().prism([(Z - 1.4, 0), (Z + 1.4, 0), (Z + 1.4, 1.3), (Z - 1.4, 1.3)], 0, 16, "mat/snow", "x", False, skip=(0,))
    for i, (p, t, l, uv, k) in enumerate(snow.polys): snow.polys[i] = (np.stack([p[:, 0], p[:, 1] + p[:, 0] + 2, p[:, 2]], 1), t, l, uv, k)
    for sl, m, lo, hi, a, c in (("up_left", lambda q: q, lo_ok, hi_ok, lowp, highp), ("up_right", lambda q: q.mirrored(), lo_or, hi_or, lowp, highp)):
        w = {"design": d, "slope": sl}
        b.tile(m(up), w).tile(m(a), w, Not(lo)).tile(m(c), w, Not(hi)).tile(m(snow), dict(w, snowy="true"))


# ==================================================================== 대계단

STAIR = {"black_marble": "wall/black_marble", "ivory_marble": "wall/ivory_marble", "walnut": "mat/walnut"}
RUN = {"none": None, "burgundy": "mat/velvet_burgundy", "emerald": "mat/velvet_emerald", "navy": "mat/velvet_navy"}
b = Block("grand_stair", "대계단", "Grand Stair", "decor_casino", sound="stone", map="black", particle="wall/black_marble", light=6, light_prop="lit",
          props={"facing": F, "piece": ["stair", "landing"], "material": list(STAIR), "runner": list(RUN), "rods": B, "lit": B}, defaults={"facing": "north", "piece": "stair", "material": "black_marble", "runner": "burgundy", "rods": "true", "lit": "false"},
          tex={"$m": ("material", STAIR), "$c": ("runner", RUN), "$n": ("material", {"black_marble": "mat/gold", "ivory_marble": "mat/gold", "walnut": "mat/brass"})},
          shapes=[dict(when={"piece": "stair"}, boxes=[[0, 0, 0, 16, 8, 16], [0, 8, 8, 16, 16, 16]]), dict(boxes=[[0, 0, 0, 16, 16, 16]])],
          items=[{"piece": "stair", "runner": "burgundy"}, {"piece": "stair", "runner": "none"}, {"piece": "landing", "runner": "burgundy"}, {"piece": "landing", "runner": "none"}],
          tip=["앞쪽이 낮은 쪽입니다. 옆으로 이으면 카펫 금테는 전체의 양끝에만 생깁니다", "한 칸에 반 칸씩 두 번 올라 점프 없이 오릅니다"])
RUNNERS = "runner=burgundy/emerald/navy"
same = lambda x, y, z_, *c: at(x, y, z_, *c)
ST, LA = {"piece": "stair"}, {"piece": "landing"}
WITH = {"runner": "burgundy|emerald|navy"}
body = Mesh()
for y, z0 in ((0, 0), (8, 8)):
    body.box(0, y, z0 + .8, 16, y + 6.6, 16, "$m", skip="weuds").box(0, y + 6.6, z0, 16, y + 8, 16, "$m", skip="wesu")      # 챌판, 앞으로 나온 디딤판
    body.poly([(0, y + 8, z0), (0, y + 8, 8.8 if y == 0 else 16), (16, y + 8, 8.8 if y == 0 else 16), (16, y + 8, z0)], "$m")
body.poly([(0, 0, 16), (0, 0, 0.8), (16, 0, 0.8), (16, 0, 16)], "$m").poly([(0, 0.03, 0), (0, 0.03, .8), (16, 0.03, .8), (16, 0.03, 0)], "$m")
b.tile(body, ST)
b.tile(Mesh().poly([(16, 16, 16), (16, 0, 16), (0, 0, 16), (0, 16, 16)][::-1], "$m"), ST, Not(at(0, 0, 1)))
side = Mesh().poly([(16, 0, 16), (16, 0, 0.8), (16, 6.6, 0.8), (16, 6.6, 16)], "$m").poly([(16, 6.6, 16), (16, 6.6, 0), (16, 8, 0), (16, 8, 16)], "$m").poly([(16, 8, 16), (16, 8, 8.8), (16, 14.6, 8.8), (16, 14.6, 16)], "$m").poly([(16, 14.6, 16), (16, 14.6, 8), (16, 16, 8), (16, 16, 16)], "$m")
b.tile(side, ST, Not(at(1, 0, 0))).tile(side.mirrored(), ST, Not(at(-1, 0, 0)))
land = Mesh().box(0, 0, 0, 16, 16, 16, "$m", skip="nswe")
b.tile(land, LA)
DIRS = [(0, 0, -1), (1, 0, 0), (0, 0, 1), (-1, 0, 0)]
nose = Mesh().box(0, 0, .8, 16, 14.6, 1.6, "$m", skip="weuds").box(0, 14.6, 0, 16, 16, .8, "$m", skip="wesu").poly([(0, 14.6, 0), (16, 14.6, 0), (16, 14.6, 0.8), (0, 14.6, 0.8)], "$m")
b.tile(nose, LA, Not(at(0, 0, -1)))        # 앞쪽 끝만 계단처럼 앞으로 나온다
b.tile(Mesh().poly([(16, 16, 16), (16, 0, 16), (0, 0, 16), (0, 16, 16)][::-1], "$m"), LA, Not(at(0, 0, 1)))
for k, z0 in ((1, 0), (3, 0), (1, .8), (3, .8)):
    m = Mesh().poly([(16, 0, 16), (16, 0, z0), (16, 14.6, z0), (16, 14.6, 16)], "$m").poly([(16, 14.6, 16), (16, 14.6, 0), (16, 16, 0), (16, 16, 16)], "$m")
    b.tile(m if k == 1 else m.mirrored(), LA, And(Not(at(*DIRS[k])), Not(at(0, 0, -1)) if z0 else at(0, 0, -1)))
H = 0.5                                    # 카펫 두께
for sgn in (1, -1):
    go = at(sgn, 0, 0, RUNNERS)
    mir = (lambda m: m) if sgn > 0 else (lambda m: m.mirrored())
    for wide, near in ((16, go), (13.2, Not(go))):
        m, g = Mesh(), Mesh()
        for y, z0 in ((0, 0), (8, 8)):
            m.poly([(8, y + 8 + H, z0 - H), (8, y + 8 + H, z0 + 8.8 - H), (wide, y + 8 + H, z0 + 8.8 - H), (wide, y + 8 + H, z0 - H)], "$c")
            m.poly([(wide, y + 8 + H, z0 - H), (wide, y + 6.2, z0 - H), (8, y + 6.2, z0 - H), (8, y + 8 + H, z0 - H)], "$c").poly([(wide, y + 6.2, z0 - H), (wide, y + 6.2, z0 + .8 - H), (8, y + 6.2, z0 + .8 - H), (8, y + 6.2, z0 - H)], "$c")
            m.poly([(wide, y + 6.2, z0 + .8 - H), (wide, y + H * (y > 0), z0 + .8 - H), (8, y + H * (y > 0), z0 + .8 - H), (8, y + 6.2, z0 + .8 - H)], "$c")
            if wide < 16:                  # 카펫 전체의 바깥 끝에만 금띠
                g.box(wide, y + 8, z0 - H - .05, wide + .9, y + 8 + H + .08, z0 + 8.8 - H, "$n", skip="d").box(wide, y + 6.2, z0 - H - .05, wide + .9, y + 8, z0 - H + .5, "$n").box(wide, y, z0 + .8 - H - .05, wide + .9, y + 6.2, z0 + .8 + .3, "$n", skip="d")
        b.tile(mir(m.add(g)), dict(ST, **WITH), near)
        rod = Mesh()
        for y, z0 in ((0, 0), (8, 8)):
            e = 16 if wide == 16 else 14.6
            rod.tube([(8, y + 1.1, z0 - .1), (e, y + 1.1, z0 - .1)], .42, "mat/brass", 6, caps=False)
            if wide < 16: rod.ball((14.7, y + 1.1, z0 - .1), .85, "mat/brass", 6, 4)
        b.tile(mir(rod), dict(ST, rods="true", **WITH), near)
        # 참의 카펫
        m = Mesh().poly([(8, 16 + H, 0), (8, 16 + H, 16), (wide, 16 + H, 16), (wide, 16 + H, 0)], "$c")
        if wide < 16: m.box(wide, 16, 0, wide + .9, 16 + H + .08, 16, "$n", skip="dns")
        b.tile(mir(m), dict(LA, **WITH), near)
        f = Mesh().poly([(wide, 16 + H, -H), (wide, 14.2, -H), (8, 14.2, -H), (8, 16 + H, -H)], "$c").poly([(8, 16 + H, -H), (8, 16 + H, 0), (wide, 16 + H, 0), (wide, 16 + H, -H)], "$c").poly([(8, 14.2, -H), (wide, 14.2, -H), (wide, 14.2, 0), (8, 14.2, 0)][::-1], "$c")
        if wide < 16: f.box(wide, 14.2, -H - .05, wide + .9, 16 + H + .08, 0, "$n", skip="s")
        b.tile(mir(f), dict(LA, **WITH), And(near, Not(at(0, 0, -1)), at(0, -1, -1, "piece=stair")))
b.tile(Mesh().box(0, 5.8, .04, 16, 6.15, .26, LIT, 1, skip="we").box(0, 13.8, 8.04, 16, 14.15, 8.26, LIT, 1, skip="we"), dict(ST, lit="true"))


# ==================================================================== 회랑 앞면 마감과 받침

FAS = {"walnut": "mat/walnut", "black_marble": "wall/black_marble", "burgundy": "mat/velvet_burgundy"}
b = Block("gallery_fascia", "회랑 앞면 마감", "Gallery Fascia", "decor_casino", place="wall", collision="none", sound="wood", map="gold", particle="mat/walnut", light=9, light_prop="lit", toggle="lit",
          props={"facing": F, "material": list(FAS), "piece": ["band", "mount"], "lit": B}, defaults={"facing": "north", "material": "walnut", "piece": "band", "lit": "true"}, tex={"$m": ("material", FAS)},
          shapes=steps((0, 0, 12, 16, 16, 16)), items=[{"material": m} for m in FAS] + [{"piece": "mount"}], tip=["2층 바닥의 잘린 면에 붙입니다. 모서리와 끝은 저절로 이어집니다", "'간판 받침'은 네온사인을 앞에 띄워 달 수 있는 금속 받침이 나온 조각입니다"])
band = [(16, 0), (13, 0), (12.6, .6), (12.6, 2.2), (13.2, 3), (14.2, 3.2), (14.2, 12.6), (13, 13), (12, 14), (12, 15.4), (12.6, 16), (16, 16)]
tx = ["mat/brass"] * 5 + ["$m"] + ["mat/brass"] * 6
moulding(b, band, {}, texs=tx, tex="mat/brass", back=(len(band) - 1,))
moulding(b, [(15.6, -.5), (13.6, -.5), (13.6, 0), (15.6, 0)], {"lit": "true"}, tex=LIT, back=(2, 3))
gild = Mesh().box(1.2, 4.2, 14, 14.8, 4.7, 14.3, "mat/brass").box(1.2, 11.1, 14, 14.8, 11.6, 14.3, "mat/brass").box(1.2, 4.7, 14, 1.7, 11.1, 14.3, "mat/brass").box(14.3, 4.7, 14, 14.8, 11.1, 14.3, "mat/brass")
b.tile(gild, {"piece": "band"}, And(*[Not(at(0, 0, -1, f)) for f in ("f1", "f3")]))
b.tile(Mesh().box(3, 6.5, 10, 5, 8.5, 14.4, "mat/brass").box(11, 6.5, 10, 13, 8.5, 14.4, "mat/brass").box(1, 6.9, 9.4, 15, 8.1, 10, "mat/brass"), {"piece": "mount"})

BRK = {"marble": "wall/white_marble", "black_marble": "wall/black_marble", "walnut": "mat/walnut", "brass": "mat/brass"}
b = Block("gallery_bracket", "회랑 하부 받침", "Gallery Bracket", "decor_casino", place="wall", collision="none", sound="stone", map="gold", particle="mat/walnut", props={"facing": F, "style": ["scroll", "deco"], "material": list(BRK), "reach": ["1", "2", "3"], "drop": ["1", "2", "3"], "gold": B},
          defaults={"facing": "north", "style": "scroll", "material": "walnut", "reach": "2", "drop": "2", "gold": "true"}, tex={"$m": ("material", BRK), "$g": ("gold", {"true": "mat/gold", "false": None})}, shapes=steps((4, 0, 0, 12, 16, 16)),
          items=[{"style": "scroll"}, {"style": "deco"}], tip=["놓은 칸이 맨 위 안쪽입니다. 내밀기는 앞으로, 내리기는 아래로 뻗습니다", "통행을 막지 않게 부딪히지 않습니다"])
for st in ("scroll", "deco"):
    for rc in (1, 2, 3):
        for dr in (1, 2, 3):
            R, V, w = rc * 16 - 1.5, dr * 16 - 1, {"style": st, "reach": str(rc), "drop": str(dr)}
            m, g = Mesh(), Mesh()
            top, z0 = 16, 16
            m.box(4, top - 2.6, z0 - R, 12, top, z0, "$m", skip="s")                       # 윗판
            g.box(3.6, top - 3.3, z0 - R - .4, 12.4, top - 2.56, z0, "$g", skip="s")          # 나무에 살짝 물려 겹친 면이 없다
            m.box(4.6, top - V, z0 - 2.4, 11.4, top - 2.6, z0, "$m", skip="su")            # 벽판
            g.box(4.2, top - V - 1.6, z0 - 3, 11.8, top - V, z0, "$g", skip="s")
            a, c = R - 3.2, V - 4.2                                                         # 안쪽 채움의 크기
            if st == "scroll":
                pts = [(a * (1 - math.sin(t)) , c * (1 - math.cos(t))) for t in np.linspace(0, math.pi / 2, 9)]     # 오목한 1/4 곡선
                out = [(z0 - 2.4 - x, top - 2.6 - y) for x, y in pts]
                for i in range(8):
                    q = [(z0 - 2.4, out[i][1]), out[i], out[i + 1], (z0 - 2.4, out[i + 1][1])]
                    m.prism(q, 5.4, 10.6, "$m", "x", True, skip=(0, 2, 3) if i else (3,))
                g.tube([(8, y, z - .2) for z, y in out], (1.0, .45), "$g", 6, up=(1, 0, 0))
                for (z, y), r in ((out[0], min(3.2, a * .3 + 1.2)), (out[-1], min(2.6, a * .25 + 1))):
                    zz, yy = (z + r * .6, y - r * .9) if (z, y) == out[0] else (z - r * .7, y + r * .7)
                    sp = [(4.4, yy + math.sin(t) * r * (1 - t / 14), zz + math.cos(t) * r * (1 - t / 14)) for t in np.linspace(0, 11, 23)]
                    for x in (4.9, 11.1): g.tube([(x, p[1], p[2]) for p in sp], .5, "$g", 5)
                    m.poly([(5.0, yy + math.sin(t) * r * .9, zz + math.cos(t) * r * .9) for t in np.linspace(0, 2 * math.pi, 11)[:-1]], "$m").poly([(11.0, yy + math.sin(t) * r * .9, zz + math.cos(t) * r * .9) for t in np.linspace(0, 2 * math.pi, 11)[:-1]][::-1], "$m")
            else:
                n = 2 + rc + dr // 2
                for i in range(n):
                    z1, y1 = z0 - 2.4 - a * (1 - i / n), top - 2.6 - c * (i + 1) / n
                    m.box(5.2, y1, z1, 10.8, top - 2.6 - c * i / n, z0 - 2.4, "$m", skip="s" + ("u" if i == 0 else ""))
                    g.box(4.9, y1 - .02, z1 - .3, 11.1, y1 + .5, z1 + .5, "$g")
                for x in (6.4, 9.6): g.box(x - .35, top - 2.6 - c * .96, z0 - 2.4 - a * .12, x + .35, top - 2.7, z0 - 2.4 - a * .12 + .3, "$g") if a > 4 else None
            b.tile(m, w).tile(g, w)
