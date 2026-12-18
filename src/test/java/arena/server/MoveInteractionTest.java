package arena.server;

import arena.model.*;
import java.util.*;
import static arena.model.Format.*;
import static arena.model.Roster.*;
import static arena.model.Roster.Element.*;
import static arena.model.Training.Stat.*;

/** 有顺序依赖的效果用实际行动队列验证。表内逐招检查另由 RulesTest 和 UnovaTest 覆盖。 */
public final class MoveInteractionTest {
    private Battle b;
    private Player p,t;
    private static void check(boolean ok,String label){if(!ok)throw new AssertionError(label);}
    private static Loadout pet(int dex){return Loadout.defaults(byDex(dex));}
    private static Player.Member bench(Player p,int dex){
        var m=new Player.Member(pet(dex));
        p.party.add(m);return m;
    }
    private void setup(Format format,int... dex){
        var seats=new Player[dex.length];
        for(int i=0;i<dex.length;i++){
            var a=seats[i]=new Player("训练"+i,s->{});
            a.slot=i;a.configure(pet(dex[i]).encode());
        }
        p=seats[0];t=seats[1];
        b=new Battle(seats,new Random(){public int nextInt(int bound){return 37%bound;}},new ArrayList<>());
        b.format=format;b.round=1;b.weather.start(Climate.Setup.DEFAULT);b.refresh();
    }
    private static void select(Player user,int move,int target,int reserve){
        user.current().moves=List.of(move(move));
        user.current().pp=new int[]{move(move).uses()};
        user.order=new Player.Order(0,target,reserve);
    }
    private void effect(Player user,Player target,int id){new Effects(b).apply(user,target,move(id),0);}
    private int damage(int id){
        int before=t.current().hp;
        new Damage(b).hit(p,t,move(id),false,1,0);
        return before-t.current().hp;
    }
    private void allyAttacks(){
        for(int id:new int[]{33,49,71,85,228,248,251,507,521,532}){
            var m=move(id);
            check(m.canTarget(false,true)&&m.canTarget(false,false)&&!m.canTarget(true,true),"手选单体 "+m.name());
        }
        for(int id:new int[]{37,68,80,89,117,157,165,200,243,253,368,545})
            check(!move(id).canTarget(false,true),"自动目标不能点队友 "+move(id).name());
        check(!STRUGGLE.canTarget(false,true)&&move(545).area()&&move(545).includesPartner(BW_DOU),"挣扎和火焰弹范围");
        setup(BW_DOU,235,143,639,25);
        var mate=b.seats[2];
        bench(p,129);select(p,251,2,-1);t.v.followMe=true;
        b.play(List.of(p),1);
        check(mate.current().hp<mate.maxHp()&&mate.stages[1]==2&&t.current().hp==t.maxHp(),
                "围攻每击触发正义之心，跟我来不能吸走打向同伴的招式");
        setup(FREE,235,143,129,25);
        mate=b.seats[2];select(p,507,2,-1);b.play(List.of(p),1);
        check(!p.hidden&&p.order==null&&p.v.carried==null&&mate.current().hp==mate.maxHp()
                &&p.current().pp[0]==move(507).uses()-1,"自由落体指定队友会失败");
        setup(VGC,235,143,129,25);
        mate=b.seats[2];var incoming=bench(mate,143);
        select(p,49,2,-1);mate.requestSwap(incoming.species);b.play(List.of(p,mate),1);
        check(mate.current()==incoming&&incoming.hp==mate.maxHp()-20,"同伴换人后攻击换入者");
        setup(BW_DOU,235,143,282,25);
        mate=b.seats[2];select(p,49,2,-1);select(mate,502,2,-1);b.play(List.of(p,mate),1);
        check(p.current().pp[0]==move(49).uses()-1&&b.active().allMatch(q->q.current().hp==q.maxHp()),
                "交换场地导致目标变成自己时招式失败");
        setup(FREE,143,235,129,25);
        mate=b.seats[2];mate.current().hp=1;
        select(p,49,2,-1);select(t,98,2,-1);b.play(List.of(p,t),1);
        check(!mate.alive()&&t.current().hp==t.maxHp()&&b.seats[3].current().hp==b.seats[3].maxHp(),
                "同伴先倒下时不能改打敌方");
        setup(FREE,235,143,129,25);
        var options=Strategy.options(b,p,new Scout());
        check(!options.isEmpty()&&options.stream().noneMatch(o->o.order().target()==2),"人机不把对同伴的伤害当收益");
        System.out.println("PASS 双打单体和自动目标、围攻与正义之心、自由落体、换人、交换场地及空位、人机选招");
    }
    private void wishes(){
        for(var format:List.of(PLATINUM,FREE,BW_OU,BW_DOU)){
            for(int id:new int[]{361,461}){
                setup(format,488,143);
                var old=p.current();var fish=bench(p,129);
                fish.hp=3;fish.pp[0]=0;fish.status="睡眠";fish.initialSleep=fish.sleep=3;fish.externalSleep=true;
                select(p,id,0,fish.species);select(t,49,0,-1);
                b.play(List.of(p,t),1);
                check(old.hp==0&&p.current()==fish,"换入指定成员");
                check(fish.hp==p.maxHp()-(format==PLATINUM?20:0),format+" 接替者上场时机 "+id);
                check(fish.pp[0]==(id==461?fish.moves.get(0).uses():0),"仅新月舞恢复 PP");
                check(fish.status.isEmpty()&&fish.sleep==0&&fish.initialSleep==0&&!fish.externalSleep,"清除异常及计数");
                check(p.order==null&&!p.v.acted&&b.sacrifice[0]==0,"不重复锁定补位");
                setup(format,488,143);
                fish=bench(p,129);fish.hp=1;
                b.side(p).rocks=true;b.side(p).toxic=1;
                select(p,id,0,fish.species);b.play(List.of(p),1);
                if(format==PLATINUM)check(!p.alive(),"白金先入场伤害");
                else check(fish.hp==p.maxHp()-p.maxHp()/8&&fish.status.equals("中毒"),"黑白先治疗后入场伤害");
            }
            setup(format,113,143);
            int source=p.maxHp();
            var fish=bench(p,129);fish.hp=10;effect(p,p,273);
            b.switchIn(p,fish.species,false);b.round=2;b.endTurn();
            check(fish.hp==Math.min(p.maxHp(),10+(format==PLATINUM?p.maxHp():source)/2),"祈愿按对应世代计算");
        }
        setup(FREE,488,143,25,26);
        var fallen=bench(p,129);fallen.hp=0;
        b.seats[2].current().hp=1;
        select(p,461,0,-1);b.play(List.of(p),1);
        check(p.alive()&&fallen.hp==0&&b.seats[2].current().hp==1&&b.sacrifice[0]==0,"没有存活后备不能倒下、复活或跨训练师治疗");
        setup(FREE,488,143,25,26);
        var fish=bench(p,129);fish.hp=1;fish.pp[0]=0;
        var mate=b.seats[2];mate.current().hp=mate.maxHp()-10;
        select(p,461,0,fish.species);select(t,49,0,-1);
        b.play(List.of(p,t),1);
        check(fish.hp==p.maxHp()&&fish.pp[0]>0&&mate.current().hp==mate.maxHp()-30,"四人空位重新选敌而非攻击刚换入者");
        setup(BW_OU,488,143);
        bench(p,129);var reserve=bench(t,25);reserve.hp=1;
        select(p,461,0,byDex(129));select(t,289,1,-1);
        b.play(List.of(p,t),1);
        check(p.pet().dex()==488&&p.alive()&&!t.alive()&&b.sacrifice[t.slot]==461,"化为己用抢走新月舞");
        t.switchTo(reserve.species);b.deploy(t);check(reserve.hp==t.maxHp(),"抢夺后的补位回复");
        System.out.println("PASS 白金、自由、黑白和四人场地的新月舞、治愈之愿、祈愿、化为己用和入场顺序");
    }
    private void healing(){
        for(var format:List.of(PLATINUM,BW_OU)){
            setup(format,235,143);
            effect(p,p,156);check(p.current().sleep==0,"满 HP 睡觉失败");
            p.current().hp=10;p.current().status="中毒";effect(p,p,156);
            check(p.current().hp==p.maxHp()&&p.current().sleep==2,"睡觉治愈中毒");
            var mime=bench(p,122);mime.status="中毒";effect(p,p,215);
            check(mime.status.isEmpty()==format.gen5Mechanics()&&p.current().status.isEmpty(),"治愈铃声按成员和世代检查隔音");
            effect(p,p,312);check(mime.status.isEmpty(),"芳香治疗");
            setup(format,227,235);effect(p,p,355);
            check(!b.grounded(p),"满血羽栖失败");
            p.current().hp=1;effect(p,p,355);
            check(p.has(STEEL)&&!p.has(FLY)&&b.grounded(p)&&b.percent(t,p,GROUND)==200,"羽栖落地保留钢属性");
            b.endTurn();check(p.has(FLY)&&!b.grounded(p),"羽栖结束还原");
            setup(format,235,143);
            p.v.changedType=FLY;p.current().hp=3;effect(p,p,355);
            check(!p.has(FLY)&&p.has(NORMAL)==format.gen5Mechanics(),"纯飞行羽栖");
            p.v.healBlock=3;
            for(int id:new int[]{361,461,156,355,505,273})check(b.restricted(p,move(id),true),"回复封锁 "+id);
            check(!b.restricted(p,move(202),true),"第四、第五世代仍允许吸取攻击");
            p.current().hp=5;p.hold(234);b.endTurn();
            check((p.current().hp==5)==format.gen5Mechanics(),"回复封锁与吃剩的东西");
            setup(format,235,143);
            b.weather.move(p,241);effect(p,p,74);effect(p,p,366);
            check(p.stages[ATTACK.ordinal()]==(format==PLATINUM?0:2)&&p.stages[SPECIAL.ordinal()]==(format==PLATINUM?1:2),"晴天生长");
            check(b.side(p).wind==(format==PLATINUM?3:4),"顺风持续时间");
        }
        setup(FREE,143,235);bench(p,129);select(p,461,0,byDex(129));select(t,377,0,-1);
        int pp=p.current().pp[0];b.play(List.of(p,t),1);
        check(p.alive()&&p.current().pp[0]==pp&&p.pet().dex()==143,"先手封锁使新月舞失效且不扣 PP");
        System.out.println("PASS 回复封锁、睡觉、羽栖、治愈铃声、芳香治疗、顺风和生长");
    }
    private void traps(){
        for(int id:new int[]{20,35,83,128,250,328,463}){
            setup(FREE,235,143);
            t.v.sub=200;damage(id);check(t.v.bindingTurns==0,"替身不受束缚 "+id);
            t.v.sub=0;damage(id);b.refresh();
            check(t.trapped&&t.v.bindingTurns==5,"命中束缚 "+id);
            int hp=t.current().hp;b.endTurn();check(hp-t.current().hp==t.maxHp()/16,"持续伤害 "+id);
            t.hold(295);b.refresh();check(!t.trapped&&t.v.bindingTurns==4,"空壳可换人但不免伤");
            t.hold(0);b.side(t).rocks=true;t.v.seed=0;
            new Damage(b).hit(t,p,move(229),false,1,0);b.refresh();
            check(!t.trapped&&!b.side(t).rocks&&t.v.seed<0,"高速旋转解除束缚和陷阱 "+id);
        }
        for(var format:List.of(PLATINUM,FREE)){
            setup(format,235,143);p.hold(286);damage(35);
            int turns=format==PLATINUM?5:7;
            check(t.v.bindingTurns==turns,"紧缠钩爪");
            for(int i=0;i<turns;i++)b.endTurn();
            check(t.v.bindingTurns==0&&t.v.boundBy<0,"回合到期解除");
            damage(35);bench(p,25);b.switchIn(p,byDex(25),false);check(t.v.bindingTurns==0,"源头离场解除");
            setup(format,235,143);effect(p,t,212);bench(t,25);b.switchIn(t,byDex(25),true);b.refresh();
            check(t.trapped==(format==PLATINUM),"接棒与黑色目光");
        }
        System.out.println("PASS 七个束缚招式、紧缠钩爪、离场、接棒、美丽空壳和高速旋转");
    }
    private void pursuit(){
        setup(FREE,235,143);int plain=damage(228);
        setup(FREE,235,143);var old=t.current();var incoming=bench(t,129);
        select(p,228,1,-1);int pp=p.current().pp[0];t.requestSwap(incoming.species);
        b.play(List.of(p,t),1);
        check(old.hp<t.party.get(0).build.stat(HP)-plain&&t.current()==incoming&&incoming.hp==t.maxHp()&&p.current().pp[0]==pp-1,"普通换人时追打只命中离场者一次");
        for(int id:new int[]{369,521,226}){
            setup(FREE,143,235);old=t.current();incoming=bench(t,25);
            select(t,id,id==226?1:0,incoming.species);select(p,228,1,-1);b.play(List.of(p,t),1);
            check((old.hp<old.build.stat(HP))==(id!=226)&&t.current()==incoming&&(incoming.hp<t.maxHp())==(id==226),"追打换人判定 "+id);
        }
        setup(FREE,235,143);int ice=damage(419);p.lastDamage=1;p.lastAttacker=t.slot;
        check(damage(419)>ice,"雪崩翻倍");
        setup(FREE,235,143);int dark=damage(371);t.v.acted=true;
        check(damage(371)>dark,"以牙还牙翻倍");
        System.out.println("PASS 追打与普通换人、急速折返、伏特替换、接棒、雪崩及以牙还牙");
    }
    public static void main(String[] args){
        var test=new MoveInteractionTest();
        test.allyAttacks();test.wishes();test.healing();test.traps();test.pursuit();
    }
}
