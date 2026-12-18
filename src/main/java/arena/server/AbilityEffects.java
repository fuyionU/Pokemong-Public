package arena.server;

import arena.model.*;
import arena.model.Roster.*;
import arena.model.State.*;
import java.util.*;
import static arena.model.Roster.Element.*;
import static arena.model.Training.Stat.*;

/** 与场上其他位置、出入场时序和道具相关的特性。只读取当前有效特性，不按物种写死。 */
final class AbilityEffects {
    private final Battlefield field;
    AbilityEffects(Battlefield field){this.field=field;}

    static boolean sound(int id){
        return switch(id){
            case 45,46,47,48,103,173,195,215,253,304,319,320,405,448,496,497,547,555 -> true;
            default -> false;
        };
    }
    static boolean punch(int id){
        return switch(id){
            case 4,5,7,8,9,146,183,223,264,309,325,327,359,409,418 -> true;
            default -> false;
        };
    }
    boolean damp(Player attacker){
        return field.active().anyMatch(q->q.ability()==6&&(attacker==null||!attacker.breaksAbility()));
    }
    int trapAbility(Player p){
        for(Player q:field.seats)if(q.alive()&&q.team()!=p.team()){
            int a=q.ability();
            if(a==23&&p.ability()!=23||a==42&&p.has(STEEL)||a==71&&field.grounded(p))return a;
        }
        return 0;
    }
    boolean teammate(Player p,int ability){
        return field.active().anyMatch(q->q!=p&&q.team()==p.team()&&q.ability()==ability);
    }
    void enter(Player p){
        if(!p.alive())return;
        if(p.ability()==150){
            Player foe=field.seats[p.slot^1];
            if(!foe.alive()||foe.v.sub>0||foe.v.illusion>=0||foe.current().copied!=null)return;
            String name=p.tag();
            if(!p.transform(foe))return;
            field.events.add(new Event(p.slot,p.slot,0,name+" 的变身者发动，变成了"+p.pet().shortName()+"！",Kind.FORM,p.displayed()));
            field.weather.sync();
        }
        gained(p);
    }
    private boolean traceable(Player q){
        return switch(q.ability()){
            case 0,36,59,121,149,150,161 -> false;
            case 122 -> !field.format.gen5Mechanics();
            default -> true;
        };
    }
    void retryTrace(){
        if(!field.format.gen5Mechanics())
            field.active().filter(p->p.ability()==36&&!p.v.traced).forEach(this::trace);
    }
    private void trace(Player p){
        if(!field.format.gen5Mechanics()&&p.v.traced)return;
        var choices=field.active().filter(q->q.team()!=p.team()&&traceable(q)).toList();
        if(choices.isEmpty())return;
        Player q=field.pick(choices);
        p.v.traced=true;
        p.v.ability=q.ability();
        field.note(p,"复制了"+q.tag()+"的"+Profile.abilityName(p.ability())+"！");
        field.weather.sync();
        gained(p);
    }
    private int forewarnPower(Move m){
        if(Weather.oneHit(m.id()))return 150;
        if(m.category()==Category.STATUS)return 1;
        return switch(m.id()){
            case 68,243,368 -> 120;
            case 237 -> 80;
            case 251 -> field.format.gen5Mechanics()?80:10;
            default -> m.power()==0?80:m.power();
        };
    }
    private void forewarn(Player p){
        var moves=field.active().filter(q->q.team()!=p.team()).flatMap(q->q.current().moves.stream()).toList();
        if(moves.isEmpty())return;
        int top=moves.stream().mapToInt(this::forewarnPower).max().orElseThrow();
        var move=field.pick(moves.stream().filter(m->forewarnPower(m)==top).toList());
        field.note(p,"通过预知梦发现了对方的「"+move.name()+"」！");
    }
    void gained(Player p){
        field.weather.ability(p);
        switch(p.ability()){
            case 7 -> {if(p.current().status.equals("麻痹"))field.cure(p);}
            case 15,72 -> {if(p.current().sleep>0)field.cure(p);p.v.yawn=0;}
            case 17 -> {if(p.current().status.endsWith("毒"))field.cure(p);}
            case 20 -> p.v.confusion=0;
            case 12 -> p.v.love=-1;
            case 40 -> {if(p.current().status.equals("冰冻"))field.cure(p);}
            case 41 -> {if(p.current().status.equals("灼伤"))field.cure(p);}
            case 36 -> trace(p);
            case 108 -> forewarn(p);
            case 112 -> {
                p.v.slowStartTurns=0;
                field.note(p,"慢启动，前 5 回合攻击和速度减半。");
            }
            case 22 -> field.active().filter(q->q.team()!=p.team()&&q.v.sub==0)
                    .forEach(q->field.drop(p,q,ATTACK,1));
            case 88 -> {
                int diff=field.active().filter(q->q.team()!=p.team()).mapToInt(q->q.stat(DEFENSE)-q.stat(RESIST)).sum();
                var stat=diff<0?ATTACK:SPECIAL;
                p.boost(stat,1);field.note(p,"下载提高了"+stat.label+"！",Feedback.UP);
            }
            case 107 -> {
                if(field.active().anyMatch(q->q.team()!=p.team()&&q.current().moves.stream().anyMatch(m->
                        m.category()!=Category.STATUS&&(Weather.oneHit(m.id())||field.percent(q,p,m.type())>100))))
                    field.note(p,"的危险预知感受到了威胁！");
            }
            case 119 -> {
                var targets=field.active().filter(q->q.team()!=p.team()&&q.current().item!=0).toList();
                if(!targets.isEmpty()){
                    Player t=field.pick(targets);
                    field.note(p,"察觉到"+t.tag()+"携带了"+HeldItem.get(t.current().item).name()+"。");
                }
            }
        }
    }
    // 跟我来和愤怒粉优先。范围招式不改目标。预览和行动使用相同的选取顺序。
    Player redirect(Player p,Player target,Move m,Element type){
        if(m.area()||m.ally()||p==target||m.id()==191||m.id()==390||m.id()==446)return target;
        if(target.team()!=p.team())
            for(Player q:field.seats)if(q.alive()&&q.team()!=p.team()&&q.v.followMe)return q;
        int id=type==ELECTRIC?31:type==WATER?114:0;
        if(id==0||p.breaksAbility()||target.ability()==id)return target;
        Player fastest=null;
        for(Player q:field.seats)if(q!=p&&q.alive()&&q.ability()==id
                &&(fastest==null||field.speed(q)>field.speed(fastest)))fastest=q;
        return fastest==null?target:fastest;
    }
    int ppCost(Player p,Player target,Move m){
        if(m.ally())return 1;
        if(m.area()||m.id()==191||m.id()==390||m.id()==446)
            return 1+(int)field.active().filter(q->q.team()!=p.team()&&q.ability()==46).count();
        return target!=null&&target.team()!=p.team()&&target.ability()==46?2:1;
    }
    boolean telepathy(Player source,Player target,boolean breaksAbility){
        if(source==target||source.team()!=target.team()||breaksAbility||target.ability()!=140)return false;
        field.note(target,"用心灵感应避开了队友的攻击！");
        return true;
    }
    // 招式免疫在属性相克之后单独触发。变化招式也可能被避雷针、食草等吸收。
    boolean absorbs(Player p,Player t,Move m,Element type){
        if(p==t||p.breaksAbility())return false;
        return switch(t.ability()){
            case 43 -> sound(m.id());
            case 157 -> type==LEAF;
            case 10,78 -> type==ELECTRIC;
            case 11,87 -> type==WATER;
            case 18 -> type==FIRE&&(field.format.gen5Mechanics()||!t.current().status.equals("冰冻"));
            case 31 -> field.format.gen5Mechanics()&&type==ELECTRIC;
            case 114 -> field.format.gen5Mechanics()&&type==WATER;
            default -> false;
        };
    }
    void absorb(Player t){
        int a=t.ability();
        String name=Profile.abilityName(a);
        switch(a){
            case 43 -> field.note(t,"隔音挡下了招式！");
            case 18 -> {t.v.flashFire=true;field.note(t,"引火吸收了攻击。");}
            case 10,11,87 -> {field.note(t,name+"吸收了招式。");field.passiveHeal(t,t.maxHp()/4,name);}
            default -> {
                var stat=a==157?ATTACK:a==78?SPEED:SPECIAL;
                var before=t.stages.clone();t.boost(stat,1);
                field.note(t,name+"吸收了招式，"+stat.label+"上升！",Battlefield.stages(before,t));
            }
        }
    }
    static double resistance(int ability,int percent){
        return percent>100&&(ability==111||ability==116)?.75:1;
    }
    void colorChange(Player t,Element type){
        if(t.alive()&&t.ability()==16&&type!=null&&!t.has(type)){
            t.v.changedType=type;
            field.note(t,"发动变色，变成了"+type.label+"属性！");
        }
    }
    void synchronize(Player source,Player t,String status){
        if(source==null||source==t||t.ability()!=28||!source.alive())return;
        if(!status.endsWith("毒")&&!status.equals("灼伤")&&!status.equals("麻痹"))return;
        String reflected=!field.format.gen5Mechanics()&&status.equals("剧毒")?"中毒":status;
        field.note(t,"发动了同步！");
        field.inflict(t,source,reflected,true,Battlefield.Origin.SYNCHRONIZE);
    }
    private void contactStatus(Player source,Player target,String status){
        if(field.inflict(source,target,status,true,Battlefield.Origin.CONTACT))
            field.note(source,"的"+Profile.abilityName(source.ability())+"使"+target.tag()+status+"了！");
    }
    void onHit(Player p,Player t,Move m,boolean crit){
        if(t.alive()){
            if(crit&&t.ability()==83){
                t.stages[ATTACK.ordinal()]=6;field.note(t,"愤怒穴位令攻击升到最高！",Feedback.UP);
            }
            if(t.ability()==155&&(t.v.lastType==BUG||t.v.lastType==GHOST||t.v.lastType==DARK)){
                t.boost(SPEED,1);field.note(t,"胆怯提高了速度！",Feedback.UP);
            }
        }
        if(!Roster.contact(m.id())||!p.alive())return;
        switch(t.ability()){
            case 24,160 -> field.indirect(p,p.maxHp()/8,Profile.abilityName(t.ability()));
            case 9,27,38,49 -> {
                if(field.chance(30))contactStatus(t,p,switch(t.ability()){
                    case 9 -> "麻痹";
                    case 38 -> "中毒";
                    case 49 -> "灼伤";
                    default -> new String[]{"中毒","麻痹","睡眠"}[field.random.nextInt(3)];
                });
            }
            case 56 -> {
                if(p.current().build.profile().gender()*t.current().build.profile().gender()==2
                        &&p.ability()!=12&&t.alive()&&p.v.love<0&&field.chance(30)){
                    p.v.love=t.slot;field.note(p,"因迷人之躯陷入着迷！",Feedback.LOVE);
                }
            }
            case 106 -> {
                if(!t.alive()&&!damp(null))field.indirect(p,p.maxHp()/4,Profile.abilityName(106));
            }
            case 124 -> {
                if(t.alive()&&t.current().item==0&&p.current().item>0&&p.ability()!=60
                        &&!ItemEffects.locked(p)&&!ItemEffects.locked(t)){
                    t.hold(p.current().item);p.hold(0);
                    field.note(t,"顺手牵羊拿走了"+HeldItem.get(t.current().item).name()+"！",Feedback.ITEM);
                }
            }
            case 152 -> {
                if(p.ability()!=121){p.v.ability=152;field.weather.sync();field.note(p,"特性变成了木乃伊！");}
            }
        }
        if(t.alive()&&p.ability()==143&&t.ability()!=19&&field.chance(30))contactStatus(p,t,"中毒");
    }
    // 固定等级 50 的捡拾表。胜利后按报名特性判定，所得道具不写回存档。
    private int pickupReward(){
        int n=field.random.nextInt(100);
        if(n<30)return 79;
        if(n<90)return new int[]{78,27,25,2,28,50}[(n-30)/10];
        if(field.format.gen5Mechanics())return n<94?80:n<98?81:n==98?278:231;
        return n<94?108:n<98?107:n==98?38:214;
    }
    void rewards(Player winner){
        for(var member:winner.party){
            if(member.item!=0)continue;
            var pet=Roster.get(member.species);
            int ability=member.build.profile().ability(pet);
            if(ability==53&&field.chance(10))member.item=pickupReward();
            else if(ability==118&&field.format.gen5Mechanics()&&field.chance(25))member.item=HeldItem.HONEY.id();
            else continue;
            String who=field.format==Format.FREE?"队伍中的"+pet.shortName():"所在队伍";
            field.note(winner,who+"通过"+Profile.abilityName(ability)
                    +"获得了"+HeldItem.get(member.item).name()+"。",Feedback.ITEM);
        }
    }
    // 先尝试治愈，随后才扣除毒伤与灼伤。全场哈欠结算完毕后再判定梦魇。
    void recoverStatus(Player p){
        switch(p.ability()){
            case 61 -> {
                if(!p.current().status.isEmpty()&&(field.format.gen5Mechanics()?field.random.nextInt(3)==0:field.chance(30))){
                    field.cure(p);
                    field.note(p,"通过蜕皮解除了异常状态！");
                }
            }
            case 131 -> {
                for(var q:field.seats)if(q!=p&&q.alive()&&q.team()==p.team()&&!q.current().status.isEmpty()&&field.chance(30)){
                    field.cure(q);field.note(q,"治愈之心解除了异常状态！");
                }
            }
        }
    }
    void badDreams(){
        for(Player q:field.seats)if(q.alive()&&q.ability()==123){
            for(Player p:field.seats)if(p.alive()&&p.team()!=q.team()&&p.current().status.equals("睡眠")&&p.ability()!=98){
                field.loss(p,p.maxHp()/8,"梦魇",Feedback.NIGHTMARE);
                field.checkBerry(p);
            }
        }
    }
    // 收获和捡拾竞争同一份消耗记录。换人清掉本次出场的顺序，回收则清掉物品。
    void recoverItems(){
        var order=field.active().filter(p->p.ability()==139||p.ability()==53&&field.format.gen5Mechanics())
                .sorted(Comparator.comparingInt(field::speed).reversed()).toList();
        for(Player p:order){
            var m=p.current();
            if(m.item!=0)continue;
            if(p.ability()==139){
                if(m.harvest>0&&(field.weather.effective()==Weather.SUN||field.chance(50))){
                    int berry=m.harvest;p.hold(berry);m.consumed=0;
                    field.note(p,"收获了"+HeldItem.get(berry).name()+"！",Feedback.BERRY);
                    field.checkBerry(p);
                }
                continue;
            }
            Player source=field.active().filter(q->q!=p&&q.v.pickupOrder>0&&q.current().consumed!=0)
                    .max(Comparator.comparingInt(q->q.v.pickupOrder)).orElse(null);
            if(source==null)continue;
            int item=source.current().consumed;
            source.current().consumed=source.current().harvest=0;
            p.hold(item);
            field.note(p,"捡拾了"+HeldItem.get(item).name()+"！",Feedback.ITEM);
            field.checkBerry(p);
        }
        for(Player p:field.seats)p.v.pickupOrder=0;
    }
    void endTurn(Player p){
        if(!p.alive())return;
        switch(p.ability()){
            case 112 -> {
                if(p.slowStart()&&++p.v.slowStartTurns==5)field.note(p,"慢启动结束，攻击和速度恢复！",Feedback.UP);
            }
            case 3 -> {if(!p.v.entered)p.boost(SPEED,1);}
            case 141 -> {
                var up=new ArrayList<Integer>();
                var down=new ArrayList<Integer>();
                for(int i=1;i<p.stages.length;i++){
                    if(p.stages[i]<6)up.add(i);
                    if(p.stages[i]>-6)down.add(i);
                }
                int rise=up.isEmpty()?-1:field.pick(up);
                down.remove(Integer.valueOf(rise));
                StringBuilder text=new StringBuilder("心情不定");
                if(rise>0){p.stage(rise,2);text.append("，").append(Battlefield.stageName(rise)).append("上升");}
                if(!down.isEmpty()){
                    int fall=field.pick(down);p.stage(fall,-1);
                    text.append("，").append(Battlefield.stageName(fall)).append("下降");
                }
                field.note(p,text+"！",rise>0?Feedback.UP:Feedback.DOWN);
            }
        }
    }
}
