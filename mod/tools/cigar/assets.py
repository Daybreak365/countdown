"""시가 아이템·블록의 json (모델, 상태, 전리품, 조합법, 말)을 쓴다. python tools/cigar/assets.py"""
import json, os
ROOT = os.path.join(os.path.dirname(os.path.abspath(__file__)), '../../src/main/resources')
A, D = os.path.join(ROOT, 'assets/newyearcountdown'), os.path.join(ROOT, 'data/newyearcountdown')
NS = 'newyearcountdown:'
VIT = {
    'petit_corona': ('프티 코로나', '짧고 가벼운 한 대. 금방 타오르고 향이 산뜻하다.', 'Petit Corona', 'A short, light smoke that burns quickly.'),
    'corona': ('코로나', '모든 시가의 기준이 되는 균형 잡힌 모양.', 'Corona', 'The balanced classic every cigar is measured by.'),
    'robusto': ('로부스토', '짧고 굵다. 진한 연기가 넉넉하게 나온다.', 'Robusto', 'Short and thick with generous smoke.'),
    'toro': ('토로', '느긋하게 타는 굵고 긴 시가. 재가 단단하다.', 'Toro', 'Long, thick and slow, with a firm ash.'),
    'churchill': ('처칠', '긴 밤을 위한 시가. 서늘하고 부드럽다.', 'Churchill', 'A cool, mellow cigar for a long night.'),
    'torpedo': ('토르페도', '머리가 뾰족해 연기가 한 점으로 모인다.', 'Torpedo', 'A pointed head that focuses the smoke.'),
    'double_corona': ('더블 코로나', '가장 길다. 한 대로 저녁이 다 간다.', 'Double Corona', 'The longest of them. One lasts the evening.'),
    'figurado': ('피구라도', '양끝이 좁아지는 짙은 잎의 시가. 불이 번지며 맛이 바뀐다.', 'Figurado', 'Tapered at both ends, wrapped in a dark leaf.'),
}
TOOLS = {'cigar_case': ('가죽 시가 케이스', 'Leather Cigar Case'), 'cigar_cutter': ('기요틴 커터', 'Guillotine Cutter'), 'cigar_v_cutter': ('V 커터', 'V Cutter'),
         'flip_lighter': ('금속 플립 라이터', 'Flip Lighter'), 'torch_lighter': ('토치 라이터', 'Torch Lighter')}
BLOCKS = {'ashtray_crystal': ('크리스털 재떨이', 'Crystal Ashtray', 'glass'), 'ashtray_ceramic': ('도자기 재떨이', 'Ceramic Ashtray', 'white_concrete'), 'ashtray_brass': ('황동 재떨이', 'Brass Ashtray', 'gold_block'),
          'wood_box': ('시가 상자', 'Cigar Box', 'spruce_planks'), 'humidor': ('유리 뚜껑 휴미더', 'Glass-top Humidor', 'dark_oak_planks'), 'cigar_stand': ('시가 거치대', 'Cigar Stand', 'gold_block'),
          'hygrometer': ('습도계', 'Hygrometer', 'gold_block')}
SUB = {'case_open': '시가 케이스가 열림', 'case_close': '시가 케이스가 닫힘', 'box_open': '시가 상자가 열림', 'box_close': '시가 상자가 닫힘', 'cigar_take': '시가를 꺼냄', 'cigar_roll': '시가를 굴림',
       'cutter_open': '커터가 열림', 'cut': '시가를 자름', 'cap_drop': '시가 조각이 떨어짐', 'lighter_open': '라이터 뚜껑이 열림', 'lighter_close': '라이터 뚜껑이 닫힘', 'lighter_strike': '라이터 바퀴를 튕김',
       'lighter_ignite': '라이터에 불이 붙음', 'flame_loop': '라이터 불이 일렁임', 'torch_ignite': '토치에 불이 붙음', 'torch_loop': '토치가 타오름', 'torch_off': '토치가 꺼짐', 'burn_loop': '시가가 타 들어감',
       'burn_idle': '담뱃잎이 바스락거림', 'inhale': '시가를 빪', 'exhale': '연기를 내뿜음', 'exhale_short': '짧게 숨을 내쉼', 'lip_part': '시가를 입에서 뗌', 'ash_tap': '재를 톡 침', 'ash_break': '재가 부서짐',
       'ash_land': '재가 떨어짐', 'ash_floor': '재가 바닥에 흩어짐', 'band_tear': '시가 밴드를 벗김', 'put_down': '시가를 내려놓음', 'ashtray_place': '재떨이를 놓음', 'stub_out': '시가를 비벼 끔',
       'extinguish_wet': '시가가 물에 꺼짐', 'cloth_move': '옷이 스침'}
