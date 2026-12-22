"""2차 확장의 문서 조각: 크기 공식, 연결 규칙, 조명 그룹, 조립 예시. docs.py 가 합친다."""
import json
import math

import gala
from core import NS

CONNECT = {
    "facade_moulding": "같은 material·depth·style 끼리 이어지고, 뒤나 앞 이웃이 옆을 보면 안쪽·바깥쪽 모서리가 된다. pilaster 는 위아래로 이어져 받침과 머리가 끝에만 생긴다.",
    "sloped_roof": "이웃 slope 의 방향으로 외각·내각·끝단을 정하고, 옆이 끊기면 측면 삼각 마감이 생긴다. 완만(gentle_low→gentle_high, 두 칸에 한 칸)과 급경사(steep_low 위에 steep_high, 한 칸에 두 칸)는 낮은 조각과 높은 조각을 짝지어 놓는다. 두 비탈이 만나는 꼭대기는 piece=ridge.",
    "classical_column": "위아래의 같은 블록과 한 기둥이 된다. piece=auto 면 받침은 맨 아래, 기둥머리는 맨 위에만 생긴다.",
    "balcony_railing": "앞면(facing)이 바깥. 좌우로 이어지고, 뒤 이웃이 옆을 보면 모서리, 끊긴 곳에는 끝 기둥. 비탈(slope)은 앞면을 등지고 섰을 때가 아니라 **안쪽에서 바깥을 볼 때** 오른손 쪽(facing 의 시계 방향)으로 오르면 up_left, 왼손 쪽으로 오르면 up_right. 비탈 난간은 오르는 다음 칸(한 칸 위)이나 같은 높이의 평평한 난간과 이어진다. 막는 높이는 발판에서 1.5칸.",
    "grand_stair": "facing 은 낮은 쪽(내려다보는 쪽), 오르는 쪽은 그 반대. 좌우의 같은 높이·같은 방향 칸과 한 단이 되고, runner 가 같은 칸끼리 이어져 금색 테두리는 카펫 전체의 양끝에만 생긴다. 중간참(piece=landing)은 앞뒤 계단과 카펫이 이어진다.",
    "gallery_fascia": "facing 은 빈 홀 쪽. 바닥의 잘린 면에 붙는 칸에 놓는다. 좌우로 이어지고 안쪽·바깥쪽 모서리를 이웃 방향으로 정하며 끝에는 마감이 생긴다.",
    "gallery_bracket": "놓은 칸이 맨 위 안쪽. 앞으로 reach, 아래로 drop 칸 뻗어 그려진다 (충돌 없음).",
    "balcony_swag": "Width 만큼 띄워 이어 단다. 이어지는 쪽의 End 를 0b 로 하면 매듭이 한 번만 생긴다. gallery_fascia 바로 아랫칸이 제자리다.",
    "ceiling_panel": "수평으로 이어지고, 끊기는 쪽에 가장자리 틀이 생긴다. ceiling_moulding 과 맞닿으면 틀을 생략한다. 무늬는 월드 좌표로 이어진다.",
    "luminous_skylight": "수평으로 이어지고 가장자리·모서리 틀은 끊기는 쪽에만 생긴다. piece=beam 은 불투명한 구조 보, piece=rosette 한 칸이 Width×Length 칸에 걸친 황동 무늬를 그리고 그 아래에 샹들리에를 단다.",
    "arched_window": "본체(piece=main) 한 칸이 전부 그리고, 나머지 칸은 부딪히기만 하는 piece=fill 로 저절로 채워진다. 여러 창은 Count.",
    "arched_doorway": "한 칸이 전부 그린다. 통로는 비어 있어 그대로 지나간다. 기준 칸은 문턱 가운데.",
    "curtain_lights": "Width 만큼 띄워 이어 달면 겹치지 않는다. 케이블은 폭의 양끝에서 만난다.",
    "mirror": "Width 만큼 띄워 붙이고 맞닿는 쪽의 JoinLeft·JoinRight 를 1b 로 하면 틀이 사라지고 한 장이 된다. **실제 반사가 아니다**: 시점에 따라 움직이는 하늘빛·바닥빛·하이라이트를 흉내 낸 저비용 방식이라 사람과 블록은 비치지 않는다.",
    "icicles": "좌우로 이어진다. 길이와 자리는 좌표로 정해져 늘 같다. 떨어지거나 다치게 하지 않는다.",
}
NOTES = {
    "fountain": "주변 물 블록을 만들거나 바꾸지 않는다. 물줄기는 모델이고 물방울 입자는 분수마다 한 틱에 몇 개뿐이다.",
    "searchlight": "광선은 모델이라 월드에 광원을 놓지 않는다. 천장이나 벽에 막히면 거기서 끊긴다 (화면에서 틱마다 다시 잰다). 불꽃놀이가 터지는 동안에는 어두워진다.",
    "decorative_statue": "처음 열 가지는 Tall 이 6(3칸) 이상이면 가운데 기둥이, 새 네 가지(lion_shield·lady_lantern·harpist·golden_ram)는 크기·방향·반전에 맞춰 몸과 받침이 있는 칸이 piece=fill 로 저절로 채워진다. `lady_lantern` 의 등불 칸에는 piece=lamp(부딪히지 않음, light=LanternLight)가 놓인다. Glow 는 받침의 조명, LanternGlow·LanternColor 는 등불의 불빛이다. 보는 방향은 16가지: `facing`(북=0·동=1·남=2·서=3)×90° + `turn`(0–3)×22.5°, 시계 방향. 좌우 반전은 `flip`.",
    "casino_leaderboard": "순위 계산은 서버가 정산 기록이 바뀐 뒤 한 번만 하고, 256칸 안에 이 전광판이 있는 사람에게만 바뀐 때에 보낸다. 여러 개를 놓아도 같은 순위는 한 번만 받는다. `/casino top` 과 같은 집계다. `Title` 이 비어 있으면 순위 종류에 맞는 제목이 나온다. `Mode` 는 NBT 에 대문자로 적어도 된다.",
    "chandelier": "`Length` 는 천장에서 맨 위 고리까지의 줄, `Body` 는 grand 디자인의 장식 높이(칸, 0 = 지름×0.55). 맨 아래 Y = 놓은 칸 Y + 1 − Length/16 − 장식 높이.",
}

