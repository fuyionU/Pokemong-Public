package arena.server;

import arena.model.*;
import java.util.*;
import static arena.model.Format.*;
import static arena.model.HeldItem.*;
import static arena.model.Roster.*;
import static arena.model.Roster.Element.*;
import static arena.model.Training.Stat.*;

/** 固定命中、暴击和伤害乱数，隔离第五世代道具效果。 */
public final class UnovaItemTest {
    private Player p,t;
    private Battle b;
    private static void check(boolean ok,String label){if(!ok)throw new AssertionError(label);}
    private static Loadout pet(int dex,int item){return Loadout.defaults(byDex(dex)).equip(item);}
    private void setup(int... dex){
        var seats=new Player[dex.length];
        for(int i=0;i<dex.length;i++){
            var a=seats[i]=new Player("训练"+i,s->{});
            a.slot=i;a.configure(pet(dex[i],0).encode());a.v.suppressed=true;
        }
        p=seats[0];t=seats[1];
        b=new Battle(seats,new Random(){public int nextInt(int bound){return 37%bound;}},new ArrayList<>());
        b.round=1;
    }
    private static void bench(Player a,int dex){a.party.add(new Player.Member(byDex(dex)));}
    private static void select(Player a,int id,int target,int reserve){
        a.current().moves=List.of(move(id));a.current().pp=new int[]{move(id).uses()};
        a.order=new Player.Order(0,target,reserve);
    }
    private int strike(Move move){
        var m=t.current();int before=m.hp;
        new Damage(b).hit(p,t,move,false,1,0);
        return before-m.hp;
    }
    private int strike(int id){return strike(move(id));}
    private void gems(){
        Set<Element> types=EnumSet.noneOf(Element.class);
        for(int id=538;id<=564;id++){
            var item=HeldItem.get(id);
            check(item.implemented()&&item.fling()==(id<548?new int[]{40,30,60,10,10,10,30,30,30,30}[id-538]:0),"投掷 "+id);
            for(var format:Format.values()){
                boolean banned=!format.gen5Mechanics()||format==BW_OU&&gem(id);
                check(format.bannedItem(id)==banned,"道具禁表 "+format+" "+id);
            }
            if(!gem(id))continue;
            check(types.add(item.boost()),"重复宝石属性");
            int target=item.boost()==GHOST?134:143;
            var m=new Move("测试",move(55).effect(),60,0,10,"",55,item.boost(),Category.SPECIAL,100);
            setup(25,target);int plain=strike(m);
            setup(25,target);p.hold(id);int boosted=strike(m);
            check(plain>0&&boosted>plain&&p.item()==0&&p.current().consumed==id,"宝石增伤 "+id+" "+plain+" "+boosted);
            setup(25,target);p.hold(id);t.protectedTurn=true;
            check(strike(m)==0&&p.item()==id,"保护不消耗 "+id);
        }
        check(types.size()==17,"属性宝石覆盖");
        setup(25,143);p.hold(556);int boosted=strike(512);
        setup(25,143);int empty=strike(512);
        check(boosted>empty*1.35&&boosted<empty*1.6,"飞行宝石先于杂技空手判定");
        setup(25,143);p.hold(564);
        check(strike(49)==20&&p.item()==0,"固定伤害保持不变");
        setup(25,143);p.hold(549);
        check(strike(374)==0&&p.item()==549,"宝石不可投掷");
        p.v.magicRoom=true;strike(55);check(p.current().item==549,"魔法空间禁止消耗");
        setup(25,143);p.hold(549);p.v.suppressed=false;p.v.ability=96;strike(55);
        check(p.item()==549,"一般皮肤后按实际属性判定");
        setup(25,143,25,143);p.hold(549);select(p,57,1,-1);
        b.play(List.of(p),1);
        check(p.item()==0&&t.current().hp==b.seats[3].current().hp&&t.current().hp<t.maxHp(),"群攻只消耗一次且两端生效");
        check(b.events.stream().filter(e->e.text().contains("水之宝石")).count()==1,"群攻消耗事件唯一");
        System.out.println("PASS 17 种属性宝石、群攻、杂技、属性变化、固定伤害、保护、投掷与赛制限制");
    }
    private void passive(){
        check(HeldItem.get(EVIOLITE).matches(113)&&!HeldItem.get(EVIOLITE).matches(242)&&
                !HeldItem.get(EVIOLITE).matches(625),"进化按第五世代截止");
        setup(113,143);
        int def=p.stat(DEFENSE),sp=p.stat(RESIST);
        p.hold(EVIOLITE);check(p.stat(DEFENSE)==def*3/2&&p.stat(RESIST)==sp*3/2,"进化奇石两防");
        p.v.embargo=1;check(p.stat(DEFENSE)==def,"查封");
        setup(132,113);p.hold(EVIOLITE);check(p.transform(t)&&p.stat(DEFENSE)==t.stat(DEFENSE),"变身使用原种类");
        setup(25,143);int heavy=strike(67);
        setup(25,143);t.hold(FLOAT_STONE);int light=strike(67);
        check(light<=heavy,"轻石重量");
        setup(25,9);heavy=strike(67);setup(25,9);t.hold(FLOAT_STONE);
        check(strike(67)<heavy,"轻石跨重量区间");
        setup(25,143);t.hold(ROCKY_HELMET);strike(24);
        check(p.current().hp==p.maxHp()-2*(p.maxHp()/6),"每次接触反伤");
        setup(25,143);t.hold(ROCKY_HELMET);p.v.suppressed=false;p.v.ability=98;strike(1);
        check(p.current().hp==p.maxHp(),"魔法防守");
        setup(25,143);t.hold(ROCKY_HELMET);p.current().hp=t.current().hp=1;strike(1);
        check(!p.alive()&&!t.alive()&&b.losingSide==p.team(),"凸凸头盔双方同归");
        setup(25,143);p.hold(BINDING_BAND);b.bind(p,t,move(20));p.hold(0);b.endTurn();
        check(t.current().hp==t.maxHp()-t.maxHp()/8,"紧绑束带在施加时记录");
        System.out.println("PASS 进化奇石、轻石、凸凸头盔连续反伤及胜负、紧绑束带");
    }
    private void immunity(){
        setup(25,143);t.hold(AIR_BALLOON);select(p,89,1,-1);p.order=null;
        check(b.matchups(p).get(0).moves().get(0)==State.Effectiveness.IMMUNE&&t.item()==AIR_BALLOON,"气球预览");
        check(!b.grounded(t)&&strike(89)==0&&t.item()==AIR_BALLOON,"气球免疫地面");
        t.v.sub=30;strike(49);
        check(t.v.sub==10&&t.item()==0&&t.current().consumed==0&&t.v.pickupOrder==0,"替身击破气球且不回收");
        setup(25,143);t.hold(AIR_BALLOON);b.gravity=2;
        check(b.grounded(t)&&strike(89)>0&&t.item()==0,"重力压住气球");
        setup(25,143);t.hold(AIR_BALLOON);b.side(t).spikes=3;b.side(t).toxic=2;b.deploy(t);
        check(t.current().hp==t.maxHp()&&t.current().status.isEmpty(),"气球绕过撒菱与毒菱");
        setup(25,227);t.hold(RING_TARGET);
        check(!b.grounded(t)&&b.percent(p,t,GROUND)==200,"标靶保留第二属性弱点和离地状态");
        t.v.suppressed=false;t.v.ability=26;
        check(b.percent(p,t,GROUND)==0,"标靶不能消除飘浮");
        p.v.suppressed=false;p.v.ability=104;
        check(b.percent(p,t,GROUND)==200,"标靶配合破格");
        t.hold(AIR_BALLOON);check(b.percent(p,t,GROUND)==0,"破格不能击破气球");
        setup(25,94);t.hold(RING_TARGET);check(b.percent(p,t,NORMAL)==100,"标靶移除幽灵免疫");
        System.out.println("PASS 气球预览与入场、替身、重力、标靶、破格和飘浮");
    }
    private void triggers(){
        for(int id:new int[]{ABSORB_BULB,CELL_BATTERY}){
            int move=id==ABSORB_BULB?55:84;
            int slot=(id==ABSORB_BULB?SPECIAL:ATTACK).ordinal();
            setup(25,143);t.hold(id);t.v.sub=100;strike(move);
            check(t.item()==id&&t.stages[slot]==0,"替身不触发 "+id);
            t.v.sub=0;t.stages[slot]=6;strike(move);
            check(t.item()==id,"满级不消耗 "+id);
            t.stages[slot]=0;strike(move);
            check(t.item()==0&&t.stages[slot]==1&&t.current().consumed==id,"受击提升 "+id);
            setup(25,143);t.hold(id);t.v.suppressed=false;t.v.ability=126;strike(move);
            check(t.item()==0&&t.stages[slot]==-1,"唱反调 "+id);
        }
        setup(25,143);t.hold(RED_CARD);strike(49);check(t.item()==RED_CARD,"无后备不消耗红牌");
        bench(p,10);p.v.rooted=true;strike(49);check(t.item()==0&&p.active==0,"扎根阻止红牌换人");
        setup(25,143);bench(p,10);t.hold(RED_CARD);p.hold(270);var old=p.current();
        select(p,24,1,-1);b.play(List.of(p),1);
        check(t.item()==0&&p.active==1&&old.hp==old.build.stat(HP),"红牌在最后一击后、生命宝珠前换人");
        setup(25,143);bench(t,10);bench(p,7);t.hold(EJECT_BUTTON);var prev=t.current();
        select(p,369,1,byDex(7));select(t,49,0,byDex(10));b.play(List.of(p,t),1);
        check(prev.item==0&&t.active==1&&p.active==0&&p.current().hp==p.maxHp(),"逃脱按键阻止折返，替补不继承行动");
        setup(25,143);bench(t,10);t.hold(EJECT_BUTTON);p.v.suppressed=false;p.v.ability=125;strike(84);
        check(t.active==0&&t.item()==EJECT_BUTTON,"强行招式不触发逃脱按键");
        setup(25,143);bench(t,10);t.hold(EJECT_BUTTON);select(p,525,1,-1);b.play(List.of(p),1);
        check(t.active==1&&t.party.get(0).item==EJECT_BUTTON,"龙尾优先");
        setup(25,143,25,134);var fast=b.seats[3];
        for(var holder:List.of(t,fast)){holder.hold(EJECT_BUTTON);bench(holder,10);}
        select(p,57,1,-1);b.play(List.of(p),1);
        check(fast.active==1&&t.active==0&&t.item()==EJECT_BUTTON,"群攻仅触发最快者");
        System.out.println("PASS 球根、充电电池、红牌和逃脱按键的连击、强行、折返、强制换人与双打竞争");
    }
    private void room(){
        var room=new Room("04321",2);
        var a=new Player("甲",s->State.decode(s));var z=new Player("乙",s->State.decode(s));
        room.join(a);room.join(z);room.random.setSeed(5);
        room.command(a,new String[]{"TEAM",pet(235,0).put(0,49).encode()});
        room.command(z,new String[]{"TEAM",Loadout.encodeParty(List.of(pet(143,EJECT_BUTTON),pet(10,0),pet(7,0)))});
        for(var player:List.of(a,z))room.command(player,new String[]{"READY","1"});
        room.command(z,new String[]{"ACT","1","0","0",""+byDex(7)});
        room.command(a,new String[]{"ACT","1","0","1"});
        check(z.active==2&&z.party.get(0).item==0,"按键按房间指定后备换人");
        System.out.println("PASS 房间指令预选逃脱按键接替者，快照可读");
    }
    public static void main(String[] args){
        var test=new UnovaItemTest();
        test.gems();test.passive();test.immunity();test.triggers();test.room();
    }
}
