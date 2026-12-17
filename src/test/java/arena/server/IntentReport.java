package arena.server;

import java.io.*;
import java.nio.file.*;
import java.util.*;
import java.util.stream.*;

/** 在冻结的 SPL XVII 留出集上，用游戏实际运行的 Java 前向计算做成对评估。 */
public final class IntentReport {
    record Score(double oldRight,double newRight,double oldLoss,double newLoss,
                 double oldSwitch,double newSwitch,double exact){}
    private static int argmax(double[] p){
        int at=0;
        for(int i=1;i<p.length;i++)if(p[i]>p[at])at=i;
        return at;
    }
    private static Score score(DataInputStream in,int target,int move,double[][] old)throws IOException{
        int[] keys=new int[6];float[] x=new float[IntentFrame.NUMERIC];double[] base=new double[HumanPolicy.WIDTH];
        for(int i=0;i<keys.length;i++)keys[i]=in.readInt();
        for(int i=0;i<x.length;i++)x[i]=in.readFloat();
        for(int i=0;i<base.length;i++)base[i]=x[i];
        var previous=HumanPolicy.predict(old,base);
        var next=IntentNetwork.predict(new IntentFrame(x,keys));
        double[] p=next.intent();
        double y=target==HumanPolicy.SWITCH?1:0;
        return new Score(argmax(previous)==target?1:0,argmax(p)==target?1:0,
                -Math.log(previous[target]),-Math.log(p[target]),
                Math.pow(previous[0]-y,2),Math.pow(p[0]-y,2),argmax(next.moves())==move?1:0);
    }
    public static void main(String[] args)throws IOException{
        try(var stream=IntentReport.class.getResourceAsStream("/arena-human.txt");
            var old=new BufferedReader(new InputStreamReader(Objects.requireNonNull(stream)));
            var file=new DataInputStream(new BufferedInputStream(Files.newInputStream(Path.of(args[0]))))){
            if(!HumanPolicy.VERSION.equals(old.readLine()))throw new IOException("基线模型错误");
            var weights=new double[2][HumanPolicy.K][];
            for(var gen:weights)for(int i=0;i<gen.length;i++)
                gen[i]=Arrays.stream(old.readLine().split(" ")).mapToDouble(Double::parseDouble).toArray();
            var scores=List.of(new ArrayList<Score>(),new ArrayList<Score>());
            long bytes=Files.size(Path.of(args[0]));
            if(bytes%1056!=0)throw new IOException("不完整的记录");
            for(long i=0;i<bytes;i+=1056){
                int fold=file.readInt(),gen=file.readInt()-4;
                file.readInt();
                int target=file.readInt(),move=file.readInt();
                if(fold!=3){file.skipNBytes(1036);continue;}
                scores.get(gen).add(score(file,target,move,weights[gen]));
            }
            for(int g=0;g<2;g++){
                var list=scores.get(g);
                if(list.isEmpty())throw new AssertionError("没有独立测试数据");
                double legacy=list.stream().mapToDouble(Score::oldLoss).average().orElseThrow();
                double next=list.stream().mapToDouble(Score::newLoss).average().orElseThrow();
                System.out.printf(Locale.ROOT,
                        "gen%d n=%d correct %.0f -> %.0f nll %.6f -> %.6f switch_Brier %.6f -> %.6f move_or_switch %.0f%n",
                        g+4,list.size(),list.stream().mapToDouble(Score::oldRight).sum(),list.stream().mapToDouble(Score::newRight).sum(),
                        legacy,next,list.stream().mapToDouble(Score::oldSwitch).average().orElseThrow(),
                        list.stream().mapToDouble(Score::newSwitch).average().orElseThrow(),list.stream().mapToDouble(Score::exact).sum());
            }
        }
    }
}