# 앞면을 마주 볼 때: x = 오른쪽, y = 위, z = 벽(뒤)에서 앞으로. 놓은 칸이 0–1. 한 칸 단위
LEFT = "-floor((W-1)/2)"
EXTENT = {
    "tower_clock": ["0.5-Size/2", "0.5-Size/2", "0", "0.5+Size/2", "0.5+Size/2", "Depth/16+0.05+Size*0.02"],
    "arched_window": ["-floor((Width*Count-1)/2)-0.2", "-0.15*Sill", "0.3", "-floor((Width*Count-1)/2)+Width*Count+0.2", "Height+0.05+0.25*Hood", "0.95"],
    "arched_doorway": ["-floor((Width-1)/2)-Band/16-0.12", "0", "0.5-Depth/2-0.12", "-floor((Width-1)/2)+Width+Band/16+0.12", "Height+Band/16+0.3", "0.5+Depth/2+0.2"],
    "giant_bow": ["0.5-Size*0.52", "0.5-Size*0.68", "0", "0.5+Size*0.52", "0.5+Size*0.34", "0.1+Size*0.2"],
    "tree_topper": ["0.5-Size/2", "0", "0.5-Size/2", "0.5+Size/2", "Size", "0.5+Size/2"],
    "fountain": ["0.5-Size/2", "0", "0.5-Size/2", "0.5+Size/2", "Jet+0.6", "0.5+Size/2"],
    "mirror": ["0.5-Width/2", "0.5-Height/2", "0", "0.5+Width/2", "0.5+Height/2", "0.2"],
    "balcony_swag": ["0.5-Width/2-0.2", "0.75-max(Sag/16+0.45,1.35)", "0", "0.5+Width/2+0.2", "1", "0.45"],
    "roof_spire": ["0.3-Thick*0.1", "0", "0.3-Thick*0.1", "0.7+Thick*0.1", "Height", "0.7+Thick*0.1"],
    "searchlight": ["-0.1", "0", "-0.1", "1.1", "1.6", "1.1"],
}
RIM, CREST = "min(max(min(Width,Height)*0.04,0.12),0.32)", "Crown*min(max(Width*0.12,0.4),1.5)"      # 전광판의 틀 폭, 왕관 장식의 높이
SPECIAL = {"casino_leaderboard": [({"mount": "wall"}, [f"0.5-Width/2-{RIM}", f"0.5-Height/2-{RIM}", "0", f"0.5+Width/2+{RIM}", f"0.5+Height/2+{RIM}+{CREST}", "0.42"]),
                                  ({"mount": "ceiling"}, [f"0.5-Width/2-{RIM}", f"1-Drop/16-Height-2*{RIM}-{CREST}", "0.25", f"0.5+Width/2+{RIM}", "1", "0.75"]),
                                  ({"mount": "floor"}, [f"0.5-Width/2-{RIM}", "0", "0.1", f"0.5+Width/2+{RIM}", f"Drop/16+0.1+Height+2*{RIM}+{CREST}", "0.9"])],
           "curtain_lights": [({"mount": "wall"}, ["0.5-Width/2", "0.9-Length", "0", "0.5+Width/2", "1", "0.25"]), ({"mount": "ceiling"}, ["0.5-Width/2", "0.9-Length", "0.4", "0.5+Width/2", "1", "0.6"])],
           "snowflake_light": [({"mount": "wall"}, ["0.5-Size/2", "0.5-Size/2", "0", "0.5+Size/2", "0.5+Size/2", "0.35"]), ({"mount": "ceiling"}, ["0.5-Size/2", "1-Drop/16-Size", "0.5-Size/2", "0.5+Size/2", "1", "0.5+Size/2"])],
           "luminous_skylight": [({"piece": "rosette"}, ["0.5-Width/2", "0.4", "0.5-Length/2", "0.5+Width/2", "1", "0.5+Length/2"])]}


