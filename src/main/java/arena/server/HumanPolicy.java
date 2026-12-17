package arena.server;

import arena.model.*;
import arena.model.Roster.*;
import java.io.*;
import java.nio.charset.StandardCharsets;
import java.util.*;

/** 比赛录像与实战共用的回合开始视图。只用双方已在场的信息，不含指令、实际能力值或速度先后。 */
final class HumanPolicy {
    private HumanPolicy(){}
    static final int SWITCH=0,ATTACK=1,PIVOT=2,SETUP=3,SUPPORT=4,RECOVER=5,K=6;
    static final String VERSION="SPL-OU-1";
    static int kind(int id){
        return switch(id){
            case -1 -> -1;
            case 0 -> SWITCH;
            case 369,521,226 -> PIVOT;
            case 14,74,96,97,110,112,133,151,159,174,187,254,268,294,322,334,336,339,347,349,366,397,
                    417,468,475,483,489,504,508,526 -> SETUP;
            case 105,135,156,164,182,197,203,208,234,235,236,273,303,355,456 -> RECOVER;
            case 513 -> SUPPORT;
            default -> Roster.move(id).category()==Category.STATUS?SUPPORT:ATTACK;
        };
    }
    record Active(int species,double hp,int boost,int hazards,int previous){
        static Active from(Battle b,Player p,Scout memory){
            var side=b.side(p);
            return new Active(p.displayed(),Strategy.hp(p),
                    Math.max(0,Math.max(p.stages[1],Math.max(p.stages[3],p.stages[5]))),
                    side.spikes+side.toxic+(side.rocks?1:0),memory.lastAction(p.slot,p.displayed()));
        }
    }
    private static double threat(Species a,Species b){
        var type=a.element();
        int v=type==Element.GROUND&&b.levitates()?0:type.percent(b);
        if(a.secondary()!=null&&!(a.secondary()==Element.GROUND&&b.levitates()))
            v=Math.max(v,a.secondary().percent(b));
        return v/100.;
    }
    static final int WIDTH=24+2*K;
    static double[] features(int round,Active a,Active b){
        Species me=Roster.get(a.species),foe=Roster.get(b.species);
        double atk=threat(me,foe),danger=threat(foe,me);
        var x=new double[WIDTH];
        x[0]=1;x[1]=a.hp;x[2]=b.hp;
        x[3]=atk;x[4]=danger;x[5]=a.hp<=.3?1:0;x[6]=b.hp<=.3?1:0;
        x[7]=(me.speed()-foe.speed())/60.;
        x[8]=me.speed()>foe.speed()?1:0;
        x[9]=Math.min(2,a.boost);x[10]=Math.min(2,b.boost);
        x[11]=Math.min(3,a.hazards);x[12]=Math.min(3,b.hazards);
        x[13]=Math.min(1,round/30.);x[14]=round==1?1:0;
        x[15]=(me.defense()+me.specialDefense()+me.hp()-350)/100.;
        x[16]=(foe.defense()+foe.specialDefense()+foe.hp()-350)/100.;
        x[17]=Math.max(me.attack(),me.specialAttack())/150.;
        x[18]=Math.max(foe.attack(),foe.specialAttack())/150.;
        x[19]=danger>1&&x[8]==0?1:0;x[20]=atk>1&&x[8]==1?1:0;
        x[21]=a.hp<.5&&x[8]==0?1:0;
        x[22]=me.has(Element.STEEL)?1:0;x[23]=foe.has(Element.STEEL)?1:0;
        if(a.previous>=0)x[24+kind(a.previous)]=1;
        if(b.previous>=0)x[24+K+kind(b.previous)]=1;
        return x;
    }
    static double[] predict(double[][] weights,double[] x){
        double[] p=new double[K];
        for(int k=0;k<K;k++)p[k]=PositionValue.dot(weights[k],x);
        double max=p[0],sum=0;
        for(int k=1;k<K;k++)max=Math.max(max,p[k]);
        for(int k=0;k<K;k++){p[k]=Math.exp(p[k]-max);sum+=p[k];}
        for(int k=0;k<K;k++)p[k]/=sum;
        return p;
    }
    private static final class Trained {
        static final double[][][] WEIGHTS=read();
        static double[][][] read(){
            var w=new double[2][K][WIDTH];
            try(var r=new BufferedReader(new InputStreamReader(
                    HumanPolicy.class.getResourceAsStream("/arena-human.txt"),StandardCharsets.UTF_8))){
                if(!VERSION.equals(r.readLine()))throw new IOException("录像模型版本错误");
                for(var gen:w)for(int i=0;i<K;i++){
                    double[] row=Arrays.stream(r.readLine().split(" ")).mapToDouble(Double::parseDouble).toArray();
                    if(row.length!=WIDTH||Arrays.stream(row).anyMatch(v->!Double.isFinite(v)))throw new IOException("录像模型参数错误");
                    gen[i]=row;
                }
                return w;
            }catch(IOException ex){throw new UncheckedIOException(ex);}
        }
    }
    static double[] predict(Battle b,Player p,Scout memory){
        var foe=b.enemy(p);
        double[] x=features(b.round,Active.from(b,p,memory),Active.from(b,foe,memory));
        double[] base=predict(Trained.WEIGHTS[b.format.gen5Mechanics()?1:0],x);
        return memory.personalize(Strategy.weak(foe.displayed(),p.displayed()),base);
    }
}
