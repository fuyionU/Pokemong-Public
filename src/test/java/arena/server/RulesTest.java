package arena.server;

import arena.model.Roster;
import arena.model.State;
import arena.model.Training;
import arena.model.Loadout;
import arena.model.Forms;
import static arena.model.Training.Stat.*;
import static arena.model.State.Phase.*;

public class RulesTest {
    private static final int FISH=Roster.byDex(129); // 跃起不干扰被测招式
    private Room room;
    private Player[] players;
    private State view;
    private long now;
    private static void check(boolean success,String why){
        if(!success)throw new AssertionError(why);
    }
    private void setup(int... picks){
        setupTeams(java.util.Arrays.stream(picks).mapToObj(i->"PICK "+i).toArray(String[]::new));
    }
    private void setupTeams(String... picks){
        now=0;
        room=new Room("12345",picks.length,()->now);
        room.random.setSeed(0);
        players=new Player[picks.length];
        for(int i=0;i<picks.length;i++){
            int slot=i;
            Player p=players[i]=new Player("选手"+i,msg->{if(slot==0)view=State.decode(msg);});
            room.join(p);
            command(i,picks[i]);
            room.command(p,new String[]{"READY","1"});
        }
        check(view.phase()==BATTLE,"未开始");
    }
    private void act(int seat,int move,int target){
        room.command(players[seat],new String[]{"ACT",""+view.round(),""+move,""+target});
    }
    private static void invalid(Runnable action){
        try{action.run();throw new AssertionError("应拒绝该操作");}
        catch(IllegalArgumentException expected){}
    }
    private void command(int seat, String line){
        room.command(players[seat],line.split(" "));
    }
    private void allyTargets(){
        String fish="PICK "+FISH;
        setupTeams("TEAM smeargle:49,200,68,89",fish,fish,fish);
        invalid(()->act(0,0,0));
        for(int slot:new int[]{1,2,3})invalid(()->act(0,slot,2));
        check(!view.self().locked()&&view.remainingMs()==State.NO_TIMER,"非法友方目标不能锁定指令");
        int hp=view.at(2).hp(),pp=view.self().pp().get(0);
        act(0,0,2);act(1,3,1);act(2,3,2);act(3,3,3);
        check(view.at(2).hp()==hp-20&&view.at(1).hp()==hp&&view.at(3).hp()==hp
                &&view.self().pp().get(0)==pp-1,"音爆只命中选定的同伴，扣一次 PP");
        check(view.events().stream().anyMatch(e->e.kind()==State.Kind.ACTION&&e.from()==0&&e.to()==2&&e.moveId()==49),
                "回放指向同伴");
        room.leave(players[2]);
        invalid(()->act(0,0,2));
        System.out.println("PASS 四人双打可指定同伴，拒绝自身、离场、随机、反击和范围招式的非法目标");
    }
    private void parties(){
        room=new Room("12345",2);
        // 首回合咬碎若击中要害，图图犬会提前倒下，无法在换人后使用龙之怒。
        room.random.setSeed(0);
        players=new Player[]{new Player("小风",msg->view=State.decode(msg)),new Player("小月",msg->{})};
        for(Player p:players)room.join(p);
        invalid(()->command(0,"READY 1"));
        invalid(()->command(0,"PICK -1"));
        invalid(()->command(0,"PICK "+Roster.ALL.size()));
        for(int i=0;i<6;i++)command(0,"PICK "+i);
        invalid(()->command(0,"PICK 6"));
        invalid(()->command(0,"LEAD 6"));
        command(0,"DROP 5");
        invalid(()->command(0,"DROP 5"));
        invalid(()->command(0,"PICK 2"));
        command(0,"LEAD 4");
        check(view.self().species()==4&&view.self().party().size()==5,"调整首发");
        command(0,"READY 1");
        invalid(()->command(0,"PICK 5"));
        invalid(()->command(0,"DROP 0"));
        invalid(()->command(0,"LEAD 0"));
        command(0,"READY 0");
        for(int i=2;i<=4;i++)command(0,"DROP "+i);
        command(1,"TEAM smeargle:82,98,406,349;magikarp:33,175,340,150");
        for(int i=0;i<2;i++)command(i,"READY 1");
        invalid(()->command(0,"PICK 2"));
        invalid(()->command(0,"SWAP 1 25"));
        invalid(()->command(0,"SWAP 1 0"));
        act(0,2,1);act(1,0,0);
        int enemyHp=view.at(1).hp();
        command(0,"SWAP 2 1");
        invalid(()->act(0,0,1));
        check(view.self().locked()&&view.self().species()==0,"换人提前生效");
        act(1,0,0);
        check(view.self().species()==1&&view.self().hp()==111,"换人后承受攻击");
        invalid(()->command(0,"SWAP 2 0"));
        command(0,"SWAP 3 0");act(1,3,1);
        check(view.self().hp()==130&&view.self().pp().get(2)==14,"换回后血量和次数");
        players[0].current().hp=1;
        act(0,0,1);act(1,1,0);
        check(view.phase()==REPLACE&&view.round()==4&&view.self().needsReplacement()&&!view.self().locked()
                &&view.events().stream().noneMatch(e->e.kind()==State.Kind.DEPLOY),"仅剩一只也要等本人选择");
        check(view.at(1).hp()==enemyHp&&view.self().party().get(0).pp().get(0)==15,"倒下后不能反击");
        invalid(()->act(1,3,1));
        invalid(()->command(0,"SWAP 4 1"));
        invalid(()->command(1,"REPLACE 4 0 "+FISH));
        invalid(()->command(0,"REPLACE 3 0 1"));
        invalid(()->command(0,"REPLACE 4 0 0"));
        invalid(()->command(0,"REPLACE 4 0 25"));
        command(0,"REPLACE 4 0 1");
        check(view.phase()==BATTLE&&view.round()==5&&view.self().species()==1&&view.self().hp()==111
                &&!view.self().locked()&&view.events().size()==1&&view.events().get(0).kind()==State.Kind.DEPLOY,
                "补位后保留血量和下一回合行动");
        invalid(()->command(0,"REPLACE 4 0 1"));
        invalid(()->command(0,"SWAP 5 0"));
        players[0].current().hp=1;
        act(0,0,1);act(1,1,0);
        check(view.phase()==END&&view.winner()==1,"后备耗尽判负");
        command(0,"BACK");
        check(view.self().species()==0&&view.self().hp()==170&&view.self().pp().get(0)==15
                &&view.self().party().get(1).hp()==151,"重赛全队恢复");
        for(int i=0;i<2;i++)command(i,"READY 1");
        for(int i=1;i<=40;i++){
            command(0,"SWAP "+i+" "+(i%2));
            command(1,"SWAP "+i+" "+(i%2==1?FISH:Roster.byDex(235)));
        }
        check(view.phase()==END&&view.winner()==0,"回合上限应计算后备血量");
        command(0,"BACK");
        for(int i=0;i<2;i++)command(i,"READY 1");
        room.leave(players[1]);
        check(view.phase()==END&&view.winner()==0,"离线后备同时退场");
        setup(5,0,17,0);
        room.leave(players[3]);
        check(view.phase()==BATTLE,"队友仍在场时继续");
        room.leave(players[1]);
        command(0,"BACK");
        for(int i:new int[]{1,3}){
            players[i]=new Player("新选手"+i,msg->{});
            room.join(players[i]);
            command(i,"PICK 0");
            command(i,"PICK 1");
            command(i,"PICK 5");
            command(i,"READY 1");
            players[i].current().hp=1;
        }
        command(0,"READY 1");command(2,"READY 1");
        act(0,1,1);act(1,0,0);act(2,0,1);act(3,0,0);
        check(view.phase()==REPLACE&&view.at(1).needsReplacement()&&view.at(3).needsReplacement(),"双打同时选择");
        command(1,"REPLACE 1 0 5");
        check(view.at(1).locked()&&view.at(1).active()==0&&view.events().isEmpty()
                &&view.remainingMs()==State.NO_TIMER,"补位未选齐前不得公开或计时");
        invalid(()->command(1,"REPLACE 1 0 1"));
        room.expire(now+=120_000_000_000L);
        check(view.phase()==REPLACE&&!view.at(3).locked(),"补位不得超时代选");
        command(3,"REPLACE 1 0 1");
        check(view.phase()==BATTLE&&view.round()==2&&view.at(2).pp().get(0)==5,"无目标不消耗次数");
        check(view.at(1).species()==5&&view.at(3).species()==1&&view.events().size()==2,"双打按各自选择补位");
        System.out.println("PASS Party: 编队、锁定、换人、补位、倒下、恢复、后备计分和离线");
    }
    private void replacements(){
        String fish="TEAM magikarp:33,175,340,150",pair=fish+";infernape:53,183,370,332";
        setupTeams(pair+";shedinja:404,421,416,14;torterra:14,89,242,202","TEAM smeargle:446,98,406,349");
        players[0].current().hp=1;
        players[0].party.get(2).hp=1; // 让后备在入场时被隐形岩击倒
        players[0].current().status=players[1].current().status="中毒";
        act(0,3,0);act(1,0,0);
        check(view.phase()==REPLACE,"回合末中毒倒下应选择后备");
        int hp=view.at(1).hp();
        command(0,"REPLACE 1 0 "+Roster.byDex(292));
        check(view.phase()==REPLACE&&view.round()==1&&view.self().active()==2&&!view.self().locked()
                &&view.self().hp()==0&&view.events().get(0).kind()==State.Kind.DEPLOY
                &&view.events().get(2).kind()==State.Kind.FAINT,"隐形岩击倒后再次选择");
        invalid(()->command(0,"REPLACE 1 0 1"));
        invalid(()->command(0,"REPLACE 1 2 "+FISH));
        command(0,"REPLACE 1 2 0");
        check(view.phase()==BATTLE&&view.round()==2&&view.self().active()==3&&view.at(1).hp()==hp
                &&view.self().hp()<view.self().current().maxHp(),"连续补位只结算入场伤害");

        setupTeams("TEAM smeargle:361,98,406,349;ditto:144;magikarp:33,175,340,150",fish);
        players[0].party.get(2).hp=1;
        act(1,3,1);
        room.expire(now+=40_000_000_000L);
        check(view.phase()==REPLACE&&view.self().hp()==0,"自动使用治愈之愿不能代选接替者");
        command(0,"REPLACE 1 0 "+FISH);
        check(view.self().active()==2&&view.self().hp()==95,"治愈之愿恢复本人选择的后备");

        setupTeams("PICK 3",pair);
        players[1].current().status="中毒";players[1].current().hp=1;
        act(0,0,1);act(1,3,1);
        check(view.phase()==REPLACE&&view.self().locked()&&view.remainingMs()==State.NO_TIMER,"补位暂停蓄力计时");
        command(1,"REPLACE 1 0 1");
        check(view.round()==2&&view.self().locked()&&view.remainingMs()==40000+State.TEXT_MS,"补位后保留蓄力");

        setupTeams(fish,pair,pair,fish);
        for(int i:new int[]{1,2}){
            players[i].current().hp=1;players[i].current().status="中毒";
        }
        for(int i=0;i<4;i++)act(i,3,i);
        command(2,"REPLACE 1 0 1");
        room.leave(players[1]);
        check(view.phase()==BATTLE&&view.round()==2&&view.at(2).species()==1&&!view.at(1).online(),
                "掉线后只等待仍在线的训练师");
        System.out.println("PASS 手动补位、连续入场伤害、蓄力计时、补位中断线");
    }
    // 全量资源回归也要执行战斗临时形态和未开放数据的每个招式。仅在测试夹具中直接构造这些成员。
    private void fixture(Player p,Loadout build){
        if(!Roster.get(build.species()).isForm())command(p.slot,"TEAM "+build.encode());
        else{
            p.party.add(new Player.Member(build));p.active=0;
        }
    }
    private void platinum(){
        int slots=0;
        for(int i=0;i<Roster.ALL.size();i++) {
            var pet=Roster.get(i);
            int dex=pet.dex();
            int expected=switch(dex){case 132,201 -> 1;case 13 -> 3;default -> 4;};
            check(Roster.byKey(pet.art())==i&&pet.moves().stream().distinct().count()==expected,pet.name()+" 图鉴异常");
            check(getClass().getResource("/art/"+pet.art()+".png")!=null,pet.name()+" 缺图");
            for(int slot=0;slot<expected;slot++) {
                slots++;
                if(!pet.isForm())setup(i,FISH);
                else{
                    room=new Room("12345",2);
                    players=new Player[]{new Player("甲",s->view=State.decode(s)),new Player("乙",s->{})};
                    for(var p:players)room.join(p);
                    fixture(players[0],Loadout.defaults(i));
                    command(1,"PICK "+FISH);command(0,"READY 1");command(1,"READY 1");
                }
                room.random.setSeed(i*4L+slot);
                var m=pet.moves().get(slot);
                act(0,slot,m.ally()?0:1);act(1,3,1);
                if(m.id()!=144)check(view.self().pp().get(slot)==m.uses()-1,pet.name()+m.name()+" PP");
                else check(view.self().appearance()==FISH&&view.self().pp().stream().allMatch(n->n==5),"变身后招式");
                check(view.equals(State.decode(view.encode())),"快照编码不一致");
            }
        }
        check(Roster.Element.ELECTRIC.percent(Roster.get(13))==400,"暴鲤龙四倍弱电");
        check(Roster.Element.GHOST.percent(Roster.get(12))==50,"第四世代钢抗幽灵");
        check(Roster.get(11).moves().get(1).priority()==1,"第四世代神速优先度");
        setup(0,14);
        act(0,1,1);act(1,2,0);
        check(view.self().hp()==170&&view.at(1).hp()==125,"地面免疫电、飘浮免疫地面");
        check(view.events().stream().noneMatch(e->e.feedback().name().startsWith("HIT")),"免疫不能播放命中声");
        setup(3,FISH);
        act(0,0,1);act(1,0,0);
        check(view.self().hp()==225&&view.self().locked(),"暗影潜袭第一回合");
        invalid(()->act(0,2,1));
        act(1,3,1);
        check(view.at(1).hp()<95&&!view.self().locked()&&view.self().pp().get(0)==4,"潜袭返回");
        setup(4,9);
        room.random.setSeed(0);
        act(0,0,1);act(1,1,0);
        check(view.self().locked()&&view.at(1).hp()<195,"时光咆哮");
        act(1,0,0);
        check(!view.self().locked()&&view.round()==3&&view.self().pp().get(0)==4,"休息不重复扣 PP");
        setup(Roster.byDex(25),FISH);
        act(0,0,1);act(1,3,1);
        check(view.events().stream().anyMatch(e->e.feedback()==State.Feedback.HIT_STRONG),"电克水命中提示");
        setup(1,FISH);
        act(0,0,1);act(1,3,1);
        check(view.events().stream().anyMatch(e->e.feedback()==State.Feedback.HIT_WEAK),"水抗火命中提示");
        check(view.events().stream().noneMatch(e->e.from()==0&&e.to()==0&&e.feedback().name().startsWith("HIT")),"反伤不响命中");
        setup(12,FISH,12,FISH);
        invalid(()->act(0,3,2));
        act(0,3,0);act(1,3,1);act(2,3,2);act(3,3,3);
        check(players[0].stat(ATTACK)==300,"剑舞");
        check(view.events().stream().filter(e->e.feedback()==State.Feedback.UP).count()==2,"双打两侧剑舞提示");
        setup(9,FISH);
        players[0].current().hp=30;
        act(0,3,0);act(1,3,1);
        check(view.self().hp()==127,"月光回复");
        setup(11,FISH);
        java.util.Arrays.fill(players[0].current().pp,0);
        invalid(()->act(0,1,1));
        act(0,0,1);act(1,3,1);
        check(view.self().hp()==109&&view.at(1).hp()<95,"挣扎与反伤");
        setup(3,3);room.random.setSeed(0);
        act(0,0,1);act(1,0,0);
        check(view.round()==3&&!view.self().locked(),"双方连续招式不等待空回合");
        System.out.println("PASS Platinum: 732 张图集、"+slots+" 个招式位置、属性、两回合招式、能力变化、治疗和挣扎");
    }
    private void customMoves(){
        for(int id=0;id<Roster.ALL.size();id++){
            var base=arena.model.Loadout.defaults(id);
            for(int key:Roster.pool(id).keySet()){
                var edited=base.put(0,key);
                check(edited.equals(arena.model.Loadout.parse(edited.encode())),"技能序列化");
                room=new Room("12345",2);
                room.random.setSeed(0);
                Player p=new Player("小云",frame->view=State.decode(frame));
                Player q=new Player("阿星",frame->{});
                players=new Player[]{p,q};
                room.join(p);room.join(q);
                fixture(p,edited);
                command(1,"PICK "+FISH);
                command(0,"READY 1");command(1,"READY 1");
                var move=edited.moves().get(0);
                act(0,0,move.ally()||move.id()==270?0:1);act(1,3,1);
                if(move.id()==166&&view.self().current().build().ids().get(0)==150){
                    check(view.self().pp().get(0)==Roster.move(150).uses(),"写生的 PP");
                    continue;
                }
                check(view.self().current().build().equals(edited),"快照丢失配招");
                if(move.id()==144)check(view.self().appearance()==FISH&&view.self().pp().get(0)==5,"复制招式 PP");
                else if(move.id()==102&&view.self().current().moves().get(0).id()==150)
                    check(view.self().pp().get(0)==5,"模仿的 PP");
                else check(view.self().pp().get(0)==(move.uses()<0?-1:move.uses()-1),"自定义 PP "+move.name());
                check(view.events().stream().anyMatch(e->e.kind()==State.Kind.ACTION&&e.text().contains(move.name())),"实际使用 "+move.name());
            }
        }
        setup(0,1);
        room.leave(players[1]);command(0,"BACK");
        command(0,"TEAM infernape:53,183,370,332;torterra:14,89,242,202");
        var before=players[0].view();
        invalid(()->command(0,"TEAM torterra:53,89,242,202"));
        invalid(()->command(0,"TEAM torterra:89,89,242,202"));
        invalid(()->command(0,"TEAM infernape:53,183,370,332;infernape:53,183,370,332"));
        invalid(()->command(0,"TEAM rotom:315,247,351,466"));
        invalid(()->command(0,"TEAM ram:-1,-2,-3,-4"));
        check(before.equals(players[0].view()),"非法指令不得部分写入");
        command(0,"READY 1");
        invalid(()->command(0,"TEAM ditto:144"));
        setup(1,0);
        players[1].current().hp=1;
        act(0,1,1);act(1,0,0);
        check(view.phase()==END,"最后一只倒下");
        var events=view.events();
        check(events.get(0).kind()==State.Kind.ACTION&&events.get(1).kind()==State.Kind.DAMAGE
                &&events.get(2).kind()==State.Kind.FAINT&&events.get(2).narration(0).equals("对手的土台龟倒下了！"),"最后一只退场顺序");
        setup(1,0);
        act(0,0,1);act(1,0,0);
        check(view.remainingMs()==State.NO_TIMER&&view.events().stream().anyMatch(e->e.text().contains("效果绝佳")),"旁白时间与克制");
        System.out.println("PASS 配招：全量可选招式结算、PP、非法配招、形态限制和倒下事件");
    }
    private void nationalDex(){
        int pairs=0;
        var catalog=new java.util.HashSet<Integer>();
        for(int dex=1;dex<=493;dex++){
            int i=Roster.byDex(dex);
            var ids=Roster.pool(i).keySet();
            var locked=Roster.unavailable(i).keySet();
            check(!ids.isEmpty()&&java.util.Collections.disjoint(ids,locked),"配招池冲突 "+dex);
            pairs+=ids.size()+locked.size();
            catalog.addAll(ids);catalog.addAll(locked);
        }
        check(pairs==29960&&catalog.size()==466&&!catalog.contains(165),"全图鉴习得关系");
        check(Roster.get(0).dex()==389&&Roster.get(19).dex()==398,"原版精灵编号");
        int ditto=Roster.byDex(132),unown=Roster.byDex(201),weedle=Roster.byDex(13);
        check(Roster.pool(ditto).size()==1&&Roster.pool(unown).containsKey(237),"特殊习得范围");
        invalid(()->arena.model.Loadout.parse("ditto:144,144,144,144"));
        invalid(()->arena.model.Loadout.parse("unown:165"));
        invalid(()->arena.model.Loadout.parse("arceus:449"));
        check(arena.model.Loadout.parse("pikachu:85,98,231,104").ids().contains(104),"影子分身已开放");
        invalid(()->arena.model.Loadout.parse("pikachu:85,98,231,165"));
        setup(weedle,FISH);
        invalid(()->act(0,3,1));
        setup(unown,FISH);
        invalid(()->act(0,1,1));
        players[0].current().pp[0]=1;
        act(0,0,1);act(1,3,1);
        check(view.self().pp().equals(java.util.List.of(0))&&view.at(1).hp()<95,"单招耗尽");
        act(0,0,1);act(1,3,1);
        check(view.events().stream().anyMatch(e->e.text().contains("挣扎")),"单招挣扎");
        setup(ditto,FISH);
        room.leave(players[1]);command(0,"BACK");
        command(0,"PICK "+unown);
        players[1]=new Player("对手",s->{});
        room.join(players[1]);command(1,"PICK "+FISH);
        command(0,"READY 1");command(1,"READY 1");
        act(0,0,1);act(1,3,1);
        check(view.self().species()==ditto&&view.self().appearance()==FISH&&view.self().current().maxHp()==123,"变身保留 HP");
        act(0,0,1);act(1,3,1);
        check(view.self().pp().get(0)==4,"变身使用复制的招式");
        command(0,"SWAP 3 "+unown);act(1,3,1);
        command(0,"SWAP 4 "+ditto);act(1,3,1);
        check(view.self().appearance()==ditto&&view.self().pp().equals(java.util.List.of(9)),"换人还原变身和 PP");
        setup(Roster.byDex(202),1);
        act(0,0,1);act(1,1,0);
        int lost=Roster.get(Roster.byDex(202)).hp()-view.self().hp();
        int hp=view.at(1).hp();
        check(lost>0&&hp==Roster.get(1).hp()-2*lost,"双倍奉还");
        act(0,1,1);act(1,1,0);
        check(view.at(1).hp()==hp,"镜面反射不能反击物理招式");
        System.out.println("PASS 全国图鉴、习得关系、短配招、变身、反击和挣扎");
    }
    private void training(){
        String[][] names={
                {"勤奋","大胆","内敛","温和","胆小"},
                {"怕寂寞","坦率","慢吞吞","温顺","急躁"},
                {"固执","淘气","害羞","慎重","爽朗"},
                {"顽皮","乐天","马虎","浮躁","天真"},
                {"勇敢","悠闲","冷静","自大","认真"}};
        var base=Loadout.defaults(Roster.byDex(445));
        int[] neutral={183,150,115,100,105,122};
        for(int r=0;r<5;r++)for(int c=0;c<5;c++){
            String name=names[r][c];
            var nature=Training.NATURES.stream().filter(n->n.name().equals(name)).findFirst().orElseThrow();
            var build=base.train(Training.DEFAULT.withNature(nature.id()));
            for(var stat:Training.Stat.values()){
                int i=stat.ordinal();
                int pct=r==c?100:i==c+1?110:i==r+1?90:100;
                check(build.stat(stat)==neutral[i]*pct/100,name+"修正有误 "+stat);
            }
            check(build.equals(Loadout.parse(build.encode())),name+"存档");
        }
        int[] evs={0,1,3,4,7,8,11,12,248,251,252};
        int[] increments={0,0,0,1,1,1,1,2,31,31,32};
        for(int i=0;i<evs.length;i++){
            var trained=base.train(Training.DEFAULT.withEv(HP,evs[i]).withEv(ATTACK,evs[i]).withNature(11));
            check(trained.stat(HP)==183+increments[i]&&trained.stat(ATTACK)==(150+increments[i])*11/10,
                    "努力值取整有误 "+evs[i]);
        }
        var shedinja=Loadout.defaults(Roster.byDex(292));
        check(shedinja.stat(HP)==76&&shedinja.train(Training.DEFAULT.withEv(HP,252)).stat(HP)==108,
                "脱壳忍者应使用表内 HP 和常规努力值加成");
        setup(shedinja.species(),Roster.byDex(25));
        check(view.self().hp()==76&&view.self().current().maxHp()==76
                &&players[1].stat(DEFENSE)==50&&players[1].stat(RESIST)==60,"对战初始能力与 50 级表不符");
        check(Loadout.parse("ditto:144").training().equals(Training.DEFAULT),"旧存档缺省值");
        var strong=base.train(new Training(11,java.util.List.of(252,252,0,0,0,6)));
        check(strong.stat(ATTACK)==200&&strong.stat(SPECIAL)==90&&strong.stat(HP)==215,"训练后能力");
        check(strong.put(0,strong.ids().get(1)).training().equals(strong.training()),"配招交换丢失训练");
        var owner=new Player("一",s->{});
        owner.configure(strong.encode());
        for(String bad:new String[]{"0:0,0,0,0,0,0","26:0,0,0,0,0,0","1:253,0,0,0,0,0",
                "2:252,252,0,0,7,0","1:1,0,0,0,0,-1","4:0,0,0,0,0","5:0,0,0,0,0,0,0","1:1.5,2,3,4,5,6"}){
            invalid(()->owner.configure(base.encode()+";ditto:144:"+bad));
            check(owner.count()==1&&owner.current().build.equals(strong),"非法训练不得改写队伍");
        }
        check(owner.stat(ATTACK)==200&&owner.stat(SPECIAL)==90&&owner.maxHp()==215,"战斗能力与预览不同");
        owner.boost(ATTACK,1);
        check(owner.stat(ATTACK)==300,"临时能力等级应在性格之后生效");
        var ditto=new Player("二",s->{});
        ditto.configure("ditto:144:16:252,0,0,0,0,252");
        check(ditto.transform(owner)&&ditto.stat(ATTACK)==300&&ditto.stat(SPEED)==123
                &&ditto.maxHp()==155&&ditto.view().current().maxHp()==155,"变身复制训练但保留自身 HP");
        ditto.current().hp=3;
        ditto.reset();
        check(ditto.current().hp==155&&ditto.stat(SPEED)==110&&ditto.stat(ATTACK)==68,"重赛还原自身训练");
        room=new Room("12345",2);
        room.random.setSeed(4);
        players=new Player[]{new Player("甲",s->view=State.decode(s)),new Player("乙",s->{})};
        for(var player:players)room.join(player);
        command(0,"TEAM "+base.encode());command(1,"TEAM "+strong.encode());
        for(int i=0;i<2;i++)command(i,"READY 1");
        act(0,2,1);act(1,2,0);
        check(view.events().get(0).from()==1,"速度训练应打破同速轮转");
        check(view.self().hp()<view.at(1).hp()-32,"物攻训练应提高实际伤害");
        check(view.at(1).current().build().equals(strong)&&view.at(1).current().maxHp()==215,"对手训练快照");
        System.out.println("PASS 25 种性格、努力值取整、非法训练、变身、重赛、速度排序和伤害");
    }
    private void forms(){
        var forms=Roster.ALL.stream().filter(Roster.Species::isForm).toList();
        check(forms.size()==83&&forms.stream().map(Roster.Species::dex).distinct().count()==23,"形态覆盖");
        check(Roster.ALL.stream().map(Roster.Species::art).distinct().count()==732,"形态键重复");
        int heat=Roster.byKey("rotom-heat"),wash=Roster.byKey("rotom-wash"),base=Roster.byDex(479);
        check(Roster.get(base).art().equals("rotom")&&heat!=wash,"编号入口必须指向原形态");
        check(Roster.pool(heat).containsKey(315)&&!Roster.pool(heat).containsKey(56)&&Roster.pool(wash).containsKey(56),"洛托姆专属招式");
        invalid(()->Loadout.defaults(heat).put(0,56));
        invalid(()->Loadout.parse("unown-invalid:237"));
        check(Roster.get(base).types().equals("电/幽灵")&&Roster.get(heat).types().equals("电/火")
                &&Roster.get(wash).types().equals("电/水"),"洛托姆形态表属性");
        check(Roster.get(Roster.byKey("deoxys-attack")).attack()==200&&
              Roster.get(Roster.byKey("deoxys-defense")).defense()==180&&
              Roster.get(Roster.byKey("deoxys-speed")).speed()==200,"代欧奇希斯形态能力值");
        check(Roster.get(Roster.byKey("giratina-origin")).levitates()&&!Roster.get(Roster.byDex(487)).levitates(),
                "起源形态特性");
        String party=Loadout.encodeParty(java.util.List.of(Loadout.defaults(base),Loadout.defaults(heat),Loadout.defaults(wash)));
        invalid(()->setupTeams("TEAM "+party,"PICK "+FISH));
        for(var pet:forms){
            int id=Roster.byKey(pet.art());
            invalid(()->setup(id,FISH));
            invalid(()->setupTeams("TEAM "+Loadout.defaults(id).encode(),"PICK "+FISH));
        }
        var journal=new Forms();
        journal.visit(Forms.Visit.SECRET_KEY,true);journal.visit(Forms.Visit.CLEARED,true);
        journal.visit(Forms.Visit.ROOM,true);journal.investigate(Forms.Appliance.OVEN,true);
        String heated=Loadout.defaults(heat).encode()+" "+journal.encode();
        setupTeams("TEAM "+Loadout.defaults(0).encode()+";"+heated,"PICK "+FISH);
        command(0,"SWAP 1 "+heat);act(1,3,1);
        check(view.self().species()==heat&&view.self().current().moves().get(0).id()==315,"按触发形态换人");
        players[0].current().hp=1;
        players[0].current().status="中毒";
        act(0,3,1);act(1,3,1);
        check(view.phase()==REPLACE,"形态倒下时手动补位");
        command(0,"REPLACE 2 1 0");
        check(view.self().species()==0,"换回后备");
        setupTeams("PICK "+Roster.byDex(132),"TEAM "+heated);
        act(0,0,1);act(1,3,0);
        check(view.self().appearance()==heat&&view.self().pet().types().equals("电/火"),"变身保留目标形态与属性");
        for(int item=298;item<=313;item++){
            var b=Loadout.defaults(Roster.byDex(493)).equip(item);
            setupTeams("TEAM "+b.encode(),"PICK "+FISH);
            check(view.self().pet().element()==b.item().boost()&&view.self().current().moves().get(0).type()==b.item().boost(),"制裁光砾与石板 "+item);
        }
        for(var e:Roster.Element.values()){
            check(Roster.Element.MYSTERY.against(e)==100&&e.against(Roster.Element.MYSTERY)==100,"??? 属性中性");
        }
        System.out.println("PASS 83 个形态、专属配招与特性、形态校验与补位、变身和制裁光砾");
    }
    private void run(){
        check(Roster.ALL.size()==732&&Roster.ALL.stream().allMatch(p->p.dex()>0),"图鉴和招式数");
        training();
        forms();
        nationalDex();
        customMoves();
        allyTargets();
        parties();
        replacements();
        platinum();
        setup(1,0);
        invalid(()->act(0,0,0));
        invalid(()->act(0,4,1));
        act(0,1,1);
        invalid(()->act(0,1,1));
        check(view.self().locked()&&view.self().pp().get(1)==30,"提前泄露指令或提前消耗次数");
        act(1,2,0);
        check(view.self().hp()<151&&view.at(1).hp()<170,"双方攻击");
        check(view.events().get(0).from()==0,"出手顺序");
        invalid(()->room.command(players[0],new String[]{"ACT","1","0","1"}));
        setup(9,FISH);
        players[0].current().pp[3]=1;
        players[0].current().hp=10;
        act(0,3,0);act(1,3,1);
        check(view.self().hp()==107,"月光治疗");
        invalid(()->act(0,3,0));
        setup(0,17,0,17);
        players[0].current().hp=20;
        act(0,3,1);act(1,3,1);act(2,1,1);act(3,3,3);
        check(view.at(0).hp()>20&&view.at(1).hp()<127&&view.at(3).hp()<127,"群攻和吸血");
        setup(9,9);
        now=120_000_000_000L;
        room.expire(now);
        check(view.round()==1&&view.remainingMs()==State.NO_TIMER,"未锁定时不计时");
        invalid(()->act(0,0,0));
        now+=60_000_000_000L;
        room.expire(now);
        check(view.round()==1,"无效指令不触发超时");
        act(0,1,1);
        check(view.remainingMs()==40000,"从有效锁定时刻起完整计时");
        now+=39_999_999_999L;
        room.expire(now);
        check(view.round()==1&&!view.at(1).locked(),"40 秒未到不得代选");
        room.expire(++now);
        check(view.round()==2&&view.self().pp().get(1)==19&&view.at(1).pp().get(0)==19,"超时默认动作");
        check(view.events().stream().filter(e->e.text().contains("超时")).count()==1
                &&view.events().get(0).from()==1,"仅未行动玩家代选");
        check(view.events().get(1).from()==0&&view.remainingMs()==State.NO_TIMER,"下一轮清空计时");
        act(0,1,1);act(1,1,0);
        check(view.events().get(0).from()==1,"同速轮转第二轮");
        setup(9,9,9,9);
        act(2,1,1);
        now+=37_000_000_000L;
        act(0,1,1);act(1,1,0);
        check(view.remainingMs()==3000,"双打后续提交不能重新计时");
        now+=2_999_999_999L;
        act(3,1,2);
        check(view.round()==2&&view.events().stream().noneMatch(e->e.text().contains("超时")),"最后时刻仍可手动行动");
        System.out.println("PASS 40s: 未提交不计时、39.999999999 秒不代选、40 秒代选、双打不重置");
        setup(9,1,9,9);
        act(0,0,1);act(2,0,1);act(3,1,0);room.leave(players[1]);
        check(view.round()==2 && view.at(3).hp()<195,"离线自动转移目标");
        room.leave(players[3]);
        check(view.phase()==END&&view.winner()==0,"断线判负");
        room.command(players[0],new String[]{"BACK"});
        check(view.phase()==LOBBY&&view.units().size()==2&&view.at(0).hp()==Roster.get(9).hp(),"清理离线位置");
        System.out.println("PASS Rules: 属性、优先级、指令、次数、群攻、治疗、吸血、超时、换目标、掉线、重置");
    }
    public static void main(String[] args){new RulesTest().run();}
}
