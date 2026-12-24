# -*- coding: utf-8 -*-
"""시가 소품 3D 모델 생성기 (Blender 5.3 헤드리스).

  blender --background --factory-startup --python props.py -- build  <id>
  blender --background --factory-startup --python props.py -- preview <id> [view]   (바이너리에서 렌더)
  blender --background --factory-startup --python props.py -- icon <id>
  python props.py verify                                                             (독립 검사기)

좌표: +Y 위, +X 오른쪽, +Z 앞, 단위 mm. 처음부터 파일 좌표계로 모델링한다.
"""
import sys, os, math, struct, random

HERE = os.path.dirname(os.path.abspath(__file__))
ASSETS = os.path.normpath(os.path.join(HERE, '../../src/main/resources/assets/newyearcountdown'))
MESH_DIR = os.path.join(ASSETS, 'cigar')
ICON_DIR = os.path.join(ASSETS, 'textures/item/cigar')
PREVIEW_DIR = os.environ.get('CIGAR_PREVIEW', r'C:\Users\User\.claude\jobs\146b6160\tmp\cigar\props')

import numpy as np

STEEL, CHROME, BRASS, LEATHER, WOOD, CRYSTAL, CERAMIC, RUBBER, BLADE, VELVET, PRINT, WICK, CEDAR, GLASS, RED, THREAD = range(16)
OBJECTS = {}
PI = math.pi


def prop(fn):
    OBJECTS[fn.__name__] = fn
    return fn


# ─────────────────────────── 2D 윤곽 ───────────────────────────
def A(*a):
    return np.array(a, dtype=float)


def circle(r, n=32, cx=0, cy=0, ry=None, a0=0.0):
    t = a0 + np.arange(n) * 2 * PI / n
    return np.stack([cx + r * np.cos(t), cy + (ry or r) * np.sin(t)], 1)


def rrect(x0, x1, y0, y1, r, n=6):
    """둥근 사각형 (반시계). r = 하나 또는 [왼아래, 오른아래, 오른위, 왼위]."""
    if not hasattr(r, '__len__'):
        r = [r] * 4
    r = [max(v, 0.02) for v in r]
    out = []
    for (cx, cy, a), rr in zip(((x0, y0, PI), (x1, y0, 1.5 * PI), (x1, y1, 0), (x0, y1, .5 * PI)), r):
        px = cx + (rr if cx == x0 else -rr)
        py = cy + (rr if cy == y0 else -rr)
        t = a + np.linspace(0, PI / 2, n + 1)
        out.append(np.stack([px + rr * np.cos(t), py + rr * np.sin(t)], 1))
    return np.concatenate(out)


def fillet(poly, r, n=4, closed=False):
    """꺾은선의 모서리를 호로 둥글린다. 점마다 (x, y[, r]) 가능."""
    P = [np.array(p[:2], float) for p in poly]
    R = [p[2] if len(p) > 2 else r for p in poly]
    m = len(P)
    out = []
    for i in range(m):
        if not closed and (i == 0 or i == m - 1):
            out.append(P[i]); continue
        a, b, c = P[i - 1], P[i], P[(i + 1) % m]
        u, v = a - b, c - b
        lu, lv = np.linalg.norm(u), np.linalg.norm(v)
        if R[i] <= 0 or lu < 1e-9 or lv < 1e-9:
            out.append(b); continue
        u, v = u / lu, v / lv
        ang = math.acos(max(-1, min(1, float(u @ v))))
        if ang > PI - 0.02:
            out.append(b); continue
        d = min(R[i] / math.tan(ang / 2), lu * .495, lv * .495)
        rr = d * math.tan(ang / 2)
        w = (u + v) / np.linalg.norm(u + v)
        cen = b + w * (rr / math.sin(ang / 2))
        s, e = b + u * d - cen, b + v * d - cen
        a0 = math.atan2(s[1], s[0]); da = math.atan2(e[1], e[0]) - a0
        da = (da + PI) % (2 * PI) - PI
        k = max(1, n)
        for j in range(k + 1):
            t = a0 + da * j / k
            out.append(cen + rr * A(math.cos(t), math.sin(t)))
    return np.array(out)


def resample(loop, n=None, step=None, closed=True):
    L = np.asarray(loop, float)
    Q = np.vstack([L, L[:1]]) if closed else L
    s = np.concatenate([[0], np.cumsum(np.linalg.norm(np.diff(Q, axis=0), axis=1))])
    if n is None:
        n = max(3, int(round(s[-1] / step))) + (0 if closed else 1)
    t = np.linspace(0, s[-1], n, endpoint=not closed)
    return np.stack([np.interp(t, s, Q[:, k]) for k in range(Q.shape[1])], 1)


def ccw(L):
    x, y = L[:, 0], L[:, 1]
    return L if np.sum(x * np.roll(y, -1) - np.roll(x, -1) * y) > 0 else L[::-1]


def dedupe(L, d=.04):
    """너무 붙은 점을 뺀다."""
    out = [L[0]]
    for p in L[1:]:
        if np.linalg.norm(p - out[-1]) > d:
            out.append(p)
    if np.linalg.norm(out[-1] - out[0]) <= d:
        out.pop()
    return np.array(out)


def split(L, step):
    """열린 꺾은선의 긴 변만 나눈다."""
    out = [L[0]]
    for a, b in zip(L[:-1], L[1:]):
        m = max(1, int(math.ceil(np.linalg.norm(b - a) / step))); out += [a + (b - a) * k / m for k in range(1, m + 1)]
    return np.array(out)


def loop_normals(L):
    """2D 반시계 윤곽의 바깥 법선."""
    d = np.roll(L, -1, 0) - np.roll(L, 1, 0)
    n = np.stack([d[:, 1], -d[:, 0]], 1)
    return n / np.maximum(np.linalg.norm(n, axis=1, keepdims=True), 1e-9)


def inset(L, d):
    """윤곽을 안쪽으로 d 만큼 (마이터). d 는 점별 배열도 됨."""
    a = L - np.roll(L, 1, 0); b = np.roll(L, -1, 0) - L
    a /= np.maximum(np.linalg.norm(a, axis=1, keepdims=True), 1e-9)
    b /= np.maximum(np.linalg.norm(b, axis=1, keepdims=True), 1e-9)
    na = np.stack([a[:, 1], -a[:, 0]], 1); nb = np.stack([b[:, 1], -b[:, 0]], 1)
    m = na + nb
    m /= np.maximum(np.sum(m * na, axis=1, keepdims=True), .35)
    d = np.asarray(d, float)
    return L - m * (d[:, None] if d.ndim else d)


def up(L, y):
    """2D(x, z') → 3D 수평 윤곽. z = -y 로 두어 위에서 봐도 반시계."""
    y = np.broadcast_to(y, (len(L),))
    return np.stack([L[:, 0], y, -L[:, 1]], 1)


def front(L, z):
    """2D(x, y) → 3D 정면 윤곽."""
    z = np.broadcast_to(z, (len(L),))
    return np.stack([L[:, 0], L[:, 1], z], 1)


# ─────────────────────────── 메시 조각 ───────────────────────────
class G:
    def __init__(s, V, F, mat=0, UV=None, FM=None):
        s.V = np.asarray(V, float).reshape(-1, 3); s.F = [tuple(f) for f in F]
        s.UV = UV                       # 면별 모서리 uv(cm) 목록 또는 None
        s.FM = list(FM) if FM is not None else [mat] * len(s.F)

    def m(s, mat):
        s.FM = [mat] * len(s.F); return s

    def copy(s):
        return G(s.V.copy(), list(s.F), 0, None if s.UV is None else list(s.UV), list(s.FM))

    def map(s, fn):
        s.V = np.asarray(fn(s.V), float); return s

    def move(s, x=0, y=0, z=0):
        s.V = s.V + A(x, y, z); return s

    def scale(s, x, y=None, z=None):
        y = x if y is None else y; z = x if z is None else z
        s.V = s.V * A(x, y, z)
        if x * y * z < 0:
            s.flip()
        return s

    def flip(s):
        s.F = [f[::-1] for f in s.F]
        if s.UV is not None:
            s.UV = [u[::-1] for u in s.UV]
        return s

    def rot(s, axis, deg, about=(0, 0, 0)):
        s.V = (s.V - A(*about)) @ rotm(axis, deg).T + A(*about); return s

    def basis(s, o, x, y, z):
        """지역 (x, y, z) 를 월드 기저로 옮긴다."""
        M = np.stack([A(*x), A(*y), A(*z)], 1)
        s.V = s.V @ M.T + A(*o)
        if np.linalg.det(M) < 0:
            s.flip()
        return s


def rotm(axis, deg):
    ax = {'x': (1, 0, 0), 'y': (0, 1, 0), 'z': (0, 0, 1)}.get(axis, axis) if isinstance(axis, str) else axis
    x, y, z = np.array(ax, float) / np.linalg.norm(ax)
    a = math.radians(deg); c, s_, t = math.cos(a), math.sin(a), 1 - math.cos(a)
    return np.array([[t*x*x+c, t*x*y-s_*z, t*x*z+s_*y], [t*x*y+s_*z, t*y*y+c, t*y*z-s_*x], [t*x*z-s_*y, t*y*z+s_*x, t*z*z+c]])


def join(*gs):
    gs = [g for g in gs if g is not None]
    V, F, UV, FM, o = [], [], [], [], 0
    keep = all(g.UV is not None for g in gs)
    for g in gs:
        V.append(g.V); F += [tuple(i + o for i in f) for f in g.F]; FM += g.FM; o += len(g.V)
        if keep:
            UV += g.UV
    return G(np.concatenate(V), F, 0, UV if keep else None, FM)


