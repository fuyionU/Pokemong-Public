"""把白金招式、全部形态习得表和 50 级能力值编译成离线资源。"""
import argparse
import csv
import json
from pathlib import Path
import shutil

ROOT = Path(__file__).resolve().parents[1]
DATA = ROOT / "tools/data"
RES = ROOT / "src/main/resources"
BOOK = DATA if (DATA / "platinum-pokemon-zh.json").is_file() else ROOT / "assets/moves/platinum-json"
SELECTED = "pokemon-platinum-moves-zh.json"
# 项目平衡调整。保留白金原始数据和预设，所有赛制共用编译后的基础命中率。
ACCURACY_OVERRIDES = {464: 55}  # 暗黑洞
TYPES = {"fighting": "FIGHT", "grass": "LEAF", "flying": "FLY"}
# 保留旧版预设及菜单顺序，新增招式追加在原配招池之后。
STATUS = {14,39,43,45,47,74,77,78,79,81,86,92,95,96,97,103,105,106,110,111,112,133,
          135,137,139,142,144,147,150,151,156,159,178,182,184,194,197,204,208,215,235,
          236,234,261,287,294,297,303,312,313,319,320,321,322,334,336,339,347,349,355,
          397,417,455,456,464}
VARIABLE = {49,68,69,82,101,162,175,179,237,243,283,360,378,462}
EXCLUDE = {37,80,136,138,165,200,205,210,248,251,252,253,264,301,353,364,369,387,389}


def original_choice(m):
    i = m["id"]
    if m["category"] == "status":
        return i in STATUS
    return i in VARIABLE or (bool(m["power"]) and i not in EXCLUDE)


def load(file):
    return json.loads(file.read_text(encoding="utf-8"))


def level50_stats(pokemon):
    columns = ("HP", "物攻", "物防", "特攻", "特防", "速度")
    stats = {}
    with (DATA / "level50_stats.csv").open(encoding="utf-8-sig", newline="") as f:
        for row in csv.DictReader(f):
            dex, name = int(row["编号"]), row["中文名"]
            values = [int(row[key]) for key in columns]
            if dex not in pokemon or min(values) <= 0 or sum(values) != int(row["六项合计"]):
                raise ValueError(f"能力值或编号错误 {dex} {name}")
            # 洛托姆和骑拉帝纳的其他形态与基础形态共用编号。
            if row["类别"] == "形态":
                continue
            if row["类别"] != "基础" or dex in stats or name != pokemon[dex]["name_zh"]:
                raise ValueError(f"基础形态重复或不匹配 {dex} {name}")
            stats[dex] = values
    if stats.keys() != pokemon.keys():
        raise ValueError(f"缺少基础形态能力值 {sorted(pokemon.keys() - stats.keys())}")
    return stats


def original_pools(data):
    if data["pokeapi_version_group_id"] != 9:
        raise ValueError("需使用白金版本组 9")
    pools = {}
    for pet in data["pokemon"]:
        entry = pet if "learnset" in pet else next(
            f for f in pet["forms"] if f["form_id"] in {"giratina-altered", "rotom"})
        pools[pet["national_dex"]] = set(map(int, entry["learnset"]))
    return pools


def verify_learnsets(pokemon, moves):
    """从各项习得途径独立还原招式集合，避免漏项在汇总表和生成资源中同时消失。"""
    def direct(learn):
        ids = set(learn["egg"]) | set(learn["shard_tutor"])
        for method in ("level_up", "machine", "special_tutor", "special_egg", "form_change"):
            ids.update(row["move_id"] for row in learn.get(method, []))
        for row in learn.get("evolution_special", []):
            ids.update(row["move_ids"])
        if "sketch" in learn:
            sketch = learn["sketch"]
            if set(sketch["move_ids"]) != moves.keys() - set(sketch["excluded_move_ids"]):
                raise ValueError("写生范围与排除名单不匹配")
            ids.update(sketch["move_ids"])
        return ids

    for pet in pokemon.values():
        inherited = set()
        parent = pet["evolves_from_species_id"]
        seen = {pet["species_id"]}
        while parent:
            if parent in seen:
                raise ValueError(f"进化链循环 #{parent}")
            seen.add(parent)
            inherited.update(direct(pokemon[parent]["learnset"]))
            parent = pokemon[parent]["evolves_from_species_id"]
        entries = [(pet["identifier"], pet["learnset"])]
        for form in pet.get("forms", []):
            if form.get("same_learnset_as") != "base":
                entries.append((form["form_id"], form["learnset"]))
        for key, learn in entries:
            expected = direct(learn) | inherited
            ids = learn["obtainable_move_ids"]
            actual = set(ids)
            if len(ids) != len(actual) or actual != expected or 165 in actual or not actual <= moves.keys():
                raise ValueError(f"{key} 缺少 {sorted(expected - actual)}，多出 {sorted(actual - expected)}，"
                                 f"重复 {len(ids) - len(actual)}，非法 {sorted(actual - (moves.keys() - {165}))}")
            if learn.get("obtainable_move_names_zh") != [moves[i]["name_zh"] for i in ids]:
                raise ValueError(f"招式名与编号不对应 {key}")


