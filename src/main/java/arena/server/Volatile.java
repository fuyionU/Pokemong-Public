package arena.server;

import arena.model.Roster.*;
import java.util.*;

/** 随当前出战成员离场而消失的状态。持续时间在回合末递减，哈欠、锁定与充电记录触发回合。 */
final class Volatile {
    int successor=-1;
    boolean roost;
    int ability, weatherForm=-1,illusion=-1;
    final int[] shared=new int[6];
    int lightened,telekinesis,slowStartTurns,pickupOrder;
    boolean traced,forcedFlinch;
    boolean grounded,magicRoom;
    Player.Member carried;
    int choice=-1, repeats, dealt;
    boolean suppressed, flashFire, unburden, boostedMove;
    int turns, sub, confusion, stock, stockDef, stockSpDef, guardChain, fury, perish=-1;
    int yawn, charge, magnet, disabled, disableUntil, encore, encoreUntil, taunt, embargo, healBlock;
    int lockUntil, lastMove, lastIncoming, chain, bideDamage, bideTarget=-1, mirrorSource=-1;
    int seed=-1, trap=-1, love=-1;
    boolean bindingBand;
    int boundBy=-1,bindingMove,bindingTurns;
    void unbind(){bindingBand=false;boundBy=-1;bindingMove=bindingTurns=0;}
    Player.Member lockTarget;
    Move forced;
    Element changedType, lastType;
    boolean cursed, nightmare, rooted, ring, focus, foresight, miracle, curled, small, powerTrick;
    boolean mud, water, torment, imprison, grudge, magic, snatch, endure, help, acted, followMe;
    boolean hitBody, wasAsleep, entered;
    final Set<Integer> used=new HashSet<>();
    void finishTurn(){
        roost=forcedFlinch=acted=magic=snatch=endure=help=followMe=hitBody=false;
        if(!entered)turns++;
        entered=false;
    }
    void passTo(Volatile next,boolean gen5){
        next.sub=sub; next.confusion=confusion; next.perish=perish; next.seed=seed;
        next.cursed=cursed; next.rooted=rooted; next.ring=ring; next.focus=focus;
        next.magnet=magnet; next.powerTrick=powerTrick; if(!gen5)next.trap=trap;
        next.healBlock=healBlock; next.embargo=embargo; next.lockTarget=lockTarget; next.lockUntil=lockUntil;
    }
}
