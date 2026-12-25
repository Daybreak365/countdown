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
| 유럽 건축 | 외벽 장식 몰딩 | `newyearcountdown:facade_moulding` |
| 유럽 건축 | 유럽식 경사지붕 | `newyearcountdown:sloped_roof` |
| 유럽 건축 | 고전 기둥 | `newyearcountdown:classical_column` |
| 유럽 건축 | 발코니·계단 난간 | `newyearcountdown:balcony_railing` |
| 카지노 | 대계단 | `newyearcountdown:grand_stair` |
| 카지노 | 회랑 앞면 마감 | `newyearcountdown:gallery_fascia` |
| 카지노 | 회랑 하부 받침 | `newyearcountdown:gallery_bracket` |
| 유럽 건축 | 대형 아날로그 시계판 | `newyearcountdown:tower_clock` |
| 유럽 건축 | 아치형 창문 | `newyearcountdown:arched_window` |
| 유럽 건축 | 아치형 문틀 | `newyearcountdown:arched_doorway` |
| 유럽 건축 | 지붕 첨탑 장식 | `newyearcountdown:roof_spire` |
| 크리스마스·새해 | 대형 트리 별 | `newyearcountdown:tree_topper` |
| 크리스마스·새해 | 커튼 LED | `newyearcountdown:curtain_lights` |
| 크리스마스·새해 | 대형 눈꽃 조명 | `newyearcountdown:snowflake_light` |
| 크리스마스·새해 | 대형 리본 | `newyearcountdown:giant_bow` |
| 야외 | 겨울 분수 | `newyearcountdown:fountain` |
| 야외 | 회전 서치라이트 | `newyearcountdown:searchlight` |
| 카지노 | 장식 거울 | `newyearcountdown:mirror` |
| 카지노 | 장식 조각상 | `newyearcountdown:decorative_statue` |
| 카지노 | 카지노 순위 전광판 | `newyearcountdown:casino_leaderboard` |
| 카지노 | 발코니 벨벳 드레이프 | `newyearcountdown:balcony_swag` |
| 카지노 | 고급 천장 패널 | `newyearcountdown:ceiling_panel` |
| 카지노 | 조명 유리 천장 | `newyearcountdown:luminous_skylight` |
| 카지노 | 카드 슈 장식 | `newyearcountdown:card_shoe` |
| 카지노 | 신문지 자리 | `newyearcountdown:newspaper_seat` |
| 크리스마스·새해 | 고드름 | `newyearcountdown:icicles` |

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
  | `Group` | string | `""` | 최대 24자, 줄바꿈 \n |
  | `Order` | int | `0` | 0–127 |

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
  | `Group` | string | `""` | 최대 24자, 줄바꿈 \n |
  | `Order` | int | `0` | 0–127 |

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
  | `Size` | int | `5` | 3–15 |
  | `Design` | enum | `"classic"` | classic / tiered / art_deco / modern / vintage / grand |
  | `Length` | int | `24` | 4–128 |
  | `Raise` | int | `0` | 0–16 |
  | `Color` | color | `"#ffd694"` | #rrggbb |
  | `Bright` | int | `80` | 0–100 |
  | `Mode` | enum | `"steady"` | steady / breathe / twinkle |
  | `Body` | int | `0` | 0–12 |
  | `Tiers` | int | `3` | 2–3 |
  | `SideChains` | bool | `1b` | 0b / 1b |
  | `Group` | string | `""` | 최대 24자, 줄바꿈 \n |
  | `Order` | int | `0` | 0–127 |

- NBT 예: `{Size:7,Design:"classic",Length:40}`
- 명령 예:

  ```
  /setblock ~ ~ ~ newyearcountdown:chandelier[light=15]{Size:7,Design:"classic",Length:40}
  ```
- 연결: 없음
- 충돌: 없음. 밝기: light 속성 값 그대로 (0–15)
- 큰 구조물: 한 칸만 놓으면 된다. 큰 모양은 설정(NBT)대로 그 칸 둘레에 그려진다.
- 주의: 천장 아래 한 칸에만 블록이 있고 모양은 그 칸을 중심으로 Size 칸 지름, Length(1/16 칸) 아래로 늘어진다. 천장이 반 블록 등으로 떠 있으면 Raise 로 받침을 올려 붙인다. 충돌 없음. 빛은 천장 쪽 기준 칸에서 나오므로 천장이 11~12칸이면 바닥은 어둡다: 바닥까지 밝히려면 벽등·바 무드등이나 minecraft:light 를 함께 쓸 것. 그랜드(Design=grand)는 지름 11·13·15 를 위한 2~3단 대형이다. Length 는 천장에서 장식 꼭대기까지의 사슬, Body 는 장식 몸통의 높이(칸, 0 = 지름에 맞춰 자동 = 지름의 약 0.55배)이고, 최하단은 천장에서 Length/16 + Body 칸 아래다. 다른 디자인은 Size 를 9 까지만 쓴다.
- 주의: `Length` 는 천장에서 맨 위 고리까지의 줄, `Body` 는 grand 디자인의 장식 높이(칸, 0 = 지름×0.55). 맨 아래 Y = 놓은 칸 Y + 1 − Length/16 − 장식 높이.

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
  | `Group` | string | `""` | 최대 24자, 줄바꿈 \n |
  | `Order` | int | `0` | 0–127 |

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
  | `Group` | string | `""` | 최대 24자, 줄바꿈 \n |
  | `Order` | int | `0` | 0–127 |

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


## 유럽 건축

### 외벽 장식 몰딩 — `newyearcountdown:facade_moulding`

- 크기: 블록 1칸, 모델 범위 (0.0, 0.0, 0.5) – (1.0, 1.0, 1.0)
- 기준점: 놓은 칸. 놓기: 누른 벽에 붙고 앞면이 벽 바깥을 본다
- 방향: north, east, south, west
- 상태 속성: `facing` = north | east | south | west (기본 north); `style` = band | cornice | sill | pilaster | casing (기본 cornice); `material` = limestone | sandstone | marble | walnut | brass | black_stone (기본 limestone); `depth` = 1 | 2 | 3 (기본 2); `lit` = true | false (기본 false)
- 블록 엔티티: 없음
- 명령 예:

  ```
  /setblock ~ ~ ~ newyearcountdown:facade_moulding[facing=north,style=cornice,material=limestone,depth=2,lit=false]
  ```
- 연결: 같은 material·depth·style 끼리 이어지고, 뒤나 앞 이웃이 옆을 보면 안쪽·바깥쪽 모서리가 된다. pilaster 는 위아래로 이어져 받침과 머리가 끝에만 생긴다.
- 충돌: 없음. 밝기: lit=true 일 때 9, 아니면 0

### 유럽식 경사지붕 — `newyearcountdown:sloped_roof`

- 크기: 블록 1칸, 모델 범위 (0.0, 0.0, 0.0) – (1.0, 1.0, 1.0)
- 기준점: 놓은 칸. 놓기: 앞면이 놓는 사람을 본다
- 방향: north, east, south, west
- 상태 속성: `facing` = north | east | south | west (기본 north); `piece` = slope | gable | ridge | flat (기본 slope); `pitch` = gentle_low | gentle_high | normal | steep_low | steep_high (기본 normal); `material` = red_tile | slate | gray_stone | copper | oxidized | green_metal | wood (기본 red_tile); `snow` = none | thin | thick | natural (기본 none)
- 블록 엔티티: 없음
- 명령 예:

  ```
  /setblock ~ ~ ~ newyearcountdown:sloped_roof[facing=north,piece=slope,pitch=normal,material=red_tile,snow=none]
  ```
- 연결: 이웃 slope 의 방향으로 외각·내각·끝단을 정하고, 옆이 끊기면 측면 삼각 마감이 생긴다. 완만(gentle_low→gentle_high, 두 칸에 한 칸)과 급경사(steep_low 위에 steep_high, 한 칸에 두 칸)는 낮은 조각과 높은 조각을 짝지어 놓는다. 두 비탈이 만나는 꼭대기는 piece=ridge.
- 충돌: 모양대로. 밝기: 0

### 고전 기둥 — `newyearcountdown:classical_column`

- 크기: 블록 1칸, 모델 범위 (0.12, 0.0, 0.12) – (0.88, 1.0, 0.88)
- 기준점: 놓은 칸. 놓기: 앞면이 놓는 사람을 본다
- 방향: 없음
- 상태 속성: `shape` = round | fluted | square (기본 fluted); `material` = marble | sandstone | limestone | black_stone | walnut (기본 marble); `gold` = true | false (기본 true); `piece` = auto | shaft | base | capital (기본 auto)
- 블록 엔티티: 없음
- 명령 예:

  ```
  /setblock ~ ~ ~ newyearcountdown:classical_column[shape=fluted,material=marble,gold=true,piece=auto]
  ```
- 연결: 위아래의 같은 블록과 한 기둥이 된다. piece=auto 면 받침은 맨 아래, 기둥머리는 맨 위에만 생긴다.
- 충돌: 모양대로. 밝기: 0

### 발코니·계단 난간 — `newyearcountdown:balcony_railing`

- 크기: 블록 1칸, 모델 범위 (0.0, 0.0, 0.03) – (1.0, 1.0, 0.22)
- 기준점: 놓은 칸. 놓기: 앞면이 놓는 사람을 본다
- 방향: north, east, south, west
- 상태 속성: `facing` = north | east | south | west (기본 north); `slope` = flat | up_left | up_right (기본 flat); `design` = iron | gold | stone | wood | brass_bars | deco | glass (기본 brass_bars); `snowy` = true | false (기본 false)
- 블록 엔티티: 없음
- 명령 예:

  ```
  /setblock ~ ~ ~ newyearcountdown:balcony_railing[facing=north,slope=flat,design=brass_bars,snowy=false]
  ```
- 연결: 앞면(facing)이 바깥. 좌우로 이어지고, 뒤 이웃이 옆을 보면 모서리, 끊긴 곳에는 끝 기둥. 비탈(slope)은 앞면을 등지고 섰을 때가 아니라 **안쪽에서 바깥을 볼 때** 오른손 쪽(facing 의 시계 방향)으로 오르면 up_left, 왼손 쪽으로 오르면 up_right. 비탈 난간은 오르는 다음 칸(한 칸 위)이나 같은 높이의 평평한 난간과 이어진다. 막는 높이는 발판에서 1.5칸.
- 충돌: 모양대로. 밝기: 0


## 카지노

### 대계단 — `newyearcountdown:grand_stair`

