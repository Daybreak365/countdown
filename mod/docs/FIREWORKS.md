# 불꽃놀이 엔진

마인크래프트 불꽃(엔티티·파티클)을 쓰지 않는 별도 엔진입니다. 서버는 **대본(JSON)과 시작 시각만** 한 번 보내고, 모든 그림·빛·연기·소리는 각 클라이언트가 같은 시드로 계산합니다. 그래서 늦게 들어온 사람도 같은 순간에 같은 모양을 보고, 쇼 중간으로 건너뛰기(`seek`)도 됩니다.

## 빠른 시작

1. 관객이 설 자리에서 불꽃을 쏠 방향을 바라보고 `/fireworks site set 150` (150블록 앞이 발사장).
2. `/fireworks test peony red`: 한 발 시험. 종류 이름은 Tab 으로 자동 완성됩니다.
3. `/fireworks show catalog`: 모든 종류·옵션을 차례로 보여 주는 견본 쇼.
4. 대본을 `config/newyearcountdown-fireworks/<이름>.json` 에 넣고 `/fireworks reload`, `/fireworks show <이름>`.
5. 자정 쇼: `/fireworks midnight <이름> [초]`. 카운트다운 0초(+초)에 대본의 `t = 0` 이 오도록 약 2분 전에 미리 보내 둡니다.

## 명령어 (OP 2)

| 명령 | 뜻 |
|---|---|
| `/fireworks` | 진행 중인 쇼와 발사장 |
| `/fireworks test <종류> [색]` | 한 발 (하늘은 바꾸지 않음) |
| `/fireworks show <대본> [지연초]` | 쇼 시작 (기본 3초 뒤 첫 발) |
| `/fireworks stop` | 모든 쇼 멈춤 |
| `/fireworks seek <초>` | 가장 최근 쇼를 그 지점으로 |
| `/fireworks site` · `site set [거리]` · `site clear` | 발사장 보기·정하기·지우기 |
| `/fireworks midnight <대본\|off> [초]` | 자정 쇼 정하기 (초 = 카운트다운 0초 기준 어긋남, -600~600) |
| `/fireworks night` | 지금 하늘을 밤으로 |
| `/fireworks list` · `reload` | 대본 목록 · 다시 읽기 (오류는 몇 번째 cue 인지와 함께 알려 줌) |
| `/fwstats` (누구나, 내 화면) | 이번 프레임에 그린 사각형·연기 수와 자동 세밀도 |

발사장이 없으면 `test`·`show` 는 명령을 친 사람 앞 `testDistance` 블록에서 쏩니다. 자정 쇼는 발사장이 있어야 쏩니다.

쇼(`show`, 자정 쇼)를 시작하면 첫 발 `nightLead` 초 전부터 `nightTransition` 초 동안 시간을 부드럽게 흘려 밤(18000)으로 만들고, 쇼가 끝날 때까지 날씨를 맑게 둡니다. 이미 밤이면 그대로 둡니다. 둘 다 `config/newyearcountdown-fireworks.json` 의 `nightBeforeShow`·`clearWeather` 로 끕니다.

## 대본 형식

```json
{
  "name": "midnight",
  "wind": [1.5, 0],
  "cues": [
    {"t": 0, "type": "salute", "h": 90},
    {"t": 0.5, "type": "peony", "x": -40, "color": "red", "pistil": "white"},
    {"t": 3, "type": "chrysanthemum", "x": -60, "color": "green", "repeat": {"count": 5, "dt": 0.3, "dx": 30}},
    {"t": 6, "type": "shape", "text": "2027", "color": "gold", "size": 45, "h": 125},
    {"t": 9, "type": "willow", "repeat": {"count": 4, "dt": 0.4, "dx": 25, "mirror": true}}
  ]
}
```

- 좌표는 **발사장 기준**입니다: `x` = 관객이 보기에 오른쪽(+)/왼쪽(-), `z` = 먼 쪽(+)/관객 쪽(-), `h` = 터지는 높이. 단위는 블록.
- `wind`: 바람(블록/초) `[오른쪽, 먼 쪽]`. 연기와 느리게 떨어지는 불티가 흘러갑니다.
- `t`: 공중에서 터지는 것은 **터지는 시각**, 땅에서 쏘는 것(comet·fan·mine)은 시작 시각. 오르는 시간은 엔진이 높이로 계산해 그만큼 먼저 쏩니다. 그래서 음악 박자에 `t` 를 맞추면 됩니다. 음수도 됩니다.

