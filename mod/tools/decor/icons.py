"""조립형·대형 장식의 아이템 그림(32×32)과, 코드가 읽는 큰 모양(decor_shapes/*.json)."""
import json
import math

import numpy as np

import statues
from core import ASSETS, RES
from mesh import Mesh, rot
from render import icon

OUT = ASSETS / "textures/item/decor"
G, L = "mat/gold", "mat/shade_lit"


def arch_pts(w, h, kind, n=10):
    """통로 모양의 테두리 (왼쪽 아래 → 위 → 오른쪽 아래)."""
    r = w / 2
    if kind == "gothic":
        top = [(-r + (1 - math.cos(a)) * w, h - r * 1.732 + math.sin(a) * w) for a in np.linspace(0, math.pi / 3, n)]
        return [(-r, 0)] + top + [(-x, y) for x, y in top[::-1]][1:] + [(r, 0)]
    return [(-r, 0)] + [(-math.cos(a) * r, h - r + math.sin(a) * r) for a in np.linspace(0, math.pi, 2 * n)] + [(r, 0)]


def arch_band(m, pts, t, z0, z1, tex):
    """테두리를 바깥으로 t 만큼 두른 틀."""
    p = np.array(pts, float)
    d = np.gradient(p, axis=0); d /= np.linalg.norm(d, axis=1)[:, None]
    q = p + np.stack([-d[:, 1], d[:, 0]], 1) * t
    for i in range(len(p) - 1):
        m.slab([tuple(p[i]), tuple(p[i + 1]), tuple(q[i + 1]), tuple(q[i])][::-1], z0, z1, tex)
    return m


def star(n, r, inner, z, tex, m=None):
    pts = [(math.sin(math.pi * i / n) * (r if i % 2 == 0 else r * inner), math.cos(math.pi * i / n) * (r if i % 2 == 0 else r * inner)) for i in range(2 * n)][::-1]
    return (m or Mesh()).hull_star(pts, z, tex)


def disc(m, r, z, tex, light=0, n=24, z0=0):
    return m.slab([(math.cos(2 * math.pi * i / n) * r, math.sin(2 * math.pi * i / n) * r) for i in range(n)], z0, z, tex, light)


