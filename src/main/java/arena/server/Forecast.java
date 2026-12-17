package arena.server;

import arena.model.*;
import java.util.*;

/**
 * 从实战到推演的单向边界。对面只投影当前外观、公开的场上变化与已知信息。
 * 不复制原场地的随机源、对手指令、报名表、道具、PP、特性槽或招式表。
 */
final class Forecast {
    private Forecast(){}
    static Battle observe(Battle live,Player owner,Scout scout,int round){
        return build(live,owner,scout,round,0L);
    }
    static Battle fork(Battle sanitized,long seed){
        return build(sanitized,null,null,sanitized.round,seed);
    }
    private static Battle build(Battle src,Player owner,Scout scout,int round,long seed){
        var seats=new Player[src.seats.length];
        var result=new Battle(seats,new Random(seed),src.weather.snapshot());
        result.format=src.format;result.round=round;
        result.trick=src.trick;result.gravity=src.gravity;result.wonder=src.wonder;result.magic=src.magic;
        result.lastMove=src.lastMove;
        for(int j=0;j<2;j++)side(src.sides[j],result.sides[j]);
        for(var p:src.seats){
            Player q=new Player("sim",x->{});
            seats[p.slot]=q;
            q.format=src.format;q.slot=p.slot;q.online=p.online;
            boolean own=owner==null||p==owner||p==owner.partner;
            boolean second=p.partner!=null&&p.slot>=2;
            if(second){
                q.partner=seats[p.slot-2];q.partner.partner=q;
                q.party.addAll(q.partner.party);
                q.active=own?p.active:1;
            }else if(own){
                for(var m:p.party)q.party.add(copy(m));
                q.active=p.active;
            }else{
                var current=Scout.Seen.of(p);
                q.party.add(estimate(current,scout));q.active=0;
                var field=new HashSet<Integer>();
                field.add(current.species());
                if(p.partner!=null){
                    var mate=Scout.Seen.of(p.partner);
                    q.party.add(estimate(mate,scout));field.add(mate.species());
                }
                if(p.team()!=owner.team()){
                    // 选出数量由赛制给定。四人独立后备不可跨席混用。
                    int limit=src.format.multi()||seats.length==4&&!src.format.vgc()?0:
                            (src.format==Format.FREE?Roster.LIMIT:src.format.pick)-q.party.size();
                    for(var reserve:scout.bench(field,limit))q.party.add(estimate(reserve,scout));
                }
            }
            System.arraycopy(p.stages,0,q.stages,0,p.stages.length);
            var a=p.v;var v=q.v;
            v.turns=a.turns;v.guardChain=a.guardChain;v.sub=own?a.sub:a.sub>0?Math.max(1,q.maxHp()/4):0;
            v.taunt=a.taunt;v.seed=a.seed;v.rooted=a.rooted;v.ring=a.ring;v.changedType=a.changedType;
            v.magicRoom=a.magicRoom;v.perish=a.perish;v.magnet=a.magnet;v.grounded=a.grounded;
            v.focus=a.focus;v.cursed=a.cursed;v.yawn=a.yawn;v.healBlock=a.healBlock;
            if(own){
                q.trapped=p.trapped;q.blocked=p.blocked;q.order=p.order;
                q.hidden=p.hidden;q.resting=p.resting;q.charging=p.charging;
                v.forced=a.forced;v.choice=a.choice;v.ability=a.ability;v.suppressed=a.suppressed;
                v.slowStartTurns=a.slowStartTurns;v.weatherForm=a.weatherForm;v.embargo=a.embargo;
                v.lastMove=a.lastMove;v.encore=a.encore;v.encoreUntil=a.encoreUntil;
                v.confusion=a.confusion;v.disabled=a.disabled;v.disableUntil=a.disableUntil;
                v.flashFire=a.flashFire;v.unburden=a.unburden;v.used.addAll(a.used);
                v.powerTrick=a.powerTrick;v.trap=a.trap;v.fury=a.fury;v.chain=a.chain;
                v.lastIncoming=a.lastIncoming;v.mirrorSource=a.mirrorSource;
                System.arraycopy(a.shared,0,v.shared,0,v.shared.length);
            }
        }
        return result;
    }
    private static Player.Member estimate(Scout.Seen s,Scout scout){
        var m=new Player.Member(scout.guess(s.species()));
        m.hp=s.hp()==0?0:Math.max(1,Math.round((float)m.hp*s.hp()/s.max()));
        m.status=s.status();if(m.status.equals("睡眠"))m.sleep=1;
        return m;
    }
    private static Player.Member copy(Player.Member m){
        var c=new Player.Member(m.build);
        c.hp=m.hp;c.item=m.item;c.status=m.status;c.poison=m.poison;c.sleep=m.sleep;
        c.initialSleep=m.initialSleep;c.externalSleep=m.externalSleep;c.harvest=m.harvest;
        c.moves=m.moves;c.pp=m.pp.clone();c.battleForm=m.battleForm;c.copied=m.copied;
        return c;
    }
    private static void side(Battlefield.Side a,Battlefield.Side b){
        b.wind=a.wind;b.spikes=a.spikes;b.rocks=a.rocks;b.toxic=a.toxic;
        b.screen=a.screen;b.reflect=a.reflect;b.safe=a.safe;b.mist=a.mist;
        b.swamp=a.swamp;b.sea=a.sea;b.rainbow=a.rainbow;b.lucky=a.lucky;b.lastFaint=a.lastFaint;
    }
}
