package arena.server;

import arena.model.*;
import java.io.*;
import java.nio.charset.StandardCharsets;
import java.util.*;

/** SPL XIV–XVI 单打。按上过场的个体去重，只统计实际公开的招式和道具。负键为道具。 */
record TournamentUsage(int count,Map<Integer,Integer> shown) {
    private static final TournamentUsage EMPTY=new TournamentUsage(0,Map.of());
    private static final Map<Integer,TournamentUsage> INDEX=load();
    static TournamentUsage of(Format f,int species){
        if(f.vgc()||f.multi())return EMPTY;
        return INDEX.getOrDefault((f.gen5Mechanics()?5:4)*1000+species,EMPTY);
    }
    double frequency(int key){return shown.getOrDefault(key,0)/(count+4.0);}
    List<Integer> commonMoves(Format f,int species){
        return shown.keySet().stream().filter(i->i>0&&Roster.pool(species).containsKey(i)&&!f.bannedMove(i))
                .sorted(Comparator.<Integer>comparingInt(shown::get).reversed().thenComparingInt(i->i)).toList();
    }
    private static Map<Integer,TournamentUsage> load(){
        Map<Integer,TournamentUsage> out=new HashMap<>();
        try(var reader=new BufferedReader(new InputStreamReader(
                TournamentUsage.class.getResourceAsStream("/arena-usage.tsv"),StandardCharsets.UTF_8))){
            for(String line;(line=reader.readLine())!=null;){
                var a=line.split("\t");
                int id=Roster.byKey(a[1]);if(id<0)throw new IOException("未知外观 "+a[1]);
                Map<Integer,Integer> m=new HashMap<>();
                for(int j=3;j<a.length;j++){
                    var entry=a[j].split(":");
                    m.put(Integer.valueOf(entry[0]),Integer.valueOf(entry[1]));
                }
                out.put(Integer.parseInt(a[0])*1000+id,new TournamentUsage(Integer.parseInt(a[2]),Map.copyOf(m)));
            }
        }catch(IOException e){throw new UncheckedIOException(e);}
        return Map.copyOf(out);
    }
}
