"""꾸미기 블록 생성기의 공통 도구: 상자 모델 만들기, 파일 쓰기.

모델 좌표는 1/16 칸, 앞면은 북쪽(z=0). 마주 보는 사람의 왼쪽은 x=16, 오른쪽은 x=0 이다.
"""
import json
import math
from pathlib import Path

MOD = Path(__file__).resolve().parents[2]
RES = MOD / "src/main/resources"
ASSETS = RES / "assets/newyearcountdown"
NS = "newyearcountdown"
FACES = {"down": (1, 0), "up": (1, 1), "north": (2, 0), "south": (2, 1), "west": (0, 0), "east": (0, 1)}
OPAQUE_NO = {"mat/glass", "mat/glass_amber", "mat/pine_sprig", "mat/pine", "mat/liquid", "mat/ice", "mat/leaf", "mat/leaf_red", "mat/leaf_white", "mat/leaf_pink", "mat/flame"}


def lum(c):
    return c if isinstance(c, tuple) else (c >> 16 & 255, c >> 8 & 255, c & 255)


class Palette:
    """단색 조각들이 쓰는 색표: 색마다 4×4 픽셀 칸 (mat/palette, 128×128)."""

    def __init__(self):
        self.colors = []
        self.index = {}

    def uv(self, rgb):
        if rgb not in self.index:
            self.index[rgb] = len(self.colors)
            self.colors.append(rgb)
            assert len(self.colors) <= 1024
        i = self.index[rgb]
        x, y = i % 32 * 0.5, i // 32 * 0.5
        return [x + 0.125, y + 0.125, x + 0.375, y + 0.375]


PAL = Palette()


