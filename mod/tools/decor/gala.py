"""개방형 2층 카지노의 조립 예시와 검사.

구조는 모두 상대 좌표다: 원점은 홀 안쪽 북서 구석, y=0 은 1층에 선 발 높이, x 는 정문에서 슬롯 쪽(동), z 는 남쪽.
명세의 실측 홀(40×67칸, 층간 8칸)에 맞춘 값이라 다른 크기의 홀에는 아래 치수만 바꾸면 된다.

  python gala.py                    예시 데이터팩(mod/examples/grand_casino)과 시험 자료(gala.json)를 다시 만든다
  python gala.py --check hall.json  실제 홀에서 뽑은 블록 목록 [[x,y,z,id,상태],…] (상대 좌표) 과의 간섭을 좌표로 보고한다
"""
import json
import sys
from collections import deque

from core import MOD, NS

W, D, UP = 40, 67, 8                       # 홀 안쪽 폭(x)·길이(z), 층간 높이
WEST, NORTH, SOUTH, EAST = 6, 10, 57, 36   # 회랑: x<6, z<10, z>=57, 두 팔은 x<36 까지
ROOF = 18                                  # 천장 안쪽 높이
STAIR = (8, 19)                            # 계단이 차지하는 x (11칸)
MARBLE, FLOOR = "minecraft:polished_blackstone_bricks", "minecraft:polished_blackstone"


def n(i):
    return i if ":" in i else f"{NS}:{i}"


class Build:
    def __init__(self):
        self.cells = {}

    def set(self, x, y, z, i, nbt="", **state):
        self.cells[x, y, z] = (n(i), {k: str(v).lower() for k, v in state.items()}, nbt)

    def fill(self, x0, y0, z0, x1, y1, z1, i, **state):
        for x in range(x0, x1 + 1):
            for y in range(y0, y1 + 1):
                for z in range(z0, z1 + 1):
                    self.set(x, y, z, i, **state)

    def drop(self, *at):
        self.cells.pop(at, None)


def stair(b, x0, y0, z0, wide=5, up=UP, wall=None, rail="gold", lit=True, runner="burgundy"):
    """동쪽(+x)으로 오르는 대계단: 폭 wide 에 양옆 난간 한 칸씩, up/2 칸 오르고 중간참 세 칸, 다시 up/2 칸.
    wall = "north"/"south" 이면 그쪽은 위층 바닥과 만나는 곳부터 벽이 된다 (난간이 위층 바닥에 박히지 않게)."""
    half, z1 = up // 2, z0 + wide + 1
    steps = [(i, i, "stair") for i in range(half)] + [(half + i, half - 1, "landing") for i in range(3)] + [(half + 3 + i, half + i, "stair") for i in range(up - half)]
    for i, h, piece in steps:
        x = x0 + i
        for z in range(z0, z1 + 1):
            side = z in (z0, z1)
            b.set(x, y0 + h, z, "grand_stair", facing="west", piece=piece, runner="none" if side else runner, lit=lit and piece == "stair", rods=True)
            if h > 0:
                b.fill(x, y0, z, x, y0 + h - 1, z, FLOOR)
        for z, f in ((z0, "north"), (z1, "south")):
            if wall == f and h + 3 >= up:            # 위층 바닥 옆: 벽으로 막고 난간은 위층에
                b.fill(x, y0, z, x, y0 + up - 1, z, MARBLE)
                continue
            b.set(x, y0 + h + 1, z, "balcony_railing", facing=f, design=rail, slope="flat" if piece == "landing" else ("up_left" if f == "north" else "up_right"))


def corner(b, y0, design="gold"):
    """ㄷ자 회랑의 바닥·앞면 마감·난간. y0 = 바닥 블록 높이."""
    for x in range(EAST):
        for z in range(D):
            if x < WEST or z < NORTH or z >= SOUTH:
                b.set(x, y0, z, FLOOR)
    for z in range(NORTH, SOUTH):
        b.set(WEST, y0, z, "gallery_fascia", facing="east", piece="band")
        b.set(WEST - 1, y0 + 1, z, "balcony_railing", facing="east", design=design)
    for x in range(WEST, EAST):
        b.set(x, y0, NORTH, "gallery_fascia", facing="south", piece="band")
        b.set(x, y0, SOUTH - 1, "gallery_fascia", facing="north", piece="band")
        b.set(x, y0 + 1, NORTH - 1, "balcony_railing", facing="south", design=design)
        b.set(x, y0 + 1, SOUTH, "balcony_railing", facing="north", design=design)
    for z in list(range(NORTH)) + list(range(SOUTH, D)):
        b.set(EAST, y0, z, "gallery_fascia", facing="east", piece="band")
        if z not in (NORTH - 1, SOUTH):
            b.set(EAST - 1, y0 + 1, z, "balcony_railing", facing="east", design=design)


