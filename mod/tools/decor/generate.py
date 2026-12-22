"""꾸미기 블록의 모든 자원을 만든다: python tools/decor/generate.py [--no-textures]

블록 정의(blocks*.py) 하나에서 decor_blocks.json(코드가 읽는 정의), 블록·아이템 모델, 블록 상태, 텍스처, 번역,
태그, DECORATION_BLOCKS.md 와 decoration_blocks.json 까지 함께 나온다.
"""
import json
import math
import re
import shutil
import sys

import blocks
import blocks_bar      # noqa: F401
import blocks_festival      # noqa: F401
import blocks_outdoor      # noqa: F401
import blocks_arch      # noqa: F401
import blocks_gala      # noqa: F401
import docs
import icons
import names
import textures
from core import ASSETS, MOD, NS, RES, Model, write

B = blocks.BLOCKS
TOOLS = ["decor_tool", "string_lights", "pine_garland_line", "velvet_rope"]


def definition(b):
    o = {"id": b.id, "kind": b.kind, "place": b.place, "tab": b.tab, **{k: v for k, v in b.opt.items() if v not in ("", None)}}
    props = dict(b.props)
    if b.cells:
        o["parts"] = b.cells
    o["props"], o["defaults"] = props, b.defaults
    o["shapes"] = b.shapes or [dict(boxes=[[0, 0, 0, 16, 16, 16]])]
    for k, v in (("data", b.data), ("seats", b.seats), ("items", b.items)):
        if v:
            o[k] = v
    return o


def num(v):
    v = round(float(v), 3)
    return int(v) if v == int(v) else v


def mesh_state(b):
    """칸마다 굽는 다각형 모델 (자바 MeshModel). quads = [텍스처 번호, 빛, 점 12개(1/16 칸), uv 8개(0~1)] 의 반복."""
    tex, parts = [], []
    for t in b.tiles:
        out = []
        for p, x, light, uv, _ in t["mesh"].quads():
            if x not in tex: tex.append(x)
            out += [tex.index(x), light, *(num(v) for v in p.reshape(-1)), *(num(v) for v in uv.reshape(-1))]
        q = {"quads": out}
        if t["when"]: q["when"] = t["when"]
        if t["near"]: q["near"] = t["near"]
        if t["of"] > 1: q |= {"pick": t["pick"], "of": t["of"]}
        parts.append(q)
    slots = {k: {"prop": p, "values": {v: x for v, x in m.items() if x}} for k, (p, m) in b.tex.items()}
    return {"fabric:type": f"{NS}:mesh", "particle": b.particle, "slots": slots, "textures": tex, "parts": parts}


def fits(when, state):
    return all(state.get(k) in v.split("|") for k, v in when.items())


def item_parts(b, v):
    """아이템으로 보일 조각들: 이웃이 하나도 없는 모습."""
    s = dict(b.defaults, **v)
    out = []
    for p in b.parts:
        if "part" in b.props and "part" in p["when"]:
            s = dict(s, part=p["when"]["part"])
        if fits(p["when"], s) and p["pick"] == 0 and all(n.startswith("!") for n in p["near"].split(",") if n):
            out.append(p)
    return out


def display(a, c):
    """크기와 가운데에 맞춘 표시 자세. a..c = 모델 범위."""
    size = max(c[i] - a[i] for i in range(3))
    k = 16 / max(size, 7.5)
    mid = [(a[i] + c[i]) / 2 - 8 for i in range(3)]

    def pose(rot, s, move=(0, 0, 0)):
        s *= k
        x, y, z = (m * s for m in mid)
        rx, ry, rz = (math.radians(r) for r in rot)
        x, y = x * math.cos(rz) - y * math.sin(rz), x * math.sin(rz) + y * math.cos(rz)
        x, z = x * math.cos(ry) + z * math.sin(ry), -x * math.sin(ry) + z * math.cos(ry)
        y, z = y * math.cos(rx) - z * math.sin(rx), y * math.sin(rx) + z * math.cos(rx)
        return {"rotation": list(rot), "translation": [round(max(-80, min(80, m - t)), 3) for m, t in zip(move, (x, y, z))], "scale": [round(min(4, s), 4)] * 3}

    return {"gui": pose((30, 225, 0), 0.60), "ground": pose((0, 0, 0), 0.25, (0, 3, 0)), "fixed": pose((0, 180, 0), 0.5), "head": pose((0, 0, 0), 0.6, (0, 10, 0)),
            "thirdperson_righthand": pose((75, 45, 0), 0.375, (0, 2.5, 0)), "firstperson_righthand": pose((0, 45, 0), 0.40), "firstperson_lefthand": pose((0, 225, 0), 0.40)}


def ref(path):
    return {"type": "minecraft:model", "model": f"{NS}:{path}"}


