package arena.server;

import arena.model.*;
import static arena.model.Training.Stat.*;
import static arena.model.Roster.Element.*;
import static arena.model.State.Phase.*;
import java.util.List;

/** 用真实房间指令核对持有物。固定伤害和无伤害招式用来隔离伤害浮动。 */
public class ItemTest {
    private Room room;
    private State view;
    private Player a,b;
    private static Loadout pet(int dex,int item){
        return Loadout.defaults(Roster.byDex(dex)).equip(item);
    }
    private static Loadout sketch(int item,int move){
        return pet(235,item).put(0,move);
    }
    private static void check(boolean ok,String why){
        if(!ok)throw new AssertionError(why);
    }
    private static void reject(Runnable command){
        try{command.run();throw new AssertionError("非法操作未被拒绝");}
        catch(IllegalArgumentException expected){}
    }
    private void setup(Loadout first,Loadout second,Loadout... reserve){
        room=new Room("84525",2);
        room.random.setSeed(0);
        a=new Player("甲",s->view=State.decode(s));
        b=new Player("乙",s->{});
        room.join(a);room.join(b);
        String tail=reserve.length==0?"":";"+Loadout.encodeParty(List.of(reserve));
        room.command(a,new String[]{"TEAM",first.encode()+tail});
        room.command(b,new String[]{"TEAM",second.encode()});
        for(Player p:List.of(a,b))room.command(p,new String[]{"READY","1"});
        check(view.phase()==BATTLE,"未开战");
    }
    private void act(Player p,int slot){
        boolean self=!p.exhausted()&&p.current().moves.get(slot).ally();
        room.command(p,new String[]{"ACT",""+view.round(),""+slot,""+(self?p.slot:1-p.slot)});
    }
    private void swap(int dex){
        room.command(a,new String[]{"SWAP",""+view.round(),""+Roster.byDex(dex)});
        act(b,3);
    }
    private void catalog(){
        check(HeldItem.ALL.size()==214,"道具数量");
        check(HeldItem.ALL.stream().filter(i->i.usage().equals("对战效果")).count()==122,"对战分类");
        check(HeldItem.ALL.stream().filter(HeldItem::implemented).count()==126,"已接入效果数量");
        check(Loadout.parse("ditto:144").itemId()==0,"旧存档");
        reject(()->pet(25,1));
        reject(()->Loadout.parse("ditto:144:1:0,0,0,0,0,0:275:270"));
        for(var item:HeldItem.ALL){
            int id=item.id();
            var set=Forms.equipped(pet(id==112?487:445,id)).train(Training.DEFAULT.withEv(ATTACK,252)).put(0,89);
            check(Loadout.parse(set.encode()).equals(set)&&set.item()==item,"编码或配招 "+item.name());
            setup(set,pet(129,0));
            act(a,0);act(b,3);
            check(view.self().current().build().equals(set)&&view.equals(State.decode(view.encode())),"快照 "+id);
        }
    }
    private void persistence(){
        setup(pet(25,236),pet(129,275));
        act(a,0);act(b,3);
        check(b.current().hp==1&&view.at(1).current().itemId()==0&&b.current().build.itemId()==275,"满血气势披带消耗");
        act(a,1);act(b,3);
        check(view.phase()==END&&b.current().hp==0,"气势披带重复生效");
        room.command(a,new String[]{"BACK"});
        check(view.at(1).current().itemId()==275&&b.current().hp==b.maxHp(),"重赛未恢复");
        setup(sketch(271,76),pet(129,0));
        act(a,0);act(b,3);
        check(!a.charging&&a.item()==0&&b.current().hp<b.maxHp(),"强力香草");
        setup(pet(392,214),pet(129,0));
        act(a,2);act(b,3);
        check(a.item()==0&&a.stat(DEFENSE)==91&&a.stat(RESIST)==91,"白色香草同时修复两项");
        setup(pet(129,234),sketch(0,82));
        act(a,3);act(b,0);
        check(a.current().hp==60,"吃剩的东西");
        setup(pet(129,273),sketch(272,14));
        act(a,3);act(b,0);
        check(a.current().status.equals("灼伤")&&b.current().status.equals("剧毒")&&a.current().hp==95,"回合末宝珠");
        setup(pet(3,281),pet(129,281));
        a.current().hp=80;act(a,1);act(b,3);
        check(a.current().hp==89&&b.current().hp<=84,"黑色污泥");
        setup(sketch(0,168),pet(129,234));
        act(a,0);act(b,3);
        check(view.self().current().itemId()==234&&b.item()==0&&a.current().build.itemId()==0,"小偷与临时持有物");
        setup(sketch(0,282),pet(129,234));
        act(a,0);act(b,3);
        check(a.item()==0&&b.item()==0,"拍落");
        setup(sketch(0,33),pet(129,288));
        act(a,0);act(b,3);
        check(a.item()==288&&b.item()==0&&a.current().hp==114,"附着针转移");
    }
    private void choice(){
        setup(pet(25,287),pet(129,0),pet(132,0));
        check(a.stat(SPEED)==165,"讲究围巾倍率");
        act(a,1);act(b,3);
        check(!view.self().current().usable(0)&&view.self().current().usable(1)&&!a.usable(0)&&a.automatic(1).move()==1,"锁招与自动选招");
        reject(()->act(a,0));
        swap(132);swap(25);
        check(a.v.choice<0&&a.usable(0),"换人解除锁招");
        a.current().pp[1]=1;
        act(a,1);act(b,3);
        check(a.exhausted()&&view.self().current().struggle(),"锁定招式用尽");
        int pp=a.current().pp[0];
        act(a,0);act(b,3);
        check(a.current().pp[0]==pp&&view.events().stream().anyMatch(e->e.text().contains("挣扎")),"挣扎不得扣其他招式次数");
    }
    private void boosts(){
        setup(pet(25,236),pet(25,297));
        check(a.stat(ATTACK)==150&&a.stat(SPECIAL)==140&&b.stat(SPECIAL)==105,"电气球与讲究眼镜");
        setup(pet(445,220),pet(445,236));
        check(a.stat(ATTACK)==225&&b.stat(ATTACK)==150,"专属道具限制");
        setup(pet(493,298),pet(395,0));
        check(a.held().applyPlate(a.current().moves.get(0),a.pet()).type()==FIRE&&view.self().current().moves().get(0).type()==FIRE,"石板招式属性同步");
        check(ItemEffects.damage(a,a.current().moves.get(0),FIRE,100)==1.2,"石板倍率");
        setup(pet(445,270),pet(149,278));
        act(a,1);act(b,3);
        check(a.current().hp==165&&b.current().hp<b.maxHp()&&b.stat(SPEED)==75,"生命宝珠与黑色铁球");
        setup(sketch(253,82),pet(129,0));
        a.current().hp=70;act(a,0);act(b,3);
        check(a.current().hp==75,"贝壳之铃");
        setup(pet(445,279),pet(129,0));
        act(a,1);act(b,3);
        check(view.events().get(0).from()==1,"后攻之尾");
    }
    public static void main(String[] args){
        var t=new ItemTest();
        t.catalog();t.persistence();t.choice();t.boosts();
        System.out.println("PASS 150 件道具与 64 种树果、消耗、转移、重赛、锁招、能力修正和出招顺序");
    }
}
