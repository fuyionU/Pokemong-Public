package arena.server;

import arena.model.*;
import java.util.*;
import static arena.model.Roster.*;
import static arena.model.Training.Stat.*;

/** Cross-check the compiled Unova tables and the server actions that use them. */
public final class UnovaTest {
    private static void check(boolean ok,String message){if(!ok)throw new AssertionError(message);}
    private static Loadout base(int dex){return Loadout.defaults(byDex(dex));}
    private static Player player(int seat,int dex){
        var p=new Player("合众"+seat,s->{});
        p.slot=seat;p.configure(base(dex).encode());return p;
    }
    private static void tables(){
        var keys=new HashSet<Integer>();
        int entries=0,total=0,alternate=0;
        for(int n=494;n<=649;n++){
            check(byDex(n)==557+n-494,"保留旧键和全国编号 "+n);
            var pet=get(byDex(n));
            check(!pet.isForm()&&pet.dex()==n,"基础形态 "+n);
            for(var format:Format.values()){
                var build=base(n);
                boolean eligible=format.gen5Mechanics()&&!format.bannedSpecies(build.species())
                        &&!format.bannedAbility(build.profile().ability(pet))&&build.ids().stream().noneMatch(format::bannedMove);
                check(format.problem(build).isEmpty()==eligible,"世代范围 "+format+" "+n);
            }
        }
        for(var pet:ALL)if(pet.dex()>PLATINUM_DEX){
            entries++;
            int i=byKey(pet.art());
            var b=Loadout.defaults(i);
            check(b.equals(Loadout.parse(b.encode()))&&b.moves().size()==4,"配招映射 "+pet);
            check(Profile.traits(pet).weight()>0&&Profile.abilityName(b.profile().ability(pet))!=null,"特性 "+pet);
            int second=Profile.alternateFor(pet);
            if(second!=0){
                alternate++;
                var next=b.equip(b.profile().withAlternate(second));
                check(Loadout.parse(next.encode()).profile().ability(pet)==second&&Profile.abilityName(second)!=null,"可选特性");
            }
            check(unavailable(i).isEmpty()&&pool(i).values().containsAll(b.moves()),"习得范围 "+pet.name());
            total+=pool(i).size();keys.addAll(pool(i).keySet());
        }
        check(entries==175&&total==9859&&keys.size()==496&&keys.stream().filter(i->i>467).count()==89,"合众招式数量");
        check(alternate==102,"可选特性覆盖 "+alternate);
        check(pool(byDex(495)).get(33).power()==50&&pool(byDex(1)).get(33).power()==35,"撞击按所属资料表结算");
        check(pool(byDex(495)).get(182).priority()==4&&move(182).priority()==3,"守住优先度");
        check(base(25).stat(DEFENSE)==50&&base(25).stat(RESIST)==60&&base(488).stat(RESIST)==150,"更正旧能力");
        check(base(497).train(Training.DEFAULT.withEv(SPEED,252)).stat(SPEED)==165,"合众训练");
        System.out.println("PASS 合众 156 只、175 形态、9859 条可用习得关系、496 招、兼容原有招式参数");
    }
    private static void moves(){
        var p=player(0,494);var q=player(1,143);
        var b=new Battle(new Player[]{p,q},new Random(8),new ArrayList<>());
        p.order=new Player.Order(0,1);
        b.play(List.of(p),1);
        check(p.stages[DEFENSE.ordinal()]==-1&&p.stages[RESIST.ordinal()]==-1&&p.stages[SPEED.ordinal()]==-1,"V 热焰代价");
        p=player(0,649);q=player(1,130);
        p.configure(base(649).equip(117).encode());
        b=new Battle(new Player[]{p,q},new Random(4),new ArrayList<>());
        check(b.matchups(p).get(0).moves().get(0)==State.Effectiveness.SUPER,"电系高科技光炮预览");
        p.order=new Player.Order(0,1);
        b.play(List.of(p),1);
        check(q.current().hp<q.maxHp()&&p.current().item==117,"光炮命中，卡带不消耗");
        p=player(0,646);q=player(1,143);
        var f=new Forms();f.splice(644);
        p.configure(Forms.change(base(646),byKey("kyurem-black")).encode(),f,java.time.LocalDateTime.now());
        b=new Battle(new Player[]{p,q},new Random(4),new ArrayList<>());
        p.order=new Player.Order(p.current().moveSlot(553),1);
        b.play(List.of(p),1);
        check(p.charging&&p.order!=null&&q.current().hp==q.maxHp(),"冰冻伏特蓄力");
        b.play(List.of(p),2);
        check(!p.charging&&p.current().pp[0]==move(553).uses()-1&&q.current().hp<q.maxHp(),"冰冻伏特第二回合");
        p=player(0,495);q=player(1,143);
        p.configure(base(495).put(0,489).encode());
        b=new Battle(new Player[]{p,q},new Random(4),new ArrayList<>());
        p.order=new Player.Order(0,0);b.play(List.of(p),1);
        check(p.stages[1]==1&&p.stages[2]==1&&p.stages[Player.ACC]==1,"盘蜷");
        check(p.view().current().moves().get(0).category()==Category.STATUS,"盘蜷分类");
        p=player(0,571);q=player(1,494);
        p.configure(base(571).encode()+";"+base(501).encode());
        b=new Battle(new Player[]{p,q},new Random(4),new ArrayList<>());
        b.weather.start(Climate.Setup.DEFAULT);
        var series=new Series();
        check(series.view(q,p,State.Phase.BATTLE).pet().dex()==501&&p.pet().dex()==571,"幻觉外观");
        new Damage(b).hit(q,p,move(33),false,1,0);
        check(series.view(q,p,State.Phase.BATTLE).pet().dex()==571,"幻觉解除");
        System.out.println("PASS 合众专属招式、蓄力与 PP、能力变化、预览与结算");
    }
    static void network(int port,int size)throws Exception{
        var clients=new ArrayList<TcpTest.Client>();
        var forms=new Forms();forms.splice(644);
        var builds=List.of(Forms.change(base(646),byKey("kyurem-black")).put(0,182),
                base(649).equip(117),base(648),base(494));
        try{
            String room="";
            for(int i=0;i<size;i++){
                var c=new TcpTest.Client(port);clients.add(c);
                c.send(i==0?"CREATE 合众0 "+size:"JOIN 合众"+i+" "+room);
                room=c.until(s->s.phase()==State.Phase.LOBBY).code();
                if(i==0){
                    c.reject("TEAM "+builds.get(i).encode());
                    c.reject("TEAM "+builds.get(i).encode()+";"+base(644).encode()+" "+forms.encode());
                }
                c.send("TEAM "+builds.get(i).encode()+" "+(i==0?forms:new Forms()).encode());
                c.send("READY 1");
            }
            for(int i=0;i<size;i++){
                var c=clients.get(i);
                var state=c.until(s->s.phase()==State.Phase.BATTLE);
                check(state.at(0).pet().art().equals("kyurem-black")&&state.at(1).pet().art().equals("genesect-shock"),"TCP 形态");
                check(state.at(1).current().moves().get(0).type()==Element.ELECTRIC,"TCP 属性");
                c.send("ACT 1 0 "+(i==0?0:i==2?1:i==3?2:0));
            }
            for(var c:clients){
                var s=c.until(v->v.round()>1||v.phase()==State.Phase.END);
                check(s.at(0).hp()==200&&s.at(0).pp().get(0)==move(182).uses()-1,"TCP 守住同步");
                check(s.events().stream().anyMatch(e->e.moveId()==546),"TCP 新招式");
            }
        }finally{for(var c:clients)c.close();}
        System.out.println("PASS 合众 "+size+" 端 TCP，拒绝非法合体、同步形态、行动及卡带招式");
    }
    public static void main(String[] args){tables();moves();}
}