def formulas(b):
    return SPECIAL.get(b.id) or ([({}, EXTENT[b.id])] if b.id in EXTENT else [])


def samples(b):
    """공식에 값을 넣은 예 (facing=north 의 월드 축). 테스트가 게임의 계산과 맞는지 본다."""
    out = []
    ints = {f["key"]: f for f in b.data if f["type"] == "int"}
    for state, ex in formulas(b):
        used = [k for k in ints if any(k in e for e in ex)]
        for how in ("default", "min", "max"):
            d = {f["key"]: (int(f["default"]) if f["type"] == "bool" else f["default"]) for f in b.data}
            d.update({k: ints[k][how] for k in used})
            if b.id == "luminous_skylight" and d.get("Pattern") == "none":
                d["Pattern"] = "deco_fan"
            v = [eval(e, {"floor": math.floor, "max": max, "min": min}, d) for e in ex]
            box = [1 - v[3], v[1], 1 - v[5], 1 - v[0], v[4], 1 - v[2]]
            nbt = "{" + ",".join([f"{k}:{d[k]}" for k in used] + (['Pattern:"deco_fan"'] if b.id == "luminous_skylight" else [])) + "}"
            out.append({"state": state, "nbt": nbt, "box": [round(x, 3) for x in box]})
    return out


def extent_lines(b):
    out = []
    for state, ex in formulas(b):
        s = "".join(f" ({k}={v})" for k, v in state.items())
        out.append(f"- 실제 그려지는 범위{s}: 앞면을 마주 볼 때 오른쪽 {ex[0]} ~ {ex[3]}, 위 {ex[1]} ~ {ex[4]}, 앞 {ex[2]} ~ {ex[5]} (NBT 키로 쓴 식, 칸)")
    return out


