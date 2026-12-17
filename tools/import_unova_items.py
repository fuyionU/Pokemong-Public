"""Build the Gen V item expansion offline from the supplied PokeAPI tables.
In-game indices follow the Gen V bag. The four existing Drives remain in drives.tsv.
"""
import argparse
import csv
from pathlib import Path
import unicodedata

ROOT = Path(__file__).resolve().parents[1]
SOURCE = ROOT / "tools/data/traits"
RES = ROOT / "src/main/resources"


def rows(name):
    with (SOURCE / (name + ".csv")).open(encoding="utf-8-sig") as f:
        return list(csv.DictReader(f))


# Fifth-generation bag index 538..564. The API assigns different IDs to the last four gems.
API_IDS = [*range(581,604),668,604,605,669]
BATTLE = [
    "尚能进化的宝可梦携带时，防御和特防提高 50%。",
    "体重减半，影响打草结、踢倒、重磅冲撞等招式的威力。",
    "受到接触攻击时，每次命中让攻击者损失最大 HP 的 1/6。",
    "飘在空中，免疫地面攻击。自身或替身被攻击命中后破裂。",
    "受到攻击并存活时消耗，令攻击者随机换上后备。",
    "失去自身属性带来的招式免疫。飘浮等特性仍然有效。",
    "束缚招式每回合的伤害提高到目标最大 HP 的 1/8。",
    "被水属性攻击命中后消耗，特攻提高 1 级。",
    "被电属性攻击命中后消耗，攻击提高 1 级。",
    "受到攻击并存活时消耗，立即与选定的后备交换。",
]
GEMS = "FIRE WATER ELECTRIC LEAF ICE FIGHT POISON GROUND FLY PSYCHIC BUG ROCK GHOST DRAGON DARK STEEL NORMAL".split()


def generate():
    names={(int(r['item_id']),r['local_language_id']):unicodedata.normalize("NFKC",r['name'])
           for r in rows("item_names")}
    items={int(r['id']):r for r in rows("items")}
    lines=["# 第五世代编号 中文名 英文名 用途 说明 宝石属性 投掷威力 自然之恩属性 威力"]
    for i,api in enumerate(API_IDS,538):
        name,english=names[api,'12'],names[api,'9']
        gem=i>=548
        element=GEMS[i-548] if gem else '-'
        if gem:
            assert items[api]['identifier']==element.lower()+"-gem" or (element,api) in {
                ('LEAF',594),('FLY',599),('FIGHT',596)}
            kind=name.removesuffix("宝石").removesuffix("之")
            desc=f"首次命中时消耗，使本次{kind}属性攻击的威力提高 50%。"
        else:
            desc=BATTLE[i-538]
        fling=items[api]['fling_power'] or '0'
        lines.append('\t'.join(map(str,[i,name,english,"对战效果",desc,element,fling,'-',0])))
    parents={int(r["evolves_from_species_id"]) for r in rows("pokemon_species")
             if int(r["id"])<=649 and r["evolves_from_species_id"]}
    assert len(parents)==303 and all(1<=n<=649 for n in parents)
    return {"unova-items":"\n".join(lines)+"\n",
            "gen5-evolvable":"# 第五世代还可进化的全国图鉴编号\n"+"".join(f"{n}\n" for n in sorted(parents))}


if __name__=="__main__":
    parser=argparse.ArgumentParser(description=__doc__)
    parser.add_argument('--check',action='store_true')
    args=parser.parse_args()
    for name,text in generate().items():
        path=RES/(name+".tsv")
        if args.check:
            if path.read_text(encoding='utf8')!=text:raise SystemExit(f"{path.name} 数据不一致")
        else:
            path.write_text(text,encoding="utf8")
    print("合众新增 27 件对战携带物，另沿用 4 张卡带。进化奇石适用 303 个图鉴编号。")