- 크기: 블록 1칸, 모델 범위 (0.0, 0.0, 0.0) – (1.0, 1.0, 1.0)
- 기준점: 놓은 칸. 놓기: 앞면이 놓는 사람을 본다
- 방향: north, east, south, west
- 상태 속성: `facing` = north | east | south | west (기본 north); `piece` = stair | landing (기본 stair); `material` = black_marble | ivory_marble | walnut (기본 black_marble); `runner` = none | burgundy | emerald | navy (기본 burgundy); `rods` = true | false (기본 true); `lit` = true | false (기본 false)
- 블록 엔티티: 없음
- 명령 예:

  ```
  /setblock ~ ~ ~ newyearcountdown:grand_stair[facing=north,piece=stair,material=black_marble,runner=burgundy,rods=true,lit=false]
  ```
- 연결: facing 은 낮은 쪽(내려다보는 쪽), 오르는 쪽은 그 반대. 좌우의 같은 높이·같은 방향 칸과 한 단이 되고, runner 가 같은 칸끼리 이어져 금색 테두리는 카펫 전체의 양끝에만 생긴다. 중간참(piece=landing)은 앞뒤 계단과 카펫이 이어진다.
- 충돌: 모양대로. 밝기: lit=true 일 때 6, 아니면 0

### 회랑 앞면 마감 — `newyearcountdown:gallery_fascia`

- 크기: 블록 1칸, 모델 범위 (0.0, 0.0, 0.75) – (1.0, 1.0, 1.0)
- 기준점: 놓은 칸. 놓기: 누른 벽에 붙고 앞면이 벽 바깥을 본다
- 방향: north, east, south, west
- 상태 속성: `facing` = north | east | south | west (기본 north); `material` = walnut | black_marble | burgundy (기본 walnut); `piece` = band | mount (기본 band); `lit` = true | false (기본 true)
- 블록 엔티티: 없음
- 명령 예:

  ```
  /setblock ~ ~ ~ newyearcountdown:gallery_fascia[facing=north,material=walnut,piece=band,lit=true]
  ```
- 연결: facing 은 빈 홀 쪽. 바닥의 잘린 면에 붙는 칸에 놓는다. 좌우로 이어지고 안쪽·바깥쪽 모서리를 이웃 방향으로 정하며 끝에는 마감이 생긴다.
- 충돌: 없음. 밝기: lit=true 일 때 9, 아니면 0

### 회랑 하부 받침 — `newyearcountdown:gallery_bracket`

- 크기: 블록 1칸, 모델 범위 (0.25, 0.0, 0.0) – (0.75, 1.0, 1.0)
- 기준점: 놓은 칸. 놓기: 누른 벽에 붙고 앞면이 벽 바깥을 본다
- 방향: north, east, south, west
- 상태 속성: `facing` = north | east | south | west (기본 north); `style` = scroll | deco (기본 scroll); `material` = marble | black_marble | walnut | brass (기본 walnut); `reach` = 1 | 2 | 3 (기본 2); `drop` = 1 | 2 | 3 (기본 2); `gold` = true | false (기본 true)
- 블록 엔티티: 없음
- 명령 예:

  ```
  /setblock ~ ~ ~ newyearcountdown:gallery_bracket[facing=north,style=scroll,material=walnut,reach=2,drop=2,gold=true]
  ```
- 연결: 놓은 칸이 맨 위 안쪽. 앞으로 reach, 아래로 drop 칸 뻗어 그려진다 (충돌 없음).
- 충돌: 없음. 밝기: 0


## 유럽 건축

### 대형 아날로그 시계판 — `newyearcountdown:tower_clock`

- 크기: 블록 1칸, 모델 범위 (0.06, 0.06, 0.88) – (0.94, 0.94, 1.0) + 설정에 따른 모양
- 실제 그려지는 범위: 앞면을 마주 볼 때 오른쪽 0.5-Size/2 ~ 0.5+Size/2, 위 0.5-Size/2 ~ 0.5+Size/2, 앞 0 ~ Depth/16+0.05+Size*0.02 (NBT 키로 쓴 식, 칸)
- 기준점: 놓은 칸. 놓기: 누른 벽에 붙고 앞면이 벽 바깥을 본다
- 방향: north, east, south, west
- 상태 속성: `facing` = north | east | south | west (기본 north); `light` = 0–15 (기본 12)
- 블록 엔티티: `newyearcountdown:decor`

  | 키 | 종류 | 기본값 | 허용값 |
  |---|---|---|---|
  | `Size` | int | `11` | 3–15 |
  | `Style` | enum | `"classic"` | classic / arabic / modern_dial / astro |
  | `Frame` | enum | `"brass"` | brass / gold / copper / oxidized / black / silver |
  | `Rings` | int | `3` | 1–3 |
  | `Depth` | int | `8` | 2–24 |
  | `FaceColor` | color | `"#f4ead2"` | #rrggbb |
  | `NumeralColor` | color | `"#2a2018"` | #rrggbb |
  | `TickColor` | color | `"#4a3a24"` | #rrggbb |
  | `HandColor` | color | `"#1c1814"` | #rrggbb |
  | `SecondColor` | color | `"#b3202c"` | #rrggbb |
  | `Backlight` | int | `70` | 0–100 |
  | `BackColor` | color | `"#ffdf9e"` | #rrggbb |
  | `Second` | bool | `1b` | 0b / 1b |
  | `Smooth` | bool | `0b` | 0b / 1b |
  | `Event` | bool | `1b` | 0b / 1b |
  | `Group` | string | `""` | 최대 24자, 줄바꿈 \n |
  | `Order` | int | `0` | 0–127 |

- NBT 예: `{Size:11,Style:"classic",Frame:"brass",Rings:3,Backlight:80,Event:1b,Group:"시계탑"}`
- 명령 예:

  ```
  /setblock ~ ~ ~ newyearcountdown:tower_clock[facing=north,light=12]{Size:11,Style:"classic",Frame:"brass",Rings:3,Backlight:80,Event:1b,Group:"시계탑"}
  ```
- 연결: 없음
- 충돌: 없음. 밝기: light 속성 값 그대로 (0–15)
- 큰 구조물: 한 칸만 놓으면 된다. 큰 모양은 설정(NBT)대로 그 칸 둘레에 그려진다.
- 주의: 시각은 클라이언트가 카운트다운의 now()·zone()·targetMs() 로 계산하므로 저장하거나 전송하지 않는다. 지름 11 이면 13칸 폭 벽에서 좌우로 한 칸씩 남는다. 짝수 지름은 칸 가운데에 걸친다.

### 아치형 창문 — `newyearcountdown:arched_window`

- 크기: 블록 1칸, 모델 범위 (0.0, 0.0, 0.38) – (1.0, 1.0, 0.62) + 설정에 따른 모양
- 실제 그려지는 범위: 앞면을 마주 볼 때 오른쪽 -floor((Width*Count-1)/2)-0.2 ~ -floor((Width*Count-1)/2)+Width*Count+0.2, 위 -0.15*Sill ~ Height+0.05+0.25*Hood, 앞 0.3 ~ 0.95 (NBT 키로 쓴 식, 칸)
- 기준점: 놓은 칸. 놓기: 앞면이 놓는 사람을 본다
- 방향: north, east, south, west
- 상태 속성: `facing` = north | east | south | west (기본 north); `piece` = main | fill (기본 main); `light` = 0–15 (기본 0)
- 블록 엔티티: `newyearcountdown:decor`

  | 키 | 종류 | 기본값 | 허용값 |
  |---|---|---|---|
  | `Width` | int | `3` | 1–9 |
  | `Height` | int | `5` | 1–12 |
  | `Arch` | enum | `"round"` | round / gothic / segmental |
  | `Frame` | enum | `"walnut"` | walnut / limestone / marble / brass / black |
  | `Glass` | enum | `"clear"` | clear / frosted / amber / blue / red / green / stained |
  | `Lattice` | enum | `"grid"` | none / cross / grid / diamond |
  | `Count` | int | `1` | 1–7 |
  | `Sill` | bool | `1b` | 0b / 1b |
  | `Hood` | bool | `1b` | 0b / 1b |
  | `Glow` | int | `0` | 0–100 |
  | `GlowColor` | color | `"#ffd694"` | #rrggbb |
  | `Group` | string | `""` | 최대 24자, 줄바꿈 \n |
  | `Order` | int | `0` | 0–127 |

- NBT 예: `{Width:3,Height:6,Arch:"gothic",Glass:"stained",Count:3}`
- 명령 예:

  ```
  /setblock ~ ~ ~ newyearcountdown:arched_window[facing=north,piece=main,light=0]{Width:3,Height:6,Arch:"gothic",Glass:"stained",Count:3}
  ```
- 연결: 본체(piece=main) 한 칸이 전부 그리고, 나머지 칸은 부딪히기만 하는 piece=fill 로 저절로 채워진다. 여러 창은 Count.
- 충돌: 모양대로. 밝기: light 속성 값 그대로 (0–15)
- 큰 구조물: 한 칸만 놓으면 된다. 큰 모양은 설정(NBT)대로 그 칸 둘레에 그려진다.
- 주의: Width×Height 칸의 빈자리에 piece=fill 칸이 저절로 놓여 통과를 막는다 (보이지 않고 블록 엔티티 없음). 크기를 줄이거나 창을 없애면 함께 사라진다. 짝수 폭은 오른쪽(마주 볼 때)으로 반 칸 치우친다.

### 아치형 문틀 — `newyearcountdown:arched_doorway`

- 크기: 블록 1칸, 모델 범위 (0.0, 0.0, 0.25) – (1.0, 0.06, 0.75) + 설정에 따른 모양
- 실제 그려지는 범위: 앞면을 마주 볼 때 오른쪽 -floor((Width-1)/2)-Band/16-0.12 ~ -floor((Width-1)/2)+Width+Band/16+0.12, 위 0 ~ Height+Band/16+0.3, 앞 0.5-Depth/2-0.12 ~ 0.5+Depth/2+0.2 (NBT 키로 쓴 식, 칸)
- 기준점: 놓은 칸. 놓기: 앞면이 놓는 사람을 본다
- 방향: north, east, south, west
- 상태 속성: `facing` = north | east | south | west (기본 north); `light` = 0–15 (기본 0)
- 블록 엔티티: `newyearcountdown:decor`

  | 키 | 종류 | 기본값 | 허용값 |
  |---|---|---|---|
  | `Width` | int | `5` | 3–11 |
  | `Height` | int | `6` | 3–14 |
  | `Arch` | enum | `"round"` | round / gothic / lintel |
  | `Material` | enum | `"limestone"` | limestone / marble / brick / walnut / black_stone |
  | `Depth` | int | `1` | 1–3 |
  | `Band` | int | `14` | 6–24 |
  | `Keystone` | bool | `1b` | 0b / 1b |
  | `Gold` | bool | `1b` | 0b / 1b |
  | `Lit` | bool | `0b` | 0b / 1b |
  | `GlowColor` | color | `"#ffd694"` | #rrggbb |
  | `Group` | string | `""` | 최대 24자, 줄바꿈 \n |
  | `Order` | int | `0` | 0–127 |

