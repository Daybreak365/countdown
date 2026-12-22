# 꾸미기 블록 (DECORATION_BLOCKS)

이 문서는 `mod/tools/decor/generate.py` 가 블록 정의에서 만든다. 손으로 고치지 말고 정의를 고친 뒤 다시 만들 것. 같은 내용의 기계용 자료는 `decoration_blocks.json`.

## 공통 규칙

- **방향**: `facing` 은 앞면이 보는 쪽. 아래 크기는 모두 `facing=north`, 기준 칸의 북서쪽 아래 구석을 (0,0,0) 으로 한 칸 단위. 다른 방향은 칸 가운데를 축으로 시계 방향(북→동→남→서)으로 돌린 것이다.
- **이어지는 모습은 상태에 저장하지 않는다.** 소파 팔걸이·진열장 틀·몰딩 모서리·카펫 테두리는 클라이언트가 이웃 블록을 보고 그린다. `/fill` 이나 외부 편집기로 놓아도 이웃 갱신 없이 이어진다.
- **여러 칸 구조물**(`part` 속성이 있는 블록)은 모든 칸을 같은 상태로, `part` 만 다르게 놓는다. 칸 자리는 `facing=north` 기준이고 다른 방향이면 (x,z) 를 시계 방향으로 돌린다: east (−z,x), south (−x,−z), west (z,−x). 한 칸이 사라지면 나머지도 사라진다.
- **블록 엔티티**: 값을 적지 않은 키는 기본값, 범위를 벗어난 값은 가장 가까운 값(고르기·색은 기본값)이 된다. 틱을 돌지 않는다. 월드 파일에 직접 쓸 때는 `id`, `x`, `y`, `z` 와 아래 키를 함께 적는다. 블록만 있고 블록 엔티티가 없으면 불러올 때 기본값으로 채워진다.
- **색**은 `"#rrggbb"` 문자열.
- 모든 꾸미기 블록은 크리에이티브에서만 부수고 놓을 수 있고(피스톤에 밀리지 않음) 떨어지는 아이템이 없다.
- 월드 파일을 직접 편집하면 조명 값이 다시 계산되지 않을 수 있다. 빛을 내는 블록을 놓은 청크는 조명 자료를 지워 게임이 다시 계산하게 할 것.

## 줄(줄조명·솔가지 줄·벨벳 로프)의 자료 구조

줄은 **한쪽 끝에만** 저장한다. 상대 끝에도 같은 종류의 블록이 있어야 보이고, 서버는 상대 끝 청크가 불리면 블록이 있는지 확인해 없으면 줄을 지운다. `To` 는 이 블록에서 상대 블록까지의 상대 좌표라 구조물을 통째로 옮겨도 된다 (회전하면 `To` 도 돌려야 한다).

```
{id:"newyearcountdown:decor_link", Links:[{To:[I;dx,dy,dz], Kind:"lights", Color:"warm", ...}, ...]}
```

줄 모양은 두 고리 사이의 포물선이고 가운데가 수평 거리의 `Sag` % 만큼 처진다. 최대 48칸. 매달리는 점: 고리는 붙은 면에서 2.6/16 칸, 로프 기둥은 높이 14.2/16 칸.

## 목록

| 갈래 | 이름 | ID |
|---|---|---|
| 조명·네온 | 줄조명 고리 | `newyearcountdown:light_hook` |
| 조명·네온 | 네온사인 | `newyearcountdown:neon_sign` |
| 조명·네온 | 마키 조명 | `newyearcountdown:marquee_light` |
| 조명·네온 | 크리스털 샹들리에 | `newyearcountdown:chandelier` |
| 조명·네온 | 호텔 벽등 | `newyearcountdown:wall_sconce` |
| 카지노 | 카지노 카펫 | `newyearcountdown:casino_carpet` |
| 카지노 | 카지노 카펫 원형 문양 | `newyearcountdown:casino_carpet_medallion` |
| 카지노 | 카지노 카펫 블록 | `newyearcountdown:casino_carpet_block` |
| 카지노 | 카지노 카펫 원형 문양 블록 | `newyearcountdown:casino_carpet_medallion_block` |
| 카지노 | 고급 벽 마감 | `newyearcountdown:wall_panel` |
| 카지노 | 장식 기둥 | `newyearcountdown:pillar` |
| 카지노 | 천장 간접조명 몰딩 | `newyearcountdown:ceiling_moulding` |
| 카지노 | 벨벳 커튼 | `newyearcountdown:velvet_curtain` |
| 카지노 | 칩 교환 창구 (CASHIER) | `newyearcountdown:cashier_window` |
| 카지노 | 금고 | `newyearcountdown:safe` |
| 카지노 | 칩 더미 | `newyearcountdown:chip_pile` |
| 카지노 | 벨벳 로프 기둥 | `newyearcountdown:rope_stanchion` |
| 카지노 | 잭팟 전광판 | `newyearcountdown:jackpot_board` |
| 바·라운지 | 양주 진열장 | `newyearcountdown:liquor_shelf` |
| 바·라운지 | 바 소품 | `newyearcountdown:bar_prop` |
| 바·라운지 | 바 세팅 세트 | `newyearcountdown:bar_set` |
| 바·라운지 | 바 무드등 | `newyearcountdown:bar_lamp` |
| 바·라운지 | 슬롯머신 스툴 | `newyearcountdown:slot_stool` |
| 바·라운지 | 가죽 회전의자 | `newyearcountdown:swivel_chair` |
| 바·라운지 | 벨벳 소파 | `newyearcountdown:velvet_sofa` |
| 바·라운지 | 라운지 1인 의자 | `newyearcountdown:lounge_armchair` |
| 바·라운지 | 소형 원형 커피테이블 | `newyearcountdown:coffee_table` |
| 바·라운지 | 스탠딩 칵테일 테이블 | `newyearcountdown:cocktail_table` |
| 크리스마스·새해 | 트리 장식 | `newyearcountdown:tree_ornament` |
| 크리스마스·새해 | 선물 상자 | `newyearcountdown:gift_box` |
| 크리스마스·새해 | 선물 보관함 | `newyearcountdown:gift_chest` |
| 크리스마스·새해 | 크리스마스 리스 | `newyearcountdown:wreath` |
| 크리스마스·새해 | 솔가지 가랜드 | `newyearcountdown:pine_garland` |
| 크리스마스·새해 | 새해 카운트다운 전광판 | `newyearcountdown:countdown_board` |
| 크리스마스·새해 | 화분 전나무 | `newyearcountdown:potted_fir` |
| 크리스마스·새해 | 포인세티아 화분 | `newyearcountdown:poinsettia` |
| 한국 전통 | 청사초롱 | `newyearcountdown:cheongsachorong` |
| 한국 전통 | 한지 등불 | `newyearcountdown:hanji_lantern` |
| 한국 전통 | 단청 장식 블록 | `newyearcountdown:dancheong_block` |
| 한국 전통 | 기와·처마 | `newyearcountdown:giwa_roof` |
| 한국 전통 | 문살 창호 | `newyearcountdown:munsal_window` |
| 한국 전통 | 한옥 현판 | `newyearcountdown:hanok_plaque` |
| 한국 전통 | 복주머니 | `newyearcountdown:bokjumeoni` |
| 한국 전통 | 전통 매듭 장식 | `newyearcountdown:norigae_knot` |
| 야외 | 야외 원형 화로 | `newyearcountdown:fire_pit` |
| 야외 | 장작더미 | `newyearcountdown:firewood_stack` |
| 야외 | 통나무 벤치 | `newyearcountdown:log_bench` |
| 야외 | 야외 벤치 | `newyearcountdown:park_bench` |
| 야외 | 빈티지 가로등 | `newyearcountdown:street_lamp` |
| 야외 | 겨울 야외 난로 | `newyearcountdown:patio_heater` |
| 야외 | A형 입간판 | `newyearcountdown:aframe_sign` |
| 야외 | 목제 이정표 | `newyearcountdown:signpost` |
| 야외 | 상점 차양 | `newyearcountdown:stall_awning` |
| 야외 | 소형 상점 | `newyearcountdown:market_stall` |
| 야외 | 야외 식탁 | `newyearcountdown:picnic_table` |
| 야외 | 눈 덮인 덤불 | `newyearcountdown:snowy_bush` |

## 조명·네온

### 줄조명 고리 — `newyearcountdown:light_hook`

- 크기: 블록 1칸, 모델 범위 (0.4, 0.0, 0.4) – (0.6, 1.0, 1.0) + 설정에 따른 모양
- 기준점: 놓은 칸. 놓기: 누른 면에 붙는다 (여섯 방향)
- 방향: north, east, south, west, up, down
- 상태 속성: `facing` = north | east | south | west | up | down (기본 up); `finish` = black | gold | white (기본 black)
- 블록 엔티티: `newyearcountdown:decor_link`

  | 키 | 종류 | 기본값 | 허용값 |
  |---|---|---|---|
  | `Kind` | enum | `"lights"` | lights / garland |
  | `Color` | enum | `"warm"` | warm / cool / multi / red_green / gold / rgb |
  | `Bulb` | enum | `"globe"` | globe / candle / star / lantern |
  | `Mode` | enum | `"steady"` | steady / breathe / twinkle / chase / wave / cycle |
  | `Speed` | int | `3` | 1–7 |
  | `Bright` | int | `80` | 0–100 |
  | `Spacing` | int | `10` | 4–64 |
  | `Sag` | int | `6` | 0–50 |
  | `Wire` | enum | `"black"` | black / green / white |

