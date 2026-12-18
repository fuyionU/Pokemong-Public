package arena.server;

import arena.model.*;
import arena.model.Roster.*;
import arena.model.State.*;
import arena.model.Training.Stat;
import static arena.model.Training.Stat.*;
import static arena.model.Roster.Element.*;
import java.util.*;
import java.util.function.IntSupplier;

/** 攻击结算。固定伤害、一击必杀、延迟攻击与通常威力公式分别处理。 */
final class Damage {
    private final Battle b;
    Damage(Battle b){this.b=b;}
    private int mass(Player p,boolean ignore){
        int value=Profile.traits(p.pet()).weight()-p.v.lightened;
        if(!ignore&&p.ability()==134)value*=2;
        if(!ignore&&p.ability()==135)value/=2;
        if(p.item()==HeldItem.FLOAT_STONE)value/=2;
        return Math.max(1,value);
    }
    private int weight(Player p,boolean ignore){
        int w=mass(p,ignore);
        return w<100?20:w<250?40:w<500?60:w<1000?80:w<2000?100:120;
    }
    private int power(Player p,Player t,Move m,int magnitude,int item){
        var a=p.current();
        int friendship=a.build.profile().friendship();
        return switch(m.id()){
            case 67,447 -> weight(t,p.breaksAbility());
            case 175,179 -> {
                int ratio=a.hp*48/p.maxHp();
                yield ratio<=1?200:ratio<=4?150:ratio<=9?100:ratio<=16?80:ratio<=32?40:20;
            }
            case 205,301 -> m.power()<<(p.v.chain+(p.v.curled?1:0));
            case 210 -> m.power()<<p.v.fury;
            case 216 -> Math.max(1,friendship*2/5);
            case 217 -> {int roll=b.random.nextInt(10);yield roll<4?40:roll<7?80:roll==7?120:0;}
            case 218 -> Math.max(1,(255-friendship)*2/5);
            case 222 -> magnitude;
            case 255 -> 100*p.v.stock;
            case 284,323 -> Math.max(1,150*a.hp/p.maxHp());
            case 76,311 -> b.weather.effective().power(m);
            case 360 -> Math.min(150,1+25*b.speed(t)/b.speed(p));
            case 363 -> Profile.held(item).power();
            case 374 -> Profile.held(item).fling();
            case 376 -> new int[]{200,80,60,50,40}[Math.min(4,a.pp[p.order.move()])];
            case 378,462 -> 1+120*t.current().hp/t.maxHp();
            case 386 -> Math.min(200,60+20*Arrays.stream(t.stages).filter(n->n>0).sum());
            case 484,535 -> Math.min(120,Math.max(40,20+20*(mass(p,false)/mass(t,p.breaksAbility()))));
            case 486 -> switch(Math.min(4,b.speed(p)/b.speed(t))){case 0->40;case 1->60;case 2->80;case 3->120;default->150;};
            case 497 -> Math.max(40,b.echoPower);
            case 500 -> 20+20*Arrays.stream(p.stages).filter(n->n>0).sum();
            default -> m.power();
        };
    }
    // 预览只检查是否为固定伤害，实际命中后才取值（幻象波会使用战斗随机数）。
    private IntSupplier fixed(Player p,Player t,int id){
        return switch(id){
            case 12,32,90,329 -> ()->t.current().hp;
            case 49 -> ()->20;
            case 68,243 -> ()->2*p.lastDamage;
            case 69,101 -> ()->50;
            case 82 -> ()->40;
            case 117 -> ()->2*p.v.bideDamage;
            case 149 -> ()->25+b.random.nextInt(51);
            case 162 -> ()->Math.max(1,t.current().hp/2);
            case 283 -> ()->t.current().hp-p.current().hp;
            case 515 -> ()->p.current().hp;
            case 368 -> ()->3*p.lastDamage/2;
            default -> null;
        };
    }
    private boolean critical(Player p,Player t,Move m){
        if(b.side(t).lucky>0||!p.breaksAbility()&&(t.ability()==4||t.ability()==75))return false;
        if(m.id()==480||m.id()==524)return true;
        int stage=ItemEffects.criticalStage(p)+(p.v.focus?2:0)+(p.ability()==105?1:0)+switch(m.id()){
            case 2,13,75,143,152,163,177,238,299,314,342,348,400,421,427,440,444,454,460,529 -> 1;
            default -> 0;
        };
        return switch(stage){case 0->b.random.nextInt(16)==0;case 1->b.random.nextInt(8)==0;
            case 2->b.random.nextInt(4)==0;case 3->b.random.nextInt(3)==0;default->b.chance(50);};
    }
    private int hits(Player p,int id){
        return switch(id){
            case 24,41,155,458,530,544 -> 2;
            case 167 -> 3;
            case 3,4,31,42,131,140,154,198,292,331,333,350,541 -> p.ability()==92?5:new int[]{2,2,2,3,3,3,4,5}[b.random.nextInt(8)];
            default -> 1;
        };
    }
    private static boolean sheerForce(Player p,int id){
        return p.ability()==125&&switch(id){
            case 7,8,9,23,27,29,34,40,41,44,51,52,53,58,59,60,61,62,84,85,87,93,94,122,123,124,125,126,127,132,
                 143,145,146,157,158,161,172,173,181,188,189,190,192,196,209,211,221,223,225,231,232,239,242,246,247,249,252,
                 257,290,295,296,299,302,305,306,
                 309,310,317,318,324,326,330,340,341,342,344,352,394,395,398,399,403,405,407,411,412,414,422,423,424,426,428,429,430,431,
                 435,436,440,441,442,448,451,465,466,482,488,490,491,503,517,522,523,527,531,534,536,537,539,542,545,
                 547,549,550,551,552,553,554,555,556 -> true;
            default -> false;
        };
    }
    private double modifiers(Player p,Player t,Move m,Element type,double scale){
        int id=m.id();
        if(id==263&&!p.current().status.isEmpty()||id==362&&t.current().hp*2<=t.maxHp()
                ||id==265&&t.current().status.equals("麻痹")||id==358&&t.current().sleep>0
                ||(id==279||id==419)&&p.lastDamage>0&&p.lastAttacker==t.slot
                ||id==371&&t.v.acted&&(!t.v.entered||!b.format.gen5Mechanics())
                ||id==372&&t.lastDamage>0
                ||(id==23||id==537)&&t.v.small||id==474&&t.current().status.endsWith("毒")
                ||id==506&&!t.current().status.isEmpty()||id==512&&p.current().item==0
                ||id==514&&b.side(p).lastFaint==b.round-1)scale*=2;
        if(sheerForce(p,id))scale*=1.3;
        if(p.ability()==89&&AbilityEffects.punch(id))scale*=1.2;
        if(p.ability()==148&&b.lastActor())scale*=1.3;
        if(p.ability()==79){
            int own=p.current().build.profile().gender(),other=t.current().build.profile().gender();
            if(own!=0&&other!=0)scale*=own==other?1.25:.75;
        }
        if(p.ability()==159&&b.weather.effective()==Weather.SAND&&(type==GROUND||type==ROCK||type==STEEL))scale*=1.3;
        if(p.ability()==120&&switch(id){case 26,36,38,66,136,344,394,413,452,457,528,543->true;default->false;})scale*=1.2;
        if(t.hidden&&t.v.forced!=null){
            int hide=t.v.forced.id();
            if(hide==91&&(id==89||id==222)||hide==291&&(id==57||id==250)
                    ||(hide==19||hide==340)&&(id==16||id==239))scale*=2;
        }
        if(p.v.help)scale*=1.5;
        if(type==FIRE&&p.ability()==18&&p.v.flashFire)scale*=1.5;
        if(p.current().hp*3<=p.maxHp()&&(type==LEAF&&p.ability()==65||type==FIRE&&p.ability()==66
                ||type==WATER&&p.ability()==67||type==BUG&&p.ability()==68))scale*=1.5;
        if(!p.breaksAbility()&&(t.ability()==47&&(type==FIRE||type==ICE)||t.ability()==85&&type==FIRE))scale*=.5;
        if(p.v.charge==b.round&&type==ELECTRIC)scale*=2;
        scale*=b.weather.effective().damage(type);
        if(t.ability()==87&&!p.breaksAbility()&&type==FIRE)scale*=1.25;
        if(type==ELECTRIC&&b.active().anyMatch(q->q.v.mud)||type==FIRE&&b.active().anyMatch(q->q.v.water))scale*=.5;
        return scale;
    }
    Element attackType(Player p,Move m){
        if(p.normalizes(m.id()))return NORMAL;
        return switch(m.id()){
            case 311 -> b.weather.effective().ballType;
            case 363 -> p.held().type();
            case 449,546 -> p.held().applyPlate(m,p.pet()).type();
            case 165,117 -> null;
            case 251 -> b.format.gen5Mechanics()?m.type():null;
            default -> m.type();
        };
    }
    private enum Block { NONE, WONDER_GUARD, STURDY }
    private Block block(Player p,Player t,int id,Element type,int percent){
        if(p.breaksAbility())return Block.NONE;
        return switch(t.ability()){
            case 25 -> percent<=100&&id!=165&&(b.format.gen5Mechanics()||id!=117&&id!=251&&id!=424)
                    ?Block.WONDER_GUARD:Block.NONE;
            case 5 -> Weather.oneHit(id)?Block.STURDY:Block.NONE;
            default -> Block.NONE;
        };
    }
    private boolean missingItem(Player p,int id){
        return id==363&&!p.held().berry()||id==374&&(ItemEffects.locked(p)||p.held().fling()==0);
    }
    // 只预览当前属性相克与免疫，不进行命中判定，也不触发道具或特性。
    Effectiveness preview(Player p,Player t,Move m){
        int id=m.id();
        if(m.category()==Category.STATUS||!m.canTarget(false,false)||missingItem(p,id))return Effectiveness.NONE;
        if((id==120||id==153)&&b.abilities.damp(p))return Effectiveness.IMMUNE;
        if((id==248||id==353)&&!b.format.gen5Mechanics())return Effectiveness.NORMAL;
        Element type=attackType(p,m);
        int percent=b.percent(p,t,type);
        if(b.abilities.redirect(p,t,m,type)!=t||b.abilities.absorbs(p,t,m,type)||percent==0
                ||block(p,t,id,type,percent)!=Block.NONE)return Effectiveness.IMMUNE;
        if(fixed(p,t,id)!=null)return Effectiveness.NORMAL;
        return percent>100?Effectiveness.SUPER:percent<100?Effectiveness.RESISTED:Effectiveness.NORMAL;
    }
    boolean hit(Player p,Player t,Move m,boolean spread,double scale,int magnitude){
        var items=new ItemEffects.Attack();
        boolean result=hit(p,t,m,spread,scale,magnitude,items);
        items.switchOut(b,p);
        return result;
    }
    boolean hit(Player p,Player t,Move m,boolean spread,double scale,int magnitude,ItemEffects.Attack items){
        int held=t.item(),hp=t.current().hp;
        boolean hit=resolve(p,t,m,spread,scale,magnitude,items);
        if(hit&&t.current().hp<hp&&!sheerForce(p,m.id()))items.consider(b,p,t,held);
        return hit;
    }
    private boolean resolve(Player p,Player t,Move m,boolean spread,double scale,int magnitude,ItemEffects.Attack items){
        int id=m.id(),item=p.item();
        if(id==248||id==353){
            var f=b.futures[t.slot];
            if(f!=null&&f.round()>=b.round){b.fail(p);return false;}
            int dmg=(22*m.power()*b.combatStat(p,SPECIAL)/b.combatStat(t,RESIST)/50+2)*(85+b.random.nextInt(16))/100;
            Element delayed=b.format.gen5Mechanics()?attackType(p,m):null;
            b.futures[t.slot]=new Battlefield.Future(b.round+2,p.slot,dmg,id,delayed,p.breaksAbility());
            b.note(p,"预见了两回合后的攻击。");return true;
        }
        if(b.abilities.telepathy(p,t,p.breaksAbility()))return false;
        if(id==138&&t.current().sleep==0||id==364&&!t.protectedTurn||id==255&&p.v.stock==0
                ||missingItem(p,id)){b.fail(p);return false;}
        if(id==364||id==467)t.protectedTurn=false;
        Element type=attackType(p,m);
        if(id==363||id==374)b.consume(p);
        int percent=b.percent(p,t,type);
        boolean missed=b.missed(p,t,m);
        if(!missed&&b.abilities.absorbs(p,t,m,type)){b.abilities.absorb(t);return false;}
        if(missed||percent==0){
            if(percent==0)b.note(t,"不受"+m.name()+"影响。");
            if(id==136||id==26){
                int would=(22*m.power()*b.combatStat(p,ATTACK)/t.stat(DEFENSE)/50+2)*(p.has(FIGHT)?3:2)/2;
                b.indirect(p,Math.min(t.maxHp()/2,would*Math.max(1,percent==0?100:percent)/200),"踢空");
            }
            return false;
        }
        Block blocked=block(p,t,id,type,percent);
        if(blocked!=Block.NONE){
            switch(blocked){
                case WONDER_GUARD -> b.note(t,"神奇守护挡下了攻击。");
                case STURDY -> b.note(t,"结实挡下了一击必杀！");
            }
            return false;
        }
        t.v.lastIncoming=id;t.v.mirrorSource=p.slot;
        if(id==280)b.side(t).screen=b.side(t).reflect=0;
        if(id==251){
            boolean hit=false;
            double gem=items.gemPower(b,p,id,type);
            for(var member:p.party)if(t.alive()&&p.alive()&&member.hp>0&&member.status.isEmpty()){
                int atk=Roster.get(member.species).attack()-20;
                int def=t.pet().defense()-20;
                int amount=(22*(int)(10*gem)*atk/def/50+2)*(85+b.random.nextInt(16))/100;
                if(t.v.sub==0)t.v.lastType=type;
                deal(p,t,m,Math.max(1,amount*percent/100),false,percent,0);hit=true;
            }
            if(!hit)b.fail(p);
            return hit;
        }
        IntSupplier fixed=fixed(p,t,id);
        int amount;
        boolean crit=false;
        if(fixed!=null){
            amount=fixed.getAsInt();
            if(amount<=0){b.fail(p);return false;}
            items.gemPower(b,p,id,type);
            percent=100;
        }else{
            double power=power(p,t,m,magnitude,item);
            // 先消耗再计算杂技的空手加成，技术高手仍按宝石加成前的威力判断。
            double gem=items.gemPower(b,p,id,type);
            if(id==217&&power==0){b.heal(p,t,t.maxHp()/4,m.name());return true;}
            boolean physical=m.category()==Category.PHYSICAL;
            int offense=b.combatStat(id==492?t:p,physical?ATTACK:SPECIAL,t.ability()==109&&!p.breaksAbility());
            int defense=b.combatStat(t,physical||id==473||id==548?DEFENSE:RESIST,id==533||id==498||p.ability()==109,p.breaksAbility());
            if(id==492&&t.slowStart())offense*=2;
            if(id==492&&p.slowStart())offense=Math.max(1,offense/2);
            if(physical&&(p.ability()==37||p.ability()==74))offense*=2;
            if(physical&&p.ability()==62&&!p.current().status.isEmpty())offense=offense*3/2;
            if(physical&&!p.breaksAbility()&&t.ability()==63&&!t.current().status.isEmpty())defense=defense*3/2;
            if(p.ability()==101&&power<=60)power*=1.5;
            if((id==120||id==153)&&!b.format.gen5Mechanics())defense=Math.max(1,defense/2);
            power*=gem*modifiers(p,t,m,type,scale);
            double raw=22.0*power*offense/defense/50;
            double first=Math.floor(raw)+2;
            power=first*ItemEffects.damage(p,m,type,percent);
            if(type!=null&&p.has(type))power*=p.ability()==91?2:1.5;
            if(spread)power*=.75;
            crit=critical(p,t,m);
            if(crit)power*=p.ability()==97?3:2;
            else if(p.ability()!=151&&(physical?b.side(t).reflect:b.side(t).screen)>0)power*=b.hasPartner(t)?2.0/3:.5;
            if(p.ability()==110&&percent<100)power*=2;
            if(b.abilities.teammate(t,132)&&!p.breaksAbility())power*=.75;
            if(id!=255)power*=(85+b.random.nextInt(16))/100.0;
            int hits=hits(p,id);
            if(sheerForce(p,id))p.v.boostedMove=true;
            boolean hitBody=false;
            boolean checkKicks=id==167&&(!b.format.gen5Mechanics()||p.ability()!=92);
            for(int i=0;i<hits&&p.alive()&&t.alive();i++){
                if(i>0&&checkKicks&&b.missed(p,t,m))break;
                double strike=id==167&&i>0?power*(Math.floor(raw*(i+1))+2)/first:power;
                double value=strike*percent/100*AbilityEffects.resistance(p.breaksAbility()?0:t.ability(),percent);
                if(t.v.sub==0){
                    t.v.lastType=type;
                    if(t.ability()==136&&!p.breaksAbility()&&t.current().hp==t.maxHp())value*=.5;
                    if(b.canEat(t)&&t.item()>=184&&t.item()<=200&&t.held().type()==type&&(percent>100||type==NORMAL)){
                        b.eat(t);value*=.5;b.note(t,"树果减轻了伤害！",Feedback.BERRY);
                    }
                }
                int before=t.current().hp;
                deal(p,t,m,Math.max(1,(int)value),crit,percent,item);
                if(t.current().hp<before){
                    hitBody=true;
                    if(!b.format.gen5Mechanics()&&t.ability()==16){
                        b.abilities.colorChange(t,type);
                        percent=b.percent(p,t,type);
                        if(percent==0)break;
                    }
                }
            }
            if(hitBody&&b.format.gen5Mechanics())b.abilities.colorChange(t,type);
            return true;
        }
        if(t.v.sub==0)t.v.lastType=type;
        int before=t.current().hp;
        deal(p,t,m,amount,crit,percent,item);
        if(t.current().hp<before)b.abilities.colorChange(t,type);
        return true;
    }
    private void deal(Player p,Player t,Move m,int amount,boolean crit,int percent,int item){
        boolean sub=t.v.sub>0;
        int damage=Math.min(sub?t.v.sub:t.current().hp,amount);
        if(sub)b.subDamage(t,damage);
        else{
            if(damage>=t.current().hp){
                if(m.id()==206||t.v.endure)damage=t.current().hp-1;
                else if(b.format.gen5Mechanics()&&t.ability()==5&&!p.breaksAbility()&&t.current().hp==t.maxHp()){
                    damage--;b.note(t,"结实保住了 1 HP！",Feedback.ITEM);
                }
                else if(t.item()==275&&t.current().hp==t.maxHp()){b.consume(t);damage--;b.note(t,"气势披带保住了 1 HP！",Feedback.ITEM);}
                else if(t.item()==230&&b.chance(10)){damage--;b.note(t,"气势头带保住了 1 HP！",Feedback.ITEM);}
            }
            p.v.dealt+=damage;
            t.current().hp-=damage;
            t.lastDamage=damage;t.lastCategory=m.category();t.lastAttacker=p.slot;
            if(damage>0)t.v.hitBody=true;
            if(t.v.forced!=null&&t.v.forced.id()==117){t.v.bideDamage+=damage;t.v.bideTarget=p.slot;}
            String result=(crit?"击中要害！":"")+(percent>100?"效果绝佳！":percent<100?"效果不太理想…":"");
            b.events.add(new Event(p.slot,t.slot,-damage,result+t.tag()+" 损失了 "+damage+" 点 HP。",Kind.DAMAGE,t.current().species).withFeedback(damage>0?Feedback.hit(percent):Feedback.NONE));
            if(t.v.illusion>=0&&damage>0){
                t.v.illusion=-1;
                b.events.add(new Event(t.slot,t.slot,0,t.tag()+" 的幻觉消失了！",Kind.FORM,t.displayed()));
            }
            b.faint(t);
            if(!t.alive()&&t.v.grudge){p.current().pp[p.order.move()]=0;b.note(p,"受怨念影响，招式 PP 归零。");}
            if(!t.alive()&&t.destinyBond){b.loss(p,p.current().hp,"同命");return;}
        }
        if(damage>0)ItemEffects.burstBalloon(b,t);
        if(m.effect()==Effect.DRAIN){
            int drain=Math.max(1,damage/2)*(p.item()==296?13:10)/10;
            if(t.ability()==64&&(m.id()!=138||b.format.gen5Mechanics()))b.indirect(p,drain,"污泥浆");
            else b.heal(p,p,drain,"吸取");
        }
        boolean shielded=t.ability()==19&&!p.breaksAbility();
        if(t.alive()&&!sub){
            if((m.id()==503||t.v.lastType==FIRE)&&t.current().status.equals("冰冻")){
                b.cure(t);b.note(t,"解冻了。");
            }
            if(m.id()==252&&!shielded&&!sheerForce(p,252))flinch(p,t);
            if(m.id()==499)Arrays.fill(t.stages,0);
            if(m.id()==479){t.v.grounded=true;t.v.telekinesis=t.v.magnet=0;}
            if(m.id()==510&&t.held().berry()&&(t.ability()!=60||p.breaksAbility())){t.hold(0);b.note(t,"携带的树果被烧毁了！");}
            if(t.ability()==133&&m.category()==Category.PHYSICAL){t.boost(DEFENSE,-1);t.boost(SPEED,1);}
            if(t.ability()==154&&t.v.lastType==DARK)t.boost(ATTACK,1);
            if(t.ability()==130&&p.current().moveSlot(m.id())>=0&&p.v.disableUntil==0&&b.chance(30)){p.v.disabled=m.id();p.v.disableUntil=4;b.note(p,"受咒术之躯影响，招式被封住了！");}
            if(m.id()==374&&!shielded){
                switch(item){
                    case 221,327 -> flinch(p,t);
                    case 272 -> b.status(p,t,"剧毒",true);
                    case 273 -> b.status(p,t,"灼伤",true);
                    case 236 -> b.status(p,t,"麻痹",true);
                    case 245 -> b.status(p,t,"中毒",true);
                    default -> {if(Profile.held(item).berry())b.berry(t,item,true);}
                }
            }
            if(b.canEat(t)&&(t.item()==212&&m.category()==Category.SPECIAL||t.item()==211&&m.category()==Category.PHYSICAL)){
                b.eat(t);if(p.ability()!=98)b.loss(p,p.maxHp()/8,"树果反伤",Feedback.BERRY);
            }
        }
        if(!sub&&damage>0){
            ItemEffects.onDamage(b,p,t,m);
            if(p.alive())ItemEffects.contact(b,p,t,m);
            if(!t.alive()&&p.team()!=t.team()&&p.ability()==153){p.boost(ATTACK,1);b.note(p,"自信过度提高了攻击！",Feedback.UP);}
            b.abilities.onHit(p,t,m,crit);
            switch(m.id()){
                case 20,35,83,128,250,328,463 -> b.bind(p,t,m);
            }
            if(m.id()==481)for(Player q:b.seats)if(q!=t&&q.team()==t.team()&&q.ability()!=98)b.loss(q,q.maxHp()/16,"烈焰溅射");
        }
        if(m.id()==229&&damage>0&&(p.alive()||!b.format.gen5Mechanics())){
            b.side(p).clearHazards();
            p.v.seed=-1;p.v.unbind();
        }
        int[] before=p.stages.clone();
        switch (m.id()) {
            case 36,66,528,543 -> {if(p.ability()!=69)b.indirect(p,damage/4,"反伤");}
            case 488,552 -> {
                if(!sheerForce(p,m.id())&&(m.id()==488||b.chance(p.ability()==32?100:50))){
                    var stat=m.id()==488?SPEED:SPECIAL;
                    p.boost(stat,1);b.note(p,stat.label+" +1",Battlefield.stages(before,p));
                }
            }
            case 557 -> {
                p.boost(DEFENSE,-1);p.boost(RESIST,-1);p.boost(SPEED,-1);
                b.note(p,p.ability()==126?"唱反调，防御、特防、速度 +1":"防御、特防、速度 −1",Battlefield.stages(before,p));
            }
            case 165 -> b.loss(p,p.maxHp()/4,"反伤");
            case 38,344,394,413,452 -> {if(p.ability()!=69)b.indirect(p,damage/3,"反伤");}
            case 457 -> {if(p.ability()!=69)b.indirect(p,damage/2,"反伤");}
            case 265,358 -> {
                if(m.id()==265&&t.current().status.equals("麻痹")||m.id()==358&&t.current().sleep>0){
                    t.current().sleep=0;t.current().status="";b.note(t,"恢复了正常状态");
                }
            }
            case 211,232,309,451 -> {
                int rate=m.id()==451?70:m.id()==309?20:10;
                if(!sheerForce(p,m.id())&&b.chance(rate*(p.ability()==32?2:1))){
                    var stat=m.id()==211?DEFENSE:m.id()==451?SPECIAL:ATTACK;
                    p.boost(stat,1);b.note(p,stat.label+" +1",Battlefield.stages(before,p));
                }
            }
            case 359 -> {p.boost(SPEED,-1);b.note(p,p.ability()==126?"唱反调，速度 +1":"速度 -1",Battlefield.stages(before,p));}
            case 276 -> { p.boost(ATTACK,-1); p.boost(DEFENSE,-1); b.note(p,p.ability()==126?"唱反调，攻击、防御 +1":"攻击、防御 −1",Battlefield.stages(before,p)); }
            case 370 -> { p.boost(DEFENSE,-1); p.boost(RESIST,-1); b.note(p,p.ability()==126?"唱反调，防御、特防 +1":"防御、特防 −1",Battlefield.stages(before,p)); }
            case 315,354,434,437 -> {p.boost(SPECIAL,-2);b.note(p,p.ability()==126?"唱反调，特攻 +2":"特攻 -2",Battlefield.stages(before,p));}
            case 63,307,308,338,416,439,459 -> { p.resting=true; p.followUp=p.order; b.note(p,"下回合休息"); }
            case 246,318,466 -> {
                if (!sheerForce(p,m.id())&&b.chance(p.ability()==32?20:10)) {
                    for (var stat:Stat.values()) if(stat!=HP)p.boost(stat,1);
                    b.note(p,"五项能力 +1",Battlefield.stages(before,p));
                }
            }
        }
        if(t.alive()&&!sub&&!shielded&&!sheerForce(p,m.id()))secondary(p,t,m);
    }
    private void flinch(Player p,Player t){
        if(t.v.acted||t.ability()==39&&!p.breaksAbility())return;
        t.flinched=true;
        t.v.forcedFlinch|=p.breaksAbility();
    }
    private void secondary(Player p,Player t,Move m) {
        int rate=(p.ability()==32||b.side(p).rainbow>0)?2:1;
        int flinch=switch(m.id()) {
            case 23,27,29,44,143,157,173,302,310,403,442,531,537,556 -> 30;
            case 127,239,399,407,428 -> 20;
            case 125,158,326,422,423,424 -> 10;
            default -> 0;
        };
        if(flinch>0&&b.chance(flinch*rate))flinch(p,t);
        if(flinch==0&&m.id()!=252&&!t.v.acted&&(p.ability()==1&&b.format.gen5Mechanics()||p.item()==221||p.item()==327)
                &&b.chance(b.format.gen5Mechanics()?10*rate:10))flinch(p,t);
        switch (m.id()) {
            case 490,523,527,549 -> b.drop(p,t,SPEED,1);
            case 491 -> b.drop(p,t,RESIST,2);
            case 522,555 -> b.drop(p,t,SPECIAL,1);
            case 534 -> {if(b.chance(50*rate))b.drop(p,t,DEFENSE,1);}
            case 536,539 -> {if(b.chance((m.id()==536?50:40)*rate))b.drop(p,t,Player.ACC,1);}
            case 189,190,330,426,429 -> {
                if(b.chance(rate*(m.id()==189?100:m.id()==190?50:30)))b.drop(p,t,Player.ACC,1);
            }
            case 60,93,146,223,324,352,431,448,542 -> {
                if(b.chance(rate*switch(m.id()){case 146,352,431->20;case 223->100;case 542->30;default->10;}))b.confuse(p,t,false);
            }
            case 61,132,145,196,317,341 -> {
                if(b.chance(rate*(m.id()==317||m.id()==196||m.id()==341?100:10))){b.drop(p,t,SPEED,1);}
            }
            case 231,249,306 -> {if(b.chance(rate*(m.id()==231?30:50))){b.drop(p,t,DEFENSE,1);}}
            case 62 -> { if (b.chance(10*rate)) {b.drop(p,t,ATTACK,1);} }
            case 242 -> { if (b.chance(20*rate)) {b.drop(p,t,DEFENSE,1);} }
            case 51,94,247,295,405,411,412,414,430 -> { if (b.chance(rate*(m.id()==247?20:m.id()==295?50:10))) {b.drop(p,t,RESIST,1);} }
            case 296 -> {if(b.chance(50*rate)){b.drop(p,t,SPECIAL,1);}}
            case 465 -> {if(b.chance(40*rate)){b.drop(p,t,RESIST,2);}}
        }
        if(m.id()==161&&b.chance(20*rate))b.status(p,t,new String[]{"灼伤","麻痹","冰冻"}[b.random.nextInt(3)],true);
        if(!t.current().status.isEmpty())return;
        String status=switch(m.id()) {
            case 482 -> b.chance(10*rate)?"中毒":"";
            case 503,545,554 -> b.chance(30*rate)?"灼伤":"";
            case 517 -> "灼伤";
            case 547 -> b.chance(10*rate)?"睡眠":"";
            case 550,553 -> b.chance((m.id()==550?20:30)*rate)?"麻痹":"";
            case 551 -> b.chance(20*rate)?"灼伤":"";
            case 7,52,53,126,172,221,257,299,394,424,436 -> !t.has(Element.FIRE)&&b.chance(rate*(m.id()==221?50:m.id()==436?30:10))?"灼伤":"";
            case 8,58,59,181,423 -> !t.has(Element.ICE)&&b.chance(10*rate)?"冰冻":"";
            case 9,34,84,85,87,122,192,209,225,290,340,344,395,422,435 -> b.chance(rate*switch(m.id()){case 9,84,85,344,422 -> 10;case 192 -> 100;default -> 30;})?"麻痹":"";
            case 40,41,123,124,188,305,342,398,440,441 -> !t.has(Element.STEEL)&&!t.has(Element.POISON)
                    &&b.chance(rate*(m.id()==123?40:m.id()==41?20:m.id()==342||m.id()==440?10:30))?m.id()==305?"剧毒":"中毒":"";
            default -> "";
        };
        if(!status.isEmpty())b.status(p,t,status,true);
    }
}
