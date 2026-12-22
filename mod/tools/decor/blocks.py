"""꾸미기 블록 전부의 정의: 이름, 속성, 모양(모델), 설정, 아이템, 앉는 곳. 앞면은 북쪽(z=0), 마주 볼 때 왼쪽이 x=16."""
import json
import math
import random

from core import ASSETS, Model, letters

CAT = json.loads((ASSETS / "jjan/catalog.json").read_text(encoding="utf8"))
BLOCKS = []


class Block:
    def __init__(self, id, ko, en, tab, **kw):
        self.id, self.ko, self.en, self.tab = id, ko, en, tab
        self.kind = kw.pop("kind", "plain")
        self.place = kw.pop("place", "floor")
        self.props = kw.pop("props", {})
        self.defaults = kw.pop("defaults", {})
        self.shapes = kw.pop("shapes", None)
        self.data = kw.pop("data", [])
        self.cells = kw.pop("cells", [])
        self.seats = kw.pop("seats", [])
        self.items = kw.pop("items", [])
        self.tip = kw.pop("tip", [])
        self.note = kw.pop("note", "")
        self.icon = kw.pop("icon", "")            # 평면 아이템 그림
        self.model = kw.pop("model", None)        # 코드로 그리는 모델: (종류, 설정)
        self.particle = kw.pop("particle", "mat/walnut")
        self.tex = kw.pop("tex", {})              # mesh 모델의 재질 자리: {"$m": ("material", {값: 텍스처})}
        self.tiles = []                           # mesh 모델의 조각: (Mesh, when, near, pick, of)
        self.opt = kw                             # sound map collision light light_prop light_when toggle full support
        self.parts = []                           # (모델 이름, when, near, pick, of, turn)
        self.models = {}
        self.item_models = {}                     # 코드로 그리는 블록의 아이템용 모델 {이름: Model}
        BLOCKS.append(self)

    def part(self, name, model=None, when=None, near="", pick=0, of=1, turn=0):
        if model is not None:
            self.models[name] = model
        self.parts.append(dict(model=name, when=when or {}, near=near, pick=pick, of=of, turn=turn))
        return self

    def tile(self, mesh, when=None, near="", pick=0, of=1):
        """mesh 모델의 조각. when = 상태 조건, near = 이웃 조건식 (tiles.py)."""
        if mesh.polys:
            self.tiles.append(dict(mesh=mesh, when=when or {}, near=near, pick=pick, of=of))
        return self

    def textures(self, state):
        return {k: m[state.get(p, self.defaults[p])] for k, (p, m) in self.tex.items()}

    def split(self, name, model, when=None):
        """여러 칸 모델을 칸마다 나눠 단다."""
        for i, m in enumerate(model.cells(self.cells)):
            if m.boxes:
                self.part(f"{name}_{i}", m, dict(when or {}, part=str(i)))


F = "facing"
B = "bool"


def field(key, type, default, **kw):
    return dict(key=key, type=type, default=default, **kw)


# ==================================================================== 공통 조각

CHIP = [0xB3202C, 0x2447A0, 0x1F7A45, 0x24242A, 0x6A2C8E]


def chips(m, x, z, y, n, color, r=1.15):
    for i in range(n):
        m.box(x - r, y + i * 0.42, z - r, x + r, y + i * 0.42 + 0.42, z + r, color if i % 2 == 0 else mix(color, 0xFFFFFF, 0.22))
        if i % 2 == 0:
            m.box(x - r - 0.04, y + i * 0.42 + 0.08, z - 0.3, x + r + 0.04, y + i * 0.42 + 0.34, z + 0.3, 0xF2EBDC, faces="we")
            m.box(x - 0.3, y + i * 0.42 + 0.08, z - r - 0.04, x + 0.3, y + i * 0.42 + 0.34, z + r + 0.04, 0xF2EBDC, faces="ns")
    m.box(x - r * 0.5, y + n * 0.42, z - r * 0.5, x + r * 0.5, y + n * 0.42 + 0.03, z + r * 0.5, 0xF2EBDC, faces="u")


def mix(a, b, t):
    return sum(round((a >> s & 255) * (1 - t) + (b >> s & 255) * t) << s for s in (0, 8, 16))


SIL = {  # 위 → 아래 (높이, 폭, 자리)
    "wine": [(3, 2.2, 2), (6, 2, 0), (2, 4, 0), (5, 6, 0), (8, 6.4, 1), (5, 6, 0)],
    "champagne": [(1.4, 3.2, 2), (6, 2.4, 2), (3, 4, 0), (7, 6, 0), (6, 6.4, 1), (4, 6.2, 0)],
    "whisky": [(2.4, 2.8, 2), (3, 2, 0), (1.4, 4, 0), (3, 6.6, 0), (7, 7, 1), (3, 6.6, 0)],
    "spirit": [(2.2, 2.4, 2), (4, 2, 0), (2, 4, 0), (3, 6, 0), (7, 6.4, 1), (3, 6, 0)],
    "liqueur": [(1.4, 2.4, 2), (5, 2, 0), (3, 4, 0), (6, 5, 1), (3, 4.6, 0)],
    "soju": [(1.6, 2.4, 2), (5, 2, 0), (3, 4, 0), (2, 6, 0), (6, 6.4, 1), (3, 6, 0)],
    "beer": [(1.2, 2.4, 2), (6, 2, 0), (3, 4, 0), (4, 6, 0), (7, 6.4, 1), (4, 6, 0)],
    "cognac": [(3.4, 3, 2), (3, 1.8, 0), (2, 5, 0), (3, 8.4, 0), (5, 9, 1), (2.4, 7.6, 0)],
    "tequila": [(3, 3.4, 2), (2.4, 2.2, 0), (2, 6, 0), (6, 7.4, 1), (4, 7, 0)],
    "square": [(2.6, 3.2, 2), (2.4, 2.4, 0), (3, 6.8, 0), (7, 7.2, 1), (4, 6.8, 0)],
    "tokkuri": [(1.2, 3.6, 0), (3, 2.4, 0), (2, 4.4, 0), (3, 6.4, 0), (3, 6.8, 1), (4, 6, 0)],
}


def catalog_colors(kinds, extra):
    """짠 메뉴판의 술병 색을 그대로 쓴다 (몸통, 상표, 마개)."""
    out = []
    ves = CAT["vessels"]
    for d in CAT["drinks"]:
        for v in [d] + (d.get("variants") or []):
            b = v.get("bottle") or {}
            if b.get("kind") not in kinds or "vessel" not in b:
                continue
            df = ves[b["vessel"]]["defaults"]
            c = tuple(b.get(k, -1) if b.get(k, -1) >= 0 else df[i] for i, k in enumerate(("color", "label", "cap")))
            if min(c) >= 0 and c not in out:
                out.append(c)
    return (out + extra)[:12] if len(out) > 3 else out + extra