- NBT 예: `{Links:[{To:[I;12,0,5],Kind:"lights",Color:"warm",Bulb:"globe",Mode:"steady",Speed:3,Bright:80,Spacing:10,Sag:6,Wire:"black"}]}`
- 명령 예:

  ```
  /setblock ~12 ~ ~5 newyearcountdown:light_hook[facing=up,finish=black]
  /setblock ~ ~ ~ newyearcountdown:light_hook[facing=up,finish=black]{Links:[{To:[I;12,0,5],Kind:"lights",Color:"warm",Bulb:"globe",Mode:"steady",Speed:3,Bright:80,Spacing:10,Sag:6,Wire:"black"}]}
  ```
- 연결: Links 로 최대 48칸, 한 끝에서 16줄까지.
- 충돌: 없음. 밝기: 0
- 큰 구조물: 한 칸짜리 끝점 여럿을 놓고 Links 로 잇는다.
- 주의: 줄조명·솔가지 줄의 끝점. 줄은 먼저 누른 쪽 블록 엔티티의 Links 에만 저장된다. 붙은 블록이 사라지면 고리와 줄이 함께 사라진다.

### 네온사인 — `newyearcountdown:neon_sign`

- 크기: 블록 1칸, 모델 범위 (0.0, 0.0, 0.41) – (1.0, 1.0, 1.0) + 설정에 따른 모양
- 기준점: 놓은 칸. 놓기: 누른 면에 따라 mount 가 벽·천장·바닥으로 정해진다
- 방향: north, east, south, west
- 상태 속성: `facing` = north | east | south | west (기본 north); `mount` = wall | ceiling | floor (기본 wall); `light` = 0–15 (기본 10)
- 블록 엔티티: `newyearcountdown:decor`

  | 키 | 종류 | 기본값 | 허용값 |
  |---|---|---|---|
  | `Text` | string | `"CASINO"` | 최대 120자, 줄바꿈 \n |
  | `Color` | color | `"#ff3b30"` | #rrggbb |
  | `BorderColor` | color | `"#ffc93c"` | #rrggbb |
  | `Border` | enum | `"single"` | none / single / double |
  | `Width` | int | `5` | 1–12 |
  | `Height` | int | `2` | 1–6 |
  | `TextSize` | int | `100` | 30–100 |
  | `Tube` | int | `2` | 1–5 |
  | `Glow` | int | `70` | 0–100 |
  | `Mode` | enum | `"steady"` | steady / blink / breathe / twinkle / chase / wave / rainbow |
  | `Speed` | int | `3` | 1–7 |
  | `Back` | enum | `"black"` | black / metal / walnut / clear / none |
  | `Frame` | enum | `"gold"` | gold / brass / chrome / black / none |
  | `DoubleSided` | bool | `0b` | 0b / 1b |
  | `Drop` | int | `0` | 0–80 |

- NBT 예: `{Text:"HAPPY\nNEW YEAR",Color:"#ffd694",BorderColor:"#ff3b30",Width:5,Height:3}`
- 명령 예:

  ```
  /setblock ~ ~ ~ newyearcountdown:neon_sign[facing=north,mount=wall,light=10]{Text:"HAPPY\nNEW YEAR",Color:"#ffd694",BorderColor:"#ff3b30",Width:5,Height:3}
  ```
- 연결: 없음
- 충돌: 없음. 밝기: light 속성 값 그대로 (0–15)
- 큰 구조물: 한 칸만 놓으면 된다. 큰 모양은 설정(NBT)대로 그 칸 둘레에 그려진다.
- 주의: 간판은 블록 한 칸을 가운데로 Width×Height 칸만큼 퍼진다. 벽에 붙이면 세로도 블록 가운데 기준이고, 천장·바닥은 Drop(1/16 칸)만큼 띄운다. 폭이 짝수면 반 칸 걸친다.

### 마키 조명 — `newyearcountdown:marquee_light`

- 크기: 블록 1칸, 모델 범위 (0.0, 0.0, 0.67) – (1.0, 1.0, 1.0)
- 기준점: 놓은 칸. 놓기: 누른 면에 붙는다 (여섯 방향)
- 방향: north, east, south, west, up, down
- 상태 속성: `facing` = north | east | south | west | up | down (기본 north); `shape` = auto | auto_round | horizontal | vertical (기본 auto); `mode` = steady | chase | chase_reverse | bounce | odd_even | twinkle | wave (기본 chase); `color` = warm | cool | red | multi (기본 warm); `frame` = gold | brass | chrome | black (기본 gold)
- 블록 엔티티: 없음
- 명령 예:

  ```
  /setblock ~ ~ ~ newyearcountdown:marquee_light[facing=north,shape=auto,mode=chase,color=warm,frame=gold]
  /fill ~ ~ ~ ~7 ~3 ~0 newyearcountdown:marquee_light[facing=north,shape=auto,mode=chase,color=warm,frame=gold]
  ```
- 연결: 같은 facing 의 이웃과 상하좌우로 이어진다.
- 충돌: 없음. 밝기: 10
- 주의: 전구 번호를 월드 좌표에서 세므로 몇 칸을 이어도 불빛이 연속된다. shape=auto 는 이웃을 보고 가로·세로·모서리를 고른다. 블록 엔티티 없음 (움직이는 텍스처).

### 크리스털 샹들리에 — `newyearcountdown:chandelier`

- 크기: 블록 1칸, 모델 범위 (0.25, 0.56, 0.25) – (0.75, 1.0, 0.75) + 설정에 따른 모양
- 기준점: 놓은 칸. 놓기: 앞면이 놓는 사람을 본다
- 방향: 없음
- 상태 속성: `light` = 0–15 (기본 15)
- 블록 엔티티: `newyearcountdown:decor`

  | 키 | 종류 | 기본값 | 허용값 |
  |---|---|---|---|
  | `Size` | int | `5` | 3–9 |
  | `Design` | enum | `"classic"` | classic / tiered / art_deco / modern / vintage |
  | `Length` | int | `24` | 4–128 |
  | `Raise` | int | `0` | 0–16 |
  | `Color` | color | `"#ffd694"` | #rrggbb |
  | `Bright` | int | `80` | 0–100 |
  | `Mode` | enum | `"steady"` | steady / breathe / twinkle |

- NBT 예: `{Size:7,Design:"classic",Length:40}`
- 명령 예:

  ```
  /setblock ~ ~ ~ newyearcountdown:chandelier[light=15]{Size:7,Design:"classic",Length:40}
  ```
- 연결: 없음
- 충돌: 없음. 밝기: light 속성 값 그대로 (0–15)
- 큰 구조물: 한 칸만 놓으면 된다. 큰 모양은 설정(NBT)대로 그 칸 둘레에 그려진다.
- 주의: 천장 아래 한 칸에만 블록이 있고 모양은 그 칸을 중심으로 Size 칸 지름, Length(1/16 칸) 아래로 늘어진다. 천장이 반 블록 등으로 떠 있으면 Raise 로 받침을 올려 붙인다. 충돌 없음. 빛은 천장 쪽 기준 칸에서 나오므로 천장이 11~12칸이면 바닥은 어둡다: 바닥까지 밝히려면 벽등·바 무드등이나 minecraft:light 를 함께 쓸 것.

### 호텔 벽등 — `newyearcountdown:wall_sconce`

- 크기: 블록 1칸, 모델 범위 (0.24, 0.14, 0.57) – (0.76, 0.9, 1.11)
- 기준점: 놓은 칸. 놓기: 누른 벽에 붙고 앞면이 벽 바깥을 본다
- 방향: north, east, south, west
- 상태 속성: `facing` = north | east | south | west (기본 north); `design` = hotel | crystal | candle (기본 hotel); `lit` = true | false (기본 true)
- 블록 엔티티: 없음
- 명령 예:

  ```
  /setblock ~ ~ ~ newyearcountdown:wall_sconce[facing=north,design=hotel,lit=true]
  ```
- 연결: 없음
- 충돌: 없음. 밝기: lit=true 일 때 13, 아니면 0


## 카지노

### 카지노 카펫 — `newyearcountdown:casino_carpet`