### cue 항목

| 키 | 기본 | 뜻 |
|---|---|---|
| `type` | `peony` | 종류 (아래 표) |
| `x`, `z`, `h` | 0, 0, 종류별 | 위치·높이 (h 0~400) |
| `size` | 종류별 | 터진 반지름 (1~200) |
| `color`, `color2` | 종류별 | 별 색. `color2` 를 주면 두 색이 섞입니다 |
| `change` | - | 타는 도중 바뀌는 색 |
| `pistil` | - | 가운데 작은 심 색 (peony·chrysanthemum·ring 등) |
| `count` | 종류별 | 별 수 (0~600). fan 은 줄기 수 |
| `life` | 종류별 | 별이 타는 시간(초) |
| `lift` | 높이로 계산 | 오르는 시간(초) |
| `tilt`, `azimuth` | 0, 0 | 발사 기울기(도, 수직에서 ±60)와 그 방향(0 = 오른쪽, 90 = 먼 쪽, 180 = 왼쪽, -90 = 관객 쪽) |
| `spread` | 70 | fan 의 펼침 각 |
| `angle` | 무작위 | ring·saturn: 0 = 관객을 정면으로 보는 동그라미, 90 = 옆으로 누운 선. shape: 화면 안 회전 |
| `crackle` | false | 다 탄 별이 타닥타닥 터짐 |
| `strobe` | false | 별이 깜빡임 |
| `glitter` | 종류별 | 반짝이 불티 |
| `whistle` | false | 오를 때 휘파람 소리 |
| `tail` | false | 오를 때 반짝이는 꼬리 |
| `intensity` | 1 | 밝기 배율 (0.05~4) |
| `text` / `shape` | - | shape 종류: 글자(0-9 A-Z ! . - + * <, 줄바꿈은 `\|`) 또는 `heart`·`star`·`smile`·`ring` |
| `seed` | 자동 | 같은 모양을 반복하고 싶을 때 고정 |
| `repeat` | - | 아래 참고 |

색은 이름(`red crimson orange gold yellow lemon green lime aqua cyan blue purple violet pink magenta white silver warm`) 또는 `#RRGGBB`. 불꽃의 색은 늘 최대 밝기로 맞춥니다(어두운 색은 없음).

### repeat

같은 cue 를 여러 번: `{"count": 5, "dt": 0.3, "dx": 30, "dz": 0, "dh": 0, "dsize": 0, "dtilt": 0, "dazimuth": 0, "mirror": true, "colors": ["red", "white"]}`. k 번째는 `t + dt·k`, `x + dx·k` … 입니다. `mirror` 는 x 를 뒤집은 짝을 함께 쏘고(`x = 0` 은 하나만), `colors` 는 차례로 돌아가며 칠합니다. count 는 1~400, 대본 전체는 4000발까지.

### 종류

| type | 한국어 별칭 | 모양 |
|---|---|---|
| `peony` | 모란 | 꼬리 없이 둥글게 퍼지는 별 |
| `chrysanthemum` | 국화 | 꼬리를 끌며 퍼짐 |
| `dahlia` | | 굵고 적은 별 |
| `willow` | 버들 | 금빛 꼬리가 버드나무처럼 길게 늘어짐 |
| `kamuro` | 가무로 | 촘촘하고 진한 금빛 버들 |
| `brocade` | 왕관 | 반짝이는 금빛 꼬리 |
| `palm` | 야자 | 굵은 줄기 몇 개, 오를 때 꼬리 |
| `ring` | 고리 | 납작한 고리 |
| `saturn` | 토성 | 공 + 고리 |
| `crossette` | 십자 | 별이 날아가다 넷으로 갈라짐 |
| `crackle` | 타닥 | 퍼진 뒤 타닥타닥 |
| `strobe` | 깜빡이 | 공중에 머물며 깜빡임 |
| `horsetail` | 말꼬리 | 위로 솟았다 쏟아짐 |
| `salute` | 섬광 | 하얀 섬광과 큰 폭음 (하늘이 번쩍) |
| `shape` | 모양 | 글자·하트·별·웃는 얼굴 (관객 쪽을 봄) |
| `comet` | 혜성 | 땅에서 한 줄기 |
| `fan` | 부채 | 땅에서 부채꼴 여러 줄기 |
| `mine` | 지상 | 땅에서 바로 터지는 별 |

