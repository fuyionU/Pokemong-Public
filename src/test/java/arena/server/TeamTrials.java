package arena.server;

import java.util.*;
import java.util.stream.*;

/** 对照仅改变构筑。两侧共用快速策略，每一对阵容轮流担任先后两侧。 */
public final class TeamTrials {
    public static void main(String[] args){
        int pairs=Integer.parseInt(args[0]);long seed=Long.parseLong(args[1]);
        var scores=IntStream.range(0,pairs).parallel().mapToObj(i->{
            var f=ArenaTraining.FORMATS[i%ArenaTraining.FORMATS.length];
            var r=new Random(seed+1000003L*i);
            boolean sets=args.length>2&&args[2].equals("sets");
            var roster=TeamBuilder.roster(f,r);
            var chosen=sets?SetPlanner.plan(f,roster,r,false):roster;
            var baseline=sets?roster:TeamBuilder.draft(f,r);
            long matchSeed=r.nextLong();
            var results=new int[3];
            for(int side=0;side<2;side++){
                var teams=side==0?List.of(chosen,baseline):List.of(baseline,chosen);
                int winner=ArenaTraining.play(f,new Random(matchSeed),null,-1,teams,"a","b").winner();
                results[winner==2?2:winner==side?0:1]++;
            }
            return results;
        }).toList();
        int[] totals=new int[3];
        for(int j=0;j<ArenaTraining.FORMATS.length;j++){
            int[] counts=new int[3];
            for(int i=j;i<pairs;i+=ArenaTraining.FORMATS.length)for(int k=0;k<3;k++){
                counts[k]+=scores.get(i)[k];totals[k]+=scores.get(i)[k];
            }
            System.out.printf("%s win/loss/draw=%d/%d/%d%n",ArenaTraining.FORMATS[j],counts[0],counts[1],counts[2]);
        }
        System.out.printf("seed=%d games=%d wins=%d losses=%d draws=%d%n",seed,pairs*2,totals[0],totals[1],totals[2]);
    }
}
