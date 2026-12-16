"""Compile the supplied Gen V CSV/JSON exports and pack the supplied sprites offline."""
import argparse
import csv
import json
from collections import defaultdict
from pathlib import Path
import subprocess

ROOT = Path(__file__).resolve().parents[1]
SOURCE = ROOT / "assets/pokemon/unova"
RES = ROOT / "src/main/resources"
DATA = ROOT / "tools/data/unova"
TYPES = dict(zip("一般 格斗 飞行 毒 地面 岩石 虫 幽灵 钢 火 水 草 电 超能力 冰 龙 恶 —".split(),
                 "NORMAL FIGHT FLY POISON GROUND ROCK BUG GHOST STEEL FIRE WATER LEAF ELECTRIC PSYCHIC ICE DRAGON DARK -".split()))
CATS = {"物理": "PHYSICAL", "特殊": "SPECIAL", "变化": "STATUS"}
SEX = {"无性别": -1, "仅雄性": 0, "仅雌性": 8, "♂ 87.5% / ♀ 12.5%": 1, "♂ 75% / ♀ 25%": 2,
       "♂ 50% / ♀ 50%": 4, "♂ 25% / ♀ 75%": 6}
STATS = "HP 攻击 防御 特攻 特防 速度".split()


def read(folder, suffix):
    path, = (SOURCE / folder).glob("*" + suffix + ".csv")
    with path.open(encoding="utf-8-sig", newline="") as f:
        return list(csv.DictReader(f))


def rows(file):
    return [line.split("\t") for line in file.read_text(encoding="utf8").splitlines() if line and line[0] != "#"]


def table(data):
    return "".join("\t".join(map(str, row)) + "\n" for row in data)


def types(r):
    return [TYPES[r[k]] for k in ("属性1", "属性2")]


def preset(key, dex, types, base, ids, moves):
    # Prefer signatures, one reliable attack per type, coverage and one support move.
    lead = {"kyurem-black": [559, 553], "kyurem-white": [558, 554], "keldeo-resolute": [548]}
    choices = list(lead.get(key, {494:[557], 500:[535], 503:[534], 571:[539], 612:[530], 635:[406],
                                637:[552,483], 641:[542], 642:[87], 643:[551,558], 644:[550,559],
                                645:[414], 646:[549,184], 648:[547], 649:[546]}.get(dex, [])))
    choices = [i for i in choices if i in ids]
    attacks = [i for i in ids if moves[i][4] and i not in {63,120,153,138,173,248,252,264,307,308,338,
                                                           353,364,369,387,389,416,439,459,507,521,553,554}]
    def rank(i):
        _, _, t, cat, power, _, acc, _ = moves[i]
        stat = base[1 if cat == "PHYSICAL" else 3]
        return (min(power, 110) * (acc or 100) * stat, i)
    attacks.sort(key=rank, reverse=True)
    for t in types:
        if t not in ("-", *(moves[i][2] for i in choices)):
            first = next((i for i in attacks if moves[i][2] == t), None)
            if first:
                choices.append(first)
    for i in attacks:
        if len(choices) >= 3:
            break
        if all(moves[j][2] != moves[i][2] for j in choices):
            choices.append(i)
    for i in [483, 508, 489, 504, 349, 347, 14, 417, 339, 105, 235, 86, 526, 182, *attacks, *sorted(ids)]:
        if i in ids and i not in choices:
            choices.append(i)
        if len(choices) >= 4:
            break
    assert len(set(choices[:4])) == 4
    return choices[:4]


def extract():
    """Condense supplied data into portable source tables, leaving artwork and descriptions local."""
    dex = {int(r["全国编号"]): r for r in read("dex", "图鉴总表")}
    data = json.loads(next((SOURCE/"dex").glob("*图鉴数据.json")).read_text(encoding="utf8"))
    profiles = {p["id"]: p for p in data["species"]}
    assert set(profiles) == set(dex) == set(range(1,650))
    for n, p in profiles.items():
        assert [p["base_stats"][k] for k in ("hp","atk","def","spa","spd","spe")] == [int(dex[n][k]) for k in STATS]
    moves, pool = {}, defaultdict(set)
    details = read("learn", "技能总表")
    for r in details:
        i = int(r["技能编号"])
        entry = [i, r["技能"], TYPES[r["属性"]], CATS[r["分类"]], int(r["威力"]) if r["威力"].isdigit() else 0,
                 int(r["PP"]), int(r["命中率"].replace("—","0")), int(r["优先度"])]
        if moves.setdefault(i, entry) != entry:
            raise ValueError(f"同一招式参数冲突 #{i}")
        pool[int(r["全国编号"]), r["形态"]].add(i)
    assert len(details)==11203 and len(moves)==496 and len(pool)==175 and sum(map(len,pool.values()))==9859
    assert not {165,0} & moves.keys()
    summary = {(int(r["全国编号"]), r["形态"], int(r["技能编号"])) for r in read("learn","技能汇总")}
    assert summary == {(n,form,i) for (n,form),ids in pool.items() for i in ids}
    abilities = {v["zh"]:v["id"] for v in data["abilities"].values()}
    extras = {(int(r["全国编号"]),r["形态（中文）"]): r for r in read("forms","形态清单")}
    sprites = read("forms","战斗像素清单")
    sources = [[n, r["中文名"], *types(r), *(int(r[k]) for k in STATS), int(r["种族值总和"])]
               for n,r in sorted(dex.items()) if n<=493]
    index, learnsets = [], []
    for s in sorted(sprites, key=lambda x:(x["是否基础形态"]!="是",int(x["全国编号"]))):
        n, form = int(s["全国编号"]), s["形态（中文）"]
        base = s["是否基础形态"] == "是"
        r = dex[n] if base else extras[n,form]
        p = profiles[n]
        key = Path(s["静态正面（普通）"]).stem.split("_",1)[1].replace("_","-").lower()
        name = p["zh"] if base else p["zh"]+"（"+form+"）"
        ids = pool.pop((n,form))
        learnsets.append([key,*sorted(ids)])
        primary = abilities[r["特性1"].split("（")[0]]
        second = abilities[r["特性2"]] if r["特性2"]!="—" else 0
        sources.append([n,name,*types(r),*(int(r[k]) for k in STATS),int(r["种族值总和"]),
                        key,round(p["weight"]*10),SEX[p["gender"]],p["happiness"],primary,second])
        icon = str(n) if base else "forms/"+key
        index.append([key,icon,*(s[t+a+"（普通）"] for a in ("正面","背面") for t in ("静态","动画"))])
    assert not pool
    return {
        "species": "# 编号 名称 属性1 属性2 HP 攻击 防御 特攻 特防 速度 种族值总和 [合众形态键 体重(100克) 雌性比例 初始亲密度 第一特性 可选特性]\n"+table(sources),
        "moves": "# 编号 名称 属性 分类 威力 PP 命中 优先度\n"+table(row for _,row in sorted(moves.items())),
        "abilities": "# 特性编号 名称\n"+table(sorted((i,k) for k,i in abilities.items() if i>123)),
        "learnsets": "# 形态键 可学技能编号（7 种学习方式合并去重）\n"+table(learnsets),
    }, index


