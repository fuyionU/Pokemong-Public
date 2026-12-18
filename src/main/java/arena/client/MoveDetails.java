package arena.client;

import arena.model.Roster.Move;
import arena.model.Roster;
import arena.model.State;
import arena.model.Weather;
import arena.model.State.Member;
import arena.model.Roster.Category;

/** 配招页与对战共用说明，目标范围以当前赛制和在场席位为准。 */
final class MoveDetails {
    private MoveDetails() {}

    static Move weatherBall(Move m,Weather w){
        return new Move(m.name(),m.effect(),w.power(m),m.priority(),m.uses(),m.help(),m.id(),
                w.ballType,m.category(),m.accuracy());
    }
    static Move battleMove(Move m,Weather w,Member user){
        if(m.id()==311)m=weatherBall(m,w);
        if(m.id()==363&&!user.suppressed()&&user.item().berry())
            m=new Move(m.name(),m.effect(),user.item().power(),m.priority(),m.uses(),m.help(),m.id(),
                    user.item().type(),m.category(),m.accuracy());
        return user.traits().apply(m);
    }
    static String summary(Move m) {
        String accuracy=m.accuracy()==0?"免判定":m.accuracy()+"%";
        String priority=(m.priority()>0?"+":"")+m.priority();
        String power=m.category()==Category.STATUS||m.power()==0?"—":""+m.power();
        return m.name()+"    威力 "+power+"    命中率 "+accuracy+"    先制度 "+priority;
    }

    static String effect(Move m) {
        return effect(m,m.area()?"敌方全体，":"");
    }