- NBT 예: `{Width:7,Height:8,Arch:"round",Material:"limestone",Gold:1b,Lit:1b}`
- 명령 예:

  ```
  /setblock ~ ~ ~ newyearcountdown:arched_doorway[facing=north,light=0]{Width:7,Height:8,Arch:"round",Material:"limestone",Gold:1b,Lit:1b}
  ```
- 연결: 한 칸이 전부 그린다. 통로는 비어 있어 그대로 지나간다. 기준 칸은 문턱 가운데.
- 충돌: 없음. 밝기: light 속성 값 그대로 (0–15)
- 큰 구조물: 한 칸만 놓으면 된다. 큰 모양은 설정(NBT)대로 그 칸 둘레에 그려진다.
- 주의: Width×Height 는 비워 둔 통로의 크기이고 문틀은 그 바깥 벽면에 그려진다. 통로 안에는 충돌이 없다. Depth 는 벽 두께(칸), Band 는 틀의 폭(1/16칸).

### 지붕 첨탑 장식 — `newyearcountdown:roof_spire`

- 크기: 블록 1칸, 모델 범위 (0.31, 0.0, 0.31) – (0.69, 1.0, 0.69) + 설정에 따른 모양
- 실제 그려지는 범위: 앞면을 마주 볼 때 오른쪽 0.3-Thick*0.1 ~ 0.7+Thick*0.1, 위 0 ~ Height, 앞 0.3-Thick*0.1 ~ 0.7+Thick*0.1 (NBT 키로 쓴 식, 칸)
- 기준점: 놓은 칸. 놓기: 앞면이 놓는 사람을 본다
- 방향: north, east, south, west
- 상태 속성: `facing` = north | east | south | west (기본 north); `light` = 0–15 (기본 0)
- 블록 엔티티: `newyearcountdown:decor`

  | 키 | 종류 | 기본값 | 허용값 |
  |---|---|---|---|
  | `Style` | enum | `"spire"` | spire / orbs / spear / vane / star |
  | `Metal` | enum | `"gold"` | brass / gold / copper / oxidized / black / silver |
  | `Height` | int | `3` | 1–12 |
  | `Thick` | int | `3` | 1–5 |
  | `Turn` | int | `0` | 0–15 |
  | `Glow` | int | `0` | 0–100 |
  | `GlowColor` | color | `"#ffd694"` | #rrggbb |
  | `Group` | string | `""` | 최대 24자, 줄바꿈 \n |
  | `Order` | int | `0` | 0–127 |

- NBT 예: `{Style:"vane",Metal:"oxidized",Height:5}`
- 명령 예:

  ```
  /setblock ~ ~ ~ newyearcountdown:roof_spire[facing=north,light=0]{Style:"vane",Metal:"oxidized",Height:5}
  ```
- 연결: 없음
- 충돌: 없음. 밝기: light 속성 값 그대로 (0–15)
- 큰 구조물: 한 칸만 놓으면 된다. 큰 모양은 설정(NBT)대로 그 칸 둘레에 그려진다.
- 주의: 놓은 칸의 바닥에서 위로 Height 칸. 가늘어서 충돌이 없다.


## 크리스마스·새해

### 대형 트리 별 — `newyearcountdown:tree_topper`

- 크기: 블록 1칸, 모델 범위 (0.25, 0.0, 0.25) – (0.75, 1.0, 0.75) + 설정에 따른 모양
- 실제 그려지는 범위: 앞면을 마주 볼 때 오른쪽 0.5-Size/2 ~ 0.5+Size/2, 위 0 ~ Size, 앞 0.5-Size/2 ~ 0.5+Size/2 (NBT 키로 쓴 식, 칸)
- 기준점: 놓은 칸. 놓기: 앞면이 놓는 사람을 본다
- 방향: north, east, south, west
- 상태 속성: `facing` = north | east | south | west (기본 north); `light` = 0–15 (기본 14)
- 블록 엔티티: `newyearcountdown:decor`

  | 키 | 종류 | 기본값 | 허용값 |
  |---|---|---|---|
  | `Size` | int | `3` | 1–7 |
  | `Style` | enum | `"star5"` | star5 / star6 / star8 / bethlehem |
  | `Finish` | enum | `"gold"` | gold / silver / white / custom |
  | `Color` | color | `"#ffcf5a"` | #rrggbb |
  | `Turn` | int | `0` | 0–15 |
  | `Mode` | enum | `"breathe"` | steady / breathe / twinkle |
  | `Speed` | int | `2` | 1–7 |
  | `Bright` | int | `80` | 0–100 |
  | `Particles` | bool | `1b` | 0b / 1b |
  | `Group` | string | `""` | 최대 24자, 줄바꿈 \n |
  | `Order` | int | `0` | 0–127 |

- NBT 예: `{Size:3,Style:"star8",Particles:1b,Group:"광장"}`
- 명령 예:

  ```
  /setblock ~ ~ ~ newyearcountdown:tree_topper[facing=north,light=14]{Size:3,Style:"star8",Particles:1b,Group:"광장"}
  ```
- 연결: 없음
- 충돌: 없음. 밝기: light 속성 값 그대로 (0–15)
- 큰 구조물: 한 칸만 놓으면 된다. 큰 모양은 설정(NBT)대로 그 칸 둘레에 그려진다.
- 주의: 별의 아래 끝이 놓은 칸 바닥에 닿고 위로 Size 칸. Turn 은 22.5°씩.

### 커튼 LED — `newyearcountdown:curtain_lights`

- 크기: 블록 1칸, 모델 범위 (0.0, 0.69, 0.38) – (1.0, 1.0, 1.0) + 설정에 따른 모양
- 실제 그려지는 범위 (mount=wall): 앞면을 마주 볼 때 오른쪽 0.5-Width/2 ~ 0.5+Width/2, 위 0.9-Length ~ 1, 앞 0 ~ 0.25 (NBT 키로 쓴 식, 칸)
- 실제 그려지는 범위 (mount=ceiling): 앞면을 마주 볼 때 오른쪽 0.5-Width/2 ~ 0.5+Width/2, 위 0.9-Length ~ 1, 앞 0.4 ~ 0.6 (NBT 키로 쓴 식, 칸)
- 기준점: 놓은 칸. 놓기: 누른 면에 따라 mount 가 벽·천장·바닥으로 정해진다
- 방향: north, east, south, west
- 상태 속성: `facing` = north | east | south | west (기본 north); `mount` = ceiling | wall (기본 ceiling); `light` = 0–15 (기본 9)
- 블록 엔티티: `newyearcountdown:decor`

  | 키 | 종류 | 기본값 | 허용값 |
  |---|---|---|---|
  | `Width` | int | `5` | 1–16 |
  | `Length` | int | `4` | 1–14 |
  | `Spacing` | int | `8` | 4–32 |
  | `Irregular` | bool | `1b` | 0b / 1b |
  | `Wire` | enum | `"black"` | black / white / green / gold |
  | `Tint` | enum | `"warm"` | warm / gold / blue / rainbow / custom |
  | `Color` | color | `"#ffd694"` | #rrggbb |
  | `Mode` | enum | `"twinkle"` | steady / twinkle / flow / snowfall / wave |
  | `Speed` | int | `3` | 1–7 |
  | `Bright` | int | `70` | 0–100 |
  | `Group` | string | `""` | 최대 24자, 줄바꿈 \n |
  | `Order` | int | `0` | 0–127 |

- NBT 예: `{Width:8,Length:6,Tint:"gold",Mode:"flow",Group:"광장",Order:0}`
- 명령 예:

  ```
  /setblock ~ ~ ~ newyearcountdown:curtain_lights[facing=north,mount=ceiling,light=9]{Width:8,Length:6,Tint:"gold",Mode:"flow",Group:"광장",Order:0}
  ```
- 연결: Width 만큼 띄워 이어 달면 겹치지 않는다. 케이블은 폭의 양끝에서 만난다.
- 충돌: 없음. 밝기: light 속성 값 그대로 (0–15)
- 큰 구조물: 한 칸만 놓으면 된다. 큰 모양은 설정(NBT)대로 그 칸 둘레에 그려진다.
- 주의: 놓은 칸을 가운데로 가로 Width 칸, 아래로 Length 칸. 줄은 폭을 고르게 나눈 칸의 가운데에 달려 같은 간격의 이웃과 겹치지 않는다.

### 대형 눈꽃 조명 — `newyearcountdown:snowflake_light`

- 크기: 블록 1칸, 모델 범위 (0.06, 0.06, 0.38) – (0.94, 1.0, 1.0) + 설정에 따른 모양
- 실제 그려지는 범위 (mount=wall): 앞면을 마주 볼 때 오른쪽 0.5-Size/2 ~ 0.5+Size/2, 위 0.5-Size/2 ~ 0.5+Size/2, 앞 0 ~ 0.35 (NBT 키로 쓴 식, 칸)
- 실제 그려지는 범위 (mount=ceiling): 앞면을 마주 볼 때 오른쪽 0.5-Size/2 ~ 0.5+Size/2, 위 1-Drop/16-Size ~ 1, 앞 0.5-Size/2 ~ 0.5+Size/2 (NBT 키로 쓴 식, 칸)
- 기준점: 놓은 칸. 놓기: 누른 면에 따라 mount 가 벽·천장·바닥으로 정해진다
- 방향: north, east, south, west
- 상태 속성: `facing` = north | east | south | west (기본 north); `mount` = wall | ceiling (기본 wall); `light` = 0–15 (기본 12)
- 블록 엔티티: `newyearcountdown:decor`

  | 키 | 종류 | 기본값 | 허용값 |
  |---|---|---|---|
  | `Size` | int | `3` | 1–7 |
  | `Design` | enum | `"classic_flake"` | classic_flake / fern / crystal_flake / lace / arrow / bloom |
  | `Color` | color | `"#cfe8ff"` | #rrggbb |
  | `Mode` | enum | `"twinkle"` | steady / breathe / twinkle |
  | `Speed` | int | `2` | 1–7 |
  | `Spin` | int | `0` | 0–5 |
  | `Bright` | int | `70` | 0–100 |
  | `Drop` | int | `8` | 0–80 |
  | `Group` | string | `""` | 최대 24자, 줄바꿈 \n |
  | `Order` | int | `0` | 0–127 |