DRINKS = {
    "whiskey": [("whisky", c) for c in catalog_colors(["whisky"], [(0xB8641C, 0xF0E6CC, 0x1F1A17), (0x8A3E12, 0x1D2B22, 0xC8A04A), (0xC97F2C, 0x2D2A26, 0x5A1F1A)])] + [("square", (0x9A4A14, 0xEFE3C4, 0x1A1614)), ("square", (0xB86A22, 0x17171B, 0xC8A04A))],
    "cognac": [("cognac", (0x8E3B10, 0xE8CF8E, 0xC8A04A)), ("cognac", (0x7A2C0C, 0x2A1712, 0xC8A04A)), ("cognac", (0xA8521A, 0xF1E4C2, 0x3A2417)), ("square", (0x94400F, 0xD9B45C, 0xC8A04A)), ("cognac", (0x6B220B, 0x7A1F2B, 0xE0BE70))],
    "wine": [("wine", c) for c in catalog_colors(["wine"], [(0x1F2E22, 0xF3EAD4, 0x7A1626), (0x2A1418, 0xEFE4CC, 0x1B1B20), (0x9DB06A, 0xF6EFD9, 0xC9B35A), (0xE09A8E, 0xFBF1E6, 0xD9728A)])],
    "champagne": [("champagne", c) for c in catalog_colors(["champagne"], [(0x27402C, 0xE8CF8E, 0xD9AE4E), (0x1B1B20, 0xD9AE4E, 0xD9AE4E), (0xE8B8A8, 0xFBF1E6, 0xD98A7A), (0x2F5A3A, 0xFFFFFF, 0xC8CED6)])],
    "vodka": [("spirit", (0xDCEBF2, 0x2B5AA8, 0xC8CED6)), ("spirit", (0xE6F0F4, 0xC42A2A, 0xC42A2A)), ("square", (0xD2E4EC, 0x1B2A5A, 0x1B1B20)), ("spirit", (0xCFE2EC, 0xF4F0E4, 0x2B5AA8)), ("square", (0xE2ECF0, 0xB8C4CE, 0x8894A0))],
    "gin": [("spirit", (0x9CCBC0, 0xF2EEDC, 0x1F5A48)), ("square", (0x6FB4D8, 0xF4F0E4, 0xC8CED6)), ("spirit", (0x2F6B45, 0xE9D9A6, 0xA83224)), ("square", (0xBFE0D2, 0x23483A, 0xD9AE4E)), ("spirit", (0xE8C6D4, 0xFBF4F0, 0xB85A7A))],
    "rum": [("spirit", (0x6B3410, 0xE8C46A, 0x1B1B20)), ("whisky", (0x4E220C, 0xF0E0B8, 0x8A1F1F)), ("spirit", (0xE6EEF0, 0x1F6B45, 0xD9AE4E)), ("square", (0x8A4A18, 0x2B1A10, 0xC8A04A)), ("spirit", (0xB8701F, 0xC42A2A, 0x1B1B20))],
    "tequila": [("tequila", (0xE8EEE6, 0x2F7A62, 0xB98C35)), ("tequila", (0xD9A44A, 0xF4EBD2, 0x5A3A24)), ("tequila", (0xDDE8E0, 0xC42A2A, 0xC42A2A)), ("tequila", (0xB87828, 0x1D2B4A, 0xC8CED6)), ("square", (0xE4ECE2, 0x3C78A8, 0xC8CED6))],
    "liqueur": [("liqueur", c) for c in catalog_colors(["liqueur"], [(0x2E7DC8, 0xF4F0E4, 0x1B1B20), (0x2E9A4A, 0x1A1614, 0xD9AE4E), (0xC8541C, 0xF4EBD2, 0x8A1F1F), (0x4A1C0C, 0xE8CF8E, 0xD9AE4E), (0xC83A6A, 0xFBF1F4, 0x1B1B20), (0xE8C23A, 0x2F6B45, 0x2F6B45)])],
    "soju_sake": [("soju", c) for c in catalog_colors(["soju"], [(0x3F8F4F, 0xE8F2E4, 0x2F6E3C), (0xA8D4E8, 0xF4F8FA, 0x2B5AA8)])] + [("tokkuri", (0xE9E1D3, 0x2F5E9C, 0x2F5E9C)), ("wine", (0x23483A, 0xF4F0E4, 0x1B1B20)), ("wine", (0x8FC4D8, 0xF8F4EA, 0xC42A2A)), ("tokkuri", (0x5A4632, 0x2A1E14, 0x2A1E14))],
    "beer": [("beer", c) for c in catalog_colors(["beer"], [(0x5A2C0C, 0xF2E6C8, 0xC9A23A), (0x2F6B3A, 0xF4F0E4, 0xC42A2A), (0x3A1C0A, 0xC42A2A, 0xC8CED6), (0xC8841E, 0xF8F4EA, 0x1B1B20)])],
}
MIXED = [d for k in ("whiskey", "cognac", "gin", "liqueur", "wine", "champagne", "tequila", "rum", "vodka") for d in DRINKS[k][:4]]


def bottle(m, cx, cz, y, spec, s, wide=1.0, sides=4, skip=""):
    sil, cols = SIL[spec[0]], spec[1]
    for i, (h, w, slot) in enumerate(reversed(sil)):
        c = cols[slot]
        r = w / 2 * s * wide
        if sides == 8 and w > 3:
            m.octo(cx, cz, r, y, y + h * s, c)
        else:
            m.box(cx - r, y, cz - r, cx + r, y + h * s, cz + r, c, skip=skip)
            if slot == 1 and s >= 0.2:       # 상표의 가는 금줄
                m.box(cx - r - 0.03, y + h * s * 0.72, cz - r - 0.03, cx + r + 0.03, y + h * s * 0.84, cz + r + 0.03, mix(cols[2], 0xE0BE70, 0.6), skip="s" + skip + "du")
        y += h * s
    return y


def glass(m, kind, cx, cz, y, s=1.0, drink=None, sides=4):
    """잔. 술(drink 색)은 유리 안의 불투명한 덩어리로."""
    g = "mat/glassware"
    cyl = (lambda r, a, b, t, **k: m.octo(cx, cz, r * s, y + a * s, y + b * s, t, **k)) if sides == 8 else (lambda r, a, b, t, **k: m.box(cx - r * s, y + a * s, cz - r * s, cx + r * s, y + b * s, cz + r * s, t))
    ring = (lambda r, a, b: m.octo(cx, cz, r * s, y + a * s, y + b * s, "mat/glass_rim", caps="")) if sides == 8 else (lambda r, a, b: m.box(cx - r * s, y + a * s, cz - r * s, cx + r * s, y + b * s, cz + r * s, "mat/glass_rim", faces="nswe"))
    if kind in ("wine", "flute", "martini", "coupe"):
        cyl(1.0, 0, 0.15, g)
        cyl(0.16, 0.15, 2.0 if kind != "wine" else 1.8, g)
    if kind == "wine":
        if drink is not None: cyl(1.0, 2.0, 3.0, drink)
        cyl(1.15, 1.8, 4.6, g)
    elif kind == "flute":
        if drink is not None: cyl(0.55, 2.1, 4.6, drink)
        cyl(0.7, 2.0, 5.2, g)
    elif kind == "martini":
        for i in range(3):
            if drink is not None and i < 2: cyl(0.45 + i * 0.5, 2.0 + i * 0.6 + 0.08, 2.6 + i * 0.6, drink)
            cyl(0.6 + i * 0.5, 2.0 + i * 0.6, 2.6 + i * 0.6, g)
    elif kind == "coupe":
        if drink is not None: cyl(1.2, 2.2, 2.9, drink)
        cyl(1.4, 2.0, 3.3, g)
    elif kind == "rocks":
        if drink is not None: cyl(1.0, 0.25, 1.4, drink)
        cyl(1.2, 0, 2.3, g)
    elif kind == "highball":
        if drink is not None: cyl(0.85, 0.25, 3.4, drink)
        cyl(1.02, 0, 4.2, g)
    elif kind == "glencairn":
        cyl(0.7, 0, 0.5, g)
        if drink is not None: cyl(0.95, 0.6, 1.6, drink)
        cyl(1.15, 0.5, 2.0, g)
        cyl(0.8, 2.0, 3.2, g)
    r, h = {"wine": (1.2, 4.6), "flute": (0.75, 5.2), "martini": (1.68, 3.8), "coupe": (1.46, 3.3), "rocks": (1.25, 2.3), "highball": (1.07, 4.2), "glencairn": (0.85, 3.2)}[kind]
    ring(r, h - 0.22, h)   # 빛 받은 입술과 굽: 작은 잔도 멀리서 보인다
    if kind in ("wine", "flute", "martini", "coupe"): cyl(1.04, 0, 0.17, "mat/glass_rim")
    else: ring({"rocks": 1.22, "highball": 1.04, "glencairn": 0.74}[kind], 0, 0.2)


