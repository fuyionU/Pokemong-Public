package arena.server;

import arena.model.*;
import arena.model.Roster.*;
import arena.model.State.*;
import arena.model.Training.Stat;
import static arena.model.Training.Stat.*;
import static arena.model.Roster.Element.*;
import java.util.*;
import java.util.stream.Stream;

/** 一局独有的场地、位置、出入场和回合末规则。场地持续时间以回合末为扣减点。 */
class Battlefield {
    static final class Side {
        int mist,screen,reflect,safe,wind,lucky,spikes,toxic;
        boolean rocks,quickGuard,wideGuard,swapped;
        int sea,swamp,rainbow,lastFaint=-1;
        void clearHazards(){spikes=toxic=0;rocks=false;}
        void tick(){
            quickGuard=wideGuard=swapped=false;
            if(sea>0)sea--;
            if(swamp>0)swamp--;
            if(rainbow>0)rainbow--;
            if(mist>0)mist--;
            if(screen>0)screen--;
            if(reflect>0)reflect--;
            if(safe>0)safe--;
            if(wind>0)wind--;
            if(lucky>0)lucky--;
        }
    }
    record Future(int round,int from,int damage,int move,Element type,boolean breaksAbility){}
    final Player[] seats;
    final Side[] sides={new Side(),new Side()};
    record Wish(int due,int amount){}
    final Wish[] wishes;
    final int[] sacrifice;
    final Future[] futures;
    final Random random;
    final List<Event> events;
    int round,gravity,trick,lastMove,wonder,magic;
    int echoTurn=-2,echoPower,pickupOrder;
    void magicRoom(){
        magic=magic==0?5:0;
        for(var seat:seats)seat.v.magicRoom=magic>0;
    }
    void changeForm(Player p,int form){
        if(!p.alive()||p.current().copied!=null||p.current().appearance()==form)return;
        p.current().battleForm=form==p.current().species?-1:form;
        p.v.changedType=null;
        events.add(new Event(p.slot,p.slot,0,Roster.seat(p.slot)+" 变成了"+p.pet().shortName()+"！",Kind.FORM,form));
    }
    void zen(Player p){
        if(p.alive()&&p.originalPet().dex()==555&&p.current().copied==null)
            changeForm(p,p.ability()==161&&p.current().hp*2<p.maxHp()?Roster.byKey("darmanitan-zen"):Roster.byDex(555));
    }
    Format format=Format.FREE;
    int losingSide=-1;
    String lossReason="";
    void ruleLoss(int team,String reason){
        losingSide=team;
        lossReason=reason;
    }
    boolean eliminated(int team){
        return Arrays.stream(seats).noneMatch(p->p.team()==team&&p.totalHp()>0);
    }
    final AbilityEffects abilities=new AbilityEffects(this);
    final BattleWeather weather;
    Battlefield(Player[] seats,Random random,List<Event> events){
        this(seats,random,events,Weather.Sky.CLEAR_SKY);
    }
    Battlefield(Player[] seats,Random random,List<Event> events,Weather.Sky sky){
        weather=new BattleWeather(this,sky);
        this.seats=seats;this.random=random;this.events=events;
        wishes=new Wish[seats.length];sacrifice=new int[seats.length];futures=new Future[seats.length];
    }
    Side side(Player p){return sides[p.team()];}
    Stream<Player> active(){return Arrays.stream(seats).filter(Player::alive);}
    boolean hasPartner(Player p){return active().anyMatch(q->q!=p&&q.team()==p.team());}
    Player enemy(Player p){return active().filter(t->p.team()!=t.team()).findFirst().orElse(null);}
    <T> T pick(List<T> choices){return choices.get(random.nextInt(choices.size()));}
    boolean chance(int n){return random.nextInt(100)<n;}
    void note(Player p,String text){events.add(new Event(p.slot,p.slot,0,p.tag()+" "+text));}
    void note(Player p,String text,Feedback feedback){
        events.add(new Event(p.slot,p.slot,0,p.tag()+" "+text).withFeedback(feedback));
    }
    static Feedback stages(int[] before,Player p){
        if(Arrays.equals(before,p.stages))return Feedback.NONE;
        for(int i=0;i<before.length;i++)if(p.stages[i]>before[i])return Feedback.UP;
        return Feedback.DOWN;
    }
    private static Feedback condition(String status){
        return switch(status){
            case "灼伤" -> Feedback.BURN;
            case "中毒","剧毒" -> Feedback.POISON;
            case "睡眠" -> Feedback.SLEEP;
            case "麻痹" -> Feedback.PARALYSIS;
            case "冰冻" -> Feedback.FREEZE;
            default -> Feedback.NONE;
        };
    }
    void fail(Player p){note(p,"招式失败了。");}
    void indirect(Player p,int amount,String why){
        if(p.ability()!=98)loss(p,amount,why);
    }
    void loss(Player p,int amount,String why){loss(p,amount,why,Feedback.NONE);}
    void loss(Player p,int amount,String why,Feedback feedback){
        if(!p.alive())return;
        int cost=Math.min(p.current().hp,Math.max(1,amount));
        p.current().hp-=cost;
        events.add(new Event(p.slot,p.slot,-cost,p.tag()+" 因"+why+"损失了 "+cost+" 点 HP。").withFeedback(feedback));
        faint(p);
    }
    void faint(Player p){
        if(p.current().hp==0){
            side(p).lastFaint=round;
            events.add(new Event(p.slot,p.slot,0,p.tag()+" 倒下了！",Kind.FAINT,p.current().species));
            release(p,false);
            weather.sync();
        }
    }
    void heal(Player p,Player t,int amount,String why){
        if(t.v.healBlock==0)restoreHp(p,t,amount,why);
    }
    void passiveHeal(Player p,int amount,String why){
        if(!format.gen5Mechanics()||p.v.healBlock==0)restoreHp(p,p,amount,why);
    }
    private void restoreHp(Player p,Player t,int amount,String why){
        if(!t.alive())return;
        int value=Math.min(t.maxHp()-t.current().hp,Math.max(1,amount));
        if(value<=0)return;
        t.current().hp+=value;
        events.add(new Event(p.slot,t.slot,value,t.tag()+" 因"+why+"恢复了 "+value+" 点 HP！"));
    }
    int combatStat(Player p,Stat stat){return combatStat(p,stat,false);}
    int combatStat(Player p,Stat stat,boolean ignoreStages){return combatStat(p,stat,ignoreStages,false);}
    int combatStat(Player p,Stat stat,boolean ignoreStages,boolean ignoreAbility){
        Stat raw=wonder==0?stat:stat==DEFENSE?RESIST:stat==RESIST?DEFENSE:stat;
        int value=p.stat(raw,ignoreStages,ignoreAbility);
        if((stat==ATTACK||stat==SPECIAL)&&p.ability()==129&&p.current().hp*2<=p.maxHp())value=Math.max(1,value/2);
        if(stat==SPECIAL){
            if((p.ability()==57||p.ability()==58)&&(abilities.teammate(p,115-p.ability())
                    ||format.gen5Mechanics()&&abilities.teammate(p,p.ability())))value=value*3/2;
            if(p.ability()==138&&p.current().status.equals("灼伤"))value=value*3/2;
        }
        if(stat==ATTACK&&(p.ability()==55||p.ability()==137&&p.current().status.endsWith("毒")))value=value*3/2;
        if(weather.effective()==Weather.SUN){
            if(stat==SPECIAL&&p.ability()==94)value=value*3/2;
            if((stat==ATTACK||stat==RESIST)&&active().anyMatch(q->q.team()==p.team()&&q.ability()==122))
                value=value*3/2;
        }
        if(weather.effective()==Weather.SAND&&stat==RESIST&&p.has(ROCK))value=value*3/2;
        return value;
    }
    int speed(Player p){
        int speed=p.stat(SPEED);
        if(p.ability()==84&&p.v.unburden)speed*=2;
        if(p.ability()==95&&!p.current().status.isEmpty())speed=speed*3/2;
        if(side(p).wind>0)speed*=2;
        if(side(p).swamp>0)speed/=4;
        if(weather.effective()==Weather.SAND&&p.ability()==146)speed*=2;
        if(weather.effective()==Weather.RAIN&&p.ability()==33||weather.effective()==Weather.SUN&&p.ability()==34)speed*=2;
        return Math.max(1,speed);
    }
    boolean grounded(Player p){
        return grounded(p,false,false);
    }
    // 标靶仅移除属性免疫，撒菱、毒菱、沙穴仍按实际离地状态判断。
    private boolean grounded(Player p,boolean ignoreAbility,boolean ignoreFlying){
        if(gravity>0||p.v.rooted||p.v.grounded||p.item()==278)return true;
        return (ignoreFlying||!p.has(FLY))&&(ignoreAbility||p.ability()!=26)
                &&p.item()!=HeldItem.AIR_BALLOON&&p.v.magnet==0&&p.v.telekinesis==0;
    }
    int percent(Player p,Player t,Element type){
        if(type==null)return 100;
        boolean ring=t.item()==HeldItem.RING_TARGET;
        if(type==GROUND&&!grounded(t,p.breaksAbility(),ring))return 0;
        int ratio=100;
        for(var e:Element.values())if(t.has(e)){
            if(type==GROUND&&e==FLY||e==GHOST&&(type==NORMAL||type==FIGHT)&&(t.v.foresight||p.ability()==113)
                    ||type==PSYCHIC&&e==DARK&&t.v.miracle)continue;
            if(ring&&type.against(e)==0)continue;
            ratio=ratio*type.against(e)/100;
        }
        return ratio;
    }
    boolean uproar(){return active().anyMatch(p->p.v.forced!=null&&p.v.forced.id()==253);}
    void cure(Player t){
        t.current().cure();t.v.nightmare=false;
    }
    // 不能按场位整体跳过隔音。共用队伍只遍历一次，当前出战者以实时特性为准。
    void cureTeam(Player p,boolean sound){
        var seen=new HashSet<Player.Member>();
        for(Player q:seats)if(q.team()==p.team()&&q.online){
            for(var member:q.party){
                if(member.hp<=0||member.status.isEmpty()||!seen.add(member))continue;
                Player active=member==q.current()?q:q.partner!=null&&member==q.partner.current()?q.partner:null;
                int ability=active==null?member.build.profile().ability(Roster.get(member.appearance())):active.ability();
                if(sound&&!format.gen5Mechanics()&&ability==43)continue;
                if(active==null)member.cure();
                else{cure(active);note(active,"解除了异常状态！");}
            }
        }
    }
    boolean status(Player t,String value,boolean external){return status(null,t,value,external);}
    enum Origin { MOVE, CONTACT, SYNCHRONIZE, SHIFT, FIELD }
    boolean status(Player source,Player t,String value,boolean external){
        return inflict(source,t,value,external,source==null?Origin.FIELD:Origin.MOVE);
    }
    boolean inflict(Player source,Player t,String value,boolean external,Origin origin){
        boolean move=origin==Origin.MOVE||origin==Origin.SHIFT;
        boolean through=move&&source.ability()==151;
        if(!t.alive()||value.isEmpty()||!t.current().status.isEmpty()||external&&side(t).safe>0&&!through)return false;
        int a=move&&source.breaksAbility()?0:t.ability();
        if(a==102&&weather.effective()==Weather.SUN)return false;
        if(switch(value){
            case "中毒","剧毒" -> t.has(POISON)||t.has(STEEL)||a==17;
            case "睡眠" -> a==15||a==72||a!=43&&uproar();
            case "冰冻" -> t.has(ICE)||a==40||weather.effective()==Weather.SUN;
            case "灼伤" -> t.has(FIRE)||a==41;
            case "麻痹" -> a==7;
            default -> false;
        })return false;
        boolean sleep=value.equals("睡眠");
        if(external&&(sleep&&format.sleepLimit()||value.equals("冰冻")&&format==Format.DPP)){
            boolean occupied=Arrays.stream(seats).filter(p->p.online&&p.team()==t.team())
                    .flatMap(p->p.party.stream()).anyMatch(m->m.hp>0&&value.equals(m.status)&&(!sleep||m.externalSleep));
            if(occupied){
                if(format==Format.UXIE){
                    if(source==null)source=enemy(t);
                    if(source==null||source.v.encoreUntil==0||(!source.trapped&&!source.reserves().isEmpty())){
                        ruleLoss(1-t.team(),"违反多催条款");
                        note(t,"对方违反多催条款，判负。");
                    }else note(t,"对方受再来一次限制，豁免多催判负。");
                }else note(t,sleep?"限睡条款阻止了第二只入睡。":"限冻条款阻止了第二只冰冻。");
                if(format!=Format.UXIE||losingSide>=0)return false;
            }
        }
        t.current().externalSleep=sleep&&external;
        t.current().status=value;
        if(value.equals("冰冻")&&t.current().land()&&t.current().copied==null){
            t.v.changedType=null;
            events.add(new Event(t.slot,t.slot,0,"谢米因冰冻变回了陆上形态。",Kind.FORM,t.current().battleForm));
        }
        if(sleep)t.current().initialSleep=t.current().sleep=1+random.nextInt(3);
        note(t,"陷入了"+value+"状态！",condition(value));
        if(origin==Origin.MOVE||origin==Origin.CONTACT)abilities.synchronize(source,t,value);
        return true;
    }
    void confuse(Player t,boolean self){confuse(null,t,self);}
    void confuse(Player p,Player t,boolean self){
        if(t.v.confusion>0||!self&&side(t).safe>0&&(p==null||p.ability()!=151)||t.ability()==20&&(p==null||!p.breaksAbility())){note(t,"没有陷入混乱。");return;}
        t.v.confusion=2+random.nextInt(4);note(t,"陷入混乱！",Feedback.CONFUSED);
    }
    static String stageName(int i){
        return i==Player.ACC?"命中":i==Player.EVA?"闪避":Stat.values()[i].label;
    }
    void drop(Player source,Player t,Stat stat,int amount){drop(source,t,stat.ordinal(),amount);}
    void drop(Player source,Player t,int index,int amount){
        int ability=source.breaksAbility()?0:t.ability();
        if(side(t).mist>0&&source.ability()!=151||ability==29||ability==73||
                index==ATTACK.ordinal()&&ability==52||index==DEFENSE.ordinal()&&ability==145||
                index==Player.ACC&&ability==51){
            note(t,"能力没有降低。");return;
        }
        int old=t.stages[index];
        t.stage(index,-amount,source.breaksAbility());
        int delta=t.stages[index]-old;
        if(delta==0){note(t,"能力等级已到极限。");return;}
        note(t,stageName(index)+(delta<0?"降低了 ":"提高了 ")+Math.abs(delta)+" 级。",delta<0?Feedback.DOWN:Feedback.UP);
        if(t.ability()==128&&source.team()!=t.team()&&delta<0){
            t.boost(ATTACK,2);note(t,"不服输提高了攻击！",Feedback.UP);
        }
    }
    void bind(Player source,Player target,Move move){
        var v=target.v;
        if(!source.alive()||!target.alive()||v.bindingTurns>0)return;
        v.boundBy=source.slot;
        v.bindingMove=move.id();
        v.bindingBand=source.item()==HeldItem.BINDING_BAND;
        if(source.item()==286)v.bindingTurns=format.gen5Mechanics()?7:5;
        else if(format.gen5Mechanics())v.bindingTurns=4+random.nextInt(2);
        else v.bindingTurns=new int[]{2,2,2,3,3,3,4,5}[random.nextInt(8)];
        note(target,"被"+move.name()+"束缚住了！");
    }
    private void bindingDamage(Player p){
        var v=p.v;
        if(!p.alive()||v.bindingTurns==0)return;
        if(!seats[v.boundBy].alive()){v.unbind();return;}
        String name=Roster.move(v.bindingMove).name();
        indirect(p,p.maxHp()/(v.bindingBand?8:16),name);
        if(--v.bindingTurns==0){
            v.unbind();
            if(p.alive())note(p,"挣脱了"+name+"！");
        }
    }
    void release(Player p,boolean passing){
        for(Player t:seats){
            if((!passing||format.gen5Mechanics())&&t.v.trap==p.slot)t.v.trap=-1;
            if(t.v.boundBy==p.slot)t.v.unbind();
            if(t.v.love==p.slot)t.v.love=-1;
            if(t.v.lockTarget==p.current())t.v.lockTarget=null;
        }
    }
    void switchIn(Player p,int id,boolean pass){
        replace(p,id,pass);
        weather.entrants(List.of(p));
    }
    void replace(Player p,int id,boolean pass){
        var old=p.v;
        var stages=p.stages.clone();
        if(p.alive()&&p.ability()==144)restoreHp(p,p,p.maxHp()/3,"再生力");
        if(p.alive()&&p.ability()==30&&!p.current().status.isEmpty()){
            cure(p);note(p,"换下时通过自然回复解除了异常状态！");
        }
        release(p,pass);
        p.switchTo(id);
        p.v.entered=p.v.acted=true;
        if(pass){
            old.passTo(p.v,format.gen5Mechanics());
            System.arraycopy(stages,0,p.stages,0,stages.length);
        }
        deploy(p);
    }
    private void receiveWish(Player p,int id){
        if(id==0||!p.alive())return;
        var member=p.current();
        String name=Roster.move(id).name();
        boolean cured=!member.status.isEmpty();
        cure(p);
        heal(p,p,p.maxHp(),name);
        if(id==461){
            for(int i=0;i<member.moves.size();i++)member.pp[i]=member.moves.get(i).uses();
            note(p,"接受了新月舞，HP 和全部招式的 PP 已回满，异常状态已解除。");
        }else if(cured)note(p,"治愈之愿解除了异常状态！");
    }
    void deploy(Player p){
        p.v.magicRoom=magic>0;
        p.disguise();
        events.add(new Event(p.slot,p.slot,0,p.tag()+" 上场！",Kind.DEPLOY,p.current().species,0,null,
                p.current().hp,p.maxHp(),p.current().status));
        var s=side(p);
        int wish=sacrifice[p.slot];sacrifice[p.slot]=0;
        if(format.gen5Mechanics())receiveWish(p,wish);
        if(s.rocks&&p.ability()!=98)loss(p,p.maxHp()*percent(p,p,ROCK)/800,"隐形岩");
        if(p.alive()&&grounded(p)){
            if(s.spikes>0&&p.ability()!=98)loss(p,p.maxHp()/new int[]{1,8,6,4}[s.spikes],"撒菱");
            if(p.alive()&&s.toxic>0){
                if(p.has(POISON)){s.toxic=0;note(p,"吸收了毒菱。");}
                else if(p.ability()!=98||format.gen5Mechanics())status(p,s.toxic==2?"剧毒":"中毒",true);
            }
        }
        if(!format.gen5Mechanics())receiveWish(p,wish);
        checkBerry(p);
    }
    boolean restricted(Player p,Move m,boolean selection){
        var v=p.v;
        int id=m.id();
        if(id==165)return false;
        if(format==Format.UXIE&&(id==194||id==195)&&p.reserves().isEmpty())return true;
        if(gravity>0&&switch(id){case 19,26,136,150,340,393,477,507 -> true;default -> false;})return true;
        if(v.healBlock>0&&switch(id){
            case 105,135,156,208,234,235,236,256,273,303,355,361,456,461,505 -> true;
            default -> false;
        })return true;
        if(v.taunt>0&&m.category()==Category.STATUS||v.disableUntil>0&&v.disabled==id)return true;
        if(selection&&(v.encoreUntil>0&&v.encore!=id||v.torment&&v.lastMove==id))return true;
        for(Player q:seats)if(q.team()!=p.team()&&q.alive()&&q.v.imprison&&q.current().moveSlot(m.id())>=0)return true;
        return false;
    }
    void refresh(){
        for(Player p:seats){
            p.blocked=0;p.trapped=false;p.conditions="";
            if(!p.alive())continue;
            var v=p.v;
            if(v.encoreUntil>0&&pp(p,v.encore)<=0)v.encoreUntil=0;
            if(v.trap>=0&&!seats[v.trap].alive())v.trap=-1;
            if(v.love>=0&&!seats[v.love].alive())v.love=-1;
            int trap=abilities.trapAbility(p);
            p.trapped=(v.rooted||v.trap>=0||v.bindingTurns>0||trap!=0)&&p.item()!=295||active().anyMatch(q->q.v.carried==p.current());
            for(int i=0;i<p.current().moves.size();i++)
                if((p.held().choice()&&v.choice>=0&&v.choice!=i)||restricted(p,p.current().moves.get(i),true))p.blocked|=1<<i;
            var text=new StringJoiner("  ");
            if(weather.snapshot().weather()!=Weather.CLEAR)text.add(weather.snapshot().condition());
            if(magic>0)text.add("魔法空间"+magic);
            if(wonder>0)text.add("奇妙空间"+wonder);
            if(v.telekinesis>0)text.add("意念移物"+v.telekinesis);
            if(trick>0)text.add("空间"+trick);
            if(gravity>0)text.add("重力"+gravity);
            if(side(p).wind>0)text.add("顺风"+side(p).wind);
            if(side(p).reflect>0)text.add("反射壁"+side(p).reflect);
            if(side(p).screen>0)text.add("光墙"+side(p).screen);
            if(v.sub>0)text.add("替身"+v.sub);
            if(v.perish>=0)text.add("终焉"+v.perish);
            if(v.confusion>0)text.add("混乱");
            if(v.healBlock>0)text.add("回复封锁"+v.healBlock);
            if(v.taunt>0)text.add("挑衅"+v.taunt);
            if(v.disableUntil>0)text.add("定身"+v.disableUntil);
            if(v.encoreUntil>0)text.add("再来一次"+v.encoreUntil);
            if(v.bindingTurns>0)text.add(Roster.move(v.bindingMove).name()+"束缚"+v.bindingTurns);
            if(p.trapped)text.add(trap!=0?Profile.abilityName(trap)+" · 无法换人":"无法换人");
            if(p.slowStart())text.add("慢启动剩余"+(5-v.slowStartTurns)+"回合");
            if(p.ability()==158)text.add("恶作剧之心 · 变化先制 +1");
            else if(v.suppressed)text.add("特性失效");
            else if(v.ability!=0&&!p.slowStart())text.add(Profile.abilityName(p.ability()));
            if(v.changedType!=null)text.add(v.changedType.label+"属性");
            if(p.held().choice()&&v.choice>=0)text.add("讲究道具锁招");
            if(p.current().item!=p.item())text.add("道具失效");
            p.conditions=text.toString();
        }
    }
    int pp(Player p,int id){
        if(id==0)return 0;
        int i=p.current().moveSlot(id);
        return i<0?0:p.current().pp[i];
    }
    int consume(Player p){
        int item=p.current().item;
        p.hold(0);p.current().consumed=item;
        if(item!=0)p.v.pickupOrder=++pickupOrder;
        return item;
    }
    void eat(Player p){
        int id=consume(p);
        if(HeldItem.get(id).berry())p.current().harvest=id;
    }
    boolean canEat(Player p){
        return active().noneMatch(q->q.team()!=p.team()&&q.ability()==127);
    }
    void checkBerry(Player p){
        if(p.alive()&&p.held().berry()&&canEat(p))berry(p,p.item(),false);
    }
    void berry(Player p,int id,boolean fling){
        var m=p.current();
        boolean half=m.hp<=p.maxHp()/2,low=m.hp<=p.maxHp()/(p.ability()==82?2:4);
        String name=Profile.held(id).name();
        if(id>=149&&id<=153||id==157){
            if(!m.status.isEmpty()&&(id==157||m.status.equals(new String[]{"麻痹","睡眠","中毒","灼伤","冰冻"}[id-149])
                    ||id==151&&m.status.equals("剧毒")))cure(p);
            else if(id!=157||p.v.confusion==0)return;
            if(id==157)p.v.confusion=0;
        }else if(id==156&&p.v.confusion>0)p.v.confusion=0;
        else if(id==154){
            int slot=-1;
            for(int i=0;i<m.pp.length;i++)if(m.pp[i]==0){slot=i;break;}
            if(slot<0)return;
            m.pp[slot]=Math.min(10,m.copied==null?m.moves.get(slot).uses():5);
        }else if((fling||half)&&(id==155||id>=158&&id<=163)&&m.hp<p.maxHp()&&(!format.gen5Mechanics()||p.v.healBlock==0)){
            passiveHeal(p,id==155?10:p.maxHp()/(id==158?4:8),name);
            if(id>=159){
                Stat disliked=new Stat[]{ATTACK,SPECIAL,SPEED,RESIST,DEFENSE}[id-159];
                if(m.build.training().nature().down()==disliked)confuse(p,true);
            }
        }else if((fling||low)&&id>=201&&id<=207){
            if(id==206)p.v.focus=true;
            else if(id==207)p.stage(1+random.nextInt(5),2);
            else p.boost(new Stat[]{ATTACK,DEFENSE,SPEED,SPECIAL,RESIST}[id-201],1);
        }else return;
        note(p,"吃下了"+name+"。",Feedback.BERRY);
        if(!fling)eat(p);
    }
    void endTurn(){
        // 先结算全场天气，避免屏蔽者因中毒等退场后仅有部分席位受到本轮天气影响。
        for(Player p:seats)if(p.alive())weather.residual(p);
        for(Player p:seats)if(p.alive())abilities.recoverStatus(p);
        for(Player p:seats){
            p.flinched=p.protectedTurn=false;
            p.order=p.followUp;p.followUp=null;
            if(!p.alive())continue;
            var v=p.v;
            var wish=wishes[p.slot];
            if(wish!=null&&wish.due==round)heal(p,p,format.gen5Mechanics()?wish.amount:p.maxHp()/2,"祈愿");
            if(p.item()==234)passiveHeal(p,p.maxHp()/16,"吃剩的东西");
            if(p.item()==281){
                if(p.has(POISON))passiveHeal(p,p.maxHp()/16,"黑色污泥");
                else if(p.ability()!=98)loss(p,p.maxHp()/8,"黑色污泥");
            }
            if(v.ring)heal(p,p,p.maxHp()/16,"水流环");
            if(v.rooted)heal(p,p,p.maxHp()/16,"扎根");
            if(v.seed>=0&&p.alive()&&p.ability()!=98){
                var recipient=seats[v.seed];
                int amount=Math.min(p.current().hp,Math.max(1,p.maxHp()/8));
                loss(p,amount,"寄生种子",Feedback.SEED);
                if(recipient.item()==296)amount=amount*13/10;
                if(p.ability()==64)indirect(recipient,amount,"污泥浆");
                else heal(recipient,recipient,amount,"寄生种子");
            }
            checkBerry(p);
            if(p.alive()&&p.ability()!=98){
                if(p.ability()==90&&p.current().status.endsWith("毒")){
                    if(p.current().status.equals("剧毒"))p.current().poison++;
                    passiveHeal(p,p.maxHp()/8,"毒疗");
                }else switch(p.current().status){
                    case "中毒" -> loss(p,p.maxHp()/8,"中毒",Feedback.POISON);
                    case "灼伤" -> loss(p,p.maxHp()/(p.ability()==85?16:8),"灼伤",Feedback.BURN);
                    case "剧毒" -> loss(p,p.maxHp()*Math.min(15,++p.current().poison)/16,"剧毒",Feedback.POISON);
                }
                if(v.nightmare&&p.current().sleep>0)loss(p,p.maxHp()/4,"恶梦",Feedback.NIGHTMARE);
                if(v.cursed)loss(p,p.maxHp()/4,"咒术",Feedback.CURSE);
            }
            bindingDamage(p);
            if(v.yawn>0&&v.yawn==round)status(p,"睡眠",true);
            if(p.item()==288&&p.ability()!=98)loss(p,p.maxHp()/8,"附着针");
            if(p.item()==272)status(p,"剧毒",false);
            if(p.item()==273)status(p,"灼伤",false);
            var f=futures[p.slot];
            if(f!=null&&f.round==round&&p.alive()){
                if(!chance(weather.effective().adjustAccuracy(f.move,Roster.move(f.move).accuracy())))note(p,"避开了延迟攻击。");
                else delayedHit(p,f);
            }
            if(v.perish>=0&&p.alive()){
                if(--v.perish==0)loss(p,p.current().hp,"终焉之歌");
                else note(p,"终焉之歌倒数 "+v.perish);
            }
            checkBerry(p);
            abilities.endTurn(p);
            if(side(p).sea>0&&!p.has(FIRE)&&p.ability()!=98)loss(p,p.maxHp()/8,"火海");
            zen(p);
            if(v.telekinesis>0)v.telekinesis--;
            if(v.embargo>0)v.embargo--;
            if(v.magnet>0)v.magnet--;
            if(v.healBlock>0)v.healBlock--;
            if(v.taunt>0)v.taunt--;
            if(v.disableUntil>0)v.disableUntil--;
            if(v.encoreUntil>0)v.encoreUntil--;
            v.finishTurn();
        }
        abilities.badDreams();
        abilities.recoverItems();
        pickupOrder=0;
        for(Side s:sides)s.tick();
        weather.tick();
        if(gravity>0)gravity--;
        if(trick>0)trick--;
        if(wonder>0)wonder--;
        if(magic>0&&--magic==0)for(var seat:seats)seat.v.magicRoom=false;
    }
    private void delayedHit(Player p,Future f){
        if(abilities.telepathy(seats[f.from],p,f.breaksAbility))return;
        String name=Roster.move(f.move).name();
        int percent=f.type==null?100:percent(seats[f.from],p,f.type);
        int a=f.breaksAbility?0:p.ability();
        if(percent==0||f.type!=null&&a==25&&percent<=100){note(p,"不受"+name+"影响。");return;}
        int damage=Math.max(1,(int)(f.damage*percent/100.0*AbilityEffects.resistance(a,percent)));
        if(p.v.sub>0){subDamage(p,damage);ItemEffects.burstBalloon(this,p);return;}
        if(a==136&&p.current().hp==p.maxHp())damage=Math.max(1,damage/2);
        if(p.current().hp==p.maxHp()&&damage>=p.maxHp()){
            if(a==5&&format.gen5Mechanics()){
                damage=p.maxHp()-1;note(p,"结实保住了 1 HP！");
            }else if(p.item()==275){consume(p);damage=p.maxHp()-1;}
        }
        if(damage>0){
            loss(p,damage,name,Feedback.HIT);
            ItemEffects.burstBalloon(this,p);
            abilities.colorChange(p,f.type);
        }
    }
    void subDamage(Player p,int amount){
        p.v.sub=Math.max(0,p.v.sub-amount);
        note(p,p.v.sub==0?"替身消失了！":"替身承受了攻击。",Feedback.SUBSTITUTE);
    }
}
