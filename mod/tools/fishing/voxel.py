"""복셀 물고기를 빚는 도구. 좌표: x = 주둥이(0)에서 꼬리로, y = 아래(0)에서 위로, z = 가운데 0 에서 옆으로 ±.

몸통은 옆모습 윤곽(x 마다 등·배 높이와 반폭)을 타원 단면으로 부풀려 만들고, 색은 (u, v, s) 함수로 칠한다:
u 0(주둥이) ~ 1(몸통 끝), v -1(배) ~ 1(등), s 0(가운데) ~ 1(옆 끝). 지느러미는 가운데 면(z=0) 또는 옆으로 벌어진 얇은 판이다.
"""
import base64
import json
import math
import numpy as np

GLOW = 1000   # 색 튜플 네 번째 값이 이보다 크면 스스로 빛나는 색


def mix(a, b, t):
    t = max(0.0, min(1.0, t))
    return tuple(int(round(a[i] + (b[i] - a[i]) * t)) for i in range(3))


def ramp(stops, t):
    """[(0, 색), (0.5, 색), (1, 색)] 에서 t 의 색."""
    if t <= stops[0][0]:
        return stops[0][1]
    for (t0, c0), (t1, c1) in zip(stops, stops[1:]):
        if t <= t1:
            return mix(c0, c1, (t - t0) / (t1 - t0))
    return stops[-1][1]


def hsv(h, s, v):
    i = int(h * 6) % 6
    f = h * 6 - int(h * 6)
    p, q, t = v * (1 - s), v * (1 - f * s), v * (1 - (1 - f) * s)
    r, g, b = [(v, t, p), (q, v, p), (p, v, t), (p, q, v), (t, p, v), (v, p, q)][i]
    return int(r * 255), int(g * 255), int(b * 255)


def glow(c):
    return (c[0], c[1], c[2], GLOW)


def shade(c, k):
    return tuple(max(0, min(255, int(v * k))) for v in c[:3])


def smooth(points, x):
    """조절점 (x, a, b, ...) 사이를 매끄럽게(에르미트) 잇는다."""
    if x <= points[0][0]:
        return points[0][1:]
    for i in range(len(points) - 1):
        p0, p1 = points[i], points[i + 1]
        if x <= p1[0]:
            h = p1[0] - p0[0]
            t = (x - p0[0]) / h
            pm = points[i - 1] if i > 0 else p0
            pn = points[i + 2] if i + 2 < len(points) else p1
            out = []
            for k in range(1, len(p0)):
                m0 = (p1[k] - pm[k]) / max(1e-6, p1[0] - pm[0])
                m1 = (pn[k] - p0[k]) / max(1e-6, pn[0] - p0[0])
                if i == 0:
                    m0 = 2 * (p1[k] - p0[k]) / h if k else 0
                t2, t3 = t * t, t * t * t
                out.append((2 * t3 - 3 * t2 + 1) * p0[k] + (t3 - 2 * t2 + t) * h * m0 + (-2 * t3 + 3 * t2) * p1[k] + (t3 - t2) * h * m1)
            return tuple(out)
    return points[-1][1:]