- NBT 예: `{Size:5,Design:"fern",Spin:2}`
- 명령 예:

  ```
  /setblock ~ ~ ~ newyearcountdown:snowflake_light[facing=north,mount=wall,light=12]{Size:5,Design:"fern",Spin:2}
  ```
- 연결: 없음
- 충돌: 없음. 밝기: light 속성 값 그대로 (0–15)
- 큰 구조물: 한 칸만 놓으면 된다. 큰 모양은 설정(NBT)대로 그 칸 둘레에 그려진다.

### 대형 리본 — `newyearcountdown:giant_bow`

- 크기: 블록 1칸, 모델 범위 (0.06, 0.06, 0.69) – (0.94, 0.94, 1.0) + 설정에 따른 모양
- 실제 그려지는 범위: 앞면을 마주 볼 때 오른쪽 0.5-Size*0.52 ~ 0.5+Size*0.52, 위 0.5-Size*0.68 ~ 0.5+Size*0.34, 앞 0 ~ 0.1+Size*0.2 (NBT 키로 쓴 식, 칸)
- 기준점: 놓은 칸. 놓기: 누른 벽에 붙고 앞면이 벽 바깥을 본다
- 방향: north, east, south, west
- 상태 속성: `facing` = north | east | south | west (기본 north)
- 블록 엔티티: `newyearcountdown:decor`

  | 키 | 종류 | 기본값 | 허용값 |
  |---|---|---|---|
  | `Size` | int | `3` | 1–7 |
  | `Hue` | enum | `"red"` | red / burgundy / green / gold / white |
  | `Fabric` | enum | `"satin"` | velvet / satin |
  | `Trim` | bool | `1b` | 0b / 1b |
  | `Bell` | bool | `1b` | 0b / 1b |

- NBT 예: `{Size:3,Hue:"burgundy",Bell:1b}`
- 명령 예:

  ```
  /setblock ~ ~ ~ newyearcountdown:giant_bow[facing=north]{Size:3,Hue:"burgundy",Bell:1b}
  ```
- 연결: 없음
- 충돌: 없음. 밝기: 0
- 큰 구조물: 한 칸만 놓으면 된다. 큰 모양은 설정(NBT)대로 그 칸 둘레에 그려진다.
- 주의: 매듭이 놓은 칸의 가운데. 고리는 좌우로 Size 칸, 늘어진 천은 아래로 Size 칸쯤.


## 야외

### 겨울 분수 — `newyearcountdown:fountain`

- 크기: 블록 1칸, 모델 범위 (0.0, 0.0, 0.0) – (1.0, 1.0, 1.0) + 설정에 따른 모양
- 실제 그려지는 범위: 앞면을 마주 볼 때 오른쪽 0.5-Size/2 ~ 0.5+Size/2, 위 0 ~ Jet+0.6, 앞 0.5-Size/2 ~ 0.5+Size/2 (NBT 키로 쓴 식, 칸)
- 기준점: 놓은 칸. 놓기: 앞면이 놓는 사람을 본다
- 방향: north, east, south, west
- 상태 속성: `facing` = north | east | south | west (기본 north); `piece` = main | fill (기본 main); `light` = 0–15 (기본 8)
- 블록 엔티티: `newyearcountdown:decor`

  | 키 | 종류 | 기본값 | 허용값 |
  |---|---|---|---|
  | `Style` | enum | `"round_basin"` | round_basin / two_tier / three_tier / vertical_jet / parabola |
  | `Size` | int | `7` | 3–11 |
  | `Jet` | int | `4` | 1–10 |
  | `Flow` | int | `3` | 0–5 |
  | `Material` | enum | `"marble"` | marble / limestone / brass |
  | `Frozen` | bool | `0b` | 0b / 1b |
  | `Glow` | int | `60` | 0–100 |
  | `GlowColor` | color | `"#9fd4ff"` | #rrggbb |
  | `Particles` | bool | `1b` | 0b / 1b |
  | `Group` | string | `""` | 최대 24자, 줄바꿈 \n |
  | `Order` | int | `0` | 0–127 |

- NBT 예: `{Style:"tier3",Size:7,Jet:4}`
- 명령 예:

  ```
  /setblock ~ ~ ~ newyearcountdown:fountain[facing=north,piece=main,light=8]{Style:"tier3",Size:7,Jet:4}
  ```
- 연결: 없음
- 충돌: 모양대로. 밝기: light 속성 값 그대로 (0–15)
- 큰 구조물: 한 칸만 놓으면 된다. 큰 모양은 설정(NBT)대로 그 칸 둘레에 그려진다.
- 주의: 지름 Size 칸의 둥근 수반이 놓은 칸 둘레의 빈칸에 piece=fill (높이 11/16) 로 채워진다. 물줄기는 모형이고 물 블록·흐름은 바꾸지 않는다.
- 주의: 주변 물 블록을 만들거나 바꾸지 않는다. 물줄기는 모델이고 물방울 입자는 분수마다 한 틱에 몇 개뿐이다.

### 회전 서치라이트 — `newyearcountdown:searchlight`

- 크기: 블록 1칸, 모델 범위 (0.12, 0.0, 0.12) – (0.88, 1.0, 0.88) + 설정에 따른 모양
- 실제 그려지는 범위: 앞면을 마주 볼 때 오른쪽 -0.1 ~ 1.1, 위 0 ~ 1.6, 앞 -0.1 ~ 1.1 (NBT 키로 쓴 식, 칸)
- 기준점: 놓은 칸. 놓기: 앞면이 놓는 사람을 본다
- 방향: north, east, south, west
- 상태 속성: `facing` = north | east | south | west (기본 north); `light` = 0–15 (기본 6)
- 블록 엔티티: `newyearcountdown:decor`

  | 키 | 종류 | 기본값 | 허용값 |
  |---|---|---|---|
  | `Yaw` | int | `0` | 0–359 |
  | `Tilt` | int | `60` | 0–90 |
  | `Motion` | enum | `"sweep"` | fixed / sweep / rotate / cross |
  | `Range` | int | `50` | 5–180 |
  | `Speed` | int | `2` | 1–7 |
  | `Phase` | int | `0` | 0–100 |
  | `Length` | int | `40` | 6–96 |
  | `Beam` | int | `6` | 2–20 |
  | `Color` | color | `"#fff2d0"` | #rrggbb |
  | `Bright` | int | `45` | 0–100 |
  | `Group` | string | `""` | 최대 24자, 줄바꿈 \n |
  | `Order` | int | `0` | 0–127 |

- NBT 예: `{Motion:"cross",Range:60,Phase:50,Length:48}`
- 명령 예:

  ```
  /setblock ~ ~ ~ newyearcountdown:searchlight[facing=north,light=6]{Motion:"cross",Range:60,Phase:50,Length:48}
  ```
- 연결: 없음
- 충돌: 모양대로. 밝기: light 속성 값 그대로 (0–15)
- 큰 구조물: 한 칸만 놓으면 된다. 큰 모양은 설정(NBT)대로 그 칸 둘레에 그려진다.
- 주의: Yaw 는 북쪽에서 시계 방향, Tilt 는 수평에서 위로. 빛줄기는 그림일 뿐 월드에 광원을 놓지 않는다.
- 주의: 광선은 모델이라 월드에 광원을 놓지 않는다. 천장이나 벽에 막히면 거기서 끊긴다 (화면에서 틱마다 다시 잰다). 불꽃놀이가 터지는 동안에는 어두워진다.


## 카지노

### 장식 거울 — `newyearcountdown:mirror`

- 크기: 블록 1칸, 모델 범위 (0.06, 0.06, 0.88) – (0.94, 0.94, 1.0) + 설정에 따른 모양
- 실제 그려지는 범위: 앞면을 마주 볼 때 오른쪽 0.5-Width/2 ~ 0.5+Width/2, 위 0.5-Height/2 ~ 0.5+Height/2, 앞 0 ~ 0.2 (NBT 키로 쓴 식, 칸)
- 기준점: 놓은 칸. 놓기: 누른 벽에 붙고 앞면이 벽 바깥을 본다
- 방향: north, east, south, west
- 상태 속성: `facing` = north | east | south | west (기본 north)
- 블록 엔티티: `newyearcountdown:decor`

  | 키 | 종류 | 기본값 | 허용값 |
  |---|---|---|---|
  | `Width` | int | `2` | 1–9 |
  | `Height` | int | `3` | 1–8 |
  | `Outline` | enum | `"rect"` | rect / oval / arch |
  | `Frame` | enum | `"gold"` | none / metal / gold / deco / black |
  | `Glass` | enum | `"silver"` | silver / smoke |
  | `Shine` | int | `60` | 0–100 |
  | `JoinLeft` | bool | `0b` | 0b / 1b |
  | `JoinRight` | bool | `0b` | 0b / 1b |

- NBT 예: `{Width:4,Height:4,JoinRight:1b}`
- 명령 예:

  ```
  /setblock ~ ~ ~ newyearcountdown:mirror[facing=north]{Width:4,Height:4,JoinRight:1b}
  ```
- 연결: Width 만큼 띄워 붙이고 맞닿는 쪽의 JoinLeft·JoinRight 를 1b 로 하면 틀이 사라지고 한 장이 된다. **실제 반사가 아니다**: 시점에 따라 움직이는 하늘빛·바닥빛·하이라이트를 흉내 낸 저비용 방식이라 사람과 블록은 비치지 않는다.
- 충돌: 없음. 밝기: 0
- 큰 구조물: 한 칸만 놓으면 된다. 큰 모양은 설정(NBT)대로 그 칸 둘레에 그려진다.
- 주의: 실제 장면을 비추지 않는다. 보는 방향에 따라 움직이는 하늘빛·바닥빛·사선 하이라이트를 셰이더로 흉내 내는 저비용 방식이다. 놓은 칸을 가운데로 Width×Height 칸.

### 장식 조각상 — `newyearcountdown:decorative_statue`