def bow(m, cx, y, cz, s, tex):
    """리본 매듭: 고리 둘과 꼬리 둘 (위에 얹힌 모양)."""
    for d in (1, -1):
        m.box(cx, y, cz - 0.7 * s, cx + 2.6 * d * s, y + 0.5 * s, cz + 0.7 * s, tex, rot=("z", 28 * d, (cx, y, cz)))
        m.box(cx + 0.5 * d * s, y + 1.5 * s, cz - 0.7 * s, cx + 2.6 * d * s, y + 2.0 * s, cz + 0.7 * s, tex, rot=("z", -8 * d, (cx, y, cz)))
        m.box(cx, y, cz + 0.2 * s, cx + 0.8 * d * s, y + 0.25 * s, cz + 2.8 * s, tex, rot=("y", -24 * d, (cx, y, cz)))
    m.box(cx - 0.6 * s, y, cz - 0.6 * s, cx + 0.6 * s, y + 1.3 * s, cz + 0.6 * s, tex)


def bow_front(m, cx, cy, z, s, tex):
    """앞면(북쪽)에 붙은 리본."""
    for d in (1, -1):
        for a, l in ((24, 3.0), (-18, 2.8)):
            m.box(cx, cy - 0.7 * s, z - 0.5 * s, cx + l * d * s, cy + 0.7 * s, z, tex, rot=("z", a * d, (cx, cy, z)))
        m.box(cx - 0.55 * s, cy - 4.0 * s, z - 0.3 * s, cx + 0.55 * s, cy, z, tex, rot=("z", 20 * d, (cx, cy, z)))
    m.box(cx - 0.8 * s, cy - 0.8 * s, z - 0.9 * s, cx + 0.8 * s, cy + 0.8 * s, z, tex)


def snow_cap(m, x0, z0, x1, z1, y, h=0.8, seed=0):
    """위에 쌓인 눈: 살짝 어긋난 덩이들."""
    r = random.Random(seed)
    m.box(x0, y, z0, x1, y + h * 0.6, z1, "mat/snow")
    n = max(2, int((x1 - x0) / 4))
    for i in range(n):
        a = x0 + (x1 - x0) * (i + r.uniform(0.05, 0.3)) / n
        b = x0 + (x1 - x0) * (i + r.uniform(0.7, 0.98)) / n
        m.box(a, y, z0 + (z1 - z0) * r.uniform(0.05, 0.25), b, y + h * r.uniform(0.85, 1.2), z1 - (z1 - z0) * r.uniform(0.05, 0.25), "mat/snow")


def flame(m, cx, cz, y, w, h):
    for a in (45, -45):
        m.box(cx - w, y, cz, cx + w, y + h, cz, "mat/flame", 15, ("y", a, (cx, y, cz)), faces="ns")
        m.boxes[-1]["uv"] = {"north": [0, 0, 16, 16], "south": [0, 0, 16, 16]}


def holly(m, x, y, z, s=1.0):
    m.box(x - 1.4 * s, y - 0.5 * s, z - 0.25, x, y + 0.4 * s, z, 0x2F7A3A, rot=("z", 20, (x, y, z)))
    m.box(x, y - 0.5 * s, z - 0.25, x + 1.4 * s, y + 0.4 * s, z, 0x2A6E34, rot=("z", -20, (x, y, z)))
    for dx, dy in ((-0.35, 0.3), (0.4, 0.35), (0, -0.25)):
        m.box(x + (dx - 0.32) * s, y + (dy - 0.32) * s, z - 0.7 * s, x + (dx + 0.32) * s, y + (dy + 0.32) * s, z - 0.1, 0xD7263A)


# ==================================================================== 조명

LINK_COLORS = ["warm", "cool", "multi", "red_green", "gold", "rgb"]
LINK_MODES = ["steady", "breathe", "twinkle", "chase", "wave", "cycle"]
b = Block("light_hook", "줄조명 고리", "String Light Hook", "decor_lights", kind="link", place="face", support=True, collision="none", sound="metal", map="none",
          props={"facing": "facing_all", "finish": ["black", "gold", "white"]}, defaults={"facing": "up", "finish": "black"},
          shapes=[dict(boxes=[[6, 6, 12.4, 10, 10, 16]])], particle="mat/black",
          items=[{"finish": f} for f in ("black", "gold", "white")],
          tip=["줄조명·솔가지 줄이 매달리는 작은 고리입니다.", "보통은 줄 아이템으로 두 곳을 누르면 저절로 놓입니다."],
          note="줄조명·솔가지 줄의 끝점. 줄은 먼저 누른 쪽 블록 엔티티의 Links 에만 저장된다. 붙은 블록이 사라지면 고리와 줄이 함께 사라진다.",
          data=[field("Kind", "enum", "lights", values=["lights", "garland"]), field("Color", "enum", "warm", values=LINK_COLORS), field("Bulb", "enum", "globe", values=["globe", "candle", "star", "lantern"]),
                field("Mode", "enum", "steady", values=LINK_MODES), field("Speed", "int", 3, min=1, max=7, when="Mode=breathe|twinkle|chase|wave|cycle"), field("Bright", "int", 80, min=0, max=100),
                field("Spacing", "int", 10, min=4, max=64), field("Sag", "int", 6, min=0, max=50), field("Wire", "enum", "black", values=["black", "green", "white"])])
for fin, t in (("black", "mat/black"), ("gold", "mat/gold"), ("white", "mat/porcelain")):
    m = Model()
    m.box(6.4, 6.4, 15.2, 9.6, 9.6, 16, t)
    m.box(7.5, 7.5, 13.4, 8.5, 8.5, 15.2, t)
    m.box(7.1, 7.0, 12.8, 8.9, 9.0, 13.6, t)
    for d in ("north", "east", "south", "west"):
        b.part(fin + "_side", m, {"facing": d, "finish": fin})
    for d, y0, s in (("up", 0, 1), ("down", 16, -1)):
        v = Model()
        v.box(6.4, y0, 6.4, 9.6, y0 + 0.8 * s, 9.6, t)
        v.box(7.5, y0 + 0.8 * s, 7.5, 8.5, y0 + 2.6 * s, 8.5, t)
        v.box(7.1, y0 + 2.4 * s, 7.0, 8.9, y0 + 3.2 * s, 9.0, t)
        b.part(fin + "_" + d, v, {"facing": d, "finish": fin})

SIGN = dict(kind="sign", place="mount", collision="none", sound="metal", map="none", light_prop="light", particle="mat/black",
            props={"facing": F, "mount": ["wall", "ceiling", "floor"], "light": {"min": 0, "max": 15}},
            shapes=[dict(when={"mount": "wall"}, boxes=[[0, 0, 14.5, 16, 16, 16]]), dict(boxes=[[0, 0, 6.5, 16, 16, 9.5]])])
