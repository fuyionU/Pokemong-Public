package arena.server;

import arena.model.*;
import arena.model.Roster.*;
import static arena.server.HumanPolicy.*;
import java.util.*;

/** 回合开始时的公开特征。网络只接收这里生成的数值，不接收玩家对象或待结算行动。 */
record IntentFrame(float[] numeric,int[] keys) {
    static final int NUMERIC=253, HISTORY=8;
    static final class History {
        final int[][] played=new int[HISTORY][4];
        History(){clear();}
        void clear(){for(var turn:played)Arrays.fill(turn,-1);}
        void push(int[] moves){
            var first=played[HISTORY-1];
            System.arraycopy(played,0,played,1,HISTORY-1);
            played[0]=first;
            System.arraycopy(moves,0,first,0,4);
        }
        void observe(List<State.Event> events){
            int[] result={-1,-1,-1,-1};
            boolean started=false;
            for(var e:events){
                int i=e.from();if(i<0)continue;
                if(e.kind()==State.Kind.ACTION){
                    if(result[i]<0)result[i]=e.moveId();
                    started=true;
                }else if(e.kind()==State.Kind.DEPLOY&&!started)result[i]=0;
                else if(e.kind()==State.Kind.FAINT)started=true;
            }
            push(result);
        }
    }
    private static Active seat(Battle b,int i,Scout s){
        if(i>=b.seats.length||!b.seats[i].alive())return null;
        return Active.from(b,b.seats[i],s);
    }
    static IntentFrame capture(Battle b,int slot,Scout s,int round){
        int opponent=b.seats[slot^1].alive()?slot^1:slot^3;
        return encode(round,b.format.gen5Mechanics(),b.seats.length==4,slot,opponent,
                seat(b,slot,s),seat(b,opponent,s),seat(b,slot^2,s),seat(b,opponent^2,s),s.history);
    }
    static IntentFrame encode(int round,boolean bw,boolean doubles,int actor,int target,
                              Active a,Active b,Active mate,Active other,History history){
        var x=new float[NUMERIC];
        var ids=new int[6];
        double[] base=features(round,a,b);
        for(int i=0;i<base.length;i++)x[i]=(float)base[i];
        Active[] field={a,b,mate,other};
        for(int j=0;j<field.length;j++){
            var mon=field[j];if(mon==null)continue;
            int k=36+27*j;
            ids[j]=mon.species()+1;
            var pet=Roster.get(mon.species());
            x[k+pet.element().ordinal()]=1;
            if(pet.secondary()!=null)x[k+pet.secondary().ordinal()]=1;
            x[k+17]=pet.hp()/200f;x[k+18]=pet.attack()/150f;x[k+19]=pet.defense()/150f;
            x[k+20]=pet.specialAttack()/150f;x[k+21]=pet.specialDefense()/150f;x[k+22]=pet.speed()/150f;
            x[k+23]=(float)mon.hp();x[k+24]=mon.boost()/3f;x[k+25]=mon.hazards()/4f;x[k+26]=1;
        }
        for(int t=0;t<HISTORY;t++){
            int[] turn=history.played[t];
            int k=144+12*t;
            if(turn[actor]>=0)x[k+kind(turn[actor])]=1;
            if(turn[target]>=0)x[k+6+kind(turn[target])]=1;
        }
        x[240]=bw?1:0;x[241]=doubles?1:0;x[242]=round<=3?1:0;
        for(int i=0;i<2;i++){
            int prev=field[i].previous();
            ids[4+i]=prev+1;
            if(prev<=0||prev==513)continue;
            var move=Roster.move(prev);
            int k=243+5*i;
            x[k]=move.category()==Category.PHYSICAL?1:0;x[k+1]=move.category()==Category.SPECIAL?1:0;
            x[k+2]=move.priority()>0?1:0;x[k+3]=move.power()/120f;
            if(move.type()!=null)x[k+4]=move.type().percent(Roster.get(field[1-i].species()))/200f;
        }
        return new IntentFrame(x,ids);
    }
}
