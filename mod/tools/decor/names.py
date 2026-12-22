"""설정 창·아이템 이름에 쓰는 말 (한국어, 영어)."""

PROPS = {
    "facing": ("방향", "Facing"), "mount": ("설치 방식", "Mount"), "light": ("주변 밝기", "Light Level"), "finish": ("마감", "Finish"), "shape": ("모양", "Shape"), "mode": ("점등 방식", "Mode"),
    "color": ("색상", "Color"), "frame": ("틀", "Frame"), "design": ("디자인", "Design"), "lit": ("조명", "Lit"), "pattern": ("무늬", "Pattern"), "border": ("금색 테두리", "Gold Border"), "size": ("크기", "Size"),
    "trim": ("몰딩", "Moulding"), "material": ("재질", "Material"), "style": ("모양", "Style"), "open": ("문", "Door"), "kind": ("종류", "Kind"), "contents": ("진열품", "Contents"), "ribbon": ("리본", "Ribbon"),
    "pot": ("화분", "Pot"), "snowy": ("눈", "Snow"), "piece": ("부분", "Piece"), "goods": ("파는 것", "Goods"),
}
FIELDS = {
    "Kind": ("줄 종류", "Line Type"), "Color": ("색", "Color"), "Bulb": ("전구 모양", "Bulb Shape"), "Mode": ("점등 방식", "Mode"), "Speed": ("속도", "Speed"), "Bright": ("불빛 세기", "Glow"), "Spacing": ("전구 간격", "Bulb Spacing"),
    "Sag": ("처짐 (%)", "Sag (%)"), "Wire": ("전선 색", "Wire Color"), "Text": ("문구", "Text"), "BorderColor": ("테두리 색", "Border Color"), "Border": ("네온 테두리", "Neon Border"), "Width": ("가로 (칸)", "Width"), "Height": ("세로 (칸)", "Height"),
    "TextSize": ("글자 크기 (%)", "Text Size (%)"), "Tube": ("네온관 굵기", "Tube Width"), "Glow": ("번짐", "Glow"), "Back": ("배경판", "Backing"), "Frame": ("틀", "Frame"), "DoubleSided": ("양면", "Double-sided"), "Drop": ("띄우기 (1/16칸)", "Offset (1/16)"),
    "Size": ("지름 (칸)", "Diameter"), "Design": ("디자인", "Design"), "Length": ("늘어짐 (1/16칸)", "Drop (1/16)"), "Raise": ("천장 틈 메우기", "Raise to Ceiling"), "Rope": ("로프 색", "Rope Color"), "SubColor": ("보조 색", "Second Color"), "Bulbs": ("둘레 전구", "Bulbs"),
    "Style": ("화면 방식", "Display"), "Lit": ("글자 빛남", "Glowing Text"), **{f"Text{i}": (f"팻말 {i}", f"Arrow {i}") for i in range(1, 5)}, **{f"Dir{i}": (f"팻말 {i} 방향", f"Arrow {i} Side") for i in range(1, 5)},
}
VALUES = {
    "true": ("켬", "On"), "false": ("끔", "Off"), "none": ("없음", "None"), "auto": ("자동", "Auto"),
    "north": ("북", "North"), "south": ("남", "South"), "east": ("동", "East"), "west": ("서", "West"), "up": ("위", "Up"), "down": ("아래", "Down"), "left": ("왼쪽", "Left"), "right": ("오른쪽", "Right"), "front": ("앞", "Front"), "back": ("뒤", "Back"),
    "wall": ("벽", "Wall"), "ceiling": ("천장", "Ceiling"), "floor": ("바닥", "Floor"),
    "black": ("검정", "Black"), "gold": ("금색", "Gold"), "white": ("흰색", "White"), "chrome": ("크롬", "Chrome"), "brass": ("놋쇠", "Brass"), "red": ("빨강", "Red"), "green": ("초록", "Green"), "blue": ("파랑", "Blue"), "navy": ("네이비", "Navy"),
    "burgundy": ("버건디", "Burgundy"), "emerald": ("에메랄드", "Emerald"), "purple": ("로열 퍼플", "Royal Purple"), "cream": ("크림", "Cream"), "pink": ("분홍", "Pink"), "silver": ("은색", "Silver"),
    "warm": ("따뜻한 흰색", "Warm White"), "cool": ("차가운 흰색", "Cool White"), "multi": ("여러 색", "Multicolor"), "red_green": ("빨강·초록", "Red & Green"), "rgb": ("RGB", "RGB"),
    "steady": ("계속 켬", "Steady"), "breathe": ("천천히 밝기 변화", "Breathing"), "twinkle": ("무작위 반짝임", "Twinkle"), "chase": ("차례로 흐름", "Chase"), "chase_reverse": ("거꾸로 흐름", "Reverse Chase"), "bounce": ("왕복", "Bounce"), "odd_even": ("홀짝 교대", "Odd-Even"),
    "wave": ("파도", "Wave"), "cycle": ("색 순환", "Color Cycle"), "blink": ("깜빡임", "Blink"), "rainbow": ("무지개", "Rainbow"),
    "lights": ("줄조명", "String Lights"), "garland": ("솔가지", "Pine Garland"), "globe": ("둥근 전구", "Globe"), "candle": ("촛불", "Candle"), "star": ("별", "Star"), "lantern": ("초롱", "Lantern"),
    "auto_round": ("자동 (둥근 모서리)", "Auto (Round)"), "horizontal": ("가로", "Horizontal"), "vertical": ("세로", "Vertical"), "single": ("한 줄", "Single"), "double": ("두 줄", "Double"),
    "metal": ("금속판", "Metal"), "walnut": ("월넛", "Walnut"), "clear": ("투명", "Clear"), "hotel": ("호텔", "Hotel"), "crystal": ("크리스털", "Crystal"),
    "classic": ("클래식 크리스털", "Classic Crystal"), "tiered": ("층층 원형", "Tiered"), "art_deco": ("아르데코", "Art Deco"), "modern": ("모던 링", "Modern Ring"), "vintage": ("빈티지 황동", "Vintage Brass"),
    "arabesque": ("아라베스크", "Arabesque"), "diamond": ("다이아몬드", "Diamond"), "suits": ("카드 문양", "Card Suits"), "deco": ("아르데코", "Art Deco"), "floral": ("꽃무늬", "Floral"), "chips": ("카지노 칩", "Casino Chips"), "plain": ("민무늬", "Plain"),
    "edge": ("한 변", "Edge"), "both": ("양쪽", "Both"), "corner": ("바깥 모서리", "Outer Corner"), "inner": ("안쪽 모서리", "Inner Corner"), "end": ("끝", "End"), "top": ("위", "Top"), "bottom": ("아래", "Bottom"),
    "black_marble": ("검은 대리석", "Black Marble"), "white_marble": ("흰 대리석", "White Marble"), "burgundy_quilt": ("버건디 퀼팅 가죽", "Burgundy Quilt"), "emerald_quilt": ("에메랄드 퀼팅 가죽", "Emerald Quilt"), "navy_quilt": ("네이비 퀼팅 가죽", "Navy Quilt"),
    "walnut_panel": ("월넛 패널", "Walnut Panel"), "gold_stripe": ("금색 줄무늬", "Gold Stripe"), "closed": ("펼침", "Closed"), "tied_left": ("왼쪽 묶음", "Tied Left"), "tied_right": ("오른쪽 묶음", "Tied Right"),
    "stacks": ("여러 줄", "Stacks"), "tower": ("높은 탑", "Tower"), "scattered": ("흩어짐", "Scattered"), "tray": ("쟁반", "Tray"), "dark_oak": ("다크 오크", "Dark Oak"), "random": ("랜덤", "Random"), "empty": ("비움", "Empty"),
    "whiskey": ("위스키", "Whiskey"), "cognac": ("코냑·브랜디", "Cognac"), "wine": ("와인", "Wine"), "champagne": ("샴페인", "Champagne"), "vodka": ("보드카", "Vodka"), "gin": ("진", "Gin"), "rum": ("럼", "Rum"), "tequila": ("테킬라", "Tequila"), "liqueur": ("리큐어", "Liqueur"),
    "soju_sake": ("소주·사케", "Soju & Sake"), "sake": ("소주·사케", "Soju & Sake"), "beer": ("맥주", "Beer"), "mixed": ("섞음", "Mixed"), "wine_glasses": ("와인잔", "Wine Glasses"), "cocktail_glasses": ("칵테일잔", "Cocktail Glasses"),
    "shaker": ("셰이커", "Shaker"), "ice_bucket": ("얼음통과 집게", "Ice Bucket"), "champagne_bucket": ("샴페인 버킷", "Champagne Bucket"), "cocktails": ("칵테일 잔", "Cocktails"), "cocktail": ("칵테일", "Cocktail"), "beer_tap": ("맥주 디스펜서", "Beer Tap"), "bottles": ("술병 모음", "Bottles"), "menu": ("메뉴판", "Menu"),
    "marble": ("대리석", "Marble"), "white_cloth": ("흰 식탁보", "White Cloth"), "black_cloth": ("검은 식탁보", "Black Cloth"), "red_cloth": ("붉은 식탁보", "Red Cloth"), "glass": ("유리", "Glass"),
    **{f"ball_{k}": (f"{ko} 유광 볼", f"Glossy {en} Ball") for k, ko, en in (("red", "빨강", "Red"), ("green", "초록", "Green"), ("gold", "금색", "Gold"), ("silver", "은색", "Silver"), ("blue", "파랑", "Blue"))},
    **{f"matte_{k}": (f"{ko} 무광 볼", f"Matte {en} Ball") for k, ko, en in (("red", "빨강", "Red"), ("green", "초록", "Green"), ("gold", "금색", "Gold"), ("silver", "은색", "Silver"), ("blue", "파랑", "Blue"))},
    "bell": ("작은 종", "Bell"), "ribbon": ("리본", "Ribbon"), "snowflake": ("눈송이", "Snowflake"), "candy_cane": ("지팡이 사탕", "Candy Cane"), "light": ("꼬마전구", "Fairy Lights"),
    "small": ("작음", "Small"), "medium": ("보통", "Medium"), "large": ("큼", "Large"), "pile": ("더미", "Pile"), "swag": ("늘어짐", "Swag"), "straight": ("곧게", "Straight"), "rail": ("난간", "Rail"),
    "led": ("LED 전광판", "LED Matrix"), "clock": ("디지털 시계", "Digital Clock"), "terracotta": ("토분", "Terracotta"), "basket": ("바구니", "Basket"), "square": ("사각", "Square"), "round": ("둥근", "Round"), "lotus": ("연꽃", "Lotus"),
    "beam": ("들보", "Beam"), "flower": ("꽃", "Flower"), "pillar": ("기둥", "Pillar"), "slope": ("경사", "Slope"), "eave": ("처마", "Eave"), "ridge": ("용마루", "Ridge"), "flat": ("평기와", "Flat"), "grid": ("격자살", "Grid"), "band": ("띠살", "Band"),
    "chestnut": ("군밤", "Roast Chestnuts"), "cocoa": ("핫초코", "Hot Cocoa"), "ornament": ("장식품", "Ornaments"), "holly": ("호랑가시", "Holly"), "hedge": ("울타리", "Hedge"), "cone": ("원뿔", "Cone"),
}
OWN = {   # 속성마다 다르게 읽는 값
    "open.true": ("열림", "Open"), "open.false": ("닫힘", "Closed"), "snowy.true": ("쌓임", "Snowy"), "snowy.false": ("없음", "None"), "style.single": ("외등", "Single"), "style.double": ("쌍등", "Double"),
    "pattern.diamond": ("다이아몬드", "Diamond"), "trim.top": ("위 몰딩만", "Top Only"), "trim.bottom": ("걸레받이만", "Bottom Only"), "trim.both": ("위아래", "Top & Bottom"), "border.both": ("양옆", "Both Sides"),
    "design.crystal": ("크리스털", "Crystal"), "design.brass": ("놋쇠 갓등", "Brass Shade"), "color.multi": ("여러 색", "Multicolor"), "Back.black": ("검은 판", "Black Panel"), "Back.blue": ("짙은 남색", "Deep Blue"), "Border.single": ("한 줄", "Single"), "Border.double": ("두 줄", "Double"),
    "size.5": ("5×5", "5×5"), "size.7": ("7×7", "7×7"),
}
ICONS = {"spade": "스페이드", "heart": "하트", "diamond": "다이아", "club": "클로버", "star": "별", "snowflake": "눈송이", "bell": "종", "dice": "주사위", "chip": "칩", "cards": "카드", "seven": "7", "wheel": "룰렛", "cocktail": "칵테일", "wine": "와인", "beer": "맥주",
         "champagne": "샴페인", "crown": "왕관", "firework": "불꽃", "gift": "선물", "tree": "트리", "music": "음표", "arrow_right": "→", "arrow_left": "←", "arrow_up": "↑", "arrow_down": "↓"}