## 클라이언트 설정 (설정 화면)

- **불꽃 품질** 낮음/보통/높음/최고: 한 프레임 사각형 상한 4천/1만2천/2만8천/6만, 연기 덩이 60/150/300/520, 꼬리 마디 2/4/6/10.
- **자동 조절**: 불꽃이 있을 때 프레임 시간이 FPS 제한(또는 불꽃이 없을 때의 평소 프레임 시간) 보다 느려지면 별·꼬리·불티·연기를 줄입니다. 줄일 때는 별마다 정해 둔 순위로 모든 포탄에서 고르게 솎고, 남은 별을 조금 밝게 해 모양과 밝기를 지킵니다. 상한을 넘을 것 같아도 같은 방법으로 줄입니다.
- **빛**: 하늘이 트인 곳의 땅·눈·얼굴을 불꽃 색으로 물들이고, 섬광탄이 하늘을 번쩍이게 합니다.
- **연기**: 터진 자리에 남아 바람에 흐르는 연기. 불꽃 빛을 받아 물듭니다.

## 엔진 구조

| 파일 | 하는 일 |
|---|---|
| `fireworks/ShowScript`, `Cue`, `ShellType` | 대본 읽기·검사, 종류별 기본값 |
| `fireworks/Shell` | 포탄 한 발: 별·꼬리·반짝이·타닥·연기·소리 사건을 시드로 만들고, 시각 t 의 모습을 계산 |
| `fireworks/FwSink`, `FwLod` | 그리는 쪽과의 경계 (빛 점·줄기·조명·연기), 세밀도 |
| `fireworks/FireworksServer` | 대본 목록, 쇼 시작·전송, 늦게 온 사람, 자정 예약, 밤 전환, 명령어 |
| `client/fireworks/FireworksRenderer` | 한 프레임을 빛 1번·연기 1번의 묶음으로 그림, 먼 거리 당기기, 최소 픽셀 크기, 자동 조절 |
| `client/fireworks/FireworksSound` | 거리/343 m/s 지연, 가까운/먼 폭음, 동시 재생 제한 |
| `client/fireworks/FireworksLight` + `mixin/FireworksLightmapMixin` | 라이트맵 하늘빛을 불꽃 색으로 |
| `shaders/core/firework*.{vsh,fsh}` | 텍스처 없는 빛(흰 심 + 색 무리), 잡음 연기. 시야 거리 안개와 비 안개(바닐라는 비가 오면 96블록 밖을 지운다)는 무시하고, 코앞만 보이는 안개(용암·가루눈·실명·어둠)만 따른다. 비·뇌우·물속은 렌더러가 밝기를 낮춘다 |
| `tools/sounds/fireworks.py` | 소리 합성 (발사·휘파람·가까운/먼 폭음·섬광·타닥·지글·혜성) |

- **운동**: 별은 공기 저항(선형 끌림)과 중력을 받는데, 그 해를 식으로 바로 씁니다: `p(e) = p0 + v0·A(e) + v∞·(e − A(e))`, `A(e) = τ(1 − e^(−e/τ))`. 프레임마다 적분하지 않으므로 별 수만큼 곱셈 몇 번이면 되고, 어느 시각이든 바로 계산됩니다(되감기·늦은 입장).
- **먼 불꽃**: 시야 거리 밖 불꽃은 같은 방향·같은 겉보기 크기로 안쪽에 당겨 그리므로, 시야 거리를 낮춰도 잘리지 않습니다.
- **성능**: 쇼 전체를 미리 만들지 않고 쏠 때가 되면 포탄을 만들고, 다 사라지면 버립니다. 스트레스 쇼(`/fireworks show stress`, 30초 327발) 가장 바쁜 순간의 계산이 1ms 안팎입니다. 그리기는 품질 상한으로 묶입니다.