    static boolean partnerInRange(State s,Move m){
        return s.size()==4&&m.includesPartner(s.format())&&s.at(s.me()^2).alive();
    }
    static String scope(State s,Move m) {
        boolean pair=s.size()==4;
        if(partnerInRange(s,m))return "波及队友";
        if(m.area())return pair?"敌方全体":"单体";
        switch(m.id()){
            case 114,195,201,240,241,258,356,433,472,478: return "全场";
            case 54,113,115,215,219,312,366,381,469,501: return "己方";
            case 191,390,446: return "敌方场地";
            case 270: return pair&&s.at(s.me()^2).alive()?"队友":"无队友";
            case 367: return pair?"己方单体":"自身";
            case 174: return s.self().pet().has(Roster.Element.GHOST)?"单体":"自身";
        }
        if(m.ally())return "自身";
        if(!pair)return "单体";
        if(m.randomOpponent())return "随机对手";
        if(m.retaliates())return "自动反击";
        return m.canTarget(false,true)&&s.at(s.me()^2).alive()?"指定单体":"敌方单体";
    }
    static String battleEffect(Move m){
        // 范围另有常驻标签，避免把“敌方全体”写进会波及队友的效果或翻页后丢失范围。
        return switch(m.id()){
            case 57 -> "可击中潜水中的目标，造成 2 倍伤害。";
            case 89 -> "可击中挖洞中的目标，造成 2 倍伤害。";
            case 165 -> "造成无属性伤害，自身损失最大 HP 的 1/4。";
            case 298 -> "使范围内除自己以外的宝可梦陷入混乱。";
            case 546 -> "招式属性随携带的卡带改变。";
            default -> effect(m,"");
        };
    }
    private static String effect(Move m,String target) {
        if(m.id()==361)return "自身倒下，回满自己一只存活后备的 HP 并解除异常。不能复活。";
        if(m.id()==461)return "自身倒下，回满自己一只存活后备的 HP 和全部 PP，并解除异常。不能复活。";
        if(m.id()==273)return "下回合末为此位置回复一半 HP。白金按接替者上限，黑白按许愿者上限。";
        if(m.id()==366)return "己方速度翻倍，含本回合。白金持续 3 回合，黑白持续 4 回合。";
        if(m.id()==377)return "封锁对方 5 回合的回复，不能使用睡觉、祈愿、新月舞等招式。";
        if(m.id()==355)return "回复一半 HP。成功后，飞行属性暂时消失至回合末。";
        if(m.id()==156)return "回满 HP，治愈异常并睡眠 2 回合。满 HP 时失败。";
        if(m.id()==74)return "白金特攻升 1 级。黑白攻击和特攻各升 1 级，大晴天各升 2 级。";
        if(m.id()==228)return "对手普通换人或用折返类招式离场时，提前追击，威力翻倍。";
        if(m.id()==507)return "第一回合带目标升空，第二回合摔下。对队友使用会失败。";
        if(m.id()==371)return "后于目标行动时威力翻倍。对手本回合换入时，仅白金规则翻倍。";
        if(m.id()==419)return "本回合受到目标的攻击伤害后，威力翻倍。";
        if(switch(m.id()){case 20,35,83,128,250,328,463 -> true;default -> false;})
            return "束缚目标，阻止普通换人，每回合扣 1/16 HP。白金 2～5 回合，黑白 4～5 回合。"
                    +(m.id()==250?"对潜水中的目标伤害翻倍。":"");
        String note=m.help().substring(m.type()==null?3:m.type().label.length()).strip();
        if(arena.model.Roster.added(m.id()))return switch(m.id()){
            case 267 -> "根据地形调用招式。本作采用通信对战场地，调用三重攻击。";
            case 293 -> "属性随场地改变。本作采用通信对战场地，变为一般属性。";
            case 270 -> "使双打队友当回合的攻击威力提升 50%。没有队友时失败。";
            default -> note;
        };
        if(m.category()==Category.STATUS)return target+switch(m.id()){
            case 234,235,236 -> "回复最大 HP 的 1/2。大晴天回复 2/3，雨、沙暴、冰雹或浓雾中回复 1/4。";
            case 47,79,95,142,147,320,464 -> "使目标睡眠 1～3 回合。";
            case 39,43 -> "目标物防降低 1 级。";
            case 45 -> "目标物攻降低 1 级。";
            case 81 -> "目标速度降低 1 级。";
            default -> note;
        };
        return target+switch(m.id()){
            case 2,75,152,163,177,238,314,348,400,421,427,444,454,460 -> "容易击中要害。";
            case 3,4,31,42,131,140,154,198,292,331,333,350 -> "连续攻击 2～5 次。";
            case 24,155,458 -> "连续攻击 2 次。";
            case 41 -> "连续攻击 2 次，30% 概率使目标中毒。";
            case 167 -> "连续踢击 3 次，威力依次为 10、20、30。落空后停止。";
            case 7,52,53,126,257 -> "10% 概率使目标灼伤。";
            case 59 -> "冰雹中跳过命中判定，有 10% 概率使目标冰冻。无法穿透守住。";
            case 8,58,181 -> "10% 概率使目标冰冻。";
            case 9,84,85 -> "10% 概率使目标麻痹。";
            case 13 -> "蓄力一回合后攻击，容易击中要害。";
            case 19,91,291 -> "第一回合隐身，第二回合攻击。";
            case 16 -> "可击中飞翔或弹跳中的目标，造成 2 倍伤害。";
            case 23,27,29,44,157,302,310,403,442 -> "30% 概率使目标畏缩。";
            case 26 -> "攻击落空时自身受伤，最多损失目标最大 HP 的 1/2。";
            case 60,93,324,448 -> "10% 概率使目标混乱。";
            case 146,352,431 -> "20% 概率使目标混乱。";
            case 161 -> "20% 概率使目标随机陷入灼伤、冰冻或麻痹。";
            case 223 -> "命中后使目标混乱。";
            case 189 -> "使目标命中率降低 1 级。";
            case 190 -> "50% 概率使目标命中率降低 1 级。";
            case 330,426,429 -> "30% 概率使目标命中率降低 1 级。";
            case 211 -> "10% 概率使自身物防提高 1 级。";
            case 232 -> "10% 概率使自身物攻提高 1 级。";
            case 451 -> "70% 概率使自身特攻提高 1 级。";
            case 327 -> "可以击中飞翔或弹跳中的目标。";
            case 129,185,233,325,332,345,351,396,443 -> "跳过常规命中判定，造成伤害。";
            case 87 -> "雨天必中，晴天基础命中 50%。可击中飞翔或弹跳中的目标，30% 概率麻痹。";
            case 34,122,209,225,290,395,435 -> "30% 概率使目标麻痹。";
            case 36,66 -> "自身承受所造成伤害的 1/4。";
            case 38,413,452 -> "自身承受所造成伤害的 1/3。";
            case 40,124,188,398,441 -> "30% 概率使目标中毒。";
            case 49,69,82,101,162,175,179,283,284,323,360,378,462 -> note;
            case 51,94,405,411,412,414,430 -> "10% 概率使目标特防降低 1 级。";
            case 61,132,145 -> "10% 概率使目标速度降低 1 级。";
            case 62 -> "10% 概率使目标物攻降低 1 级。";
            case 63,307,308,338,416,439,459 -> "命中后，下回合休息。";
            case 68,243 -> note+"，仅判定本回合最后受到的攻击。";
            case 71,72,141,202,409 -> "回复所造成伤害的 50%。";
            case 76 -> "通常蓄力一回合。大晴天直接攻击，雨、沙暴、冰雹或浓雾中威力减半。";
            case 280 -> "击碎目标一侧的光墙和反射壁后攻击。";
            case 229 -> "命中后清除己方的撒菱、毒菱、隐形岩和自身的寄生种子、束缚。";
            case 311 -> "通常为一般属性，威力 50。天气生效时威力 100，依次对应晴火、雨水、沙岩、雹冰，浓雾仍为一般。";
            case 98,183,245,410,418,420,425,453 -> "优先出手，造成伤害，无附加效果。";
            case 120,153 -> "使用后自身倒下。白金规则下计算伤害时目标物防减半。";
            case 123 -> "40% 概率使目标中毒。";
            case 127,239,399,407,428 -> "20% 概率使目标畏缩。";
            case 130 -> "蓄力时自身物防提高 1 级，第二回合攻击。";
            case 143 -> "蓄力一回合后攻击，容易击中要害，30% 概率使目标畏缩。";
            case 125,158,326 -> "10% 概率使目标畏缩。";
            case 172 -> "解除自身冰冻，10% 概率使目标灼伤。";
            case 173 -> "仅睡眠时可用，30% 概率使目标畏缩。";
            case 192 -> "命中后使目标麻痹。";
            case 196,317,341 -> "目标速度降低 1 级。";
            case 206 -> "至少为目标保留 1 点 HP。";
            case 221 -> "解除自身冰冻，50% 概率使目标灼伤。";
            case 231 -> "30% 概率使目标物防降低 1 级。";
            case 242 -> "20% 概率使目标物防降低 1 级。";
            case 246,318,466 -> "10% 概率使自身双攻、双防和速度各提高 1 级。";
            case 247 -> "20% 概率使目标特防降低 1 级。";
            case 249,306 -> "50% 概率使目标物防降低 1 级。";
            case 168,343 -> "未携带道具时，命中后可取走目标的道具。";
            case 282 -> "命中后拍落目标的道具，本局有效。";
            case 449 -> "携带石板时使用对应属性。阿尔宙斯取下石板后恢复一般属性。";
            case 263 -> "自身有异常状态时威力翻倍。";
            case 265 -> "目标麻痹时威力翻倍，并解除其麻痹。";
            case 276 -> "自身物攻和物防各降低 1 级。";
            case 279 -> "本回合最后受到的攻击来自目标时，威力翻倍。";
            case 295 -> "50% 概率使目标特防降低 1 级。";
            case 296 -> "50% 概率使目标特攻降低 1 级。";
            case 299 -> "容易击中要害，10% 概率使目标灼伤。";
            case 305 -> "30% 概率使目标陷入剧毒。";
            case 309 -> "20% 概率使自身物攻提高 1 级。";
            case 315,354,434,437 -> "自身特攻降低 2 级。";
            case 340 -> "第一回合隐身，第二回合攻击，30% 概率使目标麻痹。";
            case 342,440 -> "容易击中要害，10% 概率使目标中毒。";
            case 344 -> "自身承受所造成伤害的 1/3，10% 概率使目标麻痹。";
            case 358 -> "目标睡眠时威力翻倍，并使其醒来。";
            case 359 -> "自身速度降低 1 级。";
            case 362 -> "目标 HP 不超过一半时威力翻倍。";
            case 370 -> "自身物防和特防各降低 1 级。";
            case 372 -> "目标本回合已受攻击伤害时威力翻倍。";
            case 394 -> "解除自身冰冻，反伤 1/3，10% 概率使目标灼伤。";
            case 422,423,424 -> "分别有 10% 概率使目标畏缩或"+(m.id()==422?"麻痹":m.id()==423?"冰冻":"灼伤")+"。";
            case 436 -> "30% 概率使目标灼伤。";
            case 457 -> "自身承受所造成伤害的 1/2。";
            case 465 -> "40% 概率使目标特防降低 2 级。";
            case 467 -> "第一回合隐身，第二回合突破守住和看穿。";
            default -> "对目标造成伤害。";
        };
    }
}
