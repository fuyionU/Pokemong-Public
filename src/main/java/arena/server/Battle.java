package arena.server;

import arena.model.*;
import arena.model.State.*;
import arena.model.Roster.*;
import static arena.model.Training.Stat.*;
import static arena.model.Roster.Element.*;
import java.util.*;

/** 每次从锁定的指令生成一份行动表。招式可以换走行动者，但不能把行动交给替补。 */
final class Battle extends Battlefield {
    private final Effects effects=new Effects(this);
    private final Damage damage=new Damage(this);
    private record Action(Player actor,Player.Member member,Move move,int priority){}
    Battle(Player[] seats,Random random,List<Event> events){super(seats,random,events);}
    List<Matchup> matchups(Player p){
        if(!p.alive()||p.order!=null)return List.of();
        boolean struggle=p.exhausted();
        return active().filter(t->t.team()!=p.team()).map(t->{
            var row=new ArrayList<Effectiveness>();
            for(int i=0;i<p.current().moves.size();i++){
                if(struggle&&i==0)row.add(damage.preview(p,t,Roster.STRUGGLE));
                else if(p.usable(i))row.add(damage.preview(p,t,p.current().moves.get(i)));
                else row.add(Effectiveness.NONE);
            }
            return new Matchup(t.slot,List.copyOf(row));
        }).toList();
    }
    static boolean pivot(int id){return id==226||id==369||id==361||id==461;}
    void play(List<Player> players,int number){
        round=number;
        var queue=new ArrayList<Action>();
        var entering=new ArrayList<Player>();
        for(Player p:players){
            if(p.resting){
                p.resting=false;p.v.acted=true;
                note(p,"休息一回合");
            }else if(p.order.switching()){
                replace(p,p.order.target(),false);entering.add(p);
            }else queue.add(new Action(p,p.current(),p.move(),ItemEffects.priority(p,this)));
        }
        weather.entrants(entering);
        queue.sort(Comparator.<Action>comparingInt(a->-a.move.priority())
                .thenComparingInt(a->-a.priority)
                .thenComparingInt(a->(trick>0?1:-1)*speed(a.actor))
                .thenComparingInt(a->Math.floorMod(a.actor.slot-round+1,seats.length)));
        for(var a:queue)if(a.move.id()==264)note(a.actor,"开始集中精神！");
        for(var a:queue){
            Player p=a.actor;
            if(!p.alive()||p.current()!=a.member)continue;
            if(a.priority>0)note(p,"的先制之爪发动了！",Feedback.ITEM);
            int held=p.item();
            execute(p,a.move);
            if(p.current()==a.member){
                ItemEffects.afterMove(this,p,held);
                p.v.acted=true;
                if(p.followUp==null){p.v.forced=null;p.v.chain=0;}
            }
            for(Player q:seats){
                ItemEffects.restoreDrops(this,q);
                checkBerry(q);
            }
            if(losingSide>=0||eliminated(1-p.team()))break;
        }
        endTurn();
    }
    int backup(Player p){
        if(p.order!=null&&p.reserve(p.order.reserve()))return p.order.reserve();
        return p.reserves().stream().findFirst().orElse(-1);
    }
    private boolean canAct(Player p,Move m){
        var v=p.v;
        if(p.ability()==54&&v.turns%2==1){note(p,"因懒惰而没有行动。");return false;}
        if(p.flinched&&p.ability()!=39){note(p,"畏缩，无法行动");return false;}
        v.wasAsleep=p.current().sleep>0;
        if(v.wasAsleep){
            if(--p.current().sleep==0)cure(p);
            if(m.id()!=173&&m.id()!=214){note(p,"还在睡觉，无法行动",Feedback.SLEEP);return false;}
        }
        if(p.current().status.equals("冰冻")){
            if(m.id()!=394&&m.id()!=172&&m.id()!=221&&!chance(20)){note(p,"冰冻，无法行动",Feedback.FREEZE);return false;}
            cure(p);note(p,"解冻了。");
        }
        if(restricted(p,m,false)){note(p,m.name()+"受限，无法使用。");return false;}
        if(v.confusion>0){
            if(--v.confusion==0)note(p,"解除了混乱。");
            else if(chance(50)){
                int amount=(22*40*combatStat(p,ATTACK)/p.stat(DEFENSE)/50+2)*(85+random.nextInt(16))/100;
                loss(p,amount,"混乱中攻击自己",Feedback.CONFUSED);return false;
            }
        }
        if(v.love>=0&&seats[v.love].alive()&&chance(50)){note(p,"因着迷而无法行动！",Feedback.LOVE);return false;}
        if(p.current().status.equals("麻痹")&&chance(25)){note(p,"麻痹，无法行动",Feedback.PARALYSIS);return false;}
        return true;
    }
    private void execute(Player p,Move selected){
        var v=p.v;
        p.destinyBond=v.grudge=false;
        boolean returning=v.forced!=null||p.hidden||p.charging;
        p.hidden=p.charging=false;
        int slot=p.order.move();
        Move m=selected;
        if(!returning&&v.encoreUntil>0&&pp(p,v.encore)>0&&m!=Roster.STRUGGLE){
            m=Roster.move(v.encore);slot=p.current().moves.indexOf(m);
        }
        if(!canAct(p,m)){v.fury=v.guardChain=0;return;}
        int id=m.id();
        Player t=seats[p.order.target()];
        if(id==270)t=active().filter(q->q!=p&&q.team()==p.team()).findFirst().orElse(p);
        else if(id==367&&(!t.alive()||p.team()!=t.team()))t=p;
        else if(m.ally()&&id!=367||id==174&&!p.has(GHOST))t=p;
        else if(!t.alive()||!m.canTarget(t==p,t.team()==p.team()))t=enemy(p);
        if(t==null&&id!=117)return;
        if(!returning&&m!=Roster.STRUGGLE){
            if(p.current().pp[slot]==0){fail(p);return;}
            p.current().pp[slot]--;
            if(p.held().choice())v.choice=slot;
        }
        if(id!=210)v.fury=0;
        if(id!=182&&id!=197&&id!=203)v.guardChain=0;
        if(v.lastMove!=id)v.repeats=0;
        v.lastMove=id;v.used.add(id);
        int previous=lastMove;
        lastMove=id;
        use(p,t==null?p:t,m,slot,returning,previous,0,1);
    }
    private void repeat(Player p,Move m,Player t){
        p.v.forced=m;
        p.followUp=new Player.Order(p.order.move(),t.slot,p.order.reserve());
    }
    private void use(Player p,Player t,Move m,int slot,boolean returning,int previous,int depth,double scale){
        if(depth>4){fail(p);return;}
        int id=m.id();
        var v=p.v;
        if(!m.area()&&!m.ally()&&t.team()!=p.team()&&id!=191&&id!=390&&id!=446)
            for(Player q:seats)if(q.alive()&&q.team()!=p.team()&&q.v.followMe){t=q;break;}
        if(id==174)t=p.has(GHOST)?(t.team()!=p.team()?t:enemy(p)):p;
        if(t==null)return;
        if(id==37||id==80||id==200||id==253){
            var targets=active().filter(q->q.team()!=p.team()).toList();
            if(targets.isEmpty())return;
            t=pick(targets);
        }
        events.add(new Event(p.slot,t.slot,0,p.tag()+" 使用了"+m.name()+"！",Kind.ACTION,p.current().species,id));
        if(id==173&&!v.wasAsleep||id==214&&!v.wasAsleep||id==252&&v.turns!=0||id==264&&v.hitBody
                ||id==389&&!attacking(t)||id==387&&(p.current().moves.size()<2||
                p.current().moves.stream().anyMatch(move->!v.used.contains(move.id())))){fail(p);return;}
        if(id==118||id==119||id==214||id==267||id==274||id==382||id==383){
            Move called=call(p,t,id,previous);
            if(called==null||restricted(p,called,false)){fail(p);return;}
            lastMove=called.id();
            Player target=called.ally()?p:t.team()!=p.team()?t:enemy(p);
            if(target!=null)use(p,target,called,slot,false,id,depth+1,id==382?1.5:scale);
            return;
        }
        if(id==117){
            if(!returning){v.chain=2;v.bideDamage=0;v.bideTarget=-1;}
            if(v.chain-->0){repeat(p,m,p);note(p,"正在忍耐！");return;}
            if(v.bideDamage==0){fail(p);return;}
            t=seats[v.bideTarget];
            if(!t.alive())t=enemy(p);
            if(t==null)return;
        }
        if(id==68||id==243||id==368){
            if(p.lastDamage==0||id!=368&&p.lastCategory!=m.category()||!seats[p.lastAttacker].alive()
                    ||seats[p.lastAttacker].team()==p.team()){fail(p);return;}
            t=seats[p.lastAttacker];
        }
        if(!returning){
            switch(id){
                case 19,91,291,340,467 -> {
                    if(ItemEffects.powerHerb(p,this))break;
                    p.hidden=true;repeat(p,m,t);note(p,"暂时离开了视野！");return;}
                case 13,76,130,143 -> {
                    if(id==76&&weather.effective()==Weather.SUN)break;
                    if(id==130)p.boost(DEFENSE,1);
                    if(ItemEffects.powerHerb(p,this))break;
                    p.charging=true;repeat(p,m,t);note(p,"正在蓄力！");return;
                }
            }
        }
        if(id==37||id==80||id==200||id==253){
            if(!returning)v.chain=2+random.nextInt(id==253?4:2);
            if(id==253)for(Player q:seats)if(q.alive()&&q.current().sleep>0&&q.ability()!=43){cure(q);note(q,"被吵醒了。");}
        }
        if(m.category()==Category.STATUS){
            if(stealable(id))for(Player q:seats)if(q!=p&&q.alive()&&q.v.snatch){
                q.v.snatch=false;note(q,"抢走了"+m.name()+"的效果！");
                effects.apply(q,q,m,slot);return;
            }
            if(m.area()){
                for(Player q:seats)if(q.alive()&&q!=p&&(id==298||q.team()!=p.team()))effects.apply(p,q,m,slot);
            }else effects.apply(p,t,m,slot);
            return;
        }
        if(m.area()){
            boolean hitsAlly=id==222||format!=Format.FREE&&(id==57||id==89||id==120||id==153||id==435||id==436);
            var targets=active().filter(q->q!=p&&(hitsAlly||q.team()!=p.team())).toList();
            int magnitude=0;
            if(id==222){
                int roll=random.nextInt(100);
                int level=roll<5?4:roll<15?5:roll<35?6:roll<65?7:roll<85?8:roll<95?9:10;
                magnitude=new int[]{10,30,50,70,90,110,150}[level-4];note(p,"震级 "+level+"！");
            }
            for(Player q:targets)if(p.alive())damage.hit(p,q,m,targets.size()>1,scale,magnitude);
            if(id==120||id==153){
                if(p.alive())loss(p,p.current().hp,m.name());
                if(format.selfKo()&&eliminated(0)&&eliminated(1))losingSide=p.team();
            }
            return;
        }
        boolean hit=damage.hit(p,t,m,false,scale,0);
        if(id==255&&v.stock>0)clearStock(p);
        if(!p.alive())return;
        if(id==210)v.fury=hit?Math.min(v.fury+1,4):0;
        if(id==205||id==301){
            if(hit&&++v.chain<5)repeat(p,m,t);
        }else if(id==37||id==80||id==200||id==253){
            if(--v.chain>0&&hit)repeat(p,m,t);
            else if(id!=253&&v.chain==0)confuse(p,true);
        }else if(id==369&&hit&&backup(p)>=0&&Arrays.stream(seats).anyMatch(q->q.team()!=p.team()&&q.totalHp()>0))
        {
            ItemEffects.afterMove(this,p,p.item());
            if(p.alive())switchIn(p,backup(p),false);
        }
    }
    private boolean attacking(Player p){
        return !p.v.acted&&p.order!=null&&!p.order.switching()&&p.move().category()!=Category.STATUS;
    }
    private boolean stealable(int id){
        return switch(id){
            case 14,54,74,96,97,104,105,106,107,110,111,112,113,115,116,133,135,151,156,159,164,187,
                 208,215,219,234,235,236,254,256,268,275,287,294,303,312,322,334,336,339,347,349,355,
                 366,381,392,393,397,417,455,456 -> true;
            default -> false;
        };
    }
    private boolean callable(int id,int via){
        if(!Roster.enabled(id)||id==via)return false;
        if(via==214)return switch(id){case 13,19,76,91,117,130,143,253,264,274,291,340,382,448,467 -> false;default -> true;};
        return switch(id){
            case 68,102,118,119,166,182,197,203,214,243,264,266,270,271,274,277,289,343,364,382,383,415,448 -> false;
            default -> true;
        };
    }
    private Move call(Player p,Player t,int via,int previous){
        List<Move> choices=new ArrayList<>();
        switch(via){
            case 118 -> {for(int i=1;i<=467;i++)if(callable(i,via)&&!p.current().moves.contains(Roster.move(i)))choices.add(Roster.move(i));}
            case 119 -> {if(callable(p.v.lastIncoming,via))return Roster.move(p.v.lastIncoming);}
            case 214 -> {for(Move m:p.current().moves)if(callable(m.id(),via))choices.add(m);}
            case 267 -> {return Roster.move(161);}
            case 274 -> {for(var q:p.party)if(q!=p.current())for(Move m:q.moves)if(callable(m.id(),via))choices.add(m);}
            case 382 -> {if(attacking(t)&&callable(t.move().id(),via))return t.move();}
            case 383 -> {if(callable(previous,via))return Roster.move(previous);}
        }
        return choices.isEmpty()?null:pick(choices);
    }
    void clearStock(Player p){
        p.boost(DEFENSE,-p.v.stockDef);p.boost(RESIST,-p.v.stockSpDef);
        p.v.stock=p.v.stockDef=p.v.stockSpDef=0;
    }
    boolean missed(Player p,Player t,Move m){
        int id=m.id();
        if(t.protectedTurn&&id!=467&&id!=364&&id!=272&&id!=248&&id!=353){note(t,"守住了攻击！");return true;}
        if(p.v.lockTarget==t.current()&&p.v.lockUntil==round||p.ability()==99||t.ability()==99)return false;
        int hiding=t.hidden&&t.v.forced!=null?t.v.forced.id():0;
        boolean hidden=t.hidden&&!(hiding==91&&(id==89||id==222)||hiding==291&&(id==57||id==250)
                ||(hiding==19||hiding==340)&&(id==16||id==87||id==239||id==327));
        Weather sky=weather.effective();
        int acc=sky.accuracy(m);
        if(!hidden&&acc==0)return false;
        if(!Weather.oneHit(id)){
            int ev=t.stages[Player.EVA];
            if(t.v.foresight||t.v.miracle)ev=Math.min(ev,0);
            int n=Math.max(-6,Math.min(6,p.stages[Player.ACC]-ev+(gravity>0?2:0)));
            acc=n>=0?acc*(3+n)/3:acc*3/(3-n);
            acc=ItemEffects.accuracy(p,t,acc);
            if(p.ability()==14)acc=acc*13/10;
            if(t.ability()==8&&sky==Weather.SAND||t.ability()==81&&sky==Weather.HAIL)acc=acc*4/5;
            acc=sky.adjustAccuracy(id,acc);
        }
        if(!hidden&&chance(acc))return false;
        note(p,"的"+m.name()+"没有命中"+t.pet().name()+"！");
        return true;
    }
}
