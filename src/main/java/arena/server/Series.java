package arena.server;

import arena.model.Format;
import arena.model.Loadout;
import arena.model.State;
import arena.model.Roster;
import java.util.*;

/** 报名名单不与单局消耗、变身、写生共用。选出按训练师保存，不发给对手。 */
final class Series {
    Format format=Format.FREE;
    int serial,game=1;
    final int[] wins=new int[2];
    private final Map<Player,List<Player.Member>> registration=new IdentityHashMap<>();
    private final Map<Player,List<Integer>> choices=new IdentityHashMap<>();
    final Set<Player> confirmed=Collections.newSetFromMap(new IdentityHashMap<>());
    final Set<Player> staged=Collections.newSetFromMap(new IdentityHashMap<>());

    void clear(){
        registration.clear();choices.clear();confirmed.clear();staged.clear();
        game=1;wins[0]=wins[1]=0;
    }
    void validate(Player p,Player[] trainers){
        if(format==Format.FREE)return;
        if(p.count()!=format.register)throw new IllegalArgumentException(format.title+"要求每人报名 "+format.register+" 只");
        List<Loadout> roster=new ArrayList<>();
        for(var q:trainers)if(q!=null&&(q==p||q.ready&&q.team()==p.team())){
            for(var m:q.party)roster.add(m.build);
        }
        String error=format.check(roster);
        if(!error.isEmpty())throw new IllegalArgumentException(error);
    }
    void begin(Player[] trainers){
        serial++;
        confirmed.clear();choices.clear();staged.clear();
        if(format!=Format.FREE)for(var p:trainers)registration.put(p,List.copyOf(p.party));
    }
    boolean locked(Player p){return choices.containsKey(p);}
    void choose(Player p,List<Integer> indexes){
        if(locked(p))throw new IllegalArgumentException("本局选出已锁定");
        if(indexes.size()!=format.pick||new HashSet<>(indexes).size()!=indexes.size()
                ||indexes.stream().anyMatch(i->i<0||i>=p.count()))
            throw new IllegalArgumentException("请按首发顺序选 "+format.pick+" 只不同的精灵");
        if(indexes.stream().filter(i->format.restricted(p.party.get(i).species)).count()>2)
            throw new IllegalArgumentException("限制级宝可梦每局最多出战 2 只");
        choices.put(p,List.copyOf(indexes));
    }
    void deploy(Player[] trainers){
        if(format==Format.FREE)return;
        for(var p:trainers){
            if(!locked(p)){
                List<Integer> defaults=new ArrayList<>();
                int restricted=0;
                for(int i=0;i<p.count()&&defaults.size()<format.pick;i++){
                    if(format.restricted(p.party.get(i).species)&&++restricted>2)continue;
                    defaults.add(i);
                }
                choose(p,defaults);
            }
            p.party.clear();
            for(int i:choices.get(p))p.party.add(registration.get(p).get(i).fresh());
            p.reset();
        }
    }
    void restore(Player[] trainers){
        for(var p:trainers)if(p!=null){
            if(registration.containsKey(p)){
                p.party.clear();
                p.party.addAll(registration.get(p));
            }
            p.reset();
        }
        choices.clear();registration.clear();confirmed.clear();staged.clear();
    }
    boolean more(Player[] trainers){
        return format!=Format.FREE&&Math.max(wins[0],wins[1])<format.wins
                &&Arrays.stream(trainers).allMatch(p->p!=null&&p.online);
    }
    // 对手只能看到公开的报名外观或已登场的个体。隐藏补位和先手意图。
    State.Unit view(Player viewer,Player p,State.Phase phase){
        if(format==Format.FREE&&(phase==State.Phase.LOBBY||p.team()==viewer.team()
                ||p.v.illusion<0||p.ability()!=149))return p.view();
        if(phase==State.Phase.SELECT){
            List<State.Member> party;
            if(viewer==p)party=p.view().party();
            else if(!format.preview)party=List.of();
            else party=p.party.stream().sorted(Comparator.comparingInt(m->Roster.get(m.species).dex()))
                    .map(m->State.Member.shown(m.species,1,1,"",(format==Format.UXIE||format.blackWhite())&&m.item>0?"携带道具":"")).toList();
            return new State.Unit(p.slot,p.name,p.online,true,locked(p),party.isEmpty()?-1:0,party,0,false,p.trainer);
        }
        if(phase==State.Phase.LOBBY&&viewer!=p)
            return new State.Unit(p.slot,p.name,p.online,p.ready,false,-1,List.of(),0,false,p.trainer);
        if(p==viewer||p==viewer.partner)return p.view();
        int hidden=(int)p.party.stream().filter(m->m!=p.current()&&m.hp>0).count();
        var shown=State.Member.shown(p.displayed(),p.current().hp,p.maxHp(),p.current().status,"");
        return new State.Unit(p.slot,p.name,p.online,p.ready,false,0,List.of(shown),hidden,p.needsReplacement(),p.trainer);
    }
}
