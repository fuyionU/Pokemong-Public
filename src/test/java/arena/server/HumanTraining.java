package arena.server;

import arena.model.*;
import java.nio.file.*;
import java.util.*;
import static arena.server.HumanPolicy.*;

/** 留出最近一届完整赛事。标签与输入分开构造，未知配招不补成负样本。 */
public final class HumanTraining {
    record Example(int season,int gen,int action,double[] features){}
    static Active state(String[] a,int i){
        int species=Roster.byKey(a[i]);
        if(species<0)throw new IllegalArgumentException("未知外观");
        return new Active(species,Double.parseDouble(a[i+1])/100.,Integer.parseInt(a[i+3]),
                Integer.parseInt(a[i+4]),Integer.parseInt(a[i+5]));
    }
    static Example parse(String line){
        var a=line.split("\t");
        double[] x=features(Integer.parseInt(a[2]),state(a,3),state(a,9));
        return new Example(Integer.parseInt(a[0]),Integer.parseInt(a[1]),kind(Integer.parseInt(a[15])),x);
    }
    static double[][] fit(List<Example> data){
        double[][] w=new double[K][WIDTH];
        var train=new ArrayList<>(data);
        Random rng=new Random(8314);
        for(int epoch=0;epoch<45;epoch++){
            Collections.shuffle(train,rng);
            double[][] grad=new double[K][WIDTH];
            int size=0;
            for(int i=0;i<train.size();i++){
                var e=train.get(i);
                double[] p=predict(w,e.features);
                for(int k=0;k<K;k++){
                    double err=(k==e.action?1:0)-p[k];
                    for(int j=0;j<WIDTH;j++)grad[k][j]+=err*e.features[j];
                }
                if(++size==64||i==train.size()-1){
                    for(int k=0;k<K;k++)for(int j=0;j<WIDTH;j++){
                        w[k][j]+=.13/(1+epoch*.3)*(grad[k][j]/size-(j==0?0:.002*w[k][j]));
                        grad[k][j]=0;
                    }
                    size=0;
                }
            }
        }
        return w;
    }
    public static void main(String[] args)throws Exception{
        List<Example> samples=Files.readAllLines(Path.of(args[0])).stream().map(HumanTraining::parse).toList();
        var out=new ArrayList<String>();out.add(VERSION);
        for(int g:new int[]{4,5}){
            var train=samples.stream().filter(e->e.gen==g&&e.season<17).toList();
            var test=samples.stream().filter(e->e.gen==g&&e.season==17).toList();
            if(train.isEmpty()||test.isEmpty())throw new IllegalStateException("缺少独立赛事");
            var w=fit(train);
            for(var row:w)out.add(ArenaTraining.row(row));
            double[] base=new double[K];
            for(var e:train)base[e.action]+=1./train.size();
            double loss=0,naive=0,brier=0,constant=0;
            int correct=0;
            for(var e:test){
                var p=predict(w,e.features);
                int top=0;
                for(int k=1;k<K;k++)if(p[k]>p[top])top=k;
                if(e.action==top)correct++;
                loss-=Math.log(p[e.action]);naive-=Math.log(base[e.action]);
                double y=e.action==SWITCH?1:0;
                brier+=Math.pow(p[SWITCH]-y,2);constant+=Math.pow(base[SWITCH]-y,2);
            }
            int n=test.size();
            System.out.printf(Locale.ROOT,"gen%d train=%d test=%d accuracy=%.4f logloss=%.6f vs prior %.6f swap_Brier=%.6f vs prior %.6f%n",
                    g,train.size(),n,(double)correct/n,loss/n,naive/n,brier/n,constant/n);
            if(loss>=naive||brier>=constant)throw new AssertionError("未优于同世代行动频率");
        }
        Files.write(Path.of(args[1]),out);
    }
}