def loft(loops, cap0=True, cap1=True, closed=True, skip=None, grid=None):
    """같은 점 수의 고리들을 잇는다. 뚜껑은 CDT 로 채운다. uv: u=둘레, v=진행(cm)."""
    L = np.asarray(loops, float); m, n = L.shape[:2]
    V = L.reshape(-1, 3); F, UV = [], []
    mid = L[m // 2]
    seg = np.linalg.norm(np.roll(mid, -1, 0) - mid, axis=1); u = np.concatenate([[0], np.cumsum(seg)]) / 10
    v = np.concatenate([[0], np.cumsum(np.linalg.norm(np.diff(L, axis=0), axis=2).mean(1))]) / 10
    for i in range(m - 1):
        for j in range(n if closed else n - 1):
            if skip and skip(i, j):
                continue
            k = (j + 1) % n
            F.append((i*n+j, i*n+k, (i+1)*n+k, (i+1)*n+j))
            UV.append([(u[j], v[i]), (u[j+1], v[i]), (u[j+1], v[i+1]), (u[j], v[i+1])])
    g = G(V, F, 0, UV)
    parts = [g]
    if cap0 and closed:
        parts.append(cap(L[0][::-1], grid))
    if cap1 and closed:
        parts.append(cap(L[-1], grid))
    return join(*parts) if len(parts) > 1 else g


def cap(loop3, grid=None):
    """평면 고리를 안쪽 격자와 함께 삼각형으로 채운다 (고리 방향 = 바깥)."""
    P = np.asarray(loop3, float)
    c = P.mean(0)
    nn = np.zeros(3)
    for a, b in zip(P, np.roll(P, -1, 0)):
        nn += np.cross(a - c, b - c)
    nn /= max(np.linalg.norm(nn), 1e-12)
    x = np.cross(nn, A(0, 0, 1) if abs(nn[2]) < .9 else A(1, 0, 0)); x /= np.linalg.norm(x)
    y = np.cross(nn, x)
    Q = np.stack([(P - c) @ x, (P - c) @ y], 1)
    p2, tri = fill2d([Q], grid)
    # 살짝 굽은 고리(돔)도 되도록 높이를 역거리로 보간
    h = (P - c) @ nn
    if np.ptp(h) > 1e-6:
        d = np.linalg.norm(p2[:, None] - Q[None], axis=2); w = 1 / np.maximum(d, 1e-6) ** 3
        hh = (w @ h) / w.sum(1)
    else:
        hh = np.full(len(p2), h.mean())
    V = c + p2[:, :1] * x + p2[:, 1:] * y + hh[:, None] * nn
    return G(V, tri, 0, [[tuple(p2[i] / 10) for i in t] for t in tri])


def inside(p, loops):
    """짝홀 규칙 (여러 고리)."""
    c = np.zeros(len(p), int)
    for L in loops:
        a, b = L, np.roll(L, -1, 0)
        for (x0, y0), (x1, y1) in zip(a, b):
            if y0 == y1:
                continue
            hit = ((p[:, 1] > y0) != (p[:, 1] > y1)) & (p[:, 0] < (x1 - x0) * (p[:, 1] - y0) / (y1 - y0) + x0)
            c += hit
    return c % 2 == 1


def fill2d(loops, grid=None, extra=None):
    """구멍 있는 영역을 제약 들로네로 채운다."""
    from mathutils.geometry import delaunay_2d_cdt
    pts, edges, o = [], [], 0
    for L in loops:
        L = np.asarray(L, float)
        keep = np.linalg.norm(L - np.roll(L, 1, 0), axis=1) > 1e-5
        L = L[keep]
        pts.append(L); k = len(L)
        edges += [(o + i, o + (i + 1) % k) for i in range(k)]; o += k
    B = np.concatenate(pts)
    if grid:
        lo, hi = B.min(0), B.max(0)
        nx = max(1, int(round((hi[0] - lo[0]) / grid))); ny = max(1, int(round((hi[1] - lo[1]) / grid)))
        gx, gy = np.meshgrid(lo[0] + (np.arange(nx) + .5) * (hi[0]-lo[0]) / nx, lo[1] + (np.arange(ny) + .5) * (hi[1]-lo[1]) / ny)
        gx = gx + (np.arange(ny) % 2)[:, None] * 0.25 * (hi[0]-lo[0]) / nx
        g = np.stack([gx.ravel(), gy.ravel()], 1)
        extra = g if extra is None else np.concatenate([g, extra])
    if extra is not None and len(extra):
        e = extra[inside(extra, [q for q in pts])]
        if len(e):
            lim = (grid or 1.0) * .3
            a = np.concatenate([q for q in pts]); b = np.concatenate([np.roll(q, -1, 0) for q in pts])
            ok = np.ones(len(e), bool)
            for i in range(0, len(e), 512):
                p = e[i:i+512, None]; ab = (b - a)[None]
                t = np.clip(np.sum((p - a[None]) * ab, 2) / np.maximum(np.sum(ab * ab, 2), 1e-12), 0, 1)
                ok[i:i+512] = np.linalg.norm(a[None] + ab * t[..., None] - p, axis=2).min(1) > lim
            pts = pts + [e[ok]]
    allp = np.concatenate(pts)
    from mathutils import Vector
    r = delaunay_2d_cdt([Vector(p) for p in allp], edges, [], 0, 1e-6)
    p2 = np.array([tuple(v) for v in r[0]]); tri = []
    T = np.array([t for t in r[2] if len(t) == 3], int)
    cen = p2[T].mean(1)
    T = T[inside(cen, [np.asarray(L, float) for L in loops])]
    a, b, c = p2[T[:, 0]], p2[T[:, 1]], p2[T[:, 2]]
    ar = (b-a)[:, 0]*(c-a)[:, 1] - (b-a)[:, 1]*(c-a)[:, 0]
    T[ar < 0] = T[ar < 0][:, ::-1]
    T = T[np.abs(ar) > 1e-9]
    return p2, [tuple(t) for t in T]


def lathe(profile, seg=64, a0=0.0, sweep=2 * PI):
    """(r, y) 윤곽을 Y 축으로 돌린다."""
    P = np.asarray(profile, float)
    full = abs(sweep - 2 * PI) < 1e-6
    t = a0 + np.arange(seg + (0 if full else 1)) * sweep / seg
    L = np.stack([np.stack([r * np.cos(t), np.full(len(t), y), -r * np.sin(t)], 1) for r, y in P])
    return loft(L, False, False, closed=full)


def tube(path, r, seg=8, closed=False, ends=True, up0=None, rz=None):
    """경로를 따라가는 관. r 은 점별 배열 가능, rz = 납작한 단면의 두 번째 반지름."""
    P = np.asarray(path, float); n = len(P)
    r = np.broadcast_to(np.asarray(r, float), (n,))
    T = (np.roll(P, -1, 0) - np.roll(P, 1, 0)) if closed else np.gradient(P, axis=0)
    T /= np.maximum(np.linalg.norm(T, axis=1, keepdims=True), 1e-12)
    N = np.array(up0, float) if up0 is not None else (A(0, 1, 0) if abs(T[0][1]) < .9 else A(1, 0, 0))
    a = np.arange(seg) * 2 * PI / seg
    loops = []
    for i in range(n):
        N = N - T[i] * (N @ T[i]); N /= np.linalg.norm(N)
        B = np.cross(T[i], N)
        loops.append(P[i] + r[i] * np.cos(a)[:, None] * N + (r[i] if rz is None else rz * r[i] / r.max()) * np.sin(a)[:, None] * B)
    if closed:
        loops.append(loops[0])
    g = loft(loops, ends and not closed, ends and not closed)
    if g.UV is not None:                  # 결은 길이 방향(+U)
        g.UV = [[(b, a_) for a_, b in q] for q in g.UV]
    return g


def capsule(a, b, r, seg=8, rings=3):
    """양끝이 반구인 짧은 막대."""
    a, b = A(*a), A(*b); d = b - a; L = np.linalg.norm(d); d /= L
    t = np.linspace(0, PI / 2, rings + 1)
    s = np.concatenate([-r * np.cos(t), L + r * np.sin(t)]); q = np.concatenate([r * np.sin(t), r * np.cos(t)])
    return tube(a + s[:, None] * d, np.maximum(q, r * .02), seg)


def box(x0, x1, y0, y1, z0, z1, b=.4, seg=2, grid=None, r=None):
    """모든 모서리가 둥근 상자. r = 수직(Y) 모서리의 큰 반지름."""
    R = max(r or b, b)
    t = np.linspace(0, PI / 2, seg + 1)
    ins = np.concatenate([b * (1 - np.sin(t)), b * (1 - np.sin(t))[::-1]])
    ys = np.concatenate([y0 + b * (1 - np.cos(t)), y1 - b * (1 - np.cos(t))[::-1]])
    L = [up(rrect(x0 + i, x1 - i, -z1 + i, -z0 - i, max(R - i, .02 * b), max(seg, 2) if R <= b else max(seg, 5)), y) for i, y in zip(ins, ys)]
    return loft(L, grid=grid)


def rounded_stack(t0, t1, b, seg=3, b1=None):
    """(안쪽 이동량, 높이) 목록: 아래위가 둥근 판의 옆면."""
    b1 = b if b1 is None else b1
    a = np.linspace(0, PI / 2, seg + 1)
    return [(b*(1-math.sin(x)), t0 + b*(1-math.cos(x))) for x in a] + [(b1*(1-math.sin(x)), t1 - b1*(1-math.cos(x))) for x in a[::-1]]


def plate(outer, t0, t1, b=.3, holes=(), pockets=(), pockets0=(), seg=3, grid=None, hb=None, lift=None, extra=None):
    """구멍·음각이 있는 판 (XY 평면, z=t0..t1). 모든 모서리가 둥글다. pockets = 윗면 음각."""
    hb = b if hb is None else hb
    o = ccw(np.asarray(outer, float)); gs = []
    st = rounded_stack(t0, t1, b, seg)
    gs.append(loft([front(inset(o, i), z) for i, z in st], False, False))
    hs = rounded_stack(t0, t1, hb, seg)
    hl0, hl1 = [], []
    for h in holes:
        h = ccw(np.asarray(h, float))
        gs.append(loft([front(inset(h, -i), z) for i, z in hs], False, False).flip())
        hl0.append(inset(h, -hb)); hl1.append(inset(h, -hb))
    for side, zz, pk, hl in ((1, t1, pockets, hl1), (0, t0, pockets0, hl0)):
        loops = [inset(o, b)] + hl
        for p in pk:
            loops.append(p['loops'][0][:, :2])
            if p.get('island'):
                loops.append(p['loops'][-1][:, :2])
        p2, tri = fill2d(loops, grid, extra)
        f = G(front(p2, zz), tri, 0, [[tuple(p2[i] / 10) for i in t] for t in tri])
        if not side:
            f.flip()
        gs.append(f)
        for p in pk:
            q = pocket_geo(p, zz, 1 if side else -1)
            gs.append(q)
    g = join(*gs)
    return g


def pocket_geo(p, z, sgn):
    L = np.array([np.column_stack([q[:, :2], z + sgn * q[:, 2]]) for q in p['loops']])
    g = loft(L, False, (not p.get('island')) and p.get('cap', True))
    # 고리는 반시계, 아래로 내려가므로 면이 안쪽(위)을 본다
    if p.get('mat') is not None:
        g.m(p['mat'])
    if sgn < 0:
        g.flip()
    return g


def pk(loops, cap=True, island=False, mat=None):
    return dict(loops=[np.asarray(l, float) for l in loops], cap=cap, island=island, mat=mat)


def lift(L, z):
    return np.column_stack([L, np.broadcast_to(z, (len(L),))])


def dish(loop, d, r=.15, mat=None, wall=.15, floor_r=None):
    """평평한 바닥의 음각: 가장자리와 바닥 모서리가 둥글다."""
    f = floor_r or min(r * 1.5, d * .5)
    k = np.linspace(0, PI / 2, 4)
    prof = [(r * math.sin(a), -r + r * math.cos(a)) for a in k]
    prof += [(r + wall + f - f * math.cos(a), -(d - f) - f * math.sin(a)) for a in k]
    return pk([lift(inset(loop, i), z) for i, z in prof], mat=mat)


def groove(o, i, d, mat=None, n=6):
    """두 고리 사이의 둥근 홈."""
    ts = np.linspace(0, 1, n + 1)
    return pk([lift(o * (1 - t) + i * t, -d * math.sin(PI * t) ** .8) for t in ts], cap=False, island=True, mat=mat)


def crest(cx, cy, R, d, rays=12, w=None, mat=None, dots=True, n=7):      # d < 0 이면 도드라진 문장
    """불꽃 문장: 방추형 빛줄기 + 끝점 + 가운데 고리."""
    out = []; w = w or R * .055
    for k in range(rays):
        a = PI / 2 + 2 * PI * k / rays; long = k % 2 == 0
        r0, r1 = R * .24, R * (.80 if long else .58)
        s = np.linspace(0, 1, n)[1:-1]
        hw = w * (.35 + .95 * s) * np.sqrt(np.sin(PI * np.clip(s, 0, 1) ** 1.25))
        x = r0 + (r1 - r0) * s
        L = np.concatenate([[[r0, 0]], np.stack([x, -hw], 1), [[r1, 0]], np.stack([x, hw], 1)[::-1]])
        spine = L * A(1, 0); lo = []
        for t, z in ((0, 0), (.18, -.10), (.5, -.55), (.85, -.95), (1, -1)):
            q = L * (1 - t) + spine * t
            q[:, 0] = q[:, 0] + (np.clip(q[:, 0], r0 + w * t, r1 - w * t) - q[:, 0])
            q = q @ np.array([[math.cos(a), math.sin(a)], [-math.sin(a), math.cos(a)]]) + A(cx, cy)
            lo.append(lift(q, z * d))
        out.append(pk(lo, cap=False, mat=mat))
        if dots:
            rr = w * (1.15 if long else .85); c = (r1 + rr * 2.2)
            C = lambda q: circle(q, 10, cx + c * math.cos(a), cy + c * math.sin(a))
            out.append(pk([lift(C(rr), 0), lift(C(rr * .85), -d * .25), lift(C(rr * .5), -d * .65), lift(C(rr * .12), -d * .8)], mat=mat))
    out.append(pk([lift(circle(R * q, 16, cx, cy), z * d) for q, z in ((.15, 0), (.13, -.2), (.085, -.7), (.02, -.9))], mat=mat))
    return out


# ─────────────────────────── Blender 도우미 ───────────────────────────
def to_mesh(g, name='m'):
    import bpy
    me = bpy.data.meshes.new(name)
    me.from_pydata([tuple(v) for v in g.V], [], g.F)
    while len(bpy.data.materials) < 16:
        bpy.data.materials.new('d%d' % len(bpy.data.materials))
    for i in range(16):
        me.materials.append(bpy.data.materials[i])
    me.polygons.foreach_set('material_index', np.array(g.FM, np.int32))
    if g.UV is not None:
        uv = me.uv_layers.new(name='uv')
        uv.data.foreach_set('uv', np.concatenate([np.asarray(u, np.float32) for u in g.UV]).ravel())
    return me


def from_mesh(me):
    V = np.empty(len(me.vertices) * 3, np.float32); me.vertices.foreach_get('co', V)
    F = [tuple(p.vertices) for p in me.polygons]
    return G(V.reshape(-1, 3), F, 0, None, [p.material_index for p in me.polygons])


def clean(g, tri=False, dist=1e-3, fix=True):
    """붙이고, 퇴화면을 없애고, 닫힌 조각은 바깥을 보게 한다."""
    import bpy, bmesh
    me = to_mesh(g); bm = bmesh.new(); bm.from_mesh(me)
    bmesh.ops.remove_doubles(bm, verts=bm.verts, dist=dist)
    bmesh.ops.dissolve_degenerate(bm, edges=bm.edges, dist=dist * .5)
    lo = [f for f in bm.faces if f.calc_area() < 1e-9]
    if lo:
        bmesh.ops.delete(bm, geom=lo, context='FACES_ONLY')
    if tri:
        bmesh.ops.triangulate(bm, faces=bm.faces, quad_method='SHORT_EDGE')
    if tri and os.environ.get('CGM_DEBUG'):
        for k in (1, 3, 4):
            q = [e for e in bm.edges if (len(e.link_faces) == k if k < 4 else len(e.link_faces) > 3)]
            if q and not (k == 1 and max(v.co.z for v in bm.verts) == -1):
                print('   dbg', k, len(q), [tuple(round(c, 3) for c in e.verts[0].co) + tuple(round(c, 3) for c in e.verts[1].co) for e in q[:6]])
    if fix:
        seen = set(); bm.faces.ensure_lookup_table(); bm.faces.index_update()
        for f0 in bm.faces:
            if f0.index in seen:
                continue
            st, comp = [f0], []; seen.add(f0.index)
            while st:
                f = st.pop(); comp.append(f)
                for e in f.edges:
                    for h in e.link_faces:
                        if h.index not in seen:
                            seen.add(h.index); st.append(h)
            vol = 0.0
            for f in comp:
                v = [l.vert.co for l in f.loops]
                for i in range(1, len(v) - 1):
                    vol += v[0].dot(v[i].cross(v[i + 1]))
            if vol < 0:
                bmesh.ops.reverse_faces(bm, faces=comp)
    return me, bm


def obj_of(g):
    import bpy
    me, bm = clean(g)
    bm.to_mesh(me); bm.free()
    o = bpy.data.objects.new('t', me); bpy.context.scene.collection.objects.link(o)
    return o


def evaluated(o):
    import bpy
    dg = bpy.context.evaluated_depsgraph_get()
    g = from_mesh(o.evaluated_get(dg).to_mesh())
    return g


def boolean(a, b, op='DIFFERENCE', solver='MANIFOLD'):
    """순서대로 불리언. b 는 하나 또는 목록."""
    import bpy
    bs = b if isinstance(b, (list, tuple)) else [b]
    o = obj_of(a); cut = []
    for c in bs:
        q = obj_of(c); cut.append(q)
        md = o.modifiers.new('b', 'BOOLEAN'); md.object = q; md.operation = op; md.solver = solver
        if hasattr(md, 'material_mode'):
            try:
                md.material_mode = 'INDEX'
            except Exception:
                pass
    g = evaluated(o)
    for q in cut + [o]:
        bpy.data.objects.remove(q)
    if len(g.F) == 0:
        raise RuntimeError('boolean empty')
    return g


def bevel(g, w, seg=2, angle=30, clamp=True):
    import bpy
    o = obj_of(g)
    md = o.modifiers.new('v', 'BEVEL'); md.width = w; md.segments = seg; md.limit_method = 'ANGLE'
    md.angle_limit = math.radians(angle); md.use_clamp_overlap = clamp; md.miter_outer = 'MITER_SHARP'
    r = evaluated(o); bpy.data.objects.remove(o)
    return r


def text(s, size, depth=0, font=None, res=2):
    """글자 → 앞면만 있는 인쇄 조각 (XY, +Z 를 봄). 가운데 정렬."""
    import bpy
    c = bpy.data.curves.new('t', 'FONT'); c.body = s; c.size = size; c.align_x = 'CENTER'; c.align_y = 'CENTER'
    c.extrude = depth / 2; c.resolution_u = res; c.fill_mode = 'BOTH' if depth else 'FRONT'
    if font and os.path.exists(font):
        c.font = bpy.data.fonts.load(font, check_existing=True)
    o = bpy.data.objects.new('t', c); bpy.context.scene.collection.objects.link(o)
    r = evaluated(o); bpy.data.objects.remove(o)
    r.FM = [0] * len(r.F)
    a, b, c_ = (r.V[[f[k] for f in r.F]] for k in range(3))
    return r if np.cross(b - a, c_ - a)[:, 2].sum() > 0 else r.flip()


# ─────────────────────────── 물체 조립 · 굽기 · 저장 ───────────────────────────
class Obj:
    def __init__(s, name, budget=30000, ao_dist=60, lmin=2.0, thr=.05, seed=7, lmax=None):
        s.name = name; s.pieces = []; s.parts = []; s.pinfo = {}; s.anchors = []
        s.budget = budget; s.ao_dist = ao_dist; s.lmin = lmin; s.thr = thr; s.occ = {}; s.lmax = lmax or 1e9
        s.rng = random.Random(seed)

    def part(s, name, pivot=(0, 0, 0), axis=(0, 0, 0), occ=None):
        """occ = 이 부품을 가리는 부품들 (없으면 전부)."""
        s.parts.append(name); s.pinfo[name] = (pivot, axis)
        if occ is not None:
            s.occ[name] = set(occ) | {name}

    def add(s, part, g, mat=None, uv=('box', (1, 0, 0)), smooth=38, var=None, edge=None):
        g = g.copy()
        if mat is not None:
            g.m(mat)
        s.pieces.append(dict(part=part, g=g, uv=uv, smooth=smooth, edge=edge,
                             var=s.rng.randrange(20, 236) if var is None else var))
        return g

    def anchor(s, name, pos, dir=(0, 1, 0)):
        d = np.array(dir, float); s.anchors.append((name, tuple(pos), tuple(d / np.linalg.norm(d))))


def corner_normals(V, T, smooth):
    """평평한 큰 면이 이기는 가중 법선. 각도가 큰 모서리에서 끊는다."""
    e1 = V[T[:, 1]] - V[T[:, 0]]; e2 = V[T[:, 2]] - V[T[:, 0]]
    c = np.cross(e1, e2); ar = np.linalg.norm(c, axis=1); fn = c / np.maximum(ar, 1e-15)[:, None]
    nt = len(T); par = list(range(nt)); cp = list(range(nt * 3))

    def find(p, i):
        while p[i] != i:
            p[i] = p[p[i]]; i = p[i]
        return i
    ed = {}
    for f, t in enumerate(T.tolist()):
        for k in range(3):
            a, b = t[k], t[(k + 1) % 3]
            ed.setdefault((a, b) if a < b else (b, a), []).append((f, k))
    cs = math.cos(math.radians(smooth)); bad = 0
    for (a, b), fs in ed.items():
        if len(fs) != 2:
            bad += 1; continue
        (f, k), (h, l) = fs
        d = float(fn[f] @ fn[h])
        if d > .99998:
            i, j = find(par, f), find(par, h)
            if i != j:
                par[i] = j
        if d >= cs:
            tf, th = T[f], T[h]
            for v in (a, b):
                i = find(cp, f * 3 + int(np.where(tf == v)[0][0])); j = find(cp, h * 3 + int(np.where(th == v)[0][0]))
                if i != j:
                    cp[i] = j
    reg = np.array([find(par, i) for i in range(nt)]); rar = np.bincount(reg, ar, nt)[reg]
    P = V[T]; ang = np.zeros((nt, 3))
    for k in range(3):
        u = P[:, (k+1) % 3] - P[:, k]; w = P[:, (k+2) % 3] - P[:, k]
        ang[:, k] = np.arccos(np.clip(np.sum(u*w, 1) / np.maximum(np.linalg.norm(u, axis=1) * np.linalg.norm(w, axis=1), 1e-15), -1, 1))
    root = np.array([find(cp, i) for i in range(nt * 3)])
    acc = np.zeros((nt * 3, 3)); w = (ang * rar[:, None]).ravel()
    np.add.at(acc, root, w[:, None] * np.repeat(fn, 3, 0))
    N = acc[root]; ln = np.linalg.norm(N, axis=1, keepdims=True)
    N = np.where(ln > 1e-12, N / np.maximum(ln, 1e-12), np.repeat(fn, 3, 0))
    return N.reshape(nt, 3, 3), fn, root.reshape(nt, 3), bad


def edge_mask(V, T, N, lo=.65, hi=2.2):
    """볼록한 모서리 마모: 꼭짓점 주변 모든 면이 볼록하게 휘어 있을 때만 켠다."""
    P = V[T]; k = np.full(len(T), -1e9)
    for a in range(3):
        b = (a + 1) % 3
        d = P[:, b] - P[:, a]; q = np.sum((N[:, b] - N[:, a]) * d, 1) / np.maximum(np.sum(d*d, 1), 1e-8)
        k = np.maximum(k, q)
    m = np.full(len(V), 1e9); np.minimum.at(m, T.ravel(), np.repeat(k, 3))
    x = np.clip((m - lo) / (hi - lo), 0, 1)
    return (x * x * (3 - 2 * x))[T]


def make_uv(mode, V, T, fn, stored, off):
    P = V[T]; kind = mode[0]
    if kind == 'own' and stored is not None:
        s = mode[1] if len(mode) > 1 else 1
        return stored[..., ::-1] if s == 'swap' else stored * s
    if kind == 'fit':                                   # 0..1: 원점, u축, v축
        o, ux, vx = (A(*q) for q in mode[1:4])
        return np.stack([(P - o) @ ux / (ux @ ux), (P - o) @ vx / (vx @ vx)], -1)
    if kind == 'cyl':                                   # 원점, 축, 기준 반지름
        o, ax, R = A(*mode[1]), A(*mode[2]), mode[3]
        ax = ax / np.linalg.norm(ax); x = np.cross(ax, A(.123, .456, .789)); x /= np.linalg.norm(x); y = np.cross(ax, x)
        Q = P - o; h = Q @ ax; a = np.arctan2(Q @ y, Q @ x); r = np.hypot(Q @ y, Q @ x)
        a = a[:, :1] + (a - a[:, :1] + PI) % (2*PI) - PI
        return np.stack([a * R / 10 + off, (h + np.where(np.abs(fn @ ax)[:, None] > .7, r, 0)) / 10], -1)
    g = A(*(mode[1] if len(mode) > 1 else (1, 0, 0))); g /= np.linalg.norm(g)
    # 상자 투영: 결 방향 = +U
    a1 = np.cross(g, A(0, 1, 0) if abs(g[1]) < .9 else A(0, 0, 1)); a1 /= np.linalg.norm(a1); a2 = np.cross(g, a1)
    ax = np.stack([a1, a2, g]); d = fn @ ax.T
    k = np.argmax(np.abs(d) * A(1.02, 1.0, .85), 1)
    out = np.empty(P.shape[:2] + (2,))
    for i in range(3):
        s = k == i
        sg = np.sign(d[s, i]); sg[sg == 0] = 1
        ud = g if i < 2 else a1
        vd = np.cross(sg[:, None] * ax[i], ud)
        out[s, :, 0] = P[s] @ ud; out[s, :, 1] = np.einsum('ijk,ik->ij', P[s], vd)
    return out / 10 + off


def hammersley(n):
    i = np.arange(n); v = np.zeros(n); f = .5; j = i.copy()
    while j.any():
        v += f * (j & 1); j >>= 1; f *= .5
    u = (i + .5) / n; r = np.sqrt(v + .5 / n); a = 2 * PI * u
    return np.stack([r * np.cos(a), r * np.sin(a), np.sqrt(np.maximum(0, 1 - r * r))], 1)


HAM = hammersley(48)


def ao_at(bvh, P, N, dist):
    from mathutils import Vector
    out = np.empty(len(P)); eps = .04
    rc = bvh.ray_cast
    for i in range(len(P)):
        n = N[i]; t = np.array((0., 1., 0.) if abs(n[1]) < .8 else (1., 0., 0.))
        x = np.cross(t, n); x /= np.linalg.norm(x); y = np.cross(n, x)
        D = HAM @ np.stack([x, y, n]); o = Vector(P[i] + n * eps); s = 0.0; b = 0
        for d in D.tolist():
            q, m, _, h = rc(o, d, dist)
            if h is not None:
                s += 1 - min(1, h / dist) ** .6
                b += h < .22 or m[0] * d[0] + m[1] * d[1] + m[2] * d[2] > 0
        out[i] = 1 - s / len(D) if b < len(D) * .55 else -1        # -1 = 다른 조각 속에 묻힌 점
    return out


def finalize(ob, verbose=True):
    from mathutils.bvhtree import BVHTree
    P, N, U, AT, PC, ID = [], [], [], [], [], []
    o = 0
    for pi_, pc in enumerate(ob.pieces):
        me, bm = clean(pc['g'], tri=True)
        bm.verts.index_update()
        V = np.array([tuple(v.co) for v in bm.verts]); T = np.array([[l.vert.index for l in f.loops] for f in bm.faces], int)
        fm = np.array([f.material_index for f in bm.faces]); uvl = bm.loops.layers.uv.active
        st = np.array([[tuple(l[uvl].uv) for l in f.loops] for f in bm.faces]) if uvl else None
        bm.free()
        if os.environ.get('CGM_DEBUG'):
            print('   n', pi_, pc['part'], len(T))
        CN, fn, root, bad = corner_normals(V, T, pc['smooth'])
        if bad and verbose and not pc['part'].startswith('print'):
            print('  ! piece %d (%s) open/nonmanifold edges: %d' % (pi_, pc['part'], bad))
        E = edge_mask(V, T, CN) if pc['edge'] is None else np.full(T.shape, pc['edge'])
        rr = random.Random(pi_ * 7 + 1)
        UVc = make_uv(pc['uv'], V, T, fn, st, 0 if pc['uv'][0] in ('fit', 'own') else rr.random() * 9)
        P.append(V[T]); N.append(CN); U.append(UVc); ID.append(T + o); o += len(V)
        AT.append(np.stack([np.repeat(fm[:, None], 3, 1), E * 255, np.full(T.shape, pc['var'])], -1))
        PC.append(np.full(len(T), ob.parts.index(pc['part'])))
    P, N, U, AT, PC, ID = (np.concatenate(q) for q in (P, N, U, AT, PC, ID))
    AT = AT.astype(float)
    # 가림(AO) — 뚜껑은 열린 상태로 취급하는 등 occ 로 조절
    trees = {}
    solid = AT[:, 0, 0] != GLASS
    for p in range(len(ob.parts)):
        k = frozenset(ob.occ.get(ob.parts[p], ob.parts))
        if k not in trees:
            s = solid & np.isin(PC, [ob.parts.index(q) for q in k])
            trees[k] = BVHTree.FromPolygons([tuple(v) for v in P[s].reshape(-1, 3)], [(i*3, i*3+1, i*3+2) for i in range(int(s.sum()))]) if s.any() else None
    tk = [frozenset(ob.occ.get(q, ob.parts)) for q in ob.parts]
    cache = {}

    def ao(pp, nn, part):
        key = [(a, b) for a, b in zip(map(tuple, np.round(pp * 500).astype(int).tolist()), map(tuple, np.round(nn * 24).astype(int).tolist()))]
        res = np.empty(len(pp)); todo = {}
        for i, k in enumerate(key):
            k = (k, int(part[i]))
            if k not in cache:
                todo.setdefault(k, i)
        for p in range(len(ob.parts)):
            ks = [(k, i) for k, i in todo.items() if k[1] == p]
            if ks:
                t = trees[tk[p]]; ii = [i for _, i in ks]
                v = ao_at(t, pp[ii], nn[ii], ob.ao_dist) if t else np.ones(len(ii))
                for (k, _), x in zip(ks, v):
                    cache[k] = x
        for i, k in enumerate(key):
            res[i] = cache[(k, int(part[i]))]
        return res
    PV = np.repeat(PC[:, None], 3, 1)
    AO = ao(P.reshape(-1, 3), N.reshape(-1, 3), PV.ravel()).reshape(-1, 3)
    # 가림이 급히 변하는 곳만 잘게 나눈다 (이웃 면과 함께 → 틈 없음)
    nid = ID.max() + 1
    for it in range(6):
        a = ID; b = np.roll(ID, -1, 1)
        lo, hi = np.minimum(a, b), np.maximum(a, b)
        key = (lo * (nid + 1) + hi)
        Lg = np.linalg.norm(np.roll(P, -1, 1) - P, axis=2)
        cand = Lg > ob.lmin
        uk, first, inv = np.unique(key.ravel(), return_index=True, return_inverse=True); inv = inv.reshape(key.shape)
        cu = cand.ravel()[first]
        fi = first[cu]
        Pm = ((P + np.roll(P, -1, 1)) / 2).reshape(-1, 3)[fi]; Nm = (N + np.roll(N, -1, 1)).reshape(-1, 3)[fi]
        Nm /= np.maximum(np.linalg.norm(Nm, axis=1, keepdims=True), 1e-9)
        Am = ao(Pm, Nm, PV.ravel()[fi])
        a0, a1 = AO.ravel()[fi], np.roll(AO, -1, 1).ravel()[fi]
        hid = (a0 < 0) | (a1 < 0)
        a0, a1 = np.where(a0 < 0, a1, a0), np.where(a1 < 0, a0, a1)
        err = np.where((Am < 0) | (a0 < 0), 0, np.abs(Am - (a0 + a1) / 2))
        score = np.zeros(len(uk)); score[cu] = err
        long_ = np.zeros(len(uk), bool)                # 가림을 놓칠 만큼 긴 변은 예산과 상관없이 나눈다
        long_[cu] = (Lg.ravel()[fi] > ob.lmax) & ((err > .025) | (hid & (Am >= 0)))
        mark = score > ob.thr
        room = max(0, (ob.budget - len(P)) // 2)
        if mark.sum() > room:
            mark = mark & (score >= np.sort(score)[-room]) if room else np.zeros(len(uk), bool)
        mark |= long_
        if not mark.any():
            break
        newid = np.full(len(uk), -1); newid[mark] = nid + np.arange(mark.sum()); nid += int(mark.sum())
        M = mark[inv]; MI = newid[inv]
        cnt = M.sum(1); keep = cnt == 0
        cols = dict(P=P, N=N, U=U, AT=AT)
        mids = {k: (v + np.roll(v, -1, 1)) / 2 for k, v in cols.items()}
        out = {k: [v[keep]] for k, v in cols.items()}; oid = [ID[keep]]; opc = [PC[keep]]
        for pat in range(1, 8):
            m = [(pat >> k) & 1 == 1 for k in range(3)]
            s = (M == m).all(1)
            if not s.any():
                continue
            tris = {1: [(3, 1, 2), (0, 3, 2)], 2: [(4, 2, 0), (1, 4, 0)], 4: [(5, 0, 1), (2, 5, 1)],
                    3: [(3, 1, 4), (0, 3, 4), (0, 4, 2)], 6: [(4, 2, 5), (1, 4, 5), (1, 5, 0)], 5: [(5, 0, 3), (2, 5, 3), (2, 3, 1)],
                    7: [(0, 3, 5), (3, 1, 4), (5, 4, 2), (3, 4, 5)]}[pat]
            for t in tris:
                for k in cols:
                    out[k].append(np.concatenate([cols[k][s], mids[k][s]], 1)[:, t])
                oid.append(np.concatenate([ID[s], MI[s]], 1)[:, t]); opc.append(PC[s])
        P, N, U, AT = (np.concatenate(out[k]) for k in ('P', 'N', 'U', 'AT')); ID = np.concatenate(oid); PC = np.concatenate(opc)
        N /= np.maximum(np.linalg.norm(N, axis=2, keepdims=True), 1e-9)
        PV = np.repeat(PC[:, None], 3, 1)
        AO = ao(P.reshape(-1, 3), N.reshape(-1, 3), PV.ravel()).reshape(-1, 3)
    # 묻힌 점은 보이는 이웃의 값으로 채워 어두운 번짐을 막는다
    for _ in range(3):
        w = (AO >= 0).astype(float); s = np.bincount(ID.ravel(), np.repeat((AO * w).sum(1), 3), nid); c = np.bincount(ID.ravel(), np.repeat(w.sum(1), 3), nid)
        AO = np.where((AO < 0) & (c[ID] > 0), s[ID] / np.maximum(c[ID], 1), AO)
    AO = np.clip(AO, 0, 1)
    # 일직선으로 찌그러진 면(불리언 잔재)의 법선은 이웃에서 빌린다
    z = np.linalg.norm(N, axis=2) < .5
    if z.any():
        s = np.zeros((nid, 3)); np.add.at(s, ID[~z], N[~z]); q = s[ID[z]]; N[z] = q / np.maximum(np.linalg.norm(q, axis=1, keepdims=True), 1e-9)
    # 유리는 스스로 어두워지지 않게
    AO = np.where(AT[..., 0] == GLASS, 1, AO)
    return P, N, U, AT, PC, AO


def quant_normal(N):
    """int8 법선의 방향 오차를 줄이려고 길이를 0.9~1 사이에서 고른다."""
    best = None; be = np.full(len(N), -2.0)
    mx = np.maximum(np.abs(N).max(1, keepdims=True), 1e-9)
    for s in np.linspace(114.5, 127, 26):
        q = np.clip(np.round(N * s), -127, 127)
        c = np.sum(q * N, 1) / np.maximum(np.linalg.norm(q, axis=1), 1e-9)
        if best is None:
            best = q.copy()
        b = c > be; best[b] = q[b]; be[b] = c[b]
    return best.astype(np.int8)


def write_cgm(path, ob):
    P, N, U, AT, PC, AO = finalize(ob)
    order = np.argsort(PC, kind='stable'); P, N, U, AT, PC, AO = (q[order] for q in (P, N, U, AT, PC, AO))
    p = P.reshape(-1, 3); n = quant_normal(N.reshape(-1, 3)); u = U.reshape(-1, 2)
    at = np.clip(np.round(AT.reshape(-1, 3)), 0, 255).astype(int); a = np.clip(np.round(AO.ravel() * 255), 0, 255).astype(int)
    key = np.column_stack([np.round(p * 1000), n, np.round(u * 1000), a // 2, at, np.repeat(PC, 3)]).astype(np.int64)
    _, fi, inv = np.unique(key, axis=0, return_index=True, return_inverse=True); inv = inv.ravel()
    # 첫 등장 순서로 번호를 매긴다 (캐시 친화적)
    rk = np.argsort(np.argsort(fi)); idx = rk[inv]; fi = np.sort(fi)
    dt = np.dtype([('p', '<f4', 3), ('n', 'i1', 4), ('uv', '<f2', 2), ('b', 'u1', 4)])
    vb = np.zeros(len(fi), dt); vb['p'] = p[fi]; vb['n'][:, :3] = n[fi]; vb['uv'] = u[fi]
    vb['b'] = np.column_stack([a[fi], at[fi]])
    T = idx.reshape(-1, 3); good = (T[:, 0] != T[:, 1]) & (T[:, 1] != T[:, 2]) & (T[:, 0] != T[:, 2])
    T, PC = T[good], PC[good]
    with open(path, 'wb') as f:
        f.write(b'CGM1' + struct.pack('<4i', len(vb), T.size, len(ob.parts), len(ob.anchors)))
        for i, q in enumerate(ob.parts):
            w = np.where(PC == i)[0]; pv, ax = ob.pinfo[q]
            f.write(struct.pack('<24sii6f', q.encode(), int(w[0]) * 3 if len(w) else 0, len(w) * 3, *pv, *ax))
        for q, pos, d in ob.anchors:
            f.write(struct.pack('<24s6f', q.encode(), *pos, *d))
        f.write(vb.tobytes()); f.write(T.astype('<u4').tobytes())
    print('%s: %d verts, %d tris, bounds %s .. %s' % (ob.name, len(vb), len(T), np.round(vb['p'].min(0), 1), np.round(vb['p'].max(0), 1)))


# ─────────────────────────── 독립 판독기 · 검사 ───────────────────────────
def read_cgm(path):
    d = open(path, 'rb').read(); assert d[:4] == b'CGM1', 'magic'
    nv, ni, np_, na = struct.unpack_from('<4i', d, 4); o = 20; parts, anch = [], []
    for _ in range(np_):
        q = struct.unpack_from('<24sii6f', d, o); o += 56
        parts.append((q[0].rstrip(b'\0').decode(), q[1], q[2], q[3:6], q[6:9]))
    for _ in range(na):
        q = struct.unpack_from('<24s6f', d, o); o += 48; anch.append((q[0].rstrip(b'\0').decode(), q[1:4], q[4:7]))
    raw = np.frombuffer(d, np.uint8, nv * 24, o).reshape(nv, 24); o += nv * 24
    pos = np.frombuffer(raw[:, :12].tobytes(), '<f4').reshape(-1, 3); nor = np.frombuffer(raw[:, 12:15].tobytes(), 'i1').reshape(-1, 3) / 127.0
    uv = np.frombuffer(raw[:, 16:20].tobytes(), '<f2').reshape(-1, 2).astype(float); by = raw[:, 20:24]
    idx = np.frombuffer(d, '<u4', ni, o).reshape(-1, 3).astype(int); o += ni * 4
    assert o == len(d), 'size %d != %d' % (o, len(d))
    return dict(parts=parts, anchors=anch, pos=pos, nor=nor, uv=uv, by=by, idx=idx)


def verify():
    ok = True
    for f in sorted(os.listdir(MESH_DIR)):
        if not f.endswith('.cgm'):
            continue
        m = read_cgm(os.path.join(MESH_DIR, f)); P, N, I = m['pos'], m['nor'], m['idx']; err = []
        if not np.isfinite(P).all() or not np.isfinite(m['uv']).all(): err.append('nan')
        if np.abs(P).max() > 400: err.append('bounds')
        ln = np.linalg.norm(N, axis=1)
        if ln.min() < .85 or ln.max() > 1.02: err.append('normal length %.2f..%.2f' % (ln.min(), ln.max()))
        if I.min() < 0 or I.max() >= len(P): err.append('index range')
        if len(np.unique(I)) != len(P): err.append('unused vertices')
        c = 0
        for q in m['parts']:
            if q[1] != c: err.append('part range ' + q[0])
            if q[2] <= 0: err.append('empty part ' + q[0])
            c = q[1] + q[2]
        if c != I.size: err.append('parts do not cover')
        T = P[I]; fn = np.cross(T[:, 1] - T[:, 0], T[:, 2] - T[:, 0]); ar = np.linalg.norm(fn, axis=1)
        d = np.sum(fn * N[I].mean(1), 1) / np.maximum(ar * np.linalg.norm(N[I].mean(1), axis=1), 1e-12)
        w = ar.sum(); wrong = (ar * (d < 0)).sum() / w
        if wrong > 2e-4: err.append('winding %.4f area' % wrong)
        # 부품별 닫힘과 부피 부호 (위치로 용접)
        _, wid = np.unique(np.round(P * 200), axis=0, return_inverse=True); W = wid.ravel()[I]
        W = W[(W[:, 0] != W[:, 1]) & (W[:, 1] != W[:, 2]) & (W[:, 0] != W[:, 2])]
        e = np.concatenate([W[:, [0, 1]], W[:, [1, 2]], W[:, [2, 0]]]); s = np.where(e[:, 0] < e[:, 1], 1, -1); e.sort(1)
        _, iv = np.unique(e, axis=0, return_inverse=True); op = (np.bincount(iv.ravel(), s) != 0).sum()
        vol = np.einsum('ij,ij->i', T[:, 0], np.cross(T[:, 1], T[:, 2])).sum() / 6
        if vol <= 0: err.append('negative volume')
        ao = m['by'][:, 0]
        print('%-20s v%6d t%6d  size %s  open-edges %d  vol %.1f cm3  ao %d/%d/%d  mats %s  parts %s' % (
            f[:-4], len(P), len(I), np.round(np.ptp(P, 0), 1), op, vol / 1000, ao.min(), np.median(ao), ao.max(),
            sorted(set(m['by'][:, 1].tolist())), ','.join('%s:%d' % (q[0], q[2] // 3) for q in m['parts'])))
        if err:
            ok = False; print('   ERROR', err)
    print('ALL OK' if ok else 'FAILED')


# ─────────────────────────── 미리보기 (바이너리 → Cycles) ───────────────────────────
VIEWS = {}      # id → [(이름, 방위, 고도, {부품: 회전각 또는 이동량}, 옵션)]


def nodes_mat(name):
    import bpy
    m = bpy.data.materials.new(name); m.use_nodes = True
    return m, m.node_tree.nodes, m.node_tree.links, m.node_tree.nodes['Principled BSDF']


def preview_mats(dialtex=None):
    import bpy
    out = []
    specs = {
        STEEL: ((.42, .42, .43), 1, .30), CHROME: ((.78, .78, .79), 1, .07), BRASS: ((.83, .57, .22), 1, .16),
        LEATHER: ((.105, .038, .015), 0, .5), WOOD: ((.16, .045, .015), 0, .3), CRYSTAL: ((1, 1, 1), 0, 0), CERAMIC: ((.05, .16, .2), 0, .12),
        RUBBER: ((.012, .012, .013), 0, .42), BLADE: ((.62, .63, .65), 1, .14), VELVET: ((.22, .008, .02), 0, .95), PRINT: ((.86, .80, .66), 0, .5),
        WICK: ((.75, .68, .55), 0, .95), CEDAR: ((.46, .22, .10), 0, .62), GLASS: ((1, 1, 1), 0, 0), RED: ((.45, .01, .01), 0, .25), THREAD: ((.72, .58, .36), 0, .7)}
    for i in range(16):
        c, metal, ro = specs[i]
        m, N, L, b = nodes_mat('mat%d' % i)
        b.inputs['Base Color'].default_value = (*c, 1); b.inputs['Metallic'].default_value = metal; b.inputs['Roughness'].default_value = ro
        at = N.new('ShaderNodeVertexColor'); at.layer_name = 'bake'; sep = N.new('ShaderNodeSeparateColor'); L.new(at.outputs[0], sep.inputs[0])
        uv = N.new('ShaderNodeUVMap'); uv.uv_map = 'uv'
        mp = N.new('ShaderNodeMapping'); L.new(uv.outputs[0], mp.inputs[0])
        nz = N.new('ShaderNodeTexNoise'); L.new(mp.outputs[0], nz.inputs[0]); nz.inputs['Detail'].default_value = 6
        base = None
        if i in (CRYSTAL, GLASS):
            b.inputs['Transmission Weight'].default_value = 1; b.inputs['IOR'].default_value = 1.54 if i == CRYSTAL else 1.45
        elif i in (STEEL, BLADE):
            mp.inputs['Scale'].default_value = (.35, 60, 1)
            r = N.new('ShaderNodeMapRange'); L.new(nz.outputs[0], r.inputs[0]); r.inputs[3].default_value = ro * .7; r.inputs[4].default_value = ro * 1.35
            L.new(r.outputs[0], b.inputs['Roughness'])
            bp = N.new('ShaderNodeBump'); bp.inputs['Strength'].default_value = .06; bp.inputs['Distance'].default_value = .01; L.new(nz.outputs[0], bp.inputs['Height']); L.new(bp.outputs[0], b.inputs['Normal'])
        elif i in (WOOD, CEDAR):
            mp.inputs['Scale'].default_value = (.18, 2.2, 1); nz.inputs['Distortion'].default_value = 1.2; nz.inputs['Detail'].default_value = 9
            r = N.new('ShaderNodeValToRGB'); L.new(nz.outputs[0], r.inputs[0])
            r.color_ramp.elements[0].position = .32; r.color_ramp.elements[1].position = .68
            k = (.35, 1.5) if i == WOOD else (.62, 1.25)
            r.color_ramp.elements[0].color = (*[q * k[0] for q in c], 1); r.color_ramp.elements[1].color = (*[min(1, q * k[1]) for q in c], 1)
            base = r.outputs[0]
            if i == WOOD:
                b.inputs['Coat Weight'].default_value = .8; b.inputs['Coat Roughness'].default_value = .05
        elif i == LEATHER:
            vo = N.new('ShaderNodeTexVoronoi'); L.new(uv.outputs[0], vo.inputs[0]); vo.inputs['Scale'].default_value = 14; vo.feature = 'SMOOTH_F1'
            bp = N.new('ShaderNodeBump'); bp.inputs['Strength'].default_value = .35; bp.inputs['Distance'].default_value = .02; L.new(vo.outputs[0], bp.inputs['Height']); L.new(bp.outputs[0], b.inputs['Normal'])
        elif i == VELVET:
            b.inputs['Sheen Weight'].default_value = 1
        elif i == CERAMIC:
            b.inputs['Coat Weight'].default_value = 1; b.inputs['Coat Roughness'].default_value = .03
        # AO 와 모서리 마모 확인용으로 그대로 곱한다
        if i not in (CRYSTAL, GLASS):
            mx = N.new('ShaderNodeMix'); mx.data_type = 'RGBA'; mx.blend_type = 'MULTIPLY'; mx.inputs[0].default_value = .85
            if base: L.new(base, mx.inputs[6])
            else: mx.inputs[6].default_value = (*c, 1)
            cb = N.new('ShaderNodeCombineColor')
            for q in range(3): L.new(sep.outputs[0], cb.inputs[q])
            L.new(cb.outputs[0], mx.inputs[7])
            hv = N.new('ShaderNodeMix'); hv.data_type = 'RGBA'; hv.blend_type = 'MIX'
            ml = N.new('ShaderNodeMath'); ml.operation = 'MULTIPLY'; ml.inputs[1].default_value = .3 if not metal else .12; L.new(sep.outputs[1], ml.inputs[0]); L.new(ml.outputs[0], hv.inputs[0])
            L.new(mx.outputs[2], hv.inputs[6]); hv.inputs[7].default_value = (*[min(1, q * 1.7 + .06) for q in c], 1)
            L.new(hv.outputs[2], b.inputs['Base Color'])
        out.append(m)
    return out


def mesh_from_cgm(m, pose=None, hide=(), lay=False):
    """바이너리 그대로 Blender 메시로 (부품 포즈 적용). mm → 0.01."""
    import bpy
    P, N, I = m['pos'].astype(float).copy(), m['nor'].astype(float).copy(), m['idx']
    drop = np.zeros(len(I), bool)
    for q in m['parts']:
        r = slice(q[1] // 3, (q[1] + q[2]) // 3)
        if q[0] in hide:
            drop[r] = True
        if pose and q[0] in pose:
            w = np.unique(I[r]); v = pose[q[0]]; pv, ax = np.array(q[3]), np.array(q[4])
            if isinstance(v, tuple):          # ('slide', mm)
                P[w] += ax * v[1]
            else:
                M = rotm(ax, v); P[w] = (P[w] - pv) @ M.T + pv; N[w] = N[w] @ M.T
    I = I[~drop]
    if lay:                               # 눕혀서 앞면이 위를 보게
        P, N = P @ rotm('x', -90).T, N @ rotm('x', -90).T
    Z = lambda q: np.stack([q[:, 0], -q[:, 2], q[:, 1]], 1)
    me = bpy.data.meshes.new('cgm')
    me.from_pydata((Z(P) * .01).tolist(), [], I.tolist())
    me.polygons.foreach_set('use_smooth', np.ones(len(I), bool))
    uv = me.uv_layers.new(name='uv'); uv.data.foreach_set('uv', m['uv'][I.ravel()].astype(np.float32).ravel())
    c = me.color_attributes.new('bake', 'FLOAT_COLOR', 'POINT')
    c.data.foreach_set('color', np.column_stack([m['by'][:, 0] / 255, m['by'][:, 2] / 255, m['by'][:, 3] / 255, np.ones(len(P))]).astype(np.float32).ravel())
    for a in preview_mats():
        me.materials.append(a)
    me.polygons.foreach_set('material_index', m['by'][I[:, 0], 1].astype(np.int32))
    n = Z(N); n /= np.maximum(np.linalg.norm(n, axis=1, keepdims=True), 1e-9)
    me.normals_split_custom_set(n[I.ravel()].tolist())
    ob = bpy.data.objects.new('cgm', me); bpy.context.scene.collection.objects.link(ob)
    used = np.unique(I)
    return ob, Z(P)[used] * .01


def stage(pts, az, el, res, icon=False, roll=0, lens=70, floor=True, zoom=1.0, focus=None, ev=0, fill=0, key=1.0):
    """제품 사진 조명 + 카메라 자동 맞춤."""
    import bpy
    from mathutils import Matrix, Vector
    sc = bpy.context.scene; sc.render.engine = 'CYCLES'
    pr = bpy.context.preferences.addons['cycles'].preferences
    try:
        pr.compute_device_type = 'OPTIX'; pr.get_devices()
        for d in pr.devices: d.use = d.type != 'CPU'
        sc.cycles.device = 'GPU'
    except Exception:
        pass
    sc.cycles.samples = 160 if icon else 96; sc.cycles.use_denoising = True
    sc.cycles.max_bounces = 24; sc.cycles.transmission_bounces = 20; sc.cycles.transparent_max_bounces = 20
    sc.render.resolution_x, sc.render.resolution_y = res; sc.view_settings.view_transform = 'AgX'
    try: sc.view_settings.look = 'AgX - Medium High Contrast'
    except Exception: pass
    a, e = math.radians(az), math.radians(el)
    back = A(math.sin(a) * math.cos(e), -math.cos(a) * math.cos(e), math.sin(e))
    right = A(math.cos(a), math.sin(a), 0); upv = np.cross(back, right)
    if roll:
        r = math.radians(roll); right, upv = right * math.cos(r) + upv * math.sin(r), upv * math.cos(r) - right * math.sin(r)
    cam = bpy.data.cameras.new('c'); cam.lens = lens; cam.sensor_width = 36; co = bpy.data.objects.new('c', cam); sc.collection.objects.link(co); sc.camera = co
    cam.clip_start = .01
    asp = res[1] / res[0]; th = 18 / lens; tv = th * asp; m = 1.03 if icon else 1.12
    size = np.ptp(pts, 0).max(); c = (pts.max(0) + pts.min(0)) / 2; d = size * 4
    if focus is not None:
        c = A(*focus) * .01
        d = size * 2.6
    else:
        for _ in range(12):
            q = pts - c; x, y, z = q @ right, q @ upv, q @ back
            px, py = x / (d - z), y / (d - z)
            c = c + right * (px.max() + px.min()) / 2 * d + upv * (py.max() + py.min()) / 2 * d
            q = pts - c; x, y, z = q @ right, q @ upv, q @ back
            d = max((np.abs(x) * m / th + z).max(), (np.abs(y) * m / tv + z).max())
    d /= zoom
    M = Matrix((right, upv, back)).transposed().to_4x4(); M.translation = Vector(c + back * d); co.matrix_world = M
    S = np.ptp(pts, 0).max(); lo = pts[:, 2].min(); cc = (pts.max(0) + pts.min(0)) / 2

    def light(dirx, dirz, elev, w, h, pw, col=(1, 1, 1)):
        l = bpy.data.lights.new('l', 'AREA'); l.shape = 'RECTANGLE'; l.size = w * S; l.size_y = h * S; l.energy = pw * S * S; l.color = col
        o = bpy.data.objects.new('l', l); sc.collection.objects.link(o)
        v = right * dirx + A(back[0], back[1], 0) / max(np.hypot(back[0], back[1]), 1e-6) * dirz + A(0, 0, elev); v /= np.linalg.norm(v)
        p = Vector(cc + v * S * 2.6); o.location = p; o.rotation_euler = (Vector(cc) - p).to_track_quat('-Z', 'Y').to_euler()
        o.visible_camera = False
    k = (1.25 if icon else 1.0) * key; sc.view_settings.exposure = ev
    if fill:
        light(.25, 1.6, .5, 2.2, 1.6, fill)
    light(-1, .35, .9, 1.6, 2.2, 95 * k, (1, .96, .9))
    light(1.2, .5, .45, .5, 2.4, 42 * k, (.86, .93, 1))
    light(.1, -1, 1.1, 2.6, .9, 80 * k, (1, .98, .95))
    light(0, .4, 2, 1.6, 1.6, 45 * k)
    w = bpy.data.worlds.new('w'); sc.world = w; w.use_nodes = True; nt = w.node_tree
    tc = nt.nodes.new('ShaderNodeTexCoord'); sp = nt.nodes.new('ShaderNodeSeparateXYZ'); rp = nt.nodes.new('ShaderNodeValToRGB')
    nt.links.new(tc.outputs['Generated'], sp.inputs[0]); mr = nt.nodes.new('ShaderNodeMapRange'); mr.inputs[1].default_value = -1
    nt.links.new(sp.outputs[2], mr.inputs[0]); nt.links.new(mr.outputs[0], rp.inputs[0])
    el_ = rp.color_ramp.elements; el_[0].color = (.05, .045, .04, 1); el_[1].color = (.75, .8, .9, 1)
    q = el_.new(.48); q.color = (.10, .09, .085, 1); q = el_.new(.56); q.color = (.38, .37, .36, 1)
    nt.links.new(rp.outputs[0], nt.nodes['Background'].inputs[0]); nt.nodes['Background'].inputs[1].default_value = .9 if icon else .55
    if icon:
        sc.render.film_transparent = True
    elif floor:
        bpy.ops.mesh.primitive_plane_add(size=S * 60, location=(cc[0], cc[1], lo - .0005)); f = bpy.context.object
        m_, N, L, b = nodes_mat('floor'); b.inputs['Base Color'].default_value = (.20, .185, .17, 1); b.inputs['Roughness'].default_value = .45
        f.data.materials.append(m_)


def render(path):
    import bpy
    sc = bpy.context.scene; sc.render.filepath = path; sc.render.image_settings.file_format = 'PNG'
    sc.render.image_settings.color_mode = 'RGBA' if sc.render.film_transparent else 'RGB'
    bpy.ops.render.render(write_still=True)


def wipe():
    import bpy
    bpy.ops.wm.read_factory_settings(use_empty=True)
    import addon_utils
    addon_utils.enable('cycles')


def preview(name, only=None):
    m = read_cgm(os.path.join(MESH_DIR, name + '.cgm'))
    for v in VIEWS.get(name, [('main', 30, 25, {}, {})]):
        if only and v[0] not in only:
            continue
        wipe(); o = dict(v[4]) if len(v) > 4 else {}
        ob, pts = mesh_from_cgm(m, v[3], o.pop('hide', ()), o.pop('lay', False))
        stage(pts, v[1], v[2], o.pop('res', (960, 760)), **o)
        render(os.path.join(PREVIEW_DIR, '%s_%s.png' % (name, v[0])))


# ═══════════════════════════ 1. 플립 라이터 ═══════════════════════════
def rings_y(outline, stack, ytop=None):
    """(안쪽 이동, y) 목록으로 수평 고리들을 만든다. outline(inset) → 2D."""
    return [up(outline(i), y) for i, y in stack]


def flat_panel(x0, x1, y0, y1, z, pockets, grid, back=False, edge=None):
    """옆면의 평평한 칸을 음각판으로 바꾼다. 테두리 점은 네 모서리만."""
    o = A(x0, y0), A(x1, y0), A(x1, y1), A(x0, y1)
    if edge is not None:
        o = [A(*p) for p in edge]
    loops = [np.array(o)]
    for p in pockets:
        loops.append(p['loops'][0][:, :2])
        if p.get('island'):
            loops.append(p['loops'][-1][:, :2])
    p2, tri = fill2d(loops, grid)
    g = join(G(front(p2, 0), tri, 0, [[tuple(p2[i] / 10) for i in t] for t in tri]), *[pocket_geo(p, 0, 1) for p in pockets])
    if back:
        g.V[:, 0] *= -1; g.V[:, 2] *= -1
    return g.move(z=-z if back else z)


def shell_loft(outline, stack, n_corner, panels=(), rows=None, cap0=True, cap1=True, grid=None):
    """상자형 껍데기. panels = {'front','back'} 는 해당 평면 띠를 비워 둔다 (rows = 비울 띠 번호)."""
    L = rings_y(outline, stack); c = n_corner + 1
    # rrect 점 순서: 왼아래(z 앞) → 오른아래 → 오른위(뒤) → 왼위. 앞면 = 0번 모서리 끝→1번 시작
    fr, bk = c - 1, 3 * c - 1
    sk = (lambda i, j: i in rows and ((j == fr and 'front' in panels) or (j == bk and 'back' in panels))) if panels else None
    return loft(L, cap0, cap1, skip=sk, grid=grid)


_SCREW = {}


def screw(d, h, kind='slot', dome=.25, seg=None):
    """머리 나사: 원점에 앉고 +Y 를 본다."""
    lo = d < 3.6; seg = seg or (12 if d < 2.8 else 18 if lo else 26); k = (d, h, kind)
    if k not in _SCREW:
        r = d / 2
        pr = fillet([(0, -h), (r, -h), (r, h * (1 - dome), h * .35), (r * .45, h, r * .8), (0, h)], h * .3, 1 if d < 2.8 else 2 if lo else 3)
        g = lathe(pr, seg)
        dp = h * .62
        if kind == 'slot':
            c = box(-r * 1.2, r * 1.2, h - dp, h * 2, -d * .085, d * .085, .02, 1)
            g = boolean(g, c)
        elif kind == 'cross':
            c = [box(-r * .62, r * .62, h - dp, h * 2, -d * .07, d * .07, .02, 1), box(-d * .07, d * .07, h - dp, h * 2, -r * .62, r * .62, .02, 1)]
            g = boolean(g, c)
        else:                           # 별 모양(톡스)
            m = 24 if lo else 36; t = np.arange(m) * 2 * PI / m; rr = r * (.50 + .10 * np.cos(6 * t))
            q = np.stack([rr * np.cos(t), rr * np.sin(t)], 1)
            g = boolean(g, loft([up(q * .9, h - dp), up(q, h - dp + .15 * h), up(q, h * 1.02), up(q * 1.12, h * 1.2)]))
        _SCREW[k] = g if lo else bevel(g, d * .018, 1, 40)
    return _SCREW[k].copy()


def knurl(R, half, nt, rows, depth, seg_per=2, chamfer=.35):
    """마름모 널링 원통 (Y 축). 꼭짓점이 산과 골에 정확히 놓인다."""
    n = nt * seg_per; ys = np.linspace(-half, half, rows + 1); L = []
    t = np.arange(n) * 2 * PI / n
    L.append((R - depth - chamfer, -half - chamfer)); L2 = []
    for i, y in enumerate(ys):
        a = np.arange(n) / seg_per
        h = (np.abs(((a + i * .5) % 1) * 2 - 1))        # 줄마다 반 칸씩 어긋난 산
        r = R - depth * (1 - h)
        L2.append(np.stack([r * np.cos(t), np.full(n, y), -r * np.sin(t)], 1))
    ring = lambda r, y: np.stack([r * np.cos(t), np.full(n, y), -r * np.sin(t)], 1)
    return [ring(R - depth - chamfer, -half - chamfer)] + L2 + [ring(R - depth - chamfer, half + chamfer)]


@prop
def flip_lighter():
    ob = Obj('flip_lighter', budget=30000, ao_dist=22, lmin=1.1, thr=.045, lmax=7)
    hx, hy = 19.55, 35.15
    ob.part('body', occ=['body', 'insert', 'wheel', 'cam']); ob.part('lid', (hx, hy, 0), (0, 0, -1), occ=[])
    ob.part('insert', occ=['body', 'insert', 'wheel', 'cam']); ob.part('wheel', (-11.2, 42.2, 0), (0, 0, -1), occ=['insert', 'wheel', 'body'])
    ob.part('cam', (12.9, 40.0, 0), (0, 0, 1), occ=['insert', 'cam', 'body'])
    nc = 7
    out = lambda i: rrect(-19 + i, 19 - i, -6.5 + i, 6.5 - i, max(2.6 - i, .5), nc)
    sm = 35.0
    # 아래 껍데기: 바닥이 살짝 오목
    st = [(2.2, .22), (1.5, .05)] + [(.75 * (1 - math.sin(a)), .75 * (1 - math.cos(a))) for a in np.linspace(.35, PI / 2, 4)]
    r0 = len(st) - 1
    st += [(0, sm - .3), (.08, sm - .1), (.28, sm), (.55, sm), (.72, sm - .1), (.8, sm - .3), (.8, 22), (1.0, 21.6)]
    y0, y1 = st[r0][1], sm - .3
    W = 19 - 2.6
    fr = lambda i, r: rrect(-W + .2 + i, W - .2 - i, 2.3 + i, sm - 1.7 - i, r, 5)
    pks = [groove(fr(0, 2.2), fr(.55, 1.75), .3, n=6), groove(fr(1.15, 1.3), fr(1.45, 1.05), .18, n=4)] + crest(0, 17.6, 9.2, .42, 16, .5)
    fp = flat_panel(-W, W, y0, y1, 6.5, pks, 2.6)
    bp = flat_panel(-W, W, y0, y1, 6.5, [groove(fr(0, 2.2), fr(.55, 1.75), .3, n=6)], 3, back=True)
    sh = shell_loft(out, st, nc, ('front', 'back'), {r0}, grid=4)
    ob.add('body', join(sh, fp, bp), STEEL, ('box', (0, 1, 0)))
    # 바닥 각인
    for k in range(3):
        ob.add('body', box(-6 + k * 1.2 - 0, 6 - k * 1.2, -.02, .16, -.16 + k * 1.1 - 1.1, .16 + k * 1.1 - 1.1, .05, 1), STEEL)
    # 뚜껑: 위가 살짝 볼록하다
    dome = lambda V: np.column_stack([V[:, 0], V[:, 1] - .9 * np.clip((V[:, 1] - 45) / 12, 0, 1) * (V[:, 0] / 19) ** 2, V[:, 2]])
    lo = sm + .3
    st = [(.8, 47), (.8, lo + .3), (.72, lo + .1), (.55, lo), (.28, lo), (.08, lo + .1), (0, lo + .3), (0, 55.6)]
    q0 = 6
    st += [(1.4 * (1 - math.cos(a)), 55.6 + 1.4 * math.sin(a)) for a in np.linspace(0, PI / 2, 6)[1:]]
    yl, yh = lo + .3, 55.6
    fr2 = lambda i, r: rrect(-W + .2 + i, W - .2 - i, lo + 1.4 + i, 54.4 - i, r, 5)
    lp = lambda b: flat_panel(-W, W, yl, yh, 6.5, [groove(fr2(0, 2.2), fr2(.55, 1.75), .3, n=6)] + ([] if b else [groove(fr2(1.15, 1.3), fr2(1.45, 1.05), .18, n=4)]), 2.6, back=b)
    # 안쪽 천장은 따로 돔을 따라 닫는다
    lid = join(shell_loft(out, st, nc, ('front', 'back'), {q0}, cap0=True, grid=2.5), lp(False), lp(True))
    ob.add('lid', lid.map(dome), STEEL, ('box', (0, 1, 0)))
    # 경첩: 다섯 마디 + 핀
    zs = [(-4.6, -2.95), (-2.75, -1.0), (-.8, .8), (1.0, 2.75), (2.95, 4.6)]
    for i, (a, b) in enumerate(zs):
        kn = lathe(fillet([(.38, a), (.98, a), (.98, b), (.38, b), (.38, a)], .14, 3), 24).rot('x', 90)
        P = 'body' if i % 2 == 0 else 'lid'
        ob.add(P, kn.move(hx, hy), CHROME, ('cyl', (hx, hy, 0), (0, 0, 1), 1))
    ob.add('body', lathe(fillet([(0, -4.85), (.42, -4.85), (.42, 4.85), (0, 4.85)], .16, 3), 16).rot('x', 90).move(hx, hy), BRASS)
    for P, a, b in (('body', hy - 3.0, hy - .45), ('lid', hy + .45, hy + 3.0)):
        ob.add(P, box(18.6, 19.22, a, b, -4.55, 4.55, .13, 2, grid=2.5), CHROME, ('box', (0, 0, 1)))
    # 속통: 윗판 + 굴뚝
    ins = lambda i: rrect(-18.02 + i, 18.02 - i, -5.52 + i, 5.52 - i, max(1.75 - i, .3), 6)
    ob.add('insert', loft([up(ins(i), y) for i, y in ((0, 21.8), (0, 35.9), (.1, 36.25), (.35, 36.5), (.7, 36.6))], grid=2.2), CHROME, ('box', (1, 0, 0)))
    ch = lambda i: rrect(-7.4 + i, 9.6 - i, -4.7 + i, 4.7 - i, [max(1.6 - i, .3), max(3.4 - i, .4), max(3.4 - i, .4), max(1.6 - i, .3)], 7)
    cy0, cy1 = 36.3, 51.6
    prof = [(-.55, cy0), (-.45, cy0 + .35), (-.12, cy0 + .75), (0, cy0 + 1.1), (0, cy1 - .22), (.07, cy1 - .06), (.22, cy1), (.32, cy1), (.47, cy1 - .06), (.55, cy1 - .25), (.55, cy0 + .1)]
    wall = loft([up(ch(i), y) for i, y in prof], True, True)
    cut = []
    for row, (yy, xs) in enumerate(((40.6, (-3.6, 1.1, 5.8)), (44.2, (-1.25, 3.45)), (47.8, (-3.6, 1.1, 5.8)))):
        for x in xs:
            for s in (1, -1):
                r = 1.22; z = 4.7
                pr = [(0, 2.6), (r, 2.6), (r, z - .16), (r + .05, z - .05), (r + .17, z + .001), (r + .6, z + .3), (0, z + .3)]
                c = lathe(pr, 20).rot('x', 90 * s)
                cut.append(c.move(x, yy))
    for y in (46.6, 42.6):               # 옆 구멍
        pr = [(0, 7), (.95, 7), (.95, 9.44), (1.0, 9.55), (1.12, 9.601), (1.5, 9.9), (0, 9.9)]
        cut.append(lathe(pr, 18).rot('z', -90).move(0, y))
    ob.add('insert', boolean(wall, cut), CHROME, ('box', (1, 0, 0)))
    # 굴뚝 바닥과 심지, 구리선
    ob.add('insert', box(-6.8, 9, 36.4, 38.2, -4.1, 4.1, .3, 2), CHROME)
    ob.add('insert', lathe(fillet([(1.7, 38), (2.5, 38), (2.5, 38.9), (2.1, 39.1), (1.7, 38.9), (1.7, 38)], .15, 2), 24).move(1.2, 0, 0), BRASS)
    for k in range(6):                   # 꼰 심지 여섯 가닥
        t = np.linspace(0, 1, 15); a = k * PI / 3 + t * 5.2
        r = .92 * (1 - .15 * t); fr_ = np.where(t > .85, (t - .85) * 1.2, 0)
        p = np.stack([1.2 + (r + fr_) * np.cos(a), 37.6 + t * (10.2 + .35 * math.sin(k * 2.3)), (r + fr_) * np.sin(a)], 1)
        ob.add('insert', tube(p, np.where(t > .97, .42, .66), 8), WICK, ('own',))
    ob.add('insert', capsule((1.2, 37.6, 0), (1.2, 47.4, 0), .55, 8), WICK, ('box', (0, 1, 0)))
    # 바퀴 받침: 굴뚝에서 뻗은 두 귀
    ear = np.array([(-6.6, 36.4, .4), (-6.6, 45.4, 1.2), (-8.6, 45.4, 1.6), (-10.2, 44.6, 1.5), (-13.6, 44.6, 2.3), (-13.9, 40.2, 1.8), (-14.6, 36.4, .4)], object)
    e2 = fillet([tuple(p) for p in ear], .1, 4, closed=True)[::-1]
    if np.sum(e2[:, 0] * np.roll(e2[:, 1], -1) - np.roll(e2[:, 0], -1) * e2[:, 1]) < 0:
        e2 = e2[::-1]
    for s in (1, -1):
        ob.add('insert', plate(e2, 0, .6, .16, seg=2, grid=1.8).move(z=2.95 if s > 0 else -3.55), CHROME, ('box', (1, 0, 0)))
        ob.add('insert', lathe(fillet([(0, 0), (1.35, 0), (1.35, .45), (.9, .72), (0, .8)], .25, 3), 24).rot('x', 90 * s).move(-11.2, 42.2, 3.5 * s), BRASS)
    ob.add('insert', lathe(fillet([(0, 36), (1.35, 36), (1.35, 38.4), (0, 38.4)], .2, 2), 20).move(-11.2, 0, 0), BRASS)   # 부싯돌 관
    # 부싯바퀴: 굵은 빗살 널링
    w = loft(knurl(3.55, 2.05, 42, 8, .26, 2, .3) , True, True)
    ob.add('wheel', w.rot('x', 90).move(-11.2, 42.2), STEEL, ('cyl', (-11.2, 42.2, 0), (0, 0, 1), 3.4), smooth=24)
    for s in (1, -1):
        ob.add('wheel', lathe(fillet([(0, 2), (2.5, 2), (2.5, 2.62), (1.9, 2.7), (0, 2.7)], .12, 2), 28).rot('x', 90 * s).move(-11.2, 42.2), CHROME)
    # 캠과 판스프링
    cm = fillet([(10.9, 37.0, .5), (14.9, 36.9, .6), (15.7, 38.6, 1.2), (15.5, 41.4, 1.3), (13.6, 43.3, 1.2), (11.4, 43.0, .9), (10.7, 40.2, 1.5)], .6, 5, closed=True)
    ob.add('cam', plate(cm, -1.9, 1.9, .3, seg=3, grid=1.5), CHROME, ('box', (0, 1, 0)))
    ob.add('cam', lathe(fillet([(0, -2.5), (.75, -2.5), (.75, 2.5), (0, 2.5)], .2, 2), 18).rot('x', 90).move(12.9, 40), BRASS)
    for s in (1, -1):
        ob.add('insert', plate(fillet([(10.2, 36.4, .3), (15.2, 36.4, .3), (14.4, 41.0, 1.4), (11.4, 41.0, 1.4)], .1, 4, closed=True), -.25, .25, .1, seg=2).move(z=2.35 * s), CHROME)
    p = fillet([(16.9, 36.5), (16.9, 38.0), (15.9, 38.9), (12.4, 37.6)], .8, 4)
    ob.add('insert', tube(np.column_stack([resample(p, 14, closed=False), np.zeros(14)]), 1.5, 12, up0=(0, 0, 1), rz=.16), CHROME, ('box', (1, 0, 0)))
    ob.anchor('flame', (1.2, 48.2, 0)); ob.anchor('thumb_lid', (-18.6, 38.6, 0), (-1, .15, 0)); ob.anchor('thumb_wheel', (-13.2, 45.2, 0), (-.55, .85, 0)); ob.anchor('grip', (0, 17, 0), (0, 0, 1))
    return ob


VIEWS['flip_lighter'] = [('closed', 32, 18, {}, {}), ('open', -28, 22, {'lid': 118}, {}), ('macro', -35, 28, {'lid': 118}, dict(zoom=2.3, focus=(-1, 0, 42))), ('back', 205, 12, {'lid': 60}, {})]


# ═══════════════════════════ 2. 토치 라이터 ═══════════════════════════
@prop
def torch_lighter():
    ob = Obj('torch_lighter', budget=36000, ao_dist=26, lmin=1.2, thr=.045, lmax=8)
    top = 60.0; hx, hy = -15.1, 61.6
    ob.part('body', occ=['body', 'trigger']); ob.part('trigger', (0, 0, 0), (0, -1, 0)); ob.part('cap', (hx, hy, 0), (0, 0, 1), occ=[])
    nc = 9; RR = 5.6
    full = lambda i: rrect(-17 + i, 17 - i, -8 + i, 8 - i, max(RR - i, .4), nc)
    W = 17 - RR
    # 몸통 앞면: 연료창, 나사, 문장, 세로 홈
    y0, y1 = 1.6, top - 3.2
    win = lambda i: rrect(-7.6 + i, -2.4 - i, 8 + i, 33 - i, 2.6 - i, 6)
    wring = [lift(win(0), 0), lift(win(.10), -.05), lift(win(.18), -.18), lift(win(.18), -1.7), lift(win(.3), -1.9)]
    sc = lambda x, y, r: pk([lift(circle(r + d, 22, x, y), z) for d, z in ((.0, 0), (-.08, -.05), (-.14, -.18), (-.14, -.62), (-.2, -.7))])
    lines = [groove(rrect(1.2 + k * 2.6, 1.75 + k * 2.6, 8.4, 32.6, .27, 3), rrect(1.42 + k * 2.6, 1.53 + k * 2.6, 8.7, 32.3, .05, 3), .24, n=4) for k in range(4)]
    for l in lines:                      # 얇은 홈은 섬 없이 바닥을 닫는다
        l['island'] = False; l['loops'] = [q for q in l['loops'][:3]]; l['cap'] = True
    pf = [pk(wring)] + lines + [sc(-9.2, 53.4, 1.35), sc(9.2, 53.4, 1.35)] + crest(0, 45.5, 6.2, .32, 12, .42)
    pb = [sc(-9.2, 6.4, 1.35), sc(9.2, 6.4, 1.35), sc(-9.2, 53.4, 1.35), sc(9.2, 53.4, 1.35), dish(rrect(-8, 8, 14, 46, 2.5, 5), .35, .14)]
    st = [(1.7, 0)] + [(1.5 * (1 - math.sin(a)), 1.5 * (1 - math.cos(a)) + .1) for a in np.linspace(.2, PI / 2, 5)]
    k0 = len(st) - 1
    st += [(0, y1), (.0, y1 + .2), (.35, y1 + .45), (.35, y1 + 1.15), (0, y1 + 1.4), (0, top - .5), (.15, top - .15), (.5, top)]
    sh = shell_loft(full, st, nc, ('front', 'back'), {k0}, cap1=False)
    # 윗판: 노즐 우물 + 방아쇠 우물
    well = lambda i: rrect(-13.6 + i, 1.6 - i, -5.6 + i, 5.6 - i, max(4.6 - i, .3), 7)
    trg = lambda i: rrect(4.0 + i, 16.2 - i, -7.1 + i, 7.1 - i, [max(.9 - i, .15), max(4.8 - i, .15), max(4.8 - i, .15), max(.9 - i, .15)], 7)
    w1 = [well(q) for q in (0, .12, .35, .42, .42, .9)]; z1 = (0, -.03, -.25, -.5, -4.6, -5.1)
    w2 = [trg(q) for q in (0, .1, .25, .25)]; z2 = (0, -.03, -.2, -8)
    o = full(.5); p2, tri = fill2d([o, w1[0], w2[0]], 1.8)
    tp = [G(up(p2, top), tri, 0, [[tuple(p2[i] / 10) for i in t] for t in tri]), loft([up(a, top + b) for a, b in zip(w1, z1)], False, True, grid=1.8), loft([up(a, top + b) for a, b in zip(w2, z2)], False, True)]
    ob.add('body', join(sh, flat_panel(-W, W, y0, y1, 8, pf, 2.6), flat_panel(-W, W, y0, y1, 8, pb, 3, back=True), *tp), STEEL, ('box', (0, 1, 0)))
    # 연료창: 광택 테 + 연료통 + 유리
    ob.add('body', loft([front(win(a), 8 + b) for a, b in ((.0, -.3), (-.02, .06), (.06, .2), (.2, .26), (.34, .2), (.42, .06), (.42, -1.5), (.0, -1.5), (.0, -.3))], False, False), CHROME, ('box', (0, 1, 0)))
    ob.add('body', loft([front(win(.42), 6.6), front(win(.42), 7.3), front(win(.55), 7.62), front(win(.9), 7.78), front(win(1.5), 7.86)], True, True, grid=1.6), GLASS, ('box', (0, 1, 0)))
    ob.add('body', loft([front(win(.3), 6.05), front(win(.3), 6.3), front(win(.4), 6.35)], True, True, grid=2), RUBBER)
    ob.add('body', capsule((-5.0, 9.6, 6.6), (-5.0, 30.8, 6.6), .35, 8), CHROME)          # 창 안쪽 흡입관
    for x, y, b in ((-9.2, 53.4, 0), (9.2, 53.4, 0), (-9.2, 6.4, 1), (9.2, 6.4, 1), (-9.2, 53.4, 1), (9.2, 53.4, 1)):
        g = screw(2.3, .5, 'torx').rot('y', (x * 37 + y * 13) % 360).rot('x', 90).move(x, y, 7.4)
        if b: g.rot('y', 180).scale(-1, 1, 1)
        ob.add('body', g, CHROME, ('box', (1, 0, 0)))
    # 허리 띠
    ob.add('body', loft([up(full(a), y1 + b) for a, b in ((.6, .5), (.3, .5), (.22, .56), (.18, .8), (.22, 1.04), (.3, 1.1), (.6, 1.1), (.6, .5))], False, False), BRASS, ('own',))
    # 바닥: 주입 밸브 + 불꽃 조절 다이얼
    ob.add('body', lathe(fillet([(2.5, .3), (2.5, -.18), (1.5, -.18), (1.5, .05), (.75, .05), (.75, -.12), (0, -.12), (0, .3), (2.5, .3)][::-1], .1, 3), 28).move(8, 0, 0), BRASS)
    d = lathe(fillet([(0, .3), (4.2, .3), (4.2, -.35), (0, -.35)], .16, 3), 40)
    ob.add('body', boolean(d, [box(-3, 3, -1, -.12, -.45, .45, .03, 1)]).move(-5.5, 0, 0), RUBBER)
    # 노즐
    nx = -6.0
    ob.add('body', lathe(fillet([(2.5, 54.5), (4.4, 54.5), (4.4, 56.3), (3.9, 57.0), (3.9, 60.3), (3.3, 60.9), (2.55, 60.9), (2.3, 60.3), (2.3, 56.2), (2.5, 54.5)], .22, 3), 48).move(nx), BRASS, ('cyl', (nx, 0, 0), (0, 1, 0), 3.5))
    ring = lathe(fillet([(3.92, 57.4), (4.7, 57.4), (4.7, 58.9), (3.92, 58.9), (3.92, 57.4)], .22, 3), 48)
    hs = [lathe([(0, 3.5), (.34, 3.5), (.34, 4.6), (.5, 4.71), (.5, 5.2), (0, 5.2)], 12).rot('z', -90).rot('y', k * 36).move(0, 58.15) for k in range(10)]
    ob.add('body', boolean(ring, hs).move(nx), CHROME, ('cyl', (nx, 0, 0), (0, 1, 0), 4))
    t = np.arange(72) * 2 * PI / 72; rr = 1.55 + .5 * np.cos(6 * t); q = np.stack([rr * np.cos(t), rr * np.sin(t)], 1)   # 별 모양 버너
    ob.add('body', loft([up(circle(2.32, 72), 56.6), up(circle(2.32, 72), 59.3), up(circle(2.2, 72), 59.55), up(q * 1.02, 59.55), up(q * .96, 59.4), up(q * .9, 57.6)]).move(nx), BLADE)
    ob.add('body', lathe(fillet([(0, 57), (.5, 57), (.5, 59.2), (.25, 59.5), (0, 59.5)], .1, 2), 14).move(nx), BRASS)
    pth = fillet([(1.0, 54.8), (1.0, 60.2), (-.6, 61.6), (-2.6, 61.55)], 1.1, 5)
    ob.add('body', tube(np.column_stack([pth[:, 0], pth[:, 1], np.full(len(pth), 1.2)]), .32, 8), CHROME)                      # 점화 전극
    ob.add('body', capsule((1.0, 54.6, 1.2), (1.0, 57.6, 1.2), .85, 14), CERAMIC)
    # 방아쇠: 엄지 홈 + 미끄럼 방지 줄
    h = 14.6
    ts = lambda i: rrect(4.3 + i, 16.15 - i, -7.05 + i, 7.05 - i, [max(.8 - i, .15), max(4.8 - i, .15), max(4.8 - i, .15), max(.8 - i, .15)], 7)
    st = [(.2, 52.4), (0, 52.6), (0, top + h - 1.4)] + [(1.4 * (1 - math.cos(a)), top + h - 1.4 + 1.4 * math.sin(a)) for a in np.linspace(0, PI / 2, 6)[1:]]
    L = [up(ts(i), y) for i, y in st]; topl = ts(1.4)
    rib = []
    for k in range(6):
        x0 = 6.6 + k * 1.35; zz = 5.0 - max(0, k - 3) * .7
        rib.append(lambda i, x0=x0, zz=zz: rrect(x0 + i, x0 + .7 - i, -zz + i, zz - i, .34 - i, 4))
    pks = [pk([lift(r(0), 0), lift(r(.06), .16), lift(r(.16), .3), lift(r(.24), .36)]) for r in rib]
    rib = [r(0) for r in rib]
    p2, tri = fill2d([topl] + rib, 1.1)
    f = join(G(up(p2, top + h), tri), *[loft([np.stack([q[:, 0], top + h + q[:, 2], -q[:, 1]], 1) for q in p['loops']], False, True) for p in pks])
    g = join(loft(L, True, False), f)
    def dent(V):                         # 엄지가 닿는 오목면, 바깥쪽이 낮다
        V = V.copy(); k = np.clip((V[:, 1] - top - 4) / (h - 4), 0, 1) ** 2
        V[:, 1] -= k * (2.6 * ((V[:, 0] - 4.3) / 11.8) ** 1.4 + 1.3 * np.exp(-((V[:, 0] - 10) / 3.6) ** 2) * np.clip(1 - (V[:, 2] / 6.6) ** 2, 0, 1))
        return V
    ob.add('trigger', g.map(dent), RUBBER, ('box', (0, 0, 1)))
    ob.add('trigger', loft([up(ts(i), y) for i, y in ((.1, 61.4), (-.1, 61.5), (-.16, 61.75), (-.16, 62.2), (-.1, 62.45), (.1, 62.55), (.1, 61.4))], False, False), CHROME, ('own',))
    # 뚜껑: 노즐을 덮는 빈 껍데기
    cs = lambda i: rrect(-17 + i, 3.7 - i, -8 + i, 8 - i, [max(5.6 - i, .3), max(.9 - i, .2), max(.9 - i, .2), max(5.6 - i, .3)], 8)
    H = 78.0; lo = top + .35; R = 2.6
    st = [(1.1, H - 1.2), (1.1, lo + .3), (1.0, lo + .08), (.75, lo), (.35, lo), (.1, lo + .08), (0, lo + .35), (0, H - R)] + [(R * (1 - math.cos(a)), H - R + R * math.sin(a)) for a in np.linspace(0, PI / 2, 7)[1:]]
    slope = lambda V: np.column_stack([V[:, 0], V[:, 1] - np.clip((V[:, 1] - 66) / 12, 0, 1) * (1.6 * ((V[:, 0] - 3.7) / 20.7) ** 2), V[:, 2]])
    ob.add('cap', loft([up(cs(i), y) for i, y in st], True, True, grid=2.2).map(slope), STEEL, ('box', (0, 1, 0)))
    ob.add('cap', loft([up(cs(i), y) for i, y in ((.1, 61.4), (-.1, 61.5), (-.16, 61.75), (-.16, 62.2), (-.1, 62.45), (.1, 62.55), (.1, 61.4))], False, False), CHROME, ('own',))
    # 뚜껑 경첩
    for i, (a, b) in enumerate(((-4.3, -1.75), (-1.55, 1.55), (1.75, 4.3))):
        P = 'cap' if i == 1 else 'body'
        ob.add(P, lathe(fillet([(0, a), (1.15, a), (1.15, b), (0, b)], .2, 3), 22).rot('x', 90).move(-17.2, 60.6), CHROME)
    for s in (-1, 1):
        ob.add('body', lathe(fillet([(0, 0), (.6, 0), (.6, .3), (0, .45)], .12, 2), 16).rot('x', 90 * s).move(-17.2, 60.6, 4.25 * s), BRASS)
    ob.pinfo['cap'] = ((-17.2, 60.6, 0), (0, 0, 1))
    ob.anchor('flame', (nx, 61.2, 0)); ob.anchor('trigger', (10.2, 72.6, 0), (.25, 1, 0)); ob.anchor('grip', (0, 28, 0), (0, 0, 1))
    return ob


VIEWS['torch_lighter'] = [('closed', 28, 16, {}, {}), ('open', -30, 26, {'cap': 105, 'trigger': ('slide', 5)}, {}), ('macro', 25, 38, {'cap': 105}, dict(zoom=2.2, focus=(0, 0, 63))), ('bottom', 200, -22, {'cap': 40}, dict(floor=False))]


# ═══════════════════════════ 3. 기요틴 커터 ═══════════════════════════
def ellipse_arc(cx, cy, rx, ry, a0, a1, n):
    t = np.radians(np.linspace(a0, a1, n)); return np.stack([cx + rx * np.cos(t), cy + ry * np.sin(t)], 1)


@prop
def cutter_guillotine():
    ob = Obj('cutter_guillotine', budget=38000, ao_dist=14, lmin=1.2, thr=.04, lmax=6)
    TR = 11.9                            # 한쪽 날의 이동 거리
    ob.part('body'); ob.part('blade_left', (0, 0, 0), (1, 0, 0)); ob.part('blade_right', (0, 0, 0), (-1, 0, 0))
    HR = 10.75; rx, ry = 11.3, 14.2; cxc = 24.6; cxo = cxc + TR
    # 앞뒤 판: 위아래 레일이 길고 가운데가 고리 모양으로 파였다
    a = 47
    tr = ellipse_arc(cxc, 0, rx + .45, ry + .45, 180 - a, 180 + a, 25)          # 오른쪽 오목한 호 (위→아래)
    topa = np.array([(x, 20 - 2.6 * (abs(x) / 24) ** 2.6) for x in np.linspace(24.0, -24.0, 33)])
    tip = tr[0]
    right = [(24.6, 15.6, 1.3), (tip[0] + .8, tip[1] + .1, .7)]
    pts = [(x, y, 0) for x, y in topa[1:-1]]
    half = right[::-1]
    P = []
    P += [(24.4, 17.2, 1.3)] + pts + [(-24.4, 17.2, 1.3), (-24.9, 14.6, 1.0)]
    L = [(-x, y, 0) for x, y in tr]
    P += L + [(-24.9, -14.6, 1.0), (-24.4, -17.2, 1.3)] + [(-x, -y, 0) for x, y, _ in pts] + [(24.4, -17.2, 1.3), (24.9, -14.6, 1.0)] + [(x, y, 0) for x, y in tr[::-1]] + [(24.9, 14.6, 1.0)]
    # 모서리와 호가 만나는 곳도 둥글게
    outl = dedupe(fillet(P, 1.0, 6, closed=True))
    hole = circle(HR, 72)
    bez = lambda z: [lift(circle(q, 72), w) for q, w in ((14.2, 0), (14.05, -.03), (13.95, -.14), (13.9, -.35))]
    scr = [(-20.2, 16.1), (20.2, 16.1), (-20.2, -16.1), (20.2, -16.1)]
    spk = lambda x, y: pk([lift(circle(q, 20, x, y), w) for q, w in ((1.75, 0), (1.66, -.05), (1.62, -.15), (1.62, -.45))])
    for s in (1, -1):
        g = plate(outl, 0, 1.25, .32, holes=[hole], pockets=[spk(x, y) for x, y in scr] + (crest(0, 16.3, 2.75, .2, 12, .2, dots=False, n=5) if s > 0 else []), seg=3, grid=2.2, hb=.3)
        g.move(z=1.05)
        if s < 0: g.scale(-1, 1, -1)
        ob.add('body', g, STEEL, ('box', (1, 0, 0)))
        ob.add('body', lathe(fillet([(HR + .02, .75), (HR + .02, 1.38), (HR + 1.35, 1.38), (HR + 1.35, .9), (HR + .02, .75)], .16, 3), 72).rot('x', 90 * s).move(0, 0, 1.05 * s), BRASS, ('cyl', (0, 0, 0), (0, 0, 1), 11))
        for x, y in scr:
            ob.add('body', screw(3.1, .5, 'torx').rot('y', (x * 31 + y * 17) % 360).rot('x', 90 * s).move(x, y, 1.95 * s), BRASS)
    # 판 사이 간격쇠 (레일)
    core = boolean(plate(inset(outl, .38), -1.04, 1.04, .12, seg=1, grid=3), box(-40, 40, -15.95, 15.95, -3, 3, .1, 1))
    ob.add('body', core, RUBBER)
    # 날개: 손가락 고리 + 반달 날
    for part, s, z in (('blade_left', -1, .46), ('blade_right', 1, -.46)):
        c = cxo
        oo = circle(rx, 72, c, 0, ry); ii = circle(rx - 2.55, 72, c, 0, ry - 2.75)
        t = np.linspace(0, 2 * PI, 17)
        # 고리 단면: 손가락이 닿는 안쪽이 넓게 둥근 납작한 타원
        prof = []
        for q in t:
            f = .5 - .5 * math.cos(q); zz = 2.5 * np.sign(math.sin(q)) * abs(math.sin(q)) ** .62
            prof.append(front(oo * (1 - f) + ii * f, zz))
        ring = loft(prof, False, False)
        ob.add(part, ring.scale(s, 1, 1), CHROME, ('own',))
        # 고리 바깥쪽 고무 손잡이 띠와 문장
        # 날 뿌리판: 고리와 날을 잇는 납작한 틀
        fr = fillet([(c - 3.5, -12.5, .6), (c - 3.5, 12.5, .6), (c - 13.4, 15.9, 1.1), (c - 16.8, 15.9, 1.0), (c - 16.8, -15.9, 1.0), (c - 13.4, -15.9, 1.1)], 1, 4, closed=True)
        # 고리 안쪽은 비워야 한다 → 고리 타원으로 잘라낸다
        e = circle(rx - 1.2, 72, c, 0, ry - 1.3)
        frp = boolean(plate(fr, -.46, .46, .14, seg=2), loft([front(e, -3), front(e, 3)]))
        ob.add(part, frp.scale(s, 1, 1).move(z=z), BLADE, ('box', (0, 1, 0)))
        ed = 78; arc = ellipse_arc(0, 0, 11.35, 11.35, ed, -ed, 41)
        bl = [(c - 16.65, 15.6, .2)] + [(arc[0][0] - .2, 15.7, .8)] + [(x, y, 0) for x, y in arc] + [(arc[0][0] - .2, -15.7, .8), (c - 16.65, -15.6, .2)]
        B = fillet(bl, .8, 4, closed=True)
        B = resample(B, step=.8)
        if np.sum(B[:, 0] * np.roll(B[:, 1], -1) - np.roll(B[:, 0], -1) * B[:, 1]) < 0: B = B[::-1]
        cut = np.clip((11.9 - np.hypot(B[:, 0], B[:, 1])) / .3, 0, 1) * (B[:, 0] > 1.9) * np.sqrt(np.clip((11.3 - np.abs(B[:, 1])) / 3, 0, 1))
        # 한 면만 갈아 낸 날: 바깥면은 평평, 안쪽으로 1.9 mm 경사
        Lz = [(inset(B, .1), -.40), (inset(B, .02), -.38), (B, -.33 * np.ones(len(B))), (inset(B, .03 * cut + .0), -.33 + .04 * cut + (1 - cut) * .6), (inset(B, .10 + 1.8 * cut), .38 * np.ones(len(B)))]
        bg = loft([front(q, w) for q, w in Lz], True, True, grid=2.2)
        if z < 0: bg.scale(1, 1, -1)
        ob.add(part, bg.scale(s, 1, 1).move(z=z), BLADE, ('box', (0, 1, 0)), smooth=20)
        # 고리 위 음각 점 (손끝 위치 표시)
        for k in range(5):
            an = math.radians(-24 + 12 * k); r_ = .42 + .12 * (k == 2)
            ob.add(part, lathe(fillet([(0, -.3), (r_, -.3), (r_, .12), (0, .3)], .12, 3), 14).rot('x', 90).move(c + (rx - 1.27) * math.cos(an), (ry - 1.37) * math.sin(an), 2.42).scale(s, 1, 1), BRASS)
    ob.anchor('hole', (0, 0, 0), (0, 0, 1)); ob.anchor('ring_left', (-cxo, 0, 0), (0, 0, 1)); ob.anchor('ring_right', (cxo, 0, 0), (0, 0, 1))
    return ob


VIEWS['cutter_guillotine'] = [('open', 25, 48, {}, dict(lay=True)), ('closed', -20, 35, {'blade_left': ('slide', 11.9), 'blade_right': ('slide', 11.9)}, dict(lay=True)), ('mid', 10, 8, {'blade_left': ('slide', 6), 'blade_right': ('slide', 6)}, dict(lay=True)), ('macro', 35, 40, {'blade_left': ('slide', 5), 'blade_right': ('slide', 5)}, dict(lay=True, zoom=1.8, focus=(4, -2, 0)))]


# ═══════════════════════════ 4. V 컷 커터 ═══════════════════════════
@prop
def cutter_v():
    ob = Obj('cutter_v', budget=38000, ao_dist=16, lmin=1.2, thr=.04, lmax=6)
    TR = 22.0                            # 레버 이동 거리
    ob.part('body'); ob.part('lever', (0, 0, 0), (-1, 0, 0))
    T = 5.0                              # 몸통 반 두께
    # 옆모습: 가운데 허리가 들어간 둥근 몸
    s = np.linspace(0, 1, 25)
    X0, X1 = -19.5, 23.0
    topc = np.array([(X1 + (X0 - X1) * t, 17.2 - 2.4 * np.exp(-((X1 + (X0 - X1) * t - 8) / 8.5) ** 2) - .8 * max(0, ((X1 + (X0 - X1) * t) - 8) / 18) ** 2) for t in s])
    left = ellipse_arc(X0, 0, 9.0, topc[-1][1], 90, 270, 27)
    pts = [(x, y, 0) for x, y in topc[1:]] + [(x, y, 0) for x, y in left[1:-1]] + [(x, -y, 0) for x, y in topc[::-1][:-1]]
    pts = [(topc[0][0], topc[0][1], 2.2)] + pts + [(topc[0][0], -topc[0][1], 2.2)]
    outl = dedupe(fillet(pts, 2.2, 7, closed=True))
    CR = 12.6; n = 72
    circ = circle(CR, n)
    # 고양이눈: 두 호가 만나는 렌즈 (원과 같은 점 수)
    th = np.arange(n) * 2 * PI / n
    lx, ly = 11.4, 5.9
    lens = np.stack([lx * np.cos(th), ly * np.sign(np.sin(th)) * np.abs(np.sin(th)) ** 1.35], 1)
    lens *= (1 + 0 * th)[:, None]
    scr = [(-21.0, 8.8), (-21.0, -8.8), (18.9, 12.2), (18.9, -12.2)]
    spk = lambda x, y: pk([lift(circle(q, 20, x, y), w) for q, w in ((1.95, 0), (1.86, -.05), (1.82, -.15), (1.82, -.5))])
    F = 1.9
    for sd in (1, -1):
        loops = [circ, spk(*scr[0])]
        pks = [spk(x, y) for x, y in scr]
        eye = [lift(circle(CR, n), 0), lift(circle(CR - .12, n), -.03), lift(circle(CR - .3, n), -.16)]
        for t in np.linspace(0, 1, 7)[1:]:
            k = t ** .8
            eye.append(lift(circle(CR - .3, n) * (1 - k) + lens * k, -.16 - (F - .5) * math.sin(t * PI / 2)))
        eye += [lift(lens * A(.985, .97), -F + .22), lift(lens * A(.975, .955), -F)]
        p_eye = pk(eye, cap=False)
        orn = crest(18.35, 0, 3.7, .26, 12, .28) if sd > 0 else []
        g = plate(outl, 0, F, .7, pockets=pks + [p_eye] + orn, pockets0=[pk([lift(lens * A(.975, .955), 0)] * 2, cap=False)], seg=4, grid=2.4)
        g.move(z=T - F)
        if sd < 0: g.scale(1, 1, -1)
        ob.add('body', g, STEEL, ('box', (1, 0, 0)))
        ob.add('body', lathe(fillet([(CR - .02, -.5), (CR - .02, .12), (CR + .75, .22), (CR + 1.15, -.1), (CR + 1.15, -.5), (CR - .02, -.5)], .12, 3), n).rot('x', 90 * sd).move(0, 0, T * sd), BRASS, ('cyl', (0, 0, 0), (0, 0, 1), 13))
        for x, y in scr:
            ob.add('body', screw(3.5, .55, 'torx').rot('y', (x * 31 + y * 17) % 360).rot('x', 90 * sd).move(x, y, (T - .48) * sd), BRASS)
    # 가운데 심(고무 그립): 앞뒤 판 사이, 레버가 드나드는 오른쪽은 열려 있다
    q = [p for p in inset(outl, .45)]
    q = np.array(q)
    slot = fillet([(40, -9.6), (40, 9.6), (13.2, 9.6, .6), (13.2, 13.0, .8), (0, 13.9, 6), (-13.9, 9.5, 7), (-13.9, -9.5, 7), (0, -13.9, 6), (13.2, -13.0, .8), (13.2, -9.6, .6)], .6, 6, closed=True)
    core = boolean(plate(q, -(T - F) + .02, (T - F) - .02, .25, seg=2, grid=2.4), loft([front(slot, -9), front(slot, 9)]))
    notch = [lathe([(0, -4), (.55, -4), (.55, 4), (0, 4)], 14).rot('x', 90).move(x, (17.05 - 2.4 * math.exp(-((x - 8) / 8.5) ** 2) - .8 * max(0, (x - 8) / 18) ** 2) * w) for x in np.arange(-.6, 18, 1.9) for w in (1, -1)]
    ob.add('body', bevel(boolean(core, notch), .12, 1, 40), RUBBER, ('box', (1, 0, 0)))
    # 레버: 썰매 + 엄지판 + V 날
    sl = plate(fillet([(13.2, -9.3, .7), (47, -9.3), (47, 9.3), (13.2, 9.3, .7), (13.2, 6.7, .7), (30.5, 6.7, 1.6), (30.5, -6.7, 1.6), (13.2, -6.7, .7)], .5, 5, closed=True), -1.5, 1.5, .3, seg=2, grid=2.5)
    ob.add('lever', sl, CHROME, ('box', (1, 0, 0)))
    for y in (-3.4, 3.4):
        for w in (1, -1):
            ob.add('lever', lathe(fillet([(0, 0), (1.25, 0), (1.25, .3), (0, .6)], .2, 3), 22).rot('x', 90 * w).move(35.0, y, 1.45 * w), BRASS)
    pad = lambda i, w=0: rrect(45.6 + i, 56.2 - i, -13.6 + i, 13.6 - i, [max(1.6 - i, .3), max(6.2 - i, .3), max(6.2 - i, .3), max(1.6 - i, .3)], 7)
    st = rounded_stack(-4.6, 4.6, 1.7, 5)
    L = [front(pad(i), z) for i, z in st]
    ribs = [lambda i, k=k: rrect(47.7 + 1.55 * k + i, 48.45 + 1.55 * k - i, -9.6 + .5 * k + i, 9.6 - .5 * k - i, .36 - i, 4) for k in range(4)]
    gs = [loft(L, False, False)]
    for sgn in (1, -1):
        p2, tri = fill2d([pad(1.7)] + [r(0) for r in ribs], 1.8); f = G(front(p2, 4.6), tri)
        f = join(f, *[loft([front(r(a), 4.6 + b) for a, b in ((0, 0), (.06, .2), (.18, .36), (.25, .4))], False, True) for r in ribs])
        gs.append(f if sgn > 0 else f.scale(1, 1, -1))
    grip = join(*gs)
    ob.add('lever', grip.map(lambda V: np.column_stack([V[:, 0], V[:, 1], V[:, 2] * (1 - .20 * np.exp(-((V[:, 0] - 51.2) / 3.2) ** 2 - (V[:, 1] / 7) ** 2))])), RUBBER, ('box', (0, 1, 0)))
    ob.add('lever', loft([up(rrect(-13.7 + i, 13.7 - i, -4.75 + i, 4.75 - i, 1.6 - i * .5, 5), y) for i, y in ((.5, 0), (.1, .08), (0, .25), (0, .75), (.1, .92), (.5, 1.0))]).rot('z', -90).move(44.7), BRASS, ('box', (0, 1, 0)))
    # V 자로 접은 날: 앞날이 비스듬히 갈려 있다
    vh, vz = 5.7, 2.5
    sec = lambda k: np.array([(-vh, -vz + .1), (0, vz - k), (vh, -vz + .1), (vh, -vz + .1 + .62), (0, vz - k + .72), (-vh, -vz + .1 + .62)])
    base = [(-vh, -2.3), (-.35, 1.75), (.35, 1.75), (vh, -2.3), (vh, -1.75), (.28, 2.45), (-.28, 2.45), (-vh, -1.75)]
    S = fillet([(a, b, .12) for a, b in base], .12, 2, closed=True)
    if np.sum(S[:, 0] * np.roll(S[:, 1], -1) - np.roll(S[:, 0], -1) * S[:, 1]) > 0: S = S[::-1]
    lead = lambda y: 11.8 + .42 * np.abs(y)
    thin = S.copy(); mid = np.interp(np.abs(S[:, 0]), [0, vh], [2.1, -2.02]); thin[:, 1] = mid + (S[:, 1] - mid) * .06
    loops = []
    for q, dx in ((thin, 0), (thin * .3 + S * .7, 1.0), (S, 1.45)):
        loops.append(np.stack([lead(q[:, 0]) + dx, q[:, 0], q[:, 1]], 1))
    loops.append(np.stack([np.full(len(S), 18.0), S[:, 0], S[:, 1]], 1)); loops.append(np.stack([np.full(len(S), 33.0), S[:, 0], S[:, 1]], 1))
    ob.add('lever', loft(loops), BLADE, ('box', (1, 0, 0)), smooth=20)
    ob.anchor('hole', (0, 0, 0), (0, 0, 1)); ob.anchor('lever', (56.2, 0, 0), (1, 0, 0)); ob.anchor('grip', (-28.4, 0, 0), (-1, 0, 0))
    return ob


VIEWS['cutter_v'] = [('open', 25, 42, {}, dict(lay=True)), ('cut', -20, 30, {'lever': ('slide', 22)}, dict(lay=True)), ('back', 160, 30, {'lever': ('slide', 10)}, dict(lay=True)), ('macro', 20, 35, {'lever': ('slide', 14)}, dict(lay=True, zoom=1.8, focus=(2, 0, 0)))]


# ═══════════════════════════ 5. 가죽 케이스 ═══════════════════════════
def lobed(circles, k, n):
    """원 여러 개의 부드러운 합집합. 반환: out(d) = 안쪽으로 d 만큼 들어간 윤곽 (같은 점 수)."""
    C = np.array([c[:2] for c in circles]); R = np.array([c[2] for c in circles])

    def f(p):
        D = p[:, None] - C[None]; q = np.linalg.norm(D, axis=2); e = -(q - R) / k; m = e.max(1, keepdims=True)
        w = np.exp(e - m); s = w.sum(1); g = np.einsum('ij,ijk->ik', w / s[:, None], D / np.maximum(q, 1e-9)[..., None])
        return -k * (np.log(s) + m[:, 0]), g

    def proj(p, d, it=40):
        for _ in range(it):
            v, g = f(p); gg = np.maximum(np.sum(g*g, 1), .05); p = p - g * ((v + d) / gg)[:, None] * .8
        return p
    x1 = np.max(C[:, 0] + R)
    base = proj(resample(rrect(-x1, x1, -R.max(), R.max(), R.max() - .1, 20), 400), 0)
    base = proj(resample(base, n), 0)
    i = int(np.argmax(base[:, 0])); base = np.roll(base, -i, 0)       # 이음매는 오른쪽 끝
    return base, proj, f


def curved_wall(base, proj, f, ys, pockets=(), disp=None, grid=1.6):
    """윤곽 벽을 (둘레 s, 높이 y) 로 펼쳐 음각과 함께 채우고 다시 감는다."""
    n = len(base); Q = np.vstack([base, base[:1]]); s = np.concatenate([[0], np.cumsum(np.linalg.norm(np.diff(Q, axis=0), axis=1))]); L = s[-1]
    ys = np.asarray(ys, float)
    poly = np.concatenate([np.stack([s, np.full(n+1, ys[0])], 1), np.stack([np.full(len(ys)-2, L), ys[1:-1]], 1), np.stack([s[::-1], np.full(n+1, ys[-1])], 1), np.stack([np.zeros(len(ys)-2), ys[1:-1][::-1]], 1)])
    gx, gy = np.meshgrid(s[1:-1], ys[1:-1]); ex = np.stack([gx.ravel(), gy.ravel()], 1)
    loops = [poly]
    for p in pockets:
        loops.append(p['loops'][0][:, :2])
        if p.get('island'): loops.append(p['loops'][-1][:, :2])
    if pockets:                          # 음각 둘레는 잘게
        a = np.concatenate([l for l in loops[1:]]); lo, hi = a.min(0) - 1.5, a.max(0) + 1.5
        g = np.stack(np.meshgrid(np.arange(lo[0], hi[0], grid), np.arange(lo[1], hi[1], grid)), -1).reshape(-1, 2)
        ex = np.concatenate([ex[~((ex > lo) & (ex < hi)).all(1)], g])
    p2, tri = fill2d(loops, None, ex)
    G0 = join(G(front(p2, 0), tri, 0, [[tuple(p2[i] / 10) for i in t] for t in tri]), *[pocket_geo(p, 0, 1) for p in pockets])

    def bend(V):
        S, Y, D = V[:, 0], V[:, 1], -V[:, 2]
        if disp is not None:
            D = D + disp(S, Y)
        t = np.clip(S, 0, L); p = np.stack([np.interp(t, s, Q[:, k]) for k in range(2)], 1)
        p = proj(p, D)
        return np.stack([p[:, 0], Y, -p[:, 1]], 1)
    return G0.map(bend), L


def on_wall(base, proj, f):
    Q = np.vstack([base, base[:1]]); s = np.concatenate([[0], np.cumsum(np.linalg.norm(np.diff(Q, axis=0), axis=1))])

    def at(S, d=0):
        S = np.atleast_1d(S) % s[-1]; p = proj(np.stack([np.interp(S, s, Q[:, k]) for k in range(2)], 1), d); g = f(p)[1]
        g = g / np.linalg.norm(g, axis=1, keepdims=True)
        return p, g
    return at, s[-1]


def stitch(P, N, r=.42, sink=.5, seg=6, flat=.8):
    """바늘땀 하나: 가운데가 볼록하고 양끝이 구멍으로 들어간다."""
    n = len(P); t = np.linspace(0, 1, n); h = np.sin(PI * t) ** .55
    rr = r * (.55 + .45 * h)
    return tube(P + N * (h * (r * .55 + sink) - sink)[:, None], rr, seg, up0=N[0])


@prop
def leather_case():
    ob = Obj('leather_case', budget=42000, ao_dist=45, lmin=2.4, thr=.06, lmax=40)
    ob.part('bottom', occ=['bottom']); ob.part('top', (0, 118, 0), (0, 1, 0), occ=[])
    pt = 23.0; ro = 14.0
    circ = [(-pt, 0, ro), (0, 0, ro), (pt, 0, ro), (-pt / 2, 0, ro - 2.9), (pt / 2, 0, ro - 2.9)]
    base, proj, f = lobed(circ, .55, 116)
    at, L = on_wall(base, proj, f); lp = lambda d, y: up(proj(base.copy(), d), y)
    sm, H = 118.0, 190.0
    pitch = L / round(L / 4.0)
    # 옆 솔기의 세로 바느질 위치 (오른쪽 끝 s=0, 왼쪽 끝 s=L/2)
    sides = [3.4, L - 3.4, L / 2 - 3.4, L / 2 + 3.4]

    def soft(S, Y):                      # 손때 묻은 가죽의 약한 울렁임
        return .10 * np.sin(S * 2 * PI / L * 5 + Y * .07) * np.sin(Y * .11 + 1.3) + .06 * np.sin(S * 2 * PI / L * 7 + Y * .05)

    def groove_h(yc, w=.75, d=.42): return lambda S, Y: d * np.exp(-((Y - yc) / w) ** 2)

    def groove_v(S, Y): return sum(.32 * np.exp(-((S - q) / .8) ** 2) for q in sides) - .35 * (np.exp(-(np.minimum(S, L - S) / 1.5) ** 2) + np.exp(-((S - L / 2) / 1.5) ** 2))

    def rows(a, b, dense, step=5.5):
        y = list(np.linspace(a, b, max(2, int(round((b - a) / step))) + 1))
        for c in dense:
            y = [q for q in y if abs(q - c) > 2.0 or q in (y[0], y[-1])] + [c - 1.6, c - .8, c, c + .8, c + 1.6]
        return np.array(sorted(y))
    # ── 아래통
    yb = 5.0; ye = sm - 1.0; c1 = sm - 5.2
    fade = lambda Y, a, b: np.clip((Y - a) / 4, 0, 1) * np.clip((b - Y) / 1.2, 0, 1)
    dsp = lambda S, Y: (soft(S, Y) + groove_h(c1)(S, Y) + groove_v(S, Y)) * fade(Y, yb, ye)
    w, _ = curved_wall(base, proj, f, rows(yb, ye, [c1]), disp=dsp)
    a = np.linspace(0, PI / 2, 7)
    bot = loft([lp(5 * (1 - math.sin(q)), 5 * (1 - math.cos(q))) for q in a], True, False, grid=7)
    lip = loft([lp(d, y) for d, y in ((0, ye), (.12, sm - .45), (.45, sm - .1), (.9, sm), (1.65, sm), (1.85, sm + .25), (1.85, 139), (1.92, 139.6), (2.1, 139.8))], False, False)
    R = 11.1; holes = [circle(R + .15, 48, x, 0) for x in (-pt, 0, pt)]
    p2, tri = fill2d([proj(base.copy(), 2.1)] + holes, 3.0)
    ring = lambda x: loft([up(circle(R + d, 48, x, 0), y) for d, y in ((.15, 139.8), (.04, 139.65), (0, 139.3), (0, 6.5), (-1.5, 5.2))], False, True, grid=4)
    ob.add('bottom', join(w, bot, lip, G(up(p2, 139.8), tri), *[ring(x) for x in (-pt, 0, pt)]), LEATHER, ('box', (0, 1, 0)), smooth=50)
    for x in (-pt, 0, pt):               # 삼나무 안감
        ob.add('bottom', loft([up(circle(R + d, 48, x, 0), y) for d, y in ((.02, 6), (.02, 136.4), (-.05, 136.6), (-.3, 136.6), (-.38, 136.4), (-.38, 7), (-3, 6.6))], True, True), CEDAR, ('box', (0, 1, 0)))
    # ── 뚜껑
    y0 = sm + .5; ya = y0 + 1.0; yt = H - 9.0; c2 = y0 + 5.2
    dsp2 = lambda S, Y: (soft(S, Y + 9) + groove_h(c2)(S, Y) + groove_v(S, Y)) * np.clip((Y - ya) / 1.2, 0, 1) * np.clip((yt - Y) / 4, 0, 1)
    # 앞면 가운데(+z = 2D 의 -y)를 찾아 문장을 누른다
    q = at(np.linspace(0, L, 800))[0]; sc = np.linspace(0, L, 800)[np.argmin(np.hypot(q[:, 0], q[:, 1] + ro))]
    cr = crest(sc, 154, 10.2, .62, 12, .75)
    w, _ = curved_wall(base, proj, f, rows(ya, yt, [c2]), cr, dsp2, grid=1.7)
    dome = loft([lp(9 * (1 - math.cos(q)), yt + 9 * math.sin(q)) for q in np.linspace(0, PI / 2 * .93, 9)], False, True, grid=6)
    inn = loft([lp(d, y) for d, y in ((9, H - 2.6), (5, H - 4), (2.4, H - 7), (1.7, H - 11), (1.7, y0 + .5), (1.45, y0 + .12), (.9, y0), (.45, y0 + .08), (.12, y0 + .5), (0, ya))], True, False, grid=8)
    ob.add('top', join(w, dome, inn), LEATHER, ('box', (0, 1, 0)), smooth=50)
    # ── 실밥
    rng = np.random.default_rng(4)
    for part, yc, d in (('bottom', c1, .30), ('top', c2, .30)):
        for k in range(int(round(L / pitch))):
            S = np.linspace(k * pitch + .42, (k + 1) * pitch - .42, 5); p, g = at(S, d)
            tl = rng.normal(0, .05) + .13; yy = yc + np.linspace(-tl, tl, 5)
            ob.add(part, stitch(np.stack([p[:, 0], yy, -p[:, 1]], 1), np.stack([g[:, 0], 0 * S, -g[:, 1]], 1)), THREAD, ('own',), smooth=60)
    for part, a_, b_ in (('bottom', 7.5, c1 - 3.0), ('top', c2 + 3.0, yt - .5)):
        m = int(round((b_ - a_) / 4.0)); st = (b_ - a_) / m
        for S in sides:
            p, g = at(S, .22)
            for k in range(m):
                Y = np.linspace(a_ + k * st + .42, a_ + (k + 1) * st - .42, 5); tl = rng.normal(0, .04) + .1
                P = np.stack([np.full(5, p[0, 0]), Y, np.full(5, -p[0, 1])], 1); N = np.tile(A(g[0, 0], 0, -g[0, 1]), (5, 1)); T = np.cross(A(0, 1, 0), N[0])
                ob.add(part, stitch(P + T * np.linspace(-tl, tl, 5)[:, None], N), THREAD, ('own',), smooth=60)
    for i, x in enumerate((-pt, 0, pt)):
        ob.anchor('slot%d' % i, (x, 139.8, 0))
    ob.anchor('grip', (0, 60, ro), (0, 0, 1))
    return ob


VIEWS['leather_case'] = [('closed', 25, 14, {}, {}), ('open', -28, 30, {'top': ('slide', 45)}, {}), ('macro', 18, 12, {}, dict(zoom=2.2, focus=(0, -10, 135))), ('mouth', 15, 50, {}, dict(hide=('top',), zoom=1.8, focus=(0, 0, 130)))]


# ═══════════════════════════ 6. 나무 상자 ═══════════════════════════
def butt_hinge(ob, body, lid, x, y, z, w, h, mat=BRASS):
    """뒷면(-Z) 경첩: 다섯 마디. y = 이음선, z = 뒷면."""
    r = 1.7; zc = z - .9; e = np.linspace(-w / 2, w / 2, 6)
    for i in range(5):
        P = body if i % 2 == 0 else lid
        ob.add(P, lathe(fillet([(0, e[i] + .06), (r, e[i] + .06), (r, e[i+1] - .06), (0, e[i+1] - .06)], .22, 3), 22).rot('z', -90).move(x, y, zc), mat, ('cyl', (x, y, zc), (1, 0, 0), r))
    for s in (-1, 1):
        ob.add(body, lathe(fillet([(0, 0), (1.1, 0), (1.1, .5), (0, .9)], .2, 3), 16).rot('z', -90 * s).move(x + s * w / 2, y, zc), mat)
    for P, s in ((body, -1), (lid, 1)):
        sc = [(sx * w * .3, .58 * h) for sx in (-1, 1)] + [(0, .72 * h)]
        lf = plate(rrect(-w / 2, w / 2, .4, h, [.6, .6, 1.4, 1.4], 4), 0, .9, .22, seg=2, grid=4, pockets=[pk([lift(circle(q, 14, a, b), c) for q, c in ((1.55, 0), (1.45, -.06), (1.4, -.5))]) for a, b in sc])
        lf.rot('y', 180).move(x, 0, z + .12)
        if s < 0: lf.scale(1, -1, 1)
        ob.add(P, lf.move(y=y), mat)
        for a, b in sc:
            ob.add(P, screw(2.7, .45, 'slot').rot('y', (a * 41 + b * 7) % 180).rot('x', -90).move(x - a, y + s * b, z - .38), mat)


def corner_cap(cx, cy, cz, sx, sy, sz, R, size=15, th=.75, mat=BRASS):
    """모서리를 감싸는 세 면 장식 (안쪽 모서리 반지름 R). 결과는 월드 좌표."""
    k = size + 6
    out = box(-k, th, -k, th, -k, th, R * .6 + th * .7, 2, r=R + th); inn = box(-k * 2, 0, -k * 2, 0, -k * 2, 0, R * .6, 2, r=R)
    # 세 면이 각각 호로 끝나는 모양: 모서리 중심의 구
    t = np.linspace(-PI / 2, PI / 2, 15); sp = lathe([(size * math.cos(a), size * math.sin(a)) for a in t], 40)
    g = boolean(boolean(out, sp, 'INTERSECT'), inn)
    g = bevel(g, .2, 1, 50)
    g.scale(sx, sy, sz).move(cx, cy, cz)
    return g


def nail(p, n, d=1.8, h=.55):
    g = lathe([(0, -.4), (d/2, -.4), (d/2, 0), (d/2*.86, h*.45), (d/2*.5, h*.86), (0, h)], 10)
    n = A(*n); x = np.cross(n, A(.3, .5, .8)); x /= np.linalg.norm(x)
    return g.basis(p, x, n, np.cross(x, n))


def finger_board(x0, x1, y0, y1, th, nf, first, z0, tabs=True):
    """양끝이 손가락 짜임인 널판 (XY). first = 맨 아래 칸이 튀어나오는가."""
    e = np.linspace(y0, y1, nf + 1); pr, pl = [], []
    for i in range(nf):
        o = (i % 2 == 0) == first
        pr += [(x1 if o else x1 - th, e[i]), (x1 if o else x1 - th, e[i+1])]
        pl += [(x0 if o else x0 + th, e[i]), (x0 if o else x0 + th, e[i+1])]
    P = pr + pl[::-1]
    return plate(fillet(P, .4, 2, closed=True), z0, z0 + th, .4, seg=2, grid=16)


def ring_loft(half_w, half_d, prof, r, n=6, cx=0, cz=0):
    """사각 고리: prof = (안쪽 이동, y) 닫힌 윤곽."""
    return loft([up(rrect(cx - half_w + i, cx + half_w - i, -cz - half_d + i, -cz + half_d - i, max(r - i, .25), n), y) for i, y in prof], False, False)


def mitre(ring, hw, hd, ylo, yhi, gap=.05):
    """고리를 45도로 네 조각 낸다 → (앞, 뒤, 왼, 오른). 결이 조각 방향을 따른다."""
    out = []; e = 40
    for (ax, s) in (('z', 1), ('z', -1), ('x', -1), ('x', 1)):
        W, D = (hw, hd) if ax == 'z' else (hd, hw)       # 바깥 변 길이 방향 반폭, 깊이 반폭
        dd = min(hw, hd) - .5
        q = np.array([(-W - e, D + e), (-(W - dd), D - dd), (W - dd, D - dd), (W + e, D + e)]) + 0
        q = np.array([(x - np.sign(x) * gap, d) for x, d in q])
        P = np.array([(x, s * d) for x, d in q]) if ax == 'z' else np.array([(s * d, x) for x, d in q])
        P2 = ccw(np.column_stack([P[:, 0], -P[:, 1]]))
        out.append(boolean(ring, loft([up(P2, ylo - 5), up(P2, yhi + 5)]), 'INTERSECT'))
    return out


SERIF = 'C:/Windows/Fonts/georgia.ttf'


def foil(ob, part, items, frame, y=.14):
    """금박 인쇄 조각을 붙인다: items = [(G in XY, 위치 x, y)], frame(G) → 월드."""
    for g, x, yy, m in items:
        ob.add(part, frame(g.move(x, yy, y)), m, ('box', (1, 0, 0)), smooth=30)


def flat_print(loops, z=.0):
    p2, tri = fill2d(loops); return G(front(p2, z), tri)


def crest_print(R, rays=16, w=None, h=None, dots=True, n=6):
    """도드라진 불꽃 문장 (금박 엠보싱용, 바닥은 열려 있다)."""
    return join(*[pocket_geo(p, 0, 1) for p in crest(0, 0, R, -(h or R * .035), rays, w, n=n, dots=dots)])


@prop
def wood_box():
    ob = Obj('wood_box', budget=41000, ao_dist=90, lmin=5, thr=.05, lmax=45)
    W, D = 114.5, 88.0; th = 6.5; y0, y1 = 4.0, 50.0
    hz = -D - .9
    ob.part('body', occ=['body', 'sheet']); ob.part('lid', (0, 50.2, hz), (-1, 0, 0), occ=['lid']); ob.part('sheet', (0, 31, 0), (0, 1, 0), occ=['body', 'sheet']); ob.part('ribbon', (0, 31, 0), (0, 1, 0), occ=['body', 'sheet']); ob.part('print', (0, 50.2, hz), (-1, 0, 0), occ=['lid'])
    # 짜임 널판 네 장과 밑판
    f = finger_board(-W, W, y0, y1, th, 7, True, 0)
    ob.add('body', f.copy().move(z=D - th), WOOD, ('box', (1, 0, 0))); ob.add('body', f.copy().rot('y', 180).move(z=-D + th), WOOD, ('box', (1, 0, 0)))
    s = finger_board(-D, D, y0, y1, th, 7, False, 0)
    ob.add('body', s.copy().rot('y', 90).move(x=W - th), WOOD, ('box', (0, 0, 1))); ob.add('body', s.copy().rot('y', -90).move(x=-W + th), WOOD, ('box', (0, 0, 1)))
    ob.add('body', loft([up(rrect(-W-1.5+i, W+1.5-i, -D-1.5+i, D+1.5-i, 2.2 - min(i, 1.9), 6), y) for i, y in ((1.2, 0), (.35, .3), (0, 1.0), (0, 2.6), (.35, 3.5), (1.3, 4.02), (th + 3, 4.02), (th + 3, 5.4))], True, True, grid=30), WOOD, ('box', (1, 0, 0)))
    # 삼나무 안벽 (이음 턱이 위로 4.5 mm 나온다)
    iw, id_ = W - th - .15, D - th - .15; lt = 2.2; ly = 54.4
    lin = ring_loft(iw, id_, [(0, 5), (0, ly - .7), (.25, ly - .2), (.8, ly), (lt - .8, ly), (lt - .25, ly - .2), (lt, ly - .7), (lt, 5), (0, 5)], .6, 3)
    nt = lathe([(0, -9), (13, -9), (13, 9), (0, 9)], 40).rot('x', 90).scale(1, .62, 1).move(0, ly + 2.2, id_)
    pcs = mitre(boolean(lin, nt), iw, id_, 0, 60)
    for i, p in enumerate(pcs):
        ob.add('body', p, CEDAR, ('box', (1, 0, 0) if i < 2 else (0, 0, 1)), smooth=30)
    ob.add('body', box(-iw, iw, 5.3, 6.6, -id_, id_, .1, 1, grid=26), CEDAR, ('box', (1, 0, 0)))
    # 칸막이 시트: 얇은 삼나무 한 장
    sw, sd = iw - lt - .35, id_ - lt - .35
    o = fillet([(-sw, -sd, 1), (-9, -sd, .5), (-6, -sd + 5, 3), (6, -sd + 5, 3), (9, -sd, .5), (sw, -sd, 1), (sw, sd, 1), (-sw, sd, 1)], 1, 5, closed=True)
    sh = plate(o, 29.9, 31.0, .22, seg=1, grid=17).basis((0, 0, 0), (1, 0, 0), (0, 0, -1), (0, 1, 0))
    sh.map(lambda V: V + np.stack([0*V[:, 0], .28 * np.sin(V[:, 0] * .045 + 1) * np.sin(V[:, 2] * .03), 0*V[:, 0]], 1))
    ob.add('sheet', sh, CEDAR, ('box', (0, 0, 1)))
    # 시가를 들어 올리는 리본
    zi = id_ - lt
    path = fillet([(-52, 31.55), (zi - 1.0, 31.75, 3), (zi - .5, 53.0, 1.6), (zi - 9, 53.7, 5), (zi - 21, 52.9)], 2, 6)
    path = resample(path, 34, closed=False)
    T = np.gradient(path, axis=0); T /= np.linalg.norm(T, axis=1, keepdims=True); Nn = np.stack([-T[:, 1], T[:, 0]], 1)
    x0 = 31.7; hw = 4.6
    rb = []
    for i, (p, n) in enumerate(zip(path, Nn)):
        sec = rrect(-hw, hw, -.17, .17, .16, 2); wv = .12 * math.sin(i * .6)
        rb.append(np.array([(x0 + a + wv + (.35 * (i - 40) * a / hw * 0), p[1] + n[1] * b, p[0] + n[0] * b) for a, b in sec]))
    ob.add('ribbon', loft(rb), VELVET, ('box', (0, 0, 1)))
    # 뚜껑: 속이 파인 판, 윗모서리 몰딩
    yl = 50.4; yt = 60.0
    pr = [(0, yl + .35), (0, 55.6), (.25, 56.1), (.9, 56.3), (1.15, 56.6), (1.3, 57.3), (1.8, 58.4), (2.7, 59.3), (3.9, 59.85), (5.2, yt)]
    outer = [up(rrect(-W + i, W - i, -D + i, D - i, max(1.8 - i, .4), 5), y) for i, y in pr]
    rw = 8.6
    inner = [up(rrect(-W + i, W - i, -D + i, D - i, max(1.8 - i, .4), 5), y) for i, y in ((rw + .6, 55.9), (rw, 55.4), (rw, yl + .4), (rw - .35, yl), (.4, yl), (0, yl + .35))]
    top = rrect(-W + 5.2, W - 5.2, -D + 5.2, D - 5.2, .4, 5)
    fr = lambda a, r: rrect(-W + 12 + a, W - 12 - a, -D + 12 + a, D - 12 - a, r, 6)
    pks = [groove(fr(0, 6), fr(1.1, 4.9), .5, mat=BRASS, n=5)] + crest(0, 0, 27, .8, 16, 1.45, mat=BRASS)
    p2, tri = fill2d([top] + [q for p in pks for q in ([p['loops'][0][:, :2]] + ([p['loops'][-1][:, :2]] if p['island'] else []))], 14)
    tp = join(G(front(p2, 0), tri), *[pocket_geo(p, 0, 1) for p in pks]).basis((0, yt, 0), (1, 0, 0), (0, 0, -1), (0, 1, 0))
    g = join(loft(outer, False, False), loft(inner, True, False, grid=20)).m(WOOD); tp.FM = [WOOD if m == 0 else m for m in tp.FM]
    ob.add('lid', join(g, tp), None, ('box', (1, 0, 0)))
    # 뚜껑 안쪽: 삼나무 판 + 액자 + 라벨
    ci = 55.9
    ob.add('lid', box(-W + rw + .3, W - rw - .3, ci - .75, ci + .3, -D + rw + .3, D - rw - .3, .15, 1, grid=20), CEDAR, ('box', (1, 0, 0)))
    lw, ld = 84.0, 56.0; ys = ci - .75
    fpr = [(0, ys + .1), (0, ys - .7), (.3, ys - 1.15), (1.0, ys - 1.35), (1.7, ys - 1.2), (2.2, ys - .85), (2.9, ys - .8), (3.4, ys - 1.0), (3.9, ys - .85), (4.2, ys - .45), (4.2, ys + .1), (0, ys + .1)]
    for i, p in enumerate(mitre(ring_loft(lw + 4, ld + 4, fpr, .3, 2), lw + 4, ld + 4, 40, 70)):
        ob.add('lid', p, BRASS, ('box', (1, 0, 0) if i < 2 else (0, 0, 1)), smooth=40)
    # 라벨: 뚜껑을 열고 앞에서 볼 때 바로 읽힌다. u=+X, v=0 이 위(앞 모서리 +Z)
    ob.add('lid', box(-lw, lw, ys - .35, ys + .05, -ld, ld, .05, 1, grid=16), PRINT, ('fit', (-lw, 0, ld), (2 * lw, 0, 0), (0, 0, -2 * ld)))
    inv = lambda g: g.basis((0, ys - .35, 0), (1, 0, 0), (0, 0, 1), (0, -1, 0))
    band = lambda a, w, r, h=.0: pocket_geo(groove(rrect(-lw + a, lw - a, -ld + a, ld - a, r, 5), rrect(-lw + a + w, lw - a - w, -ld + a + w, ld - a - w, max(r - w, .2), 5), -h - .01, n=4), 0, 1)
    foil(ob, 'print', [(band(5, 1.2, 5, .35), 0, 0, BRASS), (band(7.4, .4, 3.4), 0, 0, RED), (crest_print(24, 16, 1.5, None, True, 5), 0, 13, BRASS),
                       (text('SEOLBIT', 17, 0, SERIF), 0, -20.5, RED), (text('HECHO A MANO', 6.4, 0, SERIF), 0, -35, BRASS),
                       (flat_print([rrect(-34, 34, -.25, .25, .2, 2)]), 0, -29.4, BRASS)], inv)
    for sx in (-1, 1):
        foil(ob, 'print', [(crest_print(9, 8, .7, None, True, 4), sx * 58, 16, BRASS), (crest_print(6, 10, .45, None, False, 4), sx * 45, 36, RED)], inv)
    # 황동 모서리
    for sx in (-1, 1):
        for sz in (-1, 1):
            c = corner_cap(sx * (W + 1.5), 0, sz * (D + 1.5), sx, -1, sz, 1.9, 15)
            ob.add('body', c, BRASS, ('box', (1, 0, 0)))
            c = corner_cap(sx * W, yt, sz * D, sx, 1, sz, 1.6, 15)
            ob.add('lid', c, BRASS, ('box', (1, 0, 0)))
            for P, X, Y, Z, sy in (('body', W + 1.5, 0, D + 1.5, -1), ('lid', W, yt, D, 1)):
                ob.add(P, nail((sx * (X - 7), Y - sy * 5.6, sz * (Z + .72)), (0, 0, sz)), BRASS); ob.add(P, nail((sx * (X + .72), Y - sy * 5.6, sz * (Z - 7)), (sx, 0, 0)), BRASS)
                if P == 'lid': ob.add(P, nail((sx * (X - 7), Y + .72, sz * (Z - 7)), (0, 1, 0)), BRASS)
    for x in (-68, 68):
        butt_hinge(ob, 'body', 'lid', x, 50.2, -D, 30, 9)
    # 앞 잠금쇠: 뚜껑의 혀가 몸통의 단추에 걸린다
    P = lambda pts, r, z0, z1, **k: plate(fillet(pts, r, 6, closed=True), z0, z1, .28, seg=3, grid=3, **k)
    ob.add('body', P([(-9, 27, 2.5), (9, 27, 2.5), (9, 45.5, 2.5), (-9, 45.5, 2.5)], 2, D - .1, D + 1.0), BRASS)
    ob.add('lid', P([(-9, 51.4, 1.0), (9, 51.4, 1.0), (9, 55.4, 1.2), (-9, 55.4, 1.2)], 2, D - .1, D + 1.0), BRASS)
    tng = P([(-6.2, 53.8, 1.5), (-6.2, 40, 4), (-5.6, 32.0, 5.4), (5.6, 32.0, 5.4), (6.2, 40, 4), (6.2, 53.8, 1.5)], 2, D + 1.35, D + 2.55, holes=[circle(2.75, 28, 0, 37.6)], pockets=crest(0, 45.6, 4.4, .3, 8, .36, dots=False, n=4))
    ob.add('lid', tng, BRASS, ('box', (0, 1, 0)))
    ob.add('lid', lathe(fillet([(0, -7.4), (1.35, -7.4), (1.35, 7.4), (0, 7.4)], .4, 3), 20).rot('z', 90).move(0, 53.8, D + 1.75), BRASS, ('cyl', (0, 53.8, D + 1.75), (1, 0, 0), 1.3))
    kn = [(0, 0), (2.2, 0), (2.2, 1.6), (1.75, 2.0), (1.75, 2.9), (2.9, 3.5), (3.3, 4.4), (3.0, 5.4), (2.0, 6.1), (0, 6.3)]
    ob.add('body', lathe(fillet(kn, .5, 2), 26).rot('x', 90).move(0, 37.6, D + .5), BRASS, ('cyl', (0, 37.6, D), (0, 0, 1), 3))
    for a, b in ((-6.9, 29.1), (6.9, 29.1), (-6.9, 43.4), (6.9, 43.4)):
        ob.add('body', screw(2.4, .4, 'slot').rot('y', (a * 41 + b * 7) % 180).rot('x', 90).move(a, b, D + .95), BRASS)
    pit = 2 * (iw - lt) / 10
    for i in range(10):
        ob.anchor('slot%d' % i, ((i - 4.5) * pit, 31.0, 0), (0, 0, 1))
    ob.anchor('latch', (0, 37.6, D + 6), (0, 0, 1))
    return ob


VIEWS['wood_box'] = [('closed', 28, 28, {}, {}), ('open', 22, 34, {'lid': 102, 'print': 102}, {}), ('macro', -20, 24, {}, dict(zoom=2.6, focus=(0, -88, 40))), ('back', 208, 22, {'lid': 70, 'print': 70}, {})]


# ═══════════════════════════ 눈금판 (습도계) ═══════════════════════════
NEEDLE_SWEEP = 270.0      # 0~100 % 가 덮는 각도. 바늘의 기본 자세는 50 % (똑바로 위)


def dial_unit(ob, body, R, frame, hands='needle', prt='print', depth=5.0, knurled=False, n=88):
    """반지름 R(보이는 눈금판)의 계기. 지역 좌표: 앞 = +Z, 눈금판 면 z=0. frame(G) → 월드."""
    cylz = lambda g: g.rot('x', 90)
    add = lambda P, g, m, uv=('box', (1, 0, 0)), **k: ob.add(P, frame(g), m, uv, **k)
    # 눈금판: uv 0..1 (v=0 이 위)
    d = lathe(fillet([(0, -.8), (R + .6, -.8), (R + .6, 0), (R * .55, 0), (0, 0)], .05, 1), n).rot('x', 90)
    P = frame(G(A((-R, R, 0), (R, R, 0), (-R, -R, 0)).reshape(3, 3), [])).V
    add(body, d, PRINT, ('fit', tuple(P[0]), tuple(P[1] - P[0]), tuple(P[2] - P[0])))
    # 테: 계단 + 둥근 어깨
    e = R * .12 + 1.6
    pr = [(R + .5, -1.5), (R + .5, .8), (R - .1, 1.3), (R - .1, 2.0), (R + e * .25, depth * .8), (R + e * .45, depth), (R + e * .8, depth), (R + e, depth * .72), (R + e, depth * .25), (R + e + .6, 0), (R + e + .6, -1.5), (R + .5, -1.5)]
    add(body, lathe(fillet(pr, .55, 2 if n < 80 else 3), n).rot('x', 90), BRASS, ('own',))
    if knurled:
        kl = knurl(R + e + .28, depth * .17, 80, 2, .36, 2, .15); q = [k * A(.985, 1, .985) for k in kl]
        add(body, loft([q[0]] + kl + [q[-1], q[0]], False, False).rot('x', 90).move(z=depth * .47), BRASS, smooth=24)
    # 볼록 유리
    gl = [(0, 0)]; hh = R * .07 + .8; t = np.linspace(0, 1, 7)
    top = [((R + .05) * (1 - a), 2.3 + hh * (1 - (1 - a) ** 2)) for a in t]; bot = [(R * a + .05 * a, 1.6 + hh * (1 - a ** 2)) for a in t]
    add(body, lathe(bot + top, n).rot('x', 90), GLASS)
    # 인쇄: 눈금, 숫자, 적정 구간
    z = .12; pol = lambda v, r: (r * math.sin(math.radians((v - 50) * NEEDLE_SWEEP / 100)), r * math.cos(math.radians((v - 50) * NEEDLE_SWEEP / 100)))
    gs = []; f = R / 35
    for v in range(0, 101, 2):
        big = v % 10 == 0; w = (.42 if big else .2) * f; r0 = R * (.80 if big else .85); r1 = R * .90
        x, y = pol(v, 1); u = A(x, y); q = A(y, -x)
        gs.append(G([(*(u * r0 - q * w), z), (*(u * r0 + q * w), z), (*(u * r1 + q * w), z), (*(u * r1 - q * w), z)], [(0, 1, 2, 3)]))
    add(prt, join(*gs), RUBBER)

    def arc(v0, v1, r0, r1, m):
        k = max(3, int(abs(v1 - v0) / 1.2)); vs = np.linspace(v0, v1, k + 1)
        V = [(*pol(v, r0), z) for v in vs] + [(*pol(v, r1), z) for v in vs]
        add(prt, G(V, [(i + 1, i, k + 1 + i, k + 2 + i) for i in range(k)]).flip(), m)
    arc(0, 100, R * .905, R * .92, RUBBER); arc(65, 72, R * .925, R * .965, RED)
    for v in range(0, 101, 10):
        x, y = pol(v, R * .68)
        add(prt, text(str(v), 6.4 * f, 0, SERIF).move(x, y, z), RUBBER, smooth=30)
    add(prt, text('% RH', 4.4 * f, 0, SERIF).move(0, -R * .36, z), RUBBER)
    add(prt, text('HYGROMETER', 2.9 * f, 0, SERIF, 1).move(0, -R * .52, z), RUBBER)
    add(prt, crest_print(R * .16, 12, R * .011, None, True, 4).move(0, R * .33, z), BRASS)
    # 바늘
    w = R * .035
    nd = [(-w * .55, -R * .24, w * .5), (-w * 1.5, -R * .30, w), (-w * 1.2, -R * .36, w), (w * 1.2, -R * .36, w), (w * 1.5, -R * .30, w), (w * .55, -R * .24, w * .5), (w * .8, 0, w), (w * .32, R * .74, 0), (0, R * .82, w * .1), (-w * .32, R * .74, 0), (-w * .8, 0, w)]
    add(hands, plate(dedupe(fillet(nd, .3, 3, closed=True), .02), .95, 1.35, .05, seg=1), RED)
    add(hands, lathe(fillet([(0, .85), (R * .065, .85), (R * .065, 1.75), (R * .03, 2.0), (0, 2.0)], .2, 3), 28).rot('x', 90), BRASS)
    add(body, lathe([(0, 0), (R * .025, 0), (R * .025, .9), (0, .9)], 14).rot('x', 90), BRASS)


# ═══════════════════════════ 7. 휴미더 ═══════════════════════════
@prop
def humidor():
    ob = Obj('humidor', budget=41000, ao_dist=130, lmin=7, thr=.05, lmax=60)
    W, D = 190.0, 118.0; th = 10.5; sm = 92.0; hz = -D - .9
    dc = (0, 41.0, D + .6)
    ob.part('body', occ=['body']); ob.part('lid', (0, sm + .2, hz), (-1, 0, 0), occ=['lid']); ob.part('tray', (0, 66, 0), (0, 1, 0), occ=['body', 'tray'])
    ob.part('needle', dc, (0, 0, -1), occ=[]); ob.part('print', dc, (0, 0, 0), occ=['body'])
    RC = 5.0
    # 몸통: 큰 라운드 모서리의 광택 무늬목, 윗단 황동 상감 줄
    iny = 80.0
    pr = [(7, 3.0), (3.6, 3.0), (3.2, 3.3), (3.2, 5.2), (2.6, 6.0), (.9, 6.6), (.25, 7.2), (0, 8.4), (0, iny), (0, iny + 1.6), (0, sm - 1.0), (.25, sm - .3), (.9, sm), (th - .2, sm), (th - .2, 12), (th + 20, 12), (7, 8), (7, 3.0)]
    # 단면을 닫힌 고리로 두면 바닥이 비므로 바닥판을 따로 넣는다
    g = loft([up(rrect(-W + i, W - i, -D + i, D - i, max(RC - i, .3), 7), y) for i, y in pr[:15]], False, False)
    g = join(g, cap(up(rrect(-W + 7, W - 7, -D + 7, D - 7, .3, 7), 3.0)[::-1], 40), cap(up(rrect(-W + th - .2, W - th + .2, -D + th - .2, D - th + .2, .3, 7), 12), 40))
    g.FM = [WOOD] * len(g.F)
    ob.add('body', g, WOOD, ('box', (1, 0, 0)), smooth=45)
    inl = lambda P, y, i=0.0, h=1.3: ob.add(P, ring_loft(W - i, D - i, [(.4, y), (-.03, y), (-.06, y + .1), (-.06, y + h - .1), (-.03, y + h), (.4, y + h), (.4, y)], RC, 7), BRASS, ('own',))
    inl('body', iny); inl('body', 11.0)
    for sx in (-1, 1):                   # 황동 발
        for sz in (-1, 1):
            ob.add('body', lathe(fillet([(0, 3.4), (8.4, 3.4), (9, 1.6), (7.6, .5), (7.0, .5), (7.0, 0), (0, 0)], .5, 2), 26).move(sx * (W - 20), 0, sz * (D - 20)), BRASS)
    # 삼나무 안벽
    iw, id_, lt = W - th, D - th, 3.4; ly = sm + 5.0
    lin = ring_loft(iw, id_, [(0, 10), (0, ly - .9), (.3, ly - .25), (1.0, ly), (lt - 1.0, ly), (lt - .3, ly - .25), (lt, ly - .9), (lt, 10), (0, 10)], .5, 2)
    for i, p in enumerate(mitre(lin, iw, id_, 0, 110)):
        ob.add('body', p, CEDAR, ('box', (1, 0, 0) if i < 2 else (0, 0, 1)), smooth=30)
    ob.add('body', box(-iw, iw, 11.5, 13.5, -id_, id_, .15, 1, grid=45), CEDAR, ('box', (1, 0, 0)))
    # 받침 턱(트레이가 얹힌다)과 가습기
    for s in (-1, 1):
        ob.add('body', box(s * (iw - lt - 2.5) - 2.6, s * (iw - lt - 2.5) + 2.6, 13.4, 61.0, -id_ + lt, id_ - lt, .5, 2, grid=20), CEDAR, ('box', (0, 0, 1)))
    ob.add('body', box(-60, 60, 13.4, 31, -22, 22, 1.6, 3, grid=20, r=5), RUBBER)
    for k in range(9):
        ob.add('body', box(-44 + k * 11 - 2.2, -44 + k * 11 + 2.2, 30.4, 31.5, -15, 15, .4, 2), BRASS, ('box', (0, 0, 1)))
    # 트레이: 테두리 + 가운데 칸막이 + 시가 골
    tw, td = iw - lt - .9, id_ - lt - .9; wt = 3.2; ty = 61.3; top = 80.0
    tr = ring_loft(tw, td, [(0, ty), (0, top - .8), (.25, top - .2), (.8, top), (wt - .8, top), (wt - .25, top - .2), (wt, top - .8), (wt, ty), (0, ty)], .8, 3)
    cut = [box(s * tw - 9, s * tw + 9, top - 9, top + 9, -24, 24, 6, 5, grid=None) for s in (-1, 1)]
    for i, p in enumerate(mitre(boolean(tr, cut), tw, td, 40, 100)):
        ob.add('tray', p, CEDAR, ('box', (1, 0, 0) if i < 2 else (0, 0, 1)), smooth=30)
    dv = 2.6
    ob.add('tray', box(-dv, dv, ty + .2, top - 1.0, -td + wt - .1, td - wt + .1, .7, 2, grid=20), CEDAR, ('box', (0, 0, 1)))
    half = tw - wt - dv; pit = half / 8; fy = 66.0
    for s in (-1, 1):
        xs, ys = [], []
        for k in range(8):
            u = np.linspace(-1, 1, 9); r = 12.5; a = u * (pit / 2 - .55)
            xs += list(dv + pit * (k + .5) + a); ys += list(fy + r - np.sqrt(r * r - a * a))
        crown = np.stack([xs, ys], 1); crown = crown[::-1]
        sec = np.concatenate([[(dv - .4, ty + .4), (tw - wt + .4, ty + .4)], [(tw - wt + .4, crown[0][1])], crown, [(dv - .4, crown[-1][1])]])
        sec = ccw(np.stack([sec[:, 0], sec[:, 1]], 1)); zz = np.linspace(-td + wt - .2, td - wt + .2, 8)
        g = loft([front(sec, z) for z in zz])
        if s < 0: g.scale(-1, 1, 1)
        ob.add('tray', g, CEDAR, ('box', (0, 0, 1)), smooth=30)
    # 뚜껑: 연귀 맞춤 나무 틀 + 유리
    H = 120.0; ow = 34.0; y0 = sm + .4; ye = 116.2
    pr = [(0, y0 + .9), (0, 111.0), (.35, 113.0), (1.5, 115.2), (3.4, 116.9), (6.0, 118.0), (9.0, 118.6), (ow - 6.5, 119.6), (ow - 4.5, 119.9), (ow - 3.2, 119.7), (ow - 2.3, 118.9), (ow - .6, 116.0), (ow, 115.2), (ow, 108.6), (ow - .8, 107.8), (th + lt + 1.2, 107.8), (th + lt + .4, 107.0), (th + lt + .4, 99.4), (th - .6, 99.4), (th - .6, y0 + .9), (th - .9, y0 + .2), (th - 1.5, y0), (.9, y0), (.25, y0 + .3), (0, y0 + .9)]
    fr = ring_loft(W, D, pr, RC, 7)
    for i, p in enumerate(mitre(fr, W, D, 60, 160)):
        ob.add('lid', p, WOOD, ('box', (1, 0, 0) if i < 2 else (0, 0, 1)), smooth=32)
    inl('lid', 102.5)
    # 뚜껑 안쪽 삼나무 턱
    ln = ring_loft(W - th + .6, D - th + .6, [(0, 99.2), (0, 107.6), (lt + 1, 107.6), (lt + 1, 99.6), (lt + .6, 99.2), (0, 99.2)], .5, 2)
    ob.add('lid', ln, CEDAR, ('own',), smooth=30)
    gw, gd = W - ow, D - ow
    ob.add('lid', box(-gw - 1.5, gw + 1.5, 110.6, 114.6, -gd - 1.5, gd + 1.5, .4, 2, grid=60), GLASS)
    bead = [(.25, 114.5), (-.05, 114.9), (-.05, 115.6), (.5, 116.1), (1.4, 116.0), (2.3, 115.2), (2.6, 114.5), (.25, 114.5)]
    ob.add('lid', ring_loft(gw, gd, bead, .4, 3), BRASS, ('own',))
    # 앞면 습도계
    fm = lambda g: g.move(*dc)
    dial_unit(ob, 'body', 21.5, fm, depth=4.4, n=72)
    # 열쇠 구멍 장식
    esc = plate(circle(4.0, 36, 0, 0, 4.6), D - .1, D + .9, .3, seg=3)
    kh = np.concatenate([ellipse_arc(0, 1.0, 1.25, 1.25, -58, 238, 16), [(-1.0, -2.3), (1.0, -2.3)]])
    ob.add('body', boolean(esc, loft([front(ccw(kh), D - 5), front(ccw(kh), D + 5)])).move(y=74.1), BRASS, ('box', (0, 1, 0)))
    for x in (-120, 120):
        butt_hinge(ob, 'body', 'lid', x, sm + .2, -D, 40, 11)
    # 앞쪽 손잡이 홈 대신 작은 황동 손잡이
    kn = fillet([(0, 0), (3.2, 0), (3.2, .8), (1.9, 1.6), (1.9, 4.2), (4.2, 5.8), (4.6, 7.4), (3.6, 8.8), (0, 9.4)], .8, 3)
    ob.add('lid', lathe(kn, 28).rot('x', 90).move(0, 106.6, D - .1), BRASS)
    n = 0
    for s in (-1, 1):
        for k in range(8):
            q = dv + pit * (k + .5) if s > 0 else -(dv + pit * (7.5 - k))
            ob.anchor('slot%d' % n, (q, fy, 0), (0, 0, 1)); n += 1
    ob.anchor('needle', dc, (0, 0, 1)); ob.anchor('knob', (0, 106.6, D + 9.3), (0, 0, 1))
    return ob


VIEWS['humidor'] = [('closed', 25, 30, {}, {}), ('open', 18, 42, {'lid': 80}, {}), ('macro', -18, 14, {'needle': 54}, dict(zoom=3.2, focus=(0, -118, 55))), ('tray', -25, 38, {'lid': 95, 'tray': ('slide', 45)}, {})]


# ═══════════════════════════ 8. 탁상 습도계 ═══════════════════════════
@prop
def hygrometer():
    ob = Obj('hygrometer', budget=34000, ao_dist=45, lmin=2.2, thr=.045, lmax=16)
    R = 35.0; c = A(0, 53.5, 0); tl = -9
    nx = rotm('x', tl) @ A(0, 0, 1)
    ob.part('body', occ=['body']); ob.part('needle', tuple(c), tuple(-nx), occ=[]); ob.part('print', tuple(c), (0, 0, 0), occ=['body'])
    fm = lambda g: g.rot('x', tl).move(*c)
    dial_unit(ob, 'body', R, fm, depth=6.0, knurled=True)
    # 뒤쪽 통
    can = fillet([(0, -17.5), (24, -17.5), (33, -15.8), (38.2, -10.5), (39.6, -4.5), (40.4, -3.9), (40.6, -1.2), (0, -1.2)], 1.6, 3)
    ob.add('body', fm(lathe(can, 80).rot('x', 90)), BRASS, ('own',))
    ob.add('body', fm(lathe(fillet([(0, -17.2), (9, -17.2), (9, -18.6), (7.6, -19.4), (0, -19.4)][::-1], .5, 3), 40).rot('x', 90)), BRASS)
    for k in range(12):                  # 뒤 통풍 구멍 장식
        a = k * PI / 6
        ob.add('body', fm(lathe([(0, -.6), (1.5, -.6), (1.5, .1), (1.2, .32), (0, .4)], 14).rot('x', -90).move(15.5 * math.cos(a), 15.5 * math.sin(a), -17.5)), RUBBER)
    # 받침: 선반으로 깎은 발 + 목
    ft = fillet([(0, 0), (29.5, 0), (31, 1.2), (31, 3.0), (29.6, 4.4), (27.2, 4.7), (26.4, 5.8), (22, 7.4), (12, 9.4), (7.4, 12.6), (0, 14)], 1.1, 3)
    ob.add('body', lathe(ft, 80).scale(1, 1, .80), BRASS, ('own',))
    ob.add('body', lathe(fillet([(0, .4), (27, .4), (27, -.5), (0, -.5)][::-1], .3, 2), 48).scale(1, 1, .80).move(y=.0), VELVET)
    nk = fillet([(0, 9), (7.2, 9), (5.0, 12.2), (5.0, 13.2), (6.3, 14.2), (5.4, 15.4), (5.4, 18), (0, 18)], .7, 4)
    ob.add('body', lathe(nk, 48).move(z=-3.6), BRASS)
    ob.anchor('needle', tuple(c), tuple(nx)); ob.anchor('grip', (0, 8, 0), (0, 1, 0))
    return ob


VIEWS['hygrometer'] = [('front', 22, 14, {'needle': 50}, {}), ('back', 210, 20, {}, {}), ('macro', -15, 12, {'needle': 50}, dict(zoom=2.0, focus=(6, 0, 62))), ('straight', 0, 9, {}, {})]


# ═══════════════════════════ 9. 크리스털 재떨이 ═══════════════════════════
def boat(p, d, n, L, w, dep, st=7, up_=1.2):
    """연마 바퀴로 판 배 모양 V 홈 (p 중심, d 길이 방향, n 바깥 법선)."""
    p, d, n = A(*p), A(*d), A(*n); d = d / np.linalg.norm(d); n = n - d * (n @ d); n /= np.linalg.norm(n); s = np.cross(n, d)
    ls = []
    k = up_ / dep
    for t in np.linspace(-1, 1, st):
        h = dep * (1 - t * t) + .0; c = p + d * (t * L / 2)
        # 꼭짓점은 표면 아래 h, 표면 위 up_ 에서 폭이 넓어진다
        hw = w / 2 * (h + up_) / dep
        ls.append(np.array([c - n * h, c + n * up_ + s * hw, c + n * up_ - s * hw]))
    return loft(ls, True, True)


@prop
def ashtray_crystal():
    ob = Obj('ashtray_crystal', budget=60000, ao_dist=70, lmin=4, thr=.05, lmax=18)
    ob.part('body')
    S, H = 85.0, 45.0; ct = 25.0; RB = 58.0; n = 128
    oc = lambda i: fillet([(x, y, 2.2) for x, y in ((S-i, -S+ct), (S-i, S-ct), (S-ct, S-i), (-S+ct, S-i), (-S+i, S-ct), (-S+i, -S+ct), (-S+ct, -S+i), (S-ct, -S+i))], 2.2, 4, closed=True)

    def octo(i):                         # 팔각을 평행 이동으로 줄인다
        a = S - i; c = ct - i * (2 - math.sqrt(2)); return fillet([(a, -a + c), (a, a - c), (a - c, a), (-a + c, a), (-a, a - c), (-a, -a + c), (-a + c, -a), (a - c, -a)], 2.0, 4, closed=True)
    out = [up(octo(i), y) for i, y in ((11.5, 0), (11.0, .15), (.35, 8.6), (0, 9.2), (0, 37.4), (.3, 38.0), (5.6, 44.4), (6.4, H))]
    # 그릇: 둥글고 깊은 안쪽, 바닥 두께 11
    bp = fillet([(RB, H), (RB - 2.0, H - .7, 1.2), (RB - 5.5, 30, 14), (RB - 12, 16.5, 12), (30, 11.6, 30), (0, 11.0)], 2, 7)
    bl = lathe(bp, n)
    p2, tri = fill2d([octo(6.4), circle(RB, n)], 9)
    body = join(loft(out, True, False, grid=22), G(up(p2, H), tri), bl.copy())
    cuts = []
    # 시가 자리 네 곳: 안쪽 그릇을 향해 둥근 홈
    for k in range(4):
        q = lathe([(0, 38), (11.35, 38), (11.35, 100), (0, 100)], 56).rot('z', -90).rot('z', 1.2).move(y=H + 1.6).rot('y', 90 * k)
        cuts.append(q)
    # 옆면: 엇갈린 마름모 컷과 사이의 세로 눈 컷
    for k in range(4):
        R_ = rotm('y', 90 * k)
        for i in range(8):
            x = -49 + 14 * i
            for s in (-1, 1):
                L_ = 34.0; yc = 22.4
                cuts.append(boat(R_ @ A(x, yc, S), R_ @ A(1, s * 1.0, 0), R_ @ A(0, 0, 1), L_, 5.4, 2.5))
        R2 = rotm('y', 90 * k + 45); dd = (2 * S - ct) / math.sqrt(2)
        for x in (-9.6, 0, 9.6):
            cuts.append(boat(R2 @ A(x, 23, dd), R2 @ A(0, 1, 0), R2 @ A(0, 0, 1), 35, 9.0, 2.7, 9))
    # 바닥: 가운데서 만나는 16방 별 + 사이의 짧은 햇살
    for k in range(8):
        a = PI * k / 8; d = A(math.cos(a), 0, math.sin(a)); cuts.append(boat((0, 0, 0), d, (0, -1, 0), 138, 9.5, 4.2, 13))
    for k in range(16):
        a = PI * (k + .5) / 8; d = A(math.cos(a), 0, math.sin(a)); cuts.append(boat(d * 53, d, (0, -1, 0), 34, 7.5, 2.9, 9))
    g = boolean(body, cuts)
    g = bevel(g, .32, 1, 17)
    ob.add('body', g, CRYSTAL, ('box', (1, 0, 0)), smooth=14)
    for k in range(4):
        d = rotm('y', 90 * k) @ A(1, 0, 0)
        ob.anchor('rest%d' % k, tuple(d * 70 + A(0, H + 1.6 - 11.35 + .1, 0)), tuple(-d))
    ob.anchor('bowl', (0, 11.0, 0))
    return ob


VIEWS['ashtray_crystal'] = [('main', 28, 32, {}, {}), ('low', 5, 12, {}, {}), ('top', 20, 65, {}, {}), ('under', 30, -40, {}, dict(floor=False))]


# ═══════════════════════════ 10. 도자기 재떨이 ═══════════════════════════
def smin(a, b, k):
    h = np.clip(.5 + .5 * (b - a) / k, 0, 1); return b * (1 - h) + a * h - k * h * (1 - h)


@prop
def ashtray_ceramic():
    ob = Obj('ashtray_ceramic', budget=40000, ao_dist=90, lmin=3, thr=.05, lmax=30)
    ob.part('body'); n = 222
    pr = fillet([(0, 4.2), (46, 4.2, 3), (50, 3.0, 2), (62, 3.6, 8), (78, 12, 22), (86.5, 27, 16), (89.6, 38.0, 3.2), (85.4, 39.2, 3.2), (80.5, 29, 14), (70, 16.5, 24), (48, 10.4, 40), (0, 9.4)], 3, 5)
    pr = split(pr, 10.0)
    # 자리 근처는 각도를 촘촘히
    u = np.arange(n) * 2 * PI / n; th = u - .20 * np.sin(3 * u) / 3 * 2
    rest = [0, 2 * PI / 3, 4 * PI / 3]
    L = []
    for r, y in pr:
        k = min(1, r / 60) ** 2
        rr = r * (1 + k * (.010 * np.sin(2 * th + .7) + .006 * np.sin(5 * th + 2) + .004 * np.sin(3 * th + 1)))
        yy = y + k * np.clip((y - 8) / 30, 0, 1) * (1.3 * np.sin(2 * th + 2.1) + .7 * np.sin(3 * th + .4) + .35 * np.sin(7 * th))
        x, z = rr * np.cos(th), rr * np.sin(th)
        if r > 40:
            for a in rest:
                la = np.abs(-x * math.sin(a) + z * math.cos(a)); al = x * math.cos(a) + z * math.sin(a)
                # 젖은 흙을 시가로 꾹 누른 모양: 벽 전체가 아래로 눌리고 어깨는 부드럽게 이어진다
                q = np.minimum(la, 9.6); tg = 27.6 + 11.5 - np.sqrt(11.5 ** 2 - q * q) + np.maximum(0, la - 9.6) * 1.52
                lipy = 39.3; dep = np.where(al > 0, lipy - smin(tg, np.full(n, lipy), 5.0), 0)
                f_ = np.clip((y - 11) / (lipy - 11), 0, 1) ** 1.5
                yy = yy - dep * f_ - (yy - y) * (dep / 11.7) * f_
        L.append(np.stack([x, yy, -z], 1))
    g = loft(L, False, False)
    ob.add('body', g, CERAMIC, ('own',), smooth=60)
    ft = lathe(fillet([(50.5, 4.4), (50.5, .5), (51.4, 0), (57.4, 0), (58.6, .7), (59.4, 4.4), (50.5, 4.4)], .8, 3), 112)
    ob.add('body', ft, CERAMIC, ('own',), var=255, edge=1.0)
    for i, a in enumerate(rest):
        d = A(math.cos(a), 0, -math.sin(a)); ob.anchor('rest%d' % i, tuple(d * 85 + A(0, 27.4, 0)), tuple(-d + A(0, .02, 0)))
    ob.anchor('bowl', (0, 9.4, 0))
    return ob


VIEWS['ashtray_ceramic'] = [('main', 20, 28, {}, {}), ('low', 65, 10, {}, {}), ('top', 0, 60, {}, {}), ('under', 30, -35, {}, dict(floor=False)), ('macro', 62, 30, {}, dict(zoom=3, focus=(80, 0, 32)))]


# ═══════════════════════════ 11. 황동 재떨이 ═══════════════════════════
@prop
def ashtray_brass():
    ob = Obj('ashtray_brass', budget=40000, ao_dist=80, lmin=2.6, thr=.05, lmax=30)
    ob.part('body'); n = 216; rng = np.random.default_rng(11)
    ins = resample(fillet([(80.6, 35.2), (76.5, 34.6, 3), (71, 22, 12), (62, 8.5, 14), (40, 4.2, 40), (0, 3.2)], 3, 8), 35, closed=False)
    ous = resample(fillet([(0, 1.6), (44, 1.6, 6), (56, 3.0, 14), (66, 8.2, 14), (73.6, 21.5, 12), (79.4, 33.0, 3), (82.0, 32.9)], 3, 8), 27, closed=False)
    # 테두리는 바깥으로 말린다
    lip = [(82.0 + 1.55 * math.cos(a) , 34.35 + 1.55 * math.sin(a)) for a in np.linspace(-PI / 2, PI / 2 + .35, 8)][1:-1]

    def marks(prof, seed):
        """망치 자국 중심: 둘레 방향으로 줄을 맞추되 흐트러뜨린다."""
        r_ = np.random.default_rng(seed); s = np.concatenate([[0], np.cumsum(np.linalg.norm(np.diff(prof, axis=0), axis=1))]); C = []
        q = 5.0
        while q < s[-1]:
            r = np.interp(q, s, prof[:, 0]); y = np.interp(q, s, prof[:, 1]); m = max(1, int(2 * PI * r / 11.2)); o = r_.random() * 6
            for k in range(m):
                a = (k + o + r_.normal(0, .13)) * 2 * PI / m; rr = max(0, r + r_.normal(0, .9)); C.append((rr * math.cos(a), y, rr * math.sin(a)))
            q += 10.0
        return np.array(C)

    def hammer(prof, seed, sgn, amp):
        C = marks(prof, seed); t = np.arange(n) * 2 * PI / n
        P = np.stack([np.stack([r * np.cos(t), np.full(n, y), -r * np.sin(t)], 1) for r, y in prof])
        d = np.gradient(prof, axis=0); d /= np.maximum(np.linalg.norm(d, axis=1, keepdims=True), 1e-9)
        nr, ny = d[:, 1], -d[:, 0]
        N = np.stack([np.stack([a * np.cos(t), np.full(n, b), -a * np.sin(t)], 1) for a, b in zip(nr, ny)])
        F = P.reshape(-1, 3); D = np.empty(len(F))
        for i in range(0, len(F), 2000):
            q = np.sort(((F[i:i+2000, None] - C[None]) ** 2).sum(2), 1)[:, :2]
            # 두 자국 사이 능선은 살짝 무디게
            a = -np.log(np.exp(-q[:, 0] / 3) + np.exp(-q[:, 1] / 3)) * 3; D[i:i+2000] = np.clip(a, 0, 60)
        k = np.linspace(0, 1, len(prof)); w = np.clip(k / .06, 0, 1) * np.clip((1 - k) / .06, 0, 1)
        D = (D / 34 - .4).reshape(P.shape[:2]) * w[:, None] * amp
        return P + N * D[..., None]
    a = hammer(ous, 3, 1, .52); b = hammer(ins, 5, 1, .62)
    t = np.arange(n) * 2 * PI / n
    lp = [np.stack([r * np.cos(t), np.full(n, y), -r * np.sin(t)], 1) for r, y in lip]
    ob.add('body', loft(list(a) + lp + list(b), False, False), BRASS, ('own',), smooth=60)
    # 굽
    ob.add('body', lathe(fillet([(46, 2.6), (47.5, 0), (51, 0), (54, 3.4), (46, 2.6)], .7, 3), 96), BRASS, ('own',))
    # 다리: 테두리에서 테두리로 건너는 띠 (Z 방향), 끝이 테를 감싼다
    hw = 11.5
    path = fillet([(-84.6, 30.6), (-85.4, 34.0, 1.6), (-83.6, 36.6, 2.2), (-70, 37.2, 10), (0, 38.6, 200), (70, 37.2, 10), (83.6, 36.6, 2.2), (85.4, 34.0, 1.6), (84.6, 30.6)], 2, 6)
    path = np.concatenate([[p] for p in path]); pp = []
    for p0, p1 in zip(path[:-1], path[1:]):
        m = max(1, int(np.linalg.norm(p1 - p0) / 7)); pp += [p0 + (p1 - p0) * k / m for k in range(m)]
    path = np.array(pp + [path[-1]])
    T = np.gradient(path, axis=0); T /= np.linalg.norm(T, axis=1, keepdims=True); Nn = np.stack([-T[:, 1], T[:, 0]], 1)
    loops = []
    for (z, y), (nz, ny) in zip(path, Nn):
        w = hw * (.84 + .16 * min(1, (abs(z) / 60) ** 2)); s = rrect(-w, w, -.95, .95, .55, 3)
        loops.append(np.array([(q, y + ny * e, z + nz * e) for q, e in s]))
    ob.add('body', loft(loops, grid=5), BRASS, ('box', (0, 0, 1)))
    # 긴 받침 두 개: 반원통, 앞뒤 끝이 살짝 벌어진다
    ri = 11.2; anc = []
    for i, (z, s) in enumerate(((27, 1), (-27, -1))):
        cx = -9.0 * s; Ln = 35.0; bot = 39.4; am = math.radians(64)
        xs = np.concatenate([[-Ln, -Ln + .4], np.linspace(-Ln + 2.5, Ln - 2.5, 12), [Ln - .4, Ln]]); lo = []
        arc = np.linspace(-am, am, 17)
        for x in xs:
            e = abs(x) / Ln; fl = 1.5 * max(0, (e - .82) / .18) ** 2; th_ = 1.55 if e < .97 else (1.55 if e < .995 else .75); of = (1.55 - th_) / 2
            up1 = [((ri + fl + of) * math.sin(q), bot + ri - (ri + of) * math.cos(q) - fl * .35) for q in arc]
            dn = [((ri + fl + of + th_) * math.sin(q), bot + ri - (ri + of + th_) * math.cos(q) - fl * .35) for q in arc[::-1]]
            # 긴 변의 끝을 둥글게
            c1 = ((ri + fl + .775) * math.sin(am + .05), bot + ri - (ri + .775) * math.cos(am + .05) - fl * .35)
            c0 = (-c1[0], c1[1])
            sec = up1 + [c1] + dn + [c0]
            lo.append(np.array([(cx + x, y, z + w) for w, y in sec]))
        g = loft(lo, True, True)
        g = bevel(g, .3, 2, 50)
        ob.add('body', g, BRASS, ('box', (1, 0, 0)), smooth=45)
        for q in (-6, 6):
            ob.add('body', nail((q, bot - .02, z), (0, 1, 0), 3.4, .5), BRASS)
        ob.anchor('rest%d' % i, (cx, bot, z), (s, 0, 0))
    # 가운데 문장 메달
    med = plate(circle(9.6, 56), 0, 1.7, .5, pockets=[groove(circle(8.5, 56), circle(8.0, 56), .22, n=4)] + crest(0, 0, 6.7, .5, 12, .5), seg=2, grid=2.4)
    ob.add('body', med.basis((0, 39.2, 0), (1, 0, 0), (0, 0, -1), (0, 1, 0)), BRASS)
    ob.anchor('bowl', (0, 3.2, 0))
    return ob


VIEWS['ashtray_brass'] = [('main', 28, 30, {}, {}), ('low', 80, 12, {}, {}), ('top', 20, 65, {}, {}), ('macro', -20, 32, {}, dict(zoom=2.2, focus=(0, -25, 40)))]


# ═══════════════════════════ 12. 접이식 시가 스탠드 ═══════════════════════════
@prop
def cigar_stand():
    ob = Obj('cigar_stand', budget=30000, ao_dist=40, lmin=2, thr=.05, lmax=12)
    fc = 19.0 / 34.6; py = 3.6 + fc * 32.8      # 두 다리가 만나는 곳
    ob.part('leg_a', (0, py, 0), (1, 0, 0)); ob.part('leg_b', (0, py, 0), (-1, 0, 0)); ob.part('sling', (0, 0, 0), (0, 0, 0))
    top = A(-15.6, 36.4); bot = A(19.0, 3.6)
    d = top - bot; L = np.linalg.norm(d); d /= L; nrm = A(-d[1], d[0])

    def slat(w0, w1):                    # 살짝 잘록한 다리: 끝은 둥글다. (길이, 폭)
        t = np.linspace(0, 1, 15); w = w0 * (1 - .20 * np.sin(PI * t) ** 2) + 1.2 * np.exp(-((t - (fc * L + 2) / (L + 4)) / .10) ** 2)
        s = -2.0 + (L + 4.0) * t
        a = np.linspace(-PI / 2, PI / 2, 9)
        P = [(s[-1] + w[-1] * math.cos(q) * .95, w[-1] * math.sin(q)) for q in a] + [(x, y) for x, y in zip(s[::-1], w[::-1])][1:-1] + [(s[0] - w[0] * math.cos(q) * .95, -w[0] * math.sin(q)) for q in a] + [(x, -y) for x, y in zip(s, w)][1:-1]
        return ccw(np.array(P))
    for part, m, xs in (('leg_a', 1, 21.6), ('leg_b', -1, 17.4)):
        zy = lambda s, w: (bot[0] + d[0] * s + nrm[0] * w, bot[1] + d[1] * s + nrm[1] * w)
        for sx in (-1, 1):
            hl = [circle(1.7, 20, L, 0), circle(1.7, 20, 0, 0)]
            g = plate(slat(3.5, 3.5), -1.75, 1.75, .55, holes=hl, seg=3, grid=2.2)
            o = A(sx * xs, bot[1], m * bot[0])
            g.basis(o, (0, d[1], m * d[0]), (0, nrm[1], m * nrm[0]), (1, 0, 0))
            ob.add(part, g, WOOD, ('box', (0, d[1], m * d[0])))
            for s_ in (0, fc * L, L):    # 황동 와셔
                if s_ == fc * L and part == 'leg_b': continue
                z, y = zy(s_, 0)
                ob.add(part, lathe(fillet([(0, 1.6), (3.0, 1.6), (3.0, 2.15), (2.3, 2.45), (0, 2.45)], .2, 3), 26).rot('z', -90 * sx).move(sx * xs, y, m * z), BRASS)
        for s_, r, e in ((0, 1.5, xs + 2.6), (L, 1.7, xs + 2.6)):      # 가로대 + 둥근 끝
            z, y = zy(s_, 0)
            q = fillet([(0, -e - 3.4), (1.6, -e - 3.2, .8), (2.35, -e - 1.6, 1.2), (1.5, -e - .2, .5), (r, -e, .2), (r, e, .2), (1.5, e + .2, .5), (2.35, e + 1.6, 1.2), (1.6, e + 3.2, .8), (0, e + 3.4)], .5, 4)
            ob.add(part, lathe(q, 28).rot('z', -90).move(0, y, m * z), BRASS, ('cyl', (0, y, m * z), (1, 0, 0), 1.6))
    e = 24.4
    ob.add('leg_a', lathe(fillet([(0, -e - 1.6), (2.5, -e - 1.4), (2.9, -e), (2.0, -e + .1), (1.35, -e + .2), (1.35, e - .2), (2.0, e - .1), (2.9, e), (2.5, e + 1.4), (0, e + 1.6)], .4, 3), 26).rot('z', -90).move(0, py, 0), BRASS, ('cyl', (0, py, 0), (1, 0, 0), 1.4))
    for sx in (-1, 1):                   # 다리 사이 간격 와셔
        ob.add('leg_b', lathe(fillet([(1.3, -.45), (2.6, -.45), (2.6, .45), (1.3, .45), (1.3, -.45)], .12, 2), 24).rot('z', -90).move(sx * 19.5, py, 0), BRASS)
    # 가죽 띠: 가로대를 감고 가운데로 처진다 (단면 경로 z, y)
    zr, yr = 15.6, 36.4; th = 1.4; rr = 1.7 + th + .12; yb = 25.2
    c = A(0, yb + 11.6)                  # 처진 바닥의 원호 중심
    lp = []
    r1 = 11.6
    # 바닥 원호 → 가로대 안쪽 접선
    v = A(zr, yr) - c; dist = np.linalg.norm(v); al = math.atan2(v[1], v[0]); be = math.asin((r1 + rr) / dist) if dist > r1 + rr else PI / 2
    t0 = al - math.acos(min(1, (r1 + rr) / dist))
    pts = [c + r1 * A(math.cos(a), math.sin(a)) for a in np.linspace(-PI / 2, t0, 14)]
    st = t0 + PI                         # 가로대 위에서의 시작 각 (반대로 감긴다)
    wrap = [A(zr, yr) + rr * A(math.cos(a), math.sin(a)) for a in np.linspace(st, st - 1.12 * PI, 16)]
    half = np.array(pts + wrap)
    # 감긴 끝은 띠 바깥면에 겹쳐 꿰맨다
    k = len(pts); out_n = lambda P: np.stack([np.gradient(P[:, 1]), -np.gradient(P[:, 0])], 1) / np.maximum(np.linalg.norm(np.gradient(P, axis=0), axis=1, keepdims=True), 1e-9)
    tail = np.array([p + n_ * (2 * th + .08) for p, n_ in zip(pts, out_n(np.array(pts)))])[::-1][1:6]
    half = resample(np.concatenate([half, tail]), 50, closed=False)
    full = np.concatenate([(half * A(-1, 1))[::-1][:-1], half])
    N = out_n(full); W = 13.6
    loops = []
    for (z, y), (nz, ny) in zip(full, N):
        s = rrect(-W, W, 0, th, .6, 3)
        loops.append(np.array([(a, y + ny * b, z + nz * b) for a, b in s]))
    ob.add('sling', loft(loops, True, True), LEATHER, ('box', (1, 0, 0)), smooth=50)
    # 꿰맨 줄: 가로대 바로 안쪽, 양쪽
    P = np.array(pts); nn = out_n(P); j = k - 3
    for m in (-1, 1):
        for q in range(8):
            x0 = -12.0 + q * 3.05; X = np.linspace(x0 + .3, x0 + 2.75, 5)
            p = P[j]; ni = -nn[j]
            ob.add('sling', stitch(np.stack([X, np.full(5, p[1]), np.full(5, m * p[0])], 1), np.tile(A(0, ni[1], m * ni[0]), (5, 1)), .36), THREAD, ('own',), smooth=60)
    ob.anchor('rest0', (0, yb, 0), (1, 0, 0))
    return ob


VIEWS['cigar_stand'] = [('main', 35, 24, {}, {}), ('side', 90, 6, {}, {}), ('front', 8, 30, {}, {}), ('macro', 40, 35, {}, dict(zoom=2.0, focus=(8, 0, 32)))]


# ═══════════════════════════ 아이콘 ═══════════════════════════
# id → (방위, 고도, 화면 회전, 포즈, 옵션)
ICONS = {
    'flip_lighter': (-30, 18, 0, {'lid': 112}, dict(fill=170, ev=.25)), 'torch_lighter': (-28, 22, 0, {'cap': 100}, dict(fill=150, ev=.3)),
    'cutter_guillotine': (0, 62, 32, {'blade_left': ('slide', 4), 'blade_right': ('slide', 4)}, dict(lay=True, key=.42, ev=-.1)), 'cutter_v': (0, 58, 32, {'lever': ('slide', 9)}, dict(lay=True, key=.42, ev=-.1)),
    'leather_case': (24, 24, -26, {'top': ('slide', 34)}, dict(fill=30, key=.6, ev=.15)), 'wood_box': (28, 32, 0, {'lid': 100, 'print': 100}, dict(ev=.15)), 'humidor': (28, 34, 0, {'needle': 54}, {}),
    'hygrometer': (18, 10, 0, {'needle': 54}, {}), 'ashtray_crystal': (28, 46, 0, {}, dict(key=.8, ev=-.2)), 'ashtray_ceramic': (25, 40, 0, {}, dict(key=.45, ev=.3)), 'ashtray_brass': (28, 42, 0, {}, dict(key=.6, ev=-.55)), 'cigar_stand': (38, 22, 0, {}, dict(ev=.5)),
}
# 시가: 길이, 지름, 잎 색, 머리 모양(0 둥근, 1 뾰족), 발 모양(1 = 가늘어짐)
CIGARS = {
    'petit_corona': (129, 16.7, (.20, .085, .032), 0, 0), 'corona': (142, 16.7, (.155, .062, .024), 0, 0), 'robusto': (124, 19.8, (.105, .040, .016), 0, 0),
    'toro': (152, 19.8, (.175, .070, .026), 0, 0), 'churchill': (178, 18.7, (.125, .050, .021), 0, 0), 'torpedo': (156, 20.6, (.14, .052, .019), 1, 0),
    'double_corona': (194, 19.4, (.19, .078, .030), 0, 0), 'figurado': (150, 20.0, (.085, .034, .015), 1, 1)}


def cigar_scene(name):
    """아이콘용 시가: 잎 이음매가 나선으로 감긴 몸통, 띠, 잘린 발."""
    import bpy
    L, D, col, pt, ft = CIGARS[name]; R = D / 2
    # 가로 방향 x: 머리(왼쪽) → 발(오른쪽)
    t = np.linspace(0, 1, 90); x = t * L; r = np.full(90, R)
    cl = {'torpedo': 48, 'figurado': 46}.get(name, R * 1.05); q = np.clip(x / cl, 0, 1)
    r = r * (np.sqrt(np.clip(1 - (1 - q) ** 2, 0, 1)) if not pt else np.clip(.16 + .84 * np.sin(q * PI / 2) ** .85, 0, 1))
    if pt:
        r = np.where(x < 2.5, r * np.sqrt(np.clip(x / 2.5, 0, 1)), r)
    if ft:
        q = np.clip((L - x) / 34, 0, 1); r = r * (.46 + .54 * np.sin(q * PI / 2))
    n = 64; a = np.arange(n) * 2 * PI / n; V = []
    for xx, rr in zip(x, r):
        s = ((a / (2 * PI) + xx / 42) % 1); d = rr + .5 * s * min(1, rr / R) - .1   # 겹친 잎의 단차
        V.append(np.stack([np.full(n, xx), d * np.cos(a), d * np.sin(a)], 1))
    body = loft(V, False, False)
    end = r[-1] + .22
    foot = lathe(fillet([(end + .05, 0), (end - .4, .15), (end - 1.0, -.6), (0, -.9)], .2, 2), 64).rot('z', -90).move(L)
    zb = L * .16 + (24 if pt else 6); wb = 23 if L > 135 else 19
    rb = lambda xx: float(np.interp(xx, x, r)) + .55

    def ring(x0, x1, h, m):
        xs = np.linspace(x0, x1, 8); return loft([np.stack([np.full(n, q), (rb(q) + h) * np.cos(a), (rb(q) + h) * np.sin(a)], 1) for q in np.concatenate([[xs[0]], xs, [xs[-1]]])], False, False).m(m)
    gs = [body.m(0), foot.m(1), ring(zb, zb + wb, .0, 2), ring(zb, zb + 2.6, .25, 3), ring(zb + wb - 2.6, zb + wb, .25, 3)]
    # 띠 앞면의 금빛 문장
    cx = zb + wb / 2; cr = join(*[pocket_geo(p, 0, 1) for p in crest(0, 0, wb * .40, -.4, 8, wb * .055, dots=False, n=6)])
    med = flat_print([circle(wb * .07, 16)])
    cr = join(G(cr.V, cr.F), G(med.V + A(0, 0, .5), med.F)); az = math.radians(34)
    def wrap(V):
        th = V[:, 1] / rb(cx) + az; rr = np.array([rb(q) for q in cx + V[:, 0]]) + .3 + V[:, 2]
        return np.stack([cx + V[:, 0], rr * np.sin(th), rr * np.cos(th)], 1)
    gs.append(cr.map(wrap).m(3))
    g = join(*[G(q.V, q.F, 0, None, q.FM) for q in gs])
    me, bm = clean(g, fix=False); bm.to_mesh(me); bm.free()
    me.vertices.foreach_set('co', (np.array([(p[0], -p[2], p[1]) for p in (tuple(v.co) for v in me.vertices)]) * .01).ravel())
    me.polygons.foreach_set('use_smooth', np.ones(len(me.polygons), bool))
    me.set_sharp_from_angle(angle=math.radians(40))
    # 잎, 속잎, 붉은 띠, 금박
    mi = np.empty(len(me.polygons), np.int32); me.polygons.foreach_get('material_index', mi); me.materials.clear()
    m, N, K, b = nodes_mat('leaf'); tc = N.new('ShaderNodeTexCoord'); mp = N.new('ShaderNodeMapping'); K.new(tc.outputs['Object'], mp.inputs[0]); mp.inputs['Scale'].default_value = (2.2, 9, 9); mp.inputs['Rotation'].default_value = (0, 0, .5)
    nz = N.new('ShaderNodeTexNoise'); nz.inputs['Detail'].default_value = 8; K.new(mp.outputs[0], nz.inputs[0]); cr_ = N.new('ShaderNodeValToRGB'); K.new(nz.outputs[0], cr_.inputs[0])
    cr_.color_ramp.elements[0].position = .33; cr_.color_ramp.elements[1].position = .7
    cr_.color_ramp.elements[0].color = (*[c * .5 for c in col], 1); cr_.color_ramp.elements[1].color = (*[c * 1.5 for c in col], 1); K.new(cr_.outputs[0], b.inputs['Base Color'])
    b.inputs['Roughness'].default_value = .46; b.inputs['Coat Weight'].default_value = .25; b.inputs['Coat Roughness'].default_value = .3
    bp = N.new('ShaderNodeBump'); bp.inputs['Strength'].default_value = .5; bp.inputs['Distance'].default_value = .006; K.new(nz.outputs[0], bp.inputs['Height']); K.new(bp.outputs[0], b.inputs['Normal'])
    me.materials.append(m)
    m, N, K, b = nodes_mat('filler'); vo = N.new('ShaderNodeTexVoronoi'); vo.inputs['Scale'].default_value = 42; tc = N.new('ShaderNodeTexCoord'); K.new(tc.outputs['Object'], vo.inputs[0]); cr_ = N.new('ShaderNodeValToRGB'); K.new(vo.outputs[0], cr_.inputs[0])
    cr_.color_ramp.elements[0].color = (.30, .14, .055, 1); cr_.color_ramp.elements[1].color = (.06, .024, .010, 1); K.new(cr_.outputs[0], b.inputs['Base Color']); b.inputs['Roughness'].default_value = .9; me.materials.append(m)
    m, N, K, b = nodes_mat('band'); b.inputs['Base Color'].default_value = (.36, .004, .010, 1); b.inputs['Roughness'].default_value = .3; me.materials.append(m)
    m, N, K, b = nodes_mat('gold'); b.inputs['Base Color'].default_value = (1.0, .66, .22, 1); b.inputs['Metallic'].default_value = 1; b.inputs['Roughness'].default_value = .24; b.inputs['Emission Color'].default_value = (1, .55, .12, 1); b.inputs['Emission Strength'].default_value = .10; me.materials.append(m)
    me.polygons.foreach_set('material_index', mi)
    ob = bpy.data.objects.new('cigar', me); bpy.context.scene.collection.objects.link(ob)
    v = np.empty(len(me.vertices) * 3); me.vertices.foreach_get('co', v); return v.reshape(-1, 3)


def shrink(src, dst, n=64):
    """512 → 64: 알파를 곱한 면적 평균 뒤 약한 선명화."""
    import bpy
    im = bpy.data.images.load(src); w, h = im.size; px = np.empty(w * h * 4, np.float32); im.pixels.foreach_get(px); px = px.reshape(h, w, 4)
    k = w // n; a = px[..., 3:]; c = px[..., :3] * a
    f = lambda q: q.reshape(n, k, n, k, -1).mean((1, 3))
    a, c = f(a), f(c)
    def blur(q):
        p = np.pad(q, ((1, 1), (1, 1), (0, 0)), 'edge'); return (p[:-2, 1:-1] + p[2:, 1:-1] + p[1:-1, :-2] + p[1:-1, 2:] + 4 * p[1:-1, 1:-1]) / 8
    c2 = np.clip(c + .75 * (c - blur(c)), 0, 1); a2 = np.clip((a - .06) / .88, 0, 1)
    rgb = np.where(a > 1e-3, c2 / np.maximum(a, 1e-3), 0)
    out = bpy.data.images.new('o', n, n, alpha=True); out.pixels.foreach_set(np.concatenate([np.clip(rgb, 0, 1), a2], 2).astype(np.float32).ravel())
    out.filepath_raw = dst; out.file_format = 'PNG'; out.save()


for _c in CIGARS:
    ICONS[_c] = None


def icon(name):
    import bpy
    wipe(); big = os.path.join(PREVIEW_DIR, 'icon_%s.png' % name)
    if name in CIGARS:
        pts = cigar_scene(name); az, el = 44, 24
        a, e = math.radians(az), math.radians(el); sx, sy = math.cos(a), -math.sin(a) * math.sin(e)   # 화면에서의 시가 방향
        stage(pts, az, el, (512, 512), icon=True, roll=math.degrees(math.atan2(sy, sx)) - 45, lens=220, fill=8, key=.34, ev=.05)
    else:
        az, el, roll, pose, o = ICONS[name]; o = dict(o); m = read_cgm(os.path.join(MESH_DIR, name + '.cgm'))
        _, pts = mesh_from_cgm(m, pose, lay=o.get('lay', False)); o.pop('lay', 0) if 'lay' in o else None; stage(pts, az, el, (512, 512), icon=True, roll=roll, lens=80, **o)
    render(big); shrink(big, os.path.join(ICON_DIR, name + '.png'))


# ─────────────────────────── 실행 ───────────────────────────
def main():
    av = sys.argv[sys.argv.index('--') + 1:] if '--' in sys.argv else sys.argv[1:]
    if not av or av[0] == 'verify':
        return verify()
    for d in (MESH_DIR, ICON_DIR, PREVIEW_DIR):
        os.makedirs(d, exist_ok=True)
    cmd, ids = av[0], av[1:]
    import time
    t = time.time()
    if cmd == 'build':
        for i in ids or list(OBJECTS):
            wipe(); write_cgm(os.path.join(MESH_DIR, i + '.cgm'), OBJECTS[i]())
    elif cmd == 'preview':
        preview(ids[0], ids[1:])
    elif cmd == 'both':
        wipe(); write_cgm(os.path.join(MESH_DIR, ids[0] + '.cgm'), OBJECTS[ids[0]]()); print('build %.1fs' % (time.time() - t)); preview(ids[0], ids[1:])
    elif cmd == 'icon':
        for i in ids or list(ICONS):
            icon(i)
    print('done %.1fs' % (time.time() - t))


if __name__ == '__main__':
    main()