- 크기: 블록 1칸, 모델 범위 (0.06, 0.0, 0.06) – (0.94, 1.0, 0.94) + 설정에 따른 모양
- 기준점: 놓은 칸. 놓기: 앞면이 놓는 사람을 본다
- 방향: north, east, south, west
- 상태 속성: `facing` = north | east | south | west (기본 north); `turn` = 0 | 1 | 2 | 3 (기본 0); `piece` = main | fill | lamp (기본 main); `light` = 0–15 (기본 0); `flip` = true | false (기본 false)
- 블록 엔티티: `newyearcountdown:decor`

  | 키 | 종류 | 기본값 | 허용값 |
  |---|---|---|---|
  | `Kind` | enum | `"lion_sitting"` | lion_sitting / lion_standing / horse_rearing / eagle / goddess / victory / angel / deer / reindeer / dice / lion_shield / lady_lantern / harpist / golden_ram |
  | `Tall` | int | `4` | 1–20 |
  | `Material` | enum | `"gold"` | gold / silver / bronze / oxidized_bronze / white_marble / black_marble / limestone / ice |
  | `Accent` | enum | `"gold"` | same / gold / silver / black |
  | `Pedestal` | enum | `"low"` | none / low / high |
  | `Base` | enum | `"black_marble"` | black_marble / white_marble / limestone / walnut / brass |
  | `Glow` | int | `0` | 0–100 |
  | `GlowColor` | color | `"#ffd694"` | #rrggbb |
  | `Engraving` | string | `""` | 최대 12자, 줄바꿈 \n |
  | `LanternGlow` | int | `80` | 0–100 |
  | `LanternLight` | int | `12` | 0–15 |
  | `LanternColor` | color | `"#ffc46a"` | #rrggbb |
  | `Group` | string | `""` | 최대 24자, 줄바꿈 \n |
  | `Order` | int | `0` | 0–127 |

- NBT 예: `{Kind:"lion_sitting",Tall:6,Material:"gold",Pedestal:"high"}`
- 명령 예:

  ```
  /setblock ~ ~ ~ newyearcountdown:decorative_statue[facing=north,turn=0,piece=main,light=0,flip=false]{Kind:"lion_sitting",Tall:6,Material:"gold",Pedestal:"high"}
  ```
- 연결: 없음
- 충돌: 모양대로. 밝기: light 속성 값 그대로 (0–15)
- 큰 구조물: 한 칸만 놓으면 된다. 큰 모양은 설정(NBT)대로 그 칸 둘레에 그려진다.
- 주의: 방향 = facing + turn×22.5° (시계). flip=true 는 좌우 반전. Tall 은 받침을 뺀 조각의 높이(반 칸 단위). 처음 열 가지는 Tall 이 6 이상이면 가운데 기둥만, lion_shield·lady_lantern·harpist·golden_ram 은 크기·방향·반전에 맞춰 몸과 받침이 있는 칸에 piece=fill 이 놓인다. lady_lantern 의 등불 칸에는 부딪히지 않고 빛만 내는 piece=lamp 가 놓인다.
- 주의: 처음 열 가지는 Tall 이 6(3칸) 이상이면 가운데 기둥이, 새 네 가지(lion_shield·lady_lantern·harpist·golden_ram)는 크기·방향·반전에 맞춰 몸과 받침이 있는 칸이 piece=fill 로 저절로 채워진다. `lady_lantern` 의 등불 칸에는 piece=lamp(부딪히지 않음, light=LanternLight)가 놓인다. Glow 는 받침의 조명, LanternGlow·LanternColor 는 등불의 불빛이다. 보는 방향은 16가지: `facing`(북=0·동=1·남=2·서=3)×90° + `turn`(0–3)×22.5°, 시계 방향. 좌우 반전은 `flip`.

### 카지노 순위 전광판 — `newyearcountdown:casino_leaderboard`

- 크기: 블록 1칸, 모델 범위 (0.0, 0.0, 0.41) – (1.0, 1.0, 1.0) + 설정에 따른 모양
- 실제 그려지는 범위 (mount=wall): 앞면을 마주 볼 때 오른쪽 0.5-Width/2-min(max(min(Width,Height)*0.04,0.12),0.32) ~ 0.5+Width/2+min(max(min(Width,Height)*0.04,0.12),0.32), 위 0.5-Height/2-min(max(min(Width,Height)*0.04,0.12),0.32) ~ 0.5+Height/2+min(max(min(Width,Height)*0.04,0.12),0.32)+Crown*min(max(Width*0.12,0.4),1.5), 앞 0 ~ 0.42 (NBT 키로 쓴 식, 칸)
- 실제 그려지는 범위 (mount=ceiling): 앞면을 마주 볼 때 오른쪽 0.5-Width/2-min(max(min(Width,Height)*0.04,0.12),0.32) ~ 0.5+Width/2+min(max(min(Width,Height)*0.04,0.12),0.32), 위 1-Drop/16-Height-2*min(max(min(Width,Height)*0.04,0.12),0.32)-Crown*min(max(Width*0.12,0.4),1.5) ~ 1, 앞 0.25 ~ 0.75 (NBT 키로 쓴 식, 칸)
- 실제 그려지는 범위 (mount=floor): 앞면을 마주 볼 때 오른쪽 0.5-Width/2-min(max(min(Width,Height)*0.04,0.12),0.32) ~ 0.5+Width/2+min(max(min(Width,Height)*0.04,0.12),0.32), 위 0 ~ Drop/16+0.1+Height+2*min(max(min(Width,Height)*0.04,0.12),0.32)+Crown*min(max(Width*0.12,0.4),1.5), 앞 0.1 ~ 0.9 (NBT 키로 쓴 식, 칸)
- 기준점: 놓은 칸. 놓기: 누른 면에 따라 mount 가 벽·천장·바닥으로 정해진다
- 방향: north, east, south, west
- 상태 속성: `facing` = north | east | south | west (기본 north); `mount` = wall | ceiling | floor (기본 wall); `light` = 0–15 (기본 11)
- 블록 엔티티: `newyearcountdown:decor`

  | 키 | 종류 | 기본값 | 허용값 |
  |---|---|---|---|
  | `Width` | int | `9` | 3–20 |
  | `Height` | int | `7` | 3–16 |
  | `Rows` | int | `10` | 3–20 |
  | `Mode` | enum | `"net_profit"` | net_profit / biggest_win / total_wagered / total_rounds |
  | `Title` | string | `""` | 최대 24자, 줄바꿈 \n |
  | `Frame` | enum | `"gold"` | gold / brass / silver / black |
  | `Background` | enum | `"navy"` | black / navy / burgundy / walnut |
  | `Accent` | color | `"#ffd27a"` | #rrggbb |
  | `Bulbs` | bool | `1b` | 0b / 1b |
  | `Crown` | bool | `1b` | 0b / 1b |
  | `ShowHeads` | bool | `1b` | 0b / 1b |
  | `ShowChanges` | bool | `1b` | 0b / 1b |
  | `Animation` | bool | `1b` | 0b / 1b |
  | `Sound` | bool | `1b` | 0b / 1b |
  | `DoubleSided` | bool | `0b` | 0b / 1b |
  | `AutoCycle` | bool | `0b` | 0b / 1b |
  | `CycleSeconds` | int | `20` | 5–300 |
  | `Drop` | int | `0` | 0–80 |
  | `Group` | string | `""` | 최대 24자, 줄바꿈 \n |
  | `Order` | int | `0` | 0–127 |

- NBT 예: `{Width:9,Height:7,Rows:10,Mode:"net_profit"}`
- 명령 예:

  ```
  /setblock ~ ~ ~ newyearcountdown:casino_leaderboard[facing=north,mount=wall,light=11]{Width:9,Height:7,Rows:10,Mode:"net_profit"}
  ```
- 연결: 없음
- 충돌: 없음. 밝기: light 속성 값 그대로 (0–15)
- 큰 구조물: 한 칸만 놓으면 된다. 큰 모양은 설정(NBT)대로 그 칸 둘레에 그려진다.
- 주의: 순위는 서버의 카지노 정산 기록에서 읽고 블록에는 모양 설정만 저장한다. 한 판이라도 한 사람만 나오며 접속하지 않아도 남는다. 무료 칩·광물 교환·관리자 지급은 들어가지 않는다. 놓은 칸을 가운데로 Width×Height 칸이 판이고, 틀과 왕관 장식은 그 바깥에 붙는다.
- 주의: 순위 계산은 서버가 정산 기록이 바뀐 뒤 한 번만 하고, 256칸 안에 이 전광판이 있는 사람에게만 바뀐 때에 보낸다. 여러 개를 놓아도 같은 순위는 한 번만 받는다. `/casino top` 과 같은 집계다. `Title` 이 비어 있으면 순위 종류에 맞는 제목이 나온다. `Mode` 는 NBT 에 대문자로 적어도 된다.

### 발코니 벨벳 드레이프 — `newyearcountdown:balcony_swag`

- 크기: 블록 1칸, 모델 범위 (0.0, 0.5, 0.75) – (1.0, 1.0, 1.0) + 설정에 따른 모양
- 실제 그려지는 범위: 앞면을 마주 볼 때 오른쪽 0.5-Width/2-0.2 ~ 0.5+Width/2+0.2, 위 0.75-max(Sag/16+0.45,1.35) ~ 1, 앞 0 ~ 0.45 (NBT 키로 쓴 식, 칸)
- 기준점: 놓은 칸. 놓기: 누른 벽에 붙고 앞면이 벽 바깥을 본다
- 방향: north, east, south, west
- 상태 속성: `facing` = north | east | south | west (기본 north)
- 블록 엔티티: `newyearcountdown:decor`

  | 키 | 종류 | 기본값 | 허용값 |
  |---|---|---|---|
  | `Width` | int | `5` | 3–9 |
  | `Sag` | int | `14` | 4–48 |
  | `Hue` | enum | `"burgundy"` | burgundy / emerald / navy |
  | `Trim` | bool | `1b` | 0b / 1b |
  | `Fringe` | bool | `1b` | 0b / 1b |
  | `Bow` | bool | `1b` | 0b / 1b |
  | `EndLeft` | bool | `1b` | 0b / 1b |
  | `EndRight` | bool | `1b` | 0b / 1b |

- NBT 예: `{Width:5,Sag:10,EndRight:0b}`
- 명령 예:

  ```
  /setblock ~ ~ ~ newyearcountdown:balcony_swag[facing=north]{Width:5,Sag:10,EndRight:0b}
  ```
- 연결: Width 만큼 띄워 이어 단다. 이어지는 쪽의 End 를 0b 로 하면 매듭이 한 번만 생긴다. gallery_fascia 바로 아랫칸이 제자리다.
- 충돌: 없음. 밝기: 0
- 큰 구조물: 한 칸만 놓으면 된다. 큰 모양은 설정(NBT)대로 그 칸 둘레에 그려진다.
- 주의: 놓은 칸을 가운데로 가로 Width 칸, 윗변은 놓은 칸의 위 끝. 가운데가 Sag(1/16칸)만큼 처진다. 같은 방향·같은 높이의 드레이프가 끝을 맞대면 왼쪽 것이 매듭을 그린다.

### 고급 천장 패널 — `newyearcountdown:ceiling_panel`