- 크기: 블록 1칸, 모델 범위 (0.0, 0.0, 0.0) – (1.0, 0.06, 1.0)
- 기준점: 놓은 칸. 놓기: 앞면이 놓는 사람을 본다
- 방향: north, east, south, west
- 상태 속성: `color` = burgundy | navy | emerald | purple | black | cream | red (기본 burgundy); `pattern` = arabesque | diamond | suits | deco | floral | chips | plain (기본 arabesque); `facing` = north | east | south | west (기본 north); `border` = none | auto | edge | both | corner | inner | end (기본 auto)
- 블록 엔티티: 없음
- 명령 예:

  ```
  /setblock ~ ~ ~ newyearcountdown:casino_carpet[color=burgundy,pattern=arabesque,facing=north,border=auto]
  /fill ~ ~ ~ ~7 ~0 ~7 newyearcountdown:casino_carpet[color=burgundy,pattern=arabesque,facing=north,border=auto]
  ```
- 연결: 같은 color 의 카펫과 이어지고, 끊기는 쪽에 테두리(border=auto).
- 충돌: 모양대로. 밝기: 0
- 주의: 무늬 자리는 월드 좌표(x mod 4, z mod 4)로 정해진다. border=auto 는 같은 색 카펫이 끊기는 쪽에 테두리를 그린다. edge=facing 쪽 한 변, both=facing 의 양옆, corner=facing 과 그 시계 방향, inner=그 사이 안쪽 구석, end=세 변. 얇은 카펫(1/16 칸) 위에 이 모드의 테이블·가구·로프 기둥을 놓으면 그 칸의 바닥 블록이 같은 무늬의 casino_carpet_block 으로 바뀌어 다리 아래도 이어진다.

### 카지노 카펫 원형 문양 — `newyearcountdown:casino_carpet_medallion`

- 크기: 블록 1칸, 모델 범위 (0.0, 0.0, 0.0) – (1.0, 0.06, 1.0)
- 기준점: 놓은 칸. 놓기: 앞면이 놓는 사람을 본다
- 방향: 없음
- 상태 속성: `color` = burgundy | navy | emerald | purple | black | cream | red (기본 burgundy); `size` = 5 | 7 (기본 7); `x` = 0 | 1 | 2 | 3 | 4 | 5 | 6 (기본 3); `z` = 0 | 1 | 2 | 3 | 4 | 5 | 6 (기본 3)
- 블록 엔티티: 없음
- 명령 예:

  ```
  /setblock ~ ~ ~ newyearcountdown:casino_carpet_medallion[color=burgundy,size=5,x=0,z=0]
  (x=0..4, z=0..4 를 25칸에 차례로)
  ```
- 연결: 없음
- 충돌: 모양대로. 밝기: 0
- 주의: 칸마다 x·z 가 무늬의 조각 번호다 (북서쪽이 0,0). 손으로 놓으면 size×size 칸이 한꺼번에 깔리고, 명령으로는 칸마다 x·z 를 적는다.

### 카지노 카펫 블록 — `newyearcountdown:casino_carpet_block`

- 크기: 블록 1칸, 모델 범위 (0.0, 0.0, 0.0) – (1.0, 1.0, 1.0)
- 기준점: 놓은 칸. 놓기: 앞면이 놓는 사람을 본다
- 방향: north, east, south, west
- 상태 속성: `color` = burgundy | navy | emerald | purple | black | cream | red (기본 burgundy); `pattern` = arabesque | diamond | suits | deco | floral | chips | plain (기본 arabesque); `facing` = north | east | south | west (기본 north); `border` = none | auto | edge | both | corner | inner | end (기본 auto)
- 블록 엔티티: 없음
- 명령 예:

  ```
  /setblock ~ ~ ~ newyearcountdown:casino_carpet_block[color=burgundy,pattern=arabesque,facing=north,border=auto]
  /fill ~ ~ ~ ~7 ~0 ~7 newyearcountdown:casino_carpet_block[color=burgundy,pattern=arabesque,facing=north,border=auto]
  ```
- 연결: 같은 color 의 카펫 블록과 이어지고, 끊기는 쪽에 테두리(border=auto).
- 충돌: 꽉 찬 블록. 밝기: 0
- 주의: 무늬 자리는 월드 좌표(x mod 4, z mod 4)로 정해진다. border=auto 는 같은 색 카펫이 끊기는 쪽에 테두리를 그린다. edge=facing 쪽 한 변, both=facing 의 양옆, corner=facing 과 그 시계 방향, inner=그 사이 안쪽 구석, end=세 변.

### 카지노 카펫 원형 문양 블록 — `newyearcountdown:casino_carpet_medallion_block`

- 크기: 블록 1칸, 모델 범위 (0.0, 0.0, 0.0) – (1.0, 1.0, 1.0)
- 기준점: 놓은 칸. 놓기: 앞면이 놓는 사람을 본다
- 방향: 없음
- 상태 속성: `color` = burgundy | navy | emerald | purple | black | cream | red (기본 burgundy); `size` = 5 | 7 (기본 7); `x` = 0 | 1 | 2 | 3 | 4 | 5 | 6 (기본 3); `z` = 0 | 1 | 2 | 3 | 4 | 5 | 6 (기본 3)
- 블록 엔티티: 없음
- 명령 예:

  ```
  /setblock ~ ~ ~ newyearcountdown:casino_carpet_medallion_block[color=burgundy,size=5,x=0,z=0]
  (x=0..4, z=0..4 를 25칸에 차례로)
  ```
- 연결: 없음
- 충돌: 꽉 찬 블록. 밝기: 0
- 주의: 칸마다 x·z 가 무늬의 조각 번호다 (북서쪽이 0,0). 손으로 놓으면 size×size 칸이 한꺼번에 깔리고, 명령으로는 칸마다 x·z 를 적는다.

### 고급 벽 마감 — `newyearcountdown:wall_panel`

- 크기: 블록 1칸, 모델 범위 (0.0, 0.0, 0.0) – (1.0, 1.0, 1.0)
- 기준점: 놓은 칸. 놓기: 앞면이 놓는 사람을 본다
- 방향: 없음
- 상태 속성: `finish` = black_marble | white_marble | burgundy_quilt | emerald_quilt | navy_quilt | walnut_panel | gold_stripe (기본 black_marble); `trim` = auto | none | top | bottom | both (기본 auto)
- 블록 엔티티: 없음
- 명령 예:

  ```
  /setblock ~ ~ ~ newyearcountdown:wall_panel[finish=black_marble,trim=auto]
  /fill ~ ~ ~ ~7 ~3 ~0 newyearcountdown:wall_panel[finish=black_marble,trim=auto]
  ```
- 연결: 같은 블록끼리 위아래를 보고 걸레받이·몰딩을 정한다(trim=auto). 바탕 무늬는 월드 좌표로 이어진다.
- 충돌: 꽉 찬 블록. 밝기: 0
- 주의: 꽉 찬 블록이고 네 옆면 어디든 마감이 나온다. 몰딩·골·단추는 벽면에서 최대 1/16 칸 튀어나온다 (충돌은 한 칸 그대로).

### 장식 기둥 — `newyearcountdown:pillar`

- 크기: 블록 1칸, 모델 범위 (0.06, 0.0, 0.06) – (0.94, 1.0, 0.94)
- 기준점: 놓은 칸. 놓기: 앞면이 놓는 사람을 본다
- 방향: 없음
- 상태 속성: `material` = brass | black_marble | white_marble (기본 brass)
- 블록 엔티티: 없음
- 명령 예:

  ```
  /setblock ~ ~ ~ newyearcountdown:pillar[material=brass]
  /fill ~ ~ ~ ~7 ~3 ~0 newyearcountdown:pillar[material=brass]
  ```
- 연결: 위아래의 같은 블록과 이어진다.
- 충돌: 모양대로. 밝기: 0
- 주의: 세로로 이어진다. 받침은 맨 아래, 머리장식은 맨 위 칸에만 그려진다.

### 천장 간접조명 몰딩 — `newyearcountdown:ceiling_moulding`

- 크기: 블록 1칸, 모델 범위 (0.0, 0.5, 0.0) – (1.0, 0.93, 1.0)
- 기준점: 놓은 칸. 놓기: 누른 벽에 붙고 앞면이 벽 바깥을 본다
- 방향: north, east, south, west
- 상태 속성: `facing` = north | east | south | west (기본 north); `finish` = white | gold | walnut (기본 white); `lit` = true | false (기본 true)
- 블록 엔티티: 없음
- 명령 예:

  ```
  /setblock ~ ~ ~ newyearcountdown:ceiling_moulding[facing=north,finish=white,lit=true]
  ```
- 연결: 안쪽·바깥쪽 모서리를 이웃의 방향으로 정한다.
- 충돌: 없음. 밝기: lit=true 일 때 11, 아니면 0
- 주의: 천장 바로 아래, 벽 앞 칸에 놓는다. facing = 방 안쪽. 바깥 모서리는 모서리 칸에도 하나 놓아야 이어진다.

### 벨벳 커튼 — `newyearcountdown:velvet_curtain`

