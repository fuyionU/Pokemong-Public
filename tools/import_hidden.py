"""Match the supplied national dex and form sheets against the game's stable art keys."""
import argparse
import csv
import json
from pathlib import Path

ROOT=Path(__file__).resolve().parents[1]
SOURCE=ROOT/"assets/pokemon/unova"
RES=ROOT/"src/main/resources"


def read(directory,suffix):
    path,=(SOURCE/directory).glob("*"+suffix+".csv")
    with path.open(encoding="utf-8-sig",newline="") as f:
        return list(csv.DictReader(f))


def compile_hidden():
    metadata=json.loads(next((SOURCE/"dex").glob("*图鉴数据.json")).read_text(encoding="utf-8"))
    base={}
    for p,r in zip(metadata["species"],read("dex","图鉴总表"),strict=True):
        n=p["id"]
        h=next((a for a in p["abilities"] if a["hidden"]),None)
        if n!=int(r["全国编号"]) or r["隐藏特性"]!=(h["zh"] if h else "—"):
            raise ValueError(f"图鉴和特性槽不一致 #{n}")
        base[n]=h
    if set(base)!=set(range(1,650)):
        raise ValueError("全国编号不完整")
    variants={}
    for r in read("forms","形态清单"):
        if r["是否基础形态"]=="是":
            continue
        key=Path(r["美术文件"]).stem.split("_",1)[1].replace("_","-").lower()
        variants[key]=r["隐藏特性"]
    seen=set()
    lines=["# 当前形态键\t隐藏特性编号\t原版未解锁\t原版仅雄性"]
    for row in (RES/"roster.tsv").read_text(encoding="utf-8").splitlines()[1:]:
        n,key,*_=row.split("\t")
        n=int(n)
        hidden=base[n]
        if n in seen:
            if n>493:
                name=variants.pop(key)
                if name=="—":
                    continue
                if not hidden or hidden["zh"]!=name:
                    raise ValueError(f"隐藏特性不一致 {key}")
            elif n not in (412,413,422,423):
                # Wormadam/Burmy cloaks and the two coasts share their species' hidden slot.
                # Origin Giratina is locked to Levitate.
                continue
        seen.add(n)
        if hidden:
            lines.append(f"{key}\t{hidden['id']}\t{int(hidden['unreleased'])}\t{int(hidden['male_only'])}")
    if variants or seen!=set(base) or len(lines)!=582:
        raise ValueError("形态键覆盖错误")
    return "\n".join(lines)+"\n"


if __name__=="__main__":
    parser=argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--check",action="store_true")
    args=parser.parse_args()
    content=compile_hidden()
    path=RES/"hidden-abilities.tsv"
    if args.check:
        if path.read_text(encoding="utf-8")!=content:
            raise ValueError("隐藏特性与原表不一致")
    else:
        path.write_text(content,encoding="utf-8")
    print("568 个基础个体和 13 个其他形态具有隐藏特性")
