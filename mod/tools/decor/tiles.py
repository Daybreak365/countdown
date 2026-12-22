"""칸마다 놓는 다각형 블록(model = mesh)의 도우미: 이웃 조건식, 이어지는 몰딩·테두리.

조건식은 문자열이고 자바(MeshModel)와 여기 Python 이 같은 규칙으로 푼다 (조립 예시 검사에 쓴다).
  x,y,z:조건+조건   그 자리(북쪽을 볼 때, x+ = 마주 보는 사람의 왼쪽, z+ = 뒤)에 같은 블록이 있고 조건이 맞다
       조건: f0~f3 = 이웃의 방향이 내 방향에서 시계로 k×90°,  prop=a/b,  ~prop = 나와 같은 값,  solid = (같은 블록이 아니라) 꽉 찬 블록,  #id = 이 모드의 다른 블록
  &(a;b;…)  |(a;b;…)  !(a)
"""
import math

import numpy as np

from mesh import Mesh, merge

L, R, U, D, F, K = "1,0,0", "-1,0,0", "0,1,0", "0,-1,0", "0,0,-1", "0,0,1"
DIR = [(0, -1), (1, 0), (0, 1), (-1, 0)]           # 북 동 남 서 = 앞 왼쪽 뒤 오른쪽 (x+ = 동 = 왼쪽)


def at(x, y, z, *c):
    return f"{x},{y},{z}" + (":" + "+".join(c) if c else "")


def dirat(k, y=0, *c):
    return at(DIR[k & 3][0], y, DIR[k & 3][1], *c)


def And(*a):
    a = [x for x in a if x]
    return a[0] if len(a) == 1 else "&(" + ";".join(a) + ")" if a else ""


def Or(*a):
    return a[0] if len(a) == 1 else "|(" + ";".join(a) + ")"


def Not(a):
    return f"!({a})"


# ------------------------------------------------------------------ 조건식 풀기 (검사용)

def parse(s):
    def go(i):
        if s[i] in "&|!":
            op, out, i = s[i], [], i + 2
            while True:
                x, i = go(i)
                out.append(x)
                if s[i] == ")": return (op, out), i + 1
                i += 1
        j = i
        while j < len(s) and s[j] not in ";)": j += 1
        a = s[i:j].split(":")
        return ("at", tuple(int(v) for v in a[0].split(",")), a[1].split("+") if len(a) > 1 else []), j
    return go(0)[0]


FACING = ["north", "east", "south", "west"]


def holds(e, world, pos, me):
    """world: {(x,y,z): (id, 상태)}. me = (id, 상태)."""
    if e[0] == "&": return all(holds(x, world, pos, me) for x in e[1])
    if e[0] == "|": return any(holds(x, world, pos, me) for x in e[1])
    if e[0] == "!": return not holds(e[1][0], world, pos, me)
    t = FACING.index(me[1].get("facing", "north"))
    x, y, z = e[1]
    for _ in range(t): x, z = -z, x
    n = world.get((pos[0] + x, pos[1] + y, pos[2] + z))
    if "solid" in e[2]:
        return n is not None and n[0] == "solid"
    if e[2] and e[2][0][0] == "#": return n is not None and n[0] == e[2][0][1:]
    if n is None or n[0] != me[0]: return False
    for c in e[2]:
        if c[0] == "f" and c[1:].isdigit():
            if (FACING.index(n[1].get("facing", "north")) - t) % 4 != int(c[1:]): return False
        elif c[0] == "~":
            if n[1].get(c[1:]) != me[1].get(c[1:]): return False
        else:
            k, v = c.split("=")
            if n[1].get(k) not in v.split("/"): return False
    return True


def assemble(world, blocks):
    """세계의 mesh 블록을 모두 그 이웃대로 조립한다. 반환: [(pos, id, quads)] — 좌표는 1/16 칸."""
    out = []
    for pos, (i, st) in world.items():
        b = blocks.get(i)
        if b is None or not b.tiles: continue
        t = FACING.index(st.get("facing", "north"))
        m = Mesh()
        for p in b.tiles:
            if not all(st.get(k) in v.split("|") for k, v in p["when"].items()): continue
            if p["near"] and not holds(parse(p["near"]), world, pos, (i, st)): continue
            if p["of"] > 1 and (pos[0] * 7 + pos[1] * 3 + pos[2] * 5) % p["of"] != p["pick"]: continue
            m.add(p["mesh"].turned(t), tex=b.textures(st))
        out.append((pos, i, Mesh().add(m, tuple(v * 16 for v in pos))))
    return out


# ------------------------------------------------------------------ 벽을 따라가는 몰딩