class Model:
    """상자들로 된 모델. tex 는 'mat/gold' 같은 텍스처 이름이거나 0xRRGGBB 단색."""

    def __init__(self):
        self.boxes = []

    def box(self, x0, y0, z0, x1, y1, z1, tex, light=0, rot=None, skip="", faces=None, scale=1.0, shade=None):
        """rot = (축, 각도, (ox, oy, oz)). skip = 뺄 면들(d u n s w e). faces = 이 면들만. scale = 텍스처 배율."""
        a, b = [min(x0, x1), min(y0, y1), min(z0, z1)], [max(x0, x1), max(y0, y1), max(z0, z1)]
        letters = {"d": "down", "u": "up", "n": "north", "s": "south", "w": "west", "e": "east"}
        keep = [letters[c] for c in faces] if faces else [f for f in FACES if f[0] not in skip]
        self.boxes.append(dict(a=a, b=b, tex=tex, light=light, rot=rot, faces=keep, scale=scale, uv={}))
        return self.boxes[-1]

    def add(self, other, dx=0, dy=0, dz=0, s=1.0, turn=0, about=(0, 0, 0)):
        """다른 모델을 s 배로 줄여 옮겨 붙인다. turn = 수직 축으로 90° 몇 번 (about 둘레)."""
        for q in other.boxes:
            a = [about[i] + (q["a"][i] - about[i]) * s for i in range(3)]
            b = [about[i] + (q["b"][i] - about[i]) * s for i in range(3)]
            n = dict(q, a=a, b=b, faces=list(q["faces"]), uv=dict(q["uv"]))
            if q["rot"]:
                ax, an, o = q["rot"]
                n["rot"] = (ax, an, tuple(about[i] + (o[i] - about[i]) * s for i in range(3)))
            for _ in range(turn & 3):
                n = turned(n, about)
            for i, d in enumerate((dx, dy, dz)):
                n["a"][i] += d
                n["b"][i] += d
            if n["rot"]:
                ax, an, o = n["rot"]
                n["rot"] = (ax, an, (o[0] + dx, o[1] + dy, o[2] + dz))
            self.boxes.append(n)
        return self

    # -------------------------------------------------------------- 자주 쓰는 모양

    def octo(self, cx, cz, r, y0, y1, tex, light=0, caps="du", scale=1.0):
        """팔각 기둥."""
        h = r * math.tan(math.pi / 8)
        o = (cx, y0, cz)
        for i, rot in enumerate((None, ("y", 45, o))):
            for k, (hx, hz) in enumerate(((r, h), (h, r))):
                e = (i * 2 + k) * 0.012
                side = "we" if k == 0 else "ns"
                self.box(cx - hx, y0 + (e if "d" in caps else 0), cz - hz, cx + hx, y1 - (e if "u" in caps else 0), cz + hz, tex, light, rot, faces=side + caps, scale=scale)

    def lathe(self, cx, cz, y, profile, tex, light=0, sides=4, scale=1.0):
        """[(높이, 반지름[, 텍스처])] 를 아래에서 위로 쌓는다. sides=4 는 네모, 8 은 팔각."""
        for p in profile:
            h, r, t = p[0], p[1], p[2] if len(p) > 2 else tex
            if sides == 8:
                self.octo(cx, cz, r, y, y + h, t, light, scale=scale)
            else:
                self.box(cx - r, y, cz - r, cx + r, y + h, cz + r, t, light, scale=scale)
            y += h
        return y

    def beam(self, p, q, w, tex, light=0):
        """xy·yz·xz 평면 가운데 하나에 놓인 비스듬한 막대."""
        d = [q[i] - p[i] for i in range(3)]
        c = [(p[i] + q[i]) / 2 for i in range(3)]
        ln = math.sqrt(sum(v * v for v in d))
        if abs(d[2]) < 1e-6:      # xy 평면: 가로로 눕혀 z 축으로 돌린다
            self.box(c[0] - ln / 2, c[1] - w / 2, c[2] - w / 2, c[0] + ln / 2, c[1] + w / 2, c[2] + w / 2, tex, light, ("z", math.degrees(math.atan2(d[1], d[0])), tuple(c)))
        elif abs(d[0]) < 1e-6:    # yz 평면
            self.box(c[0] - w / 2, c[1] - w / 2, c[2] - ln / 2, c[0] + w / 2, c[1] + w / 2, c[2] + ln / 2, tex, light, ("x", -math.degrees(math.atan2(d[1], d[2])), tuple(c)))
        else:
            self.box(c[0] - ln / 2, c[1] - w / 2, c[2] - w / 2, c[0] + ln / 2, c[1] + w / 2, c[2] + w / 2, tex, light, ("y", -math.degrees(math.atan2(d[2], d[0])), tuple(c)))

    # -------------------------------------------------------------- 다듬기

    def cells(self, parts):
        """여러 칸 구조물: 돌지 않은 상자는 칸 경계에서 잘라 part 마다 제 칸 좌표의 모델로."""
        out = [Model() for _ in parts]
        for q in self.boxes:
            mid = [(q["a"][i] + q["b"][i]) / 2 for i in range(3)]
            if q["rot"]:
                best = min(range(len(parts)), key=lambda i: sum((mid[k] - parts[i][k] * 16 - 8) ** 2 for k in range(3)))
                p = parts[best]
                n = dict(q, a=[q["a"][k] - p[k] * 16 for k in range(3)], b=[q["b"][k] - p[k] * 16 for k in range(3)])
                n["rot"] = (q["rot"][0], q["rot"][1], tuple(q["rot"][2][k] - p[k] * 16 for k in range(3)))
                out[best].boxes.append(n)
                continue
            lo = [min(p[k] for p in parts) * 16 for k in range(3)]
            hi = [max(p[k] for p in parts) * 16 + 16 for k in range(3)]
            for i, p in enumerate(parts):
                a, b, faces = [], [], list(q["faces"])
                for k in range(3):
                    # 바깥 칸은 밖으로 나간 부분도 맡는다
                    c0 = -1e9 if p[k] * 16 == lo[k] else p[k] * 16
                    c1 = 1e9 if p[k] * 16 + 16 == hi[k] else p[k] * 16 + 16
                    s, t = max(q["a"][k], c0), min(q["b"][k], c1)
                    a.append(s)
                    b.append(t)
                    for f, (ax, side) in FACES.items():
                        if ax == k and f in faces and (s != q["a"][k] if side == 0 else t != q["b"][k]):
                            faces.remove(f)
                if any(b[k] - a[k] < 1e-6 and q["b"][k] - q["a"][k] > 1e-6 or b[k] < a[k] for k in range(3)):
                    continue
                out[i].boxes.append(dict(q, a=[a[k] - p[k] * 16 for k in range(3)], b=[b[k] - p[k] * 16 for k in range(3)], faces=faces, uv=dict(q["uv"])))
        return out

    def extent(self):
        a = [min((q["a"][i] for q in self.boxes), default=0) for i in range(3)]
        b = [max((q["b"][i] for q in self.boxes), default=16) for i in range(3)]
        return a, b

    def clean(self):
        """다른 상자 속에 묻힌 면을 빼고, 같은 평면에 겹친 면은 나중 것을 살짝 띄운다 (깜빡임 방지)."""
        flat = [q for q in self.boxes if not q["rot"]]
        for q in flat:
            for f in list(q["faces"]):
                ax, side = FACES[f]
                at = q["b" if side else "a"][ax]
                o = [i for i in range(3) if i != ax]
                for c in flat:
                    if c is q or c["tex"] in OPAQUE_NO:
                        continue
                    if (c["a"][ax] < at - 1e-6 and c["b"][ax] >= at + 0.02 if side else c["a"][ax] <= at - 0.02 and c["b"][ax] > at + 1e-6) or \
                            (abs(c["a"][ax] - at) < 1e-6 and c["b"][ax] > at + 0.02 if side else abs(c["b"][ax] - at) < 1e-6 and c["a"][ax] < at - 0.02):
                        if all(c["a"][i] <= q["a"][i] + 1e-6 and c["b"][i] >= q["b"][i] - 1e-6 for i in o):
                            q["faces"].remove(f)
                            break
        for i, q in enumerate(flat):
            for f in q["faces"]:
                ax, side = FACES[f]
                o = [k for k in range(3) if k != ax]
                for _ in range(8):
                    at = q["b" if side else "a"][ax]
                    hit = any(f in c["faces"] and abs(c["b" if side else "a"][ax] - at) < 0.008 and all(min(c["b"][k], q["b"][k]) - max(c["a"][k], q["a"][k]) > 0.01 for k in o) for c in flat[:i])
                    if not hit:
                        break
                    q["b" if side else "a"][ax] += 0.016 if side else -0.016
        return self

    def json(self, display=None, particle="mat/walnut"):
        tex, elems = {}, []

        def ref(t):
            if t not in tex:
                tex[t] = "t%d" % len(tex)
            return "#" + tex[t]

        for q in self.boxes:
            a, b = q["a"], q["b"]
            faces = {}
            for f in q["faces"]:
                ax, side = FACES[f]
                o = [k for k in range(3) if k != ax]
                if any(b[k] - a[k] < 1e-4 for k in o):
                    continue
                if isinstance(q["tex"], int):
                    e = {"uv": PAL.uv(q["tex"]), "texture": ref("mat/palette")}
                else:
                    e = {"uv": q["uv"].get(f) or auto_uv(f, a, b, q["scale"]), "texture": ref(q["tex"])}
                at = b[ax] if side else a[ax]
                if not q["rot"] and abs(at - (16 if side else 0)) < 1e-6:
                    e["cullface"] = f
                faces[f] = e
            if not faces:
                continue
            el = {"from": [round(v, 4) for v in a], "to": [round(v, 4) for v in b], "faces": faces}
            for v in el["from"] + el["to"]:
                assert -16.001 <= v <= 32.001, (el, q["tex"])
            if q["rot"]:
                el["rotation"] = {"origin": [round(v, 4) for v in q["rot"][2]], "axis": q["rot"][0], "angle": round(q["rot"][1], 3)}
            if q["light"]:
                el["light_emission"] = q["light"]
                el["shade"] = False
            elems.append(el)
        textures = {v: f"{NS}:block/decor/{k}" for k, v in tex.items()}
        textures["particle"] = f"{NS}:block/decor/{particle}"
        return {"parent": "minecraft:block/block", "textures": textures, "elements": elems, **({"display": display} if display else {})}


