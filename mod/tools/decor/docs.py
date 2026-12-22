"""DECORATION_BLOCKS.md (사람용) 와 decoration_blocks.json (기계용) 을 쓴다."""
import json

import docs_more
import zones
from core import NS

TABS = {"decor_arch": "유럽 건축", "decor_lights": "조명·네온", "decor_casino": "카지노", "decor_bar": "바·라운지", "decor_christmas": "크리스마스·새해", "decor_korean": "한국 전통", "decor_outdoor": "야외"}
BE = {"sign": "decor", "link": "decor_link", "storage": "decor_storage"}
CREATE = {"sign": "한 칸만 놓으면 된다. 큰 모양은 설정(NBT)대로 그 칸 둘레에 그려진다.", "link": "한 칸짜리 끝점 여럿을 놓고 Links 로 잇는다."}


def props_of(b):
    out = {}
    for k, p in b.props.items():
        out[k] = ["north", "east", "south", "west"] if p == "facing" else ["north", "east", "south", "west", "up", "down"] if p == "facing_all" else ["true", "false"] if p == "bool" else [str(i) for i in range(p["min"], p["max"] + 1)] if isinstance(p, dict) else p
    return out


def extent(b):
    """모델이 실제로 차지하는 범위 (칸, 북쪽을 볼 때 기준 칸 원점)."""
    lo, hi = [0, 0, 0], [16, 16, 16]
    first = True
    for p in b.parts:
        m = b.models.get(p["model"])
        if not m or not m.boxes:
            continue
        a, c = m.extent()
        cell = b.cells[int(p["when"]["part"])] if b.cells and "part" in p["when"] else (0, 0, 0)
        a, c = [a[i] + cell[i] * 16 for i in range(3)], [c[i] + cell[i] * 16 for i in range(3)]
        lo = a if first else [min(x, y) for x, y in zip(lo, a)]
        hi = c if first else [max(x, y) for x, y in zip(hi, c)]
        first = False
    if first and b.shapes:
        bs = [x for s in b.shapes for x in s["boxes"]]
        lo, hi = [min(x[i] for x in bs) for i in range(3)], [max(x[i + 3] for x in bs) for i in range(3)]
    return [round(v / 16, 2) for v in lo], [round(v / 16, 2) for v in hi]


def light(b):
    o = b.opt
    n = o.get("light", 0)
    if o.get("light_prop") == "light":
        return "light 속성 값 그대로 (0–15)"
    if o.get("light_prop"):
        return f"{o['light_prop']}=true 일 때 {n}, 아니면 0"
    if o.get("light_when"):
        k, v = o["light_when"].split("=")
        return f"{k}={v.replace('|', '·')} 일 때 {n}, 아니면 0"
    return str(n)


def nbt_value(f, v=None):
    v = f["default"] if v is None else v
    return ("1b" if v else "0b") if f["type"] == "bool" else str(v) if f["type"] == "int" else json.dumps(v, ensure_ascii=False)


EXAMPLE = {"neon_sign": {"Text": "HAPPY\nNEW YEAR", "Color": "#ffd694", "BorderColor": "#ff3b30", "Width": 5, "Height": 3}, "chandelier": {"Size": 7, "Design": "classic", "Length": 40}, "countdown_board": {"Style": "led", "Width": 9, "Height": 4},
           "jackpot_board": {"Width": 7, "Height": 3}, "hanok_plaque": {"Text": "보신각", "Width": 3}, "aframe_sign": {"Text": "오늘의 메뉴\n뱅쇼"}, "signpost": {"Text1": "카지노", "Dir1": "right"}}