EXAMPLE = {"casino_leaderboard": {"Width": 9, "Height": 7, "Rows": 10, "Mode": "net_profit"},
    "tower_clock": {"Size": 11, "Style": "classic", "Frame": "brass", "Rings": 3, "Backlight": 80, "Event": 1, "Group": "시계탑"}, "arched_window": {"Width": 3, "Height": 6, "Arch": "gothic", "Glass": "stained", "Count": 3},
    "arched_doorway": {"Width": 7, "Height": 8, "Arch": "round", "Material": "limestone", "Gold": 1, "Lit": 1}, "roof_spire": {"Style": "vane", "Metal": "oxidized", "Height": 5}, "tree_topper": {"Size": 3, "Style": "star8", "Particles": 1, "Group": "광장"},
    "curtain_lights": {"Width": 8, "Length": 6, "Mode": "flow", "Tint": "gold", "Group": "광장", "Order": 0}, "snowflake_light": {"Size": 5, "Design": "fern", "Spin": 2}, "giant_bow": {"Size": 3, "Hue": "burgundy", "Bell": 1}, "fountain": {"Size": 7, "Style": "tier3", "Jet": 4},
    "searchlight": {"Motion": "cross", "Range": 60, "Length": 48, "Phase": 50}, "mirror": {"Width": 4, "Height": 4, "JoinRight": 1}, "decorative_statue": {"Kind": "lion_sitting", "Tall": 6, "Material": "gold", "Pedestal": "high"}, "balcony_swag": {"Width": 5, "Sag": 10, "EndRight": 0},
}


def recipes():
    """여러 블록을 맞추는 예. (제목, 명령들)"""
    c = lambda i, st="", nbt="", at="~ ~ ~": f"/setblock {at} {NS}:{i}{'[' + st + ']' if st else ''}{nbt}"
    f = lambda a, b, i, st="": f"/fill {a} {b} {NS}:{i}{'[' + st + ']' if st else ''}"
    out = [
        ("지름 11 로마 시계 (13칸 폭 탑의 남쪽 면. 놓는 칸 = 시계 가운데)", [c("tower_clock", "facing=south,light=12", '{Size:11,Style:"classic",Frame:"brass",Rings:3,Backlight:80,BackColor:"#ffdf9e",Event:1b,Group:"시계탑"}')]),
        ("지름 15 천문시계", [c("tower_clock", "facing=south,light=14", '{Size:15,Style:"astro",Frame:"gold",FaceColor:"#17224a",NumeralColor:"#e8c36a",TickColor:"#e8c36a",HandColor:"#ffe7a8",Smooth:1b,Group:"시계탑"}')]),
        ("폭 7 아치 문 (두께 2, 금색 장식과 간접조명)", [c("arched_doorway", "facing=south", '{Width:7,Height:8,Arch:"round",Material:"limestone",Depth:2,Keystone:1b,Gold:1b,Lit:1b}')]),
        ("지붕 외각과 내각 (보통 경사. 외각은 두 방향이 바깥에서, 내각은 안에서 만난다)", [f("~ ~ ~", "~4 ~ ~", "sloped_roof", "facing=south,piece=slope,pitch=normal,material=slate,snow=thin"), f("~5 ~ ~", "~5 ~ ~-4", "sloped_roof", "facing=east,piece=slope,pitch=normal,material=slate,snow=thin"),
                                                  f("~ ~ ~-8", "~4 ~ ~-8", "sloped_roof", "facing=south,piece=slope,pitch=normal,material=slate"), f("~-1 ~ ~-7", "~-1 ~ ~-4", "sloped_roof", "facing=east,piece=slope,pitch=normal,material=slate")]),
        ("트리 꼭대기 별", [c("tree_topper", "facing=south", '{Size:3,Style:"star8",Finish:"gold",Turn:0,Mode:"breathe",Particles:1b,Group:"광장",Order:20}')]),
        ("이어 단 커튼 조명 24칸 (폭 8 세 장, 순번대로 켜짐)", [c("curtain_lights", "facing=south,mount=wall", f'{{Width:8,Length:6,Mode:"flow",Tint:"warm",Group:"광장",Order:{i}}}', f"~{i * 8 or ''} ~ ~") for i in range(3)]),
        ("방향과 크기를 정한 조각상 (금색 사자, 3칸, 남서쪽)", [c("decorative_statue", "facing=south", '{Kind:"lion_sitting",Tall:6,Material:"gold",Pedestal:"high",Base:"black_marble",Glow:40}')]),
        ("이은 거울 12×4칸", [c("mirror", "facing=south", f'{{Width:4,Height:4,Frame:"gold",JoinLeft:{int(i > 0)}b,JoinRight:{int(i < 2)}b}}', f"~{i * 4 or ''} ~ ~") for i in range(3)]),
        ("천장 패널과 샹들리에", [f("~-7 ~ ~-7", "~7 ~ ~7", "ceiling_panel", "design=coffered,lit=false"), f("~ ~ ~", "~ ~ ~", "ceiling_panel", "design=rosette,lit=true"), c("chandelier", "light=15", '{Size:7,Design:"classic",Length:32}', "~ ~-1 ~")]),
    ]
    for k, (t, b) in gala.parts().items():
        out.append((f"{t} — `mod/examples/grand_casino/data/gala/function/{k}.mcfunction`", ["/" + x for x in gala.commands(b)]))
    return out


