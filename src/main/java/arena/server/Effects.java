package arena.server;

import arena.model.*;
import arena.model.State.Feedback;
import arena.model.Roster.*;
import arena.model.Training.Stat;
import static arena.model.Training.Stat.*;
import static arena.model.Roster.Element.*;
import static arena.server.Player.*;
import java.util.*;

/** 变化招式。反射、替身和双打目标由服务器统一判断。 */
final class Effects {
    private final Battle b;
    Effects(Battle b){this.b=b;}
    private boolean reflectable(int id){
        return switch(id){
            case 18,28,39,43,45,46,47,48,50,73,77,78,79,81,86,92,95,103,108,109,134,137,139,142,
                 147,148,169,178,180,184,186,191,204,207,212,213,227,230,259,260,261,269,281,
                 313,319,320,321,335,373,377,390,432,445,446,464,477,487,493,494 -> true;
            default -> false;
        };
    }
    private boolean reflects(Player p,Player t){
        return t.v.magic||t.ability()==156&&!p.breaksAbility();
    }
    void apply(Player p,Player t,Move m,int slot){
        int id=m.id();
        boolean hazard=id==191||id==390||id==446;
        if(hazard)for(Player q:b.seats)if(q.team()==t.team()&&q.alive()&&reflects(p,q)){t=q;break;}
        if(p!=t&&reflects(p,t)&&reflectable(id)){
            b.note(t,"反弹了"+m.name()+"！");
            var tmp=p;p=t;t=tmp;
        }
        if(t!=p&&!hazard&&id!=270&&id!=367){
            if(b.missed(p,t,m))return;
            if(b.abilities.absorbs(p,t,m,p.normalizes(id)?NORMAL:m.type())){b.abilities.absorb(t);return;}
            if(t.v.sub>0&&switch(id){case 18,46,102,166,174,193,244,272,285,316,357,384,385,391,432 -> false;default -> true;}){
                b.note(t,"替身挡下了招式。");return;
            }
            if(reflectable(id)){t.v.lastIncoming=id;t.v.mirrorSource=p.slot;}
        }
        var v=p.v;var w=t.v;
        var side=b.side(p);var other=b.side(t);
        var a=p.current();var z=t.current();
        int[] stagesBefore=t.stages.clone();
        int last=w.lastMove;
        int prev=last==0?-1:z.moveSlot(last);
        switch(id){
            case 14 -> p.boost(ATTACK,2);
            case 18,46 -> {
                if(t.reserves().isEmpty()||w.rooted||t.ability()==21&&!p.breaksAbility()){b.fail(p);return;}
                b.switchIn(t,b.pick(t.reserves()),false);return;
            }
            case 28,108,134,148 -> {
                b.drop(p,t,ACC,1);return;
            }
            case 39,43,103 -> {b.drop(p,t,DEFENSE,id==103?2:1);return;}
            case 45,204,297 -> {b.drop(p,t,ATTACK,id==45?1:2);return;}
            case 47,77,78,79,86,92,95,137,139,142,147,261,320,464 -> {
                String status=switch(id){
                    case 77,139 -> "中毒";case 78,86,137 -> "麻痹";case 92 -> "剧毒";case 261 -> "灼伤";default -> "睡眠";
                };
                if(id==86&&b.percent(p,t,p.normalizes(id)?NORMAL:ELECTRIC)==0||!b.status(p,t,status,true))b.note(t,"没有受到影响。");
                return;
            }
            case 48,109,186,207,260,298 -> {
                if(id==207)t.boost(ATTACK,2);
                if(id==260)t.boost(SPECIAL,1);
                b.confuse(p,t,false);
                return;
            }
            case 50,180,227 -> {
                if(prev<0||z.pp[prev]==0){b.fail(p);return;}
                if(id==50){
                    if(w.disableUntil>0){b.fail(p);return;}
                    w.disabled=last;w.disableUntil=3+b.random.nextInt(4);
                }else if(id==227){
                    if(w.encoreUntil>0||last==227||last==102||last==166||last==119||last==448){b.fail(p);return;}
                    w.encore=last;w.encoreUntil=3+b.random.nextInt(5);
                }else z.pp[prev]=Math.max(0,z.pp[prev]-4);
                b.note(t,z.moves.get(prev).name()+(id==180?"的 PP 减少了。":id==50?"被封住了！":"被要求再来一次！"));return;
            }
            case 54,113,115,219,366,381 -> {
                int duration=p.item()==269?8:5;
                int left=switch(id){case 54->side.mist;case 113->side.screen;case 115->side.reflect;
                    case 219->side.safe;case 366->side.wind;default->side.lucky;};
                if(left>0){b.fail(p);return;}
                switch(id){
                    case 54->side.mist=5;case 113->side.screen=duration;case 115->side.reflect=duration;
                    case 219->side.safe=5;case 366->side.wind=b.format.gen5Mechanics()?4:3;case 381->side.lucky=5;
                }
            }
            case 73 -> {
                if(t.has(LEAF)||w.seed>=0){b.fail(p);return;}
                w.seed=p.slot;
            }
            case 74 -> {
                int n=b.format.gen5Mechanics()&&b.weather.effective()==Weather.SUN?2:1;
                if(b.format.gen5Mechanics())p.boost(ATTACK,n);
                p.boost(SPECIAL,n);
                b.note(p,(b.format.gen5Mechanics()?"攻击和特攻":"特攻")+"提高了 "+n+" 级。",Battlefield.stages(stagesBefore,p));
                return;
            }
            case 81,178,184 -> {b.drop(p,t,SPEED,id==81?1:2);return;}
            case 96,159,336 -> p.boost(ATTACK,1);
            case 97,397 -> p.boost(SPEED,2);
            case 100 -> {
                // 本作只有训练师对战。第四世代的瞬间移动在此模式中不能换人或逃离。
                b.note(p,"瞬间移动失败了，训练师对战中无法逃走。");return;
            }
            case 102,166 -> {
                if(prev<0||last==0||last==165||last==166||last==448||a.copied!=null||a.moves.get(slot).id()!=id
                        ||a.moveSlot(last)>=0||!Roster.enabled(last)){b.fail(p);return;}
                if(id==166){
                    if(!Roster.pool(a.species).containsKey(last)){b.fail(p);return;}
                    a.build=a.build.put(slot,last);
                }else{a.mimicSlot=slot;a.mimicPP=a.pp[slot];}
                var moves=new ArrayList<>(a.moves);moves.set(slot,id==166?Roster.moveFor(p.pet().dex(),last):z.moves.get(prev));a.moves=List.copyOf(moves);
                a.pp[slot]=id==102?5:moves.get(slot).uses();
                b.note(p,"学会了"+Roster.move(last).name()+"！");return;
            }
            case 104,107 -> {p.stage(EVA,1);if(id==107)v.small=true;}
            case 105,135,208,234,235,236,303,355,456 -> {
                if(a.hp==p.maxHp()){b.fail(p);return;}
                int amount=p.maxHp()/2;
                if(id==355){
                    if(p.has(FLY))v.roost=true;
                    if(b.format.gen5Mechanics())amount=(p.maxHp()+1)/2;
                }
                if(id>=234&&id<=236)amount=b.weather.effective().recovery(p.maxHp());
                b.heal(p,p,amount,m.name());return;
            }
            case 106,110,111 -> {p.boost(DEFENSE,1);if(id==111)v.curled=true;}
            case 112,151,334 -> p.boost(DEFENSE,2);
            case 114 -> b.active().forEach(q->{Arrays.fill(q.stages,0);q.v.stockDef=q.v.stockSpDef=0;});
            case 116 -> v.focus=true;
            case 133 -> p.boost(RESIST,2);
            case 144 -> {
                String before=p.tag();
                boolean success=p.transform(t);
                b.events.add(new State.Event(p.slot,p.slot,0,before+(success?" 变成了"+t.pet().name()+"！":" 变身失败。")));
                if(success)b.weather.sync();
                return;
            }
            case 150 -> {b.note(p,"什么也没发生。");return;}
            case 156 -> {
                if(a.hp==p.maxHp()||p.ability()==15||p.ability()==72||b.uproar()&&(p.ability()!=43||b.format.gen5Mechanics())
                        ||b.format.gen5Mechanics()&&p.ability()==102&&b.weather.effective()==Weather.SUN){b.fail(p);return;}
                b.cure(p);a.status="睡眠";a.initialSleep=a.sleep=2;b.heal(p,p,p.maxHp(),m.name());return;
            }
            case 160,176,293 -> {
                var user=p;
                List<Element> options=switch(id){
                    case 160 -> a.moves.stream().map(Move::type).filter(Objects::nonNull).filter(e->!user.has(e)).toList();
                    case 176 -> Arrays.stream(Element.values()).filter(e->v.lastType!=null&&v.lastType.against(e)<100&&!user.has(e)).toList();
                    default -> List.of(NORMAL);
                };
                if(options.isEmpty()||p.ability()==121){b.fail(p);return;}
                v.changedType=b.pick(options);b.note(p,"变成了"+v.changedType.label+"属性。");return;
            }
            case 164 -> {
                int cost=Math.max(1,p.maxHp()/4);
                if(a.hp<=cost||v.sub!=0){b.fail(p);return;}
                b.loss(p,cost,"制造替身");v.sub=cost;
            }
            case 169,212,335 -> {if(w.trap>=0){b.fail(p);return;}w.trap=p.slot;}
            case 170,199 -> {v.lockTarget=z;v.lockUntil=b.round+1;}
            case 171 -> {if(z.sleep==0||w.nightmare){b.fail(p);return;}w.nightmare=true;}
            case 174 -> {
                if(p.has(GHOST)){
                    if(w.cursed||p==t){b.fail(p);return;}
                    w.cursed=true;b.loss(p,p.maxHp()/2,"咒术");
                }else{p.boost(SPEED,-1);p.boost(DEFENSE,1);p.boost(ATTACK,1);}
            }
            case 182,197,203,469,501 -> {
                if(v.guardChain>0&&b.random.nextInt(1<<Math.min(8,v.guardChain))!=0){v.guardChain=0;b.fail(p);return;}
                v.guardChain++;
                if(id==203)v.endure=true;
                else if(id==469)side.wideGuard=true;
                else if(id==501)side.quickGuard=true;
                else p.protectedTurn=true;
            }
            case 187 -> {
                int cost=Math.max(1,p.maxHp()/2);
                if(a.hp<=cost||p.stages[ATTACK.ordinal()]>=6){b.fail(p);return;}
                b.loss(p,cost,"腹鼓");p.boost(ATTACK,12);
            }
            case 191,390,446 -> {
                if(id==191&&other.spikes<3)other.spikes++;
                else if(id==390&&other.toxic<2)other.toxic++;
                else if(id==446&&!other.rocks)other.rocks=true;
                else{b.fail(p);return;}
            }
            case 193,316 -> w.foresight=true;
            case 194 -> p.destinyBond=true;
            case 195 -> b.active().filter(q->q.ability()!=43&&q.v.perish<0).forEach(q->q.v.perish=4);
            case 201,240,241,258 -> {
                b.weather.move(p,id);return;
            }
            case 213,445 -> {
                if(a.build.profile().gender()*z.build.profile().gender()!=2||t.ability()==12&&!p.breaksAbility()){b.fail(p);return;}
                if(id==213)w.love=p.slot;else{b.drop(p,t,SPECIAL,2);return;}
            }
            case 215,312 -> b.cureTeam(p,id==215);
            case 220 -> {
                int avg=(a.hp+z.hp)/2;
                balance(p,avg);balance(t,avg);return;
            }
            case 226 -> {
                int reserve=b.backup(p);
                if(reserve<0){b.fail(p);return;}
                b.switchIn(p,reserve,true);return;
            }
            case 361,461 -> {
                if(b.backup(p)<0){
                    b.note(p,m.name()+"失败了，没有存活的后备精灵，不能复活已倒下的精灵。");return;
                }
                int reserve=p.order==null?-1:p.order.reserve();
                b.sacrifice[p.slot]=id;
                b.loss(p,a.hp,m.name());
                // 间接发动或超时没有预选，由本人在补位阶段选择。
                if(p.reserve(reserve)){
                    if(b.format.gen5Mechanics())v.successor=reserve;
                    else b.switchIn(p,reserve,false);
                }
                return;
            }
            case 230,432 -> {
                if(id==432){b.weather.defog();other.mist=other.screen=other.reflect=other.safe=0;other.clearHazards();}
                b.drop(p,t,EVA,1);
            }
            case 244 -> System.arraycopy(t.stages,0,p.stages,0,p.stages.length);
            case 254 -> {
                if(v.stock==3){b.fail(p);return;}
                v.stock++;
                if(p.stages[DEFENSE.ordinal()]<6){p.boost(DEFENSE,1);v.stockDef++;}
                if(p.stages[RESIST.ordinal()]<6){p.boost(RESIST,1);v.stockSpDef++;}
                b.note(p,"蓄力 "+v.stock+" 层。",Battlefield.stages(stagesBefore,p));return;
            }
            case 256 -> {
                if(v.stock==0||a.hp==p.maxHp()){b.fail(p);return;}
                b.heal(p,p,p.maxHp()/(1<<(3-v.stock)),m.name());b.clearStock(p);return;
            }
            case 259 -> w.torment=true;
            case 262 -> {b.drop(p,t,ATTACK,2);b.drop(p,t,SPECIAL,2);b.loss(p,a.hp,m.name());return;}
            case 266,476 -> v.followMe=true;
            case 268 -> {p.boost(RESIST,1);v.charge=b.round+1;}
            case 269 -> {if(w.taunt>0){b.fail(p);return;}w.taunt=3+b.random.nextInt(3);}
            case 270 -> {if(p==t||w.acted){b.fail(p);return;}w.help=true;}
            case 271,415 -> {
                if(a.item==0&&z.item==0||t.ability()==60&&!p.breaksAbility()||ItemEffects.locked(p)||ItemEffects.locked(t)){b.fail(p);return;}
                int swap=a.item;p.hold(z.item);t.hold(swap);
                b.note(p,"交换了道具，获得"+Profile.held(a.item).name()+"。");return;
            }
            case 272,285 -> {
                int own=p.baseAbility(),target=t.baseAbility();
                if(own==121||target==121||target==25||id==285&&own==25||id==272&&target==36&&b.format.gen5Mechanics()||own==target){b.fail(p);return;}
                v.ability=target;
                if(id==285)w.ability=own;
                gained(p);
                if(id==285)gained(t);
                return;
            }
            case 273 -> {
                var wish=b.wishes[p.slot];
                if(wish!=null&&wish.due()>=b.round){b.fail(p);return;}
                b.wishes[p.slot]=new Battlefield.Wish(b.round+1,p.maxHp()/2);
            }
            case 275 -> v.rooted=true;
            case 277 -> v.magic=true;
            case 278 -> {
                if(a.item!=0||a.consumed==0){b.fail(p);return;}
                p.hold(a.consumed);a.consumed=0;b.note(p,"取回了"+Profile.held(a.item).name()+"。");return;
            }
            case 281 -> {
                if(w.yawn>=b.round||!z.status.isEmpty()||other.safe>0&&p.ability()!=151||!p.breaksAbility()&&(t.ability()==15||t.ability()==72
                        ||t.ability()==102&&b.weather.effective()==Weather.SUN)){b.fail(p);return;}
                w.yawn=b.round+1;
            }
            case 286 -> v.imprison=true;
            case 287 -> b.cure(p);
            case 288 -> v.grudge=true;
            case 289 -> v.snatch=true;
            case 294,417 -> p.boost(SPECIAL,2);
            case 300 -> v.mud=true;
            case 313,319 -> {b.drop(p,t,RESIST,2);return;}
            case 321 -> {b.drop(p,t,ATTACK,1);b.drop(p,t,DEFENSE,1);return;}
            case 322,455 -> {p.boost(DEFENSE,1);p.boost(RESIST,1);}
            case 339 -> {p.boost(ATTACK,1);p.boost(DEFENSE,1);}
            case 346 -> v.water=true;
            case 347 -> {p.boost(SPECIAL,1);p.boost(RESIST,1);}
            case 349 -> {p.boost(ATTACK,1);p.boost(SPEED,1);}
            case 356 -> {
                if(b.gravity>0){b.fail(p);return;}
                b.gravity=5;
                for(Player q:b.seats){
                    q.v.magnet=0;
                    if(q.hidden&&q.v.forced!=null&&(q.v.forced.id()==19||q.v.forced.id()==340)){
                        q.hidden=false;q.followUp=null;q.v.forced=null;
                    }
                }
            }
            case 357 -> w.miracle=true;
            case 367 -> {
                var available=new ArrayList<Integer>();
                for(int i=1;i<8;i++)if(t.stages[i]<6)available.add(i);
                if(available.isEmpty()||w.sub>0){b.fail(p);return;}
                int i=b.pick(available);t.stage(i,2);
                b.note(t,(i==ACC?"命中":i==EVA?"闪避":Stat.values()[i].label)+"提高了 2 级。",Feedback.UP);return;
            }
            case 373 -> {if(w.embargo>0){b.fail(p);return;}w.embargo=5;}
            case 375 -> {
                String sent=a.status;
                if(!b.inflict(p,t,sent,true,Battlefield.Origin.SHIFT)){b.fail(p);return;}
                z.initialSleep=z.sleep=a.sleep;
                if(b.format.gen5Mechanics())b.abilities.synchronize(p,t,sent);
                b.cure(p);
                if(!b.format.gen5Mechanics())b.abilities.synchronize(p,t,sent);
                return;
            }
            case 377 -> {if(w.healBlock>0){b.fail(p);return;}w.healBlock=5;}
            case 379 -> v.powerTrick=!v.powerTrick;
            case 380 -> {
                if(w.suppressed||t.baseAbility()==121){b.fail(p);return;}
                w.suppressed=true;
                b.weather.sync();
                b.note(t,"特性失效了。");return;
            }
            case 388 -> {
                if(t.baseAbility()==121||t.baseAbility()==54){b.fail(p);return;}
                w.ability=15;gained(t);return;
            }
            case 384,385,391 -> {
                for(int i=1;i<8;i++)if(id==391||id==384&&(i==1||i==3)||id==385&&(i==2||i==4)){
                    int n=p.stages[i];p.stages[i]=t.stages[i];t.stages[i]=n;
                }
            }
            case 392 -> v.ring=true;
            case 393 -> {if(v.rooted||v.magnet>0||p.item()==278){b.fail(p);return;}v.magnet=5;}
            case 433 -> {b.trick=b.trick>0?0:5;b.note(p,b.trick>0?"扭曲了空间！":"空间恢复正常。");return;}
            case 468 -> {p.boost(ATTACK,1);p.stage(ACC,1);}
            case 470,471 -> {
                for(var stat:id==470?List.of(DEFENSE,RESIST):List.of(ATTACK,SPECIAL))
                    v.shared[stat.ordinal()]=w.shared[stat.ordinal()]=(p.neutral(stat)+t.neutral(stat))/2;
            }
            case 472 -> b.wonder=b.wonder==0?5:0;
            case 475 -> {p.boost(SPEED,2);v.lightened+=1000;}
            case 477 -> {
                if(w.rooted||w.grounded||w.telekinesis>0||t.item()==278){b.fail(p);return;}
                w.telekinesis=3;
            }
            case 478 -> b.magicRoom();
            case 483 -> {p.boost(SPECIAL,1);p.boost(RESIST,1);p.boost(SPEED,1);}
            case 487 -> {
                if(t.ability()==121){b.fail(p);return;}
                w.changedType=WATER;
            }
            case 489 -> {p.boost(ATTACK,1);p.boost(DEFENSE,1);p.stage(ACC,1);}
            case 493,494 -> {
                int next=id==493?86:p.ability();
                if(t.ability()==121||t.ability()==54||next==0||next==36||next==t.ability()||next==121){b.fail(p);return;}
                w.ability=next;gained(t);return;
            }
            case 495 -> {if(!b.afterYou(t)){b.fail(p);return;}}
            case 502 -> {
                if(!b.hasPartner(p)){b.fail(p);return;}
                side.swapped=!side.swapped;
            }
            case 504 -> {p.boost(DEFENSE,-1);p.boost(RESIST,-1);p.boost(ATTACK,2);p.boost(SPECIAL,2);p.boost(SPEED,2);}
            case 505 -> {
                if(p==t||w.healBlock>0||z.hp==t.maxHp()){b.fail(p);return;}
                b.heal(p,t,(t.maxHp()+1)/2,m.name());return;
            }
            case 508 -> {p.boost(ATTACK,1);p.boost(SPEED,2);}
            case 516 -> {
                if(a.item==0||z.item!=0||ItemEffects.locked(p)||ItemEffects.locked(t)){b.fail(p);return;}
                t.hold(a.item);p.hold(0);
            }
            case 526 -> {p.boost(ATTACK,1);p.boost(SPECIAL,1);}
            case 538 -> p.boost(DEFENSE,3);
            default -> throw new IllegalStateException("未处理的招式 "+m.name());
        }
        Feedback changed=Battlefield.stages(stagesBefore,t);
        String note=Roster.added(id)?m.name()+"生效了。":m.help().replace("敌方","");
        if(changed!=Feedback.NONE&&(t.ability()==126||t.ability()==86)){
            var diff=new StringJoiner("、");
            for(int i=1;i<t.stages.length;i++){
                int delta=t.stages[i]-stagesBefore[i];
                if(delta!=0)diff.add(Battlefield.stageName(i)+(delta>0?" +":" ")+delta);
            }
            note=Profile.abilityName(t.ability())+"，"+diff;
        }
        b.note(t,note,id==213?Feedback.LOVE:changed);
    }
    private void gained(Player p){
        int id=p.ability();
        b.weather.sync();
        b.note(p,"当前特性为"+Profile.abilityName(id)+"。");
        b.abilities.gained(p);
        b.abilities.retryTrace();
    }
    private void balance(Player p,int avg){
        int delta=Math.min(avg,p.maxHp())-p.current().hp;
        p.current().hp+=delta;
        b.events.add(new State.Event(p.slot,p.slot,delta,p.tag()+" 分担痛楚，HP 变为 "+p.current().hp+"。"));
    }
}