DROP = field("Drop", "int", 0, min=0, max=80, when="mount=ceiling|floor")
b = Block("neon_sign", "네온사인", "Neon Sign", "decor_lights", icon="neon_sign", defaults={"facing": "north", "mount": "wall", "light": "10"}, **SIGN,
          tip=["원하는 문구와 그림을 네온관으로 씁니다. 놓으면 설정 창이 열립니다.", "그림은 {cocktail} 처럼 중괄호로 섞어 쓸 수 있습니다."],
          note="간판은 블록 한 칸을 가운데로 Width×Height 칸만큼 퍼진다. 벽에 붙이면 세로도 블록 가운데 기준이고, 천장·바닥은 Drop(1/16 칸)만큼 띄운다. 폭이 짝수면 반 칸 걸친다.",
          data=[field("Text", "string", "CASINO", max=120), field("Color", "color", "#ff3b30"), field("BorderColor", "color", "#ffc93c"), field("Border", "enum", "single", values=["none", "single", "double"]),
                field("Width", "int", 5, min=1, max=12), field("Height", "int", 2, min=1, max=6), field("TextSize", "int", 100, min=30, max=100), field("Tube", "int", 2, min=1, max=5), field("Glow", "int", 70, min=0, max=100),
                field("Mode", "enum", "steady", values=["steady", "blink", "breathe", "twinkle", "chase", "wave", "rainbow"]), field("Speed", "int", 3, min=1, max=7, when="Mode=blink|breathe|twinkle|chase|wave|rainbow"),
                field("Back", "enum", "black", values=["black", "metal", "walnut", "clear", "none"]), field("Frame", "enum", "gold", values=["gold", "brass", "chrome", "black", "none"]),
                field("DoubleSided", "bool", False), DROP])

b = Block("marquee_light", "마키 조명", "Marquee Lights", "decor_lights", place="face", collision="none", sound="metal", map="gold", light=10, particle="mat/gold", model=("marquee", {}),
          props={"facing": "facing_all", "shape": ["auto", "auto_round", "horizontal", "vertical"], "mode": ["steady", "chase", "chase_reverse", "bounce", "odd_even", "twinkle", "wave"],
                 "color": ["warm", "cool", "red", "multi"], "frame": ["gold", "brass", "chrome", "black"]},
          defaults={"facing": "north", "shape": "auto", "mode": "chase", "color": "warm", "frame": "gold"},
          shapes=[dict(when={"shape": "horizontal"}, boxes=[[0, 4, 10.7, 16, 12, 16]]), dict(when={"shape": "vertical"}, boxes=[[4, 0, 10.7, 12, 16, 16]]), dict(boxes=[[0, 0, 13, 16, 16, 16]])],
          items=[{"frame": f, "mode": "chase"} for f in ("gold", "brass", "chrome", "black")] + [{"frame": "gold", "mode": x} for x in ("steady", "bounce", "odd_even", "twinkle", "wave")],
          tip=["한 칸에 전구 네 개. 이어 놓으면 불빛이 끊기지 않고 흐릅니다.", "옆·위아래로 이으면 모서리가 저절로 꺾입니다."],
          note="전구 번호를 월드 좌표에서 세므로 몇 칸을 이어도 불빛이 연속된다. shape=auto 는 이웃을 보고 가로·세로·모서리를 고른다. 블록 엔티티 없음 (움직이는 텍스처).")
for fr in ("gold", "brass", "chrome", "black"):
    m = Model()
    m.box(0, 5, 14.4, 16, 11, 16, "mat/marquee_bed")
    for y in (4, 11):
        m.box(0, y, 13, 16, y + 1, 16, "mat/" + fr)
    for x in (2, 6, 10, 14):
        m.box(x - 1.1, 6.9, 13.6, x + 1.1, 9.1, 14.4, "mat/socket")
        m.box(x - 1.5, 6.5, 11.4, x + 1.5, 9.5, 13.6, 0xFFE3A6, 15)
        m.box(x - 0.9, 7.1, 10.7, x + 0.9, 8.9, 11.4, 0xFFF2CC, 15)
    b.item_models[fr] = m
b.item_key = lambda v: v["frame"]

b = Block("chandelier", "크리스털 샹들리에", "Crystal Chandelier", "decor_lights", kind="sign", icon="chandelier", collision="none", sound="glass", map="gold", light_prop="light", particle="mat/gold",
          props={"light": {"min": 0, "max": 15}}, defaults={"light": "15"}, shapes=[dict(boxes=[[4, 9, 4, 12, 16, 12]])],
          tip=["천장 바로 아래에 놓습니다. 지름 3~9칸, 디자인 다섯 가지.", "놓으면 설정 창이 열립니다."],
          note="천장 아래 한 칸에만 블록이 있고 모양은 그 칸을 중심으로 Size 칸 지름, Length(1/16 칸) 아래로 늘어진다. 천장이 반 블록 등으로 떠 있으면 Raise 로 받침을 올려 붙인다. 충돌 없음. 빛은 천장 쪽 기준 칸에서 나오므로 천장이 11~12칸이면 바닥은 어둡다: 바닥까지 밝히려면 벽등·바 무드등이나 minecraft:light 를 함께 쓸 것.",
          data=[field("Size", "int", 5, min=3, max=9), field("Design", "enum", "classic", values=["classic", "tiered", "art_deco", "modern", "vintage"]), field("Length", "int", 24, min=4, max=128),
                field("Raise", "int", 0, min=0, max=16), field("Color", "color", "#ffd694"), field("Bright", "int", 80, min=0, max=100), field("Mode", "enum", "steady", values=["steady", "breathe", "twinkle"])])

b = Block("wall_sconce", "호텔 벽등", "Wall Sconce", "decor_lights", place="wall", collision="none", sound="lantern", map="none", light=13, light_prop="lit", toggle="lit", particle="mat/gold",
          props={"facing": F, "design": ["hotel", "crystal", "candle"], "lit": B}, defaults={"facing": "north", "design": "hotel", "lit": "true"}, shapes=[dict(boxes=[[4, 2, 9, 12, 14.5, 16]])],
          items=[{"design": d} for d in ("hotel", "crystal", "candle")])
for lit in (True, False):
    L = 15 if lit else 0
    k = {"lit": str(lit).lower()}
    m = Model()
    m.box(5.5, 3, 15, 10.5, 13, 16, "mat/gold"); m.box(6.2, 2.2, 15.2, 9.8, 13.8, 16, "mat/brass")
    m.box(7.3, 6, 12.6, 8.7, 7.2, 15, "mat/gold"); m.octo(8, 12, 1.7, 5.2, 6.0, "mat/gold")
    m.octo(8, 12, 2.6, 6.0, 13.4, "mat/shade_lit" if lit else "mat/linen", L); m.octo(8, 12, 2.8, 6.0, 6.5, "mat/gold"); m.octo(8, 12, 2.8, 12.9, 13.6, "mat/gold")
    b.part("hotel" + ("" if lit else "_off"), m, dict(k, design="hotel"))
    m = Model()
    m.box(5, 4, 15.2, 11, 12, 16, "mat/gold"); m.box(6, 7, 13, 10, 8, 15.2, "mat/gold")
    for x in (4.9, 8, 11.1):
        z = 12.4 if x == 8 else 13.4
        m.octo(x, z, 1.1, 7.6, 8.3, "mat/gold")
        m.box(x - 0.5, 8.3, z - 0.5, x + 0.5, 11, z + 0.5, 0xF4EBD8)
        m.box(x - 0.45, 11, z - 0.45, x + 0.45, 12.7, z + 0.45, 0xFFE9B8, L); m.box(x - 0.2, 12.7, z - 0.2, x + 0.2, 13.3, z + 0.2, 0xFFF7E0, L)
        for i, (r, h) in enumerate(((0.28, 0.8), (0.42, 1.0), (0.3, 0.8))):
            m.box(x - r, 6.6 - i * 1.0, z - r, x + r, 6.6 - i * 1.0 + h, z + r, "mat/crystal", 6 if lit else 0)
    m.beam((5.4, 7.6, 13.2), (10.6, 7.6, 13.2), 0.5, "mat/gold")
    b.part("crystal" + ("" if lit else "_off"), m, dict(k, design="crystal"))
    m = Model()
    m.octo(8, 15.2, 2.6, 6, 7, "mat/iron"); m.box(6.6, 5, 15, 9.4, 11, 16, "mat/iron"); m.box(7.5, 6.6, 11.5, 8.5, 7.4, 15, "mat/iron"); m.octo(8, 11.4, 2.0, 7.0, 7.6, "mat/iron")
    m.octo(8, 11.4, 1.1, 7.6, 12, 0xF4EBD8); m.box(8.7, 9.4, 10.3, 9.3, 11.6, 10.9, 0xEADFC6)
    m.box(7.7, 12, 11.1, 8.3, 12.3, 11.7, 0x2A2420)
    if lit: flame(m, 8, 11.4, 12.2, 0.9, 2.2)
    b.part("candle" + ("" if lit else "_off"), m, dict(k, design="candle"))