LIGHTS = """## 카운트다운 조명 그룹

조명을 이름 붙인 그룹으로 묶어 새해 카운트다운에 맞춰 물들인다. **원래 설정은 바꾸지 않는다**: 화면에서만 덧씌우고, 월드의 광원과 NBT 는 그대로다. 새 그룹과 기존 월드는 꺼진 상태로 시작한다.

### 저장하는 곳

| 조명 | 소속을 적는 곳 |
|---|---|
| 블록 엔티티가 있는 것 (네온·샹들리에·전광판·시계판·줄조명·커튼 조명·눈송이·별·분수·서치라이트·창 …) | 그 블록의 NBT `Group`(문자열, 최대 24자), `Order`(0–127) |
| 블록 엔티티가 없는 것 (마키·벽등·바 조명·가로등·고드름·천장 패널 …) | 월드의 `data/newyearcountdown/decor_lights.dat` 의 `lights` |
| 그룹 설정 | 같은 파일의 `groups` |

```
{groups:[{name:"광장",enabled:"true",preset:"gold",color_a:"#ffc247",color_b:"#ffffff",normal:"none",start:"300",end:"90",sequence:"true",delay:"40",step:"5",strength:"80",speed:"3",restore:"true"}],
 lights:{"minecraft:overworld":[{group:"광장",at:[L;칸을 BlockPos.asLong 으로 …],order:[I;순번 …]}]}}
```

청크를 부르고 내리는 것과 상관없고, 블록이 사라지면 그 칸의 소속도 지워진다. 월드 편집기로 블록 엔티티가 없는 조명을 옮기면 소속은 따라가지 않으므로, 옮긴 뒤 `/decorlights add` 로 다시 넣는다. 그룹 64개, 블록 엔티티 없는 조명 20000개까지.

### 설정

| 이름 | 값 | 기본 | 뜻 |
|---|---|---|---|
| enabled | true / false | false | 카운트다운 연동 |
| preset | gold / christmas / winter / rainbow / elegant / custom | gold | 금색·따뜻한 백색 / 빨강·초록 / 청백색 / 무지개 / 샴페인·아이보리 / color_a·color_b |
| normal | #rrggbb / none | none | 행사가 아닐 때의 색. none = 조명마다 정한 색 |
| start, end | 60–3600, 10–3600 초 | 300, 90 | 축제 색으로 바뀌는 때, 축하하는 시간 |
| sequence | true / false | false | 15초 전에 어두워졌다가 차례로 켜짐 |
| delay, step | 0–140, 0–50 (0.1초) | 0, 5 | 이 그룹이 켜지는 때, 그룹 안 순번 하나마다 더 늦추는 시간 |
| strength, speed | 0–100 %, 1–7 | 80, 3 | 맥동과 강조의 세기, 빠르기 |
| restore | true / false | true | 끝나면 원래 모습으로 |

### 시간표 (t = 목표까지 남은 초)

| t | 모습 |
|---|---|
| start 이전 | 원래 모습 |
| start → 60 | 3초에 걸쳐 축제 색 |
| 60 → 15 | 부드러운 맥동 |
| 15 → 0 | sequence 면 15 − delay/10 − Order×step/10 초에 켜진다 (늦어도 0.5초 전). 10초 전부터 매초 강조 |
| 0 → −end | 금빛과 흰빛. 끝 3초 동안 원래 모습으로 |

**겹칠 때**: 순차 점등이 매초 강조보다 먼저다. 아직 차례가 아닌 조명은 강조하지 않고 어둡게 둔다. 리허설은 그룹 것이 전체 것보다, 전체 것이 진짜 목표보다 먼저다. 모든 모습은 서버 기준 시각에서 바로 계산하므로 도중에 들어오거나 청크를 다시 불러도 같은 장면이다. 설정 화면의 `조명 움직임` 을 줄임·끔으로 하면 깜빡임과 입자만 줄어든다.

### 명령어 (관리자)와 리허설

이름은 맨 끝에 적고 한글도 따옴표 없이 쓴다. 창은 ESC → 관리자 도구 → 카운트다운 조명.

```
/decorlights set enabled true 시계탑
/decorlights set enabled true 광장
/decorlights set enabled true 남쪽 부두
/decorlights set sequence true 시계탑
/decorlights set sequence true 광장
/decorlights set sequence true 남쪽 부두
/decorlights set delay 0 시계탑
/decorlights set delay 40 광장
/decorlights set delay 80 남쪽 부두
/decorlights add ~-20 ~-5 ~-20 ~20 ~10 ~20 0 광장      상자 안의 조명을 순번 0 으로 (최대 40만 칸)
/decorlights clear ~-20 ~-5 ~-20 ~20 ~10 ~20           상자 안의 조명을 그룹에서 빼기
/decorlights list
/decorlights info 광장
/decorlights rehearse 310                              모든 그룹을 5분 10초 전부터
/decorlights rehearse 18 광장                          광장만 18초 전부터
/decorlights rehearse 0                                목표 순간부터
/decorlights stop                                      멈추고 되돌리기
/decorlights delete 광장
```

리허설은 조명과 시계판만 움직인다. 실제 목표 시각, 예약, 보신각 타종, 불꽃놀이, 유저 기록은 건드리지 않고, 끝나면 스스로 사라진다.
"""