- 크기: 블록 1칸, 모델 범위 (-0.0, 0.0, 0.6) – (1.0, 1.0, 0.94)
- 기준점: 놓은 칸. 놓기: 누른 벽에 붙고 앞면이 벽 바깥을 본다
- 방향: north, east, south, west
- 상태 속성: `facing` = north | east | south | west (기본 north); `color` = burgundy | navy | emerald | black | red (기본 burgundy); `style` = closed | tied_left | tied_right (기본 closed)
- 블록 엔티티: 없음
- 명령 예:

  ```
  /setblock ~ ~ ~ newyearcountdown:velvet_curtain[facing=north,color=burgundy,style=closed]
  /fill ~ ~ ~ ~7 ~3 ~0 newyearcountdown:velvet_curtain[facing=north,color=burgundy,style=closed]
  ```
- 연결: 위아래의 같은 블록과 이어진다.
- 충돌: 없음. 밝기: 0
- 주의: 세로로 이어진다. 맨 위 칸에 봉과 덧단, 맨 아래 칸에 금술. tied_left = 마주 볼 때 왼쪽으로 걷어 묶은 모양.

### 칩 교환 창구 (CASHIER) — `newyearcountdown:cashier_window`

- 크기: 블록 9칸 (part 자리 0:(0,0,0), 1:(1,0,0), 2:(-1,0,0), 3:(0,1,0), 4:(1,1,0), 5:(-1,1,0), 6:(0,2,0), 7:(1,2,0), 8:(-1,2,0)), 모델 범위 (-1.0, -0.0, 0.12) – (2.0, 3.0, 1.0)
- 기준점: 기준 칸(part=0). 놓기: 앞면이 놓는 사람을 본다
- 방향: north, east, south, west
- 상태 속성: `facing` = north | east | south | west (기본 north); `part` = 0–8 (기본 0)
- 블록 엔티티: 없음
- 명령 예:

  ```
  /setblock ~ ~ ~ newyearcountdown:cashier_window[facing=north,part=0]
  /setblock ~1 ~ ~ newyearcountdown:cashier_window[facing=north,part=1]
  /setblock ~-1 ~ ~ newyearcountdown:cashier_window[facing=north,part=2]
  /setblock ~ ~1 ~ newyearcountdown:cashier_window[facing=north,part=3]
  /setblock ~1 ~1 ~ newyearcountdown:cashier_window[facing=north,part=4]
  /setblock ~-1 ~1 ~ newyearcountdown:cashier_window[facing=north,part=5]
  /setblock ~ ~2 ~ newyearcountdown:cashier_window[facing=north,part=6]
  /setblock ~1 ~2 ~ newyearcountdown:cashier_window[facing=north,part=7]
  /setblock ~-1 ~2 ~ newyearcountdown:cashier_window[facing=north,part=8]
  ```
- 연결: 없음
- 충돌: 모양대로. 밝기: 9
- 주의: 3×3칸 구조물. 기존 칩 교환소(chip_exchange)의 창을 그대로 열며 새 화폐나 기록이 없다. part 0 이 가운데 아래 칸.

### 금고 — `newyearcountdown:safe`

- 크기: 블록 1칸, 모델 범위 (0.06, 0.0, -0.5) – (0.96, 0.98, 1.0)
- 기준점: 놓은 칸. 놓기: 앞면이 놓는 사람을 본다
- 방향: north, east, south, west
- 상태 속성: `facing` = north | east | south | west (기본 north); `open` = true | false (기본 false)
- 블록 엔티티: 없음
- 명령 예:

  ```
  /setblock ~ ~ ~ newyearcountdown:safe[facing=north,open=false]
  ```
- 연결: 없음
- 충돌: 모양대로. 밝기: 0

### 칩 더미 — `newyearcountdown:chip_pile`

- 크기: 블록 1칸, 모델 범위 (0.12, -0.0, 0.16) – (0.88, 0.79, 0.81)
- 기준점: 놓은 칸. 놓기: 앞면이 놓는 사람을 본다
- 방향: north, east, south, west
- 상태 속성: `facing` = north | east | south | west (기본 north); `kind` = stacks | tower | scattered | tray (기본 stacks)
- 블록 엔티티: 없음
- 명령 예:

  ```
  /setblock ~ ~ ~ newyearcountdown:chip_pile[facing=north,kind=stacks]
  ```
- 연결: 없음
- 충돌: 없음. 밝기: 0

### 벨벳 로프 기둥 — `newyearcountdown:rope_stanchion`

- 크기: 블록 1칸, 모델 범위 (0.28, 0.0, 0.28) – (0.72, 1.01, 0.72) + 설정에 따른 모양
- 기준점: 놓은 칸. 놓기: 앞면이 놓는 사람을 본다
- 방향: 없음
- 상태 속성: `finish` = gold | chrome | black (기본 gold)
- 블록 엔티티: `newyearcountdown:decor_link`

  | 키 | 종류 | 기본값 | 허용값 |
  |---|---|---|---|
  | `Rope` | enum | `"red"` | red / black / navy / burgundy / emerald |
  | `Sag` | int | `18` | 0–50 |

- NBT 예: `{Links:[{To:[I;2,0,0],Rope:"red",Sag:18}]}`
- 명령 예:

  ```
  /setblock ~2 ~ ~ newyearcountdown:rope_stanchion[finish=gold]
  /setblock ~ ~ ~ newyearcountdown:rope_stanchion[finish=gold]{Links:[{To:[I;2,0,0],Rope:"red",Sag:18}]}
  ```
- 연결: Links 로 최대 48칸, 손으로 놓으면 3칸 안의 기둥과 저절로 이어진다.
- 충돌: 모양대로. 밝기: 0
- 큰 구조물: 한 칸짜리 끝점 여럿을 놓고 Links 로 잇는다.
- 주의: 로프는 먼저 놓인(누른) 기둥의 Links 에 저장된다. 대각선·높이 차이 모두 가능하고 로프에는 충돌이 없다. 길어도 0.55칸까지만 처져 바닥에 끌리지 않는다.

### 잭팟 전광판 — `newyearcountdown:jackpot_board`

- 크기: 블록 1칸, 모델 범위 (0.0, 0.0, 0.41) – (1.0, 1.0, 1.0) + 설정에 따른 모양
- 기준점: 놓은 칸. 놓기: 누른 면에 따라 mount 가 벽·천장·바닥으로 정해진다
- 방향: north, east, south, west
- 상태 속성: `facing` = north | east | south | west (기본 north); `mount` = wall | ceiling | floor (기본 wall); `light` = 0–15 (기본 10)
- 블록 엔티티: `newyearcountdown:decor`

  | 키 | 종류 | 기본값 | 허용값 |
  |---|---|---|---|
  | `Width` | int | `5` | 2–12 |
  | `Height` | int | `3` | 2–6 |
  | `Color` | color | `"#ffc93c"` | #rrggbb |
  | `SubColor` | color | `"#ff3b30"` | #rrggbb |
  | `Frame` | enum | `"gold"` | gold / brass / chrome / black |
  | `Bulbs` | bool | `1b` | 0b / 1b |
  | `DoubleSided` | bool | `0b` | 0b / 1b |
  | `Drop` | int | `0` | 0–80 |

- NBT 예: `{Width:7,Height:3}`
- 명령 예:

  ```
  /setblock ~ ~ ~ newyearcountdown:jackpot_board[facing=north,mount=wall,light=10]{Width:7,Height:3}
  ```
- 연결: 없음
- 충돌: 없음. 밝기: light 속성 값 그대로 (0–15)
- 큰 구조물: 한 칸만 놓으면 된다. 큰 모양은 설정(NBT)대로 그 칸 둘레에 그려진다.
- 주의: 금액·마지막 당첨은 서버의 카지노 기록에서 읽어 값이 바뀔 때만 보낸다. 블록에는 모양 설정만 저장된다.


## 바·라운지

### 양주 진열장 — `newyearcountdown:liquor_shelf`

- 크기: 블록 1칸, 모델 범위 (-0.0, -0.0, 0.21) – (1.0, 1.0, 1.0)
- 기준점: 놓은 칸. 놓기: 누른 벽에 붙고 앞면이 벽 바깥을 본다
- 방향: north, east, south, west
- 상태 속성: `facing` = north | east | south | west (기본 north); `frame` = walnut | dark_oak | black | brass (기본 walnut); `contents` = random | whiskey | cognac | wine | champagne | vodka | gin | rum | tequila | liqueur | soju_sake | beer | mixed | wine_glasses | cocktail_glasses | empty (기본 random); `lit` = true | false (기본 true)
- 블록 엔티티: 없음
- 명령 예:

  ```
  /setblock ~ ~ ~ newyearcountdown:liquor_shelf[facing=north,frame=walnut,contents=random,lit=true]
  /fill ~ ~ ~ ~7 ~3 ~0 newyearcountdown:liquor_shelf[facing=north,frame=walnut,contents=random,lit=true]
  ```
- 연결: 상하좌우의 같은 블록과 이어진다.
- 충돌: 모양대로. 밝기: lit=true 일 때 9, 아니면 0
- 주의: 이웃한 같은 블록(틀 색은 달라도)과 이어지면 사이 틀이 사라진다. contents=random 은 위치마다 다른 배열을 고른다. 블록 엔티티 없음.