# ==================================================================== 카지노

COLORS = ["burgundy", "navy", "emerald", "purple", "black", "cream", "red"]
PATS = ["arabesque", "diamond", "suits", "deco", "floral", "chips", "plain"]
CARPET_ITEMS = [{"color": c, "pattern": p} for c in COLORS[:-1] for p in PATS[:-1]] + [{"color": "red", "pattern": "plain"}, {"color": "burgundy", "pattern": "plain"}]


def carpet_item(full, tex, n=1.0):
    m = Model()
    h = 16 if full else 1
    q = m.box(0, 0, 0, 16, h, 16, tex)
    q["uv"] = {"up": [0, 0, 16 * n, 16 * n], **{f: [0, 16 - (4 if full else 0.5), 16, 16] for f in ("north", "south", "west", "east")}}
    return m


for full in (False, True):
    suf = "_block" if full else ""
    o = dict(kind="carpet", tab="decor_casino", sound="wool", map="red", full=full, particle="carpet/burgundy_pile", shapes=[dict(boxes=[[0, 0, 0, 16, 16 if full else 1, 16]])])
    b = Block("casino_carpet" + suf, "카지노 카펫" + (" 블록" if full else ""), "Casino Carpet" + (" Block" if full else ""), **o, model=("carpet", {"colors": COLORS, "patterns": PATS}),
              props={"color": COLORS, "pattern": PATS, "facing": F, "border": ["none", "auto", "edge", "both", "corner", "inner", "end"]},
              defaults={"color": "burgundy", "pattern": "arabesque", "facing": "north", "border": "auto"}, items=CARPET_ITEMS,
              tip=["무늬 한 장이 4×4칸. 어디서부터 깔아도 이음매 없이 이어집니다.", "가장자리에는 금색 테두리가 저절로 생깁니다 (도구로 끄거나 직접 고르기)."],
              note="무늬 자리는 월드 좌표(x mod 4, z mod 4)로 정해진다. border=auto 는 같은 색 카펫이 끊기는 쪽에 테두리를 그린다. edge=facing 쪽 한 변, both=facing 의 양옆, corner=facing 과 그 시계 방향, inner=그 사이 안쪽 구석, end=세 변."
                   + ("" if full else " 얇은 카펫(1/16 칸) 위에 이 모드의 테이블·가구·로프 기둥을 놓으면 그 칸의 바닥 블록이 같은 무늬의 casino_carpet_block 으로 바뀌어 다리 아래도 이어진다."))
    for v in CARPET_ITEMS:
        b.item_models[f"{v['color']}_{v['pattern']}"] = carpet_item(full, f"carpet/{v['color']}_{v['pattern']}", 0.5)
    b.item_key = lambda v: f"{v['color']}_{v['pattern']}"
    b = Block("casino_carpet_medallion" + suf, "카지노 카펫 원형 문양" + (" 블록" if full else ""), "Casino Carpet Medallion" + (" Block" if full else ""), **o, model=("carpet", {"colors": COLORS, "patterns": ["medallion5", "medallion7"]}),
              props={"color": COLORS, "size": ["5", "7"], "x": {"min": 0, "max": 6}, "z": {"min": 0, "max": 6}}, defaults={"color": "burgundy", "size": "7", "x": "3", "z": "3"},
              items=[{"color": c, "size": s} for c in COLORS[:-1] for s in ("5", "7")],
              tip=["누른 칸을 가운데로 큰 둥근 무늬를 한 번에 깝니다.", "깔려 있는 카지노 카펫 위에 그대로 덮어 깔 수 있습니다."],
              note="칸마다 x·z 가 무늬의 조각 번호다 (북서쪽이 0,0). 손으로 놓으면 size×size 칸이 한꺼번에 깔리고, 명령으로는 칸마다 x·z 를 적는다.")
    for v in b.items:
        b.item_models[f"{v['color']}_{v['size']}"] = carpet_item(full, f"carpet/{v['color']}_medallion{v['size']}")
    b.item_key = lambda v: f"{v['color']}_{v['size']}"

FIN = ["black_marble", "white_marble", "burgundy_quilt", "emerald_quilt", "navy_quilt", "walnut_panel", "gold_stripe"]
b = Block("wall_panel", "고급 벽 마감", "Luxury Wall Panel", "decor_casino", full=True, sound="stone", map="black", particle="wall/black_marble", model=("panel", {"finishes": FIN}),
          props={"finish": FIN, "trim": ["auto", "none", "top", "bottom", "both"]}, defaults={"finish": "black_marble", "trim": "auto"}, items=[{"finish": f} for f in FIN],
          tip=["대리석·퀼팅 가죽·월넛·금색 줄무늬 벽. 상하좌우로 이어집니다.", "벽 맨 아래에 걸레받이, 맨 위에 금 몰딩이 저절로 붙습니다."],
          note="꽉 찬 블록이고 네 옆면 어디든 마감이 나온다. 몰딩·골·단추는 벽면에서 최대 1/16 칸 튀어나온다 (충돌은 한 칸 그대로).")
for f in FIN:
    m = Model()
    m.box(0, 0, 0, 16, 16, 16, "wall/" + f)
    g = "mat/gold"
    m.box(-0.5, 0, -0.5, 16.5, 2.6, 16.5, g if f.startswith("white") else "mat/black"); m.box(-0.3, 2.6, -0.3, 16.3, 3.4, 16.3, g); m.box(-0.5, 14, -0.5, 16.5, 16, 16.5, g)
    b.item_models[f] = m
b.item_key = lambda v: v["finish"]

MAT = {"brass": ("mat/brass", "mat/gold"), "black_marble": ("wall/black_marble", "mat/gold"), "white_marble": ("wall/white_marble", "mat/gold")}
b = Block("pillar", "장식 기둥", "Grand Pillar", "decor_casino", sound="stone", map="gold", particle="mat/brass", props={"material": list(MAT)}, defaults={"material": "brass"},
          shapes=[dict(boxes=[[2, 0, 2, 14, 16, 14]])], items=[{"material": k} for k in MAT], tip=["위아래로 쌓으면 받침과 머리장식이 양 끝에만 남습니다."], note="세로로 이어진다. 받침은 맨 아래, 머리장식은 맨 위 칸에만 그려진다.")