def compile_tables(roster,pools,old_rows=None):
    assert len(roster)==len(pools)==557
    book = rows(DATA/"species.tsv")
    moves = {int(i):[int(i),name,t,cat,*map(int,values)]
             for i,name,t,cat,*values in rows(DATA/"moves.tsv")}
    assert len(moves)==496
    old = {int(r[0]):r for r in (old_rows or rows(RES/"moves.tsv"))}
    notes = {int(k):v for k,v in rows(ROOT/"tools/data/unova-effects.tsv")}
    assert notes.keys() == moves.keys()-old.keys()
    new_moves = []
    for i, row in sorted(moves.items()):
        if i in old:
            if list(map(str,row)) != list(map(str,old[i][:8])):
                new_moves.append([*row, *old[i][8:]])
        else:
            new_moves.append([*row, 1, notes[i], 0])
    learn = {key:set(map(int,ids)) for key,*ids in rows(DATA/"learnsets.tsv")}
    assert len(learn)==175 and sum(map(len,learn.values()))==9859
    legacy = {int(row[0]):row for row in roster[:493]}
    traits = []
    assert [int(row[0]) for row in book[:649]]==list(range(1,650))
    for number,name,t1,t2,*data in book:
        n=int(number)
        base=list(map(int,data[:6]))
        assert min(base)>0 and sum(base)==int(data[6])
        # Lv.50, IV 31, neutral nature, no EVs. Training applies EV and nature.
        neutral=[base[0]+75, *(v+20 for v in base[1:])]
        if n<=493:
            assert legacy[n][2]==name
            legacy[n][3:11]=[t1,t2,*neutral]
            continue
        key=data[7]
        ids=learn.pop(key)
        choices=preset(key,n,(t1,t2),base,ids,moves)
        roster.append([n,key,name,t1,t2,*neutral,*choices])
        pools.append([key,*sorted(ids)])
        traits.append(data[7:])
    assert not learn and len(roster)==732 and len({r[1] for r in roster})==732
    assert [r[0] for r in roster[557:713]] == list(range(494,650))
    return {
        "unova-moves": "# 黑白新增或参数有变化的招式，列同 moves.tsv\n"+table(new_moves),
        "unova-traits": "# 形态键 体重(100克) 雌性比例 初始亲密度 第一特性 可选特性\n"+table(traits),
        "unova-abilities": (DATA/"abilities.tsv").read_text(encoding="utf8"),
    }


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--output",type=Path,default=RES)
    parser.add_argument("--check",action="store_true")
    parser.add_argument("--art",action="store_true")
    args=parser.parse_args()
    if args.art and args.check:
        parser.error("--check is read-only. Use --art separately.")
    roster = rows(RES/"roster.tsv")[:557]
    pools = rows(RES/"learnsets.tsv")[:557]
    source,index=extract()
    if not args.check:
        DATA.mkdir(parents=True,exist_ok=True)
    for name,content in source.items():
        file=DATA/(name+".tsv")
        if args.check:
            if file.read_text(encoding="utf8")!=content:
                raise ValueError(f"输入数据不一致 {file}")
        else:
            file.write_text(content,encoding="utf8")
    generated=compile_tables(roster,pools)
    for name, values in (("roster",roster),("learnsets",pools)):
        generated[name]=(RES/(name+".tsv")).read_text(encoding="utf8").splitlines()[0]+"\n"+table(values)
    args.output.mkdir(parents=True,exist_ok=True)
    for name, content in generated.items():
        file=args.output/(name+".tsv")
        if args.check:
            if file.read_text(encoding="utf8")!=content:
                raise ValueError(f"数据不一致 {file}")
        else:
            file.write_text(content,encoding="utf8")
    if args.art:
        subprocess.run(["java","-Djava.awt.headless=true",str(ROOT/"tools/UnovaArt.java"),
                        str(SOURCE/"forms"),str(args.output/"art")],input=table(index),encoding="utf8",check=True)
    print("649 个编号，732 个形态键，合众 175 个形态，9859 条习得关系，89 个新招式")


if __name__=="__main__":
    main()