class Model:
    def __init__(self, pad=6):
        self.vox = {}          # (x, y, z) -> 색
        self.pad = pad

    def set(self, x, y, z, c, over=True):
        k = (int(x), int(y), int(z))
        if over or k not in self.vox:
            self.vox[k] = c

    def pair(self, x, y, z, c, over=True):
        self.set(x, y, z, c, over)
        self.set(x, y, -z, c, over)

    def clear(self, x, y, z):
        self.vox.pop((int(x), int(y), int(z)), None)

    def body(self, points, paint, power=2.0):
        """points: (x, 배 y, 등 y, 반폭). 단면은 |y|^power + |z|^power <= 1."""
        x0, x1 = points[0][0], points[-1][0]
        self.x0, self.x1, self.points = x0, x1, points
        for x in range(int(x0), int(x1) + 1):
            lo, hi, w = smooth(points, x)
            mid, hh = (lo + hi) / 2, max(0.5, (hi - lo) / 2)
            w = max(0.45, w)
            for y in range(int(math.floor(lo)) - 1, int(math.ceil(hi)) + 2):
                v = (y - mid) / hh
                if abs(v) > 1.0001:
                    continue
                zz = w * max(0.0, 1 - abs(v) ** power) ** (1 / power)
                n = int(round(zz - 0.02))
                for z in range(0, n + 1):
                    c = paint((x - x0) / (x1 - x0), v, z / max(1.0, w), x, y, z)
                    self.pair(x, y, z, c)

    def top(self, x):
        return smooth(self.points, x)[1]

    def bottom(self, x):
        return smooth(self.points, x)[0]

    def half(self, x):
        return smooth(self.points, x)[2]

    def side(self, x, y):
        """(x, y) 에서 몸통 겉의 z. 없으면 -1."""
        n = -1
        for z in range(0, 60):
            if (x, y, z) in self.vox:
                n = z
        return n

    def eye(self, x, y, white=(245, 245, 240), pupil=(18, 18, 24), size=1, ring=True, glint=True):
        """옆에 붙는 눈. size 2 면 2×2 눈동자와 흰자 테."""
        z = max(self.side(x, y), self.side(x + size - 1, y))
        if z < 0:
            return
        if size == 1:
            if ring:
                for dx, dy in ((-1, 0), (1, 0), (0, 1), (0, -1)):
                    zz = self.side(x + dx, y + dy)
                    if zz >= 0:
                        self.pair(x + dx, y + dy, zz, white)
            self.pair(x, y, z, pupil)
        else:
            if ring:
                for dx in range(-1, size + 1):
                    for dy in range(-1, size + 1):
                        if (dx in (-1, size)) and (dy in (-1, size)):
                            continue
                        zz = self.side(x + dx, y + dy)
                        if zz >= 0:
                            self.pair(x + dx, y + dy, max(zz, z), white)
            for dx in range(size):
                for dy in range(size):
                    self.pair(x + dx, y + dy, z, pupil)
                    for q in range(0, z):
                        self.pair(x + dx, y + dy, q, pupil, over=False)
            if glint:
                self.pair(x, y + size - 1, z, (255, 255, 255))

    def fin(self, poly, paint, z=0, tilt=0.0, thick=0, over=False):
        """가운데 면의 지느러미: poly = [(x, y)...]. paint(a, x, y) 의 a 는 0(뿌리 y 최소) ~ 1."""
        xs, ys = [p[0] for p in poly], [p[1] for p in poly]
        y0, y1 = min(ys), max(ys)
        for x in range(int(math.floor(min(xs))), int(math.ceil(max(xs))) + 1):
            for y in range(int(math.floor(y0)), int(math.ceil(y1)) + 1):
                if inside(poly, x, y):
                    a = (y - y0) / max(1e-6, y1 - y0)
                    c = paint(a, x, y)
                    if c is None:
                        continue
                    for t in range(-thick, thick + 1):
                        self.set(x, y, z + t, c, over)

    def side_fin(self, poly, paint, y, slope=0.6, drop=0.0, over=False):
        """옆으로 뻗는 가슴지느러미: poly = [(x, d)...], d 는 몸 겉에서 바깥으로. slope 만큼 아래로 처진다."""
        ds = [p[1] for p in poly]
        d1 = max(ds)
        for x in range(int(min(p[0] for p in poly)), int(max(p[0] for p in poly)) + 1):
            for d in range(0, int(math.ceil(d1)) + 1):
                if inside(poly, x, d):
                    yy = int(round(y - slope * d))
                    z = max(0, self.side(x, yy)) + 1 if d == 0 else None
                    base = max(0, self.side(int(poly[0][0]), int(y)))
                    c = paint(d / max(1.0, d1), x, d)
                    if c is not None:
                        self.pair(x, yy, base + d if z is None else base, c, over)

    def ball(self, cx, cy, cz, r, paint, squash=1.0, over=True, mirror=False):
        R = int(math.ceil(r)) + 1
        for x in range(int(cx) - R, int(cx) + R + 1):
            for y in range(int(cy) - R, int(cy) + R + 1):
                for z in range(int(cz) - R, int(cz) + R + 1):
                    d = math.sqrt((x - cx) ** 2 + ((y - cy) / squash) ** 2 + (z - cz) ** 2)
                    if d <= r:
                        c = paint(x, y, z, d / r)
                        if c is not None:
                            self.set(x, y, z, c, over)
                            if mirror:
                                self.set(x, y, -z, c, over)

    def line(self, a, b, c, over=True, mirror=False):
        n = int(max(abs(b[i] - a[i]) for i in range(3))) + 1
        for i in range(n * 2 + 1):
            t = i / (n * 2)
            p = [int(round(a[k] + (b[k] - a[k]) * t)) for k in range(3)]
            col = c(t) if callable(c) else c
            self.set(*p, col, over)
            if mirror:
                self.set(p[0], p[1], -p[2], col, over)

    def box(self, x0, y0, z0, x1, y1, z1, c, over=True):
        for x in range(x0, x1 + 1):
            for y in range(y0, y1 + 1):
                for z in range(z0, z1 + 1):
                    col = c(x, y, z) if callable(c) else c
                    if col is not None:
                        self.set(x, y, z, col, over)

    # ------------------------------------------------------------ 내보내기

    def grid(self):
        """(sx, sy, sz) 배열과 색 목록. 0 은 빈칸."""
        ks = np.array(list(self.vox.keys()))
        lo, hi = ks.min(0), ks.max(0)
        m = max(abs(lo[2]), abs(hi[2]))
        lo[2], hi[2] = -m, m
        size = hi - lo + 1
        pal, index = [None], {}
        g = np.zeros(size, np.uint8)
        # 색이 255 개를 넘으면 조금씩 뭉친다
        step = 1
        while True:
            q = {}
            for c in self.vox.values():
                q[quant(c, step)] = 1
            if len(q) <= 250:
                break
            step += 1
        for k, c in self.vox.items():
            qc = quant(c, step)
            if qc not in index:
                index[qc] = len(pal)
                pal.append(qc)
            g[k[0] - lo[0], k[1] - lo[1], k[2] - lo[2]] = index[qc]
        return g, pal, lo

    def write(self, path):
        g, pal, lo = self.grid()
        # 속이 꽉 찬 칸은 보이지 않으므로 그대로 두어도 된다 (읽는 쪽에서 겉면만 만든다)
        data = {
            "size": [int(v) for v in g.shape],
            "palette": ["%02X%02X%02X" % c[:3] for c in pal[1:]],
            "glow": [i for i, c in enumerate(pal) if c is not None and len(c) > 3],
            "voxels": base64.b64encode(g.transpose(0, 1, 2).tobytes()).decode(),
        }
        with open(path, "w", encoding="utf-8", newline="\n") as f:
            json.dump(data, f, separators=(",", ":"))
            f.write("\n")