### 바 소품 — `newyearcountdown:bar_prop`

- 크기: 블록 1칸, 모델 범위 (0.16, -0.0, 0.17) – (0.87, 0.94, 0.97)
- 기준점: 놓은 칸. 놓기: 앞면이 놓는 사람을 본다
- 방향: north, east, south, west
- 상태 속성: `facing` = north | east | south | west (기본 north); `kind` = shaker | ice_bucket | champagne_bucket | wine | whiskey | cocktails | beer_tap | bottles | tray | menu (기본 shaker)
- 블록 엔티티: 없음
- 명령 예:

  ```
  /setblock ~ ~ ~ newyearcountdown:bar_prop[facing=north,kind=shaker]
  ```
- 연결: 없음
- 충돌: 없음. 밝기: 0
- 주의: 카운터·테이블 위 한 칸에 놓는 소품. 충돌 없음.

### 바 세팅 세트 — `newyearcountdown:bar_set`

- 크기: 블록 1칸, 모델 범위 (0.07, -0.0, 0.19) – (0.94, 0.71, 0.89)
- 기준점: 놓은 칸. 놓기: 앞면이 놓는 사람을 본다
- 방향: north, east, south, west
- 상태 속성: `facing` = north | east | south | west (기본 north); `kind` = whiskey | cocktail | champagne | wine | sake (기본 whiskey)
- 블록 엔티티: 없음
- 명령 예:

  ```
  /setblock ~ ~ ~ newyearcountdown:bar_set[facing=north,kind=whiskey]
  ```
- 연결: 없음
- 충돌: 없음. 밝기: 0

### 바 무드등 — `newyearcountdown:bar_lamp`

- 크기: 블록 1칸, 모델 범위 (0.29, 0.0, 0.29) – (0.71, 0.65, 0.71)
- 기준점: 놓은 칸. 놓기: 앞면이 놓는 사람을 본다
- 방향: north, east, south, west
- 상태 속성: `facing` = north | east | south | west (기본 north); `design` = brass | crystal | candle (기본 brass); `lit` = true | false (기본 true)
- 블록 엔티티: 없음
- 명령 예:

  ```
  /setblock ~ ~ ~ newyearcountdown:bar_lamp[facing=north,design=brass,lit=true]
  ```
- 연결: 없음
- 충돌: 없음. 밝기: lit=true 일 때 10, 아니면 0

### 슬롯머신 스툴 — `newyearcountdown:slot_stool`

- 크기: 블록 1칸, 모델 범위 (0.19, 0.0, 0.19) – (0.81, 0.68, 0.81)
- 기준점: 놓은 칸. 놓기: 앞면이 놓는 사람을 본다
- 방향: north, east, south, west
- 상태 속성: `facing` = north | east | south | west (기본 north); `color` = red | black | white (기본 red)
- 블록 엔티티: 없음
- 명령 예:

  ```
  /setblock ~ ~ ~ newyearcountdown:slot_stool[facing=north,color=red]
  ```
- 연결: 없음
- 충돌: 모양대로. 밝기: 0
- 앉는 자리 1곳 (우클릭)

### 가죽 회전의자 — `newyearcountdown:swivel_chair`

- 크기: 블록 1칸, 모델 범위 (0.11, 0.0, 0.14) – (0.89, 1.31, 0.81)
- 기준점: 놓은 칸. 놓기: 앞면이 놓는 사람을 본다
- 방향: north, east, south, west
- 상태 속성: `facing` = north | east | south | west (기본 north); `color` = black | red | white (기본 black)
- 블록 엔티티: 없음
- 명령 예:

  ```
  /setblock ~ ~ ~ newyearcountdown:swivel_chair[facing=north,color=black]
  ```
- 연결: 없음
- 충돌: 모양대로. 밝기: 0
- 앉는 자리 1곳 (우클릭)

### 벨벳 소파 — `newyearcountdown:velvet_sofa`

- 크기: 블록 1칸, 모델 범위 (-0.0, 0.0, -0.0) – (1.0, 0.99, 0.97)
- 기준점: 놓은 칸. 놓기: 앞면이 놓는 사람을 본다
- 방향: north, east, south, west
- 상태 속성: `facing` = north | east | south | west (기본 north); `color` = burgundy | emerald | navy | black | cream (기본 burgundy)
- 블록 엔티티: 없음
- 명령 예:

  ```
  /setblock ~ ~ ~ newyearcountdown:velvet_sofa[facing=north,color=burgundy]
  ```
- 연결: 좌우의 같은 블록과 이어지고, 앞 이웃이 옆을 보면 코너가 된다.
- 충돌: 모양대로. 밝기: 0
- 앉는 자리 1곳 (우클릭)
- 주의: 좌우 이웃을 보고 팔걸이가 사라진다. 안쪽 모서리 칸(앞 이웃이 옆을 봄)은 코너 등받이가 된다.

### 라운지 1인 의자 — `newyearcountdown:lounge_armchair`

- 크기: 블록 1칸, 모델 범위 (0.06, 0.0, 0.09) – (0.94, 1.07, 0.93)
- 기준점: 놓은 칸. 놓기: 앞면이 놓는 사람을 본다
- 방향: north, east, south, west
- 상태 속성: `facing` = north | east | south | west (기본 north); `color` = burgundy | emerald | navy | black | cream (기본 emerald)
- 블록 엔티티: 없음
- 명령 예:

  ```
  /setblock ~ ~ ~ newyearcountdown:lounge_armchair[facing=north,color=emerald]
  ```
- 연결: 없음
- 충돌: 모양대로. 밝기: 0
- 앉는 자리 1곳 (우클릭)

### 소형 원형 커피테이블 — `newyearcountdown:coffee_table`

- 크기: 블록 1칸, 모델 범위 (0.05, 0.0, 0.05) – (0.95, 0.49, 0.95)
- 기준점: 놓은 칸. 놓기: 앞면이 놓는 사람을 본다
- 방향: 없음
- 상태 속성: `finish` = walnut | black_marble | white_marble | glass (기본 black_marble)
- 블록 엔티티: 없음
- 명령 예:

  ```
  /setblock ~ ~ ~ newyearcountdown:coffee_table[finish=black_marble]
  ```
- 연결: 없음
- 충돌: 모양대로. 밝기: 0

### 스탠딩 칵테일 테이블 — `newyearcountdown:cocktail_table`

- 크기: 블록 1칸, 모델 범위 (0.09, 0.0, 0.09) – (0.91, 1.0, 0.91)
- 기준점: 놓은 칸. 놓기: 앞면이 놓는 사람을 본다
- 방향: 없음
- 상태 속성: `style` = walnut | marble | white_cloth | black_cloth | red_cloth (기본 walnut)
- 블록 엔티티: 없음
- 명령 예:

  ```
  /setblock ~ ~ ~ newyearcountdown:cocktail_table[style=walnut]
  ```
- 연결: 없음
- 충돌: 모양대로. 밝기: 0


## 크리스마스·새해

### 트리 장식 — `newyearcountdown:tree_ornament`

- 크기: 블록 1칸, 모델 범위 (0.11, -0.03, -0.01) – (0.9, 1.0, 0.76)
- 기준점: 놓은 칸. 놓기: 누른 면에 붙는다 (여섯 방향)
- 방향: 없음
- 상태 속성: `kind` = ball_red | ball_green | ball_gold | ball_silver | ball_blue | matte_red | matte_green | matte_gold | matte_silver | matte_blue | bell | ribbon | snowflake | candy_cane | star | light (기본 ball_red); `down` = true | false (기본 true); `up` = true | false (기본 false); `north` = true | false (기본 false); `south` = true | false (기본 false); `east` = true | false (기본 false); `west` = true | false (기본 false)
- 블록 엔티티: 없음
- 명령 예:

  ```
  /setblock ~ ~ ~ newyearcountdown:tree_ornament[kind=ball_red,down=false,north=true]
  ```
- 연결: 없음
- 충돌: 없음. 밝기: kind=star·light 일 때 9, 아니면 0
- 주의: 속성 north=true 는 '북쪽 이웃 블록에 붙어 있음'. 한 칸에 여섯 방향까지 동시에 붙는다. 붙은 블록이 사라지면 그 장식만 사라진다. down=true 인 star 는 나무 꼭대기용으로 똑바로 선다.

### 선물 상자 — `newyearcountdown:gift_box`

- 크기: 블록 1칸, 모델 범위 (0.01, -0.0, 0.04) – (0.98, 0.89, 0.95)
- 기준점: 놓은 칸. 놓기: 앞면이 놓는 사람을 본다
- 방향: north, east, south, west
- 상태 속성: `facing` = north | east | south | west (기본 north); `size` = small | medium | large | pile (기본 medium); `color` = red | green | gold | blue | white (기본 red)
- 블록 엔티티: 없음
- 명령 예:

  ```
  /setblock ~ ~ ~ newyearcountdown:gift_box[facing=north,size=medium,color=red]
  ```