- 크기: 블록 1칸, 모델 범위 (0.0, 0.75, 0.0) – (1.0, 1.0, 1.0)
- 기준점: 놓은 칸. 놓기: 앞면이 놓는 사람을 본다
- 방향: 없음
- 상태 속성: `design` = gold_lattice | black_deco | walnut_panel | burgundy_gold | ivory | coffered | geometric | rosette (기본 coffered); `lit` = true | false (기본 false)
- 블록 엔티티: 없음
- 명령 예:

  ```
  /setblock ~ ~ ~ newyearcountdown:ceiling_panel[design=coffered,lit=false]
  ```
- 연결: 수평으로 이어지고, 끊기는 쪽에 가장자리 틀이 생긴다. ceiling_moulding 과 맞닿으면 틀을 생략한다. 무늬는 월드 좌표로 이어진다.
- 충돌: 모양대로. 밝기: lit=true 일 때 10, 아니면 0

### 조명 유리 천장 — `newyearcountdown:luminous_skylight`

- 크기: 블록 1칸, 모델 범위 (0.0, 0.62, 0.0) – (1.0, 1.0, 1.0) + 설정에 따른 모양
- 실제 그려지는 범위 (piece=rosette): 앞면을 마주 볼 때 오른쪽 0.5-Width/2 ~ 0.5+Width/2, 위 0.4 ~ 1, 앞 0.5-Length/2 ~ 0.5+Length/2 (NBT 키로 쓴 식, 칸)
- 기준점: 놓은 칸. 놓기: 앞면이 놓는 사람을 본다
- 방향: north, east, south, west
- 상태 속성: `facing` = north | east | south | west (기본 north); `piece` = panel | beam | rosette (기본 panel); `glass` = clear | milk | champagne | deco (기본 champagne); `lit` = true | false (기본 true)
- 블록 엔티티: `newyearcountdown:decor`

  | 키 | 종류 | 기본값 | 허용값 |
  |---|---|---|---|
  | `Width` | int | `9` | 3–31 |
  | `Length` | int | `15` | 3–31 |
  | `Pattern` | enum | `"deco_fan"` | none / deco_fan / rays / rings |
  | `Metal` | enum | `"brass"` | brass / gold / black |

- NBT 예: `{}`
- 명령 예:

  ```
  /setblock ~ ~ ~ newyearcountdown:luminous_skylight[facing=north,piece=panel,glass=champagne,lit=true]{}
  ```
- 연결: 수평으로 이어지고 가장자리·모서리 틀은 끊기는 쪽에만 생긴다. piece=beam 은 불투명한 구조 보, piece=rosette 한 칸이 Width×Length 칸에 걸친 황동 무늬를 그리고 그 아래에 샹들리에를 단다.
- 충돌: 모양대로. 밝기: lit=true 일 때 13, 아니면 0
- 큰 구조물: 한 칸만 놓으면 된다. 큰 모양은 설정(NBT)대로 그 칸 둘레에 그려진다.
- 주의: lit=true 는 지붕 밑에서도 빛나는 백라이트형, false 는 실제 하늘이 비치는 채광형. 무늬(Pattern)는 piece=rosette 인 칸의 블록 엔티티 하나가 가로 Width × 세로 Length 칸에 그린다. 다른 칸에는 블록 엔티티가 없다.

### 카드 슈 장식 — `newyearcountdown:card_shoe`

- 크기: 블록 1칸, 모델 범위 (0.12, 0.0, 0.06) – (0.88, 1.0, 0.94)
- 기준점: 놓은 칸. 놓기: 앞면이 놓는 사람을 본다
- 방향: north, east, south, west
- 상태 속성: `facing` = north | east | south | west (기본 north); `body` = acrylic | wood (기본 acrylic); `back` = red | blue (기본 red); `fill` = 0 | 1 | 2 | 3 (기본 3); `stand` = true | false (기본 false)
- 블록 엔티티: 없음
- 명령 예:

  ```
  /setblock ~ ~ ~ newyearcountdown:card_shoe[facing=north,body=acrylic,back=red,fill=3,stand=false]
  ```
- 연결: 없음
- 충돌: 없음. 밝기: 0

### 신문지 자리 — `newyearcountdown:newspaper_seat`

- 크기: 블록 1칸, 모델 범위 (0.0, 0.0, 0.0) – (1.0, 0.09, 1.0)
- 기준점: 놓은 칸. 놓기: 앞면이 놓는 사람을 본다
- 방향: north, east, south, west
- 상태 속성: `facing` = north | east | south | west (기본 north); `litter` = true | false (기본 false)
- 블록 엔티티: 없음
- 명령 예:

  ```
  /setblock ~ ~ ~ newyearcountdown:newspaper_seat[facing=north,litter=false]
  ```
- 연결: 없음
- 충돌: 없음. 밝기: 0
- 앉는 자리 1곳 (우클릭)
- 주의: 바닥에 까는 신문지. 앉으면 힘없이 다리를 뻗고 늘어진 자세가 되고 본인에게 노래가 들린다(가까운 사람에게는 작게). litter=true 면 빈 병·빈 깡통·구긴 신문이 함께 놓인다. 가장자리가 칸 밖으로 조금 나간다.


## 크리스마스·새해

### 고드름 — `newyearcountdown:icicles`

- 크기: 블록 1칸, 모델 범위 (0.0, 0.38, 0.0) – (1.0, 1.0, 1.0)
- 기준점: 놓은 칸. 놓기: 앞면이 놓는 사람을 본다
- 방향: north, east, south, west
- 상태 속성: `facing` = north | east | south | west (기본 north); `spread` = edge | area (기본 edge); `size` = short | medium | long (기본 medium); `density` = 1 | 2 | 3 (기본 2); `ice` = clear | white | blue (기본 clear); `lit` = true | false (기본 false)
- 블록 엔티티: 없음
- 명령 예:

  ```
  /setblock ~ ~ ~ newyearcountdown:icicles[facing=north,spread=edge,size=medium,density=2,ice=clear,lit=false]
  ```
- 연결: 좌우로 이어진다. 길이와 자리는 좌표로 정해져 늘 같다. 떨어지거나 다치게 하지 않는다.
- 충돌: 없음. 밝기: lit=true 일 때 6, 아니면 0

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

## 카운트다운 조명 그룹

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

## 돌리기와 뒤집기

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

## 월드 파일을 직접 고칠 때

- 이어지는 모습은 화면에서 이웃을 보고 정하므로 이웃 갱신이 필요 없다. 상태만 맞게 적으면 된다.
- 블록 엔티티: `newyearcountdown:decor` 는 `{id, x, y, z}` 와 표의 키. 없는 키는 기본값이 된다. `luminous_skylight` 는 piece=rosette, `arched_window`·`fountain`·`decorative_statue` 는 piece=main 인 칸에만 있다.
- piece=fill 칸은 적지 않아도 청크가 불린 뒤 저절로 채워진다 (빈칸일 때만). 본체를 지우면 함께 지운다.
- 빛: `light` 속성이나 `lit` 을 바꾼 청크는 조명 자료를 지워 다시 계산하게 한다.
- 샹들리에 빛은 천장 칸에서 나온다. 18칸 높이의 홀 바닥에는 닿지 않으므로 탁자와 회랑에 벽등·바 조명이나 `minecraft:light` 를 둔다.

## 겨울 카지노 배치 가이드 (조각상 6점과 순위 전광판)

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


### 정문: 방패를 든 사자 한 쌍 (문 가운데에 서서)

```
/setblock ~-6 ~ ~ newyearcountdown:decorative_statue[facing=south,flip=false,light=8]{Kind:"lion_shield",Tall:10,Material:"white_marble",Accent:"gold",Pedestal:"high",Glow:35,GlowColor:"#ffd694",Order:0,Base:"black_marble",Group:"카지노"}
/setblock ~6 ~ ~ newyearcountdown:decorative_statue[facing=south,flip=true,light=8]{Kind:"lion_shield",Tall:10,Material:"white_marble",Accent:"gold",Pedestal:"high",Glow:35,GlowColor:"#ffd694",Order:0,Base:"black_marble",Group:"카지노"}
```

### 중앙 대계단: 등불을 든 여인 한 쌍 (첫 단 앞 가운데에 서서)

```
/setblock ~-8 ~ ~ newyearcountdown:decorative_statue[facing=south,flip=false,light=6]{Kind:"lady_lantern",Tall:13,Material:"white_marble",Accent:"gold",Pedestal:"high",Glow:20,GlowColor:"#ffd694",LanternGlow:80,LanternLight:13,LanternColor:"#ffc46a",Order:20,Base:"black_marble",Group:"카지노"}
/setblock ~8 ~ ~ newyearcountdown:decorative_statue[facing=south,flip=true,light=6]{Kind:"lady_lantern",Tall:13,Material:"white_marble",Accent:"gold",Pedestal:"high",Glow:20,GlowColor:"#ffd694",LanternGlow:80,LanternLight:13,LanternColor:"#ffc46a",Order:20,Base:"black_marble",Group:"카지노"}
```

### 대계단 뒤 벽: 순위 전광판 (벽 바로 앞, 판의 가운데가 될 칸에서)

```
/setblock ~ ~ ~ newyearcountdown:casino_leaderboard[facing=south,mount=wall,light=11]{Width:9,Height:7,Rows:10,Mode:"net_profit",Frame:"gold",Background:"navy",Accent:"#ffd27a",Bulbs:1b,Crown:1b,Group:"카지노",Order:30}
```

### 중앙 홀: 2027 황금 양 (받침이 놓일 가운데에 서서, 옆모습이 남쪽을 보게)

```
/setblock ~ ~ ~ newyearcountdown:decorative_statue[facing=east,flip=false,light=10]{Kind:"golden_ram",Tall:14,Material:"gold",Accent:"silver",Pedestal:"high",Glow:55,GlowColor:"#ffcf80",Engraving:"2027",Order:10,Base:"black_marble",Group:"카지노"}
```

### 2층 라운지: 하프 연주자 (소파나 피아노 옆, 옆모습이 남쪽을 보게)

```
/setblock ~ ~ ~ newyearcountdown:decorative_statue[facing=east,flip=false,light=7]{Kind:"harpist",Tall:9,Material:"white_marble",Accent:"gold",Pedestal:"low",Glow:20,GlowColor:"#ffd694",Order:15,Base:"black_marble",Group:"카지노"}
```

### 그 밖의 전광판: 천장에 매단 양면 (15초마다 순위를 넘김), 바닥에 세운 작은 안내판

