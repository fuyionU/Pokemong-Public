"""从 PokeAPI data/v2/csv 生成体重（100 克）、性别、亲密度、特性和持有物参数。"""
import csv
from pathlib import Path
import sys

data = Path(sys.argv[1])
out = Path(__file__).resolve().parents[1] / "src/main/resources"


def rows(name):
    with (data / (name + ".csv")).open(encoding="utf-8") as f:
        return list(csv.DictReader(f))


def write(name, header, lines):
    with (out / (name + ".tsv")).open("w", encoding="utf-8") as f:
        print("# " + header, file=f)
        for line in lines:
            print(*line, sep="\t", file=f)


weight = {r["id"]: r["weight"] for r in rows("pokemon")}
abilities = {r["pokemon_id"]: r["ability_id"] for r in rows("pokemon_abilities") if r["slot"] == "1"}
for r in sorted(rows("pokemon_abilities_past"), key=lambda x: -int(x["generation_id"])):
    if int(r["generation_id"]) >= 4 and r["slot"] == "1":
        abilities[r["pokemon_id"]] = r["ability_id"]
# 还原第四世代的普通第二特性。空覆盖表示当时尚无此特性，重复槽不生成选项。
second = {r["pokemon_id"]: r["ability_id"] for r in rows("pokemon_abilities")
          if r["slot"] == "2" and r["is_hidden"] == "0"}
for r in sorted(rows("pokemon_abilities_past"), key=lambda x: -int(x["generation_id"])):
    if int(r["generation_id"]) >= 4 and r["slot"] == "2":
        second[r["pokemon_id"]] = r["ability_id"]
options = [(i, int(second[str(i)])) for i in range(1, 494)
           if second.get(str(i)) and second[str(i)] != abilities[str(i)]]
assert len(options) == 260 and all(1 <= ability <= 123 for _, ability in options)
write("second-abilities", "图鉴号 可选的第二普通特性", options)

traits = []
for r in rows("pokemon_species"):
    i = r["id"]
    if int(i) <= 493:
        assert 1 <= int(abilities[i]) <= 123
        traits.append((i, weight[i], r["gender_rate"], r["base_happiness"], abilities[i]))
assert len(traits) == 493
write("traits", "图鉴号 体重(100克) 雌性比例(八分之几，-1无性别) 初始亲密度 第一特性", traits)

# 只为图鉴中有独立体重或特性记录的形态写入覆盖值，性别与亲密度仍按物种读取。
keys = {r.split("\t")[1] for r in (out / "roster.tsv").read_text(encoding="utf-8").splitlines() if not r.startswith("#")}
variants = [(r["identifier"], r["weight"], abilities[r["id"]]) for r in rows("pokemon")
            if int(r["species_id"])<=493 and r["identifier"] in keys and r["is_default"] == "0"]
assert len(variants) == 15 and all(1 <= int(row[2]) <= 123 for row in variants)
write("form-traits", "形态键 体重(100克) 第一特性", variants)

names = {int(r["ability_id"]): r["name"] for r in rows("ability_names") if r["local_language_id"] == "12"}
write("abilities", "特性编号 名称", [(n, names[n]) for n in range(1, 124)])

names = {int(r["item_id"]): r["name"] for r in rows("item_names") if r["local_language_id"] == "12"}
types = {r["id"]: r["identifier"].upper() for r in rows("types")}
berries = {int(r["item_id"]): r for r in rows("berries") if int(r["id"]) <= 64}
english = {int(r["item_id"]): r["name"] for r in rows("item_names") if r["local_language_id"] == "9"}
# 对战、道具图标及新版存档统一使用白金编号。只有导入数据时需要转换 PokéAPI 编号。
fling = {int(r["id"]): r["fling_power"] or "0" for r in rows("items")}
items = []
for i, b in sorted(berries.items()):
    kind = types[b["natural_gift_type_id"]]
    kind = {"GRASS": "LEAF", "FLYING": "FLY", "FIGHTING": "FIGHT"}.get(kind, kind)
    items.append((i+23, names[i], english[i], "树果", "自然之恩", "-", 10, kind, b["natural_gift_power"]))
for row in (out / "held-items.tsv").read_text(encoding="utf-8").splitlines():
    if not row or row.startswith("#"):
        continue
    fields = row.split("\t")
    n = int(fields[0])
    i = {110: 110, 112: 442}.get(n, n - 23)
    assert fields[1] == names[i] or (n == 247 and i == 224), (fields[1], names[i])
    items.append((*fields, fling[i], "-", 0))
assert len(items) == len({int(row[0]) for row in items}) == 183
write("held", "白金编号 名称 英文 用途 说明 强化属性 投掷威力 自然之恩属性 威力", items)