- 연결: 없음
- 충돌: 모양대로. 밝기: 0
- 주의: 장식용 (물건을 넣을 수 없다). 보관용은 gift_chest.

### 선물 보관함 — `newyearcountdown:gift_chest`

- 크기: 블록 1칸, 모델 범위 (0.05, -0.0, 0.01) – (0.95, 0.94, 0.95)
- 기준점: 놓은 칸. 놓기: 앞면이 놓는 사람을 본다
- 방향: north, east, south, west
- 상태 속성: `facing` = north | east | south | west (기본 north); `color` = red | green | gold | blue | white (기본 red)
- 블록 엔티티: `newyearcountdown:decor_storage`
- NBT 예: `{Items:[{Slot:0b,id:"minecraft:cookie",count:8}]}`
- 명령 예:

  ```
  /setblock ~ ~ ~ newyearcountdown:gift_chest[facing=north,color=red]{Items:[{Slot:0b,id:"minecraft:cookie",count:8}]}
  ```
- 연결: 없음
- 충돌: 모양대로. 밝기: 0
- 주의: 바닐라 상자와 같은 27칸, 같은 Items NBT. 부수면 안에 든 것이 사라지지 않게 먼저 비울 것 (크리에이티브 전용 블록).

### 크리스마스 리스 — `newyearcountdown:wreath`

- 크기: 블록 1칸, 모델 범위 (0.13, -0.06, 0.7) – (0.87, 0.93, 1.01)
- 기준점: 놓은 칸. 놓기: 누른 벽에 붙고 앞면이 벽 바깥을 본다
- 방향: north, east, south, west
- 상태 속성: `facing` = north | east | south | west (기본 north); `ribbon` = red | gold | none (기본 red); `lit` = true | false (기본 true)
- 블록 엔티티: 없음
- 명령 예:

  ```
  /setblock ~ ~ ~ newyearcountdown:wreath[facing=north,ribbon=red,lit=true]
  ```
- 연결: 없음
- 충돌: 없음. 밝기: lit=true 일 때 8, 아니면 0

### 솔가지 가랜드 — `newyearcountdown:pine_garland`

- 크기: 블록 1칸, 모델 범위 (-0.14, -0.02, 0.33) – (1.04, 0.96, 0.99)
- 기준점: 놓은 칸. 놓기: 누른 벽에 붙고 앞면이 벽 바깥을 본다
- 방향: north, east, south, west
- 상태 속성: `facing` = north | east | south | west (기본 north); `style` = swag | straight | rail (기본 swag); `lit` = true | false (기본 true)
- 블록 엔티티: 없음
- 명령 예:

  ```
  /setblock ~ ~ ~ newyearcountdown:pine_garland[facing=north,style=swag,lit=true]
  ```
- 연결: 없음
- 충돌: 없음. 밝기: lit=true 일 때 8, 아니면 0

### 새해 카운트다운 전광판 — `newyearcountdown:countdown_board`

- 크기: 블록 1칸, 모델 범위 (0.0, 0.0, 0.41) – (1.0, 1.0, 1.0) + 설정에 따른 모양
- 기준점: 놓은 칸. 놓기: 누른 면에 따라 mount 가 벽·천장·바닥으로 정해진다
- 방향: north, east, south, west
- 상태 속성: `facing` = north | east | south | west (기본 north); `mount` = wall | ceiling | floor (기본 wall); `light` = 0–15 (기본 12)
- 블록 엔티티: `newyearcountdown:decor`

  | 키 | 종류 | 기본값 | 허용값 |
  |---|---|---|---|
  | `Style` | enum | `"led"` | led / clock |
  | `Width` | int | `7` | 2–16 |
  | `Height` | int | `3` | 1–8 |
  | `Color` | color | `"#ff8a2a"` | #rrggbb |
  | `SubColor` | color | `"#ffd694"` | #rrggbb |
  | `Frame` | enum | `"black"` | gold / brass / chrome / black |
  | `DoubleSided` | bool | `0b` | 0b / 1b |
  | `Drop` | int | `0` | 0–80 |

- NBT 예: `{Style:"led",Width:9,Height:4}`
- 명령 예:

  ```
  /setblock ~ ~ ~ newyearcountdown:countdown_board[facing=north,mount=wall,light=12]{Style:"led",Width:9,Height:4}
  ```
- 연결: 없음
- 충돌: 없음. 밝기: light 속성 값 그대로 (0–15)
- 큰 구조물: 한 칸만 놓으면 된다. 큰 모양은 설정(NBT)대로 그 칸 둘레에 그려진다.
- 주의: 목표 시각·시간대는 모드 설정(카운트다운)을 그대로 읽으므로 블록에는 저장하지 않는다. 1초에 한 번, 보이는 글자가 바뀔 때만 다시 그린다.

### 화분 전나무 — `newyearcountdown:potted_fir`

- 크기: 블록 1칸, 모델 범위 (0.1, 0.0, 0.1) – (0.9, 1.61, 0.9)
- 기준점: 놓은 칸. 놓기: 앞면이 놓는 사람을 본다
- 방향: 없음
- 상태 속성: `pot` = terracotta | basket | black (기본 terracotta); `snowy` = true | false (기본 false); `lit` = true | false (기본 false)
- 블록 엔티티: 없음
- 명령 예:

  ```
  /setblock ~ ~ ~ newyearcountdown:potted_fir[pot=terracotta,snowy=false,lit=false]
  ```
- 연결: 없음
- 충돌: 모양대로. 밝기: lit=true 일 때 8, 아니면 0

### 포인세티아 화분 — `newyearcountdown:poinsettia`

- 크기: 블록 1칸, 모델 범위 (0.28, 0.0, 0.19) – (0.74, 0.61, 0.71)
- 기준점: 놓은 칸. 놓기: 앞면이 놓는 사람을 본다
- 방향: 없음
- 상태 속성: `color` = red | white | pink (기본 red)
- 블록 엔티티: 없음
- 명령 예:

  ```
  /setblock ~ ~ ~ newyearcountdown:poinsettia[color=red]
  ```
- 연결: 없음
- 충돌: 없음. 밝기: 0


## 한국 전통

### 청사초롱 — `newyearcountdown:cheongsachorong`

- 크기: 블록 1칸, 모델 범위 (0.26, -0.01, 0.26) – (0.91, 1.0, 1.0)
- 기준점: 놓은 칸. 놓기: 누른 면에 따라 mount 가 벽·천장·바닥으로 정해진다
- 방향: north, east, south, west
- 상태 속성: `facing` = north | east | south | west (기본 north); `mount` = ceiling | wall | floor (기본 ceiling); `lit` = true | false (기본 true)
- 블록 엔티티: 없음
- 명령 예:

  ```
  /setblock ~ ~ ~ newyearcountdown:cheongsachorong[facing=north,mount=ceiling,lit=true]
  ```
- 연결: 없음
- 충돌: 없음. 밝기: lit=true 일 때 13, 아니면 0

### 한지 등불 — `newyearcountdown:hanji_lantern`

- 크기: 블록 1칸, 모델 범위 (0.18, 0.0, 0.18) – (0.82, 1.0, 0.82)
- 기준점: 놓은 칸. 놓기: 누른 면에 따라 mount 가 벽·천장·바닥으로 정해진다
- 방향: north, east, south, west
- 상태 속성: `facing` = north | east | south | west (기본 north); `mount` = floor | ceiling (기본 floor); `shape` = square | round | lotus (기본 square); `lit` = true | false (기본 true)
- 블록 엔티티: 없음
- 명령 예:

  ```
  /setblock ~ ~ ~ newyearcountdown:hanji_lantern[facing=north,mount=floor,shape=square,lit=true]
  ```
- 연결: 없음
- 충돌: 없음. 밝기: lit=true 일 때 12, 아니면 0

### 단청 장식 블록 — `newyearcountdown:dancheong_block`

- 크기: 블록 1칸, 모델 범위 (0.0, 0.0, 0.0) – (1.0, 1.0, 1.0)
- 기준점: 놓은 칸. 놓기: 앞면이 놓는 사람을 본다
- 방향: 없음
- 상태 속성: `pattern` = beam | flower | wave | pillar (기본 beam)
- 블록 엔티티: 없음
- 명령 예:

  ```
  /setblock ~ ~ ~ newyearcountdown:dancheong_block[pattern=beam]
  /fill ~ ~ ~ ~7 ~3 ~0 newyearcountdown:dancheong_block[pattern=beam]
  ```
- 연결: 없음
- 충돌: 꽉 찬 블록. 밝기: 0

### 기와·처마 — `newyearcountdown:giwa_roof`

- 크기: 블록 1칸, 모델 범위 (-0.07, -0.16, -0.07) – (1.07, 1.07, 1.0)
- 기준점: 놓은 칸. 놓기: 앞면이 놓는 사람을 본다
- 방향: north, east, south, west
- 상태 속성: `facing` = north | east | south | west (기본 north); `piece` = slope | eave | ridge | flat (기본 slope)
- 블록 엔티티: 없음
- 명령 예:

  ```
  /setblock ~ ~ ~ newyearcountdown:giwa_roof[facing=north,piece=slope]
  ```
