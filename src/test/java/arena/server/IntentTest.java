package arena.server;

import arena.model.*;
import java.io.*;
import java.nio.file.*;
import java.util.*;
import static arena.server.ArenaAiTest.*;

/** 端到端隔离测试、换风格适应测试，提供训练向量时还验证 MLX 和 Java 的输出一致。 */
public final class IntentTest {
    static void parity(Path vectors)throws IOException{
        double worst=0;
        try(var in=new DataInputStream(new BufferedInputStream(Files.newInputStream(vectors)))){
            for(int i=0;i<12;i++){
                var keys=new int[6];
                for(int k=0;k<keys.length;k++)keys[k]=in.readInt();
                var x=new float[IntentFrame.NUMERIC];
                for(int k=0;k<x.length;k++)x[k]=in.readFloat();
                var p=IntentNetwork.predict(new IntentFrame(x,keys));
                for(var values:List.of(p.intent(),p.moves()))
                    for(double value:values)worst=Math.max(worst,Math.abs(value-in.readFloat()));
            }
            check(in.read()==-1,"多余的测试向量");
        }
        check(worst<.0001,"MLX/Java 推理不一致 "+worst);
        System.out.printf(Locale.ROOT,"PASS 12 个 MLX 样本 × 566 输出，最大绝对误差 %.9g%n",worst);
    }
    static void secrecy(){
        int count=0;
        var value=PositionValue.load();
        for(var f:ArenaTraining.FORMATS)for(int seed=0;seed<2;seed++){
            var rng=new Random(seed+112);
            var room=new Room("00000",2,()->0);
            room.series.format=f;room.random.setSeed(319+seed);
            for(int i=0;i<2;i++){
                var p=new Player("P"+i,x->{});p.computer=true;
                room.join(p);Tactics.register(p,TeamBuilder.build(f,rng));
                room.command(p,new String[]{"READY","1"});room.scout(p).random.setSeed(2701+i);
            }
            if(f.select())for(var p:room.trainers){
                room.scout(p).random.setSeed(2701+p.slot);
                PracticeMatch.automate(room,p);
            }
            var observer=room.trainers[1];var rival=room.trainers[0];
            var board=room.forecast(observer);
            var memory=room.scout(observer);
            var prior=Search.plan(board,observer.slot,memory,new Random(1717),value);
            var starting=IntentFrame.capture(board,rival.slot,memory,board.round);
            for(int move=0;move<5;move++){
                rival.order=move==4?Player.Order.swap(rival.reserves().get(0)):new Player.Order(move,1);
                if(rival.partner!=null)rival.partner.order=new Player.Order(move%4,3);
                rival.current().item=move%2==0?287:0;
                var frozen=room.forecast(observer);
                check(frozen==board,"提交后变更了回合开始视图");
                check(frozen.seats[0].order==null&&(rival.partner==null||frozen.seats[2].order==null),"读取了对手意图");
                var now=IntentFrame.capture(frozen,rival.slot,memory,board.round);
                check(Arrays.equals(now.keys(),starting.keys())&&Arrays.equals(now.numeric(),starting.numeric()),"隐藏输入改变特征");
                check(Arrays.equals(prior,Search.plan(frozen,observer.slot,memory,new Random(1717),value)),"决策受到指令影响");
                count++;
            }
        }
        System.out.println("PASS "+count+" 次单打和双打对照，双方指令变化不影响推理输入及选择");
    }
    static double switching(Scout memory,Battle b){
        var frame=IntentFrame.capture(b,1,memory,1);
        var prior=IntentNetwork.predict(frame).intent();
        return memory.personalize(Strategy.weak(b.seats[0].displayed(),b.seats[1].displayed()),prior)[HumanPolicy.SWITCH];
    }
    static void reversal(){
        var a=player(0,121,85,58,229,105);var b=player(1,130,127,89,444,349);
        var battle=new Battle(new Player[]{a,b},new Random(128),new ArrayList<>());
        battle.format=Format.BW_OU;
        var memory=new Scout();var preview=List.of(b.displayed(),Roster.byDex(472));
        memory.start(battle.format,preview,1);
        var start=Scout.capture(battle.seats);var end=start.clone();
        end[1]=new Scout.Seen(Roster.byDex(472),100,100,"");
        var swap=new State.Event(1,1,0,"",State.Kind.DEPLOY,end[1].species());
        var stay=new State.Event(1,0,0,"",State.Kind.ACTION,b.displayed(),127);
        double initial=switching(memory,battle);
        for(int i=0;i<12;i++)memory.resolve(0,i+1,start,end,List.of(swap));
        double high=switching(memory,battle);
        for(int i=0;i<16;i++)memory.resolve(0,i+13,start,start,List.of(stay));
        double low=switching(memory,battle);
        check(high>low+.3&&high>initial,"未适应换人习惯反转");
        memory.start(battle.format,preview,1);
        check(Math.abs(switching(memory,battle)-initial)<1e-6,"新系列未重置");
        System.out.printf(Locale.ROOT,"PASS 初始换人概率 %.4f，连续换人后 %.4f，改为留场后 %.4f%n",initial,high,low);
    }
    public static void main(String[] args)throws Exception{
        if(args.length>0)parity(Path.of(args[0]));
        reversal();secrecy();
    }
}