TURN = """## 돌리기와 뒤집기

`facing=north` 의 칸 (x, z) 를 시계 방향으로 90° 돌리면 (−z, x). 방향 속성은 north→east→south→west.

| 속성 | 90° 시계 방향 | 좌우 뒤집기 (LEFT_RIGHT, z → −z) | 앞뒤 뒤집기 (FRONT_BACK, x → −x) |
|---|---|---|---|
| facing | 다음 방향 | north ↔ south | east ↔ west |
| slope (난간) | 그대로 | up_left ↔ up_right | up_left ↔ up_right |
| turn (0–3, 22.5° 씩) | 그대로 (facing 이 돈다) | a = facing×4 + turn 일 때 (24 − a) % 16 | (16 − a) % 16 |
| flip (조각상) | 그대로 | 뒤집힘 | 뒤집힘 |
| style=tied_left (커튼) | 그대로 | tied_right | tied_right |
| Links 의 To | (dx, dy, dz) → (−dz, dy, dx) | dz → −dz | dx → −dx |

구조물 블록·`/place template`·WorldEdit 처럼 게임의 회전 함수를 쓰는 도구는 위 규칙을 저절로 따른다. NBT 는 앞면을 기준으로 적혀 있어 돌릴 때 고칠 것이 없다 (줄의 `To` 빼고). 뒤집을 때는 `JoinLeft`↔`JoinRight`, `EndLeft`↔`EndRight` 를 바꾸고, `Turn` 은 음수 쪽으로, `Yaw` 는 360 − Yaw 로 고친다. 짝수 폭(창·문)은 기준 칸에서 오른쪽으로 반 칸 치우치므로 뒤집으면 한 칸 옮겨 놓는다.
"""

CAUTION = """## 월드 파일을 직접 고칠 때

- 이어지는 모습은 화면에서 이웃을 보고 정하므로 이웃 갱신이 필요 없다. 상태만 맞게 적으면 된다.
- 블록 엔티티: `newyearcountdown:decor` 는 `{id, x, y, z}` 와 표의 키. 없는 키는 기본값이 된다. `luminous_skylight` 는 piece=rosette, `arched_window`·`fountain`·`decorative_statue` 는 piece=main 인 칸에만 있다.
- piece=fill 칸은 적지 않아도 청크가 불린 뒤 저절로 채워진다 (빈칸일 때만). 본체를 지우면 함께 지운다.
- 빛: `light` 속성이나 `lit` 을 바꾼 청크는 조명 자료를 지워 다시 계산하게 한다.
- 샹들리에 빛은 천장 칸에서 나온다. 18칸 높이의 홀 바닥에는 닿지 않으므로 탁자와 회랑에 벽등·바 조명이나 `minecraft:light` 를 둔다.
"""