for k, (t, g) in MAT.items():
    w = {"material": k}
    m = Model(); m.octo(8, 8, 5, 0, 16, t, caps="", scale=0.25 if "marble" in t else 1)
    for a in range(4):
        m.box(7.6, 0, 2.6, 8.4, 16, 3.1, g, rot=("y", a * 90 + 22.5, (8, 8, 8)), skip="du")
    b.part(k + "_shaft", m, w)
    m = Model(); m.box(1, 0, 1, 15, 2.4, 15, t, scale=0.25 if "marble" in t else 1); m.octo(8, 8, 6.6, 2.4, 3.4, g); m.octo(8, 8, 5.8, 3.4, 4.6, t); m.octo(8, 8, 5.5, 4.6, 5.2, g)
    b.part(k + "_base", m, w, "!down")
    m = Model(); m.box(1, 14, 1, 15, 16, 15, g); m.octo(8, 8, 6.6, 12.6, 14, g); m.octo(8, 8, 5.9, 11.4, 12.6, t); m.octo(8, 8, 5.5, 10.8, 11.4, g)
    b.part(k + "_cap", m, w, "!up")

b = Block("ceiling_moulding", "천장 간접조명 몰딩", "Cove Moulding", "decor_casino", place="wall", collision="none", sound="wood", map="white", light=11, light_prop="lit", toggle="lit", particle="mat/plaster",
          props={"facing": F, "finish": ["white", "gold", "walnut"], "lit": B}, defaults={"facing": "north", "finish": "white", "lit": "true"}, shapes=[dict(boxes=[[0, 8, 7, 16, 16, 16]])],
          items=[{"finish": f} for f in ("white", "gold", "walnut")], tip=["벽과 천장이 만나는 칸에 놓습니다. 숨은 조명이 천장을 비춥니다.", "안쪽·바깥쪽 모서리가 저절로 이어집니다."],
          note="천장 바로 아래, 벽 앞 칸에 놓는다. facing = 방 안쪽. 바깥 모서리는 모서리 칸에도 하나 놓아야 이어진다.")


def cove(kind, tex, trim, lit):
    m = Model()
    L = 15 if lit else 0
    glow = 0xFFDFA0 if lit else 0xD8D0C0
    # (아래, 위, 벽에서 나온 깊이, 재질)
    prof = [(8, 9.2, 2.4, trim), (9.2, 10.4, 4.2, tex), (10.4, 11.6, 6.4, tex), (11.6, 12.2, 7.4, trim)]
    lip = (12.2, 14.4, 7.4, 8.8)
    for y0, y1, d, t in prof:
        if kind == "straight": m.box(0, y0, 16 - d, 16, y1, 16, t)
        elif kind == "outer": m.box(16 - d, y0, 16 - d, 16, y1, 16, t)
        else: m.box(0, y0, 16 - d, 16, y1, 16, t); m.box(0, y0, 0, d, y1, 16 - d, t)
    y0, y1, a, c = lip
    if kind == "straight":
        m.box(0, y0 - 0.6, 16 - c, 16, y1, 16 - a, tex); m.box(0, y1, 16 - c - 0.2, 16, y1 + 0.5, 16 - a, trim); m.box(0, 12.2, 9.4, 16, 12.7, 15, glow, L)
    elif kind == "outer":
        m.box(16 - c, y0 - 0.6, 16 - c, 16, y1, 16 - a, tex); m.box(16 - c, y0 - 0.6, 16 - a, 16 - a, y1, 16, tex)
        m.box(16 - c - 0.2, y1, 16 - c - 0.2, 16, y1 + 0.5, 16 - a, trim); m.box(16 - c - 0.2, y1, 16 - a, 16 - a, y1 + 0.5, 16, trim); m.box(9.4, 12.2, 9.4, 16, 12.7, 16, glow, L)
    else:
        m.box(a, y0 - 0.6, 16 - c, 16, y1, 16 - a, tex); m.box(a, y0 - 0.6, 0, c, y1, 16 - c, tex)
        m.box(a, y1, 16 - c - 0.2, 16, y1 + 0.5, 16 - a, trim); m.box(a, y1, 0, c + 0.2, y1 + 0.5, 16 - c - 0.2, trim)
        m.box(1, 12.2, 9.4, 16, 12.7, 15, glow, L); m.box(1, 12.2, 0, 6.6, 12.7, 9.4, glow, L)
    return m


def mirror(m):
    """좌우로 뒤집는다."""
    o = Model()
    for q in m.boxes:
        n = dict(q, a=[16 - q["b"][0], q["a"][1], q["a"][2]], b=[16 - q["a"][0], q["b"][1], q["b"][2]])
        n["faces"] = [{"west": "east", "east": "west"}.get(f, f) for f in q["faces"]]
        n["uv"] = {}
        if q["rot"]:
            ax, an, (x, y, z) = q["rot"]
            n["rot"] = (ax, an if ax == "x" else -an, (16 - x, y, z))
        o.boxes.append(n)
    return o


def corners(b, name, make, when):
    """straight / inner(오른쪽으로 꺾임) / outer 모델을 좌우 네 모서리에 단다."""
    inner, outer = make("inner"), make("outer")
    b.part(name, make("straight"), when, "!inner_left,!inner_right,!outer_left,!outer_right")
    b.part(name + "_inner_r", inner, when, "inner_right")
    b.part(name + "_inner_l", mirror(inner), when, "inner_left,!inner_right")
    b.part(name + "_outer_r", outer, when, "outer_right,!inner_right,!inner_left")
    b.part(name + "_outer_l", mirror(outer), when, "outer_left,!outer_right,!inner_right,!inner_left")


for f, t, g in (("white", "mat/plaster", "mat/gold"), ("gold", "mat/gold", "mat/brass"), ("walnut", "mat/walnut", "mat/gold")):
    for lit in (True, False):
        corners(b, f + ("" if lit else "_off"), lambda k, t=t, g=g, lit=lit: cove(k, t, g, lit), {"finish": f, "lit": str(lit).lower()})

CUR = ["burgundy", "navy", "emerald", "black", "red"]
b = Block("velvet_curtain", "벨벳 커튼", "Velvet Curtain", "decor_casino", place="wall", collision="none", sound="wool", map="red", particle="mat/velvet_burgundy",
          props={"facing": F, "color": CUR, "style": ["closed", "tied_left", "tied_right"]}, defaults={"facing": "north", "color": "burgundy", "style": "closed"},
          shapes=[dict(when={"style": "tied_left"}, boxes=[[8, 0, 10, 16, 16, 16]]), dict(when={"style": "tied_right"}, boxes=[[0, 0, 10, 8, 16, 16]]), dict(boxes=[[0, 0, 10, 16, 16, 16]])],
          items=[{"color": c} for c in CUR], tip=["세로로 쌓으면 위에는 봉과 덧단, 아래에는 금술이 저절로 붙습니다.", "도구로 '왼쪽/오른쪽 묶음'을 고르면 걷은 커튼이 됩니다."],
          note="세로로 이어진다. 맨 위 칸에 봉과 덧단, 맨 아래 칸에 금술. tied_left = 마주 볼 때 왼쪽으로 걷어 묶은 모양.")


def folds(m, x0, x1, n, tex, y0=0, y1=16, gather=0.0):
    w = (x1 - x0) / n
    for i in range(n):
        d = (2.6, 1.0, 2.0, 0.6)[i % 4] + gather
        m.box(x0 + i * w, y0, 14.4 - d, x0 + (i + 1) * w, y1, 14.6, tex)