def turned(q, about):
    """수직 축으로 시계 방향 90° (북→동)."""
    cx, cz = about[0], about[2]

    def t(x, z):
        return cx - (z - cz), cz + (x - cx)

    x0, z0 = t(q["a"][0], q["a"][2])
    x1, z1 = t(q["b"][0], q["b"][2])
    n = dict(q, a=[min(x0, x1), q["a"][1], min(z0, z1)], b=[max(x0, x1), q["b"][1], max(z0, z1)])
    m = {"north": "east", "east": "south", "south": "west", "west": "north", "up": "up", "down": "down"}
    n["faces"] = [m[f] for f in q["faces"]]
    n["uv"] = {m[f]: v for f, v in q["uv"].items()}
    if q["rot"]:
        ax, an, o = q["rot"]
        ox, oz = t(o[0], o[2])
        ax, an = {"y": ("y", an), "x": ("z", an), "z": ("x", -an)}[ax]
        n["rot"] = (ax, an, (ox, o[1], oz))
    return n


def auto_uv(f, a, b, scale):
    """자리에 맞춘 텍스처 좌표. 한 장(16)을 벗어나면 통째로 옮기고, 16 보다 크면 늘인다."""
    ax, _ = FACES[f]
    if ax == 1:
        u0, u1, v0, v1 = a[0], b[0], a[2], b[2]
    elif ax == 2:
        u0, u1, v0, v1 = a[0], b[0], 16 - b[1], 16 - a[1]
    else:
        u0, u1, v0, v1 = a[2], b[2], 16 - b[1], 16 - a[1]

    def fit(p, q):
        w = min(16, (q - p) * scale)
        s = p * scale - math.floor(p * scale / 16) * 16
        if s + w > 16:
            s = 16 - w
        return round(s, 4), round(s + w, 4)

    (u0, u1), (v0, v1) = fit(u0, u1), fit(v0, v1)
    return [u0, v0, u1, v1]


