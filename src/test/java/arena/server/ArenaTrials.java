package arena.server;

import java.util.*;
import java.util.stream.*;

/** 独立种子，在同一配队上交换受测方。重放固定的训练基线，不依赖玩家存档。 */
public final class ArenaTrials {
    public static void main(String[] args){
        int pairs=Integer.parseInt(args[0]);
        long seed=Long.parseLong(args[1]);
        boolean previous=args.length==3&&args[2].equals("previous");
        System.out.println(previous?"5M vs previous, matched search budgets":"5M vs heuristic policy");
        var value=PositionValue.load();
        long start=System.nanoTime();
        var games=IntStream.range(0,2*pairs).parallel()
                .mapToObj(i->{
                    var f=ArenaTraining.FORMATS[(i/2)%ArenaTraining.FORMATS.length];
                    var r=new Random(seed+1000003L*(i/2));
                    var teams=List.of(TeamBuilder.build(f,r),TeamBuilder.build(f,r));
                    return ArenaTraining.play(f,r,value,(previous?3:0)+i%2,teams,"A","B");
                }).toList();
        int w=0,d=0,turns=0;
        for(var f:ArenaTraining.FORMATS){
            int win=0,loss=0,draw=0;
            for(int i=0;i<games.size();i++){
                var game=games.get(i);if(game.format()!=f)continue;
                turns+=game.turns();
                if(game.winner()==2)draw++;
                else if(game.winner()==i%2)win++;
                else loss++;
            }
            w+=win;d+=draw;
            System.out.printf("%s win/loss/draw=%d/%d/%d%n",f,win,loss,draw);
        }
        System.out.printf(Locale.ROOT,"seed=%d games=%d wins=%d losses=%d draws=%d turns=%d seconds=%.2f%n",
                seed,games.size(),w,games.size()-w-d,d,turns,(System.nanoTime()-start)*1e-9);
    }
}
