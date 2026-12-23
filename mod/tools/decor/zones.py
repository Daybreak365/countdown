"""보호 구역(/zone, 구역 도구) 의 명세. 갈래와 기본값은 ZoneFlag.java 에서, 설명은 번역 파일에서 읽어 문서가 코드와 어긋나지 않는다."""
import json
import re

from core import ASSETS, MOD, NS


def flags():
    src = (MOD / "src/main/java/dev/newyear/countdown/protect/ZoneFlag.java").read_text(encoding="utf8")
    lang = json.loads((ASSETS / "lang/ko_kr.json").read_text(encoding="utf8"))
    return [dict(key=k.lower(), name=lang[f"zone.{NS}.flag.{k.lower()}"], default=v == "true", means=lang[f"zone.{NS}.flag.{k.lower()}.tip"]) for k, v in re.findall(r"^    ([A-Z]+)\((true|false)\)", src, re.M)]


COMMANDS = [
    ("/zone tool", "구역 도구 받기 (아이템 `newyearcountdown:zone_tool`)"),
    ("/zone create 26 60 -48 70 95 22 스폰", "두 모서리와 이름으로 만들기. 이름에는 한글도 쓸 수 있다 (빈칸은 _ 가 된다)"),
    ("/zone resize 26 60 -48 70 95 22 스폰", "허용 목록은 그대로 두고 범위만 바꾸기"),
    ("/zone allow lights true 스폰", "조명 조절을 허용. 막으려면 false"),
    ("/zone list", "모든 구역과 허용 상태"),
    ("/zone info 스폰", "구역 하나"),
    ("/zone edit", "내 편집 모드 켜고 끄기. 켜 둔 동안 나만 구역 안을 고칠 수 있다. 접속을 끊으면 꺼진다"),
    ("/zone remove 스폰", "구역 지우기"),
]


def markdown():
    rows = "\n".join(f"| `{f['key']}` | {f['name']} | {'허용' if f['default'] else '막음'} | {f['means']} |" for f in flags())
    cmds = "\n".join(f"| `{c}` | {t} |" for c, t in COMMANDS)
    return f"""## 보호 구역 (스폰 보호)

구역 안의 블록은 관리자를 포함해 아무도 바꿀 수 없다. 좌클릭은 손짓과 금 가는 모습까지 나오지 않고, 폭발·불·물·눈·성장·피스톤·모래 낙하·몹·소원도 블록을 바꾸지 못한다. 폭발의 피해와 소리는 그대로다. 관리자가 고칠 때는 편집 모드를 켠다.

**만들기**: 구역 도구를 들고 좌클릭으로 첫 모서리, 우클릭으로 둘째 모서리를 고른 뒤 SHIFT+우클릭(허공에서는 우클릭)으로 창을 열어 이름을 적는다. ESC 메뉴의 관리자 도구에서도 같은 창이 열린다. 도구를 들고 있으면 구역의 테두리가 보인다. 높이를 '하늘까지 전부'로 두면 고른 범위의 위아래 끝까지 보호한다.

**허용할 일** (구역마다 따로 정하고, 구역이 겹치면 모두 허용해야 허용이다)

| 키 | 이름 | 기본 | 뜻 |
|---|---|---|---|
{rows}

| 명령 (관리자) | 하는 일 |
|---|---|
{cmds}

- **보이기**: 구역 도구를 들면 구역마다 다른 색으로 땅을 따라가는 경계선과 빛 커튼, 모서리 기둥, 이름표가 보이고, 화면 왼쪽에 지금 서 있는 구역과 여기서 되는 일(✔)·막힌 일(✖)이 나온다. 편집 모드에서는 도구가 없어도 땅의 경계선이 보인다. 관리자에게만 보인다.
- **몹 스폰**(`mobs`)을 막으면 이미 있던 몹은 남고, 구역 밖에서 생긴 몹이 걸어 들어올 수는 있다.
- `/setblock`·`/fill` 등은 서버 콘솔·명령 블록·데이터팩 함수에서는 구역 안에도 듣고, 사람이 칠 때는 편집 모드여야 한다.
- 문 열림이나 조명 켜짐처럼 같은 블록의 상태만 바뀌는 일은 위 표의 우클릭 갈래가 정한다.
- 저장 위치: 오버월드의 저장 자료 `newyearcountdown:zones`. 형식은 `Zones:[{{Name:"스폰",Dim:"minecraft:overworld",Min:[I;26,60,-48],Max:[I;70,95,22],Allow:{{lights:1b}}}}]` 이고, `Allow` 에 없는 갈래는 기본값이다. 두 모서리의 칸은 구역에 들어간다. 최대 64개.
"""


def data():
    return {"command": "/zone", "tool": f"{NS}:zone_tool", "permission": "gamemaster (level 2)", "saved_data": f"{NS}:zones", "max": 64, "flags": flags(), "commands": [{"command": c, "does": t} for c, t in COMMANDS],
            "nbt": {"Zones": [{"Name": "string", "Dim": "string", "Min": "int[3]", "Max": "int[3] (inclusive)", "Allow": {"<flag>": "byte 0/1"}}]}}