def examples(b):
    st = ",".join(f"{k}={v}" for k, v in b.defaults.items() if k not in ("part",))
    base = f"{NS}:{b.id}" + (f"[{st}]" if st else "")
    if b.kind == "sign":
        d = EXAMPLE.get(b.id, {})
        nbt = "{" + ",".join(f"{f['key']}:{nbt_value(f, d.get(f['key']))}" for f in b.data if f["key"] in d) + "}"
        return nbt, [f"/setblock ~ ~ ~ {base}{nbt}"]
    if b.kind == "link":
        c = "Kind:\"lights\",Color:\"warm\",Bulb:\"globe\",Mode:\"steady\",Speed:3,Bright:80,Spacing:10,Sag:6,Wire:\"black\"" if b.id == "light_hook" else "Rope:\"red\",Sag:18"
        to = "[I;12,0,5]" if b.id == "light_hook" else "[I;2,0,0]"
        nbt = f"{{Links:[{{To:{to},{c}}}]}}"
        off = "~12 ~ ~5" if b.id == "light_hook" else "~2 ~ ~"
        return nbt, [f"/setblock {off} {base}", f"/setblock ~ ~ ~ {base}{nbt}"]
    if b.kind == "storage":
        return "{Items:[{Slot:0b,id:\"minecraft:cookie\",count:8}]}", [f"/setblock ~ ~ ~ {base}{{Items:[{{Slot:0b,id:\"minecraft:cookie\",count:8}}]}}"]
    if b.cells:
        return "", [f"/setblock ~{c[0] or ''} ~{c[1] or ''} ~{c[2] or ''} {base[:-1]},part={i}]" for i, c in enumerate(b.cells)]
    if "medallion" in b.id:
        return "", [f"/setblock ~ ~ ~ {NS}:{b.id}[color=burgundy,size=5,x=0,z=0]", "(x=0..4, z=0..4 를 25칸에 차례로)"]
    if b.id == "tree_ornament":
        return "", [f"/setblock ~ ~ ~ {NS}:{b.id}[kind=ball_red,down=false,north=true]"]
    if b.opt.get("full") or b.kind == "carpet" or b.id in ("marquee_light", "liquor_shelf", "velvet_curtain", "pillar"):
        return "", [f"/setblock ~ ~ ~ {base}", f"/fill ~ ~ ~ ~7 ~{0 if b.kind == 'carpet' else 3} ~{7 if b.kind == 'carpet' else 0} {base}"]
    return "", [f"/setblock ~ ~ ~ {base}"]


CONNECT = {"casino_carpet": "같은 color 의 카펫과 이어지고, 끊기는 쪽에 테두리(border=auto).", "casino_carpet_block": "같은 color 의 카펫 블록과 이어지고, 끊기는 쪽에 테두리(border=auto).", "wall_panel": "같은 블록끼리 위아래를 보고 걸레받이·몰딩을 정한다(trim=auto). 바탕 무늬는 월드 좌표로 이어진다.",
           "marquee_light": "같은 facing 의 이웃과 상하좌우로 이어진다.", "liquor_shelf": "상하좌우의 같은 블록과 이어진다.", "pillar": "위아래의 같은 블록과 이어진다.", "velvet_curtain": "위아래의 같은 블록과 이어진다.", "ceiling_moulding": "안쪽·바깥쪽 모서리를 이웃의 방향으로 정한다.",
           "velvet_sofa": "좌우의 같은 블록과 이어지고, 앞 이웃이 옆을 보면 코너가 된다.", "log_bench": "좌우로 이어진다.", "park_bench": "좌우로 이어진다.", "giwa_roof": "안쪽·바깥쪽 모서리를 이웃의 방향으로 정한다 (slope·eave).", "munsal_window": "상하좌우로 이어지면 사이 문틀이 사라진다.",
           "stall_awning": "좌우로 이어지면 사이 지지대가 사라진다.", "light_hook": "Links 로 최대 48칸, 한 끝에서 16줄까지.", "rope_stanchion": "Links 로 최대 48칸, 손으로 놓으면 3칸 안의 기둥과 저절로 이어진다."}

CONNECT.update(docs_more.CONNECT)
EXAMPLE.update(docs_more.EXAMPLE)


MAP = """## 설빛항 2027 추천 크기

카지노 45×71, 천장 11~12칸을 기준으로 한 값이다.

| 자리 | 추천 |
|---|---|
| 홀 가운데 | 샹들리에 `Size:9,Design:"classic",Length:48` 하나, 양옆에 `Size:7,Design:"tiered"` |
| 테이블 구역 | 구역마다 카펫 색을 나누고(버건디·에메랄드·네이비) 사이 통로는 `pattern=plain`, 입구에 7×7 원형 문양 |
| 슬롯머신 12대 줄 위 | 마키 조명 12칸 `mode=chase`, 그 위 벽에 잭팟 전광판 `Width:9,Height:4` |
| 게임 구역 간판 | 네온사인 `Width:5,Height:2` 천장 매달기 `mount=ceiling,DoubleSided:1b,Drop:8` |
| 바 뒷벽 | 양주 진열장 가로 9~13칸 × 세로 3칸 |
| 정문 바깥 | 네온사인 `Width:12,Height:5`, 레드 카펫, 로프 기둥 2칸 간격 |
| 보신각 광장 | 카운트다운 전광판 `Width:12,Height:5,Style:"led",DoubleSided:1b` |
| 눈꽃 마을·항구 | 줄조명 가로 20~32칸, 처짐 6~10, 간격 12, 가로등 8칸 간격 |

샹들리에 빛은 천장에서 나오므로 바닥은 벽등(4~6칸 간격)이나 `minecraft:light` 로 채운다.
"""


