package arena.server;

import java.io.*;
import java.nio.file.*;
import java.util.*;
import java.util.stream.IntStream;

/** 模拟与真人回放使用同一编码器。写入前锁定当回合双方特征，标签来自之后的公开结算。 */
public final class IntentData {
    private static void write(DataOutputStream out,int fold,int gen,int game,IntentFrame frame,int label)throws IOException{
        if(label<0||label>559||label==165)return;
        out.writeInt(fold);out.writeInt(gen);out.writeInt(game);out.writeInt(HumanPolicy.kind(label));out.writeInt(label);
        for(int k:frame.keys())out.writeInt(k);
        for(float v:frame.numeric())out.writeFloat(v);
    }
    static void human(Path tsv,DataOutputStream out)throws IOException{
        var history=new IntentFrame.History();
        int game=-1,turn=-1;int[] previous=new int[4];
        for(var line:Files.readAllLines(tsv)){
            var row=line.split("\t");
            int g=Integer.parseInt(row[17]),round=Integer.parseInt(row[2]);
            if(g!=game){
                game=g;turn=round;history.clear();Arrays.fill(previous,-1);
            }else if(round!=turn){
                if(round<turn)throw new IOException("乱序录像");
                history.push(previous);Arrays.fill(previous,-1);
                while(++turn<round)history.push(previous);
            }
            int actor=Integer.parseInt(row[16]),gen=Integer.parseInt(row[1]);
            var frame=IntentFrame.encode(round,gen==5,false,actor,1-actor,
                    HumanTraining.state(row,3),HumanTraining.state(row,9),null,null,history);
            int label=Integer.parseInt(row[15]);
            previous[actor]=label;
            write(out,Integer.parseInt(row[18]),gen,game,frame,label);
        }
    }
    static byte[] simulate(int index,PositionValue teacher){
        var f=ArenaTraining.FORMATS[index%ArenaTraining.FORMATS.length];
        var r=new Random(391729+1000003L*index);
        var teams=List.of(TeamBuilder.build(f,r),TeamBuilder.build(f,r));
        var buf=new ByteArrayOutputStream();
        int fold=index%17==0?4:0;
        var data=new DataOutputStream(buf);
        // 定期加入双方使用原推演器的对局。其余对局使用不同温度的快速策略。
        ArenaTraining.play(f,r,teacher,index%8==0?2:-1,teams,"a","b",(frames,moves)->{
            try{
                for(int j=0;j<frames.length;j++)if(frames[j]!=null)
                    write(data,fold,f.gen5Mechanics()?5:4,index,frames[j],moves[j]);
            }catch(IOException e){throw new UncheckedIOException(e);}
        });
        return buf.toByteArray();
    }
    public static void main(String[] args)throws Exception{
        int count=Integer.parseInt(args[2]);
        var model=PositionValue.load();
        try(var out=new DataOutputStream(new BufferedOutputStream(Files.newOutputStream(Path.of(args[1]))))){
            human(Path.of(args[0]),out);
            for(int start=0;start<count;start+=260){
                var batch=IntStream.range(start,Math.min(start+260,count)).parallel().mapToObj(i->simulate(i,model)).toList();
                for(var data:batch)out.write(data);
            }
        }
        System.out.println("simulations="+count+" total actions="+Files.size(Path.of(args[1]))/(264*4));
    }
}
