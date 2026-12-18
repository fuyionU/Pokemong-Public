package arena.server;

import arena.model.*;
import java.util.*;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicLong;
import static arena.model.Format.*;
import static arena.model.State.Phase.*;

/** 正式赛制的房间生命周期和保密边界，使用与联机一致的指令与编码。 */
public final class FormatTest {
    static void check(boolean ok,String msg){if(!ok)throw new AssertionError(msg);}
    static void reject(Runnable r){
        try{r.run();}catch(IllegalArgumentException expected){return;}
        throw new AssertionError("无效指令被接受");
    }
    static Loadout mon(int dex){return Loadout.defaults(Roster.byDex(dex));}
    private final AtomicLong now=new AtomicLong();
    final Room room;
    final State[] view;
    FormatTest(Format f){
        int count=f.multi()?4:2;
        view=new State[count]; room=new Room("12345",count,now::get);room.random.setSeed(2026);
        for(int i=0;i<count;i++){
            int j=i;
            room.join(new Player("P"+i,packet->{
                view[j]=State.decode(packet);check(view[j].encode().equals(packet),"STATE20");
            }));
        }
        send(0,"FORMAT "+f);
        reject(()->send(1,"FORMAT FREE"));reject(()->send(0,"CLIMATE 0"));
        for(int i=0;i<count;i++){
            var builds=ExampleTeams.forSeat(f,i);
            team(i,builds);
            check(view[(i+1)%count].at(i).party().isEmpty(),"泄露报名");
            check(view[i].self().party().size()==f.register,"报名人数");
        }
    }
    void send(int i,String cmd){room.command(room.trainers[i],cmd.split(" "));}
    void team(int seat,List<Loadout> party){send(seat,"TEAM "+Loadout.encodeParty(party));}
    void ready(){
        for(int i=0;i<view.length;i++)send(i,"READY 1");
    }
    void choose(int i,String pick){send(i,"SELECT "+view[i].contest().serial()+" "+pick);}
    void start(){
        ready();
        var f=view[0].format();
        if(f.select()){
            check(view[0].phase()==SELECT,"选出");
            check(view[0].at(1).party().size()==(f.preview?f.register:0),"预览");
            if(f.preview)for(var m:view[0].at(1).party())check(m.itemId()==0&&m.build().equals(Loadout.defaults(m.species())),"预览泄露配置");
            for(int i=0;i<view.length;i++)choose(i,"0,1,2,3,4,5".substring(0,2*f.pick-1));
        }
        check(view[0].phase()==BATTLE&&view[0].self().party().size()==f.pick,"实际数量");
        check(view[0].at(1).party().size()==1&&view[0].at(1).current().itemId()==0,"未上场成员或道具泄露");
    }
    void play(int i,String action){
        var s=view[i];
        send(i,"PLAY "+s.contest().serial()+" "+s.me()+" "+action);
    }
    void advance(int seconds){
        room.expire(now.addAndGet(TimeUnit.SECONDS.toNanos(seconds)));
    }
    static void bans(){
        check(!PLATINUM.bannedSpecies(mon(373).species())&&DPP.bannedSpecies(mon(373).species()),"暴飞龙");
        check(!UXIE.bannedSpecies(mon(445).species())&&PLATINUM.bannedSpecies(mon(445).species()),"烈咬陆鲨");
        check(VGC09.bannedSpecies(mon(248).species())&&VGC09.bannedSpecies(Roster.byKey("rotom-heat")),"2009");
        check(DPP.problem(mon(478)).contains("雪隐")&&DPP.problem(mon(472)).isEmpty(),"特性禁用");
        check(DPP.bannedSpecies(Roster.byKey("shaymin-sky"))&&!DPP.bannedSpecies(mon(492).species()),"形态");
        check(DPP.bannedMove(281)&&!VGC.bannedMove(281)&&VGC.bannedMove(464)&&!VGC10.bannedMove(464),"正式赛制禁招");
        check(VGC09.bannedMove(449)&&VGC09.bannedItem(211)&&UXIE.bannedMove(267)&&PLATINUM.bannedMove(12),"正式赛制禁表");
        check(!VGC.check(List.of(mon(392).equip(158),mon(260).equip(158))).isEmpty(),"VGC 道具不可重复");
        check(DPP.problem(new Loadout(Roster.byDex(235),List.of(226,14,182,33))).contains("接棒"),"接棒");
        var x=new FormatTest(PARTNERS);
        x.send(0,"READY 1");reject(()->x.send(0,"FORMAT FULL"));
        var one=new ArrayList<>(ExampleTeams.forSeat(PARTNERS,2));
        one.set(0,mon(260));x.team(2,one);reject(()->x.send(2,"READY 1"));
        one.set(0,mon(491));x.team(2,one);reject(()->x.send(2,"READY 1"));
        one.set(0,mon(437).equip(158));x.team(2,one);x.send(2,"READY 1"); // 催眠术、队友重复道具
        x.send(2,"READY 0");
        x.team(2,List.of(mon(392)));reject(()->x.send(2,"READY 1"));
        var gs=new FormatTest(VGC10);
        gs.team(0,List.of(mon(150),mon(249),mon(250),mon(382),mon(383),mon(13)));
        reject(()->gs.send(0,"READY 1"));
        gs.team(0,List.of(mon(150),mon(249),mon(250),mon(382),mon(392),mon(376)));
        gs.ready();reject(()->gs.choose(0,"0,1,2,4"));reject(()->gs.choose(0,"0,0,4,5"));
        gs.advance(90);
        check(gs.view[0].phase()==BATTLE&&gs.view[0].self().party().stream().filter(m->VGC10.restricted(m.species())).count()==2,"合法超时选出");
        System.out.println("PASS 物种、形态、特性、接棒、招式道具、双人报名、GS 4/2 与超时自动选出");
    }
    static void dual(){
        for(var format:List.of(VGC,BW_DOU)){
            var pair=new FormatTest(format);pair.start();
            pair.play(0,"ACT 1 1 2");
            check(pair.room.seats[0].order.target()==2&&pair.view[0].me()==2,"双控第一席可攻击同伴");
            pair.play(0,"ACT 1 1 0");
            check(pair.room.seats[2].order.target()==0,"双控第二席可攻击同伴");
        }
        var x=new FormatTest(VGC);
        x.start();
        var p=x.room.seats[0];var q=x.room.seats[2];
        check(p.current()!=q.current()&&p.party.get(3)==q.party.get(3),"共享后备");
        int b1=p.party.get(2).species,b2=p.party.get(3).species;
        reject(()->x.play(0,"SWAP 1 "+q.current().species));
        reject(()->x.send(0,"PLAY 1 1 ACT 1 0 0"));
        reject(()->x.send(0,"ACT 1 0 1"));
        x.play(0,"SWAP 1 "+b1);
        check(x.view[0].me()==2&&x.view[0].contest().undo()&&x.view[0].contest().reserved()==b1,"先手暂存");
        reject(()->x.play(0,"SWAP 1 "+b1));
        x.play(0,"UNDO 1");check(x.view[0].me()==0&&p.order==null,"撤销");
        x.play(0,"SWAP 1 "+b1);x.play(0,"SWAP 1 "+b2);
        x.play(1,"ACT 1 3 1");x.play(1,"ACT 1 3 3");
        check(p.active==2&&q.active==3&&x.view[0].round()==2,"双换");
        p.party.get(0).hp=0;p.current().hp=q.current().hp=0;
        x.play(1,"ACT 2 3 1");x.play(1,"ACT 2 3 3");
        check(x.view[0].phase()==REPLACE&&p.needsReplacement()&&!q.needsReplacement(),"仅剩一只时只补一席");
        x.play(0,"REPLACE 2 2 "+p.party.get(1).species);
        check(p.alive()&&x.view[0].phase()==BATTLE&&!q.alive(),"一对二残局");
        x.advance(905);
        check(x.view[0].phase()==END&&x.view[0].winner()==1,"计时判胜");
        x.send(0,"NEXT 1");x.send(1,"NEXT 1");
        check(x.view[0].contest().winsB()==1&&x.view[0].self().party().size()==6,"局间恢复");
        reject(()->x.send(0,"SELECT 1 1,2,3,4"));
        x.choose(0,"5,4,3,2");x.choose(1,"1,2,3,4");
        check(x.view[0].self().pet().dex()==121&&x.view[0].at(2).pet().dex()==212,"重新选出");
        x.room.leave(x.room.trainers[1]);
        check(x.view[0].winner()==0&&!x.view[0].contest().continuing(),"离线双席退场");
        x.send(0,"BACK");check(x.view[0].size()==2&&x.view[0].self().party().size()==6,"返回房间");
        var y=new FormatTest(VGC);y.start();
        var a=y.room.seats[0];a.current().hp=a.partner.current().hp=0;y.play(1,"ACT 1 3 1");y.play(1,"ACT 1 3 3");
        check(y.view[0].phase()==REPLACE,"双补位");
        y.play(0,"REPLACE 1 0 "+b2);reject(()->y.play(0,"REPLACE 1 1 "+b2));
        y.play(0,"REPLACE 1 1 "+b1);
        check(a.active==3&&a.partner.active==2,"完成双补位");
        System.out.println("PASS 64 双控、撤回、重复后备、双换双补、残局、局时、重选、旧指令与断线");
    }
    static void clauses(){
        var x=new FormatTest(FULL);x.start();
        Player[] team=x.room.seats;Player a=team[0],b=team[2];
        Battle battle=new Battle(team,new Random(1),new ArrayList<>());battle.format=FULL;
        check(battle.status(a,"睡眠",true),"首次催眠");a.switchTo(a.reserves().get(0));
        check(battle.status(b,"睡眠",true),"村规不限制睡眠数量");
        b.cure();battle.format=PLATINUM;
        check(!battle.status(b,"睡眠",true),"白金复古保留限睡");
        a.party.get(0).externalSleep=false;check(battle.status(b,"睡眠",true),"睡觉不计");
        a.cure();b.cure();battle.format=DPP;
        check(battle.status(a,"冰冻",true)&&!battle.status(b,"冰冻",true),"限冻");
        a.cure();b.cure();battle.format=UXIE;
        check(battle.status(a,"睡眠",true)&&!battle.status(b,"睡眠",true)&&battle.losingSide==1,"多催判负");
        System.out.println("PASS 睡眠归因、换下及队友共享限制、单冻与多催判负");
    }
    static void houseRules(){
        var dog=new Loadout(Roster.byDex(235),List.of(464,153,194,195)).equip(275);
        for(Format f:List.of(FREE,PARTNERS,FULL,FLASH)){
            check(f.houseRules()&&!f.uniqueItems&&!f.sleepLimit(),"村规 "+f);
            for(int id=1;id<=467;id++)check(!f.bannedMove(id),"村规不禁招 "+id);
            for(int id=1;id<=123;id++)check(!f.bannedAbility(id),"村规不禁特性 "+id);
            for(var item:HeldItem.ALL)check(!f.bannedItem(item.id()),"村规不禁道具 "+item.name());
            check(f.check(List.of(dog,mon(478).equip(275))).isEmpty(),"村规允许雪隐和重复气势披带");
            if(f.multi()){
                check(!f.problem(mon(491)).isEmpty()&&f.bannedSpecies(Roster.byKey("shaymin-sky")),"保留宝可梦禁表");
                check(!f.check(List.of(dog,dog)).isEmpty(),"保留同队图鉴去重");
            }
        }
        reject(()->new Loadout(Roster.byDex(25),List.of(464,85,98,86)));
        System.out.println("PASS 四套村规不禁招式、特性和道具，保留物种、形态和合法习得校验");
    }
    static void darkVoid(){
        var dark=new Player("甲",msg->{});dark.slot=0;dark.edit("PICK",Roster.byDex(491));
        var foe=new Player("乙",msg->{});foe.slot=1;foe.edit("PICK",Roster.byDex(129));
        var move=Roster.move(464);
        check(move.accuracy()==55&&move.area()&&move.uses()==10,"暗黑洞基础参数");
        for(var f:Format.values()){
            var rolls=new Random(){
                int roll;
                @Override public int nextInt(int bound){check(bound==100,"命中判定");return roll++;}
            };
            var battle=new Battle(new Player[]{dark,foe},rolls,new ArrayList<>());
            battle.format=f;
            for(int i=0;i<100;i++)check(battle.missed(dark,foe,move)==(i>=55),"暗黑洞命中边界 "+f+" "+i);
        }
        System.out.println("PASS 全赛制暗黑洞基础命中 55%，逐一检查 100 个判定点");
    }
    static void multiGame(){
        for(Format f:List.of(PLATINUM,PARTNERS,FLASH)){
            var x=new FormatTest(f);
            x.start();
            for(int game=1;game<=f.wins;game++){
                if(game>1){
                    if(f.select()){
                        check(x.view[0].phase()==SELECT,"重选");
                        reject(()->x.send(0,"TEAM "+mon(392).encode()));
                        for(int j=0;j<x.view.length;j++)x.choose(j,f==FLASH?"1":"1,0");
                    }else{
                        check(x.view[0].phase()==LOBBY,"66 允许局间换队");
                        x.ready();
                    }
                }
                // B 队只剩 1 HP 且中毒。所有人这回合都畏缩，在回合末分出胜负。
                for(var q:x.room.trainers){
                    q.flinched=true;
                    if(q.team()==1){
                        for(var m:q.party)m.hp=0;
                        q.current().hp=1;q.hold(0);q.current().status="中毒";
                    }
                }
                for(int i=0;i<x.view.length;i++){
                    var user=x.room.seats[i];
                    var order=user.automatic((i+1)%2);
                    x.play(i,"ACT 1 "+order.move()+" "+order.target());
                }
                var s=x.view[0];
                check(s.phase()==END&&s.contest().winsA()==game&&s.contest().game()==game,"系列赛计分");
                check(s.contest().continuing()==(game<f.wins),"胜场门槛");
                if(game<f.wins){
                    reject(()->x.send(0,"BACK"));
                    for(int j=0;j<x.view.length;j++)x.send(j,"NEXT "+s.contest().serial());
                }
            }
            x.send(0,"BACK");
            check(x.view[0].phase()==LOBBY&&x.view[0].contest().game()==1&&x.view[0].contest().winsA()==0,"清零");
        }
        var waiting=new FormatTest(UXIE);
        waiting.ready();waiting.choose(0,"0,1,2");
        waiting.room.leave(waiting.room.trainers[1]);
        check(waiting.view[0].phase()==LOBBY&&!waiting.view[0].self().ready(),"选出掉线");
        System.out.println("PASS 三局两胜、五局三胜、局间锁定、确认与重置、选出掉线");
    }
    static void surrender(){
        var solo=new FormatTest(VGC);
        solo.ready();
        reject(()->solo.send(0,"SURRENDER 1 0 SOLO"));
        solo.advance(90);
        solo.play(0,"SWAP 1 "+solo.room.seats[0].party.get(2).species);
        check(solo.view[0].me()==2,"双控已选首席");
        solo.send(0,"SURRENDER 1 0 SOLO");
        check(solo.view[0].winner()==1&&solo.view[1].contest().winsB()==1,"双控只计一人");
        reject(()->solo.send(0,"SURRENDER 1 0 SOLO"));
        solo.send(0,"NEXT 1");solo.send(1,"NEXT 1");
        solo.advance(90);
        reject(()->solo.send(0,"SURRENDER 1 0 SOLO"));
        check(solo.view[1].phase()==BATTLE&&solo.view[1].contest().winsB()==1,"投降只结束当前局");
        var x=new FormatTest(PARTNERS);
        x.start();
        reject(()->x.send(0,"SURRENDER 1 0 SOLO"));
        x.send(0,"SURRENDER 1 0 START");
        reject(()->x.send(0,"SURRENDER 1 1 YES"));
        reject(()->x.send(1,"SURRENDER 1 1 YES"));
        x.send(3,"SURRENDER 1 0 START");
        x.send(0,"SURRENDER 1 1 CANCEL");
        x.send(2,"SURRENDER 1 2 START");
        reject(()->x.send(0,"SURRENDER 1 1 YES"));
        check(x.view[1].contest().surrender()==State.Surrender.REQUEST,"双方投票独立");
        x.room.leave(x.room.trainers[2]);
        check(x.view[0].phase()==BATTLE&&x.view[0].contest().surrender()==State.Surrender.SOLO,"断线清票");
        reject(()->x.send(0,"SURRENDER 1 3 YES"));
        x.send(1,"SURRENDER 1 1 YES");
        check(x.view[0].winner()==0&&x.view[0].contest().winsA()==1,"B 队投降");
        System.out.println("PASS 双控直接投降、同时发起、撤回、断线、拒绝代投和过期票");
    }
    static void voteTimeout(){
        var x=new FormatTest(PARTNERS);
        x.start();
        x.send(0,"SURRENDER 1 0 START");
        check(x.view[0].contest().voteMs()==20000&&x.view[2].contest().voteMs()==20000,"双方看见 20 秒");
        x.advance(5);
        x.send(1,"SURRENDER 1 0 START");
        var p=x.room.trainers[0];
        var order=p.automatic(1);
        x.play(0,"ACT 1 "+order.move()+" "+order.target());
        check(x.view[2].contest().voteMs()==15000&&x.view[3].contest().voteMs()==20000,"行动不重置倒计时");
        x.now.addAndGet(TimeUnit.MILLISECONDS.toNanos(14999));
        x.room.expire(x.now.get());
        check(x.view[2].contest().surrender()==State.Surrender.REQUEST,"19.999 秒仍可投票");
        x.now.addAndGet(TimeUnit.MILLISECONDS.toNanos(1));
        reject(()->x.send(2,"SURRENDER 1 1 YES"));
        for(int i:new int[]{0,2}){
            var s=x.view[i];
            check(s.phase()==BATTLE&&s.winner()==-1&&s.contest().surrender()==State.Surrender.TEAM
                    &&s.contest().voteMs()==State.NO_TIMER&&s.contest().voteId()==2,"满 20 秒自动拒绝");
            check(s.at(0).locked()==(i==0)&&s.remainingMs()==25000&&s.events().isEmpty(),"投票超时保留回合行动和计时");
        }
        check(x.view[1].contest().surrender()==State.Surrender.WAITING,"两队独立倒计时");
        x.advance(5);
        check(x.view[3].contest().surrender()==State.Surrender.TEAM,"无输入也会超时");
        x.send(0,"SURRENDER 1 2 START");
        reject(()->x.send(2,"SURRENDER 1 1 YES"));
        x.now.addAndGet(TimeUnit.MILLISECONDS.toNanos(19999));
        x.send(2,"SURRENDER 1 3 YES");
        check(x.view[0].winner()==1,"重新发起后截止前同意");
        System.out.println("PASS 双方投降独立计时、20 秒自动拒绝、过期票失效、重新投票");
    }
    static void lastMon(){
        Player p=new Player("甲",msg->{}),q=new Player("乙",msg->{});
        p.slot=0;q.slot=1;
        p.configure(new Loadout(Roster.byDex(235),List.of(153,194,195,182)).encode());
        q.edit("PICK",Roster.byDex(129));q.current().hp=1;
        Battle b=new Battle(new Player[]{p,q},new Random(15),new ArrayList<>());b.format=UXIE;b.refresh();
        check(!p.usable(1)&&!p.usable(2)&&p.usable(0),"末只同命与终焉");
        p.order=new Player.Order(0,1);q.order=q.automatic(0);
        b.play(List.of(p,q),1);
        check(!p.alive()&&!q.alive()&&b.losingSide==0,"自爆全灭使用方负");
        System.out.println("PASS 由克希杯残局、自爆全灭裁决");
    }
    static void run(Format f){
        var x=new FormatTest(f);x.start();
        for(int limit=0;limit<900&&x.view[0].phase()!=END;limit++){
            boolean acted=false;
            for(int i=0;i<x.view.length;i++){
                var s=x.view[i];var u=s.self();
                var p=x.room.seats[s.me()];
                if(s.phase()==REPLACE&&p.needsReplacement()&&!u.locked()){
                    int target=p.reserves().stream().filter(r->r!=s.contest().reserved()).findFirst().orElseThrow();
                    x.play(i,"REPLACE "+s.round()+" "+p.active+" "+target);acted=true;break;
                }
                if(s.phase()==BATTLE&&u.alive()&&!u.locked()){
                    var foe=s.units().stream().filter(q->q.alive()&&q.seat()%2!=u.seat()%2).findFirst().orElseThrow();
                    var order=p.automatic(foe.seat());
                    x.play(i,"ACT "+s.round()+" "+order.move()+" "+order.target());acted=true;break;
                }
            }
            check(acted,"无人可操作 "+f);
        }
        check(x.view[0].phase()==END,"未结算 "+f);
        System.out.println("PASS "+f+" 整局 "+x.view[0].round()+" 回合");
    }
    public static void main(String[] args){
        bans();houseRules();darkVoid();dual();clauses();lastMon();multiGame();surrender();voteTimeout();
        for(var f:Format.values())if(f!=FREE)run(f);
    }
}