def skylight(b, cx, y, cz, wide=13, long=21, length=56, size=13):
    """유리 천장 한 판과 가운데 장미 장식, 그 아래 복층용 샹들리에."""
    b.fill(cx - wide // 2, y, cz - long // 2, cx + wide // 2, y, cz + long // 2, "luminous_skylight", glass="champagne", lit=True, facing="north", piece="panel")
    b.set(cx, y, cz, "luminous_skylight", f'{{Width:{wide},Length:{long},Pattern:"deco_fan",Metal:"brass"}}', glass="champagne", lit=True, facing="north", piece="rosette")
    b.set(cx, y - 1, cz, "chandelier", f'{{Size:{size},Design:"grand",Length:{length},Raise:8,Tiers:3,Body:5,SideChains:1b,Group:"홀"}}', light=15)


COLUMNS_W = (14, 19, 24, 29, 36, 42, 49, 54)     # 서쪽 회랑 아래 기둥의 z (탁자 줄 사이 통로 자리, 정문 축은 비운다)
COLUMNS_N, COLUMNS_S = (20, 25, 30, 34), (20, 28, 35)


def hall():
    b = Build()
    corner(b, UP - 1)
    for z0, inner in ((3, "south"), (57, "north")):
        z1, outer = z0 + 6, "north" if inner == "south" else "south"
        guard = z0 if outer == "north" else z1                      # 위층 통로 쪽 줄
        b_in = z1 if outer == "north" else z0
        for x in range(*STAIR):                                     # 계단 자리는 바닥을 비운다
            for z in range(z0, z1 + 1):
                b.drop(x, UP - 1, z), b.drop(x, UP, z)
            b.drop(x, UP - 1, z1 + 1 if inner == "south" else z0 - 1)   # 계단 옆면에는 앞면 마감이 없다
        stair(b, STAIR[0], 0, z0, wall=outer)
        for x in range(*STAIR):
            if x < STAIR[1] - 3:
                b.set(x, UP - 1, guard, FLOOR)
            b.set(x, UP, guard, "balcony_railing", facing=inner, design="gold")
        for z in range(z0, z1 + 1):                                  # 계단 아래쪽 끝 위: 위층 바닥의 잘린 면
            if z not in (guard, b_in):
                b.set(STAIR[0] - 1, UP, z, "balcony_railing", facing="east", design="gold")
    # 아래에서 받치는 기둥과 까치발
    def column(x, z, side):
        b.fill(x, 0, z, x, UP - 2, z, "classical_column", material="marble", shape="fluted", gold=True)
        for f, dx, dz in (("north", 0, -1), ("south", 0, 1)) if side == "x" else (("west", -1, 0), ("east", 1, 0)):
            b.set(x + dx, UP - 2, z + dz, "gallery_bracket", facing=f, style="scroll", material="walnut", reach=1, drop=1)
    for z in COLUMNS_W:
        column(WEST - 1, z, "x")
        b.set(0, UP - 2, z, "gallery_bracket", facing="east", style="scroll", material="walnut", reach=2, drop=2)
    for x in COLUMNS_N:
        column(x, NORTH - 1, "z")
    for x in COLUMNS_S:
        column(x, SOUTH, "z")
    # 벨벳 드레이프: 회랑 앞면 바로 아래, 기둥과 기둥 사이
    for x, w in ((23, 5), (28, 5)):
        b.set(x, UP - 2, NORTH, "balcony_swag", f'{{Width:{w},Sag:10,EndLeft:{int(x == 23)}b,EndRight:{int(x == 28)}b}}', facing="south")
        b.set(x, UP - 2, SOUTH - 1, "balcony_swag", f'{{Width:{w},Sag:10,EndLeft:{int(x == 28)}b,EndRight:{int(x == 23)}b}}', facing="north")
    # 천장
    b.fill(0, ROOF, 0, W - 1, ROOF, D - 1, "ceiling_panel", design="coffered", lit=False)
    skylight(b, 21, ROOF, 33)
    return b


def parts():
    """문서에 싣는 작은 조립 예시들."""
    out = {}
    b = Build(); stair(b, 0, 0, 0); out["stair"] = ("층간 8칸, 보행 폭 5칸 대계단 (양옆 난간 한 칸씩, 동쪽으로 오름, 11칸)", b)
    b = Build()
    for x in range(8):
        for z in range(8):
            if x < 4 or z < 4:
                b.set(x, 0, z, FLOOR)
    for i in range(4, 8):
        b.set(4, 0, i, "gallery_fascia", facing="east", piece="band"); b.set(i, 0, 4, "gallery_fascia", facing="south", piece="band")
        b.set(3, 1, i, "balcony_railing", facing="east", design="gold"); b.set(i, 1, 3, "balcony_railing", facing="south", design="gold")
    out["corner"] = ("ㄷ자 회랑의 안쪽 모서리 (가운데가 빈 쪽이 남동쪽)", b)
    b = Build(); skylight(b, 6, 0, 10, 13, 21); out["skylight"] = ("13×21 유리 천장, 가운데 장미 장식과 지름 13 샹들리에", b)
    return out


def command(at, cell, end=None):
    i, st, nbt = cell
    s = f"{i}[{','.join(f'{k}={v}' for k, v in st.items())}]" if st else i
    rel = lambda p: " ".join(f"~{v or ''}" for v in p)
    return f"fill {rel(at)} {rel(end)} {s}" if end and end != at else f"setblock {rel(at)} {s}{nbt}"


def commands(b):
    """같은 상태가 x 로 이어지면 /fill 로 묶는다. 아래에서 위로."""
    out, done = [], set()
    for at in sorted(b.cells, key=lambda p: (p[1], p[2], p[0])):
        if at in done:
            continue
        x, y, z = at
        c, e = b.cells[at], x
        while not c[2] and b.cells.get((e + 1, y, z)) == c:
            e += 1
        z1 = z
        while not c[2] and all(b.cells.get((q, y, z1 + 1)) == c and (q, y, z1 + 1) not in done for q in range(x, e + 1)):
            z1 += 1
        done |= {(q, y, r) for q in range(x, e + 1) for r in range(z, z1 + 1)}
        out.append(command(at, c, (e, y, z1)))
    return out


# ------------------------------------------------------------------ 검사

def top(cell, x_low):
    """이 칸의 발판 높이. 대계단은 낮은 쪽 반 칸이 0.5."""
    return 1.0


def solid(cell):
    i = cell[0].split(":")[1]
    return i not in ("gallery_fascia", "gallery_bracket", "balcony_swag", "chandelier", "light", "wall_sconce", "neon_sign", "air", "casino_carpet", "velvet_curtain", "bar_prop", "chip_pile", "mirror", "curtain_lights")


def walk(cells, start, floor=0):
    """설 수 있는 칸을 넓이 우선으로 잇는다. 칸 (x, 발 높이, z), 계단은 한 칸에 한 칸씩 오르내린다."""
    def stand(x, y, z):
        c = cells.get((x, y, z))
        if c and solid(c):
            return False
        under = cells.get((x, y - 1, z))
        if not (y == floor and 0 <= x < W and 0 <= z < D) and not (under and solid(under) and "railing" not in under[0]):
            return False
        return not any((q := cells.get((x, y + k, z))) and solid(q) for k in (1, 2))
    seen, todo = {start}, deque([start])
    while todo:
        x, y, z = todo.popleft()
        for dx, dz in ((1, 0), (-1, 0), (0, 1), (0, -1)):
            for dy in (0, 1, -1):
                p = (x + dx, y + dy, z + dz)
                if p in seen or not stand(*p):
                    continue
                if dy:                                         # 대계단에서만 높이가 바뀐다
                    hi = (x, y - 1, z) if dy < 0 else (p[0], p[1] - 1, p[2])
                    if "grand_stair" not in cells.get(hi, ("",))[0]:
                        continue
                seen.add(p); todo.append(p)
    return seen


def check(b, extra=None, start=(1, 0, 46)):
    """합격 기준을 좌표로 확인한다. 결과는 (통과 여부, 설명) 목록."""
    cells = dict(extra or {}); cells.update(b.cells)
    seen, out = walk(cells, start), []
    say = lambda ok, t: out.append((bool(ok), t))
    up2 = {(x, z) for x, y, z in seen if y == UP}
    for name, z in (("북쪽", 6), ("남쪽", 60)):
        line = [(x, y, z) for x, y, _ in [(8, 1, 0), (9, 2, 0), (10, 3, 0), (11, 4, 0), (12, 4, 0), (13, 4, 0), (14, 4, 0), (15, 5, 0), (16, 6, 0), (17, 7, 0), (18, 8, 0)]]
        for dz in range(-2, 3):
            miss = [p for p in ((x, y, q + dz) for x, y, q in line) if p not in seen]
            if miss:
                break
        say(not miss, f"{name} 계단: 폭 5칸 모두 아래에서 위까지 머리 위 3칸을 두고 이어짐" + (f" — 막힌 칸 {miss[:4]}" if miss else ""))
        say(all((x, z + dz) in up2 for x in range(19, 22) for dz in range(-2, 3)), f"{name} 계단 위 평지 3칸 (x 19–21)")
        say(all((7 - k, 0, z + dz) in seen for k in range(3) for dz in range(-2, 3)), f"{name} 계단 앞 1층 3칸 (x 5–7) 이 비어 있음" + "".join(f" — {(7 - k, 0, z + dz)}" for k in range(3) for dz in range(-2, 3) if (7 - k, 0, z + dz) not in seen)[:80])
    say((34, 1) in up2 and (34, 65) in up2 and (2, 33) in up2, "회랑 한쪽 끝 (34, 8, 1) 에서 서쪽 (2, 8, 33) 을 지나 다른 끝 (34, 8, 65) 까지 걸어서 이어짐")
    narrow = [z for z in range(NORTH, SOUTH) if sum((x, z) in up2 for x in range(WEST)) < 3] + [x for x in range(*STAIR) if sum((x, z) in up2 for z in range(3)) < 3 or sum((x, z) in up2 for z in range(64, 67)) < 3]
    say(not narrow, "2층 통로는 어디서나 3칸 이상 (계단 옆 통로 포함)")
    say(all((x, 0, z) in seen for x in range(0, 38) for z in range(44, 49)), "1층 정문 축 (z 44–48) 폭 5칸이 슬롯 앞까지 비어 있음" + "".join(f" — {(x, z)}" for x in range(0, 38) for z in range(44, 49) if (x, 0, z) not in seen)[:60])
    edge = []
    for x, z in up2:
        for dx, dz in ((1, 0), (-1, 0), (0, 1), (0, -1)):
            q, r = x + dx, z + dz
            below = cells.get((q, UP - 1, r))
            if 0 <= q < W and 0 <= r < D and not (below and solid(below)) and (q, UP - 1, r) not in seen and "railing" not in cells.get((q, UP, r), ("",))[0]:
                edge.append((x, z))
    say(not edge, "낭떠러지 옆에 난간이 없는 칸 없음" + (f" — {sorted(set(edge))[:6]}" if edge else ""))
    void = [p for p in b.cells if p[0] >= WEST + 1 and NORTH < p[2] < SOUTH - 1 and p[1] < ROOF - 1]
    say(not void, "가운데 x 7–39, z 11–55 에는 지붕 아래로 아무것도 놓지 않음 (샹들리에만 매달림)")
    return out


def sight(cells, eye, to):
    """눈에서 목표까지 막는 첫 칸. 없으면 None."""
    k = 400
    for i in range(1, k):
        p = tuple(int((eye[j] + (to[j] - eye[j]) * i / k) // 1) for j in range(3))
        if p == tuple(int(v // 1) for v in to):
            return None
        c = cells.get(p)
        if c and solid(c) and "railing" not in c[0] and "glass" not in c[0]:
            return p, c[0]
    return None


def clashes(b, extra):
    """실제 홀에 이미 있는 것과 겹치는 자리를 블록 종류별로."""
    out = {}
    for p in b.cells:
        c = extra.get(p)
        if c and c[0] != "minecraft:light":
            out.setdefault((c[0].split(":")[1].replace("_part", ""), b.cells[p][0].split(":")[1]), []).append(p)
    return out


def write():
    root = MOD / "examples/grand_casino"
    f = root / "data/gala/function"
    f.mkdir(parents=True, exist_ok=True)
    (root / "pack.mcmeta").write_text(json.dumps({"pack": {"description": "개방형 2층 카지노 조립 예시 (시험 월드용)", "min_format": 101, "max_format": 9999}}, ensure_ascii=False, indent=2) + "\n", encoding="utf8", newline="\n")
    h = hall()
    (f / "hall.mcfunction").write_text("# 서 있는 칸 = 홀 안쪽 북서 구석, 1층 발 높이. 40×67칸, 높이 19칸을 쓴다. 시험 월드에서만 쓸 것\n" + "\n".join(commands(h)) + "\n", encoding="utf8", newline="\n")
    for k, (t, b) in parts().items():
        (f / f"{k}.mcfunction").write_text(f"# {t}\n" + "\n".join(commands(b)) + "\n", encoding="utf8", newline="\n")
    test = MOD / "src/test/resources"
    test.mkdir(parents=True, exist_ok=True)
    (test / "gala.json").write_text(json.dumps([[*p, c[0], c[1], c[2]] for p, c in sorted(h.cells.items()) if p[1] < ROOF - 1], ensure_ascii=False, separators=(",", ":")) + "\n", encoding="utf8", newline="\n")
    return h


if __name__ == "__main__":
    h = write()
    extra = {}
    if "--check" in sys.argv:
        extra = {(x, y, z): (i, p, "") for x, y, z, i, p in json.load(open(sys.argv[sys.argv.index("--check") + 1], encoding="utf8"))}
        for (was, new), at in sorted(clashes(h, extra).items(), key=lambda e: -len(e[1])):
            print(f"겹침 {was} ↔ {new}: {len(at)}칸, x {min(p[0] for p in at)}~{max(p[0] for p in at)}, y {min(p[1] for p in at)}~{max(p[1] for p in at)}, z {min(p[2] for p in at)}~{max(p[2] for p in at)}")
    for ok, t in check(h, extra):
        print("통과" if ok else "실패", t)