MISC = {
    "itemGroup.newyearcountdown.decor_lights": ("꾸미기: 조명·네온", "Decor: Lights & Neon"), "itemGroup.newyearcountdown.decor_casino": ("꾸미기: 카지노", "Decor: Casino"), "itemGroup.newyearcountdown.decor_bar": ("꾸미기: 바·라운지", "Decor: Bar & Lounge"),
    "itemGroup.newyearcountdown.decor_christmas": ("꾸미기: 크리스마스·새해", "Decor: Christmas & New Year"), "itemGroup.newyearcountdown.decor_korean": ("꾸미기: 한국 전통", "Decor: Korean"), "itemGroup.newyearcountdown.decor_outdoor": ("꾸미기: 야외", "Decor: Outdoor"),
    "item.newyearcountdown.decor_tool": ("꾸미기 도구", "Decor Tool"), "item.newyearcountdown.string_lights": ("줄조명", "String Lights"), "item.newyearcountdown.pine_garland_line": ("솔가지 줄", "Pine Garland Line"), "item.newyearcountdown.velvet_rope": ("벨벳 로프", "Velvet Rope"),
    "decor.newyearcountdown.tool.copied": ("%s 설정을 복사했습니다", "Copied settings of %s"), "decor.newyearcountdown.tool.pasted": ("%s에 붙여넣었습니다", "Pasted settings to %s"), "decor.newyearcountdown.tool.empty": ("복사한 설정이 없습니다", "Nothing copied yet"),
    "decor.newyearcountdown.tool.tip.1": ("§f\ue9a1§r 설정 창 열기", "§f\ue9a1§r Open settings"), "decor.newyearcountdown.tool.tip.2": ("§f\ue9a2\ue9a1§r 설정 복사", "§f\ue9a2\ue9a1§r Copy settings"), "decor.newyearcountdown.tool.tip.3": ("§f\ue9a0§r 다른 블록에 붙여넣기", "§f\ue9a0§r Paste to another block"),
    "decor.newyearcountdown.link.tip.1": ("§f\ue9a1§r 두 곳을 차례로 누르면 이어집니다 (최대 %s칸)", "§f\ue9a1§r Click two points to connect (up to %s blocks)"), "decor.newyearcountdown.link.tip.2": ("허공 §f\ue9a1§r 색·방식·처짐 설정", "§f\ue9a1§r in air: line settings"),
    "decor.newyearcountdown.link.tip.3": ("이어진 두 곳을 다시 누르면 끊기고, §f\ue9a2\ue9a1§r 로 첫 곳을 취소합니다", "Click both ends again to disconnect, §f\ue9a2\ue9a1§r to cancel"),
    "decor.newyearcountdown.link.first": ("첫 곳을 골랐습니다. 둘째 곳을 누르세요", "First point set. Click the second point"), "decor.newyearcountdown.link.linked": ("이었습니다. 다음 곳을 누르면 계속 이어집니다", "Connected. Click the next point to continue"),
    "decor.newyearcountdown.link.unlinked": ("줄을 끊었습니다", "Disconnected"), "decor.newyearcountdown.link.cancel": ("취소했습니다", "Cancelled"), "decor.newyearcountdown.link.no_room": ("여기에는 걸 수 없습니다", "No room here"), "decor.newyearcountdown.link.too_far": ("너무 멉니다 (최대 %s칸)", "Too far (up to %s blocks)"),
    "decor.newyearcountdown.gui.copy": ("복사", "Copy"), "decor.newyearcountdown.gui.paste": ("붙여넣기", "Paste"), "decor.newyearcountdown.gui.presets": ("빠른 문구", "Presets"), "decor.newyearcountdown.gui.icons": ("그림 넣기", "Icons"),
    "decor.newyearcountdown.countdown.title": ("%s년까지", "TO %s"), "decor.newyearcountdown.countdown.days": ("%s일", "%s DAYS"), "decor.newyearcountdown.countdown.day": ("일", "DAYS"), "decor.newyearcountdown.countdown.hour": ("시간", "HOURS"),
    "decor.newyearcountdown.countdown.minute": ("분", "MIN"), "decor.newyearcountdown.countdown.second": ("초", "SEC"),
    "decor.newyearcountdown.jackpot.none": ("첫 잭팟의 주인공을 기다립니다", "Waiting for the first winner"), "decor.newyearcountdown.jackpot.last": ("마지막 당첨  %s  %s칩", "LAST WINNER  %s  %s"), "decor.newyearcountdown.jackpot.now": ("축하합니다!  %s 님  %s칩", "WINNER!  %s  %s"),
}
