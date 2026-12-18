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
    Battle(Player[] seats,Random random,Weather.Sky sky){super(seats,random,new ArrayList<>(),sky);}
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
    private final List<Action> queue=new ArrayList<>();
    private int previousHit,chainPledge;
    private Player pledgePartner;
    private static boolean pledge(int id){return id>=518&&id<=520;}
    private static int priority(Player p,Move m){
        return m.priority()+(p.ability()==158&&m.category()==Category.STATUS?1:0);
    }
    boolean afterYou(Player target){
        for(int i=0;i<queue.size();i++)if(queue.get(i).actor==target&&queue.get(i).member==target.current()){
            queue.add(0,queue.remove(i));
            return true;
        }
        return false;
    }
    static boolean pivot(int id){return id==226||id==521||id==369||id==361||id==461;}
    void play(List<Player> players,int number){
        round=number;
        queue.clear();previousHit=0;pledgePartner=null;
        var switches=new ArrayList<Player>();
        for(Player p:players){
            if(p.resting){
                p.resting=false;p.v.acted=true;
                note(p,"休息一回合");
            }else if(p.order.switching())switches.add(p);
            else queue.add(new Action(p,p.current(),p.move(),ItemEffects.priority(p,this)));
        }
        var entering=new ArrayList<Player>();
        if(!switches.isEmpty()){
            sortActions();
            for(Player p:switches){
                var leaving=p.current();
                intercept(p);
                if(!p.alive()||p.current()!=leaving)continue;
                replace(p,p.order.target(),false);entering.add(p);
            }
        }
        weather.entrants(entering);
        sortActions();
        for(var a:queue)if(a.move.id()==264)note(a.actor,"开始集中精神！");
        while(!queue.isEmpty()){
            var a=queue.remove(0);
            act(a,null);
            if(losingSide>=0||eliminated(1-a.actor.team()))break;
        }
        endTurn();
        // 黑白的献祭留空场位至本回合结束，不能让新成员承受余下招式或本轮天气。
        if(format.gen5Mechanics()){
            var next=new ArrayList<Player>();
            for(Player p:seats)if(p.online&&!p.alive()&&p.v.successor>=0){
                int chosen=p.v.successor;
                p.v.successor=-1;
                if(!p.reserve(chosen))continue;
                p.switchTo(chosen);
                deploy(p);
                next.add(p);
            }
            weather.entrants(next);
        }
    }
    private void sortActions(){
        queue.sort(Comparator.<Action>comparingInt(a->-priority(a.actor,a.move))
                .thenComparingInt(a->-a.priority)
                .thenComparingInt(a->(trick>0||!format.gen5Mechanics()&&a.priority==-1?1:-1)*speed(a.actor))
                .thenComparingInt(a->Math.floorMod(a.actor.slot-round+1,seats.length)));
    }
    // 追打从尚未执行的行动中取出，先攻击即将离场的对手。不能再击中新上场的成员。
    private void intercept(Player departing){
        for(var action:List.copyOf(queue)){
            if(!departing.alive())break;
            var hunter=action.actor;
            if(action.move.id()!=228||hunter.team()==departing.team()||!hunter.alive()
                    ||hunter.current()!=action.member||hunter.v.encoreUntil>0&&hunter.v.encore!=228)continue;
            queue.remove(action);
            act(action,departing);
        }
    }
    private void act(Action a,Player departing){
        Player p=a.actor;
        if(!p.alive()||p.current()!=a.member)return;
        if(a.priority>0)note(p,"的先制之爪发动了！",Feedback.ITEM);
        int held=p.item();
        execute(p,a.move,departing);
        if(p.current()==a.member){
            ItemEffects.afterMove(this,p,held);
            p.v.acted=true;
            if(p.followUp==null){p.v.forced=null;p.v.chain=0;}
        }
        for(Player q:seats){
            ItemEffects.restoreDrops(this,q);
            checkBerry(q);
        }
    }
    boolean lastActor(){
        return queue.stream().noneMatch(a->a.actor.alive()&&a.actor.current()==a.member);
    }
    int backup(Player p){
        if(p.order!=null&&p.reserve(p.order.reserve()))return p.order.reserve();
        return p.reserves().stream().filter(id->p.partner==null||p.partner.claimed()!=id).findFirst().orElse(-1);
    }
    private boolean canAct(Player p,Move m){
        var v=p.v;
        if(active().anyMatch(q->q.v.carried==p.current())){note(p,"被带到空中，无法行动。");return false;}
        if(p.ability()==54&&v.turns%2==1){note(p,"因懒惰而没有行动。");return false;}
        if(p.flinched&&(p.ability()!=39||p.v.forcedFlinch)){
            if(p.ability()==80){p.boost(SPEED,1);note(p,"不屈之心提高了速度！",Feedback.UP);}
            note(p,"畏缩，无法行动");return false;
        }
        v.wasAsleep=p.current().sleep>0;
        if(v.wasAsleep){
            p.current().sleep=Math.max(0,p.current().sleep-(p.ability()==48?2:1));
            if(p.current().sleep==0)cure(p);
            if(m.id()!=173&&m.id()!=214&&!(p.ability()==48&&p.current().sleep==0)){note(p,"还在睡觉，无法行动",Feedback.SLEEP);return false;}
        }
        if(p.current().status.equals("冰冻")){
            if(m.id()!=503&&m.id()!=394&&m.id()!=172&&m.id()!=221&&!chance(20)){note(p,"冰冻，无法行动",Feedback.FREEZE);return false;}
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
        if(p.current().status.equals("麻痹")&&(format.gen5Mechanics()||p.ability()!=98)&&chance(25)){note(p,"麻痹，无法行动",Feedback.PARALYSIS);return false;}
        return true;
    }
    private void execute(Player p,Move selected,Player departing){
        var v=p.v;
        p.destinyBond=v.grudge=false;
        boolean returning=v.forced!=null||p.hidden||p.charging;
        p.hidden=p.charging=false;
        int slot=p.order.move();
        Move m=selected;
        if(!returning&&v.encoreUntil>0&&pp(p,v.encore)>0&&m!=Roster.STRUGGLE){
            slot=p.current().moveSlot(v.encore);m=p.current().moves.get(slot);
        }
        if(!canAct(p,m)){v.carried=null;v.fury=v.guardChain=0;return;}
        int id=m.id();
        boolean pursuit=id==228&&departing!=null;
        if(pursuit)m=new Move(m.name(),m.effect(),2*m.power(),m.priority(),m.uses(),m.help(),id,m.type(),m.category(),0);
        Player t=pursuit?departing:seats[p.order.target()];
        if(id==270)t=active().filter(q->q!=p&&q.team()==p.team()).findFirst().orElse(p);
        else if(id==367&&(!t.alive()||p.team()!=t.team()))t=p;
        else if(m.ally()&&id!=367||id==174&&!p.has(GHOST))t=p;
        else if(!t.alive()&&t!=p&&t.team()==p.team()&&m.category()!=Category.STATUS&&m.canTarget(false,true)){
            // 同伴换人时攻击该位置的新成员，空位则不能改打对手。
            v.carried=null;note(p,"选定的队友已离场，招式失败了。");return;
        }else if(!t.alive()||!m.canTarget(t==p,t.team()==p.team()))t=enemy(p);
        if(t==null&&id!=117){v.carried=null;return;}
        boolean swapped=!pursuit&&t!=null&&side(t).swapped&&t!=p&&!m.area()&&hasPartner(t);
        if(swapped)t=seats[t.slot^2];
        if(!returning&&m!=Roster.STRUGGLE){
            if(p.current().pp[slot]==0){fail(p);return;}
            if(t!=null&&!pursuit)t=abilities.redirect(p,t,m,damage.attackType(p,m));
            p.current().pp[slot]=Math.max(0,p.current().pp[slot]-abilities.ppCost(p,t,m));
            if(p.held().choice())v.choice=slot;
        }
        if(id!=210)v.fury=0;
        if(id!=182&&id!=197&&id!=203&&id!=469&&id!=501)v.guardChain=0;
        if(v.lastMove!=id)v.repeats=0;
        v.lastMove=id;v.used.add(id);
        int previous=lastMove;
        lastMove=id;
        if(swapped&&t==p){
            v.carried=null;note(p,"交换场地后无法对自己使用"+m.name()+"！");return;
        }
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
        if(depth>0||returning)t=abilities.redirect(p,t,m,damage.attackType(p,m));
        if(id==174)t=p.has(GHOST)?(t.team()!=p.team()?t:enemy(p)):p;
        if(t==null)return;
        if(m.randomOpponent()){
            var targets=active().filter(q->q.team()!=p.team()).toList();
            if(targets.isEmpty())return;
            t=targets.size()==1?targets.get(0):pick(targets);
        }
        events.add(new Event(p.slot,t.slot,0,p.tag()+" 使用了"+m.name()+"！",Kind.ACTION,p.current().species,id));
        if((id==120||id==153)&&abilities.damp(p)){note(p,"湿气阻止了爆炸！");return;}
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
                case 507 -> {
                    if(t.team()==p.team()||t.v.sub>0||t.hidden||missed(p,t,m)){fail(p);return;}
                    p.hidden=true;v.carried=t.current();repeat(p,m,t);note(t,"被带到空中！");return;
                }
                case 13,76,130,143,553,554 -> {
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
                for(Player q:seats)if(q.alive()&&q!=p&&(m.includesPartner(format)||q.team()!=p.team()))effects.apply(p,q,m,slot);
            }else effects.apply(p,t,m,slot);
            return;
        }
        var items=new ItemEffects.Attack();
        if(m.area()){
            boolean hitsAlly=m.includesPartner(format);
            var targets=active().filter(q->q!=p&&(hitsAlly||q.team()!=p.team()))
                    .filter(q->id!=485||Arrays.stream(Element.values()).anyMatch(e->p.has(e)&&q.has(e))).toList();
            int magnitude=0;
            if(id==222){
                int roll=random.nextInt(100);
                int level=roll<5?4:roll<15?5:roll<35?6:roll<65?7:roll<85?8:roll<95?9:10;
                magnitude=new int[]{10,30,50,70,90,110,150}[level-4];note(p,"震级 "+level+"！");
            }
            boolean affected=false;
            for(Player q:targets)if(p.alive())
                affected|=damage.hit(p,q,m,targets.size()>1,scale,magnitude,items);
            if(id==547&&affected&&p.originalPet().dex()==648&&p.ability()!=125)
                changeForm(p,p.originalPet().isForm()?Roster.byDex(648):Roster.byKey("meloetta-pirouette"));
            if(id==120||id==153){
                if(p.alive())loss(p,p.current().hp,m.name());
                if(format.selfKo()&&eliminated(0)&&eliminated(1))ruleLoss(p.team(),"自爆导致双方同时全灭，使用方负");
            }
            items.switchOut(this,p);
            return;
        }
        if(id==507){
            var carried=v.carried;v.carried=null;
            if(t.current()!=carried||t.has(FLY)){fail(p);return;}
        }
        if(id==497){
            if(echoTurn!=round)echoPower=echoTurn==round-1?Math.min(200,echoPower+40):40;
            echoTurn=round;
        }
        if(id==496){
            if(previousHit==496)scale*=2;
            var singer=queue.stream().filter(a->a.move.id()==496).findFirst();
            if(singer.isPresent())afterYou(singer.get().actor);
        }
        if(id==558&&previousHit==559||id==559&&previousHit==558)scale*=2;
        boolean combo=pledge(id)&&p==pledgePartner;
        if(pledge(id)&&!combo){
            for(var a:List.copyOf(queue))if(a.actor.team()==p.team()&&a.actor.alive()&&pledge(a.move.id())&&a.move.id()!=id&&afterYou(a.actor)){
                pledgePartner=a.actor;chainPledge=id;note(p,"等待队友合用誓约！");return;
            }
        }
        boolean substitute=t.v.sub>0;
        boolean hit=damage.hit(p,t,m,false,combo?scale*3:scale,0,items);
        previousHit=hit?id:0;
        if(hit&&id==515)loss(p,p.current().hp,m.name());
        if(hit&&!substitute&&(id==509||id==525)&&t.alive()&&!t.v.rooted&&(t.ability()!=21||p.breaksAbility())&&!t.reserves().isEmpty())
            switchIn(t,pick(t.reserves()),false);
        var attacker=p.current();
        boolean ejected=items.switchOut(this,p);
        if(p.current()!=attacker)return;
        if(combo&&hit){
            int missing=518+519+520-id-chainPledge;
            if(missing==518){side(t).sea=4;note(t,"陷入火海！");}
            if(missing==519){side(t).swamp=4;note(t,"陷入湿地！");}
            if(missing==520){side(p).rainbow=4;note(p,"一侧出现了彩虹！");}
        }
        if(id==255&&v.stock>0)clearStock(p);
        if(!p.alive())return;
        if(id==210)v.fury=hit?Math.min(v.fury+1,4):0;
        if(id==205||id==301){
            if(hit&&++v.chain<5)repeat(p,m,t);
        }else if(id==37||id==80||id==200||id==253){
            if(--v.chain>0&&hit)repeat(p,m,t);
            else if(id!=253&&v.chain==0)confuse(p,true);
        }else if((id==369||id==521)&&hit&&!ejected&&backup(p)>=0&&Arrays.stream(seats).anyMatch(q->q.team()!=p.team()&&q.totalHp()>0))
        {
            ItemEffects.afterMove(this,p,p.item());
            if(p.alive())intercept(p);
            if(p.alive()&&p.current()==attacker&&backup(p)>=0)switchIn(p,backup(p),false);
        }
    }
    private boolean attacking(Player p){
        return !p.v.acted&&p.order!=null&&!p.order.switching()&&p.move().category()!=Category.STATUS;
    }
    private boolean stealable(int id){
        return switch(id){
            case 361,461 -> format.gen5Mechanics();
            case 14,54,74,96,97,104,105,106,107,110,111,112,113,115,116,133,135,151,156,159,164,187,
                 208,215,219,234,235,236,254,256,268,275,287,294,303,312,322,334,336,339,347,349,355,
                 366,381,392,393,397,417,455,456 -> true;
            default -> false;
        };
    }
    private boolean callable(int id,int via){
        if(!Roster.enabled(id)||id==via)return false;
        if(via==214)return switch(id){case 13,19,76,91,117,130,143,253,264,274,291,340,382,448,467,507,553,554 -> false;default -> true;};
        return switch(id){
            case 68,102,118,119,166,182,197,203,214,243,264,266,270,271,274,277,289,343,364,382,383,415,448 -> false;
            default -> true;
        };
    }
    private Move call(Player p,Player t,int via,int previous){
        List<Move> choices=new ArrayList<>();
        switch(via){
            case 118 -> {for(int i=1;i<=467;i++)if(callable(i,via)&&p.current().moveSlot(i)<0)choices.add(Roster.move(i));}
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
        if(id!=364&&((side(t).wideGuard&&m.area()&&m.category()!=Category.STATUS)
                ||side(t).quickGuard&&m.priority()>0&&t.team()!=p.team())){note(t,"受到队伍防守的保护！");return true;}
        if(t.protectedTurn&&id!=467&&id!=364&&id!=272&&id!=248&&id!=353){note(t,"守住了攻击！");return true;}
        if(p.v.lockTarget==t.current()&&p.v.lockUntil==round||p.ability()==99||t.ability()==99)return false;
        int hiding=t.hidden&&t.v.forced!=null?t.v.forced.id():0;
        boolean hidden=active().anyMatch(q->q.v.carried==t.current())||t.hidden&&!(hiding==91&&(id==89||id==222)||hiding==291&&(id==57||id==250)
                ||(hiding==19||hiding==340||hiding==507)&&(id==479||id==542||id==16||id==87||id==239||id==327));
        Weather sky=weather.effective();
        int acc=sky.accuracy(m);
        if(!hidden&&(acc==0||t.v.telekinesis>0&&!Weather.oneHit(id)))return false;
        if(!Weather.oneHit(id)){
            int ev=id==533||id==498||p.ability()==109?0:t.effectiveStage(Player.EVA,p.breaksAbility());
            if(t.v.foresight||t.v.miracle)ev=Math.min(ev,0);
            int targetAbility=p.breaksAbility()?0:t.ability();
            int aim=targetAbility==109?0:p.effectiveStage(Player.ACC,false);
            int n=Math.max(-6,Math.min(6,aim-ev+(gravity>0?2:0)));
            if(targetAbility==147&&m.category()==Category.STATUS)acc=Math.min(acc,50);
            acc=n>=0?acc*(3+n)/3:acc*3/(3-n);
            acc=ItemEffects.accuracy(p,t,acc);
            if(targetAbility==77&&t.v.confusion>0)acc/=2;
            if(p.ability()==55&&m.category()==Category.PHYSICAL)acc=acc*4/5;
            if(active().anyMatch(q->q.team()==p.team()&&q.ability()==162))acc=acc*11/10;
            if(p.ability()==14)acc=acc*13/10;
            if(targetAbility==8&&sky==Weather.SAND||targetAbility==81&&sky==Weather.HAIL)acc=acc*4/5;
            acc=sky.adjustAccuracy(id,acc);
        }
        if(!hidden&&chance(acc))return false;
        note(p,"的"+m.name()+"没有命中"+t.pet().name()+"！");
        return true;
    }
}
