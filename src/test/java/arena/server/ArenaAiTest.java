package arena.server;

import arena.model.*;
import java.util.*;
import static arena.model.State.Phase.*;
import static arena.model.Format.*;

/** 验证实际房间、独立随机流、信息边界和同局面下的行为适应。 */
public final class ArenaAiTest {
    private static final PositionValue MODEL=PositionValue.load();
    static void check(boolean ok,String text){if(!ok)throw new AssertionError(text);}
    static Player player(int slot,int dex,int... moves){
        var p=new Player("P"+slot,s->{});
        var b=Loadout.defaults(Roster.byDex(dex));
        for(int i=0;i<moves.length;i++)b=b.put(i,moves[i]);
        p.party.add(new Player.Member(b));p.slot=slot;p.active=0;
        return p;
    }
    static void catalog(){
        var keys=new HashSet<String>();
        for(var t:Tactics.ALL){
            check(keys.add(t.key()),"重复队伍");
            var p=new Player("CPU",s->{});Tactics.register(p,t.members());
            for(var f:t.formats()){
                check(p.count()==f.register&&f.check(t.members()).isEmpty(),t.key());
                var memory=new Scout();memory.start(f,List.of(),1);
                var picks=Strategy.select(f,t.members(),memory,new Random(1));
                check(new HashSet<>(picks).size()==f.pick,"选出数量");
                check(picks.stream().filter(i->f.restricted(t.members().get(i).species())).count()<=2,"限制级超额");
            }
        }
        for(var f:ArenaTraining.FORMATS)check(Tactics.forFormat(f).size()>=2,"缺少陪练 "+f);
        for(String w:List.of("world09","world10","world11","world12","world13"))check(keys.contains(w),w);
        System.out.println("PASS "+keys.size()+" 队报名、形态、选出与历年冠军覆盖");
    }
    static void construction(){
        int total=0,novel=0;
        for(var f:ArenaTraining.FORMATS){
            var seen=new HashSet<Set<Integer>>();
            var reference=Tactics.forFormat(f).stream().map(t->species(t.members())).toList();
            for(int i=0;i<64;i++){
                var members=TeamBuilder.build(f,new Random(1314+i*10007));
                check(members.size()==f.register&&f.check(members).isEmpty(),"非法构筑 "+f);
                if(i==0)check(members.equals(TeamBuilder.build(f,new Random(1314))),"构筑受外部输入影响");
                var ids=species(members);
                if(!reference.contains(ids))novel++;
                seen.add(ids);total++;
            }
            check(seen.size()>=3&&seen.stream().anyMatch(x->!reference.contains(x)),f+" 未产生新阵容");
        }
        System.out.println("PASS "+total+" 次独立构筑，"+novel+" 次物种组合与本赛制样本不同");
    }
    static Set<Integer> species(List<Loadout> party){
        var out=new HashSet<Integer>();
        for(var m:party)out.add(Roster.get(m.species()).dex());
        return out;
    }
    static void isolation(){
        var r=new Room("00000",2,()->0);
        var p=player(0,121,85,58,229,105);var q=player(1,130,127,89,444,349);
        q.party.add(new Player.Member(Roster.byDex(472)));
        p.computer=true;r.join(p);r.join(q);
        r.command(p,new String[]{"READY","1"});r.command(q,new String[]{"READY","1"});
        int hp=p.current().hp;int[] pp=p.current().pp.clone();
        var m=r.scout(p);
        var random=new Random(105);r.random.setSeed(105);
        var first=Search.plan(r.forecast(p),0,m,new Random(721),MODEL);
        check(first[0].move()==0,"公开对位应优先使用十万伏特");
        for(int n=0;n<6;n++){
            q.order=n<4?new Player.Order(n,0):n==4?Player.Order.swap(q.party.get(1).species):null;
            q.current().item=287;
            q.current().moves=Loadout.defaults(q.current().species).moves();
            q.party.set(1,new Player.Member(Roster.byDex(445)));
            var view=r.forecast(p);
            check(view.seats[1].order==null&&view.seats[1].count()==1,"泄漏未公开指令或后备");
            check(Arrays.equals(first,Search.plan(view,0,m,new Random(721),MODEL)),"隐藏指令影响决策");
        }
        check(r.random.nextLong()==random.nextLong()&&p.order==null&&hp==p.current().hp&&Arrays.equals(pp,p.current().pp),
                "推演修改了实战");
        System.out.println("PASS 固定局面改变未结算指令、隐藏道具配招与后排，决策不变，原 HP、PP、战斗随机流不变");
    }
    static void hiddenPicks(){
        var m=new Scout();
        var six=ExampleTeams.forSeat(VGC13,0).stream().map(Loadout::species).toList();
        m.start(VGC13,six,1);
        var field=Set.of(six.get(0),six.get(1));
        m.remember(new Scout.Seen(six.get(2),0,100,""));
        m.remember(new Scout.Seen(six.get(3),20,100,""));
        var possibles=m.bench(field,2);
        check(possibles.size()==1&&possibles.get(0).species()==six.get(3),"误把未选成员当成可用后备");
        m.remember(new Scout.Seen(six.get(3),0,100,""));
        check(m.bench(field,2).isEmpty(),"残局虚构后备");
        m.start(VGC10,six,1);
        check(m.lineup().isEmpty()&&m.bench(field,2).isEmpty(),"无预览名单泄漏");
        System.out.println("PASS 预览、已倒下成员和未知后备受选出数量限制");
    }
    static void adaptation(){
        var p=player(0,121,85,58,229,105);var q=player(1,130,127,89,444,349);
        var b=new Battle(new Player[]{p,q},new Random(62),new ArrayList<>());
        b.format=BW_OU;
        int gyara=q.current().species,gliscor=Roster.byDex(472);
        var before=Scout.capture(b.seats);var after=before.clone();
        after[1]=new Scout.Seen(gliscor,100,100,"");
        int[] ice=new int[2],electric=new int[2];
        for(int mode=0;mode<2;mode++){
            var m=new Scout();m.start(BW_OU,List.of(gyara,gliscor),1);
            for(int k=1;k<=12;k++){
                var event=mode==0?new State.Event(1,0,0,"",State.Kind.ACTION,gyara,127):
                        new State.Event(1,1,0,"",State.Kind.DEPLOY,gliscor);
                m.resolve(0,k,before,mode==0?before:after,List.of(event));
            }
            m.start(BW_OU,List.of(gyara,gliscor),2);
            check(m.led(gyara),"系列赛丢失首发");
            var view=Forecast.observe(b,p,m,1);
            for(int seed=0;seed<32;seed++){
                int move=Search.plan(view,0,m,new Random(2917L*seed),MODEL)[0].move();
                if(move==1)ice[mode]++;
                if(move==0)electric[mode]++;
            }
            m.start(BW_OU,List.of(),1);
            check(!m.led(gyara)&&m.swapChance(true,.4)==.4,"新系列赛未清空");
        }
        System.out.printf("同一对位 32 个种子：惯常留场 电/冰 %d/%d，惯常换人 电/冰 %d/%d%n",electric[0],ice[0],electric[1],ice[1]);
        check(ice[1]-ice[0]>=12&&electric[0]-electric[1]>=12,"没有根据玩家习惯调整行动");
        System.out.println("PASS 公开行动改变博弈倾向，系列赛保留习惯，新比赛重置");
    }
    static void prelockedLeads(){
        int formats=0,games=0;
        for(var f:Format.values())if(f.select()){
            formats++;
            var room=new Room("00000",f.multi()?4:2,()->0);
            room.series.format=f;
            var frames=new ArrayList<State>();
            for(int i=0;i<room.trainers.length;i++){
                var p=new Player("P"+i,i==0?packet->frames.add(State.decode(packet)):packet->{});
                p.computer=i!=0;
                room.join(p);
                p.configure(Loadout.encodeParty(ExampleTeams.forSeat(f,i)));
                if(p.computer)room.scout(p).random.setSeed(500+i);
                room.command(p,new String[]{"READY","1"});
            }
            var human=room.trainers[0];
            for(int game=1;game<=(f==VGC13?2:1);game++){
                games++;
                var first=frames.stream().filter(s->s.phase()==SELECT).findFirst().orElseThrow();
                check(first.contest().game()==game&&!first.self().locked()&&first.remainingMs()==90000,"选出首帧 "+f);
                var expected=new ArrayList<List<Integer>>();
                for(int i=1;i<room.trainers.length;i++){
                    var bot=room.trainers[i];
                    check(first.at(i).locked()&&room.series.locked(bot),"电脑未在首帧前锁定 "+f);
                    check(first.at(i).party().size()==(f.preview?f.register:0),"选出公开范围 "+f);
                    check(!PracticeMatch.automate(room,bot),"定时任务重复选出");
                    var party=bot.party.stream().map(m->m.build).toList();
                    var rng=new Random(500+i);
                    var picks=Strategy.select(f,party,room.scout(bot),rng);
                    expected.add(picks.stream().map(j->party.get(j).species()).toList());
                    try{
                        room.command(bot,new String[]{"SELECT",""+room.series.serial,"0"});
                        throw new AssertionError("允许改选");
                    }catch(IllegalArgumentException locked){
                        check(locked.getMessage().contains("已锁定"),"重复选出未被锁定规则拒绝");
                    }
                    check(room.scout(bot).random.nextLong()==rng.nextLong(),"首发重复计算 "+f);
                }
                if(game==2)room.expire(90_000_000_000L);
                else{
                    String indexes=java.util.stream.IntStream.range(0,f.pick).map(i->f.register-i-1)
                            .mapToObj(Integer::toString).collect(java.util.stream.Collectors.joining(","));
                    room.command(human,new String[]{"SELECT",""+room.series.serial,indexes});
                }
                check(room.phase()==BATTLE&&room.round()==1,"玩家确认或超时后应立即开战 "+f);
                for(int i=1;i<room.trainers.length;i++)
                    check(room.trainers[i].party.stream().map(m->m.species).toList().equals(expected.get(i-1)),
                            "电脑首发或后备顺序被更改 "+f);
                if(f==VGC13&&game==1){
                    room.command(human,new String[]{"SURRENDER","1","0","SOLO"});
                    check(room.phase()==END,"首局结束");
                    frames.clear();
                    room.scout(room.trainers[1]).random.setSeed(501);
                    room.command(human,new String[]{"NEXT","1"});
                    check(PracticeMatch.automate(room,room.trainers[1]),"确认第二局");
                }
            }
        }
        System.out.println("PASS "+formats+" 个选出赛制、"+games+" 局首帧锁定，拒绝改选、等待超时及新一局重新锁定");
    }
    static void rooms(){
        int count=0;
        for(var f:Format.values()){
            int size=f.multi()?4:2;
            var r=new Room("00000",size,()->0);r.random.setSeed(3309+f.ordinal());
            r.series.format=f;
            for(int i=0;i<size;i++){
                var p=new Player("P"+i,s->{});p.computer=true;
                r.join(p);
                if(f==FREE){for(int dex:i==0?new int[]{448,131,196}:new int[]{59,359,350})p.edit("PICK",Roster.byDex(dex));}
                else if(f.multi())p.configure(Loadout.encodeParty(ExampleTeams.forSeat(f,i)));
                else Tactics.register(p,TeamBuilder.build(f,new Random(411+f.ordinal()*23L+i)));
                r.scout(p).random.setSeed(817+f.ordinal()*17L+p.slot);
                r.command(p,new String[]{"READY","1"});
            }
            for(int n=0;r.phase()!=END&&n<500;n++){
                boolean advanced=false;
                for(var p:r.trainers){
                    if(r.phase()==END)break;
                    advanced|=PracticeMatch.automate(r,p);
                }
                check(advanced,f+" 人机停在 "+r.phase()+" "+r.round());
            }
            check(r.phase()==END,f+" 对局未能完成");count++;
        }
        System.out.println("PASS "+count+" 套赛制真实房间完成选出、回合、补位与结算");
    }
    public static void main(String[] args){
        catalog();construction();isolation();hiddenPicks();prelockedLeads();adaptation();rooms();
    }
}
