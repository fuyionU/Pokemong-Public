package arena.server;

import arena.model.*;
import java.util.*;
import static arena.model.Roster.*;
import static arena.model.Roster.Element.*;
import static arena.model.Training.Stat.*;
import static arena.model.Format.*;

/** 按真实图鉴与两类赛制检查普通特性。固定随机数覆盖触发边界，换人使用真实队员。 */
public final class OrdinaryAbilityTest {
    private static void check(boolean ok,String what){if(!ok)throw new AssertionError(what);}
    private static Loadout base(int dex){return Loadout.defaults(byDex(dex));}
    private static Loadout second(int dex){
        var b=base(dex);
        int id=Profile.alternateFor(get(b.species()));
        check(id>0,"没有第二普通特性 "+dex);
        return b.equip(b.profile().withAlternate(id));
    }
    private void catalogue(){
        int species=0,slots=0,forms=0,affected=0;
        var ids=new HashSet<Integer>();
        var added=Set.of(9,16,28,30,36,38,42,53,61,71,85,96,100,108,111,112,116,123);
        for(int i=0;i<ALL.size();i++){
            var pet=get(i);
            var b=Loadout.defaults(i);
            int first=Profile.traits(pet).ability(),second=Profile.alternateFor(pet);
            if(!pet.isForm()){
                species++;
                if(added.contains(first)||added.contains(second))affected++;
            }
            check(first!=second&&first>0,pet.art());
            for(int id:new int[]{first,second}){
                if(id==0)continue;
                var set=b.equip(b.profile().withAlternate(id==first?0:id));
                check(set.profile().ability(pet)==id&&!set.profile().hidden(pet),"普通槽 "+pet.art());
                check(Loadout.parse(set.encode()).equals(set),"编码 "+pet.art());
                String help=Profile.abilityHelp(id);
                check(!help.isBlank()&&!help.contains("尚未")&&!help.contains("暂无"),"说明 "+id);
                if(pet.isForm())forms++;else{slots++;ids.add(id);}
            }
        }
        check(species==649&&slots==1004&&ids.size()==149&&affected==106,"全国普通特性数");
        check(!DPP.problem(second(50)).isEmpty()&&PLATINUM.problem(second(50)).isEmpty(),"沙穴原有赛制限制");
        System.out.println("PASS 649 只共 1004 个普通槽、149 种特性与其他形态 "+forms+" 个普通槽");
    }
    private Battle field;
    private Player a,t;
    private int roll;
    private void setup(Format format,Loadout... sets){
        roll=37;
        var seats=new Player[sets.length];
        for(int i=0;i<seats.length;i++){
            Player p=seats[i]=new Player("测试"+i,s->{});
            p.slot=i;p.configure(sets[i].encode());
        }
        a=seats[0];t=seats[1];
        field=new Battle(seats,new Random(){public int nextInt(int bound){return roll%bound;}},new ArrayList<>());
        field.round=1;field.format=format;field.weather.start(Climate.Setup.DEFAULT);field.refresh();
    }
    private void bench(Player p,int dex){p.party.add(new Player.Member(byDex(dex)));}
    private int hit(int move){
        int before=t.current().hp;
        new Damage(field).hit(a,t,move(move),false,1,0);
        return before-t.current().hp;
    }
    private void effect(int move){new Effects(field).apply(a,t,move(move),0);}
    private boolean log(String word){return field.events.stream().anyMatch(e->e.text().contains(word));}
    private void contact(){
        for(int dex:new int[]{25,29,126}){
            String status=dex==25?"麻痹":dex==29?"中毒":"灼伤";
            setup(FREE,base(235),base(dex));
            roll=30;hit(1);check(a.current().status.isEmpty(),"接触概率上界");
            roll=29;hit(55);check(a.current().status.isEmpty(),"远程攻击");
            t.v.sub=1;hit(1);check(a.current().status.isEmpty(),"替身拦截接触");
            t.current().hp=1;hit(1);check(a.current().status.equals(status),"濒死仍触发 "+status);
            setup(FREE,base(235),base(dex));t.v.suppressed=true;roll=1;
            hit(1);check(a.current().status.isEmpty(),"压制接触特性");
        }
        setup(FREE,base(132),base(25));roll=1;hit(1);check(a.current().status.isEmpty(),"柔软挡静电");
        setup(FREE,base(81),base(29));roll=1;hit(1);check(a.current().status.isEmpty(),"钢属性挡毒刺");
        setup(FREE,base(63),base(25));roll=1;hit(1);
        check(a.current().status.equals("麻痹")&&t.current().status.equals("麻痹"),"同步反射接触特性");
        for(Format format:List.of(FREE,PLATINUM)){
            setup(format,base(235),base(63));effect(92);
            check(a.current().status.equals(format==FREE?"剧毒":"中毒")&&t.current().status.equals("剧毒"),"同步反射剧毒");
            setup(format,base(235),base(63));a.current().status="灼伤";effect(375);
            check(t.current().status.equals("灼伤")&&a.current().status.isEmpty()==(format==FREE),"精神转移与同步");
            setup(format,base(235),base(63));effect(147);check(a.current().status.isEmpty(),"不反射睡眠");
            setup(format,base(235),base(63));t.hold(273);field.endTurn();check(a.current().status.isEmpty(),"道具不反射");
            setup(format,base(63),base(63));effect(86);check(a.current().status.equals("麻痹")&&log("同步"),"同步不循环");
        }
        setup(FREE,base(235),base(10));hit(252);check(!t.flinched,"鳞粉阻挡击掌奇袭");
        a.v.ability=104;hit(252);check(t.flinched,"破格绕过鳞粉");
        System.out.println("PASS 静电、毒刺、火焰之躯、同步、鳞粉、压制与替身");
    }
    private void entry(){
        setup(FREE,base(137),base(130));
        check(a.ability()==22&&t.stages[ATTACK.ordinal()]==-1&&log("复制"),"复制威吓并触发");
        bench(a,25);field.switchIn(a,byDex(25),false);
        check(a.ability()==9,"复制离场清除");
        setup(FREE,base(137),base(493),base(25),base(113));
        check(a.ability()==30,"复制排除多属性和队友");
        a.current().status="睡眠";a.current().sleep=2;a.current().externalSleep=true;
        bench(a,7);var old=a.current();field.switchIn(a,byDex(7),true);
        check(old.sleep==0&&!old.externalSleep&&old.status.isEmpty(),"接棒时自然回复");
        setup(FREE,base(235),base(113));bench(t,25);old=t.current();old.status="剧毒";old.poison=4;effect(46);
        check(old.status.isEmpty()&&old.poison==0,"吹飞时自然回复");
        setup(FREE,base(235),base(113));bench(t,25);old=t.current();old.status="中毒";effect(380);
        field.switchIn(t,byDex(25),false);check(old.status.equals("中毒"),"压制自然回复");
        for(Format format:List.of(FREE,PLATINUM)){
            setup(format,base(137),base(493));check(a.ability()==36,"不能复制多属性");
            bench(t,25);field.switchIn(t,byDex(25),false);
            check(a.ability()==(format==FREE?36:9),"不同世代复制时机");
        }
        setup(FREE,second(96),base(235),base(235),base(235));
        t.current().moves=List.of(move(68),move(237));field.seats[3].current().moves=List.of(move(12),move(85));
        field.events.clear();field.abilities.enter(a);
        check(log("预知梦")&&log(move(12).name())&&!log(move(68).name()),"跨席选最高威力");
        setup(PLATINUM,base(493),base(235));a.hold(298);field.weather.sync();
        check(a.has(FIRE)&&!a.has(NORMAL)&&a.view().current().pet().has(FIRE),"多属性石板形态");
        System.out.println("PASS 复制、自然回复、预知梦、多属性与赛制分支");
    }
    private void trapping(){
        setup(FREE,base(81),base(227));bench(t,25);
        check(t.trapped&&t.conditions.contains("磁力"),"飞行钢也被磁力限制");
        try{t.requestSwap(byDex(25));throw new AssertionError("绕过普通换人限制");}
        catch(IllegalArgumentException expected){}
        t.hold(295);field.refresh();t.requestSwap(byDex(25));check(!t.trapped,"美丽空壳");
        t.hold(0);t.v.changedType=WATER;field.refresh();check(!t.trapped,"改变属性后脱离磁力");
        setup(FREE,second(50),base(94),base(25),base(235));
        check(!t.trapped&&!field.seats[2].trapped&&field.seats[3].trapped,"沙穴区分飘浮和队友");
        field.gravity=1;field.refresh();check(t.trapped,"重力压回地面");
        field.gravity=0;t.hold(278);field.refresh();check(t.trapped,"黑色铁球接地");
        a.v.suppressed=true;field.refresh();check(!t.trapped,"压制解除限制");
        setup(FREE,base(235).put(0,369),second(50));bench(a,7);check(a.trapped,"接地者被限制");
        a.order=new Player.Order(0,1,byDex(7));field.play(List.of(a),1);
        check(a.pet().dex()==7,"沙穴不能拦截急速折返");
        System.out.println("PASS 磁力、沙穴、双打接地、换人招式和美丽空壳");
    }
    private void damage(){
        setup(FREE,base(235),base(352));t.v.sub=1;hit(55);check(t.v.changedType==null,"替身不变色");
        hit(55);check(t.has(WATER)&&!t.has(NORMAL)&&field.percent(a,t,ELECTRIC)==200,"变色影响相克");
        check(t.view().current().traits().type()==WATER,"公开变色");
        bench(t,25);field.switchIn(t,byDex(25),false);field.switchIn(t,byDex(352),false);
        check(t.has(NORMAL),"变色换下清除");
        hit(248);check(t.has(NORMAL),"预知未来发动时不变色");field.round=3;field.endTurn();
        check(t.has(PSYCHIC),"预知未来命中时变色");
        for(int dex:new int[]{122,323}){
            int id=dex==122?247:55;
            setup(FREE,base(235),second(dex));int reduced=hit(id);
            setup(FREE,base(235),second(dex));a.v.ability=104;int normal=hit(id);
            check(normal>reduced&&Math.abs(3*normal-4*reduced)<=3,"过滤与坚硬岩石只减一次 "+dex);
            setup(FREE,base(235),second(dex));check(hit(69)==50,"不减少固定伤害");
            setup(FREE,base(235),second(dex));int plain=hit(33);t.v.suppressed=true;
            check(hit(33)==plain,"不减少普通伤害");
        }
        setup(FREE,base(235),second(436));int fire=hit(53);t.current().hp=t.maxHp();a.v.ability=104;
        check(hit(53)>fire,"耐热减火招与破格");
        t.current().hp=t.maxHp();t.current().status="灼伤";field.endTurn();
        check(t.maxHp()-t.current().hp==t.maxHp()/16,"耐热减灼伤");
        setup(FREE,base(235),base(352));a.v.ability=96;a.current().moves=List.of(move(55),move(85),move(311),move(237));
        t.v.changedType=GHOST;var preview=field.matchups(a);
        check(preview.get(0).moves().get(0)==State.Effectiveness.IMMUNE&&hit(55)==0&&!log("变色"),"一般皮肤免疫与预览");
        check(a.view().current().moves().get(0).type()==NORMAL&&a.current().moves.get(0).type()==WATER,"只改变选招显示");
        a.v.suppressed=true;check(hit(55)>0&&t.has(WATER)&&a.view().current().moves().get(0).type()==WATER,"胃液取消一般皮肤");
        setup(FREE,second(300),base(50));effect(86);check(t.current().status.equals("麻痹"),"一般皮肤电磁波绕过地面免疫");
        setup(FREE,second(300),base(94));effect(86);check(t.current().status.isEmpty(),"一般皮肤电磁波不影响幽灵");
        for(Format format:List.of(FREE,PLATINUM)){
            setup(format,second(300),base(235));field.weather.move(t,240);
            check(new Damage(field).attackType(a,move(311))==(format==FREE?WATER:NORMAL),"气象球世代规则");
        }
        System.out.println("PASS 变色、延迟伤害、过滤、坚硬岩石、耐热、一般皮肤与预览");
    }
    private void order(){
        setup(FREE,base(486),base(235));int speed=a.neutral(SPEED),atk=a.neutral(ATTACK);
        for(int i=0;i<5;i++){
            check(field.speed(a)==speed/2&&field.combatStat(a,ATTACK)==atk/2&&a.stat(SPECIAL)==a.neutral(SPECIAL),"慢启动第 "+(i+1)+" 回合");
            field.endTurn();
        }
        check(field.speed(a)==speed&&a.stat(ATTACK)==atk&&log("慢启动结束"),"第五次回合末恢复");
        bench(a,25);field.switchIn(a,byDex(25),false);field.switchIn(a,byDex(486),false);
        check(a.slowStart()&&a.v.slowStartTurns==0,"重新登场计时");
        effect(285);check(t.slowStart()&&!a.slowStart()&&field.speed(a)==speed,"交换慢启动");
        effect(380);check(!t.slowStart(),"压制慢启动");
        for(int trick:new int[]{0,3}){
            setup(FREE,second(302),base(143));field.trick=trick;
            a.current().moves=List.of(move(33));t.current().moves=List.of(move(33));
            a.order=new Player.Order(0,1);t.order=new Player.Order(0,0);field.play(List.of(a,t),1);
            int first=field.events.stream().filter(e->e.kind()==State.Kind.ACTION).findFirst().orElseThrow().from();
            check(first==1,"慢出在空间内外都后行动");
        }
        setup(FREE,second(302),base(143));a.hold(217);roll=1;
        check(ItemEffects.priority(a,field)==1,"先制之爪优先于慢出");
        for(Format format:List.of(PLATINUM,FREE)){
            setup(format,base(235),base(235));a.v.ability=86;a.boost(SPEED,1);
            check(a.stages[5]==(format==FREE?2:1)&&a.stat(SPEED)==2*a.neutral(SPEED),"单纯记录与计算");
        }
        System.out.println("PASS 慢启动、慢出、戏法空间、先制之爪与单纯");
    }
    private void interactions(){
        setup(FREE,base(235),base(149));hit(252);check(!t.flinched,"精神力防畏缩");
        a.v.ability=104;hit(252);check(t.flinched,"破格绕过精神力");
        setup(FREE,base(235),base(143).equip(158));t.v.ability=60;
        a.current().hp-=50;hit(450);check(t.item()==158,"黏着保护树果");
        a.v.ability=104;hit(450);
        check(t.item()==0&&a.current().hp>a.maxHp()-50&&t.current().consumed==0,"破格虫咬不留捡拾记录");
        for(Format format:List.of(FREE,PLATINUM)){
            setup(format,base(235),base(235));t.v.ability=25;
            check((hit(424)==0)==format.houseRules(),"火焰牙与神奇守护");
            setup(format,base(235),base(235));t.v.ability=102;field.weather.move(a,241);effect(281);
            check(t.v.yawn==0,"叶子防守阻挡哈欠");
            t.current().hp--;new Effects(field).apply(t,t,move(156),0);
            check(t.current().status.isEmpty()==format.houseRules(),"叶子防守与睡觉");
            setup(format,base(235),base(235));a.v.ability=92;hit(167);
            var hits=field.events.stream().filter(e->e.kind()==State.Kind.DAMAGE).map(e->-e.change()).toList();
            check(hits.size()==3&&hits.get(0)<hits.get(1)&&hits.get(1)<hits.get(2),"三连踢三段递增");
        }
        System.out.println("PASS 破格、精神力、黏着、神奇守护、叶子防守与三连踢");
    }
    private void residual(){
        for(String s:List.of("麻痹","睡眠","剧毒","冰冻","灼伤","中毒")){
            setup(FREE,base(11),base(235));roll=0;a.current().status=s;a.current().poison=3;
            if(s.equals("睡眠")){a.current().sleep=2;a.current().externalSleep=true;a.v.nightmare=true;}
            field.endTurn();
            check(a.current().status.isEmpty()&&a.current().poison==0&&a.current().sleep==0&&!a.current().externalSleep
                    &&!a.v.nightmare&&a.current().hp==a.maxHp(),"蜕皮先于异常伤害 "+s);
        }
        setup(PLATINUM,base(11),base(235));a.current().status="麻痹";roll=30;field.endTurn();
        check(!a.current().status.isEmpty(),"历史蜕皮 30% 边界");roll=29;field.endTurn();check(a.current().status.isEmpty(),"历史蜕皮触发");
        setup(FREE,base(491),base(235),base(491),second(35));
        t.v.yawn=field.round;
        for(var p:List.of(a,field.seats[3])){p.current().status="睡眠";p.current().sleep=3;}
        field.endTurn();check(t.maxHp()-t.current().hp==2*(t.maxHp()/8)&&a.current().hp==a.maxHp()
                &&field.seats[3].current().hp==field.seats[3].maxHp(),"双梦魇、哈欠、魔法防守及友军");
        setup(FREE,base(491),base(11));roll=0;t.current().sleep=2;t.current().status="睡眠";
        field.endTurn();check(t.current().hp==t.maxHp(),"蜕皮先解除梦魇");
        setup(FREE,base(52),base(235).equip(158),base(216),base(25).equip(155));
        field.eat(t);field.eat(field.seats[3]);field.endTurn();
        check(a.item()==155&&field.seats[2].item()==158&&t.current().consumed==0&&t.current().harvest==0,"速度顺序各取一件且从最后开始");
        setup(FREE,base(235).equip(158),base(52));field.eat(a);effect(278);field.endTurn();
        check(a.item()==158&&t.item()==0,"回收利用不复制");
        setup(FREE,base(235).equip(158),base(52));field.eat(a);bench(a,25);field.switchIn(a,byDex(25),false);
        field.switchIn(a,byDex(235),false);field.endTurn();check(t.item()==0,"离场后重返不捡拾");
        setup(FREE,base(235).equip(158),base(52));field.eat(a);a.current().hp=0;field.endTurn();
        check(t.item()==0,"倒下者无道具可捡");
        setup(FREE,base(52).equip(158),base(235));field.eat(a);field.endTurn();check(a.item()==0,"不可捡自己消耗的道具");
        setup(FREE,base(235).equip(158),base(52).equip(155));field.eat(a);field.endTurn();t.hold(0);field.endTurn();
        check(t.item()==0,"捡拾不过回合");
        setup(PLATINUM,base(235).equip(158),base(52));field.eat(a);field.endTurn();check(t.item()==0,"白金无战内捡拾");
        setup(FREE,base(235).equip(158),base(52));a.v.ability=139;field.eat(a);field.weather.move(a,241);field.endTurn();
        check(t.item()==158&&a.item()==0,"捡拾快于收获时不复制树果");
        setup(FREE,base(235).equip(158),base(216));a.v.ability=139;field.eat(a);field.weather.move(a,241);field.endTurn();
        check(t.item()==0&&a.item()==158,"收获快于捡拾时不复制树果");
        for(Format format:List.of(FREE,PLATINUM)){
            setup(format,base(52),base(235));roll=10;field.abilities.rewards(a);check(a.item()==0,"捡拾赛后上界");
            roll=9;field.abilities.rewards(a);check(a.item()==79&&a.current().build.itemId()==0,"赛后捡拾");
            try{base(52).equip(79);throw new AssertionError("赛后物品不能报名");}catch(IllegalArgumentException expected){}
            a.reset();check(a.item()==0,"重赛清空临时奖励");
        }
        System.out.println("PASS 蜕皮、梦魇、战中与赛后捡拾、离场和回收竞争");
    }
    static void network(int port)throws Exception{
        try(var c=new TcpTest.Client(port);var d=new TcpTest.Client(port)){
            c.send("CREATE 普通甲 2");String code=c.until(s->true).code();
            d.send("JOIN 普通乙 "+code);d.until(s->s.units().size()==2);
            var skitty=second(300).put(0,85);
            c.send("TEAM "+skitty.encode()+";"+base(7).encode());c.send("READY 1");
            d.send("TEAM "+second(50).put(0,182).encode());d.send("READY 1");
            var s=c.until(v->v.phase()==State.Phase.BATTLE);d.until(v->v.phase()==State.Phase.BATTLE);
            var member=s.self().current();
            check(member.trapped()&&member.conditions().contains("沙穴"),"TCP 沙穴");
            check(member.moves().get(0).type()==NORMAL&&member.usable(0)&&member.build().equals(skitty)
                    &&s.matchups().get(0).moves().get(0)==State.Effectiveness.NORMAL,"TCP 一般皮肤与地面相克");
            c.reject("SWAP 1 "+byDex(7));
            c.send("ACT 1 0 1");d.send("ACT 1 0 1");
            for(var client:List.of(c,d))check(client.until(v->v.round()==2).at(0).current().trapped(),"TCP 换人拦截");
        }
        System.out.println("PASS TCP 第二普通特性、一般皮肤属性预览、沙穴和换人拦截");
    }
    public static void main(String[] args){
        var test=new OrdinaryAbilityTest();
        test.catalogue();test.contact();test.entry();test.trapping();test.damage();test.order();test.interactions();test.residual();
    }
}