def quant(c, step):
    if step == 1:
        return tuple(c)
    r = tuple(min(255, int(round(v / step)) * step) for v in c[:3])
    return r + tuple(c[3:])


def inside(poly, x, y):
    """점이 다각형 안(가장자리 포함)인지."""
    n = len(poly)
    hit = False
    for i in range(n):
        x0, y0 = poly[i]
        x1, y1 = poly[(i + 1) % n]
        # 변 위
        dx, dy = x1 - x0, y1 - y0
        L = math.hypot(dx, dy)
        if L > 0:
            t = max(0, min(1, ((x - x0) * dx + (y - y0) * dy) / (L * L)))
            if math.hypot(x - x0 - t * dx, y - y0 - t * dy) < 0.36:
                return True
        if (y0 > y) != (y1 > y) and x < (x1 - x0) * (y - y0) / (y1 - y0) + x0:
            hit = not hit
    return hit


# ---------------------------------------------------------------- 미리보기

FACES = [((1, 0, 0), 0.80), ((-1, 0, 0), 0.80), ((0, 1, 0), 1.0), ((0, -1, 0), 0.55), ((0, 0, 1), 0.92), ((0, 0, -1), 0.7)]


def render(model, w, h, yaw=30, pitch=18, bg=(46, 58, 74)):
    """아주 단순한 직교 투영 화가 알고리즘 (미리보기용)."""
    from PIL import Image, ImageDraw
    g, pal, lo = model.grid()
    sx, sy, sz = g.shape
    ss = 2
    img = Image.new("RGB", (w * ss, h * ss), bg)
    dr = ImageDraw.Draw(img)
    cy, syw = math.cos(math.radians(yaw)), math.sin(math.radians(yaw))
    cp, sp = math.cos(math.radians(pitch)), math.sin(math.radians(pitch))

    def proj(p):
        x, y, z = p[0] - sx / 2, p[1] - sy / 2, p[2] - sz / 2
        X = x * cy + z * syw
        Z = -x * syw + z * cy
        Y = y * cp - Z * sp
        D = y * sp + Z * cp
        return X, Y, D

    corners = [proj((a, b, c)) for a in (0, sx) for b in (0, sy) for c in (0, sz)]
    rx = max(abs(c[0]) for c in corners)
    ry = max(abs(c[1]) for c in corners)
    k = min(w * ss * 0.47 / rx, h * ss * 0.47 / ry)
    quads = []
    for x, y, z in np.argwhere(g > 0):
        c = pal[g[x, y, z]]
        for (nx, ny, nz), s in FACES:
            a, b, d = x + nx, y + ny, z + nz
            if 0 <= a < sx and 0 <= b < sy and 0 <= d < sz and g[a, b, d]:
                continue
            if proj((nx + sx / 2, ny + sy / 2, nz + sz / 2))[2] <= 0:
                continue
            o = [x + (nx > 0), y + (ny > 0), z + (nz > 0)]
            if nx:
                cs = [(o[0], y, z), (o[0], y + 1, z), (o[0], y + 1, z + 1), (o[0], y, z + 1)]
            elif ny:
                cs = [(x, o[1], z), (x + 1, o[1], z), (x + 1, o[1], z + 1), (x, o[1], z + 1)]
            else:
                cs = [(x, y, o[2]), (x + 1, y, o[2]), (x + 1, y + 1, o[2]), (x, y + 1, o[2])]
            ps = [proj(q) for q in cs]
            depth = sum(p[2] for p in ps) / 4
            col = tuple(c[:3]) if len(c) > 3 else tuple(int(v * s) for v in c[:3])
            quads.append((depth, [(w * ss / 2 + p[0] * k, h * ss / 2 - p[1] * k) for p in ps], col))
    quads.sort(key=lambda q: q[0])
    for _, ps, col in quads:
        dr.polygon(ps, fill=col, outline=col)
    return img.resize((w, h), Image.LANCZOS)