def default_set(pet, stats, choices, moves):
    # 少量代表招式手选，其他按本属性、物特倾向、威力命中和升级习得选招。
    dex = pet["species_id"]
    picks = {
        # 这六只的物攻或特攻调整后，仍保留旧版预设。
        31: [188,414,276,182], 34: [188,414,276,182], 40: [38,126,58,86],
        62: [56,280,89,339], 83: [163,403,398,14], 277: [416,413,211,97],
        25: [85,98,231,86], 129: [33,175,340,150], 150: [94,396,58,105],
        151: [94,396,144,417], 202: [68,243,194,204], 235: [85,58,147,105],
        249: [177,94,56,105], 250: [221,143,89,105], 360: [68,243,194,204],
        382: [323,58,87,347], 383: [89,284,444,339], 384: [337,245,242,349],
        386: [354,85,58,105], 491: [399,411,464,417], 492: [465,414,94,235],
        493: [449,245,414,105],
    }
    if dex in picks:
        return picks[dex]
    level = {x["move_id"] for x in pet["learnset"]["level_up"]}
    attack, special = stats[1], stats[3]

    def score(i):
        m = moves[i]
        power = m["power"] or {49: 20, 69: 50, 82: 40, 101: 50, 237: 70, 360: 60}.get(i, 0)
        power *= (m["accuracy_pct"] or 100) / 100
        if i in {13,19,63,76,91,130,143,291,307,308,338,340,416,439,459,467}:
            power *= .58
        if i in {36,38,66,344,394,413,452,457}:
            power *= .83
        offense = attack if m["category"] == "physical" else special
        return (power * offense / max(attack, special)
                + 17 * (i in level) + 8 * (m["priority"] > 0), -i)

    attacks = sorted((i for i in choices if moves[i]["category"] != "status"
                      and i not in {68,120,153,173,237,243,283}), key=score, reverse=True)
    chosen = []
    for kind in pet["types"]:
        best = next((i for i in attacks if moves[i]["type"] == kind), None)
        if best:
            chosen.append(best)
    for i in attacks:
        if len(chosen) >= 3:
            break
        if all(moves[j]["type"] != moves[i]["type"] for j in chosen):
            chosen.append(i)
    for i in [147,79,105,135,208,234,235,236,303,456,349,14 if attack >= special else 417,
              339 if attack >= special else 347,86,95,97,78,81,106,334,182,92]:
        if i in choices and i not in chosen:
            chosen.append(i)
            break
    for i in attacks + sorted(choices):
        if i not in chosen:
            chosen.append(i)
    return chosen[:4]


def element(key):
    return TYPES.get(key, key.upper())


def table(header, rows):
    return "# " + header + "\n" + "".join("\t".join(map(str, r)) + "\n" for r in rows)


# CSV 中的英文后缀和配招数据的 form_id 有几处命名差异。
FORM_KEYS = {"unown-exclamation": "unown-exc", "unown-question": "unown-que",
             "cherrim-sunshine": "cherrim-sunny", "shellos-east": "shellos-east-sea",
             "gastrodon-east": "gastrodon-east-sea", "arceus-unknown": "arceus-mystery"}
FORM_PRESETS = {
    "deoxys-attack": [354, 276, 85, 58], "deoxys-defense": [94, 191, 334, 105],
    "deoxys-speed": [354, 245, 58, 105], "wormadam-sandy": [324, 89, 350, 94],
    "wormadam-trash": [324, 430, 94, 334], "shaymin-sky": [465, 403, 94, 235],
    "castform-sunny": [53, 311, 76, 241], "castform-rainy": [352, 311, 87, 240],
    "castform-snowy": [59, 311, 85, 258],
}
FORM_TYPES = dict(zip("一般 格斗 飞行 毒 地面 岩石 虫 幽灵 钢 火 水 草 电 超能力 冰 龙 恶 ???".split(),
                      "NORMAL FIGHT FLY POISON GROUND ROCK BUG GHOST STEEL FIRE WATER LEAF ELECTRIC PSYCHIC ICE DRAGON DARK MYSTERY".split()))


