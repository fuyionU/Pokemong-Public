package arena.server;

import arena.model.*;
import java.util.*;

/** 单场系列赛记忆。只接收公开场面、允许预览的名单和结算后的事件。 */
final class Scout {
    record Seen(int species,int hp,int max,String status) {
        static Seen of(Player p){
            return new Seen(p.displayed(),p.alive()?p.current().hp:0,p.maxHp(),p.current().status);
        }
    }
    private final Map<Integer,LinkedHashSet<Integer>> moves=new HashMap<>();
    private final Map<Integer,Seen> seen=new LinkedHashMap<>();
    private final Set<Integer> leads=new LinkedHashSet<>();
    private final Map<Integer,Loadout> guesses=new HashMap<>();
    private List<Integer> preview=List.of();
    private List<Tactics> books=List.of();
    private Format rules=Format.FREE;
    // 分别记录明显劣势和普通对位。小样本先信先验，近期每次公开行动稍微削弱旧观察。
    private final double[] opportunities=new double[2],swaps=new double[2];
    final IntentFrame.History history=new IntentFrame.History();
    private double guards,actions;
    private final double[][] habits=new double[2][HumanPolicy.K];
    private final int[] previous=new int[4],actors={-1,-1,-1,-1};
    int lastAction(int slot,int species){return actors[slot]==species?previous[slot]:-1;}
    double[] personalize(boolean danger,double[] base){
        double[] history=habits[danger?1:0];
        double total=5;
        for(double n:history)total+=n;
        var blend=new double[base.length];
        for(int i=0;i<base.length;i++)blend[i]=(5*base[i]+history[i])/total;
        return blend;
    }
    // 普通行动数、普通换人、受威胁行动数、受威胁换人、保护。离线训练只累计公开事件。
    final int[] observations=new int[5];
    // 每个 AI 的混合策略随机源独立于实战命中、伤害随机序列。
    final Random random=new Random();
    Player.Order pending;
    int pendingRound;
    int consecutiveSwitches;
    private int lastRoundSwitched=-2;
    void start(Format format,List<Integer> visible,int game){
        if(game==1){
            moves.clear();leads.clear();actions=guards=0;
            for(var row:habits)Arrays.fill(row,0);
            Arrays.fill(observations,0);
            Arrays.fill(opportunities,0);Arrays.fill(swaps,0);
        }
        history.clear();
        Arrays.fill(actors,-1);Arrays.fill(previous,-1);
        pending=null;
        seen.clear();guesses.clear();lastRoundSwitched=-2;consecutiveSwitches=0;
        preview=format.preview?visible.stream().sorted().toList():List.of();
        rules=format;
        books=Tactics.forFormat(format);
        if(format==Format.FREE)books=Tactics.ALL;
    }
    List<Integer> lineup(){
        return preview.isEmpty()?List.copyOf(leads):preview;
    }
    boolean led(int species){return leads.contains(species);}
    double swapChance(boolean threatened,double prior){
        int i=threatened?1:0;
        return (swaps[i]+4*prior)/(opportunities[i]+4);
    }
    double protectChance(double prior){return (guards+4*prior)/(actions+4);}
    void remember(Seen s){seen.put(s.species,s);}
    void sample(boolean threatened,boolean switched,boolean guard){
        int i=threatened?1:0;
        observations[i*2]++;
        if(switched)observations[i*2+1]++;
        if(guard)observations[4]++;
        opportunities[i]=.94*opportunities[i]+1;swaps[i]=.94*swaps[i]+(switched?1:0);
        actions=.94*actions+1;guards=.94*guards+(guard?1:0);
    }
    static Seen[] capture(Player[] seats){
        Seen[] board=new Seen[seats.length];
        for(var p:seats)board[p.slot]=Seen.of(p);
        return board;
    }
    void resolve(int team,int round,Seen[] before,Seen[] after,List<State.Event> events){
        history.observe(events);
        boolean acted=false;
        int recorded=0,switched=0;
        for(int i=1-team;i<before.length;i+=2){
            if(before[i].hp<=0)continue;
            if(round==1)leads.add(before[i].species);
            remember(before[i]);
        }
        for(var e:events){
            int i=e.from();
            if(i<0)continue;
            boolean action=e.kind()==State.Kind.ACTION;
            boolean swap=e.kind()==State.Kind.DEPLOY&&!acted;
            if(action)acted=true;
            if(action||e.kind()==State.Kind.DEPLOY){
                previous[i]=action?e.moveId():0;
                actors[i]=action?before[i].species:after[i].species;
            }
            if(swap&&i%2==team)switched++;
            if(i%2==team||(!action&&!swap)||(recorded&(1<<i))!=0||before[i].hp<=0)continue;
            recorded|=1<<i;
            var s=before[i];
            boolean threatened=false;
            for(int j=team;j<before.length;j+=2)if(before[j].hp>0&&
                    Strategy.weak(before[j].species,s.species))threatened=true;
            sample(threatened,swap,e.moveId()==182||e.moveId()==197);
            var row=habits[threatened?1:0];
            for(int k=0;k<row.length;k++)row[k]*=.93;
            row[HumanPolicy.kind(swap?0:e.moveId())]++;
            if(action&&moves.computeIfAbsent(s.species,k->new LinkedHashSet<>()).add(e.moveId()))
                guesses.remove(s.species);
        }
        if(switched>0){
            consecutiveSwitches=round==lastRoundSwitched+1?consecutiveSwitches+1:1;
            lastRoundSwitched=round;
        }else consecutiveSwitches=0;
        for(int i=1-team;i<after.length;i+=2)remember(after[i]);
    }
    // 不用当前对手报名表。选择匹配公开招式最多的样本，并用已经亮出的招式修正。
    Loadout guess(int species){
        return guesses.computeIfAbsent(species,id->{
            var revealed=moves.getOrDefault(id,new LinkedHashSet<>());
            Loadout best=Loadout.defaults(id);
            int score=-1;
            for(var t:books)for(var b:t.members())if(b.species()==id){
                int n=0;
                for(int m:b.ids())if(revealed.contains(m))n++;
                if(n>score){best=b;score=n;}
            }
            var ids=new LinkedHashSet<Integer>();
            for(int m:revealed)if(ids.size()<best.ids().size()&&Roster.pool(id).containsKey(m))ids.add(m);
            var usage=TournamentUsage.of(rules,id);
            for(int m:usage.commonMoves(rules,id)){
                if(ids.size()>=best.ids().size())break;
                if(usage.frequency(m)>.29||score<0&&usage.frequency(m)>.12)ids.add(m);
            }
            for(int m:best.ids())if(ids.size()<best.ids().size())ids.add(m);
            return new Loadout(id,List.copyOf(ids),best.training(),best.profile());
        });
    }
    List<Seen> bench(Set<Integer> field,int limit){
        // 六选三、六选四的报名名单比参赛名单长。已倒下的成员仍占用选出名额。
        for(var s:seen.values())if(s.hp==0&&!field.contains(s.species))limit--;
        if(limit<=0)return List.of();
        var possible=new LinkedHashSet<>(seen.keySet());
        possible.addAll(preview);
        var out=new ArrayList<Seen>();
        for(int id:possible){
            if(out.size()>=limit)break;
            if(field.contains(id))continue;
            var s=seen.get(id);
            if(s==null)s=new Seen(id,1,1,"");
            if(s.hp>0)out.add(s);
        }
        return out;
    }
}