def item_model(b, v, n, models):
    """아이템 하나의 모델 정의."""
    key = b.item_key(v) if hasattr(b, "item_key") else None
    if key is not None:
        name = f"item/decor/{b.id}/{key}"
        if name not in models:
            m = b.item_models[key].clean()
            a, c = m.extent()
            models[name] = m.json(None if max(c[i] - a[i] for i in range(3)) > 15 and b.id != "marquee_light" else display(a, c), b.particle)
        return ref(name)
    ps = item_parts(b, v)
    assert ps, (b.id, v)
    whole = Model()
    for p in ps:
        q = b.models[p["model"]]
        cell = b.cells[int(p["when"]["part"])] if b.cells else (0, 0, 0)
        whole.add(q, *(c * 16 for c in cell), turn=p["turn"], about=(8, 8, 8))
    a, c = whole.extent()
    if b.cells:
        s = min(1, 30 / max(c[i] - a[i] for i in range(3)))
        small = Model().add(whole, s=s, about=(8, 0, 8))
        a, c = small.extent()
        name = f"item/decor/{b.id}/{n}"
        models[name] = small.json(display(a, c), b.particle)
        return ref(name)
    size = max(c[i] - a[i] for i in range(3))
    refs = []
    for i, p in enumerate(ps):
        path = f"block/decor/{b.id}/{p['model']}"
        if 14 <= size <= 18 and not p["turn"]:
            refs.append(ref(path))
            continue
        name = f"item/decor/{b.id}/{n}_{i}"
        models[name] = {"parent": f"{NS}:{path}", "display": display(a, c)}
        refs.append(ref(name))
    return refs[0] if len(refs) == 1 else {"type": "minecraft:composite", "models": refs}


def select(b, keys, rows, models, flat=None):
    """속성 값에 따라 고르는 나무."""
    if not keys or len(rows) == 1:
        return ref(f"item/decor/{flat[rows[0][0]]}") if flat else item_model(b, rows[0][1], rows[0][0], models)
    k, groups = keys[0], {}
    for r in rows:
        groups.setdefault(r[1].get(k, b.defaults[k]), []).append(r)
    if len(groups) == 1:
        return select(b, keys[1:], rows, models, flat)
    cases = {v: select(b, keys[1:], g, models, flat) for v, g in groups.items()}
    fallback = cases.get(b.defaults[k]) or next(iter(cases.values()))
    return {"type": "minecraft:select", "property": "minecraft:block_state", "block_state_property": k, "cases": [{"when": v, "model": m} for v, m in cases.items()], "fallback": fallback}


def lang(path, i):
    old = json.loads(path.read_text(encoding="utf8"))
    ids = {b.id for b in B}
    keep = {k: v for k, v in old.items() if not (k.startswith("decor.newyearcountdown.") or k.startswith("itemGroup.newyearcountdown.decor_") or k in {f"block.{NS}.{x}" for x in ids} or k in {f"item.{NS}.{x}" for x in TOOLS})}
    new = {k: v[i] for k, v in names.MISC.items()}
    for b in B:
        new[f"block.{NS}.{b.id}"] = (b.ko, b.en)[i]
        if i == 0:
            for n, t in enumerate(b.tip):
                new[f"decor.{NS}.tip.{b.id}" + (f".{n}" if n else "")] = t
    used = {k for b in B for k in b.props} - {"part", "x", "z", "down", "up", "north", "south", "east", "west"}
    assert used <= set(names.PROPS), used - set(names.PROPS)
    fields = {f["key"] for b in B for f in b.data}
    assert fields <= set(names.FIELDS), fields - set(names.FIELDS)
    values = {v for b in B for k, p in b.props.items() if isinstance(p, list) for v in p} | {v for b in B for f in b.data for v in f.get("values", [])}
    missing = {v for v in values if v not in names.VALUES and not v.isdigit()}
    assert not missing, missing
    new |= {f"decor.{NS}.prop.{k}": v[i] for k, v in names.PROPS.items() if k in used}
    new |= {f"decor.{NS}.field.{k}": v[i] for k, v in names.FIELDS.items() if k in fields}
    new |= {f"decor.{NS}.value.{k}": v[i] for k, v in names.VALUES.items()} | {f"decor.{NS}.value.{k}": v[i] for k, v in names.OWN.items()}
    new |= {f"decor.{NS}.icon.{k}": (v if i == 0 else k) for k, v in names.ICONS.items()}
    text = json.dumps(keep | new, ensure_ascii=False, indent=2)
    path.write_text(re.sub("[\ue000-\uf8ff]", lambda m: "\\u%04x" % ord(m[0]), text) + "\n", encoding="utf8", newline="\n")