for c in CUR:
    t = "mat/velvet_" + c
    m = Model(); folds(m, 0, 16, 8, t); b.part(c, m, {"color": c, "style": "closed"})
    tl = Model(); folds(tl, 8.5, 16, 6, t, gather=0.8); tl.box(8.2, 6.4, 10.4, 16, 8, 15, "mat/gold"); tl.box(8.6, 2.4, 10.2, 9.4, 6.4, 11, "mat/gold"); tl.box(8.3, 1.2, 9.9, 9.7, 2.4, 11.3, "mat/brass")
    folds(tl, 7.4, 8.5, 1, t, 9, 16); folds(tl, 6.2, 7.4, 1, t, 12, 16)
    plain = Model(); folds(plain, 8.5, 16, 6, t, gather=0.8)
    for side, md, pl in (("tied_left", tl, plain), ("tied_right", mirror(tl), mirror(plain))):
        b.part(c + "_" + side, md, {"color": c, "style": side}, "down,!up"); b.part(c + "_" + side + "_mid", pl, {"color": c, "style": side}, "up"); b.part(c + "_" + side + "_one", md, {"color": c, "style": side}, "!down,!up")
    top = Model(); top.box(0, 13.4, 9.6, 16, 14.8, 11, "mat/gold"); top.box(0, 10.6, 10.6, 16, 16, 11.4, t); top.box(0, 10, 10.5, 16, 10.7, 11.5, "mat/velvet_gold")
    for x in range(8): top.box(x * 2 + 0.5, 9.1, 10.7, x * 2 + 1.5, 10, 11.3, "mat/velvet_gold")
    b.part(c + "_top", top, {"color": c}, "!up")
    bot = Model(); folds(bot, 0, 16, 8, "mat/velvet_gold", 0.2, 1.8, 0.15); b.part(c + "_hem", bot, {"color": c, "style": "closed"}, "!down")
    bl = Model(); folds(bl, 8.5, 16, 6, "mat/velvet_gold", 0.2, 1.8, 0.95); b.part(c + "_hem_l", bl, {"color": c, "style": "tied_left"}, "!down"); b.part(c + "_hem_r", mirror(bl), {"color": c, "style": "tied_right"}, "!down")

CELLS33 = [[0, 0, 0], [1, 0, 0], [-1, 0, 0], [0, 1, 0], [1, 1, 0], [-1, 1, 0], [0, 2, 0], [1, 2, 0], [-1, 2, 0]]
b = Block("cashier_window", "칩 교환 창구 (CASHIER)", "Cashier Window", "decor_casino", kind="cashier", cells=CELLS33, sound="wood", map="gold", light=9, particle="mat/walnut",
          props={"facing": F, "part": {"min": 0, "max": 8}}, defaults={"facing": "north", "part": "0"}, shapes=[dict(when={"part": p}, boxes=[[0, 0, 2, 16, 16, 16]]) for p in "012"] + [dict(boxes=[[0, 0, 6, 16, 16, 16]])],
          tip=["우클릭하면 칩 교환소와 똑같은 창이 열립니다 (잔액·무료 칩 기록 공유).", "가로 3칸, 세로 3칸."],
          note="3×3칸 구조물. 기존 칩 교환소(chip_exchange)의 창을 그대로 열며 새 화폐나 기록이 없다. part 0 이 가운데 아래 칸.")
m = Model()
m.box(-16, 0, 3, 32, 14, 16, "mat/walnut"); m.box(-16, 0, 2.4, 32, 2, 16, "mat/walnut_dark"); m.box(-16, 14, 2, 32, 15.4, 16, "wall/black_marble", scale=0.25); m.box(-16, 13.4, 2.4, 32, 14, 3, "mat/gold")
for i in range(3):
    x = -16 + i * 16
    m.box(x + 2, 3.4, 2.6, x + 14, 12.4, 3, "mat/walnut_dark"); m.box(x + 3, 4.4, 2.3, x + 13, 11.4, 2.6, "mat/walnut")
    for a in ((2, 3.4, 14, 3.9), (2, 11.9, 14, 12.4)): m.box(x + a[0], a[1], 2.2, x + a[2], a[3], 2.6, "mat/gold")
for x0, x1 in ((-16, -13.4), (29.4, 32)):
    m.box(x0, 15.4, 5, x1, 40, 12, "mat/walnut"); m.box(x0 + 0.8, 17, 4.6, x1 - 0.8, 38, 5, "mat/gold")
m.box(-13.4, 15.4, 14.6, 29.4, 40, 16, "mat/walnut_dark")
m.box(-13.4, 21, 7.6, 29.4, 38.4, 7.9, "mat/glass"); m.box(-13.4, 20.2, 7, 29.4, 21, 8.6, "mat/brass"); m.box(-13.4, 38.4, 7, 29.4, 39.2, 8.6, "mat/brass")
for i in range(11):
    x = -11.6 + i * 3.96
    if abs(x - 8) < 3: continue
    m.box(x - 0.35, 21, 6.7, x + 0.35, 38.4, 7.4, "mat/brass")
    m.box(x - 0.6, 29, 6.5, x + 0.6, 30.2, 7.55, "mat/gold")
for a in ((4.6, 21, 5.2, 31.4), (10.8, 21, 11.4, 31.4), (4.6, 30.8, 11.4, 31.4)): m.box(a[0], a[1], 6.6, a[2], a[3], 7.5, "mat/gold")
m.box(4, 15.4, 5.4, 12, 15.9, 11, "mat/brass"); m.box(4.6, 15.6, 6, 11.4, 16, 10.4, "mat/velvet_emerald")
for i, (x, z, n) in enumerate(((-11, 11, 12), (-8, 11.6, 16), (-5, 11, 9), (-9.6, 8.6, 7), (14.6, 11.4, 14), (17.6, 11, 18), (20.6, 11.8, 10))): chips(m, x, z, 15.4, n, CHIP[i % 5], 1.25)
# 뒤쪽 금고
m.box(21.5, 15.4, 10, 28.8, 25, 14.6, "mat/iron"); m.box(22.2, 16.2, 9.4, 28.1, 24.3, 10, "mat/brushed"); m.octo(25.1, 9.2, 0.1, 20, 20.1, "mat/gold")
for a in range(3): m.box(23.5, 20, 8.7, 26.7, 20.5, 9.4, "mat/gold", rot=("z", a * 60, (25.1, 20.25, 9)))
# 머리 간판
m.box(-16, 40, 3.6, 32, 47.4, 16, "mat/walnut"); m.box(-16, 47.4, 3, 32, 48, 16, "mat/gold"); m.box(-16, 40, 3, 32, 40.8, 16, "mat/gold"); m.box(-13, 41.4, 3.2, 29, 46.8, 3.6, "mat/marquee_bed")
letters(m, "CASHIER", 8, 41.9, 3.2, 0.62, 0xFFD27A, 15)
for i in range(4):
    for x in (-11.6 + i * 1.9, 21.9 + i * 1.9): m.box(x - 0.5, 43.6, 2.6, x + 0.5, 44.6, 3.2, 0xFFE9B8, 15)
m.box(-12, 39.4, 9, 28, 40, 13, 0xFFE4AE, 15)
b.split("window", m)

b = Block("safe", "금고", "Casino Safe", "decor_casino", sound="metal", map="metal", toggle="open", particle="mat/iron", props={"facing": F, "open": B}, defaults={"facing": "north", "open": "false"},
          shapes=[dict(boxes=[[1, 0, 2, 15, 16, 16]])], items=[{"open": "false"}, {"open": "true"}])
