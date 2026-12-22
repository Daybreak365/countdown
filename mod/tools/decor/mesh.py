"""다각형 모델: 상자로는 못 만드는 경사·곡면·돌려 깎은 모양. 칸 블록은 1/16 칸 좌표(앞 = 북쪽 z=0), 큰 장식(shape)은 아무 단위나.

면은 바깥에서 볼 때 반시계 방향. 칸 블록의 면은 blockstates JSON 에, 큰 장식은 decor_shapes/*.json 에 담는다.
"""
import math

import numpy as np

from core import PAL


def norm(v):
    v = np.asarray(v, float)
    n = np.linalg.norm(v)
    return v / n if n > 1e-12 else v


def rot(axis, deg):
    a = math.radians(deg)
    c, s = math.cos(a), math.sin(a)
    return np.array({"x": [[1, 0, 0], [0, c, -s], [0, s, c]], "y": [[c, 0, s], [0, 1, 0], [-s, 0, c]], "z": [[c, -s, 0], [s, c, 0], [0, 0, 1]]}[axis])


class Mesh:
    """polys: (점 N×3, 텍스처, 빛 0/1, uv 또는 None, 깜빡임 번호)."""

    def __init__(self):
        self.polys = []

    def poly(self, pts, tex, light=0, uv=None, k=0):
        p = np.asarray(pts, float)
        keep = [i for i in range(len(p)) if np.linalg.norm(p[i] - p[i - 1]) > 1e-6]
        if len(keep) < 3:
            return self
        if np.linalg.norm(self.area(p[keep])) < 1e-7:
            return self
        self.polys.append((p[keep], tex, light, None if uv is None else np.asarray(uv, float)[keep], k))
        return self

    @staticmethod
    def area(p):
        n = np.zeros(3)
        for i in range(1, len(p) - 1):
            n += np.cross(p[i] - p[0], p[i + 1] - p[0])
        return n / 2

    # ------------------------------------------------------------ 모양

    def box(self, x0, y0, z0, x1, y1, z1, tex, light=0, skip="", k=0):
        x0, x1, y0, y1, z0, z1 = min(x0, x1), max(x0, x1), min(y0, y1), max(y0, y1), min(z0, z1), max(z0, z1)
        f = {"n": [(x1, y1, z0), (x1, y0, z0), (x0, y0, z0), (x0, y1, z0)], "s": [(x0, y1, z1), (x0, y0, z1), (x1, y0, z1), (x1, y1, z1)],
             "w": [(x0, y1, z0), (x0, y0, z0), (x0, y0, z1), (x0, y1, z1)], "e": [(x1, y1, z1), (x1, y0, z1), (x1, y0, z0), (x1, y1, z0)],
             "u": [(x0, y1, z0), (x0, y1, z1), (x1, y1, z1), (x1, y1, z0)], "d": [(x0, y0, z1), (x0, y0, z0), (x1, y0, z0), (x1, y0, z1)]}
        for c, p in f.items():
            if c not in skip:
                self.poly(p, tex, light, k=k)
        return self

    def prism(self, prof, a, b, tex, axis="x", ends=True, light=0, cut=(0, 0), skip=(), texs=None):
        """단면(시계 방향 아님: 바깥에서 볼 때 순서는 알아서 맞춘다)을 a→b 로 늘인다.
        axis x: 단면은 (z, y). axis y: (x, z). axis z: (x, y). cut = 양 끝을 단면 첫 좌표에 비례해 깎는 비율 (연귀 맞춤)."""
        prof = [tuple(p) for p in prof]
        s = sum(prof[i - 1][0] * prof[i][1] - prof[i][0] * prof[i - 1][1] for i in range(len(prof)))
        if s < 0:
            prof = prof[::-1]
            if texs: texs = texs[::-1][1:] + texs[::-1][:1]
        put = {"x": lambda p, t: (t, p[1], p[0]), "y": lambda p, t: (p[0], t, p[1]), "z": lambda p, t: (p[0], p[1], t)}[axis]
        A = [put(p, a + cut[0] * p[0]) for p in prof]
        B = [put(p, b + cut[1] * p[0]) for p in prof]
        flip = axis != "z"
        n = len(prof)
        for i in range(n):
            if i in skip:
                continue
            q = [A[i], A[(i + 1) % n], B[(i + 1) % n], B[i]]
            self.poly(q if not flip else q[::-1], texs[i] if texs else tex, light)
        if ends in (True, "a"):
            self.poly(A[::-1] if not flip else A, tex, light)
        if ends in (True, "b"):
            self.poly(B if not flip else B[::-1], tex, light)
        return self

    def lathe(self, prof, tex, n=16, c=(0, 0), flute=0, turn=0.5, light=0, caps=True, texs=None, k=0):
        """세로로 돌려 깎기. prof = [(y, r)] 아래에서 위로. flute = 홈 깊이 비율(짝수 점은 볼록, 홀수 점은 오목)."""
        def ring(y, r, fl):
            return [(c[0] + math.cos(2 * math.pi * (i + turn) / n) * r * (1 - (fl if i % 2 else 0)), y, c[1] + math.sin(2 * math.pi * (i + turn) / n) * r * (1 - (fl if i % 2 else 0))) for i in range(n)]
        rings = [ring(p[0], max(p[1], 1e-4), p[2] if len(p) > 2 else flute) for p in prof]
        for j in range(len(rings) - 1):
            for i in range(n):
                a, b = rings[j], rings[j + 1]
                self.poly([b[i], b[(i + 1) % n], a[(i + 1) % n], a[i]], texs[j] if texs else tex, light, k=k)
        if caps:
            if prof[0][1] > 1e-3: self.poly(rings[0], texs[0] if texs else tex, light, k=k)
            if prof[-1][1] > 1e-3: self.poly(rings[-1][::-1], texs[-1] if texs else tex, light, k=k)
        return self

    def tube(self, path, radii, tex, n=8, light=0, caps=True, flat=1.0, up=(0, 1, 0), k=0):
        """길을 따라가는 관. radii = 수 하나 또는 점마다 r 또는 (가로 r, 세로 r)."""
        path = [np.asarray(p, float) for p in path]
        if not isinstance(radii, (list, tuple)) or len(radii) != len(path):
            radii = [radii] * len(path)
        rings, side = [], None
        for i, p in enumerate(path):
            d = norm(path[min(i + 1, len(path) - 1)] - path[max(i - 1, 0)])
            s = np.cross(d, up)
            if np.linalg.norm(s) < 0.05:
                s = side if side is not None else np.cross(d, (0, 0, 1) if abs(d[2]) < 0.9 else (1, 0, 0))
            s = norm(s - d * np.dot(s, d))
            if side is not None and np.dot(s, side) < 0:
                s = -s
            side = s
            t = np.cross(s, d)
            r = radii[i] if isinstance(radii[i], (tuple, list)) else (radii[i], radii[i] * flat)
            rings.append([p + s * math.cos(2 * math.pi * (j + 0.5) / n) * r[0] + t * math.sin(2 * math.pi * (j + 0.5) / n) * r[1] for j in range(n)])
        for a, b in zip(rings, rings[1:]):
            for j in range(n):
                self.poly([a[j], a[(j + 1) % n], b[(j + 1) % n], b[j]], tex, light, k=k)
        if caps:
            self.poly(rings[0][::-1], tex, light, k=k)
            self.poly(rings[-1], tex, light, k=k)
        return self

    def ball(self, c, r, tex, n=10, m=6, light=0, squash=None, turn=None, k=0):
        """타원체. r = 수 또는 (x, y, z). turn = 회전 행렬."""
        r = (r, r, r) if np.isscalar(r) else r
        T = np.eye(3) if turn is None else turn
        pt = lambda i, j: np.asarray(c, float) + T @ np.array([math.cos(2 * math.pi * i / n) * math.sin(math.pi * j / m) * r[0], -math.cos(math.pi * j / m) * r[1], math.sin(2 * math.pi * i / n) * math.sin(math.pi * j / m) * r[2]])
        for j in range(m):
            for i in range(n):
                self.poly([pt(i, j + 1), pt(i + 1, j + 1), pt(i + 1, j), pt(i, j)], tex, light, k=k)
        return self

    def hull_star(self, pts, z, tex, back=None, light=0, k=0):
        """별 모양: 테두리 점들(반시계)과 앞뒤 꼭짓점(중심 ±z)을 잇는다."""
        n = len(pts)
        for i in range(n):
            a, b = pts[i], pts[(i + 1) % n]
            t = tex if not isinstance(tex, (list, tuple)) else tex[i % len(tex)]
            self.poly([(0, 0, z), (a[0], a[1], 0), (b[0], b[1], 0)], t, light, k=k)
            self.poly([(0, 0, -(back or z)), (b[0], b[1], 0), (a[0], a[1], 0)], t, light, k=k)
        return self

    def slab(self, pts, z0, z1, tex, light=0, side=None, k=0):
        """평면 다각형(볼록, 반시계, 앞 = +z)에 두께."""
        self.poly([(x, y, z1) for x, y in pts], tex, light, k=k)
        self.poly([(x, y, z0) for x, y in pts[::-1]], tex, light, k=k)
        for i in range(len(pts)):
            a, b = pts[i], pts[(i + 1) % len(pts)]
            self.poly([(a[0], a[1], z1), (a[0], a[1], z0), (b[0], b[1], z0), (b[0], b[1], z1)], side or tex, light, k=k)
        return self

    # ------------------------------------------------------------ 바꾸기

    def add(self, o, move=(0, 0, 0), s=1.0, turn=None, tex=None):
        s = np.asarray((s, s, s) if np.isscalar(s) else s, float)
        T = np.eye(3) if turn is None else turn
        flip = np.prod(s) * np.linalg.det(T) < 0
        for p, t, l, uv, k in o.polys:
            if tex and isinstance(t, str) and tex.get(t, t) is None: continue      # 이 상태에는 없는 재질 자리
            q = (p * s) @ T.T + np.asarray(move, float)
            self.polys.append((q[::-1] if flip else q, (tex or {}).get(t, t) if isinstance(t, str) else t, l, None if uv is None else (uv[::-1] if flip else uv), k))
        return self

    def turned(self, n, about=(8, 8)):
        """수직 축으로 시계 방향 90°×n (북→동)."""
        out = Mesh()
        for p, t, l, uv, k in self.polys:
            for _ in range(n & 3):
                p = np.stack([about[0] - (p[:, 2] - about[1]), p[:, 1], about[1] + (p[:, 0] - about[0])], 1)
            out.polys.append((p, t, l, uv, k))
        return out

    def mirrored(self, cx=8):
        return Mesh().add(self, (2 * cx, 0, 0), (-1, 1, 1))

    def clip(self, n, d):
        """n·p <= d 인 쪽만 남긴다."""
        n, out = np.asarray(n, float), Mesh()
        for p, t, l, uv, k in self.polys:
            q, w = [], []
            for i in range(len(p)):
                a, b = p[i], p[(i + 1) % len(p)]
                da, db = np.dot(n, a) - d, np.dot(n, b) - d
                if da <= 1e-7:
                    q.append(a)
                    if uv is not None: w.append(uv[i])
                if (da < -1e-7 and db > 1e-7) or (da > 1e-7 and db < -1e-7):
                    s = da / (da - db)
                    q.append(a + (b - a) * s)
                    if uv is not None: w.append(uv[i] + (uv[(i + 1) % len(p)] - uv[i]) * s)
            if len(q) >= 3:
                out.poly(q, t, l, w if uv is not None else None, k)
        return out

    def extent(self):
        if not self.polys:
            return [0, 0, 0], [16, 16, 16]
        a = np.concatenate([p[0] for p in self.polys])
        return a.min(0).tolist(), a.max(0).tolist()

    @property
    def boxes(self):       # docs.extent 와 이름을 맞춘다
        return self.polys

    # ------------------------------------------------------------ 내보내기

    def quads(self, unit=16.0):
        """[(네 점 좌표 12개, 텍스처, 빛, uv 네 쌍(0~1), 번호)] — 점이 다섯 이상이면 나눈다."""
        out = []
        for p, t, l, uv, k in self.polys:
            if isinstance(t, int):
                u = PAL.uv(t)
                uv = np.tile([(u[0] + u[2]) / 32, (u[1] + u[3]) / 32], (len(p), 1))
                t = "mat/palette"
            elif uv is None:
                uv = auto(p * (16 / unit))
            else:
                uv = uv / 16
            i = 1
            while i < len(p) - 1:
                idx = [0, i, i + 1, i + 2] if i + 2 < len(p) else [0, i, i + 1, i + 1]
                out.append((p[idx], t, l, np.clip(uv[idx], 0, 1), k))
                i += 2 if i + 2 < len(p) else 1
        return out


