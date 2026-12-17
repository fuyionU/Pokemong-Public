"""Export replay rows with actor and match boundaries. No player name, chat or account data."""
from pathlib import Path
import sys
import json
import hashlib
from prepare_tournament import CACHE, ROOT, records

def main(destination):
    ids=set()
    manifest=ROOT/"tools/data/arena-replays.tsv"
    counts=[0,0,0]
    with destination.open("w",encoding="utf-8") as output:
        for game_id,line in enumerate(manifest.read_text().splitlines()):
            if line.startswith("#"):
                continue
            season,game,digest=line.split("\t")
            body=(CACHE/"logs"/(game+".json")).read_bytes()
            if digest in ids or hashlib.sha256(body).hexdigest()!=digest:
                raise ValueError("Duplicate or changed game")
            ids.add(digest)
            gen=4 if "gen4" in game else 5
            # Game-level split, independent of the content or outcome of the battle.
            fold=3 if season=="17" else 2 if int(hashlib.sha256(game.encode()).hexdigest(),16)%8==0 else 1
            samples,_=records(json.loads(body),with_slot=True)
            counts[fold-1]+=len(samples)
            for sample in samples:
                print(season,gen,*sample,game_id,fold,sep="\t",file=output)
    print(f"replays={len(ids)} fit/dev/test={counts}")

if __name__=="__main__":
    main(Path(sys.argv[1]))
