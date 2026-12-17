package arena.server;

import arena.model.*;
import arena.model.State.*;
import arena.model.Roster.*;
import static arena.model.State.Effectiveness.*;
import static arena.model.Training.Stat.*;
import java.util.*;

/** 通过真实房间发送指令。图图犬可学绝大多数招式，便于组合验证。 */
public final class PlatinumTest {
    private Room room;
    private State state;
    private Player a,b;
    private static final int DOG=Roster.byDex(235),FISH=Roster.byDex(129);
    private static void check(boolean value,String label){if(!value)throw new AssertionError(label);}
    private static void reject(Runnable run){
        try{run.run();throw new AssertionError("服务器应拒绝此指令");}
        catch(IllegalArgumentException expected){}
    }
    private static Loadout dog(int... ids){
        var values=new LinkedHashSet<Integer>();
        for(int id:ids)values.add(id);
        for(int id:new int[]{150,14,104,105,115})if(values.size()<4)values.add(id);
        return new Loadout(DOG,List.copyOf(values));
    }
    private void setup(Loadout... leads){
        room=new Room("55555",leads.length);
        room.random.setSeed(0);
        for(int i=0;i<leads.length;i++){
            int seat=i;
            var p=new Player("训练"+i,msg->{if(seat==0)state=State.decode(msg);});
            room.join(p);
            room.command(p,new String[]{"TEAM",leads[i].encode()+";magikarp:33,175,340,150;ditto:144"});
            room.command(p,new String[]{"READY","1"});
        }
        a=room.seats[0];b=room.seats[1];
    }
    private void act(int seat,int id,int target,int... next){
        var p=room.seats[seat];
        int slot=id==165?0:p.current().moves.indexOf(Roster.move(id));
        check(slot>=0,"缺失招式 "+id);
        String line="ACT "+state.round()+" "+slot+" "+target+(next.length==0?"":" "+next[0]);
        room.command(p,line.split(" "));
    }
    private void swap(int seat,int species){room.command(room.seats[seat],("SWAP "+state.round()+" "+species).split(" "));}
    private void turn(int id,int foe){
        act(0,id,Roster.move(id).ally()?0:1);
        act(1,foe,Roster.move(foe).ally()?1:0);
        check(state.equals(State.decode(state.encode())),"快照不一致");
    }
    private void previews(){
        var water=Loadout.defaults(Roster.byDex(130));
        var ground=Loadout.defaults(Roster.byDex(260));
        setup(dog(85,98,231,86),water,dog(),ground);
        check(state.matchups().equals(List.of(new Matchup(1,List.of(SUPER,NORMAL,RESISTED,NONE)),
                new Matchup(3,List.of(IMMUNE,NORMAL,RESISTED,NONE)))),"双打应按敌方座位显示克制、抵抗、免疫，跳过变化招式");
        act(0,98,1);
        check(state.matchups().isEmpty(),"锁定后不再发送预览");

        setup(dog(311,240,363,449).equip(151),dog());
        act(0,240,0);swap(1,FISH);
        check(state.matchups().get(0).moves().equals(List.of(RESISTED,NONE,SUPER,NORMAL))
                &&a.item()==151,"换人后气象球与自然之恩应使用当前属性，预览不消耗树果");
        setup(dog(449,69,89,363).equip(300),water);
        check(state.matchups().get(0).moves().equals(List.of(SUPER,NORMAL,IMMUNE,NONE)),
                "石板、固定伤害、飞行免疫、无树果");
        setup(dog(85,149,248,150),Loadout.defaults(Roster.byDex(135)));
        check(state.matchups().get(0).moves().equals(List.of(IMMUNE,NORMAL,NORMAL,NONE))&&b.current().hp==b.maxHp(),
                "蓄电免疫与延迟招式");
        check(room.random.nextInt()==new Random(0).nextInt(),"预览幻象波不可消耗战斗随机数");
        setup(dog(380,89,98,69),Loadout.defaults(Roster.byDex(479)).put(2,113));
        check(state.matchups().get(0).moves().equals(List.of(NONE,IMMUNE,IMMUNE,IMMUNE)),"飘浮和幽灵免疫");
        turn(380,113);
        check(state.matchups().get(0).moves().get(1)==SUPER,"特性失效后刷新地面招式");
        Arrays.fill(a.current().pp,0);
        act(1,113,1);
        check(state.matchups().get(0).moves().equals(List.of(NORMAL,NONE,NONE,NONE)),"挣扎替代首槽且无属性");
        System.out.println("PASS 单双打选招预览、变化招式、免疫、天气、道具、特性压制和挣扎");
    }
    private void field(){
        setup(dog(191,390,446,150),dog());
        turn(191,150);turn(390,150);turn(446,150);
        act(0,150,0);swap(1,FISH);
        check(b.current().hp==95-11-11-11&&b.current().status.equals("中毒"),"三种入场效果");
        setup(dog(195,150),dog(150));
        turn(195,150);check(a.v.perish==3&&b.v.perish==3,"终焉倒数");
        turn(150,150);turn(150,150);act(0,150,0);swap(1,FISH);
        check(state.phase()==Phase.REPLACE&&a.current().hp==0&&b.party.get(0).hp>0,"终焉换下解除");
        room.command(a,("REPLACE "+state.round()+" 0 "+FISH).split(" "));
        check(a.active==1&&state.phase()==Phase.BATTLE,"终焉换人");
        setup(dog(248,150),dog());
        turn(248,150);check(b.current().hp==b.maxHp(),"预知未来不提前造成伤害");
        act(0,150,0);swap(1,FISH);
        check(b.current().hp==95,"延迟攻击等待第二回合");
        turn(150,150);check(b.current().hp<95,"延迟攻击命中接替位置");
        setup(dog(201,150),dog());
        turn(201,150);for(int i=0;i<5;i++)turn(150,150);
        check(a.current().hp==a.maxHp()-5*(a.maxHp()/16),"沙暴只生效五次");
        setup(dog(433,150),dog(150));
        a.boost(SPEED,2);
        turn(433,150);turn(150,150);
        check(state.events().get(0).from()==1,"戏法空间逆速");
        turn(433,150);turn(150,150);
        check(state.events().get(0).from()==0,"戏法空间解除");
        setup(dog(273,150),dog(150));
        a.party.get(1).hp=10;
        int wish=a.maxHp()/2;
        turn(273,150);swap(0,FISH);act(1,150,1);
        check(a.current().hp==Math.min(95,10+wish),"自由对战祈愿按使用者 HP");
        setup(dog(356,150),dog(19,150,14));
        a.boost(SPEED,-1);turn(356,19);
        check(!b.hidden&&b.order==null&&!state.at(1).current().usable(0),"重力拉回空中目标");
        reject(()->act(1,19,0));
        System.out.println("PASS 场地、入场、天气、空间、祈愿、终焉、重力与延迟攻击");
    }
    private void restrictions(){
        setup(dog(269,150),dog(14,150,104,105));
        turn(269,14);
        check(b.stat(ATTACK)==40&&state.at(1).current().struggle(),"挑衅阻止当回合变化招式");
        reject(()->act(1,14,1));turn(150,165);
        check(a.current().hp<a.maxHp(),"全部受限后挣扎");
        setup(dog(50,150,180),dog(14,150));
        turn(150,14);turn(50,150);
        check(!b.usable(0)||!b.usable(1),"定身法限制上次招式");
        setup(dog(212,150),dog(150,226));
        turn(212,150);reject(()->swap(1,FISH));
        act(0,150,0);act(1,226,1,FISH);
        check(b.current().species==FISH,"接棒可以脱离普通换人限制");
        setup(dog(281,150),dog());
        turn(281,150);check(b.current().sleep==0,"哈欠延迟");
        turn(150,150);check(b.current().sleep>0,"哈欠睡眠");
        setup(dog(164,150),dog(49,73));
        turn(164,49);
        check(a.v.sub==a.maxHp()/4-20&&a.current().hp==a.maxHp()-a.maxHp()/4,"替身承受固定伤害");
        turn(150,73);check(a.v.seed<0,"替身阻止寄生种子");
        setup(dog(277,150),dog(73,150));
        turn(277,73);check(b.v.seed==0&&a.v.seed<0,"魔法反射");
        setup(dog(289,150),dog(14,150));
        turn(289,14);check(a.stages[1]==2&&b.stages[1]==0,"化为己用");
        setup(dog(170,12),dog(104,150));
        turn(170,104);turn(12,150);
        check(b.party.get(0).hp==0,"锁定和一击必杀");
        System.out.println("PASS 选招限制、挣扎、换人限制、哈欠、替身、反射、抢夺和锁定");
    }
    private void transfer(){
        setup(dog(164,14,226),dog());
        turn(164,150);turn(14,150);
        int sub=a.v.sub;
        reject(()->act(0,226,0,DOG));
        act(0,226,0,FISH);act(1,150,1);
        check(a.active==1&&a.stages[1]==2&&a.v.sub==sub,"接棒传递替身与能力");
        setup(dog(369,150),dog(49,150));
        act(0,369,1,FISH);act(1,49,0);
        check(a.active==1&&a.current().hp==75,"折返后伤害命中新成员");
        setup(dog(461,150),dog());
        var fish=a.party.get(1);fish.hp=1;fish.status="灼伤";fish.pp[0]=0;
        act(0,461,0,FISH);act(1,150,1);
        check(a.active==1&&fish.hp==95&&fish.status.isEmpty()&&fish.pp[0]==fish.moves.get(0).uses(),"新月舞恢复");
        setup(dog(102,150),dog(33,150));
        turn(150,33);turn(102,33);
        check(state.self().current().moves().get(0).id()==33&&a.current().pp[0]==5,"模仿临时招式同步");
        swap(0,FISH);act(1,150,1);
        check(a.party.get(0).moves.get(0).id()==102&&a.party.get(0).pp[0]==9,"模仿还原");
        setup(dog(166,150),dog(33,150));
        turn(150,33);turn(166,33);
        check(state.self().current().build().ids().get(0)==33,"写生更新配置");
        room.leave(b);room.command(a,new String[]{"BACK"});
        check(a.current().moves.get(0).id()==33,"写生重赛保留");
        System.out.println("PASS 接棒、折返、献祭、临时模仿与永久写生");
    }
    private void items(){
        setup(dog(363,278,374,150).equip(new Profile(1,255,149)),dog(150));
        turn(363,150);check(a.item()==0&&b.current().hp<b.maxHp(),"自然之恩消耗树果");
        turn(278,150);check(a.item()==149,"回收树果");
        setup(dog(271,374,150),dog(150).equip(new Profile(2,70,273)));
        turn(271,150);check(a.item()==273&&b.item()==0,"戏法交换");
        turn(374,150);check(a.item()==0&&b.current().status.equals("灼伤"),"投掷火焰宝珠");
        setup(dog(373,150),dog(150).equip(new Profile(2,70,234)));
        b.current().hp=50;
        turn(373,150);check(b.current().hp==50&&b.item()==0,"查封禁止道具");
        for(int i=0;i<5;i++)turn(150,150);
        check(b.current().hp==50+b.maxHp()/16,"查封解除");
        setup(dog(115,240,150).equip(269),dog(150,240).equip(285));
        turn(115,240);
        check(state.self().current().conditions().contains("反射壁7")&&
                state.self().current().conditions().contains("求雨7"),"光之黏土和潮湿岩石延长回合");
        setup(dog(271,150).equip(287),dog(150).equip(234));
        turn(271,150);
        check(a.item()==234&&b.item()==287&&a.usable(1)&&!b.usable(1),"戏法转移讲究围巾后按新道具锁招");
        setup(dog(373,150),dog(449,150).equip(298));
        check(state.at(1).current().moves().get(0).type()==Element.FIRE,"石板生效");
        turn(373,150);
        check(state.at(1).current().itemId()==298&&state.at(1).current().moves().get(0).type()==Element.NORMAL,
                "查封期间保留石板并暂停属性修正");
        setup(dog(82,150).equip(270),dog(150,82).equip(275));
        turn(82,150);
        check(state.events().stream().anyMatch(e->e.kind()==Kind.ACTION&&e.moveId()==82&&e.from()==0&&e.to()==1),
                "特效编号和目标同步");
        reject(()->dog().equip(new Profile(1,256,0)));
        reject(()->dog().equip(new Profile(1,80,9999)));
        reject(()->Loadout.defaults(Roster.byDex(132)).equip(new Profile(1,70,0)));
        System.out.println("PASS 自然之恩、投掷、回收、道具交换、查封、非法配置");
    }
    private void attacks(){
        setup(dog(117,150),dog(49,150));
        turn(117,49);act(1,49,0);act(1,150,1);
        check(b.current().hp==b.maxHp()-80&&a.current().pp[0]==Roster.move(117).uses()-1,"忍耐两回合累计伤害");
        setup(dog(254,255,256),dog());
        a.current().hp=20;
        turn(254,150);turn(254,150);turn(256,150);
        check(a.current().hp==85&&a.v.stock==0&&a.stages[2]==0&&a.stages[4]==0,"吞下恢复与撤销能力");
        turn(254,150);turn(255,150);
        check(b.current().hp<b.maxHp()&&a.v.stock==0,"喷出");
        setup(dog(203,150),dog(49,150));
        a.current().hp=10;turn(203,49);check(a.current().hp==1,"挺住保留生命");
        setup(dog(264,150),dog(49,150));
        turn(264,49);check(b.current().hp==b.maxHp(),"真气拳受击后失败");
        setup(dog(150),dog(252,150));
        swap(1,FISH);act(0,150,0);swap(1,DOG);act(0,150,0);
        turn(150,252);
        check(a.current().hp<a.maxHp()&&a.current().pp[0]==Roster.move(150).uses()-2,"击掌奇袭首次行动");
        setup(dog(49,150),dog(368,150));
        turn(49,368);check(a.current().hp==a.maxHp()-30,"金属爆炸");
        setup(dog(49,150),dog(266,150),dog(),dog());
        act(0,49,3);act(1,266,1);act(2,150,2);act(3,150,3);
        check(b.current().hp==b.maxHp()-20&&room.seats[3].current().hp==130,"看我嘛重定向");
        setup(dog(270,150),dog(),dog(33,150),dog());
        reject(()->act(0,270,0));reject(()->act(0,270,1));
        act(0,270,2);act(1,150,1);act(2,33,1);act(3,150,3);
        int helped=b.current().hp;
        setup(dog(150),dog(),dog(33,150),dog());
        act(0,150,0);act(1,150,1);act(2,33,1);act(3,150,3);
        check(helped<b.current().hp,"帮助提升队友伤害");
        System.out.println("PASS 忍耐、蓄力、吞下、喷出、挺住、受击、击掌奇袭、双打支援");
    }
    private void ability(){
        var rotom=Loadout.defaults(Roster.byDex(479)).put(2,113);
        setup(dog(272,150),rotom);
        turn(272,113);check(a.ability()==26&&b.ability()==26,"扮演复制飘浮");
        swap(0,FISH);act(1,113,1);
        check(a.ability()!=26,"扮演换下还原");
        setup(dog(285,150),rotom);
        turn(285,113);check(a.ability()==26&&b.ability()==20,"特性互换");
        setup(dog(380,89),rotom);
        turn(380,113);
        check(b.ability()==0,"胃液压制飘浮");
        turn(89,113);check(b.current().hp<b.maxHp(),"压制后地面招式命中");
        setup(dog(388,147),dog(150));
        b.current().status="睡眠";b.current().sleep=3;
        turn(388,150);turn(147,150);
        check(b.ability()==15&&b.current().sleep==0,"烦恼种子立即醒来并阻止睡眠");
        setup(dog(100),dog(150));
        turn(100,150);
        check(state.phase()==Phase.BATTLE&&a.active==0&&a.current().pp[0]==19&&
                state.events().stream().anyMatch(e->e.text().contains("训练师对战中无法逃走")),"训练师对战中瞬间移动失败");
        System.out.println("PASS 复制、交换、压制、更改特性、训练师战瞬间移动");
    }
    private void catalogue(){
        Set<Integer> ids=new HashSet<>();
        int pairs=0;
        for(int i=0;i<Roster.ALL.size();i++){
            if(Roster.get(i).dex()>Roster.PLATINUM_DEX)continue;
            var pool=Roster.pool(i);
            check(Roster.unavailable(i).isEmpty(),"仍有未开放招式");
            pairs+=pool.size();
            ids.addAll(pool.keySet());
        }
        check(pairs==32830&&ids.size()==466&&!ids.contains(165)&&ids.stream().filter(Roster::added).count()==141,
                "开放数量");
        System.out.println("PASS 141 种新增招式、466 种可配置招式、32830 条可用习得关系");
    }
    public static void main(String[] args){
        var t=new PlatinumTest();
        t.catalogue();t.previews();t.field();t.restrictions();t.transfer();t.items();t.attacks();t.ability();
    }
}