def draw(id):
    m = Mesh()
    if id == "tower_clock":
        disc(m, 8, 1, "mat/brass"); disc(m, 7, 1.4, "mat/porcelain", 1)
        for i in range(12):
            a = math.pi * i / 6
            m.add(Mesh().box(-.35, 4.9, 1.4, .35, 6.4, 1.6, "mat/black"), turn=rot("z", 30 * i))
        m.add(Mesh().box(-.5, -.6, 1.6, .5, 4, 1.9, "mat/black"), turn=rot("z", 55)).add(Mesh().box(-.35, -.8, 1.9, .35, 6, 2.2, "mat/black"), turn=rot("z", -60)).ball((0, 0, 2), .9, G, 8, 4)
    elif id == "arched_window":
        p = arch_pts(8, 14, "round"); arch_band(m, p, 1.4, 0, 2, "mat/walnut"); m.box(-5.8, -1.4, -.5, 5.8, 0, 3, "mat/walnut")
        m.slab(p[::-1], .7, .9, "mat/pane_lit")
        m.box(-.35, 0, .6, .35, 14, 1.6, "mat/walnut").box(-4, 4.6, .6, 4, 5.2, 1.5, "mat/walnut").box(-4, 9.6, .6, 4, 10.2, 1.5, "mat/walnut")
    elif id == "arched_doorway":
        p = arch_pts(9, 13, "round"); arch_band(m, p, 2.4, 0, 4, "wall/limestone"); m.box(-1.2, 12.4, -.3, 1.2, 16.2, 5, G)
        for s in (-1, 1): m.box(s * 4.2, 0, -.4, s * 7.4, 2, 4.6, "wall/limestone").box(s * 4.2, 7.6, -.4, s * 7.4, 8.8, 4.6, G)
    elif id == "roof_spire":
        m.lathe([(0, 3), (1.2, 3), (2, 1.4), (5, .8), (5.8, 2), (7, 2.4), (8.2, 2), (9, .7), (17, .05)], G, 10); m.add(star(5, 2.2, .45, .7, G), (0, 17, 0))
    elif id == "tree_topper":
        star(5, 8, .42, 2.4, "mat/gold", m)
    elif id == "curtain_lights":
        m.box(-8, 7.4, -.4, 8, 8, .4, "mat/black")
        for i in range(6):
            x = -7 + i * 2.8
            m.box(x - .12, -8 + (i * 5 % 3) * 1.6, -.1, x + .12, 7.4, .1, "mat/black")
            for y in np.arange(6, -7.5 + (i * 5 % 3) * 1.6, -2.7): m.box(x - .7, y - .7, -.7, x + .7, y + .7, .7, L, 1)
    elif id == "snowflake_light":
        for i in range(6):
            a = Mesh().box(-.5, 0, -.5, .5, 8, .5, "mat/clear_ice", 1)
            for y, l in ((3, 2.6), (5.4, 2)):
                for s in (-1, 1): a.add(Mesh().box(-.4, 0, -.4, .4, l, .4, "mat/clear_ice", 1), (0, y, 0), turn=rot("z", 60 * s))
            m.add(a, turn=rot("z", 60 * i), tex={"mat/clear_ice": "mat/white"})
    elif id == "giant_bow":
        for s in (-1, 1):
            m.ball((s * 4.4, 2.2, 0), (3.8, 2.7, 1.6), "mat/satin_red", 10, 6, turn=rot("z", s * 14)); m.ball((s * 4.6, 2.3, 1), (2, 1.2, 1), "mat/velvet_burgundy", 8, 5, turn=rot("z", s * 14))
            m.add(Mesh().slab([(-1.3, -8), (0, -6.8), (1.3, -8), (1, 0), (-1, 0)], -.3, .3, "mat/satin_red"), (s * .8, 0, 0), turn=rot("z", s * 24))
        m.ball((0, 1.6, .8), (1.7, 1.9, 1.5), "mat/satin_red", 8, 6).ball((0, -1.6, 1.2), 1.2, G, 8, 6)
    elif id == "fountain":
        m.lathe([(0, 8), (1, 8), (1.6, 7.4), (3, 7.6), (3.4, 8.2), (4, 8.2), (4, 7.2), (3, 7)], "wall/white_marble", 16, caps=False).lathe([(3, 7.2), (3.05, .1)], "mat/pool", 16, caps=False)
        m.lathe([(2, 1.6), (6, 1), (7, 3.6), (7.8, 4), (7.8, 3.6), (7.2, .4)], "wall/white_marble", 12, caps=False).lathe([(7, .7), (10.6, .3), (12, .9), (11, 1.8), (7.6, 3.4)], "mat/water", 10, caps=False)
    elif id == "searchlight":
        m.lathe([(0, 4), (1.2, 4), (2, 2.6), (3, 2.4)], "mat/black_iron", 12)
        for s in (-1, 1): m.box(s * 4.2, 2.4, -1, s * 5, 9, 1, "mat/black_iron")
        m.box(-5, 2.4, -1, 5, 3.2, 1, "mat/black_iron")
        q = Mesh().lathe([(-3, 2.6), (-2, 3.8), (4, 4), (4.6, 4.3), (5, 4.3)], "mat/black_iron", 14).lathe([(5.02, 3.8), (5.05, .1)], L, 14, light=1, caps=False)
        m.add(q, (0, 8.4, 0), turn=rot("x", 55))
    elif id == "mirror":
        m.slab([(-5, -7), (5, -7), (5, 7), (-5, 7)], 0, .5, "mat/mirror")
        for a, b in (((-6, -8), (6, -7)), ((-6, 7), (6, 8)), ((-6, -7), (-5, 7)), ((5, -7), (6, 7))): m.box(*a, -.2, *b, 1.2, G)
        m.box(-3.4, -5, .5, -2.6, 2, .55, "mat/white", 1).box(-1.8, -2, .5, -1.4, 4, .55, "mat/white", 1).ball((0, 8.4, .8), (2, 1.3, .7), G, 8, 5)
    elif id == "decorative_statue":
        m.add(statues.build("lion_sitting"), (0, 3, 0), 13, tex={"$m": G, "$a": "mat/brass"}).box(-4.6, 0, -5.4, 4.6, 3, 5.4, "wall/black_marble")
    elif id == "casino_leaderboard":
        m.box(-7, -6, -.6, 7, 5.4, 0, "mat/velvet_navy")
        for a, b in (((-8, -7), (8, -6)), ((-8, 5.4), (8, 6.4)), ((-8, -6), (-7, 5.4)), ((7, -6), (8, 5.4))): m.box(*a, -.9, *b, 1, G)
        m.box(-3, 3.6, 0, 3, 4.6, .4, G, 1)
        for i, t in enumerate((G, "mat/silver", "mat/bronze")):
            y = 1 - i * 2.6
            m.box(-6.2, y - .9, 0, -4.4, y + .9, .5, t, 1).box(-3.8, y - .8, 0, -2.2, y + .8, .5, "mat/porcelain", 1).box(-1.6, y - .4, 0, 2 - i, y + .4, .4, "mat/white", 1).box(3 + i * .5, y - .4, 0, 6.2, y + .4, .4, "mat/leaf", 1)
        m.box(-2.6, 6.4, -.6, 2.6, 7.5, .8, G)
        for x, h in ((-2, 2), (0, 2.8), (2, 2)): m.slab([(x - .9, 7.4), (x + .9, 7.4), (x * 1.2, 7.4 + h)], -.4, .6, G)
        for s in (-1, 1):
            for k in range(3): m.add(Mesh().ball((0, 0, 0), (1.3, .5, .4), G, 6, 4), (s * (3.9 + k * 1.3), 7.3 - k * .25, .2), turn=rot("z", s * (50 - k * 12)))
    elif id == "balcony_swag":
        m.box(-8, 6.4, -.6, 8, 7.4, .2, G)
        for k, (d, t) in enumerate(((7, "mat/velvet_burgundy"), (5.2, "mat/velvet_red"), (3.2, "mat/velvet_burgundy"))):
            pt = lambda x: 6.4 - d * (1 - (x / 7.4) ** 2) - 1
            for x in np.linspace(-7.4, 7.4, 13)[:-1]:
                m.slab([(x, pt(x)), (x + 1.24, pt(x + 1.24)), (x + 1.24, 6.6), (x, 6.6)], k * .5, k * .5 + .4, t)
                if k == 0: m.slab([(x, pt(x) - .9), (x + 1.24, pt(x + 1.24) - .9), (x + 1.24, pt(x + 1.24)), (x, pt(x))], 0, .5, G)
        for s in (-1, 1): m.lathe([(-5, 1.5), (4, .6), (5, 1.1), (6.8, .9)], "mat/velvet_burgundy", 8, (s * 7.4, .6)).lathe([(-6, 1.3), (-5, 1.6)], G, 8, (s * 7.4, .6))
    else:
        return None
    return m


