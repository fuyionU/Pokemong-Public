"""Convert sanitized SPL battle events into pre-turn snapshots, labels and revealed set counts."""
from collections import Counter,defaultdict
from pathlib import Path
import json
import hashlib
from import_tournament import CACHE,ROOT,slug

RES=ROOT/"src/main/resources"
def rows(filename):
    for line in (RES/filename).read_text(encoding="utf-8").splitlines():
        if line and not line.startswith("#"):
            yield line.split("\t")

SPECIES={slug(row[1]):row[1] for row in rows("roster.tsv")}
SPECIES.update(gastrodoneast="gastrodon-east-sea",shelloseast="shellos-east-sea")
ITEMS={slug(r[2]):int(r[0]) for f in ("held.tsv","held-items.tsv","unova-items.tsv") for r in rows(f)}
MOVE={slug(m["name_en"]):m["id"] for m in json.loads((ROOT/"tools/data/platinum-all-moves.json").read_text())["moves"]}
MOVE.update(honeclaws=468,wideguard=469,psyshock=473,smackdown=479,sludgewave=482,
            quiverdance=483,heavyslam=484,electroball=486,soak=487,flamecharge=488,coil=489,
            lowsweep=490,foulplay=492,round=496,chipaway=498,clearsmog=499,storedpower=500,
            scald=503,shellsmash=504,hex=506,shiftgear=508,circlethrow=509,acrobatics=512,reflecttype=513,
            retaliate=514,finalgambit=515,voltswitch=521,strugglebug=522,bulldoze=523,
            frostbreath=524,dragontail=525,workup=526,electroweb=527,wildcharge=528,
            drillrun=529,dualchop=530,hornleech=532,sacredsword=533,razorshell=534,heatcrash=535,
            tailslap=541,hurricane=542,headcharge=543,geargrind=544,searingshot=545,
            secretsword=548,glaciate=549,boltstrike=550,blueflare=551,fierydance=552,freezeshock=553,
            iceburn=554,snarl=555,iciclecrash=556,vcreate=557,fusionflare=558,fusionbolt=559)

class Side:
    def __init__(self):
        self.species=None
        self.rocks=self.spikes=self.toxic=0
        self.last=-1
        self.positive={}
        self.hp=0
        self.ail=False

    def health(self,text):
        vals=text.split()
        if "/" in vals[0]:
            num,den=map(int,vals[0].split("/"))
            self.hp=round(num*100/max(den,1))
        else:
            self.hp=int(vals[0])
        self.ail=len(vals)>1

    def snapshot(self):
        boosts=max([0]+[self.positive.get(k,0) for k in ("atk","spa","spe")])
        return (self.species,self.hp,int(self.ail),boosts,self.rocks+self.spikes+self.toxic,self.last)

def records(events, with_slot=False):
    sides={"p1":Side(),"p2":Side()}
    revealed=defaultdict(set)
    turn=0
    prefix=True
    output=[]
    for row in events:
        kind,slot,*args=row
        if kind=="turn":
            turn=slot
            # Make an immutable snapshot for BOTH sides before processing either action.
            frame={s:p.snapshot() for s,p in sides.items()}
            acted=set()
            prefix=True
            continue
        if kind=="-weather":
            continue
        p=sides[slot]
        if turn and slot not in acted:
            # A switch after an attack, a drag or a faint is not a voluntary switch.
            # Ambiguous Pursuit, interrupted and forced actions get no label.
            voluntary=kind=="switch" and prefix and p.hp>0
            if voluntary or kind=="move":
                label=0 if voluntary else MOVE.get(args[0])
                other="p2" if slot=="p1" else "p1"
                if label not in (None,165) and all(x[0] and x[1]>0 for x in frame.values()):
                    sample=(turn,*frame[slot],*frame[other],label)
                    output.append((*sample,int(slot[1])-1) if with_slot else sample)
            if kind in ("move","switch","cant","drag","faint"):
                acted.add(slot)
        if kind in ("move","cant","faint","drag"):
            prefix=False
        if kind in ("switch","replace","drag"):
            p.species=SPECIES.get(args[0])
            p.health(args[1])
            p.last=0 if turn else -1
            p.positive.clear()
        elif kind in ("-damage","-heal","-sethp"):
            p.health(args[0])
        elif kind=="faint":
            p.hp=0
        elif kind in ("-boost","-unboost","-setboost"):
            k,n=args
            p.positive[k]=n if kind=="-setboost" else p.positive.get(k,0)+(n if kind=="-boost" else -n)
        elif kind=="-clearboost":
            p.positive.clear()
        elif kind=="-clearnegativeboost":
            p.positive={k:max(0,v) for k,v in p.positive.items()}
        elif kind in ("-sidestart","-sideend") and args[0] in ("stealthrock","spikes","toxicspikes"):
            key={"stealthrock":"rocks","spikes":"spikes","toxicspikes":"toxic"}[args[0]]
            setattr(p,key,getattr(p,key)+1 if kind=="-sidestart" else 0)
        elif kind=="move":
            p.last=MOVE.get(args[0],-1)
            if p.species and p.last>0 and p.last!=165:
                revealed[(slot,p.species)].add(p.last)
        elif kind=="item" and p.species and args[0] in ITEMS:
            revealed[(slot,p.species)].add(-ITEMS[args[0]])
    return output,revealed

def main():
    known=Counter()
    games=Counter()
    turns=Counter()
    actions=Counter()
    unknown=Counter()
    sets=defaultdict(Counter)
    with (CACHE/"actions.tsv").open("w",encoding="utf-8") as out:
        for line in (CACHE/"manifest.tsv").read_text().splitlines():
            if line.startswith("#"):
                continue
            season,game,checksum=line.split("\t")
            body=(CACHE/"logs"/(game+".json")).read_bytes()
            if hashlib.sha256(body).hexdigest()!=checksum:
                raise ValueError("Changed replay "+game)
            gen=4 if "gen4" in game else 5
            group=(int(season),gen)
            events=json.loads(body)
            samples,revealed=records(events)
            if not samples:
                raise ValueError("Empty replay "+game)
            games[group]+=1
            turns[group]+=sum(e[0]=="turn" for e in events)
            actions[group]+=len(samples)
            for sample in samples:
                print(season,gen,*sample,sep="\t",file=out)
            if season!="17":
                for (_,mon),ids in revealed.items():
                    known[gen,mon]+=1
                    sets[gen,mon].update(ids)
            for event in events:
                if event[0]=="move" and event[2] not in MOVE:
                    unknown[event[2]]+=1
                if event[0]=="switch" and event[2] not in SPECIES:
                    unknown[event[2]]+=1
    with (CACHE/"usage.tsv").open("w",encoding="utf-8") as out:
        for (gen,mon),counts in sorted(sets.items()):
            print(gen,mon,known[gen,mon],*(str(k)+":"+str(v) for k,v in sorted(counts.items())),sep="\t",file=out)
    for k in sorted(games):
        print("SPL %s Gen %s"%k,games[k],turns[k],actions[k])
    print("total",sum(games.values()),sum(turns.values()),sum(actions.values()),"unmapped",unknown.most_common(20))
if __name__=="__main__":
    main()
