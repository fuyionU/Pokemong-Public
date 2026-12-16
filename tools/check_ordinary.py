"""双向比对全国图鉴、普通槽及说明。可选 --write 更新玩家手册内的对照表。"""
import argparse
import csv
import json
from collections import defaultdict
from pathlib import Path

ROOT = Path(__file__).resolve().parents[1]
DEX = ROOT / "assets/pokemon/unova/dex"
RES = ROOT / "src/main/resources"
DOC = ROOT / "docs/battle/普通特性.md"
HEADER = "## 普通特性一览"


def rows(name):
    for line in (RES / f"{name}.tsv").read_text(encoding="utf-8").splitlines():
        if line and not line.startswith("#"):
            yield line.split("\t")


def check():
    names = {int(r[0]): r[1] for table in ("abilities", "unova-abilities") for r in rows(table)}
    help_text = {int(r[0]): r[1] for r in rows("ability-help")}
    first = {int(r[0]): int(r[4]) for r in rows("traits")}
    second = {int(r[0]): int(r[1]) for r in rows("second-abilities")}
    keys = {r[1]: int(r[0]) for r in rows("roster")}
    for key, _, _, _, primary, alternate in rows("unova-traits"):
        dex = keys[key]
        if dex not in first:
            first[dex], second[dex] = int(primary), int(alternate)
    data, = DEX.glob("*图鉴数据.json")
    sheet, = DEX.glob("*图鉴总表.csv")
    species = json.loads(data.read_text(encoding="utf-8-sig"))["species"]
    owners = defaultdict(lambda: [[], []])
    seen = set()
    with sheet.open(encoding="utf-8-sig", newline="") as f:
        for pet, row in zip(species, csv.DictReader(f), strict=True):
            dex = pet["id"]
            if dex in seen or dex != int(row["全国编号"]) or pet["zh"] != row["中文名"]:
                raise ValueError(f"重复或错位 #{dex}")
            seen.add(dex)
            abilities = [a for a in pet["abilities"] if not a["hidden"]]
            slots = [first[dex], second.get(dex, 0)]
            if [a["id"] for a in abilities] != list(filter(None, slots)):
                raise ValueError(f"普通特性编号或顺序不一致 #{dex}")
            if [row["特性1"], row["特性2"]] != [a["zh"] for a in abilities] + ["—"]*(2-len(abilities)):
                raise ValueError(f"总表与图鉴不一致 #{dex}")
            for slot, ability in enumerate(abilities):
                aid = ability["id"]
                if names[aid] != ability["zh"] and (aid, names[aid], ability["zh"]) != (106, "诱爆", "引爆"):
                    raise ValueError(f"特性名称不一致 #{dex} {aid}")
                if not help_text[aid].strip() or any(t in help_text[aid] for t in ("暂无", "尚未", "未实装")):
                    raise ValueError(f"缺少说明 {aid}")
                owners[aid][slot].append(pet["zh"])
    count = sum(len(a)+len(b) for a,b in owners.values())
    if seen != set(range(1,650)) or count != 1004 or len(owners) != 149:
        raise ValueError("图鉴或普通特性覆盖数量变化")
    print(f"PASS {len(seen)} 个编号，{count} 个普通特性槽，{len(owners)} 种特性")
    lines = [HEADER, "", "| 编号 | 特性 | 对战效果 | 普通 1 | 普通 2 |", "| --- | --- | --- | --- | --- |"]
    for aid, (primary, alternate) in sorted(owners.items()):
        name = names[aid] + ("（引爆）" if aid == 106 else "")
        lines.append(f"| {aid:03d} | {name} | {help_text[aid]} | {'、'.join(primary) or '—'} | {'、'.join(alternate) or '—'} |")
    return "\n".join(lines)+"\n"


if __name__ == "__main__":
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--write", action="store_true")
    result = check()
    current = DOC.read_text(encoding="utf-8")
    target = current.partition(HEADER)[0].rstrip()+"\n\n"+result
    if parser.parse_args().write:
        DOC.write_text(target, encoding="utf-8")
    elif current != target:
        raise SystemExit("普通特性清单需同步，可用 --write 更新")