GUIDE = """## 겨울 카지노 배치 가이드 (조각상 6점과 순위 전광판)

**저절로 놓이는 것은 없다.** 명령은 모두 서 있는 자리(`~`)가 기준이고 손님이 남쪽에서 북쪽을 보고 들어온다고 본다. 다른 방향이면 `facing` 과 좌표를 함께 돌린다. 스폰 보호 구역(`/zone`) 안에서 손이나 꾸미기 도구로 놓으려면 관리자가 편집 모드를 켠다.

| 자리 | 놓는 것 | 차지하는 크기 (폭×높이×앞뒤, 받침 포함) | 둘 곳 |
|---|---|---|---|
| 정문 양쪽 | `lion_shield` 2 | 약 3.2×6.8×3.7 | 문 중심에서 6칸씩. 문 폭과 사이에 한 칸 이상, 앞으로 2칸 비우기 |
| 중앙 대계단 양쪽 | `lady_lantern` 2 | 약 3.5×8.8×3.4 | 계단 중심에서 8칸씩, 첫 단 옆. 등불이 계단 쪽을 비춘다 |
| 대계단 뒤 벽 | `casino_leaderboard` 9×7 | 약 9.6×8.7×0.5 | 판 아래 끝이 계단참 눈높이보다 2칸 이상 위 |
| 중앙 홀 | `golden_ram` 1 | 약 3.4×9.5×7.1 | 정문–계단 직선에서 옆으로 10칸 이상 비켜서. 사방에 3칸 통로 |
| 2층 라운지 | `harpist` 1 | 약 2.2×4.9×5.4 | 소파·피아노 옆 벽에서 1칸 띄우고. 천장 6칸 이상 |

- **좌우 대칭**: 마주 보고 왼쪽은 `flip=false`, 오른쪽은 `flip=true`. 방패와 등불이 모두 가운데를 향한다.
- **시선**: 전광판 9×7 은 앞 8–25칸에서 가장 잘 읽힌다. 여인상을 8칸씩 벌리면 등불(중심에서 약 6.8칸)이 판(중심에서 4.8칸)을 가리지 않는다. 황금 양은 옆모습이 정면이므로 옆구리가 큰길을 보게 둔다.
- **재질**: 인물과 사자는 `white_marble` + `gold`, 받침은 모두 `black_marble`. 금색 몸체는 황금 양 하나뿐이라야 주인공이 된다.
- **빛**: 등불 `#ffc46a`, 받침 조명 `#ffd694`(황금 양만 `#ffcf80`)로 온백색 하나에 맞춘다. 차가운 흰색 조명은 이 장식들에서 6칸 이상 띄운다. `light` 가 실제 주변 밝기, `Glow` 는 빛무리다.
- **카운트다운**: 아래 명령은 모두 `Group:"카지노"` 라 `/decorlights set enabled true 카지노` 로 한꺼번에 연동된다. 순번(`Order`)은 정문 → 홀 → 계단 → 전광판 순서다.

"""


