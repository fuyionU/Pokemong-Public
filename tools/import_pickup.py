"""导入本地白金图鉴中的捡拾奖品。等级 50，战斗用携带物仍从 held.tsv 读取。"""
import json
from pathlib import Path
from shutil import copyfile

root = Path(__file__).resolve().parents[1]
source = root / "assets/items/宝可梦白金_道具图鉴"
resources = root / "src/main/resources"
records = json.loads((source / "道具数据.json").read_text(encoding="utf-8-sig"))
ids = {2, 25, 27, 28, 38, 50, 78, 79, 80, 81, 107, 108}
lines = ["# 仅用于赛后捡拾，不能作为报名携带物。编号 中文名 英文名"]
for item in records:
    key = item["id"]
    if key not in ids:
        continue
    ids.remove(key)
    lines.append(f"{key}\t{item['name_zh']}\t{item['name_en']}")
    copyfile(source / item["icon_path"], resources / f"art/held/{key}.png")
if ids:
    raise ValueError(f"缺少捡拾道具 {ids}")
(resources / "pickup.tsv").write_text("\n".join(lines)+"\n", encoding="utf-8")
