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
        boolean rocks;
        void clearHazards(){spikes=toxic=0;rocks=false;}
        void tick(){
            if(mist>0)mist--;
            if(screen>0)screen--;
            if(reflect>0)reflect--;
            if(safe>0)safe--;
            if(wind>0)wind--;
            if(lucky>0)lucky--;
        }
    }
    record Future(int round,int from,int damage,int move){}
    final Player[] seats;
    final Side[] sides={new Side(),new Side()};
    final int[] wishes,sacrifice;
    final Future[] futures;
    final Random random;
    final List<Event> events;
    int round,gravity,trick,lastMove;
    Format format=Format.FREE;
    int losingSide=-1;
    boolean eliminated(int team){
        return Arrays.stream(seats).noneMatch(p->p.team()==team&&p.totalHp()>0);
    }
    final BattleWeather weather=new BattleWeather(this);
    Battlefield(Player[] seats,Random random,List<Event> events){
        this.seats=seats;this.random=random;this.events=events;
        wishes=new int[seats.length];sacrifice=new int[seats.length];futures=new Future[seats.length];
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
            events.add(new Event(p.slot,p.slot,0,p.tag()+" 倒下了！",Kind.FAINT,p.current().species));
            release(p,false);
            weather.sync();
        }
    }
    void heal(Player p,Player t,int amount,String why){
        if(!t.alive()||t.v.healBlock>0)return;
        int value=Math.min(t.maxHp()-t.current().hp,Math.max(1,amount));
        if(value<=0)return;
        t.current().hp+=value;
        events.add(new Event(p.slot,t.slot,value,t.tag()+" 因"+why+"恢复了 "+value+" 点 HP！"));
    }
    int combatStat(Player p,Stat stat){
        int value=p.stat(stat);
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
        if(side(p).wind>0)speed*=2;
        if(weather.effective()==Weather.RAIN&&p.ability()==33||weather.effective()==Weather.SUN&&p.ability()==34)speed*=2;
        return Math.max(1,speed);
    }
    boolean grounded(Player p){
        return gravity>0||p.v.rooted||p.item()==278||!p.has(FLY)&&p.ability()!=26&&p.v.magnet==0;
    }
    int percent(Player p,Player t,Element type){
        if(type==null)return 100;
        if(type==GROUND&&!grounded(t))return 0;
        int ratio=100;
        for(var e:Element.values())if(t.has(e)){
            if(type==GROUND&&e==FLY||e==GHOST&&(type==NORMAL||type==FIGHT)&&(t.v.foresight||p.ability()==113)
                    ||type==PSYCHIC&&e==DARK&&t.v.miracle)continue;
            ratio=ratio*type.against(e)/100;
        }
        return ratio;
    }
    boolean uproar(){return active().anyMatch(p->p.v.forced!=null&&p.v.forced.id()==253);}
    void cure(Player t){
        t.current().status="";t.current().externalSleep=false;t.current().sleep=t.current().poison=0;t.v.nightmare=false;
    }
    boolean status(Player t,String value,boolean external){
        if(!t.alive()||value.isEmpty()||!t.current().status.isEmpty()||external&&side(t).safe>0)return false;
        int a=t.ability();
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
                    Player source=enemy(t);
                    if(source==null||source.v.encoreUntil==0||(!source.trapped&&!source.reserves().isEmpty())){
                        losingSide=1-t.team();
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
        if(value.equals("睡眠"))t.current().sleep=1+random.nextInt(3);
        note(t,"陷入了"+value+"状态！",condition(value));
        return true;
    }
    void confuse(Player t,boolean self){
        if(t.v.confusion>0||!self&&side(t).safe>0||t.ability()==20){note(t,"没有陷入混乱。");return;}
        t.v.confusion=2+random.nextInt(4);note(t,"陷入混乱！",Feedback.CONFUSED);
    }
    void drop(Player t,Stat stat,int amount){
        if(side(t).mist>0||t.ability()==29||t.ability()==73||stat==ATTACK&&t.ability()==52){
            note(t,"能力没有降低。");return;
        }
        int old=t.stages[stat.ordinal()];
        t.boost(stat,-amount);note(t,stat.label+"降低了 "+amount+" 级。",t.stages[stat.ordinal()]<old?Feedback.DOWN:Feedback.NONE);
    }
    void release(Player p,boolean passing){
        for(Player t:seats){
            if(!passing&&t.v.trap==p.slot)t.v.trap=-1;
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
        release(p,pass);
        p.switchTo(id);
        p.v.entered=p.v.acted=true;
        if(pass){
            old.passTo(p.v);
            System.arraycopy(stages,0,p.stages,0,stages.length);
        }
        deploy(p);
    }
    void deploy(Player p){
        events.add(new Event(p.slot,p.slot,0,p.tag()+" 上场！",Kind.DEPLOY,p.current().species,0,null,
                p.current().hp,p.maxHp(),p.current().status));
        var s=side(p);
        int wish=sacrifice[p.slot];sacrifice[p.slot]=0;
        if(s.rocks&&p.ability()!=98)loss(p,p.maxHp()*percent(p,p,ROCK)/800,"隐形岩");
        if(p.alive()&&grounded(p)){
            if(s.spikes>0&&p.ability()!=98)loss(p,p.maxHp()/new int[]{1,8,6,4}[s.spikes],"撒菱");
            if(p.alive()&&s.toxic>0){
                if(p.has(POISON)){s.toxic=0;note(p,"吸收了毒菱。");}
                else status(p,s.toxic==2?"剧毒":"中毒",true);
            }
        }
        if(wish!=0&&p.alive()){
            cure(p);heal(p,p,p.maxHp(),Roster.move(wish).name());
            if(wish==461)p.current().pp=p.current().moves.stream().mapToInt(Move::uses).toArray();
        }
        checkBerry(p);
    }
    boolean restricted(Player p,Move m,boolean selection){
        var v=p.v;
        int id=m.id();
        if(id==165)return false;
        if(format==Format.UXIE&&(id==194||id==195)&&p.reserves().isEmpty())return true;
        if(gravity>0&&switch(id){case 19,26,136,150,340,393 -> true;default -> false;})return true;
        if(v.healBlock>0&&switch(id){case 105,135,156,208,234,235,236,256,273,303,355,456 -> true;default -> false;})return true;
        if(v.taunt>0&&m.category()==Category.STATUS||v.disableUntil>0&&v.disabled==id)return true;
        if(selection&&(v.encoreUntil>0&&v.encore!=id||v.torment&&v.lastMove==id))return true;
        for(Player q:seats)if(q.team()!=p.team()&&q.alive()&&q.v.imprison&&q.current().moves.contains(m))return true;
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
            p.trapped=(v.rooted||v.trap>=0)&&p.item()!=295;
            for(int i=0;i<p.current().moves.size();i++)
                if((p.held().choice()&&v.choice>=0&&v.choice!=i)||restricted(p,p.current().moves.get(i),true))p.blocked|=1<<i;
            var text=new StringJoiner("  ");
            if(weather.snapshot().weather()!=Weather.CLEAR)text.add(weather.snapshot().condition());
            if(trick>0)text.add("空间"+trick);
            if(gravity>0)text.add("重力"+gravity);
            if(side(p).wind>0)text.add("顺风"+side(p).wind);
            if(side(p).reflect>0)text.add("反射壁"+side(p).reflect);
            if(side(p).screen>0)text.add("光墙"+side(p).screen);
            if(v.sub>0)text.add("替身"+v.sub);
            if(v.perish>=0)text.add("终焉"+v.perish);
            if(v.confusion>0)text.add("混乱");
            if(v.taunt>0)text.add("挑衅"+v.taunt);
            if(v.disableUntil>0)text.add("定身"+v.disableUntil);
            if(v.encoreUntil>0)text.add("再来一次"+v.encoreUntil);
            if(p.trapped)text.add("无法换人");
            if(v.suppressed||v.ability!=0)text.add(Profile.abilityName(p.ability()));
            if(v.changedType!=null)text.add(v.changedType.label+"属性");
            if(p.held().choice()&&v.choice>=0)text.add("讲究道具锁招");
            if(p.current().item!=p.item())text.add("道具失效");
            p.conditions=text.toString();
        }
    }
    int pp(Player p,int id){
        if(id==0)return 0;
        int i=p.current().moves.indexOf(Roster.move(id));
        return i<0?0:p.current().pp[i];
    }
    int consume(Player p){
        int item=p.current().item;
        p.hold(0);p.current().consumed=item;
        return item;
    }
    void checkBerry(Player p){
        if(p.alive()&&Profile.held(p.item()).berry())berry(p,p.item(),false);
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
        }else if((fling||half)&&(id==155||id>=158&&id<=163)&&m.hp<p.maxHp()&&p.v.healBlock==0){
            heal(p,p,id==155?10:p.maxHp()/(id==158?4:8),name);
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
        if(!fling)consume(p);
    }
    void endTurn(){
        // 先结算全场天气，避免屏蔽者因中毒等退场后仅有部分席位受到本轮天气影响。
        for(Player p:seats)if(p.alive())weather.residual(p);
        for(Player p:seats){
            p.flinched=p.protectedTurn=false;
            p.order=p.followUp;p.followUp=null;
            if(!p.alive())continue;
            var v=p.v;
            if(wishes[p.slot]==round)heal(p,p,p.maxHp()/2,"祈愿");
            if(p.item()==234)heal(p,p,p.maxHp()/16,"吃剩的东西");
            if(p.item()==281){
                if(p.has(POISON))heal(p,p,p.maxHp()/16,"黑色污泥");
                else if(p.ability()!=98)loss(p,p.maxHp()/8,"黑色污泥");
            }
            if(v.ring)heal(p,p,p.maxHp()/16,"水流环");
            if(v.rooted)heal(p,p,p.maxHp()/16,"扎根");
            if(v.seed>=0&&p.alive()&&p.ability()!=98){
                var recipient=seats[v.seed];
                int amount=Math.min(p.current().hp,Math.max(1,p.maxHp()/8));
                loss(p,amount,"寄生种子",Feedback.SEED);
                if(p.ability()==64)loss(recipient,amount,"污泥浆");
                else heal(recipient,recipient,amount,"寄生种子");
            }
            checkBerry(p);
            if(p.alive()&&p.ability()!=98){
                switch(p.current().status){
                    case "中毒","灼伤" -> loss(p,p.maxHp()/8,p.current().status,condition(p.current().status));
                    case "剧毒" -> loss(p,p.maxHp()*Math.min(15,++p.current().poison)/16,"剧毒",Feedback.POISON);
                }
                if(v.nightmare&&p.current().sleep>0)loss(p,p.maxHp()/4,"恶梦",Feedback.NIGHTMARE);
                if(v.cursed)loss(p,p.maxHp()/4,"咒术",Feedback.CURSE);
            }
            if(v.yawn==round)status(p,"睡眠",true);
            if(p.item()==288&&p.ability()!=98)loss(p,p.maxHp()/8,"附着针");
            if(p.item()==272)status(p,"剧毒",false);
            if(p.item()==273)status(p,"灼伤",false);
            var f=futures[p.slot];
            if(f!=null&&f.round==round&&p.alive()){
                if(!chance(weather.effective().adjustAccuracy(f.move,Roster.move(f.move).accuracy())))note(p,"避开了延迟攻击。");
                else if(v.sub>0)subDamage(p,f.damage);
                else if(p.item()==275&&p.current().hp==p.maxHp()&&f.damage>=p.maxHp()){
                    consume(p);if(p.maxHp()>1)loss(p,p.maxHp()-1,Roster.move(f.move).name(),Feedback.HIT);
                }else loss(p,f.damage,Roster.move(f.move).name(),Feedback.HIT);
            }
            if(v.perish>=0&&p.alive()){
                if(--v.perish==0)loss(p,p.current().hp,"终焉之歌");
                else note(p,"终焉之歌倒数 "+v.perish);
            }
            checkBerry(p);
            if(p.alive()&&p.ability()==3&&!v.entered)p.boost(SPEED,1);
            if(v.embargo>0)v.embargo--;
            if(v.magnet>0)v.magnet--;
            if(v.healBlock>0)v.healBlock--;
            if(v.taunt>0)v.taunt--;
            if(v.disableUntil>0)v.disableUntil--;
            if(v.encoreUntil>0)v.encoreUntil--;
            v.finishTurn();
        }
        for(Side s:sides)s.tick();
        weather.tick();
        if(gravity>0)gravity--;
        if(trick>0)trick--;
    }
    void subDamage(Player p,int amount){
        p.v.sub=Math.max(0,p.v.sub-amount);
        note(p,p.v.sub==0?"替身消失了！":"替身承受了攻击。",Feedback.SUBSTITUTE);
    }
}
