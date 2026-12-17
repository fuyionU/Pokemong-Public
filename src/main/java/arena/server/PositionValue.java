package arena.server;

import arena.model.*;
import java.io.*;
import java.nio.charset.StandardCharsets;
import java.util.*;
import static arena.model.Training.Stat.*;

/** 阵营对称的局面价值。离线以终局胜负拟合，运行时在推测的局面上使用。 */
final class PositionValue {
    static final String FEATURES="alive health ailment offense defense speed substitute hazards screens first pressure weather";
    static final int N=FEATURES.split(" ").length;
    private final double[] singles,doubles;
    record Prior(double normal,double threatened,double guard){}
    private final Prior singlePrior,doublePrior;
    Prior prior(boolean dual){return dual?doublePrior:singlePrior;}
    PositionValue(double[] singles,double[] doubles,Prior singlePrior,Prior doublePrior){
        this.singlePrior=singlePrior;this.doublePrior=doublePrior;
        this.singles=singles.clone();this.doubles=doubles.clone();
    }
    static PositionValue load(){
        return load(PositionValue.class.getResourceAsStream("/arena-value.txt"));
    }
    static PositionValue load(InputStream stream){
        try(var in=new BufferedReader(new InputStreamReader(stream,StandardCharsets.UTF_8))){
            if(!FEATURES.equals(in.readLine()))throw new IOException("人机模型字段不匹配");
            return new PositionValue(weights(in.readLine()),weights(in.readLine()),prior(in.readLine()),prior(in.readLine()));
        }catch(IOException e){throw new UncheckedIOException(e);}
    }
    private static Prior prior(String line)throws IOException{
        double[] p=Arrays.stream(line.split(" ")).mapToDouble(Double::parseDouble).toArray();
        if(p.length!=3||Arrays.stream(p).anyMatch(x->!Double.isFinite(x)||x<0||x>1))throw new IOException("行为参数错误");
        return new Prior(p[0],p[1],p[2]);
    }
    private static double[] weights(String line)throws IOException{
        double[] w=Arrays.stream(line.split(" ")).mapToDouble(Double::parseDouble).toArray();
        if(w.length!=N||Arrays.stream(w).anyMatch(x->!Double.isFinite(x)))throw new IOException("人机参数不完整");
        return w;
    }
    static double dot(double[] w,double[] x){
        double v=0;
        for(int i=0;i<w.length;i++)v+=w[i]*x[i];
        return v;
    }
    double evaluate(Battle b,int team){
        return (team==0?1:-1)*dot(b.seats.length==2?singles:doubles,features(b));
    }
    static double[] features(Battle b){
        double[] x=new double[N];
        for(var p:b.seats){
            int s=p.team()==0?1:-1;
            if(p.partner==null||p.slot<2){
                int reserves=0;
                for(var m:p.party)if(m.hp>0){
                    x[0]+=s;x[1]+=s*(double)m.hp/m.build.stat(HP);
                    if(!m.status.isEmpty())x[2]+=s;
                    reserves++;
                }
                var a=b.side(p);
                x[7]+=s*((a.rocks?1:0)+.6*a.spikes+.4*a.toxic)*Math.min(1,Math.max(0,reserves-1)*.5);
                x[8]+=s*(Math.min(3,a.screen)+Math.min(3,a.reflect))/3.;
            }
            if(!p.alive())continue;
            boolean physical=p.pet().attack()>=p.pet().specialAttack();
            x[3]+=s*p.stages[(physical?ATTACK:SPECIAL).ordinal()];
            x[4]+=s*.5*(p.stages[DEFENSE.ordinal()]+p.stages[RESIST.ordinal()]);
            x[5]+=s*(p.stages[SPEED.ordinal()]+(b.side(p).wind>0?1:0));
            x[6]+=s*(p.v.sub>0?1:0);
            double best=0;
            for(var q:b.seats)if(q.team()!=p.team()&&q.alive()){
                if((b.speed(p)>b.speed(q))!=(b.trick>0)&&b.speed(p)!=b.speed(q))x[9]+=s;
                for(var m:p.current().moves){
                    if(m.category()==Roster.Category.STATUS||m.type()==null||m.id()==252&&p.v.turns>0)continue;
                    double v=Math.min(150,m.power())/100.*b.percent(p,q,m.type())/100.;
                    if(p.has(m.type()))v*=1.5;
                    if(m.priority()>0&&q.current().hp<q.maxHp()/3)v+=.5;
                    best=Math.max(best,v);
                }
            }
            x[10]+=s*Math.min(3,best);
            var sky=b.weather.effective();
            if(sky!=Weather.CLEAR&&(sky==Weather.byAbility(p.ability())||
                    sky==Weather.RAIN&&p.has(Roster.Element.WATER)||sky==Weather.SUN&&p.has(Roster.Element.FIRE)))x[11]+=s;
        }
        return x;
    }
}
