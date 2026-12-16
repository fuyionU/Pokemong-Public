package arena.client;

import arena.model.State;
import arena.model.State.*;
import java.util.ArrayList;
import java.util.List;

/** 用结算前的场上成员逐条播放结果。服务端的下一只精灵只在 DEPLOY 时出现。 */
final class Playback {
    private List<Event> events=List.of();
    private Unit[] actors;
    private int step;
    private long started,sequence;
    long sequence(){return sequence;}
    private boolean skip;
    private java.util.concurrent.CompletableFuture<MoveFx.Clip> pending;
    MoveFx.Clip clip(){return pending==null?null:pending.getNow(null);}
    int round;
    arena.model.Weather.Sky sky;
    boolean active(){return step<events.size();}
    Event event(){return active()?events.get(step):null;}
    boolean skipped(){return skip;}
    void clear(){events=List.of();step=0;actors=null;pending=null;skip=false;}
    void begin(State before,List<Event> events,long now){
        this.events=events;
        round=before.round();sky=before.sky();
        actors=new Unit[before.size()];
        for(Unit u:before.units())actors[u.seat()]=with(u,u.active(),u.party());
        step=0;
        start(now);
        events.stream().filter(e->e.moveId()>0).map(Event::moveId).distinct().limit(5).forEach(MoveFx::prepare);
    }
    private static Unit with(Unit u,int active,List<Member> party){
        return new Unit(u.seat(),u.name(),u.online(),u.ready(),false,active,party,u.hidden(),u.needsReplacement(),u.trainer());
    }
    private void start(long now){
        started=now;skip=false;sequence++;
        Event e=event();
        pending=e!=null&&e.moveId()>0?MoveFx.prepare(e.moveId()):null;
        if(e!=null&&e.sky()!=null)sky=e.sky();
        if(e!=null&&e.kind()==Kind.FORM){
            Unit u=actors[e.to()];
            var party=new ArrayList<>(u.party());
            party.set(u.active(),u.current().withForm(e.species()));
            actors[e.to()]=with(u,u.active(),List.copyOf(party));
        }
        if(e!=null&&e.kind()==Kind.DEPLOY){
            Unit u=actors[e.to()];
            if(u.current().publicMax()>0){
                // 对手上场前没有发送过后备的资料。按登场事件生成可见成员。
                var shown=Member.shown(e.species(),e.entryHp(),e.entryMax(),e.entryStatus(),"");
                actors[e.to()]=new Unit(u.seat(),u.name(),u.online(),u.ready(),false,0,List.of(shown),
                        Math.max(0,u.hidden()-(u.hp()==0?1:0)),false,u.trainer());
                return;
            }
            for(int i=0;i<u.party().size();i++)if(u.party().get(i).species()==e.species()){
                var party=new ArrayList<>(u.party());
                // 天气形态换下即清空，毁坏的世界和已还原的谢米则跨换人保留。
                int dex=arena.model.Roster.get(e.species()).dex();
                if(dex!=487&&dex!=492)party.set(i,party.get(i).withForm(-1));
                actors[e.to()]=with(u,i,List.copyOf(party));
                break;
            }
        }
    }
    double progress(long now){
        if(!active()||event().kind().animationMs==0)return 1;
        int ms=event().kind().animationMs;
        // 将原片时间轴等比放进旁白时段，快进时仍需完整播放当前动作。
        if(pending!=null){
            var clip=clip();
            if(!pending.isDone())ms=1500;
            else if(clip!=null)ms=Math.min(1500,Math.max(ms,clip.duration()));
        }
        return Math.max(0,Math.min(1,(now-started)/(ms*1_000_000.0)));
    }
    private Unit changed(Unit u,Event e,double fraction){
        var members=new ArrayList<>(u.party());
        Member m=u.current();
        int hp=Math.max(0,Math.min(m.maxHp(),m.hp()+(int)Math.round(e.change()*fraction)));
        members.set(u.active(),new Member(m.build(),hp,m.status(),m.pp(),m.copied(),m.actual(),m.blocked(),m.trapped(),m.conditions(),m.itemId(),m.suppressed(),m.weatherForm(),m.publicMax(),m.traits()));
        return with(u,u.active(),List.copyOf(members));
    }
    Unit visible(int seat,double fraction){
        Unit u=actors[seat];
        Event e=event();
        if(e.to()==seat&&e.change()!=0){
            double amount=Math.min(1,Math.max(0,(fraction-.42)/.58));
            return changed(u,e,amount);
        }
        return u;
    }
    // 仅供 HP 槽的浅色拖影使用。跳过文字、换人或进入下一事件时不继承旧伤害。
    int trail(int seat,long now){
        Event e=event();
        if(e==null||e.to()!=seat||e.change()>=0||e.kind().animationMs==0)return 0;
        return visible(seat,progress(now-320_000_000L)).hp();
    }
    void skipText(){if(active())skip=true;}
    void tick(long now){
        if(!active())return;
        // 点击只能取消文字等待，任何帧都必须等本动作走完。
        if(progress(now)<1||(!skip&&now-started<State.TEXT_MS*1_000_000L))return;
        Event e=event();
        if(e.change()!=0)actors[e.to()]=changed(actors[e.to()],e,1);
        step++;
        start(now);
    }
}