def auto(p):
    """가장 넓은 축으로 눌러 펴서, 16칸 텍스처 안으로 옮긴다."""
    n = np.abs(Mesh.area(p))
    ax = int(np.argmax(n + np.array([0, 1e-6, 0])))
    # 비스듬한 면은 경사를 따라 잰다
    if ax == 1 or n[1] > 0.35 * np.linalg.norm(n):
        if n[0] > n[2]: q = np.stack([p[:, 2], p[:, 0] * np.linalg.norm(n) / max(n[1], 1e-6)], 1) if n[1] > 1e-6 else np.stack([p[:, 2], -p[:, 1]], 1)
        else: q = np.stack([p[:, 0], p[:, 2] * np.linalg.norm(n) / max(n[1], 1e-6)], 1) if n[1] > 1e-6 else np.stack([p[:, 0], -p[:, 1]], 1)
    elif ax == 2:
        q = np.stack([p[:, 0], 16 - p[:, 1]], 1)
    else:
        q = np.stack([p[:, 2], 16 - p[:, 1]], 1)
    lo, hi = q.min(0), q.max(0)
    size = hi - lo
    q = np.where(size > 16, (q - lo) * 16 / np.maximum(size, 1e-9), q - np.floor(lo / 16 + 1e-9) * 16)
    over = np.maximum(q.max(0) - 16, 0)
    return (q - over) / 16


def merge(*ms):
    m = Mesh()
    for x in ms:
        m.polys += x.polys
    return m