def moulding(b, prof, when, texs=None, tex="mat/gold", back=(), same="", extra=None, pitch=4):
    """단면 prof = [(z, y)] (벽 = z 16). 왼쪽·오른쪽 절반을 이웃에 맞춰 이음·안쪽 모서리·바깥 모서리·끝으로 고른다.
    texs = 변마다 텍스처. back = 그리지 않을 변(벽에 닿는 면). extra(x0, x1) = 덧붙일 되풀이 무늬."""
    c = (same,) if same else ()
    for side in (0, 1):                      # 0 = 왼쪽(x 8~16), 1 = 오른쪽
        s = 1 if side == 0 else -1
        toward, away = ("f1", "f3") if side == 0 else ("f3", "f1")
        inner = at(0, 0, -1, away, *c)
        flat = Or(*[at(s, 0, 0, f, *c) for f in ("f0", "f1", "f3")])
        wrap = at(s, 0, 1, toward, *c)

        def half(cut, end, ends=False):
            m = Mesh()
            if side == 0: m.prism(prof, 8, end, tex, "x", "b" if ends else False, cut=(0, cut), skip=back, texs=texs)
            else: m.prism(prof, 16 - end, 8, tex, "x", "a" if ends else False, cut=(-cut, 0), skip=back, texs=texs)
            return m

        plain, cap = half(0, 16), half(0, 16, True)
        if extra: plain.add(extra(side)); cap.add(extra(side))
        b.tile(plain, when, And(Not(inner), flat))
        b.tile(cap, when, And(Not(inner), Not(flat), Not(wrap)))
        w = half(-1, 32)
        if extra: w.add(extra(side))
        b.tile(w, when, And(Not(inner), Not(flat), wrap))
        # 안쪽 모서리: 이 칸이 두 벽을 다 맡는다
        n = half(1, 0)
        run = Mesh()
        if side == 0: run.prism(prof, 16, 16, tex, "x", False, cut=(-1, 0), skip=back, texs=texs)
        else: run.prism(prof, 0, 0, tex, "x", False, cut=(0, 1), skip=back, texs=texs)
        n.add(run.turned(3 if side == 0 else 1))
        b.tile(n, when, inner)


# ------------------------------------------------------------------ 바닥·천장에 넓게 깔리는 판의 테두리

def border(b, prof, when, joined, tex="mat/gold", texs=None, corners=True, sides=(0, 1, 2, 3)):
    """끊긴 쪽마다 테두리. prof = [(가장자리에서 안쪽으로 들어간 거리, y)]. joined(k) = k 쪽으로 이어진다는 조건식.
    corners: 두 쪽이 다 이어져 있는데 대각선이 빈 안쪽 모서리도 채운다."""
    zs = [(p[0], p[1]) for p in prof]
    for k in sides:
        for side in (0, 1):
            other = (k + (1 if side == 0 else 3)) & 3
            mitre, plain = Mesh(), Mesh()
            if side == 0:
                mitre.prism(zs, 8, 16, tex, "x", False, cut=(0, -1), texs=texs)
                plain.prism(zs, 8, 16, tex, "x", False, texs=texs)
            else:
                mitre.prism(zs, 0, 8, tex, "x", False, cut=(1, 0), texs=texs)
                plain.prism(zs, 0, 8, tex, "x", False, texs=texs)
            b.tile(mitre.turned(k), when, And(Not(joined(k)), Not(joined(other))))
            b.tile(plain.turned(k), when, And(Not(joined(k)), joined(other)))
        if corners:
            d = [DIR[k][i] + DIR[(k + 1) & 3][i] for i in (0, 1)]
            c = Mesh()                                       # 앞(z=0)·왼쪽(x=16) 구석의 작은 ㄱ자
            c.prism(zs, 16, 16, tex, "x", False, cut=(-1, 0), texs=texs)
            q = Mesh().prism(zs, 0, 0, tex, "x", False, cut=(0, 1), texs=texs)
            c.add(q.turned(1))
            b.tile(c.turned(k), when, And(joined(k), joined((k + 1) & 3), Not(at(d[0], 0, d[1]))))


# ------------------------------------------------------------------ 겹친 면 찾기

def fights(quads, eps=0.004, small=0.02):
    """같은 평면에서 같은 쪽을 보며 겹치는 서로 다른 재질의 면 (깜빡임). quads = [(점, 텍스처, ...)]"""
    planes = {}
    for p, t, *_ in quads:
        n = Mesh.area(p)
        a = np.linalg.norm(n)
        if a < 1e-6: continue
        n = n / a
        planes.setdefault((tuple(np.round(n, 2) + 0.0), round(float(n @ p[0]) / 0.02)), []).append((p, t, n))
    bad = []
    for (_, d), l in planes.items():
        for i in range(len(l)):
            for j in range(i):
                (p, t, n), (q, u, m) = l[i], l[j]
                if t == u or abs(n @ p[0] - n @ q[0]) > eps or n @ m < 0.9999: continue
                ax = int(np.argmax(np.abs(n)))
                k = [x for x in range(3) if x != ax]
                if overlap(p[:, k], q[:, k]) > small: bad.append((t, u, p.round(2).tolist(), q.round(2).tolist()))
    return bad


def overlap(a, b):
    """볼록 다각형 둘이 겹치는 넓이."""
    def ccw(p):
        s = sum(p[i - 1][0] * p[i][1] - p[i][0] * p[i - 1][1] for i in range(len(p)))
        return p if s > 0 else p[::-1]
    a, b = [tuple(v) for v in ccw(a)], [tuple(v) for v in ccw(b)]
    for i in range(len(b)):
        (x0, y0), (x1, y1) = b[i], b[(i + 1) % len(b)]
        if abs(x0 - x1) + abs(y0 - y1) < 1e-9: continue
        f = lambda p: (x1 - x0) * (p[1] - y0) - (y1 - y0) * (p[0] - x0)
        out = []
        for j in range(len(a)):
            p, q = a[j], a[(j + 1) % len(a)]
            fp, fq = f(p), f(q)
            if fp >= 0: out.append(p)
            if fp * fq < 0:
                t = fp / (fp - fq)
                out.append((p[0] + (q[0] - p[0]) * t, p[1] + (q[1] - p[1]) * t))
        a = out
        if len(a) < 3: return 0
    return abs(sum(a[i - 1][0] * a[i][1] - a[i][0] * a[i - 1][1] for i in range(len(a)))) / 2