# -------------------------------------------------------------- 5×7 글자 (간판 글씨를 상자로)

FONT = {
    "A": "01110 10001 10001 11111 10001 10001 10001", "C": "01111 10000 10000 10000 10000 10000 01111", "S": "01111 10000 10000 01110 00001 00001 11110",
    "H": "10001 10001 10001 11111 10001 10001 10001", "I": "111 010 010 010 010 010 111", "E": "11111 10000 10000 11110 10000 10000 11111",
    "R": "11110 10001 10001 11110 10100 10010 10001", "B": "11110 10001 10001 11110 10001 10001 11110", "O": "01110 10001 10001 10001 10001 10001 01110",
}


def letters(m, text, cx, y, z, p, tex, light=0, depth=0.5):
    """북쪽 면(z)에 붙은 글자. 마주 볼 때 왼쪽부터 읽히게 x 가 큰 쪽에서 시작한다."""
    w = sum(len(FONT[c].split()[0]) + 1 for c in text) - 1
    x = cx + w * p / 2
    for c in text:
        rows = FONT[c].split()
        for r, row in enumerate(rows):
            i = 0
            while i < len(row):
                if row[i] == "1":
                    n = 1
                    while i + n < len(row) and row[i + n] == "1":
                        n += 1
                    m.box(x - (i + n) * p, y + (6 - r) * p, z - depth, x - i * p, y + (7 - r) * p, z, tex, light, skip="s")
                    i += n
                else:
                    i += 1
        x -= (len(rows[0]) + 1) * p


def write(path, obj):
    path.parent.mkdir(parents=True, exist_ok=True)
    text = json.dumps(obj, ensure_ascii=False, separators=(",", ":")) if "models" in str(path) else json.dumps(obj, ensure_ascii=False, indent=1)
    path.write_text(text + "\n", encoding="utf8", newline="\n")
