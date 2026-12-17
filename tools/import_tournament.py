"""Import public, indexed tournament replays. No HTML, chat, nicknames or accounts on disk."""
from collections import Counter
from concurrent.futures import ThreadPoolExecutor
from pathlib import Path
import hashlib
import json
import re
import subprocess
import sys
import time

ROOT = Path(__file__).resolve().parents[1]
CACHE = ROOT / "build" / "arena-human"
SOURCES = {
    "14": "spl-xiv-replays.3714486",
    "15": "spl-xv-replays.3734444",
    "16": "spl-xvi-replays.3758078",
    "17": "spl-xvii-replays-and-usage-stats.3776148",
}
REPLAY = "https://replay.pokemonshowdown.com/"
PATTERN = re.compile(r'https?://replay\.pokemonshowdown\.com/((?:smogtours-)?gen[45]ou-\d+)(?=["?#<\s/])')

def fetch(url):
    p = subprocess.run(["curl", "-fsSL", "--max-time", "20", "--max-filesize", "6000000", url],
                       capture_output=True)
    return "" if p.returncode else p.stdout.decode("utf-8", "replace")

def slug(x):
    return re.sub(r"[^a-z0-9]", "", x.lower())

def clean(log, gen):
    # The log is the public spectator view. Keep only fields used by training.
    if not all(word in log for word in ("|gametype|singles", f"|gen|{gen}", f"|tier|[Gen {gen}] OU",
                                        "|start", "|turn|1\n", "\n|win|")):
        return None
    battle = []
    for line in log.splitlines():
        if not line.startswith("|"):
            continue
        x = line.split("|")[1:]
        kind = x[0]
        slot = x[1][:2] if len(x)>1 else ""
        if kind == "turn":
            if not x[1].isdigit():
                return None
            battle.append([kind,int(x[1])])
        elif kind == "-weather":
            battle.append([kind,slug(x[1])])
        elif slot not in ("p1","p2"):
            continue
        elif kind in ("switch","drag","replace"):
            battle.append([kind,slot,slug(x[2].split(",")[0]),x[3]])
        elif kind == "move":
            # Called moves, e.g. Sleep Talk, must not be treated as a new choice.
            if not any(a.startswith("[from]") for a in x[4:]):
                battle.append([kind,slot,slug(x[2].split(" [")[0])])
        elif kind in ("-damage","-heal","-sethp"):
            battle.append([kind,slot,x[2]])
            for part in x[3:]:
                if part.startswith("[from] item: ") and not any(a.startswith("[of]") for a in x):
                    battle.append(["item",slot,slug(part[13:])])
        elif kind in ("-item","-enditem") and not any(a.startswith("[from]") for a in x[3:]):
            battle.append(["item",slot,slug(x[2])])
        elif kind in ("cant","faint","-clearboost","-clearnegativeboost"):
            battle.append([kind,slot])
        elif kind in ("-boost","-unboost","-setboost"):
            battle.append([kind,slot,x[2],int(x[3])])
        elif kind in ("-sidestart","-sideend"):
            battle.append([kind,slot,slug(x[2].replace("move: ",""))])
    if sum(ev[0]=="turn" for ev in battle)<3 or any(
            not re.fullmatch(r"\d+(?:/\d+)?(?: (?:brn|psn|tox|frz|par|slp|fnt))?",ev[-1])
            for ev in battle if ev[0] in ("switch","drag","replace","-damage","-heal","-sethp")):
        return None
    return json.dumps(battle,separators=(",",":"))

def download(pair):
    source,game = pair
    gen = re.search(r"gen([45])ou",game)[1]
    path = CACHE/"logs"/(game+".json")
    if not path.exists():
        body = ""
        for ext in (".log",".json"):
            time.sleep(.12)
            data = fetch(REPLAY+game+ext)
            if ext==".json":
                try:
                    data = json.loads(data)["log"]
                except (ValueError,KeyError,TypeError):
                    continue
            if "|turn|" in data:
                body = data
                break
        if not body:
            return source,game,"missing"
        try:
            record = clean(body,gen)
        except (ValueError,IndexError):
            record = None
        if not record:
            return source,game,"invalid"
        path.write_text(record,encoding="utf-8")
    return source,game,hashlib.sha256(path.read_bytes()).hexdigest()

def main():
    (CACHE/"logs").mkdir(exist_ok=True,parents=True)
    pinned = ROOT/"tools/data/arena-replays.tsv"
    if "--pinned" in sys.argv:
        rows = [l.split("\t") for l in pinned.read_text().splitlines() if not l.startswith("#")]
        assert all(
                   re.fullmatch(r"(smogtours-)?gen[45]ou-\d+",r[1]) for r in rows)
        pairs = [(s,g) for s,g,h in rows]
    else:
        games = {}
        for s,slugname in SOURCES.items():
            page=fetch("https://www.smogon.com/forums/threads/"+slugname+"/")
            found=sorted(set(PATTERN.findall(page)))
            print("SPL",s,len(found),flush=True)
            if not found:
                print("No usable index for this season",flush=True)
            for game in found:
                games.setdefault(game,s)
        pairs=sorted((s,g) for g,s in games.items())
    print("indexed",len(pairs),flush=True)
    stats=Counter()
    selected=[]
    seen=set()
    with ThreadPoolExecutor(max_workers=4) as pool:
        for i,(s,g,digest) in enumerate(pool.map(download,pairs)):
            if len(digest)!=64:
                stats[digest]+=1
            elif digest in seen:
                stats["duplicate"]+=1
            else:
                seen.add(digest)
                stats[(s,4 if "gen4" in g else 5)]+=1
                selected.append([s,g,digest])
            if i%25==24:
                print(i+1,stats,flush=True)
    print("complete",stats,flush=True)
    if "--pinned" in sys.argv and selected!=rows:
        raise SystemExit("Pinned set unavailable or changed. No model written.")
    if not selected:
        raise SystemExit("No valid games")
    (CACHE/"manifest.tsv").write_text("# SPL\tpublic replay ID\tSHA-256 of normalized actions\n"+
        "".join("\t".join(r)+"\n" for r in selected),encoding="utf-8")
if __name__=="__main__":
    main()