def write_docs(B, root):
    rows, md = [], []
    md.append("# 꾸미기 블록 (DECORATION_BLOCKS)\n")
    md.append("이 문서는 `mod/tools/decor/generate.py` 가 블록 정의에서 만든다. 손으로 고치지 말고 정의를 고친 뒤 다시 만들 것. 같은 내용의 기계용 자료는 `decoration_blocks.json`.\n")
    md.append("## 공통 규칙\n")
    md.append("- **방향**: `facing` 은 앞면이 보는 쪽. 아래 크기는 모두 `facing=north`, 기준 칸의 북서쪽 아래 구석을 (0,0,0) 으로 한 칸 단위. 다른 방향은 칸 가운데를 축으로 시계 방향(북→동→남→서)으로 돌린 것이다.\n"
              "- **이어지는 모습은 상태에 저장하지 않는다.** 소파 팔걸이·진열장 틀·몰딩 모서리·카펫 테두리는 클라이언트가 이웃 블록을 보고 그린다. `/fill` 이나 외부 편집기로 놓아도 이웃 갱신 없이 이어진다.\n"
              "- **여러 칸 구조물**(`part` 속성이 있는 블록)은 모든 칸을 같은 상태로, `part` 만 다르게 놓는다. 칸 자리는 `facing=north` 기준이고 다른 방향이면 (x,z) 를 시계 방향으로 돌린다: east (−z,x), south (−x,−z), west (z,−x). 한 칸이 사라지면 나머지도 사라진다.\n"
              "- **블록 엔티티**: 값을 적지 않은 키는 기본값, 범위를 벗어난 값은 가장 가까운 값(고르기·색은 기본값)이 된다. 틱을 돌지 않는다. 월드 파일에 직접 쓸 때는 `id`, `x`, `y`, `z` 와 아래 키를 함께 적는다. 블록만 있고 블록 엔티티가 없으면 불러올 때 기본값으로 채워진다.\n"
              "- **색**은 `\"#rrggbb\"` 문자열.\n"
              "- 모든 꾸미기 블록은 크리에이티브에서만 부수고 놓을 수 있고(피스톤에 밀리지 않음) 떨어지는 아이템이 없다.\n"
              "- 월드 파일을 직접 편집하면 조명 값이 다시 계산되지 않을 수 있다. 빛을 내는 블록을 놓은 청크는 조명 자료를 지워 게임이 다시 계산하게 할 것.\n")
    md.append("## 줄(줄조명·솔가지 줄·벨벳 로프)의 자료 구조\n")
    md.append("줄은 **한쪽 끝에만** 저장한다. 상대 끝에도 같은 종류의 블록이 있어야 보이고, 서버는 상대 끝 청크가 불리면 블록이 있는지 확인해 없으면 줄을 지운다. `To` 는 이 블록에서 상대 블록까지의 상대 좌표라 구조물을 통째로 옮겨도 된다 (회전하면 `To` 도 돌려야 한다).\n\n"
              "```\n{id:\"newyearcountdown:decor_link\", Links:[{To:[I;dx,dy,dz], Kind:\"lights\", Color:\"warm\", ...}, ...]}\n```\n\n"
              "줄 모양은 두 고리 사이의 포물선이고 가운데가 수평 거리의 `Sag` % 만큼 처진다. 최대 48칸. 매달리는 점: 고리는 붙은 면에서 2.6/16 칸, 로프 기둥은 높이 14.2/16 칸.\n")
    md.append("## 목록\n\n| 갈래 | 이름 | ID |\n|---|---|---|")
    for b in B:
        md.append(f"| {TABS[b.tab]} | {b.ko} | `{NS}:{b.id}` |")
    tab = None
    for b in B:
        if b.tab != tab:
            tab = b.tab
            md.append(f"\n## {TABS[tab]}\n")
        lo, hi = extent(b)
        be = f"{NS}:{BE[b.kind]}" if b.kind in BE else None
        nbt, cmds = examples(b)
        cells = len(b.cells) or 1
        col = "없음" if b.opt.get("collision") == "none" else "꽉 찬 블록" if b.opt.get("full") else "모양대로"
        where = {"floor": "앞면이 놓는 사람을 본다", "wall": "누른 벽에 붙고 앞면이 벽 바깥을 본다", "face": "누른 면에 붙는다 (여섯 방향)", "mount": "누른 면에 따라 mount 가 벽·천장·바닥으로 정해진다"}[b.place]
        origin = "기준 칸(part=0)" if b.cells else "놓은 칸"
        ps = props_of(b)
        md.append(f"### {b.ko} — `{NS}:{b.id}`\n")
        md.append(f"- 크기: 블록 {cells}칸" + (f" (part 자리 {', '.join(f'{i}:({c[0]},{c[1]},{c[2]})' for i, c in enumerate(b.cells))})" if b.cells else "") + f", 모델 범위 {tuple(lo)} – {tuple(hi)}" + (" + 설정에 따른 모양" if b.kind in ("sign", "link") else ""))
        md += docs_more.extent_lines(b)
        md.append(f"- 기준점: {origin}. 놓기: {where}")
        md.append("- 방향: " + (", ".join(ps["facing"]) if "facing" in ps else "없음"))
        md.append("- 상태 속성: " + ("; ".join(f"`{k}` = {'0–' + v[-1] if v[0] == '0' and len(v) > 8 else ' | '.join(v)}" + (f" (기본 {b.defaults[k]})" if k in b.defaults else "") for k, v in ps.items()) or "없음"))
        if be:
            md.append(f"- 블록 엔티티: `{be}`")
            if b.data:
                md.append("\n  | 키 | 종류 | 기본값 | 허용값 |\n  |---|---|---|---|")
                for f in b.data:
                    ok = " / ".join(f["values"]) if f["type"] == "enum" else f"{f.get('min', 0)}–{f.get('max', 100)}" if f["type"] == "int" else "#rrggbb" if f["type"] == "color" else f"최대 {f.get('max', 64)}자, 줄바꿈 \\n" if f["type"] == "string" else "0b / 1b"
                    md.append(f"  | `{f['key']}` | {f['type']} | `{nbt_value(f)}` | {ok} |")
                md.append("")
        else:
            md.append("- 블록 엔티티: 없음")
        if nbt:
            md.append(f"- NBT 예: `{nbt}`".replace("\n", "\\n"))
        md.append("- 명령 예:\n\n  ```\n  " + "\n  ".join(cmds) + "\n  ```")
        md.append(f"- 연결: {CONNECT.get(b.id, '없음')}")
        md.append(f"- 충돌: {col}. 밝기: {light(b)}")
        if b.kind in CREATE:
            md.append(f"- 큰 구조물: {CREATE[b.kind]}")
        if b.seats:
            md.append(f"- 앉는 자리 {len(b.seats)}곳 (우클릭)")
        for t in (b.note, docs_more.NOTES.get(b.id)):
            if t:
                md.append(f"- 주의: {t}")
        md.append("")
        rows.append({"id": f"{NS}:{b.id}", "name_ko": b.ko, "name_en": b.en, "category": b.tab, "cells": b.cells or [[0, 0, 0]], "model_min": lo, "model_max": hi, "placement": b.place, "properties": ps, "defaults": b.defaults,
                     "block_entity": be, "data": b.data, "nbt_example": nbt, "commands": cmds, "connects": CONNECT.get(b.id, ""), "collision": b.opt.get("collision", "full" if b.opt.get("full") else "shape"),
                     "shapes": b.shapes or [{"boxes": [[0, 0, 0, 16, 16, 16]]}], "light": light(b), "seats": b.seats, "note": b.note, **({"extent": [{"state": s, "right_up_front": e} for s, e in docs_more.formulas(b)], "extent_samples": docs_more.samples(b)} if docs_more.formulas(b) else {})})
    md.append(MAP)
    md.append(docs_more.markdown())
    md.append(zones.markdown())
    text = "\n".join(md)
    # 명령 예 안의 실제 줄바꿈은 \n 으로
    (root / "DECORATION_BLOCKS.md").write_text(text + "\n", encoding="utf8", newline="\n")
    (root / "decoration_blocks.json").write_text(json.dumps({"mod": NS, "minecraft": "26.3", "coordinates": "facing=north, 1/16 block for shapes, blocks for model_min/model_max", "link_block_entity": {"id": f"{NS}:decor_link", "Links": [{"To": "[I;dx,dy,dz]", "...": "data keys of the anchor block"}], "max_length": 48, "max_links_per_end": 16}, "protected_zones": zones.data(), **docs_more.data(), "blocks": rows}, ensure_ascii=False, indent=1) + "\n", encoding="utf8", newline="\n")