m = Model()
m.box(1, 0.8, 3, 2.4, 15.6, 16, "mat/iron"); m.box(13.6, 0.8, 3, 15, 15.6, 16, "mat/iron"); m.box(2.4, 14.2, 3, 13.6, 15.6, 16, "mat/iron"); m.box(2.4, 0.8, 3, 13.6, 2.2, 16, "mat/iron"); m.box(2.4, 2.2, 14.6, 13.6, 14.2, 16, "mat/black")
for x in (1.4, 12.6): m.box(x, 0, 3.6, x + 2, 0.8, 5.6, "mat/gold"); m.box(x, 0, 13, x + 2, 0.8, 15, "mat/gold")
for a in ((1, 15.0, 15, 15.6), (1, 0.8, 15, 1.4)): m.box(a[0] - 0.1, a[1], 2.8, a[2] + 0.1, a[3], 3.2, "mat/gold")
inside = Model(); inside.add(m); inside.box(2.4, 8, 5, 13.6, 8.6, 14.6, "mat/iron")
for i, (x, y) in enumerate(((3, 2.2), (6.6, 2.2), (10.2, 2.2), (4.8, 3.6), (8.4, 3.6), (6.6, 5))): inside.box(x, y, 7, x + 3, y + 1.3, 13, "mat/gold")
for i in range(4): chips(inside, 4 + i * 2.7, 9, 8.6, 5 + i * 3 % 7, CHIP[i], 1.1)


def safe_door(m):
    m.box(2.4, 2.2, 2.6, 13.6, 14.2, 4.4, "mat/brushed"); m.box(3.2, 3, 2.2, 12.8, 13.4, 2.6, "mat/iron")
    m.octo(8, 2.0, 0.01, 8, 8.01, "mat/gold")
    for a in range(4): m.box(5.4, 7.9, 1.5, 10.6, 8.5, 2.2, "mat/gold", rot=("z", a * 45, (8, 8.2, 1.8)))
    m.box(7.2, 7.4, 1.2, 8.8, 9, 2.2, "mat/brass"); m.box(10.6, 11, 1.8, 12, 12.4, 2.2, "mat/chrome"); m.box(3.6, 6, 1.6, 4.4, 10.4, 2.2, "mat/gold")


shut = Model(); shut.add(m); safe_door(shut)
b.part("closed", shut, {"open": "false"})
dr = Model(); safe_door(dr)
for q in dr.boxes: q["rot"] = None
door = Model(); door.box(12.6, 2.2, -8, 14.4, 14.2, 3, "mat/brushed"); door.box(12.2, 3, -7.2, 12.6, 13.4, 2.2, "mat/iron"); door.box(14.4, 7.4, -3.4, 15.4, 9, -1.8, "mat/gold")
inside.add(door); b.part("open", inside, {"open": "true"})

b = Block("chip_pile", "칩 더미", "Chip Pile", "decor_casino", collision="none", sound="metal", map="none", particle="mat/gold", props={"facing": F, "kind": ["stacks", "tower", "scattered", "tray"]},
          defaults={"facing": "north", "kind": "stacks"}, shapes=[dict(boxes=[[2, 0, 2, 14, 6, 14]])], items=[{"kind": k} for k in ("stacks", "tower", "scattered", "tray")])
m = Model()
for i, (x, z, n) in enumerate(((5, 5, 9), (8, 4.6, 13), (11, 5.2, 6), (5.4, 8, 14), (8.4, 7.8, 8), (11.4, 8.2, 11), (7, 11, 5), (10, 11.2, 9))): chips(m, x, z, 0, n, CHIP[i % 5], 1.3)
b.part("stacks", m, {"kind": "stacks"})
m = Model()
for i, (x, z, n) in enumerate(((8, 8, 30), (5.2, 7.2, 22), (10.8, 8.4, 18), (7.6, 5.2, 14), (8.6, 10.8, 25), (5.4, 10.2, 10), (11, 5.4, 7))): chips(m, x, z, 0, n, CHIP[(i * 2) % 5], 1.3)
b.part("tower", m, {"kind": "tower"})
m = Model(); R = random.Random(4)
for i in range(16):
    x, z, c = R.uniform(3, 13), R.uniform(3, 13), CHIP[i % 5]
    y = i * 0.05
    m.box(x - 1.3, y, z - 1.3, x + 1.3, y + 0.45, z + 1.3, c, rot=("y", R.uniform(-45, 45), (x, 0, z))); m.box(x - 0.6, y + 0.45, z - 0.6, x + 0.6, y + 0.48, z + 0.6, 0xF2EBDC, faces="u", rot=("y", R.uniform(-45, 45), (x, 0, z)))
b.part("scattered", m, {"kind": "scattered"})
m = Model(); m.box(2, 0, 4, 14, 1, 12, "mat/walnut"); m.box(2, 1, 4, 14, 2, 4.6, "mat/gold"); m.box(2, 1, 11.4, 14, 2, 12, "mat/gold"); m.box(2, 1, 4.6, 2.6, 2, 11.4, "mat/gold"); m.box(13.4, 1, 4.6, 14, 2, 11.4, "mat/gold")
for i in range(5):
    x = 3.7 + i * 2.15
    for k in range(8): m.box(x - 0.95, 1, 5 + k * 0.78, x + 0.95, 2.9, 5.7 + k * 0.78, CHIP[i] if k % 2 == 0 else mix(CHIP[i], 0xFFFFFF, 0.3))
b.part("tray", m, {"kind": "tray"})

b = Block("rope_stanchion", "벨벳 로프 기둥", "Velvet Rope Stanchion", "decor_casino", kind="link", sound="metal", map="gold", particle="mat/gold", props={"finish": ["gold", "chrome", "black"]}, defaults={"finish": "gold"},
          shapes=[dict(boxes=[[5, 0, 5, 11, 16, 11]], collision=[[6.5, 0, 6.5, 9.5, 16, 9.5]])], items=[{"finish": f} for f in ("gold", "chrome", "black")],
          tip=["3칸 안에 있는 기둥과 저절로 이어집니다 (웅크리고 놓으면 잇지 않음).", "먼 기둥은 벨벳 로프 아이템으로 두 기둥을 차례로 누르세요."],
          note="로프는 먼저 놓인(누른) 기둥의 Links 에 저장된다. 대각선·높이 차이 모두 가능하고 로프에는 충돌이 없다. 길어도 0.55칸까지만 처져 바닥에 끌리지 않는다.",
          data=[field("Rope", "enum", "red", values=["red", "black", "navy", "burgundy", "emerald"]), field("Sag", "int", 18, min=0, max=50)])
for f in ("gold", "chrome", "black"):
    t = "mat/" + f; g = "mat/gold" if f == "black" else t
    m = Model(); m.octo(8, 8, 3.6, 0, 0.8, t); m.octo(8, 8, 2.6, 0.8, 1.4, g); m.octo(8, 8, 0.8, 1.4, 13.2, t, caps=""); m.octo(8, 8, 1.5, 13.2, 14.8, g); m.octo(8, 8, 1.0, 14.8, 15.2, t); m.octo(8, 8, 1.3, 15.2, 16.2, t)
    b.part(f, m, {"finish": f})

BOARD = [field("Width", "int", 5, min=2, max=12), field("Height", "int", 2, min=1, max=6)]
b = Block("jackpot_board", "잭팟 전광판", "Jackpot Board", "decor_casino", icon="jackpot_board", defaults={"facing": "north", "mount": "wall", "light": "10"}, **SIGN,
          tip=["모든 슬롯머신이 함께 쌓는 잭팟을 실시간으로 보여 줍니다.", "당첨되면 20초 동안 축하 화면으로 바뀝니다."],
          note="금액·마지막 당첨은 서버의 카지노 기록에서 읽어 값이 바뀔 때만 보낸다. 블록에는 모양 설정만 저장된다.",
          data=[field("Width", "int", 5, min=2, max=12), field("Height", "int", 3, min=2, max=6), field("Color", "color", "#ffc93c"), field("SubColor", "color", "#ff3b30"),
                field("Frame", "enum", "gold", values=["gold", "brass", "chrome", "black"]), field("Bulbs", "bool", True), field("DoubleSided", "bool", False), DROP])