- 연결: 안쪽·바깥쪽 모서리를 이웃의 방향으로 정한다 (slope·eave).
- 충돌: 모양대로. 밝기: 0
- 주의: 경사는 1:1. eave = 막새와 서까래가 달린 맨 아랫줄, ridge = 용마루(facing 과 나란히 옆으로), flat = 평평한 기와.

### 문살 창호 — `newyearcountdown:munsal_window`

- 크기: 블록 1칸, 모델 범위 (-0.21, 0.0, 0.39) – (1.21, 1.0, 0.61)
- 기준점: 놓은 칸. 놓기: 앞면이 놓는 사람을 본다
- 방향: north, east, south, west
- 상태 속성: `facing` = north | east | south | west (기본 north); `pattern` = grid | diamond | band | flower (기본 grid); `lit` = true | false (기본 true)
- 블록 엔티티: 없음
- 명령 예:

  ```
  /setblock ~ ~ ~ newyearcountdown:munsal_window[facing=north,pattern=grid,lit=true]
  ```
- 연결: 상하좌우로 이어지면 사이 문틀이 사라진다.
- 충돌: 모양대로. 밝기: lit=true 일 때 8, 아니면 0

### 한옥 현판 — `newyearcountdown:hanok_plaque`

- 크기: 블록 1칸, 모델 범위 (0.0, 0.0, 0.41) – (1.0, 1.0, 1.0) + 설정에 따른 모양
- 기준점: 놓은 칸. 놓기: 누른 면에 따라 mount 가 벽·천장·바닥으로 정해진다
- 방향: north, east, south, west
- 상태 속성: `facing` = north | east | south | west (기본 north); `mount` = wall | ceiling | floor (기본 wall); `light` = 0–15 (기본 0)
- 블록 엔티티: `newyearcountdown:decor`

  | 키 | 종류 | 기본값 | 허용값 |
  |---|---|---|---|
  | `Text` | string | `"보신각"` | 최대 40자, 줄바꿈 \n |
  | `Color` | color | `"#e8c46a"` | #rrggbb |
  | `Width` | int | `3` | 1–9 |
  | `Height` | int | `1` | 1–4 |
  | `Back` | enum | `"black"` | black / blue / walnut |
  | `Lit` | bool | `0b` | 0b / 1b |
  | `DoubleSided` | bool | `0b` | 0b / 1b |
  | `Drop` | int | `0` | 0–80 |

- NBT 예: `{Text:"보신각",Width:3}`
- 명령 예:

  ```
  /setblock ~ ~ ~ newyearcountdown:hanok_plaque[facing=north,mount=wall,light=0]{Text:"보신각",Width:3}
  ```
- 연결: 없음
- 충돌: 없음. 밝기: light 속성 값 그대로 (0–15)
- 큰 구조물: 한 칸만 놓으면 된다. 큰 모양은 설정(NBT)대로 그 칸 둘레에 그려진다.
- 주의: 네온사인과 같은 배치 규칙. 글자는 게임의 유니폰트 점 글씨로 칠한다.

### 복주머니 — `newyearcountdown:bokjumeoni`

- 크기: 블록 1칸, 모델 범위 (0.2, 0.0, 0.33) – (0.8, 1.0, 1.0)
- 기준점: 놓은 칸. 놓기: 누른 면에 따라 mount 가 벽·천장·바닥으로 정해진다
- 방향: north, east, south, west
- 상태 속성: `facing` = north | east | south | west (기본 north); `mount` = wall | ceiling | floor (기본 wall); `color` = red | blue | gold | green | pink (기본 red)
- 블록 엔티티: 없음
- 명령 예:

  ```
  /setblock ~ ~ ~ newyearcountdown:bokjumeoni[facing=north,mount=wall,color=red]
  ```
- 연결: 없음
- 충돌: 없음. 밝기: 0

### 전통 매듭 장식 — `newyearcountdown:norigae_knot`

- 크기: 블록 1칸, 모델 범위 (0.24, 0.01, 0.42) – (0.76, 1.0, 1.0)
- 기준점: 놓은 칸. 놓기: 누른 면에 따라 mount 가 벽·천장·바닥으로 정해진다
- 방향: north, east, south, west
- 상태 속성: `facing` = north | east | south | west (기본 north); `mount` = wall | ceiling (기본 wall); `color` = red | blue | gold | green | pink (기본 red)
- 블록 엔티티: 없음
- 명령 예:

  ```
  /setblock ~ ~ ~ newyearcountdown:norigae_knot[facing=north,mount=wall,color=red]
  ```
- 연결: 없음
- 충돌: 없음. 밝기: 0


## 야외

### 야외 원형 화로 — `newyearcountdown:fire_pit`

- 크기: 블록 1칸, 모델 범위 (0.16, 0.0, 0.01) – (0.84, 0.78, 0.84)
- 기준점: 놓은 칸. 놓기: 앞면이 놓는 사람을 본다
- 방향: 없음
- 상태 속성: `lit` = true | false (기본 true)
- 블록 엔티티: 없음
- 명령 예:

  ```
  /setblock ~ ~ ~ newyearcountdown:fire_pit[lit=true]
  ```
- 연결: 없음
- 충돌: 모양대로. 밝기: lit=true 일 때 15, 아니면 0

### 장작더미 — `newyearcountdown:firewood_stack`

- 크기: 블록 1칸, 모델 범위 (0.02, 0.0, 0.12) – (0.98, 0.93, 0.88)
- 기준점: 놓은 칸. 놓기: 앞면이 놓는 사람을 본다
- 방향: north, east, south, west
- 상태 속성: `facing` = north | east | south | west (기본 north); `snowy` = true | false (기본 false)
- 블록 엔티티: 없음
- 명령 예:

  ```
  /setblock ~ ~ ~ newyearcountdown:firewood_stack[facing=north,snowy=false]
  ```
- 연결: 없음
- 충돌: 모양대로. 밝기: 0

### 통나무 벤치 — `newyearcountdown:log_bench`

- 크기: 블록 1칸, 모델 범위 (-0.0, 0.0, 0.26) – (1.0, 0.55, 0.74)
- 기준점: 놓은 칸. 놓기: 앞면이 놓는 사람을 본다
- 방향: north, east, south, west
- 상태 속성: `facing` = north | east | south | west (기본 north); `snowy` = true | false (기본 false)
- 블록 엔티티: 없음
- 명령 예:

  ```
  /setblock ~ ~ ~ newyearcountdown:log_bench[facing=north,snowy=false]
  ```
- 연결: 좌우로 이어진다.
- 충돌: 모양대로. 밝기: 0
- 앉는 자리 1곳 (우클릭)

### 야외 벤치 — `newyearcountdown:park_bench`

- 크기: 블록 1칸, 모델 범위 (0.0, 0.0, 0.14) – (1.0, 1.05, 0.83)
- 기준점: 놓은 칸. 놓기: 앞면이 놓는 사람을 본다
- 방향: north, east, south, west
- 상태 속성: `facing` = north | east | south | west (기본 north); `snowy` = true | false (기본 true)
- 블록 엔티티: 없음
- 명령 예:

  ```
  /setblock ~ ~ ~ newyearcountdown:park_bench[facing=north,snowy=true]
  ```
- 연결: 좌우로 이어진다.
- 충돌: 모양대로. 밝기: 0
- 앉는 자리 1곳 (우클릭)

### 빈티지 가로등 — `newyearcountdown:street_lamp`

- 크기: 블록 3칸 (part 자리 0:(0,0,0), 1:(0,1,0), 2:(0,2,0)), 모델 범위 (-0.12, 0.0, 0.2) – (1.12, 3.71, 0.8)
- 기준점: 기준 칸(part=0). 놓기: 앞면이 놓는 사람을 본다
- 방향: north, east, south, west
- 상태 속성: `facing` = north | east | south | west (기본 north); `style` = single | double (기본 single); `snowy` = true | false (기본 true); `part` = 0 | 1 | 2 (기본 0)
- 블록 엔티티: 없음
- 명령 예:

  ```
  /setblock ~ ~ ~ newyearcountdown:street_lamp[facing=north,style=single,snowy=true,part=0]
  /setblock ~ ~1 ~ newyearcountdown:street_lamp[facing=north,style=single,snowy=true,part=1]
  /setblock ~ ~2 ~ newyearcountdown:street_lamp[facing=north,style=single,snowy=true,part=2]
  ```
- 연결: 없음
- 충돌: 모양대로. 밝기: part=2 일 때 15, 아니면 0
- 주의: 세로 3칸 구조물이고 등갓은 그 위로 0.7칸 더 올라간다 (위 칸은 비워 둘 것). 빛은 맨 위 칸(part=2)에서 나온다.

