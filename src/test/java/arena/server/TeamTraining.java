package arena.server;

import arena.model.*;
import java.nio.file.*;
import java.util.*;
import java.util.stream.*;

/** 双方从同一赛制的个体池独立草拟队伍。对阵双方采用相同的决策算法，拟合构筑特征差。 */
public final class TeamTraining {
    private record Pair(boolean dual,int outcome,double[] diff){}
    private static double[] aggregate(Format f,List<Loadout> team){
        double[] v=new double[SetPlanner.N];
        for(var b:team){
            var row=SetPlanner.features(f,b);
            for(int k=0;k<v.length;k++)v[k]+=row[k];
        }
        return v;
    }
    private static Pair match(int i,long seed,boolean sets){
        var f=ArenaTraining.FORMATS[i%ArenaTraining.FORMATS.length];
        var r=new Random(seed);
        var a=TeamBuilder.draft(f,r);
        var b=sets?SetPlanner.plan(f,a,r,true):TeamBuilder.draft(f,r);
        if(sets){
            if(r.nextBoolean())a=SetPlanner.plan(f,a,r,true);
            if(r.nextBoolean()){var swap=a;a=b;b=swap;}
        }
        var game=ArenaTraining.play(f,r,null,-1,List.of(a,b),"a","b");
        var diff=sets?aggregate(f,a):TeamBuilder.features(f,a);
        var other=sets?aggregate(f,b):TeamBuilder.features(f,b);
        for(int k=0;k<diff.length;k++)diff[k]-=other[k];
        return new Pair(f.vgc(),game.winner(),diff);
    }
    private static String fit(List<Pair> all,boolean dual){
        var games=all.stream().filter(g->g.dual==dual&&g.outcome!=2).toList();
        int n=games.size()*9/10;
        double[] w=new double[games.get(0).diff.length];
        for(int epoch=0;epoch<20;epoch++){
            double[] grad=new double[w.length];
            for(int i=0;i<n;i++){
                var p=games.get(i);
                double y=p.outcome==0?1:0;
                double err=y-1/(1+Math.exp(-PositionValue.dot(w,p.diff)));
                for(int k=0;k<w.length;k++)grad[k]+=err*p.diff[k];
                if(i%64==63){
                    for(int k=0;k<w.length;k++)w[k]+=.08/(1+epoch*.3)*(grad[k]/64-.05*w[k]);
                    Arrays.fill(grad,0);
                }
            }
        }
        double loss=0;
        for(var p:games.subList(n,games.size())){
            double margin=PositionValue.dot(w,p.diff)*(p.outcome==0?1:-1);
            loss+=Math.log1p(Math.exp(-margin));
        }
        System.out.printf(Locale.ROOT,"dual=%s fit=%d held=%d held logloss %.6f%n",dual,n,games.size()-n,loss/(games.size()-n));
        return ArenaTraining.row(w);
    }
    public static void main(String[] args)throws Exception{
        int count=Integer.parseInt(args[0]);long seed=Long.parseLong(args[1]);
        boolean sets=args.length>3&&args[3].equals("sets");
        var pairs=IntStream.range(0,count).parallel().mapToObj(i->match(i,seed+i*1000003L,sets)).toList();
        Files.write(Path.of(args[2]),List.of(sets?SetPlanner.FEATURES:TeamBuilder.FEATURES,fit(pairs,false),fit(pairs,true)));
        System.out.println("games="+count+" seed="+seed+" draws/cap="+pairs.stream().filter(p->p.outcome==2).count());
    }
}