def main():
    for d in (ASSETS / "models/block/decor", ASSETS / "models/item/decor"):
        shutil.rmtree(d, ignore_errors=True)
    write(RES / "decor_blocks.json", [definition(b) for b in B])
    models = {}
    for b in B:
        if b.tiles:
            state = mesh_state(b)
        elif b.model:
            state = {"fabric:type": f"{NS}:{b.model[0]}", **b.model[1]}
        else:
            if not b.parts:
                models[f"block/decor/{b.id}/empty"] = {"textures": {"particle": f"{NS}:block/decor/{b.particle}"}}
                b.parts.append(dict(model="empty", when={}, near="", pick=0, of=1, turn=0))
            for n, m in b.models.items():
                models[f"block/decor/{b.id}/{n}"] = m.clean().json(particle=b.particle)
            ps = []
            for p in b.parts:
                q = {"model": f"{NS}:block/decor/{b.id}/{p['model']}"}
                if p["when"]: q["when"] = p["when"]
                if p["near"]: q["near"] = p["near"]
                if p["of"] > 1: q |= {"pick": p["pick"], "of": p["of"]}
                if p["turn"]: q["turn"] = p["turn"]
                ps.append(q)
            state = {"fabric:type": f"{NS}:connected", "parts": ps}
        if b.tiles:
            (ASSETS / f"blockstates/{b.id}.json").write_text(json.dumps({"variants": {"": state}}, separators=(",", ":")) + "\n", encoding="utf8", newline="\n")
        else:
            write(ASSETS / f"blockstates/{b.id}.json", {"variants": {"": state}})
        flat = icons.make(b)
        if flat:                    # 조립형·대형 장식: 그려서 줄인 평면 그림
            for n in range(len(flat)):
                models[f"item/decor/{flat[n]}"] = {"parent": "minecraft:item/generated", "textures": {"layer0": f"{NS}:item/decor/{flat[n]}"}}
            item = select(b, list(b.items[0]) if b.items else [], list(enumerate(b.items or [{}])), models, flat)
        elif b.icon:
            models[f"item/decor/{b.icon}"] = {"parent": "minecraft:item/generated", "textures": {"layer0": f"{NS}:item/decor/{b.icon}"}}
            item = ref(f"item/decor/{b.icon}")
        else:
            rows = list(enumerate(b.items or [{}]))
            item = select(b, list(b.items[0]) if b.items else [], rows, models)
        write(ASSETS / f"items/{b.id}.json", {"model": item})
    for t in TOOLS:
        models[f"item/decor/{t}"] = {"parent": "minecraft:item/" + ("handheld" if t == "decor_tool" else "generated"), "textures": {"layer0": f"{NS}:item/decor/{t}"}}
        write(ASSETS / f"items/{t}.json", {"model": ref(f"item/decor/{t}")})
    for n, m in models.items():
        write(ASSETS / f"models/{n}.json", m)
    if "--no-textures" not in sys.argv:
        textures.all()
    textures.palette()
    for i, n in enumerate(("ko_kr", "en_us")):
        lang(ASSETS / f"lang/{n}.json", i)
    tag = RES / f"data/{NS}/tags/block/creative_only.json"
    t = json.loads(tag.read_text(encoding="utf8"))
    ours = {f"{NS}:{b.id}" for b in B}
    t["values"] = [v for v in t["values"] if v not in ours] + [f"{NS}:{b.id}" for b in B]
    tag.write_text(json.dumps(t, ensure_ascii=False, indent=2) + "\n", encoding="utf8", newline="\n")
    icons.shapes()
    docs.write_docs(B, MOD.parent)
    states = sum(math.prod(4 if p == "facing" else 6 if p == "facing_all" else 2 if p == "bool" else p["max"] - p["min"] + 1 if isinstance(p, dict) else len(p) for p in b.props.values()) for b in B)
    quads = {n: sum(len(e["faces"]) for e in m.get("elements", [])) for n, m in models.items()}
    print(f"블록 {len(B)}개, 상태 {states}개, 모델 {len(models)}개, 단색 {len(blocks.Model and __import__('core').PAL.colors)}개")
    print("다각형 블록:", {b.id: (len(b.tiles), sum(len(t["mesh"].quads()) for t in b.tiles), (ASSETS / f"blockstates/{b.id}.json").stat().st_size // 1024) for b in B if b.tiles})
    print("면이 많은 모델:", sorted(((q, n) for n, q in quads.items()), reverse=True)[:12])
    used = {v.split("block/decor/")[1] for m in models.values() for v in m.get("textures", {}).values() if "block/decor/" in v}
    miss = [u for u in used if not (ASSETS / f"textures/block/decor/{u}.png").exists()]
    assert not miss, miss


if __name__ == "__main__":
    main()
