package arena.server;

import arena.model.*;
import arena.model.Forms.*;
import java.time.LocalDateTime;
import java.util.*;
import static arena.model.Forms.Visit.*;
import static arena.model.Roster.*;
import static arena.model.Training.Stat.*;

/** 从实际触发入口枚举全形态，防止单纯按表内编号放行。 */
public final class FormTest {
    private static final LocalDateTime MORNING=LocalDateTime.of(2026,12,15,4,0);
    private static final Set<Integer> found=new HashSet<>();
    private static void check(boolean ok,String why){if(!ok)throw new AssertionError(why);}
    private static void reject(Runnable action){
        try{action.run();throw new AssertionError("未拦截无效的形态来源");}
        catch(IllegalArgumentException expected){}
    }
    private static Loadout base(int dex){return Loadout.defaults(byDex(dex));}
    private static Loadout trigger(Forms forms,int dex){
        var saved=Forms.decode(forms.encode());
        int target=saved.species(dex,0);
        var b=Forms.change(base(dex),target);
        var p=new Player("训练师",s->{});
        p.configure(b.encode(),saved,MORNING);
        check(p.pet()==get(target)&&p.current().build.equals(b),"形态同步 "+target);
        if(p.pet().isForm())found.add(target);
        return b;
    }
    private static int waterDamage(Forms forms,State.Effectiveness expected){
        var source=new Player("甲",s->{});
        var target=new Player("乙",s->{});target.slot=1;
        source.configure(base(235).put(0,55).encode());
        target.configure(Forms.change(base(479),forms.species(479,0)).encode(),forms,MORNING);
        var battle=new Battle(new Player[]{source,target},new Random(9),new ArrayList<>());
        check(battle.matchups(source).get(0).moves().get(0)==expected,"水枪预览 "+target.pet().name());
        check(battle.percent(source,target,Element.GROUND)==0,"飘浮仍免疫地面招式");
        check(new Damage(battle).hit(source,target,move(55),false,1,0),"水枪命中");
        return target.maxHp()-target.current().hp;
    }
    private static void visits(){
        var f=new Forms();
        reject(()->f.visit(ROOM,true));
        reject(()->f.investigate(Appliance.OVEN,true));
        f.visit(SECRET_KEY,true);f.visit(CLEARED,true);
        reject(()->f.visit(ROOM,false));
        f.visit(ROOM,true);
        for(var a:Appliance.values())if(a!=Appliance.NONE){
            f.investigate(a,true);
            var b=trigger(f,479);
            var pet=get(b.species());
            check(b.ids().contains(a.move)&&pet.element()==Element.ELECTRIC
                    &&pet.secondary()==move(a.move).type()&&pet.levitates(),a.label+" 属性、专属招式与飘浮");
            reject(()->f.validate(b.put(0,84),MORNING));
            reject(()->f.investigate(Appliance.FAN,true));
            f.investigate(Appliance.NONE,true);
            var restored=Forms.change(b,f.species(479,0));
            check(!restored.ids().contains(a.move)&&get(restored.species()).types().equals("电/幽灵"),
                    "脱离"+a.label+"后恢复电/幽灵并忘记专属招式");
        }
        f.investigate(Appliance.OVEN,true);
        int heat=waterDamage(f,State.Effectiveness.SUPER);
        f.investigate(Appliance.NONE,true);
        f.investigate(Appliance.WASHER,true);
        int wash=waterDamage(f,State.Effectiveness.RESISTED);
        check(heat>wash&&wash>0,"水枪对加热洛托姆伤害高于清洗洛托姆");
        f.investigate(Appliance.NONE,true);
        reject(()->f.investigate(Meteor.LEFT,false));
        for(var m:Meteor.values()){
            f.investigate(m,true);
            check(trigger(f,386).species()==byKey(m.key),"陨石");
        }
        f.investigate(Meteor.MIDDLE,true);
        check(trigger(f,386).species()==byDex(386),"恢复普通形态");
    }
    private static void encounters(){
        var f=new Forms();
        var random=new Random(7);
        reject(()->f.explore(8,random));
        reject(()->f.selectUnown(1));
        for(int i=0;i<6;i++){
            check(f.explore(i+2,random)==Forms.FRIEND.charAt(i),"主路线顺序");
            trigger(f,201);
        }
        for(int i=0;i<500&&f.lettersSeen()<26;i++){
            check(Forms.FRIEND.indexOf(f.explore(0,random))<0,"岔路");
            trigger(f,201);
        }
        check(f.lettersSeen()==26,"字母收集");
        for(int i=0;i<30;i++){
            check("!?".indexOf(f.explore(8,random))>=0,"隧道上层");
            trigger(f,201);
        }
        check(f.seen(26)&&f.seen(27),"两种标点");
        f.encounter(Encounter.GRASS_212);trigger(f,422);
        reject(()->f.evolveShellos(29));f.evolveShellos(30);trigger(f,423);
        f.encounter(Encounter.GRASS_205);
        check(f.species(423,0)==byKey("gastrodon-east-sea"),"进化后固定海域");
        f.evolveShellos(30);check(f.species(423,0)==byDex(423),"西海进化");
        f.encounter(Encounter.SURF_224);trigger(f,423);
        f.afterBattle(Terrain.CAVE,false,true);f.afterBattle(Terrain.BRIDGE,true,false);
        check(f.cloak()==Cloak.PLANT,"未出场和联机战不变");
        for(var place:List.of(Terrain.CAVE,Terrain.BRIDGE,Terrain.SNOW)){
            f.afterBattle(place,true,true);
            var burmy=trigger(f,412);
            reject(()->f.evolveBurmy(burmy,50));
            var female=burmy.equip(new Profile(2,70,0));
            reject(()->f.evolveBurmy(female,19));f.evolveBurmy(female,20);
            var wormadam=trigger(f,413);
            f.afterBattle(Terrain.FOREST,true,true);
            check(f.species(413,0)==wormadam.species(),"蓑衣固定");
        }
        check(Terrain.PLAIN.cloak()==Cloak.SANDY&&Terrain.LEAGUE.cloak()==Cloak.TRASH&&
                Terrain.WATER.cloak()==Cloak.PLANT&&Terrain.SNOW.cloak()==Cloak.PLANT,"地形");
    }
    private static void shaymin(){
        var f=new Forms();
        reject(()->f.visit(FLOWER,true));
        f.visit(FATEFUL,true);reject(()->f.visit(FLOWER,false));f.visit(FLOWER,true);
        reject(()->f.useFlower(true,1,false,MORNING.minusMinutes(1)));
        reject(()->f.useFlower(true,1,false,MORNING.withHour(20)));
        reject(()->f.useFlower(true,0,false,MORNING));
        reject(()->f.useFlower(true,1,true,MORNING));
        reject(()->f.useFlower(false,1,false,MORNING));
        f.useFlower(true,1,false,MORNING);
        var sky=trigger(f,492);
        check(!f.landIfExpired(MORNING.withHour(19).withMinute(59)),"19:59");
        var time=new java.util.concurrent.atomic.AtomicReference<>(MORNING);
        var room=new Room("12345",2,System::nanoTime,time::get,null);
        var a=new Player("一",s->{});var b2=new Player("二",s->{});
        room.join(a);room.join(b2);
        room.command(a,new String[]{"TEAM",sky.encode(),f.encode()});
        room.command(b2,new String[]{"PICK","0"});
        for(var actor:List.of(a,b2))room.command(actor,new String[]{"READY","1"});
        check(a.ability()==32,"白天开战");
        time.set(MORNING.withHour(20));
        room.expire(System.nanoTime());
        check(a.ability()==30&&a.view().appearance()==byDex(492),"战斗待机跨入夜");
        room.leave(b2);room.command(a,new String[]{"BACK"});
        check(a.current().species==byDex(492),"入夜重赛仍为陆上形态");
        reject(()->room.command(a,new String[]{"TEAM",sky.encode(),f.encode()}));
        check(Forms.decode(f.encode()).landIfExpired(MORNING.plusDays(1)),"跨日还原");
        var p=new Player("甲",s->{});
        p.configure(sky.encode()+";"+base(25).encode(),f,MORNING);
        var b=new Battle(new Player[]{p},new Random(8),new ArrayList<>());
        check(p.ability()==32&&p.stat(SPEED)==147&&b.status(p,"冰冻",true),"天空形态");
        check(p.ability()==30&&p.stat(SPEED)==120&&!p.pet().isForm()&&p.view().appearance()==byDex(492),"冰冻还原");
        b.cure(p);
        p.switchTo(byDex(25));p.switchTo(sky.species());
        check(!p.pet().isForm(),"换人不恢复天空形态");
        p.reset();check(p.current().species==byDex(492),"重新准备");
        check(f.landIfExpired(MORNING.withHour(20)),"20:00");
        f.useFlower(true,1,false,MORNING.plusDays(1));
        reject(()->f.validate(sky,MORNING));
    }
    private static void heldAndWeather(){
        var f=new Forms();
        for(int item=298;item<=313;item++){
            var b=f.validate(base(493).equip(item),MORNING);
            check(get(b.species()).element()==b.item().boost()&&Forms.equipped(b.equip(0)).equals(base(493)),"石板");
            found.add(b.species());
        }
        reject(()->f.validate(base(25).equip(Forms.ORB),MORNING));
        var p=new Player("甲",s->{});
        var q=new Player("乙",s->{});q.slot=1;
        p.configure(base(487).equip(Forms.ORB).encode());q.configure(base(235).encode());
        var b=new Battle(new Player[]{p,q},new Random(9),new ArrayList<>());
        check(p.ability()==26&&p.stat(ATTACK)==140&&p.stat(DEFENSE)==120,"白金宝珠");
        found.add(p.current().species);
        ItemEffects.contact(b,q,p,move(282));
        new Effects(b).apply(q,p,move(271),0);
        check(!new Damage(b).hit(p,q,move(374),false,1,0)&&p.item()==Forms.ORB,"宝珠不可移动");
        p.configure(base(487).encode());
        check(p.ability()==46&&p.stat(ATTACK)==120,"取下宝珠");
        b.weather.start(new Climate.Setup(Climate.DISTORTION_WORLD,java.time.MonthDay.of(1,1),0));
        check(p.ability()==26&&p.stat(ATTACK)==140&&p.view().appearance()==byKey("giratina-origin"),"毁坏的世界");
        p.reset();check(!p.pet().isForm(),"离开毁坏的世界");
        p.configure(base(351).encode());q.configure(base(421).encode());
        for(int move:new int[]{241,240,258}){
            b.weather.move(p,move);
            found.add(p.view().appearance());
            if(move==241)found.add(q.view().appearance());
        }
        check(p.current().species==byDex(351)&&q.current().species==byDex(421),"天气不改编队");
    }
    private static void unova(){
        var f=new Forms();
        f.fish(true);trigger(f,550);
        for(int d:new int[]{585,586})for(int m=1;m<=12;m++){
            f.season(d,MORNING.withMonth(m));
            check(get(trigger(f,d).species()).isForm()==(m%4!=1),"季节 "+d+" / "+m);
        }
        reject(()->f.reveal(641));
        f.visit(Visit.REVEAL_GLASS,true);
        for(int d:new int[]{641,642,645}){
            f.reveal(d);var b=trigger(f,d);
            check(get(b.species()).art().endsWith("-therian")&&Profile.traits(get(b.species())).ability()!=Profile.traits(d).ability(),"灵兽");
            f.reveal(d);check(trigger(f,d).equals(base(d)),"恢复化身");
        }
        for(int partner:new int[]{644,643}){
            f.splice(partner);
            reject(()->f.splice(1287-partner));
            reject(()->f.validate(base(partner),MORNING));
            var fused=trigger(f,646);
            check(fused.ids().containsAll(partner==644?List.of(559,553):List.of(558,554)),"合体专属招式");
            reject(()->fused.put(0,549));
            f.splice(0);
            check(Forms.change(fused,byDex(646)).equals(base(646)),"分离恢复");
        }
        f.grove(true);
        var sword=trigger(f,647);
        reject(()->f.validate(sword.put(sword.ids().indexOf(548),14),MORNING));
        for(int drive=116;drive<=119;drive++){
            var g=f.validate(base(649).equip(drive),MORNING);
            found.add(g.species());
            var user=new Player("甲",s->{});user.configure(g.encode(),f,MORNING);
            check(user.view().current().moves().get(0).type()==g.item().driveType(),"光炮属性");
            check(Forms.equipped(g.equip(0)).equals(base(649)),"取下卡带");
        }
        Player p=new Player("甲",s->{}),q=new Player("乙",s->{});
        q.slot=1;
        var zen=base(555).equip(base(555).profile().withAlternate(161));
        p.configure(zen.encode()+";"+base(648).encode());q.configure(base(143).encode());
        var b=new Battle(new Player[]{p,q},new Random(1),new ArrayList<>());
        b.round=1;p.current().hp=90;b.endTurn();check(!p.pet().isForm(),"半血不触发");
        p.current().hp=89;b.endTurn();found.add(p.view().appearance());
        check(p.pet().has(Element.PSYCHIC)&&p.stat(SPECIAL)==160&&p.stat(ATTACK)==50,"达摩模式属性与能力");
        b.round=1;p.current().hp=90;b.endTurn();check(!p.pet().isForm()&&p.stat(ATTACK)==160,"达摩恢复");
        p.switchTo(byDex(648));
        q.v.ability=43;
        for(int i=0;i<3;i++){
            if(i==1)q.v.ability=0;
            p.order=new Player.Order(0,1);
            b.play(List.of(p),i+1);
            check(p.pet().isForm()==(i==1),"古老之歌命中、免疫与还原 "+i);
            if(i==1){found.add(p.view().appearance());check(p.stat(ATTACK)==148&&p.pet().has(Element.FIGHT),"舞步");}
        }
    }
    public static void main(String[] args){
        visits();encounters();shaymin();heldAndWeather();unova();
        for(var pet:ALL)if(pet.isForm())check(found.contains(byKey(pet.art()))!=pet.art().equals("arceus-mystery"),pet.name());
        check(found.size()==82,"可达形态总数 "+found.size());
        System.out.println("PASS 82 个有效额外形态逐一触发，??? 不开放，时间、遭遇、进化、宝珠和天气边界");
    }
}