```
/setblock ~ ~ ~ newyearcountdown:casino_leaderboard[facing=south,mount=ceiling,light=11]{Width:7,Height:5,Rows:5,DoubleSided:1b,Drop:16,AutoCycle:1b,CycleSeconds:15}
/setblock ~ ~ ~ newyearcountdown:casino_leaderboard[facing=south,mount=floor,light=11]{Width:5,Height:4,Rows:5,Mode:"biggest_win",Background:"burgundy",Drop:12}
```

## 조립 예시

모두 상대 좌표(`~`)라 서 있는 자리에 바로 놓인다. 시험 월드에서 먼저 해 볼 것.

### 지름 11 로마 시계 (13칸 폭 탑의 남쪽 면. 놓는 칸 = 시계 가운데)

```
/setblock ~ ~ ~ newyearcountdown:tower_clock[facing=south,light=12]{Size:11,Style:"classic",Frame:"brass",Rings:3,Backlight:80,BackColor:"#ffdf9e",Event:1b,Group:"시계탑"}
```

### 지름 15 천문시계

```
/setblock ~ ~ ~ newyearcountdown:tower_clock[facing=south,light=14]{Size:15,Style:"astro",Frame:"gold",FaceColor:"#17224a",NumeralColor:"#e8c36a",TickColor:"#e8c36a",HandColor:"#ffe7a8",Smooth:1b,Group:"시계탑"}
```

### 폭 7 아치 문 (두께 2, 금색 장식과 간접조명)

```
/setblock ~ ~ ~ newyearcountdown:arched_doorway[facing=south]{Width:7,Height:8,Arch:"round",Material:"limestone",Depth:2,Keystone:1b,Gold:1b,Lit:1b}
```

### 지붕 외각과 내각 (보통 경사. 외각은 두 방향이 바깥에서, 내각은 안에서 만난다)

```
/fill ~ ~ ~ ~4 ~ ~ newyearcountdown:sloped_roof[facing=south,piece=slope,pitch=normal,material=slate,snow=thin]
/fill ~5 ~ ~ ~5 ~ ~-4 newyearcountdown:sloped_roof[facing=east,piece=slope,pitch=normal,material=slate,snow=thin]
/fill ~ ~ ~-8 ~4 ~ ~-8 newyearcountdown:sloped_roof[facing=south,piece=slope,pitch=normal,material=slate]
/fill ~-1 ~ ~-7 ~-1 ~ ~-4 newyearcountdown:sloped_roof[facing=east,piece=slope,pitch=normal,material=slate]
```

### 트리 꼭대기 별

```
/setblock ~ ~ ~ newyearcountdown:tree_topper[facing=south]{Size:3,Style:"star8",Finish:"gold",Turn:0,Mode:"breathe",Particles:1b,Group:"광장",Order:20}
```

### 이어 단 커튼 조명 24칸 (폭 8 세 장, 순번대로 켜짐)

```
/setblock ~ ~ ~ newyearcountdown:curtain_lights[facing=south,mount=wall]{Width:8,Length:6,Mode:"flow",Tint:"warm",Group:"광장",Order:0}
/setblock ~8 ~ ~ newyearcountdown:curtain_lights[facing=south,mount=wall]{Width:8,Length:6,Mode:"flow",Tint:"warm",Group:"광장",Order:1}
/setblock ~16 ~ ~ newyearcountdown:curtain_lights[facing=south,mount=wall]{Width:8,Length:6,Mode:"flow",Tint:"warm",Group:"광장",Order:2}
```

### 방향과 크기를 정한 조각상 (금색 사자, 3칸, 남서쪽)

```
/setblock ~ ~ ~ newyearcountdown:decorative_statue[facing=south]{Kind:"lion_sitting",Tall:6,Material:"gold",Pedestal:"high",Base:"black_marble",Glow:40}
```

### 이은 거울 12×4칸

```
/setblock ~ ~ ~ newyearcountdown:mirror[facing=south]{Width:4,Height:4,Frame:"gold",JoinLeft:0b,JoinRight:1b}
/setblock ~4 ~ ~ newyearcountdown:mirror[facing=south]{Width:4,Height:4,Frame:"gold",JoinLeft:1b,JoinRight:1b}
/setblock ~8 ~ ~ newyearcountdown:mirror[facing=south]{Width:4,Height:4,Frame:"gold",JoinLeft:1b,JoinRight:0b}
```

### 천장 패널과 샹들리에

```
/fill ~-7 ~ ~-7 ~7 ~ ~7 newyearcountdown:ceiling_panel[design=coffered,lit=false]
/fill ~ ~ ~ ~ ~ ~ newyearcountdown:ceiling_panel[design=rosette,lit=true]
/setblock ~ ~-1 ~ newyearcountdown:chandelier[light=15]{Size:7,Design:"classic",Length:32}
```

### 층간 8칸, 보행 폭 5칸 대계단 (양옆 난간 한 칸씩, 동쪽으로 오름, 11칸) — `mod/examples/grand_casino/data/gala/function/stair.mcfunction`

```
/setblock ~ ~ ~ newyearcountdown:grand_stair[facing=west,piece=stair,runner=none,lit=true,rods=true]
/fill ~1 ~ ~ ~10 ~ ~6 minecraft:polished_blackstone
/fill ~ ~ ~1 ~ ~ ~5 newyearcountdown:grand_stair[facing=west,piece=stair,runner=burgundy,lit=true,rods=true]
/setblock ~ ~ ~6 newyearcountdown:grand_stair[facing=west,piece=stair,runner=none,lit=true,rods=true]
/setblock ~ ~1 ~ newyearcountdown:balcony_railing[facing=north,design=gold,slope=up_left]
/setblock ~1 ~1 ~ newyearcountdown:grand_stair[facing=west,piece=stair,runner=none,lit=true,rods=true]
/fill ~2 ~1 ~ ~10 ~1 ~6 minecraft:polished_blackstone
/fill ~1 ~1 ~1 ~1 ~1 ~5 newyearcountdown:grand_stair[facing=west,piece=stair,runner=burgundy,lit=true,rods=true]
/setblock ~ ~1 ~6 newyearcountdown:balcony_railing[facing=south,design=gold,slope=up_right]
/setblock ~1 ~1 ~6 newyearcountdown:grand_stair[facing=west,piece=stair,runner=none,lit=true,rods=true]
/setblock ~1 ~2 ~ newyearcountdown:balcony_railing[facing=north,design=gold,slope=up_left]
/setblock ~2 ~2 ~ newyearcountdown:grand_stair[facing=west,piece=stair,runner=none,lit=true,rods=true]
/fill ~3 ~2 ~ ~10 ~2 ~6 minecraft:polished_blackstone
/fill ~2 ~2 ~1 ~2 ~2 ~5 newyearcountdown:grand_stair[facing=west,piece=stair,runner=burgundy,lit=true,rods=true]
/setblock ~1 ~2 ~6 newyearcountdown:balcony_railing[facing=south,design=gold,slope=up_right]
/setblock ~2 ~2 ~6 newyearcountdown:grand_stair[facing=west,piece=stair,runner=none,lit=true,rods=true]
/setblock ~2 ~3 ~ newyearcountdown:balcony_railing[facing=north,design=gold,slope=up_left]
/setblock ~3 ~3 ~ newyearcountdown:grand_stair[facing=west,piece=stair,runner=none,lit=true,rods=true]
/fill ~4 ~3 ~ ~6 ~3 ~ newyearcountdown:grand_stair[facing=west,piece=landing,runner=none,lit=false,rods=true]
/fill ~7 ~3 ~ ~10 ~3 ~6 minecraft:polished_blackstone
/fill ~3 ~3 ~1 ~3 ~3 ~5 newyearcountdown:grand_stair[facing=west,piece=stair,runner=burgundy,lit=true,rods=true]
/fill ~4 ~3 ~1 ~6 ~3 ~5 newyearcountdown:grand_stair[facing=west,piece=landing,runner=burgundy,lit=false,rods=true]
/setblock ~2 ~3 ~6 newyearcountdown:balcony_railing[facing=south,design=gold,slope=up_right]
/setblock ~3 ~3 ~6 newyearcountdown:grand_stair[facing=west,piece=stair,runner=none,lit=true,rods=true]
/fill ~4 ~3 ~6 ~6 ~3 ~6 newyearcountdown:grand_stair[facing=west,piece=landing,runner=none,lit=false,rods=true]
/setblock ~3 ~4 ~ newyearcountdown:balcony_railing[facing=north,design=gold,slope=up_left]
/fill ~4 ~4 ~ ~6 ~4 ~ newyearcountdown:balcony_railing[facing=north,design=gold,slope=flat]
/setblock ~7 ~4 ~ newyearcountdown:grand_stair[facing=west,piece=stair,runner=none,lit=true,rods=true]
/fill ~8 ~4 ~ ~10 ~4 ~6 minecraft:polished_blackstone
/fill ~7 ~4 ~1 ~7 ~4 ~5 newyearcountdown:grand_stair[facing=west,piece=stair,runner=burgundy,lit=true,rods=true]
/setblock ~3 ~4 ~6 newyearcountdown:balcony_railing[facing=south,design=gold,slope=up_right]
/fill ~4 ~4 ~6 ~6 ~4 ~6 newyearcountdown:balcony_railing[facing=south,design=gold,slope=flat]
/setblock ~7 ~4 ~6 newyearcountdown:grand_stair[facing=west,piece=stair,runner=none,lit=true,rods=true]
/setblock ~7 ~5 ~ newyearcountdown:balcony_railing[facing=north,design=gold,slope=up_left]
/setblock ~8 ~5 ~ newyearcountdown:grand_stair[facing=west,piece=stair,runner=none,lit=true,rods=true]
/fill ~9 ~5 ~ ~10 ~5 ~6 minecraft:polished_blackstone
/fill ~8 ~5 ~1 ~8 ~5 ~5 newyearcountdown:grand_stair[facing=west,piece=stair,runner=burgundy,lit=true,rods=true]
/setblock ~7 ~5 ~6 newyearcountdown:balcony_railing[facing=south,design=gold,slope=up_right]
/setblock ~8 ~5 ~6 newyearcountdown:grand_stair[facing=west,piece=stair,runner=none,lit=true,rods=true]
/setblock ~8 ~6 ~ newyearcountdown:balcony_railing[facing=north,design=gold,slope=up_left]
/setblock ~9 ~6 ~ newyearcountdown:grand_stair[facing=west,piece=stair,runner=none,lit=true,rods=true]
/fill ~10 ~6 ~ ~10 ~6 ~6 minecraft:polished_blackstone
/fill ~9 ~6 ~1 ~9 ~6 ~5 newyearcountdown:grand_stair[facing=west,piece=stair,runner=burgundy,lit=true,rods=true]
/setblock ~8 ~6 ~6 newyearcountdown:balcony_railing[facing=south,design=gold,slope=up_right]
/setblock ~9 ~6 ~6 newyearcountdown:grand_stair[facing=west,piece=stair,runner=none,lit=true,rods=true]
/setblock ~9 ~7 ~ newyearcountdown:balcony_railing[facing=north,design=gold,slope=up_left]
/setblock ~10 ~7 ~ newyearcountdown:grand_stair[facing=west,piece=stair,runner=none,lit=true,rods=true]
/fill ~10 ~7 ~1 ~10 ~7 ~5 newyearcountdown:grand_stair[facing=west,piece=stair,runner=burgundy,lit=true,rods=true]
/setblock ~9 ~7 ~6 newyearcountdown:balcony_railing[facing=south,design=gold,slope=up_right]
/setblock ~10 ~7 ~6 newyearcountdown:grand_stair[facing=west,piece=stair,runner=none,lit=true,rods=true]
/setblock ~10 ~8 ~ newyearcountdown:balcony_railing[facing=north,design=gold,slope=up_left]
/setblock ~10 ~8 ~6 newyearcountdown:balcony_railing[facing=south,design=gold,slope=up_right]
```