VIEW = {"tower_clock": (12, 8), "arched_window": (18, 10), "arched_doorway": (22, 10), "roof_spire": (15, 12), "tree_topper": (18, 8), "curtain_lights": (12, 6), "snowflake_light": (10, 6), "giant_bow": (14, 8), "mirror": (16, 8), "casino_leaderboard": (16, 8), "balcony_swag": (12, 6), "decorative_statue": (35, 14),
        "ceiling_panel": (210, -38), "luminous_skylight": (210, -38), "sloped_roof": (215, 28), "gallery_bracket": (232, 8), "gallery_fascia": (205, 12), "facade_moulding": (212, 14), "icicles": (200, 8), "balcony_railing": (205, 14), "grand_stair": (215, 28), "card_shoe": (215, 30), "newspaper_seat": (205, 48), "classical_column": (205, 16)}


def make(b):
    """이 블록의 아이템 그림 이름들 (items 줄마다). 상자 모델 블록이면 None."""
    if b.tiles:
        from tiles import assemble
        names = []
        for n, v in enumerate(b.items or [{}]):
            s = {**b.defaults, **{k: str(x) for k, x in v.items()}, "facing": "north"}
            w = {(0, 0, 0): (b.id, s)}
            if b.id in ("ceiling_panel", "luminous_skylight"): w |= {(x, 0, z): (b.id, dict(s, piece="panel") if "piece" in s else s) for x in (0, 1, 2) for z in (0, 1, 2) if (x, z) != (1, 1)} | {(1, 0, 1): (b.id, s)}; w.pop((0, 0, 0)); w[0, 0, 0] = (b.id, dict(s, piece="panel") if "piece" in s else s)
            if b.id == "classical_column": w |= {(0, 1, 0): (b.id, s), (0, 2, 0): (b.id, s)}
            if b.id == "facade_moulding" and s["style"] in ("cornice", "band", "sill"): w |= {(1, 0, 0): (b.id, s)}
            if b.id == "facade_moulding" and s["style"] == "casing": w |= {(x, y, 0): (b.id, s) for x in range(3) for y in range(3) if (x, y) != (1, 1)}
            if b.id == "sloped_roof": w = {(x, 0, 0): (b.id, s) for x in range(2)}
            q = [z for _, _, m in assemble(w, {b.id: b}) for z in m.quads()]
            names.append(f"{b.id}_{n}")
            yaw, pitch = VIEW.get(b.id, (212, 22))
            icon(q, OUT / f"{names[-1]}.png", yaw, pitch)
        return names
    m = draw(b.id)
    if m is None: return None
    yaw, pitch = VIEW.get(b.id, (25, 20))
    icon(m.quads(), OUT / f"{b.id}.png", yaw, pitch)
    return [b.id] * len(b.items or [{}])


def shapes():
    """조각상: {"tex": [...], "quads": [텍스처 번호, 점 12개, uv 8개, ...], "size": [폭, 1, 깊이]} — 앞 = +z, 높이 1."""
    d = RES / "assets/newyearcountdown/decor_shapes"
    d.mkdir(exist_ok=True)
    for n in statues.STATUES:
        m = statues.build(n)
        tex, out = [], []
        a, c = m.extent()
        for p, t, l, uv, k in m.quads(1.0):
            if t not in tex: tex.append(t)
            out += [tex.index(t), *(round(float(v), 4) for v in p.reshape(-1)), *(round(float(v), 3) for v in uv.reshape(-1))]
        (d / f"{n}.json").write_text(json.dumps({"tex": tex, "size": [round(c[i] - a[i], 3) for i in range(3)], "quads": out}, separators=(",", ":")) + "\n", encoding="utf8", newline="\n")
