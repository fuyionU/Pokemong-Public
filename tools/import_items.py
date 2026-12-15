"""Import the supplied Platinum held-item catalog. No other bag pockets are read."""
import json
from pathlib import Path
import shutil
import sys

root = Path(__file__).resolve().parents[1]
source = Path(sys.argv[1]) if len(sys.argv) > 1 else root / 'assets/items/宝可梦白金_携带道具'
items = json.loads((source / '携带道具数据.json').read_text(encoding='utf-8-sig'))
assert len(items) == len({i['id'] for i in items}) == 119
art = root / 'src/main/resources/art/held'
art.mkdir(exist_ok=True)
lines = ['# 白金编号 中文名 英文名 用途 说明 属性强化']
aliases = {'FLYING': 'FLY', 'GRASS': 'LEAF', 'FIGHTING': 'FIGHT'}
for i in items:
    assert i['pocket_raw'] == 'POCKET_ITEMS'
    icon = source / '图标/@1x' / i['icon']
    assert icon.read_bytes()[16:24] == b'\x00\x00\x00\x18' * 2
    shutil.copyfile(icon, art / f"{i['id']}.png")
    effect = i['hold_effect']
    boost = effect.split('_')[-1] if effect.startswith(('HOLD_EFFECT_ARCEUS_', 'HOLD_EFFECT_STRENGTHEN_')) else '-'
    fields = [i['id'], i['name_zh'], i['name_en_current'] or i['name_en'], i['usage'], i['effect_zh'], aliases.get(boost, boost)]
    lines.append('\t'.join(map(str,fields)))
(root / 'src/main/resources/held-items.tsv').write_text('\n'.join(lines)+'\n',encoding='utf-8')
moves = json.loads((root / 'tools/data/platinum-all-moves.json').read_text(encoding='utf-8'))['moves']
(root / 'src/main/resources/contact.tsv').write_text(''.join(str(m['id'])+'\n' for m in moves if m['makes_contact']),encoding='utf-8')

# 合并已有树果和其他携带物的对战参数。
import subprocess
subprocess.run([sys.executable, root / 'tools/import_traits.py', root / 'tools/data/traits'], check=True)