### 겨울 야외 난로 — `newyearcountdown:patio_heater`

- 크기: 블록 2칸 (part 자리 0:(0,0,0), 1:(0,1,0)), 모델 범위 (0.09, 0.0, 0.09) – (0.91, 1.81, 0.91)
- 기준점: 기준 칸(part=0). 놓기: 앞면이 놓는 사람을 본다
- 방향: 없음
- 상태 속성: `lit` = true | false (기본 true); `part` = 0 | 1 (기본 0)
- 블록 엔티티: 없음
- 명령 예:

  ```
  /setblock ~ ~ ~ newyearcountdown:patio_heater[lit=true,part=0]
  /setblock ~ ~1 ~ newyearcountdown:patio_heater[lit=true,part=1]
  ```
- 연결: 없음
- 충돌: 모양대로. 밝기: lit=true 일 때 12, 아니면 0
- 주의: 세로 2칸 구조물.

### A형 입간판 — `newyearcountdown:aframe_sign`

- 크기: 블록 1칸, 모델 범위 (0.06, 0.0, 0.12) – (0.94, 1.0, 0.88) + 설정에 따른 모양
- 기준점: 놓은 칸. 놓기: 앞면이 놓는 사람을 본다
- 방향: north, east, south, west
- 상태 속성: `facing` = north | east | south | west (기본 north)
- 블록 엔티티: `newyearcountdown:decor`

  | 키 | 종류 | 기본값 | 허용값 |
  |---|---|---|---|
  | `Text` | string | `"오늘의 메뉴\n뱅쇼 · 핫초코\n군밤 · 어묵"` | 최대 80자, 줄바꿈 \n |
  | `Color` | color | `"#f4ead2"` | #rrggbb |

- NBT 예: `{Text:"오늘의 메뉴\n뱅쇼"}`
- 명령 예:

  ```
  /setblock ~ ~ ~ newyearcountdown:aframe_sign[facing=north]{Text:"오늘의 메뉴\n뱅쇼"}
  ```
- 연결: 없음
- 충돌: 모양대로. 밝기: 0
- 큰 구조물: 한 칸만 놓으면 된다. 큰 모양은 설정(NBT)대로 그 칸 둘레에 그려진다.

### 목제 이정표 — `newyearcountdown:signpost`

- 크기: 블록 1칸, 모델 범위 (0.31, 0.0, 0.31) – (0.69, 1.0, 0.69) + 설정에 따른 모양
- 기준점: 놓은 칸. 놓기: 앞면이 놓는 사람을 본다
- 방향: north, east, south, west
- 상태 속성: `facing` = north | east | south | west (기본 north)
- 블록 엔티티: `newyearcountdown:decor`

  | 키 | 종류 | 기본값 | 허용값 |
  |---|---|---|---|
  | `Text1` | string | `"카지노"` | 최대 16자, 줄바꿈 \n |
  | `Dir1` | enum | `"right"` | right / left / front / back |
  | `Text2` | string | `"보신각"` | 최대 16자, 줄바꿈 \n |
  | `Dir2` | enum | `"left"` | right / left / front / back |
  | `Text3` | string | `"아이스링크"` | 최대 16자, 줄바꿈 \n |
  | `Dir3` | enum | `"right"` | right / left / front / back |
  | `Text4` | string | `""` | 최대 16자, 줄바꿈 \n |
  | `Dir4` | enum | `"left"` | right / left / front / back |
  | `Color` | color | `"#f4ead2"` | #rrggbb |

- NBT 예: `{Text1:"카지노",Dir1:"right"}`
- 명령 예:

  ```
  /setblock ~ ~ ~ newyearcountdown:signpost[facing=north]{Text1:"카지노",Dir1:"right"}
  ```
- 연결: 없음
- 충돌: 모양대로. 밝기: 0
- 큰 구조물: 한 칸만 놓으면 된다. 큰 모양은 설정(NBT)대로 그 칸 둘레에 그려진다.
- 주의: 블록은 맨 아래 한 칸이고 팻말은 위로 2.4칸까지 그려진다 (위 칸은 비워 둘 것). left/right 는 이정표를 마주 볼 때 기준.

### 상점 차양 — `newyearcountdown:stall_awning`

- 크기: 블록 1칸, 모델 범위 (0.0, 0.28, 0.01) – (1.0, 0.94, 1.06)
- 기준점: 놓은 칸. 놓기: 누른 벽에 붙고 앞면이 벽 바깥을 본다
- 방향: north, east, south, west
- 상태 속성: `facing` = north | east | south | west (기본 north); `color` = red | green | navy (기본 red); `snowy` = true | false (기본 true)
- 블록 엔티티: 없음
- 명령 예:

  ```
  /setblock ~ ~ ~ newyearcountdown:stall_awning[facing=north,color=red,snowy=true]
  ```
- 연결: 좌우로 이어지면 사이 지지대가 사라진다.
- 충돌: 없음. 밝기: 0

### 소형 상점 — `newyearcountdown:market_stall`

- 크기: 블록 9칸 (part 자리 0:(0,0,0), 1:(1,0,0), 2:(-1,0,0), 3:(0,1,0), 4:(1,1,0), 5:(-1,1,0), 6:(0,2,0), 7:(1,2,0), 8:(-1,2,0)), 모델 범위 (-1.0, -0.0, -0.36) – (2.0, 2.88, 1.05)
- 기준점: 기준 칸(part=0). 놓기: 앞면이 놓는 사람을 본다
- 방향: north, east, south, west
- 상태 속성: `facing` = north | east | south | west (기본 north); `goods` = chestnut | cocoa | ornament | empty (기본 chestnut); `part` = 0–8 (기본 0)
- 블록 엔티티: 없음
- 명령 예:

  ```
  /setblock ~ ~ ~ newyearcountdown:market_stall[facing=north,goods=chestnut,part=0]
  /setblock ~1 ~ ~ newyearcountdown:market_stall[facing=north,goods=chestnut,part=1]
  /setblock ~-1 ~ ~ newyearcountdown:market_stall[facing=north,goods=chestnut,part=2]
  /setblock ~ ~1 ~ newyearcountdown:market_stall[facing=north,goods=chestnut,part=3]
  /setblock ~1 ~1 ~ newyearcountdown:market_stall[facing=north,goods=chestnut,part=4]
  /setblock ~-1 ~1 ~ newyearcountdown:market_stall[facing=north,goods=chestnut,part=5]
  /setblock ~ ~2 ~ newyearcountdown:market_stall[facing=north,goods=chestnut,part=6]
  /setblock ~1 ~2 ~ newyearcountdown:market_stall[facing=north,goods=chestnut,part=7]
  /setblock ~-1 ~2 ~ newyearcountdown:market_stall[facing=north,goods=chestnut,part=8]
  ```
- 연결: 없음
- 충돌: 모양대로. 밝기: part=6·7·8 일 때 11, 아니면 0
- 주의: 3×3칸 구조물. 지붕이 앞으로 반 칸 나온다.

### 야외 식탁 — `newyearcountdown:picnic_table`

- 크기: 블록 4칸 (part 자리 0:(0,0,0), 1:(1,0,0), 2:(0,0,1), 3:(1,0,1)), 모델 범위 (0.0, 0.0, 0.0) – (2.0, 0.93, 1.99)
- 기준점: 기준 칸(part=0). 놓기: 앞면이 놓는 사람을 본다
- 방향: north, east, south, west
- 상태 속성: `facing` = north | east | south | west (기본 north); `snowy` = true | false (기본 false); `part` = 0 | 1 | 2 | 3 (기본 0)
- 블록 엔티티: 없음
- 명령 예:

  ```
  /setblock ~ ~ ~ newyearcountdown:picnic_table[facing=north,snowy=false,part=0]
  /setblock ~1 ~ ~ newyearcountdown:picnic_table[facing=north,snowy=false,part=1]
  /setblock ~ ~ ~1 newyearcountdown:picnic_table[facing=north,snowy=false,part=2]
  /setblock ~1 ~ ~1 newyearcountdown:picnic_table[facing=north,snowy=false,part=3]
  ```
- 연결: 없음
- 충돌: 모양대로. 밝기: 0
- 앉는 자리 4곳 (우클릭)
- 주의: 2×2칸 구조물. 자리는 앞줄(part 0·1)과 뒷줄(part 2·3)에 하나씩.

### 눈 덮인 덤불 — `newyearcountdown:snowy_bush`

- 크기: 블록 1칸, 모델 범위 (0.0, 0.0, 0.0) – (1.0, 1.19, 1.0)
- 기준점: 놓은 칸. 놓기: 앞면이 놓는 사람을 본다
- 방향: 없음
- 상태 속성: `kind` = round | holly | hedge | cone (기본 round)
- 블록 엔티티: 없음
- 명령 예:

  ```
  /setblock ~ ~ ~ newyearcountdown:snowy_bush[kind=round]
  ```
- 연결: 없음
- 충돌: 모양대로. 밝기: 0

## 설빛항 2027 추천 크기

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