def hall():
    """배치 가이드의 명령들 (조각상 6, 전광판 1)."""
    st = lambda kind, at, state, nbt: f"/setblock {at} {NS}:decorative_statue[{state}]{{Kind:\"{kind}\",{nbt},Base:\"black_marble\",Group:\"카지노\"}}"
    lion = 'Tall:10,Material:"white_marble",Accent:"gold",Pedestal:"high",Glow:35,GlowColor:"#ffd694",Order:0'
    lady = 'Tall:13,Material:"white_marble",Accent:"gold",Pedestal:"high",Glow:20,GlowColor:"#ffd694",LanternGlow:80,LanternLight:13,LanternColor:"#ffc46a",Order:20'
    return [
        ("정문: 방패를 든 사자 한 쌍 (문 가운데에 서서)", [st("lion_shield", "~-6 ~ ~", "facing=south,flip=false,light=8", lion), st("lion_shield", "~6 ~ ~", "facing=south,flip=true,light=8", lion)]),
        ("중앙 대계단: 등불을 든 여인 한 쌍 (첫 단 앞 가운데에 서서)", [st("lady_lantern", "~-8 ~ ~", "facing=south,flip=false,light=6", lady), st("lady_lantern", "~8 ~ ~", "facing=south,flip=true,light=6", lady)]),
        ("대계단 뒤 벽: 순위 전광판 (벽 바로 앞, 판의 가운데가 될 칸에서)", [f"/setblock ~ ~ ~ {NS}:casino_leaderboard[facing=south,mount=wall,light=11]{{Width:9,Height:7,Rows:10,Mode:\"net_profit\",Frame:\"gold\",Background:\"navy\",Accent:\"#ffd27a\",Bulbs:1b,Crown:1b,Group:\"카지노\",Order:30}}"]),
        ("중앙 홀: 2027 황금 양 (받침이 놓일 가운데에 서서, 옆모습이 남쪽을 보게)", [st("golden_ram", "~ ~ ~", "facing=east,flip=false,light=10", 'Tall:14,Material:"gold",Accent:"silver",Pedestal:"high",Glow:55,GlowColor:"#ffcf80",Engraving:"2027",Order:10')]),
        ("2층 라운지: 하프 연주자 (소파나 피아노 옆, 옆모습이 남쪽을 보게)", [st("harpist", "~ ~ ~", "facing=east,flip=false,light=7", 'Tall:9,Material:"white_marble",Accent:"gold",Pedestal:"low",Glow:20,GlowColor:"#ffd694",Order:15')]),
        ("그 밖의 전광판: 천장에 매단 양면 (15초마다 순위를 넘김), 바닥에 세운 작은 안내판", [f"/setblock ~ ~ ~ {NS}:casino_leaderboard[facing=south,mount=ceiling,light=11]{{Width:7,Height:5,Rows:5,DoubleSided:1b,Drop:16,AutoCycle:1b,CycleSeconds:15}}",
                                                                 f"/setblock ~ ~ ~ {NS}:casino_leaderboard[facing=south,mount=floor,light=11]{{Width:5,Height:4,Rows:5,Mode:\"biggest_win\",Background:\"burgundy\",Drop:12}}"]),
    ]


def markdown():
    md = [LIGHTS, TURN, CAUTION, GUIDE] + [f"### {t}\n\n```\n" + "\n".join(cs) + "\n```\n" for t, cs in hall()] + ["## 조립 예시\n\n모두 상대 좌표(`~`)라 서 있는 자리에 바로 놓인다. 시험 월드에서 먼저 해 볼 것.\n"]
    for t, cs in recipes():
        md.append(f"### {t}\n\n```\n" + "\n".join(x.replace("\n", "\\n") for x in cs) + "\n```\n")
    md.append("### 개방형 2층 홀 전체\n\n`mod/examples/grand_casino` 폴더를 시험 월드의 `datapacks` 에 넣고, 홀 안쪽 북서 구석에 서서 `/function gala:hall`. 40×67칸, 높이 19칸을 쓴다. 치수는 `mod/tools/decor/gala.py` 맨 위에서 바꾼다. 통행·머리 위 3칸·난간·시야 검사는 `python gala.py`, 실제 배치와의 겹침은 `GRAND_CASINO_2F.md` 참고.\n")
    return "\n".join(md)


def data():
    return {"light_groups": {"file": "data/newyearcountdown/decor_lights.dat", "keys": {"enabled": "bool", "preset": ["gold", "christmas", "winter", "rainbow", "elegant", "custom"], "color_a": "color", "color_b": "color", "normal": "color|none", "start": [60, 3600], "end": [10, 3600], "sequence": "bool", "delay": [0, 140], "step": [0, 50], "strength": [0, 100], "speed": [1, 7], "restore": "bool"},
                             "member_with_block_entity": "NBT Group (string), Order (int 0-127)", "member_without_block_entity": "lights.<dimension>[].{group, at (BlockPos.asLong), order}"},
            "rotation": {"clockwise_90": "(x,z) -> (-z,x); facing north>east>south>west", "mirror_left_right": "z -> -z; facing north<>south; slope up_left<>up_right; a = facing*4+turn -> (24-a)%16; flip toggles", "mirror_front_back": "x -> -x; facing east<>west; slope, flip as above; a -> (16-a)%16"},
            "assemblies": [{"title": t, "commands": c} for t, c in recipes() + hall()]}