def add_forms(pokemon, moves, roster, pools, copies, source):
    forms = {f["form_id"]: (dex, f) for dex, pet in pokemon.items() for f in pet.get("forms", [])}
    base = {r[0]: r for r in roster}
    checked = set()
    with (DATA / "level50_557.csv").open(encoding="utf-8-sig", newline="") as f:
        for r in csv.DictReader(f):
            dex = int(r["编号"])
            pet = pokemon[dex]
            values = [int(r["50级"+stat]) for stat in ("HP","物攻","物防","特攻","特防","速度")]
            if r["形态（中文）"] == "基础":
                if dex in checked or values != base[dex][5:11]:
                    raise ValueError(f"基础形态重复或能力值不一致 #{dex}")
                checked.add(dex)
                continue
            name = r["形态（中文）"]
            raw = pet["identifier"] + "-" + r["形态（英文）"].lower()
            key = FORM_KEYS.get(raw, raw)
            form_dex, spec = forms.pop(key)
            if dex != form_dex or r["中文名"] != pet["name_zh"] or min(values) <= 0:
                raise ValueError(f"形态与图鉴记录不匹配 {key}")
            # 新形态采用 557 表的属性与能力值。招式仍以项目的白金版习得表为准。
            types = [FORM_TYPES[r["属性1"]], FORM_TYPES[r["属性2"]] if r["属性2"] else "-"]
            learn = pet["learnset"] if spec.get("same_learnset_as") == "base" else spec["learnset"]
            ids = learn["obtainable_move_ids"]
            pool = set(ids)
            initial = FORM_PRESETS.get(key, base[dex][11:])
            if dex == 479:
                special, = pool - set(pet["learnset"]["obtainable_move_ids"])
                initial = [special, 85, 247, 86]
            if not set(initial) <= pool or len(set(initial)) != len(initial) or len(initial) != min(4, len(pool)):
                raise ValueError(f"非法形态预设 {key} {initial}")
            roster.append([dex, key, name, *types, *values, *initial])
            pools.append([key, *sorted(pool)])
            dest = RES / "art" / (key + ".png")
            if source:
                copies.append((source / "png_alpha" / (Path(r["文件"]).stem + "_alpha.png"), dest))
            elif not dest.is_file():
                raise ValueError(f"缺少形态图集 {dest}")
    if forms or checked != set(base) or len(roster) != 557 or len({r[1] for r in roster}) != 557:
        raise ValueError(f"图鉴形态不完整 {sorted(forms)}")


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("selected", nargs="?", type=Path,
                        default=DATA / SELECTED if (DATA / SELECTED).is_file() else ROOT / "assets/moves" / SELECTED)
    parser.add_argument("--moves", type=Path, default=BOOK / "platinum-all-moves.json")
    parser.add_argument("--dex", type=Path, default=BOOK / "platinum-pokemon-zh.json")
    parser.add_argument("--art", type=Path, help="提供的全图鉴素材目录，省略则保留已导入的 PNG")
    parser.add_argument("--forms-art", type=Path, help="全 557 只美术与能力值目录，仅导入额外 64 张图集")
    parser.add_argument("--check", action="store_true", help="只校验源数据和现有运行表，不覆盖文件")
    args = parser.parse_args()
    if args.check and (args.art or args.forms_art):
        parser.error("--check 不复制美术文件")
    book, catalog = load(args.dex), load(args.moves)
    if any(d["game"]["version_group"] != "platinum" for d in (book, catalog)):
        raise ValueError("需要白金版数据")
    pokemon = {x["national_dex_no"]: x for x in book["pokemon"]}
    moves = {x["id"]: x for x in catalog["moves"]}
    if len(book["pokemon"]) != 493 or set(pokemon) != set(range(1,494)):
        raise ValueError("图鉴编号须为 001–493，不能重复或缺号")
    if len(catalog["moves"]) != 467 or set(moves) != set(range(1,468)):
        raise ValueError("招式编号须为 001–467，不能重复或缺号")
    verify_learnsets(pokemon, moves)
    presets = {}
    for line in (DATA / "presets.tsv").read_text(encoding="utf8").splitlines():
        if line and not line.startswith("#"):
            dex, *ids = map(int, line.split())
            presets[dex] = ids
    original = original_pools(load(args.selected))
    if original.keys() != presets.keys() or len(original) != 20:
        raise ValueError("原有 20 只的编号与预设不匹配")
    stats = level50_stats(pokemon)
    classic = {i for i,m in moves.items() if original_choice(m)}
    # 挣扎在其余招式全部不可用时自动提供。
    available = set(moves) - {165}
    roster, pools, copies = [], [], []
    keys = set()
    for dex in [*presets, *sorted(pokemon.keys() - presets.keys())]:
        pet = pokemon[dex]
        key = pet["identifier"]
        if key in keys or pet["species_id"] != dex or not key.replace("-", "").isalnum():
            raise ValueError(f"图片键或图鉴号错误 {dex} {key}")
        keys.add(key)
        learnset = pet["learnset"]
        ids = learnset["obtainable_move_ids"]
        pool = set(ids)
        if dex in original and pool != original[dex]:
            raise ValueError(f"原有形态习得表冲突 {dex} {pool ^ original[dex]}")
        choices = pool & available
        initial = presets[dex] if dex in presets else default_set(pet, stats[dex], choices & classic, moves)
        if not choices or not set(initial) <= choices or len(initial) != len(set(initial)) or len(initial) != min(4, len(pool)):
            raise ValueError(f"预设配招错误 {dex} {initial}，不可用 {set(initial)-choices}")
        types = list(map(element, pet["types"]))
        if len(types) == 1:
            types.append("-")
        roster.append([dex,key,pet["name_zh"],*types,*stats[dex],*initial])
        pools.append([key,*sorted(pool)])
        if args.art and dex not in presets:
            sheet, = args.art.glob(f"{dex:03d}_*" + ("_a" if dex == 201 else "") + "_alpha.png")
            copies.append((sheet, RES / "art" / (key+".png")))
            if dex not in {201,224,351,386,412,413,421,422,423,459,492,493}:
                icon = args.art / "_icons" / sheet.name.replace("_alpha.png", "_icon.png")
                copies.append((icon, RES / "art/party" / f"{dex}.png"))
    add_forms(pokemon, moves, roster, pools, copies, args.forms_art)
    # Preserve original presets, then layer the Gen V corrections and additional species.
    from import_unova import compile_tables
    data = [[i, m["name_zh"], element(m["type"]), m["category"].upper(), m["power"] or 0,
             m["pp"], ACCURACY_OVERRIDES.get(i, m["accuracy_pct"] or 0), m["priority"], int(i in available), m["effect_zh"], int(i in classic)]
            for i,m in sorted(moves.items())]
    supplemental = compile_tables(roster,pools,data)
    if any(not src.is_file() for src,_ in copies):
        raise ValueError("缺少图集或头像")
    for src,dest in copies:
        shutil.copyfile(src,dest)
    for file,header,rows in [
            ("roster", "图鉴号 图片键 名称 属性1 属性2 HP 物攻 物防 特攻 特防 速度 招式1–4（50 级，零努力值，无性格修正）", roster),
            ("moves", "编号 名称 属性 分类 威力 PP 命中（0 不做普通检查） 优先度 可配置 白金效果 原版预设池", data),
            ("learnsets", "形态键 当前形态全部可习得招式编号（对战取可配置子集）", pools)]:
        path = RES / (file+".tsv")
        expected = table(header, rows)
        if args.check:
            if path.read_text(encoding="utf8") != expected:
                raise ValueError(f"{path.name} 与重建结果不一致")
        else:
            path.write_text(expected, encoding="utf8")
    for name, expected in supplemental.items():
        path = RES / (name + ".tsv")
        if args.check:
            if path.read_text(encoding="utf8") != expected:
                raise ValueError(f"{path.name} 与重建结果不一致")
        else:
            path.write_text(expected, encoding="utf8")
    print(f"649 只基础精灵，{len(roster)-649} 个额外形态，共 {len(roster)} 条，{len(data)+89} 招，"
          f"可配置 {len(available)+89} 招，习得关系 {sum(len(row)-1 for row in pools)} 条，"
          f"可配置关系 {sum(len(set(row[1:]) & available) for row in pools[:557])+9859} 条")


if __name__ == "__main__":
    main()