### ㄷ자 회랑의 안쪽 모서리 (가운데가 빈 쪽이 남동쪽) — `mod/examples/grand_casino/data/gala/function/corner.mcfunction`

```
/fill ~ ~ ~ ~7 ~ ~3 minecraft:polished_blackstone
/fill ~ ~ ~4 ~3 ~ ~7 minecraft:polished_blackstone
/fill ~4 ~ ~4 ~7 ~ ~4 newyearcountdown:gallery_fascia[facing=south,piece=band]
/fill ~4 ~ ~5 ~4 ~ ~7 newyearcountdown:gallery_fascia[facing=east,piece=band]
/fill ~4 ~1 ~3 ~7 ~1 ~3 newyearcountdown:balcony_railing[facing=south,design=gold]
/fill ~3 ~1 ~4 ~3 ~1 ~7 newyearcountdown:balcony_railing[facing=east,design=gold]
```

### 13×21 유리 천장, 가운데 장미 장식과 지름 13 샹들리에 — `mod/examples/grand_casino/data/gala/function/skylight.mcfunction`

```
/setblock ~6 ~-1 ~10 newyearcountdown:chandelier[light=15]{Size:13,Design:"grand",Length:56,Raise:8,Tiers:3,Body:5,SideChains:1b,Group:"홀"}
/fill ~ ~ ~ ~12 ~ ~9 newyearcountdown:luminous_skylight[glass=champagne,lit=true,facing=north,piece=panel]
/fill ~ ~ ~10 ~5 ~ ~20 newyearcountdown:luminous_skylight[glass=champagne,lit=true,facing=north,piece=panel]
/setblock ~6 ~ ~10 newyearcountdown:luminous_skylight[glass=champagne,lit=true,facing=north,piece=rosette]{Width:13,Length:21,Pattern:"deco_fan",Metal:"brass"}
/fill ~7 ~ ~10 ~12 ~ ~20 newyearcountdown:luminous_skylight[glass=champagne,lit=true,facing=north,piece=panel]
/fill ~6 ~ ~11 ~12 ~ ~11 newyearcountdown:luminous_skylight[glass=champagne,lit=true,facing=north,piece=panel]
/fill ~6 ~ ~12 ~12 ~ ~12 newyearcountdown:luminous_skylight[glass=champagne,lit=true,facing=north,piece=panel]
/fill ~6 ~ ~13 ~12 ~ ~13 newyearcountdown:luminous_skylight[glass=champagne,lit=true,facing=north,piece=panel]
/fill ~6 ~ ~14 ~12 ~ ~14 newyearcountdown:luminous_skylight[glass=champagne,lit=true,facing=north,piece=panel]
/fill ~6 ~ ~15 ~12 ~ ~15 newyearcountdown:luminous_skylight[glass=champagne,lit=true,facing=north,piece=panel]
/fill ~6 ~ ~16 ~12 ~ ~16 newyearcountdown:luminous_skylight[glass=champagne,lit=true,facing=north,piece=panel]
/fill ~6 ~ ~17 ~12 ~ ~17 newyearcountdown:luminous_skylight[glass=champagne,lit=true,facing=north,piece=panel]
/fill ~6 ~ ~18 ~12 ~ ~18 newyearcountdown:luminous_skylight[glass=champagne,lit=true,facing=north,piece=panel]
/fill ~6 ~ ~19 ~12 ~ ~19 newyearcountdown:luminous_skylight[glass=champagne,lit=true,facing=north,piece=panel]
/fill ~6 ~ ~20 ~12 ~ ~20 newyearcountdown:luminous_skylight[glass=champagne,lit=true,facing=north,piece=panel]
```

### 개방형 2층 홀 전체

`mod/examples/grand_casino` 폴더를 시험 월드의 `datapacks` 에 넣고, 홀 안쪽 북서 구석에 서서 `/function gala:hall`. 40×67칸, 높이 19칸을 쓴다. 치수는 `mod/tools/decor/gala.py` 맨 위에서 바꾼다. 통행·머리 위 3칸·난간·시야 검사는 `python gala.py`, 실제 배치와의 겹침은 `GRAND_CASINO_2F.md` 참고.

## 보호 구역 (스폰 보호)

구역 안의 블록은 관리자를 포함해 아무도 바꿀 수 없다. 좌클릭은 손짓과 금 가는 모습까지 나오지 않고, 폭발·불·물·눈·성장·피스톤·모래 낙하·몹·소원도 블록을 바꾸지 못한다. 폭발의 피해와 소리는 그대로다. 관리자가 고칠 때는 편집 모드를 켠다.

**만들기**: 구역 도구를 들고 좌클릭으로 첫 모서리, 우클릭으로 둘째 모서리를 고른 뒤 SHIFT+우클릭(허공에서는 우클릭)으로 창을 열어 이름을 적는다. ESC 메뉴의 관리자 도구에서도 같은 창이 열린다. 도구를 들고 있으면 구역의 테두리가 보인다. 높이를 '하늘까지 전부'로 두면 고른 범위의 위아래 끝까지 보호한다.

**허용할 일** (구역마다 따로 정하고, 구역이 겹치면 모두 허용해야 허용이다)

| 키 | 이름 | 기본 | 뜻 |
|---|---|---|---|
| `break` | 블록 부수기 | 막음 | 막으면 좌클릭이 아예 듣지 않습니다 (금도 가지 않음) |
| `place` | 블록 놓기 | 막음 | 블록·물·불·보트·수레 놓기, 괭이·도끼·뼛가루로 바꾸기 |
| `change` | 자연 변화·폭발 | 막음 | 폭발, 불, 물 흐름, 눈, 성장, 피스톤, 모래 낙하, 몹, 소원이 블록을 바꾸는 일 |
| `mobs` | 몹 스폰 | 막음 | 막으면 몬스터도 동물도 저절로 생기지 않습니다 (스포너·습격 포함). 알·명령·번식·소원으로 부른 몹과 밖에서 걸어 들어온 몹은 그대로입니다 |
| `doors` | 문 | 허용 | 문·다락문·울타리 문 |
| `buttons` | 버튼·레버 | 허용 | 버튼과 레버 |
| `containers` | 상자·보관함 | 막음 | 상자·통·화로·선물 보관함 열기 |
| `lights` | 조명 조절 | 막음 | 촛불·모닥불·꾸미기 조명을 켜고 끄기, 도구로 조명 설정 바꾸기 |
| `seats` | 앉기 | 허용 | 소파·벤치·의자에 앉기 |
| `games` | 놀이·상점 | 허용 | 카지노, 짠 테이블, 보신각, 오미쿠지, 사진 부스, 어판장, 칩 교환 창구 |
| `stations` | 작업대 | 허용 | 작업대·석재 절단기처럼 화면만 여는 블록, 엔더 상자 |
| `decor` | 꾸미기 설정 | 막음 | 조명이 아닌 꾸미기 블록을 도구로 바꾸기 |
| `other` | 그 밖의 우클릭 | 막음 | 표지판, 소리 블록, 케이크, 화분, 침대처럼 블록이 달라지는 우클릭 |
| `entities` | 액자·거치대 | 막음 | 액자·그림·갑옷 거치대를 건드리거나 부수기 |

| 명령 (관리자) | 하는 일 |
|---|---|
| `/zone tool` | 구역 도구 받기 (아이템 `newyearcountdown:zone_tool`) |
| `/zone create 26 60 -48 70 95 22 스폰` | 두 모서리와 이름으로 만들기. 이름에는 한글도 쓸 수 있다 (빈칸은 _ 가 된다) |
| `/zone resize 26 60 -48 70 95 22 스폰` | 허용 목록은 그대로 두고 범위만 바꾸기 |
| `/zone allow lights true 스폰` | 조명 조절을 허용. 막으려면 false |
| `/zone list` | 모든 구역과 허용 상태 |
| `/zone info 스폰` | 구역 하나 |
| `/zone edit` | 내 편집 모드 켜고 끄기. 켜 둔 동안 나만 구역 안을 고칠 수 있다. 접속을 끊으면 꺼진다 |
| `/zone remove 스폰` | 구역 지우기 |

- **보이기**: 구역 도구를 들면 구역마다 다른 색으로 땅을 따라가는 경계선과 빛 커튼, 모서리 기둥, 이름표가 보이고, 화면 왼쪽에 지금 서 있는 구역과 여기서 되는 일(✔)·막힌 일(✖)이 나온다. 편집 모드에서는 도구가 없어도 땅의 경계선이 보인다. 관리자에게만 보인다.
- **몹 스폰**(`mobs`)을 막으면 이미 있던 몹은 남고, 구역 밖에서 생긴 몹이 걸어 들어올 수는 있다.
- `/setblock`·`/fill` 등은 서버 콘솔·명령 블록·데이터팩 함수에서는 구역 안에도 듣고, 사람이 칠 때는 편집 모드여야 한다.
- 문 열림이나 조명 켜짐처럼 같은 블록의 상태만 바뀌는 일은 위 표의 우클릭 갈래가 정한다.
- 저장 위치: 오버월드의 저장 자료 `newyearcountdown:zones`. 형식은 `Zones:[{Name:"스폰",Dim:"minecraft:overworld",Min:[I;26,60,-48],Max:[I;70,95,22],Allow:{lights:1b}}]` 이고, `Allow` 에 없는 갈래는 기본값이다. 두 모서리의 칸은 구역에 들어간다. 최대 64개.