KO = {
    'itemGroup.newyearcountdown.cigar': '새해 카운트다운: 시가', 'key.category.newyearcountdown.cigar': '시가',
    'key.newyearcountdown.cigar_draw': '시가 빨기 (누르고 있기)', 'key.newyearcountdown.cigar_tap': '재 털기', 'key.newyearcountdown.cigar_inspect': '시가 살펴보기',
    'key.newyearcountdown.cigar_mouth': '입에 물기 / 손에 들기', 'key.newyearcountdown.cigar_band': '밴드 벗기기', 'key.newyearcountdown.cigar_tray': '재떨이에 두기 / 집기',
    'item.newyearcountdown.cigar.size': '%s × %s mm', 'item.newyearcountdown.cigar.left': '%s%% 남음', 'item.newyearcountdown.cigar.spent': '다 피운 꽁초', 'item.newyearcountdown.cigar.cut': '머리를 잘라 두었다',
    'item.newyearcountdown.cigar_case.desc': '%s / %s개비 · 가방에서 시가를 대고 우클릭하면 넣는다',
    'cigar.newyearcountdown.case_empty': '케이스가 비어 있습니다', 'cigar.newyearcountdown.no_room': '케이스를 넣어 둘 빈 칸이 없습니다', 'cigar.newyearcountdown.spent': '다 피운 시가입니다. 재떨이에 버리거나 웅크리고 우클릭해 던지세요',
    'cigar.newyearcountdown.speed': '시가가 타는 빠르기: 실제의 %s배',
}
EN = {
    'itemGroup.newyearcountdown.cigar': 'New Year Countdown: Cigars', 'key.category.newyearcountdown.cigar': 'Cigar',
    'key.newyearcountdown.cigar_draw': 'Draw on cigar (hold)', 'key.newyearcountdown.cigar_tap': 'Tap ash', 'key.newyearcountdown.cigar_inspect': 'Inspect cigar',
    'key.newyearcountdown.cigar_mouth': 'Hold in mouth / take back', 'key.newyearcountdown.cigar_band': 'Remove band', 'key.newyearcountdown.cigar_tray': 'Rest on / pick up from ashtray',
    'item.newyearcountdown.cigar.size': '%s × %s mm', 'item.newyearcountdown.cigar.left': '%s%% left', 'item.newyearcountdown.cigar.spent': 'A spent stub', 'item.newyearcountdown.cigar.cut': 'Head already cut',
    'item.newyearcountdown.cigar_case.desc': '%s / %s cigars · right-click with a cigar in the inventory to add',
    'cigar.newyearcountdown.case_empty': 'The case is empty', 'cigar.newyearcountdown.no_room': 'No free slot to put the case away', 'cigar.newyearcountdown.spent': 'This cigar is finished. Use an ashtray, or sneak and right-click to toss it',
    'cigar.newyearcountdown.speed': 'Cigars burn at %s times real speed',
}


def w(path, o):
    os.makedirs(os.path.dirname(path), exist_ok=True)
    with open(path, 'w', encoding='utf8', newline='\n') as f:
        json.dump(o, f, ensure_ascii=False, indent=1)


def item(name, tex):
    w(f'{A}/items/{name}.json', {'model': {'type': 'minecraft:model', 'model': f'{NS}item/{name}'}})
    w(f'{A}/models/item/{name}.json', {'parent': 'minecraft:item/generated', 'textures': {'layer0': f'{NS}item/cigar/{tex}'}})


for k, (ko, kd, en, ed) in VIT.items():
    item('cigar_' + k, k)
    KO[f'item.newyearcountdown.cigar_{k}'], KO[f'item.newyearcountdown.cigar.{k}.desc'] = ko, kd
    EN[f'item.newyearcountdown.cigar_{k}'], EN[f'item.newyearcountdown.cigar.{k}.desc'] = en, ed
for k, (ko, en) in TOOLS.items():
    item(k, {'cigar_case': 'leather_case', 'cigar_cutter': 'cutter_guillotine', 'cigar_v_cutter': 'cutter_v'}.get(k, k))
    KO['item.newyearcountdown.' + k], EN['item.newyearcountdown.' + k] = ko, en
for k, (ko, en, part) in BLOCKS.items():
    item(k, k)
    KO['block.newyearcountdown.' + k], EN['block.newyearcountdown.' + k] = ko, en
    w(f'{A}/blockstates/{k}.json', {'variants': {'': {'model': f'{NS}block/{k}'}}})
    w(f'{A}/models/block/{k}.json', {'textures': {'particle': f'minecraft:block/{part}'}})
    e = {'type': 'minecraft:item', 'name': NS + k}
    if k in ('wood_box', 'humidor', 'cigar_stand'):
        e['functions'] = [{'function': 'minecraft:copy_components', 'source': 'block_entity', 'include': [NS + 'cigars']}]
    w(f'{D}/loot_table/blocks/{k}.json', {'type': 'minecraft:block', 'pools': [{'rolls': 1, 'entries': [e]}]})
for n, t in SUB.items():
    KO['subtitles.newyearcountdown.cigar.' + n] = t


KO['message.newyearcountdown.cigar.too_long'] = '이 시가는 길어서 상자에 들어가지 않습니다. 휴미더에 넣어 주세요.'
EN['message.newyearcountdown.cigar.too_long'] = 'This cigar is too long for the box. Use a humidor.'

def splice(path, add, step):
    """파일의 나머지는 건드리지 않고, 앞서 끼운 시가 항목만 새로 바꿔 끝에 붙인다."""
    raw = open(path, encoding='utf8').read()
    old = json.loads(raw)
    body = raw.rstrip()
    assert body.endswith('}')
    first = min((raw.find(json.dumps(k, ensure_ascii=False) + ':') for k in add if k in old), default=-1)
    body = raw[:first].rstrip().rstrip(',') if first > 0 else body[:-1].rstrip()
    text = json.dumps(add, ensure_ascii=False, indent=step)[1:-1].rstrip()
    with open(path, 'w', encoding='utf8', newline='\n') as f:
        f.write(body + ',' + text + '\n}\n')
    new = json.loads(open(path, encoding='utf8').read())
    lost = [k for k in old if k not in new]
    assert not lost, lost


s = json.load(open(f'{A}/sounds.json', encoding='utf8'))
snd = {k: v for k, v in s.items() if k.startswith('cigar.')}
for n in SUB:
    snd['cigar.' + n]['subtitle'] = 'subtitles.newyearcountdown.cigar.' + n
splice(f'{A}/sounds.json', snd, 2)
splice(f'{A}/lang/ko_kr.json', KO, 2)
splice(f'{A}/lang/en_us.json', EN, 2)
