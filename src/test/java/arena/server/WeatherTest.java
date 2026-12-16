package arena.server;

import arena.model.*;
import arena.model.State.*;
import java.time.*;
import java.util.*;
import static arena.model.Weather.*;
import static arena.model.Roster.Element.*;
import static arena.model.Training.Stat.*;

public final class WeatherTest {
    private static void check(boolean ok,String message){if(!ok)throw new AssertionError(message);}
    private static void reject(Runnable action){
        try{action.run();throw new AssertionError("应拒绝无效设置");}catch(IllegalArgumentException expected){}
    }
    private static Loadout pet(int dex){return Loadout.defaults(Roster.byDex(dex));}
    private static Loadout second(int dex){
        var load=pet(dex);
        return load.equip(load.profile().withAlternate(Profile.alternateFor(dex)));
    }
    private static Loadout dog(int... ids){
        var pool=new LinkedHashSet<Integer>();
        for(int i:ids)pool.add(i);
        for(int i:new int[]{150,14,104,105})if(pool.size()<4)pool.add(i);
        return new Loadout(Roster.byDex(235),List.copyOf(pool));
    }
    private static class Roll extends Random {
        int value;
        public int nextInt(int limit){return value%limit;}
    }
    private final Roll roll=new Roll();
    private Battle b;
    private Player a,t;
    private void start(Climate map,Loadout... leads){
        var seats=new Player[leads.length];
        roll.value=37;
        for(int i=0;i<seats.length;i++){
            Player p=seats[i]=new Player("训练师"+i,msg->{});
            p.slot=i;p.configure(leads[i].encode());
        }
        a=seats[0];t=seats[1];
        b=new Battle(seats,roll,new ArrayList<>());b.round=1;
        b.weather.start(new Climate.Setup(map,MonthDay.of(12,14),0));
    }
    private void start(Loadout... leads){start(Climate.STANDARD,leads);}
    private void sky(Weather weather,int turns,boolean blocked){
        check(b.weather.snapshot().equals(new Sky(weather,turns,blocked)),b.weather.snapshot().toString());
    }
    private static void calendar(){
        int[] days=new int[Climate.values().length];
        for(int i=1;i<=366;i++)for(var map:Climate.values())
            if(map.battle(MonthDay.from(LocalDate.ofYearDay(2024,i)))!=CLEAR)days[map.ordinal()]++;
        check(Arrays.equals(days,new int[]{0,366,366,366,366,365,10,366,366,356,0}),"366 天战斗天气转换");
        check(Climate.SNOWPOINT.battle(MonthDay.of(2,29))==CLEAR,"钻石尘");
        check(Climate.ROUTE_212.battle(MonthDay.of(4,30))==CLEAR,"多云");
        check(Climate.ROUTE_213.battle(MonthDay.of(12,31))==RAIN,"指定雨日");
    }
    private void abilityOptions(){
        check(pet(38).equip(new Profile(1,70,0,70)).profile().hidden(Roster.get(Roster.byDex(38))),"九尾日照");
        reject(()->pet(38).equip(new Profile(1,70,0,2)));
        reject(()->pet(54).equip(new Profile(1,70,0,76)));
        int base=0,forms=0;
        var available=new HashSet<Integer>();
        for(int i=0;i<Roster.ALL.size();i++){
            var species=Roster.get(i);
            if(species.dex()>Roster.PLATINUM_DEX)continue;
            var load=Loadout.defaults(i);
            int first=load.profile().ability(species),second=Profile.alternateFor(species.dex());
            available.add(first);
            if(second==0)continue;
            check(first!=second&&Profile.abilityName(second)!=null,"第二特性无效 "+species.art());
            available.add(second);
            var next=load.equip(load.profile().withAlternate(second)).equip(284);
            check(Loadout.parse(next.encode()).equals(next)&&next.profile().ability(species)==second,
                    "第二特性与携带物往返 "+species.art());
            if(species.isForm())forms++;else base++;
        }
        check(base==260&&forms==2&&available.size()==123,"第四世代普通特性覆盖");
        check(Profile.alternateFor(468)==32&&Profile.alternateFor(422)==114&&Profile.alternateFor(423)==114,
                "波克基斯天恩、无壳海兔和海兔兽引水");
        start(pet(184),pet(143));
        new Damage(b).hit(a,t,Roster.move(1),false,1,0);
        int normal=t.maxHp()-t.current().hp;
        start(second(184),pet(143));
        new Damage(b).hit(a,t,Roster.move(1),false,1,0);
        check(a.ability()==37&&normal>0&&t.maxHp()-t.current().hp>normal,"玛力露丽大力士提升物理伤害");
        System.out.println("PASS 260 个基础条目与 2 个额外形态可选第二特性，覆盖全部 123 种特性");
    }
    private void sources(){
        for(var w:List.of(SUN,RAIN,SAND,HAIL)){
            start(dog(w.move).equip(w.rock),dog());
            b.weather.move(a,w.move);sky(w,8,false);
            b.endTurn();sky(w,7,false);
            b.weather.move(a,w.move);sky(w,7,false);
            for(int i=0;i<7;i++)b.endTurn();
            sky(CLEAR,0,false);
            start(dog(w.move).equip(w.rock),dog());a.v.embargo=1;
            b.weather.move(a,w.move);sky(w,5,false);
        }
        start(Climate.ROUTE_210,pet(450),pet(382).equip(285));
        sky(SAND,0,false);
        var list=b.events.stream().filter(e->e.kind()==Kind.WEATHER).map(e->e.sky().weather()).toList();
        check(list.equals(List.of(FOG,RAIN,SAND)),"地图先于特性，速度慢者覆盖");
        b.weather.move(t,201);sky(SAND,0,false);
        b.weather.move(t,240);sky(RAIN,8,false);
        b.weather.ability(t);sky(RAIN,0,false);
        int count=b.events.size();b.weather.ability(t);
        check(count==b.events.size(),"同种永久天气不重复触发");
        b.loss(t,t.current().hp,"测试");sky(RAIN,0,false);
        b.weather.move(a,241);for(int i=0;i<5;i++)b.endTurn();sky(CLEAR,0,false);
        start(pet(459),dog());sky(HAIL,0,false);
        b.weather.move(t,258);sky(HAIL,5,false);
        start(pet(383),dog());
        a.party.add(new Player.Member(pet(25)));
        b.switchIn(a,Roster.byDex(25),false);sky(SUN,0,false);
        b.weather.move(t,240);b.switchIn(a,Roster.byDex(383),false);sky(SUN,0,false);
        System.out.println("PASS 地图日期、出入场顺序、特性覆盖、同天气、四岩石与生效回合");
    }
    private void forms(){
        start(pet(351),pet(383),pet(421),pet(25));
        var flower=b.seats[2];
        check(a.has(FIRE)&&flower.pet().isForm()&&a.current().build.equals(pet(351)),"晴天形态不改配置");
        check(b.combatStat(a,ATTACK)==a.stat(ATTACK)*3/2&&b.combatStat(a,RESIST)==a.stat(RESIST)*3/2
                &&b.combatStat(t,ATTACK)==t.stat(ATTACK),"花之礼仅加成己方");
        flower.v.suppressed=true;b.weather.sync();
        check(flower.pet().isForm()&&b.combatStat(a,ATTACK)==a.stat(ATTACK),"樱花儿变形与特性独立");
        b.weather.move(a,258);
        b.endTurn();
        check(a.has(ICE)&&a.current().hp==a.maxHp()&&!flower.pet().isForm(),"雪云形态免疫冰雹");
        b.weather.move(a,201);
        b.endTurn();
        check(a.has(NORMAL)&&a.current().hp==a.maxHp()-a.maxHp()/16,"普通形态承受沙暴");
        b.weather.move(a,240);check(a.has(WATER)&&b.percent(t,a,FIRE)==50,"雨水形态与抗性");
        t.party.add(new Player.Member(second(54)));b.switchIn(t,Roster.byDex(54),false);
        sky(RAIN,5,true);
        check(a.has(NORMAL)&&b.weather.effective()==CLEAR,"无关天气还原形态");
        b.weather.move(a,241);sky(SUN,5,true);
        b.endTurn();sky(SUN,4,true);
        b.loss(t,t.current().hp,"测试");sky(SUN,4,false);check(a.has(FIRE),"倒下恢复生效");
        a.v.suppressed=true;b.weather.sync();check(a.has(FIRE),"压制阴晴不定时维持原形态");
        b.weather.move(t,240);check(a.has(FIRE),"压制时天气改变不变形");
        a.v.suppressed=false;b.weather.sync();check(a.has(WATER),"恢复预报后重新判断天气");
        start(pet(351),pet(384),pet(382),pet(421));
        sky(RAIN,0,true);check(a.has(NORMAL)&&a.current().build.species()==Roster.byDex(351),"气闸屏蔽首发");
        var damage=new Damage(b);
        check(damage.preview(a,t,Roster.move(311))==Effectiveness.NORMAL,"气闸屏蔽时按一般属性预览气象球");
        t.v.suppressed=true;b.weather.sync();sky(RAIN,0,false);check(a.has(WATER),"压制气闸");
        check(damage.preview(a,t,Roster.move(311))==Effectiveness.RESISTED,"雨天按水属性预览气象球");
        start(Climate.ROUTE_210,pet(351),pet(94));
        check(a.has(NORMAL)&&FOG.power(Roster.move(311))==100&&FOG.ballType==NORMAL,"雾中气象球");
        check(!new Damage(b).hit(a,t,Roster.move(311),false,1,0),"雾中一般系对幽灵无效");
        check(SAND.ballType==ROCK&&RAIN.ballType==WATER&&SUN.ballType==FIRE&&HAIL.ballType==ICE,"气象球属性");
        System.out.println("PASS 屏蔽、变形、气象球、抗性、花之礼与形态还原");
    }
    private void accuracy(){
        start(Climate.ROUTE_210,dog(432),dog());
        roll.value=59;check(!b.missed(a,t,Roster.move(1)),"浓雾 59");
        roll.value=60;check(b.missed(a,t,Roster.move(1)),"浓雾 60");
        roll.value=29;check(!b.missed(a,t,Roster.move(32)),"一击必杀不吃浓雾");
        roll.value=99;check(!b.missed(a,t,Roster.move(129)),"必中不吃浓雾");
        var side=b.side(t);side.mist=side.screen=side.safe=side.reflect=side.spikes=side.toxic=2;side.rocks=true;
        b.side(a).rocks=true;t.v.sub=20;
        new Effects(b).apply(a,t,Roster.move(432),0);
        sky(CLEAR,0,false);
        check(t.stages[Player.EVA]==-1&&t.v.sub==20&&b.side(a).rocks&&!side.rocks
                &&side.mist+side.screen+side.safe+side.reflect+side.spikes+side.toxic==0,"清除浓雾穿替身，仅清目标一侧");
        start(dog(),dog());b.weather.move(a,241);roll.value=50;
        check(b.missed(a,t,Roster.move(87)),"晴天打雷命中 50");
        b.weather.move(a,240);roll.value=99;t.stage(Player.EVA,6);a.stage(Player.ACC,-6);
        t.hidden=true;t.v.forced=Roster.move(19);check(!b.missed(a,t,Roster.move(87)),"雨天打雷穿飞翔");
        t.v.forced=Roster.move(291);check(b.missed(a,t,Roster.move(87)),"打雷不穿潜水");
        t.hidden=false;t.protectedTurn=true;check(b.missed(a,t,Roster.move(87)),"打雷不穿守住");
        b.weather.move(a,258);check(b.missed(a,t,Roster.move(59)),"暴风雪不穿守住");
        t.protectedTurn=false;check(!b.missed(a,t,Roster.move(59)),"冰雹暴风雪必中");
        t.hidden=true;t.v.forced=Roster.move(19);check(b.missed(a,t,Roster.move(59)),"暴风雪不穿飞翔");
        for(var w:List.of(SAND,HAIL)){
            start(dog(),w==SAND?pet(27):pet(471));b.weather.move(a,w.move);roll.value=80;
            check(b.missed(a,t,Roster.move(1)),"沙隐或雪隐 80");
            t.v.changedType=NORMAL;b.endTurn();check(t.current().hp==t.maxHp(),"沙隐或雪隐免伤");
        }
        System.out.println("PASS 浓雾 0.6、沙隐雪隐、命中例外、守住、潜伏与清除浓雾");
    }
    private void abilities(){
        start(pet(43),pet(129),second(192),second(454));var solar=b.seats[2];var dry=b.seats[3];
        b.weather.move(a,241);
        check(b.speed(a)==a.stat(SPEED)*2&&b.speed(t)==t.stat(SPEED),"叶绿素");
        check(b.combatStat(solar,SPECIAL)==solar.stat(SPECIAL)*3/2,"太阳之力");
        b.endTurn();check(solar.current().hp==solar.maxHp()-solar.maxHp()/8&&dry.current().hp==dry.maxHp()-dry.maxHp()/8,"晴天扣血");
        b.weather.move(t,240);b.endTurn();
        check(b.speed(t)==t.stat(SPEED)*2&&dry.current().hp==dry.maxHp(),"悠游自如和干燥皮肤");
        start(second(454),pet(384));b.weather.move(t,240);a.current().hp=1;
        check(!new Damage(b).hit(t,a,Roster.move(55),false,1,0)&&a.current().hp==1+a.maxHp()/4,"气闸不屏蔽吸水");
        start(Climate.ROUTE_215,second(272),pet(490));a.current().hp=2;t.current().status="剧毒";
        b.endTurn();check(a.current().hp==2+a.maxHp()/16&&t.current().status.isEmpty()&&t.current().hp==t.maxHp(),"雨盘、湿润之躯");
        start(Climate.ROUTE_217,second(361),second(35));a.current().hp=2;
        b.endTurn();check(a.current().hp==2+a.maxHp()/16&&t.current().hp==t.maxHp(),"冰冻之躯、魔法防守");
        start(pet(470),dog());b.weather.move(t,241);
        check(!b.status(a,"中毒",true)&&!b.status(t,"冰冻",true),"叶子防守与晴天防冻");
        a.current().hp=5;new Effects(b).apply(a,a,Roster.move(156),0);
        check(a.current().sleep==0&&a.current().hp==5,"黑白规则晴天叶子防守挡睡觉");
        b.format=Format.PLATINUM;
        new Effects(b).apply(a,a,Roster.move(156),0);
        check(a.current().sleep==2&&a.current().hp==a.maxHp(),"白金规则叶子防守不挡睡觉");
        start(pet(248),dog());check(b.combatStat(a,RESIST)==a.stat(RESIST)*3/2,"沙暴岩石特防");
        check(SAND.damage(ROCK)==1&&HAIL.damage(ICE)==1&&SUN.damage(FIRE)==1.5&&SUN.damage(WATER)==.5
                &&RAIN.damage(FIRE)==.5&&RAIN.damage(WATER)==1.5,"伤害倍率");
        for(var w:Weather.values()){
            int amount=w==SUN?80:w==CLEAR?60:30;
            check(w.recovery(120)==amount&&w.power(Roster.move(76))==(amount==30?60:120),"天气回复与日光束");
        }
        System.out.println("PASS 天气伤害、速度、回复、免疫、状态和第二普通特性");
    }
    private State state;
    private void room(){
        var room=new Room("22222",2);
        var x=new Player("甲",s->state=State.decode(s));var y=new Player("乙",s->{});
        room.join(x);room.join(y);
        String[] map={"CLIMATE","4"};
        reject(()->room.command(y,map));room.command(x,map);
        x.configure(dog().encode()+";"+pet(450).encode()+";"+pet(351).encode());
        y.configure(dog().encode()+";"+pet(382).encode()+";"+pet(459).encode());
        room.command(x,new String[]{"READY","1"});reject(()->room.command(x,map));
        room.command(y,new String[]{"READY","1"});
        check(state.sky().weather()==FOG&&state.sky().turns()==0,"浓雾地图对战");
        room.command(x,new String[]{"SWAP","1",""+Roster.byDex(450)});
        room.command(y,new String[]{"SWAP","1",""+Roster.byDex(382)});
        check(state.sky().weather()==SAND&&state.sky().turns()==0,"同时换人慢者覆盖");
        x.current().hp=y.current().hp=1;
        x.current().status=y.current().status="中毒";
        room.command(x,new String[]{"ACT","2","0","1"});
        room.command(y,new String[]{"ACT","2","0","0"});
        check(state.phase()==Phase.REPLACE,"双倒下补位");
        room.command(x,new String[]{"REPLACE","2","1",""+Roster.byDex(351)});
        room.command(y,new String[]{"REPLACE","2","1",""+Roster.byDex(459)});
        check(state.sky().weather()==HAIL&&state.self().pet().has(ICE)&&state.self().species()==Roster.byDex(351)
                &&state.equals(State.decode(state.encode())),"补位形态和快照");
        System.out.println("PASS 地图权限、同时换人、补位和快照往返");
    }
    public static void main(String[] args){
        var test=new WeatherTest();
        calendar();test.abilityOptions();test.sources();test.forms();test.accuracy();test.abilities();test.room();
    }
}
