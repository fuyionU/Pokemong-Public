package arena.server;

import arena.model.HeldItem;
import arena.model.Forms;
import arena.model.State.Feedback;
import arena.model.Roster.*;
import arena.model.Training.Stat;
import static arena.model.Roster.Element.*;
import static arena.model.Training.Stat.*;

/** 持有物的常驻修正。临时消耗、转移和战斗旁白由 Battle 按行动顺序处理。 */
final class ItemEffects {
    private ItemEffects(){}
    static int stat(Player p,Stat stat,int value){
        HeldItem item=p.held();
        if(!item.matches(p.pet().dex()))return value;
        if(stat==SPEED&&item.trainingWeight())return value/2;
        return switch(item.id()){
            case 220 -> stat==ATTACK?value*3/2:value;               // 讲究头带
            case 287 -> stat==SPEED?value*3/2:value;                // 讲究围巾
            case 297 -> stat==SPECIAL?value*3/2:value;              // 讲究眼镜
            case 225 -> stat==SPECIAL||stat==RESIST?value*3/2:value;
            case 226 -> stat==SPECIAL?value*2:value;
            case 227 -> stat==RESIST?value*2:value;
            case 236 -> stat==ATTACK||stat==SPECIAL?value*2:value;  // 电气球
            case 257 -> stat==DEFENSE&&p.current().copied==null?value*2:value;
            case 258 -> stat==ATTACK?value*2:value;
            case 274 -> stat==SPEED&&p.current().copied==null?value*2:value;
            case 278 -> stat==SPEED?value/2:value;
            default -> value;
        };
    }
    static int accuracy(Player p,Player t,int base){
        int factor=switch(p.item()){
            case 265 -> 110;
            case 276 -> t.v.acted?120:100;
            default -> 100;
        };
        int dodge=switch(t.item()){case 213,255 -> 90;default -> 100;};
        return base*factor*dodge/10000;
    }
    static double damage(Player p,Move m,Element type,int effectiveness){
        HeldItem item=p.held();
        if(!item.matches(p.pet().dex()))return 1;
        if(type!=null&&item.boost()==type)return 1.2;
        return switch(item.id()){
            case 112 -> type==DRAGON||type==GHOST?1.2:1;
            case 135 -> type==DRAGON||type==STEEL?1.2:1;
            case 136 -> type==DRAGON||type==WATER?1.2:1;
            case 266 -> m.category()==Category.PHYSICAL?1.1:1;
            case 267 -> m.category()==Category.SPECIAL?1.1:1;
            case 268 -> effectiveness>100?1.2:1;
            case 270 -> 1.3;
            case 277 -> 1+p.v.repeats/10.0;
            default -> 1;
        };
    }
    static int criticalStage(Player p){
        if(!p.held().matches(p.pet().dex()))return 0;
        return switch(p.item()){
            case 232,326 -> 1;
            case 256,259 -> 2;
            default -> 0;
        };
    }
    static int priority(Player p,Battle b){
        if(p.item()==217&&b.chance(20))return 1;
        if(p.item()==279||p.item()==316)return b.format.gen5Mechanics()?-1:-2;
        return p.ability()==100?-1:0;
    }
    static boolean powerHerb(Player p,Battle b){
        if(p.item()!=271)return false;
        b.consume(p);
        b.note(p,"消耗强力香草，直接发动招式！",Feedback.ITEM);
        return true;
    }
    static boolean locked(Player p){
        return p.current().item==Forms.ORB||p.pet().dex()==649&&Forms.drive(p.current().item)||p.baseAbility()==121;
    }
    static void contact(Battle b,Player p,Player t,Move m){
        int id=t.current().item;
        if(id==0||t.ability()==60&&!p.breaksAbility()||locked(t))return;
        if((m.id()==365||m.id()==450)&&HeldItem.get(id).berry()&&p.alive()){
            // 虫咬、啄食不是持有者消耗，不能被捡拾、回收利用或收获。
            t.hold(0);
            b.note(p,"吃掉了对手的"+HeldItem.get(id).name()+"！",Feedback.BERRY);
            b.berry(p,id,true);
        }else if(m.id()==282){
            b.note(t,"的"+HeldItem.get(id).name()+"被拍落了！");
            t.hold(0);
        }else if(!locked(p)&&p.current().item==0&&(m.id()==168||m.id()==343||
                t.item()==288&&arena.model.Roster.contact(m.id()))){
            t.hold(0);
            p.hold(id);
            b.note(p,"得到了"+HeldItem.get(id).name()+"！");
        }
    }
    // 每个行动只结算一次，群攻合计各目标实扣 HP。急速折返须在换人前处理。
    static void afterMove(Battle b,Player p,int held){
        if(!p.v.boostedMove&&p.v.dealt>0&&p.alive()&&p.item()==held){
            switch(held){
                case 270 -> {if(p.ability()!=98)b.loss(p,p.maxHp()/10,"生命宝珠");}
                case 253 -> b.heal(p,p,p.v.dealt/8,"贝壳之铃");
                case 277 -> p.v.repeats=Math.min(10,p.v.repeats+1);
            }
        }else p.v.repeats=0;
        p.v.dealt=0;p.v.boostedMove=false;
    }
    static void restoreDrops(Battle b,Player p){
        if(!p.alive()||p.item()!=214)return;
        boolean cleared=false;
        for(int i=0;i<p.stages.length;i++)if(p.stages[i]<0){
            p.stages[i]=0;cleared=true;
        }
        if(cleared){
            b.consume(p);
            b.note(p,"消耗白色香草，恢复了降低的能力！",Feedback.ITEM);
        }
    }
}
